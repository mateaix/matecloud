package vip.mate.agent.domain.model.valobj;

import java.util.List;

/**
 * Result of a multi-turn LLM chat completion including optional reasoning trace
 * and native structured tool calls.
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
        boolean live,
        List<LlmToolCall> toolCalls
) {
    public LlmChatResult {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public LlmChatResult(String providerCode, String model, String content, String reasoning,
                         long promptTokens, long completionTokens, long totalTokens,
                         long latencyMs, boolean live) {
        this(providerCode, model, content, reasoning, promptTokens, completionTokens,
                totalTokens, latencyMs, live, List.of());
    }

    public boolean hasToolCalls() {
        return toolCalls != null && !toolCalls.isEmpty();
    }
}
