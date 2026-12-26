package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.BrowserSessionAggregate;
import vip.mate.agent.domain.model.entity.BrowserActionEntity;
import vip.mate.agent.domain.service.BrowserScriptExportDomainService;
import vip.mate.agent.types.enums.BrowserActionType;
import vip.mate.base.exception.BizException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrowserScriptExportDomainServiceTest {

    private final BrowserScriptExportDomainService service = new BrowserScriptExportDomainService();

    @Test
    void guardsUrlsMasksSecretsAndExportsPlaywrightAndSkill() {
        service.validateHttpUrl("https://console.example.com/login");
        assertThrows(BizException.class, () -> service.validateHttpUrl("javascript:alert(1)"));
        assertThrows(BizException.class, () -> service.validateHttpUrl("file:///etc/passwd"));

        assertEquals("***REDACTED***", service.maskSensitiveInput("input[name=password]", "", "s3cr3t"));
        assertEquals("admin", service.maskSensitiveInput("input[name=username]", "", "admin"));

        BrowserSessionAggregate s = BrowserSessionAggregate.builder()
                .id("bs-1").title("登录冒烟").startUrl("https://console.example.com/login").viewport("1440x900").build();
        List<BrowserActionEntity> actions = List.of(
                BrowserActionEntity.builder().seqNo(1).actionType(BrowserActionType.TYPE)
                        .selector("input[name=username]").inputValueMasked("admin").build(),
                BrowserActionEntity.builder().seqNo(2).actionType(BrowserActionType.TYPE)
                        .selector("input[name=password]").inputValueMasked("***REDACTED***").build(),
                BrowserActionEntity.builder().seqNo(3).actionType(BrowserActionType.CLICK)
                        .selector("button[type=submit]").build()
        );
        String ts = service.exportPlaywrightTypeScript(s, actions);
        assertTrue(ts.contains("@playwright/test"));
        assertTrue(ts.contains("***REDACTED***"));
        assertFalse(ts.contains("s3cr3t"));

        String md = service.exportSkillMarkdown(s, actions);
        assertTrue(md.contains("# Browser Skill: 登录冒烟"));
    }
}
