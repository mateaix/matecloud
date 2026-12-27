<template>
  <div class="ai-model-editor">
    <div class="ame-toolbar">
      <el-input
        v-model="searchQuery"
        size="small"
        clearable
        placeholder="筛选模型 ID 或名称..."
        class="ame-search"
      >
        <template #prefix>
          <Search :size="13" />
        </template>
      </el-input>
      <div class="ame-toolbar-actions">
        <el-button size="small" :loading="fetching" @click="emit('fetch-remote')">
          <RefreshCw :size="13" /> 拉取远端模型
        </el-button>
        <el-button size="small" type="primary" plain @click="startAdd">
          <Plus :size="13" /> 添加模型
        </el-button>
      </div>
    </div>

    <div v-if="modelValue.length > 0" class="ame-stats-bar">
      <span class="ame-stats-text">已启用 {{ enabledCount }} / 共 {{ modelValue.length }} 个模型</span>
      <div v-if="modelValue.length > 1" class="ame-bulk-actions">
        <button type="button" class="ame-link-btn" @click="setAllEnabled(true)">全部启用</button>
        <span class="ame-sep">·</span>
        <button type="button" class="ame-link-btn" @click="setAllEnabled(false)">全部禁用</button>
      </div>
    </div>

    <div class="ame-list">
      <div v-if="modelValue.length === 0" class="ame-empty">
        暂无模型，点击「拉取远端模型」自动发现，或手动「添加模型」。
      </div>
      <div v-else-if="filteredModels.length === 0" class="ame-empty">
        没有匹配的模型。
      </div>
      <div
        v-for="m in filteredModels"
        :key="m.id"
        class="ame-item"
        :class="{
          'is-disabled': m.enabled === false,
          'is-editing': editingId === m.id,
          'is-default': defaultModel === m.id,
        }"
      >
        <el-switch
          size="small"
          :model-value="m.enabled !== false"
          :aria-label="`切换模型 ${m.id} 启用状态`"
          @change="(val: string | number | boolean) => toggleEnabled(m.id, Boolean(val))"
        />

        <button
          type="button"
          class="ame-star-btn"
          :class="{ active: defaultModel === m.id }"
          :title="defaultModel === m.id ? '当前默认模型' : '设为该供应商默认模型'"
          :aria-label="`将 ${m.id} 设为默认模型`"
          @click="emit('update:defaultModel', m.id)"
        >
          <Star :size="13" :fill="defaultModel === m.id ? 'currentColor' : 'none'" />
        </button>

        <div class="ame-info">
          <div class="ame-name-row">
            <span class="ame-name">{{ m.name || m.id }}</span>
            <span v-if="m.name && m.name !== m.id" class="ame-id">{{ m.id }}</span>
            <span v-if="defaultModel === m.id" class="ame-default-pill">默认</span>
          </div>
          <AiModelCapabilityTags
            :reasoning="m.reasoning"
            :vision="m.vision"
            :tool-call="m.toolCall"
            :embedding="m.embedding"
            :rerank="m.rerank"
            :context-window="m.contextWindow"
            :max-tokens="m.maxTokens"
          />
        </div>

        <div class="ame-actions">
          <button
            v-if="canTest"
            type="button"
            class="ame-icon-btn"
            :class="{
              'is-ok': testResults?.[m.id] === 'ok',
              'is-fail': testResults?.[m.id] === 'fail',
            }"
            :disabled="testingModelId === m.id"
            title="测活该模型"
            :aria-label="`测活模型 ${m.id}`"
            @click="emit('test-model', m.id)"
          >
            <Check v-if="testResults?.[m.id] === 'ok'" :size="13" />
            <X v-else-if="testResults?.[m.id] === 'fail'" :size="13" />
            <Zap v-else :size="13" />
          </button>
          <button
            type="button"
            class="ame-icon-btn"
            title="编辑模型参数"
            :aria-label="`编辑模型 ${m.id}`"
            @click="startEdit(m)"
          >
            <Pencil :size="13" />
          </button>
          <el-popconfirm
            title="确认移除该模型？"
            confirm-button-text="移除"
            cancel-button-text="取消"
            @confirm="removeModel(m.id)"
          >
            <template #reference>
              <button
                type="button"
                class="ame-icon-btn is-danger"
                title="移除模型"
                :aria-label="`移除模型 ${m.id}`"
              >
                <Trash2 :size="13" />
              </button>
            </template>
          </el-popconfirm>
        </div>
      </div>
    </div>

    <!-- Collapsible inline add/edit form -->
    <div v-if="formOpen" class="ame-form">
      <div class="ame-form-head">
        <span>{{ editingId ? `编辑模型 · ${editingId}` : '添加新模型' }}</span>
        <button type="button" class="ame-icon-btn" aria-label="关闭模型编辑表单" @click="closeForm">
          <X :size="14" />
        </button>
      </div>

      <div v-if="formError" class="ame-form-error">{{ formError }}</div>

      <div class="ame-form-grid">
        <div class="ame-field">
          <label>模型 ID *</label>
          <el-input
            v-model="draft.id"
            size="small"
            :disabled="Boolean(editingId)"
            placeholder="如 gpt-4o / deepseek-chat"
            @input="formError = ''"
          />
        </div>
        <div class="ame-field">
          <label>显示名称</label>
          <el-input v-model="draft.name" size="small" placeholder="留空默认同模型 ID" />
        </div>
        <div class="ame-field">
          <label>上下文窗口（Tokens）</label>
          <el-input-number
            v-model="draft.contextWindow"
            size="small"
            :min="1024"
            :step="8192"
            controls-position="right"
            style="width: 100%"
          />
          <div class="ame-preset-row">
            <button
              v-for="p in CTX_PRESETS"
              :key="p.val"
              type="button"
              class="ame-preset-chip"
              :class="{ active: draft.contextWindow === p.val }"
              @click="draft.contextWindow = p.val"
            >
              {{ p.label }}
            </button>
          </div>
        </div>
        <div class="ame-field">
          <label>最大输出（Tokens）</label>
          <el-input-number
            v-model="draft.maxTokens"
            size="small"
            :min="256"
            :step="2048"
            controls-position="right"
            style="width: 100%"
          />
          <div class="ame-preset-row">
            <button
              v-for="p in MAX_PRESETS"
              :key="p.val"
              type="button"
              class="ame-preset-chip"
              :class="{ active: draft.maxTokens === p.val }"
              @click="draft.maxTokens = p.val"
            >
              {{ p.label }}
            </button>
          </div>
        </div>
      </div>

      <div class="ame-caps-row">
        <el-checkbox v-model="draft.reasoning">推理 (Reasoning)</el-checkbox>
        <el-checkbox v-model="draft.vision">视觉 (Vision)</el-checkbox>
        <el-checkbox v-model="draft.toolCall">工具调用 (Tool)</el-checkbox>
        <el-checkbox v-model="draft.embedding">向量 (Embedding)</el-checkbox>
        <el-checkbox v-model="draft.rerank">精排 (Rerank)</el-checkbox>
      </div>

      <div v-if="protocol !== 'ANTHROPIC'" class="ame-field" style="max-width: 240px; margin-top: 8px">
        <label>API 模式</label>
        <el-select v-model="draft.apiMode" size="small" style="width: 100%">
          <el-option label="chat_completions（标准对话）" value="chat_completions" />
          <el-option label="responses（新版响应接口）" value="responses" />
        </el-select>
      </div>

      <div class="ame-form-foot">
        <el-button
          v-if="canTest && draft.id.trim()"
          size="small"
          plain
          :loading="testingModelId === draft.id.trim()"
          style="margin-right: auto"
          @click="emit('test-model', draft.id.trim())"
        >
          <Zap :size="13" /> 测活该模型
        </el-button>
        <el-button size="small" @click="closeForm">取消</el-button>
        <el-button size="small" type="primary" @click="saveDraft">
          {{ editingId ? '更新模型' : '确认添加' }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { Check, Pencil, Plus, RefreshCw, Search, Star, Trash2, X, Zap } from 'lucide-vue-next'
import AiModelCapabilityTags from '../AiModelCapabilityTags/AiModelCapabilityTags.vue'

export interface AiEditableModel {
  id: string
  name: string
  enabled: boolean
  contextWindow?: number
  maxTokens?: number
  reasoning?: boolean
  embedding?: boolean
  vision?: boolean
  toolCall?: boolean
  rerank?: boolean
  inputModalities?: string[]
  apiMode?: string
}

const CTX_PRESETS = [
  { label: '32K', val: 32000 },
  { label: '64K', val: 64000 },
  { label: '128K', val: 128000 },
  { label: '200K', val: 200000 },
  { label: '1M', val: 1000000 },
]

const MAX_PRESETS = [
  { label: '4K', val: 4096 },
  { label: '8K', val: 8192 },
  { label: '16K', val: 16384 },
  { label: '32K', val: 32768 },
]

const props = withDefaults(
  defineProps<{
    modelValue: AiEditableModel[]
    defaultModel?: string
    purpose?: 'CHAT' | 'EMBEDDING'
    protocol?: string
    canTest?: boolean
    fetching?: boolean
    testingModelId?: string | null
    testResults?: Record<string, 'ok' | 'fail'>
  }>(),
  {
    defaultModel: '',
    purpose: 'CHAT',
    protocol: 'OPENAI_COMPAT',
    canTest: true,
    fetching: false,
    testingModelId: null,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: AiEditableModel[]): void
  (e: 'update:defaultModel', value: string): void
  (e: 'fetch-remote'): void
  (e: 'test-model', modelId: string): void
}>()

const searchQuery = ref('')
const formOpen = ref(false)
const editingId = ref<string | null>(null)
const formError = ref('')

const draft = reactive({
  id: '',
  name: '',
  contextWindow: 128000 as number | undefined,
  maxTokens: 8192 as number | undefined,
  reasoning: false,
  vision: false,
  toolCall: true,
  embedding: false,
  rerank: false,
  apiMode: 'chat_completions',
})

const enabledCount = computed(() => props.modelValue.filter((m) => m.enabled !== false).length)

const filteredModels = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return props.modelValue
  return props.modelValue.filter(
    (m) => m.id.toLowerCase().includes(q) || (m.name || '').toLowerCase().includes(q),
  )
})

