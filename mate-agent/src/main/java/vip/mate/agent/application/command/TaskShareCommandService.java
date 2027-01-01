package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.IAgentStepRepository;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.ITaskShareRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.TaskShareAggregate;
import vip.mate.agent.domain.model.entity.AgentStepEntity;
import vip.mate.agent.domain.service.DlpRedactionDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.StepKind;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

/**
 * Manages read-only, DLP-redacted shareable snapshot links for agent sessions.
 * Internal raw TOOL_RESULT and APPROVAL payloads are strictly excluded from public views.
 */
@Service
@RequiredArgsConstructor
public class TaskShareCommandService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final ITaskShareRepository shareRepository;
    private final IAgentTaskRepository taskRepository;
    private final IAgentStepRepository stepRepository;
    private final IAgentProfileRepository profileRepository;
    private final AgentTaskCommandService taskCommandService;
    private final DlpRedactionDomainService dlpService = new DlpRedactionDomainService();

    public record TaskShareView(
            String id,
            String taskId,
            String shareToken,
            String title,
            LocalDateTime expiresAt,
            boolean revoked,
            long viewCount,
            LocalDateTime createdAt
    ) {}

    public record SharedTaskMessage(
            String id,
            String role,
            String speaker,
            String kind,
            String content,
            LocalDateTime createdAt
    ) {}

    public record SharedTaskSnapshot(
            String title,
            String agentName,
            String status,
            LocalDateTime createdAt,
            LocalDateTime expiresAt,
            long viewCount,
            List<SharedTaskMessage> messages
    ) {}

    @Transactional(rollbackFor = Exception.class)
    public TaskShareView createShare(String taskId, Integer expireHours) {
        AgentTaskAggregate task = taskCommandService.mustOwn(taskId);
        byte[] buf = new byte[24];
        RANDOM.nextBytes(buf);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        String safeTitle = dlpService.redact(task.getTitle() == null ? "共享对话" : task.getTitle()).redactedText();
        TaskShareAggregate agg = TaskShareAggregate.create(
                SnowflakeUtil.newSnowflakeId(),
                task.getTenantId(),
                task.getId(),
                token,
                safeTitle,
                AgentAuthContext.currentUserId(),
                expireHours
        );
        shareRepository.save(agg);
        return toView(agg);
    }

    public List<TaskShareView> listShares(String taskId) {
        AgentTaskAggregate task = taskCommandService.mustOwn(taskId);
        return shareRepository.findByTenantAndTask(task.getTenantId(), task.getId()).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void revokeShare(String shareId) {
        TaskShareAggregate share = shareRepository.findById(shareId)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "分享链接不存在"));
        String tenantId = AgentAuthContext.currentTenantId();
        if (share.getTenantId() != null && !share.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        taskCommandService.mustOwn(share.getTaskId());
        share.revoke();
        shareRepository.update(share);
    }

    @Transactional(rollbackFor = Exception.class)
    public SharedTaskSnapshot getPublicSnapshot(String token) {
        if (token == null || token.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "无效的分享令牌");
        }
        TaskShareAggregate share = shareRepository.findByToken(token.trim())
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "分享链接不存在或已失效"));
        if (share.isRevoked()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "该分享链接已被撤销");
        }
        if (share.isExpired(LocalDateTime.now())) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "该分享链接已过期");
        }
        AgentTaskAggregate task = taskRepository.findById(share.getTaskId())
                .orElseThrow(() -> new BizException(AgentErrorCode.TASK_NOT_FOUND));
        AgentProfileAggregate profile = profileRepository.findById(task.getAgentId()).orElse(null);
        String agentName = profile != null ? profile.getName() : task.getAgentCode();

        share.incrementViews();
        shareRepository.update(share);

        List<AgentStepEntity> steps = stepRepository.findByTaskId(task.getId());
        List<SharedTaskMessage> messages = steps.stream()
                .filter(s -> s.getKind() == StepKind.MESSAGE || s.getKind() == StepKind.THOUGHT)
                .map(s -> {
                    String raw = s.getContentSummary() == null ? "" : s.getContentSummary();
                    boolean isUser = raw.startsWith("用户目标：")
                            || (s.getKind() == StepKind.MESSAGE
                            && profile != null && profile.getId() != null
                            && !profile.getId().equals(s.getSpeakerAgentId()));
                    String display = raw.startsWith("用户目标：")
                            ? raw.substring("用户目标：".length()).trim() : raw;
                    String redacted = dlpService.redact(display).redactedText();
                    String speaker = isUser ? "用户" : (s.getSpeakerName() == null ? agentName : s.getSpeakerName());
                    return new SharedTaskMessage(
                            s.getId(),
                            isUser ? "user" : "assistant",
                            speaker,
                            s.getKind().name(),
                            redacted,
                            s.getCreatedAt()
                    );
                })
                .toList();

        return new SharedTaskSnapshot(
                dlpService.redact(share.getTitle()).redactedText(),
                agentName,
                task.getStatus() == null ? "" : task.getStatus().name(),
                share.getCreatedAt(),
                share.getExpiresAt(),
                share.getViewCount() == null ? 0L : share.getViewCount(),
                messages
        );
    }

    private TaskShareView toView(TaskShareAggregate s) {
        return new TaskShareView(
                s.getId(),
                s.getTaskId(),
                s.getShareToken(),
                s.getTitle(),
                s.getExpiresAt(),
                s.isRevoked(),
                s.getViewCount() == null ? 0L : s.getViewCount(),
                s.getCreatedAt()
        );
    }
}
