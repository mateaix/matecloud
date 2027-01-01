<template>
  <div class="ai-comp-body">
    <!-- Attachments preview strip -->
    <div v-if="attachments.length" class="ai-comp-body__atts">
      <div
        v-for="(att, idx) in attachments"
        :key="att.id || `${att.name}-${idx}`"
        class="ai-comp-body__att"
      >
        <FileText :size="13" class="ai-comp-body__att-ico" />
        <span class="ai-comp-body__att-meta">
          <span class="ai-comp-body__att-name">{{ att.name }}</span>
          <span v-if="att.sizeBytes" class="ai-comp-body__att-size">{{ formatSize(att.sizeBytes) }}</span>
        </span>
        <button
          type="button"
          class="ai-comp-body__att-x"
          aria-label="移除附件"
          @click="emit('remove-attachment', idx)"
        >
          <X :size="11" />
        </button>
      </div>
    </div>

    <!-- Frameless textarea with slash / @mention autocomplete -->
    <div class="ai-comp-body__input-wrap">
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
        :value="modelValue"
        :placeholder="computedPlaceholder"
        :disabled="disabled"
        class="ai-comp-body__textarea"
        :class="{ 'has-slash-badge': isSlashMode }"
        rows="1"
        @input="onInput"
        @compositionstart="isComposing = true"
        @compositionend="onCompositionEnd"
        @keydown="onKeydown"
        @paste="onPaste"
        @blur="onBlur"
      />

      <span v-if="isSlashMode" class="ai-comp-body__slash-badge" aria-hidden="true">
        /slash
      </span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { FileText, X } from 'lucide-vue-next'
import AiSlashMentionMenu, { type AiMentionItem } from '../AiSlashMentionMenu/AiSlashMentionMenu.vue'

export interface AiComposerAttachment {
  id: string
  name: string
  sizeBytes?: number
  snippet?: string
}

export interface AiSlashOption {
  token: string
  insert: string
  desc?: string
  group?: string
  badge?: string
}

const props = withDefaults(
  defineProps<{
    modelValue: string
    placeholder?: string
    disabled?: boolean
    busy?: boolean
    attachments?: AiComposerAttachment[]
    slashOptions?: AiSlashOption[]
    mentionTargets?: string[]
  }>(),
  {
    placeholder: '发消息、输入 / 调用指令或 @ 点名成员…',
    disabled: false,
    busy: false,
    attachments: () => [],
    slashOptions: () => [],
    mentionTargets: () => [],
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'submit'): void
  (e: 'stop'): void
  (e: 'file-pasted', file: File): void
  (e: 'remove-attachment', idx: number): void
}>()

const textareaRef = ref<HTMLTextAreaElement | null>(null)
const isComposing = ref(false)
const menuOpen = ref(false)
const menuTrigger = ref<'/' | '@'>('/')
const menuQuery = ref('')
const menuActiveIndex = ref(0)
const tokenStart = ref(0)
let blurTimer: ReturnType<typeof setTimeout> | null = null

const computedPlaceholder = computed(() =>
  props.busy ? '继续输入以排队下一条消息…' : props.placeholder,
)

const isSlashMode = computed(() => /^\/[^\s]*/.test(props.modelValue.trimStart()))

const menuItems = computed<AiMentionItem[]>(() => {
  const q = menuQuery.value.toLowerCase()
  if (menuTrigger.value === '/') {
    return props.slashOptions
      .filter((c) => !q || c.token.toLowerCase().includes(q) || (c.desc || '').toLowerCase().includes(q))
      .map((c) => ({
        key: `slash-${c.token}`,
        label: c.token,
        insert: c.insert,
        description: c.desc || '快捷指令',
        group: c.group || '内置指令',
        badge: c.badge,
      }))
      .slice(0, 14)
  }
  return props.mentionTargets
    .filter((m) => !q || m.toLowerCase().includes(q))
    .map((m) => ({
      key: `at-${m}`,
      label: `@${m}`,
      insert: `@${m} `,
      description: '点名协同',
      group: '成员与专家',
    }))
    .slice(0, 12)
})

function autoResize() {
  const el = textareaRef.value
  if (!el) return
  el.style.height = 'auto'
  const minHeight = 44
  const maxHeight = 160
  el.style.height = `${Math.max(minHeight, Math.min(maxHeight, el.scrollHeight))}px`
}

watch(
  () => props.modelValue,
  () => {
    void nextTick(autoResize)
  },
)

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
  emit('update:modelValue', el.value)
  autoResize()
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
  const caret = el?.selectionStart ?? props.modelValue.length
  const next = props.modelValue.slice(0, tokenStart.value) + item.insert + props.modelValue.slice(caret)
  emit('update:modelValue', next)
  menuOpen.value = false
  void nextTick(() => {
    if (el) {
      const pos = tokenStart.value + item.insert.length
      el.focus()
      el.setSelectionRange(pos, pos)
      autoResize()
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
  if (e.key === 'Escape' && props.busy) {
    e.preventDefault()
    emit('stop')
    return
  }
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    emit('submit')
  }
}

function onPaste(e: ClipboardEvent) {
  const files = e.clipboardData?.files
  if (files && files.length > 0) {
    e.preventDefault()
    emit('file-pasted', files[0])
  }
}

function onBlur() {
  if (blurTimer) clearTimeout(blurTimer)
  blurTimer = setTimeout(() => {
    menuOpen.value = false
    blurTimer = null
  }, 120)
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes}B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)}KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)}MB`
}

onBeforeUnmount(() => {
  if (blurTimer) clearTimeout(blurTimer)
})

defineExpose({
  focus: () => textareaRef.value?.focus(),
})
</script>

<style scoped>
.ai-comp-body {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ai-comp-body__atts {
  display: flex;
  flex-wrap: nowrap;
  gap: 6px;
  overflow-x: auto;
  padding-bottom: 2px;
}

.ai-comp-body__att {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  max-width: 220px;
  padding: 5px 8px;
  border-radius: var(--mc-radius);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-primary);
  flex-shrink: 0;
}

.ai-comp-body__att-ico {
  color: var(--mc-text-muted);
  flex-shrink: 0;
}

.ai-comp-body__att-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.ai-comp-body__att-name {
  font-size: 12px;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-comp-body__att-size {
  font-size: 10.5px;
  color: var(--mc-text-muted);
}

.ai-comp-body__att-x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border: none;
  border-radius: 999px;
  background: var(--mc-fill);
  color: var(--mc-text-muted);
  cursor: pointer;
  flex-shrink: 0;
}

.ai-comp-body__att-x:hover {
  background: var(--mc-state-active);
  color: var(--mc-danger);
}

.ai-comp-body__input-wrap {
  position: relative;
}

.ai-comp-body__textarea {
  width: 100%;
  box-sizing: border-box;
  border: none;
  background: transparent;
  padding: 4px 4px 2px;
  font-family: inherit;
  font-size: 14px;
  line-height: 1.6;
  resize: none;
  outline: none;
  min-height: 44px;
  max-height: 160px;
  overflow-y: auto;
  color: var(--mc-text-primary);
}

.ai-comp-body__textarea.has-slash-badge {
  padding-right: 54px;
}

.ai-comp-body__textarea::placeholder {
  color: var(--mc-text-disabled);
}

.ai-comp-body__slash-badge {
  position: absolute;
  top: 4px;
  right: 4px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: var(--mc-radius-sm);
  background: var(--mc-fill);
  color: var(--mc-text-secondary);
  pointer-events: none;
}
</style>
