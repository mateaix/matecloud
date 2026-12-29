package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.ConnectorDistributedLockPort;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorCatalogEntry;
import vip.mate.agent.domain.service.ConnectorCatalogDomainService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ConnectorAuthStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Distributed OAuth2 Authorization Code + PKCE (S256) lifecycle manager for connectors.
 * Stores one-time CSRF state in Redis (TTL 10m, local Caffeine fallback) and guards
 * token refreshes with a single-flight distributed lock to avoid rotation races across pods.
 */
@Slf4j
@Service
public class ConnectorOAuthService {

    private static final String STATE_PREFIX = "mate:agent:connector:oauth:state:";
    private static final Duration STATE_TTL = Duration.ofMinutes(10);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final TypeReference<Map<String, Object>> MAP_OBJ = new TypeReference<>() {};

    private final ConnectorCommandService connectorService;
    private final IConnectorInstanceRepository repository;
    private final ConnectorCatalogDomainService catalogService;
    private final ConnectorSecurityPolicyService securityPolicy;
    private final ConnectorDistributedLockPort lockPort;
    private final ObjectProvider<RedissonClient> redissonProvider;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    private final Cache<String, OAuthPendingState> localStates = Caffeine.newBuilder()
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .maximumSize(1024)
            .build();

    public record OAuthPendingState(
            String connectorId,
            String tenantId,
            String userId,
            String codeVerifier,
            String tokenUrl,
            String clientId,
            String clientSecret,
            String redirectUri,
            long createdAtMs
    ) {}

    public record ConnectorOAuthInfo(
            String connectorId,
            String authKind,
            String authStatus,
            Long expiresAtEpochMs,
            boolean hasRefreshToken,
            String quickAuthUrl,
            String guideUrl,
            String authHint
    ) {}

    public record OAuthStartRequest(
            String authorizeUrl,
            String tokenUrl,
            String clientId,
            String clientSecret,
            String redirectUri,
            String scope
    ) {}

    public record OAuthStartResult(
            String authorizeUrl,
            String state
    ) {}

    public record OAuthDiscoveryResult(
            boolean found,
            String authorizationEndpoint,
            String tokenEndpoint,
            String registrationEndpoint,
            String issuer,
            String detail
    ) {}

    public ConnectorOAuthService(ConnectorCommandService connectorService,
                                 IConnectorInstanceRepository repository,
                                 ConnectorCatalogDomainService catalogService,
                                 ConnectorSecurityPolicyService securityPolicy,
                                 ConnectorDistributedLockPort lockPort,
                                 ObjectProvider<RedissonClient> redissonProvider,
                                 ObjectMapper objectMapper) {
        this.connectorService = connectorService;
        this.repository = repository;
        this.catalogService = catalogService;
        this.securityPolicy = securityPolicy;
        this.lockPort = lockPort;
        this.redissonProvider = redissonProvider;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public ConnectorOAuthInfo getAuthInfo(String connectorId) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        return buildAuthInfo(agg);
    }

    private ConnectorOAuthInfo buildAuthInfo(ConnectorInstanceAggregate agg) {
        ConnectorCatalogEntry entry = catalogService.findByKind(agg.getKind()).orElse(null);
        Map<String, String> oauth = connectorService.decryptMap(agg.getOauthJsonEncrypted());
        Long expiresAt = null;
        String expRaw = oauth.get("expires_at");
        if (expRaw != null && !expRaw.isBlank()) {
            try {
                expiresAt = Long.parseLong(expRaw);
            } catch (NumberFormatException ignored) {
            }
        }
        String computedStatus = agg.getAuthStatus() == null ? ConnectorAuthStatus.OK.name() : agg.getAuthStatus().name();
        boolean hasRefresh = oauth.containsKey("refresh_token") && !oauth.get("refresh_token").isBlank();
        if (expiresAt != null && expiresAt <= System.currentTimeMillis() && !hasRefresh) {
            computedStatus = ConnectorAuthStatus.EXPIRED.name();
        }
        return new ConnectorOAuthInfo(
                agg.getId(),
                agg.getAuthKind() == null ? "" : agg.getAuthKind().name(),
                computedStatus,
                expiresAt,
                hasRefresh,
                entry == null ? "" : entry.quickAuthUrl(),
                entry == null ? "" : entry.guideUrl(),
                entry == null ? "" : entry.authHint()
        );
    }

