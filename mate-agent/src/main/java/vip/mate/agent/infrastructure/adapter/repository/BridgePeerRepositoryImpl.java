package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IBridgePeerRepository;
import vip.mate.agent.domain.model.aggregate.BridgePeerAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.BridgePeerDao;
import vip.mate.agent.infrastructure.dao.po.BridgePeerPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class BridgePeerRepositoryImpl implements IBridgePeerRepository {

    private final BridgePeerDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<BridgePeerAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toBridgePeerDomain);
    }

    @Override
    public Optional<BridgePeerAggregate> findByTenantAndCode(String tenantId, String peerCode) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<BridgePeerPO>()
                        .eq(BridgePeerPO::getTenantId, resolved)
                        .eq(BridgePeerPO::getPeerCode, peerCode)))
                .map(convertor::toBridgePeerDomain);
    }

    @Override
    public List<BridgePeerAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<BridgePeerPO>()
                        .eq(BridgePeerPO::getTenantId, resolved)
                        .orderByDesc(BridgePeerPO::getCreatedAt))
                .stream().map(convertor::toBridgePeerDomain).toList();
    }

    @Override
    public void save(BridgePeerAggregate peer) {
        BridgePeerPO po = convertor.toBridgePeerPO(peer);
        dao.insert(po);
        peer.setId(po.getId());
    }

    @Override
    public void update(BridgePeerAggregate peer) {
        dao.updateById(convertor.toBridgePeerPO(peer));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
