<template>
  <MateDrawer
    :model-value="modelValue"
    :title="`技能库 · ${agentCode || '未选专家'}`"
    size="560px"
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
  >
    <div class="csd-toolbar">
      <el-input v-model="search" size="small" clearable placeholder="搜索技能名称或编码..." style="flex: 1" />
      <el-select v-model="categoryFilter" size="small" clearable placeholder="全部分类" style="width: 120px">
        <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
      </el-select>
      <el-button size="small" type="primary" @click="startCreate">新建技能</el-button>
    </div>

    <div v-if="formOpen" class="csd-form">
      <div class="csd-form-head">
        <strong>{{ editingId ? '编辑技能包' : '新建技能包' }}</strong>
        <el-button size="small" link @click="formOpen = false">取消</el-button>
      </div>
      <el-form :model="form" label-position="top" size="small">
        <div class="csd-two-col">
          <el-form-item label="编码 (code)" required>
            <el-input v-model="form.code" :disabled="Boolean(editingId)" placeholder="如 code-review" />
          </el-form-item>
          <el-form-item label="名称" required>
            <el-input v-model="form.name" placeholder="展示名称" />
          </el-form-item>
        </div>
        <div class="csd-two-col">
          <el-form-item label="分类">
            <el-input v-model="form.category" placeholder="engineering / ops / qa" />
          </el-form-item>
          <el-form-item label="版本">
            <el-input v-model="form.version" placeholder="1.0.0" />
          </el-form-item>
        </div>
        <el-form-item label="描述">
          <el-input v-model="form.description" placeholder="一句话描述技能用途" />
        </el-form-item>
        <el-form-item label="提示词模板">
          <el-input v-model="form.promptTemplate" type="textarea" :rows="4" placeholder="注入到 System Prompt 的专业规则..." />
        </el-form-item>
        <el-button type="primary" size="small" :loading="saving" @click="saveSkill">保存技能</el-button>
      </el-form>
    </div>

    <div class="csd-list">
      <AiSkillCard
        v-for="s in filteredSkills"
        :key="s.id"
        :skill="s"
        :bound="boundCodes.includes(s.code)"
        :show-bind-toggle="Boolean(agentCode)"
        show-use-in-chat
        compact
        @toggle-bind="onToggleBind"
        @use-in-chat="onUseInChat"
        @edit="startEdit"
        @toggle-enabled="onToggleEnabled"
        @delete="onDelete"
      />
      <div v-if="!filteredSkills.length" class="csd-empty">暂无匹配技能包</div>
    </div>
  </MateDrawer>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { AiSkillCard, MateDrawer, MateMessage, type AiSkillCardItem } from '@matecloud/ui'
import { agentApi, type ResourceShareScope, type SkillPackageView } from '@matecloud/core'

const props = defineProps<{
  modelValue: boolean
  agentCode: string
  skills: SkillPackageView[]
  boundCodes: string[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'changed'): void
  (e: 'mount-turn', skillCode: string): void
}>()

const search = ref('')
const categoryFilter = ref('')
const formOpen = ref(false)
const editingId = ref<string | null>(null)
const saving = ref(false)

const form = reactive({
  code: '',
  name: '',
  version: '1.0.0',
  category: 'engineering',
  description: '',
  promptTemplate: '',
  shareScope: 'TENANT' as ResourceShareScope,
})

const categories = computed(() =>
  Array.from(new Set(props.skills.map((s) => s.category).filter(Boolean))),
)

const filteredSkills = computed(() => {
  const q = search.value.trim().toLowerCase()
  return props.skills.filter((s) => {
    if (categoryFilter.value && s.category !== categoryFilter.value) return false
    if (!q) return true
    return (
      s.code.toLowerCase().includes(q)
      || s.name.toLowerCase().includes(q)
      || (s.description || '').toLowerCase().includes(q)
    )
  })
})

function startCreate() {
  editingId.value = null
  Object.assign(form, {
    code: '',
    name: '',
    version: '1.0.0',
    category: 'engineering',
    description: '',
    promptTemplate: '',
    shareScope: 'TENANT',
  })
  formOpen.value = true
}

function startEdit(s: AiSkillCardItem) {
  editingId.value = s.id
  Object.assign(form, {
    code: s.code,
    name: s.name,
    version: s.version || '1.0.0',
    category: s.category || 'engineering',
    description: s.description || '',
    promptTemplate: s.promptTemplate || '',
    shareScope: (s.shareScope || 'TENANT') as ResourceShareScope,
  })
  formOpen.value = true
}

async function saveSkill() {
  if (!form.name.trim() || (!editingId.value && !form.code.trim())) {
    MateMessage.warning('请填写编码和名称')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await agentApi.updateSkill(editingId.value, {
        name: form.name,
        version: form.version,
        category: form.category,
        description: form.description,
        promptTemplate: form.promptTemplate,
        shareScope: form.shareScope,
      })
      MateMessage.success('技能已更新')
    } else {
      await agentApi.createSkill({ ...form })
      MateMessage.success('技能已创建')
    }
    formOpen.value = false
    emit('changed')
  } finally {
    saving.value = false
  }
}

async function onToggleBind(s: AiSkillCardItem, bind: boolean) {
  if (!props.agentCode) return
  if (bind) {
    await agentApi.bindSkill(props.agentCode, s.code)
    MateMessage.success(`已绑定技能「${s.name}」`)
  } else {
    await agentApi.unbindSkill(props.agentCode, s.code)
    MateMessage.info(`已解绑技能「${s.name}」`)
  }
  emit('changed')
}

async function onToggleEnabled(s: AiSkillCardItem, enabled: boolean) {
  await agentApi.toggleSkill(s.id, enabled)
  emit('changed')
}

async function onDelete(s: AiSkillCardItem) {
  await agentApi.deleteSkill(s.id)
  MateMessage.success('技能已删除')
  emit('changed')
}

function onUseInChat(s: AiSkillCardItem) {
  emit('mount-turn', s.code)
  MateMessage.success(`已挂载到本轮：${s.code}`)
}
</script>

<style scoped>
.csd-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
  align-items: center;
}
.csd-form {
  padding: 12px;
  border-radius: 10px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  margin-bottom: 12px;
}
.csd-form-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
  font-size: 13px;
}
.csd-two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.csd-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.csd-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 12.5px;
}
</style>
