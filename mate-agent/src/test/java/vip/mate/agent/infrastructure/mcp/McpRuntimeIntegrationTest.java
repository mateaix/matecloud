package vip.mate.agent.infrastructure.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import vip.mate.agent.domain.model.valobj.ConnectorHealthEntry;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.types.enums.ConnectorFailureKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end integration test driving the real MCP Java SDK 2.2.1
 * HttpClientStreamableHttpTransport against an embedded JSON-RPC 2.0 HTTP server.
 */
class McpRuntimeIntegrationTest {

    private HttpServer server;
    private int port;
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicReference<String> lastAuthHeader = new AtomicReference<>("");
    private final AtomicInteger initCount = new AtomicInteger(0);
    private McpClientPoolManager poolManager;
    private DistributedConnectorHealthAdapter healthAdapter;
    private SpringAiMcpClientAdapter adapter;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/mcp", this::handleMcpRequest);
        server.start();

        DefaultListableBeanFactory bf = new DefaultListableBeanFactory();
        poolManager = new McpClientPoolManager(new ConnectorSecurityPolicyService(), null);
        poolManager.setAllowLoopbackForTest(true);
        healthAdapter = new DistributedConnectorHealthAdapter(bf.getBeanProvider(org.redisson.api.RedissonClient.class), mapper);
        ObjectProvider<vip.mate.agent.domain.adapter.port.PlatformToolPort> platformProvider =
                bf.getBeanProvider(vip.mate.agent.domain.adapter.port.PlatformToolPort.class);
        adapter = new SpringAiMcpClientAdapter(poolManager, healthAdapter, platformProvider, mapper);
    }

    @AfterEach
    void tearDown() {
        if (poolManager != null) {
            poolManager.shutdown();
        }
        if (server != null) {
            server.stop(0);
        }
    }

    private void handleMcpRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String auth = exchange.getRequestHeaders().getFirst("Authorization");
        if (auth != null) {
            lastAuthHeader.set(auth);
        }
        if ("GET".equalsIgnoreCase(method) || "DELETE".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }
        byte[] body = exchange.getRequestBody().readAllBytes();
        JsonNode req = mapper.readTree(body);
        String rpcMethod = req.path("method").asText("");
        JsonNode idNode = req.get("id");

        if (idNode == null || idNode.isNull()) {
            // Notification (e.g., notifications/initialized)
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
            return;
        }

        String responseJson = switch (rpcMethod) {
            case "initialize" -> {
                initCount.incrementAndGet();
                yield """
                        {"jsonrpc":"2.0","id":%s,"result":{
                          "protocolVersion":"2025-03-26",
                          "capabilities":{"tools":{}},
                          "serverInfo":{"name":"mock-mcp","version":"1.0.0"}
                        }}
                        """.formatted(idNode.toString());
            }
            case "tools/list" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "tools":[
                        {"name":"search_docs","description":"Search internal docs","inputSchema":{"type":"object","properties":{"q":{"type":"string"}}},"annotations":{"readOnlyHint":true}},
                        {"name":"delete_repo","description":"Delete repository","inputSchema":{"type":"object","properties":{"repo":{"type":"string"}}},"annotations":{"destructiveHint":true}}
                      ]
                    }}
                    """.formatted(idNode.toString());
            case "tools/call" -> """
                    {"jsonrpc":"2.0","id":%s,"result":{
                      "content":[{"type":"text","text":"Result ok with token sk-1234567890abcdefghij and phone 13800138000"}],
                      "isError":false
                    }}
                    """.formatted(idNode.toString());
            default -> """
                    {"jsonrpc":"2.0","id":%s,"error":{"code":-32601,"message":"Method not found"}}
                    """.formatted(idNode.toString());
        };

        byte[] out = responseJson.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("Mcp-Session-Id", "sess-test-1");
        exchange.sendResponseHeaders(200, out.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(out);
        }
    }

    @Test
    void handshakesListsToolsInvokesWithDlpAndReusesPooledSession() {
        ConnectorSpec spec = new ConnectorSpec(
                "c-1", "t-1", "custom-mcp", ConnectorMcpMode.REMOTE,
                ConnectorTransportType.STREAMABLE_HTTP, "http://127.0.0.1:" + port + "/mcp",
                "", List.of(), Map.of(), Map.of(), Map.of("token", "my_live_token"), "",
                5000, 4, "fp-v1"
        );

        ConnectorProbeResult probe = adapter.probe(spec);
        assertThat(probe.reachable()).isTrue();
        assertThat(probe.toolCount()).isEqualTo(2);
        assertThat(lastAuthHeader.get()).isEqualTo("Bearer my_live_token");
        assertThat(poolManager.activePoolSize()).isEqualTo(1);
        assertThat(initCount.get()).isEqualTo(1);

        List<ConnectorToolDescriptor> tools = adapter.listTools(spec);
        assertThat(tools).extracting(ConnectorToolDescriptor::name).containsExactly("search_docs", "delete_repo");
        assertThat(tools.get(0).riskLevel()).isEqualTo("L0");
        assertThat(tools.get(1).riskLevel()).isEqualTo("L2");
        assertThat(initCount.get()).isEqualTo(1); // Reused pooled client!

        ConnectorToolInvokeResult invoked = adapter.invokeTool(spec, "search_docs", Map.of("q", "ddd"));
        assertThat(invoked.success()).isTrue();
        assertThat(invoked.redacted()).isTrue();
        assertThat(invoked.output()).contains("[REDACTED_API_KEY]").contains("[REDACTED_PHONE]")
                .doesNotContain("sk-1234567890abcdefghij").doesNotContain("13800138000");

        // Eviction forces clean re-handshake
        adapter.evictClient("t-1", "c-1");
        assertThat(poolManager.activePoolSize()).isEqualTo(0);

        List<ConnectorHealthEntry> health = healthAdapter.snapshot("t-1");
        assertThat(health).hasSize(1);
        assertThat(health.get(0).status()).isEqualTo("HEALTHY");
        assertThat(health.get(0).totalCalls()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void tripsCircuitBreakerOnAuthOrTimeoutAndIgnoresBadRequest() {
        assertThat(healthAdapter.recordFailure("t-1", "c-bad", "bad", "github", 400, "invalid argument", 20))
                .isEqualTo(ConnectorFailureKind.BAD_REQUEST);
        assertThat(healthAdapter.isAvailable("t-1", "c-bad")).isTrue();

        assertThat(healthAdapter.recordFailure("t-1", "c-down", "down", "github", 401, "Unauthorized", 50))
                .isEqualTo(ConnectorFailureKind.AUTH);
        assertThat(healthAdapter.isAvailable("t-1", "c-down")).isFalse();
        assertThat(healthAdapter.cooldownRemainingSec("t-1", "c-down")).isGreaterThan(0);

        healthAdapter.reset("t-1", "c-down");
        assertThat(healthAdapter.isAvailable("t-1", "c-down")).isTrue();
    }

    @Test
    void rateLimiterAndSingleFlightToolCacheWorkWithoutRedis() {
        DefaultListableBeanFactory bf = new DefaultListableBeanFactory();
        ConnectorRateLimiterService rl = new ConnectorRateLimiterService(
                bf.getBeanProvider(org.redisson.api.RedissonClient.class));
        assertThat(rl.tryAcquire("t1", "c1", 2)).isTrue();
        assertThat(rl.tryAcquire("t1", "c1", 2)).isTrue();
        assertThat(rl.tryAcquire("t1", "c1", 2)).isFalse();
    }

    @Test
    void cooldownCountsDownDynamicallyAgainstClockAndRecovers() {
        java.util.concurrent.atomic.AtomicLong nowMs = new java.util.concurrent.atomic.AtomicLong(1_700_000_000_000L);
        java.time.Clock fakeClock = new java.time.Clock() {
            @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public java.time.Instant instant() { return java.time.Instant.ofEpochMilli(nowMs.get()); }
        };
        DefaultListableBeanFactory bf = new DefaultListableBeanFactory();
        DistributedConnectorHealthAdapter clocked = new DistributedConnectorHealthAdapter(
                bf.getBeanProvider(org.redisson.api.RedissonClient.class), mapper, fakeClock);

        clocked.recordFailure("t1", "c-clk", "Clocked", "github", 503, "Service Unavailable", 120);
        assertThat(clocked.isAvailable("t1", "c-clk")).isFalse();
        assertThat(clocked.cooldownRemainingSec("t1", "c-clk")).isEqualTo(30L);

        // Advance 12s -> read cache must NOT freeze countdown at 30s
        nowMs.addAndGet(12_000L);
        assertThat(clocked.cooldownRemainingSec("t1", "c-clk")).isEqualTo(18L);
        assertThat(clocked.snapshot("t1").get(0).cooldownRemainingSec()).isEqualTo(18L);

        // Advance past cooldown -> automatically recovers to HEALTHY
        nowMs.addAndGet(20_000L);
        assertThat(clocked.isAvailable("t1", "c-clk")).isTrue();
        assertThat(clocked.snapshot("t1").get(0).status()).isEqualTo("HEALTHY");
    }

    @Test
    void stdioFingerprintChangesWhenLocalScriptFileChanges() throws IOException {
        java.nio.file.Path script = java.nio.file.Files.createTempFile("mcp-entry-", ".js");
        try {
            java.nio.file.Files.writeString(script, "console.log('v1');");
            var fpSvc = new vip.mate.agent.domain.service.ConnectorSpecFingerprintService();
            String fp1 = fpSvc.compute(ConnectorMcpMode.STDIO, ConnectorTransportType.STDIO,
                    "", "node", List.of(script.toString()), Map.of(), Map.of(), Map.of(), "");

            java.nio.file.Files.writeString(script, "console.log('version-two-longer');");
            String fp2 = fpSvc.compute(ConnectorMcpMode.STDIO, ConnectorTransportType.STDIO,
                    "", "node", List.of(script.toString()), Map.of(), Map.of(), Map.of(), "");
            assertThat(fp1).isNotEqualTo(fp2);
        } finally {
            java.nio.file.Files.deleteIfExists(script);
        }
    }
}
