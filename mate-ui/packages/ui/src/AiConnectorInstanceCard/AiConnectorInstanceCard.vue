<template>
  <div class="ai-conn-inst-card" :class="{ 'is-disabled': instance.enabled !== 1, 'is-cooldown': isCooldown }">
    <div class="aci-head">
      <AiConnectorIcon
        :kind="instance.kind"
        :label="instance.displayName || instance.name"
        size="md"
        :resolve-icon="resolveIcon"
        :resolve-color="resolveColor"
      />
      <div class="aci-title-block">
        <div class="aci-title-row">
          <strong class="aci-name">{{ instance.displayName || instance.name }}</strong>
          <AiStatusDot :state="dotState" />
          <span v-if="instance.defaultOpen" class="aci-badge is-primary">默认挂载</span>
          <span v-if="authAlertLabel" class="aci-badge is-warn">{{ authAlertLabel }}</span>
        </div>
        <div class="aci-sub">
          <span>{{ instance.kind }}</span>
          <span class="aci-sep">·</span>
          <span>{{ instance.transportType || instance.mcpMode }}</span>
          <span class="aci-sep">·</span>
          <span>{{ visibilityLabel }}</span>
        </div>
      </div>
      <el-switch
        :model-value="instance.enabled === 1"
        size="small"
        :aria-label="`切换连接器 ${instance.name}`"
        @change="(val: string | number | boolean) => emit('toggle-enabled', instance, Boolean(val))"
      />
    </div>

    <div v-if="instance.endpointUrl || instance.command" class="aci-endpoint" :title="instance.endpointUrl || instance.command">
      {{ instance.endpointUrl || `${instance.command} ${(instance.args || []).join(' ')}` }}
    </div>

    <div class="aci-metrics">
      <span class="aci-metric">
        工具 <strong>{{ instance.cachedToolCount || 0 }}</strong>
      </span>
      <span class="aci-metric" :class="probeClass">
        {{ probeLabel }}
      </span>
      <span v-if="health && health.totalCalls > 0" class="aci-metric">
        P95 {{ health.p95LatencyMs }}ms
      </span>
      <span v-if="isCooldown && health" class="aci-metric is-danger">
        熔断冷却 {{ health.cooldownRemainingSec }}s
      </span>
      <label class="aci-default-toggle" @click.stop>
        <span>对话默认</span>
        <el-switch
          :model-value="Boolean(instance.defaultOpen)"
          size="small"
          @change="(val: string | number | boolean) => emit('toggle-default-open', instance, Boolean(val))"
        />
      </label>
    </div>

    <div class="aci-foot">
      <div class="aci-actions-left">
        <el-button size="small" link type="primary" :loading="probing" @click="emit('probe', instance)">
          测活
        </el-button>
        <el-button size="small" link @click="emit('tools', instance)">
          工具箱
        </el-button>
        <el-button v-if="instance.authKind === 'OAUTH2'" size="small" link type="warning" @click="emit('oauth', instance)">
          授权
        </el-button>
      </div>
      <div class="aci-actions-right">
        <el-button size="small" link @click="emit('edit', instance)">编辑</el-button>
        <el-popconfirm
          title="确认删除此连接器实例？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          @confirm="emit('delete', instance)"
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
import { computed } from 'vue'
import AiConnectorIcon from '../AiConnectorIcon/AiConnectorIcon.vue'
import AiStatusDot from '../AiStatusDot/AiStatusDot.vue'

export interface AiConnectorInstanceItem {
  id: string
  kind: string
  name: string
  displayName?: string
  description?: string
  authKind: string
  mcpMode: string
  transportType?: string
  endpointUrl?: string
  command?: string
  args?: string[]
  defaultOpen?: boolean
  visibility?: string
  cachedToolCount?: number
  authStatus?: string
  enabled: number
  lastProbeStatus?: string
  lastProbeMessage?: string
}

export interface AiConnectorHealthItem {
  connectorId: string
  status: string
  cooldownRemainingSec: number
  totalCalls: number
  errorCalls: number
  p95LatencyMs: number
}

