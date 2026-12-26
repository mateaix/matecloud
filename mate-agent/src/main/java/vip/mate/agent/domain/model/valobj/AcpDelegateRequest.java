package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.AcpBackendType;

public record AcpDelegateRequest(
        String taskId,
        String memberThreadId,
        String memberCode,
        String memberName,
        AcpBackendType backend,
        String worktreePath,
        String prompt,
        int timeoutSeconds
) {
}
