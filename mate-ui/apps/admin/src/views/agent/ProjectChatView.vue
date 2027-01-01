<template>
  <AiChatShell
    v-model:sidebar-width="ws.sidebarWidth.value"
    :dock-open="ws.dock.isOpen.value"
    :dock-orientation="ws.dock.orientation.value"
  >
    <template #brand>
      <span>项目工作区</span>
    </template>

    <template #sidebar>
      <div class="pw-sidebar">
        <div class="pw-side-head">
          <strong class="pw-brand">项目工作区</strong>
          <el-button type="primary" size="small" @click="ws.startNewSession()">
            <Plus :size="14" /> 新会话
          </el-button>
        </div>

        <div class="pw-side-sec">
          <div class="pw-side-label">绑定仓库 / 项目</div>
          <div class="pw-proj-list">
            <button
              v-for="proj in ws.projects.value"
              :key="proj.id"
              type="button"
              class="pw-proj"
              :class="{ active: ws.activeProjectCode.value === proj.projectCode }"
              @click="ws.selectProject(proj)"
            >
              <FolderGit2 :size="14" class="pw-proj-ico" />
              <div class="pw-proj-info">
                <div class="pw-proj-name">{{ proj.name }}</div>
                <div class="pw-proj-branch">{{ proj.defaultBranch || 'main' }}</div>
              </div>
            </button>
            <div v-if="!ws.projects.value.length" class="pw-empty-hint">
              暂无协作项目，可先在治理中心创建。
            </div>
          </div>
        </div>

        <div class="pw-side-sec is-grow">
          <div class="pw-side-label">项目会话</div>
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
        :title="ws.activeTask.value ? ws.activeTask.value.task.title : '新工作区会话'"
        :editable="Boolean(ws.activeTask.value)"
        :dock-open="ws.dock.isOpen.value"
        @rename="renameActiveTask"
        @toggle-dock="ws.dock.toggleDock('files')"
      >
        <template #prefix>
          <button type="button" class="pw-crumb-btn" @click="ws.dock.openFiles()">
            <FolderGit2 :size="13" />
            <span>{{ ws.activeProject.value?.name || '未绑定项目' }}</span>
          </button>
          <span class="pw-slash">/</span>
        </template>

        <template #badges>
          <button
            v-if="ws.activeTask.value?.workspace"
            type="button"
            class="pw-ws-pill"
            :class="{ 'is-handoff': ws.activeTask.value.workspace.handoffStatus === 'USER_CONTROL' }"
            @click="ws.dock.openKind(ws.activeTask.value.workspace.handoffStatus === 'USER_CONTROL' ? 'handoff' : 'files')"
          >
            <GitBranch :size="11" />
            <span>{{ ws.activeTask.value.workspace.branchName }}</span>
            <span v-if="ws.activeTask.value.workspace.handoffStatus === 'USER_CONTROL'">· 人工接管</span>
          </button>
        </template>

        <template #actions>
          <button
            type="button"
            class="pw-head-icon"
            title="复制会话直达链接"
            aria-label="复制会话直达链接"
            @click="void ws.copyDirectLink()"
          >
            <Link2 :size="14" />
          </button>
          <button
            type="button"
            class="pw-head-icon"
            title="打开沙箱终端"
            aria-label="打开沙箱终端"
            @click="ws.dock.openTerminal()"
          >
            <Terminal :size="15" />
          </button>
          <button
            type="button"
            class="pw-head-pill"
            title="切换至经典对话模式"
            @click="ws.setWorkspaceMode('classic')"
          >
            <MessageSquare :size="13" />
            <span>对话</span>
          </button>
          <button
            type="button"
            class="pw-head-icon"
            title="全局检索 (⌘K)"
            aria-label="全局检索"
            @click="void ws.openSearchModal()"
          >
            <Search :size="15" />
          </button>
        </template>
      </AiChatHeader>
    </template>

    <!-- Project handoff banner -->
    <div
      v-if="ws.activeTask.value?.workspace?.handoffStatus === 'USER_CONTROL'"
      class="pw-handoff-banner"
      role="status"
    >
      <span>当前隔离工作区处于人工接管状态，智能体暂停自动写入。</span>
      <el-button size="small" type="primary" plain @click="ws.dock.openHandoff()">
        打开接管面板
      </el-button>
    </div>

    <div ref="streamElRef" class="pw-stream" @scroll="() => ws.scroll.onScroll()">
      <div v-if="!ws.activeTask.value" class="pw-welcome">
        <h2>{{ ws.activeProject.value ? `${ws.activeProject.value.name} · 协作工作区` : '项目工作区模式' }}</h2>
        <p>
          会话自动绑定隔离 Git Worktree，右侧分屏联动文件树、Git Diff、沙箱终端与人工接管（Handoff）。
        </p>
        <div class="pw-quick-grid">
          <button
            type="button"
            class="pw-quick-card"
            @click="ws.composer.draft.value = '请检查当前仓库目录结构与未提交变更'"
          >
            <strong>检查仓库与变更</strong>
            <span>扫描文件树并总结 Git Diff 状态</span>
          </button>
          <button
            type="button"
            class="pw-quick-card"
            @click="ws.composer.draft.value = '运行构建与单元测试并汇总失败原因'"
          >
            <strong>执行验证与诊断</strong>
            <span>通过白名单沙箱终端执行构建与测试</span>
          </button>
        </div>
      </div>

      <div v-else class="pw-stream-inner">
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
        </AiTurnView>

        <AiGeneratingIndicator
          v-if="isWaitingFirstByte"
          stage="等待工作区响应…"
          :model-label="ws.overrideModelCode.value || ws.modelPool.value?.activeChatModel || ''"
          :cancellable="false"
        />
      </div>
    </div>

    <button
      v-if="ws.scroll.showScrollBottom.value"
      type="button"
      class="pw-scroll-btn"
      @click="() => void ws.scroll.scrollToBottom(true)"
    >
      <ArrowDown :size="13" /> 回到底部
    </button>

    <template #composer>
      <AgentComposerPane
        :ws="ws"
        placeholder="在当前项目工作区输入任务指令（支持文件变更分析、终端命令与审批续跑）…"
      />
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
import {
  ArrowDown,
  FolderGit2,
  GitBranch,
  Link2,
  MessageSquare,
  Plus,
  Search,
  Terminal,
} from 'lucide-vue-next'
import {
  AiChatHeader,
  AiChatShell,
  AiDockWorkspace,
  AiGeneratingIndicator,
  AiHitlApprovalCard,
  AiSessionGroupList,
  AiTurnView,
  MateMessage,
} from '@matecloud/ui'
import { agentApi } from '@matecloud/core'
import { getProviderLogo } from '@/utils/providerIcons'
import { DOCK_ADD_OPTIONS, type AgentChatWorkspace } from './composables/useAgentChatWorkspace'
import AgentComposerPane from './components/AgentComposerPane.vue'
import AgentDockContent from './components/AgentDockContent.vue'

