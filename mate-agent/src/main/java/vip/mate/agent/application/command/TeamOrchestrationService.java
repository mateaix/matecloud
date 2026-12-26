package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vip.mate.agent.domain.adapter.port.AcpDelegationPort;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.ITeamDelegationRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.domain.model.valobj.AcpDelegateRequest;
import vip.mate.agent.domain.model.valobj.AcpDelegateResult;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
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
 * Parallel team dispatcher implementing Octop's Team-as-Agent model:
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
        AgentWorkspaceAggregate workspace = workspaceCommandService.ensureWorkspace(task, "HEAD");
        List<AgentProfileAggregate> targets = resolveTargetMembers(team, prompt);
        if (targets.isEmpty()) {
            return List.of();
        }
        AcpBackendType backend = preferredBackend == null ? AcpBackendType.BUILTIN : preferredBackend;

        // Snapshot records on the caller thread before spawning worker threads (no RequestContextHolder access inside workers).
        List<TeamDelegationEntity> delegations = new ArrayList<>();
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
        List<CompletableFuture<AcpDelegateResult>> futures = delegations.stream()
                .map(d -> CompletableFuture.supplyAsync(() -> acpDelegationPort.delegate(
                        new AcpDelegateRequest(taskId, d.getMemberThreadId(), d.getMemberCode(),
                                d.getMemberName(), backend, worktreePath, prompt, 45)), executor)
                        .exceptionally(ex -> new AcpDelegateResult(backend, d.getMemberThreadId(),
                                false, "Member execution failed: " + ex.getMessage(),
                                ex.getMessage(), 0L, 20, false, null)))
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

    private List<String> parseJsonList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
