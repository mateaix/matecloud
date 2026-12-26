package vip.mate.agent.infrastructure.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

/**
 * HMAC-SHA256 signer for short-lived IM approval callback links
 * (Feishu / WeCom / DingTalk).
 */
@Component
public class ImCallbackTokenSigner {

    public static final long DEFAULT_TTL_MS = 15 * 60 * 1000L;
    private static final String HMAC_ALG = "HmacSHA256";

    private final byte[] secretBytes;

    public ImCallbackTokenSigner(@Value("${mate.agent.auth.secret:}") String secret) {
        String resolved = (secret == null || secret.isBlank())
                ? "dev-only-im-callback-secret-change-in-prod"
                : secret;
        this.secretBytes = resolved.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(String approvalId, String action, long ttlMs) {
        long expiresAt = System.currentTimeMillis() + Math.max(1000L, ttlMs);
        String normalizedAction = action == null ? "" : action.trim().toLowerCase();
        String payload = approvalId + "|" + normalizedAction + "|" + expiresAt;
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sigB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(hmac(payloadB64.getBytes(StandardCharsets.UTF_8)));
        return payloadB64 + "." + sigB64;
    }

    public boolean verify(String token, String expectedApprovalId, String expectedAction) {
        if (token == null || expectedApprovalId == null || expectedAction == null) {
            return false;
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot == token.length() - 1 || token.indexOf('.', dot + 1) >= 0) {
            return false;
        }
        String payloadB64 = token.substring(0, dot);
        String sigB64 = token.substring(dot + 1);
        byte[] expectedSig = hmac(payloadB64.getBytes(StandardCharsets.UTF_8));
        byte[] actualSig;
        try {
            actualSig = Base64.getUrlDecoder().decode(sigB64);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (!MessageDigest.isEqual(expectedSig, actualSig)) {
            return false;
        }
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(payloadB64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return false;
        }
        String[] parts = payload.split("\\|", -1);
        if (parts.length != 3) {
            return false;
        }
        long expiresAt;
        try {
            expiresAt = Long.parseLong(parts[2]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (System.currentTimeMillis() > expiresAt) {
            return false;
        }
        return expectedApprovalId.equals(parts[0])
                && expectedAction.trim().toLowerCase().equals(parts[1]);
    }

    private byte[] hmac(byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            return mac.doFinal(data);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC signing failed", e);
        }
    }
}
