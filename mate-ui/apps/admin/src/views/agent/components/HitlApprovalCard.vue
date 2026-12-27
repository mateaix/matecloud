<template>
  <div class="hitl-card" :class="[`risk-${gate.riskLevel.toLowerCase()}`, `status-${gate.status.toLowerCase()}`]">
    <header class="hitl-header">
      <div class="hitl-title-row">
        <ShieldAlert :size="16" class="hitl-icon" />
        <span class="hitl-title">{{ gate.title }}</span>
        <AiRiskBadge :level="gate.riskLevel" compact />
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
import { AiRiskBadge } from '@matecloud/ui'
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
  border: 1px solid color-mix(in srgb, var(--mc-warning, #f79009) 45%, var(--mc-border, #eaecf0));
  border-left-width: 4px;
  border-left-color: var(--mc-warning, #f79009);
  border-radius: 10px;
  padding: 12px 14px;
  background: var(--mc-warning-soft, #fffaeb);
  margin: 8px 0;
}
.hitl-card.risk-l2 {
  border-color: color-mix(in srgb, var(--mc-danger, #f04438) 45%, var(--mc-border, #eaecf0));
  border-left-color: var(--mc-danger, #f04438);
  background: var(--mc-danger-soft, #fef3f2);
}
.hitl-card.status-approved,
.hitl-card.status-approved_session {
  border-color: color-mix(in srgb, var(--mc-success, #17b26a) 45%, var(--mc-border, #eaecf0));
  border-left-color: var(--mc-success, #17b26a);
  background: var(--mc-success-soft, #ecfdf3);
}
.hitl-card.status-rejected {
  border-color: var(--mc-border, #eaecf0);
  border-left-color: var(--mc-text-muted, #676f83);
  background: var(--mc-bg-soft, #f9fafb);
}

.hitl-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.hitl-title-row { display: flex; align-items: center; gap: 6px; }
.hitl-title { font-weight: 600; font-size: 13px; color: var(--mc-text-primary, #101828); }
.hitl-status {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-bg-elevated, #fff);
  color: var(--mc-text-secondary, #354052);
  border: 1px solid var(--mc-border, #eaecf0);
}
.hitl-tool {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--mc-bg-elevated, #fff);
  color: var(--mc-text-secondary, #354052);
  border: 1px solid var(--mc-border, #eaecf0);
}
.hitl-summary { margin: 8px 0; font-size: 13px; color: var(--mc-text-secondary, #354052); }
.hitl-block { margin-top: 8px; }
.hitl-block-label { font-size: 11px; font-weight: 600; color: var(--mc-text-muted, #676f83); margin-bottom: 4px; }
.hitl-pre {
  margin: 0;
  padding: 8px;
  border-radius: 6px;
  background: var(--mc-bg-elevated, #fff);
  border: 1px solid var(--mc-border, #eaecf0);
  color: var(--mc-text-primary, #101828);
  font-size: 12px;
  overflow-x: auto;
  max-height: 160px;
}
.hitl-rollback-text { font-size: 12px; color: var(--mc-success-strong, #067647); }
.hitl-actions {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.hitl-comment { flex: 1; min-width: 160px; }
.hitl-decided { margin-top: 8px; font-size: 12px; color: var(--mc-text-muted, #676f83); }
</style>
