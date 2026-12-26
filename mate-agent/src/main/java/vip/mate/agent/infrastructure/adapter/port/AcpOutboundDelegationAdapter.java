package vip.mate.agent.infrastructure.adapter.port;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.AcpDelegationPort;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.adapter.port.WorkspaceSandboxPort;
import vip.mate.agent.domain.model.valobj.AcpBackendInfo;
import vip.mate.agent.domain.model.valobj.AcpDelegateRequest;
import vip.mate.agent.domain.model.valobj.AcpDelegateResult;
import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.types.enums.AcpBackendType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Outbound ACP (Agent Client Protocol) delegation adapter.
 *
 * <p>Supports {@code BUILTIN} plus optional external coding CLIs
 * ({@code CLAUDE_CODE}, {@code CODEX}, {@code OPENCODE}). When an external
 * backend is disabled or not installed in {@code PATH}, cleanly falls back to
 * the built-in L0 sandbox/platform executor with explicit fallback metadata.</p>
 */
@Slf4j
@Component
public class AcpOutboundDelegationAdapter implements AcpDelegationPort {

    private final PlatformToolPort toolPort;
    private final WorkspaceSandboxPort sandboxPort;
    private final boolean claudeEnabled;
    private final String claudeBinary;
    private final boolean codexEnabled;
    private final String codexBinary;
    private final boolean opencodeEnabled;
    private final String opencodeBinary;

    public AcpOutboundDelegationAdapter(
            PlatformToolPort toolPort,
            WorkspaceSandboxPort sandboxPort,
            @Value("${mate.agent.acp.claude-code.enabled:false}") boolean claudeEnabled,
            @Value("${mate.agent.acp.claude-code.binary:claude}") String claudeBinary,
            @Value("${mate.agent.acp.codex.enabled:false}") boolean codexEnabled,
            @Value("${mate.agent.acp.codex.binary:codex}") String codexBinary,
            @Value("${mate.agent.acp.opencode.enabled:false}") boolean opencodeEnabled,
            @Value("${mate.agent.acp.opencode.binary:opencode}") String opencodeBinary) {
        this.toolPort = toolPort;
        this.sandboxPort = sandboxPort;
        this.claudeEnabled = claudeEnabled;
        this.claudeBinary = claudeBinary;
        this.codexEnabled = codexEnabled;
        this.codexBinary = codexBinary;
        this.opencodeEnabled = opencodeEnabled;
        this.opencodeBinary = opencodeBinary;
    }

    @Override
    public List<AcpBackendInfo> listBackends() {
        return List.of(
                new AcpBackendInfo(AcpBackendType.BUILTIN, "Built-in MateCloud Runner",
                        true, true, "builtin", "内置 L0 诊断与沙箱工作区执行器"),
                buildInfo(AcpBackendType.CLAUDE_CODE, "Claude Code CLI", claudeEnabled, claudeBinary),
                buildInfo(AcpBackendType.CODEX, "OpenAI Codex CLI", codexEnabled, codexBinary),
                buildInfo(AcpBackendType.OPENCODE, "OpenCode CLI", opencodeEnabled, opencodeBinary)
        );
    }

    @Override
    public AcpDelegateResult delegate(AcpDelegateRequest request) {
        long start = System.currentTimeMillis();
        AcpBackendType target = request.backend() == null ? AcpBackendType.BUILTIN : request.backend();
        if (target == AcpBackendType.BUILTIN) {
            return runBuiltin(request, start, false, null);
        }

        AcpBackendInfo info = infoFor(target);
        if (!info.enabled()) {
            return runBuiltin(request, start, true, target + " is disabled by configuration");
        }
        if (!info.available()) {
            return runBuiltin(request, start, true, "CLI binary not found in PATH: " + info.command());
        }

        try {
            List<String> cmd = buildCliArgs(target, info.command(), request.prompt());
            SandboxCommandResult res = sandboxPort.execCommand(
                    request.worktreePath(), cmd, Math.max(10, request.timeoutSeconds()));
            String raw = res.stdout().isBlank() ? res.stderr() : res.stdout();
            String summary = truncate(raw, 400);
            int tokenCost = Math.max(40, summary.length() / 3);
            return new AcpDelegateResult(target, request.memberThreadId(),
                    res.exitCode() == 0 && !res.timedOut(),
                    summary.isBlank() ? "External ACP completed with exit code " + res.exitCode() : summary,
                    raw, System.currentTimeMillis() - start, tokenCost, false, null);
        } catch (Exception e) {
            log.warn("[mate-agent] ACP {} delegation failed, falling back to BUILTIN: {}", target, e.getMessage());
            return runBuiltin(request, start, true, "External ACP error: " + e.getMessage());
        }
    }

