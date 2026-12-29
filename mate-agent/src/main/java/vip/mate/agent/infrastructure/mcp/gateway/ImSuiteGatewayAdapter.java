package vip.mate.agent.infrastructure.mcp.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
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
 * Protocol gateway adapter for Feishu, WeCom, and DingTalk enterprise IM suites.
 */
@Component
public class ImSuiteGatewayAdapter implements ConnectorGatewayAdapter {

    private final ObjectMapper objectMapper;
    private final ConnectorGatewayHttpClient gatewayHttpClient;

    @Autowired
    public ImSuiteGatewayAdapter(ObjectMapper objectMapper, ConnectorGatewayHttpClient gatewayHttpClient) {
        this.objectMapper = objectMapper;
        this.gatewayHttpClient = gatewayHttpClient;
    }

    /** Convenience constructor for unit tests. */
    public ImSuiteGatewayAdapter(ConnectorSecurityPolicyService securityPolicy, ObjectMapper objectMapper) {
        this(objectMapper, new ConnectorGatewayHttpClient(securityPolicy));
    }

    @Override
    public Set<String> supportedKinds() {
        return Set.of("feishu", "wecom", "dingtalk");
    }

    @Override
    public List<ConnectorToolDescriptor> listTools(ConnectorSpec spec) {
        return List.of(
                new ConnectorToolDescriptor("check_app_token", "校验应用凭证", "测试企业应用 AppID/Secret 获取 AccessToken 状态",
                        "{\"type\":\"object\",\"properties\":{}}", true, false, "L0"),
                new ConnectorToolDescriptor("send_group_message", "发送群通知", "通过机器人 Webhook 或 OpenAPI 发送文本消息",
                        "{\"type\":\"object\",\"properties\":{\"content\":{\"type\":\"string\"},\"webhookUrl\":{\"type\":\"string\"}},\"required\":[\"content\"]}", false, false, "L1")
        );
    }

    @Override
    public ConnectorProbeResult probe(ConnectorSpec spec) {
        long start = System.currentTimeMillis();
        boolean hasCreds = !spec.credentials().isEmpty();
        if (!hasCreds) {
            return new ConnectorProbeResult(spec.connectorId(), false, "ERROR",
                    "请配置应用凭证（AppID/Secret 或 CorpID/Secret）", 0L, 0, List.of(), "MISSING_CREDS", 0, "REQUIRED");
        }
        ConnectorToolInvokeResult tokRes = checkToken(spec, start);
        List<ConnectorToolDescriptor> tools = listTools(spec);
        return new ConnectorProbeResult(
                spec.connectorId(), tokRes.success(), tokRes.success() ? "READY" : "ERROR",
                tokRes.output(), tokRes.latencyMs(), tokRes.success() ? tools.size() : 0,
                tokRes.success() ? tools : List.of(), tokRes.errorCode(), 0,
                tokRes.success() ? "OK" : "EXPIRED"
        );
    }

    @Override
    public ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> args) {
        long start = System.currentTimeMillis();
        if ("check_app_token".equals(toolName)) {
            return checkToken(spec, start);
        }
        if ("send_group_message".equals(toolName)) {
            String webhook = String.valueOf(args.getOrDefault("webhookUrl",
                    spec.credentials().getOrDefault("webhook_url", ""))).trim();
            String content = String.valueOf(args.getOrDefault("content", "")).trim();
            if (webhook.isBlank()) {
                return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                        "缺少 webhookUrl 参数或实例凭证", true, false, 0L, "MISSING_WEBHOOK");
            }
            try {
                gatewayHttpClient.validateSafeUrl(webhook, true, false, false);
            } catch (SecurityException se) {
                return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                        "SSRF 拦截: " + se.getMessage(), true, false, 0L, "POLICY_DENIED");
            }
            try {
                Map<String, Object> payload = switch (spec.kind()) {
                    case "feishu" -> Map.of("msg_type", "text", "content", Map.of("text", content));
                    default -> Map.of("msgtype", "text", "text", Map.of("content", content));
                };
                HttpRequest req = HttpRequest.newBuilder(URI.create(webhook))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                        .build();
                ConnectorGatewayHttpClient.BoundedHttpResponse resp = gatewayHttpClient.sendBounded(req);
                boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
                return new ConnectorToolInvokeResult(spec.connectorId(), toolName, ok, resp.body(), !ok, false,
                        System.currentTimeMillis() - start, ok ? "" : "HTTP_" + resp.statusCode());
            } catch (Exception e) {
                return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false, e.getMessage(), true, false,
                        System.currentTimeMillis() - start, "SEND_FAILED");
            }
        }
        return new ConnectorToolInvokeResult(spec.connectorId(), toolName, false,
                "不支持的工具: " + toolName, true, false, 0L, "UNKNOWN_TOOL");
    }

    private ConnectorToolInvokeResult checkToken(ConnectorSpec spec, long start) {
        try {
            HttpRequest req = switch (spec.kind()) {
                case "feishu" -> HttpRequest.newBuilder(URI.create("https://open.feishu.cn/open-apis/auth/v3/tenant_access_token/internal"))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of(
                                "app_id", spec.credentials().getOrDefault("app_id", ""),
                                "app_secret", spec.credentials().getOrDefault("app_secret", "")
                        )), StandardCharsets.UTF_8)).build();
                case "dingtalk" -> HttpRequest.newBuilder(URI.create("https://api.dingtalk.com/v1.0/oauth2/accessToken"))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of(
                                "appKey", spec.credentials().getOrDefault("app_key", ""),
                                "appSecret", spec.credentials().getOrDefault("app_secret", "")
                        )), StandardCharsets.UTF_8)).build();
                default -> HttpRequest.newBuilder(URI.create(
                        "https://qyapi.weixin.qq.com/cgi-bin/gettoken?corpid="
                                + URLEncoder.encode(spec.credentials().getOrDefault("corp_id", ""), StandardCharsets.UTF_8)
                                + "&corpsecret="
                                + URLEncoder.encode(spec.credentials().getOrDefault("corp_secret", ""), StandardCharsets.UTF_8)))
                        .timeout(Duration.ofSeconds(8)).GET().build();
            };
            ConnectorGatewayHttpClient.BoundedHttpResponse resp = gatewayHttpClient.sendBounded(req);
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300
                    && !resp.body().contains("\"errcode\":4") && !resp.body().contains("\"code\":10");
            return new ConnectorToolInvokeResult(spec.connectorId(), "check_app_token", ok,
                    ok ? spec.kind() + " 应用凭证验证通过" : "凭证验证失败: " + resp.body(),
                    !ok, false, System.currentTimeMillis() - start, ok ? "" : "AUTH_ERROR");
        } catch (Exception e) {
            return new ConnectorToolInvokeResult(spec.connectorId(), "check_app_token", false,
                    e.getMessage(), true, false, System.currentTimeMillis() - start, "PROBE_FAILED");
        }
    }
}
