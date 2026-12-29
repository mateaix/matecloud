package vip.mate.agent.infrastructure.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ConnectorHealthPort;
import vip.mate.agent.domain.adapter.port.ConnectorMcpClientPort;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorPromptDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorPromptResult;
import vip.mate.agent.domain.model.valobj.ConnectorResourceContent;
import vip.mate.agent.domain.model.valobj.ConnectorResourceDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.model.valobj.DlpRedactionResult;
import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.domain.service.DlpRedactionDomainService;
import vip.mate.agent.infrastructure.mcp.gateway.ConnectorGatewayDispatcher;
import vip.mate.agent.types.enums.ConnectorFailureKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Real MCP Java SDK adapter implementing {@link ConnectorMcpClientPort} over Streamable HTTP,
 * SSE, STDIO, and INTERNAL platform tool bridges with DLP redaction and health telemetry.
 */
@Slf4j
@Component
public class SpringAiMcpClientAdapter implements ConnectorMcpClientPort {

    private static final int MAX_OUTPUT_CHARS = 64_000;
    private static final Set<String> DESTRUCTIVE_VERBS = Set.of(
            "delete", "remove", "drop", "truncate", "destroy", "exec", "shell",
            "deploy", "rollback", "kill", "terminate", "wipe", "purge", "force_push"
    );
    private static final Set<String> WRITE_VERBS = Set.of(
            "create", "update", "write", "put", "post", "patch", "send",
            "merge", "approve", "close", "comment", "trigger", "restart", "scale"
    );

    private final McpClientPoolManager poolManager;
    private final ConnectorHealthPort healthPort;
    private final ObjectProvider<PlatformToolPort> platformToolPortProvider;
    private final ObjectProvider<ConnectorGatewayDispatcher> gatewayDispatcherProvider;
    private final ObjectMapper objectMapper;
    private final DlpRedactionDomainService dlpService = new DlpRedactionDomainService();

    @org.springframework.beans.factory.annotation.Autowired
    public SpringAiMcpClientAdapter(McpClientPoolManager poolManager,
                                    ConnectorHealthPort healthPort,
                                    ObjectProvider<PlatformToolPort> platformToolPortProvider,
                                    ObjectProvider<ConnectorGatewayDispatcher> gatewayDispatcherProvider,
                                    ObjectMapper objectMapper) {
        this.poolManager = poolManager;
        this.healthPort = healthPort;
        this.platformToolPortProvider = platformToolPortProvider;
        this.gatewayDispatcherProvider = gatewayDispatcherProvider;
        this.objectMapper = objectMapper;
    }

    public SpringAiMcpClientAdapter(McpClientPoolManager poolManager,
                                    ConnectorHealthPort healthPort,
                                    ObjectProvider<PlatformToolPort> platformToolPortProvider,
                                    ObjectMapper objectMapper) {
        this(poolManager, healthPort, platformToolPortProvider, null, objectMapper);
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        return doProbe(spec, false);
    }

