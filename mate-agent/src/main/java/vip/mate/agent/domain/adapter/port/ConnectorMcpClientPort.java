package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;

import java.util.List;
import java.util.Map;

/**
 * Outbound port for real MCP protocol interactions (Streamable HTTP, SSE, STDIO, and INTERNAL bridge).
 */
public interface ConnectorMcpClientPort {
    ConnectorProbeResult probe(ConnectorSpec spec);

    ConnectorProbeResult probeTransient(ConnectorSpec spec);

    List<ConnectorToolDescriptor> listTools(ConnectorSpec spec);

    ConnectorToolInvokeResult invokeTool(ConnectorSpec spec, String toolName, Map<String, Object> arguments);

    void evictClient(String tenantId, String connectorId);
}
