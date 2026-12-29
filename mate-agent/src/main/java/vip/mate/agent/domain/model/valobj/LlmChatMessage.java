package vip.mate.agent.domain.model.valobj;

import java.util.List;

/**
 * Multi-turn chat message passed to the LLM adapter, supporting native
 * assistant tool_calls and tool result messages.
 */
public record LlmChatMessage(
        String role,
        String content,
        String toolCallId,
        String name,
        List<LlmToolCall> toolCalls
) {
    public LlmChatMessage {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    public LlmChatMessage(String role, String content) {
        this(role, content, null, null, List.of());
    }

    public static LlmChatMessage assistantToolCalls(String content, List<LlmToolCall> calls) {
        return new LlmChatMessage("assistant", content == null ? "" : content, null, null, calls);
    }

    public static LlmChatMessage toolResult(String toolCallId, String name, String content) {
        return new LlmChatMessage("tool", content == null ? "" : content, toolCallId, name, List.of());
    }
}
