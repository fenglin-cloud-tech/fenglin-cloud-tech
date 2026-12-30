import { describe, expect, it } from 'vitest'
import { createMeta, absorbMeta, compactQuery } from './meta'
import { termOfDate, termRange, termLabel, schoolYearOfTerm, gradeOfEnrollment } from './format'

describe('学期推导与学期字典', () => {
  it('按自然月推导学年学期，不依赖写死学年', () => {
    expect(termOfDate(new Date(2026, 11, 20))).toBe('2026-2027-1')
    expect(termOfDate(new Date(2027, 0, 5))).toBe('2026-2027-1')
    expect(termOfDate(new Date(2027, 2, 1))).toBe('2026-2027-2')
    expect(termOfDate(new Date(2027, 7, 31))).toBe('2026-2027-2')
    expect(termOfDate(new Date(2027, 8, 1))).toBe('2027-2028-1')
  })

  it('以锚点生成连续学期并给出可读标签', () => {
    const terms = termRange('2026-2027-1', 2, 1)
    expect(terms).toEqual(['2025-2026-1', '2025-2026-2', '2026-2027-1', '2026-2027-2'])
    expect(termLabel('2026-2027-1')).toBe('2026-2027 学年 第 1 学期')
    expect(schoolYearOfTerm('2026-2027-2')).toBe('2026-2027')
  })

  it('年级由入学日期推导', () => {
    expect(gradeOfEnrollment('2026-09-01')).toBe('2026')
    expect(gradeOfEnrollment('')).toBe('')
  })
})

describe('主数据选项', () => {
  it('优先使用工作台注入的校区/学期/年级，并补齐连续学期', () => {
    const meta = createMeta({
      campuses: [{ campusId: 'c_a', name: '甲校区' }],
      terms: [{ term: '2026-2027-1', label: '2026-2027 学年 第 1 学期' }],
      grades: [{ value: '2026', label: '2026 级' }],
      currentTerm: '2026-2027-1'
    })
    expect(meta.campuses).toEqual([{ campusId: 'c_a', name: '甲校区', value: 'c_a', label: '甲校区' }])
    expect(meta.terms[0].value).toBe('2027-2028-1')
    expect(meta.terms.some(item => item.value === '2026-2027-1')).toBe(true)
    expect(meta.terms.some(item => item.value === '2025-2026-1')).toBe(true)
    expect(meta.grades[0].label).toBe('2026 级')
    expect(meta.sources.campuses).toBe('props')
  })

  it('工作台注入空数组时不遮蔽后端主数据字典', () => {
    const meta = createMeta({ campuses: [], departments: [], majors: [], terms: [] }, {
      campuses: [{ campusId: 'cmp_demo_001', name: '丰麟示范学院·浦东校区' }],
      departments: [{ departmentId: 'dep_demo_info', name: '信息工程学院' }],
      majors: [{ majorCode: '510201', name: '大数据技术' }],
      terms: [{ term: '2026-2027-1', name: '2026-2027 学年第一学期' }],
      currentTerm: '2026-2027-1'
    })
    expect(meta.campuses.map(item => item.label)).toEqual(['丰麟示范学院·浦东校区'])
    expect(meta.departments.map(item => item.value)).toEqual(['dep_demo_info'])
    expect(meta.majors[0].label).toBe('大数据技术')
    expect(meta.terms.some(item => item.value === '2026-2027-1')).toBe(true)
    expect(meta.sources.campuses).toBe('remote')
  })

  it('从业务记录补齐校区与年级，不产生写死选项', () => {
    const meta = createMeta({ currentTerm: '2026-2027-1' })
    expect(meta.campuses).toEqual([])
    absorbMeta(meta, {
      students: [
        { campusId: 'c_x', campusName: '西区校区', grade: '2025', majorCode: 'm_x', majorName: '测试专业' }
      ]
    })
    expect(meta.campuses).toEqual([{ value: 'c_x', label: '西区校区' }])
    expect(meta.grades[0]).toEqual({ value: '2025', label: '2025' })
    expect(meta.majors[0].label).toBe('测试专业')
  })

  it('查询参数剔除全部占位与空值', () => {
    expect(compactQuery({ campusId: 'ALL', keyword: '', status: 'DRAFT', page: 0 })).toEqual({
      status: 'DRAFT',
      page: 0
    })
  })
})
