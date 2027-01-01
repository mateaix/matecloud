<template>
  <!-- Artifact pane -->
  <div v-if="kind === 'artifact'" class="dc-body">
    <div v-if="!step" class="dc-empty">
      点击对话流中任意步骤的「右侧查看」，或从执行轨迹中点击节点，在此查看完整 Artifact 与参数明细。
    </div>
    <template v-else>
      <div class="dc-meta">
        <span>步骤 #{{ step.stepNo }}</span>
        <span v-if="step.riskLevel" class="dc-pill">{{ step.riskLevel }}</span>
        <span>{{ step.latencyMs }}ms</span>
        <span>{{ step.tokenCost }} tok</span>
      </div>
      <section v-if="step.inputJson" class="dc-sec">
        <div class="dc-sec-title">调用参数</div>
        <pre class="dc-pre">{{ pretty(step.inputJson) }}</pre>
      </section>
      <section class="dc-sec">
        <div class="dc-sec-title">
          {{ step.artifactJson ? '完整 Artifact（未占用 LLM 上下文）' : '返回摘要' }}
        </div>
        <pre class="dc-pre tall">{{ pretty(step.artifactJson || step.contentSummary || '') }}</pre>
      </section>
    </template>
  </div>

  <!-- Files & Git Diff pane -->
  <div v-else-if="kind === 'files'" class="dc-body">
    <div v-if="!taskId" class="dc-empty">请先创建或选择一个会话以挂载隔离 Git Worktree。</div>
    <div v-else-if="!localWorkspace" class="dc-empty">
      <p style="margin: 0 0 12px">当前会话尚未初始化隔离 Git Worktree 工作区。</p>
      <el-button type="primary" size="small" :loading="wsLoading" @click="handleProvision">
        初始化隔离工作区
      </el-button>
    </div>
    <template v-else>
      <div class="dc-ws-bar">
        <span class="dc-ws-branch">{{ localWorkspace.branchName }}</span>
        <span class="dc-ws-status" :class="localWorkspace.status.toLowerCase()">
          {{ localWorkspace.status }}
        </span>
        <el-button size="small" link :loading="wsLoading" @click="refreshFilesAndDiff">刷新</el-button>
      </div>

      <section class="dc-sec">
        <div class="dc-sec-title">
          <span>工作区文件</span>
          <span v-if="currentDir" class="dc-crumb">
            /{{ currentDir }}
            <button type="button" class="dc-link-btn" @click="loadFiles('')">返回根目录</button>
          </span>
        </div>
        <div class="dc-file-list">
          <button
            v-for="f in files"
            :key="f.path"
            type="button"
            class="dc-file-row"
            :class="{ active: selectedFilePath === f.path }"
            @click="f.directory ? loadFiles(f.path) : openFile(f.path)"
          >
            <span class="dc-f-kind">{{ f.directory ? '[DIR]' : '[FILE]' }}</span>
            <span class="dc-f-name">{{ f.path }}</span>
            <span v-if="f.gitStatus" class="dc-f-git">{{ f.gitStatus }}</span>
          </button>
          <div v-if="!files.length" class="dc-hint">目录为空</div>
        </div>
      </section>

      <section v-if="selectedFilePath" class="dc-sec">
        <div class="dc-sec-title">{{ selectedFilePath }}</div>
        <pre class="dc-pre">{{ selectedFileContent }}</pre>
      </section>

      <section class="dc-sec">
        <div class="dc-sec-title">
          <span>Git Diff</span>
          <span v-if="diffResult" class="dc-diff-stat">
            {{ diffResult.filesChanged }} 文件 · +{{ diffResult.insertions }} / -{{ diffResult.deletions }}
          </span>
        </div>
        <div v-if="diffLines.length" class="dc-diff-box">
          <div
            v-for="(line, idx) in diffLines"
            :key="idx"
            class="dc-diff-line"
            :class="diffLineClass(line)"
          >{{ line }}</div>
        </div>
        <div v-else class="dc-hint">工作区暂无未提交变更</div>
      </section>
    </template>
  </div>

  <!-- Sandbox Terminal pane -->
  <div v-else-if="kind === 'terminal'" class="dc-body">
    <div v-if="!taskId" class="dc-empty">请先创建或选择一个会话以使用沙箱终端。</div>
    <template v-else>
      <div class="dc-presets">
        <button
          v-for="cmd in TERM_PRESETS"
          :key="cmd"
          type="button"
          class="dc-preset"
          @click="runPreset(cmd)"
        >
          {{ cmd }}
        </button>
      </div>
      <div class="dc-term-row">
        <el-input
          v-model="termCmd"
          size="small"
          placeholder="仅允许白名单命令（git status / ls / mvn test…）"
          @keydown.enter.exact.prevent="handleExec"
        />
        <el-button type="primary" size="small" :loading="termBusy" @click="handleExec">执行</el-button>
      </div>
      <div class="dc-term-logs">
        <div v-if="!termHistory.length" class="dc-hint">
          沙箱通过 ProcessBuilder 参数数组执行，严禁 Shell 元字符与危险二进制。
        </div>
        <div v-for="(entry, idx) in termHistory" :key="idx" class="dc-term-entry">
          <div class="dc-term-head">
            <span class="dc-term-cmd">$ {{ entry.command }}</span>
            <span class="dc-term-meta" :class="entry.exitCode === 0 ? 'ok' : 'err'">
              exit {{ entry.exitCode }} · {{ entry.durationMs }}ms
            </span>
          </div>
          <pre class="dc-pre">{{ entry.stdout || entry.stderr || '(no output)' }}</pre>
        </div>
      </div>
    </template>
  </div>

  <!-- Human Handoff pane -->
  <div v-else-if="kind === 'handoff'" class="dc-body">
    <div v-if="!taskId" class="dc-empty">请先创建或选择一个会话以管理人工接管。</div>
    <template v-else>
      <div class="dc-handoff-card">
        <div class="dc-hc-top">
          <span class="dc-hc-label">当前控制权</span>
          <span class="dc-hc-badge" :class="(localWorkspace?.handoffStatus || 'AGENT_CONTROL').toLowerCase()">
            {{ handoffLabel }}
          </span>
        </div>
        <div v-if="localWorkspace?.handoffNote" class="dc-hc-note">
          最近备注：{{ localWorkspace.handoffNote }}
        </div>
      </div>

      <el-input
        v-model="handoffNote"
        type="textarea"
        :rows="2"
        placeholder="记录接管原因或交接给智能体的处理结果…"
      />
      <el-input
        v-model="previewInput"
        size="small"
        placeholder="可选本地预览地址（仅限相对路径 / 或 localhost）"
      />

      <div class="dc-handoff-actions">
        <el-button type="warning" size="small" :loading="handoffBusy" @click="handleTakeover">
          人工接管
        </el-button>
        <el-button
          type="primary"
          size="small"
          :loading="handoffBusy"
          :disabled="!localWorkspace"
          @click="handleResume"
        >
          交回智能体继续
        </el-button>
      </div>

      <section v-if="safePreviewUrl" class="dc-sec">
        <div class="dc-sec-title">本地预览（沙箱 iframe）</div>
        <iframe
          :src="safePreviewUrl"
          class="dc-preview-frame"
          sandbox="allow-scripts allow-forms"
          title="Sandbox Preview"
        />
      </section>
      <div v-else-if="previewInput.trim()" class="dc-hint warn">
        仅允许相对路径（以 / 开头且非 //）或 http(s)://localhost / 127.0.0.1 地址。
      </div>
    </template>
  </div>

  <!-- Trajectory pane -->
  <div v-else class="dc-body">
    <AiTrajectoryTimeline
      :entries="trajectoryEntries"
      :selected-id="step?.id"
      @select="(entry) => emit('select-trajectory', entry)"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { AiTrajectoryTimeline, MateMessage, type AiTrajectoryItem } from '@matecloud/ui'
