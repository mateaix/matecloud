package vip.mate.system.authz.trigger.rpc;

import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import vip.mate.api.authz.dto.BatchCheckRequest;
import vip.mate.api.authz.dto.BatchCheckResponse;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.api.authz.dto.ExpandRequest;
import vip.mate.api.authz.dto.ExpandResponse;
import vip.mate.api.authz.dto.ListObjectsRequest;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.api.authz.dto.WriteTuplesRequest;
import vip.mate.api.authz.dto.WriteTuplesResponse;
import vip.mate.api.authz.service.IRpcAuthzService;
import vip.mate.api.rpc.RpcConstants;
import vip.mate.base.result.Result;
import vip.mate.starter.tenant.core.TenantContext;
import vip.mate.system.authz.application.command.AuthzCommandService;
import vip.mate.system.authz.application.query.AuthzQueryService;

/**
 * Dubbo provider (and local in-process implementation in monolith mode) for {@link IRpcAuthzService}.
 *
 * <p><b>Explicitly validates {@code tenantId} on every entry point</b> (RFC-065 P1-1) instead of
 * relying on {@code TenantDubboProviderFilter}, which only rejects missing tenants in DATASOURCE mode.
 */
@DubboService(version = RpcConstants.VERSION, group = RpcConstants.GROUP_AUTHZ)
@ConditionalOnProperty(prefix = "mate.rebac", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class RpcAuthzServiceImpl implements IRpcAuthzService {

    private final AuthzCommandService commandService;
    private final AuthzQueryService queryService;

    @Override
    public Result<CheckResponse> check(CheckRequest request) {
        if (request != null) {
            request.setTenantId(resolveTenant(request.getTenantId()));
        }
        return Result.ok(queryService.check(request));
    }

    @Override
    public Result<BatchCheckResponse> batchCheck(BatchCheckRequest request) {
        if (request != null) {
            request.setTenantId(resolveTenant(request.getTenantId()));
        }
        return Result.ok(queryService.batchCheck(request));
    }

    @Override
    public Result<WriteTuplesResponse> writeTuples(WriteTuplesRequest request) {
        if (request != null) {
            request.setTenantId(resolveTenant(request.getTenantId()));
        }
        return Result.ok(commandService.writeTuples(request));
    }

    @Override
    public Result<ListObjectsResponse> listObjects(ListObjectsRequest request) {
        if (request != null) {
            request.setTenantId(resolveTenant(request.getTenantId()));
        }
        return Result.ok(queryService.listObjects(request));
    }

    @Override
    public Result<ExpandResponse> expand(ExpandRequest request) {
        if (request != null) {
            request.setTenantId(resolveTenant(request.getTenantId()));
        }
        return Result.ok(queryService.expand(request));
    }

    private static String resolveTenant(String explicitTenant) {
        String candidate = (explicitTenant != null && !explicitTenant.isBlank())
                ? explicitTenant.trim()
                : TenantContext.getTenantId();
        AuthzCommandService.requireValidTenant(candidate);
        return candidate;
    }
}
