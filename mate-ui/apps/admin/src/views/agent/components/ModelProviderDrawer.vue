<template>
  <MateDrawer
    :model-value="modelValue"
    :title="editingProvider ? '编辑模型供应商' : '配置模型供应商'"
    size="640px"
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
  >
    <div class="mpd-vendor-preview">
      <img :src="getProviderLogo(form.providerCode)" :alt="form.displayName || form.providerCode" class="mpd-logo" />
      <div class="mpd-meta">
        <div class="mpd-name">{{ form.displayName || '自定义模型供应商' }}</div>
        <div class="mpd-sub">{{ form.providerCode || '未填写编码' }} · {{ form.protocol }} · {{ form.purpose }}</div>
      </div>
      <el-button
        size="small"
        type="primary"
        plain
        :loading="draftTesting"
        style="margin-left: auto"
        @click="handleTestDraft()"
      >
        <Zap :size="13" /> 保存前测活
      </el-button>
    </div>

    <div v-if="draftTestResult" class="mpd-test-banner" :class="draftTestResult.ok ? 'is-ok' : 'is-fail'">
      <strong>
        {{ draftTestResult.ok ? `测活成功 (${draftTestResult.latencyMs}ms)` : `测活失败 (${draftTestResult.failureKind || 'ERROR'})` }}
      </strong>
      <span>{{ draftTestResult.message }}</span>
    </div>

    <el-form :model="form" label-position="top">
      <div class="mpd-two-col">
        <el-form-item label="供应商编码 (providerCode)" required>
          <el-input
            v-model="form.providerCode"
            :disabled="Boolean(editingProvider)"
            placeholder="如 deepseek / openai / ollama"
          />
        </el-form-item>
        <el-form-item label="显示名称" required>
          <el-input v-model="form.displayName" placeholder="如 DeepSeek 深度求索" />
        </el-form-item>
      </div>
      <div class="mpd-two-col">
        <el-form-item label="协议类型">
          <el-select v-model="form.protocol" style="width: 100%">
            <el-option label="OpenAI 兼容 (Chat Completions)" value="OPENAI_COMPAT" />
            <el-option label="Anthropic Messages 原生" value="ANTHROPIC" />
            <el-option label="Ollama 本地服务" value="OLLAMA" />
          </el-select>
        </el-form-item>
        <el-form-item label="用途">
          <el-select v-model="form.purpose" style="width: 100%">
            <el-option label="对话 / 推理 (CHAT)" value="CHAT" />
            <el-option label="向量嵌入 / 精排 (EMBEDDING)" value="EMBEDDING" />
          </el-select>
        </el-form-item>
      </div>
      <el-form-item label="API Base URL" required>
        <el-input v-model="form.baseUrl" autocomplete="off" placeholder="https://api.deepseek.com/v1" />
      </el-form-item>
      <el-form-item label="API Key（AES-256-GCM 加密存储；编辑时留空或 ****** 保持原值）">
        <el-input
          v-model="form.apiKey"
          name="llm-provider-api-key"
          type="password"
          autocomplete="new-password"
          show-password
          :placeholder="editingProvider ? '******（留空保持不变）' : 'sk-...（本地 Ollama 可留空）'"
        />
      </el-form-item>

      <el-form-item label="模型列表与能力配置（支持自动识别推理 / 视觉 / 向量 / 精排，星标设为默认）">
        <AiModelListEditor
          v-model="form.models"
          v-model:default-model="form.defaultModel"
          :purpose="form.purpose"
          :protocol="form.protocol"
          :can-test="Boolean(form.baseUrl)"
          :fetching="draftFetching"
          :testing-model-id="draftTestingModelId"
          :test-results="draftModelTestResults"
          @fetch-remote="handleFetchDraftModels"
          @test-model="handleTestDraft"
        />
      </el-form-item>

      <button type="button" class="mpd-advanced-toggle" @click="showAdvanced = !showAdvanced">
        <ChevronDown v-if="showAdvanced" :size="14" />
        <ChevronRight v-else :size="14" />
        高级与故障切换配置
      </button>

      <div v-if="showAdvanced" class="mpd-advanced-box">
        <div class="mpd-two-col">
          <el-form-item label="故障切换优先级（数字越小越优先）">
            <el-input-number v-model="form.priority" :min="1" :max="999" style="width: 100%" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.note" placeholder="可选" />
          </el-form-item>
        </div>
        <div class="mpd-switch-row">
          <el-checkbox v-model="form.failoverEnabled">允许自动故障切换（Failover）</el-checkbox>
          <el-checkbox v-model="form.streamUsage">启用流式 Token 统计（streamUsage）</el-checkbox>
        </div>
      </div>
    </el-form>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
    </template>
  </MateDrawer>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ChevronDown, ChevronRight, Zap } from 'lucide-vue-next'
