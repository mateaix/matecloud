import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import { performance } from 'node:perf_hooks'
import { createGeneratingGateState, reduceGeneratingGate } from '../generatingGate.ts'
import { createSseChunkParser } from '../sseFrameParser.ts'
import { buildTrajectoryEntries, groupStepsIntoTurns, type RawChatStep } from '../turnModel.ts'

describe('chat performance benchmarks', () => {
  it('groups 200 turns (600+ steps) and builds trajectory in < 50ms', () => {
    const steps: RawChatStep[] = []
    for (let t = 0; t < 200; t++) {
      const base = t * 4
      steps.push(
        {
          id: `u-${t}`,
          stepNo: base + 1,
          kind: 'MESSAGE',
          contentSummary: `用户目标：第 ${t + 1} 轮架构评审问题`,
          status: 'DONE',
          latencyMs: 0,
          tokenCost: 18,
        },
        {
          id: `th-${t}`,
          stepNo: base + 2,
          kind: 'THOUGHT',
          contentSummary: `分析第 ${t + 1} 轮依赖关系与性能瓶颈`,
          status: 'DONE',
          latencyMs: 90,
          tokenCost: 30,
        },
        {
          id: `tl-${t}`,
          stepNo: base + 3,
          kind: 'TOOL_RESULT',
          toolName: t % 2 === 0 ? 'mcp:git::diff' : 'knowledge_rag',
          contentSummary: '命中结果摘要',
          artifactJson: '{}',
          status: 'DONE',
          latencyMs: 120,
          tokenCost: 45,
        },
        {
          id: `a-${t}`,
          stepNo: base + 4,
          kind: 'MESSAGE',
          speakerName: '架构专家',
          contentSummary: `第 ${t + 1} 轮结论：建议采用分层解耦方案。`,
          inputJson: '{"providerCode":"deepseek","model":"deepseek-chat","promptTokens":120,"completionTokens":60,"totalTokens":180,"live":true}',
          status: 'DONE',
          latencyMs: 420,
          tokenCost: 180,
        },
      )
    }

    const start = performance.now()
    const turns = groupStepsIntoTurns(steps, [], { taskStatus: 'SUCCEEDED' })
    const trajectory = buildTrajectoryEntries(steps)
    const elapsedMs = performance.now() - start

    assert.equal(turns.length, 200)
    assert.equal(trajectory.length, 800)
    assert.ok(elapsedMs < 50, `Expected < 50ms, got ${elapsedMs.toFixed(2)}ms`)
  })

  it('parses and reduces 5,000 high-frequency SSE delta frames with zero loss', () => {
    const parser = createSseChunkParser()
    let gate = reduceGeneratingGate(createGeneratingGateState(), {
      type: 'send_start',
      taskId: 'perf-task',
      turnId: 'perf-turn',
      now: 0,
    })

    const count = 5000
    const start = performance.now()
    let parsedCount = 0

    for (let i = 1; i <= count; i++) {
      const ev = i % 5 === 0 ? 'thought.delta' : 'message.delta'
      const raw = `id: ${i}\nevent: ${ev}\ndata: {"seq":${i},"payload":{"delta":"x"}}\n\n`
      const frames = parser.push(raw)
      for (const frame of frames) {
        parsedCount++
        const delta = (frame.data as { payload?: { delta?: string } })?.payload?.delta ?? ''
        gate = reduceGeneratingGate(gate, {
          type: frame.event === 'thought.delta' ? 'thought_delta' : 'content_delta',
          turnId: 'perf-turn',
          delta,
          now: i,
        })
      }
    }

    const elapsedMs = performance.now() - start
    assert.equal(parsedCount, count)
    assert.equal(parser.getLastEventSeq(), count)
    assert.equal(gate.thoughtBuffer.length, 1000)
    assert.equal(gate.contentBuffer.length, 4000)
    assert.ok(elapsedMs < 500, `Expected < 500ms, got ${elapsedMs.toFixed(2)}ms`)
  })
})
