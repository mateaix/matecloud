package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.AgentProfileCommandService;
import vip.mate.agent.application.command.AgentTaskCommandService;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.AgentLlmPort;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.ToolGovernanceDomainService;
import vip.mate.agent.types.enums.AgentKind;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentCommandServiceReviewTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void teamDiagnosticAttributesToolStepsToMemberExpertNotHost() {
        AgentProfileAggregate ops = AgentProfileAggregate.create(
                "0", "ops-sre", "SRE Expert", AgentKind.EXPERT, AgentRoleType.OPS,
                HitlPolicy.AUTO, ToolRiskLevel.L2);
        ops.setId("exp-ops");

        AgentProfileAggregate coder = AgentProfileAggregate.create(
                "0", "coder-ddd", "DDD Coder", AgentKind.EXPERT, AgentRoleType.CODER,
                HitlPolicy.AUTO, ToolRiskLevel.L2);
        coder.setId("exp-coder");

        AgentProfileAggregate team = AgentProfileAggregate.create(
                "0", "sre-team", "SRE Team", AgentKind.TEAM, AgentRoleType.GENERAL,
                HitlPolicy.AUTO, ToolRiskLevel.L2);
        team.setId("team-sre");
        team.setMemberIdsJson("[\"coder-ddd\",\"ops-sre\"]");

        List<AgentStepEntity> savedSteps = new ArrayList<>();
        List<AgentStreamEvent> events = new ArrayList<>();
        AgentTaskCommandService service = buildTaskService(
                List.of(ops, coder, team), savedSteps, new ArrayList<>(), events);

        AgentTaskAggregate task = service.createTask(new AgentTaskCommandService.CreateTaskCommand(
                "sre-team", "Health check", "Check platform errors", TaskMode.AUTO, HitlPolicy.AUTO));

        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCEEDED);
        List<AgentStepEntity> toolSteps = savedSteps.stream()
                .filter(s -> s.getKind() == StepKind.TOOL_RESULT)
                .toList();
        assertThat(toolSteps).isNotEmpty();
        assertThat(toolSteps).allSatisfy(step -> {
            assertThat(step.getSpeakerAgentId()).isEqualTo("exp-ops");
            assertThat(step.getSpeakerName()).isEqualTo("SRE Expert");
        });
        AgentStepEntity finalSummary = savedSteps.get(savedSteps.size() - 1);
        assertThat(finalSummary.getSpeakerAgentId()).isEqualTo("team-sre");
        assertThat(finalSummary.getSpeakerName()).isEqualTo("SRE Team");
    }

    @Test
    void postMessageWhileWaitingForApprovalQueuesInsteadOfCrashing() {
        AgentProfileAggregate ops = AgentProfileAggregate.create(
                "0", "ops-sre", "SRE Expert", AgentKind.EXPERT, AgentRoleType.OPS,
                HitlPolicy.PLAN_FIRST, ToolRiskLevel.L2);
        ops.setId("exp-ops");

        List<AgentStepEntity> savedSteps = new ArrayList<>();
        List<ApprovalGateAggregate> approvals = new ArrayList<>();
        List<AgentStreamEvent> events = new ArrayList<>();
        AgentTaskCommandService service = buildTaskService(List.of(ops), savedSteps, approvals, events);

        AgentTaskAggregate task = service.createTask(new AgentTaskCommandService.CreateTaskCommand(
                "ops-sre", "Plan check", "Check health", TaskMode.PLAN, HitlPolicy.PLAN_FIRST));
        assertThat(task.getStatus()).isEqualTo(TaskStatus.WAITING_APPROVAL);

        // Plan wait + explicit gray trigger approves plan and pauses for L2 approval gate.
        service.postMessage(task.getId(), "请执行 mate-system 灰度切流");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.WAITING_APPROVAL);
        assertThat(approvals).hasSize(1);
        assertThat(approvals.get(0).getStatus()).isEqualTo(ApprovalStatus.PENDING);

        // Follow-up gray message while an approval gate is already pending must queue, not throw INVALID_TASK_STATE.
        service.postMessage(task.getId(), "顺便再发一次灰度切流");
        assertThat(approvals).hasSize(1);
        assertThat(events).anyMatch(e -> "message.queued".equals(e.type()));
    }

    @Test
    void deleteExpertReferencedByTeamIsRejected() {
        AgentProfileAggregate expert = AgentProfileAggregate.create(
                "0", "custom-ops", "Custom Ops", AgentKind.EXPERT, AgentRoleType.OPS,
                HitlPolicy.PLAN_FIRST, ToolRiskLevel.L1);
        expert.setId("exp-custom");

        AgentProfileAggregate team = AgentProfileAggregate.create(
                "0", "custom-team", "Custom Team", AgentKind.TEAM, AgentRoleType.GENERAL,
                HitlPolicy.PLAN_FIRST, ToolRiskLevel.L1);
        team.setId("team-custom");
        team.setMemberIdsJson("[\"custom-ops\",\"other-ops\"]");

        IAgentProfileRepository repo = inMemoryProfileRepo(List.of(expert, team));
        AgentProfileCommandService cmdService = new AgentProfileCommandService(repo, objectMapper);

        assertThatThrownBy(() -> cmdService.delete("exp-custom"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("custom-team");
    }

    @Test
    void chatModeSupportsFollowUpRenameRegenerateAndDelete() {
        AgentProfileAggregate expert = AgentProfileAggregate.create(
                "0", "dev-arch", "Arch Expert", AgentKind.EXPERT, AgentRoleType.ARCHITECT,
                HitlPolicy.PLAN_FIRST, ToolRiskLevel.L1);
        expert.setId("exp-arch");

        List<AgentStepEntity> savedSteps = new ArrayList<>();
        List<AgentStreamEvent> events = new ArrayList<>();
        List<String> deletedIds = new ArrayList<>();
        AgentTaskCommandService service = buildTaskServiceWithDelete(
                List.of(expert), savedSteps, new ArrayList<>(), events, deletedIds);

        AgentTaskAggregate task = service.createTask(new AgentTaskCommandService.CreateTaskCommand(
                "dev-arch", null, "解释 DDD 分层", TaskMode.CHAT, HitlPolicy.PLAN_FIRST));
        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCEEDED);

        // Follow-up on SUCCEEDED chat task reopens cleanly.
        service.postMessage(task.getId(), "再补充一个代码示例");
        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCEEDED);

        service.renameTask(task.getId(), "DDD 分层讨论");
        assertThat(task.getTitle()).isEqualTo("DDD 分层讨论");

        int beforeRegen = savedSteps.size();
        service.regenerateLastTurn(task.getId(), null);
        assertThat(savedSteps.size()).isGreaterThan(beforeRegen);

        // /help slash command responds cleanly without crashing.
        service.postMessage(task.getId(), "/help");
        assertThat(savedSteps).anyMatch(s -> "slash_help".equals(s.getToolName()));

        // Fork session creates an independent branch with copied history.
        AgentTaskAggregate branch = service.forkTask(task.getId(), null);
        assertThat(branch.getId()).isNotEqualTo(task.getId());
        assertThat(branch.getTitle()).startsWith("[分支]");
        assertThat(savedSteps.stream().filter(s -> branch.getId().equals(s.getTaskId())).count()).isGreaterThan(0);

        // Edit earlier step branches cleanly without mutating original history.
        String firstMsgId = savedSteps.stream()
                .filter(s -> task.getId().equals(s.getTaskId()) && s.getKind() == StepKind.MESSAGE)
                .findFirst().orElseThrow().getId();
        AgentTaskAggregate editedBranch = service.editAndResend(task.getId(), firstMsgId, "改写后的提问", null);
        assertThat(editedBranch.getId()).isNotEqualTo(task.getId());
        assertThat(savedSteps.stream()
                .anyMatch(s -> editedBranch.getId().equals(s.getTaskId())
                        && s.getContentSummary() != null
                        && s.getContentSummary().contains("改写后的提问"))).isTrue();

        // Markdown export contains title and transcript.
        String md = service.exportMarkdown(task.getId());
        assertThat(md).contains("# DDD 分层讨论");
        assertThat(md).contains("解释 DDD 分层");

        service.deleteTask(task.getId());
        assertThat(deletedIds).containsExactly(task.getId());
    }

    private AgentTaskCommandService buildTaskService(List<AgentProfileAggregate> profiles,
                                                     List<AgentStepEntity> savedSteps,
                                                     List<ApprovalGateAggregate> approvals,
                                                     List<AgentStreamEvent> events) {
        return buildTaskServiceWithDelete(profiles, savedSteps, approvals, events, new ArrayList<>());
    }

    private AgentTaskCommandService buildTaskServiceWithDelete(List<AgentProfileAggregate> profiles,
                                                               List<AgentStepEntity> savedSteps,
                                                               List<ApprovalGateAggregate> approvals,
                                                               List<AgentStreamEvent> events,
                                                               List<String> deletedIds) {
        IAgentProfileRepository profileRepo = inMemoryProfileRepo(profiles);
        List<AgentTaskAggregate> tasks = new ArrayList<>();
        IAgentTaskRepository taskRepo = new IAgentTaskRepository() {
            @Override public Optional<AgentTaskAggregate> findById(String id) {
                return tasks.stream().filter(t -> id.equals(t.getId())).findFirst();
            }
            @Override public List<AgentTaskAggregate> findRecent(String tenantId, String ownerId, TaskStatus status, int limit) {
                return tasks;
            }
            @Override public void save(AgentTaskAggregate task) { tasks.add(task); }
            @Override public void update(AgentTaskAggregate task) {}
            @Override public void deleteById(String id) {
                deletedIds.add(id);
                tasks.removeIf(t -> id.equals(t.getId()));
            }
        };
        IAgentStepRepository stepRepo = new IAgentStepRepository() {
            @Override public List<AgentStepEntity> findByTaskId(String taskId) {
                return savedSteps.stream().filter(s -> taskId.equals(s.getTaskId())).toList();
            }
            @Override public int nextStepNo(String taskId) {
                return (int) savedSteps.stream().filter(s -> taskId.equals(s.getTaskId())).count() + 1;
            }
            @Override public void save(AgentStepEntity step) { savedSteps.add(step); }
        };
        IApprovalGateRepository approvalRepo = new IApprovalGateRepository() {
            @Override public Optional<ApprovalGateAggregate> findById(String id) {
                return approvals.stream().filter(a -> id.equals(a.getId())).findFirst();
            }
            @Override public List<ApprovalGateAggregate> findByTaskId(String taskId) {
                return approvals.stream().filter(a -> taskId.equals(a.getTaskId())).toList();
            }
            @Override public List<ApprovalGateAggregate> findByStatus(String tenantId, ApprovalStatus status) {
                return approvals;
            }
            @Override public Set<String> findSessionApprovedTools(String taskId) { return Set.of(); }
            @Override public void save(ApprovalGateAggregate gate) { approvals.add(gate); }
            @Override public void update(ApprovalGateAggregate gate) {}
        };
        PlatformToolPort toolPort = new PlatformToolPort() {
            @Override public List<ToolDescriptor> listTools() { return List.of(); }
            @Override public Optional<ToolDescriptor> findTool(String name) {
                ToolRiskLevel level = "gateway_gray_apply".equals(name) ? ToolRiskLevel.L2 : ToolRiskLevel.L0;
                return Optional.of(new ToolDescriptor(name, "test", "desc", level, "{}", level == ToolRiskLevel.L2));
            }
            @Override public ToolExecutionResult invoke(String name, Map<String, Object> args) {
                return new ToolExecutionResult(name, true, "{\"ok\":true,\"data\":{\"status\":\"UP\"}}", 5L);
            }
        };
        AgentLlmPort llmPort = new AgentLlmPort() {
            @Override public String generatePlan(AgentProfileAggregate p, String goal) { return "1. Check"; }
            @Override public String summarizeEvidence(AgentProfileAggregate p, String prompt, String evidence) { return "Done"; }
        };
        AgentEventPublisherPort eventPort = events::add;
        return new AgentTaskCommandService(profileRepo, taskRepo, stepRepo, approvalRepo,
                toolPort, llmPort, eventPort, new PayloadOffloadDomainService(),
                new ToolGovernanceDomainService(), null, null, null, null, objectMapper);
    }

    private static IAgentProfileRepository inMemoryProfileRepo(List<AgentProfileAggregate> items) {
        List<AgentProfileAggregate> store = new ArrayList<>(items);
        return new IAgentProfileRepository() {
            @Override public Optional<AgentProfileAggregate> findById(String id) {
                return store.stream().filter(p -> id.equals(p.getId())).findFirst();
            }
            @Override public Optional<AgentProfileAggregate> findByCode(String code) {
                return store.stream().filter(p -> code.equals(p.getCode())).findFirst();
            }
            @Override public List<AgentProfileAggregate> findAll(AgentKind kind, Boolean enabledOnly) {
                return store.stream().filter(p -> kind == null || p.getKind() == kind).toList();
            }
            @Override public List<AgentProfileAggregate> findVisible(String tenantId, AgentKind kind, Boolean enabledOnly) {
                return findAll(kind, enabledOnly);
            }
            @Override public void save(AgentProfileAggregate profile) { store.add(profile); }
            @Override public void update(AgentProfileAggregate profile) {}
            @Override public void deleteById(String id) { store.removeIf(p -> id.equals(p.getId())); }
        };
    }
}
