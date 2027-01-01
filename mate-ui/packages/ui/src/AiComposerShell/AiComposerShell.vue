<template>
  <footer
    class="ai-comp-shell"
    :class="{ 'is-dragging': isDragging }"
    @dragenter.prevent="onDragEnter"
    @dragover.prevent="isDragging = true"
    @dragleave.prevent="onDragLeave"
    @drop.prevent="onDrop"
  >
    <slot name="queue" />
    <slot name="chips" />
    <slot name="quick-insert" />
    <slot name="body" />
    <slot name="toolbar" />

    <div v-if="isDragging" class="ai-comp-shell__drop" aria-hidden="true">
      {{ dropHint }}
    </div>
  </footer>
</template>

<script setup lang="ts">
import { ref } from 'vue'

withDefaults(
  defineProps<{
    dropHint?: string
  }>(),
  {
    dropHint: '松开以添加文本 / 代码附件',
  },
)

const emit = defineEmits<{
  (e: 'file-dropped', file: File): void
}>()

const isDragging = ref(false)
let dragDepth = 0

function onDragEnter() {
  dragDepth += 1
  isDragging.value = true
}

function onDragLeave() {
  dragDepth = Math.max(0, dragDepth - 1)
  if (dragDepth === 0) isDragging.value = false
}

function onDrop(e: DragEvent) {
  dragDepth = 0
  isDragging.value = false
  const file = e.dataTransfer?.files?.[0]
  if (file) emit('file-dropped', file)
}
</script>

<style scoped>
.ai-comp-shell {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 9px 14px 12px;
  border-top: 1px solid var(--mc-divider-regular);
  background: var(--mc-bg-elevated);
  transition: border-color 0.15s ease, background 0.15s ease;
}

.ai-comp-shell.is-dragging {
  border-top-color: var(--mc-primary);
  background: color-mix(in srgb, var(--mc-primary-light-5) 60%, var(--mc-bg-elevated));
}

.ai-comp-shell__drop {
  position: absolute;
  inset: 6px;
  border-radius: var(--mc-radius-lg);
  border: 2px dashed var(--mc-primary);
  background: color-mix(in srgb, var(--mc-primary-light-5) 90%, transparent);
  color: var(--mc-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 600;
  pointer-events: none;
  z-index: 10;
}
</style>
