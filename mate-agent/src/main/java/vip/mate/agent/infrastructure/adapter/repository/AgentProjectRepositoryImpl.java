package vip.mate.agent.infrastructure.adapter.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import vip.mate.agent.domain.adapter.repository.IAgentProjectRepository;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.infrastructure.adapter.repository.convertor.AgentInfraConvertor;
import vip.mate.agent.infrastructure.dao.AgentProjectDao;
import vip.mate.agent.infrastructure.dao.ProjectMemberDao;
import vip.mate.agent.infrastructure.dao.po.AgentProjectPO;
import vip.mate.agent.infrastructure.dao.po.ProjectMemberPO;
import vip.mate.agent.types.enums.ProjectMemberType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AgentProjectRepositoryImpl implements IAgentProjectRepository {

    private final AgentProjectDao projectDao;
    private final ProjectMemberDao memberDao;
    private final AgentInfraConvertor convertor;

    @Override
    public Optional<AgentProjectAggregate> findById(String id) {
        return Optional.ofNullable(projectDao.selectById(id)).map(convertor::toProjectDomain);
    }

    @Override
    public Optional<AgentProjectAggregate> findByTenantAndCode(String tenantId, String projectCode) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return Optional.ofNullable(projectDao.selectOne(new LambdaQueryWrapper<AgentProjectPO>()
                        .eq(AgentProjectPO::getTenantId, resolved)
                        .eq(AgentProjectPO::getProjectCode, projectCode)))
                .map(convertor::toProjectDomain);
    }

    @Override
    public List<AgentProjectAggregate> findByTenant(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return projectDao.selectList(new LambdaQueryWrapper<AgentProjectPO>()
                        .and(w -> w.eq(AgentProjectPO::getTenantId, resolved).or().eq(AgentProjectPO::getTenantId, "0"))
                        .orderByDesc(AgentProjectPO::getCreatedAt))
                .stream().map(convertor::toProjectDomain).toList();
    }

    @Override
    public List<AgentProjectAggregate> findByTenantAndIds(String tenantId, Collection<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return projectDao.selectList(new LambdaQueryWrapper<AgentProjectPO>()
                        .and(w -> w.eq(AgentProjectPO::getTenantId, resolved).or().eq(AgentProjectPO::getTenantId, "0"))
                        .in(AgentProjectPO::getId, ids)
                        .orderByDesc(AgentProjectPO::getCreatedAt))
                .stream().map(convertor::toProjectDomain).toList();
    }

    @Override
    public void save(AgentProjectAggregate project) {
        AgentProjectPO po = convertor.toProjectPO(project);
        projectDao.insert(po);
        project.setId(po.getId());
    }

    @Override
    public void update(AgentProjectAggregate project) {
        projectDao.updateById(convertor.toProjectPO(project));
    }

    @Override
    public void deleteById(String id) {
        projectDao.deleteById(id);
    }

    @Override
    public List<ProjectMemberEntity> findMembers(String projectId) {
        return memberDao.selectList(new LambdaQueryWrapper<ProjectMemberPO>()
                        .eq(ProjectMemberPO::getProjectId, projectId)
                        .orderByAsc(ProjectMemberPO::getCreatedAt))
                .stream().map(convertor::toProjectMemberDomain).toList();
    }

    @Override
    public Optional<ProjectMemberEntity> findMember(String projectId, ProjectMemberType type, String memberRef) {
        return Optional.ofNullable(memberDao.selectOne(new LambdaQueryWrapper<ProjectMemberPO>()
                        .eq(ProjectMemberPO::getProjectId, projectId)
                        .eq(ProjectMemberPO::getMemberType, type.name())
                        .eq(ProjectMemberPO::getMemberRef, memberRef)))
                .map(convertor::toProjectMemberDomain);
    }

    @Override
    public Optional<ProjectMemberEntity> findMemberById(String memberId) {
        return Optional.ofNullable(memberDao.selectById(memberId)).map(convertor::toProjectMemberDomain);
    }

    @Override
    public void saveMember(ProjectMemberEntity member) {
        ProjectMemberPO po = convertor.toProjectMemberPO(member);
        memberDao.insert(po);
        member.setId(po.getId());
    }

    @Override
    public void deleteMemberById(String memberId) {
        memberDao.deleteById(memberId);
    }
}
