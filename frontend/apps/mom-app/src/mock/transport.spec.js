import { describe, expect, it } from 'vitest'
import { createMockTransport } from './transport'
import { createSeed } from './data'

function transport() {
  return createMockTransport(createSeed(), { delay: 0 })
}

describe('制造域 mock 传输层', () => {
  it('BOM 清单返回摘要，详情包含多级结构、替代料与版本', async () => {
    const api = transport()
    const page = await api.handle('/api/mom/boms?page=1&size=100', { method: 'GET' })
    expect(page.total).toBe(8)
    expect(page.summary.released).toBe(5)
    expect(page.summary.substituteCount).toBeGreaterThanOrEqual(3)

    const bom = await api.handle('/api/mom/boms/bom_1001', { method: 'GET' })
    expect(bom.lineCount).toBe(14)
    expect(bom.levelCount).toBe(2)
    expect(bom.substituteCount).toBe(3)
    expect(bom.versions).toHaveLength(4)
    expect(bom.route.operationCount).toBe(5)
    expect(bom.lines[0].children[0].materialCode).toBe('IC-MCU-32F')
  })

  it('草稿 BOM 可发布并写入版本生效信息', async () => {
    const api = transport()
    const released = await api.handle('/api/mom/boms/bom_1003/release', {
      method: 'POST',
      body: { effectDate: '2026-12-25' },
      actor: '赵工'
    })
    expect(released.status).toBe('RELEASED')
    expect(released.versions[0].status).toBe('RELEASED')
    expect(released.versions[0].releasedBy).toBe('赵工')

    await expect(api.handle('/api/mom/boms/bom_1003/release', { method: 'POST' }))
      .rejects.toThrow('仅草稿 BOM 可发布')
  })

  it('工艺路线可按工序更新参数与工时', async () => {
    const api = transport()
    const route = await api.handle('/api/mom/boms/bom_1001/routing', { method: 'GET' })
    const operation = route.operations[0]
    const updated = await api.handle(`/api/mom/boms/bom_1001/routing/operations/${operation.id}`, {
      method: 'PUT',
      body: {
        setupMinutes: 50,
        runMinutes: 3.6,
        queueMinutes: 12,
        parameters: [{ name: '回流温度', value: '250 ℃' }]
      }
    })
    expect(updated.operations[0].setupMinutes).toBe(50)
    expect(updated.operations[0].parameters[0].value).toBe('250 ℃')
  })

  it('ECN 从发起到审批形成闭环，且仅待审批可审批', async () => {
    const api = transport()
    const created = await api.handle('/api/mom/ecns', {
      method: 'POST',
      body: {
        bomId: 'bom_1001',
        type: 'BOM',
        title: '主控芯片国产替代批量导入',
        reason: '双源认证完成，导入二供并调整损耗率',
        effectDate: '2026-12-30',
        impactLines: 2
      },
      actor: '沈砚'
    })
    expect(created.status).toBe('PENDING')
    expect(created.ecnNo).toMatch(/^ECN-2026-\d{4}$/)

    const approved = await api.handle(`/api/mom/ecns/${created.id}/approve`, {
      method: 'POST',
      body: { comment: '验证通过，同意导入' },
      actor: '赵工'
    })
    expect(approved.status).toBe('APPROVED')
    expect(approved.approver).toBe('赵工')
    expect(approved.comment).toContain('同意导入')

    await expect(api.handle(`/api/mom/ecns/${created.id}/reject`, { method: 'POST' }))
      .rejects.toThrow('仅待审批 ECN 可执行审批')
  })

  it('MPS 支持新建、编辑与确认，已关闭计划不可编辑', async () => {
    const api = transport()
    const created = await api.handle('/api/mom/mps', {
      method: 'POST',
      body: {
        materialCode: 'FG-FLM-200',
        materialName: '智能计量终端 FLM-200',
        unit: '台',
        period: '2027-02',
        demandDate: '2027-02-10',
        quantity: 300,
        priority: 'HIGH',
        remark: '联调计划'
      },
      actor: '林清'
    })
    expect(created.status).toBe('DRAFT')
    expect(created.planner).toBe('林清')

    const updated = await api.handle(`/api/mom/mps/${created.id}`, {
      method: 'PUT',
      body: { quantity: 360 }
    })
    expect(updated.quantity).toBe(360)

    const confirmed = await api.handle(`/api/mom/mps/${created.id}/confirm`, { method: 'POST' })
    expect(confirmed.status).toBe('CONFIRMED')

    await expect(api.handle('/api/mom/mps/mps_4008', { method: 'PUT', body: { quantity: 1 } }))
      .rejects.toThrow('已关闭计划不可编辑')
  })

  it('MRP 运算按库存与批量策略生成净需求与计划订单', async () => {
    const api = transport()
    const latest = await api.handle('/api/mom/mrp/runs/latest', { method: 'GET' })
    expect(latest.summary.materialCount).toBe(10)
    expect(latest.results.some(item => item.netRequirement > 0)).toBe(true)

    const run = await api.handle('/api/mom/mrp/runs', {
      method: 'POST',
      body: {
        demandDate: '2026-12-22',
        horizonDays: 30,
        lotPolicy: 'FIXED',
        includeInventory: false,
        safetyStockMode: 'MATERIAL'
      }
    })
    expect(run.runNo).toMatch(/^MRP-\d{8}-\d{2}$/)
    expect(run.results.every(item => item.onHand === 0)).toBe(true)
    expect(run.results.filter(item => item.plannedOrderQty > 0)
      .every(item => item.plannedOrderQty % 500 === 0)).toBe(true)
    expect(run.summary.shortageItems).toBeGreaterThan(0)
  })

  it('APS 重新排程将周末任务顺延至工作日并升级版本', async () => {
    const api = transport()
    const before = await api.handle('/api/mom/aps/schedule', { method: 'GET' })
    const weekendTaskBefore = before.rows
      .flatMap(row => row.tasks)
      .find(task => ['2026-12-20', '2026-12-26', '2026-12-27'].includes(task.start))
    expect(weekendTaskBefore).toBeTruthy()

    const after = await api.handle('/api/mom/aps/reschedule', { method: 'POST' })
    const weekendTaskAfter = after.rows
      .flatMap(row => row.tasks)
      .find(task => task.orderNo === weekendTaskBefore.orderNo)
    expect(weekendTaskAfter.start).not.toBe(weekendTaskBefore.start)
    expect(after.version.endsWith('B')).toBe(true)
  })

  it('工单仅计划状态可下达，下达后进入已下达', async () => {
    const api = transport()
    const released = await api.handle('/api/mom/work-orders/wo_6003/release', {
      method: 'POST',
      actor: '林清'
    })
    expect(released.status).toBe('RELEASED')
    expect(released.releasedBy).toBe('林清')

    await expect(api.handle('/api/mom/work-orders/wo_6001/release', { method: 'POST' }))
      .rejects.toThrow('仅计划状态工单可下达')
  })

  it('产能负荷返回周负荷、利用率与超载摘要', async () => {
    const api = transport()
    const capacity = await api.handle('/api/mom/capacity/load', { method: 'GET' })
    expect(capacity.weeks).toHaveLength(6)
    expect(capacity.rows).toHaveLength(6)
    expect(capacity.summary.overloadCount).toBeGreaterThan(0)
    expect(capacity.summary.bottleneck).toBeTruthy()
  })
})

