export type GeneratingPhase =
  | 'idle'
  | 'waiting_first_byte'
  | 'thinking_stream'
  | 'tool_calling'
  | 'content_stream'
  | 'waiting_approval'
  | 'aborted'
  | 'error'
  | 'completed'

export interface ActiveToolCall {
  key: string
  connectorId: string
  toolName: string
  status: 'RUNNING' | 'DONE' | 'FAILED' | string
  startedAt: number
  finishedAt?: number
}

export interface GeneratingGateState {
  phase: GeneratingPhase
  taskId: string | null
  turnId: string | null
  generationSeq: number
  startedAt: number | null
  firstByteAt: number | null
  ttftMs: number | null
  thinkingStartedAt: number | null
  thinkingElapsedMs: number
  thoughtBuffer: string
  contentBuffer: string
  activeTools: Record<string, ActiveToolCall>
  errorMessage: string | null
  tokenLimitReached: boolean
  resumable: boolean
}

export type GeneratingGateEvent =
  | { type: 'send_start'; taskId: string | null; turnId: string; now: number }
  | { type: 'first_thought_delta'; turnId?: string; delta: string; now: number }
  | { type: 'thought_delta'; turnId?: string; delta: string; now: number }
  | { type: 'first_content_delta'; turnId?: string; delta: string; now: number }
  | { type: 'content_delta'; turnId?: string; delta: string; now: number }
  | {
      type: 'tool_start'
      turnId?: string
      key: string
      connectorId: string
      toolName: string
      now: number
    }
  | {
      type: 'tool_finish'
      turnId?: string
      key: string
      connectorId: string
      toolName: string
      status: string
      now: number
    }
  | { type: 'approval_required'; turnId?: string; now: number }
  | { type: 'approval_resumed'; taskId: string; turnId: string; now: number }
  | { type: 'task_completed'; turnId?: string; now: number; clearBuffers?: boolean }
  | { type: 'task_aborted'; turnId?: string; now: number; reason?: string }
  | { type: 'task_error'; turnId?: string; now: number; message: string; resumable?: boolean }
  | { type: 'token_limit_reached'; turnId?: string; now: number; message?: string }
  | { type: 'turn_boundary_reset'; now: number }
  | {
      type: 'hydrate_from_snapshot'
      taskId: string
      status: string
      now: number
      activeTools?: Record<string, ActiveToolCall>
      errorMessage?: string | null
    }
  | { type: 'reset' }

export function createGeneratingGateState(): GeneratingGateState {
  return {
    phase: 'idle',
    taskId: null,
    turnId: null,
    generationSeq: 0,
    startedAt: null,
    firstByteAt: null,
    ttftMs: null,
    thinkingStartedAt: null,
    thinkingElapsedMs: 0,
    thoughtBuffer: '',
    contentBuffer: '',
    activeTools: {},
    errorMessage: null,
    tokenLimitReached: false,
    resumable: false,
  }
}

export function isGeneratingActive(phase: GeneratingPhase): boolean {
  return (
    phase === 'waiting_first_byte'
    || phase === 'thinking_stream'
    || phase === 'tool_calling'
    || phase === 'content_stream'
  )
}

export function canSubmitImmediate(phase: GeneratingPhase): boolean {
  return (
    phase === 'idle'
    || phase === 'completed'
    || phase === 'aborted'
    || phase === 'error'
  )
}

function isStaleTurn(state: GeneratingGateState, eventTurnId?: string): boolean {
  if (!eventTurnId || !state.turnId) return false
  return eventTurnId !== state.turnId
}

function finalizeThinking(state: GeneratingGateState, now: number): number {
  if (state.thinkingStartedAt == null) return state.thinkingElapsedMs
  return Math.max(state.thinkingElapsedMs, now - state.thinkingStartedAt)
}

function hasRunningTool(tools: Record<string, ActiveToolCall>): boolean {
  for (const key of Object.keys(tools)) {
    if (tools[key]?.status === 'RUNNING') return true
  }
  return false
}

