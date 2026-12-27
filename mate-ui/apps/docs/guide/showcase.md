---
title: 产品界面预览
description: MateCloud 15 张真实运行界面与架构图总览：覆盖智能体平台五大核心页面、微服务灰度发布、RBAC 菜单与角色权限、企业身份接入、数据字典、参数配置与审计日志。
image: /screenshots/agent-chat.png
---

# 产品界面预览

以下均为 MateCloud 本地完整栈（`mate-gateway :9010` + `mate-agent :9070` + Vue 3 管理端 `:8888`）采集的真实运行截图与系统架构全景图。点击任意卡片即可全屏放大并支持键盘左右键（`←` / `→`）与 `Esc` 切换浏览。

## 智能体平台（mate-agent · 5 张）

<ScreenGallery
  :columns="2"
  :items="[
    {
      src: '/screenshots/agent-chat.png',
      title: '对话与协作',
      tag: '/agent/chat',
      caption: '三栏工程工作台：实时模型切换器、专家/团队/项目筛选、Context Chips 与多轮对话输入框',
    },
    {
      src: '/screenshots/agent-models.png',
      title: '模型管理',
      tag: '/agent/models',
      caption: '默认模型池横幅、已加密存储供应商卡片（DeepSeek）与 18 大主流厂商品牌图标预设',
    },
    {
      src: '/screenshots/agent-experts.png',
      title: '专家与团队',
      tag: '/agent/experts',
      caption: '独立专家、Team-as-Agent 团队、MBTI 人格标签、HITL 策略、技能包与工具目录',
    },
    {
      src: '/screenshots/agent-runs.png',
      title: '任务与审批',
      tag: '/agent/tasks',
      caption: '任务运行记录、待审批变更、发布与观测、定时任务、项目空间与 Browser/Terminal AI+',
    },
    {
      src: '/screenshots/agent-governance.png',
      title: '知识与治理',
      tag: '/agent/governance',
      caption: 'SRE 告警自愈、边缘 Runner 隧道、知识库 RAG、配额审计、长期记忆与安全控制面',
    },
  ]"
/>

## 系统架构全景

<ScreenGallery
  :columns="1"
  :items="[
    {
      src: '/screenshots/matecloud-architecture.png',
      title: 'MateCloud 架构全景图',
      tag: 'Architecture',
      caption: '接入层 → mate-gateway (:9010) → 业务微服务（auth / system / notice / agent）→ Starter 能力层 → 基础设施',
    },
  ]"
/>

## 工作台与微服务治理

<ScreenGallery
  :columns="2"
  :items="[
    {
      src: '/screenshots/dashboard.png',
      title: '全景工作台',
      tag: 'Dashboard',
      caption: '关键业务指标概览、趋势图表与微服务健康状态',
    },
    {
      src: '/screenshots/gray-release.png',
      title: '微服务灰度发布',
      tag: 'Gateway',
      caption: '权重灰度切流、Header 路由规则配置与在线路由测试',
    },
    {
      src: '/screenshots/identity.png',
      title: '企业身份接入',
      tag: 'SSO',
      caption: '企业微信、钉钉、飞书、LDAP 统一认证源配置',
    },
    {
      src: '/screenshots/login-log.png',
      title: '登录审计日志',
      tag: 'Audit',
      caption: '完整记录登录账号、来源 IP、UA、状态与时间',
    },
  ]"
/>

## RBAC 权限与系统基础配置

<ScreenGallery
  :columns="3"
  :items="[
    {
      src: '/screenshots/menus.png',
      title: '菜单管理',
      tag: 'RBAC',
      caption: '声明式 menu-manifest.yml 注册与树形菜单维护',
    },
    {
      src: '/screenshots/roles.png',
      title: '角色管理',
      tag: 'RBAC',
      caption: '菜单权限授权与五档数据权限范围配置',
    },
    {
      src: '/screenshots/admins.png',
      title: '管理员管理',
      tag: 'Admin',
      caption: '后台账号维护与角色分配',
    },
    {
      src: '/screenshots/dict.png',
      title: '数据字典',
      tag: 'System',
      caption: '字典类型与枚举项统一管理',
    },
    {
      src: '/screenshots/config.png',
      title: '参数配置',
      tag: 'Config',
      caption: '系统动态键值参数管理',
    },
  ]"
/>
