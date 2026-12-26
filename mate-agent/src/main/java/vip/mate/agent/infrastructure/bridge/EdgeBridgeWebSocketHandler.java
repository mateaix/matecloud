package vip.mate.agent.infrastructure.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import vip.mate.agent.domain.adapter.port.EdgeBridgePort;
import vip.mate.agent.domain.adapter.repository.IEdgeRunnerRepository;
import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;
import vip.mate.agent.domain.model.valobj.BridgeDispatchRequest;
import vip.mate.agent.domain.model.valobj.BridgeDispatchResult;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Reverse WebSocket bridge server allowing private-network
 * {@code mate-agent-runner} nodes to dial out to {@code mate-agent} without
 * exposing inbound runner ports.
 *
 * <p>Authenticates every connection with constant-time shared-token check,
 * validates {@code nodeCode}, enforces {@link SandboxCommandPolicyService}
 * before sending commands down the tunnel, and cleans up pending futures on
 * timeout or disconnect.</p>
 */
@Slf4j
@Component
public class EdgeBridgeWebSocketHandler extends TextWebSocketHandler implements EdgeBridgePort {

    private final IEdgeRunnerRepository runnerRepository;
    private final SandboxCommandPolicyService policyService;
    private final ObjectMapper objectMapper;
    private final byte[] bridgeTokenBytes;

    private record PendingCall(String nodeCode, CompletableFuture<BridgeDispatchResult> future) {}

    private final ConcurrentHashMap<String, WebSocketSession> sessionsByNode = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> nodeBySessionId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PendingCall> pending = new ConcurrentHashMap<>();

    public EdgeBridgeWebSocketHandler(
            IEdgeRunnerRepository runnerRepository,
            SandboxCommandPolicyService policyService,
            ObjectMapper objectMapper,
            @Value("${mate.agent.bridge.token:}") String bridgeToken) {
        this.runnerRepository = runnerRepository;
        this.policyService = policyService;
        this.objectMapper = objectMapper;
        String resolved = (bridgeToken == null || bridgeToken.isBlank())
                ? "dev-only-bridge-token-change-in-prod"
                : bridgeToken.trim();
        this.bridgeTokenBytes = resolved.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractHeaderOrQuery(session, "X-Bridge-Token", "token");
        if (!verifyToken(token)) {
            log.warn("[mate-agent-bridge] rejecting unauthorized WS session {}", session.getId());
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Invalid bridge token"));
            return;
        }
        String nodeCode = extractHeaderOrQuery(session, "X-Node-Code", "nodeCode");
        if (nodeCode != null && !nodeCode.isBlank()) {
            registerSession(session, nodeCode.trim(), null, "[]");
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        JsonNode root = objectMapper.readTree(message.getPayload());
        String type = root.path("type").asText("");
        switch (type) {
            case "hello" -> {
                String nodeCode = root.path("nodeCode").asText("");
                String displayName = root.path("displayName").asText(nodeCode);
                String caps = root.has("capabilities") ? root.get("capabilities").toString() : "[]";
                registerSession(session, nodeCode, displayName, caps);
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(
                        Map.of("type", "welcome", "nodeCode", nodeCode))));
            }
            case "heartbeat" -> {
                String nodeCode = nodeBySessionId.get(session.getId());
                if (nodeCode != null) {
                    int activeTasks = root.path("activeTasks").asInt(0);
                    String remote = session.getRemoteAddress() == null ? null : session.getRemoteAddress().toString();
                    runnerRepository.findByNodeCode(nodeCode).ifPresent(node -> {
                        node.heartbeat(remote, activeTasks);
                        runnerRepository.update(node);
                    });
                }
            }
            case "result" -> {
                String requestId = root.path("requestId").asText("");
                String senderNode = nodeBySessionId.getOrDefault(session.getId(), root.path("nodeCode").asText(""));
                PendingCall call = pending.get(requestId);
                if (call != null && call.nodeCode().equals(senderNode) && pending.remove(requestId, call)) {
                    call.future().complete(new BridgeDispatchResult(
                            requestId, senderNode,
                            root.path("success").asBoolean(false),
                            root.path("output").asText(""),
                            root.path("latencyMs").asLong(0L),
                            root.path("error").isNull() ? null : root.path("error").asText(null)
                    ));
                }
            }
            default -> log.debug("[mate-agent-bridge] ignoring unknown message type: {}", type);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String nodeCode = nodeBySessionId.remove(session.getId());
        if (nodeCode != null) {
            sessionsByNode.remove(nodeCode, session);
            runnerRepository.findByNodeCode(nodeCode).ifPresent(node -> {
                node.markOffline();
                runnerRepository.update(node);
            });
            log.info("[mate-agent-bridge] runner node offline: {} ({})", nodeCode, status);
        }
        // Fail only pending futures belonging to the disconnected nodeCode.
        if (nodeCode != null) {
            pending.forEach((reqId, call) -> {
                if (nodeCode.equals(call.nodeCode()) && pending.remove(reqId, call)) {
                    call.future().complete(new BridgeDispatchResult(reqId, nodeCode, false, "", 0L, "Runner disconnected"));
                }
            });
        }
    }

