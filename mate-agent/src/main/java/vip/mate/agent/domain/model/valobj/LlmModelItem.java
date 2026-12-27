package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record LlmModelItem(
        String id,
        String name,
        boolean enabled,
        Integer contextWindow,
        Integer maxTokens,
        boolean reasoning,
        boolean embedding,
        boolean vision,
        boolean toolCall,
        boolean rerank,
        List<String> inputModalities,
        String apiMode
) {
    public LlmModelItem {
        if (inputModalities == null || inputModalities.isEmpty()) {
            inputModalities = vision ? List.of("text", "image") : List.of("text");
        } else {
            inputModalities = List.copyOf(inputModalities);
        }
        if (apiMode == null || apiMode.isBlank()) {
            apiMode = "chat_completions";
        }
    }

    public LlmModelItem(
            String id,
            String name,
            boolean enabled,
            Integer contextWindow,
            Integer maxTokens,
            boolean reasoning,
            boolean embedding
    ) {
        this(id, name, enabled, contextWindow, maxTokens, reasoning, embedding,
                false, !embedding, false, List.of("text"), "chat_completions");
    }
}
