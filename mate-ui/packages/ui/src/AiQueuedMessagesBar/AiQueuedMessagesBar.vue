<template>
  <div v-if="items.length" class="ai-queue" role="region" aria-label="排队消息列表">
    <div class="ai-queue__head">
      <span>已排队 {{ items.length }} 条消息，将在当前回合完成后自动发送</span>
      <button type="button" class="ai-queue__clear" @click="emit('clear')">清空队列</button>
    </div>

    <div class="ai-queue__list">
      <div v-for="(item, idx) in items" :key="item.id" class="ai-queue__item">
        <span class="ai-queue__idx">#{{ idx + 1 }}</span>
        <button
          type="button"
          class="ai-queue__text"
          title="点击撤回输入框继续编辑"
          @click="emit('reclaim', item.id)"
        >
          {{ item.text }}
        </button>

        <div class="ai-queue__ops">
          <button
            type="button"
            class="ai-queue__btn"
            :disabled="idx === 0"
            aria-label="上移"
            @click="emit('reorder', idx, idx - 1)"
          >
            <ArrowUp :size="11" />
          </button>
          <button
            type="button"
            class="ai-queue__btn"
            :disabled="idx === items.length - 1"
            aria-label="下移"
            @click="emit('reorder', idx, idx + 1)"
          >
            <ArrowDown :size="11" />
          </button>
          <button
            type="button"
            class="ai-queue__btn"
            aria-label="编辑"
            @click="emit('reclaim', item.id)"
          >
            <Pencil :size="11" />
          </button>
          <button
            type="button"
            class="ai-queue__btn is-danger"
            aria-label="移除排队消息"
            @click="emit('remove', item.id)"
          >
            <X :size="11" />
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ArrowDown, ArrowUp, Pencil, X } from 'lucide-vue-next'

export interface AiQueuedItem {
  id: string
  text: string
}

defineProps<{
  items: AiQueuedItem[]
}>()

const emit = defineEmits<{
  (e: 'reorder', fromIdx: number, toIdx: number): void
  (e: 'reclaim', id: string): void
  (e: 'remove', id: string): void
  (e: 'clear'): void
}>()
</script>

<style scoped>
.ai-queue {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 7px 10px;
  border-radius: var(--mc-radius);
  border: 1px solid color-mix(in srgb, var(--mc-warning) 30%, var(--mc-border));
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
  font-size: 11.5px;
}

.ai-queue__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ai-queue__clear {
  border: none;
  background: transparent;
  color: inherit;
  font-size: 11px;
  text-decoration: underline;
  cursor: pointer;
}

.ai-queue__list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.ai-queue__item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 7px;
  border-radius: var(--mc-radius-sm);
  background: var(--mc-bg-elevated);
  border: 1px solid var(--mc-border);
  color: var(--mc-text-primary);
}

.ai-queue__idx {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-queue__text {
  flex: 1;
  min-width: 0;
  border: none;
  background: transparent;
  padding: 0;
  text-align: left;
  font-size: 12px;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: pointer;
}

.ai-queue__ops {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.ai-queue__btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
}

.ai-queue__btn:hover:not(:disabled) {
  background: var(--mc-state-hover);
  color: var(--mc-primary);
}

.ai-queue__btn.is-danger:hover:not(:disabled) {
  color: var(--mc-danger);
}

.ai-queue__btn:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}
</style>
