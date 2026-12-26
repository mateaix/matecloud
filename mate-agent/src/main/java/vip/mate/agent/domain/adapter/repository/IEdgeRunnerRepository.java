package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.EdgeRunnerNodeAggregate;

import java.util.List;
import java.util.Optional;

public interface IEdgeRunnerRepository {
    Optional<EdgeRunnerNodeAggregate> findByNodeCode(String nodeCode);
    List<EdgeRunnerNodeAggregate> findVisible(String tenantId);
    void save(EdgeRunnerNodeAggregate node);
    void update(EdgeRunnerNodeAggregate node);
}
