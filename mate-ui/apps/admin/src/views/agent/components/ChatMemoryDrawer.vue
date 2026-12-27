<template>
  <MateDrawer
    :model-value="modelValue"
    :title="`记忆库 · ${agentCode || '全局'}`"
    size="560px"
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
  >
    <div v-if="stats" class="cmd-stats">
      <div class="cmd-stat"><span>总数</span><strong>{{ stats.total }}</strong></div>
      <div class="cmd-stat"><span>置顶</span><strong>{{ stats.pinnedCount }}</strong></div>
      <div class="cmd-stat"><span>累计召回</span><strong>{{ stats.totalRecalls }}</strong></div>
      <div class="cmd-stat" :class="{ warn: stats.duplicateCandidateCount > 0 }">
        <span>重复候选</span><strong>{{ stats.duplicateCandidateCount }}</strong>
      </div>
    </div>

    <div class="cmd-toolbar">
      <el-input
        v-model="recallQuery"
        size="small"
        clearable
        placeholder="输入关键词测试召回..."
        style="flex: 1"
        @keydown.enter="runRecall"
      />
      <el-button size="small" @click="runRecall">召回</el-button>
      <el-button size="small" type="warning" plain @click="runDedup">去重</el-button>
      <el-button size="small" type="primary" @click="startCreate">新增</el-button>
    </div>

    <div class="cmd-tiers">
      <button
        v-for="t in TIERS"
        :key="t.key"
        type="button"
        class="cmd-tier-btn"
        :class="{ active: activeTier === t.key }"
        @click="activeTier = t.key"
      >
        {{ t.label }}
      </button>
    </div>

    <AiMemoryStrip
      v-if="recallHits.length"
      :hits="recallHits"
      :show-inspect="false"
      summary="召回命中结果"
      style="margin-bottom: 10px"
    />

    <div v-if="formOpen" class="cmd-form">
      <div class="cmd-form-head">
        <strong>{{ editingId ? '编辑记忆' : '新增长期记忆' }}</strong>
        <el-button size="small" link @click="formOpen = false">取消</el-button>
      </div>
      <el-form :model="form" label-position="top" size="small">
        <div class="cmd-two-col">
          <el-form-item label="层级">
            <el-select v-model="form.tier" style="width: 100%">
              <el-option label="规程 (PROCEDURAL)" value="PROCEDURAL" />
              <el-option label="语义 (SEMANTIC)" value="SEMANTIC" />
              <el-option label="事件 (EPISODIC)" value="EPISODIC" />
            </el-select>
          </el-form-item>
          <el-form-item label="重要度 (1-10)">
            <el-input-number v-model="form.importance" :min="1" :max="10" style="width: 100%" />
          </el-form-item>
        </div>
        <el-form-item label="标题" required>
          <el-input v-model="form.title" placeholder="简洁概括记忆主题" />
        </el-form-item>
        <el-form-item label="内容" required>
          <el-input v-model="form.content" type="textarea" :rows="3" placeholder="具体规则、事实或排障经验..." />
        </el-form-item>
        <el-form-item label="标签（逗号分隔）">
          <el-input v-model="form.tags" placeholder="gateway,timeout,chat" />
        </el-form-item>
        <el-button type="primary" size="small" :loading="saving" @click="saveMemory">保存记忆</el-button>
      </el-form>
    </div>

    <div class="cmd-list">
      <AiMemoryCard
        v-for="m in filteredMemories"
        :key="m.id"
        :memory="m"
        @pin="onPin"
        @edit="startEdit"
        @delete="onDelete"
      />
      <div v-if="!filteredMemories.length" class="cmd-empty">当前筛选下暂无记忆</div>
    </div>
  </MateDrawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { AiMemoryCard, AiMemoryStrip, MateDrawer, MateMessage, type AiMemoryCardItem } from '@matecloud/ui'
import {
  agentApi,
  type AgentMemoryView,
  type MemoryRecallHit,
  type MemoryStatsView,
  type MemoryTier,
} from '@matecloud/core'

const TIERS: Array<{ key: 'ALL' | MemoryTier; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'PROCEDURAL', label: '规程' },
  { key: 'SEMANTIC', label: '语义' },
  { key: 'EPISODIC', label: '事件' },
]

const props = defineProps<{
  modelValue: boolean
  agentCode: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'changed'): void
}>()

