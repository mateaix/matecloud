package vip.mate.agent.domain.model.valobj;

public record ImApprovalNotification(
        String approvalId,
        String taskId,
        String toolName,
        String riskLevel,
        String title,
        String summary,
        String rollbackPlan,
        String approveUrl,
        String rejectUrl
) {
}
