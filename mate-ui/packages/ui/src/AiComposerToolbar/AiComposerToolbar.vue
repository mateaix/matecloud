<template>
  <div class="ai-comp-bar">
    <div class="ai-comp-bar__left">
      <slot name="left" />
    </div>

    <div class="ai-comp-bar__right">
      <slot name="right-prefix" />
      <AiContextWindowRing
        v-if="showContextRing && (tokensUsed > 0 || alwaysShowContextRing)"
        :used="tokensUsed"
        :budget="tokenBudget"
      />

      <button
        v-if="showNewSession"
        type="button"
        class="ai-comp-bar__icon-btn"
        title="新会话"
        aria-label="新会话"
        @click="emit('new-session')"
      >
        <MessageSquarePlus :size="16" />
      </button>

      <template v-if="busy">
        <button
          v-if="hasDraft"
          type="button"
          class="ai-comp-bar__stop-mini"
          title="停止生成"
          aria-label="停止生成"
          @click="emit('stop')"
        >
          <Square :size="11" />
        </button>
        <button
          v-if="hasDraft"
          type="button"
          class="ai-comp-bar__circle is-primary"
          :disabled="disabled"
          title="加入发送队列"
          aria-label="加入发送队列"
          @click="emit('send')"
        >
          <ArrowUp :size="16" />
        </button>
        <button
          v-else
          type="button"
          class="ai-comp-bar__circle is-stop"
          title="停止生成"
          aria-label="停止生成"
          @click="emit('stop')"
        >
          <Square :size="12" fill="currentColor" />
        </button>
      </template>

      <button
        v-else
        type="button"
        class="ai-comp-bar__circle is-primary"
        :disabled="disabled || !hasDraft"
        title="发送消息 (Enter)"
        aria-label="发送消息"
        @click="emit('send')"
      >
        <ArrowUp :size="16" />
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ArrowUp, MessageSquarePlus, Square } from 'lucide-vue-next'
import AiContextWindowRing from '../AiContextWindowRing/AiContextWindowRing.vue'

withDefaults(
  defineProps<{
    busy?: boolean
    hasDraft?: boolean
    disabled?: boolean
    showContextRing?: boolean
    alwaysShowContextRing?: boolean
    showNewSession?: boolean
    tokensUsed?: number
    tokenBudget?: number
  }>(),
  {
    busy: false,
    hasDraft: false,
    disabled: false,
    showContextRing: true,
    alwaysShowContextRing: false,
    showNewSession: false,
    tokensUsed: 0,
    tokenBudget: 128000,
  },
)

const emit = defineEmits<{
  (e: 'send'): void
  (e: 'stop'): void
  (e: 'new-session'): void
}>()
</script>

<style scoped>
.ai-comp-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ai-comp-bar__left,
.ai-comp-bar__right {
  display: flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
}

.ai-comp-bar__left {
  flex-wrap: wrap;
}

.ai-comp-bar__right {
  flex-shrink: 0;
  gap: 6px;
}

.ai-comp-bar__icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
  transition: background 0.14s ease, color 0.14s ease;
}

.ai-comp-bar__icon-btn:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.ai-comp-bar__circle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: none;
  border-radius: 999px;
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.15s ease, transform 0.12s ease, opacity 0.15s ease;
}

.ai-comp-bar__circle.is-primary {
  background: var(--mc-primary);
  color: var(--mc-btn-primary-text);
}

.ai-comp-bar__circle.is-primary:hover:not(:disabled) {
  background: var(--mc-primary-hover);
  transform: translateY(-1px);
}

.ai-comp-bar__circle.is-primary:disabled {
  background: var(--mc-fill-hover);
  color: var(--mc-text-disabled);
  cursor: not-allowed;
}

.ai-comp-bar__circle.is-stop {
  background: var(--mc-text-primary);
  color: var(--mc-bg-elevated);
}

.ai-comp-bar__circle.is-stop:hover {
  opacity: 0.88;
}

.ai-comp-bar__stop-mini {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: 1px solid var(--mc-border);
  border-radius: 999px;
  background: var(--mc-bg-soft);
  color: var(--mc-danger-strong);
  cursor: pointer;
}

.ai-comp-bar__stop-mini:hover {
  border-color: var(--mc-danger);
  background: var(--mc-danger-soft);
}

.ai-comp-bar__circle:focus-visible,
.ai-comp-bar__icon-btn:focus-visible,
.ai-comp-bar__stop-mini:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 2px;
}
</style>
