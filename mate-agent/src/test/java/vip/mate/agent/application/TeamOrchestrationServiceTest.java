package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.AgentWorkspaceCommandService;
import vip.mate.agent.application.command.TeamOrchestrationService;
import vip.mate.agent.domain.adapter.port.AcpDelegationPort;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.WorkspaceSandboxPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IAgentWorkspaceRepository;
import vip.mate.agent.domain.adapter.repository.ITeamDelegationRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.domain.model.valobj.AcpBackendInfo;
import vip.mate.agent.domain.model.valobj.AcpDelegateRequest;
import vip.mate.agent.domain.model.valobj.AcpDelegateResult;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.domain.model.valobj.WorkspaceFileEntry;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.types.enums.AcpBackendType;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.DelegationStatus;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TeamOrchestrationServiceTest {

    @Test
    void dispatchesMembersInParallelWithSharedWorkspaceAndIsolatedThreads() {
        AgentProfileAggregate coder = AgentProfileAggregate.create(
                "0", "coder-ddd", "DDD Coder", AgentKind.EXPERT, AgentRoleType.CODER,
                HitlPolicy.AUTO, ToolRiskLevel.L2);
        coder.setId("exp-coder");

        AgentProfileAggregate tester = AgentProfileAggregate.create(
                "0", "tester-qa", "QA Tester", AgentKind.EXPERT, AgentRoleType.TESTER,
                HitlPolicy.AUTO, ToolRiskLevel.L2);
        tester.setId("exp-tester");

        AgentProfileAggregate team = AgentProfileAggregate.create(
                "0", "dev-team", "Dev Team", AgentKind.TEAM, AgentRoleType.GENERAL,
                HitlPolicy.AUTO, ToolRiskLevel.L2);
        team.setId("team-dev");
        team.setMemberIdsJson("[\"coder-ddd\",\"tester-qa\"]");

        AgentTaskAggregate task = AgentTaskAggregate.create(
                "t-team-1", "0", "u-1", "rex", team, "Deliver", "Review module",
                TaskMode.AUTO, HitlPolicy.AUTO);

        List<AgentWorkspaceAggregate> workspaces = Collections.synchronizedList(new ArrayList<>());
        List<TeamDelegationEntity> delegations = Collections.synchronizedList(new ArrayList<>());
        List<AgentStreamEvent> events = Collections.synchronizedList(new ArrayList<>());

        TeamOrchestrationService service = buildService(
                List.of(coder, tester, team), task, workspaces, delegations, events);

        List<TeamDelegationEntity> result = service.dispatchTeamParallel(
                task, team, "Inspect code and test coverage", AcpBackendType.BUILTIN);
        assertThat(result).hasSize(2);
        assertThat(workspaces).hasSize(1);
        String sharedWsId = workspaces.get(0).getId();

        assertThat(result).allSatisfy(d -> {
            assertThat(d.getWorkspaceId()).isEqualTo(sharedWsId);
            assertThat(d.getStatus()).isEqualTo(DelegationStatus.SUCCEEDED);
        });
        assertThat(result).extracting(TeamDelegationEntity::getMemberThreadId)
                .containsExactlyInAnyOrder("t-team-1::coder-ddd", "t-team-1::tester-qa");
        assertThat(events).extracting(AgentStreamEvent::type)
                .contains("team.member.started", "team.member.completed");

        // Targeted @mention filters down to only the mentioned member.
        List<TeamDelegationEntity> targeted = service.dispatchTeamParallel(
                task, team, "@tester-qa 请复核测试覆盖率", AcpBackendType.BUILTIN);
        assertThat(targeted).hasSize(1);
        assertThat(targeted.get(0).getMemberCode()).isEqualTo("tester-qa");

        service.shutdown();
    }

    private TeamOrchestrationService buildService(List<AgentProfileAggregate> profiles,
                                                  AgentTaskAggregate task,
                                                  List<AgentWorkspaceAggregate> workspaces,
                                                  List<TeamDelegationEntity> delegations,
                                                  List<AgentStreamEvent> events) {
        IAgentProfileRepository profileRepo = new IAgentProfileRepository() {
            @Override public Optional<AgentProfileAggregate> findById(String id) {
                return profiles.stream().filter(p -> id.equals(p.getId())).findFirst();
            }
            @Override public Optional<AgentProfileAggregate> findByCode(String code) {
                return profiles.stream().filter(p -> code.equals(p.getCode())).findFirst();
            }
            @Override public List<AgentProfileAggregate> findAll(AgentKind kind, Boolean enabledOnly) { return profiles; }
            @Override public List<AgentProfileAggregate> findVisible(String t, AgentKind k, Boolean e) { return profiles; }
            @Override public void save(AgentProfileAggregate p) {}
            @Override public void update(AgentProfileAggregate p) {}
            @Override public void deleteById(String id) {}
        };
        IAgentWorkspaceRepository wsRepo = new IAgentWorkspaceRepository() {
            @Override public Optional<AgentWorkspaceAggregate> findByTaskId(String taskId) {
                return workspaces.stream().filter(w -> taskId.equals(w.getTaskId())).findFirst();
            }
            @Override public Optional<AgentWorkspaceAggregate> findById(String id) {
                return workspaces.stream().filter(w -> id.equals(w.getId())).findFirst();
            }
            @Override public void save(AgentWorkspaceAggregate w) { workspaces.add(w); }
            @Override public void update(AgentWorkspaceAggregate w) {}
        };
        ITeamDelegationRepository delRepo = new ITeamDelegationRepository() {
            @Override public List<TeamDelegationEntity> findByTaskId(String taskId) {
                return delegations.stream().filter(d -> taskId.equals(d.getTaskId())).toList();
            }
            @Override public void save(TeamDelegationEntity d) { delegations.add(d); }
            @Override public void update(TeamDelegationEntity d) {}
        };
        IAgentTaskRepository taskRepo = new IAgentTaskRepository() {
            @Override public Optional<AgentTaskAggregate> findById(String id) { return Optional.of(task); }
            @Override public List<AgentTaskAggregate> findRecent(String t, String o, TaskStatus s, int l) { return List.of(task); }
            @Override public void save(AgentTaskAggregate t) {}
            @Override public void update(AgentTaskAggregate t) {}
        };
        IAgentStepRepository stepRepo = new IAgentStepRepository() {
            @Override public List<AgentStepEntity> findByTaskId(String taskId) { return List.of(); }
            @Override public int nextStepNo(String taskId) { return 1; }
            @Override public void save(AgentStepEntity step) {}
        };
        WorkspaceSandboxPort sandbox = new WorkspaceSandboxPort() {
            @Override public ProvisionedWorktree provisionWorktree(String taskId, String baseRef) {
                return new ProvisionedWorktree("/tmp/repo", "/tmp/wt/" + taskId, "agent/" + taskId, "HEAD");
            }
            @Override public List<WorkspaceFileEntry> listFiles(String w, String d) { return List.of(); }
            @Override public String readFile(String w, String p) { return ""; }
            @Override public void writeFile(String w, String p, String c) {}
            @Override public WorkspaceDiffResult gitDiff(String w, String b) {
                return new WorkspaceDiffResult("agent/x", "HEAD", 0, 0, 0, "", List.of());
            }
            @Override public SandboxCommandResult execCommand(String w, List<String> a, int t) {
                return new SandboxCommandResult("ok", 0, "", "", 1L, false);
            }
            @Override public void cleanupWorktree(String w, String b) {}
        };
        AgentEventPublisherPort eventPort = events::add;
        AgentWorkspaceCommandService wsCmd = new AgentWorkspaceCommandService(
                wsRepo, taskRepo, stepRepo, sandbox,
                new SandboxCommandPolicyService(), new PayloadOffloadDomainService(), eventPort);
        AcpDelegationPort acp = new AcpDelegationPort() {
            @Override public List<AcpBackendInfo> listBackends() { return List.of(); }
            @Override public AcpDelegateResult delegate(AcpDelegateRequest req) {
                return new AcpDelegateResult(req.backend(), req.memberThreadId(), true,
                        "Done by " + req.memberCode(), "{\"ok\":true}", 12L, 50, false, null);
            }
        };
        return new TeamOrchestrationService(
                profileRepo, delRepo, wsCmd, acp, eventPort,
                new PayloadOffloadDomainService(), new ObjectMapper());
    }
}
