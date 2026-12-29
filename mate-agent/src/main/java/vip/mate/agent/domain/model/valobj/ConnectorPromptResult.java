package vip.mate.agent.domain.model.valobj;

public record ConnectorPromptResult(
        String description,
        String content,
        boolean redacted
) {
}
