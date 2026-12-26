package vip.mate.agent.domain.model.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import vip.mate.agent.types.enums.DevicePlatform;
import vip.mate.agent.types.enums.DeviceStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RemoteDeviceAggregate {
    private String id;
    private String tenantId;
    private String deviceCode;
    private String displayName;
    private DevicePlatform platform;
    private String resolution;
    private DeviceStatus status;
    private String leasedByTaskId;
    private LocalDateTime leaseExpiresAt;
    private LocalDateTime lastHeartbeatAt;
    private String lastScreenshotRef;
    private String capabilitiesJson;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public void acquireLease(String taskId, int ttlSeconds, LocalDateTime now) {
        if (taskId == null || taskId.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "taskId is required for lease");
        }
        if (this.status == DeviceStatus.OFFLINE) {
            throw new BizException(AgentErrorCode.RUNNER_OFFLINE.getCode(), "Device is offline: " + deviceCode);
        }
        boolean activeLease = this.leasedByTaskId != null && !this.leasedByTaskId.isBlank()
                && this.leaseExpiresAt != null && this.leaseExpiresAt.isAfter(now);
        if (activeLease && !this.leasedByTaskId.equals(taskId)) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Device already leased by task: " + this.leasedByTaskId);
        }
        int clamped = Math.max(30, Math.min(ttlSeconds, 3600));
        this.leasedByTaskId = taskId;
        this.leaseExpiresAt = now.plusSeconds(clamped);
        this.status = DeviceStatus.BUSY;
    }

    public void releaseLease(String taskId) {
        if (this.leasedByTaskId != null && !this.leasedByTaskId.isBlank()
                && taskId != null && !this.leasedByTaskId.equals(taskId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH.getCode(),
                    "Only lease owner task can release this device");
        }
        this.leasedByTaskId = null;
        this.leaseExpiresAt = null;
        if (this.status == DeviceStatus.BUSY) {
            this.status = DeviceStatus.ONLINE;
        }
    }

    public void heartbeat(LocalDateTime now, String screenshotRef) {
        this.lastHeartbeatAt = now;
        if (screenshotRef != null && !screenshotRef.isBlank()) {
            this.lastScreenshotRef = screenshotRef;
        }
        if (this.status == DeviceStatus.OFFLINE) {
            this.status = DeviceStatus.ONLINE;
        }
    }

    public void markOffline() {
        this.status = DeviceStatus.OFFLINE;
        this.leasedByTaskId = null;
        this.leaseExpiresAt = null;
    }
}
