---
title: 产品界面预览
description: MateCloud 真实运行界面截图总览：涵盖工作台、微服务灰度发布、RBAC 菜单与角色权限、企业身份接入、数据字典、参数配置、审计日志及系统架构全景。
image: /screenshots/dashboard.png
---

# 产品界面预览

以下均为 MateCloud 真实运行截图与系统架构全景图，点击任意卡片即可全屏放大并支持键盘左右键（`←` / `→`）与 `Esc` 切换浏览。

::: tip 关于智能体平台实时截图
智能体平台（`mate-agent :9070`）五大页面（`/agent/chat`、`/agent/models`、`/agent/experts`、`/agent/tasks`、`/agent/governance`）已完成开发与本地容器部署；由于管理端登录页启用了滑块安全校验，自动截图脚本不绕过验证码，后续手动补充后将同步展示在此处。你可以先阅读 [智能体平台总览](/agent/overview) 了解完整架构与操作路径。
:::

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
