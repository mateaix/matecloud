package vip.mate.starter.rebac.annotation;

import vip.mate.base.authz.ConsistencyLevel;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declarative method-level ReBAC authorization check (RFC-065 §7.2).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RebacCheck {

    String objectType();

    /** SpEL expression resolving the object id (e.g. {@code "#id"}). */
    String objectId();

    String relation();

    /** Optional SpEL expression resolving a formatted SubjectRef (e.g. {@code "'agent:' + #code"}). */
    String subject() default "";

    /** Optional SpEL expression resolving a Zookie token; falls back to {@code X-Authz-Zookie} header. */
    String zookie() default "";

    ConsistencyLevel consistency() default ConsistencyLevel.MINIMIZE_LATENCY;
}
