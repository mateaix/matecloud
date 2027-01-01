export interface ScrollUpCheckOptions {
  upDelta: number
  atBottom: boolean
  gapToBottom: number
  intentionalUpPx?: number
  atBottomBandPx?: number
}

export function shouldEnterFreeModeOnScrollUp(opts: ScrollUpCheckOptions): boolean {
  const intentionalUpPx = opts.intentionalUpPx ?? 8
  const atBottomBandPx = opts.atBottomBandPx ?? 12
  if (opts.upDelta <= 1) return false
  if (opts.gapToBottom <= atBottomBandPx) return false
  if (!opts.atBottom) return true
  return opts.upDelta >= intentionalUpPx
}

export function isGapAtBottom(gapToBottom: number, thresholdPx = 96): boolean {
  return gapToBottom <= thresholdPx
}

export function computePrependScrollTop(
  prevScrollHeight: number,
  prevScrollTop: number,
  nextScrollHeight: number,
): number {
  const delta = nextScrollHeight - prevScrollHeight
  if (delta <= 0) return prevScrollTop
  return prevScrollTop + delta
}

export type LoadOlderPhase = 'idle' | 'loading' | 'exhausted'

export interface LoadOlderGateState {
  phase: LoadOlderPhase
  sessionKey: string | null
  requestToken: number
  loadedPages: number
  lastError: string | null
}

export type LoadOlderGateEvent =
  | { type: 'session_change'; sessionKey: string | null; hasMore?: boolean }
  | { type: 'request_start' }
  | { type: 'request_success'; token: number; hasMore: boolean }
  | { type: 'request_error'; token: number; error: string }
  | { type: 'reset' }

export function createLoadOlderGate(sessionKey: string | null = null): LoadOlderGateState {
  return {
    phase: 'idle',
    sessionKey,
    requestToken: 0,
    loadedPages: 0,
    lastError: null,
  }
}

export function canStartLoadOlder(state: LoadOlderGateState): boolean {
  return state.phase === 'idle'
}

export function reduceLoadOlderGate(
  state: LoadOlderGateState,
  event: LoadOlderGateEvent,
): LoadOlderGateState {
  switch (event.type) {
    case 'reset':
      return createLoadOlderGate(state.sessionKey)

    case 'session_change':
      return {
        phase: event.hasMore === false ? 'exhausted' : 'idle',
        sessionKey: event.sessionKey,
        requestToken: state.requestToken + 1,
        loadedPages: 0,
        lastError: null,
      }

    case 'request_start':
      if (state.phase !== 'idle') return state
      return {
        ...state,
        phase: 'loading',
        requestToken: state.requestToken + 1,
        lastError: null,
      }

    case 'request_success':
      if (state.phase !== 'loading' || event.token !== state.requestToken) return state
      return {
        ...state,
        phase: event.hasMore ? 'idle' : 'exhausted',
        loadedPages: state.loadedPages + 1,
        lastError: null,
      }

    case 'request_error':
      if (state.phase !== 'loading' || event.token !== state.requestToken) return state
      return {
        ...state,
        phase: 'idle',
        lastError: event.error,
      }
  }
}
