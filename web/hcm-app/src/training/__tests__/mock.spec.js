import { describe, expect, it } from 'vitest'
import { createTrainingMockTransport } from '../mock'

describe('培训 mock 传输层', () => {
  it('报名审批通过后占用班次名额并记录审批人', async () => {
    const transport = createTrainingMockTransport(undefined, { delay: 0 })

    const approved = await transport.handle('/api/hcm/training/enrollments/enr_7003/approve', {
      method: 'POST',
      body: { comment: '材料齐全，同意参训。' }
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approverName).toBe('周琳')

    const sessions = await transport.handle('/api/hcm/training/sessions?status=ALL')
    const session = sessions.items.find(item => item.id === 'ses_8001')
    expect(session.enrolled).toBe(37)
  })

  it('培训计划按草稿 → 审批中 → 已批准流转，驳回必须填写原因', async () => {
    const transport = createTrainingMockTransport(undefined, { delay: 0 })

    const submitted = await transport.handle('/api/hcm/training/plans/plan_2026_np/submit', {
      method: 'POST',
      body: {}
    })
    expect(submitted.status).toBe('PENDING')

    await expect(transport.handle('/api/hcm/training/plans/plan_2026_np/reject', {
      method: 'POST',
      body: { comment: '' }
    })).rejects.toThrow('请填写驳回原因')

    const approved = await transport.handle('/api/hcm/training/plans/plan_2026_np/approve', {
      method: 'POST',
      body: { comment: '预算合理，同意执行。' }
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approvalComment).toBe('预算合理，同意执行。')
  })

  it('证书续期后到期时间顺延一年并回到有效状态', async () => {
    const transport = createTrainingMockTransport(undefined, { delay: 0 })

    const before = await transport.handle('/api/hcm/training/certificates?status=ALL')
    const expired = before.items.find(item => item.id === 'cert_4003')
    expect(expired.status).toBe('EXPIRED')

    const renewed = await transport.handle('/api/hcm/training/certificates/cert_4003/renew', {
      method: 'POST',
      body: {}
    })
    expect(renewed.status).toBe('VALID')
    expect(renewed.expireAt > expired.expireAt).toBe(true)
  })

  it('新增试题同步更新题量，完成率与学时统计可查询', async () => {
    const transport = createTrainingMockTransport(undefined, { delay: 0 })

    const question = await transport.handle('/api/hcm/training/exams/exam_5003/questions', {
      method: 'POST',
      body: {
        type: 'SINGLE',
        stem: '入职 7 天内需要完成哪门必修课？',
        options: [
          { key: 'A', text: '新员工入职必修' },
          { key: 'B', text: '云原生安全开发规范' },
          { key: 'C', text: '领导力训练营' },
          { key: 'D', text: '数据合规与隐私保护' }
        ],
        answer: 'A',
        score: 5,
        analysis: '新员工入职 7 天内完成入职必修。'
      }
    })
    expect(question.id).toBeTruthy()

    const bank = await transport.handle('/api/hcm/training/exams/exam_5003/questions')
    expect(bank.total).toBe(1)

    const records = await transport.handle('/api/hcm/training/records')
    expect(records.items[0].completionRate).toBeGreaterThan(0)

    const compliance = await transport.handle('/api/hcm/training/compliance')
    expect(compliance.items[0].completionRate).toBeGreaterThan(0)
  })
})
