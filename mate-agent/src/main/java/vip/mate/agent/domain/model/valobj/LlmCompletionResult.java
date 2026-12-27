package vip.mate.agent.domain.model.valobj;

public record LlmCompletionResult(
        String providerCode,
        String model,
        String content,
        long promptTokens,
        long completionTokens,
        long totalTokens,
        long latencyMs,
        boolean live
) {
}
