package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.types.enums.TaskStatus;

import java.util.List;
import java.util.Optional;

public interface IAgentTaskRepository {
    Optional<AgentTaskAggregate> findById(String id);
    List<AgentTaskAggregate> findRecent(String tenantId, String ownerId, TaskStatus status, int limit);
    void save(AgentTaskAggregate task);
    void update(AgentTaskAggregate task);
    default void deleteById(String id) {}
    default List<AgentTaskAggregate> searchByKeyword(String tenantId, String keyword, int limit) { return List.of(); }
}
