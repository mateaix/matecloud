package vip.mate.agent.domain.model.valobj;

public record ConnectorProbeResult(
        String id,
        boolean reachable,
        String status,
        String detail,
        long latencyMs
) {
}
