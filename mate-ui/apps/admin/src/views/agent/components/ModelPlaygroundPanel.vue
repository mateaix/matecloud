<template>
  <div class="mpg-wrap">
    <el-form label-position="top">
      <el-form-item label="选择已启用模型">
        <AiModelPicker
          v-model="modelRef"
          :options="models"
          :resolve-logo="getProviderLogo"
          placeholder="搜索并选择供应商 / 模型"
          style="width: 460px; max-width: 100%"
        />
      </el-form-item>
      <el-form-item label="System Prompt">
        <el-input v-model="systemPrompt" type="textarea" :rows="2" />
      </el-form-item>
      <el-form-item label="User Prompt">
        <el-input
          v-model="userPrompt"
          type="textarea"
          :rows="4"
          placeholder="输入测试问题验证真实大模型返回与 Token 计费..."
        />
      </el-form-item>
      <el-button type="primary" :loading="busy" :disabled="!modelRef" @click="run">
        发送真实请求
      </el-button>
    </el-form>

    <div v-if="result" class="mpg-output">
      <div class="mpg-meta">
        <MateBadge type="success">LIVE · {{ result.providerCode }}/{{ result.model }}</MateBadge>
        <span>耗时 {{ result.latencyMs }}ms</span>
        <span>Tokens：{{ result.promptTokens }} in + {{ result.completionTokens }} out = {{ result.totalTokens }}</span>
      </div>
      <pre class="mpg-pre">{{ result.content }}</pre>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { AiModelPicker, MateBadge, MateMessage } from '@matecloud/ui'
import { agentApi, type LlmCompletionResult, type ResolvedModelOption } from '@matecloud/core'
import { getProviderLogo } from '@/utils/providerIcons'

const props = defineProps<{
  models: ResolvedModelOption[]
}>()

const modelRef = ref('')
const systemPrompt = ref('你是 MateCloud 智能体平台的 AI 助手，请简洁专业地用中文回答。')
const userPrompt = ref('请用一句话介绍你自己。')
const busy = ref(false)
const result = ref<LlmCompletionResult | null>(null)

watch(
  () => props.models,
  (list) => {
    if (!modelRef.value && list.length > 0) {
      modelRef.value = list[0].ref
    }
  },
  { immediate: true },
)

async function run() {
  const opt = props.models.find((m) => m.ref === modelRef.value)
  if (!opt) return
  busy.value = true
  try {
    const res = await agentApi.modelChatTest({
      providerId: opt.providerId,
      model: opt.modelId,
      systemPrompt: systemPrompt.value,
      userPrompt: userPrompt.value,
    })
    result.value = res.data
    MateMessage.success(`调用成功（${res.data.latencyMs}ms）`)
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
.mpg-wrap {
  max-width: 780px;
  padding-top: 8px;
}
.mpg-output {
  margin-top: 16px;
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  overflow: hidden;
}
.mpg-meta {
  display: flex;
  gap: 14px;
  align-items: center;
  flex-wrap: wrap;
  padding: 8px 12px;
  background: var(--mc-bg-soft, #f9fafb);
  font-size: 12px;
  color: var(--mc-text-secondary, #354052);
}
.mpg-pre {
  margin: 0;
  padding: 14px;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 13px;
  line-height: 1.6;
  color: var(--mc-text-primary, #101828);
  background: var(--mc-bg-elevated, #ffffff);
}
</style>
