package vip.mate.agent.trigger.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorRuntimeService;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.types.enums.ConnectorVisibility;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exposes MateCloud platform status, connector directory, and strictly read-only (L0)
 * connector tool invocation as a bidirectional MCP Server for external coding agents.
 */
@Component
@RequiredArgsConstructor
public class MateAgentMcpServerTools {

    private final ConnectorCommandService connectorService;
    private final ConnectorRuntimeService runtimeService;
    private final ObjectMapper objectMapper;

    @McpTool(name = "mate_platform_status", description = "Query MateCloud Agent MCP platform health summary and preset count.")
    @Tool(name = "mate_platform_status", description = "Query MateCloud Agent MCP platform health summary and preset count.")
    public String platformStatus() {
        int catalogSize = connectorService.listCatalog().size();
        int healthCount = runtimeService.healthSnapshot().size();
        return toJson(Map.of(
                "service", "mate-agent",
                "status", "UP",
                "catalogPresets", catalogSize,
                "trackedConnectors", healthCount
        ));
    }

    @McpTool(name = "mate_list_connectors", description = "List enabled tenant-shared connectors and their cached MCP tool counts.")
    @Tool(name = "mate_list_connectors", description = "List enabled tenant-shared connectors and their cached MCP tool counts.")
    public String listConnectors() {
        List<Map<String, Object>> items = connectorService.listAccessibleAggregates().stream()
                .filter(c -> c.isEnabled() && c.getVisibility() == ConnectorVisibility.ALL)
                .map(c -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", c.getId());
                    m.put("name", c.getDisplayName() != null ? c.getDisplayName() : c.getName());
                    m.put("kind", c.getKind());
                    m.put("transport", c.getTransportType() == null ? "" : c.getTransportType().name());
                    m.put("toolCount", c.getCachedToolCount() == null ? 0 : c.getCachedToolCount());
                    return m;
                }).toList();
        return toJson(items);
    }

    @McpTool(name = "mate_invoke_connector_readonly", description = "Invoke a read-only (L0) tool on an enabled MateCloud connector.")
    @Tool(name = "mate_invoke_connector_readonly", description = "Invoke a read-only (L0) tool on an enabled MateCloud connector.")
    public String invokeReadOnly(
            @McpToolParam(description = "Connector ID") @ToolParam(description = "Connector ID") String connectorId,
            @McpToolParam(description = "Tool name (must be L0 read-only)") @ToolParam(description = "Tool name (must be L0 read-only)") String toolName,
            @McpToolParam(description = "JSON object arguments") @ToolParam(description = "JSON object arguments") String argumentsJson) {
        ConnectorInstanceAggregate allowed = connectorService.listAccessibleAggregates().stream()
                .filter(c -> c.getId().equals(connectorId)
                        && c.isEnabled()
                        && c.getVisibility() == ConnectorVisibility.ALL)
                .findFirst()
                .orElse(null);
        if (allowed == null) {
            return "{\"error\":true,\"message\":\"Connector not found or not tenant-shared\"}";
        }
        List<ConnectorToolDescriptor> tools = runtimeService.listTools(connectorId, false);
        ConnectorToolDescriptor target = tools.stream()
                .filter(t -> t.name().equals(toolName))
                .findFirst()
                .orElse(null);
        if (target == null) {
            return "{\"error\":true,\"message\":\"Tool not found\"}";
        }
        if (!"L0".equalsIgnoreCase(target.riskLevel())) {
            return "{\"error\":true,\"message\":\"Only L0 read-only tools are exposed via external MCP server\"}";
        }
        Map<String, Object> args = Map.of();
        if (argumentsJson != null && !argumentsJson.isBlank()) {
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> parsed = objectMapper.readValue(argumentsJson, Map.class);
                if (parsed != null) args = parsed;
            } catch (Exception e) {
                return "{\"error\":true,\"message\":\"Invalid JSON arguments\"}";
            }
        }
        var res = runtimeService.invokeTool(connectorId, toolName, args);
        return toJson(res);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }
}
