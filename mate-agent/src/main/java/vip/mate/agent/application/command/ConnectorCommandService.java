package vip.mate.agent.application.command;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.port.ConnectorClusterSyncPort;
import vip.mate.agent.domain.adapter.port.ConnectorMcpClientPort;
import vip.mate.agent.domain.adapter.repository.IConnectorInstanceRepository;
import vip.mate.agent.domain.model.aggregate.ConnectorInstanceAggregate;
import vip.mate.agent.domain.model.valobj.ConnectorCatalogEntry;
import vip.mate.agent.domain.model.valobj.ConnectorCategorySummary;
import vip.mate.agent.domain.model.valobj.ConnectorProbeResult;
import vip.mate.agent.domain.model.valobj.ConnectorSpec;
import vip.mate.agent.domain.model.valobj.ConnectorToolDescriptor;
import vip.mate.agent.domain.service.ConnectorCatalogDomainService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService;
import vip.mate.agent.domain.service.ConnectorSecurityPolicyService.ValidationResult;
import vip.mate.agent.domain.service.ConnectorSpecFingerprintService;
import vip.mate.agent.infrastructure.authz.AgentRebacGuard;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.api.authz.dto.ListObjectsResponse;
import vip.mate.agent.types.enums.ConnectorAuthKind;
import vip.mate.agent.types.enums.ConnectorAuthStatus;
import vip.mate.agent.types.enums.ConnectorMcpMode;
import vip.mate.agent.types.enums.ConnectorTransportType;
import vip.mate.agent.types.enums.ConnectorVisibility;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Orchestrates connector catalog browsing, instance lifecycle CRUD, custom MCP servers,
 * secret encryption/masking/preserve-on-blank, SSRF & STDIO security enforcement,
 * deterministic spec fingerprinting, and cluster-wide eviction broadcasts.
 */
@Slf4j
@Service
public class ConnectorCommandService {

    private static final TypeReference<Map<String, String>> MAP_STRING_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<String>> LIST_STRING_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<String, Object>> MAP_OBJ_TYPE = new TypeReference<>() {};

    private final IConnectorInstanceRepository repository;
    private final ConnectorCryptoService cryptoService;
    private final ConnectorCatalogDomainService catalogService;
    private final ConnectorSecurityPolicyService securityPolicy;
    private final ConnectorSpecFingerprintService fingerprintService;
    private final ObjectMapper objectMapper;
    private final ConnectorClusterSyncPort clusterSyncPort;
    private final ObjectProvider<ConnectorMcpClientPort> mcpClientPortProvider;
    private AgentRebacGuard rebacGuard;

    @Value("${mate.agent.connector.allow-private-gateway:false}")
    private boolean allowPrivateGateway = false;

    @Autowired
    public ConnectorCommandService(IConnectorInstanceRepository repository,
                                   ConnectorCryptoService cryptoService,
                                   ConnectorCatalogDomainService catalogService,
                                   ConnectorSecurityPolicyService securityPolicy,
                                   ConnectorSpecFingerprintService fingerprintService,
                                   ObjectMapper objectMapper,
                                   ConnectorClusterSyncPort clusterSyncPort,
                                   ObjectProvider<ConnectorMcpClientPort> mcpClientPortProvider) {
        this.repository = repository;
        this.cryptoService = cryptoService;
        this.catalogService = catalogService;
        this.securityPolicy = securityPolicy;
        this.fingerprintService = fingerprintService;
        this.objectMapper = objectMapper;
        this.clusterSyncPort = clusterSyncPort;
        this.mcpClientPortProvider = mcpClientPortProvider;
    }

    @Autowired(required = false)
    public void setRebacGuard(AgentRebacGuard rebacGuard) {
        this.rebacGuard = rebacGuard;
    }

    private boolean isRebacActive() {
        return rebacGuard != null && rebacGuard.isRebacActive();
    }

    /** Convenience constructor for unit tests without Spring context. */
    public ConnectorCommandService(IConnectorInstanceRepository repository,
                                   ConnectorCryptoService cryptoService) {
        this(repository, cryptoService, new ConnectorCatalogDomainService(),
                new ConnectorSecurityPolicyService(), new ConnectorSpecFingerprintService(),
                new ObjectMapper(), null, null);
    }

    public record CreateConnectorCommand(
            String kind,
            String name,
            String displayName,
            String description,
            String category,
            ConnectorAuthKind authKind,
            ConnectorMcpMode mcpMode,
            ConnectorTransportType transportType,
            String endpointUrl,
            String configJson,
            String rawCredentials,
            Map<String, String> credentials,
            Map<String, String> headers,
            String command,
            List<String> args,
            Map<String, String> env,
            String allowedToolsJson,
            Boolean defaultOpen,
            ConnectorVisibility visibility,
            List<String> groupIds,
            String avatarIcon,
            Integer timeoutMs,
            Integer maxConcurrency,
            Integer rateLimitQps
    ) {
        public CreateConnectorCommand(String kind, String name, String category,
                                      ConnectorAuthKind authKind, ConnectorMcpMode mcpMode,
                                      String endpointUrl, String rawCredentials,
                                      String allowedToolsJson) {
            this(kind, name, name, "", category, authKind, mcpMode, null, endpointUrl, "{}",
                    rawCredentials, null, null, "", null, null, allowedToolsJson,
                    false, ConnectorVisibility.OWNER, null, kind, 15000, 8, 20);
        }
    }

