---
title: 对话与协作
description: MateCloud 对话与协作工作台（/agent/chat）使用指南：真实多轮大模型对话、会话 Fork、原地编辑重发、Markdown 导出、斜杠命令与技能/记忆抽屉、知识库 RAG 与多专家并行协作。
keywords: MateCloud 对话与协作,多专家并行协作,Team-as-Agent,RAG 引用,三层记忆,AI 工程工作台
tags:
  - AI 智能体
  - Harness Engineering
image: /screenshots/agent-chat.png
---

# 对话与协作

> **一句话定义**：**对话与协作**（`/agent/chat`）是 MateCloud 面向研发与运维的三栏式智能体工作台，支持真实多轮多协议大模型对话、实时上下文接线（RAG / 记忆 / 技能 / 连接器 / 附件）、多专家并发协作与右侧 Dock 五页签可观测追踪。

<ScreenGallery
  :columns="1"
  :items="[
    { src: '/screenshots/agent-chat.png', title: '对话与协作工作台', tag: '/agent/chat', caption: '实时模型切换器、专家/团队/项目筛选、Context Chips、快捷指令与四张场景欢迎卡片' },
  ]"
/>

## 三层组件化架构

会话工作台严格遵循三层解耦设计，杜绝单文件上帝组件，同时支持管理后台、独立门户与只读分享页共同复用：

1. **原子展示层（`mate-ui/packages/ui/src/Ai*`）**：纯 Props / Emits / Slots 与 `tokens.css` 语义 CSS 变量，零业务 API / 路由 / Store 依赖。
   - **壳层与导航**：`AiChatShell`（可拖拽三栏分栏 + 移动端抽屉适配）、`AiScopeTabs`（全部/专家/团队/项目键盘无障碍切换）、`AiSessionGroupList`（已置顶/今天/近 7 天/更早分组 + 未读徽标 + 置顶/重命名/分叉/导出/删除）
   - **回合与轨迹渲染**：`AiTurnView`（完整回合容器、`content-visibility: auto` 防长对话重排、超长正文折叠、代码块复制委托、模型/Token/TTFT/降级治理条）、`AiThinkingPanel`（流式深度思考计时 + 完成后自动折叠）、`AiProcessSummary`（工具/MCP/RAG/记忆/技能/连接器汇总与耗时统计）、`AiTrajectoryTimeline`（顺序/耗时双模式泳道时间轴）、`AiTurnStatusBanner`（完成/中止/失败/Token 达上限状态条 + 一键断点续跑）
   - **模块化输入器**：`AiComposerShell`、`AiComposerBody`（自适应高度、IME 安全回车、粘贴/拖拽附件预览、`/` 与 `@` 自动补全）、`AiComposerToolbar`（Context 开关、智能发送/排队/停止主按钮）、`AiQueuedMessagesBar`（排队消息重排/撤回编辑/移除/清空）、`AiContextWindowRing`
   - **多页签可分屏 Dock 与治理卡**：`AiDockWorkspace`（Keep-Alive 多页签、左右/上下分屏、拖拽调宽调高、最大化、动态新增页签）、`AiHitlApprovalCard`（风险徽标、可折叠参数预览、回滚预案、L2 禁止会话级放行、断线状态持久化）、`AiAskQuestionCard`（单选/多选 + 自定义补充）、`AiGlobalSearchModal`（`⌘K` 跨会话检索 + XSS 安全高亮）、`AiShareDialog`（DLP 脱敏只读分享链接管理）
2. **纯状态机与流控组合层（`mate-ui/packages/hooks/src/chat/`）**：
   - 纯 TS 状态机（零 Vue/DOM 副作用，Node 22 原生 `node --test` 毫秒级单测）：`generatingGate`、`sseFrameParser`、`scrollAnchor`、`composerState`、`dockState`、`turnModel`
   - Vue 3 Composables：`useChatStreamSession`（`Last-Event-ID` 断点回放、rAF 高频 token 合批、指数退避重连、刷新恢复）、`useChatScroll`（上滑不抢占与 prepend 零跳动）、`useChatComposer`（草稿持久化、SHA-256 附件去重校验、自动入队/出队）、`useChatDock`（分屏方向与尺寸持久化）
3. **双模式业务容器层（`mate-ui/apps/admin/src/views/agent/`）**：
   - `ClassicChatView`：经典对话模式（日常问答、专家协作、MCP 连接器、团队并行派工）
   - `ProjectChatView`：项目工作区模式（绑定项目仓库与隔离 Git Worktree、直达链接复制、文件树/Diff/终端分屏联动、人工接管状态条）
   - `AgentChatView`：轻量双模式路由入口壳；`AgentShareView`：复用 `AiTurnView` 的 DLP 脱敏只读快照视图。

