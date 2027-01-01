import { client } from '../client'
import type { Result } from '../../types/result'

export type AgentKind = 'EXPERT' | 'TEAM'
export type AgentRoleType = 'CODER' | 'TESTER' | 'DEPLOYER' | 'OPS' | 'ARCHITECT' | 'GENERAL'
export type HitlPolicy = 'AUTO' | 'PLAN_FIRST' | 'STRICT'
export type ToolRiskLevel = 'L0' | 'L1' | 'L2'
export type TaskMode = 'CHAT' | 'PLAN' | 'AUTO'
export type WorkspaceStatus = 'PROVISIONING' | 'READY' | 'DIRTY' | 'CLEANED' | 'FAILED'
export type HandoffStatus = 'AGENT_CONTROL' | 'USER_CONTROL' | 'RESUMED'
export type DelegationStatus = 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED'
export type AcpBackendType = 'BUILTIN' | 'CLAUDE_CODE' | 'CODEX' | 'OPENCODE'
export type ReleaseStatus =
  | 'PREFLIGHT'
  | 'WAITING_APPROVAL'
  | 'CANARY_OBSERVING'
  | 'PROMOTED'
  | 'ROLLED_BACK'
  | 'FAILED'
export type ImChannelProvider = 'FEISHU' | 'WECOM' | 'DINGTALK'
export type RunnerStatus = 'ONLINE' | 'OFFLINE' | 'DRAINING'
export type IncidentStatus = 'DIAGNOSING' | 'DIAGNOSED' | 'HANDED_OFF' | 'RESOLVED' | 'IGNORED'
export type ScheduleStatus = 'ACTIVE' | 'PAUSED'
export type MemoryTier = 'EPISODIC' | 'SEMANTIC' | 'PROCEDURAL'
export type ResourceShareScope = 'PRIVATE' | 'TENANT' | 'GLOBAL'
export type ConnectorMcpMode = 'REMOTE' | 'GATEWAY' | 'INTERNAL' | 'STDIO'
export type ConnectorTransportType = 'STREAMABLE_HTTP' | 'SSE' | 'STDIO' | 'INTERNAL' | 'GATEWAY'
export type ConnectorVisibility = 'OWNER' | 'ALL' | 'GROUPS'
export type ConnectorAuthStatus = 'OK' | 'REQUIRED' | 'EXPIRED'
export type ConnectorAuthKind = 'API_KEY' | 'PERSONAL_TOKEN' | 'OAUTH2' | 'CUSTOM_FIELDS' | 'IMAP_APP_PASSWORD' | 'NONE'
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
  mbtiType?: string
  shareScope?: ResourceShareScope
  forkedFromId?: string
  forkCount?: number
}

