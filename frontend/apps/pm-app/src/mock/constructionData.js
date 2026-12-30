// 施工进度计量演示数据：WBS 形象进度、BOQ 与变更签证、月度计量产值、分包计量结算
// 金额与比例口径与 backend/domains/pm/PmConstructionDtos 对齐；比例为 0-1，页面负责百分比展示

const CURRENT_PERIOD = '2026-12'
const PREVIOUS_PERIOD = '2026-11'

export function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

export function round4(value) {
  return Math.round((Number(value) || 0) * 10000) / 10000
}

export function wbsNodesOf(tasks, projectIds) {
  return tasks
    .filter(task => projectIds.includes(task.projectId))
    .map(task => ({
      id: task.id,
      projectId: task.projectId,
      parentId: task.parentId || '',
      code: task.wbs,
      name: task.name,
      level: String(task.wbs || '').split('.').length,
      status: task.status
    }))
}

function boq(seed) {
  return {
    id: seed.id,
    projectId: seed.projectId,
    wbsId: seed.wbsId,
    itemCode: seed.itemCode,
    name: seed.name,
    unit: seed.unit || '项',
    contractQuantity: Number(seed.contractQuantity || 1),
    unitPrice: Number(seed.unitPrice || 0),
    amount: round2(Number(seed.contractQuantity || 1) * Number(seed.unitPrice || 0)),
    changeQuantity: 0,
    measuredQuantity: 0,
    remainingQuantity: 0,
    measuredPercent: 0,
    status: 'ACTIVE',
    remark: seed.remark || '',
    createdAt: '2026-09-20T09:00:00',
    updatedAt: '2026-12-18T10:00:00'
  }
}

