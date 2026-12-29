package vip.mate.agent.infrastructure.mcp;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import vip.mate.agent.application.command.SecurityAuditCommandService;
import vip.mate.agent.application.command.SecurityAuditCommandService.RecordAuditCommand;
import vip.mate.agent.types.enums.AuditSeverity;

import java.util.concurrent.TimeUnit;

/**
 * Records Prometheus/Micrometer telemetry and DLP-redacted security audit trails
 * for every MCP connector invocation.
 */
@Slf4j
@Service
public class ConnectorObservabilityService {

    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final ObjectProvider<SecurityAuditCommandService> auditServiceProvider;

    public ConnectorObservabilityService(ObjectProvider<MeterRegistry> meterRegistryProvider,
                                         ObjectProvider<SecurityAuditCommandService> auditServiceProvider,
                                         ObjectProvider<McpClientPoolManager> poolManagerProvider) {
        this.meterRegistryProvider = meterRegistryProvider;
        this.auditServiceProvider = auditServiceProvider;
        MeterRegistry registry = meterRegistryProvider == null ? null : meterRegistryProvider.getIfAvailable();
        McpClientPoolManager pool = poolManagerProvider == null ? null : poolManagerProvider.getIfAvailable();
        if (registry != null && pool != null) {
            Gauge.builder("mate_agent_mcp_pool_active", pool, McpClientPoolManager::activePoolSize)
                    .description("Active pooled MCP client sessions")
                    .register(registry);
        }
    }

    public void recordInvocation(String connectorId, String kind, String toolName,
                                 boolean success, boolean redacted, long latencyMs, String detail) {
        MeterRegistry registry = meterRegistryProvider == null ? null : meterRegistryProvider.getIfAvailable();
        String status = success ? "ok" : "error";
        if (registry != null) {
            try {
                Counter.builder("mate_agent_mcp_calls_total")
                        .tag("kind", safe(kind))
                        .tag("tool", safe(toolName))
                        .tag("status", status)
                        .register(registry)
                        .increment();
                Timer.builder("mate_agent_mcp_latency_seconds")
                        .tag("kind", safe(kind))
                        .tag("status", status)
                        .register(registry)
                        .record(Math.max(0L, latencyMs), TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                log.debug("[mate-agent-mcp] metric record skipped: {}", e.getMessage());
            }
        }
        SecurityAuditCommandService audit = auditServiceProvider == null ? null : auditServiceProvider.getIfAvailable();
        if (audit != null) {
            try {
                AuditSeverity sev = !success ? AuditSeverity.WARN : (redacted ? AuditSeverity.WARN : AuditSeverity.INFO);
                String payload = "connector=" + safe(connectorId)
                        + " kind=" + safe(kind)
                        + " tool=" + safe(toolName)
                        + " status=" + status
                        + " latencyMs=" + latencyMs
                        + " redacted=" + redacted
                        + " detail=" + truncate(detail, 360);
                audit.recordAudit(new RecordAuditCommand(
                        success ? "MCP_TOOL_INVOKE" : "MCP_TOOL_ERROR",
                        "CONNECTOR",
                        connectorId,
                        sev,
                        payload
                ));
            } catch (Exception e) {
                log.debug("[mate-agent-mcp] audit log skipped: {}", e.getMessage());
            }
        }
    }

    private String safe(String s) {
        return (s == null || s.isBlank()) ? "unknown" : s;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