export interface MbtiPersonaTemplate {
  code: string
  name: string
  tagline: string
  stylePrompt: string
  traits: string[]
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
  mbtiType?: string
  shareScope?: ResourceShareScope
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

export interface AgentWorkspaceView {
  id: string
  taskId: string
  repoPath?: string
  worktreePath?: string
  branchName: string
  baseRef: string
  status: WorkspaceStatus
  handoffStatus: HandoffStatus
  handoffOwnerId?: string
  handoffNote?: string
  previewUrl?: string
  lastDiffStat?: string
  updatedAt?: string
}

export interface TeamDelegationView {
  id: string
  taskId: string
  memberAgentId?: string
  memberCode: string
  memberName?: string
  memberThreadId: string
  workspaceId?: string
  acpBackend: AcpBackendType
  status: DelegationStatus
  resultSummary?: string
  latencyMs: number
  tokenCost: number
  errorMessage?: string
  startedAt?: string
  finishedAt?: string
}

export interface WorkspaceFileEntry {
  path: string
  directory: boolean
  sizeBytes: number
  gitStatus: string
}

export interface WorkspaceDiffResult {
  branchName: string
  baseRef: string
  filesChanged: number
  insertions: number
  deletions: number
  unifiedDiff: string
  changedFiles: string[]
}

export interface SandboxCommandResult {
  command: string
  exitCode: number
  stdout: string
  stderr: string
  durationMs: number
  timedOut: boolean
}

export interface AcpBackendInfo {
  type: AcpBackendType
  displayName: string
  enabled: boolean
  available: boolean
  command: string
  detail: string
}

export interface PreflightCheckItem {
  name: string
  passed: boolean
  detail: string
}

export interface PreflightCheckReport {
  service: string
  targetVersion: string
  passed: boolean
  checks: PreflightCheckItem[]
}

export interface SloMetricsSnapshot {
  service: string
  window: string
  healthy: boolean
  errorRate: number
  p99Ms: number
  qps: number
  source: string
}

export interface DeployReleaseView {
  id: string
  tenantId?: string
  taskId?: string
  approvalId?: string
  serviceName: string
  targetVersion: string
  stableVersion: string
  canaryWeight: number
  status: ReleaseStatus
  preflightSummary?: string
  sloErrorRateMax: number
  sloP99MsMax: number
  observationWindowSec: number
  observedErrorRate?: number
  observedP99Ms?: number
  observedQps?: number
  rollbackReason?: string
  startedAt?: string
  finishedAt?: string
}

export interface ObservationOutcomeView {
  release: DeployReleaseView
  snapshot: SloMetricsSnapshot
  rolledBack: boolean
  reason: string
}

export interface ImDispatchResult {
  provider: ImChannelProvider
  sent: boolean
  dryRun: boolean
  cardPayloadJson: string
  detail: string
}

export interface EdgeRunnerNodeView {
  id: string
  nodeCode: string
  displayName?: string
  capabilitiesJson?: string
  status: RunnerStatus
  remoteAddress?: string
  activeTasks: number
  lastHeartbeatAt?: string
}

export interface BridgeDispatchResult {
  requestId: string
  nodeCode: string
  success: boolean
  output: string
  latencyMs: number
  error?: string
}

export interface SreIncidentView {
  id: string
  fingerprint: string
  alertName: string
  severity: string
  serviceName: string
  summary?: string
  status: IncidentStatus
  diagnosisTaskId?: string
  handoffTaskId?: string
  rootCauseSummary?: string
  firedAt?: string
  resolvedAt?: string
}

export interface KnowledgeDocView {
  id: string
  tenantId: string
  title: string
  category: string
  tags?: string
  content: string
  sourceRef?: string
  enabled: number
}

export interface KnowledgeSearchHit {
  docId: string
  title: string
  category: string
  score: number
  snippet: string
}

export interface TenantQuotaView {
  id: string
  tenantId: string
  dailyTokenLimit: number
  monthlyTokenLimit: number
  maxConcurrentTasks: number
  tokensUsedToday: number
  tokensUsedMonth: number
  tasksCreatedToday: number
  quotaDate?: string
  quotaMonth?: string
}

export interface TenantAuditReport {
  tenantId: string
  totalTasks: number
  succeededTasks: number
  failedTasks: number
  totalApprovals: number
  approvedCount: number
  rejectedCount: number
  tokensUsedToday: number
  dailyTokenLimit: number
  tokensUsedMonth: number
  monthlyTokenLimit: number
}

export interface ScheduledAgentTaskView {
  id: string
  name: string
  agentCode: string
  cronExpression: string
  prompt: string
  deliveryChannel: string
  status: ScheduleStatus
  lastRunAt?: string
  nextRunAt?: string
  lastTaskId?: string
  lastRunStatus?: string
  runCount: number
}

export interface AgentMemoryView {
  id: string
  tenantId: string
  agentCode: string
  workspaceId?: string
  tier: MemoryTier
  title: string
  content: string
  tags?: string
  importance: number
  recallCount: number
  pinned: number
}

export interface MemoryRecallHit {
  memoryId: string
  agentCode: string
  tier: MemoryTier
  title: string
  score: number
  content: string
  pinned: boolean
}

export interface MemoryStatsView {
  total: number
  pinnedCount: number
  episodicCount: number
  semanticCount: number
  proceduralCount: number
  totalRecalls: number
  duplicateCandidateCount: number
}

export interface MemoryDedupResult {
  scanned: number
  removed: number
}

export interface MemoryUpdateCommand {
  tier?: MemoryTier
  title?: string
  content?: string
  tags?: string
  importance?: number
}

export interface SkillSaveCommand {
  code?: string
  name: string
  version?: string
  category?: string
  description?: string
  promptTemplate?: string
  toolBindingsJson?: string
  shareScope?: ResourceShareScope
}

export interface SkillPackageView {
  id: string
  tenantId: string
  code: string
  name: string
  version: string
  category: string
  description?: string
  promptTemplate?: string
  shareScope: ResourceShareScope
  installCount: number
  enabled: number
  builtIn: number
}

export interface ConnectorCredentialField {
  key: string
  label: string
  labelZh: string
  type: 'text' | 'password' | 'url' | 'tags' | 'select' | string
  required: boolean
  secret: boolean
  placeholder?: string
  defaultValue?: string
  helpText?: string
  options?: string[]
}

export interface ConnectorCategorySummary {
  code: string
  nameZh: string
  nameEn: string
  count: number
}

export interface ConnectorCatalogEntry {
  kind: string
  name: string
  nameZh: string
  category: string
  authKind: ConnectorAuthKind
  mcpMode: ConnectorMcpMode
  transportType: ConnectorTransportType
  defaultEndpoint: string
  description: string
  icon?: string
  color?: string
  credentialFields?: ConnectorCredentialField[]
  quickAuthUrl?: string
  guideUrl?: string
  authHint?: string
  supportsQuickAuth?: boolean
  tags?: string[]
}

export interface ConnectorToolDescriptor {
  name: string
  title?: string
  description?: string
  inputSchemaJson?: string
  readOnlyHint?: boolean
  destructiveHint?: boolean
  riskLevel: ToolRiskLevel | string
}

export interface ConnectorProbeResult {
  id: string
  reachable: boolean
  status: string
  detail: string
  latencyMs: number
  toolCount?: number
  tools?: ConnectorToolDescriptor[]
  errorCode?: string
  httpStatus?: number
  authStatus?: ConnectorAuthStatus | string
}

export interface ConnectorToolInvokeResult {
  connectorId: string
  toolName: string
  success: boolean
  output: string
  error: boolean
  redacted: boolean
  latencyMs: number
  errorCode?: string
}

export interface ConnectorHealthEntry {
  connectorId: string
  connectorName: string
  kind: string
  status: 'HEALTHY' | 'COOLDOWN' | string
  failureKind?: string
  consecutiveFailures: number
  lastError?: string
  cooldownRemainingSec: number
  totalCalls: number
  errorCalls: number
  p50LatencyMs: number
  p95LatencyMs: number
  lastSuccessEpochMs?: number
  lastFailureEpochMs?: number
}

export interface ConnectorOAuthInfo {
  connectorId: string
  authKind: string
  authStatus: ConnectorAuthStatus | string
  expiresAtEpochMs?: number | null
  hasRefreshToken: boolean
  quickAuthUrl?: string
  guideUrl?: string
  authHint?: string
}

export interface ConnectorOAuthStartResult {
  authorizeUrl: string
  state: string
}

export interface ConnectorOAuthDiscoveryResult {
  found: boolean
  authorizationEndpoint: string
  tokenEndpoint: string
  registrationEndpoint?: string
  issuer?: string
  detail?: string
}

export interface ConnectorResourceDescriptor {
  uri: string
  name: string
  description?: string
  mimeType?: string
}

export interface ConnectorResourceContent {
  uri: string
  mimeType?: string
  text: string
  redacted: boolean
}

export interface ConnectorPromptDescriptor {
  name: string
  description?: string
  argumentNames: string[]
}

export interface ConnectorPromptResult {
  description?: string
  content: string
  redacted: boolean
}

export interface ConnectorAuditLogItem {
  id: string
  actorId?: string
  eventType: string
  resourceType?: string
  resourceId?: string
  severity: string
  redactedPayload?: string
  dlpHits?: number
  createdAt?: string
}

export interface ConnectorInstanceView {
  id: string
  kind: string
  name: string
  displayName?: string
  description?: string
  category: string
  authKind: ConnectorAuthKind
  mcpMode: ConnectorMcpMode
  transportType?: ConnectorTransportType
  endpointUrl: string
  hasCredentials: boolean
  credentialsMasked: string
  credentialKeysMasked?: Record<string, string>
  headerKeysMasked?: Record<string, string>
  command?: string
  args?: string[]
  envKeysMasked?: Record<string, string>
  allowedTools?: string[]
  defaultOpen?: boolean
  visibility?: ConnectorVisibility
  groupIds?: string[]
  ownerUserId?: string
  avatarIcon?: string
  specFingerprint?: string
  cachedToolCount?: number
  authStatus?: ConnectorAuthStatus
  timeoutMs?: number
  maxConcurrency?: number
  rateLimitQps?: number
  enabled: number
  lastProbeStatus: string
  lastProbeMessage?: string
  lastProbeAt?: string
}

export interface ConnectorSaveRequest {
  kind: string
  name: string
  displayName?: string
  description?: string
  category?: string
  authKind?: ConnectorAuthKind
  mcpMode?: ConnectorMcpMode
  transportType?: ConnectorTransportType
  endpointUrl?: string
  configJson?: string
  rawCredentials?: string
  credentials?: Record<string, string>
  clearCredentialKeys?: string[]
  headers?: Record<string, string>
  clearHeaderKeys?: string[]
  command?: string
  args?: string[]
  env?: Record<string, string>
  clearEnvKeys?: string[]
  allowedToolsJson?: string
  defaultOpen?: boolean
  visibility?: ConnectorVisibility
  groupIds?: string[]
  avatarIcon?: string
  timeoutMs?: number
  maxConcurrency?: number
  rateLimitQps?: number
}

export interface CustomMcpSaveRequest {
  name: string
  displayName?: string
  description?: string
  transportType: ConnectorTransportType
  endpointUrl?: string
  headers?: Record<string, string>
  clearHeaderKeys?: string[]
  command?: string
  args?: string[]
  env?: Record<string, string>
  clearEnvKeys?: string[]
  defaultOpen?: boolean
  visibility?: ConnectorVisibility
  groupIds?: string[]
  avatarIcon?: string
  timeoutMs?: number
  maxConcurrency?: number
  rateLimitQps?: number
  enabled?: boolean
}

export interface ConnectorDraftTestRequest {
  connectorId?: string
  kind?: string
  name?: string
  authKind?: ConnectorAuthKind
  mcpMode?: ConnectorMcpMode
  transportType?: ConnectorTransportType
  endpointUrl?: string
  rawCredentials?: string
  credentials?: Record<string, string>
  headers?: Record<string, string>
  command?: string
  args?: string[]
  env?: Record<string, string>
  timeoutMs?: number
}

export interface AgentTaskDetailView {
  task: AgentTaskView
  steps: AgentStepView[]
  approvals: ApprovalGateView[]
  workspace?: AgentWorkspaceView | null
  delegations?: TeamDelegationView[]
}

export interface TurnContextOptions {
  modelCode?: string
  skillCodes?: string[]
  enableKnowledge?: boolean
  knowledgeCategory?: string
  enableMemory?: boolean
  connectorIds?: string[]
  attachmentIds?: string[]
  attachmentContext?: string
  projectCode?: string
  enableTools?: boolean
}

export interface AgentTaskCreate extends TurnContextOptions {
  agentCode: string
  title?: string
  goal: string
  mode?: TaskMode
  hitlPolicy?: HitlPolicy
}

export interface TaskSearchHit {
  taskId: string
  taskTitle: string
  agentCode: string
  status: string
  matchedStepId?: string | null
  snippet: string
  updatedAt?: string
}

export interface TaskShareView {
  id: string
  taskId: string
  shareToken: string
  title: string
  expiresAt?: string | null
  revoked: boolean
  viewCount: number
  createdAt?: string
}

export interface SharedTaskMessage {
  id: string
  role: 'user' | 'assistant' | string
  speaker: string
  kind: 'MESSAGE' | 'THOUGHT' | string
  content: string
  createdAt?: string
}

export interface SharedTaskSnapshot {
  title: string
  agentName: string
  status: string
  createdAt?: string
  expiresAt?: string | null
  viewCount: number
  messages: SharedTaskMessage[]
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
  listMbtiCatalog() {
    return client.get<any, Result<MbtiPersonaTemplate[]>>('/agent/profiles/mbti')
  },
  listMarketplace() {
    return client.get<any, Result<AgentProfileView[]>>('/agent/profiles/marketplace')
  },
  forkProfile(id: string, body?: { newCode?: string; newName?: string }) {
    return client.post<any, Result<string>>(`/agent/profiles/${encodeURIComponent(id)}/fork`, body ?? {})
  },

