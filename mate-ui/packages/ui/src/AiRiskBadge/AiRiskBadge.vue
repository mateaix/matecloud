<template>
  <span class="ai-risk-badge" :class="[toneClass, { 'is-compact': compact }]" :title="tooltipText">
    <ShieldCheck v-if="normalized === 'L0'" :size="compact ? 11 : 12" />
    <ShieldAlert v-else-if="normalized === 'L1'" :size="compact ? 11 : 12" />
    <ShieldOff v-else :size="compact ? 11 : 12" />
    <span>{{ label }}</span>
    <span v-if="requiresRollback && !compact" class="arb-rb">· 强制回滚</span>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { ShieldAlert, ShieldCheck, ShieldOff } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    level: 'L0' | 'L1' | 'L2' | string
    hitlPolicy?: string
    requiresRollback?: boolean
    compact?: boolean
  }>(),
  {
    compact: false,
    requiresRollback: false,
  },
)

const normalized = computed(() => (props.level || 'L0').toUpperCase())

const toneClass = computed(() => {
  if (normalized.value === 'L2') return 'is-l2'
  if (normalized.value === 'L1') return 'is-l1'
  return 'is-l0'
})

const label = computed(() => {
  if (props.compact) return normalized.value
  if (normalized.value === 'L2') return 'L2 高危需审'
  if (normalized.value === 'L1') return 'L1 预演可控'
  return 'L0 只读安全'
})

const tooltipText = computed(() => {
  const parts = [label.value]
  if (props.hitlPolicy) parts.push(`HITL: ${props.hitlPolicy}`)
  if (props.requiresRollback) parts.push('执行前必须附带回滚预案')
  return parts.join(' | ')
})
</script>

<style scoped>
.ai-risk-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 7px;
  border-radius: 6px;
  font-size: 11px;
  font-weight: 600;
  white-space: nowrap;
  border: 1px solid transparent;
}
.ai-risk-badge.is-compact {
  padding: 1px 5px;
  font-size: 10.5px;
}
.is-l0 {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  border-color: color-mix(in srgb, var(--mc-success, #17b26a) 28%, transparent);
}
.is-l1 {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
  border-color: color-mix(in srgb, var(--mc-warning, #f79009) 30%, transparent);
}
.is-l2 {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
  border-color: color-mix(in srgb, var(--mc-danger, #f04438) 30%, transparent);
}
.arb-rb {
  font-weight: 500;
  opacity: 0.9;
}
</style>
