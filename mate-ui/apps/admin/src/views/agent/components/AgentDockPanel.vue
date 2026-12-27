<template>
  <aside class="dock-panel">
    <header class="dock-header">
      <div class="dock-title-wrap">
        <PanelRight :size="15" />
        <span class="dock-title">工作区 Dock</span>
      </div>
      <button type="button" class="dock-close" @click="emit('close')">
        <X :size="15" />
      </button>
    </header>

    <div class="dock-tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        type="button"
        class="dock-tab"
        :class="{ active: activeTab === tab.key }"
        @click="switchTab(tab.key)"
      >
        {{ tab.label }}
      </button>
    </div>

    <!-- Artifact tab -->
    <div v-if="activeTab === 'artifact'" class="dock-body">
      <div v-if="!step" class="dock-empty">
        点击对话流中工具步骤的「在右侧 Dock 打开」，在此查看被旁路剥离的完整 Artifact 或参数明细。
      </div>
      <template v-else>
        <div class="dock-meta">
          <span>步骤 #{{ step.stepNo }}</span>
          <span v-if="step.riskLevel" class="dm-pill">{{ step.riskLevel }}</span>
          <span>{{ step.latencyMs }}ms</span>
          <span>{{ step.tokenCost }} tok</span>
        </div>
        <section v-if="step.inputJson" class="dock-sec">
          <div class="dock-sec-title">调用参数</div>
          <pre class="dock-pre">{{ pretty(step.inputJson) }}</pre>
        </section>
        <section class="dock-sec">
          <div class="dock-sec-title">
            {{ step.artifactJson ? '完整 Artifact（未占用 LLM 上下文）' : '返回摘要' }}
          </div>
          <pre class="dock-pre tall">{{ pretty(step.artifactJson || step.contentSummary || '') }}</pre>
        </section>
      </template>
    </div>

    <!-- Files & Git Diff tab -->
    <div v-else-if="activeTab === 'files'" class="dock-body">
      <div v-if="!taskId" class="dock-empty">请先创建或选择一个任务以挂载隔离 Git Worktree。</div>
      <div v-else-if="!localWorkspace" class="dock-empty">
        <p style="margin: 0 0 12px">当前任务尚未初始化隔离 Git Worktree 工作区。</p>
        <el-button type="primary" size="small" :loading="wsLoading" @click="handleProvision">
          初始化隔离工作区
        </el-button>
      </div>
      <template v-else>
        <div class="ws-bar">
          <span class="ws-branch">{{ localWorkspace.branchName }}</span>
          <span class="ws-status" :class="localWorkspace.status.toLowerCase()">
            {{ localWorkspace.status }}
          </span>
          <el-button size="small" link :loading="wsLoading" @click="refreshFilesAndDiff">刷新</el-button>
        </div>

        <section class="dock-sec">
          <div class="dock-sec-title">
            <span>工作区文件</span>
            <span v-if="currentDir" class="dir-crumb">
              /{{ currentDir }}
              <button type="button" class="link-btn" @click="loadFiles('')">返回根目录</button>
            </span>
          </div>
          <div class="file-list">
            <button
              v-for="f in files"
              :key="f.path"
              type="button"
              class="file-row"
              :class="{ active: selectedFilePath === f.path }"
              @click="f.directory ? loadFiles(f.path) : openFile(f.path)"
            >
              <span class="f-kind">{{ f.directory ? '[DIR]' : '[FILE]' }}</span>
              <span class="f-name">{{ f.path }}</span>
              <span v-if="f.gitStatus" class="f-git">{{ f.gitStatus }}</span>
            </button>
            <div v-if="!files.length" class="muted-hint">目录为空</div>
          </div>
        </section>

        <section v-if="selectedFilePath" class="dock-sec">
          <div class="dock-sec-title">{{ selectedFilePath }}</div>
          <pre class="dock-pre">{{ selectedFileContent }}</pre>
        </section>

        <section class="dock-sec">
          <div class="dock-sec-title">
            Git Diff
            <span v-if="diffResult" class="diff-stat">
              {{ diffResult.filesChanged }} 文件 · +{{ diffResult.insertions }} / -{{ diffResult.deletions }}
            </span>
          </div>
          <div v-if="diffLines.length" class="diff-box">
            <div
              v-for="(line, idx) in diffLines"
              :key="idx"
              class="diff-line"
              :class="diffLineClass(line)"
            >{{ line }}</div>
          </div>
          <div v-else class="muted-hint">工作区暂无未提交变更</div>
        </section>
      </template>
    </div>

    <!-- Sandbox Terminal tab -->
    <div v-else-if="activeTab === 'terminal'" class="dock-body">
      <div v-if="!taskId" class="dock-empty">请先创建或选择一个任务以使用沙箱终端。</div>
      <template v-else>
        <div class="preset-row">
          <button
            v-for="cmd in TERM_PRESETS"
            :key="cmd"
            type="button"
            class="preset-chip"
            @click="runPreset(cmd)"
          >
            {{ cmd }}
          </button>
        </div>
        <div class="term-input-row">
          <el-input
            v-model="termCmd"
            size="small"
            placeholder="仅允许白名单命令（git status / ls / mvn test…）"
            @keydown.enter.exact.prevent="handleExec"
          />
          <el-button type="primary" size="small" :loading="termBusy" @click="handleExec">执行</el-button>
        </div>
        <div class="term-logs">
          <div v-if="!termHistory.length" class="muted-hint">
            沙箱通过 ProcessBuilder 参数数组执行，严禁 Shell 元字符与危险二进制。
          </div>
          <div v-for="(entry, idx) in termHistory" :key="idx" class="term-entry">
            <div class="term-entry-head">
              <span class="term-cmd">$ {{ entry.command }}</span>
              <span class="term-meta" :class="entry.exitCode === 0 ? 'ok' : 'err'">
                exit {{ entry.exitCode }} · {{ entry.durationMs }}ms
              </span>
            </div>
            <pre class="dock-pre">{{ entry.stdout || entry.stderr || '(no output)' }}</pre>
          </div>
        </div>
      </template>
    </div>

    <!-- Human Handoff & Browser Preview tab -->
    <div v-else-if="activeTab === 'handoff'" class="dock-body">
      <div v-if="!taskId" class="dock-empty">请先创建或选择一个任务以管理人工接管。</div>
      <template v-else>
        <div class="handoff-card">
          <div class="hc-top">
            <span class="hc-label">当前控制权</span>
            <span class="hc-badge" :class="(localWorkspace?.handoffStatus || 'AGENT_CONTROL').toLowerCase()">
              {{ handoffLabel }}
            </span>
          </div>
          <div v-if="localWorkspace?.handoffNote" class="hc-note">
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
          placeholder="可选预览地址（仅限相对路径 / 或 localhost）"
        />

        <div class="handoff-actions">
          <el-button
            type="warning"
            size="small"
            :loading="handoffBusy"
            @click="handleTakeover"
          >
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

        <section v-if="safePreviewUrl" class="dock-sec">
          <div class="dock-sec-title">本地预览（沙箱 iframe）</div>
          <iframe
            :src="safePreviewUrl"
            class="preview-frame"
            sandbox="allow-scripts allow-forms"
            title="Sandbox Preview"
          />
        </section>
        <div v-else-if="previewInput.trim()" class="muted-hint warn">
          仅允许相对路径（以 / 开头且非 //）或 http(s)://localhost / 127.0.0.1 地址。
        </div>
      </template>
    </div>

    <!-- Context & Trajectory tab -->
    <div v-else class="dock-body">
      <div v-if="!allSteps.length" class="dock-empty">
        暂无步骤轨迹。发送消息后可在此查看知识库引用、记忆召回与每步耗时/Token 消耗。
      </div>
      <template v-else>
        <section v-if="skillSteps.length" class="dock-sec">
          <div class="dock-sec-title">已挂载技能</div>
          <div v-for="sk in skillSteps" :key="sk.id" class="ctx-item">
            <div class="ctx-title">{{ sk.contentSummary }}</div>
            <pre v-if="sk.artifactJson" class="dock-pre">{{ pretty(sk.artifactJson) }}</pre>
          </div>
        </section>

        <section v-if="knowledgeSteps.length" class="dock-sec">
          <div class="dock-sec-title">知识库引用（RAG）</div>
          <div v-for="ks in knowledgeSteps" :key="ks.id" class="ctx-item">
            <div class="ctx-title">{{ ks.contentSummary }}</div>
            <pre v-if="ks.artifactJson" class="dock-pre">{{ pretty(ks.artifactJson) }}</pre>
          </div>
        </section>

        <section v-if="memorySteps.length" class="dock-sec">
          <div class="dock-sec-title">记忆召回</div>
          <div v-for="ms in memorySteps" :key="ms.id" class="ctx-item">
            <div class="ctx-title">{{ ms.contentSummary }}</div>
            <pre v-if="ms.artifactJson" class="dock-pre">{{ pretty(ms.artifactJson) }}</pre>
          </div>
        </section>

        <section class="dock-sec">
          <div class="dock-sec-title">
            <span>执行轨迹（{{ allSteps.length }} 步）</span>
            <span class="diff-stat">{{ totalTokens }} tok · {{ totalLatency }}ms</span>
          </div>
          <div class="traj-list">
            <div v-for="st in allSteps" :key="st.id" class="traj-row">
              <span class="traj-no">#{{ st.stepNo }}</span>
              <span class="traj-kind">{{ st.kind }}</span>
              <span class="traj-name">{{ st.toolName || st.speakerName || '-' }}</span>
              <span class="traj-meta">{{ st.latencyMs }}ms · {{ st.tokenCost }}tok</span>
            </div>
          </div>
        </section>
      </template>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { PanelRight, X } from 'lucide-vue-next'
