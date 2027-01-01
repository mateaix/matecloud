<template>
  <el-tooltip :content="tooltipText" placement="top">
    <div class="ai-ctx-ring" role="meter" :aria-valuenow="percent" aria-valuemin="0" aria-valuemax="100">
      <svg width="24" height="24" viewBox="0 0 24 24" aria-hidden="true">
        <circle cx="12" cy="12" r="9" fill="none" stroke="var(--mc-border)" stroke-width="2.6" />
        <circle
          cx="12"
          cy="12"
          r="9"
          fill="none"
          :stroke="strokeVar"
          stroke-width="2.6"
          stroke-linecap="round"
          :stroke-dasharray="circumference"
          :stroke-dashoffset="dashOffset"
          transform="rotate(-90 12 12)"
        />
      </svg>
      <span class="ai-ctx-ring__label">{{ percent }}%</span>
    </div>
  </el-tooltip>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  used: number
  budget: number
  promptTokens?: number
  completionTokens?: number
}>()

const circumference = 2 * Math.PI * 9

const percent = computed(() => {
  if (!props.budget || props.budget <= 0) return 0
  return Math.min(100, Math.round((props.used / props.budget) * 100))
})

const dashOffset = computed(() => circumference * (1 - percent.value / 100))

const strokeVar = computed(() => {
  if (percent.value >= 80) return 'var(--mc-danger)'
  if (percent.value >= 60) return 'var(--mc-warning)'
  return 'var(--mc-success)'
})

const tooltipText = computed(() => {
  const base = `上下文窗口占用 ${props.used.toLocaleString()} / ${props.budget.toLocaleString()} tokens (${percent.value}%)`
  if (props.promptTokens != null || props.completionTokens != null) {
    return `${base} · 输入 ${(props.promptTokens ?? 0).toLocaleString()} / 输出 ${(props.completionTokens ?? 0).toLocaleString()}`
  }
  return base
})
</script>

<style scoped>
.ai-ctx-ring {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.ai-ctx-ring__label {
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  color: var(--mc-text-muted);
}
</style>