const props = withDefaults(
  defineProps<{
    instance: AiConnectorInstanceItem
    health?: AiConnectorHealthItem | null
    probing?: boolean
    resolveIcon?: (kind: string) => string
    resolveColor?: (kind: string) => string
  }>(),
  {
    health: null,
    probing: false,
    resolveIcon: undefined,
    resolveColor: undefined,
  },
)

const emit = defineEmits<{
  (e: 'toggle-enabled', item: AiConnectorInstanceItem, enabled: boolean): void
  (e: 'toggle-default-open', item: AiConnectorInstanceItem, defaultOpen: boolean): void
  (e: 'probe', item: AiConnectorInstanceItem): void
  (e: 'tools', item: AiConnectorInstanceItem): void
  (e: 'oauth', item: AiConnectorInstanceItem): void
  (e: 'edit', item: AiConnectorInstanceItem): void
  (e: 'delete', item: AiConnectorInstanceItem): void
}>()

const isCooldown = computed(() => Boolean(props.health && props.health.cooldownRemainingSec > 0))
const dotState = computed<'online' | 'offline' | 'pending'>(() => {
  if (props.instance.enabled !== 1) return 'offline'
  if (isCooldown.value || props.instance.lastProbeStatus === 'ERROR' || props.instance.lastProbeStatus === 'BLOCKED') {
    return 'pending'
  }
  return props.instance.lastProbeStatus === 'READY' ? 'online' : 'pending'
})

const visibilityLabel = computed(() => {
  switch (props.instance.visibility) {
    case 'ALL': return '全员可见'
    case 'GROUPS': return '分组共享'
    default: return '仅自己'
  }
})

const authAlertLabel = computed(() => {
  if (props.instance.authStatus === 'REQUIRED') return '需授权'
  if (props.instance.authStatus === 'EXPIRED') return '授权已过期'
  return ''
})

const probeLabel = computed(() => {
  switch (props.instance.lastProbeStatus) {
    case 'READY': return '已连通'
    case 'BLOCKED': return '策略拦截'
    case 'ERROR': return '连接异常'
    default: return '待探测'
  }
})

const probeClass = computed(() => {
  if (props.instance.lastProbeStatus === 'READY') return 'is-ok'
  if (props.instance.lastProbeStatus === 'ERROR' || props.instance.lastProbeStatus === 'BLOCKED') return 'is-danger'
  return ''
})
</script>

<style scoped>
.ai-conn-inst-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px;
  border-radius: 12px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  transition: border-color 0.15s ease;
}
.ai-conn-inst-card:hover {
  border-color: var(--mc-border-hover, #d5d9e0);
}
.ai-conn-inst-card.is-disabled {
  opacity: 0.72;
}
.ai-conn-inst-card.is-cooldown {
  border-color: color-mix(in srgb, var(--mc-danger, #f04438) 40%, var(--mc-border, #eaecf0));
}
.aci-head {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.aci-title-block {
  flex: 1;
  min-width: 0;
}
.aci-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.aci-name {
  font-size: 14px;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aci-sub {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
  display: flex;
  align-items: center;
  gap: 4px;
}
.aci-sep {
  opacity: 0.5;
}
.aci-badge {
  font-size: 10px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 999px;
}
.aci-badge.is-primary {
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.aci-badge.is-warn {
  background: var(--mc-warning-soft, #fffaeb);
  color: var(--mc-warning-strong, #b54708);
}
.aci-endpoint {
  font-size: 11.5px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  color: var(--mc-text-secondary, #354052);
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border-light, #f2f4f7);
  border-radius: 7px;
  padding: 5px 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.aci-metrics {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 11.5px;
  color: var(--mc-text-muted, #676f83);
}
.aci-metric {
  padding: 2px 6px;
  border-radius: 5px;
  background: var(--mc-bg-soft, #f9fafb);
}
.aci-metric.is-ok {
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
}
.aci-metric.is-danger {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.aci-default-toggle {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  cursor: pointer;
}
.aci-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--mc-border-light, #f2f4f7);
  flex-wrap: wrap;
}
.aci-actions-left,
.aci-actions-right {
  display: flex;
  align-items: center;
  gap: 4px;
}
</style>
