package vip.mate.starter.rebac.context;

import vip.mate.base.authz.SubjectRef;

import java.util.function.Supplier;

/**
 * Explicit ThreadLocal holder for non-HTTP / async / agent-task ReBAC principal propagation.
 *
 * <p>Unlike legacy contexts that defaulted to admin when no HTTP request existed,
 * missing principals ALWAYS fail closed (RFC-065 P2-1).
 */
public final class RebacContext {

    private static final ThreadLocal<RebacPrincipal> PRINCIPAL = new ThreadLocal<>();

    private RebacContext() {
    }

    public static RebacPrincipal get() {
        return PRINCIPAL.get();
    }

    public static void set(RebacPrincipal principal) {
        if (principal == null) {
            PRINCIPAL.remove();
        } else {
            PRINCIPAL.set(principal);
        }
    }

    public static void clear() {
        PRINCIPAL.remove();
    }

    public static RebacPrincipal capture() {
        return PRINCIPAL.get();
    }

    public static void runAs(String tenantId, SubjectRef subject, Runnable action) {
        runAs(new RebacPrincipal(tenantId, subject), action);
    }

    public static void runAs(RebacPrincipal principal, Runnable action) {
        RebacPrincipal prev = PRINCIPAL.get();
        try {
            set(principal);
            action.run();
        } finally {
            set(prev);
        }
    }

    public static <T> T supplyAs(String tenantId, SubjectRef subject, Supplier<T> action) {
        return supplyAs(new RebacPrincipal(tenantId, subject), action);
    }

    public static <T> T supplyAs(RebacPrincipal principal, Supplier<T> action) {
        RebacPrincipal prev = PRINCIPAL.get();
        try {
            set(principal);
            return action.get();
        } finally {
            set(prev);
        }
    }
}
