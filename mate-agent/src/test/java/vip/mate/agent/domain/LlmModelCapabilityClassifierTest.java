package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.types.enums.LlmPurpose;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmModelCapabilityClassifierTest {

    private final LlmModelCapabilityClassifier classifier = new LlmModelCapabilityClassifier();

    @Test
    void classifiesRerankBeforeEmbedding() {
        LlmModelItem reranker = classifier.classify("BAAI/bge-reranker-v2-m3", "BGE Reranker", LlmPurpose.EMBEDDING, 8192, null);
        assertTrue(reranker.rerank());
        assertFalse(reranker.embedding());
        assertFalse(reranker.toolCall());

        LlmModelItem embed = classifier.classify("BAAI/bge-m3", "BGE M3", LlmPurpose.CHAT, 8192, null);
        assertTrue(embed.embedding());
        assertFalse(embed.rerank());
        assertFalse(embed.toolCall());
    }

    @Test
    void classifiesVisionAndReasoningCapabilities() {
        LlmModelItem gpt4o = classifier.classify("gpt-4o", "GPT-4o", LlmPurpose.CHAT, 128000, 16384);
        assertTrue(gpt4o.vision());
        assertTrue(gpt4o.toolCall());
        assertFalse(gpt4o.embedding());
        assertTrue(gpt4o.inputModalities().contains("image"));

        LlmModelItem qwenVl = classifier.classify("Qwen/Qwen2.5-VL-72B-Instruct", "Qwen2.5 VL", LlmPurpose.CHAT, 32768, 4096);
        assertTrue(qwenVl.vision());
        assertFalse(qwenVl.reasoning());

        LlmModelItem r1 = classifier.classify("deepseek-reasoner", "DeepSeek R1", LlmPurpose.CHAT, 64000, 8192);
        assertTrue(r1.reasoning());
        assertTrue(r1.toolCall());

        LlmModelItem o3 = classifier.classify("o3-mini", "o3-mini", LlmPurpose.CHAT, 200000, 32768);
        assertTrue(o3.reasoning());
        assertFalse(o3.vision());
    }

    @Test
    void enrichesLegacyItemWithoutDroppingFlags() {
        LlmModelItem legacy = new LlmModelItem("deepseek-r1", "DeepSeek R1", false, 64000, 8192, false, false);
        LlmModelItem enriched = classifier.enrich(legacy, LlmPurpose.CHAT);
        assertFalse(enriched.enabled());
        assertTrue(enriched.reasoning());
        assertEquals(64000, enriched.contextWindow());
        assertEquals(8192, enriched.maxTokens());
    }
}
