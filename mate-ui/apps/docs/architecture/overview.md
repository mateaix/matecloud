---
title: 总体架构
description: MateCloud 企业级 AI 原生微服务架构全景蓝图：覆盖接入终端（含 Rust/Tauri 2 桌面端演进）、mate-gateway 网关路由、四大核心业务微服务与 mate-agent 智能体中枢、DDD 四层与 CQRS、27 个 Starter 矩阵、基础设施与横切治理支柱。
keywords: MateCloud 架构,Spring Cloud 2026,Dubbo 3.3,DDD 四层架构,CQRS,Rust Tauri 2,mate-agent,微服务架构全景
tags:
  - 微服务架构
  - DDD
  - Spring Boot 4.2
  - Rust 桌面端
image: /screenshots/matecloud-architecture.png
---

# 总体架构

> **一句话定义**：**MateCloud** 采用 5 层 3 支柱的 AI 原生 DDD 微服务架构（42 Maven 模块 · 27 个 Starter · 5 大核心服务），支持微服务集群与 `mate-monolith` 单体一键切换，桌面端面向 **Rust + Tauri 2** 演进。

## 架构全景蓝图

> 点击下方蓝图可**全屏灯箱放大**查看细粒度模块标注；也可直接查看 [高清矢量 SVG](/screenshots/architecture.svg) 或 [2x 高清 PNG](/screenshots/matecloud-architecture.png)。

<ScreenGallery
  :columns="1"
  :items="[
    {
      src: '/screenshots/matecloud-architecture.png',
      title: 'MateCloud 企业级 AI 原生微服务架构全景 (v5.1.8)',
      tag: '5 Layers · 3 Pillars',
      caption: 'L1 多端接入（含 Rust/Tauri 2 桌面端）→ L2 网关路由 → L3 微服务与智能体中枢 → L4 27 Starter 矩阵 → L5 基础设施与模型生态；右侧为安全多租户、五层配置与可观测横切支柱',
    },
  ]"
/>

## 核心服务与端口拓扑

| 服务 / 终端 | 默认端口 | 技术栈 / 形态 | 核心职责与关键路由 |
| --- | --- | --- | --- |
| **`mate-ui`（Web 管理端）** | `3000` (dev) / `8888` (容器) | Vue 3.5.48 · Vite 8.4.6 · Element Plus 2.13.7 · TS 6 | pnpm monorepo，动态菜单、智能体三栏工作台、18 个 `Ai*` 组件与系统管理 |
| **桌面端（Rust 演进）** | 原生进程 | **Rust · Tauri 2**（替代 Electron） | 极致轻量化安装包、低内存常驻托盘、原生系统能力与本地沙箱安全协同 |
| **`mate-gateway`** | `9010` | Spring Cloud Gateway · WebFlux | 统一南北向入口：`/api/v1/{auth,users,departments,admin,sso,notices,agent}/**` 及 `ws:// /ws/agent/bridge` |
| **`mate-auth`** | `9020` | Spring Boot 4.2 · Sa-Token 1.46 | 密码/短信/滑块安全验证、企微/钉钉/飞书/LDAP SSO、Token 签发刷新与 Redis 权限构建 |
| **`mate-system`** | `9030` | Spring Boot 4.2 · DDD 示范 | RBAC 权限体系、`menu-manifest.yml` 自动注册、多租户套餐、字典、参数、灰度规则与审计 |
| **`mate-notice`** | `9050` | Spring Boot 4.2 · MQ | 阿里云/腾讯云短信、邮件/站内信模板、IM 审批卡片推送与异步重试 |
| **`mate-agent`** | `9070` | Spring Boot 4.2 · 多协议 LLM | 独立智能体平台：多轮对话、22 预设模型池（18 对话 + 4 向量）、健康熔断故障转移、Team-as-Agent 并行协作、RAG/记忆/技能/连接器、HITL 审批与 DLP 审计 |
| **`mate-monolith`** | `9030` (聚合) | Maven Profile `-Pmonolith` | 开发测试/中小团队单体交付形态，复用全部业务与 Starter 代码 |
| **`mate-cli`** | CLI / stdio | Java 21 · Picocli | 脚手架生成、代码逆向、Nacos 配置初始化、DB 迁移、服务巡检与 `mate --mcp` MCP Server |

## 多协议通信与数据流规范

| 通信链路 | 协议 | 关键机制与保障 |
| --- | --- | --- |
| 终端 → 网关 | `HTTPS / REST` | 统一 `/api/v1/` 前缀、`Result<T>` 响应信封、`{MODULE}{TYPE}{SEQ}` 错误码 |
| 流式输出与实时事件 | `SSE` | `/api/v1/agent/tasks/{id}/stream` 实时推送计划、工具结果、成员协作与审批事件 |
| 边缘节点反向隧道 | `WebSocket` | `/ws/agent/bridge` 支持内网/边缘 Runner 反向连接与心跳租约 |
| 服务间同步调用 | `Dubbo 3.3.8 RPC` | 契约接口定义于 `mate-api`，基于 Nacos 3 注册发现与负载均衡 |
| 异步事件与削峰 | `RabbitMQ 3.13 (AMQP)` | 领域事件广播与通知异步投递，保障核心链路低延迟 |
| 大模型调用 | 多协议 `HTTPS / HTTP` | `OPENAI_COMPAT`、`ANTHROPIC` 原生 Messages、`OLLAMA` 本地接口；强制 SSRF 校验 |
| AI 工程工具桥接 | `MCP` / `ACP JSON-RPC 2.0` | `mate --mcp` 暴露 CLI 与 `@Tool`，ACP 支持受控外部运行时委派 |

