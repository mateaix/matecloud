package vip.mate.agent.domain.service;

import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Deterministic SHA-256 fingerprint calculator for connector runtime specifications.
 * Any change to endpoint, transport, command, args, headers, env, credentials, or
 * OAuth access token produces a new fingerprint so L1 client pools and L1/L2 tool
 * caches invalidate precisely without restarting pods.
 */
public class ConnectorSpecFingerprintService {

    public String compute(ConnectorMcpMode mode,
                          ConnectorTransportType transport,
                          String endpointUrl,
                          String command,
                          List<String> args,
                          Map<String, String> credentials,
                          Map<String, String> headers,
                          Map<String, String> env,
                          String oauthAccessToken) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("mode=").append(mode == null ? "" : mode.name()).append('\n');
        sb.append("transport=").append(transport == null ? "" : transport.name()).append('\n');
        sb.append("endpoint=").append(safe(endpointUrl)).append('\n');
        sb.append("command=").append(safe(command)).append('\n');
        if (args != null) {
            for (int i = 0; i < args.size(); i++) {
                sb.append("arg[").append(i).append("]=").append(safe(args.get(i))).append('\n');
            }
        }
        appendSortedMap(sb, "cred", credentials);
        appendSortedMap(sb, "hdr", headers);
        appendSortedMap(sb, "env", env);
        sb.append("oauth=").append(sha256Hex(safe(oauthAccessToken))).append('\n');
        return sha256Hex(sb.toString()).substring(0, 32);
    }

    private void appendSortedMap(StringBuilder sb, String prefix, Map<String, String> map) {
        if (map == null || map.isEmpty()) {
            return;
        }
        TreeMap<String, String> sorted = new TreeMap<>(map);
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            sb.append(prefix).append('.').append(safe(e.getKey())).append('=')
                    .append(sha256Hex(safe(e.getValue()))).append('\n');
        }
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