import { AiModelListEditor, MateDrawer, MateMessage } from '@matecloud/ui'
import {
  agentApi,
  type DraftTestResult,
  type LlmModelItem,
  type LlmProtocol,
  type LlmProviderPreset,
  type LlmProviderSave,
  type LlmProviderView,
  type LlmPurpose,
} from '@matecloud/core'
import { getProviderLogo } from '@/utils/providerIcons'

const props = defineProps<{
  modelValue: boolean
  editingProvider: LlmProviderView | null
  initialPreset: LlmProviderPreset | null
  defaultPurpose: LlmPurpose
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'saved'): void
}>()

const saving = ref(false)
const draftTesting = ref(false)
const draftFetching = ref(false)
const draftTestingModelId = ref<string | null>(null)
const draftTestResult = ref<DraftTestResult | null>(null)
const draftModelTestResults = ref<Record<string, 'ok' | 'fail'>>({})
const showAdvanced = ref(false)

const form = reactive<LlmProviderSave>({
  providerCode: '',
  displayName: '',
  protocol: 'OPENAI_COMPAT',
  purpose: 'CHAT',
  baseUrl: 'https://api.openai.com/v1',
  apiKey: '',
  models: [],
  defaultModel: '',
  note: '',
  priority: 100,
  failoverEnabled: true,
  streamUsage: true,
})

function resetFromProps() {
  draftTestResult.value = null
  draftModelTestResults.value = {}
  draftTestingModelId.value = null
  showAdvanced.value = false

  if (props.editingProvider) {
    const p = props.editingProvider
    Object.assign(form, {
      providerCode: p.providerCode,
      displayName: p.displayName,
      protocol: p.protocol,
      purpose: p.purpose,
      baseUrl: p.baseUrl,
      apiKey: p.apiKeySet ? '******' : '',
      models: (p.models || []).map((m) => ({ ...m })),
      defaultModel: p.defaultModel || '',
      note: p.note || '',
      priority: p.priority ?? 100,
      failoverEnabled: p.failoverEnabled !== false,
      streamUsage: p.streamUsage !== false,
    })
  } else if (props.initialPreset) {
    const pr = props.initialPreset
    Object.assign(form, {
      providerCode: pr.code,
      displayName: pr.nameZh,
      protocol: pr.protocol,
      purpose: pr.purpose,
      baseUrl: pr.defaultBaseUrl,
      apiKey: '',
      models: pr.models.map((m) => ({ ...m })),
      defaultModel: pr.models[0]?.id || '',
      note: '',
      priority: 100,
      failoverEnabled: true,
      streamUsage: true,
    })
  } else {
    Object.assign(form, {
      providerCode: '',
      displayName: '',
      protocol: 'OPENAI_COMPAT' as LlmProtocol,
      purpose: props.defaultPurpose,
      baseUrl: 'http://host.docker.internal:3000/v1',
      apiKey: '',
      models: [],
      defaultModel: '',
      note: '',
      priority: 100,
      failoverEnabled: true,
      streamUsage: true,
    })
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) resetFromProps()
  },
)

