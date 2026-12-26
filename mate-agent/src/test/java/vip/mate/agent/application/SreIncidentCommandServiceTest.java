package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.SreIncidentCommandService;
import vip.mate.agent.application.command.SreIncidentCommandService.AlertItem;
import vip.mate.agent.application.command.SreIncidentCommandService.AlertmanagerPayload;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.ISreIncidentRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.SreIncidentAggregate;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.IncidentStatus;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SreIncidentCommandServiceTest {

    @Test
    void authenticatesWebhookDeduplicatesAndAutoHandsOffCriticalAlerts() {
        List<SreIncidentAggregate> incidents = new ArrayList<>();
        List<AgentTaskAggregate> tasks = new ArrayList<>();
        List<AgentStreamEvent> events = new ArrayList<>();

        AgentProfileAggregate sre = AgentProfileAggregate.create(
                "0", "ops-sre", "SRE", AgentKind.EXPERT, AgentRoleType.OPS, HitlPolicy.AUTO, ToolRiskLevel.L2);
        sre.setId("exp-sre");
        AgentProfileAggregate team = AgentProfileAggregate.create(
                "0", "dev-delivery-team", "Delivery Team", AgentKind.TEAM, AgentRoleType.GENERAL, HitlPolicy.PLAN_FIRST, ToolRiskLevel.L2);
        team.setId("team-dev");

        SreIncidentCommandService service = new SreIncidentCommandService(
                new ISreIncidentRepository() {
                    @Override public Optional<SreIncidentAggregate> findById(String id) {
                        return incidents.stream().filter(i -> id.equals(i.getId())).findFirst();
                    }
                    @Override public Optional<SreIncidentAggregate> findActiveByFingerprint(String t, String fp) {
                        return incidents.stream()
                                .filter(i -> fp.equals(i.getFingerprint()) && i.getStatus() != IncidentStatus.RESOLVED)
                                .findFirst();
                    }
                    @Override public List<SreIncidentAggregate> findRecent(String t, IncidentStatus s, int l) { return incidents; }
                    @Override public void save(SreIncidentAggregate i) { incidents.add(i); }
                    @Override public void update(SreIncidentAggregate i) {}
                },
                new IAgentProfileRepository() {
                    @Override public Optional<AgentProfileAggregate> findById(String id) { return Optional.empty(); }
                    @Override public Optional<AgentProfileAggregate> findByCode(String code) {
                        return "ops-sre".equals(code) ? Optional.of(sre)
                                : ("dev-delivery-team".equals(code) ? Optional.of(team) : Optional.empty());
                    }
                    @Override public List<AgentProfileAggregate> findAll(AgentKind k, Boolean e) { return List.of(sre, team); }
                    @Override public List<AgentProfileAggregate> findVisible(String t, AgentKind k, Boolean e) { return List.of(sre, team); }
                    @Override public void save(AgentProfileAggregate p) {}
                    @Override public void update(AgentProfileAggregate p) {}
                    @Override public void deleteById(String id) {}
                },
                new IAgentTaskRepository() {
                    @Override public Optional<AgentTaskAggregate> findById(String id) { return Optional.empty(); }
                    @Override public List<AgentTaskAggregate> findRecent(String t, String o, TaskStatus s, int l) { return tasks; }
                    @Override public void save(AgentTaskAggregate t) { tasks.add(t); }
                    @Override public void update(AgentTaskAggregate t) {}
                },
                new PlatformToolPort() {
                    @Override public List<ToolDescriptor> listTools() { return List.of(); }
                    @Override public Optional<ToolDescriptor> findTool(String name) { return Optional.empty(); }
                    @Override public ToolExecutionResult invoke(String name, Map<String, Object> args) {
                        return new ToolExecutionResult(name, true, "{\"ok\":true}", 5L);
                    }
                },
                null, events::add, new ObjectMapper(), "alert-secret-123"
        );

        AlertmanagerPayload firing = new AlertmanagerPayload("firing", List.of(new AlertItem(
                "firing", "fp-1",
                Map.of("alertname", "High5xxRate", "service", "mate-system", "severity", "critical"),
                Map.of("summary", "5xx spike detected"))));

        // Unauthorized token rejected.
        assertThatThrownBy(() -> service.ingestAlertmanagerWebhook(firing, "bad-token"))
                .isInstanceOf(BizException.class);

        // Authorized critical alert creates diagnosis task AND auto-hands off to coding team.
        List<SreIncidentAggregate> first = service.ingestAlertmanagerWebhook(firing, "Bearer alert-secret-123");
        assertThat(first).hasSize(1);
        assertThat(first.get(0).getStatus()).isEqualTo(IncidentStatus.HANDED_OFF);
        assertThat(first.get(0).getDiagnosisTaskId()).isNotBlank();
        assertThat(first.get(0).getHandoffTaskId()).isNotBlank();
        assertThat(tasks).hasSize(2);

        // Duplicate firing fingerprint is deduplicated.
        service.ingestAlertmanagerWebhook(firing, "alert-secret-123");
        assertThat(incidents).hasSize(1);

        // Resolved alert resolves existing active incident.
        AlertmanagerPayload resolved = new AlertmanagerPayload("resolved", List.of(new AlertItem(
                "resolved", "fp-1",
                Map.of("alertname", "High5xxRate", "service", "mate-system", "severity", "critical"),
                Map.of())));
        service.ingestAlertmanagerWebhook(resolved, "alert-secret-123");
        assertThat(incidents.get(0).getStatus()).isEqualTo(IncidentStatus.RESOLVED);
    }
}
