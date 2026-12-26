package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.types.enums.AgentKind;

import java.util.List;
import java.util.Optional;

public interface IAgentProfileRepository {
    Optional<AgentProfileAggregate> findById(String id);
    Optional<AgentProfileAggregate> findByCode(String code);
    List<AgentProfileAggregate> findAll(AgentKind kind, Boolean enabledOnly);
    List<AgentProfileAggregate> findVisible(String tenantId, AgentKind kind, Boolean enabledOnly);
    void save(AgentProfileAggregate profile);
    void update(AgentProfileAggregate profile);
    void deleteById(String id);
}
