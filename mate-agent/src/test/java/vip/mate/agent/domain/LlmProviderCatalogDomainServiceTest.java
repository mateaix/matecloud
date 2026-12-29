package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.base.exception.BizException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmProviderCatalogDomainServiceTest {

    private final LlmProviderCatalogDomainService service = new LlmProviderCatalogDomainService();

    @Test
    void exposesPresetsValidatesUrlsAndNormalizesEndpoints() {
        long chatPresets = service.listPresets().stream().filter(p -> p.purpose() == vip.mate.agent.types.enums.LlmPurpose.CHAT).count();
        long embedPresets = service.listPresets().stream().filter(p -> p.purpose() == vip.mate.agent.types.enums.LlmPurpose.EMBEDDING).count();
        assertEquals(19, chatPresets);
        assertEquals(4, embedPresets);
        assertTrue(service.findPreset("deepseek").isPresent());
        assertTrue(service.findPreset("openai-embedding").isPresent());
        assertTrue(service.findPreset("siliconflow-embedding").isPresent());
        assertTrue(service.findPreset("anthropic").isPresent());
        assertTrue(service.findPreset("volces").isPresent());
        assertTrue(service.findPreset("hunyuan").isPresent());
        assertTrue(service.findPreset("groq").isPresent());
        assertTrue(service.findPreset("modelscope").isPresent());
        assertTrue(service.findPreset("ollama").isPresent());

        // Safe URL normalization
        assertEquals("https://api.openai.com/v1/chat/completions",
                service.normalizeChatCompletionsUrl("https://api.openai.com/v1/", LlmProtocol.OPENAI_COMPAT));
        assertEquals("https://open.bigmodel.cn/api/paas/v4/chat/completions",
                service.normalizeChatCompletionsUrl("https://open.bigmodel.cn/api/paas/v4", LlmProtocol.OPENAI_COMPAT));
        assertEquals("https://api.anthropic.com/v1/messages",
                service.normalizeChatCompletionsUrl("https://api.anthropic.com", LlmProtocol.ANTHROPIC));
        assertEquals("http://host.docker.internal:11434/api/tags",
                service.normalizeModelsUrl("http://host.docker.internal:11434/v1", LlmProtocol.OLLAMA));
        assertEquals("https://api.openai.com/v1/embeddings",
                service.normalizeEmbeddingsUrl("https://api.openai.com/v1", LlmProtocol.OPENAI_COMPAT));
        assertEquals("http://host.docker.internal:11434/api/embeddings",
                service.normalizeEmbeddingsUrl("http://host.docker.internal:11434/v1", LlmProtocol.OLLAMA));

        // Allows local/LAN HTTP gateways, blocks remote HTTP & cloud metadata IP
        service.validateBaseUrl("http://127.0.0.1:3000/v1", LlmProtocol.OPENAI_COMPAT);
        service.validateBaseUrl("http://host.docker.internal:11434/v1", LlmProtocol.OLLAMA);
        assertThrows(BizException.class, () -> service.validateBaseUrl("http://api.openai.com/v1", LlmProtocol.OPENAI_COMPAT));
        assertThrows(BizException.class, () -> service.validateBaseUrl("http://169.254.169.254/latest/meta-data", LlmProtocol.OPENAI_COMPAT));
        assertThrows(BizException.class, () -> service.validateBaseUrl("file:///etc/passwd", LlmProtocol.OPENAI_COMPAT));
    }
}
