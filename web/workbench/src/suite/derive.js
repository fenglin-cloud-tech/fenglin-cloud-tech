import { SUITES, UNIT_BY_APP_ID, UNIT_BY_CODE } from '../../../shared/suite-catalog'

// 权益驱动的应用中心裁剪：GET /api/tenants/current/entitlements 返回的 units[]
// 是已安装单元；未安装单元对应的应用入口一律不展示（设计文档 05 T5-5）。
// units 为 null/undefined 表示权益快照不可用，保持原清单避免白屏；
// units 为空数组表示租户当前没有任何已安装单元（如套件全部卸载），入口应全部隐藏。
export function appsAllowedByUnits(apps = [], units = []) {
  const list = Array.isArray(apps) ? apps : []
  if (!Array.isArray(units)) {
    return list
  }
  if (!units.length) {
    return []
  }
  const installed = new Set(units)
  return list.filter(app => {
    const unitCode = UNIT_BY_APP_ID[app?.appId]
    // 目录之外的应用（新单元未登记）不做裁剪，避免误伤
    return !unitCode || installed.has(unitCode)
  })
}

export function partitionAppsByUnits(apps = [], units = []) {
  const list = Array.isArray(apps) ? apps : []
  const visible = appsAllowedByUnits(list, units)
  const visibleIds = new Set(visible.map(app => app.appId))
  return {
    visible,
    hidden: list.filter(app => !visibleIds.has(app.appId))
  }
}

// 权益快照的可用单元：空 units 且 version=0 表示该租户从未计算过权益快照（旧数据/未开通），
// 此时回退为订阅清单；空 units 且 version>0 表示已安装单元被全部卸载，应隐藏全部入口。
export function entitlementUnits(snapshot) {
  if (!snapshot) {
    return null
  }
  const units = Array.isArray(snapshot.units) ? snapshot.units : []
  if (!units.length && !(Number(snapshot.version) > 0)) {
    return null
  }
  return units
}

// 深链守卫：把 /apps/xxx?tab=yyy 映射到单元编码集合。
// 同一路径可能对应多个单元（如 /apps/hcm 对应组织人事，?tab=attendance 对应考勤），
// 命中任一已安装单元即放行；目录中无匹配时返回空集合（不做拦截，避免误伤新应用）。
export function unitCodesForEntry(path, tab) {
  const target = String(path || '')
  const targetTab = tab === undefined || tab === null ? '' : String(tab)
  const result = new Set()
  Object.values(UNIT_BY_CODE).forEach(unit => {
    const raw = String(unit.entryPath || '').split('?')
    if (raw[0] !== target) {
      return
    }
    const unitTab = new URLSearchParams(raw[1] || '').get('tab') || ''
    if (targetTab && unitTab !== targetTab) {
      return
    }
    result.add(unit.unitCode)
  })
  return [...result]
}

// 单元集合反推行业套件：必选单元是安装的最小集合（required=true 不可被排除），
// 覆盖率 ≥90% 才视为该套件的安装单元集；多套件共装时返回全部达标项，
// 首页按覆盖率最高的主套件出 KPI，套装名称则全部展示。
export function rankSuitesByUnits(units = []) {
  if (!Array.isArray(units) || !units.length) {
    return []
  }
  const installed = new Set(units)
  return SUITES.map(suite => {
    const requiredCovered = suite.requiredUnits.filter(code => installed.has(code)).length
    const optionalCovered = suite.optionalUnits.filter(code => installed.has(code)).length
    const total = suite.requiredUnits.length + suite.optionalUnits.length
    return {
      suite,
      requiredCovered,
      requiredTotal: suite.requiredUnits.length,
      covered: requiredCovered + optionalCovered,
      total,
      requiredRatio: suite.requiredUnits.length ? requiredCovered / suite.requiredUnits.length : 0,
      ratio: total ? (requiredCovered + optionalCovered) / total : 0
    }
  }).sort((left, right) => right.requiredRatio - left.requiredRatio || right.ratio - left.ratio)
}

export function resolveInstalledSuites(units = []) {
  return rankSuitesByUnits(units)
    .filter(item => item.requiredCovered > 0 && item.requiredRatio >= 0.9)
    .map(item => item.suite)
}

// 行业首页 KPI：取主套件（必选单元覆盖率最高）的 KPI 模板。
// 没有匹配套件时返回空数组，页面降级为通用工作台，不硬编码任何行业指标。
export function primarySuiteOf(units = []) {
  return resolveInstalledSuites(units)[0] || null
}

export function kpisForUnits(units = [], limit = 6) {
  const primary = primarySuiteOf(units)
  if (!primary) {
    return []
  }
  return primary.kpis.slice(0, limit).map(kpi => ({
    ...kpi,
    suiteCode: primary.suiteCode,
    suiteName: primary.suiteName
  }))
}

export function unitCoverageOf(units = []) {
  const installed = (Array.isArray(units) ? units : []).filter(code => UNIT_BY_CODE[code])
  const appIds = new Set(installed.flatMap(code => UNIT_BY_CODE[code].appIds))
  return {
    unitCount: installed.length,
    appCount: appIds.size,
    suites: resolveInstalledSuites(units).map(suite => ({
      suiteCode: suite.suiteCode,
      suiteName: suite.suiteName,
      industryCode: suite.industryCode
    }))
  }
}
