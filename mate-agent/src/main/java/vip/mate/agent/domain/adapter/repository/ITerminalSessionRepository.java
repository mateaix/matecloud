package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.TerminalSessionAggregate;

import java.util.List;
import java.util.Optional;

public interface ITerminalSessionRepository {
    Optional<TerminalSessionAggregate> findById(String id);
    List<TerminalSessionAggregate> findByTenant(String tenantId);
    void save(TerminalSessionAggregate session);
    void update(TerminalSessionAggregate session);
    void deleteById(String id);
}
