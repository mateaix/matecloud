import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  computeReconnectDelayMs,
  createSseChunkParser,
  isTerminalTaskStatus,
  shouldAttachLiveStream,
} from '../sseFrameParser.ts'

describe('sseFrameParser', () => {
  it('reassembles split chunks, CRLF, multiline data and ignores heartbeats', () => {
    const parser = createSseChunkParser()
    const f1 = parser.push(': heartbeat\r\n\r\nid: 1\r\nevent: message.delta\r\ndata: {"seq":1,')
    assert.equal(f1.length, 0)

    const f2 = parser.push('"payload":{"delta":"hi"}}\r\n\r\nid: 2\nevent: custom\ndata: line1\ndata: line2\n\n')
    assert.equal(f2.length, 2)
    assert.equal(f2[0].event, 'message.delta')
    assert.equal(f2[0].seq, 1)
    assert.deepEqual(f2[0].data, { seq: 1, payload: { delta: 'hi' } })
    assert.equal(f2[1].event, 'custom')
    assert.equal(f2[1].rawData, 'line1\nline2')
    assert.equal(parser.getLastEventSeq(), 2)
  })

  it('tracks monotonic lastEventSeq and flushes trailing frame', () => {
    const parser = createSseChunkParser(5)
    parser.push('id: 3\nevent: ping\ndata: {}\n\n')
    assert.equal(parser.getLastEventSeq(), 5)

    parser.push('event: task.status\ndata: {"seq":9,"type":"task.status"}')
    const tail = parser.flush()
    assert.equal(tail.length, 1)
    assert.equal(tail[0].event, 'task.status')
    assert.equal(parser.getLastEventSeq(), 9)
  })

  it('computes capped exponential backoff and stream attach predicates', () => {
    assert.equal(computeReconnectDelayMs(0), 1000)
    assert.equal(computeReconnectDelayMs(1), 2000)
    assert.equal(computeReconnectDelayMs(2), 4000)
    assert.equal(computeReconnectDelayMs(6), 16000)

    assert.equal(shouldAttachLiveStream('RUNNING'), true)
    assert.equal(shouldAttachLiveStream('PLANNING'), true)
    assert.equal(shouldAttachLiveStream('VERIFYING'), true)
    assert.equal(shouldAttachLiveStream('WAITING_APPROVAL'), false)
    assert.equal(shouldAttachLiveStream('SUCCEEDED'), false)

    assert.equal(isTerminalTaskStatus('CANCELLED'), true)
    assert.equal(isTerminalTaskStatus('FAILED'), true)
    assert.equal(isTerminalTaskStatus('RUNNING'), false)
  })
})
