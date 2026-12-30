import { describe, expect, it } from 'vitest'
import { SUITES, UNITS } from '../../../shared/suite-catalog'
import {
  appsAllowedByUnits,
  entitlementUnits,
  kpisForUnits,
  partitionAppsByUnits,
  resolveInstalledSuites,
  unitCoverageOf
} from '../suite/derive'

const MFG = SUITES.find(suite => suite.suiteCode === 'manufacturing')
const RETAIL = SUITES.find(suite => suite.suiteCode === 'retail-chain')
// 内容包里 manufacturing 与 process-manufacturing 的必选单元完全一致（25 个核心单元），
// 因此「只装必选」时无法唯一识别，只有装完整套件（含可选单元）才落到 manufacturing。
const MFG_FULL = [...MFG.requiredUnits, ...MFG.optionalUnits]
const RETAIL_FULL = [...RETAIL.requiredUnits, ...RETAIL.optionalUnits]

const APPS = [
  { appId: 'fl-exp', name: '费用报销' },
  { appId: 'fl-hcm', name: '组织人事' },
  { appId: 'fl-crm', name: '客户 360' },
  { appId: 'fl-scm', name: '供应商管理' },
  { appId: 'fl-bi-dashboard', name: '经营分析驾驶舱' },
  { appId: 'fl-custom-app', name: '目录外应用' }
]

describe('按已安装单元裁剪应用中心', () => {
  it('未安装单元的应用入口被隐藏', () => {
    const units = ['P0-1', 'P0-2']
    const visible = appsAllowedByUnits(APPS, units).map(app => app.appId)
    expect(visible).toEqual(['fl-exp', 'fl-hcm', 'fl-custom-app'])
  })

  it('设计口径与工作台清单口径的应用 ID 都能映射到单元', () => {
    const units = ['P1-7', 'P1-18']
    const visible = appsAllowedByUnits(APPS, units).map(app => app.appId)
    expect(visible).toContain('fl-scm')
    expect(visible).toContain('fl-bi-dashboard')
    expect(visible).not.toContain('fl-crm')
  })

  it('目录之外的应用不被误伤，权益快照不可用时保持原清单', () => {
    // 快照缺失（null/undefined）→ 不裁剪，避免白屏；空数组 → 已装单元被全部卸载，入口全隐藏
    expect(appsAllowedByUnits(APPS, null).map(app => app.appId)).toEqual(APPS.map(app => app.appId))
    expect(appsAllowedByUnits(APPS, undefined).map(app => app.appId)).toEqual(APPS.map(app => app.appId))
    expect(appsAllowedByUnits(APPS, [])).toEqual([])
    const partition = partitionAppsByUnits(APPS, ['P0-1'])
    expect(partition.hidden.map(app => app.appId)).toEqual(['fl-hcm', 'fl-crm', 'fl-scm', 'fl-bi-dashboard'])
    expect(partition.visible.map(app => app.appId)).toEqual(['fl-exp', 'fl-custom-app'])
  })

  it('空 units 快照按版本区分「未计算」与「全部卸载」', () => {
    expect(entitlementUnits(null)).toBeNull()
    expect(entitlementUnits({ units: [], version: 0 })).toBeNull()
    expect(entitlementUnits({ units: [], version: 3 })).toEqual([])
    expect(entitlementUnits({ units: ['P0-1'], version: 1 })).toEqual(['P0-1'])
  })
})

describe('行业套件识别与 KPI', () => {
  it('装完整套件可识别出离散制造套件，只装必选时两套共用核心单元', () => {
    const full = resolveInstalledSuites(MFG_FULL)
    expect(full[0].suiteCode).toBe('manufacturing')
    expect(full.map(suite => suite.suiteCode)).not.toContain('retail-chain')

    // 内容包中 process-manufacturing 与 manufacturing 必选单元相同，核心集合无法唯一识别
    const core = resolveInstalledSuites(MFG.requiredUnits).map(suite => suite.suiteCode)
    expect(core).toContain('manufacturing')
    expect(core).toContain('process-manufacturing')
  })

  it('单元不足以构成套件时返回空，页面降级为通用工作台', () => {
    expect(resolveInstalledSuites(['P0-1', 'P0-4'])).toEqual([])
    expect(kpisForUnits(['P0-1', 'P0-4'])).toEqual([])
  })

  it('KPI 来自主套件模板，受 limit 约束', () => {
    const kpis = kpisForUnits(MFG_FULL, 6)
    expect(kpis.map(kpi => kpi.kpiCode)).toEqual([
      'OEE',
      'ORDER_ONTIME_RATE',
      'INVENTORY_TURNOVER_DAYS',
      'FPY_RATE',
      'UNIT_MFG_COST'
    ])
    expect(kpis[0]).toMatchObject({
      name: '设备综合效率',
      datasetCode: 'ds_mom_oee',
      suiteCode: 'manufacturing'
    })
    expect(kpisForUnits(MFG_FULL, 2)).toHaveLength(2)

    // 多套件共装时以主套件出 KPI，不混入其他行业指标
    const union = kpisForUnits([...MFG_FULL, ...RETAIL_FULL], 20)
    expect(union.every(kpi => kpi.suiteCode === 'manufacturing')).toBe(true)
    expect(union.map(kpi => kpi.kpiCode)).not.toContain('SALES_PER_SQM')

    const retailKpis = kpisForUnits(RETAIL.requiredUnits, 6)
    expect(retailKpis[0]).toMatchObject({ suiteCode: 'retail-chain', name: '坪效' })
  })

  it('单元覆盖度统计与单元目录一致', () => {
    const coverage = unitCoverageOf(['P0-1', 'P0-2', 'P1-10'])
    expect(coverage.unitCount).toBe(3)
    // P1-10 有两个入口（fl-crm-account 与工作台清单的 fl-crm）
    expect(coverage.appCount).toBe(4)
    expect(coverage.suites).toEqual([])

    const all = UNITS.map(unit => unit.unitCode)
    expect(unitCoverageOf(all).unitCount).toBe(66)
  })
})
