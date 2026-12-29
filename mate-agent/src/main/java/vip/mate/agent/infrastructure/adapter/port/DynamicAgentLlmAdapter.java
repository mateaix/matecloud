package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import vip.mate.agent.application.command.KnowledgeAndQuotaService;
import vip.mate.agent.application.command.UsageAnalyticsCommandService;
import vip.mate.agent.application.command.UsageAnalyticsCommandService.RecordUsageCommand;
import vip.mate.agent.domain.adapter.port.AgentLlmPort;
import vip.mate.agent.domain.adapter.repository.ILlmProviderRepository;
import vip.mate.agent.domain.model.aggregate.AgentProfileAggregate;
import vip.mate.agent.domain.model.aggregate.LlmProviderAggregate;
import vip.mate.agent.domain.model.valobj.LlmChatMessage;
import vip.mate.agent.domain.model.valobj.LlmChatResult;
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
import vip.mate.agent.domain.model.valobj.LlmFailureKind;
import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.domain.model.valobj.LlmToolCall;
import vip.mate.agent.domain.model.valobj.LlmToolDefinition;
import vip.mate.agent.domain.service.LlmHealthRegistry;
import vip.mate.agent.domain.service.LlmModelCapabilityClassifier;
import vip.mate.agent.domain.service.LlmProviderCatalogDomainService;
import vip.mate.agent.domain.service.MbtiPersonaCatalogService;
import vip.mate.agent.infrastructure.support.AgentAuthContext;
import vip.mate.agent.infrastructure.support.ConnectorCryptoService;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Multi-protocol HTTP LLM adapter supporting OpenAI-compatible APIs,
 * native Anthropic Messages API, and Ollama, with circuit-breaker health
 * tracking and automatic safe failover across enabled providers.
 */
@Slf4j
@Primary
@Component
@RequiredArgsConstructor
public class DynamicAgentLlmAdapter implements AgentLlmPort {

    private static final int MAX_FAILOVER_ATTEMPTS = 3;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ILlmProviderRepository providerRepository;
    private final LlmProviderCatalogDomainService catalogService;
    private final LlmModelCapabilityClassifier capabilityClassifier;
    private final LlmHealthRegistry healthRegistry;
    private final MbtiPersonaCatalogService mbtiService;
    private final ConnectorCryptoService cryptoService;
    private final UsageAnalyticsCommandService usageService;
    private final KnowledgeAndQuotaService quotaService;
    private final ObjectMapper objectMapper;

    public record ResolvedTarget(LlmProviderAggregate provider, String model) {}

    public static class LlmHttpException extends BizException {
        private final int httpStatus;

        public LlmHttpException(int httpStatus, String message) {
            super(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(), message);
            this.httpStatus = httpStatus;
        }

        public int getHttpStatus() {
            return httpStatus;
        }
    }

    @Override
    public String generatePlan(AgentProfileAggregate profile, String goal) {
        return generatePlan(profile, null, null, goal);
    }

    @Override
    public String generatePlan(AgentProfileAggregate profile, String overrideModelCode,
                               String extraSystemContext, String goal) {
        String system = mergeSystemContext(enrichPrompt(profile), extraSystemContext);
        String user = "请为以下目标输出简洁可执行的 Markdown 计划（最多 4 步，标注风险等级 L0/L1/L2）：\n" + goal;
        String modelRef = firstNonBlank(overrideModelCode, profile.getModelCode());
        List<ResolvedTarget> candidates = resolveCandidateChain(AgentAuthContext.currentTenantId(), modelRef);
        int attempts = Math.min(candidates.size(), MAX_FAILOVER_ATTEMPTS);
        for (int i = 0; i < attempts; i++) {
            ResolvedTarget target = candidates.get(i);
            try {
                LlmChatResult res = callLiveChat(target.provider(), target.model(), system,
                        List.of(new LlmChatMessage("user", user)), 0.3, 1536);
                healthRegistry.recordSuccess(target.provider().getProviderCode(), target.model());
                recordChatUsageSafe(profile.getCode(), res);
                if (res.content() != null && !res.content().isBlank()) {
                    return res.content();
                }
            } catch (Exception e) {
                LlmFailureKind kind = recordFailure(target, e);
                log.warn("[mate-agent-llm] live plan failed on {}/{} ({}): {}",
                        target.provider().getProviderCode(), target.model(), kind, e.getMessage());
                if (!healthRegistry.shouldFailover(kind)) {
                    break;
                }
            }
        }
        return fallbackPlan(profile);
    }

    @Override
    public String summarizeEvidence(AgentProfileAggregate profile, String goal, String evidenceSummary) {
        return summarizeEvidence(profile, null, null, goal, evidenceSummary);
    }

