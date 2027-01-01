<template>
  <article class="ai-turn" :class="{ 'is-streaming': streaming, 'is-readonly': readonly }">
    <!-- User message row -->
    <div v-if="userText" class="ai-turn__user-row">
      <div class="ai-turn__user">
        <template v-if="editingUser && !readonly">
          <textarea
            v-model="editDraft"
            class="ai-turn__edit-area"
            rows="3"
            aria-label="编辑用户消息"
            @keydown.enter.ctrl.prevent="submitUserEdit"
            @keydown.enter.meta.prevent="submitUserEdit"
            @keydown.esc="editingUser = false"
          />
          <div class="ai-turn__edit-foot">
            <span class="ai-turn__edit-hint">保存将从此处分叉新会话并重新发送</span>
            <div class="ai-turn__edit-btns">
              <button type="button" class="ai-turn__btn" @click="editingUser = false">取消</button>
              <button type="button" class="ai-turn__btn is-primary" :disabled="busy" @click="submitUserEdit">
                保存并重发
              </button>
            </div>
          </div>
        </template>
        <div v-else class="ai-turn__user-body markdown-body" v-html="renderedUserHtml" @click="onMarkdownClick" />
      </div>

      <div v-if="!readonly && !editingUser" class="ai-turn__user-actions">
        <AiMessageActions
          role="user"
          :busy="busy"
          :show-fork="Boolean(turn.userStepId)"
          @copy="emit('copy', userText)"
          @edit="startUserEdit"
          @fork="turn.userStepId && emit('fork', turn.userStepId)"
        />
      </div>
    </div>

    <!-- Optional team delegation slot -->
    <slot name="delegations" />

    <!-- Assistant section: clean editorial layout with left avatar slot -->
    <div v-if="hasAssistantContent" class="ai-turn__assistant">
      <div class="ai-turn__avatar" aria-hidden="true">
        <img v-if="providerLogo" :src="providerLogo" alt="" class="ai-turn__avatar-img" />
        <Sparkles v-else :size="15" />
      </div>

      <div class="ai-turn__col">
        <div class="ai-turn__assistant-head">
          <span class="ai-turn__speaker">{{ turn.speakerName || 'Assistant' }}</span>
          <span
            v-if="turn.modelLabel || turn.providerCode"
            class="ai-turn__model-chip"
            :class="{ 'is-fallback': turn.isFallback }"
          >
            {{ turn.modelLabel || turn.providerCode }}
          </span>
          <span v-if="turn.isFallback" class="ai-turn__fallback-tag">
            已降级{{ turn.fallbackReason ? `：${turn.fallbackReason}` : '' }}
          </span>
        </div>

        <!-- Thinking chain -->
        <AiThinkingPanel
          v-if="combinedThought"
          :text="combinedThought"
          :model="turn.modelLabel || undefined"
          :streaming="Boolean(streaming && streamingThought)"
          :elapsed-ms="turn.thinkingElapsedMs"
        />

        <!-- Process summary (tools / MCP / RAG / memory / skill / connector) -->
        <AiProcessSummary
          v-if="turn.processItems.length > 0"
          :items="turn.processItems"
          :streaming="streaming"
          :total-latency-ms="turn.processLatencyMs"
          @inspect="(item) => emit('inspect-process', item)"
        />

        <!-- Live tool calls indicator -->
        <div v-if="activeTools && activeTools.length" class="ai-turn__live-tools">
          <span
            v-for="tc in activeTools"
            :key="tc.key"
            class="ai-turn__live-tool"
            :class="`st-${tc.status.toLowerCase()}`"
          >
            <code>{{ tc.toolName }}</code>
            <span>{{ tc.status === 'RUNNING' ? '执行中…' : tc.status }}</span>
          </span>
        </div>

        <!-- Optional citations / memory / plan slots -->
        <slot name="citations" />

        <!-- Assistant body (collapsed if huge to protect scroll perf) -->
        <div v-if="combinedAnswer" class="ai-turn__answer-wrap">
          <div v-if="isAnswerCollapsed" class="ai-turn__collapsed">
            <span>正文较长（{{ combinedAnswer.length.toLocaleString() }} 字符），已折叠以保障滚动流畅。</span>
            <button type="button" class="ai-turn__btn is-primary" @click="largeExpanded = true">
              展开全文
            </button>
          </div>
          <div
            v-else
            class="ai-turn__answer markdown-body"
            v-html="renderedAnswerHtml"
            @click="onMarkdownClick"
          />
        </div>

        <!-- Optional approval / question / extra slots -->
        <slot name="approvals" />
        <slot name="questions" />
        <slot name="extra" />

        <!-- Status banner -->
        <AiTurnStatusBanner
          v-if="bannerStatus"
          :status="bannerStatus"
          :message="turn.errorMessage"
          :resumable="Boolean(turn.resumable || bannerStatus === 'aborted' || bannerStatus === 'token_limit')"
          :busy="busy"
          @resume="emit('resume', turn.id)"
          @retry="emit('retry', turn.id)"
        />

        <!-- Footer: hidden during active streaming to avoid half-baked noise -->
        <div v-if="!streaming && (hasMetrics || combinedAnswer)" class="ai-turn__footer">
          <div v-if="hasMetrics" class="ai-turn__metrics">
            <span v-if="turn.ttftMs != null && turn.ttftMs > 0">TTFT {{ formatMs(turn.ttftMs) }}</span>
            <span v-if="turn.totalLatencyMs > 0">{{ formatMs(turn.totalLatencyMs) }}</span>
            <span v-if="turn.promptTokens || turn.completionTokens">
              {{ turn.promptTokens }}↑ / {{ turn.completionTokens }}↓ ({{ turn.totalTokens }})
            </span>
            <span v-else-if="(turn.totalTokens ?? 0) > 0">{{ turn.totalTokens }} tok</span>
          </div>

          <AiMessageActions
            v-if="combinedAnswer && !readonly"
            role="assistant"
            :busy="busy"
            :show-fork="Boolean(turn.lastStepId)"
            @copy="emit('copy', combinedAnswer)"
            @regenerate="emit('regenerate', turn.id)"
            @fork="turn.lastStepId && emit('fork', turn.lastStepId)"
            @save-memory="emit('save-memory', combinedAnswer)"
          />
          <button
            v-else-if="combinedAnswer && readonly"
            type="button"
            class="ai-turn__btn"
            aria-label="复制回复内容"
            @click="emit('copy', combinedAnswer)"
          >
            <Copy :size="12" /> 复制
          </button>
        </div>
      </div>
    </div>
  </article>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { Copy, Sparkles } from 'lucide-vue-next'
