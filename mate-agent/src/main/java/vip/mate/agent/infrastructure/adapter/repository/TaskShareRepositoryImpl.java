package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ITaskShareRepository;
import vip.mate.agent.domain.model.aggregate.TaskShareAggregate;
import vip.mate.agent.infrastructure.dao.TaskShareDao;
import vip.mate.agent.infrastructure.dao.po.TaskSharePO;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TaskShareRepositoryImpl implements ITaskShareRepository {

    private final TaskShareDao dao;

    @Override
    public Optional<TaskShareAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(this::toDomain);
    }

    @Override
    public Optional<TaskShareAggregate> findByToken(String shareToken) {
        return Optional.ofNullable(dao.selectOne(new LambdaQueryWrapper<TaskSharePO>()
                        .eq(TaskSharePO::getShareToken, shareToken)
                        .last("LIMIT 1")))
                .map(this::toDomain);
    }

    @Override
    public List<TaskShareAggregate> findByTenantAndTask(String tenantId, String taskId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<TaskSharePO>()
                        .eq(TaskSharePO::getTenantId, resolved)
                        .eq(TaskSharePO::getTaskId, taskId)
                        .orderByDesc(TaskSharePO::getCreatedAt))
                .stream().map(this::toDomain).toList();
    }

    @Override
    public void save(TaskShareAggregate share) {
        dao.insert(toPO(share));
    }

    @Override
    public void update(TaskShareAggregate share) {
        dao.updateById(toPO(share));
    }

    private TaskShareAggregate toDomain(TaskSharePO po) {
        return TaskShareAggregate.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .taskId(po.getTaskId())
                .shareToken(po.getShareToken())
                .title(po.getTitle())
                .createdBy(po.getCreatedBy())
                .expiresAt(po.getExpiresAt())
                .revoked(po.getRevoked())
                .viewCount(po.getViewCount())
                .createdAt(po.getCreatedAt())
                .build();
    }

    private TaskSharePO toPO(TaskShareAggregate agg) {
        TaskSharePO po = new TaskSharePO();
        po.setId(agg.getId());
        po.setTenantId(agg.getTenantId());
        po.setTaskId(agg.getTaskId());
        po.setShareToken(agg.getShareToken());
        po.setTitle(agg.getTitle());
        po.setCreatedBy(agg.getCreatedBy());
        po.setExpiresAt(agg.getExpiresAt());
        po.setRevoked(agg.getRevoked());
        po.setViewCount(agg.getViewCount());
        po.setCreatedAt(agg.getCreatedAt());
        return po;
    }
}
