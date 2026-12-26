package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAcpSessionRepository;
import vip.mate.agent.domain.model.aggregate.AcpInboundSessionAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AcpInboundSessionDao;
import vip.mate.agent.infrastructure.dao.po.AcpInboundSessionPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AcpSessionRepositoryImpl implements IAcpSessionRepository {

    private final AcpInboundSessionDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AcpInboundSessionAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toAcpSessionDomain);
    }

    @Override
    public List<AcpInboundSessionAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<AcpInboundSessionPO>()
                        .eq(AcpInboundSessionPO::getTenantId, resolved)
                        .orderByDesc(AcpInboundSessionPO::getCreatedAt))
                .stream().map(convertor::toAcpSessionDomain).toList();
    }

    @Override
    public void save(AcpInboundSessionAggregate session) {
        AcpInboundSessionPO po = convertor.toAcpSessionPO(session);
        dao.insert(po);
        session.setId(po.getId());
    }

    @Override
    public void update(AcpInboundSessionAggregate session) {
        dao.updateById(convertor.toAcpSessionPO(session));
    }
}
