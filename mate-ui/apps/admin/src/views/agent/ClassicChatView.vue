<template>
  <AiChatShell
    v-model:sidebar-width="ws.sidebarWidth.value"
    :dock-open="ws.dock.isOpen.value"
    :dock-orientation="ws.dock.orientation.value"
  >
    <template #brand>
      <span>{{ ws.brandConfig.title }}</span>
    </template>

    <template #sidebar>
      <div class="cw-sidebar">
        <div class="cw-side-head">
          <strong class="cw-brand">{{ ws.brandConfig.title }}</strong>
          <el-button type="primary" size="small" @click="ws.startNewSession()">
            <Plus :size="14" /> 新会话
          </el-button>
        </div>

        <AiScopeTabs
          :model-value="ws.navScope.value"
          :tabs="ws.scopeTabOptions.value"
          @update:model-value="(val) => (ws.navScope.value = val as any)"
        />

        <div class="cw-side-sec">
          <template v-if="ws.navScope.value === 'PROJECT'">
            <div class="cw-side-label">协作项目</div>
            <div class="cw-profiles">
              <button
                v-for="proj in ws.projects.value"
                :key="proj.id"
                type="button"
                class="cw-profile"
                :class="{ active: ws.activeProjectCode.value === proj.projectCode }"
                @click="ws.selectProject(proj)"
              >
                <span class="cw-avatar is-proj"><FolderGit2 :size="13" /></span>
                <span class="cw-pname">{{ proj.name }}</span>
              </button>
              <div v-if="!ws.projects.value.length" class="cw-empty-hint">暂无项目空间</div>
            </div>
          </template>
          <template v-else>
            <div class="cw-side-label">
              {{ ws.navScope.value === 'EXPERT' ? '独立专家' : ws.navScope.value === 'TEAM' ? '专家团队' : '专家与团队' }}
            </div>
            <div class="cw-profiles">
              <button
                v-for="p in ws.filteredProfiles.value"
                :key="p.id"
                type="button"
                class="cw-profile"
                :class="{ active: ws.selectedProfile.value?.code === p.code }"
                @click="ws.selectProfile(p)"
              >
                <span class="cw-avatar" :class="{ 'is-team': p.kind === 'TEAM' }">
                  <Users v-if="p.kind === 'TEAM'" :size="13" />
                  <Bot v-else :size="13" />
                </span>
                <span class="cw-pname">{{ p.name }}</span>
                <span v-if="p.kind === 'TEAM'" class="cw-badge">团队</span>
              </button>
            </div>
          </template>
        </div>

        <div class="cw-side-sec is-grow">
          <div class="cw-side-label">会话历史</div>
          <AiSessionGroupList
            v-model:query="ws.taskQuery.value"
            :items="ws.sessionListItems.value"
            :active-id="ws.activeTask.value?.task.id"
            @select="(item) => void ws.openTask(item.id)"
            @pin="(item) => ws.togglePinTask(item.id)"
            @rename="(item) => void ws.handleRenameTask(item)"
            @fork="(item) => void ws.handleForkTask(item.id)"
            @export="(item) => void ws.handleExportTask(item.id, item.title)"
            @delete="(item) => void ws.handleDeleteTask(item)"
          />
        </div>
      </div>
    </template>

    <template #header>
      <AiChatHeader
        :title="ws.activeTask.value ? ws.activeTask.value.task.title : (ws.selectedProfile.value?.name || '选择专家或团队')"
        :status="ws.activeTask.value?.task.status"
        :status-tone="headerStatusTone"
        :editable="Boolean(ws.activeTask.value)"
        :dock-open="ws.dock.isOpen.value"
        @rename="renameActiveTask"
        @toggle-dock="ws.dock.toggleDock('trajectory')"
      >
        <template #badges>
          <span v-if="ws.selectedProfile.value?.kind === 'TEAM'" class="cw-tag">团队</span>
          <span v-if="ws.activeProject.value" class="cw-tag is-proj">
            <FolderGit2 :size="11" /> {{ ws.activeProject.value.name }}
          </span>
        </template>

        <template #actions>
          <AiModelPicker
            v-model="ws.overrideModelCode.value"
            :options="ws.modelPool.value?.chatModels || []"
            :resolve-logo="getProviderLogo"
            size="small"
            clearable
            show-manage-link
            placeholder="默认模型"
            class="cw-model-picker"
            @manage="router.push('/agent/models')"
          />

          <button
            type="button"
            class="cw-head-pill"
            title="切换至项目工作区模式"
            @click="ws.setWorkspaceMode('project')"
          >
            <FolderGit2 :size="13" />
            <span>项目</span>
          </button>

          <button
            type="button"
            class="cw-head-icon"
            title="全局检索 (⌘K)"
            aria-label="全局检索"
            @click="void ws.openSearchModal()"
          >
            <Search :size="15" />
          </button>

          <el-dropdown trigger="click" @command="onHeaderCommand">
            <button
              type="button"
              class="cw-head-icon"
              title="更多操作"
              aria-label="更多会话操作"
            >
              <MoreHorizontal :size="16" />
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="skills">
                  <Sparkles :size="13" style="margin-right: 6px" /> 技能管理
                </el-dropdown-item>
                <el-dropdown-item command="memories">
                  <Brain :size="13" style="margin-right: 6px" /> 记忆库
                </el-dropdown-item>
                <el-dropdown-item v-if="ws.activeTask.value" command="share" divided>
                  <Share2 :size="13" style="margin-right: 6px" /> 生成只读分享
                </el-dropdown-item>
                <el-dropdown-item v-if="ws.activeTask.value" command="export">
                  <Download :size="13" style="margin-right: 6px" /> 导出 Markdown
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </AiChatHeader>
    </template>

    <!-- Centered reading column matching composer max-width -->
    <div ref="streamElRef" class="cw-stream" @scroll="() => ws.scroll.onScroll()">
      <div v-if="!ws.activeTask.value" class="cw-welcome">
        <div class="cw-welcome-head">
          <span class="cw-welcome-avatar" :class="{ 'is-team': ws.selectedProfile.value?.kind === 'TEAM' }">
            <Users v-if="ws.selectedProfile.value?.kind === 'TEAM'" :size="24" />
            <Bot v-else :size="24" />
          </span>
          <div>
            <h2>{{ ws.selectedProfile.value?.name || ws.brandConfig.welcomeTitle }}</h2>
            <p>{{ ws.selectedProfile.value?.description || ws.brandConfig.welcomeSubtitle }}</p>
          </div>
        </div>

        <div class="cw-cards">
          <button
            v-for="card in ws.brandConfig.welcomeCards"
            :key="card.title"
            type="button"
            class="cw-card"
            @click="void ws.launchWelcomeCard(card)"
          >
            <div class="cw-card-title">{{ card.title }}</div>
            <div class="cw-card-desc">{{ card.desc }}</div>
          </button>
        </div>
      </div>

      <div v-else class="cw-stream-inner">
        <TeamDelegationStrip
          v-if="ws.activeTask.value.delegations?.length"
          :delegations="ws.activeTask.value.delegations"
        />

        <AiTurnView
          v-for="(item, idx) in ws.renderTurns.value"
          :key="item.turn.id"
          :turn="item.data"
          :streaming="ws.busy.value && idx === ws.renderTurns.value.length - 1"
          :streaming-thought="idx === ws.renderTurns.value.length - 1 ? ws.stream.streamingThought.value : ''"
          :streaming-content="idx === ws.renderTurns.value.length - 1 ? ws.stream.streamingContent.value : ''"
          :active-tools="idx === ws.renderTurns.value.length - 1 ? ws.stream.activeToolCallList.value : undefined"
          :busy="ws.busy.value"
          :provider-logo="item.data.providerCode ? getProviderLogo(item.data.providerCode) : ''"
          @copy="(txt) => void ws.copyText(txt)"
          @edit-user="(stepId, text) => void ws.handleEditStep(stepId, text)"
          @regenerate="() => void ws.handleRegenerate()"
          @fork="(stepId) => void ws.handleForkAtStep(stepId)"
          @save-memory="(c) => void ws.saveAsMemory(c)"
          @inspect-process="(p) => ws.inspectProcessItem(p)"
          @resume="() => void ws.handleResumeTurn()"
          @retry="() => void ws.handleRegenerate()"
        >
          <template #citations>
            <KnowledgeCitationsStrip
              v-for="cs in item.citationSteps"
              :key="cs.id"
              :step="cs"
              @inspect="ws.inspectStep"
            />
            <AiMemoryStrip
              v-for="ms in item.memorySteps"
              :key="ms.id"
              :hits="ws.parseMemoryHits(ms)"
              :summary="ms.contentSummary"
              @inspect="ws.inspectStep(ms)"
            />
            <PlanReadyCard
              v-for="ps in item.planSteps"
              :key="ps.id"
              :markdown="ps.contentSummary || ''"
              :waiting="ws.activeTask.value?.task.status === 'WAITING_APPROVAL' && ws.pendingApprovals.value.length === 0"
              :busy="ws.busy.value"
              @approve="() => void ws.handleApprovePlan()"
              @revise="ws.composer.draft.value = '请补充约束条件后再执行：'"
            />
          </template>

          <template #approvals>
            <AiHitlApprovalCard
              v-for="gate in item.approvals"
              :key="gate.id"
              :id="gate.id"
              :title="gate.title"
              :tool-name="gate.toolName"
              :risk-level="gate.riskLevel"
              :status="gate.status"
              :summary="gate.summary"
              :payload-json="gate.payloadJson"
              :rollback-plan="gate.rollbackPlan"
              :decided-by="gate.decidedBy"
              :decision-comment="gate.decisionComment"
              :busy="ws.busy.value"
              @approve="(id, c, sw) => void ws.handleApproveGate(id, c, sw)"
              @reject="(id, c) => void ws.handleRejectGate(id, c)"
            />
          </template>

          <template #questions>
            <AiAskQuestionCard
              v-if="
                idx === ws.renderTurns.value.length - 1
                && ws.activeTask.value?.task.status === 'WAITING_APPROVAL'
                && ws.pendingApprovals.value.length === 0
              "
              question="执行前请确认策略："
              :options="['按计划执行 L0 诊断', '补充日志 traceId 后再诊断']"
              allow-custom
              @answer="(ans) => ws.onQuickAnswer(ans)"
            />
          </template>
        </AiTurnView>

        <!-- Only show first-byte waiting indicator; stop button lives solely in composer -->
        <AiGeneratingIndicator
          v-if="isWaitingFirstByte"
          :stage="ws.selectedProfile.value?.kind === 'TEAM' ? '团队协同推理中…' : '等待模型首包响应…'"
          :model-label="ws.overrideModelCode.value || ws.modelPool.value?.activeChatModel || ''"
          :cancellable="false"
        />
      </div>
    </div>

    <button
      v-if="ws.scroll.showScrollBottom.value"
      type="button"
      class="cw-scroll-btn"
      @click="() => void ws.scroll.scrollToBottom(true)"
    >
      <ArrowDown :size="13" />
      <span>{{ ws.scroll.hasUnreadBelow.value ? '有新消息 · 回到底部' : '回到底部' }}</span>
    </button>

    <template #composer>
      <AgentComposerPane :ws="ws" />
    </template>

    <template #dock>
      <AiDockWorkspace
        :tabs="ws.dock.tabs.value"
        :active-tab-id="ws.dock.activeTabId.value"
        :orientation="ws.dock.orientation.value"
        :width-px="ws.dock.widthPx.value"
        :height-px="ws.dock.heightPx.value"
        :maximized="ws.dock.maximized.value"
        :add-tab-options="DOCK_ADD_OPTIONS"
        @select-tab="(id) => ws.dock.selectTab(id)"
        @close-tab="(id) => ws.dock.closeTab(id)"
        @add-tab="(kind) => ws.dock.openKind(kind as any)"
        @update:orientation="(o) => ws.dock.setOrientation(o)"
        @commit-size="(axis, px) => ws.dock.commitSize(axis, px)"
        @toggle-maximize="ws.dock.toggleMaximize()"
        @close="ws.dock.closeDock()"
      >
        <template #pane="{ tab }">
          <AgentDockContent
            :kind="tab.kind"
            :task-id="ws.activeTask.value?.task.id || null"
            :step="ws.inspectedStep.value"
            :workspace="ws.activeTask.value?.workspace || null"
            :trajectory-entries="ws.trajectoryEntries.value"
            @workspace-updated="ws.onWorkspaceUpdated"
            @select-trajectory="ws.inspectTrajectoryEntry"
          />
        </template>
      </AiDockWorkspace>
    </template>
  </AiChatShell>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowDown,
  Bot,
  Brain,
  Download,
  FolderGit2,
  MoreHorizontal,
  Plus,
  Search,
  Share2,
  Sparkles,
  Users,
} from 'lucide-vue-next'
import {
  AiAskQuestionCard,
  AiChatHeader,
  AiChatShell,
  AiDockWorkspace,
  AiGeneratingIndicator,
  AiHitlApprovalCard,
  AiMemoryStrip,
  AiModelPicker,
  AiScopeTabs,
  AiSessionGroupList,
  AiTurnView,
  MateMessage,
} from '@matecloud/ui'
import { agentApi } from '@matecloud/core'
import { getProviderLogo } from '@/utils/providerIcons'
import { DOCK_ADD_OPTIONS, type AgentChatWorkspace } from './composables/useAgentChatWorkspace'
import AgentComposerPane from './components/AgentComposerPane.vue'
import AgentDockContent from './components/AgentDockContent.vue'
import KnowledgeCitationsStrip from './components/KnowledgeCitationsStrip.vue'
import PlanReadyCard from './components/PlanReadyCard.vue'
import TeamDelegationStrip from './components/TeamDelegationStrip.vue'