import {
  agentApi,
  type AgentStepView,
  type AgentWorkspaceView,
  type SandboxCommandResult,
  type WorkspaceDiffResult,
  type WorkspaceFileEntry,
} from '@matecloud/core'

const TERM_PRESETS = ['git status', 'git diff --stat', 'ls']

const props = defineProps<{
  kind: string
  taskId: string | null
  step: AgentStepView | null
  workspace: AgentWorkspaceView | null
  trajectoryEntries: AiTrajectoryItem[]
}>()

const emit = defineEmits<{
  (e: 'workspace-updated', ws: AgentWorkspaceView): void
  (e: 'select-trajectory', entry: AiTrajectoryItem): void
}>()

const localWorkspace = ref<AgentWorkspaceView | null>(props.workspace)
const wsLoading = ref(false)
const currentDir = ref('')
const files = ref<WorkspaceFileEntry[]>([])
const selectedFilePath = ref('')
const selectedFileContent = ref('')
const diffResult = ref<WorkspaceDiffResult | null>(null)

const termCmd = ref('git status')
const termBusy = ref(false)
const termHistory = ref<SandboxCommandResult[]>([])

const handoffNote = ref('')
const previewInput = ref(props.workspace?.previewUrl || '')
const handoffBusy = ref(false)

const diffLines = computed(() =>
  diffResult.value?.unifiedDiff ? diffResult.value.unifiedDiff.split('\n') : [],
)

