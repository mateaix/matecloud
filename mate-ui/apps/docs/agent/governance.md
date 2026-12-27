---
title: 任务审批、知识库与安全治理
description: MateCloud 智能体任务审批门禁（/agent/tasks）与知识治理中心（/agent/governance）指南：HITL 回滚预案、RAG 知识库、三层记忆、成本账本、DLP 脱敏与审计态势。
image: /screenshots/agent-governance.png
---

# 任务审批、知识库与安全治理

生产级智能体不仅要“能做事”，更要“**可控、可审计、可回滚**”。MateCloud 通过 **任务与审批**（`/agent/tasks`）与 **知识与治理**（`/agent/governance`）两大页面构建完整的安全治理闭环。

<ScreenGallery
  :columns="2"
  :items="[
    { src: '/screenshots/agent-runs.png', title: '任务与审批', tag: '/agent/tasks', caption: '运行记录、待审批变更、发布与观测、定时任务、项目空间与 Browser/Terminal AI+' },
    { src: '/screenshots/agent-governance.png', title: '知识与治理', tag: '/agent/governance', caption: 'SRE 告警自愈、边缘 Runner 隧道、知识库 RAG、配额审计、长期记忆与安全控制面' },
  ]"
/>

## 任务与审批（`/agent/tasks`）

- **全生命周期状态机**：`PLANNING` → `WAITING_APPROVAL` → `RUNNING` → `VERIFYING` → `SUCCEEDED` / `FAILED` / `CANCELLED` / `ROLLED_BACK`。
- **预算熔断保护**：每条任务强制约束最大步骤数与 Token 预算（`CHAT` 模式默认 `80` 步 / `128K` Token，`PLAN`/`AUTO` 模式默认 `20` 步 / `64K` Token），防止死循环消耗。
- **L2 审批门禁**：涉及灰度切流、限流规则、超时覆盖等变更时，必须携带回滚预案等待人工确认，禁止设为会话级永久免审。
- **IM 远程审批**：支持飞书、企业微信、钉钉发送带签名回调链接的审批卡片（采用常量时间签名校验）。

## 知识与治理（`/agent/governance`）

| 治理能力 | 说明 |
| --- | --- |
| **知识库（RAG）** | 按租户维护运维手册、规范与故障复盘文档（支持分类筛选），在对话中开启 RAG 后自动检索并附带引用条 |
| **分层记忆** | 管理 `EPISODIC`（情景）、`SEMANTIC`（语义）、`PROCEDURAL`（流程）三层记忆，内置统计总览、原地编辑、置顶、检索召回、智能去重与导入导出 |
| **定时巡检** | 基于 Cron 表达式周期触发智能体健康巡检或报告生成 |
| **用量与成本账本** | 自动记录每次真实 LLM 调用的输入/输出 Token 与模型归属，支持按日/月限额控制与 CSV 安全导出（防公式注入） |
| **安全审计与 DLP** | 内置敏感信息脱敏规则预览（API Key、Token、私钥、手机号等），重要操作全量留痕 |
| **远程设备与主题** | 管理远程执行节点租约状态以及严格的平台视觉主题清单（非法 Token 显式报错，不做静默回退） |
| **IM 入站网关** | 统一接入多通道消息回调并路由至对应专家或团队 |

### 记忆工作台增强（统计与智能去重）

记忆管理页基于 `AiMemoryCard` 与 `MemoryMaintenanceDomainService` 提供完整维护闭环：

- **统计总览**（`GET /api/v1/agent/memories/stats`）：实时聚合各层记忆分布、置顶数与召回热度；
- **原地编辑与置顶**（`PUT /api/v1/agent/memories/{id}`、`PUT /{id}/pin`）：支持在治理页或对话侧记忆抽屉直接修订条目与标签；
- **一键智能去重**（`POST /api/v1/agent/memories/dedup`）：按四级优先级自动保留高价值记录 —— **`内置 > 置顶 > 重要度 > 召回次数`**，清理重复与冗余记忆。
