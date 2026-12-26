<template>
  <div class="plan-card">
    <header class="plan-header">
      <div class="plan-title-row">
        <ClipboardCheck :size="16" class="plan-icon" />
        <span class="plan-title">执行计划已就绪</span>
        <span class="plan-badge">{{ waiting ? '等待批准' : '已确认' }}</span>
      </div>
    </header>
    <div class="plan-body markdown-body" v-html="rendered" />
    <footer v-if="waiting" class="plan-actions">
      <el-button type="primary" size="small" :loading="busy" @click="emit('approve')">
        批准并执行
      </el-button>
      <el-button size="small" @click="emit('revise')">
        补充约束
      </el-button>
    </footer>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { ClipboardCheck } from 'lucide-vue-next'
import { renderMarkdown } from '@matecloud/ui'

const props = defineProps<{
  markdown: string
  waiting: boolean
  busy?: boolean
}>()

const emit = defineEmits<{
  (e: 'approve'): void
  (e: 'revise'): void
}>()

const rendered = computed(() => renderMarkdown(props.markdown || ''))
</script>

<style scoped>
.plan-card {
  border: 1px solid #3b82f6;
  border-left-width: 4px;
  border-radius: 10px;
  background: rgb(239 246 255 / 0.65);
  padding: 12px 14px;
  margin: 8px 0;
}
.plan-header { margin-bottom: 8px; }
.plan-title-row { display: flex; align-items: center; gap: 6px; }
.plan-icon { color: #2563eb; }
.plan-title { font-weight: 600; font-size: 13px; color: var(--mc-text-primary, #0f172a); }
.plan-badge {
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 999px;
  background: rgb(37 99 235 / 0.12);
  color: #1d4ed8;
  font-weight: 600;
}
.plan-body { font-size: 13px; line-height: 1.6; color: var(--mc-text-primary, #1e293b); }
.plan-actions { margin-top: 10px; display: flex; gap: 8px; }
</style>
