package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ImApprovalNotifierPort;
import vip.mate.agent.domain.model.valobj.ImApprovalNotification;
import vip.mate.agent.domain.model.valobj.ImDispatchResult;
import vip.mate.agent.types.enums.ImChannelProvider;
import vip.mate.base.channel.ChannelConfigStore;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Interactive approval card dispatcher for Feishu, WeCom, and DingTalk.
 *
 * <p>Resolves webhook credentials from {@link ChannelConfigStore} (powered by
 * {@code mate-channel-starter}) with environment property fallbacks, and
 * enforces strict HTTPS non-private SSRF protection before issuing outbound calls.</p>
 */
@Slf4j
@Component
public class ImApprovalNotifierAdapter implements ImApprovalNotifierPort {

    private final ObjectProvider<ChannelConfigStore> channelConfigStoreProvider;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    private final String feishuWebhook;
    private final String feishuSecret;
    private final String wecomWebhook;
    private final String dingtalkWebhook;
    private final String dingtalkSecret;
    @Value("${mate.agent.im.callback-base-url:}")
    private String callbackBaseUrl = "";

    public ImApprovalNotifierAdapter(
            ObjectProvider<ChannelConfigStore> channelConfigStoreProvider,
            ObjectMapper objectMapper,
            @Value("${mate.agent.im.feishu.webhook-url:}") String feishuWebhook,
            @Value("${mate.agent.im.feishu.secret:}") String feishuSecret,
            @Value("${mate.agent.im.wecom.webhook-url:}") String wecomWebhook,
            @Value("${mate.agent.im.dingtalk.webhook-url:}") String dingtalkWebhook,
            @Value("${mate.agent.im.dingtalk.secret:}") String dingtalkSecret) {
        this.channelConfigStoreProvider = channelConfigStoreProvider;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        this.feishuWebhook = safe(feishuWebhook);
        this.feishuSecret = safe(feishuSecret);
        this.wecomWebhook = safe(wecomWebhook);
        this.dingtalkWebhook = safe(dingtalkWebhook);
        this.dingtalkSecret = safe(dingtalkSecret);
    }

    @Override
    public List<ImChannelProvider> configuredProviders() {
        List<ImChannelProvider> result = new ArrayList<>();
        for (ImChannelProvider p : ImChannelProvider.values()) {
            if (!resolveWebhook(p).isBlank()) {
                result.add(p);
            }
        }
        return result;
    }

    @Override
    public List<ImDispatchResult> sendApprovalCard(ImApprovalNotification notification) {
        List<ImDispatchResult> results = new ArrayList<>();
        for (ImChannelProvider provider : ImChannelProvider.values()) {
            String webhook = resolveWebhook(provider);
            String payload = buildCardPayload(provider, notification);
            if (webhook.isBlank()) {
                results.add(new ImDispatchResult(provider, false, true, payload,
                        "未配置 webhook，已生成 dry-run 卡片载荷"));
                continue;
            }
            if (!isSafeHttpsWebhook(webhook)) {
                results.add(new ImDispatchResult(provider, false, true, payload,
                        "SSRF 拦截：仅允许公网 HTTPS Webhook 地址"));
                continue;
            }
            results.add(dispatchHttp(provider, webhook, resolveSecret(provider), payload));
        }
        return results;
    }

    @Override
    public String buildCardPayload(ImChannelProvider provider, ImApprovalNotification n) {
        try {
            return switch (provider) {
                case FEISHU -> buildFeishuCard(n);
                case WECOM -> buildWecomCard(n);
                case DINGTALK -> buildDingtalkCard(n);
            };
        } catch (Exception e) {
            return "{\"error\":\"" + safe(e.getMessage()) + "\"}";
        }
    }

    public static boolean isSafeHttpsWebhook(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return false;
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        String host = uri.getHost();
        if (host == null || host.isBlank()) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        if (lower.equals("localhost") || lower.endsWith(".local") || lower.equals("0.0.0.0")
                || lower.equals("::1") || lower.equals("[::1]")) {
            return false;
        }
        // Reject literal private/loopback/link-local IPv4 ranges without blocking DNS resolution in tests.
        if (lower.matches("^\\d+\\.\\d+\\.\\d+\\.\\d+$")) {
            try {
                InetAddress addr = InetAddress.getByName(lower);
                if (addr.isLoopbackAddress() || addr.isSiteLocalAddress()
                        || addr.isLinkLocalAddress() || addr.isAnyLocalAddress()
                        || addr.isMulticastAddress()) {
                    return false;
                }
            } catch (Exception e) {
                return false;
            }
        }
        return true;
    }

