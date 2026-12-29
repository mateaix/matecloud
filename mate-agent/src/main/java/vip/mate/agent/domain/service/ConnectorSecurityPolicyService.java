package vip.mate.agent.domain.service;

import java.net.InetAddress;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure domain security policy enforcing SSRF protection, STDIO command allowlisting,
 * dangerous env blocking, and secret masking / preserve-on-blank semantics.
 */
public class ConnectorSecurityPolicyService {

    public static final String SECRET_MASK_PLACEHOLDER = "******";

    private static final Pattern SERVER_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$");
    private static final Pattern SHELL_META_PATTERN = Pattern.compile("[;|&`$><\\r\\n]");
    private static final Pattern IPV4_PATTERN = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

    private static final Set<String> ALLOWED_STDIO_EXECUTABLES = Set.of(
            "npx", "uvx", "node", "python", "python3", "java"
    );

    private static final Set<String> BLOCKED_ENV_KEYS = Set.of(
            "LD_PRELOAD", "LD_LIBRARY_PATH", "LD_AUDIT", "LD_BIND_NOW",
            "DYLD_INSERT_LIBRARIES", "DYLD_LIBRARY_PATH", "DYLD_FRAMEWORK_PATH",
            "BASH_ENV", "ENV", "NODE_OPTIONS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS",
            "PYTHONSTARTUP", "PYTHONPATH", "PYTHONINSPECT",
            "GIT_EXTERNAL_DIFF", "GIT_SSH_COMMAND", "PERL5OPT", "RUBYOPT",
            "PS4", "SHELLOPTS"
    );

    private static final Set<String> BLOCKED_HOSTNAMES = Set.of(
            "localhost", "localhost.localdomain", "metadata.google.internal",
            "metadata.goog", "0.0.0.0", "::1", "[::1]"
    );

    public record ValidationResult(boolean valid, String reason) {
        public static ValidationResult ok() {
            return new ValidationResult(true, "");
        }

        public static ValidationResult deny(String reason) {
            return new ValidationResult(false, reason);
        }
    }

    public ValidationResult validateCustomServerName(String name) {
        if (name == null || name.isBlank()) {
            return ValidationResult.deny("MCP 服务名称不能为空");
        }
        String trimmed = name.trim();
        if (!SERVER_NAME_PATTERN.matcher(trimmed).matches()) {
            return ValidationResult.deny("MCP 服务名称仅允许字母、数字、点、下划线和连字符（1-64位）");
        }
        return ValidationResult.ok();
    }

    public ValidationResult validateRemoteEndpoint(String rawUrl, boolean requireHttps, boolean allowPrivateGateway) {
        return validateRemoteEndpoint(rawUrl, requireHttps, allowPrivateGateway, false);
    }

