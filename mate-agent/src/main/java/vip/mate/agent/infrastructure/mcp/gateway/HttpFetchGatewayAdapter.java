package vip.mate.agent.infrastructure.mcp.gateway;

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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Safe public HTTP fetch gateway adapter translating web pages into clean text,
 * guarded by strict SSRF validation and redirect disabling.
 */
@Component
public class HttpFetchGatewayAdapter implements ConnectorGatewayAdapter {

    private static final int DEFAULT_MAX_LEN = 16_000;
    private final ConnectorSecurityPolicyService securityPolicy;
    private final HttpClient httpClient;
    private volatile boolean allowLoopbackForTest = false;

    public HttpFetchGatewayAdapter(ConnectorSecurityPolicyService securityPolicy) {
        this.securityPolicy = securityPolicy;
        this.httpClient = HttpClient.newBuilder()
                .executor(Executors.newVirtualThreadPerTaskExecutor())
                .connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public void setAllowLoopbackForTest(boolean allowLoopbackForTest) {
        this.allowLoopbackForTest = allowLoopbackForTest;
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("fetch");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return List.of(new ConnectorToolDescriptor(
                "fetch_url",
                "安全网页抓取",
                "抓取指定公网 HTTP/HTTPS 网页并提取纯文本/正文（强制 SSRF 防护）",
                "{\"type\":\"object\",\"properties\":{\"url\":{\"type\":\"string\",\"description\":\"目标公网 URL\"},\"maxLength\":{\"type\":\"integer\",\"description\":\"最大返回字符数\"}},\"required\":[\"url\"]}",
                true, false, "L0"
        ));
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        List<ConnectorToolDescriptor> tools = listTools(spec);
        return new ConnectorProbeResult(spec.connectorId(), true, "READY",
                "HTTP Fetch 安全网关就绪（已启用 SSRF 拦截与禁重定向）",
                2L, tools.size(), tools, "", 200, "OK");
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> arguments) {
        long start = System.currentTimeMillis();
        if (!"fetch_url".equals(toolName)) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "不支持的工具: " + toolName, true, false, 0L, "UNKNOWN_TOOL");
        }
        String url = String.valueOf(arguments.getOrDefault("url", "")).trim();
        var check = securityPolicy.validateRemoteEndpoint(url, false, false, allowLoopbackForTest);
        if (!check.valid()) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "SSRF 安全拦截: " + check.reason(), true, false, System.currentTimeMillis() - start, "POLICY_DENIED");
        }
        int maxLen = parseMaxLen(arguments.get("maxLength"), spec);
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(Math.min(spec.timeoutMs(), 20000)))
                    .header("User-Agent", "MateCloud-Agent-Fetch/5.2.8")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long latency = System.currentTimeMillis() - start;
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                        "HTTP " + resp.statusCode(), true, false, latency, "HTTP_" + resp.statusCode());
            }
            String text = stripHtml(resp.body());
            if (text.length() > maxLen) {
                text = text.substring(0, maxLen) + "\n...[TRUNCATED]";
            }
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, true, text, false, false, latency, "");
        } catch (Exception e) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    e.getMessage(), true, false, System.currentTimeMillis() - start, "FETCH_FAILED");
        }
    }

    private int parseMaxLen(Object arg, ConnectorSpec spec) {
        if (arg instanceof Number n && n.intValue() > 0) {
            return Math.min(n.intValue(), 64_000);
        }
        String fromCred = spec.credentials().get("max_length");
        if (fromCred != null && !fromCred.isBlank()) {
            try {
                return Math.min(Math.max(500, Integer.parseInt(fromCred.trim())), 64_000);
            } catch (NumberFormatException ignored) {
            }
        }
        return DEFAULT_MAX_LEN;
    }

    private String stripHtml(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        if (!body.contains("<")) {
            return body.trim();
        }
        return body
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<[^>]+>", " ")
                .replaceAll("&nbsp;", " ")
                .replaceAll("&amp;", "&")
                .replaceAll("&lt;", "<")
                .replaceAll("&gt;", ">")
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}
