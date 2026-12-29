package vip.mate.agent.domain;

import org.junit.jupiter.api.Test;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.service.ConnectorCatalogDomainService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.domain.service.ConnectorSpecFingerprintService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectorDomainAndSecurityTest {

    private final ConnectorSecurityPolicyService policy = new ConnectorSecurityPolicyService();
    private final ConnectorCatalogDomainService catalog = new ConnectorCatalogDomainService();
    private final ConnectorSpecFingerprintService fingerprinter = new ConnectorSpecFingerprintService();

    @Test
    void catalogHasRichCoverageAndSearchWorks() {
        assertThat(catalog.listAll().size()).isGreaterThanOrEqualTo(38);
        assertThat(catalog.summarizeCategories().size()).isGreaterThanOrEqualTo(8);
        assertThat(catalog.findByKind("github")).isPresent();
        assertThat(catalog.findByKind("notion")).isPresent();
        assertThat(catalog.findByKind("ragflow")).isPresent();
        assertThat(catalog.search("ops", null)).isNotEmpty();
        assertThat(catalog.search(null, "飞书")).isNotEmpty();
    }

    @Test
    void ssrfPolicyBlocksPrivateLoopbackMetadataAndNonHttpSchemes() {
        assertThat(policy.validateRemoteEndpoint("https://mcp.linear.app/mcp", true, false).valid()).isTrue();
        assertThat(policy.validateRemoteEndpoint("http://mcp.linear.app/mcp", true, false).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("file:///etc/passwd", false, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://127.0.0.1/mcp", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://localhost/mcp", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://localhost./mcp", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://metadata.google.internal./x", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://169.254.169.254/latest", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://100.100.100.200/latest", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://[::1]/mcp", true, true).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("https://user:pass@example.com/mcp", true, false).valid()).isFalse();
        // Private RFC1918 blocked by default, allowed only when gateway explicitly opted in
        assertThat(policy.validateRemoteEndpoint("https://10.0.0.5/mcp", true, false).valid()).isFalse();
        assertThat(policy.validateRemoteEndpoint("http://10.0.0.5:8080/mcp", false, true).valid()).isTrue();
        // Loopback test flag strictly allows localhost only when explicitly passed by test code
        assertThat(policy.validateRemoteEndpoint("http://127.0.0.1:18080/mcp", true, false, true).valid()).isTrue();
    }

    @Test
    void stdioPolicyAllowsKnownRuntimesAndBlocksInjectionOrDangerousEnv() {
        assertThat(policy.validateStdioCommand("npx", List.of("-y", "@modelcontextprotocol/server-github"), Map.of("GITHUB_TOKEN", "x")).valid()).isTrue();
        assertThat(policy.validateStdioCommand("uvx", List.of("mcp-server-fetch"), Map.of()).valid()).isTrue();
        assertThat(policy.validateStdioCommand("bash", List.of("-c", "whoami"), Map.of()).valid()).isFalse();
        assertThat(policy.validateStdioCommand("npx", List.of("-y", "foo; rm -rf /"), Map.of()).valid()).isFalse();
        assertThat(policy.validateStdioCommand("node", List.of("server.js"), Map.of("LD_PRELOAD", "/tmp/evil.so")).valid()).isFalse();
        assertThat(policy.validateStdioCommand("node", List.of("server.js"), Map.of("LD_CUSTOM_HOOK", "1")).valid()).isFalse();
        assertThat(policy.validateStdioCommand("node", List.of("server.js"), Map.of("DYLD_FOO", "1")).valid()).isFalse();
        assertThat(policy.validateStdioCommand("node", List.of("server.js"), Map.of("GIT_SSH_COMMAND", "sh")).valid()).isFalse();
        assertThat(policy.validateStdioCommand("docker", List.of("run", "-v", "/:/host", "alpine"), Map.of()).valid()).isFalse();
        assertThat(policy.validateStdioCommand("node", List.of("server.js"), Map.of("NODE_OPTIONS", "--require /tmp/x")).valid()).isFalse();
    }

    @Test
    void secretMergePreservesOnBlankOrMaskAndClearsExplicitly() {
        Map<String, String> existing = Map.of("token", "ghp_real_secret_123", "extra", "keep_me");
        Map<String, String> merged = policy.mergeSecretMap(
                existing,
                Map.of("token", "******", "extra", "ghp****_me", "added", "new_val"),
                Set.of()
        );
        assertThat(merged).containsEntry("token", "ghp_real_secret_123")
                .containsEntry("extra", "keep_me")
                .containsEntry("added", "new_val");

        Map<String, String> cleared = policy.mergeSecretMap(existing, Map.of(), Set.of("extra"));
        assertThat(cleared).containsOnlyKeys("token");
    }

    @Test
    void fingerprintIsDeterministicAcrossMapOrderAndChangesOnSecretRotation() {
        String f1 = fingerprinter.compute(
                ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://mcp.example.com/mcp", "", List.of(),
                Map.of("a", "1", "b", "2"), Map.of("X-A", "1"), Map.of(), "tok1");
        String f2 = fingerprinter.compute(
                ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://mcp.example.com/mcp", "", List.of(),
                Map.of("b", "2", "a", "1"), Map.of("X-A", "1"), Map.of(), "tok1");
        String f3 = fingerprinter.compute(
                ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://mcp.example.com/mcp", "", List.of(),
                Map.of("a", "1", "b", "2"), Map.of("X-A", "1"), Map.of(), "tok2");
        assertThat(f1).isEqualTo(f2).isNotEqualTo(f3).hasSize(32);
    }

    @Test
    void visibilityEnforcesOwnerAllAndGroupsIsolation() {
        ConnectorInstanceAggregate priv = ConnectorInstanceAggregate.createFull(
                "1", "t1", "u1", "github", "GH", "GH", "", "engineering",
                ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://api.github.com", "{}", "", "", "", "[]", "", "", "[]",
                false, ConnectorVisibility.OWNER, "[]", "github", "fp", null, 15000, 8, 20);
        assertThat(priv.canBeAccessedBy("u1", List.of(), false)).isTrue();
        assertThat(priv.canBeAccessedBy("u2", List.of("g1"), false)).isFalse();
        assertThat(priv.canBeAccessedBy("u2", List.of(), true)).isTrue();

        priv.updateVisibility(ConnectorVisibility.GROUPS, "[\"g1\"]");
        assertThat(priv.canBeAccessedBy("u2", List.of("g1"), false)).isTrue();
        assertThat(priv.canBeAccessedBy("u2", List.of("g2"), false)).isFalse();

        priv.updateVisibility(ConnectorVisibility.ALL, "[]");
        assertThat(priv.canBeAccessedBy("u3", List.of(), false)).isTrue();
    }
}