    private AcpDelegateResult runBuiltin(AcpDelegateRequest request, long start,
                                         boolean fallbackUsed, String fallbackReason) {
        String code = request.memberCode() == null ? "expert" : request.memberCode();
        String toolName = selectReadOnlyTool(code);
        ToolExecutionResult toolRes = toolPort.invoke(toolName, Map.of("service", "mate-system", "limit", 12));

        String diffNote = "";
        if (request.worktreePath() != null && !request.worktreePath().isBlank()) {
            try {
                WorkspaceDiffResult diff = sandboxPort.gitDiff(request.worktreePath(), "HEAD");
                diffNote = " | workspace filesChanged=" + diff.filesChanged();
            } catch (Exception ignored) {
            }
        }
        String summary = "[" + (request.memberName() == null ? code : request.memberName())
                + "] thread=" + request.memberThreadId()
                + " tool=`" + toolName + "` ok=" + toolRes.success()
                + diffNote
                + (fallbackUsed && fallbackReason != null ? " (fallback: " + fallbackReason + ")" : "");
        int tokenCost = Math.max(40, (toolRes.rawPayload() == null ? 0 : Math.min(toolRes.rawPayload().length(), 1200)) / 4);
        return new AcpDelegateResult(AcpBackendType.BUILTIN, request.memberThreadId(),
                toolRes.success(), summary, toolRes.rawPayload(),
                System.currentTimeMillis() - start, tokenCost, fallbackUsed, fallbackReason);
    }

    private AcpBackendInfo buildInfo(AcpBackendType type, String displayName, boolean enabled, String binary) {
        boolean available = isBinaryAvailable(binary);
        String detail = !enabled
                ? "未启用（可通过环境变量启用 ACP 外委）"
                : (available ? "已就绪，可执行无交互子任务" : "已启用但未在 PATH 中检测到 " + binary);
        return new AcpBackendInfo(type, displayName, enabled, available, binary, detail);
    }

    private AcpBackendInfo infoFor(AcpBackendType type) {
        return switch (type) {
            case CLAUDE_CODE -> buildInfo(type, "Claude Code CLI", claudeEnabled, claudeBinary);
            case CODEX -> buildInfo(type, "OpenAI Codex CLI", codexEnabled, codexBinary);
            case OPENCODE -> buildInfo(type, "OpenCode CLI", opencodeEnabled, opencodeBinary);
            case BUILTIN -> new AcpBackendInfo(AcpBackendType.BUILTIN, "Built-in", true, true, "builtin", "");
        };
    }

    private static List<String> buildCliArgs(AcpBackendType type, String binary, String prompt) {
        String safePrompt = prompt == null ? "" : prompt;
        return switch (type) {
            case CLAUDE_CODE -> List.of(binary, "-p", safePrompt, "--output-format", "text");
            case CODEX -> List.of(binary, "exec", safePrompt);
            case OPENCODE -> List.of(binary, "run", safePrompt);
            case BUILTIN -> List.of();
        };
    }

    private static String selectReadOnlyTool(String memberCode) {
        String lower = memberCode.toLowerCase();
        if (lower.contains("ops") || lower.contains("sre")) return "log_trace_search";
        if (lower.contains("tester") || lower.contains("qa")) return "metric_query";
        if (lower.contains("deploy")) return "gateway_gray_preview";
        if (lower.contains("arch") || lower.contains("review")) return "db_schema_describe";
        return "service_list";
    }

    private static boolean isBinaryAvailable(String binary) {
        if (binary == null || binary.isBlank()) return false;
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null || pathEnv.isBlank()) return false;
        for (String dir : pathEnv.split(java.io.File.pathSeparator)) {
            if (dir.isBlank()) continue;
            Path candidate = Path.of(dir, binary);
            if (Files.isExecutable(candidate) && !Files.isDirectory(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        String trimmed = s.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max) + "…";
    }
}
