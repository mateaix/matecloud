package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IEdgeRunnerRepository;
import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.EdgeRunnerNodeDao;
import vip.mate.agent.infrastructure.dao.po.EdgeRunnerNodePO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class EdgeRunnerRepositoryImpl implements IEdgeRunnerRepository {

    private final EdgeRunnerNodeDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<EdgeRunnerNodeAggregate> findByNodeCode(String nodeCode) {
        EdgeRunnerNodePO po = dao.selectOne(new LambdaQueryWrapper<EdgeRunnerNodePO>()
                .eq(EdgeRunnerNodePO::getNodeCode, nodeCode));
        return Optional.ofNullable(po).map(convertor::toRunnerDomain);
    }

    @Override
    public List<EdgeRunnerNodeAggregate> findVisible(String tenantId) {
        LambdaQueryWrapper<EdgeRunnerNodePO> q = new LambdaQueryWrapper<>();
        if (tenantId == null || tenantId.isBlank() || "0".equals(tenantId)) {
            q.eq(EdgeRunnerNodePO::getTenantId, "0");
        } else {
            q.in(EdgeRunnerNodePO::getTenantId, List.of("0", tenantId));
        }
        q.orderByDesc(EdgeRunnerNodePO::getLastHeartbeatAt);
        return dao.selectList(q).stream().map(convertor::toRunnerDomain).toList();
    }

    @Override
    public void save(EdgeRunnerNodeAggregate node) {
        EdgeRunnerNodePO po = convertor.toRunnerPO(node);
        dao.insert(po);
        node.setId(po.getId());
    }

    @Override
    public void update(EdgeRunnerNodeAggregate node) {
        dao.updateById(convertor.toRunnerPO(node));
    }
}
