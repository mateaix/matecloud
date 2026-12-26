package vip.mate.agent.domain.model.aggregate;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import vip.mate.agent.types.enums.RunnerStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.base.model.entity.BaseEntity;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class EdgeRunnerNodeAggregate extends BaseEntity {

    public static final Pattern SAFE_NODE_CODE = Pattern.compile("^[a-zA-Z0-9._-]+$");

    private String tenantId;
    private String nodeCode;
    private String displayName;
    private String capabilitiesJson;
    private RunnerStatus status;
    private String remoteAddress;
    private Integer activeTasks;
    private LocalDateTime lastHeartbeatAt;

    public static EdgeRunnerNodeAggregate register(String id, String tenantId, String nodeCode,
                                                   String displayName, String capabilitiesJson,
                                                   String remoteAddress) {
        validateNodeCode(nodeCode);
        return EdgeRunnerNodeAggregate.builder()
                .id(id)
                .tenantId(tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .nodeCode(nodeCode.trim())
                .displayName(displayName == null || displayName.isBlank() ? nodeCode.trim() : displayName.trim())
                .capabilitiesJson(capabilitiesJson == null || capabilitiesJson.isBlank() ? "[]" : capabilitiesJson)
                .status(RunnerStatus.ONLINE)
                .remoteAddress(remoteAddress)
                .activeTasks(0)
                .lastHeartbeatAt(LocalDateTime.now())
                .build();
    }

    public void heartbeat(String remoteAddress, int activeTasks) {
        if (this.status != RunnerStatus.DRAINING) {
            this.status = RunnerStatus.ONLINE;
        }
        if (remoteAddress != null && !remoteAddress.isBlank()) {
            this.remoteAddress = remoteAddress;
        }
        this.activeTasks = Math.max(0, activeTasks);
        this.lastHeartbeatAt = LocalDateTime.now();
    }

    public void markOffline() {
        this.status = RunnerStatus.OFFLINE;
        this.activeTasks = 0;
    }

    public void drain() {
        this.status = RunnerStatus.DRAINING;
    }

    public static void validateNodeCode(String nodeCode) {
        if (nodeCode == null || nodeCode.isBlank() || !SAFE_NODE_CODE.matcher(nodeCode.trim()).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid edge runner nodeCode: " + nodeCode);
        }
    }
}
