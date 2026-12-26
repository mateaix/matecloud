<template>
  <div class="delegation-strip">
    <button type="button" class="ds-head" @click="expanded = !expanded">
      <Users :size="14" class="ds-icon" />
      <span class="ds-title">团队并行委派 · {{ delegations.length }} 名成员</span>
      <span class="ds-meta">{{ succeededCount }}/{{ delegations.length }} 完成</span>
      <ChevronDown v-if="expanded" :size="14" class="ds-chev" />
      <ChevronRight v-else :size="14" class="ds-chev" />
    </button>
    <div v-if="expanded" class="ds-grid">
      <div v-for="d in delegations" :key="d.id" class="ds-card">
        <div class="dc-top">
          <span class="dc-dot" :class="d.status.toLowerCase()" />
          <span class="dc-name">{{ d.memberName || d.memberCode }}</span>
          <span class="dc-backend">{{ d.acpBackend }}</span>
          <span class="dc-latency">{{ d.latencyMs }}ms</span>
        </div>
        <div class="dc-thread" :title="d.memberThreadId">{{ d.memberThreadId }}</div>
        <div class="dc-summary">{{ d.resultSummary || d.errorMessage || '执行中…' }}</div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronDown, ChevronRight, Users } from 'lucide-vue-next'
import type { TeamDelegationView } from '@matecloud/core'

const props = defineProps<{
  delegations: TeamDelegationView[]
}>()

const expanded = ref(true)
const succeededCount = computed(
  () => props.delegations.filter((d) => d.status === 'SUCCEEDED').length,
)
</script>

<style scoped>
.delegation-strip {
  border: 1px solid rgb(124 58 237 / 0.22);
  background: rgb(124 58 237 / 0.04);
  border-radius: 10px;
  overflow: hidden;
}
.ds-head {
  width: 100%; border: none; background: transparent; cursor: pointer;
  display: flex; align-items: center; gap: 8px; padding: 8px 12px;
  font-size: 12.5px; color: #5b21b6; font-weight: 600; text-align: left;
}
.ds-icon { flex-shrink: 0; }
.ds-title { flex: 1; }
.ds-meta { font-size: 11px; font-weight: 500; color: #7c3aed; }
.ds-chev { flex-shrink: 0; }
.ds-grid {
  display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 8px; padding: 0 10px 10px;
}
.ds-card {
  background: var(--mc-surface, #fff); border: 1px solid var(--mc-divider-subtle, #e2e8f0);
  border-radius: 8px; padding: 8px 10px; display: flex; flex-direction: column; gap: 4px;
}
.dc-top { display: flex; align-items: center; gap: 6px; font-size: 12px; }
.dc-dot { width: 7px; height: 7px; border-radius: 50%; background: #94a3b8; flex-shrink: 0; }
.dc-dot.succeeded { background: #10b981; }
.dc-dot.running { background: #3b82f6; }
.dc-dot.failed { background: #ef4444; }
.dc-name { font-weight: 600; flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.dc-backend {
  font-size: 10px; padding: 1px 5px; border-radius: 999px;
  background: rgb(59 130 246 / 0.1); color: #1d4ed8; font-weight: 600;
}
.dc-latency { font-size: 10.5px; color: var(--mc-text-muted, #94a3b8); }
.dc-thread {
  font-family: ui-monospace, monospace; font-size: 10.5px; color: #6d28d9;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.dc-summary {
  font-size: 11.5px; color: var(--mc-text-secondary, #475569); line-height: 1.4;
  display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
}
</style>
