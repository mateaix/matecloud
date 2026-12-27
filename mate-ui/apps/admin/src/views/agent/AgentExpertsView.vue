<template>
  <MatePageCard title="专家与团队" description="管理独立专家、团队主持人（Team-as-Agent）与分级平台工具目录">
    <template #actions>
      <el-button type="primary" @click="openCreate('EXPERT')">
        <Plus :size="14" /> 新建专家
      </el-button>
      <el-button @click="openCreate('TEAM')">
        <Users :size="14" /> 新建团队
      </el-button>
    </template>

    <el-tabs v-model="activeTab" class="text-only-tabs">
      <el-tab-pane label="我的专家" name="experts" />
      <el-tab-pane label="专家团队" name="teams" />
      <el-tab-pane label="专家市场" name="market" />
      <el-tab-pane label="技能包" name="skills" />
      <el-tab-pane label="连接器" name="connectors" />
      <el-tab-pane label="插件市场" name="plugins" />
      <el-tab-pane label="工具目录" name="tools" />
    </el-tabs>

    <div v-if="activeTab === 'experts' || activeTab === 'teams'" class="catalog-grid">
      <MateCatalogCard
        v-for="p in displayedProfiles"
        :key="p.id"
        :title="p.name"
        :code="p.code"
        :description="p.description"
        :disabled="p.enabled !== 1"
      >
        <template #icon>
          <Users v-if="p.kind === 'TEAM'" :size="22" />
          <Bot v-else :size="22" />
        </template>
        <template #status>
          <MateBadge :type="p.enabled === 1 ? 'success' : 'info'">
            {{ p.enabled === 1 ? '已启用' : '已停用' }}
          </MateBadge>
          <MateBadge v-if="p.kind === 'TEAM'" type="warning">团队</MateBadge>
        </template>
        <template #header-actions>
          <el-switch
            :model-value="p.enabled === 1"
            size="small"
            @change="(val: string | number | boolean) => handleToggle(p, Boolean(val))"
          />
        </template>
        <template #body>
          <div class="meta-line">
            <span class="meta-chip">{{ p.roleType }}</span>
            <span v-if="p.mbtiType" class="member-tag">{{ p.mbtiType }}</span>
            <span class="meta-chip">{{ p.hitlPolicy }}</span>
            <AiRiskBadge :level="p.riskCeiling" compact />
          </div>
          <div v-if="p.kind === 'TEAM' && p.memberCodes.length" class="meta-line">
            <span v-for="m in p.memberCodes" :key="m" class="member-tag">@{{ m }}</span>
          </div>
        </template>
        <template #footer-left>
          <span>{{ p.kind === 'TEAM' ? `${p.memberCodes.length} 名成员` : `${p.toolAllowlist.length} 个工具` }}</span>
        </template>
        <template #footer-right>
          <el-button size="small" link @click="openEdit(p)">编辑</el-button>
          <el-button size="small" type="primary" @click="goChat(p)">发起对话</el-button>
          <el-button v-if="p.builtIn !== 1" size="small" type="danger" link @click="handleDelete(p)">删除</el-button>
        </template>
      </MateCatalogCard>
    </div>

    <div v-else-if="activeTab === 'market'" class="catalog-grid">
      <MateCatalogCard
        v-for="m in marketplace"
        :key="m.id"
        :title="m.name"
        :code="m.code"
        :description="m.description"
        compact
      >
        <template #icon><Bot :size="20" /></template>
        <template #status>
          <MateBadge v-if="m.mbtiType" type="info">{{ m.mbtiType }}</MateBadge>
          <MateBadge type="success">{{ m.shareScope || 'GLOBAL' }}</MateBadge>
        </template>
        <template #footer-left><span>克隆 {{ m.forkCount || 0 }} 次</span></template>
        <template #footer-right>
          <el-button size="small" type="primary" @click="handleFork(m)">克隆到我的专家</el-button>
        </template>
      </MateCatalogCard>
    </div>

    <div v-else-if="activeTab === 'skills'">
      <div class="workbench-bar">
        <AiAgentSelector
          v-model="targetSkillAgent"
          :agents="profiles"
          variant="select"
          label="绑定目标"
          placeholder="选择目标专家/团队"
          style="width: 280px"
          @update:model-value="loadBoundSkillsForTarget"
        />
        <el-input v-model="skillQuery" clearable placeholder="搜索技能名称或编码..." style="width: 220px" />
        <el-select v-model="skillCategory" clearable placeholder="全部分类" style="width: 140px">
          <el-option v-for="c in skillCategories" :key="c" :label="c" :value="c" />
        </el-select>
        <el-button type="primary" @click="openSkillCreate">
          <Plus :size="14" /> 新建技能
        </el-button>
      </div>
      <div class="catalog-grid">
        <AiSkillCard
          v-for="s in filteredSkills"
          :key="s.id"
          :skill="s"
          :bound="targetBoundSkills.includes(s.code)"
          :show-bind-toggle="Boolean(targetSkillAgent)"
          @toggle-bind="onToggleSkillBind"
          @toggle-enabled="onToggleSkillEnabled"
          @edit="openSkillEdit"
          @delete="onDeleteSkill"
        />
      </div>
      <div v-if="!filteredSkills.length" class="empty-tip">暂无匹配技能包</div>
    </div>

    <div v-else-if="activeTab === 'connectors'" class="catalog-grid">
      <MateCatalogCard
        v-for="c in connectorCatalog"
        :key="c.kind"
        :title="c.nameZh"
        :code="c.kind"
        :description="c.description"
        compact
      >
        <template #icon><Wrench :size="20" /></template>
        <template #status>
          <MateBadge type="info">{{ c.mcpMode }}</MateBadge>
          <MateBadge type="success">{{ c.authKind }}</MateBadge>
        </template>
        <template #footer-left><span>{{ c.category }}</span></template>
        <template #footer-right>
          <span class="gated-hint">{{ connectorInstances.some((i) => i.kind === c.kind) ? '已接入' : '未接入' }}</span>
        </template>
      </MateCatalogCard>
    </div>

    <div v-else-if="activeTab === 'plugins'" class="catalog-grid">
      <MateCatalogCard
        v-for="pl in plugins"
        :key="pl.id"
        :title="pl.name"
        :code="pl.pluginCode"
        :description="pl.description"
        compact
      >
        <template #icon><Wrench :size="20" /></template>
        <template #status>
          <MateBadge :type="pl.status === 'ENABLED' ? 'success' : 'info'">{{ pl.status }}</MateBadge>
          <MateBadge type="warning">v{{ pl.version }}</MateBadge>
        </template>
        <template #footer-left><span>{{ pl.author || 'matecloud' }}</span></template>
        <template #footer-right>
          <el-button size="small" :type="pl.status === 'ENABLED' ? 'warning' : 'primary'" @click="togglePlugin(pl)">
            {{ pl.status === 'ENABLED' ? '禁用' : '启用' }}
          </el-button>
        </template>
      </MateCatalogCard>
    </div>

    <div v-else class="tools-tab-body">
      <div v-if="acpBackends.length" class="acp-strip">
        <span class="acp-label">ACP 外委运行时</span>
        <div class="acp-chips">
          <div v-for="b in acpBackends" :key="b.type" class="acp-chip" :title="b.detail">
            <AiStatusDot :state="b.enabled && b.available ? 'online' : (b.enabled ? 'pending' : 'offline')" />
            <span class="acp-name">{{ b.displayName }}</span>
            <span class="acp-state">{{ b.enabled && b.available ? '就绪' : (b.enabled ? '未安装' : '未启用') }}</span>
          </div>
        </div>
      </div>

      <div class="catalog-grid">
      <MateCatalogCard
        v-for="t in tools"
        :key="t.name"
        :title="t.name"
        :code="t.category"
        :description="t.description"
        compact
      >
        <template #icon>
          <Wrench :size="20" />
        </template>
        <template #status>
          <AiRiskBadge :level="t.riskLevel" :requires-rollback="t.requiresRollbackPlan" compact />
        </template>
        <template #footer-left>
          <span>{{ t.requiresRollbackPlan ? '强制回滚预案' : '无副作用/预演' }}</span>
        </template>
        <template #footer-right>
          <el-button v-if="t.riskLevel === 'L0'" size="small" @click="probeTool(t.name)">只读探测</el-button>
          <span v-else class="gated-hint">需审批门禁</span>
        </template>
      </MateCatalogCard>
      </div>
    </div>

    <MateDrawer v-model="drawerVisible" :title="editingId ? '编辑配置' : (form.kind === 'TEAM' ? '新建专家团队' : '新建专家')" size="500px">
      <el-form :model="form" label-position="top">
        <el-form-item label="唯一编码 (code)">
          <el-input v-model="form.code" :disabled="Boolean(editingId)" placeholder="如 ops-k8s" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="展示名称" />
        </el-form-item>
        <el-form-item label="职责描述">
          <el-input v-model="form.description" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item v-if="form.kind === 'TEAM'" label="团队成员（至少 2 名独立专家，不支持嵌套团队）">
          <el-select v-model="form.memberCodes" multiple style="width: 100%">
            <el-option v-for="e in experts" :key="e.code" :label="`${e.name} (${e.code})`" :value="e.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="审批策略 (HITL)">
          <el-select v-model="form.hitlPolicy" style="width: 100%">
            <el-option label="PLAN_FIRST（先计划后审批）" value="PLAN_FIRST" />
            <el-option label="STRICT（L1/L2 均需审批）" value="STRICT" />
            <el-option label="AUTO（L0/L1 自动，L2 必审）" value="AUTO" />
          </el-select>
        </el-form-item>
        <el-form-item label="绑定模型">
          <AiModelPicker
            v-model="form.modelCode"
            :options="modelPool?.chatModels || []"
            :resolve-logo="getProviderLogo"
            clearable
            allow-create
            placeholder="留空则跟随「模型管理」中激活的默认模型"
          />
        </el-form-item>
        <el-form-item label="MBTI 人格模板">
          <el-select v-model="form.mbtiType" clearable placeholder="可选（16 型人格）" style="width: 100%">
            <el-option v-for="t in mbtiList" :key="t.code" :label="`${t.code} · ${t.name}（${t.tagline}）`" :value="t.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="系统提示词">
          <el-input v-model="form.systemPrompt" type="textarea" :rows="4" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </MateDrawer>
    <MateDrawer v-model="skillDrawerVisible" :title="editingSkillId ? '编辑技能包' : '新建技能包'" size="520px">
      <el-form :model="skillForm" label-position="top">
        <el-form-item label="唯一编码 (code)" required>
          <el-input v-model="skillForm.code" :disabled="Boolean(editingSkillId)" placeholder="如 ddd-code-review" />
        </el-form-item>
        <el-form-item label="技能名称" required>
          <el-input v-model="skillForm.name" placeholder="展示名称" />
        </el-form-item>
        <div style="display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 10px">
          <el-form-item label="版本">
            <el-input v-model="skillForm.version" placeholder="1.0.0" />
          </el-form-item>
          <el-form-item label="分类">
            <el-input v-model="skillForm.category" placeholder="engineering" />
          </el-form-item>
          <el-form-item label="可见范围">
            <el-select v-model="skillForm.shareScope" style="width: 100%">
              <el-option label="私有 (PRIVATE)" value="PRIVATE" />
              <el-option label="租户 (TENANT)" value="TENANT" />
              <el-option label="全局 (GLOBAL)" value="GLOBAL" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="技能描述">
          <el-input v-model="skillForm.description" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="Prompt 规则模板">
          <el-input v-model="skillForm.promptTemplate" type="textarea" :rows="5" placeholder="注入至专家 System Prompt 的可执行规范..." />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="skillDrawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="skillSaving" @click="saveSkill">保存</el-button>
      </template>
    </MateDrawer>
  </MatePageCard>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Bot, Plus, Users, Wrench } from 'lucide-vue-next'
