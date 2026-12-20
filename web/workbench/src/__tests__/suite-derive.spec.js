import { describe, expect, it } from 'vitest'
import { SUITES, UNITS } from '../../../shared/suite-catalog'
import {
  appsAllowedByUnits,
  kpisForUnits,
  partitionAppsByUnits,
  resolveInstalledSuites,
  unitCoverageOf
} from '../suite/derive'

const MFG = SUITES.find(suite => suite.suiteCode === 'MFG_DISCRETE')
const RETAIL = SUITES.find(suite => suite.suiteCode === 'RETAIL_CHAIN')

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

  it('目录之外的应用不被误伤，空 units 时保持原清单', () => {
    expect(appsAllowedByUnits(APPS, []).map(app => app.appId)).toEqual(APPS.map(app => app.appId))
    const partition = partitionAppsByUnits(APPS, ['P0-1'])
    expect(partition.hidden.map(app => app.appId)).toEqual(['fl-hcm', 'fl-crm', 'fl-scm', 'fl-bi-dashboard'])
    expect(partition.visible.map(app => app.appId)).toEqual(['fl-exp', 'fl-custom-app'])
  })
})

describe('行业套件识别与 KPI', () => {
  it('离散制造必选单元可识别出离散制造套件', () => {
    const suites = resolveInstalledSuites(MFG.requiredUnits)
    expect(suites[0].suiteCode).toBe('MFG_DISCRETE')
    expect(suites.map(suite => suite.suiteCode)).not.toContain('RETAIL_CHAIN')
  })

  it('单元不足以构成套件时返回空，页面降级为通用工作台', () => {
    expect(resolveInstalledSuites(['P0-1', 'P0-4'])).toEqual([])
    expect(kpisForUnits(['P0-1', 'P0-4'])).toEqual([])
  })

  it('KPI 来自主套件模板，受 limit 约束', () => {
    const kpis = kpisForUnits(MFG.requiredUnits, 6)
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
      suiteCode: 'MFG_DISCRETE'
    })
    expect(kpisForUnits(MFG.requiredUnits, 2)).toHaveLength(2)

    // 多套件共装时以主套件出 KPI，不混入其他行业指标
    const union = kpisForUnits([...MFG.requiredUnits, ...RETAIL.requiredUnits], 20)
    expect(union.every(kpi => kpi.suiteCode === 'MFG_DISCRETE')).toBe(true)
    expect(union.map(kpi => kpi.kpiCode)).not.toContain('SALES_PER_SQM')

    const retailKpis = kpisForUnits(RETAIL.requiredUnits, 6)
    expect(retailKpis[0]).toMatchObject({ suiteCode: 'RETAIL_CHAIN', name: '坪效' })
  })

  it('单元覆盖度统计与单元目录一致', () => {
    const coverage = unitCoverageOf(['P0-1', 'P0-2', 'P1-10'])
    expect(coverage.unitCount).toBe(3)
    // P1-10 有两个入口（fl-crm-account 与工作台清单的 fl-crm）
    expect(coverage.appCount).toBe(4)
    expect(coverage.suites).toEqual([])

    const all = UNITS.map(unit => unit.unitCode)
    expect(unitCoverageOf(all).unitCount).toBe(47)
  })
})
