package vip.mate.agent.domain.model.valobj;

import java.util.Map;

public record BridgeDispatchRequest(
        String requestId,
        String nodeCode,
        String taskId,
        String command,
        Map<String, Object> payload,
        int timeoutSeconds
) {
}
