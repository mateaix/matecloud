package vip.mate.agent.infrastructure.support;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import vip.mate.base.constant.AuthHeaders;

public final class AgentAuthContext {

    private AgentAuthContext() {}

    public static HttpServletRequest currentRequest() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : attrs.getRequest();
    }

    public static String currentUserId() {
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.USER_ID);
    }

    public static String currentUserName() {
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.USER_NAME);
    }

    public static String currentTenantId() {
        HttpServletRequest req = currentRequest();
        String tenant = req == null ? null : req.getHeader(AuthHeaders.TENANT_ID);
        return (tenant == null || tenant.isBlank()) ? "0" : tenant;
    }
}
