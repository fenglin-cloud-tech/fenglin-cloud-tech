// 统一搜索前端纯逻辑：查询参数构造、结果分组、高亮白名单与权限提示。
// 与 fl-mid-search 的 SearchResult / SuggestResult 结构一一对应。

export const SEARCH_SORTS = [
  { value: 'RELEVANCE', label: '相关度' },
  { value: 'UPDATED_DESC', label: '最近更新' },
  { value: 'CREATED_DESC', label: '最近创建' }
]

export const SEARCH_SCOPES = [
  { value: '', label: '全部类型' },
  { value: 'crm.customer', label: '客户' },
  { value: 'scm.purchase_order', label: '采购订单' },
  { value: 'fin.voucher', label: '凭证' },
  { value: 'hcm.employee', label: '员工' },
  { value: 'oac.document', label: '公文' }
]

export const PERMISSION_LAYERS = [
  '租户：仅当前登录租户',
  '单元：仅已订阅业务单元',
  '数据范围：本人 / 本组织 / 指定组织',
  '权限码：需具备对象查看权限'
]

export function buildSearchQuery(params = {}) {
  const query = {}
  const q = String(params.q || '').trim()
  if (q) query.q = q
  if (params.types) {
    const types = Array.isArray(params.types) ? params.types : String(params.types).split(',')
    const cleaned = types.map(item => String(item).trim()).filter(Boolean)
    if (cleaned.length) query.types = cleaned.join(',')
  }
  if (params.appId) query.appId = params.appId
  if (params.sort) query.sort = params.sort
  if (params.page) query.page = params.page
  if (params.size) query.size = params.size
  if (params.filters) query.filters = params.filters
  return query
}

export function mergeFacetTypes(facets) {
  const items = facets?.facets?.type || []
  return items.map(item => ({ value: item.value, count: item.count }))
}

export function mergeFacetApps(facets) {
  const items = facets?.facets?.appId || []
  return items.map(item => ({ value: item.value, count: item.count }))
}

// 结果按应用分组：默认每应用 5 条 + 「查看全部」；分组顺序保持服务端相关性。
export function groupHits(items, limitPerApp = 5) {
  const groups = []
  const index = new Map()
  for (const hit of items || []) {
    const key = hit.appId || 'unknown'
    if (!index.has(key)) {
      const group = {
        key,
        appId: hit.appId || '',
        appName: hit.appName || '未归属应用',
        items: []
      }
      index.set(key, group)
      groups.push(group)
    }
    index.get(key).items.push(hit)
  }
  return groups.map(group => ({
    ...group,
    total: group.items.length,
    visible: group.items.slice(0, limitPerApp),
    truncated: group.items.length > limitPerApp
  }))
}

// 服务端只允许 <em>/<mark> 高亮标签，其余 HTML 已转义；前端再做一次白名单收敛。
export function safeHighlight(value) {
  const text = String(value ?? '')
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/&lt;(\/?)(em|mark)&gt;/gi, '<$1$2>')
}

export function searchScopeNotice(result) {
  if (!result) {
    return ''
  }
  if (result.partial) {
    return '检索耗时超出预算，已降级为标题与近期数据匹配，结果可能不完整。'
  }
  if (result.failedTypes?.length) {
    return `部分对象检索失败（${result.failedTypes.join('、')}），可稍后重试。`
  }
  return ''
}

export function totalOf(result) {
  return result?.total ?? result?.page?.total ?? 0
}

export function resolveHitUrl(hit) {
  const url = String(hit?.url || '')
  if (/^https?:\/\//i.test(url)) {
    return url
  }
  return url.startsWith('/') ? url : `/${url}`
}

export function suggestLimit(items, limit = 10) {
  return (items || []).slice(0, limit)
}
