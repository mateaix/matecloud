package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.PluginManifestDomainService;
import vip.mate.base.exception.BizException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class PluginManifestDomainServiceTest {

    private final PluginManifestDomainService service = new PluginManifestDomainService();

    @Test
    void validatesSemverAndBlocksWildcardOrUnknownPermissions() {
        service.validateManifest("plugin-log-grep", "1.2.3", List.of("workspace:read", "knowledge:read"));
        assertThrows(BizException.class, () -> service.validateManifest("plugin-x", "1.2", List.of()));
        assertThrows(BizException.class, () -> service.validateManifest("plugin-x", "1.0.0", List.of("*")));
        assertThrows(BizException.class, () -> service.validateManifest("plugin-x", "1.0.0", List.of("shell:exec")));
    }
}
