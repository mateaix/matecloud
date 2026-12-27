<template>
  <div class="ai-memory-card" :class="{ 'is-pinned': memory.pinned === 1 }">
    <div class="amc-head">
      <div class="amc-title-row">
        <span class="amc-tier" :class="`tier-${memory.tier.toLowerCase()}`">{{ tierLabel }}</span>
        <strong class="amc-title">{{ memory.title }}</strong>
      </div>
      <span class="amc-imp" title="重要度">★ {{ memory.importance }}/10</span>
    </div>

    <p class="amc-content">{{ memory.content }}</p>

    <div class="amc-meta">
      <span class="amc-agent">{{ memory.agentCode || '*' }}</span>
      <span class="amc-recall">召回 {{ memory.recallCount || 0 }} 次</span>
      <span v-for="tag in parsedTags" :key="tag" class="amc-tag">#{{ tag }}</span>
    </div>

    <div v-if="!readonly" class="amc-foot">
      <el-button size="small" link :type="memory.pinned === 1 ? 'warning' : 'primary'" @click="emit('pin', memory)">
        <Pin :size="12" /> {{ memory.pinned === 1 ? '取消置顶' : '置顶' }}
      </el-button>
      <el-button v-if="!isBuiltIn" size="small" link @click="emit('edit', memory)">
        <Pencil :size="12" /> 编辑
      </el-button>
      <el-popconfirm
        v-if="!isBuiltIn"
        title="确认删除这条记忆？"
        confirm-button-text="删除"
        cancel-button-text="取消"
        @confirm="emit('delete', memory)"
      >
        <template #reference>
          <el-button size="small" link type="danger">
            <Trash2 :size="12" /> 删除
          </el-button>
        </template>
      </el-popconfirm>
      <span v-if="isBuiltIn" class="amc-builtin">内置</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Pencil, Pin, Trash2 } from 'lucide-vue-next'

export interface AiMemoryCardItem {
  id: string
  tenantId?: string
  agentCode: string
  tier: string
  title: string
  content: string
  tags?: string
  importance: number
  recallCount?: number
  pinned?: number
}

const props = defineProps<{
  memory: AiMemoryCardItem
  readonly?: boolean
}>()

const emit = defineEmits<{
  (e: 'pin', memory: AiMemoryCardItem): void
  (e: 'edit', memory: AiMemoryCardItem): void
  (e: 'delete', memory: AiMemoryCardItem): void
}>()

const isBuiltIn = computed(() => props.memory.tenantId === '0')

const tierLabel = computed(() => {
  switch ((props.memory.tier || '').toUpperCase()) {
    case 'PROCEDURAL': return '规程'
    case 'EPISODIC': return '事件'
    default: return '语义'
  }
})

const parsedTags = computed(() =>
  (props.memory.tags || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
    .slice(0, 4),
)
</script>

<style scoped>
.ai-memory-card {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 11px 12px;
  background: var(--mc-bg-elevated, #ffffff);
  display: flex;
  flex-direction: column;
  gap: 7px;
}
.ai-memory-card.is-pinned {
  border-color: color-mix(in srgb, var(--mc-warning, #f79009) 45%, var(--mc-border, #eaecf0));
  background: color-mix(in srgb, var(--mc-warning-soft, #fffaeb) 45%, var(--mc-bg-elevated, #ffffff));
}
.amc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.amc-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex: 1;
}
.amc-tier {
  font-size: 10px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 4px;
  white-space: nowrap;
}
.tier-semantic {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.tier-procedural {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
}
.tier-episodic {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
}
.amc-title {
  font-size: 13px;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.amc-imp {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-warning-strong, #b54708);
  white-space: nowrap;
}
.amc-content {
  margin: 0;
  font-size: 12px;
  line-height: 1.55;
  color: var(--mc-text-secondary, #354052);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.amc-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.amc-agent {
  font-family: ui-monospace, monospace;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
}
.amc-tag {
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
}
.amc-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--mc-divider-regular, rgb(16 24 40 / 0.08));
}
.amc-builtin {
  margin-left: auto;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
</style>
