import { client } from '../client'
import type { Result } from '../../types/result'

export type AgentKind = 'EXPERT' | 'TEAM'
export type AgentRoleType = 'CODER' | 'TESTER' | 'DEPLOYER' | 'OPS' | 'ARCHITECT' | 'GENERAL'
export type HitlPolicy = 'AUTO' | 'PLAN_FIRST' | 'STRICT'
export type ToolRiskLevel = 'L0' | 'L1' | 'L2'
export type TaskMode = 'CHAT' | 'PLAN' | 'AUTO'
export type TaskStatus =
  | 'PLANNING'
  | 'WAITING_APPROVAL'
  | 'RUNNING'
  | 'VERIFYING'
  | 'SUCCEEDED'
  | 'FAILED'
  | 'CANCELLED'
  | 'ROLLED_BACK'

export interface AgentProfileView {
  id: string
  code: string
  name: string
  nameEn?: string
  kind: AgentKind
  roleType: AgentRoleType
  description?: string
  icon?: string
  modelCode?: string
  systemPrompt?: string
  hitlPolicy: HitlPolicy
  riskCeiling: ToolRiskLevel
  toolAllowlist: string[]
  memberCodes: string[]
  enabled: number
  builtIn: number
  sort: number
}

export interface AgentProfileSave {
  code?: string
  name: string
  nameEn?: string
  kind?: AgentKind
  roleType?: AgentRoleType
  description?: string
  icon?: string
  modelCode?: string
  systemPrompt?: string
  hitlPolicy?: HitlPolicy
  riskCeiling?: ToolRiskLevel
  toolAllowlist?: string[]
  memberCodes?: string[]
  sort?: number
}

export interface AgentToolDescriptor {
  name: string
  category: string
  description: string
  riskLevel: ToolRiskLevel
  inputSchemaJson: string
  requiresRollbackPlan: boolean
}

export interface AgentToolExecutionResult {
  toolName: string
  success: boolean
  rawPayload: string
  latencyMs: number
}

export interface AgentStepView {
  id: string
  taskId: string
  stepNo: number
  speakerAgentId?: string
  speakerName?: string
  kind: 'THOUGHT' | 'PLAN' | 'TOOL_CALL' | 'TOOL_RESULT' | 'QUESTION' | 'APPROVAL' | 'MESSAGE'
  toolName?: string
  riskLevel?: ToolRiskLevel
  inputJson?: string
  contentSummary?: string
  artifactJson?: string
  status: string
  latencyMs: number
  tokenCost: number
  createdAt: string
}

export interface ApprovalGateView {
  id: string
  taskId: string
  stepId?: string
  agentId?: string
  toolName: string
  riskLevel: ToolRiskLevel
  title: string
  summary?: string
  payloadJson?: string
  rollbackPlan?: string
  status: 'PENDING' | 'APPROVED' | 'APPROVED_SESSION' | 'REJECTED' | 'EXPIRED'
  decidedBy?: string
  decisionComment?: string
  decidedAt?: string
  createdAt: string
}

export interface AgentTaskView {
  id: string
  ownerId?: string
  ownerName?: string
  agentId: string
  agentCode: string
  agentKind: AgentKind
  title: string
  goal: string
  mode: TaskMode
  hitlPolicy: HitlPolicy
  status: TaskStatus
  planMarkdown?: string
  maxSteps: number
  currentStep: number
  maxRetries: number
  retryCount: number
  tokenBudget: number
  tokensUsed: number
  summary?: string
  errorMessage?: string
  startedAt?: string
  finishedAt?: string
  createdAt: string
}

export interface AgentTaskDetailView {
  task: AgentTaskView
  steps: AgentStepView[]
  approvals: ApprovalGateView[]
}

export interface AgentTaskCreate {
  agentCode: string
  title?: string
  goal: string
  mode?: TaskMode
  hitlPolicy?: HitlPolicy
}

export const agentApi = {
  listProfiles(params?: { kind?: AgentKind; enabledOnly?: boolean }) {
    return client.get<any, Result<AgentProfileView[]>>('/agent/profiles', { params })
  },
  createProfile(body: AgentProfileSave) {
    return client.post<any, Result<string>>('/agent/profiles', body)
  },
  updateProfile(id: string, body: AgentProfileSave) {
    return client.put<any, Result<void>>(`/agent/profiles/${id}`, body)
  },
  toggleProfile(id: string, enabled: boolean) {
    return client.put<any, Result<void>>(`/agent/profiles/${id}/enabled`, null, { params: { enabled } })
  },
  deleteProfile(id: string) {
    return client.delete<any, Result<void>>(`/agent/profiles/${id}`)
  },

  listTasks(params?: { status?: TaskStatus; limit?: number }) {
    return client.get<any, Result<AgentTaskView[]>>('/agent/tasks', { params })
  },
  getTask(id: string) {
    return client.get<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}`)
  },
  createTask(body: AgentTaskCreate) {
    return client.post<any, Result<AgentTaskDetailView>>('/agent/tasks', body)
  },
  postMessage(id: string, message: string) {
    return client.post<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}/messages`, { message })
  },
  approvePlan(id: string) {
    return client.post<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}/plan/approve`)
  },
  cancelTask(id: string) {
    return client.post<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}/cancel`)
  },
  streamTaskUrl(id: string) {
    return `/api/v1/agent/tasks/${encodeURIComponent(id)}/stream`
  },

  listApprovals(params?: { status?: ApprovalGateView['status'] }) {
    return client.get<any, Result<ApprovalGateView[]>>('/agent/approvals', { params })
  },
  approveGate(id: string, body?: { comment?: string; sessionWide?: boolean }) {
    return client.post<any, Result<void>>(`/agent/approvals/${id}/approve`, body ?? {})
  },
  rejectGate(id: string, body?: { comment?: string }) {
    return client.post<any, Result<void>>(`/agent/approvals/${id}/reject`, body ?? {})
  },

  listTools() {
    return client.get<any, Result<AgentToolDescriptor[]>>('/agent/tools')
  },
  invokeTool(toolName: string, args?: Record<string, unknown>) {
    return client.post<any, Result<AgentToolExecutionResult>>(`/agent/tools/${encodeURIComponent(toolName)}/invoke`, args ?? {})
  },
}
