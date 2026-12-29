package vip.mate.agent.infrastructure.mcp.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * REST-to-MCP gateway adapter for RAGFlow, WeKnora, and Dify knowledge/workflow engines.
 */
@Component
public class KnowledgeRagGatewayAdapter implements ConnectorGatewayAdapter {

    private final ConnectorSecurityPolicyService securityPolicy;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public KnowledgeRagGatewayAdapter(ConnectorSecurityPolicyService securityPolicy, ObjectMapper objectMapper) {
        this.securityPolicy = securityPolicy;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .executor(Executors.newVirtualThreadPerTaskExecutor())
                .connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("ragflow", "weknora", "dify");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        if ("dify".equals(spec.kind())) {
            return List.of(
                    new ConnectorToolDescriptor("run_workflow", "运行 Dify 工作流", "触发已发布的 Dify Workflow 并返回输出",
                            "{\"type\":\"object\",\"properties\":{\"inputs\":{\"type\":\"object\"},\"user\":{\"type\":\"string\"}},\"required\":[\"inputs\"]}", false, false, "L1"),
                    new ConnectorToolDescriptor("get_app_info", "查询应用信息", "读取 Dify 应用元数据与输入参数",
                            "{\"type\":\"object\",\"properties\":{}}", true, false, "L0")
            );
        }
        return List.of(
                new ConnectorToolDescriptor("list_datasets", "列出知识库", "查看可检索的知识库/数据集清单",
                        "{\"type\":\"object\",\"properties\":{}}", true, false, "L0"),
                new ConnectorToolDescriptor("search_knowledge", "混合检索知识库", "执行语义+关键词混合召回并返回切片引用",
                        "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"},\"datasetId\":{\"type\":\"string\"},\"topK\":{\"type\":\"integer\"}},\"required\":[\"query\"]}", true, false, "L0")
        );
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        long start = System.currentTimeMillis();
        String base = resolveBase(spec);
        if (base.isBlank()) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    "请填写服务地址 Base URL", 0L, 0, List.of(), "MISSING_URL", 0, "OK");
        }
        String url = switch (spec.kind()) {
            case "dify" -> base + "/info";
            case "weknora" -> base + "/api/v1/knowledge-bases";
            default -> base + "/api/v1/datasets?page=1&page_size=1";
        };
        try {
            HttpResponse<String> resp = send(url, "GET", null, spec);
            long latency = System.currentTimeMillis() - start;
            if (resp.statusCode() == 401 || resp.statusCode() == 403) {
                return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                        "API Key 无效 HTTP " + resp.statusCode(), latency, 0, List.of(), "AUTH_ERROR", resp.statusCode(), "EXPIRED");
            }
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            List<ConnectorToolDescriptor> tools = listTools(spec);
            return new ConnectorProbeResult(spec.connectorId(), ok, ok ? "READY" : "ERROR",
                    ok ? spec.kind() + " 知识网关连通成功" : "HTTP " + resp.statusCode(),
                    latency, ok ? tools.size() : 0, ok ? tools : List.of(), ok ? "" : "HTTP_" + resp.statusCode(),
                    resp.statusCode(), "OK");
        } catch (Exception e) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    e.getMessage(), System.currentTimeMillis() - start, 0, List.of(), "PROBE_FAILED", 0, "OK");
        }
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        String base = resolveBase(spec);
        if (base.isBlank()) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "缺少 Base URL", true, false, 0L, "MISSING_URL");
        }
        try {
            HttpResponse<String> resp;
            if ("dify".equals(spec.kind())) {
                if ("get_app_info".equals(toolName)) {
                    resp = send(base + "/info", "GET", null, spec);
                } else if ("run_workflow".equals(toolName)) {
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("inputs", args.getOrDefault("inputs", Map.of()));
                    body.put("response_mode", "blocking");
                    body.put("user", String.valueOf(args.getOrDefault("user", "mate-agent")));
                    resp = send(base + "/workflows/run", "POST", objectMapper.writeValueAsString(body), spec);
                } else {
                    return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                            "不支持的工具: " + toolName, true, false, 0L, "UNKNOWN_TOOL");
                }
            } else if ("list_datasets".equals(toolName)) {
                String url = "weknora".equals(spec.kind()) ? base + "/api/v1/knowledge-bases" : base + "/api/v1/datasets?page=1&page_size=20";
                resp = send(url, "GET", null, spec);
            } else if ("search_knowledge".equals(toolName)) {
                String query = String.valueOf(args.getOrDefault("query", ""));
                int topK = args.get("topK") instanceof Number n ? n.intValue() : 5;
                String url = "weknora".equals(spec.kind()) ? base + "/api/v1/knowledge-search" : base + "/api/v1/retrieval";
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("question", query);
                body.put("query", query);
                body.put("top_k", topK);
                if (args.get("datasetId") != null) {
                    body.put("dataset_ids", List.of(String.valueOf(args.get("datasetId"))));
                }
                resp = send(url, "POST", objectMapper.writeValueAsString(body), spec);
            } else {
                return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                        "不支持的工具: " + toolName, true, false, 0L, "UNKNOWN_TOOL");
            }
            long latency = System.currentTimeMillis() - start;
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, ok,
                    resp.body(), !ok, false, latency, ok ? "" : "HTTP_" + resp.statusCode());
        } catch (Exception e) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    e.getMessage(), true, false, System.currentTimeMillis() - start, "GATEWAY_ERROR");
        }
    }

    private HttpResponse<String> send(String url, String method, String body, ConnectorSpec spec) throws Exception {
        var check = securityPolicy.validateRemoteEndpoint(url, false, false);
        if (!check.valid()) {
            throw new SecurityException(check.reason());
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(spec.timeoutMs()))
                .header("Accept", "application/json");
        String apiKey = spec.credentials().getOrDefault("api_key", spec.credentials().getOrDefault("token", ""));
        if (!apiKey.isBlank()) {
            b.header("Authorization", "Bearer " + apiKey);
            b.header("X-API-Key", apiKey);
        }
        if ("POST".equals(method)) {
            b.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body == null ? "{}" : body, StandardCharsets.UTF_8));
        } else {
            b.GET();
        }
        return httpClient.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String resolveBase(ConnectorSpec spec) {
        String raw = spec.credentials().getOrDefault("base_url", spec.endpointUrl());
        return raw == null ? "" : raw.trim().replaceAll("/+$", "");
    }
}
