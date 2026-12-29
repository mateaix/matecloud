---
title: 模型管理与大模型接入
description: 在 MateCloud 模型管理（/agent/models）中接入 22 个预设模板（18 大对话厂商 + 4 个向量/重排预设），支持能力自动识别、活跃模型池、多供应商健康熔断与故障转移、草稿测活与 AES-256-GCM 加密存储 API Key。
keywords: 大模型管理,多协议 LLM 网关,故障转移,健康熔断,DeepSeek,Ollama 本地模型,Embedding 向量模型,AES-256-GCM,SSRF 防护,OpenAI 兼容
tags:
  - AI 智能体
  - 安全治理
image: /screenshots/agent-models.png
---

# 模型管理与大模型接入

> **一句话定义**：**模型管理**（`/agent/models`）是 MateCloud 统一的多协议大模型池，内置 **22 个预设模板（18 大对话厂商 + 4 个向量/重排预设）**与品牌图标，覆盖 `OPENAI_COMPAT` / `ANTHROPIC` / `OLLAMA` 三类协议，内置能力自动识别、健康熔断与自动故障转移，API Key 采用 `AES-256-GCM` 密文落库并严格防护 SSRF。

<ScreenGallery
  :columns="1"
  :items="[
    { src: '/screenshots/agent-models.png', title: '模型管理与 22 个预设模板', tag: '/agent/models', caption: '默认模型池横幅（DeepSeek deepseek-flash）、密钥加密卡片、健康熔断状态与快速接入预设' },
  ]"
/>

## 支持的三类协议

| 协议枚举 | 说明 | 适用厂商示例 |
| --- | --- | --- |
| `OPENAI_COMPAT` | OpenAI Chat Completions 兼容协议 | OpenAI、DeepSeek、通义千问、智谱 GLM、MiniMax、月之暗面、Gemini、火山引擎、腾讯混元、讯飞星火、Groq、魔搭、硅基流动、OpenRouter、AI/ML API、LiteLLM / New-API / vLLM |
| `ANTHROPIC` | Anthropic 原生 Messages API | Anthropic Claude（自动支持 `thinking` 推理块解析与交替角色合并） |
| `OLLAMA` | 本地/内网 Ollama 服务 | 本地自托管 Qwen、Llama、DeepSeek 蒸馏模型（免 API Key） |

## 内置 23 个预设模板（19 大对话厂商 + 4 个向量/重排预设）

预设均配备对应品牌图标（`mate-ui/apps/admin/src/assets/model-icons/`），在默认模型池横幅、预设卡片、配置抽屉、专家绑定下拉框与工作台顶栏统一展示：

| 分组 | 厂商预设编码 | 默认 Base URL / 用途 |
| --- | --- | --- |
| **国际云厂商（6）** | `openai`、`anthropic`、`gemini`、`groq`、`openrouter`、`aimlapi` | `https://api.openai.com/v1` 等官方 HTTPS 端点 |
| **国内云厂商（11）** | `deepseek`、`qwen`、`zhipu`、`minimax`、`moonshot`、`volces`、`hunyuan`、`spark`、`siliconflow`、`modelscope`、`mimo` | 对应官方 OpenAI 兼容 HTTPS 端点 |
| **本地与自定义（2）** | `ollama`、`custom-openai` | 支持本地 / 局域网 / Docker 服务名 HTTP 端点 |
| **向量与重排（4）** | `openai-embedding`、`siliconflow-embedding`、`qwen-embedding`、`ollama-embedding` | 专用于 RAG 知识库向量化与重排（Rerank）链路 |

## 模型能力自动识别与活跃模型池

领域分类器 `LlmModelCapabilityClassifier` 会自动为每个模型推导能力标签与元数据（前端通过 `AiModelCapabilityTags` 与 `AiActiveModelPool` 展示）：

- **能力维度**：`reasoning`（推理）、`vision`（多模态视觉）、`toolCall`（函数/工具调用）、`embedding`（向量嵌入）与 `rerank`（重排，分类优先级高于 `embedding`）；
- **扩展元数据**：`inputModalities`（输入模态）与 `apiMode`（接口模式），同时兼容历史构造；
- **一键切换全局默认**：在活跃对话模型池点击星标即可调用 `PUT /api/v1/agent/models/active` 即时切换全局默认模型。

## 多供应商故障转移与健康熔断

数据库迁移 `V1.0.28__agent_llm_provider_enhancements.sql` 为 `mate_agent_llm_provider` 新增了 `priority`（优先级）、`failover_enabled`（是否参与故障转移）与 `stream_usage`（流式用量返回）三列，`DynamicAgentLlmAdapter` 结合 `LlmHealthRegistry` 实现分级熔断：

