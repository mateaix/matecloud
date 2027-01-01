<template>
  <div class="ai-comp-bar">
    <div class="ai-comp-bar__left">
      <slot name="left" />
    </div>

    <div class="ai-comp-bar__right">
      <slot name="right-prefix" />
      <AiContextWindowRing
        v-if="showContextRing"
        :used="tokensUsed"
        :budget="tokenBudget"
      />

      <button
        v-if="busy"
        type="button"
        class="ai-comp-bar__btn is-stop"
        aria-label="停止生成"
        @click="emit('stop')"
      >
        <Square :size="12" /> 停止
      </button>

      <button
        v-if="!busy || hasDraft"
        type="button"
        class="ai-comp-bar__btn is-primary"
        :disabled="disabled || (!hasDraft && !busy)"
        :aria-label="busy ? '加入排队' : '发送消息'"
        @click="emit('send')"
      >
        <Send :size="13" />
        <span>{{ busy ? '排队' : '发送' }}</span>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Send, Square } from 'lucide-vue-next'
import AiContextWindowRing from '../AiContextWindowRing/AiContextWindowRing.vue'

withDefaults(
  defineProps<{
    busy?: boolean
    hasDraft?: boolean
    disabled?: boolean
    showContextRing?: boolean
    tokensUsed?: number
    tokenBudget?: number
  }>(),
  {
    busy: false,
    hasDraft: false,
    disabled: false,
    showContextRing: true,
    tokensUsed: 0,
    tokenBudget: 128000,
  },
)

const emit = defineEmits<{
  (e: 'send'): void
  (e: 'stop'): void
}>()
</script>

<style scoped>
.ai-comp-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.ai-comp-bar__left,
.ai-comp-bar__right {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.ai-comp-bar__btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 11px;
  border-radius: var(--mc-radius);
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  transition: background 0.14s ease, border-color 0.14s ease, opacity 0.14s ease;
}

.ai-comp-bar__btn.is-primary {
  border-color: var(--mc-primary);
  background: var(--mc-primary);
  color: var(--mc-btn-primary-text);
}

.ai-comp-bar__btn.is-primary:hover:not(:disabled) {
  background: var(--mc-primary-hover);
  border-color: var(--mc-primary-hover);
}

.ai-comp-bar__btn.is-stop {
  border-color: color-mix(in srgb, var(--mc-danger) 40%, var(--mc-border));
  background: var(--mc-danger-soft);
  color: var(--mc-danger-strong);
}

.ai-comp-bar__btn:disabled {
  opacity: 0.48;
  cursor: not-allowed;
}

.ai-comp-bar__btn:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}
</style>
