package vip.mate.system.authz.infrastructure.cache;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Redisson topic payload for cross-node dual-watermark synchronization (RFC-065 §6.2).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthzRevisionSyncMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    private String origin;
    private String tenantId;
    private String objectType;
    private String objectId;
    private boolean container;
    private long revision;
}
