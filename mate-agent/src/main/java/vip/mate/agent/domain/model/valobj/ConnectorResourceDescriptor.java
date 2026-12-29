package vip.mate.agent.domain.model.valobj;

public record ConnectorResourceDescriptor(
        String uri,
        String name,
        String description,
        String mimeType
) {
    public ConnectorResourceDescriptor {
        name = (name == null || name.isBlank()) ? uri : name;
        description = description == null ? "" : description;
        mimeType = mimeType == null ? "text/plain" : mimeType;
    }
}
