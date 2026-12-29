---
title: 专家、团队与扩展生态
description: MateCloud 专家与团队管理（/agent/experts）指南：独立专家、Team-as-Agent 团队主持人、MBTI 16 型人格、专家市场克隆、技能包、连接器、插件与 ACP 运行时。
image: /screenshots/agent-experts.png
---

# 专家、团队与扩展生态

**专家与团队**（`/agent/experts`）页面用于定义智能体角色、组建协作团队，并统一管理技能包、外部连接器、插件与底层工具目录。

<ScreenGallery
  :columns="1"
  :items="[
    { src: '/screenshots/agent-experts.png', title: '专家与团队管理', tag: '/agent/experts', caption: '内置 SRE / DDD / 测试 / 发布 / 评审五大专家、MBTI 标签、HITL 策略与七大扩展页签' },
  ]"
/>

## 七大页签一览

| 页签 | 功能说明 |
| --- | --- |
| **我的专家** | 管理独立专家的编码、职责、绑定模型、MBTI 人格、HITL 策略、风险上限与系统提示词 |
| **专家团队** | 组建 `Team-as-Agent` 团队主持人（至少选择 2 名独立专家，不支持嵌套团队） |
| **专家市场** | 浏览可复用模板，一键克隆到「我的专家」进行二次定制 |
| **技能包** | 全生命周期技能工作台（`AiSkillCard`）：支持新建、编辑、启停、删除与按专家绑定/解绑，并在对话页抽屉直接复用 |
| **连接器** | 查看平台支持的数据源、代码托管与协同平台连接器目录及接入状态 |
| **插件市场** | 集中启停扩展插件 |
| **工具目录** | 查看平台注册的全部 L0 / L1 / L2 工具及回滚预案要求，以及 ACP 外委运行时就绪状态 |

## 绑定专属模型与人格

在新建或编辑专家的抽屉中：

- **绑定模型**：从「模型管理」激活模型池中选择任意已启用模型（带厂商图标），也可手动输入自定义 `providerCode/modelId`；留空则自动跟随全局默认模型。
- **MBTI 人格模板**：内置 16 型人格风格描述（如 `INTJ`、`ENFJ` 等），在调用真实大模型时自动融入系统提示词以调整表达与协作风格。
- **审批策略（HITL）**：可选 `PLAN_FIRST`（先计划后审批）、`STRICT`（L1/L2 均需审批）或 `AUTO`（L0/L1 自动、L2 必审）。

## Team-as-Agent 约束规则

领域层 `AgentProfileAggregate` 会强制校验团队不变量：

1. 团队成员数必须 **≥ 2 名**独立专家；
2. 不允许包含自身，也不允许团队嵌套团队；
3. 团队主持人仅负责理解目标、拆解计划、并行派工与结果汇总，**禁止直接执行危险执行类工具**。

## 技能包全生命周期工作台

