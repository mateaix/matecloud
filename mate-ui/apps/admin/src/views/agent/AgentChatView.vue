<template>
  <div class="agent-studio">
    <!-- Left column: expert/team switcher + task sessions -->
    <aside class="studio-left">
      <div class="sl-head">
        <span class="sl-brand">智能体工作台</span>
        <el-button type="primary" size="small" @click="startNewSession">
          <Plus :size="14" /> 新会话
        </el-button>
      </div>

      <div class="sl-section">
        <div class="sl-label">专家与团队</div>
        <div class="sl-profile-list">
          <button
            v-for="p in profiles"
            :key="p.id"
            type="button"
            class="sl-profile"
            :class="{ active: selectedProfile?.code === p.code }"
            @click="selectedProfile = p"
          >
            <span class="sl-avatar" :class="{ team: p.kind === 'TEAM' }">
              <Users v-if="p.kind === 'TEAM'" :size="14" />
              <Bot v-else :size="14" />
            </span>
            <span class="sl-pname">{{ p.name }}</span>
            <span v-if="p.kind === 'TEAM'" class="sl-team-badge">团队</span>
          </button>
        </div>
      </div>

      <div class="sl-section grow">
        <div class="sl-label">最近任务</div>
        <div class="sl-sessions">
          <button
            v-for="t in tasks"
            :key="t.id"
            type="button"
            class="sl-session"
            :class="{ active: activeTask?.task.id === t.id }"
            @click="openTask(t.id)"
          >
            <div class="ss-top">
              <span class="ss-title">{{ t.title }}</span>
              <span v-if="t.status === 'WAITING_APPROVAL'" class="ss-dot warn" title="等待审批" />
              <span v-else-if="t.status === 'SUCCEEDED'" class="ss-dot ok" title="已完成" />
            </div>
            <div class="ss-meta">{{ t.agentCode }} · {{ t.status }}</div>
          </button>
        </div>
      </div>
    </aside>

    <!-- Center column: chat stream + inline cards + composer -->
    <section class="studio-center">
      <header class="sc-header">
        <div class="sc-head-left">
          <span class="sc-title">{{ activeTask ? activeTask.task.title : (selectedProfile?.name || '选择专家或团队') }}</span>
          <span v-if="activeTask" class="sc-status">{{ activeTask.task.status }}</span>
          <span v-if="selectedProfile?.kind === 'TEAM'" class="sc-team-tag">
            团队主持 · 仅调度
          </span>
        </div>
        <div class="sc-head-right">
          <button
            type="button"
            class="llm-head-pill"
            :class="{ unconfigured: !hasActiveLlm }"
            title="点击前往模型管理配置真实大模型"
            @click="router.push('/agent/models')"
          >
            <span class="llm-dot" />
            <img
              v-if="hasActiveLlm && activeProviderCode"
              :src="getProviderLogo(activeProviderCode)"
              class="llm-logo"
              alt=""
            />
            <Cpu v-else :size="12" />
            <span>{{ activeModelLabel }}</span>
          </button>
          <div v-if="teamMembers.length" class="team-strip" title="团队成员">
            <span v-for="m in teamMembers" :key="m" class="tm-pill">@{{ m }}</span>
          </div>
          <button
            v-if="activeTask"
            type="button"
            class="ws-head-pill"
            :class="{ handoff: activeTask.workspace?.handoffStatus === 'USER_CONTROL' }"
            @click="openDockTab(activeTask.workspace?.handoffStatus === 'USER_CONTROL' ? 'handoff' : 'files')"
          >
            {{ activeTask.workspace?.branchName || '隔离工作区' }}
            <span v-if="activeTask.workspace?.handoffStatus === 'USER_CONTROL'">· 人工接管</span>
          </button>
          <el-button
            v-if="activeTask && !isTerminal(activeTask.task.status)"
            size="small"
            plain
            type="danger"
            @click="handleCancel"
          >
            停止
          </el-button>
          <el-button size="small" plain @click="dockOpen = !dockOpen">
            <PanelRight :size="14" /> Dock
          </el-button>
        </div>
      </header>

      <div ref="scrollRef" class="sc-stream">
        <div v-if="!activeTask" class="sc-welcome">
          <Bot :size="36" class="sc-welcome-icon" />
          <h2>{{ selectedProfile?.name || 'MateCloud Agent Studio' }}</h2>
          <p>{{ selectedProfile?.description || '选择左侧专家或团队，下达诊断、规划或变更指令。' }}</p>
          <div class="sc-prompts">
            <button type="button" class="prompt-chip" @click="quickSend('巡检当前平台健康状态与错误日志')">
              巡检当前平台健康状态与错误日志
            </button>
            <button type="button" class="prompt-chip" @click="quickSend('评估 mate-system 10% 灰度切流并等待审批')">
              评估 mate-system 10% 灰度切流
            </button>
          </div>
        </div>

        <template v-else>
          <TeamDelegationStrip
            v-if="activeTask.delegations && activeTask.delegations.length"
            :delegations="activeTask.delegations"
          />

          <AssistantProcessSummary
            v-if="toolSteps.length"
            :steps="toolSteps"
            @inspect="openDock"
          />

          <div v-for="s in timelineSteps" :key="s.id" class="msg-row" :class="msgRoleClass(s)">
            <PlanReadyCard
              v-if="s.kind === 'PLAN'"
              :markdown="s.contentSummary || ''"
              :waiting="activeTask.task.status === 'WAITING_APPROVAL' && pendingApprovals.length === 0"
              :busy="busy"
              @approve="handleApprovePlan"
              @revise="draft = '请补充约束条件后再执行：'"
            />

            <div v-else-if="s.kind === 'MESSAGE'" class="msg-bubble">
              <div class="msg-speaker">{{ s.speakerName || s.speakerAgentId || 'Assistant' }}</div>
              <div class="msg-text markdown-body" v-html="renderMarkdown(s.contentSummary || '')" />
            </div>
          </div>

          <HitlApprovalCard
            v-for="gate in activeTask.approvals"
            :key="gate.id"
            :gate="gate"
            :busy="busy"
            @approve="handleApproveGate"
            @reject="handleRejectGate"
          />

          <AskQuestionCard
            v-if="activeTask.task.status === 'WAITING_APPROVAL' && pendingApprovals.length === 0"
            question="执行前请确认策略："
            :options="['按计划执行 L0 诊断', '补充日志 traceId 后再诊断']"
            @answer="onQuickAnswer"
          />
        </template>
      </div>

      <!-- Engineering Composer -->
      <footer class="sc-composer">
        <div v-if="queuedMessages.length" class="queued-bar">
          已排队 {{ queuedMessages.length }} 条消息，将在当前步骤完成后自动发送
        </div>
        <div class="quick-insert-bar">
          <button
            v-for="slash in SLASH_COMMANDS"
            :key="slash.token"
            type="button"
            class="qi-chip slash"
            @click="insertToken(slash.insert)"
          >
            {{ slash.token }}
          </button>
          <span v-if="mentionTargets.length" class="qi-sep" />
          <button
            v-for="m in mentionTargets"
            :key="m"
            type="button"
            class="qi-chip mention"
            @click="insertToken(`@${m} `)"
          >
            @{{ m }}
          </button>
        </div>
        <textarea
          v-model="draft"
          class="composer-input"
          rows="2"
          placeholder="输入目标或排障指令；输入「灰度」可体验 L2 人工审批门禁…"
          @keydown.enter.exact.prevent="handleSend"
        />
        <div class="composer-bar">
          <div class="cb-left">
            <el-select v-model="mode" size="small" style="width: 110px">
              <el-option label="规划模式" value="PLAN" />
              <el-option label="对话模式" value="CHAT" />
              <el-option label="自动执行" value="AUTO" />
            </el-select>
            <el-select v-model="hitlPolicy" size="small" style="width: 120px">
              <el-option label="先计划后审" value="PLAN_FIRST" />
              <el-option label="严格审批" value="STRICT" />
              <el-option label="低风险自动" value="AUTO" />
            </el-select>
            <span class="cb-hint">L0 自动 · L2 必审</span>
          </div>
          <div class="cb-right">
            <ContextWindowRing
              :used="activeTask?.task.tokensUsed || 0"
              :budget="activeTask?.task.tokenBudget || 64000"
            />
            <el-button type="primary" size="small" :loading="busy" @click="handleSend">
              <Send :size="14" /> 发送
            </el-button>
          </div>
        </div>
      </footer>
    </section>

    <!-- Right column: collapsible artifact / workspace / terminal / handoff dock -->
    <AgentDockPanel
      v-if="dockOpen"
      :task-id="activeTask?.task.id || null"
      :step="inspectedStep"
      :workspace="activeTask?.workspace || null"
      :initial-tab="dockTab"
      @close="dockOpen = false"
      @workspace-updated="onWorkspaceUpdated"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Bot, Cpu, PanelRight, Plus, Send, Users } from 'lucide-vue-next'
