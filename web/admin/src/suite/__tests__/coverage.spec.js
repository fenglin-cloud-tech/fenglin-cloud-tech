import { describe, expect, it } from 'vitest'
import { PLATFORM_UNIT_TOTAL, SUITES } from '../../../../shared/suite-catalog'
import { buildSuiteDetail } from '../../mock/fixtures'
import { coverageOfSuite, resourceSummaryOfSuite, unitRowsWithConfig } from '../coverage'

describe('套件目录覆盖度', () => {
  it('首发 7 个套件，覆盖度按 47 个平台单元计算', () => {
    expect(SUITES).toHaveLength(7)
    SUITES.forEach(suite => {
      const detail = buildSuiteDetail(suite)
      const coverage = coverageOfSuite(detail)
      expect(coverage.unitCount).toBeGreaterThan(20)
      expect(coverage.unitCount + coverage.missingUnitCount).toBe(PLATFORM_UNIT_TOTAL)
      expect(coverage.coveragePercent).toBe(Math.round((coverage.unitCount / PLATFORM_UNIT_TOTAL) * 100))
      expect(coverage.domainCount).toBeGreaterThan(3)
    })
  })

  it('必选单元合计与套件矩阵一致，且默认启用', () => {
    SUITES.forEach(suite => {
      const detail = buildSuiteDetail(suite)
      const coverage = coverageOfSuite(detail)
      expect(coverage.requiredCount).toBe(suite.requiredUnits.length)
      expect(coverage.optionalCount).toBe(suite.optionalUnits.length)
      detail.units
        .filter(unit => unit.required)
        .forEach(unit => expect(unit.defaultEnabled).toBe(true))
      detail.units
        .filter(unit => !unit.required)
        .forEach(unit => expect(unit.defaultEnabled).toBe(false))
    })
  })

  it('详情返回 04 §2.1.2 约定的清单字段', () => {
    const detail = buildSuiteDetail(SUITES[0])
    expect(detail).toHaveProperty('suiteCode')
    expect(detail).toHaveProperty('suiteName')
    expect(detail).toHaveProperty('industryCode')
    expect(detail).toHaveProperty('latestVersion')
    expect(detail.version).toMatchObject({ status: 'PUBLISHED' })
    expect(detail.version.checksum).toHaveLength(64)
    ;['units', 'menus', 'roles', 'kpis', 'masterData', 'sampleDocuments', 'featureFlags'].forEach(key => {
      expect(Array.isArray(detail[key])).toBe(true)
    })
    detail.units.forEach(unit => {
      expect(unit).toHaveProperty('unitCode')
      expect(unit).toHaveProperty('appIds')
      expect(unit).toHaveProperty('required')
      expect(unit).toHaveProperty('defaultEnabled')
      expect(unit).toHaveProperty('config')
    })
    resourceSummaryOfSuite(detail).forEach(item => {
      expect(typeof item.label).toBe('string')
      expect(item.count).toBeGreaterThanOrEqual(0)
    })
  })

  it('差异配置落到对应单元的 config 上', () => {
    const detail = buildSuiteDetail(SUITES[0])
    const bom = unitRowsWithConfig(detail).find(unit => unit.unitCode === 'P2-01')
    expect(bom.configEntries.map(([key]) => key)).toContain('bom.maxLevel')
    const quality = unitRowsWithConfig(detail).find(unit => unit.unitCode === 'P2-04')
    expect(quality.configEntries.map(([key]) => key)).toContain('quality.mode')
  })
})
