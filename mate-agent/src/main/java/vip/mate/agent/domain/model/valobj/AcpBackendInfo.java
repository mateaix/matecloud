package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.AcpBackendType;

public record AcpBackendInfo(
        AcpBackendType type,
        String displayName,
        boolean enabled,
        boolean available,
        String command,
        String detail
) {
}
