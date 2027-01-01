<template>
  <el-dialog
    :model-value="modelValue"
    title="分享对话（DLP 脱敏只读快照）"
    width="560px"
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
  >
    <div class="ai-share">
      <div class="ai-share__notice">
        对外只读快照会由平台 DLP 引擎自动脱敏凭证与敏感字段，并剥离内部原始工具载荷。
      </div>

      <div class="ai-share__create">
        <el-select
          :model-value="expireHours"
          size="small"
          style="width: 150px"
          @update:model-value="(val: number) => emit('update:expireHours', val)"
        >
          <el-option label="24 小时有效" :value="24" />
          <el-option label="7 天有效" :value="168" />
          <el-option label="30 天有效" :value="720" />
          <el-option label="永久有效" :value="0" />
        </el-select>
        <el-button size="small" type="primary" :loading="creating" @click="emit('create')">
          生成只读分享链接
        </el-button>
      </div>

      <div v-loading="loading" class="ai-share__list">
        <div v-if="!items.length" class="ai-share__empty">
          暂无分享链接，点击上方按钮创建免登录只读链接。
        </div>

        <div
          v-for="item in items"
          :key="item.id"
          class="ai-share__row"
          :class="{ 'is-revoked': item.revoked }"
        >
          <div class="ai-share__info">
            <div class="ai-share__title">{{ item.title }}</div>
            <div class="ai-share__meta">
              浏览 {{ item.viewCount }} 次 ·
              {{
                item.revoked
                  ? '已撤销'
                  : (item.expiresAt ? `至 ${item.expiresAt.replace('T', ' ').slice(0, 16)}` : '永久有效')
              }}
            </div>
          </div>

          <div class="ai-share__actions">
            <el-button v-if="!item.revoked" size="small" link type="primary" @click="emit('copy', item)">
              复制链接
            </el-button>
            <el-button v-if="!item.revoked" size="small" link type="danger" @click="emit('revoke', item)">
              撤销
            </el-button>
          </div>
        </div>
      </div>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
export interface AiShareLinkItem {
  id: string
  shareToken: string
  title: string
  expiresAt?: string | null
  revoked: boolean
  viewCount: number
}

withDefaults(
  defineProps<{
    modelValue: boolean
    expireHours: number
    items: AiShareLinkItem[]
    loading?: boolean
    creating?: boolean
  }>(),
  {
    loading: false,
    creating: false,
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'update:expireHours', value: number): void
  (e: 'create'): void
  (e: 'copy', item: AiShareLinkItem): void
  (e: 'revoke', item: AiShareLinkItem): void
}>()
</script>

<style scoped>
.ai-share {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ai-share__notice {
  font-size: 12px;
  line-height: 1.5;
  padding: 8px 11px;
  border-radius: var(--mc-radius);
  background: var(--mc-primary-light-5);
  color: var(--mc-text-secondary);
  border: 1px solid color-mix(in srgb, var(--mc-primary) 24%, var(--mc-border));
}

.ai-share__create {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ai-share__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 280px;
  overflow-y: auto;
}

.ai-share__empty {
  padding: 20px 10px;
  text-align: center;
  font-size: 12px;
  color: var(--mc-text-muted);
}

.ai-share__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 11px;
  border-radius: var(--mc-radius);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-soft);
}

.ai-share__row.is-revoked {
  opacity: 0.6;
}

.ai-share__info {
  min-width: 0;
  flex: 1;
}

.ai-share__title {
  font-size: 13px;
  font-weight: 600;
  color: var(--mc-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-share__meta {
  font-size: 11px;
  color: var(--mc-text-muted);
  margin-top: 2px;
}

.ai-share__actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}
</style>