    public record UpdateConnectorCommand(
            String name,
            String displayName,
            String description,
            ConnectorAuthKind authKind,
            ConnectorMcpMode mcpMode,
            ConnectorTransportType transportType,
            String endpointUrl,
            String configJson,
            String rawCredentials,
            Map<String, String> credentials,
            Set<String> clearCredentialKeys,
            Map<String, String> headers,
            Set<String> clearHeaderKeys,
            String command,
            List<String> args,
            Map<String, String> env,
            Set<String> clearEnvKeys,
            String allowedToolsJson,
            Boolean defaultOpen,
            ConnectorVisibility visibility,
            List<String> groupIds,
            String avatarIcon,
            Integer timeoutMs,
            Integer maxConcurrency,
            Integer rateLimitQps
    ) {}

    public record DraftTestCommand(
            String connectorId,
            String kind,
            String name,
            ConnectorAuthKind authKind,
            ConnectorMcpMode mcpMode,
            ConnectorTransportType transportType,
            String endpointUrl,
            String rawCredentials,
            Map<String, String> credentials,
            Map<String, String> headers,
            String command,
            List<String> args,
            Map<String, String> env,
            Integer timeoutMs
    ) {}

    public record VisibilityUpdateCommand(
            ConnectorVisibility visibility,
            List<String> groupIds
    ) {}

    public record CustomMcpSaveCommand(
            String name,
            String displayName,
            String description,
            ConnectorTransportType transportType,
            String endpointUrl,
            Map<String, String> headers,
            Set<String> clearHeaderKeys,
            String command,
            List<String> args,
            Map<String, String> env,
            Set<String> clearEnvKeys,
            Boolean defaultOpen,
            ConnectorVisibility visibility,
            List<String> groupIds,
            String avatarIcon,
            Integer timeoutMs,
            Integer maxConcurrency,
            Integer rateLimitQps,
            Boolean enabled
    ) {}

    public record ConnectorInstanceView(
            String id,
            String kind,
            String name,
            String displayName,
            String description,
            String category,
            String authKind,
            String mcpMode,
            String transportType,
            String endpointUrl,
            boolean hasCredentials,
            String credentialsMasked,
            Map<String, String> credentialKeysMasked,
            Map<String, String> headerKeysMasked,
            String command,
            List<String> args,
            Map<String, String> envKeysMasked,
            List<String> allowedTools,
            boolean defaultOpen,
            String visibility,
            List<String> groupIds,
            String ownerUserId,
            String avatarIcon,
            String specFingerprint,
            int cachedToolCount,
            String authStatus,
            int timeoutMs,
            int maxConcurrency,
            int rateLimitQps,
            Integer enabled,
            String lastProbeStatus,
            String lastProbeMessage,
            LocalDateTime lastProbeAt
    ) {}

    public List<ConnectorCatalogEntry> listCatalog() {
        return catalogService.listAll();
    }

    public List<ConnectorCatalogEntry> searchCatalog(String category, String query) {
        return catalogService.search(category, query);
    }

    public List<ConnectorCategorySummary> listCategories() {
        return catalogService.summarizeCategories();
    }

    public List<ConnectorInstanceView> listInstances() {
        return listAccessibleAggregates().stream()
                .map(this::toMaskedView)
                .toList();
    }

    public List<ConnectorInstanceView> listCustomMcps() {
        String tenantId = AgentAuthContext.currentTenantId();
        if (isRebacActive()) {
            ListObjectsResponse resp = rebacGuard.listUsableConnectorIds();
            if (resp != null && !resp.isTruncated()) {
                return repository.findByTenantAndIds(tenantId, resp.getObjectIds(), ConnectorInstanceAggregate.CUSTOM_MCP_KIND)
                        .stream().map(this::toMaskedView).toList();
            }
            return rebacGuard.filterUsableConnectorsByBatchCheck(
                            repository.findByTenantAndKind(tenantId, ConnectorInstanceAggregate.CUSTOM_MCP_KIND))
                    .stream().map(this::toMaskedView).toList();
        }
        String userId = AgentAuthContext.currentUserId();
        List<String> groups = AgentAuthContext.currentGroupIds();
        boolean isAdmin = AgentAuthContext.isAdmin();
        return repository.findByTenantAndKind(tenantId, ConnectorInstanceAggregate.CUSTOM_MCP_KIND).stream()
                .filter(c -> c.canBeAccessedBy(userId, groups, isAdmin))
                .map(this::toMaskedView)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView create(CreateConnectorCommand cmd) {
        String tenantId = AgentAuthContext.currentTenantId();
        String userId = AgentAuthContext.currentUserId();
        if (ConnectorInstanceAggregate.CUSTOM_MCP_KIND.equalsIgnoreCase(cmd.kind())) {
            ValidationResult nameCheck = securityPolicy.validateCustomServerName(cmd.name());
            if (!nameCheck.valid()) {
                throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), nameCheck.reason());
            }
            if (repository.findCustomByTenantAndName(tenantId, cmd.name().trim()).isPresent()) {
                throw new BizException(AgentErrorCode.CONNECTOR_DUPLICATE_NAME.getCode(),
                        "自定义 MCP 服务名称已存在: " + cmd.name().trim());
            }
        }
        String safeDisplayName = cmd.displayName();
        if (safeDisplayName != null && safeDisplayName.trim().length() > 64) {
            safeDisplayName = safeDisplayName.trim().substring(0, 64);
        }
        ConnectorCatalogEntry entry = catalogService.findByKind(cmd.kind()).orElse(null);

