package vip.mate.system.authz.trigger.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vip.mate.system.admin.trigger.event.AdminDeptChangedEvent;
import vip.mate.system.admin.trigger.event.OrgDeptChangedEvent;
import vip.mate.system.authz.application.command.AuthzOrgSyncService;

/**
 * Listens to organization/admin department change events after commit and
 * keeps ReBAC {@code dept#parent} / {@code dept#member} tuples synchronized.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "mate.rebac", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class AuthzOrgSyncListener {

    private final AuthzOrgSyncService orgSyncService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeptChanged(OrgDeptChangedEvent event) {
        try {
            orgSyncService.syncDeptHierarchy(
                    event.tenantId(), event.deptId(), event.oldParentId(), event.newParentId(),
                    event.op() == OrgDeptChangedEvent.Op.DELETE);
        } catch (Exception e) {
            log.warn("[authz-org-sync] Failed to sync dept={} in tenant={}: {}",
                    event.deptId(), event.tenantId(), e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAdminDeptChanged(AdminDeptChangedEvent event) {
        try {
            orgSyncService.syncAdminDept(
                    event.tenantId(), event.adminId(), event.oldDeptId(), event.newDeptId(),
                    event.op() == AdminDeptChangedEvent.Op.DELETE);
        } catch (Exception e) {
            log.warn("[authz-org-sync] Failed to sync admin={} dept change in tenant={}: {}",
                    event.adminId(), event.tenantId(), e.getMessage());
        }
    }
}
