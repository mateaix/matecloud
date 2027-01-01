<template>
  <AiComposerShell @file-dropped="(f) => void ws.composer.addAttachmentFile(f)">
    <template #queue>
      <AiQueuedMessagesBar
        :items="ws.composer.currentQueue.value"
        @reorder="(from, to) => ws.composer.reorderQueued(from, to)"
        @reclaim="(id) => ws.composer.reclaimQueued(id)"
        @remove="(id) => ws.composer.removeQueued(id)"
        @clear="ws.composer.clearQueued()"
      />
    </template>

    <!-- Only explicitly mounted non-default context chips -->
    <template #preview>
      <template v-if="hasExplicitChips">
        <span v-if="ws.activeProject.value" class="acp-chip is-primary">
          <FolderGit2 :size="11" /> {{ ws.activeProject.value.name }}
          <button type="button" class="acp-x" aria-label="移除项目" @click="ws.activeProjectCode.value = ''">
            <X :size="11" />
          </button>
        </span>
        <span v-if="ws.overrideModelCode.value" class="acp-chip">
          <Cpu :size="11" /> {{ ws.overrideModelCode.value }}
          <button type="button" class="acp-x" aria-label="恢复默认模型" @click="ws.overrideModelCode.value = ''">
            <X :size="11" />
          </button>
        </span>
        <span v-if="ws.enableKnowledge.value" class="acp-chip is-success">
          <BookOpen :size="11" /> RAG{{ ws.knowledgeCategory.value ? ` · ${ws.knowledgeCategory.value}` : '' }}
          <button type="button" class="acp-x" aria-label="关闭知识库" @click="ws.enableKnowledge.value = false">
            <X :size="11" />
          </button>
        </span>
        <span v-if="ws.enableTools.value" class="acp-chip is-primary">
          <Wrench :size="11" /> 工具增强
          <button type="button" class="acp-x" aria-label="关闭工具增强" @click="ws.enableTools.value = false">
            <X :size="11" />
          </button>
        </span>
        <span v-for="code in ws.selectedSkillCodes.value" :key="code" class="acp-chip is-warning">
          <Sparkles :size="11" /> {{ code }}
          <button type="button" class="acp-x" aria-label="移除技能" @click="removeSkill(code)">
            <X :size="11" />
          </button>
        </span>
        <span v-for="cid in ws.selectedConnectorIds.value" :key="cid" class="acp-chip is-primary">
          <Plug :size="11" /> {{ connectorName(cid) }}
          <button type="button" class="acp-x" aria-label="移除连接器" @click="removeConnector(cid)">
            <X :size="11" />
          </button>
        </span>
      </template>
    </template>

    <template #body>
      <AiComposerBody
        v-model="ws.composer.draft.value"
        :attachments="ws.composer.pendingAttachments.value"
        :slash-options="ws.slashOptions.value"
        :mention-targets="ws.mentionTargets.value"
        :busy="ws.busy.value"
        :placeholder="placeholder"
        @submit="void ws.handleSend()"
        @stop="void ws.handleStop()"
        @file-pasted="(f) => void ws.composer.addAttachmentFile(f)"
        @remove-attachment="(idx) => ws.composer.removeAttachment(idx)"
      />
    </template>

    <template #toolbar>
      <input
        ref="fileInputRef"
        type="file"
        class="acp-hidden-file"
        accept=".txt,.md,.json,.yml,.yaml,.xml,.java,.ts,.tsx,.js,.jsx,.vue,.sql,.log,.csv,.py,.sh"
        @change="onFileSelected"
      />

      <AiComposerToolbar
        :busy="ws.busy.value"
        :has-draft="ws.composer.draft.value.trim().length > 0"
        :tokens-used="ws.activeTask.value?.task.tokensUsed || 0"
        :token-budget="ws.activeTask.value?.task.tokenBudget || 128000"
        :show-new-session="showNewSession"
        @send="void ws.handleSend()"
        @stop="void ws.handleStop()"
        @new-session="ws.startNewSession()"
      >
        <template #left>
          <!-- 1. Aggregated '+' tools & context menu -->
          <el-popover
            v-model:visible="plusOpen"
            placement="top-start"
            :width="300"
            trigger="click"
            :show-arrow="false"
          >
            <template #reference>
              <button
                type="button"
                class="acp-icon-btn"
                :class="{ 'is-active': explicitContextCount > 0 }"
                aria-label="更多工具与上下文"
                title="更多工具与上下文"
              >
                <Plus :size="16" />
                <span v-if="explicitContextCount > 0" class="acp-badge">
                  {{ explicitContextCount }}
                </span>
              </button>
            </template>

            <div class="acp-menu">
              <div class="acp-menu-sec">
                <div class="acp-menu-label">对话模式</div>
                <div class="acp-seg" role="radiogroup" aria-label="对话模式">
                  <button
                    v-for="m in MODE_OPTIONS"
                    :key="m.value"
                    type="button"
                    class="acp-seg-item"
                    :class="{ active: ws.mode.value === m.value }"
                    @click="ws.mode.value = m.value"
                  >
                    {{ m.label }}
                  </button>
                </div>
              </div>

              <div class="acp-menu-divider" />

              <div class="acp-menu-item">
                <span class="acp-mi-main"><BookOpen :size="14" /> 知识库 RAG</span>
                <el-switch v-model="ws.enableKnowledge.value" size="small" />
              </div>
              <el-select
                v-if="ws.enableKnowledge.value"
                v-model="ws.knowledgeCategory.value"
                clearable
                size="small"
                placeholder="全部分类"
                style="width: 100%"
              >
                <el-option v-for="cat in ws.knowledgeCategories.value" :key="cat" :label="cat" :value="cat" />
              </el-select>

              <div class="acp-menu-item">
                <span class="acp-mi-main">
                  <Brain :size="14" /> 分层记忆 ({{ ws.expertMemories.value.length }})
                </span>
                <el-switch v-model="ws.enableMemory.value" size="small" />
              </div>

              <div class="acp-menu-item">
                <span class="acp-mi-main"><Wrench :size="14" /> L0 运维工具增强</span>
                <el-switch v-model="ws.enableTools.value" size="small" />
              </div>

              <div class="acp-menu-divider" />

              <button
                type="button"
                class="acp-menu-link"
                @click="openSkillsManager"
              >
                <span class="acp-mi-main">
                  <Sparkles :size="14" /> 技能包
                  <span v-if="totalSkillCount" class="acp-mi-cnt">{{ totalSkillCount }}</span>
                </span>
                <span class="acp-mi-hint">管理 →</span>
              </button>

              <button
                type="button"
                class="acp-menu-link"
                @click="openConnectorsManager"
              >
                <span class="acp-mi-main">
                  <Plug :size="14" /> 连接器 / MCP
                  <span v-if="ws.selectedConnectorIds.value.length" class="acp-mi-cnt">
                    {{ ws.selectedConnectorIds.value.length }}
                  </span>
                </span>
                <span class="acp-mi-hint">调试 →</span>
              </button>

              <button
                type="button"
                class="acp-menu-link"
                @click="openMemoriesManager"
              >
                <span class="acp-mi-main">
                  <Brain :size="14" /> 记忆库管理
                </span>
                <span class="acp-mi-hint">查看 →</span>
              </button>
            </div>
          </el-popover>

          <!-- 2. Compact HITL policy pill -->
          <el-popover
            v-model:visible="policyOpen"
            placement="top-start"
            :width="220"
            trigger="click"
            :show-arrow="false"
          >
            <template #reference>
              <button
                type="button"
                class="acp-pill-btn"
                title="审批策略"
                aria-label="切换审批策略"
              >
                <ShieldCheck :size="13" />
                <span>{{ currentPolicyLabel }}</span>
              </button>
            </template>
            <div class="acp-policy-list">
              <button
                v-for="opt in POLICY_OPTIONS"
                :key="opt.value"
                type="button"
                class="acp-policy-item"
                :class="{ active: ws.hitlPolicy.value === opt.value }"
                @click="selectPolicy(opt.value)"
              >
                <strong>{{ opt.label }}</strong>
                <span>{{ opt.desc }}</span>
              </button>
            </div>
          </el-popover>

          <!-- 3. Quick slash & @mention popover -->
          <el-popover
            v-model:visible="shortcutOpen"
            placement="top-start"
            :width="320"
            trigger="click"
            :show-arrow="false"
          >
            <template #reference>
              <button
                type="button"
                class="acp-icon-btn"
                aria-label="快捷指令与成员"
                title="快捷指令与 @成员"
              >
                <Zap :size="15" />
              </button>
            </template>
            <div class="acp-shortcuts">
              <div class="acp-menu-label">斜杠指令</div>
              <div class="acp-sc-grid">
                <button
                  v-for="slash in quickSlashItems"
                  :key="slash.token"
                  type="button"
                  class="acp-sc-item"
                  @click="insertShortcut(slash.insert)"
                >
                  <code>{{ slash.token }}</code>
                  <span>{{ slash.desc }}</span>
                </button>
              </div>
              <template v-if="ws.mentionTargets.value.length">
                <div class="acp-menu-divider" />
                <div class="acp-menu-label">点名成员</div>
                <div class="acp-sc-mentions">
                  <button
                    v-for="target in ws.mentionTargets.value"
                    :key="target"
                    type="button"
                    class="acp-sc-mention"
                    @click="insertShortcut(`@${target} `)"
                  >
                    @{{ target }}
                  </button>
                </div>
              </template>
            </div>
          </el-popover>

          <!-- 4. Attachment upload icon -->
          <button
            type="button"
            class="acp-icon-btn"
            aria-label="上传附件"
            title="上传文本/代码附件（SHA-256 校验，2MB 内）"
            @click="fileInputRef?.click()"
          >
            <Paperclip :size="15" />
          </button>
        </template>
      </AiComposerToolbar>
    </template>
  </AiComposerShell>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  BookOpen,
  Brain,
  Cpu,
  FolderGit2,
  Paperclip,
  Plug,
  Plus,
  ShieldCheck,
  Sparkles,
  Wrench,
  X,
  Zap,
} from 'lucide-vue-next'
import {
  AiComposerBody,
  AiComposerShell,
  AiComposerToolbar,
  AiQueuedMessagesBar,
} from '@matecloud/ui'
import type { HitlPolicy, TaskMode } from '@matecloud/core'
import { DEFAULT_SLASH_COMMANDS, type AgentChatWorkspace } from '../composables/useAgentChatWorkspace'

