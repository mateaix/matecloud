package vip.mate.base.authz;

import org.junit.jupiter.api.Test;
import vip.mate.base.exception.BizException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ZookieSignerTest {

    private static final String SECRET = "test-zookie-hmac-secret-at-least-32-bytes";

    @Test
    void signAndVerifyRoundTrip() {
        Zookie z = ZookieSigner.sign(SECRET, "tenant-a", 42L);
        assertEquals(42L, z.revision());
        long decoded = ZookieSigner.verifyAndDecode(SECRET, "tenant-a", z.token());
        assertEquals(42L, decoded);
    }

    @Test
    void rejectsCrossTenantToken() {
        Zookie z = ZookieSigner.sign(SECRET, "tenant-a", 10L);
        BizException ex = assertThrows(BizException.class,
                () -> ZookieSigner.verifyAndDecode(SECRET, "tenant-b", z.token()));
        assertEquals(AuthzErrorCode.INVALID_ZOOKIE.getCode(), ex.getCode());
    }

    @Test
    void rejectsTamperedToken() {
        Zookie z = ZookieSigner.sign(SECRET, "tenant-a", 10L);
        char[] chars = z.token().toCharArray();
        chars[chars.length - 1] = chars[chars.length - 1] == 'A' ? 'B' : 'A';
        String tampered = new String(chars);
        BizException ex = assertThrows(BizException.class,
                () -> ZookieSigner.verifyAndDecode(SECRET, "tenant-a", tampered));
        assertEquals(AuthzErrorCode.INVALID_ZOOKIE.getCode(), ex.getCode());
    }

    @Test
    void rejectsWrongSecretAndMalformedTokens() {
        Zookie z = ZookieSigner.sign(SECRET, "tenant-a", 99L);
        assertThrows(BizException.class, () -> ZookieSigner.verifyAndDecode("wrong-secret-01234567890123456789", "tenant-a", z.token()));
        assertThrows(BizException.class, () -> ZookieSigner.verifyAndDecode(SECRET, "tenant-a", "not-valid-base64!!!"));
        assertThrows(BizException.class, () -> ZookieSigner.verifyAndDecode(SECRET, "tenant-a", ""));
        assertNotEquals(
                ZookieSigner.tenantShortHash("tenant-a"),
                ZookieSigner.tenantShortHash("tenant-b"));
    }
}
