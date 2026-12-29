package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate;

import java.util.List;

public interface ISecurityAuditRepository {
    List<SecurityAuditAggregate> findByTenant(String tenantId, int limit);
    List<SecurityAuditAggregate> findByTenantAndResourceType(String tenantId, String resourceType, int limit);
    void save(SecurityAuditAggregate audit);
}
