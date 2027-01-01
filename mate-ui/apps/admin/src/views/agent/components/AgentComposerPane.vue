<template>
  <AiComposerShell @file-dropped="(f) => void ws.composer.addAttachmentFile(f)">
    <template #queue>
      <AiQueuedMessagesBar
        :items="ws.composer.currentQueue.value"
        @reorder="(from, to) => ws.composer.reorderQueued(from, to)"
        @reclaim="(id) => ws.composer.reclaimQueued(id)"
        @remove="(id) => ws.composer.removeQueued(id)"
        @clear="ws.composer.clearQueued()"
      />
    </template>

    <template #chips>
      <div v-if="hasMountedChips" class="acp-chips">
        <span v-if="ws.activeProject.value" class="acp-chip is-primary">
          <FolderGit2 :size="11" /> {{ ws.activeProject.value.name }}
          <button type="button" class="acp-x" aria-label="移除项目" @click="ws.activeProjectCode.value = ''">×</button>
        </span>
        <span v-if="ws.boundSkillCodes.value.length" class="acp-chip is-primary">
          <Sparkles :size="11" /> 绑定技能 {{ ws.boundSkillCodes.value.length }}
        </span>
        <span v-if="ws.enableKnowledge.value" class="acp-chip is-success">
          <BookOpen :size="11" /> RAG{{ ws.knowledgeCategory.value ? ` · ${ws.knowledgeCategory.value}` : '' }}
          <button type="button" class="acp-x" aria-label="关闭知识库" @click="ws.enableKnowledge.value = false">×</button>
        </span>
        <span v-if="ws.enableMemory.value" class="acp-chip is-primary">
          <Brain :size="11" /> 记忆 ({{ ws.expertMemories.value.length }})
          <button type="button" class="acp-x" aria-label="关闭记忆" @click="ws.enableMemory.value = false">×</button>
        </span>
        <span v-if="ws.enableTools.value" class="acp-chip">
          <Wrench :size="11" /> 工具增强
          <button type="button" class="acp-x" aria-label="关闭工具" @click="ws.enableTools.value = false">×</button>
        </span>
        <span v-for="code in ws.selectedSkillCodes.value" :key="code" class="acp-chip is-warning">
          <Sparkles :size="11" /> {{ code }}
          <button type="button" class="acp-x" aria-label="移除技能" @click="removeSkill(code)">×</button>
        </span>
        <span v-for="cid in ws.selectedConnectorIds.value" :key="cid" class="acp-chip is-primary">
          <Plug :size="11" /> {{ connectorName(cid) }}
          <button type="button" class="acp-x" aria-label="移除连接器" @click="removeConnector(cid)">×</button>
        </span>
      </div>
    </template>

    <template #quick-insert>
      <div class="acp-quick">
        <button
          v-for="slash in quickSlashItems"
          :key="slash.token"
          type="button"
          class="acp-qi"
          @click="ws.composer.insertToken(slash.insert)"
        >
          {{ slash.token }}
        </button>
        <span v-if="ws.mentionTargets.value.length" class="acp-sep" />
        <button
          v-for="target in ws.mentionTargets.value"
          :key="target"
          type="button"
          class="acp-qi is-mention"
          @click="ws.composer.insertToken(`@${target} `)"
        >
          @{{ target }}
        </button>
      </div>
    </template>

    <template #body>
      <AiComposerBody
        v-model="ws.composer.draft.value"
        :attachments="ws.composer.pendingAttachments.value"
        :slash-options="ws.slashOptions.value"
        :mention-targets="ws.mentionTargets.value"
        :busy="ws.busy.value"
        :placeholder="placeholder"
        @submit="void ws.handleSend()"
        @stop="void ws.handleStop()"
        @file-pasted="(f) => void ws.composer.addAttachmentFile(f)"
        @remove-attachment="(idx) => ws.composer.removeAttachment(idx)"
      />
    </template>

    <template #toolbar>
      <input
        ref="fileInputRef"
        type="file"
        class="acp-hidden-file"
        accept=".txt,.md,.json,.yml,.yaml,.xml,.java,.ts,.tsx,.js,.jsx,.vue,.sql,.log,.csv,.py,.sh"
        @change="onFileSelected"
      />

      <AiComposerToolbar
        :busy="ws.busy.value"
        :has-draft="ws.composer.draft.value.trim().length > 0"
        :tokens-used="ws.activeTask.value?.task.tokensUsed || 0"
        :token-budget="ws.activeTask.value?.task.tokenBudget || 128000"
        @send="void ws.handleSend()"
        @stop="void ws.handleStop()"
      >
        <template #left>
          <el-select v-model="ws.mode.value" size="small" style="width: 102px">
            <el-option label="智能对话" value="CHAT" />
            <el-option label="规划模式" value="PLAN" />
            <el-option label="自动执行" value="AUTO" />
          </el-select>

          <el-select v-model="ws.hitlPolicy.value" size="small" style="width: 112px">
            <el-option label="先计划后审" value="PLAN_FIRST" />
            <el-option label="严格审批" value="STRICT" />
            <el-option label="低风险自动" value="AUTO" />
          </el-select>

          <el-popover placement="top-start" :width="260" trigger="click">
            <template #reference>
              <button type="button" class="acp-tool-btn" :class="{ active: ws.enableKnowledge.value }">
                <BookOpen :size="13" /> 知识库
              </button>
            </template>
            <div class="acp-pop">
              <div class="acp-pop-row">
                <span>启用知识库 RAG</span>
                <el-switch v-model="ws.enableKnowledge.value" size="small" />
              </div>
              <el-select
                v-model="ws.knowledgeCategory.value"
                clearable
                size="small"
                placeholder="全部分类"
                style="width: 100%"
              >
                <el-option v-for="cat in ws.knowledgeCategories.value" :key="cat" :label="cat" :value="cat" />
              </el-select>
              <div class="acp-pop-hint">当前可见 {{ ws.knowledgeDocs.value.length }} 篇文档</div>
            </div>
          </el-popover>

          <el-popover placement="top-start" :width="260" trigger="click">
            <template #reference>
              <button
                type="button"
                class="acp-tool-btn"
                :class="{ active: ws.selectedSkillCodes.value.length > 0 || ws.boundSkillCodes.value.length > 0 }"
              >
                <Sparkles :size="13" /> 技能<span v-if="totalSkillCount"> ({{ totalSkillCount }})</span>
              </button>
            </template>
            <div class="acp-pop">
              <div class="acp-pop-row">
                <strong>本轮技能</strong>
                <button type="button" class="acp-link" @click="ws.skillDrawerOpen.value = true">管理 →</button>
              </div>
              <el-checkbox-group v-model="ws.selectedSkillCodes.value" class="acp-checks">
                <el-checkbox v-for="s in ws.skills.value" :key="s.code" :value="s.code">
                  {{ s.name }}
                </el-checkbox>
              </el-checkbox-group>
            </div>
          </el-popover>

          <el-popover placement="top-start" :width="260" trigger="click">
            <template #reference>
              <button
                type="button"
                class="acp-tool-btn"
                :class="{ active: ws.selectedConnectorIds.value.length > 0 }"
              >
                <Plug :size="13" /> 连接器<span v-if="ws.selectedConnectorIds.value.length"> ({{ ws.selectedConnectorIds.value.length }})</span>
              </button>
            </template>
            <div class="acp-pop">
              <div class="acp-pop-row">
                <strong>本轮连接器</strong>
                <button type="button" class="acp-link" @click="ws.connectorDrawerOpen.value = true">调试 →</button>
              </div>
              <el-checkbox-group v-model="ws.selectedConnectorIds.value" class="acp-checks">
                <el-checkbox v-for="c in ws.connectors.value" :key="c.id" :value="c.id">
                  {{ c.displayName || c.name }}
                </el-checkbox>
              </el-checkbox-group>
            </div>
          </el-popover>

          <button
            type="button"
            class="acp-tool-btn"
            :class="{ active: ws.enableMemory.value }"
            @click="ws.enableMemory.value = !ws.enableMemory.value"
          >
            <Brain :size="13" /> 记忆 ({{ ws.expertMemories.value.length }})
          </button>

          <button
            type="button"
            class="acp-tool-btn"
            :class="{ active: ws.enableTools.value }"
            @click="ws.enableTools.value = !ws.enableTools.value"
          >
            <Wrench :size="13" /> 工具
          </button>

          <button type="button" class="acp-tool-btn" @click="fileInputRef?.click()">
            <Paperclip :size="13" /> 附件
          </button>
        </template>
      </AiComposerToolbar>
    </template>
  </AiComposerShell>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { BookOpen, Brain, FolderGit2, Paperclip, Plug, Sparkles, Wrench } from 'lucide-vue-next'
