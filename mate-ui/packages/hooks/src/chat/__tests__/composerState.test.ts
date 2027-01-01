import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  CHAT_QUEUE_MAX_ITEMS,
  dedupAttachment,
  dequeueHeadMessage,
  enqueueMessage,
  parseDraftRecord,
  queueKeyFor,
  reclaimQueuedMessage,
  reorderQueuedMessage,
  requeueFrontMessage,
  serializeDraftRecord,
  shouldFlushQueue,
  validateAttachmentFile,
} from '../composerState.ts'

describe('composerState', () => {
  it('enforces queue capacity, reorder, reclaim, head dequeue and approval pause', () => {
    assert.equal(queueKeyFor('classic', 't1'), 'classic:t1')
    let list: ReturnType<typeof enqueueMessage>['list'] = []

    assert.equal(enqueueMessage(list, { id: 'e', text: '   ', createdAt: 1 }).status, 'empty')

    for (let i = 0; i < CHAT_QUEUE_MAX_ITEMS; i++) {
      const res = enqueueMessage(list, { id: `q${i}`, text: `msg-${i}`, createdAt: i })
      assert.equal(res.status, 'ok')
      list = res.list
    }
    assert.equal(enqueueMessage(list, { id: 'overflow', text: 'x', createdAt: 99 }).status, 'full')

    const reordered = reorderQueuedMessage(list, 0, 2)
    assert.equal(reordered[2].id, 'q0')

    const reclaimed = reclaimQueuedMessage(reordered, 'q0')
    assert.equal(reclaimed.item?.text, 'msg-0')
    assert.equal(reclaimed.list.length, CHAT_QUEUE_MAX_ITEMS - 1)

    const popped = dequeueHeadMessage(reclaimed.list)
    assert.equal(popped.head?.id, 'q1')
    assert.equal(requeueFrontMessage(popped.list, popped.head!)[0].id, 'q1')

    assert.equal(shouldFlushQueue({ isBusy: true, hasPendingApproval: false, queueLength: 1 }), false)
    assert.equal(shouldFlushQueue({ isBusy: false, hasPendingApproval: true, queueLength: 1 }), false)
    assert.equal(shouldFlushQueue({ isBusy: false, hasPendingApproval: false, queueLength: 1 }), true)
  })

  it('validates attachment size/type and deduplicates by sha256Hex', () => {
    assert.equal(validateAttachmentFile({ name: 'notes.md', sizeBytes: 120 }).valid, true)
    assert.equal(validateAttachmentFile({ name: 'evil.exe', sizeBytes: 120 }).reason, 'unsupported_type')
    assert.equal(validateAttachmentFile({ name: 'huge.log', sizeBytes: 5 * 1024 * 1024 }).reason, 'too_large')

    const a1 = {
      id: '1',
      name: 'a.txt',
      sizeBytes: 10,
      mimeType: 'text/plain',
      sha256Hex: 'abc123',
      snippet: 'hello',
      uploadedAt: 1,
    }
    const first = dedupAttachment([], a1)
    assert.equal(first.duplicate, false)
    const second = dedupAttachment(first.list, { ...a1, id: '2', name: 'copy.txt' })
    assert.equal(second.duplicate, true)
    assert.equal(second.list.length, 1)
  })

  it('serializes and parses draft records safely', () => {
    const raw = serializeDraftRecord('你好 MateCloud', 100)
    assert.equal(parseDraftRecord(raw), '你好 MateCloud')
    assert.equal(parseDraftRecord('{bad-json'), '')
    assert.equal(parseDraftRecord(null), '')
  })
})
