<template>
  <footer
    class="sc-composer"
    :class="{ 'is-dragging': isDragging }"
    @dragover.prevent="isDragging = true"
    @dragleave.self="isDragging = false"
    @drop.prevent="onDrop"
  >
    <!-- Queued messages list with individual remove -->
    <div v-if="queuedMessages.length" class="queued-bar">
      <div class="qb-head">
        <span>已排队 {{ queuedMessages.length }} 条消息，将在当前步骤完成后自动发送</span>
        <button type="button" class="qb-clear" @click="emit('clear-queued')">清空</button>
      </div>
      <div class="qb-list">
        <span v-for="(qMsg, idx) in queuedMessages" :key="`${idx}-${qMsg.slice(0, 12)}`" class="qb-chip">
          <span class="qb-text">{{ qMsg }}</span>
          <button type="button" class="ctx-x" aria-label="移除排队消息" @click="emit('remove-queued', idx)">×</button>
        </span>
      </div>
    </div>

    <!-- Mounted Context Chips -->
    <div v-if="hasMountedChips" class="context-chips">
      <span v-if="activeProjectName" class="ctx-chip proj">
        <FolderGit2 :size="11" /> {{ activeProjectName }}
        <button type="button" class="ctx-x" aria-label="移除项目" @click="emit('clear-project')">×</button>
      </span>
      <span v-if="boundSkillCodes.length" class="ctx-chip skill-bound" title="已持久化绑定到当前专家的技能">
        <Sparkles :size="11" /> 绑定技能: {{ boundSkillCodes.length }}
      </span>
      <span v-if="enableKnowledge" class="ctx-chip rag">
        <BookOpen :size="11" /> 知识库 RAG{{ knowledgeCategory ? ` · ${knowledgeCategory}` : '' }}
        <button type="button" class="ctx-x" aria-label="关闭知识库" @click="emit('update:enableKnowledge', false)">×</button>
      </span>
      <span v-if="enableMemory" class="ctx-chip mem">
        <Brain :size="11" /> 记忆召回 ({{ memoryCount }})
        <button type="button" class="ctx-x" aria-label="关闭记忆" @click="emit('update:enableMemory', false)">×</button>
      </span>
      <span v-if="enableTools" class="ctx-chip tool">
        <Wrench :size="11" /> 工具增强
        <button type="button" class="ctx-x" aria-label="关闭工具" @click="emit('update:enableTools', false)">×</button>
      </span>
      <span v-for="code in selectedSkillCodes" :key="code" class="ctx-chip skill">
        <Sparkles :size="11" /> {{ code }}
        <button type="button" class="ctx-x" aria-label="移除本轮技能" @click="removeSkill(code)">×</button>
      </span>
      <span v-for="cid in selectedConnectorIds" :key="cid" class="ctx-chip conn">
        <Plug :size="11" /> {{ connectorName(cid) }}
        <button type="button" class="ctx-x" aria-label="移除连接器" @click="removeConnector(cid)">×</button>
      </span>
      <span v-for="(att, idx) in pendingAttachments" :key="att.id || att.name" class="ctx-chip file">
        <Paperclip :size="11" /> {{ att.name }}
        <button type="button" class="ctx-x" aria-label="移除附件" @click="emit('remove-attachment', idx)">×</button>
      </span>
    </div>

    <!-- Quick slash & @mention bar -->
    <div class="quick-insert-bar">
      <button
        v-for="slash in slashCommands"
        :key="slash.token"
        type="button"
        class="qi-chip slash"
        @click="emit('insert-token', slash.insert)"
      >
        {{ slash.token }}
      </button>
      <span v-if="mentionTargets.length" class="qi-sep" />
      <button
        v-for="m in mentionTargets"
        :key="m"
        type="button"
        class="qi-chip mention"
        @click="emit('insert-token', `@${m} `)"
      >
        @{{ m }}
      </button>
    </div>

    <!-- Textarea with live / and @ autocomplete popup -->
    <div class="composer-input-wrap">
      <AiSlashMentionMenu
        :visible="menuOpen"
        :trigger="menuTrigger"
        :query="menuQuery"
        :items="menuItems"
        :active-index="menuActiveIndex"
        @hover="(idx: number) => (menuActiveIndex = idx)"
        @select="applyMenuItem"
      />
      <textarea
        ref="textareaRef"
        :value="draft"
        class="composer-input"
        rows="2"
        placeholder="输入消息（支持 / 指令与技能、@ 成员、拖拽或粘贴文本附件、中文输入法安全回车）…"
        @input="onInput"
        @compositionstart="isComposing = true"
        @compositionend="onCompositionEnd"
        @keydown="onKeydown"
        @paste="onPaste"
        @blur="menuOpen = false"
      />
      <div v-if="isDragging" class="drop-overlay">松开以添加文本/代码附件</div>
    </div>

    <input
      ref="fileInputRef"
      type="file"
      class="hidden-file"
      accept=".txt,.md,.json,.yml,.yaml,.xml,.java,.ts,.tsx,.js,.vue,.sql,.log,.csv,.py,.sh"
      @change="(e: Event) => emit('file-selected', e)"
    />

    <div class="composer-bar">
      <div class="cb-left">
        <el-select
          :model-value="mode"
          size="small"
          style="width: 108px"
          @update:model-value="(val: TaskMode) => emit('update:mode', val)"
        >
          <el-option label="智能对话" value="CHAT" />
          <el-option label="规划模式" value="PLAN" />
          <el-option label="自动执行" value="AUTO" />
        </el-select>

        <el-select
          :model-value="hitlPolicy"
          size="small"
          style="width: 112px"
          @update:model-value="(val: HitlPolicy) => emit('update:hitlPolicy', val)"
        >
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
              <el-switch
                :model-value="enableKnowledge"
                size="small"
                @update:model-value="(val: string | number | boolean) => emit('update:enableKnowledge', Boolean(val))"
              />
            </div>
            <el-select
              :model-value="knowledgeCategory"
              clearable
              size="small"
              placeholder="全部分类"
              style="width: 100%; margin-top: 8px"
              @update:model-value="(val: string) => emit('update:knowledgeCategory', val || '')"
            >
              <el-option v-for="cat in knowledgeCategories" :key="cat" :label="cat" :value="cat" />
            </el-select>
            <div class="pop-hint">当前共 {{ knowledgeCount }} 篇可见文档</div>
          </div>
        </el-popover>

        <!-- Skills Popover -->
        <el-popover placement="top-start" :width="270" trigger="click">
          <template #reference>
            <button
              type="button"
              class="tool-btn"
              :class="{ active: selectedSkillCodes.length > 0 || boundSkillCodes.length > 0 }"
              title="挂载或管理技能包"
            >
              <Sparkles :size="13" /> 技能<span v-if="totalSkillCount"> ({{ totalSkillCount }})</span>
            </button>
          </template>
          <div class="pop-body">
            <div class="pop-row">
              <span class="pop-title">本轮临时挂载技能</span>
              <button type="button" class="pop-link" @click="emit('open-skills')">管理技能 →</button>
            </div>
            <el-checkbox-group
              :model-value="selectedSkillCodes"
              class="pop-checks"
              @update:model-value="(vals: Array<string | number | boolean>) => emit('update:selectedSkillCodes', vals.map(String))"
            >
              <el-checkbox v-for="s in skills" :key="s.code" :value="s.code">
                {{ s.name }}
                <span v-if="boundSkillCodes.includes(s.code)" class="bound-tag">已绑定</span>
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
            <div class="pop-row">
              <span class="pop-title">选择本轮启用连接器</span>
              <button type="button" class="pop-link" @click="emit('open-connectors')">管理与调试 →</button>
            </div>
            <el-checkbox-group
              :model-value="selectedConnectorIds"
              class="pop-checks"
              @update:model-value="(vals: Array<string | number | boolean>) => emit('update:selectedConnectorIds', vals.map(String))"
            >
              <el-checkbox v-for="c in connectors" :key="c.id" :value="c.id">
                {{ c.displayName || c.name }}
                <span v-if="c.defaultOpen" class="bound-tag">默认</span>
                <span v-if="c.cachedToolCount" class="pop-cnt">{{ c.cachedToolCount }} 工具</span>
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
          @click="emit('update:enableMemory', !enableMemory)"
        >
          <Brain :size="13" /> 记忆<span v-if="memoryCount"> ({{ memoryCount }})</span>
        </button>

        <button
          type="button"
          class="tool-btn"
          title="打开专家记忆抽屉"
          @click="emit('open-memories')"
        >
          记忆库
        </button>

        <button
          type="button"
          class="tool-btn"
          :class="{ active: enableTools }"
          title="本轮自动调用 L0 运维只读工具采集证据"
          @click="emit('update:enableTools', !enableTools)"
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
        <ContextWindowRing :used="tokensUsed" :budget="tokenBudget" />
        <el-button type="primary" size="small" :loading="busy" @click="emit('send')">
          <Send :size="14" /> 发送
        </el-button>
      </div>
    </div>
  </footer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  BookOpen,
  Brain,
  FolderGit2,
  Paperclip,
  Plug,
  Send,
  Sparkles,
  Wrench,
} from 'lucide-vue-next'
import { AiSlashMentionMenu, type AiMentionItem } from '@matecloud/ui'
import type {
  ConnectorInstanceView,
  HitlPolicy,
  SkillPackageView,
  TaskMode,
} from '@matecloud/core'
import ContextWindowRing from './ContextWindowRing.vue'

