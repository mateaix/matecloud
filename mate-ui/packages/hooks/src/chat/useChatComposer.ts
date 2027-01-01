import { computed, onScopeDispose, ref, watch } from 'vue'
import {
  dedupAttachment,
  dequeueHeadMessage,
  enqueueMessage,
  parseDraftRecord,
  queueKeyFor,
  reclaimQueuedMessage,
  removeQueuedMessage,
  reorderQueuedMessage,
  requeueFrontMessage,
  serializeDraftRecord,
  shouldFlushQueue,
  validateAttachmentFile,
  type AttachmentValidationConfig,
  type DraftAttachmentItem,
  type QueuedChatMessage,
} from './composerState'

export interface UseChatComposerOptions {
  storagePrefix?: string
  attachmentConfig?: AttachmentValidationConfig
  draftDebounceMs?: number
  onRegisterAttachment?: (item: DraftAttachmentItem) => Promise<string | undefined>
  onNotify?: (level: 'success' | 'warning' | 'error', message: string) => void
}

async function computeSha256Hex(buffer: ArrayBuffer): Promise<string> {
  if (typeof crypto === 'undefined' || !crypto.subtle) {
    return `${buffer.byteLength}-${Date.now()}`
  }
  const digest = await crypto.subtle.digest('SHA-256', buffer)
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('')
}

