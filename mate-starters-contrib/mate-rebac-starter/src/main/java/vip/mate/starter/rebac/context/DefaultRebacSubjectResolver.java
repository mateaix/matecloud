package vip.mate.starter.rebac.context;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.constant.AuthHeaders;
import vip.mate.base.exception.BizException;
import vip.mate.starter.tenant.core.TenantContext;

/**
 * Default fail-closed resolver:
 * <ol>
 *   <li>Explicit {@link RebacContext} (async / jobs / agents)</li>
 *   <li>Gateway-relayed HTTP headers ({@code X-Tenant-Id} + {@code X-User-Id})</li>
 *   <li>Fail-closed exception (NEVER defaults to admin)</li>
 * </ol>
 */
public class DefaultRebacSubjectResolver implements RebacSubjectResolver {

    @Override
    public RebacPrincipal resolveCurrentPrincipal() {
        RebacPrincipal explicit = RebacContext.get();
        if (explicit != null) {
            return explicit;
        }
        HttpServletRequest req = currentRequest();
        if (req != null) {
            String userId = req.getHeader(AuthHeaders.USER_ID);
            String tenantId = req.getHeader(AuthHeaders.TENANT_ID);
            if (tenantId == null || tenantId.isBlank()) {
                tenantId = safeTenantContext();
            }
            if (userId != null && !userId.isBlank() && tenantId != null && !tenantId.isBlank()) {
                return new RebacPrincipal(tenantId.trim(), SubjectRef.of("user", userId.trim()));
            }
        }
        throw new BizException(AuthzErrorCode.ACCESS_DENIED.getCode(),
                "Missing explicit ReBAC principal or tenant context (fail-closed)");
    }

    @Override
    public String resolveCurrentZookie() {
        HttpServletRequest req = currentRequest();
        if (req == null) {
            return null;
        }
        String zookie = req.getHeader(AuthHeaders.AUTHZ_ZOOKIE);
        return (zookie == null || zookie.isBlank()) ? null : zookie.trim();
    }

    private static HttpServletRequest currentRequest() {
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes servletAttrs) {
                return servletAttrs.getRequest();
            }
        } catch (Throwable ignored) {
            // spring-web not present or no web context
        }
        return null;
    }

    private static String safeTenantContext() {
        try {
            return TenantContext.getTenantId();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
