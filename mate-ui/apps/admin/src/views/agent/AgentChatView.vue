<template>
  <div class="agent-studio">
    <!-- Left column: scope switcher + experts/teams/projects + searchable sessions -->
    <aside class="studio-left">
      <div class="sl-head">
        <span class="sl-brand">对话与协作</span>
        <el-button type="primary" size="small" @click="startNewSession">
          <Plus :size="14" /> 新会话
        </el-button>
      </div>

      <div class="sl-scope-tabs">
        <button
          v-for="tab in SCOPE_TABS"
          :key="tab.key"
          type="button"
          class="sl-scope-tab"
          :class="{ active: navScope === tab.key }"
          @click="navScope = tab.key"
        >
          {{ tab.label }}
        </button>
      </div>

      <div class="sl-section">
        <template v-if="navScope === 'PROJECT'">
          <div class="sl-label">协作项目</div>
          <div class="sl-profile-list">
            <button
              v-for="proj in projects"
              :key="proj.id"
              type="button"
              class="sl-profile"
              :class="{ active: activeProjectCode === proj.projectCode }"
              @click="selectProject(proj)"
            >
              <span class="sl-avatar proj">
                <FolderGit2 :size="14" />
              </span>
              <span class="sl-pname">{{ proj.name }}</span>
              <span class="sl-team-badge proj">{{ proj.defaultBranch }}</span>
            </button>
            <div v-if="!projects.length" class="sl-empty">暂无项目空间</div>
          </div>
        </template>
        <template v-else>
          <div class="sl-label">{{ navScope === 'EXPERT' ? '独立专家' : navScope === 'TEAM' ? '专家团队' : '专家与团队' }}</div>
          <div class="sl-profile-list">
            <button
              v-for="p in filteredProfiles"
              :key="p.id"
              type="button"
              class="sl-profile"
              :class="{ active: selectedProfile?.code === p.code }"
              @click="selectProfile(p)"
            >
              <span class="sl-avatar" :class="{ team: p.kind === 'TEAM' }">
                <Users v-if="p.kind === 'TEAM'" :size="14" />
                <Bot v-else :size="14" />
              </span>
              <span class="sl-pname">{{ p.name }}</span>
              <span v-if="p.kind === 'TEAM'" class="sl-team-badge">团队</span>
            </button>
          </div>
        </template>
      </div>

      <div class="sl-section grow">
        <div class="sl-label">最近会话 ({{ filteredTasks.length }})</div>
        <el-input
          v-model="taskQuery"
          size="small"
          clearable
          placeholder="搜索会话..."
          class="sl-search"
        />
        <div class="sl-sessions">
          <div
            v-for="t in filteredTasks"
            :key="t.id"
            class="sl-session"
            :class="{ active: activeTask?.task.id === t.id }"
            @click="openTask(t.id)"
          >
            <div class="ss-top">
              <span class="ss-title" :title="t.title">{{ t.title }}</span>
              <span v-if="t.status === 'WAITING_APPROVAL'" class="ss-dot warn" title="等待审批" />
              <span v-else-if="t.status === 'SUCCEEDED'" class="ss-dot ok" title="已完成，可继续追问" />
              <div class="ss-actions" @click.stop>
                <button type="button" class="ss-act-btn" title="重命名" @click="handleRenameTask(t)">
                  <Pencil :size="11" />
                </button>
                <button type="button" class="ss-act-btn danger" title="删除会话" @click="handleDeleteTask(t)">
                  <Trash2 :size="11" />
                </button>
              </div>
            </div>
            <div class="ss-meta">{{ t.agentCode }} · {{ modeBadge(t.mode) }} · {{ t.status }}</div>
          </div>
          <div v-if="!filteredTasks.length" class="sl-empty">暂无匹配会话</div>
        </div>
      </div>
    </aside>

    <!-- Center column: header + chat stream + engineering composer -->
    <section class="studio-center">
      <header class="sc-header">
        <div class="sc-head-left">
          <span class="sc-title">{{ activeTask ? activeTask.task.title : (selectedProfile?.name || '选择专家或团队') }}</span>
          <span v-if="activeTask" class="sc-status">{{ activeTask.task.status }}</span>
          <span v-if="selectedProfile?.kind === 'TEAM'" class="sc-team-tag">
            团队主持 · 并行协作
          </span>
          <span v-if="activeProject" class="sc-proj-tag">
            <FolderGit2 :size="11" /> {{ activeProject.name }}
          </span>
        </div>

        <div class="sc-head-right">
          <el-select
            v-model="overrideModelCode"
            size="small"
            clearable
            placeholder="默认模型"
            class="model-switcher"
          >
            <template #prefix>
              <img
                v-if="hasActiveLlm && activeProviderCode"
                :src="getProviderLogo(activeProviderCode)"
                class="llm-logo"
                alt=""
              />
              <Cpu v-else :size="12" class="llm-fallback-icon" />
            </template>
            <el-option
              v-for="opt in modelPool?.chatModels || []"
              :key="opt.ref"
              :label="`${opt.providerName} · ${opt.modelName}`"
              :value="opt.ref"
            >
              <span class="opt-row">
                <img :src="getProviderLogo(opt.providerCode)" class="opt-logo" alt="" />
                <span>{{ opt.providerName }} · {{ opt.modelName }}</span>
                <span v-if="opt.reasoning" class="opt-tag">推理</span>
              </span>
            </el-option>
            <template #footer>
              <button type="button" class="model-manage-link" @click="router.push('/agent/models')">
                管理模型供应商 →
              </button>
            </template>
          </el-select>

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

      <div ref="scrollRef" class="sc-stream">
        <div v-if="!activeTask" class="sc-welcome">
          <div class="welcome-head">
            <span class="welcome-avatar" :class="{ team: selectedProfile?.kind === 'TEAM' }">
              <Users v-if="selectedProfile?.kind === 'TEAM'" :size="24" />
              <Bot v-else :size="24" />
            </span>
            <div>
              <h2>{{ selectedProfile?.name || 'MateCloud 对话与协作' }}</h2>
              <p>{{ selectedProfile?.description || '支持真实多轮大模型对话、知识库 RAG、分层记忆、技能包、连接器、附件与多专家并行协作。' }}</p>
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

            <PlanReadyCard
              v-else-if="s.kind === 'PLAN'"
              :markdown="s.contentSummary || ''"
              :waiting="activeTask.task.status === 'WAITING_APPROVAL' && pendingApprovals.length === 0"
              :busy="busy"
              @approve="handleApprovePlan"
              @revise="draft = '请补充约束条件后再执行：'"
            />

            <div v-else-if="s.kind === 'MESSAGE'" class="msg-bubble">
              <div class="msg-speaker">
                <span>{{ msgRoleClass(s) === 'is-user' ? (s.speakerName && s.speakerName !== selectedProfile?.name ? s.speakerName : '我') : (s.speakerName || s.speakerAgentId || 'Assistant') }}</span>
              </div>
              <div class="msg-text markdown-body" v-html="renderMarkdown(displayContent(s))" />
              <div v-if="msgRoleClass(s) === 'is-assistant'" class="msg-foot">
                <div class="mf-meta">
                  <template v-if="stepMeta(s).model">
                    <img
                      v-if="stepMeta(s).providerCode"
                      :src="getProviderLogo(stepMeta(s).providerCode)"
                      class="mf-logo"
                      alt=""
                    />
                    <span class="mf-chip">{{ stepMeta(s).model }}</span>
                  </template>
                  <span v-if="stepMeta(s).live === false" class="mf-chip warn">未直连</span>
                  <span v-if="s.latencyMs">{{ s.latencyMs }}ms</span>
                  <span v-if="stepMeta(s).totalTokens">{{ stepMeta(s).totalTokens }} tok</span>
                </div>
                <div class="mf-actions">
                  <button type="button" class="mf-btn" title="复制" @click="copyText(s.contentSummary || '')">
                    <Copy :size="12" /> 复制
                  </button>
                  <button type="button" class="mf-btn" title="重新生成" @click="handleRegenerate">
                    <RotateCcw :size="12" /> 重试
                  </button>
                  <button type="button" class="mf-btn" title="存入长期记忆" @click="saveAsMemory(s.contentSummary || '')">
                    <BookmarkPlus :size="12" /> 记忆
                  </button>
                </div>
              </div>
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

      <!-- Engineering Composer with real context wiring -->
      <footer class="sc-composer">
        <div v-if="queuedMessages.length" class="queued-bar">
          已排队 {{ queuedMessages.length }} 条消息，将在当前步骤完成后自动发送
        </div>

        <!-- Mounted Context Chips -->
        <div v-if="hasMountedChips" class="context-chips">
          <span v-if="activeProject" class="ctx-chip proj">
            <FolderGit2 :size="11" /> {{ activeProject.name }}
            <button type="button" class="ctx-x" @click="activeProjectCode = ''">×</button>
          </span>
          <span v-if="enableKnowledge" class="ctx-chip rag">
            <BookOpen :size="11" /> 知识库 RAG{{ knowledgeCategory ? ` · ${knowledgeCategory}` : '' }}
            <button type="button" class="ctx-x" @click="enableKnowledge = false">×</button>
          </span>
          <span v-if="enableMemory" class="ctx-chip mem">
            <Brain :size="11" /> 记忆召回 ({{ expertMemories.length }})
            <button type="button" class="ctx-x" @click="enableMemory = false">×</button>
          </span>
          <span v-if="enableTools" class="ctx-chip tool">
            <Wrench :size="11" /> 工具增强
            <button type="button" class="ctx-x" @click="enableTools = false">×</button>
          </span>
          <span v-for="code in selectedSkillCodes" :key="code" class="ctx-chip skill">
            <Sparkles :size="11" /> {{ code }}
            <button type="button" class="ctx-x" @click="removeSkill(code)">×</button>
          </span>
          <span v-for="cid in selectedConnectorIds" :key="cid" class="ctx-chip conn">
            <Plug :size="11" /> {{ connectorName(cid) }}
            <button type="button" class="ctx-x" @click="removeConnector(cid)">×</button>
          </span>
          <span v-for="(att, idx) in pendingAttachments" :key="att.id || att.name" class="ctx-chip file">
            <Paperclip :size="11" /> {{ att.name }}
            <button type="button" class="ctx-x" @click="removeAttachment(idx)">×</button>
          </span>
        </div>

        <!-- Quick slash & @mention bar -->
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
          placeholder="输入消息开始真实多轮对话；支持 /plan、/remember、/ops、/status、@成员 与「灰度」审批演练…"
          @keydown.enter.exact.prevent="handleSend"
        />

        <input
          ref="fileInputRef"
          type="file"
          class="hidden-file"
          accept=".txt,.md,.json,.yml,.yaml,.xml,.java,.ts,.tsx,.js,.vue,.sql,.log,.csv,.py,.sh"
          @change="handleFileSelected"
        />

        <div class="composer-bar">
          <div class="cb-left">
            <el-select v-model="mode" size="small" style="width: 108px">
              <el-option label="智能对话" value="CHAT" />
              <el-option label="规划模式" value="PLAN" />
              <el-option label="自动执行" value="AUTO" />
            </el-select>

            <el-select v-model="hitlPolicy" size="small" style="width: 112px">
              <el-option label="先计划后审" value="PLAN_FIRST" />
              <el-option label="严格审批" value="STRICT" />
              <el-option label="低风险自动" value="AUTO" />
            </el-select>

            <!-- Knowledge RAG Popover -->
            <el-popover placement="top-start" :width="260" trigger="click">
              <template #reference>
                <button type="button" class="tool-btn" :class="{ active: enableKnowledge }" title="挂载知识库 RAG">
                  <BookOpen :size="13" /> 知识库
                </button>
              </template>
              <div class="pop-body">
                <div class="pop-row">
                  <span>启用知识库 RAG</span>
                  <el-switch v-model="enableKnowledge" size="small" />
                </div>
                <el-select v-model="knowledgeCategory" clearable size="small" placeholder="全部分类" style="width: 100%; margin-top: 8px">
                  <el-option v-for="cat in knowledgeCategories" :key="cat" :label="cat" :value="cat" />
                </el-select>
                <div class="pop-hint">当前共 {{ knowledgeDocs.length }} 篇可见文档</div>
              </div>
            </el-popover>

            <!-- Skills Popover -->
            <el-popover placement="top-start" :width="260" trigger="click">
              <template #reference>
                <button type="button" class="tool-btn" :class="{ active: selectedSkillCodes.length > 0 }" title="挂载技能包">
                  <Sparkles :size="13" /> 技能<span v-if="selectedSkillCodes.length"> ({{ selectedSkillCodes.length }})</span>
                </button>
              </template>
              <div class="pop-body">
                <div class="pop-title">选择本轮挂载技能</div>
                <el-checkbox-group v-model="selectedSkillCodes" class="pop-checks">
                  <el-checkbox v-for="s in skills" :key="s.code" :value="s.code">
                    {{ s.name }}
                  </el-checkbox>
                </el-checkbox-group>
                <div v-if="!skills.length" class="pop-hint">暂无可用技能包</div>
              </div>
            </el-popover>

            <!-- Connectors Popover -->
            <el-popover placement="top-start" :width="260" trigger="click">
              <template #reference>
                <button type="button" class="tool-btn" :class="{ active: selectedConnectorIds.length > 0 }" title="挂载连接器">
                  <Plug :size="13" /> 连接器<span v-if="selectedConnectorIds.length"> ({{ selectedConnectorIds.length }})</span>
                </button>
              </template>
              <div class="pop-body">
                <div class="pop-title">选择本轮启用连接器</div>
                <el-checkbox-group v-model="selectedConnectorIds" class="pop-checks">
                  <el-checkbox v-for="c in connectors" :key="c.id" :value="c.id">
                    {{ c.name }} ({{ c.kind }})
                  </el-checkbox>
                </el-checkbox-group>
                <div v-if="!connectors.length" class="pop-hint">暂无已接入连接器</div>
              </div>
            </el-popover>

            <button
              type="button"
              class="tool-btn"
              :class="{ active: enableMemory }"
              title="切换分层记忆召回"
              @click="enableMemory = !enableMemory"
            >
              <Brain :size="13" /> 记忆<span v-if="expertMemories.length"> ({{ expertMemories.length }})</span>
            </button>

            <button
              type="button"
              class="tool-btn"
              :class="{ active: enableTools }"
              title="本轮自动调用 L0 运维只读工具采集证据"
              @click="enableTools = !enableTools"
            >
              <Wrench :size="13" /> 工具
            </button>

            <button
              type="button"
              class="tool-btn"
              title="上传文本/代码附件（SHA-256 校验注册）"
              @click="fileInputRef?.click()"
            >
              <Paperclip :size="13" /> 附件
            </button>
          </div>

          <div class="cb-right">
            <ContextWindowRing
              :used="activeTask?.task.tokensUsed || 0"
              :budget="activeTask?.task.tokenBudget || 128000"
            />
            <el-button type="primary" size="small" :loading="busy" @click="handleSend">
              <Send :size="14" /> 发送
            </el-button>
          </div>
        </div>
      </footer>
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
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  BookmarkPlus,
  BookOpen,
  Bot,
  Brain,
  Copy,
  Cpu,
  FolderGit2,
  PanelRight,
  Paperclip,
  Pencil,
  Plug,
  Plus,
  RotateCcw,
  Send,
  Sparkles,
  Trash2,
  Users,
  Wrench,
} from 'lucide-vue-next'
import { MateMessage, MateMessageBox, renderMarkdown } from '@matecloud/ui'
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
import HitlApprovalCard from './components/HitlApprovalCard.vue'
import PlanReadyCard from './components/PlanReadyCard.vue'
import AskQuestionCard from './components/AskQuestionCard.vue'
import AssistantProcessSummary from './components/AssistantProcessSummary.vue'
import ContextWindowRing from './components/ContextWindowRing.vue'
import AgentDockPanel, { type DockTabKey } from './components/AgentDockPanel.vue'
import TeamDelegationStrip from './components/TeamDelegationStrip.vue'
import ThinkingBubble from './components/ThinkingBubble.vue'
import KnowledgeCitationsStrip from './components/KnowledgeCitationsStrip.vue'