export function useChatComposer(opts?: UseChatComposerOptions) {
  const prefix = opts?.storagePrefix ?? 'mate_chat_draft:'
  const debounceMs = opts?.draftDebounceMs ?? 180

  const sessionKey = ref(queueKeyFor('default', null))
  const draft = ref('')
  const pendingAttachments = ref<DraftAttachmentItem[]>([])
  const queues = ref<Record<string, QueuedChatMessage[]>>({})

  let saveTimer: ReturnType<typeof setTimeout> | null = null

  const currentQueue = computed<QueuedChatMessage[]>(() => queues.value[sessionKey.value] ?? [])

  function loadDraft(key: string) {
    if (typeof localStorage === 'undefined') return
    try {
      draft.value = parseDraftRecord(localStorage.getItem(`${prefix}${key}`))
    } catch {
      draft.value = ''
    }
  }

  function persistDraft(key: string, text: string) {
    if (typeof localStorage === 'undefined') return
    try {
      if (!text) {
        localStorage.removeItem(`${prefix}${key}`)
      } else {
        localStorage.setItem(`${prefix}${key}`, serializeDraftRecord(text))
      }
    } catch {
      // Ignore quota / privacy mode failures
    }
  }

  function setSessionContext(scopeKey: string, sessionId?: string | null) {
    const nextKey = queueKeyFor(scopeKey, sessionId)
    if (nextKey === sessionKey.value) return
    if (saveTimer) {
      clearTimeout(saveTimer)
      saveTimer = null
      persistDraft(sessionKey.value, draft.value)
    }
    sessionKey.value = nextKey
    loadDraft(nextKey)
  }

  watch(draft, (val) => {
    if (saveTimer) clearTimeout(saveTimer)
    const key = sessionKey.value
    saveTimer = setTimeout(() => {
      saveTimer = null
      persistDraft(key, val)
    }, debounceMs)
  })

  function clearDraft() {
    draft.value = ''
    persistDraft(sessionKey.value, '')
  }

  function insertToken(token: string) {
    const gap = draft.value && !draft.value.endsWith(' ') ? ' ' : ''
    draft.value = `${draft.value}${gap}${token}`
  }

  async function addAttachmentFile(file: File): Promise<boolean> {
    const check = validateAttachmentFile(
      { name: file.name, sizeBytes: file.size },
      opts?.attachmentConfig,
    )
    if (!check.valid) {
      opts?.onNotify?.('warning', check.message || '附件校验未通过')
      return false
    }
    const buffer = await file.arrayBuffer()
    const sha256Hex = await computeSha256Hex(buffer)
    const snippet = await file.text().then((t) => t.slice(0, 4000)).catch(() => '')

    const provisional: DraftAttachmentItem = {
      id: `local-${sha256Hex.slice(0, 12)}`,
      name: file.name,
      sizeBytes: file.size,
      mimeType: file.type || 'text/plain',
      sha256Hex,
      snippet,
      uploadedAt: Date.now(),
    }

    const dedup = dedupAttachment(pendingAttachments.value, provisional)
    if (dedup.duplicate) {
      opts?.onNotify?.('warning', `已存在相同附件：${file.name}`)
      return false
    }

    if (opts?.onRegisterAttachment) {
      try {
        const remoteId = await opts.onRegisterAttachment(provisional)
        if (remoteId) provisional.id = remoteId
      } catch {
        // Keep local snippet fallback
      }
    }

    pendingAttachments.value = [...pendingAttachments.value, provisional]
    opts?.onNotify?.('success', `已添加附件：${file.name}`)
    return true
  }

  function removeAttachment(index: number) {
    if (index < 0 || index >= pendingAttachments.value.length) return
    pendingAttachments.value = pendingAttachments.value.filter((_, i) => i !== index)
  }

  function clearAttachments() {
    pendingAttachments.value = []
  }

  function enqueueDraft(textOverride?: string): 'ok' | 'empty' | 'full' {
    const text = (textOverride ?? draft.value).trim()
    const item: QueuedChatMessage = {
      id: `q-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      text,
      attachments: pendingAttachments.value.length ? [...pendingAttachments.value] : undefined,
      createdAt: Date.now(),
    }
    const key = sessionKey.value
    const result = enqueueMessage(queues.value[key] ?? [], item)
    if (result.status === 'ok') {
      queues.value = { ...queues.value, [key]: result.list }
      clearDraft()
      clearAttachments()
    } else if (result.status === 'full') {
      opts?.onNotify?.('warning', '待发送队列已满（最多 10 条）')
    }
    return result.status
  }

  function removeQueued(id: string) {
    const key = sessionKey.value
    const next = removeQueuedMessage(queues.value[key] ?? [], id)
    queues.value = { ...queues.value, [key]: next }
  }

  function reclaimQueued(id: string) {
    const key = sessionKey.value
    const { item, list } = reclaimQueuedMessage(queues.value[key] ?? [], id)
    queues.value = { ...queues.value, [key]: list }
    if (item) {
      draft.value = item.text
      if (item.attachments?.length) {
        pendingAttachments.value = [...item.attachments]
      }
    }
    return item
  }

  function reorderQueued(fromIdx: number, toIdx: number) {
    const key = sessionKey.value
    const next = reorderQueuedMessage(queues.value[key] ?? [], fromIdx, toIdx)
    queues.value = { ...queues.value, [key]: next }
  }

  function clearQueued() {
    const key = sessionKey.value
    queues.value = { ...queues.value, [key]: [] }
  }

  function popNextIfReady(isBusy: boolean, hasPendingApproval: boolean): QueuedChatMessage | null {
    const key = sessionKey.value
    const list = queues.value[key] ?? []
    if (!shouldFlushQueue({ isBusy, hasPendingApproval, queueLength: list.length })) {
      return null
    }
    const { head, list: rest } = dequeueHeadMessage(list)
    queues.value = { ...queues.value, [key]: rest }
    return head
  }

  function restoreFailedHead(item: QueuedChatMessage) {
    const key = sessionKey.value
    queues.value = {
      ...queues.value,
      [key]: requeueFrontMessage(queues.value[key] ?? [], item),
    }
  }

  loadDraft(sessionKey.value)

  onScopeDispose(() => {
    if (saveTimer) {
      clearTimeout(saveTimer)
      saveTimer = null
      persistDraft(sessionKey.value, draft.value)
    }
  })

  return {
    sessionKey,
    draft,
    pendingAttachments,
    currentQueue,
    setSessionContext,
    clearDraft,
    insertToken,
    addAttachmentFile,
    removeAttachment,
    clearAttachments,
    enqueueDraft,
    removeQueued,
    reclaimQueued,
    reorderQueued,
    clearQueued,
    popNextIfReady,
    restoreFailedHead,
  }
}
