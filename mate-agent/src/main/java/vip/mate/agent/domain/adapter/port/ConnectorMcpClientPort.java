package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorPromptDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorPromptResult;
import vip.mate.agent.domain.model.valobj.ConnectorResourceContent;
import vip.mate.agent.domain.model.valobj.ConnectorResourceDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;

import java.util.List;
import java.util.Map;

/**
 * Outbound port for full MCP protocol interactions (Tools, Resources, Prompts)
 * across Streamable HTTP, SSE, STDIO, GATEWAY, and INTERNAL bridges.
 */
public interface ConnectorMcpClientPort {
    ConnectorProbeResult probe(ConnectorSpec spec);

    ConnectorProbeResult probeTransient(ConnectorSpec spec);

    List<ConnectorToolDescriptor> listTools(ConnectorSpec spec);

    ConnectorToolInvokeResult invokeTool(ConnectorSpec spec, String toolName, Map<String, Object> arguments);

    default List<ConnectorResourceDescriptor> listResources(ConnectorSpec spec) {
        return List.of();
    }

    default ConnectorResourceContent readResource(ConnectorSpec spec, String uri) {
        return new ConnectorResourceContent(uri, "text/plain", "当前连接器不支持 Resources 读取", false);
    }

    default List<ConnectorPromptDescriptor> listPrompts(ConnectorSpec spec) {
        return List.of();
    }

    default ConnectorPromptResult getPrompt(ConnectorSpec spec, String promptName, Map<String, Object> arguments) {
        return new ConnectorPromptResult(promptName, "当前连接器不支持 Prompts 模板渲染", false);
    }

    void evictClient(String tenantId, String connectorId);
}
