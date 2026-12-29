package vip.mate.agent.domain.model.valobj;

public record ConnectorHealthEntry(
        String connectorId,
        String connectorName,
        String kind,
        String status,
        String failureKind,
        int consecutiveFailures,
        String lastError,
        long cooldownRemainingSec,
        long totalCalls,
        long errorCalls,
        long p50LatencyMs,
        long p95LatencyMs,
        long lastSuccessEpochMs,
        long lastFailureEpochMs
) {
}
