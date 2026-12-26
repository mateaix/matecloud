package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.OffloadedPayload;

/**
 * Pure Java Content-vs-Artifact offload service inspired by Octop's
 * {@code OctopUiOffloadMiddleware}.
 *
 * <p>When a JSON tool payload exceeds {@link #DEFAULT_MIN_CHARS} and carries a
 * top-level {@code "data"} field (and does not contain {@code file://} URIs),
 * the heavy {@code "data"} value is moved into {@code artifactJson} for the UI
 * dock while the LLM context only sees a compact envelope containing
 * {@code "data_ref":"artifact"}.</p>
 */
public class PayloadOffloadDomainService {

    public static final int DEFAULT_MIN_CHARS = 4000;

    private final int minChars;

    public PayloadOffloadDomainService() {
        this(DEFAULT_MIN_CHARS);
    }

    public PayloadOffloadDomainService(int minChars) {
        this.minChars = minChars;
    }

    public OffloadedPayload offload(String toolName, String rawPayload) {
        if (rawPayload == null || rawPayload.length() < minChars) {
            return new OffloadedPayload(rawPayload, null, false);
        }
        String trimmed = rawPayload.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}") || trimmed.contains("file://")) {
            return new OffloadedPayload(rawPayload, null, false);
        }
        // Locate top-level "data" key using a lightweight zero-dependency JSON scanner.
        int[] dataRange = findTopLevelPropertyRange(trimmed, "data");
        if (dataRange == null) {
            return new OffloadedPayload(rawPayload, null, false);
        }
        int keyStart = dataRange[0];
        int valStart = dataRange[1];
        int valEnd = dataRange[2];
        String dataValue = trimmed.substring(valStart, valEnd).trim();
        if (dataValue.isEmpty() || "null".equals(dataValue) || "{}".equals(dataValue) || "[]".equals(dataValue)) {
            return new OffloadedPayload(rawPayload, null, false);
        }
        // Splice directly by character offsets so tool names containing '$' or '\' never trigger regex errors.
        String safeTool = escapeJson(toolName == null ? "unknown" : toolName);
        String replacement = "\"data_ref\":\"artifact\",\"offloaded_tool\":\"" + safeTool
                + "\",\"offloaded_chars\":" + dataValue.length();
        String summaryEnvelope = trimmed.substring(0, keyStart) + replacement + trimmed.substring(valEnd);
        return new OffloadedPayload(summaryEnvelope, dataValue, true);
    }

    /**
     * Scans depth-1 keys in a JSON object and returns {@code [keyStart, valueStart, valueEnd]}
     * for {@code targetKey}, or {@code null} if not found or malformed.
     */
    private static int[] findTopLevelPropertyRange(String json, String targetKey) {
        int n = json.length();
        int i = 1; // skip opening '{'
        while (i < n - 1) {
            i = skipWs(json, i);
            if (i >= n - 1 || json.charAt(i) == '}') return null;
            if (json.charAt(i) != '"') return null;
            int keyStart = i;
            int keyEnd = scanStringEnd(json, i);
            if (keyEnd < 0) return null;
            String key = json.substring(i + 1, keyEnd);
            i = skipWs(json, keyEnd + 1);
            if (i >= n || json.charAt(i) != ':') return null;
            i = skipWs(json, i + 1);
            int valStart = i;
            int valEnd = scanValueEnd(json, valStart);
            if (valEnd < 0) return null;
            if (targetKey.equals(key)) {
                return new int[]{keyStart, valStart, valEnd};
            }
            i = skipWs(json, valEnd);
            if (i < n && json.charAt(i) == ',') {
                i++;
            } else {
                return null;
            }
        }
        return null;
    }

    private static int skipWs(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
            i++;
        }
        return i;
    }

    private static int scanStringEnd(String s, int startQuote) {
        int i = startQuote + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == '"') {
                return i;
            }
            i++;
        }
        return -1;
    }

    private static int scanValueEnd(String s, int start) {
        if (start >= s.length()) return -1;
        char c = s.charAt(start);
        if (c == '"') {
            int endQuote = scanStringEnd(s, start);
            return endQuote < 0 ? -1 : endQuote + 1;
        }
        if (c == '{' || c == '[') {
            int depth = 0;
            boolean inStr = false;
            for (int i = start; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (inStr) {
                    if (ch == '\\') {
                        i++;
                    } else if (ch == '"') {
                        inStr = false;
                    }
                    continue;
                }
                if (ch == '"') {
                    inStr = true;
                } else if (ch == '{' || ch == '[') {
                    depth++;
                } else if (ch == '}' || ch == ']') {
                    depth--;
                    if (depth == 0) return i + 1;
                }
            }
            return -1;
        }
        int i = start;
        while (i < s.length()) {
            char ch = s.charAt(i);
            if (ch == ',' || ch == '}' || ch == ']' || Character.isWhitespace(ch)) {
                return i;
            }
            i++;
        }
        return i;
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
