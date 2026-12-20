import { describe, expect, it } from 'vitest'
import { PLATFORM_UNIT_TOTAL, SUITES } from '../../../../shared/suite-catalog'
import { buildSuiteDetail } from '../../mock/fixtures'
import { coverageOfSuite, resourceSummaryOfSuite, unitRowsWithConfig } from '../coverage'

// 行业内容包 v2 的 10 套（7 个首发 + 医疗/教育/物流 MVP 已交付，suite.yaml suite.code）
const EXPECTED_CODES = [
  'manufacturing',
  'process-manufacturing',
  'distribution',
  'retail-chain',
  'construction',
  'professional-services',
  'holding-group',
  'healthcare',
  'education',
  'logistics'
]

describe('套件目录覆盖度', () => {
  it('首发 7 套 + 3 个行业 MVP 与内容包 suite.code 完全一致', () => {
    expect(SUITES.map(suite => suite.suiteCode)).toEqual(EXPECTED_CODES)
    SUITES.forEach(suite => {
      expect(suite.suiteName).toContain('行业套件')
      expect(suite.latestVersion).toBe('1.0.0')
    })
  })

  it('覆盖度按 61 个平台单元计算', () => {
    SUITES.forEach(suite => {
      const coverage = coverageOfSuite(buildSuiteDetail(suite))
      expect(coverage.unitCount).toBeGreaterThan(20)
      expect(coverage.unitCount + coverage.missingUnitCount).toBe(PLATFORM_UNIT_TOTAL)
      expect(coverage.coveragePercent).toBe(Math.round((coverage.unitCount / PLATFORM_UNIT_TOTAL) * 100))
      expect(coverage.domainCount).toBeGreaterThan(3)
    })
  })

  it('必选/可选数量与内容包 units[].required 一致，且默认启用', () => {
    SUITES.forEach(suite => {
      const detail = buildSuiteDetail(suite)
      const coverage = coverageOfSuite(detail)
      expect(coverage.requiredCount).toBe(suite.requiredUnits.length)
      expect(coverage.optionalCount).toBe(suite.optionalUnits.length)
      expect(new Set([...suite.requiredUnits, ...suite.optionalUnits]).size)
        .toBe(suite.requiredUnits.length + suite.optionalUnits.length)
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

  it('内容包 v2 的最低组合、加购建议、依赖与缺口随目录展示', () => {
    SUITES.forEach(suite => {
      expect(suite.minimumCombos.length).toBeGreaterThan(0)
      expect(suite.minimumCombos[0]).toHaveProperty('unitCount')
      expect(suite.gaps.length).toBeGreaterThan(0)
      expect(suite.gaps[0]).toHaveProperty('id')
      expect(['P0', 'P1', 'P2']).toContain(suite.gaps[0].priority)
      expect(suite.dependencySummary.unitEdges).toBeGreaterThan(0)
      expect(Array.isArray(suite.addOns)).toBe(true)
    })
    const manufacturing = SUITES.find(suite => suite.suiteCode === 'manufacturing')
    expect(manufacturing.addOns.map(item => item.appId)).toContain('fl-pm-project')
    expect(manufacturing.minimumCombos.map(item => item.code)).toEqual(['demo', 'standard', 'full'])
  })

  it('单元展开保持内容包的 delivery_id 口径', () => {
    const detail = buildSuiteDetail(SUITES.find(suite => suite.suiteCode === 'holding-group'))
    const codes = unitRowsWithConfig(detail).map(unit => unit.unitCode)
    expect(codes).toContain('P2-08')
    expect(codes).toContain('P1-17')
    expect(codes.every(code => /^P[0-2]-\d{1,2}$/.test(code))).toBe(true)
  })
})