const props = defineProps<{
  ws: AgentChatWorkspace
}>()

const router = useRouter()
const streamElRef = ref<HTMLElement | null>(null)

const isWaitingFirstByte = computed(
  () =>
    props.ws.busy.value
    && !props.ws.stream.streamingThought.value
    && !props.ws.stream.streamingContent.value
    && props.ws.stream.activeToolCallList.value.length === 0,
)

const headerStatusTone = computed(() => {
  const st = props.ws.activeTask.value?.task.status
  if (st === 'SUCCEEDED') return 'success'
  if (st === 'WAITING_APPROVAL') return 'warning'
  if (st === 'FAILED' || st === 'ROLLED_BACK') return 'danger'
  if (st === 'CANCELLED') return 'neutral'
  return 'primary'
})

async function renameActiveTask(newTitle: string) {
  const t = props.ws.activeTask.value?.task
  if (!t) return
  const updated = await agentApi.renameTask(t.id, newTitle)
  const found = props.ws.tasks.value.find((item) => item.id === t.id)
  if (found) found.title = updated.data.title
  if (props.ws.activeTask.value?.task.id === t.id) {
    props.ws.activeTask.value = {
      ...props.ws.activeTask.value,
      task: { ...props.ws.activeTask.value.task, title: updated.data.title },
    }
  }
  MateMessage.success('会话已重命名')
}