const MODE_OPTIONS: Array<{ value: TaskMode; label: string }> = [
  { value: 'CHAT', label: '智能对话' },
  { value: 'PLAN', label: '规划' },
  { value: 'AUTO', label: '自动' },
]

const POLICY_OPTIONS: Array<{ value: HitlPolicy; label: string; desc: string }> = [
  { value: 'PLAN_FIRST', label: '先计划', desc: '关键变更先出计划再审批' },
  { value: 'STRICT', label: '严格审批', desc: 'L1/L2 工具调用均需人工确认' },
  { value: 'AUTO', label: '低风险自动', desc: 'L0/L1 自动执行，L2 仍需审批' },
]

const props = withDefaults(
  defineProps<{
    ws: AgentChatWorkspace
    placeholder?: string
    showNewSession?: boolean
  }>(),
  {
    showNewSession: true,
  },
)

const fileInputRef = ref<HTMLInputElement | null>(null)
const plusOpen = ref(false)
const policyOpen = ref(false)
const shortcutOpen = ref(false)
const quickSlashItems = DEFAULT_SLASH_COMMANDS

const currentPolicyLabel = computed(
  () => POLICY_OPTIONS.find((p) => p.value === props.ws.hitlPolicy.value)?.label || '先计划',
)

const totalSkillCount = computed(
  () => new Set([...props.ws.boundSkillCodes.value, ...props.ws.selectedSkillCodes.value]).size,
)

