package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vip.mate.agent.domain.adapter.port.ConnectorHealthPort;
import vip.mate.agent.domain.adapter.port.ConnectorMcpClientPort;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorHealthEntry;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorPromptDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorPromptResult;
import vip.mate.agent.domain.model.valobj.ConnectorResourceContent;
import vip.mate.agent.domain.model.valobj.ConnectorResourceDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.infrastructure.mcp.ConnectorObservabilityService;
import vip.mate.agent.infrastructure.mcp.ConnectorRateLimiterService;
import vip.mate.agent.infrastructure.mcp.ConnectorToolCacheService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Map;

/**
 * Runtime facade for live MCP tool discovery, L1/L2 cache hydration,
 * rate-limited & circuit-broken invocation, and cluster health monitoring.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConnectorRuntimeService {

    private final ConnectorCommandService connectorService;
    private final ConnectorToolCacheService toolCacheService;
    private final ConnectorMcpClientPort mcpClientPort;
    private final ConnectorRateLimiterService rateLimiter;
    private final ConnectorHealthPort healthPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ConnectorOAuthService oauthService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ConnectorObservabilityService observabilityService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private SecurityAuditCommandService auditService;

    public List<ConnectorToolDescriptor> listTools(String connectorId, boolean refresh) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        ConnectorSpec spec = connectorService.buildRuntimeSpec(agg);
        List<ConnectorToolDescriptor> tools = toolCacheService.getTools(spec, refresh);
        if (refresh || (agg.getCachedToolCount() == null || agg.getCachedToolCount() != tools.size())) {
            connectorService.persistCachedTools(connectorId, tools);
        }
        return tools;
    }

    public List<ConnectorToolDescriptor> listAllowedTools(ConnectorInstanceAggregate agg) {
        List<ConnectorToolDescriptor> all = listCachedToolsFast(agg);
        List<String> allowlist = connectorService.allowedToolsFor(agg);
        if (allowlist.isEmpty()) {
            return all;
        }
        return all.stream().filter(t -> allowlist.contains(t.name())).toList();
    }

    public boolean isToolAllowed(ConnectorInstanceAggregate agg, String toolName) {
        List<String> allowlist = connectorService.allowedToolsFor(agg);
        return allowlist.isEmpty() || allowlist.contains(toolName);
    }

    public List<ConnectorToolDescriptor> listCachedToolsFast(ConnectorInstanceAggregate agg) {
        ConnectorSpec spec = connectorService.buildRuntimeSpec(agg);
        List<ConnectorToolDescriptor> cached = toolCacheService.getCachedOnly(spec);
        if (!cached.isEmpty()) {
            return cached;
        }
        return List.of();
    }

    public ConnectorProbeResult probeAndSyncCache(String connectorId) {
        ConnectorProbeResult result = connectorService.probe(connectorId);
        if (result.reachable() && !result.tools().isEmpty()) {
            ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
            toolCacheService.put(connectorService.buildRuntimeSpec(agg), result.tools());
        }
        return result;
    }

    public ConnectorToolInvokeResult invokeTool(String connectorId, String toolName, Map<String, Object> arguments) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        if (!agg.isEnabled()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "连接器已停用，无法执行工具");
        }
        if (!isToolAllowed(agg, toolName)) {
            throw new BizException(AgentErrorCode.CONNECTOR_POLICY_DENIED.getCode(),
                    "工具 [" + toolName + "] 未在连接器允许白名单内，已拒绝调用");
        }
        if (!healthPort.isAvailable(agg.getTenantId(), agg.getId())) {
            long rem = healthPort.cooldownRemainingSec(agg.getTenantId(), agg.getId());
            throw new BizException(AgentErrorCode.CONNECTOR_CIRCUIT_OPEN.getCode(),
                    "连接器处于熔断冷却中（剩余 " + rem + "s）");
        }
        int qps = agg.getRateLimitQps() == null ? 20 : agg.getRateLimitQps();
        if (!rateLimiter.tryAcquire(agg.getTenantId(), agg.getId(), qps)) {
            throw new BizException(AgentErrorCode.CONNECTOR_RATE_LIMITED.getCode(),
                    "连接器触发集群 QPS 限流（上限 " + qps + "/s）");
        }
        ConnectorSpec spec = connectorService.buildRuntimeSpec(agg);
        ConnectorToolInvokeResult res = mcpClientPort.invokeTool(spec, toolName, arguments == null ? Map.of() : arguments);
        // Auto-refresh once under single-flight distributed lock when OAuth2 token returns AUTH failure
        if (!res.success() && "AUTH".equals(res.errorCode())
                && agg.getAuthKind() == vip.mate.agent.types.enums.ConnectorAuthKind.OAUTH2
                && oauthService != null) {
            try {
                oauthService.refreshToken(agg.getId());
                ConnectorInstanceAggregate reloaded = connectorService.mustRead(connectorId);
                res = mcpClientPort.invokeTool(connectorService.buildRuntimeSpec(reloaded),
                        toolName, arguments == null ? Map.of() : arguments);
            } catch (Exception e) {
                log.debug("[mate-agent-connector] auto OAuth refresh skipped for {}: {}", connectorId, e.getMessage());
            }
        }
        if (observabilityService != null) {
            observabilityService.recordInvocation(agg.getId(), agg.getKind(), toolName,
                    res.success(), res.redacted(), res.latencyMs(), res.errorCode());
        }
        return res;
    }

    public List<ConnectorResourceDescriptor> listResources(String connectorId) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        return mcpClientPort.listResources(connectorService.buildRuntimeSpec(agg));
    }

    public ConnectorResourceContent readResource(String connectorId, String uri) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        return mcpClientPort.readResource(connectorService.buildRuntimeSpec(agg), uri);
    }

    public List<ConnectorPromptDescriptor> listPrompts(String connectorId) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        return mcpClientPort.listPrompts(connectorService.buildRuntimeSpec(agg));
    }

    public ConnectorPromptResult getPrompt(String connectorId, String promptName, Map<String, Object> arguments) {
        ConnectorInstanceAggregate agg = connectorService.mustRead(connectorId);
        return mcpClientPort.getPrompt(connectorService.buildRuntimeSpec(agg), promptName, arguments);
    }

    public List<vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate> listAuditLogs(int limit) {
        if (auditService == null) {
            return List.of();
        }
        int safeLimit = Math.max(10, Math.min(200, limit));
        return auditService.listAuditLogs(safeLimit).stream()
                .filter(a -> "CONNECTOR".equalsIgnoreCase(a.getResourceType()))
                .toList();
    }

    public List<ConnectorHealthEntry> healthSnapshot() {
        String tenantId = AgentAuthContext.currentTenantId();
        Map<String, ConnectorInstanceAggregate> byId = new java.util.HashMap<>();
        for (ConnectorInstanceAggregate c : connectorService.listAccessibleAggregates()) {
            byId.put(c.getId(), c);
        }
        return healthPort.snapshot(tenantId).stream()
                .map(h -> {
                    ConnectorInstanceAggregate agg = byId.get(h.connectorId());
                    String name = agg != null ? (agg.getDisplayName() != null ? agg.getDisplayName() : agg.getName()) : h.connectorName();
                    return new ConnectorHealthEntry(
                            h.connectorId(), name, h.kind(), h.status(), h.failureKind(),
                            h.consecutiveFailures(), h.lastError(), h.cooldownRemainingSec(),
                            h.totalCalls(), h.errorCalls(), h.p50LatencyMs(), h.p95LatencyMs(),
                            h.lastSuccessEpochMs(), h.lastFailureEpochMs()
                    );
                })
                .toList();
    }

    public void resetHealth(String connectorId) {
        String tenantId = AgentAuthContext.currentTenantId();
        if (connectorId == null || connectorId.isBlank()) {
            healthPort.resetAll(tenantId);
        } else {
            connectorService.mustMutate(connectorId);
            healthPort.reset(tenantId, connectorId);
        }
    }
}
