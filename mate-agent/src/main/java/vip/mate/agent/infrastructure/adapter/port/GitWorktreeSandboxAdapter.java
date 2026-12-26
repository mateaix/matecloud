package vip.mate.agent.infrastructure.adapter.port;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.WorkspaceSandboxPort;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.domain.model.valobj.WorkspaceFileEntry;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Isolated Git worktree sandbox adapter.
 *
 * <p>When {@code mate.agent.runner.repo-root} points to a valid Git repository,
 * creates a dedicated {@code git worktree} on branch {@code agent/<taskId>}.
 * Otherwise provisions an isolated temporary Git repository under
 * {@code workspace-root} so file browsing, diffs, and allowlisted commands work
 * safely without mutating the host checkout.</p>
 */
@Slf4j
@Component
public class GitWorktreeSandboxAdapter implements WorkspaceSandboxPort {

    private static final int MAX_READ_BYTES = 256 * 1024;
    private static final int MAX_LIST_ENTRIES = 200;

    private final SandboxCommandPolicyService policyService;
    private final Path workspaceRoot;
    private final String configuredRepoRoot;
    private final int defaultTimeoutSeconds;
    private final int maxOutputBytes;

    public GitWorktreeSandboxAdapter(
            SandboxCommandPolicyService policyService,
            @Value("${mate.agent.runner.workspace-root:${java.io.tmpdir}/mate-agent-worktrees}") String workspaceRoot,
            @Value("${mate.agent.runner.repo-root:}") String repoRoot,
            @Value("${mate.agent.runner.command-timeout-seconds:60}") int defaultTimeoutSeconds,
            @Value("${mate.agent.runner.max-output-bytes:65536}") int maxOutputBytes) {
        this.policyService = policyService;
        this.workspaceRoot = Path.of(workspaceRoot).toAbsolutePath().normalize();
        this.configuredRepoRoot = repoRoot == null ? "" : repoRoot.trim();
        this.defaultTimeoutSeconds = Math.max(5, Math.min(defaultTimeoutSeconds, 300));
        this.maxOutputBytes = Math.max(4096, Math.min(maxOutputBytes, 512 * 1024));
    }

