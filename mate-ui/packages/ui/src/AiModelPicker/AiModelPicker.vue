<template>
  <el-select
    :model-value="modelValue"
    :placeholder="placeholder"
    :clearable="clearable"
    :allow-create="allowCreate"
    :default-first-option="allowCreate"
    :size="size"
    filterable
    :filter-method="onFilter"
    class="ai-model-picker"
    @update:model-value="onSelect"
    @visible-change="(open: boolean) => { if (!open) query = '' }"
  >
    <template #prefix>
      <template v-if="selectedOption">
        <img
          v-if="logoFor(selectedOption.providerCode)"
          :src="logoFor(selectedOption.providerCode)"
          class="amp-prefix-logo"
          alt=""
        />
        <AiStatusDot
          :state="selectedOption.healthStatus === 'COOLDOWN' ? 'pending' : 'online'"
          :tooltip="selectedOption.healthStatus === 'COOLDOWN' ? `熔断冷却 ${selectedOption.cooldownRemainingSec || 0}s` : '健康'"
        />
      </template>
      <Cpu v-else :size="13" class="amp-fallback-icon" />
    </template>

    <el-option-group
      v-for="group in groupedOptions"
      :key="group.providerCode"
      :label="group.providerName"
    >
      <el-option
        v-for="opt in group.items"
        :key="opt.ref"
        :label="`${opt.providerName} · ${opt.modelName}`"
        :value="opt.ref"
      >
        <div class="amp-opt-row">
          <img
            v-if="logoFor(opt.providerCode)"
            :src="logoFor(opt.providerCode)"
            class="amp-opt-logo"
            alt=""
          />
          <span class="amp-opt-main">
            <span class="amp-opt-name">{{ opt.modelName }}</span>
            <span v-if="opt.modelName !== opt.modelId" class="amp-opt-id">{{ opt.modelId }}</span>
          </span>
          <AiModelCapabilityTags
            compact
            :reasoning="opt.reasoning"
            :vision="opt.vision"
            :embedding="opt.embedding"
            :rerank="opt.rerank"
            :context-window="opt.contextWindow"
          />
          <AiStatusDot
            :state="opt.healthStatus === 'COOLDOWN' ? 'pending' : 'online'"
            :tooltip="opt.healthStatus === 'COOLDOWN' ? `熔断冷却 ${opt.cooldownRemainingSec || 0}s` : '健康'"
          />
        </div>
      </el-option>
    </el-option-group>

    <template v-if="showManageLink" #footer>
      <button type="button" class="amp-manage-link" @click="emit('manage')">
        管理模型供应商与熔断状态 →
      </button>
    </template>
  </el-select>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { Cpu } from 'lucide-vue-next'
import AiModelCapabilityTags from '../AiModelCapabilityTags/AiModelCapabilityTags.vue'
import AiStatusDot from '../AiStatusDot/AiStatusDot.vue'

export interface AiModelOption {
  ref: string
  providerId: string
  providerCode: string
  providerName: string
  protocol?: string
  modelId: string
  modelName: string
  reasoning?: boolean
  contextWindow?: number
  maxTokens?: number
  vision?: boolean
  toolCall?: boolean
  rerank?: boolean
  embedding?: boolean
  healthStatus?: string
  cooldownRemainingSec?: number
}

const props = withDefaults(
  defineProps<{
    modelValue?: string
    options: AiModelOption[]
    placeholder?: string
    clearable?: boolean
    allowCreate?: boolean
    size?: 'small' | 'default' | 'large'
    showManageLink?: boolean
    resolveLogo?: (providerCode: string) => string
  }>(),
  {
    modelValue: '',
    placeholder: '请选择模型（留空使用全局默认）',
    clearable: true,
    allowCreate: false,
    size: 'default',
    showManageLink: false,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'manage'): void
}>()

const query = ref('')

function onFilter(val: string) {
  query.value = (val || '').trim().toLowerCase()
}

function onSelect(val: string) {
  query.value = ''
  emit('update:modelValue', val || '')
}

function logoFor(code: string): string {
  return props.resolveLogo ? props.resolveLogo(code) : ''
}

const selectedOption = computed(() =>
  props.options.find((opt) => opt.ref === props.modelValue),
)

const groupedOptions = computed(() => {
  const q = query.value
  const filtered = q
    ? props.options.filter(
        (o) =>
          o.modelId.toLowerCase().includes(q) ||
          o.modelName.toLowerCase().includes(q) ||
          o.providerName.toLowerCase().includes(q) ||
          o.providerCode.toLowerCase().includes(q),
      )
    : props.options

  const map = new Map<string, { providerCode: string; providerName: string; items: AiModelOption[] }>()
  for (const item of filtered) {
    let g = map.get(item.providerCode)
    if (!g) {
      g = { providerCode: item.providerCode, providerName: item.providerName, items: [] }
      map.set(item.providerCode, g)
    }
    g.items.push(item)
  }
  return Array.from(map.values())
})
</script>

<style scoped>
.ai-model-picker {
  width: 100%;
}
.amp-prefix-logo,
.amp-opt-logo {
  object-fit: contain;
  border-radius: 3px;
  background: var(--mc-logo-plate, #fff);
  padding: 1px;
  flex-shrink: 0;
}
.amp-prefix-logo {
  width: 15px;
  height: 15px;
  margin-right: 4px;
}
.amp-opt-logo {
  width: 18px;
  height: 18px;
}
.amp-fallback-icon {
  color: var(--mc-text-muted, #676f83);
}
.amp-opt-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  width: 100%;
}
.amp-opt-main {
  display: flex;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
  flex: 1;
}
.amp-opt-name {
  font-size: 13px;
  color: var(--mc-text-primary, #101828);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.amp-opt-id {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  font-family: 'SF Mono', 'JetBrains Mono', ui-monospace, monospace;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.amp-manage-link {
  width: 100%;
  border: 0;
  background: transparent;
  color: var(--mc-primary, #155aef);
  font-size: 12px;
  padding: 4px 8px;
  text-align: left;
  cursor: pointer;
}
.amp-manage-link:hover {
  text-decoration: underline;
}
</style>
