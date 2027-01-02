package vip.mate.starter.rebac.aspect;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import vip.mate.api.authz.dto.CheckRequest;
import vip.mate.api.authz.dto.CheckResponse;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.starter.rebac.annotation.RebacCheck;
import vip.mate.starter.rebac.client.DubboRebacClientAdapter;
import vip.mate.starter.rebac.client.RebacClientPort;
import vip.mate.starter.rebac.config.RebacProperties;
import vip.mate.starter.rebac.context.DefaultRebacSubjectResolver;
import vip.mate.starter.rebac.context.RebacContext;
import vip.mate.starter.rebac.context.RebacContextTaskDecorator;
import vip.mate.starter.rebac.context.RebacPrincipal;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RebacCheckAspectAndContextTest {

    static class DummyService {
        @RebacCheck(objectType = "project", objectId = "#id", relation = "can_write")
        public void update(String id) {
        }
    }

    @AfterEach
    void cleanup() {
        RebacContext.clear();
    }

    @Test
    void missingPrincipalFailsClosedNeverDefaultsToAdmin() {
        DefaultRebacSubjectResolver resolver = new DefaultRebacSubjectResolver();
        assertThatThrownBy(resolver::resolveCurrentPrincipal)
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.ACCESS_DENIED.getCode());
    }

    @Test
    void contextTaskDecoratorPropagatesAndRestoresPrincipal() throws Exception {
        RebacContextTaskDecorator decorator = new RebacContextTaskDecorator();
        AtomicReference<RebacPrincipal> seen = new AtomicReference<>();

        Runnable decorated = RebacContext.supplyAs("t1", SubjectRef.of("agent", "codex"),
                () -> decorator.decorate(() -> seen.set(RebacContext.get())));

        // Worker thread originally holds a different principal.
        RebacContext.set(new RebacPrincipal("t2", SubjectRef.of("user", "99")));
        decorated.run();
        assertThat(seen.get()).isEqualTo(new RebacPrincipal("t1", SubjectRef.of("agent", "codex")));
        assertThat(RebacContext.get()).isEqualTo(new RebacPrincipal("t2", SubjectRef.of("user", "99")));
    }

    @Test
    void aspectEnforcesSpelAndDeniesWhenFalse() throws Exception {
        RebacClientPort client = mock(RebacClientPort.class);
        when(client.check(any(CheckRequest.class)))
                .thenReturn(CheckResponse.builder().allowed(false).build());
        RebacTemplate template = new RebacTemplate(client, new RebacProperties());
        RebacCheckAspect aspect = new RebacCheckAspect(template, new DefaultRebacSubjectResolver());

        Method m = DummyService.class.getMethod("update", String.class);
        RebacCheck ann = m.getAnnotation(RebacCheck.class);
        JoinPoint jp = mock(JoinPoint.class);
        MethodSignature sig = mock(MethodSignature.class);
        when(jp.getSignature()).thenReturn(sig);
        when(sig.getMethod()).thenReturn(m);
        when(jp.getArgs()).thenReturn(new Object[]{"proj-77"});

        RebacContext.runAs("t1", SubjectRef.of("user", "u1"), () -> {
            assertThatThrownBy(() -> aspect.check(jp, ann))
                    .isInstanceOf(BizException.class)
                    .hasFieldOrPropertyWithValue("code", AuthzErrorCode.ACCESS_DENIED.getCode());
        });
        verify(client).check(CheckRequest.builder()
                .tenantId("t1").objectType("project").objectId("proj-77").relation("can_write")
                .subjectType("user").subjectId("u1").subjectRelation("")
                .consistency(ConsistencyLevel.MINIMIZE_LATENCY)
                .build());
    }

    @Test
    void rpcExceptionFailsClosedWithSecc101() {
        assertThatThrownBy(() -> DubboRebacClientAdapter.unwrap(() -> {
            throw new RuntimeException("network down");
        }, "check"))
                .isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("code", AuthzErrorCode.AUTHZ_RPC_UNAVAILABLE.getCode());
    }
}
