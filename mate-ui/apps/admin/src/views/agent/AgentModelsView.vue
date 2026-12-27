<template>
  <MatePageCard
    title="模型管理"
    description="统一管理多厂商 LLM 供应商（OpenAI 兼容 / Anthropic Claude / 本地 Ollama），AES-256-GCM 加密存储密钥，直连真实大模型。"
  >
    <template #actions>
      <el-button @click="loadAll">
        <RefreshCw :size="14" /> 刷新
      </el-button>
      <el-button type="primary" @click="openCustom">
        <Plus :size="14" /> 自定义供应商
      </el-button>
    </template>

    <!-- Active Model Pool Summary -->
    <div v-if="pool" class="pool-banner">
      <div class="pool-card">
        <div class="pool-label">当前默认对话模型（Chat）</div>
        <div class="pool-value">
          <template v-if="pool.activeChatProviderName">
            <span class="pool-dot ok" />
            <img :src="getProviderLogo(pool.activeChatProviderCode)" class="pool-logo" alt="" />
            <strong>{{ pool.activeChatProviderName }}</strong>
            <code class="pool-model">{{ pool.activeChatModel || '未选定模型' }}</code>
          </template>
          <template v-else>
            <span class="pool-dot warn" />
            <span class="muted">尚未配置默认对话模型（点击下方预设快速接入）</span>
          </template>
        </div>
      </div>
      <div class="pool-card">
        <div class="pool-label">当前默认向量模型（Embedding）</div>
        <div class="pool-value">
          <template v-if="pool.activeEmbeddingProviderCode">
            <span class="pool-dot ok" />
            <img :src="getProviderLogo(pool.activeEmbeddingProviderCode)" class="pool-logo" alt="" />
            <strong>{{ pool.activeEmbeddingProviderCode }}</strong>
            <code class="pool-model">{{ pool.activeEmbeddingModel }}</code>
          </template>
          <span v-else class="muted">未配置（当前使用内置双字/英文 RAG）</span>
        </div>
      </div>
      <div class="pool-card compact">
        <div class="pool-label">供应商 / 可用模型</div>
        <div class="pool-value">
          <strong>{{ pool.enabledCount }}</strong> / {{ pool.configuredCount }} 启用 · {{ pool.chatModels.length }} 个可选模型
        </div>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="text-only-tabs">
      <el-tab-pane label="对话模型（Chat）" name="CHAT" />
      <el-tab-pane label="向量模型（Embedding）" name="EMBEDDING" />
      <el-tab-pane label="实时对话测试（Playground）" name="PLAYGROUND" />
    </el-tabs>

    <!-- Configured + Preset Grid -->
    <template v-if="activeTab === 'CHAT' || activeTab === 'EMBEDDING'">
      <el-divider content-position="left">已配置供应商（{{ filteredProviders.length }}）</el-divider>
      <div v-if="filteredProviders.length" class="catalog-grid">
        <MateCatalogCard
          v-for="p in filteredProviders"
          :key="p.id"
          :title="p.displayName"
          :code="p.providerCode"
          :description="`${p.baseUrl} · 默认模型：${p.defaultModel || '未设置'}`"
          :disabled="!p.enabled"
        >
          <template #icon>
            <img :src="getProviderLogo(p.providerCode)" :alt="p.displayName" class="provider-logo" />
          </template>
          <template #status>
            <MateBadge v-if="p.isActive" type="success">默认</MateBadge>
            <MateBadge :type="p.enabled ? 'info' : 'warning'">{{ p.protocol }}</MateBadge>
            <MateBadge v-if="p.lastTestStatus === 'OK'" type="success">连通 {{ p.lastTestLatencyMs }}ms</MateBadge>
            <MateBadge v-else-if="p.lastTestStatus === 'FAILED'" type="danger">失败</MateBadge>
          </template>
          <template #footer-left>
            <span>{{ p.models.length }} 个模型 · {{ p.apiKeySet ? 'Key 已加密' : '免 Key / 本地' }}</span>
          </template>
          <template #footer-right>
            <el-button size="small" link type="primary" :loading="testingId === p.id" @click="handleTest(p)">测试</el-button>
            <el-button size="small" link type="primary" :loading="syncingId === p.id" @click="handleSync(p)">拉取模型</el-button>
            <el-button v-if="p.enabled && !p.isActive" size="small" link type="success" @click="handleActivate(p)">设为默认</el-button>
            <el-button size="small" link @click="openEdit(p)">编辑</el-button>
            <el-button size="small" link type="warning" @click="handleToggle(p)">{{ p.enabled ? '禁用' : '启用' }}</el-button>
            <el-button size="small" link type="danger" @click="handleDelete(p)">删除</el-button>
          </template>
        </MateCatalogCard>
      </div>
      <div v-else class="empty-tip">暂无已配置的 {{ activeTab === 'CHAT' ? '对话' : '向量' }} 模型供应商，请从下方预设快速接入。</div>

      <template v-if="activeTab === 'CHAT'">
        <el-divider content-position="left">快速接入预设（{{ presets.length }} 大主流厂商）</el-divider>
        <div class="catalog-grid">
          <MateCatalogCard
            v-for="preset in presets"
            :key="preset.code"
            :title="preset.nameZh"
            :code="preset.code"
            :description="preset.description"
            compact
          >
            <template #icon>
              <img :src="getProviderLogo(preset.code)" :alt="preset.nameZh" class="provider-logo" />
            </template>
            <template #status>
              <MateBadge type="info">{{ preset.protocol }}</MateBadge>
              <MateBadge v-if="preset.vendorGroup === 'local'" type="success">本地免 Key</MateBadge>
            </template>
            <template #footer-left>
              <span>{{ preset.models.length ? `${preset.models.length} 个预设模型` : '自定义模型' }}</span>
            </template>
            <template #footer-right>
              <el-button size="small" type="primary" @click="openPreset(preset)">立即配置</el-button>
            </template>
          </MateCatalogCard>
        </div>
      </template>
    </template>

    <!-- Live Playground -->
    <template v-else>
      <div class="playground-wrap">
        <el-form label-position="top">
          <el-form-item label="选择已启用模型">
            <el-select v-model="pgForm.modelRef" placeholder="请选择供应商 / 模型" style="width: 420px">
              <el-option
                v-for="opt in pool?.chatModels || []"
                :key="opt.ref"
                :label="`${opt.providerName} / ${opt.modelName} (${opt.modelId})`"
                :value="opt.ref"
              >
                <span class="model-opt-row">
                  <img :src="getProviderLogo(opt.providerCode)" class="opt-logo" alt="" />
                  <span>{{ opt.providerName }} / {{ opt.modelName }} ({{ opt.modelId }})</span>
                </span>
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="System Prompt">
            <el-input v-model="pgForm.systemPrompt" type="textarea" :rows="2" />
          </el-form-item>
          <el-form-item label="User Prompt">
            <el-input v-model="pgForm.userPrompt" type="textarea" :rows="4" placeholder="输入测试问题验证真实大模型返回与 Token 计费..." />
          </el-form-item>
          <el-button type="primary" :loading="pgBusy" :disabled="!pgForm.modelRef" @click="handlePlaygroundRun">
            发送真实请求
          </el-button>
        </el-form>

        <div v-if="pgResult" class="pg-output">
          <div class="pg-meta">
            <MateBadge type="success">LIVE · {{ pgResult.providerCode }}/{{ pgResult.model }}</MateBadge>
            <span>耗时 {{ pgResult.latencyMs }}ms</span>
            <span>Tokens：{{ pgResult.promptTokens }} in + {{ pgResult.completionTokens }} out = {{ pgResult.totalTokens }}</span>
          </div>
          <pre class="pg-pre">{{ pgResult.content }}</pre>
        </div>
      </div>
    </template>

    <!-- Provider Config Drawer -->
    <MateDrawer v-model="drawerVisible" :title="editingId ? '编辑模型供应商' : '配置模型供应商'" size="520px">
      <div class="drawer-vendor-preview">
        <img :src="getProviderLogo(form.providerCode)" :alt="form.displayName || form.providerCode" class="provider-logo" />
        <div class="dvp-meta">
          <div class="dvp-name">{{ form.displayName || '自定义模型供应商' }}</div>
          <div class="dvp-sub">{{ form.providerCode || '未填写编码' }} · {{ form.protocol }}</div>
        </div>
      </div>
      <el-form :model="form" label-position="top">
        <el-form-item label="供应商编码 (providerCode)" required>
          <el-input v-model="form.providerCode" :disabled="Boolean(editingId)" placeholder="如 deepseek / openai / ollama" />
        </el-form-item>
        <el-form-item label="显示名称" required>
          <el-input v-model="form.displayName" placeholder="如 DeepSeek 深度求索" />
        </el-form-item>
        <div class="two-col">
          <el-form-item label="协议类型">
            <el-select v-model="form.protocol" style="width: 100%">
              <el-option label="OpenAI 兼容 (Chat Completions)" value="OPENAI_COMPAT" />
              <el-option label="Anthropic Messages 原生" value="ANTHROPIC" />
              <el-option label="Ollama 本地服务" value="OLLAMA" />
            </el-select>
          </el-form-item>
          <el-form-item label="用途">
            <el-select v-model="form.purpose" style="width: 100%">
              <el-option label="对话 / 推理 (CHAT)" value="CHAT" />
              <el-option label="向量嵌入 (EMBEDDING)" value="EMBEDDING" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="API Base URL" required>
          <el-input v-model="form.baseUrl" autocomplete="off" placeholder="https://api.deepseek.com/v1" />
        </el-form-item>
        <el-form-item label="API Key（AES-256-GCM 加密存储；编辑时留空或 ****** 保持原值）">
          <el-input
            v-model="form.apiKey"
            name="llm-provider-api-key"
            type="password"
            autocomplete="new-password"
            show-password
            :placeholder="editingId ? '******（留空保持不变）' : 'sk-...（本地 Ollama 可留空）'"
          />
        </el-form-item>
        <el-form-item label="默认模型 ID">
          <el-input v-model="form.defaultModel" placeholder="如 deepseek-chat / claude-sonnet-4-20250514" />
        </el-form-item>
        <el-form-item label="可用模型 ID 列表（每行一个，保存后也可点击「拉取模型」自动同步）">
          <el-input v-model="modelsText" type="textarea" :rows="4" placeholder="deepseek-chat&#10;deepseek-reasoner" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.note" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </MateDrawer>
  </MatePageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Plus, RefreshCw } from 'lucide-vue-next'
