package vip.mate.agent.domain.model.valobj;

/**
 * Provider-agnostic tool schema definition passed to LLM native function calling.
 */
public record LlmToolDefinition(
        String name,
        String description,
        String inputSchemaJson
) {
    public LlmToolDefinition {
        description = description == null ? "" : description;
        inputSchemaJson = (inputSchemaJson == null || inputSchemaJson.isBlank())
                ? "{\"type\":\"object\",\"properties\":{}}"
                : inputSchemaJson;
    }
}
