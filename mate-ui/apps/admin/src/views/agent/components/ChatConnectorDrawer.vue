<template>
  <MateDrawer
    :model-value="modelValue"
    title="对话连接器与 MCP 工具"
    size="480px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <div class="chc-body">
      <div class="chc-top">
        <span class="chc-tip">勾选的连接器与标有「默认」的连接器会在本轮对话中自动挂载工具上下文。</span>
        <el-button size="small" link type="primary" @click="goManage">管理工作台 →</el-button>
      </div>

      <div v-if="!connectors.length" class="chc-empty">
        暂无已接入连接器，点击右上角前往工作台配置。
      </div>

      <div v-else class="chc-list">
        <div
          v-for="c in connectors"
          :key="c.id"
          class="chc-item"
          :class="{ 'is-selected': selectedIds.includes(c.id) || c.defaultOpen }"
        >
          <div class="chc-item-row">
            <AiConnectorIcon
              :kind="c.kind"
              :label="c.displayName || c.name"
              size="sm"
              :resolve-icon="getConnectorIcon"
              :resolve-color="getConnectorColor"
            />
            <div class="chc-meta">
              <div class="chc-name-row">
                <strong>{{ c.displayName || c.name }}</strong>
                <span v-if="c.defaultOpen" class="chc-tag">默认</span>
                <span class="chc-tool-cnt">{{ c.cachedToolCount || 0 }} 工具</span>
              </div>
              <div class="chc-sub">{{ c.kind }} · {{ c.transportType || c.mcpMode }}</div>
            </div>
            <el-button size="small" link @click="toggleTools(c)">
              {{ activeToolConnId === c.id ? '收起' : '工具' }}
            </el-button>
            <el-checkbox
              :model-value="selectedIds.includes(c.id)"
              @change="(val: string | number | boolean) => onToggle(c.id, Boolean(val))"
            />
          </div>

          <div v-if="activeToolConnId === c.id" class="chc-tools-box">
            <AiConnectorToolList
              :tools="activeTools"
              :loading="loadingTools"
              :allow-invoke="false"
              show-refresh
              show-insert
              @refresh="fetchTools(c.id, true)"
              @insert="(tool: AiConnectorToolItem) => onInsertSlash(c, tool)"
            />
          </div>
        </div>
      </div>
    </div>
  </MateDrawer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  AiConnectorIcon,
  AiConnectorToolList,
  MateDrawer,
  type AiConnectorToolItem,
} from '@matecloud/ui'
import { agentApi, type ConnectorInstanceView, type ConnectorToolDescriptor } from '@matecloud/core'
import { getConnectorColor, getConnectorIcon } from '@/utils/connectorIcons'

const props = defineProps<{
  modelValue: boolean
  connectors: ConnectorInstanceView[]
  selectedIds: string[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'update:selectedIds', ids: string[]): void
  (e: 'insert-command', cmd: string): void
}>()

const router = useRouter()
const activeToolConnId = ref('')
const activeTools = ref<ConnectorToolDescriptor[]>([])
const loadingTools = ref(false)

function onToggle(id: string, checked: boolean) {
  const next = new Set(props.selectedIds)
  if (checked) next.add(id)
  else next.delete(id)
  emit('update:selectedIds', Array.from(next))
}

async function toggleTools(c: ConnectorInstanceView) {
  if (activeToolConnId.value === c.id) {
    activeToolConnId.value = ''
    return
  }
  activeToolConnId.value = c.id
  await fetchTools(c.id, false)
}

async function fetchTools(id: string, refresh: boolean) {
  loadingTools.value = true
  try {
    const res = await agentApi.listConnectorTools(id, refresh)
    activeTools.value = res.data || []
  } catch {
    activeTools.value = []
  } finally {
    loadingTools.value = false
  }
}

function onInsertSlash(c: ConnectorInstanceView, tool: AiConnectorToolItem) {
  emit('insert-command', `/mcp ${c.name} ${tool.name} {}`)
  emit('update:modelValue', false)
}

function goManage() {
  emit('update:modelValue', false)
  router.push('/agent/experts')
}
</script>

<style scoped>
.chc-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.chc-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}
.chc-tip {
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
  line-height: 1.45;
}
.chc-empty {
  padding: 24px;
  text-align: center;
  font-size: 13px;
  color: var(--mc-text-muted, #676f83);
  border: 1px dashed var(--mc-border, #eaecf0);
  border-radius: 10px;
}
.chc-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.chc-item {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 10px;
  background: var(--mc-bg-elevated, #ffffff);
}
.chc-item.is-selected {
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 40%, var(--mc-border, #eaecf0));
}
.chc-item-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.chc-meta {
  flex: 1;
  min-width: 0;
}
.chc-name-row {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--mc-text-primary, #101828);
}
.chc-tag {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 999px;
  background: var(--mc-primary-light-5, #eff4ff);
  color: var(--mc-primary, #155aef);
}
.chc-tool-cnt {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
}
.chc-sub {
  font-size: 11px;
  color: var(--mc-text-muted, #676f83);
  margin-top: 2px;
}
.chc-tools-box {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--mc-border-light, #f2f4f7);
}
</style>
