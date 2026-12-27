<template>
  <div class="ai-memory-strip">
    <button type="button" class="ams-head" @click="expanded = !expanded">
      <Brain :size="13" class="ams-icon" />
      <span class="ams-title">{{ summary || `已召回 ${hits.length} 条长期记忆` }}</span>
      <span class="ams-count">{{ hits.length }}</span>
      <ChevronDown v-if="expanded" :size="13" class="ams-chevron" />
      <ChevronRight v-else :size="13" class="ams-chevron" />
    </button>

    <div v-if="expanded && hits.length" class="ams-body">
      <div v-for="hit in hits" :key="hit.memoryId" class="ams-item">
        <div class="ams-item-top">
          <span class="ams-tier">{{ hit.tier }}</span>
          <strong class="ams-item-title">
            <span v-if="hit.pinned" title="已置顶">📌 </span>{{ hit.title }}
          </strong>
          <span class="ams-score">{{ Number(hit.score || 0).toFixed(2) }}</span>
        </div>
        <div class="ams-snippet">{{ hit.content }}</div>
      </div>
      <button v-if="showInspect" type="button" class="ams-inspect" @click="emit('inspect')">
        在右侧 Dock 查看完整 Artifact →
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { Brain, ChevronDown, ChevronRight } from 'lucide-vue-next'

export interface AiMemoryHit {
  memoryId: string
  agentCode?: string
  tier: string
  title: string
  score: number
  content: string
  pinned?: boolean
}

withDefaults(
  defineProps<{
    hits: AiMemoryHit[]
    summary?: string
    showInspect?: boolean
  }>(),
  {
    showInspect: true,
  },
)

const emit = defineEmits<{
  (e: 'inspect'): void
}>()

const expanded = ref(false)
</script>

<style scoped>
.ai-memory-strip {
  border: 1px solid rgba(124, 58, 237, 0.24);
  border-radius: 9px;
  background: rgba(124, 58, 237, 0.06);
  overflow: hidden;
}
:global(html.dark) .ai-memory-strip {
  border-color: rgba(167, 139, 250, 0.34);
  background: rgba(139, 92, 246, 0.12);
}
.ams-head {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  border: 0;
  background: transparent;
  color: #6d28d9;
  font-size: 12px;
  cursor: pointer;
  text-align: left;
}
:global(html.dark) .ams-head {
  color: #c4b5fd;
}
.ams-icon {
  flex-shrink: 0;
}
.ams-title {
  flex: 1;
  min-width: 0;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ams-count {
  font-size: 10.5px;
  font-weight: 600;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--mc-bg-elevated, #ffffff);
  color: inherit;
}
.ams-body {
  border-top: 1px dashed rgba(124, 58, 237, 0.22);
  padding: 8px 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  background: var(--mc-bg-elevated, #ffffff);
}
.ams-item {
  padding: 6px 8px;
  border-radius: 7px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
}
.ams-item-top {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  margin-bottom: 3px;
}
.ams-tier {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  background: rgba(124, 58, 237, 0.12);
  color: #6d28d9;
  font-weight: 600;
}
:global(html.dark) .ams-tier {
  background: rgba(139, 92, 246, 0.22);
  color: #c4b5fd;
}
.ams-item-title {
  flex: 1;
  min-width: 0;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ams-score {
  font-family: ui-monospace, monospace;
  font-size: 10.5px;
  color: var(--mc-text-muted, #676f83);
}
.ams-snippet {
  font-size: 11.5px;
  color: var(--mc-text-secondary, #354052);
  line-height: 1.5;
}
.ams-inspect {
  align-self: flex-start;
  border: 0;
  background: transparent;
  padding: 2px 0;
  font-size: 11.5px;
  color: var(--mc-primary, #155aef);
  cursor: pointer;
}
.ams-inspect:hover {
  text-decoration: underline;
}
</style>
