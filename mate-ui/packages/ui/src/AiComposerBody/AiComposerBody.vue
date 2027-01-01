<template>
  <div class="ai-comp-body">
    <!-- Attachments preview strip -->
    <div v-if="attachments.length" class="ai-comp-body__atts">
      <span v-for="(att, idx) in attachments" :key="att.id || `${att.name}-${idx}`" class="ai-comp-body__att">
        <Paperclip :size="11" />
        <span class="ai-comp-body__att-name">{{ att.name }}</span>
        <span v-if="att.sizeBytes" class="ai-comp-body__att-size">{{ formatSize(att.sizeBytes) }}</span>
        <button
          type="button"
          class="ai-comp-body__att-x"
          aria-label="移除附件"
          @click="emit('remove-attachment', idx)"
        >
          ×
        </button>
      </span>
    </div>

    <!-- Slash / @mention popup -->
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
        :placeholder="placeholder"
        :disabled="disabled"
        class="ai-comp-body__textarea"
        rows="2"
        @input="onInput"
        @compositionstart="isComposing = true"
        @compositionend="onCompositionEnd"
        @keydown="onKeydown"
        @paste="onPaste"
        @blur="onBlur"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { Paperclip } from 'lucide-vue-next'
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
    placeholder: '输入消息（支持 / 指令、@ 成员、拖拽或粘贴文本附件，Enter 发送 / Shift+Enter 换行）…',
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
  const maxHeight = 168
  const minHeight = 52
  const next = Math.max(minHeight, Math.min(maxHeight, el.scrollHeight))
  el.style.height = `${next}px`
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
  flex-wrap: wrap;
  gap: 5px;
}

.ai-comp-body__att {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--mc-warning-soft);
  border: 1px solid color-mix(in srgb, var(--mc-warning) 28%, var(--mc-border));
  color: var(--mc-warning-strong);
  font-size: 11px;
}

.ai-comp-body__att-name {
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-comp-body__att-size {
  font-size: 10px;
  opacity: 0.78;
}

.ai-comp-body__att-x {
  border: none;
  background: transparent;
  color: inherit;
  cursor: pointer;
  padding: 0 2px;
  font-size: 13px;
  line-height: 1;
}

.ai-comp-body__input-wrap {
  position: relative;
}

.ai-comp-body__textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius-lg);
  padding: 9px 12px;
  font-size: 13px;
  line-height: 1.5;
  resize: none;
  outline: none;
  min-height: 52px;
  max-height: 168px;
  overflow-y: auto;
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.ai-comp-body__textarea::placeholder {
  color: var(--mc-text-disabled);
}

.ai-comp-body__textarea:focus {
  border-color: var(--mc-primary);
  box-shadow: 0 0 0 3px var(--mc-field-ring);
}
</style>
