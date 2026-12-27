<template>
  <MatePageCard title="任务与审批" description="追踪智能体任务执行、L1/L2 人工审批队列、灰度发布预检与 Prometheus 自动回滚">
    <el-tabs v-model="tab">
      <el-tab-pane label="任务运行记录" name="tasks">
        <div class="toolbar">
          <AiAgentSelector
            v-model="agentFilter"
            :agents="profiles"
            variant="bar"
            allow-all
            :max-visible="5"
          />
          <el-select v-model="statusFilter" clearable placeholder="全部状态" style="width: 160px" @change="loadTasks">
            <el-option label="PLANNING" value="PLANNING" />
            <el-option label="WAITING_APPROVAL" value="WAITING_APPROVAL" />
            <el-option label="RUNNING" value="RUNNING" />
            <el-option label="SUCCEEDED" value="SUCCEEDED" />
            <el-option label="FAILED" value="FAILED" />
            <el-option label="ROLLED_BACK" value="ROLLED_BACK" />
            <el-option label="CANCELLED" value="CANCELLED" />
          </el-select>
          <el-button @click="loadTasks">刷新</el-button>
        </div>

        <el-table :data="displayedTasks" stripe>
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
          <el-table-column label="操作" width="230" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="goChat(row.id)">进入工作台</el-button>
              <el-button v-if="row.status === 'SUCCEEDED'" link type="success" @click="distillTask(row.id)">
                提炼技能
              </el-button>
              <el-button v-if="row.status === 'RUNNING' || row.status === 'WAITING_APPROVAL'" link type="danger" @click="cancel(row.id)">
                取消
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="待审批变更" name="approvals">
        <div v-if="!approvals.length" class="empty-tip">当前没有待审批的高危变更。</div>
        <div v-for="gate in approvals" :key="gate.id" class="approval-wrap">
          <HitlApprovalCard
            :gate="gate"
            @approve="approve"
            @reject="reject"
          />
          <div class="approval-extra">
            <el-button size="small" link type="primary" @click="openImPreview(gate.id)">
              预览 IM 审批卡（飞书 / 企微 / 钉钉）
            </el-button>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="发布与观测" name="releases">
        <div class="release-bar">
          <el-input v-model="releaseForm.serviceName" placeholder="服务名（如 mate-system）" style="width: 200px" />
          <el-input v-model="releaseForm.targetVersion" placeholder="目标版本（如 v2-canary）" style="width: 170px" />
          <el-input-number v-model="releaseForm.canaryWeight" :min="1" :max="100" controls-position="right" style="width: 120px" />
          <el-button :loading="preflightBusy" @click="handlePreflight">运行预检</el-button>
          <el-button type="primary" :loading="releaseBusy" @click="handleStartCanary">发起灰度发布</el-button>
          <el-button @click="loadReleases">刷新</el-button>
        </div>

        <el-alert
          v-if="preflightReport"
          :type="preflightReport.passed ? 'success' : 'error'"
          :title="`预检结果：${preflightReport.service} → ${preflightReport.targetVersion} (${preflightReport.passed ? '全部通过' : '存在阻塞项'})`"
          show-icon
          class="preflight-alert"
        >
          <ul class="preflight-list">
            <li v-for="c in preflightReport.checks" :key="c.name">
              <strong>[{{ c.passed ? 'PASS' : 'FAIL' }}] {{ c.name }}</strong>：{{ c.detail }}
            </li>
          </ul>
        </el-alert>

        <el-table :data="releases" stripe>
          <el-table-column prop="serviceName" label="服务" width="150" />
          <el-table-column label="版本 / 权重" width="170">
            <template #default="{ row }">
              {{ row.targetVersion }} ({{ row.canaryWeight }}%)
            </template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="160">
            <template #default="{ row }">
              <MateBadge :type="releaseBadge(row.status)">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column label="SLO 观测" min-width="200">
            <template #default="{ row }">
              <span v-if="row.observedErrorRate != null">
                错误率 {{ (row.observedErrorRate * 100).toFixed(2) }}% · P99 {{ Math.round(row.observedP99Ms || 0) }}ms · QPS {{ row.observedQps || 0 }}
              </span>
              <span v-else class="muted-cell">阈值 &le; {{ (row.sloErrorRateMax * 100).toFixed(1) }}% / {{ row.sloP99MsMax }}ms</span>
            </template>
          </el-table-column>
          <el-table-column prop="rollbackReason" label="备注 / 回滚原因" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="260" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'WAITING_APPROVAL' || row.status === 'PREFLIGHT'" link type="primary" @click="activate(row.id)">
                应用切流
              </el-button>
              <el-button v-if="row.status === 'CANARY_OBSERVING'" link type="primary" @click="observe(row.id)">
                SLO 观测
              </el-button>
              <el-button v-if="row.status === 'CANARY_OBSERVING'" link type="success" @click="promote(row.id)">
                全量发布
              </el-button>
              <el-button v-if="row.status === 'CANARY_OBSERVING' || row.status === 'WAITING_APPROVAL'" link type="danger" @click="rollback(row.id)">
                立即回滚
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="定时任务" name="schedules">
        <div class="toolbar">
          <el-button type="primary" @click="schedDrawerVisible = true">新建定时任务</el-button>
          <el-button @click="loadSchedules">刷新</el-button>
        </div>
        <el-table :data="schedules" stripe>
          <el-table-column prop="name" label="任务名称" min-width="180" />
          <el-table-column prop="agentCode" label="专家/团队" width="140" />
          <el-table-column prop="cronExpression" label="Cron" width="130" />
          <el-table-column prop="status" label="状态" width="110">
            <template #default="{ row }">
              <MateBadge :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="runCount" label="执行次数" width="90" />
          <el-table-column prop="lastRunStatus" label="最近状态" width="120" />
          <el-table-column label="操作" width="220" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="triggerSchedule(row.id)">立即触发</el-button>
              <el-button link type="warning" @click="toggleSchedule(row.id, row.status !== 'ACTIVE')">
                {{ row.status === 'ACTIVE' ? '暂停' : '启用' }}
              </el-button>
              <el-button link type="danger" @click="deleteSchedule(row.id)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="项目空间" name="projects">
        <div class="toolbar">
          <el-input v-model="projForm.projectCode" placeholder="项目编码（如 proj-order）" style="width: 170px" />
          <el-input v-model="projForm.name" placeholder="项目名称" style="width: 160px" />
          <el-input v-model="projForm.repoUrl" placeholder="仓库地址（可选）" style="width: 240px" />
          <el-button type="primary" @click="handleCreateProject">新建项目空间</el-button>
          <el-button @click="loadProjects">刷新</el-button>
        </div>
        <el-table :data="projects" stripe>
          <el-table-column prop="projectCode" label="项目编码" width="160" />
          <el-table-column prop="name" label="名称" width="180" />
          <el-table-column prop="defaultAgentCode" label="默认团队/专家" width="160" />
          <el-table-column prop="defaultBranch" label="默认分支" width="100" />
          <el-table-column prop="status" label="状态" width="110">
            <template #default="{ row }">
              <MateBadge :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column prop="repoUrl" label="仓库" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button link type="warning" @click="toggleArchiveProject(row.id, row.status === 'ACTIVE')">
                {{ row.status === 'ACTIVE' ? '归档' : '启用' }}
              </el-button>
              <el-button v-if="row.status === 'ARCHIVED'" link type="danger" @click="deleteProject(row.id)">
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="Browser AI+" name="browser">
        <div class="toolbar">
          <el-input v-model="browserForm.title" placeholder="会话标题（如 登录冒烟）" style="width: 190px" />
          <el-input v-model="browserForm.startUrl" placeholder="起始 URL（仅 http/https）" style="width: 280px" />
          <el-button type="primary" @click="handleCreateBrowser">创建会话</el-button>
          <el-button @click="loadBrowserSessions">刷新</el-button>
        </div>
        <el-table :data="browserSessions" stripe>
          <el-table-column prop="title" label="标题" width="180" />
          <el-table-column prop="startUrl" label="起始 URL" min-width="240" show-overflow-tooltip />
          <el-table-column prop="viewport" label="视口" width="110" />
          <el-table-column prop="status" label="状态" width="120">
            <template #default="{ row }">
              <MateBadge :type="row.status === 'RECORDING' ? 'warning' : 'info'">{{ row.status }}</MateBadge>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="260" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="toggleBrowserRec(row.id, row.status !== 'RECORDING')">
                {{ row.status === 'RECORDING' ? '停止录制' : '开始录制' }}
              </el-button>
              <el-button link type="success" @click="previewBrowserScript(row.id)">导出脚本</el-button>
              <el-button link type="danger" @click="removeBrowserSession(row.id)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <pre v-if="exportedScript" class="im-pre" style="margin-top: 12px">{{ exportedScript }}</pre>
      </el-tab-pane>

      <el-tab-pane label="Terminal AI+" name="terminal">
        <div class="toolbar">
          <el-input v-model="termCommand" placeholder="输入命令进行沙箱安全评估与解读（如 mvn test -pl mate-agent）" style="width: 420px" @keydown.enter="handleAnalyzeCmd" />
          <el-button type="primary" @click="handleAnalyzeCmd">安全解读</el-button>
        </div>
        <div v-if="termAdvice" class="term-advice-wrap">
          <AiRiskBadge :level="termAdvice.riskLevel" compact />
          <el-alert
            :type="termAdvice.allowed ? (termAdvice.riskLevel === 'L2' ? 'warning' : 'success') : 'error'"
            :title="termAdvice.explanation"
            :description="[...termAdvice.warnings, termAdvice.suggestedFix].filter(Boolean).join(' · ') || '可安全执行'"
            show-icon
            style="flex: 1"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <MateDrawer v-model="schedDrawerVisible" title="新建定时任务" size="460px">
      <el-form :model="schedForm" label-position="top">
        <el-form-item label="任务名称"><el-input v-model="schedForm.name" placeholder="每日健康巡检" /></el-form-item>
        <el-form-item label="执行专家 / 团队">
          <AiAgentSelector
            v-model="schedForm.agentCode"
            :agents="profiles"
            variant="select"
            allow-create
            placeholder="选择执行专家或团队"
          />
        </el-form-item>
        <el-form-item label="Cron 表达式（5 段：分 时 日 月 周）">
          <el-input v-model="schedForm.cronExpression" placeholder="0 9 * * *" />
        </el-form-item>
        <el-form-item label="指令提示词"><el-input v-model="schedForm.prompt" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="schedDrawerVisible = false">取消</el-button>
        <el-button type="primary" @click="handleCreateSchedule">保存</el-button>
      </template>
    </MateDrawer>

    <MateDrawer v-model="imDrawerVisible" title="IM 审批卡载荷预览" size="540px">
      <el-tabs v-model="imProviderTab" class="text-only-tabs">
        <el-tab-pane label="飞书" name="FEISHU" />
        <el-tab-pane label="企业微信" name="WECOM" />
        <el-tab-pane label="钉钉" name="DINGTALK" />
      </el-tabs>
      <div v-if="activeImPreview" class="im-preview-wrap">
        <div class="im-meta">{{ activeImPreview.detail }}</div>
        <pre class="im-pre">{{ activeImPreview.cardPayloadJson }}</pre>
      </div>
      <div v-else class="empty-tip">暂无预览数据</div>
    </MateDrawer>
  </MatePageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AiAgentSelector,
  AiRiskBadge,
  MateBadge,
  MateDrawer,
  MateMessage,
  MatePageCard,
  type BadgeType,
} from '@matecloud/ui'
import {
  agentApi,
  type AgentProfileView,
  type AgentProjectView,
  type AgentTaskView,
  type ApprovalGateView,
  type BrowserSessionView,
  type DeployReleaseView,
  type ImChannelProvider,
  type ImDispatchResult,
  type PreflightCheckReport,
  type ReleaseStatus,
  type ScheduledAgentTaskView,
  type TaskStatus,
  type TerminalCommandAdvice,
} from '@matecloud/core'
import HitlApprovalCard from './components/HitlApprovalCard.vue'

