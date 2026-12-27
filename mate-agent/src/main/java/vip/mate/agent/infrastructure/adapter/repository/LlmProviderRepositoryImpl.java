package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.LlmProviderDao;
import vip.mate.agent.infrastructure.dao.po.LlmProviderPO;
import vip.mate.agent.types.enums.LlmPurpose;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class LlmProviderRepositoryImpl implements ILlmProviderRepository {

    private final LlmProviderDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<LlmProviderAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toLlmProviderDomain);
    }

    @Override
    public Optional<LlmProviderAggregate> findByTenantAndCode(String tenantId, String providerCode) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<LlmProviderPO>()
                        .eq(LlmProviderPO::getTenantId, resolved)
                        .eq(LlmProviderPO::getProviderCode, providerCode)))
                .map(convertor::toLlmProviderDomain);
    }

    @Override
    public List<LlmProviderAggregate> findByTenant(String tenantId, LlmPurpose purpose) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        LambdaQueryWrapper<LlmProviderPO> qw = new LambdaQueryWrapper<LlmProviderPO>()
                .eq(LlmProviderPO::getTenantId, resolved)
                .orderByDesc(LlmProviderPO::getIsActive)
                .orderByAsc(LlmProviderPO::getPriority)
                .orderByDesc(LlmProviderPO::getEnabled)
                .orderByAsc(LlmProviderPO::getProviderCode);
        if (purpose != null) {
            qw.eq(LlmProviderPO::getPurpose, purpose.name());
        }
        return dao.selectList(qw).stream().map(convertor::toLlmProviderDomain).toList();
    }

    @Override
    public void save(LlmProviderAggregate provider) {
        LlmProviderPO po = convertor.toLlmProviderPO(provider);
        dao.insert(po);
        provider.setId(po.getId());
    }

    @Override
    public void update(LlmProviderAggregate provider) {
        dao.updateById(convertor.toLlmProviderPO(provider));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
