package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;

import java.util.List;
import java.util.Optional;

public interface IConnectorInstanceRepository {
    Optional<ConnectorInstanceAggregate> findById(String id);
    List<ConnectorInstanceAggregate> findByTenant(String tenantId);
    void save(ConnectorInstanceAggregate connector);
    void update(ConnectorInstanceAggregate connector);
    void deleteById(String id);
}
