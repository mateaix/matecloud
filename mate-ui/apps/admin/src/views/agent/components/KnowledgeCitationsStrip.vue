<template>
  <div v-if="citations.length" class="citation-strip">
    <span class="cs-label">
      <BookOpen :size="12" /> 知识引用 ({{ citations.length }})
    </span>
    <button
      v-for="hit in citations"
      :key="hit.docId || hit.title"
      type="button"
      class="cs-chip"
      :title="hit.snippet || hit.title"
      @click="emit('inspect', step)"
    >
      <span class="cs-title">《{{ hit.title }}》</span>
      <span v-if="typeof hit.score === 'number'" class="cs-score">
        {{ hit.score.toFixed(2) }}
      </span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { BookOpen } from 'lucide-vue-next'
import type { AgentStepView } from '@matecloud/core'

interface CitationItem {
  docId?: string
  title: string
  category?: string
  score?: number
  snippet?: string
}

const props = defineProps<{
  step: AgentStepView
}>()

const emit = defineEmits<{
  (e: 'inspect', step: AgentStepView): void
}>()

const citations = computed<CitationItem[]>(() => {
  if (!props.step.artifactJson) return []
  try {
    const parsed = JSON.parse(props.step.artifactJson)
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
})
</script>

<style scoped>
.citation-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  padding: 5px 8px;
  border-radius: 8px;
  background: rgb(16 185 129 / 0.06);
  border: 1px solid rgb(16 185 129 / 0.22);
}
.cs-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  font-weight: 600;
  color: #047857;
}
.cs-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid rgb(16 185 129 / 0.28);
  background: var(--mc-bg-elevated, #fff);
  color: var(--mc-text-primary, #0f172a);
  border-radius: 999px;
  padding: 2px 8px;
  font-size: 11px;
  cursor: pointer;
}
.cs-chip:hover { border-color: #059669; color: #047857; }
.cs-title { max-width: 180px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cs-score {
  font-family: ui-monospace, monospace;
  font-size: 10px;
  color: #059669;
  font-weight: 600;
}
</style>
