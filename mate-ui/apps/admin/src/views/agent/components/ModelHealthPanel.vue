<template>
  <div class="mhp-root">
    <div class="mhp-toolbar">
      <span class="mhp-hint">
        进程内熔断器自动区分供应商级故障（401/402/429，冷却整个供应商）与模型级故障（404/502/503/超时，仅冷却该模型）；400 参数错误不触发盲切。指数退避阶梯：60s → 180s → 450s → 900s。
      </span>
      <div class="mhp-actions">
        <el-button size="small" @click="emit('refresh')">
          <RefreshCw :size="13" /> 刷新状态
        </el-button>
        <el-button size="small" type="warning" plain :disabled="!entries.length" @click="emit('reset')">
          重置全部熔断
        </el-button>
      </div>
    </div>

    <el-table v-if="entries.length" :data="entries" border stripe size="small">
      <el-table-column label="供应商" prop="providerCode" width="150">
        <template #default="{ row }">
          <span class="mhp-vendor">
            <img :src="getProviderLogo(row.providerCode)" class="mhp-logo" alt="" />
            <strong>{{ row.providerCode }}</strong>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="模型" prop="modelId" min-width="170">
        <template #default="{ row }">
          <code>{{ row.modelId || '（全部模型）' }}</code>
        </template>
      </el-table-column>
      <el-table-column label="作用域" prop="scope" width="100">
        <template #default="{ row }">
          <MateBadge :type="row.scope === 'PROVIDER' ? 'warning' : 'info'">{{ row.scope }}</MateBadge>
        </template>
      </el-table-column>
      <el-table-column label="状态" prop="status" width="130">
        <template #default="{ row }">
          <AiStatusDot
            :state="row.status === 'COOLDOWN' ? 'error' : 'online'"
            :label="row.status === 'COOLDOWN' ? `冷却 ${row.cooldownRemainingSec}s` : '健康'"
          />
        </template>
      </el-table-column>
      <el-table-column label="故障分类" prop="failureKind" width="150" />
      <el-table-column label="连续失败" prop="consecutiveFailures" width="84" align="center" />
      <el-table-column label="最近错误" prop="lastError" min-width="220" show-overflow-tooltip />
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="emit('reset', row.providerCode, row.modelId || undefined)">
            重置
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-else class="mhp-empty">当前无任何故障或熔断记录，所有供应商运行正常。</div>
  </div>
</template>

<script setup lang="ts">
import { RefreshCw } from 'lucide-vue-next'
import { AiStatusDot, MateBadge } from '@matecloud/ui'
import type { LlmHealthEntry } from '@matecloud/core'
import { getProviderLogo } from '@/utils/providerIcons'

defineProps<{
  entries: LlmHealthEntry[]
}>()

const emit = defineEmits<{
  (e: 'refresh'): void
  (e: 'reset', providerCode?: string, modelId?: string): void
}>()
</script>

<style scoped>
.mhp-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.mhp-hint {
  font-size: 12.5px;
  color: var(--mc-text-muted, #676f83);
  max-width: 720px;
}
.mhp-actions {
  display: flex;
  gap: 8px;
}
.mhp-vendor {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.mhp-logo {
  width: 18px;
  height: 18px;
  object-fit: contain;
  border-radius: 3px;
  background: var(--mc-logo-plate, #fff);
  padding: 1px;
  flex-shrink: 0;
}
.mhp-empty {
  padding: 24px;
  text-align: center;
  color: var(--mc-text-muted, #676f83);
  font-size: 13px;
}
</style>
