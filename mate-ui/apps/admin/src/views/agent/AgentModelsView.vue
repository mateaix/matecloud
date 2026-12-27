<template>
  <MatePageCard
    title="模型管理"
    description="统一管理多厂商 LLM 供应商（OpenAI 兼容 / Anthropic Claude / 本地 Ollama），AES-256-GCM 加密存储密钥，支持保存前测活、能力识别、引用保护与自动熔断切换。"
  >
    <template #actions>
      <el-button @click="loadAll">
        <RefreshCw :size="14" /> 刷新
      </el-button>
      <el-button type="primary" @click="openCustom">
        <Plus :size="14" /> 自定义供应商
      </el-button>
    </template>

    <!-- Active Model Pool Summary Banner -->
    <div v-if="pool" class="pool-banner">
      <div class="pool-card">
        <div class="pool-label">当前默认对话模型（Chat）</div>
        <div class="pool-value">
          <template v-if="pool.activeChatProviderName">
            <AiStatusDot state="online" />
            <img :src="getProviderLogo(pool.activeChatProviderCode)" class="pool-logo" alt="" />
            <strong>{{ pool.activeChatProviderName }}</strong>
            <code class="pool-model">{{ pool.activeChatModel || '未选定模型' }}</code>
          </template>
          <template v-else>
            <AiStatusDot state="pending" />
            <span class="muted">尚未配置默认对话模型（点击下方预设快速接入）</span>
          </template>
        </div>
      </div>
      <div class="pool-card">
        <div class="pool-label">当前默认向量模型（Embedding）</div>
        <div class="pool-value">
          <template v-if="pool.activeEmbeddingProviderCode">
            <AiStatusDot state="online" />
            <img :src="getProviderLogo(pool.activeEmbeddingProviderCode)" class="pool-logo" alt="" />
            <strong>{{ pool.activeEmbeddingProviderName || pool.activeEmbeddingProviderCode }}</strong>
            <code class="pool-model">{{ pool.activeEmbeddingModel }}</code>
          </template>
          <span v-else class="muted">未配置（当前使用内置双字/英文 RAG）</span>
        </div>
      </div>
      <div class="pool-card">
        <div class="pool-label">供应商 / 熔断健康</div>
        <div class="pool-value">
          <strong>{{ pool.enabledCount }}</strong> / {{ pool.configuredCount }} 启用 · {{ pool.chatModels.length }} 对话模型
          <MateBadge v-if="cooldownCount > 0" type="warning">{{ cooldownCount }} 冷却中</MateBadge>
          <MateBadge v-else type="success">全部健康</MateBadge>
        </div>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="text-only-tabs">
      <el-tab-pane label="对话模型（Chat）" name="CHAT" />
      <el-tab-pane label="向量模型（Embedding）" name="EMBEDDING" />
      <el-tab-pane :label="cooldownCount > 0 ? `健康与熔断 (${cooldownCount})` : '健康与熔断（Failover）'" name="HEALTH" />
      <el-tab-pane label="实时测试（Playground）" name="PLAYGROUND" />
    </el-tabs>

    <!-- Chat / Embedding Tabs -->
    <template v-if="activeTab === 'CHAT' || activeTab === 'EMBEDDING'">
      <el-divider content-position="left">已配置供应商（{{ filteredProviders.length }}）</el-divider>
      <div v-if="filteredProviders.length" class="catalog-grid">
        <MateCatalogCard
          v-for="p in filteredProviders"
          :key="p.id"
          :title="p.displayName"
          :code="p.providerCode"
          :description="p.baseUrl"
          :disabled="!p.enabled"
        >
          <template #icon>
            <img :src="getProviderLogo(p.providerCode)" :alt="p.displayName" class="provider-logo" />
          </template>
          <template #status>
            <MateBadge v-if="p.isActive" type="success">默认</MateBadge>
            <MateBadge v-if="p.healthStatus === 'COOLDOWN'" type="warning">熔断 {{ p.cooldownRemainingSec }}s</MateBadge>
            <MateBadge v-else-if="p.lastTestStatus === 'OK'" type="success">连通 {{ p.lastTestLatencyMs }}ms</MateBadge>
            <MateBadge v-else-if="p.lastTestStatus === 'FAILED'" type="danger">失败</MateBadge>
          </template>
          <template #body>
            <div class="provider-meta-row">
              <MateBadge type="info" :dot="false">{{ p.protocol }}</MateBadge>
              <span class="provider-meta-chip">默认模型：<code>{{ p.defaultModel || '未设置' }}</code></span>
              <span class="provider-meta-chip">优先级 {{ p.priority ?? 100 }}</span>
              <span v-if="p.failoverEnabled === false" class="provider-meta-chip is-warn">禁切</span>
            </div>
          </template>
          <template #footer-left>
            <span>{{ p.models.length }} 模型 · {{ p.apiKeySet ? 'Key 已加密' : '免 Key' }}</span>
          </template>
          <template #footer-right>
            <el-button size="small" link type="primary" :loading="testingId === p.id" @click="handleTest(p)">测试</el-button>
            <el-button size="small" link type="primary" :loading="syncingId === p.id" @click="handleSync(p)">拉取</el-button>
            <el-button v-if="p.enabled && !p.isActive" size="small" link type="success" @click="handleActivate(p)">设为默认</el-button>
            <el-button size="small" link @click="openEdit(p)">编辑</el-button>
            <el-button size="small" link type="warning" @click="handleToggle(p)">{{ p.enabled ? '禁用' : '启用' }}</el-button>
            <el-button size="small" link type="danger" @click="handleDelete(p)">删除</el-button>
          </template>
        </MateCatalogCard>
      </div>
      <div v-else class="empty-tip">暂无已配置的 {{ activeTab === 'CHAT' ? '对话' : '向量' }} 模型供应商，请从下方预设快速接入。</div>

      <AiActiveModelPool
        v-if="activePoolModels.length > 0"
        :title="activeTab === 'CHAT' ? '活跃对话模型池' : '活跃向量 / 重排模型池'"
        :models="activePoolModels"
        :active-provider-code="activeTab === 'CHAT' ? pool?.activeChatProviderCode : pool?.activeEmbeddingProviderCode"
        :active-model-id="activeTab === 'CHAT' ? pool?.activeChatModel : pool?.activeEmbeddingModel"
        :switching-key="switchingKey"
        :testing-key="poolTestingKey"
        :resolve-logo="getProviderLogo"
        @set-active="handlePoolSetActive"
        @test-model="handlePoolTestModel"
      />

      <ModelPresetCatalog
        :mode="activeTab"
        :presets="presets"
        :configured-codes="configuredCodes"
        @select="openPreset"
      />
    </template>

    <ModelHealthPanel
      v-else-if="activeTab === 'HEALTH'"
      :entries="healthEntries"
      @refresh="loadHealth"
      @reset="handleResetHealth"
    />

    <ModelPlaygroundPanel v-else :models="pool?.chatModels || []" />

    <ModelProviderDrawer
      v-model="drawerVisible"
      :editing-provider="editingProvider"
      :initial-preset="selectedPreset"
      :default-purpose="drawerDefaultPurpose"
      @saved="loadAll"
    />
  </MatePageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Plus, RefreshCw } from 'lucide-vue-next'
