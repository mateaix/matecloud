package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ConnectorInstanceDao;
import vip.mate.agent.infrastructure.dao.po.ConnectorInstancePO;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ConnectorInstanceRepositoryImpl implements IConnectorInstanceRepository {

    private final ConnectorInstanceDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<ConnectorInstanceAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toConnectorDomain);
    }

    @Override
    public List<ConnectorInstanceAggregate> findByTenant(String tenantId) {
        String resolved = normalizeTenant(tenantId);
        return dao.selectList(new LambdaQueryWrapper<ConnectorInstancePO>()
                        .eq(ConnectorInstancePO::getTenantId, resolved)
                        .orderByDesc(ConnectorInstancePO::getCreatedAt))
                .stream().map(convertor::toConnectorDomain).toList();
    }

    @Override
    public List<ConnectorInstanceAggregate> findByTenantAndKind(String tenantId, String kind) {
        String resolved = normalizeTenant(tenantId);
        return dao.selectList(new LambdaQueryWrapper<ConnectorInstancePO>()
                        .eq(ConnectorInstancePO::getTenantId, resolved)
                        .eq(ConnectorInstancePO::getKind, kind)
                        .orderByDesc(ConnectorInstancePO::getCreatedAt))
                .stream().map(convertor::toConnectorDomain).toList();
    }

    @Override
    public List<ConnectorInstanceAggregate> findByTenantAndIds(String tenantId, Collection<String> ids, String kind) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String resolved = normalizeTenant(tenantId);
        LambdaQueryWrapper<ConnectorInstancePO> q = new LambdaQueryWrapper<ConnectorInstancePO>()
                .eq(ConnectorInstancePO::getTenantId, resolved)
                .in(ConnectorInstancePO::getId, ids);
        if (kind != null && !kind.isBlank()) {
            q.eq(ConnectorInstancePO::getKind, kind);
        }
        return dao.selectList(q.orderByDesc(ConnectorInstancePO::getCreatedAt))
                .stream().map(convertor::toConnectorDomain).toList();
    }

    @Override
    public Optional<ConnectorInstanceAggregate> findCustomByTenantAndName(String tenantId, String name) {
        String resolved = normalizeTenant(tenantId);
        ConnectorInstancePO po = dao.selectOne(new LambdaQueryWrapper<ConnectorInstancePO>()
                .eq(ConnectorInstancePO::getTenantId, resolved)
                .eq(ConnectorInstancePO::getKind, ConnectorInstanceAggregate.CUSTOM_MCP_KIND)
                .eq(ConnectorInstancePO::getName, name)
                .last("LIMIT 1"));
        return Optional.ofNullable(po).map(convertor::toConnectorDomain);
    }

    @Override
    public void save(ConnectorInstanceAggregate connector) {
        ConnectorInstancePO po = convertor.toConnectorPO(connector);
        dao.insert(po);
        connector.setId(po.getId());
    }

    @Override
    public void update(ConnectorInstanceAggregate connector) {
        dao.updateById(convertor.toConnectorPO(connector));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }

    private String normalizeTenant(String tenantId) {
        return tenantId == null || tenantId.isBlank() ? "0" : tenantId;
    }
}
