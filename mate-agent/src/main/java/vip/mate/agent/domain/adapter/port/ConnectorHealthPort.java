package vip.mate.agent.domain.adapter.port;

import vip.mate.agent.domain.model.valobj.ConnectorHealthEntry;
import vip.mate.agent.types.enums.ConnectorFailureKind;

import java.util.List;

/**
 * Cluster-shared circuit-breaker and latency telemetry port for connectors.
 */
public interface ConnectorHealthPort {
    boolean isAvailable(String tenantId, String connectorId);

    long cooldownRemainingSec(String tenantId, String connectorId);

    void recordSuccess(String tenantId, String connectorId, String connectorName, String kind, long latencyMs);

    ConnectorFailureKind recordFailure(String tenantId, String connectorId, String connectorName, String kind,
                                       int httpStatus, String errorMessage, long latencyMs);

    List<ConnectorHealthEntry> snapshot(String tenantId);

    void reset(String tenantId, String connectorId);

    void resetAll(String tenantId);
}
