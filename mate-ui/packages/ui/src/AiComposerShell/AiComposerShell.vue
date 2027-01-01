<template>
  <footer
    class="ai-comp-dock"
    @dragenter.prevent="onDragEnter"
    @dragover.prevent="isDragging = true"
    @dragleave.prevent="onDragLeave"
    @drop.prevent="onDrop"
  >
    <div class="ai-comp-card" :class="{ 'is-dragging': isDragging }">
      <div v-if="$slots.queue" class="ai-comp-card__queue">
        <slot name="queue" />
      </div>

      <div v-if="$slots.preview || $slots.chips" class="ai-comp-card__preview">
        <slot name="preview" />
        <slot name="chips" />
      </div>

      <div class="ai-comp-card__body">
        <slot name="body" />
      </div>

      <div class="ai-comp-card__toolbar">
        <slot name="toolbar" />
      </div>

      <div v-if="isDragging" class="ai-comp-card__drop" aria-hidden="true">
        {{ dropHint }}
      </div>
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
    dropHint: '松手以添加文本 / 代码附件',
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
.ai-comp-dock {
  flex-shrink: 0;
  width: 100%;
  box-sizing: border-box;
  padding: 6px 20px 14px;
  background: var(--mc-bg-elevated);
}

.ai-comp-card {
  position: relative;
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px 9px;
  border-radius: var(--mc-radius-xl);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  box-shadow: var(--mc-shadow-md);
  transition: border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease;
}

.ai-comp-card:hover {
  border-color: var(--mc-border-hover);
}

.ai-comp-card:focus-within {
  border-color: var(--mc-primary-light-3);
  box-shadow: var(--mc-shadow-md), 0 0 0 3px var(--mc-field-ring);
}

.ai-comp-card.is-dragging {
  border-color: var(--mc-primary);
  background: color-mix(in srgb, var(--mc-primary-light-5) 50%, var(--mc-bg-elevated));
  transform: scale(1.004);
}

.ai-comp-card__queue {
  margin: -10px -12px 4px;
  overflow: hidden;
  border-radius: var(--mc-radius-xl) var(--mc-radius-xl) 0 0;
}

.ai-comp-card__queue :deep(.ai-queue) {
  border-radius: 0;
  border-top: none;
  border-left: none;
  border-right: none;
}

.ai-comp-card__preview {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 6px;
  overflow-x: auto;
  padding-bottom: 2px;
}

.ai-comp-card__preview:empty {
  display: none;
}

.ai-comp-card__body {
  min-width: 0;
}

.ai-comp-card__toolbar {
  padding-top: 2px;
}

.ai-comp-card__drop {
  position: absolute;
  inset: 0;
  border-radius: inherit;
  border: 2px dashed var(--mc-primary);
  background: color-mix(in srgb, var(--mc-primary-light-5) 92%, transparent);
  color: var(--mc-primary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 600;
  pointer-events: none;
  z-index: 10;
}

@media (max-width: 720px) {
  .ai-comp-dock {
    padding: 6px 12px 10px;
  }

  .ai-comp-card {
    padding: 8px 10px;
    border-radius: var(--mc-radius-lg);
  }
}
</style>
