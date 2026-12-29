package vip.mate.agent.domain.model.valobj;

public record ConnectorResourceContent(
        String uri,
        String mimeType,
        String text,
        boolean redacted
) {
}
