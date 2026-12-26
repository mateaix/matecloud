package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;

import java.util.Optional;

public interface IAgentWorkspaceRepository {
    Optional<AgentWorkspaceAggregate> findByTaskId(String taskId);
    Optional<AgentWorkspaceAggregate> findById(String id);
    void save(AgentWorkspaceAggregate workspace);
    void update(AgentWorkspaceAggregate workspace);
}
