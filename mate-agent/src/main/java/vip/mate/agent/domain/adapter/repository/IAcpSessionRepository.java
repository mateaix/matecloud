package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AcpInboundSessionAggregate;

import java.util.List;
import java.util.Optional;

public interface IAcpSessionRepository {
    Optional<AcpInboundSessionAggregate> findById(String id);
    List<AcpInboundSessionAggregate> findByTenant(String tenantId);
    void save(AcpInboundSessionAggregate session);
    void update(AcpInboundSessionAggregate session);
}
