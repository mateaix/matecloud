<template>
  <el-dialog
    :model-value="modelValue"
    title="全局对话与消息检索"
    width="620px"
    destroy-on-close
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
    @opened="focusInput"
  >
    <div class="ai-gsearch">
      <el-input
        ref="inputRef"
        :model-value="query"
        clearable
        placeholder="输入关键词检索会话标题、目标与历史消息（↑↓ 选择，Enter 跳转）..."
        @update:model-value="(val: string) => onInput(val || '')"
        @keydown="onKeydown"
      />

      <div v-loading="loading" class="ai-gsearch__list" role="listbox">
        <div v-if="!hits.length" class="ai-gsearch__empty">
          {{ query.trim() ? '未找到匹配的会话或消息' : '输入关键词可跨会话全文检索历史消息' }}
        </div>

        <button
          v-for="(hit, idx) in hits"
          :key="`${hit.taskId}-${hit.matchedStepId || 'title'}`"
          type="button"
          role="option"
          :aria-selected="activeIndex === idx"
          class="ai-gsearch__item"
          :class="{ 'is-active': activeIndex === idx }"
          @mouseenter="activeIndex = idx"
          @click="emit('select', hit)"
        >
          <div class="ai-gsearch__head">
            <strong class="ai-gsearch__title" v-html="highlightText(hit.taskTitle)" />
            <span class="ai-gsearch__meta">{{ hit.meta }}</span>
          </div>
          <p v-if="hit.snippet" class="ai-gsearch__snippet" v-html="highlightText(hit.snippet)" />
        </button>
      </div>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { escapeHtml } from '../markdown/render'

export interface AiSearchHitItem {
  taskId: string
  taskTitle: string
  meta: string
  matchedStepId?: string | null
  snippet?: string
}

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    query: string
    hits: AiSearchHitItem[]
    loading?: boolean
  }>(),
  {
    loading: false,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'update:query', value: string): void
  (e: 'select', hit: AiSearchHitItem): void
}>()

const inputRef = ref<{ focus?: () => void } | null>(null)
const activeIndex = ref(0)

watch(
  () => props.hits,
  () => {
    activeIndex.value = 0
  },
)

function focusInput() {
  inputRef.value?.focus?.()
}

function onInput(val: string) {
  activeIndex.value = 0
  emit('update:query', val)
}

function onKeydown(e: Event) {
  const kev = e as KeyboardEvent
  if (!props.hits.length) return
  if (kev.key === 'ArrowDown') {
    kev.preventDefault()
    activeIndex.value = (activeIndex.value + 1) % props.hits.length
  } else if (kev.key === 'ArrowUp') {
    kev.preventDefault()
    activeIndex.value = (activeIndex.value - 1 + props.hits.length) % props.hits.length
  } else if (kev.key === 'Enter') {
    kev.preventDefault()
    const hit = props.hits[activeIndex.value]
    if (hit) emit('select', hit)
  }
}

function highlightText(raw: string): string {
  const safe = escapeHtml(raw || '')
  const q = props.query.trim()
  if (!q) return safe
  const escapedQuery = escapeHtml(q).replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  try {
    return safe.replace(new RegExp(`(${escapedQuery})`, 'gi'), '<mark class="ai-gsearch__mark">$1</mark>')
  } catch {
    return safe
  }
}
</script>

<style scoped>
.ai-gsearch {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ai-gsearch__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 360px;
  overflow-y: auto;
}

.ai-gsearch__empty {
  padding: 28px 12px;
  text-align: center;
  font-size: 12.5px;
  color: var(--mc-text-muted);
}

.ai-gsearch__item {
  width: 100%;
  text-align: left;
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius);
  padding: 9px 11px;
  background: var(--mc-bg-soft);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.ai-gsearch__item.is-active,
.ai-gsearch__item:hover {
  border-color: var(--mc-primary);
  background: var(--mc-primary-light-5);
}

.ai-gsearch__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ai-gsearch__title {
  font-size: 13px;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-gsearch__meta {
  font-size: 11px;
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-gsearch__snippet {
  margin: 0;
  font-size: 12px;
  color: var(--mc-text-secondary);
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.ai-gsearch :deep(.ai-gsearch__mark) {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
  padding: 0 2px;
  border-radius: 3px;
}
</style>