defineOptions({ name: 'AgentChatView' })

type NavScope = 'ALL' | 'EXPERT' | 'TEAM' | 'PROJECT'
interface PendingAttachment {
  id: string
  name: string
  snippet: string
}
interface StepMeta {
  providerCode?: string
  model?: string
  promptTokens?: number
  completionTokens?: number
  totalTokens?: number
  live?: boolean
}

const SCOPE_TABS: Array<{ key: NavScope; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'EXPERT', label: '专家' },
  { key: 'TEAM', label: '团队' },
  { key: 'PROJECT', label: '项目' },
]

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
  { token: '/plan', insert: '/plan ' },
  { token: '/status', insert: '巡检当前平台健康状态与错误日志' },
  { token: '/gray', insert: '评估 mate-system 10% 灰度切流并等待审批' },
  { token: '/remember', insert: '/remember ' },
  { token: '/ops', insert: '/ops 查看所有专家' },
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
const connectors = ref<ConnectorInstanceView[]>([])
const expertMemories = ref<AgentMemoryView[]>([])

const selectedProfile = ref<AgentProfileView | null>(null)
const activeProjectCode = ref('')
const overrideModelCode = ref('')
const activeTask = ref<AgentTaskDetailView | null>(null)
const inspectedStep = ref<AgentStepView | null>(null)
const dockOpen = ref(false)
const dockTab = ref<DockTabKey>('artifact')
const busy = ref(false)
const draft = ref('')
const mode = ref<TaskMode>('CHAT')
const hitlPolicy = ref<HitlPolicy>('PLAN_FIRST')
const queuedMessages = ref<string[]>([])
const scrollRef = ref<HTMLElement | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)

