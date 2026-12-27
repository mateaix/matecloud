<template>
  <aside class="studio-left">
    <div class="sl-head">
      <span class="sl-brand">对话与协作</span>
      <el-button type="primary" size="small" @click="emit('new-session')">
        <Plus :size="14" /> 新会话
      </el-button>
    </div>

    <div class="sl-scope-tabs">
      <button
        v-for="tab in SCOPE_TABS"
        :key="tab.key"
        type="button"
        class="sl-scope-tab"
        :class="{ active: navScope === tab.key }"
        @click="emit('update:navScope', tab.key)"
      >
        {{ tab.label }}
      </button>
    </div>

    <div class="sl-section">
      <template v-if="navScope === 'PROJECT'">
        <div class="sl-label">协作项目</div>
        <div class="sl-profile-list">
          <button
            v-for="proj in projects"
            :key="proj.id"
            type="button"
            class="sl-profile"
            :class="{ active: activeProjectCode === proj.projectCode }"
            @click="emit('select-project', proj)"
          >
            <span class="sl-avatar proj">
              <FolderGit2 :size="14" />
            </span>
            <span class="sl-pname">{{ proj.name }}</span>
            <span class="sl-team-badge proj">{{ proj.defaultBranch }}</span>
          </button>
          <div v-if="!projects.length" class="sl-empty">暂无项目空间</div>
        </div>
      </template>
      <template v-else>
        <div class="sl-label">
          {{ navScope === 'EXPERT' ? '独立专家' : navScope === 'TEAM' ? '专家团队' : '专家与团队' }}
        </div>
        <div class="sl-profile-list">
          <button
            v-for="p in filteredProfiles"
            :key="p.id"
            type="button"
            class="sl-profile"
            :class="{ active: selectedProfileCode === p.code }"
            @click="emit('select-profile', p)"
          >
            <span class="sl-avatar" :class="{ team: p.kind === 'TEAM' }">
              <Users v-if="p.kind === 'TEAM'" :size="14" />
              <Bot v-else :size="14" />
            </span>
            <span class="sl-pname">{{ p.name }}</span>
            <span v-if="p.kind === 'TEAM'" class="sl-team-badge">团队</span>
          </button>
        </div>
      </template>
    </div>

    <div class="sl-section grow">
      <div class="sl-label">最近会话 ({{ filteredTasks.length }})</div>
      <el-input
        :model-value="taskQuery"
        size="small"
        clearable
        placeholder="搜索会话..."
        class="sl-search"
        @update:model-value="(val: string) => emit('update:taskQuery', val || '')"
      />
      <div class="sl-sessions">
        <template v-for="group in groupedTasks" :key="group.label">
          <div class="ss-group-label">{{ group.label }}</div>
          <div
            v-for="t in group.items"
            :key="t.id"
            class="sl-session"
            :class="{ active: activeTaskId === t.id }"
            @click="emit('open-task', t.id)"
          >
            <div class="ss-top">
              <AiStatusDot
                v-if="t.status === 'WAITING_APPROVAL' || t.status === 'RUNNING'"
                :state="t.status === 'WAITING_APPROVAL' ? 'pending' : 'streaming'"
              />
              <span class="ss-title" :title="t.title">{{ t.title }}</span>
              <div class="ss-actions" @click.stop>
                <button type="button" class="ss-act-btn" title="重命名" @click="emit('rename-task', t)">
                  <Pencil :size="11" />
                </button>
                <button type="button" class="ss-act-btn" title="分叉新会话" @click="emit('fork-task', t)">
                  <GitBranch :size="11" />
                </button>
                <button type="button" class="ss-act-btn" title="导出 Markdown" @click="emit('export-task', t)">
                  <Download :size="11" />
                </button>
                <button type="button" class="ss-act-btn danger" title="删除会话" @click="emit('delete-task', t)">
                  <Trash2 :size="11" />
                </button>
              </div>
            </div>
            <div class="ss-meta">{{ t.agentCode }} · {{ modeBadge(t.mode) }} · {{ t.status }}</div>
          </div>
        </template>
        <div v-if="!filteredTasks.length" class="sl-empty">暂无匹配会话</div>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Bot, Download, FolderGit2, GitBranch, Pencil, Plus, Trash2, Users } from 'lucide-vue-next'
import { AiStatusDot } from '@matecloud/ui'
import type { AgentProfileView, AgentProjectView, AgentTaskView, TaskMode } from '@matecloud/core'

export type NavScope = 'ALL' | 'EXPERT' | 'TEAM' | 'PROJECT'

const SCOPE_TABS: Array<{ key: NavScope; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'EXPERT', label: '专家' },
  { key: 'TEAM', label: '团队' },
  { key: 'PROJECT', label: '项目' },
]

const props = defineProps<{
  navScope: NavScope
  profiles: AgentProfileView[]
  projects: AgentProjectView[]
  tasks: AgentTaskView[]
  taskQuery: string
  selectedProfileCode?: string
  activeProjectCode?: string
  activeTaskId?: string
}>()

const emit = defineEmits<{
  (e: 'update:navScope', scope: NavScope): void
  (e: 'update:taskQuery', query: string): void
  (e: 'new-session'): void
  (e: 'select-profile', profile: AgentProfileView): void
  (e: 'select-project', project: AgentProjectView): void
  (e: 'open-task', taskId: string): void
  (e: 'rename-task', task: AgentTaskView): void
  (e: 'fork-task', task: AgentTaskView): void
  (e: 'export-task', task: AgentTaskView): void
  (e: 'delete-task', task: AgentTaskView): void
}>()