    @Override
    public ConnectorProbeResult probeTransient(ConnectorSpec spec) {
        return doProbe(spec, true);
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        if (isInternal(spec)) {
            return listInternalTools();
        }
        ConnectorGatewayDispatcher gw = findGateway(spec);
        if (gw != null) {
            return gw.listTools(spec);
        }
        long start = System.currentTimeMillis();
        try {
            List<ConnectorToolDescriptor> tools = poolManager.withClient(spec, this::fetchAllTools);
            healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(),
                    System.currentTimeMillis() - start);
            return tools;
        } catch (SecurityException e) {
            // Policy denial is a configuration block, not an upstream outage.
            throw e;
        } catch (Exception e) {
            healthPort.recordFailure(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(),
                    extractHttpStatus(e.getMessage()), e.getMessage(), System.currentTimeMillis() - start);
            throw e;
        }
    }

    @Override
    public ConnectorToolInvokeResult invokeTool(ConnectorSpec spec, String toolName, Map<String, Object> arguments) {
        long start = System.currentTimeMillis();
        if (!healthPort.isAvailable(spec.tenantId(), spec.connectorId())) {
            long rem = healthPort.cooldownRemainingSec(spec.tenantId(), spec.connectorId());
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "连接器当前处于熔断冷却期（剩余 " + rem + "s）", true, false, 0L, "CIRCUIT_OPEN");
        }
        if (isInternal(spec)) {
            return invokeInternalTool(spec, toolName, arguments, start);
        }
        ConnectorGatewayDispatcher gw = findGateway(spec);
        if (gw != null) {
            ConnectorToolInvokeResult res = gw.invoke(spec, toolName, arguments);
            if (res.success()) {
                healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(), res.latencyMs());
            } else if (!"POLICY_DENIED".equals(res.errorCode()) && !"SQL_POLICY_DENIED".equals(res.errorCode())) {
                healthPort.recordFailure(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(),
                        "AUTH_ERROR".equals(res.errorCode()) ? 401 : 0, res.output(), res.latencyMs());
            }
            return res;
        }
        try {
            McpSchema.CallToolRequest req = new McpSchema.CallToolRequest(
                    toolName, arguments == null ? Map.of() : arguments);
            McpSchema.CallToolResult result = poolManager.withClient(spec, client -> client.callTool(req));
            long latency = System.currentTimeMillis() - start;
            String raw = extractCallOutput(result);
            if (raw.length() > MAX_OUTPUT_CHARS) {
                raw = raw.substring(0, MAX_OUTPUT_CHARS) + "\n...[OUTPUT_TRUNCATED]";
            }
            DlpRedactionResult dlp = dlpService.redact(raw);
            boolean isErr = Boolean.TRUE.equals(result.isError());
            if (isErr) {
                healthPort.recordFailure(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(),
                        0, dlp.redactedText(), latency);
            } else {
                healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(), latency);
            }
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, !isErr,
                    dlp.redactedText(), isErr, dlp.hitCount() > 0, latency, isErr ? "MCP_TOOL_ERROR" : "");
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            int httpStatus = extractHttpStatus(e.getMessage());
            ConnectorFailureKind fk = healthPort.recordFailure(spec.tenantId(), spec.connectorId(),
                    spec.kind(), spec.kind(), httpStatus, e.getMessage(), latency);
            DlpRedactionResult dlp = dlpService.redact(e.getMessage() == null ? "MCP invocation failed" : e.getMessage());
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    dlp.redactedText(), true, dlp.hitCount() > 0, latency, fk.name());
        }
    }

    @Override
    public List<ConnectorResourceDescriptor> listResources(ConnectorSpec spec) {
        if (isInternal(spec) || findGateway(spec) != null) {
            return List.of();
        }
        return poolManager.withClient(spec, client -> {
            McpSchema.ListResourcesResult res = client.listResources();
            if (res == null || res.resources() == null) {
                return List.of();
            }
            return res.resources().stream()
                    .map(r -> new ConnectorResourceDescriptor(r.uri(), r.name(), r.description(), r.mimeType()))
                    .toList();
        });
    }

    @Override
    public ConnectorResourceContent readResource(ConnectorSpec spec, String uri) {
        if (isInternal(spec) || findGateway(spec) != null) {
            return new ConnectorResourceContent(uri, "text/plain", "当前模式暂不支持 Resources 读取", false);
        }
        return poolManager.withClient(spec, client -> {
            McpSchema.ReadResourceResult res = client.readResource(new McpSchema.ReadResourceRequest(uri));
            StringBuilder sb = new StringBuilder();
            String mime = "text/plain";
            if (res != null && res.contents() != null) {
                for (McpSchema.ResourceContents c : res.contents()) {
                    if (c.mimeType() != null && !c.mimeType().isBlank()) mime = c.mimeType();
                    if (c instanceof McpSchema.TextResourceContents tc && tc.text() != null) {
                        if (!sb.isEmpty()) sb.append('\n');
                        sb.append(tc.text());
                    } else if (c instanceof McpSchema.BlobResourceContents bc) {
                        if (!sb.isEmpty()) sb.append('\n');
                        sb.append("[BINARY_BLOB mime=").append(mime).append("]");
                    }
                }
            }
            String text = sb.toString();
            if (text.length() > MAX_OUTPUT_CHARS) {
                text = text.substring(0, MAX_OUTPUT_CHARS) + "\n...[RESOURCE_TRUNCATED]";
            }
            DlpRedactionResult dlp = dlpService.redact(text);
            return new ConnectorResourceContent(uri, mime, dlp.redactedText(), dlp.hitCount() > 0);
        });
    }

    @Override
    public List<ConnectorPromptDescriptor> listPrompts(ConnectorSpec spec) {
        if (isInternal(spec) || findGateway(spec) != null) {
            return List.of();
        }
        return poolManager.withClient(spec, client -> {
            McpSchema.ListPromptsResult res = client.listPrompts();
            if (res == null || res.prompts() == null) {
                return List.of();
            }
            return res.prompts().stream()
                    .map(p -> new ConnectorPromptDescriptor(
                            p.name(),
                            p.description(),
                            p.arguments() == null ? List.of() : p.arguments().stream().map(McpSchema.PromptArgument::name).toList()
                    )).toList();
        });
    }

    @Override
    public ConnectorPromptResult getPrompt(ConnectorSpec spec, String promptName, Map<String, Object> arguments) {
        if (isInternal(spec) || findGateway(spec) != null) {
            return new ConnectorPromptResult(promptName, "当前模式暂不支持 Prompts 模板渲染", false);
        }
        return poolManager.withClient(spec, client -> {
            McpSchema.GetPromptResult res = client.getPrompt(new McpSchema.GetPromptRequest(
                    promptName, arguments == null ? Map.of() : arguments));
            StringBuilder sb = new StringBuilder();
            if (res != null && res.messages() != null) {
                for (McpSchema.PromptMessage pm : res.messages()) {
                    if (!sb.isEmpty()) sb.append("\n\n");
                    sb.append("[").append(pm.role()).append("] ");
                    if (pm.content() instanceof McpSchema.TextContent tc) {
                        sb.append(tc.text());
                    } else {
                        sb.append(pm.content());
                    }
                }
            }
            DlpRedactionResult dlp = dlpService.redact(sb.toString());
            return new ConnectorPromptResult(res == null ? "" : res.description(), dlp.redactedText(), dlp.hitCount() > 0);
        });
    }

    @Override
    public void evictClient(String tenantId, String connectorId) {
        poolManager.evict(tenantId, connectorId);
    }

    private ConnectorProbeResult doProbe(ConnectorSpec spec, boolean transientClient) {
        long start = System.currentTimeMillis();
        if (isInternal(spec)) {
            List<ConnectorToolDescriptor> tools = listInternalTools();
            long latency = System.currentTimeMillis() - start;
            if (!transientClient) {
                healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(), latency);
            }
            return new ConnectorProbeResult(spec.connectorId(), true, "READY",
                    "内置观测桥接就绪，发现 " + tools.size() + " 个工具",
                    latency, tools.size(), tools, "", 200, "OK");
        }
        ConnectorGatewayDispatcher gw = findGateway(spec);
        if (gw != null) {
            ConnectorProbeResult res = gw.probe(spec);
            if (!transientClient) {
                if (res.reachable()) {
                    healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(), res.latencyMs());
                } else {
                    healthPort.recordFailure(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(),
                            res.httpStatus(), res.detail(), res.latencyMs());
                }
            }
            return res;
        }
        try {
            List<ConnectorToolDescriptor> tools = transientClient
                    ? poolManager.withTransientClient(spec, this::fetchAllTools)
                    : poolManager.withClient(spec, this::fetchAllTools);
            long latency = System.currentTimeMillis() - start;
            if (!transientClient) {
                healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(), latency);
            }
            return new ConnectorProbeResult(spec.connectorId(), true, "READY",
                    "MCP 握手成功（" + spec.transportType() + "），发现 " + tools.size() + " 个工具",
                    latency, tools.size(), tools, "", 200, "OK");
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            String msg = safeErrorMessage(e);
            int httpStatus = extractHttpStatus(msg);
            String authStatus = (httpStatus == 401 || httpStatus == 403) ? "EXPIRED" : "OK";
            String errorCode = (e instanceof SecurityException) ? "POLICY_DENIED"
                    : (httpStatus == 401 || httpStatus == 403 ? "AUTH_ERROR" : "PROBE_FAILED");
            if (!transientClient) {
                healthPort.recordFailure(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(),
                        httpStatus, msg, latency);
            }
            return new ConnectorProbeResult(spec.connectorId(), false,
                    "POLICY_DENIED".equals(errorCode) ? "BLOCKED" : "ERROR",
                    msg, latency, 0, List.of(), errorCode, httpStatus, authStatus);
        }
    }

    private List<ConnectorToolDescriptor> fetchAllTools(McpSyncClient client) {
        List<ConnectorToolDescriptor> out = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            McpSchema.ListToolsResult page = (cursor == null || cursor.isBlank())
                    ? client.listTools()
                    : client.listTools(cursor);
            if (page.tools() != null) {
                for (McpSchema.Tool t : page.tools()) {
                    out.add(toDescriptor(t));
                }
            }
            cursor = page.nextCursor();
            pages++;
        } while (cursor != null && !cursor.isBlank() && pages < 20);
        return out;
    }

    private ConnectorToolDescriptor toDescriptor(McpSchema.Tool tool) {
        boolean readOnly = false;
        boolean destructive = false;
        String title = tool.title() != null ? tool.title() : tool.name();
        if (tool.annotations() != null) {
            readOnly = Boolean.TRUE.equals(tool.annotations().readOnlyHint());
            destructive = Boolean.TRUE.equals(tool.annotations().destructiveHint());
            if ((title == null || title.isBlank()) && tool.annotations().title() != null) {
                title = tool.annotations().title();
            }
        }
        String riskLevel = classifyRisk(tool.name(), readOnly, destructive);
        String schemaJson = "{}";
        if (tool.inputSchema() != null) {
            try {
                schemaJson = objectMapper.writeValueAsString(tool.inputSchema());
            } catch (Exception e) {
                schemaJson = "{}";
            }
        }
        return new ConnectorToolDescriptor(
                tool.name(), title, tool.description(), schemaJson, readOnly, destructive, riskLevel);
    }

    private String classifyRisk(String toolName, boolean readOnly, boolean destructive) {
        if (destructive) {
            return "L2";
        }
        String lower = toolName == null ? "" : toolName.toLowerCase(Locale.ROOT);
        for (String verb : DESTRUCTIVE_VERBS) {
            if (lower.contains(verb)) {
                return "L2";
            }
        }
        if (readOnly) {
            return "L0";
        }
        for (String verb : WRITE_VERBS) {
            if (lower.contains(verb)) {
                return "L1";
            }
        }
        return "L0";
    }

    private List<ConnectorToolDescriptor> listInternalTools() {
        PlatformToolPort port = platformToolPortProvider == null ? null : platformToolPortProvider.getIfAvailable();
        if (port == null) {
            return List.of();
        }
        List<ToolDescriptor> tools = port.listTools();
        return tools.stream().map(t -> new ConnectorToolDescriptor(
                t.name(), t.name(), t.description(), t.inputSchemaJson(),
                "L0".equals(t.riskLevel().name()),
                "L2".equals(t.riskLevel().name()),
                t.riskLevel().name()
        )).toList();
    }

    private ConnectorToolInvokeResult invokeInternalTool(ConnectorSpec spec, String toolName,
                                                         Map<String, Object> arguments, long start) {
        PlatformToolPort port = platformToolPortProvider == null ? null : platformToolPortProvider.getIfAvailable();
        if (port == null) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "内置平台工具端口不可用", true, false, System.currentTimeMillis() - start, "UNAVAILABLE");
        }
        ToolExecutionResult res = port.invoke(toolName, arguments == null ? Map.of() : arguments);
        long latency = System.currentTimeMillis() - start;
        DlpRedactionResult dlp = dlpService.redact(res.rawPayload());
        if (res.success()) {
            healthPort.recordSuccess(spec.tenantId(), spec.connectorId(), spec.kind(), spec.kind(), latency);
        }
        return new ConnectorToolInvokeResult(spec.connectorId(), toolName, res.success(),
                dlp.redactedText(), !res.success(), dlp.hitCount() > 0, latency,
                res.success() ? "" : "INTERNAL_TOOL_ERROR");
    }

    private String extractCallOutput(McpSchema.CallToolResult result) {
        if (result == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (result.content() != null) {
            for (McpSchema.Content c : result.content()) {
                if (c instanceof McpSchema.TextContent tc) {
                    if (!sb.isEmpty()) sb.append('\n');
                    sb.append(tc.text());
                } else {
                    try {
                        if (!sb.isEmpty()) sb.append('\n');
                        sb.append(objectMapper.writeValueAsString(c));
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        if (sb.isEmpty() && result.structuredContent() != null) {
            try {
                sb.append(objectMapper.writeValueAsString(result.structuredContent()));
            } catch (Exception ignored) {
            }
        }
        return sb.toString();
    }

    private ConnectorGatewayDispatcher findGateway(ConnectorSpec spec) {
        if (gatewayDispatcherProvider == null || spec == null) {
            return null;
        }
        ConnectorGatewayDispatcher gw = gatewayDispatcherProvider.getIfAvailable();
        if (gw == null) {
            return null;
        }
        if (spec.transportType() == ConnectorTransportType.GATEWAY
                || spec.mcpMode() == ConnectorMcpMode.GATEWAY
                || gw.supports(spec.kind())) {
            return gw.supports(spec.kind()) ? gw : null;
        }
        return null;
    }

    private boolean isInternal(ConnectorSpec spec) {
        return spec.transportType() == ConnectorTransportType.INTERNAL
                || spec.mcpMode() == ConnectorMcpMode.INTERNAL;
    }

    private int extractHttpStatus(String msg) {
        if (msg == null || msg.isBlank()) {
            return 0;
        }
        for (int code : new int[]{401, 403, 404, 408, 429, 500, 502, 503, 504}) {
            if (msg.contains(" " + code) || msg.contains("status=" + code) || msg.contains("HTTP " + code)) {
                return code;
            }
        }
        return 0;
    }

    private String safeErrorMessage(Exception e) {
        String raw = e.getMessage() == null || e.getMessage().isBlank()
                ? e.getClass().getSimpleName() : e.getMessage();
        return dlpService.redact(raw).redactedText();
    }
}
