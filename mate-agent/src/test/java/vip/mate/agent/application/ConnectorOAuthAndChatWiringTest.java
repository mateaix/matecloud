package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.test.util.ReflectionTestUtils;
import vip.mate.agent.application.command.AgentContextAssemblerService;
import vip.mate.agent.application.command.AgentContextAssemblerService.TurnContextOptions;
import vip.mate.agent.application.command.AgentTaskCommandService;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorOAuthService;
import vip.mate.agent.application.command.ConnectorOAuthService.OAuthStartRequest;
import vip.mate.agent.application.command.ConnectorRuntimeService;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.ConnectorClusterSyncPort;
import vip.mate.agent.domain.adapter.port.ConnectorDistributedLockPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.model.valobj.ConnectorToolInvokeResult;
import vip.mate.agent.domain.service.ConnectorCatalogDomainService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.domain.service.ConnectorSpecFingerprintService;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.ToolGovernanceDomainService;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConnectorOAuthAndChatWiringTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private IConnectorInstanceRepository memRepo(List<ConnectorInstanceAggregate> store) {
        return new IConnectorInstanceRepository() {
            @Override public Optional<ConnectorInstanceAggregate> findById(String id) {
                return store.stream().filter(c -> id.equals(c.getId())).findFirst();
            }
            @Override public List<ConnectorInstanceAggregate> findByTenant(String t) { return new ArrayList<>(store); }
            @Override public List<ConnectorInstanceAggregate> findByTenantAndKind(String t, String k) {
                return store.stream().filter(c -> k.equals(c.getKind())).toList();
            }
            @Override public Optional<ConnectorInstanceAggregate> findCustomByTenantAndName(String t, String n) {
                return Optional.empty();
            }
            @Override public void save(ConnectorInstanceAggregate c) { store.add(c); }
            @Override public void update(ConnectorInstanceAggregate c) {}
            @Override public void deleteById(String id) { store.removeIf(c -> id.equals(c.getId())); }
        };
    }

    @Test
    void oauthPkceEnforcesSsrfSingleUseStateAndSingleFlightRefresh() {
        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        ConnectorInstanceAggregate conn = ConnectorInstanceAggregate.createFull(
                "c-oauth-1", "0", "u1", "notion", "Notion", "Notion", "", "knowledge",
                ConnectorAuthKind.OAUTH2, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://mcp.notion.com/mcp", "{}", "", "", "", "[]", "", "", "[]",
                false, ConnectorVisibility.OWNER, "[]", "notion", "fp0", null, 15000, 8, 20);
        store.add(conn);

        AtomicInteger lockCalls = new AtomicInteger(0);
        AtomicBoolean evicted = new AtomicBoolean(false);
        ConnectorDistributedLockPort lockPort = new ConnectorDistributedLockPort() {
            @Override public <T> T executeWithLock(String lockKey, long waitSeconds, Supplier<T> action) {
                lockCalls.incrementAndGet();
                return action.get();
            }
        };
        ConnectorClusterSyncPort syncPort = mock(ConnectorClusterSyncPort.class);
        org.mockito.Mockito.doAnswer(inv -> { evicted.set(true); return null; })
                .when(syncPort).broadcastEvict(anyString(), anyString(), anyString());

        var repo = memRepo(store);
        var crypto = new ConnectorCryptoService("test-oauth-master-secret");
        var defaultFactory = new DefaultListableBeanFactory();
        var cmdSvc = new ConnectorCommandService(repo, crypto, new ConnectorCatalogDomainService(),
                new ConnectorSecurityPolicyService(), new ConnectorSpecFingerprintService(), mapper, syncPort, null);

        ConnectorOAuthService oauth = new ConnectorOAuthService(
                cmdSvc, repo, new ConnectorCatalogDomainService(), new ConnectorSecurityPolicyService(),
                lockPort, defaultFactory.getBeanProvider(org.redisson.api.RedissonClient.class), mapper) {
            @Override
            protected Map<String, String> exchangeToken(String tokenUrl, String formBody,
                                                        String storedTokenUrl, String clientId, String clientSecret) {
                return Map.of(
                        "access_token", "tok_new_123",
                        "refresh_token", "ref_abc_456",
                        "expires_at", String.valueOf(System.currentTimeMillis() + 3600_000L),
                        "token_url", storedTokenUrl,
                        "client_id", clientId
                );
            }
        };

        // SSRF blocked on authorize/token URL
        assertThatThrownBy(() -> oauth.startOAuth("c-oauth-1", new OAuthStartRequest(
                "http://169.254.169.254/auth", "https://api.notion.com/v1/oauth/token",
                "cid", "csec", "https://app.example.com/cb", "read")))
                .isInstanceOf(BizException.class);

        // Valid start returns S256 challenge & random state
        var start = oauth.startOAuth("c-oauth-1", new OAuthStartRequest(
                "https://api.notion.com/v1/oauth/authorize", "https://api.notion.com/v1/oauth/token",
                "cid", "csec", "https://app.example.com/cb", "read"));
        assertThat(start.authorizeUrl()).contains("code_challenge_method=S256").contains(start.state());

        // Callback succeeds once even under anonymous HTTP callback context (no X-User-Id/X-Tenant-Id)
        ConnectorInstanceAggregate nonZeroOwnerConn = ConnectorInstanceAggregate.createFull(
                "c-oauth-2", "t-99", "owner-42", "notion", "Notion99", "Notion99", "", "knowledge",
                ConnectorAuthKind.OAUTH2, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://mcp.notion.com/mcp", "{}", "", "", "", "[]", "", "", "[]",
                false, ConnectorVisibility.OWNER, "[]", "notion", "fp0", null, 15000, 8, 20);
        store.add(nonZeroOwnerConn);
        var startAnon = oauth.startOAuth("c-oauth-1", new OAuthStartRequest(
                "https://api.notion.com/v1/oauth/authorize", "https://api.notion.com/v1/oauth/token",
                "cid", "csec", "https://app.example.com/cb", "read"));
        var anonReq = mock(jakarta.servlet.http.HttpServletRequest.class);
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(anonReq));
        try {
            var infoAnon = oauth.handleCallback(startAnon.state(), "auth-code-anon");
            assertThat(infoAnon.authStatus()).isEqualTo("OK");
            assertThat(infoAnon.hasRefreshToken()).isTrue();
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }

        // Direct OWNER non-default-tenant callback also succeeds without mustRead HTTP auth failure
        var authReq = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(authReq.getHeader("X-Tenant-Id")).thenReturn("t-99");
        when(authReq.getHeader("X-User-Id")).thenReturn("owner-42");
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(authReq));
        String t99State;
        try {
            t99State = oauth.startOAuth("c-oauth-2", new OAuthStartRequest(
                    "https://api.notion.com/v1/oauth/authorize", "https://api.notion.com/v1/oauth/token",
                    "cid", "csec", "https://app.example.com/cb", "read")).state();
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(anonReq));
        try {
            var infoT99 = oauth.handleCallback(t99State, "auth-code-t99");
            assertThat(infoT99.connectorId()).isEqualTo("c-oauth-2");
            assertThat(infoT99.authStatus()).isEqualTo("OK");
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }

        // Callback succeeds once and broadcasts eviction
        var info = oauth.handleCallback(start.state(), "auth-code-xyz");
        assertThat(info.authStatus()).isEqualTo("OK");
        assertThat(info.hasRefreshToken()).isTrue();
        assertThat(evicted.get()).isTrue();
        assertThat(conn.getOauthJsonEncrypted()).startsWith("v1:").doesNotContain("tok_new_123");

        // Replay of consumed state is rejected
        assertThatThrownBy(() -> oauth.handleCallback(start.state(), "auth-code-xyz"))
                .isInstanceOf(BizException.class);

        // Refresh executes under single-flight distributed lock
        var refreshed = oauth.refreshToken("c-oauth-1");
        assertThat(refreshed.authStatus()).isEqualTo("OK");
        assertThat(lockCalls.get()).isEqualTo(1);
    }

    @Test
    void contextAssemblerAutoMountsDefaultOpenAndMcpSlashGatesL2Tools() {
        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        ConnectorInstanceAggregate conn = ConnectorInstanceAggregate.createFull(
                "c-gh", "0", "u1", "github", "github-main", "GitHub 主库", "", "engineering",
                ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://api.githubcopilot.com/mcp/", "{}", "", "", "", "[]", "", "", "[]",
                true, ConnectorVisibility.ALL, "[]", "github", "fp1", null, 15000, 8, 20);
        conn.updateCachedTools(2,
                "[{\"name\":\"get_repo\",\"title\":\"get_repo\",\"description\":\"Read repo\",\"inputSchemaJson\":\"{}\",\"readOnlyHint\":true,\"destructiveHint\":false,\"riskLevel\":\"L0\"},"
                        + "{\"name\":\"delete_repo\",\"title\":\"delete_repo\",\"description\":\"Delete repo\",\"inputSchemaJson\":\"{}\",\"readOnlyHint\":false,\"destructiveHint\":true,\"riskLevel\":\"L2\"}]");
        store.add(conn);

        ConnectorCommandService cmdSvc = new ConnectorCommandService(memRepo(store), new ConnectorCryptoService("k"));
        ConnectorRuntimeService runtimeSvc = mock(ConnectorRuntimeService.class);
        when(runtimeSvc.listCachedToolsFast(any())).thenReturn(List.of());
        when(runtimeSvc.listTools(eq("c-gh"), anyBoolean())).thenReturn(List.of(
                new ConnectorToolDescriptor("get_repo", "get_repo", "Read repo", "{}", true, false, "L0"),
                new ConnectorToolDescriptor("delete_repo", "delete_repo", "Delete repo", "{}", false, true, "L2")
        ));
        when(runtimeSvc.invokeTool(eq("c-gh"), eq("get_repo"), anyMap()))
                .thenReturn(new ConnectorToolInvokeResult("c-gh", "get_repo", true, "{\"stars\":42}", false, false, 18L, ""));

        AgentContextAssemblerService assembler = new AgentContextAssemblerService(
                mock(vip.mate.agent.application.command.SkillPackageCommandService.class),
                mock(vip.mate.agent.application.command.KnowledgeAndQuotaService.class),
                mock(vip.mate.agent.application.command.AgentMemoryCommandService.class),
                cmdSvc,
                mock(vip.mate.agent.application.command.AgentProjectCommandService.class),
                mock(vip.mate.agent.application.command.AgentAttachmentCommandService.class));
        ReflectionTestUtils.setField(assembler, "connectorRuntimeService", runtimeSvc);
        ReflectionTestUtils.setField(assembler, "objectMapper", mapper);

        var ctx = assembler.assemble("architect", "t1", "查看仓库状态", TurnContextOptions.empty());
        assertThat(ctx.activeConnectors()).hasSize(1);
        assertThat(ctx.activeConnectors().get(0).defaultOpen()).isTrue();
        assertThat(ctx.activeConnectors().get(0).toolCount()).isEqualTo(2);
        assertThat(ctx.extraSystemContext()).contains("GitHub 主库").contains("get_repo").contains("delete_repo");

        // Verify L0 executes directly & L2 triggers ApprovalGateAggregate
        List<ApprovalGateAggregate> savedGates = new ArrayList<>();
        IApprovalGateRepository approvalRepo = mock(IApprovalGateRepository.class);
        org.mockito.Mockito.doAnswer(inv -> { savedGates.add(inv.getArgument(0)); return null; })
                .when(approvalRepo).save(any());

        AgentTaskCommandService taskSvc = new AgentTaskCommandService(
                mock(IAgentProfileRepository.class), mock(IAgentTaskRepository.class),
                mock(IAgentStepRepository.class), approvalRepo,
                mock(vip.mate.agent.domain.adapter.port.PlatformToolPort.class),
                mock(vip.mate.agent.domain.adapter.port.AgentLlmPort.class),
                mock(AgentEventPublisherPort.class),
                new PayloadOffloadDomainService(), new ToolGovernanceDomainService(),
                null, null, null, null, mapper);
        ReflectionTestUtils.setField(taskSvc, "connectorCommandService", cmdSvc);
        ReflectionTestUtils.setField(taskSvc, "connectorRuntimeService", runtimeSvc);

        AgentProfileAggregate profile = AgentProfileAggregate.builder()
                .id("p1").code("arch").name("架构师").hitlPolicy(HitlPolicy.AUTO).build();
        AgentTaskAggregate task = AgentTaskAggregate.create("task-1", "0", "u1", "u1",
                profile, "MCP Test", "test", TaskMode.CHAT, HitlPolicy.AUTO);

        var l0Outcome = taskSvc.invokeMcpToolWithGovernance(task, profile, "c-gh", "get_repo", Map.of("repo", "mate"));
        assertThat(l0Outcome.status()).isEqualTo("SUCCEEDED");
        assertThat(savedGates).isEmpty();

        var l2Outcome = taskSvc.invokeMcpToolWithGovernance(task, profile, "github-main", "delete_repo", Map.of("repo", "mate"));
        assertThat(l2Outcome.status()).isEqualTo("WAITING_APPROVAL");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.WAITING_APPROVAL);
        assertThat(savedGates).hasSize(1);
        assertThat(savedGates.get(0).getToolName()).isEqualTo("mcp:c-gh:delete_repo");
    }
}