    @Override
    public String summarizeEvidence(AgentProfileAggregate profile, String overrideModelCode,
                                    String extraSystemContext, String goal, String evidenceSummary) {
        String system = mergeSystemContext(enrichPrompt(profile), extraSystemContext);
        String user = "目标: " + goal + "\n已采集证据摘要:\n" + evidenceSummary + "\n请给出简洁中文结论与下一步建议。";
        String modelRef = firstNonBlank(overrideModelCode, profile.getModelCode());
        List<ResolvedTarget> candidates = resolveCandidateChain(AgentAuthContext.currentTenantId(), modelRef);
        int attempts = Math.min(candidates.size(), MAX_FAILOVER_ATTEMPTS);
        for (int i = 0; i < attempts; i++) {
            ResolvedTarget target = candidates.get(i);
            try {
                LlmChatResult res = callLiveChat(target.provider(), target.model(), system,
                        List.of(new LlmChatMessage("user", user)), 0.3, 2048);
                healthRegistry.recordSuccess(target.provider().getProviderCode(), target.model());
                recordChatUsageSafe(profile.getCode(), res);
                if (res.content() != null && !res.content().isBlank()) {
                    return res.content();
                }
            } catch (Exception e) {
                LlmFailureKind kind = recordFailure(target, e);
                log.warn("[mate-agent-llm] live summarize failed on {}/{} ({}): {}",
                        target.provider().getProviderCode(), target.model(), kind, e.getMessage());
                if (!healthRegistry.shouldFailover(kind)) {
                    break;
                }
            }
        }
        return fallbackSummary(profile, goal, evidenceSummary);
    }

    @Override
    public LlmChatResult chat(AgentProfileAggregate profile, String overrideModelCode,
                              String extraSystemContext, List<LlmChatMessage> messages) {
        return chatWithTools(profile, overrideModelCode, extraSystemContext, messages, List.of());
    }

    @Override
    public LlmChatResult chatWithTools(AgentProfileAggregate profile, String overrideModelCode,
                                       String extraSystemContext, List<LlmChatMessage> messages,
                                       List<LlmToolDefinition> tools) {
        String system = mergeSystemContext(enrichPrompt(profile), extraSystemContext);
        String modelRef = firstNonBlank(overrideModelCode, profile.getModelCode());
        List<LlmChatMessage> safeMessages = messages == null ? List.of() : messages;
        List<LlmToolDefinition> safeTools = tools == null ? List.of() : tools;
        List<ResolvedTarget> candidates = resolveCandidateChain(AgentAuthContext.currentTenantId(), modelRef);
        if (candidates.isEmpty()) {
            return new LlmChatResult("builtin", "",
                    "当前尚未配置可用的真实大模型。\n\n请前往 **智能体平台 → 模型管理**（`/agent/models`）配置并启用任意供应商（如 DeepSeek、通义千问、OpenAI、Anthropic 或本地 Ollama）后重试。",
                    "", 0L, 0L, 0L, 0L, false);
        }
        Exception lastError = null;
        int attempts = Math.min(candidates.size(), MAX_FAILOVER_ATTEMPTS);
        for (int i = 0; i < attempts; i++) {
            ResolvedTarget target = candidates.get(i);
            try {
                LlmChatResult res = callLiveChatWithTools(target.provider(), target.model(),
                        system, safeMessages, safeTools, 0.5, 4096);
                healthRegistry.recordSuccess(target.provider().getProviderCode(), target.model());
                recordChatUsageSafe(profile.getCode(), res);
                return res;
            } catch (Exception e) {
                if (!safeTools.isEmpty() && isToolsUnsupportedError(e)) {
                    log.info("[mate-agent-llm] provider {}/{} rejected native tools, retrying plain chat",
                            target.provider().getProviderCode(), target.model());
                    try {
                        LlmChatResult fallback = callLiveChatWithTools(target.provider(), target.model(),
                                system, safeMessages, List.of(), 0.5, 4096);
                        healthRegistry.recordSuccess(target.provider().getProviderCode(), target.model());
                        recordChatUsageSafe(profile.getCode(), fallback);
                        return fallback;
                    } catch (Exception inner) {
                        e = inner;
                    }
                }
                lastError = e;
                LlmFailureKind kind = recordFailure(target, e);
                log.warn("[mate-agent-llm] live chat failed on {}/{} ({}), attempt {}/{}: {}",
                        target.provider().getProviderCode(), target.model(), kind, i + 1, attempts, e.getMessage());
                if (!healthRegistry.shouldFailover(kind)) {
                    break;
                }
            }
        }
        String errMsg = lastError == null ? "Unknown error" : lastError.getMessage();
        return new LlmChatResult("builtin", modelRef == null ? "" : modelRef,
                "真实大模型调用失败，已降级返回。\n\n- 错误信息：`" + truncate(errMsg, 280) + "`\n- 建议前往 **智能体平台 → 模型管理** 检查 API Key、Base URL 与熔断状态。",
                "", 0L, 0L, 0L, 0L, false);
    }

