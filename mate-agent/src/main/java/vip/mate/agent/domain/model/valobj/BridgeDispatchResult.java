package vip.mate.agent.domain.model.valobj;

public record BridgeDispatchResult(
        String requestId,
        String nodeCode,
        boolean success,
        String output,
        long latencyMs,
        String error
) {
}