import {
  AiActiveModelPool,
  AiStatusDot,
  MateBadge,
  MateCatalogCard,
  MateMessage,
  MateMessageBox,
  MatePageCard,
  type AiModelOption,
} from '@matecloud/ui'
import { getProviderLogo } from '@/utils/providerIcons'
import {
  agentApi,
  type ActiveModelPoolView,
  type LlmHealthEntry,
  type LlmProviderPreset,
  type LlmProviderView,
  type LlmPurpose,
} from '@matecloud/core'
import ModelPresetCatalog from './components/ModelPresetCatalog.vue'
import ModelProviderDrawer from './components/ModelProviderDrawer.vue'
import ModelHealthPanel from './components/ModelHealthPanel.vue'
import ModelPlaygroundPanel from './components/ModelPlaygroundPanel.vue'

defineOptions({ name: 'AgentModelsView' })

const activeTab = ref<'CHAT' | 'EMBEDDING' | 'HEALTH' | 'PLAYGROUND'>('CHAT')
const presets = ref<LlmProviderPreset[]>([])
const providers = ref<LlmProviderView[]>([])
const pool = ref<ActiveModelPoolView | null>(null)
const healthEntries = ref<LlmHealthEntry[]>([])

const testingId = ref<string | null>(null)
const syncingId = ref<string | null>(null)
const switchingKey = ref<string | null>(null)
const poolTestingKey = ref<string | null>(null)

