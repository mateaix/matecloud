package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcError;
import vip.mate.agent.domain.model.valobj.AcpJsonRpcModels.AcpJsonRpcRequest;

import java.util.Optional;
import java.util.Set;

/**
 * Pure Java JSON-RPC 2.0 validator for the inbound ACP server protocol.
 */
public class AcpProtocolDomainService {

    public static final int INVALID_REQUEST = -32600;
    public static final int METHOD_NOT_FOUND = -32601;
    public static final int INVALID_PARAMS = -32602;

    private static final Set<String> SUPPORTED_METHODS = Set.of(
            "initialize", "session/new", "session/prompt", "session/cancel", "tools/list"
    );

    public Optional<AcpJsonRpcError> validate(AcpJsonRpcRequest req) {
        if (req == null || !"2.0".equals(req.jsonrpc()) || req.method() == null || req.method().isBlank()) {
            return Optional.of(new AcpJsonRpcError(INVALID_REQUEST, "Invalid JSON-RPC 2.0 request"));
        }
        if (!SUPPORTED_METHODS.contains(req.method())) {
            return Optional.of(new AcpJsonRpcError(METHOD_NOT_FOUND, "Method not found: " + req.method()));
        }
        if (("session/prompt".equals(req.method()) || "session/cancel".equals(req.method()))
                && (req.params() == null || !req.params().containsKey("sessionId"))) {
            return Optional.of(new AcpJsonRpcError(INVALID_PARAMS, "sessionId is required"));
        }
        return Optional.empty();
    }
}
