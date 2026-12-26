package vip.mate.agent.domain.model.valobj;

public record SloMetricsSnapshot(
        String service,
        String window,
        boolean healthy,
        double errorRate,
        double p99Ms,
        double qps,
        String source
) {
}