const handoffLabel = computed(() => {
  const s = localWorkspace.value?.handoffStatus || 'AGENT_CONTROL'
  if (s === 'USER_CONTROL') return '人工接管中'
  if (s === 'RESUMED') return '已交回智能体'
  return '智能体托管'
})

const safePreviewUrl = computed(() => {
  const raw = (previewInput.value || localWorkspace.value?.previewUrl || '').trim()
  if (!raw) return ''
  if (raw.startsWith('/') && !raw.startsWith('//')) return raw
  if (/^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?(\/|$)/.test(raw)) return raw
  return ''
})

function pretty(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

function diffLineClass(line: string) {
  if (line.startsWith('@@')) return 'hunk'
  if (line.startsWith('+') && !line.startsWith('+++')) return 'add'
  if (line.startsWith('-') && !line.startsWith('---')) return 'del'
  return ''
}

async function handleProvision() {
  if (!props.taskId) return
  wsLoading.value = true
  try {
    const res = await agentApi.provisionWorkspace(props.taskId)
    localWorkspace.value = res.data
    emit('workspace-updated', res.data)
    await refreshFilesAndDiff()
    MateMessage.success('隔离工作区已就绪')
  } finally {
    wsLoading.value = false
  }
}

async function loadFiles(dir: string) {
  if (!props.taskId || !localWorkspace.value) return
  const res = await agentApi.listWorkspaceFiles(props.taskId, dir)
  currentDir.value = dir
  files.value = res.data || []
}

async function openFile(path: string) {
  if (!props.taskId) return
  selectedFilePath.value = path
  const res = await agentApi.readWorkspaceFile(props.taskId, path)
  selectedFileContent.value = res.data || ''
}

async function refreshFilesAndDiff() {
  if (!props.taskId || !localWorkspace.value) return
  wsLoading.value = true
  try {
    const [fRes, dRes] = await Promise.all([
      agentApi.listWorkspaceFiles(props.taskId, currentDir.value),
      agentApi.getWorkspaceDiff(props.taskId),
    ])
    files.value = fRes.data || []
    diffResult.value = dRes.data || null
  } finally {
    wsLoading.value = false
  }
}

function runPreset(cmd: string) {
  termCmd.value = cmd
  void handleExec()
}

async function handleExec() {
  if (!props.taskId || !termCmd.value.trim()) return
  termBusy.value = true
  try {
    const res = await agentApi.execWorkspaceCommand(props.taskId, termCmd.value.trim())
    termHistory.value.unshift(res.data)
    if (!localWorkspace.value) {
      const wsRes = await agentApi.getWorkspace(props.taskId)
      if (wsRes.data) {
        localWorkspace.value = wsRes.data
        emit('workspace-updated', wsRes.data)
      }
    }
  } finally {
    termBusy.value = false
  }
}

async function handleTakeover() {
  if (!props.taskId) return
  handoffBusy.value = true
  try {
    const res = await agentApi.takeoverWorkspace(props.taskId, {
      note: handoffNote.value.trim(),
      previewUrl: safePreviewUrl.value || undefined,
    })
    localWorkspace.value = res.data
    emit('workspace-updated', res.data)
    MateMessage.success('已切换为人工接管')
  } finally {
    handoffBusy.value = false
  }
}

async function handleResume() {
  if (!props.taskId) return
  handoffBusy.value = true
  try {
    const res = await agentApi.resumeWorkspace(props.taskId, {
      note: handoffNote.value.trim(),
    })
    localWorkspace.value = res.data
    emit('workspace-updated', res.data)
    handoffNote.value = ''
    MateMessage.success('已交回智能体继续执行')
  } finally {
    handoffBusy.value = false
  }
}

watch(() => props.workspace, (ws, prev) => {
  localWorkspace.value = ws
  if (ws?.previewUrl && !previewInput.value) previewInput.value = ws.previewUrl
  if (props.kind === 'files' && ws && ws.id !== prev?.id && props.taskId) {
    void refreshFilesAndDiff()
  }
})

watch(() => props.taskId, () => {
  selectedFilePath.value = ''
  selectedFileContent.value = ''
  files.value = []
  diffResult.value = null
  termHistory.value = []
  currentDir.value = ''
  if (props.kind === 'files' && localWorkspace.value && props.taskId) {
    void refreshFilesAndDiff()
  }
})

watch(() => props.kind, (k) => {
  if (k === 'files' && localWorkspace.value && props.taskId && !files.value.length) {
    void refreshFilesAndDiff()
  }
}, { immediate: true })
</script>

<style scoped>
.dc-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.dc-empty {
  padding: 20px 6px;
  font-size: 12.5px;
  color: var(--mc-text-muted);
  line-height: 1.6;
}

.dc-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--mc-text-muted);
}

