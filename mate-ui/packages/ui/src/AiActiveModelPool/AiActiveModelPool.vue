<template>
  <div class="ai-active-pool">
    <div class="aap-head">
      <div>
        <h3 class="aap-title">{{ title }}</h3>
        <p v-if="description" class="aap-desc">{{ description }}</p>
      </div>
      <div class="aap-head-right">
        <el-input
          v-if="models.length > 6"
          v-model="filterQuery"
          size="small"
          clearable
          placeholder="筛选模型..."
          class="aap-search"
        >
          <template #prefix>
            <Search :size="13" />
          </template>
        </el-input>
        <span class="aap-count">{{ models.length }} 个可用模型</span>
      </div>
    </div>

    <div v-if="models.length === 0" class="aap-empty">
      暂无已启用的可用模型，请先配置并启用供应商。
    </div>
    <div v-else-if="grouped.length === 0" class="aap-empty">
      没有匹配的可用模型。
    </div>

    <div v-else class="aap-groups">
      <div v-for="group in grouped" :key="group.providerId" class="aap-group">
        <div class="aap-group-head">
          <div class="aap-group-title">
            <img
              v-if="logoFor(group.providerCode)"
              :src="logoFor(group.providerCode)"
              class="aap-logo"
              alt=""
            />
            <strong>{{ group.providerName }}</strong>
            <span v-if="group.protocol" class="aap-proto">{{ group.protocol }}</span>
          </div>
          <span class="aap-group-count">{{ group.items.length }}</span>
        </div>
        <div class="aap-rows">
          <div
            v-for="m in visibleItems(group)"
            :key="m.ref"
            class="aap-row"
            :class="{ 'is-active': isDefault(m), 'is-cooldown': m.healthStatus === 'COOLDOWN' }"
          >
            <button
              type="button"
              class="aap-star"
              :class="{ active: isDefault(m) }"
              :disabled="switchingKey === m.ref"
              :title="isDefault(m) ? '当前全局默认模型' : '设为全局默认模型'"
              :aria-label="isDefault(m) ? `${m.modelName} 已是默认` : `将 ${m.modelName} 设为全局默认`"
              @click="handleStar(m)"
            >
              <Star :size="14" :fill="isDefault(m) ? 'currentColor' : 'none'" />
            </button>
            <div class="aap-model-info">
              <span class="aap-model-name">{{ m.modelName }}</span>
              <span v-if="m.modelName !== m.modelId" class="aap-model-id">{{ m.modelId }}</span>
              <span v-if="isDefault(m)" class="aap-active-pill">默认</span>
              <AiStatusDot
                v-if="m.healthStatus === 'COOLDOWN'"
                state="pending"
                :label="`冷却 ${m.cooldownRemainingSec || 0}s`"
              />
            </div>
            <AiModelCapabilityTags
              compact
              :reasoning="m.reasoning"
              :vision="m.vision"
              :tool-call="m.toolCall"
              :embedding="m.embedding"
              :rerank="m.rerank"
              :context-window="m.contextWindow"
            />
            <button
              type="button"
              class="aap-probe-btn"
              :disabled="testingKey === m.ref"
              title="连通测试"
              :aria-label="`测试模型 ${m.modelId}`"
              @click="emit('test-model', m)"
            >
              <Zap :size="13" />
            </button>
          </div>

          <button
            v-if="group.items.length > COLLAPSE_THRESHOLD && !filterQuery.trim()"
            type="button"
            class="aap-expand-btn"
            @click="toggleExpand(group.providerId)"
          >
            {{
              expandedIds.has(group.providerId)
                ? '收起'
                : `展开其余 ${group.items.length - COLLAPSE_THRESHOLD} 个模型`
            }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { Search, Star, Zap } from 'lucide-vue-next'
import AiModelCapabilityTags from '../AiModelCapabilityTags/AiModelCapabilityTags.vue'
import AiStatusDot from '../AiStatusDot/AiStatusDot.vue'
import type { AiModelOption } from '../AiModelPicker/AiModelPicker.vue'

const COLLAPSE_THRESHOLD = 6

const props = withDefaults(
  defineProps<{
    title?: string
    description?: string
    models: AiModelOption[]
    activeProviderCode?: string
    activeModelId?: string
    switchingKey?: string | null
    testingKey?: string | null
    resolveLogo?: (providerCode: string) => string
  }>(),
  {
    title: '活跃模型池',
    description: '点击星标一键切换全局默认模型；主模型触发熔断时，后端将自动切换至其他健康供应商。',
  },
)

const emit = defineEmits<{
  (e: 'set-active', option: AiModelOption): void
  (e: 'test-model', option: AiModelOption): void
}>()

const filterQuery = ref('')
const expandedIds = ref<Set<string>>(new Set())

function logoFor(code: string): string {
  return props.resolveLogo ? props.resolveLogo(code) : ''
}

function isDefault(m: AiModelOption): boolean {
  return (
    Boolean(props.activeProviderCode) &&
    m.providerCode === props.activeProviderCode &&
    m.modelId === props.activeModelId
  )
}

function handleStar(m: AiModelOption) {
  if (isDefault(m)) return
  emit('set-active', m)
}

function toggleExpand(providerId: string) {
  const next = new Set(expandedIds.value)
  if (next.has(providerId)) next.delete(providerId)
  else next.add(providerId)
  expandedIds.value = next
}

interface PoolGroup {
  providerId: string
  providerCode: string
  providerName: string
  protocol?: string
  items: AiModelOption[]
}

const grouped = computed<PoolGroup[]>(() => {
  const q = filterQuery.value.trim().toLowerCase()
  const source = q
    ? props.models.filter(
        (m) =>
          m.modelId.toLowerCase().includes(q) ||
          m.modelName.toLowerCase().includes(q) ||
          m.providerName.toLowerCase().includes(q) ||
          m.providerCode.toLowerCase().includes(q),
      )
    : props.models

  const map = new Map<string, PoolGroup>()
  for (const m of source) {
    let g = map.get(m.providerId)
    if (!g) {
      g = {
        providerId: m.providerId,
        providerCode: m.providerCode,
        providerName: m.providerName,
        protocol: m.protocol,
        items: [],
      }
      map.set(m.providerId, g)
    }
    g.items.push(m)
  }
  return Array.from(map.values())
})

function visibleItems(group: PoolGroup): AiModelOption[] {
  if (filterQuery.value.trim() || expandedIds.value.has(group.providerId)) {
    return group.items
  }
  return group.items.slice(0, COLLAPSE_THRESHOLD)
}
</script>

<style scoped>
.ai-active-pool {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 12px;
  padding: 14px;
  background: var(--mc-bg-elevated, #ffffff);
  margin-bottom: 14px;
}
.aap-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 10px;
  flex-wrap: wrap;
}
.aap-head-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.aap-search {
  width: 180px;
}
.aap-title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
}
.aap-desc {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
}
.aap-count {
  font-size: 11.5px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--mc-success-soft, #ecfdf3);
  color: var(--mc-success-strong, #067647);
  font-weight: 600;
  white-space: nowrap;
}
.aap-empty {
  padding: 18px;
  text-align: center;
  font-size: 12.5px;
  color: var(--mc-text-muted, #676f83);
}
.aap-groups {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 10px;
}
.aap-group {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 9px;
  overflow: hidden;
  background: var(--mc-bg-soft, #f9fafb);
}
.aap-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 10px;
  border-bottom: 1px solid var(--mc-border, #eaecf0);
  font-size: 12.5px;
  color: var(--mc-text-primary, #101828);
}
.aap-group-title {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.aap-logo {
  width: 18px;
  height: 18px;
  object-fit: contain;
  border-radius: 4px;
  background: var(--mc-logo-plate, #fff);
  padding: 1px;
}
.aap-proto {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--mc-fill, #f2f4f7);
  color: var(--mc-text-secondary, #354052);
}
.aap-group-count {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.aap-rows {
  display: flex;
  flex-direction: column;
}
.aap-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  background: var(--mc-bg-elevated, #ffffff);
  border-bottom: 1px solid var(--mc-divider-subtle, rgb(16 24 40 / 0.04));
}
.aap-row:last-child {
  border-bottom: 0;
}
.aap-row.is-active {
  background: var(--mc-primary-light-5, #eff4ff);
}
.aap-row.is-cooldown {
  background: var(--mc-warning-soft, #fffaeb);
}
.aap-star {
  border: 0;
  background: transparent;
  padding: 2px;
  color: var(--mc-text-muted, #676f83);
  cursor: pointer;
  display: inline-flex;
}
.aap-star.active {
  color: var(--mc-warning, #f79009);
  cursor: default;
}
.aap-model-info {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.aap-model-name {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--mc-text-primary, #101828);
}
.aap-model-id {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  font-family: 'SF Mono', 'JetBrains Mono', ui-monospace, monospace;
}
.aap-active-pill {
  font-size: 10px;
  padding: 0 5px;
  border-radius: 4px;
  background: color-mix(in srgb, var(--mc-primary, #155aef) 14%, transparent);
  color: var(--mc-primary, #155aef);
  font-weight: 600;
}
.aap-probe-btn {
  border: 0;
  background: transparent;
  padding: 4px;
  border-radius: 5px;
  color: var(--mc-text-secondary, #354052);
  cursor: pointer;
  display: inline-flex;
}
.aap-probe-btn:hover {
  background: var(--mc-state-hover, rgb(200 206 218 / 0.2));
  color: var(--mc-primary, #155aef);
}
.aap-expand-btn {
  border: 0;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-primary, #155aef);
  font-size: 11.5px;
  padding: 6px 10px;
  text-align: center;
  cursor: pointer;
  border-top: 1px solid var(--mc-divider-subtle, rgb(16 24 40 / 0.04));
}
.aap-expand-btn:hover {
  background: var(--mc-primary-light-5, #eff4ff);
}
</style>