import { MateBadge, MateCatalogCard, MateDrawer, MateMessage, MateMessageBox, MatePageCard } from '@matecloud/ui'
import { getProviderLogo } from '@/utils/providerIcons'
import {
  agentApi,
  type ActiveModelPoolView,
  type LlmCompletionResult,
  type LlmModelItem,
  type LlmProtocol,
  type LlmProviderPreset,
  type LlmProviderSave,
  type LlmProviderView,
  type LlmPurpose,
} from '@matecloud/core'

defineOptions({ name: 'AgentModelsView' })

const activeTab = ref<'CHAT' | 'EMBEDDING' | 'PLAYGROUND'>('CHAT')
const presets = ref<LlmProviderPreset[]>([])
const providers = ref<LlmProviderView[]>([])
const pool = ref<ActiveModelPoolView | null>(null)

const filteredProviders = computed(() =>
  providers.value.filter((p) => p.purpose === (activeTab.value === 'EMBEDDING' ? 'EMBEDDING' : 'CHAT')),
)

const testingId = ref<string | null>(null)
const syncingId = ref<string | null>(null)
const drawerVisible = ref(false)
const saving = ref(false)
const editingId = ref<string | null>(null)
const modelsText = ref('')

const form = reactive<LlmProviderSave>({
  providerCode: '',
  displayName: '',
  protocol: 'OPENAI_COMPAT',
  purpose: 'CHAT',
  baseUrl: 'https://api.openai.com/v1',
  apiKey: '',
  models: [],
  defaultModel: '',
  note: '',
})

