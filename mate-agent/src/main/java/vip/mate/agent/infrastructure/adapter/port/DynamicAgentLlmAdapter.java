package vip.mate.agent.infrastructure.adapter.port;

import com.fasterxml.jackson.core.type.TypeReference;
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
import vip.mate.agent.domain.model.valobj.LlmCompletionResult;
import vip.mate.agent.domain.model.valobj.LlmModelItem;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Real multi-protocol HTTP LLM adapter supporting OpenAI-compatible APIs
 * (OpenAI, DeepSeek, Qwen, Zhipu, MiniMax, Moonshot, Gemini, SiliconFlow,
 * OpenRouter, LiteLLM/New-API/vLLM), native Anthropic Messages API, and Ollama.
 */
@Slf4j
@Primary
@Component
@RequiredArgsConstructor
public class DynamicAgentLlmAdapter implements AgentLlmPort {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ILlmProviderRepository providerRepository;
    private final LlmProviderCatalogDomainService catalogService;
    private final MbtiPersonaCatalogService mbtiService;
    private final ConnectorCryptoService cryptoService;
    private final UsageAnalyticsCommandService usageService;
    private final KnowledgeAndQuotaService quotaService;
    private final ObjectMapper objectMapper;

    public record ResolvedTarget(LlmProviderAggregate provider, String model) {}

    @Override
    public String generatePlan(AgentProfileAggregate profile, String goal) {
        String system = enrichPrompt(profile);
        String user = "请为以下目标输出简洁可执行的 Markdown 计划（最多 4 步，标注风险等级 L0/L1/L2）：\n" + goal;
        try {
            Optional<ResolvedTarget> target = resolveTarget(AgentAuthContext.currentTenantId(), profile.getModelCode());
            if (target.isPresent()) {
                LlmCompletionResult res = callLive(target.get().provider(), target.get().model(), system, user, 0.3, 1024);
                recordUsageSafe(profile.getCode(), res);
                if (res.content() != null && !res.content().isBlank()) {
                    return res.content();
                }
            }
        } catch (Exception e) {
            log.warn("[mate-agent-llm] live plan call failed, falling back: {}", e.getMessage());
        }
        return fallbackPlan(profile);
    }

    @Override
    public String summarizeEvidence(AgentProfileAggregate profile, String goal, String evidenceSummary) {
        String system = enrichPrompt(profile);
        String user = "目标: " + goal + "\n已采集证据摘要:\n" + evidenceSummary + "\n请给出简洁中文结论与下一步建议。";
        try {
            Optional<ResolvedTarget> target = resolveTarget(AgentAuthContext.currentTenantId(), profile.getModelCode());
            if (target.isPresent()) {
                LlmCompletionResult res = callLive(target.get().provider(), target.get().model(), system, user, 0.3, 1024);
                recordUsageSafe(profile.getCode(), res);
                if (res.content() != null && !res.content().isBlank()) {
                    return res.content();
                }
            }
        } catch (Exception e) {
            log.warn("[mate-agent-llm] live summarize call failed, falling back: {}", e.getMessage());
        }
        return fallbackSummary(profile, goal, evidenceSummary);
    }

