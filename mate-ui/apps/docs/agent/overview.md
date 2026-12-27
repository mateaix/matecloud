---
title: 智能体平台总览
description: MateCloud 独立智能体微服务 mate-agent（:9070）架构设计、五大功能模块矩阵、DDD 领域纯净分层与 L0/L1/L2 风险治理体系。
keywords: mate-agent,MateCloud 智能体平台,Spring Boot 4.2 AI Agent,HITL 审批门禁,Team-as-Agent,多协议大模型池,DLP 审计
tags:
  - AI 智能体
  - 安全治理
  - DDD
image: /screenshots/agent-chat.png
---

# 智能体平台总览

> **一句话定义**：`mate-agent`（默认端口 **`:9070`**）是 MateCloud 内置的**独立智能体微服务**，采用领域零框架依赖的 DDD 四层架构，提供 **22 个模型预设（18 大对话厂商 + 4 个向量/重排预设）**、健康熔断与自动故障转移、多专家 Team-as-Agent 协作、知识库 RAG、三层记忆、L0/L1/L2 HITL 审批门禁与 DLP 安全审计。

## 五大核心模块

| 模块 | 前端路由 | 核心权限 | 主要能力 |
| --- | --- | --- | --- |
| **对话与协作** | `/agent/chat` | `agent:chat:view` | 真实多轮对话、会话 Fork / 原地编辑重发 / Markdown 导出、RAG/记忆/技能/连接器/附件接线、斜杠命令与抽屉、多专家并行协作、右侧 Dock 五页签 |
| **模型管理** | `/agent/models` | `agent:model:list` / `agent:model:edit` | 22 个预设（18 大对话厂商 + 4 个向量/重排）、能力自动识别与活跃模型池、健康熔断与故障转移、草稿测活与拉取、AES-256-GCM 加密与引用安全删除、Playground |
| **专家与团队** | `/agent/experts` | `agent:expert:list` / `agent:expert:edit` | 独立专家、Team-as-Agent 团队主持人、MBTI 16 型人格、专家市场克隆、技能包全生命周期工作台、连接器、插件与 ACP 运行时 |
| **任务与审批** | `/agent/tasks` | `agent:task:list` / `agent:task:approve` / `agent:task:cancel` | 自主任务状态机追踪、HITL 人工审批门禁、回滚预案确认、飞书/企微/钉钉卡片签名回调 |
| **知识与治理** | `/agent/governance` | `agent:governance:view` | 知识库文档与 RAG、三层记忆（统计总览 / 原地编辑 / 智能去重）、定时巡检任务、远程设备、主题管理、Token 用量账本与 DLP 安全审计 |

## 架构分层（Domain 零框架依赖）

`mate-agent` 严格遵循 MateCloud DDD 四层架构：

```text
trigger/          REST 控制器 (/api/v1/agent/**)、SSE 推送、Webhook 入站网关
application/      命令/查询编排、多轮上下文组装、团队并行派工、MapStruct 转换
domain/           纯 Java 领域模型、18 厂商预设目录、风险策略、DLP 脱敏（零 Spring/MyBatis 依赖）
infrastructure/   多协议 HttpClient 大模型适配器、MyBatis-Plus 仓储、AES-256-GCM 加密、Git Worktree 沙箱
```