import { MateMessage, renderMarkdown } from '@matecloud/ui'
import { getProviderLogo } from '@/utils/providerIcons'
import {
  agentApi,
  type ActiveModelPoolView,
  type AgentProfileView,
  type AgentStepView,
  type AgentTaskDetailView,
  type AgentTaskView,
  type AgentWorkspaceView,
  type HitlPolicy,
  type TaskMode,
  type TaskStatus,
} from '@matecloud/core'
import HitlApprovalCard from './components/HitlApprovalCard.vue'
import PlanReadyCard from './components/PlanReadyCard.vue'
import AskQuestionCard from './components/AskQuestionCard.vue'
import AssistantProcessSummary from './components/AssistantProcessSummary.vue'
import ContextWindowRing from './components/ContextWindowRing.vue'
import AgentDockPanel, { type DockTabKey } from './components/AgentDockPanel.vue'
import TeamDelegationStrip from './components/TeamDelegationStrip.vue'

defineOptions({ name: 'AgentChatView' })

const route = useRoute()
const router = useRouter()
const profiles = ref<AgentProfileView[]>([])
const tasks = ref<AgentTaskView[]>([])
const modelPool = ref<ActiveModelPoolView | null>(null)
const selectedProfile = ref<AgentProfileView | null>(null)
const activeTask = ref<AgentTaskDetailView | null>(null)
const inspectedStep = ref<AgentStepView | null>(null)
const dockOpen = ref(false)
const dockTab = ref<DockTabKey>('artifact')
const busy = ref(false)
const draft = ref('')
const mode = ref<TaskMode>('PLAN')
const hitlPolicy = ref<HitlPolicy>('PLAN_FIRST')
const queuedMessages = ref<string[]>([])
const scrollRef = ref<HTMLElement | null>(null)

