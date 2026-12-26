package vip.mate.agent.application.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorCatalogEntry;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.infrastructure.adapter.port.ImApprovalNotifierAdapter;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ConnectorCommandService {

    private static final List<ConnectorCatalogEntry> CATALOG = List.of(
            new ConnectorCatalogEntry("github", "GitHub", "GitHub 代码托管", "engineering",
                    ConnectorAuthKind.PERSONAL_TOKEN, ConnectorMcpMode.REMOTE, "https://api.github.com", "PR/Issue/Repo 自动化协作"),
            new ConnectorCatalogEntry("gitea", "Gitea", "Gitea 私有代码托管", "engineering",
                    ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, "", "内网 Gitea 仓库与 PR 操作"),
            new ConnectorCatalogEntry("feishu", "Feishu", "飞书办公套件", "office",
                    ConnectorAuthKind.API_KEY, ConnectorMcpMode.GATEWAY, "", "消息审批卡、文档与日程"),
            new ConnectorCatalogEntry("wecom", "WeCom", "企业微信", "office",
                    ConnectorAuthKind.API_KEY, ConnectorMcpMode.GATEWAY, "", "群机器人通知与审批回调"),
            new ConnectorCatalogEntry("dingtalk", "DingTalk", "钉钉", "office",
                    ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, "", "ActionCard 审批与群协作"),
            new ConnectorCatalogEntry("notion", "Notion", "Notion 知识库", "knowledge",
                    ConnectorAuthKind.OAUTH2, ConnectorMcpMode.REMOTE, "https://api.notion.com", "页面读写与知识检索"),
            new ConnectorCatalogEntry("dify", "Dify", "Dify 工作流", "ai",
                    ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.REMOTE, "", "外部 Dify Workflow 接入"),
            new ConnectorCatalogEntry("ragflow", "RAGFlow", "RAGFlow 知识引擎", "knowledge",
                    ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.GATEWAY, "", "深度文档解析与向量召回"),
            new ConnectorCatalogEntry("jira", "Jira", "Jira 项目管理", "engineering",
                    ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, "", "缺陷工单追踪与状态流转"),
            new ConnectorCatalogEntry("prometheus", "Prometheus", "Prometheus 监控", "ops",
                    ConnectorAuthKind.NONE, ConnectorMcpMode.GATEWAY, "", "PromQL 指标查询与 SLO 观测"),
            new ConnectorCatalogEntry("grafana", "Grafana", "Grafana 看板", "ops",
                    ConnectorAuthKind.API_KEY, ConnectorMcpMode.REMOTE, "", "面板告警查询与快照"),
            new ConnectorCatalogEntry("nacos", "Nacos", "Nacos 配置注册中心", "ops",
                    ConnectorAuthKind.CUSTOM_FIELDS, ConnectorMcpMode.INTERNAL, "", "服务列表与脱敏配置巡检")
    );

    private final IConnectorInstanceRepository repository;
    private final ConnectorCryptoService cryptoService;

    public record CreateConnectorCommand(String kind, String name, String category,
                                         ConnectorAuthKind authKind, ConnectorMcpMode mcpMode,
                                         String endpointUrl, String rawCredentials,
                                         String allowedToolsJson) {}

    public record ConnectorInstanceView(String id, String kind, String name, String category,
                                        String authKind, String mcpMode, String endpointUrl,
                                        boolean hasCredentials, String credentialsMasked,
                                        Integer enabled, String lastProbeStatus, String lastProbeMessage) {}

    public List<ConnectorCatalogEntry> listCatalog() {
        return CATALOG;
    }

    public List<ConnectorInstanceView> listInstances() {
        return repository.findByTenant(AgentAuthContext.currentTenantId()).stream()
                .map(this::toMaskedView).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView create(CreateConnectorCommand cmd) {
        if (cmd.mcpMode() == ConnectorMcpMode.REMOTE && cmd.endpointUrl() != null && !cmd.endpointUrl().isBlank()) {
            if (!ImApprovalNotifierAdapter.isSafeHttpsWebhook(cmd.endpointUrl())) {
                throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                        "Remote connector endpoint must be a public HTTPS URL: " + cmd.endpointUrl());
            }
        }
        String encrypted = (cmd.rawCredentials() == null || cmd.rawCredentials().isBlank())
                ? "" : cryptoService.encrypt(cmd.rawCredentials());
        ConnectorInstanceAggregate agg = ConnectorInstanceAggregate.create(
                SnowflakeUtil.newSnowflakeId(), AgentAuthContext.currentTenantId(),
                cmd.kind(), cmd.name(), cmd.category(), cmd.authKind(), cmd.mcpMode(),
                cmd.endpointUrl(), encrypted, cmd.allowedToolsJson());
        repository.save(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView toggle(String id, boolean enabled) {
        ConnectorInstanceAggregate agg = mustOwn(id);
        agg.toggle(enabled);
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorProbeResult probe(String id) {
        long start = System.currentTimeMillis();
        ConnectorInstanceAggregate agg = mustOwn(id);
        boolean reachable = true;
        String detail = "连接器模式 " + agg.getMcpMode() + " 配置有效";
        if (agg.getMcpMode() == ConnectorMcpMode.REMOTE && agg.getEndpointUrl() != null && !agg.getEndpointUrl().isBlank()) {
            if (!ImApprovalNotifierAdapter.isSafeHttpsWebhook(agg.getEndpointUrl())) {
                reachable = false;
                detail = "SSRF 拦截：远程地址必须为公网 HTTPS";
            }
        }
        String status = reachable ? "READY" : "BLOCKED";
        agg.recordProbe(status, detail);
        repository.update(agg);
        return new ConnectorProbeResult(id, reachable, status, detail, System.currentTimeMillis() - start);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        mustOwn(id);
        repository.deleteById(id);
    }

    private ConnectorInstanceAggregate mustOwn(String id) {
        ConnectorInstanceAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Connector not found"));
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }

    private ConnectorInstanceView toMaskedView(ConnectorInstanceAggregate c) {
        boolean hasCreds = c.getEncryptedCredentials() != null && !c.getEncryptedCredentials().isBlank();
        return new ConnectorInstanceView(
                c.getId(), c.getKind(), c.getName(), c.getCategory(),
                c.getAuthKind() == null ? null : c.getAuthKind().name(),
                c.getMcpMode() == null ? null : c.getMcpMode().name(),
                c.getEndpointUrl(), hasCreds, hasCreds ? "****** (AES-256-GCM)" : "",
                c.getEnabled(), c.getLastProbeStatus(), c.getLastProbeMessage());
    }
}
