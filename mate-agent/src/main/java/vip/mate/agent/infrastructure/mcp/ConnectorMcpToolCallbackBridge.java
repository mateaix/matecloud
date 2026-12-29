package vip.mate.agent.infrastructure.mcp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Component;
import vip.mate.agent.domain.adapter.port.ConnectorHealthPort;
import vip.mate.agent.domain.adapter.port.ConnectorMcpClientPort;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;

import java.util.List;
import java.util.Map;

/**
 * Bridges discovered MCP connector tools into Spring AI 2.1 {@link ToolCallback}
 * instances decorated with distributed rate limiting, circuit-breaker gating,
 * and DLP output redaction.
 */
@Component
@RequiredArgsConstructor
public class ConnectorMcpToolCallbackBridge {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ConnectorMcpClientPort mcpClientPort;
    private final ConnectorToolCacheService toolCacheService;
    private final ConnectorRateLimiterService rateLimiter;
    private final ConnectorHealthPort healthPort;
    private final ObjectMapper objectMapper;

    public List<ToolCallback> buildCallbacks(ConnectorSpec spec, int qpsLimit) {
        List<ConnectorToolDescriptor> descriptors = toolCacheService.getTools(spec, false);
        return descriptors.stream()
                .map(desc -> (ToolCallback) new GovernedMcpToolCallback(spec, desc, qpsLimit))
                .toList();
    }

    private final class GovernedMcpToolCallback implements ToolCallback {
        private final ConnectorSpec spec;
        private final ConnectorToolDescriptor descriptor;
        private final int qpsLimit;
        private final ToolDefinition definition;

        GovernedMcpToolCallback(ConnectorSpec spec, ConnectorToolDescriptor descriptor, int qpsLimit) {
            this.spec = spec;
            this.descriptor = descriptor;
            this.qpsLimit = qpsLimit;
            this.definition = DefaultToolDefinition.builder()
                    .name(spec.kind() + "__" + descriptor.name())
                    .description("[" + spec.kind() + " | " + descriptor.riskLevel() + "] " + descriptor.description())
                    .inputSchema(descriptor.inputSchemaJson())
                    .build();
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput) {
            if (!healthPort.isAvailable(spec.tenantId(), spec.connectorId())) {
                long rem = healthPort.cooldownRemainingSec(spec.tenantId(), spec.connectorId());
                return "{\"error\":true,\"code\":\"CIRCUIT_OPEN\",\"message\":\"连接器熔断冷却中（剩余 " + rem + "s）\"}";
            }
            if (!rateLimiter.tryAcquire(spec.tenantId(), spec.connectorId(), qpsLimit)) {
                return "{\"error\":true,\"code\":\"RATE_LIMITED\",\"message\":\"连接器 QPS 达到上限\"}";
            }
            Map<String, Object> args = Map.of();
            if (toolInput != null && !toolInput.isBlank()) {
                try {
                    args = objectMapper.readValue(toolInput, MAP_TYPE);
                } catch (Exception e) {
                    return "{\"error\":true,\"code\":\"INVALID_ARGS\",\"message\":\"工具参数必须为合法 JSON 对象\"}";
                }
            }
            ConnectorToolInvokeResult result = mcpClientPort.invokeTool(spec, descriptor.name(), args);
            return result.output();
        }
    }
}
