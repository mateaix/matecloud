package vip.mate.agent.infrastructure.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorRuntimeService;
import vip.mate.agent.application.command.SecurityAuditCommandService;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.trigger.mcp.MateAgentMcpServerTools;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class McpFullProtocolAndObservabilityTest {

    private HttpServer server;
    private int port;
    private final ObjectMapper mapper = new ObjectMapper();
    private McpClientPoolManager poolManager;
    private SpringAiMcpClientAdapter adapter;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/mcp", this::handle);
        server.start();

        DefaultListableBeanFactory bf = new DefaultListableBeanFactory();
        poolManager = new McpClientPoolManager(new ConnectorSecurityPolicyService(), null);
        poolManager.setAllowLoopbackForTest(true);
        DistributedConnectorHealthAdapter health = new DistributedConnectorHealthAdapter(
                bf.getBeanProvider(org.redisson.api.RedissonClient.class), mapper);
        adapter = new SpringAiMcpClientAdapter(poolManager, health,
                bf.getBeanProvider(vip.mate.agent.domain.adapter.port.PlatformToolPort.class), mapper);
    }

    @AfterEach
    void tearDown() {
        if (poolManager != null) poolManager.shutdown();
        if (server != null) server.stop(0);
    }

    private void handle(HttpExchange ex) throws IOException {
        if ("GET".equalsIgnoreCase(ex.getRequestMethod()) || "DELETE".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(200, -1);
            ex.close();
            return;
        }
        JsonNode req = mapper.readTree(ex.getRequestBody().readAllBytes());
        String m = req.path("method").asText("");
        JsonNode id = req.get("id");
        if (id == null || id.isNull()) {
            ex.sendResponseHeaders(202, -1);
            ex.close();
            return;
        }
        String resp = switch (m) {
            case "initialize" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "protocolVersion":"2025-03-26",
                      "capabilities":{"tools":{},"resources":{},"prompts":{}},
                      "serverInfo":{"name":"full-mcp","version":"1.0.0"}
                    }}
                    """.formatted(id);
            case "resources/list" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "resources":[{"uri":"doc://handbook","name":"Handbook","description":"Eng guide","mimeType":"text/markdown"}]
                    }}
                    """.formatted(id);
            case "resources/read" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "contents":[{"uri":"doc://handbook","mimeType":"text/markdown","text":"Guide with secret sk-1234567890abcdefghij"}]
                    }}
                    """.formatted(id);
            case "prompts/list" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "prompts":[{"name":"code_review","description":"Review PR","arguments":[{"name":"pr","required":true}]}]
                    }}
                    """.formatted(id);
            case "prompts/get" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "description":"Review PR prompt",
                      "messages":[{"role":"user","content":{"type":"text","text":"Please review PR #42"}}]
                    }}
                    """.formatted(id);
            default -> "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":{\"tools\":[]}}";
        };
        byte[] out = resp.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(200, out.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(out);
        }
    }

    @Test
    void readsResourcesAndRendersPromptsWithDlp() {
        ConnectorSpec spec = new ConnectorSpec("c-full", "0", "custom-mcp", ConnectorMcpMode.REMOTE,
                ConnectorTransportType.STREAMABLE_HTTP, "http://127.0.0.1:" + port + "/mcp",
                "", List.of(), Map.of(), Map.of(), Map.of(), "", 5000, 4, "fp-full");

        var resources = adapter.listResources(spec);
        assertThat(resources).hasSize(1);
        assertThat(resources.get(0).uri()).isEqualTo("doc://handbook");

        var content = adapter.readResource(spec, "doc://handbook");
        assertThat(content.redacted()).isTrue();
        assertThat(content.text()).contains("[REDACTED_API_KEY]").doesNotContain("sk-1234567890abcdefghij");

        var prompts = adapter.listPrompts(spec);
        assertThat(prompts).hasSize(1);
        assertThat(prompts.get(0).name()).isEqualTo("code_review");
        assertThat(prompts.get(0).argumentNames()).containsExactly("pr");

        var rendered = adapter.getPrompt(spec, "code_review", Map.of("pr", "42"));
        assertThat(rendered.content()).contains("Please review PR #42");
    }

    @Test
    void dnsRebindingGuardMetricsAuditAndServerReadOnlyGuardWork() {
        var policy = new ConnectorSecurityPolicyService();
        assertThat(policy.validateResolvedAddresses("https://127.0.0.1/mcp", false).valid()).isFalse();
        assertThat(policy.validateResolvedAddresses("https://localhost/mcp", true).valid()).isFalse();

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        SecurityAuditCommandService audit = mock(SecurityAuditCommandService.class);
        DefaultListableBeanFactory bf = new DefaultListableBeanFactory();
        bf.registerSingleton("meterRegistry", registry);
        bf.registerSingleton("audit", audit);
        bf.registerSingleton("pool", poolManager);
        ConnectorObservabilityService obs = new ConnectorObservabilityService(
                bf.getBeanProvider(MeterRegistry.class),
                bf.getBeanProvider(SecurityAuditCommandService.class),
                bf.getBeanProvider(McpClientPoolManager.class));

        obs.recordInvocation("c1", "github", "search_repos", true, false, 45L, "");
        assertThat(registry.counter("mate_agent_mcp_calls_total",
                "kind", "github", "tool", "search_repos", "status", "ok").count()).isEqualTo(1.0);
        verify(audit).recordAudit(any());

        // Bidirectional MCP Server hides OWNER connectors and blocks L2 destructive tools on ALL connectors
        ConnectorRuntimeService runtime = mock(ConnectorRuntimeService.class);
        ConnectorCommandService cmdSvc = mock(ConnectorCommandService.class);
        var sharedConn = vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate.createFull(
                "c1", "0", "u1", "github", "shared-gh", "Shared GH", "", "engineering",
                vip.mate.agent.types.enums.ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE,
                ConnectorTransportType.STREAMABLE_HTTP, "https://api.github.com/mcp", "{}",
                "", "", "", "[]", "", "", "[]", false,
                vip.mate.agent.types.enums.ConnectorVisibility.ALL, "[]", "github", "fp1",
                null, 15000, 8, 20);
        var privateConn = vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate.createFull(
                "c-priv", "0", "u2", "notion", "priv-notion", "Private Notion", "", "knowledge",
                vip.mate.agent.types.enums.ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE,
                ConnectorTransportType.STREAMABLE_HTTP, "https://mcp.notion.com/mcp", "{}",
                "", "", "", "[]", "", "", "[]", false,
                vip.mate.agent.types.enums.ConnectorVisibility.OWNER, "[]", "notion", "fp2",
                null, 15000, 8, 20);
        when(cmdSvc.listAccessibleAggregates()).thenReturn(List.of(sharedConn, privateConn));
        when(runtime.listTools("c1", false)).thenReturn(List.of(
                new ConnectorToolDescriptor("delete_repo", "delete", "danger", "{}", false, true, "L2")
        ));
        MateAgentMcpServerTools serverTools = new MateAgentMcpServerTools(cmdSvc, runtime, mapper);
        String listed = serverTools.listConnectors();
        assertThat(listed).contains("Shared GH").doesNotContain("Private Notion");
        assertThat(serverTools.invokeReadOnly("c-priv", "any_tool", "{}"))
                .contains("not tenant-shared");
        String res = serverTools.invokeReadOnly("c1", "delete_repo", "{}");
        assertThat(res).contains("Only L0 read-only tools");
    }
}
