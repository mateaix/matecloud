package vip.mate.agent.domain.adapter.port;

import java.util.function.Consumer;

/**
 * Cross-node cache and live MCP client eviction broadcaster.
 */
public interface ConnectorClusterSyncPort {
    record ClusterSyncEvent(String originInstanceId, String tenantId, String connectorId, String action, String reason) {}

    void broadcastEvict(String tenantId, String connectorId, String reason);

    void broadcastHealthEvent(String tenantId, String connectorId, String action);

    void registerListener(Consumer<ClusterSyncEvent> listener);
}
