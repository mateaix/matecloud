<template>
  <header class="ai-chat-header">
    <div class="ai-chat-header__left">
      <slot name="prefix" />

      <div class="ai-chat-header__title-group">
        <input
          v-if="editing"
          ref="inputRef"
          v-model="draftTitle"
          type="text"
          class="ai-chat-header__input"
          aria-label="编辑会话标题"
          @blur="commitEdit"
          @compositionstart="composing = true"
          @compositionend="composing = false"
          @keydown="onInputKeydown"
        />
        <template v-else>
          <h1 class="ai-chat-header__title" :title="title">{{ title }}</h1>
          <button
            v-if="editable"
            type="button"
            class="ai-chat-header__edit-btn"
            aria-label="重命名会话"
            title="重命名会话"
            @click="startEdit"
          >
            <Pencil :size="13" />
          </button>
        </template>

        <span v-if="status" class="ai-chat-header__status" :class="`tone-${statusTone}`">
          {{ status }}
        </span>
        <slot name="badges" />
      </div>

      <span v-if="subtitle" class="ai-chat-header__sub">{{ subtitle }}</span>
    </div>

    <div class="ai-chat-header__right">
      <slot name="actions" />
      <button
        v-if="showDockToggle"
        type="button"
        class="ai-chat-header__icon-btn"
        :class="{ 'is-active': dockOpen }"
        :title="dockOpen ? '收起侧栏' : '展开侧栏'"
        :aria-label="dockOpen ? '收起侧栏' : '展开侧栏'"
        :aria-expanded="dockOpen"
        @click="emit('toggle-dock')"
      >
        <PanelRightClose v-if="dockOpen" :size="15" />
        <PanelRightOpen v-else :size="15" />
      </button>
    </div>
  </header>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { PanelRightClose, PanelRightOpen, Pencil } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    title: string
    status?: string
    statusTone?: 'primary' | 'success' | 'warning' | 'danger' | 'neutral'
    subtitle?: string
    editable?: boolean
    dockOpen?: boolean
    showDockToggle?: boolean
  }>(),
  {
    statusTone: 'primary',
    editable: false,
    dockOpen: false,
    showDockToggle: true,
  },
)

const emit = defineEmits<{
  (e: 'rename', newTitle: string): void
  (e: 'toggle-dock'): void
}>()

const editing = ref(false)
const composing = ref(false)
const draftTitle = ref(props.title)
const inputRef = ref<HTMLInputElement | null>(null)

watch(
  () => props.title,
  (val) => {
    if (!editing.value) draftTitle.value = val
  },
)

function startEdit() {
  draftTitle.value = props.title
  editing.value = true
  void nextTick(() => {
    inputRef.value?.focus()
    inputRef.value?.select()
  })
}

function commitEdit() {
  if (!editing.value) return
  const next = draftTitle.value.trim()
  editing.value = false
  if (next && next !== props.title) {
    emit('rename', next)
  } else {
    draftTitle.value = props.title
  }
}

function onInputKeydown(e: KeyboardEvent) {
  if (composing.value || e.isComposing) return
  if (e.key === 'Enter') {
    e.preventDefault()
    commitEdit()
  } else if (e.key === 'Escape') {
    e.preventDefault()
    draftTitle.value = props.title
    editing.value = false
  }
}
</script>

<style scoped>
.ai-chat-header {
  height: 48px;
  min-height: 48px;
  flex-shrink: 0;
  padding: 0 14px 0 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--mc-divider-regular);
  background: var(--mc-bg-elevated);
}

.ai-chat-header__left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.ai-chat-header__title-group {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  flex: 1;
}

.ai-chat-header__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.3;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 340px;
}

.ai-chat-header__input {
  width: min(320px, 100%);
  height: 28px;
  padding: 0 9px;
  border-radius: var(--mc-radius-sm);
  border: 1px solid var(--mc-primary);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-primary);
  font-size: 13.5px;
  font-weight: 500;
  outline: none;
  box-shadow: 0 0 0 3px var(--mc-field-ring);
}

.ai-chat-header__edit-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: none;
  border-radius: var(--mc-radius-sm);
  background: transparent;
  color: var(--mc-text-muted);
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.14s ease, background 0.14s ease, color 0.14s ease;
  flex-shrink: 0;
}

.ai-chat-header__title-group:hover .ai-chat-header__edit-btn,
.ai-chat-header__edit-btn:focus-visible {
  opacity: 1;
}

.ai-chat-header__edit-btn:hover {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.ai-chat-header__status {
  font-size: 10.5px;
  font-weight: 600;
  padding: 1px 7px;
  border-radius: 999px;
  flex-shrink: 0;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
}

.ai-chat-header__status.tone-success {
  background: var(--mc-success-soft);
  color: var(--mc-success-strong);
}

.ai-chat-header__status.tone-warning {
  background: var(--mc-warning-soft);
  color: var(--mc-warning-strong);
}

.ai-chat-header__status.tone-danger {
  background: var(--mc-danger-soft);
  color: var(--mc-danger-strong);
}

.ai-chat-header__status.tone-neutral {
  background: var(--mc-fill);
  color: var(--mc-text-secondary);
}

.ai-chat-header__sub {
  font-size: 12px;
  color: var(--mc-text-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-chat-header__right {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.ai-chat-header__icon-btn {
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
  transition: background 0.14s ease, color 0.14s ease;
}

.ai-chat-header__icon-btn:hover,
.ai-chat-header__icon-btn.is-active {
  background: var(--mc-state-hover);
  color: var(--mc-text-primary);
}

.ai-chat-header__icon-btn.is-active {
  color: var(--mc-primary);
}

.ai-chat-header__icon-btn:focus-visible,
.ai-chat-header__edit-btn:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: -1px;
}
</style>