function onHeaderCommand(cmd: string) {
  if (cmd === 'skills') props.ws.skillDrawerOpen.value = true
  else if (cmd === 'memories') props.ws.memoryDrawerOpen.value = true
  else if (cmd === 'share') void props.ws.openShareModal()
  else if (cmd === 'export' && props.ws.activeTask.value) {
    void props.ws.handleExportTask(
      props.ws.activeTask.value.task.id,
      props.ws.activeTask.value.task.title,
    )
  }
}

onMounted(() => {
  props.ws.scroll.scrollElRef.value = streamElRef.value
})
</script>

<style scoped>
.cw-sidebar {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 12px;
  gap: 10px;
  min-height: 0;
}

.cw-side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.cw-brand {
  font-size: 13.5px;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cw-side-sec {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-height: 0;
}

.cw-side-sec.is-grow {
  flex: 1;
  overflow: hidden;
}

.cw-side-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted);
}

.cw-profiles {
  display: flex;
  flex-direction: column;
  gap: 3px;
  max-height: 176px;
  overflow-y: auto;
}

.cw-profile {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 6px 8px;
  border: none;
  background: transparent;
  border-radius: var(--mc-radius);
  cursor: pointer;
  font-size: 12.5px;
  color: var(--mc-text-primary);
  text-align: left;
}

