package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.SreIncidentAggregate;
import vip.mate.agent.types.enums.IncidentStatus;

import java.util.List;
import java.util.Optional;

public interface ISreIncidentRepository {
    Optional<SreIncidentAggregate> findById(String id);
    Optional<SreIncidentAggregate> findActiveByFingerprint(String tenantId, String fingerprint);
    List<SreIncidentAggregate> findRecent(String tenantId, IncidentStatus status, int limit);
    void save(SreIncidentAggregate incident);
    void update(SreIncidentAggregate incident);
}
