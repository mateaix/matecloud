package vip.mate.agent.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.domain.model.valobj.LlmProviderPreset;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LlmModelCommandService {

    public static final String MASK = "******";

    private final ILlmProviderRepository repository;
    private final LlmProviderCatalogDomainService catalogService;
    private final ConnectorCryptoService cryptoService;
    private final DynamicAgentLlmAdapter llmAdapter;
    private final UsageAnalyticsCommandService usageService;
    private final ObjectMapper objectMapper;

    public record SaveProviderCommand(
            String providerCode,
            String displayName,
            LlmProtocol protocol,
            LlmPurpose purpose,
            String baseUrl,
            String apiKey,
            List<LlmModelItem> models,
            String defaultModel,
            String note
    ) {}

    public record LlmProviderView(
            String id,
            String providerCode,
            String displayName,
            String protocol,
            String purpose,
            String baseUrl,
            boolean apiKeySet,
            String apiKeyMasked,
            List<LlmModelItem> models,
            String defaultModel,
            boolean isActive,
            boolean enabled,
            String lastTestStatus,
            String lastTestMessage,
            Long lastTestLatencyMs,
            String note
    ) {}

    public record ResolvedModelOption(
            String ref,
            String providerId,
            String providerCode,
            String providerName,
            String protocol,
            String modelId,
            String modelName,
            boolean reasoning
    ) {}

    public record ActiveModelPoolView(
            String activeChatProviderId,
            String activeChatProviderCode,
            String activeChatProviderName,
            String activeChatModel,
            String activeEmbeddingProviderCode,
            String activeEmbeddingModel,
            int configuredCount,
            int enabledCount,
            List<ResolvedModelOption> chatModels
    ) {}

    public record ChatTestCommand(
            String providerId,
            String model,
            String systemPrompt,
            String userPrompt
    ) {}

    public List<LlmProviderPreset> listPresets() {
        return catalogService.listPresets();
    }

    public List<LlmProviderView> listProviders(LlmPurpose purpose) {
        return repository.findByTenant(AgentAuthContext.currentTenantId(), purpose).stream()
                .map(this::toView).toList();
    }

    public ActiveModelPoolView getActivePool() {
        List<LlmProviderAggregate> all = repository.findByTenant(AgentAuthContext.currentTenantId(), null);
        LlmProviderAggregate activeChat = all.stream()
                .filter(p -> p.getPurpose() == LlmPurpose.CHAT && p.isEnabled() && p.isActiveDefault())
                .findFirst()
                .orElseGet(() -> all.stream()
                        .filter(p -> p.getPurpose() == LlmPurpose.CHAT && p.isEnabled())
                        .findFirst().orElse(null));
        LlmProviderAggregate activeEmbed = all.stream()
                .filter(p -> p.getPurpose() == LlmPurpose.EMBEDDING && p.isEnabled() && p.isActiveDefault())
                .findFirst()
                .orElseGet(() -> all.stream()
                        .filter(p -> p.getPurpose() == LlmPurpose.EMBEDDING && p.isEnabled())
                        .findFirst().orElse(null));

        List<ResolvedModelOption> options = new ArrayList<>();
        for (LlmProviderAggregate p : all) {
            if (p.getPurpose() != LlmPurpose.CHAT || !p.isEnabled()) continue;
            for (LlmModelItem m : llmAdapter.parseModels(p.getModelsJson())) {
                if (!m.enabled() || m.embedding()) continue;
                options.add(new ResolvedModelOption(
                        p.getProviderCode() + "/" + m.id(),
                        p.getId(), p.getProviderCode(), p.getDisplayName(),
                        p.getProtocol().name(), m.id(), m.name(), m.reasoning()));
            }
        }
        return new ActiveModelPoolView(
                activeChat == null ? null : activeChat.getId(),
                activeChat == null ? null : activeChat.getProviderCode(),
                activeChat == null ? null : activeChat.getDisplayName(),
                activeChat == null ? null : llmAdapter.resolveDefaultModel(activeChat),
                activeEmbed == null ? null : activeEmbed.getProviderCode(),
                activeEmbed == null ? null : llmAdapter.resolveDefaultModel(activeEmbed),
                all.size(),
                (int) all.stream().filter(LlmProviderAggregate::isEnabled).count(),
                options
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView createProvider(SaveProviderCommand cmd) {
        String tenantId = AgentAuthContext.currentTenantId();
        LlmProtocol protocol = cmd.protocol() == null ? LlmProtocol.OPENAI_COMPAT : cmd.protocol();
        LlmPurpose purpose = cmd.purpose() == null ? LlmPurpose.CHAT : cmd.purpose();
        String safeBase = catalogService.validateBaseUrl(cmd.baseUrl(), protocol);
        repository.findByTenantAndCode(tenantId, cmd.providerCode()).ifPresent(x -> {
            throw new BizException(AgentErrorCode.DUPLICATE_PROFILE_CODE.getCode(),
                    "Provider code already exists: " + cmd.providerCode());
        });
        String encrypted = encryptIfPresent(cmd.apiKey(), "");
        String modelsJson = serializeModels(cmd.models());
        String defModel = cmd.defaultModel();
        if ((defModel == null || defModel.isBlank()) && cmd.models() != null && !cmd.models().isEmpty()) {
            defModel = cmd.models().get(0).id();
        }
        LlmProviderAggregate agg = LlmProviderAggregate.create(
                SnowflakeUtil.newSnowflakeId(), tenantId, cmd.providerCode(), cmd.displayName(),
                protocol, purpose, safeBase, encrypted, modelsJson, defModel, cmd.note());

        boolean hasActive = repository.findByTenant(tenantId, purpose).stream()
                .anyMatch(p -> p.isEnabled() && p.isActiveDefault());
        if (!hasActive) {
            agg.markActive(defModel);
        }
        repository.save(agg);
        return toView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView updateProvider(String id, SaveProviderCommand cmd) {
        LlmProviderAggregate agg = mustOwn(id);
        LlmProtocol protocol = cmd.protocol() == null ? agg.getProtocol() : cmd.protocol();
        String safeBase = catalogService.validateBaseUrl(cmd.baseUrl(), protocol);
        agg.setDisplayName(cmd.displayName() == null || cmd.displayName().isBlank() ? agg.getDisplayName() : cmd.displayName().trim());
        agg.setProtocol(protocol);
        if (cmd.purpose() != null) agg.setPurpose(cmd.purpose());
        agg.setBaseUrl(safeBase);
        // Blank or masked placeholder preserves stored encrypted key.
        agg.setEncryptedApiKey(encryptIfPresent(cmd.apiKey(), agg.getEncryptedApiKey()));
        if (cmd.models() != null) {
            agg.setModelsJson(serializeModels(cmd.models()));
        }
        if (cmd.defaultModel() != null) {
            agg.setDefaultModel(cmd.defaultModel().trim());
        }
        if (cmd.note() != null) {
            agg.setNote(cmd.note().trim());
        }
        repository.update(agg);
        return toView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView toggleEnabled(String id, boolean enabled) {
        LlmProviderAggregate agg = mustOwn(id);
        agg.toggleEnabled(enabled);
        repository.update(agg);
        return toView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView activate(String id, String defaultModel) {
        LlmProviderAggregate target = mustOwn(id);
        if (!target.isEnabled()) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(),
                    "Enable the provider before setting it as default");
        }
        for (LlmProviderAggregate p : repository.findByTenant(target.getTenantId(), target.getPurpose())) {
            if (p.isActiveDefault() && !p.getId().equals(target.getId())) {
                p.setIsActive(0);
                repository.update(p);
            }
        }
        target.markActive(defaultModel);
        repository.update(target);
        return toView(target);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteProvider(String id) {
        mustOwn(id);
        repository.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView testProvider(String id, String modelOverride) {
        LlmProviderAggregate agg = mustOwn(id);
        String model = (modelOverride == null || modelOverride.isBlank())
                ? llmAdapter.resolveDefaultModel(agg) : modelOverride.trim();
        long start = System.currentTimeMillis();
        try {
            LlmCompletionResult res = llmAdapter.callLive(agg, model,
                    "You are a health probe.", "Reply with OK only.", 0.0, 16);
            agg.recordTest(true, "连通成功 (" + model + ", " + res.latencyMs() + "ms): "
                    + res.content().replace("\n", " ").trim(), res.latencyMs());
            if (res.totalTokens() > 0 && usageService != null) {
                usageService.record(new UsageAnalyticsCommandService.RecordUsageCommand(
                        null, "model-probe", res.model(), res.promptTokens(), res.completionTokens(), null));
            }
        } catch (Exception e) {
            agg.recordTest(false, e.getMessage(), System.currentTimeMillis() - start);
        }
        repository.update(agg);
        return toView(agg);
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView syncModels(String id) {
        LlmProviderAggregate agg = mustOwn(id);
        List<LlmModelItem> discovered = llmAdapter.fetchRemoteModels(agg);
        Map<String, LlmModelItem> merged = new LinkedHashMap<>();
        for (LlmModelItem existing : llmAdapter.parseModels(agg.getModelsJson())) {
            merged.put(existing.id(), existing);
        }
        for (LlmModelItem item : discovered) {
            merged.putIfAbsent(item.id(), item);
        }
        agg.setModelsJson(serializeModels(new ArrayList<>(merged.values())));
        if ((agg.getDefaultModel() == null || agg.getDefaultModel().isBlank()) && !merged.isEmpty()) {
            agg.setDefaultModel(merged.keySet().iterator().next());
        }
        repository.update(agg);
        return toView(agg);
    }

    public LlmCompletionResult chatTest(ChatTestCommand cmd) {
        LlmProviderAggregate agg = mustOwn(cmd.providerId());
        if (!agg.isEnabled()) {
            throw new BizException(AgentErrorCode.INVALID_TASK_STATE.getCode(), "Provider is disabled");
        }
        String model = (cmd.model() == null || cmd.model().isBlank())
                ? llmAdapter.resolveDefaultModel(agg) : cmd.model().trim();
        LlmCompletionResult res = llmAdapter.callLive(agg, model, cmd.systemPrompt(), cmd.userPrompt(), 0.3, 1024);
        if (res.totalTokens() > 0 && usageService != null) {
            usageService.record(new UsageAnalyticsCommandService.RecordUsageCommand(
                    null, "model-playground", res.model(), res.promptTokens(), res.completionTokens(), null));
        }
        return res;
    }

    private LlmProviderAggregate mustOwn(String id) {
        LlmProviderAggregate agg = repository.findById(id)
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "LLM provider not found"));
        if (!AgentAuthContext.currentTenantId().equals(agg.getTenantId())) {
            throw new BizException(AgentErrorCode.TASK_OWNER_MISMATCH);
        }
        return agg;
    }

    private String encryptIfPresent(String raw, String existingEncrypted) {
        if (raw == null || raw.isBlank() || MASK.equals(raw.trim())) {
            return existingEncrypted == null ? "" : existingEncrypted;
        }
        return cryptoService.encrypt(raw.trim());
    }

    private String serializeModels(List<LlmModelItem> models) {
        if (models == null) return "[]";
        try {
            return objectMapper.writeValueAsString(models);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize models", e);
        }
    }

    private LlmProviderView toView(LlmProviderAggregate p) {
        return new LlmProviderView(
                p.getId(), p.getProviderCode(), p.getDisplayName(),
                p.getProtocol() == null ? null : p.getProtocol().name(),
                p.getPurpose() == null ? null : p.getPurpose().name(),
                p.getBaseUrl(), p.hasApiKey(), p.hasApiKey() ? MASK : "",
                llmAdapter.parseModels(p.getModelsJson()),
                p.getDefaultModel(), p.isActiveDefault(), p.isEnabled(),
                p.getLastTestStatus(), p.getLastTestMessage(), p.getLastTestLatencyMs(),
                p.getNote()
        );
    }
}
