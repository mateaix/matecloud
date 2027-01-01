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

    @Override
    public List<TaskSearchHit> search(String query, int limit) {
        String tenantId = AgentAuthContext.currentTenantId();
        int cap = Math.min(Math.max(limit, 1), 30);
        String kw = query == null ? "" : query.trim();
        if (kw.isBlank()) {
            return taskRepository.findRecent(tenantId, null, null, cap).stream()
                    .map(t -> new TaskSearchHit(
                            t.getId(), t.getTitle(), t.getAgentCode(),
                            t.getStatus() == null ? "" : t.getStatus().name(),
                            null, buildSnippet(t.getSummary() != null ? t.getSummary() : t.getGoal(), ""),
                            t.getFinishedAt() != null ? t.getFinishedAt() : t.getCreatedAt()
                    )).toList();
        }
        java.util.LinkedHashMap<String, TaskSearchHit> hits = new java.util.LinkedHashMap<>();
        List<AgentTaskAggregate> taskMatches = taskRepository.searchByKeyword(tenantId, kw, cap);
        for (AgentTaskAggregate t : taskMatches) {
            String source = firstMatch(kw, t.getSummary(), t.getGoal(), t.getTitle());
            hits.put(t.getId(), new TaskSearchHit(
                    t.getId(), t.getTitle(), t.getAgentCode(),
                    t.getStatus() == null ? "" : t.getStatus().name(),
                    null, buildSnippet(source, kw),
                    t.getFinishedAt() != null ? t.getFinishedAt() : t.getCreatedAt()
            ));
        }
        List<AgentTaskAggregate> recentTasks = taskRepository.findRecent(tenantId, null, null, 80);
        java.util.Map<String, AgentTaskAggregate> taskById = new java.util.HashMap<>();
        List<String> taskIds = new java.util.ArrayList<>();
        for (AgentTaskAggregate t : recentTasks) {
            taskById.put(t.getId(), t);
            taskIds.add(t.getId());
        }
        if (!taskIds.isEmpty()) {
            List<AgentStepEntity> stepMatches = stepRepository.searchByTaskIdsAndKeyword(taskIds, kw, cap * 3);
            for (AgentStepEntity s : stepMatches) {
                if (hits.containsKey(s.getTaskId())) continue;
                AgentTaskAggregate t = taskById.get(s.getTaskId());
                if (t == null) continue;
                hits.put(t.getId(), new TaskSearchHit(
                        t.getId(), t.getTitle(), t.getAgentCode(),
                        t.getStatus() == null ? "" : t.getStatus().name(),
                        s.getId(), buildSnippet(s.getContentSummary(), kw),
                        s.getCreatedAt() != null ? s.getCreatedAt() : t.getCreatedAt()
                ));
                if (hits.size() >= cap) break;
            }
        }
        return hits.values().stream().limit(cap).toList();
    }

    private String firstMatch(String kw, String... candidates) {
        String lowerKw = kw.toLowerCase();
        for (String c : candidates) {
            if (c != null && c.toLowerCase().contains(lowerKw)) return c;
        }
        for (String c : candidates) {
            if (c != null && !c.isBlank()) return c;
        }
        return "";
    }

    private String buildSnippet(String text, String kw) {
        if (text == null || text.isBlank()) return "";
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= 160) return clean;
        if (kw != null && !kw.isBlank()) {
            int idx = clean.toLowerCase().indexOf(kw.toLowerCase());
            if (idx >= 0) {
                int start = Math.max(0, idx - 40);
                int end = Math.min(clean.length(), start + 160);
                return (start > 0 ? "..." : "") + clean.substring(start, end) + (end < clean.length() ? "..." : "");
            }
        }
        return clean.substring(0, 160) + "...";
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
