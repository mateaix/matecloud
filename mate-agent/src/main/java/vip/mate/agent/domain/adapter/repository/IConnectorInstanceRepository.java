package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface IConnectorInstanceRepository {
    Optional<ConnectorInstanceAggregate> findById(String id);

    List<ConnectorInstanceAggregate> findByTenant(String tenantId);

    List<ConnectorInstanceAggregate> findByTenantAndKind(String tenantId, String kind);

    default List<ConnectorInstanceAggregate> findByTenantAndIds(String tenantId, Collection<String> ids, String kind) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<ConnectorInstanceAggregate> base = (kind == null || kind.isBlank())
                ? findByTenant(tenantId)
                : findByTenantAndKind(tenantId, kind);
        return base.stream().filter(c -> ids.contains(c.getId())).toList();
    }

    Optional<ConnectorInstanceAggregate> findCustomByTenantAndName(String tenantId, String name);

    void save(ConnectorInstanceAggregate connector);

    void update(ConnectorInstanceAggregate connector);

    void deleteById(String id);
}
