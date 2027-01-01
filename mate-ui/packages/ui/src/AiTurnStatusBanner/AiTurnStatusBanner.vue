<template>
  <div class="ai-turn-banner" :class="`is-${status}`" role="status">
    <span class="ai-turn-banner__icon" aria-hidden="true">
      <CheckCircle2 v-if="status === 'completed'" :size="14" />
      <Square v-else-if="status === 'aborted'" :size="13" />
      <Clock v-else-if="status === 'waiting_approval'" :size="14" />
      <Gauge v-else-if="status === 'token_limit'" :size="14" />
      <AlertTriangle v-else :size="14" />
    </span>

    <span class="ai-turn-banner__text">{{ displayText }}</span>

    <div class="ai-turn-banner__actions">
      <button
        v-if="resumable && (status === 'aborted' || status === 'token_limit' || status === 'failed')"
        type="button"
        class="ai-turn-banner__btn is-primary"
        :disabled="busy"
        @click="emit('resume')"
      >
        <Play :size="12" /> 断点续跑
      </button>
      <button
        v-if="status === 'failed' || status === 'aborted'"
        type="button"
        class="ai-turn-banner__btn"
        :disabled="busy"
        @click="emit('retry')"
      >
        <RotateCcw :size="12" /> 重试
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { AlertTriangle, CheckCircle2, Clock, Gauge, Play, RotateCcw, Square } from 'lucide-vue-next'

export type AiTurnBannerStatus = 'completed' | 'aborted' | 'failed' | 'token_limit' | 'waiting_approval'

const props = withDefaults(
  defineProps<{
    status: AiTurnBannerStatus
    message?: string
    resumable?: boolean
    busy?: boolean
  }>(),
  {
    resumable: false,
    busy: false,
  },
)

const emit = defineEmits<{
  (e: 'resume'): void
  (e: 'retry'): void
}>()

const displayText = computed(() => {
  if (props.message) return props.message
  switch (props.status) {
    case 'completed': return '本轮已完成'
    case 'aborted': return '已中止生成（已保留当前输出片段）'
    case 'waiting_approval': return '等待人工审批确认后自动续跑'
    case 'token_limit': return '已达上下文 Token 上限，可继续断点续跑'
    case 'failed': return '本轮执行出现异常'
  }
})
</script>

<style scoped>
.ai-turn-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 11px;
  border-radius: var(--mc-radius);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  font-size: 12px;
  flex-wrap: wrap;
}

.ai-turn-banner.is-completed {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
  border-color: color-mix(in srgb, var(--mc-success) 28%, var(--mc-border));
}

.ai-turn-banner.is-aborted,
.ai-turn-banner.is-waiting_approval,
.ai-turn-banner.is-token_limit {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
  border-color: color-mix(in srgb, var(--mc-warning) 30%, var(--mc-border));
}

.ai-turn-banner.is-failed {
  background: var(--mc-danger-soft);
  color: var(--mc-danger-strong);
  border-color: color-mix(in srgb, var(--mc-danger) 30%, var(--mc-border));
}

.ai-turn-banner__icon {
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
}

.ai-turn-banner__text {
  flex: 1;
  min-width: 120px;
}

.ai-turn-banner__actions {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.ai-turn-banner__btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  border-radius: var(--mc-radius-sm);
  padding: 3px 9px;
  font-size: 11.5px;
  font-weight: 500;
  cursor: pointer;
}

.ai-turn-banner__btn.is-primary {
  border-color: var(--mc-primary);
  background: var(--mc-primary);
  color: var(--mc-btn-primary-text);
}

.ai-turn-banner__btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.ai-turn-banner__btn:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}
</style>
