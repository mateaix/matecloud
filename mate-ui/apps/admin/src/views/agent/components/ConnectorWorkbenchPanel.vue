<template>
  <div class="cwp-root">
    <AiConnectorHealthBar :entries="healthEntries" @reset="handleResetHealth" />

    <div class="cwp-toolbar">
      <el-radio-group v-model="subView" size="small">
        <el-radio-button value="instances">已接入实例 ({{ instances.length }})</el-radio-button>
        <el-radio-button value="catalog">连接器市场 ({{ catalog.length }})</el-radio-button>
        <el-radio-button value="custom">自定义 MCP ({{ customMcps.length }})</el-radio-button>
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
    <template v-else>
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

    <!-- Live MCP Tool Explorer & Playground Drawer -->
    <MateDrawer
      v-model="toolsDrawerOpen"
      :title="`MCP 工具箱 · ${toolsTarget?.displayName || toolsTarget?.name || ''}`"
      size="580px"
    >
      <AiConnectorToolList
        :tools="discoveredTools"
        :loading="toolsLoading"
        allow-invoke
        show-refresh
        :invoke-handler="invokeTargetTool"
        @refresh="loadTargetTools(true)"
      />
    </MateDrawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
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
  type ConnectorCatalogEntry,
  type ConnectorCategorySummary,
  type ConnectorHealthEntry,
  type ConnectorInstanceView,
  type ConnectorToolDescriptor,
} from '@matecloud/core'
import {
  getConnectorCategoryLabel,
  getConnectorColor,
  getConnectorIcon,
} from '@/utils/connectorIcons'
import ConnectorConfigDrawer from './ConnectorConfigDrawer.vue'
import CustomMcpDrawer from './CustomMcpDrawer.vue'

const subView = ref<'instances' | 'catalog' | 'custom'>('catalog')
const searchQuery = ref('')
const selectedCategory = ref('all')
const refreshing = ref(false)
const probingId = ref('')

const catalog = ref<ConnectorCatalogEntry[]>([])
const categories = ref<ConnectorCategorySummary[]>([])
const instances = ref<ConnectorInstanceView[]>([])
const healthEntries = ref<ConnectorHealthEntry[]>([])

const configDrawerOpen = ref(false)
const activeCatalogEntry = ref<ConnectorCatalogEntry | null>(null)
const editingInstance = ref<ConnectorInstanceView | null>(null)

const customDrawerOpen = ref(false)
const editingCustom = ref<ConnectorInstanceView | null>(null)

const toolsDrawerOpen = ref(false)
const toolsTarget = ref<ConnectorInstanceView | null>(null)
const toolsLoading = ref(false)
const discoveredTools = ref<ConnectorToolDescriptor[]>([])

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
  } finally {
    refreshing.value = false
  }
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
  toolsDrawerOpen.value = true
  await loadTargetTools(false)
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
</style>
