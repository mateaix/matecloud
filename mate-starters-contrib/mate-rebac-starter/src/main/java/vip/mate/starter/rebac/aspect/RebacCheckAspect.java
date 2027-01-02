package vip.mate.starter.rebac.aspect;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import vip.mate.base.authz.AuthzErrorCode;
import vip.mate.base.authz.ConsistencyLevel;
import vip.mate.base.authz.ObjectRef;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.exception.BizException;
import vip.mate.starter.rebac.annotation.RebacCheck;
import vip.mate.starter.rebac.context.RebacPrincipal;
import vip.mate.starter.rebac.context.RebacSubjectResolver;
import vip.mate.starter.rebac.core.RebacTemplate;

import java.lang.reflect.Method;

/**
 * Spring AOP aspect enforcing {@link RebacCheck} (fail-closed on missing identity or denial).
 */
@Aspect
@RequiredArgsConstructor
public class RebacCheckAspect {

    private final RebacTemplate rebacTemplate;
    private final RebacSubjectResolver subjectResolver;
    private final ExpressionParser spelParser = new SpelExpressionParser();
    private final ParameterNameDiscoverer paramNames = new DefaultParameterNameDiscoverer();

    @Before("@annotation(rebacCheck)")
    public void check(JoinPoint jp, RebacCheck rebacCheck) {
        EvaluationContext evalCtx = buildEvalContext(jp);

        String objectId = evalString(rebacCheck.objectId(), evalCtx);
        if (objectId == null || objectId.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "@RebacCheck objectId expression resolved to blank");
        }

        RebacPrincipal principal = subjectResolver.resolveCurrentPrincipal();
        SubjectRef subject = principal.subject();
        if (rebacCheck.subject() != null && !rebacCheck.subject().isBlank()) {
            String customSubject = evalString(rebacCheck.subject(), evalCtx);
            if (customSubject == null || customSubject.isBlank()) {
                throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                        "@RebacCheck subject expression resolved to blank");
            }
            subject = SubjectRef.parse(customSubject);
        }

        String zookie = null;
        if (rebacCheck.zookie() != null && !rebacCheck.zookie().isBlank()) {
            zookie = evalString(rebacCheck.zookie(), evalCtx);
        }
        if (zookie == null || zookie.isBlank()) {
            zookie = subjectResolver.resolveCurrentZookie();
        }

        ConsistencyLevel level = rebacCheck.consistency();
        if (level == ConsistencyLevel.MINIMIZE_LATENCY && zookie != null && !zookie.isBlank()) {
            level = ConsistencyLevel.AT_LEAST_AS_FRESH;
        }

        rebacTemplate.require(
                principal.tenantId(),
                ObjectRef.of(rebacCheck.objectType(), objectId.trim()),
                rebacCheck.relation(),
                subject,
                level,
                zookie,
                null
        );
    }

    private EvaluationContext buildEvalContext(JoinPoint jp) {
        StandardEvaluationContext ctx = new StandardEvaluationContext();
        Method method = ((MethodSignature) jp.getSignature()).getMethod();
        String[] names = paramNames.getParameterNames(method);
        Object[] args = jp.getArgs();
        if (names != null) {
            for (int i = 0; i < names.length && i < args.length; i++) {
                ctx.setVariable(names[i], args[i]);
            }
        }
        return ctx;
    }

    private String evalString(String expression, EvaluationContext ctx) {
        Object value = spelParser.parseExpression(expression).getValue(ctx);
        return value == null ? null : value.toString();
    }
}
