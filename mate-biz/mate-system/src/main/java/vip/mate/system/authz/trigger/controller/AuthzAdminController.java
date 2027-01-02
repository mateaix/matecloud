package vip.mate.system.authz.trigger.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ExpandRequest;
import vip.mate.api.authz.dto.ExpandResponse;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.base.result.Result;
import vip.mate.starter.tenant.core.TenantContext;
import vip.mate.system.authz.application.command.AuthzCommandService;
import vip.mate.system.authz.application.command.AuthzOrgSyncService;
import vip.mate.system.authz.application.query.AuthzQueryService;
import vip.mate.system.authz.domain.model.AuthzModel;
import vip.mate.system.authz.infrastructure.dao.AuthzChangelogDao;
import vip.mate.system.authz.infrastructure.dao.AuthzModelDao;
import vip.mate.system.authz.infrastructure.dao.AuthzTupleDao;
import vip.mate.system.authz.infrastructure.dao.po.AuthzChangelogPO;
import vip.mate.system.authz.infrastructure.dao.po.AuthzModelPO;
import vip.mate.system.authz.infrastructure.dao.po.AuthzTuplePO;

import java.util.List;

/**
 * Admin management API for ReBAC authorization models, tuples, and simulation.
 */
@RestController
@RequestMapping("/api/v1/authz")
@ConditionalOnProperty(prefix = "mate.rebac", name = "enabled", havingValue = "true")
@SaCheckLogin
@SaCheckPermission("system:authz:manage")
@RequiredArgsConstructor
public class AuthzAdminController {

    private final AuthzCommandService commandService;
    private final AuthzQueryService queryService;
    private final AuthzOrgSyncService orgSyncService;
    private final AuthzModelDao modelDao;
    private final AuthzTupleDao tupleDao;
    private final AuthzChangelogDao changelogDao;

    public record SaveModelPayload(String modelVersion, String dslText, String remark) {
    }

    @GetMapping("/models")
    public Result<List<AuthzModelPO>> listModels(@RequestParam(required = false) String tenantId) {
        String tenant = resolveTenant(tenantId);
        return Result.ok(modelDao.listByTenant(tenant));
    }

    @PostMapping("/models")
    public Result<AuthzModel> saveDraft(@RequestParam(required = false) String tenantId,
                                        @RequestBody SaveModelPayload payload) {
        String tenant = resolveTenant(tenantId);
        String operator = String.valueOf(StpUtil.getLoginIdDefaultNull());
        return Result.ok(commandService.saveDraftModel(
                tenant, payload.modelVersion(), payload.dslText(), payload.remark(), operator));
    }

    @PostMapping("/models/{version}/activate")
    public Result<WriteTuplesResponse> activate(@PathVariable String version,
                                                @RequestParam(required = false) String tenantId,
                                                @RequestParam(defaultValue = "false") boolean force) {
        return Result.ok(commandService.activateModel(resolveTenant(tenantId), version, force));
    }

    @PostMapping("/models/{version}/rollback")
    public Result<WriteTuplesResponse> rollback(@PathVariable String version,
                                                @RequestParam(required = false) String tenantId) {
        return Result.ok(commandService.rollbackModel(resolveTenant(tenantId), version));
    }

    @PostMapping("/tuples")
    public Result<WriteTuplesResponse> writeTuples(@RequestBody WriteTuplesRequest request) {
        request.setTenantId(resolveTenant(request.getTenantId()));
        if (request.getOperatorId() == null || request.getOperatorId().isBlank()) {
            Object loginId = StpUtil.getLoginIdDefaultNull();
            request.setOperatorId(loginId == null ? null : loginId.toString());
        }
        return Result.ok(commandService.writeTuples(request));
    }

    @PostMapping("/check")
    public Result<CheckResponse> check(@RequestBody CheckRequest request) {
        request.setTenantId(resolveTenant(request.getTenantId()));
        return Result.ok(queryService.check(request));
    }

    @PostMapping("/expand")
    public Result<ExpandResponse> expand(@RequestBody ExpandRequest request) {
        request.setTenantId(resolveTenant(request.getTenantId()));
        return Result.ok(queryService.expand(request));
    }

    @GetMapping("/tuples")
    public Result<List<AuthzTuplePO>> listTuples(@RequestParam(required = false) String tenantId,
                                                 @RequestParam(required = false) String objectType,
                                                 @RequestParam(required = false) String objectId,
                                                 @RequestParam(required = false) String relation,
                                                 @RequestParam(defaultValue = "200") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return Result.ok(tupleDao.listRecent(resolveTenant(tenantId), objectType, objectId, relation, safeLimit));
    }

    @GetMapping("/changelogs")
    public Result<List<AuthzChangelogPO>> listChangelogs(@RequestParam(required = false) String tenantId,
                                                         @RequestParam(defaultValue = "100") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return Result.ok(changelogDao.listRecent(resolveTenant(tenantId), safeLimit));
    }

    @PostMapping("/org/sync")
    public Result<AuthzOrgSyncService.OrgSyncResult> syncOrg(@RequestParam(required = false) String tenantId) {
        return Result.ok(orgSyncService.fullSyncOrgFromDatabase(resolveTenant(tenantId)));
    }

    private static String resolveTenant(String explicit) {
        String tenant = (explicit != null && !explicit.isBlank()) ? explicit.trim() : TenantContext.getTenantId();
        AuthzCommandService.requireValidTenant(tenant);
        return tenant;
    }
}
