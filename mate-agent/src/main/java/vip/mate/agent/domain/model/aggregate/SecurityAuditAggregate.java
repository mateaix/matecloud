package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.AuditSeverity;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SecurityAuditAggregate {
    private String id;
    private String tenantId;
    private String actorId;
    private String eventType;
    private String resourceType;
    private String resourceId;
    private AuditSeverity severity;
    private String redactedPayload;
    private Integer dlpHits;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
