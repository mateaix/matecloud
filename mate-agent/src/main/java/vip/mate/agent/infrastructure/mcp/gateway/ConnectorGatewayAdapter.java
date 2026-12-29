package vip.mate.agent.infrastructure.mcp.gateway;

import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Protocol translation SPI turning non-MCP REST/WebDAV/IMAP/SQL SaaS APIs
 * into standard MCP-compatible tools, probes, and invocations.
 */
public interface ConnectorGatewayAdapter {
    Set<String> supportedKinds();

    List<ConnectorToolDescriptor> listTools(ConnectorSpec spec);

    ConnectorProbeResult probe(ConnectorSpec spec);

    ConnectorToolInvokeResult invoke(ConnectorSpec spec, String toolName, Map<String, Object> arguments);
}
