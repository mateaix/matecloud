<template>
  <div class="ai-skill-card" :class="{ 'is-disabled': skill.enabled === 0, 'is-bound': bound }">
    <div class="asc-head">
      <div class="asc-icon">
        <Sparkles :size="16" />
      </div>
      <div class="asc-title-wrap">
        <div class="asc-name-row">
          <strong class="asc-name">{{ skill.name }}</strong>
          <span class="asc-ver">v{{ skill.version }}</span>
        </div>
        <div class="asc-code">{{ skill.code }} · {{ skill.category }}</div>
      </div>
      <el-switch
        v-if="showBindToggle"
        :model-value="bound"
        size="small"
        :aria-label="`绑定技能 ${skill.name}`"
        @change="(val: string | number | boolean) => emit('toggle-bind', skill, Boolean(val))"
      />
    </div>

    <p v-if="skill.description" class="asc-desc">{{ skill.description }}</p>
    <pre v-if="!compact && skill.promptTemplate" class="asc-tpl">{{ skill.promptTemplate }}</pre>

    <div class="asc-foot">
      <div class="asc-badges">
        <span class="asc-pill">{{ skill.shareScope }}</span>
        <span class="asc-install">安装 {{ skill.installCount || 0 }}</span>
        <span v-if="bound" class="asc-pill is-bound">已绑定</span>
      </div>
      <div class="asc-actions">
        <el-button v-if="showUseInChat" size="small" link type="primary" @click="emit('use-in-chat', skill)">
          挂载本轮
        </el-button>
        <el-button v-if="skill.builtIn !== 1 && showManage" size="small" link @click="emit('edit', skill)">
          编辑
        </el-button>
        <el-button
          v-if="skill.builtIn !== 1 && showManage"
          size="small"
          link
          type="warning"
          @click="emit('toggle-enabled', skill, skill.enabled === 0)"
        >
          {{ skill.enabled === 0 ? '启用' : '停用' }}
        </el-button>
        <el-popconfirm
          v-if="skill.builtIn !== 1 && showManage"
          title="确认删除该技能包？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          @confirm="emit('delete', skill)"
        >
          <template #reference>
            <el-button size="small" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Sparkles } from 'lucide-vue-next'

export interface AiSkillCardItem {
  id: string
  code: string
  name: string
  version: string
  category: string
  description?: string
  promptTemplate?: string
  shareScope: string
  installCount?: number
  enabled?: number
  builtIn?: number
}

withDefaults(
  defineProps<{
    skill: AiSkillCardItem
    bound?: boolean
    showBindToggle?: boolean
    showUseInChat?: boolean
    showManage?: boolean
    compact?: boolean
  }>(),
  {
    bound: false,
    showBindToggle: false,
    showUseInChat: false,
    showManage: true,
    compact: false,
  },
)

const emit = defineEmits<{
  (e: 'toggle-bind', skill: AiSkillCardItem, bind: boolean): void
  (e: 'toggle-enabled', skill: AiSkillCardItem, enabled: boolean): void
  (e: 'edit', skill: AiSkillCardItem): void
  (e: 'delete', skill: AiSkillCardItem): void
  (e: 'use-in-chat', skill: AiSkillCardItem): void
}>()
</script>

<style scoped>
.ai-skill-card {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 12px;
  background: var(--mc-bg-elevated, #ffffff);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ai-skill-card.is-bound {
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 42%, var(--mc-border, #eaecf0));
}
.ai-skill-card.is-disabled {
  opacity: 0.62;
}
.asc-head {
  display: flex;
  align-items: center;
  gap: 10px;
}
.asc-icon {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  flex-shrink: 0;
}
.asc-title-wrap {
  flex: 1;
  min-width: 0;
}
.asc-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
}
.asc-name {
  font-size: 13.5px;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.asc-ver {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  font-weight: 600;
}
.asc-code {
  font-size: 11px;
  font-family: ui-monospace, monospace;
  color: var(--mc-text-muted, #676f83);
}
.asc-desc {
  margin: 0;
  font-size: 12px;
  color: var(--mc-text-secondary, #354052);
  line-height: 1.5;
}
.asc-tpl {
  margin: 0;
  padding: 7px 9px;
  border-radius: 6px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  color: var(--mc-text-secondary, #354052);
  font-size: 11px;
  line-height: 1.45;
  white-space: pre-wrap;
  max-height: 74px;
  overflow: hidden;
}
.asc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  padding-top: 6px;
  border-top: 1px dashed var(--mc-divider-regular, rgb(16 24 40 / 0.08));
}
.asc-badges {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.asc-pill {
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  color: var(--mc-text-secondary, #354052);
  font-size: 10px;
}
.asc-pill.is-bound {
  background: var(--mc-primary-light-5, #eff4ff);
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 35%, transparent);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.asc-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}
</style>
