package vip.mate.agent.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import vip.mate.agent.infrastructure.config.AgentAuthInterceptor;
import vip.mate.base.constant.AuthHeaders;
import vip.mate.base.security.GatewaySignature;

import static org.assertj.core.api.Assertions.assertThat;

class AgentAuthInterceptorTest {

    private static final String SECRET = "test-secret-key-at-least-32-characters-long";

    @Test
    void rejectsMissingIdentityOrInvalidSignatureAndAcceptsValidHmac() throws Exception {
        AgentAuthInterceptor interceptor = new AgentAuthInterceptor(SECRET, 300_000L, true);

        MockHttpServletRequest missing = new MockHttpServletRequest();
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(missing, res1, new Object())).isFalse();
        assertThat(res1.getStatus()).isEqualTo(401);

        MockHttpServletRequest spoofed = new MockHttpServletRequest();
        spoofed.addHeader(AuthHeaders.USER_ID, "1");
        spoofed.addHeader(AuthHeaders.GATEWAY_TS, String.valueOf(System.currentTimeMillis()));
        spoofed.addHeader(AuthHeaders.GATEWAY_SIGN, "bad-signature");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(spoofed, res2, new Object())).isFalse();
        assertThat(res2.getStatus()).isEqualTo(401);

        MockHttpServletRequest valid = new MockHttpServletRequest();
        valid.addHeader(AuthHeaders.USER_ID, "100");
        valid.addHeader(AuthHeaders.USER_NAME, "rex");
        valid.addHeader(AuthHeaders.TENANT_ID, "0");
        long ts = System.currentTimeMillis();
        valid.addHeader(AuthHeaders.GATEWAY_TS, String.valueOf(ts));
        valid.addHeader(AuthHeaders.GATEWAY_SIGN, GatewaySignature.sign(SECRET, valid::getHeader, ts));
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(valid, res3, new Object())).isTrue();
    }
}