import { MateMessage } from '@matecloud/ui'
import {
  agentApi,
  type AgentStepView,
  type AgentWorkspaceView,
  type SandboxCommandResult,
  type WorkspaceDiffResult,
  type WorkspaceFileEntry,
} from '@matecloud/core'

export type DockTabKey = 'artifact' | 'files' | 'terminal' | 'handoff' | 'context'

const TABS: Array<{ key: DockTabKey; label: string }> = [
  { key: 'artifact', label: '产物' },
  { key: 'files', label: '文件 & Diff' },
  { key: 'terminal', label: '终端' },
  { key: 'handoff', label: '接管' },
  { key: 'context', label: '上下文' },
]

const TERM_PRESETS = ['git status', 'git diff --stat', 'ls']

const props = defineProps<{
  taskId: string | null
  step: AgentStepView | null
  workspace: AgentWorkspaceView | null
  steps?: AgentStepView[]
  initialTab?: DockTabKey
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'workspace-updated', ws: AgentWorkspaceView): void
}>()

const activeTab = ref<DockTabKey>(props.initialTab || 'artifact')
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
const allSteps = computed(() => props.steps || [])
const knowledgeSteps = computed(() => allSteps.value.filter((s) => s.toolName === 'knowledge_rag'))
const memorySteps = computed(() => allSteps.value.filter((s) => s.toolName === 'memory_recall'))
const skillSteps = computed(() => allSteps.value.filter((s) => s.toolName === 'skill_inject'))
const totalTokens = computed(() => allSteps.value.reduce((sum, s) => sum + (s.tokenCost || 0), 0))
const totalLatency = computed(() => allSteps.value.reduce((sum, s) => sum + (s.latencyMs || 0), 0))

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

