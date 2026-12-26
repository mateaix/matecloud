package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.AttachmentPolicyDomainService;
import vip.mate.base.exception.BizException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttachmentPolicyDomainServiceTest {

    private final AttachmentPolicyDomainService service = new AttachmentPolicyDomainService();
    private static final String VALID_SHA = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    void sanitizesFilenamesAndBlocksDangerousMimeOrSize() {
        String safe = service.validateAndSanitize("../../etc/my report (1).pdf", "application/pdf", 1024, VALID_SHA);
        assertEquals("my_report__1_.pdf", safe);
        assertTrue(service.buildInboundPath(safe).startsWith("inbound/"));

        assertThrows(BizException.class, () -> service.validateAndSanitize("evil.sh", "application/x-sh", 10, VALID_SHA));
        assertThrows(BizException.class, () -> service.validateAndSanitize("big.txt", "text/plain", AttachmentPolicyDomainService.MAX_BYTES + 1, VALID_SHA));
        assertThrows(BizException.class, () -> service.validateAndSanitize("bad.txt", "text/plain", 10, "not-a-sha"));
    }
}