// Real context wiring states
const enableKnowledge = ref(false)
const knowledgeCategory = ref('')
const enableMemory = ref(true)
const enableTools = ref(false)
const selectedSkillCodes = ref<string[]>([])
const selectedConnectorIds = ref<string[]>([])
const pendingAttachments = ref<PendingAttachment[]>([])

const filteredProfiles = computed(() => {
  if (navScope.value === 'EXPERT') return profiles.value.filter((p) => p.kind === 'EXPERT')
  if (navScope.value === 'TEAM') return profiles.value.filter((p) => p.kind === 'TEAM')
  return profiles.value
})

const filteredTasks = computed(() => {
  const q = taskQuery.value.trim().toLowerCase()
  if (!q) return tasks.value
  return tasks.value.filter(
    (t) =>
      (t.title || '').toLowerCase().includes(q)
      || (t.agentCode || '').toLowerCase().includes(q)
      || (t.goal || '').toLowerCase().includes(q),
  )
})

const activeProject = computed(() =>
  projects.value.find((p) => p.projectCode === activeProjectCode.value) || null,
)

const knowledgeCategories = computed(() => {
  const set = new Set<string>()
  for (const d of knowledgeDocs.value) {
    if (d.category) set.add(d.category)
  }
  return Array.from(set)
})