const pgForm = reactive({
  modelRef: '',
  systemPrompt: '你是 MateCloud 智能体平台的 AI 助手，请简洁专业地用中文回答。',
  userPrompt: '请用一句话介绍你自己。',
})
const pgBusy = ref(false)
const pgResult = ref<LlmCompletionResult | null>(null)

async function loadAll() {
  const [prRes, pvRes, poolRes] = await Promise.all([
    agentApi.listModelPresets(),
    agentApi.listModelProviders(),
    agentApi.getActiveModelPool(),
  ])
  presets.value = prRes.data || []
  providers.value = pvRes.data || []
  pool.value = poolRes.data || null
  if (!pgForm.modelRef && pool.value?.chatModels?.length) {
    pgForm.modelRef = pool.value.chatModels[0].ref
  }
}

function openPreset(preset: LlmProviderPreset) {
  editingId.value = null
  Object.assign(form, {
    providerCode: preset.code,
    displayName: preset.nameZh,
    protocol: preset.protocol,
    purpose: preset.purpose,
    baseUrl: preset.defaultBaseUrl,
    apiKey: '',
    models: preset.models,
    defaultModel: preset.models[0]?.id || '',
    note: '',
  })
  modelsText.value = preset.models.map((m) => m.id).join('\n')
  drawerVisible.value = true
}

