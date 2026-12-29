package vip.mate.agent.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import vip.mate.agent.application.command.ConnectorCommandService;
import vip.mate.agent.application.command.ConnectorRuntimeService;
import vip.mate.agent.domain.adapter.port.ConnectorHealthPort;
import vip.mate.agent.domain.adapter.port.ConnectorMcpClientPort;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter;
import vip.mate.agent.infrastructure.mcp.ConnectorRateLimiterService;
import vip.mate.agent.infrastructure.mcp.ConnectorToolCacheService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.base.constant.AuthHeaders;
import vip.mate.base.exception.BizException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class NativeToolCallingAndAllowlistTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void parsesOpenAiAndAnthropicNativeToolCalls() throws Exception {
        DynamicAgentLlmAdapter adapter = new DynamicAgentLlmAdapter(
                mock(vip.mate.agent.domain.adapter.repository.ILlmProviderRepository.class),
                new LlmProviderCatalogDomainService(),
                new LlmModelCapabilityClassifier(),
                new LlmHealthRegistry(),
                new MbtiPersonaCatalogService(),
                new ConnectorCryptoService("k"),
                null, null, mapper);

        String openAiJson = """
                {
                  "choices": [{
                    "message": {
                      "role": "assistant",
                      "content": null,
                      "tool_calls": [{
                        "id": "call_abc",
                        "type": "function",
                        "function": {"name": "github__search_repos", "arguments": "{\\"q\\":\\"matecloud\\"}"}
                      }]
                    }
                  }],
                  "usage": {"prompt_tokens": 50, "completion_tokens": 20, "total_tokens": 70}
                }
                """;
        LlmChatResult oa = adapter.parseOpenAiChatResponse("openai", "gpt-4o", openAiJson, 120);
        assertThat(oa.hasToolCalls()).isTrue();
        assertThat(oa.toolCalls()).hasSize(1);
        assertThat(oa.toolCalls().get(0).id()).isEqualTo("call_abc");
        assertThat(oa.toolCalls().get(0).name()).isEqualTo("github__search_repos");
        assertThat(oa.toolCalls().get(0).argumentsJson()).contains("matecloud");

        String anthropicJson = """
                {
                  "content": [
                    {"type": "text", "text": "Let me look that up."},
                    {"type": "tool_use", "id": "toolu_99", "name": "ragflow__search", "input": {"query": "DDD"}}
                  ],
                  "usage": {"input_tokens": 40, "output_tokens": 15}
                }
                """;
        LlmChatResult an = adapter.parseAnthropicChatResponse("anthropic", "claude-3-7", anthropicJson, 95);
        assertThat(an.hasToolCalls()).isTrue();
        assertThat(an.content()).isEqualTo("Let me look that up.");
        assertThat(an.toolCalls().get(0).id()).isEqualTo("toolu_99");
        assertThat(an.toolCalls().get(0).name()).isEqualTo("ragflow__search");
        assertThat(an.toolCalls().get(0).argumentsJson()).contains("DDD");
    }

    @Test
    void enforcesRealAuthContextGroupsAndAllowedToolsWhitelist() {
        List<ConnectorInstanceAggregate> store = new ArrayList<>();
        ConnectorInstanceAggregate groupConn = ConnectorInstanceAggregate.createFull(
                "c-grp", "0", "owner-1", "github", "GH Team", "GH Team", "", "engineering",
                ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, ConnectorTransportType.STREAMABLE_HTTP,
                "https://api.githubcopilot.com/mcp/", "{}", "", "", "", "[]", "", "", "[\"list_repos\"]",
                true, ConnectorVisibility.GROUPS, "[\"dept-42\"]", "github", "fp1", null, 15000, 8, 20);
        store.add(groupConn);

        IConnectorInstanceRepository repo = new IConnectorInstanceRepository() {
            @Override public Optional<ConnectorInstanceAggregate> findById(String id) {
                return store.stream().filter(c -> id.equals(c.getId())).findFirst();
            }
            @Override public List<ConnectorInstanceAggregate> findByTenant(String t) { return new ArrayList<>(store); }
            @Override public List<ConnectorInstanceAggregate> findByTenantAndKind(String t, String k) { return List.of(); }
            @Override public Optional<ConnectorInstanceAggregate> findCustomByTenantAndName(String t, String n) { return Optional.empty(); }
            @Override public void save(ConnectorInstanceAggregate c) { store.add(c); }
            @Override public void update(ConnectorInstanceAggregate c) {}
            @Override public void deleteById(String id) { store.removeIf(c -> id.equals(c.getId())); }
        };

        ConnectorCommandService cmdSvc = new ConnectorCommandService(repo, new ConnectorCryptoService("k"));
        ConnectorHealthPort healthPort = mock(ConnectorHealthPort.class);
        ConnectorRuntimeService runtime = new ConnectorRuntimeService(
                cmdSvc, mock(ConnectorToolCacheService.class), mock(ConnectorMcpClientPort.class),
                mock(ConnectorRateLimiterService.class), healthPort);

        // User in dept-42 can access GROUP connector
        MockHttpServletRequest reqAllowed = new MockHttpServletRequest();
        reqAllowed.addHeader(AuthHeaders.USER_ID, "u-member");
        reqAllowed.addHeader(AuthHeaders.DEPT_ID, "dept-42");
        reqAllowed.addHeader(AuthHeaders.ROLES, "developer");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(reqAllowed));

        assertThat(AgentAuthContext.isAdmin()).isFalse();
        assertThat(AgentAuthContext.currentGroupIds()).contains("dept-42", "developer");
        assertThat(cmdSvc.listInstances()).hasSize(1);
        assertThat(runtime.isToolAllowed(groupConn, "list_repos")).isTrue();
        assertThat(runtime.isToolAllowed(groupConn, "delete_repo")).isFalse();
        assertThatThrownBy(() -> runtime.invokeTool("c-grp", "delete_repo", Map.of()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("白名单");

        // User in another dept cannot see GROUP connector
        MockHttpServletRequest reqDenied = new MockHttpServletRequest();
        reqDenied.addHeader(AuthHeaders.USER_ID, "u-other");
        reqDenied.addHeader(AuthHeaders.DEPT_ID, "dept-99");
        reqDenied.addHeader(AuthHeaders.ROLES, "guest");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(reqDenied));
        assertThat(cmdSvc.listInstances()).isEmpty();
    }
}
