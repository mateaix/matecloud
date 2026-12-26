package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IRemoteDeviceRepository;
import vip.mate.agent.domain.model.aggregate.RemoteDeviceAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.RemoteDeviceDao;
import vip.mate.agent.infrastructure.dao.po.RemoteDevicePO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class RemoteDeviceRepositoryImpl implements IRemoteDeviceRepository {

    private final RemoteDeviceDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<RemoteDeviceAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toDeviceDomain);
    }

    @Override
    public List<RemoteDeviceAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<RemoteDevicePO>()
                        .eq(RemoteDevicePO::getTenantId, resolved)
                        .orderByDesc(RemoteDevicePO::getCreatedAt))
                .stream().map(convertor::toDeviceDomain).toList();
    }

    @Override
    public void save(RemoteDeviceAggregate device) {
        RemoteDevicePO po = convertor.toDevicePO(device);
        dao.insert(po);
        device.setId(po.getId());
    }

    @Override
    public void update(RemoteDeviceAggregate device) {
        dao.updateById(convertor.toDevicePO(device));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
