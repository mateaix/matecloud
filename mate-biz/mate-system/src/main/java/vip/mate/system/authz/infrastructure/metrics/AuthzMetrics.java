package vip.mate.system.authz.infrastructure.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;

/**
 * Micrometer metrics for ReBAC authorization (RFC-065 §9.3).
 * No-op when {@link MeterRegistry} is unavailable.
 */
public class AuthzMetrics {

    private final MeterRegistry registry;

    public AuthzMetrics(ObjectProvider<MeterRegistry> registryProvider) {
        this.registry = registryProvider == null ? null : registryProvider.getIfAvailable();
    }

    public AuthzMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordCheck(boolean allowed, String consistency, String tier, Duration duration,
                            int depth, int nodesVisited) {
        if (registry == null) {
            return;
        }
        Timer.builder("mate.authz.check.duration")
                .tag("result", allowed ? "allow" : "deny")
                .tag("consistency", consistency)
                .tag("cache_tier", tier)
                .register(registry)
                .record(duration);
        Counter.builder("mate.authz.check.cache.hit")
                .tag("tier", tier)
                .register(registry)
                .increment();
        if (depth > 0) {
            DistributionSummary.builder("mate.authz.eval.depth").register(registry).record(depth);
        }
        if (nodesVisited > 0) {
            DistributionSummary.builder("mate.authz.eval.nodes").register(registry).record(nodesVisited);
        }
    }

    public void recordListObjectsScanned(int scanned, boolean truncated) {
        if (registry == null) {
            return;
        }
        DistributionSummary.builder("mate.authz.list.tuples_scanned")
                .tag("truncated", Boolean.toString(truncated))
                .register(registry)
                .record(scanned);
    }

    public void recordZookieReject(String reason) {
        if (registry == null) {
            return;
        }
        Counter.builder("mate.authz.zookie.reject")
                .tag("reason", reason)
                .register(registry)
                .increment();
    }
}
