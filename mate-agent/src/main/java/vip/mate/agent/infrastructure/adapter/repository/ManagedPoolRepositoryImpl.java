package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IManagedPoolRepository;
import vip.mate.agent.domain.model.aggregate.ManagedAgentPoolAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ManagedAgentPoolDao;
import vip.mate.agent.infrastructure.dao.po.ManagedAgentPoolPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ManagedPoolRepositoryImpl implements IManagedPoolRepository {

    private final ManagedAgentPoolDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<ManagedAgentPoolAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toPoolDomain);
    }

    @Override
    public List<ManagedAgentPoolAggregate> findVisible(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<ManagedAgentPoolPO>()
                        .and(w -> w.eq(ManagedAgentPoolPO::getTenantId, resolved).or().eq(ManagedAgentPoolPO::getTenantId, "0"))
                        .orderByDesc(ManagedAgentPoolPO::getCreatedAt))
                .stream().map(convertor::toPoolDomain).toList();
    }

    @Override
    public void save(ManagedAgentPoolAggregate pool) {
        ManagedAgentPoolPO po = convertor.toPoolPO(pool);
        dao.insert(po);
        pool.setId(po.getId());
    }

    @Override
    public void update(ManagedAgentPoolAggregate pool) {
        dao.updateById(convertor.toPoolPO(pool));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
