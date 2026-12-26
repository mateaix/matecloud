package vip.mate.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketExtension;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import vip.mate.agent.domain.adapter.repository.IEdgeRunnerRepository;
import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;
import vip.mate.agent.domain.model.valobj.BridgeDispatchRequest;
import vip.mate.agent.domain.model.valobj.BridgeDispatchResult;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.infrastructure.bridge.EdgeBridgeWebSocketHandler;
import vip.mate.agent.types.enums.RunnerStatus;
import vip.mate.base.exception.BizException;

import java.net.InetSocketAddress;
import java.net.URI;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EdgeBridgeWebSocketHandlerTest {

    @Test
    void rejectsBadTokenAllowsDispatchAndMarksOfflineOnClose() throws Exception {
        List<EdgeRunnerNodeAggregate> store = new ArrayList<>();
        IEdgeRunnerRepository repo = new IEdgeRunnerRepository() {
            @Override public Optional<EdgeRunnerNodeAggregate> findByNodeCode(String code) {
                return store.stream().filter(n -> code.equals(n.getNodeCode())).findFirst();
            }
            @Override public List<EdgeRunnerNodeAggregate> findVisible(String t) { return store; }
            @Override public void save(EdgeRunnerNodeAggregate n) { store.add(n); }
            @Override public void update(EdgeRunnerNodeAggregate n) {}
        };

        EdgeBridgeWebSocketHandler handler = new EdgeBridgeWebSocketHandler(
                repo, new SandboxCommandPolicyService(), new ObjectMapper(), "bridge-secret-123");

        // Unauthorized connection must be closed with POLICY_VIOLATION.
        FakeWsSession badSession = new FakeWsSession("s-bad", "wrong-token", "node-a");
        handler.afterConnectionEstablished(badSession);
        assertThat(badSession.closedStatus.get().getCode()).isEqualTo(CloseStatus.POLICY_VIOLATION.getCode());
        assertThat(handler.isConnected("node-a")).isFalse();

        // Authorized connection registers runner node online.
        FakeWsSession goodSession = new FakeWsSession("s-ok", "bridge-secret-123", "runner-edge-01");
        handler.afterConnectionEstablished(goodSession);
        assertThat(handler.isConnected("runner-edge-01")).isTrue();
        assertThat(store).hasSize(1);
        assertThat(store.get(0).getStatus()).isEqualTo(RunnerStatus.ONLINE);

        // Unsafe command must be blocked before hitting the tunnel.
        assertThatThrownBy(() -> handler.dispatch(new BridgeDispatchRequest(
                "req-bad", "runner-edge-01", "t1", "rm -rf /", Map.of(), 5)))
                .isInstanceOf(BizException.class);

        // Safe command dispatches and correlates response frame.
        goodSession.onSend = msg -> {
            try {
                handler.handleMessage(goodSession, new TextMessage(
                        "{\"type\":\"result\",\"requestId\":\"req-1\",\"success\":true,\"output\":\"clean\",\"latencyMs\":9}"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };
        BridgeDispatchResult res = CompletableFuture.supplyAsync(() -> handler.dispatch(
                new BridgeDispatchRequest("req-1", "runner-edge-01", "t1", "git status", Map.of(), 5))).join();
        assertThat(res.success()).isTrue();
        assertThat(res.output()).isEqualTo("clean");

        // Close marks runner offline.
        handler.afterConnectionClosed(goodSession, CloseStatus.NORMAL);
        assertThat(handler.isConnected("runner-edge-01")).isFalse();
        assertThat(store.get(0).getStatus()).isEqualTo(RunnerStatus.OFFLINE);
    }

    private static final class FakeWsSession implements WebSocketSession {
        private final String id;
        private final HttpHeaders headers = new HttpHeaders();
        private final URI uri;
        private boolean open = true;
        final AtomicReference<CloseStatus> closedStatus = new AtomicReference<>();
        java.util.function.Consumer<String> onSend = s -> {};

        FakeWsSession(String id, String token, String nodeCode) {
            this.id = id;
            this.headers.add("X-Bridge-Token", token);
            this.headers.add("X-Node-Code", nodeCode);
            this.uri = URI.create("ws://localhost:9070/ws/agent/bridge");
        }

        @Override public String getId() { return id; }
        @Override public URI getUri() { return uri; }
        @Override public HttpHeaders getHandshakeHeaders() { return headers; }
        @Override public Map<String, Object> getAttributes() { return new ConcurrentHashMap<>(); }
        @Override public Principal getPrincipal() { return null; }
        @Override public InetSocketAddress getLocalAddress() { return new InetSocketAddress(9070); }
        @Override public InetSocketAddress getRemoteAddress() { return new InetSocketAddress("10.1.2.3", 54321); }
        @Override public String getAcceptedProtocol() { return null; }
        @Override public void setTextMessageSizeLimit(int limit) {}
        @Override public int getTextMessageSizeLimit() { return 65536; }
        @Override public void setBinaryMessageSizeLimit(int limit) {}
        @Override public int getBinaryMessageSizeLimit() { return 65536; }
        @Override public List<WebSocketExtension> getExtensions() { return List.of(); }
        @Override public void sendMessage(WebSocketMessage<?> message) {
            onSend.accept(String.valueOf(message.getPayload()));
        }
        @Override public boolean isOpen() { return open; }
        @Override public void close() { open = false; }
        @Override public void close(CloseStatus status) { open = false; closedStatus.set(status); }
    }
}
