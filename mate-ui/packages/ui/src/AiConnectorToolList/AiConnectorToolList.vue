<template>
  <div class="ai-conn-tools">
    <div class="act-bar">
      <el-input v-model="query" clearable size="small" placeholder="搜索工具名称或描述..." />
      <el-button v-if="showRefresh" size="small" :loading="loading" @click="emit('refresh')">
        刷新缓存
      </el-button>
    </div>

    <div v-if="!filteredTools.length" class="act-empty">
      {{ loading ? '正在连接 MCP 服务拉取工具清单...' : '暂无匹配的工具，可点击「刷新缓存」重新探测。' }}
    </div>

    <div v-else class="act-list">
      <div
        v-for="tool in filteredTools"
        :key="tool.name"
        class="act-item"
        :class="{ 'is-expanded': expandedName === tool.name }"
      >
        <div class="act-item-head" @click="toggleExpand(tool.name)">
          <div class="act-item-title">
            <code class="act-name">{{ tool.name }}</code>
            <AiRiskBadge :level="(tool.riskLevel || 'L0') as any" compact />
            <span v-if="tool.readOnlyHint" class="act-hint">只读</span>
            <span v-if="tool.destructiveHint" class="act-hint is-danger">破坏性</span>
            <span v-if="allowFilterToggle && !isToolAllowed(tool.name)" class="act-hint is-danger">白名单已禁用</span>
          </div>
          <div class="act-item-actions" @click.stop>
            <el-switch
              v-if="allowFilterToggle"
              :model-value="isToolAllowed(tool.name)"
              size="small"
              :aria-label="`允许工具 ${tool.name}`"
              @change="(val: string | number | boolean) => emit('toggle-allowed', tool.name, Boolean(val))"
            />
            <el-button v-if="showInsert" size="small" link type="primary" @click="emit('insert', tool)">
              插入指令
            </el-button>
            <el-button size="small" link @click="toggleExpand(tool.name)">
              {{ expandedName === tool.name ? '收起' : (allowInvoke ? '试运行' : '参数') }}
            </el-button>
          </div>
        </div>

        <p v-if="tool.description" class="act-desc">{{ tool.description }}</p>

        <div v-if="expandedName === tool.name" class="act-detail">
          <div v-if="schemaText(tool)" class="act-section">
            <div class="act-sec-label">输入 Schema</div>
            <pre class="act-pre">{{ schemaText(tool) }}</pre>
          </div>

          <div v-if="allowInvoke" class="act-section">
            <div class="act-sec-label">JSON 参数</div>
            <el-input
              v-model="argDrafts[tool.name]"
              type="textarea"
              :rows="3"
              placeholder='{"key": "value"}'
              class="act-json-input"
            />
            <div class="act-run-row">
              <el-button
                size="small"
                type="primary"
                :loading="runningName === tool.name"
                @click="onRun(tool.name)"
              >
                执行试运行
              </el-button>
              <span v-if="results[tool.name]" class="act-run-meta" :class="{ 'is-err': !results[tool.name].success }">
                {{ results[tool.name].success ? '成功' : '失败' }} · {{ results[tool.name].latencyMs }}ms
                <template v-if="results[tool.name].redacted"> · 已 DLP 脱敏</template>
              </span>
            </div>
            <pre v-if="results[tool.name]" class="act-pre is-result" :class="{ 'is-err': !results[tool.name].success }">{{ results[tool.name].output }}</pre>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import AiRiskBadge from '../AiRiskBadge/AiRiskBadge.vue'

export interface AiConnectorToolItem {
  name: string
  title?: string
  description?: string
  inputSchemaJson?: string
  readOnlyHint?: boolean
  destructiveHint?: boolean
  riskLevel?: string
}

export interface AiConnectorToolRunResult {
  success: boolean
  output: string
  redacted?: boolean
  latencyMs: number
}

const props = withDefaults(
  defineProps<{
    tools: AiConnectorToolItem[]
    loading?: boolean
    allowInvoke?: boolean
    showRefresh?: boolean
    showInsert?: boolean
    allowFilterToggle?: boolean
    allowedTools?: string[]
    invokeHandler?: (toolName: string, args: Record<string, any>) => Promise<AiConnectorToolRunResult>
  }>(),
  {
    loading: false,
    allowInvoke: true,
    showRefresh: true,
    showInsert: false,
    allowFilterToggle: false,
    allowedTools: () => [],
    invokeHandler: undefined,
  },
)

