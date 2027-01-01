<template>
  <div class="ai-traj">
    <div class="ai-traj__head">
      <div class="ai-traj__stats">
        <strong>{{ entries.length }} 步轨迹</strong>
        <span>{{ formatMs(totalLatency) }}</span>
        <span>{{ totalTokens.toLocaleString() }} tok</span>
      </div>
      <div class="ai-traj__switch" role="tablist" aria-label="轨迹视图切换">
        <button
          type="button"
          role="tab"
          :aria-selected="activeMode === 'sequence'"
          class="ai-traj__tab"
          :class="{ 'is-active': activeMode === 'sequence' }"
          @click="setMode('sequence')"
        >
          顺序
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="activeMode === 'duration'"
          class="ai-traj__tab"
          :class="{ 'is-active': activeMode === 'duration' }"
          @click="setMode('duration')"
        >
          耗时
        </button>
      </div>
    </div>

    <div v-if="!entries.length" class="ai-traj__empty">
      暂无执行轨迹，发送消息后将在此实时记录步骤泳道与耗时分布。
    </div>

    <div v-else class="ai-traj__list">
      <button
        v-for="entry in entries"
        :key="entry.id"
        type="button"
        class="ai-traj__row"
        :class="[
          `lane-${entry.lane}`,
          { 'is-selected': selectedId === entry.id, 'is-error': entry.isError },
        ]"
        @click="emit('select', entry)"
      >
        <div class="ai-traj__row-top">
          <span class="ai-traj__no">#{{ entry.stepNo }}</span>
          <span class="ai-traj__lane-pill" :class="`lane-${entry.lane}`">{{ laneLabel(entry.lane) }}</span>
          <span class="ai-traj__label">{{ entry.label }}</span>
          <span v-if="entry.hasArtifact" class="ai-traj__artifact">产物</span>
          <span class="ai-traj__meta">{{ formatMs(entry.latencyMs) }} · {{ entry.tokenCost }} tok</span>
        </div>

        <div v-if="activeMode === 'duration'" class="ai-traj__bar-track">
          <div
            class="ai-traj__bar-fill"
            :class="[`lane-${entry.lane}`, { 'is-error': entry.isError }]"
            :style="{ width: barWidth(entry.latencyMs) }"
          />
        </div>

        <div v-if="entry.summary" class="ai-traj__summary">{{ entry.summary }}</div>
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'

export interface AiTrajectoryItem {
  id: string
  stepNo: number
  lane: 'reasoning' | 'tool' | 'context' | 'control'
  kind: string
  label: string
  summary: string
  latencyMs: number
  tokenCost: number
  isError: boolean
  hasArtifact: boolean
  riskLevel?: 'L0' | 'L1' | 'L2'
}

const props = withDefaults(
  defineProps<{
    entries: AiTrajectoryItem[]
    selectedId?: string
    mode?: 'sequence' | 'duration'
  }>(),
  {
    mode: 'sequence',
  },
)

const emit = defineEmits<{
  (e: 'select', entry: AiTrajectoryItem): void
  (e: 'update:mode', mode: 'sequence' | 'duration'): void
}>()

const activeMode = ref<'sequence' | 'duration'>(props.mode)

watch(
  () => props.mode,
  (val) => {
    activeMode.value = val
  },
)

function setMode(next: 'sequence' | 'duration') {
  activeMode.value = next
  emit('update:mode', next)
}

const totalLatency = computed(() => props.entries.reduce((sum, e) => sum + (e.latencyMs || 0), 0))
const totalTokens = computed(() => props.entries.reduce((sum, e) => sum + (e.tokenCost || 0), 0))
const maxLatency = computed(() => Math.max(1, ...props.entries.map((e) => e.latencyMs || 0)))

function barWidth(ms: number): string {
  const pct = Math.max(4, Math.round(((ms || 0) / maxLatency.value) * 100))
  return `${Math.min(100, pct)}%`
}

function formatMs(ms: number): string {
  return ms < 1000 ? `${Math.round(ms)}ms` : `${(ms / 1000).toFixed(2)}s`
}

function laneLabel(lane: AiTrajectoryItem['lane']): string {
  switch (lane) {
    case 'reasoning': return '推理'
    case 'tool': return '工具'
    case 'context': return '上下文'
    case 'control': return '治理'
  }
}
</script>

<style scoped>
.ai-traj {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ai-traj__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ai-traj__stats {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 11.5px;
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
}

.ai-traj__stats strong {
  color: var(--mc-text-primary);
}

.ai-traj__switch {
  display: inline-flex;
  padding: 2px;
  border-radius: var(--mc-radius-sm);
  background: var(--mc-fill);
}

.ai-traj__tab {
  border: none;
  background: transparent;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
  color: var(--mc-text-secondary);
  cursor: pointer;
}

.ai-traj__tab.is-active {
  background: var(--mc-bg-elevated);
  color: var(--mc-primary);
  font-weight: 600;
  box-shadow: var(--mc-shadow);
}

.ai-traj__empty {
  padding: 16px 8px;
  font-size: 12px;
  color: var(--mc-text-muted);
  text-align: center;
}

.ai-traj__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ai-traj__row {
  width: 100%;
  text-align: left;
  border: 1px solid var(--mc-border);
  border-left-width: 3px;
  border-radius: var(--mc-radius);
  background: var(--mc-bg-soft);
  padding: 7px 9px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: border-color 0.14s ease, background 0.14s ease;
}

.ai-traj__row:hover {
  border-color: var(--mc-border-hover);
  background: var(--mc-fill-hover);
}

.ai-traj__row:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}

.ai-traj__row.lane-reasoning { border-left-color: var(--mc-info); }
.ai-traj__row.lane-tool { border-left-color: var(--mc-primary); }
.ai-traj__row.lane-context { border-left-color: var(--mc-success); }
.ai-traj__row.lane-control { border-left-color: var(--mc-warning); }
.ai-traj__row.is-error { border-left-color: var(--mc-danger); }

.ai-traj__row.is-selected {
  border-color: var(--mc-primary);
  background: var(--mc-primary-light-5);
}

.ai-traj__row-top {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.ai-traj__no {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-traj__lane-pill {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  font-weight: 600;
  flex-shrink: 0;
  background: var(--mc-fill);
  color: var(--mc-text-secondary);
}

.ai-traj__lane-pill.lane-tool {
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}

.ai-traj__lane-pill.lane-context {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.ai-traj__lane-pill.lane-control {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.ai-traj__label {
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}

.ai-traj__artifact {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  flex-shrink: 0;
}

.ai-traj__meta {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-traj__bar-track {
  height: 4px;
  border-radius: 999px;
  background: var(--mc-fill);
  overflow: hidden;
}

.ai-traj__bar-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--mc-info);
}

.ai-traj__bar-fill.lane-tool { background: var(--mc-primary); }
.ai-traj__bar-fill.lane-context { background: var(--mc-success); }
.ai-traj__bar-fill.lane-control { background: var(--mc-warning); }
.ai-traj__bar-fill.is-error { background: var(--mc-danger); }

.ai-traj__summary {
  font-size: 11px;
  color: var(--mc-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
