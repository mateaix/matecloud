package vip.mate.agent.domain.model.valobj;

/**
 * Structured tool invocation emitted by an LLM via native function calling
 * (OpenAI tool_calls or Anthropic tool_use blocks).
 */
public record LlmToolCall(
        String id,
        String name,
        String argumentsJson
) {
    public LlmToolCall {
        id = (id == null || id.isBlank()) ? "call_0" : id;
        argumentsJson = (argumentsJson == null || argumentsJson.isBlank()) ? "{}" : argumentsJson;
    }
}
