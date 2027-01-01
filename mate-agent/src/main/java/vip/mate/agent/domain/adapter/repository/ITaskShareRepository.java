package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.TaskShareAggregate;

import java.util.List;
import java.util.Optional;

public interface ITaskShareRepository {
    Optional<TaskShareAggregate> findById(String id);
    Optional<TaskShareAggregate> findByToken(String shareToken);
    List<TaskShareAggregate> findByTenantAndTask(String tenantId, String taskId);
    void save(TaskShareAggregate share);
    void update(TaskShareAggregate share);
}