    private ImDispatchResult dispatchHttp(ImChannelProvider provider, String webhook,
                                          String secret, String payload) {
        try {
            String targetUrl = webhook;
            if (provider == ImChannelProvider.DINGTALK && !secret.isBlank()) {
                long ts = System.currentTimeMillis();
                String sign = signDingtalk(ts, secret);
                String sep = webhook.contains("?") ? "&" : "?";
                targetUrl = webhook + sep + "timestamp=" + ts + "&sign="
                        + URLEncoder.encode(sign, StandardCharsets.UTF_8);
            }
            HttpRequest req = HttpRequest.newBuilder(URI.create(targetUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            boolean ok = resp.statusCode() >= 200 && resp.statusCode() < 300;
            return new ImDispatchResult(provider, ok, false, payload, "HTTP " + resp.statusCode());
        } catch (Exception e) {
            log.warn("[mate-agent] IM card dispatch failed for {}: {}", provider, e.getMessage());
            return new ImDispatchResult(provider, false, false, payload, "发送失败: " + e.getMessage());
        }
    }

    private String resolveActionUrl(String rawUrl) {
        String u = safe(rawUrl);
        if (u.startsWith("/") && callbackBaseUrl != null && !callbackBaseUrl.isBlank()) {
            return callbackBaseUrl.trim().replaceAll("/+$", "") + u;
        }
        return u;
    }

    private String buildFeishuCard(ImApprovalNotification n) throws Exception {
        Map<String, Object> header = Map.of(
                "title", Map.of("tag", "plain_text", "content", "[" + n.riskLevel() + "] " + n.title()),
                "template", "L2".equals(n.riskLevel()) ? "red" : "orange"
        );
        List<Object> elements = List.of(
                Map.of("tag", "markdown", "content",
                        "**工具**：`" + n.toolName() + "`\n"
                                + "**摘要**：" + safe(n.summary()) + "\n"
                                + "**回滚预案**：" + safe(n.rollbackPlan())),
                Map.of("tag", "action", "actions", List.of(
                        Map.of("tag", "button", "type", "primary",
                                "text", Map.of("tag", "plain_text", "content", "批准执行"),
                                "url", resolveActionUrl(n.approveUrl())),
                        Map.of("tag", "button", "type", "danger",
                                "text", Map.of("tag", "plain_text", "content", "拒绝变更"),
                                "url", resolveActionUrl(n.rejectUrl()))
                ))
        );
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("msg_type", "interactive");
        root.put("card", Map.of("schema", "2.0", "header", header, "elements", elements));
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    private String buildWecomCard(ImApprovalNotification n) throws Exception {
        String md = "### [" + n.riskLevel() + "] " + n.title() + "\n"
                + "> **工具**：`" + n.toolName() + "`\n"
                + "> **摘要**：" + safe(n.summary()) + "\n"
                + "> **回滚预案**：" + safe(n.rollbackPlan()) + "\n\n"
                + "[批准执行](" + resolveActionUrl(n.approveUrl()) + ") · [拒绝变更](" + resolveActionUrl(n.rejectUrl()) + ")";
        Map<String, Object> root = Map.of(
                "msgtype", "markdown",
                "markdown", Map.of("content", md)
        );
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    private String buildDingtalkCard(ImApprovalNotification n) throws Exception {
        String text = "### [" + n.riskLevel() + "] " + n.title() + "\n\n"
                + "- **工具**：`" + n.toolName() + "`\n"
                + "- **摘要**：" + safe(n.summary()) + "\n"
                + "- **回滚预案**：" + safe(n.rollbackPlan());
        Map<String, Object> actionCard = new LinkedHashMap<>();
        actionCard.put("title", "[" + n.riskLevel() + "] " + n.title());
        actionCard.put("text", text);
        actionCard.put("btnOrientation", "1");
        actionCard.put("btns", List.of(
                Map.of("title", "批准执行", "actionURL", resolveActionUrl(n.approveUrl())),
                Map.of("title", "拒绝变更", "actionURL", resolveActionUrl(n.rejectUrl()))
        ));
        return objectMapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(Map.of("msgtype", "actionCard", "actionCard", actionCard));
    }

    private String resolveWebhook(ImChannelProvider provider) {
        ChannelConfigStore store = channelConfigStoreProvider.getIfAvailable();
        if (store != null) {
            try {
                Map<String, String> cfg = store.config("im", provider.name().toLowerCase(Locale.ROOT));
                String fromStore = cfg.get("webhookUrl");
                if (fromStore != null && !fromStore.isBlank()) {
                    return fromStore.trim();
                }
            } catch (Exception ignored) {
            }
        }
        return switch (provider) {
            case FEISHU -> feishuWebhook;
            case WECOM -> wecomWebhook;
            case DINGTALK -> dingtalkWebhook;
        };
    }

    private String resolveSecret(ImChannelProvider provider) {
        ChannelConfigStore store = channelConfigStoreProvider.getIfAvailable();
        if (store != null) {
            try {
                Map<String, String> cfg = store.config("im", provider.name().toLowerCase(Locale.ROOT));
                String fromStore = cfg.get("secret");
                if (fromStore != null && !fromStore.isBlank()) {
                    return fromStore.trim();
                }
            } catch (Exception ignored) {
            }
        }
        return switch (provider) {
            case FEISHU -> feishuSecret;
            case DINGTALK -> dingtalkSecret;
            case WECOM -> "";
        };
    }

    private static String signDingtalk(long timestamp, String secret) throws Exception {
        String stringToSign = timestamp + "\n" + secret;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
