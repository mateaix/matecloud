package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorAuthStatus;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;
import java.util.Collection;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ConnectorInstanceAggregate extends BaseEntity {
    public static final String CUSTOM_MCP_KIND = "custom-mcp";

    private String tenantId;
    private String kind;
    private String name;
    private String displayName;
    private String description;
    private String category;
    private ConnectorAuthKind authKind;
    private ConnectorMcpMode mcpMode;
    private ConnectorTransportType transportType;
    private String endpointUrl;
    private String configJson;
    private String encryptedCredentials;
    private String headersEncrypted;
    private String command;
    private String argsJson;
    private String envEncrypted;
    private String oauthJsonEncrypted;
    private String allowedToolsJson;
    private Integer defaultOpen;
    private ConnectorVisibility visibility;
    private String groupIdsJson;
    private String ownerUserId;
    private String avatarIcon;
    private String specFingerprint;
    private Integer cachedToolCount;
    private String cachedToolsJson;
    private ConnectorAuthStatus authStatus;
    private Integer timeoutMs;
    private Integer maxConcurrency;
    private Integer rateLimitQps;
    private Integer enabled;
    private String lastProbeStatus;
    private String lastProbeMessage;
    private LocalDateTime lastProbeAt;

    public static ConnectorInstanceAggregate create(String id, String tenantId, String kind, String name,
                                                    String category, ConnectorAuthKind authKind,
                                                    ConnectorMcpMode mcpMode, String endpointUrl,
                                                    String encryptedCredentials, String allowedToolsJson) {
        return createFull(id, tenantId, null, kind, name, name, "", category,
                authKind, mcpMode, inferTransport(mcpMode), endpointUrl, "{}",
                encryptedCredentials, "", "", "[]", "", "",
                allowedToolsJson, false, ConnectorVisibility.OWNER, "[]", kind,
                "", ConnectorAuthStatus.OK, 15000, 8, 20);
    }

    @SuppressWarnings("java:S107")
    public static ConnectorInstanceAggregate createFull(
            String id, String tenantId, String ownerUserId, String kind, String name,
            String displayName, String description, String category,
            ConnectorAuthKind authKind, ConnectorMcpMode mcpMode, ConnectorTransportType transportType,
            String endpointUrl, String configJson, String encryptedCredentials,
            String headersEncrypted, String command, String argsJson, String envEncrypted,
            String oauthJsonEncrypted, String allowedToolsJson, boolean defaultOpen,
            ConnectorVisibility visibility, String groupIdsJson, String avatarIcon,
            String specFingerprint, ConnectorAuthStatus authStatus,
            Integer timeoutMs, Integer maxConcurrency, Integer rateLimitQps) {
        if (kind == null || kind.isBlank() || name == null || name.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "kind and name are required");
        }
        String trimmedName = name.trim();
        String resolvedDisplay = (displayName == null || displayName.isBlank()) ? trimmedName : displayName.trim();
        ConnectorMcpMode resolvedMode = mcpMode == null ? ConnectorMcpMode.REMOTE : mcpMode;
        ConnectorTransportType resolvedTransport = transportType == null ? inferTransport(resolvedMode) : transportType;
        return ConnectorInstanceAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId.trim())
                .ownerUserId(ownerUserId == null || ownerUserId.isBlank() ? "0" : ownerUserId.trim())
                .kind(kind.trim())
                .name(trimmedName)
                .displayName(resolvedDisplay)
                .description(description == null ? "" : description.trim())
                .category(category == null || category.isBlank() ? "custom" : category.trim())
                .authKind(authKind == null ? ConnectorAuthKind.API_KEY : authKind)
                .mcpMode(resolvedMode)
                .transportType(resolvedTransport)
                .endpointUrl(endpointUrl == null ? "" : endpointUrl.trim())
                .configJson(blankDefault(configJson, "{}"))
                .encryptedCredentials(encryptedCredentials == null ? "" : encryptedCredentials)
                .headersEncrypted(headersEncrypted == null ? "" : headersEncrypted)
                .command(command == null ? "" : command.trim())
                .argsJson(blankDefault(argsJson, "[]"))
                .envEncrypted(envEncrypted == null ? "" : envEncrypted)
                .oauthJsonEncrypted(oauthJsonEncrypted == null ? "" : oauthJsonEncrypted)
                .allowedToolsJson(blankDefault(allowedToolsJson, "[]"))
                .defaultOpen(defaultOpen ? 1 : 0)
                .visibility(visibility == null ? ConnectorVisibility.OWNER : visibility)
                .groupIdsJson(blankDefault(groupIdsJson, "[]"))
                .avatarIcon(avatarIcon == null || avatarIcon.isBlank() ? kind.trim() : avatarIcon.trim())
                .specFingerprint(specFingerprint == null ? "" : specFingerprint)
                .cachedToolCount(0)
                .cachedToolsJson("[]")
                .authStatus(authStatus == null ? ConnectorAuthStatus.OK : authStatus)
                .timeoutMs(clamp(timeoutMs, 15000, 1000, 120000))
                .maxConcurrency(clamp(maxConcurrency, 8, 1, 64))
                .rateLimitQps(clamp(rateLimitQps, 20, 1, 500))
                .enabled(1)
                .lastProbeStatus("UNPROBED")
                .build();
    }

    @SuppressWarnings("java:S107")
    public void updateConfig(String name, String displayName, String description,
                             ConnectorAuthKind authKind, ConnectorMcpMode mcpMode,
                             ConnectorTransportType transportType, String endpointUrl,
                             String configJson, String encryptedCredentials,
                             String headersEncrypted, String command, String argsJson,
                             String envEncrypted, String allowedToolsJson,
                             String avatarIcon, String specFingerprint,
                             Integer timeoutMs, Integer maxConcurrency, Integer rateLimitQps) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
        if (displayName != null && !displayName.isBlank()) {
            this.displayName = displayName.trim();
        }
        if (description != null) {
            this.description = description.trim();
        }
        if (authKind != null) {
            this.authKind = authKind;
        }
        if (mcpMode != null) {
            this.mcpMode = mcpMode;
        }
        if (transportType != null) {
            this.transportType = transportType;
        }
        if (endpointUrl != null) {
            this.endpointUrl = endpointUrl.trim();
        }
        if (configJson != null) {
            this.configJson = blankDefault(configJson, "{}");
        }
        if (encryptedCredentials != null) {
            this.encryptedCredentials = encryptedCredentials;
        }
        if (headersEncrypted != null) {
            this.headersEncrypted = headersEncrypted;
        }
        if (command != null) {
            this.command = command.trim();
        }
        if (argsJson != null) {
            this.argsJson = blankDefault(argsJson, "[]");
        }
        if (envEncrypted != null) {
            this.envEncrypted = envEncrypted;
        }
        if (allowedToolsJson != null) {
            this.allowedToolsJson = blankDefault(allowedToolsJson, "[]");
        }
        if (avatarIcon != null && !avatarIcon.isBlank()) {
            this.avatarIcon = avatarIcon.trim();
        }
        if (specFingerprint != null) {
            this.specFingerprint = specFingerprint;
        }
        if (timeoutMs != null) {
            this.timeoutMs = clamp(timeoutMs, 15000, 1000, 120000);
        }
        if (maxConcurrency != null) {
            this.maxConcurrency = clamp(maxConcurrency, 8, 1, 64);
        }
        if (rateLimitQps != null) {
            this.rateLimitQps = clamp(rateLimitQps, 20, 1, 500);
        }
    }

    public void updateVisibility(ConnectorVisibility visibility, String groupIdsJson) {
        if (visibility != null) {
            this.visibility = visibility;
        }
        if (groupIdsJson != null) {
            this.groupIdsJson = blankDefault(groupIdsJson, "[]");
        }
        if (this.visibility != ConnectorVisibility.GROUPS) {
            this.groupIdsJson = "[]";
        }
    }

    public void updateDefaultOpen(boolean defaultOpen) {
        this.defaultOpen = defaultOpen ? 1 : 0;
    }

    public void toggle(boolean enable) {
        this.enabled = enable ? 1 : 0;
    }

    public void recordProbe(String status, String message) {
        this.lastProbeStatus = status;
        this.lastProbeMessage = message;
        this.lastProbeAt = LocalDateTime.now();
    }

    public void recordProbeSuccess(String status, String message, int toolCount,
                                   String toolsJson, ConnectorAuthStatus authStatus) {
        this.lastProbeStatus = status;
        this.lastProbeMessage = message;
        this.cachedToolCount = Math.max(0, toolCount);
        this.cachedToolsJson = blankDefault(toolsJson, "[]");
        if (authStatus != null) {
            this.authStatus = authStatus;
        }
        this.lastProbeAt = LocalDateTime.now();
    }

    public void recordProbeFailure(String status, String message, ConnectorAuthStatus authStatus) {
        this.lastProbeStatus = status;
        this.lastProbeMessage = message;
        if (authStatus != null) {
            this.authStatus = authStatus;
        }
        this.lastProbeAt = LocalDateTime.now();
    }

    public void updateCachedTools(int toolCount, String toolsJson) {
        this.cachedToolCount = Math.max(0, toolCount);
        this.cachedToolsJson = blankDefault(toolsJson, "[]");
    }

    public void updateOAuthState(String encryptedOAuthJson, ConnectorAuthStatus status, String newFingerprint) {
        this.oauthJsonEncrypted = encryptedOAuthJson == null ? "" : encryptedOAuthJson;
        if (status != null) {
            this.authStatus = status;
        }
        if (newFingerprint != null && !newFingerprint.isBlank()) {
            this.specFingerprint = newFingerprint;
        }
    }

    public boolean isCustomMcp() {
        return CUSTOM_MCP_KIND.equalsIgnoreCase(this.kind);
    }

    public boolean isEnabled() {
        return this.enabled != null && this.enabled == 1;
    }

    public boolean isDefaultOpen() {
        return this.defaultOpen != null && this.defaultOpen == 1;
    }

    public boolean canBeAccessedBy(String userId, Collection<String> userGroupIds, boolean isAdmin) {
        if (isAdmin) {
            return true;
        }
        ConnectorVisibility vis = this.visibility == null ? ConnectorVisibility.OWNER : this.visibility;
        if (vis == ConnectorVisibility.ALL) {
            return true;
        }
        if (this.ownerUserId == null || this.ownerUserId.isBlank() || "0".equals(this.ownerUserId)) {
            // Legacy/shared system-created instances without an explicit owner stay visible within the tenant.
            return true;
        }
        if (userId != null && !userId.isBlank() && this.ownerUserId.equals(userId)) {
            return true;
        }
        if (vis == ConnectorVisibility.GROUPS && userGroupIds != null && !userGroupIds.isEmpty()
                && this.groupIdsJson != null && !this.groupIdsJson.isBlank()) {
            for (String g : userGroupIds) {
                if (g != null && !g.isBlank() && this.groupIdsJson.contains("\"" + g.trim() + "\"")) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean canBeMutatedBy(String userId, boolean isAdmin) {
        if (isAdmin) {
            return true;
        }
        if (this.ownerUserId == null || this.ownerUserId.isBlank() || "0".equals(this.ownerUserId)) {
            return true;
        }
        return userId != null && !userId.isBlank() && this.ownerUserId.equals(userId);
    }

    private static ConnectorTransportType inferTransport(ConnectorMcpMode mode) {
        if (mode == null) {
            return ConnectorTransportType.STREAMABLE_HTTP;
        }
        return switch (mode) {
            case STDIO -> ConnectorTransportType.STDIO;
            case INTERNAL -> ConnectorTransportType.INTERNAL;
            case GATEWAY -> ConnectorTransportType.GATEWAY;
            case REMOTE -> ConnectorTransportType.STREAMABLE_HTTP;
        };
    }

    private static String blankDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private static int clamp(Integer value, int defaultVal, int min, int max) {
        if (value == null || value <= 0) {
            return defaultVal;
        }
        return Math.max(min, Math.min(max, value));
    }
}
