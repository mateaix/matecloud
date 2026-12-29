<template>
  <div class="ai-conn-health-bar">
    <div class="ach-stats">
      <div class="ach-stat">
        <span class="ach-label">健康连接器</span>
        <strong class="ach-val is-ok">{{ healthyCount }}</strong>
      </div>
      <div class="ach-stat">
        <span class="ach-label">熔断冷却</span>
        <strong class="ach-val" :class="{ 'is-danger': cooldownCount > 0 }">{{ cooldownCount }}</strong>
      </div>
      <div class="ach-stat">
        <span class="ach-label">累计调用</span>
        <strong class="ach-val">{{ totalCalls }}</strong>
      </div>
      <div class="ach-stat">
        <span class="ach-label">最高 P95</span>
        <strong class="ach-val">{{ maxP95 }}ms</strong>
      </div>
    </div>

    <div class="ach-right">
      <div v-if="cooldownItems.length" class="ach-alerts">
        <span v-for="item in cooldownItems" :key="item.connectorId" class="ach-chip">
          {{ item.connectorName }} · 冷却 {{ item.cooldownRemainingSec }}s
          <button type="button" class="ach-reset-one" @click="emit('reset', item.connectorId)">恢复</button>
        </span>
      </div>
      <el-button v-if="cooldownCount > 0" size="small" plain type="warning" @click="emit('reset')">
        全部重置
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

export interface AiConnectorHealthSummary {
  connectorId: string
  connectorName: string
  status: string
  cooldownRemainingSec: number
  totalCalls: number
  errorCalls: number
  p95LatencyMs: number
}

const props = defineProps<{
  entries: AiConnectorHealthSummary[]
}>()

const emit = defineEmits<{
  (e: 'reset', connectorId?: string): void
}>()

const cooldownItems = computed(() => props.entries.filter((e) => e.cooldownRemainingSec > 0))
const cooldownCount = computed(() => cooldownItems.value.length)
const healthyCount = computed(() => props.entries.filter((e) => e.cooldownRemainingSec <= 0).length)
const totalCalls = computed(() => props.entries.reduce((sum, e) => sum + (e.totalCalls || 0), 0))
const maxP95 = computed(() => props.entries.reduce((max, e) => Math.max(max, e.p95LatencyMs || 0), 0))
</script>

<style scoped>
.ai-conn-health-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 10px 14px;
  border-radius: 10px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
}
.ach-stats {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-wrap: wrap;
}
.ach-stat {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
}
.ach-label {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
}
.ach-val {
  font-size: 14px;
  font-weight: 700;
  color: var(--mc-text-primary, #101828);
}
.ach-val.is-ok {
  color: var(--mc-success-strong, #067647);
}
.ach-val.is-danger {
  color: var(--mc-danger-strong, #b42318);
}
.ach-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.ach-alerts {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.ach-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11.5px;
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.ach-reset-one {
  border: none;
  background: transparent;
  color: var(--mc-primary, #155aef);
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
  padding: 0;
}
</style>
