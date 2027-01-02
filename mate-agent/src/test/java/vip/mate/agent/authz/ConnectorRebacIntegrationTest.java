package vip.mate.agent.authz;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorCommandService.ConnectorInstanceView;
import vip.mate.agent.application.command.ConnectorCommandService.CreateConnectorCommand;
import vip.mate.agent.application.command.ConnectorCommandService.VisibilityUpdateCommand;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.infrastructure.authz.AgentRebacGuard;
import vip.mate.agent.infrastructure.authz.AgentRebacOutboxService;
import vip.mate.agent.infrastructure.authz.AgentRebacSubjectResolver;
import vip.mate.agent.infrastructure.dao.AuthzOutboxDao;
import vip.mate.agent.infrastructure.dao.po.AuthzOutboxPO;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectorRebacIntegrationTest {

    @AfterEach
    void tearDown() {
        RebacContext.clear();
    }

    @Test
    void subjectResolverFailsClosedWithoutPrincipalAndSupportsAgentRunAs() {
        AgentRebacSubjectResolver resolver = new AgentRebacSubjectResolver();
        assertThatThrownBy(resolver::resolveCurrentPrincipal)
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.ACCESS_DENIED.getCode());

        RebacContext.runAs("0", SubjectRef.of("agent", "dev-coder"), () -> {
            var principal = resolver.resolveCurrentPrincipal();
            assertThat(principal.tenantId()).isEqualTo("1");
            assertThat(principal.subject()).isEqualTo(SubjectRef.of("agent", "dev-coder"));
        });
    }

    @Test
    void connectorSyncsGroupSharesPushesListSqlAndEnforcesRevokeFirst() {
        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        IConnectorInstanceRepository repo = mock(IConnectorInstanceRepository.class);
        when(repo.findById(any())).thenAnswer(inv -> store.stream()
                .filter(c -> c.getId().equals(inv.getArgument(0))).findFirst());
        when(repo.findByTenantAndIds(any(), any(), any())).thenAnswer(inv -> {
            Collection<String> ids = inv.getArgument(1);
            return store.stream().filter(c -> ids.contains(c.getId())).toList();
        });
        doAnswer(inv -> { store.add(inv.getArgument(0)); return null; }).when(repo).save(any());

        List<WriteTuplesRequest> writes = new ArrayList<>();
        RebacClientPort client = mock(RebacClientPort.class);
        when(client.writeTuples(any(WriteTuplesRequest.class))).thenAnswer(inv -> {
            WriteTuplesRequest r = inv.getArgument(0);
            writes.add(r);
            return WriteTuplesResponse.builder().revision(writes.size()).zookie("zk-" + writes.size()).build();
        });
        when(client.check(any(CheckRequest.class))).thenReturn(CheckResponse.builder().allowed(true).build());
        when(client.listObjects(any())).thenAnswer(inv -> ListObjectsResponse.builder()
                .objectIds(store.stream().map(ConnectorInstanceAggregate::getId).toList())
                .truncated(false).build());

        RebacTemplate template = new RebacTemplate(client, new RebacProperties());
        AgentRebacGuard guard = new AgentRebacGuard(template, new AgentRebacSubjectResolver(), null);
        ConnectorCommandService svc = new ConnectorCommandService(repo, new ConnectorCryptoService("test-key-0123456789"));
        svc.setRebacGuard(guard);

        AgentAuthContext.AuthSnapshot alice = new AgentAuthContext.AuthSnapshot(
                "0", "alice", "Alice", null, null, List.of(), List.of(), false);
        ConnectorInstanceView[] holder = new ConnectorInstanceView[1];
        AgentAuthContext.runWithSnapshot(alice, () -> {
            holder[0] = svc.create(new CreateConnectorCommand(
                    "github", "GH", "GitHub", "desc", "eng",
                    ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, null,
                    "https://api.github.com", "{}", "{\"token\":\"ghp_1234567890\"}",
                    Map.of(), Map.of(), null, List.of(), Map.of(), "[]",
                    false, ConnectorVisibility.GROUPS, List.of("eng-team"), "github", 15000, 8, 10));
        });

        assertThat(writes.get(0).getTenantId()).isEqualTo("1");
        assertThat(writes.get(0).getWrites()).anyMatch(t ->
                "owner".equals(t.getRelation()) && "alice".equals(t.getSubjectId()));
        assertThat(writes.get(0).getWrites()).anyMatch(t ->
                "shared_with".equals(t.getRelation()) && "group".equals(t.getSubjectType())
                        && "eng-team".equals(t.getSubjectId()) && "member".equals(t.getSubjectRelation()));

        // Differential visibility update: GROUPS(eng-team) -> ALL(user:*)
        RebacContext.runAs("1", SubjectRef.of("user", "alice"), () -> {
            svc.updateVisibility(holder[0].id(), new VisibilityUpdateCommand(ConnectorVisibility.ALL, List.of()));
        });
        WriteTuplesRequest diffReq = writes.get(1);
        assertThat(diffReq.getWrites()).anyMatch(t -> "user".equals(t.getSubjectType()) && "*".equals(t.getSubjectId()));
        assertThat(diffReq.getDeletes()).anyMatch(t -> "group".equals(t.getSubjectType()) && "eng-team".equals(t.getSubjectId()));

        // listInstances pushes IDs via findByTenantAndIds (never full-tenant findByTenant).
        RebacContext.runAs("1", SubjectRef.of("user", "alice"), () -> {
            assertThat(svc.listInstances()).hasSize(1);
        });
        verify(repo, never()).findByTenant(any());
        verify(repo).findByTenantAndIds(any(), any(), any());

        // Revoke-First on delete: RPC failure aborts deleteById.
        when(client.writeTuples(any(WriteTuplesRequest.class)))
                .thenThrow(new BizException(AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE));
        RebacContext.runAs("1", SubjectRef.of("user", "alice"), () -> {
            assertThatThrownBy(() -> svc.delete(holder[0].id()))
                    .isInstanceOf(BizException.class)
                    .hasFieldOrPropertyWithValue("code", AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE.getCode());
        });
        verify(repo, never()).deleteById(eq(holder[0].id()));
    }

    @Test
    void outboxDefersOnRpcFailureAndReplaysToSent() {
        List<AuthzOutboxPO> rows = new ArrayList<>();
        AuthzOutboxDao dao = mock(AuthzOutboxDao.class);
        when(dao.findByBizKey(anyString(), anyString())).thenReturn(null);
        doAnswer(inv -> { rows.add(inv.getArgument(0)); return 1; }).when(dao).insert(any(AuthzOutboxPO.class));
        when(dao.findDuePending(any(LocalDateTime.class), anyInt())).thenAnswer(inv ->
                rows.stream().filter(r -> "PENDING".equals(r.getStatus())).toList());
        doAnswer(inv -> {
            String id = inv.getArgument(0);
            rows.stream().filter(r -> id.equals(r.getId())).forEach(r -> r.setStatus("SENT"));
            return 1;
        }).when(dao).markSent(anyString(), any(LocalDateTime.class));
        doAnswer(inv -> {
            String id = inv.getArgument(0);
            rows.stream().filter(r -> id.equals(r.getId())).forEach(r -> {
                r.setRetryCount(inv.getArgument(2));
                r.setLastError(inv.getArgument(4));
            });
            return 1;
        }).when(dao).markFailed(anyString(), anyString(), anyInt(), any(LocalDateTime.class), anyString(), any(LocalDateTime.class));

        RebacClientPort client = mock(RebacClientPort.class);
        AtomicInteger attempts = new AtomicInteger();
        when(client.writeTuples(any())).thenAnswer(inv -> {
            if (attempts.incrementAndGet() == 1) {
                throw new RuntimeException("transient outage");
            }
            return WriteTuplesResponse.builder().revision(1L).zookie("zk-1").build();
        });

        RebacTemplate template = new RebacTemplate(client, new RebacProperties());
        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        bf.addBean("rebacTemplate", template);
        AgentRebacOutboxService outbox = new AgentRebacOutboxService(
                dao, new ObjectMapper(), bf.getBeanProvider(RebacTemplate.class));
        AgentRebacGuard guard = new AgentRebacGuard(template, new AgentRebacSubjectResolver(), outbox);

        ConnectorInstanceAggregate conn = ConnectorInstanceAggregate.create(
                "c-1", "1", "github", "GH", "eng",
                ConnectorAuthKind.NONE, ConnectorMcpMode.REMOTE, "https://api.github.com", "", "[]");
        conn.setOwnerUserId("alice");
        guard.syncConnectorCreated(conn, List.of());

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getStatus()).isEqualTo("PENDING");
        assertThat(rows.get(0).getRetryCount()).isEqualTo(1);

        int replayed = outbox.replayPending(10);
        assertThat(replayed).isEqualTo(1);
        assertThat(rows.get(0).getStatus()).isEqualTo("SENT");
    }
}
