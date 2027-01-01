import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  canSubmitImmediate,
  createGeneratingGateState,
  isGeneratingActive,
  reduceGeneratingGate,
} from '../generatingGate.ts'

describe('generatingGate', () => {
  it('tracks full send -> thinking -> tool -> content -> completed lifecycle and TTFT', () => {
    let s = createGeneratingGateState()
    assert.equal(s.phase, 'idle')
    assert.equal(canSubmitImmediate(s.phase), true)

    s = reduceGeneratingGate(s, { type: 'send_start', taskId: 't1', turnId: 'u1', now: 1000 })
    assert.equal(s.phase, 'waiting_first_byte')
    assert.equal(isGeneratingActive(s.phase), true)
    assert.equal(canSubmitImmediate(s.phase), false)

    s = reduceGeneratingGate(s, { type: 'first_thought_delta', turnId: 'u1', delta: '思考', now: 1250 })
    assert.equal(s.phase, 'thinking_stream')
    assert.equal(s.ttftMs, 250)
    assert.equal(s.thoughtBuffer, '思考')

    s = reduceGeneratingGate(s, { type: 'thought_delta', turnId: 'u1', delta: '中', now: 1400 })
    assert.equal(s.thinkingElapsedMs, 150)

    s = reduceGeneratingGate(s, {
      type: 'tool_start',
      turnId: 'u1',
      key: 'c1',
      connectorId: 'git',
      toolName: 'git_diff',
      now: 1500,
    })
    assert.equal(s.phase, 'tool_calling')
    assert.equal(s.activeTools.c1?.status, 'RUNNING')
    assert.equal(s.thinkingElapsedMs, 250)

    s = reduceGeneratingGate(s, {
      type: 'tool_finish',
      turnId: 'u1',
      key: 'c1',
      connectorId: 'git',
      toolName: 'git_diff',
      status: 'DONE',
      now: 1800,
    })
    assert.equal(s.phase, 'waiting_first_byte')

    s = reduceGeneratingGate(s, { type: 'first_content_delta', turnId: 'u1', delta: '你好', now: 1900 })
    assert.equal(s.phase, 'content_stream')
    assert.equal(s.contentBuffer, '你好')
    assert.equal(s.ttftMs, 250)

    s = reduceGeneratingGate(s, { type: 'task_completed', turnId: 'u1', now: 2100, clearBuffers: true })
    assert.equal(s.phase, 'completed')
    assert.equal(s.contentBuffer, '')
    assert.equal(isGeneratingActive(s.phase), false)
    assert.equal(canSubmitImmediate(s.phase), true)
  })

  it('ignores stale turn events to prevent race overwrites', () => {
    let s = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'send_start',
      taskId: 't1',
      turnId: 'turn-2',
      now: 100,
    })
    s = reduceGeneratingGate(s, {
      type: 'content_delta',
      turnId: 'turn-1',
      delta: 'STALE',
      now: 120,
    })
    assert.equal(s.contentBuffer, '')
    assert.equal(s.phase, 'waiting_first_byte')
  })

  it('handles approval pause and resume correctly', () => {
    let s = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'send_start',
      taskId: 't1',
      turnId: 'u1',
      now: 100,
    })
    s = reduceGeneratingGate(s, { type: 'approval_required', turnId: 'u1', now: 200 })
    assert.equal(s.phase, 'waiting_approval')
    assert.equal(canSubmitImmediate(s.phase), false)

    s = reduceGeneratingGate(s, { type: 'approval_resumed', taskId: 't1', turnId: 'u2', now: 500 })
    assert.equal(s.phase, 'waiting_first_byte')
    assert.equal(s.turnId, 'u2')
    assert.equal(isGeneratingActive(s.phase), true)
  })

  it('preserves partial output on abort and marks resumable on token limit', () => {
    let s = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'send_start',
      taskId: 't1',
      turnId: 'u1',
      now: 100,
    })
    s = reduceGeneratingGate(s, { type: 'content_delta', turnId: 'u1', delta: '半段内容', now: 200 })
    s = reduceGeneratingGate(s, { type: 'task_aborted', turnId: 'u1', now: 300, reason: '用户停止' })
    assert.equal(s.phase, 'aborted')
    assert.equal(s.contentBuffer, '半段内容')
    assert.equal(s.resumable, true)

    s = reduceGeneratingGate(s, { type: 'content_delta', turnId: 'u1', delta: '晚到', now: 400 })
    assert.equal(s.contentBuffer, '半段内容')

    let t = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'send_start',
      taskId: 't2',
      turnId: 'u2',
      now: 100,
    })
    t = reduceGeneratingGate(t, { type: 'token_limit_reached', turnId: 'u2', now: 500 })
    assert.equal(t.tokenLimitReached, true)
    assert.equal(t.resumable, true)
  })

  it('hydrates active and waiting states after page refresh', () => {
    const running = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'hydrate_from_snapshot',
      taskId: 't-run',
      status: 'RUNNING',
      now: 1000,
      activeTools: {
        k1: { key: 'k1', connectorId: 'c', toolName: 'search', status: 'RUNNING', startedAt: 900 },
      },
    })
    assert.equal(running.phase, 'tool_calling')
    assert.equal(running.taskId, 't-run')

    const waiting = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'hydrate_from_snapshot',
      taskId: 't-wait',
      status: 'WAITING_APPROVAL',
      now: 1000,
    })
    assert.equal(waiting.phase, 'waiting_approval')
  })

  it('clears prior-turn replayed buffers on turn_boundary_reset while preserving task/turn identity', () => {
    let s = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'send_start',
      taskId: 't-multi',
      turnId: 'turn-2',
      now: 100,
    })
    s = reduceGeneratingGate(s, { type: 'thought_delta', turnId: 'turn-2', delta: '旧思考', now: 120 })
    s = reduceGeneratingGate(s, { type: 'content_delta', turnId: 'turn-2', delta: '上一轮回复', now: 140 })
    s = reduceGeneratingGate(s, {
      type: 'tool_start',
      turnId: 'turn-2',
      key: 'old-tool',
      connectorId: 'ops',
      toolName: 'status',
      now: 150,
    })

    s = reduceGeneratingGate(s, { type: 'turn_boundary_reset', now: 200 })
    assert.equal(s.phase, 'waiting_first_byte')
    assert.equal(s.taskId, 't-multi')
    assert.equal(s.turnId, 'turn-2')
    assert.equal(s.thoughtBuffer, '')
    assert.equal(s.contentBuffer, '')
    assert.deepEqual(s.activeTools, {})
    assert.equal(s.ttftMs, null)
  })
})
