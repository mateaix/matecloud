package vip.mate.agent.domain.model.valobj;

/**
 * Result of a multi-turn LLM chat completion including optional reasoning trace.
 */
public record LlmChatResult(
        String providerCode,
        String model,
        String content,
        String reasoning,
        long promptTokens,
        long completionTokens,
        long totalTokens,
        long latencyMs,
        boolean live
) {
}
