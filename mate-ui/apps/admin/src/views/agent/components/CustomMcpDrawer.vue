<template>
  <MateDrawer
    :model-value="modelValue"
    :title="editing ? `编辑自定义 MCP · ${editing.name}` : '新建自定义 MCP 服务'"
    size="560px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <div class="cmd-body">
      <div class="cmd-mode-bar">
        <el-radio-group v-model="inputMode" size="small">
          <el-radio-button value="form">可视化表单</el-radio-button>
          <el-radio-button value="json">导入 mcpServers JSON</el-radio-button>
        </el-radio-group>
      </div>

      <div v-if="inputMode === 'json'" class="cmd-json-box">
        <el-input
          v-model="jsonDraft"
          type="textarea"
          :rows="9"
          placeholder='{"mcpServers": {"docs": {"url": "https://mcp.example.com/mcp", "headers": {"Authorization": "Bearer ..."}}}}'
        />
        <div class="cmd-json-actions">
          <el-button size="small" type="primary" @click="parseJsonImport">解析并填入表单</el-button>
          <el-button size="small" type="success" :loading="batchImporting" @click="handleBatchImport">一键批量导入全部</el-button>
          <el-button size="small" plain @click="exportCurrentToJson">从表单生成 JSON</el-button>
        </div>
      </div>

      <el-form v-else :model="form" label-position="top" autocomplete="off">
        <div class="cmd-grid-2">
          <el-form-item label="服务标识 (name)" required>
            <el-input v-model="form.name" placeholder="仅字母数字/._-，如 my-mcp" />
          </el-form-item>
          <el-form-item label="展示名称">
            <el-input v-model="form.displayName" placeholder="例如：企业内部知识 MCP" />
          </el-form-item>
        </div>

        <el-form-item label="描述">
          <el-input v-model="form.description" placeholder="说明该 MCP 服务提供的能力" />
        </el-form-item>

        <el-form-item label="传输协议" required>
          <el-radio-group v-model="form.transportType">
            <el-radio-button value="STREAMABLE_HTTP">Streamable HTTP</el-radio-button>
            <el-radio-button value="SSE">SSE</el-radio-button>
            <el-radio-button value="STDIO">STDIO 进程</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <template v-if="form.transportType !== 'STDIO'">
          <el-form-item label="端点 URL" required>
            <el-input v-model="form.endpointUrl" placeholder="https://mcp.example.com/mcp" />
          </el-form-item>
          <div class="cmd-kv-head">
            <span>自定义 HTTP Headers（敏感值加密存储）</span>
            <el-button size="small" link type="primary" @click="headers.push({ k: '', v: '' })">+ 添加 Header</el-button>
          </div>
          <div v-for="(h, idx) in headers" :key="`h-${idx}`" class="cmd-kv-row">
            <el-input v-model="h.k" size="small" placeholder="Authorization" />
            <el-input v-model="h.v" size="small" type="password" show-password autocomplete="new-password" placeholder="留空保留原有值" />
            <el-button size="small" link type="danger" @click="headers.splice(idx, 1)">移除</el-button>
          </div>
        </template>

        <template v-else>
          <div class="cmd-hint">安全策略：仅允许 npx / uvx / node / python / python3 / java / mcp-server-*，禁止 Shell 元字符及 LD_*/DYLD_* 变量。</div>
          <el-form-item label="启动命令" required>
            <el-input v-model="form.command" placeholder="例如：npx" />
          </el-form-item>
          <el-form-item label="启动参数（每行一个）">
            <el-input v-model="argsText" type="textarea" :rows="3" placeholder="-y&#10;@modelcontextprotocol/server-github" />
          </el-form-item>
          <div class="cmd-kv-head">
            <span>环境变量（敏感值加密存储）</span>
            <el-button size="small" link type="primary" @click="envs.push({ k: '', v: '' })">+ 添加 Env</el-button>
          </div>
          <div v-for="(ev, idx) in envs" :key="`e-${idx}`" class="cmd-kv-row">
            <el-input v-model="ev.k" size="small" placeholder="API_KEY" />
            <el-input v-model="ev.v" size="small" type="password" show-password autocomplete="new-password" placeholder="留空保留原有值" />
            <el-button size="small" link type="danger" @click="envs.splice(idx, 1)">移除</el-button>
          </div>
        </template>

        <div class="cmd-grid-2" style="margin-top: 12px">
          <el-form-item label="可见范围">
            <el-select v-model="form.visibility" style="width: 100%">
              <el-option label="仅自己可见 (OWNER)" value="OWNER" />
              <el-option label="租户全员共享 (ALL)" value="ALL" />
              <el-option label="指定分组 (GROUPS)" value="GROUPS" />
            </el-select>
          </el-form-item>
          <el-form-item label="对话默认挂载">
            <el-switch v-model="form.defaultOpen" />
          </el-form-item>
        </div>
        <el-form-item v-if="form.visibility === 'GROUPS'" label="允许访问的分组 ID（逗号分隔）">
          <el-input v-model="groupIdsText" placeholder="例如：sre-team, backend-dev" />
        </el-form-item>
      </el-form>

      <div v-if="probeResult" class="cmd-probe" :class="{ 'is-err': !probeResult.reachable }">
        <div class="cmd-probe-head">
          <strong>{{ probeResult.reachable ? '✓ 握手成功' : '✕ 连接失败' }}</strong>
          <span>{{ probeResult.latencyMs }}ms · {{ probeResult.toolCount || 0 }} 个工具</span>
        </div>
        <div>{{ probeResult.detail }}</div>
        <div v-if="probeResult.tools?.length" class="cmd-probe-tools">
          <code v-for="t in probeResult.tools.slice(0, 12)" :key="t.name" class="cmd-tool-chip">{{ t.name }}</code>
        </div>
      </div>
    </div>

    <template #footer>
      <div class="cmd-footer">
        <el-button :loading="testing" @click="handleTest">保存前测活</el-button>
        <div class="cmd-footer-right">
          <el-button @click="emit('update:modelValue', false)">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">
            {{ editing ? '保存修改' : '创建服务' }}
          </el-button>
        </div>
      </div>
    </template>
  </MateDrawer>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { MateDrawer, MateMessage } from '@matecloud/ui'