export function createConstructionSeed({ tasks }) {
  const projectIds = ['prj_1001', 'prj_1003', 'prj_1005']
  const wbsNodes = wbsNodesOf(tasks, projectIds)

  const boqItems = [
    boq({ id: 'boq_1001_01', projectId: 'prj_1001', wbsId: 'tsk_1001_2', itemCode: 'BOQ-01-01', name: '业务蓝图与需求规格', unitPrice: 180000 }),
    boq({ id: 'boq_1001_02', projectId: 'prj_1001', wbsId: 'tsk_1001_5', itemCode: 'BOQ-02-01', name: '平台基础环境与权限初始化', unitPrice: 260000 }),
    boq({ id: 'boq_1001_03', projectId: 'prj_1001', wbsId: 'tsk_1001_8', itemCode: 'BOQ-03-01', name: '费用与财务共享模块实施', unitPrice: 420000 }),
    boq({ id: 'boq_1001_04', projectId: 'prj_1001', wbsId: 'tsk_1001_9', itemCode: 'BOQ-03-02', name: '供应链采购与库存模块实施', unitPrice: 380000 }),
    boq({ id: 'boq_1001_05', projectId: 'prj_1001', wbsId: 'tsk_1001_12', itemCode: 'BOQ-04-01', name: '主数据清洗与迁移演练', unitPrice: 210000 }),
    boq({ id: 'boq_1001_06', projectId: 'prj_1001', wbsId: 'tsk_1001_14', itemCode: 'BOQ-05-01', name: 'UAT 测试与上线演练', unitPrice: 150000 }),

    boq({ id: 'boq_1003_01', projectId: 'prj_1003', wbsId: 'tsk_1003_1', itemCode: 'BOQ-01-01', name: '工作台 3.0 架构设计', unitPrice: 260000 }),
    boq({ id: 'boq_1003_02', projectId: 'prj_1003', wbsId: 'tsk_1003_2', itemCode: 'BOQ-02-01', name: '微前端运行时与 SDK 研发', unitPrice: 480000 }),
    boq({ id: 'boq_1003_03', projectId: 'prj_1003', wbsId: 'tsk_1003_3', itemCode: 'BOQ-03-01', name: '统一待办与消息中心', unitPrice: 320000 }),
    boq({ id: 'boq_1003_04', projectId: 'prj_1003', wbsId: 'tsk_1003_4', itemCode: 'BOQ-04-01', name: '跨域搜索服务', unitPrice: 240000 }),

    boq({ id: 'boq_1005_01', projectId: 'prj_1005', wbsId: 'tsk_1005_1', itemCode: 'BOQ-01-01', name: '数据标准与治理方案', unitPrice: 180000 }),
    boq({ id: 'boq_1005_02', projectId: 'prj_1005', wbsId: 'tsk_1005_2', itemCode: 'BOQ-02-01', name: '数据中台环境搭建', unitPrice: 300000 }),
    boq({ id: 'boq_1005_03', projectId: 'prj_1005', wbsId: 'tsk_1005_3', itemCode: 'BOQ-03-01', name: '三个院区数据接入', unitPrice: 420000 }),
    boq({ id: 'boq_1005_04', projectId: 'prj_1005', wbsId: 'tsk_1005_4', itemCode: 'BOQ-04-01', name: 'DRG 分析与经营看板', unitPrice: 360000 })
  ]

  const changeOrders = [
    changeOrder({ id: 'co_1001_01', projectId: 'prj_1001', changeNo: 'CO-2026-0101', changeType: 'CHANGE', title: '费用共享增加电子档案归档', boqItemId: 'boq_1001_03', quantityDelta: 0, amount: 48000, status: 'APPROVED', reason: '客户档案合规要求，新增归档与检索能力。', approver: '赵一诺', decidedAt: '2026-11-18T16:00:00' }),
    changeOrder({ id: 'co_1001_02', projectId: 'prj_1001', changeNo: 'CO-2026-0102', changeType: 'VISA', title: '供应链现场接口联调签证', boqItemId: 'boq_1001_04', quantityDelta: 0, amount: 26000, status: 'APPROVED', reason: '客户 ERP 接口版本升级导致额外联调工时。', approver: '赵一诺', decidedAt: '2026-12-02T14:30:00' }),
    changeOrder({ id: 'co_1001_03', projectId: 'prj_1001', changeNo: 'CO-2026-0103', changeType: 'VISA', title: '主数据迁移增加两轮演练', boqItemId: 'boq_1001_05', quantityDelta: 0, amount: 18000, status: 'SUBMITTED', reason: '客户要求迁移窗口前增加两轮全量演练。', requesterName: '林清' }),
    changeOrder({ id: 'co_1003_01', projectId: 'prj_1003', changeNo: 'CO-2026-0201', changeType: 'CHANGE', title: '统一待办增加移动端适配', boqItemId: 'boq_1003_03', quantityDelta: 0, amount: 35000, status: 'APPROVED', reason: '移动审批纳入本期范围。', approver: '赵一诺', decidedAt: '2026-12-05T11:00:00' }),
    changeOrder({ id: 'co_1005_01', projectId: 'prj_1005', changeNo: 'CO-2026-0301', changeType: 'CHANGE', title: 'DRG 看板增加院区对比维度', boqItemId: 'boq_1005_04', quantityDelta: 0, amount: 52000, status: 'SUBMITTED', reason: '院区经营对比需要新增两个分析维度。', requesterName: '陈嘉禾' })
  ]

  const wbsProgress = []
  let reportSeq = 1
  function progress(projectId, wbsId, period, reportedPercent, status, description, extra = {}) {
    const wbs = wbsNodes.find(item => item.id === wbsId)
    wbsProgress.push({
      id: `wpr_${String(reportSeq++).padStart(4, '0')}`,
      projectId,
      wbsId,
      wbsCode: wbs?.code || '',
      wbsName: wbs?.name || '',
      period,
      reportedPercent,
      cumulativePercent: 0,
      description,
      status,
      statusLabel: statusLabelOf(status),
      reporterId: 'u_fin',
      reporterName: extra.reporterName || '林清',
      approver: status === 'APPROVED' ? '赵一诺' : '',
      submittedAt: status === 'DRAFT' ? '' : `${period}-05T18:00:00`,
      approvedAt: status === 'APPROVED' ? `${period}-08T09:30:00` : '',
      rejectReason: status === 'REJECTED' ? '现场照片与完成量不匹配，请补充后重报' : '',
      createdAt: `${period}-04T17:00:00`,
      updatedAt: `${period}-08T09:30:00`
    })
  }
  progress('prj_1001', 'tsk_1001_2', PREVIOUS_PERIOD, 1, 'APPROVED', '蓝图与需求规格已签署')
  progress('prj_1001', 'tsk_1001_5', PREVIOUS_PERIOD, 1, 'APPROVED', '租户与权限初始化完成')
  progress('prj_1001', 'tsk_1001_8', PREVIOUS_PERIOD, 0.45, 'APPROVED', '费用共享核心单据上线')
  progress('prj_1001', 'tsk_1001_8', CURRENT_PERIOD, 0.3, 'SUBMITTED', '档案归档与检索完成联调')
  progress('prj_1001', 'tsk_1001_9', CURRENT_PERIOD, 0.35, 'SUBMITTED', '采购与库存主流程完成')
  progress('prj_1001', 'tsk_1001_6', CURRENT_PERIOD, 0.2, 'DRAFT', '单点登录联调推进中')
  progress('prj_1003', 'tsk_1003_2', PREVIOUS_PERIOD, 0.55, 'APPROVED', '微前端运行时核心能力完成')
  progress('prj_1003', 'tsk_1003_2', CURRENT_PERIOD, 0.27, 'APPROVED', 'SDK 与沙箱能力完成')
  progress('prj_1003', 'tsk_1003_3', CURRENT_PERIOD, 0.4, 'SUBMITTED', '统一待办接入两个业务域')
  progress('prj_1005', 'tsk_1005_2', CURRENT_PERIOD, 0.6, 'SUBMITTED', '中台环境与数据接入通道就绪')
  progress('prj_1005', 'tsk_1005_3', CURRENT_PERIOD, 0.25, 'DRAFT', '两个院区接口联调中')
  wbsProgress.forEach(row => {
    row.cumulativePercent = round4(Math.min(1, wbsProgress
      .filter(item => item.wbsId === row.wbsId && item.period <= row.period
        && item.status !== 'REJECTED' && item !== row)
      .reduce((total, item) => total + Number(item.reportedPercent || 0), 0)
      + Number(row.reportedPercent || 0)))
  })

  const visualProgress = [
    visual('prj_1001', CURRENT_PERIOD, 'ms_1001_1', '需求与蓝图确认', 1, 1, 'CONFIRMED', '蓝图与需求规格已签署'),
    visual('prj_1001', CURRENT_PERIOD, 'ms_1001_2', '核心模块上线', 0.75, 0.62, 'CONFIRMED', '费用与供应链模块进入联调'),
    visual('prj_1001', CURRENT_PERIOD, 'ms_1001_3', '项目终验', 0.1, 0, 'DRAFT', '验收计划尚未启动'),
    visual('prj_1003', CURRENT_PERIOD, 'ms_1003_1', '平台能力就绪', 1, 0.92, 'CONFIRMED', '运行时与 SDK 基本完成'),
    visual('prj_1003', CURRENT_PERIOD, 'ms_1003_2', '业务域试点接入', 0.45, 0.38, 'CONFIRMED', '两个业务域已接入'),
    visual('prj_1005', CURRENT_PERIOD, 'ms_1005_1', '数据中台就绪', 0.8, 0.66, 'CONFIRMED', '环境与接入通道完成'),
    visual('prj_1005', CURRENT_PERIOD, 'ms_1005_2', '分析与看板上线', 0.2, 0.08, 'DRAFT', '看板方案评审中')
  ]

  const measurementSheets = []
  addSheet(measurementSheets, {
    id: 'msheet_1001_11', projectId: 'prj_1001', sheetNo: 'MS-202611-0101',
    period: PREVIOUS_PERIOD, measurementDate: '2026-11-28', retentionRate: 0.05,
    status: 'APPROVED', submittedBy: '林清', submittedAt: '2026-11-29T10:00:00',
    approvedBy: '赵一诺', approvedAt: '2026-11-30T15:00:00',
    lines: [
      { boqItemId: 'boq_1001_01', currentQuantity: 0.4 },
      { boqItemId: 'boq_1001_02', currentQuantity: 0.3 },
      { boqItemId: 'boq_1001_03', currentQuantity: 0.2 },
      { changeOrderId: 'co_1001_01', currentQuantity: 1 }
    ]
  }, boqItems, changeOrders)
  addSheet(measurementSheets, {
    id: 'msheet_1001_12', projectId: 'prj_1001', sheetNo: 'MS-202612-0101',
    period: CURRENT_PERIOD, measurementDate: '2026-12-18', retentionRate: 0.05,
    status: 'SUBMITTED', submittedBy: '林清', submittedAt: '2026-12-19T09:10:00',
    lines: [
      { boqItemId: 'boq_1001_01', currentQuantity: 0.6 },
      { boqItemId: 'boq_1001_02', currentQuantity: 0.4 },
      { boqItemId: 'boq_1001_03', currentQuantity: 0.3 },
      { boqItemId: 'boq_1001_04', currentQuantity: 0.15 },
      { changeOrderId: 'co_1001_02', currentQuantity: 1 }
    ]
  }, boqItems, changeOrders)
  addSheet(measurementSheets, {
    id: 'msheet_1003_12', projectId: 'prj_1003', sheetNo: 'MS-202612-0201',
    period: CURRENT_PERIOD, measurementDate: '2026-12-16', retentionRate: 0.05,
    status: 'APPROVED', submittedBy: '周牧', submittedAt: '2026-12-17T11:00:00',
    approvedBy: '赵一诺', approvedAt: '2026-12-18T14:00:00',
    lines: [
      { boqItemId: 'boq_1003_01', currentQuantity: 0.5 },
      { boqItemId: 'boq_1003_02', currentQuantity: 0.27 },
      { boqItemId: 'boq_1003_03', currentQuantity: 0.35 },
      { changeOrderId: 'co_1003_01', currentQuantity: 1 }
    ]
  }, boqItems, changeOrders)
  addSheet(measurementSheets, {
    id: 'msheet_1005_12', projectId: 'prj_1005', sheetNo: 'MS-202612-0301',
    period: CURRENT_PERIOD, measurementDate: '2026-12-19', retentionRate: 0.05,
    status: 'DRAFT',
    lines: [
      { boqItemId: 'boq_1005_01', currentQuantity: 0.6 },
      { boqItemId: 'boq_1005_02', currentQuantity: 0.3 }
    ]
  }, boqItems, changeOrders)

  const subcontracts = [
    subcontract({ id: 'sub_1001_01', projectId: 'prj_1001', subcontractNo: 'SC-2026-0101', name: '实施劳务分包', supplierName: '苏州启程软件服务有限公司', contractAmount: 680000, retentionRate: 0.05, signedOn: '2026-10-08' }),
    subcontract({ id: 'sub_1001_02', projectId: 'prj_1001', subcontractNo: 'SC-2026-0102', name: '现场设备安装分包', supplierName: '华东智联工程有限公司', contractAmount: 240000, retentionRate: 0.05, signedOn: '2026-10-20' }),
    subcontract({ id: 'sub_1003_01', projectId: 'prj_1003', subcontractNo: 'SC-2026-0201', name: '前端组件开发分包', supplierName: '杭州界面科技有限公司', contractAmount: 320000, retentionRate: 0.05, signedOn: '2026-09-15' })
  ]
  const subMeasurements = []
  addSubMeasurement(subMeasurements, { id: 'sm_1001_01', projectId: 'prj_1001', subcontractId: 'sub_1001_01', measureNo: 'SM-202611-01', period: PREVIOUS_PERIOD, quantity: 1, amount: 120000, status: 'CONFIRMED', measuredOn: '2026-11-25' })
  addSubMeasurement(subMeasurements, { id: 'sm_1001_02', projectId: 'prj_1001', subcontractId: 'sub_1001_01', measureNo: 'SM-202612-01', period: CURRENT_PERIOD, quantity: 1, amount: 180000, status: 'CONFIRMED', measuredOn: '2026-12-18' })
  addSubMeasurement(subMeasurements, { id: 'sm_1001_03', projectId: 'prj_1001', subcontractId: 'sub_1001_01', measureNo: 'SM-202612-02', period: CURRENT_PERIOD, quantity: 0.5, amount: 90000, status: 'DRAFT', measuredOn: '2026-12-19' })
  addSubMeasurement(subMeasurements, { id: 'sm_1001_04', projectId: 'prj_1001', subcontractId: 'sub_1001_02', measureNo: 'SM-202612-03', period: CURRENT_PERIOD, quantity: 1, amount: 60000, status: 'DRAFT', measuredOn: '2026-12-19' })
  addSubMeasurement(subMeasurements, { id: 'sm_1003_01', projectId: 'prj_1003', subcontractId: 'sub_1003_01', measureNo: 'SM-202612-04', period: CURRENT_PERIOD, quantity: 1, amount: 100000, status: 'CONFIRMED', measuredOn: '2026-12-15' })

  const subSettlements = []
  addSubSettlement(subSettlements, { id: 'ss_1001_01', projectId: 'prj_1001', subcontractId: 'sub_1001_01', settlementNo: 'SS-202611-01', period: PREVIOUS_PERIOD, amount: 120000, deductionAmount: 5000, retentionRate: 0.05, status: 'CONFIRMED', confirmedBy: '赵一诺', confirmedAt: '2026-12-02T10:00:00' })
  addSubSettlement(subSettlements, { id: 'ss_1001_02', projectId: 'prj_1001', subcontractId: 'sub_1001_01', settlementNo: 'SS-202612-01', period: CURRENT_PERIOD, amount: 180000, deductionAmount: 0, retentionRate: 0.05, status: 'DRAFT' })

  recomputeBoq(boqItems, measurementSheets, changeOrders)
  recomputeSubcontracts(subcontracts, subMeasurements, subSettlements)

  return {
    wbsNodes,
    boqItems,
    wbsProgress,
    visualProgress,
    changeOrders,
    measurementSheets,
    subcontracts,
    subMeasurements,
    subSettlements
  }
}