defineOptions({ name: 'AgentRunsView' })

const router = useRouter()
const tab = ref<'tasks' | 'approvals' | 'releases' | 'schedules' | 'projects' | 'browser' | 'terminal'>('tasks')
const termCommand = ref('git status')
const termAdvice = ref<TerminalCommandAdvice | null>(null)
const browserSessions = ref<BrowserSessionView[]>([])
const browserForm = reactive({ title: '', startUrl: 'https://example.com' })
const exportedScript = ref('')
const projects = ref<AgentProjectView[]>([])
const projForm = reactive({ projectCode: '', name: '', repoUrl: '' })
const statusFilter = ref<TaskStatus | undefined>(undefined)
const agentFilter = ref('')
const profiles = ref<AgentProfileView[]>([])
const tasks = ref<AgentTaskView[]>([])
const displayedTasks = computed(() =>
  agentFilter.value ? tasks.value.filter((t) => t.agentCode === agentFilter.value) : tasks.value,
)
const approvals = ref<ApprovalGateView[]>([])
const releases = ref<DeployReleaseView[]>([])
const schedules = ref<ScheduledAgentTaskView[]>([])
const schedDrawerVisible = ref(false)
const schedForm = reactive({
  name: '',
  agentCode: 'ops-sre',
  cronExpression: '0 9 * * *',
  prompt: '巡检平台健康状态与最近错误日志',
  deliveryChannel: 'SSE',
})

