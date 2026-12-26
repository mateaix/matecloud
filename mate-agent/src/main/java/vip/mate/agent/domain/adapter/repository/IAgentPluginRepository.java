package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentPluginAggregate;

import java.util.List;
import java.util.Optional;

public interface IAgentPluginRepository {
    Optional<AgentPluginAggregate> findById(String id);
    Optional<AgentPluginAggregate> findByCode(String pluginCode);
    List<AgentPluginAggregate> findVisible(String tenantId);
    void save(AgentPluginAggregate plugin);
    void update(AgentPluginAggregate plugin);
    void deleteById(String id);
}
