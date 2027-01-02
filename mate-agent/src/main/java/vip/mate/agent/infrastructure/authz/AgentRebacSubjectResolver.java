package vip.mate.agent.infrastructure.authz;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.constant.AuthHeaders;
import vip.mate.base.exception.BizException;
import vip.mate.starter.rebac.context.RebacContext;
import vip.mate.starter.rebac.context.RebacPrincipal;
import vip.mate.starter.rebac.context.RebacSubjectResolver;

/**
 * {@code mate-agent} implementation of {@link RebacSubjectResolver} (RFC-065 P0-4 / P2-1):
 * <ol>
 *   <li>Explicit {@link RebacContext} (for async/scheduled/agent sub-tasks)</li>
 *   <li>Authenticated HTTP request headers via {@link AgentAuthContext#toRebacPrincipal()}
 *       with tenant normalized ({@code "0"} → {@code "1"})</li>
 *   <li>Strict fail-closed {@code SECB101} when neither is present (NEVER defaults to admin)</li>
 * </ol>
 */
@Component
@ConditionalOnProperty(prefix = "mate.rebac", name = "enabled", havingValue = "true")
public class AgentRebacSubjectResolver implements RebacSubjectResolver {

    @Override
    public RebacPrincipal resolveCurrentPrincipal() {
        RebacPrincipal explicit = RebacContext.get();
        if (explicit != null) {
            return new RebacPrincipal(
                    AgentAuthContext.resolveRebacTenantId(explicit.tenantId()),
                    explicit.subject());
        }
        RebacPrincipal fromHttp = AgentAuthContext.toRebacPrincipal();
        if (fromHttp != null) {
            return fromHttp;
        }
        throw new BizException(AuthzErrorCode.ACCESS_DENIED.getCode(),
                "Missing explicit ReBAC principal in mate-agent (fail-closed)");
    }

    @Override
    public String resolveCurrentZookie() {
        HttpServletRequest req = AgentAuthContext.currentRequest();
        if (req == null) {
            return null;
        }
        String zookie = req.getHeader(AuthHeaders.AUTHZ_ZOOKIE);
        return (zookie == null || zookie.isBlank()) ? null : zookie.trim();
    }
}