import {
  agentApi,
  type ConnectorInstanceView,
  type ConnectorProbeResult,
  type ConnectorTransportType,
  type ConnectorVisibility,
} from '@matecloud/core'

const props = defineProps<{
  modelValue: boolean
  editing?: ConnectorInstanceView | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'saved'): void
}>()

const inputMode = ref<'form' | 'json'>('form')
const jsonDraft = ref('')
const argsText = ref('')
const groupIdsText = ref('')
const headers = ref<Array<{ k: string; v: string }>>([])
const envs = ref<Array<{ k: string; v: string }>>([])
const testing = ref(false)
const saving = ref(false)
const batchImporting = ref(false)
const probeResult = ref<ConnectorProbeResult | null>(null)

const form = reactive({
  name: '',
  displayName: '',
  description: '',
  transportType: 'STREAMABLE_HTTP' as ConnectorTransportType,
  endpointUrl: '',
  command: '',
  visibility: 'OWNER' as ConnectorVisibility,
  defaultOpen: false,
})

watch(
  () => [props.modelValue, props.editing] as const,
  ([open]) => {
    if (!open) return
    inputMode.value = 'form'
    probeResult.value = null
    if (props.editing) {
      form.name = props.editing.name
      form.displayName = props.editing.displayName || props.editing.name
      form.description = props.editing.description || ''
      form.transportType = props.editing.transportType || 'STREAMABLE_HTTP'
      form.endpointUrl = props.editing.endpointUrl || ''
      form.command = props.editing.command || ''
      form.visibility = props.editing.visibility || 'OWNER'
      groupIdsText.value = (props.editing.groupIds || []).join(', ')
      form.defaultOpen = Boolean(props.editing.defaultOpen)
      argsText.value = (props.editing.args || []).join('\n')
      headers.value = Object.keys(props.editing.headerKeysMasked || {}).map((k) => ({ k, v: '' }))
      envs.value = Object.keys(props.editing.envKeysMasked || {}).map((k) => ({ k, v: '' }))
    } else {
      form.name = ''
      form.displayName = ''
      form.description = ''
      form.transportType = 'STREAMABLE_HTTP'
      form.endpointUrl = ''
      form.command = ''
      form.visibility = 'OWNER'
      groupIdsText.value = ''
      form.defaultOpen = false
      argsText.value = ''
      headers.value = []
      envs.value = []
    }
  },
  { immediate: true },
)

