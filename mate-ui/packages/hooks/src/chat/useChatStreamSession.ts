import { computed, onScopeDispose, ref, shallowRef } from 'vue'
import {
  createGeneratingGateState,
  isGeneratingActive,
  reduceGeneratingGate,
  type ActiveToolCall,
  type GeneratingGateState,
} from './generatingGate'
import {
  computeReconnectDelayMs,
  createSseChunkParser,
  isTerminalTaskStatus,
  shouldAttachLiveStream,
} from './sseFrameParser'

export const DEFAULT_SSE_REFRESH_EVENTS = new Set([
  'plan.ready',
  'tool.result',
  'mcp.tool.start',
  'mcp.tool.finish',
  'approval.required',
  'approval.decided',
  'approval.im_notified',
  'task.status',
  'team.member.started',
  'team.member.completed',
  'handoff.taken',
  'handoff.resumed',
  'release.waiting_approval',
  'release.canary_active',
  'release.promoted',
  'release.rolled_back',
])

export interface UseChatStreamSessionOptions {
  buildStreamUrl: (taskId: string) => string
  buildHeaders?: (lastEventSeq: number) => Record<string, string>
  onRefreshSnapshot: (taskId: string, opts: { refreshList: boolean; clearLive: boolean; eventType: string }) => Promise<void>
  onStreamError?: (taskId: string, message: string) => void
  onDeltaFlushed?: () => void
  refreshEvents?: ReadonlySet<string>
  maxReconnectAttempts?: number
  baseReconnectMs?: number
  maxReconnectMs?: number
}

function defaultBuildHeaders(lastEventSeq: number): Record<string, string> {
  const headers: Record<string, string> = { Accept: 'text/event-stream' }
  if (typeof localStorage !== 'undefined') {
    const token = localStorage.getItem('mate_token')
    if (token) headers.Authorization = `Bearer ${token}`
    const tenantId = localStorage.getItem('mate_tenant_id')
    if (tenantId) headers['X-Tenant-Id'] = tenantId
  }
  if (lastEventSeq > 0) headers['Last-Event-ID'] = String(lastEventSeq)
  return headers
}

/**
 * Stateful SSE consumer wrapping pure generatingGate + sseFrameParser machines.
 * Batches high-frequency token deltas via requestAnimationFrame to prevent layout thrashing.
 */
