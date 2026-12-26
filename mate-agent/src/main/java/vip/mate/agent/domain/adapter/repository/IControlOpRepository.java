package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.ControlPlaneOpAggregate;

import java.util.List;

public interface IControlOpRepository {
    List<ControlPlaneOpAggregate> findByTenant(String tenantId, int limit);
    void save(ControlPlaneOpAggregate op);
}