async function handleTestDraft(modelId?: string) {
  if (!form.baseUrl.trim()) {
    MateMessage.warning('请先填写 API Base URL')
    return
  }
  const targetModel = modelId || form.defaultModel || form.models[0]?.id || ''
  if (!targetModel) {
    MateMessage.warning('请先添加或填写至少一个模型 ID 用于测活')
    return
  }
  if (modelId) draftTestingModelId.value = modelId
  else draftTesting.value = true
  try {
    const res = await agentApi.testDraftModelProvider({
      providerId: props.editingProvider?.id,
      protocol: form.protocol,
      purpose: form.purpose,
      baseUrl: form.baseUrl,
      apiKey: form.apiKey,
      model: targetModel,
    })
    draftTestResult.value = res.data
    draftModelTestResults.value = {
      ...draftModelTestResults.value,
      [targetModel]: res.data.ok ? 'ok' : 'fail',
    }
    if (res.data.ok) MateMessage.success(res.data.message || '测活成功')
    else MateMessage.error(res.data.message || '测活失败')
  } finally {
    draftTesting.value = false
    draftTestingModelId.value = null
  }
}

async function handleFetchDraftModels() {
  if (!form.baseUrl.trim()) {
    MateMessage.warning('请先填写 API Base URL')
    return
  }
  draftFetching.value = true
  try {
    const res = await agentApi.fetchDraftModels({
      providerId: props.editingProvider?.id,
      protocol: form.protocol,
      purpose: form.purpose,
      baseUrl: form.baseUrl,
      apiKey: form.apiKey,
    })
    const discovered: LlmModelItem[] = res.data || []
    const merged = new Map<string, LlmModelItem>()
    for (const existing of form.models) {
      merged.set(existing.id, existing)
    }
    let added = 0
    for (const item of discovered) {
      if (!merged.has(item.id)) {
        merged.set(item.id, item)
        added++
      }
    }
    form.models = Array.from(merged.values())
    if (!form.defaultModel && form.models.length) {
      form.defaultModel = form.models[0].id
    }
    MateMessage.success(`拉取成功：发现 ${discovered.length} 个模型，新增 ${added} 个`)
  } finally {
    draftFetching.value = false
  }
}

async function handleSave() {
  if (!form.providerCode.trim() || !form.displayName.trim() || !form.baseUrl.trim()) {
    MateMessage.warning('请填写编码、名称与 Base URL')
    return
  }
  saving.value = true
  try {
    const payload: LlmProviderSave = {
      ...form,
      defaultModel: form.defaultModel || form.models[0]?.id || '',
    }
    if (props.editingProvider) {
      await agentApi.updateModelProvider(props.editingProvider.id, payload)
      MateMessage.success('模型供应商已更新')
    } else {
      await agentApi.createModelProvider(payload)
      MateMessage.success('模型供应商已创建')
    }
    emit('update:modelValue', false)
    emit('saved')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.mpd-vendor-preview {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  margin-bottom: 12px;
  border-radius: 10px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
}
.mpd-logo {
  width: 28px;
  height: 28px;
  object-fit: contain;
  border-radius: 6px;
  background: var(--mc-logo-plate, #fff);
  padding: 2px;
}
.mpd-meta {
  min-width: 0;
}
.mpd-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
}
.mpd-sub {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
  margin-top: 2px;
}
.mpd-test-banner {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12px;
  margin-bottom: 12px;
  word-break: break-word;
}
.mpd-test-banner.is-ok {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  border: 1px solid color-mix(in srgb, var(--mc-success, #17b26a) 28%, transparent);
}
.mpd-test-banner.is-fail {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
  border: 1px solid color-mix(in srgb, var(--mc-danger, #f04438) 28%, transparent);
}
.mpd-two-col {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.mpd-advanced-toggle {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 0;
  background: transparent;
  padding: 4px 0 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--mc-text-secondary, #354052);
  cursor: pointer;
}
.mpd-advanced-toggle:hover {
  color: var(--mc-primary, #155aef);
}
.mpd-advanced-box {
  padding: 12px;
  border-radius: 10px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-soft, #f9fafb);
  margin-bottom: 12px;
}
.mpd-switch-row {
  display: flex;
  gap: 20px;
  flex-wrap: wrap;
}
</style>