const toolSteps = computed(() =>
  (activeTask.value?.steps || []).filter(
    (s) => (s.kind === 'TOOL_RESULT' || s.kind === 'TOOL_CALL') && s.toolName !== 'knowledge_rag',
  ),
)

const timelineSteps = computed(() =>
  (activeTask.value?.steps || []).filter(
    (s) =>
      s.kind === 'PLAN'
      || s.kind === 'MESSAGE'
      || s.kind === 'THOUGHT'
      || (s.kind === 'TOOL_RESULT' && s.toolName === 'knowledge_rag'),
  ),
)

const pendingApprovals = computed(() =>
  (activeTask.value?.approvals || []).filter((a) => a.status === 'PENDING'),
)

const teamMembers = computed(() =>
  selectedProfile.value?.kind === 'TEAM' ? selectedProfile.value.memberCodes : [],
)

const hasActiveLlm = computed(() =>
  Boolean(overrideModelCode.value || selectedProfile.value?.modelCode || modelPool.value?.activeChatModel),
)

const activeProviderCode = computed(() => {
  const refCode = overrideModelCode.value || selectedProfile.value?.modelCode || ''
  if (refCode.includes('/')) {
    return refCode.slice(0, refCode.indexOf('/'))
  }
  return modelPool.value?.activeChatProviderCode || ''
})

