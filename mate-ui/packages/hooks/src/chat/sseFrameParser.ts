export interface ParsedSseFrame {
  id?: string
  seq?: number
  event: string
  data: unknown
  rawData: string
}

export interface SseChunkParser {
  push(chunk: string): ParsedSseFrame[]
  flush(): ParsedSseFrame[]
  getLastEventSeq(): number
  reset(initialSeq?: number): void
}

const ACTIVE_STREAM_STATUSES = new Set(['PLANNING', 'RUNNING', 'VERIFYING'])

export function shouldAttachLiveStream(status?: string | null): boolean {
  if (!status) return false
  return ACTIVE_STREAM_STATUSES.has(status.toUpperCase())
}

export function isTerminalTaskStatus(status?: string | null): boolean {
  if (!status) return false
  const up = status.toUpperCase()
  return up === 'SUCCEEDED' || up === 'FAILED' || up === 'CANCELLED' || up === 'ROLLED_BACK'
}

export function computeReconnectDelayMs(
  attempt: number,
  baseMs = 1000,
  maxMs = 16000,
): number {
  const safeAttempt = Math.max(0, Math.floor(attempt))
  return Math.min(maxMs, baseMs * Math.pow(2, safeAttempt))
}

export function createSseChunkParser(initialSeq = 0): SseChunkParser {
  let buffer = ''
  let lastEventSeq = Math.max(0, initialSeq)

  function parseSingleFrame(rawFrame: string): ParsedSseFrame | null {
    if (!rawFrame.trim()) return null
    const lines = rawFrame.split('\n')
    let id = ''
    let eventType = ''
    const dataLines: string[] = []
    let hasNonComment = false

    for (const rawLine of lines) {
      if (!rawLine || rawLine.startsWith(':')) continue
      hasNonComment = true
      if (rawLine.startsWith('id:')) {
        id = rawLine.slice(3).trim()
      } else if (rawLine.startsWith('event:')) {
        eventType = rawLine.slice(6).trim()
      } else if (rawLine.startsWith('data:')) {
        dataLines.push(rawLine.slice(5).replace(/^ /, ''))
      }
    }

    if (!hasNonComment) return null

    const rawData = dataLines.join('\n')
    let data: unknown = rawData
    let seq: number | undefined

    if (id) {
      const parsedId = Number(id)
      if (Number.isFinite(parsedId) && parsedId > 0) {
        seq = parsedId
        if (parsedId > lastEventSeq) lastEventSeq = parsedId
      }
    }

    if (rawData) {
      try {
        const parsed = JSON.parse(rawData) as Record<string, unknown>
        data = parsed
        if (!eventType && typeof parsed?.type === 'string') {
          eventType = parsed.type
        }
        if (typeof parsed?.seq === 'number' && Number.isFinite(parsed.seq)) {
          seq = parsed.seq
          if (parsed.seq > lastEventSeq) lastEventSeq = parsed.seq
        }
      } catch {
        // Keep rawData string for non-JSON payloads
      }
    }

    return {
      id: id || undefined,
      seq,
      event: eventType || 'message',
      data,
      rawData,
    }
  }

  return {
    push(chunk: string): ParsedSseFrame[] {
      if (!chunk) return []
      buffer += chunk.replace(/\r\n/g, '\n').replace(/\r/g, '\n')
      const parts = buffer.split('\n\n')
      buffer = parts.pop() ?? ''
      const frames: ParsedSseFrame[] = []
      for (const part of parts) {
        const frame = parseSingleFrame(part)
        if (frame) frames.push(frame)
      }
      return frames
    },

    flush(): ParsedSseFrame[] {
      if (!buffer.trim()) {
        buffer = ''
        return []
      }
      const tail = buffer
      buffer = ''
      const frame = parseSingleFrame(tail)
      return frame ? [frame] : []
    },

    getLastEventSeq(): number {
      return lastEventSeq
    },

    reset(nextInitialSeq = 0): void {
      buffer = ''
      lastEventSeq = Math.max(0, nextInitialSeq)
    },
  }
}