function kvToMap(list: Array<{ k: string; v: string }>): Record<string, string> {
  const out: Record<string, string> = {}
  for (const row of list) {
    if (row.k.trim() && row.v.trim()) {
      out[row.k.trim()] = row.v.trim()
    }
  }
  return out
}

function parseArgs(): string[] {
  return argsText.value
    .split('\n')
    .map((s) => s.trim())
    .filter(Boolean)
}

function parseJsonImport() {
  try {
    const raw = JSON.parse(jsonDraft.value)
    const servers = raw.mcpServers && typeof raw.mcpServers === 'object' ? raw.mcpServers : raw
    const firstKey = Object.keys(servers)[0]
    if (!firstKey) {
      MateMessage.warning('未找到有效的 mcpServers 定义')
      return
    }
    const spec = servers[firstKey]
    form.name = firstKey
    form.displayName = spec.display_name || spec.displayName || firstKey
    form.description = spec.description || ''
    if (spec.command) {
      form.transportType = 'STDIO'
      form.command = String(spec.command)
      argsText.value = Array.isArray(spec.args) ? spec.args.join('\n') : ''
      envs.value = spec.env ? Object.entries(spec.env).map(([k, v]) => ({ k, v: String(v) })) : []
    } else {
      form.transportType = String(spec.transport || '').toLowerCase() === 'sse' ? 'SSE' : 'STREAMABLE_HTTP'
      form.endpointUrl = String(spec.url || spec.endpointUrl || '')
      headers.value = spec.headers ? Object.entries(spec.headers).map(([k, v]) => ({ k, v: String(v) })) : []
    }
    inputMode.value = 'form'
    MateMessage.success(`已解析 MCP 服务「${firstKey}」`)
  } catch (e: any) {
    MateMessage.error(`JSON 解析失败: ${e?.message || e}`)
  }
}

function exportCurrentToJson() {
  const key = form.name.trim() || 'custom-server'
  const spec: Record<string, any> = form.transportType === 'STDIO'
    ? { command: form.command, args: parseArgs(), env: kvToMap(envs.value) }
    : { transport: form.transportType.toLowerCase(), url: form.endpointUrl, headers: kvToMap(headers.value) }
  jsonDraft.value = JSON.stringify({ mcpServers: { [key]: spec } }, null, 2)
}

async function handleBatchImport() {
  let servers: Record<string, any>
  try {
    const raw = JSON.parse(jsonDraft.value)
    servers = raw.mcpServers && typeof raw.mcpServers === 'object' ? raw.mcpServers : raw
  } catch (e: any) {
    MateMessage.error(`JSON 解析失败: ${e?.message || e}`)
    return
  }
  const keys = Object.keys(servers)
  if (!keys.length) {
    MateMessage.warning('未找到有效的 mcpServers 定义')
    return
  }
  batchImporting.value = true
  let ok = 0
  let skipped = 0
  try {
    for (const key of keys) {
      const spec = servers[key] || {}
      try {
        if (spec.command) {
          await agentApi.createCustomMcp({
            name: key,
            displayName: spec.display_name || spec.displayName || key,
            description: spec.description || '',
            transportType: 'STDIO',
            command: String(spec.command),
            args: Array.isArray(spec.args) ? spec.args.map(String) : [],
            env: spec.env && typeof spec.env === 'object' ? spec.env : {},
            visibility: form.visibility,
            defaultOpen: form.defaultOpen,
          })
        } else {
          await agentApi.createCustomMcp({
            name: key,
            displayName: spec.display_name || spec.displayName || key,
            description: spec.description || '',
            transportType: String(spec.transport || '').toLowerCase() === 'sse' ? 'SSE' : 'STREAMABLE_HTTP',
            endpointUrl: String(spec.url || spec.endpointUrl || ''),
            headers: spec.headers && typeof spec.headers === 'object' ? spec.headers : {},
            visibility: form.visibility,
            defaultOpen: form.defaultOpen,
          })
        }
        ok++
      } catch {
        skipped++
      }
    }
    MateMessage.success(`批量导入完成：成功 ${ok} 个，跳过 ${skipped} 个`)
    if (ok > 0) {
      emit('update:modelValue', false)
      emit('saved')
    }
  } finally {
    batchImporting.value = false
  }
}