function statusLabelOf(status) {
  return { DRAFT: '草稿', SUBMITTED: '待审批', APPROVED: '已审批', REJECTED: '已驳回' }[status] || status
}

function changeOrder(seed) {
  return {
    id: seed.id,
    projectId: seed.projectId,
    changeNo: seed.changeNo,
    changeType: seed.changeType,
    changeTypeLabel: seed.changeType === 'VISA' ? '现场签证' : '设计变更',
    title: seed.title,
    reason: seed.reason || '',
    boqItemId: seed.boqItemId || '',
    boqItemName: '',
    quantityDelta: Number(seed.quantityDelta || 0),
    amount: Number(seed.amount || 0),
    measuredQuantity: 0,
    status: seed.status,
    statusLabel: statusLabelOf(seed.status),
    requesterId: 'u_pm',
    requesterName: seed.requesterName || '林清',
    approver: seed.approver || '',
    decidedAt: seed.decidedAt || '',
    decisionNote: seed.decisionNote || '',
    createdAt: seed.createdAt || '2026-11-12T09:00:00',
    updatedAt: seed.decidedAt || '2026-12-10T10:00:00'
  }
}

function visual(projectId, period, milestoneId, nodeName, plannedPercent, actualPercent, status) {
  return {
    id: `vp_${projectId}_${milestoneId}_${period}`,
    projectId,
    period,
    milestoneId,
    nodeName,
    plannedPercent,
    actualPercent,
    description: '',
    status,
    statusLabel: { DRAFT: '草稿', CONFIRMED: '已确认' }[status] || status,
    reporterName: '林清',
    confirmedBy: status === 'CONFIRMED' ? '赵一诺' : '',
    confirmedAt: status === 'CONFIRMED' ? `${period}-20T17:00:00` : '',
    createdAt: `${period}-19T16:00:00`,
    updatedAt: `${period}-20T17:00:00`
  }
}

