package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.DlpRedactionDomainService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DlpRedactionDomainServiceTest {

    private final DlpRedactionDomainService dlp = new DlpRedactionDomainService();

    @Test
    void redactsSecretsAndPiiWhilePreservingNormalCode() {
        String sample = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abcDEF123.xyz789 "
                + "api=sk-1234567890abcdefghij gh=ghp_123456789012345678901234 "
                + "aws=AKIA1234567890ABCDEF password=mySuperSecretPhone13800138000 "
                + "phone=13800138000 id=110101199001011234";
        var res = dlp.redact(sample);
        assertTrue(res.hitCount() >= 6);
        assertFalse(res.redactedText().contains("sk-1234567890abcdefghij"));
        assertFalse(res.redactedText().contains("ghp_123456789012345678901234"));
        assertFalse(res.redactedText().contains("AKIA1234567890ABCDEF"));
        assertFalse(res.redactedText().contains("mySuperSecretPhone13800138000"));
        assertFalse(res.redactedText().contains("13800138000"));
        assertFalse(res.redactedText().contains("110101199001011234"));

        var clean = dlp.redact("public class Demo { int count = 42; }");
        assertEquals(0, clean.hitCount());
        assertEquals("public class Demo { int count = 42; }", clean.redactedText());
    }
}
