<template>
  <div class="hitl-card" :class="[`risk-${gate.riskLevel.toLowerCase()}`, `status-${gate.status.toLowerCase()}`]">
    <header class="hitl-header">
      <div class="hitl-title-row">
        <ShieldAlert :size="16" class="hitl-icon" />
        <span class="hitl-title">{{ gate.title }}</span>
        <span class="hitl-risk">{{ gate.riskLevel }}</span>
        <span class="hitl-status">{{ statusLabel }}</span>
      </div>
      <code class="hitl-tool">{{ gate.toolName }}</code>
    </header>

    <p v-if="gate.summary" class="hitl-summary">{{ gate.summary }}</p>

    <div v-if="gate.payloadJson" class="hitl-block">
      <div class="hitl-block-label">请求参数</div>
      <pre class="hitl-pre">{{ formattedPayload }}</pre>
    </div>

    <div v-if="gate.rollbackPlan" class="hitl-block rollback">
      <div class="hitl-block-label">回滚预案</div>
      <div class="hitl-rollback-text">{{ gate.rollbackPlan }}</div>
    </div>

    <div v-if="gate.status === 'PENDING'" class="hitl-actions">
      <el-input
        v-model="comment"
        size="small"
        placeholder="审批备注（可选）"
        class="hitl-comment"
      />
      <el-button type="primary" size="small" :loading="busy" @click="emit('approve', gate.id, comment, false)">
        批准一次
      </el-button>
      <el-button
        v-if="gate.riskLevel !== 'L2'"
        size="small"
        :loading="busy"
        @click="emit('approve', gate.id, comment, true)"
      >
        本会话放行
      </el-button>
      <el-button type="danger" plain size="small" :loading="busy" @click="emit('reject', gate.id, comment)">
        拒绝
      </el-button>
    </div>

    <div v-else class="hitl-decided">
      决定人：{{ gate.decidedBy || '-' }} · {{ gate.decisionComment || statusLabel }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ShieldAlert } from 'lucide-vue-next'
import type { ApprovalGateView } from '@matecloud/core'

const props = defineProps<{
  gate: ApprovalGateView
  busy?: boolean
}>()

const emit = defineEmits<{
  (e: 'approve', id: string, comment: string, sessionWide: boolean): void
  (e: 'reject', id: string, comment: string): void
}>()

const comment = ref('')

const statusLabel = computed(() => {
  switch (props.gate.status) {
    case 'PENDING': return '待审批'
    case 'APPROVED': return '已批准'
    case 'APPROVED_SESSION': return '本会话放行'
    case 'REJECTED': return '已拒绝'
    default: return props.gate.status
  }
})

const formattedPayload = computed(() => {
  if (!props.gate.payloadJson) return ''
  try {
    return JSON.stringify(JSON.parse(props.gate.payloadJson), null, 2)
  } catch {
    return props.gate.payloadJson
  }
})
</script>

<style scoped>
.hitl-card {
  border: 1px solid #f59e0b;
  border-left-width: 4px;
  border-radius: 10px;
  padding: 12px 14px;
  background: var(--mc-surface, #fffbeb);
  margin: 8px 0;
}
.hitl-card.risk-l2 { border-color: #ef4444; background: rgb(254 242 242 / 0.7); }
.hitl-card.status-approved,
.hitl-card.status-approved_session { border-color: #10b981; background: rgb(236 253 245 / 0.65); }
.hitl-card.status-rejected { border-color: #94a3b8; background: rgb(248 250 252 / 0.8); }

.hitl-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.hitl-title-row { display: flex; align-items: center; gap: 6px; }
.hitl-title { font-weight: 600; font-size: 13px; color: var(--mc-text-primary, #0f172a); }
.hitl-risk, .hitl-status {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 999px;
  background: rgb(239 68 68 / 0.14);
  color: #b91c1c;
}
.hitl-status { background: rgb(15 23 42 / 0.08); color: var(--mc-text-secondary, #334155); }
.hitl-tool {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: rgb(15 23 42 / 0.06);
  color: var(--mc-text-secondary, #475569);
}
.hitl-summary { margin: 8px 0; font-size: 13px; color: var(--mc-text-secondary, #334155); }
.hitl-block { margin-top: 8px; }
.hitl-block-label { font-size: 11px; font-weight: 600; color: var(--mc-text-muted, #64748b); margin-bottom: 4px; }
.hitl-pre {
  margin: 0;
  padding: 8px;
  border-radius: 6px;
  background: rgb(15 23 42 / 0.05);
  font-size: 12px;
  overflow-x: auto;
  max-height: 160px;
}
.hitl-rollback-text { font-size: 12px; color: #0f766e; }
.hitl-actions {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.hitl-comment { flex: 1; min-width: 160px; }
.hitl-decided { margin-top: 8px; font-size: 12px; color: var(--mc-text-muted, #64748b); }
</style>
