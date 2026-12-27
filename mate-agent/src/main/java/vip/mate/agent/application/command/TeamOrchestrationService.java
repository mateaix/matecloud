package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import vip.mate.agent.domain.adapter.port.AcpDelegationPort;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.AgentLlmPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.ITeamDelegationRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.domain.model.valobj.AcpDelegateRequest;
import vip.mate.agent.domain.model.valobj.AcpDelegateResult;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.LlmChatMessage;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.model.valobj.OffloadedPayload;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.types.enums.AcpBackendType;
import vip.mate.agent.types.enums.DelegationStatus;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Parallel team dispatcher implementing the Team-as-Agent model:
 * every delegated member runs with an isolated {@code memberThreadId}
 * checkpoint ({@code taskId::memberCode}) while sharing the task's
 * isolated Git worktree workspace.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeamOrchestrationService {

    private static final int DISPATCH_TIMEOUT_SECONDS = 60;

    private final IAgentProfileRepository profileRepository;
    private final ITeamDelegationRepository delegationRepository;
    private final AgentWorkspaceCommandService workspaceCommandService;
    private final AcpDelegationPort acpDelegationPort;
    private final AgentEventPublisherPort eventPublisher;
    private final PayloadOffloadDomainService offloadService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private AgentLlmPort llmPort;

    private final ExecutorService executor = Executors.newFixedThreadPool(4, new java.util.concurrent.ThreadFactory() {
        private final AtomicInteger seq = new AtomicInteger(1);
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "mate-agent-team-" + seq.getAndIncrement());
            t.setDaemon(true);
            return t;
        }
    });

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public List<TeamDelegationEntity> dispatchTeamParallel(AgentTaskAggregate task,
                                                           AgentProfileAggregate team,
                                                           String prompt,
                                                           AcpBackendType preferredBackend) {
        return dispatchTeamParallel(task, team, prompt, preferredBackend, null, null, true);
    }

    public List<TeamDelegationEntity> dispatchTeamParallel(AgentTaskAggregate task,
                                                           AgentProfileAggregate team,
                                                           String prompt,
                                                           AcpBackendType preferredBackend,
                                                           String overrideModelCode,
                                                           String extraContext,
                                                           boolean runToolsFirst) {
        AgentWorkspaceAggregate workspace = workspaceCommandService.ensureWorkspace(task, "HEAD");
        List<AgentProfileAggregate> targets = resolveTargetMembers(team, prompt);
        if (targets.isEmpty()) {
            return List.of();
        }
        AcpBackendType backend = preferredBackend == null ? AcpBackendType.BUILTIN : preferredBackend;

        // Snapshot records and member profiles on the caller thread before spawning worker threads.
        List<TeamDelegationEntity> delegations = new ArrayList<>();
        Map<String, AgentProfileAggregate> memberMap = new LinkedHashMap<>();
        for (AgentProfileAggregate member : targets) {
            String memberThreadId = task.getId() + "::" + member.getCode();
            TeamDelegationEntity entity = TeamDelegationEntity.builder()
                    .id(SnowflakeUtil.newSnowflakeId())
                    .tenantId(task.getTenantId())
                    .taskId(task.getId())
                    .teamAgentId(team.getId())
                    .memberAgentId(member.getId())
                    .memberCode(member.getCode())
                    .memberName(member.getName())
                    .memberThreadId(memberThreadId)
                    .workspaceId(workspace.getId())
                    .acpBackend(backend)
                    .prompt(prompt)
                    .status(DelegationStatus.RUNNING)
                    .latencyMs(0L)
                    .tokenCost(0)
                    .startedAt(LocalDateTime.now())
                    .build();
            delegationRepository.save(entity);
            delegations.add(entity);
            memberMap.put(member.getCode(), member);
            eventPublisher.publish(AgentStreamEvent.of(task.getId(), "team.member.started",
                    member.getId(), member.getName(),
                    Map.of("delegationId", entity.getId(),
                            "memberCode", member.getCode(),
                            "memberThreadId", memberThreadId,
                            "workspaceId", workspace.getId(),
                            "acpBackend", backend.name())));
        }

        String worktreePath = workspace.getWorktreePath();
        String taskId = task.getId();
        boolean needsOpsTools = runToolsFirst || hasOpsToolIntent(prompt);
        AgentLlmPort localLlm = this.llmPort;
        List<CompletableFuture<AcpDelegateResult>> futures = delegations.stream()
                .map(d -> {
                    AgentProfileAggregate member = memberMap.get(d.getMemberCode());
                    return CompletableFuture.supplyAsync(() -> {
                        AcpDelegateResult toolResult = needsOpsTools || backend != AcpBackendType.BUILTIN
                                ? acpDelegationPort.delegate(new AcpDelegateRequest(taskId, d.getMemberThreadId(),
                                d.getMemberCode(), d.getMemberName(), backend, worktreePath, prompt, 45))
                                : null;
                        if (backend == AcpBackendType.BUILTIN && localLlm != null && member != null) {
                            String memberCtx = buildMemberContext(extraContext, toolResult);
                            LlmChatResult llmRes = localLlm.chat(member, overrideModelCode, memberCtx,
                                    List.of(new LlmChatMessage("user", prompt)));
                            if (llmRes.live() && llmRes.content() != null && !llmRes.content().isBlank()) {
                                String combinedRaw = toolResult != null && toolResult.rawOutput() != null && !toolResult.rawOutput().isBlank()
                                        ? llmRes.content() + "\n\n---\n工具证据：\n" + toolResult.rawOutput()
                                        : llmRes.content();
                                long totalLatency = llmRes.latencyMs() + (toolResult == null ? 0L : toolResult.latencyMs());
                                int tokens = (int) Math.max(20, llmRes.totalTokens());
                                String shortSummary = llmRes.content().length() > 800
                                        ? llmRes.content().substring(0, 800) + "..."
                                        : llmRes.content();
                                return new AcpDelegateResult(backend, d.getMemberThreadId(), true,
                                        shortSummary, combinedRaw, totalLatency, tokens, false, null);
                            }
                        }
                        if (toolResult != null) {
                            return toolResult;
                        }
                        return acpDelegationPort.delegate(new AcpDelegateRequest(taskId, d.getMemberThreadId(),
                                d.getMemberCode(), d.getMemberName(), backend, worktreePath, prompt, 45));
                    }, executor)
                            .exceptionally(ex -> new AcpDelegateResult(backend, d.getMemberThreadId(),
                                    false, "Member execution failed: " + ex.getMessage(),
                                    ex.getMessage(), 0L, 20, false, null));
                })
                .toList();

        try {
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                    .get(DISPATCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("[mate-agent] parallel team dispatch wait interrupted/timed out for task {}: {}",
                    taskId, e.getMessage());
        }

        for (int i = 0; i < delegations.size(); i++) {
            TeamDelegationEntity d = delegations.get(i);
            CompletableFuture<AcpDelegateResult> f = futures.get(i);
            AcpDelegateResult result = f.isDone() && !f.isCompletedExceptionally()
                    ? f.getNow(null)
                    : new AcpDelegateResult(backend, d.getMemberThreadId(), false,
                            "Member delegation timed out after " + DISPATCH_TIMEOUT_SECONDS + "s",
                            "", DISPATCH_TIMEOUT_SECONDS * 1000L, 20, false, null);
            OffloadedPayload offloaded = offloadService.offload("acp_" + d.getMemberCode(), result.rawOutput());
            d.setAcpBackend(result.backend());
            d.setStatus(result.success() ? DelegationStatus.SUCCEEDED : DelegationStatus.FAILED);
            d.setResultSummary(result.summary());
            d.setArtifactJson(offloaded.artifactJson());
            d.setLatencyMs(result.latencyMs());
            d.setTokenCost(result.tokenCost());
            if (!result.success()) {
                d.setErrorMessage(result.summary());
            }
            d.setFinishedAt(LocalDateTime.now());
            delegationRepository.update(d);

            Map<String, Object> evtPayload = new LinkedHashMap<>();
            evtPayload.put("delegationId", d.getId());
            evtPayload.put("memberCode", d.getMemberCode());
            evtPayload.put("memberThreadId", d.getMemberThreadId());
            evtPayload.put("status", d.getStatus().name());
            evtPayload.put("acpBackend", d.getAcpBackend().name());
            evtPayload.put("latencyMs", d.getLatencyMs());
            evtPayload.put("summary", d.getResultSummary());
            eventPublisher.publish(AgentStreamEvent.of(taskId, "team.member.completed",
                    d.getMemberAgentId(), d.getMemberName(), evtPayload));
        }
        return delegations;
    }

    private List<AgentProfileAggregate> resolveTargetMembers(AgentProfileAggregate team, String prompt) {
        List<String> memberCodes = parseJsonList(team.getMemberIdsJson());
        List<AgentProfileAggregate> allMembers = new ArrayList<>();
        for (String code : memberCodes) {
            profileRepository.findByCode(code)
                    .filter(m -> !m.isTeam() && m.isEnabled())
                    .ifPresent(allMembers::add);
        }
        if (prompt == null || prompt.isBlank() || allMembers.isEmpty()) {
            return allMembers;
        }
        List<AgentProfileAggregate> mentioned = allMembers.stream()
                .filter(m -> prompt.contains("@" + m.getCode()))
                .toList();
        return mentioned.isEmpty() ? allMembers : mentioned;
    }

    private String buildMemberContext(String extraContext, AcpDelegateResult toolResult) {
        StringBuilder sb = new StringBuilder();
        sb.append("你是团队中的专业成员，请立足自己的岗位职责给出简洁、可执行的专业意见（不超过 400 字）。");
        if (extraContext != null && !extraContext.isBlank()) {
            sb.append("\n\n").append(extraContext.trim());
        }
        if (toolResult != null && toolResult.summary() != null && !toolResult.summary().isBlank()) {
            sb.append("\n\n## 只读工具探测结果\n").append(toolResult.summary());
        }
        return sb.toString();
    }

    private boolean hasOpsToolIntent(String prompt) {
        if (prompt == null) return false;
        String lower = prompt.toLowerCase();
        return lower.contains("巡检") || lower.contains("健康") || lower.contains("日志")
                || lower.contains("指标") || lower.contains("服务状态") || lower.contains("报错")
                || lower.contains("/status");
    }

    private List<String> parseJsonList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
