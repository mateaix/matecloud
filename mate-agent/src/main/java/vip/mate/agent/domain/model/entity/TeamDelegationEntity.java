package vip.mate.agent.domain.model.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.AcpBackendType;
import vip.mate.agent.types.enums.DelegationStatus;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;

/**
 * Parallel delegation record for one member inside a team task.
 *
 * <p>Each member owns an isolated {@code memberThreadId} checkpoint
 * ({@code taskId::memberCode}) while sharing the team task's {@code workspaceId}.</p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class TeamDelegationEntity extends BaseEntity {
    private String tenantId;
    private String taskId;
    private String teamAgentId;
    private String memberAgentId;
    private String memberCode;
    private String memberName;
    private String memberThreadId;
    private String workspaceId;
    private AcpBackendType acpBackend;
    private String prompt;
    private DelegationStatus status;
    private String resultSummary;
    private String artifactJson;
    private Long latencyMs;
    private Integer tokenCost;
    private String errorMessage;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}