export function useChatStreamSession(opts: UseChatStreamSessionOptions) {
  const gate = shallowRef<GeneratingGateState>(createGeneratingGateState())
  const streamingThought = ref('')
  const streamingContent = ref('')
  const lastEventSeq = ref(0)
  const reconnecting = ref(false)
  const reconnectAttempt = ref(0)
  const refreshEvents = opts.refreshEvents ?? DEFAULT_SSE_REFRESH_EVENTS
  const maxReconnectAttempts = opts.maxReconnectAttempts ?? 6

  let abortCtrl: AbortController | null = null
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null
  let rafId: number | null = null
  let pendingThought = ''
  let pendingContent = ''
  let activeStreamTaskId: string | null = null
  let refreshing = false
  let disposed = false
  const lastSeqByTask = new Map<string, number>()

  const isBusy = computed(() => isGeneratingActive(gate.value.phase))
  const phase = computed(() => gate.value.phase)
  const activeToolCallList = computed<ActiveToolCall[]>(() =>
    Object.values(gate.value.activeTools),
  )

  function cancelRaf() {
    if (rafId != null && typeof cancelAnimationFrame === 'function') {
      cancelAnimationFrame(rafId)
    }
    rafId = null
  }

  function flushPendingDeltas() {
    rafId = null
    if (disposed) return
    let changed = false
    if (pendingThought) {
      const delta = pendingThought
      pendingThought = ''
      gate.value = reduceGeneratingGate(gate.value, {
        type: gate.value.firstByteAt == null ? 'first_thought_delta' : 'thought_delta',
        delta,
        now: Date.now(),
      })
      streamingThought.value = gate.value.thoughtBuffer
      changed = true
    }
    if (pendingContent) {
      const delta = pendingContent
      pendingContent = ''
      gate.value = reduceGeneratingGate(gate.value, {
        type: gate.value.firstByteAt == null ? 'first_content_delta' : 'content_delta',
        delta,
        now: Date.now(),
      })
      streamingContent.value = gate.value.contentBuffer
      changed = true
    }
    if (changed) opts.onDeltaFlushed?.()
  }

  function scheduleDeltaFlush() {
    if (rafId != null) return
    if (typeof requestAnimationFrame === 'function') {
      rafId = requestAnimationFrame(flushPendingDeltas)
    } else {
      flushPendingDeltas()
    }
  }

  function clearBuffers() {
    cancelRaf()
    pendingThought = ''
    pendingContent = ''
    streamingThought.value = ''
    streamingContent.value = ''
  }

  function stopStream(resetSeq = false) {
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
    if (abortCtrl) {
      abortCtrl.abort()
      abortCtrl = null
    }
    reconnecting.value = false
    activeStreamTaskId = null
    if (resetSeq) {
      lastEventSeq.value = 0
      reconnectAttempt.value = 0
      clearBuffers()
      gate.value = reduceGeneratingGate(gate.value, { type: 'reset' })
    }
  }

  function beginSend(taskId: string | null, turnId = `turn-${Date.now()}`) {
    clearBuffers()
    gate.value = reduceGeneratingGate(gate.value, {
      type: 'send_start',
      taskId,
      turnId,
      now: Date.now(),
    })
  }

  function markAborted(reason?: string) {
    flushPendingDeltas()
    stopStream(false)
    gate.value = reduceGeneratingGate(gate.value, {
      type: 'task_aborted',
      now: Date.now(),
      reason,
    })
  }

  function markCompleted(clearLive = true) {
    flushPendingDeltas()
    stopStream(false)
    if (clearLive) clearBuffers()
    gate.value = reduceGeneratingGate(gate.value, {
      type: 'task_completed',
      now: Date.now(),
      clearBuffers: clearLive,
    })
  }

  function markError(message: string, resumable = true) {
    flushPendingDeltas()
    stopStream(false)
    gate.value = reduceGeneratingGate(gate.value, {
      type: 'task_error',
      now: Date.now(),
      message,
      resumable,
    })
  }

  function markApprovalResumed(taskId: string) {
    clearBuffers()
    gate.value = reduceGeneratingGate(gate.value, {
      type: 'approval_resumed',
      taskId,
      turnId: `resume-${Date.now()}`,
      now: Date.now(),
    })
    startStream(taskId, false)
  }

  function hydrateFromTaskSnapshot(taskId: string, status: string, errorMessage?: string | null) {
    const prevTaskId = gate.value.taskId
    if (prevTaskId && prevTaskId !== taskId) {
      stopStream(true)
    }
    gate.value = reduceGeneratingGate(gate.value, {
      type: 'hydrate_from_snapshot',
      taskId,
      status,
      now: Date.now(),
      errorMessage,
    })
    if (shouldAttachLiveStream(status)) {
      startStream(taskId, prevTaskId === taskId)
    } else if (isTerminalTaskStatus(status)) {
      clearBuffers()
      stopStream(false)
    }
  }

  async function safeRefresh(taskId: string, refreshList: boolean, clearLive: boolean, eventType: string) {
    if (refreshing || disposed) return
    refreshing = true
    try {
      await opts.onRefreshSnapshot(taskId, { refreshList, clearLive, eventType })
    } finally {
      refreshing = false
    }
  }

  function scheduleReconnect(taskId: string) {
    if (disposed || reconnectAttempt.value >= maxReconnectAttempts) {
      reconnecting.value = false
      return
    }
    const delayMs = computeReconnectDelayMs(
      reconnectAttempt.value,
      opts.baseReconnectMs,
      opts.maxReconnectMs,
    )
    reconnectAttempt.value += 1
    reconnecting.value = true
    reconnectTimer = setTimeout(() => {
      reconnectTimer = null
      if (!disposed && activeStreamTaskId === taskId && isBusy.value) {
        startStream(taskId, true)
      }
    }, delayMs)
  }

  function startStream(taskId: string, isReconnect = false) {
    const prevKnownSeq = lastSeqByTask.get(taskId) ?? 0
    const resumeSeq = isReconnect ? Math.max(lastEventSeq.value, prevKnownSeq) : prevKnownSeq
    // Stop prior emitter/timers without wiping per-task high-water mark so follow-up turns skip replayed deltas
    stopStream(false)
    if (!isReconnect) {
      clearBuffers()
      reconnectAttempt.value = 0
    }
    lastEventSeq.value = resumeSeq
    activeStreamTaskId = taskId
    const controller = new AbortController()
    abortCtrl = controller
    const parser = createSseChunkParser(resumeSeq)

    void (async () => {
      try {
        const headerFn = opts.buildHeaders ?? defaultBuildHeaders
        const res = await fetch(opts.buildStreamUrl(taskId), {
          method: 'GET',
          headers: headerFn(resumeSeq),
          signal: controller.signal,
        })
        if (!res.ok || !res.body) {
          if (!controller.signal.aborted && isBusy.value) {
            scheduleReconnect(taskId)
          }
          return
        }
        reconnectAttempt.value = 0
        reconnecting.value = false
        const reader = res.body.getReader()
        const decoder = new TextDecoder()

        while (!controller.signal.aborted && !disposed) {
          const { value, done } = await reader.read()
          if (done) break
          const chunk = decoder.decode(value, { stream: true })
          const frames = parser.push(chunk)
          const nextSeq = Math.max(lastEventSeq.value, parser.getLastEventSeq())
          lastEventSeq.value = nextSeq
          if (nextSeq > 0) {
            lastSeqByTask.set(taskId, nextSeq)
          }

          for (const frame of frames) {
            const payload = (
              frame.data && typeof frame.data === 'object' && 'payload' in frame.data
                ? (frame.data as Record<string, unknown>).payload
                : null
            ) as Record<string, unknown> | null

            if (frame.event === 'thought.delta') {
              const delta = payload?.delta
              if (typeof delta === 'string' && delta) {
                pendingThought += delta
                scheduleDeltaFlush()
              }
              continue
            }
            if (frame.event === 'message.delta') {
              const delta = payload?.delta
              if (typeof delta === 'string' && delta) {
                pendingContent += delta
                scheduleDeltaFlush()
              }
              continue
            }
            if (frame.event === 'mcp.tool.start') {
              flushPendingDeltas()
              const key = String(payload?.toolCallId || `${payload?.connectorId || ''}:${payload?.toolName || ''}`)
              gate.value = reduceGeneratingGate(gate.value, {
                type: 'tool_start',
                key,
                connectorId: String(payload?.connectorId || ''),
                toolName: String(payload?.toolName || ''),
                now: Date.now(),
              })
              opts.onDeltaFlushed?.()
              continue
            }
            if (frame.event === 'mcp.tool.finish') {
              flushPendingDeltas()
              const key = String(payload?.toolCallId || `${payload?.connectorId || ''}:${payload?.toolName || ''}`)
              gate.value = reduceGeneratingGate(gate.value, {
                type: 'tool_finish',
                key,
                connectorId: String(payload?.connectorId || ''),
                toolName: String(payload?.toolName || ''),
                status: String(payload?.status || 'DONE'),
                now: Date.now(),
              })
              await safeRefresh(taskId, false, false, frame.event)
              continue
            }
            if (frame.event === 'task.error' || frame.event === 'error') {
              const msg = typeof payload?.message === 'string' ? payload.message : '流式响应中断'
              markError(msg, true)
              opts.onStreamError?.(taskId, msg)
              continue
            }
            if (frame.event === 'task.token_limit') {
              flushPendingDeltas()
              gate.value = reduceGeneratingGate(gate.value, {
                type: 'token_limit_reached',
                now: Date.now(),
                message: typeof payload?.message === 'string' ? payload.message : undefined,
              })
              await safeRefresh(taskId, true, false, frame.event)
              continue
            }
            if (frame.event === 'approval.required') {
              flushPendingDeltas()
              gate.value = reduceGeneratingGate(gate.value, {
                type: 'approval_required',
                now: Date.now(),
              })
              await safeRefresh(taskId, true, true, frame.event)
              continue
            }
            if (frame.event === 'task.status') {
              const nextStatus = String(payload?.status || '').toUpperCase()
              if (nextStatus === 'RUNNING' || nextStatus === 'PLANNING') {
                // Drop any prior-turn replayed deltas emitted before this new turn boundary
                clearBuffers()
                gate.value = reduceGeneratingGate(gate.value, {
                  type: 'turn_boundary_reset',
                  now: Date.now(),
                })
                await safeRefresh(taskId, true, false, frame.event)
                continue
              }
              if (isTerminalTaskStatus(nextStatus)) {
                await safeRefresh(taskId, true, true, frame.event)
                continue
              }
            }
            if (refreshEvents.has(frame.event)) {
              flushPendingDeltas()
              const clearLive =
                frame.event === 'task.status'
                || frame.event === 'approval.required'
                || frame.event === 'plan.ready'
              await safeRefresh(taskId, frame.event !== 'tool.result', clearLive, frame.event)
            }
          }
        }

        const tailFrames = parser.flush()
        if (tailFrames.length) {
          const tailSeq = Math.max(lastEventSeq.value, parser.getLastEventSeq())
          lastEventSeq.value = tailSeq
          if (tailSeq > 0) {
            lastSeqByTask.set(taskId, tailSeq)
          }
        }

        if (!controller.signal.aborted && !disposed && isBusy.value && activeStreamTaskId === taskId) {
          scheduleReconnect(taskId)
        }
      } catch (err: unknown) {
        const name = err instanceof Error ? err.name : ''
        if (name !== 'AbortError' && !disposed && isBusy.value && activeStreamTaskId === taskId) {
          scheduleReconnect(taskId)
        }
      }
    })()
  }

  onScopeDispose(() => {
    disposed = true
    stopStream(false)
    cancelRaf()
  })

  return {
    gate,
    phase,
    isBusy,
    streamingThought,
    streamingContent,
    activeToolCallList,
    lastEventSeq,
    reconnecting,
    reconnectAttempt,
    beginSend,
    startStream,
    stopStream,
    clearBuffers,
    markAborted,
    markCompleted,
    markError,
    markApprovalResumed,
    hydrateFromTaskSnapshot,
  }
}
