<template>
  <div class="ai-agent-selector">
    <span v-if="label" class="aas-label">{{ label }}</span>

    <template v-if="variant === 'select'">
      <el-select
        :model-value="modelValue"
        filterable
        clearable
        :allow-create="allowCreate"
        :default-first-option="allowCreate"
        :size="size"
        :placeholder="placeholder"
        class="aas-select"
        @update:model-value="(val: string) => emit('update:modelValue', val || '')"
      >
        <el-option-group v-if="experts.length" label="独立专家">
          <el-option
            v-for="a in experts"
            :key="a.code"
            :label="`${a.name} (${a.code})`"
            :value="a.code"
          >
            <div class="aas-opt">
              <Bot :size="14" class="aas-opt-icon" />
              <div class="aas-opt-meta">
                <span class="aas-opt-name">{{ a.name }}</span>
                <span v-if="a.description" class="aas-opt-desc">{{ a.description }}</span>
              </div>
              <span v-if="a.mbtiType" class="aas-badge">{{ a.mbtiType }}</span>
            </div>
          </el-option>
        </el-option-group>
        <el-option-group v-if="showTeams && teams.length" label="专家团队">
          <el-option
            v-for="a in teams"
            :key="a.code"
            :label="`${a.name} (${a.code})`"
            :value="a.code"
          >
            <div class="aas-opt">
              <Users :size="14" class="aas-opt-icon is-team" />
              <div class="aas-opt-meta">
                <span class="aas-opt-name">{{ a.name }}</span>
                <span v-if="a.description" class="aas-opt-desc">{{ a.description }}</span>
              </div>
              <span class="aas-badge is-team">团队</span>
            </div>
          </el-option>
        </el-option-group>
      </el-select>
    </template>

    <div v-else class="aas-bar">
      <button
        v-if="allowAll"
        type="button"
        class="aas-chip"
        :class="{ active: !modelValue }"
        @click="emit('update:modelValue', '')"
      >
        全部
      </button>

      <button
        v-for="a in visibleAgents"
        :key="a.code"
        type="button"
        class="aas-chip"
        :class="{ active: a.code === modelValue, 'is-team': a.kind === 'TEAM' }"
        :title="a.description || a.name"
        @click="emit('update:modelValue', a.code)"
      >
        <Users v-if="a.kind === 'TEAM'" :size="13" />
        <Bot v-else :size="13" />
        <span class="aas-chip-name">{{ a.name }}</span>
        <span v-if="a.mbtiType" class="aas-chip-mbti">{{ a.mbtiType }}</span>
        <AiStatusDot :state="a.enabled === 0 ? 'offline' : 'online'" />
      </button>

      <el-popover v-if="overflowAgents.length" trigger="click" placement="bottom-start" :width="220">
        <template #reference>
          <button type="button" class="aas-chip aas-more">
            更多 ({{ overflowAgents.length }})
            <ChevronDown :size="12" />
          </button>
        </template>
        <div class="aas-overflow-list">
          <button
            v-for="a in overflowAgents"
            :key="a.code"
            type="button"
            class="aas-overflow-item"
            :class="{ active: a.code === modelValue }"
            @click="emit('update:modelValue', a.code)"
          >
            <Users v-if="a.kind === 'TEAM'" :size="13" />
            <Bot v-else :size="13" />
            <span class="aas-overflow-name">{{ a.name }}</span>
            <span v-if="a.mbtiType" class="aas-badge">{{ a.mbtiType }}</span>
          </button>
        </div>
      </el-popover>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Bot, ChevronDown, Users } from 'lucide-vue-next'
import AiStatusDot from '../AiStatusDot/AiStatusDot.vue'

export interface AiSelectableAgent {
  code: string
  name: string
  kind?: 'EXPERT' | 'TEAM' | string
  description?: string
  mbtiType?: string
  roleType?: string
  enabled?: number
}

const props = withDefaults(
  defineProps<{
    modelValue?: string
    agents: AiSelectableAgent[]
    variant?: 'bar' | 'select'
    showTeams?: boolean
    allowAll?: boolean
    allowCreate?: boolean
    size?: 'small' | 'default' | 'large'
    label?: string
    placeholder?: string
    maxVisible?: number
  }>(),
  {
    modelValue: '',
    variant: 'bar',
    showTeams: true,
    allowAll: false,
    allowCreate: false,
    size: 'default',
    placeholder: '选择专家或团队',
    maxVisible: 5,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', code: string): void
}>()

const experts = computed(() => props.agents.filter((a) => a.kind !== 'TEAM'))
const teams = computed(() => props.agents.filter((a) => a.kind === 'TEAM'))
const selectable = computed(() => (props.showTeams ? [...experts.value, ...teams.value] : experts.value))

const visibleAgents = computed(() => selectable.value.slice(0, props.maxVisible))
const overflowAgents = computed(() => selectable.value.slice(props.maxVisible))
</script>

<style scoped>
.ai-agent-selector {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  max-width: 100%;
}
.aas-label {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
  white-space: nowrap;
}
.aas-select {
  width: 100%;
  min-width: 200px;
}
.aas-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.aas-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-secondary, #354052);
  font-size: 12.5px;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease, color 0.15s ease;
}
.aas-chip:hover {
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 40%, var(--mc-border, #eaecf0));
  color: var(--mc-text-primary, #101828);
}
.aas-chip.active {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: var(--mc-primary, #155aef);
  color: var(--mc-primary, #155aef);
  font-weight: 500;
}
.aas-chip-mbti {
  font-size: 10px;
  padding: 0 4px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-muted, #676f83);
}
.aas-more {
  background: var(--mc-bg-soft, #f9fafb);
}
.aas-opt {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}
.aas-opt-icon {
  color: var(--mc-primary, #155aef);
  flex-shrink: 0;
}
.aas-opt-icon.is-team {
  color: var(--mc-warning, #f79009);
}
.aas-opt-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}
.aas-opt-name {
  font-size: 13px;
  color: var(--mc-text-primary, #101828);
}
.aas-opt-desc {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aas-badge {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
}
.aas-badge.is-team {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
}
.aas-overflow-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.aas-overflow-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 8px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  cursor: pointer;
  font-size: 12.5px;
  color: var(--mc-text-primary, #101828);
  text-align: left;
}
.aas-overflow-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aas-overflow-item:hover,
.aas-overflow-item.active {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
</style>
