export const CHAT_QUEUE_MAX_ITEMS = 10

export const DEFAULT_ATTACHMENT_MAX_BYTES = 2 * 1024 * 1024
export const DEFAULT_ATTACHMENT_EXTENSIONS = [
  '.txt',
  '.md',
  '.json',
  '.yml',
  '.yaml',
  '.xml',
  '.java',
  '.ts',
  '.tsx',
  '.js',
  '.jsx',
  '.vue',
  '.sql',
  '.log',
  '.csv',
  '.py',
  '.sh',
]

export interface DraftAttachmentItem {
  id: string
  name: string
  sizeBytes: number
  mimeType: string
  sha256Hex: string
  snippet: string
  uploadedAt: number
}

export interface QueuedChatMessage {
  id: string
  text: string
  attachments?: DraftAttachmentItem[]
  createdAt: number
}

export interface AttachmentValidationConfig {
  maxBytes?: number
  allowedExtensions?: readonly string[]
}

export interface AttachmentValidationResult {
  valid: boolean
  reason?: 'empty' | 'too_large' | 'unsupported_type'
  message?: string
}

export interface DraftStorageRecord {
  text: string
  updatedAt: number
}

export function queueKeyFor(scopeKey: string, sessionId?: string | null): string {
  return `${scopeKey || 'default'}:${sessionId || '__new__'}`
}

export function enqueueMessage(
  list: readonly QueuedChatMessage[],
  item: QueuedChatMessage,
  maxItems = CHAT_QUEUE_MAX_ITEMS,
): { status: 'ok' | 'empty' | 'full'; list: QueuedChatMessage[] } {
  const trimmed = item.text.trim()
  const hasAttachments = Boolean(item.attachments && item.attachments.length > 0)
  if (!trimmed && !hasAttachments) {
    return { status: 'empty', list: [...list] }
  }
  if (list.length >= maxItems) {
    return { status: 'full', list: [...list] }
  }
  return {
    status: 'ok',
    list: [...list, { ...item, text: trimmed }],
  }
}

export function removeQueuedMessage(
  list: readonly QueuedChatMessage[],
  id: string,
): QueuedChatMessage[] {
  return list.filter((item) => item.id !== id)
}

export function reclaimQueuedMessage(
  list: readonly QueuedChatMessage[],
  id: string,
): { item: QueuedChatMessage | null; list: QueuedChatMessage[] } {
  const found = list.find((item) => item.id === id) ?? null
  if (!found) return { item: null, list: [...list] }
  return {
    item: found,
    list: list.filter((entry) => entry.id !== id),
  }
}

export function reorderQueuedMessage(
  list: readonly QueuedChatMessage[],
  fromIndex: number,
  toIndex: number,
): QueuedChatMessage[] {
  if (
    fromIndex === toIndex
    || fromIndex < 0
    || toIndex < 0
    || fromIndex >= list.length
    || toIndex >= list.length
  ) {
    return [...list]
  }
  const next = [...list]
  const [moved] = next.splice(fromIndex, 1)
  if (!moved) return [...list]
  next.splice(toIndex, 0, moved)
  return next
}

export function dequeueHeadMessage(
  list: readonly QueuedChatMessage[],
): { head: QueuedChatMessage | null; list: QueuedChatMessage[] } {
  if (list.length === 0) return { head: null, list: [] }
  return {
    head: list[0] ?? null,
    list: list.slice(1),
  }
}

export function requeueFrontMessage(
  list: readonly QueuedChatMessage[],
  item: QueuedChatMessage,
  maxItems = CHAT_QUEUE_MAX_ITEMS,
): QueuedChatMessage[] {
  if (list.some((entry) => entry.id === item.id)) return [...list]
  const merged = [item, ...list]
  return merged.length > maxItems ? merged.slice(0, maxItems) : merged
}

export function shouldFlushQueue(opts: {
  isBusy: boolean
  hasPendingApproval: boolean
  queueLength: number
}): boolean {
  return !opts.isBusy && !opts.hasPendingApproval && opts.queueLength > 0
}

export function validateAttachmentFile(
  file: { name: string; sizeBytes: number },
  config?: AttachmentValidationConfig,
): AttachmentValidationResult {
  const maxBytes = config?.maxBytes ?? DEFAULT_ATTACHMENT_MAX_BYTES
  const allowed = config?.allowedExtensions ?? DEFAULT_ATTACHMENT_EXTENSIONS
  if (!file.name.trim()) {
    return { valid: false, reason: 'empty', message: '文件名不能为空' }
  }
  if (file.sizeBytes > maxBytes) {
    const maxMb = Math.round((maxBytes / (1024 * 1024)) * 10) / 10
    return {
      valid: false,
      reason: 'too_large',
      message: `单文件暂限制 ${maxMb}MB 以内`,
    }
  }
  const dotIdx = file.name.lastIndexOf('.')
  const ext = dotIdx >= 0 ? file.name.slice(dotIdx).toLowerCase() : ''
  if (!ext || !allowed.includes(ext)) {
    return {
      valid: false,
      reason: 'unsupported_type',
      message: `不支持的附件类型：${ext || '无扩展名'}`,
    }
  }
  return { valid: true }
}

export function dedupAttachment(
  list: readonly DraftAttachmentItem[],
  nextItem: DraftAttachmentItem,
): { duplicate: boolean; list: DraftAttachmentItem[] } {
  const exists = list.some(
    (entry) => nextItem.sha256Hex && entry.sha256Hex === nextItem.sha256Hex,
  )
  if (exists) {
    return { duplicate: true, list: [...list] }
  }
  return { duplicate: false, list: [...list, nextItem] }
}

export function serializeDraftRecord(text: string, now = Date.now()): string {
  const record: DraftStorageRecord = { text, updatedAt: now }
  return JSON.stringify(record)
}

export function parseDraftRecord(raw: string | null): string {
  if (!raw) return ''
  try {
    const parsed = JSON.parse(raw) as Partial<DraftStorageRecord>
    return typeof parsed?.text === 'string' ? parsed.text : ''
  } catch {
    return ''
  }
}