const explicitContextCount = computed(() => {
  let n = 0
  if (props.ws.enableKnowledge.value) n += 1
  if (props.ws.enableTools.value) n += 1
  n += props.ws.selectedSkillCodes.value.length
  n += props.ws.selectedConnectorIds.value.length
  return n
})

const hasExplicitChips = computed(() =>
  Boolean(
    props.ws.activeProject.value
    || props.ws.overrideModelCode.value
    || props.ws.enableKnowledge.value
    || props.ws.enableTools.value
    || props.ws.selectedSkillCodes.value.length
    || props.ws.selectedConnectorIds.value.length,
  ),
)

function connectorName(id: string): string {
  return props.ws.connectors.value.find((c) => c.id === id)?.name || id
}

function removeSkill(code: string) {
  props.ws.selectedSkillCodes.value = props.ws.selectedSkillCodes.value.filter((c) => c !== code)
}

function removeConnector(id: string) {
  props.ws.selectedConnectorIds.value = props.ws.selectedConnectorIds.value.filter((c) => c !== id)
}

function selectPolicy(val: HitlPolicy) {
  props.ws.hitlPolicy.value = val
  policyOpen.value = false
}

function insertShortcut(token: string) {
  props.ws.composer.insertToken(token)
  shortcutOpen.value = false
}

function openSkillsManager() {
  plusOpen.value = false
  props.ws.skillDrawerOpen.value = true
}

function openConnectorsManager() {
  plusOpen.value = false
  props.ws.connectorDrawerOpen.value = true
}

function openMemoriesManager() {
  plusOpen.value = false
  props.ws.memoryDrawerOpen.value = true
}

function onFileSelected(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) void props.ws.composer.addAttachmentFile(file)
}
</script>

<style scoped>
.acp-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 500;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  flex-shrink: 0;
  white-space: nowrap;
}

.acp-chip.is-primary {
  background: var(--mc-primary-light-5);
  border-color: color-mix(in srgb, var(--mc-primary) 24%, var(--mc-border));
  color: var(--mc-primary);
}

.acp-chip.is-success {
  background: var(--mc-success-soft);
  border-color: color-mix(in srgb, var(--mc-success) 24%, var(--mc-border));
  color: var(--mc-success-strong);
}

