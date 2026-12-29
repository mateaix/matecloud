package vip.mate.agent.infrastructure.adapter.repository.convertor;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import vip.mate.agent.domain.model.aggregate.AcpInboundSessionAggregate;
import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.aggregate.AgentPluginAggregate;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.aggregate.BridgePeerAggregate;
import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.aggregate.ConsoleThemeAggregate;
import vip.mate.agent.domain.model.aggregate.ControlPlaneOpAggregate;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;
import vip.mate.agent.domain.model.aggregate.ImInboundMessageAggregate;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;
import vip.mate.agent.domain.model.aggregate.RemoteDeviceAggregate;
import vip.mate.agent.domain.model.aggregate.ScheduledAgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate;
import vip.mate.agent.domain.model.aggregate.SkillDistillationAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.aggregate.SreIncidentAggregate;
import vip.mate.agent.domain.model.aggregate.TenantQuotaAggregate;
import vip.mate.agent.domain.model.aggregate.TerminalSessionAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;
import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.domain.model.entity.UsageLedgerEntry;
import vip.mate.agent.infrastructure.dao.po.AcpInboundSessionPO;
import vip.mate.agent.infrastructure.dao.po.AgentAttachmentPO;
import vip.mate.agent.infrastructure.dao.po.AgentMemoryPO;
import vip.mate.agent.infrastructure.dao.po.AgentPluginPO;
import vip.mate.agent.infrastructure.dao.po.AgentProfilePO;
import vip.mate.agent.infrastructure.dao.po.AgentProjectPO;
import vip.mate.agent.infrastructure.dao.po.AgentSkillBindingPO;
import vip.mate.agent.infrastructure.dao.po.AgentStepPO;
import vip.mate.agent.infrastructure.dao.po.AgentTaskPO;
import vip.mate.agent.infrastructure.dao.po.AgentWorkspacePO;
import vip.mate.agent.infrastructure.dao.po.ApprovalGatePO;
import vip.mate.agent.infrastructure.dao.po.BridgePeerPO;
import vip.mate.agent.infrastructure.dao.po.BrowserActionPO;
import vip.mate.agent.infrastructure.dao.po.BrowserSessionPO;
import vip.mate.agent.infrastructure.dao.po.ConnectorInstancePO;
import vip.mate.agent.infrastructure.dao.po.ConsoleThemePO;
import vip.mate.agent.infrastructure.dao.po.ControlPlaneOpPO;
import vip.mate.agent.infrastructure.dao.po.DeployReleasePO;
import vip.mate.agent.infrastructure.dao.po.EdgeRunnerNodePO;
import vip.mate.agent.infrastructure.dao.po.ImInboundMessagePO;
import vip.mate.agent.infrastructure.dao.po.KnowledgeDocPO;
import vip.mate.agent.infrastructure.dao.po.LlmProviderPO;
import vip.mate.agent.infrastructure.dao.po.ManagedAgentPoolPO;
import vip.mate.agent.infrastructure.dao.po.ProjectMemberPO;
import vip.mate.agent.infrastructure.dao.po.RemoteDevicePO;
import vip.mate.agent.infrastructure.dao.po.ScheduledAgentTaskPO;
import vip.mate.agent.infrastructure.dao.po.SecurityAuditPO;
import vip.mate.agent.infrastructure.dao.po.SkillDistillationPO;
import vip.mate.agent.infrastructure.dao.po.SkillPackagePO;
import vip.mate.agent.infrastructure.dao.po.SreIncidentPO;
import vip.mate.agent.infrastructure.dao.po.TeamDelegationPO;
import vip.mate.agent.infrastructure.dao.po.TenantQuotaPO;
import vip.mate.agent.infrastructure.dao.po.TerminalSessionPO;
import vip.mate.agent.infrastructure.dao.po.UsageLedgerPO;
import vip.mate.agent.types.enums.AcpBackendType;
import vip.mate.agent.types.enums.AcpSessionStatus;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.AttachmentStatus;
import vip.mate.agent.types.enums.AuditSeverity;
import vip.mate.agent.types.enums.BridgePeerStatus;
import vip.mate.agent.types.enums.BrowserActionType;
import vip.mate.agent.types.enums.BrowserSessionStatus;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorAuthStatus;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.agent.types.enums.ControlOpStatus;
import vip.mate.agent.types.enums.DelegationStatus;
import vip.mate.agent.types.enums.DevicePlatform;
import vip.mate.agent.types.enums.DeviceStatus;
import vip.mate.agent.types.enums.DistillationStatus;
import vip.mate.agent.types.enums.HandoffStatus;
import vip.mate.agent.types.enums.HealthStatus;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.ImInboundChannel;
import vip.mate.agent.types.enums.ImInboundStatus;
import vip.mate.agent.types.enums.IncidentStatus;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.agent.types.enums.PluginStatus;
import vip.mate.agent.types.enums.PoolStatus;
import vip.mate.agent.types.enums.ProjectMemberType;
import vip.mate.agent.types.enums.ProjectRole;
import vip.mate.agent.types.enums.ProjectStatus;
import vip.mate.agent.types.enums.ReleaseStatus;
import vip.mate.agent.types.enums.ResourceShareScope;
import vip.mate.agent.types.enums.RunnerStatus;
import vip.mate.agent.types.enums.ScheduleStatus;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.TerminalSessionStatus;
import vip.mate.agent.types.enums.ThemeMode;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.enums.WorkspaceStatus;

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

    @Mapping(target = "deleted", ignore = true)
    AgentWorkspacePO toWorkspacePO(AgentWorkspaceAggregate aggregate);

    AgentWorkspaceAggregate toWorkspaceDomain(AgentWorkspacePO po);

    @Mapping(target = "deleted", ignore = true)
    TeamDelegationPO toDelegationPO(TeamDelegationEntity entity);

    TeamDelegationEntity toDelegationDomain(TeamDelegationPO po);

    @Mapping(target = "deleted", ignore = true)
    DeployReleasePO toReleasePO(DeployReleaseAggregate aggregate);

    DeployReleaseAggregate toReleaseDomain(DeployReleasePO po);

    @Mapping(target = "deleted", ignore = true)
    EdgeRunnerNodePO toRunnerPO(EdgeRunnerNodeAggregate aggregate);

    EdgeRunnerNodeAggregate toRunnerDomain(EdgeRunnerNodePO po);

    @Mapping(target = "deleted", ignore = true)
    SreIncidentPO toIncidentPO(SreIncidentAggregate aggregate);

    SreIncidentAggregate toIncidentDomain(SreIncidentPO po);

    @Mapping(target = "deleted", ignore = true)
    KnowledgeDocPO toKnowledgePO(KnowledgeDocEntity entity);

    KnowledgeDocEntity toKnowledgeDomain(KnowledgeDocPO po);

    @Mapping(target = "deleted", ignore = true)
    TenantQuotaPO toQuotaPO(TenantQuotaAggregate aggregate);

    TenantQuotaAggregate toQuotaDomain(TenantQuotaPO po);

    @Mapping(target = "deleted", ignore = true)
    ScheduledAgentTaskPO toSchedulePO(ScheduledAgentTaskAggregate aggregate);

    ScheduledAgentTaskAggregate toScheduleDomain(ScheduledAgentTaskPO po);

    @Mapping(target = "deleted", ignore = true)
    AgentMemoryPO toMemoryPO(AgentMemoryAggregate aggregate);

    AgentMemoryAggregate toMemoryDomain(AgentMemoryPO po);

    @Mapping(target = "deleted", ignore = true)
    SkillPackagePO toSkillPO(SkillPackageAggregate aggregate);

    SkillPackageAggregate toSkillDomain(SkillPackagePO po);

    @Mapping(target = "deleted", ignore = true)
    AgentSkillBindingPO toSkillBindingPO(AgentSkillBindingEntity entity);

    AgentSkillBindingEntity toSkillBindingDomain(AgentSkillBindingPO po);

    @Mapping(target = "deleted", ignore = true)
    ConnectorInstancePO toConnectorPO(ConnectorInstanceAggregate aggregate);

    ConnectorInstanceAggregate toConnectorDomain(ConnectorInstancePO po);

    @Mapping(target = "deleted", ignore = true)
    BridgePeerPO toBridgePeerPO(BridgePeerAggregate aggregate);

    BridgePeerAggregate toBridgePeerDomain(BridgePeerPO po);

    @Mapping(target = "deleted", ignore = true)
    AgentProjectPO toProjectPO(AgentProjectAggregate aggregate);

    AgentProjectAggregate toProjectDomain(AgentProjectPO po);

    @Mapping(target = "deleted", ignore = true)
    ProjectMemberPO toProjectMemberPO(ProjectMemberEntity entity);

    ProjectMemberEntity toProjectMemberDomain(ProjectMemberPO po);

    @Mapping(target = "deleted", ignore = true)
    SkillDistillationPO toDistillationPO(SkillDistillationAggregate aggregate);

    SkillDistillationAggregate toDistillationDomain(SkillDistillationPO po);

    @Mapping(target = "deleted", ignore = true)
    BrowserSessionPO toBrowserSessionPO(BrowserSessionAggregate aggregate);

    BrowserSessionAggregate toBrowserSessionDomain(BrowserSessionPO po);

    @Mapping(target = "deleted", ignore = true)
    BrowserActionPO toBrowserActionPO(BrowserActionEntity entity);

    BrowserActionEntity toBrowserActionDomain(BrowserActionPO po);

    @Mapping(target = "deleted", ignore = true)
    TerminalSessionPO toTerminalSessionPO(TerminalSessionAggregate aggregate);

    TerminalSessionAggregate toTerminalSessionDomain(TerminalSessionPO po);

    @Mapping(target = "deleted", ignore = true)
    RemoteDevicePO toDevicePO(RemoteDeviceAggregate aggregate);

    RemoteDeviceAggregate toDeviceDomain(RemoteDevicePO po);

    @Mapping(target = "deleted", ignore = true)
    AgentPluginPO toPluginPO(AgentPluginAggregate aggregate);

    AgentPluginAggregate toPluginDomain(AgentPluginPO po);

    @Mapping(target = "deleted", ignore = true)
    ConsoleThemePO toThemePO(ConsoleThemeAggregate aggregate);

    ConsoleThemeAggregate toThemeDomain(ConsoleThemePO po);

    @Mapping(target = "deleted", ignore = true)
    AcpInboundSessionPO toAcpSessionPO(AcpInboundSessionAggregate aggregate);

    AcpInboundSessionAggregate toAcpSessionDomain(AcpInboundSessionPO po);

    @Mapping(target = "deleted", ignore = true)
    ManagedAgentPoolPO toPoolPO(ManagedAgentPoolAggregate aggregate);

    ManagedAgentPoolAggregate toPoolDomain(ManagedAgentPoolPO po);

    @Mapping(target = "deleted", ignore = true)
    ImInboundMessagePO toImInboundPO(ImInboundMessageAggregate aggregate);

    ImInboundMessageAggregate toImInboundDomain(ImInboundMessagePO po);

    @Mapping(target = "deleted", ignore = true)
    UsageLedgerPO toUsagePO(UsageLedgerEntry entry);

    UsageLedgerEntry toUsageDomain(UsageLedgerPO po);

    @Mapping(target = "deleted", ignore = true)
    AgentAttachmentPO toAttachmentPO(AgentAttachmentAggregate aggregate);

    AgentAttachmentAggregate toAttachmentDomain(AgentAttachmentPO po);

    @Mapping(target = "deleted", ignore = true)
    ControlPlaneOpPO toControlOpPO(ControlPlaneOpAggregate aggregate);

    ControlPlaneOpAggregate toControlOpDomain(ControlPlaneOpPO po);

    @Mapping(target = "deleted", ignore = true)
    SecurityAuditPO toSecurityAuditPO(SecurityAuditAggregate aggregate);

    SecurityAuditAggregate toSecurityAuditDomain(SecurityAuditPO po);

    @Mapping(target = "deleted", ignore = true)
    LlmProviderPO toLlmProviderPO(LlmProviderAggregate aggregate);

    LlmProviderAggregate toLlmProviderDomain(LlmProviderPO po);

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

    default String fromWorkspaceStatus(WorkspaceStatus v) { return v == null ? null : v.name(); }
    default WorkspaceStatus toWorkspaceStatus(String v) { return v == null ? null : WorkspaceStatus.valueOf(v); }

    default String fromHandoffStatus(HandoffStatus v) { return v == null ? null : v.name(); }
    default HandoffStatus toHandoffStatus(String v) { return v == null ? null : HandoffStatus.valueOf(v); }

    default String fromDelegationStatus(DelegationStatus v) { return v == null ? null : v.name(); }
    default DelegationStatus toDelegationStatus(String v) { return v == null ? null : DelegationStatus.valueOf(v); }

    default String fromAcpBackendType(AcpBackendType v) { return v == null ? null : v.name(); }
    default AcpBackendType toAcpBackendType(String v) { return v == null ? null : AcpBackendType.valueOf(v); }

    default String fromReleaseStatus(ReleaseStatus v) { return v == null ? null : v.name(); }
    default ReleaseStatus toReleaseStatus(String v) { return v == null ? null : ReleaseStatus.valueOf(v); }

    default String fromRunnerStatus(RunnerStatus v) { return v == null ? null : v.name(); }
    default RunnerStatus toRunnerStatus(String v) { return v == null ? null : RunnerStatus.valueOf(v); }

    default String fromIncidentStatus(IncidentStatus v) { return v == null ? null : v.name(); }
    default IncidentStatus toIncidentStatus(String v) { return v == null ? null : IncidentStatus.valueOf(v); }

    default String fromScheduleStatus(ScheduleStatus v) { return v == null ? null : v.name(); }
    default ScheduleStatus toScheduleStatus(String v) { return v == null ? null : ScheduleStatus.valueOf(v); }

    default String fromMemoryTier(MemoryTier v) { return v == null ? null : v.name(); }
    default MemoryTier toMemoryTier(String v) { return v == null ? null : MemoryTier.valueOf(v); }

    default String fromResourceShareScope(ResourceShareScope v) { return v == null ? null : v.name(); }
    default ResourceShareScope toResourceShareScope(String v) { return v == null ? null : ResourceShareScope.valueOf(v); }

    default String fromConnectorAuthKind(ConnectorAuthKind v) { return v == null ? null : v.name(); }
    default ConnectorAuthKind toConnectorAuthKind(String v) { return v == null || v.isBlank() ? null : ConnectorAuthKind.valueOf(v); }

    default String fromConnectorMcpMode(ConnectorMcpMode v) { return v == null ? null : v.name(); }
    default ConnectorMcpMode toConnectorMcpMode(String v) { return v == null || v.isBlank() ? null : ConnectorMcpMode.valueOf(v); }

    default String fromConnectorTransportType(ConnectorTransportType v) { return v == null ? null : v.name(); }
    default ConnectorTransportType toConnectorTransportType(String v) { return v == null || v.isBlank() ? null : ConnectorTransportType.valueOf(v); }

    default String fromConnectorVisibility(ConnectorVisibility v) { return v == null ? null : v.name(); }
    default ConnectorVisibility toConnectorVisibility(String v) { return v == null || v.isBlank() ? null : ConnectorVisibility.valueOf(v); }

    default String fromConnectorAuthStatus(ConnectorAuthStatus v) { return v == null ? null : v.name(); }
    default ConnectorAuthStatus toConnectorAuthStatus(String v) { return v == null || v.isBlank() ? null : ConnectorAuthStatus.valueOf(v); }

    default String fromBridgePeerStatus(BridgePeerStatus v) { return v == null ? null : v.name(); }
    default BridgePeerStatus toBridgePeerStatus(String v) { return v == null ? null : BridgePeerStatus.valueOf(v); }

    default String fromProjectStatus(ProjectStatus v) { return v == null ? null : v.name(); }
    default ProjectStatus toProjectStatus(String v) { return v == null ? null : ProjectStatus.valueOf(v); }

    default String fromProjectMemberType(ProjectMemberType v) { return v == null ? null : v.name(); }
    default ProjectMemberType toProjectMemberType(String v) { return v == null ? null : ProjectMemberType.valueOf(v); }

    default String fromProjectRole(ProjectRole v) { return v == null ? null : v.name(); }
    default ProjectRole toProjectRole(String v) { return v == null ? null : ProjectRole.valueOf(v); }

    default String fromDistillationStatus(DistillationStatus v) { return v == null ? null : v.name(); }
    default DistillationStatus toDistillationStatus(String v) { return v == null ? null : DistillationStatus.valueOf(v); }

    default String fromBrowserSessionStatus(BrowserSessionStatus v) { return v == null ? null : v.name(); }
    default BrowserSessionStatus toBrowserSessionStatus(String v) { return v == null ? null : BrowserSessionStatus.valueOf(v); }

    default String fromBrowserActionType(BrowserActionType v) { return v == null ? null : v.name(); }
    default BrowserActionType toBrowserActionType(String v) { return v == null ? null : BrowserActionType.valueOf(v); }

    default String fromTerminalSessionStatus(TerminalSessionStatus v) { return v == null ? null : v.name(); }
    default TerminalSessionStatus toTerminalSessionStatus(String v) { return v == null ? null : TerminalSessionStatus.valueOf(v); }

    default String fromDevicePlatform(DevicePlatform v) { return v == null ? null : v.name(); }
    default DevicePlatform toDevicePlatform(String v) { return v == null ? null : DevicePlatform.valueOf(v); }

    default String fromDeviceStatus(DeviceStatus v) { return v == null ? null : v.name(); }
    default DeviceStatus toDeviceStatus(String v) { return v == null ? null : DeviceStatus.valueOf(v); }

    default String fromPluginStatus(PluginStatus v) { return v == null ? null : v.name(); }
    default PluginStatus toPluginStatus(String v) { return v == null ? null : PluginStatus.valueOf(v); }

    default String fromThemeMode(ThemeMode v) { return v == null ? null : v.name(); }
    default ThemeMode toThemeMode(String v) { return v == null ? null : ThemeMode.valueOf(v); }

    default String fromAcpSessionStatus(AcpSessionStatus v) { return v == null ? null : v.name(); }
    default AcpSessionStatus toAcpSessionStatus(String v) { return v == null ? null : AcpSessionStatus.valueOf(v); }

    default String fromPoolStatus(PoolStatus v) { return v == null ? null : v.name(); }
    default PoolStatus toPoolStatus(String v) { return v == null ? null : PoolStatus.valueOf(v); }

    default String fromHealthStatus(HealthStatus v) { return v == null ? null : v.name(); }
    default HealthStatus toHealthStatus(String v) { return v == null ? null : HealthStatus.valueOf(v); }

    default String fromImInboundChannel(ImInboundChannel v) { return v == null ? null : v.name(); }
    default ImInboundChannel toImInboundChannel(String v) { return v == null ? null : ImInboundChannel.valueOf(v); }

    default String fromImInboundStatus(ImInboundStatus v) { return v == null ? null : v.name(); }
    default ImInboundStatus toImInboundStatus(String v) { return v == null ? null : ImInboundStatus.valueOf(v); }

    default String fromAttachmentStatus(AttachmentStatus v) { return v == null ? null : v.name(); }
    default AttachmentStatus toAttachmentStatus(String v) { return v == null ? null : AttachmentStatus.valueOf(v); }

    default String fromControlOpStatus(ControlOpStatus v) { return v == null ? null : v.name(); }
    default ControlOpStatus toControlOpStatus(String v) { return v == null ? null : ControlOpStatus.valueOf(v); }

    default String fromAuditSeverity(AuditSeverity v) { return v == null ? null : v.name(); }
    default AuditSeverity toAuditSeverity(String v) { return v == null ? null : AuditSeverity.valueOf(v); }

    default String fromLlmProtocol(LlmProtocol v) { return v == null ? null : v.name(); }
    default LlmProtocol toLlmProtocol(String v) { return v == null ? null : LlmProtocol.valueOf(v); }

    default String fromLlmPurpose(LlmPurpose v) { return v == null ? null : v.name(); }
    default LlmPurpose toLlmPurpose(String v) { return v == null ? null : LlmPurpose.valueOf(v); }
}