    public ValidationResult validateRemoteEndpoint(String rawUrl, boolean requireHttps,
                                                   boolean allowPrivateGateway, boolean allowLoopbackForTest) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return ValidationResult.deny("连接器端点地址不能为空");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            return ValidationResult.deny("无效的 URL 格式");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            return ValidationResult.deny("仅允许 http/https 协议，已拒绝: " + scheme);
        }
        if (requireHttps && !"https".equals(scheme) && !allowLoopbackForTest) {
            return ValidationResult.deny("远程连接器端点必须使用 HTTPS 协议");
        }
        if (uri.getUserInfo() != null && !uri.getUserInfo().isBlank()) {
            return ValidationResult.deny("URL 中禁止内嵌用户名或密码");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return ValidationResult.deny("URL 缺少有效主机名");
        }
        String lower = host.toLowerCase(Locale.ROOT).replaceAll("\\.+$", "");
        if (lower.isEmpty()) {
            return ValidationResult.deny("URL 缺少有效主机名");
        }
        if (allowLoopbackForTest && (lower.equals("127.0.0.1") || lower.equals("localhost") || lower.equals("::1"))) {
            return ValidationResult.ok();
        }
        if (isBlockedHost(lower, allowPrivateGateway)) {
            return ValidationResult.deny("SSRF 安全拦截：禁止访问内网、回环或云元数据地址 " + host);
        }
        return ValidationResult.ok();
    }

    public ValidationResult validateResolvedAddresses(String rawUrl, boolean allowPrivateGateway) {
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            return ValidationResult.deny("无效的 URL 格式");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return ValidationResult.deny("URL 缺少有效主机名");
        }
        String cleanHost = host.toLowerCase(Locale.ROOT).replaceAll("\\.+$", "");
        if (isBlockedHost(cleanHost, allowPrivateGateway)) {
            return ValidationResult.deny("SSRF 安全拦截：禁止访问内网或云元数据地址 " + host);
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(cleanHost);
            for (InetAddress addr : addresses) {
                if (addr.isLoopbackAddress() || addr.isLinkLocalAddress()
                        || addr.isAnyLocalAddress() || addr.isMulticastAddress()) {
                    return ValidationResult.deny("DNS 重绑定拦截：域名 " + host + " 解析至受限地址 " + addr.getHostAddress());
                }
                if (!allowPrivateGateway && addr.isSiteLocalAddress()) {
                    return ValidationResult.deny("DNS 重绑定拦截：域名 " + host + " 解析至私网地址 " + addr.getHostAddress());
                }
            }
        } catch (Exception e) {
            return ValidationResult.deny("域名解析失败: " + host);
        }
        return ValidationResult.ok();
    }

    public boolean isBlockedHost(String lowerHost, boolean allowPrivateGateway) {
        if (BLOCKED_HOSTNAMES.contains(lowerHost) || lowerHost.endsWith(".local") || lowerHost.endsWith(".internal")) {
            return true;
        }
        if (lowerHost.equals("169.254.169.254") || lowerHost.equals("100.100.100.200")) {
            return true;
        }
        // IPv6 bracket handling
        String stripped = lowerHost.startsWith("[") && lowerHost.endsWith("]")
                ? lowerHost.substring(1, lowerHost.length() - 1) : lowerHost;
        if (stripped.contains(":")) {
            String v6 = stripped.toLowerCase(Locale.ROOT);
            if (v6.equals("::1") || v6.equals("::") || v6.startsWith("fe80:") || v6.startsWith("fc") || v6.startsWith("fd")) {
                return true;
            }
            if (v6.startsWith("::ffff:")) {
                return isBlockedIpv4(v6.substring("::ffff:".length()), allowPrivateGateway);
            }
            return false;
        }
        if (IPV4_PATTERN.matcher(stripped).matches()) {
            return isBlockedIpv4(stripped, allowPrivateGateway);
        }
        return false;
    }

    private boolean isBlockedIpv4(String ipv4, boolean allowPrivateGateway) {
        String[] parts = ipv4.split("\\.");
        if (parts.length != 4) {
            return true;
        }
        int a, b, c, d;
        try {
            a = Integer.parseInt(parts[0]);
            b = Integer.parseInt(parts[1]);
            c = Integer.parseInt(parts[2]);
            d = Integer.parseInt(parts[3]);
        } catch (NumberFormatException e) {
            return true;
        }
        if (a > 255 || b > 255 || c > 255 || d > 255) {
            return true;
        }
        // Always block loopback, link-local / cloud metadata, unspecified, multicast
        if (a == 0 || a == 127 || (a == 169 && b == 254) || a >= 224) {
            return true;
        }
        if (a == 100 && b >= 64 && b <= 127) {
            // Alibaba Cloud metadata (100.100.100.200) and CGNAT
            return true;
        }
        if (!allowPrivateGateway) {
            try {
                InetAddress addr = InetAddress.getByName(ipv4);
                if (addr.isSiteLocalAddress() || addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress() || addr.isAnyLocalAddress()
                        || addr.isMulticastAddress()) {
                    return true;
                }
            } catch (Exception e) {
                return true;
            }
        }
        return false;
    }

    public ValidationResult validateStdioCommand(String command, List<String> args, Map<String, String> env) {
        if (command == null || command.isBlank()) {
            return ValidationResult.deny("STDIO 启动命令不能为空");
        }
        String trimmed = command.trim();
        if (SHELL_META_PATTERN.matcher(trimmed).find()) {
            return ValidationResult.deny("命令包含非法 Shell 元字符");
        }
        // Reject path traversal or shell wrappers
        String base = trimmed;
        int slashIdx = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (slashIdx >= 0) {
            base = trimmed.substring(slashIdx + 1);
        }
        String lowerBase = base.toLowerCase(Locale.ROOT);
        boolean allowed = ALLOWED_STDIO_EXECUTABLES.contains(lowerBase)
                || lowerBase.startsWith("mcp-server-")
                || lowerBase.startsWith("mcp-");
        if (!allowed) {
            return ValidationResult.deny("不允许的 STDIO 命令: " + base + "（仅允许 npx/uvx/node/python/python3/java/mcp-server-*）");
        }
        if (args != null) {
            for (String arg : args) {
                if (arg == null) continue;
                if (SHELL_META_PATTERN.matcher(arg).find()) {
                    return ValidationResult.deny("命令参数包含非法 Shell 元字符");
                }
                if (arg.equals("-c") && (lowerBase.equals("sh") || lowerBase.equals("bash"))) {
                    return ValidationResult.deny("禁止通过 Shell -c 执行任意脚本");
                }
            }
        }
        if (env != null) {
            for (String key : env.keySet()) {
                if (key == null || key.isBlank()) {
                    return ValidationResult.deny("环境变量名不能为空");
                }
                String upper = key.trim().toUpperCase(Locale.ROOT);
                if (BLOCKED_ENV_KEYS.contains(upper) || upper.startsWith("LD_") || upper.startsWith("DYLD_")) {
                    return ValidationResult.deny("禁止注入高危环境变量: " + key);
                }
                if (!upper.matches("^[A-Z0-9_.-]+$")) {
                    return ValidationResult.deny("环境变量名包含非法字符: " + key);
                }
            }
        }
        return ValidationResult.ok();
    }

    public boolean isMaskedPlaceholder(String value) {
        if (value == null) {
            return true;
        }
        String t = value.trim();
        return t.isEmpty()
                || t.equals(SECRET_MASK_PLACEHOLDER)
                || t.startsWith("******")
                || t.equals("__KEEP__")
                || (t.contains("****") && t.length() <= 24);
    }

    public String maskSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            return "";
        }
        String t = secret.trim();
        if (t.length() <= 8) {
            return SECRET_MASK_PLACEHOLDER;
        }
        return t.substring(0, 3) + "****" + t.substring(t.length() - 3);
    }

    /**
     * Merges incoming secret key-value map with existing stored secrets.
     * Blank or masked placeholder values preserve the previous secret;
     * passing {@code clearKeys} explicitly removes listed keys.
     */
    public Map<String, String> mergeSecretMap(Map<String, String> existing,
                                              Map<String, String> incoming,
                                              Set<String> clearKeys) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (existing != null) {
            merged.putAll(existing);
        }
        if (clearKeys != null) {
            for (String k : clearKeys) {
                merged.remove(k);
            }
        }
        if (incoming != null) {
            for (Map.Entry<String, String> e : incoming.entrySet()) {
                if (e.getKey() == null || e.getKey().isBlank()) {
                    continue;
                }
                String k = e.getKey().trim();
                String v = e.getValue();
                if (clearKeys != null && clearKeys.contains(k)) {
                    merged.remove(k);
                    continue;
                }
                if (isMaskedPlaceholder(v)) {
                    // Keep existing secret if present
                    continue;
                }
                merged.put(k, v);
            }
        }
        return merged;
    }

    public Map<String, String> maskMapValues(Map<String, String> raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null) {
            return out;
        }
        for (Map.Entry<String, String> e : raw.entrySet()) {
            if (e.getKey() != null && !e.getKey().isBlank()) {
                out.put(e.getKey(), maskSecret(e.getValue()));
            }
        }
        return out;
    }
}
