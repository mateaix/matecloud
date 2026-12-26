package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.TerminalCommandAdvice;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java Terminal AI+ command explainer, risk advisor, and stderr diagnostician.
 * Reuses {@link SandboxCommandPolicyService} as the single source of truth for policy.
 */
public class TerminalAssistantDomainService {

    private final SandboxCommandPolicyService policyService;

    public TerminalAssistantDomainService(SandboxCommandPolicyService policyService) {
        this.policyService = policyService;
    }

    public TerminalCommandAdvice analyzeCommand(String rawCommand) {
        List<String> warnings = new ArrayList<>();
        try {
            List<String> args = policyService.tokenizeAndValidate(rawCommand);
            ToolRiskLevel level = policyService.classifyCommand(args);
            String bin = args.get(0);
            String explanation = explain(bin, args);
            if (level == ToolRiskLevel.L2) {
                warnings.add("L2 高危操作，必须经过人工审批（HITL）后方可执行");
            } else if (level == ToolRiskLevel.L1) {
                warnings.add("L1 变更/构建操作，建议在隔离工作区（git worktree）中执行");
            }
            return new TerminalCommandAdvice(rawCommand, true, level.name(), explanation, warnings, null);
        } catch (BizException ex) {
            warnings.add(ex.getMessage());
            String fix = suggestSafeAlternative(rawCommand);
            return new TerminalCommandAdvice(rawCommand, false, "BLOCKED",
                    "该命令已被沙箱安全策略拦截", warnings, fix);
        }
    }

    public String diagnoseOutput(String command, String stderrText) {
        String err = stderrText == null ? "" : stderrText.toLowerCase(Locale.ROOT);
        if (err.contains("could not find artifact") || err.contains("dependency")) {
            return "Maven 依赖未在本地仓库找到：请尝试先执行 `mvn install -pl <module> -am -DskipTests -B`。";
        }
        if (err.contains("compilation failure") || err.contains("cannot find symbol")) {
            return "编译符号缺失：检查 import 路径、包名及记录类构造器参数列表是否与定义一致。";
        }
        if (err.contains("ts2305") || err.contains("has no exported member")) {
            return "TypeScript 类型未导出：确认 `mate-ui/packages/core/src/index.ts` 已重新导出新增类型。";
        }
        if (err.contains("merge conflict") || err.contains("conflict")) {
            return "Git 合并冲突：先运行 `git status` 与 `git diff` 逐段确认冲突标记，再手动解决。";
        }
        if (err.contains("port") && err.contains("already in use")) {
            return "端口冲突：检查是否有残留服务进程占用目标端口，或调整服务启动端口。";
        }
        return "命令 `" + (command == null ? "" : command) + "` 返回异常：建议先截取首个 ERROR 堆栈行并结合 RAG 知识库检索排障手册。";
    }

    private String explain(String bin, List<String> args) {
        return switch (bin) {
            case "git" -> "Git 只读/版本控制操作：" + (args.size() > 1 ? args.get(1) : "");
            case "mvn" -> "Maven 构建与测试流程（白名单目标：test/compile/verify）";
            case "pnpm", "npm" -> "前端包管理器安全脚本执行：" + (args.size() > 1 ? args.get(1) : "");
            case "ls", "find", "rg", "grep", "cat", "head", "tail", "wc", "pwd" -> "只读文件/文本检索命令（L0 无副作用）";
            default -> "已通过白名单校验的命令：" + bin;
        };
    }

    private String suggestSafeAlternative(String raw) {
        String lower = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        if (lower.contains("rm ")) return "禁止直接 rm，请在控制台通过文件工作区受控删除或清理。";
        if (lower.contains("curl") || lower.contains("wget")) return "禁止在沙箱内直接发起任意 HTTP 请求，请使用已配置的连接器或 MCP 工具。";
        if (lower.contains("|") || lower.contains(";") || lower.contains("&&")) return "沙箱禁止 shell 管道与串联符，请拆分为单条白名单命令逐条执行。";
        return "请改用白名单只读命令（如 git status / ls / rg）或联系管理员审批。";
    }
}
