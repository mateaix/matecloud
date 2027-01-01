<template>
  <div class="ai-session-list">
    <div v-if="searchable" class="ai-session-list__search">
      <el-input
        :model-value="query"
        size="small"
        clearable
        :placeholder="searchPlaceholder"
        @update:model-value="(val: string) => emit('update:query', val || '')"
      />
    </div>

    <div class="ai-session-list__scroll">
      <template v-for="group in groupedItems" :key="group.key">
        <div class="ai-session-list__group-label">{{ group.label }}</div>

        <div
          v-for="item in group.items"
          :key="item.id"
          class="ai-session-list__row"
          :class="{ 'is-active': activeId === item.id, 'is-pinned': item.pinned }"
          role="button"
          tabindex="0"
          :aria-current="activeId === item.id ? 'true' : undefined"
          @click="emit('select', item)"
          @keydown.enter.prevent="emit('select', item)"
          @keydown.space.prevent="emit('select', item)"
        >
          <div class="ai-session-list__top">
            <AiStatusDot
              v-if="item.status === 'WAITING_APPROVAL' || item.status === 'RUNNING' || item.status === 'PLANNING'"
              :state="item.status === 'WAITING_APPROVAL' ? 'pending' : 'streaming'"
            />
            <Pin v-if="item.pinned" :size="11" class="ai-session-list__pin-ico" />
            <span class="ai-session-list__title" :title="item.title">{{ item.title }}</span>
            <span v-if="item.unreadCount && item.unreadCount > 0" class="ai-session-list__unread">
              {{ item.unreadCount > 99 ? '99+' : item.unreadCount }}
            </span>

            <div class="ai-session-list__actions" @click.stop>
              <button
                type="button"
                class="ai-session-list__act"
                :title="item.pinned ? '取消置顶' : '置顶会话'"
                :aria-label="item.pinned ? '取消置顶' : '置顶会话'"
                @click="emit('pin', item)"
              >
                <Pin :size="11" />
              </button>
              <button
                type="button"
                class="ai-session-list__act"
                title="重命名"
                aria-label="重命名会话"
                @click="emit('rename', item)"
              >
                <Pencil :size="11" />
              </button>
              <button
                type="button"
                class="ai-session-list__act"
                title="创建分支"
                aria-label="创建会话分支"
                @click="emit('fork', item)"
              >
                <GitBranch :size="11" />
              </button>
              <button
                type="button"
                class="ai-session-list__act"
                title="导出 Markdown"
                aria-label="导出会话"
                @click="emit('export', item)"
              >
                <Download :size="11" />
              </button>
              <button
                type="button"
                class="ai-session-list__act is-danger"
                title="删除会话"
                aria-label="删除会话"
                @click="emit('delete', item)"
              >
                <Trash2 :size="11" />
              </button>
            </div>
          </div>

          <div v-if="item.meta" class="ai-session-list__meta">{{ item.meta }}</div>
        </div>
      </template>

      <div v-if="!groupedItems.length" class="ai-session-list__empty">
        {{ emptyText }}
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Download, GitBranch, Pencil, Pin, Trash2 } from 'lucide-vue-next'
import AiStatusDot from '../AiStatusDot/AiStatusDot.vue'

export interface AiSessionGroupEntry {
  id: string
  title: string
  meta?: string
  status?: string
  createdAt?: string
  pinned?: boolean
  unreadCount?: number
}

const props = withDefaults(
  defineProps<{
    items: AiSessionGroupEntry[]
    activeId?: string
    query?: string
    searchable?: boolean
    searchPlaceholder?: string
    emptyText?: string
  }>(),
  {
    query: '',
    searchable: true,
    searchPlaceholder: '搜索会话...',
    emptyText: '暂无匹配会话',
  },
)

