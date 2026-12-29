<template>
  <MateDrawer
    :model-value="modelValue"
    :title="editing ? `配置 ${editing.displayName || editing.name}` : `接入 ${catalogEntry?.nameZh || catalogEntry?.name || '连接器'}`"
    size="540px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <div v-if="catalogEntry || editing" class="ccd-body">
      <div class="ccd-hero">
        <AiConnectorIcon
          :kind="editing?.kind || catalogEntry?.kind || 'custom'"
          :label="editing?.name || catalogEntry?.name"
          :color="catalogEntry?.color"
          size="lg"
          :resolve-icon="getConnectorIcon"
          :resolve-color="getConnectorColor"
        />
        <div class="ccd-hero-meta">
          <div class="ccd-hero-title">{{ catalogEntry?.nameZh || editing?.displayName || editing?.name }}</div>
          <div class="ccd-hero-desc">{{ catalogEntry?.description || editing?.description }}</div>
          <div v-if="catalogEntry?.quickAuthUrl || catalogEntry?.guideUrl" class="ccd-links">
            <a v-if="catalogEntry.quickAuthUrl" :href="catalogEntry.quickAuthUrl" target="_blank" rel="noopener noreferrer" class="ccd-link">
              快捷获取凭证 ↗
            </a>
            <a v-if="catalogEntry.guideUrl" :href="catalogEntry.guideUrl" target="_blank" rel="noopener noreferrer" class="ccd-link is-muted">
              接入文档 ↗
            </a>
          </div>
        </div>
      </div>

      <div v-if="catalogEntry?.authHint" class="ccd-hint">
        {{ catalogEntry.authHint }}
      </div>

      <el-form :model="form" label-position="top" autocomplete="off">
        <div class="ccd-grid-2">
          <el-form-item label="实例名称" required>
            <el-input v-model="form.name" placeholder="例如：团队 GitHub 主库" />
          </el-form-item>
          <el-form-item label="展示别名">
            <el-input v-model="form.displayName" placeholder="可选，卡片展示名" />
          </el-form-item>
        </div>

        <el-form-item v-if="showEndpoint" label="MCP / API 端点地址" :required="form.mcpMode === 'REMOTE'">
          <el-input v-model="form.endpointUrl" placeholder="https://mcp.example.com/mcp" />
        </el-form-item>

        <!-- Dynamic Credential Schema Fields -->
        <template v-if="credentialFields.length">
          <div class="ccd-section-title">认证凭证（AES-256-GCM 加密存储）</div>
          <el-form-item
            v-for="field in credentialFields"
            :key="field.key"
            :label="field.labelZh || field.label"
            :required="field.required && !editing"
          >
            <el-select
              v-if="field.type === 'select'"
              v-model="credDraft[field.key]"
              style="width: 100%"
            >
              <el-option v-for="opt in (field.options || [])" :key="opt" :label="opt" :value="opt" />
            </el-select>
            <el-input
              v-else-if="field.type === 'password' || field.secret"
              v-model="credDraft[field.key]"
              type="password"
              show-password
              autocomplete="new-password"
              :placeholder="editing?.credentialKeysMasked?.[field.key] ? `已保存 (${editing.credentialKeysMasked[field.key]})，留空保持不变` : (field.placeholder || '输入敏感凭证')"
            />
            <el-input
              v-else
              v-model="credDraft[field.key]"
              autocomplete="off"
              :placeholder="field.placeholder || ''"
            />
            <div v-if="field.helpText" class="ccd-field-help">{{ field.helpText }}</div>
          </el-form-item>
        </template>

        <el-form-item v-else-if="form.authKind !== 'NONE'" label="凭证 JSON 或 API Key">
          <el-input
            v-model="rawCredential"
            type="password"
            show-password
            autocomplete="new-password"
            :placeholder="editing?.hasCredentials ? '已加密保存，留空保持不变' : '输入 API Key / Token 或 JSON 对象'"
          />
        </el-form-item>

        <!-- OAuth2 Status & Actions -->
        <div v-if="editing && form.authKind === 'OAUTH2'" class="ccd-oauth-box">
          <div class="ccd-oauth-head">
            <span>OAuth2 授权状态</span>
            <MateBadge :type="oauthInfo?.authStatus === 'OK' ? 'success' : 'warning'">
              {{ oauthInfo?.authStatus || editing.authStatus || 'REQUIRED' }}
            </MateBadge>
          </div>
          <div class="ccd-oauth-actions">
            <el-button v-if="oauthInfo?.hasRefreshToken" size="small" :loading="refreshingOauth" @click="handleRefreshOAuth">
              刷新 Token
            </el-button>
            <el-button size="small" plain :loading="discoveringOauth" @click="handleDiscoverOAuth">
              自动发现端点
            </el-button>
            <el-button size="small" plain @click="oauthFormOpen = !oauthFormOpen">
              {{ oauthFormOpen ? '收起 PKCE 配置' : '发起 PKCE 授权' }}
            </el-button>
          </div>
          <div v-if="oauthFormOpen" class="ccd-oauth-form">
            <el-input v-model="oauthDraft.authorizeUrl" size="small" placeholder="Authorize URL (HTTPS)" />
            <el-input v-model="oauthDraft.tokenUrl" size="small" placeholder="Token URL (HTTPS)" />
            <div class="ccd-grid-2">
              <el-input v-model="oauthDraft.clientId" size="small" placeholder="Client ID" />
              <el-input v-model="oauthDraft.clientSecret" size="small" type="password" autocomplete="new-password" placeholder="Client Secret（可选）" />
            </div>
            <el-button size="small" type="primary" :loading="startingOauth" @click="handleStartOAuth">
              生成 PKCE 授权链接
            </el-button>
          </div>
        </div>

        <div class="ccd-section-title">挂载与共享策略</div>
        <div class="ccd-grid-2">
          <el-form-item label="可见范围">
            <el-select v-model="form.visibility" style="width: 100%">
              <el-option label="仅自己可见 (OWNER)" value="OWNER" />
              <el-option label="租户全员共享 (ALL)" value="ALL" />
              <el-option label="指定分组 (GROUPS)" value="GROUPS" />
            </el-select>
          </el-form-item>
          <el-form-item label="对话默认挂载">
            <div class="ccd-switch-row">
              <el-switch v-model="form.defaultOpen" />
              <span class="ccd-switch-tip">开启后新建对话自动注入此工具集</span>
            </div>
          </el-form-item>
        </div>

        <el-form-item v-if="form.visibility === 'GROUPS'" label="允许访问的分组 ID（逗号分隔）">
          <el-input v-model="groupIdsText" placeholder="例如：sre-team, backend-dev" />
        </el-form-item>

        <el-collapse class="ccd-adv">
          <el-collapse-item title="高级分布式运行参数（超时 / 并发 / 限流）" name="adv">
            <div class="ccd-grid-3">
              <el-form-item label="超时 (ms)">
                <el-input-number v-model="form.timeoutMs" :min="1000" :max="120000" :step="1000" style="width: 100%" />
              </el-form-item>
              <el-form-item label="最大并发">
                <el-input-number v-model="form.maxConcurrency" :min="1" :max="64" style="width: 100%" />
              </el-form-item>
              <el-form-item label="集群 QPS">
                <el-input-number v-model="form.rateLimitQps" :min="1" :max="500" style="width: 100%" />
              </el-form-item>
            </div>
          </el-collapse-item>
        </el-collapse>
      </el-form>

      <!-- Pre-save live probe result -->
      <div v-if="probeResult" class="ccd-probe" :class="{ 'is-err': !probeResult.reachable }">
        <div class="ccd-probe-head">
          <strong>{{ probeResult.reachable ? '✓ 测活成功' : '✕ 测活失败' }}</strong>
          <span>{{ probeResult.latencyMs }}ms · 发现 {{ probeResult.toolCount || 0 }} 个工具</span>
        </div>
        <div class="ccd-probe-detail">{{ probeResult.detail }}</div>
        <div v-if="probeResult.tools?.length" class="ccd-probe-tools">
          <code v-for="t in probeResult.tools.slice(0, 10)" :key="t.name" class="ccd-tool-chip">{{ t.name }}</code>
        </div>
      </div>
    </div>

    <template #footer>
      <div class="ccd-footer">
        <el-button :loading="testing" @click="handleTestDraft">保存前测活</el-button>
        <div class="ccd-footer-right">
          <el-button @click="emit('update:modelValue', false)">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">
            {{ editing ? '保存修改' : '确认接入' }}
          </el-button>
        </div>
      </div>
    </template>
  </MateDrawer>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { AiConnectorIcon, MateBadge, MateDrawer, MateMessage } from '@matecloud/ui'
