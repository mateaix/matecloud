package vip.mate.agent.domain.model.valobj;

public record ConnectorToolDescriptor(
        String name,
        String title,
        String description,
        String inputSchemaJson,
        boolean readOnlyHint,
        boolean destructiveHint,
        String riskLevel
) {
    public ConnectorToolDescriptor {
        title = (title == null || title.isBlank()) ? name : title;
        description = description == null ? "" : description;
        inputSchemaJson = (inputSchemaJson == null || inputSchemaJson.isBlank()) ? "{}" : inputSchemaJson;
        riskLevel = (riskLevel == null || riskLevel.isBlank()) ? (destructiveHint ? "L2" : (readOnlyHint ? "L0" : "L1")) : riskLevel;
    }
}