describe('车间执行 mock 传输层', () => {
  it('待派工任务派工后才能报工，报工回写在制进度', async () => {
    const api = transport()
    const pending = await api.handle('/api/mom/execution/dispatches?status=PENDING', { method: 'GET' })
    expect(pending.items.length).toBeGreaterThan(0)

    await expect(api.handle('/api/mom/execution/reports', {
      method: 'POST',
      body: { dispatchId: 'disp_7002', goodQty: 10, defectQty: 0, workHours: 2 }
    })).rejects.toThrow('请先完成派工再报工')

    const dispatched = await api.handle('/api/mom/execution/dispatches/disp_7002/dispatch', {
      method: 'POST',
      body: { team: 'B-01', operator: '李芸', shift: 'B' },
      actor: '车间主管'
    })
    expect(dispatched.status).toBe('DISPATCHED')
    expect(dispatched.operator).toBe('李芸')

    const report = await api.handle('/api/mom/execution/reports', {
      method: 'POST',
      body: { dispatchId: 'disp_7002', goodQty: 320, defectQty: 4, workHours: 8, defectReason: 'SOLDER' },
      actor: '李芸'
    })
    expect(report.reportNo).toContain('RPT-')
    expect(report.goodQty).toBe(320)

    const tasks = await api.handle('/api/mom/execution/dispatches?keyword=WO-2026-1183', { method: 'GET' })
    expect(tasks.items[0].status).toBe('IN_PROGRESS')
    expect(tasks.items[0].reportedGood).toBe(320)

    const wip = await api.handle('/api/mom/execution/wip?keyword=WO-2026-1183', { method: 'GET' })
    expect(wip.items[0].progress).toBeGreaterThan(0)
    expect(wip.items[0].status).toBe('IN_PROGRESS')
  })

  it('安灯异常可上报、响应与关闭，并统计响应时长', async () => {
    const api = transport()
    const created = await api.handle('/api/mom/execution/andons', {
      method: 'POST',
      body: {
        type: 'MATERIAL',
        level: 'HIGH',
        workCenterCode: 'WC-SMT-01',
        workCenterName: 'SMT 贴片一线',
        orderNo: 'WO-2026-1182',
        description: '主控 MCU 来料短缺，预计两小时到料'
      },
      actor: '王海'
    })
    expect(created.status).toBe('OPEN')
    expect(created.andonNo).toContain('ANDON-')

    const acked = await api.handle(`/api/mom/execution/andons/${created.id}/ack`, {
      method: 'POST',
      actor: '李芸'
    })
    expect(acked.status).toBe('ACK')
    expect(acked.responseMinutes).toBeGreaterThanOrEqual(0)

    const closed = await api.handle(`/api/mom/execution/andons/${created.id}/resolve`, {
      method: 'POST',
      body: { resolution: '紧急调拨 800 PCS 已到线，恢复生产' },
      actor: '李芸'
    })
    expect(closed.status).toBe('CLOSED')
    expect(closed.resolution).toContain('恢复生产')

    const list = await api.handle('/api/mom/execution/andons', { method: 'GET' })
    expect(list.summary.closed).toBeGreaterThan(0)
  })

  it('生产看板聚合计划、良品、工作中心与安灯摘要', async () => {
    const api = transport()
    const board = await api.handle('/api/mom/execution/dashboard', { method: 'GET' })
    expect(board.summary.planQty).toBeGreaterThan(0)
    expect(board.summary.yieldRate).toBeGreaterThan(0.9)
    expect(board.hourly).toHaveLength(12)
    expect(board.workCenters.length).toBeGreaterThan(2)
    expect(board.defects.length).toBeGreaterThan(0)
    expect(board.andons.every(item => item.status !== 'CLOSED')).toBe(true)
  })
})

