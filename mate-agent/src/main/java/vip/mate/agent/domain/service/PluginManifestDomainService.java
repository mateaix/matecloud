package vip.mate.agent.domain.service;

import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure Java manifest validator for agent plugins (semver + strict permission allowlist).
 */
public class PluginManifestDomainService {

    private static final Pattern SEMVER = Pattern.compile("^\\d+\\.\\d+\\.\\d+(-[a-zA-Z0-9.-]+)?$");
    private static final Pattern CODE = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,62}$");
    private static final Set<String> ALLOWED_PERMISSIONS = Set.of(
            "workspace:read", "workspace:write", "git:diff", "metrics:read",
            "knowledge:read", "knowledge:write", "audit:write", "memory:read",
            "memory:write", "im:notify", "gateway:read", "connector:invoke"
    );

    public void validateManifest(String pluginCode, String version, List<String> permissions) {
        if (pluginCode == null || !CODE.matcher(pluginCode).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid pluginCode: " + pluginCode);
        }
        validateSemver(version);
        if (permissions != null) {
            for (String p : permissions) {
                if (p == null || p.contains("*") || !ALLOWED_PERMISSIONS.contains(p.trim())) {
                    throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                            "Forbidden or unknown plugin permission: " + p);
                }
            }
        }
    }

    public void validateSemver(String version) {
        if (version == null || !SEMVER.matcher(version.trim()).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Plugin version must follow semver (e.g. 1.0.0): " + version);
        }
    }
}