    @Override
    public ProvisionedWorktree provisionWorktree(String taskId, String baseRef) {
        String safeId = sanitizeId(taskId);
        String resolvedBase = (baseRef == null || baseRef.isBlank()) ? "HEAD" : baseRef.trim();
        AgentWorkspaceAggregate.validateBaseRef(resolvedBase);
        String branchName = "agent/" + safeId;
        try {
            Files.createDirectories(workspaceRoot);
            Path worktreeDir = workspaceRoot.resolve(safeId).normalize();
            if (!worktreeDir.startsWith(workspaceRoot)) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Worktree path escapes configured workspace root");
            }
            if (Files.exists(worktreeDir.resolve(".git"))) {
                return new ProvisionedWorktree(
                        configuredRepoRoot.isBlank() ? worktreeDir.toString() : configuredRepoRoot,
                        worktreeDir.toRealPath().toString(), branchName, resolvedBase);
            }
            if (!configuredRepoRoot.isBlank() && Files.exists(Path.of(configuredRepoRoot).resolve(".git"))) {
                Path repoPath = Path.of(configuredRepoRoot).toAbsolutePath().normalize();
                SandboxCommandResult res = runProcess(repoPath,
                        List.of("git", "worktree", "add", "-b", branchName, worktreeDir.toString(), resolvedBase),
                        defaultTimeoutSeconds);
                if (res.exitCode() != 0) {
                    throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                            "git worktree add failed: " + firstLine(res.stderr(), res.stdout()));
                }
                return new ProvisionedWorktree(repoPath.toString(), worktreeDir.toRealPath().toString(),
                        branchName, resolvedBase);
            }
            // Isolated standalone Git repo fallback when no host repo-root is configured.
            Files.createDirectories(worktreeDir);
            runChecked(worktreeDir, List.of("git", "init", "-b", branchName), 15);
            runChecked(worktreeDir, List.of("git", "config", "user.name", "mate-agent"), 10);
            runChecked(worktreeDir, List.of("git", "config", "user.email", "agent@matecloud.local"), 10);
            Path readme = worktreeDir.resolve("README.md");
            if (!Files.exists(readme)) {
                Files.writeString(readme,
                        "# MateCloud Agent Workspace\n\n- Task ID: `" + safeId + "`\n- Branch: `"
                                + branchName + "`\n\nIsolated Git worktree provisioned by `mate-agent`.\n",
                        StandardCharsets.UTF_8);
            }
            runChecked(worktreeDir, List.of("git", "add", "README.md"), 10);
            runChecked(worktreeDir, List.of("git", "commit", "-m", "chore: init agent workspace " + safeId), 15);
            return new ProvisionedWorktree(worktreeDir.toRealPath().toString(),
                    worktreeDir.toRealPath().toString(), branchName, "HEAD");
        } catch (BizException be) {
            throw be;
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Failed to provision workspace: " + e.getMessage());
        }
    }

    @Override
    public List<WorkspaceFileEntry> listFiles(String worktreePath, String relativeDir) {
        Path root = resolveWorktreeRoot(worktreePath);
        String safeRel = policyService.validateSafeRelativePath(relativeDir == null ? "" : relativeDir);
        Path target = resolveInsideRoot(root, safeRel);
        if (!Files.isDirectory(target)) {
            return List.of();
        }
        Map<String, String> gitStatuses = loadGitStatuses(root);
        try (Stream<Path> stream = Files.list(target)) {
            return stream
                    .filter(p -> !".git".equals(p.getFileName().toString()))
                    .sorted(Comparator.comparing((Path p) -> !Files.isDirectory(p))
                            .thenComparing(p -> p.getFileName().toString()))
                    .limit(MAX_LIST_ENTRIES)
                    .map(p -> {
                        String rel = root.relativize(p).toString().replace('\\', '/');
                        boolean isDir = Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS);
                        long size = 0L;
                        if (!isDir) {
                            try {
                                size = Files.size(p);
                            } catch (IOException ignored) {
                            }
                        }
                        return new WorkspaceFileEntry(rel, isDir, size, gitStatuses.getOrDefault(rel, ""));
                    })
                    .toList();
        } catch (IOException e) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Failed to list workspace directory: " + e.getMessage());
        }
    }

    @Override
    public String readFile(String worktreePath, String relativePath) {
        Path root = resolveWorktreeRoot(worktreePath);
        String safeRel = policyService.validateSafeRelativePath(relativePath);
        if (safeRel.isEmpty()) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(), "File path is required");
        }
        Path target = resolveInsideRoot(root, safeRel);
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "File not found or not a regular file: " + safeRel);
        }
        try {
            long size = Files.size(target);
            if (size > MAX_READ_BYTES) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "File exceeds 256KB read limit (" + size + " bytes)");
            }
            byte[] bytes = Files.readAllBytes(target);
            if (looksBinary(bytes)) {
                return "[binary file: " + bytes.length + " bytes — preview skipped]";
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (BizException be) {
            throw be;
        } catch (IOException e) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Failed to read file: " + e.getMessage());
        }
    }

    @Override
    public void writeFile(String worktreePath, String relativePath, String content) {
        Path root = resolveWorktreeRoot(worktreePath);
        String safeRel = policyService.validateSafeRelativePath(relativePath);
        if (safeRel.isEmpty()) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(), "File path is required");
        }
        Path target = root.resolve(safeRel).normalize();
        if (!target.startsWith(root)) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Write path escapes workspace root: " + safeRel);
        }
        try {
            if (target.getParent() != null) {
                Files.createDirectories(target.getParent());
                Path realParent = target.getParent().toRealPath();
                if (!realParent.startsWith(root)) {
                    throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                            "Symlink parent escapes workspace root: " + safeRel);
                }
            }
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(target)) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Refusing to overwrite symlink: " + safeRel);
            }
            Files.writeString(target, content == null ? "" : content, StandardCharsets.UTF_8);
        } catch (BizException be) {
            throw be;
        } catch (IOException e) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Failed to write file: " + e.getMessage());
        }
    }

    @Override
    public WorkspaceDiffResult gitDiff(String worktreePath, String baseRef) {
        Path root = resolveWorktreeRoot(worktreePath);
        String branch = firstLine(runProcess(root, List.of("git", "branch", "--show-current"), 10).stdout(), "");
        String ref = (baseRef == null || baseRef.isBlank()) ? "HEAD" : baseRef.trim();
        AgentWorkspaceAggregate.validateBaseRef(ref);

        SandboxCommandResult numstat = runProcess(root, List.of("git", "diff", "--numstat", ref), 15);
        int filesChanged = 0;
        int insertions = 0;
        int deletions = 0;
        List<String> changedFiles = new ArrayList<>();
        if (numstat.exitCode() == 0 && !numstat.stdout().isBlank()) {
            for (String line : numstat.stdout().split("\n")) {
                String[] parts = line.trim().split("\t");
                if (parts.length >= 3) {
                    filesChanged++;
                    insertions += parseStatInt(parts[0]);
                    deletions += parseStatInt(parts[1]);
                    changedFiles.add(parts[2]);
                }
            }
        }
        // Include untracked files so newly created files appear in changedFiles.
        SandboxCommandResult untracked = runProcess(root,
                List.of("git", "ls-files", "--others", "--exclude-standard"), 10);
        if (untracked.exitCode() == 0 && !untracked.stdout().isBlank()) {
            for (String line : untracked.stdout().split("\n")) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !changedFiles.contains(trimmed)) {
                    changedFiles.add(trimmed);
                    filesChanged++;
                }
            }
        }
        SandboxCommandResult diffRes = runProcess(root, List.of("git", "diff", ref), 20);
        return new WorkspaceDiffResult(branch, ref, filesChanged, insertions, deletions,
                diffRes.stdout(), changedFiles);
    }

    @Override
    public SandboxCommandResult execCommand(String worktreePath, List<String> args, int timeoutSeconds) {
        Path root = resolveWorktreeRoot(worktreePath);
        int effectiveTimeout = timeoutSeconds > 0 ? Math.min(timeoutSeconds, 300) : defaultTimeoutSeconds;
        return runProcess(root, args, effectiveTimeout);
    }

    @Override
    public void cleanupWorktree(String worktreePath, String branchName) {
        if (worktreePath == null || worktreePath.isBlank()) {
            return;
        }
        try {
            Path rawWt = Path.of(worktreePath);
            Path wt = Files.exists(rawWt) ? rawWt.toRealPath() : rawWt.toAbsolutePath().normalize();
            Path configuredRoot = Files.exists(workspaceRoot)
                    ? workspaceRoot.toRealPath()
                    : workspaceRoot.toAbsolutePath().normalize();
            if (!wt.startsWith(configuredRoot)) {
                log.warn("[mate-agent] refusing to clean path outside workspaceRoot: {}", wt);
                return;
            }
            if (!configuredRepoRoot.isBlank() && Files.exists(Path.of(configuredRepoRoot).resolve(".git"))) {
                runProcess(Path.of(configuredRepoRoot),
                        List.of("git", "worktree", "remove", "--force", wt.toString()), 20);
                if (branchName != null && branchName.startsWith("agent/")) {
                    runProcess(Path.of(configuredRepoRoot),
                            List.of("git", "branch", "-D", branchName), 10);
                }
            } else if (Files.exists(wt)) {
                try (Stream<Path> walk = Files.walk(wt)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
                }
            }
        } catch (Exception e) {
            log.warn("[mate-agent] failed to cleanup worktree {}: {}", worktreePath, e.getMessage());
        }
    }

    private Path resolveWorktreeRoot(String worktreePath) {
        if (worktreePath == null || worktreePath.isBlank()) {
            throw new BizException(AgentErrorCode.WORKSPACE_NOT_FOUND);
        }
        try {
            Path root = Path.of(worktreePath).toRealPath();
            Path configuredRoot = Files.exists(workspaceRoot)
                    ? workspaceRoot.toRealPath()
                    : workspaceRoot.toAbsolutePath().normalize();
            if (!root.startsWith(configuredRoot)) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Workspace path escapes configured runner root");
            }
            if (!Files.isDirectory(root)) {
                throw new BizException(AgentErrorCode.WORKSPACE_NOT_FOUND);
            }
            return root;
        } catch (BizException be) {
            throw be;
        } catch (IOException e) {
            throw new BizException(AgentErrorCode.WORKSPACE_NOT_FOUND.getCode(),
                    "Workspace path does not exist: " + worktreePath);
        }
    }

    private Path resolveInsideRoot(Path root, String safeRel) {
        Path candidate = safeRel.isEmpty() ? root : root.resolve(safeRel).normalize();
        if (!candidate.startsWith(root)) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Path escapes workspace root: " + safeRel);
        }
        if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
            try {
                Path real = candidate.toRealPath();
                if (!real.startsWith(root)) {
                    throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                            "Symlink escapes workspace root: " + safeRel);
                }
                return real;
            } catch (IOException e) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Cannot resolve path: " + safeRel);
            }
        }
        return candidate;
    }

    private Map<String, String> loadGitStatuses(Path root) {
        Map<String, String> map = new HashMap<>();
        SandboxCommandResult status = runProcess(root, List.of("git", "status", "--porcelain"), 10);
        if (status.exitCode() == 0 && !status.stdout().isBlank()) {
            for (String line : status.stdout().split("\n")) {
                if (line.length() >= 4) {
                    String code = line.substring(0, 2).trim();
                    String file = line.substring(3).trim();
                    map.put(file, code);
                }
            }
        }
        return map;
    }

    private void runChecked(Path dir, List<String> args, int timeoutSeconds) {
        SandboxCommandResult res = runProcess(dir, args, timeoutSeconds);
        if (res.exitCode() != 0) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Command failed (" + String.join(" ", args) + "): " + firstLine(res.stderr(), res.stdout()));
        }
    }

    private SandboxCommandResult runProcess(Path dir, List<String> args, int timeoutSeconds) {
        long start = System.currentTimeMillis();
        String display = String.join(" ", args);
        try {
            ProcessBuilder pb = new ProcessBuilder(args);
            pb.directory(dir.toFile());
            // Strip sensitive host environment tokens if needed, keep minimal PATH/HOME/LANG.
            pb.environment().remove("MATE_GATEWAY_INTERNAL_SECRET");
            pb.environment().remove("SPRING_DATASOURCE_PASSWORD");
            Process process = pb.start();
            ByteArrayOutputStream stdoutBuf = new ByteArrayOutputStream();
            ByteArrayOutputStream stderrBuf = new ByteArrayOutputStream();
            Thread outThread = Thread.ofVirtual().start(() -> readBounded(process.getInputStream(), stdoutBuf, maxOutputBytes));
            Thread errThread = Thread.ofVirtual().start(() -> readBounded(process.getErrorStream(), stderrBuf, maxOutputBytes));

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                outThread.join(1000);
                errThread.join(1000);
                return new SandboxCommandResult(display, -1,
                        stdoutBuf.toString(StandardCharsets.UTF_8),
                        stderrBuf.toString(StandardCharsets.UTF_8) + "\n[command timed out after " + timeoutSeconds + "s]",
                        System.currentTimeMillis() - start, true);
            }
            outThread.join(2000);
            errThread.join(2000);
            return new SandboxCommandResult(display, process.exitValue(),
                    stdoutBuf.toString(StandardCharsets.UTF_8),
                    stderrBuf.toString(StandardCharsets.UTF_8),
                    System.currentTimeMillis() - start, false);
        } catch (Exception e) {
            return new SandboxCommandResult(display, -1, "", e.getMessage(),
                    System.currentTimeMillis() - start, false);
        }
    }

    private static void readBounded(InputStream in, ByteArrayOutputStream out, int limit) {
        byte[] buf = new byte[4096];
        int total = 0;
        boolean truncated = false;
        try {
            int n;
            while ((n = in.read(buf)) != -1) {
                int remaining = limit - total;
                if (remaining > 0) {
                    int toWrite = Math.min(n, remaining);
                    out.write(buf, 0, toWrite);
                    total += toWrite;
                } else if (!truncated) {
                    truncated = true;
                }
            }
            if (truncated) {
                out.write("\n...[output truncated]".getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException ignored) {
        }
    }

    private static boolean looksBinary(byte[] bytes) {
        int probe = Math.min(bytes.length, 4096);
        for (int i = 0; i < probe; i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }

    private static String sanitizeId(String raw) {
        if (raw == null || raw.isBlank()) {
            return "task-default";
        }
        String cleaned = raw.replaceAll("[^a-zA-Z0-9._-]", "-");
        return cleaned.length() > 64 ? cleaned.substring(0, 64) : cleaned;
    }

    private static int parseStatInt(String token) {
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String firstLine(String primary, String fallback) {
        String s = (primary != null && !primary.isBlank()) ? primary : (fallback == null ? "" : fallback);
        int idx = s.indexOf('\n');
        return idx < 0 ? s.trim() : s.substring(0, idx).trim();
    }
}
