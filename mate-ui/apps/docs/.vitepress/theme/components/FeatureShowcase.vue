<template>
  <section class="fs-section">
    <div class="fs-head">
      <div class="fs-eyebrow">LIVE PRODUCT PREVIEW</div>
      <h2>真实运行界面预览</h2>
      <p>以下截图全部采集自本地运行的 MateCloud 完整栈（网关 :9010 + 智能体服务 :9070 + Vue 3 管理端 :8888），点击任意页签快速了解核心能力；点击图片可全屏放大查看。</p>
    </div>

    <div class="fs-tabs" role="tablist">
      <button
        v-for="(item, idx) in SHOWCASE"
        :key="item.key"
        type="button"
        role="tab"
        class="fs-tab"
        :class="{ active: activeIdx === idx }"
        :aria-selected="activeIdx === idx"
        @click="activeIdx = idx"
      >
        {{ item.tab }}
      </button>
    </div>

    <div class="fs-panel">
      <div class="fs-copy">
        <span class="fs-badge">{{ current.badge }}</span>
        <h3>{{ current.title }}</h3>
        <p class="fs-desc">{{ current.desc }}</p>
        <ul class="fs-points">
          <li v-for="pt in current.points" :key="pt">{{ pt }}</li>
        </ul>
        <div class="fs-actions">
          <a :href="current.docLink" class="fs-btn primary">阅读该模块文档 →</a>
          <a href="/guide/showcase" class="fs-btn alt">查看全部 15 张预览图</a>
        </div>
      </div>

      <div class="fs-preview">
        <ScreenGallery
          :columns="1"
          :items="[{ src: current.src, title: current.title, caption: current.caption, tag: current.badge }]"
        />
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import ScreenGallery from './ScreenGallery.vue'

interface ShowcaseItem {
  key: string
  tab: string
  badge: string
  title: string
  desc: string
  caption: string
  src: string
  docLink: string
  points: string[]
}

const SHOWCASE: ShowcaseItem[] = [
  {
    key: 'chat',
    tab: '对话与协作',
    badge: 'mate-agent · :9070',
    title: '多轮真实大模型对话与团队协作工作台',
    desc: '开箱即用的三栏工程工作台：左侧支持专家/团队/项目与会话搜索，中间直连多协议大模型并支持深度思考折叠，右侧 Dock 汇总产物、Diff、终端与上下文轨迹。',
    caption: '对话与协作工作台：实时模型切换器、Context Chips、快捷指令与 4 张场景欢迎卡片',
    src: '/screenshots/agent-chat.png',
    docLink: '/agent/chat',
    points: [
      '实时挂载知识库 RAG、分层记忆、技能包、连接器与 SHA-256 附件',
      '支持 /plan、/remember、/ops、/status 快捷指令与 @成员 点名',
      '已完成会话可直接继续多轮追问，支持复制、重试与一键存入记忆',
      '团队模式并发调度多位专家，结合只读工具输出汇总结论',
    ],
  },
  {
    key: 'models',
    tab: '模型管理',
    badge: '19 大厂商预设',
    title: '多协议模型供应商管理与实时 Playground',
    desc: '内置 OpenAI、Anthropic、DeepSeek、通义千问、智谱 GLM、MiniMax、月之暗面、Gemini、火山引擎、腾讯混元、讯飞星火、Groq、魔搭、硅基流动、OpenRouter、AI/ML API 与本地 Ollama。',
    caption: '模型管理页面：默认模型池横幅（DeepSeek deepseek-flash）、密钥加密与 18 大主流厂商预设',
    src: '/screenshots/agent-models.png',
    docLink: '/agent/models',
    points: [
      '统一支持 OpenAI 兼容、Anthropic Messages 原生与 Ollama 本地协议',
      'API Key 通过 AES-256-GCM 加密落库，界面脱敏展示且编辑留空不覆盖',
      '一键连通探测、远端模型拉取（/models 与 /api/tags）及实时计费测试',
      '内置 SSRF 防护拦截云元数据地址，支持本地 Ollama 内网 HTTP',
    ],
  },
  {
    key: 'experts',
    tab: '专家与团队',
    badge: 'Team-as-Agent',
    title: '专家角色、MBTI 人格与扩展生态',
    desc: '集中管理独立专家、团队主持人（Team-as-Agent）、专家市场克隆、技能包、连接器、插件市场、ACP 外委运行时及 L0/L1/L2 工具目录。',
    caption: '专家与团队管理：SRE / DDD / 测试 / 发布 / 评审五大内置专家与 MBTI/风险分级标识',
    src: '/screenshots/agent-experts.png',
    docLink: '/agent/experts',
    points: [
      '支持为每个专家独立绑定默认大模型与 MBTI 16 型人格风格模板',
      '团队主持人强制禁止直接执行危险工具，仅负责规划与成员调度',
      '一键克隆专家市场模板，快速挂载技能包与外部连接器',
      '工具目录按 L0/L1/L2 标注风险等级与回滚预案要求',
    ],
  },
  {
    key: 'runs',
    tab: '任务与审批',
    badge: 'HITL 门禁',
    title: '自主任务执行追踪与人工审批门禁',
    desc: '所有规划审批与高风险变更（灰度切流、限流、超时覆盖）均受 HITL 策略约束，可追踪每步耗时、Token 消耗、发布观测与技能提炼。',
    caption: '任务与审批页面：运行记录、待审批变更、发布与观测、定时任务、项目空间与 Browser/Terminal AI+',
    src: '/screenshots/agent-runs.png',
    docLink: '/agent/governance',
    points: [
      '支持 AUTO / PLAN_FIRST / STRICT 三档人工审批策略',
      'L2 高风险变更强制附带回滚预案，严禁绕过审批永久放行',
      '支持飞书、企微、钉钉签名回调卡片远程审批',
      '实时 SSE 推送任务状态流转与成员协作进展',
    ],
  },
  {
    key: 'governance',
    tab: '知识与治理',
    badge: 'RAG · DLP · 成本',
    title: 'SRE 告警自愈、知识库与安全审计',
    desc: '统一治理 SRE 告警自愈、边缘 Runner 反向 WS 隧道、知识库 RAG、配额审计、长期记忆、托管协议及 DLP 敏感信息脱敏。',
    caption: '知识与治理中心：SRE 告警自愈、边缘隧道、知识库 RAG、配额审计与安全控制面',
    src: '/screenshots/agent-governance.png',
    docLink: '/agent/governance',
    points: [
      '知识文档与三层记忆（EPISODIC / SEMANTIC / PROCEDURAL）按租户隔离',
      'Token 成本账本自动记账，支持按日/月限额治理与 CSV 导出防注入',
      '内置 DLP 脱敏器与安全态势检查，敏感凭证落库前自动遮蔽',
      '支持对话式控制面与 IM 七通道入站网关统一纳管',
    ],
  },
  {
    key: 'gray',
    tab: '微服务与灰度',
    badge: 'Spring Cloud 2026',
    title: '网关灰度发布与动态路由测试',
    desc: '除智能体平台外，内置完整的网关灰度路由、动态限流熔断、企微/钉钉/飞书/LDAP 身份接入、RBAC 菜单权限、数据字典与操作审计。',
    caption: '微服务灰度发布控制台：流量权重策略、路由规则测试与实例状态',
    src: '/screenshots/gray-release.png',
    docLink: '/architecture/overview',
    points: [
      'mate-gateway 基于 WebFlux 提供统一鉴权、灰度路由与 Trace 透传',
      '支持多租户行级 / Schema / 独立数据源三种隔离模式',
      '基于 Sa-Token 1.46.0 实现密码、短信与企业身份登录',
      'Flyway 自动迁移表结构与菜单清单，微服务/单体双形态一键切换',
    ],
  },
]

