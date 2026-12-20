import { describe, expect, it } from 'vitest'
import { createApi } from '../api'
import { createMockTransport } from '../mock/transport'
import { createSeed } from '../mock/data'

function build() {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  return { client: createApi({ mock: true, transport }), transport }
}

describe('真实模式契约对齐冒烟', () => {
  it('法务案件详情/阶段/结案/费用', async () => {
    const { client } = build()
    const cases = await client.legalCases()
    expect(cases.length).toBeGreaterThan(0)
    const detail = await client.legalCase(cases[0].id)
    expect(detail.id).toBe(cases[0].id)
    expect(detail.timeline.length).toBeGreaterThan(0)

    const evidence = cases.find(item => item.stage === 'EVIDENCE')
    const moved = await client.advanceLegalCase(evidence.id, {
      stage: 'FIRST_HEARING',
      comment: '完成证据交换'
    })
    expect(moved.stage).toBe('FIRST_HEARING')
    expect(moved.timeline[0].detail).toContain('证据交换')

    const enforcement = cases.find(item => item.stage === 'ENFORCEMENT') || moved
    const closed = await client.advanceLegalCase(enforcement.id, { stage: 'CLOSED', comment: '执行完毕' })
    expect(closed.stage).toBe('CLOSED')

    const fees = await client.legalFees()
    expect(fees.items.length).toBeGreaterThan(0)
    expect(fees.items[0].caseNo).toBeTruthy()

    const created = await client.createLegalFee({
      caseNo: fees.items[0].caseNo,
      type: 'COUNSEL',
      payee: '测试律所',
      amount: 1000
    })
    expect(created.feeNo).toBeTruthy()
    await expect(
      client.createLegalFee({ caseNo: 'LC-NOT-EXIST', payee: 'X', amount: 1 })
    ).rejects.toThrow('未找到案件编号')
  })

  it('审计控制点/计划/底稿/问题整改/举报调查', async () => {
    const { client } = build()
    const controls = await client.auditControls()
    expect(controls.length).toBeGreaterThan(0)
    expect(controls[0].process).toBeTruthy()

    const plans = await client.auditPlans()
    const approved = plans.find(item => item.status === 'APPROVED')
    const started = await client.advanceAuditPlan(approved.id, { status: 'IN_PROGRESS' })
    expect(started.status).toBe('IN_PROGRESS')

    const running = plans.find(item => item.status === 'IN_PROGRESS')
    const completed = await client.advanceAuditPlan(running.id, { status: 'COMPLETED' })
    expect(completed.status).toBe('COMPLETED')

    const plan = await client.auditPlan(running.id)
    expect(plan.projects.length).toBeGreaterThan(0)

    const papers = await client.workpapers()
    expect(papers.length).toBeGreaterThan(0)
    expect(papers[0].projectId).toBeTruthy()

    const issueList = await client.auditIssues()
    const issue = issueList.items[0]
    const rectified = await client.rectifyAuditIssue(issue.id, { rectification: '补充确认函' })
    expect(rectified.id).toBe(issue.id)

    const reports = await client.whistleCases()
    const received = reports.find(item => item.status === 'RECEIVED')
    if (received) {
      const investigating = await client.advanceWhistleCase(received.id, {
        status: 'INVESTIGATING',
        findings: '初步核实'
      })
      expect(investigating.status).toBe('INVESTIGATING')
    }
    const investigating = reports.find(item => item.status === 'INVESTIGATING')
    if (investigating) {
      const closed = await client.advanceWhistleCase(investigating.id, {
        status: 'CLOSED',
        findings: '调查结论'
      })
      expect(closed.status).toBe('CLOSED')
    }
  })
})
