<template>
  <aside class="dock-panel">
    <header class="dock-header">
      <div class="dock-title-wrap">
        <PanelRight :size="15" />
        <span class="dock-title">{{ step ? `产物检查 · ${step.toolName || step.kind}` : '工作区 Dock' }}</span>
      </div>
      <button type="button" class="dock-close" @click="emit('close')">
        <X :size="15" />
      </button>
    </header>

    <div v-if="!step" class="dock-empty">
      点击对话流中工具步骤的「在右侧 Dock 打开」，在此查看被旁路剥离的完整 Artifact、日志明细或 Diff。
    </div>

    <div v-else class="dock-body">
      <div class="dock-meta">
        <span>步骤 #{{ step.stepNo }}</span>
        <span v-if="step.riskLevel" class="dm-pill">{{ step.riskLevel }}</span>
        <span>{{ step.latencyMs }}ms</span>
        <span>{{ step.tokenCost }} tok</span>
      </div>

      <section v-if="step.inputJson" class="dock-sec">
        <div class="dock-sec-title">调用参数</div>
        <pre class="dock-pre">{{ pretty(step.inputJson) }}</pre>
      </section>

      <section class="dock-sec">
        <div class="dock-sec-title">
          {{ step.artifactJson ? '完整 Artifact（未占用 LLM 上下文）' : '返回摘要' }}
        </div>
        <pre class="dock-pre tall">{{ pretty(step.artifactJson || step.contentSummary || '') }}</pre>
      </section>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { PanelRight, X } from 'lucide-vue-next'
import type { AgentStepView } from '@matecloud/core'

defineProps<{
  step: AgentStepView | null
}>()

const emit = defineEmits<{
  (e: 'close'): void
}>()

function pretty(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}
</script>

<style scoped>
.dock-panel {
  width: 380px;
  max-width: 42vw;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--mc-divider-subtle, #e2e8f0);
  background: var(--mc-surface, #fff);
  min-height: 0;
}
.dock-header {
  height: 46px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.dock-title-wrap { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 600; }
.dock-close {
  border: none;
  background: transparent;
  cursor: pointer;
  color: var(--mc-text-muted, #64748b);
  display: inline-flex;
  padding: 4px;
  border-radius: 6px;
}
.dock-close:hover { background: var(--mc-surface-muted, #f1f5f9); }
.dock-empty { padding: 24px 18px; font-size: 13px; color: var(--mc-text-muted, #64748b); line-height: 1.6; }
.dock-body { flex: 1; overflow-y: auto; padding: 12px 14px; display: flex; flex-direction: column; gap: 12px; }
.dock-meta { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--mc-text-muted, #64748b); }
.dm-pill {
  padding: 1px 6px;
  border-radius: 999px;
  background: rgb(59 130 246 / 0.12);
  color: #1d4ed8;
  font-weight: 600;
  font-size: 11px;
}
.dock-sec-title { font-size: 12px; font-weight: 600; color: var(--mc-text-secondary, #475569); margin-bottom: 6px; }
.dock-pre {
  margin: 0;
  padding: 10px;
  border-radius: 8px;
  background: #0f172a;
  color: #e2e8f0;
  font-size: 11.5px;
  line-height: 1.5;
  overflow: auto;
  max-height: 200px;
}
.dock-pre.tall { max-height: 520px; }
</style>