import {
  AiAgentSelector,
  AiModelPicker,
  AiRiskBadge,
  AiSkillCard,
  AiStatusDot,
  MateBadge,
  MateCatalogCard,
  MateDrawer,
  MateMessage,
  MateMessageBox,
  MatePageCard,
  type AiSkillCardItem,
} from '@matecloud/ui'
import { getProviderLogo } from '@/utils/providerIcons'
import {
  agentApi,
  type AcpBackendInfo,
  type ActiveModelPoolView,
  type AgentKind,
  type AgentPluginView,
  type AgentProfileSave,
  type AgentProfileView,
  type AgentToolDescriptor,
  type ConnectorCatalogEntry,
  type ConnectorInstanceView,
  type MbtiPersonaTemplate,
  type ResourceShareScope,
  type SkillPackageView,
} from '@matecloud/core'

defineOptions({ name: 'AgentExpertsView' })

const router = useRouter()
const activeTab = ref<'experts' | 'teams' | 'market' | 'skills' | 'connectors' | 'plugins' | 'tools'>('experts')
const plugins = ref<AgentPluginView[]>([])
const profiles = ref<AgentProfileView[]>([])
const marketplace = ref<AgentProfileView[]>([])
const mbtiList = ref<MbtiPersonaTemplate[]>([])
const tools = ref<AgentToolDescriptor[]>([])
const skills = ref<SkillPackageView[]>([])
const targetSkillAgent = ref('')
const targetBoundSkills = ref<string[]>([])
const skillQuery = ref('')
const skillCategory = ref('')
const skillDrawerVisible = ref(false)
const editingSkillId = ref<string | null>(null)
const skillSaving = ref(false)
const skillForm = reactive({
  code: '',
  name: '',
  version: '1.0.0',
  category: 'engineering',
  description: '',
  promptTemplate: '',
  shareScope: 'TENANT' as ResourceShareScope,
})

