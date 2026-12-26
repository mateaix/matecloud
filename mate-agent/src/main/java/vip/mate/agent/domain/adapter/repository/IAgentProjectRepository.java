package vip.mate.agent.domain.adapter.repository;

import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.types.enums.ProjectMemberType;

import java.util.List;
import java.util.Optional;

public interface IAgentProjectRepository {
    Optional<AgentProjectAggregate> findById(String id);
    Optional<AgentProjectAggregate> findByTenantAndCode(String tenantId, String projectCode);
    List<AgentProjectAggregate> findByTenant(String tenantId);
    void save(AgentProjectAggregate project);
    void update(AgentProjectAggregate project);
    void deleteById(String id);

    List<ProjectMemberEntity> findMembers(String projectId);
    Optional<ProjectMemberEntity> findMember(String projectId, ProjectMemberType type, String memberRef);
    Optional<ProjectMemberEntity> findMemberById(String memberId);
    void saveMember(ProjectMemberEntity member);
    void deleteMemberById(String memberId);
}