import {
  agentApi,
  type ConnectorAuthKind,
  type ConnectorCatalogEntry,
  type ConnectorInstanceView,
  type ConnectorMcpMode,
  type ConnectorOAuthInfo,
  type ConnectorProbeResult,
  type ConnectorTransportType,
  type ConnectorVisibility,
} from '@matecloud/core'
import { getConnectorColor, getConnectorIcon } from '@/utils/connectorIcons'

const props = defineProps<{
  modelValue: boolean
  catalogEntry?: ConnectorCatalogEntry | null
  editing?: ConnectorInstanceView | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'saved'): void
}>()

const saving = ref(false)
const testing = ref(false)
const refreshingOauth = ref(false)
const discoveringOauth = ref(false)
const startingOauth = ref(false)
const oauthFormOpen = ref(false)
const probeResult = ref<ConnectorProbeResult | null>(null)
const oauthInfo = ref<ConnectorOAuthInfo | null>(null)
const rawCredential = ref('')
const groupIdsText = ref('')
const credDraft = reactive<Record<string, string>>({})

const form = reactive({
  name: '',
  displayName: '',
  description: '',
  authKind: 'API_KEY' as ConnectorAuthKind,
  mcpMode: 'REMOTE' as ConnectorMcpMode,
  transportType: 'STREAMABLE_HTTP' as ConnectorTransportType,
  endpointUrl: '',
  visibility: 'OWNER' as ConnectorVisibility,
  defaultOpen: false,
  timeoutMs: 15000,
  maxConcurrency: 8,
  rateLimitQps: 20,
})