const props = defineProps<{
  ws: AgentChatWorkspace
}>()

const streamElRef = ref<HTMLElement | null>(null)

const isWaitingFirstByte = computed(
  () =>
    props.ws.busy.value
    && !props.ws.stream.streamingThought.value
    && !props.ws.stream.streamingContent.value
    && props.ws.stream.activeToolCallList.value.length === 0,
)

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

onMounted(() => {
  props.ws.scroll.scrollElRef.value = streamElRef.value
})
</script>

<style scoped>
.pw-sidebar {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 12px;
  gap: 10px;
  min-height: 0;
}

.pw-side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.pw-brand {
  font-size: 13.5px;
  color: var(--mc-text-primary);
}

.pw-side-sec {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-height: 0;
}

.pw-side-sec.is-grow {
  flex: 1;
  overflow: hidden;
}

.pw-side-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted);
}

.pw-proj-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 200px;
  overflow-y: auto;
}

.pw-proj {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border: 1px solid transparent;
  background: transparent;
  border-radius: var(--mc-radius);
  cursor: pointer;
  text-align: left;
  color: var(--mc-text-primary);
}

.pw-proj:hover {
  background: var(--mc-state-hover);
}

.pw-proj.active {
  background: var(--mc-bg-elevated);
  border-color: var(--mc-primary-light-3);
  color: var(--mc-primary);
  box-shadow: var(--mc-shadow);
}

.pw-proj-ico {
  flex-shrink: 0;
}

.pw-proj-info {
  min-width: 0;
  flex: 1;
}

.pw-proj-name {
  font-size: 12.5px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pw-proj-branch {
  font-size: 10.5px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  color: var(--mc-text-muted);
}

.pw-empty-hint {
  font-size: 11.5px;
  color: var(--mc-text-muted);
  padding: 8px 4px;
}

.pw-crumb-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  padding: 3px 6px;
  border-radius: var(--mc-radius-sm);
  color: var(--mc-text-secondary);
  font-size: 12.5px;
  cursor: pointer;
  flex-shrink: 0;
}

.pw-crumb-btn:hover {
  background: var(--mc-state-hover);
  color: var(--mc-primary);
}

.pw-slash {
  color: var(--mc-text-disabled);
  flex-shrink: 0;
}

.pw-ws-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  font-size: 11px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  cursor: pointer;
  flex-shrink: 0;
}

.pw-ws-pill.is-handoff {
  background: var(--mc-warning-soft);
  border-color: var(--mc-warning);
  color: var(--mc-warning-strong);
}

.pw-head-pill {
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

.pw-head-pill:hover {
  border-color: var(--mc-primary-light-3);
  color: var(--mc-primary);
}

.pw-head-icon {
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

.pw-head-icon:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.pw-handoff-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 7px 14px;
  background: var(--mc-warning-soft);
  border-bottom: 1px solid color-mix(in srgb, var(--mc-warning) 30%, var(--mc-border));
  color: var(--mc-warning-strong);
  font-size: 12px;
}

.pw-stream {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 18px 20px 10px;
  display: flex;
  flex-direction: column;
}

.pw-stream-inner {
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding-bottom: 12px;
}

.pw-welcome {
  margin: auto;
  max-width: 600px;
  width: 100%;
  padding: 20px 10px;
}

.pw-welcome h2 {
  margin: 0 0 6px;
  font-size: 19px;
  color: var(--mc-text-primary);
}

.pw-welcome p {
  margin: 0 0 16px;
  font-size: 13px;
  color: var(--mc-text-secondary);
  line-height: 1.5;
}

.pw-quick-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.pw-quick-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  text-align: left;
  padding: 12px 14px;
  border-radius: var(--mc-radius-lg);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-primary);
  cursor: pointer;
}

.pw-quick-card:hover {
  border-color: var(--mc-primary);
  box-shadow: var(--mc-shadow-md);
}

.pw-quick-card span {
  font-size: 12px;
  color: var(--mc-text-muted);
}

.pw-scroll-btn {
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
</style>
