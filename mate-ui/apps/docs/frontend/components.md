# 组件库

`@matecloud/ui` 提供一组共享 UI 组件，基于 Element Plus 封装。

## MateTable

通用数据表格，封装分页、排序、操作列。

```vue
<MateTable
  :columns="columns"
  :data="data"
  :loading="loading"
  row-key="id"
  :action-width="120"
  action-label="操作"
>
  <template #col-status="{ row }">
    <el-tag :type="row.status === 1 ? 'success' : 'info'">
      {{ row.status === 1 ? '启用' : '禁用' }}
    </el-tag>
  </template>
  <template #actions="{ row }">
    <el-button link type="primary" @click="edit(row)">编辑</el-button>
    <el-button link type="danger" @click="remove(row)">删除</el-button>
  </template>
</MateTable>
```

### Props

| 属性 | 类型 | 说明 |
|------|------|------|
| columns | `MateColumn[]` | 列定义 |
| data | `any[]` | 数据源 |
| loading | `boolean` | 加载状态 |
| row-key | `string` | 行唯一标识 |
| action-width | `number` | 操作列宽度 |
| action-label | `string` | 操作列标题 |

## MatePageCard

页面级卡片容器，提供标题、描述和操作区域。

```vue
<MatePageCard title="用户管理" description="管理系统用户和权限">
  <template #actions>
    <el-button type="primary" @click="add">新增</el-button>
  </template>
  <!-- 页面内容 -->
</MatePageCard>
```

## MateStatTile

统计数据卡片。

```vue
<MateStatTile label="注册用户" :value="1234" tone="success" />
```

### Props

| 属性 | 类型 | 说明 |
|------|------|------|
| label | `string` | 标签 |
| value | `string \| number` | 数值 |
| tone | `'info' \| 'success' \| 'warning' \| 'danger'` | 颜色语义 |

## 核心通用业务组件矩阵（`Mate*`）

除上述基础容器与表格外，`@matecloud/ui` 还统一导出了以下高频业务组件：

| 组件 / 工具 | 说明与关键避坑约定 |
| --- | --- |
| `MateBadge` | 统一语义状态徽章。**注意**：内部对 `status` 显式设置 `status: null` 默认值，规避 Vue 3 对含 `boolean` 联合类型可选 prop 的 `false` 强制转换 |
| `MateCatalogCard` | 厂商/模块目录卡片，底部操作栏支持自适应换行（`min-height: 44px; flex-wrap: wrap`），内置 `#body` 与 `#footer-left` / `#footer-right` 插槽 |
| `MateListView` / `MateSearchBar` / `MatePagination` | 标准列表页检索栏、视图容器与分页组件 |
| `MateDialog` / `MateDrawer` / `MateInlineConfirm` | 统一弹窗、抽屉与行内二次确认 |
| `MateImportExport` / `MateBatchBar` | Excel 批量导入导出与批量操作悬浮条 |
| `MateMediaViewer` / `MateDocViewer` / `MateUploadZone` | 多媒体预览、文档预览与拖拽上传区 |
| `MateMessage` / `MateMessageBox` | 可替代 `ElMessage` / `ElMessageBox` 的统一提示与确认框 |
| `renderMarkdown` | 共享渲染内核（`markdown-it 14.4.0 + KaTeX 0.18.11 + highlight.js`，默认 `html: false` 防 XSS，支持 `fast` 流式模式与 `\[..\]` / `\(..\)` 公式归一） |

## AI 智能体组件套件（23 个 `Ai*` 组件）

`@matecloud/ui` 导出了 23 个面向智能体工作台的可复用组件（含 6 个基础组件、12 个工作台组件与 5 个连接器/MCP 组件）：

### 连接器与 MCP 组件（5 个）

| 组件 | 核心职责 | 典型消费场景 |
| --- | --- | --- |
| `AiConnectorIcon` | 优先渲染第三方品牌 SVG/PNG 图标，缺省回退品牌配色首字母徽标 | 连接器市场、实例卡、对话抽屉 |
| `AiConnectorCatalogCard` | 连接器市场卡片（协议/认证/快捷授权徽标、已接入数量） | `ConnectorWorkbenchPanel` |
| `AiConnectorInstanceCard` | 已接入实例卡片（健康点、熔断倒计时、可见性、默认挂载与启用开关） | `ConnectorWorkbenchPanel` |
| `AiConnectorToolList` | MCP 工具目录、风险等级、`allowedTools` **白名单开关**、JSON Schema 预览与**在线试运行器** | MCP 检查器抽屉、对话连接器抽屉 |
| `AiConnectorHealthBar` | 集群健康统计（健康/熔断数、累计调用、最高 P95、一键重置熔断） | `ConnectorWorkbenchPanel` |

### 新增工作台组件（12 个）

| 组件 | 核心职责 | 典型消费场景 |
| --- | --- | --- |
| `AiModelCapabilityTags` | 展示推理 / 视觉 / 工具调用 / 向量 / 重排能力标签 | 模型管理、模型选择器 |
| `AiModelPicker` | 带厂商品牌图标与能力标签的模型下拉选择器 | 对话顶栏、Playground、专家绑定 |
| `AiModelListEditor` | 动态增删编辑供应商模型清单与能力属性 | 模型供应商配置抽屉 |
| `AiActiveModelPool` | 活跃对话模型池总览与星标一键切换默认模型 | `/agent/models` |
| `AiAgentSelector` | 支持搜索与团队/专家区分的智能体选择器 | 对话工作台、调度入口 |
| `AiRiskBadge` | 统一 L0 / L1 / L2 风险等级语义徽章 | 工具目录、审批卡片 |
| `AiSlashMentionMenu` | `/` 斜杠指令与 `@` 专家提及键盘导航菜单 | `AgentComposer` |
| `AiMemoryStrip` | 本轮召回记忆摘要条与来源跳转 | `AgentMessageBubble` |
| `AiMemoryCard` | 记忆条目展示、置顶、编辑与删除卡片 | 治理页记忆工作台、记忆抽屉 |
| `AiSkillCard` | 技能包信息、启停开关、绑定与编辑卡片 | 专家页技能工作台、技能抽屉 |
| `AiGeneratingIndicator` | 流式生成中的动态状态指示器 | 对话消息流 |
| `AiMessageActions` | 复制、重试、原地编辑重发、存入记忆操作条 | `AgentMessageBubble` |

### 基础 AI 组件（6 个）

`AiAgentBadge`、`AiStatusDot`、`AiChatMessage`、`AiSessionItem`、`AiProviderCard`、`AiToolCallChip`。

## 语义 Token 与暗黑模式规范

样式开发必须统一引用 `apps/admin/src/styles/tokens.css` 中定义的真实变量，**禁止引用未定义变量（如 `--mc-surface` / `--mc-surface-muted`）**：

- **背景与边框**：`--mc-bg-elevated`、`--mc-bg-soft`、`--mc-border`、`--mc-logo-plate`
- **品牌与状态色**：`--mc-primary`、`--mc-primary-light-5`、`--mc-success-soft` / `--mc-success-strong`、`--mc-warning-soft` / `--mc-warning-strong`、`--mc-danger-soft` / `--mc-danger-strong`
- **scoped 暗黑适配**：Vue `<style scoped>` 中统一使用 `:global(html.dark) ...` 选择器覆盖暗黑模式样式。