const oauthDraft = reactive({
  authorizeUrl: '',
  tokenUrl: '',
  clientId: '',
  clientSecret: '',
})

const credentialFields = computed(() => props.catalogEntry?.credentialFields || [])
const showEndpoint = computed(() => form.transportType !== 'STDIO')

watch(
  () => [props.modelValue, props.editing, props.catalogEntry] as const,
  async ([open]) => {
    if (!open) return
    probeResult.value = null
    rawCredential.value = ''
    oauthFormOpen.value = false
    Object.keys(credDraft).forEach((k) => delete credDraft[k])
    if (props.editing) {
      form.name = props.editing.name
      form.displayName = props.editing.displayName || props.editing.name
      form.description = props.editing.description || ''
      form.authKind = props.editing.authKind
      form.mcpMode = props.editing.mcpMode
      form.transportType = props.editing.transportType || 'STREAMABLE_HTTP'
      form.endpointUrl = props.editing.endpointUrl || ''
      form.visibility = props.editing.visibility || 'OWNER'
      groupIdsText.value = (props.editing.groupIds || []).join(', ')
      form.defaultOpen = Boolean(props.editing.defaultOpen)
      form.timeoutMs = props.editing.timeoutMs || 15000
      form.maxConcurrency = props.editing.maxConcurrency || 8
      form.rateLimitQps = props.editing.rateLimitQps || 20
      for (const f of credentialFields.value) {
        credDraft[f.key] = ''
      }
      if (props.editing.authKind === 'OAUTH2') {
        const res = await agentApi.getConnectorAuthInfo(props.editing.id).catch(() => null)
        oauthInfo.value = res?.data || null
      }
    } else if (props.catalogEntry) {
      form.name = props.catalogEntry.nameZh || props.catalogEntry.name
      form.displayName = props.catalogEntry.nameZh || props.catalogEntry.name
      form.description = props.catalogEntry.description || ''
      form.authKind = props.catalogEntry.authKind
      form.mcpMode = props.catalogEntry.mcpMode
      form.transportType = props.catalogEntry.transportType || 'STREAMABLE_HTTP'
      form.endpointUrl = props.catalogEntry.defaultEndpoint || ''
      form.visibility = 'OWNER'
      groupIdsText.value = ''
      form.defaultOpen = false
      form.timeoutMs = 15000
      form.maxConcurrency = 8
      form.rateLimitQps = 20
      for (const f of credentialFields.value) {
        credDraft[f.key] = f.defaultValue || ''
      }
      oauthInfo.value = null
    }
  },
  { immediate: true },
)