const skillCategories = computed(() =>
  Array.from(new Set(skills.value.map((s) => s.category).filter(Boolean))),
)

const filteredSkills = computed(() => {
  const q = skillQuery.value.trim().toLowerCase()
  return skills.value.filter((s) => {
    if (skillCategory.value && s.category !== skillCategory.value) return false
    if (!q) return true
    return (
      s.code.toLowerCase().includes(q)
      || s.name.toLowerCase().includes(q)
      || (s.description || '').toLowerCase().includes(q)
    )
  })
})
const connectorCatalog = ref<ConnectorCatalogEntry[]>([])
const connectorInstances = ref<ConnectorInstanceView[]>([])
const acpBackends = ref<AcpBackendInfo[]>([])
const modelPool = ref<ActiveModelPoolView | null>(null)
const drawerVisible = ref(false)
const saving = ref(false)
const editingId = ref<string | null>(null)

const form = reactive<AgentProfileSave>({
  code: '',
  name: '',
  kind: 'EXPERT',
  roleType: 'GENERAL',
  description: '',
  hitlPolicy: 'PLAN_FIRST',
  riskCeiling: 'L2',
  systemPrompt: '',
  memberCodes: [],
  toolAllowlist: [],
  modelCode: undefined,
  mbtiType: undefined,
})

