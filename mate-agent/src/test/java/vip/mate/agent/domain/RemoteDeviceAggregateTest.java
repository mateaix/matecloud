package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.RemoteDeviceAggregate;
import vip.mate.agent.types.enums.DevicePlatform;
import vip.mate.agent.types.enums.DeviceStatus;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RemoteDeviceAggregateTest {

    @Test
    void enforcesExclusiveLeaseExpiryTakeoverAndOwnerRelease() {
        RemoteDeviceAggregate d = RemoteDeviceAggregate.builder()
                .id("d1").deviceCode("mac-mini-01").platform(DevicePlatform.MACOS)
                .status(DeviceStatus.ONLINE).build();
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 26, 12, 0);

        d.acquireLease("task-1", 60, t0);
        assertEquals(DeviceStatus.BUSY, d.getStatus());
        assertThrows(BizException.class, () -> d.acquireLease("task-2", 60, t0.plusSeconds(30)));
        assertThrows(BizException.class, () -> d.releaseLease("task-2"));

        // Expired lease can be taken over
        d.acquireLease("task-2", 60, t0.plusSeconds(61));
        assertEquals("task-2", d.getLeasedByTaskId());

        d.releaseLease("task-2");
        assertEquals(DeviceStatus.ONLINE, d.getStatus());
    }
}
