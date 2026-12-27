<template>
  <div v-if="visible && items.length > 0" class="ai-mention-menu" role="listbox">
    <div class="amm-head">
      <span class="amm-title">{{ trigger === '/' ? '快捷指令与技能' : '提及专家或团队成员' }}</span>
      <span v-if="query" class="amm-query">{{ trigger }}{{ query }}</span>
    </div>
    <div class="amm-list">
      <template v-for="(item, idx) in items" :key="item.key">
        <div
          v-if="item.group && (idx === 0 || items[idx - 1].group !== item.group)"
          class="amm-group"
        >
          {{ item.group }}
        </div>
        <button
          type="button"
          class="amm-row"
          :class="{ active: idx === activeIndex }"
          role="option"
          :aria-selected="idx === activeIndex"
          @mouseenter="emit('hover', idx)"
          @mousedown.prevent="emit('select', item)"
        >
          <span class="amm-label">{{ item.label }}</span>
          <span v-if="item.badge" class="amm-badge">{{ item.badge }}</span>
          <span v-if="item.description" class="amm-desc">{{ item.description }}</span>
        </button>
      </template>
    </div>
    <div class="amm-foot">↑↓ 选择 · Enter 插入 · Esc 关闭</div>
  </div>
</template>

<script setup lang="ts">
export interface AiMentionItem {
  key: string
  label: string
  insert: string
  description?: string
  group?: string
  badge?: string
}

defineProps<{
  visible: boolean
  trigger: '/' | '@'
  query?: string
  items: AiMentionItem[]
  activeIndex: number
}>()

const emit = defineEmits<{
  (e: 'select', item: AiMentionItem): void
  (e: 'hover', index: number): void
}>()
</script>

<style scoped>
.ai-mention-menu {
  position: absolute;
  left: 0;
  right: 0;
  bottom: calc(100% + 6px);
  z-index: 40;
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  background: var(--mc-bg-elevated, #ffffff);
  box-shadow: var(--mc-shadow-lg, 0 12px 16px -4px rgba(16, 24, 40, 0.08));
  overflow: hidden;
  max-width: 520px;
}
.amm-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 10px;
  border-bottom: 1px solid var(--mc-divider-subtle, rgb(16 24 40 / 0.04));
  background: var(--mc-bg-soft, #f9fafb);
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.amm-query {
  font-family: 'SF Mono', 'JetBrains Mono', ui-monospace, monospace;
  color: var(--mc-primary, #155aef);
}
.amm-list {
  max-height: 240px;
  overflow-y: auto;
  padding: 4px;
}
.amm-group {
  font-size: 10.5px;
  font-weight: 600;
  color: var(--mc-text-muted, #676f83);
  padding: 5px 8px 3px;
}
.amm-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  border: 0;
  border-radius: 7px;
  padding: 6px 9px;
  background: transparent;
  color: var(--mc-text-primary, #101828);
  text-align: left;
  cursor: pointer;
  font-size: 12.5px;
}
.amm-row.active,
.amm-row:hover {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.amm-label {
  font-family: 'SF Mono', 'JetBrains Mono', ui-monospace, monospace;
  font-weight: 600;
  white-space: nowrap;
}
.amm-badge {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border: 1px solid var(--mc-border, #eaecf0);
  white-space: nowrap;
}
.amm-desc {
  flex: 1;
  min-width: 0;
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.amm-foot {
  padding: 4px 10px;
  border-top: 1px solid var(--mc-divider-subtle, rgb(16 24 40 / 0.04));
  background: var(--mc-bg-soft, #f9fafb);
  font-size: 10.5px;
  color: var(--mc-text-muted, #676f83);
}
</style>