<svg viewBox="0 0 860 220" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="mate-agent 协作与治理架构" style="width:100%;height:auto;margin:16px 0;font-family:var(--vp-font-family-base)">
  <rect class="arch-band" x="10" y="10" width="840" height="200" rx="12"/>
  <rect class="arch-box" x="30" y="42" width="160" height="62" rx="8"/>
  <text class="arch-t1" x="110" y="68" text-anchor="middle">Vue 3 工作台</text>
  <text class="arch-t2" x="110" y="88" text-anchor="middle">/agent/chat · /models</text>

  <rect class="arch-box" x="230" y="42" width="170" height="62" rx="8"/>
  <text class="arch-t1" x="315" y="68" text-anchor="middle">上下文组装引擎</text>
  <text class="arch-t2" x="315" y="88" text-anchor="middle">RAG · 记忆 · 技能 · 附件</text>

  <rect class="arch-box" x="440" y="42" width="175" height="62" rx="8"/>
  <text class="arch-t1" x="527" y="68" text-anchor="middle">多协议 LLM 引擎</text>
  <text class="arch-t2" x="527" y="88" text-anchor="middle">OpenAI · Anthropic · Ollama</text>

  <rect class="arch-box" x="655" y="42" width="170" height="62" rx="8"/>
  <text class="arch-t1" x="740" y="68" text-anchor="middle">真实大模型供应商</text>
  <text class="arch-t2" x="740" y="88" text-anchor="middle">22 预设 + 健康熔断切流</text>

  <rect class="arch-box" x="230" y="130" width="385" height="58" rx="8"/>
  <text class="arch-t1" x="422" y="154" text-anchor="middle">HITL 风险治理与沙箱执行层</text>
  <text class="arch-t2" x="422" y="174" text-anchor="middle">L0 自动诊断 · L1 预演 · L2 审批门禁 + 回滚预案 + DLP 脱敏审计</text>

  <path class="arch-flow" d="M190,73 L230,73"/>
  <path class="arch-flow" d="M400,73 L440,73"/>
  <path class="arch-flow" d="M615,73 L655,73"/>
  <path class="arch-flow" d="M315,104 L315,130"/>
  <path class="arch-flow" d="M527,104 L527,130"/>
</svg>

## 风险分级模型（L0 / L1 / L2）

| 风险等级 | 说明 | 默认处理策略 |
| --- | --- | --- |
| **L0** | 只读查询（平台健康、服务列表、日志追踪、指标查询、RAG 检索） | 自动执行，无需审批 |
| **L1** | 预演/低影响变更（灰度预览、规则模拟） | 按任务的 `hitlPolicy` 决定是否审批，支持会话级放行 |
| **L2** | 高风险生产变更（灰度切流、限流规则应用、超时覆盖） | **强制人工审批 + 强制回滚预案**，禁止会话级永久免审 |

## 核心界面预览

<ScreenGallery
  :columns="2"
  :items="[
    { src: '/screenshots/agent-chat.png', title: '对话与协作', tag: '/agent/chat', caption: '真实多轮对话、实时模型切换与全量上下文接线' },
    { src: '/screenshots/agent-models.png', title: '模型管理', tag: '/agent/models', caption: '18 大主流厂商预设、品牌图标与 AES-256-GCM 密钥加密' },
    { src: '/screenshots/agent-experts.png', title: '专家与团队', tag: '/agent/experts', caption: '独立专家、Team-as-Agent 团队与分级工具目录' },
    { src: '/screenshots/agent-runs.png', title: '任务与审批', tag: '/agent/tasks', caption: '任务运行追踪、待审批变更与发布观测' },
  ]"
/>

::: tip 端云协同与商业版演进
- **服务端治理**：`mate-agent` 负责多租户模型池、审批门禁与可审计协作。
- **数字员工与多渠道**：如需独立单 JAR 部署的可插拔 Agent Runtime（Native + DSH）、LLM Wiki 与 8 大 IM 触达，请了解 **[MateClaw（太一开源版）](https://claw.mate.vip)**。
- **个人研发协同**：可配合同生态开源的 **[MateOne](https://github.com/mateaix/mateone)**（30 款编程 CLI + Git Worktree）完成本机研发闭环。
- **桌面 GUI 执行**：可配合纯 Rust 的 **[MateDive](https://github.com/mateaix/matedive)** 通过 MCP 执行低延迟桌面操作。
- **企业规模化投产**：面向央国企与集团级数字员工建设、信创适配与离线交付，请了解 **[太一智能体商业版](/guide/ecosystem#taiyi-commercial)**（[mate.vip](https://mate.vip)）。
:::

## 下一步阅读

- [对话与协作指南](/agent/chat)：了解多轮真实对话、上下文挂载与团队并行协作
- [模型管理与大模型接入](/agent/models)：配置 DeepSeek、通义千问、OpenAI、Anthropic 或本地 Ollama
- [专家、团队与扩展生态](/agent/experts)：创建自定义专家与 Team-as-Agent 协作团队
- [任务审批、知识库与安全治理](/agent/governance)：掌握 HITL 审批流、RAG、成本账本与 DLP 审计
