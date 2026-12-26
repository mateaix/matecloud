package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.HealthStatus;
import vip.mate.agent.types.enums.PoolStatus;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagedAgentPoolAggregate {
    private String id;
    private String tenantId;
    private String poolCode;
    private String agentCode;
    private Integer minReplicas;
    private Integer maxReplicas;
    private Integer currentReplicas;
    private Integer targetQueueDepth;
    private PoolStatus status;
    private HealthStatus healthStatus;
    private LocalDateTime lastScaledAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void pause() { this.status = PoolStatus.PAUSED; }
    public void resume() { this.status = PoolStatus.RUNNING; }
    public void drain() { this.status = PoolStatus.DRAINING; }

    public void applyReplicas(int desired, LocalDateTime now) {
        this.currentReplicas = desired;
        this.lastScaledAt = now;
    }
}
