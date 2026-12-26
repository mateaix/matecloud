package vip.mate.agent.domain.model.valobj;

public record ToolExecutionResult(
        String toolName,
        boolean success,
        String rawPayload,
        long latencyMs
) {
}