describe('质量管理 mock 传输层', () => {
  it('检验单仅待判定可判定，判定写入合格数与判定时间', async () => {
    const api = transport()
    const pending = await api.handle('/api/mom/quality/inspections?status=PENDING', { method: 'GET' })
    expect(pending.items.length).toBeGreaterThan(0)

    const judged = await api.handle('/api/mom/quality/inspections/insp_9001/judge', {
      method: 'POST',
      body: { decision: 'PASS', rejectQty: 0, comment: '抽样全部合格' },
      actor: '陈嘉禾'
    })
    expect(judged.status).toBe('PASS')
    expect(judged.acceptQty).toBe(judged.sampleSize)
    expect(judged.decidedAt).toBeTruthy()

    await expect(api.handle('/api/mom/quality/inspections/insp_9001/judge', {
      method: 'POST',
      body: { decision: 'FAIL' }
    })).rejects.toThrow('已完成判定')
  })

  it('NCR 可从检验单发起并推进 8D 阶段，D8 完成后关闭', async () => {
    const api = transport()
    const created = await api.handle('/api/mom/quality/ncrs', {
      method: 'POST',
      body: {
        inspectionId: 'insp_9003',
        title: '终端外观划伤与铭牌偏移',
        severity: 'CRITICAL',
        owner: '沈砚',
        containment: '批次暂停出货并全检'
      },
      actor: '孙倩'
    })
    expect(created.status).toBe('OPEN')
    expect(created.materialCode).toBe('FG-FLM-200')
    expect(created.eightD).toHaveLength(8)

    const advanced = await api.handle(`/api/mom/quality/ncrs/${created.id}/eightd`, {
      method: 'POST',
      body: { stage: 'D8', content: '完成标准化并纳入质量月会', owner: '沈砚', done: true }
    })
    expect(advanced.status).toBe('CLOSED')
    expect(advanced.closedAt).toBeTruthy()
  })

  it('批次追溯可按批次返回工序、物料、检验与出货链路', async () => {
    const api = transport()
    const trace = await api.handle('/api/mom/quality/trace?batchNo=FG-20261215-02', { method: 'GET' })
    expect(trace.materialCode).toBe('FG-FLM-200')
    expect(trace.operations).toHaveLength(5)
    expect(trace.materials.length).toBeGreaterThanOrEqual(3)
    expect(trace.inspections.some(item => item.type === 'OQC')).toBe(true)
    expect(trace.shipments).toHaveLength(1)

    const batches = await api.handle('/api/mom/quality/trace/batches', { method: 'GET' })
    expect(batches.items.length).toBe(3)
  })

  it('SPC 控制图返回规格线、控制线与越限点', async () => {
    const api = transport()
    const charts = await api.handle('/api/mom/quality/spc', { method: 'GET' })
    expect(charts.items.length).toBe(3)
    const torque = charts.items.find(item => item.key === 'torque')
    expect(torque.points).toHaveLength(20)
    expect(torque.points.filter(item => item.outOfControl).length).toBe(1)
    expect(torque.ucl).toBeGreaterThan(torque.cl)
  })
})

