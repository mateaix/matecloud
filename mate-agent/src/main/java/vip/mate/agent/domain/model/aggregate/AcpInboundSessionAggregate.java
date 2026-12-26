package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.AcpSessionStatus;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AcpInboundSessionAggregate {
    private String id;
    private String tenantId;
    private String clientName;
    private String clientVersion;
    private String agentCode;
    private String linkedTaskId;
    private String protocolVersion;
    private AcpSessionStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void activate(String taskId) {
        this.linkedTaskId = taskId;
        this.status = AcpSessionStatus.ACTIVE;
    }

    public void close() {
        this.status = AcpSessionStatus.CLOSED;
    }
}