const experts = computed(() => profiles.value.filter((p) => p.kind === 'EXPERT'))
const teams = computed(() => profiles.value.filter((p) => p.kind === 'TEAM'))
const displayedProfiles = computed(() => (activeTab.value === 'teams' ? teams.value : experts.value))

async function load() {
  const [pRes, tRes, bRes, sRes, ccRes, ciRes, mRes, mbRes, plRes, mpRes] = await Promise.all([
    agentApi.listProfiles(),
    agentApi.listTools(),
    agentApi.listAcpBackends().catch(() => ({ data: [] as AcpBackendInfo[] })),
    agentApi.listSkills().catch(() => ({ data: [] as SkillPackageView[] })),
    agentApi.listConnectorCatalog().catch(() => ({ data: [] as ConnectorCatalogEntry[] })),
    agentApi.listConnectors().catch(() => ({ data: [] as ConnectorInstanceView[] })),
    agentApi.listMarketplace().catch(() => ({ data: [] as AgentProfileView[] })),
    agentApi.listMbtiCatalog().catch(() => ({ data: [] as MbtiPersonaTemplate[] })),
    agentApi.listPlugins().catch(() => ({ data: [] as AgentPluginView[] })),
    agentApi.getActiveModelPool().catch(() => ({ data: null as ActiveModelPoolView | null })),
  ])
  profiles.value = pRes.data || []
  tools.value = tRes.data || []
  acpBackends.value = bRes.data || []
  skills.value = sRes.data || []
  connectorCatalog.value = ccRes.data || []
  connectorInstances.value = ciRes.data || []
  marketplace.value = mRes.data || []
  mbtiList.value = mbRes.data || []
  plugins.value = plRes.data || []
  modelPool.value = mpRes.data || null
  if (!targetSkillAgent.value && profiles.value.length) {
    targetSkillAgent.value = profiles.value[0].code
  }
  await loadBoundSkillsForTarget(targetSkillAgent.value)
}

