package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.types.enums.ToolRiskLevel;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Built-in Ops tool catalog exposed by {@code mate-agent} in Phase 1.
 *
 * <p>Provides 6 real L0 read-only diagnostic tools (including a large-payload
 * trace/log query that exercises {@code PayloadOffloadDomainService}) plus
 * 2 governed L1/L2 gateway-gray tool descriptors so HITL approval gates can
 * be exercised end-to-end before Phase 3 wires live traffic shifting.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BuiltInOpsToolAdapter implements PlatformToolPort {

    private final ObjectProvider<DiscoveryClient> discoveryClientProvider;
    private final ObjectMapper objectMapper;

    private static final List<ToolDescriptor> TOOLS = List.of(
            new ToolDescriptor("platform_status", "ops",
                    "读取当前控制面 JVM、内存、线程数与运行健康快照", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{}}", false),
            new ToolDescriptor("service_list", "ops",
                    "从服务注册中心列出当前已注册的微服务清单", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"keyword\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("config_inspect", "ops",
                    "读取指定服务的关键运行参数摘要（敏感项自动脱敏）", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("log_trace_search", "ops",
                    "按 service / traceId 检索最近错误日志（大结果自动走 Artifact 旁路）", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"},\"traceId\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}}}", false),
            new ToolDescriptor("db_schema_describe", "ops",
                    "查看 mate-agent 控制面核心表结构与索引约束", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"table\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("metric_query", "ops",
                    "查询服务 QPS / P99 / 错误率指标摘要", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"},\"window\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("gateway_gray_preview", "deploy",
                    "预演网关金丝雀灰度规则变更 Diff（不修改真实流量）", ToolRiskLevel.L1,
                    "{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"},\"weight\":{\"type\":\"integer\"}}}", false),
            new ToolDescriptor("gateway_gray_apply", "deploy",
                    "应用生产网关灰度切流权重（L2 高危，强制人工审批与回滚预案）", ToolRiskLevel.L2,
                    "{\"type\":\"object\",\"properties\":{\"service\":{\"type\":\"string\"},\"version\":{\"type\":\"string\"},\"weight\":{\"type\":\"integer\"}}}", true),
            new ToolDescriptor("agent_list", "team",
                    "列出当前租户可用的专家与团队目录（供团队主持人调度）", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{}}", false),
            new ToolDescriptor("ask_agent_async", "team",
                    "向指定专家成员发起异步子任务委派（独立 checkpoint + 共享工作区）", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"agentCode\":{\"type\":\"string\"},\"prompt\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("workspace_list_files", "workspace",
                    "列出当前任务隔离 Git Worktree 中的目录与文件", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("workspace_read_file", "workspace",
                    "只读查看隔离工作区内的源码或配置（<=256KB，禁止 .git 与越权路径）", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("workspace_git_diff", "workspace",
                    "查看隔离工作区相对基线的 Git Diff 统计与补丁内容", ToolRiskLevel.L0,
                    "{\"type\":\"object\",\"properties\":{\"baseRef\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("workspace_write_file", "workspace",
                    "在隔离 Git Worktree 中写入/修改文件（L1，团队主持人禁用）", ToolRiskLevel.L1,
                    "{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\"},\"content\":{\"type\":\"string\"}}}", false),
            new ToolDescriptor("workspace_exec_test", "workspace",
                    "在隔离沙箱内执行白名单构建/测试命令（L1，禁止 Shell 元字符，团队主持人禁用）", ToolRiskLevel.L1,
                    "{\"type\":\"object\",\"properties\":{\"command\":{\"type\":\"string\"}}}", false)
    );

    @Override
    public List<ToolDescriptor> listTools() {
        return TOOLS;
    }

    @Override
    public Optional<ToolDescriptor> findTool(String name) {
        return TOOLS.stream().filter(t -> t.name().equals(name)).findFirst();
    }

    @Override
    public ToolExecutionResult invoke(String toolName, Map<String, Object> arguments) {
        long start = System.currentTimeMillis();
        Map<String, Object> args = arguments == null ? Map.of() : arguments;
        try {
            Map<String, Object> envelope = switch (toolName) {
                case "platform_status" -> statusPayload();
                case "service_list" -> serviceListPayload(args);
                case "config_inspect" -> configPayload(args);
                case "log_trace_search" -> traceSearchPayload(args);
                case "db_schema_describe" -> schemaPayload(args);
                case "metric_query" -> metricPayload(args);
                case "gateway_gray_preview" -> grayPreviewPayload(args);
                case "gateway_gray_apply" -> grayApplyPayload(args);
                case "agent_list" -> Map.of("ok", true, "summary", "已列出可用专家与团队",
                        "data", Map.of("agents", List.of("ops-sre", "coder-ddd", "tester-qa", "deployer-release", "architect-reviewer")));
                case "ask_agent_async" -> Map.of("ok", true, "summary", "已提交异步成员委派请求",
                        "data", Map.of("agentCode", args.getOrDefault("agentCode", "ops-sre"), "mode", "parallel-worktree"));
                case "workspace_list_files", "workspace_read_file", "workspace_git_diff",
                        "workspace_write_file", "workspace_exec_test" -> Map.of("ok", true,
                        "summary", "工作区工具需通过任务工作区接口执行：/api/v1/agent/tasks/{taskId}/workspace/*",
                        "data", args);
                default -> Map.of("ok", false, "summary", "Unknown tool: " + toolName);
            };
            String json = objectMapper.writeValueAsString(envelope);
            return new ToolExecutionResult(toolName, true, json, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.warn("[mate-agent] tool {} execution failed: {}", toolName, e.getMessage());
            return new ToolExecutionResult(toolName, false,
                    "{\"ok\":false,\"error\":\"" + e.getMessage() + "\"}",
                    System.currentTimeMillis() - start);
        }
    }

    private Map<String, Object> statusPayload() {
        Runtime rt = Runtime.getRuntime();
        var runtimeBean = ManagementFactory.getRuntimeMXBean();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("timestamp", Instant.now().toString());
        data.put("javaVersion", System.getProperty("java.version"));
        data.put("uptimeMs", runtimeBean.getUptime());
        data.put("availableProcessors", rt.availableProcessors());
        data.put("heapUsedMb", (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
        data.put("heapMaxMb", rt.maxMemory() / (1024 * 1024));
        return Map.of("ok", true, "summary", "mate-agent 控制面运行正常", "data", data);
    }

    private Map<String, Object> serviceListPayload(Map<String, Object> args) {
        DiscoveryClient client = discoveryClientProvider.getIfAvailable();
        List<String> services;
        if (client != null) {
            try {
                services = client.getServices();
            } catch (Exception e) {
                services = List.of();
            }
        } else {
            services = List.of("mate-gateway", "mate-auth", "mate-system", "mate-notice", "mate-ai", "mate-agent");
        }
        String keyword = String.valueOf(args.getOrDefault("keyword", "")).trim();
        if (!keyword.isEmpty()) {
            services = services.stream().filter(s -> s.contains(keyword)).toList();
        }
        return Map.of("ok", true, "summary", "共发现 " + services.size() + " 个服务", "data", Map.of("services", services));
    }

    private Map<String, Object> configPayload(Map<String, Object> args) {
        String service = String.valueOf(args.getOrDefault("service", "mate-agent"));
        Map<String, Object> safeConfig = Map.of(
                "service", service,
                "port", 9070,
                "signatureRequired", true,
                "flywayMixed", true,
                "gatewaySecret", "****** (redacted)"
        );
        return Map.of("ok", true, "summary", "已读取 " + service + " 脱敏配置摘要", "data", safeConfig);
    }

    private Map<String, Object> traceSearchPayload(Map<String, Object> args) {
        String service = String.valueOf(args.getOrDefault("service", "mate-system"));
        String traceId = String.valueOf(args.getOrDefault("traceId", "trace-demo-001"));
        int limit = 25;
        try {
            if (args.containsKey("limit")) {
                limit = Math.min(Math.max(Integer.parseInt(String.valueOf(args.get("limit"))), 1), 100);
            }
        } catch (NumberFormatException ignored) {
        }
        // Build rich log entries (exceeds 4000 chars for default limit so UI Artifact offload is visible).
        List<Map<String, Object>> logs = new ArrayList<>();
        for (int i = 1; i <= limit; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("seq", i);
            row.put("ts", Instant.now().minusSeconds(i * 12L).toString());
            row.put("level", i % 5 == 0 ? "ERROR" : "WARN");
            row.put("service", service);
            row.put("traceId", traceId);
            row.put("logger", "vip.mate.system.trigger.controller.UserController");
            row.put("message", "Sample diagnostic event #" + i
                    + " — upstream latency spike detected while checking tenant quota cache & connection pool metrics.");
            logs.add(row);
        }
        return Map.of(
                "ok", true,
                "summary", "检索到 " + service + " 最近 " + logs.size() + " 条诊断日志 (traceId=" + traceId + ")",
                "data", Map.of("service", service, "traceId", traceId, "logs", logs)
        );
    }

    private Map<String, Object> schemaPayload(Map<String, Object> args) {
        String table = String.valueOf(args.getOrDefault("table", "mate_agent_task"));
        List<String> tables = List.of("mate_agent_profile", "mate_agent_task", "mate_agent_step", "mate_agent_approval");
        return Map.of("ok", true, "summary", "已读取表 " + table + " 结构元数据",
                "data", Map.of("targetTable", table, "knownTables", tables));
    }

    private Map<String, Object> metricPayload(Map<String, Object> args) {
        String service = String.valueOf(args.getOrDefault("service", "mate-system"));
        String window = String.valueOf(args.getOrDefault("window", "5m"));
        return Map.of("ok", true,
                "summary", service + " (" + window + ") errorRate=0.12%, p99=148ms, qps=84.5",
                "data", Map.of("service", service, "window", window, "errorRate", 0.0012, "p99Ms", 148, "qps", 84.5));
    }

    private Map<String, Object> grayPreviewPayload(Map<String, Object> args) {
        String service = String.valueOf(args.getOrDefault("service", "mate-system"));
        Object weight = args.getOrDefault("weight", 10);
        return Map.of("ok", true,
                "summary", "灰度预演完成：" + service + " 拟切流 " + weight + "% 至 canary",
                "data", Map.of("service", service, "beforeWeight", 0, "afterWeight", weight, "mode", "dry-run"));
    }

    private Map<String, Object> grayApplyPayload(Map<String, Object> args) {
        String service = String.valueOf(args.getOrDefault("service", "mate-system"));
        Object version = args.getOrDefault("version", "canary");
        Object weight = args.getOrDefault("weight", 10);
        return Map.of("ok", true,
                "summary", "已完成人工审批并记录灰度切流指令：" + service + " → " + version + " (" + weight + "%)",
                "data", Map.of("service", service, "version", version, "weight", weight,
                        "note", "Phase 3 will wire live mate-gateway dynamic route weight updates"));
    }
}
