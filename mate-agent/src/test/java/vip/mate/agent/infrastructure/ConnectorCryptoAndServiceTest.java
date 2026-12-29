package vip.mate.agent.infrastructure;

import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorCommandService.ConnectorInstanceView;
import vip.mate.agent.application.command.ConnectorCommandService.CreateConnectorCommand;
import vip.mate.agent.application.command.ConnectorCommandService.CustomMcpSaveCommand;
import vip.mate.agent.application.command.ConnectorCommandService.UpdateConnectorCommand;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConnectorCryptoAndServiceTest {

    private IConnectorInstanceRepository inMemoryRepo(List<ConnectorInstanceAggregate> store) {
        return new IConnectorInstanceRepository() {
            @Override
            public Optional<ConnectorInstanceAggregate> findById(String id) {
                return store.stream().filter(c -> id.equals(c.getId())).findFirst();
            }

            @Override
            public List<ConnectorInstanceAggregate> findByTenant(String t) {
                return new ArrayList<>(store);
            }

            @Override
            public List<ConnectorInstanceAggregate> findByTenantAndKind(String t, String kind) {
                return store.stream().filter(c -> kind.equals(c.getKind())).toList();
            }

            @Override
            public Optional<ConnectorInstanceAggregate> findCustomByTenantAndName(String t, String name) {
                return store.stream()
                        .filter(c -> ConnectorInstanceAggregate.CUSTOM_MCP_KIND.equals(c.getKind()) && name.equals(c.getName()))
                        .findFirst();
            }

            @Override
            public void save(ConnectorInstanceAggregate c) {
                store.add(c);
            }

            @Override
            public void update(ConnectorInstanceAggregate c) {
            }

            @Override
            public void deleteById(String id) {
                store.removeIf(c -> id.equals(c.getId()));
            }
        };
    }

    @Test
    void encryptsWithUniqueIvMasksCredentialsAndBlocksSsrf() {
        ConnectorCryptoService crypto = new ConnectorCryptoService("secret-master-key-for-test-only");
        String e1 = crypto.encrypt("{\"token\":\"ghp_super_secret\"}");
        String e2 = crypto.encrypt("{\"token\":\"ghp_super_secret\"}");
        assertThat(e1).isNotEqualTo(e2).startsWith("v1:");
        assertThat(crypto.decrypt(e1)).isEqualTo("{\"token\":\"ghp_super_secret\"}");

        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        ConnectorCommandService svc = new ConnectorCommandService(inMemoryRepo(store), crypto);

        assertThat(svc.listCatalog()).hasSizeGreaterThanOrEqualTo(38);
        assertThat(svc.listCategories()).hasSizeGreaterThanOrEqualTo(8);

        ConnectorInstanceView view = svc.create(new CreateConnectorCommand(
                "github", "My GitHub", "engineering", ConnectorAuthKind.PERSONAL_TOKEN,
                ConnectorMcpMode.REMOTE, "https://api.github.com", "{\"token\":\"ghp_1234567890\"}", "[]"));
        assertThat(view.hasCredentials()).isTrue();
        assertThat(view.credentialsMasked()).doesNotContain("ghp_1234567890");
        assertThat(view.credentialKeysMasked().get("token")).contains("****").doesNotContain("1234567890");
        assertThat(store.get(0).getEncryptedCredentials()).startsWith("v1:").doesNotContain("ghp_1234567890");

        // Preserves existing secret when updated with blank/masked value
        ConnectorInstanceView updated = svc.update(view.id(), new UpdateConnectorCommand(
                "My GitHub v2", null, null, null, null, null, null, null,
                null, Map.of("token", "******"), Set.of(), null, null,
                null, null, null, null, null, true, ConnectorVisibility.ALL, List.of(),
                null, 20000, 12, 30
        ));
        assertThat(updated.name()).isEqualTo("My GitHub v2");
        assertThat(updated.defaultOpen()).isTrue();
        assertThat(updated.visibility()).isEqualTo("ALL");
        assertThat(crypto.decrypt(store.get(0).getEncryptedCredentials())).contains("ghp_1234567890");

        // Blocks SSRF metadata IP
        assertThatThrownBy(() -> svc.create(new CreateConnectorCommand(
                "custom", "Evil", "custom", ConnectorAuthKind.NONE,
                ConnectorMcpMode.REMOTE, "http://169.254.169.254/latest", "", "[]")))
                .isInstanceOf(BizException.class);
    }

    @Test
    void supportsCustomMcpCrudAndBlocksDuplicateOrUnsafeStdio() {
        ConnectorCryptoService crypto = new ConnectorCryptoService("secret-master-key-for-test-only");
        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        ConnectorCommandService svc = new ConnectorCommandService(inMemoryRepo(store), crypto);

        ConnectorInstanceView created = svc.createCustomMcp(new CustomMcpSaveCommand(
                "my-docs-mcp", "文档检索 MCP", "内部文档检索服务",
                ConnectorTransportType.STREAMABLE_HTTP, "https://mcp.example.com/mcp",
                Map.of("Authorization", "Bearer sk_live_abcdef123456"), Set.of(),
                null, null, null, Set.of(), true, ConnectorVisibility.OWNER, List.of(),
                "custom-mcp", 15000, 6, 15, true
        ));
        assertThat(created.kind()).isEqualTo("custom-mcp");
        assertThat(created.headerKeysMasked().get("Authorization")).contains("****").doesNotContain("abcdef123456");
        assertThat(svc.listCustomMcps()).hasSize(1);

        // Duplicate name rejected
        assertThatThrownBy(() -> svc.createCustomMcp(new CustomMcpSaveCommand(
                "my-docs-mcp", "Duplicate", "",
                ConnectorTransportType.STREAMABLE_HTTP, "https://mcp2.example.com/mcp",
                Map.of(), Set.of(), null, null, null, Set.of(), false, ConnectorVisibility.OWNER, List.of(),
                null, null, null, null, true
        ))).isInstanceOf(BizException.class);

        // Unsafe shell command rejected
        assertThatThrownBy(() -> svc.createCustomMcp(new CustomMcpSaveCommand(
                "evil-stdio", "Evil", "",
                ConnectorTransportType.STDIO, null,
                Map.of(), Set.of(), "bash", List.of("-c", "id"), Map.of(), Set.of(),
                false, ConnectorVisibility.OWNER, List.of(), null, null, null, null, true
        ))).isInstanceOf(BizException.class);
    }
}