export interface ComposerAttachment {
  id: string
  name: string
  snippet: string
}

const props = withDefaults(
  defineProps<{
    draft: string
    mode: TaskMode
    hitlPolicy: HitlPolicy
    busy: boolean
    queuedMessages?: string[]
    activeProjectName?: string
    enableKnowledge: boolean
    knowledgeCategory: string
    knowledgeCategories: string[]
    knowledgeCount: number
    enableMemory: boolean
    memoryCount: number
    enableTools: boolean
    skills: SkillPackageView[]
    boundSkillCodes?: string[]
    selectedSkillCodes: string[]
    connectors: ConnectorInstanceView[]
    selectedConnectorIds: string[]
    pendingAttachments: ComposerAttachment[]
    slashCommands: Array<{ token: string; insert: string; desc?: string }>
    mentionTargets: string[]
    tokensUsed: number
    tokenBudget: number
  }>(),
  {
    queuedMessages: () => [],
    boundSkillCodes: () => [],
  },
)

const emit = defineEmits<{
  (e: 'update:draft', value: string): void
  (e: 'update:mode', value: TaskMode): void
  (e: 'update:hitlPolicy', value: HitlPolicy): void
  (e: 'update:enableKnowledge', value: boolean): void
  (e: 'update:knowledgeCategory', value: string): void
  (e: 'update:enableMemory', value: boolean): void
  (e: 'update:enableTools', value: boolean): void
  (e: 'update:selectedSkillCodes', value: string[]): void
  (e: 'update:selectedConnectorIds', value: string[]): void
  (e: 'send'): void
  (e: 'clear-project'): void
  (e: 'insert-token', token: string): void
  (e: 'file-selected', event: Event): void
  (e: 'file-dropped', file: File): void
  (e: 'remove-attachment', idx: number): void
  (e: 'remove-queued', idx: number): void
  (e: 'clear-queued'): void
  (e: 'open-skills'): void
  (e: 'open-memories'): void
  (e: 'open-connectors'): void
}>()

