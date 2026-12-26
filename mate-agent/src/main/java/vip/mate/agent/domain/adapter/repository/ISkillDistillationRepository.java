package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.SkillDistillationAggregate;
import vip.mate.agent.types.enums.DistillationStatus;

import java.util.List;
import java.util.Optional;

public interface ISkillDistillationRepository {
    Optional<SkillDistillationAggregate> findById(String id);
    List<SkillDistillationAggregate> findByTenant(String tenantId, DistillationStatus status);
    void save(SkillDistillationAggregate aggregate);
    void update(SkillDistillationAggregate aggregate);
}
