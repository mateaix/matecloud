package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import vip.mate.agent.application.command.DeployReleaseCommandService;
import vip.mate.agent.application.command.DeployReleaseCommandService.ObservationOutcome;
import vip.mate.agent.application.command.DeployReleaseCommandService.StartReleaseCommand;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.DeployPreflightPort;
import vip.mate.agent.domain.adapter.port.GatewayGovernancePort;
import vip.mate.agent.domain.adapter.port.ImApprovalNotifierPort;
import vip.mate.agent.domain.adapter.port.PrometheusObservationPort;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.adapter.repository.IDeployReleaseRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.aggregate.DeployReleaseAggregate;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.GatewayGrayRuleSpec;
import vip.mate.agent.domain.model.valobj.GatewayRateLimitRuleSpec;
import vip.mate.agent.domain.model.valobj.GatewayTimeoutRuleSpec;
import vip.mate.agent.domain.model.valobj.PreflightCheckItem;
import vip.mate.agent.domain.model.valobj.PreflightCheckReport;
import vip.mate.agent.domain.model.valobj.SloMetricsSnapshot;
import vip.mate.agent.domain.service.SloRollbackPolicyService;
import vip.mate.agent.infrastructure.adapter.port.ImApprovalNotifierAdapter;
import vip.mate.agent.infrastructure.support.ImCallbackTokenSigner;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.ReleaseStatus;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.channel.ChannelConfigStore;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeployReleaseCommandServiceTest {

    @Test
    void canaryRolloutRequiresApprovalAndAutoRollsBackOnSloBreach() {
        List<DeployReleaseAggregate> releases = new ArrayList<>();
        List<ApprovalGateAggregate> approvals = new ArrayList<>();
        List<AgentStreamEvent> events = new ArrayList<>();
        Map<String, GatewayGrayRuleSpec> grayRules = new HashMap<>();
        grayRules.put("mate-system", new GatewayGrayRuleSpec(
                "mate-system", "HEADER", "X-Gray-Version", Map.of(), "v1", true));

        GatewayGovernancePort gov = new GatewayGovernancePort() {
            @Override public GatewayGrayRuleSpec getGray(String s) {
                return grayRules.getOrDefault(s, GatewayGrayRuleSpec.off(s));
            }
            @Override public void saveGray(GatewayGrayRuleSpec r) { grayRules.put(r.service(), r); }
            @Override public GatewayRateLimitRuleSpec getRateLimit(String s) { return GatewayRateLimitRuleSpec.off(s); }
            @Override public void saveRateLimit(GatewayRateLimitRuleSpec r) {}
            @Override public GatewayTimeoutRuleSpec getTimeout(String s) { return GatewayTimeoutRuleSpec.off(s); }
            @Override public void saveTimeout(GatewayTimeoutRuleSpec r) {}
        };
        DeployPreflightPort preflight = (svc, ver) -> new PreflightCheckReport(
                svc, ver, true, List.of(new PreflightCheckItem("check", true, "ok")));
        PrometheusObservationPort prom = (svc, win) ->
                new SloMetricsSnapshot(svc, win, true, 0.001, 120.0, 90.0, "test");

        StaticListableBeanFactory bf = new StaticListableBeanFactory();
        ImApprovalNotifierPort im = new ImApprovalNotifierAdapter(
                bf.getBeanProvider(ChannelConfigStore.class), new ObjectMapper(), "", "", "", "", "");

        DeployReleaseCommandService service = new DeployReleaseCommandService(
                releaseRepo(releases), emptyTaskRepo(), approvalRepo(approvals),
                gov, preflight, prom, im, new SloRollbackPolicyService(),
                new ImCallbackTokenSigner("unit-test-secret"),
                events::add, new ObjectMapper());

        DeployReleaseAggregate release = service.startCanaryRelease(new StartReleaseCommand(
                null, "mate-system", "v2-canary", "v1", 20, 0.02, 500.0, 60));
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.WAITING_APPROVAL);
        assertThat(approvals).hasSize(1);

        // Activating before L2 approval must be blocked.
        assertThatThrownBy(() -> service.activateCanary(release.getId()))
                .isInstanceOf(BizException.class)
                .extracting(e -> ((BizException) e).getCode())
                .isEqualTo(AgentErrorCode.TOOL_REQUIRES_APPROVAL.getCode());

        // Approve gate, activate canary -> live weighted rule applied.
        approvals.get(0).approve("admin", "ok", false);
        service.activateCanary(release.getId());
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.CANARY_OBSERVING);
        assertThat(grayRules.get("mate-system").mode()).isEqualTo("WEIGHTED");
        assertThat(grayRules.get("mate-system").weights()).containsEntry("v2-canary", 20).containsEntry("v1", 80);

        // Healthy observation keeps canary active.
        ObservationOutcome ok = service.evaluateObservation(release.getId(), null);
        assertThat(ok.rolledBack()).isFalse();
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.CANARY_OBSERVING);

        // Breached SLO triggers automatic rollback restoring prior HEADER rule.
        ObservationOutcome breach = service.evaluateObservation(release.getId(),
                new SloMetricsSnapshot("mate-system", "1m", true, 0.15, 180.0, 90.0, "drill"));
        assertThat(breach.rolledBack()).isTrue();
        assertThat(release.getStatus()).isEqualTo(ReleaseStatus.ROLLED_BACK);
        assertThat(grayRules.get("mate-system").mode()).isEqualTo("HEADER");
        assertThat(grayRules.get("mate-system").fallbackVersion()).isEqualTo("v1");
        assertThat(events).extracting(AgentStreamEvent::type).contains("release.rolled_back");

        // Promoting a rolled-back release must fail WITHOUT mutating the restored gateway rule.
        assertThatThrownBy(() -> service.promoteRelease(release.getId()))
                .isInstanceOf(BizException.class);
        assertThat(grayRules.get("mate-system").mode()).isEqualTo("HEADER");
    }

    private static IDeployReleaseRepository releaseRepo(List<DeployReleaseAggregate> store) {
        return new IDeployReleaseRepository() {
            @Override public Optional<DeployReleaseAggregate> findById(String id) {
                return store.stream().filter(r -> id.equals(r.getId())).findFirst();
            }
            @Override public Optional<DeployReleaseAggregate> findByTaskId(String t) { return Optional.empty(); }
            @Override public List<DeployReleaseAggregate> findRecent(String t, ReleaseStatus s, int l) { return store; }
            @Override public void save(DeployReleaseAggregate r) { store.add(r); }
            @Override public void update(DeployReleaseAggregate r) {}
        };
    }

    private static IApprovalGateRepository approvalRepo(List<ApprovalGateAggregate> store) {
        return new IApprovalGateRepository() {
            @Override public Optional<ApprovalGateAggregate> findById(String id) {
                return store.stream().filter(a -> id.equals(a.getId())).findFirst();
            }
            @Override public List<ApprovalGateAggregate> findByTaskId(String t) { return store; }
            @Override public List<ApprovalGateAggregate> findByStatus(String t, ApprovalStatus s) { return store; }
            @Override public Set<String> findSessionApprovedTools(String t) { return Set.of(); }
            @Override public void save(ApprovalGateAggregate g) { store.add(g); }
            @Override public void update(ApprovalGateAggregate g) {}
        };
    }

    private static IAgentTaskRepository emptyTaskRepo() {
        return new IAgentTaskRepository() {
            @Override public Optional<AgentTaskAggregate> findById(String id) { return Optional.empty(); }
            @Override public List<AgentTaskAggregate> findRecent(String t, String o, TaskStatus s, int l) { return List.of(); }
            @Override public void save(AgentTaskAggregate t) {}
            @Override public void update(AgentTaskAggregate t) {}
        };
    }
}
