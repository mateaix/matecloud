package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.AgentTaskCommandService;
import vip.mate.agent.application.command.TaskShareCommandService;
import vip.mate.agent.application.query.impl.AgentTaskQueryServiceImpl;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.AgentLlmPort;
import vip.mate.agent.domain.adapter.port.LlmStreamListener;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IAgentWorkspaceRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.adapter.repository.ITaskShareRepository;
import vip.mate.agent.domain.adapter.repository.ITeamDelegationRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.TaskShareAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.ToolGovernanceDomainService;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.base.exception.BizException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApprovalResumeSearchAndShareTest {

    @Test
    void approvalResumeFeedsToolResultBackToStreamingLlm() {
        AgentProfileAggregate profile = AgentProfileAggregate.builder()
                .id("p1").code("arch").name("架构师").hitlPolicy(HitlPolicy.AUTO).build();
        AgentTaskAggregate task = AgentTaskAggregate.create("t-resume", "0", "u1", "u1",
                profile, "Resume Test", "check deploy", TaskMode.CHAT, HitlPolicy.AUTO);
        task.pauseForApproval();
        task.resumeAfterApproval();

        IAgentTaskRepository taskRepo = mock(IAgentTaskRepository.class);
        IAgentProfileRepository profileRepo = mock(IAgentProfileRepository.class);
        IAgentStepRepository stepRepo = mock(IAgentStepRepository.class);
        AgentLlmPort llmPort = mock(AgentLlmPort.class);

        when(taskRepo.findById("t-resume")).thenReturn(Optional.of(task));
        when(profileRepo.findById("p1")).thenReturn(Optional.of(profile));
        when(stepRepo.findByTaskId("t-resume")).thenReturn(List.of());
        when(stepRepo.nextStepNo("t-resume")).thenReturn(1, 2);
        when(llmPort.chatWithToolsStream(any(), any(), anyString(), anyList(), anyList(), any(LlmStreamListener.class)))
                .thenReturn(new LlmChatResult("deepseek", "deepseek-chat", "已确认灰度发布正常完成。", "", 10, 12, 22, 80, true));

        AgentTaskCommandService svc = new AgentTaskCommandService(
                profileRepo, taskRepo, stepRepo, mock(IApprovalGateRepository.class),
                mock(PlatformToolPort.class), llmPort, mock(AgentEventPublisherPort.class),
                new PayloadOffloadDomainService(), new ToolGovernanceDomainService(),
                null, null, null, null, new ObjectMapper());

        AgentStepEntity toolStep = AgentStepEntity.builder()
                .id("s-tool").taskId("t-resume").kind(StepKind.TOOL_RESULT)
                .contentSummary("{\"deployed\":true}").build();

        svc.continueChatAfterApprovedTool("t-resume", "gate-1", "mcp:gh:deploy", toolStep, false);

        assertThat(task.getStatus()).isEqualTo(TaskStatus.SUCCEEDED);
        assertThat(task.getSummary()).contains("灰度发布正常完成");
        verify(llmPort).chatWithToolsStream(any(), any(), anyString(), anyList(), anyList(), any(LlmStreamListener.class));
        svc.shutdownExecutor();
    }

    @Test
    void globalSearchReturnsTaskAndStepSnippetsWithoutDuplicates() {
        AgentTaskAggregate t1 = AgentTaskAggregate.builder()
                .id("t1").tenantId("0").agentCode("sre").title("网关限流排查")
                .goal("检查 502 错误").summary("发现上游连接池打满").status(TaskStatus.SUCCEEDED)
                .createdAt(LocalDateTime.now()).build();
        AgentTaskAggregate t2 = AgentTaskAggregate.builder()
                .id("t2").tenantId("0").agentCode("ddd").title("订单领域建模")
                .goal("设计聚合根").status(TaskStatus.SUCCEEDED)
                .createdAt(LocalDateTime.now()).build();
        AgentStepEntity stepMatch = AgentStepEntity.builder()
                .id("s2").taskId("t2").kind(StepKind.MESSAGE)
                .contentSummary("此处也提到了上游连接池与熔断策略").createdAt(LocalDateTime.now()).build();

        IAgentTaskRepository taskRepo = mock(IAgentTaskRepository.class);
        IAgentStepRepository stepRepo = mock(IAgentStepRepository.class);
        when(taskRepo.searchByKeyword(anyString(), anyString(), anyInt())).thenReturn(List.of(t1));
        when(taskRepo.findRecent(anyString(), any(), any(), anyInt())).thenReturn(List.of(t1, t2));
        when(stepRepo.searchByTaskIdsAndKeyword(anyList(), anyString(), anyInt())).thenReturn(List.of(stepMatch));

        AgentTaskQueryServiceImpl query = new AgentTaskQueryServiceImpl(
                taskRepo, stepRepo, mock(IApprovalGateRepository.class),
                mock(IAgentWorkspaceRepository.class), mock(ITeamDelegationRepository.class));

        var hits = query.search("连接池", 10);
        assertThat(hits).hasSize(2);
        assertThat(hits.get(0).taskId()).isEqualTo("t1");
        assertThat(hits.get(0).snippet()).contains("连接池");
        assertThat(hits.get(1).taskId()).isEqualTo("t2");
        assertThat(hits.get(1).matchedStepId()).isEqualTo("s2");
    }

    @Test
    void shareLinksRedactSecretsExcludeRawToolsIncrementViewsAndEnforceRevoke() {
        List<TaskShareAggregate> shares = new ArrayList<>();
        ITaskShareRepository shareRepo = mock(ITaskShareRepository.class);
        doAnswer(inv -> { shares.add(inv.getArgument(0)); return null; }).when(shareRepo).save(any());
        doAnswer(inv -> null).when(shareRepo).update(any());
        when(shareRepo.findByToken(anyString())).thenAnswer(inv ->
                shares.stream().filter(s -> inv.getArgument(0).equals(s.getShareToken())).findFirst());
        when(shareRepo.findById(anyString())).thenAnswer(inv ->
                shares.stream().filter(s -> inv.getArgument(0).equals(s.getId())).findFirst());

        AgentProfileAggregate profile = AgentProfileAggregate.builder().id("p1").code("arch").name("架构师").build();
        AgentTaskAggregate task = AgentTaskAggregate.builder()
                .id("t-share").tenantId("0").ownerId("u1").agentId("p1").agentCode("arch")
                .title("排查 key sk-1234567890abcdefghij").status(TaskStatus.SUCCEEDED).build();

        IAgentTaskRepository taskRepo = mock(IAgentTaskRepository.class);
        IAgentStepRepository stepRepo = mock(IAgentStepRepository.class);
        IAgentProfileRepository profileRepo = mock(IAgentProfileRepository.class);
        AgentTaskCommandService taskCmd = mock(AgentTaskCommandService.class);

        when(taskCmd.mustOwn("t-share")).thenReturn(task);
        when(taskRepo.findById("t-share")).thenReturn(Optional.of(task));
        when(profileRepo.findById("p1")).thenReturn(Optional.of(profile));
        when(stepRepo.findByTaskId("t-share")).thenReturn(List.of(
                AgentStepEntity.builder().id("s1").speakerAgentId("p1").speakerName("架构师")
                        .kind(StepKind.MESSAGE).contentSummary("用户目标：帮我查密钥 sk-1234567890abcdefghij").build(),
                AgentStepEntity.builder().id("s2").speakerAgentId("p1").speakerName("架构师")
                        .kind(StepKind.TOOL_RESULT).contentSummary("RAW_INTERNAL_TOOL_SECRET").build(),
                AgentStepEntity.builder().id("s3").speakerAgentId("p1").speakerName("架构师")
                        .kind(StepKind.MESSAGE).contentSummary("已脱敏回复 sk-1234567890abcdefghij").build()
        ));

        TaskShareCommandService svc = new TaskShareCommandService(shareRepo, taskRepo, stepRepo, profileRepo, taskCmd);
        var created = svc.createShare("t-share", 24);
        assertThat(created.title()).doesNotContain("sk-1234567890abcdefghij");

        var snap = svc.getPublicSnapshot(created.shareToken());
        assertThat(snap.viewCount()).isEqualTo(1L);
        assertThat(snap.messages()).hasSize(2); // TOOL_RESULT excluded
        assertThat(snap.messages().get(0).role()).isEqualTo("user");
        assertThat(snap.messages().get(0).content()).doesNotContain("sk-1234567890abcdefghij").contains("[REDACTED_API_KEY]");
        assertThat(snap.messages().get(1).content()).doesNotContain("sk-1234567890abcdefghij");

        svc.revokeShare(created.id());
        assertThatThrownBy(() -> svc.getPublicSnapshot(created.shareToken()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("撤销");
    }
}
