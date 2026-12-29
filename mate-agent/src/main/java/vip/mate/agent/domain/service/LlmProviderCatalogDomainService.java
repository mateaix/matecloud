package vip.mate.agent.domain.service;

import vip.mate.agent.domain.model.valobj.LlmModelItem;
import vip.mate.agent.domain.model.valobj.LlmProviderPreset;
import vip.mate.agent.types.enums.LlmProtocol;
import vip.mate.agent.types.enums.LlmPurpose;
import vip.mate.agent.types.exception.AgentErrorCode;
import vip.mate.base.exception.BizException;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Pure Java preset catalog, base-URL safety validator, and protocol
 * endpoint normalizer for multi-provider LLM management.
 */
public class LlmProviderCatalogDomainService {

    private static final List<LlmProviderPreset> PRESETS = List.of(
            new LlmProviderPreset("openai", "OpenAI", "OpenAI 官方", "cloud",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.openai.com/v1", true, "sk-",
                    "GPT-4.1 / GPT-4o / o3-mini 等官方推理与对话模型",
                    List.of(
                            new LlmModelItem("gpt-4.1", "GPT-4.1", true, 1047576, 32768, false, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("gpt-4o", "GPT-4o", true, 128000, 16384, false, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("gpt-4o-mini", "GPT-4o mini", true, 128000, 16384, false, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("o3-mini", "o3-mini", true, 200000, 32768, true, false, false, true, false, List.of("text"), "chat_completions")
                    )),
            new LlmProviderPreset("anthropic", "Anthropic", "Anthropic Claude", "cloud",
                    LlmProtocol.ANTHROPIC, LlmPurpose.CHAT, "https://api.anthropic.com", true, "sk-ant-",
                    "Claude Sonnet / Opus 原生 Messages 协议接入",
                    List.of(
                            new LlmModelItem("claude-sonnet-4-20250514", "Claude Sonnet 4", true, 200000, 8192, true, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("claude-3-7-sonnet-20250219", "Claude 3.7 Sonnet", true, 200000, 8192, true, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", true, 200000, 8192, false, false, true, true, false, List.of("text", "image"), "chat_completions")
                    )),
            new LlmProviderPreset("deepseek", "DeepSeek", "DeepSeek 深度求索", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.deepseek.com/v1", true, "sk-",
                    "DeepSeek V3 / R1 高性价比编码与推理模型",
                    List.of(
                            new LlmModelItem("deepseek-chat", "DeepSeek V3", true, 64000, 8192, false, false),
                            new LlmModelItem("deepseek-reasoner", "DeepSeek R1", true, 64000, 8192, true, false)
                    )),
            new LlmProviderPreset("qwen", "Qwen (DashScope)", "通义千问 Qwen", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://dashscope.aliyuncs.com/compatible-mode/v1", true, "sk-",
                    "阿里云百炼 OpenAI 兼容接口（Qwen Max / Plus / Coder）",
                    List.of(
                            new LlmModelItem("qwen-max", "Qwen Max", true, 128000, 8192, false, false),
                            new LlmModelItem("qwen-plus", "Qwen Plus", true, 128000, 8192, false, false),
                            new LlmModelItem("qwen-coder-plus", "Qwen Coder Plus", true, 128000, 8192, false, false)
                    )),
            new LlmProviderPreset("zhipu", "Zhipu GLM", "智谱 GLM", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://open.bigmodel.cn/api/paas/v4", true, "",
                    "智谱开放平台 GLM-4 / GLM-4-Flash",
                    List.of(
                            new LlmModelItem("glm-4-plus", "GLM-4 Plus", true, 128000, 4096, false, false),
                            new LlmModelItem("glm-4-flash", "GLM-4 Flash", true, 128000, 4096, false, false)
                    )),
            new LlmProviderPreset("minimax", "MiniMax", "MiniMax 稀宇科技", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.minimax.chat/v1", true, "",
                    "MiniMax-M1 / Text-01 长上下文对话模型",
                    List.of(
                            new LlmModelItem("MiniMax-M1", "MiniMax M1", true, 1000000, 8192, true, false),
                            new LlmModelItem("MiniMax-Text-01", "MiniMax Text 01", true, 1000000, 8192, false, false)
                    )),
            new LlmProviderPreset("moonshot", "Moonshot Kimi", "月之暗面 Kimi", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.moonshot.cn/v1", true, "sk-",
                    "Kimi K2 / Moonshot-v1 长文本对话模型",
                    List.of(
                            new LlmModelItem("kimi-k2-0711-preview", "Kimi K2", true, 128000, 8192, false, false),
                            new LlmModelItem("moonshot-v1-32k", "Moonshot 32K", true, 32000, 4096, false, false)
                    )),
            new LlmProviderPreset("gemini", "Google Gemini", "Google Gemini", "cloud",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://generativelanguage.googleapis.com/v1beta/openai", true, "AIza",
                    "Gemini 2.5 Pro / Flash（OpenAI 兼容接口）",
                    List.of(
                            new LlmModelItem("gemini-2.5-pro", "Gemini 2.5 Pro", true, 1048576, 8192, true, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("gemini-2.5-flash", "Gemini 2.5 Flash", true, 1048576, 8192, true, false, true, true, false, List.of("text", "image"), "chat_completions")
                    )),
            new LlmProviderPreset("siliconflow", "SiliconFlow", "硅基流动 SiliconFlow", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.siliconflow.cn/v1", true, "sk-",
                    "一站式聚合 DeepSeek / Qwen / BGE 开源模型",
                    List.of(
                            new LlmModelItem("deepseek-ai/DeepSeek-V3", "DeepSeek V3 (SF)", true, 64000, 8192, false, false),
                            new LlmModelItem("Qwen/Qwen2.5-Coder-32B-Instruct", "Qwen2.5 Coder 32B", true, 32000, 8192, false, false)
                    )),
            new LlmProviderPreset("openrouter", "OpenRouter", "OpenRouter 聚合", "cloud",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://openrouter.ai/api/v1", true, "sk-or-",
                    "全球多厂商模型统一路由与计费",
                    List.of(
                            new LlmModelItem("anthropic/claude-sonnet-4", "Claude Sonnet 4", true, 200000, 8192, true, false),
                            new LlmModelItem("openai/gpt-4o-mini", "GPT-4o mini", true, 128000, 16384, false, false)
                    )),
            new LlmProviderPreset("aimlapi", "AI/ML API", "AI/ML API 聚合", "cloud",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.aimlapi.com/v1", true, "",
                    "OpenAI 兼容接口统一接入 GPT / Claude / Gemini / DeepSeek 等多厂商模型",
                    List.of(
                            new LlmModelItem("openai/gpt-4o-mini", "GPT-4o mini", true, 128000, 16384, false, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("anthropic/claude-sonnet-4.6", "Claude Sonnet 4.6", true, 200000, 64000, true, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("google/gemini-2.5-flash", "Gemini 2.5 Flash", true, 1000000, 65536, true, false, true, true, false, List.of("text", "image"), "chat_completions"),
                            new LlmModelItem("deepseek/deepseek-chat", "DeepSeek Chat", true, 1048576, 8192, false, false)
                    )),
            new LlmProviderPreset("volces", "Volcengine Ark", "火山引擎豆包", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://ark.cn-beijing.volces.com/api/v3", true, "",
                    "字节跳动火山方舟（豆包 / DeepSeek R1 托管接入）",
                    List.of(
                            new LlmModelItem("doubao-1-5-pro-32k", "Doubao 1.5 Pro 32K", true, 32000, 4096, false, false),
                            new LlmModelItem("deepseek-r1-250120", "DeepSeek R1 (方舟)", true, 64000, 8192, true, false)
                    )),
            new LlmProviderPreset("hunyuan", "Tencent Hunyuan", "腾讯混元", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.hunyuan.cloud.tencent.com/v1", true, "sk-",
                    "腾讯云混元大模型 OpenAI 兼容接口",
                    List.of(
                            new LlmModelItem("hunyuan-turbos-latest", "Hunyuan TurboS", true, 128000, 8192, false, false),
                            new LlmModelItem("hunyuan-t1-latest", "Hunyuan T1", true, 128000, 8192, true, false)
                    )),
            new LlmProviderPreset("spark", "iFLYTEK Spark", "讯飞星火", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://spark-api-open.xf-yun.com/v1", true, "",
                    "讯飞星火大模型开放平台 OpenAI 兼容接口",
                    List.of(
                            new LlmModelItem("4.0Ultra", "Spark 4.0 Ultra", true, 128000, 8192, false, false),
                            new LlmModelItem("generalv3.5", "Spark Max", true, 128000, 8192, false, false)
                    )),
            new LlmProviderPreset("groq", "Groq", "Groq 极速推理", "cloud",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.groq.com/openai/v1", true, "gsk_",
                    "LPU 超低延迟推理平台（Llama / DeepSeek 蒸馏模型）",
                    List.of(
                            new LlmModelItem("llama-3.3-70b-versatile", "Llama 3.3 70B", true, 131072, 8192, false, false),
                            new LlmModelItem("deepseek-r1-distill-llama-70b", "DeepSeek R1 Distill 70B", true, 131072, 8192, true, false)
                    )),
            new LlmProviderPreset("modelscope", "ModelScope", "魔搭 ModelScope", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api-inference.modelscope.cn/v1", true, "ms-",
                    "魔搭社区开源模型 API-Inference 推理服务",
                    List.of(
                            new LlmModelItem("Qwen/Qwen2.5-Coder-32B-Instruct", "Qwen2.5 Coder 32B", true, 32000, 8192, false, false),
                            new LlmModelItem("deepseek-ai/DeepSeek-R1", "DeepSeek R1 (MS)", true, 64000, 8192, true, false)
                    )),
            new LlmProviderPreset("mimo", "Xiaomi MiMo", "小米 MiMo", "cloud-cn",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "https://api.xiaomimimo.com/v1", true, "sk-",
                    "小米 MiMo 推理与对话模型开放接口",
                    List.of(
                            new LlmModelItem("mimo-v2-flash", "MiMo V2 Flash", true, 128000, 8192, true, false)
                    )),
            new LlmProviderPreset("ollama", "Ollama", "本地 Ollama", "local",
                    LlmProtocol.OLLAMA, LlmPurpose.CHAT, "http://host.docker.internal:11434/v1", false, "",
                    "本地或内网 Ollama 自托管模型（无需 API Key）",
                    List.of(
                            new LlmModelItem("qwen2.5-coder:7b", "Qwen2.5 Coder 7B", true, 32768, 4096, false, false),
                            new LlmModelItem("llama3.1:8b", "Llama 3.1 8B", true, 128000, 4096, false, false)
                    )),
            new LlmProviderPreset("custom-openai", "Custom OpenAI Gateway", "自定义 OpenAI 兼容网关", "custom",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.CHAT, "http://localhost:3000/v1", false, "",
                    "对接 New-API / One-API / LiteLLM / vLLM / SGLang 等兼容接口",
                    List.of()),
            new LlmProviderPreset("openai-embedding", "OpenAI Embedding", "OpenAI 向量嵌入", "embedding",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.EMBEDDING, "https://api.openai.com/v1", true, "sk-",
                    "OpenAI text-embedding-3 向量模型，用于 RAG 语义检索",
                    List.of(
                            new LlmModelItem("text-embedding-3-large", "Text Embedding 3 Large", true, 8191, null, false, true, false, false, false, List.of("text"), "chat_completions"),
                            new LlmModelItem("text-embedding-3-small", "Text Embedding 3 Small", true, 8191, null, false, true, false, false, false, List.of("text"), "chat_completions")
                    )),
            new LlmProviderPreset("siliconflow-embedding", "SiliconFlow Embedding", "硅基流动向量与重排", "embedding",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.EMBEDDING, "https://api.siliconflow.cn/v1", true, "sk-",
                    "BGE-M3 多语言向量与 BGE-Reranker 精排服务",
                    List.of(
                            new LlmModelItem("BAAI/bge-m3", "BGE-M3", true, 8192, null, false, true, false, false, false, List.of("text"), "chat_completions"),
                            new LlmModelItem("BAAI/bge-reranker-v2-m3", "BGE-Reranker v2 M3", true, 8192, null, false, false, false, false, true, List.of("text"), "chat_completions")
                    )),
            new LlmProviderPreset("qwen-embedding", "Qwen Embedding", "通义千问向量模型", "embedding",
                    LlmProtocol.OPENAI_COMPAT, LlmPurpose.EMBEDDING, "https://dashscope.aliyuncs.com/compatible-mode/v1", true, "sk-",
                    "阿里云百炼 text-embedding-v3 / v4 兼容接口",
                    List.of(
                            new LlmModelItem("text-embedding-v4", "Text Embedding v4", true, 8192, null, false, true, false, false, false, List.of("text"), "chat_completions"),
                            new LlmModelItem("text-embedding-v3", "Text Embedding v3", true, 8192, null, false, true, false, false, false, List.of("text"), "chat_completions")
                    )),
            new LlmProviderPreset("ollama-embedding", "Ollama Embedding", "本地 Ollama 向量", "embedding",
                    LlmProtocol.OLLAMA, LlmPurpose.EMBEDDING, "http://host.docker.internal:11434/v1", false, "",
                    "本地 Ollama 自托管向量嵌入模型（免 Key）",
                    List.of(
                            new LlmModelItem("bge-m3", "BGE-M3 (Local)", true, 8192, null, false, true, false, false, false, List.of("text"), "chat_completions"),
                            new LlmModelItem("nomic-embed-text", "Nomic Embed Text", true, 8192, null, false, true, false, false, false, List.of("text"), "chat_completions")
                    ))
    );

    public List<LlmProviderPreset> listPresets() {
        return PRESETS;
    }

    public Optional<LlmProviderPreset> findPreset(String code) {
        if (code == null) return Optional.empty();
        return PRESETS.stream().filter(p -> p.code().equalsIgnoreCase(code.trim())).findFirst();
    }

    public String validateBaseUrl(String rawUrl, LlmProtocol protocol) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "baseUrl is required");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.contains("\r") || trimmed.contains("\n") || trimmed.contains("\0")) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(), "Control characters forbidden in baseUrl");
        }
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException e) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "Invalid baseUrl syntax: " + trimmed);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Only http/https schemes allowed for LLM baseUrl");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (host.isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_ARGUMENT.getCode(), "baseUrl must include a host");
        }
        // Always block cloud instance metadata endpoints (SSRF defense).
        if (host.equals("169.254.169.254") || host.equals("metadata.google.internal")
                || host.equals("[fd00:ec2::254]") || host.equals("fd00:ec2::254")) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Cloud metadata endpoint is blocked: " + host);
        }
        boolean localOrPrivate = isLocalOrPrivateHost(host);
        if ("http".equals(scheme) && protocol != LlmProtocol.OLLAMA && !localOrPrivate) {
            throw new BizException(AgentErrorCode.SANDBOX_POLICY_DENIED.getCode(),
                    "Remote cloud LLM providers must use https:// (http:// is only allowed for local/LAN gateways)");
        }
        return stripTrailingSlash(trimmed);
    }

    public String normalizeChatCompletionsUrl(String baseUrl, LlmProtocol protocol) {
        String base = stripTrailingSlash(baseUrl);
        if (protocol == LlmProtocol.ANTHROPIC) {
            if (base.endsWith("/v1/messages")) return base;
            if (base.endsWith("/v1")) return base + "/messages";
            return base + "/v1/messages";
        }
        if (base.endsWith("/chat/completions")) return base;
        if (base.matches(".*/v\\d+(beta\\d*)?(/openai)?$")) return base + "/chat/completions";
        return base + "/v1/chat/completions";
    }

    public String normalizeModelsUrl(String baseUrl, LlmProtocol protocol) {
        String base = stripTrailingSlash(baseUrl);
        if (protocol == LlmProtocol.OLLAMA) {
            if (base.endsWith("/v1")) {
                return base.substring(0, base.length() - 3) + "/api/tags";
            }
            return base.endsWith("/api/tags") ? base : base + "/api/tags";
        }
        if (base.endsWith("/models")) return base;
        if (base.matches(".*/v\\d+(beta\\d*)?(/openai)?$")) return base + "/models";
        return base + "/v1/models";
    }

    public String normalizeEmbeddingsUrl(String baseUrl, LlmProtocol protocol) {
        String base = stripTrailingSlash(baseUrl);
        if (protocol == LlmProtocol.OLLAMA) {
            if (base.endsWith("/v1")) {
                return base.substring(0, base.length() - 3) + "/api/embeddings";
            }
            if (base.endsWith("/api/embeddings") || base.endsWith("/api/embed")) {
                return base;
            }
            return base + "/api/embeddings";
        }
        if (base.endsWith("/embeddings")) return base;
        if (base.matches(".*/v\\d+(beta\\d*)?(/openai)?$")) return base + "/embeddings";
        return base + "/v1/embeddings";
    }

    private boolean isLocalOrPrivateHost(String host) {
        return host.equals("localhost")
                || host.equals("127.0.0.1")
                || host.equals("host.docker.internal")
                || host.equals("0.0.0.0")
                || host.startsWith("10.")
                || host.startsWith("192.168.")
                || host.matches("^172\\.(1[6-9]|2\\d|3[0-1])\\..*")
                || (!host.contains(".")); // Docker compose service DNS name like "ollama" or "litellm"
    }

    private String stripTrailingSlash(String s) {
        String r = s.trim();
        while (r.endsWith("/")) {
            r = r.substring(0, r.length() - 1);
        }
        return r;
    }
}
