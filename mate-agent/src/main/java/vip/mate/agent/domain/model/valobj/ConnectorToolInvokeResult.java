package vip.mate.agent.domain.model.valobj;

public record ConnectorToolInvokeResult(
        String connectorId,
        String toolName,
        boolean success,
        String output,
        boolean error,
        boolean redacted,
        long latencyMs,
        String errorCode
) {
}