async function loadBoundSkillsForTarget(agentCode: string) {
  if (!agentCode) {
    targetBoundSkills.value = []
    return
  }
  const res = await agentApi.listAgentSkills(agentCode).catch(() => ({ data: [] }))
  targetBoundSkills.value = (res.data || []).map((b) => b.skillCode).filter(Boolean)
}

async function onToggleSkillBind(skill: AiSkillCardItem, bind: boolean) {
  if (!targetSkillAgent.value) return
  if (bind) {
    await agentApi.bindSkill(targetSkillAgent.value, skill.code)
    MateMessage.success(`已将 ${skill.name} 绑定至 ${targetSkillAgent.value}`)
  } else {
    await agentApi.unbindSkill(targetSkillAgent.value, skill.code)
    MateMessage.info(`已解绑 ${skill.name}`)
  }
  await load()
}

async function onToggleSkillEnabled(skill: AiSkillCardItem, enabled: boolean) {
  await agentApi.toggleSkill(skill.id, enabled)
  await load()
}

async function onDeleteSkill(skill: AiSkillCardItem) {
  await agentApi.deleteSkill(skill.id)
  MateMessage.success('技能已删除')
  await load()
}

function openSkillCreate() {
  editingSkillId.value = null
  Object.assign(skillForm, {
    code: '',
    name: '',
    version: '1.0.0',
    category: 'engineering',
    description: '',
    promptTemplate: '',
    shareScope: 'TENANT',
  })
  skillDrawerVisible.value = true
}

function openSkillEdit(s: AiSkillCardItem) {
  editingSkillId.value = s.id
  Object.assign(skillForm, {
    code: s.code,
    name: s.name,
    version: s.version || '1.0.0',
    category: s.category || 'engineering',
    description: s.description || '',
    promptTemplate: s.promptTemplate || '',
    shareScope: (s.shareScope || 'TENANT') as ResourceShareScope,
  })
  skillDrawerVisible.value = true
}

async function saveSkill() {
  if (!skillForm.name.trim() || (!editingSkillId.value && !skillForm.code.trim())) {
    MateMessage.warning('请填写技能编码和名称')
    return
  }
  skillSaving.value = true
  try {
    if (editingSkillId.value) {
      await agentApi.updateSkill(editingSkillId.value, {
        name: skillForm.name,
        version: skillForm.version,
        category: skillForm.category,
        description: skillForm.description,
        promptTemplate: skillForm.promptTemplate,
        shareScope: skillForm.shareScope,
      })
      MateMessage.success('技能已更新')
    } else {
      await agentApi.createSkill({ ...skillForm })
      MateMessage.success('技能已创建')
    }
    skillDrawerVisible.value = false
    await load()
  } finally {
    skillSaving.value = false
  }
}

async function togglePlugin(pl: AgentPluginView) {
  await agentApi.togglePlugin(pl.id, pl.status !== 'ENABLED')
  await load()
}

