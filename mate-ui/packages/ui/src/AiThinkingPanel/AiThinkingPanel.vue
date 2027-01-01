<template>
  <div class="ai-thinking" :class="{ 'is-open': expanded, 'is-streaming': streaming }">
    <button
      type="button"
      class="ai-thinking__head"
      :aria-expanded="expanded"
      @click="toggle"
      @keydown.enter.prevent="toggle"
      @keydown.space.prevent="toggle"
    >
      <span class="ai-thinking__icon" :class="{ 'is-spin': streaming }">
        <LoaderCircle v-if="streaming" :size="13" />
        <Brain v-else :size="13" />
      </span>
      <span class="ai-thinking__title">{{ streaming ? '深度思考中…' : '已深度思考' }}</span>
      <span v-if="elapsedLabel" class="ai-thinking__time">{{ elapsedLabel }}</span>
      <span v-if="!expanded && previewLine" class="ai-thinking__preview">{{ previewLine }}</span>
      <ChevronRight :size="13" class="ai-thinking__chev" :class="{ 'is-open': expanded }" />
    </button>

    <div v-if="expanded" class="ai-thinking__rail">
      <div class="ai-thinking__body markdown-body" v-html="renderedHtml" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { Brain, ChevronRight, LoaderCircle } from 'lucide-vue-next'
import { renderMarkdown } from '../markdown/render'

const props = withDefaults(
  defineProps<{
    text: string
    model?: string
    streaming?: boolean
    elapsedMs?: number
    defaultExpanded?: boolean
    autoCollapseOnFinish?: boolean
  }>(),
  {
    streaming: false,
    defaultExpanded: false,
    autoCollapseOnFinish: true,
  },
)

const expanded = ref(props.defaultExpanded || props.streaming)
const localElapsedMs = ref(props.elapsedMs ?? 0)
let timer: ReturnType<typeof setInterval> | null = null
let startedAt = 0

function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

function startTimer() {
  stopTimer()
  startedAt = Date.now() - (props.elapsedMs ?? 0)
  timer = setInterval(() => {
    localElapsedMs.value = Math.max(0, Date.now() - startedAt)
  }, 100)
}

watch(
  () => props.streaming,
  (isLive, wasLive) => {
    if (isLive) {
      expanded.value = true
      startTimer()
    } else {
      stopTimer()
      if (props.elapsedMs != null) {
        localElapsedMs.value = props.elapsedMs
      }
      if (wasLive && props.autoCollapseOnFinish) {
        expanded.value = false
      }
    }
  },
  { immediate: true },
)

watch(
  () => props.elapsedMs,
  (val) => {
    if (val != null && !props.streaming) {
      localElapsedMs.value = val
    }
  },
)

const elapsedLabel = computed(() => {
  const ms = props.streaming ? localElapsedMs.value : (props.elapsedMs ?? localElapsedMs.value)
  if (!ms || ms <= 0) return ''
  return ms < 1000 ? `${Math.round(ms)}ms` : `${(ms / 1000).toFixed(1)}s`
})

const previewLine = computed(() => {
  const lines = props.text.split(/\r?\n/)
  for (const raw of lines) {
    const clean = raw.replace(/^\s*(?:>+|#+|[-*+]|\d+\.)\s+/, '').replace(/\*\*/g, '').trim()
    if (clean) return clean.slice(0, 72)
  }
  return ''
})

const renderedHtml = computed(() => renderMarkdown(props.text, { fast: props.streaming }))

function toggle() {
  expanded.value = !expanded.value
}

onBeforeUnmount(stopTimer)
</script>

<style scoped>
.ai-thinking {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-width: 100%;
}

.ai-thinking__head {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  max-width: 100%;
  padding: 3px 6px;
  margin-left: -6px;
  border: none;
  border-radius: var(--mc-radius-sm);
  background: transparent;
  cursor: pointer;
  font-size: 12.5px;
  color: var(--mc-text-muted);
  text-align: left;
  transition: background 0.14s ease, color 0.14s ease;
}

.ai-thinking__head:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-secondary);
}

.ai-thinking__head:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}

.ai-thinking__icon {
  display: inline-flex;
  align-items: center;
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-thinking.is-streaming .ai-thinking__icon {
  color: var(--mc-primary);
}

.ai-thinking__icon.is-spin {
  animation: ai-think-spin 1s linear infinite;
}

.ai-thinking__title {
  font-weight: 500;
  color: var(--mc-text-secondary);
  flex-shrink: 0;
}

.ai-thinking__time {
  font-size: 11.5px;
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

.ai-thinking__preview {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  color: var(--mc-text-disabled);
}

.ai-thinking__chev {
  color: var(--mc-text-muted);
  transition: transform 0.16s ease;
  flex-shrink: 0;
}

.ai-thinking__chev.is-open {
  transform: rotate(90deg);
}

.ai-thinking__rail {
  margin-left: 6px;
  padding-left: 12px;
  border-left: 2px solid var(--mc-border-hover);
}

.ai-thinking__body {
  padding: 2px 0 4px;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--mc-text-muted);
  max-height: 240px;
  overflow-y: auto;
}

@keyframes ai-think-spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
</style>
