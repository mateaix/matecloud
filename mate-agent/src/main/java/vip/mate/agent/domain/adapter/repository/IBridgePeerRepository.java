package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.BridgePeerAggregate;

import java.util.List;
import java.util.Optional;

public interface IBridgePeerRepository {
    Optional<BridgePeerAggregate> findById(String id);
    Optional<BridgePeerAggregate> findByTenantAndCode(String tenantId, String peerCode);
    List<BridgePeerAggregate> findByTenant(String tenantId);
    void save(BridgePeerAggregate peer);
    void update(BridgePeerAggregate peer);
    void deleteById(String id);
}
