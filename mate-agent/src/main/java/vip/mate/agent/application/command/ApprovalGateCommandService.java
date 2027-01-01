package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.AgentEventPublisherPort;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.model.valobj.AgentStreamEvent;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ImCallbackTokenSigner;
import vip.mate.agent.types.enums.TaskMode;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ApprovalGateCommandService {

    private final IApprovalGateRepository approvalRepository;
    private final IAgentTaskRepository taskRepository;
    private final IAgentProfileRepository profileRepository;
    private final AgentTaskCommandService taskCommandService;
    private final AgentEventPublisherPort eventPublisher;
    private final ImCallbackTokenSigner callbackTokenSigner;

    @Transactional(rollbackFor = Exception.class)
    public ApprovalGateAggregate approve(String approvalId, String comment, boolean sessionWide) {
        ApprovalGateAggregate gate = mustOwnGate(approvalId);
        gate.approve(AgentAuthContext.currentUserId(), comment, sessionWide);
        approvalRepository.update(gate);

        taskRepository.findById(gate.getTaskId()).ifPresent(task -> {
            profileRepository.findById(task.getAgentId()).ifPresent(profile -> {
                task.resumeAfterApproval();
                taskRepository.update(task);
                Map<String, Object> args = taskCommandService.parseJsonMap(gate.getPayloadJson());
                AgentStepEntity toolStep = taskCommandService.executeApprovedToolInternal(
                        task, profile, gate.getToolName(), gate.getRiskLevel(), args);
                boolean shouldResumeChat = task.getMode() == TaskMode.CHAT
                        || (gate.getToolName() != null && gate.getToolName().startsWith("mcp:"));
                if (!shouldResumeChat) {
                    task.succeed("已通过人工审批并执行工具 `" + gate.getToolName() + "`。");
                    taskRepository.update(task);
                }
                eventPublisher.publish(AgentStreamEvent.of(task.getId(), "approval.decided",
                        profile.getId(), profile.getName(),
                        Map.of("approvalId", gate.getId(), "status", gate.getStatus().name(),
                                "taskStatus", task.getStatus().name(),
                                "resuming", shouldResumeChat)));
                if (shouldResumeChat) {
                    taskCommandService.continueChatAfterApprovedTool(
                            task.getId(), gate.getId(), gate.getToolName(), toolStep, true);
                }
            });
        });
        return gate;
    }

    @Transactional(rollbackFor = Exception.class)
    public ApprovalGateAggregate reject(String approvalId, String comment) {
        ApprovalGateAggregate gate = mustOwnGate(approvalId);
        gate.reject(AgentAuthContext.currentUserId(), comment);
        approvalRepository.update(gate);

        taskRepository.findById(gate.getTaskId()).ifPresent(task -> {
            task.fail("Approval rejected: " + (comment == null || comment.isBlank() ? gate.getToolName() : comment));
            taskRepository.update(task);
            eventPublisher.publish(AgentStreamEvent.of(task.getId(), "approval.decided",
                    task.getAgentId(), task.getAgentCode(),
                    Map.of("approvalId", gate.getId(), "status", gate.getStatus().name(),
                            "taskStatus", task.getStatus().name())));
        });
        return gate;
    }

    @Transactional(rollbackFor = Exception.class)
    public ApprovalGateAggregate decideFromImCallback(String approvalId, String action,
                                                      String provider, String token, String comment) {
        String normalizedAction = action == null ? "" : action.trim().toLowerCase();
        if (!"approve".equals(normalizedAction) && !"reject".equals(normalizedAction)) {
            throw new BizException(AgentErrorCode.IM_CALLBACK_INVALID.getCode(), "Unsupported callback action");
        }
        if (callbackTokenSigner == null || !callbackTokenSigner.verify(token, approvalId, normalizedAction)) {
            throw new BizException(AgentErrorCode.IM_CALLBACK_INVALID);
        }
        ApprovalGateAggregate gate = approvalRepository.findById(approvalId)
                .orElseThrow(() -> new BizException(AgentErrorCode.APPROVAL_NOT_FOUND));
        String actor = "im:" + (provider == null || provider.isBlank() ? "card" : provider.trim().toLowerCase());
        if ("approve".equals(normalizedAction)) {
            gate.approve(actor, comment, false);
            approvalRepository.update(gate);
            taskRepository.findById(gate.getTaskId()).ifPresent(task -> {
                profileRepository.findById(task.getAgentId()).ifPresent(profile -> {
                    task.resumeAfterApproval();
                    taskRepository.update(task);
                    Map<String, Object> args = taskCommandService.parseJsonMap(gate.getPayloadJson());
                    AgentStepEntity toolStep = taskCommandService.executeApprovedToolInternal(
                            task, profile, gate.getToolName(), gate.getRiskLevel(), args);
                    boolean shouldResumeChat = task.getMode() == TaskMode.CHAT
                            || (gate.getToolName() != null && gate.getToolName().startsWith("mcp:"));
                    if (!shouldResumeChat) {
                        task.succeed("已通过 IM 审批 (" + actor + ") 并执行工具 `" + gate.getToolName() + "`。");
                        taskRepository.update(task);
                    }
                    eventPublisher.publish(AgentStreamEvent.of(task.getId(), "approval.decided",
                            profile.getId(), profile.getName(),
                            Map.of("approvalId", gate.getId(), "status", gate.getStatus().name(),
                                    "actor", actor, "taskStatus", task.getStatus().name(),
                                    "resuming", shouldResumeChat)));
                    if (shouldResumeChat) {
                        taskCommandService.continueChatAfterApprovedTool(
                                task.getId(), gate.getId(), gate.getToolName(), toolStep, true);
                    }
                });
            });
        } else {
            gate.reject(actor, comment);
            approvalRepository.update(gate);
            taskRepository.findById(gate.getTaskId()).ifPresent(task -> {
                task.fail("Rejected via IM (" + actor + "): " + (comment == null ? gate.getToolName() : comment));
                taskRepository.update(task);
                eventPublisher.publish(AgentStreamEvent.of(task.getId(), "approval.decided",
                        task.getAgentId(), task.getAgentCode(),
                        Map.of("approvalId", gate.getId(), "status", gate.getStatus().name(),
                                "actor", actor, "taskStatus", task.getStatus().name())));
            });
        }
        return gate;
    }

    private ApprovalGateAggregate mustOwnGate(String approvalId) {
        ApprovalGateAggregate gate = approvalRepository.findById(approvalId)
                .orElseThrow(() -> new BizException(AgentErrorCode.APPROVAL_NOT_FOUND));
        String tenantId = AgentAuthContext.currentTenantId();
        if (gate.getTenantId() != null && !gate.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return gate;
    }
}
