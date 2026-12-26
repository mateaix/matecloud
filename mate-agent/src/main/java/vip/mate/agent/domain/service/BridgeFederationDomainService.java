package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.BridgeAgentRef;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure Java domain service for Octop-style federated bridge routing
 * ({@code bridge:{peerCode}:{remoteAgentId}}) and HTTP tunnel frame validation.
 */
public class BridgeFederationDomainService {

    public static final String PREFIX = "bridge:";
    private static final Pattern SEGMENT = Pattern.compile("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}$");
    private static final Set<String> ALLOWED_TUNNEL_METHODS = Set.of("GET", "POST", "PUT", "DELETE");

    public boolean isFederatedId(String agentId) {
        return agentId != null && agentId.startsWith(PREFIX);
    }

    public BridgeAgentRef parseFederatedId(String federatedId) {
        if (!isFederatedId(federatedId)) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Federated agent ID must start with 'bridge:'");
        }
        String[] parts = federatedId.split(":", -1);
        if (parts.length != 3 || !SEGMENT.matcher(parts[1]).matches() || !SEGMENT.matcher(parts[2]).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid federated agent ID format, expected bridge:{peerCode}:{remoteAgentId}");
        }
        return new BridgeAgentRef(parts[1], parts[2], federatedId);
    }

    public String formatFederatedId(String peerCode, String remoteAgentId) {
        if (peerCode == null || !SEGMENT.matcher(peerCode).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid peerCode");
        }
        if (remoteAgentId == null || !SEGMENT.matcher(remoteAgentId).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid remoteAgentId");
        }
        return PREFIX + peerCode + ":" + remoteAgentId;
    }

    public void validateTunnelFrame(String method, String path) {
        if (method == null || !ALLOWED_TUNNEL_METHODS.contains(method.toUpperCase())) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Unsupported tunnel HTTP method: " + method);
        }
        if (path == null || !path.startsWith("/api/v1/agent/") || path.contains("..")
                || path.contains("\r") || path.contains("\n") || path.contains("@")) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Tunnel path must stay under /api/v1/agent/ without traversal: " + path);
        }
    }
}
