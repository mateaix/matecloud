import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  buildTrajectoryEntries,
  classifyProcessKind,
  groupStepsIntoTurns,
  type RawApprovalItem,
  type RawChatStep,
} from '../turnModel.ts'

describe('turnModel', () => {
  it('classifies tool/mcp/rag/memory/skill/connector correctly', () => {
    assert.equal(classifyProcessKind('knowledge_rag'), 'rag')
    assert.equal(classifyProcessKind('memory_recall'), 'memory')
    assert.equal(classifyProcessKind('skill_inject'), 'skill')
    assert.equal(classifyProcessKind('connector_inject'), 'connector')
    assert.equal(classifyProcessKind('mcp:github::search'), 'mcp')
    assert.equal(classifyProcessKind('shell_exec'), 'tool')
  })

  it('groups flat steps and approvals into structured turns and trajectory entries', () => {
    const steps: RawChatStep[] = [
      { id: 's1', stepNo: 1, kind: 'MESSAGE', contentSummary: '用户目标：排查 502', status: 'DONE', latencyMs: 0, tokenCost: 10 },
      { id: 's2', stepNo: 2, kind: 'THOUGHT', contentSummary: '先查网关日志', status: 'DONE', latencyMs: 120, tokenCost: 20 },
      { id: 's3', stepNo: 3, kind: 'TOOL_RESULT', toolName: 'knowledge_rag', contentSummary: '命中 2 条', artifactJson: '[]', status: 'DONE', latencyMs: 80, tokenCost: 30 },
      { id: 's4', stepNo: 4, kind: 'TOOL_RESULT', toolName: 'mcp:k8s::logs', contentSummary: 'pod OOM', artifactJson: '{}', status: 'FAILED', latencyMs: 250, tokenCost: 50 },
      {
        id: 's5',
        stepNo: 5,
        kind: 'MESSAGE',
        speakerName: 'SRE 专家',
        contentSummary: '定位到内存溢出',
        inputJson: JSON.stringify({
          providerCode: 'deepseek',
          model: 'deepseek-chat',
          promptTokens: 100,
          completionTokens: 40,
          totalTokens: 140,
          live: false,
          fallbackReason: '主模型限流',
        }),
        status: 'DONE',
        latencyMs: 600,
        tokenCost: 140,
      },
    ]
    const approvals: RawApprovalItem[] = [
      {
        id: 'g1',
        stepId: 's4',
        toolName: 'k8s_restart',
        riskLevel: 'L2',
        title: '重启网关 Pod',
        status: 'PENDING',
      },
    ]

    const turns = groupStepsIntoTurns(steps, approvals, {
      primaryAgentId: 'a1',
      taskStatus: 'WAITING_APPROVAL',
    })
    assert.equal(turns.length, 1)
    const t = turns[0]
    assert.equal(t.thinkingSteps.length, 1)
    assert.equal(t.citationSteps.length, 1)
    assert.equal(t.processItems.length, 2)
    assert.equal(t.approvals.length, 1)
    assert.equal(t.status, 'waiting_approval')
    assert.equal(t.modelLabel, 'deepseek-chat')
    assert.equal(t.totalTokens, 140)
    assert.equal(t.isFallback, true)
    assert.equal(t.fallbackReason, '主模型限流')

    const traj = buildTrajectoryEntries(steps)
    assert.equal(traj.length, 5)
    assert.equal(traj[2].lane, 'context')
    assert.equal(traj[3].lane, 'tool')
    assert.equal(traj[3].isError, true)
    assert.equal(traj[3].hasArtifact, true)
  })
})
