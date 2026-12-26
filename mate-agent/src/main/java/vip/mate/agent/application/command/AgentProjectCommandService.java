package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentProjectRepository;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ProjectMemberType;
import vip.mate.agent.types.enums.ProjectRole;
import vip.mate.agent.types.enums.ProjectStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AgentProjectCommandService {

    private final IAgentProjectRepository repository;

    public record CreateProjectCommand(String projectCode, String name, String description,
                                       String repoUrl, String defaultBranch, String defaultAgentCode) {}

    public record AddMemberCommand(ProjectMemberType memberType, String memberRef, ProjectRole role) {}

    public record ProjectDetailView(AgentProjectAggregate project, List<ProjectMemberEntity> members) {}

    public List<AgentProjectAggregate> listProjects() {
        return repository.findByTenant(AgentAuthContext.currentTenantId());
    }

    public ProjectDetailView getDetail(String id) {
        AgentProjectAggregate project = mustReadable(id);
        return new ProjectDetailView(project, repository.findMembers(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentProjectAggregate create(CreateProjectCommand cmd) {
        String tenantId = AgentAuthContext.currentTenantId();
        repository.findByTenantAndCode(tenantId, cmd.projectCode()).ifPresent(p -> {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Project code already exists: " + cmd.projectCode());
        });
        String ownerId = AgentAuthContext.currentUserId();
        if (ownerId == null || ownerId.isBlank()) ownerId = "system";
        AgentProjectAggregate agg = AgentProjectAggregate.create(
                SnowflakeUtil.newSnowflakeId(), tenantId, cmd.projectCode(), cmd.name(),
                cmd.description(), cmd.repoUrl(), cmd.defaultBranch(), cmd.defaultAgentCode(), ownerId);
        repository.save(agg);
        repository.saveMember(ProjectMemberEntity.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .projectId(agg.getId())
                .memberType(ProjectMemberType.USER)
                .memberRef(ownerId)
                .role(ProjectRole.OWNER)
                .build());
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentProjectAggregate update(String id, CreateProjectCommand cmd) {
        AgentProjectAggregate agg = mustOwn(id);
        agg.updateMetadata(cmd.name(), cmd.description(), cmd.repoUrl(), cmd.defaultBranch(), cmd.defaultAgentCode());
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentProjectAggregate archive(String id, boolean archived) {
        AgentProjectAggregate agg = mustOwn(id);
        if (archived) agg.archive(); else agg.activate();
        repository.update(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public ProjectMemberEntity addMember(String projectId, AddMemberCommand cmd) {
        mustOwn(projectId);
        if (cmd.memberRef() == null || cmd.memberRef().isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "memberRef is required");
        }
        ProjectMemberType type = cmd.memberType() == null ? ProjectMemberType.USER : cmd.memberType();
        ProjectRole role = cmd.role() == null ? ProjectRole.VIEWER : cmd.role();
        var existing = repository.findMember(projectId, type, cmd.memberRef().trim());
        if (existing.isPresent()) {
            return existing.get();
        }
        ProjectMemberEntity member = ProjectMemberEntity.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .projectId(projectId)
                .memberType(type)
                .memberRef(cmd.memberRef().trim())
                .role(role)
                .build();
        repository.saveMember(member);
        return member;
    }

    @Transactional(rollbackFor = Exception.class)
    public void removeMember(String projectId, String memberId) {
        mustOwn(projectId);
        ProjectMemberEntity target = repository.findMemberById(memberId)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Member not found"));
        if (!projectId.equals(target.getProjectId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        if (target.getRole() == ProjectRole.OWNER) {
            long owners = repository.findMembers(projectId).stream()
                    .filter(m -> m.getRole() == ProjectRole.OWNER).count();
            if (owners <= 1) {
                throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                        "Cannot remove the last project OWNER");
            }
        }
        repository.deleteMemberById(memberId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        AgentProjectAggregate agg = mustOwn(id);
        if (agg.getStatus() != ProjectStatus.ARCHIVED) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Archive the project before deleting it");
        }
        repository.deleteById(id);
    }

    private AgentProjectAggregate mustReadable(String id) {
        AgentProjectAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Project not found"));
        String tenant = AgentAuthContext.currentTenantId();
        if (!tenant.equals(agg.getTenantId()) && !"0".equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }

    private AgentProjectAggregate mustOwn(String id) {
        AgentProjectAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Project not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }
}
