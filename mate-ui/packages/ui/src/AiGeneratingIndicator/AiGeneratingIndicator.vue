<template>
  <div class="ai-gen-indicator">
    <AiStatusDot state="streaming" />
    <span class="agi-stage">{{ stage }}</span>
    <span v-if="modelLabel" class="agi-model">{{ modelLabel }}</span>
    <span class="agi-timer">{{ elapsedText }}</span>
    <button v-if="cancellable" type="button" class="agi-stop" @click="emit('cancel')">
      停止
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AiStatusDot from '../AiStatusDot/AiStatusDot.vue'

withDefaults(
  defineProps<{
    stage?: string
    modelLabel?: string
    cancellable?: boolean
  }>(),
  {
    stage: '正在思考并生成回复...',
    cancellable: true,
  },
)

const emit = defineEmits<{
  (e: 'cancel'): void
}>()

const elapsedMs = ref(0)
let timer: number | undefined

const elapsedText = computed(() => `${(elapsedMs.value / 1000).toFixed(1)}s`)

onMounted(() => {
  const start = Date.now()
  timer = window.setInterval(() => {
    elapsedMs.value = Date.now() - start
  }, 100)
})

onBeforeUnmount(() => {
  if (timer !== undefined) window.clearInterval(timer)
})
</script>

<style scoped>
.ai-gen-indicator {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px;
  border-radius: 999px;
  border: 1px solid color-mix(in srgb, var(--mc-primary, #155aef) 26%, var(--mc-border, #eaecf0));
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  font-size: 12px;
  align-self: flex-start;
}
.agi-stage {
  font-weight: 500;
}
.agi-model {
  font-size: 11px;
  font-family: ui-monospace, monospace;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-secondary, #354052);
}
.agi-timer {
  font-variant-numeric: tabular-nums;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.agi-stop {
  border: 1px solid color-mix(in srgb, var(--mc-danger, #f04438) 38%, transparent);
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
  border-radius: 999px;
  padding: 1px 8px;
  font-size: 11px;
  cursor: pointer;
}
</style>
