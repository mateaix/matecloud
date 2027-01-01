package vip.mate.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.adapter.port.LlmStreamListener;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.LlmChatMessage;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter;
import vip.mate.agent.infrastructure.adapter.port.SseAgentEventPublisher;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.infrastructure.support.TaskCancellationRegistry;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class StreamingLlmAndSseReplayTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private DynamicAgentLlmAdapter createAdapter() {
        return new DynamicAgentLlmAdapter(
                mock(ILlmProviderRepository.class),
                new LlmProviderCatalogDomainService(),
                new LlmModelCapabilityClassifier(),
                new LlmHealthRegistry(),
                new MbtiPersonaCatalogService(),
                new ConnectorCryptoService("stream-test-secret"),
                null,
                null,
                mapper
        );
    }

    @Test
    void streamsOpenAiReasoningContentToolCallsAndUsage() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/v1/chat/completions", ex -> {
            String sse = String.join("\n",
                    "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"先分析\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"<thi\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"nk>内部推理</think>你好\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"世界\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"function\":{\"name\":\"get_\",\"arguments\":\"{\\\"id\\\":\"}}]}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"name\":\"user\",\"arguments\":\"1}\"}}]}}]}",
                    "",
                    "data: {\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":20,\"total_tokens\":30}}",
                    "",
                    "data: [DONE]",
                    ""
            );
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/event-stream");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            LlmProviderAggregate provider = LlmProviderAggregate.builder()
                    .id("p1").tenantId("0").providerCode("ollama").displayName("Test")
                    .protocol(LlmProtocol.OLLAMA).purpose(LlmPurpose.CHAT)
                    .baseUrl("http://127.0.0.1:" + port).defaultModel("test-model").enabled(1).build();

            StringBuilder reasoning = new StringBuilder();
            StringBuilder content = new StringBuilder();
            LlmStreamListener listener = new LlmStreamListener() {
                @Override public void onReasoningDelta(String delta) { reasoning.append(delta); }
                @Override public void onContentDelta(String delta) { content.append(delta); }
            };

            var res = createAdapter().callLiveChatWithToolsStream(
                    provider, "test-model", "sys",
                    List.of(new LlmChatMessage("user", "hi")),
                    List.of(), 0.2, 1024, listener);

            assertThat(reasoning.toString()).isEqualTo("先分析内部推理");
            assertThat(content.toString()).isEqualTo("你好世界");
            assertThat(res.content()).isEqualTo("你好世界");
            assertThat(res.reasoning()).isEqualTo("先分析内部推理");
            assertThat(res.totalTokens()).isEqualTo(30L);
            assertThat(res.toolCalls()).hasSize(1);
            assertThat(res.toolCalls().get(0).id()).isEqualTo("call_1");
            assertThat(res.toolCalls().get(0).name()).isEqualTo("get_user");
            assertThat(res.toolCalls().get(0).argumentsJson()).isEqualTo("{\"id\":1}");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void streamsAnthropicThinkingTextAndToolUse() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/v1/messages", ex -> {
            String sse = String.join("\n",
                    "data: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":12}}}",
                    "",
                    "data: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"Step1\"}}",
                    "",
                    "data: {\"type\":\"content_block_delta\",\"index\":1,\"delta\":{\"type\":\"text_delta\",\"text\":\"Hello \"}}",
                    "",
                    "data: {\"type\":\"content_block_delta\",\"index\":1,\"delta\":{\"type\":\"text_delta\",\"text\":\"Claude\"}}",
                    "",
                    "data: {\"type\":\"content_block_start\",\"index\":2,\"content_block\":{\"type\":\"tool_use\",\"id\":\"toolu_9\",\"name\":\"lookup\"}}",
                    "",
                    "data: {\"type\":\"content_block_delta\",\"index\":2,\"delta\":{\"type\":\"input_json_delta\",\"partial_json\":\"{\\\"q\\\":\\\"ok\\\"}\"}}",
                    "",
                    "data: {\"type\":\"message_delta\",\"usage\":{\"output_tokens\":8}}",
                    "",
                    "data: {\"type\":\"message_stop\"}",
                    ""
            );
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/event-stream");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            LlmProviderAggregate provider = LlmProviderAggregate.builder()
                    .id("p2").tenantId("0").providerCode("anthropic").displayName("Test")
                    .protocol(LlmProtocol.ANTHROPIC).purpose(LlmPurpose.CHAT)
                    .baseUrl("http://127.0.0.1:" + port).defaultModel("claude-test").enabled(1).build();

            StringBuilder reasoning = new StringBuilder();
            StringBuilder content = new StringBuilder();
            var res = createAdapter().callLiveChatWithToolsStream(
                    provider, "claude-test", "sys",
                    List.of(new LlmChatMessage("user", "hi")),
                    List.of(), 0.2, 1024, new LlmStreamListener() {
                        @Override public void onReasoningDelta(String delta) { reasoning.append(delta); }
                        @Override public void onContentDelta(String delta) { content.append(delta); }
                    });

            assertThat(reasoning.toString()).isEqualTo("Step1");
            assertThat(content.toString()).isEqualTo("Hello Claude");
            assertThat(res.promptTokens()).isEqualTo(12L);
            assertThat(res.completionTokens()).isEqualTo(8L);
            assertThat(res.toolCalls()).hasSize(1);
            assertThat(res.toolCalls().get(0).name()).isEqualTo("lookup");
            assertThat(res.toolCalls().get(0).argumentsJson()).isEqualTo("{\"q\":\"ok\"}");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void cooperativeCancelAbortsOpenAiStreamEarly() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/v1/chat/completions", ex -> {
            String sse = String.join("\n",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"first\"}}]}",
                    "",
                    "data: {\"choices\":[{\"delta\":{\"content\":\"second\"}}]}",
                    "",
                    "data: [DONE]",
                    ""
            );
            byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/event-stream");
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            LlmProviderAggregate provider = LlmProviderAggregate.builder()
                    .id("p3").tenantId("0").providerCode("ollama").displayName("Test")
                    .protocol(LlmProtocol.OLLAMA).purpose(LlmPurpose.CHAT)
                    .baseUrl("http://127.0.0.1:" + port).defaultModel("m").enabled(1).build();
            AtomicBoolean cancelled = new AtomicBoolean(false);
            var res = createAdapter().callLiveChatWithToolsStream(
                    provider, "m", "sys", List.of(new LlmChatMessage("user", "hi")),
                    List.of(), 0.2, 512, new LlmStreamListener() {
                        @Override public void onContentDelta(String delta) { cancelled.set(true); }
                        @Override public boolean isCancelled() { return cancelled.get(); }
                    });
            assertThat(res.content()).isEqualTo("first");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void sseReplayAuthSnapshotAndCancelRegistryWorkAcrossVirtualThreads() throws Exception {
        SseAgentEventPublisher publisher = new SseAgentEventPublisher();
        try {
            publisher.publish(AgentStreamEvent.of("t1", "thought.delta", "a1", "Arch", Map.of("delta", "A")));
            publisher.publish(AgentStreamEvent.of("t1", "message.delta", "a1", "Arch", Map.of("delta", "B")));
            publisher.publish(AgentStreamEvent.of("t1", "task.status", "a1", "Arch", Map.of("status", "SUCCEEDED")));
            var replay = publisher.replayAfter("t1", 1L);
            assertThat(replay).hasSize(2);
            assertThat(replay.get(0).seq()).isEqualTo(2L);
            assertThat(replay.get(1).seq()).isEqualTo(3L);
        } finally {
            publisher.shutdown();
        }

        var snap = new AgentAuthContext.AuthSnapshot("t-42", "u-7", "Rex", "d-1", "w-2",
                List.of("admin"), List.of("d-1", "w-2", "admin"), true);
        AtomicReference<String> observed = new AtomicReference<>();
        Thread vt = Thread.ofVirtual().start(() -> AgentAuthContext.runWithSnapshot(snap, () ->
                observed.set(AgentAuthContext.currentTenantId() + ":" + AgentAuthContext.currentUserId()
                        + ":" + AgentAuthContext.isAdmin())));
        vt.join();
        assertThat(observed.get()).isEqualTo("t-42:u-7:true");
        assertThat(AgentAuthContext.currentUserId()).isNull();

        TaskCancellationRegistry reg = new TaskCancellationRegistry();
        reg.register("t1");
        assertThat(reg.isCancelled("t1")).isFalse();
        reg.cancel("t1");
        assertThat(reg.isCancelled("t1")).isTrue();
        reg.clear("t1");
        assertThat(reg.isCancelled("t1")).isFalse();
    }
}
