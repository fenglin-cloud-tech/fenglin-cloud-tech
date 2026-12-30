// 制造成本核算演示数据：标准成本版本、BOM 逐层卷积、料工费归集、期间结算、差异与成本还原
// 数据形态与 backend/domains/mom 的 MomCostDtos 对齐；期间、工单、物料均从主数据推导，不写死在页面

export const MOM_COST_PLANTS = [
  { id: 'plant_sz', code: 'SZ', name: '苏州工厂', companyId: 'cmp_1001' },
  { id: 'plant_wh', code: 'WH', name: '武汉工厂', companyId: 'cmp_1001' }
]

function material(id, code, name, unit, spec = '') {
  return { id, code, name, unit, spec }
}

export const MOM_COST_MATERIALS = [
  material('mat_fg_flm200', 'FG-FLM-200', '智能计量终端 FLM-200', '台', '4G / 三相 / 导轨式'),
  material('mat_fl_pcba200', 'FL-PCBA-200', '主控板 PCBA', 'PCS', '4 层 / 无铅工艺'),
  material('mat_ic_mcu32f', 'IC-MCU-32F', '主控 MCU', 'PCS', 'STM32F407 / LQFP100'),
  material('mat_cap_100u', 'CAP-100U', '钽电容', 'PCS', '100μF / 16V'),
  material('mat_pcb_4l200', 'PCB-4L-200', '四层板', 'PCS', 'FR-4 / 1.6mm'),
  material('mat_cry_8m', 'CRY-8M', '无源晶振', 'PCS', '8MHz / ±20ppm'),
  material('mat_fl_sensor05', 'FL-SENSOR-05', '计量传感器组件', 'SET', '0.5S 级'),
  material('mat_sen_core05', 'SEN-CORE-05', '传感芯体', 'PCS', '0.5S / 罗氏线圈'),
  material('mat_seal_ring', 'SEAL-RING', '密封圈', 'PCS', '硅胶 / 耐温 125℃'),
  material('mat_hsg_abs200', 'HSG-ABS-200', '外壳组件', 'SET', 'ABS 阻燃 V0'),
  material('mat_hsg_top', 'HSG-TOP', '上盖', 'PCS', 'ABS V0 / 喷砂'),
  material('mat_hsg_bot', 'HSG-BOT', '下盖', 'PCS', 'ABS V0 / 喷砂'),
  material('mat_scr_m3', 'SCR-M3', '螺钉', 'PCS', 'M3×8 / 不锈钢'),
  material('mat_cbl_pwr', 'CBL-PWR', '电源线', 'PCS', '3×1.5mm² / 1.5m'),
  material('mat_lbl_name', 'LBL-NAME', '铭牌', 'PCS', 'PET / 激光打标'),
  material('mat_fg_flm100', 'FG-FLM-100', '智能水表基表 FLM-100', '台', 'DN15 / 无线远传'),
  material('mat_fl_wbody15', 'FL-WBODY-15', '水表基表腔体', 'PCS', 'DN15 / 黄铜'),
  material('mat_fl_wpcb01', 'FL-WPCB-01', '无磁采样板', 'PCS', '干簧管方案'),
  material('mat_fl_wmod4g', 'FL-WMOD-4G', '无线远传模块', 'PCS', 'NB-IoT'),
  material('mat_fl_wseal15', 'FL-WSEAL-15', '密封件套件', 'SET', 'EPDM'),
  material('mat_fg_gw500', 'FG-GW-500', '边缘网关 FLM-GW500', '台', '8 路 RS485 / 4G 上行'),
  material('mat_gw_main500', 'GW-MAIN-500', '网关主板', 'PCS', '6 层 / 工业级'),
  material('mat_ic_cpu_a53', 'IC-CPU-A53', '四核处理器', 'PCS', 'A53 / 1.2GHz'),
  material('mat_mem_ddr3', 'MEM-DDR3-1G', '内存颗粒', 'PCS', 'DDR3 1GB'),
  material('mat_gw_4g_mod', 'GW-4G-MOD', '4G 通信模块', 'PCS', 'Cat.4 / 全网通'),
  material('mat_gw_pwr24', 'GW-PWR-24', '工业电源', 'PCS', '24V / 30W'),
  material('mat_gw_case_din', 'GW-CASE-DIN', '导轨外壳', 'SET', 'DIN35 / 铝合金')
]

