package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.DistillationStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkillDistillationAggregate {
    private String id;
    private String tenantId;
    private String sourceTaskId;
    private String agentCode;
    private DistillationStatus status;
    private String proposedSkillCode;
    private String proposedTitle;
    private String extractedPattern;
    private Integer confidence;
    private String promotedSkillId;
    private String promotedMemoryId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void markPromoted(String skillId, String memoryId) {
        if (this.status != DistillationStatus.CANDIDATE) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Only CANDIDATE distillation can be promoted");
        }
        this.status = DistillationStatus.PROMOTED;
        this.promotedSkillId = skillId;
        this.promotedMemoryId = memoryId;
    }

    public void dismiss() {
        if (this.status != DistillationStatus.CANDIDATE) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Only CANDIDATE distillation can be dismissed");
        }
        this.status = DistillationStatus.DISMISSED;
    }
}