## 桌面端向 Rust（Tauri 2）演进规划

与仓库前端架构决策（[RFC-030](https://github.com/mateaix/matecloud/blob/dev/docs/rfcs/030-frontend-architecture.md) / [RFC-031](https://github.com/mateaix/matecloud/blob/dev/docs/rfcs/031-frontend-tech-decisions.md)）保持一致，后续桌面端将采用 **Rust + Tauri 2** 替代传统 Electron：

- **更低资源占用**：复用系统原生 WebView，内存占用显著下降，适合长期驻留系统托盘与多任务协同。
- **更小分发体积**：无需捆绑整套 Chromium 与 Node 运行时，安装包体积可压缩一个量级以上。
- **原生本地协同**：通过 Rust 安全能力层直接对接本地工作区、命令白名单沙箱、系统通知与快捷唤起，与 `mate-agent` 边缘桥接形成闭环。
- **前后端 UI 零重写**：直接复用 `mate-ui` 的 Vue 3 + TypeScript 页面与组件库（`packages/{core,hooks,ui,utils}`）。

这一 Rust 桌面端演进路线与同生态的 **[MateOne](https://github.com/mateaix/mateone)**（Rust + Tauri v2 多 CLI 研发工作台）、**[MateDive](https://github.com/mateaix/matedive)**（纯 Rust 桌面自主智能体）以及商业旗舰 **太一工作桌面端**一脉相承，详见 [Mate 开源生态与太一商业版](/guide/ecosystem)。

## Starter 能力分层矩阵（27 个模块）

| 层次 | 数量 | 模块清单 |
| --- | --- | --- |
| **核心基座（默认引入）** | 7 | `web` · `ds` (MyBatis-Plus 3.5.19 / Druid / Flyway) · `cache` (Caffeine L1 + Redis L2 + 分布式锁) · `nacos` (3.3.1) · `rpc` (Dubbo 3.3.8) · `sa-token` (1.46.0) · `monitor` |
| **业务能力（按需引入）** | 11 | `mq` · `job` (XXL-Job) · `security` (`@ApiSign` / `@RateLimit` / `@AuditLog` / `@Idempotent` / `@DataPermission`) · `tenant` · `file` · `file-oss` · `excel` · `sms` · `channel` · `sso` · `menu` |
| **高级扩展（contrib）** | 9 | `ai` (Spring AI 2.1.1 / `@Tool` / MCP) · `model` · `gray` · `sentinel` · `seata` · `sharding` · `flow` · `rule` · `test` (Testcontainers) |

## 六大核心设计原则

1. **最小公共（Zero Auto-Config）**：`mate-common`（`mate-base` / `mate-api`）只存放纯类型、RPC 接口与枚举，绝不隐式引入框架自动配置。
2. **Starter = 即插即用**：每个横切能力封装为独立 Starter，引入 Maven 依赖即生效，业务模块零样板 `@Bean`。
3. **DDD 四层与领域纯净**：所有业务服务严格遵循 [DDD 四层结构](/architecture/ddd)，`domain/` 保持零 Spring/MyBatis/Jakarta 依赖并由自动化门禁验证。
4. **CQRS 读写分离**：写操作统一收口至 `CommandService`（`@Transactional`），读操作独立于 `QueryService` 接口与实现。
5. **五层配置与独立迁移**：遵循 [五层配置体系](/guide/configuration)（Env `-D` > Nacos 服务级 > `mate-infra` > `mate-defaults` > 15 行 `application.yml`）；每个服务拥有独立的 `flyway_history_<module>` 表。
6. **默认安全（Fail-Closed）**：Sa-Token 网关 + 服务端双重鉴权、多租户无上下文拦截、API Key `AES-256-GCM` 密文存储、DLP 脱敏审计、SSRF 防护与高风险变更 L2 强制审批回滚。

## 延伸阅读

- **[技术栈深度选型与架构权衡](/architecture/tech-stack-decisions)**：深入拆解 Boot 4.2 + Java 21、Nacos 3.3.1 BOM 覆盖、Dubbo 3 vs OpenFeign、Caffeine+Redisson vs JetCache、Sa-Token vs Spring Security 与 Smart-Doc 等 9 项关键 ADR。
- **[MCP vs CLI、Harness Engineering 与确定性微服务](/architecture/harness-engineering-and-mcp-vs-cli)**：围绕内外双环协议分层、复合错误率、审批疲劳与影子智能体治理的深度架构长文。
- **[大模型时代，为什么我们依然需要 Java 智能体？](/architecture/why-java-agents-in-llm-era)**：引用 Rod Johnson、Mark Pollack 等专家观点，拆解 Python/Rust/Java 三语言黄金分工。
- **[全仓源码实现核查矩阵](/guide/source-audit-matrix)**：42 个 Maven 模块、27 个 Starter、29 个智能体控制器与 13 个 CLI 命令的源码级核查真值表。
