package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentTaskDao;
import vip.mate.agent.infrastructure.dao.po.AgentTaskPO;
import vip.mate.agent.types.enums.TaskStatus;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentTaskRepositoryImpl implements IAgentTaskRepository {

    private final AgentTaskDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentTaskAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toTaskDomain);
    }

    @Override
    public List<AgentTaskAggregate> findRecent(String tenantId, String ownerId, TaskStatus status, int limit) {
        LambdaQueryWrapper<AgentTaskPO> q = new LambdaQueryWrapper<>();
        if (tenantId != null && !tenantId.isBlank()) {
            q.eq(AgentTaskPO::getTenantId, tenantId);
        }
        if (ownerId != null && !ownerId.isBlank()) {
            q.eq(AgentTaskPO::getOwnerId, ownerId);
        }
        if (status != null) {
            q.eq(AgentTaskPO::getStatus, status.name());
        }
        q.orderByDesc(AgentTaskPO::getCreatedAt);
        Page<AgentTaskPO> page = dao.selectPage(new Page<>(1, Math.min(Math.max(limit, 1), 100)), q);
        return page.getRecords().stream().map(convertor::toTaskDomain).toList();
    }

    @Override
    public void save(AgentTaskAggregate task) {
        AgentTaskPO po = convertor.toTaskPO(task);
        dao.insert(po);
        task.setId(po.getId());
    }

    @Override
    public void update(AgentTaskAggregate task) {
        dao.updateById(convertor.toTaskPO(task));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }

    @Override
    public List<AgentTaskAggregate> searchByKeyword(String tenantId, String keyword, int limit) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        String kw = keyword == null ? "" : keyword.trim();
        int cap = Math.min(Math.max(limit, 1), 50);
        LambdaQueryWrapper<AgentTaskPO> q = new LambdaQueryWrapper<AgentTaskPO>()
                .eq(AgentTaskPO::getTenantId, resolved);
        if (!kw.isBlank()) {
            q.and(w -> w.like(AgentTaskPO::getTitle, kw)
                    .or().like(AgentTaskPO::getGoal, kw)
                    .or().like(AgentTaskPO::getSummary, kw));
        }
        q.orderByDesc(AgentTaskPO::getCreatedAt);
        Page<AgentTaskPO> page = dao.selectPage(new Page<>(1, cap), q);
        return page.getRecords().stream().map(convertor::toTaskDomain).toList();
    }
}
