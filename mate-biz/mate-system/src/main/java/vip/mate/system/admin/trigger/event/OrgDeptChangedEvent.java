package vip.mate.system.admin.trigger.event;

/**
 * Published after a department row is created, updated, or deleted so ReBAC can
 * maintain {@code dept:{id}#parent@dept:{parentId}} tuples (RFC-065 Phase 3).
 */
public record OrgDeptChangedEvent(
        String tenantId,
        String deptId,
        String oldParentId,
        String newParentId,
        Op op
) {
    public enum Op {
        UPSERT,
        DELETE
    }
}