function openCustom() {
  editingId.value = null
  Object.assign(form, {
    providerCode: '',
    displayName: '',
    protocol: 'OPENAI_COMPAT' as LlmProtocol,
    purpose: (activeTab.value === 'EMBEDDING' ? 'EMBEDDING' : 'CHAT') as LlmPurpose,
    baseUrl: 'http://host.docker.internal:3000/v1',
    apiKey: '',
    models: [],
    defaultModel: '',
    note: '',
  })
  modelsText.value = ''
  drawerVisible.value = true
}

function openEdit(p: LlmProviderView) {
  editingId.value = p.id
  Object.assign(form, {
    providerCode: p.providerCode,
    displayName: p.displayName,
    protocol: p.protocol,
    purpose: p.purpose,
    baseUrl: p.baseUrl,
    apiKey: p.apiKeySet ? '******' : '',
    models: p.models,
    defaultModel: p.defaultModel || '',
    note: p.note || '',
  })
  modelsText.value = (p.models || []).map((m) => m.id).join('\n')
  drawerVisible.value = true
}

function buildModelsFromText(): LlmModelItem[] {
  const lines = modelsText.value
    .split('\n')
    .map((s) => s.trim())
    .filter(Boolean)
  const unique = Array.from(new Set(lines))
  return unique.map((id) => ({
    id,
    name: id,
    enabled: true,
    reasoning: id.toLowerCase().includes('reasoner') || id.toLowerCase().includes('r1'),
    embedding: form.purpose === 'EMBEDDING' || id.toLowerCase().includes('embed') || id.toLowerCase().includes('bge'),
  }))
}

async function handleSave() {
  if (!form.providerCode.trim() || !form.displayName.trim() || !form.baseUrl.trim()) {
    MateMessage.warning('请填写编码、名称与 Base URL')
    return
  }
  saving.value = true
  try {
    const payload: LlmProviderSave = {
      ...form,
      models: buildModelsFromText(),
    }
    if (editingId.value) {
      await agentApi.updateModelProvider(editingId.value, payload)
      MateMessage.success('模型供应商已更新')
    } else {
      await agentApi.createModelProvider(payload)
      MateMessage.success('模型供应商已创建')
    }
    drawerVisible.value = false
    await loadAll()
  } finally {
    saving.value = false
  }
}

