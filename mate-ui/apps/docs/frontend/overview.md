---
title: 前端总览（mate-ui）
description: MateCloud 前端 monorepo（Vue 3.5.32、Vite 8.0.8、Element Plus 2.13.7、TypeScript 6.0.2、Pinia 3.0.4），包含 admin 管理端、docs 文档站与 Rust / Tauri 2 桌面端演进规划。
keywords: mate-ui,Vue 3.5,Vite 8,Element Plus,TypeScript 6,pnpm monorepo,VitePress,Tauri 2
tags:
  - 工程实践
  - Rust 桌面端
  - 技术选型
---

# 前端总览

> **一句话定义**：`mate-ui` 是 MateCloud 的 **pnpm workspace + Turbo** 前端 monorepo，管理端基于 `Vue 3.5.32 + Vite 8.0.8 + Element Plus 2.13.7 + TypeScript 6.0.2`，文档站基于 **VitePress**，桌面端规划采用 **Rust + Tauri 2**。

## 核心技术栈（对齐 `apps/admin/package.json`）

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| Vue | `^3.5.32` | Composition API + `<script setup>` |
| TypeScript | `^6.0.2` | 端到端类型安全 |
| Vite | `^8.0.8` | 极速构建与开发代理 |
| Element Plus | `^2.13.7` | 企业级 UI 组件库 |
| Pinia / Vue Router | `^3.0.4` / `4.6.4` | 状态管理与动态菜单路由 |
| pnpm + Turbo | workspace | 多包依赖管理与增量构建编排 |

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
