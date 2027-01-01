export interface RawChatStep {
  id: string
  stepNo: number
  speakerAgentId?: string
  speakerName?: string
  kind: 'THOUGHT' | 'PLAN' | 'TOOL_CALL' | 'TOOL_RESULT' | 'QUESTION' | 'APPROVAL' | 'MESSAGE'
  toolName?: string
  riskLevel?: 'L0' | 'L1' | 'L2'
  inputJson?: string
  contentSummary?: string
  artifactJson?: string
  status: string
  latencyMs: number
  tokenCost: number
  createdAt?: string
}

export interface RawApprovalItem {
  id: string
  stepId?: string
  toolName: string
  riskLevel: 'L0' | 'L1' | 'L2'
  title: string
  summary?: string
  payloadJson?: string
  rollbackPlan?: string
  status: 'PENDING' | 'APPROVED' | 'APPROVED_SESSION' | 'REJECTED' | 'EXPIRED'
  decidedBy?: string
  decisionComment?: string
  decidedAt?: string
  createdAt?: string
}

export type ChatProcessKind = 'tool' | 'mcp' | 'rag' | 'memory' | 'skill' | 'connector'

export interface ChatTurnProcessItem {
  id: string
  kind: ChatProcessKind
  name: string
  status: string
  riskLevel?: 'L0' | 'L1' | 'L2'
  latencyMs: number
  tokenCost: number
  summary: string
  hasArtifact: boolean
  step: RawChatStep
}

export interface ChatTurn {
  id: string
  userStep: RawChatStep | null
  thinkingSteps: RawChatStep[]
  processItems: ChatTurnProcessItem[]
  citationSteps: RawChatStep[]
  memorySteps: RawChatStep[]
  planSteps: RawChatStep[]
  answerSteps: RawChatStep[]
  approvals: RawApprovalItem[]
  status: 'completed' | 'aborted' | 'failed' | 'token_limit' | 'waiting_approval' | 'streaming'
  speakerName: string
  modelLabel: string
  providerCode: string
  promptTokens: number
  completionTokens: number
  totalTokens: number
  totalLatencyMs: number
  isFallback: boolean
  fallbackReason?: string
  errorMessage?: string
  tokenLimitReached: boolean
}

export interface TrajectoryEntry {
  id: string
  stepNo: number
  lane: 'reasoning' | 'tool' | 'context' | 'control'
  kind: RawChatStep['kind']
  label: string
  summary: string
  latencyMs: number
  tokenCost: number
  isError: boolean
  hasArtifact: boolean
  riskLevel?: 'L0' | 'L1' | 'L2'
  createdAt?: string
}

interface ParsedStepMeta {
  providerCode?: string
  model?: string
  promptTokens?: number
  completionTokens?: number
  totalTokens?: number
  live?: boolean
  fallbackReason?: string
}

function parseStepMeta(inputJson?: string): ParsedStepMeta {
  if (!inputJson) return {}
  try {
    return JSON.parse(inputJson) as ParsedStepMeta
  } catch {
    return {}
  }
}

export function isUserChatStep(step: RawChatStep, primaryAgentId?: string): boolean {
  const raw = step.contentSummary || ''
  if (raw.startsWith('用户目标：')) return true
  if (step.kind === 'MESSAGE' && primaryAgentId && step.speakerAgentId && step.speakerAgentId !== primaryAgentId) {
    return true
  }
  return false
}

export function classifyProcessKind(toolName?: string): ChatProcessKind {
  const name = (toolName || '').toLowerCase()
  if (name === 'knowledge_rag') return 'rag'
  if (name === 'memory_recall') return 'memory'
  if (name === 'skill_inject') return 'skill'
  if (name === 'connector_inject') return 'connector'
  if (name.startsWith('mcp:') || name.startsWith('mcp_') || name.includes('::')) return 'mcp'
  return 'tool'
}

