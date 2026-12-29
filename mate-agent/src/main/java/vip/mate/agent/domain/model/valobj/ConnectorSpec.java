package vip.mate.agent.domain.model.valobj;

import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.util.List;
import java.util.Map;

/**
 * Decrypted runtime connection specification passed from application layer to
 * the MCP client pool adapter. Never persist or log this object directly.
 */
public record ConnectorSpec(
        String connectorId,
        String tenantId,
        String kind,
        ConnectorMcpMode mcpMode,
        ConnectorTransportType transportType,
        String endpointUrl,
        String command,
        List<String> args,
        Map<String, String> headers,
        Map<String, String> env,
        Map<String, String> credentials,
        String oauthAccessToken,
        int timeoutMs,
        int maxConcurrency,
        String specFingerprint
) {
    public ConnectorSpec {
        args = args == null ? List.of() : List.copyOf(args);
        headers = headers == null ? Map.of() : Map.copyOf(headers);
        env = env == null ? Map.of() : Map.copyOf(env);
        credentials = credentials == null ? Map.of() : Map.copyOf(credentials);
        oauthAccessToken = oauthAccessToken == null ? "" : oauthAccessToken;
        timeoutMs = timeoutMs <= 0 ? 15000 : Math.min(timeoutMs, 120000);
        maxConcurrency = maxConcurrency <= 0 ? 8 : Math.min(maxConcurrency, 64);
        transportType = transportType == null ? ConnectorTransportType.STREAMABLE_HTTP : transportType;
        mcpMode = mcpMode == null ? ConnectorMcpMode.REMOTE : mcpMode;
        endpointUrl = endpointUrl == null ? "" : endpointUrl.trim();
        command = command == null ? "" : command.trim();
        specFingerprint = specFingerprint == null ? "" : specFingerprint;
    }

    public String poolKey() {
        return (tenantId == null ? "0" : tenantId) + "::" + connectorId + "::" + specFingerprint;
    }
}
