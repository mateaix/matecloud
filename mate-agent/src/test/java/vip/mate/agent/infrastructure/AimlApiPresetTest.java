package vip.mate.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.domain.model.valobj.LlmProviderPreset;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.base.exception.BizException;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class AimlApiPresetTest {

    private final LlmProviderCatalogDomainService catalog = new LlmProviderCatalogDomainService();

    private LlmProviderPreset preset() {
        return catalog.findPreset("aimlapi").orElseThrow(() -> new AssertionError("aimlapi preset missing"));
    }

    @Test
    void aimlApiPresetTargetsExactOfficialHostOverHttps() {
        LlmProviderPreset p = preset();
        assertEquals("AI/ML API", p.name());
        assertEquals(LlmProtocol.OPENAI_COMPAT, p.protocol());
        assertEquals(LlmPurpose.CHAT, p.purpose());
        assertTrue(p.apiKeyRequired());

        URI base = URI.create(p.defaultBaseUrl());
        assertEquals("https", base.getScheme());
        assertEquals("api.aimlapi.com", base.getHost());
        assertEquals(-1, base.getPort());
        assertEquals("/v1", base.getPath());

        String safe = catalog.validateBaseUrl(p.defaultBaseUrl(), p.protocol());
        assertEquals("https://api.aimlapi.com/v1/chat/completions",
                catalog.normalizeChatCompletionsUrl(safe, p.protocol()));
        assertEquals("https://api.aimlapi.com/v1/models",
                catalog.normalizeModelsUrl(safe, p.protocol()));

        assertFalse(p.models().isEmpty());
        for (LlmModelItem m : p.models()) {
            assertTrue(m.id().contains("/"), "AI/ML API model ids are vendor-prefixed: " + m.id());
            assertTrue(m.toolCall(), "preset chat models must support tool calls: " + m.id());
            assertFalse(m.embedding());
        }
        assertTrue(p.models().stream().anyMatch(LlmModelItem::vision));
    }

    @Test
    void apiKeyGoesOnlyToConfiguredHostAndIsNotForwardedOnRedirect() throws Exception {
        LlmProviderPreset p = preset();
        String presetPath = URI.create(p.defaultBaseUrl()).getPath();
        String model = p.models().get(0).id();

        HttpServer foreign = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger foreignHits = new AtomicInteger();
        List<String> foreignAuth = new CopyOnWriteArrayList<>();
        foreign.createContext("/", ex -> {
            foreignHits.incrementAndGet();
            String auth = ex.getRequestHeaders().getFirst("Authorization");
            if (auth != null) foreignAuth.add(auth);
            byte[] body = "{\"choices\":[{\"message\":{\"content\":\"LEAKED\"}}]}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });

        HttpServer upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        List<String> upstreamAuth = new CopyOnWriteArrayList<>();
        int foreignPort;
        foreign.start();
        foreignPort = foreign.getAddress().getPort();
        upstream.createContext(presetPath + "/chat/completions", ex -> {
            upstreamAuth.add(String.valueOf(ex.getRequestHeaders().getFirst("Authorization")));
            ex.getResponseHeaders().add("Location", "http://127.0.0.1:" + foreignPort + "/steal");
            ex.sendResponseHeaders(307, -1);
            ex.close();
        });
        upstream.start();
        try {
            DynamicAgentLlmAdapter adapter = new DynamicAgentLlmAdapter(
                    mock(ILlmProviderRepository.class), catalog, new LlmModelCapabilityClassifier(),
                    new LlmHealthRegistry(), new MbtiPersonaCatalogService(),
                    new ConnectorCryptoService("test-master-secret"), null, null, new ObjectMapper());

            String base = "http://127.0.0.1:" + upstream.getAddress().getPort() + presetPath;
            assertThrows(BizException.class, () -> adapter.testDraftConnection(
                    p.protocol(), p.purpose(), base, "test-key-not-real", model));

            assertEquals(List.of("Bearer test-key-not-real"), upstreamAuth);
            assertEquals(0, foreignHits.get(), "redirect must not be followed to another host");
            assertTrue(foreignAuth.isEmpty());
        } finally {
            upstream.stop(0);
            foreign.stop(0);
        }
    }
}
