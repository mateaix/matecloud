<template>
  <div class="agent-studio">
    <!-- Left column: scope switcher + experts/teams/projects + time-grouped sessions -->
    <AgentSessionSidebar
      v-model:nav-scope="navScope"
      v-model:task-query="taskQuery"
      :profiles="profiles"
      :projects="projects"
      :tasks="tasks"
      :selected-profile-code="selectedProfile?.code"
      :active-project-code="activeProjectCode"
      :active-task-id="activeTask?.task.id"
      @new-session="startNewSession"
      @select-profile="selectProfile"
      @select-project="selectProject"
      @open-task="openTask"
      @rename-task="handleRenameTask"
      @fork-task="handleForkTask"
      @export-task="handleExportTask"
      @delete-task="handleDeleteTask"
    />

    <!-- Center column: header + chat stream + engineering composer -->
    <section class="studio-center">
      <header class="sc-header">
        <div class="sc-head-left">
          <span class="sc-title">
            {{ activeTask ? activeTask.task.title : (selectedProfile?.name || '选择专家或团队') }}
          </span>
          <span v-if="activeTask" class="sc-status">{{ activeTask.task.status }}</span>
          <span v-if="selectedProfile?.kind === 'TEAM'" class="sc-team-tag">团队主持 · 并行协作</span>
          <span v-if="activeProject" class="sc-proj-tag">
            <FolderGit2 :size="11" /> {{ activeProject.name }}
          </span>
        </div>

        <div class="sc-head-right">
          <AiModelPicker
            v-model="overrideModelCode"
            :options="modelPool?.chatModels || []"
            :resolve-logo="getProviderLogo"
            size="small"
            clearable
            show-manage-link
            placeholder="默认模型"
            class="model-switcher"
            @manage="router.push('/agent/models')"
          />

          <el-button size="small" plain @click="skillDrawerOpen = true">
            <Sparkles :size="13" /> 技能<span v-if="boundSkillCodes.length"> ({{ boundSkillCodes.length }})</span>
          </el-button>
          <el-button size="small" plain @click="memoryDrawerOpen = true">
            <Brain :size="13" /> 记忆<span v-if="expertMemories.length"> ({{ expertMemories.length }})</span>
          </el-button>
          <el-button v-if="activeTask" size="small" plain title="导出 Markdown 对话记录" @click="handleExportTask(activeTask.task)">
            <Download :size="13" />
          </el-button>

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
            v-if="activeTask && !isClosedWithoutFollowUp(activeTask.task.status) && activeTask.task.status !== 'SUCCEEDED'"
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

      <div class="stream-container">
        <div ref="scrollRef" class="sc-stream" @scroll="onStreamScroll">
          <div v-if="!activeTask" class="sc-welcome">
            <div class="welcome-head">
              <span class="welcome-avatar" :class="{ team: selectedProfile?.kind === 'TEAM' }">
                <Users v-if="selectedProfile?.kind === 'TEAM'" :size="24" />
                <Bot v-else :size="24" />
              </span>
              <div>
                <h2>{{ selectedProfile?.name || 'MateCloud 对话与协作' }}</h2>
                <p>
                  {{
                    selectedProfile?.description
                      || '支持真实多轮大模型对话、知识库 RAG、分层记忆、技能包、连接器、附件与多专家并行协作。'
                  }}
                </p>
              </div>
            </div>

            <div class="welcome-cards">
              <button
                v-for="card in WELCOME_CARDS"
                :key="card.title"
                type="button"
                class="welcome-card"
                @click="launchWelcomeCard(card)"
              >
                <div class="wc-title">{{ card.title }}</div>
                <div class="wc-desc">{{ card.desc }}</div>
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
              <ThinkingBubble
                v-if="s.kind === 'THOUGHT'"
                :text="s.contentSummary || ''"
                :model="s.toolName"
              />

              <KnowledgeCitationsStrip
                v-else-if="s.kind === 'TOOL_RESULT' && s.toolName === 'knowledge_rag'"
                :step="s"
                @inspect="openDock"
              />

              <AiMemoryStrip
                v-else-if="s.kind === 'TOOL_RESULT' && s.toolName === 'memory_recall'"
                :hits="parseMemoryHits(s)"
                :summary="s.contentSummary"
                @inspect="openDock(s)"
              />

              <div
                v-else-if="s.kind === 'TOOL_RESULT' && s.toolName === 'skill_inject'"
                class="skill-inject-strip"
                @click="openDock(s)"
              >
                <Sparkles :size="12" />
                <span>{{ s.contentSummary }}</span>
              </div>

              <div
                v-else-if="s.kind === 'TOOL_RESULT' && s.toolName === 'connector_inject'"
                class="skill-inject-strip"
                @click="openDock(s)"
              >
                <Plug :size="12" />
                <span>{{ s.contentSummary }}</span>
              </div>

              <PlanReadyCard
                v-else-if="s.kind === 'PLAN'"
                :markdown="s.contentSummary || ''"
                :waiting="activeTask.task.status === 'WAITING_APPROVAL' && pendingApprovals.length === 0"
                :busy="busy"
                @approve="handleApprovePlan"
                @revise="draft = '请补充约束条件后再执行：'"
              />

              <AgentMessageBubble
                v-else-if="s.kind === 'MESSAGE'"
                :step-id="s.id"
                :role="msgRoleClass(s) === 'is-user' ? 'user' : 'assistant'"
                :speaker="
                  msgRoleClass(s) === 'is-user'
                    ? (s.speakerName && s.speakerName !== selectedProfile?.name ? s.speakerName : '我')
                    : (s.speakerName || s.speakerAgentId || 'Assistant')
                "
                :content="displayContent(s)"
                :model-label="stepMeta(s).model || ''"
                :provider-logo="stepMeta(s).providerCode ? getProviderLogo(stepMeta(s).providerCode) : ''"
                :tokens="stepMeta(s).totalTokens"
                :latency-ms="s.latencyMs"
                :is-fallback="stepMeta(s).live === false"
                :busy="busy"
                @copy="copyText"
                @edit-submit="handleEditStep"
                @regenerate="handleRegenerate"
                @fork="handleForkAtStep"
                @save-memory="saveAsMemory"
              />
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

            <AiGeneratingIndicator
              v-if="busy"
              :stage="selectedProfile?.kind === 'TEAM' ? '团队协同推理中...' : '正在思考并生成回复...'"
              :model-label="overrideModelCode || modelPool?.activeChatModel || ''"
              @cancel="handleCancel"
            />
          </template>
        </div>

        <button v-if="showScrollBottom" type="button" class="scroll-bottom-btn" @click="scrollToBottom">
          <ArrowDown :size="14" /> 回到底部
        </button>
      </div>

      <AgentComposer
        v-model:draft="draft"
        v-model:mode="mode"
        v-model:hitl-policy="hitlPolicy"
        v-model:enable-knowledge="enableKnowledge"
        v-model:knowledge-category="knowledgeCategory"
        v-model:enable-memory="enableMemory"
        v-model:enable-tools="enableTools"
        v-model:selected-skill-codes="selectedSkillCodes"
        v-model:selected-connector-ids="selectedConnectorIds"
        :busy="busy"
        :queued-messages="queuedMessages"
        :active-project-name="activeProject?.name"
        :knowledge-categories="knowledgeCategories"
        :knowledge-count="knowledgeDocs.length"
        :memory-count="expertMemories.length"
        :skills="skills"
        :bound-skill-codes="boundSkillCodes"
        :connectors="connectors"
        :pending-attachments="pendingAttachments"
        :slash-commands="SLASH_COMMANDS"
        :mention-targets="mentionTargets"
        :tokens-used="activeTask?.task.tokensUsed || 0"
        :token-budget="activeTask?.task.tokenBudget || 128000"
        @send="handleSend"
        @clear-project="activeProjectCode = ''"
        @insert-token="insertToken"
        @file-selected="handleFileSelected"
        @file-dropped="handleFile"
        @remove-attachment="removeAttachment"
        @remove-queued="(idx: number) => queuedMessages.splice(idx, 1)"
        @clear-queued="queuedMessages = []"
        @open-skills="skillDrawerOpen = true"
        @open-memories="memoryDrawerOpen = true"
        @open-connectors="connectorDrawerOpen = true"
      />
    </section>

    <!-- Right column: artifact / workspace / terminal / handoff / context dock -->
    <AgentDockPanel
      v-if="dockOpen"
      :task-id="activeTask?.task.id || null"
      :step="inspectedStep"
      :workspace="activeTask?.workspace || null"
      :steps="activeTask?.steps || []"
      :initial-tab="dockTab"
      @close="dockOpen = false"
      @workspace-updated="onWorkspaceUpdated"
    />

    <!-- In-chat Skill & Memory Drawers -->
    <ChatSkillDrawer
      v-model="skillDrawerOpen"
      :agent-code="selectedProfile?.code || ''"
      :skills="skills"
      :bound-codes="boundSkillCodes"
      @changed="reloadSkillsAndBindings"
      @mount-turn="mountSkillForTurn"
    />

    <ChatMemoryDrawer
      v-model="memoryDrawerOpen"
      :agent-code="selectedProfile?.code || ''"
      @changed="reloadMemoriesForCurrent"
    />

    <ChatConnectorDrawer
      v-model="connectorDrawerOpen"
      :connectors="connectors"
      :selected-ids="selectedConnectorIds"
      @update:selected-ids="(ids: string[]) => (selectedConnectorIds = ids)"
      @insert-command="(cmd: string) => (draft = cmd)"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown, Bot, Brain, Download, FolderGit2, PanelRight, Plug, Sparkles, Users } from 'lucide-vue-next'
