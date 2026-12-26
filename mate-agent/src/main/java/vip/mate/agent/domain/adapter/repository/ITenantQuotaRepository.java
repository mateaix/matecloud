package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.TenantQuotaAggregate;

import java.util.Optional;

public interface ITenantQuotaRepository {
    Optional<TenantQuotaAggregate> findByTenantId(String tenantId);
    void save(TenantQuotaAggregate quota);
    void update(TenantQuotaAggregate quota);
}
