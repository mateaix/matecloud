package vip.mate.agent.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.application.command.KnowledgeAndQuotaService.CreateDocCommand;
import vip.mate.agent.application.command.ScheduledTaskCommandService.CreateScheduleCommand;
import vip.mate.agent.application.query.IAgentProfileQueryService;
import vip.mate.agent.domain.adapter.repository.IControlOpRepository;
import vip.mate.agent.domain.model.aggregate.ControlPlaneOpAggregate;
import vip.mate.agent.domain.model.valobj.ControlPlaneIntent;
import vip.mate.agent.domain.service.ControlPlaneIntentDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ControlOpStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ControlPlaneCommandService {

    private final IControlOpRepository repository;
    private final ControlPlaneIntentDomainService intentService;
    private final IAgentProfileQueryService profileQueryService;
    private final SkillPackageCommandService skillService;
    private final ConnectorCommandService connectorService;
    private final ScheduledTaskCommandService scheduleService;
    private final KnowledgeAndQuotaService knowledgeService;
    private final ObjectMapper objectMapper;

    public record ControlExecuteRequest(String utterance, boolean confirmed) {}

    public ControlPlaneIntent plan(String utterance) {
        return intentService.parse(utterance);
    }

    public List<ControlPlaneOpAggregate> history(int limit) {
        return repository.findByTenant(AgentAuthContext.currentTenantId(), limit);
    }

    @Transactional(rollbackFor = Exception.class)
    public ControlPlaneOpAggregate execute(ControlExecuteRequest req) {
        ControlPlaneIntent intent = intentService.parse(req.utterance());
        ControlOpStatus status;
        String summary;

        if (intent.riskLevel() != ToolRiskLevel.L0 && !req.confirmed()) {
            status = ControlOpStatus.PENDING_APPROVAL;
            summary = "已拦截 " + intent.riskLevel() + " 变更操作，请传入 confirmed=true 二次确认后执行：" + intent.summary();
        } else {
            status = ControlOpStatus.EXECUTED;
            summary = dispatch(intent);
        }

        String paramsJson = "{}";
        try {
            paramsJson = objectMapper.writeValueAsString(intent.params());
        } catch (Exception ignored) {
        }

        ControlPlaneOpAggregate op = ControlPlaneOpAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .operatorId(AgentAuthContext.currentUserId())
                .utterance(req.utterance() == null ? "" : req.utterance())
                .intentAction(intent.action())
                .riskLevel(intent.riskLevel())
                .paramsJson(paramsJson)
                .status(status)
                .resultSummary(summary)
                .build();
        repository.save(op);
        return op;
    }

    private String dispatch(ControlPlaneIntent intent) {
        return switch (intent.action()) {
            case "LIST_EXPERTS" -> "共查询到 " + profileQueryService.list(null, null).size() + " 个专家/团队";
            case "LIST_SKILLS" -> "共查询到 " + skillService.listSkills(null, null).size() + " 个技能包";
            case "LIST_CONNECTORS" -> "共查询到 " + connectorService.listInstances().size() + " 个连接器实例";
            case "CREATE_SCHEDULE" -> {
                var s = scheduleService.create(new CreateScheduleCommand(
                        intent.params().getOrDefault("name", "对话创建巡检"),
                        intent.params().getOrDefault("agentCode", "ops-sre"),
                        intent.params().getOrDefault("cronExpression", "0 9 * * *"),
                        intent.params().getOrDefault("prompt", "巡检平台健康状态"),
                        "SSE"));
                yield "已创建定时任务：" + s.getName() + " (" + s.getId() + ")";
            }
            case "CREATE_KNOWLEDGE" -> {
                var d = knowledgeService.createDoc(new CreateDocCommand(
                        intent.params().getOrDefault("title", "对话沉淀文档"),
                        intent.params().getOrDefault("category", "runbook"),
                        "control-plane",
                        intent.params().getOrDefault("content", ""),
                        "control-plane"));
                yield "已创建知识文档：" + d.getTitle() + " (" + d.getId() + ")";
            }
            default -> intent.summary();
        };
    }
}
