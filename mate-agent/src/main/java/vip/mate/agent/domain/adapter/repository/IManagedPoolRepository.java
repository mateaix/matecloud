package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;

import java.util.List;
import java.util.Optional;

public interface IManagedPoolRepository {
    Optional<ManagedAgentPoolAggregate> findById(String id);
    List<ManagedAgentPoolAggregate> findVisible(String tenantId);
    void save(ManagedAgentPoolAggregate pool);
    void update(ManagedAgentPoolAggregate pool);
    void deleteById(String id);
}
