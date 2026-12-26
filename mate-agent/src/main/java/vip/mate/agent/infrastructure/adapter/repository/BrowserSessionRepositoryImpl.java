package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IBrowserSessionRepository;
import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.BrowserActionDao;
import vip.mate.agent.infrastructure.dao.BrowserSessionDao;
import vip.mate.agent.infrastructure.dao.po.BrowserActionPO;
import vip.mate.agent.infrastructure.dao.po.BrowserSessionPO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class BrowserSessionRepositoryImpl implements IBrowserSessionRepository {

    private final BrowserSessionDao sessionDao;
    private final BrowserActionDao actionDao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<BrowserSessionAggregate> findById(String id) {
        return Optional.ofNullable(sessionDao.selectById(id)).map(convertor::toBrowserSessionDomain);
    }

    @Override
    public List<BrowserSessionAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return sessionDao.selectList(new LambdaQueryWrapper<BrowserSessionPO>()
                        .eq(BrowserSessionPO::getTenantId, resolved)
                        .orderByDesc(BrowserSessionPO::getCreatedAt))
                .stream().map(convertor::toBrowserSessionDomain).toList();
    }

    @Override
    public void save(BrowserSessionAggregate session) {
        BrowserSessionPO po = convertor.toBrowserSessionPO(session);
        sessionDao.insert(po);
        session.setId(po.getId());
    }

    @Override
    public void update(BrowserSessionAggregate session) {
        sessionDao.updateById(convertor.toBrowserSessionPO(session));
    }

    @Override
    public void deleteById(String id) {
        sessionDao.deleteById(id);
    }

    @Override
    public List<BrowserActionEntity> findActions(String sessionId) {
        return actionDao.selectList(new LambdaQueryWrapper<BrowserActionPO>()
                        .eq(BrowserActionPO::getSessionId, sessionId)
                        .orderByAsc(BrowserActionPO::getSeqNo))
                .stream().map(convertor::toBrowserActionDomain).toList();
    }

    @Override
    public int nextSeqNo(String sessionId) {
        List<BrowserActionPO> last = actionDao.selectList(new LambdaQueryWrapper<BrowserActionPO>()
                .eq(BrowserActionPO::getSessionId, sessionId)
                .orderByDesc(BrowserActionPO::getSeqNo)
                .last("LIMIT 1"));
        return last.isEmpty() ? 1 : last.get(0).getSeqNo() + 1;
    }

    @Override
    public void saveAction(BrowserActionEntity action) {
        BrowserActionPO po = convertor.toBrowserActionPO(action);
        actionDao.insert(po);
        action.setId(po.getId());
    }
}
