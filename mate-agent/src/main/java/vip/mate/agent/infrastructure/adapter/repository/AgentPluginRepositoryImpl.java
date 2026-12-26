package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentPluginRepository;
import vip.mate.agent.domain.model.aggregate.AgentPluginAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentPluginDao;
import vip.mate.agent.infrastructure.dao.po.AgentPluginPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentPluginRepositoryImpl implements IAgentPluginRepository {

    private final AgentPluginDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentPluginAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toPluginDomain);
    }

    @Override
    public Optional<AgentPluginAggregate> findByCode(String pluginCode) {
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<AgentPluginPO>()
                        .eq(AgentPluginPO::getPluginCode, pluginCode)))
                .map(convertor::toPluginDomain);
    }

    @Override
    public List<AgentPluginAggregate> findVisible(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<AgentPluginPO>()
                        .and(w -> w.eq(AgentPluginPO::getTenantId, resolved).or().eq(AgentPluginPO::getTenantId, "0"))
                        .orderByDesc(AgentPluginPO::getBuiltin)
                        .orderByDesc(AgentPluginPO::getCreatedAt))
                .stream().map(convertor::toPluginDomain).toList();
    }

    @Override
    public void save(AgentPluginAggregate plugin) {
        AgentPluginPO po = convertor.toPluginPO(plugin);
        dao.insert(po);
        plugin.setId(po.getId());
    }

    @Override
    public void update(AgentPluginAggregate plugin) {
        dao.updateById(convertor.toPluginPO(plugin));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
