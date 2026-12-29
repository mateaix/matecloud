package vip.mate.agent.infrastructure.mcp.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorOAuthService;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.service.ConnectorCatalogDomainService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ConnectorGatewayAndOAuthDiscoveryTest {

    private final ConnectorSecurityPolicyService policy = new ConnectorSecurityPolicyService();
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void dispatcherRoutesHttpFetchAndBlocksSsrfWhileRedactingOutput() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        server.createContext("/doc", ex -> {
            byte[] html = "<html><script>bad()</script><body><h1>Hello MCP</h1><p>key=sk-1234567890abcdefghij</p></body></html>"
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "text/html");
            ex.sendResponseHeaders(200, html.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(html);
            }
        });
        server.start();
        try {
            HttpFetchGatewayAdapter fetch = new HttpFetchGatewayAdapter(policy);
            fetch.setAllowLoopbackForTest(true);
            ConnectorGatewayDispatcher dispatcher = new ConnectorGatewayDispatcher(List.of(
                    fetch,
                    new GitRestGatewayAdapter(policy, mapper),
                    new KnowledgeRagGatewayAdapter(policy, mapper),
                    new ImSuiteGatewayAdapter(policy, mapper),
                    new ReadOnlySqlGatewayAdapter(),
                    new SearchRestGatewayAdapter(),
                    new CalDavGatewayAdapter(policy),
                    new ImapMailGatewayAdapter(policy)
            ));
            assertThat(dispatcher.supports("fetch")).isTrue();
            assertThat(dispatcher.supports("gitea")).isTrue();
            assertThat(dispatcher.supports("ragflow")).isTrue();
            assertThat(dispatcher.supports("dify")).isTrue();
            assertThat(dispatcher.supports("feishu")).isTrue();
            assertThat(dispatcher.supports("postgres-ro")).isTrue();
            assertThat(dispatcher.supports("caldav")).isTrue();
            assertThat(dispatcher.supports("qq-mail")).isTrue();

            ConnectorSpec spec = new ConnectorSpec("c1", "0", "fetch", ConnectorMcpMode.GATEWAY,
                    ConnectorTransportType.GATEWAY, "", "", List.of(), Map.of(), Map.of(), Map.of(), "", 5000, 4, "fp");
            var res = dispatcher.invoke(spec, "fetch_url", Map.of("url", "http://127.0.0.1:" + port + "/doc"));
            assertThat(res.success()).isTrue();
            assertThat(res.redacted()).isTrue();
            assertThat(res.output()).contains("Hello MCP").doesNotContain("sk-1234567890abcdefghij").doesNotContain("bad()");

            // Disallow loopback in strict mode
            fetch.setAllowLoopbackForTest(false);
            var blocked = dispatcher.invoke(spec, "fetch_url", Map.of("url", "http://169.254.169.254/latest"));
            assertThat(blocked.success()).isFalse();
            assertThat(blocked.errorCode()).isEqualTo("POLICY_DENIED");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void readOnlySqlGatewayBlocksDdlDmlCommentsAndMultiStatements() {
        ReadOnlySqlGatewayAdapter sql = new ReadOnlySqlGatewayAdapter();
        assertThat(sql.validateReadOnlySql("SELECT id, name FROM mate_user LIMIT 10")).isNull();
        assertThat(sql.validateReadOnlySql("WITH cte AS (SELECT 1) SELECT * FROM cte;")).isNull();
        assertThat(sql.validateReadOnlySql("DROP TABLE mate_user")).isNotNull();
        assertThat(sql.validateReadOnlySql("DELETE FROM mate_user")).isNotNull();
        assertThat(sql.validateReadOnlySql("SELECT 1; DROP TABLE mate_user")).isNotNull();
        assertThat(sql.validateReadOnlySql("SELECT 1 -- comment")).isNotNull();
        assertThat(sql.validateReadOnlySql("SELECT 1 INTO OUTFILE '/tmp/x'")).isNotNull();
    }

    @Test
    void oauthPopupHtmlUsesSameOriginAndEscapesPayload() {
        DefaultListableBeanFactory bf = new DefaultListableBeanFactory();
        ConnectorOAuthService oauth = new ConnectorOAuthService(
                mock(ConnectorCommandService.class),
                mock(vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository.class),
                new ConnectorCatalogDomainService(), policy, null,
                bf.getBeanProvider(org.redisson.api.RedissonClient.class), mapper);
        String html = oauth.buildCallbackPopupHtml(true, "c_1", "<script>alert(1)</script>");
        assertThat(html).contains("window.location.origin")
                .doesNotContain("},'*');")
                .doesNotContain("<script>alert(1)</script>")
                .contains("&lt;script&gt;");
    }

    @Test
    void gitRestGatewayRejectsPathTraversalAndDispatcherRedactsProbeDetail() {
        GitRestGatewayAdapter git = new GitRestGatewayAdapter(policy, mapper);
        ConnectorSpec gitSpec = new ConnectorSpec("g1", "0", "gitea", ConnectorMcpMode.GATEWAY,
                ConnectorTransportType.GATEWAY, "https://gitea.example.com", "", List.of(),
                Map.of(), Map.of(), Map.of("token", "t"), "", 5000, 2, "fp-g");
        var trav = git.invoke(gitSpec, "get_repo", Map.of("repo", "../../admin/users"));
        assertThat(trav.success()).isFalse();
        assertThat(trav.errorCode()).isEqualTo("INVALID_REPO");

        ConnectorGatewayAdapter leakyProbe = new ConnectorGatewayAdapter() {
            @Override public java.util.Set<String> supportedKinds() { return java.util.Set.of("leaky"); }
            @Override public List<vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor> listTools(ConnectorSpec spec) { return List.of(); }
            @Override public vip.mate.agent.domain.model.valobj.ConnectorProbeResult probe(ConnectorSpec spec) {
                return new vip.mate.agent.domain.model.valobj.ConnectorProbeResult(
                        spec.connectorId(), false, "ERROR", "failed with key sk-1234567890abcdefghij",
                        12L, 0, List.of(), "AUTH_ERROR", 401, "EXPIRED");
            }
            @Override public vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult invoke(
                    ConnectorSpec spec, String toolName, Map<String, Object> arguments) {
                return null;
            }
        };
        ConnectorGatewayDispatcher dispatcher = new ConnectorGatewayDispatcher(List.of(leakyProbe));
        var probeRes = dispatcher.probe(new ConnectorSpec("l1", "0", "leaky", ConnectorMcpMode.GATEWAY,
                ConnectorTransportType.GATEWAY, "", "", List.of(), Map.of(), Map.of(), Map.of(), "", 5000, 2, "fp-l"));
        assertThat(probeRes.detail()).contains("[REDACTED_API_KEY]").doesNotContain("sk-1234567890abcdefghij");
    }
}
