package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.ITeamDelegationRepository;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.TeamDelegationDao;
import vip.mate.agent.infrastructure.dao.po.TeamDelegationPO;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class TeamDelegationRepositoryImpl implements ITeamDelegationRepository {

    private final TeamDelegationDao dao;
    private final AgentInfraConvertor convertor;

    @Override
    public List<TeamDelegationEntity> findByTaskId(String taskId) {
        return dao.selectList(new LambdaQueryWrapper<TeamDelegationPO>()
                        .eq(TeamDelegationPO::getTaskId, taskId)
                        .orderByAsc(TeamDelegationPO::getCreatedAt))
                .stream()
                .map(convertor::toDelegationDomain)
                .toList();
    }

    @Override
    public void save(TeamDelegationEntity delegation) {
        TeamDelegationPO po = convertor.toDelegationPO(delegation);
        dao.insert(po);
        delegation.setId(po.getId());
    }

    @Override
    public void update(TeamDelegationEntity delegation) {
        dao.updateById(convertor.toDelegationPO(delegation));
    }
}