const fileInputRef = ref<HTMLInputElement | null>(null)
const textareaRef = ref<HTMLTextAreaElement | null>(null)
const isComposing = ref(false)
const isDragging = ref(false)

const menuOpen = ref(false)
const menuTrigger = ref<'/' | '@'>('/')
const menuQuery = ref('')
const menuActiveIndex = ref(0)
const tokenStart = ref(0)

const totalSkillCount = computed(() =>
  new Set([...props.boundSkillCodes, ...props.selectedSkillCodes]).size,
)

const hasMountedChips = computed(() =>
  Boolean(
    props.activeProjectName
    || props.boundSkillCodes.length
    || props.enableKnowledge
    || props.enableMemory
    || props.enableTools
    || props.selectedSkillCodes.length
    || props.selectedConnectorIds.length
    || props.pendingAttachments.length,
  ),
)

const menuItems = computed<AiMentionItem[]>(() => {
  const q = menuQuery.value.toLowerCase()
  if (menuTrigger.value === '/') {
    const cmds: AiMentionItem[] = props.slashCommands
      .filter((c) => !q || c.token.toLowerCase().includes(q) || (c.desc || '').toLowerCase().includes(q))
      .map((c) => ({
        key: `cmd-${c.token}`,
        label: c.token,
        insert: c.insert,
        description: c.desc || '快捷指令',
        group: '内置指令',
      }))
    const skillItems: AiMentionItem[] = props.skills
      .filter((s) => s.enabled !== 0)
      .filter((s) => !q || s.code.toLowerCase().includes(q) || s.name.toLowerCase().includes(q))
      .map((s) => ({
        key: `skill-${s.code}`,
        label: `/skill ${s.code}`,
        insert: `/skill ${s.code} `,
        description: s.name,
        group: '技能调用',
        badge: props.boundSkillCodes.includes(s.code) ? '已绑定' : undefined,
      }))
    return [...cmds, ...skillItems].slice(0, 14)
  }
  return props.mentionTargets
    .filter((m) => !q || m.toLowerCase().includes(q))
    .map((m) => ({
      key: `at-${m}`,
      label: `@${m}`,
      insert: `@${m} `,
      description: '提及成员协同',
      group: '专家与成员',
    }))
})

