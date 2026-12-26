package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.AcpBackendType;

public record AcpDelegateResult(
        AcpBackendType backend,
        String memberThreadId,
        boolean success,
        String summary,
        String rawOutput,
        long latencyMs,
        int tokenCost,
        boolean fallbackUsed,
        String fallbackReason
) {
}
