<template>
  <div class="ask-card">
    <div class="ask-q">{{ question }}</div>
    <div class="ask-options">
      <button
        v-for="opt in options"
        :key="opt"
        type="button"
        class="ask-option"
        @click="emit('answer', opt)"
      >
        {{ opt }}
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{
  question: string
  options: string[]
}>()

const emit = defineEmits<{
  (e: 'answer', option: string): void
}>()
</script>

<style scoped>
.ask-card {
  border: 1px solid var(--mc-border, #e2e8f0);
  border-radius: 10px;
  padding: 12px 14px;
  background: var(--mc-surface, #fff);
  margin: 8px 0;
}
.ask-q { font-size: 13px; font-weight: 600; margin-bottom: 8px; }
.ask-options { display: flex; flex-wrap: wrap; gap: 8px; }
.ask-option {
  border: 1px solid var(--mc-border, #cbd5e1);
  background: var(--mc-surface-muted, #f8fafc);
  border-radius: 8px;
  padding: 6px 12px;
  font-size: 12px;
  cursor: pointer;
}
.ask-option:hover { border-color: #2563eb; color: #2563eb; }
</style>