import {
  AiComposerBody,
  AiComposerShell,
  AiComposerToolbar,
  AiQueuedMessagesBar,
} from '@matecloud/ui'
import { DEFAULT_SLASH_COMMANDS, type AgentChatWorkspace } from '../composables/useAgentChatWorkspace'

const props = defineProps<{
  ws: AgentChatWorkspace
  placeholder?: string
}>()

const fileInputRef = ref<HTMLInputElement | null>(null)
const quickSlashItems = DEFAULT_SLASH_COMMANDS

const totalSkillCount = computed(
  () => new Set([...props.ws.boundSkillCodes.value, ...props.ws.selectedSkillCodes.value]).size,
)

const hasMountedChips = computed(() =>
  Boolean(
    props.ws.activeProject.value
    || props.ws.boundSkillCodes.value.length
    || props.ws.enableKnowledge.value
    || props.ws.enableMemory.value
    || props.ws.enableTools.value
    || props.ws.selectedSkillCodes.value.length
    || props.ws.selectedConnectorIds.value.length,
  ),
)

function connectorName(id: string): string {
  return props.ws.connectors.value.find((c) => c.id === id)?.name || id
}

function removeSkill(code: string) {
  props.ws.selectedSkillCodes.value = props.ws.selectedSkillCodes.value.filter((c) => c !== code)
}