    public OAuthStartResult startOAuth(String connectorId, OAuthStartRequest req) {
        ConnectorInstanceAggregate agg = connectorService.mustMutate(connectorId);
        if (req == null || blank(req.authorizeUrl()) || blank(req.tokenUrl()) || blank(req.clientId())) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "authorizeUrl、tokenUrl 与 clientId 均不能为空");
        }
        assertSafeHttps(req.authorizeUrl(), "authorizeUrl");
        assertSafeHttps(req.tokenUrl(), "tokenUrl");

        String state = randomUrlSafe(24);
        String codeVerifier = randomUrlSafe(48);
        String codeChallenge = sha256Base64Url(codeVerifier);
        String redirectUri = blank(req.redirectUri()) ? "/api/v1/agent/connectors/oauth/callback" : req.redirectUri().trim();

        OAuthPendingState pending = new OAuthPendingState(
                agg.getId(), agg.getTenantId(), AgentAuthContext.currentUserId(),
                codeVerifier, req.tokenUrl().trim(), req.clientId().trim(),
                req.clientSecret() == null ? "" : req.clientSecret().trim(),
                redirectUri, System.currentTimeMillis()
        );
        saveState(state, pending);

        StringBuilder url = new StringBuilder(req.authorizeUrl().trim());
        url.append(req.authorizeUrl().contains("?") ? "&" : "?");
        url.append("response_type=code");
        url.append("&client_id=").append(enc(req.clientId().trim()));
        url.append("&redirect_uri=").append(enc(redirectUri));
        url.append("&state=").append(enc(state));
        url.append("&code_challenge=").append(enc(codeChallenge));
        url.append("&code_challenge_method=S256");
        if (!blank(req.scope())) {
            url.append("&scope=").append(enc(req.scope().trim()));
        }
        return new OAuthStartResult(url.toString(), state);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorOAuthInfo handleCallback(String state, String code) {
        if (blank(state) || blank(code)) {
            throw new BizException(AgentErrorCode.CONNECTOR_OAUTH_INVALID.getCode(), "缺少 state 或 code 参数");
        }
        OAuthPendingState pending = consumeState(state.trim());
        if (pending == null) {
            throw new BizException(AgentErrorCode.CONNECTOR_OAUTH_INVALID.getCode(), "OAuth state 无效、已过期或已被使用");
        }
        assertSafeHttps(pending.tokenUrl(), "tokenUrl");

        String form = "grant_type=authorization_code"
                + "&code=" + enc(code.trim())
                + "&redirect_uri=" + enc(pending.redirectUri())
                + "&client_id=" + enc(pending.clientId())
                + "&code_verifier=" + enc(pending.codeVerifier());
        if (!blank(pending.clientSecret())) {
            form += "&client_secret=" + enc(pending.clientSecret());
        }
        Map<String, String> tokenData = exchangeToken(pending.tokenUrl(), form, pending.tokenUrl(),
                pending.clientId(), pending.clientSecret());
        return persistTokenAndEvict(pending.connectorId(), pending.tenantId(), tokenData);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorOAuthInfo refreshToken(String connectorId) {
        connectorService.mustMutate(connectorId);
        return refreshTokenInternal(connectorId);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorOAuthInfo refreshTokenInternal(String connectorId) {
        ConnectorInstanceAggregate initial = connectorService.mustRead(connectorId);
        String lockKey = "agent:connector:oauth:refresh:" + initial.getTenantId() + ":" + initial.getId();
        return lockPort.executeWithLock(lockKey, 15, () -> {
            ConnectorInstanceAggregate agg = repository.findById(connectorId)
                    .orElseThrow(() -> new BizException(AgentErrorCode.CONNECTOR_NOT_FOUND));
            Map<String, String> existing = connectorService.decryptMap(agg.getOauthJsonEncrypted());
            String refreshTok = existing.getOrDefault("refresh_token", "");
            String tokenUrl = existing.getOrDefault("token_url", "");
            if (blank(refreshTok) || blank(tokenUrl)) {
                throw new BizException(AgentErrorCode.CONNECTOR_OAUTH_INVALID.getCode(),
                        "当前连接器未保存可用的 refresh_token 或 token_url");
            }
            assertSafeHttps(tokenUrl, "tokenUrl");
            String clientId = existing.getOrDefault("client_id", "");
            String clientSecret = existing.getOrDefault("client_secret", "");
            String form = "grant_type=refresh_token"
                    + "&refresh_token=" + enc(refreshTok)
                    + (blank(clientId) ? "" : "&client_id=" + enc(clientId))
                    + (blank(clientSecret) ? "" : "&client_secret=" + enc(clientSecret));
            Map<String, String> refreshed = new LinkedHashMap<>(exchangeToken(tokenUrl, form, tokenUrl, clientId, clientSecret));
            refreshed.putIfAbsent("refresh_token", refreshTok);
            refreshed.putIfAbsent("token_url", tokenUrl);
            if (!blank(clientId)) refreshed.putIfAbsent("client_id", clientId);
            if (!blank(clientSecret)) refreshed.putIfAbsent("client_secret", clientSecret);
            return persistTokenAndEvict(connectorId, agg.getTenantId(), refreshed);
        });
    }

    protected Map<String, String> exchangeToken(String tokenUrl, String formBody,
                                                String storedTokenUrl, String clientId, String clientSecret) {
        try {
            assertSafeResolvedDns(tokenUrl, "tokenUrl");
            HttpRequest request = HttpRequest.newBuilder(URI.create(tokenUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BizException(AgentErrorCode.CONNECTOR_OAUTH_INVALID.getCode(),
                        "OAuth Token 交换失败: HTTP " + resp.statusCode());
            }
            Map<String, Object> parsed = objectMapper.readValue(resp.body(), MAP_OBJ);
            String accessToken = parsed.get("access_token") == null ? "" : String.valueOf(parsed.get("access_token"));
            if (accessToken.isBlank()) {
                throw new BizException(AgentErrorCode.CONNECTOR_OAUTH_INVALID.getCode(),
                        "OAuth 响应缺少 access_token");
            }
            Map<String, String> saved = new LinkedHashMap<>();
            saved.put("access_token", accessToken);
            if (parsed.get("refresh_token") != null) {
                saved.put("refresh_token", String.valueOf(parsed.get("refresh_token")));
            }
            if (parsed.get("expires_in") != null) {
                try {
                    long sec = Long.parseLong(String.valueOf(parsed.get("expires_in")));
                    saved.put("expires_at", String.valueOf(System.currentTimeMillis() + sec * 1000L));
                } catch (NumberFormatException ignored) {
                }
            }
            if (!blank(storedTokenUrl)) saved.put("token_url", storedTokenUrl);
            if (!blank(clientId)) saved.put("client_id", clientId);
            if (!blank(clientSecret)) saved.put("client_secret", clientSecret);
            return saved;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[mate-agent-oauth] token exchange failed: {}", e.getMessage());
            throw new BizException(AgentErrorCode.CONNECTOR_OAUTH_INVALID.getCode(),
                    "OAuth Token 请求异常: " + e.getMessage());
        }
    }

    private ConnectorOAuthInfo persistTokenAndEvict(String connectorId, String expectedTenantId,
                                                    Map<String, String> tokenData) {
        ConnectorInstanceAggregate agg = repository.findById(connectorId)
                .orElseThrow(() -> new BizException(AgentErrorCode.CONNECTOR_NOT_FOUND));
        if (expectedTenantId != null && agg.getTenantId() != null && !expectedTenantId.equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.CONNECTOR_ACCESS_DENIED);
        }
        String encrypted;
        try {
            encrypted = connectorService.cryptoService().encrypt(objectMapper.writeValueAsString(tokenData));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize OAuth payload", e);
        }
        java.util.List<String> existingArgs = java.util.List.of();
        if (agg.getArgsJson() != null && !agg.getArgsJson().isBlank()) {
            try {
                existingArgs = objectMapper.readValue(agg.getArgsJson(), new TypeReference<>() {});
            } catch (Exception ignored) {
            }
        }
        String newFp = connectorService.fingerprintService().compute(
                agg.getMcpMode(), agg.getTransportType(), agg.getEndpointUrl(), agg.getCommand(),
                existingArgs == null ? java.util.List.of() : existingArgs,
                connectorService.decryptMap(agg.getEncryptedCredentials()),
                connectorService.decryptMap(agg.getHeadersEncrypted()),
                connectorService.decryptMap(agg.getEnvEncrypted()),
                tokenData.getOrDefault("access_token", "")
        );
        agg.updateOAuthState(encrypted, ConnectorAuthStatus.OK, newFp);
        repository.update(agg);
        connectorService.broadcastEvict(agg, "OAUTH_UPDATED");
        return buildAuthInfo(agg);
    }

    public static String sha256Base64Url(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private void saveState(String state, OAuthPendingState pending) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                RBucket<String> bucket = redisson.getBucket(STATE_PREFIX + state);
                bucket.set(objectMapper.writeValueAsString(pending), STATE_TTL);
                return;
            } catch (Exception e) {
                log.debug("[mate-agent-oauth] Redis state store fallback: {}", e.getMessage());
            }
        }
        localStates.put(state, pending);
    }

    private OAuthPendingState consumeState(String state) {
        RedissonClient redisson = redissonProvider == null ? null : redissonProvider.getIfAvailable();
        if (redisson != null) {
            try {
                RBucket<String> bucket = redisson.getBucket(STATE_PREFIX + state);
                String json = bucket.getAndDelete();
                if (json != null && !json.isBlank()) {
                    return objectMapper.readValue(json, OAuthPendingState.class);
                }
            } catch (Exception e) {
                log.debug("[mate-agent-oauth] Redis state consume fallback: {}", e.getMessage());
            }
        }
        return localStates.asMap().remove(state);
    }

    private void assertSafeHttps(String url, String field) {
        var check = securityPolicy.validateRemoteEndpoint(url, true, false);
        if (!check.valid()) {
            throw new BizException(AgentErrorCode.CONNECTOR_POLICY_DENIED.getCode(),
                    field + " 被安全策略拦截: " + check.reason());
        }
    }

    private void assertSafeResolvedDns(String url, String field) {
        var check = securityPolicy.validateResolvedAddresses(url, false);
        if (!check.valid()) {
            throw new BizException(AgentErrorCode.CONNECTOR_POLICY_DENIED.getCode(),
                    field + " 被 DNS 重绑定策略拦截: " + check.reason());
        }
    }

    private String randomUrlSafe(int bytes) {
        byte[] buf = new byte[bytes];
        RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    private String enc(String v) {
        return URLEncoder.encode(v == null ? "" : v, StandardCharsets.UTF_8);
    }

    public OAuthDiscoveryResult discoverMetadata(String mcpEndpointUrl) {
        assertSafeHttps(mcpEndpointUrl, "endpointUrl");
        assertSafeResolvedDns(mcpEndpointUrl, "endpointUrl");
        URI uri = URI.create(mcpEndpointUrl.trim());
        String origin = uri.getScheme() + "://" + uri.getAuthority();
        String authServerOrigin = origin;

        // Step 1: RFC 9728 Protected Resource Metadata
        try {
            String prmUrl = origin + "/.well-known/oauth-protected-resource";
            HttpResponse<String> prmResp = httpClient.send(
                    HttpRequest.newBuilder(URI.create(prmUrl)).timeout(Duration.ofSeconds(6))
                            .header("Accept", "application/json").GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (prmResp.statusCode() >= 200 && prmResp.statusCode() < 300) {
                Map<String, Object> prm = objectMapper.readValue(prmResp.body(), MAP_OBJ);
                if (prm.get("authorization_servers") instanceof java.util.List<?> servers && !servers.isEmpty()) {
                    String candidate = String.valueOf(servers.get(0)).trim().replaceAll("/+$", "");
                    assertSafeHttps(candidate, "authorization_server");
                    assertSafeResolvedDns(candidate, "authorization_server");
                    authServerOrigin = candidate;
                }
            }
        } catch (Exception ignored) {
        }

        // Step 2: RFC 8414 Authorization Server Metadata (with OIDC fallback)
        for (String wellKnown : new String[]{
                authServerOrigin + "/.well-known/oauth-authorization-server",
                authServerOrigin + "/.well-known/openid-configuration"}) {
            try {
                assertSafeHttps(wellKnown, "wellKnown");
                assertSafeResolvedDns(wellKnown, "wellKnown");
                HttpResponse<String> resp = httpClient.send(
                        HttpRequest.newBuilder(URI.create(wellKnown)).timeout(Duration.ofSeconds(6))
                                .header("Accept", "application/json").GET().build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    Map<String, Object> meta = objectMapper.readValue(resp.body(), MAP_OBJ);
                    String authEp = str(meta.get("authorization_endpoint"));
                    String tokEp = str(meta.get("token_endpoint"));
                    if (!authEp.isBlank() && !tokEp.isBlank()) {
                        return new OAuthDiscoveryResult(true, authEp, tokEp,
                                str(meta.get("registration_endpoint")), str(meta.get("issuer")),
                                "已通过 RFC 9728/8414 自动发现 OAuth2 端点");
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return new OAuthDiscoveryResult(false, "", "", "", "",
                "未发现公开的 OAuth2 元数据，请手动填写 Authorize URL 与 Token URL");
    }

    public String buildCallbackPopupHtml(boolean success, String connectorId, String message) {
        String safeMsg = (message == null ? "" : message)
                .replace("\\", "\\\\").replace("'", "\\'").replace("<", "&lt;").replace(">", "&gt;");
        String safeId = (connectorId == null ? "" : connectorId)
                .replaceAll("[^A-Za-z0-9_-]", "");
        return "<!DOCTYPE html><html lang='zh-CN'><head><meta charset='UTF-8'><title>OAuth 授权结果</title></head>"
                + "<body style='font-family:system-ui,sans-serif;text-align:center;padding:48px 20px;'>"
                + "<h3>" + (success ? "✓ 授权成功，窗口即将关闭" : "✕ 授权失败") + "</h3>"
                + "<p style='color:#667085'>" + safeMsg + "</p>"
                + "<script>try{if(window.opener){window.opener.postMessage({type:'mate-connector-oauth',success:"
                + success + ",connectorId:'" + safeId + "',message:'" + safeMsg
                + "'},window.location.origin);}}catch(e){}" + (success ? "setTimeout(()=>window.close(),800);" : "")
                + "</script></body></html>";
    }

    private String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
