<template>
  <span
    class="ai-connector-icon"
    :class="[`is-${size}`, { 'has-img': Boolean(resolvedSrc) }]"
    :style="!resolvedSrc ? { background: fallbackBg, color: '#fff' } : undefined"
    :title="label || kind"
  >
    <img v-if="resolvedSrc" :src="resolvedSrc" :alt="label || kind" loading="lazy" />
    <span v-else class="aci-monogram">{{ monogram }}</span>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    kind: string
    label?: string
    color?: string
    size?: 'xs' | 'sm' | 'md' | 'lg'
    resolveIcon?: (kind: string) => string
    resolveColor?: (kind: string) => string
  }>(),
  {
    label: '',
    color: '',
    size: 'md',
    resolveIcon: undefined,
    resolveColor: undefined,
  },
)

const resolvedSrc = computed(() => (props.resolveIcon ? props.resolveIcon(props.kind) : ''))
const fallbackBg = computed(() => {
  if (props.color) return props.color
  if (props.resolveColor) return props.resolveColor(props.kind)
  return '#155aef'
})
const monogram = computed(() => {
  const src = (props.label || props.kind || 'M').trim()
  const parts = src.split(/[-_\s]+/).filter(Boolean)
  if (parts.length >= 2 && /[a-z]/i.test(parts[0][0]) && /[a-z]/i.test(parts[1][0])) {
    return (parts[0][0] + parts[1][0]).toUpperCase()
  }
  return src.slice(0, 2).toUpperCase()
})
</script>

<style scoped>
.ai-connector-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  border-radius: 10px;
  font-weight: 700;
  letter-spacing: -0.02em;
  overflow: hidden;
  user-select: none;
}
.ai-connector-icon.has-img {
  background: var(--mc-logo-plate, #ffffff);
  border: 1px solid var(--mc-border, #eaecf0);
  padding: 5px;
}
.ai-connector-icon img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}
.ai-connector-icon.is-xs {
  width: 18px;
  height: 18px;
  border-radius: 5px;
  font-size: 9px;
}
.ai-connector-icon.is-xs.has-img {
  padding: 2px;
}
.ai-connector-icon.is-sm {
  width: 28px;
  height: 28px;
  border-radius: 7px;
  font-size: 11px;
}
.ai-connector-icon.is-sm.has-img {
  padding: 4px;
}
.ai-connector-icon.is-md {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  font-size: 13px;
}
.ai-connector-icon.is-lg {
  width: 46px;
  height: 46px;
  border-radius: 12px;
  font-size: 15px;
}
</style>
