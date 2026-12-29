package vip.mate.agent.domain.model.valobj;

import java.util.List;

public record ConnectorProbeResult(
        String id,
        boolean reachable,
        String status,
        String detail,
        long latencyMs,
        int toolCount,
        List<ConnectorToolDescriptor> tools,
        String errorCode,
        int httpStatus,
        String authStatus
) {
    public ConnectorProbeResult {
        tools = tools == null ? List.of() : List.copyOf(tools);
        errorCode = errorCode == null ? "" : errorCode;
        authStatus = (authStatus == null || authStatus.isBlank()) ? "OK" : authStatus;
    }

    public ConnectorProbeResult(String id, boolean reachable, String status, String detail, long latencyMs) {
        this(id, reachable, status, detail, latencyMs, 0, List.of(), "", 0, "OK");
    }
}
