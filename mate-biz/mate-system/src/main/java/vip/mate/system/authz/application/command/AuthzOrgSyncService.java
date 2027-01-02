package vip.mate.system.authz.application.command;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import vip.mate.api.authz.dto.TupleDTO;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.result.PageResult;
import vip.mate.system.admin.domain.permission.adapter.repository.AdminRepository;
import vip.mate.system.admin.domain.permission.adapter.repository.DeptRepository;
import vip.mate.system.admin.domain.permission.model.aggregate.AdminAggregate;
import vip.mate.system.admin.domain.permission.model.entity.Admin;
import vip.mate.system.admin.domain.permission.model.entity.Dept;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Synchronizes {@code mate_dept} hierarchy and {@code mate_admin.dept_id} memberships
 * into ReBAC {@code dept#parent} and {@code dept#member} tuples (RFC-065 Phase 3).
 *
 * <p>Because {@code dept} is in {@code mate.rebac.container-types}, every write advances
 * {@code org_revision}, automatically invalidating stale {@code LeopardClosureCache} and
 * L1/L2 Check entries across all nodes.
 */
@Slf4j
@RequiredArgsConstructor
public class AuthzOrgSyncService {

    public record OrgSyncResult(int deptEdges, int memberEdges, long revision, String zookie) {
    }

    private final AuthzCommandService authzCommandService;
    private final DeptRepository deptRepository;
    private final AdminRepository adminRepository;

    public WriteTuplesResponse syncDeptHierarchy(String tenantId, String deptId,
                                                 String oldParentId, String newParentId,
                                                 boolean delete) {
        AuthzCommandService.requireValidTenant(tenantId);
        List<TupleDTO> writes = new ArrayList<>();
        List<TupleDTO> deletes = new ArrayList<>();

        if (isRealDept(oldParentId) && (delete || !Objects.equals(oldParentId, newParentId))) {
            deletes.add(deptParentTuple(deptId, oldParentId));
        }
        if (!delete && isRealDept(newParentId)) {
            writes.add(deptParentTuple(deptId, newParentId));
        }
        if (writes.isEmpty() && deletes.isEmpty()) {
            return null;
        }
        return authzCommandService.writeTuples(WriteTuplesRequest.builder()
                .tenantId(tenantId)
                .writes(writes)
                .deletes(deletes)
                .operatorId("org-sync")
                .build());
    }

    public WriteTuplesResponse syncAdminDept(String tenantId, String adminId,
                                             String oldDeptId, String newDeptId,
                                             boolean delete) {
        AuthzCommandService.requireValidTenant(tenantId);
        List<TupleDTO> writes = new ArrayList<>();
        List<TupleDTO> deletes = new ArrayList<>();

        if (isRealDept(oldDeptId) && (delete || !Objects.equals(oldDeptId, newDeptId))) {
            deletes.add(deptMemberTuple(oldDeptId, adminId));
        }
        if (!delete && isRealDept(newDeptId)) {
            writes.add(deptMemberTuple(newDeptId, adminId));
        }
        if (writes.isEmpty() && deletes.isEmpty()) {
            return null;
        }
        return authzCommandService.writeTuples(WriteTuplesRequest.builder()
                .tenantId(tenantId)
                .writes(writes)
                .deletes(deletes)
                .operatorId("org-sync")
                .build());
    }

    public OrgSyncResult fullSyncOrgFromDatabase(String tenantId) {
        AuthzCommandService.requireValidTenant(tenantId);
        List<TupleDTO> writes = new ArrayList<>();
        int deptEdges = 0;
        int memberEdges = 0;

        if (deptRepository != null) {
            List<Dept> depts = deptRepository.findAll();
            if (depts != null) {
                for (Dept d : depts) {
                    if (d != null && d.getId() != null && isRealDept(d.getParentId())) {
                        writes.add(deptParentTuple(d.getId(), d.getParentId()));
                        deptEdges++;
                    }
                }
            }
        }
        if (adminRepository != null) {
            int pageNum = 1;
            int pageSize = 200;
            while (pageNum <= 50) {
                PageResult<AdminAggregate> page = adminRepository.pageQuery(null, pageNum, pageSize);
                if (page == null || page.getList() == null || page.getList().isEmpty()) {
                    break;
                }
                for (AdminAggregate agg : page.getList()) {
                    if (agg == null || agg.getAdmin() == null) {
                        continue;
                    }
                    Admin admin = agg.getAdmin();
                    boolean sameTenant = admin.getTenantId() == null || admin.getTenantId().isBlank()
                            || tenantId.equals(admin.getTenantId());
                    if (sameTenant && isRealDept(admin.getDeptId())) {
                        writes.add(deptMemberTuple(admin.getDeptId(), admin.getId()));
                        memberEdges++;
                    }
                }
                if (page.getList().size() < pageSize) {
                    break;
                }
                pageNum++;
            }
        }

        WriteTuplesResponse resp = authzCommandService.writeTuples(WriteTuplesRequest.builder()
                .tenantId(tenantId)
                .writes(writes)
                .deletes(List.of())
                .operatorId("org-full-sync")
                .build());
        log.info("[authz-org-sync] Full sync completed for tenant={}: deptEdges={}, memberEdges={}, rev={}",
                tenantId, deptEdges, memberEdges, resp.getRevision());
        return new OrgSyncResult(deptEdges, memberEdges, resp.getRevision(), resp.getZookie());
    }

    private static TupleDTO deptParentTuple(String deptId, String parentId) {
        return TupleDTO.builder()
                .objectType("dept")
                .objectId(deptId.trim())
                .relation("parent")
                .subjectType("dept")
                .subjectId(parentId.trim())
                .subjectRelation("")
                .build();
    }

    private static TupleDTO deptMemberTuple(String deptId, String adminId) {
        return TupleDTO.builder()
                .objectType("dept")
                .objectId(deptId.trim())
                .relation("member")
                .subjectType("user")
                .subjectId(adminId.trim())
                .subjectRelation("")
                .build();
    }

    private static boolean isRealDept(String id) {
        return id != null && !id.isBlank() && !"0".equals(id.trim());
    }
}
