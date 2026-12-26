package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;

import java.util.List;
import java.util.Optional;

public interface IBrowserSessionRepository {
    Optional<BrowserSessionAggregate> findById(String id);
    List<BrowserSessionAggregate> findByTenant(String tenantId);
    void save(BrowserSessionAggregate session);
    void update(BrowserSessionAggregate session);
    void deleteById(String id);

    List<BrowserActionEntity> findActions(String sessionId);
    int nextSeqNo(String sessionId);
    void saveAction(BrowserActionEntity action);
}
