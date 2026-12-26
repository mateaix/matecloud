package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.domain.service.TerminalAssistantDomainService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerminalAssistantDomainServiceTest {

    private final TerminalAssistantDomainService service =
            new TerminalAssistantDomainService(new SandboxCommandPolicyService());

    @Test
    void classifiesCommandsBlocksDangerAndDiagnosesErrors() {
        var safe = service.analyzeCommand("git status");
        assertTrue(safe.allowed());
        assertEquals("L0", safe.riskLevel());

        var build = service.analyzeCommand("mvn test -pl mate-agent -B");
        assertTrue(build.allowed());
        assertEquals("L1", build.riskLevel());

        var high = service.analyzeCommand("git push origin dev");
        assertTrue(high.allowed());
        assertEquals("L2", high.riskLevel());

        var blocked = service.analyzeCommand("rm -rf /");
        assertFalse(blocked.allowed());
        assertEquals("BLOCKED", blocked.riskLevel());
        assertTrue(blocked.suggestedFix() != null && !blocked.suggestedFix().isBlank());

        var diag = service.diagnoseOutput("mvn test", "ERROR: Could not find artifact vip.mate:mate-base");
        assertTrue(diag.contains("mvn install"));
    }
}
