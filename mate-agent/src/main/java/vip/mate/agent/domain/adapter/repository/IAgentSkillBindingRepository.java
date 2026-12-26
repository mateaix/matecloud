package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;

import java.util.List;
import java.util.Optional;

public interface IAgentSkillBindingRepository {
    Optional<AgentSkillBindingEntity> findBinding(String tenantId, String agentCode, String skillCode);
    List<AgentSkillBindingEntity> findByAgent(String tenantId, String agentCode);
    void save(AgentSkillBindingEntity binding);
    void deleteById(String id);
}