// 外购件基价（无 BOM 时的卷积取价口径，演示数据用）
export const MOM_COST_LEAF_PRICES = {
  'IC-MCU-32F': 38.5,
  'CAP-100U': 0.62,
  'PCB-4L-200': 22,
  'CRY-8M': 1.8,
  'SEN-CORE-05': 46,
  'SEAL-RING': 0.9,
  'HSG-TOP': 8.6,
  'HSG-BOT': 8.2,
  'SCR-M3': 0.12,
  'CBL-PWR': 6.5,
  'LBL-NAME': 1.2,
  'FL-WBODY-15': 68,
  'FL-WPCB-01': 42,
  'FL-WMOD-4G': 96,
  'FL-WSEAL-15': 12,
  'IC-CPU-A53': 55,
  'MEM-DDR3-1G': 18,
  'GW-4G-MOD': 78,
  'GW-PWR-24': 65,
  'GW-CASE-DIN': 48
}

export function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

export function round4(value) {
  return Math.round((Number(value) || 0) * 10000) / 10000
}

export function materialOfCode(code) {
  return MOM_COST_MATERIALS.find(item => item.code === code)
    || material(`mat_${String(code).toLowerCase().replace(/[^a-z0-9]/g, '_')}`,
      code, code, 'PCS')
}

function findBomByCode(boms, code) {
  return boms.find(item => item.materialCode === code) || null
}

function findChildrenOf(boms, code) {
  function walk(lines) {
    for (const line of lines || []) {
      if (line.materialCode === code) {
        return line.children || []
      }
      const nested = walk(line.children)
      if (nested) {
        return nested
      }
    }
    return null
  }
  for (const bom of boms) {
    const children = walk(bom.lines)
    if (children) {
      return children
    }
  }
  return null
}

function latestStandard(standards, materialId, plantId, period) {
  return standards
    .filter(item => item.materialId === materialId && item.plantId === plantId
      && item.period <= period && item.status === 'RELEASED')
    .sort((left, right) => `${right.period}${String(right.version).padStart(3, '0')}`
      .localeCompare(`${left.period}${String(left.version).padStart(3, '0')}`))[0] || null
}

function unitCostOfStandard(standard) {
  const base = Number(standard.baseQty) || 1
  return Number(standard.totalCost) / base
}

/**
 * 计算单件标准成本行：直接组件（组件本身再按已发布标准或 BOM 递归）+ 本层工艺路线人工/制造费用。
 * 与后端 MomCostStandardService#rollupUnitCost 口径一致。
 */
