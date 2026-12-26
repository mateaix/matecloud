package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IScheduledTaskRepository;
import vip.mate.agent.domain.model.aggregate.ScheduledAgentTaskAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.ScheduledAgentTaskDao;
import vip.mate.agent.infrastructure.dao.po.ScheduledAgentTaskPO;
import vip.mate.agent.types.enums.ScheduleStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ScheduledTaskRepositoryImpl implements IScheduledTaskRepository {

    private final ScheduledAgentTaskDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<ScheduledAgentTaskAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toScheduleDomain);
    }

    @Override
    public List<ScheduledAgentTaskAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return dao.selectList(new LambdaQueryWrapper<ScheduledAgentTaskPO>()
                        .eq(ScheduledAgentTaskPO::getTenantId, resolved)
                        .orderByDesc(ScheduledAgentTaskPO::getCreatedAt))
                .stream().map(convertor::toScheduleDomain).toList();
    }

    @Override
    public List<ScheduledAgentTaskAggregate> findDueActive(LocalDateTime now) {
        return dao.selectList(new LambdaQueryWrapper<ScheduledAgentTaskPO>()
                        .eq(ScheduledAgentTaskPO::getStatus, ScheduleStatus.ACTIVE.name())
                        .le(ScheduledAgentTaskPO::getNextRunAt, now))
                .stream().map(convertor::toScheduleDomain).toList();
    }

    @Override
    public void save(ScheduledAgentTaskAggregate schedule) {
        ScheduledAgentTaskPO po = convertor.toSchedulePO(schedule);
        dao.insert(po);
        schedule.setId(po.getId());
    }

    @Override
    public void update(ScheduledAgentTaskAggregate schedule) {
        dao.updateById(convertor.toSchedulePO(schedule));
    }

    @Override
    public void deleteById(String id) {
        dao.deleteById(id);
    }
}