        ConnectorAuthKind authKind = cmd.authKind() != null ? cmd.authKind()
                : (entry != null ? entry.authKind() : ConnectorAuthKind.API_KEY);
        ConnectorMcpMode mcpMode = cmd.mcpMode() != null ? cmd.mcpMode()
                : (entry != null ? entry.mcpMode() : ConnectorMcpMode.REMOTE);
        ConnectorTransportType transport = cmd.transportType() != null ? cmd.transportType()
                : (entry != null ? entry.transportType() : inferTransport(mcpMode));
        String category = (cmd.category() != null && !cmd.category().isBlank()) ? cmd.category().trim()
                : (entry != null ? entry.category() : "custom");
        String endpoint = (cmd.endpointUrl() != null && !cmd.endpointUrl().isBlank())
                ? cmd.endpointUrl().trim()
                : (entry != null ? entry.defaultEndpoint() : "");

        Map<String, String> credMap = resolveIncomingCredentials(cmd.rawCredentials(), cmd.credentials());
        Map<String, String> headerMap = sanitizeMap(cmd.headers());
        List<String> argsList = sanitizeArgs(cmd.args());
        Map<String, String> envMap = sanitizeMap(cmd.env());

        enforceSecurityPolicy(mcpMode, transport, endpoint, cmd.command(), argsList, envMap);

        String fingerprint = fingerprintService.compute(mcpMode, transport, endpoint, cmd.command(),
                argsList, credMap, headerMap, envMap, "");

        ConnectorInstanceAggregate agg = ConnectorInstanceAggregate.createFull(
                SnowflakeUtil.newSnowflakeId(),
                tenantId,
                userId,
                cmd.kind(),
                cmd.name(),
                safeDisplayName,
                cmd.description() != null ? cmd.description() : (entry != null ? entry.description() : ""),
                category,
                authKind,
                mcpMode,
                transport,
                endpoint,
                cmd.configJson(),
                encryptMap(credMap),
                encryptMap(headerMap),
                cmd.command(),
                writeJson(argsList, "[]"),
                encryptMap(envMap),
                "",
                cmd.allowedToolsJson(),
                Boolean.TRUE.equals(cmd.defaultOpen()),
                cmd.visibility() == null ? ConnectorVisibility.OWNER : cmd.visibility(),
                writeJson(sanitizeArgs(cmd.groupIds()), "[]"),
                cmd.avatarIcon() != null && !cmd.avatarIcon().isBlank()
                        ? cmd.avatarIcon() : (entry != null ? entry.icon() : cmd.kind()),
                fingerprint,
                authKind == ConnectorAuthKind.OAUTH2 && credMap.isEmpty()
                        ? ConnectorAuthStatus.REQUIRED : ConnectorAuthStatus.OK,
                cmd.timeoutMs(),
                cmd.maxConcurrency(),
                cmd.rateLimitQps()
        );
        repository.save(agg);
        if (isRebacActive()) {
            rebacGuard.syncConnectorCreated(agg, readList(agg.getGroupIdsJson()));
        }
        broadcastEvict(agg, "CREATED");
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView update(String id, UpdateConnectorCommand cmd) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        ConnectorMcpMode nextMode = cmd.mcpMode() != null ? cmd.mcpMode() : agg.getMcpMode();
        ConnectorTransportType nextTransport = cmd.transportType() != null ? cmd.transportType() : agg.getTransportType();
        String nextEndpoint = cmd.endpointUrl() != null ? cmd.endpointUrl().trim() : agg.getEndpointUrl();
        String nextCommand = cmd.command() != null ? cmd.command().trim() : agg.getCommand();
        List<String> nextArgs = cmd.args() != null ? sanitizeArgs(cmd.args()) : readList(agg.getArgsJson());

        Map<String, String> existingCreds = decryptMap(agg.getEncryptedCredentials());
        Map<String, String> incomingCreds = resolveIncomingCredentials(cmd.rawCredentials(), cmd.credentials());
        Map<String, String> mergedCreds = (cmd.rawCredentials() == null && cmd.credentials() == null && cmd.clearCredentialKeys() == null)
                ? existingCreds
                : securityPolicy.mergeSecretMap(existingCreds, incomingCreds, cmd.clearCredentialKeys());

        Map<String, String> existingHeaders = decryptMap(agg.getHeadersEncrypted());
        Map<String, String> mergedHeaders = (cmd.headers() == null && cmd.clearHeaderKeys() == null)
                ? existingHeaders
                : securityPolicy.mergeSecretMap(existingHeaders, cmd.headers(), cmd.clearHeaderKeys());

        Map<String, String> existingEnv = decryptMap(agg.getEnvEncrypted());
        Map<String, String> mergedEnv = (cmd.env() == null && cmd.clearEnvKeys() == null)
                ? existingEnv
                : securityPolicy.mergeSecretMap(existingEnv, cmd.env(), cmd.clearEnvKeys());

        enforceSecurityPolicy(nextMode, nextTransport, nextEndpoint, nextCommand, nextArgs, mergedEnv);