import AiMessageActions from '../AiMessageActions/AiMessageActions.vue'
import AiProcessSummary, { type AiProcessItem } from '../AiProcessSummary/AiProcessSummary.vue'
import AiThinkingPanel from '../AiThinkingPanel/AiThinkingPanel.vue'
import AiTurnStatusBanner, { type AiTurnBannerStatus } from '../AiTurnStatusBanner/AiTurnStatusBanner.vue'
import { renderMarkdown } from '../markdown/render'

export interface AiLiveToolItem {
  key: string
  connectorId: string
  toolName: string
  status: string
}

export interface AiTurnData {
  id: string
  userStepId?: string
  userSpeaker?: string
  userText?: string
  thoughtText?: string
  thinkingElapsedMs?: number
  processItems: AiProcessItem[]
  processLatencyMs?: number
  answerText?: string
  lastStepId?: string
  speakerName?: string
  modelLabel?: string
  providerCode?: string
  promptTokens?: number
  completionTokens?: number
  totalTokens?: number
  ttftMs?: number
  totalLatencyMs: number
  isFallback?: boolean
  fallbackReason?: string
  status: 'completed' | 'aborted' | 'failed' | 'token_limit' | 'waiting_approval' | 'streaming'
  errorMessage?: string
  resumable?: boolean
}

