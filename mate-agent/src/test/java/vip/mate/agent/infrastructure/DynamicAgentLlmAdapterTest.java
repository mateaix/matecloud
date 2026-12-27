package vip.mate.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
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
        server.start();
        try {
            ILlmProviderRepository repo = mock(ILlmProviderRepository.class);
            ConnectorCryptoService crypto = new ConnectorCryptoService("test-master-secret");
            DynamicAgentLlmAdapter adapter = new DynamicAgentLlmAdapter(
                    repo, new LlmProviderCatalogDomainService(), new MbtiPersonaCatalogService(),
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
        } finally {
            server.stop(0);
        }
    }
}
