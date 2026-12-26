package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.RemoteDeviceAggregate;

import java.util.List;
import java.util.Optional;

public interface IRemoteDeviceRepository {
    Optional<RemoteDeviceAggregate> findById(String id);
    List<RemoteDeviceAggregate> findByTenant(String tenantId);
    void save(RemoteDeviceAggregate device);
    void update(RemoteDeviceAggregate device);
    void deleteById(String id);
}
