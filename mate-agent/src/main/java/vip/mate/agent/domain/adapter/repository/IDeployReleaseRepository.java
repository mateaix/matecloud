package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.types.enums.ReleaseStatus;

import java.util.List;
import java.util.Optional;

public interface IDeployReleaseRepository {
    Optional<DeployReleaseAggregate> findById(String id);
    Optional<DeployReleaseAggregate> findByTaskId(String taskId);
    List<DeployReleaseAggregate> findRecent(String tenantId, ReleaseStatus status, int limit);
    void save(DeployReleaseAggregate release);
    void update(DeployReleaseAggregate release);
}