const emit = defineEmits<{
  (e: 'refresh'): void
  (e: 'insert', tool: AiConnectorToolItem): void
  (e: 'toggle-allowed', toolName: string, allowed: boolean): void
}>()

function isToolAllowed(name: string): boolean {
  if (!props.allowedTools || !props.allowedTools.length) return true
  return props.allowedTools.includes(name)
}

const query = ref('')
const expandedName = ref('')
const runningName = ref('')
const argDrafts = reactive<Record<string, string>>({})
const results = reactive<Record<string, AiConnectorToolRunResult>>({})

const filteredTools = computed(() => {
  const q = query.value.trim().toLowerCase()
  if (!q) return props.tools
  return props.tools.filter(
    (t) =>
      t.name.toLowerCase().includes(q)
      || (t.description || '').toLowerCase().includes(q),
  )
})

function toggleExpand(name: string) {
  if (expandedName.value === name) {
    expandedName.value = ''
    return
  }
  expandedName.value = name
  if (argDrafts[name] === undefined) {
    argDrafts[name] = '{}'
  }
}

function schemaText(tool: AiConnectorToolItem): string {
  if (!tool.inputSchemaJson || tool.inputSchemaJson === '{}') return ''
  try {
    return JSON.stringify(JSON.parse(tool.inputSchemaJson), null, 2)
  } catch {
    return tool.inputSchemaJson
  }
}

async function onRun(name: string) {
  if (!props.invokeHandler) return
  let parsed: Record<string, any> = {}
  const raw = (argDrafts[name] || '{}').trim()
  if (raw) {
    try {
      parsed = JSON.parse(raw)
    } catch {
      results[name] = {
        success: false,
        output: '参数格式错误：请输入合法的 JSON 对象',
        latencyMs: 0,
      }
      return
    }
  }
  runningName.value = name
  try {
    results[name] = await props.invokeHandler(name, parsed)
  } catch (e: any) {
    results[name] = {
      success: false,
      output: e?.message || '调用失败',
      latencyMs: 0,
    }
  } finally {
    runningName.value = ''
  }
}
</script>

<style scoped>
.ai-conn-tools {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.act-bar {
  display: flex;
  align-items: center;
  gap: 8px;
}
.act-empty {
  padding: 20px;
  text-align: center;
  font-size: 12.5px;
  color: var(--mc-text-muted, #676f83);
  border: 1px dashed var(--mc-border, #eaecf0);
  border-radius: 10px;
}
.act-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.act-item {
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 10px;
  padding: 10px 12px;
  background: var(--mc-bg-elevated, #ffffff);
}
.act-item.is-expanded {
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 42%, var(--mc-border, #eaecf0));
}
.act-item-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  cursor: pointer;
}
.act-item-title {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  min-width: 0;
}
.act-name {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--mc-text-primary, #101828);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.act-hint {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-muted, #676f83);
}
.act-hint.is-danger {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.act-desc {
  margin: 5px 0 0;
  font-size: 12px;
  color: var(--mc-text-secondary, #354052);
  line-height: 1.45;
}
.act-detail {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--mc-border-light, #f2f4f7);
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.act-sec-label {
  font-size: 11px;
  font-weight: 600;
  color: var(--mc-text-muted, #676f83);
  margin-bottom: 4px;
}
.act-pre {
  margin: 0;
  padding: 8px 10px;
  border-radius: 7px;
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  font-size: 11.5px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  color: var(--mc-text-primary, #101828);
  max-height: 220px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
.act-pre.is-result.is-err {
  background: var(--mc-danger-soft, #fef3f2);
  color: var(--mc-danger-strong, #b42318);
}
.act-run-row {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 10px;
}
.act-run-meta {
  font-size: 11.5px;
  color: var(--mc-success-strong, #067647);
}
.act-run-meta.is-err {
  color: var(--mc-danger-strong, #b42318);
}
</style>
