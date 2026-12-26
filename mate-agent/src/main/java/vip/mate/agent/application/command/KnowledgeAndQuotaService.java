package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentTaskRepository;
import vip.mate.agent.domain.adapter.repository.IApprovalGateRepository;
import vip.mate.agent.domain.adapter.repository.IKnowledgeDocRepository;
import vip.mate.agent.domain.adapter.repository.ITenantQuotaRepository;
import vip.mate.agent.domain.model.aggregate.AgentTaskAggregate;
import vip.mate.agent.domain.model.aggregate.ApprovalGateAggregate;
import vip.mate.agent.domain.model.aggregate.TenantQuotaAggregate;
import vip.mate.agent.domain.model.entity.KnowledgeDocEntity;
import vip.mate.agent.domain.model.valobj.KnowledgeSearchHit;
import vip.mate.agent.domain.model.valobj.TenantAuditReport;
import vip.mate.agent.domain.service.KnowledgeSearchDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.types.enums.ApprovalStatus;
import vip.mate.agent.types.enums.TaskStatus;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class KnowledgeAndQuotaService {

    private final IKnowledgeDocRepository knowledgeRepository;
    private final ITenantQuotaRepository quotaRepository;
    private final IAgentTaskRepository taskRepository;
    private final IApprovalGateRepository approvalRepository;
    private final KnowledgeSearchDomainService searchService;

    public record CreateDocCommand(String title, String category, String tags, String content, String sourceRef) {}
    public record UpdateQuotaCommand(long dailyTokenLimit, long monthlyTokenLimit, int maxConcurrentTasks) {}

    public List<KnowledgeDocEntity> listDocs(String category) {
        return knowledgeRepository.findVisible(AgentAuthContext.currentTenantId(), category);
    }

    public List<KnowledgeSearchHit> search(String query, String category, int topK) {
        List<KnowledgeDocEntity> docs = knowledgeRepository.findVisible(AgentAuthContext.currentTenantId(), category);
        return searchService.search(docs, query, topK <= 0 ? 5 : topK);
    }

    @Transactional(rollbackFor = Exception.class)
    public KnowledgeDocEntity createDoc(CreateDocCommand cmd) {
        if (cmd.title() == null || cmd.title().isBlank() || cmd.content() == null || cmd.content().isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "title and content are required");
        }
        KnowledgeDocEntity doc = KnowledgeDocEntity.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .title(cmd.title().trim())
                .category(cmd.category() == null || cmd.category().isBlank() ? "runbook" : cmd.category().trim())
                .tags(cmd.tags() == null ? "" : cmd.tags().trim())
                .content(cmd.content().trim())
                .sourceRef(cmd.sourceRef())
                .enabled(1)
                .build();
        knowledgeRepository.save(doc);
        return doc;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDoc(String id) {
        KnowledgeDocEntity doc = knowledgeRepository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Knowledge doc not found"));
        String tenantId = AgentAuthContext.currentTenantId();
        if ("0".equals(doc.getTenantId()) && !"0".equals(tenantId)) {
            throw new BizException(AgentErrorCode.CANNOT_DELETE_BUILTIN.getCode(),
                    "Built-in global knowledge doc cannot be deleted by tenant");
        }
        if (doc.getTenantId() != null && !"0".equals(doc.getTenantId()) && !doc.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        knowledgeRepository.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public TenantQuotaAggregate getOrCreateQuota(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        return quotaRepository.findByTenantId(resolved).map(q -> {
            q.rolloverIfNeeded(LocalDate.now());
            return q;
        }).orElseGet(() -> {
            TenantQuotaAggregate created = TenantQuotaAggregate.defaultFor(SnowflakeUtil.newSnowflakeId(), resolved);
            quotaRepository.save(created);
            return created;
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public TenantQuotaAggregate updateQuota(UpdateQuotaCommand cmd) {
        TenantQuotaAggregate quota = getOrCreateQuota(AgentAuthContext.currentTenantId());
        quota.updateLimits(cmd.dailyTokenLimit(), cmd.monthlyTokenLimit(), cmd.maxConcurrentTasks());
        quotaRepository.update(quota);
        return quota;
    }

    @Transactional(rollbackFor = Exception.class)
    public void consumeTokens(String tenantId, int tokens) {
        if (tokens <= 0) return;
        TenantQuotaAggregate quota = getOrCreateQuota(tenantId);
        quota.consumeTokens(tokens, LocalDate.now());
        quotaRepository.update(quota);
    }

    @Transactional(rollbackFor = Exception.class)
    public void recordTaskCreated(String tenantId) {
        TenantQuotaAggregate quota = getOrCreateQuota(tenantId);
        quota.recordTaskCreated(LocalDate.now());
        quotaRepository.update(quota);
    }

    public TenantAuditReport buildAuditReport(String tenantId) {
        String resolved = tenantId == null || tenantId.isBlank() ? "0" : tenantId;
        TenantQuotaAggregate quota = getOrCreateQuota(resolved);
        List<AgentTaskAggregate> tasks = taskRepository.findRecent(resolved, null, null, 1000);
        long succeeded = tasks.stream().filter(t -> t.getStatus() == TaskStatus.SUCCEEDED).count();
        long failed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.FAILED || t.getStatus() == TaskStatus.ROLLED_BACK).count();
        List<ApprovalGateAggregate> approvals = approvalRepository.findByStatus(resolved, null);
        long approved = approvals.stream().filter(a -> a.getStatus() == ApprovalStatus.APPROVED
                || a.getStatus() == ApprovalStatus.APPROVED_SESSION).count();
        long rejected = approvals.stream().filter(a -> a.getStatus() == ApprovalStatus.REJECTED).count();
        return new TenantAuditReport(
                resolved, tasks.size(), succeeded, failed,
                approvals.size(), approved, rejected,
                quota.getTokensUsedToday() == null ? 0L : quota.getTokensUsedToday(),
                quota.getDailyTokenLimit() == null ? TenantQuotaAggregate.DEFAULT_DAILY_TOKEN_LIMIT : quota.getDailyTokenLimit(),
                quota.getTokensUsedMonth() == null ? 0L : quota.getTokensUsedMonth(),
                quota.getMonthlyTokenLimit() == null ? TenantQuotaAggregate.DEFAULT_MONTHLY_TOKEN_LIMIT : quota.getMonthlyTokenLimit()
        );
    }
}