import {
  AiGeneratingIndicator,
  AiMemoryStrip,
  AiModelPicker,
  MateMessage,
  MateMessageBox,
  type AiMemoryHit,
} from '@matecloud/ui'
import { getProviderLogo } from '@/utils/providerIcons'
import {
  agentApi,
  type ActiveModelPoolView,
  type AgentMemoryView,
  type AgentProfileView,
  type AgentProjectView,
  type AgentStepView,
  type AgentTaskDetailView,
  type AgentTaskView,
  type AgentWorkspaceView,
  type ConnectorInstanceView,
  type HitlPolicy,
  type KnowledgeDocView,
  type SkillPackageView,
  type TaskMode,
  type TaskStatus,
  type TurnContextOptions,
} from '@matecloud/core'
import AgentComposer, { type ComposerAttachment } from './components/AgentComposer.vue'
import AgentMessageBubble from './components/AgentMessageBubble.vue'
import AgentSessionSidebar, { type NavScope } from './components/AgentSessionSidebar.vue'
import ChatSkillDrawer from './components/ChatSkillDrawer.vue'
import ChatMemoryDrawer from './components/ChatMemoryDrawer.vue'
import ChatConnectorDrawer from './components/ChatConnectorDrawer.vue'
import HitlApprovalCard from './components/HitlApprovalCard.vue'
import PlanReadyCard from './components/PlanReadyCard.vue'
import AskQuestionCard from './components/AskQuestionCard.vue'
import AssistantProcessSummary from './components/AssistantProcessSummary.vue'
import AgentDockPanel, { type DockTabKey } from './components/AgentDockPanel.vue'
import TeamDelegationStrip from './components/TeamDelegationStrip.vue'
import ThinkingBubble from './components/ThinkingBubble.vue'
import KnowledgeCitationsStrip from './components/KnowledgeCitationsStrip.vue'

