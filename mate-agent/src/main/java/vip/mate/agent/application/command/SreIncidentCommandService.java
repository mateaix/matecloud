package vip.mate.agent.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.ISreIncidentRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.SreIncidentAggregate;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.IncidentStatus;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Ingests Alertmanager webhooks, deduplicates firing alerts by fingerprint,
 * performs automated L0 SRE diagnosis + runbook matching, and hands critical
 * incidents off to the {@code dev-delivery-team} for remediation planning.
 */
@Slf4j
@Service
public class SreIncidentCommandService {

    private final ISreIncidentRepository incidentRepository;
    private final IAgentProfileRepository profileRepository;
    private final IAgentTaskRepository taskRepository;
    private final PlatformToolPort toolPort;
    private final KnowledgeAndQuotaService knowledgeAndQuotaService;
    private final AgentEventPublisherPort eventPublisher;
    private final ObjectMapper objectMapper;
    private final byte[] webhookTokenBytes;

    public record AlertItem(
            String status,
            String fingerprint,
            Map<String, String> labels,
            Map<String, String> annotations
    ) {}

    public record AlertmanagerPayload(
            String status,
            List<AlertItem> alerts
    ) {}

    public SreIncidentCommandService(
            ISreIncidentRepository incidentRepository,
            IAgentProfileRepository profileRepository,
            IAgentTaskRepository taskRepository,
            PlatformToolPort toolPort,
            KnowledgeAndQuotaService knowledgeAndQuotaService,
            AgentEventPublisherPort eventPublisher,
            ObjectMapper objectMapper,
            @Value("${mate.agent.alertmanager.webhook-token:}") String webhookToken) {
        this.incidentRepository = incidentRepository;
        this.profileRepository = profileRepository;
        this.taskRepository = taskRepository;
        this.toolPort = toolPort;
        this.knowledgeAndQuotaService = knowledgeAndQuotaService;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
        String resolved = (webhookToken == null || webhookToken.isBlank())
                ? "dev-only-alertmanager-token-change-in-prod"
                : webhookToken.trim();
        this.webhookTokenBytes = resolved.getBytes(StandardCharsets.UTF_8);
    }

