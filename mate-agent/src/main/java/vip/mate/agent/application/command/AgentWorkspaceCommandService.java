package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.port.WorkspaceSandboxPort;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IAgentWorkspaceRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.AgentWorkspaceAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.domain.model.valobj.OffloadedPayload;
import vip.mate.agent.domain.model.valobj.SandboxCommandResult;
import vip.mate.agent.domain.model.valobj.WorkspaceDiffResult;
import vip.mate.agent.domain.model.valobj.WorkspaceFileEntry;
import vip.mate.agent.domain.service.PayloadOffloadDomainService;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;
import java.util.Map;

/**
 * Orchestrates isolated Git worktree workspaces, file/diff inspection,
 * allowlisted sandbox command execution, and human handoff transitions.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentWorkspaceCommandService {

    private final IAgentWorkspaceRepository workspaceRepository;
    private final IAgentTaskRepository taskRepository;
    private final IAgentStepRepository stepRepository;
    private final WorkspaceSandboxPort sandboxPort;
    private final SandboxCommandPolicyService policyService;
    private final PayloadOffloadDomainService offloadService;
    private final AgentEventPublisherPort eventPublisher;

    @Transactional(rollbackFor = Exception.class)
    public AgentWorkspaceAggregate ensureWorkspace(AgentTaskAggregate task, String baseRef) {
        return workspaceRepository.findByTaskId(task.getId()).orElseGet(() -> {
            String resolvedBase = (baseRef == null || baseRef.isBlank()) ? "HEAD" : baseRef.trim();
            WorkspaceSandboxPort.ProvisionedWorktree wt =
                    sandboxPort.provisionWorktree(task.getId(), resolvedBase);
            AgentWorkspaceAggregate ws = AgentWorkspaceAggregate.create(
                    SnowflakeUtil.newSnowflakeId(),
                    task.getTenantId(),
                    task.getId(),
                    wt.repoPath(),
                    wt.branchName(),
                    wt.baseRef()
            );
            ws.markReady(wt.worktreePath(), wt.branchName());
            workspaceRepository.save(ws);
            return ws;
        });
    }

    public AgentWorkspaceAggregate getOrProvision(String taskId, boolean provision) {
        AgentTaskAggregate task = mustOwnTask(taskId);
        if (provision) {
            return ensureWorkspace(task, "HEAD");
        }
        return workspaceRepository.findByTaskId(taskId).orElse(null);
    }

    public List<WorkspaceFileEntry> listFiles(String taskId, String relativeDir) {
        AgentWorkspaceAggregate ws = requireWorkspace(taskId);
        return sandboxPort.listFiles(ws.getWorktreePath(), relativeDir);
    }

    public String readFile(String taskId, String relativePath) {
        AgentWorkspaceAggregate ws = requireWorkspace(taskId);
        return sandboxPort.readFile(ws.getWorktreePath(), relativePath);
    }

    @Transactional(rollbackFor = Exception.class)
    public WorkspaceDiffResult getDiff(String taskId) {
        AgentWorkspaceAggregate ws = requireWorkspace(taskId);
        WorkspaceDiffResult diff = sandboxPort.gitDiff(ws.getWorktreePath(), ws.getBaseRef());
        if (diff.filesChanged() > 0) {
            ws.markDirty("+" + diff.insertions() + " -" + diff.deletions() + " (" + diff.filesChanged() + " files)");
            workspaceRepository.update(ws);
        }
        return diff;
    }

    @Transactional(rollbackFor = Exception.class)
    public SandboxCommandResult execCommand(String taskId, String rawCommand) {
        AgentTaskAggregate task = mustOwnTask(taskId);
        AgentWorkspaceAggregate ws = ensureWorkspace(task, "HEAD");
        List<String> args = policyService.tokenizeAndValidate(rawCommand);
        ToolRiskLevel risk = policyService.classifyCommand(args);
        if (risk == ToolRiskLevel.L2) {
            throw new BizException(AgentErrorCode.TOOL_REQUIRES_APPROVAL.getCode(),
                    "High-risk L2 command requires approval gate: " + rawCommand);
        }
        SandboxCommandResult result = sandboxPort.execCommand(ws.getWorktreePath(), args, 60);
        if (!task.getStatus().isTerminal()) {
            String combined = result.stdout().isBlank() ? result.stderr() : result.stdout();
            String json = "{\"ok\":" + (result.exitCode() == 0) + ",\"exitCode\":" + result.exitCode()
                    + ",\"command\":\"" + escapeJson(result.command()) + "\",\"data\":"
                    + "\"" + escapeJson(combined) + "\"}";
            OffloadedPayload offloaded = offloadService.offload("sandbox_exec", json);
            int stepNo = stepRepository.nextStepNo(task.getId());
            stepRepository.save(AgentStepEntity.builder()
                    .id(SnowflakeUtil.newSnowflakeId())
                    .taskId(task.getId())
                    .stepNo(stepNo)
                    .speakerAgentId(AgentAuthContext.currentUserId())
                    .speakerName(AgentAuthContext.currentUserName() == null ? "Sandbox" : AgentAuthContext.currentUserName())
                    .kind(StepKind.TOOL_RESULT)
                    .toolName("sandbox_exec")
                    .riskLevel(risk)
                    .inputJson("{\"command\":\"" + escapeJson(rawCommand) + "\"}")
                    .contentSummary(offloaded.contentSummary())
                    .artifactJson(offloaded.artifactJson())
                    .status(result.exitCode() == 0 && !result.timedOut() ? "SUCCEEDED" : "FAILED")
                    .latencyMs(result.durationMs())
                    .tokenCost(Math.max(10, Math.min(offloaded.contentSummary().length(), 800) / 4))
                    .build());
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentWorkspaceAggregate takeOver(String taskId, String note, String previewUrl) {
        AgentTaskAggregate task = mustOwnTask(taskId);
        AgentWorkspaceAggregate ws = ensureWorkspace(task, "HEAD");
        validatePreviewUrl(previewUrl);
        ws.takeOver(AgentAuthContext.currentUserId(), note, previewUrl);
        workspaceRepository.update(ws);
        eventPublisher.publish(AgentStreamEvent.of(task.getId(), "handoff.taken",
                AgentAuthContext.currentUserId(),
                AgentAuthContext.currentUserName() == null ? "User" : AgentAuthContext.currentUserName(),
                Map.of("workspaceId", ws.getId(),
                        "handoffStatus", ws.getHandoffStatus().name(),
                        "note", note == null ? "" : note)));
        return ws;
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentWorkspaceAggregate resumeFromHandoff(String taskId, String note) {
        AgentTaskAggregate task = mustOwnTask(taskId);
        AgentWorkspaceAggregate ws = requireWorkspace(taskId);
        ws.resumeToAgent(note);
        workspaceRepository.update(ws);
        if (!task.getStatus().isTerminal() && note != null && !note.isBlank()) {
            int stepNo = stepRepository.nextStepNo(task.getId());
            stepRepository.save(AgentStepEntity.builder()
                    .id(SnowflakeUtil.newSnowflakeId())
                    .taskId(task.getId())
                    .stepNo(stepNo)
                    .speakerAgentId(AgentAuthContext.currentUserId())
                    .speakerName(AgentAuthContext.currentUserName() == null ? "User" : AgentAuthContext.currentUserName())
                    .kind(StepKind.MESSAGE)
                    .contentSummary("人工交接回执：" + note.trim())
                    .status("SUCCEEDED")
                    .latencyMs(0L)
                    .tokenCost(20)
                    .build());
        }
        eventPublisher.publish(AgentStreamEvent.of(task.getId(), "handoff.resumed",
                AgentAuthContext.currentUserId(),
                AgentAuthContext.currentUserName() == null ? "User" : AgentAuthContext.currentUserName(),
                Map.of("workspaceId", ws.getId(),
                        "handoffStatus", ws.getHandoffStatus().name(),
                        "note", note == null ? "" : note)));
        return ws;
    }

    private AgentWorkspaceAggregate requireWorkspace(String taskId) {
        mustOwnTask(taskId);
        return workspaceRepository.findByTaskId(taskId)
                .orElseThrow(() -> new BizException(AgentErrorCode.WORKSPACE_NOT_FOUND));
    }

    public AgentTaskAggregate mustOwnTask(String taskId) {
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

    public static void validatePreviewUrl(String previewUrl) {
        if (previewUrl == null || previewUrl.isBlank()) {
            return;
        }
        String trimmed = previewUrl.trim();
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
            return;
        }
        if (trimmed.startsWith("http://localhost")
                || trimmed.startsWith("http://127.0.0.1")
                || trimmed.startsWith("https://localhost")
                || trimmed.startsWith("https://127.0.0.1")) {
            return;
        }
        throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                "Preview URL must be a relative path or localhost origin: " + trimmed);
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }
}
