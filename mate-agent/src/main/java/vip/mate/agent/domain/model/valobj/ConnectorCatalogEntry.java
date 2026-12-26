package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;

public record ConnectorCatalogEntry(
        String kind,
        String name,
        String nameZh,
        String category,
        ConnectorAuthKind authKind,
        ConnectorMcpMode mcpMode,
        String defaultEndpoint,
        String description
) {
}