  listTasks(params?: { status?: TaskStatus; limit?: number }) {
    return client.get<any, Result<AgentTaskView[]>>('/agent/tasks', { params })
  },
  searchTasks(q: string, limit = 20) {
    return client.get<any, Result<TaskSearchHit[]>>('/agent/tasks/search', { params: { q, limit } })
  },
  createTaskShare(taskId: string, expireHours = 168) {
    return client.post<any, Result<TaskShareView>>(`/agent/tasks/${encodeURIComponent(taskId)}/share`, { expireHours })
  },
  listTaskShares(taskId: string) {
    return client.get<any, Result<TaskShareView[]>>(`/agent/tasks/${encodeURIComponent(taskId)}/shares`)
  },
  revokeTaskShare(shareId: string) {
    return client.delete<any, Result<void>>(`/agent/tasks/shares/${encodeURIComponent(shareId)}`)
  },
  async getPublicShare(token: string): Promise<Result<SharedTaskSnapshot>> {
    const resp = await fetch(`/api/v1/agent/public/shares/${encodeURIComponent(token)}`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
    })
    return resp.json()
  },
  getTask(id: string) {
    return client.get<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}`)
  },
  createTask(body: AgentTaskCreate, async = false) {
    return client.post<any, Result<AgentTaskDetailView>>('/agent/tasks', body, { params: async ? { async: true } : undefined })
  },
  postMessage(id: string, message: string, options?: TurnContextOptions, async = false) {
    return client.post<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}/messages`, {
      message,
      ...(options || {}),
    }, { params: async ? { async: true } : undefined })
  },
  regenerateTask(id: string, options?: TurnContextOptions, async = false) {
    return client.post<any, Result<AgentTaskDetailView>>(`/agent/tasks/${id}/regenerate`, options || {}, {
      params: async ? { async: true } : undefined,
    })
  },
  renameTask(id: string, title: string) {
    return client.patch<any, Result<AgentTaskView>>(`/agent/tasks/${id}/title`, { title })
  },
  deleteTask(id: string) {
    return client.delete<any, Result<void>>(`/agent/tasks/${id}`)
  },
  forkTask(id: string, upToStepId?: string) {
    return client.post<any, Result<AgentTaskDetailView>>(`/agent/tasks/${encodeURIComponent(id)}/fork`, null, {
      params: upToStepId ? { upToStepId } : undefined,
    })
  },
  editTaskStep(id: string, stepId: string, message: string, options?: TurnContextOptions) {
    return client.post<any, Result<AgentTaskDetailView>>(
      `/agent/tasks/${encodeURIComponent(id)}/steps/${encodeURIComponent(stepId)}/edit`,
      { message, ...(options || {}) },
    )
  },
  exportTaskMarkdown(id: string) {
    return client.get<any, Result<string>>(`/agent/tasks/${encodeURIComponent(id)}/export`)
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
  listAcpBackends() {
    return client.get<any, Result<AcpBackendInfo[]>>('/agent/tools/acp-backends')
  },

  getWorkspace(taskId: string, provision = false) {
    return client.get<any, Result<AgentWorkspaceView | null>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace`, {
      params: { provision },
    })
  },
  provisionWorkspace(taskId: string, baseRef = 'HEAD') {
    return client.post<any, Result<AgentWorkspaceView>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/provision`, {
      baseRef,
    })
  },
  listWorkspaceFiles(taskId: string, path = '') {
    return client.get<any, Result<WorkspaceFileEntry[]>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/files`, {
      params: { path },
    })
  },
  readWorkspaceFile(taskId: string, path: string) {
    return client.get<any, Result<string>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/file`, {
      params: { path },
    })
  },
  getWorkspaceDiff(taskId: string) {
    return client.get<any, Result<WorkspaceDiffResult>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/diff`)
  },
  execWorkspaceCommand(taskId: string, command: string) {
    return client.post<any, Result<SandboxCommandResult>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/exec`, {
      command,
    })
  },
  takeoverWorkspace(taskId: string, body?: { note?: string; previewUrl?: string }) {
    return client.post<any, Result<AgentWorkspaceView>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/handoff/takeover`, body ?? {})
  },
  resumeWorkspace(taskId: string, body?: { note?: string }) {
    return client.post<any, Result<AgentWorkspaceView>>(`/agent/tasks/${encodeURIComponent(taskId)}/workspace/handoff/resume`, body ?? {})
  },

  listReleases(params?: { status?: ReleaseStatus; limit?: number }) {
    return client.get<any, Result<DeployReleaseView[]>>('/agent/releases', { params })
  },
  runPreflight(body: { serviceName: string; targetVersion: string }) {
    return client.post<any, Result<PreflightCheckReport>>('/agent/releases/preflight', body)
  },
  startCanaryRelease(body: {
    taskId?: string
    serviceName: string
    targetVersion: string
    stableVersion?: string
    canaryWeight?: number
    sloErrorRateMax?: number
    sloP99MsMax?: number
    observationWindowSec?: number
  }) {
    return client.post<any, Result<DeployReleaseView>>('/agent/releases/canary', body)
  },
  activateRelease(id: string) {
    return client.post<any, Result<DeployReleaseView>>(`/agent/releases/${encodeURIComponent(id)}/activate`)
  },
  observeRelease(id: string, override?: SloMetricsSnapshot) {
    return client.post<any, Result<ObservationOutcomeView>>(
      `/agent/releases/${encodeURIComponent(id)}/observe`,
      override ?? null,
    )
  },
  promoteRelease(id: string) {
    return client.post<any, Result<DeployReleaseView>>(`/agent/releases/${encodeURIComponent(id)}/promote`)
  },
  rollbackRelease(id: string, reason?: string) {
    return client.post<any, Result<DeployReleaseView>>(`/agent/releases/${encodeURIComponent(id)}/rollback`, {
      reason,
    })
  },
  previewImCards(approvalId: string) {
    return client.get<any, Result<ImDispatchResult[]>>(`/agent/releases/im/preview/${encodeURIComponent(approvalId)}`)
  },

  listRunnerNodes() {
    return client.get<any, Result<EdgeRunnerNodeView[]>>('/agent/bridge/nodes')
  },
  dispatchRunnerCommand(nodeCode: string, body: { taskId?: string; command: string }) {
    return client.post<any, Result<BridgeDispatchResult>>(
      `/agent/bridge/nodes/${encodeURIComponent(nodeCode)}/dispatch`,
      body,
    )
  },
  drainRunnerNode(nodeCode: string) {
    return client.post<any, Result<EdgeRunnerNodeView>>(`/agent/bridge/nodes/${encodeURIComponent(nodeCode)}/drain`)
  },

  listIncidents(params?: { status?: IncidentStatus; limit?: number }) {
    return client.get<any, Result<SreIncidentView[]>>('/agent/incidents', { params })
  },
  simulateAlert(body?: { serviceName?: string; alertName?: string; severity?: string; summary?: string }) {
    return client.post<any, Result<SreIncidentView>>('/agent/incidents/simulate', body ?? {})
  },
  handoffIncident(id: string) {
    return client.post<any, Result<SreIncidentView>>(`/agent/incidents/${encodeURIComponent(id)}/handoff`)
  },
  resolveIncident(id: string) {
    return client.post<any, Result<SreIncidentView>>(`/agent/incidents/${encodeURIComponent(id)}/resolve`)
  },

  listKnowledgeDocs(category?: string) {
    return client.get<any, Result<KnowledgeDocView[]>>('/agent/governance/knowledge', {
      params: category ? { category } : undefined,
    })
  },
  searchKnowledge(query: string, category?: string, topK = 5) {
    return client.get<any, Result<KnowledgeSearchHit[]>>('/agent/governance/knowledge/search', {
      params: { query, category, topK },
    })
  },
  createKnowledgeDoc(body: { title: string; category?: string; tags?: string; content: string; sourceRef?: string }) {
    return client.post<any, Result<KnowledgeDocView>>('/agent/governance/knowledge', body)
  },
  deleteKnowledgeDoc(id: string) {
    return client.delete<any, Result<void>>(`/agent/governance/knowledge/${encodeURIComponent(id)}`)
  },
  getTenantQuota() {
    return client.get<any, Result<TenantQuotaView>>('/agent/governance/quota')
  },
  updateTenantQuota(body: { dailyTokenLimit: number; monthlyTokenLimit: number; maxConcurrentTasks: number }) {
    return client.put<any, Result<TenantQuotaView>>('/agent/governance/quota', body)
  },
  getTenantAudit() {
    return client.get<any, Result<TenantAuditReport>>('/agent/governance/audit')
  },

  listSchedules() {
    return client.get<any, Result<ScheduledAgentTaskView[]>>('/agent/schedules')
  },
  createSchedule(body: { name: string; agentCode: string; cronExpression: string; prompt: string; deliveryChannel?: string }) {
    return client.post<any, Result<ScheduledAgentTaskView>>('/agent/schedules', body)
  },
  toggleSchedule(id: string, active: boolean) {
    return client.put<any, Result<ScheduledAgentTaskView>>(`/agent/schedules/${encodeURIComponent(id)}/toggle`, null, {
      params: { active },
    })
  },
  triggerSchedule(id: string) {
    return client.post<any, Result<ScheduledAgentTaskView>>(`/agent/schedules/${encodeURIComponent(id)}/trigger`)
  },
  deleteSchedule(id: string) {
    return client.delete<any, Result<void>>(`/agent/schedules/${encodeURIComponent(id)}`)
  },

  listMemories(params?: { agentCode?: string; tier?: MemoryTier }) {
    return client.get<any, Result<AgentMemoryView[]>>('/agent/memories', { params })
  },
  getMemoryStats(agentCode?: string) {
    return client.get<any, Result<MemoryStatsView>>('/agent/memories/stats', {
      params: agentCode ? { agentCode } : undefined,
    })
  },
  recallMemories(params: { agentCode?: string; query: string; topK?: number }) {
    return client.get<any, Result<MemoryRecallHit[]>>('/agent/memories/recall', { params })
  },
  createMemory(body: { agentCode: string; tier: MemoryTier; title: string; content: string; tags?: string; importance?: number }) {
    return client.post<any, Result<AgentMemoryView>>('/agent/memories', body)
  },
  updateMemory(id: string, body: MemoryUpdateCommand) {
    return client.put<any, Result<AgentMemoryView>>(`/agent/memories/${encodeURIComponent(id)}`, body)
  },
  pinMemory(id: string, pinned: boolean) {
    return client.put<any, Result<AgentMemoryView>>(`/agent/memories/${encodeURIComponent(id)}/pin`, null, {
      params: { pinned },
    })
  },
  dedupMemories(agentCode?: string) {
    return client.post<any, Result<MemoryDedupResult>>('/agent/memories/dedup', null, {
      params: agentCode ? { agentCode } : undefined,
    })
  },
  deleteMemory(id: string) {
    return client.delete<any, Result<void>>(`/agent/memories/${encodeURIComponent(id)}`)
  },
  exportMemories(agentCode?: string) {
    return client.get<any, Result<{ agentCode: string; count: number; items: unknown[] }>>('/agent/memories/export', {
      params: agentCode ? { agentCode } : undefined,
    })
  },
  importMemories(items: Array<{ agentCode?: string; tier?: MemoryTier; title: string; content: string; tags?: string; importance?: number }>, agentCode?: string) {
    return client.post<any, Result<number>>('/agent/memories/import', items, {
      params: agentCode ? { agentCode } : undefined,
    })
  },

  listSkills(params?: { category?: string; scope?: ResourceShareScope }) {
    return client.get<any, Result<SkillPackageView[]>>('/agent/skills', { params })
  },
  createSkill(body: SkillSaveCommand) {
    return client.post<any, Result<SkillPackageView>>('/agent/skills', body)
  },
  updateSkill(id: string, body: Omit<SkillSaveCommand, 'code'>) {
    return client.put<any, Result<SkillPackageView>>(`/agent/skills/${encodeURIComponent(id)}`, body)
  },
  toggleSkill(id: string, enabled: boolean) {
    return client.put<any, Result<SkillPackageView>>(`/agent/skills/${encodeURIComponent(id)}/enabled`, null, {
      params: { enabled },
    })
  },
  deleteSkill(id: string) {
    return client.delete<any, Result<void>>(`/agent/skills/${encodeURIComponent(id)}`)
  },
  listAgentSkills(agentCode: string) {
    return client.get<any, Result<Array<{ id: string; agentCode: string; skillCode: string; enabled: number }>>>(
      `/agent/skills/agent/${encodeURIComponent(agentCode)}`,
    )
  },
  bindSkill(agentCode: string, skillCode: string) {
    return client.post<any, Result<unknown>>(`/agent/skills/agent/${encodeURIComponent(agentCode)}/bind`, null, {
      params: { skillCode },
    })
  },
  unbindSkill(agentCode: string, skillCode: string) {
    return client.delete<any, Result<void>>(
      `/agent/skills/agent/${encodeURIComponent(agentCode)}/bind/${encodeURIComponent(skillCode)}`,
    )
  },

  listConnectorCatalog(params?: { category?: string; q?: string }) {
    return client.get<any, Result<ConnectorCatalogEntry[]>>('/agent/connectors/catalog', { params })
  },
  listConnectorCategories() {
    return client.get<any, Result<ConnectorCategorySummary[]>>('/agent/connectors/categories')
  },
  listConnectors() {
    return client.get<any, Result<ConnectorInstanceView[]>>('/agent/connectors')
  },
  createConnector(body: ConnectorSaveRequest) {
    return client.post<any, Result<ConnectorInstanceView>>('/agent/connectors', body)
  },
  updateConnector(id: string, body: Partial<ConnectorSaveRequest>) {
    return client.put<any, Result<ConnectorInstanceView>>(`/agent/connectors/${encodeURIComponent(id)}`, body)
  },
  toggleConnector(id: string, enabled: boolean) {
    return client.put<any, Result<ConnectorInstanceView>>(
      `/agent/connectors/${encodeURIComponent(id)}/enabled`,
      null,
      { params: { enabled } },
    )
  },
  updateConnectorDefaultOpen(id: string, defaultOpen: boolean) {
    return client.patch<any, Result<ConnectorInstanceView>>(
      `/agent/connectors/${encodeURIComponent(id)}/default-open`,
      null,
      { params: { defaultOpen } },
    )
  },
  updateConnectorVisibility(id: string, body: { visibility: ConnectorVisibility; groupIds?: string[] }) {
    return client.patch<any, Result<ConnectorInstanceView>>(
      `/agent/connectors/${encodeURIComponent(id)}/visibility`,
      body,
    )
  },
  deleteConnector(id: string) {
    return client.delete<any, Result<void>>(`/agent/connectors/${encodeURIComponent(id)}`)
  },
  probeConnector(id: string) {
    return client.post<any, Result<ConnectorProbeResult>>(`/agent/connectors/${encodeURIComponent(id)}/probe`)
  },
  testConnectorDraft(body: ConnectorDraftTestRequest) {
    return client.post<any, Result<ConnectorProbeResult>>('/agent/connectors/test-draft', body)
  },
  listConnectorTools(id: string, refresh = false) {
    return client.get<any, Result<ConnectorToolDescriptor[]>>(
      `/agent/connectors/${encodeURIComponent(id)}/tools`,
      { params: { refresh } },
    )
  },
  invokeConnectorTool(id: string, toolName: string, args: Record<string, any> = {}) {
    return client.post<any, Result<ConnectorToolInvokeResult>>(
      `/agent/connectors/${encodeURIComponent(id)}/tools/${encodeURIComponent(toolName)}/invoke`,
      args,
    )
  },
  listConnectorHealth() {
    return client.get<any, Result<ConnectorHealthEntry[]>>('/agent/connectors/health')
  },
  resetConnectorHealth(connectorId?: string) {
    return client.post<any, Result<void>>('/agent/connectors/health/reset', null, {
      params: connectorId ? { connectorId } : undefined,
    })
  },
  listCustomMcps() {
    return client.get<any, Result<ConnectorInstanceView[]>>('/agent/connectors/custom-mcp')
  },
  createCustomMcp(body: CustomMcpSaveRequest) {
    return client.post<any, Result<ConnectorInstanceView>>('/agent/connectors/custom-mcp', body)
  },
  updateCustomMcp(id: string, body: Partial<CustomMcpSaveRequest>) {
    return client.put<any, Result<ConnectorInstanceView>>(
      `/agent/connectors/custom-mcp/${encodeURIComponent(id)}`,
      body,
    )
  },
  patchCustomMcp(id: string, body: Record<string, any>) {
    return client.patch<any, Result<ConnectorInstanceView>>(
      `/agent/connectors/custom-mcp/${encodeURIComponent(id)}`,
      body,
    )
  },
  testCustomMcp(body: ConnectorDraftTestRequest) {
    return client.post<any, Result<ConnectorProbeResult>>('/agent/connectors/custom-mcp/test', body)
  },
  deleteCustomMcp(id: string) {
    return client.delete<any, Result<void>>(`/agent/connectors/custom-mcp/${encodeURIComponent(id)}`)
  },
  getConnectorAuthInfo(id: string) {
    return client.get<any, Result<ConnectorOAuthInfo>>(`/agent/connectors/${encodeURIComponent(id)}/auth-info`)
  },
  startConnectorOAuth(
    id: string,
    body: {
      authorizeUrl: string
      tokenUrl: string
      clientId: string
      clientSecret?: string
      redirectUri?: string
      scope?: string
    },
  ) {
    return client.post<any, Result<ConnectorOAuthStartResult>>(
      `/agent/connectors/${encodeURIComponent(id)}/oauth/start`,
      body,
    )
  },
  refreshConnectorOAuth(id: string) {
    return client.post<any, Result<ConnectorOAuthInfo>>(
      `/agent/connectors/${encodeURIComponent(id)}/oauth/refresh`,
    )
  },
  discoverConnectorOAuth(endpointUrl: string) {
    return client.post<any, Result<ConnectorOAuthDiscoveryResult>>(
      '/agent/connectors/oauth/discover',
      { endpointUrl },
    )
  },
  updateConnectorAllowedTools(id: string, allowedTools: string[]) {
    return client.patch<any, Result<ConnectorInstanceView>>(
      `/agent/connectors/${encodeURIComponent(id)}/allowed-tools`,
      allowedTools,
    )
  },
  listConnectorResources(id: string) {
    return client.get<any, Result<ConnectorResourceDescriptor[]>>(
      `/agent/connectors/${encodeURIComponent(id)}/resources`,
    )
  },
  readConnectorResource(id: string, uri: string) {
    return client.post<any, Result<ConnectorResourceContent>>(
      `/agent/connectors/${encodeURIComponent(id)}/resources/read`,
      { uri },
    )
  },
  listConnectorPrompts(id: string) {
    return client.get<any, Result<ConnectorPromptDescriptor[]>>(
      `/agent/connectors/${encodeURIComponent(id)}/prompts`,
    )
  },
  renderConnectorPrompt(id: string, name: string, args: Record<string, any> = {}) {
    return client.post<any, Result<ConnectorPromptResult>>(
      `/agent/connectors/${encodeURIComponent(id)}/prompts/${encodeURIComponent(name)}/render`,
      args,
    )
  },
  listConnectorAuditLogs(limit = 50) {
    return client.get<any, Result<ConnectorAuditLogItem[]>>(
      '/agent/connectors/audit-logs',
      { params: { limit } },
    )
  },

  listBridgePeers() {
    return client.get<any, Result<BridgePeerView[]>>('/agent/federation/peers')
  },
  createBridgePeer(body: { peerCode: string; displayName: string; endpointUrl: string; rawToken?: string }) {
    return client.post<any, Result<BridgePeerView>>('/agent/federation/peers', body)
  },
  probeBridgePeer(id: string) {
    return client.post<any, Result<BridgePeerView>>(`/agent/federation/peers/${encodeURIComponent(id)}/probe`)
  },
  connectBridgePeer(id: string) {
    return client.post<any, Result<BridgePeerView>>(`/agent/federation/peers/${encodeURIComponent(id)}/connect`)
  },
  disconnectBridgePeer(id: string) {
    return client.post<any, Result<BridgePeerView>>(`/agent/federation/peers/${encodeURIComponent(id)}/disconnect`)
  },
  deleteBridgePeer(id: string) {
    return client.delete<any, Result<void>>(`/agent/federation/peers/${encodeURIComponent(id)}`)
  },
  resolveFederatedAgent(federatedId: string) {
    return client.get<any, Result<FederatedRouteView>>('/agent/federation/peers/resolve', {
      params: { federatedId },
    })
  },

  listProjects() {
    return client.get<any, Result<AgentProjectView[]>>('/agent/projects')
  },
  getProjectDetail(id: string) {
    return client.get<any, Result<{ project: AgentProjectView; members: ProjectMemberView[] }>>(
      `/agent/projects/${encodeURIComponent(id)}`,
    )
  },
  createProject(body: { projectCode: string; name: string; description?: string; repoUrl?: string; defaultBranch?: string; defaultAgentCode?: string }) {
    return client.post<any, Result<AgentProjectView>>('/agent/projects', body)
  },
  archiveProject(id: string, archived: boolean) {
    return client.put<any, Result<AgentProjectView>>(`/agent/projects/${encodeURIComponent(id)}/archive`, null, {
      params: { archived },
    })
  },
  addProjectMember(projectId: string, body: { memberType: ProjectMemberType; memberRef: string; role: ProjectRole }) {
    return client.post<any, Result<ProjectMemberView>>(`/agent/projects/${encodeURIComponent(projectId)}/members`, body)
  },
  removeProjectMember(projectId: string, memberId: string) {
    return client.delete<any, Result<void>>(`/agent/projects/${encodeURIComponent(projectId)}/members/${encodeURIComponent(memberId)}`)
  },
  deleteProject(id: string) {
    return client.delete<any, Result<void>>(`/agent/projects/${encodeURIComponent(id)}`)
  },

  listDistillations(status?: DistillationStatus) {
    return client.get<any, Result<SkillDistillationView[]>>('/agent/distillations', {
      params: status ? { status } : undefined,
    })
  },
  distillFromTask(taskId: string) {
    return client.post<any, Result<SkillDistillationView>>(`/agent/distillations/from-task/${encodeURIComponent(taskId)}`)
  },
  promoteDistillation(id: string) {
    return client.post<any, Result<SkillDistillationView>>(`/agent/distillations/${encodeURIComponent(id)}/promote`)
  },
  dismissDistillation(id: string) {
    return client.post<any, Result<SkillDistillationView>>(`/agent/distillations/${encodeURIComponent(id)}/dismiss`)
  },

  listBrowserSessions() {
    return client.get<any, Result<BrowserSessionView[]>>('/agent/browser/sessions')
  },
  createBrowserSession(body: { taskId?: string; title: string; startUrl: string; cdpEndpoint?: string; viewport?: string }) {
    return client.post<any, Result<BrowserSessionView>>('/agent/browser/sessions', body)
  },
  toggleBrowserRecording(id: string, recording: boolean) {
    return client.put<any, Result<BrowserSessionView>>(`/agent/browser/sessions/${encodeURIComponent(id)}/recording`, null, {
      params: { recording },
    })
  },
  listBrowserActions(id: string) {
    return client.get<any, Result<BrowserActionView[]>>(`/agent/browser/sessions/${encodeURIComponent(id)}/actions`)
  },
  appendBrowserAction(id: string, body: { actionType: BrowserActionType; selector?: string; targetUrl?: string; inputValue?: string; note?: string }) {
    return client.post<any, Result<BrowserActionView>>(`/agent/browser/sessions/${encodeURIComponent(id)}/actions`, body)
  },
  exportBrowserScript(id: string) {
    return client.get<any, Result<string>>(`/agent/browser/sessions/${encodeURIComponent(id)}/export-script`)
  },
  exportBrowserSkill(id: string) {
    return client.post<any, Result<SkillPackageView>>(`/agent/browser/sessions/${encodeURIComponent(id)}/export-skill`)
  },
  deleteBrowserSession(id: string) {
    return client.delete<any, Result<void>>(`/agent/browser/sessions/${encodeURIComponent(id)}`)
  },

  listTerminalSessions() {
    return client.get<any, Result<TerminalSessionView[]>>('/agent/terminal/sessions')
  },
  analyzeTerminalCommand(command: string) {
    return client.post<any, Result<TerminalCommandAdvice>>('/agent/terminal/sessions/analyze', { command })
  },
  diagnoseTerminalOutput(command: string, stderrText: string) {
    return client.post<any, Result<string>>('/agent/terminal/sessions/diagnose', { command, stderrText })
  },

  listDevices() {
    return client.get<any, Result<RemoteDeviceView[]>>('/agent/devices')
  },
  registerDevice(body: { deviceCode: string; displayName: string; platform?: DevicePlatform; resolution?: string }) {
    return client.post<any, Result<RemoteDeviceView>>('/agent/devices', body)
  },
  leaseDevice(id: string, taskId: string, ttlSeconds = 300) {
    return client.post<any, Result<RemoteDeviceView>>(`/agent/devices/${encodeURIComponent(id)}/lease`, { taskId, ttlSeconds })
  },
  releaseDevice(id: string, taskId: string) {
    return client.post<any, Result<RemoteDeviceView>>(`/agent/devices/${encodeURIComponent(id)}/release`, null, {
      params: { taskId },
    })
  },
  deleteDevice(id: string) {
    return client.delete<any, Result<void>>(`/agent/devices/${encodeURIComponent(id)}`)
  },

  listPlugins() {
    return client.get<any, Result<AgentPluginView[]>>('/agent/plugins')
  },
  installPlugin(body: { pluginCode: string; name: string; version: string; author?: string; description?: string; permissions?: string[] }) {
    return client.post<any, Result<AgentPluginView>>('/agent/plugins', body)
  },
  togglePlugin(id: string, enabled: boolean) {
    return client.put<any, Result<AgentPluginView>>(`/agent/plugins/${encodeURIComponent(id)}/enabled`, null, {
      params: { enabled },
    })
  },
  uninstallPlugin(id: string) {
    return client.delete<any, Result<void>>(`/agent/plugins/${encodeURIComponent(id)}`)
  },

  listThemes() {
    return client.get<any, Result<ConsoleThemeView[]>>('/agent/themes')
  },
  activateTheme(id: string) {
    return client.put<any, Result<ConsoleThemeView>>(`/agent/themes/${encodeURIComponent(id)}/activate`)
  },

  listAcpSessions() {
    return client.get<any, Result<AcpInboundSessionView[]>>('/agent/acp/sessions')
  },

  listPools() {
    return client.get<any, Result<ManagedAgentPoolView[]>>('/agent/pools')
  },
  pausePool(id: string) {
    return client.put<any, Result<ManagedAgentPoolView>>(`/agent/pools/${encodeURIComponent(id)}/pause`)
  },
  resumePool(id: string) {
    return client.put<any, Result<ManagedAgentPoolView>>(`/agent/pools/${encodeURIComponent(id)}/resume`)
  },

  listImInbound(limit = 30) {
    return client.get<any, Result<ImInboundMessageView[]>>('/agent/im/inbound', { params: { limit } })
  },
  simulateImInbound(body: { channel: ImInboundChannel; senderName?: string; rawText: string }) {
    return client.post<any, Result<ImInboundMessageView>>('/agent/im/inbound/simulate', body)
  },

  getUsageSummary() {
    return client.get<any, Result<UsageCostReport>>('/agent/usage/summary')
  },

  listAttachments(taskId?: string) {
    return client.get<any, Result<AgentAttachmentView[]>>('/agent/attachments', {
      params: taskId ? { taskId } : undefined,
    })
  },
  registerAttachment(body: {
    taskId?: string
    originalName: string
    mimeType: string
    sizeBytes: number
    sha256Hex: string
  }) {
    return client.post<any, Result<AgentAttachmentView>>('/agent/attachments', body)
  },

  executeControlPlane(utterance: string, confirmed: boolean) {
    return client.post<any, Result<ControlPlaneOpView>>('/agent/control-plane/execute', { utterance, confirmed })
  },
  listControlPlaneHistory(limit = 20) {
    return client.get<any, Result<ControlPlaneOpView[]>>('/agent/control-plane/history', { params: { limit } })
  },

  redactDlpPreview(text: string) {
    return client.post<any, Result<DlpRedactionResult>>('/agent/security/dlp/redact', { text })
  },
  listSecurityAudit(limit = 50) {
    return client.get<any, Result<SecurityAuditView[]>>('/agent/security/audit', { params: { limit } })
  },
  getSecurityPosture() {
    return client.get<any, Result<SecurityPostureCheck[]>>('/agent/security/posture')
  },

  listModelPresets() {
    return client.get<any, Result<LlmProviderPreset[]>>('/agent/models/presets')
  },
  listModelProviders(purpose?: LlmPurpose) {
    return client.get<any, Result<LlmProviderView[]>>('/agent/models/providers', {
      params: purpose ? { purpose } : undefined,
    })
  },
  getActiveModelPool() {
    return client.get<any, Result<ActiveModelPoolView>>('/agent/models/active')
  },
  setActiveModel(body: { providerId: string; model?: string }) {
    return client.put<any, Result<ActiveModelPoolView>>('/agent/models/active', body)
  },
  createModelProvider(body: LlmProviderSave) {
    return client.post<any, Result<LlmProviderView>>('/agent/models/providers', body)
  },
  testDraftModelProvider(body: DraftProviderRequest) {
    return client.post<any, Result<DraftTestResult>>('/agent/models/providers/test-draft', body)
  },
  fetchDraftModels(body: DraftProviderRequest) {
    return client.post<any, Result<LlmModelItem[]>>('/agent/models/providers/fetch-models', body)
  },
  getProviderReferences(id: string) {
    return client.get<any, Result<ProviderReferenceView>>(`/agent/models/providers/${encodeURIComponent(id)}/references`)
  },
  updateModelProvider(id: string, body: LlmProviderSave) {
    return client.put<any, Result<LlmProviderView>>(`/agent/models/providers/${encodeURIComponent(id)}`, body)
  },
  toggleModelProvider(id: string, enabled: boolean) {
    return client.put<any, Result<LlmProviderView>>(`/agent/models/providers/${encodeURIComponent(id)}/enabled`, null, {
      params: { enabled },
    })
  },
  activateModelProvider(id: string, model?: string) {
    return client.put<any, Result<LlmProviderView>>(`/agent/models/providers/${encodeURIComponent(id)}/activate`, null, {
      params: model ? { model } : undefined,
    })
  },
  testModelProvider(id: string, model?: string) {
    return client.post<any, Result<LlmProviderView>>(`/agent/models/providers/${encodeURIComponent(id)}/test`, null, {
      params: model ? { model } : undefined,
    })
  },
  syncProviderModels(id: string) {
    return client.post<any, Result<LlmProviderView>>(`/agent/models/providers/${encodeURIComponent(id)}/sync-models`)
  },
  deleteModelProvider(id: string, clearReferences = false) {
    return client.delete<any, Result<void>>(`/agent/models/providers/${encodeURIComponent(id)}`, {
      params: clearReferences ? { clearReferences: true } : undefined,
    })
  },
  getModelHealth() {
    return client.get<any, Result<LlmHealthEntry[]>>('/agent/models/health')
  },
  resetModelHealth(params?: { providerCode?: string; modelId?: string }) {
    return client.post<any, Result<LlmHealthEntry[]>>('/agent/models/health/reset', null, { params })
  },
  modelChatTest(body: { providerId: string; model?: string; systemPrompt?: string; userPrompt: string }) {
    return client.post<any, Result<LlmCompletionResult>>('/agent/models/chat-test', body)
  },
}

export type LlmProtocol = 'OPENAI_COMPAT' | 'ANTHROPIC' | 'OLLAMA'
export type LlmPurpose = 'CHAT' | 'EMBEDDING'

export interface LlmModelItem {
  id: string
  name: string
  enabled: boolean
  contextWindow?: number
  maxTokens?: number
  reasoning?: boolean
  embedding?: boolean
  vision?: boolean
  toolCall?: boolean
  rerank?: boolean
  inputModalities?: string[]
  apiMode?: string
}

export interface LlmProviderPreset {
  code: string
  name: string
  nameZh: string
  vendorGroup: string
  protocol: LlmProtocol
  purpose: LlmPurpose
  defaultBaseUrl: string
  apiKeyRequired: boolean
  apiKeyPrefix: string
  description: string
  models: LlmModelItem[]
}

export interface LlmProviderSave {
  providerCode: string
  displayName: string
  protocol: LlmProtocol
  purpose: LlmPurpose
  baseUrl: string
  apiKey?: string
  models: LlmModelItem[]
  defaultModel?: string
  note?: string
  priority?: number
  failoverEnabled?: boolean
  streamUsage?: boolean
}

export interface DraftProviderRequest {
  providerId?: string
  protocol: LlmProtocol
  purpose: LlmPurpose
  baseUrl: string
  apiKey?: string
  model?: string
}

export interface DraftTestResult {
  ok: boolean
  model: string
  latencyMs: number
  message: string
  failureKind: string
}

export interface AgentRefItem {
  id: string
  code: string
  name: string
  kind: string
  modelCode: string
}

export interface ProviderReferenceView {
  providerId: string
  providerCode: string
  displayName: string
  isActiveDefault: boolean
  referencingAgents: AgentRefItem[]
}

export interface LlmHealthEntry {
  providerCode: string
  modelId: string
  scope: 'PROVIDER' | 'MODEL' | string
  status: 'HEALTHY' | 'COOLDOWN' | string
  failureKind: string
  consecutiveFailures: number
  lastError: string
  cooldownRemainingSec: number
  lastSuccessEpochMs: number
  lastFailureEpochMs: number
}

export interface LlmProviderView {
  id: string
  providerCode: string
  displayName: string
  protocol: LlmProtocol
  purpose: LlmPurpose
  baseUrl: string
  apiKeySet: boolean
  apiKeyMasked: string
  models: LlmModelItem[]
  defaultModel?: string
  isActive: boolean
  enabled: boolean
  lastTestStatus?: string
  lastTestMessage?: string
  lastTestLatencyMs?: number
  note?: string
  priority?: number
  failoverEnabled?: boolean
  streamUsage?: boolean
  healthStatus?: string
  cooldownRemainingSec?: number
}

export interface ResolvedModelOption {
  ref: string
  providerId: string
  providerCode: string
  providerName: string
  protocol: LlmProtocol
  modelId: string
  modelName: string
  reasoning: boolean
  contextWindow?: number
  maxTokens?: number
  vision?: boolean
  toolCall?: boolean
  rerank?: boolean
  embedding?: boolean
  inputModalities?: string[]
  healthStatus?: string
  cooldownRemainingSec?: number
}

export interface ActiveModelPoolView {
  activeChatProviderId?: string
  activeChatProviderCode?: string
  activeChatProviderName?: string
  activeChatModel?: string
  activeEmbeddingProviderId?: string
  activeEmbeddingProviderCode?: string
  activeEmbeddingProviderName?: string
  activeEmbeddingModel?: string
  configuredCount: number
  enabledCount: number
  chatModels: ResolvedModelOption[]
  embeddingModels: ResolvedModelOption[]
}

export interface LlmCompletionResult {
  providerCode: string
  model: string
  content: string
  promptTokens: number
  completionTokens: number
  totalTokens: number
  latencyMs: number
  live: boolean
}

export type AuditSeverity = 'INFO' | 'WARN' | 'HIGH' | 'CRITICAL'

export interface DlpRedactionResult {
  redactedText: string
  hitCount: number
  matchedRules: string[]
}

export interface SecurityAuditView {
  id: string
  actorId?: string
  eventType: string
  resourceType?: string
  resourceId?: string
  severity: AuditSeverity
  redactedPayload: string
  dlpHits: number
}

export interface SecurityPostureCheck {
  control: string
  enabled: boolean
  detail: string
}

export type ControlOpStatus = 'EXECUTED' | 'PENDING_APPROVAL' | 'REJECTED'

export interface ControlPlaneOpView {
  id: string
  utterance: string
  intentAction: string
  riskLevel: string
  status: ControlOpStatus
  resultSummary: string
}

export type AttachmentStatus = 'READY' | 'QUARANTINED' | 'DELETED'

export interface AgentAttachmentView {
  id: string
  taskId?: string
  originalName: string
  safeName: string
  mimeType: string
  sizeBytes: number
  sha256Hex: string
  storagePath: string
  status: AttachmentStatus
}

export interface UsageCostReport {
  totalTokens: number
  totalCostUsd: number
  tokensByAgent: Record<string, number>
  costByModel: Record<string, number>
  tokensByDate: Record<string, number>
}

export type ImInboundChannel = 'FEISHU' | 'WECOM' | 'DINGTALK' | 'SLACK' | 'TELEGRAM' | 'QQ' | 'WECHAT'
export type ImInboundStatus = 'RECEIVED' | 'ROUTED' | 'IGNORED' | 'FAILED'

export interface ImInboundMessageView {
  id: string
  channel: ImInboundChannel
  externalMsgId: string
  senderName?: string
  rawText: string
  routedAgentCode: string
  status: ImInboundStatus
}

export type PoolStatus = 'RUNNING' | 'PAUSED' | 'DRAINING'
export type HealthStatus = 'HEALTHY' | 'DEGRADED' | 'UNHEALTHY'

export interface ManagedAgentPoolView {
  id: string
  poolCode: string
  agentCode: string
  minReplicas: number
  maxReplicas: number
  currentReplicas: number
  targetQueueDepth: number
  status: PoolStatus
  healthStatus: HealthStatus
}

export type AcpSessionStatus = 'INITIALIZED' | 'ACTIVE' | 'CLOSED'

export interface AcpInboundSessionView {
  id: string
  clientName: string
  clientVersion?: string
  agentCode: string
  linkedTaskId?: string
  protocolVersion: string
  status: AcpSessionStatus
}

export type ThemeMode = 'LIGHT' | 'DARK'

export interface ConsoleThemeView {
  id: string
  themeCode: string
  name: string
  mode: ThemeMode
  tokensJson: string
  active: number
  builtin: number
}

export type PluginStatus = 'INSTALLED' | 'ENABLED' | 'DISABLED'

export interface AgentPluginView {
  id: string
  pluginCode: string
  name: string
  version: string
  author?: string
  description?: string
  entryPoint?: string
  permissionsJson?: string
  status: PluginStatus
  builtin?: number
}

export type DevicePlatform = 'MACOS' | 'LINUX' | 'WINDOWS' | 'HEADLESS'
export type DeviceStatus = 'ONLINE' | 'BUSY' | 'OFFLINE'

export interface RemoteDeviceView {
  id: string
  deviceCode: string
  displayName: string
  platform: DevicePlatform
  resolution: string
  status: DeviceStatus
  leasedByTaskId?: string
  leaseExpiresAt?: string
  lastHeartbeatAt?: string
  lastScreenshotRef?: string
}

export type TerminalSessionStatus = 'OPEN' | 'CLOSED'

export interface TerminalSessionView {
  id: string
  workspaceId?: string
  title: string
  shellKind: string
  status: TerminalSessionStatus
  historyJson: string
}

export interface TerminalCommandAdvice {
  rawCommand: string
  allowed: boolean
  riskLevel: string
  explanation: string
  warnings: string[]
  suggestedFix?: string
}

export type BrowserSessionStatus = 'ACTIVE' | 'RECORDING' | 'STOPPED'
export type BrowserActionType = 'NAVIGATE' | 'CLICK' | 'TYPE' | 'WAIT' | 'ASSERT' | 'SCREENSHOT'

export interface BrowserSessionView {
  id: string
  taskId?: string
  title: string
  startUrl: string
  cdpEndpoint?: string
  status: BrowserSessionStatus
  viewport: string
}

export interface BrowserActionView {
  id: string
  sessionId: string
  seqNo: number
  actionType: BrowserActionType
  selector?: string
  targetUrl?: string
  inputValueMasked?: string
  note?: string
}

export type DistillationStatus = 'CANDIDATE' | 'PROMOTED' | 'DISMISSED'

export interface SkillDistillationView {
  id: string
  sourceTaskId: string
  agentCode: string
  status: DistillationStatus
  proposedSkillCode: string
  proposedTitle: string
  extractedPattern: string
  confidence: number
  promotedSkillId?: string
  promotedMemoryId?: string
}

export type ProjectStatus = 'ACTIVE' | 'ARCHIVED'
export type ProjectMemberType = 'USER' | 'AGENT'
export type ProjectRole = 'OWNER' | 'MAINTAINER' | 'VIEWER'

export interface AgentProjectView {
  id: string
  tenantId: string
  projectCode: string
  name: string
  description?: string
  repoUrl?: string
  defaultBranch: string
  defaultAgentCode: string
  status: ProjectStatus
  ownerId?: string
}

export interface ProjectMemberView {
  id: string
  projectId: string
  memberType: ProjectMemberType
  memberRef: string
  role: ProjectRole
}

export type BridgePeerStatus = 'PENDING' | 'PAIRED' | 'CONNECTED' | 'DISCONNECTED' | 'FAILED'

export interface BridgePeerView {
  id: string
  peerCode: string
  displayName: string
  endpointUrl: string
  status: BridgePeerStatus
  hasToken: boolean
  tokenMasked: string
  remoteAgentsJson: string
  lastProbeAt?: string
  lastError?: string
}

export interface FederatedRouteView {
  federatedId: string
  peerId: string
  peerCode: string
  endpointUrl: string
  peerStatus: BridgePeerStatus
  remoteAgentId: string
}