const toolSteps = computed(() =>
  (activeTask.value?.steps || []).filter((s) => s.kind === 'TOOL_RESULT' || s.kind === 'TOOL_CALL'),
)
const timelineSteps = computed(() =>
  (activeTask.value?.steps || []).filter((s) => s.kind === 'PLAN' || s.kind === 'MESSAGE'),
)
const pendingApprovals = computed(() =>
  (activeTask.value?.approvals || []).filter((a) => a.status === 'PENDING'),
)
const teamMembers = computed(() =>
  selectedProfile.value?.kind === 'TEAM' ? selectedProfile.value.memberCodes : [],
)
const hasActiveLlm = computed(() =>
  Boolean(selectedProfile.value?.modelCode || modelPool.value?.activeChatModel),
)
const activeProviderCode = computed(() => {
  const bound = selectedProfile.value?.modelCode
  if (bound && bound.includes('/')) {
    return bound.slice(0, bound.indexOf('/'))
  }
  return modelPool.value?.activeChatProviderCode || ''
})
const activeModelLabel = computed(() => {
  if (selectedProfile.value?.modelCode) return selectedProfile.value.modelCode
  if (modelPool.value?.activeChatModel) {
    const prov = modelPool.value.activeChatProviderCode
    return prov ? `${prov}/${modelPool.value.activeChatModel}` : modelPool.value.activeChatModel
  }
  return '未配置模型'
})
const SLASH_COMMANDS = [
  { token: '/plan', insert: '/plan 制定分步排障与验证计划：' },
  { token: '/status', insert: '巡检当前平台健康状态与错误日志' },
  { token: '/gray', insert: '评估 mate-system 10% 灰度切流并等待审批' },
]
const mentionTargets = computed(() => {
  if (teamMembers.value.length) return teamMembers.value
  return profiles.value.filter((p) => p.kind === 'EXPERT').slice(0, 4).map((p) => p.code)
})

