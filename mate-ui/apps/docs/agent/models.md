---
title: 模型管理与大模型接入
description: 在 MateCloud 模型管理（/agent/models）中接入 18 大主流大模型厂商（OpenAI、Anthropic、DeepSeek、通义千问、智谱、火山引擎、Ollama 等），AES-256-GCM 加密存储 API Key。
keywords: 大模型管理,多协议 LLM 网关,DeepSeek,Ollama 本地模型,AES-256-GCM,SSRF 防护,OpenAI 兼容
tags:
  - AI 智能体
  - 安全治理
image: /screenshots/agent-models.png
---

# 模型管理与大模型接入

> **一句话定义**：**模型管理**（`/agent/models`）是 MateCloud 统一的多协议大模型池，内置 18 大主流厂商预设与品牌图标，覆盖 `OPENAI_COMPAT` / `ANTHROPIC` / `OLLAMA` 三类协议，API Key 采用 `AES-256-GCM` 密文落库并内置 SSRF 防护。

<ScreenGallery
  :columns="1"
  :items="[
    { src: '/screenshots/agent-models.png', title: '模型管理与 18 大厂商预设', tag: '/agent/models', caption: '默认模型池横幅（DeepSeek deepseek-flash）、密钥加密卡片与 18 大主流厂商快速接入预设' },
  ]"
/>

## 支持的三类协议

| 协议枚举 | 说明 | 适用厂商示例 |
| --- | --- | --- |
| `OPENAI_COMPAT` | OpenAI Chat Completions 兼容协议 | OpenAI、DeepSeek、通义千问、智谱 GLM、MiniMax、月之暗面、Gemini、火山引擎、腾讯混元、讯飞星火、Groq、魔搭、硅基流动、OpenRouter、LiteLLM / New-API / vLLM |
| `ANTHROPIC` | Anthropic 原生 Messages API | Anthropic Claude（自动支持 `thinking` 推理块解析与交替角色合并） |
| `OLLAMA` | 本地/内网 Ollama 服务 | 本地自托管 Qwen、Llama、DeepSeek 蒸馏模型（免 API Key） |

## 内置 18 大主流厂商预设

预设均配备对应品牌图标（`mate-ui/apps/admin/src/assets/model-icons/`），在默认模型池横幅、预设卡片、配置抽屉、专家绑定下拉框与工作台顶栏统一展示：

| 分组 | 厂商预设编码 | 默认 Base URL |
| --- | --- | --- |
| **国际云厂商** | `openai`、`anthropic`、`gemini`、`groq`、`openrouter` | `https://api.openai.com/v1` 等官方 HTTPS 端点 |
| **国内云厂商** | `deepseek`、`qwen`、`zhipu`、`minimax`、`moonshot`、`volces`、`hunyuan`、`spark`、`siliconflow`、`modelscope`、`mimo` | 对应官方 OpenAI 兼容 HTTPS 端点 |
| **本地与自定义** | `ollama`、`custom-openai` | 支持本地 / 局域网 / Docker 服务名 HTTP 端点 |

## 快速接入第一个真实大模型

### 方式一：接入云厂商（以 DeepSeek / 通义千问 / OpenAI 为例）

1. 登录管理端，进入 **智能体 → 模型管理**（`/agent/models`）。
2. 在「快速接入预设」中点击目标厂商的 **立即配置**。
3. 填入 `API Key`（输入框已启用 `autocomplete="new-password"`，避免浏览器误弹保存密码提示）。
4. 点击 **保存** 后，在已配置卡片上点击 **测试** 验证连通性与延迟，再点击 **设为默认**。
5. 可选：点击 **拉取模型** 自动从远端 `/models` 接口同步最新可用模型列表。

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

::: tip 模型解析优先级
单轮对话按以下顺序解析目标模型：**顶栏临时切换模型** → **专家抽屉绑定的 `modelCode`** → **租户默认激活模型** → **第一个已启用模型**。
:::