    public LlmChatResult callLiveChat(LlmProviderAggregate provider, String model,
                                      String systemPrompt, List<LlmChatMessage> messages,
                                      double temperature, int maxTokens) {
        return callLiveChatWithTools(provider, model, systemPrompt, messages, List.of(), temperature, maxTokens);
    }

    public LlmChatResult callLiveChatWithTools(LlmProviderAggregate provider, String model,
                                               String systemPrompt, List<LlmChatMessage> messages,
                                               List<LlmToolDefinition> tools,
                                               double temperature, int maxTokens) {
        String safeBase = catalogService.validateBaseUrl(provider.getBaseUrl(), provider.getProtocol());
        String apiKey = provider.hasApiKey() ? cryptoService.decrypt(provider.getEncryptedApiKey()) : "";
        String resolvedModel = (model == null || model.isBlank()) ? resolveDefaultModel(provider) : model.trim();
        if (resolvedModel.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "No model configured for provider: " + provider.getProviderCode());
        }
        long start = System.currentTimeMillis();
        try {
            return provider.getProtocol() == LlmProtocol.ANTHROPIC
                    ? callAnthropicMessages(provider.getProviderCode(), safeBase, apiKey, resolvedModel, systemPrompt, messages, tools, temperature, maxTokens, start)
                    : callOpenAiCompatMessages(provider.getProviderCode(), provider.getProtocol(), safeBase, apiKey, resolvedModel, systemPrompt, messages, tools, temperature, maxTokens, start);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "LLM request failed (" + provider.getProviderCode() + "/" + resolvedModel + "): " + e.getMessage());
        }
    }

    public Optional<ResolvedTarget> resolveTarget(String tenantId, String requestedModelCode) {
        List<ResolvedTarget> chain = resolveCandidateChain(tenantId, requestedModelCode);
        return chain.isEmpty() ? Optional.empty() : Optional.of(chain.get(0));
    }

    /**
     * Build ordered deduplicated candidate chain:
     * requested target first (if specified), then enabled failover-eligible providers
     * sorted by (isActive desc, priority asc). Targets currently in circuit cooldown
     * are skipped unless EVERY candidate is in cooldown, in which case the primary
     * target is returned as a last-resort probe so recovery can succeed.
     */
    public List<ResolvedTarget> resolveCandidateChain(String tenantId, String requestedModelCode) {
        List<LlmProviderAggregate> enabled = providerRepository.findByTenant(tenantId, LlmPurpose.CHAT).stream()
                .filter(LlmProviderAggregate::isEnabled)
                .filter(p -> p.hasApiKey() || p.getProtocol() == LlmProtocol.OLLAMA
                        || catalogService.findPreset(p.getProviderCode()).map(pr -> !pr.apiKeyRequired()).orElse(true))
                .sorted(Comparator.comparing(LlmProviderAggregate::isActiveDefault).reversed()
                        .thenComparingInt(LlmProviderAggregate::effectivePriority)
                        .thenComparing(p -> p.getProviderCode() == null ? "" : p.getProviderCode()))
                .toList();
        if (enabled.isEmpty()) {
            return List.of();
        }

        List<ResolvedTarget> ordered = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        // 1. Explicit requested model takes highest priority
        if (requestedModelCode != null && !requestedModelCode.isBlank()) {
            String req = requestedModelCode.trim();
            if (req.contains("/")) {
                int slash = req.indexOf('/');
                String pCode = req.substring(0, slash);
                String mId = req.substring(slash + 1);
                for (LlmProviderAggregate p : enabled) {
                    if (p.getProviderCode().equalsIgnoreCase(pCode) && !mId.isBlank()) {
                        addCandidate(ordered, seen, p, mId);
                        break;
                    }
                }
            } else {
                for (LlmProviderAggregate p : enabled) {
                    for (LlmModelItem item : parseModels(p.getModelsJson(), p.getPurpose())) {
                        if (item.enabled() && req.equalsIgnoreCase(item.id())) {
                            addCandidate(ordered, seen, p, item.id());
                            break;
                        }
                    }
                }
            }
        }

        // 2. Active default and failover-eligible providers
        for (LlmProviderAggregate p : enabled) {
            if (!ordered.isEmpty() && !p.isFailoverEnabled()) {
                continue;
            }
            String def = resolveDefaultModel(p);
            if (!def.isBlank()) {
                addCandidate(ordered, seen, p, def);
            }
        }

        if (ordered.isEmpty()) {
            return List.of();
        }

        List<ResolvedTarget> healthy = ordered.stream()
                .filter(t -> healthRegistry.isAvailable(t.provider().getProviderCode(), t.model()))
                .toList();

        return healthy.isEmpty() ? List.of(ordered.get(0)) : healthy;
    }

    public LlmCompletionResult callLive(LlmProviderAggregate provider, String model,
                                        String systemPrompt, String userPrompt,
                                        double temperature, int maxTokens) {
        String safeBase = catalogService.validateBaseUrl(provider.getBaseUrl(), provider.getProtocol());
        String apiKey = provider.hasApiKey() ? cryptoService.decrypt(provider.getEncryptedApiKey()) : "";
        String resolvedModel = (model == null || model.isBlank()) ? resolveDefaultModel(provider) : model.trim();
        if (resolvedModel.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(),
                    "No model configured for provider: " + provider.getProviderCode());
        }
        long start = System.currentTimeMillis();
        try {
            LlmCompletionResult result = provider.getProtocol() == LlmProtocol.ANTHROPIC
                    ? callAnthropic(provider.getProviderCode(), safeBase, apiKey, resolvedModel, systemPrompt, userPrompt, temperature, maxTokens, start)
                    : callOpenAiCompat(provider.getProviderCode(), provider.getProtocol(), safeBase, apiKey, resolvedModel, systemPrompt, userPrompt, temperature, maxTokens, start);
            healthRegistry.recordSuccess(provider.getProviderCode(), resolvedModel);
            return result;
        } catch (BizException ex) {
            int status = (ex instanceof LlmHttpException he) ? he.getHttpStatus() : 0;
            healthRegistry.recordFailure(provider.getProviderCode(), resolvedModel, status, ex.getMessage());
            throw ex;
        } catch (Exception e) {
            healthRegistry.recordFailure(provider.getProviderCode(), resolvedModel, 0, e.getMessage());
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "LLM request failed (" + provider.getProviderCode() + "/" + resolvedModel + "): " + e.getMessage());
        }
    }

    /**
     * Probe an unsaved draft provider configuration (supports both CHAT and EMBEDDING purposes).
     */
    public LlmCompletionResult testDraftConnection(LlmProtocol protocol, LlmPurpose purpose,
                                                   String baseUrl, String rawApiKey, String model) {
        LlmProtocol resolvedProtocol = protocol == null ? LlmProtocol.OPENAI_COMPAT : protocol;
        LlmPurpose resolvedPurpose = purpose == null ? LlmPurpose.CHAT : purpose;
        String safeBase = catalogService.validateBaseUrl(baseUrl, resolvedProtocol);
        String apiKey = rawApiKey == null ? "" : rawApiKey.trim();
        String resolvedModel = model == null ? "" : model.trim();
        if (resolvedModel.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Model ID is required for connectivity probe");
        }
        long start = System.currentTimeMillis();
        try {
            if (resolvedPurpose == LlmPurpose.EMBEDDING) {
                return callEmbeddingProbe("draft", resolvedProtocol, safeBase, apiKey, resolvedModel, start);
            }
            return resolvedProtocol == LlmProtocol.ANTHROPIC
                    ? callAnthropic("draft", safeBase, apiKey, resolvedModel, "You are a health probe.", "Reply with OK only.", 0.0, 16, start)
                    : callOpenAiCompat("draft", resolvedProtocol, safeBase, apiKey, resolvedModel, "You are a health probe.", "Reply with OK only.", 0.0, 16, start);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "Draft probe failed (" + resolvedModel + "): " + e.getMessage());
        }
    }

    public List<LlmModelItem> fetchRemoteModels(LlmProviderAggregate provider) {
        String apiKey = provider.hasApiKey() ? cryptoService.decrypt(provider.getEncryptedApiKey()) : "";
        return fetchRemoteModelsFromDraft(provider.getProtocol(), provider.getPurpose(), provider.getBaseUrl(), apiKey);
    }

    public List<LlmModelItem> fetchRemoteModelsFromDraft(LlmProtocol protocol, LlmPurpose purpose,
                                                         String baseUrl, String rawApiKey) {
        LlmProtocol resolvedProtocol = protocol == null ? LlmProtocol.OPENAI_COMPAT : protocol;
        LlmPurpose resolvedPurpose = purpose == null ? LlmPurpose.CHAT : purpose;
        String safeBase = catalogService.validateBaseUrl(baseUrl, resolvedProtocol);
        String apiKey = rawApiKey == null ? "" : rawApiKey.trim();
        String url = catalogService.normalizeModelsUrl(safeBase, resolvedProtocol);
        try {
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .GET();
            if (!apiKey.isBlank()) {
                if (resolvedProtocol == LlmProtocol.ANTHROPIC) {
                    reqBuilder.header("x-api-key", apiKey)
                            .header("anthropic-version", "2023-06-01");
                } else {
                    reqBuilder.header("Authorization", "Bearer " + apiKey);
                }
            }
            HttpResponse<String> resp = HTTP.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new LlmHttpException(resp.statusCode(),
                        "Model sync HTTP " + resp.statusCode() + ": " + truncate(resp.body(), 240));
            }
            JsonNode root = objectMapper.readTree(resp.body());
            List<LlmModelItem> out = new ArrayList<>();
            if (resolvedProtocol == LlmProtocol.OLLAMA && root.has("models")) {
                for (JsonNode n : root.get("models")) {
                    String name = n.path("name").asText("");
                    if (!name.isBlank()) {
                        out.add(capabilityClassifier.classify(name, name, resolvedPurpose, null, null));
                    }
                }
            } else if (root.has("data")) {
                for (JsonNode n : root.get("data")) {
                    String id = n.path("id").asText("");
                    if (!id.isBlank()) {
                        String display = n.path("display_name").asText(id);
                        Integer ctx = n.hasNonNull("context_length") ? n.path("context_length").asInt()
                                : (n.hasNonNull("context_window") ? n.path("context_window").asInt() : null);
                        out.add(capabilityClassifier.classify(id, display, resolvedPurpose, ctx, null));
                    }
                }
            }
            return out;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "Failed to fetch models from " + url + ": " + e.getMessage());
        }
    }

    public List<LlmModelItem> parseModels(String json) {
        return parseModels(json, LlmPurpose.CHAT);
    }

    public List<LlmModelItem> parseModels(String json, LlmPurpose purpose) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<LlmModelItem> raw = objectMapper.readerFor(new TypeReference<List<LlmModelItem>>() {})
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(json);
            if (raw == null || raw.isEmpty()) return List.of();
            List<LlmModelItem> enriched = new ArrayList<>(raw.size());
            for (LlmModelItem item : raw) {
                if (item != null && item.id() != null && !item.id().isBlank()) {
                    enriched.add(capabilityClassifier.enrich(item, purpose));
                }
            }
            return enriched;
        } catch (Exception e) {
            return List.of();
        }
    }

    public String resolveDefaultModel(LlmProviderAggregate provider) {
        if (provider.getDefaultModel() != null && !provider.getDefaultModel().isBlank()) {
            return provider.getDefaultModel().trim();
        }
        return parseModels(provider.getModelsJson(), provider.getPurpose()).stream()
                .filter(LlmModelItem::enabled)
                .map(LlmModelItem::id)
                .findFirst()
                .orElse("");
    }

    private void addCandidate(List<ResolvedTarget> ordered, Set<String> seen, LlmProviderAggregate provider, String modelId) {
        String key = provider.getProviderCode().toLowerCase() + "::" + modelId.toLowerCase();
        if (seen.add(key)) {
            ordered.add(new ResolvedTarget(provider, modelId));
        }
    }

    private LlmFailureKind recordFailure(ResolvedTarget target, Exception e) {
        int status = (e instanceof LlmHttpException he) ? he.getHttpStatus() : 0;
        return healthRegistry.recordFailure(target.provider().getProviderCode(), target.model(), status, e.getMessage());
    }

    private LlmCompletionResult callEmbeddingProbe(String providerCode, LlmProtocol protocol,
                                                   String baseUrl, String apiKey, String model,
                                                   long startMs) throws Exception {
        String url = catalogService.normalizeEmbeddingsUrl(baseUrl, protocol);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        if (protocol == LlmProtocol.OLLAMA) {
            payload.put("prompt", "health-check");
        } else {
            payload.put("input", "health-check");
        }
        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8));
        if (!apiKey.isBlank()) {
            req.header("Authorization", "Bearer " + apiKey);
        }
        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long latency = System.currentTimeMillis() - startMs;
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new LlmHttpException(resp.statusCode(),
                    "Embedding HTTP " + resp.statusCode() + " from " + url + ": " + truncate(resp.body(), 240));
        }
        JsonNode root = objectMapper.readTree(resp.body());
        int dims = 0;
        if (root.has("embedding") && root.get("embedding").isArray()) {
            dims = root.get("embedding").size();
        } else if (root.has("data") && root.get("data").isArray() && !root.get("data").isEmpty()) {
            JsonNode vec = root.get("data").get(0).path("embedding");
            if (vec.isArray()) dims = vec.size();
        }
        long tokens = root.path("usage").path("total_tokens").asLong(0);
        return new LlmCompletionResult(providerCode, model,
                dims > 0 ? "Vector dim=" + dims : "OK", tokens, 0L, tokens, latency, true);
    }

    private LlmCompletionResult callOpenAiCompat(String providerCode, LlmProtocol protocol,
                                                 String baseUrl, String apiKey, String model,
                                                 String systemPrompt, String userPrompt,
                                                 double temperature, int maxTokens, long startMs) throws Exception {
        LlmChatResult res = callOpenAiCompatMessages(providerCode, protocol, baseUrl, apiKey, model,
                systemPrompt, List.of(new LlmChatMessage("user", userPrompt)), List.of(), temperature, maxTokens, startMs);
        return new LlmCompletionResult(res.providerCode(), res.model(), res.content(),
                res.promptTokens(), res.completionTokens(), res.totalTokens(), res.latencyMs(), res.live());
    }

    private LlmChatResult callOpenAiCompatMessages(String providerCode, LlmProtocol protocol,
                                                   String baseUrl, String apiKey, String model,
                                                   String systemPrompt, List<LlmChatMessage> rawMessages,
                                                   List<LlmToolDefinition> tools,
                                                   double temperature, int maxTokens, long startMs) throws Exception {
        String url = catalogService.normalizeChatCompletionsUrl(baseUrl, protocol);
        List<Map<String, Object>> messages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        for (LlmChatMessage m : rawMessages) {
            if (m == null) continue;
            if ("tool".equalsIgnoreCase(m.role())) {
                Map<String, Object> tm = new LinkedHashMap<>();
                tm.put("role", "tool");
                tm.put("tool_call_id", m.toolCallId() == null ? "call_0" : m.toolCallId());
                if (m.name() != null && !m.name().isBlank()) {
                    tm.put("name", m.name());
                }
                tm.put("content", m.content() == null ? "" : m.content());
                messages.add(tm);
                continue;
            }
            if ("assistant".equalsIgnoreCase(m.role()) && !m.toolCalls().isEmpty()) {
                Map<String, Object> am = new LinkedHashMap<>();
                am.put("role", "assistant");
                am.put("content", m.content() == null ? "" : m.content());
                List<Map<String, Object>> tcList = new ArrayList<>();
                for (LlmToolCall tc : m.toolCalls()) {
                    tcList.add(Map.of(
                            "id", tc.id(),
                            "type", "function",
                            "function", Map.of("name", tc.name(), "arguments", tc.argumentsJson())
                    ));
                }
                am.put("tool_calls", tcList);
                messages.add(am);
                continue;
            }
            if (m.content() == null || m.content().isBlank()) continue;
            String role = normalizeOpenAiRole(m.role());
            messages.add(Map.of("role", role, "content", m.content()));
        }
        if (messages.stream().noneMatch(m -> "user".equals(m.get("role")))) {
            messages.add(Map.of("role", "user", "content", "你好"));
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("messages", messages);
        payload.put("temperature", temperature);
        if (maxTokens > 0) {
            payload.put("max_tokens", maxTokens);
        }
        if (tools != null && !tools.isEmpty()) {
            List<Map<String, Object>> openAiTools = new ArrayList<>();
            for (LlmToolDefinition td : tools) {
                openAiTools.add(Map.of(
                        "type", "function",
                        "function", Map.of(
                                "name", td.name(),
                                "description", td.description(),
                                "parameters", parseSchemaMap(td.inputSchemaJson())
                        )
                ));
            }
            payload.put("tools", openAiTools);
            payload.put("tool_choice", "auto");
        }

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(90))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8));
        if (!apiKey.isBlank()) {
            req.header("Authorization", "Bearer " + apiKey);
        }

        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long latency = System.currentTimeMillis() - startMs;
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new LlmHttpException(resp.statusCode(),
                    "HTTP " + resp.statusCode() + " from " + url + ": " + truncate(resp.body(), 280));
        }
        return parseOpenAiChatResponse(providerCode, model, resp.body(), latency);
    }

    public LlmChatResult parseOpenAiChatResponse(String providerCode, String model, String jsonBody, long latencyMs) throws Exception {
        JsonNode root = objectMapper.readTree(jsonBody);
        JsonNode msg = root.path("choices").path(0).path("message");
        String content = msg.path("content").isNull() ? "" : msg.path("content").asText("");
        String reasoning = msg.path("reasoning_content").asText("");
        if (content.contains("<think>") && content.contains("</think>")) {
            int s = content.indexOf("<think>");
            int e = content.indexOf("</think>", s + 7);
            if (e > s) {
                String extracted = content.substring(s + 7, e).trim();
                reasoning = reasoning.isBlank() ? extracted : reasoning + "\n" + extracted;
                content = (content.substring(0, s) + content.substring(e + 8)).trim();
            }
        }
        List<LlmToolCall> toolCalls = new ArrayList<>();
        JsonNode tcNode = msg.path("tool_calls");
        if (tcNode.isArray()) {
            for (int i = 0; i < tcNode.size(); i++) {
                JsonNode tc = tcNode.get(i);
                JsonNode fn = tc.path("function");
                String fnName = fn.path("name").asText("");
                if (fnName.isBlank()) continue;
                String id = tc.path("id").asText("call_" + i);
                JsonNode argsNode = fn.path("arguments");
                String argsJson = argsNode.isTextual() ? argsNode.asText("{}") : objectMapper.writeValueAsString(argsNode);
                toolCalls.add(new LlmToolCall(id, fnName, argsJson));
            }
        }
        if (content.isBlank() && toolCalls.isEmpty() && !reasoning.isBlank()) {
            content = reasoning;
            reasoning = "";
        }
        long promptTok = root.path("usage").path("prompt_tokens").asLong(0);
        long compTok = root.path("usage").path("completion_tokens").asLong(0);
        long totalTok = root.path("usage").path("total_tokens").asLong(promptTok + compTok);
        return new LlmChatResult(providerCode, model, content, reasoning, promptTok, compTok, totalTok, latencyMs, true, toolCalls);
    }

    private LlmCompletionResult callAnthropic(String providerCode, String baseUrl, String apiKey,
                                              String model, String systemPrompt, String userPrompt,
                                              double temperature, int maxTokens, long startMs) throws Exception {
        LlmChatResult res = callAnthropicMessages(providerCode, baseUrl, apiKey, model,
                systemPrompt, List.of(new LlmChatMessage("user", userPrompt)), List.of(), temperature, maxTokens, startMs);
        return new LlmCompletionResult(res.providerCode(), res.model(), res.content(),
                res.promptTokens(), res.completionTokens(), res.totalTokens(), res.latencyMs(), res.live());
    }

    private LlmChatResult callAnthropicMessages(String providerCode, String baseUrl, String apiKey,
                                                String model, String systemPrompt, List<LlmChatMessage> rawMessages,
                                                List<LlmToolDefinition> tools,
                                                double temperature, int maxTokens, long startMs) throws Exception {
        String url = catalogService.normalizeChatCompletionsUrl(baseUrl, LlmProtocol.ANTHROPIC);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("max_tokens", maxTokens > 0 ? maxTokens : 2048);
        payload.put("temperature", temperature);
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            payload.put("system", systemPrompt);
        }
        if (tools != null && !tools.isEmpty()) {
            List<Map<String, Object>> anthropicTools = new ArrayList<>();
            for (LlmToolDefinition td : tools) {
                anthropicTools.add(Map.of(
                        "name", td.name(),
                        "description", td.description(),
                        "input_schema", parseSchemaMap(td.inputSchemaJson())
                ));
            }
            payload.put("tools", anthropicTools);
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        for (LlmChatMessage m : rawMessages) {
            if (m == null) continue;
            if ("tool".equalsIgnoreCase(m.role())) {
                Map<String, Object> block = new LinkedHashMap<>();
                block.put("type", "tool_result");
                block.put("tool_use_id", m.toolCallId() == null ? "call_0" : m.toolCallId());
                block.put("content", m.content() == null ? "" : m.content());
                // Merge consecutive tool_result blocks into a single user message per Anthropic Messages API spec
                if (!messages.isEmpty() && "user".equals(messages.get(messages.size() - 1).get("role"))
                        && messages.get(messages.size() - 1).get("content") instanceof List<?> prevList) {
                    @SuppressWarnings("unchecked")
                    List<Object> merged = new ArrayList<>((List<Object>) prevList);
                    merged.add(block);
                    messages.set(messages.size() - 1, Map.of("role", "user", "content", merged));
                } else {
                    messages.add(Map.of("role", "user", "content", List.of(block)));
                }
                continue;
            }
            if ("assistant".equalsIgnoreCase(m.role()) && !m.toolCalls().isEmpty()) {
                List<Map<String, Object>> blocks = new ArrayList<>();
                if (m.content() != null && !m.content().isBlank()) {
                    blocks.add(Map.of("type", "text", "text", m.content()));
                }
                for (LlmToolCall tc : m.toolCalls()) {
                    blocks.add(Map.of(
                            "type", "tool_use",
                            "id", tc.id(),
                            "name", tc.name(),
                            "input", parseSchemaMap(tc.argumentsJson())
                    ));
                }
                messages.add(Map.of("role", "assistant", "content", blocks));
                continue;
            }
            if (m.content() == null || m.content().isBlank()) continue;
            String role = "assistant".equalsIgnoreCase(m.role()) ? "assistant" : "user";
            if (!messages.isEmpty() && role.equals(messages.get(messages.size() - 1).get("role"))
                    && messages.get(messages.size() - 1).get("content") instanceof String prevText) {
                messages.set(messages.size() - 1, Map.of("role", role, "content", prevText + "\n\n" + m.content()));
            } else {
                messages.add(Map.of("role", role, "content", m.content()));
            }
        }
        if (messages.isEmpty() || !"user".equals(messages.get(0).get("role"))) {
            messages.add(0, Map.of("role", "user", "content", "你好"));
        }
        payload.put("messages", messages);

        HttpRequest.Builder req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(90))
                .header("Content-Type", "application/json")
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8));
        if (!apiKey.isBlank()) {
            req.header("x-api-key", apiKey);
        }

        HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long latency = System.currentTimeMillis() - startMs;
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new LlmHttpException(resp.statusCode(),
                    "Anthropic HTTP " + resp.statusCode() + ": " + truncate(resp.body(), 280));
        }
        return parseAnthropicChatResponse(providerCode, model, resp.body(), latency);
    }

    public LlmChatResult parseAnthropicChatResponse(String providerCode, String model, String jsonBody, long latencyMs) throws Exception {
        JsonNode root = objectMapper.readTree(jsonBody);
        StringBuilder text = new StringBuilder();
        StringBuilder thinking = new StringBuilder();
        List<LlmToolCall> toolCalls = new ArrayList<>();
        for (JsonNode block : root.path("content")) {
            String type = block.path("type").asText();
            if ("text".equals(type)) {
                text.append(block.path("text").asText(""));
            } else if ("thinking".equals(type)) {
                if (!thinking.isEmpty()) thinking.append("\n");
                thinking.append(block.path("thinking").asText(""));
            } else if ("tool_use".equals(type)) {
                String id = block.path("id").asText("toolu_" + toolCalls.size());
                String name = block.path("name").asText("");
                if (!name.isBlank()) {
                    String inputJson = objectMapper.writeValueAsString(block.path("input"));
                    toolCalls.add(new LlmToolCall(id, name, inputJson));
                }
            }
        }
        long inTok = root.path("usage").path("input_tokens").asLong(0);
        long outTok = root.path("usage").path("output_tokens").asLong(0);
        return new LlmChatResult(providerCode, model, text.toString(), thinking.toString(),
                inTok, outTok, inTok + outTok, latencyMs, true, toolCalls);
    }

    private Map<String, Object> parseSchemaMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of("type", "object", "properties", Map.of());
        }
        try {
            Map<String, Object> m = objectMapper.readValue(json, new TypeReference<>() {});
            return m == null ? Map.of("type", "object", "properties", Map.of()) : m;
        } catch (Exception e) {
            return Map.of("type", "object", "properties", Map.of());
        }
    }

    private boolean isToolsUnsupportedError(Exception e) {
        if (!(e instanceof LlmHttpException he) || he.getHttpStatus() != 400) {
            return false;
        }
        String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
        return msg.contains("tool") && (msg.contains("not support") || msg.contains("unsupported") || msg.contains("unknown field"));
    }

    private String normalizeOpenAiRole(String role) {
        if ("assistant".equalsIgnoreCase(role)) return "assistant";
        if ("system".equalsIgnoreCase(role)) return "system";
        return "user";
    }

    private String mergeSystemContext(String baseSystem, String extraContext) {
        if (extraContext == null || extraContext.isBlank()) {
            return baseSystem;
        }
        return baseSystem + "\n\n---\n" + extraContext.trim();
    }

    private String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return null;
    }

    private void recordChatUsageSafe(String agentCode, LlmChatResult res) {
        if (!res.live() || res.totalTokens() <= 0) return;
        try {
            if (usageService != null) {
                usageService.record(new RecordUsageCommand(null, agentCode, res.model(),
                        res.promptTokens(), res.completionTokens(), null));
            }
            if (quotaService != null) {
                quotaService.consumeTokens(AgentAuthContext.currentTenantId(), (int) Math.min(res.totalTokens(), Integer.MAX_VALUE));
            }
        } catch (Exception e) {
            log.debug("[mate-agent-llm] usage accounting skipped: {}", e.getMessage());
        }
    }

    private String enrichPrompt(AgentProfileAggregate profile) {
        String base = profile.getSystemPrompt() == null || profile.getSystemPrompt().isBlank()
                ? "你是 MateCloud 智能体平台专家，请用简洁准确的中文回答。"
                : profile.getSystemPrompt();
        if (mbtiService != null && profile.getMbtiType() != null && !profile.getMbtiType().isBlank()) {
            return mbtiService.enrichSystemPrompt(base, profile.getMbtiType());
        }
        return base;
    }

    private String fallbackPlan(AgentProfileAggregate profile) {
        String hint = "\n\n> 提示：当前尚未配置可用的真实大模型，请在「智能体平台 → 模型管理」中添加并启用供应商。";
        if (profile.isTeam()) {
            return """
                    ### %s 执行计划
                    1. **[L0]** 主持人消化目标并读取当前平台服务健康状态 (`platform_status` / `service_list`)
                    2. **[L0]** 并行派工给团队成员收集日志与指标证据 (`log_trace_search` / `metric_query`)
                    3. **[L1]** 汇总根因并生成灰度/修复预演方案 (`gateway_gray_preview`)
                    4. **[L2]** 若涉及生产变更，弹出人工审批卡并附带回滚预案后执行%s
                    """.formatted(profile.getName(), hint);
        }
        return """
                ### %s 执行计划
                1. **[L0]** 采集控制面运行状态与服务注册列表 (`platform_status` / `service_list`)
                2. **[L0]** 检索相关错误日志与 Trace 摘要 (`log_trace_search`)
                3. **[L0]** 核查核心指标与风险点 (`metric_query`)
                4. **[L1/L2]** 输出根因结论；如需变更流量/配置则挂起等待审批%s
                """.formatted(profile.getName(), hint);
    }

    private String fallbackSummary(AgentProfileAggregate profile, String goal, String evidenceSummary) {
        return "已完成诊断证据采集（" + profile.getName() + "）。\n\n"
                + "**目标**：" + goal + "\n\n"
                + "**关键发现**：\n" + evidenceSummary + "\n\n"
                + "> 提示：当前尚未配置可用的真实大模型，请在「智能体平台 → 模型管理」中添加供应商以启用真实推理。";
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
