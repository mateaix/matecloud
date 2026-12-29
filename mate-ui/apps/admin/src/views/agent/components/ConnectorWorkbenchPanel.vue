<template>
  <div class="cwp-root">
    <AiConnectorHealthBar :entries="healthEntries" @reset="handleResetHealth" />

    <div class="cwp-toolbar">
      <el-radio-group v-model="subView" size="small" @change="onSubViewChange">
        <el-radio-button value="instances">已接入实例 ({{ instances.length }})</el-radio-button>
        <el-radio-button value="catalog">连接器市场 ({{ catalog.length }})</el-radio-button>
        <el-radio-button value="custom">自定义 MCP ({{ customMcps.length }})</el-radio-button>
        <el-radio-button value="audit">调用审计</el-radio-button>
      </el-radio-group>

      <div class="cwp-toolbar-right">
        <el-input v-model="searchQuery" clearable size="small" placeholder="搜索连接器、能力或标签..." style="width: 230px" />
        <el-button size="small" :loading="refreshing" @click="loadAll">刷新</el-button>
        <el-button size="small" type="primary" @click="openNewCustomMcp">
          + 自定义 MCP
        </el-button>
      </div>
    </div>

    <!-- Category Pills for catalog view -->
    <div v-if="subView === 'catalog'" class="cwp-pills">
      <button
        type="button"
        class="cwp-pill"
        :class="{ active: selectedCategory === 'all' }"
        @click="selectedCategory = 'all'"
      >
        全部 ({{ catalog.length }})
      </button>
      <button
        v-for="cat in categories"
        :key="cat.code"
        type="button"
        class="cwp-pill"
        :class="{ active: selectedCategory === cat.code }"
        @click="selectedCategory = cat.code"
      >
        {{ cat.nameZh }} ({{ cat.count }})
      </button>
    </div>

    <!-- Instances Grid -->
    <template v-if="subView === 'instances'">
      <div v-if="filteredInstances.length" class="cwp-grid">
        <AiConnectorInstanceCard
          v-for="inst in filteredInstances"
          :key="inst.id"
          :instance="inst"
          :health="healthById[inst.id] || null"
          :probing="probingId === inst.id"
          :resolve-icon="getConnectorIcon"
          :resolve-color="getConnectorColor"
          @toggle-enabled="onToggleEnabled"
          @toggle-default-open="onToggleDefaultOpen"
          @probe="onProbe"
          @tools="openToolsDrawer"
          @oauth="onEditInstance"
          @edit="onEditInstance"
          @delete="onDelete"
        />
      </div>
      <div v-else class="cwp-empty">
        <p>暂未接入任何连接器，可前往「连接器市场」一键接入 40+ 企业/SaaS 工具，或添加自定义 MCP 服务。</p>
        <div class="cwp-empty-actions">
          <el-button type="primary" size="small" @click="subView = 'catalog'">浏览连接器市场</el-button>
          <el-button size="small" @click="openNewCustomMcp">新建自定义 MCP</el-button>
        </div>
      </div>
    </template>

    <!-- Catalog Grid -->
    <div v-else-if="subView === 'catalog'" class="cwp-grid">
      <AiConnectorCatalogCard
        v-for="entry in filteredCatalog"
        :key="entry.kind"
        :entry="entry"
        :connected-count="countByKind(entry.kind)"
        :category-label="getConnectorCategoryLabel(entry.category)"
        :resolve-icon="getConnectorIcon"
        :resolve-color="getConnectorColor"
        @configure="onConfigureCatalog"
      />
    </div>

    <!-- Custom MCP Grid -->
    <template v-else-if="subView === 'custom'">
      <div v-if="filteredCustomMcps.length" class="cwp-grid">
        <AiConnectorInstanceCard
          v-for="inst in filteredCustomMcps"
          :key="inst.id"
          :instance="inst"
          :health="healthById[inst.id] || null"
          :probing="probingId === inst.id"
          :resolve-icon="getConnectorIcon"
          :resolve-color="getConnectorColor"
          @toggle-enabled="onToggleEnabled"
          @toggle-default-open="onToggleDefaultOpen"
          @probe="onProbe"
          @tools="openToolsDrawer"
          @edit="onEditCustomMcp"
          @delete="onDelete"
        />
      </div>
      <div v-else class="cwp-empty">
        <p>支持通过 Streamable HTTP、SSE 或受白名单保护的 STDIO 协议接入任意自定义 MCP 服务，也支持导入标准 <code>mcpServers</code> JSON。</p>
        <el-button type="primary" size="small" @click="openNewCustomMcp">+ 新建自定义 MCP</el-button>
      </div>
    </template>

    <!-- Connector Audit Logs -->
    <div v-else class="cwp-audit-wrap">
      <div class="cwp-audit-bar">
        <span class="cwp-audit-hint">最近 50 条连接器 / MCP 调用与安全审计记录（载荷已 DLP 脱敏）</span>
        <el-button size="small" :loading="auditLoading" @click="loadAuditLogs">刷新审计</el-button>
      </div>
      <el-table v-loading="auditLoading" :data="filteredAuditLogs" size="small" border style="width: 100%">
        <el-table-column prop="createdAt" label="时间" width="168">
          <template #default="{ row }">
            <span class="cwp-mono">{{ formatTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="eventType" label="事件" width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <code class="cwp-mono">{{ row.eventType }}</code>
          </template>
        </el-table-column>
        <el-table-column prop="resourceId" label="连接器 / 资源" width="170" show-overflow-tooltip />
        <el-table-column prop="severity" label="级别" width="90">
          <template #default="{ row }">
            <span class="cwp-sev" :class="`is-${String(row.severity || 'INFO').toLowerCase()}`">
              {{ row.severity || 'INFO' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="dlpHits" label="DLP 命中" width="84" align="center">
          <template #default="{ row }">
            <span>{{ row.dlpHits ?? 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="redactedPayload" label="脱敏载荷" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="cwp-mono">{{ row.redactedPayload || '-' }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- Config & Custom MCP Drawers -->
    <ConnectorConfigDrawer
      v-model="configDrawerOpen"
      :catalog-entry="activeCatalogEntry"
      :editing="editingInstance"
      @saved="loadAll"
    />

    <CustomMcpDrawer
      v-model="customDrawerOpen"
      :editing="editingCustom"
      @saved="loadAll"
    />

    <!-- Live MCP Inspector Drawer (Tools / Resources / Prompts) -->
    <MateDrawer
      v-model="toolsDrawerOpen"
      :title="`MCP 检查器 · ${toolsTarget?.displayName || toolsTarget?.name || ''}`"
      size="620px"
    >
      <el-tabs v-model="inspectorTab" class="cwp-inspector-tabs" @tab-change="onInspectorTabChange">
        <el-tab-pane :label="`工具 (${discoveredTools.length})`" name="tools">
          <div class="cwp-allow-bar">
            <span>{{ allowSummaryText }}</span>
            <el-button
              v-if="toolsTarget?.allowedTools?.length"
              size="small"
              link
              type="primary"
              :loading="allowSaving"
              @click="resetAllowedTools"
            >
              恢复放行全部
            </el-button>
          </div>
          <AiConnectorToolList
            :tools="discoveredTools"
            :loading="toolsLoading"
            allow-invoke
            show-refresh
            allow-filter-toggle
            :allowed-tools="toolsTarget?.allowedTools || []"
            :invoke-handler="invokeTargetTool"
            @refresh="loadTargetTools(true)"
            @toggle-allowed="onToggleAllowedTool"
          />
        </el-tab-pane>

        <el-tab-pane :label="`资源 (${discoveredResources.length})`" name="resources">
          <div class="cwp-insp-bar">
            <span class="cwp-audit-hint">读取远程 MCP <code>resources</code>，服务端自动限制 64KB 并执行 DLP 脱敏</span>
            <el-button size="small" :loading="resourcesLoading" @click="loadTargetResources">拉取资源清单</el-button>
          </div>
          <div v-if="!discoveredResources.length" class="cwp-insp-empty">
            {{ resourcesLoading ? '正在探测 MCP 资源...' : '暂无资源或该连接器未暴露 Resources 能力。' }}
          </div>
          <div v-else class="cwp-insp-list">
            <div v-for="res in discoveredResources" :key="res.uri" class="cwp-insp-card">
              <div class="cwp-insp-head">
                <div class="cwp-insp-meta">
                  <strong>{{ res.name || res.uri }}</strong>
                  <code class="cwp-mono cwp-uri">{{ res.uri }}</code>
                  <span v-if="res.mimeType" class="cwp-mime">{{ res.mimeType }}</span>
                </div>
                <el-button
                  size="small"
                  type="primary"
                  plain
                  :loading="readingUri === res.uri"
                  @click="onReadResource(res.uri)"
                >
                  读取内容
                </el-button>
              </div>
              <p v-if="res.description" class="cwp-insp-desc">{{ res.description }}</p>
              <div v-if="resourceContents[res.uri]" class="cwp-insp-result">
                <div class="cwp-insp-result-meta">
                  <span>{{ resourceContents[res.uri].mimeType || 'text/plain' }}</span>
                  <span v-if="resourceContents[res.uri].redacted" class="cwp-redacted-tag">已 DLP 脱敏</span>
                </div>
                <pre class="cwp-pre">{{ resourceContents[res.uri].text }}</pre>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`提示词 (${discoveredPrompts.length})`" name="prompts">
          <div class="cwp-insp-bar">
            <span class="cwp-audit-hint">拉取并渲染远程 MCP <code>prompts</code> 模板</span>
            <el-button size="small" :loading="promptsLoading" @click="loadTargetPrompts">拉取提示词</el-button>
          </div>
          <div v-if="!discoveredPrompts.length" class="cwp-insp-empty">
            {{ promptsLoading ? '正在探测 MCP 提示词模板...' : '暂无模板或该连接器未暴露 Prompts 能力。' }}
          </div>
          <div v-else class="cwp-insp-list">
            <div v-for="prompt in discoveredPrompts" :key="prompt.name" class="cwp-insp-card">
              <div class="cwp-insp-head">
                <div class="cwp-insp-meta">
                  <code class="cwp-mono"><strong>{{ prompt.name }}</strong></code>
                  <span v-for="arg in prompt.argumentNames || []" :key="arg" class="cwp-mime">{{ arg }}</span>
                </div>
                <el-button
                  size="small"
                  type="primary"
                  plain
                  :loading="renderingPrompt === prompt.name"
                  @click="onRenderPrompt(prompt.name)"
                >
                  渲染预览
                </el-button>
              </div>
              <p v-if="prompt.description" class="cwp-insp-desc">{{ prompt.description }}</p>
              <el-input
                v-model="promptArgDrafts[prompt.name]"
                type="textarea"
                :rows="2"
                placeholder='可选 JSON 参数，例如 {"topic": "k8s"}'
                class="cwp-prompt-input"
              />
              <div v-if="promptResults[prompt.name]" class="cwp-insp-result">
                <div class="cwp-insp-result-meta">
                  <span>{{ promptResults[prompt.name].description || '渲染结果' }}</span>
                  <span v-if="promptResults[prompt.name].redacted" class="cwp-redacted-tag">已 DLP 脱敏</span>
                </div>
                <pre class="cwp-pre">{{ promptResults[prompt.name].content }}</pre>
              </div>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </MateDrawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  AiConnectorCatalogCard,
  AiConnectorHealthBar,
  AiConnectorInstanceCard,
  AiConnectorToolList,
  MateDrawer,
  MateMessage,
  type AiConnectorCatalogItem,
  type AiConnectorInstanceItem,
  type AiConnectorToolRunResult,
} from '@matecloud/ui'
import {
  agentApi,
  type ConnectorAuditLogItem,
  type ConnectorCatalogEntry,
  type ConnectorCategorySummary,
  type ConnectorHealthEntry,
  type ConnectorInstanceView,
  type ConnectorPromptDescriptor,
  type ConnectorPromptResult,
  type ConnectorResourceContent,
  type ConnectorResourceDescriptor,
  type ConnectorToolDescriptor,
} from '@matecloud/core'
import {
  getConnectorCategoryLabel,
  getConnectorColor,
  getConnectorIcon,
} from '@/utils/connectorIcons'
import ConnectorConfigDrawer from './ConnectorConfigDrawer.vue'
import CustomMcpDrawer from './CustomMcpDrawer.vue'

const subView = ref<'instances' | 'catalog' | 'custom' | 'audit'>('catalog')
const searchQuery = ref('')
const selectedCategory = ref('all')
const refreshing = ref(false)
const probingId = ref('')

const catalog = ref<ConnectorCatalogEntry[]>([])
const categories = ref<ConnectorCategorySummary[]>([])
const instances = ref<ConnectorInstanceView[]>([])
const healthEntries = ref<ConnectorHealthEntry[]>([])
const auditLogs = ref<ConnectorAuditLogItem[]>([])
const auditLoading = ref(false)

const configDrawerOpen = ref(false)
const activeCatalogEntry = ref<ConnectorCatalogEntry | null>(null)
const editingInstance = ref<ConnectorInstanceView | null>(null)

const customDrawerOpen = ref(false)
const editingCustom = ref<ConnectorInstanceView | null>(null)

const toolsDrawerOpen = ref(false)
const toolsTarget = ref<ConnectorInstanceView | null>(null)
const inspectorTab = ref<'tools' | 'resources' | 'prompts'>('tools')
const toolsLoading = ref(false)
const allowSaving = ref(false)
const discoveredTools = ref<ConnectorToolDescriptor[]>([])

const resourcesLoading = ref(false)
const readingUri = ref('')
const discoveredResources = ref<ConnectorResourceDescriptor[]>([])
const resourceContents = reactive<Record<string, ConnectorResourceContent>>({})

const promptsLoading = ref(false)
const renderingPrompt = ref('')
const discoveredPrompts = ref<ConnectorPromptDescriptor[]>([])
const promptArgDrafts = reactive<Record<string, string>>({})
const promptResults = reactive<Record<string, ConnectorPromptResult>>({})

const healthById = computed<Record<string, ConnectorHealthEntry>>(() => {
  const map: Record<string, ConnectorHealthEntry> = {}
  for (const h of healthEntries.value) map[h.connectorId] = h
  return map
})

const customMcps = computed(() => instances.value.filter((i) => i.kind === 'custom-mcp'))

const filteredCatalog = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  return catalog.value.filter((c) => {
    if (selectedCategory.value !== 'all' && c.category !== selectedCategory.value) return false
    if (!q) return true
    return (
      c.kind.toLowerCase().includes(q)
      || c.name.toLowerCase().includes(q)
      || c.nameZh.toLowerCase().includes(q)
      || c.description.toLowerCase().includes(q)
      || (c.tags || []).some((t) => t.toLowerCase().includes(q))
    )
  })
})

const filteredInstances = computed(() => filterInstanceList(instances.value))
const filteredCustomMcps = computed(() => filterInstanceList(customMcps.value))

const filteredAuditLogs = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return auditLogs.value
  return auditLogs.value.filter(
    (log) =>
      (log.eventType || '').toLowerCase().includes(q)
      || (log.resourceId || '').toLowerCase().includes(q)
      || (log.severity || '').toLowerCase().includes(q)
      || (log.redactedPayload || '').toLowerCase().includes(q),
  )
})

const allowSummaryText = computed(() => {
  const total = discoveredTools.value.length
  const allowed = toolsTarget.value?.allowedTools || []
  if (!allowed.length) {
    return total ? `白名单未限制：当前默认放行全部 ${total} 个工具` : '白名单未限制：默认放行全部工具'
  }
  const activeCount = total
    ? discoveredTools.value.filter((t) => allowed.includes(t.name)).length
    : allowed.length
  return `白名单已生效：放行 ${activeCount} / ${total || allowed.length} 个工具`
})

function filterInstanceList(list: ConnectorInstanceView[]) {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return list
  return list.filter(
    (i) =>
      i.name.toLowerCase().includes(q)
      || (i.displayName || '').toLowerCase().includes(q)
      || i.kind.toLowerCase().includes(q)
      || (i.description || '').toLowerCase().includes(q),
  )
}

function countByKind(kind: string): number {
  return instances.value.filter((i) => i.kind === kind).length
}

async function loadAll() {
  refreshing.value = true
  try {
    const [cRes, catRes, iRes, hRes] = await Promise.all([
      agentApi.listConnectorCatalog().catch(() => ({ data: [] as ConnectorCatalogEntry[] })),
      agentApi.listConnectorCategories().catch(() => ({ data: [] as ConnectorCategorySummary[] })),
      agentApi.listConnectors().catch(() => ({ data: [] as ConnectorInstanceView[] })),
      agentApi.listConnectorHealth().catch(() => ({ data: [] as ConnectorHealthEntry[] })),
    ])
    catalog.value = cRes.data || []
    categories.value = catRes.data || []
    instances.value = iRes.data || []
    healthEntries.value = hRes.data || []
    if (subView.value === 'audit') {
      await loadAuditLogs()
    }
  } finally {
    refreshing.value = false
  }
}

async function onSubViewChange(view: string | number | boolean | undefined) {
  if (view === 'audit' && !auditLogs.value.length) {
    await loadAuditLogs()
  }
}

async function loadAuditLogs() {
  auditLoading.value = true
  try {
    const res = await agentApi.listConnectorAuditLogs(50)
    auditLogs.value = res.data || []
  } catch (e: any) {
    auditLogs.value = []
    MateMessage.warning(e?.message || '拉取连接器审计日志失败')
  } finally {
    auditLoading.value = false
  }
}

function formatTime(raw?: string): string {
  if (!raw) return '-'
  return raw.replace('T', ' ').slice(0, 19)
}

function onConfigureCatalog(entry: AiConnectorCatalogItem) {
  const full = catalog.value.find((c) => c.kind === entry.kind) || null
  activeCatalogEntry.value = full
  editingInstance.value = null
  configDrawerOpen.value = true
}

function onEditInstance(item: AiConnectorInstanceItem) {
  const full = instances.value.find((i) => i.id === item.id) || null
  if (!full) return
  if (full.kind === 'custom-mcp') {
    onEditCustomMcp(item)
    return
  }
  activeCatalogEntry.value = catalog.value.find((c) => c.kind === full.kind) || null
  editingInstance.value = full
  configDrawerOpen.value = true
}

function openNewCustomMcp() {
  editingCustom.value = null
  customDrawerOpen.value = true
}

function onEditCustomMcp(item: AiConnectorInstanceItem) {
  editingCustom.value = instances.value.find((i) => i.id === item.id) || null
  customDrawerOpen.value = true
}

async function onToggleEnabled(item: AiConnectorInstanceItem, enabled: boolean) {
  await agentApi.toggleConnector(item.id, enabled)
  MateMessage.success(enabled ? '连接器已启用' : '连接器已停用')
  await loadAll()
}

async function onToggleDefaultOpen(item: AiConnectorInstanceItem, defaultOpen: boolean) {
  await agentApi.updateConnectorDefaultOpen(item.id, defaultOpen)
  MateMessage.success(defaultOpen ? '已设为对话默认挂载' : '已取消默认挂载')
  await loadAll()
}

async function onProbe(item: AiConnectorInstanceItem) {
  probingId.value = item.id
  try {
    const res = await agentApi.probeConnector(item.id)
    if (res.data.reachable) {
      MateMessage.success(`${item.name} 测活成功 · ${res.data.latencyMs}ms · 发现 ${res.data.toolCount || 0} 个工具`)
    } else {
      MateMessage.warning(`${item.name}: ${res.data.detail}`)
    }
    await loadAll()
  } finally {
    probingId.value = ''
  }
}

async function onDelete(item: AiConnectorInstanceItem) {
  await agentApi.deleteConnector(item.id)
  MateMessage.success('连接器已删除')
  await loadAll()
}

async function openToolsDrawer(item: AiConnectorInstanceItem) {
  toolsTarget.value = instances.value.find((i) => i.id === item.id) || null
  if (!toolsTarget.value) return
  inspectorTab.value = 'tools'
  discoveredResources.value = []
  discoveredPrompts.value = []
  Object.keys(resourceContents).forEach((k) => delete resourceContents[k])
  Object.keys(promptResults).forEach((k) => delete promptResults[k])
  Object.keys(promptArgDrafts).forEach((k) => delete promptArgDrafts[k])
  toolsDrawerOpen.value = true
  await loadTargetTools(false)
}

async function onInspectorTabChange(tab: string | number) {
  if (tab === 'resources' && !discoveredResources.value.length) {
    await loadTargetResources()
  } else if (tab === 'prompts' && !discoveredPrompts.value.length) {
    await loadTargetPrompts()
  }
}

async function onToggleAllowedTool(toolName: string, allowed: boolean) {
  if (!toolsTarget.value || allowSaving.value) return
  const current = toolsTarget.value.allowedTools || []
  const allNames = discoveredTools.value.map((t) => t.name)
  let nextList: string[]
  if (!allowed) {
    const base = current.length ? [...current] : [...allNames]
    nextList = base.filter((n) => n !== toolName)
    if (nextList.length === 0) {
      MateMessage.warning('至少保留 1 个允许的工具；如需完全停用，请关闭连接器开关')
      return
    }
  } else {
    if (!current.length) return
    nextList = Array.from(new Set([...current, toolName]))
    if (allNames.length > 0 && allNames.every((n) => nextList.includes(n))) {
      nextList = []
    }
  }
  await saveAllowedTools(nextList)
}

async function resetAllowedTools() {
  if (!toolsTarget.value || allowSaving.value) return
  await saveAllowedTools([])
}

async function saveAllowedTools(nextList: string[]) {
  if (!toolsTarget.value) return
  allowSaving.value = true
  try {
    const res = await agentApi.updateConnectorAllowedTools(toolsTarget.value.id, nextList)
    const updated = res.data
    toolsTarget.value = updated
    const idx = instances.value.findIndex((i) => i.id === updated.id)
    if (idx >= 0) instances.value[idx] = updated
    MateMessage.success(nextList.length ? `已更新白名单（放行 ${nextList.length} 个工具）` : '已恢复放行全部工具')
  } catch (e: any) {
    MateMessage.warning(e?.message || '更新工具白名单失败')
  } finally {
    allowSaving.value = false
  }
}

async function loadTargetTools(refresh: boolean) {
  if (!toolsTarget.value) return
  toolsLoading.value = true
  try {
    const res = await agentApi.listConnectorTools(toolsTarget.value.id, refresh)
    discoveredTools.value = res.data || []
  } catch (e: any) {
    discoveredTools.value = []
    MateMessage.warning(e?.message || '拉取工具列表失败')
  } finally {
    toolsLoading.value = false
  }
}

async function loadTargetResources() {
  if (!toolsTarget.value) return
  resourcesLoading.value = true
  try {
    const res = await agentApi.listConnectorResources(toolsTarget.value.id)
    discoveredResources.value = res.data || []
  } catch (e: any) {
    discoveredResources.value = []
    MateMessage.warning(e?.message || '拉取 MCP 资源清单失败')
  } finally {
    resourcesLoading.value = false
  }
}

async function onReadResource(uri: string) {
  if (!toolsTarget.value) return
  readingUri.value = uri
  try {
    const res = await agentApi.readConnectorResource(toolsTarget.value.id, uri)
    resourceContents[uri] = res.data
  } catch (e: any) {
    MateMessage.warning(e?.message || '读取资源内容失败')
  } finally {
    readingUri.value = ''
  }
}

async function loadTargetPrompts() {
  if (!toolsTarget.value) return
  promptsLoading.value = true
  try {
    const res = await agentApi.listConnectorPrompts(toolsTarget.value.id)
    discoveredPrompts.value = res.data || []
    for (const p of discoveredPrompts.value) {
      if (promptArgDrafts[p.name] === undefined) {
        const sample: Record<string, string> = {}
        for (const key of p.argumentNames || []) sample[key] = ''
        promptArgDrafts[p.name] = Object.keys(sample).length ? JSON.stringify(sample) : '{}'
      }
    }
  } catch (e: any) {
    discoveredPrompts.value = []
    MateMessage.warning(e?.message || '拉取 MCP 提示词失败')
  } finally {
    promptsLoading.value = false
  }
}

async function onRenderPrompt(name: string) {
  if (!toolsTarget.value) return
  let args: Record<string, any> = {}
  const raw = (promptArgDrafts[name] || '{}').trim()
  if (raw) {
    try {
      args = JSON.parse(raw)
    } catch {
      MateMessage.warning('参数格式错误：请输入合法的 JSON 对象')
      return
    }
  }
  renderingPrompt.value = name
  try {
    const res = await agentApi.renderConnectorPrompt(toolsTarget.value.id, name, args)
    promptResults[name] = res.data
  } catch (e: any) {
    MateMessage.warning(e?.message || '渲染提示词失败')
  } finally {
    renderingPrompt.value = ''
  }
}

async function invokeTargetTool(toolName: string, args: Record<string, any>): Promise<AiConnectorToolRunResult> {
  if (!toolsTarget.value) {
    return { success: false, output: '未选中连接器', latencyMs: 0 }
  }
  const res = await agentApi.invokeConnectorTool(toolsTarget.value.id, toolName, args)
  return {
    success: res.data.success,
    output: res.data.output,
    redacted: res.data.redacted,
    latencyMs: res.data.latencyMs,
  }
}

async function handleResetHealth(connectorId?: string) {
  await agentApi.resetConnectorHealth(connectorId)
  MateMessage.success(connectorId ? '已重置该连接器熔断状态' : '已重置全部连接器熔断状态')
  await loadAll()
}

onMounted(async () => {
  await loadAll()
  if (instances.value.length > 0) {
    subView.value = 'instances'
  }
})
</script>

<style scoped>
.cwp-root {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 6px;
}
.cwp-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.cwp-toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.cwp-pills {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.cwp-pill {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-secondary, #354052);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.14s ease;
}
.cwp-pill:hover {
  border-color: var(--mc-primary, #155aef);
}
.cwp-pill.active {
  background: var(--mc-primary, #155aef);
  border-color: var(--mc-primary, #155aef);
  color: #ffffff;
}
.cwp-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 12px;
}
.cwp-empty {
  padding: 36px 20px;
  border: 1px dashed var(--mc-border, #eaecf0);
  border-radius: 12px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 13px;
}
.cwp-empty-actions {
  margin-top: 12px;
  display: inline-flex;
  gap: 8px;
}
.cwp-audit-wrap {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.cwp-audit-bar,
.cwp-insp-bar,
.cwp-allow-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.cwp-allow-bar {
  margin-bottom: 10px;
  padding: 6px 10px;
  border-radius: 8px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border-light, #f2f4f7);
  font-size: 12px;
  color: var(--mc-text-secondary, #354052);
}
.cwp-audit-hint {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
}
.cwp-mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11.5px;
}
.cwp-sev {
  display: inline-flex;
  padding: 1px 6px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
}
.cwp-sev.is-warn,
.cwp-sev.is-warning {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
}
.cwp-sev.is-high,
.cwp-sev.is-critical,
.cwp-sev.is-error {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.cwp-sev.is-info {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
}
.cwp-inspector-tabs {
  margin-top: -4px;
}
.cwp-insp-bar {
  margin-bottom: 10px;
}
.cwp-insp-empty {
  padding: 24px 16px;
  border: 1px dashed var(--mc-border, #eaecf0);
  border-radius: 10px;
  text-align: center;
  font-size: 12.5px;
  color: var(--mc-text-muted, #676f83);
}
.cwp-insp-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.cwp-insp-card {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 10px 12px;
  background: var(--mc-bg-elevated, #ffffff);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.cwp-insp-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}
.cwp-insp-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  min-width: 0;
  color: var(--mc-text-primary, #101828);
  font-size: 12.5px;
}
.cwp-uri {
  color: var(--mc-text-muted, #676f83);
  word-break: break-all;
}
.cwp-mime {
  font-size: 10.5px;
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border: 1px solid var(--mc-border-light, #f2f4f7);
}
.cwp-insp-desc {
  margin: 0;
  font-size: 12px;
  color: var(--mc-text-secondary, #354052);
  line-height: 1.45;
}
.cwp-prompt-input {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.cwp-insp-result {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.cwp-insp-result-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.cwp-redacted-tag {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
  font-weight: 600;
}
.cwp-pre {
  margin: 0;
  padding: 8px 10px;
  border-radius: 7px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  font-size: 11.5px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  color: var(--mc-text-primary, #101828);
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
