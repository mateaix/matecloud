package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IDeployReleaseRepository;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.DeployReleaseDao;
import vip.mate.agent.infrastructure.dao.po.DeployReleasePO;
import vip.mate.agent.types.enums.ReleaseStatus;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class DeployReleaseRepositoryImpl implements IDeployReleaseRepository {

    private final DeployReleaseDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<DeployReleaseAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toReleaseDomain);
    }

    @Override
    public Optional<DeployReleaseAggregate> findByTaskId(String taskId) {
        DeployReleasePO po = dao.selectOne(new LambdaQueryWrapper<DeployReleasePO>()
                .eq(DeployReleasePO::getTaskId, taskId)
                .orderByDesc(DeployReleasePO::getCreatedAt)
                .last("LIMIT 1"));
        return Optional.ofNullable(po).map(convertor::toReleaseDomain);
    }

    @Override
    public List<DeployReleaseAggregate> findRecent(String tenantId, ReleaseStatus status, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        LambdaQueryWrapper<DeployReleasePO> q = new LambdaQueryWrapper<DeployReleasePO>()
                .eq(DeployReleasePO::getTenantId, tenantId == null || tenantId.isBlank() ? "0" : tenantId);
        if (status != null) {
            q.eq(DeployReleasePO::getStatus, status.name());
        }
        q.orderByDesc(DeployReleasePO::getCreatedAt).last("LIMIT " + safeLimit);
        return dao.selectList(q).stream().map(convertor::toReleaseDomain).toList();
    }

    @Override
    public void save(DeployReleaseAggregate release) {
        DeployReleasePO po = convertor.toReleasePO(release);
        dao.insert(po);
        release.setId(po.getId());
    }

    @Override
    public void update(DeployReleaseAggregate release) {
        dao.updateById(convertor.toReleasePO(release));
    }
}
