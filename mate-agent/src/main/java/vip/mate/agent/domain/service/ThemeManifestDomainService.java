package vip.mate.agent.domain.service;

import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pure Java strict theme manifest validator.
 * Matches Octop's design principle: invalid or corrupt themes fail explicitly
 * with NO silent fallback to the default theme.
 */
public class ThemeManifestDomainService {

    private static final List<String> REQUIRED_KEYS = List.of("--bg", "--surface", "--text", "--primary");
    private static final Pattern SAFE_COLOR = Pattern.compile(
            "^(#[0-9a-fA-F]{3,8}|rgba?\\(\\s*\\d{1,3}\\s*,\\s*\\d{1,3}\\s*,\\s*\\d{1,3}(\\s*,\\s*(0|1|0?\\.\\d+))?\\s*\\)|hsla?\\(\\s*\\d{1,3}\\s*,\\s*\\d{1,3}%\\s*,\\s*\\d{1,3}%(\\s*,\\s*(0|1|0?\\.\\d+))?\\s*\\))$");
    private static final Pattern SAFE_KEY = Pattern.compile("^--[a-z][a-z0-9-]{1,40}$");

    public void validateTokens(Map<String, String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Theme tokens must not be empty");
        }
        for (String req : REQUIRED_KEYS) {
            if (!tokens.containsKey(req) || tokens.get(req) == null || tokens.get(req).isBlank()) {
                throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                        "Theme missing required token: " + req);
            }
        }
        for (Map.Entry<String, String> entry : tokens.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (key == null || !SAFE_KEY.matcher(key).matches()) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Invalid CSS custom property name: " + key);
            }
            if (val == null || val.contains(";") || val.toLowerCase().contains("url(")
                    || !SAFE_COLOR.matcher(val.trim()).matches()) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Invalid or unsafe theme color value for " + key + ": " + val);
            }
        }
    }
}
