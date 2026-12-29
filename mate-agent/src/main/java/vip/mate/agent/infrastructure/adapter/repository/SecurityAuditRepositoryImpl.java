package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ISecurityAuditRepository;
import vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.SecurityAuditDao;
import vip.mate.agent.infrastructure.dao.po.SecurityAuditPO;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class SecurityAuditRepositoryImpl implements ISecurityAuditRepository {

    private final SecurityAuditDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public List<SecurityAuditAggregate> findByTenant(String tenantId, int limit) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        int cap = Math.max(1, Math.min(limit, 200));
        return dao.selectList(new LambdaQueryWrapper<SecurityAuditPO>()
                        .eq(SecurityAuditPO::getTenantId, resolved)
                        .orderByDesc(SecurityAuditPO::getCreatedAt)
                        .last("LIMIT " + cap))
                .stream().map(convertor::toSecurityAuditDomain).toList();
    }

    @Override
    public List<SecurityAuditAggregate> findByTenantAndResourceType(String tenantId, String resourceType, int limit) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        int cap = Math.max(1, Math.min(limit, 200));
        return dao.selectList(new LambdaQueryWrapper<SecurityAuditPO>()
                        .eq(SecurityAuditPO::getTenantId, resolved)
                        .eq(SecurityAuditPO::getResourceType, resourceType)
                        .orderByDesc(SecurityAuditPO::getCreatedAt)
                        .last("LIMIT " + cap))
                .stream().map(convertor::toSecurityAuditDomain).toList();
    }

    @Override
    public void save(SecurityAuditAggregate audit) {
        SecurityAuditPO po = convertor.toSecurityAuditPO(audit);
        dao.insert(po);
        audit.setId(po.getId());
    }
}
