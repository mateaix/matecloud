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
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * CalDAV WebDAV gateway adapter using standard PROPFIND/REPORT calls.
 */
@Component
public class CalDavGatewayAdapter implements ConnectorGatewayAdapter {

    private static final String PROPFIND_BODY = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop><d:displayname/><d:resourcetype/></d:prop>
            </d:propfind>
            """;

    private final ConnectorSecurityPolicyService securityPolicy;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .executor(Executors.newVirtualThreadPerTaskExecutor())
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public CalDavGatewayAdapter(ConnectorSecurityPolicyService securityPolicy) {
        this.securityPolicy = securityPolicy;
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("caldav");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return List.of(new ConnectorToolDescriptor("list_calendars", "列出日历集", "通过 CalDAV PROPFIND 查询用户可用日历目录",
                "{\"type\":\"object\",\"properties\":{}}", true, false, "L0"));
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        long start = System.currentTimeMillis();
        ConnectorToolInvokeResult res = invoke(spec, "list_calendars", Map.of());
        List<ConnectorToolDescriptor> tools = listTools(spec);
        return new ConnectorProbeResult(spec.connectorId(), res.success(), res.success() ? "READY" : "ERROR",
                res.success() ? "CalDAV 服务连通成功" : res.output(),
                System.currentTimeMillis() - start, res.success() ? tools.size() : 0,
                res.success() ? tools : List.of(), res.errorCode(), 0,
                "AUTH_ERROR".equals(res.errorCode()) ? "EXPIRED" : "OK");
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        String url = spec.credentials().getOrDefault("base_url", spec.endpointUrl()).trim();
        var check = securityPolicy.validateRemoteEndpoint(url, true, false);
        if (!check.valid()) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                    "SSRF 拦截: " + check.reason(), true, false, 0L, "POLICY_DENIED");
        }
        String user = spec.credentials().getOrDefault("username", "");
        String pass = spec.credentials().getOrDefault("password", "");
        String basic = Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Depth", "1")
                    .header("Content-Type", "application/xml; charset=utf-8")
                    .header("Authorization", "Basic " + basic)
                    .method("PROPFIND", HttpRequest.BodyPublishers.ofString(PROPFIND_BODY, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            boolean ok = resp.statusCode() == 207 || (resp.statusCode() >= 200 && resp.statusCode() < 300);
            String errCode = ok ? "" : (resp.statusCode() == 401 || resp.statusCode() == 403 ? "AUTH_ERROR" : "HTTP_" + resp.statusCode());
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, ok, resp.body(), !ok, false,
                    System.currentTimeMillis() - start, errCode);
        } catch (Exception e) {
            return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false, e.getMessage(), true, false,
                    System.currentTimeMillis() - start, "CALDAV_FAILED");
        }
    }
}
