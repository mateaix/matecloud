package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ToolRiskLevel;

import java.util.Map;

public record ControlPlaneIntent(
        String action,
        ToolRiskLevel riskLevel,
        Map<String, String> params,
        String summary
) {
}
