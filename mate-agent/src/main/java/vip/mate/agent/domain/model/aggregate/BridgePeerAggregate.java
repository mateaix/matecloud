package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.BridgePeerStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BridgePeerAggregate {

    private String id;
    private String tenantId;
    private String peerCode;
    private String displayName;
    private String endpointUrl;
    private BridgePeerStatus status;
    private String encryptedToken;
    private String remoteAgentsJson;
    private LocalDateTime lastProbeAt;
    private String lastError;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static BridgePeerAggregate create(String id, String tenantId, String peerCode,
                                             String displayName, String endpointUrl,
                                             String encryptedToken) {
        if (peerCode == null || !peerCode.matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "peerCode must match ^[a-z0-9][a-z0-9_-]{1,62}$");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "displayName is required");
        }
        if (endpointUrl == null || endpointUrl.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "endpointUrl is required");
        }
        return BridgePeerAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .peerCode(peerCode)
                .displayName(displayName.trim())
                .endpointUrl(endpointUrl.trim())
                .status(encryptedToken != null && !encryptedToken.isBlank()
                        ? BridgePeerStatus.PAIRED : BridgePeerStatus.PENDING)
                .encryptedToken(encryptedToken == null ? "" : encryptedToken)
                .remoteAgentsJson("[]")
                .build();
    }

    public void markPaired(String newEncryptedToken) {
        if (newEncryptedToken == null || newEncryptedToken.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "pairing token is required");
        }
        this.encryptedToken = newEncryptedToken;
        this.status = BridgePeerStatus.PAIRED;
        this.lastError = null;
    }

    public void recordProbeSuccess(String remoteAgentsJson) {
        this.lastProbeAt = LocalDateTime.now();
        this.remoteAgentsJson = (remoteAgentsJson == null || remoteAgentsJson.isBlank()) ? "[]" : remoteAgentsJson;
        this.lastError = null;
        if (this.status == BridgePeerStatus.FAILED) {
            this.status = hasToken() ? BridgePeerStatus.PAIRED : BridgePeerStatus.PENDING;
        }
    }

    public void markConnected() {
        if (!hasToken()) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Peer must be paired with a token before connecting");
        }
        this.status = BridgePeerStatus.CONNECTED;
        this.lastError = null;
    }

    public void markDisconnected() {
        this.status = BridgePeerStatus.DISCONNECTED;
    }

    public void markFailed(String reason) {
        this.lastProbeAt = LocalDateTime.now();
        this.status = BridgePeerStatus.FAILED;
        this.lastError = reason == null ? "Unknown error" : reason.length() > 500 ? reason.substring(0, 500) : reason;
    }

    public boolean hasToken() {
        return encryptedToken != null && !encryptedToken.isBlank();
    }
}
