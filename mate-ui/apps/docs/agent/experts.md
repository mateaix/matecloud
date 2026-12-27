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

## ACP 外委运行时

工具目录顶部展示外部编程运行时检测状态：

- **`BUILTIN`**：内置 L0 诊断与沙箱工作区执行器（默认始终就绪）；
- **`CLAUDE_CODE` / `CODEX` / `OPENCODE`**：可通过环境变量按需启用；若未启用或容器 `PATH` 中未安装对应 CLI，系统会显式标记降级原因并平滑回退至内置执行器。
