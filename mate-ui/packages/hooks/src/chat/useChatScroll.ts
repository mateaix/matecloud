import { computed, nextTick, ref } from 'vue'
import {
  canStartLoadOlder,
  computePrependScrollTop,
  createLoadOlderGate,
  isGapAtBottom,
  reduceLoadOlderGate,
  shouldEnterFreeModeOnScrollUp,
  type LoadOlderGateState,
} from './scrollAnchor'

export interface UseChatScrollOptions {
  bottomThresholdPx?: number
  topLoadThresholdPx?: number
  showButtonThresholdPx?: number
}

export function useChatScroll(opts?: UseChatScrollOptions) {
  const bottomThreshold = opts?.bottomThresholdPx ?? 96
  const topLoadThreshold = opts?.topLoadThresholdPx ?? 64
  const showButtonThreshold = opts?.showButtonThresholdPx ?? 140

  const scrollElRef = ref<HTMLElement | null>(null)
  const isPinnedToBottom = ref(true)
  const hasUnreadBelow = ref(false)
  const showScrollBottom = ref(false)
  const olderGate = ref<LoadOlderGateState>(createLoadOlderGate())

  let prevScrollTop = 0

  const isLoadingOlder = computed(() => olderGate.value.phase === 'loading')
  const hasMoreOlder = computed(() => olderGate.value.phase !== 'exhausted')

  function measureGap(el: HTMLElement): number {
    return Math.max(0, el.scrollHeight - el.scrollTop - el.clientHeight)
  }

  function resetForSession(sessionKey: string | null, hasMore = false) {
    olderGate.value = reduceLoadOlderGate(olderGate.value, {
      type: 'session_change',
      sessionKey,
      hasMore,
    })
    isPinnedToBottom.value = true
    hasUnreadBelow.value = false
    showScrollBottom.value = false
    prevScrollTop = 0
  }

  function onScroll(onNearTop?: () => void) {
    const el = scrollElRef.value
    if (!el) return
    const currentTop = el.scrollTop
    const upDelta = prevScrollTop - currentTop
    const gap = measureGap(el)
    const atBottom = isGapAtBottom(gap, bottomThreshold)

    if (upDelta > 0) {
      if (shouldEnterFreeModeOnScrollUp({ upDelta, atBottom: isPinnedToBottom.value, gapToBottom: gap })) {
        isPinnedToBottom.value = false
      }
    } else if (atBottom) {
      isPinnedToBottom.value = true
      hasUnreadBelow.value = false
    }

    showScrollBottom.value = gap > showButtonThreshold
    prevScrollTop = currentTop

    if (onNearTop && currentTop <= topLoadThreshold && canStartLoadOlder(olderGate.value)) {
      onNearTop()
    }
  }

  async function scrollToBottom(force = false) {
    if (!force && !isPinnedToBottom.value) {
      hasUnreadBelow.value = true
      showScrollBottom.value = true
      return
    }
    await nextTick()
    const el = scrollElRef.value
    if (!el) return
    el.scrollTop = el.scrollHeight
    prevScrollTop = el.scrollTop
    isPinnedToBottom.value = true
    hasUnreadBelow.value = false
    showScrollBottom.value = false
  }

  async function preserveAnchorDuring(fn: () => Promise<void> | void) {
    const el = scrollElRef.value
    const prevHeight = el?.scrollHeight ?? 0
    const prevTop = el?.scrollTop ?? 0
    await fn()
    await nextTick()
    if (!el) return
    const nextTop = computePrependScrollTop(prevHeight, prevTop, el.scrollHeight)
    el.scrollTop = nextTop
    prevScrollTop = nextTop
  }

  async function triggerLoadOlder(fetcher: () => Promise<{ hasMore: boolean }>) {
    if (!canStartLoadOlder(olderGate.value)) return
    const next = reduceLoadOlderGate(olderGate.value, { type: 'request_start' })
    olderGate.value = next
    const token = next.requestToken
    try {
      let hasMore = false
      await preserveAnchorDuring(async () => {
        const res = await fetcher()
        hasMore = res.hasMore
      })
      olderGate.value = reduceLoadOlderGate(olderGate.value, {
        type: 'request_success',
        token,
        hasMore,
      })
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : '加载历史消息失败'
      olderGate.value = reduceLoadOlderGate(olderGate.value, {
        type: 'request_error',
        token,
        error: msg,
      })
    }
  }

  return {
    scrollElRef,
    isPinnedToBottom,
    hasUnreadBelow,
    showScrollBottom,
    olderGate,
    isLoadingOlder,
    hasMoreOlder,
    resetForSession,
    onScroll,
    scrollToBottom,
    preserveAnchorDuring,
    triggerLoadOlder,
  }
}
