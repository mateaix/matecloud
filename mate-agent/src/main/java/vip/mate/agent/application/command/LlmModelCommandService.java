package vip.mate.agent.application.command;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vip.mate.agent.domain.adapter.repository.IAgentProfileRepository;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
import vip.mate.agent.domain.model.valobj.LlmFailureKind;
import vip.mate.agent.domain.model.valobj.LlmHealthEntry;
import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.domain.model.valobj.LlmProviderPreset;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter;
import vip.mate.agent.infrastructure.adapter.port.DynamicAgentLlmAdapter.LlmHttpException;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;
import vip.mate.starter.distribute.util.SnowflakeUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class LlmModelCommandService {

    public static final String MASK = "******";

    private final ILlmProviderRepository repository;
    private final IAgentProfileRepository agentProfileRepository;
    private final LlmProviderCatalogDomainService catalogService;
    private final LlmModelCapabilityClassifier capabilityClassifier;
    private final LlmHealthRegistry healthRegistry;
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
            String note,
            Integer priority,
            Boolean failoverEnabled,
            Boolean streamUsage
    ) {}

    public record DraftProviderCommand(
            String providerId,
            LlmProtocol protocol,
            LlmPurpose purpose,
            String baseUrl,
            String apiKey,
            String model
    ) {}

    public record DraftTestResult(
            boolean ok,
            String model,
            long latencyMs,
            String message,
            String failureKind
    ) {}

    public record SetActiveModelCommand(
            String providerId,
            String model
    ) {}

    public record AgentRefItem(
            String id,
            String code,
            String name,
            String kind,
            String modelCode
    ) {}

    public record ProviderReferenceView(
            String providerId,
            String providerCode,
            String displayName,
            boolean isActiveDefault,
            List<AgentRefItem> referencingAgents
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
            String note,
            int priority,
            boolean failoverEnabled,
            boolean streamUsage,
            String healthStatus,
            long cooldownRemainingSec
    ) {}

    public record ResolvedModelOption(
            String ref,
            String providerId,
            String providerCode,
            String providerName,
            String protocol,
            String modelId,
            String modelName,
            boolean reasoning,
            Integer contextWindow,
            Integer maxTokens,
            boolean vision,
            boolean toolCall,
            boolean rerank,
            boolean embedding,
            List<String> inputModalities,
            String healthStatus,
            long cooldownRemainingSec
    ) {}

    public record ActiveModelPoolView(
            String activeChatProviderId,
            String activeChatProviderCode,
            String activeChatProviderName,
            String activeChatModel,
            String activeEmbeddingProviderId,
            String activeEmbeddingProviderCode,
            String activeEmbeddingProviderName,
            String activeEmbeddingModel,
            int configuredCount,
            int enabledCount,
            List<ResolvedModelOption> chatModels,
            List<ResolvedModelOption> embeddingModels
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

        List<ResolvedModelOption> chatOptions = new ArrayList<>();
        List<ResolvedModelOption> embeddingOptions = new ArrayList<>();
        for (LlmProviderAggregate p : all) {
            if (!p.isEnabled()) continue;
            for (LlmModelItem m : llmAdapter.parseModels(p.getModelsJson(), p.getPurpose())) {
                if (!m.enabled()) continue;
                long cooldown = healthRegistry.cooldownRemainingSec(p.getProviderCode(), m.id());
                ResolvedModelOption opt = new ResolvedModelOption(
                        p.getProviderCode() + "/" + m.id(),
                        p.getId(), p.getProviderCode(), p.getDisplayName(),
                        p.getProtocol().name(), m.id(), m.name(),
                        m.reasoning(), m.contextWindow(), m.maxTokens(),
                        m.vision(), m.toolCall(), m.rerank(), m.embedding(),
                        m.inputModalities(),
                        cooldown > 0 ? "COOLDOWN" : "HEALTHY",
                        cooldown
                );
                if (p.getPurpose() == LlmPurpose.EMBEDDING || m.embedding() || m.rerank()) {
                    embeddingOptions.add(opt);
                } else {
                    chatOptions.add(opt);
                }
            }
        }
        return new ActiveModelPoolView(
                activeChat == null ? null : activeChat.getId(),
                activeChat == null ? null : activeChat.getProviderCode(),
                activeChat == null ? null : activeChat.getDisplayName(),
                activeChat == null ? null : llmAdapter.resolveDefaultModel(activeChat),
                activeEmbed == null ? null : activeEmbed.getId(),
                activeEmbed == null ? null : activeEmbed.getProviderCode(),
                activeEmbed == null ? null : activeEmbed.getDisplayName(),
                activeEmbed == null ? null : llmAdapter.resolveDefaultModel(activeEmbed),
                all.size(),
                (int) all.stream().filter(LlmProviderAggregate::isEnabled).count(),
                chatOptions,
                embeddingOptions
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
        List<LlmModelItem> enrichedModels = enrichModels(cmd.models(), purpose);
        String modelsJson = serializeModels(enrichedModels);
        String defModel = cmd.defaultModel();
        if ((defModel == null || defModel.isBlank()) && !enrichedModels.isEmpty()) {
            defModel = enrichedModels.get(0).id();
        }
        LlmProviderAggregate agg = LlmProviderAggregate.create(
                SnowflakeUtil.newSnowflakeId(), tenantId, cmd.providerCode(), cmd.displayName(),
                protocol, purpose, safeBase, encrypted, modelsJson, defModel, cmd.note());
        if (cmd.priority() != null) agg.setPriority(Math.max(1, Math.min(999, cmd.priority())));
        if (cmd.failoverEnabled() != null) agg.setFailoverEnabled(cmd.failoverEnabled() ? 1 : 0);
        if (cmd.streamUsage() != null) agg.setStreamUsage(cmd.streamUsage() ? 1 : 0);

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
        LlmPurpose purpose = cmd.purpose() == null ? agg.getPurpose() : cmd.purpose();
        String safeBase = catalogService.validateBaseUrl(cmd.baseUrl(), protocol);
        agg.setDisplayName(cmd.displayName() == null || cmd.displayName().isBlank() ? agg.getDisplayName() : cmd.displayName().trim());
        agg.setProtocol(protocol);
        agg.setPurpose(purpose);
        agg.setBaseUrl(safeBase);
        agg.setEncryptedApiKey(encryptIfPresent(cmd.apiKey(), agg.getEncryptedApiKey()));
        if (cmd.models() != null) {
            agg.setModelsJson(serializeModels(enrichModels(cmd.models(), purpose)));
        }
        if (cmd.defaultModel() != null) {
            agg.setDefaultModel(cmd.defaultModel().trim());
        }
        if (cmd.note() != null) {
            agg.setNote(cmd.note().trim());
        }
        if (cmd.priority() != null) {
            agg.setPriority(Math.max(1, Math.min(999, cmd.priority())));
        }
        if (cmd.failoverEnabled() != null) {
            agg.setFailoverEnabled(cmd.failoverEnabled() ? 1 : 0);
        }
        if (cmd.streamUsage() != null) {
            agg.setStreamUsage(cmd.streamUsage() ? 1 : 0);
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
    public ActiveModelPoolView setActiveModel(SetActiveModelCommand cmd) {
        if (cmd == null || cmd.providerId() == null || cmd.providerId().isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "providerId is required");
        }
        activate(cmd.providerId(), cmd.model());
        return getActivePool();
    }

    public ProviderReferenceView getProviderReferences(String id) {
        LlmProviderAggregate provider = mustOwn(id);
        List<AgentRefItem> refs = findReferencingProfiles(provider).stream()
                .map(a -> new AgentRefItem(
                        a.getId(),
                        a.getCode(),
                        a.getName(),
                        a.getKind() == null ? "EXPERT" : a.getKind().name(),
                        a.getModelCode()
                ))
                .toList();
        return new ProviderReferenceView(
                provider.getId(),
                provider.getProviderCode(),
                provider.getDisplayName(),
                provider.isActiveDefault(),
                refs
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteProvider(String id) {
        deleteProvider(id, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteProvider(String id, boolean clearReferences) {
        LlmProviderAggregate provider = mustOwn(id);
        if (clearReferences) {
            for (AgentProfileAggregate profile : findReferencingProfiles(provider)) {
                profile.setModelCode("");
                agentProfileRepository.update(profile);
            }
        }
        healthRegistry.reset(provider.getProviderCode(), null);
        repository.deleteById(id);
    }

    public DraftTestResult testDraft(DraftProviderCommand cmd) {
        String apiKey = resolveDraftApiKey(cmd);
        String model = cmd.model() == null ? "" : cmd.model().trim();
        long start = System.currentTimeMillis();
        try {
            LlmCompletionResult res = llmAdapter.testDraftConnection(
                    cmd.protocol(), cmd.purpose(), cmd.baseUrl(), apiKey, model);
            String msg = "连通成功 (" + res.model() + ", " + res.latencyMs() + "ms): "
                    + (res.content() == null ? "" : res.content().replace("\n", " ").trim());
            return new DraftTestResult(true, res.model(), res.latencyMs(), msg, "");
        } catch (Exception e) {
            int status = (e instanceof LlmHttpException he) ? he.getHttpStatus() : 0;
            LlmFailureKind kind = healthRegistry.classifyError(status, e.getMessage());
            return new DraftTestResult(false, model, System.currentTimeMillis() - start,
                    e.getMessage(), kind.name());
        }
    }

    public List<LlmModelItem> fetchDraftModels(DraftProviderCommand cmd) {
        String apiKey = resolveDraftApiKey(cmd);
        return llmAdapter.fetchRemoteModelsFromDraft(cmd.protocol(), cmd.purpose(), cmd.baseUrl(), apiKey);
    }

    @Transactional(rollbackFor = Exception.class)
    public LlmProviderView testProvider(String id, String modelOverride) {
        LlmProviderAggregate agg = mustOwn(id);
        String model = (modelOverride == null || modelOverride.isBlank())
                ? llmAdapter.resolveDefaultModel(agg) : modelOverride.trim();
        long start = System.currentTimeMillis();
        try {
            LlmCompletionResult res;
            if (agg.getPurpose() == LlmPurpose.EMBEDDING) {
                String rawKey = agg.hasApiKey() ? cryptoService.decrypt(agg.getEncryptedApiKey()) : "";
                res = llmAdapter.testDraftConnection(agg.getProtocol(), agg.getPurpose(), agg.getBaseUrl(), rawKey, model);
                healthRegistry.recordSuccess(agg.getProviderCode(), model);
            } else {
                res = llmAdapter.callLive(agg, model,
                        "You are a health probe.", "Reply with OK only.", 0.0, 16);
            }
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
        for (LlmModelItem existing : llmAdapter.parseModels(agg.getModelsJson(), agg.getPurpose())) {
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

    public List<LlmHealthEntry> getHealthSnapshot() {
        return healthRegistry.snapshot();
    }

    public List<LlmHealthEntry> resetHealth(String providerCode, String modelId) {
        if (providerCode == null || providerCode.isBlank()) {
            healthRegistry.resetAll();
        } else {
            healthRegistry.reset(providerCode, modelId);
        }
        return healthRegistry.snapshot();
    }

    private String resolveDraftApiKey(DraftProviderCommand cmd) {
        String provided = cmd.apiKey() == null ? "" : cmd.apiKey().trim();
        if (!provided.isBlank() && !MASK.equals(provided)) {
            return provided;
        }
        if (cmd.providerId() != null && !cmd.providerId().isBlank()) {
            LlmProviderAggregate saved = mustOwn(cmd.providerId());
            if (saved.hasApiKey()) {
                return cryptoService.decrypt(saved.getEncryptedApiKey());
            }
        }
        return "";
    }

    private List<AgentProfileAggregate> findReferencingProfiles(LlmProviderAggregate provider) {
        if (agentProfileRepository == null) {
            return List.of();
        }
        String prefix = provider.getProviderCode().toLowerCase(Locale.ROOT) + "/";
        Set<String> modelIds = new HashSet<>();
        for (LlmModelItem m : llmAdapter.parseModels(provider.getModelsJson(), provider.getPurpose())) {
            if (m.id() != null && !m.id().isBlank()) {
                modelIds.add(m.id().toLowerCase(Locale.ROOT));
            }
        }
        List<AgentProfileAggregate> matched = new ArrayList<>();
        for (AgentProfileAggregate profile : agentProfileRepository.findVisible(provider.getTenantId(), null, null)) {
            String mc = profile.getModelCode();
            if (mc == null || mc.isBlank()) continue;
            String lower = mc.trim().toLowerCase(Locale.ROOT);
            if (lower.startsWith(prefix) || modelIds.contains(lower)) {
                matched.add(profile);
            }
        }
        return matched;
    }

    private List<LlmModelItem> enrichModels(List<LlmModelItem> models, LlmPurpose purpose) {
        if (models == null || models.isEmpty()) return List.of();
        List<LlmModelItem> out = new ArrayList<>(models.size());
        for (LlmModelItem item : models) {
            if (item != null && item.id() != null && !item.id().isBlank()) {
                out.add(capabilityClassifier.enrich(item, purpose));
            }
        }
        return out;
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
        long cooldown = healthRegistry.cooldownRemainingSec(p.getProviderCode(), null);
        return new LlmProviderView(
                p.getId(), p.getProviderCode(), p.getDisplayName(),
                p.getProtocol() == null ? null : p.getProtocol().name(),
                p.getPurpose() == null ? null : p.getPurpose().name(),
                p.getBaseUrl(), p.hasApiKey(), p.hasApiKey() ? MASK : "",
                llmAdapter.parseModels(p.getModelsJson(), p.getPurpose()),
                p.getDefaultModel(), p.isActiveDefault(), p.isEnabled(),
                p.getLastTestStatus(), p.getLastTestMessage(), p.getLastTestLatencyMs(),
                p.getNote(),
                p.effectivePriority(),
                p.isFailoverEnabled(),
                p.isStreamUsageEnabled(),
                cooldown > 0 ? "COOLDOWN" : "HEALTHY",
                cooldown
        );
    }
}