export function rollupLines({ boms, routes, standards, materialCode, plantId, period,
  laborRate = 100, overheadRate = 80, path = new Set() }) {
  if (path.has(materialCode)) {
    throw new Error(`BOM 存在循环引用，无法卷积标准成本：${materialCode}`)
  }
  path.add(materialCode)
  try {
    const material = materialOfCode(materialCode)
    const bom = findBomByCode(boms, materialCode)
    const children = bom ? bom.lines : (findChildrenOf(boms, materialCode) || [])
    const lines = []
    let materialCost = 0
    let laborCost = 0
    let overheadCost = 0
    let lineNo = 1

    for (const line of children) {
      if (line.substitutes?.length && line.substituteRank > 0) {
        continue
      }
      const required = round4(Number(line.qty || 1) * (1 + Number(line.scrapRate || 0) / 100))
      const component = materialOfCode(line.materialCode)
      const released = latestStandard(standards, component.id, plantId, period)
      let unitCost
      if (released) {
        unitCost = unitCostOfStandard(released)
      } else if (findBomByCode(boms, line.materialCode) || findChildrenOf(boms, line.materialCode)) {
        const nested = rollupLines({
          boms, routes, standards, materialCode: line.materialCode, plantId, period,
          laborRate, overheadRate, path
        })
        unitCost = nested.totalCost
      } else {
        unitCost = MOM_COST_LEAF_PRICES[line.materialCode] || 10
      }
      const amount = round2(required * unitCost)
      materialCost += amount
      lines.push({
        lineNo: lineNo++,
        element: 'MATERIAL',
        costObject: 'COMPONENT',
        componentMaterialId: component.id,
        componentMaterialCode: component.code,
        operationSeq: null,
        operationCode: '',
        workCenterId: '',
        quantity: required,
        rate: round4(unitCost),
        amount,
        unit: line.unit || component.unit,
        remark: `BOM 行 ${line.seq}`
      })
    }

    const route = routes.find(item => item.bomId === bom?.id && item.status === 'RELEASED')
      || routes.find(item => item.bomId === bom?.id)
    if (route) {      for (const operation of route.operations || []) {
        const hours = round4((Number(operation.setupMinutes || 0)
          + Number(operation.runMinutes || 0)) / 60)
        if (hours <= 0) {
          continue
        }
        const laborAmount = round2(hours * Number(laborRate))
        const overheadAmount = round2(hours * Number(overheadRate))
        laborCost += laborAmount
        overheadCost += overheadAmount
        lines.push({
          lineNo: lineNo++,
          element: 'LABOR',
          costObject: 'OPERATION',
          componentMaterialId: null,
          componentMaterialCode: '',
          operationSeq: operation.seq,
          operationCode: operation.code || `OP-${operation.seq}`,
          workCenterId: operation.workCenter || '',
          quantity: hours,
          rate: Number(laborRate),
          amount: laborAmount,
          unit: 'HOUR',
          remark: `工序 ${operation.name || operation.seq}`
        })
        lines.push({
          lineNo: lineNo++,
          element: 'OVERHEAD',
          costObject: 'OPERATION',
          componentMaterialId: null,
          componentMaterialCode: '',
          operationSeq: operation.seq,
          operationCode: operation.code || `OP-${operation.seq}`,
          workCenterId: operation.workCenter || '',
          quantity: hours,
          rate: Number(overheadRate),
          amount: overheadAmount,
          unit: 'HOUR',
          remark: `工序 ${operation.name || operation.seq}`
        })
      }
    }

    // 外购件无 BOM：按基价生成一条自身材料行，供上层组件单价引用
    if (!lines.length) {
      const price = MOM_COST_LEAF_PRICES[materialCode] || 10
      materialCost = round2(price)
      lines.push({
        lineNo: 1,
        element: 'MATERIAL',
        costObject: 'SELF',
        componentMaterialId: material.id,
        componentMaterialCode: material.code,
        operationSeq: null,
        operationCode: '',
        workCenterId: '',
        quantity: 1,
        rate: price,
        amount: round2(price),
        unit: material.unit,
        remark: '外购件基价'
      })
    }

    return {
      material,
      lines,
      materialCost: round2(materialCost),
      laborCost: round2(laborCost),
      overheadCost: round2(overheadCost),
      totalCost: round2(materialCost + laborCost + overheadCost)
    }
  } finally {
    path.delete(materialCode)
  }
}

export function buildStandardRow(params) {
  return standardRow(params)
}

function standardRow({ material, plantId, period, version, status, source, lines,
  description, createdBy = '成本会计', releasedBy = '' }) {
  const materialCost = round2(lines.filter(item => item.element === 'MATERIAL')
    .reduce((total, item) => total + item.amount, 0))
  const laborCost = round2(lines.filter(item => item.element === 'LABOR')
    .reduce((total, item) => total + item.amount, 0))
  const overheadCost = round2(lines.filter(item => item.element === 'OVERHEAD')
    .reduce((total, item) => total + item.amount, 0))
  const totalCost = round2(materialCost + laborCost + overheadCost)
  return {
    id: `cs_${material.id}_${period.replace('-', '')}_${version}`,
    standardNo: `CS-${period.replace('-', '')}-${material.code}-V${version}`,
    materialId: material.id,
    materialCode: material.code,
    materialName: material.name,
    plantId,
    period,
    version,
    status,
    statusLabel: { DRAFT: '草稿', RELEASED: '已发布', OBSOLETE: '已废止' }[status] || status,
    source,
    baseQty: 1,
    materialCost,
    laborCost,
    overheadCost,
    totalCost,
    currency: 'CNY',
    description,
    createdBy,
    releasedBy: releasedBy || (status === 'RELEASED' ? '成本会计' : ''),
    releasedAt: status === 'RELEASED' ? `${period}-25T16:20:00` : '',
    createdAt: `${period}-20T09:00:00`,
    lines: lines.map((line, index) => ({ id: `csl_${material.id}_${period}_${version}_${index + 1}`,
      ...line }))
  }
}

