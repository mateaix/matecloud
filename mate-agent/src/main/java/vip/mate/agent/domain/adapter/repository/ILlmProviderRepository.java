package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.types.enums.LlmPurpose;

import java.util.List;
import java.util.Optional;

public interface ILlmProviderRepository {
    Optional<LlmProviderAggregate> findById(String id);
    Optional<LlmProviderAggregate> findByTenantAndCode(String tenantId, String providerCode);
    List<LlmProviderAggregate> findByTenant(String tenantId, LlmPurpose purpose);
    void save(LlmProviderAggregate provider);
    void update(LlmProviderAggregate provider);
    void deleteById(String id);
}
