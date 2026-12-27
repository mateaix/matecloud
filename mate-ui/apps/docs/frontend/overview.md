---
title: 前端总览（mate-ui）
description: MateCloud 前端 monorepo（Vue 3.5.48、Vite 8.4.6、Element Plus 2.13.7、TypeScript 6.0.2、Pinia 3.0.4、ECharts 6.1.0、vue-i18n 11.7.0、Axios 1.23.0），包含 admin 管理端、VitePress 2 文档站与 Rust / Tauri 2 桌面端演进规划。
keywords: mate-ui,Vue 3.5,Vite 8,Element Plus,TypeScript 6,ECharts 6,pnpm monorepo,VitePress 2,Tauri 2
tags:
  - 工程实践
  - Rust 桌面端
  - 技术选型
---

# 前端总览

> **一句话定义**：`mate-ui` 是 MateCloud 的 **pnpm workspace + Turbo 2.11** 前端 monorepo，管理端基于 `Vue 3.5.48 + Vite 8.4.6 + Element Plus 2.13.7 + TypeScript 6.0.2`，文档站基于 **VitePress 2.0.0-alpha.21**，桌面端规划采用 **Rust + Tauri 2**。

## 核心技术栈（对齐 `package.json`）

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| Vue | `^3.5.48` | Composition API + `<script setup>` |
| TypeScript | `^6.0.2` | 端到端类型安全 |
| Vite | `^8.4.6` | 极速构建与开发代理（`apps/mobile` 为 `^6.4.6`） |
| Element Plus | `^2.13.7` | 企业级 UI 组件库 |
| Pinia / Vue Router | `^3.0.4` / `4.6.4` | 状态管理与动态菜单路由 |
| vue-i18n / Axios | `^11.7.0` / `^1.23.0` | 国际化与 HTTP 请求客户端 |
| ECharts | `^6.1.0` | 仪表盘与趋势图表（按需懒加载分包） |
| KaTeX / markdown-it | `^0.18.11` / `^14.4.0` | 智能体对话 Markdown + 数学公式安全渲染 |
| VitePress | `2.0.0-alpha.21` | SEO / GEO 文档站（内置 `vite 8.4.6`） |
| pnpm + Turbo | `^2.11.17` | 多包依赖管理与增量构建编排 |

::: tip 依赖安全治理（Dependabot 164 / 165 已修复）
`mate-ui/pnpm-workspace.yaml` 统一通过 `overrides` 收敛传递依赖安全版本（如 `cross-spawn 7.1.2`、`proxy-addr 2.0.8`、`vite 6.4.6 / 8.4.6`、`ws 8.23.4`、`postcss 8.5.35`、`js-yaml 4.3.3` 等），同时保留 `minimatch@3.1.5` 兼容 `eslint@8`，避免强升破坏工具链。
:::

## 项目结构

```text
mate-ui/
├── apps/
│   ├── admin/            # 管理后台 SPA（dev :3000 / 容器 :8888）
│   ├── docs/             # VitePress SEO/GEO 文档站（dev :5175）
│   ├── desktop/          # 桌面端演进规划（Rust · Tauri 2，替代 Electron）
│   └── mobile/           # 移动端预留
├── packages/
│   ├── core/             # API 客户端、类型定义、Store
│   ├── hooks/            # 组合式函数（useTable, useForm, ...）
│   ├── ui/               # 共享 UI 组件（MateTable, MatePageCard, ...）
│   └── utils/            # 通用工具函数
└── tooling/              # 构建与校验工具配置
```

> 现成的 Rust 桌面端体验可直接使用同生态开源 **[MateOne](https://github.com/mateaix/mateone)**（Rust + Tauri v2 多 CLI 研发工作台）与 **[MateDive](https://github.com/mateaix/matedive)**（纯 Rust 桌面自主智能体），详见 [Mate 开源生态](/guide/ecosystem)。

## 快速开始与构建

```bash
cd mate-ui
pnpm install
pnpm dev                        # 管理端 → http://localhost:3000
pnpm --filter @matecloud/docs dev  # 文档站 → http://localhost:5175
pnpm build                      # 生产构建输出至 apps/admin/dist/
```

默认开发账号：`admin` / `admin123`。Vite 开发服务器默认将 `/api` 代理至网关 `http://127.0.0.1:9010`。
