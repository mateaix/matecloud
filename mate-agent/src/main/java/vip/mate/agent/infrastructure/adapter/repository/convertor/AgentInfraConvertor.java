package vip.mate.agent.infrastructure.adapter.repository.convertor;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.infrastructure.dao.po.AgentProfilePO;
import vip.mate.agent.infrastructure.dao.po.AgentStepPO;
import vip.mate.agent.infrastructure.dao.po.AgentTaskPO;
import vip.mate.agent.infrastructure.dao.po.ApprovalGatePO;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;

@Mapper(componentModel = "spring")
public interface AgentInfraConvertor {

    @Mapping(target = "deleted", ignore = true)
    AgentProfilePO toProfilePO(AgentProfileAggregate aggregate);

    AgentProfileAggregate toProfileDomain(AgentProfilePO po);

    @Mapping(target = "deleted", ignore = true)
    AgentTaskPO toTaskPO(AgentTaskAggregate aggregate);

    AgentTaskAggregate toTaskDomain(AgentTaskPO po);

    @Mapping(target = "deleted", ignore = true)
    AgentStepPO toStepPO(AgentStepEntity entity);

    AgentStepEntity toStepDomain(AgentStepPO po);

    @Mapping(target = "deleted", ignore = true)
    ApprovalGatePO toApprovalPO(ApprovalGateAggregate aggregate);

    ApprovalGateAggregate toApprovalDomain(ApprovalGatePO po);

    default String fromAgentKind(AgentKind v) { return v == null ? null : v.name(); }
    default AgentKind toAgentKind(String v) { return v == null ? null : AgentKind.valueOf(v); }

    default String fromRoleType(AgentRoleType v) { return v == null ? null : v.name(); }
    default AgentRoleType toRoleType(String v) { return v == null ? null : AgentRoleType.valueOf(v); }

    default String fromHitlPolicy(HitlPolicy v) { return v == null ? null : v.name(); }
    default HitlPolicy toHitlPolicy(String v) { return v == null ? null : HitlPolicy.valueOf(v); }

    default String fromRiskLevel(ToolRiskLevel v) { return v == null ? null : v.name(); }
    default ToolRiskLevel toRiskLevel(String v) { return v == null ? null : ToolRiskLevel.valueOf(v); }

    default String fromTaskMode(TaskMode v) { return v == null ? null : v.name(); }
    default TaskMode toTaskMode(String v) { return v == null ? null : TaskMode.valueOf(v); }

    default String fromTaskStatus(TaskStatus v) { return v == null ? null : v.name(); }
    default TaskStatus toTaskStatus(String v) { return v == null ? null : TaskStatus.valueOf(v); }

    default String fromStepKind(StepKind v) { return v == null ? null : v.name(); }
    default StepKind toStepKind(String v) { return v == null ? null : StepKind.valueOf(v); }

    default String fromApprovalStatus(ApprovalStatus v) { return v == null ? null : v.name(); }
    default ApprovalStatus toApprovalStatus(String v) { return v == null ? null : ApprovalStatus.valueOf(v); }
}
