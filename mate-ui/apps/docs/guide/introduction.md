---
title: MateCloud 简介
description: MateCloud 是基于 Java 21、Spring Boot 4.2.1、Spring Cloud 2026.0.1、Dubbo 3.3.8 与 Spring AI 2.1.1 的 AI 原生多租户 DDD 微服务脚手架。
tags:
  - 微服务架构
  - Spring Boot 4.2
  - DDD
---

# 简介

> **一句话定义**：**MateCloud `v5.1.8`** 是基于 Java 21、Spring Boot 4.2.1、Spring Cloud 2026.0.1、Dubbo 3.3.8 与 Spring AI 2.1.1 的 **AI 原生多租户 DDD 微服务脚手架**，内置独立智能体平台 `mate-agent`（`:9070`），是 MateAIX 开源生态（`MateDive` / `MateOne` / `MateClaw` / `MateCloud`）的云端治理底座。

MateCloud 严格遵循 **DDD（领域驱动设计）** 与 **CQRS**，采用当前主流的 Java 技术栈：

| 技术 | 版本 | 用途 |
|------|------|------|
| Java | 21 | 虚拟线程、模式匹配 |
| Spring Boot | 4.2.1 | 基础框架 |
| Spring Cloud | 2026.0.1 | 云原生抽象 |
| Spring Cloud Alibaba | 2025.1.0.0 | Nacos、Sentinel、Seata |
| Spring AI | 2.1.1 | LLM 客户端、@Tool、MCP |
| Dubbo | 3.3.8 | RPC 框架 |
| MyBatis Plus | 3.5.19 | ORM |
| Sa-Token | 1.46.0 | 认证鉴权 |
| Redisson | 4.9.0 | Redis 客户端、分布式锁 |

## 设计理念

**最小公共、各司其职、Starter = 即插即用能力。**

- **mate-common** 只放纯类型（DTO、枚举、异常），零自动配置
- **mate-starters** 每个 starter 解决一个横切关注点，引入即生效
- **业务模块** 严格遵循 DDD 四层，Domain 层零框架依赖
- **CLI 工具** 一条命令完成脚手架、配置、服务管理、AI 对话

## 适用场景

- 需要 DDD 架构参考的企业级微服务项目
- 希望快速搭建 Spring Cloud 微服务集群的团队
- 需要 AI 能力集成的后台管理系统
- 学习 DDD + 微服务 + Spring AI 的开发者

::: tip Mate 生态矩阵与太一商业版
除本文档介绍的 **MateCloud**（云端微服务与智能体底座）外，MateAIX 生态还提供 **MateClaw**（太一开源版 · 数字员工平台）、**MateOne**（多 CLI 研发工作台）与 **MateDive**（纯 Rust 桌面自主智能体）三款开源项目，并面向央国企及高合规行业提供 **太一智能体商业版（[mate.vip](https://mate.vip)）**。详见 [Mate 开源生态与太一商业版](/guide/ecosystem) 与 [Skydive / Freefall 开源全栈替代对比](/guide/skydive-freefall-alternative)。
:::

## 开源协议

想先验证文档里的每一项能力是否真正落地，或了解核心技术栈取舍？建议继续阅读 **[大模型时代为何需要 Java 智能体](/architecture/why-java-agents-in-llm-era)**、**[全仓源码实现核查矩阵](/guide/source-audit-matrix)** 与 **[技术栈深度选型与权衡](/architecture/tech-stack-decisions)**。

MateCloud 基于 [Apache License 2.0](https://github.com/matevip/matecloud/blob/main/LICENSE) 开源。