/** 生成演示用标准成本、归集、结算与在制数据 */
export function createCostSeed({ boms, routes, workOrders }) {
  const plantId = MOM_COST_PLANTS[0].id
  const standards = []
  const childCodes = ['IC-MCU-32F', 'CAP-100U', 'PCB-4L-200', 'CRY-8M', 'FL-PCBA-200',
    'SEN-CORE-05', 'SEAL-RING', 'FL-SENSOR-05', 'HSG-TOP', 'HSG-BOT', 'SCR-M3',
    'HSG-ABS-200', 'CBL-PWR', 'LBL-NAME', 'FL-WBODY-15', 'FL-WPCB-01', 'FL-WMOD-4G',
    'FL-WSEAL-15', 'IC-CPU-A53', 'MEM-DDR3-1G', 'GW-MAIN-500', 'GW-4G-MOD', 'GW-PWR-24',
    'GW-CASE-DIN']
  childCodes.forEach(code => {
    const material = materialOfCode(code)
    const result = rollupLines({ boms, routes, standards, materialCode: code, plantId,
      period: '2026-12', laborRate: 45, overheadRate: 30 })
    standards.push(standardRow({
      material,
      plantId,
      period: '2026-12',
      version: 1,
      status: 'RELEASED',
      source: 'ROLLUP',
      lines: result.lines,
      description: '2026-12 标准成本（演示基线）'
    }))
  })

  ;['FG-FLM-100', 'FG-GW-500', 'FG-FLM-200'].forEach(code => {
    const material = materialOfCode(code)
    const result = rollupLines({ boms, routes, standards, materialCode: code, plantId,
      period: '2026-12', laborRate: 45, overheadRate: 30 })
    standards.push(standardRow({
      material,
      plantId,
      period: '2026-12',
      version: 1,
      status: code === 'FG-GW-500' ? 'DRAFT' : 'RELEASED',
      source: 'ROLLUP',
      lines: result.lines,
      description: '2026-12 标准成本（BOM 卷积）'
    }))
  })

  // 历史版本：FLM-200 2026-11 已发布，2026-12 再发布一版用于版本对比
  const flm200 = materialOfCode('FG-FLM-200')
  const nov = rollupLines({ boms, routes, standards: standards.filter(item => item.period < '2026-12'),
    materialCode: 'FG-FLM-200', plantId, period: '2026-11', laborRate: 42, overheadRate: 28 })
  standards.push(standardRow({
    material: flm200, plantId, period: '2026-11', version: 1, status: 'RELEASED',
    source: 'ROLLUP', lines: nov.lines, description: '2026-11 标准成本（上一期间）'
  }))
  const decAgain = rollupLines({ boms, routes, standards, materialCode: 'FG-FLM-200',
    plantId, period: '2026-12', laborRate: 46, overheadRate: 31 })
  standards.push(standardRow({
    material: flm200, plantId, period: '2026-12', version: 2, status: 'DRAFT',
    source: 'ROLLUP', lines: decAgain.lines, description: '人工费率拟由 45 调整为 46 的测算版本'
  }))

  const orderOf = id => workOrders.find(item => item.id === id)
  const orderFlm = orderOf('wo_6004') || workOrders[0]
  const orderPcba = orderOf('wo_6002') || workOrders[1]
  const collections = []
  function collect(order, element, sourceType, sourceRef, quantity, unit, rate, amount, remark) {
    collections.push({
      id: `cc_${collections.length + 1}`,
      collectNo: `CC-${String(collections.length + 1).padStart(4, '0')}`,
      orderId: order.id,
      orderNo: order.orderNo,
      materialId: materialOfCode(order.materialCode).id,
      materialCode: order.materialCode,
      plantId,
      period: '2026-12',
      element,
      sourceType,
      sourceRef,
      componentMaterialId: null,
      componentMaterialCode: '',
      quantity,
      unit,
      rate,
      amount,
      currency: 'CNY',
      collectedBy: '成本会计',
      collectedAt: '2026-12-18T10:20:00',
      remark
    })
  }
  collect(orderFlm, 'MATERIAL', 'MATERIAL_ISSUE', 'MI-20261218-001', 400, 'PCS', 120, 48000, '主控板领料')
  collect(orderFlm, 'MATERIAL', 'MATERIAL_ISSUE', 'MI-20261218-002', 1200, 'PCS', 45, 54000, '传感组件领料')
  collect(orderFlm, 'MATERIAL', 'MATERIAL_ISSUE', 'MI-20261218-003', 400, 'SET', 20, 8000, '外壳组件领料')
  collect(orderFlm, 'LABOR', 'LABOR_REPORT', 'LR-202612-004', 3600, 'HOUR', 45, 162000, '总装与老化报工')
  collect(orderFlm, 'OVERHEAD', 'OVERHEAD_ALLOC', 'OA-202612-001', 3600, 'HOUR', 32, 115200, '制造费用分配')
  collect(orderPcba, 'MATERIAL', 'MATERIAL_ISSUE', 'MI-20261218-011', 1400, 'PCS', 38.5, 53900, 'MCU 领料')
  collect(orderPcba, 'MATERIAL', 'MATERIAL_ISSUE', 'MI-20261218-012', 700, 'PCS', 22, 15400, '四层板领料')
  collect(orderPcba, 'LABOR', 'LABOR_REPORT', 'LR-202612-011', 560, 'HOUR', 45, 25200, 'SMT 与波峰焊报工')
  collect(orderPcba, 'OVERHEAD', 'OVERHEAD_ALLOC', 'OA-202612-002', 560, 'HOUR', 30, 16800, '制造费用分配')

  const opening = {
    [orderFlm.id]: { material: 18000, labor: 6000, overhead: 3000 }
  }
  const run = buildCostRun({
    id: 'run_202612_01',
    runNo: 'CR-202612-01',
    period: '2026-12',
    plantId,
    orders: [
      { orderId: orderFlm.id, completedQty: 320 },
      { orderId: orderPcba.id, completedQty: 700 }
    ],
    workOrders,
    standards,
    collections,
    opening,
    actor: '成本会计',
    createdAt: '2026-12-19T08:30:00'
  })

  return {
    plants: MOM_COST_PLANTS,
    materials: MOM_COST_MATERIALS,
    leafPrices: MOM_COST_LEAF_PRICES,
    standards,
    collections,
    runs: [run],
    wipBalances: run.settlements.map(settlementToWip)
  }
}

