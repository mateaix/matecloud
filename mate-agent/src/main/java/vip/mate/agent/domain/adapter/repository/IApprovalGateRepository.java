package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.types.enums.ApprovalStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface IApprovalGateRepository {
    Optional<ApprovalGateAggregate> findById(String id);
    List<ApprovalGateAggregate> findByTaskId(String taskId);
    List<ApprovalGateAggregate> findByStatus(String tenantId, ApprovalStatus status);
    Set<String> findSessionApprovedTools(String taskId);
    void save(ApprovalGateAggregate gate);
    void update(ApprovalGateAggregate gate);
}
