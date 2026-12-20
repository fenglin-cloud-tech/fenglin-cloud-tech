import { describe, expect, it } from 'vitest'
import {
  buildSearchQuery,
  groupHits,
  mergeFacetApps,
  mergeFacetTypes,
  resolveHitUrl,
  safeHighlight,
  searchScopeNotice,
  totalOf
} from '../query'

describe('统一搜索前端逻辑', () => {
  it('查询参数按契约拼接，空值不发送', () => {
    expect(buildSearchQuery({ q: ' 华东 ', types: ['crm.customer', 'scm.purchase_order'] })).toEqual({
      q: '华东',
      types: 'crm.customer,scm.purchase_order'
    })
    expect(buildSearchQuery({ q: 'a', types: '', appId: '', sort: 'UPDATED_DESC', page: 2, size: 20 }))
      .toEqual({ q: 'a', sort: 'UPDATED_DESC', page: 2, size: 20 })
    expect(buildSearchQuery({})).toEqual({})
  })

  it('结果按应用分组并截断到每应用 5 条', () => {
    const items = [
      ...Array.from({ length: 7 }, (_, index) => ({
        appId: 'fl-crm',
        appName: 'CRM',
        docId: `c${index}`
      })),
      { appId: 'fl-fin', appName: '财务', docId: 'f1' }
    ]
    const groups = groupHits(items, 5)
    expect(groups).toHaveLength(2)
    expect(groups[0].total).toBe(7)
    expect(groups[0].visible).toHaveLength(5)
    expect(groups[0].truncated).toBe(true)
    expect(groups[1].truncated).toBe(false)
  })

  it('高亮只保留 em/mark，其余 HTML 全部转义', () => {
    expect(safeHighlight('<em>华东</em>医药')).toBe('<em>华东</em>医药')
    expect(safeHighlight('<mark>报销</mark><script>alert(1)</script>')).toBe(
      '<mark>报销</mark>&lt;script&gt;alert(1)&lt;/script&gt;'
    )
    expect(safeHighlight('a & b')).toBe('a &amp; b')
  })

  it('聚合结果转换与结果元信息', () => {
    expect(
      mergeFacetTypes({ facets: { type: [{ value: 'crm.customer', count: 3 }] } })
    ).toEqual([{ value: 'crm.customer', count: 3 }])
    expect(mergeFacetApps({ facets: { appId: [{ value: 'fl-crm', count: 3 }] } })).toEqual([
      { value: 'fl-crm', count: 3 }
    ])
    expect(totalOf({ total: 8 })).toBe(8)
    expect(totalOf({ page: { total: 2 } })).toBe(2)
    expect(resolveHitUrl({ url: '/apps/crm' })).toBe('/apps/crm')
    expect(resolveHitUrl({ url: 'apps/crm' })).toBe('/apps/crm')
    expect(resolveHitUrl({ url: 'https://example.com/x' })).toBe('https://example.com/x')
  })

  it('权限/降级提示不暴露无权限对象', () => {
    expect(searchScopeNotice({ partial: true })).toContain('结果可能不完整')
    expect(searchScopeNotice({ failedTypes: ['crm.customer'] })).toContain('crm.customer')
    expect(searchScopeNotice({ partial: false, failedTypes: [] })).toBe('')
    expect(searchScopeNotice(null)).toBe('')
  })
})
