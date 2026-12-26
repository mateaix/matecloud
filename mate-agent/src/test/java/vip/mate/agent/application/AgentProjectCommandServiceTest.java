package vip.mate.agent.application;

import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.AgentProjectCommandService;
import vip.mate.agent.application.command.AgentProjectCommandService.AddMemberCommand;
import vip.mate.agent.application.command.AgentProjectCommandService.CreateProjectCommand;
import vip.mate.agent.domain.adapter.repository.IAgentProjectRepository;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.types.enums.ProjectMemberType;
import vip.mate.agent.types.enums.ProjectRole;
import vip.mate.agent.types.enums.ProjectStatus;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentProjectCommandServiceTest {

    @Test
    void enforcesLifecycleMemberDedupAndLastOwnerProtection() {
        List<AgentProjectAggregate> projects = new ArrayList<>();
        List<ProjectMemberEntity> members = new ArrayList<>();
        IAgentProjectRepository repo = mock(IAgentProjectRepository.class);

        when(repo.findByTenantAndCode(any(), any())).thenReturn(Optional.empty());
        when(repo.findById(any())).thenAnswer(inv -> projects.stream()
                .filter(p -> p.getId().equals(inv.getArgument(0))).findFirst());
        when(repo.findMembers(any())).thenAnswer(inv -> members.stream()
                .filter(m -> m.getProjectId().equals(inv.getArgument(0))).toList());
        when(repo.findMember(any(), any(), any())).thenAnswer(inv -> members.stream()
                .filter(m -> m.getProjectId().equals(inv.getArgument(0))
                        && m.getMemberType() == inv.getArgument(1)
                        && m.getMemberRef().equals(inv.getArgument(2))).findFirst());
        when(repo.findMemberById(any())).thenAnswer(inv -> members.stream()
                .filter(m -> m.getId().equals(inv.getArgument(0))).findFirst());
        org.mockito.Mockito.doAnswer(inv -> { projects.add(inv.getArgument(0)); return null; }).when(repo).save(any());
        org.mockito.Mockito.doAnswer(inv -> { members.add(inv.getArgument(0)); return null; }).when(repo).saveMember(any());

        AgentProjectCommandService svc = new AgentProjectCommandService(repo);
        AgentProjectAggregate p = svc.create(new CreateProjectCommand(
                "proj-alpha", "Alpha", "desc", "https://github.com/a/b", "main", "dev-coder"));
        assertEquals(ProjectStatus.ACTIVE, p.getStatus());
        assertEquals(1, members.size());

        // Cannot delete active project
        assertThrows(BizException.class, () -> svc.delete(p.getId()));
        // Cannot remove last owner
        assertThrows(BizException.class, () -> svc.removeMember(p.getId(), members.get(0).getId()));

        // Idempotent member add
        ProjectMemberEntity m1 = svc.addMember(p.getId(),
                new AddMemberCommand(ProjectMemberType.AGENT, "dev-coder", ProjectRole.MAINTAINER));
        ProjectMemberEntity m2 = svc.addMember(p.getId(),
                new AddMemberCommand(ProjectMemberType.AGENT, "dev-coder", ProjectRole.VIEWER));
        assertEquals(m1.getId(), m2.getId());

        // Archive allows delete
        svc.archive(p.getId(), true);
        assertEquals(ProjectStatus.ARCHIVED, p.getStatus());
        svc.delete(p.getId());
    }
}
