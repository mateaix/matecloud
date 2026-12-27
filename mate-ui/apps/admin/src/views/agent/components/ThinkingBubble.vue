<template>
  <div class="thinking-bubble" :class="{ open: expanded }">
    <button type="button" class="tb-head" @click="expanded = !expanded">
      <Brain :size="13" class="tb-icon" />
      <span class="tb-title">深度思考过程</span>
      <span v-if="model" class="tb-model">{{ model }}</span>
      <span class="tb-len">{{ text.length }} 字</span>
      <ChevronDown :size="13" class="tb-chev" :class="{ rot: expanded }" />
    </button>
    <div v-if="expanded" class="tb-body markdown-body" v-html="renderMarkdown(text)" />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Brain, ChevronDown } from 'lucide-vue-next'
import { renderMarkdown } from '@matecloud/ui'

defineProps<{
  text: string
  model?: string
}>()

const expanded = ref(false)
</script>

<style scoped>
.thinking-bubble {
  border: 1px dashed var(--mc-border, #cbd5e1);
  border-radius: 9px;
  background: var(--mc-surface-muted, #f8fafc);
  overflow: hidden;
  max-width: 92%;
}
.tb-head {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 11.5px;
  color: var(--mc-text-secondary, #475569);
  text-align: left;
}
.tb-head:hover { background: rgb(15 23 42 / 0.03); }
.tb-icon { color: #7c3aed; flex-shrink: 0; }
.tb-title { font-weight: 600; color: #5b21b6; }
.tb-model {
  font-family: ui-monospace, monospace;
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 999px;
  background: rgb(124 58 237 / 0.08);
  color: #6d28d9;
}
.tb-len { margin-left: auto; font-size: 10.5px; color: var(--mc-text-muted, #94a3b8); }
.tb-chev { transition: transform 0.16s ease; color: var(--mc-text-muted, #94a3b8); }
.tb-chev.rot { transform: rotate(180deg); }
.tb-body {
  padding: 8px 12px 10px;
  border-top: 1px dashed var(--mc-divider-subtle, #e2e8f0);
  font-size: 12px;
  line-height: 1.55;
  color: var(--mc-text-secondary, #475569);
  max-height: 280px;
  overflow-y: auto;
}
</style>
