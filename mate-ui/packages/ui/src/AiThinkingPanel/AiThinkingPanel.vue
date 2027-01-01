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
      <span class="ai-thinking__title">{{ streaming ? '深度思考中…' : '深度思考过程' }}</span>
      <span v-if="model" class="ai-thinking__model">{{ model }}</span>
      <span v-if="!expanded && previewLine" class="ai-thinking__preview">{{ previewLine }}</span>
      <span class="ai-thinking__meta">
        <span v-if="elapsedLabel" class="ai-thinking__time">{{ elapsedLabel }}</span>
        <span class="ai-thinking__len">{{ text.length }} 字</span>
      </span>
      <ChevronDown :size="13" class="ai-thinking__chev" :class="{ 'is-rot': expanded }" />
    </button>

    <div v-if="expanded" class="ai-thinking__body markdown-body" v-html="renderedHtml" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { Brain, ChevronDown, LoaderCircle } from 'lucide-vue-next'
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
    if (clean) return clean.slice(0, 80)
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
  border: 1px dashed var(--mc-border-hover);
  border-radius: var(--mc-radius);
  background: var(--mc-bg-soft);
  overflow: hidden;
  max-width: 100%;
}

.ai-thinking.is-streaming {
  border-color: var(--mc-primary-light-3);
  background: color-mix(in srgb, var(--mc-primary-light-5) 55%, var(--mc-bg-soft));
}

.ai-thinking__head {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  color: var(--mc-text-secondary);
  text-align: left;
  transition: background 0.15s ease;
}

.ai-thinking__head:hover {
  background: var(--mc-state-hover);
}

.ai-thinking__head:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: -2px;
}

.ai-thinking__icon {
  display: inline-flex;
  align-items: center;
  color: var(--mc-primary);
  flex-shrink: 0;
}

.ai-thinking__icon.is-spin {
  animation: ai-think-spin 1s linear infinite;
}

.ai-thinking__title {
  font-weight: 600;
  color: var(--mc-text-primary);
  flex-shrink: 0;
}

.ai-thinking__model {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-fill);
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-thinking__preview {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 11.5px;
  color: var(--mc-text-muted);
}

.ai-thinking__meta {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  font-size: 11px;
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
}

.ai-thinking__chev {
  color: var(--mc-text-muted);
  transition: transform 0.16s ease;
  flex-shrink: 0;
}

.ai-thinking__chev.is-rot {
  transform: rotate(180deg);
}

.ai-thinking__body {
  padding: 8px 12px 10px;
  border-top: 1px dashed var(--mc-divider-regular);
  font-size: 12px;
  line-height: 1.55;
  color: var(--mc-text-secondary);
  max-height: 280px;
  overflow-y: auto;
}

@keyframes ai-think-spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
</style>
