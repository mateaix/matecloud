---
title: Mate 开源生态与太一商业版
description: MateAIX 产品生态全景：MateCloud 企业级微服务与智能体底座、MateClaw 数字员工平台（太一开源版）、MateOne 多 CLI 研发工作台、MateDive 纯 Rust 桌面智能体，以及面向央国企与高合规行业的太一智能体商业版。
keywords: MateAIX,MateCloud,MateClaw,MateOne,MateDive,太一智能体,OpenAI Skydive 替代,Freefall 替代,开源 AI Agent 生态,数字员工平台
tags:
  - 开源生态
  - AI 智能体
  - Rust 桌面端
image: /screenshots/matecloud-architecture.png
faq:
  - q: MateAIX 开源生态的四款项目分别解决什么问题？
    a: MateDive 解决本机 25ms 桌面接管（纯 Rust 对标 Skydive/Freefall），MateOne 解决 30 款编程 CLI 的协同与盲测，MateClaw（太一开源版）解决单 JAR 多渠道数字员工与 LLM Wiki，MateCloud 解决多租户 DDD 微服务与 L2 审批治理底座。
  - q: 如果我正在评估 OpenAI Skydive 或 Freefall，应该从哪个项目看起？
    a: 建议直接阅读《Skydive 与 Freefall 开源全栈替代方案》专题页，从 MateDive 纯 Rust 桌面执行体一路看到 MateOne、MateClaw、MateCloud 与太一商业版。
  - q: 四个开源项目是否必须一起部署？
    a: 不必。四者均独立开源并遵循 Apache 2.0 协议，可以单独部署任何一款；需要端云联动时，通过 MCP（mate --mcp）、OpenAI/Anthropic/Ollama 兼容协议与 ACP JSON-RPC 2.0 串联。
  - q: 开源生态版和太一智能体商业版的核心边界在哪里？
    a: 开源生态版面向开发者与技术团队自由搭建与二次开发；太一智能体商业版（mate.vip）面向央国企与集团级生产落地，额外提供企业本体中心、岗位化数字员工网络、太一工作桌面端、国产信创全栈认证适配、完全断网离线交付与原厂 SLA 服务。
---

# Mate 开源生态与太一商业版

> **人们以为自己需要一个更聪明的聊天框。其实不是。**
> 当 OpenAI Skydive 与开源项目 Freefall 把「AI 动手操作电脑」推上热搜，我们看到了真正缺失的那一块拼图：一套从 **25ms 纯 Rust 桌面接管** 直通 **企业核心微服务**、每一层都敢开源、每一环都可审计的 AI 操作系统。

::: tip 热点专题 · 正在评估 OpenAI Skydive 或 Freefall？
查看深度对比与 30 秒选型：**[Skydive 与 Freefall 开源全栈替代方案 →](/guide/skydive-freefall-alternative)**（涵盖运行时延迟、CLI 复用、急停护栏、企业审批与信创离线交付）。
:::

MateAIX 围绕 **「云端治理底座 × 数字员工中枢 × 研发协同工作台 × 本机桌面执行」** 构建了一套可独立使用、亦可按需组合的开源与商业产品矩阵：