const drawerVisible = ref(false)
const editingProvider = ref<LlmProviderView | null>(null)
const selectedPreset = ref<LlmProviderPreset | null>(null)

const filteredProviders = computed(() =>
  providers.value.filter((p) => p.purpose === (activeTab.value === 'EMBEDDING' ? 'EMBEDDING' : 'CHAT')),
)
const configuredCodes = computed(() => providers.value.map((p) => p.providerCode))
const activePoolModels = computed<AiModelOption[]>(() =>
  activeTab.value === 'EMBEDDING' ? pool.value?.embeddingModels || [] : pool.value?.chatModels || [],
)
const cooldownCount = computed(() => healthEntries.value.filter((e) => e.status === 'COOLDOWN').length)
const drawerDefaultPurpose = computed<LlmPurpose>(() =>
  activeTab.value === 'EMBEDDING' ? 'EMBEDDING' : 'CHAT',
)

async function loadHealth() {
  const res = await agentApi.getModelHealth()
  healthEntries.value = res.data || []
}

async function loadAll() {
  const [prRes, pvRes, poolRes, hRes] = await Promise.all([
    agentApi.listModelPresets(),
    agentApi.listModelProviders(),
    agentApi.getActiveModelPool(),
    agentApi.getModelHealth(),
  ])
  presets.value = prRes.data || []
  providers.value = pvRes.data || []
  pool.value = poolRes.data || null
  healthEntries.value = hRes.data || []
}

function openPreset(preset: LlmProviderPreset) {
  const existing = providers.value.find((p) => p.providerCode === preset.code)
  if (existing) {
    openEdit(existing)
    return
  }
  editingProvider.value = null
  selectedPreset.value = preset
  drawerVisible.value = true
}

function openCustom() {
  editingProvider.value = null
  selectedPreset.value = null
  drawerVisible.value = true
}

function openEdit(p: LlmProviderView) {
  editingProvider.value = p
  selectedPreset.value = null
  drawerVisible.value = true
}

async function handleTest(p: LlmProviderView) {
  testingId.value = p.id
  try {
    const res = await agentApi.testModelProvider(p.id)
    if (res.data.lastTestStatus === 'OK') MateMessage.success(res.data.lastTestMessage || '连通测试成功')
    else MateMessage.error(res.data.lastTestMessage || '连通测试失败')
    await loadAll()
  } finally {
    testingId.value = null
  }
}

async function handleSync(p: LlmProviderView) {
  syncingId.value = p.id
  try {
    const res = await agentApi.syncProviderModels(p.id)
    MateMessage.success(`已同步 ${res.data.models.length} 个模型`)
    await loadAll()
  } finally {
    syncingId.value = null
  }
}

async function handleActivate(p: LlmProviderView) {
  await agentApi.activateModelProvider(p.id, p.defaultModel)
  MateMessage.success(`已将 ${p.displayName} 设为默认`)
  await loadAll()
}

