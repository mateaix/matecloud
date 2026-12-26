package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ToolRiskLevel;

public record ToolDescriptor(
        String name,
        String category,
        String description,
        ToolRiskLevel riskLevel,
        String inputSchemaJson,
        boolean requiresRollbackPlan
) {
}