export function groupStepsIntoTurns(
  steps: readonly RawChatStep[],
  approvals: readonly RawApprovalItem[] = [],
  opts?: {
    primaryAgentId?: string
    primaryAgentName?: string
    taskStatus?: string
    errorMessage?: string
    isStreaming?: boolean
  },
): ChatTurn[] {
  const turns: ChatTurn[] = []
  let current: ChatTurn | null = null

  const createTurn = (id: string, userStep: RawChatStep | null): ChatTurn => ({
    id,
    userStep,
    thinkingSteps: [],
    processItems: [],
    citationSteps: [],
    memorySteps: [],
    planSteps: [],
    answerSteps: [],
    approvals: [],
    status: 'completed',
    speakerName: opts?.primaryAgentName || 'Assistant',
    modelLabel: '',
    providerCode: '',
    promptTokens: 0,
    completionTokens: 0,
    totalTokens: 0,
    totalLatencyMs: 0,
    isFallback: false,
    tokenLimitReached: false,
  })

  for (const step of steps) {
    const asUser = step.kind === 'MESSAGE' && isUserChatStep(step, opts?.primaryAgentId)
    if (asUser) {
      current = createTurn(`turn-${step.id}`, step)
      turns.push(current)
      continue
    }

    if (!current) {
      current = createTurn(`turn-lead-${step.id}`, null)
      turns.push(current)
    }

    current.totalLatencyMs += step.latencyMs || 0
    if (step.speakerName) current.speakerName = step.speakerName

    if (step.kind === 'THOUGHT') {
      current.thinkingSteps.push(step)
      continue
    }

    if (step.kind === 'PLAN') {
      current.planSteps.push(step)
      continue
    }

    if (step.kind === 'TOOL_CALL' || step.kind === 'TOOL_RESULT') {
      const pKind = classifyProcessKind(step.toolName)
      if (pKind === 'rag') current.citationSteps.push(step)
      if (pKind === 'memory') current.memorySteps.push(step)
      current.processItems.push({
        id: step.id,
        kind: pKind,
        name: step.toolName || step.kind,
        status: step.status || 'DONE',
        riskLevel: step.riskLevel,
        latencyMs: step.latencyMs || 0,
        tokenCost: step.tokenCost || 0,
        summary: step.contentSummary || '',
        hasArtifact: Boolean(step.artifactJson),
        step,
      })
      continue
    }

    if (step.kind === 'MESSAGE') {
      current.answerSteps.push(step)
      const meta = parseStepMeta(step.inputJson)
      if (meta.model) current.modelLabel = meta.model
      if (meta.providerCode) current.providerCode = meta.providerCode
      if (typeof meta.promptTokens === 'number') current.promptTokens += meta.promptTokens
      if (typeof meta.completionTokens === 'number') current.completionTokens += meta.completionTokens
      if (typeof meta.totalTokens === 'number') {
        current.totalTokens += meta.totalTokens
      } else if (step.tokenCost) {
        current.totalTokens += step.tokenCost
      }
      if (meta.live === false) {
        current.isFallback = true
        if (meta.fallbackReason) current.fallbackReason = meta.fallbackReason
      }
    }
  }

  // Attach approvals to matching turn via stepId, or to the latest turn
  if (approvals.length > 0) {
    if (turns.length === 0) {
      turns.push(createTurn('turn-approval-only', null))
    }
    const stepToTurn = new Map<string, ChatTurn>()
    for (const turn of turns) {
      for (const s of turn.processItems) stepToTurn.set(s.id, turn)
      for (const s of turn.planSteps) stepToTurn.set(s.id, turn)
      for (const s of turn.answerSteps) stepToTurn.set(s.id, turn)
    }
    const lastTurn = turns[turns.length - 1]
    for (const gate of approvals) {
      const target = (gate.stepId && stepToTurn.get(gate.stepId)) || lastTurn
      target.approvals.push(gate)
    }
  }

  // Derive terminal / live status for the final turn
  if (turns.length > 0) {
    const lastTurn = turns[turns.length - 1]
    const st = (opts?.taskStatus || '').toUpperCase()
    const hasPendingApproval = lastTurn.approvals.some((a) => a.status === 'PENDING')
    if (opts?.isStreaming) {
      lastTurn.status = 'streaming'
    } else if (hasPendingApproval || st === 'WAITING_APPROVAL') {
      lastTurn.status = 'waiting_approval'
    } else if (st === 'CANCELLED') {
      lastTurn.status = 'aborted'
      lastTurn.errorMessage = opts?.errorMessage || '生成已中止'
    } else if (st === 'FAILED' || st === 'ROLLED_BACK') {
      lastTurn.status = 'failed'
      lastTurn.errorMessage = opts?.errorMessage || '执行异常'
    } else if (st === 'TOKEN_LIMIT') {
      lastTurn.status = 'token_limit'
      lastTurn.tokenLimitReached = true
      lastTurn.errorMessage = opts?.errorMessage || '已达到上下文 Token 上限'
    }
  }

  return turns
}

export function buildTrajectoryEntries(steps: readonly RawChatStep[]): TrajectoryEntry[] {
  return steps.map((step) => {
    let lane: TrajectoryEntry['lane'] = 'reasoning'
    if (step.kind === 'TOOL_CALL' || step.kind === 'TOOL_RESULT') {
      const pKind = classifyProcessKind(step.toolName)
      lane = pKind === 'rag' || pKind === 'memory' || pKind === 'skill' || pKind === 'connector'
        ? 'context'
        : 'tool'
    } else if (step.kind === 'PLAN' || step.kind === 'QUESTION' || step.kind === 'APPROVAL') {
      lane = 'control'
    }
    const statusUp = (step.status || '').toUpperCase()
    return {
      id: step.id,
      stepNo: step.stepNo,
      lane,
      kind: step.kind,
      label: step.toolName || step.speakerName || step.kind,
      summary: (step.contentSummary || '').slice(0, 140),
      latencyMs: step.latencyMs || 0,
      tokenCost: step.tokenCost || 0,
      isError: statusUp === 'FAILED' || statusUp === 'ERROR' || statusUp === 'REJECTED',
      hasArtifact: Boolean(step.artifactJson),
      riskLevel: step.riskLevel,
      createdAt: step.createdAt,
    }
  })
}
