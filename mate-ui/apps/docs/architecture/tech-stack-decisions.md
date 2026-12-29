---
title: 技术栈深度选型与架构权衡（ADR 精华）
description: 深入拆解 MateCloud 的 9 项核心技术选型与源码级工程权衡：Java 21 + Spring Boot 4.2、Nacos 3.3.1 BOM 覆盖、Dubbo 3.3 vs OpenFeign、Caffeine+Redisson vs JetCache、Sa-Token vs Spring Security、Spring AI + 动态模型池、Smart-Doc vs Swagger、双形态单体切换与 Rust/Tauri 2。
keywords: Java 21 虚拟线程,Spring Boot 4.2 选型,Dubbo 3 vs OpenFeign,Sa-Token vs Spring Security,Caffeine Redisson vs JetCache,Spring AI 2.1 架构,Smart-Doc vs Swagger,Tauri 2 vs Electron,DDD 架构权衡
tags:
  - 技术选型
  - Spring Boot 4.2
  - 微服务架构
  - Rust 桌面端
image: /screenshots/matecloud-architecture.png
faq:
  - q: 为什么 MateCloud 用 Caffeine + Redisson 而不是 JetCache？
    a: JetCache 引入额外抽象层且在 Spring Boot 4.x 生态适配节奏偏慢；MateCloud 直接基于 Spring Cache 标准抽象组合 Caffeine L1 + Redis L2（CompositeCacheManager），同时复用 Redisson 4.9.0 提供 @DistributedLock、信号量与雪花 ID，依赖更少且可控性更高。
  - q: 为什么内部微服务选择 Dubbo 3.3.8 而不是 OpenFeign？
    a: 北向终端到网关保持 WebFlux REST，内部微服务间采用 Dubbo 3.3.8 强契约 RPC（接口统一沉淀于 mate-api），在二进制序列化、连接复用、灰度标签透传（GrayDubboConsumerFilter/ProviderFilter）与调用治理上比 HTTP/JSON 更适合高频内部链路。
  - q: 为什么既有 mate-ai-starter 又单独建一个 mate-agent 微服务？
    a: 两者服务不同场景：mate-ai-starter 适合在任意业务服务内快速嵌入 @Tool 扫描与轻量 /api/v1/ai/** 端点；mate-agent 则是独立演进的智能体控制平面，负责多租户 18+ 厂商动态加密模型池、SSE 长连接隔离、RAG、三层记忆、L0/L1/L2 审批与 DLP 审计。
  - q: 为什么坚持用 Smart-Doc 而不是 Swagger / OpenAPI 注解？
    a: Smart-Doc 基于源码 AST 静态分析与标准 Javadoc 生成文档，业务 Controller 零侵入注解污染，同时杜绝生产环境暴露在线 Swagger UI 带来的接口枚举风险。
  - q: 为什么桌面端选择 Rust + Tauri 2 而不是 Electron？
    a: 复用操作系统原生 WebView，显著降低常驻内存与安装包体积；通过 Rust 安全边界对接本地工作区、命令白名单与托盘通知，且零重写复用 mate-ui 的 Vue 3 + TypeScript 组件库。
---

# 技术栈深度选型与架构权衡

> **选型哲学**：好的架构不是把最热门的组件堆在一起，而是 **清楚地知道每一项选择放弃了什么、换来了什么、边界在哪里**。本文结合 MateCloud 真实源码，公开 9 项关键架构决策（ADR）的权衡依据与踩坑实录。

## 1. Java 21 + Spring Boot 4.2.1 + Spring Cloud 2026.0.1

- **结论**：直接建立在 **Java 21 + Spring Boot 4.2.1（Spring Framework 7）** 基线之上，不留 Boot 2.x/3.x 历史包袱。
- **为什么重要**：AI 原生平台充斥着 **高并发、长耗时 I/O 等待**（大模型流式 SSE、MCP 远程调用、IM Webhook、对象存储分片）。Java 21 虚拟线程模型允许用简洁的同步风格代码承载海量阻塞等待，降低团队维护响应式链路的心智负担。
- **权衡与踩坑**：生态部分三方 Starter 仍停留在 Boot 3.x（如 Redisson 自动装配移除了 `RedisAutoConfiguration`），MateCloud 在对应 Starter 中显式接管装配，换取了干净的长期升级基线。

## 2. Nacos Client `3.3.1` 显式覆盖 BOM 默认 `3.1.1`

在根 `pom.xml` 中可以看到一条刻意保留的注释与覆盖声明：

```xml
<!-- nacos-client 单独升级到 3.3.1，覆盖 spring-cloud-alibaba BOM 里的 3.1.1。
     直接声明的 managed 依赖优先级高于 imported BOM。 -->
<dependency>
    <groupId>com.alibaba.nacos</groupId>
    <artifactId>nacos-client</artifactId>
    <version>${nacos-client.version}</version>
</dependency>
```

- **收益**：修复 Nacos 3.x 服务端协同问题，同时只 pin 主坐标即可让 `basic` / `auth` / `encryption` 兄弟件自动传递对齐，最小化 POM 噪音。

## 3. Dubbo 3.3.8 vs OpenFeign

| 维度 | OpenFeign（HTTP/JSON） | **Dubbo 3.3.8（MateCloud 内网选择）** |
| --- | --- | --- |
| 契约管理 | 易散落在各消费端 | 强接口契约统一收敛于零自动配置的 `mate-api` |
| 灰度与链路 | 需手工维护拦截器头透传 | 原生 `Filter` SPI（`GrayDubbo*Filter` + `RpcTrace*`） |
| 协议与性能 | 文本 HTTP + JSON | 二进制 / Triple 协议与长连接复用 |
| **边界选择** | 北向 `Client → Gateway` 坚持 **REST/SSE/WS** | 南北向之外的 **服务间同步调用统一走 Dubbo** |

## 4. Caffeine L1 + Redisson 4.9.0 L2 vs JetCache

- **为什么放弃 JetCache**：避免在 Spring Boot 4.x 升级周期受制于额外的缓存抽象层；直接基于 Spring Cache 标准构建 `CompositeCacheManager`（本地 Caffeine + 远程 Redis + 广播失效 `CacheSyncBroadcaster`）。
- **源码级避坑（`CacheAutoConfiguration.java`）**：因 Redisson 自带 Boot 3.x 自动装配与 Boot 4.x 不兼容，源码中**手动构建 `RedissonClient`**，并刻意补上了 `.setTimeout(timeout)`（避免仅设 `connectTimeout` 导致 Redis 抖动时命令无限挂死），同时收口 `@DistributedLock`、雪花 ID 与 `MateRedisKey` 到同一个 `mate-cache-starter`。

## 5. Sa-Token 1.46.0 vs Spring Security OAuth2

| 维度 | Spring Security OAuth2 | **Sa-Token 1.46.0（MateCloud 选择）** |
| --- | --- | --- |
| Servlet + WebFlux 双栈 | 配置模型差异显著 | 同一套心智，通过 `@ComponentScan` 隔离避免网关加载 MVC |
| 上手与维护成本 | 过滤器链深、排错成本高 | `@SaCheckPermission` / `RedisStpInterface` 直观可控 |
| 超管与动态菜单 | 需自定义 Voter/Manager | `ROLE_ADMIN` 默认授予通配 `"*"`，杜绝新菜单旧会话 `403` |
| **适用边界** | 需要完整复杂 OAuth2 授权服务器场景 | 企业中后台、多租户 SaaS、企微/钉钉/飞书/LDAP SSO |

## 6. Spring AI 2.1.1（Starter）+ 独立 `DynamicAgentLlmAdapter`（`mate-agent`）

这是一次非常关键的 **双轨解耦决策**：

- **静态工程集成（`mate-ai-starter`）**：利用 Spring AI 2.1.1 的 `@Tool` 生态，用 **`static @Bean AiToolRegistry`**（避免 `BeanPostProcessor` 过早实例化告警）把业务方法一键变成可调用工具，适合轻嵌入。
- **动态多租户模型池（`mate-agent`）**：企业平台需要在**运行时**动态新增/切换 23 个预设（19 大对话厂商 + 4 个向量/重排预设）、自动识别能力维度、通过 `LlmHealthRegistry` 执行供应商/模型级健康熔断与指数冷却故障转移、加密存储 API Key（`AES-256-GCM`）、兼容 `OPENAI_COMPAT` / `ANTHROPIC` 原生 thinking / `OLLAMA` 内网 HTTP 并严格拦截 SSRF 云元数据——这些场景由独立的 `DynamicAgentLlmAdapter` 承担，**不让单一启动时环境变量模型限制业务灵活性**。

## 7. Smart-Doc 3.0.9 vs Swagger / OpenAPI 注解

- **结论**：坚持 **零注解污染**。
- 业务 Controller 只需要写好干净的 Javadoc 与类型定义，Smart-Doc 通过静态源码分析直接生成 HTML / OpenAPI 文档；既避免了满屏 `@ApiOperation` / `@Schema` 噪声，也杜绝了生产环境遗漏关闭 Swagger UI 造成的接口面暴露。

## 8. 微服务 + `-Pmonolith` 双形态 & 纯净 DDD

- **解决什么痛点**：绝大多数团队在 Day 1 就上全套微服务会被「Nacos + RPC + 分布式事务」拖垮；而只写单体又难以在增长后拆分。
- **MateCloud 解法**：通过 Maven Profile `-Pmonolith` 提供单体聚合入口 `mate-monolith`，业务模块保持 `trigger / application / domain / infrastructure` 四层且 **`domain/` 零框架依赖**（一条 `rg` 命令即可门禁验证）。小团队零分布式税起跑，规模化后平滑拆回集群。

## 9. Flyway 独立版本线 + Vue 3.5 / Rust Tauri 2 桌面演进

- **Flyway 独立历史表**：默认覆盖为 `flyway_history_${mate.module.code:shared}`（定义在 `mate-defaults.yml`）。即使 `mate-system` 与 `mate-agent` 共用一个物理 MySQL 库，也各自从 `V1.0.0` 独立演进（现分别为 `V1.0.3` 与 `V1.0.28`），彻底根治多人协同版本号撞车。
- **前端与桌面端**：管理台基于 `Vue 3.5.48 + Vite 8.4.6 + Element Plus 2.13.7 + TypeScript 6.0.2` pnpm monorepo（含 `ECharts 6.1.0`、`vue-i18n 11.7.0`、`Axios 1.23.0` 与 18 个 `Ai*` 智能体组件）；桌面端规划放弃臃肿的 Electron，转向 **Rust + Tauri 2**（复用原生 WebView 与 `mate-ui` 组件库，与同生态 **MateOne / MateDive** 一脉相承）。

## 常见问题（FAQ）

### 为什么 MateCloud 用 Caffeine + Redisson 而不是 JetCache？

JetCache 引入额外抽象层且在 Spring Boot 4.x 生态适配节奏偏慢；MateCloud 直接基于 Spring Cache 标准组合 Caffeine L1 + Redis L2（`CompositeCacheManager`），同时复用 Redisson 4.9.0 提供 `@DistributedLock` 与雪花 ID，依赖更少、故障可控性更高。

### 为什么内部微服务选择 Dubbo 3.3.8 而不是 OpenFeign？

北向保持 WebFlux REST，内部微服务间采用 Dubbo 3.3.8 强契约 RPC（统一沉淀于 `mate-api`），在二进制序列化、连接复用、灰度标签透传与调用治理上更适合高频内部链路。

### 为什么既有 `mate-ai-starter` 又单独建一个 `mate-agent` 微服务？

`mate-ai-starter` 适合在业务服务内快速嵌入 `@Tool` 扫描与轻量端点；`mate-agent` 是独立演进的智能体控制平面，隔离 SSE 长连接并提供运行时 18 厂商加密模型池、RAG、三层记忆、HITL 审批与 DLP 审计。

### 为什么坚持用 Smart-Doc 而不是 Swagger / OpenAPI 注解？

Smart-Doc 基于源码静态分析与标准 Javadoc 生成文档，业务代码零注解污染，并杜绝生产环境暴露 Swagger UI 的安全隐患。

### 为什么桌面端选择 Rust + Tauri 2 而不是 Electron？

复用系统原生 WebView 带来更低常驻内存与更小安装包体积，通过 Rust 边界对接本地沙箱与系统通知，同时零重写复用 `mate-ui` 的 Vue 3 + TypeScript 组件库。
