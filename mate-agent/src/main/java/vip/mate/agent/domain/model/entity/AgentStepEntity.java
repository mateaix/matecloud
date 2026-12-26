package vip.mate.agent.domain.model.entity;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.base.model.entity.BaseEntity;

/**
 * Single persisted step inside an {@code AgentTaskAggregate} timeline.
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class AgentStepEntity extends BaseEntity {

    private String taskId;
    private Integer stepNo;
    private String speakerAgentId;
    private String speakerName;
    private StepKind kind;
    private String toolName;
    private ToolRiskLevel riskLevel;
    private String inputJson;
    private String contentSummary;
    private String artifactJson;
    private String status;
    private Long latencyMs;
    private Integer tokenCost;
}
