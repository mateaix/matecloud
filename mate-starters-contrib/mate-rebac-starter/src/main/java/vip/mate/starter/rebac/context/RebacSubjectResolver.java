package vip.mate.starter.rebac.context;

/**
 * SPI for resolving the current tenant and subject for ReBAC checks.
 */
public interface RebacSubjectResolver {

    /**
     * Resolves the current principal or throws a fail-closed exception when unauthenticated.
     */
    RebacPrincipal resolveCurrentPrincipal();

    /**
     * Resolves the incoming {@code X-Authz-Zookie} header if present (may return {@code null}).
     */
    default String resolveCurrentZookie() {
        return null;
    }
}
