package vip.mate.agent.infrastructure.support;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import vip.mate.base.constant.AuthHeaders;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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

    public static String currentDeptId() {
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.DEPT_ID);
    }

    public static String currentWorkspaceId() {
        HttpServletRequest req = currentRequest();
        return req == null ? null : req.getHeader(AuthHeaders.WORKSPACE_ID);
    }

    public static List<String> currentRoles() {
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
