package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.ThemeManifestDomainService;
import vip.mate.base.exception.BizException;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ThemeManifestDomainServiceTest {

    private final ThemeManifestDomainService service = new ThemeManifestDomainService();

    @Test
    void validatesRequiredTokensAndBlocksCssInjection() {
        service.validateTokens(Map.of(
                "--bg", "#0b1120",
                "--surface", "#111827",
                "--text", "#e2e8f0",
                "--primary", "rgb(56, 189, 248)"
        ));
        assertThrows(BizException.class, () -> service.validateTokens(Map.of("--bg", "#fff")));
        assertThrows(BizException.class, () -> service.validateTokens(Map.of(
                "--bg", "url(https://evil.test/x)",
                "--surface", "#fff", "--text", "#000", "--primary", "#00f"
        )));
        assertThrows(BizException.class, () -> service.validateTokens(Map.of(
                "--bg", "#fff;color:red",
                "--surface", "#fff", "--text", "#000", "--primary", "#00f"
        )));
    }
}
