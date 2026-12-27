<template>
  <section class="fs-section">
    <div class="fs-head">
      <div class="fs-eyebrow">LIVE PRODUCT PREVIEW</div>
      <h2>真实运行界面与架构预览</h2>
      <p>内置 9 张 MateCloud 后台与微服务管理界面真实运行截图及系统架构全景图，点击任意页签快速了解核心能力；点击图片可全屏放大查看。</p>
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
          <a href="/guide/showcase" class="fs-btn alt">查看全部 10 张预览图</a>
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
    key: 'dashboard',
    tab: '全景工作台',
    badge: 'Vue 3 · Admin',
    title: '统一工作台与微服务健康概览',
    desc: '开箱即用的企业级管理工作台，聚合关键业务指标、集群服务健康状态与快捷入口，采用统一的 MateCloud 设计令牌与暗色/亮色主题。',
    caption: '全景工作台：系统概览、趋势图表与服务运行状态',
    src: '/screenshots/dashboard.png',
    docLink: '/guide/introduction',
    points: [
      '基于 pnpm monorepo + Vue 3.5 + Vite + Element Plus + TypeScript',
      '实时展示后端集群服务健康度与运行指标趋势',
      '内置暗色 / 亮色主题切换与国际化多语言支持',
      '与 mate-gateway (:9010) 统一鉴权与链路追踪无缝衔接',
    ],
  },
  {
    key: 'gray',
    tab: '微服务与灰度',
    badge: 'Spring Cloud 2026',
    title: '网关灰度发布与动态路由测试',
    desc: '通过 mate-gateway（WebFlux）实现基于请求头、权重与版本的灰度路由规则配置，支持在线路由测试与安全回滚。',
    caption: '灰度发布控制台：流量权重策略、路由规则测试与实例状态',
    src: '/screenshots/gray-release.png',
    docLink: '/architecture/overview',
    points: [
      '基于 Spring Cloud 2026 + Nacos 3 实现动态服务发现与路由',
      '支持按权重、Header 与租户维度的流量灰度切流',
      '集成限流、熔断与超时控制，保护核心业务服务',
      '可与智能体平台 L2 人工审批门禁联动执行受控变更',
    ],
  },
  {
    key: 'menus',
    tab: 'RBAC 菜单与权限',
    badge: 'Menu Manifest',
    title: '声明式菜单注册与树形权限治理',
    desc: '每个业务模块通过 classpath 下的 menu-manifest.yml 自动向系统服务注册菜单与权限点，避免手写 SQL 冲突并支持可视化调整。',
    caption: '菜单管理页面：树形菜单结构、权限标识与动态路由映射',
    src: '/screenshots/menus.png',
    docLink: '/guide/menu-config',
    points: [
      '支持目录 (M)、菜单 (C)、按钮权限 (F) 三级 RBAC 模型',
      '微服务启动时通过 Dubbo 自动同步声明式菜单清单',
      '支持动态路由加载与细粒度按钮权限指令控制',
      '变更后即时生效，与管理员和角色管理页面联动',
    ],
  },
  {
    key: 'roles',
    tab: '角色与数据权限',
    badge: 'Sa-Token 1.46',
    title: '角色授权与多维度数据权限隔离',
    desc: '基于 Sa-Token 1.46.0（Spring Boot 4）实现统一认证与权限校验，超管角色具备通配符兜底能力，普通角色严格遵循最小权限原则。',
    caption: '角色管理页面：菜单授权、数据权限范围与角色列表',
    src: '/screenshots/roles.png',
    docLink: '/starters/sa-token',
    points: [
      'Redis 集中存储会话与权限集合，支持集群横向扩展',
      '内置全部/本部门/本部门及以下/仅本人/自定义数据权限',
      'ROLE_ADMIN 自动享有通配权限，动态新增模块不触发 403',
      '支持登录审计与操作日志全链路可追溯',
    ],
  },
  {
    key: 'identity',
    tab: '企业身份接入',
    badge: 'SSO & 身份源',
    title: '企微 / 钉钉 / 飞书 / LDAP 统一身份源',
    desc: '内置多渠道企业身份接入配置界面，支持密码登录、短信验证码及主流企业协同平台 SSO 对接，满足中大型组织统一认证需求。',
    caption: '身份接入配置：企业微信、钉钉、飞书与 LDAP 认证源管理',
    src: '/screenshots/identity.png',
    docLink: '/guide/showcase',
    points: [
      '支持企业微信、钉钉、飞书与 LDAP 等多种身份提供方',
      '敏感凭证统一加密存储，界面脱敏展示',
      '与多租户隔离机制打通，支持租户级登录方式编排',
      '结合登录审计日志完整记录来源 IP、UA 与登录状态',
    ],
  },
  {
    key: 'architecture',
    tab: '系统架构全景',
    badge: 'mate-agent · DDD',
    title: '微服务底座与独立智能体平台架构',
    desc: '接入层 → 网关（:9010）→ 业务服务（auth / system / notice / agent）→ 即插即用 Starter 能力层 → 基础设施层，内置完整 DDD 四层与 CQRS 规范。',
    caption: 'MateCloud 架构全景图：网关、业务微服务、能力层与基础设施',
    src: '/screenshots/matecloud-architecture.png',
    docLink: '/agent/overview',
    points: [
      '新增独立智能体微服务 mate-agent（:9070），Domain 层零框架依赖',
      '内置 18 大主流大模型厂商预设与多协议真实 HTTP 调用引擎',
      '支持多轮对话、RAG 知识库、分层记忆、技能包与团队并行协作',
      '支持微服务集群与 mate-monolith 单体形态一键切换',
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
