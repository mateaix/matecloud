package vip.mate.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.valobj.LlmChatMessage;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DynamicAgentLlmAdapterTest {

    @Test
    void callsLiveOpenAiAndAnthropicEndpointsAndFallsBackWhenUnconfigured() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();

        server.createContext("/v1/chat/completions", ex -> {
            byte[] body = "{\"choices\":[{\"message\":{\"content\":\"LIVE_OPENAI_OK\"}}],\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":5,\"total_tokens\":17}}"
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.createContext("/v1/messages", ex -> {
            byte[] body = "{\"content\":[{\"type\":\"text\",\"text\":\"LIVE_CLAUDE_OK\"}],\"usage\":{\"input_tokens\":10,\"output_tokens\":4}}"
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.createContext("/reasoner/v1/chat/completions", ex -> {
            byte[] body = "{\"choices\":[{\"message\":{\"reasoning_content\":\"step1\",\"content\":\"<think>inner</think>FINAL_ANSWER\"}}],\"usage\":{\"prompt_tokens\":8,\"completion_tokens\":6,\"total_tokens\":14}}"
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.createContext("/fail/v1/chat/completions", ex -> {
            byte[] body = "{\"error\":\"upstream down\"}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(503, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.createContext("/embed/v1/embeddings", ex -> {
            byte[] body = "{\"data\":[{\"embedding\":[0.1,0.2,0.3]}],\"usage\":{\"total_tokens\":4}}"
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
        try {
            ILlmProviderRepository repo = mock(ILlmProviderRepository.class);
            ConnectorCryptoService crypto = new ConnectorCryptoService("test-master-secret");
            LlmHealthRegistry healthRegistry = new LlmHealthRegistry();
            DynamicAgentLlmAdapter adapter = new DynamicAgentLlmAdapter(
                    repo, new LlmProviderCatalogDomainService(), new LlmModelCapabilityClassifier(),
                    healthRegistry, new MbtiPersonaCatalogService(),
                    crypto, null, null, new ObjectMapper());

            // 1. Unconfigured fallback
            when(repo.findByTenant(any(), any())).thenReturn(List.of());
            AgentProfileAggregate profile = AgentProfileAggregate.builder()
                    .code("ops-sre").name("SRE 专家").systemPrompt("Sys").build();
            assertTrue(adapter.generatePlan(profile, "诊断 504").contains("模型管理"));

            // 2. Live OpenAI-compatible HTTP call
            LlmProviderAggregate oai = LlmProviderAggregate.create(
                    "1", "0", "local-oai", "Local OAI", LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT,
                    "http://127.0.0.1:" + port + "/v1", crypto.encrypt("sk-test"),
                    "[{\"id\":\"gpt-4o-mini\",\"name\":\"GPT-4o mini\",\"enabled\":true}]", "gpt-4o-mini", "");
            LlmCompletionResult oaiRes = adapter.callLive(oai, "gpt-4o-mini", "sys", "hi", 0.1, 32);
            assertEquals("LIVE_OPENAI_OK", oaiRes.content());
            assertEquals(17, oaiRes.totalTokens());
            assertTrue(oaiRes.live());

            // 3. Live Anthropic Messages HTTP call
            LlmProviderAggregate claude = LlmProviderAggregate.create(
                    "2", "0", "local-claude", "Local Claude", LlmProtocol.ANTHROPIC, LlmPurpose.CHAT,
                    "http://127.0.0.1:" + port, crypto.encrypt("sk-ant-test"),
                    "[{\"id\":\"claude-sonnet-4\",\"name\":\"Claude\",\"enabled\":true}]", "claude-sonnet-4", "");
            LlmCompletionResult claudeRes = adapter.callLive(claude, "claude-sonnet-4", "sys", "hi", 0.1, 32);
            assertEquals("LIVE_CLAUDE_OK", claudeRes.content());
            assertEquals(14, claudeRes.totalTokens());

            // 4. Multi-turn chat extracts reasoning_content & <think>...</think>
            LlmProviderAggregate reasoner = LlmProviderAggregate.create(
                    "3", "0", "r1", "Reasoner", LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT,
                    "http://127.0.0.1:" + port + "/reasoner/v1", crypto.encrypt("sk-r1"),
                    "[{\"id\":\"deepseek-r1\",\"name\":\"R1\",\"enabled\":true}]", "deepseek-r1", "");
            when(repo.findByTenant(any(), any())).thenReturn(List.of(reasoner));
            LlmChatResult chatRes = adapter.chat(profile, "r1/deepseek-r1", "extra",
                    List.of(new LlmChatMessage("user", "hello"), new LlmChatMessage("assistant", "hi"), new LlmChatMessage("user", "why?")));
            assertTrue(chatRes.live());
            assertEquals("FINAL_ANSWER", chatRes.content());
            assertTrue(chatRes.reasoning().contains("step1"));
            assertTrue(chatRes.reasoning().contains("inner"));
            assertEquals(14, chatRes.totalTokens());

            // 5. Failover from unhealthy primary (503) to healthy secondary
            LlmProviderAggregate badPrimary = LlmProviderAggregate.create(
                    "4", "0", "primary-bad", "Bad Primary", LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT,
                    "http://127.0.0.1:" + port + "/fail/v1", crypto.encrypt("sk-bad"),
                    "[{\"id\":\"m-bad\",\"name\":\"Bad\",\"enabled\":true}]", "m-bad", "");
            badPrimary.markActive("m-bad");
            badPrimary.setPriority(10);
            oai.setPriority(20);
            when(repo.findByTenant(any(), any())).thenReturn(List.of(badPrimary, oai));
            LlmChatResult failoverRes = adapter.chat(profile, "primary-bad/m-bad", "",
                    List.of(new LlmChatMessage("user", "ping")));
            assertTrue(failoverRes.live());
            assertEquals("LIVE_OPENAI_OK", failoverRes.content());
            assertEquals("local-oai", failoverRes.providerCode());
            assertTrue(!healthRegistry.isAvailable("primary-bad", "m-bad"));

            // 6. Draft embedding probe succeeds
            LlmCompletionResult embedProbe = adapter.testDraftConnection(
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.EMBEDDING,
                    "http://127.0.0.1:" + port + "/embed/v1", "sk-emb", "text-embedding-3-small");
            assertTrue(embedProbe.live());
            assertTrue(embedProbe.content().contains("dim=3"));

            // 7. Legacy 7-field JSON parses cleanly with capability enrichment
            assertEquals(1, adapter.parseModels("[{\"id\":\"gpt-4o\",\"name\":\"GPT-4o\",\"enabled\":true,\"reasoning\":false,\"embedding\":false}]", LlmPurpose.CHAT).size());
            assertTrue(adapter.parseModels("[{\"id\":\"gpt-4o\",\"name\":\"GPT-4o\",\"enabled\":true,\"reasoning\":false,\"embedding\":false}]", LlmPurpose.CHAT).get(0).vision());
        } finally {
            server.stop(0);
        }
    }
}