const emit = defineEmits<{
  (e: 'update:query', value: string): void
  (e: 'select', item: AiSessionGroupEntry): void
  (e: 'pin', item: AiSessionGroupEntry): void
  (e: 'rename', item: AiSessionGroupEntry): void
  (e: 'fork', item: AiSessionGroupEntry): void
  (e: 'export', item: AiSessionGroupEntry): void
  (e: 'delete', item: AiSessionGroupEntry): void
}>()

const filteredItems = computed(() => {
  const q = props.query.trim().toLowerCase()
  if (!q) return props.items
  return props.items.filter(
    (it) =>
      (it.title || '').toLowerCase().includes(q)
      || (it.meta || '').toLowerCase().includes(q),
  )
})

const groupedItems = computed(() => {
  const now = Date.now()
  const dayMs = 86_400_000
  const pinned: AiSessionGroupEntry[] = []
  const today: AiSessionGroupEntry[] = []
  const week: AiSessionGroupEntry[] = []
  const earlier: AiSessionGroupEntry[] = []

  for (const item of filteredItems.value) {
    if (item.pinned) {
      pinned.push(item)
      continue
    }
    const ts = item.createdAt ? new Date(item.createdAt).getTime() : now
    const diff = now - ts
    if (!Number.isFinite(diff) || diff < dayMs) today.push(item)
    else if (diff < 7 * dayMs) week.push(item)
    else earlier.push(item)
  }

  const out: Array<{ key: string; label: string; items: AiSessionGroupEntry[] }> = []
  if (pinned.length) out.push({ key: 'pinned', label: '已置顶', items: pinned })
  if (today.length) out.push({ key: 'today', label: '今天', items: today })
  if (week.length) out.push({ key: 'week', label: '近 7 天', items: week })
  if (earlier.length) out.push({ key: 'earlier', label: '更早', items: earlier })
  return out
})
</script>

<style scoped>
.ai-session-list {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ai-session-list__scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.ai-session-list__group-label {
  font-size: 10.5px;
  font-weight: 600;
  color: var(--mc-text-muted);
  padding: 6px 4px 2px;
}

.ai-session-list__row {
  border-radius: var(--mc-radius);
  padding: 7px 8px;
  cursor: pointer;
  text-align: left;
  border: 1px solid transparent;
  transition: background 0.14s ease, border-color 0.14s ease;
}

.ai-session-list__row:hover {
  background: var(--mc-state-hover);
}

.ai-session-list__row.is-active {
  background: var(--mc-bg-elevated);
  border-color: var(--mc-border);
  box-shadow: var(--mc-shadow);
}

.ai-session-list__row:focus-visible {
  outline: 2px solid var(--mc-primary);
  outline-offset: -1px;
}

.ai-session-list__top {
  display: flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
}

.ai-session-list__pin-ico {
  color: var(--mc-primary);
  flex-shrink: 0;
}

.ai-session-list__title {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-session-list__unread {
  font-size: 10px;
  font-weight: 600;
  padding: 0 5px;
  line-height: 16px;
  border-radius: 999px;
  background: var(--mc-primary);
  color: var(--mc-btn-primary-text);
  flex-shrink: 0;
}

.ai-session-list__actions {
  display: none;
  align-items: center;
  gap: 1px;
  flex-shrink: 0;
}

.ai-session-list__row:hover .ai-session-list__actions,
.ai-session-list__row:focus-within .ai-session-list__actions {
  display: inline-flex;
}

.ai-session-list__act {
  border: none;
  background: transparent;
  padding: 2px;
  border-radius: 4px;
  cursor: pointer;
  color: var(--mc-text-muted);
  display: inline-flex;
}

.ai-session-list__act:hover {
  background: var(--mc-state-active);
  color: var(--mc-primary);
}

.ai-session-list__act.is-danger:hover {
  color: var(--mc-danger);
}

.ai-session-list__meta {
  font-size: 10.5px;
  color: var(--mc-text-muted);
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-session-list__empty {
  padding: 16px 8px;
  font-size: 12px;
  color: var(--mc-text-muted);
  text-align: center;
}
</style>
