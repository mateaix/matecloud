package vip.mate.agent.domain.model.valobj;

/**
 * Parsed federated agent identifier: {@code bridge:{peerCode}:{remoteAgentId}}.
 */
public record BridgeAgentRef(String peerCode, String remoteAgentId, String federatedId) {
}
