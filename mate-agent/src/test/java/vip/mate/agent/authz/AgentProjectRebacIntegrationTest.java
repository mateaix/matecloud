package vip.mate.agent.authz;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.AgentProjectCommandService;
import vip.mate.agent.application.command.AgentProjectCommandService.AddMemberCommand;
import vip.mate.agent.application.command.AgentProjectCommandService.CreateProjectCommand;
import vip.mate.agent.domain.adapter.repository.IAgentProjectRepository;
import vip.mate.agent.domain.model.aggregate.AgentProjectAggregate;
import vip.mate.agent.domain.model.entity.ProjectMemberEntity;
import vip.mate.agent.infrastructure.authz.AgentRebacGuard;
import vip.mate.agent.infrastructure.authz.AgentRebacSubjectResolver;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ProjectMemberType;
import vip.mate.agent.types.enums.ProjectRole;
import vip.mate.api.authz.dto.BatchCheckRequest;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ListObjectsRequest;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.starter.rebac.client.RebacClientPort;
import vip.mate.starter.rebac.config.RebacProperties;
import vip.mate.starter.rebac.context.RebacContext;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentProjectRebacIntegrationTest {

    @AfterEach
    void tearDown() {
        RebacContext.clear();
    }

    @Test
    void enforcesRoleBoundariesRevokeFirstAndTenantNormalization() {
        List<AgentProjectAggregate> projects = new ArrayList<>();
        List<ProjectMemberEntity> members = new ArrayList<>();
        IAgentProjectRepository repo = mock(IAgentProjectRepository.class);

        when(repo.findByTenantAndCode(any(), any())).thenReturn(Optional.empty());
        when(repo.findById(any())).thenAnswer(inv -> projects.stream()
                .filter(p -> p.getId().equals(inv.getArgument(0))).findFirst());
        when(repo.findByTenantAndIds(any(), any())).thenAnswer(inv -> {
            Collection<String> ids = inv.getArgument(1);
            return projects.stream().filter(p -> ids.contains(p.getId())).toList();
        });
        when(repo.findMembers(any())).thenAnswer(inv -> members.stream()
                .filter(m -> m.getProjectId().equals(inv.getArgument(0))).toList());
        when(repo.findMember(any(), any(), any())).thenAnswer(inv -> members.stream()
                .filter(m -> m.getProjectId().equals(inv.getArgument(0))
                        && m.getMemberType() == inv.getArgument(1)
                        && m.getMemberRef().equals(inv.getArgument(2))).findFirst());
        when(repo.findMemberById(any())).thenAnswer(inv -> members.stream()
                .filter(m -> m.getId().equals(inv.getArgument(0))).findFirst());
        doAnswer(inv -> { projects.add(inv.getArgument(0)); return null; }).when(repo).save(any());
        doAnswer(inv -> { members.add(inv.getArgument(0)); return null; }).when(repo).saveMember(any());

        RebacClientPort client = mock(RebacClientPort.class);
        AtomicReference<String> lastTenantSeen = new AtomicReference<>();
        List<WriteTuplesRequest> capturedWrites = new ArrayList<>();

        when(client.writeTuples(any(WriteTuplesRequest.class))).thenAnswer(inv -> {
            WriteTuplesRequest req = inv.getArgument(0);
            lastTenantSeen.set(req.getTenantId());
            capturedWrites.add(req);
            return WriteTuplesResponse.builder().revision(capturedWrites.size()).zookie("zk-" + capturedWrites.size()).build();
        });

        when(client.check(any(CheckRequest.class))).thenAnswer(inv -> {
            CheckRequest req = inv.getArgument(0);
            lastTenantSeen.set(req.getTenantId());
            boolean allow = "alice".equals(req.getSubjectId())
                    || ("bob".equals(req.getSubjectId()) && "can_read".equals(req.getRelation()))
                    || ("agent".equals(req.getSubjectType()) && "dev-coder".equals(req.getSubjectId())
                        && ("can_read".equals(req.getRelation()) || "can_write".equals(req.getRelation())));
            return CheckResponse.builder().allowed(allow).build();
        });

        when(client.listObjects(any(ListObjectsRequest.class))).thenAnswer(inv -> {
            ListObjectsRequest req = inv.getArgument(0);
            lastTenantSeen.set(req.getTenantId());
            return ListObjectsResponse.builder()
                    .objectIds(projects.stream().map(AgentProjectAggregate::getId).toList())
                    .truncated(false)
                    .build();
        });

        RebacTemplate template = new RebacTemplate(client, new RebacProperties());
        AgentRebacGuard guard = new AgentRebacGuard(template, new AgentRebacSubjectResolver(), null);
        AgentProjectCommandService svc = new AgentProjectCommandService(repo, guard);

        // Seed tenant "0" must be normalized to "1" when calling ReBAC engine.
        AgentAuthContext.AuthSnapshot aliceSnap = new AgentAuthContext.AuthSnapshot(
                "0", "alice", "Alice", null, "ws-1", List.of(), List.of(), false);
        AgentProjectAggregate[] createdHolder = new AgentProjectAggregate[1];
        AgentAuthContext.runWithSnapshot(aliceSnap, () ->
                createdHolder[0] = svc.create(new CreateProjectCommand("alpha", "Alpha", "desc", "https://example.com/a", "main", "dev-coder")));
        AgentProjectAggregate created = createdHolder[0];
        assertThat(lastTenantSeen.get()).isEqualTo("1");
        assertThat(capturedWrites.get(0).getWrites()).anyMatch(t ->
                "project".equals(t.getObjectType()) && "owner".equals(t.getRelation()) && "alice".equals(t.getSubjectId()));
        assertThat(capturedWrites.get(0).getWrites()).anyMatch(t ->
                "workspace".equals(t.getRelation()) && "ws-1".equals(t.getSubjectId()));

        // Owner can add AGENT MAINTAINER and USER VIEWER.
        RebacContext.runAs("0", SubjectRef.of("user", "alice"), () -> {
            svc.addMember(created.getId(), new AddMemberCommand(ProjectMemberType.AGENT, "dev-coder", ProjectRole.MAINTAINER));
            svc.addMember(created.getId(), new AddMemberCommand(ProjectMemberType.USER, "bob", ProjectRole.VIEWER));
        });
        assertThat(capturedWrites.get(1).getWrites().get(0).getSubjectType()).isEqualTo("agent");
        assertThat(capturedWrites.get(1).getWrites().get(0).getRelation()).isEqualTo("maintainer");

        // VIEWER can read, but cannot update/manage.
        RebacContext.runAs("0", SubjectRef.of("user", "bob"), () -> {
            assertThat(svc.getDetail(created.getId()).project().getId()).isEqualTo(created.getId());
            assertThatThrownBy(() -> svc.update(created.getId(),
                    new CreateProjectCommand("alpha", "Hacked", "x", "", "main", "dev-coder")))
                    .isInstanceOf(BizException.class)
                    .hasFieldOrPropertyWithValue("code", AuthzErrorCode.ACCESS_DENIED.getCode());
        });

        // AGENT MAINTAINER can read, cannot manage.
        RebacContext.runAs("1", SubjectRef.of("agent", "dev-coder"), () -> {
            assertThat(svc.getDetail(created.getId()).project().getId()).isEqualTo(created.getId());
            assertThatThrownBy(() -> svc.archive(created.getId(), true))
                    .isInstanceOf(BizException.class)
                    .hasFieldOrPropertyWithValue("code", AuthzErrorCode.ACCESS_DENIED.getCode());
        });

        // listProjects pushes IDs via findByTenantAndIds instead of findByTenant.
        RebacContext.runAs("0", SubjectRef.of("user", "alice"), () -> {
            assertThat(svc.listProjects()).hasSize(1);
        });
        verify(repo, never()).findByTenant(any());
        verify(repo).findByTenantAndIds(any(), anyList());

        // Revoke-First: if revoke RPC fails, deleteMemberById MUST NOT be invoked!
        ProjectMemberEntity bobMember = members.stream()
                .filter(m -> "bob".equals(m.getMemberRef())).findFirst().orElseThrow();
        when(client.writeTuples(any(WriteTuplesRequest.class)))
                .thenThrow(new BizException(AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE));

        RebacContext.runAs("0", SubjectRef.of("user", "alice"), () -> {
            assertThatThrownBy(() -> svc.removeMember(created.getId(), bobMember.getId()))
                    .isInstanceOf(BizException.class)
                    .hasFieldOrPropertyWithValue("code", AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE.getCode());
        });
        verify(repo, never()).deleteMemberById(eq(bobMember.getId()));
    }

    @Test
    void fallsBackToBatchCheckWhenListObjectsTruncated() {
        AgentProjectAggregate p1 = AgentProjectAggregate.create("p1", "1", "c1", "P1", "", "", "main", "", "alice");
        AgentProjectAggregate p2 = AgentProjectAggregate.create("p2", "1", "c2", "P2", "", "", "main", "", "alice");
        IAgentProjectRepository repo = mock(IAgentProjectRepository.class);
        when(repo.findByTenant(any())).thenReturn(List.of(p1, p2));

        RebacClientPort client = mock(RebacClientPort.class);
        when(client.listObjects(any())).thenReturn(ListObjectsResponse.builder()
                .objectIds(List.of("p1")).truncated(true).build());
        when(client.batchCheck(any(BatchCheckRequest.class))).thenAnswer(inv -> {
            BatchCheckRequest req = inv.getArgument(0);
            Map<String, Boolean> res = new LinkedHashMap<>();
            for (var item : req.getItems()) {
                res.put(item.getKey(), "p2".equals(item.getObjectId()));
            }
            return BatchCheckResponse.builder().results(res).build();
        });

        AgentRebacGuard guard = new AgentRebacGuard(
                new RebacTemplate(client, new RebacProperties()), new AgentRebacSubjectResolver(), null);
        AgentProjectCommandService svc = new AgentProjectCommandService(repo, guard);

        RebacContext.runAs("1", SubjectRef.of("user", "alice"), () -> {
            List<AgentProjectAggregate> list = svc.listProjects();
            assertThat(list).extracting(AgentProjectAggregate::getId).containsExactly("p2");
        });
    }
}
