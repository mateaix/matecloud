package vip.mate.agent.domain.model.aggregate;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;

/**
 * Autonomous task state machine aggregate root.
 *
 * <p>Enforces valid lifecycle transitions plus step/retry/token budgets so
 * runaway agent loops fail deterministically.</p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class AgentTaskAggregate extends BaseEntity {

    private String tenantId;
    private String ownerId;
    private String ownerName;
    private String agentId;
    private String agentCode;
    private AgentKind agentKind;
    private String title;
    private String goal;
    private String threadId;
    private TaskMode mode;
    private HitlPolicy hitlPolicy;

    @Setter(AccessLevel.NONE)
    private TaskStatus status;

    private String planMarkdown;
    private Integer maxSteps;
    private Integer currentStep;
    private Integer maxRetries;
    private Integer retryCount;
    private Integer tokenBudget;
    private Integer tokensUsed;
    private String summary;
    private String errorMessage;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;

    public static AgentTaskAggregate create(String id, String tenantId, String ownerId, String ownerName,
                                            AgentProfileAggregate profile, String title, String goal,
                                            TaskMode mode, HitlPolicy hitlPolicy) {
        TaskMode resolvedMode = mode == null ? TaskMode.PLAN : mode;
        HitlPolicy resolvedPolicy = hitlPolicy != null ? hitlPolicy : profile.getHitlPolicy();
        boolean isChat = resolvedMode == TaskMode.CHAT;
        TaskStatus initial = (!isChat && (resolvedMode == TaskMode.PLAN || resolvedPolicy == HitlPolicy.PLAN_FIRST))
                ? TaskStatus.PLANNING : TaskStatus.RUNNING;
        return AgentTaskAggregate.builder()
                .id(id)
                .tenantId(tenantId)
                .ownerId(ownerId)
                .ownerName(ownerName)
                .agentId(profile.getId())
                .agentCode(profile.getCode())
                .agentKind(profile.getKind())
                .title(title == null || title.isBlank() ? truncate(goal, 80) : title)
                .goal(goal)
                .threadId(id)
                .mode(resolvedMode)
                .hitlPolicy(resolvedPolicy)
                .status(initial)
                .maxSteps(isChat ? 80 : 20)
                .currentStep(0)
                .maxRetries(3)
                .retryCount(0)
                .tokenBudget(isChat ? 128000 : 64000)
                .tokensUsed(0)
                .startedAt(LocalDateTime.now())
                .build();
    }

    public void proposePlan(String planMarkdown) {
        if (status != TaskStatus.PLANNING && status != TaskStatus.RUNNING) {
            throw invalidTransition("proposePlan");
        }
        this.planMarkdown = planMarkdown;
        this.status = TaskStatus.WAITING_APPROVAL;
    }

    public void approvePlan() {
        if (status != TaskStatus.WAITING_APPROVAL && status != TaskStatus.PLANNING) {
            throw invalidTransition("approvePlan");
        }
        this.status = TaskStatus.RUNNING;
    }

    public void startRunning() {
        if (status == null || status.isTerminal()) {
            throw invalidTransition("startRunning");
        }
        this.status = TaskStatus.RUNNING;
        if (this.startedAt == null) {
            this.startedAt = LocalDateTime.now();
        }
    }

    public void pauseForApproval() {
        if (status != TaskStatus.RUNNING && status != TaskStatus.PLANNING && status != TaskStatus.VERIFYING) {
            throw invalidTransition("pauseForApproval");
        }
        this.status = TaskStatus.WAITING_APPROVAL;
    }

    public void resumeAfterApproval() {
        if (status != TaskStatus.WAITING_APPROVAL) {
            throw invalidTransition("resumeAfterApproval");
        }
        this.status = TaskStatus.RUNNING;
    }

    public void enterVerifying() {
        if (status != TaskStatus.RUNNING) {
            throw invalidTransition("enterVerifying");
        }
        this.status = TaskStatus.VERIFYING;
    }

    public void succeed(String summary) {
        if (status.isTerminal()) {
            throw invalidTransition("succeed");
        }
        this.status = TaskStatus.SUCCEEDED;
        this.summary = summary;
        this.finishedAt = LocalDateTime.now();
    }

    public void fail(String errorMessage) {
        if (status.isTerminal()) {
            throw invalidTransition("fail");
        }
        this.status = TaskStatus.FAILED;
        this.errorMessage = errorMessage;
        this.finishedAt = LocalDateTime.now();
    }

    public void cancel() {
        if (status.isTerminal()) {
            throw invalidTransition("cancel");
        }
        this.status = TaskStatus.CANCELLED;
        this.finishedAt = LocalDateTime.now();
    }

    public void rollback(String reason) {
        if (status != TaskStatus.RUNNING && status != TaskStatus.VERIFYING && status != TaskStatus.FAILED) {
            throw invalidTransition("rollback");
        }
        this.status = TaskStatus.ROLLED_BACK;
        this.errorMessage = reason;
        this.finishedAt = LocalDateTime.now();
    }

    public void reopenForFollowUp() {
        if (status != TaskStatus.SUCCEEDED) {
            throw invalidTransition("reopenForFollowUp");
        }
        this.status = TaskStatus.RUNNING;
        this.finishedAt = null;
    }

    public void rename(String newTitle) {
        if (newTitle == null || newTitle.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Task title cannot be blank");
        }
        this.title = truncate(newTitle, 80);
    }

    public int consumeStep(int tokenCost) {
        int nextStep = (currentStep == null ? 0 : currentStep) + 1;
        int limitSteps = maxSteps == null ? 20 : maxSteps;
        if (nextStep > limitSteps) {
            throw new BizException(AgentErrorCode.BUDGET_EXCEEDED.getCode(),
                    "Step budget exceeded: " + nextStep + "/" + limitSteps);
        }
        int nextTokens = (tokensUsed == null ? 0 : tokensUsed) + Math.max(0, tokenCost);
        int limitTokens = tokenBudget == null ? 64000 : tokenBudget;
        if (nextTokens > limitTokens) {
            throw new BizException(AgentErrorCode.BUDGET_EXCEEDED.getCode(),
                    "Token budget exceeded: " + nextTokens + "/" + limitTokens);
        }
        this.currentStep = nextStep;
        this.tokensUsed = nextTokens;
        return nextStep;
    }

    public void recordRetry() {
        int next = (retryCount == null ? 0 : retryCount) + 1;
        int max = maxRetries == null ? 3 : maxRetries;
        if (next > max) {
            throw new BizException(AgentErrorCode.BUDGET_EXCEEDED.getCode(),
                    "Retry limit exceeded: " + next + "/" + max);
        }
        this.retryCount = next;
    }

    private BizException invalidTransition(String action) {
        return new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                "Cannot " + action + " when task is " + status);
    }

    private static String truncate(String s, int max) {
        if (s == null || s.isBlank()) return "New Agent Task";
        String trimmed = s.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