describe('设备与 TPM mock 传输层', () => {
  it('点检异常自动生成维修工单并顺延下次到期日', async () => {
    const api = transport()
    const before = await api.handle('/api/mom/equipment/repairs', { method: 'GET' })
    const plans = await api.handle('/api/mom/equipment/maintenance?keyword=PM-20261218-02', { method: 'GET' })
    const originalDue = plans.items[0].nextDue
    const executed = await api.handle('/api/mom/equipment/maintenance/mt_9502/execute', {
      method: 'POST',
      body: { result: 'NG', remark: '锡炉温控偏差 8℃', operator: '李芸' },
      actor: '李芸'
    })
    expect(executed.status).toBe('DONE')
    expect(executed.nextDue).not.toBe(originalDue)
    expect(executed.lastResult).toBe('NG')

    const after = await api.handle('/api/mom/equipment/repairs', { method: 'GET' })
    expect(after.total).toBe(before.total + 1)
    expect(after.items[0].faultType).toBe('点检异常')
  })

  it('备件领用扣减库存并拒绝超库存领用', async () => {
    const api = transport()
    const issued = await api.handle('/api/mom/equipment/spare-issues', {
      method: 'POST',
      body: {
        partNo: 'SP-NOZZLE-503',
        qty: 2,
        equipmentCode: 'EQ-SMT-01',
        repairNo: 'RO-20261218-02',
        applicant: '张工'
      }
    })
    expect(issued.partNo).toBe('SP-NOZZLE-503')
    const parts = await api.handle('/api/mom/equipment/spares', { method: 'GET' })
    expect(parts.items.find(item => item.partNo === 'SP-NOZZLE-503').stock).toBe(10)

    await expect(api.handle('/api/mom/equipment/spare-issues', {
      method: 'POST',
      body: { partNo: 'SP-ORING-30', qty: 99 }
    })).rejects.toThrow('库存不足')
  })

  it('维修工单可报修与完工，完工后设备恢复运行', async () => {
    const api = transport()
    const created = await api.handle('/api/mom/equipment/repairs', {
      method: 'POST',
      body: {
        equipmentCode: 'EQ-ASM-02',
        faultType: '供料异常',
        level: 'URGENT',
        description: '螺丝供料器连续卡料'
      },
      actor: '周敏'
    })
    expect(created.status).toBe('OPEN')

    const closed = await api.handle(`/api/mom/equipment/repairs/${created.id}/close`, {
      method: 'POST',
      body: { solution: '更换供料导轨并试机 200 次', downMinutes: 35 },
      actor: '张工'
    })
    expect(closed.status).toBe('DONE')
    expect(closed.downMinutes).toBe(35)

    const assets = await api.handle('/api/mom/equipment/assets?keyword=EQ-ASM-02', { method: 'GET' })
    expect(assets.items[0].status).toBe('RUNNING')
  })

  it('OEE 与停机记录返回损失结构', async () => {
    const api = transport()
    const oee = await api.handle('/api/mom/equipment/oee', { method: 'GET' })
    expect(oee.rows).toHaveLength(6)
    expect(oee.summary.oee).toBeGreaterThan(0.7)
    expect(oee.summary.worstEquipment).toBeTruthy()

    const downtime = await api.handle('/api/mom/equipment/downtime', { method: 'GET' })
    expect(downtime.items.length).toBeGreaterThan(0)
    expect(downtime.summary.byReason.FAULT).toBeGreaterThan(0)
  })
})
