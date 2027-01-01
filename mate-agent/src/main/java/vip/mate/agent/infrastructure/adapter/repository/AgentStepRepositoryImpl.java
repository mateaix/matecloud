package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentStepDao;
import vip.mate.agent.infrastructure.dao.po.AgentStepPO;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class AgentStepRepositoryImpl implements IAgentStepRepository {

    private final AgentStepDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public List<AgentStepEntity> findByTaskId(String taskId) {
        return dao.selectList(new LambdaQueryWrapper<AgentStepPO>()
                        .eq(AgentStepPO::getTaskId, taskId)
                        .orderByAsc(AgentStepPO::getStepNo)
                        .orderByAsc(AgentStepPO::getCreatedAt))
                .stream().map(convertor::toStepDomain).toList();
    }

    @Override
    public int nextStepNo(String taskId) {
        AgentStepPO last = dao.selectOne(new LambdaQueryWrapper<AgentStepPO>()
                .eq(AgentStepPO::getTaskId, taskId)
                .orderByDesc(AgentStepPO::getStepNo)
                .last("LIMIT 1"));
        return (last == null || last.getStepNo() == null) ? 1 : last.getStepNo() + 1;
    }

    @Override
    public void save(AgentStepEntity step) {
        AgentStepPO po = convertor.toStepPO(step);
        dao.insert(po);
        step.setId(po.getId());
    }

    @Override
    public List<AgentStepEntity> searchByTaskIdsAndKeyword(List<String> taskIds, String keyword, int limit) {
        if (taskIds == null || taskIds.isEmpty() || keyword == null || keyword.isBlank()) {
            return List.of();
        }
        int cap = Math.min(Math.max(limit, 1), 100);
        return dao.selectList(new LambdaQueryWrapper<AgentStepPO>()
                        .in(AgentStepPO::getTaskId, taskIds)
                        .like(AgentStepPO::getContentSummary, keyword.trim())
                        .orderByDesc(AgentStepPO::getCreatedAt)
                        .last("LIMIT " + cap))
                .stream().map(convertor::toStepDomain).toList();
    }
}
