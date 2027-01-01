<template>
  <div class="share-page">
    <header class="share-header">
      <div class="share-brand">
        <span class="share-dot" />
        <strong>MateCloud 智能体 · 只读分享快照</strong>
      </div>
      <div v-if="snapshot" class="share-meta">
        <span>专家：{{ snapshot.agentName }}</span>
        <span>浏览：{{ snapshot.viewCount }}</span>
        <span v-if="snapshot.expiresAt">有效期至：{{ formatTime(snapshot.expiresAt) }}</span>
        <span v-else>永久有效</span>
      </div>
    </header>

    <main class="share-main">
      <div v-if="loading" class="share-state">正在加载分享快照...</div>
      <div v-else-if="errorMsg" class="share-state is-error">
        <h2>无法访问该分享链接</h2>
        <p>{{ errorMsg }}</p>
      </div>
      <template v-else-if="snapshot">
        <h1 class="share-title">{{ snapshot.title }}</h1>
        <p class="share-notice">内容已由平台 DLP 引擎自动脱敏，仅展示公开对话消息与思考摘要，不包含内部工具原始载荷。</p>

        <div class="share-messages">
          <div
            v-for="msg in snapshot.messages"
            :key="msg.id"
            class="share-msg"
            :class="[msg.role === 'user' ? 'is-user' : 'is-assistant', msg.kind === 'THOUGHT' ? 'is-thought' : '']"
          >
            <div class="share-msg-head">
              <strong>{{ msg.kind === 'THOUGHT' ? `${msg.speaker} · 思考过程` : msg.speaker }}</strong>
              <span v-if="msg.createdAt">{{ formatTime(msg.createdAt) }}</span>
            </div>
            <div class="share-msg-body markdown-body" v-html="renderSafe(msg.content)" />
          </div>
        </div>
      </template>
    </main>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { renderMarkdown } from '@matecloud/ui'
import { agentApi, type SharedTaskSnapshot } from '@matecloud/core'

defineOptions({ name: 'AgentShareView' })

const route = useRoute()
const loading = ref(true)
const errorMsg = ref('')
const snapshot = ref<SharedTaskSnapshot | null>(null)

function renderSafe(text: string): string {
  return renderMarkdown(text || '')
}

function formatTime(raw?: string | null): string {
  if (!raw) return ''
  return raw.replace('T', ' ').slice(0, 19)
}

onMounted(async () => {
  const token = String(route.params.token || '').trim()
  if (!token) {
    errorMsg.value = '缺少有效的分享令牌'
    loading.value = false
    return
  }
  try {
    const res = await agentApi.getPublicShare(token)
    if (res && res.success && res.data) {
      snapshot.value = res.data
    } else {
      errorMsg.value = res?.msg || '分享链接不存在、已过期或已被撤销'
    }
  } catch (e: any) {
    errorMsg.value = e?.message || '加载分享快照失败'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.share-page {
  min-height: 100vh;
  background: var(--mc-bg-soft, #f9fafb);
  color: var(--mc-text-primary, #101828);
  display: flex;
  flex-direction: column;
}
.share-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 14px 24px;
  border-bottom: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
}
.share-brand {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}
.share-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--mc-primary, #155aef);
}
.share-meta {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
}
.share-main {
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
  padding: 28px 20px 60px;
}
.share-state {
  text-align: center;
  padding: 64px 20px;
  border-radius: 12px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
  color: var(--mc-text-secondary, #354052);
}
.share-state.is-error {
  color: var(--mc-danger-strong, #b42318);
  background: var(--mc-danger-soft, #fef3f2);
}
.share-title {
  margin: 0 0 8px;
  font-size: 22px;
  font-weight: 700;
}
.share-notice {
  margin: 0 0 22px;
  font-size: 12.5px;
  color: var(--mc-text-muted, #676f83);
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--mc-primary-light-5, #eff4ff);
}
.share-messages {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.share-msg {
  padding: 14px 16px;
  border-radius: 12px;
  border: 1px solid var(--mc-border, #eaecf0);
  background: var(--mc-bg-elevated, #ffffff);
}
.share-msg.is-user {
  border-color: color-mix(in srgb, var(--mc-primary, #155aef) 35%, var(--mc-border, #eaecf0));
}
.share-msg.is-thought {
  background: var(--mc-bg-soft, #f9fafb);
  border-style: dashed;
  font-size: 13px;
}
.share-msg-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--mc-text-muted, #676f83);
  margin-bottom: 8px;
}
.share-msg-body {
  font-size: 14px;
  line-height: 1.65;
  overflow-x: auto;
}
.share-msg-body :deep(pre) {
  background: var(--mc-bg-soft, #f9fafb);
  border: 1px solid var(--mc-border, #eaecf0);
  border-radius: 8px;
  padding: 10px 12px;
  overflow-x: auto;
}
</style>
