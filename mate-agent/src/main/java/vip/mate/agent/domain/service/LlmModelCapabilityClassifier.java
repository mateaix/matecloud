package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.types.enums.LlmPurpose;

import java.util.List;
import java.util.Locale;

/**
 * Pure Java classifier inferring model capabilities (rerank, embedding,
 * reasoning, vision, toolCall, inputModalities) from model IDs and provider purpose.
 * Rerank MUST be evaluated before embedding because names like "bge-reranker" contain "bge".
 */
public class LlmModelCapabilityClassifier {

    private static final List<String> RERANK_MARKERS = List.of(
            "rerank", "bge-reranker", "gte-rerank", "jina-reranker"
    );

    private static final List<String> EMBEDDING_MARKERS = List.of(
            "embed", "bge-", "bge_", "m3e", "nomic-embed", "gte-", "e5-", "text-embedding"
    );

    private static final List<String> REASONING_MARKERS = List.of(
            "reasoner", "-r1", "_r1", "/r1", "qwq", "qvq", "thinking",
            "o1", "o3", "o4-mini", "claude-3-7", "claude-sonnet-4", "claude-opus-4",
            "gemini-2.5", "hunyuan-t1", "minimax-m1", "mimo-v2"
    );

    private static final List<String> VISION_MARKERS = List.of(
            "-vl", "_vl", "vision", "gpt-4o", "gpt-4.1", "gpt-4-turbo",
            "claude-3", "claude-sonnet-4", "claude-opus-4",
            "gemini-1.5", "gemini-2", "glm-4v", "qvq", "qwen2.5-vl", "qwen-vl",
            "pixtral", "llava"
    );

    public LlmModelItem classify(String id, String displayName, LlmPurpose providerPurpose,
                                 Integer contextWindow, Integer maxTokens) {
        String safeId = id == null ? "" : id.trim();
        String safeName = (displayName == null || displayName.isBlank()) ? safeId : displayName.trim();
        String lower = safeId.toLowerCase(Locale.ROOT);

        boolean rerank = containsAny(lower, RERANK_MARKERS);
        boolean embedding = !rerank && (providerPurpose == LlmPurpose.EMBEDDING || containsAny(lower, EMBEDDING_MARKERS));
        boolean reasoning = !embedding && !rerank && matchesReasoning(lower);
        boolean vision = !embedding && !rerank && containsAny(lower, VISION_MARKERS);
        boolean toolCall = !embedding && !rerank;
        List<String> modalities = vision ? List.of("text", "image") : List.of("text");

        return new LlmModelItem(
                safeId,
                safeName,
                true,
                contextWindow,
                maxTokens,
                reasoning,
                embedding,
                vision,
                toolCall,
                rerank,
                modalities,
                "chat_completions"
        );
    }

    public LlmModelItem enrich(LlmModelItem item, LlmPurpose providerPurpose) {
        if (item == null) {
            return null;
        }
        String lower = item.id() == null ? "" : item.id().toLowerCase(Locale.ROOT);
        boolean rerank = item.rerank() || containsAny(lower, RERANK_MARKERS);
        boolean embedding = !rerank && (item.embedding() || providerPurpose == LlmPurpose.EMBEDDING || containsAny(lower, EMBEDDING_MARKERS));
        boolean reasoning = !embedding && !rerank && (item.reasoning() || matchesReasoning(lower));
        boolean vision = !embedding && !rerank && (item.vision() || containsAny(lower, VISION_MARKERS));
        boolean toolCall = !embedding && !rerank && (item.toolCall() || true);
        List<String> modalities = item.inputModalities();
        if (vision && (modalities == null || !modalities.contains("image"))) {
            modalities = List.of("text", "image");
        } else if (modalities == null || modalities.isEmpty()) {
            modalities = List.of("text");
        }
        return new LlmModelItem(
                item.id(),
                (item.name() == null || item.name().isBlank()) ? item.id() : item.name(),
                item.enabled(),
                item.contextWindow(),
                item.maxTokens(),
                reasoning,
                embedding,
                vision,
                toolCall,
                rerank,
                modalities,
                item.apiMode()
        );
    }

    private boolean matchesReasoning(String lower) {
        if (containsAny(lower, REASONING_MARKERS)) {
            // Avoid false positives like "openai/foo" or "v1-o10"
            if (lower.equals("o1") || lower.equals("o3") || lower.contains("o1-") || lower.contains("o3-")
                    || lower.contains("/o1") || lower.contains("/o3")) {
                return true;
            }
            for (String m : REASONING_MARKERS) {
                if ("o1".equals(m) || "o3".equals(m)) {
                    continue;
                }
                if (lower.contains(m)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean containsAny(String lower, List<String> markers) {
        for (String marker : markers) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }
}