function buildCredentialPayload(): Record<string, string> {
  const out: Record<string, string> = {}
  for (const [k, v] of Object.entries(credDraft)) {
    if (v !== undefined && v !== null && String(v).trim() !== '') {
      out[k] = String(v).trim()
    }
  }
  return out
}

async function handleTestDraft() {
  testing.value = true
  probeResult.value = null
  try {
    const res = await agentApi.testConnectorDraft({
      connectorId: props.editing?.id,
      kind: props.editing?.kind || props.catalogEntry?.kind,
      name: form.name,
      authKind: form.authKind,
      mcpMode: form.mcpMode,
      transportType: form.transportType,
      endpointUrl: form.endpointUrl || credDraft.base_url || '',
      rawCredentials: rawCredential.value || undefined,
      credentials: buildCredentialPayload(),
      timeoutMs: form.timeoutMs,
    })
    probeResult.value = res.data
    if (res.data.reachable) {
      MateMessage.success(`测活成功 (${res.data.latencyMs}ms)`)
    } else {
      MateMessage.warning(res.data.detail || '测活未通过')
    }
  } finally {
    testing.value = false
  }
}

async function handleSave() {
  if (!form.name.trim()) {
    MateMessage.warning('请填写实例名称')
    return
  }
  saving.value = true
  try {
    const resolvedEndpoint = form.endpointUrl.trim() || credDraft.base_url || ''
    const creds = buildCredentialPayload()
    if (props.editing) {
      await agentApi.updateConnector(props.editing.id, {
        name: form.name.trim(),
        displayName: form.displayName.trim() || form.name.trim(),
        description: form.description,
        authKind: form.authKind,
        mcpMode: form.mcpMode,
        transportType: form.transportType,
        endpointUrl: resolvedEndpoint,
        rawCredentials: rawCredential.value || undefined,
        credentials: Object.keys(creds).length ? creds : undefined,
        visibility: form.visibility,
        groupIds: form.visibility === 'GROUPS' ? groupIdsText.value.split(',').map((s) => s.trim()).filter(Boolean) : [],
        defaultOpen: form.defaultOpen,
        timeoutMs: form.timeoutMs,
        maxConcurrency: form.maxConcurrency,
        rateLimitQps: form.rateLimitQps,
      })
      MateMessage.success('连接器配置已更新，集群缓存已自动刷新')
    } else if (props.catalogEntry) {
      await agentApi.createConnector({
        kind: props.catalogEntry.kind,
        name: form.name.trim(),
        displayName: form.displayName.trim() || form.name.trim(),
        description: form.description,
        category: props.catalogEntry.category,
        authKind: form.authKind,
        mcpMode: form.mcpMode,
        transportType: form.transportType,
        endpointUrl: resolvedEndpoint,
        rawCredentials: rawCredential.value || undefined,
        credentials: Object.keys(creds).length ? creds : undefined,
        visibility: form.visibility,
        groupIds: form.visibility === 'GROUPS' ? groupIdsText.value.split(',').map((s) => s.trim()).filter(Boolean) : [],
        defaultOpen: form.defaultOpen,
        avatarIcon: props.catalogEntry.icon || props.catalogEntry.kind,
        timeoutMs: form.timeoutMs,
        maxConcurrency: form.maxConcurrency,
        rateLimitQps: form.rateLimitQps,
      })
      MateMessage.success('连接器已接入')
    }
    emit('update:modelValue', false)
    emit('saved')
  } finally {
    saving.value = false
  }
}

async function handleRefreshOAuth() {
  if (!props.editing) return
  refreshingOauth.value = true
  try {
    const res = await agentApi.refreshConnectorOAuth(props.editing.id)
    oauthInfo.value = res.data
    MateMessage.success('OAuth2 Token 已刷新')
    emit('saved')
  } finally {
    refreshingOauth.value = false
  }
}

