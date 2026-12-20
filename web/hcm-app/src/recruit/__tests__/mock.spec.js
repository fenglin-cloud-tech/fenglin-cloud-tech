import { describe, expect, it } from 'vitest'
import { createRecruitMockTransport } from '../mock'

async function api(transport, path, options) {
  return transport.handle(path, options)
}

describe('招聘 mock 传输层', () => {
  it('支持新建招聘需求、候选人流转与 Offer 审批', async () => {
    const transport = createRecruitMockTransport(undefined, { delay: 0 })

    const created = await api(transport, '/api/hcm/recruit/requisitions', {
      method: 'POST',
      body: {
        title: '数据平台工程师',
        departmentId: 'd_rd_platform',
        departmentName: '平台研发部',
        headcount: 2,
        priority: 'HIGH'
      }
    })
    expect(created.title).toBe('数据平台工程师')
    expect(created.code).toMatch(/^RR-\d{4}-\d{3}$/)

    const moved = await api(transport, '/api/hcm/recruit/candidates/cand_2004/stage', {
      method: 'POST',
      body: { stage: 'SCREENING' }
    })
    expect(moved.stage).toBe('SCREENING')

    const approved = await api(transport, '/api/hcm/recruit/offers/off_4001/approve', {
      method: 'POST',
      body: { comment: '同意录用', approver: '周琳' }
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.trail.at(-1).action).toBe('审批通过')

    const candidate = await api(transport, '/api/hcm/recruit/candidates/cand_2003')
    expect(candidate.candidate.stage).toBe('ONBOARD')

    const converted = await api(transport, '/api/hcm/recruit/candidates/cand_2003/convert', {
      method: 'POST',
      body: { employeeId: 'emp_9001' }
    })
    expect(converted.status).toBe('HIRED')
    expect(converted.convertedEmployeeId).toBe('emp_9001')
  })

  it('驳回 Offer 必须填写原因', async () => {
    const transport = createRecruitMockTransport(undefined, { delay: 0 })
    await expect(api(transport, '/api/hcm/recruit/offers/off_4001/reject', {
      method: 'POST',
      body: {}
    })).rejects.toThrow('驳回时请填写原因')
  })
})
