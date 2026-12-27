---
layout: page
title: AI 原生多租户 DDD 微服务与全栈智能体平台
description: MateCloud 是 AI 原生多租户 DDD 微服务与智能体底座（Java 21 · Spring Boot 4.2.1 · Spring Cloud 2026 · Dubbo 3.3.8 · Spring AI 2.1.1 · Vue 3），与 MateClaw（太一开源版）、MateOne（30 款编程 CLI 工作台）、MateDive（对标 OpenAI Skydive / Freefall 的纯 Rust 桌面智能体）组成 Apache 2.0 生态，向上演进至太一智能体商业版（mate.vip）。
keywords: MateCloud,MateClaw,MateOne,MateDive,太一智能体,OpenAI Skydive 替代,Freefall 开源替代,Computer Use,Rust 桌面智能体,Spring Boot 4.2,Spring AI 2.1,企业级数字员工
image: /screenshots/agent-chat.png
sidebar: false
aside: false
footer: false
faq:
  - q: MateCloud、MateClaw、MateOne、MateDive 四者是什么关系？必须全部部署吗？
    a: 不需要。四者均独立开源并遵循 Apache 2.0 协议：MateDive 是纯 Rust 桌面智能体（p50 ≤ 25ms），MateOne 是 30 款编程 CLI 协同工作台，MateClaw（太一开源版）是单 JAR 多渠道数字员工平台，MateCloud 是多租户 DDD 微服务与 L2 审批底座。按需取用任意一款，需要联动时通过 MCP、OpenAI/Anthropic/Ollama 兼容协议与 ACP JSON-RPC 2.0 无缝打通。
  - q: 正在对比 OpenAI Skydive 和开源爆款 Freefall，应该怎么选？
    a: OpenAI Skydive 体验出色但锁定闭源订阅；Freefall 是热门单机开源替代（MIT）。如果你想要零 Python / 零 JVM、p50 ≤ 25ms、可直接复用 Claude Code / Codex / Gemini CLI 登录态的纯 Rust 桌面执行体，选择 MateDive；若还要打通团队审批、8 渠道数字员工与企业微服务，请组合 MateOne + MateClaw + MateCloud。
  - q: 可以全程离线使用本地模型、零 API 成本运行吗？
    a: 可以。MateDive 与 MateOne 原生支持 Ollama、LM Studio、vLLM；MateClaw 与 MateCloud 的模型池也原生支持 Ollama 内网协议并配备 SSRF 安全策略，敏感屏幕与业务数据可全程留在本机或企业内网。
  - q: 为什么把桌面端规划为 Rust / Tauri 2 而不是 Electron？
    a: 复用系统原生 WebView 带来更低常驻内存与更小安装包体积，并通过 Rust 安全能力层直接对接本地沙箱、系统通知与命令白名单，同时零重写复用 mate-ui 的 Vue 3 + TypeScript 组件库。
  - q: MateCloud 的微服务与单体模式怎么切换？适合小团队吗？
    a: 非常适合。开发测试与中小团队可通过 Maven Profile -Pmonolith 以单体形态一键启动全部能力；业务规模扩大后无缝切回 Spring Cloud 2026 + Dubbo 3.3 分布式集群，业务代码零分叉。
  - q: 如何保证智能体不会误操作生产环境？
    a: 系统严格实行 L0/L1/L2 风险分级：只读查询自动执行，高风险生产变更强制触发 HITL 人工审批并要求回滚预案，同时禁止会话级永久免审；API Key 采用 AES-256-GCM 加密，全程留存 DLP 审计日志。
  - q: 与早期 mate-ai 模块有什么区别？
    a: 早期耦合在业务库中的 mate-ai 已经移除，升级为独立微服务 mate-agent（:9070），具备 18 大厂商多协议模型池、真实多轮对话、Team-as-Agent 并行协作、知识库 RAG、三层记忆与完整治理面板。
  - q: 什么时候应该升级到太一智能体商业版？
    a: 当企业进入集团级多组织权责治理、ERP/OA/CRM 与企业本体中心深度融合、全员太一工作桌面端下发、国产 CPU/OS/数据库/中间件全栈信创适配、完全断网气隙离线交付及原厂 SLA 服务保障阶段时，推荐访问 https://mate.vip 咨询太一智能体商业版。
---

<HomeLanding />
