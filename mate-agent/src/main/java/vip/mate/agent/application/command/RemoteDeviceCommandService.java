package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IRemoteDeviceRepository;
import vip.mate.agent.domain.model.aggregate.RemoteDeviceAggregate;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.DevicePlatform;
import vip.mate.agent.types.enums.DeviceStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RemoteDeviceCommandService {

    private final IRemoteDeviceRepository repository;

    public record RegisterDeviceCommand(String deviceCode, String displayName, DevicePlatform platform,
                                        String resolution, String capabilitiesJson) {}
    public record LeaseCommand(String taskId, int ttlSeconds) {}

    public List<RemoteDeviceAggregate> list() {
        return repository.findByTenant(AgentAuthContext.currentTenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public RemoteDeviceAggregate register(RegisterDeviceCommand cmd) {
        if (cmd.deviceCode() == null || !cmd.deviceCode().matches("^[a-z0-9][a-z0-9_-]{1,62}$")) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid deviceCode");
        }
        RemoteDeviceAggregate agg = RemoteDeviceAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .deviceCode(cmd.deviceCode())
                .displayName(cmd.displayName() == null || cmd.displayName().isBlank() ? cmd.deviceCode() : cmd.displayName().trim())
                .platform(cmd.platform() == null ? DevicePlatform.HEADLESS : cmd.platform())
                .resolution(cmd.resolution() == null || cmd.resolution().isBlank() ? "1920x1080" : cmd.resolution())
                .status(DeviceStatus.ONLINE)
                .lastHeartbeatAt(LocalDateTime.now())
                .capabilitiesJson(cmd.capabilitiesJson() == null || cmd.capabilitiesJson().isBlank() ? "[]" : cmd.capabilitiesJson())
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public RemoteDeviceAggregate heartbeat(String id, String screenshotRef) {
        RemoteDeviceAggregate agg = mustOwn(id);
        agg.heartbeat(LocalDateTime.now(), screenshotRef);
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public RemoteDeviceAggregate lease(String id, LeaseCommand cmd) {
        RemoteDeviceAggregate agg = mustOwn(id);
        agg.acquireLease(cmd.taskId(), cmd.ttlSeconds() <= 0 ? 300 : cmd.ttlSeconds(), LocalDateTime.now());
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public RemoteDeviceAggregate release(String id, String taskId) {
        RemoteDeviceAggregate agg = mustOwn(id);
        agg.releaseLease(taskId);
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        mustOwn(id);
        repository.deleteById(id);
    }

    private RemoteDeviceAggregate mustOwn(String id) {
        RemoteDeviceAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Device not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