async function handleTest() {
  testing.value = true
  probeResult.value = null
  try {
    const res = await agentApi.testCustomMcp({
      connectorId: props.editing?.id,
      name: form.name,
      transportType: form.transportType,
      endpointUrl: form.endpointUrl,
      headers: kvToMap(headers.value),
      command: form.command,
      args: parseArgs(),
      env: kvToMap(envs.value),
    })
    probeResult.value = res.data
    if (res.data.reachable) {
      MateMessage.success(`握手成功 (${res.data.latencyMs}ms)`)
    } else {
      MateMessage.warning(res.data.detail || '测试未通过')
    }
  } finally {
    testing.value = false
  }
}

async function handleSave() {
  if (!form.name.trim()) {
    MateMessage.warning('请填写 MCP 服务标识')
    return
  }
  saving.value = true
  try {
    const currentHeaderKeys = new Set(headers.value.map((r) => r.k.trim()).filter(Boolean))
    const currentEnvKeys = new Set(envs.value.map((r) => r.k.trim()).filter(Boolean))
    const clearHeaderKeys = props.editing
      ? Object.keys(props.editing.headerKeysMasked || {}).filter((k) => !currentHeaderKeys.has(k))
      : undefined
    const clearEnvKeys = props.editing
      ? Object.keys(props.editing.envKeysMasked || {}).filter((k) => !currentEnvKeys.has(k))
      : undefined
    const payload = {
      name: form.name.trim(),
      displayName: form.displayName.trim() || form.name.trim(),
      description: form.description,
      transportType: form.transportType,
      endpointUrl: form.transportType !== 'STDIO' ? form.endpointUrl.trim() : undefined,
      headers: form.transportType !== 'STDIO' ? kvToMap(headers.value) : undefined,
      clearHeaderKeys: form.transportType !== 'STDIO' && clearHeaderKeys?.length ? clearHeaderKeys : undefined,
      command: form.transportType === 'STDIO' ? form.command.trim() : undefined,
      args: form.transportType === 'STDIO' ? parseArgs() : undefined,
      env: form.transportType === 'STDIO' ? kvToMap(envs.value) : undefined,
      clearEnvKeys: form.transportType === 'STDIO' && clearEnvKeys?.length ? clearEnvKeys : undefined,
      visibility: form.visibility,
      groupIds: form.visibility === 'GROUPS' ? groupIdsText.value.split(',').map((s) => s.trim()).filter(Boolean) : [],
      defaultOpen: form.defaultOpen,
    }
    if (props.editing) {
      await agentApi.updateCustomMcp(props.editing.id, payload)
      MateMessage.success('自定义 MCP 服务已更新')
    } else {
      await agentApi.createCustomMcp(payload)
      MateMessage.success('自定义 MCP 服务已创建')
    }
    emit('update:modelValue', false)
    emit('saved')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.cmd-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.cmd-grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.cmd-json-box {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.cmd-json-actions {
  display: flex;
  gap: 8px;
}
.cmd-kv-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-secondary, #354052);
  margin: 6px 0;
}
.cmd-kv-row {
  display: grid;
  grid-template-columns: 1fr 1.4fr auto;
  gap: 6px;
  align-items: center;
  margin-bottom: 6px;
}
.cmd-hint {
  font-size: 11.5px;
  padding: 7px 10px;
  border-radius: 7px;
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
  margin-bottom: 8px;
}
.cmd-probe {
  padding: 10px 12px;
  border-radius: 9px;
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  font-size: 12px;
}
.cmd-probe.is-err {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.cmd-probe-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 4px;
}
.cmd-probe-tools {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin-top: 6px;
}
.cmd-tool-chip {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-primary, #101828);
}
.cmd-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}
.cmd-footer-right {
  display: flex;
  gap: 8px;
}
</style>
