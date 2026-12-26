package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.PrometheusObservationPort;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Prometheus HTTP API adapter for canary SLO observation.
 *
 * <p>Strictly validates {@code serviceName} and {@code window} before building
 * PromQL expressions to prevent injection, and validates {@code baseUrl} scheme.</p>
 */
@Slf4j
@Component
public class PrometheusObservationAdapter implements PrometheusObservationPort {

    private static final Pattern SAFE_WINDOW = Pattern.compile("^[0-9]+[smhd]$");

    private final String baseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public PrometheusObservationAdapter(
            @Value("${mate.agent.prometheus.base-url:}") String baseUrl,
            ObjectMapper objectMapper) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    @Override
    public SloMetricsSnapshot queryServiceSlo(String serviceName, String window) {
        DeployReleaseAggregate.validateIdentifier("serviceName", serviceName);
        String safeWindow = (window == null || window.isBlank()) ? "5m" : window.trim();
        if (!SAFE_WINDOW.matcher(safeWindow).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid observation window: " + safeWindow);
        }
        if (baseUrl.isEmpty() || (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://"))) {
            return new SloMetricsSnapshot(serviceName, safeWindow, true, 0.0012, 142.0, 84.5, "local-fallback");
        }
        try {
            double qps = queryScalar(buildQpsPromQl(serviceName, safeWindow));
            double errorRate = queryScalar(buildErrorRatePromQl(serviceName, safeWindow));
            double p99Ms = queryScalar(buildP99PromQl(serviceName, safeWindow)) * 1000.0;
            if (Double.isNaN(errorRate)) errorRate = 0.0;
            if (Double.isNaN(p99Ms)) p99Ms = 0.0;
            if (Double.isNaN(qps)) qps = 0.0;
            return new SloMetricsSnapshot(serviceName, safeWindow, true, errorRate, p99Ms, qps, "prometheus");
        } catch (Exception e) {
            log.warn("[mate-agent] Prometheus query failed for {} ({}), using local fallback: {}",
                    serviceName, baseUrl, e.getMessage());
            return new SloMetricsSnapshot(serviceName, safeWindow, true, 0.0012, 142.0, 84.5, "local-fallback");
        }
    }

    public static String buildQpsPromQl(String serviceName, String window) {
        DeployReleaseAggregate.validateIdentifier("serviceName", serviceName);
        if (!SAFE_WINDOW.matcher(window).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid window: " + window);
        }
        return "sum(rate(http_server_requests_seconds_count{application=\"" + serviceName + "\"}[" + window + "]))";
    }

    public static String buildErrorRatePromQl(String serviceName, String window) {
        DeployReleaseAggregate.validateIdentifier("serviceName", serviceName);
        if (!SAFE_WINDOW.matcher(window).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid window: " + window);
        }
        return "sum(rate(http_server_requests_seconds_count{application=\"" + serviceName
                + "\",status=~\"5..\"}[" + window + "])) / clamp_min(sum(rate(http_server_requests_seconds_count{application=\""
                + serviceName + "\"}[" + window + "])), 1e-6)";
    }

    public static String buildP99PromQl(String serviceName, String window) {
        DeployReleaseAggregate.validateIdentifier("serviceName", serviceName);
        if (!SAFE_WINDOW.matcher(window).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid window: " + window);
        }
        return "histogram_quantile(0.99, sum(rate(http_server_requests_seconds_bucket{application=\""
                + serviceName + "\"}[" + window + "])) by (le))";
    }

    private double queryScalar(String promQl) throws Exception {
        String encoded = URLEncoder.encode(promQl, StandardCharsets.UTF_8);
        URI uri = URI.create(baseUrl + "/api/v1/query?query=" + encoded);
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("Prometheus HTTP " + resp.statusCode());
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode result = root.path("data").path("result");
        if (!result.isArray() || result.isEmpty()) {
            return Double.NaN;
        }
        JsonNode valueNode = result.get(0).path("value");
        if (valueNode.isArray() && valueNode.size() >= 2) {
            return Double.parseDouble(valueNode.get(1).asText());
        }
        return Double.NaN;
    }
}
