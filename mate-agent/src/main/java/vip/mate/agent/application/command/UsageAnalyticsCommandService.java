package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IUsageLedgerRepository;
import vip.mate.agent.domain.model.entity.UsageLedgerEntry;
import vip.mate.agent.domain.model.valobj.UsageCostReport;
import vip.mate.agent.domain.service.UsageAnalyticsDomainService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class UsageAnalyticsCommandService {

    private final IUsageLedgerRepository repository;
    private final UsageAnalyticsDomainService analyticsService;

    public record RecordUsageCommand(String taskId, String agentCode, String modelName,
                                     long promptTokens, long completionTokens, String usageDate) {}

    @Transactional(rollbackFor = Exception.class)
    public UsageLedgerEntry record(RecordUsageCommand cmd) {
        long prompt = Math.max(0, cmd.promptTokens());
        long comp = Math.max(0, cmd.completionTokens());
        BigDecimal cost = analyticsService.estimateCostUsd(cmd.modelName(), prompt, comp);
        UsageLedgerEntry entry = UsageLedgerEntry.builder()
                .id(SnowflakeUtil.newSnowflakeId())
                .tenantId(AgentAuthContext.currentTenantId())
                .taskId(cmd.taskId())
                .agentCode(cmd.agentCode() == null || cmd.agentCode().isBlank() ? "unknown" : cmd.agentCode())
                .modelName(cmd.modelName() == null || cmd.modelName().isBlank() ? "default" : cmd.modelName())
                .promptTokens(prompt)
                .completionTokens(comp)
                .totalTokens(prompt + comp)
                .estimatedCostUsd(cost)
                .usageDate(cmd.usageDate() == null || cmd.usageDate().isBlank()
                        ? LocalDate.now().toString() : cmd.usageDate())
                .build();
        repository.save(entry);
        return entry;
    }

    public UsageCostReport summary() {
        return analyticsService.aggregate(repository.findByTenant(AgentAuthContext.currentTenantId(), 500));
    }

    public String exportCsv() {
        return analyticsService.exportCsv(repository.findByTenant(AgentAuthContext.currentTenantId(), 1000));
    }
}
