package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import vip.mate.agent.application.command.AgentContextAssemblerService.AssembledContext;
import vip.mate.agent.application.command.AgentContextAssemblerService.TurnContextOptions;
import vip.mate.agent.application.command.AgentMemoryCommandService.CreateMemoryCommand;
import vip.mate.agent.application.command.ControlPlaneCommandService.ControlExecuteRequest;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.AgentLlmPort;
import vip.mate.agent.domain.adapter.port.ImApprovalNotifierPort;
import vip.mate.agent.domain.adapter.port.LlmStreamListener;
import vip.mate.agent.domain.adapter.port.PlatformToolPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.model.aggregate.AgentMemoryAggregate;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.aggregate.SkillPackageAggregate;
import vip.mate.agent.domain.model.entity.AgentSkillBindingEntity;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.entity.TeamDelegationEntity;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.ImApprovalNotification;
import vip.mate.agent.domain.model.valobj.LlmChatMessage;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.model.valobj.LlmToolCall;
import vip.mate.agent.domain.model.valobj.LlmToolDefinition;
import vip.mate.agent.domain.model.valobj.OffloadedPayload;
import vip.mate.agent.domain.model.valobj.ToolDescriptor;
import vip.mate.agent.domain.model.valobj.ToolExecutionResult;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.ToolGovernanceDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ImCallbackTokenSigner;
import vip.mate.agent.infrastructure.support.TaskCancellationRegistry;
import vip.mate.agent.types.enums.AcpBackendType;
import vip.mate.agent.types.enums.AgentRoleType;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.HitlPolicy;
import vip.mate.agent.types.enums.MemoryTier;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Orchestrates agent task creation, plan approval, governed tool calls,
 * content-vs-artifact payload offload, and SSE event publishing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentTaskCommandService {

    private final IAgentProfileRepository profileRepository;
    private final IAgentTaskRepository taskRepository;
    private final IAgentStepRepository stepRepository;
    private final IApprovalGateRepository approvalRepository;
    private final PlatformToolPort toolPort;
    private final AgentLlmPort llmPort;
    private final AgentEventPublisherPort eventPublisher;
    private final PayloadOffloadDomainService offloadService;
    private final ToolGovernanceDomainService governanceService;
    private final TeamOrchestrationService teamOrchestrationService;
    private final ImApprovalNotifierPort imNotifierPort;
    private final ImCallbackTokenSigner callbackTokenSigner;
    private final KnowledgeAndQuotaService knowledgeAndQuotaService;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private AgentContextAssemblerService contextAssembler;

    @Autowired(required = false)
    private AgentMemoryCommandService memoryService;

    @Autowired(required = false)
    private SkillPackageCommandService skillService;

    @Autowired(required = false)
    @Lazy
    private ControlPlaneCommandService controlPlaneService;

    @Autowired(required = false)
    private ConnectorCommandService connectorCommandService;

    @Autowired(required = false)
    private ConnectorRuntimeService connectorRuntimeService;

    @Autowired(required = false)
    private TaskCancellationRegistry cancellationRegistry;

    private final ExecutorService asyncExecutor = Executors.newVirtualThreadPerTaskExecutor();

    @PreDestroy
    public void shutdownExecutor() {
        asyncExecutor.shutdown();
        try {
            if (!asyncExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                asyncExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            asyncExecutor.shutdownNow();
        }
    }

    private static final Pattern HASH_TAG = Pattern.compile("#([\\p{L}0-9_-]{1,24})");
    private static final Pattern MCP_CALL_BLOCK = Pattern.compile("```mcp_call\\s*([\\s\\S]*?)```", Pattern.CASE_INSENSITIVE);

    public record CreateTaskCommand(
            String agentCode,
            String title,
            String goal,
            TaskMode mode,
            HitlPolicy hitlPolicy
    ) {}

    public record ToolInvocationOutcome(
            String status,
            AgentStepEntity step,
            ApprovalGateAggregate approvalGate
    ) {}

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate createTask(CreateTaskCommand cmd) {
        return createTask(cmd, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate createTask(CreateTaskCommand cmd, TurnContextOptions options) {
        if (cmd.goal() == null || cmd.goal().isBlank()) {
            throw new BizException(AgentErrorCode.EMPTY_MESSAGE);
        }
        AgentProfileAggregate profile = profileRepository.findByCode(cmd.agentCode())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        String taskId = SnowflakeUtil.newSnowflakeId();
        AgentTaskAggregate task = AgentTaskAggregate.create(
                taskId,
                AgentAuthContext.currentTenantId(),
                AgentAuthContext.currentUserId(),
                AgentAuthContext.currentUserName(),
                profile,
                cmd.title(),
                cmd.goal().trim(),
                cmd.mode(),
                cmd.hitlPolicy()
        );
        if (knowledgeAndQuotaService != null) {
            knowledgeAndQuotaService.recordTaskCreated(task.getTenantId());
        }
        taskRepository.save(task);
        String goalText = cmd.goal().trim();
        appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                null, "用户目标：" + goalText, null, "SUCCEEDED", 0L, 40);

        TurnContextOptions opts = options == null ? TurnContextOptions.empty() : options;
        if (handleSlashCommand(task, profile, goalText, opts)) {
            return task;
        }
        AssembledContext ctx = assembleAndRecordContext(task, profile, goalText, opts);
        if (task.getStatus() == TaskStatus.PLANNING) {
            String plan = llmPort.generatePlan(profile, opts.modelCode(), ctx.extraSystemContext(), task.getGoal());
            task.proposePlan(plan);
            taskRepository.update(task);
            appendStep(task, profile.getId(), profile.getName(), StepKind.PLAN, null, ToolRiskLevel.L0,
                    null, plan, null, "WAITING_APPROVAL", 120L, 180);
            publishTaskEvent(task, "plan.ready", profile.getId(), profile.getName(),
                    Map.of("planMarkdown", plan, "status", task.getStatus().name()));
        } else if (task.getMode() == TaskMode.CHAT) {
            executeChatTurn(task, profile, goalText, opts, ctx);
        } else {
            runDiagnosticSequence(task, profile, goalText, opts.modelCode(), ctx.extraSystemContext());
        }
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate approvePlan(String taskId) {
        AgentTaskAggregate task = mustOwn(taskId);
        AgentProfileAggregate profile = profileRepository.findById(task.getAgentId())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        task.approvePlan();
        taskRepository.update(task);
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", task.getStatus().name()));
        runDiagnosticSequence(task, profile, task.getGoal(), null, null);
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate postMessage(String taskId, String message) {
        return postMessage(taskId, message, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate postMessage(String taskId, String message, TurnContextOptions options) {
        if (message == null || message.isBlank()) {
            throw new BizException(AgentErrorCode.EMPTY_MESSAGE);
        }
        AgentTaskAggregate task = mustOwn(taskId);
        AgentProfileAggregate profile = profileRepository.findById(task.getAgentId())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        if (task.getStatus() == TaskStatus.SUCCEEDED) {
            task.reopenForFollowUp();
            taskRepository.update(task);
        } else if (task.getStatus().isTerminal()) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(), "Task is already finished: " + task.getStatus());
        }
        String text = message.trim();
        appendStep(task, AgentAuthContext.currentUserId(),
                AgentAuthContext.currentUserName() == null ? "User" : AgentAuthContext.currentUserName(),
                StepKind.MESSAGE, null, null, null, text, null, "SUCCEEDED", 0L, 30);

        TurnContextOptions opts = options == null ? TurnContextOptions.empty() : options;
        if (handleSlashCommand(task, profile, text, opts)) {
            return task;
        }

        // Trigger governed L2 approval demo when message explicitly mentions gray/限流/超时.
        String lower = text.toLowerCase();
        boolean grayTrigger = lower.contains("灰度") || lower.contains("gray") || lower.contains("切流");
        boolean rateLimitTrigger = lower.contains("限流") || lower.contains("ratelimit");
        boolean timeoutTrigger = lower.contains("超时") || lower.contains("timeout");
        boolean governedTrigger = grayTrigger || rateLimitTrigger || timeoutTrigger;
        boolean waitingApproval = task.getStatus() == TaskStatus.WAITING_APPROVAL;
        if (waitingApproval) {
            boolean hasPendingApproval = approvalRepository.findByTaskId(task.getId()).stream()
                    .anyMatch(g -> g.getStatus() == ApprovalStatus.PENDING);
            if (hasPendingApproval || !governedTrigger) {
                publishTaskEvent(task, "message.queued", profile.getId(), profile.getName(),
                        Map.of("content", hasPendingApproval
                                ? "当前任务存在待处理审批门禁，消息已记录。"
                                : "当前任务等待计划审批，消息已记录。"));
                return task;
            }
            // Plan approval wait + explicit L2 trigger: advance plan state before L2 approval pause.
            task.approvePlan();
            taskRepository.update(task);
        }

        if (governedTrigger) {
            AgentProfileAggregate executor = profile.isTeam()
                    ? resolveTeamMember(profile, AgentRoleType.DEPLOYER, AgentRoleType.OPS)
                    : profile;
            if (grayTrigger) {
                invokeGovernedTool(task, executor, "gateway_gray_apply",
                        Map.of("service", "mate-system", "version", "canary", "weight", 10),
                        "将 mate-system 的 10% 流量切至 canary 版本",
                        "将 mate-system canary 权重立即回退为 0%，并保留旧稳定副本 10 分钟");
            } else if (rateLimitTrigger) {
                invokeGovernedTool(task, executor, "gateway_ratelimit_apply",
                        Map.of("service", "mate-system", "key", "IP", "rate", 100, "interval", 1),
                        "为 mate-system 应用网关限流规则（IP 100 req/s）",
                        "关闭 mate-system 限流覆盖规则并恢复默认阈值");
            } else {
                invokeGovernedTool(task, executor, "gateway_timeout_apply",
                        Map.of("service", "mate-system", "connectTimeoutMs", 3000, "responseTimeoutMs", 15000),
                        "为 mate-system 应用网关超时覆盖规则（connect=3s, response=15s）",
                        "恢复 mate-system 网关全局默认超时配置");
            }
            return task;
        }

        AssembledContext ctx = assembleAndRecordContext(task, profile, text, opts);
        if (task.getMode() == TaskMode.CHAT) {
            executeChatTurn(task, profile, text, opts, ctx);
        } else {
            runDiagnosticSequence(task, profile, text, opts.modelCode(), ctx.extraSystemContext());
        }
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate renameTask(String taskId, String title) {
        AgentTaskAggregate task = mustOwn(taskId);
        task.rename(title);
        taskRepository.update(task);
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteTask(String taskId) {
        mustOwn(taskId);
        taskRepository.deleteById(taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate forkTask(String taskId, String upToStepId) {
        return forkTaskInternal(taskId, upToStepId, true);
    }

    private AgentTaskAggregate forkTaskInternal(String taskId, String upToStepId, boolean inclusive) {
        AgentTaskAggregate source = mustOwn(taskId);
        String newId = SnowflakeUtil.newSnowflakeId();
        String baseTitle = source.getTitle() == null ? "Session" : source.getTitle();
        String branchTitle = baseTitle.startsWith("[分支]") ? baseTitle : "[分支] " + baseTitle;
        if (branchTitle.length() > 80) {
            branchTitle = branchTitle.substring(0, 80);
        }
        AgentTaskAggregate branch = AgentTaskAggregate.builder()
                .id(newId)
                .tenantId(source.getTenantId())
                .ownerId(source.getOwnerId())
                .ownerName(source.getOwnerName())
                .agentId(source.getAgentId())
                .agentCode(source.getAgentCode())
                .agentKind(source.getAgentKind())
                .title(branchTitle)
                .goal(source.getGoal())
                .threadId(newId)
                .mode(source.getMode() == null ? TaskMode.CHAT : source.getMode())
                .hitlPolicy(source.getHitlPolicy())
                .status(TaskStatus.SUCCEEDED)
                .planMarkdown(source.getPlanMarkdown())
                .maxSteps(source.getMaxSteps() == null ? 80 : source.getMaxSteps())
                .currentStep(0)
                .maxRetries(source.getMaxRetries() == null ? 3 : source.getMaxRetries())
                .retryCount(0)
                .tokenBudget(source.getTokenBudget() == null ? 128000 : source.getTokenBudget())
                .tokensUsed(0)
                .summary(source.getSummary())
                .startedAt(java.time.LocalDateTime.now())
                .finishedAt(java.time.LocalDateTime.now())
                .build();
        taskRepository.save(branch);

        List<AgentStepEntity> sourceSteps = stepRepository.findByTaskId(taskId);
        int seq = 0;
        int tokens = 0;
        for (AgentStepEntity s : sourceSteps) {
            if (upToStepId != null && !upToStepId.isBlank() && upToStepId.equals(s.getId())) {
                if (!inclusive) break;
            }
            seq++;
            tokens += Math.max(0, s.getTokenCost() == null ? 0 : s.getTokenCost());
            AgentStepEntity copy = AgentStepEntity.builder()
                    .id(SnowflakeUtil.newSnowflakeId())
                    .taskId(newId)
                    .stepNo(seq)
                    .speakerAgentId(s.getSpeakerAgentId())
                    .speakerName(s.getSpeakerName())
                    .kind(s.getKind())
                    .toolName(s.getToolName())
                    .riskLevel(s.getRiskLevel())
                    .inputJson(s.getInputJson())
                    .contentSummary(s.getContentSummary())
                    .artifactJson(s.getArtifactJson())
                    .status(s.getStatus())
                    .latencyMs(s.getLatencyMs())
                    .tokenCost(s.getTokenCost())
                    .build();
            stepRepository.save(copy);
            if (upToStepId != null && !upToStepId.isBlank() && upToStepId.equals(s.getId())) {
                break;
            }
        }
        branch.setCurrentStep(seq);
        branch.setTokensUsed(Math.min(tokens, branch.getTokenBudget()));
        taskRepository.update(branch);
        return branch;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate editAndResend(String taskId, String stepId, String newMessage, TurnContextOptions options) {
        if (newMessage == null || newMessage.isBlank()) {
            throw new BizException(AgentErrorCode.EMPTY_MESSAGE);
        }
        if (stepId == null || stepId.isBlank()) {
            return postMessage(taskId, newMessage, options);
        }
        AgentTaskAggregate branch = forkTaskInternal(taskId, stepId, false);
        return postMessage(branch.getId(), newMessage, options);
    }

    public String exportMarkdown(String taskId) {
        AgentTaskAggregate task = mustOwn(taskId);
        List<AgentStepEntity> steps = stepRepository.findByTaskId(taskId);
        StringBuilder md = new StringBuilder();
        md.append("# ").append(task.getTitle()).append("\n\n");
        md.append("- 专家/团队: `").append(task.getAgentCode()).append("`\n");
        md.append("- 模式: `").append(task.getMode()).append("`\n");
        md.append("- 状态: `").append(task.getStatus()).append("`\n");
        md.append("- 步数: ").append(task.getCurrentStep()).append(" / ").append(task.getMaxSteps()).append("\n");
        md.append("- Token 消耗: ").append(task.getTokensUsed()).append("\n\n---\n\n");
        for (AgentStepEntity s : steps) {
            if (s.getKind() == StepKind.MESSAGE) {
                String speaker = s.getSpeakerName() == null ? s.getSpeakerAgentId() : s.getSpeakerName();
                String content = s.getContentSummary() == null ? "" : s.getContentSummary();
                md.append("### ").append(speaker).append("\n\n").append(content).append("\n\n");
            } else if (s.getKind() == StepKind.THOUGHT) {
                md.append("> **思考过程** (`").append(s.getToolName() == null ? "llm" : s.getToolName()).append("`)\n> ")
                        .append((s.getContentSummary() == null ? "" : s.getContentSummary()).replace("\n", "\n> "))
                        .append("\n\n");
            } else if (s.getKind() == StepKind.PLAN) {
                md.append("### 执行计划\n\n").append(s.getContentSummary() == null ? "" : s.getContentSummary()).append("\n\n");
            } else if (s.getKind() == StepKind.TOOL_RESULT) {
                md.append("- `[").append(s.getToolName()).append("]` ")
                        .append(s.getContentSummary() == null ? "" : s.getContentSummary()).append("\n");
            }
        }
        return md.toString().trim() + "\n";
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate regenerateLastTurn(String taskId, TurnContextOptions options) {
        AgentTaskAggregate task = mustOwn(taskId);
        AgentProfileAggregate profile = profileRepository.findById(task.getAgentId())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        List<AgentStepEntity> steps = stepRepository.findByTaskId(taskId);
        String lastUserMsg = "";
        for (int i = steps.size() - 1; i >= 0; i--) {
            AgentStepEntity s = steps.get(i);
            if (s.getKind() == StepKind.MESSAGE && isUserMessage(s, profile)) {
                String content = s.getContentSummary() == null ? "" : s.getContentSummary();
                lastUserMsg = content.startsWith("用户目标：")
                        ? content.substring("用户目标：".length()).trim()
                        : content.trim();
                break;
            }
        }
        if (lastUserMsg.isBlank()) {
            lastUserMsg = task.getGoal();
        }
        return postMessage(taskId, lastUserMsg, options);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate createTaskAsync(CreateTaskCommand cmd, TurnContextOptions options) {
        if (cmd.goal() == null || cmd.goal().isBlank()) {
            throw new BizException(AgentErrorCode.EMPTY_MESSAGE);
        }
        AgentProfileAggregate profile = profileRepository.findByCode(cmd.agentCode())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        String taskId = SnowflakeUtil.newSnowflakeId();
        AgentTaskAggregate task = AgentTaskAggregate.create(
                taskId,
                AgentAuthContext.currentTenantId(),
                AgentAuthContext.currentUserId(),
                AgentAuthContext.currentUserName(),
                profile,
                cmd.title(),
                cmd.goal().trim(),
                cmd.mode(),
                cmd.hitlPolicy()
        );
        if (knowledgeAndQuotaService != null) {
            knowledgeAndQuotaService.recordTaskCreated(task.getTenantId());
        }
        taskRepository.save(task);
        String goalText = cmd.goal().trim();
        appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                null, "用户目标：" + goalText, null, "SUCCEEDED", 0L, 40);

        TurnContextOptions opts = options == null ? TurnContextOptions.empty() : options;
        if (handleSlashCommand(task, profile, goalText, opts)) {
            return task;
        }
        AgentAuthContext.AuthSnapshot snap = AgentAuthContext.capture();
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", task.getStatus().name()));
        runAfterCommit(() -> asyncExecutor.submit(() -> executeTurnInBackground(taskId, profile.getId(), goalText, opts, snap)));
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate postMessageAsync(String taskId, String message, TurnContextOptions options) {
        if (message == null || message.isBlank()) {
            throw new BizException(AgentErrorCode.EMPTY_MESSAGE);
        }
        AgentTaskAggregate task = mustOwn(taskId);
        AgentProfileAggregate profile = profileRepository.findById(task.getAgentId())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        if (task.getStatus() == TaskStatus.SUCCEEDED) {
            task.reopenForFollowUp();
            taskRepository.update(task);
        } else if (task.getStatus().isTerminal()) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(), "Task is already finished: " + task.getStatus());
        }
        String text = message.trim();
        appendStep(task, AgentAuthContext.currentUserId(),
                AgentAuthContext.currentUserName() == null ? "User" : AgentAuthContext.currentUserName(),
                StepKind.MESSAGE, null, null, null, text, null, "SUCCEEDED", 0L, 30);

        TurnContextOptions opts = options == null ? TurnContextOptions.empty() : options;
        if (handleSlashCommand(task, profile, text, opts)) {
            return task;
        }
        String lower = text.toLowerCase();
        boolean governedTrigger = lower.contains("灰度") || lower.contains("gray") || lower.contains("切流")
                || lower.contains("限流") || lower.contains("ratelimit")
                || lower.contains("超时") || lower.contains("timeout");
        if (governedTrigger || task.getStatus() == TaskStatus.WAITING_APPROVAL || task.getMode() != TaskMode.CHAT) {
            // Keep governed L2 demo triggers, waiting-approval notices, and AUTO diagnostics inline
            return postMessageTail(task, profile, text, opts);
        }
        AgentAuthContext.AuthSnapshot snap = AgentAuthContext.capture();
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", task.getStatus().name()));
        runAfterCommit(() -> asyncExecutor.submit(() -> executeTurnInBackground(taskId, profile.getId(), text, opts, snap)));
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate regenerateLastTurnAsync(String taskId, TurnContextOptions options) {
        AgentTaskAggregate task = mustOwn(taskId);
        AgentProfileAggregate profile = profileRepository.findById(task.getAgentId())
                .orElseThrow(() -> new BizException(AgentErrorCode.PROFILE_NOT_FOUND));
        String lastUserMsg = findLastUserMessage(task, profile);
        return postMessageAsync(taskId, lastUserMsg, options);
    }

    /**
     * Resumes a chat turn after a human-approved tool (or MCP call) has executed,
     * feeding the real tool output back into the streaming LLM loop instead of stopping
     * with a static canned message.
     */
    public void continueChatAfterApprovedTool(String taskId, String approvalId, String toolName,
                                              AgentStepEntity toolStep, boolean async) {
        String outputSummary = toolStep == null || toolStep.getContentSummary() == null
                ? "" : toolStep.getContentSummary();
        String continuationPrompt = "[已通过人工审批并执行工具 `" + toolName + "`（审批单 " + approvalId
                + "），真实返回结果如下]:\n" + outputSummary
                + "\n\n请基于以上执行结果给出简洁准确的中文总结与后续建议，不要重复调用同一工具。";
        AgentAuthContext.AuthSnapshot snap = AgentAuthContext.capture();
        Runnable work = () -> AgentAuthContext.runWithSnapshot(snap, () -> {
            if (cancellationRegistry != null) {
                cancellationRegistry.register(taskId);
            }
            try {
                AgentTaskAggregate task = taskRepository.findById(taskId).orElse(null);
                if (task == null || task.getStatus().isTerminal()) {
                    return;
                }
                AgentProfileAggregate profile = profileRepository.findById(task.getAgentId()).orElse(null);
                if (profile == null) {
                    return;
                }
                TurnContextOptions opts = TurnContextOptions.empty();
                AssembledContext ctx = new AssembledContext(
                        "## 审批后自动续跑\n" + continuationPrompt,
                        "",
                        List.of(), List.of(), List.of(), List.of(), List.of()
                );
                executeChatTurn(task, profile, continuationPrompt, opts, ctx);
            } catch (Exception e) {
                log.warn("[mate-agent-approval] post-approval resume failed for {}: {}", taskId, e.getMessage());
                taskRepository.findById(taskId).ifPresent(t -> {
                    if (!t.getStatus().isTerminal()) {
                        t.succeed("已通过人工审批并执行工具 `" + toolName + "`（续跑摘要失败：" + e.getMessage() + "）。");
                        taskRepository.update(t);
                        publishTaskEvent(t, "task.status", t.getAgentId(), t.getAgentCode(),
                                Map.of("status", t.getStatus().name(), "summary", t.getSummary()));
                    }
                });
            } finally {
                if (cancellationRegistry != null) {
                    cancellationRegistry.clear(taskId);
                }
            }
        });
        if (async) {
            runAfterCommit(() -> asyncExecutor.submit(work));
        } else {
            work.run();
        }
    }

    private void executeTurnInBackground(String taskId, String profileId, String text,
                                         TurnContextOptions opts, AgentAuthContext.AuthSnapshot snap) {
        AgentAuthContext.runWithSnapshot(snap, () -> {
            if (cancellationRegistry != null) {
                cancellationRegistry.register(taskId);
            }
            try {
                AgentTaskAggregate task = taskRepository.findById(taskId).orElse(null);
                AgentProfileAggregate profile = profileRepository.findById(profileId).orElse(null);
                if (task == null || profile == null || task.getStatus().isTerminal()) {
                    return;
                }
                AssembledContext ctx = assembleAndRecordContext(task, profile, text, opts);
                if (task.getStatus() == TaskStatus.PLANNING) {
                    String plan = llmPort.generatePlan(profile, opts.modelCode(), ctx.extraSystemContext(), task.getGoal());
                    task.proposePlan(plan);
                    taskRepository.update(task);
                    appendStep(task, profile.getId(), profile.getName(), StepKind.PLAN, null, ToolRiskLevel.L0,
                            null, plan, null, "WAITING_APPROVAL", 120L, 180);
                    publishTaskEvent(task, "plan.ready", profile.getId(), profile.getName(),
                            Map.of("planMarkdown", plan, "status", task.getStatus().name()));
                } else if (task.getMode() == TaskMode.CHAT) {
                    executeChatTurn(task, profile, text, opts, ctx);
                } else {
                    runDiagnosticSequence(task, profile, text, opts.modelCode(), ctx.extraSystemContext());
                }
            } catch (Exception e) {
                log.warn("[mate-agent-stream] background turn failed for {}: {}", taskId, e.getMessage());
                taskRepository.findById(taskId).ifPresent(t -> {
                    if (!t.getStatus().isTerminal()) {
                        t.fail(e.getMessage() == null ? "Execution failed" : e.getMessage());
                        taskRepository.update(t);
                        publishTaskEvent(t, "task.status", t.getAgentId(), t.getAgentCode(),
                                Map.of("status", t.getStatus().name(), "error", t.getErrorMessage()));
                    }
                });
            } finally {
                if (cancellationRegistry != null) {
                    cancellationRegistry.clear(taskId);
                }
            }
        });
    }

    protected void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String findLastUserMessage(AgentTaskAggregate task, AgentProfileAggregate profile) {
        List<AgentStepEntity> steps = stepRepository.findByTaskId(task.getId());
        for (int i = steps.size() - 1; i >= 0; i--) {
            AgentStepEntity s = steps.get(i);
            if (s.getKind() == StepKind.MESSAGE && isUserMessage(s, profile)) {
                String content = s.getContentSummary() == null ? "" : s.getContentSummary();
                return content.startsWith("用户目标：")
                        ? content.substring("用户目标：".length()).trim()
                        : content.trim();
            }
        }
        return task.getGoal();
    }

    private AgentTaskAggregate postMessageTail(AgentTaskAggregate task, AgentProfileAggregate profile,
                                               String text, TurnContextOptions opts) {
        String lower = text.toLowerCase();
        boolean grayTrigger = lower.contains("灰度") || lower.contains("gray") || lower.contains("切流");
        boolean rateLimitTrigger = lower.contains("限流") || lower.contains("ratelimit");
        boolean timeoutTrigger = lower.contains("超时") || lower.contains("timeout");
        boolean governedTrigger = grayTrigger || rateLimitTrigger || timeoutTrigger;
        if (task.getStatus() == TaskStatus.WAITING_APPROVAL) {
            boolean hasPendingApproval = approvalRepository.findByTaskId(task.getId()).stream()
                    .anyMatch(g -> g.getStatus() == ApprovalStatus.PENDING);
            if (hasPendingApproval || !governedTrigger) {
                publishTaskEvent(task, "message.queued", profile.getId(), profile.getName(),
                        Map.of("content", hasPendingApproval
                                ? "当前任务存在待处理审批门禁，消息已记录。"
                                : "当前任务等待计划审批，消息已记录。"));
                return task;
            }
            task.approvePlan();
            taskRepository.update(task);
        }
        if (governedTrigger) {
            AgentProfileAggregate executor = profile.isTeam()
                    ? resolveTeamMember(profile, AgentRoleType.DEPLOYER, AgentRoleType.OPS)
                    : profile;
            if (grayTrigger) {
                invokeGovernedTool(task, executor, "gateway_gray_apply",
                        Map.of("service", "mate-system", "version", "canary", "weight", 10),
                        "将 mate-system 的 10% 流量切至 canary 版本",
                        "将 mate-system canary 权重立即回退为 0%，并保留旧稳定副本 10 分钟");
            } else if (rateLimitTrigger) {
                invokeGovernedTool(task, executor, "gateway_ratelimit_apply",
                        Map.of("service", "mate-system", "key", "IP", "rate", 100, "interval", 1),
                        "为 mate-system 应用网关限流规则（IP 100 req/s）",
                        "关闭 mate-system 限流覆盖规则并恢复默认阈值");
            } else {
                invokeGovernedTool(task, executor, "gateway_timeout_apply",
                        Map.of("service", "mate-system", "connectTimeoutMs", 3000, "responseTimeoutMs", 15000),
                        "为 mate-system 应用网关超时覆盖规则（connect=3s, response=15s）",
                        "恢复 mate-system 网关全局默认超时配置");
            }
            return task;
        }
        AssembledContext ctx = assembleAndRecordContext(task, profile, text, opts);
        if (task.getMode() == TaskMode.CHAT) {
            executeChatTurn(task, profile, text, opts, ctx);
        } else {
            runDiagnosticSequence(task, profile, text, opts.modelCode(), ctx.extraSystemContext());
        }
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentTaskAggregate cancel(String taskId) {
        AgentTaskAggregate task = mustOwn(taskId);
        if (cancellationRegistry != null) {
            cancellationRegistry.cancel(taskId);
        }
        task.cancel();
        taskRepository.update(task);
        publishTaskEvent(task, "task.status", task.getAgentId(), task.getAgentCode(),
                Map.of("status", task.getStatus().name()));
        return task;
    }

    @Transactional(rollbackFor = Exception.class)
    public ToolInvocationOutcome invokeGovernedTool(AgentTaskAggregate task, AgentProfileAggregate profile,
                                                    String toolName, Map<String, Object> args,
                                                    String approvalSummary, String rollbackPlan) {
        ToolDescriptor descriptor = toolPort.findTool(toolName)
                .orElseThrow(() -> new BizException(AgentErrorCode.TOOL_NOT_FOUND.getCode(), "Unknown tool: " + toolName));

        if (profile.isTeam() && AgentProfileAggregate.FORBIDDEN_TEAM_HOST_TOOLS.contains(toolName)) {
            throw new BizException(AgentErrorCode.TOOL_FORBIDDEN_FOR_ROLE.getCode(),
                    "Team host cannot execute tool: " + toolName);
        }

        Set<String> sessionApproved = approvalRepository.findSessionApprovedTools(task.getId());
        boolean needsApproval = governanceService.requiresApproval(
                descriptor.riskLevel(), task.getHitlPolicy(), toolName, sessionApproved);

        String argsJson = toJson(args);
        if (needsApproval) {
            task.pauseForApproval();
            taskRepository.update(task);
            AgentStepEntity step = appendStep(task, profile.getId(), profile.getName(),
                    StepKind.APPROVAL, toolName, descriptor.riskLevel(), argsJson,
                    approvalSummary == null ? "等待人工审批工具调用: " + toolName : approvalSummary,
                    null, "PENDING", 0L, 60);
            ApprovalGateAggregate gate = ApprovalGateAggregate.createPending(
                    SnowflakeUtil.newSnowflakeId(),
                    task.getTenantId(),
                    task.getId(),
                    step.getId(),
                    profile.getId(),
                    toolName,
                    descriptor.riskLevel(),
                    "审批请求：" + toolName + " (" + descriptor.riskLevel() + ")",
                    approvalSummary == null ? descriptor.description() : approvalSummary,
                    argsJson,
                    (rollbackPlan == null || rollbackPlan.isBlank())
                            ? "回退至上一稳定版本/权重 0%" : rollbackPlan
            );
            approvalRepository.save(gate);
            if (imNotifierPort != null && callbackTokenSigner != null) {
                try {
                    String approveTok = callbackTokenSigner.sign(gate.getId(), "approve", ImCallbackTokenSigner.DEFAULT_TTL_MS);
                    String rejectTok = callbackTokenSigner.sign(gate.getId(), "reject", ImCallbackTokenSigner.DEFAULT_TTL_MS);
                    imNotifierPort.sendApprovalCard(new ImApprovalNotification(
                            gate.getId(), task.getId(), toolName, descriptor.riskLevel().name(),
                            gate.getTitle(), gate.getSummary(), gate.getRollbackPlan(),
                            "/api/v1/agent/approvals/im-callback/card?approvalId=" + gate.getId() + "&action=approve&token=" + approveTok,
                            "/api/v1/agent/approvals/im-callback/card?approvalId=" + gate.getId() + "&action=reject&token=" + rejectTok));
                    publishTaskEvent(task, "approval.im_notified", profile.getId(), profile.getName(),
                            Map.of("approvalId", gate.getId()));
                } catch (Exception e) {
                    log.debug("[mate-agent] IM approval notification skipped: {}", e.getMessage());
                }
            }
            publishTaskEvent(task, "approval.required", profile.getId(), profile.getName(),
                    Map.of("approvalId", gate.getId(), "toolName", toolName,
                            "riskLevel", descriptor.riskLevel().name(),
                            "title", gate.getTitle(), "status", task.getStatus().name()));
            return new ToolInvocationOutcome("WAITING_APPROVAL", step, gate);
        }

        AgentStepEntity step = executeApprovedToolInternal(task, profile, toolName, descriptor.riskLevel(), args);
        return new ToolInvocationOutcome(step.getStatus(), step, null);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentStepEntity executeApprovedToolInternal(AgentTaskAggregate task, AgentProfileAggregate profile,
                                                       String toolName, ToolRiskLevel riskLevel,
                                                       Map<String, Object> args) {
        String argsJson = toJson(args);
        if (toolName != null && toolName.startsWith("mcp:") && connectorRuntimeService != null) {
            return executeMcpToolInternal(task, profile, toolName, riskLevel, args);
        }
        ToolExecutionResult result = toolPort.invoke(toolName, args);
        OffloadedPayload offloaded = offloadService.offload(toolName, result.rawPayload());
        int tokenCost = Math.max(20, (offloaded.contentSummary() == null ? 0 : offloaded.contentSummary().length()) / 4);
        AgentStepEntity step = appendStep(task, profile.getId(), profile.getName(),
                StepKind.TOOL_RESULT, toolName, riskLevel, argsJson,
                offloaded.contentSummary(), offloaded.artifactJson(),
                result.success() ? "SUCCEEDED" : "FAILED",
                result.latencyMs(), tokenCost);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stepId", step.getId());
        payload.put("toolName", toolName);
        payload.put("riskLevel", riskLevel == null ? "L0" : riskLevel.name());
        payload.put("contentSummary", offloaded.contentSummary());
        payload.put("offloaded", offloaded.offloaded());
        payload.put("latencyMs", result.latencyMs());
        publishTaskEvent(task, "tool.result", profile.getId(), profile.getName(), payload);
        return step;
    }

    private boolean handleSlashCommand(AgentTaskAggregate task, AgentProfileAggregate profile,
                                       String text, TurnContextOptions opts) {
        if (text.equalsIgnoreCase("/help")) {
            String reply = """
                    ### 可用快捷斜杠指令
                    - `/help` — 显示指令帮助清单
                    - `/plan <目标>` — 生成可执行计划并进入人工审批
                    - `/remember <内容> #标签` — 存入长期记忆（自动提取 `#标签`）
                    - `/memory` — 查看当前专家可见/置顶记忆
                    - `/skills` — 查看当前专家已绑定及可用技能包
                    - `/skill <skillCode> <问题>` — 临时挂载指定技能执行真实对话
                    - `/connectors` — 查看可用连接器、健康状态与缓存工具数
                    - `/mcp <连接器ID或名称> <工具名> [JSON参数]` — 调用 MCP 工具（L2 风险自动触发审批）
                    - `/ops <自然语言指令>` — 调用控制面自然语言操作
                    - `/status` — 触发平台只读巡检工具采集健康证据
                    """.trim();
            return completeWithSlashReply(task, profile, "slash_help", reply);
        }
        if (text.equalsIgnoreCase("/memory") || text.equalsIgnoreCase("/memories")) {
            if (memoryService == null) {
                return completeWithSlashReply(task, profile, "slash_memory", "记忆服务未启用。");
            }
            List<AgentMemoryAggregate> list = memoryService.list(profile.getCode(), null);
            if (list.isEmpty()) {
                return completeWithSlashReply(task, profile, "slash_memory",
                        "当前专家 `" + profile.getCode() + "` 暂无长期记忆，可用 `/remember <内容>` 快速沉淀。");
            }
            StringBuilder sb = new StringBuilder("### 当前专家长期记忆（最多展示 8 条）\n");
            int limit = Math.min(8, list.size());
            for (int i = 0; i < limit; i++) {
                AgentMemoryAggregate m = list.get(i);
                sb.append("- ").append(m.isPinned() ? "📌 " : "")
                        .append("`").append(m.getTier()).append("` **").append(m.getTitle()).append("**")
                        .append("（重要度 ").append(m.getImportance()).append("/10）\n");
            }
            return completeWithSlashReply(task, profile, "slash_memory", sb.toString().trim());
        }
        if (text.equalsIgnoreCase("/connectors") || text.equalsIgnoreCase("/mcp")) {
            if (connectorCommandService == null) {
                return completeWithSlashReply(task, profile, "slash_connectors", "连接器服务未启用。");
            }
            var list = connectorCommandService.listAccessibleAggregates();
            if (list.isEmpty()) {
                return completeWithSlashReply(task, profile, "slash_connectors",
                        "暂无已接入连接器，请前往「专家与团队 → 连接器」完成配置接入。");
            }
            StringBuilder sb = new StringBuilder("### 可用外部连接器清单\n");
            for (var c : list) {
                String statusIcon = c.isEnabled() ? "🟢" : "⚪";
                sb.append("- ").append(statusIcon).append(" **").append(c.getDisplayName() != null ? c.getDisplayName() : c.getName())
                        .append("** (`id=").append(c.getId()).append("`, `").append(c.getKind()).append("`, ")
                        .append(c.getTransportType()).append(")")
                        .append(c.isDefaultOpen() ? " · `默认挂载`" : "")
                        .append(" · 缓存工具 ").append(c.getCachedToolCount() == null ? 0 : c.getCachedToolCount()).append(" 个\n");
            }
            sb.append("\n使用 `/mcp <连接器ID或名称> <工具名> {\"参数\":\"值\"}` 可在对话中直接调试调用。");
            return completeWithSlashReply(task, profile, "slash_connectors", sb.toString().trim());
        }
        if (text.startsWith("/mcp ")) {
            return handleMcpSlashCommand(task, profile, text.substring("/mcp ".length()).trim());
        }
        if (text.equalsIgnoreCase("/skills")) {
            if (skillService == null) {
                return completeWithSlashReply(task, profile, "slash_skills", "技能服务未启用。");
            }
            List<AgentSkillBindingEntity> bound = skillService.listAgentSkills(profile.getCode());
            Set<String> boundCodes = new LinkedHashSet<>();
            for (AgentSkillBindingEntity b : bound) boundCodes.add(b.getSkillCode());
            List<SkillPackageAggregate> all = skillService.listSkills(null, null);
            StringBuilder sb = new StringBuilder("### 技能包清单\n");
            if (all.isEmpty()) {
                sb.append("暂无可用技能包。");
            } else {
                for (SkillPackageAggregate s : all) {
                    sb.append("- ").append(boundCodes.contains(s.getCode()) ? "✅ **[已绑定]** " : "▫️ ")
                            .append("**").append(s.getName()).append("** (`").append(s.getCode()).append("`)");
                    if (s.getDescription() != null && !s.getDescription().isBlank()) {
                        sb.append(" — ").append(s.getDescription());
                    }
                    sb.append("\n");
                }
            }
            return completeWithSlashReply(task, profile, "slash_skills", sb.toString().trim());
        }
        if (text.startsWith("/skill ")) {
            String rest = text.substring("/skill ".length()).trim();
            int sp = rest.indexOf(' ');
            if (sp > 0) {
                String skillCode = rest.substring(0, sp).trim();
                String prompt = rest.substring(sp + 1).trim();
                if (!skillCode.isBlank() && !prompt.isBlank()) {
                    List<String> mergedSkills = new ArrayList<>();
                    if (opts.skillCodes() != null) mergedSkills.addAll(opts.skillCodes());
                    if (!mergedSkills.contains(skillCode)) mergedSkills.add(skillCode);
                    TurnContextOptions mergedOpts = new TurnContextOptions(
                            opts.modelCode(), mergedSkills, opts.enableKnowledge(), opts.knowledgeCategory(),
                            opts.enableMemory(), opts.connectorIds(), opts.attachmentIds(), opts.attachmentContext(),
                            opts.projectCode(), opts.enableTools());
                    AssembledContext ctx = assembleAndRecordContext(task, profile, prompt, mergedOpts);
                    executeChatTurn(task, profile, prompt, mergedOpts, ctx);
                    return true;
                }
            }
        }
        if (text.startsWith("/remember ")) {
            String note = text.substring("/remember ".length()).trim();
            if (!note.isBlank() && memoryService != null) {
                Matcher matcher = HASH_TAG.matcher(note);
                Set<String> tags = new LinkedHashSet<>();
                tags.add("chat");
                while (matcher.find()) {
                    tags.add(matcher.group(1));
                }
                String title = note.length() > 36 ? note.substring(0, 36) : note;
                var mem = memoryService.create(new CreateMemoryCommand(
                        profile.getCode(), null, MemoryTier.SEMANTIC, title, note,
                        String.join(",", tags), 7));
                String reply = "已存入长期记忆（`SEMANTIC`）：**" + mem.getTitle() + "**\n标签：`"
                        + mem.getTags() + "`\n\n后续对话将自动按相关度召回此记忆。";
                return completeWithSlashReply(task, profile, "slash_remember", reply);
            }
        }
        if ((text.startsWith("/ops ") || text.startsWith("/control ")) && controlPlaneService != null) {
            String body = text.substring(text.indexOf(' ') + 1).trim();
            if (!body.isBlank()) {
                var op = controlPlaneService.execute(new ControlExecuteRequest(body, false));
                String reply = "控制面指令已受理（`" + op.getIntentAction() + "` · `" + op.getRiskLevel() + "` · `" + op.getStatus() + "`）：\n\n"
                        + op.getResultSummary();
                appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, "control_plane", op.getRiskLevel(),
                        null, reply, null, "SUCCEEDED", 15L, 25);
                task.succeed(reply);
                taskRepository.update(task);
                publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                        Map.of("status", task.getStatus().name(), "summary", reply));
                return true;
            }
        }
        if (text.startsWith("/plan ") && task.getMode() == TaskMode.CHAT) {
            String targetGoal = text.substring("/plan ".length()).trim();
            if (!targetGoal.isBlank()) {
                AssembledContext ctx = assembleAndRecordContext(task, profile, targetGoal, opts);
                String plan = llmPort.generatePlan(profile, opts.modelCode(), ctx.extraSystemContext(), targetGoal);
                task.proposePlan(plan);
                taskRepository.update(task);
                appendStep(task, profile.getId(), profile.getName(), StepKind.PLAN, null, ToolRiskLevel.L0,
                        null, plan, null, "WAITING_APPROVAL", 120L, 120);
                publishTaskEvent(task, "plan.ready", profile.getId(), profile.getName(),
                        Map.of("planMarkdown", plan, "status", task.getStatus().name()));
                return true;
            }
        }
        return false;
    }

    private boolean completeWithSlashReply(AgentTaskAggregate task, AgentProfileAggregate profile,
                                           String toolName, String reply) {
        appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, toolName, null,
                null, reply, null, "SUCCEEDED", 10L, 20);
        task.succeed(reply);
        taskRepository.update(task);
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", task.getStatus().name(), "summary", reply));
        return true;
    }

    private AssembledContext assembleAndRecordContext(AgentTaskAggregate task, AgentProfileAggregate profile,
                                                      String text, TurnContextOptions opts) {
        if (contextAssembler == null) {
            return AssembledContext.empty();
        }
        AssembledContext ctx = contextAssembler.assemble(profile.getCode(), task.getId(), text, opts);
        if (!ctx.activeSkillCodes().isEmpty()) {
            String summary = "已挂载 " + ctx.activeSkillCodes().size() + " 个技能：" + String.join("、", ctx.activeSkillCodes());
            String artifact = toJson(ctx.activeSkillCodes());
            appendStep(task, profile.getId(), profile.getName(), StepKind.TOOL_RESULT,
                    "skill_inject", ToolRiskLevel.L0, toJson(Map.of("skills", ctx.activeSkillCodes())),
                    summary, artifact, "SUCCEEDED", 4L, 10);
            publishTaskEvent(task, "tool.result", profile.getId(), profile.getName(),
                    Map.of("toolName", "skill_inject", "contentSummary", summary, "offloaded", true));
        }
        if (!ctx.knowledgeHits().isEmpty()) {
            String titles = ctx.knowledgeHits().stream().map(h -> "《" + h.title() + "》").reduce((a, b) -> a + "、" + b).orElse("");
            String summary = "命中 " + ctx.knowledgeHits().size() + " 篇知识库文档：" + titles;
            String artifact = toJson(ctx.knowledgeHits());
            appendStep(task, profile.getId(), profile.getName(), StepKind.TOOL_RESULT,
                    "knowledge_rag", ToolRiskLevel.L0, toJson(Map.of("query", text)),
                    summary, artifact, "SUCCEEDED", 12L, 30);
            publishTaskEvent(task, "tool.result", profile.getId(), profile.getName(),
                    Map.of("toolName", "knowledge_rag", "contentSummary", summary, "offloaded", true));
        }
        if (!ctx.memoryHits().isEmpty()) {
            String titles = ctx.memoryHits().stream().map(h -> h.title()).reduce((a, b) -> a + "、" + b).orElse("");
            String summary = "召回 " + ctx.memoryHits().size() + " 条历史记忆：" + titles;
            String artifact = toJson(ctx.memoryHits());
            appendStep(task, profile.getId(), profile.getName(), StepKind.TOOL_RESULT,
                    "memory_recall", ToolRiskLevel.L0, toJson(Map.of("query", text)),
                    summary, artifact, "SUCCEEDED", 8L, 20);
            publishTaskEvent(task, "tool.result", profile.getId(), profile.getName(),
                    Map.of("toolName", "memory_recall", "contentSummary", summary, "offloaded", true));
        }
        if (!ctx.activeConnectors().isEmpty()) {
            int totalTools = ctx.activeConnectors().stream().mapToInt(c -> c.toolCount()).sum();
            String names = ctx.activeConnectors().stream().map(c -> c.name()).reduce((a, b) -> a + "、" + b).orElse("");
            String summary = "已挂载 " + ctx.activeConnectors().size() + " 个连接器（" + totalTools + " 个 MCP 工具）：" + names;
            appendStep(task, profile.getId(), profile.getName(), StepKind.TOOL_RESULT,
                    "connector_inject", ToolRiskLevel.L0, toJson(Map.of("connectors", ctx.activeConnectorNames())),
                    summary, toJson(ctx.activeConnectors()), "SUCCEEDED", 2L, 12);
            publishTaskEvent(task, "tool.result", profile.getId(), profile.getName(),
                    Map.of("toolName", "connector_inject", "contentSummary", summary, "offloaded", true));
        }
        return ctx;
    }

    private void executeChatTurn(AgentTaskAggregate task, AgentProfileAggregate profile,
                                 String text, TurnContextOptions opts, AssembledContext ctx) {
        boolean needsOpsTools = Boolean.TRUE.equals(opts.enableTools()) || hasOpsDiagnosticIntent(text);
        if (profile.isTeam() && teamOrchestrationService != null) {
            String promptWithAttach = ctx.attachmentUserPrompt().isBlank() ? text : text + ctx.attachmentUserPrompt();
            List<TeamDelegationEntity> delegations = teamOrchestrationService.dispatchTeamParallel(
                    task, profile, promptWithAttach, AcpBackendType.BUILTIN,
                    opts.modelCode(), ctx.extraSystemContext(), needsOpsTools);
            if (!delegations.isEmpty()) {
                List<String> evidence = new ArrayList<>();
                for (TeamDelegationEntity d : delegations) {
                    String toolLabel = "acp_" + d.getAcpBackend().name().toLowerCase() + ":" + d.getMemberCode();
                    appendStep(task, d.getMemberAgentId(), d.getMemberName(), StepKind.TOOL_RESULT,
                            toolLabel, ToolRiskLevel.L0,
                            toJson(Map.of("memberThreadId", d.getMemberThreadId(),
                                    "workspaceId", d.getWorkspaceId() == null ? "" : d.getWorkspaceId())),
                            d.getResultSummary(), d.getArtifactJson(),
                            d.getStatus().name(), d.getLatencyMs(), d.getTokenCost());
                    evidence.add("- **" + d.getMemberName() + "** (`" + d.getMemberThreadId() + "`): " + d.getResultSummary());
                }
                String summary = llmPort.summarizeEvidence(profile, opts.modelCode(),
                        ctx.extraSystemContext(), text, String.join("\n", evidence));
                appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                        toJson(Map.of("model", opts.modelCode() == null ? "" : opts.modelCode(), "team", true)),
                        summary, null, "SUCCEEDED", 180L, 120);
                task.succeed(summary);
                taskRepository.update(task);
                publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                        Map.of("status", task.getStatus().name(), "summary", summary));
                return;
            }
        }

        String extraContext = ctx.extraSystemContext();
        if (needsOpsTools) {
            List<String> evidence = new ArrayList<>();
            String[] tools = {"platform_status", "service_list", "log_trace_search", "metric_query"};
            for (String toolName : tools) {
                Map<String, Object> args = "log_trace_search".equals(toolName)
                        ? Map.of("service", "mate-system", "limit", 25)
                        : Map.of("service", "mate-system");
                AgentStepEntity step = executeApprovedToolInternal(task, profile, toolName, ToolRiskLevel.L0, args);
                evidence.add("- `" + toolName + "`: " + step.getContentSummary());
            }
            extraContext = (extraContext == null || extraContext.isBlank() ? "" : extraContext + "\n\n")
                    + "## 本轮平台只读诊断证据\n" + String.join("\n", evidence);
        }

        // Build native LLM tool definitions for all allowlisted MCP connector tools
        List<LlmToolDefinition> nativeTools = new ArrayList<>();
        Map<String, String[]> toolAliasMap = new LinkedHashMap<>();
        int aliasIdx = 0;
        for (var ac : ctx.activeConnectors()) {
            for (var td : ac.toolDescriptors()) {
                if (nativeTools.size() >= 64) break;
                String safeName = buildSafeToolAlias(ac.kind(), td.name(), aliasIdx++);
                if (toolAliasMap.containsKey(safeName)) {
                    String suffix = "_" + aliasIdx;
                    safeName = (safeName.length() + suffix.length() <= 64 ? safeName : safeName.substring(0, 64 - suffix.length())) + suffix;
                }
                toolAliasMap.put(safeName, new String[]{ac.id(), td.name()});
                nativeTools.add(new LlmToolDefinition(
                        safeName,
                        "[" + ac.name() + " | " + td.riskLevel() + "] " + td.description(),
                        td.inputSchemaJson()
                ));
            }
        }

        List<LlmChatMessage> history = new ArrayList<>(buildChatHistory(task.getId(), profile, ctx.attachmentUserPrompt()));
        StreamDeltaEmitter deltaEmitter = new StreamDeltaEmitter(task, profile);
        LlmChatResult res = nativeTools.isEmpty()
                ? llmPort.chatWithToolsStream(profile, opts.modelCode(), extraContext, history, List.of(), deltaEmitter)
                : llmPort.chatWithToolsStream(profile, opts.modelCode(), extraContext, history, nativeTools, deltaEmitter);
        deltaEmitter.flush();
        if (isTaskCancelled(task.getId())) {
            finishCancelledTurn(task, profile, res.content(), res.reasoning());
            return;
        }
        int maxMcpHops = ctx.activeConnectors().isEmpty() ? 0 : 5;
        for (int hop = 0; hop < maxMcpHops; hop++) {
            if (isTaskCancelled(task.getId())) {
                finishCancelledTurn(task, profile, res.content(), res.reasoning());
                return;
            }
            if (res.hasToolCalls()) {
                history.add(LlmChatMessage.assistantToolCalls(res.content(), res.toolCalls()));
                for (LlmToolCall tc : res.toolCalls()) {
                    String[] mapped = toolAliasMap.get(tc.name());
                    String connId = mapped != null ? mapped[0] : "";
                    String remoteTool = mapped != null ? mapped[1] : tc.name();
                    if (connId.isBlank()) {
                        history.add(LlmChatMessage.toolResult(tc.id(), tc.name(),
                                "Error: unknown MCP tool alias " + tc.name()));
                        continue;
                    }
                    Map<String, Object> toolArgs = parseJsonMap(tc.argumentsJson());
                    publishTaskEvent(task, "mcp.tool.start", profile.getId(), profile.getName(),
                            Map.of("toolCallId", tc.id(), "connectorId", connId, "toolName", remoteTool));
                    ToolInvocationOutcome outcome = invokeMcpToolWithGovernance(task, profile, connId, remoteTool, toolArgs);
                    publishTaskEvent(task, "mcp.tool.finish", profile.getId(), profile.getName(),
                            Map.of("toolCallId", tc.id(), "connectorId", connId, "toolName", remoteTool,
                                    "status", outcome.status()));
                    if ("WAITING_APPROVAL".equals(outcome.status())) {
                        return;
                    }
                    String outputText = outcome.step() == null ? "" : outcome.step().getContentSummary();
                    history.add(LlmChatMessage.toolResult(tc.id(), tc.name(), outputText));
                }
                deltaEmitter.resetBuffers();
                res = llmPort.chatWithToolsStream(profile, opts.modelCode(), extraContext, history, nativeTools, deltaEmitter);
                deltaEmitter.flush();
                if (isTaskCancelled(task.getId())) {
                    finishCancelledTurn(task, profile, res.content(), res.reasoning());
                    return;
                }
                continue;
            }
            // Fallback compatibility for models returning fenced ```mcp_call JSON blocks
            Matcher m = MCP_CALL_BLOCK.matcher(res.content() == null ? "" : res.content());
            if (!m.find()) {
                break;
            }
            Map<String, Object> callSpec = parseJsonMap(m.group(1).trim());
            String connId = String.valueOf(callSpec.getOrDefault("connectorId", "")).trim();
            String remoteTool = String.valueOf(callSpec.getOrDefault("toolName", "")).trim();
            if (connId.isBlank() || remoteTool.isBlank()) {
                break;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> toolArgs = callSpec.get("arguments") instanceof Map<?, ?> rawMap
                    ? (Map<String, Object>) rawMap : Map.of();
            publishTaskEvent(task, "mcp.tool.start", profile.getId(), profile.getName(),
                    Map.of("connectorId", connId, "toolName", remoteTool));
            ToolInvocationOutcome outcome = invokeMcpToolWithGovernance(task, profile, connId, remoteTool, toolArgs);
            publishTaskEvent(task, "mcp.tool.finish", profile.getId(), profile.getName(),
                    Map.of("connectorId", connId, "toolName", remoteTool, "status", outcome.status()));
            if ("WAITING_APPROVAL".equals(outcome.status())) {
                return;
            }
            history.add(new LlmChatMessage("assistant", res.content()));
            history.add(new LlmChatMessage("user",
                    "[MCP 工具返回 `" + remoteTool + "`]:\n"
                            + (outcome.step() == null ? "" : outcome.step().getContentSummary())
                            + "\n请基于以上真实工具结果继续作答，不要重复调用同一工具。"));
            deltaEmitter.resetBuffers();
            res = nativeTools.isEmpty()
                    ? llmPort.chatWithToolsStream(profile, opts.modelCode(), extraContext, history, List.of(), deltaEmitter)
                    : llmPort.chatWithToolsStream(profile, opts.modelCode(), extraContext, history, nativeTools, deltaEmitter);
            deltaEmitter.flush();
            if (isTaskCancelled(task.getId())) {
                finishCancelledTurn(task, profile, res.content(), res.reasoning());
                return;
            }
        }
        if (res.reasoning() != null && !res.reasoning().isBlank()) {
            appendStep(task, profile.getId(), profile.getName(), StepKind.THOUGHT,
                    res.providerCode() + "/" + res.model(), ToolRiskLevel.L0,
                    null, res.reasoning(), null, "SUCCEEDED", 0L, 0);
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("providerCode", res.providerCode());
        meta.put("model", res.model());
        meta.put("promptTokens", res.promptTokens());
        meta.put("completionTokens", res.completionTokens());
        meta.put("totalTokens", res.totalTokens());
        meta.put("latencyMs", res.latencyMs());
        meta.put("live", res.live());
        int cost = (int) Math.min(Math.max(20L, res.totalTokens()), 20000L);
        appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                toJson(meta), res.content(), null, "SUCCEEDED", res.latencyMs(), cost);
        task.succeed(res.content());
        taskRepository.update(task);
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", task.getStatus().name(), "summary", res.content()));
    }

    private boolean isTaskCancelled(String taskId) {
        return cancellationRegistry != null && cancellationRegistry.isCancelled(taskId);
    }

    private void finishCancelledTurn(AgentTaskAggregate task, AgentProfileAggregate profile,
                                     String partialContent, String partialReasoning) {
        if (partialReasoning != null && !partialReasoning.isBlank()) {
            appendStep(task, profile.getId(), profile.getName(), StepKind.THOUGHT,
                    "cancelled", ToolRiskLevel.L0, null, partialReasoning, null, "CANCELLED", 0L, 0);
        }
        String text = (partialContent == null || partialContent.isBlank())
                ? "> *[已中止生成]*"
                : partialContent + "\n\n> *[已中止生成]*";
        appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                toJson(Map.of("cancelled", true)), text, null, "CANCELLED", 0L, 0);
        if (task.getStatus() != TaskStatus.CANCELLED && !task.getStatus().isTerminal()) {
            task.cancel();
            taskRepository.update(task);
        }
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", TaskStatus.CANCELLED.name()));
    }

    private final class StreamDeltaEmitter implements LlmStreamListener {
        private static final int BATCH_CHARS = 24;
        private static final long BATCH_MS = 35L;

        private final AgentTaskAggregate task;
        private final AgentProfileAggregate profile;
        private final StringBuilder thoughtBuf = new StringBuilder();
        private final StringBuilder contentBuf = new StringBuilder();
        private long lastThoughtFlush = System.currentTimeMillis();
        private long lastContentFlush = System.currentTimeMillis();

        StreamDeltaEmitter(AgentTaskAggregate task, AgentProfileAggregate profile) {
            this.task = task;
            this.profile = profile;
        }

        @Override
        public synchronized void onReasoningDelta(String delta) {
            if (delta == null || delta.isEmpty()) return;
            thoughtBuf.append(delta);
            long now = System.currentTimeMillis();
            if (thoughtBuf.length() >= BATCH_CHARS || now - lastThoughtFlush >= BATCH_MS) {
                flushThought(now);
            }
        }

        @Override
        public synchronized void onContentDelta(String delta) {
            if (delta == null || delta.isEmpty()) return;
            if (!thoughtBuf.isEmpty()) {
                flushThought(System.currentTimeMillis());
            }
            contentBuf.append(delta);
            long now = System.currentTimeMillis();
            if (contentBuf.length() >= BATCH_CHARS || now - lastContentFlush >= BATCH_MS) {
                flushContent(now);
            }
        }

        @Override
        public boolean isCancelled() {
            return isTaskCancelled(task.getId());
        }

        synchronized void flush() {
            long now = System.currentTimeMillis();
            flushThought(now);
            flushContent(now);
        }

        synchronized void resetBuffers() {
            flush();
        }

        private void flushThought(long now) {
            if (thoughtBuf.isEmpty()) return;
            String chunk = thoughtBuf.toString();
            thoughtBuf.setLength(0);
            lastThoughtFlush = now;
            publishTaskEvent(task, "thought.delta", profile.getId(), profile.getName(), Map.of("delta", chunk));
        }

        private void flushContent(long now) {
            if (contentBuf.isEmpty()) return;
            String chunk = contentBuf.toString();
            contentBuf.setLength(0);
            lastContentFlush = now;
            publishTaskEvent(task, "message.delta", profile.getId(), profile.getName(), Map.of("delta", chunk));
        }
    }

    private List<LlmChatMessage> buildChatHistory(String taskId, AgentProfileAggregate profile,
                                                  String attachmentUserPrompt) {
        List<AgentStepEntity> steps = stepRepository.findByTaskId(taskId);
        List<LlmChatMessage> all = new ArrayList<>();
        for (AgentStepEntity s : steps) {
            if (s.getKind() != StepKind.MESSAGE || s.getContentSummary() == null || s.getContentSummary().isBlank()) {
                continue;
            }
            if (isUserMessage(s, profile)) {
                String content = s.getContentSummary();
                if (content.startsWith("用户目标：")) {
                    content = content.substring("用户目标：".length()).trim();
                }
                all.add(new LlmChatMessage("user", content));
            } else {
                all.add(new LlmChatMessage("assistant", s.getContentSummary()));
            }
        }
        int start = Math.max(0, all.size() - 16);
        List<LlmChatMessage> recent = new ArrayList<>(all.subList(start, all.size()));
        if (attachmentUserPrompt != null && !attachmentUserPrompt.isBlank() && !recent.isEmpty()) {
            int last = recent.size() - 1;
            if ("user".equals(recent.get(last).role())) {
                recent.set(last, new LlmChatMessage("user", recent.get(last).content() + attachmentUserPrompt));
            }
        }
        return recent;
    }

    private String buildSafeToolAlias(String kind, String toolName, int idx) {
        String raw = (kind + "__" + toolName).replaceAll("[^A-Za-z0-9_-]", "_");
        if (raw.length() <= 60) {
            return raw;
        }
        return raw.substring(0, 52) + "_" + idx;
    }

    private boolean handleMcpSlashCommand(AgentTaskAggregate task, AgentProfileAggregate profile, String body) {
        if (connectorCommandService == null || connectorRuntimeService == null) {
            return completeWithSlashReply(task, profile, "slash_mcp", "连接器运行时未启用。");
        }
        String[] parts = body.split("\\s+", 3);
        if (parts.length < 2) {
            return completeWithSlashReply(task, profile, "slash_mcp",
                    "用法：`/mcp <连接器ID或名称> <工具名> [JSON参数]`，可先用 `/connectors` 查看可用连接器。");
        }
        String target = parts[0].trim();
        String toolName = parts[1].trim();
        Map<String, Object> args = parts.length >= 3 ? parseJsonMap(parts[2].trim()) : Map.of();
        ToolInvocationOutcome outcome = invokeMcpToolWithGovernance(task, profile, target, toolName, args);
        if ("WAITING_APPROVAL".equals(outcome.status())) {
            return true;
        }
        String reply = outcome.step() != null && "SUCCEEDED".equals(outcome.step().getStatus())
                ? "### MCP 工具调用成功 (`" + toolName + "`)\n\n" + outcome.step().getContentSummary()
                : "### MCP 工具调用失败 (`" + toolName + "`)\n\n" + (outcome.step() == null ? "未知错误" : outcome.step().getContentSummary());
        return completeWithSlashReply(task, profile, "slash_mcp", reply);
    }

    public ToolInvocationOutcome invokeMcpToolWithGovernance(AgentTaskAggregate task, AgentProfileAggregate profile,
                                                             String connectorIdOrName, String remoteToolName,
                                                             Map<String, Object> args) {
        var resolved = connectorCommandService.listAccessibleAggregates().stream()
                .filter(c -> c.getId().equals(connectorIdOrName)
                        || connectorIdOrName.equalsIgnoreCase(c.getName())
                        || connectorIdOrName.equalsIgnoreCase(c.getKind()))
                .findFirst()
                .orElse(null);
        if (resolved == null) {
            AgentStepEntity errStep = appendStep(task, profile.getId(), profile.getName(), StepKind.TOOL_RESULT,
                    "mcp:unknown:" + remoteToolName, ToolRiskLevel.L0, toJson(args),
                    "未找到可访问的连接器: " + connectorIdOrName, null, "FAILED", 0L, 0);
            return new ToolInvocationOutcome("FAILED", errStep, null);
        }
        ToolRiskLevel risk = ToolRiskLevel.L1;
        String descText = "外部 MCP 工具 " + remoteToolName;
        try {
            var tools = connectorRuntimeService.listTools(resolved.getId(), false);
            for (var t : tools) {
                if (t.name().equals(remoteToolName)) {
                    risk = ToolRiskLevel.valueOf(t.riskLevel());
                    if (t.description() != null && !t.description().isBlank()) {
                        descText = t.description();
                    }
                    break;
                }
            }
        } catch (Exception ignored) {
            String lower = remoteToolName.toLowerCase();
            if (lower.contains("delete") || lower.contains("drop") || lower.contains("exec") || lower.contains("deploy")) {
                risk = ToolRiskLevel.L2;
            }
        }
        String qualifiedTool = "mcp:" + resolved.getId() + ":" + remoteToolName;
        boolean needsApproval = (risk == ToolRiskLevel.L2)
                || (task.getHitlPolicy() == HitlPolicy.STRICT && risk != ToolRiskLevel.L0);
        String argsJson = toJson(args);
        if (needsApproval) {
            task.pauseForApproval();
            taskRepository.update(task);
            AgentStepEntity step = appendStep(task, profile.getId(), profile.getName(),
                    StepKind.APPROVAL, qualifiedTool, risk, argsJson,
                    "高风险 MCP 工具调用等待人工审批：" + resolved.getDisplayName() + " / " + remoteToolName,
                    null, "PENDING", 0L, 40);
            ApprovalGateAggregate gate = ApprovalGateAggregate.createPending(
                    SnowflakeUtil.newSnowflakeId(),
                    task.getTenantId(),
                    task.getId(),
                    step.getId(),
                    profile.getId(),
                    qualifiedTool,
                    risk,
                    "MCP 审批：" + resolved.getDisplayName() + " · " + remoteToolName,
                    descText,
                    argsJson,
                    "外部系统变更请在对应平台核查回滚"
            );
            approvalRepository.save(gate);
            publishTaskEvent(task, "approval.required", profile.getId(), profile.getName(),
                    Map.of("approvalId", gate.getId(), "toolName", qualifiedTool,
                            "riskLevel", risk.name(), "title", gate.getTitle(),
                            "status", task.getStatus().name()));
            return new ToolInvocationOutcome("WAITING_APPROVAL", step, gate);
        }
        AgentStepEntity step = executeMcpToolInternal(task, profile, qualifiedTool, risk, args);
        return new ToolInvocationOutcome(step.getStatus(), step, null);
    }

    private AgentStepEntity executeMcpToolInternal(AgentTaskAggregate task, AgentProfileAggregate profile,
                                                   String qualifiedTool, ToolRiskLevel riskLevel,
                                                   Map<String, Object> args) {
        String[] segments = qualifiedTool.split(":", 3);
        if (segments.length < 3) {
            return appendStep(task, profile.getId(), profile.getName(), StepKind.TOOL_RESULT,
                    qualifiedTool, riskLevel, toJson(args), "无效的 MCP 工具标识: " + qualifiedTool,
                    null, "FAILED", 0L, 0);
        }
        String connectorId = segments[1];
        String remoteTool = segments[2];
        var res = connectorRuntimeService.invokeTool(connectorId, remoteTool, args == null ? Map.of() : args);
        OffloadedPayload offloaded = offloadService.offload(qualifiedTool, res.output());
        int tokenCost = Math.max(15, (offloaded.contentSummary() == null ? 0 : offloaded.contentSummary().length()) / 4);
        AgentStepEntity step = appendStep(task, profile.getId(), profile.getName(),
                StepKind.TOOL_RESULT, qualifiedTool, riskLevel, toJson(args),
                offloaded.contentSummary(), offloaded.artifactJson(),
                res.success() ? "SUCCEEDED" : "FAILED", res.latencyMs(), tokenCost);
        publishTaskEvent(task, "tool.result", profile.getId(), profile.getName(),
                Map.of("stepId", step.getId(), "toolName", qualifiedTool,
                        "riskLevel", riskLevel == null ? "L1" : riskLevel.name(),
                        "contentSummary", offloaded.contentSummary() == null ? "" : offloaded.contentSummary(),
                        "redacted", res.redacted(), "latencyMs", res.latencyMs()));
        return step;
    }

    private boolean isUserMessage(AgentStepEntity s, AgentProfileAggregate profile) {
        String text = s.getContentSummary() == null ? "" : s.getContentSummary();
        if (text.startsWith("用户目标：")) {
            return true;
        }
        return profile.getId() != null && !profile.getId().equals(s.getSpeakerAgentId());
    }

    private boolean hasOpsDiagnosticIntent(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase();
        return lower.contains("巡检") || lower.contains("健康状态") || lower.contains("错误日志")
                || lower.contains("服务状态") || lower.contains("报错") || lower.contains("指标")
                || lower.contains("/status");
    }

    private void runDiagnosticSequence(AgentTaskAggregate task, AgentProfileAggregate profile,
                                       String prompt, String overrideModelCode, String extraSystemContext) {
        if (profile.isTeam() && teamOrchestrationService != null) {
            List<TeamDelegationEntity> delegations = teamOrchestrationService.dispatchTeamParallel(
                    task, profile, prompt, AcpBackendType.BUILTIN,
                    overrideModelCode, extraSystemContext, true);
            if (!delegations.isEmpty()) {
                List<String> evidence = new ArrayList<>();
                for (TeamDelegationEntity d : delegations) {
                    String toolLabel = "acp_" + d.getAcpBackend().name().toLowerCase() + ":" + d.getMemberCode();
                    appendStep(task, d.getMemberAgentId(), d.getMemberName(), StepKind.TOOL_RESULT,
                            toolLabel, ToolRiskLevel.L0,
                            toJson(Map.of("memberThreadId", d.getMemberThreadId(),
                                    "workspaceId", d.getWorkspaceId() == null ? "" : d.getWorkspaceId())),
                            d.getResultSummary(), d.getArtifactJson(),
                            d.getStatus().name(), d.getLatencyMs(), d.getTokenCost());
                    evidence.add("- **" + d.getMemberName() + "** (`" + d.getMemberThreadId() + "`): " + d.getResultSummary());
                }
                String summary = llmPort.summarizeEvidence(profile, overrideModelCode, extraSystemContext,
                        prompt, String.join("\n", evidence));
                appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                        null, summary, null, "SUCCEEDED", 180L, 260);
                task.succeed(summary);
                taskRepository.update(task);
                publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                        Map.of("status", task.getStatus().name(), "summary", summary));
                return;
            }
        }
        AgentProfileAggregate executor = profile.isTeam()
                ? resolveTeamMember(profile, AgentRoleType.OPS, AgentRoleType.TESTER)
                : profile;
        List<String> evidence = new ArrayList<>();
        String[] tools = {"platform_status", "service_list", "log_trace_search", "metric_query"};
        for (String toolName : tools) {
            if (executor.isTeam() && AgentProfileAggregate.FORBIDDEN_TEAM_HOST_TOOLS.contains(toolName)) {
                continue;
            }
            Map<String, Object> args = "log_trace_search".equals(toolName)
                    ? Map.of("service", "mate-system", "limit", 25)
                    : Map.of("service", "mate-system");
            AgentStepEntity step = executeApprovedToolInternal(task, executor, toolName, ToolRiskLevel.L0, args);
            evidence.add("- `" + toolName + "`: " + step.getContentSummary());
        }
        String summary = llmPort.summarizeEvidence(profile, overrideModelCode, extraSystemContext,
                prompt, String.join("\n", evidence));
        appendStep(task, profile.getId(), profile.getName(), StepKind.MESSAGE, null, null,
                null, summary, null, "SUCCEEDED", 180L, 260);
        task.succeed(summary);
        taskRepository.update(task);
        publishTaskEvent(task, "task.status", profile.getId(), profile.getName(),
                Map.of("status", task.getStatus().name(), "summary", summary));
    }

    private AgentProfileAggregate resolveTeamMember(AgentProfileAggregate team, AgentRoleType... preferredRoles) {
        List<String> memberCodes = parseJsonList(team.getMemberIdsJson());
        List<AgentProfileAggregate> resolved = new ArrayList<>();
        for (String code : memberCodes) {
            profileRepository.findByCode(code)
                    .filter(m -> !m.isTeam())
                    .ifPresent(resolved::add);
        }
        for (AgentRoleType role : preferredRoles) {
            for (AgentProfileAggregate m : resolved) {
                if (m.getRoleType() == role) {
                    return m;
                }
            }
        }
        return resolved.isEmpty() ? team : resolved.get(0);
    }

    private List<String> parseJsonList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private AgentStepEntity appendStep(AgentTaskAggregate task, String speakerId, String speakerName,
                                       StepKind kind, String toolName, ToolRiskLevel riskLevel,
                                       String inputJson, String contentSummary, String artifactJson,
                                       String status, long latencyMs, int tokenCost) {
        int stepNo = task.consumeStep(tokenCost);
        if (knowledgeAndQuotaService != null && tokenCost > 0) {
            knowledgeAndQuotaService.consumeTokens(task.getTenantId(), tokenCost);
        }
        taskRepository.update(task);
        AgentStepEntity step = AgentStepEntity.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .taskId(task.getId())
                .stepNo(stepNo)
                .speakerAgentId(speakerId)
                .speakerName(speakerName)
                .kind(kind)
                .toolName(toolName)
                .riskLevel(riskLevel)
                .inputJson(inputJson)
                .contentSummary(contentSummary)
                .artifactJson(artifactJson)
                .status(status)
                .latencyMs(latencyMs)
                .tokenCost(tokenCost)
                .build();
        stepRepository.save(step);
        return step;
    }

    private void publishTaskEvent(AgentTaskAggregate task, String type, String speakerId,
                                  String speakerName, Map<String, Object> payload) {
        eventPublisher.publish(AgentStreamEvent.of(task.getId(), type, speakerId, speakerName, payload));
    }

    public AgentTaskAggregate mustOwn(String taskId) {
        AgentTaskAggregate task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException(AgentErrorCode.TASK_NOT_FOUND));
        String userId = AgentAuthContext.currentUserId();
        String tenantId = AgentAuthContext.currentTenantId();
        if (task.getTenantId() != null && !task.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        if (task.getOwnerId() != null && userId != null && !task.getOwnerId().equals(userId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return task;
    }

    private String toJson(Object obj) {
        if (obj == null) return "{}";
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    public Map<String, Object> parseJsonMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }
}