export function settlementToWip(settlement) {
  return {
    id: `wip_${settlement.orderId}_${settlement.period}`,
    orderId: settlement.orderId,
    orderNo: settlement.orderNo,
    materialId: settlement.materialId,
    materialCode: settlement.materialCode,
    plantId: settlement.plantId,
    period: settlement.period,
    openingWip: settlement.openingWip,
    openingMaterial: settlement.openingMaterial,
    openingLabor: settlement.openingLabor,
    openingOverhead: settlement.openingOverhead,
    currentMaterial: settlement.actualMaterial,
    currentLabor: settlement.actualLabor,
    currentOverhead: settlement.actualOverhead,
    currentTotal: settlement.actualTotal,
    transferredMaterial: settlement.transferredMaterial,
    transferredLabor: settlement.transferredLabor,
    transferredOverhead: settlement.transferredOverhead,
    transferredCost: settlement.transferredCost,
    closingWip: settlement.closingWip,
    closingMaterial: settlement.closingMaterial,
    closingLabor: settlement.closingLabor,
    closingOverhead: settlement.closingOverhead,
    status: settlement.status,
    statusLabel: settlement.status === 'SETTLED' ? '已结转' : '在制',
    runId: settlement.runId,
    updatedAt: settlement.createdAt
  }
}

