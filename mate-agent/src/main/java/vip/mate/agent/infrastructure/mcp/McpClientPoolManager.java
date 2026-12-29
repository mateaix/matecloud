package vip.mate.agent.infrastructure.mcp;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.InvalidSseMessageEndpointException;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ConnectorClusterSyncPort;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * High-performance pooled MCP client manager built on Java 21 virtual threads
 * and Caffeine L1 cache. Evicted or cluster-invalidated sessions are gracefully
 * closed to prevent socket and child-process leaks.
 */
@Slf4j
@Component
public class McpClientPoolManager {

    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final String CLIENT_NAME = "mate-agent";
    private static final String CLIENT_VERSION = "5.2.8";

    private final ConnectorSecurityPolicyService securityPolicy;
    private final ConnectorClusterSyncPort clusterSyncPort;
    private final ExecutorService virtualExecutor;
    private final Cache<String, PooledMcpClient> pool;

    @Value("${mate.agent.connector.allow-private-gateway:false}")
    private boolean allowPrivateGateway = false;

    private volatile boolean allowLoopbackForTest = false;

    public static final class PooledMcpClient {
        private final String tenantId;
        private final String connectorId;
        private final String fingerprint;
        private final McpSyncClient client;
        private final Semaphore concurrencyGuard;
        private final long createdAtMs = System.currentTimeMillis();

        PooledMcpClient(String tenantId, String connectorId, String fingerprint,
                        McpSyncClient client, int maxConcurrency) {
            this.tenantId = tenantId;
            this.connectorId = connectorId;
            this.fingerprint = fingerprint;
            this.client = client;
            this.concurrencyGuard = new Semaphore(Math.max(1, maxConcurrency), true);
        }

        public McpSyncClient client() {
            return client;
        }

        public Semaphore guard() {
            return concurrencyGuard;
        }

        public String tenantId() {
            return tenantId;
        }

        public String connectorId() {
            return connectorId;
        }

        public String fingerprint() {
            return fingerprint;
        }

        public long createdAtMs() {
            return createdAtMs;
        }
    }

    public McpClientPoolManager(ConnectorSecurityPolicyService securityPolicy,
                                ConnectorClusterSyncPort clusterSyncPort) {
        this.securityPolicy = securityPolicy;
        this.clusterSyncPort = clusterSyncPort;
        this.virtualExecutor = Executors.newVirtualThreadPerTaskExecutor();
        this.pool = Caffeine.newBuilder()
                .maximumSize(256)
                .expireAfterAccess(15, TimeUnit.MINUTES)
                .removalListener((String key, PooledMcpClient value, RemovalCause cause) -> {
                    if (value != null) {
                        closeQuietly(key, value.client(), cause);
                    }
                })
                .build();
    }

    @PostConstruct
    public void registerClusterSync() {
        if (clusterSyncPort != null) {
            clusterSyncPort.registerListener(event -> {
                if ("EVICT".equals(event.action())) {
                    evict(event.tenantId(), event.connectorId());
                }
            });
        }
    }

    public void setAllowLoopbackForTest(boolean allowLoopbackForTest) {
        this.allowLoopbackForTest = allowLoopbackForTest;
    }

    public <T> T withClient(ConnectorSpec spec, Function<McpSyncClient, T> action) {
        PooledMcpClient pooled = pool.get(spec.poolKey(), k -> openAndInitialize(spec));
        if (pooled == null) {
            throw new IllegalStateException("Failed to initialize MCP client for connector " + spec.connectorId());
        }
        boolean acquired = false;
        try {
            acquired = pooled.guard().tryAcquire(spec.timeoutMs(), TimeUnit.MILLISECONDS);
            if (!acquired) {
                throw new IllegalStateException("MCP concurrency limit reached for connector " + spec.connectorId());
            }
            return action.apply(pooled.client());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting for MCP client permit", e);
        } catch (RuntimeException e) {
            if (isSessionBroken(e)) {
                pool.invalidate(spec.poolKey());
            }
            throw e;
        } finally {
            if (acquired) {
                pooled.guard().release();
            }
        }
    }

