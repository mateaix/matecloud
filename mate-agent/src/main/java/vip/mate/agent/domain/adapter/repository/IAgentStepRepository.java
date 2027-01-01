package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.entity.AgentStepEntity;

import java.util.List;

public interface IAgentStepRepository {
    List<AgentStepEntity> findByTaskId(String taskId);
    int nextStepNo(String taskId);
    void save(AgentStepEntity step);
    default List<AgentStepEntity> searchByTaskIdsAndKeyword(List<String> taskIds, String keyword, int limit) { return List.of(); }
}
