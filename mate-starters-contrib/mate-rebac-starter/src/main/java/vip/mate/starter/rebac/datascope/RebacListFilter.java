package vip.mate.starter.rebac.datascope;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Enables JSqlParser-based ReBAC row filtering on list/page queries (RFC-065 §7.3).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RebacListFilter {

    String objectType();

    String relation();

    String idColumn() default "id";

    /**
     * Tables eligible for rewriting (word-boundary matched). Leaving empty applies to every SELECT.
     */
    String[] includeTables() default {};
}
