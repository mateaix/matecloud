package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ITerminalSessionRepository;
import vip.mate.agent.domain.model.aggregate.TerminalSessionAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.TerminalSessionDao;
import vip.mate.agent.infrastructure.dao.po.TerminalSessionPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TerminalSessionRepositoryImpl implements ITerminalSessionRepository {

    private final TerminalSessionDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<TerminalSessionAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toTerminalSessionDomain);
    }

    @Override
    public List<TerminalSessionAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<TerminalSessionPO>()
                        .eq(TerminalSessionPO::getTenantId, resolved)
                        .orderByDesc(TerminalSessionPO::getCreatedAt))
                .stream().map(convertor::toTerminalSessionDomain).toList();
    }

    @Override
    public void save(TerminalSessionAggregate session) {
        TerminalSessionPO po = convertor.toTerminalSessionPO(session);
        dao.insert(po);
        session.setId(po.getId());
    }

    @Override
    public void update(TerminalSessionAggregate session) {
        dao.updateById(convertor.toTerminalSessionPO(session));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