function addSheet(list, seed, boqItems, changeOrders) {
  const lines = seed.lines.map((line, index) => {
    if (line.changeOrderId) {
      const change = changeOrders.find(item => item.id === line.changeOrderId)
      const unitPrice = Number(change?.amount || 0) / Math.max(Number(line.currentQuantity || 1), 1)
      return {
        id: `${seed.id}_l${index + 1}`,
        boqItemId: change?.boqItemId || '',
        boqItemCode: '',
        boqItemName: change?.title || '',
        changeOrderId: line.changeOrderId,
        sourceType: 'CHANGE',
        currentQuantity: Number(line.currentQuantity || 0),
        cumulativeQuantity: Number(line.currentQuantity || 0),
        unitPrice: round4(unitPrice),
        amount: round2(Number(line.currentQuantity || 0) * unitPrice),
        remark: '变更签证计量'
      }
    }
    const item = boqItems.find(row => row.id === line.boqItemId)
    return {
      id: `${seed.id}_l${index + 1}`,
      boqItemId: line.boqItemId,
      boqItemCode: item?.itemCode || '',
      boqItemName: item?.name || '',
      changeOrderId: '',
      sourceType: 'BOQ',
      currentQuantity: Number(line.currentQuantity || 0),
      cumulativeQuantity: Number(line.currentQuantity || 0),
      unitPrice: Number(item?.unitPrice || 0),
      amount: round2(Number(line.currentQuantity || 0) * Number(item?.unitPrice || 0)),
      remark: ''
    }
  })
  const boqAmount = round2(lines.filter(line => line.sourceType === 'BOQ')
    .reduce((total, line) => total + line.amount, 0))
  const changeAmount = round2(lines.filter(line => line.sourceType === 'CHANGE')
    .reduce((total, line) => total + line.amount, 0))
  const grossAmount = round2(boqAmount + changeAmount)
  const retentionAmount = round2(grossAmount * Number(seed.retentionRate || 0))
  list.push({
    id: seed.id,
    projectId: seed.projectId,
    projectNo: '',
    contractId: '',
    sheetNo: seed.sheetNo,
    period: seed.period,
    measurementDate: seed.measurementDate,
    boqAmount,
    changeAmount,
    grossAmount,
    retentionRate: Number(seed.retentionRate || 0),
    retentionAmount,
    payableAmount: round2(grossAmount - retentionAmount),
    status: seed.status,
    statusLabel: statusLabelOf(seed.status),
    submittedBy: seed.submittedBy || '',
    submittedAt: seed.submittedAt || '',
    approvedBy: seed.approvedBy || '',
    approvedAt: seed.approvedAt || '',
    rejectReason: seed.rejectReason || '',
    remark: seed.remark || '',
    lines,
    createdAt: `${seed.period}-15T09:00:00`,
    updatedAt: `${seed.period}-30T15:00:00`
  })
  lines.forEach(line => {
    if (line.boqItemId) {
      const item = boqItems.find(row => row.id === line.boqItemId)
      if (item) {
        line.boqItemCode = item.itemCode
        line.boqItemName = item.name
      }
    }
  })
}

