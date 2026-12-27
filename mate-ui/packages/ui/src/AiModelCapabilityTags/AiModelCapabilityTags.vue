<template>
  <span class="ai-cap-tags" :class="{ 'is-compact': compact }">
    <span v-if="rerank" class="ai-cap-chip is-rerank" title="精排重排模型">重排</span>
    <span v-else-if="embedding" class="ai-cap-chip is-embed" title="向量嵌入模型">向量</span>
    <template v-else>
      <span v-if="reasoning" class="ai-cap-chip is-reason" title="支持深度思考 / 推理">推理</span>
      <span v-if="vision" class="ai-cap-chip is-vision" title="支持图片 / 视觉多模态">视觉</span>
      <span v-if="toolCall && !compact" class="ai-cap-chip is-tool" title="支持工具 / 函数调用">工具</span>
    </template>
    <span v-if="contextLabel" class="ai-cap-chip is-ctx" :title="`上下文窗口: ${contextWindow}`">
      {{ contextLabel }}
    </span>
    <span v-if="maxTokenLabel && !compact" class="ai-cap-chip is-out" :title="`最大输出 Tokens: ${maxTokens}`">
      ↗ {{ maxTokenLabel }}
    </span>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'

export interface AiModelCapabilityTagsProps {
  reasoning?: boolean
  vision?: boolean
  toolCall?: boolean
  embedding?: boolean
  rerank?: boolean
  contextWindow?: number | null
  maxTokens?: number | null
  compact?: boolean
}

const props = defineProps<AiModelCapabilityTagsProps>()

function formatTokens(n?: number | null): string {
  if (!n || n <= 0) return ''
  if (n >= 1_000_000) {
    const m = n / 1_000_000
    return Number.isInteger(m) ? `${m}M` : `${m.toFixed(1)}M`
  }
  if (n >= 1000) {
    return `${Math.round(n / 1000)}K`
  }
  return String(n)
}

const contextLabel = computed(() => formatTokens(props.contextWindow))
const maxTokenLabel = computed(() => formatTokens(props.maxTokens))
</script>

<style scoped>
.ai-cap-tags {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  vertical-align: middle;
}
.ai-cap-chip {
  display: inline-flex;
  align-items: center;
  padding: 1px 6px;
  border-radius: 5px;
  font-size: 10.5px;
  line-height: 1.5;
  font-weight: 500;
  white-space: nowrap;
  border: 1px solid transparent;
}
.is-compact .ai-cap-chip {
  padding: 0 4px;
  font-size: 10px;
}
.is-reason {
  background: rgba(124, 58, 237, 0.12);
  color: #6d28d9;
  border-color: rgba(124, 58, 237, 0.24);
}
.is-vision {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 26%, transparent);
}
.is-tool {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  border-color: color-mix(in srgb, var(--mc-success, #17b26a) 26%, transparent);
}
.is-embed {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
  border-color: color-mix(in srgb, var(--mc-warning, #f79009) 28%, transparent);
}
.is-rerank {
  background: rgba(236, 72, 153, 0.12);
  color: #be185d;
  border-color: rgba(236, 72, 153, 0.24);
}
.is-ctx,
.is-out {
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border-color: var(--mc-border, #eaecf0);
  font-family: 'SF Mono', 'JetBrains Mono', ui-monospace, monospace;
}

:global(html.dark) .is-reason {
  background: rgba(139, 92, 246, 0.2);
  color: #c4b5fd;
  border-color: rgba(167, 139, 250, 0.34);
}
:global(html.dark) .is-rerank {
  background: rgba(244, 114, 182, 0.18);
  color: #f9a8d4;
  border-color: rgba(244, 114, 182, 0.32);
}
</style>
