<template>
  <MatePageCard title="任务与审批" description="追踪智能体任务执行状态、Token 预算与 L1/L2 人工审批队列">
    <el-tabs v-model="tab">
      <el-tab-pane label="任务运行记录" name="tasks">
        <div class="toolbar">
          <el-select v-model="statusFilter" clearable placeholder="全部状态" style="width: 180px" @change="loadTasks">
            <el-option label="PLANNING" value="PLANNING" />
            <el-option label="WAITING_APPROVAL" value="WAITING_APPROVAL" />
            <el-option label="RUNNING" value="RUNNING" />
            <el-option label="SUCCEEDED" value="SUCCEEDED" />
            <el-option label="FAILED" value="FAILED" />
            <el-option label="CANCELLED" value="CANCELLED" />
          </el-select>
          <el-button @click="loadTasks">刷新</el-button>
        </div>

        <el-table :data="tasks" stripe>
          <el-table-column prop="title" label="任务标题" min-width="220" />
          <el-table-column prop="agentCode" label="专家/团队" width="160" />
          <el-table-column prop="status" label="状态" width="160">
            <template #default="{ row }">
              <MateBadge :type="statusBadge(row.status)">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column label="步数" width="100">
            <template #default="{ row }">{{ row.currentStep }} / {{ row.maxSteps }}</template>
          </el-table-column>
          <el-table-column label="Token 预算" width="160">
            <template #default="{ row }">
              <el-progress :percentage="tokenPct(row)" :stroke-width="6" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="goChat(row.id)">进入工作台</el-button>
              <el-button v-if="row.status === 'RUNNING' || row.status === 'WAITING_APPROVAL'" link type="danger" @click="cancel(row.id)">
                取消
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="待审批变更" name="approvals">
        <div v-if="!approvals.length" class="empty-tip">当前没有待审批的高危变更。</div>
        <HitlApprovalCard
          v-for="gate in approvals"
          :key="gate.id"
          :gate="gate"
          @approve="approve"
          @reject="reject"
        />
      </el-tab-pane>
    </el-tabs>
  </MatePageCard>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { MateBadge, MateMessage, MatePageCard, type BadgeType } from '@matecloud/ui'
import {
  agentApi,
  type AgentTaskView,
  type ApprovalGateView,
  type TaskStatus,
} from '@matecloud/core'
import HitlApprovalCard from './components/HitlApprovalCard.vue'

defineOptions({ name: 'AgentRunsView' })

const router = useRouter()
const tab = ref<'tasks' | 'approvals'>('tasks')
const statusFilter = ref<TaskStatus | undefined>(undefined)
const tasks = ref<AgentTaskView[]>([])
const approvals = ref<ApprovalGateView[]>([])

function statusBadge(status: TaskStatus): BadgeType {
  if (status === 'SUCCEEDED') return 'success'
  if (status === 'WAITING_APPROVAL') return 'warning'
  if (status === 'FAILED' || status === 'ROLLED_BACK') return 'danger'
  return 'info'
}

function tokenPct(row: AgentTaskView) {
  if (!row.tokenBudget) return 0
  return Math.min(100, Math.round((row.tokensUsed / row.tokenBudget) * 100))
}

async function loadTasks() {
  const res = await agentApi.listTasks({ status: statusFilter.value, limit: 50 })
  tasks.value = res.data || []
}

async function loadApprovals() {
  const res = await agentApi.listApprovals({ status: 'PENDING' })
  approvals.value = res.data || []
}

function goChat(id: string) {
  router.push({ path: '/agent/chat', query: { taskId: id } })
}

async function cancel(id: string) {
  await agentApi.cancelTask(id)
  MateMessage.info('任务已取消')
  await loadTasks()
}

async function approve(id: string, comment: string, sessionWide: boolean) {
  await agentApi.approveGate(id, { comment, sessionWide })
  MateMessage.success('已批准并执行')
  await Promise.all([loadTasks(), loadApprovals()])
}

async function reject(id: string, comment: string) {
  await agentApi.rejectGate(id, { comment })
  MateMessage.info('已拒绝')
  await Promise.all([loadTasks(), loadApprovals()])
}

onMounted(() => Promise.all([loadTasks(), loadApprovals()]))
</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 12px; }
.empty-tip { padding: 32px; text-align: center; color: var(--mc-text-muted, #94a3b8); font-size: 13px; }
</style>