const filteredProfiles = computed(() => {
  if (props.navScope === 'EXPERT') return props.profiles.filter((p) => p.kind !== 'TEAM')
  if (props.navScope === 'TEAM') return props.profiles.filter((p) => p.kind === 'TEAM')
  return props.profiles
})

const filteredTasks = computed(() => {
  const q = props.taskQuery.trim().toLowerCase()
  return props.tasks.filter((t) => {
    if (!q) return true
    return (t.title || '').toLowerCase().includes(q) || (t.agentCode || '').toLowerCase().includes(q)
  })
})

const groupedTasks = computed(() => {
  const now = Date.now()
  const dayMs = 86_400_000
  const today: AgentTaskView[] = []
  const week: AgentTaskView[] = []
  const earlier: AgentTaskView[] = []

  for (const t of filteredTasks.value) {
    const ts = t.createdAt ? new Date(t.createdAt).getTime() : now
    const diff = now - ts
    if (!Number.isFinite(diff) || diff < dayMs) today.push(t)
    else if (diff < 7 * dayMs) week.push(t)
    else earlier.push(t)
  }

  const out: Array<{ label: string; items: AgentTaskView[] }> = []
  if (today.length) out.push({ label: '今天', items: today })
  if (week.length) out.push({ label: '近 7 天', items: week })
  if (earlier.length) out.push({ label: '更早', items: earlier })
  return out
})

function modeBadge(m: TaskMode) {
  if (m === 'CHAT') return '对话'
  if (m === 'PLAN') return '规划'
  return '自动'
}
</script>

<style scoped>
.studio-left {
  width: 264px;
  flex-shrink: 0;
  border-right: 1px solid var(--mc-divider-regular, rgb(16 24 40 / 0.08));
  display: flex;
  flex-direction: column;
  padding: 12px;
  gap: 10px;
  min-height: 0;
  background: var(--mc-bg-soft, #f9fafb);
}
.sl-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.sl-brand {
  font-size: 14px;
  font-weight: 700;
  color: var(--mc-text-primary, #101828);
}
.sl-scope-tabs {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 3px;
  padding: 3px;
  border-radius: 8px;
  background: var(--mc-fill, #f2f4f7);
}
.sl-scope-tab {
  border: none;
  background: transparent;
  padding: 4px 0;
  border-radius: 6px;
  font-size: 11.5px;
  color: var(--mc-text-secondary, #354052);
  cursor: pointer;
}
.sl-scope-tab.active {
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
  box-shadow: var(--mc-shadow, 0 1px 2px rgba(16, 24, 40, 0.05));
}
.sl-section {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-height: 0;
}
.sl-section.grow {
  flex: 1;
  overflow: hidden;
}
.sl-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted, #676f83);
  text-transform: uppercase;
  letter-spacing: 0.03em;
}
.sl-search {
  margin-bottom: 3px;
}
.sl-sessions {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.ss-group-label {
  font-size: 10.5px;
  color: var(--mc-text-muted, #676f83);
  padding: 6px 4px 2px;
  font-weight: 600;
}
.sl-empty {
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
  padding: 8px 6px;
  text-align: center;
}
.sl-profile-list {
  display: flex;
  flex-direction: column;
  gap: 3px;
  max-height: 196px;
  overflow-y: auto;
}
.sl-profile {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border: none;
  background: transparent;
  border-radius: 8px;
  cursor: pointer;
  font-size: 13px;
  color: var(--mc-text-primary, #101828);
  text-align: left;
}
.sl-profile:hover {
  background: var(--mc-state-hover, rgb(200 206 218 / 0.2));
}
.sl-profile.active {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.sl-avatar {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  flex-shrink: 0;
}
.sl-avatar.team {
  background: rgba(124, 58, 237, 0.12);
  color: #7c3aed;
}
.sl-avatar.proj {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
}
.sl-pname {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sl-team-badge {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 999px;
  background: rgba(124, 58, 237, 0.12);
  color: #6d28d9;
}
:global(html.dark) .sl-team-badge {
  color: #c4b5fd;
}
.sl-team-badge.proj {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  font-family: ui-monospace, monospace;
}
.sl-session {
  border-radius: 8px;
  padding: 7px 8px;
  cursor: pointer;
  text-align: left;
}
.sl-session:hover {
  background: var(--mc-state-hover, rgb(200 206 218 / 0.2));
}
.sl-session.active {
  background: var(--mc-bg-elevated, #ffffff);
  box-shadow: var(--mc-shadow, 0 1px 2px rgba(16, 24, 40, 0.05));
}
.ss-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 5px;
}
.ss-title {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ss-meta {
  font-size: 10.5px;
  color: var(--mc-text-muted, #676f83);
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ss-actions {
  display: none;
  align-items: center;
  gap: 1px;
}
.sl-session:hover .ss-actions {
  display: inline-flex;
}
.ss-act-btn {
  border: none;
  background: transparent;
  padding: 2px;
  border-radius: 4px;
  cursor: pointer;
  color: var(--mc-text-muted, #676f83);
  display: inline-flex;
}
.ss-act-btn:hover {
  background: var(--mc-state-hover, rgb(200 206 218 / 0.25));
  color: var(--mc-primary, #155aef);
}
.ss-act-btn.danger:hover {
  color: var(--mc-danger, #f04438);
}
</style>
