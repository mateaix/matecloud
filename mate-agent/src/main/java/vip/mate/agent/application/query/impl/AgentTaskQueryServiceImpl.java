package vip.mate.agent.application.query.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import vip.mate.agent.application.query.IAgentTaskQueryService;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IAgentWorkspaceRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.adapter.repository.ITeamDelegationRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AgentTaskQueryServiceImpl implements IAgentTaskQueryService {

    private final IAgentTaskRepository taskRepository;
    private final IAgentStepRepository stepRepository;
    private final IApprovalGateRepository approvalRepository;
    private final IAgentWorkspaceRepository workspaceRepository;
    private final ITeamDelegationRepository delegationRepository;

    @Override
    public List<AgentTaskView> listRecent(TaskStatus status, int limit) {
        return taskRepository.findRecent(AgentAuthContext.currentTenantId(), null, status, limit)
                .stream().map(this::toTaskView).toList();
    }

    @Override
    public AgentTaskDetailView detail(String taskId) {
        AgentTaskAggregate task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException(AgentErrorCode.TASK_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (task.getTenantId() != null && !task.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        List<AgentStepView> steps = stepRepository.findByTaskId(taskId).stream().map(this::toStepView).toList();
        List<ApprovalGateView> approvals = approvalRepository.findByTaskId(taskId).stream().map(this::toApprovalView).toList();
        AgentWorkspaceView workspace = workspaceRepository.findByTaskId(taskId).map(this::toWorkspaceView).orElse(null);
        List<TeamDelegationView> delegations = delegationRepository.findByTaskId(taskId).stream().map(this::toDelegationView).toList();
        return new AgentTaskDetailView(toTaskView(task), steps, approvals, workspace, delegations);
    }

    @Override
    public List<ApprovalGateView> listApprovals(ApprovalStatus status) {
        return approvalRepository.findByStatus(AgentAuthContext.currentTenantId(), status)
                .stream().map(this::toApprovalView).toList();
    }

    private AgentTaskView toTaskView(AgentTaskAggregate t) {
        return new AgentTaskView(
                t.getId(), t.getOwnerId(), t.getOwnerName(), t.getAgentId(), t.getAgentCode(),
                t.getAgentKind() == null ? null : t.getAgentKind().name(),
                t.getTitle(), t.getGoal(),
                t.getMode() == null ? null : t.getMode().name(),
                t.getHitlPolicy() == null ? null : t.getHitlPolicy().name(),
                t.getStatus() == null ? null : t.getStatus().name(),
                t.getPlanMarkdown(), t.getMaxSteps(), t.getCurrentStep(),
                t.getMaxRetries(), t.getRetryCount(), t.getTokenBudget(), t.getTokensUsed(),
                t.getSummary(), t.getErrorMessage(), t.getStartedAt(), t.getFinishedAt(), t.getCreatedAt()
        );
    }

    private AgentStepView toStepView(AgentStepEntity s) {
        return new AgentStepView(
                s.getId(), s.getTaskId(), s.getStepNo(), s.getSpeakerAgentId(), s.getSpeakerName(),
                s.getKind() == null ? null : s.getKind().name(), s.getToolName(),
                s.getRiskLevel() == null ? null : s.getRiskLevel().name(),
                s.getInputJson(), s.getContentSummary(), s.getArtifactJson(),
                s.getStatus(), s.getLatencyMs(), s.getTokenCost(), s.getCreatedAt()
        );
    }

    private ApprovalGateView toApprovalView(ApprovalGateAggregate g) {
        return new ApprovalGateView(
                g.getId(), g.getTaskId(), g.getStepId(), g.getAgentId(), g.getToolName(),
                g.getRiskLevel() == null ? null : g.getRiskLevel().name(),
                g.getTitle(), g.getSummary(), g.getPayloadJson(), g.getRollbackPlan(),
                g.getStatus() == null ? null : g.getStatus().name(),
                g.getDecidedBy(), g.getDecisionComment(), g.getDecidedAt(), g.getCreatedAt()
        );
    }

    public static AgentWorkspaceView toWorkspaceViewStatic(AgentWorkspaceAggregate w) {
        if (w == null) return null;
        return new AgentWorkspaceView(
                w.getId(), w.getTaskId(), w.getRepoPath(), w.getWorktreePath(), w.getBranchName(),
                w.getBaseRef(), w.getStatus() == null ? null : w.getStatus().name(),
                w.getHandoffStatus() == null ? null : w.getHandoffStatus().name(),
                w.getHandoffOwnerId(), w.getHandoffNote(), w.getPreviewUrl(), w.getLastDiffStat(),
                w.getUpdatedAt()
        );
    }

    private AgentWorkspaceView toWorkspaceView(AgentWorkspaceAggregate w) {
        return toWorkspaceViewStatic(w);
    }

    private TeamDelegationView toDelegationView(TeamDelegationEntity d) {
        return new TeamDelegationView(
                d.getId(), d.getTaskId(), d.getMemberAgentId(), d.getMemberCode(), d.getMemberName(),
                d.getMemberThreadId(), d.getWorkspaceId(),
                d.getAcpBackend() == null ? null : d.getAcpBackend().name(),
                d.getStatus() == null ? null : d.getStatus().name(),
                d.getResultSummary(), d.getLatencyMs(), d.getTokenCost(), d.getErrorMessage(),
                d.getStartedAt(), d.getFinishedAt()
        );
    }
}
