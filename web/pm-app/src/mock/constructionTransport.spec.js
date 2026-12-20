import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function transport() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('项目域施工计量 mock 传输层', () => {
  it('WBS 形象进度提交审批并校验累计比例', async () => {
    const api = transport()
    const created = await api.handle('/api/pm/projects/prj_1001/wbs-progress', {
      method: 'POST',
      body: {
        wbsId: 'tsk_1001_9',
        period: '2027-01',
        reportedPercent: 0.2,
        description: '采购主流程联调'
      },
      actor: '林清'
    })
    expect(created.status).toBe('DRAFT')
    expect(created.cumulativePercent).toBeCloseTo(0.55, 4)
    expect(created.wbsCode).toBe('3.2')

    const submitted = await api.handle(`/api/pm/wbs-progress/${created.id}/submit`, {
      method: 'POST'
    })
    expect(submitted.status).toBe('SUBMITTED')
    const approved = await api.handle(`/api/pm/wbs-progress/${created.id}/approve`, {
      method: 'POST',
      body: { comment: '同意' },
      actor: '赵一诺'
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approver).toBe('赵一诺')

    await expect(api.handle('/api/pm/projects/prj_1001/wbs-progress', {
      method: 'POST',
      body: { wbsId: 'tsk_1001_9', period: '2027-02', reportedPercent: 0.9 }
    })).rejects.toThrow('累计完成比例超过 100%')
  })

  it('BOQ 新增与变更签证审批联动可计量量与产值', async () => {
    const api = transport()
    const item = await api.handle('/api/pm/projects/prj_1001/boq-items', {
      method: 'POST',
      body: {
        itemCode: 'BOQ-TEST-01',
        name: '现场培训与知识转移',
        unit: '项',
        quantity: 1,
        unitPrice: 90000,
        wbsId: 'tsk_1001_5'
      }
    })
    expect(item.amount).toBe(90000)
    const change = await api.handle('/api/pm/projects/prj_1001/change-orders', {
      method: 'POST',
      body: {
        changeType: 'VISA',
        title: '增加两场现场培训',
        boqItemId: item.id,
        quantityDelta: 1,
        amount: 20000,
        reason: '客户新增培训要求'
      }
    })
    expect(change.status).toBe('DRAFT')
    const before = await api.handle('/api/pm/projects/prj_1001/output-value', { method: 'GET' })
    await api.handle(`/api/pm/change-orders/${change.id}/submit`, { method: 'POST' })
    await api.handle(`/api/pm/change-orders/${change.id}/approve`, {
      method: 'POST',
      body: { comment: '同意' },
      actor: '赵一诺'
    })
    const after = await api.handle('/api/pm/projects/prj_1001/output-value', { method: 'GET' })
    expect(after.approvedChangeAmount).toBeCloseTo(before.approvedChangeAmount + 20000, 2)
    const refreshed = (await api.handle('/api/pm/projects/prj_1001/boq-items', { method: 'GET' }))
      .find(row => row.id === item.id)
    expect(refreshed.changeQuantity).toBe(1)
    expect(refreshed.remainingQuantity).toBe(2)
  })

  it('月度计量单审批后更新累计产值与清单计量量', async () => {
    const api = transport()
    const before = await api.handle('/api/pm/projects/prj_1003/output-value', { method: 'GET' })
    const sheet = await api.handle('/api/pm/measurement/sheets', {
      method: 'POST',
      body: {
        projectId: 'prj_1003',
        period: '2027-01',
        measurementDate: '2027-01-20',
        retentionRate: 0.05,
        lines: [
          { boqItemId: 'boq_1003_04', currentQuantity: 0.2 },
          { changeOrderId: 'co_1003_01', currentQuantity: 1 }
        ]
      }
    })
    expect(sheet.status).toBe('DRAFT')
    expect(sheet.boqAmount).toBe(48000)
    expect(sheet.changeAmount).toBe(35000)
    expect(sheet.payableAmount).toBeCloseTo((48000 + 35000) * 0.95, 2)

    await expect(api.handle('/api/pm/measurement/sheets', {
      method: 'POST',
      body: {
        projectId: 'prj_1003',
        period: '2027-01',
        retentionRate: 0.05,
        lines: [{ boqItemId: 'boq_1003_04', currentQuantity: 0.1 }]
      }
    })).rejects.toThrow('已存在计量单')

    await api.handle(`/api/pm/measurement/sheets/${sheet.id}/submit`, { method: 'POST' })
    await api.handle(`/api/pm/measurement/sheets/${sheet.id}/approve`, {
      method: 'POST',
      body: { comment: '计量准确' },
      actor: '赵一诺'
    })
    const after = await api.handle('/api/pm/projects/prj_1003/output-value', { method: 'GET' })
    expect(after.cumulativeMeasuredAmount)
      .toBeCloseTo(before.cumulativeMeasuredAmount + 83000, 2)
    const boq = (await api.handle('/api/pm/projects/prj_1003/boq-items', { method: 'GET' }))
      .find(row => row.id === 'boq_1003_04')
    expect(boq.measuredQuantity).toBeCloseTo(0.2, 4)
  })

  it('分包计量确认后可结算，结算不得超过已确认计量', async () => {
    const api = transport()
    const contract = await api.handle('/api/pm/projects/prj_1001/subcontracts', {
      method: 'POST',
      body: {
        name: '临时用工分包',
        supplierName: '苏州联创劳务有限公司',
        contractAmount: 100000,
        retentionRate: 0.05,
        signedOn: '2027-01-05'
      }
    })
    const measurement = await api.handle(`/api/pm/subcontracts/${contract.id}/measurements`, {
      method: 'POST',
      body: { period: '2027-01', quantity: 1, amount: 60000, measuredOn: '2027-01-20' }
    })
    expect(measurement.status).toBe('DRAFT')
    await api.handle(`/api/pm/subcontract-measurements/${measurement.id}/confirm`, {
      method: 'POST'
    })
    const settlement = await api.handle(`/api/pm/subcontracts/${contract.id}/settlements`, {
      method: 'POST',
      body: { period: '2027-01', amount: 50000, deductionAmount: 1000, retentionRate: 0.05 }
    })
    expect(settlement.payableAmount).toBeCloseTo(50000 - 1000 - 2500, 2)
    await api.handle(`/api/pm/settlements/${settlement.id}/confirm`, { method: 'POST' })

    await expect(api.handle(`/api/pm/subcontracts/${contract.id}/settlements`, {
      method: 'POST',
      body: { period: '2027-02', amount: 20000, deductionAmount: 0, retentionRate: 0.05 }
    })).rejects.toThrow('结算金额超过已确认计量金额')

    const refreshed = (await api.handle('/api/pm/projects/prj_1001/subcontracts', { method: 'GET' }))
      .find(row => row.id === contract.id)
    expect(refreshed.measuredAmount).toBe(60000)
    expect(refreshed.settledAmount).toBe(50000)
    expect(refreshed.remainingAmount).toBe(50000)
  })
})
