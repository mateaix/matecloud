<template>
  <MatePageCard
    title="ReBAC 关系授权"
    description="基于 Google Zanzibar 自研引擎：管理 Namespace DSL 模型、模拟权限判定、Expand 溯源与审计流水"
  >
    <template #actions>
      <el-input
        v-model="tenantId"
        placeholder="租户 ID (默认 1)"
        style="width: 150px"
        clearable
      />
      <el-button type="primary" plain :loading="syncingOrg" @click="handleSyncOrg">
        同步组织树
      </el-button>
    </template>

    <el-tabs v-model="activeTab" class="rebac-tabs">
      <!-- 1. DSL Model Management -->
      <el-tab-pane label="模型与 DSL" name="models">
        <div class="rebac-grid">
          <div class="rebac-panel">
            <div class="rebac-panel-header">
              <span>版本列表</span>
              <el-button size="small" @click="loadModels">刷新</el-button>
            </div>
            <el-table :data="models" v-loading="loadingModels" size="small" border @row-click="selectModel">
              <el-table-column prop="modelVersion" label="版本" width="110" />
              <el-table-column label="状态" width="95">
                <template #default="{ row }">
                  <el-tag
                    size="small"
                    :type="row.status === 'ACTIVE' ? 'success' : row.status === 'DRAFT' ? 'warning' : 'info'"
                  >
                    {{ row.status }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="remark" label="备注" show-overflow-tooltip />
              <el-table-column label="操作" width="140">
                <template #default="{ row }">
                  <el-button
                    v-if="row.status !== 'ACTIVE'"
                    link
                    type="primary"
                    size="small"
                    @click.stop="handleActivate(row.modelVersion)"
                  >
                    激活
                  </el-button>
                  <el-button
                    v-if="row.status === 'ARCHIVED'"
                    link
                    type="warning"
                    size="small"
                    @click.stop="handleRollback(row.modelVersion)"
                  >
                    回滚
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="rebac-panel">
            <div class="rebac-panel-header">
              <span>DSL 编辑器</span>
              <div class="rebac-inline-actions">
                <el-checkbox v-model="forceActivate" size="small">强制激活(跳过兼容检查)</el-checkbox>
                <el-button size="small" @click="fillDefaultDsl">填充标准模板</el-button>
                <el-button size="small" type="primary" :loading="savingModel" @click="handleSaveDraft">
                  保存草稿
                </el-button>
              </div>
            </div>
            <el-form inline size="small" class="mb-2">
              <el-form-item label="版本号">
                <el-input v-model="modelForm.modelVersion" placeholder="如 v1 / v2" style="width: 140px" />
              </el-form-item>
              <el-form-item label="说明">
                <el-input v-model="modelForm.remark" placeholder="变更说明" style="width: 260px" />
              </el-form-item>
            </el-form>
            <el-input
              v-model="modelForm.dslText"
              type="textarea"
              :rows="18"
              class="rebac-code-input"
              placeholder="schema 1.0 ..."
            />
          </div>
        </div>
      </el-tab-pane>

      <!-- 2. Check Simulator -->
      <el-tab-pane label="Check 模拟器" name="check">
        <div class="rebac-panel">
          <el-form :model="checkForm" label-width="110px" style="max-width: 760px">
            <el-row :gutter="12">
              <el-col :span="12">
                <el-form-item label="资源类型">
                  <el-input v-model="checkForm.objectType" placeholder="project / connector" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="资源 ID">
                  <el-input v-model="checkForm.objectId" placeholder="p1" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="关系/动作">
                  <el-input v-model="checkForm.relation" placeholder="can_read / can_write" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="一致性级别">
                  <el-select v-model="checkForm.consistency" style="width: 100%">
                    <el-option label="MINIMIZE_LATENCY (缓存优先)" value="MINIMIZE_LATENCY" />
                    <el-option label="AT_LEAST_AS_FRESH (Zookie)" value="AT_LEAST_AS_FRESH" />
                    <el-option label="FULLY_CONSISTENT (直查主库)" value="FULLY_CONSISTENT" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="主体类型">
                  <el-input v-model="checkForm.subjectType" placeholder="user / agent" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="主体 ID">
                  <el-input v-model="checkForm.subjectId" placeholder="alice" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="Userset 关系">
                  <el-input v-model="checkForm.subjectRelation" placeholder="可选, 如 member" />
                </el-form-item>
              </el-col>
              <el-col :span="16">
                <el-form-item label="Zookie 令牌">
                  <el-input v-model="checkForm.zookie" placeholder="可选, X-Authz-Zookie" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="调试路径">
                  <el-switch v-model="checkForm.debugTrace" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item>
              <el-button type="primary" :loading="checking" @click="handleCheck">执行判定</el-button>
            </el-form-item>
          </el-form>

          <el-card v-if="checkResult" shadow="never" class="rebac-result-card">
            <div class="rebac-result-summary">
              <el-tag :type="checkResult.allowed ? 'success' : 'danger'" size="large" effect="dark">
                {{ checkResult.allowed ? 'ALLOW (允许)' : 'DENY (拒绝)' }}
              </el-tag>
              <span>命中层级: <b>{{ checkResult.cacheTier }}</b></span>
              <span>水位 Revision: <b>{{ checkResult.resolvedRevision }}</b></span>
              <span v-if="checkResult.validUntilEpochMs">
                有效期至: <b>{{ new Date(checkResult.validUntilEpochMs).toLocaleString() }}</b>
              </span>
            </div>
            <div v-if="checkResult.trace?.length" class="rebac-trace">
              <div class="rebac-trace-title">推导 Trace</div>
              <pre>{{ checkResult.trace.join('\n') }}</pre>
            </div>
          </el-card>
        </div>
      </el-tab-pane>

      <!-- 3. Expand Userset Tree -->
      <el-tab-pane label="Expand 权限溯源" name="expand">
        <div class="rebac-panel">
          <el-form inline size="small" class="mb-3">
            <el-form-item label="资源类型">
              <el-input v-model="expandForm.objectType" placeholder="project" style="width: 140px" />
            </el-form-item>
            <el-form-item label="资源 ID">
              <el-input v-model="expandForm.objectId" placeholder="p1" style="width: 160px" />
            </el-form-item>
            <el-form-item label="关系">
              <el-input v-model="expandForm.relation" placeholder="can_read" style="width: 140px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="expanding" @click="handleExpand">展开溯源树</el-button>
            </el-form-item>
          </el-form>

          <el-tree
            v-if="expandTreeData.length"
            :data="expandTreeData"
            default-expand-all
            node-key="key"
          >
            <template #default="{ data }">
              <div class="rebac-tree-node">
                <el-tag size="small" effect="plain">{{ data.nodeType }}</el-tag>
                <span class="font-medium">{{ data.objectRef }}#{{ data.relation }}</span>
                <span v-if="data.subjects?.length" class="rebac-subjects">
                  → {{ data.subjects.join(', ') }}
                </span>
              </div>
            </template>
          </el-tree>
          <el-empty v-else description="输入资源与关系后点击展开" :image-size="72" />
        </div>
      </el-tab-pane>

      <!-- 4. Tuples & Changelogs -->
      <el-tab-pane label="关系元组与审计" name="tuples">
        <div class="rebac-panel mb-4">
          <div class="rebac-panel-header">
            <span>关系元组查询与快捷维护</span>
            <el-button size="small" @click="loadTuples">查询</el-button>
          </div>
          <el-form inline size="small" class="mb-2">
            <el-form-item label="objectType">
              <el-input v-model="tupleFilter.objectType" style="width: 120px" clearable />
            </el-form-item>
            <el-form-item label="objectId">
              <el-input v-model="tupleFilter.objectId" style="width: 130px" clearable />
            </el-form-item>
            <el-form-item label="relation">
              <el-input v-model="tupleFilter.relation" style="width: 120px" clearable />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="quickGrantVisible = true">新增元组</el-button>
            </el-form-item>
          </el-form>
          <el-table :data="tuples" v-loading="loadingTuples" size="small" border max-height="260">
            <el-table-column prop="objectType" label="资源类型" width="110" />
            <el-table-column prop="objectId" label="资源 ID" width="140" />
            <el-table-column prop="relation" label="关系" width="110" />
            <el-table-column prop="subjectType" label="主体类型" width="100" />
            <el-table-column prop="subjectId" label="主体 ID" width="130" />
            <el-table-column prop="subjectRelation" label="Userset" width="95" />
            <el-table-column prop="conditionName" label="条件" width="100" />
            <el-table-column prop="createdRevision" label="Rev" width="70" />
            <el-table-column label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="danger" size="small" @click="handleDeleteTuple(row)">撤销</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="rebac-panel">
          <div class="rebac-panel-header">
            <span>审计流水 (mate_authz_changelog)</span>
            <el-button size="small" @click="loadChangelogs">刷新流水</el-button>
          </div>
          <el-table :data="changelogs" v-loading="loadingLogs" size="small" border max-height="260">
            <el-table-column prop="revision" label="Rev" width="75" />
            <el-table-column label="操作" width="85">
              <template #default="{ row }">
                <el-tag size="small" :type="row.op === 'WRITE' ? 'success' : 'danger'">{{ row.op }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="三元组">
              <template #default="{ row }">
                <code>
                  {{ row.objectType }}:{{ row.objectId }}#{{ row.relation }}
                  @ {{ row.subjectType }}:{{ row.subjectId }}{{ row.subjectRelation ? '#' + row.subjectRelation : '' }}
                </code>
              </template>
            </el-table-column>
            <el-table-column prop="operatorId" label="操作人" width="120" />
            <el-table-column prop="createdAt" label="时间" width="170" />
          </el-table>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="quickGrantVisible" title="新增关系元组" width="480px">
      <el-form :model="grantForm" label-width="110px" size="small">
        <el-form-item label="objectType"><el-input v-model="grantForm.objectType" /></el-form-item>
        <el-form-item label="objectId"><el-input v-model="grantForm.objectId" /></el-form-item>
        <el-form-item label="relation"><el-input v-model="grantForm.relation" /></el-form-item>
        <el-form-item label="subjectType"><el-input v-model="grantForm.subjectType" /></el-form-item>
        <el-form-item label="subjectId"><el-input v-model="grantForm.subjectId" /></el-form-item>
        <el-form-item label="subjectRelation"><el-input v-model="grantForm.subjectRelation" placeholder="可选" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="quickGrantVisible = false">取消</el-button>
        <el-button type="primary" @click="handleGrantTuple">写入</el-button>
      </template>
    </el-dialog>
  </MatePageCard>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  authzApi,
  type AuthzChangelogItem,
  type AuthzCheckResp,
  type AuthzConsistencyLevel,
  type AuthzModelItem,
  type AuthzTupleItem,
  type UsersetTreeNode,
} from '@matecloud/core'
import { MatePageCard } from '@matecloud/ui'

defineOptions({ name: 'RebacAuthzView' })

const DEFAULT_DSL = `schema 1.0

type user
type agent

type tenant
  relations
    define admin: [user]
    define member: [user] or admin

type dept
  relations
    define parent: [dept]
    define manager: [user]
    define member: [user] or manager or member from parent

type group
  relations
    define owner: [user]
    define member: [user, dept#member] or owner

type workspace
  relations
    define tenant: [tenant]
    define admin: [user] or admin from tenant
    define member: [user, dept#member, group#member] or admin

type project
  relations
    define workspace: [workspace]
    define owner: [user] or admin from workspace
    define maintainer: [user, agent] or owner
    define viewer: [user, agent, dept#member, group#member] or maintainer or member from workspace
    define blocked: [user, agent]
    define can_read: viewer but not blocked
    define can_write: maintainer but not blocked
    define can_manage: owner but not blocked

type connector
  relations
    define workspace: [workspace]
    define owner: [user]
    define shared_with: [user, dept#member, group#member, workspace#member, user:* with not_expired]
    define can_use: owner or shared_with or admin from workspace
    define can_edit: owner or admin from workspace`

const activeTab = ref('models')
const tenantId = ref('1')
const syncingOrg = ref(false)

// Models
const models = ref<AuthzModelItem[]>([])
const loadingModels = ref(false)
const savingModel = ref(false)
const forceActivate = ref(false)
const modelForm = reactive({ modelVersion: 'v1', remark: '', dslText: DEFAULT_DSL })

// Check simulator
const checkForm = reactive({
  objectType: 'project',
  objectId: '',
  relation: 'can_read',
  subjectType: 'user',
  subjectId: '',
  subjectRelation: '',
  consistency: 'MINIMIZE_LATENCY' as AuthzConsistencyLevel,
  zookie: '',
  debugTrace: true,
})
const checking = ref(false)
const checkResult = ref<AuthzCheckResp | null>(null)

// Expand tree
const expandForm = reactive({ objectType: 'project', objectId: '', relation: 'can_read' })
const expanding = ref(false)
interface TreeDisplayNode extends UsersetTreeNode {
  key: string
  children?: TreeDisplayNode[]
}
const expandTreeData = ref<TreeDisplayNode[]>([])

// Tuples & changelogs
const tuples = ref<AuthzTupleItem[]>([])
const loadingTuples = ref(false)
const tupleFilter = reactive({ objectType: '', objectId: '', relation: '' })
const changelogs = ref<AuthzChangelogItem[]>([])
const loadingLogs = ref(false)

const quickGrantVisible = ref(false)
const grantForm = reactive({
  objectType: 'project',
  objectId: '',
  relation: 'viewer',
  subjectType: 'user',
  subjectId: '',
  subjectRelation: '',
})

const currentTenant = () => (tenantId.value?.trim() || undefined)

function fillDefaultDsl() {
  modelForm.dslText = DEFAULT_DSL
}

function selectModel(row: AuthzModelItem) {
  modelForm.modelVersion = row.modelVersion
  modelForm.remark = row.remark || ''
  modelForm.dslText = row.dslText
}

async function loadModels() {
  loadingModels.value = true
  try {
    const res = await authzApi.listModels(currentTenant())
    models.value = res.data || []
  } finally {
    loadingModels.value = false
  }
}

async function handleSaveDraft() {
  savingModel.value = true
  try {
    await authzApi.saveDraft(
      { modelVersion: modelForm.modelVersion, dslText: modelForm.dslText, remark: modelForm.remark },
      currentTenant(),
    )
    ElMessage.success('草稿已保存并通过 DSL 静态校验')
    await loadModels()
  } finally {
    savingModel.value = false
  }
}

async function handleActivate(version: string) {
  const res = await authzApi.activateModel(version, { tenantId: currentTenant(), force: forceActivate.value })
  ElMessage.success(`模型 ${version} 已激活 (rev=${res.data?.revision})`)
  await loadModels()
}

async function handleRollback(version: string) {
  const res = await authzApi.rollbackModel(version, currentTenant())
  ElMessage.success(`已回滚至模型 ${version} (rev=${res.data?.revision})`)
  await loadModels()
}

async function handleCheck() {
  checking.value = true
  try {
    const res = await authzApi.check({ ...checkForm, tenantId: currentTenant() })
    checkResult.value = res.data
  } finally {
    checking.value = false
  }
}

function mapTree(node: UsersetTreeNode, prefix: string): TreeDisplayNode {
  return {
    ...node,
    key: `${prefix}-${node.nodeType}-${node.objectRef}-${node.relation}`,
    children: (node.children || []).map((c, idx) => mapTree(c, `${prefix}-${idx}`)),
  }
}

async function handleExpand() {
  expanding.value = true
  try {
    const res = await authzApi.expand({ ...expandForm, tenantId: currentTenant() })
    expandTreeData.value = res.data?.root ? [mapTree(res.data.root, 'root')] : []
  } finally {
    expanding.value = false
  }
}

async function loadTuples() {
  loadingTuples.value = true
  try {
    const res = await authzApi.listTuples({
      tenantId: currentTenant(),
      objectType: tupleFilter.objectType || undefined,
      objectId: tupleFilter.objectId || undefined,
      relation: tupleFilter.relation || undefined,
      limit: 200,
    })
    tuples.value = res.data || []
  } finally {
    loadingTuples.value = false
  }
}

async function loadChangelogs() {
  loadingLogs.value = true
  try {
    const res = await authzApi.listChangelogs({ tenantId: currentTenant(), limit: 100 })
    changelogs.value = res.data || []
  } finally {
    loadingLogs.value = false
  }
}

async function handleGrantTuple() {
  await authzApi.writeTuples({
    tenantId: currentTenant(),
    writes: [{ ...grantForm }],
  })
  ElMessage.success('关系元组已写入')
  quickGrantVisible.value = false
  await Promise.all([loadTuples(), loadChangelogs()])
}

async function handleDeleteTuple(row: AuthzTupleItem) {
  await authzApi.writeTuples({
    tenantId: currentTenant(),
    deletes: [
      {
        objectType: row.objectType,
        objectId: row.objectId,
        relation: row.relation,
        subjectType: row.subjectType,
        subjectId: row.subjectId,
        subjectRelation: row.subjectRelation || '',
      },
    ],
  })
  ElMessage.success('关系元组已撤销')
  await Promise.all([loadTuples(), loadChangelogs()])
}

async function handleSyncOrg() {
  syncingOrg.value = true
  try {
    const res = await authzApi.syncOrg(currentTenant())
    const d = res.data
    ElMessage.success(`组织同步完成：部门边 ${d?.deptEdges ?? 0} 条，成员边 ${d?.memberEdges ?? 0} 条 (rev=${d?.revision})`)
    await Promise.all([loadTuples(), loadChangelogs()])
  } finally {
    syncingOrg.value = false
  }
}

onMounted(() => {
  void loadModels()
  void loadTuples()
  void loadChangelogs()
})
</script>

<style scoped>
.rebac-grid {
  display: grid;
  grid-template-columns: minmax(320px, 1fr) minmax(420px, 1.4fr);
  gap: 16px;
}

.rebac-panel {
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  padding: 14px;
}

.rebac-panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
  margin-bottom: 12px;
}

.rebac-inline-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.rebac-code-input :deep(textarea) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  line-height: 1.5;
}

.rebac-result-card {
  margin-top: 12px;
}

.rebac-result-summary {
  display: flex;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
}

.rebac-trace {
  margin-top: 12px;
}

.rebac-trace-title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 4px;
}

.rebac-trace pre {
  margin: 0;
  padding: 10px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  font-size: 12px;
  overflow-x: auto;
}

.rebac-tree-node {
  display: flex;
  align-items: center;
  gap: 8px;
}

.rebac-subjects {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
