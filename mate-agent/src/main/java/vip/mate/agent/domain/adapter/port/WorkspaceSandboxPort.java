package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.domain.model.valobj.WorkspaceFileEntry;

import java.util.List;

public interface WorkspaceSandboxPort {

    record ProvisionedWorktree(String repoPath, String worktreePath, String branchName, String baseRef) {}

    ProvisionedWorktree provisionWorktree(String taskId, String baseRef);

    List<WorkspaceFileEntry> listFiles(String worktreePath, String relativeDir);

    String readFile(String worktreePath, String relativePath);

    void writeFile(String worktreePath, String relativePath, String content);

    WorkspaceDiffResult gitDiff(String worktreePath, String baseRef);

    SandboxCommandResult execCommand(String worktreePath, List<String> args, int timeoutSeconds);

    void cleanupWorktree(String worktreePath, String branchName);
}