    private boolean isSessionBroken(Throwable error) {
        Throwable cur = error;
        int depth = 0;
        while (cur != null && depth < 5) {
            if (cur instanceof java.io.IOException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("404") || lower.contains("410") || lower.contains("session")
                        || lower.contains("closed") || lower.contains("connection reset")
                        || lower.contains("broken pipe")) {
                    return true;
                }
            }
            cur = cur.getCause();
            depth++;
        }
        return false;
    }

    public <T> T withTransientClient(ConnectorSpec spec, Function<McpSyncClient, T> action) {
        McpSyncClient client = createInitializedClient(spec);
        try {
            return action.apply(client);
        } finally {
            closeQuietly("transient:" + spec.connectorId(), client, RemovalCause.EXPLICIT);
        }
    }

    public void evict(String tenantId, String connectorId) {
        String prefix = (tenantId == null ? "0" : tenantId) + "::" + connectorId + "::";
        pool.asMap().keySet().removeIf(k -> k.startsWith(prefix));
    }

    public int activePoolSize() {
        return (int) pool.estimatedSize();
    }

    @PreDestroy
    public void shutdown() {
        pool.invalidateAll();
        pool.cleanUp();
        virtualExecutor.shutdown();
        try {
            if (!virtualExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                virtualExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            virtualExecutor.shutdownNow();
        }
    }

    private PooledMcpClient openAndInitialize(ConnectorSpec spec) {
        McpSyncClient client = createInitializedClient(spec);
        return new PooledMcpClient(spec.tenantId(), spec.connectorId(), spec.specFingerprint(),
                client, spec.maxConcurrency());
    }

    private McpSyncClient createInitializedClient(ConnectorSpec spec) {
        McpClientTransport transport = buildTransport(spec);
        Duration timeout = Duration.ofMillis(spec.timeoutMs());
        McpSyncClient client = McpClient.sync(transport)
                .clientInfo(new McpSchema.Implementation(CLIENT_NAME, CLIENT_VERSION))
                .requestTimeout(timeout)
                .initializationTimeout(timeout)
                .enableCallToolSchemaCaching(true)
                .toolsChangeConsumer(updated -> {
                    log.info("[mate-agent-mcp] tools/list_changed received for {} ({} tools), broadcasting evict",
                            spec.connectorId(), updated == null ? 0 : updated.size());
                    if (clusterSyncPort != null) {
                        clusterSyncPort.broadcastEvict(spec.tenantId(), spec.connectorId(), "TOOLS_LIST_CHANGED");
                    } else {
                        evict(spec.tenantId(), spec.connectorId());
                    }
                })
                .build();
        try {
            client.initialize();
            return client;
        } catch (RuntimeException e) {
            closeQuietly("init-fail:" + spec.connectorId(), client, RemovalCause.EXPLICIT);
            throw e;
        }
    }

    private McpClientTransport buildTransport(ConnectorSpec spec) {
        ConnectorTransportType transportType = spec.transportType();
        if (transportType == ConnectorTransportType.STDIO) {
            var check = securityPolicy.validateStdioCommand(spec.command(), spec.args(), spec.env());
            if (!check.valid()) {
                throw new SecurityException(check.reason());
            }
            ServerParameters.Builder pb = ServerParameters.builder(spec.command())
                    .args(spec.args());
            if (!spec.env().isEmpty()) {
                pb.env(spec.env());
            }
            StdioClientTransport stdio = new StdioClientTransport(pb.build(), McpJsonDefaults.getMapper());
            stdio.setStdErrorHandler(line -> log.debug("[mcp-stdio:{}] {}", spec.connectorId(), line));
            return stdio;
        }

        boolean requireHttps = !allowLoopbackForTest && !allowPrivateGateway;
        var urlCheck = securityPolicy.validateRemoteEndpoint(
                spec.endpointUrl(), requireHttps, allowPrivateGateway, allowLoopbackForTest);
        if (!urlCheck.valid()) {
            throw new SecurityException(urlCheck.reason());
        }
        if (!allowLoopbackForTest) {
            var dnsCheck = securityPolicy.validateResolvedAddresses(spec.endpointUrl(), allowPrivateGateway);
            if (!dnsCheck.valid()) {
                throw new SecurityException(dnsCheck.reason());
            }
        }

        URI uri = URI.create(spec.endpointUrl());
        String baseUrl = uri.getScheme() + "://" + uri.getAuthority();
        String path = (uri.getRawPath() == null || uri.getRawPath().isBlank()) ? "/" : uri.getRawPath();
        if (uri.getRawQuery() != null && !uri.getRawQuery().isBlank()) {
            path = path + "?" + uri.getRawQuery();
        }

        Duration connectTimeout = Duration.ofMillis(Math.min(spec.timeoutMs(), 10000));
        HttpClient.Builder httpBuilder = HttpClient.newBuilder()
                .executor(virtualExecutor)
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NEVER);

        Map<String, String> dynamicHeaders = resolveAuthHeaders(spec);
        McpSyncHttpClientRequestCustomizer headerCustomizer = (requestBuilder, method, endpoint, body, ctx) -> {
            if (!allowLoopbackForTest) {
                var check = securityPolicy.validateRemoteEndpoint(
                        endpoint.toString(), requireHttps, allowPrivateGateway, false);
                if (!check.valid()) {
                    throw new SecurityException("Blocked redirect/endpoint by SSRF guard: " + check.reason());
                }
            }
            for (Map.Entry<String, String> h : dynamicHeaders.entrySet()) {
                requestBuilder.setHeader(h.getKey(), h.getValue());
            }
        };

        if (transportType == ConnectorTransportType.SSE) {
            return HttpClientSseClientTransport.builder(baseUrl)
                    .sseEndpoint(path)
                    .clientBuilder(httpBuilder)
                    .jsonMapper(McpJsonDefaults.getMapper())
                    .httpRequestCustomizer(headerCustomizer)
                    .messageEndpointValidator((baseUri, endpoint) -> {
                        URI resolved = baseUri.resolve(endpoint);
                        if (!allowLoopbackForTest) {
                            var check = securityPolicy.validateRemoteEndpoint(
                                    resolved.toString(), requireHttps, allowPrivateGateway, false);
                            if (!check.valid()) {
                                throw new InvalidSseMessageEndpointException(endpoint, check.reason());
                            }
                        }
                    })
                    .connectTimeout(connectTimeout)
                    .maxResponseSize(MAX_RESPONSE_BYTES)
                    .build();
        }

        return HttpClientStreamableHttpTransport.builder(baseUrl)
                .endpoint(path)
                .clientBuilder(httpBuilder)
                .jsonMapper(McpJsonDefaults.getMapper())
                .httpRequestCustomizer(headerCustomizer)
                .resumableStreams(false)
                .openConnectionOnStartup(false)
                .connectTimeout(connectTimeout)
                .maxResponseSize(MAX_RESPONSE_BYTES)
                .build();
    }

    private Map<String, String> resolveAuthHeaders(ConnectorSpec spec) {
        Map<String, String> out = new LinkedHashMap<>();
        // Custom headers first (explicit overrides win below if needed)
        spec.headers().forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                out.put(k.trim(), v);
            }
        });
        boolean hasAuthHeader = out.keySet().stream().anyMatch(k -> k.equalsIgnoreCase("Authorization"));
        if (!hasAuthHeader) {
            if (!spec.oauthAccessToken().isBlank()) {
                out.put("Authorization", "Bearer " + spec.oauthAccessToken());
            } else {
                String token = spec.credentials().getOrDefault("token",
                        spec.credentials().getOrDefault("bearer_token", ""));
                if (!token.isBlank()) {
                    out.put("Authorization", "Bearer " + token);
                } else {
                    String apiKey = spec.credentials().getOrDefault("api_key", "");
                    if (!apiKey.isBlank()) {
                        out.put("Authorization", "Bearer " + apiKey);
                        out.putIfAbsent("X-API-Key", apiKey);
                    }
                }
            }
        }
        return out;
    }

    private void closeQuietly(String key, McpSyncClient client, RemovalCause cause) {
        if (client == null) {
            return;
        }
        virtualExecutor.submit(() -> {
            try {
                client.closeGracefully();
                log.debug("[mate-agent-mcp] closed pooled client {} (cause={})", key, cause);
            } catch (Exception e) {
                log.debug("[mate-agent-mcp] close error for {}: {}", key, e.getMessage());
            }
        });
    }
}