    @Override
    public boolean isConnected(String nodeCode) {
        WebSocketSession s = sessionsByNode.get(nodeCode);
        return s != null && s.isOpen();
    }

    @Override
    public List<String> connectedNodes() {
        return sessionsByNode.entrySet().stream()
                .filter(e -> e.getValue().isOpen())
                .map(Map.Entry::getKey)
                .toList();
    }

    @Override
    public BridgeDispatchResult dispatch(BridgeDispatchRequest request) {
        EdgeRunnerNodeAggregate.validateNodeCode(request.nodeCode());
        // Always enforce command policy BEFORE forwarding over the reverse tunnel.
        if (request.command() != null && !request.command().isBlank()) {
            var args = policyService.tokenizeAndValidate(request.command());
            policyService.classifyCommand(args);
        }
        WebSocketSession session = sessionsByNode.get(request.nodeCode());
        if (session == null || !session.isOpen()) {
            throw new BizException(AgentErrorCode.RUNNER_OFFLINE.getCode(),
                    "Runner node is offline: " + request.nodeCode());
        }
        long start = System.currentTimeMillis();
        CompletableFuture<BridgeDispatchResult> future = new CompletableFuture<>();
        pending.put(request.requestId(), new PendingCall(request.nodeCode(), future));
        try {
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("type", "dispatch");
            frame.put("requestId", request.requestId());
            frame.put("taskId", request.taskId() == null ? "" : request.taskId());
            frame.put("command", request.command() == null ? "" : request.command());
            frame.put("payload", request.payload() == null ? Map.of() : request.payload());
            synchronized (session) {
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(frame)));
            }
            int timeout = Math.max(5, Math.min(request.timeoutSeconds(), 120));
            return future.get(timeout, TimeUnit.SECONDS);
        } catch (Exception e) {
            return new BridgeDispatchResult(request.requestId(), request.nodeCode(),
                    false, "", System.currentTimeMillis() - start, e.getMessage());
        } finally {
            pending.remove(request.requestId());
        }
    }

    private void registerSession(WebSocketSession session, String nodeCode,
                                 String displayName, String capabilitiesJson) {
        EdgeRunnerNodeAggregate.validateNodeCode(nodeCode);
        String remote = session.getRemoteAddress() == null ? null : session.getRemoteAddress().toString();
        sessionsByNode.put(nodeCode, session);
        nodeBySessionId.put(session.getId(), nodeCode);
        var existing = runnerRepository.findByNodeCode(nodeCode);
        if (existing.isPresent()) {
            EdgeRunnerNodeAggregate node = existing.get();
            node.heartbeat(remote, 0);
            if (capabilitiesJson != null && !capabilitiesJson.isBlank()) {
                node.setCapabilitiesJson(capabilitiesJson);
            }
            runnerRepository.update(node);
        } else {
            EdgeRunnerNodeAggregate node = EdgeRunnerNodeAggregate.register(
                    SnowflakeUtil.newSnowflakeId(), "0", nodeCode, displayName, capabilitiesJson, remote);
            runnerRepository.save(node);
        }
        log.info("[mate-agent-bridge] runner node online: {}", nodeCode);
    }

    private boolean verifyToken(String token) {
        if (token == null || token.isBlank()) return false;
        return MessageDigest.isEqual(bridgeTokenBytes, token.trim().getBytes(StandardCharsets.UTF_8));
    }

    private static String extractHeaderOrQuery(WebSocketSession session, String headerName, String queryKey) {
        String header = session.getHandshakeHeaders().getFirst(headerName);
        if (header != null && !header.isBlank()) {
            return header;
        }
        URI uri = session.getUri();
        if (uri == null || uri.getRawQuery() == null) return null;
        for (String pair : uri.getRawQuery().split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && queryKey.equals(pair.substring(0, eq))) {
                return java.net.URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
