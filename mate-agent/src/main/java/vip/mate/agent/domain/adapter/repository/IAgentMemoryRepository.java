package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.types.enums.MemoryTier;

import java.util.List;
import java.util.Optional;

public interface IAgentMemoryRepository {
    Optional<AgentMemoryAggregate> findById(String id);
    List<AgentMemoryAggregate> findVisible(String tenantId, String agentCode, MemoryTier tier);
    void save(AgentMemoryAggregate memory);
    void update(AgentMemoryAggregate memory);
    void deleteById(String id);
}
