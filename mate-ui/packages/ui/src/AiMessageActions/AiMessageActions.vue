<template>
  <div class="ai-msg-actions" :class="`is-${role}`">
    <div v-if="role === 'assistant'" class="ama-meta">
      <template v-if="modelLabel">
        <img v-if="providerLogo" :src="providerLogo" class="ama-logo" alt="" />
        <span class="ama-chip" :class="{ warn: isFallback }">{{ modelLabel }}</span>
      </template>
      <span v-if="latencyMs && latencyMs > 0">{{ latencyMs }}ms</span>
      <span v-if="tokens && tokens > 0">{{ tokens }} tok</span>
    </div>
    <div class="ama-btns">
      <button type="button" class="ama-btn" aria-label="复制内容" @click="emit('copy')">
        <Copy :size="12" /> 复制
      </button>
      <button v-if="role === 'user'" type="button" class="ama-btn" :disabled="busy" aria-label="编辑并重发" @click="emit('edit')">
        <Pencil :size="12" /> 编辑
      </button>
      <button v-if="role === 'assistant'" type="button" class="ama-btn" :disabled="busy" aria-label="重新生成" @click="emit('regenerate')">
        <RotateCcw :size="12" /> 重试
      </button>
      <button v-if="role === 'assistant'" type="button" class="ama-btn" aria-label="存为记忆" @click="emit('save-memory')">
        <BookmarkPlus :size="12" /> 存记忆
      </button>
      <button v-if="showFork" type="button" class="ama-btn" :disabled="busy" aria-label="从此消息分叉新会话" @click="emit('fork')">
        <GitBranch :size="12" /> 分叉
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { BookmarkPlus, Copy, GitBranch, Pencil, RotateCcw } from 'lucide-vue-next'

withDefaults(
  defineProps<{
    role: 'user' | 'assistant'
    modelLabel?: string
    providerLogo?: string
    tokens?: number
    latencyMs?: number
    isFallback?: boolean
    busy?: boolean
    showFork?: boolean
  }>(),
  {
    isFallback: false,
    busy: false,
    showFork: true,
  },
)

const emit = defineEmits<{
  (e: 'copy'): void
  (e: 'edit'): void
  (e: 'regenerate'): void
  (e: 'fork'): void
  (e: 'save-memory'): void
}>()
</script>

<style scoped>
.ai-msg-actions {
  margin-top: 7px;
  padding-top: 6px;
  border-top: 1px dashed var(--mc-divider-regular, rgb(16 24 40 / 0.08));
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.ai-msg-actions.is-user {
  justify-content: flex-end;
  border-top-color: color-mix(in srgb, var(--mc-primary, #155aef) 22%, transparent);
}
.ama-meta,
.ama-btns {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.ama-logo {
  width: 13px;
  height: 13px;
  object-fit: contain;
  border-radius: 3px;
  background: var(--mc-logo-plate, #fff);
  padding: 1px;
}
.ama-chip {
  font-family: ui-monospace, monospace;
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-bg-elevated, #ffffff);
  border: 1px solid var(--mc-border, #eaecf0);
  color: var(--mc-text-secondary, #354052);
}
.ama-chip.warn {
  background: var(--mc-warning-soft, #fffaeb);
  border-color: color-mix(in srgb, var(--mc-warning, #f79009) 35%, transparent);
  color: var(--mc-warning-strong, #b54708);
}
.ama-btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  border: none;
  background: transparent;
  color: var(--mc-text-muted, #676f83);
  cursor: pointer;
  font-size: 11px;
  padding: 2px 6px;
  border-radius: 5px;
}
.ama-btn:hover:not(:disabled) {
  background: var(--mc-state-hover, rgb(200 206 218 / 0.2));
  color: var(--mc-primary, #155aef);
}
.ama-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}
</style>
