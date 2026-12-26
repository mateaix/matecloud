package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.PluginStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentPluginAggregate {
    private String id;
    private String tenantId;
    private String pluginCode;
    private String name;
    private String version;
    private String author;
    private String description;
    private String entryPoint;
    private String permissionsJson;
    private PluginStatus status;
    private Integer builtin;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void enable() {
        this.status = PluginStatus.ENABLED;
    }

    public void disable() {
        this.status = PluginStatus.DISABLED;
    }

    public void upgradeVersion(String newVersion) {
        if (newVersion == null || newVersion.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "version is required");
        }
        this.version = newVersion.trim();
    }

    public boolean isBuiltin() {
        return Integer.valueOf(1).equals(this.builtin);
    }
}
