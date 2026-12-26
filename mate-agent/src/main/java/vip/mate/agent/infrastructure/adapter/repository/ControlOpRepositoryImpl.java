package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IControlOpRepository;
import vip.mate.agent.domain.model.aggregate.ControlPlaneOpAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ControlPlaneOpDao;
import vip.mate.agent.infrastructure.dao.po.ControlPlaneOpPO;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class ControlOpRepositoryImpl implements IControlOpRepository {

    private final ControlPlaneOpDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public List<ControlPlaneOpAggregate> findByTenant(String tenantId, int limit) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        int cap = Math.max(1, Math.min(limit, 100));
        return dao.selectList(new LambdaQueryWrapper<ControlPlaneOpPO>()
                        .eq(ControlPlaneOpPO::getTenantId, resolved)
                        .orderByDesc(ControlPlaneOpPO::getCreatedAt)
                        .last("LIMIT " + cap))
                .stream().map(convertor::toControlOpDomain).toList();
    }

    @Override
    public void save(ControlPlaneOpAggregate op) {
        ControlPlaneOpPO po = convertor.toControlOpPO(op);
        dao.insert(po);
        op.setId(po.getId());
    }
}