const releaseForm = reactive({
  serviceName: 'mate-system',
  targetVersion: 'v2-canary',
  canaryWeight: 10,
})
const preflightBusy = ref(false)
const releaseBusy = ref(false)
const preflightReport = ref<PreflightCheckReport | null>(null)

const imDrawerVisible = ref(false)
const imProviderTab = ref<ImChannelProvider>('FEISHU')
const imPreviews = ref<ImDispatchResult[]>([])
const activeImPreview = computed(() =>
  imPreviews.value.find((p) => p.provider === imProviderTab.value) || null,
)

function statusBadge(status: TaskStatus): BadgeType {
  if (status === 'SUCCEEDED') return 'success'
  if (status === 'WAITING_APPROVAL') return 'warning'
  if (status === 'FAILED' || status === 'ROLLED_BACK') return 'danger'
  return 'info'
}

function releaseBadge(status: ReleaseStatus): BadgeType {
  if (status === 'PROMOTED') return 'success'
  if (status === 'WAITING_APPROVAL' || status === 'CANARY_OBSERVING') return 'warning'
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

async function loadReleases() {
  const res = await agentApi.listReleases({ limit: 30 })
  releases.value = res.data || []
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
  MateMessage.success('已批准')
  await Promise.all([loadTasks(), loadApprovals(), loadReleases()])
}

async function reject(id: string, comment: string) {
  await agentApi.rejectGate(id, { comment })
  MateMessage.info('已拒绝')
  await Promise.all([loadTasks(), loadApprovals(), loadReleases()])
}

async function handlePreflight() {
  preflightBusy.value = true
  try {
    const res = await agentApi.runPreflight({
      serviceName: releaseForm.serviceName.trim(),
      targetVersion: releaseForm.targetVersion.trim(),
    })
    preflightReport.value = res.data
  } finally {
    preflightBusy.value = false
  }
}

async function handleStartCanary() {
  releaseBusy.value = true
  try {
    const res = await agentApi.startCanaryRelease({
      serviceName: releaseForm.serviceName.trim(),
      targetVersion: releaseForm.targetVersion.trim(),
      canaryWeight: releaseForm.canaryWeight,
    })
    if (res.data.status === 'FAILED') {
      MateMessage.warning('预检未通过，已阻断灰度发布')
    } else {
      MateMessage.success('已创建灰度发布与 L2 审批门禁')
    }
    await Promise.all([loadReleases(), loadApprovals()])
  } finally {
    releaseBusy.value = false
  }
}

async function activate(id: string) {
  await agentApi.activateRelease(id)
  MateMessage.success('灰度规则已写入网关，进入 SLO 观测窗口')
  await loadReleases()
}

async function observe(id: string) {
  const res = await agentApi.observeRelease(id)
  if (res.data.rolledBack) {
    MateMessage.warning(`SLO 违约，已自动回滚：${res.data.reason}`)
  } else {
    MateMessage.success(`SLO 健康：${res.data.reason}`)
  }
  await loadReleases()
}

async function promote(id: string) {
  await agentApi.promoteRelease(id)
  MateMessage.success('已全量切流至目标版本')
  await loadReleases()
}

async function rollback(id: string) {
  await agentApi.rollbackRelease(id, '控制台手动回滚')
  MateMessage.info('已恢复变更前网关基线规则')
  await loadReleases()
}

async function openImPreview(approvalId: string) {
  const res = await agentApi.previewImCards(approvalId)
  imPreviews.value = res.data || []
  imProviderTab.value = 'FEISHU'
  imDrawerVisible.value = true
}

async function loadSchedules() {
  const res = await agentApi.listSchedules()
  schedules.value = res.data || []
}

async function handleCreateSchedule() {
  await agentApi.createSchedule(schedForm)
  MateMessage.success('定时任务已创建')
  schedDrawerVisible.value = false
  Object.assign(schedForm, { name: '', agentCode: 'ops-sre', cronExpression: '0 9 * * *', prompt: '巡检平台健康状态与最近错误日志', deliveryChannel: 'SSE' })
  await loadSchedules()
}

async function toggleSchedule(id: string, active: boolean) {
  await agentApi.toggleSchedule(id, active)
  await loadSchedules()
}

async function triggerSchedule(id: string) {
  await agentApi.triggerSchedule(id)
  MateMessage.success('已立即触发定时任务')
  await Promise.all([loadSchedules(), loadTasks()])
}

async function deleteSchedule(id: string) {
  await agentApi.deleteSchedule(id)
  await loadSchedules()
}

async function loadProjects() {
  const res = await agentApi.listProjects()
  projects.value = res.data || []
}

async function handleCreateProject() {
  if (!projForm.projectCode.trim() || !projForm.name.trim()) return
  await agentApi.createProject({ ...projForm })
  MateMessage.success('项目空间已创建')
  Object.assign(projForm, { projectCode: '', name: '', repoUrl: '' })
  await loadProjects()
}

async function toggleArchiveProject(id: string, archived: boolean) {
  await agentApi.archiveProject(id, archived)
  await loadProjects()
}

async function deleteProject(id: string) {
  await agentApi.deleteProject(id)
  await loadProjects()
}

async function distillTask(taskId: string) {
  const res = await agentApi.distillFromTask(taskId)
  MateMessage.success(`已生成技能候选：${res.data.proposedTitle}`)
}

async function loadBrowserSessions() {
  const res = await agentApi.listBrowserSessions()
  browserSessions.value = res.data || []
}

async function handleCreateBrowser() {
  if (!browserForm.title.trim() || !browserForm.startUrl.trim()) return
  await agentApi.createBrowserSession({ ...browserForm })
  MateMessage.success('浏览器会话已创建')
  Object.assign(browserForm, { title: '', startUrl: 'https://example.com' })
  await loadBrowserSessions()
}

async function toggleBrowserRec(id: string, recording: boolean) {
  await agentApi.toggleBrowserRecording(id, recording)
  await loadBrowserSessions()
}

async function previewBrowserScript(id: string) {
  const res = await agentApi.exportBrowserScript(id)
  exportedScript.value = res.data || ''
}

async function removeBrowserSession(id: string) {
  await agentApi.deleteBrowserSession(id)
  await loadBrowserSessions()
}

async function handleAnalyzeCmd() {
  if (!termCommand.value.trim()) return
  const res = await agentApi.analyzeTerminalCommand(termCommand.value.trim())
  termAdvice.value = res.data || null
}

async function loadProfiles() {
  const res = await agentApi.listProfiles()
  profiles.value = res.data || []
}

onMounted(() => Promise.all([loadProfiles(), loadTasks(), loadApprovals(), loadReleases(), loadSchedules(), loadProjects(), loadBrowserSessions()]))
</script>

<style scoped>
.toolbar, .release-bar { display: flex; gap: 10px; margin-bottom: 12px; flex-wrap: wrap; align-items: center; }
.empty-tip { padding: 32px; text-align: center; color: var(--mc-text-muted, #676f83); font-size: 13px; }
.approval-wrap { margin-bottom: 10px; }
.approval-extra { padding: 4px 2px 0; text-align: right; }
.preflight-alert { margin-bottom: 12px; }
.term-advice-wrap { display: flex; align-items: flex-start; gap: 10px; margin-bottom: 12px; }
.preflight-list { margin: 6px 0 0; padding-left: 18px; font-size: 12px; line-height: 1.6; }
.muted-cell { font-size: 12px; color: var(--mc-text-muted, #94a3b8); }
.im-preview-wrap { display: flex; flex-direction: column; gap: 8px; }
.im-meta { font-size: 12px; color: var(--mc-text-secondary, #475569); }
.im-pre {
  margin: 0; padding: 12px; border-radius: 8px; background: #0f172a; color: #e2e8f0;
  font-size: 11.5px; line-height: 1.5; overflow: auto; max-height: 60vh;
}
</style>