const props = withDefaults(
  defineProps<{
    turn: AiTurnData
    streaming?: boolean
    streamingThought?: string
    streamingContent?: string
    activeTools?: AiLiveToolItem[]
    readonly?: boolean
    busy?: boolean
    providerLogo?: string
    collapseThresholdChars?: number
  }>(),
  {
    streaming: false,
    readonly: false,
    busy: false,
    collapseThresholdChars: 16000,
  },
)

const emit = defineEmits<{
  (e: 'copy', text: string): void
  (e: 'edit-user', stepId: string, newText: string): void
  (e: 'regenerate', turnId: string): void
  (e: 'fork', stepId: string): void
  (e: 'save-memory', content: string): void
  (e: 'inspect-process', item: AiProcessItem): void
  (e: 'resume', turnId: string): void
  (e: 'retry', turnId: string): void
}>()

const editingUser = ref(false)
const editDraft = ref('')
const largeExpanded = ref(false)

const userText = computed(() => (props.turn.userText || '').trim())

const combinedThought = computed(() => {
  const base = props.turn.thoughtText || ''
  const live = props.streaming ? (props.streamingThought || '') : ''
  if (base && live) return `${base}\n\n${live}`
  return live || base
})

const combinedAnswer = computed(() => {
  const base = props.turn.answerText || ''
  const live = props.streaming ? (props.streamingContent || '') : ''
  if (base && live) return `${base}\n\n${live}`
  return live || base
})

const isAnswerCollapsed = computed(
  () => !props.streaming && !largeExpanded.value && combinedAnswer.value.length > props.collapseThresholdChars,
)

const renderedUserHtml = computed(() => renderMarkdown(userText.value, { fast: true }))
const renderedAnswerHtml = computed(() =>
  renderMarkdown(combinedAnswer.value, { fast: props.streaming }),
)

const hasAssistantContent = computed(() =>
  Boolean(
    combinedThought.value
    || props.turn.processItems.length > 0
    || combinedAnswer.value
    || (props.activeTools && props.activeTools.length > 0)
    || bannerStatus.value,
  ),
)

const bannerStatus = computed<AiTurnBannerStatus | null>(() => {
  if (props.turn.status === 'aborted') return 'aborted'
  if (props.turn.status === 'failed') return 'failed'
  if (props.turn.status === 'token_limit') return 'token_limit'
  if (props.turn.status === 'waiting_approval') return 'waiting_approval'
  return null
})

const hasMetrics = computed(() =>
  Boolean(
    (props.turn.ttftMs && props.turn.ttftMs > 0)
    || props.turn.totalLatencyMs > 0
    || (props.turn.totalTokens && props.turn.totalTokens > 0)
    || props.turn.promptTokens
    || props.turn.completionTokens,
  ),
)

function formatMs(ms: number): string {
  return ms < 1000 ? `${Math.round(ms)}ms` : `${(ms / 1000).toFixed(2)}s`
}

function startUserEdit() {
  editDraft.value = userText.value
  editingUser.value = true
}

function submitUserEdit() {
  const next = editDraft.value.trim()
  if (!next || !props.turn.userStepId) return
  editingUser.value = false
  emit('edit-user', props.turn.userStepId, next)
}

const copyTimers = new Set<ReturnType<typeof setTimeout>>()

async function onMarkdownClick(e: MouseEvent) {
  const target = e.target as HTMLElement | null
  const btn = target?.closest('[data-copy]') as HTMLButtonElement | null
  if (!btn) return
  const code = btn.closest('.md-code')?.querySelector('pre code')
  const text = code?.textContent || ''
  if (!text) return
  emit('copy', text)
  btn.classList.add('is-copied')
  const label = btn.querySelector('span')
  const prev = label?.textContent || '复制'
  if (label) label.textContent = '已复制'
  const t = setTimeout(() => {
    copyTimers.delete(t)
    btn.classList.remove('is-copied')
    if (label) label.textContent = prev
  }, 1400)
  copyTimers.add(t)
}

onBeforeUnmount(() => {
  for (const t of copyTimers) clearTimeout(t)
  copyTimers.clear()
})
</script>