export function reduceGeneratingGate(
  state: GeneratingGateState,
  event: GeneratingGateEvent,
): GeneratingGateState {
  switch (event.type) {
    case 'reset':
      return {
        ...createGeneratingGateState(),
        generationSeq: state.generationSeq + 1,
      }

    case 'send_start':
      return {
        phase: 'waiting_first_byte',
        taskId: event.taskId,
        turnId: event.turnId,
        generationSeq: state.generationSeq + 1,
        startedAt: event.now,
        firstByteAt: null,
        ttftMs: null,
        thinkingStartedAt: null,
        thinkingElapsedMs: 0,
        thoughtBuffer: '',
        contentBuffer: '',
        activeTools: {},
        errorMessage: null,
        tokenLimitReached: false,
        resumable: false,
      }

    case 'first_thought_delta':
    case 'thought_delta': {
      if (isStaleTurn(state, event.turnId)) return state
      if (state.phase === 'aborted' || state.phase === 'completed') return state
      const firstByteAt = state.firstByteAt ?? event.now
      const startedAt = state.startedAt ?? event.now
      const thinkingStartedAt = state.thinkingStartedAt ?? event.now
      return {
        ...state,
        phase: 'thinking_stream',
        startedAt,
        firstByteAt,
        ttftMs: state.ttftMs ?? Math.max(0, firstByteAt - startedAt),
        thinkingStartedAt,
        thinkingElapsedMs: Math.max(state.thinkingElapsedMs, event.now - thinkingStartedAt),
        thoughtBuffer: state.thoughtBuffer + event.delta,
        errorMessage: null,
      }
    }

    case 'first_content_delta':
    case 'content_delta': {
      if (isStaleTurn(state, event.turnId)) return state
      if (state.phase === 'aborted' || state.phase === 'completed') return state
      const firstByteAt = state.firstByteAt ?? event.now
      const startedAt = state.startedAt ?? event.now
      return {
        ...state,
        phase: 'content_stream',
        startedAt,
        firstByteAt,
        ttftMs: state.ttftMs ?? Math.max(0, firstByteAt - startedAt),
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
        contentBuffer: state.contentBuffer + event.delta,
        errorMessage: null,
      }
    }

    case 'tool_start': {
      if (isStaleTurn(state, event.turnId)) return state
      if (state.phase === 'aborted' || state.phase === 'completed') return state
      const nextTools: Record<string, ActiveToolCall> = {
        ...state.activeTools,
        [event.key]: {
          key: event.key,
          connectorId: event.connectorId,
          toolName: event.toolName,
          status: 'RUNNING',
          startedAt: event.now,
        },
      }
      return {
        ...state,
        phase: 'tool_calling',
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
        activeTools: nextTools,
      }
    }

    case 'tool_finish': {
      if (isStaleTurn(state, event.turnId)) return state
      const prev = state.activeTools[event.key]
      const nextTools: Record<string, ActiveToolCall> = {
        ...state.activeTools,
        [event.key]: {
          key: event.key,
          connectorId: event.connectorId || prev?.connectorId || '',
          toolName: event.toolName || prev?.toolName || '',
          status: event.status || 'DONE',
          startedAt: prev?.startedAt ?? event.now,
          finishedAt: event.now,
        },
      }
      const nextPhase: GeneratingPhase =
        state.phase === 'waiting_approval' || state.phase === 'aborted' || state.phase === 'completed'
          ? state.phase
          : hasRunningTool(nextTools)
            ? 'tool_calling'
            : state.contentBuffer
              ? 'content_stream'
              : 'waiting_first_byte'
      return {
        ...state,
        phase: nextPhase,
        activeTools: nextTools,
      }
    }

    case 'approval_required': {
      if (isStaleTurn(state, event.turnId)) return state
      return {
        ...state,
        phase: 'waiting_approval',
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
      }
    }

    case 'approval_resumed':
      return {
        ...state,
        phase: 'waiting_first_byte',
        taskId: event.taskId,
        turnId: event.turnId,
        generationSeq: state.generationSeq + 1,
        startedAt: event.now,
        firstByteAt: null,
        ttftMs: null,
        thinkingStartedAt: null,
        errorMessage: null,
        resumable: false,
      }

    case 'task_completed': {
      if (isStaleTurn(state, event.turnId)) return state
      return {
        ...state,
        phase: 'completed',
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
        thoughtBuffer: event.clearBuffers ? '' : state.thoughtBuffer,
        contentBuffer: event.clearBuffers ? '' : state.contentBuffer,
        activeTools: event.clearBuffers ? {} : state.activeTools,
        errorMessage: null,
        resumable: false,
      }
    }

    case 'task_aborted': {
      if (isStaleTurn(state, event.turnId)) return state
      // Preserve partial thoughtBuffer / contentBuffer so user sees truncated output
      return {
        ...state,
        phase: 'aborted',
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
        errorMessage: event.reason ?? null,
        resumable: true,
      }
    }

    case 'task_error': {
      if (isStaleTurn(state, event.turnId)) return state
      return {
        ...state,
        phase: 'error',
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
        errorMessage: event.message,
        resumable: event.resumable ?? true,
      }
    }

    case 'token_limit_reached': {
      if (isStaleTurn(state, event.turnId)) return state
      return {
        ...state,
        phase: 'completed',
        thinkingElapsedMs: finalizeThinking(state, event.now),
        thinkingStartedAt: null,
        tokenLimitReached: true,
        errorMessage: event.message ?? '已达到上下文 Token 上限',
        resumable: true,
      }
    }

    case 'turn_boundary_reset':
      return {
        ...state,
        phase: 'waiting_first_byte',
        startedAt: event.now,
        firstByteAt: null,
        ttftMs: null,
        thinkingStartedAt: null,
        thinkingElapsedMs: 0,
        thoughtBuffer: '',
        contentBuffer: '',
        activeTools: {},
        errorMessage: null,
        tokenLimitReached: false,
        resumable: false,
      }

    case 'hydrate_from_snapshot': {
      const st = (event.status || '').toUpperCase()
      const nextTools = event.activeTools ? { ...event.activeTools } : {}
      if (st === 'WAITING_APPROVAL') {
        return {
          ...state,
          phase: 'waiting_approval',
          taskId: event.taskId,
          activeTools: nextTools,
          errorMessage: null,
          resumable: false,
        }
      }
      if (st === 'PLANNING' || st === 'RUNNING' || st === 'VERIFYING') {
        return {
          ...state,
          phase: hasRunningTool(nextTools) ? 'tool_calling' : 'waiting_first_byte',
          taskId: event.taskId,
          turnId: state.turnId ?? `hydrated-${event.taskId}`,
          startedAt: state.startedAt ?? event.now,
          activeTools: nextTools,
          errorMessage: null,
          resumable: false,
        }
      }
      if (st === 'CANCELLED') {
        return {
          ...state,
          phase: 'aborted',
          taskId: event.taskId,
          thinkingStartedAt: null,
          errorMessage: event.errorMessage ?? null,
          resumable: true,
        }
      }
      if (st === 'FAILED' || st === 'ROLLED_BACK') {
        return {
          ...state,
          phase: 'error',
          taskId: event.taskId,
          thinkingStartedAt: null,
          errorMessage: event.errorMessage ?? null,
          resumable: true,
        }
      }
      if (st === 'SUCCEEDED') {
        return {
          ...state,
          phase: 'completed',
          taskId: event.taskId,
          thinkingStartedAt: null,
          errorMessage: null,
          resumable: false,
        }
      }
      return {
        ...state,
        phase: 'idle',
        taskId: event.taskId,
        thinkingStartedAt: null,
      }
    }
  }
}
