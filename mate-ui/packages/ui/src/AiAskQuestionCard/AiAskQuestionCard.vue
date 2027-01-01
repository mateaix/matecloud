<template>
  <div class="ai-ask" role="region" :aria-label="question">
    <div class="ai-ask__head">
      <span class="ai-ask__q">{{ question }}</span>
      <span v-if="multiple" class="ai-ask__tag">可多选</span>
    </div>

    <div class="ai-ask__options" :role="multiple ? 'group' : 'radiogroup'">
      <button
        v-for="opt in options"
        :key="opt"
        type="button"
        class="ai-ask__opt"
        :class="{ 'is-selected': selected.includes(opt) }"
        :aria-pressed="multiple ? selected.includes(opt) : undefined"
        @click="onSelectOption(opt)"
      >
        {{ opt }}
      </button>
    </div>

    <div v-if="allowCustom || multiple" class="ai-ask__foot">
      <el-input
        v-if="allowCustom"
        v-model="customText"
        size="small"
        placeholder="或输入补充说明..."
        class="ai-ask__input"
        @keydown.enter.prevent="submit"
      />
      <el-button
        type="primary"
        size="small"
        :disabled="!canSubmit"
        @click="submit"
      >
        确认提交
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'

const props = withDefaults(
  defineProps<{
    question: string
    options: string[]
    multiple?: boolean
    allowCustom?: boolean
  }>(),
  {
    multiple: false,
    allowCustom: false,
  },
)

const emit = defineEmits<{
  (e: 'answer', payload: string): void
  (e: 'submit', payload: string[]): void
}>()

const selected = ref<string[]>([])
const customText = ref('')

const canSubmit = computed(
  () => selected.value.length > 0 || customText.value.trim().length > 0,
)

function onSelectOption(opt: string) {
  if (!props.multiple) {
    selected.value = [opt]
    if (!props.allowCustom) {
      emit('answer', opt)
      emit('submit', [opt])
    }
    return
  }
  if (selected.value.includes(opt)) {
    selected.value = selected.value.filter((item) => item !== opt)
  } else {
    selected.value = [...selected.value, opt]
  }
}

function submit() {
  if (!canSubmit.value) return
  const out = [...selected.value]
  if (customText.value.trim()) out.push(customText.value.trim())
  emit('submit', out)
  emit('answer', out.join('、'))
}
</script>

<style scoped>
.ai-ask {
  border: 1px solid var(--mc-border);
  border-radius: var(--mc-radius-lg);
  padding: 11px 13px;
  background: var(--mc-bg-soft);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ai-ask__head {
  display: flex;
  align-items: center;
  gap: 6px;
}

.ai-ask__q {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-primary);
}

.ai-ask__tag {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 600;
}

.ai-ask__options {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.ai-ask__opt {
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-secondary);
  border-radius: var(--mc-radius);
  padding: 6px 11px;
  font-size: 12px;
  cursor: pointer;
  transition: border-color 0.14s ease, color 0.14s ease, background 0.14s ease;
}

.ai-ask__opt:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.ai-ask__opt.is-selected {
  border-color: var(--mc-primary);
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 600;
}

.ai-ask__opt:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: 1px;
}

.ai-ask__foot {
  display: flex;
  align-items: center;
  gap: 8px;
}

.ai-ask__input {
  flex: 1;
}
</style>