<style scoped>
.ai-turn {
  display: flex;
  flex-direction: column;
  gap: 14px;
  content-visibility: auto;
  contain-intrinsic-size: 140px;
}

.ai-turn.is-streaming {
  content-visibility: visible;
}

.ai-turn__user-row {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
}

.ai-turn__user {
  max-width: 78%;
  min-width: 80px;
  padding: 9px 14px;
  border-radius: 16px 16px 4px 16px;
  background: var(--mc-primary-light-5);
  color: var(--mc-text-primary);
  border: 1px solid color-mix(in srgb, var(--mc-primary) 18%, transparent);
}

.ai-turn__user-actions {
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.14s ease;
}

.ai-turn__user-row:hover .ai-turn__user-actions,
.ai-turn__user-row:focus-within .ai-turn__user-actions {
  opacity: 1;
  pointer-events: auto;
}

.ai-turn__user-actions :deep(.ai-msg-actions) {
  margin-top: 0;
  padding-top: 0;
  border-top: none;
}

.ai-turn__assistant {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
}

.ai-turn__avatar {
  width: 30px;
  height: 30px;
  border-radius: 999px;
  flex-shrink: 0;
  margin-top: 1px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  border: 1px solid color-mix(in srgb, var(--mc-primary) 18%, transparent);
}

.ai-turn__avatar-img {
  width: 18px;
  height: 18px;
  object-fit: contain;
  border-radius: 4px;
  background: var(--mc-logo-plate);
  padding: 1px;
}

.ai-turn__col {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ai-turn__assistant-head {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}

.ai-turn__speaker {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.ai-turn__model-chip {
  padding: 0 6px;
  border-radius: 999px;
  background: var(--mc-fill);
  color: var(--mc-text-muted);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  line-height: 18px;
}

.ai-turn__model-chip.is-fallback {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.ai-turn__fallback-tag {
  font-size: 11px;
  color: var(--mc-warning-strong);
}

.ai-turn__live-tools {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.ai-turn__live-tool {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 9px;
  border-radius: 999px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  font-size: 11px;
  color: var(--mc-text-secondary);
}

.ai-turn__live-tool.st-running {
  border-color: var(--mc-primary-light-3);
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}

.ai-turn__live-tool.st-failed {
  border-color: var(--mc-danger);
  background: var(--mc-danger-soft);
  color: var(--mc-danger-strong);
}

.ai-turn__collapsed {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--mc-radius);
  border: 1px dashed var(--mc-border-hover);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  font-size: 12px;
}

.ai-turn__edit-area {
  width: 100%;
  min-width: 240px;
  box-sizing: border-box;
  border: 1px solid var(--mc-primary);
  border-radius: var(--mc-radius);
  padding: 8px 10px;
  font-size: 13.5px;
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  resize: vertical;
  outline: none;
}

.ai-turn__edit-foot {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.ai-turn__edit-hint {
  font-size: 11px;
  color: var(--mc-text-muted);
}

.ai-turn__edit-btns {
  display: flex;
  gap: 6px;
}

.ai-turn__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  padding-top: 2px;
  opacity: 0.72;
  transition: opacity 0.14s ease;
}

.ai-turn:hover .ai-turn__footer,
.ai-turn__footer:focus-within {
  opacity: 1;
}

.ai-turn__metrics {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 11px;
  color: var(--mc-text-muted);
  font-variant-numeric: tabular-nums;
}

.ai-turn__footer :deep(.ai-msg-actions) {
  margin-top: 0;
  padding-top: 0;
  border-top: none;
}

.ai-turn__btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-secondary);
  border-radius: var(--mc-radius-sm);
  padding: 3px 9px;
  font-size: 11.5px;
  cursor: pointer;
}

.ai-turn__btn:hover:not(:disabled) {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.ai-turn__btn.is-primary {
  border-color: var(--mc-primary);
  background: var(--mc-primary);
  color: var(--mc-btn-primary-text);
}

.ai-turn__btn:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}
</style>