const mentionTargets = computed(() => {
  if (teamMembers.value.length) return teamMembers.value
  return profiles.value.filter((p) => p.kind === 'EXPERT').slice(0, 4).map((p) => p.code)
})

const hasMountedChips = computed(() =>
  Boolean(
    activeProject.value
    || enableKnowledge.value
    || enableMemory.value
    || enableTools.value
    || selectedSkillCodes.value.length
    || selectedConnectorIds.value.length
    || pendingAttachments.value.length,
  ),
)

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

function modeBadge(m: TaskMode) {
  if (m === 'CHAT') return '对话'
  if (m === 'PLAN') return '规划'
  return '自动'
}

function isClosedWithoutFollowUp(status: TaskStatus) {
  return status === 'FAILED' || status === 'CANCELLED' || status === 'ROLLED_BACK'
}

function insertToken(token: string) {
  const prefix = draft.value && !draft.value.endsWith(' ') ? ' ' : ''
  draft.value = `${draft.value}${prefix}${token}`
}

function connectorName(id: string) {
  const found = connectors.value.find((c) => c.id === id)
  return found ? found.name : id
}

function removeSkill(code: string) {
  selectedSkillCodes.value = selectedSkillCodes.value.filter((c) => c !== code)
}

function removeConnector(id: string) {
  selectedConnectorIds.value = selectedConnectorIds.value.filter((c) => c !== id)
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
  await loadMemoriesForProfile(selectedProfile.value.code)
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
  if (!file) return
  if (file.size > 2 * 1024 * 1024) {
    MateMessage.warning('单文件暂限制 2MB 以内')
    return
  }
  const buf = await file.arrayBuffer()
  const hash = await sha256Hex(buf)
  const res = await agentApi.registerAttachment({
    taskId: activeTask.value?.task.id,
    originalName: file.name,
    mimeType: file.type || 'text/plain',
    sizeBytes: file.size,
    sha256Hex: hash,
  })
  let snippet = ''
  try {
    const text = new TextDecoder('utf-8', { fatal: false }).decode(buf)
    snippet = text.slice(0, 12000)
  } catch {
    snippet = ''
  }
  pendingAttachments.value.push({
    id: res.data.id,
    name: file.name,
    snippet,
  })
  MateMessage.success(`已挂载附件：${file.name}`)
}

