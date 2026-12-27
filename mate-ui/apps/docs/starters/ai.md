---
title: mate-ai-starter
description: 基于 Spring AI 2.1.1 的轻量嵌入 Starter（8 个 Java 文件）：静态 AiToolRegistry 自动发现 @Tool、InMemory 会话记忆与 HMAC 网关内部签名校验。
tags:
  - AI 智能体
  - MCP
  - Spring Boot 4.2
---

# mate-ai-starter

位于 `mate-starters-contrib/mate-ai-starter`（8 个 Java 文件），基于 **Spring AI 2.1.1** 封装轻量 AI 集成能力，可通过 `mate.ai.enabled` 控制开关（默认 `true`）。

> **与独立 `mate-agent` 的分工**：如果你需要可视化多轮对话、18 大厂商动态模型池、RAG、三层记忆、Team-as-Agent 并行协作与 HITL 审批，请使用独立的 **[`mate-agent` 智能体微服务（`:9070`）](/agent/overview)**；`mate-ai-starter` 适用于在任意微服务内快速嵌入 `@Tool` 自动发现与 `/api/v1/ai/**` 轻量端点。

## 源码真实结构

| 类 | 职责 |
| --- | --- |
| `AiAutoConfiguration` | 主自动装配；以 **`static @Bean`** 注册 `AiToolRegistry`（避免 `BeanPostProcessor` 过早实例化告警） |
| `AiToolRegistry` / `AiToolInvoker` | 自动扫描所有 Spring Bean 的 `@Tool` 方法并注册为 `ToolCallback` |
| `AiChatService` | 封装 `ChatClient` 与 `MessageWindowChatMemory`（默认 `InMemoryChatMemoryRepository`，可按需替换为 Redis/JDBC） |
| `AiChatController` / `AiToolController` | 暴露 `/api/v1/ai/chat` 与 `/api/v1/ai/tools` |
| `AiAuthInterceptor` | 校验网关 HMAC 内部签名（`mate.gateway.internal.secret` / `signature-required`，默认 fail-closed） |

## 安全提示

当 `mate.gateway.internal.signature-required=true`（默认值）且未配置 `MATE_GATEWAY_INTERNAL_SECRET` 时，`AiAutoConfiguration` 会记录错误日志并拒绝所有 `/api/v1/ai/**` 请求，防止内网端点被绕过网关裸调。

详见 [AI Starter 集成](/ai/overview)。
