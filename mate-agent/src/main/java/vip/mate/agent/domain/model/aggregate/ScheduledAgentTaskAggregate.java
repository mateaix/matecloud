package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.ScheduleStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ScheduledAgentTaskAggregate extends BaseEntity {
    private String tenantId;
    private String name;
    private String agentCode;
    private String cronExpression;
    private String prompt;
    private String deliveryChannel;
    private ScheduleStatus status;
    private LocalDateTime lastRunAt;
    private LocalDateTime nextRunAt;
    private String lastTaskId;
    private String lastRunStatus;
    private Integer runCount;

    public static ScheduledAgentTaskAggregate create(String id, String tenantId, String name,
                                                     String agentCode, String cronExpression,
                                                     String prompt, String deliveryChannel,
                                                     LocalDateTime nextRunAt) {
        if (name == null || name.isBlank() || agentCode == null || agentCode.isBlank()
                || prompt == null || prompt.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "name, agentCode, and prompt are required");
        }
        String ch = (deliveryChannel == null || deliveryChannel.isBlank()) ? "SSE" : deliveryChannel.trim().toUpperCase();
        if (!"NONE".equals(ch) && !"IM".equals(ch) && !"SSE".equals(ch)) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Unsupported deliveryChannel: " + ch);
        }
        return ScheduledAgentTaskAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .name(name.trim())
                .agentCode(agentCode.trim())
                .cronExpression(cronExpression.trim())
                .prompt(prompt.trim())
                .deliveryChannel(ch)
                .status(ScheduleStatus.ACTIVE)
                .nextRunAt(nextRunAt)
                .runCount(0)
                .build();
    }

    public void pause() {
        this.status = ScheduleStatus.PAUSED;
    }

    public void resume(LocalDateTime nextRunAt) {
        this.status = ScheduleStatus.ACTIVE;
        this.nextRunAt = nextRunAt;
    }

    public void recordExecution(String taskId, String runStatus, LocalDateTime nextRunAt) {
        this.lastRunAt = LocalDateTime.now();
        this.lastTaskId = taskId;
        this.lastRunStatus = runStatus;
        this.nextRunAt = nextRunAt;
        this.runCount = (this.runCount == null ? 0 : this.runCount) + 1;
    }
}