const SSE_REFRESH_EVENTS = new Set([
  'plan.ready',
  'tool.result',
  'approval.required',
  'approval.decided',
  'approval.im_notified',
  'task.status',
  'team.member.started',
  'team.member.completed',
  'handoff.taken',
  'handoff.resumed',
  'release.waiting_approval',
  'release.canary_active',
  'release.promoted',
  'release.rolled_back',
])
let streamAbort: AbortController | null = null
let streamRefreshing = false

function insertToken(token: string) {
  const prefix = draft.value && !draft.value.endsWith(' ') ? ' ' : ''
  draft.value = `${draft.value}${prefix}${token}`
}

function stopStream() {
  if (streamAbort) {
    streamAbort.abort()
    streamAbort = null
  }
}

function buildAuthHeaders(): Record<string, string> {
  const headers: Record<string, string> = { Accept: 'text/event-stream' }
  const token = localStorage.getItem('mate_token')
  if (token) {
    const headerName = localStorage.getItem('mate_token_name') || 'Authorization'
    headers[headerName] = token.startsWith('Bearer ') ? token : `Bearer ${token}`
  }
  const tenantId = localStorage.getItem('mate_tenant_id')
  if (tenantId) {
    headers['X-Tenant-Id'] = tenantId
  }
  return headers
}

async function refreshTaskSnapshot(taskId: string, refreshList: boolean) {
  if (streamRefreshing) return
  streamRefreshing = true
  try {
    const res = await agentApi.getTask(taskId)
    if (activeTask.value?.task.id === taskId) {
      activeTask.value = res.data
      if (isTerminal(res.data.task.status)) {
        stopStream()
      }
      await nextTick()
      if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
    }
    if (refreshList) {
      const listRes = await agentApi.listTasks({ limit: 30 })
      tasks.value = listRes.data || []
    }
  } catch {
    // Silent refresh failure — next event or manual action will resync.
  } finally {
    streamRefreshing = false
  }
}

function startStream(taskId: string) {
  stopStream()
  const controller = new AbortController()
  streamAbort = controller
  void (async () => {
    try {
      const res = await fetch(`/api/v1/agent/tasks/${encodeURIComponent(taskId)}/stream`, {
        method: 'GET',
        headers: buildAuthHeaders(),
        signal: controller.signal,
      })
      if (!res.ok || !res.body) return
      const reader = res.body.getReader()
      const decoder = new TextDecoder()
      let buffer = ''
      while (!controller.signal.aborted) {
        const { value, done } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })
        const frames = buffer.split('\n\n')
        buffer = frames.pop() || ''
        for (const frame of frames) {
          let eventType = ''
          let dataLine = ''
          for (const line of frame.split('\n')) {
            if (line.startsWith('event:')) eventType = line.slice(6).trim()
            else if (line.startsWith('data:')) dataLine += line.slice(5).trim()
          }
          if (!eventType && dataLine) {
            try {
              const parsed = JSON.parse(dataLine)
              eventType = parsed?.type || ''
            } catch {
              // ignore non-JSON heartbeat payloads
            }
          }
          if (SSE_REFRESH_EVENTS.has(eventType)) {
            await refreshTaskSnapshot(taskId, eventType !== 'tool.result')
          }
        }
      }
    } catch (err: any) {
      if (err?.name !== 'AbortError') {
        // Ignore transient stream disconnects.
      }
    }
  })()
}

function applyAgentCodeQuery(code: unknown) {
  if (typeof code !== 'string' || !code) return false
  const matched = profiles.value.find((p) => p.code === code)
  if (matched) {
    selectedProfile.value = matched
    return true
  }
  return false
}

function isTerminal(status: TaskStatus) {
  return status === 'SUCCEEDED' || status === 'FAILED' || status === 'CANCELLED' || status === 'ROLLED_BACK'
}

function msgRoleClass(s: AgentStepView) {
  return (s.contentSummary || '').startsWith('用户目标：') ? 'is-user' : 'is-assistant'
}

function openDock(step: AgentStepView) {
  inspectedStep.value = step
  dockTab.value = 'artifact'
  dockOpen.value = true
}

function openDockTab(tab: DockTabKey) {
  dockTab.value = tab
  dockOpen.value = true
}

function onWorkspaceUpdated(ws: AgentWorkspaceView) {
  if (activeTask.value) {
    activeTask.value = { ...activeTask.value, workspace: ws }
  }
}

