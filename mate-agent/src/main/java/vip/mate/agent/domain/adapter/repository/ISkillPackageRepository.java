package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.types.enums.ResourceShareScope;

import java.util.List;
import java.util.Optional;

public interface ISkillPackageRepository {
    Optional<SkillPackageAggregate> findById(String id);
    Optional<SkillPackageAggregate> findByCode(String code);
    List<SkillPackageAggregate> findVisible(String tenantId, String category, ResourceShareScope scope);
    void save(SkillPackageAggregate skill);
    void update(SkillPackageAggregate skill);
    void deleteById(String id);
}