defineOptions({ name: 'AgentChatView' })

interface StepMeta {
  providerCode?: string
  model?: string
  promptTokens?: number
  completionTokens?: number
  totalTokens?: number
  live?: boolean
}

const WELCOME_CARDS: Array<{ title: string; desc: string; mode: TaskMode; tools: boolean; prompt: string }> = [
  {
    title: '自由对话 / 代码协作',
    desc: '直接与已配置大模型多轮讨论架构、代码审查或方案设计',
    mode: 'CHAT',
    tools: false,
    prompt: '请帮我分析 Spring Boot 微服务在网关层做统一鉴权与限流的最佳实践',
  },
  {
    title: '平台健康巡检',
    desc: '自动调用 L0 只读工具采集状态、日志与指标并输出诊断结论',
    mode: 'CHAT',
    tools: true,
    prompt: '巡检当前平台健康状态与错误日志',
  },
  {
    title: '团队多专家协作评审',
    desc: '并行派工给专家成员独立分析，再由主持人综合汇总',
    mode: 'CHAT',
    tools: false,
    prompt: '请从架构、研发与测试角度评估一次零停机数据库迁移方案',
  },
  {
    title: 'L2 灰度审批演练',
    desc: '触发高风险变更审批门禁与回滚预案确认流程',
    mode: 'PLAN',
    tools: false,
    prompt: '评估 mate-system 10% 灰度切流并等待审批',
  },
]