function startNewSession() {
  stopStream()
  activeTask.value = null
  inspectedStep.value = null
  draft.value = ''
}

async function loadBootstrap() {
  const [pRes, tRes, mpRes] = await Promise.all([
    agentApi.listProfiles({ enabledOnly: true }),
    agentApi.listTasks({ limit: 30 }),
    agentApi.getActiveModelPool().catch(() => ({ data: null as ActiveModelPoolView | null })),
  ])
  profiles.value = pRes.data || []
  tasks.value = tRes.data || []
  modelPool.value = mpRes.data || null
  const queryTaskId = typeof route.query.taskId === 'string' ? route.query.taskId : ''
  if (queryTaskId) {
    await openTask(queryTaskId)
  } else {
    const applied = applyAgentCodeQuery(route.query.agentCode)
    if (!applied && !selectedProfile.value && profiles.value.length) {
      selectedProfile.value = profiles.value[0]
    }
  }
}

async function openTask(taskId: string) {
  stopStream()
  const res = await agentApi.getTask(taskId)
  activeTask.value = res.data
  const found = profiles.value.find((p) => p.code === res.data.task.agentCode)
  if (found) selectedProfile.value = found
  if (!isTerminal(res.data.task.status)) {
    startStream(taskId)
  }
  await nextTick()
  if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
}

async function quickSend(text: string) {
  draft.value = text
  await handleSend()
}

async function handleSend() {
  const text = draft.value.trim()
  if (!text) return
  if (busy.value) {
    queuedMessages.value.push(text)
    draft.value = ''
    return
  }
  if (!selectedProfile.value) {
    MateMessage.warning('请先选择左侧专家或团队')
    return
  }
  busy.value = true
  draft.value = ''
  try {
    if (!activeTask.value || isTerminal(activeTask.value.task.status)) {
      const res = await agentApi.createTask({
        agentCode: selectedProfile.value.code,
        goal: text,
        mode: mode.value,
        hitlPolicy: hitlPolicy.value,
      })
      activeTask.value = res.data
      if (!isTerminal(res.data.task.status)) {
        startStream(res.data.task.id)
      } else {
        stopStream()
      }
    } else {
      const res = await agentApi.postMessage(activeTask.value.task.id, text)
      activeTask.value = res.data
      if (isTerminal(res.data.task.status)) {
        stopStream()
      }
    }
    const listRes = await agentApi.listTasks({ limit: 30 })
    tasks.value = listRes.data || []
    await nextTick()
    if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
  } finally {
    busy.value = false
    if (queuedMessages.value.length) {
      const nextMsg = queuedMessages.value.shift() || ''
      await nextTick()
      draft.value = nextMsg
      void handleSend()
    }
  }
}

async function handleApprovePlan() {
  if (!activeTask.value) return
  busy.value = true
  try {
    const res = await agentApi.approvePlan(activeTask.value.task.id)
    activeTask.value = res.data
    const listRes = await agentApi.listTasks({ limit: 30 })
    tasks.value = listRes.data || []
  } finally {
    busy.value = false
  }
}

async function handleApproveGate(id: string, comment: string, sessionWide: boolean) {
  if (!activeTask.value) return
  busy.value = true
  try {
    await agentApi.approveGate(id, { comment, sessionWide })
    await openTask(activeTask.value.task.id)
    MateMessage.success('审批已通过')
  } finally {
    busy.value = false
  }
}

async function handleRejectGate(id: string, comment: string) {
  if (!activeTask.value) return
  busy.value = true
  try {
    await agentApi.rejectGate(id, { comment })
    await openTask(activeTask.value.task.id)
    MateMessage.info('已拒绝变更')
  } finally {
    busy.value = false
  }
}

async function handleCancel() {
  if (!activeTask.value) return
  const res = await agentApi.cancelTask(activeTask.value.task.id)
  activeTask.value = res.data
}

function onQuickAnswer(opt: string) {
  if (opt.includes('执行')) {
    handleApprovePlan()
  } else {
    draft.value = '补充 traceId：'
  }
}

watch(() => route.query.taskId, (id) => {
  if (typeof id === 'string' && id) openTask(id)
})

