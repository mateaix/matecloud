package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentWorkspaceRepository;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentWorkspaceDao;
import vip.mate.agent.infrastructure.dao.po.AgentWorkspacePO;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentWorkspaceRepositoryImpl implements IAgentWorkspaceRepository {

    private final AgentWorkspaceDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentWorkspaceAggregate> findByTaskId(String taskId) {
        AgentWorkspacePO po = dao.selectOne(new LambdaQueryWrapper<AgentWorkspacePO>()
                .eq(AgentWorkspacePO::getTaskId, taskId));
        return Optional.ofNullable(po).map(convertor::toWorkspaceDomain);
    }

    @Override
    public Optional<AgentWorkspaceAggregate> findById(String id) {
        return Optional.ofNullable(dao.selectById(id)).map(convertor::toWorkspaceDomain);
    }

    @Override
    public void save(AgentWorkspaceAggregate workspace) {
        AgentWorkspacePO po = convertor.toWorkspacePO(workspace);
        dao.insert(po);
        workspace.setId(po.getId());
    }

    @Override
    public void update(AgentWorkspaceAggregate workspace) {
        dao.updateById(convertor.toWorkspacePO(workspace));
    }
}