async function handlePoolSetActive(opt: AiModelOption) {
  switchingKey.value = opt.ref
  try {
    const res = await agentApi.setActiveModel({ providerId: opt.providerId, model: opt.modelId })
    pool.value = res.data || null
    MateMessage.success(`已将默认模型切换为 ${opt.providerName} / ${opt.modelName}`)
    await loadAll()
  } finally {
    switchingKey.value = null
  }
}

async function handlePoolTestModel(opt: AiModelOption) {
  poolTestingKey.value = opt.ref
  try {
    const res = await agentApi.testModelProvider(opt.providerId, opt.modelId)
    if (res.data.lastTestStatus === 'OK') MateMessage.success(res.data.lastTestMessage || '连通测试成功')
    else MateMessage.error(res.data.lastTestMessage || '连通测试失败')
    await loadAll()
  } finally {
    poolTestingKey.value = null
  }
}

async function handleToggle(p: LlmProviderView) {
  await agentApi.toggleModelProvider(p.id, !p.enabled)
  await loadAll()
}

async function handleDelete(p: LlmProviderView) {
  const refRes = await agentApi.getProviderReferences(p.id)
  const info = refRes.data
  if (info && info.referencingAgents && info.referencingAgents.length > 0) {
    const names = info.referencingAgents.map((a) => `${a.name} (${a.code})`).join('、')
    await MateMessageBox.confirm(
      `供应商「${p.displayName}」正被以下 ${info.referencingAgents.length} 个专家/团队引用：${names}。确认解绑引用并删除吗？（解绑后将自动跟随全局默认模型）`,
      '引用保护提示',
      { type: 'warning', confirmButtonText: '解绑并删除', cancelButtonText: '取消' },
    )
    await agentApi.deleteModelProvider(p.id, true)
  } else {
    const extra = info?.isActiveDefault ? '（该供应商是当前默认供应商，删除后需重新指定默认模型）' : ''
    await MateMessageBox.confirm(`确认删除供应商「${p.displayName}」？${extra}`, '删除确认', { type: 'warning' })
    await agentApi.deleteModelProvider(p.id, false)
  }
  MateMessage.success('已删除')
  await loadAll()
}

async function handleResetHealth(providerCode?: string, modelId?: string) {
  const res = await agentApi.resetModelHealth(providerCode ? { providerCode, modelId } : undefined)
  healthEntries.value = res.data || []
  MateMessage.success(providerCode ? `已重置 ${providerCode} 的熔断状态` : '已重置全部熔断状态')
  await loadAll()
}

onMounted(loadAll)
</script>

<style scoped>
.pool-banner {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.pool-card {
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
}
.pool-label {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
  margin-bottom: 6px;
}
.pool-value {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  flex-wrap: wrap;
  color: var(--mc-text-primary, #101828);
}
.pool-model {
  font-size: 12px;
  padding: 2px 6px;
  border-radius: 6px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.muted {
  color: var(--mc-text-muted, #676f83);
  font-size: 13px;
}
.catalog-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(380px, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}
.provider-meta-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.provider-meta-chip {
  font-size: 11.5px;
  line-height: 18px;
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  color: var(--mc-text-secondary, #354052);
}
.provider-meta-chip code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11px;
  color: var(--mc-primary, #155aef);
}
.provider-meta-chip.is-warn {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
  border-color: color-mix(in srgb, var(--mc-warning, #f79009) 28%, transparent);
}
.empty-tip {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 13px;
}
.provider-logo {
  width: 28px;
  height: 28px;
  object-fit: contain;
  border-radius: 6px;
  background: var(--mc-logo-plate, #fff);
  padding: 2px;
}
.pool-logo {
  width: 18px;
  height: 18px;
  object-fit: contain;
  border-radius: 4px;
  background: var(--mc-logo-plate, #fff);
  padding: 1px;
}
</style>
