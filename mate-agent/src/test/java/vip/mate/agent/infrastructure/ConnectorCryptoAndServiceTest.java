package vip.mate.agent.infrastructure;

import org.junit.jupiter.api.Test;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorCommandService.ConnectorInstanceView;
import vip.mate.agent.application.command.ConnectorCommandService.CreateConnectorCommand;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConnectorCryptoAndServiceTest {

    @Test
    void encryptsWithUniqueIvMasksCredentialsAndBlocksSsrf() {
        ConnectorCryptoService crypto = new ConnectorCryptoService("secret-master-key-for-test-only");
        String e1 = crypto.encrypt("{\"token\":\"ghp_super_secret\"}");
        String e2 = crypto.encrypt("{\"token\":\"ghp_super_secret\"}");
        assertThat(e1).isNotEqualTo(e2).startsWith("v1:");
        assertThat(crypto.decrypt(e1)).isEqualTo("{\"token\":\"ghp_super_secret\"}");

        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        ConnectorCommandService svc = new ConnectorCommandService(new IConnectorInstanceRepository() {
            @Override public Optional<ConnectorInstanceAggregate> findById(String id) {
                return store.stream().filter(c -> id.equals(c.getId())).findFirst();
            }
            @Override public List<ConnectorInstanceAggregate> findByTenant(String t) { return store; }
            @Override public void save(ConnectorInstanceAggregate c) { store.add(c); }
            @Override public void update(ConnectorInstanceAggregate c) {}
            @Override public void deleteById(String id) { store.removeIf(c -> id.equals(c.getId())); }
        }, crypto);

        assertThat(svc.listCatalog()).hasSize(12);
        ConnectorInstanceView view = svc.create(new CreateConnectorCommand(
                "github", "My GitHub", "engineering", ConnectorAuthKind.PERSONAL_TOKEN,
                ConnectorMcpMode.REMOTE, "https://api.github.com", "{\"token\":\"ghp_123\"}", "[]"));
        assertThat(view.hasCredentials()).isTrue();
        assertThat(view.credentialsMasked()).doesNotContain("ghp_123");
        assertThat(store.get(0).getEncryptedCredentials()).startsWith("v1:").doesNotContain("ghp_123");

        assertThatThrownBy(() -> svc.create(new CreateConnectorCommand(
                "custom", "Evil", "custom", ConnectorAuthKind.NONE,
                ConnectorMcpMode.REMOTE, "http://169.254.169.254/latest", "", "[]")))
                .isInstanceOf(BizException.class);
    }
}
