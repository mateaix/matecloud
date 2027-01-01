import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  buildTrajectoryEntries,
  groupStepsIntoTurns,
  useChatComposer,
  useChatDock,
  useChatScroll,
  useChatStreamSession,
  type ChatTurn,
  type DockTabKind,
  type RawApprovalItem,
  type RawChatStep,
  type TrajectoryEntry,
} from '@matecloud/hooks'
import {
  MateMessage,
  MateMessageBox,
  type AiMemoryHit,
  type AiProcessItem,
  type AiSearchHitItem,
  type AiSessionGroupEntry,
  type AiShareLinkItem,
  type AiSlashOption,
  type AiTurnData,
} from '@matecloud/ui'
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
  type TaskSearchHit,
  type TaskShareView,
  type TaskStatus,
  type TurnContextOptions,
} from '@matecloud/core'

export type NavScope = 'ALL' | 'EXPERT' | 'TEAM' | 'PROJECT'
export type ChatWorkspaceMode = 'classic' | 'project'

export interface WelcomeCardTemplate {
  title: string
  desc: string
  mode: TaskMode
  tools: boolean
  prompt: string
}

export interface ChatBrandConfig {
  title: string
  welcomeTitle: string
  welcomeSubtitle: string
  welcomeCards: WelcomeCardTemplate[]
}

export const DEFAULT_BRAND_CONFIG: ChatBrandConfig = {
  title: 'MateCloud 对话与协作',
  welcomeTitle: 'MateCloud 智能协作工作台',
  welcomeSubtitle: '支持多轮流式对话、知识库 RAG、分层记忆、技能包、MCP 连接器、附件与多专家并行协作。',
  welcomeCards: [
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
  ],
}

export const DEFAULT_SLASH_COMMANDS: AiSlashOption[] = [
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

export const DOCK_ADD_OPTIONS: Array<{ kind: DockTabKind; label: string }> = [
  { kind: 'artifact', label: '产物预览' },
  { kind: 'files', label: '文件 & Diff' },
  { kind: 'terminal', label: '沙箱终端' },
  { kind: 'handoff', label: '人工接管' },
  { kind: 'trajectory', label: '执行轨迹' },
]

const PINNED_STORAGE_KEY = 'mate_chat_pinned_tasks'
const UNREAD_STORAGE_KEY = 'mate_chat_unread_tasks'

function readStringSet(key: string): Set<string> {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return new Set()
    const parsed = JSON.parse(raw)
    return new Set(Array.isArray(parsed) ? parsed.map(String) : [])
  } catch {
    return new Set()
  }
}

function saveStringSet(key: string, set: Set<string>) {
  try {
    localStorage.setItem(key, JSON.stringify(Array.from(set)))
  } catch {
    // Ignore storage errors
  }
}

function isClosedWithoutFollowUp(status: TaskStatus) {
  return status === 'FAILED' || status === 'CANCELLED' || status === 'ROLLED_BACK'
}

function parseMemoryHits(step: AgentStepView): AiMemoryHit[] {
  if (!step.artifactJson) return []
  try {
    const raw = JSON.parse(step.artifactJson)
    return Array.isArray(raw) ? (raw as AiMemoryHit[]) : []
  } catch {
    return []
  }
}

function stripUserPrefix(raw: string): string {
  return raw.startsWith('用户目标：') ? raw.slice('用户目标：'.length).trim() : raw
}

export interface AgentTurnRenderModel {
  turn: ChatTurn
  data: AiTurnData
  rawStepsById: Map<string, AgentStepView>
  citationSteps: AgentStepView[]
  memorySteps: AgentStepView[]
  planSteps: AgentStepView[]
  approvals: AgentTaskDetailView['approvals']
}

