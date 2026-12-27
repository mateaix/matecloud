# 前端项目结构

## apps/admin

管理后台主应用：

```
apps/admin/
├── src/
│   ├── views/            # 页面组件（按功能模块分目录）
│   │   ├── agent/        # 智能体平台（5 个主视图 + 18 个模块组件）
│   │   │   ├── AgentChatView.vue        # 对话与协作
│   │   │   ├── AgentModelsView.vue      # 模型管理
│   │   │   ├── AgentExpertsView.vue     # 专家与团队 / 技能工作台
│   │   │   ├── AgentRunsView.vue        # 任务与审批
│   │   │   ├── AgentGovernanceView.vue  # 知识与治理 / 记忆工作台
│   │   │   └── components/              # ModelPresetCatalog / ModelProviderDrawer / ModelHealthPanel / ModelPlaygroundPanel / AgentComposer / AgentMessageBubble / AgentSessionSidebar / ChatSkillDrawer / ChatMemoryDrawer / AgentDockPanel 等
│   │   ├── system/       # 系统管理（用户、角色、菜单、部门、字典）
│   │   ├── microservice/ # 微服务运维（灰度、限流、超时）
│   │   ├── monitor/      # 监控（日志、在线用户）
│   │   └── tenant/       # 租户管理
│   ├── router/           # 路由配置
│   ├── i18n/             # 国际化（zh-CN / en-US）
│   ├── layouts/          # 布局组件
│   └── App.vue           # 根组件
├── public/               # 静态资源
└── vite.config.ts        # Vite 配置
```

## packages/core

共享核心逻辑：

```
packages/core/
├── src/
│   ├── api/              # API 客户端（按服务分文件）
│   ├── types/            # TypeScript 类型定义
│   ├── stores/           # Pinia Store
│   └── constants/        # 常量
```

## apps/docs & 根目录配置

- **`apps/docs/`**：基于 **VitePress 2.0.0-alpha.21**（内置 `vite 8.4.6`）的 SEO/GEO 文档站，包含原生标签系统（`.vitepress/data/tags.data.ts` + `TagExplorer.vue`）与 `public/llms*.txt` 语料。
- **`pnpm-workspace.yaml`**：声明 monorepo 工作区与传递依赖安全 `overrides`（统一修复 Dependabot 告警并保留 `minimatch@3.1.5` 兼容 `eslint@8`）。

## packages/ui

共享 UI 组件与工具（完整清单见 [组件库](/frontend/components)）：

```
packages/ui/
├── src/
│   ├── Mate*/            # 通用业务组件（MateTable, MatePageCard, MateCatalogCard, MateBadge, MateDialog, ...）
│   ├── Ai*/              # 18 个智能体组件（AiModelPicker, AiModelCapabilityTags, AiActiveModelPool, AiSkillCard, AiMemoryCard, ...）
│   ├── base/             # CVA 基础原子组件（MateButton, MateTag, MateInput）
│   ├── markdown/         # 共享渲染内核 render.ts（markdown-it + KaTeX + highlight.js）
│   └── index.ts          # 统一导出
```

## packages/hooks

组合式函数：

```
packages/hooks/
├── src/
│   ├── useTable.ts       # 表格数据加载、分页、排序
│   ├── useForm.ts        # 表单校验、提交
│   ├── useDict.ts        # 字典数据加载
│   └── index.ts
```

## packages/utils

通用工具函数（格式化、校验、存储等）。
