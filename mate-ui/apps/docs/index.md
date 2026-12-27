---
layout: home
title: AI 原生多租户 DDD 微服务平台
description: MateCloud 是基于 Java 21、Spring Boot 4.2、Spring Cloud 2026、Nacos 3、Dubbo 3.3、Spring AI 2.1、Sa-Token、MyBatis-Plus 3.5 与 Vue 3 的 AI 原生多租户微服务脚手架，内置独立智能体平台 mate-agent，支持 18+ 厂商大模型接入、多专家团队协作、知识库 RAG、分层记忆与 HITL 审批门禁。
image: /screenshots/agent-chat.png

hero:
  name: MateCloud
  text: AI 原生多租户微服务与智能体平台
  tagline: Java 21 · Spring Boot 4.2 / Spring Cloud 2026 / Dubbo 3.3 / Spring AI 2.1.1 / Vue 3 —— 内置独立智能体微服务（mate-agent），支持 18 大厂商大模型、多专家并行协作、RAG、分层记忆与 HITL 审批运维。
  actions:
    - theme: brand
      text: 快速开始
      link: /guide/quick-start
    - theme: alt
      text: 智能体平台
      link: /agent/overview
    - theme: alt
      text: 产品预览
      link: /guide/showcase
    - theme: alt
      text: GitHub
      link: https://github.com/mateaix/matecloud

features:
  - icon:
      src: /feature/network.svg
      width: 24
      height: 24
    title: 微服务 · 单体双形态
    details: Spring Cloud 2026 + Dubbo 3.3 + Nacos 3 注册配置；mate-monolith 单体模式一键切换；灰度路由、限流熔断与 Seata 分布式事务
  - icon:
      src: /feature/sparkles.svg
      width: 24
      height: 24
    title: 独立智能体平台（mate-agent）
    details: 内置对话与协作工作台、多专家 Team-as-Agent 并行派工、知识库 RAG、三层记忆、技能包、连接器、附件与 DLP 安全审计
  - icon:
      src: /feature/blocks.svg
      width: 24
      height: 24
    title: 18 大厂商真实大模型接入
    details: 支持 OpenAI 兼容、Anthropic 原生与本地 Ollama 三类协议，内置品牌图标、AES-256-GCM 密钥加密、远端模型拉取与 Playground
  - icon:
      src: /feature/layers.svg
      width: 24
      height: 24
    title: DDD 四层架构
    details: trigger / application / domain / infrastructure，Domain 层零框架依赖，CQRS 读写分离，MapStruct 转换
  - icon:
      src: /feature/loop.svg
      width: 24
      height: 24
    title: MCP 原生 · 工程闭环
    details: mate --mcp 把 CLI 与业务 @Tool 暴露为 MCP 工具，让 AI Agent 在「观察 → 推理 → 执行 → 反馈」闭环中安全操作集群
  - icon:
      src: /feature/terminal.svg
      width: 24
      height: 24
    title: mate-cli 全栈管控
    details: 一条命令脚手架 DDD 模块、逆向生成代码，服务 / RPC / 缓存 / 数据库调试，Nacos 配置、健康检查与内置 MCP Server
  - icon:
      src: /feature/layout.svg
      width: 24
      height: 24
    title: Vue 3 管理前端
    details: pnpm monorepo + Vite + Element Plus + TypeScript，统一设计令牌、动态菜单注册、暗色/亮色主题与开箱即用组件库
  - icon:
      src: /feature/building.svg
      width: 24
      height: 24
    title: 多租户与 Sa-Token 1.46
    details: 行级 / Schema / 独立数据源三种隔离模式，支持密码、短信与企微/钉钉/飞书/LDAP 统一身份源，fail-closed 安全策略
  - icon:
      src: /feature/activity.svg
      width: 24
      height: 24
    title: 可观测与 HITL 审批治理
    details: Actuator + Prometheus + Micrometer 追踪；@ApiSign / @RateLimit / @AuditLog / @Idempotent / L2 强制审批与回滚预案
---

<FeatureShowcase />

<EcosystemSection />
