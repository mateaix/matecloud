<template>
  <el-tooltip :content="`上下文占用 ${used.toLocaleString()} / ${budget.toLocaleString()} tokens (${percent}%)`" placement="top">
    <div class="ctx-ring">
      <svg width="24" height="24" viewBox="0 0 24 24">
        <circle cx="12" cy="12" r="9" fill="none" stroke="var(--mc-border, #e2e8f0)" stroke-width="2.6" />
        <circle
          cx="12"
          cy="12"
          r="9"
          fill="none"
          :stroke="strokeColor"
          stroke-width="2.6"
          stroke-linecap="round"
          :stroke-dasharray="circumference"
          :stroke-dashoffset="dashOffset"
          transform="rotate(-90 12 12)"
        />
      </svg>
      <span class="ctx-label">{{ percent }}%</span>
    </div>
  </el-tooltip>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  used: number
  budget: number
}>()

const circumference = 2 * Math.PI * 9
const percent = computed(() => {
  if (!props.budget || props.budget <= 0) return 0
  return Math.min(100, Math.round((props.used / props.budget) * 100))
})
const dashOffset = computed(() => circumference * (1 - percent.value / 100))
const strokeColor = computed(() => {
  if (percent.value >= 80) return '#ef4444'
  if (percent.value >= 60) return '#f59e0b'
  return '#10b981'
})
</script>

<style scoped>
.ctx-ring {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}
.ctx-label {
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  color: var(--mc-text-muted, #64748b);
}
</style>
