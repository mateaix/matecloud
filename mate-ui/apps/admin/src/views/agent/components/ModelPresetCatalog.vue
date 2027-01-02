<template>
  <div class="mpc-root">
    <div class="mpc-search-row">
      <span class="mpc-heading">
        {{ mode === 'CHAT' ? `快速接入预设（${chatPresets.length} 大主流厂商）` : `向量与重排预设（${embeddingPresets.length} 项）` }}
      </span>
      <el-input
        v-model="query"
        size="small"
        clearable
        placeholder="搜索厂商名称或编码（如 deepseek / qwen / ollama）..."
        style="max-width: 320px"
      >
        <template #prefix>
          <Search :size="13" />
        </template>
      </el-input>
    </div>

    <div v-if="sections.length === 0" class="mpc-empty">没有匹配的厂商预设。</div>

    <div v-for="sec in sections" :key="sec.key" class="mpc-group">
      <button
        v-if="sec.collapsible"
        type="button"
        class="mpc-collapse-btn"
        @click="showMoreCloud = !showMoreCloud"
      >
        <ChevronDown v-if="showMoreCloud || query.trim()" :size="14" />
        <ChevronRight v-else :size="14" />
        {{ sec.label }}（{{ sec.items.length }}）
      </button>
      <div v-else class="mpc-group-label">{{ sec.label }}</div>

      <div v-if="!sec.collapsible || showMoreCloud || query.trim()" class="mpc-grid">
        <MateCatalogCard
          v-for="preset in sec.items"
          :key="preset.code"
          :title="preset.nameZh"
          :code="preset.code"
          :description="preset.description"
          compact
        >
          <template #icon>
            <img :src="getProviderLogo(preset.code)" :alt="preset.nameZh" class="mpc-logo" />
          </template>
          <template #status>
            <MateBadge v-if="configuredSet.has(preset.code)" type="success">已配置</MateBadge>
            <MateBadge v-if="mode === 'EMBEDDING'" type="warning">EMBEDDING</MateBadge>
            <MateBadge v-else-if="preset.vendorGroup === 'local' || preset.vendorGroup === 'custom'" type="success">
              本地 / 私有
            </MateBadge>
            <MateBadge v-else type="info">{{ preset.protocol }}</MateBadge>
          </template>
          <template #footer-left>
            <span>
              {{
                preset.models.length
                  ? `${preset.models.length} 个预设${mode === 'EMBEDDING' ? '向量/精排' : ''}模型`
                  : '自定义网关'
              }}
            </span>
          </template>
          <template #footer-right>
            <el-button size="small" type="primary" @click="emit('select', preset)">
              {{ configuredSet.has(preset.code) ? '查看配置' : '立即配置' }}
            </el-button>
          </template>
        </MateCatalogCard>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronDown, ChevronRight, Search } from 'lucide-vue-next'
import { MateBadge, MateCatalogCard } from '@matecloud/ui'
import type { LlmProviderPreset } from '@matecloud/core'
import { getProviderLogo } from '@/utils/providerIcons'

const FEATURED_CODES = new Set(['deepseek', 'qwen', 'openai', 'anthropic', 'gemini', 'siliconflow', 'aimlapi'])

const props = defineProps<{
  mode: 'CHAT' | 'EMBEDDING'
  presets: LlmProviderPreset[]
  configuredCodes: string[]
}>()

const emit = defineEmits<{
  (e: 'select', preset: LlmProviderPreset): void
}>()

const query = ref('')
const showMoreCloud = ref(false)

const configuredSet = computed(() => new Set(props.configuredCodes))
const chatPresets = computed(() => props.presets.filter((p) => p.purpose === 'CHAT'))
const embeddingPresets = computed(() => props.presets.filter((p) => p.purpose === 'EMBEDDING'))

function matchPreset(p: LlmProviderPreset): boolean {
  const q = query.value.trim().toLowerCase()
  if (!q) return true
  return (
    p.code.toLowerCase().includes(q) ||
    p.name.toLowerCase().includes(q) ||
    p.nameZh.toLowerCase().includes(q) ||
    p.description.toLowerCase().includes(q)
  )
}

interface PresetSection {
  key: string
  label: string
  collapsible?: boolean
  items: LlmProviderPreset[]
}

const sections = computed<PresetSection[]>(() => {
  if (props.mode === 'EMBEDDING') {
    const items = embeddingPresets.value.filter(matchPreset)
    return items.length ? [{ key: 'embed', label: '向量与精排预设', items }] : []
  }
  const out: PresetSection[] = []
  const featured = chatPresets.value.filter((p) => FEATURED_CODES.has(p.code) && matchPreset(p))
  const moreCloud = chatPresets.value.filter(
    (p) => !FEATURED_CODES.has(p.code) && p.vendorGroup !== 'local' && p.vendorGroup !== 'custom' && matchPreset(p),
  )
  const local = chatPresets.value.filter(
    (p) => (p.vendorGroup === 'local' || p.vendorGroup === 'custom') && matchPreset(p),
  )
  if (featured.length) out.push({ key: 'featured', label: '精选云端厂商', items: featured })
  if (moreCloud.length) out.push({ key: 'more', label: '更多云端厂商', collapsible: true, items: moreCloud })
  if (local.length) out.push({ key: 'local', label: '本地与自托管运行时', items: local })
  return out
})
</script>

<style scoped>
.mpc-search-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 18px 0 12px;
  flex-wrap: wrap;
}
.mpc-heading {
  font-size: 14px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
}
.mpc-group {
  margin-bottom: 14px;
}
.mpc-group-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--mc-text-muted, #676f83);
  margin-bottom: 8px;
}
.mpc-collapse-btn {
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
.mpc-collapse-btn:hover {
  color: var(--mc-primary, #155aef);
}
.mpc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 12px;
}
.mpc-logo {
  width: 28px;
  height: 28px;
  object-fit: contain;
  border-radius: 6px;
  background: var(--mc-logo-plate, #fff);
  padding: 2px;
}
.mpc-empty {
  padding: 20px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 13px;
}
</style>