/** 按后端公式生成期间成本结算：期初 + 本期归集 → 按完工比例结转 → 期末在制 + 价差量差 */
export function buildCostRun({ id, runNo, period, plantId, orders, workOrders, standards,
  collections, opening = {}, actor = '成本会计', createdAt = '' }) {
  const settlements = []
  let totalActual = 0
  let totalStandard = 0
  let totalVariance = 0
  let totalTransferred = 0
  let totalClosingWip = 0

  orders.forEach((item, index) => {
    const order = workOrders.find(row => row.id === item.orderId)
    if (!order) {
      return
    }
    const material = materialOfCode(order.materialCode)
    const standard = latestStandard(standards, material.id, plantId, period)
    const rows = collections.filter(row => row.orderId === order.id && row.period === period)
    const sum = element => round2(rows.filter(row => row.element === element)
      .reduce((total, row) => total + Number(row.amount || 0), 0))
    const sumQty = element => round4(rows.filter(row => row.element === element)
      .reduce((total, row) => total + Number(row.quantity || 0), 0))
    const open = opening[order.id] || {}
    const openingMaterial = round2(open.material || 0)
    const openingLabor = round2(open.labor || 0)
    const openingOverhead = round2(open.overhead || 0)
    const openingWip = round2(openingMaterial + openingLabor + openingOverhead)
    const actualMaterial = sum('MATERIAL')
    const actualLabor = sum('LABOR')
    const actualOverhead = sum('OVERHEAD')
    const actualTotal = round2(actualMaterial + actualLabor + actualOverhead)
    const orderQty = Number(order.qty || 0)
    const completedQty = Math.min(Number(item.completedQty || 0), orderQty || Number(item.completedQty || 0))
    const ratio = orderQty > 0 ? Math.min(completedQty / orderQty, 1) : 0
    const transferredMaterial = round2((openingMaterial + actualMaterial) * ratio)
    const transferredLabor = round2((openingLabor + actualLabor) * ratio)
    const transferredOverhead = round2((openingOverhead + actualOverhead) * ratio)
    const transferredCost = round2(transferredMaterial + transferredLabor + transferredOverhead)
    const closingMaterial = round2(openingMaterial + actualMaterial - transferredMaterial)
    const closingLabor = round2(openingLabor + actualLabor - transferredLabor)
    const closingOverhead = round2(openingOverhead + actualOverhead - transferredOverhead)
    const closingWip = round2(closingMaterial + closingLabor + closingOverhead)

    let standardMaterial = 0
    let standardLabor = 0
    let standardOverhead = 0
    if (standard) {
      const base = Number(standard.baseQty) || 1
      standardMaterial = round2(Number(standard.materialCost) / base * completedQty)
      standardLabor = round2(Number(standard.laborCost) / base * completedQty)
      standardOverhead = round2(Number(standard.overheadCost) / base * completedQty)
    }
    const standardTotal = round2(standardMaterial + standardLabor + standardOverhead)
    const settlementId = `cstl_${period.replace('-', '')}_${String(index + 1).padStart(2, '0')}`
    const status = closingWip === 0 ? 'SETTLED' : 'WIP'
    const variances = buildVariances({
      settlementId,
      order,
      period,
      standard,
      completedQty,
      openingMaterial,
      openingLabor,
      openingOverhead,
      actualMaterial,
      actualLabor,
      actualOverhead,
      actualMaterialQty: sumQty('MATERIAL'),
      actualLaborQty: sumQty('LABOR'),
      actualOverheadQty: sumQty('OVERHEAD')
    })
    const varianceTotal = standard && closingWip === 0
      ? round2(openingWip + actualTotal - standardTotal) : 0

    const settlement = {
      id: settlementId,
      runId: id,
      orderId: order.id,
      orderNo: order.orderNo,
      materialId: material.id,
      materialCode: material.code,
      plantId,
      period,
      orderQty,
      completedQty,
      openingWip,
      openingMaterial,
      openingLabor,
      openingOverhead,
      actualMaterial,
      actualLabor,
      actualOverhead,
      actualTotal,
      standardMaterial,
      standardLabor,
      standardOverhead,
      standardTotal,
      transferredMaterial,
      transferredLabor,
      transferredOverhead,
      transferredCost,
      closingWip,
      closingMaterial,
      closingLabor,
      closingOverhead,
      unitCost: completedQty > 0 ? round4(transferredCost / completedQty) : 0,
      varianceTotal,
      standardId: standard?.id || '',
      status,
      statusLabel: status === 'SETTLED' ? '已结转' : '在制',
      createdAt,
      variances
    }
    settlements.push(settlement)
    totalActual += actualTotal
    totalStandard += standardTotal
    totalVariance += varianceTotal
    totalTransferred += transferredCost
    totalClosingWip += closingWip
  })

  return {
    id,
    runNo,
    period,
    plantId,
    status: 'COMPLETED',
    statusLabel: '结算完成',
    orderCount: settlements.length,
    totalActual: round2(totalActual),
    totalStandard: round2(totalStandard),
    totalVariance: round2(totalVariance),
    totalTransferred: round2(totalTransferred),
    totalClosingWip: round2(totalClosingWip),
    currency: 'CNY',
    runBy: actor,
    runAt: createdAt,
    remark: `${period} 期间成本结算`,
    settlements
  }
}

