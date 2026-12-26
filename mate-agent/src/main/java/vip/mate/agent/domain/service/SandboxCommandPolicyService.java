package vip.mate.agent.domain.service;

import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Pure Java sandbox command & path policy enforcer.
 *
 * <p>Validates commands into argument lists without ever invoking a shell,
 * rejects metacharacters and high-risk binaries, classifies allowlisted
 * commands into L0/L1/L2, and blocks path traversal / {@code .git} access.</p>
 */
public class SandboxCommandPolicyService {

    private static final Set<String> L0_BINARIES = Set.of(
            "ls", "cat", "head", "tail", "wc", "find", "rg", "grep", "pwd"
    );

    private static final Set<String> GIT_L0_SUBCOMMANDS = Set.of(
            "status", "diff", "log", "branch", "show"
    );

    private static final Set<String> MVN_L1_GOALS = Set.of(
            "test", "compile", "test-compile", "verify"
    );

    private static final Set<String> PNPM_L1_SUBCOMMANDS = Set.of(
            "test", "typecheck", "build", "lint"
    );

    private static final Set<String> NPM_L1_SUBCOMMANDS = Set.of(
            "test", "run"
    );

    private static final Set<String> BLOCKED_BINARIES = Set.of(
            "sudo", "su", "rm", "chmod", "chown", "curl", "wget", "nc", "ncat",
            "bash", "sh", "zsh", "fish", "python", "python3", "perl", "ruby",
            "docker", "kubectl", "kill", "pkill", "dd", "mkfs", "env"
    );

    public List<String> tokenizeAndValidate(String rawCommand) {
        if (rawCommand == null || rawCommand.isBlank()) {
            throw denied("Command must not be blank");
        }
        if (rawCommand.contains("\r") || rawCommand.contains("\n") || rawCommand.contains("\0")) {
            throw denied("Control characters are forbidden in sandbox commands");
        }
        if (rawCommand.contains("$(") || rawCommand.contains("`")
                || rawCommand.contains(";") || rawCommand.contains("|")
                || rawCommand.contains("&") || rawCommand.contains(">")
                || rawCommand.contains("<")) {
            throw denied("Shell metacharacters are forbidden in sandbox commands");
        }
        List<String> args = tokenizeQuotes(rawCommand.trim());
        if (args.isEmpty()) {
            throw denied("Command must not be blank");
        }
        String binary = args.get(0);
        if (BLOCKED_BINARIES.contains(binary) || binary.contains("/") || binary.contains("\\")) {
            throw denied("Command binary is not allowed: " + binary);
        }
        for (String arg : args) {
            if (arg.equals("..") || arg.startsWith("../") || arg.endsWith("/..") || arg.contains("/../")
                    || arg.equals("..\\") || arg.contains("..\\") || arg.contains("\\..")) {
                throw denied("Path traversal token is forbidden: " + arg);
            }
            if (arg.equals(".git") || arg.startsWith(".git/") || arg.contains("/.git/") || arg.endsWith("/.git")) {
                throw denied("Direct .git directory access is forbidden");
            }
        }
        return args;
    }

    public ToolRiskLevel classifyCommand(List<String> args) {
        if (args == null || args.isEmpty()) {
            throw denied("Command arguments must not be empty");
        }
        String bin = args.get(0);
        if (L0_BINARIES.contains(bin)) {
            if ("find".equals(bin)) {
                for (String a : args.subList(1, args.size())) {
                    if (Set.of("-exec", "-execdir", "-ok", "-okdir", "-delete", "-fprint", "-fprintf").contains(a)) {
                        throw denied("Unsafe find flag is forbidden: " + a);
                    }
                }
            }
            if ("grep".equals(bin) || "rg".equals(bin)) {
                for (String a : args.subList(1, args.size())) {
                    if ("-f".equals(a) || a.startsWith("--file=")) {
                        throw denied("Pattern file flag is forbidden: " + a);
                    }
                }
            }
            return ToolRiskLevel.L0;
        }
        if ("git".equals(bin)) {
            for (String a : args.subList(1, args.size())) {
                if ("-c".equals(a) || a.startsWith("--output=") || "--ext-diff".equals(a)
                        || a.startsWith("--exec-path") || a.startsWith("--upload-pack")) {
                    throw denied("Unsafe git flag is forbidden: " + a);
                }
            }
            if (args.size() >= 2 && GIT_L0_SUBCOMMANDS.contains(args.get(1))) {
                return ToolRiskLevel.L0;
            }
            if (args.size() >= 2 && ("push".equals(args.get(1))
                    || ("reset".equals(args.get(1)) && args.contains("--hard")))) {
                return ToolRiskLevel.L2;
            }
            throw denied("Git subcommand is not allowlisted: " + (args.size() >= 2 ? args.get(1) : "(none)"));
        }
        if ("mvn".equals(bin)) {
            if (args.contains("deploy")) {
                return ToolRiskLevel.L2;
            }
            for (String a : args.subList(1, args.size())) {
                if ("-s".equals(a) || "--settings".equals(a) || "-gs".equals(a) || "--global-settings".equals(a)) {
                    throw denied("Custom Maven settings flag is forbidden: " + a);
                }
            }
            boolean hasAllowedGoal = args.stream().skip(1).anyMatch(MVN_L1_GOALS::contains);
            if (hasAllowedGoal) {
                return ToolRiskLevel.L1;
            }
            throw denied("Maven goal is not allowlisted");
        }
        if ("pnpm".equals(bin)) {
            if (args.size() >= 2 && PNPM_L1_SUBCOMMANDS.contains(args.get(1))) {
                return ToolRiskLevel.L1;
            }
            throw denied("pnpm subcommand is not allowlisted");
        }
        if ("npm".equals(bin)) {
            if (args.size() >= 2 && NPM_L1_SUBCOMMANDS.contains(args.get(1))) {
                return ToolRiskLevel.L1;
            }
            throw denied("npm subcommand is not allowlisted");
        }
        throw denied("Command binary is not allowlisted: " + bin);
    }

    public String validateSafeRelativePath(String relativePath) {
        if (relativePath == null) {
            throw denied("Relative path must not be null");
        }
        String cleaned = relativePath.trim();
        if (cleaned.isEmpty() || ".".equals(cleaned)) {
            return "";
        }
        if (cleaned.contains("\0") || cleaned.contains("\r") || cleaned.contains("\n")) {
            throw denied("Control characters are forbidden in path");
        }
        String normalized = cleaned.replace('\\', '/');
        if (normalized.startsWith("/") || normalized.matches("^[a-zA-Z]:.*")) {
            throw denied("Absolute paths are forbidden: " + relativePath);
        }
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        String[] segments = normalized.split("/");
        for (String seg : segments) {
            if ("..".equals(seg)) {
                throw denied("Path traversal is forbidden: " + relativePath);
            }
            if (".git".equals(seg)) {
                throw denied("Access to .git internals is forbidden: " + relativePath);
            }
        }
        return normalized;
    }

    private static List<String> tokenizeQuotes(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                continue;
            }
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
                continue;
            }
            if (Character.isWhitespace(c) && !inSingle && !inDouble) {
                if (!current.isEmpty()) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
                continue;
            }
            current.append(c);
        }
        if (inSingle || inDouble) {
            throw denied("Unterminated quote in sandbox command");
        }
        if (!current.isEmpty()) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    private static BizException denied(String msg) {
        return new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(), msg);
    }
}
