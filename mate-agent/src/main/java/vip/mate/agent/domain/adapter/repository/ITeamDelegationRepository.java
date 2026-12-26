package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.entity.TeamDelegationEntity;

import java.util.List;

public interface ITeamDelegationRepository {
    List<TeamDelegationEntity> findByTaskId(String taskId);
    void save(TeamDelegationEntity delegation);
    void update(TeamDelegationEntity delegation);
}