function updateAutocomplete(value: string, caret: number) {
  const before = value.slice(0, caret)
  const match = /(^|\s)([/@])([^\s/@]*)$/.exec(before)
  if (!match) {
    menuOpen.value = false
    return
  }
  menuTrigger.value = match[2] as '/' | '@'
  menuQuery.value = match[3] || ''
  tokenStart.value = before.length - match[2].length - menuQuery.value.length
  menuActiveIndex.value = 0
  menuOpen.value = true
}

function onInput(e: Event) {
  const el = e.target as HTMLTextAreaElement
  emit('update:draft', el.value)
  if (!isComposing.value) {
    updateAutocomplete(el.value, el.selectionStart || el.value.length)
  }
}

function onCompositionEnd(e: Event) {
  isComposing.value = false
  const el = e.target as HTMLTextAreaElement
  updateAutocomplete(el.value, el.selectionStart || el.value.length)
}

function applyMenuItem(item: AiMentionItem) {
  const el = textareaRef.value
  const caret = el?.selectionStart ?? props.draft.length
  const next = props.draft.slice(0, tokenStart.value) + item.insert + props.draft.slice(caret)
  emit('update:draft', next)
  menuOpen.value = false
  requestAnimationFrame(() => {
    if (el) {
      const pos = tokenStart.value + item.insert.length
      el.focus()
      el.setSelectionRange(pos, pos)
    }
  })
}

function onKeydown(e: KeyboardEvent) {
  if (isComposing.value || e.isComposing) return
  if (menuOpen.value && menuItems.value.length > 0) {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      menuActiveIndex.value = (menuActiveIndex.value + 1) % menuItems.value.length
      return
    }
    if (e.key === 'ArrowUp') {
      e.preventDefault()
      menuActiveIndex.value = (menuActiveIndex.value - 1 + menuItems.value.length) % menuItems.value.length
      return
    }
    if (e.key === 'Enter' || e.key === 'Tab') {
      e.preventDefault()
      applyMenuItem(menuItems.value[menuActiveIndex.value])
      return
    }
    if (e.key === 'Escape') {
      e.preventDefault()
      menuOpen.value = false
      return
    }
  }
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    emit('send')
  }
}

function onDrop(e: DragEvent) {
  isDragging.value = false
  const file = e.dataTransfer?.files?.[0]
  if (file) emit('file-dropped', file)
}

function onPaste(e: ClipboardEvent) {
  const files = e.clipboardData?.files
  if (files && files.length > 0) {
    e.preventDefault()
    emit('file-dropped', files[0])
  }
}

function connectorName(id: string): string {
  return props.connectors.find((c) => c.id === id)?.name || id
}

function removeSkill(code: string) {
  emit('update:selectedSkillCodes', props.selectedSkillCodes.filter((c) => c !== code))
}

function removeConnector(id: string) {
  emit('update:selectedConnectorIds', props.selectedConnectorIds.filter((c) => c !== id))
}
</script>

