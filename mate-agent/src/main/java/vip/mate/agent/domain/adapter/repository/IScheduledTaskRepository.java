package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ScheduledAgentTaskAggregate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface IScheduledTaskRepository {
    Optional<ScheduledAgentTaskAggregate> findById(String id);
    List<ScheduledAgentTaskAggregate> findByTenant(String tenantId);
    List<ScheduledAgentTaskAggregate> findDueActive(LocalDateTime now);
    void save(ScheduledAgentTaskAggregate schedule);
    void update(ScheduledAgentTaskAggregate schedule);
    void deleteById(String id);
}
