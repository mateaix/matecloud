import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  canStartLoadOlder,
  computePrependScrollTop,
  createLoadOlderGate,
  isGapAtBottom,
  reduceLoadOlderGate,
  shouldEnterFreeModeOnScrollUp,
} from '../scrollAnchor.ts'

describe('scrollAnchor', () => {
  it('avoids false free-mode entry on tiny jitter or viewport expansion', () => {
    assert.equal(
      shouldEnterFreeModeOnScrollUp({ upDelta: 0.8, atBottom: true, gapToBottom: 20 }),
      false,
    )
    assert.equal(
      shouldEnterFreeModeOnScrollUp({ upDelta: 4, atBottom: true, gapToBottom: 20 }),
      false,
    )
    // Layout clamp landing inside bottom band
    assert.equal(
      shouldEnterFreeModeOnScrollUp({ upDelta: 40, atBottom: true, gapToBottom: 6 }),
      false,
    )
    // Intentional upward scroll
    assert.equal(
      shouldEnterFreeModeOnScrollUp({ upDelta: 24, atBottom: true, gapToBottom: 120 }),
      true,
    )
    assert.equal(isGapAtBottom(80, 96), true)
    assert.equal(isGapAtBottom(180, 96), false)
  })

  it('guards loadOlderGate against duplicates and stale cross-session responses', () => {
    let gate = createLoadOlderGate('s1')
    assert.equal(canStartLoadOlder(gate), true)

    gate = reduceLoadOlderGate(gate, { type: 'request_start' })
    const s1Token = gate.requestToken
    assert.equal(gate.phase, 'loading')
    assert.equal(canStartLoadOlder(gate), false)

    // Switch session while request is in flight
    gate = reduceLoadOlderGate(gate, { type: 'session_change', sessionKey: 's2', hasMore: true })
    assert.equal(gate.phase, 'idle')
    assert.equal(gate.sessionKey, 's2')

    // Stale s1 completion is ignored
    gate = reduceLoadOlderGate(gate, { type: 'request_success', token: s1Token, hasMore: false })
    assert.equal(gate.phase, 'idle')
    assert.equal(gate.loadedPages, 0)

    // Exhaustion path
    gate = reduceLoadOlderGate(gate, { type: 'request_start' })
    gate = reduceLoadOlderGate(gate, { type: 'request_success', token: gate.requestToken, hasMore: false })
    assert.equal(gate.phase, 'exhausted')
    assert.equal(canStartLoadOlder(gate), false)
  })

  it('computes prepend scrollTop to eliminate jump', () => {
    assert.equal(computePrependScrollTop(1000, 30, 1450), 480)
    assert.equal(computePrependScrollTop(1000, 30, 980), 30)
  })
})
