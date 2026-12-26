package vip.mate.agent.infrastructure.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import vip.mate.base.constant.AuthHeaders;
import vip.mate.base.security.GatewaySignature;

import java.io.IOException;

/**
 * Verifies gateway-relayed identity headers and HMAC signature on {@code /api/v1/agent/**}.
 */
public class AgentAuthInterceptor implements HandlerInterceptor {

    private final String secret;
    private final long skewMs;
    private final boolean signatureRequired;

    public AgentAuthInterceptor(String secret, long skewMs, boolean signatureRequired) {
        this.secret = secret;
        this.skewMs = skewMs;
        this.signatureRequired = signatureRequired;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        String userId = request.getHeader(AuthHeaders.USER_ID);
        if (userId == null || userId.isBlank()) {
            return unauthorized(response);
        }
        if (signatureRequired && !GatewaySignature.verify(secret, request::getHeader,
                request.getHeader(AuthHeaders.GATEWAY_TS), request.getHeader(AuthHeaders.GATEWAY_SIGN),
                skewMs, System.currentTimeMillis())) {
            return unauthorized(response);
        }
        return true;
    }

    private static boolean unauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":\"401\",\"msg\":\"Authentication required\",\"success\":false,\"data\":null}");
        return false;
    }
}