watch(() => route.query.agentCode, (code) => {
  if (applyAgentCodeQuery(code) && !route.query.taskId) {
    startNewSession()
  }
})

onBeforeUnmount(stopStream)

onMounted(loadBootstrap)
</script>

<style scoped>
.agent-studio {
  flex: 1;
  display: flex;
  min-height: 0;
  height: 100%;
  background: var(--mc-surface, #fff);
  overflow: hidden;
}
.studio-left {
  width: 248px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border-right: 1px solid var(--mc-divider-subtle, #e2e8f0);
  background: var(--mc-surface-muted, #f8fafc);
  min-height: 0;
}
.sl-head {
  height: 46px;
  padding: 0 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.sl-brand { font-size: 13px; font-weight: 600; }
.sl-section { padding: 10px; display: flex; flex-direction: column; gap: 6px; }
.sl-section.grow { flex: 1; min-height: 0; overflow-y: auto; border-top: 1px solid var(--mc-divider-subtle, #e2e8f0); }
.sl-label { font-size: 11px; font-weight: 600; color: var(--mc-text-muted, #64748b); padding: 0 4px; }
.sl-profile-list, .sl-sessions { display: flex; flex-direction: column; gap: 3px; }
.sl-profile {
  display: flex; align-items: center; gap: 8px; padding: 6px 8px;
  border: none; background: transparent; border-radius: 8px; cursor: pointer;
  font-size: 13px; color: var(--mc-text-primary, #0f172a); text-align: left;
}
.sl-profile:hover { background: rgb(15 23 42 / 0.05); }
.sl-profile.active { background: rgb(37 99 235 / 0.1); color: #1d4ed8; font-weight: 600; }
.sl-avatar {
  width: 24px; height: 24px; border-radius: 6px;
  display: inline-flex; align-items: center; justify-content: center;
  background: rgb(37 99 235 / 0.12); color: #2563eb; flex-shrink: 0;
}
.sl-avatar.team { background: rgb(124 58 237 / 0.12); color: #7c3aed; }
.sl-pname { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sl-team-badge { font-size: 10px; padding: 1px 5px; border-radius: 999px; background: rgb(124 58 237 / 0.12); color: #6d28d9; }
.sl-session {
  border: none; background: transparent; border-radius: 8px; padding: 7px 8px;
  cursor: pointer; text-align: left;
}
.sl-session:hover { background: rgb(15 23 42 / 0.05); }
.sl-session.active { background: var(--mc-surface, #fff); box-shadow: 0 1px 4px rgb(15 23 42 / 0.08); }
.ss-top { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.ss-title { font-size: 12.5px; color: var(--mc-text-primary, #0f172a); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ss-meta { font-size: 11px; color: var(--mc-text-muted, #94a3b8); margin-top: 2px; }
.ss-dot { width: 7px; height: 7px; border-radius: 50%; flex-shrink: 0; }
.ss-dot.warn { background: #f59e0b; }
.ss-dot.ok { background: #10b981; }

.studio-center { flex: 1; min-width: 0; display: flex; flex-direction: column; min-height: 0; }
.sc-header {
  height: 46px; padding: 0 16px; display: flex; align-items: center; justify-content: space-between; gap: 10px;
  border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.sc-head-left, .sc-head-right { display: flex; align-items: center; gap: 8px; min-width: 0; }
.sc-title { font-size: 14px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sc-status { font-size: 11px; padding: 1px 7px; border-radius: 999px; background: rgb(59 130 246 / 0.1); color: #1d4ed8; font-weight: 600; }
.sc-team-tag { font-size: 11px; padding: 1px 7px; border-radius: 999px; background: rgb(124 58 237 / 0.1); color: #6d28d9; }
.team-strip { display: flex; gap: 4px; }
.tm-pill { font-size: 11px; padding: 1px 6px; border-radius: 999px; background: var(--mc-surface-muted, #f1f5f9); color: var(--mc-text-secondary, #475569); }
.ws-head-pill {
  border: 1px solid var(--mc-border, #cbd5e1); background: var(--mc-surface-muted, #f8fafc);
  color: var(--mc-text-secondary, #475569); border-radius: 999px; padding: 3px 9px;
  font-size: 11px; font-family: ui-monospace, monospace; cursor: pointer; max-width: 190px;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.ws-head-pill:hover { border-color: #2563eb; color: #2563eb; }
.ws-head-pill.handoff { background: #fef3c7; border-color: #f59e0b; color: #92400e; }
.llm-head-pill {
  display: inline-flex; align-items: center; gap: 5px;
  border: 1px solid rgb(16 185 129 / 0.35); background: rgb(16 185 129 / 0.08);
  color: #047857; border-radius: 999px; padding: 3px 9px;
  font-size: 11px; font-family: ui-monospace, monospace; cursor: pointer;
  max-width: 210px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.llm-head-pill:hover { border-color: #059669; background: rgb(16 185 129 / 0.14); }
.llm-head-pill .llm-dot { width: 6px; height: 6px; border-radius: 50%; background: #10b981; flex-shrink: 0; }
.llm-head-pill .llm-logo { width: 14px; height: 14px; object-fit: contain; border-radius: 3px; flex-shrink: 0; }
.llm-head-pill.unconfigured {
  border-color: rgb(245 158 11 / 0.45); background: rgb(245 158 11 / 0.1); color: #b45309;
}
.llm-head-pill.unconfigured .llm-dot { background: #f59e0b; }

.sc-stream { flex: 1; overflow-y: auto; padding: 16px 20px; display: flex; flex-direction: column; gap: 10px; }
.sc-welcome { margin: auto; text-align: center; max-width: 520px; padding: 32px 16px; color: var(--mc-text-secondary, #475569); }
.sc-welcome-icon { color: #2563eb; margin-bottom: 10px; }
.sc-welcome h2 { margin: 0 0 6px; font-size: 18px; color: var(--mc-text-primary, #0f172a); }
.sc-welcome p { margin: 0 0 18px; font-size: 13px; line-height: 1.6; }
.sc-prompts { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; }
.prompt-chip {
  border: 1px solid var(--mc-border, #cbd5e1); background: var(--mc-surface-muted, #f8fafc);
  border-radius: 999px; padding: 6px 14px; font-size: 12.5px; cursor: pointer;
}
.prompt-chip:hover { border-color: #2563eb; color: #2563eb; }

.msg-row { display: flex; flex-direction: column; }
.msg-bubble {
  border-radius: 10px; padding: 10px 14px; background: var(--mc-surface-muted, #f8fafc);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.msg-row.is-user .msg-bubble { background: rgb(239 246 255 / 0.8); border-color: #bfdbfe; align-self: flex-end; max-width: 82%; }
.msg-speaker { font-size: 11px; font-weight: 600; color: var(--mc-text-muted, #64748b); margin-bottom: 4px; }
.msg-text { font-size: 13px; line-height: 1.6; }

.sc-composer { border-top: 1px solid var(--mc-divider-subtle, #e2e8f0); padding: 8px 16px 12px; background: var(--mc-surface, #fff); }
.queued-bar { font-size: 11.5px; color: #b45309; background: #fffbeb; padding: 4px 10px; border-radius: 6px; margin-bottom: 6px; }
.quick-insert-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 5px; margin-bottom: 6px; }
.qi-chip {
  border: 1px solid var(--mc-divider-subtle, #e2e8f0); background: var(--mc-surface-muted, #f8fafc);
  color: var(--mc-text-secondary, #475569); border-radius: 999px; padding: 2px 8px;
  font-size: 11px; cursor: pointer; line-height: 1.5;
}
.qi-chip:hover { border-color: #2563eb; color: #2563eb; }
.qi-chip.mention { background: rgb(124 58 237 / 0.08); border-color: rgb(124 58 237 / 0.2); color: #6d28d9; }
.qi-sep { width: 1px; height: 12px; background: var(--mc-divider-subtle, #e2e8f0); margin: 0 2px; }
.composer-input {
  width: 100%; border: 1px solid var(--mc-border, #cbd5e1); border-radius: 10px;
  padding: 9px 12px; font-size: 13px; resize: none; outline: none; box-sizing: border-box;
  background: var(--mc-surface, #fff); color: var(--mc-text-primary, #0f172a);
}
.composer-input:focus { border-color: #2563eb; }
.composer-bar { margin-top: 8px; display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.cb-left, .cb-right { display: flex; align-items: center; gap: 8px; }
.cb-hint { font-size: 11px; color: var(--mc-text-muted, #94a3b8); }
</style>