function toggleEnabled(id: string, enabled: boolean) {
  emit(
    'update:modelValue',
    props.modelValue.map((m) => (m.id === id ? { ...m, enabled } : m)),
  )
}

function setAllEnabled(enabled: boolean) {
  emit(
    'update:modelValue',
    props.modelValue.map((m) => ({ ...m, enabled })),
  )
}

function removeModel(id: string) {
  const next = props.modelValue.filter((m) => m.id !== id)
  emit('update:modelValue', next)
  if (props.defaultModel === id) {
    emit('update:defaultModel', next[0]?.id || '')
  }
  if (editingId.value === id) {
    closeForm()
  }
}

function startAdd() {
  editingId.value = null
  formError.value = ''
  Object.assign(draft, {
    id: '',
    name: '',
    contextWindow: props.purpose === 'EMBEDDING' ? 8192 : 128000,
    maxTokens: props.purpose === 'EMBEDDING' ? undefined : 8192,
    reasoning: false,
    vision: false,
    toolCall: props.purpose !== 'EMBEDDING',
    embedding: props.purpose === 'EMBEDDING',
    rerank: false,
    apiMode: 'chat_completions',
  })
  formOpen.value = true
}

function startEdit(m: AiEditableModel) {
  editingId.value = m.id
  formError.value = ''
  Object.assign(draft, {
    id: m.id,
    name: m.name || m.id,
    contextWindow: m.contextWindow,
    maxTokens: m.maxTokens,
    reasoning: Boolean(m.reasoning),
    vision: Boolean(m.vision),
    toolCall: m.toolCall !== false && !m.embedding && !m.rerank,
    embedding: Boolean(m.embedding),
    rerank: Boolean(m.rerank),
    apiMode: m.apiMode || 'chat_completions',
  })
  formOpen.value = true
}

