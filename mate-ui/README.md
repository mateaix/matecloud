# mate-ui

> MateCloud `v5.1.8` 前端 Monorepo — 基于 **pnpm workspace + Turbo 2.11** 编排，覆盖管理后台（`@matecloud/admin`）、SEO/GEO 文档站（`@matecloud/docs`）、桌面端演进（`@matecloud/desktop`）与移动端（`@matecloud/mobile`）。

## 核心技术栈

| 依赖 | 版本 | 说明 |
| --- | --- | --- |
| **Vue** | `^3.5.48` | Composition API + `<script setup>` |
| **Vite** | `^8.4.6` | 构建与开发代理（`apps/mobile` 为 `^6.4.6`） |
| **Element Plus** | `^2.13.7` | 企业级 UI 组件库 + 自动按需引入 |
| **TypeScript** | `^6.0.2` | 端到端类型安全 |
| **Pinia / Vue Router** | `^3.0.4` / `4.6.4` | 状态管理与动态菜单路由 |
| **vue-i18n / Axios** | `^11.7.0` / `^1.23.0` | 国际化与 HTTP 客户端 |
| **ECharts** | `^6.1.0` | 仪表盘趋势图表（按需懒加载分包） |
| **KaTeX / markdown-it** | `^0.18.11` / `^14.4.0` | 智能体对话 Markdown + 数学公式安全渲染 |
| **VitePress** | `2.0.0-alpha.21` | SEO/GEO 文档站（内置 `vite 8.4.6`） |
| **Turbo** | `^2.11.17` | Monorepo 增量构建编排 |

依赖安全版本统一通过 [pnpm-workspace.yaml](pnpm-workspace.yaml) 中的 `overrides` 治理（已修复 GitHub Dependabot 164/165 告警，保留 `minimatch@3.1.5` 兼容 `eslint@8`）。

## 目录结构

```text
mate-ui/
├── apps/
│   ├── admin/          # 管理后台 SPA（dev :3000 / 容器 :8888）
│   ├── docs/           # VitePress 2 SEO/GEO 文档站（dev :5175）
│   ├── desktop/        # 桌面端（Rust / Tauri 2 演进规划）
│   └── mobile/         # 移动端预留
├── packages/
│   ├── core/           # Axios 客户端、类型定义、Pinia Store
│   ├── hooks/          # 组合式函数（useTable, useForm, useDict 等）
│   ├── ui/             # 共享组件库（Mate* 通用组件 + 18 个 Ai* 智能体组件 + renderMarkdown）
│   └── utils/          # 通用工具函数
├── tooling/            # eslint-config / tsconfig 共享配置
├── pnpm-workspace.yaml # 工作区与安全 overrides
└── turbo.json          # Turbo 任务编排
```

## 快速开始

```bash
# 1. 安装依赖
cd mate-ui
pnpm install

# 2. 启动管理端（确保后端网关 :9010 及相关服务已启动）
pnpm dev              # → http://localhost:3000

# 3. 启动文档站
pnpm dev:docs         # → http://localhost:5175

# 4. 生产构建与类型检查
pnpm --filter @matecloud/admin build
pnpm --filter @matecloud/docs build
```

默认开发账号：`admin` / `admin123`（Vite 默认将 `/api` 代理至 `http://127.0.0.1:9010`）。

## API 约定

所有接口返回统一封装 `Result<T>`：

```json
{
  "code": "200",
  "msg": "Operation successful",
  "success": true,
  "data": { ... },
  "traceId": "..."
}
```

- 响应拦截器检测 `data.success === false` 时弹出错误提示并 reject。
- HTTP `401` 时清除本地 token 并跳转 `/login`。
- 详见 [前端总览](apps/docs/frontend/overview.md) 与 [组件库文档](apps/docs/frontend/components.md)。
