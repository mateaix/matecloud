package vip.mate.agent.domain.model.valobj;

public record LlmHealthEntry(
        String providerCode,
        String modelId,
        String scope,
        String status,
        String failureKind,
        int consecutiveFailures,
        String lastError,
        long cooldownRemainingSec,
        long lastSuccessEpochMs,
        long lastFailureEpochMs
) {
}