async function loadMemoriesForProfile(agentCode?: string) {
  if (!agentCode) {
    expertMemories.value = []
    return
  }
  try {
    const res = await agentApi.listMemories({ agentCode })
    expertMemories.value = res.data || []
  } catch {
    expertMemories.value = []
  }
}

function selectProfile(p: AgentProfileView) {
  selectedProfile.value = p
  void loadMemoriesForProfile(p.code)
}

function selectProject(proj: AgentProjectView) {
  activeProjectCode.value = proj.projectCode
  const matched = profiles.value.find((p) => p.code === proj.defaultAgentCode)
  if (matched) {
    selectProfile(matched)
  }
  MateMessage.success(`已切换项目上下文：${proj.name}`)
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
      if (isClosedWithoutFollowUp(res.data.task.status) || res.data.task.status === 'SUCCEEDED') {
        stopStream()
      }
      await nextTick()
      if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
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
  await nextTick()
  if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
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
    const listRes = await agentApi.listTasks({ limit: 50 })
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

async function handleRegenerate() {
  if (!activeTask.value || busy.value) return
  busy.value = true
  try {
    const res = await agentApi.regenerateTask(activeTask.value.task.id, buildContextOptions())
    activeTask.value = res.data
    await nextTick()
    if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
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
  if (opt.includes('执行')) {
    void handleApprovePlan()
  } else {
    draft.value = '补充 traceId：'
  }
}

watch(() => route.query.taskId, (id) => {
  if (typeof id === 'string' && id) void openTask(id)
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
  width: 262px;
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
.sl-scope-tabs {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 2px;
  padding: 6px 10px 0;
}
.sl-scope-tab {
  border: none;
  background: transparent;
  border-radius: 6px;
  padding: 4px 2px;
  font-size: 11.5px;
  color: var(--mc-text-muted, #64748b);
  cursor: pointer;
}
.sl-scope-tab:hover { background: rgb(15 23 42 / 0.05); }
.sl-scope-tab.active {
  background: var(--mc-surface, #fff);
  color: #1d4ed8;
  font-weight: 600;
  box-shadow: 0 1px 2px rgb(15 23 42 / 0.06);
}
.sl-section { padding: 9px 10px; display: flex; flex-direction: column; gap: 6px; }
.sl-section.grow { flex: 1; min-height: 0; overflow-y: auto; border-top: 1px solid var(--mc-divider-subtle, #e2e8f0); }
.sl-label { font-size: 11px; font-weight: 600; color: var(--mc-text-muted, #64748b); padding: 0 4px; }
.sl-search { margin-bottom: 2px; }
.sl-empty { font-size: 11.5px; color: var(--mc-text-muted, #94a3b8); padding: 8px 6px; text-align: center; }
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
.sl-avatar.proj { background: rgb(16 185 129 / 0.12); color: #059669; }
.sl-pname { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.sl-team-badge { font-size: 10px; padding: 1px 5px; border-radius: 999px; background: rgb(124 58 237 / 0.12); color: #6d28d9; }
.sl-team-badge.proj { background: rgb(16 185 129 / 0.12); color: #047857; font-family: ui-monospace, monospace; }

.sl-session {
  border-radius: 8px; padding: 7px 8px; cursor: pointer; text-align: left; position: relative;
}
.sl-session:hover { background: rgb(15 23 42 / 0.05); }
.sl-session.active { background: var(--mc-surface, #fff); box-shadow: 0 1px 4px rgb(15 23 42 / 0.08); }
.ss-top { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.ss-title { flex: 1; min-width: 0; font-size: 12.5px; color: var(--mc-text-primary, #0f172a); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ss-meta { font-size: 10.5px; color: var(--mc-text-muted, #94a3b8); margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ss-dot { width: 7px; height: 7px; border-radius: 50%; flex-shrink: 0; }
.ss-dot.warn { background: #f59e0b; }
.ss-dot.ok { background: #10b981; }
.ss-actions { display: none; align-items: center; gap: 2px; }
.sl-session:hover .ss-actions { display: inline-flex; }
.ss-act-btn {
  border: none; background: transparent; padding: 2px; border-radius: 4px; cursor: pointer;
  color: var(--mc-text-muted, #64748b); display: inline-flex;
}
.ss-act-btn:hover { background: rgb(15 23 42 / 0.08); color: #1d4ed8; }
.ss-act-btn.danger:hover { color: #dc2626; }

.studio-center { flex: 1; min-width: 0; display: flex; flex-direction: column; min-height: 0; }
.sc-header {
  height: 46px; padding: 0 16px; display: flex; align-items: center; justify-content: space-between; gap: 10px;
  border-bottom: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.sc-head-left, .sc-head-right { display: flex; align-items: center; gap: 8px; min-width: 0; }
.sc-title { font-size: 14px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; max-width: 240px; }
.sc-status { font-size: 10.5px; padding: 1px 7px; border-radius: 999px; background: rgb(59 130 246 / 0.1); color: #1d4ed8; font-weight: 600; }
.sc-team-tag { font-size: 10.5px; padding: 1px 7px; border-radius: 999px; background: rgb(124 58 237 / 0.1); color: #6d28d9; }
.sc-proj-tag {
  display: inline-flex; align-items: center; gap: 4px; font-size: 10.5px;
  padding: 1px 7px; border-radius: 999px; background: rgb(16 185 129 / 0.1); color: #047857;
}
.model-switcher { width: 196px; }
.llm-logo { width: 14px; height: 14px; object-fit: contain; border-radius: 3px; }
.llm-fallback-icon { color: #f59e0b; }
.opt-row { display: inline-flex; align-items: center; gap: 7px; width: 100%; }
.opt-logo { width: 15px; height: 15px; object-fit: contain; border-radius: 3px; flex-shrink: 0; }
.opt-tag {
  margin-left: auto; font-size: 10px; padding: 0 5px; border-radius: 999px;
  background: rgb(124 58 237 / 0.1); color: #6d28d9;
}
.model-manage-link {
  width: 100%; border: none; background: transparent; padding: 4px 8px;
  text-align: left; font-size: 12px; color: #2563eb; cursor: pointer;
}
.ws-head-pill {
  border: 1px solid var(--mc-border, #cbd5e1); background: var(--mc-surface-muted, #f8fafc);
  color: var(--mc-text-secondary, #475569); border-radius: 999px; padding: 3px 9px;
  font-size: 11px; font-family: ui-monospace, monospace; cursor: pointer; max-width: 165px;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.ws-head-pill:hover { border-color: #2563eb; color: #2563eb; }
.ws-head-pill.handoff { background: #fef3c7; border-color: #f59e0b; color: #92400e; }

.sc-stream { flex: 1; overflow-y: auto; padding: 16px 20px; display: flex; flex-direction: column; gap: 10px; }
.sc-welcome { margin: auto; max-width: 680px; width: 100%; padding: 24px 12px; }
.welcome-head { display: flex; align-items: center; gap: 14px; margin-bottom: 18px; }
.welcome-avatar {
  width: 48px; height: 48px; border-radius: 12px; flex-shrink: 0;
  display: inline-flex; align-items: center; justify-content: center;
  background: rgb(37 99 235 / 0.1); color: #2563eb;
}
.welcome-avatar.team { background: rgb(124 58 237 / 0.1); color: #7c3aed; }
.welcome-head h2 { margin: 0 0 4px; font-size: 19px; color: var(--mc-text-primary, #0f172a); }
.welcome-head p { margin: 0; font-size: 13px; color: var(--mc-text-secondary, #475569); line-height: 1.5; }
.welcome-cards { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.welcome-card {
  text-align: left; padding: 13px 14px; border-radius: 10px; cursor: pointer;
  border: 1px solid var(--mc-divider-subtle, #e2e8f0); background: var(--mc-surface-muted, #f8fafc);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}
.welcome-card:hover { border-color: #2563eb; box-shadow: 0 4px 12px rgb(37 99 235 / 0.08); }
.wc-title { font-size: 13px; font-weight: 600; color: var(--mc-text-primary, #0f172a); margin-bottom: 4px; }
.wc-desc { font-size: 12px; color: var(--mc-text-secondary, #64748b); line-height: 1.45; }

.msg-row { display: flex; flex-direction: column; gap: 4px; }
.msg-bubble {
  border-radius: 10px; padding: 10px 14px; background: var(--mc-surface-muted, #f8fafc);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.msg-row.is-user .msg-bubble { background: rgb(239 246 255 / 0.85); border-color: #bfdbfe; align-self: flex-end; max-width: 82%; }
.msg-speaker { font-size: 11px; font-weight: 600; color: var(--mc-text-muted, #64748b); margin-bottom: 4px; }
.msg-text { font-size: 13px; line-height: 1.62; }
.msg-foot {
  margin-top: 8px; padding-top: 6px; border-top: 1px dashed var(--mc-divider-subtle, #e2e8f0);
  display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap;
}
.mf-meta, .mf-actions { display: flex; align-items: center; gap: 6px; font-size: 11px; color: var(--mc-text-muted, #64748b); }
.mf-logo { width: 13px; height: 13px; object-fit: contain; border-radius: 3px; }
.mf-chip {
  font-family: ui-monospace, monospace; font-size: 10.5px; padding: 1px 6px;
  border-radius: 999px; background: var(--mc-surface, #fff); border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.mf-chip.warn { background: #fffbeb; border-color: #fcd34d; color: #b45309; }
.mf-btn {
  display: inline-flex; align-items: center; gap: 3px;
  border: none; background: transparent; color: var(--mc-text-muted, #64748b);
  cursor: pointer; font-size: 11px; padding: 2px 5px; border-radius: 5px;
}
.mf-btn:hover { background: rgb(15 23 42 / 0.06); color: #1d4ed8; }

.sc-composer { border-top: 1px solid var(--mc-divider-subtle, #e2e8f0); padding: 8px 16px 12px; background: var(--mc-surface, #fff); }
.queued-bar { font-size: 11.5px; color: #b45309; background: #fffbeb; padding: 4px 10px; border-radius: 6px; margin-bottom: 6px; }
.context-chips { display: flex; flex-wrap: wrap; gap: 5px; margin-bottom: 6px; }
.ctx-chip {
  display: inline-flex; align-items: center; gap: 4px;
  border-radius: 999px; padding: 2px 8px; font-size: 11px; font-weight: 500;
  background: var(--mc-surface-muted, #f1f5f9); color: var(--mc-text-secondary, #475569);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.ctx-chip.rag { background: rgb(16 185 129 / 0.08); border-color: rgb(16 185 129 / 0.25); color: #047857; }
.ctx-chip.mem { background: rgb(124 58 237 / 0.08); border-color: rgb(124 58 237 / 0.22); color: #6d28d9; }
.ctx-chip.proj { background: rgb(59 130 246 / 0.08); border-color: rgb(59 130 246 / 0.22); color: #1d4ed8; }
.ctx-chip.file { background: #fffbeb; border-color: #fde68a; color: #92400e; }
.ctx-x { border: none; background: transparent; cursor: pointer; font-size: 13px; line-height: 1; padding: 0 2px; color: inherit; opacity: 0.7; }
.ctx-x:hover { opacity: 1; }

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
.hidden-file { display: none; }
.composer-bar { margin-top: 8px; display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
.cb-left, .cb-right { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.tool-btn {
  display: inline-flex; align-items: center; gap: 4px;
  border: 1px solid var(--mc-divider-subtle, #e2e8f0); background: var(--mc-surface-muted, #f8fafc);
  color: var(--mc-text-secondary, #475569); border-radius: 7px; padding: 4px 8px;
  font-size: 11.5px; cursor: pointer; line-height: 1.2;
}
.tool-btn:hover { border-color: #2563eb; color: #2563eb; }
.tool-btn.active { border-color: #2563eb; background: rgb(37 99 235 / 0.08); color: #1d4ed8; font-weight: 500; }
.pop-body { display: flex; flex-direction: column; gap: 6px; }
.pop-row { display: flex; align-items: center; justify-content: space-between; font-size: 12.5px; }
.pop-title { font-size: 12px; font-weight: 600; color: var(--mc-text-primary, #0f172a); }
.pop-checks { display: flex; flex-direction: column; gap: 4px; max-height: 200px; overflow-y: auto; }
.pop-hint { font-size: 11px; color: var(--mc-text-muted, #94a3b8); }
</style>