    public Optional<ResolvedTarget> resolveTarget(String tenantId, String requestedModelCode) {
        List<LlmProviderAggregate> enabled = providerRepository.findByTenant(tenantId, LlmPurpose.CHAT).stream()
                .filter(LlmProviderAggregate::isEnabled)
                .filter(p -> p.hasApiKey() || p.getProtocol() == LlmProtocol.OLLAMA
                        || catalogService.findPreset(p.getProviderCode()).map(pr -> !pr.apiKeyRequired()).orElse(true))
                .toList();
        if (enabled.isEmpty()) {
            return Optional.empty();
        }
        if (requestedModelCode != null && !requestedModelCode.isBlank()) {
            String req = requestedModelCode.trim();
            if (req.contains("/")) {
                int slash = req.indexOf('/');
                String pCode = req.substring(0, slash);
                String mId = req.substring(slash + 1);
                for (LlmProviderAggregate p : enabled) {
                    if (p.getProviderCode().equalsIgnoreCase(pCode) && !mId.isBlank()) {
                        return Optional.of(new ResolvedTarget(p, mId));
                    }
                }
            }
            for (LlmProviderAggregate p : enabled) {
                for (LlmModelItem item : parseModels(p.getModelsJson())) {
                    if (item.enabled() && req.equalsIgnoreCase(item.id())) {
                        return Optional.of(new ResolvedTarget(p, item.id()));
                    }
                }
            }
        }
        LlmProviderAggregate active = enabled.stream()
                .filter(LlmProviderAggregate::isActiveDefault)
                .findFirst()
                .orElse(enabled.get(0));
        return Optional.of(new ResolvedTarget(active, resolveDefaultModel(active)));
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
            return result;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "LLM request failed (" + provider.getProviderCode() + "/" + resolvedModel + "): " + e.getMessage());
        }
    }

    public List<LlmModelItem> fetchRemoteModels(LlmProviderAggregate provider) {
        String safeBase = catalogService.validateBaseUrl(provider.getBaseUrl(), provider.getProtocol());
        String apiKey = provider.hasApiKey() ? cryptoService.decrypt(provider.getEncryptedApiKey()) : "";
        String url = catalogService.normalizeModelsUrl(safeBase, provider.getProtocol());
        try {
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .GET();
            if (!apiKey.isBlank()) {
                if (provider.getProtocol() == LlmProtocol.ANTHROPIC) {
                    reqBuilder.header("x-api-key", apiKey)
                            .header("anthropic-version", "2023-06-01");
                } else {
                    reqBuilder.header("Authorization", "Bearer " + apiKey);
                }
            }
            HttpResponse<String> resp = HTTP.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                        "Model sync HTTP " + resp.statusCode() + ": " + truncate(resp.body(), 240));
            }
            JsonNode root = objectMapper.readTree(resp.body());
            List<LlmModelItem> out = new ArrayList<>();
            if (provider.getProtocol() == LlmProtocol.OLLAMA && root.has("models")) {
                for (JsonNode n : root.get("models")) {
                    String name = n.path("name").asText("");
                    if (!name.isBlank()) {
                        boolean embed = name.toLowerCase().contains("embed") || name.toLowerCase().contains("bge");
                        out.add(new LlmModelItem(name, name, true, null, null, false, embed));
                    }
                }
            } else if (root.has("data")) {
                for (JsonNode n : root.get("data")) {
                    String id = n.path("id").asText("");
                    if (!id.isBlank()) {
                        String display = n.path("display_name").asText(id);
                        boolean embed = id.toLowerCase().contains("embed") || id.toLowerCase().contains("bge");
                        out.add(new LlmModelItem(id, display, true, null, null,
                                id.toLowerCase().contains("reasoner") || id.toLowerCase().contains("r1"), embed));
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
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    public String resolveDefaultModel(LlmProviderAggregate provider) {
        if (provider.getDefaultModel() != null && !provider.getDefaultModel().isBlank()) {
            return provider.getDefaultModel().trim();
        }
        return parseModels(provider.getModelsJson()).stream()
                .filter(LlmModelItem::enabled)
                .map(LlmModelItem::id)
                .findFirst()
                .orElse("");
    }

    private LlmCompletionResult callOpenAiCompat(String providerCode, LlmProtocol protocol,
                                                 String baseUrl, String apiKey, String model,
                                                 String systemPrompt, String userPrompt,
                                                 double temperature, int maxTokens, long startMs) throws Exception {
        String url = catalogService.normalizeChatCompletionsUrl(baseUrl, protocol);
        List<Map<String, String>> messages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        messages.add(Map.of("role", "user", "content", userPrompt));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("messages", messages);
        payload.put("temperature", temperature);
        if (maxTokens > 0) {
            payload.put("max_tokens", maxTokens);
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
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "HTTP " + resp.statusCode() + " from " + url + ": " + truncate(resp.body(), 280));
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode msg = root.path("choices").path(0).path("message");
        String content = msg.path("content").asText("");
        if (content.isBlank()) {
            content = msg.path("reasoning_content").asText("");
        }
        long promptTok = root.path("usage").path("prompt_tokens").asLong(0);
        long compTok = root.path("usage").path("completion_tokens").asLong(0);
        long totalTok = root.path("usage").path("total_tokens").asLong(promptTok + compTok);
        return new LlmCompletionResult(providerCode, model, content, promptTok, compTok, totalTok, latency, true);
    }

    private LlmCompletionResult callAnthropic(String providerCode, String baseUrl, String apiKey,
                                              String model, String systemPrompt, String userPrompt,
                                              double temperature, int maxTokens, long startMs) throws Exception {
        String url = catalogService.normalizeChatCompletionsUrl(baseUrl, LlmProtocol.ANTHROPIC);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("max_tokens", maxTokens > 0 ? maxTokens : 2048);
        payload.put("temperature", temperature);
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            payload.put("system", systemPrompt);
        }
        payload.put("messages", List.of(Map.of("role", "user", "content", userPrompt)));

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
            throw new BizException(AgentErrorCode.ACP_DELEGATION_FAILED.getCode(),
                    "Anthropic HTTP " + resp.statusCode() + ": " + truncate(resp.body(), 280));
        }
        JsonNode root = objectMapper.readTree(resp.body());
        StringBuilder text = new StringBuilder();
        for (JsonNode block : root.path("content")) {
            if ("text".equals(block.path("type").asText())) {
                text.append(block.path("text").asText(""));
            }
        }
        long inTok = root.path("usage").path("input_tokens").asLong(0);
        long outTok = root.path("usage").path("output_tokens").asLong(0);
        return new LlmCompletionResult(providerCode, model, text.toString(), inTok, outTok, inTok + outTok, latency, true);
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

    private void recordUsageSafe(String agentCode, LlmCompletionResult res) {
        if (res.totalTokens() <= 0) return;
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