function buildVariances({ settlementId, order, period, standard, completedQty,
  openingMaterial, openingLabor, openingOverhead, actualMaterial, actualLabor,
  actualOverhead, actualMaterialQty, actualLaborQty, actualOverheadQty }) {
  if (!standard) {
    return []
  }
  const base = Number(standard.baseQty) || 1
  const lines = standard.lines || []
  const standardMaterialQtyPerUnit = round4(lines.filter(item => item.element === 'MATERIAL')
    .reduce((total, item) => total + Number(item.quantity || 0), 0) / base)
  const standardLaborHoursPerUnit = round4(lines.filter(item => item.element === 'LABOR')
    .reduce((total, item) => total + Number(item.quantity || 0), 0) / base)
  const standardMaterialUnitCost = Number(standard.materialCost) / base
  const standardLaborUnitCost = Number(standard.laborCost) / base
  const standardOverheadUnitCost = Number(standard.overheadCost) / base
  const materialStandardQty = round4(standardMaterialQtyPerUnit * completedQty)
  const laborStandardHours = round4(standardLaborHoursPerUnit * completedQty)
  const materialStandardRate = standardMaterialQtyPerUnit > 0
    ? round4(standardMaterialUnitCost / standardMaterialQtyPerUnit) : 0
  const laborStandardRate = standardLaborHoursPerUnit > 0
    ? round4(standardLaborUnitCost / standardLaborHoursPerUnit) : 0
  const overheadStandardRate = standardLaborHoursPerUnit > 0
    ? round4(standardOverheadUnitCost / standardLaborHoursPerUnit) : 0
  const materialAmount = round2(openingMaterial + actualMaterial)
  const laborAmount = round2(openingLabor + actualLabor)
  const overheadAmount = round2(openingOverhead + actualOverhead)
  const materialQty = round4(actualMaterialQty)
  const laborHours = round4(actualLaborQty)
  const overheadHours = round4(actualOverheadQty || actualLaborQty)

  const materialPrice = materialQty > 0 && materialStandardRate > 0
    ? round2(materialAmount - materialQty * materialStandardRate)
    : round2(materialAmount - standardMaterialUnitCost * completedQty)
  const materialQtyVariance = materialQty > 0 && materialStandardRate > 0
    ? round2((materialQty - materialStandardQty) * materialStandardRate) : 0
  const laborRate = laborHours > 0 && laborStandardRate > 0
    ? round2(laborAmount - laborHours * laborStandardRate)
    : round2(laborAmount - standardLaborUnitCost * completedQty)
  const laborEfficiency = laborHours > 0 && laborStandardRate > 0
    ? round2((laborHours - laborStandardHours) * laborStandardRate) : 0
  const overheadSpending = overheadHours > 0 && overheadStandardRate > 0
    ? round2(overheadAmount - overheadHours * overheadStandardRate)
    : round2(overheadAmount - standardOverheadUnitCost * completedQty)
  const overheadVolume = overheadHours > 0 && overheadStandardRate > 0
    ? round2((overheadHours - laborStandardHours) * overheadStandardRate) : 0

  const variance = (element, type, actualQty, stdQty, actualRate, stdRate, amount, remark) => ({
    id: `cvar_${settlementId}_${type}`,
    settlementId,
    orderId: order.id,
    orderNo: order.orderNo,
    period,
    element,
    varianceType: type,
    varianceTypeLabel: {
      PRICE: '材料价差', QUANTITY: '材料量差', RATE: '工资率差异',
      EFFICIENCY: '人工效率差异', SPENDING: '费用耗费差异', VOLUME: '费用产量差异'
    }[type],
    actualQty: round4(actualQty),
    standardQty: round4(stdQty),
    actualRate: round4(actualRate),
    standardRate: round4(stdRate),
    amount: round2(amount),
    favorable: amount < 0,
    remark
  })

  return [
    variance('MATERIAL', 'PRICE', materialQty, materialStandardQty,
      materialQty > 0 ? materialAmount / materialQty : 0, materialStandardRate,
      materialPrice, '实际材料金额与标准单价比较'),
    variance('MATERIAL', 'QUANTITY', materialQty, materialStandardQty,
      materialStandardRate, materialStandardRate, materialQtyVariance, '实际耗用与标准耗用比较'),
    variance('LABOR', 'RATE', laborHours, laborStandardHours,
      laborHours > 0 ? laborAmount / laborHours : 0, laborStandardRate,
      laborRate, '实际工资率与标准工资率比较'),
    variance('LABOR', 'EFFICIENCY', laborHours, laborStandardHours,
      laborStandardRate, laborStandardRate, laborEfficiency, '实际工时与标准工时比较'),
    variance('OVERHEAD', 'SPENDING', overheadHours, laborStandardHours,
      overheadHours > 0 ? overheadAmount / overheadHours : 0, overheadStandardRate,
      overheadSpending, '实际制造费用与标准分配比较'),
    variance('OVERHEAD', 'VOLUME', overheadHours, laborStandardHours,
      overheadStandardRate, overheadStandardRate, overheadVolume, '实际工时与标准工时分配比较')
  ]
}

