package vip.mate.agent.infrastructure.mcp.gateway;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Shared managed HTTP client for protocol gateway adapters, providing:
 * - Single virtual-thread ExecutorService gracefully shut down via {@link PreDestroy}
 * - Redirect disabling (defense-in-depth against open-redirect SSRF)
 * - Combined endpoint + DNS rebinding validation
 * - Bounded response body reads to prevent heap exhaustion on oversized payloads
 */
@Slf4j
@Component
public class ConnectorGatewayHttpClient {

    public static final int DEFAULT_MAX_BYTES = 2 * 1024 * 1024;
    private static final int READ_CHUNK_BYTES = 8192;

    private final ConnectorSecurityPolicyService securityPolicy;
    private final ExecutorService virtualExecutor;
    private final HttpClient httpClient;

    public record BoundedHttpResponse(int statusCode, String body, boolean truncated) {}

    @Autowired
    public ConnectorGatewayHttpClient(ConnectorSecurityPolicyService securityPolicy) {
        this.securityPolicy = securityPolicy;
        this.virtualExecutor = Executors.newVirtualThreadPerTaskExecutor();
        this.httpClient = HttpClient.newBuilder()
                .executor(this.virtualExecutor)
                .connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public void validateSafeUrl(String url, boolean requireHttps, boolean allowPrivate, boolean allowLoopback) {
        var endpointCheck = securityPolicy.validateRemoteEndpoint(url, requireHttps, allowPrivate, allowLoopback);
        if (!endpointCheck.valid()) {
            throw new SecurityException(endpointCheck.reason());
        }
        if (!allowLoopback) {
            var dnsCheck = securityPolicy.validateResolvedAddresses(url, allowPrivate);
            if (!dnsCheck.valid()) {
                throw new SecurityException(dnsCheck.reason());
            }
        }
    }

    public BoundedHttpResponse sendBounded(HttpRequest request) throws IOException, InterruptedException {
        return sendBounded(request, DEFAULT_MAX_BYTES);
    }

    public BoundedHttpResponse sendBounded(HttpRequest request, int maxBytes) throws IOException, InterruptedException {
        int limit = Math.max(1024, maxBytes);
        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(limit, 32_768));
            byte[] buf = new byte[READ_CHUNK_BYTES];
            int total = 0;
            boolean truncated = false;
            int read;
            while ((read = in.read(buf)) != -1) {
                int remaining = limit - total;
                if (read > remaining) {
                    if (remaining > 0) {
                        out.write(buf, 0, remaining);
                    }
                    truncated = true;
                    break;
                }
                out.write(buf, 0, read);
                total += read;
            }
            String text = out.toString(StandardCharsets.UTF_8);
            if (truncated) {
                text = text + "\n...[RESPONSE_BYTES_TRUNCATED]";
            }
            return new BoundedHttpResponse(response.statusCode(), text, truncated);
        }
    }

    @PreDestroy
    public void shutdown() {
        virtualExecutor.shutdown();
        try {
            if (!virtualExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                virtualExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            virtualExecutor.shutdownNow();
        }
        log.debug("[mate-agent-gateway] shared HTTP virtual executor shut down");
    }
}
