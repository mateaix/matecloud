package vip.mate.system.admin.trigger.event;

/**
 * Published after an admin's department membership changes or the admin is deleted
 * so ReBAC can maintain {@code dept:{deptId}#member@user:{adminId}} tuples (RFC-065 Phase 3).
 */
public record AdminDeptChangedEvent(
        String tenantId,
        String adminId,
        String oldDeptId,
        String newDeptId,
        Op op
) {
    public enum Op {
        UPSERT,
        DELETE
    }
}