function closeForm() {
  formOpen.value = false
  editingId.value = null
  formError.value = ''
}

function saveDraft() {
  const id = draft.id.trim()
  if (!id) {
    formError.value = '请输入模型 ID'
    return
  }
  if (!editingId.value && props.modelValue.some((m) => m.id === id)) {
    formError.value = `模型 ID「${id}」已存在，请直接编辑现有条目`
    return
  }
  formError.value = ''
  const entry: AiEditableModel = {
    id,
    name: draft.name.trim() || id,
    enabled: true,
    contextWindow: draft.contextWindow,
    maxTokens: draft.maxTokens,
    reasoning: !draft.embedding && !draft.rerank && draft.reasoning,
    vision: !draft.embedding && !draft.rerank && draft.vision,
    toolCall: !draft.embedding && !draft.rerank && draft.toolCall,
    embedding: !draft.rerank && draft.embedding,
    rerank: draft.rerank,
    inputModalities: draft.vision && !draft.embedding && !draft.rerank ? ['text', 'image'] : ['text'],
    apiMode: draft.apiMode || 'chat_completions',
  }
  if (editingId.value) {
    const prev = props.modelValue.find((m) => m.id === editingId.value)
    entry.enabled = prev ? prev.enabled : true
    emit(
      'update:modelValue',
      props.modelValue.map((m) => (m.id === editingId.value ? entry : m)),
    )
  } else {
    const next = [...props.modelValue, entry]
    emit('update:modelValue', next)
    if (!props.defaultModel) {
      emit('update:defaultModel', id)
    }
  }
  closeForm()
}
</script>