.dc-pill {
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 600;
  font-size: 11px;
}

.dc-sec-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-secondary);
  margin-bottom: 6px;
}

.dc-pre {
  margin: 0;
  padding: 9px 10px;
  border-radius: var(--mc-radius);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-primary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  line-height: 1.5;
  overflow: auto;
  max-height: 220px;
}

.dc-pre.tall {
  max-height: 480px;
}

.dc-ws-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 9px;
  border-radius: var(--mc-radius);
  background: var(--mc-bg-soft);
  border: 1px solid var(--mc-border);
}

.dc-ws-branch {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  font-weight: 600;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--mc-text-primary);
}

.dc-ws-status {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-fill);
  color: var(--mc-text-secondary);
}

.dc-ws-status.ready {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.dc-ws-status.dirty {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.dc-file-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-height: 180px;
  overflow-y: auto;
}

.dc-file-row {
  display: flex;
  align-items: center;
  gap: 6px;
  border: none;
  background: transparent;
  padding: 4px 6px;
  border-radius: var(--mc-radius-sm);
  cursor: pointer;
  text-align: left;
  font-size: 12px;
  color: var(--mc-text-primary);
}

.dc-file-row:hover {
  background: var(--mc-state-hover);
}

.dc-file-row.active {
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}

.dc-f-kind {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10px;
  color: var(--mc-text-muted);
}

.dc-f-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.dc-f-git {
  font-size: 10px;
  font-weight: 700;
  color: var(--mc-warning-strong);
}

.dc-crumb {
  font-weight: 400;
  font-size: 11px;
  color: var(--mc-text-muted);
}

.dc-link-btn {
  border: none;
  background: transparent;
  color: var(--mc-primary);
  cursor: pointer;
  font-size: 11px;
  padding: 0 2px;
}

.dc-diff-stat {
  font-size: 11px;
  font-weight: 500;
  color: var(--mc-text-muted);
}

.dc-diff-box {
  background: var(--mc-bg-soft);
  color: var(--mc-text-primary);
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius);
  padding: 8px 0;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  max-height: 260px;
  overflow: auto;
}

.dc-diff-line {
  padding: 0 10px;
  white-space: pre;
  line-height: 1.45;
}

.dc-diff-line.add {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.dc-diff-line.del {
  background: var(--mc-danger-soft);
  color: var(--mc-danger-strong);
}

.dc-diff-line.hunk {
  color: var(--mc-primary);
}

.dc-presets {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.dc-preset {
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  border-radius: 999px;
  padding: 2px 9px;
  font-size: 11px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  cursor: pointer;
}

.dc-preset:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.dc-term-row {
  display: flex;
  gap: 6px;
}

.dc-term-logs {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.dc-term-head {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  margin-bottom: 3px;
}

.dc-term-cmd {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.dc-term-meta.ok {
  color: var(--mc-success-strong);
}

.dc-term-meta.err {
  color: var(--mc-danger-strong);
}

.dc-handoff-card {
  padding: 10px 12px;
  border-radius: var(--mc-radius);
  background: var(--mc-bg-soft);
  border: 1px solid var(--mc-border);
}

.dc-hc-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.dc-hc-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.dc-hc-badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 600;
}

.dc-hc-badge.user_control {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.dc-hc-badge.resumed {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.dc-hc-note {
  margin-top: 6px;
  font-size: 11.5px;
  color: var(--mc-text-secondary);
}

.dc-handoff-actions {
  display: flex;
  gap: 8px;
}

.dc-preview-frame {
  width: 100%;
  height: 280px;
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius);
  background: var(--mc-bg-elevated);
}

.dc-hint {
  font-size: 11.5px;
  color: var(--mc-text-muted);
}

.dc-hint.warn {
  color: var(--mc-warning-strong);
}
</style>