async function handleTest(p: LlmProviderView) {
  testingId.value = p.id
  try {
    const res = await agentApi.testModelProvider(p.id)
    if (res.data.lastTestStatus === 'OK') {
      MateMessage.success(res.data.lastTestMessage || '连通测试成功')
    } else {
      MateMessage.error(res.data.lastTestMessage || '连通测试失败')
    }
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

async function handleToggle(p: LlmProviderView) {
  await agentApi.toggleModelProvider(p.id, !p.enabled)
  await loadAll()
}

async function handleDelete(p: LlmProviderView) {
  await MateMessageBox.confirm(`确认删除供应商「${p.displayName}」？`, '删除确认', { type: 'warning' })
  await agentApi.deleteModelProvider(p.id)
  MateMessage.success('已删除')
  await loadAll()
}

async function handlePlaygroundRun() {
  const opt = pool.value?.chatModels.find((m) => m.ref === pgForm.modelRef)
  if (!opt) return
  pgBusy.value = true
  try {
    const res = await agentApi.modelChatTest({
      providerId: opt.providerId,
      model: opt.modelId,
      systemPrompt: pgForm.systemPrompt,
      userPrompt: pgForm.userPrompt,
    })
    pgResult.value = res.data
    MateMessage.success(`调用成功（${res.data.latencyMs}ms）`)
  } finally {
    pgBusy.value = false
  }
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
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
  background: var(--mc-surface-muted, #f8fafc);
}
.pool-label {
  font-size: 12px;
  color: var(--mc-text-muted, #64748b);
  margin-bottom: 6px;
}
.pool-value {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  flex-wrap: wrap;
}
.pool-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}
.pool-dot.ok { background: #10b981; }
.pool-dot.warn { background: #f59e0b; }
.pool-model {
  font-size: 12px;
  padding: 2px 6px;
  border-radius: 6px;
  background: rgba(37, 99, 235, 0.08);
  color: #2563eb;
}
.muted { color: var(--mc-text-muted, #94a3b8); font-size: 13px; }
.catalog-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.empty-tip {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-muted, #94a3b8);
  font-size: 13px;
}
.two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.playground-wrap {
  max-width: 780px;
  padding-top: 8px;
}
.pg-output {
  margin-top: 16px;
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
  border-radius: 10px;
  overflow: hidden;
}
.pg-meta {
  display: flex;
  gap: 14px;
  align-items: center;
  padding: 8px 12px;
  background: var(--mc-surface-muted, #f8fafc);
  font-size: 12px;
  color: var(--mc-text-secondary, #475569);
}
.pg-pre {
  margin: 0;
  padding: 14px;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 13px;
  line-height: 1.6;
  background: var(--el-bg-color, #fff);
}
.provider-logo {
  width: 28px;
  height: 28px;
  object-fit: contain;
  border-radius: 6px;
}
.pool-logo {
  width: 18px;
  height: 18px;
  object-fit: contain;
  border-radius: 4px;
}
.opt-logo {
  width: 16px;
  height: 16px;
  object-fit: contain;
  border-radius: 3px;
  flex-shrink: 0;
}
.model-opt-row {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.drawer-vendor-preview {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  margin-bottom: 14px;
  border-radius: 10px;
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
  background: var(--mc-surface-muted, #f8fafc);
}
.dvp-meta { min-width: 0; }
.dvp-name { font-size: 14px; font-weight: 600; color: var(--mc-text-primary, #0f172a); }
.dvp-sub { font-size: 12px; color: var(--mc-text-muted, #64748b); margin-top: 2px; }
</style>
