package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.HandoffStatus;
import vip.mate.agent.types.enums.WorkspaceStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.util.regex.Pattern;

/**
 * Isolated Git worktree workspace owned by one task and shared across parallel
 * members of a team delegation.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class AgentWorkspaceAggregate extends BaseEntity {

    private static final Pattern SAFE_BRANCH = Pattern.compile("^[a-zA-Z0-9._/-]+$");
    private static final Pattern SAFE_BASE_REF = Pattern.compile("^[a-zA-Z0-9._/^~-]+$");

    private String tenantId;
    private String taskId;
    private String repoPath;
    private String worktreePath;
    private String branchName;
    private String baseRef;
    private WorkspaceStatus status;
    private HandoffStatus handoffStatus;
    private String handoffOwnerId;
    private String handoffNote;
    private String previewUrl;
    private String lastDiffStat;

    public static AgentWorkspaceAggregate create(String id, String tenantId, String taskId,
                                                 String repoPath, String branchName, String baseRef) {
        validateBranchName(branchName);
        String resolvedBase = (baseRef == null || baseRef.isBlank()) ? "HEAD" : baseRef.trim();
        validateBaseRef(resolvedBase);
        return AgentWorkspaceAggregate.builder()
                .id(id)
                .tenantId(tenantId)
                .taskId(taskId)
                .repoPath(repoPath)
                .branchName(branchName)
                .baseRef(resolvedBase)
                .status(WorkspaceStatus.PROVISIONING)
                .handoffStatus(HandoffStatus.AGENT_CONTROL)
                .build();
    }

    public void markReady(String worktreePath, String branchName) {
        validateBranchName(branchName);
        this.worktreePath = worktreePath;
        this.branchName = branchName;
        this.status = WorkspaceStatus.READY;
    }

    public void markDirty(String diffStat) {
        if (this.status == WorkspaceStatus.CLEANED) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Cannot mark cleaned workspace as dirty");
        }
        this.lastDiffStat = diffStat;
        this.status = WorkspaceStatus.DIRTY;
    }

    public void takeOver(String userId, String note, String previewUrl) {
        if (this.status == WorkspaceStatus.CLEANED || this.status == WorkspaceStatus.FAILED) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Cannot take over workspace in status: " + this.status);
        }
        this.handoffStatus = HandoffStatus.USER_CONTROL;
        this.handoffOwnerId = userId;
        this.handoffNote = note;
        if (previewUrl != null && !previewUrl.isBlank()) {
            this.previewUrl = previewUrl.trim();
        }
    }

    public void resumeToAgent(String note) {
        if (this.status == WorkspaceStatus.CLEANED || this.status == WorkspaceStatus.FAILED) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Cannot resume workspace in status: " + this.status);
        }
        this.handoffStatus = HandoffStatus.RESUMED;
        if (note != null && !note.isBlank()) {
            this.handoffNote = note.trim();
        }
    }

    public void markCleaned() {
        this.status = WorkspaceStatus.CLEANED;
    }

    public void markFailed(String reason) {
        this.status = WorkspaceStatus.FAILED;
        this.lastDiffStat = reason;
    }

    public static void validateBranchName(String branchName) {
        if (branchName == null || branchName.isBlank()
                || branchName.startsWith("-")
                || branchName.contains("..")
                || !SAFE_BRANCH.matcher(branchName).matches()) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Unsafe branch name: " + branchName);
        }
    }

    public static void validateBaseRef(String baseRef) {
        if (baseRef == null || baseRef.isBlank()
                || baseRef.startsWith("-")
                || baseRef.contains("..")
                || !SAFE_BASE_REF.matcher(baseRef).matches()) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Unsafe git baseRef: " + baseRef);
        }
    }
}