function subcontract(seed) {
  return {
    id: seed.id,
    projectId: seed.projectId,
    subcontractNo: seed.subcontractNo,
    contractId: '',
    supplierId: `sup_${seed.id}`,
    supplierName: seed.supplierName,
    name: seed.name,
    contractAmount: Number(seed.contractAmount || 0),
    retentionRate: Number(seed.retentionRate || 0),
    measuredAmount: 0,
    settledAmount: 0,
    remainingAmount: Number(seed.contractAmount || 0),
    signedOn: seed.signedOn,
    status: seed.status || 'ACTIVE',
    statusLabel: seed.status === 'CLOSED' ? '已关闭' : '履约中',
    remark: seed.remark || '',
    createdAt: `${seed.signedOn}T09:00:00`,
    updatedAt: '2026-12-18T10:00:00'
  }
}

function addSubMeasurement(list, seed) {
  list.push({
    id: seed.id,
    projectId: seed.projectId,
    subcontractId: seed.subcontractId,
    measureNo: seed.measureNo,
    period: seed.period,
    quantity: Number(seed.quantity || 0),
    amount: round2(seed.amount || 0),
    retentionAmount: 0,
    payableAmount: 0,
    status: seed.status,
    statusLabel: { DRAFT: '草稿', CONFIRMED: '已确认' }[seed.status] || seed.status,
    measuredOn: seed.measuredOn,
    remark: seed.remark || '',
    createdAt: `${seed.period}-18T09:00:00`,
    updatedAt: `${seed.period}-20T10:00:00`
  })
}