async function handleFork(m: AgentProfileView) {
  await agentApi.forkProfile(m.id)
  MateMessage.success(`已克隆「${m.name}」到我的专家`)
  await load()
}

function openCreate(kind: AgentKind) {
  editingId.value = null
  Object.assign(form, {
    code: '',
    name: '',
    kind,
    roleType: kind === 'TEAM' ? 'GENERAL' : 'OPS',
    description: '',
    hitlPolicy: 'PLAN_FIRST',
    riskCeiling: 'L2',
    systemPrompt: '',
    memberCodes: [],
    toolAllowlist: [],
    modelCode: undefined,
    mbtiType: undefined,
  })
  drawerVisible.value = true
}

function openEdit(p: AgentProfileView) {
  editingId.value = p.id
  Object.assign(form, {
    code: p.code,
    name: p.name,
    kind: p.kind,
    roleType: p.roleType,
    description: p.description || '',
    hitlPolicy: p.hitlPolicy,
    riskCeiling: p.riskCeiling,
    systemPrompt: p.systemPrompt || '',
    memberCodes: [...p.memberCodes],
    toolAllowlist: [...p.toolAllowlist],
    modelCode: p.modelCode || undefined,
    mbtiType: p.mbtiType,
  })
  drawerVisible.value = true
}

async function handleSave() {
  saving.value = true
  try {
    if (editingId.value) {
      await agentApi.updateProfile(editingId.value, form)
    } else {
      await agentApi.createProfile(form)
    }
    MateMessage.success('已保存')
    drawerVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function handleToggle(p: AgentProfileView, enabled: boolean) {
  await agentApi.toggleProfile(p.id, enabled)
  p.enabled = enabled ? 1 : 0
}

async function handleDelete(p: AgentProfileView) {
  await MateMessageBox.confirm(`确认删除「${p.name}」吗？`, '删除确认')
  await agentApi.deleteProfile(p.id)
  MateMessage.success('已删除')
  await load()
}

function goChat(p: AgentProfileView) {
  router.push({ path: '/agent/chat', query: { agentCode: p.code } })
}

async function probeTool(name: string) {
  const res = await agentApi.invokeTool(name, {})
  MateMessage.success(`${name} 执行成功 (${res.data.latencyMs}ms)`)
}

onMounted(load)
</script>

<style scoped>
.catalog-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 14px;
  margin-top: 8px;
}
.workbench-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}
.empty-tip {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 13px;
}
.meta-line { display: flex; flex-wrap: wrap; gap: 6px; }
.meta-chip {
  font-size: 11px;
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--mc-bg-soft, #f1f5f9);
  color: var(--mc-text-secondary, #475569);
}
.meta-chip.risk { background: rgb(239 68 68 / 0.1); color: #b91c1c; }
.member-tag {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 999px;
  background: rgb(124 58 237 / 0.1);
  color: #6d28d9;
}
.gated-hint { font-size: 12px; color: #b45309; }
.tools-tab-body { display: flex; flex-direction: column; gap: 12px; margin-top: 8px; }
.acp-strip {
  display: flex; align-items: center; gap: 10px; flex-wrap: wrap;
  padding: 10px 12px; border-radius: 10px; background: var(--mc-bg-soft, #f8fafc);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0);
}
.acp-label { font-size: 12px; font-weight: 600; color: var(--mc-text-secondary, #475569); }
.acp-chips { display: flex; flex-wrap: wrap; gap: 8px; }
.acp-chip {
  display: inline-flex; align-items: center; gap: 6px; padding: 3px 10px;
  border-radius: 999px; background: var(--mc-bg-elevated, #fff);
  border: 1px solid var(--mc-divider-subtle, #e2e8f0); font-size: 12px;
}
.acp-dot { width: 7px; height: 7px; border-radius: 50%; background: #94a3b8; }
.acp-dot.ok { background: #10b981; }
.acp-dot.warn { background: #f59e0b; }
.acp-state { font-size: 11px; color: var(--mc-text-muted, #64748b); }
</style>
