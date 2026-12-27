package vip.mate.agent.domain.model.valobj;

/**
 * Multi-turn chat message passed to the LLM adapter.
 */
public record LlmChatMessage(String role, String content) {
}