function addSubSettlement(list, seed) {
  const amount = Number(seed.amount || 0)
  const deductionAmount = Number(seed.deductionAmount || 0)
  const retentionAmount = round2(amount * Number(seed.retentionRate || 0))
  list.push({
    id: seed.id,
    projectId: seed.projectId,
    subcontractId: seed.subcontractId,
    settlementNo: seed.settlementNo,
    period: seed.period,
    amount: round2(amount),
    deductionAmount: round2(deductionAmount),
    retentionAmount,
    payableAmount: round2(amount - deductionAmount - retentionAmount),
    status: seed.status,
    statusLabel: { DRAFT: '草稿', CONFIRMED: '已确认' }[seed.status] || seed.status,
    confirmedBy: seed.confirmedBy || '',
    confirmedAt: seed.confirmedAt || '',
    remark: seed.remark || '',
    createdAt: `${seed.period}-22T09:00:00`,
    updatedAt: seed.confirmedAt || `${seed.period}-22T09:00:00`
  })
}

export function approvedChangeQuantity(changeOrders, boqItemId) {
  return round4(changeOrders
    .filter(item => item.boqItemId === boqItemId && item.status === 'APPROVED')
    .reduce((total, item) => total + Number(item.quantityDelta || 0), 0))
}

export function recomputeBoq(boqItems, sheets, changeOrders) {
  boqItems.forEach(item => {
    const measured = sheets
      .filter(sheet => sheet.status === 'APPROVED')
      .flatMap(sheet => sheet.lines || [])
      .filter(line => line.sourceType === 'BOQ' && line.boqItemId === item.id)
      .reduce((total, line) => total + Number(line.currentQuantity || 0), 0)
    item.changeQuantity = approvedChangeQuantity(changeOrders, item.id)
    item.measuredQuantity = round4(measured)
    const total = Number(item.contractQuantity || 0) + item.changeQuantity
    item.remainingQuantity = round4(Math.max(0, total - item.measuredQuantity))
    item.measuredPercent = total > 0 ? round4(item.measuredQuantity / total) : 0
    item.status = item.measuredPercent >= 1 ? 'CLOSED' : 'ACTIVE'
    item.updatedAt = '2026-12-18T10:00:00'
  })
  for (const order of changeOrders) {
    order.boqItemName = boqItems.find(item => item.id === order.boqItemId)?.name || ''
    order.measuredQuantity = round4((sheets
      .filter(sheet => sheet.status === 'APPROVED')
      .flatMap(sheet => sheet.lines || [])
      .filter(line => line.changeOrderId === order.id))
      .reduce((total, line) => total + Number(line.currentQuantity || 0), 0))
  }
}

