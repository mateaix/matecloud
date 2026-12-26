<template>
  <div class="process-box">
    <button type="button" class="process-toggle" @click="open = !open">
      <ChevronRight :size="14" class="chev" :class="{ open }" />
      <Wrench :size="13" />
      <span>已执行 {{ steps.length }} 个工具步骤</span>
      <span class="process-meta">{{ totalLatency }}ms · {{ offloadedCount > 0 ? `${offloadedCount} 项大载荷已旁路` : '紧凑摘要' }}</span>
    </button>

    <div v-if="open" class="process-list">
      <div v-for="s in steps" :key="s.id" class="process-item">
        <div class="pi-top">
          <code class="pi-tool">{{ s.toolName }}</code>
          <span v-if="s.riskLevel" class="pi-risk" :class="`r-${s.riskLevel.toLowerCase()}`">{{ s.riskLevel }}</span>
          <span class="pi-latency">{{ s.latencyMs }}ms</span>
          <span v-if="s.artifactJson" class="pi-artifact-tag">Artifact 旁路</span>
          <button
            v-if="s.artifactJson"
            type="button"
            class="pi-dock-btn"
            @click="emit('inspect', s)"
          >
            在右侧 Dock 打开
          </button>
        </div>
        <div class="pi-summary">{{ s.contentSummary }}</div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronRight, Wrench } from 'lucide-vue-next'
import type { AgentStepView } from '@matecloud/core'

const props = defineProps<{
  steps: AgentStepView[]
}>()

const emit = defineEmits<{
  (e: 'inspect', step: AgentStepView): void
}>()

const open = ref(false)
const totalLatency = computed(() => props.steps.reduce((acc, s) => acc + (s.latencyMs || 0), 0))
const offloadedCount = computed(() => props.steps.filter((s) => Boolean(s.artifactJson)).length)
</script>

<style scoped>
.process-box {
  margin: 6px 0;
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
  border-radius: 8px;
  background: var(--mc-surface-muted, #f8fafc);
  overflow: hidden;
}
.process-toggle {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 10px;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  color: var(--mc-text-secondary, #475569);
  text-align: left;
}
.chev { transition: transform 0.16s ease; }
.chev.open { transform: rotate(90deg); }
.process-meta { margin-left: auto; color: var(--mc-text-muted, #94a3b8); font-size: 11px; }
.process-list { border-top: 1px solid var(--mc-divider-subtle, #e2e8f0); }
.process-item { padding: 8px 12px; border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0); }
.process-item:last-child { border-bottom: none; }
.pi-top { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.pi-tool { font-size: 12px; font-weight: 600; color: var(--mc-text-primary, #0f172a); }
.pi-risk { font-size: 10px; padding: 1px 5px; border-radius: 4px; font-weight: 600; }
.pi-risk.r-l0 { background: rgb(16 185 129 / 0.14); color: #047857; }
.pi-risk.r-l1 { background: rgb(245 158 11 / 0.18); color: #b45309; }
.pi-risk.r-l2 { background: rgb(239 68 68 / 0.16); color: #b91c1c; }
.pi-latency { font-size: 11px; color: var(--mc-text-muted, #94a3b8); }
.pi-artifact-tag {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 999px;
  background: rgb(59 130 246 / 0.12);
  color: #1d4ed8;
}
.pi-dock-btn {
  margin-left: auto;
  border: 1px solid #93c5fd;
  background: #eff6ff;
  color: #1d4ed8;
  border-radius: 6px;
  font-size: 11px;
  padding: 2px 8px;
  cursor: pointer;
}
.pi-dock-btn:hover { background: #dbeafe; }
.pi-summary {
  margin-top: 4px;
  font-size: 12px;
  color: var(--mc-text-secondary, #475569);
  word-break: break-all;
}
</style>