function removeConnector(id: string) {
  props.ws.selectedConnectorIds.value = props.ws.selectedConnectorIds.value.filter((c) => c !== id)
}

function onFileSelected(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (file) void props.ws.composer.addAttachmentFile(file)
}
</script>

<style scoped>
.acp-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.acp-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
}

.acp-chip.is-primary {
  background: var(--mc-primary-light-5);
  border-color: color-mix(in srgb, var(--mc-primary) 26%, var(--mc-border));
  color: var(--mc-primary);
}

.acp-chip.is-success {
  background: var(--mc-success-soft);
  border-color: color-mix(in srgb, var(--mc-success) 26%, var(--mc-border));
  color: var(--mc-success-strong);
}

.acp-chip.is-warning {
  background: var(--mc-warning-soft);
  border-color: color-mix(in srgb, var(--mc-warning) 26%, var(--mc-border));
  color: var(--mc-warning-strong);
}

.acp-x {
  border: none;
  background: transparent;
  color: inherit;
  cursor: pointer;
  padding: 0 2px;
  font-size: 12.5px;
  line-height: 1;
}

.acp-quick {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
}

.acp-qi {
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  border-radius: 999px;
  padding: 1px 7px;
  font-size: 11px;
  cursor: pointer;
}

.acp-qi:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.acp-qi.is-mention {
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  border-color: color-mix(in srgb, var(--mc-primary) 26%, var(--mc-border));
}

.acp-sep {
  width: 1px;
  height: 12px;
  background: var(--mc-border);
  margin: 0 2px;
}

.acp-hidden-file {
  display: none;
}

.acp-tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
  color: var(--mc-text-secondary);
  border-radius: var(--mc-radius-sm);
  padding: 4px 8px;
  font-size: 11.5px;
  cursor: pointer;
}

.acp-tool-btn:hover {
  border-color: var(--mc-primary);
  color: var(--mc-primary);
}

.acp-tool-btn.active {
  border-color: var(--mc-primary);
  background: var(--mc-primary-light-5);
  color: var(--mc-primary);
  font-weight: 500;
}

.acp-pop {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.acp-pop-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--mc-text-primary);
}

.acp-link {
  border: none;
  background: transparent;
  color: var(--mc-primary);
  font-size: 11.5px;
  cursor: pointer;
}

.acp-checks {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 180px;
  overflow-y: auto;
}

.acp-pop-hint {
  font-size: 11px;
  color: var(--mc-text-muted);
}
</style>
