package vip.mate.agent.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.DeployPreflightPort;
import vip.mate.agent.domain.adapter.port.GatewayGovernancePort;
import vip.mate.agent.domain.adapter.port.ImApprovalNotifierPort;
import vip.mate.agent.domain.adapter.port.PrometheusObservationPort;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.adapter.repository.IDeployReleaseRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.GatewayGrayRuleSpec;
import vip.mate.agent.domain.model.valobj.ImApprovalNotification;
import vip.mate.agent.domain.model.valobj.ImDispatchResult;
import vip.mate.agent.domain.model.valobj.PreflightCheckReport;
import vip.mate.agent.domain.model.valobj.SloEvaluationResult;
import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;
import vip.mate.agent.domain.service.SloRollbackPolicyService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ImCallbackTokenSigner;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.ImChannelProvider;
import vip.mate.agent.types.enums.ReleaseStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Orchestrates preflight checks, L2-approved canary rollouts over
 * {@link GatewayGovernancePort}, Prometheus SLO observation, automatic rollback
 * restoring the previous routing baseline, and IM approval card previews.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeployReleaseCommandService {

    private final IDeployReleaseRepository releaseRepository;
    private final IAgentTaskRepository taskRepository;
    private final IApprovalGateRepository approvalRepository;
    private final GatewayGovernancePort gatewayGovernancePort;
    private final DeployPreflightPort preflightPort;
    private final PrometheusObservationPort prometheusPort;
    private final ImApprovalNotifierPort imNotifierPort;
    private final SloRollbackPolicyService sloRollbackPolicy;
    private final ImCallbackTokenSigner callbackTokenSigner;
    private final AgentEventPublisherPort eventPublisher;
    private final ObjectMapper objectMapper;

    public record StartReleaseCommand(
            String taskId,
            String serviceName,
            String targetVersion,
            String stableVersion,
            Integer canaryWeight,
            Double sloErrorRateMax,
            Double sloP99MsMax,
            Integer observationWindowSec
    ) {}

    public record ObservationOutcome(
            DeployReleaseAggregate release,
            SloMetricsSnapshot snapshot,
            boolean rolledBack,
            String reason
    ) {}

    public List<DeployReleaseAggregate> listRecent(ReleaseStatus status, int limit) {
        return releaseRepository.findRecent(AgentAuthContext.currentTenantId(), status, limit);
    }

    public PreflightCheckReport runPreflight(String serviceName, String targetVersion) {
        return preflightPort.runPreflight(serviceName, targetVersion);
    }

    @Transactional(rollbackFor = Exception.class)
    public DeployReleaseAggregate startCanaryRelease(StartReleaseCommand cmd) {
        String tenantId = AgentAuthContext.currentTenantId();
        if (cmd.taskId() != null && !cmd.taskId().isBlank()) {
            AgentTaskAggregate task = taskRepository.findById(cmd.taskId())
                    .orElseThrow(() -> new BizException(AgentErrorCode.TASK_NOT_FOUND));
            if (task.getTenantId() != null && !task.getTenantId().equals(tenantId)) {
                throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
            }
        }
        int weight = cmd.canaryWeight() == null ? 10 : cmd.canaryWeight();
        double maxErr = cmd.sloErrorRateMax() == null ? 0.02 : cmd.sloErrorRateMax();
        double maxP99 = cmd.sloP99MsMax() == null ? 500.0 : cmd.sloP99MsMax();
        int windowSec = cmd.observationWindowSec() == null ? 300 : cmd.observationWindowSec();

        DeployReleaseAggregate release = DeployReleaseAggregate.create(
                SnowflakeUtil.newSnowflakeId(), tenantId, cmd.taskId(),
                cmd.serviceName(), cmd.targetVersion(), cmd.stableVersion(),
                weight, maxErr, maxP99, windowSec
        );
        GatewayGrayRuleSpec previous = gatewayGovernancePort.getGray(release.getServiceName());
        release.setPreviousRuleJson(writeJson(previous));

        PreflightCheckReport report = preflightPort.runPreflight(
                release.getServiceName(), release.getTargetVersion());
        String summary = report.checks().stream()
                .map(c -> (c.passed() ? "PASS " : "FAIL ") + c.name() + ": " + c.detail())
                .reduce((a, b) -> a + "; " + b)
                .orElse("no checks");
        release.recordPreflight(report.passed(), summary);
        releaseRepository.save(release);
        if (!report.passed()) {
            return release;
        }

        // Create an L2 approval gate and dispatch IM cards.
        String rollbackPlan = "将 " + release.getServiceName() + " 灰度规则立即恢复为变更前基线 ("
                + previous.mode() + ", enabled=" + previous.enabled() + ")";
        String payloadJson = writeJson(Map.of(
                "releaseId", release.getId(),
                "service", release.getServiceName(),
                "version", release.getTargetVersion(),
                "weight", release.getCanaryWeight()
        ));
        ApprovalGateAggregate gate = ApprovalGateAggregate.createPending(
                SnowflakeUtil.newSnowflakeId(), tenantId,
                cmd.taskId() == null ? release.getId() : cmd.taskId(),
                null, "deployer-release", "gateway_gray_apply", ToolRiskLevel.L2,
                "灰度发布审批：" + release.getServiceName() + " → " + release.getTargetVersion() + " (" + weight + "%)",
                summary, payloadJson, rollbackPlan
        );
        approvalRepository.save(gate);
        release.attachApproval(gate.getId());
        releaseRepository.update(release);

        if (imNotifierPort != null && callbackTokenSigner != null) {
            ImApprovalNotification notice = buildNotification(gate);
            imNotifierPort.sendApprovalCard(notice);
        }
        publishReleaseEvent(release, "release.waiting_approval",
                Map.of("approvalId", gate.getId(), "service", release.getServiceName(),
                        "targetVersion", release.getTargetVersion(), "weight", weight));
        return release;
    }

    @Transactional(rollbackFor = Exception.class)
    public DeployReleaseAggregate activateCanary(String releaseId) {
        DeployReleaseAggregate release = mustOwnRelease(releaseId);
        if (release.getApprovalId() != null && !release.getApprovalId().isBlank()) {
            approvalRepository.findById(release.getApprovalId()).ifPresent(gate -> {
                if (gate.getStatus() == ApprovalStatus.PENDING) {
                    throw new BizException(AgentErrorCode.TOOL_REQUIRES_APPROVAL.getCode(),
                            "Canary release requires approval before shifting traffic: " + gate.getId());
                }
                if (gate.getStatus() == ApprovalStatus.REJECTED || gate.getStatus() == ApprovalStatus.EXPIRED) {
                    throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                            "Approval gate was " + gate.getStatus());
                }
            });
        }
        GatewayGrayRuleSpec previous = gatewayGovernancePort.getGray(release.getServiceName());
        String prevJson = release.getPreviousRuleJson() != null && !release.getPreviousRuleJson().isBlank()
                ? release.getPreviousRuleJson() : writeJson(previous);

        int targetW = release.getCanaryWeight();
        int stableW = Math.max(0, 100 - targetW);
        Map<String, Integer> weights = new LinkedHashMap<>();
        if (stableW > 0) weights.put(release.getStableVersion(), stableW);
        weights.put(release.getTargetVersion(), targetW);

        GatewayGrayRuleSpec applied = new GatewayGrayRuleSpec(
                release.getServiceName(), "WEIGHTED", "X-Gray-Version",
                weights, release.getStableVersion(), true);
        gatewayGovernancePort.saveGray(applied);
        release.startCanaryObservation(prevJson, writeJson(applied));
        releaseRepository.update(release);

        publishReleaseEvent(release, "release.canary_active",
                Map.of("service", release.getServiceName(),
                        "targetVersion", release.getTargetVersion(),
                        "weight", targetW));
        return release;
    }

    @Transactional(rollbackFor = Exception.class)
    public ObservationOutcome evaluateObservation(String releaseId, SloMetricsSnapshot overrideSnapshot) {
        DeployReleaseAggregate release = mustOwnRelease(releaseId);
        if (release.getStatus() != ReleaseStatus.CANARY_OBSERVING) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Release is not in CANARY_OBSERVING status: " + release.getStatus());
        }
        String window = Math.max(1, release.getObservationWindowSec() / 60) + "m";
        SloMetricsSnapshot snapshot = overrideSnapshot != null
                ? overrideSnapshot
                : prometheusPort.queryServiceSlo(release.getServiceName(), window);
        release.recordObservation(snapshot.errorRate(), snapshot.p99Ms(), snapshot.qps());

        SloEvaluationResult eval = sloRollbackPolicy.evaluate(release, snapshot);
        if (eval.breached()) {
            restorePreviousRule(release);
            release.markRolledBack("AUTO-ROLLBACK: " + eval.reason());
            releaseRepository.update(release);
            markLinkedTaskRolledBack(release, eval.reason());
            publishReleaseEvent(release, "release.rolled_back",
                    Map.of("service", release.getServiceName(), "reason", release.getRollbackReason(),
                            "errorRate", snapshot.errorRate(), "p99Ms", snapshot.p99Ms()));
            return new ObservationOutcome(release, snapshot, true, eval.reason());
        }
        releaseRepository.update(release);
        publishReleaseEvent(release, "release.observed",
                Map.of("service", release.getServiceName(), "errorRate", snapshot.errorRate(),
                        "p99Ms", snapshot.p99Ms(), "qps", snapshot.qps(), "source", snapshot.source()));
        return new ObservationOutcome(release, snapshot, false, eval.reason());
    }

    @Transactional(rollbackFor = Exception.class)
    public DeployReleaseAggregate promoteRelease(String releaseId) {
        DeployReleaseAggregate release = mustOwnRelease(releaseId);
        // Validate state transition BEFORE mutating live gateway traffic weights.
        release.promote();
        GatewayGrayRuleSpec promoted = new GatewayGrayRuleSpec(
                release.getServiceName(), "WEIGHTED", "X-Gray-Version",
                Map.of(release.getTargetVersion(), 100),
                release.getTargetVersion(), true);
        gatewayGovernancePort.saveGray(promoted);
        release.setAppliedRuleJson(writeJson(promoted));
        releaseRepository.update(release);
        publishReleaseEvent(release, "release.promoted",
                Map.of("service", release.getServiceName(), "targetVersion", release.getTargetVersion()));
        return release;
    }

    @Transactional(rollbackFor = Exception.class)
    public DeployReleaseAggregate rollbackRelease(String releaseId, String reason) {
        DeployReleaseAggregate release = mustOwnRelease(releaseId);
        String finalReason = (reason == null || reason.isBlank()) ? "Manual rollback" : reason.trim();
        // Validate state transition BEFORE restoring live gateway rule.
        release.markRolledBack(finalReason);
        restorePreviousRule(release);
        releaseRepository.update(release);
        markLinkedTaskRolledBack(release, finalReason);
        publishReleaseEvent(release, "release.rolled_back",
                Map.of("service", release.getServiceName(), "reason", finalReason));
        return release;
    }

    public List<ImDispatchResult> previewImCards(String approvalId) {
        ApprovalGateAggregate gate = approvalRepository.findById(approvalId)
                .orElseThrow(() -> new BizException(AgentErrorCode.APPROVAL_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (gate.getTenantId() != null && !gate.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        ImApprovalNotification notice = buildNotification(gate);
        List<ImDispatchResult> previews = new ArrayList<>();
        for (ImChannelProvider p : ImChannelProvider.values()) {
            String card = imNotifierPort.buildCardPayload(p, notice);
            previews.add(new ImDispatchResult(p, false, true, card, "预览模式（未发送外部请求）"));
        }
        return previews;
    }

    private ImApprovalNotification buildNotification(ApprovalGateAggregate gate) {
        String approveTok = callbackTokenSigner.sign(gate.getId(), "approve", ImCallbackTokenSigner.DEFAULT_TTL_MS);
        String rejectTok = callbackTokenSigner.sign(gate.getId(), "reject", ImCallbackTokenSigner.DEFAULT_TTL_MS);
        String approveUrl = "/api/v1/agent/approvals/im-callback/card?approvalId=" + gate.getId()
                + "&action=approve&token=" + approveTok;
        String rejectUrl = "/api/v1/agent/approvals/im-callback/card?approvalId=" + gate.getId()
                + "&action=reject&token=" + rejectTok;
        return new ImApprovalNotification(gate.getId(), gate.getTaskId(), gate.getToolName(),
                gate.getRiskLevel() == null ? "L2" : gate.getRiskLevel().name(),
                gate.getTitle(), gate.getSummary(), gate.getRollbackPlan(), approveUrl, rejectUrl);
    }

    private void restorePreviousRule(DeployReleaseAggregate release) {
        GatewayGrayRuleSpec fallback = GatewayGrayRuleSpec.off(release.getServiceName());
        String prevJson = release.getPreviousRuleJson();
        if (prevJson != null && !prevJson.isBlank()) {
            try {
                GatewayGrayRuleSpec parsed = objectMapper.readValue(prevJson, GatewayGrayRuleSpec.class);
                if (parsed != null && parsed.service() != null && !parsed.service().isBlank()) {
                    fallback = parsed;
                }
            } catch (Exception e) {
                log.warn("[mate-agent] malformed previousRuleJson for release {}, restoring OFF rule: {}",
                        release.getId(), e.getMessage());
            }
        }
        gatewayGovernancePort.saveGray(fallback);
    }

    private void markLinkedTaskRolledBack(DeployReleaseAggregate release, String reason) {
        if (release.getTaskId() == null || release.getTaskId().isBlank()) {
            return;
        }
        taskRepository.findById(release.getTaskId()).ifPresent(task -> {
            if (!task.getStatus().isTerminal()) {
                try {
                    task.rollback(reason);
                    taskRepository.update(task);
                } catch (Exception ignored) {
                }
            }
        });
    }

    private DeployReleaseAggregate mustOwnRelease(String releaseId) {
        DeployReleaseAggregate release = releaseRepository.findById(releaseId)
                .orElseThrow(() -> new BizException(AgentErrorCode.RELEASE_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (release.getTenantId() != null && !release.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return release;
    }

    private void publishReleaseEvent(DeployReleaseAggregate release, String type, Map<String, Object> payload) {
        String eventKey = (release.getTaskId() != null && !release.getTaskId().isBlank())
                ? release.getTaskId() : release.getId();
        eventPublisher.publish(vip.mate.agent.domain.model.valobj.AgentStreamEvent.of(
                eventKey, type, "deployer-release", "发布专家", payload));
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }
}
