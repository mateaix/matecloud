package vip.mate.agent.application.query;

import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.TaskStatus;

import java.time.LocalDateTime;
import java.util.List;

public interface IAgentTaskQueryService {

    record AgentStepView(
            String id,
            String taskId,
            Integer stepNo,
            String speakerAgentId,
            String speakerName,
            String kind,
            String toolName,
            String riskLevel,
            String inputJson,
            String contentSummary,
            String artifactJson,
            String status,
            Long latencyMs,
            Integer tokenCost,
            LocalDateTime createdAt
    ) {}

    record ApprovalGateView(
            String id,
            String taskId,
            String stepId,
            String agentId,
            String toolName,
            String riskLevel,
            String title,
            String summary,
            String payloadJson,
            String rollbackPlan,
            String status,
            String decidedBy,
            String decisionComment,
            LocalDateTime decidedAt,
            LocalDateTime createdAt
    ) {}

    record AgentTaskView(
            String id,
            String ownerId,
            String ownerName,
            String agentId,
            String agentCode,
            String agentKind,
            String title,
            String goal,
            String mode,
            String hitlPolicy,
            String status,
            String planMarkdown,
            Integer maxSteps,
            Integer currentStep,
            Integer maxRetries,
            Integer retryCount,
            Integer tokenBudget,
            Integer tokensUsed,
            String summary,
            String errorMessage,
            LocalDateTime startedAt,
            LocalDateTime finishedAt,
            LocalDateTime createdAt
    ) {}

    record AgentTaskDetailView(
            AgentTaskView task,
            List<AgentStepView> steps,
            List<ApprovalGateView> approvals
    ) {}

    List<AgentTaskView> listRecent(TaskStatus status, int limit);
    AgentTaskDetailView detail(String taskId);
    List<ApprovalGateView> listApprovals(ApprovalStatus status);
}
