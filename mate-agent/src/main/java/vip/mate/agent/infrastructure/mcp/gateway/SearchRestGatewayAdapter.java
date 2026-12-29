package vip.mate.agent.infrastructure.mcp.gateway;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * REST-to-MCP search gateway adapter for Brave Search and OpenAlex academic graph.
 */
@Component
public class SearchRestGatewayAdapter implements ConnectorGatewayAdapter {

    private final ConnectorGatewayHttpClient gatewayHttpClient;

    @Autowired
    public SearchRestGatewayAdapter(ConnectorGatewayHttpClient gatewayHttpClient) {
        this.gatewayHttpClient = gatewayHttpClient;
    }

    /** Convenience constructor for unit tests. */
    public SearchRestGatewayAdapter() {
        this(new ConnectorGatewayHttpClient(new ConnectorSecurityPolicyService()));
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("brave-search", "openalex");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        if ("openalex".equals(spec.kind())) {
            return List.of(new ConnectorToolDescriptor("search_papers", "检索学术论文", "按关键词查询 OpenAlex 全球论文与引用元数据",
                    "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"},\"limit\":{\"type\":\"integer\"}},\"required\":[\"query\"]}", true, false, "L0"));
        }
        return List.of(new ConnectorToolDescriptor("web_search", "联网搜索", "通过 Brave Search API 检索最新网页结果",
                "{\"type\":\"object\",\"properties\":{\"query\":{\"type\":\"string\"},\"count\":{\"type\":\"integer\"}},\"required\":[\"query\"]}", true, false, "L0"));
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        long start = System.currentTimeMillis();
        Map<String, Object> sample = Map.of("query", "spring boot", "count", 1, "limit", 1);
        String tool = "openalex".equals(spec.kind()) ? "search_papers" : "web_search";
        ConnectorToolInvokeResult res = invoke(spec, tool, sample);
        List<ConnectorToolDescriptor> tools = listTools(spec);
        return new ConnectorProbeResult(spec.connectorId(), res.success(), res.success() ? "READY" : "ERROR",
                res.success() ? spec.kind() + " 搜索网关就绪" : res.output(),
                System.currentTimeMillis() - start, res.success() ? tools.size() : 0,
                res.success() ? tools : List.of(), res.errorCode(), 0,
                "AUTH_ERROR".equals(res.errorCode()) ? "EXPIRED" : "OK");
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        String query = URLEncoder.encode(String.valueOf(args.getOrDefault("query", "")), StandardCharsets.UTF_8);
        try {
            HttpRequest.Builder b;
            if ("openalex".equals(spec.kind())) {
                int limit = args.get("limit") instanceof Number n ? Math.min(n.intValue(), 15) : 5;
                String mailto = spec.credentials().getOrDefault("api_key", "");
                String url = "https://api.openalex.org/works?search=" + query + "&per-page=" + limit
                        + (mailto.contains("@") ? "&mailto=" + URLEncoder.encode(mailto, StandardCharsets.UTF_8) : "");
                b = HttpRequest.newBuilder(URI.create(url)).GET();
            } else {
                int count = args.get("count") instanceof Number n ? Math.min(n.intValue(), 10) : 5;
                String key = spec.credentials().getOrDefault("api_key", "");
                if (key.isBlank()) {
                    return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                            "缺少 Brave Search API Key", true, false, 0L, "AUTH_ERROR");
                }
                b = HttpRequest.newBuilder(URI.create("https://api.search.brave.com/res/v1/web/search?q=" + query + "&count=" + count))
                        .header("X-Subscription-Token", key)
                        .header("Accept", "application/json")
                        .GET();
            }
            ConnectorGatewayHttpClient.BoundedHttpResponse resp = gatewayHttpClient.sendBounded(
                    b.timeout(Duration.ofSeconds(10)).build());
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            String errCode = ok ? "" : (resp.statusCode() == 401 || resp.statusCode() == 403 ? "AUTH_ERROR" : "HTTP_" + resp.statusCode());
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, ok, resp.body(), !ok, false,
                    System.currentTimeMillis() - start, errCode);
        } catch (Exception e) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false, e.getMessage(), true, false,
                    System.currentTimeMillis() - start, "SEARCH_FAILED");
        }
    }
}