/** 成本还原：按已发布标准逐层展开组件标准，未发布标准的组件保留在本层 */
export function restoreStandard({ order, standards, period, quantity }) {
  const material = materialOfCode(order.materialCode)
  const standard = latestStandard(standards, material.id, order.plantId || MOM_COST_PLANTS[0].id,
    period)
  if (!standard) {
    throw new Error(`物料 ${order.materialCode} 在期间 ${period} 没有已发布标准成本，无法成本还原`)
  }
  const base = Number(standard.baseQty) || 1
  const qty = quantity === undefined || quantity === null || quantity === ''
    ? Number(order.qty || 0) : Number(quantity)
  const factor = qty / base
  const lines = []
  function walk(row, level, path, scale) {
    if (path.has(row.id) || level > 20) {
      return
    }
    path.add(row.id)
    for (const line of row.lines || []) {
      if (line.element === 'MATERIAL' && line.componentMaterialId
        && line.costObject !== 'SELF' && line.componentMaterialId !== row.materialId) {
        const child = latestStandard(standards, line.componentMaterialId, row.plantId, row.period)
        if (child) {
          const childBase = Number(child.baseQty) || 1
          walk(child, level + 1, path, scale * Number(line.quantity || 0) / childBase)
          continue
        }
      }
      const lineQty = Number(line.quantity || 0) * scale
      lines.push({
        level,
        materialId: line.componentMaterialId || row.materialId,
        materialCode: line.componentMaterialCode || row.materialCode,
        materialName: line.componentMaterialCode
          ? (materialOfCode(line.componentMaterialCode).name) : row.materialName,
        element: line.element,
        elementLabel: { MATERIAL: '材料成本', LABOR: '人工成本', OVERHEAD: '制造费用' }[line.element],
        quantity: round4(lineQty),
        unitCost: round4(line.rate),
        amount: round2(Number(line.amount || 0) * scale),
        remark: line.remark
      })
    }
    path.delete(row.id)
  }
  walk(standard, 0, new Set(), factor)
  const total = element => round2(lines.filter(item => item.element === element)
    .reduce((sum, item) => sum + item.amount, 0))
  return {
    orderId: order.id,
    orderNo: order.orderNo,
    materialId: material.id,
    materialCode: material.code,
    period,
    quantity: round4(qty),
    unitCost: round4(unitCostOfStandard(standard)),
    totalCost: round2(unitCostOfStandard(standard) * qty),
    materialCost: total('MATERIAL'),
    laborCost: total('LABOR'),
    overheadCost: total('OVERHEAD'),
    standardId: standard.id,
    lines
  }
}