.acp-chip.is-warning {
  background: var(--mc-warning-soft);
  border-color: color-mix(in srgb, var(--mc-warning) 24%, var(--mc-border));
  color: var(--mc-warning-strong);
}

.acp-x {
  display: inline-flex;
  align-items: center;
  border: none;
  background: transparent;
  color: inherit;
  cursor: pointer;
  padding: 0;
  opacity: 0.72;
}

.acp-x:hover {
  opacity: 1;
}

.acp-hidden-file {
  display: none;
}

.acp-icon-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
  transition: background 0.14s ease, color 0.14s ease;
}

.acp-icon-btn:hover,
.acp-icon-btn.is-active {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.acp-icon-btn.is-active {
  color: var(--mc-primary);
  background: var(--mc-primary-light-5);
}

.acp-icon-btn:focus-visible,
.acp-pill-btn:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}

.acp-badge {
  position: absolute;
  top: 0;
  right: 0;
  min-width: 14px;
  height: 14px;
  padding: 0 3px;
  border-radius: 999px;
  background: var(--mc-primary);
  color: var(--mc-btn-primary-text);
  font-size: 9.5px;
  font-weight: 700;
  line-height: 14px;
  text-align: center;
}

.acp-pill-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 9px;
  border: 1px solid var(--mc-border);
  border-radius: 999px;
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  font-size: 11.5px;
  font-weight: 500;
  cursor: pointer;
  transition: border-color 0.14s ease, color 0.14s ease, background 0.14s ease;
}

.acp-pill-btn:hover {
  border-color: var(--mc-border-hover);
  color: var(--mc-text-primary);
  background: var(--mc-fill-hover);
}

.acp-menu {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.acp-menu-sec {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.acp-menu-label {
  font-size: 10.5px;
  font-weight: 600;
  color: var(--mc-text-muted);
}

.acp-seg {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 3px;
  padding: 3px;
  border-radius: var(--mc-radius);
  background: var(--mc-fill);
}

.acp-seg-item {
  border: none;
  background: transparent;
  padding: 4px 0;
  border-radius: var(--mc-radius-sm);
  font-size: 11.5px;
  color: var(--mc-text-secondary);
  cursor: pointer;
}

.acp-seg-item.active {
  background: var(--mc-bg-elevated);
  color: var(--mc-primary);
  font-weight: 600;
  box-shadow: var(--mc-shadow);
}

.acp-menu-divider {
  height: 1px;
  background: var(--mc-divider-regular);
  margin: 2px 0;
}

.acp-menu-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12.5px;
  color: var(--mc-text-primary);
  padding: 2px 2px;
}

.acp-menu-link {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  border: none;
  background: transparent;
  padding: 5px 6px;
  border-radius: var(--mc-radius-sm);
  font-size: 12.5px;
  color: var(--mc-text-primary);
  cursor: pointer;
  text-align: left;
}

.acp-menu-link:hover {
  background: var(--mc-state-hover);
}

.acp-mi-main {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}

.acp-mi-cnt {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 600;
}

.acp-mi-hint {
  font-size: 11px;
  color: var(--mc-text-muted);
}

.acp-policy-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.acp-policy-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  text-align: left;
  border: 1px solid transparent;
  background: transparent;
  padding: 6px 8px;
  border-radius: var(--mc-radius-sm);
  cursor: pointer;
}

.acp-policy-item strong {
  font-size: 12.5px;
  color: var(--mc-text-primary);
}

.acp-policy-item span {
  font-size: 11px;
  color: var(--mc-text-muted);
}

.acp-policy-item:hover {
  background: var(--mc-state-hover);
}

.acp-policy-item.active {
  background: var(--mc-primary-light-5);
  border-color: color-mix(in srgb, var(--mc-primary) 28%, transparent);
}

.acp-policy-item.active strong {
  color: var(--mc-primary);
}

.acp-shortcuts {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.acp-sc-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 5px;
}

.acp-sc-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
  text-align: left;
  border: 1px solid var(--mc-border-light);
  background: var(--mc-bg-soft);
  padding: 6px 8px;
  border-radius: var(--mc-radius-sm);
  cursor: pointer;
}

.acp-sc-item:hover {
  border-color: var(--mc-primary-light-3);
  background: var(--mc-primary-light-5);
}

.acp-sc-item code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.acp-sc-item span {
  font-size: 10.5px;
  color: var(--mc-text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.acp-sc-mentions {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.acp-sc-mention {
  border: 1px solid color-mix(in srgb, var(--mc-primary) 24%, var(--mc-border));
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  border-radius: 999px;
  padding: 2px 8px;
  font-size: 11px;
  cursor: pointer;
}
</style>
