package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.SkillDistillationAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.service.SkillDistillationDomainService;
import vip.mate.agent.types.enums.DistillationStatus;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.base.exception.BizException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillDistillationDomainServiceTest {

    private final SkillDistillationDomainService service = new SkillDistillationDomainService();

    @Test
    void distillsSucceededTaskAndGuardsInvalidStates() {
        AgentTaskAggregate running = AgentTaskAggregate.builder()
                .id("t-1").agentCode("ops-sre").title("诊断").status(TaskStatus.RUNNING).build();
        assertThrows(BizException.class, () -> service.distill(running, List.of()));

        AgentTaskAggregate ok = AgentTaskAggregate.builder()
                .id("task-99887766").agentCode("ops-sre").title("修复网关超时")
                .goal("定位 504 原因并调优超时").status(TaskStatus.SUCCEEDED).build();
        assertThrows(BizException.class, () -> service.distill(ok, List.of()));

        var bp = service.distill(ok, List.of(
                AgentStepEntity.builder().stepNo(1).kind(StepKind.PLAN).contentSummary("排查网关与后端日志").build(),
                AgentStepEntity.builder().stepNo(2).kind(StepKind.TOOL_CALL).toolName("gateway_timeout").contentSummary("调整 timeout=15s").build(),
                AgentStepEntity.builder().stepNo(3).kind(StepKind.MESSAGE).contentSummary("已恢复正常").build()
        ));
        assertTrue(bp.proposedSkillCode().startsWith("auto-ops-sre-"));
        assertTrue(bp.extractedPattern().contains("gateway_timeout"));
        assertTrue(bp.confidence() >= 68);

        SkillDistillationAggregate agg = SkillDistillationAggregate.builder()
                .status(DistillationStatus.CANDIDATE).build();
        agg.markPromoted("s1", "m1");
        assertEquals(DistillationStatus.PROMOTED, agg.getStatus());
        assertThrows(BizException.class, agg::dismiss);
    }
}