### 前端单元测试与性能基线

```bash
# 运行纯状态机单测与长对话/高频 SSE 性能基准测试
pnpm --dir mate-ui --filter @matecloud/hooks test

# 管理端类型检查与生产构建
pnpm --dir mate-ui --filter @matecloud/admin build
```

## 三栏界面结构

| 区域 | 核心能力 |
| --- | --- |
| **左侧导航栏（`AiChatShell` + `AiScopeTabs` + `AiSessionGroupList`）** | `全部 / 专家 / 团队 / 项目` 范围切换、置顶与时间分组、未读徽标、会话标题实时搜索、置顶/重命名/分叉/导出/删除 |
| **中央对话流（`AiTurnView`）** | 顶栏实时模型切换器（`AiModelPicker` + 厂商品牌图标，可一键跳转 `/agent/models`）、经典/项目模式切换、场景欢迎卡片、流式深度思考面板（`AiThinkingPanel`）、过程汇总条（`AiProcessSummary`）、知识库引用条（`KnowledgeCitationsStrip`）、HITL 审批卡（`AiHitlApprovalCard`）、追问卡（`AiAskQuestionCard`）、底部治理指标与操作栏 |
| **右侧/底部可分屏 Dock（`AiDockWorkspace` + `AgentDockContent`）** | 五个 Keep-Alive 页签（`产物`、`文件 & Diff`、`终端`、`接管`、`执行轨迹`），支持左右/上下分屏切换、拖拽调尺寸、最大化与点击轨迹节点联动产物预览 |

### 会话效率能力

- **会话分支 Fork**：点击任意会话可分叉出独立副本（`POST /{id}/fork`），用于对比不同提示词或模型方案而不污染原上下文；
- **历史消息原地编辑重发**：支持直接修改某条历史步骤并触发重算（`POST /{id}/steps/{stepId}/edit`）；
- **导出 Markdown**：一键将完整对话与产物导出为标准 Markdown 文档（`GET /{id}/export`）。
- **模块化工作台结构**：输入区由 `AgentComposer` 独立承载，配合 `AiSlashMentionMenu`（斜杠命令与 `@` 提及弹层）、`AiMemoryStrip` 与 `AiGeneratingIndicator` 实现低耦合复用。

## 真实上下文接线（Composer）

底部输入框默认采用 **`CHAT`（智能对话）** 模式，支持随时切换为 `PLAN`（先计划后审批）或 `AUTO`（自动执行），并可按轮次挂载以下上下文：

1. **知识库 RAG**：点击「知识库」开关并可选分类筛选，命中的文档标题与相关度会通过引用条展示，点击可在右侧 Dock 查看摘录。
2. **分层记忆**：默认开启记忆召回（按钮显示当前专家关联记忆条数），也可在任意助手回复底部点击「记忆」一键沉淀为长期记忆。
3. **技能包**：多选挂载已发布的技能模板，将提示词规范自动注入本轮系统上下文。
4. **连接器**：勾选已接入的外部连接器实例，向模型暴露当前协同能力说明。
5. **项目空间**：在左侧「项目」页签切换项目，自动切换默认专家并注入项目名、仓库地址与默认分支。
6. **附件上传**：点击「附件」上传文本或代码文件（单文件上限 2MB），前端计算 SHA-256 并注册至 `/api/v1/agent/attachments`，同时将前 12KB 内容随本轮请求安全送入上下文。
7. **工具增强**：开启「工具」开关后，系统会先调用 L0 运维只读工具（平台状态、服务列表、日志检索、指标查询），再由真实大模型结合证据生成结论。

## 快捷指令与 @点名

| 指令 | 作用 |
| --- | --- |
| `/help` | 展示当前工作台支持的全部斜杠指令说明 |
| `/plan <目标>` | 在对话中生成结构化 Markdown 执行计划并挂起等待「批准执行」 |
| `/remember <内容> [#标签]` | 直接写入一条长期记忆（`SEMANTIC`），自动提取 `#tag` 标签 |
| `/memory` | 快速打开右侧记忆抽屉（`ChatMemoryDrawer`）检视与维护当前专家记忆 |
| `/skills` | 快速打开右侧技能抽屉（`ChatSkillDrawer`）浏览或启停可用技能 |
| `/skill <code> <prompt>` | 显式注入指定技能包并执行本轮请求（轨迹记录 `skill_inject` 步骤） |
| `/ops <指令>` | 直连对话式控制面执行查询或受控变更（例如 `/ops 查看所有专家`） |
| `/status` | 触发平台健康状态与错误日志巡检 |
| `@<专家编码>` | 在团队会话中定向点名某位成员参与本轮分析 |

