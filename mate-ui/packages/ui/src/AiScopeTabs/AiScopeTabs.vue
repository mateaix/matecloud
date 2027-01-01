<template>
  <div class="ai-scope-tabs" role="tablist" aria-label="会话范围切换" @keydown="onKeydown">
    <button
      v-for="(tab, idx) in tabs"
      :key="tab.key"
      :ref="(el) => setBtnRef(el, idx)"
      type="button"
      role="tab"
      :aria-selected="modelValue === tab.key"
      :tabindex="modelValue === tab.key ? 0 : -1"
      class="ai-scope-tabs__item"
      :class="{ 'is-active': modelValue === tab.key }"
      @click="emit('update:modelValue', tab.key)"
    >
      <span>{{ tab.label }}</span>
      <span v-if="tab.count != null && tab.count > 0" class="ai-scope-tabs__count">
        {{ tab.count }}
      </span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'

export interface AiScopeTabOption<T extends string = string> {
  key: T
  label: string
  count?: number
}

const props = defineProps<{
  modelValue: string
  tabs: AiScopeTabOption[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
}>()

const btnRefs = ref<HTMLButtonElement[]>([])

function setBtnRef(el: unknown, idx: number) {
  if (el instanceof HTMLButtonElement) {
    btnRefs.value[idx] = el
  }
}

function onKeydown(e: KeyboardEvent) {
  const idx = props.tabs.findIndex((t) => t.key === props.modelValue)
  if (idx < 0) return
  if (e.key === 'ArrowRight') {
    e.preventDefault()
    const next = (idx + 1) % props.tabs.length
    emit('update:modelValue', props.tabs[next].key)
    btnRefs.value[next]?.focus()
  } else if (e.key === 'ArrowLeft') {
    e.preventDefault()
    const prev = (idx - 1 + props.tabs.length) % props.tabs.length
    emit('update:modelValue', props.tabs[prev].key)
    btnRefs.value[prev]?.focus()
  }
}
</script>

<style scoped>
.ai-scope-tabs {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: 1fr;
  gap: 3px;
  padding: 3px;
  border-radius: var(--mc-radius);
  background: var(--mc-fill);
}

.ai-scope-tabs__item {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 3px;
  border: none;
  background: transparent;
  padding: 5px 4px;
  border-radius: var(--mc-radius-sm);
  font-size: 11.5px;
  color: var(--mc-text-secondary);
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.14s ease, color 0.14s ease;
}

.ai-scope-tabs__item:hover {
  color: var(--mc-text-primary);
}

.ai-scope-tabs__item.is-active {
  background: var(--mc-bg-elevated);
  color: var(--mc-primary);
  font-weight: 600;
  box-shadow: var(--mc-shadow);
}

.ai-scope-tabs__item:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: -1px;
}

.ai-scope-tabs__count {
  font-size: 10px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--mc-fill-hover);
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
}

.ai-scope-tabs__item.is-active .ai-scope-tabs__count {
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}
</style>
