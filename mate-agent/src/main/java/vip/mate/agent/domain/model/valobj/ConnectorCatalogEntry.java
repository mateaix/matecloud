package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.util.List;

public record ConnectorCatalogEntry(
        String kind,
        String name,
        String nameZh,
        String category,
        ConnectorAuthKind authKind,
        ConnectorMcpMode mcpMode,
        ConnectorTransportType transportType,
        String defaultEndpoint,
        String description,
        String icon,
        String color,
        List<ConnectorCredentialField> credentialFields,
        String quickAuthUrl,
        String guideUrl,
        String authHint,
        boolean supportsQuickAuth,
        List<String> tags
) {
    public ConnectorCatalogEntry {
        credentialFields = credentialFields == null ? List.of() : List.copyOf(credentialFields);
        tags = tags == null ? List.of() : List.copyOf(tags);
        transportType = transportType == null ? ConnectorTransportType.STREAMABLE_HTTP : transportType;
        icon = icon == null || icon.isBlank() ? kind : icon;
        color = color == null || color.isBlank() ? "#2563eb" : color;
        quickAuthUrl = quickAuthUrl == null ? "" : quickAuthUrl;
        guideUrl = guideUrl == null ? "" : guideUrl;
        authHint = authHint == null ? "" : authHint;
    }
}