.cw-profile:hover {
  background: var(--mc-state-hover);
}

.cw-profile.active {
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 600;
}

.cw-avatar {
  width: 24px;
  height: 24px;
  border-radius: var(--mc-radius-sm);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  flex-shrink: 0;
}

.cw-avatar.is-proj {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.cw-avatar.is-team {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.cw-pname {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cw-badge {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 999px;
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.cw-empty-hint {
  font-size: 11.5px;
  color: var(--mc-text-muted);
  text-align: center;
  padding: 8px 4px;
}

.cw-tag {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 10.5px;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
  flex-shrink: 0;
}

.cw-tag.is-proj {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.cw-model-picker {
  width: 176px;
}

.cw-head-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 9px;
  border: 1px solid var(--mc-border);
  border-radius: 999px;
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.cw-head-pill:hover {
  border-color: var(--mc-primary-light-3);
  color: var(--mc-primary);
}

.cw-head-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: none;
  border-radius: var(--mc-radius-sm);
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
}

.cw-head-icon:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.cw-stream {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 18px 20px 10px;
  display: flex;
  flex-direction: column;
}

.cw-stream-inner {
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding-bottom: 12px;
}

.cw-scroll-btn {
  position: absolute;
  left: 50%;
  transform: translateX(-50%);
  bottom: 12px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  box-shadow: var(--mc-shadow-md);
  font-size: 11.5px;
  cursor: pointer;
  z-index: 6;
}

.cw-scroll-btn:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.cw-welcome {
  margin: auto;
  max-width: 680px;
  width: 100%;
  padding: 20px 10px;
}

.cw-welcome-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 18px;
}

.cw-welcome-avatar {
  width: 48px;
  height: 48px;
  border-radius: var(--mc-radius-lg);
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}

.cw-welcome-avatar.is-team {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.cw-welcome-head h2 {
  margin: 0 0 4px;
  font-size: 19px;
  color: var(--mc-text-primary);
}

.cw-welcome-head p {
  margin: 0;
  font-size: 13px;
  color: var(--mc-text-secondary);
  line-height: 1.5;
}

.cw-cards {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.cw-card {
  text-align: left;
  padding: 13px 14px;
  border-radius: var(--mc-radius-lg);
  cursor: pointer;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.cw-card:hover {
  border-color: var(--mc-primary);
  box-shadow: var(--mc-shadow-md);
}

.cw-card-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-primary);
  margin-bottom: 4px;
}

.cw-card-desc {
  font-size: 12px;
  color: var(--mc-text-muted);
  line-height: 1.45;
}
</style>