<style scoped>
.ai-model-editor {
  width: 100%;
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 10px;
  background: var(--mc-bg-soft, #f9fafb);
}
.ame-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}
.ame-search {
  flex: 1;
  min-width: 160px;
}
.ame-toolbar-actions {
  display: flex;
  gap: 6px;
}
.ame-stats-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 2px 6px;
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
}
.ame-bulk-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.ame-link-btn {
  border: 0;
  background: transparent;
  padding: 0;
  font-size: 11.5px;
  color: var(--mc-primary, #155aef);
  cursor: pointer;
}
.ame-link-btn:hover {
  text-decoration: underline;
}
.ame-sep {
  opacity: 0.5;
}
.ame-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 280px;
  overflow-y: auto;
}
.ame-empty {
  padding: 20px 12px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 12.5px;
}
.ame-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  transition: border-color 0.15s ease;
}
.ame-item.is-default {
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 40%, var(--mc-border, #eaecf0));
}
.ame-item.is-editing {
  border-color: var(--mc-primary, #155aef);
  box-shadow: 0 0 0 2px var(--mc-field-ring, rgba(21, 90, 239, 0.12));
}
.ame-item.is-disabled {
  opacity: 0.62;
}
.ame-star-btn {
  border: 0;
  background: transparent;
  padding: 2px;
  color: var(--mc-text-muted, #676f83);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
}
.ame-star-btn.active {
  color: var(--mc-warning, #f79009);
}
.ame-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.ame-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.ame-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--mc-text-primary, #101828);
}
.ame-id {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  font-family: 'SF Mono', 'JetBrains Mono', ui-monospace, monospace;
}
.ame-default-pill {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.ame-actions {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}
.ame-icon-btn {
  width: 26px;
  height: 26px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--mc-text-secondary, #354052);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.ame-icon-btn:hover {
  background: var(--mc-state-hover, rgb(200 206 218 / 0.2));
  color: var(--mc-text-primary, #101828);
}
.ame-icon-btn.is-danger:hover {
  color: var(--mc-danger-strong, #b42318);
  background: var(--mc-danger-soft, #fef3f2);
}
.ame-icon-btn.is-ok {
  color: var(--mc-success, #17b26a);
}
.ame-icon-btn.is-fail {
  color: var(--mc-danger, #f04438);
}
.ame-form {
  margin-top: 10px;
  padding: 12px;
  border-radius: 8px;
  border: 1px solid color-mix(in srgb, var(--mc-primary, #155aef) 32%, var(--mc-border, #eaecf0));
  background: var(--mc-bg-elevated, #ffffff);
}
.ame-form-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12.5px;
  font-weight: 600;
  margin-bottom: 10px;
  color: var(--mc-text-primary, #101828);
}
.ame-form-error {
  margin-bottom: 10px;
  padding: 6px 10px;
  border-radius: 6px;
  font-size: 12px;
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
  border: 1px solid color-mix(in srgb, var(--mc-danger, #f04438) 28%, transparent);
}
.ame-form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.ame-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.ame-field label {
  font-size: 11.5px;
  color: var(--mc-text-secondary, #354052);
}
.ame-preset-row {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}
.ame-preset-chip {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 4px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  cursor: pointer;
}
.ame-preset-chip.active {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 40%, transparent);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.ame-caps-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 10px;
}
.ame-form-foot {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}
</style>