    public List<SreIncidentAggregate> listRecent(IncidentStatus status, int limit) {
        return incidentRepository.findRecent(AgentAuthContext.currentTenantId(), status, limit);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<SreIncidentAggregate> ingestAlertmanagerWebhook(AlertmanagerPayload payload, String providedToken) {
        if (!verifyToken(providedToken)) {
            throw new BizException(AgentErrorCode.WEBHOOK_UNAUTHORIZED);
        }
        if (payload == null || payload.alerts() == null || payload.alerts().isEmpty()) {
            return List.of();
        }
        List<SreIncidentAggregate> processed = new ArrayList<>();
        for (AlertItem alert : payload.alerts()) {
            Map<String, String> labels = alert.labels() == null ? Map.of() : alert.labels();
            Map<String, String> ann = alert.annotations() == null ? Map.of() : alert.annotations();
            String alertStatus = alert.status() != null ? alert.status() : payload.status();
            String alertName = labels.getOrDefault("alertname", "UnknownAlert");
            String service = labels.getOrDefault("service", labels.getOrDefault("application", "mate-system"));
            String severity = labels.getOrDefault("severity", "warning");
            String summary = ann.getOrDefault("summary", ann.getOrDefault("description", alertName + " on " + service));
            String fp = (alert.fingerprint() != null && !alert.fingerprint().isBlank())
                    ? alert.fingerprint().trim() : (alertName + ":" + service + ":" + severity);
            processed.add(processAlert("0", fp, alertStatus, alertName, severity, service, summary, labels));
        }
        return processed;
    }

    @Transactional(rollbackFor = Exception.class)
    public SreIncidentAggregate simulateAlert(String serviceName, String alertName,
                                              String severity, String summary) {
        String tenantId = AgentAuthContext.currentTenantId();
        String svc = serviceName == null || serviceName.isBlank() ? "mate-system" : serviceName.trim();
        String name = alertName == null || alertName.isBlank() ? "HighErrorRate" : alertName.trim();
        String sev = severity == null || severity.isBlank() ? "critical" : severity.trim().toLowerCase();
        String desc = summary == null || summary.isBlank()
                ? svc + " 5xx 错误率在 5 分钟内超过 5%，P99 升至 920ms" : summary.trim();
        String fp = "sim:" + name + ":" + svc + ":" + System.currentTimeMillis();
        return processAlert(tenantId, fp, "firing", name, sev, svc, desc,
                Map.of("alertname", name, "service", svc, "severity", sev, "source", "ui-simulation"));
    }

    @Transactional(rollbackFor = Exception.class)
    public SreIncidentAggregate handoffToCodingTeam(String incidentId) {
        SreIncidentAggregate incident = mustOwnIncident(incidentId);
        if (incident.getHandoffTaskId() != null && !incident.getHandoffTaskId().isBlank()) {
            return incident;
        }
        AgentProfileAggregate team = profileRepository.findByCode("dev-delivery-team")
                .or(() -> profileRepository.findByCode("coder-ddd"))
                .orElse(null);
        String handoffTaskId = SnowflakeUtil.newSnowflakeId();
        if (team != null) {
            String goal = "[SRE 转交] 告警 " + incident.getAlertName() + " (" + incident.getSeverity()
                    + ") @ " + incident.getServiceName() + "\n诊断结论：" + incident.getRootCauseSummary()
                    + "\n请分析代码根因并拟定修复计划（需人工审批后实施）。";
            AgentTaskAggregate handoffTask = AgentTaskAggregate.create(
                    handoffTaskId, incident.getTenantId(), "system-sre", "SRE Auto-Heal",
                    team, "修复告警：" + incident.getAlertName(), goal, TaskMode.PLAN, HitlPolicy.PLAN_FIRST);
            handoffTask.proposePlan("1. 复现 " + incident.getServiceName() + " 异常日志与错误率指标\n"
                    + "2. 在隔离 Git Worktree 编写修复补丁并执行单元测试\n"
                    + "3. 经人工审批后发起灰度发布与 SLO 观测");
            taskRepository.save(handoffTask);
        }
        incident.handoffToTeam(handoffTaskId);
        incidentRepository.update(incident);
        eventPublisher.publish(AgentStreamEvent.of(handoffTaskId, "incident.handoff",
                "ops-sre", "SRE 值班专家",
                Map.of("incidentId", incident.getId(), "service", incident.getServiceName(),
                        "handoffTaskId", handoffTaskId)));
        return incident;
    }

    @Transactional(rollbackFor = Exception.class)
    public SreIncidentAggregate resolveIncident(String incidentId) {
        SreIncidentAggregate incident = mustOwnIncident(incidentId);
        incident.resolve();
        incidentRepository.update(incident);
        return incident;
    }

    private SreIncidentAggregate processAlert(String tenantId, String fingerprint, String alertStatus,
                                              String alertName, String severity, String service,
                                              String summary, Map<String, String> labels) {
        var existing = incidentRepository.findActiveByFingerprint(tenantId, fingerprint);
        if ("resolved".equalsIgnoreCase(alertStatus)) {
            if (existing.isPresent()) {
                SreIncidentAggregate inc = existing.get();
                inc.resolve();
                incidentRepository.update(inc);
                return inc;
            }
            return null;
        }
        if (existing.isPresent()) {
            log.info("[mate-agent-sre] deduplicated firing alert fingerprint={}", fingerprint);
            return existing.get();
        }
        SreIncidentAggregate incident = SreIncidentAggregate.createFromAlert(
                SnowflakeUtil.newSnowflakeId(), tenantId, fingerprint, alertName,
                severity, service, summary, writeJson(labels));
        incidentRepository.save(incident);

        // Automated L0 SRE diagnosis + runbook matching.
        ToolExecutionResult metrics = toolPort.invoke("metric_query", Map.of("service", service, "window", "5m"));
        ToolExecutionResult logs = toolPort.invoke("log_trace_search", Map.of("service", service, "limit", 10));
        List<KnowledgeSearchHit> runbooks = knowledgeAndQuotaService != null
                ? knowledgeAndQuotaService.search(alertName + " " + service + " " + summary, "runbook", 2)
                : List.of();
        String runbookNote = runbooks.isEmpty() ? "未命中特定手册"
                : "命中手册：《" + runbooks.get(0).title() + "》";
        String rootCause = "已自动采集 " + service + " 指标(ok=" + metrics.success()
                + ") 与日志(ok=" + logs.success() + ")；" + runbookNote + "；摘要：" + summary;

        String diagTaskId = SnowflakeUtil.newSnowflakeId();
        profileRepository.findByCode("ops-sre").ifPresent(sre -> {
            AgentTaskAggregate diagTask = AgentTaskAggregate.create(
                    diagTaskId, tenantId, "system-alertmanager", "Alertmanager",
                    sre, "自动诊断：" + alertName + " (" + service + ")",
                    summary, TaskMode.AUTO, HitlPolicy.AUTO);
            diagTask.succeed(rootCause);
            taskRepository.save(diagTask);
        });
        incident.attachDiagnosis(diagTaskId, rootCause);
        incidentRepository.update(incident);

        eventPublisher.publish(AgentStreamEvent.of(diagTaskId, "incident.diagnosed",
                "ops-sre", "SRE 值班专家",
                Map.of("incidentId", incident.getId(), "alertName", alertName,
                        "severity", severity, "service", service)));

        if (incident.isCritical()) {
            return handoffToCodingTeam(incident.getId());
        }
        return incident;
    }

    private SreIncidentAggregate mustOwnIncident(String id) {
        SreIncidentAggregate inc = incidentRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INCIDENT_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (inc.getTenantId() != null && !inc.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return inc;
    }

    private boolean verifyToken(String provided) {
        if (provided == null || provided.isBlank()) return false;
        String clean = provided.trim();
        if (clean.startsWith("Bearer ")) {
            clean = clean.substring(7).trim();
        }
        return MessageDigest.isEqual(webhookTokenBytes, clean.getBytes(StandardCharsets.UTF_8));
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
