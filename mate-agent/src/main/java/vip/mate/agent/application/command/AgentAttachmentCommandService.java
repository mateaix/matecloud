package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentAttachmentRepository;
import vip.mate.agent.domain.model.aggregate.AgentAttachmentAggregate;
import vip.mate.agent.domain.service.AttachmentPolicyDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.AttachmentStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AgentAttachmentCommandService {

    private final IAgentAttachmentRepository repository;
    private final AttachmentPolicyDomainService policyService;

    public record RegisterAttachmentCommand(String taskId, String originalName, String mimeType,
                                            long sizeBytes, String sha256Hex) {}

    public List<AgentAttachmentAggregate> list(String taskId) {
        return repository.findByTenant(AgentAuthContext.currentTenantId(), taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public AgentAttachmentAggregate register(RegisterAttachmentCommand cmd) {
        String safeName = policyService.validateAndSanitize(
                cmd.originalName(), cmd.mimeType(), cmd.sizeBytes(), cmd.sha256Hex());
        String sha = cmd.sha256Hex().trim().toLowerCase(Locale.ROOT);
        String tenantId = AgentAuthContext.currentTenantId();
        var existing = repository.findByTenantAndSha(tenantId, sha);
        if (existing.isPresent()) {
            return existing.get();
        }
        AgentAttachmentAggregate agg = AgentAttachmentAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(tenantId)
                .taskId(cmd.taskId())
                .originalName(cmd.originalName())
                .safeName(safeName)
                .mimeType(cmd.mimeType().trim().toLowerCase(Locale.ROOT))
                .sizeBytes(cmd.sizeBytes())
                .sha256Hex(sha)
                .storagePath(policyService.buildInboundPath(safeName))
                .status(AttachmentStatus.READY)
                .build();
        repository.save(agg);
        return agg;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        AgentAttachmentAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Attachment not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        repository.deleteById(id);
    }
}
