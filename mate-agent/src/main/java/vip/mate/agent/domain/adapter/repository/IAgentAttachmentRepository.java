package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;

import java.util.List;
import java.util.Optional;

public interface IAgentAttachmentRepository {
    Optional<AgentAttachmentAggregate> findById(String id);
    Optional<AgentAttachmentAggregate> findByTenantAndSha(String tenantId, String sha256Hex);
    List<AgentAttachmentAggregate> findByTenant(String tenantId, String taskId);
    void save(AgentAttachmentAggregate attachment);
    void deleteById(String id);
}