const SLASH_COMMANDS = [
  { token: '/help', insert: '/help', desc: '查看全部快捷指令' },
  { token: '/plan', insert: '/plan ', desc: '生成计划并等待审批' },
  { token: '/remember', insert: '/remember ', desc: '存入长期记忆（支持 #标签）' },
  { token: '/memory', insert: '/memory', desc: '查看当前专家长期记忆' },
  { token: '/skills', insert: '/skills', desc: '查看已绑定与可用技能' },
  { token: '/connectors', insert: '/connectors', desc: '查看可用连接器与工具数' },
  { token: '/mcp', insert: '/mcp ', desc: '在对话中直接调用 MCP 工具' },
  { token: '/status', insert: '巡检当前平台健康状态与错误日志', desc: '只读平台巡检' },
  { token: '/ops', insert: '/ops 查看所有专家', desc: '自然语言控制面' },
]

const route = useRoute()
const router = useRouter()

const navScope = ref<NavScope>('ALL')
const taskQuery = ref('')
const profiles = ref<AgentProfileView[]>([])
const projects = ref<AgentProjectView[]>([])
const tasks = ref<AgentTaskView[]>([])
const modelPool = ref<ActiveModelPoolView | null>(null)
const knowledgeDocs = ref<KnowledgeDocView[]>([])
const skills = ref<SkillPackageView[]>([])
const boundSkillCodes = ref<string[]>([])
const connectors = ref<ConnectorInstanceView[]>([])
const expertMemories = ref<AgentMemoryView[]>([])

const selectedProfile = ref<AgentProfileView | null>(null)
const activeProjectCode = ref('')
const overrideModelCode = ref('')
const activeTask = ref<AgentTaskDetailView | null>(null)
const inspectedStep = ref<AgentStepView | null>(null)
const dockOpen = ref(false)
const dockTab = ref<DockTabKey>('artifact')
const skillDrawerOpen = ref(false)
const memoryDrawerOpen = ref(false)
const connectorDrawerOpen = ref(false)
const busy = ref(false)
const draft = ref('')
const mode = ref<TaskMode>('CHAT')
const hitlPolicy = ref<HitlPolicy>('PLAN_FIRST')
const queuedMessages = ref<string[]>([])
const scrollRef = ref<HTMLElement | null>(null)
const showScrollBottom = ref(false)

// Context wiring states
const enableKnowledge = ref(false)
const knowledgeCategory = ref('')
const enableMemory = ref(true)
const enableTools = ref(false)
const selectedSkillCodes = ref<string[]>([])
const selectedConnectorIds = ref<string[]>([])
const pendingAttachments = ref<ComposerAttachment[]>([])

const activeProject = computed(() =>
  projects.value.find((p) => p.projectCode === activeProjectCode.value) || null,
)

const knowledgeCategories = computed(() =>
  Array.from(new Set(knowledgeDocs.value.map((d) => d.category).filter(Boolean))),
)

const toolSteps = computed(() =>
  (activeTask.value?.steps || []).filter(
    (s) =>
      (s.kind === 'TOOL_RESULT' || s.kind === 'TOOL_CALL')
      && s.toolName !== 'knowledge_rag'
      && s.toolName !== 'memory_recall'
      && s.toolName !== 'skill_inject'
      && s.toolName !== 'connector_inject',
  ),
)

const timelineSteps = computed(() =>
  (activeTask.value?.steps || []).filter(
    (s) =>
      s.kind === 'PLAN'
      || s.kind === 'MESSAGE'
      || s.kind === 'THOUGHT'
      || (s.kind === 'TOOL_RESULT' && (s.toolName === 'knowledge_rag' || s.toolName === 'memory_recall' || s.toolName === 'skill_inject' || s.toolName === 'connector_inject')),
  ),
)

const pendingApprovals = computed(() =>
  (activeTask.value?.approvals || []).filter((a) => a.status === 'PENDING'),
)

const mentionTargets = computed(() => {
  if (selectedProfile.value?.kind === 'TEAM' && selectedProfile.value.memberCodes.length) {
    return selectedProfile.value.memberCodes
  }
  return profiles.value.filter((p) => p.kind === 'EXPERT').slice(0, 6).map((p) => p.code)
})

