package vip.mate.agent.domain.service;

import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure Java validator and sanitizer for inbound agent workspace attachments.
 */
public class AttachmentPolicyDomainService {

    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final Pattern SHA256 = Pattern.compile("^[a-fA-F0-9]{64}$");
    private static final Set<String> ALLOWED_MIME = Set.of(
            "text/plain", "text/markdown", "text/csv", "application/json",
            "application/yaml", "application/x-yaml", "application/pdf",
            "image/png", "image/jpeg", "image/webp"
    );

    public String validateAndSanitize(String originalName, String mimeType, long sizeBytes, String sha256Hex) {
        String normalizedMime = mimeType == null ? "" : mimeType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME.contains(normalizedMime)) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "MIME type not allowlisted: " + mimeType);
        }
        if (sizeBytes < 0 || sizeBytes > MAX_BYTES) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Attachment size must be between 0 and " + MAX_BYTES + " bytes");
        }
        if (sha256Hex == null || !SHA256.matcher(sha256Hex.trim()).matches()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid SHA-256 hex digest");
        }
        String raw = originalName == null ? "file" : originalName.trim();
        raw = raw.replace("\\", "/");
        int slash = raw.lastIndexOf('/');
        if (slash >= 0) raw = raw.substring(slash + 1);
        raw = raw.replace("..", "_").replaceAll("[\\r\\n\\x00]", "").replaceAll("[^a-zA-Z0-9._-]", "_");
        if (raw.isBlank() || ".".equals(raw)) {
            raw = "attachment.bin";
        }
        return raw.length() > 120 ? raw.substring(raw.length() - 120) : raw;
    }

    public String buildInboundPath(String safeName) {
        return "inbound/" + safeName;
    }
}
