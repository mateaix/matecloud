package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.service.SandboxCommandPolicyService;
import vip.mate.agent.types.enums.ToolRiskLevel;
import vip.mate.base.exception.BizException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SandboxCommandPolicyServiceTest {

    private final SandboxCommandPolicyService policy = new SandboxCommandPolicyService();

    @Test
    void allowlistedCommandsAreTokenizedAndClassified() {
        List<String> gitStatus = policy.tokenizeAndValidate("git status --short");
        assertThat(gitStatus).containsExactly("git", "status", "--short");
        assertThat(policy.classifyCommand(gitStatus)).isEqualTo(ToolRiskLevel.L0);

        List<String> mvnTest = policy.tokenizeAndValidate("mvn test -pl mate-agent -B");
        assertThat(policy.classifyCommand(mvnTest)).isEqualTo(ToolRiskLevel.L1);

        List<String> pnpmBuild = policy.tokenizeAndValidate("pnpm build");
        assertThat(policy.classifyCommand(pnpmBuild)).isEqualTo(ToolRiskLevel.L1);

        List<String> gitPush = policy.tokenizeAndValidate("git push origin dev");
        assertThat(policy.classifyCommand(gitPush)).isEqualTo(ToolRiskLevel.L2);
    }

    @Test
    void shellInjectionAndDangerousBinariesAreBlocked() {
        assertThatThrownBy(() -> policy.tokenizeAndValidate("ls; rm -rf /"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.tokenizeAndValidate("cat a | grep b"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.tokenizeAndValidate("git status $(whoami)"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.tokenizeAndValidate("sudo ls"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.tokenizeAndValidate("cat .git/config"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.tokenizeAndValidate("cat ../secret"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.classifyCommand(policy.tokenizeAndValidate("find . -delete")))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.classifyCommand(policy.tokenizeAndValidate("git -c core.pager=sh status")))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.classifyCommand(policy.tokenizeAndValidate("mvn -s /tmp/evil.xml test")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void pathValidationBlocksTraversalAndGitInternals() {
        assertThat(policy.validateSafeRelativePath("")).isEqualTo("");
        assertThat(policy.validateSafeRelativePath("./src/Main.java")).isEqualTo("src/Main.java");
        assertThatThrownBy(() -> policy.validateSafeRelativePath("../etc/passwd"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.validateSafeRelativePath("/etc/passwd"))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> policy.validateSafeRelativePath(".git/HEAD"))
                .isInstanceOf(BizException.class);
    }
}
