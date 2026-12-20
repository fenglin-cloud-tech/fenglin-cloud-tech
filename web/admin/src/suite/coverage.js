import { PLATFORM_UNIT_TOTAL, DOMAIN_LABELS, UNIT_BY_CODE } from '../../../shared/suite-catalog'

// 覆盖度口径：套件包含的单元数 / 平台单元目录总数（47 个通用 + 14 个行业垂直 = 61）；
// 数据来自 GET /api/admin/suites/{suiteCode} 的 units[]，不在前端另造字段。
export function coverageOfSuite(detail) {
  const units = Array.isArray(detail?.units) ? detail.units : []
  const requiredCount = units.filter(unit => unit.required).length
  const appIds = [...new Set(units.flatMap(unit => unit.appIds || []))]
  const domains = [...new Set(units.map(unit => UNIT_BY_CODE[unit.unitCode]?.domain).filter(Boolean))]
  return {
    unitCount: units.length,
    requiredCount,
    optionalCount: units.length - requiredCount,
    appCount: appIds.length,
    appIds,
    domains: domains.map(code => ({ code, label: DOMAIN_LABELS[code] || code })),
    domainCount: domains.length,
    coveragePercent: Math.round((units.length / PLATFORM_UNIT_TOTAL) * 100),
    missingUnitCount: Math.max(0, PLATFORM_UNIT_TOTAL - units.length)
  }
}

// 资源汇总：详情接口返回的清单数组（04 §2.1.2）按类目计数，用于目录页速览
export function resourceSummaryOfSuite(detail) {
  return [
    { key: 'menus', label: '菜单入口', count: (detail?.menus || []).length },
    { key: 'roles', label: '角色模板', count: (detail?.roles || []).length },
    { key: 'kpis', label: 'KPI 模板', count: (detail?.kpis || []).length },
    { key: 'masterData', label: '预置主数据', count: (detail?.masterData || []).length },
    { key: 'sampleDocuments', label: '示例单据', count: (detail?.sampleDocuments || []).length },
    { key: 'featureFlags', label: '功能开关', count: (detail?.featureFlags || []).length }
  ]
}

export function unitRowsWithConfig(detail) {
  const units = Array.isArray(detail?.units) ? detail.units : []
  return units.map(unit => {
    const catalogUnit = UNIT_BY_CODE[unit.unitCode] || {}
    return {
      ...unit,
      name: unit.name || catalogUnit.name || unit.unitCode,
      domain: catalogUnit.domain || '—',
      domainLabel: DOMAIN_LABELS[catalogUnit.domain] || catalogUnit.domain || '—',
      configEntries: Object.entries(unit.config || {})
    }
  })
}
