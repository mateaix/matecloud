package vip.mate.agent.infrastructure.support;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import vip.mate.base.authz.SubjectRef;
import vip.mate.base.constant.AuthHeaders;
import vip.mate.starter.rebac.context.RebacPrincipal;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AgentAuthContext {

    public record AuthSnapshot(
            String tenantId,
            String userId,
            String userName,
            String deptId,
            String workspaceId,
            List<String> roles,
            List<String> groupIds,
            boolean admin
    ) {}

    /** Default tenant id aligned with {@code SaTokenIssuer} / {@code mate-system} (RFC-065 P0-4). */
    public static final String DEFAULT_REBAC_TENANT_ID = "1";

    private static final ThreadLocal<AuthSnapshot> OVERRIDE = new ThreadLocal<>();

    private AgentAuthContext() {}

    /**
     * Normalizes legacy/seed tenant placeholder {@code "0"} (or blank) to {@code "1"}
     * so ReBAC checks match {@code mate-system} / {@code SaTokenIssuer} tenant scoping.
     */
    public static String resolveRebacTenantId(String raw) {
        if (raw == null || raw.isBlank() || "0".equals(raw.trim())) {
            return DEFAULT_REBAC_TENANT_ID;
        }
        return raw.trim();
    }

    public static String currentRebacTenantId() {
        return resolveRebacTenantId(currentTenantId());
    }

    /**
     * Returns the explicit user principal if present, or {@code null} when unauthenticated
     * (never fabricates an admin principal — callers must fail closed).
     */
    public static RebacPrincipal toRebacPrincipal() {
        String userId = currentUserId();
        if (userId == null || userId.isBlank()) {
            return null;
        }
        return new RebacPrincipal(currentRebacTenantId(), SubjectRef.of("user", userId.trim()));
    }

    public static AuthSnapshot capture() {
        return new AuthSnapshot(
                currentTenantId(),
                currentUserId(),
                currentUserName(),
                currentDeptId(),
                currentWorkspaceId(),
                currentRoles(),
                currentGroupIds(),
                isAdmin()
        );
    }

    public static void runWithSnapshot(AuthSnapshot snapshot, Runnable action) {
        if (snapshot == null) {
            action.run();
            return;
        }
        AuthSnapshot prev = OVERRIDE.get();
        OVERRIDE.set(snapshot);
        try {
            action.run();
        } finally {
            if (prev == null) {
                OVERRIDE.remove();
            } else {
                OVERRIDE.set(prev);
            }
        }
    }

    public static HttpServletRequest currentRequest() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : attrs.getRequest();
    }

    public static String currentUserId() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.userId();
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.USER_ID);
    }

    public static String currentUserName() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.userName();
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.USER_NAME);
    }

    public static String currentTenantId() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return (snap.tenantId() == null || snap.tenantId().isBlank()) ? "0" : snap.tenantId();
        HttpServletRequest req = currentRequest();
        String tenant = req == null ? null : req.getHeader(AuthHeaders.TENANT_ID);
        return (tenant == null || tenant.isBlank()) ? "0" : tenant;
    }

    public static String currentDeptId() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.deptId();
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.DEPT_ID);
    }

    public static String currentWorkspaceId() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.workspaceId();
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.WORKSPACE_ID);
    }

    public static List<String> currentRoles() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.roles() == null ? List.of() : snap.roles();
        HttpServletRequest req = currentRequest();
        if (req == null) {
            return List.of();
        }
        String roles = req.getHeader(AuthHeaders.ROLES);
        if (roles == null || roles.isBlank()) {
            return List.of();
        }
        return splitCsv(roles);
    }

    public static List<String> currentGroupIds() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.groupIds() == null ? List.of() : snap.groupIds();
        HttpServletRequest req = currentRequest();
        if (req == null) {
            return List.of();
        }
        Set<String> groups = new LinkedHashSet<>();
        addIfPresent(groups, req.getHeader(AuthHeaders.DEPT_ID));
        addIfPresent(groups, req.getHeader(AuthHeaders.WORKSPACE_ID));
        String roles = req.getHeader(AuthHeaders.ROLES);
        if (roles != null && !roles.isBlank()) {
            groups.addAll(splitCsv(roles));
        }
        String extra = req.getHeader("X-User-Groups");
        if (extra != null && !extra.isBlank()) {
            groups.addAll(splitCsv(extra));
        }
        return List.copyOf(groups);
    }

    public static boolean isAdmin() {
        AuthSnapshot snap = OVERRIDE.get();
        if (snap != null) return snap.admin();
        HttpServletRequest req = currentRequest();
        if (req == null) {
            // Internal / scheduled / background context without HTTP request
            return true;
        }
        String userId = currentUserId();
        if ("1".equals(userId)) {
            return true;
        }
        for (String role : currentRoles()) {
            String lower = role.toLowerCase(Locale.ROOT);
            if (lower.contains("admin") || lower.contains("super")) {
                return true;
            }
        }
        return false;
    }

    private static void addIfPresent(Set<String> target, String value) {
        if (value != null && !value.isBlank()) {
            target.add(value.trim());
        }
    }

    private static List<String> splitCsv(String raw) {
        return Arrays.stream(raw.replace("[", "").replace("]", "").replace("\"", "").split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
