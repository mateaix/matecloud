package vip.mate.agent.domain.model.valobj;

public record TenantAuditReport(
        String tenantId,
        long totalTasks,
        long succeededTasks,
        long failedTasks,
        long totalApprovals,
        long approvedCount,
        long rejectedCount,
        long tokensUsedToday,
        long dailyTokenLimit,
        long tokensUsedMonth,
        long monthlyTokenLimit
) {
}