export function recomputeSubcontracts(subcontracts, measurements, settlements) {
  subcontracts.forEach(item => {
    const measured = measurements
      .filter(row => row.subcontractId === item.id && row.status === 'CONFIRMED')
      .reduce((total, row) => total + Number(row.amount || 0), 0)
    const settled = settlements
      .filter(row => row.subcontractId === item.id && row.status === 'CONFIRMED')
      .reduce((total, row) => total + Number(row.amount || 0), 0)
    item.measuredAmount = round2(measured)
    item.settledAmount = round2(settled)
    item.remainingAmount = round2(Math.max(0, Number(item.contractAmount || 0) - settled))
  })
  measurements.forEach(row => {
    const contract = subcontracts.find(item => item.id === row.subcontractId)
    row.retentionAmount = round2(Number(row.amount || 0) * Number(contract?.retentionRate || 0))
    row.payableAmount = round2(Number(row.amount || 0) - row.retentionAmount)
  })
}

/** 产值口径：以已批准变更、已批准计量单、已确认分包计量/结算汇总 */
export function computeOutputValue({ project, boqItems, changeOrders, sheets, subcontracts,
  measurements, settlements, wbsProgress, visualProgress }) {
  const approvedChanges = changeOrders.filter(item => item.status === 'APPROVED')
  const approvedSheets = sheets.filter(item => item.status === 'APPROVED')
  const boqAmount = round2(boqItems.reduce((total, item) => total + Number(item.amount || 0), 0))
  const approvedChangeAmount = round2(approvedChanges
    .reduce((total, item) => total + Number(item.amount || 0), 0))
  const measuredBoqAmount = round2(approvedSheets
    .reduce((total, sheet) => total + Number(sheet.boqAmount || 0), 0))
  const measuredChangeAmount = round2(approvedSheets
    .reduce((total, sheet) => total + Number(sheet.changeAmount || 0), 0))
  const cumulativeMeasuredAmount = round2(measuredBoqAmount + measuredChangeAmount)
  const retentionAmount = round2(approvedSheets
    .reduce((total, sheet) => total + Number(sheet.retentionAmount || 0), 0))
  const payableAmount = round2(approvedSheets
    .reduce((total, sheet) => total + Number(sheet.payableAmount || 0), 0))
  const totalWithChanges = round2(boqAmount + approvedChangeAmount)

  const latestByWbs = new Map()
  wbsProgress.filter(item => item.status === 'APPROVED').forEach(item => {
    const current = latestByWbs.get(item.wbsId)
    if (!current || `${item.period}` > `${current.period}`) {
      latestByWbs.set(item.wbsId, item)
    }
  })
  const wbsProgressRatio = latestByWbs.size
    ? round4([...latestByWbs.values()]
      .reduce((total, item) => total + Number(item.cumulativePercent || 0), 0) / latestByWbs.size)
    : 0

  const latestVisual = new Map()
  visualProgress.filter(item => item.status === 'CONFIRMED').forEach(item => {
    const key = item.milestoneId || item.nodeName
    const current = latestVisual.get(key)
    if (!current || `${item.period}` > `${current.period}`) {
      latestVisual.set(key, item)
    }
  })
  const visualProgressRatio = latestVisual.size
    ? round4([...latestVisual.values()]
      .reduce((total, item) => total + Number(item.actualPercent || 0), 0) / latestVisual.size)
    : 0

  return {
    projectId: project.id,
    projectNo: project.no,
    contractId: '',
    contractAmount: Number(project.contractAmount || 0),
    budgetAmount: Number(project.budgetAmount || 0),
    approvedChangeAmount,
    boqAmount,
    measuredBoqAmount,
    measuredChangeAmount,
    cumulativeMeasuredAmount,
    retentionAmount,
    payableAmount,
    measuredPercent: totalWithChanges > 0 ? round4(cumulativeMeasuredAmount / totalWithChanges) : 0,
    wbsProgress: wbsProgressRatio,
    visualProgress: visualProgressRatio,
    subcontractAmount: round2(subcontracts
      .reduce((total, item) => total + Number(item.contractAmount || 0), 0)),
    subcontractMeasuredAmount: round2(measurements
      .filter(item => item.status === 'CONFIRMED')
      .reduce((total, item) => total + Number(item.amount || 0), 0)),
    subcontractSettledAmount: round2(settlements
      .filter(item => item.status === 'CONFIRMED')
      .reduce((total, item) => total + Number(item.amount || 0), 0)),
    subcontractPayableAmount: round2(measurements
      .filter(item => item.status === 'CONFIRMED')
      .reduce((total, item) => total + Number(item.payableAmount || 0), 0)),
    boqItems
  }
}
