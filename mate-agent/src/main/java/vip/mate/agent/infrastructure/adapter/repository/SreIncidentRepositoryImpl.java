package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ISreIncidentRepository;
import vip.mate.agent.domain.model.aggregate.SreIncidentAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.SreIncidentDao;
import vip.mate.agent.infrastructure.dao.po.SreIncidentPO;
import vip.mate.agent.types.enums.IncidentStatus;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SreIncidentRepositoryImpl implements ISreIncidentRepository {

    private final SreIncidentDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<SreIncidentAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toIncidentDomain);
    }

    @Override
    public Optional<SreIncidentAggregate> findActiveByFingerprint(String tenantId, String fingerprint) {
        SreIncidentPO po = dao.selectOne(new LambdaQueryWrapper<SreIncidentPO>()
                .eq(SreIncidentPO::getTenantId, tenantId == null || tenantId.isBlank() ? "0" : tenantId)
                .eq(SreIncidentPO::getFingerprint, fingerprint)
                .notIn(SreIncidentPO::getStatus, List.of(IncidentStatus.RESOLVED.name(), IncidentStatus.IGNORED.name()))
                .last("LIMIT 1"));
        return Optional.ofNullable(po).map(convertor::toIncidentDomain);
    }

    @Override
    public List<SreIncidentAggregate> findRecent(String tenantId, IncidentStatus status, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        LambdaQueryWrapper<SreIncidentPO> q = new LambdaQueryWrapper<SreIncidentPO>()
                .eq(SreIncidentPO::getTenantId, tenantId == null || tenantId.isBlank() ? "0" : tenantId);
        if (status != null) {
            q.eq(SreIncidentPO::getStatus, status.name());
        }
        q.orderByDesc(SreIncidentPO::getFiredAt).last("LIMIT " + safeLimit);
        return dao.selectList(q).stream().map(convertor::toIncidentDomain).toList();
    }

    @Override
    public void save(SreIncidentAggregate incident) {
        SreIncidentPO po = convertor.toIncidentPO(incident);
        dao.insert(po);
        incident.setId(po.getId());
    }

    @Override
    public void update(SreIncidentAggregate incident) {
        dao.updateById(convertor.toIncidentPO(incident));
    }
}
