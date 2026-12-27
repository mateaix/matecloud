<template>
  <div class="msg-bubble" :class="{ 'is-user': role === 'user' }">
    <div class="msg-speaker">{{ speaker }}</div>

    <template v-if="editing">
      <textarea
        v-model="editText"
        class="edit-textarea"
        rows="3"
        @keydown.enter.ctrl.prevent="submitEdit"
      />
      <div class="edit-foot">
        <span class="edit-hint">保存将从此处分叉新会话并重发，保留原历史记录</span>
        <div class="edit-btns">
          <el-button size="small" @click="editing = false">取消</el-button>
          <el-button size="small" type="primary" :loading="busy" @click="submitEdit">保存并重发</el-button>
        </div>
      </div>
    </template>
    <template v-else>
      <div class="msg-text markdown-body" v-html="renderedHtml" />
      <AiMessageActions
        :role="role"
        :model-label="modelLabel"
        :provider-logo="providerLogo"
        :tokens="tokens"
        :latency-ms="latencyMs"
        :is-fallback="isFallback"
        :busy="busy"
        @copy="emit('copy', content)"
        @edit="startEdit"
        @regenerate="emit('regenerate')"
        @fork="emit('fork', stepId)"
        @save-memory="emit('save-memory', content)"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { AiMessageActions, renderMarkdown } from '@matecloud/ui'

const props = defineProps<{
  stepId: string
  role: 'user' | 'assistant'
  speaker: string
  content: string
  modelLabel?: string
  providerLogo?: string
  tokens?: number
  latencyMs?: number
  isFallback?: boolean
  busy?: boolean
}>()

const emit = defineEmits<{
  (e: 'copy', content: string): void
  (e: 'edit-submit', stepId: string, newText: string): void
  (e: 'regenerate'): void
  (e: 'fork', stepId: string): void
  (e: 'save-memory', content: string): void
}>()

const editing = ref(false)
const editText = ref('')

const renderedHtml = computed(() => renderMarkdown(props.content))

function startEdit() {
  editText.value = props.content
  editing.value = true
}

function submitEdit() {
  const next = editText.value.trim()
  if (!next) return
  editing.value = false
  emit('edit-submit', props.stepId, next)
}
</script>

<style scoped>
.msg-bubble {
  border-radius: 10px;
  padding: 10px 14px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
}
.msg-bubble.is-user {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 28%, var(--mc-border, #eaecf0));
  align-self: flex-end;
  max-width: 82%;
  min-width: 240px;
}
.msg-speaker {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted, #676f83);
  margin-bottom: 4px;
}
.msg-text {
  font-size: 13px;
  line-height: 1.62;
  color: var(--mc-text-primary, #101828);
}
.edit-textarea {
  width: 100%;
  box-sizing: border-box;
  border: 1px solid var(--mc-primary, #155aef);
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 13px;
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-primary, #101828);
  resize: vertical;
  outline: none;
}
.edit-foot {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}
.edit-hint {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.edit-btns {
  display: flex;
  gap: 6px;
}
</style>
