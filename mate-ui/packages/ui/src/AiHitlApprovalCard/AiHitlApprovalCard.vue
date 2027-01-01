<template>
  <div
    class="ai-hitl"
    :class="[`risk-${riskLevel.toLowerCase()}`, `status-${status.toLowerCase()}`]"
    role="region"
    :aria-label="`审批门禁：${title}`"
  >
    <header class="ai-hitl__head">
      <div class="ai-hitl__title-row">
        <ShieldAlert :size="15" class="ai-hitl__icon" />
        <span class="ai-hitl__title">{{ title }}</span>
        <AiRiskBadge :level="riskLevel" compact />
        <span class="ai-hitl__status">{{ statusLabel }}</span>
      </div>
      <code class="ai-hitl__tool">{{ toolName }}</code>
    </header>

    <p v-if="summary" class="ai-hitl__summary">{{ summary }}</p>

    <div v-if="payloadJson" class="ai-hitl__block">
      <button
        type="button"
        class="ai-hitl__block-toggle"
        :aria-expanded="payloadExpanded"
        @click="payloadExpanded = !payloadExpanded"
      >
        <span>请求参数预览</span>
        <ChevronDown :size="12" :class="{ 'is-rot': payloadExpanded }" />
      </button>
      <pre v-if="payloadExpanded" class="ai-hitl__pre">{{ formattedPayload }}</pre>
    </div>

    <div v-if="rollbackPlan" class="ai-hitl__block is-rollback">
      <div class="ai-hitl__block-label">回滚预案</div>
      <div class="ai-hitl__rollback">{{ rollbackPlan }}</div>
    </div>

    <div v-if="status === 'PENDING'" class="ai-hitl__actions">
      <el-input
        v-model="comment"
        size="small"
        placeholder="审批意见或拒绝原因（拒绝时建议填写）"
        class="ai-hitl__comment"
      />
      <el-button type="primary" size="small" :loading="busy" @click="emit('approve', id, comment.trim(), false)">
        单次批准
      </el-button>
      <el-button
        v-if="riskLevel !== 'L2'"
        size="small"
        :loading="busy"
        @click="emit('approve', id, comment.trim(), true)"
      >
        本会话放行
      </el-button>
      <el-button type="danger" plain size="small" :loading="busy" @click="emit('reject', id, comment.trim())">
        拒绝
      </el-button>
    </div>

    <div v-else class="ai-hitl__decided">
      <span>决策状态：{{ statusLabel }}</span>
      <span v-if="decidedBy">· 决定人：{{ decidedBy }}</span>
      <span v-if="decisionComment">· 备注：{{ decisionComment }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronDown, ShieldAlert } from 'lucide-vue-next'
import AiRiskBadge from '../AiRiskBadge/AiRiskBadge.vue'

export interface AiHitlApprovalProps {
  id: string
  title: string
  toolName: string
  riskLevel: 'L0' | 'L1' | 'L2'
  status: 'PENDING' | 'APPROVED' | 'APPROVED_SESSION' | 'REJECTED' | 'EXPIRED'
  summary?: string
  payloadJson?: string
  rollbackPlan?: string
  decidedBy?: string
  decisionComment?: string
  busy?: boolean
}

const props = withDefaults(defineProps<AiHitlApprovalProps>(), {
  busy: false,
})

const emit = defineEmits<{
  (e: 'approve', id: string, comment: string, sessionWide: boolean): void
  (e: 'reject', id: string, comment: string): void
}>()

const comment = ref('')
const payloadExpanded = ref(props.status === 'PENDING')

const statusLabel = computed(() => {
  switch (props.status) {
    case 'PENDING': return '待审批'
    case 'APPROVED': return '已批准'
    case 'APPROVED_SESSION': return '本会话放行'
    case 'REJECTED': return '已拒绝'
    case 'EXPIRED': return '已过期'
  }
})

const formattedPayload = computed(() => {
  if (!props.payloadJson) return ''
  try {
    return JSON.stringify(JSON.parse(props.payloadJson), null, 2)
  } catch {
    return props.payloadJson
  }
})
</script>

<style scoped>
.ai-hitl {
  border: 1px solid color-mix(in srgb, var(--mc-warning) 42%, var(--mc-border));
  border-left-width: 4px;
  border-left-color: var(--mc-warning);
  border-radius: var(--mc-radius-lg);
  padding: 11px 13px;
  background: var(--mc-warning-soft);
}

.ai-hitl.risk-l2 {
  border-color: color-mix(in srgb, var(--mc-danger) 42%, var(--mc-border));
  border-left-color: var(--mc-danger);
  background: var(--mc-danger-soft);
}

.ai-hitl.status-approved,
.ai-hitl.status-approved_session {
  border-color: color-mix(in srgb, var(--mc-success) 42%, var(--mc-border));
  border-left-color: var(--mc-success);
  background: var(--mc-success-soft);
}

.ai-hitl.status-rejected,
.ai-hitl.status-expired {
  border-color: var(--mc-border);
  border-left-color: var(--mc-text-muted);
  background: var(--mc-bg-soft);
}

.ai-hitl__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.ai-hitl__title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.ai-hitl__icon {
  color: var(--mc-warning-strong);
  flex-shrink: 0;
}

.ai-hitl.risk-l2 .ai-hitl__icon {
  color: var(--mc-danger-strong);
}

.ai-hitl.status-approved .ai-hitl__icon,
.ai-hitl.status-approved_session .ai-hitl__icon {
  color: var(--mc-success-strong);
}

.ai-hitl__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.ai-hitl__status {
  font-size: 10.5px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-bg-elevated);
  border: 1px solid var(--mc-border);
  color: var(--mc-text-secondary);
}

.ai-hitl__tool {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--mc-bg-elevated);
  border: 1px solid var(--mc-border);
  color: var(--mc-text-secondary);
}

.ai-hitl__summary {
  margin: 7px 0 0;
  font-size: 12.5px;
  color: var(--mc-text-secondary);
  line-height: 1.5;
}

.ai-hitl__block {
  margin-top: 8px;
}

.ai-hitl__block-toggle {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  padding: 0;
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted);
  cursor: pointer;
}

.ai-hitl__block-toggle .is-rot {
  transform: rotate(180deg);
}

.ai-hitl__block-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted);
  margin-bottom: 3px;
}

.ai-hitl__pre {
  margin: 4px 0 0;
  padding: 8px 10px;
  border-radius: var(--mc-radius-sm);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  overflow-x: auto;
  max-height: 160px;
}

.ai-hitl__rollback {
  font-size: 12px;
  color: var(--mc-success-strong);
}

.ai-hitl__actions {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}

.ai-hitl__comment {
  flex: 1;
  min-width: 160px;
}

.ai-hitl__decided {
  margin-top: 8px;
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 11.5px;
  color: var(--mc-text-muted);
}
</style>