const memories = ref<AgentMemoryView[]>([])
const stats = ref<MemoryStatsView | null>(null)
const activeTier = ref<'ALL' | MemoryTier>('ALL')
const recallQuery = ref('')
const recallHits = ref<MemoryRecallHit[]>([])
const formOpen = ref(false)
const editingId = ref<string | null>(null)
const saving = ref(false)

const form = reactive({
  tier: 'SEMANTIC' as MemoryTier,
  title: '',
  content: '',
  tags: '',
  importance: 7,
})

const filteredMemories = computed(() =>
  activeTier.value === 'ALL'
    ? memories.value
    : memories.value.filter((m) => m.tier === activeTier.value),
)

async function loadData() {
  const code = props.agentCode || undefined
  const [listRes, statsRes] = await Promise.all([
    agentApi.listMemories(code ? { agentCode: code } : undefined).catch(() => ({ data: [] as AgentMemoryView[] })),
    agentApi.getMemoryStats(code).catch(() => ({ data: null as MemoryStatsView | null })),
  ])
  memories.value = listRes.data || []
  stats.value = statsRes.data || null
}

watch(
  () => [props.modelValue, props.agentCode],
  ([open]) => {
    if (open) {
      recallHits.value = []
      void loadData()
    }
  },
)

async function runRecall() {
  if (!recallQuery.value.trim()) {
    recallHits.value = []
    return
  }
  const res = await agentApi.recallMemories({
    agentCode: props.agentCode || undefined,
    query: recallQuery.value.trim(),
    topK: 5,
  })
  recallHits.value = res.data || []
}

async function runDedup() {
  const res = await agentApi.dedupMemories(props.agentCode || undefined)
  MateMessage.success(`扫描 ${res.data.scanned} 条，已清理重复 ${res.data.removed} 条`)
  await loadData()
  emit('changed')
}

function startCreate() {
  editingId.value = null
  Object.assign(form, { tier: 'SEMANTIC', title: '', content: '', tags: '', importance: 7 })
  formOpen.value = true
}

function startEdit(m: AiMemoryCardItem) {
  editingId.value = m.id
  Object.assign(form, {
    tier: (m.tier || 'SEMANTIC') as MemoryTier,
    title: m.title,
    content: m.content,
    tags: m.tags || '',
    importance: m.importance || 7,
  })
  formOpen.value = true
}

async function saveMemory() {
  if (!form.title.trim() || !form.content.trim()) {
    MateMessage.warning('请填写标题和内容')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await agentApi.updateMemory(editingId.value, { ...form })
      MateMessage.success('记忆已更新')
    } else {
      await agentApi.createMemory({
        agentCode: props.agentCode || '*',
        ...form,
      })
      MateMessage.success('记忆已保存')
    }
    formOpen.value = false
    await loadData()
    emit('changed')
  } finally {
    saving.value = false
  }
}

async function onPin(m: AiMemoryCardItem) {
  await agentApi.pinMemory(m.id, m.pinned !== 1)
  await loadData()
  emit('changed')
}

async function onDelete(m: AiMemoryCardItem) {
  await agentApi.deleteMemory(m.id)
  MateMessage.success('记忆已删除')
  await loadData()
  emit('changed')
}
</script>

<style scoped>
.cmd-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-bottom: 12px;
}
.cmd-stat {
  padding: 8px 10px;
  border-radius: 8px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.cmd-stat strong {
  font-size: 16px;
  color: var(--mc-text-primary, #101828);
}
.cmd-stat.warn strong {
  color: var(--mc-warning-strong, #b54708);
}
.cmd-toolbar {
  display: flex;
  gap: 6px;
  margin-bottom: 10px;
  align-items: center;
}
.cmd-tiers {
  display: flex;
  gap: 6px;
  margin-bottom: 10px;
}
.cmd-tier-btn {
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border-radius: 999px;
  padding: 3px 10px;
  font-size: 11.5px;
  cursor: pointer;
}
.cmd-tier-btn.active {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: var(--mc-primary, #155aef);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.cmd-form {
  padding: 12px;
  border-radius: 10px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  margin-bottom: 12px;
}
.cmd-form-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
  font-size: 13px;
}
.cmd-two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.cmd-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.cmd-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 12.5px;
}
</style>