        String oauthToken = extractOAuthAccessToken(agg);
        String fingerprint = fingerprintService.compute(nextMode, nextTransport, nextEndpoint, nextCommand,
                nextArgs, mergedCreds, mergedHeaders, mergedEnv, oauthToken);

        boolean specChanged = !fingerprint.equals(agg.getSpecFingerprint());
        agg.updateConfig(
                cmd.name(), cmd.displayName(), cmd.description(),
                cmd.authKind(), nextMode, nextTransport, nextEndpoint,
                cmd.configJson(), encryptMap(mergedCreds), encryptMap(mergedHeaders),
                nextCommand, writeJson(nextArgs, "[]"), encryptMap(mergedEnv),
                cmd.allowedToolsJson(), cmd.avatarIcon(), fingerprint,
                cmd.timeoutMs(), cmd.maxConcurrency(), cmd.rateLimitQps()
        );
        if (cmd.defaultOpen() != null) {
            agg.updateDefaultOpen(cmd.defaultOpen());
        }
        ConnectorVisibility oldVis = agg.getVisibility();
        List<String> oldGroups = readList(agg.getGroupIdsJson());
        if (cmd.visibility() != null || cmd.groupIds() != null) {
            agg.updateVisibility(cmd.visibility(), cmd.groupIds() == null ? null : writeJson(sanitizeArgs(cmd.groupIds()), "[]"));
        }
        if (specChanged) {
            agg.updateCachedTools(0, "[]");
            agg.recordProbe("UNPROBED", "配置已变更，待重新探测");
        }
        if (isRebacActive() && (cmd.visibility() != null || cmd.groupIds() != null)) {
            rebacGuard.syncConnectorVisibilityChanged(agg, oldVis, oldGroups,
                    agg.getVisibility(), readList(agg.getGroupIdsJson()));
        }
        repository.update(agg);
        broadcastEvict(agg, "UPDATED");
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView createCustomMcp(CustomMcpSaveCommand cmd) {
        ValidationResult nameCheck = securityPolicy.validateCustomServerName(cmd.name());
        if (!nameCheck.valid()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), nameCheck.reason());
        }
        String tenantId = AgentAuthContext.currentTenantId();
        String trimmedName = cmd.name().trim();
        if (repository.findCustomByTenantAndName(tenantId, trimmedName).isPresent()) {
            throw new BizException(AgentErrorCode.CONNECTOR_DUPLICATE_NAME.getCode(),
                    "自定义 MCP 服务名称已存在: " + trimmedName);
        }
        ConnectorTransportType transport = cmd.transportType() == null
                ? ConnectorTransportType.STREAMABLE_HTTP : cmd.transportType();
        ConnectorMcpMode mode = transport == ConnectorTransportType.STDIO
                ? ConnectorMcpMode.STDIO : ConnectorMcpMode.REMOTE;

        CreateConnectorCommand createCmd = new CreateConnectorCommand(
                ConnectorInstanceAggregate.CUSTOM_MCP_KIND,
                trimmedName,
                cmd.displayName() == null || cmd.displayName().isBlank() ? trimmedName : cmd.displayName(),
                cmd.description(),
                "custom",
                ConnectorAuthKind.CUSTOM_FIELDS,
                mode,
                transport,
                cmd.endpointUrl(),
                "{}",
                null,
                Map.of(),
                cmd.headers(),
                cmd.command(),
                cmd.args(),
                cmd.env(),
                "[]",
                cmd.defaultOpen(),
                cmd.visibility(),
                cmd.groupIds(),
                cmd.avatarIcon() == null || cmd.avatarIcon().isBlank() ? "custom-mcp" : cmd.avatarIcon(),
                cmd.timeoutMs(),
                cmd.maxConcurrency(),
                cmd.rateLimitQps()
        );
        ConnectorInstanceView view = create(createCmd);
        if (Boolean.FALSE.equals(cmd.enabled())) {
            return toggle(view.id(), false);
        }
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView updateCustomMcp(String id, CustomMcpSaveCommand cmd) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        if (!agg.isCustomMcp()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "目标连接器不是自定义 MCP 实例");
        }
        if (cmd.name() != null && !cmd.name().isBlank()) {
            ValidationResult nameCheck = securityPolicy.validateCustomServerName(cmd.name());
            if (!nameCheck.valid()) {
                throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), nameCheck.reason());
            }
            String trimmedName = cmd.name().trim();
            if (!trimmedName.equals(agg.getName())
                    && repository.findCustomByTenantAndName(agg.getTenantId(), trimmedName).isPresent()) {
                throw new BizException(AgentErrorCode.CONNECTOR_DUPLICATE_NAME.getCode(),
                        "自定义 MCP 服务名称已存在: " + trimmedName);
            }
        }
        ConnectorTransportType transport = cmd.transportType() != null ? cmd.transportType() : agg.getTransportType();
        ConnectorMcpMode mode = transport == ConnectorTransportType.STDIO
                ? ConnectorMcpMode.STDIO : ConnectorMcpMode.REMOTE;

        UpdateConnectorCommand upd = new UpdateConnectorCommand(
                cmd.name(), cmd.displayName(), cmd.description(),
                ConnectorAuthKind.CUSTOM_FIELDS, mode, transport, cmd.endpointUrl(),
                null, null, null, null,
                cmd.headers(), cmd.clearHeaderKeys(),
                cmd.command(), cmd.args(),
                cmd.env(), cmd.clearEnvKeys(),
                null, cmd.defaultOpen(), cmd.visibility(), cmd.groupIds(),
                cmd.avatarIcon(), cmd.timeoutMs(), cmd.maxConcurrency(), cmd.rateLimitQps()
        );
        ConnectorInstanceView view = update(id, upd);
        if (cmd.enabled() != null) {
            return toggle(id, cmd.enabled());
        }
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView patchCustomMcp(String id, Map<String, Object> patch) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        if (!agg.isCustomMcp()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "目标连接器不是自定义 MCP 实例");
        }
        boolean changed = false;
        if (patch.containsKey("enabled")) {
            agg.toggle(Boolean.TRUE.equals(patch.get("enabled")));
            changed = true;
        }
        if (patch.containsKey("defaultOpen")) {
            agg.updateDefaultOpen(Boolean.TRUE.equals(patch.get("defaultOpen")));
            changed = true;
        }
        if (patch.containsKey("visibility")) {
            ConnectorVisibility vis;
            try {
                vis = ConnectorVisibility.valueOf(String.valueOf(patch.get("visibility")).trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                        "无效的可见性取值，仅支持 OWNER / ALL / GROUPS");
            }
            ConnectorVisibility oldVis = agg.getVisibility();
            List<String> oldGroups = readList(agg.getGroupIdsJson());
            List<String> groups = patch.get("groupIds") instanceof List<?> l
                    ? l.stream().map(String::valueOf).toList() : null;
            agg.updateVisibility(vis, groups == null ? null : writeJson(groups, "[]"));
            if (isRebacActive()) {
                rebacGuard.syncConnectorVisibilityChanged(agg, oldVis, oldGroups,
                        agg.getVisibility(), readList(agg.getGroupIdsJson()));
            }
            changed = true;
        }
        if (patch.containsKey("displayName") || patch.containsKey("description") || patch.containsKey("avatarIcon")) {
            agg.updateConfig(
                    null,
                    patch.get("displayName") == null ? null : String.valueOf(patch.get("displayName")),
                    patch.get("description") == null ? null : String.valueOf(patch.get("description")),
                    null, null, null, null, null, null, null, null, null, null, null,
                    patch.get("avatarIcon") == null ? null : String.valueOf(patch.get("avatarIcon")),
                    null, null, null, null
            );
            changed = true;
        }
        if (changed) {
            repository.update(agg);
            broadcastEvict(agg, "PATCHED");
        }
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView toggle(String id, boolean enabled) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        agg.toggle(enabled);
        repository.update(agg);
        broadcastEvict(agg, enabled ? "ENABLED" : "DISABLED");
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView updateDefaultOpen(String id, boolean defaultOpen) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        agg.updateDefaultOpen(defaultOpen);
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView updateVisibility(String id, VisibilityUpdateCommand cmd) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        ConnectorVisibility oldVis = agg.getVisibility();
        List<String> oldGroups = readList(agg.getGroupIdsJson());
        agg.updateVisibility(cmd.visibility(), writeJson(sanitizeArgs(cmd.groupIds()), "[]"));
        if (isRebacActive()) {
            rebacGuard.syncConnectorVisibilityChanged(agg, oldVis, oldGroups,
                    agg.getVisibility(), readList(agg.getGroupIdsJson()));
        }
        repository.update(agg);
        return toMaskedView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorInstanceView updateAllowedTools(String id, List<String> allowedTools) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        List<String> cleaned = sanitizeArgs(allowedTools);
        agg.updateConfig(null, null, null, null, null, null, null, null, null, null,
                null, null, null, writeJson(cleaned, "[]"), null, null, null, null, null);
        repository.update(agg);
        broadcastEvict(agg, "ALLOWLIST_UPDATED");
        return toMaskedView(agg);
    }

    public List<String> allowedToolsFor(ConnectorInstanceAggregate agg) {
        if (agg == null || agg.getAllowedToolsJson() == null || agg.getAllowedToolsJson().isBlank()) {
            return List.of();
        }
        return readList(agg.getAllowedToolsJson());
    }

    @Transactional(rollbackFor = Exception.class)
    public ConnectorProbeResult probe(String id) {
        long start = System.currentTimeMillis();
        ConnectorInstanceAggregate agg = mustRead(id);
        ConnectorSpec spec = buildRuntimeSpec(agg);
        ConnectorMcpClientPort clientPort = mcpClientPortProvider == null ? null : mcpClientPortProvider.getIfAvailable();

        if (clientPort != null) {
            ConnectorProbeResult res = clientPort.probe(spec);
            if (res.reachable()) {
                agg.recordProbeSuccess(res.status(), res.detail(), res.toolCount(),
                        writeJson(res.tools(), "[]"), parseAuthStatus(res.authStatus()));
            } else {
                agg.recordProbeFailure(res.status(), res.detail(), parseAuthStatus(res.authStatus()));
            }
            repository.update(agg);
            return res;
        }

        ValidationResult policy = validateSpecPolicy(spec);
        boolean reachable = policy.valid();
        String status = reachable ? "READY" : "BLOCKED";
        String detail = reachable
                ? "配置与安全策略校验通过（模式 " + agg.getMcpMode() + " / " + agg.getTransportType() + "）"
                : policy.reason();
        agg.recordProbe(status, detail);
        repository.update(agg);
        return new ConnectorProbeResult(id, reachable, status, detail,
                System.currentTimeMillis() - start, 0, List.of(), reachable ? "" : "POLICY_DENIED", 0, "OK");
    }

    public ConnectorProbeResult testDraft(DraftTestCommand cmd) {
        long start = System.currentTimeMillis();
        Map<String, String> existingCreds = Map.of();
        Map<String, String> existingHeaders = Map.of();
        Map<String, String> existingEnv = Map.of();
        String oauthToken = "";
        if (cmd.connectorId() != null && !cmd.connectorId().isBlank()) {
            ConnectorInstanceAggregate existing = mustRead(cmd.connectorId());
            existingCreds = decryptMap(existing.getEncryptedCredentials());
            existingHeaders = decryptMap(existing.getHeadersEncrypted());
            existingEnv = decryptMap(existing.getEnvEncrypted());
            oauthToken = extractOAuthAccessToken(existing);
        }

        ConnectorMcpMode mode = cmd.mcpMode() == null ? ConnectorMcpMode.REMOTE : cmd.mcpMode();
        ConnectorTransportType transport = cmd.transportType() == null ? inferTransport(mode) : cmd.transportType();
        String endpoint = cmd.endpointUrl() == null ? "" : cmd.endpointUrl().trim();
        List<String> args = sanitizeArgs(cmd.args());
        Map<String, String> creds = securityPolicy.mergeSecretMap(
                existingCreds, resolveIncomingCredentials(cmd.rawCredentials(), cmd.credentials()), Set.of());
        Map<String, String> headers = securityPolicy.mergeSecretMap(existingHeaders, cmd.headers(), Set.of());
        Map<String, String> env = securityPolicy.mergeSecretMap(existingEnv, cmd.env(), Set.of());

        ValidationResult policy = checkSecurityPolicy(mode, transport, endpoint, cmd.command(), args, env);
        if (!policy.valid()) {
            return new ConnectorProbeResult("draft", false, "BLOCKED", policy.reason(),
                    System.currentTimeMillis() - start, 0, List.of(), "POLICY_DENIED", 0, "OK");
        }

        String fp = fingerprintService.compute(mode, transport, endpoint, cmd.command(), args, creds, headers, env, oauthToken);
        ConnectorSpec spec = new ConnectorSpec(
                cmd.connectorId() == null ? "draft" : cmd.connectorId(),
                AgentAuthContext.currentTenantId(),
                cmd.kind() == null ? "custom" : cmd.kind(),
                mode, transport, endpoint, cmd.command(), args, headers, env, creds, oauthToken,
                cmd.timeoutMs() == null ? 15000 : cmd.timeoutMs(), 2, fp
        );
        ConnectorMcpClientPort clientPort = mcpClientPortProvider == null ? null : mcpClientPortProvider.getIfAvailable();
        if (clientPort != null) {
            return clientPort.probeTransient(spec);
        }
        return new ConnectorProbeResult("draft", true, "READY", "草稿配置与安全策略校验通过",
                System.currentTimeMillis() - start, 0, List.of(), "", 0, "OK");
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        ConnectorInstanceAggregate agg = mustMutate(id);
        // Revoke-First (RFC-065 P2-2): remove tuples synchronously BEFORE deleting DB row.
        if (isRebacActive()) {
            rebacGuard.revokeConnectorBeforeDelete(agg, readList(agg.getGroupIdsJson()));
        }
        repository.deleteById(id);
        broadcastEvict(agg, "DELETED");
    }

    public ConnectorSpec buildRuntimeSpec(ConnectorInstanceAggregate agg) {
        return new ConnectorSpec(
                agg.getId(),
                agg.getTenantId(),
                agg.getKind(),
                agg.getMcpMode(),
                agg.getTransportType(),
                agg.getEndpointUrl(),
                agg.getCommand(),
                readList(agg.getArgsJson()),
                decryptMap(agg.getHeadersEncrypted()),
                decryptMap(agg.getEnvEncrypted()),
                decryptMap(agg.getEncryptedCredentials()),
                extractOAuthAccessToken(agg),
                agg.getTimeoutMs() == null ? 15000 : agg.getTimeoutMs(),
                agg.getMaxConcurrency() == null ? 8 : agg.getMaxConcurrency(),
                agg.getSpecFingerprint() == null ? "" : agg.getSpecFingerprint()
        );
    }

    public ConnectorInstanceAggregate mustRead(String id) {
        ConnectorInstanceAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.CONNECTOR_NOT_FOUND));
        if (isRebacActive()) {
            rebacGuard.requireConnectorUse(agg);
            return agg;
        }
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.CONNECTOR_ACCESS_DENIED);
        }
        if (!agg.canBeAccessedBy(AgentAuthContext.currentUserId(), AgentAuthContext.currentGroupIds(), AgentAuthContext.isAdmin())) {
            throw new BizException(AgentErrorCode.CONNECTOR_ACCESS_DENIED);
        }
        return agg;
    }

    public ConnectorInstanceAggregate mustMutate(String id) {
        ConnectorInstanceAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.CONNECTOR_NOT_FOUND));
        if (isRebacActive()) {
            rebacGuard.requireConnectorEdit(agg);
            return agg;
        }
        String tenantId = AgentAuthContext.currentTenantId();
        if (agg.getTenantId() != null && !agg.getTenantId().equals(tenantId)) {
            throw new BizException(AgentErrorCode.CONNECTOR_ACCESS_DENIED);
        }
        if (!agg.canBeMutatedBy(AgentAuthContext.currentUserId(), AgentAuthContext.isAdmin())) {
            throw new BizException(AgentErrorCode.CONNECTOR_ACCESS_DENIED);
        }
        return agg;
    }

    public List<ConnectorInstanceAggregate> listAccessibleAggregates() {
        String tenantId = AgentAuthContext.currentTenantId();
        if (isRebacActive()) {
            ListObjectsResponse resp = rebacGuard.listUsableConnectorIds();
            if (resp != null && !resp.isTruncated()) {
                return repository.findByTenantAndIds(tenantId, resp.getObjectIds(), null);
            }
            return rebacGuard.filterUsableConnectorsByBatchCheck(repository.findByTenant(tenantId));
        }
        String userId = AgentAuthContext.currentUserId();
        List<String> groups = AgentAuthContext.currentGroupIds();
        boolean isAdmin = AgentAuthContext.isAdmin();
        return repository.findByTenant(tenantId).stream()
                .filter(c -> c.canBeAccessedBy(userId, groups, isAdmin))
                .toList();
    }

    public void persistCachedTools(String connectorId, List<ConnectorToolDescriptor> tools) {
        repository.findById(connectorId).ifPresent(agg -> {
            agg.updateCachedTools(tools == null ? 0 : tools.size(), writeJson(tools, "[]"));
            repository.update(agg);
        });
    }

    public ConnectorSpecFingerprintService fingerprintService() {
        return fingerprintService;
    }

    public ConnectorCryptoService cryptoService() {
        return cryptoService;
    }

    public ObjectMapper objectMapper() {
        return objectMapper;
    }

    public void broadcastEvict(ConnectorInstanceAggregate agg, String reason) {
        if (clusterSyncPort != null && agg != null) {
            clusterSyncPort.broadcastEvict(agg.getTenantId(), agg.getId(), reason);
        }
    }

    private void enforceSecurityPolicy(ConnectorMcpMode mode, ConnectorTransportType transport,
                                       String endpoint, String command,
                                       List<String> args, Map<String, String> env) {
        ValidationResult result = checkSecurityPolicy(mode, transport, endpoint, command, args, env);
        if (!result.valid()) {
            throw new BizException(AgentErrorCode.CONNECTOR_POLICY_DENIED.getCode(), result.reason());
        }
    }

    private ValidationResult validateSpecPolicy(ConnectorSpec spec) {
        return checkSecurityPolicy(spec.mcpMode(), spec.transportType(), spec.endpointUrl(),
                spec.command(), spec.args(), spec.env());
    }

    private ValidationResult checkSecurityPolicy(ConnectorMcpMode mode, ConnectorTransportType transport,
                                                 String endpoint, String command,
                                                 List<String> args, Map<String, String> env) {
        if (transport == ConnectorTransportType.STDIO || mode == ConnectorMcpMode.STDIO) {
            return securityPolicy.validateStdioCommand(command, args, env);
        }
        if (transport == ConnectorTransportType.INTERNAL || mode == ConnectorMcpMode.INTERNAL) {
            if (endpoint != null && !endpoint.isBlank()) {
                return securityPolicy.validateRemoteEndpoint(endpoint, false, allowPrivateGateway);
            }
            return ValidationResult.ok();
        }
        if (endpoint != null && !endpoint.isBlank()) {
            boolean requireHttps = (mode == ConnectorMcpMode.REMOTE && transport != ConnectorTransportType.GATEWAY);
            boolean allowPrivate = (mode == ConnectorMcpMode.GATEWAY || transport == ConnectorTransportType.GATEWAY)
                    && allowPrivateGateway;
            return securityPolicy.validateRemoteEndpoint(endpoint, requireHttps, allowPrivate);
        }
        if (mode == ConnectorMcpMode.REMOTE) {
            return ValidationResult.deny("远程连接器必须填写 HTTPS 端点地址");
        }
        return ValidationResult.ok();
    }

    private Map<String, String> resolveIncomingCredentials(String rawCredentials, Map<String, String> structured) {
        Map<String, String> result = new LinkedHashMap<>();
        if (rawCredentials != null && !rawCredentials.isBlank()) {
            String trimmed = rawCredentials.trim();
            if (trimmed.startsWith("{")) {
                try {
                    Map<String, Object> parsed = objectMapper.readValue(trimmed, MAP_OBJ_TYPE);
                    for (Map.Entry<String, Object> e : parsed.entrySet()) {
                        if (e.getKey() != null && e.getValue() != null) {
                            result.put(e.getKey(), String.valueOf(e.getValue()));
                        }
                    }
                } catch (Exception e) {
                    result.put("api_key", trimmed);
                }
            } else {
                result.put("api_key", trimmed);
            }
        }
        if (structured != null) {
            for (Map.Entry<String, String> e : structured.entrySet()) {
                if (e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null) {
                    result.put(e.getKey().trim(), e.getValue());
                }
            }
        }
        return result;
    }

    private String encryptMap(Map<String, String> map) {
        if (map == null || map.isEmpty()) {
            return "";
        }
        return cryptoService.encrypt(writeJson(map, "{}"));
    }

    public Map<String, String> decryptMap(String encrypted) {
        if (encrypted == null || encrypted.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            String json = cryptoService.decrypt(encrypted);
            if (json == null || json.isBlank()) {
                return new LinkedHashMap<>();
            }
            Map<String, String> parsed = objectMapper.readValue(json, MAP_STRING_TYPE);
            return parsed == null ? new LinkedHashMap<>() : new LinkedHashMap<>(parsed);
        } catch (Exception e) {
            log.warn("[mate-agent-connector] failed to decrypt map blob: {}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private String extractOAuthAccessToken(ConnectorInstanceAggregate agg) {
        if (agg.getOauthJsonEncrypted() == null || agg.getOauthJsonEncrypted().isBlank()) {
            return "";
        }
        try {
            Map<String, String> oauth = decryptMap(agg.getOauthJsonEncrypted());
            return oauth.getOrDefault("access_token", "");
        } catch (Exception e) {
            return "";
        }
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = objectMapper.readValue(json, LIST_STRING_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeJson(Object obj, String fallback) {
        if (obj == null) {
            return fallback;
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return fallback;
        }
    }

    private Map<String, String> sanitizeMap(Map<String, String> in) {
        if (in == null || in.isEmpty()) {
            return new LinkedHashMap<>();
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : in.entrySet()) {
            if (e.getKey() != null && !e.getKey().isBlank() && e.getValue() != null) {
                out.put(e.getKey().trim(), e.getValue());
            }
        }
        return out;
    }

    private List<String> sanitizeArgs(List<String> in) {
        if (in == null || in.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (String s : in) {
            if (s != null && !s.isBlank()) {
                out.add(s.trim());
            }
        }
        return out;
    }

    private ConnectorTransportType inferTransport(ConnectorMcpMode mode) {
        if (mode == null) {
            return ConnectorTransportType.STREAMABLE_HTTP;
        }
        return switch (mode) {
            case STDIO -> ConnectorTransportType.STDIO;
            case INTERNAL -> ConnectorTransportType.INTERNAL;
            case GATEWAY -> ConnectorTransportType.GATEWAY;
            case REMOTE -> ConnectorTransportType.STREAMABLE_HTTP;
        };
    }

    private ConnectorAuthStatus parseAuthStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            return ConnectorAuthStatus.OK;
        }
        try {
            return ConnectorAuthStatus.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            return ConnectorAuthStatus.OK;
        }
    }

    private boolean isAdminUser() {
        return AgentAuthContext.isAdmin();
    }

    public ConnectorInstanceView toMaskedView(ConnectorInstanceAggregate c) {
        Map<String, String> creds = decryptMap(c.getEncryptedCredentials());
        Map<String, String> headers = decryptMap(c.getHeadersEncrypted());
        Map<String, String> env = decryptMap(c.getEnvEncrypted());
        boolean hasCreds = !creds.isEmpty() || (c.getEncryptedCredentials() != null && !c.getEncryptedCredentials().isBlank());
        boolean hasOauth = c.getOauthJsonEncrypted() != null && !c.getOauthJsonEncrypted().isBlank();
        return new ConnectorInstanceView(
                c.getId(),
                c.getKind(),
                c.getName(),
                c.getDisplayName() == null || c.getDisplayName().isBlank() ? c.getName() : c.getDisplayName(),
                c.getDescription() == null ? "" : c.getDescription(),
                c.getCategory(),
                c.getAuthKind() == null ? null : c.getAuthKind().name(),
                c.getMcpMode() == null ? null : c.getMcpMode().name(),
                c.getTransportType() == null ? inferTransport(c.getMcpMode()).name() : c.getTransportType().name(),
                c.getEndpointUrl(),
                hasCreds || hasOauth,
                (hasCreds || hasOauth) ? "****** (AES-256-GCM)" : "",
                securityPolicy.maskMapValues(creds),
                securityPolicy.maskMapValues(headers),
                c.getCommand() == null ? "" : c.getCommand(),
                readList(c.getArgsJson()),
                securityPolicy.maskMapValues(env),
                readList(c.getAllowedToolsJson()),
                c.isDefaultOpen(),
                c.getVisibility() == null ? ConnectorVisibility.OWNER.name() : c.getVisibility().name(),
                readList(c.getGroupIdsJson()),
                c.getOwnerUserId(),
                c.getAvatarIcon() == null || c.getAvatarIcon().isBlank() ? c.getKind() : c.getAvatarIcon(),
                c.getSpecFingerprint() == null ? "" : c.getSpecFingerprint(),
                c.getCachedToolCount() == null ? 0 : c.getCachedToolCount(),
                c.getAuthStatus() == null ? ConnectorAuthStatus.OK.name() : c.getAuthStatus().name(),
                c.getTimeoutMs() == null ? 15000 : c.getTimeoutMs(),
                c.getMaxConcurrency() == null ? 8 : c.getMaxConcurrency(),
                c.getRateLimitQps() == null ? 20 : c.getRateLimitQps(),
                c.getEnabled(),
                c.getLastProbeStatus(),
                c.getLastProbeMessage(),
                c.getLastProbeAt()
        );
    }
}
