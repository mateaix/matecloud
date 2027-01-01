package vip.mate.agent.domain.adapter.port;

/**
 * Pure domain callback receiving incremental reasoning and content deltas
 * from streaming LLM providers, plus cooperative cancellation polling.
 */
public interface LlmStreamListener {

    LlmStreamListener NOOP = new LlmStreamListener() {};

    default void onReasoningDelta(String delta) {}

    default void onContentDelta(String delta) {}

    default boolean isCancelled() {
        return false;
    }
}