function switchTab(tab: DockTabKey) {
  activeTab.value = tab
  if (tab === 'files' && localWorkspace.value && props.taskId) {
    void refreshFilesAndDiff()
  }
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

watch(() => props.initialTab, (tab) => {
  if (tab) switchTab(tab)
})

watch(() => props.workspace, (ws, prev) => {
  localWorkspace.value = ws
  if (ws?.previewUrl && !previewInput.value) {
    previewInput.value = ws.previewUrl
  }
  if (activeTab.value === 'files' && ws && ws.id !== prev?.id && props.taskId) {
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
  if (activeTab.value === 'files' && localWorkspace.value && props.taskId) {
    void refreshFilesAndDiff()
  }
})
</script>

<style scoped>
.dock-panel {
  width: 420px;
  max-width: 44vw;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--mc-divider-subtle, #e2e8f0);
  background: var(--mc-bg-elevated, #fff);
  min-height: 0;
}
.dock-header {
  height: 46px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.dock-title-wrap { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 600; }
.dock-close {
  border: none; background: transparent; cursor: pointer;
  color: var(--mc-text-muted, #64748b); display: inline-flex; padding: 4px; border-radius: 6px;
}
.dock-close:hover { background: var(--mc-bg-soft, #f1f5f9); }
.dock-tabs {
  display: flex;
  gap: 2px;
  padding: 6px 10px 0;
  border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.dock-tab {
  border: none; background: transparent; cursor: pointer;
  padding: 6px 10px 8px; font-size: 12.5px; color: var(--mc-text-muted, #64748b);
  border-bottom: 2px solid transparent; margin-bottom: -1px;
}
.dock-tab.active { color: #1d4ed8; font-weight: 600; border-bottom-color: #2563eb; }
.dock-empty { padding: 20px 6px; font-size: 12.5px; color: var(--mc-text-muted, #64748b); line-height: 1.6; }
.dock-body { flex: 1; overflow-y: auto; padding: 12px 14px; display: flex; flex-direction: column; gap: 10px; }
.dock-meta { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--mc-text-muted, #64748b); }
.dm-pill {
  padding: 1px 6px; border-radius: 999px; background: rgb(59 130 246 / 0.12);
  color: #1d4ed8; font-weight: 600; font-size: 11px;
}
.dock-sec-title {
  display: flex; align-items: center; justify-content: space-between; gap: 6px;
  font-size: 12px; font-weight: 600; color: var(--mc-text-secondary, #475569); margin-bottom: 6px;
}
.dock-pre {
  margin: 0; padding: 9px 10px; border-radius: 8px; background: #0f172a; color: #e2e8f0;
  font-size: 11.5px; line-height: 1.5; overflow: auto; max-height: 220px;
}
.dock-pre.tall { max-height: 500px; }

.ws-bar {
  display: flex; align-items: center; gap: 6px;
  padding: 6px 9px; border-radius: 8px; background: var(--mc-bg-soft, #f8fafc);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.ws-branch { font-family: ui-monospace, monospace; font-size: 11.5px; font-weight: 600; flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ws-status { font-size: 10.5px; padding: 1px 6px; border-radius: 999px; background: #e2e8f0; color: #334155; }
.ws-status.ready { background: #dcfce7; color: #166534; }
.ws-status.dirty { background: #fef3c7; color: #92400e; }

.file-list { display: flex; flex-direction: column; gap: 2px; max-height: 180px; overflow-y: auto; }
.file-row {
  display: flex; align-items: center; gap: 6px; border: none; background: transparent;
  padding: 4px 6px; border-radius: 6px; cursor: pointer; text-align: left; font-size: 12px;
}
.file-row:hover { background: var(--mc-bg-soft, #f1f5f9); }
.file-row.active { background: rgb(37 99 235 / 0.1); color: #1d4ed8; }
.f-kind { font-family: ui-monospace, monospace; font-size: 10px; color: var(--mc-text-muted, #64748b); }
.f-name { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-family: ui-monospace, monospace; }
.f-git { font-size: 10px; font-weight: 700; color: #b45309; }
.dir-crumb { font-weight: 400; font-size: 11px; color: var(--mc-text-muted, #64748b); }
.link-btn { border: none; background: transparent; color: #2563eb; cursor: pointer; font-size: 11px; padding: 0 2px; }

.diff-stat { font-size: 11px; font-weight: 500; color: var(--mc-text-muted, #64748b); }
.diff-box {
  background: #0f172a; color: #cbd5e1; border-radius: 8px; padding: 8px 0;
  font-family: ui-monospace, monospace; font-size: 11px; max-height: 260px; overflow: auto;
}
.diff-line { padding: 0 10px; white-space: pre; line-height: 1.45; }
.diff-line.add { background: rgb(16 185 129 / 0.16); color: #6ee7b7; }
.diff-line.del { background: rgb(239 68 68 / 0.16); color: #fca5a5; }
.diff-line.hunk { color: #93c5fd; }

.preset-row { display: flex; flex-wrap: wrap; gap: 6px; }
.preset-chip {
  border: 1px solid var(--mc-border, #cbd5e1); background: var(--mc-bg-soft, #f8fafc);
  border-radius: 999px; padding: 2px 9px; font-size: 11px; font-family: ui-monospace, monospace; cursor: pointer;
}
.preset-chip:hover { border-color: #2563eb; color: #2563eb; }
.term-input-row { display: flex; gap: 6px; }
.term-logs { display: flex; flex-direction: column; gap: 8px; }
.term-entry-head { display: flex; justify-content: space-between; font-size: 11px; margin-bottom: 3px; }
.term-cmd { font-family: ui-monospace, monospace; font-weight: 600; }
.term-meta.ok { color: #059669; }
.term-meta.err { color: #dc2626; }

.handoff-card {
  padding: 10px 12px; border-radius: 8px; background: var(--mc-bg-soft, #f8fafc);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.hc-top { display: flex; align-items: center; justify-content: space-between; }
.hc-label { font-size: 12px; font-weight: 600; }
.hc-badge { font-size: 11px; padding: 2px 8px; border-radius: 999px; background: #dbeafe; color: #1e40af; font-weight: 600; }
.hc-badge.user_control { background: #fef3c7; color: #92400e; }
.hc-badge.resumed { background: #dcfce7; color: #166534; }
.hc-note { margin-top: 6px; font-size: 11.5px; color: var(--mc-text-secondary, #475569); }
.handoff-actions { display: flex; gap: 8px; }
.preview-frame {
  width: 100%; height: 280px; border: 1px solid var(--mc-divider-subtle, #e2e8f0);
  border-radius: 8px; background: #fff;
}
.muted-hint { font-size: 11.5px; color: var(--mc-text-muted, #94a3b8); }
.muted-hint.warn { color: #b45309; }
.ctx-item { display: flex; flex-direction: column; gap: 4px; margin-bottom: 6px; }
.ctx-title { font-size: 12px; color: var(--mc-text-primary, #0f172a); font-weight: 500; }
.traj-list { display: flex; flex-direction: column; gap: 4px; }
.traj-row {
  display: flex; align-items: center; gap: 6px; padding: 5px 8px;
  border-radius: 7px; background: var(--mc-bg-soft, #f8fafc);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0); font-size: 11px;
}
.traj-no { font-family: ui-monospace, monospace; color: var(--mc-text-muted, #64748b); width: 24px; }
.traj-kind {
  font-family: ui-monospace, monospace; font-size: 10px; padding: 1px 5px;
  border-radius: 4px; background: rgb(59 130 246 / 0.1); color: #1d4ed8;
}
.traj-name { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.traj-meta { font-family: ui-monospace, monospace; color: var(--mc-text-muted, #64748b); font-size: 10.5px; }
</style>