const activeIdx = ref(0)
const current = computed(() => SHOWCASE[activeIdx.value])
</script>

<style scoped>
.fs-section {
  max-width: 1152px;
  margin: 56px auto 24px;
  padding: 0 24px;
}

.fs-head {
  text-align: center;
  max-width: 720px;
  margin: 0 auto 24px;
}

.fs-eyebrow {
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.12em;
  color: var(--vp-c-brand-1);
  margin-bottom: 8px;
}

.fs-head h2 {
  margin: 0 0 10px;
  font-size: 28px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--vp-c-text-1);
  border-top: none;
  padding-top: 0;
}

.fs-head p {
  margin: 0;
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--vp-c-text-2);
}

.fs-tabs {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-bottom: 22px;
}

.fs-tab {
  padding: 8px 16px;
  border-radius: 999px;
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-elv);
  color: var(--vp-c-text-2);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.18s ease;
}

.fs-tab:hover {
  border-color: var(--vp-c-brand-1);
  color: var(--vp-c-brand-1);
}

.fs-tab.active {
  background: var(--vp-c-brand-1);
  border-color: var(--vp-c-brand-1);
  color: #fff;
  box-shadow: var(--vp-shadow-2);
}

.fs-panel {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.35fr);
  gap: 28px;
  align-items: center;
  padding: 28px;
  border-radius: 16px;
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-alt);
  box-shadow: var(--vp-shadow-1);
}

@media (max-width: 960px) {
  .fs-panel {
    grid-template-columns: 1fr;
    padding: 20px;
  }
}

.fs-badge {
  display: inline-block;
  font-size: 11.5px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--vp-c-brand-soft);
  color: var(--vp-c-brand-1);
  margin-bottom: 12px;
}

.fs-copy h3 {
  margin: 0 0 10px;
  font-size: 22px;
  line-height: 1.35;
  color: var(--vp-c-text-1);
}

.fs-desc {
  margin: 0 0 14px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--vp-c-text-2);
}

.fs-points {
  margin: 0 0 20px;
  padding-left: 18px;
  color: var(--vp-c-text-1);
  font-size: 13.5px;
  line-height: 1.85;
}

.fs-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.fs-btn {
  display: inline-flex;
  align-items: center;
  padding: 8px 16px;
  border-radius: 8px;
  font-size: 13.5px;
  font-weight: 600;
  text-decoration: none;
  transition: all 0.16s ease;
}

.fs-btn.primary {
  background: var(--vp-c-brand-1);
  color: #fff;
}

.fs-btn.primary:hover {
  background: var(--vp-button-brand-hover-bg);
}

.fs-btn.alt {
  border: 1px solid var(--vp-c-border);
  background: var(--vp-c-bg-elv);
  color: var(--vp-c-text-1);
}

.fs-btn.alt:hover {
  border-color: var(--vp-c-brand-1);
  color: var(--vp-c-brand-1);
}

.fs-preview :deep(.sg-wrap) {
  margin: 0;
}
</style>
