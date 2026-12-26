package vip.mate.agent.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vip.mate.agent.domain.adapter.port.WorkspaceSandboxPort.ProvisionedWorktree;
import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.domain.model.valobj.WorkspaceFileEntry;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.infrastructure.adapter.port.GitWorktreeSandboxAdapter;
import vip.mate.base.exception.BizException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GitWorktreeSandboxAdapterTest {

    @TempDir
    Path tempDir;

    @Test
    void provisionsRealGitWorktreeReadsWritesDiffsAndExecsSafely() throws Exception {
        Path mainRepo = tempDir.resolve("repo");
        Path worktreeRoot = tempDir.resolve("worktrees");
        Files.createDirectories(mainRepo);

        // Initialize a real git repository in @TempDir.
        runGit(mainRepo, "init", "-b", "main");
        runGit(mainRepo, "config", "user.name", "tester");
        runGit(mainRepo, "config", "user.email", "tester@mate.local");
        Files.writeString(mainRepo.resolve("README.md"), "# Hello\nline1\n", StandardCharsets.UTF_8);
        runGit(mainRepo, "add", "README.md");
        runGit(mainRepo, "commit", "-m", "initial commit");

        GitWorktreeSandboxAdapter adapter = new GitWorktreeSandboxAdapter(
                new SandboxCommandPolicyService(),
                worktreeRoot.toString(),
                mainRepo.toString(),
                30,
                65536
        );

        ProvisionedWorktree wt = adapter.provisionWorktree("task-123", "HEAD");
        assertThat(wt.branchName()).isEqualTo("agent/task-123");
        assertThat(Path.of(wt.worktreePath())).exists();

        List<WorkspaceFileEntry> rootFiles = adapter.listFiles(wt.worktreePath(), "");
        assertThat(rootFiles).extracting(WorkspaceFileEntry::path).contains("README.md");
        assertThat(rootFiles).extracting(WorkspaceFileEntry::path).doesNotContain(".git");

        adapter.writeFile(wt.worktreePath(), "README.md", "# Hello\nline1\nline2 added\n");
        adapter.writeFile(wt.worktreePath(), "notes/plan.md", "phase 2 plan\n");
        assertThat(adapter.readFile(wt.worktreePath(), "notes/plan.md")).contains("phase 2 plan");

        WorkspaceDiffResult diff = adapter.gitDiff(wt.worktreePath(), "HEAD");
        assertThat(diff.filesChanged()).isGreaterThanOrEqualTo(2);
        assertThat(diff.insertions()).isGreaterThanOrEqualTo(1);
        assertThat(diff.changedFiles()).contains("README.md", "notes/plan.md");
        assertThat(diff.unifiedDiff()).contains("+line2 added");

        SandboxCommandResult status = adapter.execCommand(wt.worktreePath(), List.of("git", "status", "--short"), 10);
        assertThat(status.exitCode()).isZero();
        assertThat(status.stdout()).contains("README.md");

        assertThatThrownBy(() -> adapter.readFile(wt.worktreePath(), ".git/HEAD"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> adapter.readFile(wt.worktreePath(), "../repo/README.md"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> adapter.provisionWorktree("bad-ref", "--upload-pack=sh"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> adapter.gitDiff(wt.worktreePath(), "--output=/tmp/evil"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> adapter.listFiles(mainRepo.toString(), ""))
                .isInstanceOf(BizException.class);

        adapter.cleanupWorktree(wt.worktreePath(), wt.branchName());
        assertThat(Path.of(wt.worktreePath())).doesNotExist();
    }

    private static void runGit(Path dir, String... args) throws Exception {
        List<String> cmd = new java.util.ArrayList<>();
        cmd.add("git");
        cmd.addAll(List.of(args));
        Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
        assertThat(p.waitFor()).isZero();
    }
}
