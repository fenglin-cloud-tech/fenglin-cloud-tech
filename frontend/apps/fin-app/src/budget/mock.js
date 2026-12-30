// 全面预算演示数据与本地传输层：与 /api/fin/budget/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + backend.js 适配
// 说明：ecosystem/contracts/openapi/fin.yaml 目前尚未收录预算端点，
// 这里的路径按 /api/fin/** 的资源风格约定设计，待后端补齐契约后对齐。

import { BUDGET_PERMISSIONS, budgetAlert, executionRate } from './constants'

const PREFIX = '/api/fin/budget'
const AS_OF_DATE = '2026-12-18'
const DEFAULT_ACTOR = '林清'

const round2 = value => Math.round((Number(value) || 0) * 100) / 100

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function linesOf(model) {
  return (model?.templates || []).map(item => ({ ...item }))
}

function createSeed() {
  return {
    asOfDate: AS_OF_DATE,
    year: 2026,
    models: [
      {
        id: 'bdg_2026_opex',
        code: 'BM-2026-OPEX',
        name: '2026 年度经营费用预算',
        year: 2026,
        scope: '集团合并',
        owner: '王倩',
        status: 'ACTIVE',
        dimensionKeys: ['DEPARTMENT', 'PROJECT', 'PERIOD'],
        description: '覆盖集团职能、销售、研发与交付部门的年度经营费用预算，按部门 / 项目 / 期间三维度编制。',
        createdAt: '2026-01-08',
        templates: [
          { id: 'opex_01', accountCode: '6602', accountName: '管理费用-人力成本', department: '财务中心', project: '集团管理平台', period: '2026-Q4', budget: 1860000, occupied: 420000, actual: 1380000, memo: '含年终奖计提' },
          { id: 'opex_02', accountCode: '6601', accountName: '销售费用-市场推广', department: '市场部', project: '云枢品牌升级', period: '2026-Q4', budget: 1240000, occupied: 380000, actual: 860000, memo: '行业峰会与内容投放' },
          { id: 'opex_03', accountCode: '6601', accountName: '销售费用-渠道佣金', department: '销售部', project: '华东大客户', period: '2026-Q4', budget: 980000, occupied: 260000, actual: 640000, memo: '按回款进度计提' },
          { id: 'opex_04', accountCode: '6602', accountName: '管理费用-办公费', department: '行政部', project: '集团管理平台', period: '2026-Q4', budget: 320000, occupied: 60000, actual: 210000, memo: '' },
          { id: 'opex_05', accountCode: '6602', accountName: '管理费用-差旅费', department: '交付中心', project: '智能产线实施', period: '2026-Q4', budget: 460000, occupied: 90000, actual: 320000, memo: '' },
          { id: 'opex_06', accountCode: '6603', accountName: '财务费用-手续费', department: '财务中心', project: '集团管理平台', period: '2026-Q4', budget: 120000, occupied: 0, actual: 68000, memo: '' },
          { id: 'opex_07', accountCode: '6602', accountName: '管理费用-咨询服务', department: '战略投资部', project: '数字化转型咨询', period: '2026-Q4', budget: 760000, occupied: 120000, actual: 520000, memo: '' },
          { id: 'opex_08', accountCode: '6601', accountName: '销售费用-客户成功', department: '客户成功部', project: '客户续约计划', period: '2026-Q4', budget: 540000, occupied: 150000, actual: 360000, memo: '' },
          { id: 'opex_09', accountCode: '6602', accountName: '管理费用-房租物业', department: '行政部', project: '上海总部', period: '2026-Q4', budget: 900000, occupied: 0, actual: 675000, memo: '按季度摊销' },
          { id: 'opex_10', accountCode: '6602', accountName: '管理费用-研发工具', department: '研发中心', project: '云枢平台研发', period: '2026-Q4', budget: 680000, occupied: 80000, actual: 540000, memo: '' },
          { id: 'opex_11', accountCode: '6401', accountName: '主营业务成本-交付', department: '交付中心', project: '智能产线实施', period: '2026-Q4', budget: 1520000, occupied: 300000, actual: 980000, memo: '' },
          { id: 'opex_12', accountCode: '6601', accountName: '销售费用-招投标', department: '销售部', project: '华东大客户', period: '2026-Q4', budget: 180000, occupied: 20000, actual: 140000, memo: '' },
          { id: 'opex_13', accountCode: '6602', accountName: '管理费用-培训', department: '人力资源部', project: '人才发展', period: '2026-Q4', budget: 260000, occupied: 40000, actual: 180000, memo: '' },
          { id: 'opex_14', accountCode: '6602', accountName: '管理费用-审计法务', department: '财务中心', project: '集团管理平台', period: '2026-Q4', budget: 340000, occupied: 60000, actual: 240000, memo: '' },
          { id: 'opex_15', accountCode: '6601', accountName: '销售费用-展会', department: '市场部', project: '云枢品牌升级', period: '2026-Q4', budget: 420000, occupied: 160000, actual: 240000, memo: '' },
          { id: 'opex_16', accountCode: '6602', accountName: '管理费用-信息化', department: '研发中心', project: '云枢平台研发', period: '2026-Q4', budget: 380000, occupied: 40000, actual: 300000, memo: '' }
        ],
        versions: [
          {
            id: 'bdv_opex_v3',
            no: 'V3',
            name: '2026 Q4 调整版',
            status: 'LOCKED',
            factor: 1,
            execFactor: 1,
            isCurrent: true,
            createdBy: '王倩',
            createdAt: '2026-10-06',
            submittedAt: '2026-10-08 10:20',
            approvedBy: '林清',
            approvedAt: '2026-10-09 09:40',
            lockedAt: '2026-10-10 14:10',
            note: 'Q4 组织调整后重新核定部门费用，已锁定作为执行基线。'
          },
          {
            id: 'bdv_opex_v4',
            no: 'V4',
            name: '2026 年末滚动版',
            status: 'SUBMITTED',
            factor: 1.04,
            execFactor: 0.62,
            isCurrent: false,
            createdBy: '王倩',
            createdAt: '2026-12-05',
            submittedAt: '2026-12-12 16:30',
            note: '根据 Q4 实际执行情况滚动调整，补充客户成功与研发工具投入。'
          },
          {
            id: 'bdv_opex_v5',
            no: 'V5',
            name: '2027 年度预算草案',
            status: 'DRAFT',
            factor: 1.08,
            execFactor: 0,
            isCurrent: false,
            createdBy: '林清',
            createdAt: '2026-12-15',
            note: '2027 年度预算草案，待部门确认后提交审批。'
          }
        ]
      },
      {
        id: 'bdg_2026_capex',
        code: 'BM-2026-CAPEX',
        name: '2026 年度资本性支出预算',
        year: 2026,
        scope: '集团合并',
        owner: '孙浩',
        status: 'ACTIVE',
        dimensionKeys: ['DEPARTMENT', 'PROJECT', 'PERIOD'],
        description: '服务器、办公设备、软件许可与园区改造等资本性支出预算，按项目归集。',
        createdAt: '2026-01-12',
        templates: [
          { id: 'capex_01', accountCode: '1601', accountName: '固定资产-服务器', department: '研发中心', project: '云枢平台研发', period: '2026-Q4', budget: 2400000, occupied: 600000, actual: 1500000, memo: '' },
          { id: 'capex_02', accountCode: '1601', accountName: '固定资产-办公设备', department: '行政部', project: '上海总部', period: '2026-Q4', budget: 360000, occupied: 0, actual: 280000, memo: '' },
          { id: 'capex_03', accountCode: '1601', accountName: '固定资产-测试设备', department: '交付中心', project: '智能产线实施', period: '2026-Q4', budget: 720000, occupied: 120000, actual: 480000, memo: '' },
          { id: 'capex_04', accountCode: '1701', accountName: '无形资产-软件许可', department: '研发中心', project: '云枢平台研发', period: '2026-Q4', budget: 960000, occupied: 240000, actual: 600000, memo: '' },
          { id: 'capex_05', accountCode: '1601', accountName: '固定资产-车辆', department: '销售部', project: '华东大客户', period: '2026-Q4', budget: 480000, occupied: 0, actual: 360000, memo: '' },
          { id: 'capex_06', accountCode: '1601', accountName: '固定资产-厂房改造', department: '行政部', project: '苏州园区', period: '2026-Q4', budget: 1200000, occupied: 300000, actual: 840000, memo: '' },
          { id: 'capex_07', accountCode: '1701', accountName: '无形资产-专利', department: '战略投资部', project: '数字化转型咨询', period: '2026-Q4', budget: 300000, occupied: 0, actual: 180000, memo: '' },
          { id: 'capex_08', accountCode: '1601', accountName: '固定资产-网络设备', department: '研发中心', project: '上海总部', period: '2026-Q4', budget: 260000, occupied: 40000, actual: 200000, memo: '' }
        ],
        versions: [
          {
            id: 'bdv_capex_v2',
            no: 'V2',
            name: '2026 Q4 执行版',
            status: 'LOCKED',
            factor: 1,
            execFactor: 1,
            isCurrent: true,
            createdBy: '孙浩',
            createdAt: '2026-09-28',
            submittedAt: '2026-09-30 11:10',
            approvedBy: '林清',
            approvedAt: '2026-10-08 15:20',
            lockedAt: '2026-10-08 15:30',
            note: 'Q4 资本性支出执行版，已锁定。'
          },
          {
            id: 'bdv_capex_v3',
            no: 'V3',
            name: '2027 年度资本预算草案',
            status: 'DRAFT',
            factor: 1.12,
            execFactor: 0,
            isCurrent: false,
            createdBy: '林清',
            createdAt: '2026-12-16',
            note: '2027 年度资本预算草案，机房扩容与测试设备投入待评审。'
          }
        ]
      },
      {
        id: 'bdg_2026_mkt',
        code: 'BM-2026-MKT',
        name: '2026 年度市场品牌预算',
        year: 2026,
        scope: '品牌与市场中心',
        owner: '朱峰',
        status: 'ACTIVE',
        dimensionKeys: ['DEPARTMENT', 'PROJECT', 'PERIOD'],
        description: '品牌活动、行业峰会、内容营销与渠道推广预算，按项目与期间编制。',
        createdAt: '2026-02-03',
        templates: [
          { id: 'mkt_01', accountCode: '6601', accountName: '销售费用-品牌活动', department: '市场部', project: '云枢品牌升级', period: '2026-Q4', budget: 880000, occupied: 240000, actual: 560000, memo: '' },
          { id: 'mkt_02', accountCode: '6601', accountName: '销售费用-行业峰会', department: '市场部', project: '华东大客户', period: '2026-Q4', budget: 640000, occupied: 180000, actual: 420000, memo: '' },
          { id: 'mkt_03', accountCode: '6601', accountName: '销售费用-内容营销', department: '市场部', project: '云枢品牌升级', period: '2026-Q4', budget: 360000, occupied: 80000, actual: 240000, memo: '' },
          { id: 'mkt_04', accountCode: '6601', accountName: '销售费用-渠道推广', department: '销售部', project: '华南渠道拓展', period: '2026-Q4', budget: 520000, occupied: 120000, actual: 380000, memo: '' },
          { id: 'mkt_05', accountCode: '6601', accountName: '销售费用-客户活动', department: '客户成功部', project: '客户续约计划', period: '2026-Q4', budget: 280000, occupied: 60000, actual: 190000, memo: '' },
          { id: 'mkt_06', accountCode: '6601', accountName: '销售费用-市场调研', department: '战略投资部', project: '数字化转型咨询', period: '2026-Q4', budget: 200000, occupied: 40000, actual: 120000, memo: '' }
        ],
        versions: [
          {
            id: 'bdv_mkt_v1',
            no: 'V1',
            name: '2026 年度市场预算',
            status: 'LOCKED',
            factor: 1,
            execFactor: 0.82,
            isCurrent: true,
            createdBy: '朱峰',
            createdAt: '2026-02-05',
            submittedAt: '2026-02-08 09:50',
            approvedBy: '林清',
            approvedAt: '2026-02-09 14:00',
            lockedAt: '2026-02-09 14:20',
            note: '年度市场预算基线。'
          },
          {
            id: 'bdv_mkt_v2',
            no: 'V2',
            name: '2026 年末品牌加投',
            status: 'APPROVED',
            factor: 1.06,
            execFactor: 0.35,
            isCurrent: false,
            createdBy: '朱峰',
            createdAt: '2026-12-01',
            submittedAt: '2026-12-08 10:30',
            approvedBy: '林清',
            approvedAt: '2026-12-11 16:10',
            note: '年末品牌加投已批准，待锁定后执行。'
          },
          {
            id: 'bdv_mkt_v3',
            no: 'V3',
            name: '2026 年末渠道返利',
            status: 'REJECTED',
            factor: 1.1,
            execFactor: 0,
            isCurrent: false,
            createdBy: '朱峰',
            createdAt: '2026-12-09',
            submittedAt: '2026-12-10 09:00',
            rejectReason: '渠道返利缺少合同依据，且未纳入年度预算总额，请补充后重新提交。',
            note: '渠道返利专项预算。'
          }
        ]
      },
      {
        id: 'bdg_2025_opex',
        code: 'BM-2025-OPEX',
        name: '2025 年度经营费用预算',
        year: 2025,
        scope: '集团合并',
        owner: '王倩',
        status: 'ARCHIVED',
        dimensionKeys: ['DEPARTMENT', 'PROJECT', 'PERIOD'],
        description: '2025 年度经营费用预算，已归档留痕，仅供对比查询。',
        createdAt: '2025-01-06',
        templates: [
          { id: 'old_01', accountCode: '6602', accountName: '管理费用-人力成本', department: '财务中心', project: '集团管理平台', period: '2025-Q4', budget: 1620000, occupied: 0, actual: 1580000, memo: '' },
          { id: 'old_02', accountCode: '6601', accountName: '销售费用-市场推广', department: '市场部', project: '云枢品牌升级', period: '2025-Q4', budget: 980000, occupied: 0, actual: 960000, memo: '' },
          { id: 'old_03', accountCode: '6602', accountName: '管理费用-房租物业', department: '行政部', project: '上海总部', period: '2025-Q4', budget: 860000, occupied: 0, actual: 860000, memo: '' }
        ],
        versions: [
          {
            id: 'bdv_2025_v4',
            no: 'V4',
            name: '2025 年度决算版',
            status: 'LOCKED',
            factor: 1,
            execFactor: 1,
            isCurrent: true,
            createdBy: '王倩',
            createdAt: '2025-01-10',
            submittedAt: '2025-01-12 09:00',
            approvedBy: '林清',
            approvedAt: '2025-01-13 10:00',
            lockedAt: '2025-01-13 10:30',
            note: '已归档，仅供历史对比。'
          }
        ]
      }
    ]
  }
}

