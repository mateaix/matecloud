<template>
  <div class="ai-process" :class="{ 'is-open': expanded, 'is-streaming': streaming }">
    <button
      type="button"
      class="ai-process__toggle"
      :aria-expanded="expanded"
      @click="expanded = !expanded"
    >
      <ChevronRight :size="14" class="ai-process__chev" :class="{ 'is-open': expanded }" />
      <LoaderCircle v-if="streaming" :size="13" class="ai-process__spin" />
      <Wrench v-else :size="13" class="ai-process__icon" />
      <span class="ai-process__headline">{{ headline }}</span>

      <span class="ai-process__badges">
        <span v-for="badge in categoryBadges" :key="badge.key" class="ai-process__badge">
          {{ badge.label }} {{ badge.count }}
        </span>
      </span>

      <span class="ai-process__meta">
        <span v-if="computedLatency > 0">{{ formatMs(computedLatency) }}</span>
        <span v-if="offloadedCount > 0">· {{ offloadedCount }} 项大载荷旁路</span>
      </span>
    </button>

    <div v-if="expanded" class="ai-process__list" role="list">
      <div
        v-for="(item, idx) in items"
        :key="item.id"
        class="ai-process__item"
        :class="{ 'is-error': isError(item.status) }"
        role="listitem"
      >
        <div class="ai-process__rail" aria-hidden="true">
          <span v-if="idx > 0" class="ai-process__rail-line is-top" />
          <span class="ai-process__rail-dot" :class="`kind-${item.kind}`" />
          <span v-if="idx < items.length - 1" class="ai-process__rail-line is-bottom" />
        </div>

        <div class="ai-process__content">
          <div class="ai-process__row">
            <span class="ai-process__kind" :class="`kind-${item.kind}`">{{ kindLabel(item.kind) }}</span>
            <code class="ai-process__name">{{ item.name }}</code>
            <span v-if="item.riskLevel" class="ai-process__risk" :class="`risk-${item.riskLevel.toLowerCase()}`">
              {{ item.riskLevel }}
            </span>
            <span v-if="item.latencyMs != null && item.latencyMs > 0" class="ai-process__latency">
              {{ formatMs(item.latencyMs) }}
            </span>
            <span v-if="item.hasArtifact" class="ai-process__artifact-pill">Artifact</span>
            <button
              v-if="item.hasArtifact || item.payloadPreview"
              type="button"
              class="ai-process__inspect"
              @click="emit('inspect', item)"
            >
              右侧查看
            </button>
          </div>
          <p v-if="item.summary" class="ai-process__summary">{{ item.summary }}</p>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronRight, LoaderCircle, Wrench } from 'lucide-vue-next'

export type AiProcessItemKind = 'tool' | 'mcp' | 'rag' | 'memory' | 'skill' | 'connector'

export interface AiProcessItem {
  id: string
  kind: AiProcessItemKind
  name: string
  status: string
  riskLevel?: 'L0' | 'L1' | 'L2'
  latencyMs?: number
  summary?: string
  hasArtifact?: boolean
  payloadPreview?: string
}

const props = withDefaults(
  defineProps<{
    items: AiProcessItem[]
    streaming?: boolean
    totalLatencyMs?: number
    defaultExpanded?: boolean
  }>(),
  {
    streaming: false,
    defaultExpanded: false,
  },
)

const emit = defineEmits<{
  (e: 'inspect', item: AiProcessItem): void
}>()

const expanded = ref(props.defaultExpanded)

const KIND_LABELS: Record<AiProcessItemKind, string> = {
  tool: '工具',
  mcp: 'MCP',
  rag: 'RAG',
  memory: '记忆',
  skill: '技能',
  connector: '连接器',
}

function kindLabel(kind: AiProcessItemKind): string {
  return KIND_LABELS[kind] || kind
}

function isError(status?: string): boolean {
  const up = (status || '').toUpperCase()
  return up === 'FAILED' || up === 'ERROR' || up === 'REJECTED'
}

function formatMs(ms: number): string {
  return ms < 1000 ? `${Math.round(ms)}ms` : `${(ms / 1000).toFixed(2)}s`
}

const computedLatency = computed(() => {
  if (props.totalLatencyMs != null) return props.totalLatencyMs
  return props.items.reduce((sum, item) => sum + (item.latencyMs || 0), 0)
})

const offloadedCount = computed(() => props.items.filter((i) => i.hasArtifact).length)

