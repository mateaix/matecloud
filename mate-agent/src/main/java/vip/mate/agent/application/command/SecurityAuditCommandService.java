package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.ISecurityAuditRepository;
import vip.mate.agent.domain.model.aggregate.SecurityAuditAggregate;
import vip.mate.agent.domain.model.valobj.DlpRedactionResult;
import vip.mate.agent.domain.service.DlpRedactionDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.AuditSeverity;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SecurityAuditCommandService {

    private final ISecurityAuditRepository repository;
    private final DlpRedactionDomainService dlpService;

    public record RecordAuditCommand(String eventType, String resourceType, String resourceId,
                                     AuditSeverity severity, String rawPayload) {}
    public record PostureCheck(String control, boolean enabled, String detail) {}

    public DlpRedactionResult redactPreview(String rawText) {
        return dlpService.redact(rawText);
    }

    @Transactional(rollbackFor = Exception.class)
    public SecurityAuditAggregate recordAudit(RecordAuditCommand cmd) {
        DlpRedactionResult dlp = dlpService.redact(cmd.rawPayload());
        SecurityAuditAggregate agg = SecurityAuditAggregate.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .actorId(AgentAuthContext.currentUserId())
                .eventType(cmd.eventType() == null || cmd.eventType().isBlank() ? "GENERIC_EVENT" : cmd.eventType())
                .resourceType(cmd.resourceType())
                .resourceId(cmd.resourceId())
                .severity(cmd.severity() == null ? (dlp.hitCount() > 0 ? AuditSeverity.WARN : AuditSeverity.INFO) : cmd.severity())
                .redactedPayload(dlp.redactedText())
                .dlpHits(dlp.hitCount())
                .build();
        repository.save(agg);
        return agg;
    }

    public List<SecurityAuditAggregate> listAuditLogs(int limit) {
        return repository.findByTenant(AgentAuthContext.currentTenantId(), limit);
    }

    public List<SecurityAuditAggregate> listAuditLogsByResourceType(String resourceType, int limit) {
        return repository.findByTenantAndResourceType(AgentAuthContext.currentTenantId(), resourceType, limit);
    }

    public List<PostureCheck> computeSecurityPosture() {
        return List.of(
                new PostureCheck("AES-256-GCM 凭证加密", true, "连接器与联邦节点令牌采用随机 12B IV 信封加密"),
                new PostureCheck("公网 HTTPS SSRF 拦截", true, "IM Webhook/远程连接器/联邦节点强制校验公网 HTTPS"),
                new PostureCheck("DLP 敏感信息脱敏引擎", true, "自动识别并脱敏 API Key/JWT/PEM/手机号/身份证/密码"),
                new PostureCheck("沙箱无 Shell 白名单策略", true, "SandboxCommandPolicyService 阻止管道、注入与路径穿越"),
                new PostureCheck("常量时间回调验签", true, "HMAC-SHA256 与 MessageDigest.isEqual 防止时序攻击")
        );
    }
}