export function createBudgetMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function modelById(id) {
    const model = state.models.find(item => item.id === id || item.code === id)
    if (!model) {
      throw fail(404, 'FL404201', '预算模型不存在')
    }
    return model
  }

  function versionById(id) {
    for (const model of state.models) {
      const version = model.versions.find(item => item.id === id || item.no === id)
      if (version) {
        return { model, version }
      }
    }
    throw fail(404, 'FL404202', '预算版本不存在')
  }

  function buildLines(model, version) {
    const overrides = version.overrides || {}
    return (model.templates || []).map(template => {
      const budget = round2(overrides[template.id] !== undefined
        ? overrides[template.id]
        : template.budget * version.factor)
      const occupied = round2(template.occupied * (version.execFactor || 0))
      const actual = round2(template.actual * (version.execFactor || 0))
      const available = round2(budget - occupied - actual)
      const line = {
        id: `${version.id}_${template.id}`,
        templateId: template.id,
        accountCode: template.accountCode,
        accountName: template.accountName,
        department: template.department,
        project: template.project,
        period: template.period,
        memo: template.memo || '',
        budget,
        occupied,
        actual,
        available
      }
      const alert = budgetAlert(line)
      return { ...line, rate: executionRate(line), alert }
    })
  }

  function totalsOf(lines) {
    const budget = round2(lines.reduce((sum, item) => sum + item.budget, 0))
    const occupied = round2(lines.reduce((sum, item) => sum + item.occupied, 0))
    const actual = round2(lines.reduce((sum, item) => sum + item.actual, 0))
    const used = round2(occupied + actual)
    return {
      budget,
      occupied,
      actual,
      used,
      available: round2(budget - used),
      rate: budget > 0 ? used / budget : 0
    }
  }

  function byDepartment(lines) {
    const groups = new Map()
    lines.forEach(line => {
      const key = line.department || '未分配部门'
      const current = groups.get(key) || {
        key,
        label: key,
        budget: 0,
        occupied: 0,
        actual: 0,
        used: 0,
        lineCount: 0
      }
      current.budget = round2(current.budget + line.budget)
      current.occupied = round2(current.occupied + line.occupied)
      current.actual = round2(current.actual + line.actual)
      current.used = round2(current.used + line.occupied + line.actual)
      current.lineCount += 1
      groups.set(key, current)
    })
    return [...groups.values()]
      .map(item => ({
        ...item,
        available: round2(item.budget - item.used),
        rate: item.budget > 0 ? item.used / item.budget : 0,
        alert: budgetAlert(item)
      }))
      .sort((a, b) => b.budget - a.budget)
  }

  function alertsOf(model, version, lines) {
    return lines
      .filter(line => line.alert.key !== 'normal')
      .map(line => ({
        modelId: model.id,
        modelName: model.name,
        versionId: version.id,
        versionNo: version.no,
        lineId: line.id,
        title: `${line.department} · ${line.accountName}`,
        detail: `预算 ${line.budget.toFixed(2)} 元，已占用 ${line.occupied.toFixed(2)} 元，实际 ${line.actual.toFixed(2)} 元`,
        level: line.alert.key,
        tone: line.alert.tone,
        rate: line.rate,
        budget: line.budget,
        used: round2(line.occupied + line.actual),
        project: line.project
      }))
      .sort((a, b) => b.rate - a.rate)
  }

  function checksOf(model, version, lines, totals) {
    const exceeded = lines.filter(line => line.alert.key === 'exceeded')
    const warning = lines.filter(line => line.alert.key === 'warning')
    const incomplete = lines.filter(line => !line.department || !line.project || !line.period)
    const zeroBudget = lines.filter(line => line.budget <= 0)
    const sumBudget = round2(lines.reduce((sum, line) => sum + line.budget, 0))
    const checks = []

    checks.push({
      id: 'chk_total',
      rule: '预算总额校验',
      level: version.status === 'DRAFT' && totals.budget <= 0 ? 'BLOCK' : 'PASS',
      title: '预算总额校验',
      detail: totals.budget > 0
        ? `版本总额 ${totals.budget.toFixed(2)} 元，与明细合计 ${sumBudget.toFixed(2)} 元一致`
        : '预算总额为零，无法提交审批',
      target: totals.budget.toFixed(2),
      value: sumBudget.toFixed(2),
      source: '提交校验'
    })

    checks.push({
      id: 'chk_exec',
      rule: '执行率预警',
      level: exceeded.length ? 'BLOCK' : (warning.length ? 'WARN' : 'PASS'),
      title: '执行率预警',
      detail: exceeded.length
        ? `${exceeded.length} 条预算已超支，最高执行率 ${(Math.max(...exceeded.map(item => item.rate)) * 100).toFixed(1)}%，需调整预算或压缩支出`
        : (warning.length
          ? `${warning.length} 条预算执行率超过 90%，接近预算上限`
          : '所有预算条目执行率均低于 90%'),
      target: '执行率 ≤ 90%',
      value: totals.budget > 0 ? `${(totals.rate * 100).toFixed(1)}%` : '0.0%',
      source: '执行校验'
    })

    checks.push({
      id: 'chk_dimension',
      rule: '维度完整性校验',
      level: incomplete.length ? 'WARN' : 'PASS',
      title: '维度完整性校验',
      detail: incomplete.length
        ? `${incomplete.length} 条预算缺少部门 / 项目 / 期间维度，占用与执行无法归集`
        : `${lines.length} 条预算均填写部门、项目与期间维度`,
      target: `${lines.length} 条`,
      value: `${lines.length - incomplete.length} 条完整`,
      source: '编制校验'
    })

    checks.push({
      id: 'chk_zero',
      rule: '零预算条目校验',
      level: zeroBudget.length ? 'WARN' : 'PASS',
      title: '零预算条目校验',
      detail: zeroBudget.length
        ? `${zeroBudget.length} 条预算金额为零，请确认是否需要保留`
        : '不存在零预算条目',
      target: '0 条',
      value: `${zeroBudget.length} 条`,
      source: '编制校验'
    })

    checks.push({
      id: 'chk_note',
      rule: '编制说明校验',
      level: version.note ? 'PASS' : 'WARN',
      title: '编制说明校验',
      detail: version.note ? '版本已填写编制说明，可供审批人追溯调整依据' : '版本未填写编制说明',
      target: '已填写',
      value: version.note ? '已填写' : '未填写',
      source: '提交校验'
    })

    return checks
  }

  function summaryOf(model, version) {
    const lines = buildLines(model, version)
    const totals = totalsOf(lines)
    return {
      ...version,
      modelId: model.id,
      modelCode: model.code,
      modelName: model.name,
      year: model.year,
      scope: model.scope,
      dimensionKeys: model.dimensionKeys,
      totals,
      executionRate: totals.rate,
      alertCount: alertsOf(model, version, lines).length
    }
  }

  function timelineOf(model, version, lines) {
    const items = [
      {
        at: `${version.createdAt} 09:00`,
        title: `创建 ${version.no}「${version.name}」`,
        by: version.createdBy,
        note: `初始编制金额 ${totalsOf(lines).budget.toFixed(2)} 元`
      }
    ]
    if (version.submittedAt) {
      items.push({
        at: version.submittedAt,
        title: '提交审批',
        by: version.createdBy,
        note: '已通过预算检查，进入审批流程'
      })
    }
    if (version.rejectReason) {
      items.push({
        at: `${version.createdAt} 17:30`,
        title: '审批驳回',
        by: version.approvedBy || '林清',
        note: version.rejectReason
      })
    }
    if (version.approvedAt) {
      items.push({
        at: version.approvedAt,
        title: '审批通过',
        by: version.approvedBy,
        note: '版本金额与编制口径已确认'
      })
    }
    if (version.lockedAt) {
      items.push({
        at: version.lockedAt,
        title: '版本锁定',
        by: version.approvedBy,
        note: '锁定后编制数据不可修改，可作为执行与控制基线'
      })
    }
    return items
  }

  function versionDetail(id) {
    const { model, version } = versionById(id)
    const lines = buildLines(model, version)
    const totals = totalsOf(lines)
    const alerts = alertsOf(model, version, lines)
    const checks = checksOf(model, version, lines, totals)
    return {
      version: {
        ...version,
        modelId: model.id,
        modelCode: model.code,
        modelName: model.name,
        year: model.year,
        scope: model.scope,
        dimensionKeys: model.dimensionKeys,
        totals,
        executionRate: totals.rate,
        alertCount: alerts.length
      },
      model: {
        id: model.id,
        code: model.code,
        name: model.name,
        year: model.year,
        scope: model.scope,
        owner: model.owner,
        status: model.status,
        dimensionKeys: model.dimensionKeys,
        description: model.description
      },
      lines,
      totals,
      variance: {
        byDimension: byDepartment(lines),
        alerts,
        summary: {
          budget: totals.budget,
          used: totals.used,
          available: totals.available,
          rate: totals.rate,
          alertCount: alerts.length,
          exceededCount: alerts.filter(item => item.level === 'exceeded').length,
          warningCount: alerts.filter(item => item.level === 'warning').length
        }
      },
      checks,
      timeline: timelineOf(model, version, lines)
    }
  }

  function modelDetail(id) {
    const model = modelById(id)
    const versions = model.versions.map(version => summaryOf(model, version))
    return {
      model: {
        id: model.id,
        code: model.code,
        name: model.name,
        year: model.year,
        scope: model.scope,
        owner: model.owner,
        status: model.status,
        dimensionKeys: model.dimensionKeys,
        description: model.description,
        createdAt: model.createdAt
      },
      versions,
      currentVersionId: model.versions.find(version => version.isCurrent)?.id || ''
    }
  }

  function dashboardPayload() {
    const activeModels = state.models.filter(model => model.status !== 'ARCHIVED')
    const latest = activeModels
      .map(model => {
        const version = model.versions.find(item => item.isCurrent) || model.versions[0]
        return { model, version }
      })
      .filter(item => item.version)
    const lines = latest.flatMap(({ model, version }) => buildLines(model, version))
    const totals = totalsOf(lines)
    const alerts = latest
      .flatMap(({ model, version }) => alertsOf(model, version, buildLines(model, version)))
      .sort((a, b) => b.rate - a.rate)
    const currentChecks = latest
      .flatMap(({ model, version }) => {
        const versionLines = buildLines(model, version)
        return checksOf(model, version, versionLines, totalsOf(versionLines))
      })
      .filter(item => item.level !== 'PASS')
    const pendingApproval = state.models.reduce((sum, model) =>
      sum + model.versions.filter(version => version.status === 'SUBMITTED').length, 0)
    const versionCount = state.models.reduce((sum, model) => sum + model.versions.length, 0)
    return {
      asOfDate,
      year: state.year,
      currency: 'CNY',
      kpis: {
        totalBudget: totals.budget,
        occupied: totals.occupied,
        actual: totals.actual,
        available: totals.available,
        executionRate: totals.rate,
        warningCount: alerts.filter(item => item.level === 'warning').length,
        exceededCount: alerts.filter(item => item.level === 'exceeded').length,
        pendingApproval,
        modelCount: activeModels.length,
        versionCount
      },
      models: activeModels.map(model => {
        const current = model.versions.find(item => item.isCurrent) || model.versions[0]
        const summary = current ? summaryOf(model, current) : null
        return {
          id: model.id,
          code: model.code,
          name: model.name,
          year: model.year,
          scope: model.scope,
          owner: model.owner,
          status: model.status,
          currentVersionId: current?.id || '',
          currentVersionNo: current?.no || '',
          currentStatus: current?.status || 'DRAFT',
          totals: summary?.totals || null
        }
      }),
      alerts: alerts.slice(0, 6),
      checks: currentChecks.slice(0, 5),
      trend: [
        { month: '2026-07', budget: 7680000, actual: 6120000 },
        { month: '2026-08', budget: 7860000, actual: 6450000 },
        { month: '2026-09', budget: 8040000, actual: 6890000 },
        { month: '2026-10', budget: 8260000, actual: 7180000 },
        { month: '2026-11', budget: 8420000, actual: 7490000 },
        { month: '2026-12', budget: totals.budget, actual: totals.used }
      ]
    }
  }

  async function handle(path, { method = 'GET', body, actor } = {}) {
    if (latency) {
      await new Promise(resolve => setTimeout(resolve, latency))
    }
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()

    if (pathname === `${PREFIX}/dashboard` && verb === 'GET') {
      return dashboardPayload()
    }

    if (pathname === `${PREFIX}/models` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let models = state.models.map(model => modelDetail(model.id))
      if (keyword) {
        models = models.filter(item =>
          `${item.model.code} ${item.model.name} ${item.model.scope} ${item.model.owner}`
            .toLowerCase().includes(keyword))
      }
      if (query.status && query.status !== 'ALL') {
        models = models.filter(item => item.model.status === query.status)
      }
      if (query.year) {
        models = models.filter(item => String(item.model.year) === String(query.year))
      }
      models.sort((a, b) => (a.model.year === b.model.year
        ? a.model.code.localeCompare(b.model.code)
        : b.model.year - a.model.year))
      const items = models.map(item => {
        const current = item.versions.find(version => version.id === item.currentVersionId)
          || item.versions[item.versions.length - 1]
        return {
          ...item.model,
          versionCount: item.versions.length,
          currentVersionId: current?.id || '',
          currentVersionNo: current?.no || '',
          currentStatus: current?.status || 'DRAFT',
          totals: current?.totals || null
        }
      })
      return {
        items,
        total: items.length,
        summary: {
          modelCount: items.length,
          versionCount: items.reduce((sum, item) => sum + item.versionCount, 0),
          pendingApproval: itemVersions().filter(version => version.status === 'SUBMITTED').length,
          totalBudget: round2(items.reduce((sum, item) => sum + (item.totals?.budget || 0), 0))
        }
      }
    }

    const modelMatch = pathname.match(/^\/api\/fin\/budget\/models\/([^/]+)$/)
    if (modelMatch && verb === 'GET') {
      return modelDetail(modelMatch[1])
    }

    if (pathname === `${PREFIX}/versions` && verb === 'GET') {
      let versions = itemVersions()
      if (query.modelId) {
        versions = versions.filter(item => item.modelId === query.modelId)
      }
      if (query.status && query.status !== 'ALL') {
        versions = versions.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        versions = versions.filter(item =>
          `${item.no} ${item.name} ${item.modelName}`.toLowerCase().includes(keyword))
      }
      return { items: versions, total: versions.length }
    }

    const versionMatch = pathname.match(/^\/api\/fin\/budget\/versions\/([^/]+)$/)
    if (versionMatch && verb === 'GET') {
      return versionDetail(versionMatch[1])
    }

    const linesMatch = pathname.match(/^\/api\/fin\/budget\/versions\/([^/]+)\/lines$/)
    if (linesMatch && verb === 'PUT') {
      const { model, version } = versionById(linesMatch[1])
      if (!['DRAFT', 'REJECTED'].includes(version.status)) {
        throw fail(409, 'FL409201', `版本「${version.no}」当前状态为${versionStatusText(version.status)}，仅编制中或已驳回版本可修改预算`)
      }
      const payloadLines = Array.isArray(body?.lines) ? body.lines : []
      if (!payloadLines.length) {
        throw fail(400, 'FL400201', '请至少保留一条预算明细')
      }
      const overrides = { ...(version.overrides || {}) }
      payloadLines.forEach((line, index) => {
        const template = model.templates.find(item => item.id === (line.templateId || line.id))
        if (!template) {
          throw fail(400, 'FL400202', `第 ${index + 1} 条预算明细不存在`)
        }
        const amount = round2(line.budget)
        if (amount < 0) {
          throw fail(400, 'FL400203', `第 ${index + 1} 条预算金额不能为负数`)
        }
        overrides[template.id] = amount
      })
      version.overrides = overrides
      version.updatedBy = actor || DEFAULT_ACTOR
      version.updatedAt = `${asOfDate} 10:00`
      return versionDetail(version.id)
    }

    const actionMatch = pathname.match(/^\/api\/fin\/budget\/versions\/([^/]+)\/(submit|approve|reject|lock)$/)
    if (actionMatch && verb === 'POST') {
      const { model, version } = versionById(actionMatch[1])
      const action = actionMatch[2]
      const { lines } = versionDetail(version.id)
      const totals = totalsOf(lines)
      const checks = checksOf(model, version, lines, totals)
      const blocks = checks.filter(item => item.level === 'BLOCK')
      const currentActor = actor || DEFAULT_ACTOR

      if (action === 'submit') {
        if (!['DRAFT', 'REJECTED'].includes(version.status)) {
          throw fail(409, 'FL409202', `版本「${version.no}」当前状态为${versionStatusText(version.status)}，不可提交审批`)
        }
        if (blocks.length) {
          throw fail(409, 'FL409203', `预算检查存在 ${blocks.length} 项阻断：${blocks.map(item => item.detail).join('；')}`)
        }
        version.status = 'SUBMITTED'
        version.submittedAt = `${asOfDate} 15:20`
        version.submittedBy = currentActor
        version.rejectReason = ''
        return versionDetail(version.id)
      }

      if (action === 'approve') {
        if (version.status !== 'SUBMITTED') {
          throw fail(409, 'FL409204', '仅待审批版本可审批')
        }
        if (version.createdBy === currentActor || version.submittedBy === currentActor) {
          throw fail(403, 'FL403201', '审批分离：编制人不可审批本人编制的预算版本')
        }
        version.status = 'APPROVED'
        version.approvedBy = currentActor
        version.approvedAt = `${asOfDate} 16:40`
        return versionDetail(version.id)
      }

      if (action === 'reject') {
        if (version.status !== 'SUBMITTED') {
          throw fail(409, 'FL409205', '仅待审批版本可驳回')
        }
        const comment = String(body?.comment || '').trim()
        if (!comment) {
          throw fail(400, 'FL400204', '驳回预算版本必须填写驳回原因')
        }
        version.status = 'REJECTED'
        version.approvedBy = currentActor
        version.rejectedAt = `${asOfDate} 16:45`
        version.rejectReason = comment
        return versionDetail(version.id)
      }

      if (version.status !== 'APPROVED') {
        throw fail(409, 'FL409206', '仅已批准版本可锁定')
      }
      version.status = 'LOCKED'
      version.lockedAt = `${asOfDate} 17:10`
      version.lockedBy = currentActor
      model.versions.forEach(item => {
        item.isCurrent = item.id === version.id
      })
      return versionDetail(version.id)
    }

    const varianceMatch = pathname.match(/^\/api\/fin\/budget\/versions\/([^/]+)\/variance$/)
    if (varianceMatch && verb === 'GET') {
      return versionDetail(varianceMatch[1]).variance
    }

    const checksMatch = pathname.match(/^\/api\/fin\/budget\/versions\/([^/]+)\/checks$/)
    if (checksMatch && verb === 'GET') {
      return { items: versionDetail(checksMatch[1]).checks }
    }

    throw fail(404, 'FL404203', `未实现的预算接口：${verb} ${pathname}`)
  }

  function versionStatusText(status) {
    const map = {
      DRAFT: '编制中',
      SUBMITTED: '待审批',
      APPROVED: '已批准',
      LOCKED: '已锁定',
      REJECTED: '已驳回'
    }
    return map[status] || status
  }

  function itemVersions() {
    return state.models.flatMap(model => model.versions.map(version => {
      const summary = summaryOf(model, version)
      return {
        id: version.id,
        no: version.no,
        name: version.name,
        status: version.status,
        modelId: model.id,
        modelCode: model.code,
        modelName: model.name,
        year: model.year,
        scope: model.scope,
        isCurrent: Boolean(version.isCurrent),
        createdAt: version.createdAt,
        submittedAt: version.submittedAt || '',
        approvedBy: version.approvedBy || '',
        approvedAt: version.approvedAt || '',
        lockedAt: version.lockedAt || '',
        rejectReason: version.rejectReason || '',
        createdBy: version.createdBy,
        totals: summary.totals,
        alertCount: summary.alertCount
      }
    }))
  }

  return {
    handles(path) {
      return String(path || '').startsWith(PREFIX)
    },
    handle,
    state,
    permissions: BUDGET_PERMISSIONS
  }
}

export { BUDGET_PERMISSIONS }