export function useAgentChatWorkspace(brandConfig: ChatBrandConfig = DEFAULT_BRAND_CONFIG) {
  const route = useRoute()
  const router = useRouter()

  const workspaceMode = ref<ChatWorkspaceMode>(
    route.query.mode === 'project' ? 'project' : 'classic',
  )
  const navScope = ref<NavScope>(workspaceMode.value === 'project' ? 'PROJECT' : 'ALL')
  const taskQuery = ref('')
  const sidebarWidth = ref(268)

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
  const activeProjectCode = ref(typeof route.query.projectCode === 'string' ? route.query.projectCode : '')
  const overrideModelCode = ref('')
  const activeTask = ref<AgentTaskDetailView | null>(null)
  const inspectedStep = ref<AgentStepView | null>(null)

  const mode = ref<TaskMode>('CHAT')
  const hitlPolicy = ref<HitlPolicy>('PLAN_FIRST')
  const enableKnowledge = ref(false)
  const knowledgeCategory = ref('')
  const enableMemory = ref(true)
  const enableTools = ref(false)
  const selectedSkillCodes = ref<string[]>([])
  const selectedConnectorIds = ref<string[]>([])

  const skillDrawerOpen = ref(false)
  const memoryDrawerOpen = ref(false)
  const connectorDrawerOpen = ref(false)

  const pinnedTaskIds = ref<Set<string>>(readStringSet(PINNED_STORAGE_KEY))
  const unreadTaskIds = ref<Set<string>>(readStringSet(UNREAD_STORAGE_KEY))

  // Global search state
  const searchModalOpen = ref(false)
  const globalSearchQuery = ref('')
  const searchLoading = ref(false)
  const rawSearchHits = ref<TaskSearchHit[]>([])
  let searchTimer: ReturnType<typeof setTimeout> | null = null

  // Share dialog state
  const shareModalOpen = ref(false)
  const shareExpireHours = ref(168)
  const shareCreating = ref(false)
  const shareLoading = ref(false)
  const shareItems = ref<TaskShareView[]>([])

  const localBusy = ref(false)

  const scroll = useChatScroll()
  const dock = useChatDock()
  const composer = useChatComposer({
    storagePrefix: 'mate_agent_draft:',
    onRegisterAttachment: async (item) => {
      const res = await agentApi.registerAttachment({
        taskId: activeTask.value?.task.id,
        originalName: item.name,
        mimeType: item.mimeType,
        sizeBytes: item.sizeBytes,
        sha256Hex: item.sha256Hex,
      })
      return res.data?.id || undefined
    },
    onNotify: (level, message) => {
      if (level === 'success') MateMessage.success(message)
      else if (level === 'warning') MateMessage.warning(message)
      else MateMessage.error(message)
    },
  })

  const stream = useChatStreamSession({
    buildStreamUrl: (taskId) => agentApi.streamTaskUrl(taskId),
    onDeltaFlushed: () => {
      void scroll.scrollToBottom(false)
    },
    onStreamError: (_taskId, message) => {
      MateMessage.warning(message)
    },
    onRefreshSnapshot: async (taskId, opts) => {
      await refreshTaskSnapshot(taskId, opts.refreshList, opts.clearLive)
    },
  })

  const busy = computed(() => localBusy.value || stream.isBusy.value)
  const pendingApprovals = computed(() =>
    (activeTask.value?.approvals || []).filter((a) => a.status === 'PENDING'),
  )
  const activeProject = computed(() =>
    projects.value.find((p) => p.projectCode === activeProjectCode.value) || null,
  )
  const filteredProfiles = computed(() => {
    if (navScope.value === 'EXPERT') return profiles.value.filter((p) => p.kind !== 'TEAM')
    if (navScope.value === 'TEAM') return profiles.value.filter((p) => p.kind === 'TEAM')
    return profiles.value
  })
  const knowledgeCategories = computed(() =>
    Array.from(new Set(knowledgeDocs.value.map((d) => d.category).filter(Boolean))),
  )
  const mentionTargets = computed(() => {
    if (selectedProfile.value?.kind === 'TEAM' && selectedProfile.value.memberCodes.length) {
      return selectedProfile.value.memberCodes
    }
    return profiles.value.filter((p) => p.kind === 'EXPERT').slice(0, 6).map((p) => p.code)
  })
  const slashOptions = computed<AiSlashOption[]>(() => {
    const skillItems: AiSlashOption[] = skills.value
      .filter((s) => s.enabled !== 0)
      .map((s) => ({
        token: `/skill ${s.code}`,
        insert: `/skill ${s.code} `,
        desc: s.name,
        group: '技能调用',
        badge: boundSkillCodes.value.includes(s.code) ? '已绑定' : undefined,
      }))
    return [...DEFAULT_SLASH_COMMANDS, ...skillItems]
  })

  const sessionListItems = computed<AiSessionGroupEntry[]>(() => {
    const modeLabel = (m: TaskMode) => (m === 'CHAT' ? '对话' : m === 'PLAN' ? '规划' : '自动')
    return tasks.value.map((t) => ({
      id: t.id,
      title: t.title,
      meta: `${t.agentCode} · ${modeLabel(t.mode)} · ${t.status}`,
      status: t.status,
      createdAt: t.createdAt,
      pinned: pinnedTaskIds.value.has(t.id),
      unreadCount: unreadTaskIds.value.has(t.id) ? 1 : 0,
    }))
  })

  const scopeTabOptions = computed(() => [
    { key: 'ALL', label: '全部', count: tasks.value.length },
    { key: 'EXPERT', label: '专家', count: profiles.value.filter((p) => p.kind !== 'TEAM').length },
    { key: 'TEAM', label: '团队', count: profiles.value.filter((p) => p.kind === 'TEAM').length },
    { key: 'PROJECT', label: '项目', count: projects.value.length },
  ])

  const searchHitItems = computed<AiSearchHitItem[]>(() =>
    rawSearchHits.value.map((h) => ({
      taskId: h.taskId,
      taskTitle: h.taskTitle,
      meta: `${h.agentCode} · ${h.status}`,
      matchedStepId: h.matchedStepId,
      snippet: h.snippet,
    })),
  )

  const shareLinkItems = computed<AiShareLinkItem[]>(() =>
    shareItems.value.map((it) => ({
      id: it.id,
      shareToken: it.shareToken,
      title: it.title,
      expiresAt: it.expiresAt,
      revoked: it.revoked,
      viewCount: it.viewCount,
    })),
  )

  const rawSteps = computed<AgentStepView[]>(() => activeTask.value?.steps || [])
  const rawStepsById = computed(() => {
    const map = new Map<string, AgentStepView>()
    for (const s of rawSteps.value) map.set(s.id, s)
    return map
  })

  const trajectoryEntries = computed<TrajectoryEntry[]>(() =>
    buildTrajectoryEntries(rawSteps.value as unknown as RawChatStep[]),
  )

  const renderTurns = computed<AgentTurnRenderModel[]>(() => {
    if (!activeTask.value) return []
    const steps = rawSteps.value as unknown as RawChatStep[]
    const approvals = activeTask.value.approvals as unknown as RawApprovalItem[]
    const grouped = groupStepsIntoTurns(steps, approvals, {
      primaryAgentId: selectedProfile.value?.id,
      primaryAgentName: selectedProfile.value?.name || 'Assistant',
      taskStatus: activeTask.value.task.status,
      errorMessage: activeTask.value.task.errorMessage,
      isStreaming: busy.value,
    })

    return grouped.map((turn, idx) => {
      const isLast = idx === grouped.length - 1
      const thoughtText = turn.thinkingSteps
        .map((s) => s.contentSummary || '')
        .filter(Boolean)
        .join('\n\n')
      const answerText = turn.answerSteps
        .map((s) => s.contentSummary || '')
        .filter(Boolean)
        .join('\n\n')
      const processItems: AiProcessItem[] = turn.processItems
        .filter((item) => item.kind !== 'rag' && item.kind !== 'memory')
        .map((item) => ({
          id: item.id,
          kind: item.kind,
          name: item.name,
          status: item.status,
          riskLevel: item.riskLevel,
          latencyMs: item.latencyMs,
          summary: item.summary,
          hasArtifact: item.hasArtifact,
          payloadPreview: item.step.inputJson || undefined,
        }))
      const processLatencyMs = processItems.reduce((sum, p) => sum + (p.latencyMs || 0), 0)
      const citationSteps = turn.citationSteps
        .map((cs) => rawStepsById.value.get(cs.id))
        .filter((s): s is AgentStepView => Boolean(s))
      const memorySteps = turn.memorySteps
        .map((ms) => rawStepsById.value.get(ms.id))
        .filter((s): s is AgentStepView => Boolean(s))
      const planSteps = turn.planSteps
        .map((ps) => rawStepsById.value.get(ps.id))
        .filter((s): s is AgentStepView => Boolean(s))
      const matchedApprovals = (activeTask.value?.approvals || []).filter((a) =>
        turn.approvals.some((ta) => ta.id === a.id),
      )

      const data: AiTurnData = {
        id: turn.id,
        userStepId: turn.userStep?.id,
        userSpeaker:
          turn.userStep?.speakerName && turn.userStep.speakerName !== selectedProfile.value?.name
            ? turn.userStep.speakerName
            : '我',
        userText: turn.userStep ? stripUserPrefix(turn.userStep.contentSummary || '') : '',
        thoughtText,
        thinkingElapsedMs: isLast ? stream.gate.value.thinkingElapsedMs || undefined : undefined,
        processItems,
        processLatencyMs,
        answerText,
        lastStepId: turn.answerSteps[turn.answerSteps.length - 1]?.id,
        speakerName: turn.speakerName,
        modelLabel: turn.modelLabel || (isLast && busy.value ? (overrideModelCode.value || modelPool.value?.activeChatModel || '') : ''),
        providerCode: turn.providerCode,
        promptTokens: turn.promptTokens,
        completionTokens: turn.completionTokens,
        totalTokens: turn.totalTokens,
        ttftMs: isLast ? stream.gate.value.ttftMs ?? undefined : undefined,
        totalLatencyMs: turn.totalLatencyMs,
        isFallback: turn.isFallback,
        fallbackReason: turn.fallbackReason,
        status: turn.status,
        errorMessage: turn.errorMessage,
        resumable: turn.status === 'aborted' || turn.status === 'token_limit' || turn.status === 'failed',
      }

      return {
        turn,
        data,
        rawStepsById: rawStepsById.value,
        citationSteps,
        memorySteps,
        planSteps,
        approvals: matchedApprovals,
      }
    })
  })

  function syncUrlQuery() {
    const query: Record<string, string> = {}
    if (workspaceMode.value === 'project') query.mode = 'project'
    if (activeTask.value?.task.id) query.taskId = activeTask.value.task.id
    if (activeProjectCode.value) query.projectCode = activeProjectCode.value
    if (selectedProfile.value?.code) query.agentCode = selectedProfile.value.code
    void router.replace({ query })
  }

  function setWorkspaceMode(next: ChatWorkspaceMode) {
    workspaceMode.value = next
    if (next === 'project') {
      navScope.value = 'PROJECT'
      if (!activeProjectCode.value && projects.value.length) {
        activeProjectCode.value = projects.value[0].projectCode
      }
      if (!dock.isOpen.value) {
        dock.openFiles()
      }
    }
    composer.setSessionContext(next, activeTask.value?.task.id || null)
    syncUrlQuery()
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
    if (workspaceMode.value === 'project') {
      dock.openFiles()
    }
    syncUrlQuery()
    MateMessage.success(`已切换协作项目：${proj.name}`)
  }

  function togglePinTask(taskId: string) {
    const next = new Set(pinnedTaskIds.value)
    if (next.has(taskId)) next.delete(taskId)
    else next.add(taskId)
    pinnedTaskIds.value = next
    saveStringSet(PINNED_STORAGE_KEY, next)
  }

  function clearUnread(taskId: string) {
    if (!unreadTaskIds.value.has(taskId)) return
    const next = new Set(unreadTaskIds.value)
    next.delete(taskId)
    unreadTaskIds.value = next
    saveStringSet(UNREAD_STORAGE_KEY, next)
  }

  function markUnreadIfBackground(taskId: string) {
    if (activeTask.value?.task.id === taskId) return
    const next = new Set(unreadTaskIds.value)
    next.add(taskId)
    unreadTaskIds.value = next
    saveStringSet(UNREAD_STORAGE_KEY, next)
  }

  async function loadMemoriesForProfile(agentCode: string) {
    const res = await agentApi.listMemories({ agentCode }).catch(() => ({ data: [] as AgentMemoryView[] }))
    expertMemories.value = res.data || []
  }

  async function reloadMemoriesForCurrent() {
    if (selectedProfile.value) await loadMemoriesForProfile(selectedProfile.value.code)
  }

  async function loadBoundSkills(agentCode: string) {
    const res = await agentApi.listAgentSkills(agentCode).catch(() => ({ data: [] }))
    boundSkillCodes.value = (res.data || []).map((b) => b.skillCode).filter(Boolean)
  }

  async function reloadSkillsAndBindings() {
    const sRes = await agentApi.listSkills().catch(() => ({ data: [] as SkillPackageView[] }))
    skills.value = sRes.data || []
    if (selectedProfile.value) await loadBoundSkills(selectedProfile.value.code)
  }

  function mountSkillForTurn(skillCode: string) {
    if (!selectedSkillCodes.value.includes(skillCode)) {
      selectedSkillCodes.value = [...selectedSkillCodes.value, skillCode]
    }
  }

  function buildContextOptions(): TurnContextOptions {
    const attIds = composer.pendingAttachments.value.map((a) => a.id).filter(Boolean)
    const attText = composer.pendingAttachments.value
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

  async function refreshTaskSnapshot(taskId: string, refreshList: boolean, clearLiveOnDone: boolean) {
    try {
      const res = await agentApi.getTask(taskId)
      if (activeTask.value?.task.id === taskId) {
        activeTask.value = res.data
        const st = res.data.task.status
        const done = isClosedWithoutFollowUp(st) || st === 'SUCCEEDED' || st === 'WAITING_APPROVAL'
        if (done) {
          if (st === 'SUCCEEDED') stream.markCompleted(clearLiveOnDone)
          else if (st === 'CANCELLED') stream.markAborted()
          else if (st === 'FAILED' || st === 'ROLLED_BACK') {
            stream.markError(res.data.task.errorMessage || '执行失败')
          } else {
            stream.hydrateFromTaskSnapshot(taskId, st, res.data.task.errorMessage)
          }
          drainQueuedIfIdle()
        }
        await scroll.scrollToBottom(false)
      } else if (res.data.task.status === 'SUCCEEDED') {
        markUnreadIfBackground(taskId)
      }
      if (refreshList) {
        const listRes = await agentApi.listTasks({ limit: 50 })
        tasks.value = listRes.data || []
      }
    } catch {
      // Next SSE event or manual action will resync
    }
  }

  function drainQueuedIfIdle() {
    const nextItem = composer.popNextIfReady(busy.value, pendingApprovals.value.length > 0)
    if (!nextItem) return
    void nextTick().then(() => {
      composer.draft.value = nextItem.text
      void handleSend()
    })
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
    } else if (typeof route.query.agentCode === 'string' && route.query.agentCode) {
      const matched = profiles.value.find((p) => p.code === route.query.agentCode)
      if (matched) selectProfile(matched)
    } else if (!selectedProfile.value && profiles.value.length) {
      selectProfile(profiles.value[0])
    }

    if (workspaceMode.value === 'project' && !dock.isOpen.value) {
      dock.openFiles()
    }
  }

  async function openTask(taskId: string) {
    stream.stopStream(true)
    const res = await agentApi.getTask(taskId)
    activeTask.value = res.data
    mode.value = res.data.task.mode || 'CHAT'
    clearUnread(taskId)
    composer.setSessionContext(workspaceMode.value, taskId)
    scroll.resetForSession(taskId, false)

    const found = profiles.value.find((p) => p.code === res.data.task.agentCode)
    if (found) selectProfile(found)

    stream.hydrateFromTaskSnapshot(taskId, res.data.task.status, res.data.task.errorMessage)
    syncUrlQuery()
    await scroll.scrollToBottom(true)
  }

  function startNewSession() {
    stream.stopStream(true)
    activeTask.value = null
    inspectedStep.value = null
    composer.setSessionContext(workspaceMode.value, null)
    scroll.resetForSession(null, false)
    syncUrlQuery()
  }

  async function handleSend() {
    const text = composer.draft.value.trim()
    if (!text) return
    if (busy.value) {
      composer.enqueueDraft(text)
      return
    }
    if (!selectedProfile.value) {
      MateMessage.warning('请先选择左侧专家或团队')
      return
    }
    localBusy.value = true
    const targetTaskId =
      activeTask.value && !isClosedWithoutFollowUp(activeTask.value.task.status)
        ? activeTask.value.task.id
        : null
    stream.beginSend(targetTaskId)
    const contextOptions = buildContextOptions()
    composer.clearDraft()

    let streamingActive = false
    try {
      const res = !targetTaskId
        ? await agentApi.createTask(
            {
              agentCode: selectedProfile.value.code,
              goal: text,
              mode: mode.value,
              hitlPolicy: hitlPolicy.value,
              ...contextOptions,
            },
            true,
          )
        : await agentApi.postMessage(targetTaskId, text, contextOptions, true)

      activeTask.value = res.data
      composer.setSessionContext(workspaceMode.value, res.data.task.id)
      composer.clearAttachments()

      const st = res.data.task.status
      if (!isClosedWithoutFollowUp(st) && st !== 'SUCCEEDED' && st !== 'WAITING_APPROVAL') {
        streamingActive = true
        stream.startStream(res.data.task.id, false)
      } else {
        stream.hydrateFromTaskSnapshot(res.data.task.id, st, res.data.task.errorMessage)
      }

      if (text.startsWith('/remember ')) await reloadMemoriesForCurrent()
      const listRes = await agentApi.listTasks({ limit: 50 })
      tasks.value = listRes.data || []
      syncUrlQuery()
      await scroll.scrollToBottom(true)
    } catch {
      stream.markError('发送失败，请稍后重试', true)
      composer.draft.value = text
    } finally {
      localBusy.value = false
      if (!streamingActive) drainQueuedIfIdle()
    }
  }

  async function handleStop() {
    if (!activeTask.value) {
      stream.markAborted('已中止')
      return
    }
    try {
      const res = await agentApi.cancelTask(activeTask.value.task.id)
      activeTask.value = res.data
    } finally {
      stream.markAborted('已中止生成（已保留当前输出片段）')
    }
  }

  async function handleResumeTurn() {
    if (!activeTask.value || busy.value) return
    composer.draft.value = '请从上次中断处继续输出'
    await handleSend()
  }

  async function handleRegenerate() {
    if (!activeTask.value || busy.value) return
    localBusy.value = true
    stream.beginSend(activeTask.value.task.id)
    let streamingActive = false
    try {
      const res = await agentApi.regenerateTask(activeTask.value.task.id, buildContextOptions(), true)
      activeTask.value = res.data
      const st = res.data.task.status
      if (!isClosedWithoutFollowUp(st) && st !== 'SUCCEEDED' && st !== 'WAITING_APPROVAL') {
        streamingActive = true
        stream.startStream(res.data.task.id, false)
      } else {
        stream.hydrateFromTaskSnapshot(res.data.task.id, st, res.data.task.errorMessage)
      }
      await scroll.scrollToBottom(true)
    } finally {
      localBusy.value = false
      if (!streamingActive) drainQueuedIfIdle()
    }
  }

  async function handleEditStep(stepId: string, newText: string) {
    if (!activeTask.value || busy.value) return
    localBusy.value = true
    try {
      const res = await agentApi.editTaskStep(activeTask.value.task.id, stepId, newText, buildContextOptions())
      activeTask.value = res.data
      const listRes = await agentApi.listTasks({ limit: 50 })
      tasks.value = listRes.data || []
      MateMessage.success('已在新分支上重发修改后的消息')
      await scroll.scrollToBottom(true)
    } finally {
      localBusy.value = false
    }
  }

  async function handleForkTask(taskId: string) {
    const res = await agentApi.forkTask(taskId)
    activeTask.value = res.data
    const listRes = await agentApi.listTasks({ limit: 50 })
    tasks.value = listRes.data || []
    syncUrlQuery()
    MateMessage.success(`已创建分支会话：${res.data.task.title}`)
    await scroll.scrollToBottom(true)
  }

  async function handleForkAtStep(stepId: string) {
    if (!activeTask.value) return
    const res = await agentApi.forkTask(activeTask.value.task.id, stepId)
    activeTask.value = res.data
    const listRes = await agentApi.listTasks({ limit: 50 })
    tasks.value = listRes.data || []
    syncUrlQuery()
    MateMessage.success(`已从该消息创建分支：${res.data.task.title}`)
    await scroll.scrollToBottom(true)
  }

  async function handleRenameTask(entry: AiSessionGroupEntry) {
    const { value } = await MateMessageBox.prompt('请输入新的会话标题', '重命名会话', {
      inputValue: entry.title,
      inputPattern: /\S+/,
      inputErrorMessage: '标题不能为空',
    })
    const updated = await agentApi.renameTask(entry.id, value.trim())
    const found = tasks.value.find((t) => t.id === entry.id)
    if (found) found.title = updated.data.title
    if (activeTask.value?.task.id === entry.id) {
      activeTask.value = { ...activeTask.value, task: { ...activeTask.value.task, title: updated.data.title } }
    }
    MateMessage.success('会话已重命名')
  }

  async function handleExportTask(taskId: string, title = 'session') {
    const res = await agentApi.exportTaskMarkdown(taskId)
    const blob = new Blob([res.data || ''], { type: 'text/markdown;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${title.replace(/[^\w\u4e00-\u9fa5-]+/g, '_')}.md`
    a.click()
    URL.revokeObjectURL(url)
    MateMessage.success('已导出 Markdown 对话记录')
  }

  async function handleDeleteTask(entry: AiSessionGroupEntry) {
    await MateMessageBox.confirm(`确认删除会话「${entry.title}」吗？`, '删除确认', { type: 'warning' })
    await agentApi.deleteTask(entry.id)
    tasks.value = tasks.value.filter((item) => item.id !== entry.id)
    if (activeTask.value?.task.id === entry.id) startNewSession()
    MateMessage.success('会话已删除')
  }

  async function handleApprovePlan() {
    if (!activeTask.value) return
    localBusy.value = true
    try {
      const res = await agentApi.approvePlan(activeTask.value.task.id)
      activeTask.value = res.data
      const listRes = await agentApi.listTasks({ limit: 50 })
      tasks.value = listRes.data || []
      stream.hydrateFromTaskSnapshot(res.data.task.id, res.data.task.status, res.data.task.errorMessage)
    } finally {
      localBusy.value = false
    }
  }

  async function handleApproveGate(id: string, comment: string, sessionWide: boolean) {
    if (!activeTask.value) return
    const taskId = activeTask.value.task.id
    localBusy.value = true
    try {
      await agentApi.approveGate(id, { comment, sessionWide })
      const res = await agentApi.getTask(taskId)
      activeTask.value = res.data
      const st = res.data.task.status
      if (st === 'RUNNING' || st === 'PLANNING') {
        stream.markApprovalResumed(taskId)
        MateMessage.success('审批已通过，正在自动续跑回复...')
      } else {
        stream.hydrateFromTaskSnapshot(taskId, st, res.data.task.errorMessage)
        MateMessage.success('审批已通过')
      }
    } finally {
      localBusy.value = false
    }
  }

  async function handleRejectGate(id: string, comment: string) {
    if (!activeTask.value) return
    localBusy.value = true
    try {
      await agentApi.rejectGate(id, { comment })
      await openTask(activeTask.value.task.id)
      MateMessage.info('已拒绝变更')
    } finally {
      localBusy.value = false
    }
  }

  function onQuickAnswer(opt: string) {
    if (opt.includes('执行')) void handleApprovePlan()
    else composer.draft.value = '补充 traceId：'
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

  async function copyText(text: string) {
    try {
      await navigator.clipboard.writeText(text)
      MateMessage.success('已复制到剪贴板')
    } catch {
      MateMessage.warning('当前浏览器不支持自动复制')
    }
  }

  async function copyDirectLink() {
    const url = window.location.href
    await copyText(url)
  }

  function inspectStep(step: AgentStepView) {
    inspectedStep.value = step
    dock.openArtifact(step.id, step.toolName ? `产物 · ${step.toolName}` : '产物预览')
  }

  function inspectProcessItem(item: AiProcessItem) {
    const step = rawStepsById.value.get(item.id)
    if (step) inspectStep(step)
  }

  function inspectTrajectoryEntry(entry: Pick<TrajectoryEntry, 'id'>) {
    const step = rawStepsById.value.get(entry.id)
    if (step) inspectStep(step)
  }

  function onWorkspaceUpdated(ws: AgentWorkspaceView) {
    if (activeTask.value) {
      activeTask.value = { ...activeTask.value, workspace: ws }
    }
  }

  async function launchWelcomeCard(card: WelcomeCardTemplate) {
    mode.value = card.mode
    enableTools.value = card.tools
    if (card.title.includes('团队')) {
      const team = profiles.value.find((p) => p.kind === 'TEAM')
      if (team) selectProfile(team)
    }
    composer.draft.value = card.prompt
    await handleSend()
  }

  async function openSearchModal() {
    searchModalOpen.value = true
    await runGlobalSearch()
  }

  function scheduleGlobalSearch(val: string) {
    globalSearchQuery.value = val
    if (searchTimer) clearTimeout(searchTimer)
    searchTimer = setTimeout(() => { void runGlobalSearch() }, 220)
  }

  async function runGlobalSearch() {
    searchLoading.value = true
    try {
      const res = await agentApi.searchTasks(globalSearchQuery.value.trim(), 20)
      rawSearchHits.value = res.data || []
    } finally {
      searchLoading.value = false
    }
  }

  async function selectSearchHit(hit: AiSearchHitItem) {
    searchModalOpen.value = false
    await openTask(hit.taskId)
  }

  async function openShareModal() {
    if (!activeTask.value) return
    shareModalOpen.value = true
    await loadShareItems()
  }

  async function loadShareItems() {
    if (!activeTask.value) return
    shareLoading.value = true
    try {
      const res = await agentApi.listTaskShares(activeTask.value.task.id)
      shareItems.value = res.data || []
    } finally {
      shareLoading.value = false
    }
  }

  async function handleCreateShare() {
    if (!activeTask.value) return
    shareCreating.value = true
    try {
      const res = await agentApi.createTaskShare(activeTask.value.task.id, shareExpireHours.value)
      await loadShareItems()
      await copyShareUrl(res.data)
    } finally {
      shareCreating.value = false
    }
  }

  async function copyShareUrl(item: AiShareLinkItem | TaskShareView) {
    const url = `${window.location.origin}/share/${item.shareToken}`
    await copyText(url)
  }

  async function handleRevokeShare(item: AiShareLinkItem) {
    await agentApi.revokeTaskShare(item.id)
    MateMessage.success('分享链接已撤销')
    await loadShareItems()
  }

  function onGlobalKeydown(e: KeyboardEvent) {
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault()
      void openSearchModal()
      return
    }
    if (e.key === 'Escape' && busy.value && !searchModalOpen.value && !shareModalOpen.value) {
      void handleStop()
    }
  }

  watch(() => route.query.agentCode, (code) => {
    if (typeof code === 'string' && code) {
      const matched = profiles.value.find((p) => p.code === code)
      if (matched) selectProfile(matched)
    }
  })

  watch(() => route.query.mode, (m) => {
    if (m === 'project' || m === 'classic') {
      workspaceMode.value = m
    }
  })

  onMounted(() => {
    void loadBootstrap()
    window.addEventListener('keydown', onGlobalKeydown)
  })

  onBeforeUnmount(() => {
    window.removeEventListener('keydown', onGlobalKeydown)
    if (searchTimer) clearTimeout(searchTimer)
    stream.stopStream(false)
  })

  return {
    brandConfig,
    workspaceMode,
    navScope,
    taskQuery,
    sidebarWidth,
    profiles,
    filteredProfiles,
    projects,
    tasks,
    sessionListItems,
    scopeTabOptions,
    modelPool,
    knowledgeDocs,
    knowledgeCategories,
    skills,
    boundSkillCodes,
    connectors,
    expertMemories,
    selectedProfile,
    activeProjectCode,
    activeProject,
    overrideModelCode,
    activeTask,
    inspectedStep,
    rawSteps,
    trajectoryEntries,
    renderTurns,
    mode,
    hitlPolicy,
    enableKnowledge,
    knowledgeCategory,
    enableMemory,
    enableTools,
    selectedSkillCodes,
    selectedConnectorIds,
    mentionTargets,
    slashOptions,
    skillDrawerOpen,
    memoryDrawerOpen,
    connectorDrawerOpen,
    searchModalOpen,
    globalSearchQuery,
    searchLoading,
    searchHitItems,
    shareModalOpen,
    shareExpireHours,
    shareCreating,
    shareLoading,
    shareLinkItems,
    busy,
    pendingApprovals,
    scroll,
    dock,
    composer,
    stream,
    parseMemoryHits,
    setWorkspaceMode,
    selectProfile,
    selectProject,
    togglePinTask,
    reloadMemoriesForCurrent,
    reloadSkillsAndBindings,
    mountSkillForTurn,
    openTask,
    startNewSession,
    handleSend,
    handleStop,
    handleResumeTurn,
    handleRegenerate,
    handleEditStep,
    handleForkTask,
    handleForkAtStep,
    handleRenameTask,
    handleExportTask,
    handleDeleteTask,
    handleApprovePlan,
    handleApproveGate,
    handleRejectGate,
    onQuickAnswer,
    saveAsMemory,
    copyText,
    copyDirectLink,
    inspectStep,
    inspectProcessItem,
    inspectTrajectoryEntry,
    onWorkspaceUpdated,
    launchWelcomeCard,
    openSearchModal,
    scheduleGlobalSearch,
    selectSearchHit,
    openShareModal,
    handleCreateShare,
    copyShareUrl,
    handleRevokeShare,
  }
}

export type AgentChatWorkspace = ReturnType<typeof useAgentChatWorkspace>
