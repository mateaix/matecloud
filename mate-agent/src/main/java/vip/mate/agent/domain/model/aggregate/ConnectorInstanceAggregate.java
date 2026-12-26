package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ConnectorInstanceAggregate extends BaseEntity {
    private String tenantId;
    private String kind;
    private String name;
    private String category;
    private ConnectorAuthKind authKind;
    private ConnectorMcpMode mcpMode;
    private String endpointUrl;
    private String encryptedCredentials;
    private String allowedToolsJson;
    private Integer enabled;
    private String lastProbeStatus;
    private String lastProbeMessage;

    public static ConnectorInstanceAggregate create(String id, String tenantId, String kind, String name,
                                                    String category, ConnectorAuthKind authKind,
                                                    ConnectorMcpMode mcpMode, String endpointUrl,
                                                    String encryptedCredentials, String allowedToolsJson) {
        if (kind == null || kind.isBlank() || name == null || name.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "kind and name are required");
        }
        return ConnectorInstanceAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .kind(kind.trim())
                .name(name.trim())
                .category(category == null || category.isBlank() ? "custom" : category.trim())
                .authKind(authKind == null ? ConnectorAuthKind.API_KEY : authKind)
                .mcpMode(mcpMode == null ? ConnectorMcpMode.REMOTE : mcpMode)
                .endpointUrl(endpointUrl == null ? "" : endpointUrl.trim())
                .encryptedCredentials(encryptedCredentials)
                .allowedToolsJson(allowedToolsJson == null || allowedToolsJson.isBlank() ? "[]" : allowedToolsJson)
                .enabled(1)
                .lastProbeStatus("UNPROBED")
                .build();
    }

    public void toggle(boolean enable) {
        this.enabled = enable ? 1 : 0;
    }

    public void recordProbe(String status, String message) {
        this.lastProbeStatus = status;
        this.lastProbeMessage = message;
    }
}
