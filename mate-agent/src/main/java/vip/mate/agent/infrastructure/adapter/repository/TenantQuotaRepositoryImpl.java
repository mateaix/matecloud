package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ITenantQuotaRepository;
import vip.mate.agent.domain.model.aggregate.TenantQuotaAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.TenantQuotaDao;
import vip.mate.agent.infrastructure.dao.po.TenantQuotaPO;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TenantQuotaRepositoryImpl implements ITenantQuotaRepository {

    private final TenantQuotaDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<TenantQuotaAggregate> findByTenantId(String tenantId) {
        TenantQuotaPO po = dao.selectOne(new LambdaQueryWrapper<TenantQuotaPO>()
                .eq(TenantQuotaPO::getTenantId, tenantId == null || tenantId.isBlank() ? "0" : tenantId));
        return Optional.ofNullable(po).map(convertor::toQuotaDomain);
    }

    @Override
    public void save(TenantQuotaAggregate quota) {
        TenantQuotaPO po = convertor.toQuotaPO(quota);
        dao.insert(po);
        quota.setId(po.getId());
    }

    @Override
    public void update(TenantQuotaAggregate quota) {
        dao.updateById(convertor.toQuotaPO(quota));
    }
}