const categoryBadges = computed(() => {
  const counts = new Map<AiProcessItemKind, number>()
  for (const item of props.items) {
    counts.set(item.kind, (counts.get(item.kind) ?? 0) + 1)
  }
  return Array.from(counts.entries()).map(([key, count]) => ({
    key,
    label: kindLabel(key),
    count,
  }))
})

const headline = computed(() =>
  props.streaming
    ? `正在执行过程步骤 (${props.items.length})`
    : `本轮调用过程 (${props.items.length})`,
)
</script>

<style scoped>
.ai-process {
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius);
  background: var(--mc-bg-soft);
  overflow: hidden;
}

.ai-process.is-streaming {
  border-color: var(--mc-primary-light-3);
}

.ai-process__toggle {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 10px;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  color: var(--mc-text-secondary);
  text-align: left;
  flex-wrap: wrap;
}

.ai-process__toggle:hover {
  background: var(--mc-state-hover);
}

.ai-process__toggle:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: -2px;
}

.ai-process__chev {
  color: var(--mc-text-muted);
  transition: transform 0.16s ease;
  flex-shrink: 0;
}

.ai-process__chev.is-open {
  transform: rotate(90deg);
}

.ai-process__icon {
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-process__spin {
  color: var(--mc-primary);
  animation: ai-proc-spin 1s linear infinite;
  flex-shrink: 0;
}

.ai-process__headline {
  font-weight: 600;
  color: var(--mc-text-primary);
}

.ai-process__badges {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.ai-process__badge {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-fill);
  color: var(--mc-text-secondary);
}

.ai-process__meta {
  margin-left: auto;
  font-size: 11px;
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
}

.ai-process__list {
  border-top: 1px solid var(--mc-border-light);
  padding: 4px 10px 8px;
}

.ai-process__item {
  display: flex;
  gap: 8px;
  padding: 5px 0;
}

.ai-process__rail {
  position: relative;
  width: 14px;
  flex-shrink: 0;
  display: flex;
  justify-content: center;
}

.ai-process__rail-line {
  position: absolute;
  width: 1px;
  background: var(--mc-border-hover);
  left: 50%;
  transform: translateX(-50%);
}

.ai-process__rail-line.is-top {
  top: -5px;
  height: 12px;
}

.ai-process__rail-line.is-bottom {
  top: 13px;
  bottom: -5px;
}

.ai-process__rail-dot {
  margin-top: 6px;
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: var(--mc-info);
  flex-shrink: 0;
}

.ai-process__rail-dot.kind-mcp,
.ai-process__rail-dot.kind-connector {
  background: var(--mc-primary);
}

.ai-process__rail-dot.kind-rag,
.ai-process__rail-dot.kind-memory {
  background: var(--mc-success);
}

.ai-process__rail-dot.kind-skill {
  background: var(--mc-warning);
}

.ai-process__item.is-error .ai-process__rail-dot {
  background: var(--mc-danger);
}

.ai-process__content {
  flex: 1;
  min-width: 0;
}

.ai-process__row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.ai-process__kind {
  font-size: 10px;
  font-weight: 600;
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--mc-fill);
  color: var(--mc-text-secondary);
}

.ai-process__kind.kind-mcp,
.ai-process__kind.kind-connector {
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}

.ai-process__kind.kind-rag,
.ai-process__kind.kind-memory {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.ai-process__kind.kind-skill {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.ai-process__name {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.ai-process__risk {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
  font-weight: 600;
}

.ai-process__risk.risk-l0 {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.ai-process__risk.risk-l1 {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.ai-process__risk.risk-l2 {
  background: var(--mc-danger-soft);
  color: var(--mc-danger-strong);
}

.ai-process__latency {
  font-size: 11px;
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
}

.ai-process__artifact-pill {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 500;
}

.ai-process__inspect {
  margin-left: auto;
  border: 1px solid var(--mc-primary-light-3);
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  border-radius: var(--mc-radius-sm);
  font-size: 11px;
  padding: 2px 8px;
  cursor: pointer;
}

.ai-process__inspect:hover {
  background: var(--mc-state-accent-active);
}

.ai-process__inspect:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}

.ai-process__summary {
  margin: 3px 0 0;
  font-size: 11.5px;
  color: var(--mc-text-secondary);
  line-height: 1.45;
  word-break: break-word;
}

@keyframes ai-proc-spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
</style>
