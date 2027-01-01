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
        <p class="share-notice">
          内容已由平台 DLP 引擎自动脱敏，仅展示公开对话消息与思考摘要，不包含内部工具原始载荷。
        </p>

        <div class="share-turns">
          <AiTurnView
            v-for="turn in readonlyTurns"
            :key="turn.id"
            :turn="turn"
            readonly
            @copy="copyText"
          />
        </div>
      </template>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { AiTurnView, MateMessage, type AiTurnData } from '@matecloud/ui'
import { agentApi, type SharedTaskSnapshot } from '@matecloud/core'

defineOptions({ name: 'AgentShareView' })

const route = useRoute()
const loading = ref(true)
const errorMsg = ref('')
const snapshot = ref<SharedTaskSnapshot | null>(null)

const readonlyTurns = computed<AiTurnData[]>(() => {
  if (!snapshot.value) return []
  const turns: AiTurnData[] = []
  let current: AiTurnData | null = null

  for (const msg of snapshot.value.messages) {
    if (msg.role === 'user') {
      current = {
        id: `share-${msg.id}`,
        userSpeaker: msg.speaker || '用户',
        userText: msg.content,
        thoughtText: '',
        processItems: [],
        answerText: '',
        speakerName: snapshot.value.agentName || 'Assistant',
        totalLatencyMs: 0,
        status: 'completed',
      }
      turns.push(current)
      continue
    }

    if (!current) {
      current = {
        id: `share-lead-${msg.id}`,
        thoughtText: '',
        processItems: [],
        answerText: '',
        speakerName: msg.speaker || snapshot.value.agentName || 'Assistant',
        totalLatencyMs: 0,
        status: 'completed',
      }
      turns.push(current)
    }

    if (msg.kind === 'THOUGHT') {
      current.thoughtText = current.thoughtText
        ? `${current.thoughtText}\n\n${msg.content}`
        : msg.content
    } else {
      current.answerText = current.answerText
        ? `${current.answerText}\n\n${msg.content}`
        : msg.content
    }
  }
  return turns
})

async function copyText(text: string) {
  try {
    await navigator.clipboard.writeText(text)
    MateMessage.success('已复制到剪贴板')
  } catch {
    MateMessage.warning('当前浏览器不支持自动复制')
  }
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
  } catch (e: unknown) {
    errorMsg.value = e instanceof Error ? e.message : '加载分享快照失败'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.share-page {
  min-height: 100vh;
  background: var(--mc-bg-soft);
  color: var(--mc-text-primary);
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
  border-bottom: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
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
  background: var(--mc-primary);
}

.share-meta {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12px;
  color: var(--mc-text-muted);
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
  border-radius: var(--mc-radius-lg);
  border: 1px solid var(--mc-border);
  background: var(--mc-bg-elevated);
  color: var(--mc-text-secondary);
}

.share-state.is-error {
  color: var(--mc-danger-strong);
  background: var(--mc-danger-soft);
}

.share-title {
  margin: 0 0 8px;
  font-size: 22px;
  font-weight: 700;
}

.share-notice {
  margin: 0 0 22px;
  font-size: 12.5px;
  color: var(--mc-text-secondary);
  padding: 8px 12px;
  border-radius: var(--mc-radius);
  background: var(--mc-primary-light-5);
  border: 1px solid color-mix(in srgb, var(--mc-primary) 24%, var(--mc-border));
}

.share-turns {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
</style>