async function handleDiscoverOAuth() {
  const target = form.endpointUrl.trim() || props.editing?.endpointUrl || ''
  if (!target) {
    MateMessage.warning('请先填写 HTTPS 端点地址')
    return
  }
  discoveringOauth.value = true
  try {
    const res = await agentApi.discoverConnectorOAuth(target)
    if (res.data.found) {
      oauthDraft.authorizeUrl = res.data.authorizationEndpoint
      oauthDraft.tokenUrl = res.data.tokenEndpoint
      oauthFormOpen.value = true
      MateMessage.success('已通过 RFC 9728/8414 自动填充 OAuth2 端点')
    } else {
      oauthFormOpen.value = true
      MateMessage.info(res.data.detail || '未发现公开元数据，请手动填写')
    }
  } finally {
    discoveringOauth.value = false
  }
}

async function handleStartOAuth() {
  if (!props.editing) return
  startingOauth.value = true
  try {
    const callbackUrl = `${window.location.origin}/api/v1/agent/connectors/oauth/callback?format=html`
    const res = await agentApi.startConnectorOAuth(props.editing.id, {
      authorizeUrl: oauthDraft.authorizeUrl,
      tokenUrl: oauthDraft.tokenUrl,
      clientId: oauthDraft.clientId,
      clientSecret: oauthDraft.clientSecret || undefined,
      redirectUri: callbackUrl,
    })
    window.open(res.data.authorizeUrl, '_blank', 'width=620,height=720,noopener,noreferrer')
    MateMessage.success('已打开 OAuth2 PKCE 授权窗口')
  } finally {
    startingOauth.value = false
  }
}

async function onOAuthMessage(event: MessageEvent) {
  if (event.origin !== window.location.origin) return
  const payload = event.data
  if (!payload || payload.type !== 'mate-connector-oauth') return
  if (payload.success) {
    MateMessage.success('OAuth2 授权已完成')
    if (props.editing && payload.connectorId === props.editing.id) {
      const res = await agentApi.getConnectorAuthInfo(props.editing.id).catch(() => null)
      oauthInfo.value = res?.data || null
    }
    emit('saved')
  } else if (payload.message) {
    MateMessage.warning(`OAuth2 授权失败: ${payload.message}`)
  }
}

onMounted(() => window.addEventListener('message', onOAuthMessage))
onBeforeUnmount(() => window.removeEventListener('message', onOAuthMessage))
</script>

<style scoped>
.ccd-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.ccd-hero {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px;
  border-radius: 10px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
}
.ccd-hero-meta {
  flex: 1;
  min-width: 0;
}
.ccd-hero-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--mc-text-primary, #101828);
}
.ccd-hero-desc {
  margin-top: 3px;
  font-size: 12px;
  color: var(--mc-text-secondary, #354052);
  line-height: 1.45;
}
.ccd-links {
  margin-top: 6px;
  display: flex;
  gap: 12px;
}
.ccd-link {
  font-size: 12px;
  color: var(--mc-primary, #155aef);
  text-decoration: none;
}
.ccd-link.is-muted {
  color: var(--mc-text-muted, #676f83);
}
.ccd-hint {
  font-size: 12px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.ccd-section-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-secondary, #354052);
  margin: 6px 0 8px;
}
.ccd-grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
.ccd-grid-3 {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}
.ccd-field-help {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  margin-top: 2px;
}
.ccd-switch-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 32px;
}
.ccd-switch-tip {
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
}
.ccd-oauth-box {
  padding: 10px 12px;
  border-radius: 9px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 10px;
}
.ccd-oauth-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  font-weight: 600;
}
.ccd-oauth-actions {
  display: flex;
  gap: 8px;
}
.ccd-oauth-form {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ccd-adv {
  border-top-color: var(--mc-border, #eaecf0);
}
.ccd-probe {
  padding: 10px 12px;
  border-radius: 9px;
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  font-size: 12px;
}
.ccd-probe.is-err {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.ccd-probe-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 4px;
}
.ccd-probe-tools {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin-top: 6px;
}
.ccd-tool-chip {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-primary, #101828);
}
.ccd-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}
.ccd-footer-right {
  display: flex;
  gap: 8px;
}
</style>