「技能包」页签已升级为基于 `AiSkillCard` 的完整 CRUD 管理台，与 `/agent/chat` 的 `ChatSkillDrawer` 共享同一套后端契约：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` / `POST` | `/api/v1/agent/skills` | 查询技能列表（`SaMode.OR` 兼容 `agent:chat:view`）或新建技能 |
| `PUT` / `DELETE` | `/api/v1/agent/skills/{id}` | 编辑技能内容或删除技能 |
| `PUT` | `/api/v1/agent/skills/{id}/enabled` | 一键启用/停用技能 |
| `GET` / `POST` / `DELETE` | `/api/v1/agent/skills/agent/{agentCode}/bind` | 查看、绑定或解绑指定专家的技能包 |

## 分布式连接器与 MCP 运行时

「连接器」页签已升级为基于 **Spring AI 2.1.1 + MCP Java SDK 2.2.1** 的分布式连接器工作台（`ConnectorWorkbenchPanel`），覆盖 **41 个预设连接器 / 9 大分类**（办公协作、知识文档、研发工程、运维观测、效率工具、日程邮件、出行地图、资讯搜索、自托管引擎）以及任意 **自定义 MCP 服务**（支持 `mcpServers` JSON **一键批量导入全部**）：

- **三协议原生接入 + 8 类内置协议网关 SPI**：`Streamable HTTP`、`SSE`（内置 `SseMessageEndpointValidator` SSRF 校验）、`STDIO`（命令白名单 + `LD_*`/`DYLD_*` 高危变量封禁）以及平台内置 `INTERNAL` 桥接；通过 `ConnectorGatewayAdapter` 扩展点直连 `fetch`、`gitea`/`gitlab`/`cnb`、`ragflow`/`weknora`/`dify`、`feishu`/`wecom`/`dingtalk`、`postgres-ro`、`brave-search`/`openalex`、`caldav`、`qq-mail` 8 类协议适配器。
- **Java 21 虚拟线程连接池与完整 MCP 协议面**：
  - `McpClientPoolManager` 基于 Caffeine L1 活连接池（`maximumSize=256`、`expireAfterAccess=15m`）、`Semaphore` 并发保护与 **DNS Rebinding 校验**；连接失效或收到集群事件时优雅 `closeGracefully()` 防句柄/子进程泄漏。
  - 原生支持 **Tools / Resources / Prompts** 全协议面（`resources/read` 限制 64KB 并强制 DLP 脱敏），订阅服务端 `notifications/tools/list_changed` 自动触发集群 `EVICT`。
  - 工作台内建 **3 页签 MCP 检查器**（工具白名单开关与试运行 / 资源浏览读取 / 提示词参数渲染预览）及「调用审计」视图。
- **双向 MCP Server 暴露**：`MateAgentMcpServerTools` 通过 `@Tool` 与 `MethodToolCallbackProvider` 向外暴露 `mate_platform_status`、`mate_list_connectors` 与只读 `mate_invoke_connector_readonly`（严格限制 `L0` 风险级）。
- **分布式一致性与可观测性**：
  - **L1/L2 工具目录缓存**：Caffeine L1（5m）+ Redis L2（30m）+ `DistributedLockService` 单飞发现锁，消除多副本惊群。
  - **跨节点 Pub/Sub 失效**：Redisson `RTopic("mate:agent:connector:events")` 广播 `EVICT`，配置变更/轮换立即在集群全节点失效旧连接与缓存。
  - **集群级熔断与限流**：Redis `RMap` 共享阶梯熔断（`30s→90s→300s→600s`、P50/P95 延迟遥测、绝对 `cooldownUntilEpochMs` 精确倒计时）+ Redisson `RRateLimiter` QPS 限流。
  - **Prometheus 指标与安全审计**：`ConnectorObservabilityService` 采集 `mate_agent_mcp_calls_total`、`mate_agent_mcp_latency_seconds`、`mate_agent_mcp_pool_active`，并落库脱敏 `CONNECTOR` 审计记录（`/api/v1/agent/connectors/audit-logs`）。
- **安全与授权**：凭证 AES-256-GCM 独立 IV 加密落库、编辑留空保留、SSRF/DNS Rebinding/云元数据阻断、DLP 输出脱敏、真实 `AuthHeaders` 部门/工作空间/角色鉴权、`allowedTools` **工具级白名单**（`PATCH /{id}/allowed-tools`），以及 **OAuth2 PKCE (`S256`) + RFC 9728/8414 自动发现端点 + `?format=html` 弹窗回调**（网关已放行 `/api/v1/agent/connectors/oauth/callback`；遇 401/`AUTH` 自动单飞刷新并重试）。
- **原生函数调用与对话接线**：`DynamicAgentLlmAdapter.chatWithTools` 支持 OpenAI / Ollama / Anthropic 原生 `tool_calls` 多轮闭环（5 跳上限、同名工具别名去重、自动降级回退）并实时推送 `mcp.tool.start` / `mcp.tool.finish` SSE 事件；定时任务（`ScheduledTaskCommandService`）同样自动挂载 `defaultOpen` 连接器；对话中支持 `/connectors` 查看清单与 `/mcp <连接器> <工具> [JSON参数]` 直接调试，高风险 `L2` 工具自动挂起触发 `ApprovalGateAggregate` 人工审批门禁。

## ACP 外委运行时

工具目录顶部展示外部编程运行时检测状态：

- **`BUILTIN`**：内置 L0 诊断与沙箱工作区执行器（默认始终就绪）；
- **`CLAUDE_CODE` / `CODEX` / `OPENCODE`**：可通过环境变量按需启用；若未启用或容器 `PATH` 中未安装对应 CLI，系统会显式标记降级原因并平滑回退至内置执行器。
