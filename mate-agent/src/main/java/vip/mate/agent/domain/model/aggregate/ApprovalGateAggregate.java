package vip.mate.agent.domain.model.aggregate;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;

/**
 * Human-in-the-loop approval gate aggregate for governed tool invocations.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ApprovalGateAggregate extends BaseEntity {

    private String tenantId;
    private String taskId;
    private String stepId;
    private String agentId;
    private String toolName;
    private ToolRiskLevel riskLevel;
    private String title;
    private String summary;
    private String payloadJson;
    private String rollbackPlan;

    @Setter(AccessLevel.NONE)
    private ApprovalStatus status;

    private String decidedBy;
    private String decisionComment;
    private LocalDateTime decidedAt;

    public static ApprovalGateAggregate createPending(String id, String tenantId, String taskId,
                                                      String stepId, String agentId, String toolName,
                                                      ToolRiskLevel riskLevel, String title,
                                                      String summary, String payloadJson,
                                                      String rollbackPlan) {
        return ApprovalGateAggregate.builder()
                .id(id)
                .tenantId(tenantId)
                .taskId(taskId)
                .stepId(stepId)
                .agentId(agentId)
                .toolName(toolName)
                .riskLevel(riskLevel)
                .title(title)
                .summary(summary)
                .payloadJson(payloadJson)
                .rollbackPlan(rollbackPlan)
                .status(ApprovalStatus.PENDING)
                .build();
    }

    public void approve(String decidedBy, String comment, boolean sessionWide) {
        ensurePending();
        if (sessionWide && riskLevel == ToolRiskLevel.L2) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "L2 high-risk tool cannot be granted session-wide approval");
        }
        this.status = sessionWide ? ApprovalStatus.APPROVED_SESSION : ApprovalStatus.APPROVED;
        this.decidedBy = decidedBy;
        this.decisionComment = comment;
        this.decidedAt = LocalDateTime.now();
    }

    public void reject(String decidedBy, String comment) {
        ensurePending();
        this.status = ApprovalStatus.REJECTED;
        this.decidedBy = decidedBy;
        this.decisionComment = comment;
        this.decidedAt = LocalDateTime.now();
    }

    private void ensurePending() {
        if (status != ApprovalStatus.PENDING) {
            throw new BizException(AgentErrorCode.APPROVAL_ALREADY_DECIDED.getCode(),
                    "Approval gate already decided: " + status);
        }
    }
}