| 故障范围 | 枚举类型（`LlmFailureKind`） | 处理策略 |
| --- | --- | --- |
| **供应商级** | `AUTH`、`INSUFFICIENT_BALANCE`、`RATE_LIMIT` | 熔断该供应商下全部模型，避免重复消耗失败调用 |
| **模型级** | `MODEL_NOT_FOUND`、`TIMEOUT`、`UNAVAILABLE` | 仅冷却当前故障模型，不影响同供应商其他健康模型 |
| **请求参数错误** | `BAD_REQUEST` | **不触发熔断**，直接返回错误提示 |

- **指数冷却窗口**：连续失败按 **`60s → 180s → 450s → 900s`** 指数退避；
- **自动故障转移**：主模型处于冷却态或执行失败时，按 `priority` 自动切换至其他 `failover_enabled=true` 且健康的供应商；
- **健康面板与手工复位**：管理台内置 `ModelHealthPanel`，实时查看健康/冷却状态并支持通过 `POST /api/v1/agent/models/health/reset` 一键复位。

## 快速接入第一个真实大模型

### 方式一：接入云厂商（以 DeepSeek / 通义千问 / OpenAI 为例）

1. 登录管理端，进入 **智能体 → 模型管理**（`/agent/models`）。
2. 在「快速接入预设」中点击目标厂商的 **立即配置**。
3. 填入 `API Key`（输入框已启用 `autocomplete="new-password"`，避免浏览器误弹保存密码提示）。
4. **保存前可直接草稿验证**：抽屉内支持直接点击 **测试连通性**（`POST /providers/test-draft`）与 **拉取模型**（`POST /providers/fetch-models`），无需先落库。
5. 点击 **保存** 后，在已配置卡片上可随时点击 **测试**、**拉取** 或 **设为默认**；删除供应商前会自动检查引用关系（`GET /providers/{id}/references`），并支持携带 `?clearReferences=true` 安全清理绑定。

### 方式二：接入本地 Ollama（Docker 部署）

如果 `mate-agent` 运行在 Docker 容器中、Ollama 运行在宿主机：

- **Base URL** 填写：`http://host.docker.internal:11434/v1`
- **API Key** 留空即可
- 保存后点击 **拉取模型**，会自动请求 `/api/tags` 同步宿主机已下载的本地模型。

## 安全与加密机制

- **AES-256-GCM 密文存储**：API Key 复用 `ConnectorCryptoService` 加密后存入 `mate_agent_llm_provider.encrypted_api_key`。
- **界面脱敏与保留原值**：查询接口绝不返回明文 Key；编辑供应商时留空或保留 `******`，不会覆盖原有密钥。
- **SSRF 防护**：领域服务 `LlmProviderCatalogDomainService` 强制拦截云元数据地址（如 `169.254.169.254`、`metadata.google.internal`），远端云厂商强制 HTTPS，仅允许 Ollama、localhost、`host.docker.internal`、内网网段或 Docker 服务名使用 HTTP。

## 深度推理与自动记账

- **推理内容拆分**：自动识别 OpenAI 兼容响应中的 `reasoning_content`、`<think>...</think>` 标签以及 Anthropic 的 `thinking` 块，并在对话流中以折叠卡片展示。
- **用量自动记账**：每次真实调用完成后自动写入 Token 用量分析与租户配额（`consumeTokens`）。
- **实时 Playground**：可直接在「实时对话测试（Playground）」页签选择任意已启用模型验证真实返回、耗时与 Token 计数。

## 相关接口（`AgentModelController`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/api/v1/agent/models/presets` | 获取 22 个预设模板（18 对话 + 4 向量/重排） |
| `GET` | `/api/v1/agent/models/providers` | 获取已配置供应商列表（密钥脱敏） |
| `GET` / `PUT` | `/api/v1/agent/models/active` | 查询或一键切换全局默认激活模型 |
| `POST` / `PUT` | `/api/v1/agent/models/providers` / `/{id}` | 新增或编辑供应商 |
| `POST` | `/api/v1/agent/models/providers/test-draft` | 保存前草稿连通性测试 |
| `POST` | `/api/v1/agent/models/providers/fetch-models` | 保存前从远端拉取可用模型列表 |
| `GET` | `/api/v1/agent/models/providers/{id}/references` | 删除前查询专家/默认模型引用关系 |
| `DELETE` | `/api/v1/agent/models/providers/{id}?clearReferences=true` | 安全删除供应商并可选清理引用 |
| `PUT` | `/api/v1/agent/models/providers/{id}/enabled` / `activate` | 启停供应商或设为默认 |
| `POST` | `/api/v1/agent/models/providers/{id}/test` / `sync-models` | 已保存供应商测活与模型同步 |
| `GET` / `POST` | `/api/v1/agent/models/health` / `health/reset` | 查询熔断冷却态势与一键复位 |
| `POST` | `/api/v1/agent/models/chat-test` | Playground 实时对话测试 |

::: tip 模型解析优先级
单轮对话按以下顺序解析目标模型：**顶栏临时切换模型** → **专家抽屉绑定的 `modelCode`** → **租户默认激活模型** → **第一个已启用模型**。若主模型处于冷却熔断状态，后端将自动按 `priority` 切换至其他健康的故障转移供应商。
:::