<style scoped>
.sc-composer {
  border-top: 1px solid var(--mc-divider-regular, rgb(16 24 40 / 0.08));
  padding: 8px 16px 12px;
  background: var(--mc-bg-elevated, #ffffff);
  transition: border-color 0.15s ease, background 0.15s ease;
}
.sc-composer.is-dragging {
  border-top-color: var(--mc-primary, #155aef);
  background: var(--mc-primary-light-5, #eff4ff);
}
.queued-bar {
  display: flex;
  flex-direction: column;
  gap: 5px;
  font-size: 11.5px;
  color: var(--mc-warning-strong, #b54708);
  background: var(--mc-warning-soft, #fffaeb);
  border: 1px solid color-mix(in srgb, var(--mc-warning, #f79009) 26%, transparent);
  padding: 6px 10px;
  border-radius: 7px;
  margin-bottom: 6px;
}
.qb-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.qb-clear {
  border: 0;
  background: transparent;
  color: inherit;
  font-size: 11px;
  text-decoration: underline;
  cursor: pointer;
}
.qb-list {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}
.qb-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 1px 7px;
  border-radius: 999px;
  background: var(--mc-bg-elevated, #ffffff);
  border: 1px solid color-mix(in srgb, var(--mc-warning, #f79009) 30%, transparent);
  max-width: 240px;
}
.qb-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.context-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin-bottom: 6px;
}
.ctx-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border-radius: 999px;
  padding: 2px 8px;
  font-size: 11px;
  font-weight: 500;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border: 1px solid var(--mc-border, #eaecf0);
}
.ctx-chip.skill-bound {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 26%, transparent);
  color: var(--mc-primary, #155aef);
}
.ctx-chip.rag {
  background: var(--mc-success-soft, #ecfdf3);
  border-color: color-mix(in srgb, var(--mc-success, #17b26a) 28%, transparent);
  color: var(--mc-success-strong, #067647);
}
.ctx-chip.mem {
  background: rgba(124, 58, 237, 0.1);
  border-color: rgba(124, 58, 237, 0.24);
  color: #6d28d9;
}
.ctx-chip.proj {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 26%, transparent);
  color: var(--mc-primary, #155aef);
}
.ctx-chip.file {
  background: var(--mc-warning-soft, #fffaeb);
  border-color: color-mix(in srgb, var(--mc-warning, #f79009) 28%, transparent);
  color: var(--mc-warning-strong, #b54708);
}
:global(html.dark) .ctx-chip.mem {
  background: rgba(139, 92, 246, 0.2);
  border-color: rgba(167, 139, 250, 0.34);
  color: #c4b5fd;
}
.ctx-x {
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  line-height: 1;
  padding: 0 2px;
  color: inherit;
  opacity: 0.7;
}
.ctx-x:hover {
  opacity: 1;
}
.quick-insert-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px;
  margin-bottom: 6px;
}
.qi-chip {
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border-radius: 999px;
  padding: 2px 8px;
  font-size: 11px;
  cursor: pointer;
  line-height: 1.5;
}
.qi-chip:hover {
  border-color: var(--mc-primary, #155aef);
  color: var(--mc-primary, #155aef);
}
.qi-chip.mention {
  background: rgba(124, 58, 237, 0.1);
  border-color: rgba(124, 58, 237, 0.24);
  color: #6d28d9;
}
:global(html.dark) .qi-chip.mention {
  background: rgba(139, 92, 246, 0.2);
  border-color: rgba(167, 139, 250, 0.34);
  color: #c4b5fd;
}
.qi-sep {
  width: 1px;
  height: 12px;
  background: var(--mc-border, #eaecf0);
  margin: 0 2px;
}
.composer-input-wrap {
  position: relative;
}
.composer-input {
  width: 100%;
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 9px 12px;
  font-size: 13px;
  resize: none;
  outline: none;
  box-sizing: border-box;
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-primary, #101828);
}
.composer-input:focus {
  border-color: var(--mc-primary, #155aef);
}
.drop-overlay {
  position: absolute;
  inset: 0;
  border-radius: 10px;
  border: 2px dashed var(--mc-primary, #155aef);
  background: color-mix(in srgb, var(--mc-primary-light-5, #eff4ff) 90%, transparent);
  color: var(--mc-primary, #155aef);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 600;
  pointer-events: none;
}
.hidden-file {
  display: none;
}
.composer-bar {
  margin-top: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.cb-left,
.cb-right {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border-radius: 7px;
  padding: 4px 8px;
  font-size: 11.5px;
  cursor: pointer;
  line-height: 1.2;
}
.tool-btn:hover {
  border-color: var(--mc-primary, #155aef);
  color: var(--mc-primary, #155aef);
}
.tool-btn.active {
  border-color: var(--mc-primary, #155aef);
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  font-weight: 500;
}
.pop-body {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.pop-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
}
.pop-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
}
.pop-link {
  border: 0;
  background: transparent;
  padding: 0;
  font-size: 11.5px;
  color: var(--mc-primary, #155aef);
  cursor: pointer;
}
.pop-link:hover {
  text-decoration: underline;
}
.pop-checks {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 200px;
  overflow-y: auto;
}
.bound-tag {
  margin-left: 4px;
  font-size: 10px;
  padding: 0 4px;
  border-radius: 4px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.pop-hint {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.pop-cnt {
  margin-left: 4px;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
</style>
