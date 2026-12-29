<template>
  <div class="ai-conn-cat-card" :class="{ 'is-connected': connectedCount > 0 }" @click="emit('configure', entry)">
    <div class="acc-head">
      <AiConnectorIcon
        :kind="entry.kind"
        :label="entry.name"
        :color="entry.color"
        size="md"
        :resolve-icon="resolveIcon"
        :resolve-color="resolveColor"
      />
      <div class="acc-meta">
        <div class="acc-title-row">
          <strong class="acc-title">{{ entry.nameZh || entry.name }}</strong>
          <span v-if="connectedCount > 0" class="acc-count">已接入 {{ connectedCount }}</span>
        </div>
        <div class="acc-sub">{{ entry.kind }} · {{ categoryLabel }}</div>
      </div>
    </div>

    <p class="acc-desc">{{ entry.description }}</p>

    <div class="acc-foot">
      <div class="acc-tags">
        <span class="acc-pill">{{ entry.transportType || entry.mcpMode }}</span>
        <span class="acc-pill is-auth">{{ authLabel }}</span>
        <span v-if="entry.supportsQuickAuth" class="acc-pill is-quick">快捷授权</span>
      </div>
      <el-button size="small" :type="connectedCount > 0 ? 'default' : 'primary'" @click.stop="emit('configure', entry)">
        {{ connectedCount > 0 ? '新增实例' : '配置接入' }}
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import AiConnectorIcon from '../AiConnectorIcon/AiConnectorIcon.vue'

export interface AiConnectorCatalogItem {
  kind: string
  name: string
  nameZh: string
  category: string
  authKind: string
  mcpMode: string
  transportType?: string
  description: string
  color?: string
  supportsQuickAuth?: boolean
}

const props = withDefaults(
  defineProps<{
    entry: AiConnectorCatalogItem
    connectedCount?: number
    categoryLabel?: string
    resolveIcon?: (kind: string) => string
    resolveColor?: (kind: string) => string
  }>(),
  {
    connectedCount: 0,
    categoryLabel: '',
    resolveIcon: undefined,
    resolveColor: undefined,
  },
)

const emit = defineEmits<{
  (e: 'configure', entry: AiConnectorCatalogItem): void
}>()

const authLabel = computed(() => {
  switch (props.entry.authKind) {
    case 'API_KEY': return 'API Key'
    case 'PERSONAL_TOKEN': return 'Token'
    case 'OAUTH2': return 'OAuth2'
    case 'CUSTOM_FIELDS': return '自定义凭证'
    case 'IMAP_APP_PASSWORD': return 'IMAP 授权码'
    case 'NONE': return '免密钥'
    default: return props.entry.authKind
  }
})
</script>

<style scoped>
.ai-conn-cat-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px;
  border-radius: 12px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  cursor: pointer;
  transition: border-color 0.16s ease, transform 0.16s ease;
}
.ai-conn-cat-card:hover {
  border-color: var(--mc-primary, #155aef);
}
.ai-conn-cat-card.is-connected {
  border-color: color-mix(in srgb, var(--mc-success, #17b26a) 35%, var(--mc-border, #eaecf0));
}
.acc-head {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 0;
}
.acc-meta {
  flex: 1;
  min-width: 0;
}
.acc-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.acc-title {
  font-size: 14px;
  color: var(--mc-text-primary, #101828);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.acc-count {
  font-size: 11px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  flex-shrink: 0;
}
.acc-sub {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.acc-desc {
  margin: 0;
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--mc-text-secondary, #354052);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 37px;
}
.acc-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--mc-border-light, #f2f4f7);
  flex-wrap: wrap;
}
.acc-tags {
  display: flex;
  align-items: center;
  gap: 5px;
  flex-wrap: wrap;
}
.acc-pill {
  font-size: 10.5px;
  padding: 2px 6px;
  border-radius: 5px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-secondary, #354052);
  border: 1px solid var(--mc-border, #eaecf0);
}
.acc-pill.is-quick {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
  border-color: transparent;
}
</style>
