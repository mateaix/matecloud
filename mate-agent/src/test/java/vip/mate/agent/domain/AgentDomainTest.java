package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.service.ToolGovernanceDomainService;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentDomainTest {

    @Test
    void teamHostEnforcesMinimumMembersAndBlocksExecutionTools() {
        AgentProfileAggregate team = AgentProfileAggregate.create(
                "0", "dev-team", "Dev Team", AgentKind.TEAM, AgentRoleType.GENERAL,
                HitlPolicy.PLAN_FIRST, ToolRiskLevel.L2);

        assertThatThrownBy(() -> team.validateTeamConstraints(List.of("coder"), AgentProfileAggregate.DEFAULT_TEAM_HOST_TOOLS))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("at least 2");

        assertThatThrownBy(() -> team.validateTeamConstraints(List.of("coder", "dev-team"), AgentProfileAggregate.DEFAULT_TEAM_HOST_TOOLS))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("itself");

        assertThatThrownBy(() -> team.validateTeamConstraints(List.of("coder", "tester"), List.of("shell_exec")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("shell_exec");

        team.validateTeamConstraints(List.of("coder", "tester"), AgentProfileAggregate.DEFAULT_TEAM_HOST_TOOLS);
    }

    @Test
    void taskStateMachineAndBudgetsAreEnforced() {
        AgentProfileAggregate profile = AgentProfileAggregate.create(
                "0", "ops", "Ops", AgentKind.EXPERT, AgentRoleType.OPS,
                HitlPolicy.PLAN_FIRST, ToolRiskLevel.L2);
        AgentTaskAggregate task = AgentTaskAggregate.create(
                "t-1", "0", "u-1", "rex", profile, "Diagnose", "Check errors",
                TaskMode.PLAN, HitlPolicy.PLAN_FIRST);
        assertThat(task.getStatus()).isEqualTo(TaskStatus.PLANNING);

        task.proposePlan("1. Inspect\n2. Report");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.WAITING_APPROVAL);

        task.approvePlan();
        assertThat(task.getStatus()).isEqualTo(TaskStatus.RUNNING);

        task.setMaxSteps(2);
        task.consumeStep(100);
        task.consumeStep(100);
        assertThatThrownBy(() -> task.consumeStep(100))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("Step budget exceeded");

        task.succeed("All green");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCEEDED);
        assertThatThrownBy(task::cancel).isInstanceOf(BizException.class);
    }

    @Test
    void governanceAndApprovalEnforceRiskLevels() {
        ToolGovernanceDomainService gov = new ToolGovernanceDomainService();
        assertThat(gov.requiresApproval(ToolRiskLevel.L0, HitlPolicy.STRICT, "platform_status", Set.of())).isFalse();
        assertThat(gov.requiresApproval(ToolRiskLevel.L1, HitlPolicy.AUTO, "gateway_gray_preview", Set.of())).isFalse();
        assertThat(gov.requiresApproval(ToolRiskLevel.L1, HitlPolicy.STRICT, "gateway_gray_preview", Set.of())).isTrue();
        assertThat(gov.requiresApproval(ToolRiskLevel.L1, HitlPolicy.STRICT, "gateway_gray_preview", Set.of("gateway_gray_preview"))).isFalse();
        assertThat(gov.requiresApproval(ToolRiskLevel.L2, HitlPolicy.AUTO, "gateway_gray_apply", Set.of("gateway_gray_apply"))).isTrue();

        ApprovalGateAggregate l2 = ApprovalGateAggregate.createPending(
                "a-1", "0", "t-1", "s-1", "ops", "gateway_gray_apply",
                ToolRiskLevel.L2, "Apply gray", "summary", "{}", "rollback");
        assertThatThrownBy(() -> l2.approve("u-1", "allow forever", true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("session-wide");
        l2.approve("u-1", "approved once", false);
        assertThat(l2.getStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThatThrownBy(() -> l2.reject("u-2", "too late"))
                .isInstanceOf(BizException.class);
    }
}
