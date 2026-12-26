package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.ControlOpStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ControlPlaneOpAggregate {
    private String id;
    private String tenantId;
    private String operatorId;
    private String utterance;
    private String intentAction;
    private ToolRiskLevel riskLevel;
    private String paramsJson;
    private ControlOpStatus status;
    private String resultSummary;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