::: tip 多轮追问与模型切换
已完成的对话（状态为 `SUCCEEDED`）无需重建新任务，直接在底部输入即可继续多轮追问；切换顶栏模型下拉框后点击消息底部的「**重试**」，即可使用新模型重新生成上一轮回答。
:::

## 团队并行协作（Team-as-Agent）

当选择左侧的团队（例如 `dev-delivery-team`）发起对话时：

- 主持人仅负责规划、调度与综合汇总，禁止直接执行危险工具；
- 系统为每个目标成员创建独立 `memberThreadId`（`taskId::memberCode`）并发执行；
- 若已配置真实大模型，各成员会结合自身角色与只读工具输出真实作答，最终由主持人汇总输出。
- 若输入包含「灰度」「限流」「超时」等高风险变更词，会自动暂停并弹出带回滚预案的 L2 审批卡片。

## 真流式生成、断线重连、审批续跑与只读分享

- **逐 Token 真流式输出**：`DynamicAgentLlmAdapter.chatWithToolsStream` 原生解析 OpenAI 兼容 / Ollama / Anthropic SSE 流（支持 `reasoning_content` 与 `<think>...</think>` 分流），通过批量节流通道推送 `thought.delta` 与 `message.delta`。
- **分布式 SSE 回放与断线续传**：`SseAgentEventPublisher` 为每条事件分配单调序号 `seq` 并写入 Redis/Caffeine 回放缓冲（`200` 条 / `10m`），配合 Redisson `RTopic("mate:agent:stream:events")` 跨副本广播与 `20s` 心跳；前端重连时自动携带 `Last-Event-ID` 补齐缺失事件。
- **跨副本协同中止**：点击「停止」通过 `TaskCancellationRegistry`（Redisson `RTopic("mate:agent:stream:cancel")`）立即中止上游 HTTP 流，保留已生成的半段内容并标记 `[已中止生成]`。
- **审批后自动续跑**：`CHAT` 模式或 `mcp:` 高危工具在人工审批通过后，后端自动执行工具并将真实结果喂回流式 LLM 循环继续作答，不再停留在静态提示。
- **全局检索（`⌘K`）**：调用 `GET /api/v1/agent/tasks/search` 跨会话标题、目标、摘要与历史消息步骤检索并返回上下文摘录。
- **DLP 脱敏只读分享**：通过 `/share/:token`（后端 `GET /api/v1/agent/public/shares/{token}`）分享只读快照，自动剔除内部 `TOOL_RESULT` / `APPROVAL` 载荷并全量执行 DLP 脱敏，支持有效期与随时撤销。

## 相关接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `POST` | `/api/v1/agent/tasks?async=true` | 创建对话或任务（`async=true` 立即返回并走真流式 SSE） |
| `POST` | `/api/v1/agent/tasks/{id}/messages?async=true` | 多轮追问（已完成会话自动重开，支持异步流式） |
| `POST` | `/api/v1/agent/tasks/{id}/regenerate?async=true` | 支持换模型重新生成上一轮 |
| `GET` | `/api/v1/agent/tasks/search?q=...` | 全局会话与消息检索 |
| `POST` / `GET` | `/api/v1/agent/tasks/{id}/share` / `shares` | 生成或查看当前会话的只读分享链接 |
| `DELETE` | `/api/v1/agent/tasks/shares/{shareId}` | 撤销分享链接 |
| `GET` | `/api/v1/agent/public/shares/{token}` | 免登录访问 DLP 脱敏只读分享快照 |
| `POST` | `/api/v1/agent/tasks/{id}/fork` | 从当前会话分叉创建新会话 |
| `POST` | `/api/v1/agent/tasks/{id}/steps/{stepId}/edit` | 原地编辑历史消息步骤并重发 |
| `GET` | `/api/v1/agent/tasks/{id}/export` | 导出会话为 Markdown 文档 |
| `PATCH` | `/api/v1/agent/tasks/{id}/title` | 重命名会话标题 |
| `DELETE` | `/api/v1/agent/tasks/{id}` | 删除会话 |
| `GET` | `/api/v1/agent/tasks/{id}/stream` | SSE 实时事件流（支持 `Last-Event-ID` 断点回放） |
