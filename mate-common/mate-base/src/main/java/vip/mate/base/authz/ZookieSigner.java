/*
 * Copyright (c) 2024-2026 Beijing Daotiandi Technology Co., Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package vip.mate.base.authz;

import vip.mate.base.exception.BizException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

/**
 * Pure-JDK HMAC-SHA256 signer and verifier for {@link Zookie} tokens (RFC-065 §4.3).
 *
 * <p>Token format: {@code Base64Url("v1:" + tenantShortHash + ":" + revision + ":" + hmac16)},
 * where {@code tenantShortHash} is the first 8 bytes of {@code SHA-256(tenantId)} and
 * {@code hmac16} is the first 16 bytes of {@code HMAC-SHA256(secret, payload)}.
 * Signing prevents attackers from forging arbitrarily large revision numbers to bypass
 * L1/L2 caches and trigger DB penetration DoS.
 *
 * @author mateaix
 */
public final class ZookieSigner {

    private static final String VERSION = "v1";
    private static final String HMAC_ALGO = "HmacSHA256";
    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();

    private ZookieSigner() {
    }

    public static Zookie sign(String secret, String tenantId, long revision) {
        if (secret == null || secret.isEmpty()) {
            throw new IllegalStateException("Zookie signing secret must not be empty");
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "tenantId must not be blank");
        }
        if (revision < 0) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Zookie revision must be >= 0");
        }
        String tenantHash = tenantShortHash(tenantId);
        String payload = VERSION + ":" + tenantHash + ":" + revision;
        String sig = hmac16(secret, payload);
        String token = B64_ENC.encodeToString((payload + ":" + sig).getBytes(StandardCharsets.UTF_8));
        return new Zookie(revision, token);
    }

    public static long verifyAndDecode(String secret, String tenantId, String token) {
        if (secret == null || secret.isEmpty()) {
            throw new IllegalStateException("Zookie signing secret must not be empty");
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "tenantId must not be blank");
        }
        if (token == null || token.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Zookie token is blank");
        }
        final String decoded;
        try {
            decoded = new String(B64_DEC.decode(token.trim()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Malformed zookie encoding");
        }
        String[] parts = decoded.split(":", -1);
        if (parts.length != 4 || !VERSION.equals(parts[0])) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Unsupported zookie format");
        }
        String expectedTenantHash = tenantShortHash(tenantId);
        if (!MessageDigest.isEqual(
                expectedTenantHash.getBytes(StandardCharsets.UTF_8),
                parts[1].getBytes(StandardCharsets.UTF_8))) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Zookie tenant mismatch");
        }
        final long revision;
        try {
            revision = Long.parseLong(parts[2]);
        } catch (NumberFormatException e) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Invalid zookie revision");
        }
        if (revision < 0) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Negative zookie revision");
        }
        String payload = parts[0] + ":" + parts[1] + ":" + parts[2];
        String expectedSig = hmac16(secret, payload);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                parts[3].getBytes(StandardCharsets.UTF_8))) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Zookie signature verification failed");
        }
        return revision;
    }

    static String tenantShortHash(String tenantId) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(tenantId.getBytes(StandardCharsets.UTF_8));
            return B64_ENC.encodeToString(Arrays.copyOf(digest, 8));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hmac16(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGO));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return B64_ENC.encodeToString(Arrays.copyOf(raw, 16));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 signing failed", e);
        }
    }
}