const SSE_REFRESH_EVENTS = new Set([
  'plan.ready',
  'tool.result',
  'mcp.tool.start',
  'mcp.tool.finish',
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

function isClosedWithoutFollowUp(status: TaskStatus) {
  return status === 'FAILED' || status === 'CANCELLED' || status === 'ROLLED_BACK'
}

function insertToken(token: string) {
  const prefix = draft.value && !draft.value.endsWith(' ') ? ' ' : ''
  draft.value = `${draft.value}${prefix}${token}`
}

function removeAttachment(idx: number) {
  pendingAttachments.value.splice(idx, 1)
}

function stepMeta(s: AgentStepView): StepMeta {
  if (!s.inputJson) return {}
  try {
    return JSON.parse(s.inputJson) as StepMeta
  } catch {
    return {}
  }
}

function parseMemoryHits(s: AgentStepView): AiMemoryHit[] {
  if (!s.artifactJson) return []
  try {
    const raw = JSON.parse(s.artifactJson)
    return Array.isArray(raw) ? (raw as AiMemoryHit[]) : []
  } catch {
    return []
  }
}

function displayContent(s: AgentStepView): string {
  const raw = s.contentSummary || ''
  return raw.startsWith('用户目标：') ? raw.slice('用户目标：'.length).trim() : raw
}

function msgRoleClass(s: AgentStepView) {
  const raw = s.contentSummary || ''
  if (raw.startsWith('用户目标：')) return 'is-user'
  if (selectedProfile.value?.id && s.speakerAgentId && s.speakerAgentId !== selectedProfile.value.id) {
    return 'is-user'
  }
  return 'is-assistant'
}

function onStreamScroll() {
  const el = scrollRef.value
  if (!el) return
  showScrollBottom.value = el.scrollHeight - el.scrollTop - el.clientHeight > 140
}

async function scrollToBottom() {
  await nextTick()
  if (scrollRef.value) {
    scrollRef.value.scrollTop = scrollRef.value.scrollHeight
    showScrollBottom.value = false
  }
}

function buildContextOptions(): TurnContextOptions {
  const attIds = pendingAttachments.value.map((a) => a.id).filter(Boolean)
  const attText = pendingAttachments.value
    .filter((a) => a.snippet)
    .map((a) => `### 文件：${a.name}\n${a.snippet}`)
    .join('\n\n')
  return {
    modelCode: overrideModelCode.value || undefined,
    skillCodes: selectedSkillCodes.value.length ? [...selectedSkillCodes.value] : undefined,
    enableKnowledge: enableKnowledge.value,
    knowledgeCategory: knowledgeCategory.value || undefined,
    enableMemory: enableMemory.value,
    connectorIds: selectedConnectorIds.value.length ? [...selectedConnectorIds.value] : undefined,
    attachmentIds: attIds.length ? attIds : undefined,
    attachmentContext: attText || undefined,
    projectCode: activeProjectCode.value || undefined,
    enableTools: enableTools.value,
  }
}

async function copyText(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    MateMessage.success('已复制到剪贴板')
  } catch {
    MateMessage.warning('当前浏览器不支持自动复制')
  }
}

async function saveAsMemory(content: string) {
  if (!selectedProfile.value || !content.trim()) return
  const title = content.replace(/[#*`]/g, '').trim().slice(0, 36) || '对话沉淀'
  await agentApi.createMemory({
    agentCode: selectedProfile.value.code,
    tier: 'SEMANTIC',
    title,
    content: content.trim(),
    tags: 'chat',
    importance: 7,
  })
  MateMessage.success('已存入当前专家长期记忆')
  await reloadMemoriesForCurrent()
}

async function sha256Hex(buffer: ArrayBuffer): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', buffer)
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')
}

async function handleFileSelected(ev: Event) {
  const input = ev.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) await handleFile(file)
}

async function handleFile(file: File) {
  if (file.size > 2 * 1024 * 1024) {
    MateMessage.warning('单文件暂限制 2MB 以内')
    return
  }
  const buffer = await file.arrayBuffer()
  const hash = await sha256Hex(buffer)
  const textSnippet = await file.text().then((t) => t.slice(0, 4000)).catch(() => '')
  let attId = ''
  try {
    const res = await agentApi.registerAttachment({
      taskId: activeTask.value?.task.id,
      originalName: file.name,
      mimeType: file.type || 'text/plain',
      sizeBytes: file.size,
      sha256Hex: hash,
    })
    attId = res.data?.id || ''
  } catch {
    // Still attach content snippet locally if registration fails
  }
  pendingAttachments.value.push({ id: attId, name: file.name, snippet: textSnippet })
  MateMessage.success(`已添加附件：${file.name}`)
}

async function loadMemoriesForProfile(agentCode: string) {
  const res = await agentApi.listMemories({ agentCode }).catch(() => ({ data: [] as AgentMemoryView[] }))
  expertMemories.value = res.data || []
}

async function reloadMemoriesForCurrent() {
  if (selectedProfile.value) {
    await loadMemoriesForProfile(selectedProfile.value.code)
  }
}

async function loadBoundSkills(agentCode: string) {
  const res = await agentApi.listAgentSkills(agentCode).catch(() => ({ data: [] }))
  boundSkillCodes.value = (res.data || []).map((b) => b.skillCode).filter(Boolean)
}

async function reloadSkillsAndBindings() {
  const sRes = await agentApi.listSkills().catch(() => ({ data: [] as SkillPackageView[] }))
  skills.value = sRes.data || []
  if (selectedProfile.value) {
    await loadBoundSkills(selectedProfile.value.code)
  }
}

function mountSkillForTurn(skillCode: string) {
  if (!selectedSkillCodes.value.includes(skillCode)) {
    selectedSkillCodes.value = [...selectedSkillCodes.value, skillCode]
  }
}

function selectProfile(p: AgentProfileView) {
  selectedProfile.value = p
  hitlPolicy.value = p.hitlPolicy || 'PLAN_FIRST'
  void loadMemoriesForProfile(p.code)
  void loadBoundSkills(p.code)
}

function selectProject(proj: AgentProjectView) {
  activeProjectCode.value = proj.projectCode
  if (proj.defaultAgentCode) {
    const matched = profiles.value.find((p) => p.code === proj.defaultAgentCode)
    if (matched) selectProfile(matched)
  }
  MateMessage.success(`已切换协作项目：${proj.name}`)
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
  if (token) headers.Authorization = `Bearer ${token}`
  const tenantId = localStorage.getItem('mate_tenant_id')
  if (tenantId) headers['X-Tenant-Id'] = tenantId
  return headers
}

async function refreshTaskSnapshot(taskId: string, refreshList: boolean) {
  if (streamRefreshing) return
  streamRefreshing = true
  try {
    const res = await agentApi.getTask(taskId)
    if (activeTask.value?.task.id === taskId) {
      activeTask.value = res.data
      if (isClosedWithoutFollowUp(res.data.task.status) || res.data.task.status === 'SUCCEEDED') {
        stopStream()
      }
      await scrollToBottom()
    }
    if (refreshList) {
      const listRes = await agentApi.listTasks({ limit: 50 })
      tasks.value = listRes.data || []
    }
  } catch {
    // Next SSE event or manual action will resync.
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
              eventType = JSON.parse(dataLine)?.type || ''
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
    selectProfile(matched)
    return true
  }
  return false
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
  pendingAttachments.value = []
}

async function loadBootstrap() {
  const [pRes, tRes, mpRes, prRes, kRes, sRes, cRes] = await Promise.all([
    agentApi.listProfiles({ enabledOnly: true }),
    agentApi.listTasks({ limit: 50 }),
    agentApi.getActiveModelPool().catch(() => ({ data: null as ActiveModelPoolView | null })),
    agentApi.listProjects().catch(() => ({ data: [] as AgentProjectView[] })),
    agentApi.listKnowledgeDocs().catch(() => ({ data: [] as KnowledgeDocView[] })),
    agentApi.listSkills().catch(() => ({ data: [] as SkillPackageView[] })),
    agentApi.listConnectors().catch(() => ({ data: [] as ConnectorInstanceView[] })),
  ])
  profiles.value = pRes.data || []
  tasks.value = tRes.data || []
  modelPool.value = mpRes.data || null
  projects.value = prRes.data || []
  knowledgeDocs.value = kRes.data || []
  skills.value = sRes.data || []
  connectors.value = cRes.data || []
  if (!selectedConnectorIds.value.length) {
    selectedConnectorIds.value = connectors.value
      .filter((c) => c.enabled === 1 && c.defaultOpen)
      .map((c) => c.id)
  }

  const queryTaskId = typeof route.query.taskId === 'string' ? route.query.taskId : ''
  if (queryTaskId) {
    await openTask(queryTaskId)
  } else {
    const applied = applyAgentCodeQuery(route.query.agentCode)
    if (!applied && !selectedProfile.value && profiles.value.length) {
      selectProfile(profiles.value[0])
    }
  }
}

async function openTask(taskId: string) {
  stopStream()
  const res = await agentApi.getTask(taskId)
  activeTask.value = res.data
  mode.value = res.data.task.mode || 'CHAT'
  const found = profiles.value.find((p) => p.code === res.data.task.agentCode)
  if (found) selectProfile(found)
  if (!isClosedWithoutFollowUp(res.data.task.status) && res.data.task.status !== 'SUCCEEDED') {
    startStream(taskId)
  }
  await scrollToBottom()
}

async function handleRenameTask(t: AgentTaskView) {
  const { value } = await MateMessageBox.prompt('请输入新的会话标题', '重命名会话', {
    inputValue: t.title,
    inputPattern: /\S+/,
    inputErrorMessage: '标题不能为空',
  })
  const updated = await agentApi.renameTask(t.id, value.trim())
  t.title = updated.data.title
  if (activeTask.value?.task.id === t.id) {
    activeTask.value = { ...activeTask.value, task: { ...activeTask.value.task, title: updated.data.title } }
  }
  MateMessage.success('会话已重命名')
}

async function handleForkTask(t: AgentTaskView) {
  const res = await agentApi.forkTask(t.id)
  activeTask.value = res.data
  const listRes = await agentApi.listTasks({ limit: 50 })
  tasks.value = listRes.data || []
  MateMessage.success(`已创建分支会话：${res.data.task.title}`)
  await scrollToBottom()
}

async function handleForkAtStep(stepId: string) {
  if (!activeTask.value) return
  const res = await agentApi.forkTask(activeTask.value.task.id, stepId)
  activeTask.value = res.data
  const listRes = await agentApi.listTasks({ limit: 50 })
  tasks.value = listRes.data || []
  MateMessage.success(`已从该消息创建分支：${res.data.task.title}`)
  await scrollToBottom()
}

async function handleEditStep(stepId: string, newText: string) {
  if (!activeTask.value || busy.value) return
  busy.value = true
  try {
    const res = await agentApi.editTaskStep(activeTask.value.task.id, stepId, newText, buildContextOptions())
    activeTask.value = res.data
    const listRes = await agentApi.listTasks({ limit: 50 })
    tasks.value = listRes.data || []
    MateMessage.success('已在新分支上重发修改后的消息')
    await scrollToBottom()
  } finally {
    busy.value = false
  }
}

async function handleExportTask(t: AgentTaskView) {
  const res = await agentApi.exportTaskMarkdown(t.id)
  const blob = new Blob([res.data || ''], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${(t.title || 'session').replace(/[^\w\u4e00-\u9fa5-]+/g, '_')}.md`
  a.click()
  URL.revokeObjectURL(url)
  MateMessage.success('已导出 Markdown 对话记录')
}

async function handleDeleteTask(t: AgentTaskView) {
  await MateMessageBox.confirm(`确认删除会话「${t.title}」吗？`, '删除确认', { type: 'warning' })
  await agentApi.deleteTask(t.id)
  tasks.value = tasks.value.filter((item) => item.id !== t.id)
  if (activeTask.value?.task.id === t.id) {
    startNewSession()
  }
  MateMessage.success('会话已删除')
}

async function launchWelcomeCard(card: { title: string; mode: TaskMode; tools: boolean; prompt: string }) {
  mode.value = card.mode
  enableTools.value = card.tools
  if (card.title.includes('团队')) {
    const team = profiles.value.find((p) => p.kind === 'TEAM')
    if (team) selectProfile(team)
  }
  draft.value = card.prompt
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
  const contextOptions = buildContextOptions()
  try {
    if (!activeTask.value || isClosedWithoutFollowUp(activeTask.value.task.status)) {
      const res = await agentApi.createTask({
        agentCode: selectedProfile.value.code,
        goal: text,
        mode: mode.value,
        hitlPolicy: hitlPolicy.value,
        ...contextOptions,
      })
      activeTask.value = res.data
      if (!isClosedWithoutFollowUp(res.data.task.status) && res.data.task.status !== 'SUCCEEDED') {
        startStream(res.data.task.id)
      } else {
        stopStream()
      }
    } else {
      const res = await agentApi.postMessage(activeTask.value.task.id, text, contextOptions)
      activeTask.value = res.data
      if (isClosedWithoutFollowUp(res.data.task.status) || res.data.task.status === 'SUCCEEDED') {
        stopStream()
      } else {
        startStream(res.data.task.id)
      }
    }
    pendingAttachments.value = []
    if (text.startsWith('/remember ')) {
      await reloadMemoriesForCurrent()
    }
    const listRes = await agentApi.listTasks({ limit: 50 })
    tasks.value = listRes.data || []
    await scrollToBottom()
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

async function handleRegenerate() {
  if (!activeTask.value || busy.value) return
  busy.value = true
  try {
    const res = await agentApi.regenerateTask(activeTask.value.task.id, buildContextOptions())
    activeTask.value = res.data
    await scrollToBottom()
  } finally {
    busy.value = false
  }
}

async function handleApprovePlan() {
  if (!activeTask.value) return
  busy.value = true
  try {
    const res = await agentApi.approvePlan(activeTask.value.task.id)
    activeTask.value = res.data
    const listRes = await agentApi.listTasks({ limit: 50 })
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
  if (opt.includes('执行')) void handleApprovePlan()
  else draft.value = '补充 traceId：'
}

watch(
  () => route.query.agentCode,
  (code) => applyAgentCodeQuery(code),
)

onMounted(loadBootstrap)
onBeforeUnmount(stopStream)
</script>

<style scoped>
.agent-studio {
  display: flex;
  height: calc(100vh - 108px);
  min-height: 560px;
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 12px;
  overflow: hidden;
  background: var(--mc-bg-elevated, #ffffff);
}
.studio-center {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.sc-header {
  height: 46px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  border-bottom: 1px solid var(--mc-divider-regular, rgb(16 24 40 / 0.08));
}
.sc-head-left,
.sc-head-right {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.sc-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 220px;
}
.sc-status {
  font-size: 10.5px;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.sc-team-tag {
  font-size: 10.5px;
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(124, 58, 237, 0.1);
  color: #6d28d9;
}
:global(html.dark) .sc-team-tag {
  color: #c4b5fd;
}
.sc-proj-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 10.5px;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
}
.model-switcher {
  width: 210px;
}
.ws-head-pill {
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border-radius: 999px;
  padding: 3px 9px;
  font-size: 11px;
  font-family: ui-monospace, monospace;
  cursor: pointer;
  max-width: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ws-head-pill:hover {
  border-color: var(--mc-primary, #155aef);
  color: var(--mc-primary, #155aef);
}
.ws-head-pill.handoff {
  background: var(--mc-warning-soft, #fffaeb);
  border-color: var(--mc-warning, #f79009);
  color: var(--mc-warning-strong, #b54708);
}
.stream-container {
  position: relative;
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.sc-stream {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.scroll-bottom-btn {
  position: absolute;
  right: 22px;
  bottom: 14px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 11px;
  border-radius: 999px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-primary, #101828);
  box-shadow: var(--mc-shadow-md, 0 4px 8px -2px rgba(16, 24, 40, 0.06));
  font-size: 12px;
  cursor: pointer;
}
.scroll-bottom-btn:hover {
  border-color: var(--mc-primary, #155aef);
  color: var(--mc-primary, #155aef);
}
.sc-welcome {
  margin: auto;
  max-width: 680px;
  width: 100%;
  padding: 24px 12px;
}
.welcome-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 18px;
}
.welcome-avatar {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.welcome-avatar.team {
  background: rgba(124, 58, 237, 0.12);
  color: #7c3aed;
}
.welcome-head h2 {
  margin: 0 0 4px;
  font-size: 19px;
  color: var(--mc-text-primary, #101828);
}
.welcome-head p {
  margin: 0;
  font-size: 13px;
  color: var(--mc-text-secondary, #354052);
  line-height: 1.5;
}
.welcome-cards {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.welcome-card {
  text-align: left;
  padding: 13px 14px;
  border-radius: 10px;
  cursor: pointer;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}
.welcome-card:hover {
  border-color: var(--mc-primary, #155aef);
  box-shadow: var(--mc-shadow-md, 0 4px 8px -2px rgba(16, 24, 40, 0.06));
}
.wc-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
  margin-bottom: 4px;
}
.wc-desc {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
  line-height: 1.45;
}
.msg-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.skill-inject-strip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  align-self: flex-start;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  border: 1px solid color-mix(in srgb, var(--mc-primary, #155aef) 26%, transparent);
  cursor: pointer;
}
</style>
