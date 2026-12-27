package vip.mate.agent.domain.model.valobj;

public record LlmModelItem(
        String id,
        String name,
        boolean enabled,
        Integer contextWindow,
        Integer maxTokens,
        boolean reasoning,
        boolean embedding
) {
}