- **开源四件套（Apache 2.0）**：`MateCloud`（云端微服务与智能体底座）、`MateClaw`（太一开源版 · 数字员工平台）、`MateOne`（多 CLI 研发工作台）、`MateDive`（纯 Rust 桌面自主智能体）——满足个人开发者与技术团队的自主搭建和二次开发。
- **企业商业旗舰**：**太一智能体商业版（[mate.vip](https://mate.vip)）**——面向央国企、集团型企业及高合规行业，提供从本体数据融合、岗位化数字员工网络到信创全栈离线交付的完整商业化平台。

## 生态定位与协同全景

<div class="arch-diagram-card">
<svg viewBox="0 0 800 340" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Mate 开源生态与太一智能体商业版协同全景图" style="width:100%;min-width:0;height:auto;font-family:var(--vp-font-family-base)">
  <defs>
    <marker id="ecoArrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="var(--vp-c-brand-1)" />
    </marker>
  </defs>
  <rect class="arch-canvas" x="6" y="6" width="788" height="328" rx="12" />
  <rect class="arch-box-accent" x="24" y="22" width="752" height="96" rx="10" />
  <text class="arch-cap" x="42" y="42">ENTERPRISE COMMERCIAL · 商业化旗舰演进</text>
  <text class="arch-t1" x="42" y="66" style="font-size:16px">太一智能体 · 企业商业版（mate.vip）</text>
  <text class="arch-t2" x="42" y="86" style="font-size:10.5px">面向央国企 / 集团型企业 / 高合规行业的可管控智能体与数字员工平台</text>
  <text class="arch-t3" x="42" y="103" style="font-size:9.5px">私有化离线交付 · 多级组织权责治理 · SLA 专属技术支持</text>
  <rect class="arch-pill-green" x="476" y="34" width="136" height="26" rx="13" />
  <text class="arch-t2" x="544" y="51" text-anchor="middle" style="font-size:10px;font-weight:600;fill:var(--vp-c-text-1)">企业本体与业务融合</text>
  <rect class="arch-pill-green" x="622" y="34" width="136" height="26" rx="13" />
  <text class="arch-t2" x="690" y="51" text-anchor="middle" style="font-size:10px;font-weight:600;fill:var(--vp-c-text-1)">岗位化数字员工网络</text>
  <rect class="arch-pill" x="476" y="68" width="136" height="26" rx="13" />
  <text class="arch-t2" x="544" y="85" text-anchor="middle" style="font-size:10px;font-weight:600;fill:var(--vp-c-text-1)">太一工作桌面端</text>
  <rect class="arch-pill" x="622" y="68" width="136" height="26" rx="13" />
  <text class="arch-t2" x="690" y="85" text-anchor="middle" style="font-size:10px;font-weight:600;fill:var(--vp-c-text-1)">信创全栈离线交付</text>
  <path class="arch-flow" d="M 121 154 L 121 120" marker-end="url(#ecoArrow)" />
  <path class="arch-flow" d="M 307 154 L 307 120" marker-end="url(#ecoArrow)" />
  <path class="arch-flow" d="M 493 154 L 493 120" marker-end="url(#ecoArrow)" />
  <path class="arch-flow" d="M 679 154 L 679 120" marker-end="url(#ecoArrow)" />
  <text class="arch-lbl" x="128" y="140" style="font-size:9.5px">底座升级</text>
  <text class="arch-lbl" x="314" y="140" style="font-size:9.5px">开源演进</text>
  <text class="arch-lbl" x="500" y="140" style="font-size:9.5px">研发协同</text>
  <text class="arch-lbl" x="686" y="140" style="font-size:9.5px">端侧执行</text>
  <rect class="arch-band" x="20" y="154" width="760" height="126" rx="10" />
  <text class="arch-cap" x="36" y="172">OPEN SOURCE ECOSYSTEM · APACHE 2.0 开源矩阵</text>
  <rect class="arch-box" x="36" y="184" width="170" height="82" rx="8" />
  <text class="arch-t1" x="121" y="207" text-anchor="middle" style="font-size:11.8px">MateCloud</text>
  <text class="arch-t2" x="121" y="226" text-anchor="middle" style="font-size:9.2px">云端微服务底座</text>
  <text class="arch-t3" x="121" y="244" text-anchor="middle" style="font-size:8.6px">Spring Boot 4.2 · DDD</text>
  <text class="arch-t3" x="121" y="257" text-anchor="middle" style="font-size:8.4px">mate-agent · HITL</text>
  <rect class="arch-box" x="222" y="184" width="170" height="82" rx="8" />
  <text class="arch-t1" x="307" y="207" text-anchor="middle" style="font-size:11.8px">MateClaw（太一）</text>
  <text class="arch-t2" x="307" y="226" text-anchor="middle" style="font-size:9.2px">数字员工平台</text>
  <text class="arch-t3" x="307" y="244" text-anchor="middle" style="font-size:8.6px">双引擎 Runtime · Wiki</text>
  <text class="arch-t3" x="307" y="257" text-anchor="middle" style="font-size:8.4px">8 大 IM · 自动切流</text>
  <rect class="arch-box" x="408" y="184" width="170" height="82" rx="8" />
  <text class="arch-t1" x="493" y="207" text-anchor="middle" style="font-size:11.8px">MateOne</text>
  <text class="arch-t2" x="493" y="226" text-anchor="middle" style="font-size:9.2px">多 CLI 研发工作台</text>
  <text class="arch-t3" x="493" y="244" text-anchor="middle" style="font-size:8.6px">Rust + Tauri v2 + Java</text>
  <text class="arch-t3" x="493" y="257" text-anchor="middle" style="font-size:8.4px">30 CLI · Arena · Worktree</text>
  <rect class="arch-box" x="594" y="184" width="170" height="82" rx="8" />
  <text class="arch-t1" x="679" y="207" text-anchor="middle" style="font-size:11.8px">MateDive</text>
  <text class="arch-t2" x="679" y="226" text-anchor="middle" style="font-size:9.2px">纯 Rust 桌面智能体</text>
  <text class="arch-t3" x="679" y="244" text-anchor="middle" style="font-size:8.6px">零 Python / 零 JVM</text>
  <text class="arch-t3" x="679" y="257" text-anchor="middle" style="font-size:8.4px">≤ 25ms · GUI · 急停</text>
  <path class="arch-flow" d="M 207 225 L 221 225" marker-start="url(#ecoArrow)" marker-end="url(#ecoArrow)" />
  <path class="arch-flow" d="M 393 225 L 407 225" marker-start="url(#ecoArrow)" marker-end="url(#ecoArrow)" />
  <path class="arch-flow" d="M 579 225 L 593 225" marker-start="url(#ecoArrow)" marker-end="url(#ecoArrow)" />
  <rect class="arch-sub" x="24" y="292" width="752" height="28" rx="7" />
  <text class="arch-mono" x="400" y="310" text-anchor="middle" style="font-size:9.6px">开放协议总线：MCP (mate --mcp) · OpenAI / Anthropic / Ollama 兼容 · ACP JSON-RPC · WebSocket Bridge</text>
</svg>
</div>

## 一次真实生产交付的端云协同全链路

以「修复订单超时缺陷并灰度发布」为例，四款开源项目如何各司其职、串联成一个零失误闭环：

1. **并行研发（MateOne）**：在隔离 Git Worktree 中调度 Claude Code 与 Codex 并行定位根因与补充回归测试，用 Arena 盲测与 Diff 审查门禁合入最优补丁。
2. **治理发布（MateCloud · `mate-agent`）**：通过 `mate --mcp` 读取服务健康与链路指标（L0 自动执行），生成带回滚预案的灰度切流变更卡（L2 强制人工审批）。
3. **跨渠道播报与确认（MateClaw）**：将审批卡片与发布总结推送至飞书 / 钉钉 / 企微群，负责人手机一键确认，结果自动沉淀进 LLM Wiki 双向知识库。
4. **端侧巡检与验收（MateDive）**：以纯 Rust 毫秒级响应唤起本地浏览器或桌面工具核对最终页面状态，遇异常随时双按 `Esc` 急停。
5. **集团规模化复制（太一智能体商业版）**：当同样的能力需要铺开到全集团岗位、接入 ERP/OA 本体中心并在信创离线机房长期运行时，平滑升级至 [太一商业版](https://mate.vip)。

---

## 产品矩阵与选型决策表

| 产品 | 核心定位与典型场景 | 技术形态 | 授权与获取 |
| --- | --- | --- | --- |
| **MateCloud** | 企业级微服务与智能体底座；适用于后端架构师与企业研发团队搭建多租户 SaaS、统一模型池与可审计 `mate-agent` | Java 21 · Spring Boot 4.2 · Cloud 2026 · Dubbo 3.3 · Vue 3 | Apache 2.0<br>[GitHub](https://github.com/mateaix/matecloud) · [Gitee](https://gitee.com/matevip/matecloud) |
| **MateClaw**<br>（太一开源版） | 可插拔 Agent Runtime 与数字员工平台；适用于 IT 部门部署多用户审批、多渠道触达与 LLM Wiki 知识协同 | Java 21 · Spring Boot 4.2 · Spring AI 2.1 · AgentScope · DSH · Vue 3 | Apache 2.0<br>[GitHub](https://github.com/mateaix/mateclaw) · [官网](https://claw.mate.vip) · [演示](https://claw-demo.mate.vip) |
| **MateOne** | 多智能体研发工作台；适用于个人开发者与研发效能组统一调度 30 款编程 CLI、Arena 盲测辩论与 Git Worktree 并行开发 | Rust + Tauri v2（免 Java SQLite）+ 可选 Java 服务端 | Apache 2.0<br>[GitHub](https://github.com/mateaix/mateone) |
| **MateDive** | 纯 Rust 本地优先桌面智能体；适用于低延迟桌面指令、跨软件 GUI 自动化及复用已有 CLI 登录态执行任务 | Pure Rust（零 Python / 零 JVM）· 悬浮胶囊桌面端 | Apache 2.0<br>[GitHub](https://github.com/mateaix/matedive) |
| **太一智能体商业版** | 企业级可管控数字员工平台；面向央国企、集团型企业与金融能源等高合规单位，提供本体融合、数字员工网络与信创离线交付 | 云端治理集群 + 太一工作桌面端 + 信创全栈离线包 | 商业授权<br>[mate.vip](https://mate.vip) |

---

## MateClaw（太一开源版）：可插拔 Agent Runtime 与数字员工平台 {#mateclaw}

**[MateClaw](https://github.com/mateaix/mateclaw)**（中文名 **太一**，官方站点 [claw.mate.vip](https://claw.mate.vip)）是一款「你的第二大脑」式、可由 IT 部门放心签收部署的开源数字员工平台。一次单 JAR 部署即可同时获得推理、知识、记忆、工具、渠道与治理能力。

### 核心能力

- **Native AgentScope + DSH 双引擎运行态**：同一套数字员工既可跑在原生 AgentScope Java（支持 ReAct、Plan-and-Execute、Goal 与 Team Run），也可通过 SDK JSON-RPC 接入受管理的 DeepSeek Harness（DSH）外部推理循环，统一收口于相同的工作空间边界、Tool Guard、审批与审计体系。
- **多供应商健康追踪与自动故障转移**：内置 Provider Health Tracker，主供应商出现 401、限流或网络抖动时自动切入冷却窗口，按优先级无缝切换至下一家健康供应商（DashScope、OpenAI、Anthropic、Gemini、DeepSeek、Kimi、Ollama、LM Studio、MLX 等）恢复当前请求。
- **LLM Wiki 双向知识库与可溯源引用**：摄入 PDF、Markdown 或网页后自动构建带 `[[links]]` 的结构化知识页面，生成内容保留可溯源引用抽屉，点击即可核验原文片段。
- **五端触达，一套大脑**：同时提供 **Web 控制台**（含运行态控制台与一键回收）、**桌面端**（内置 JRE 21 开箱即用）、**Webchat 嵌入组件**（一行 `<script>` 挂载任意站点）、**8 大 IM 渠道**（钉钉、飞书、企微、微信、Telegram、Discord、QQ、Slack，单渠道故障隔离）以及 **Plugin SDK** 第三方扩展包。
- **多用户治理与可审阅技能经验**：内置 6 类数字员工模板、支持员工保存为工作区模板与可选协调员模式，敏感操作走审批并保留完整审计轨迹；支持逐条审阅或撤回技能经验、快照恢复影响预览与精确记忆编辑。

### 与 MateCloud 的协同方式

- **同源技术栈**：MateClaw 与 MateCloud 共享 Java 21、Spring Boot 4.2、Spring AI 2.1、MyBatis-Plus 与 Vue 3 工程基因，后端团队零切换成本。
- **MCP 集群联动**：MateClaw 可开箱作为独立数字员工中枢运行，也可通过 MCP 协议直接调用 MateCloud 的 `mate-cli --mcp` 与业务 `@Tool`，打通「多渠道数字员工入口 → 微服务集群治理」。
- **商业化平滑演进**：开源版满足单团队与中小组织私有化部署；面向央国企与集团级本体中心融合、国产信创全栈与完全离线投产时，可平滑升级至 [太一智能体商业版](#taiyi-commercial)。

> 官方入口：[GitHub 仓库](https://github.com/mateaix/mateclaw) · [官网 claw.mate.vip](https://claw.mate.vip) · [在线文档](https://claw.mate.vip/docs) · [在线演示](https://claw-demo.mate.vip)

---

## MateOne：多智能体研发工作台 {#mateone}

**[MateOne](https://github.com/mateaix/mateone)** 定位于「多个智能体，一个工作台」，解决研发人员在多款 AI 编程 CLI、多个大模型账号与多分支并行开发之间来回切换的痛点。

### 核心能力

- **30 款本机编程 CLI 统一驱动**：自动发现国内外 30 款主流编程 CLI（含 Claude Code、Codex、Gemini CLI、Kimi Code、Aider、Qwen Code 等），其中 **16 款支持 ACP 暖连接池**，并支持单个或批量只读测活。
- **Arena 盲测与共识辩论**：内置 `本地 vs 云端`、`模型 vs CLI`、`CLI vs CLI` 对战预设，支持盲测模式（`Alt+B`）、行级 Diff 对照（`Alt+D`）、W-L-T 榜单与 Markdown 报告导出。
- **隔离 Git Worktree 并行协同**：多智能体成员在各自独立的 Git Worktree 中并行修改代码，配合 Split / Unified 双模式 Diff 审查与高风险操作审批门禁。
- **四协议多模态 Rust 桥接**：内置 `llm-bridge` 在 OpenAI Chat / Responses / Anthropic / Gemini 之间无损转换图文载荷，并在请求离机前自动脱敏密钥与私网地址。
- **单机免 Java → 团队平滑切换**：个人电脑走免 Java 的 SQLite 模式即可完整使用；团队可按需开启 Docker Compose / 混合模式，启用多租户 RBAC、IM 审批卡与成本治理。
- **桌面端签名自动更新**：基于 **Rust + Tauri v2** 构建，提供 Ed25519 签名校验应用内自动更新。

### 与 MateCloud 的协同方式

- 通过 `mate-cli --mcp` 将 MateCloud 集群中的服务巡检、RPC 调试、代码生成及业务 `@Tool` 直接暴露为 MateOne 的 MCP 工具。
- 研发团队可让 MateOne 接入 MateCloud（`mate-agent`）统一维护的企业大模型网关与审计规则，兼顾个人端效率与团队级治理。

---

## MateDive：纯 Rust 桌面自主智能体 {#matedive}

**[MateDive](https://github.com/mateaix/matedive)** 是一款面向日常办公与系统操作的 **纯 Rust 本地优先桌面智能体**，追求极致轻量、低延迟响应与可验证的安全边界。

### 核心能力

- **纯 Rust 原生性能**：零 Python、零 JVM 运行时依赖，面向打开文件、滚动、缩放、撤销等高频桌面指令实现 **p50 ≤ 25ms** 即时响应。
- **复用已有 CLI 与本地模型**：直接在隔离临时沙箱中复用 Claude Code、Codex、Gemini CLI 等现有登录态，免除额外 API Key；也支持 Ollama、LM Studio、vLLM 等本地模型。
- **非侵入式悬浮胶囊 UI**：平时收起为屏幕边缘的轻盈胶囊，配合穿透式高亮层、独立 AI 光标与拖拽授权 Dock，减少对正常工作的打断。
- **四档可控运行模式**：支持 `Dry-run`（安全预览计划）、`Guide`（指引点击不夺取控制权）、`Background`（无障碍后台操控目标应用）、`Drive`（完整键鼠自动化）。
- **安全控制优先**：移动鼠标或敲击键盘立即暂停；双按 `Esc` 立即急停所有动作；画面离机前自动遮罩密码输入框。
- **MCP 原生就绪**：可作为端侧工具节点或 MCP 客户端接入上层智能体工作流。

### 与 MateCloud 的协同方式

- 当任务需要跨越浏览器与 API、直接操作本地操作系统或桌面软件 GUI 时，**MateDive** 可作为 MCP 端侧执行体与 `mate-agent` 联动。
- 其纯 Rust 架构与 MateCloud 文档中规划的 **Rust / Tauri 2 桌面端演进路线**（详见 [总体架构](/architecture/overview)）一脉相承。

---

## 太一智能体商业版：企业级可管控数字员工平台 {#taiyi-commercial}

当企业从技术验证与研发提效走向 **集团级生产落地** 时，仅依赖开源脚手架往往还需要大量组织权责、行业本体、信创适配与安全合规工程投入。**太一智能体商业版** 正是基于 Mate 开源技术体系沉淀的企业级商业化旗舰产品。

### 核心商业化能力

1. **企业数据、业务语义与本体中心融合**：打通 ERP、OA、CRM、数据中台与知识库，以统一业务本体为智能体提供准确、可追溯的企业上下文。
2. **岗位化数字员工与智能体网络**：将组织经验沉淀为标准「技能」，组合为具备岗位职责与权限边界的「数字员工」，支持跨部门多数字员工协同编排。
3. **太一工作桌面端**：为每位员工提供统一、可控的日常办公智能体桌面入口，无缝连接企业门户、文档与 IM 审批流。
4. **国产信创全栈适配与离线私有化交付**：支持国产 CPU、操作系统、数据库与中间件环境，提供完全断网环境下的离线镜像交付包与安全加固方案。
5. **多级组织治理与专属 SLA 服务**：覆盖集团—子公司—部门多级授权、审计留痕、成本配额核算，以及原厂架构咨询、定制实施与 SLA 响应保障。

### 开源生态版 vs 太一智能体商业版

| 对比维度 | 开源生态版（MateCloud / MateClaw / MateOne / MateDive） | 太一智能体商业版 |
| --- | --- | --- |
| **核心目标** | 技术团队快速构建微服务、AI 工具与研发工作台 | 央国企与集团级数字员工规模化投产与统一管控 |
| **部署形态** | Docker Compose / K8s / 桌面单机 | 云原生私有化 / 混合云 / **完全离线气隙环境** |
| **模型与多智能体** | 18+ 厂商模型接入、Team-as-Agent、30 款编程 CLI | 企业大模型工厂、岗位化数字员工与智能体网络编排 |
| **数据与业务融合** | 知识库 RAG、三层记忆、MCP 连接器、业务 `@Tool` | **企业本体中心**、业务语义层与政企异构系统深度集成 |
| **桌面终端** | MateOne / MateDive 开源桌面端 | **太一工作桌面端**（统一组织下发、管控与安全策略） |
| **信创合规适配** | 标准 Linux / macOS / Windows 环境 | **国产 CPU / OS / 数据库 / 中间件全栈信创认证适配** |
| **支持与保障** | 开源社区 Issue / PR 协作（Apache 2.0） | **原厂架构顾问、定制实施交付与专属 SLA 服务** |

::: tip 商业咨询与方案演示
如需了解 **太一智能体商业版** 的行业落地案例、信创适配清单、离线部署方案或预约产品演示，请访问官方门户：**[https://mate.vip](https://mate.vip)**。
:::

## 常见选型问答（FAQ）

### MateAIX 开源生态的四款项目分别解决什么问题？

- **MateDive**：解决本机 25ms 桌面接管（纯 Rust 对标 Skydive / Freefall）；
- **MateOne**：解决 30 款编程 CLI 的协同、Arena 盲测与 Git Worktree 并行开发；
- **MateClaw（太一开源版）**：解决单 JAR 多渠道数字员工与 LLM Wiki 知识协同；
- **MateCloud**：解决多租户 DDD 微服务与 L0/L1/L2 审批治理底座。

### 正在评估 OpenAI Skydive 或 Freefall，应该从哪个页面看起？

建议直接阅读 **[Skydive 与 Freefall 开源全栈替代方案](/guide/skydive-freefall-alternative)**，从 **MateDive** 纯 Rust 桌面执行体一路看到 **MateOne / MateClaw / MateCloud** 与 **太一智能体商业版**。

### 四个开源项目是否必须一起部署？

不必。四者均独立开源并遵循 Apache 2.0 协议，可单独上线任何一款；需要端云联动时，通过 **MCP（`mate --mcp`）**、OpenAI / Anthropic / Ollama 兼容协议与 ACP JSON-RPC 2.0 串联。

### 开源生态版和太一智能体商业版的核心边界在哪里？

开源生态版面向开发者与技术团队自由搭建与二次开发；**太一智能体商业版（[mate.vip](https://mate.vip)）** 面向央国企与集团级生产落地，额外提供企业本体中心、岗位化数字员工网络、太一工作桌面端、国产信创全栈认证适配、完全断网离线交付与原厂 SLA 服务。
