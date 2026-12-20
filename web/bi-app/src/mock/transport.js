// 本地 mock 传输层：与 /api/bi/** 的 REST 约定同形，返回与真实适配层一致的视图模型
// 通过 VITE_BI_MOCK、?biMock=、localStorage fl.bi.mock 或界面开关显式切换
import { buildDashboardDetail, createSeed, dashboardSummary, datasetSummary, metricSummary } from './data'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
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

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function round2(value) {
  return Math.round(Number(value) * 100) / 100
}

function nowText() {
  const date = new Date()
  const pad = item => String(item).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00+08:00`
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 10000)}`
}

function paginate(items, query = {}, defaultSize = 12) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || defaultSize)
  const start = (page - 1) * size
  return {
    items: items.slice(start, start + size),
    total: items.length,
    page,
    size
  }
}

function includesKeyword(keyword, values) {
  if (!keyword) {
    return true
  }
  const text = String(keyword).toLowerCase()
  return values.some(value => String(value || '').toLowerCase().includes(text))
}

function matchFilter(row, filter) {
  const value = row[filter.field]
  const target = filter.value
  switch (filter.operator) {
    case 'NE':
      return String(value) !== String(target)
    case 'GT':
      return Number(value) > Number(target)
    case 'GTE':
      return Number(value) >= Number(target)
    case 'LT':
      return Number(value) < Number(target)
    case 'LTE':
      return Number(value) <= Number(target)
    case 'CONTAINS':
      return String(value || '').includes(String(target || ''))
    case 'IN':
      return String(target).split(',').map(item => item.trim()).includes(String(value))
    case 'EQ':
    default:
      return String(value) === String(target)
  }
}

function aggregateValue(dataset, rows, measureKey) {
  const definition = dataset.measures.find(item => item.key === measureKey)
  const values = rows.map(row => Number(row[measureKey]) || 0)
  if (!values.length) {
    return 0
  }
  if (definition?.aggregation === 'AVG') {
    return round2(values.reduce((total, value) => total + value, 0) / values.length)
  }
  return round2(values.reduce((total, value) => total + value, 0))
}

export function runQuery(state, body = {}) {
  const dataset = state.datasets.find(item => item.id === body.datasetId)
  if (!dataset) {
    throw fail(404, 'FL404404', '数据集不存在或已下线')
  }
  const dimensions = (body.dimensions || []).filter(key => dataset.dimensions.some(item => item.key === key))
  const measures = (body.measures || []).filter(key => dataset.measures.some(item => item.key === key))
  if (!measures.length) {
    throw fail(400, 'FL400400', '请至少选择一个度量后再运行查询')
  }
  const filters = (body.filters || []).filter(item => item && item.field && item.value !== '')
  const rows = dataset.rows.filter(row => filters.every(filter => matchFilter(row, filter)))
  if (!rows.length) {
    return {
      datasetId: dataset.id,
      datasetName: dataset.name,
      columns: [
        ...dimensions.map(key => ({ key, label: dataset.dimensions.find(item => item.key === key)?.label || key, type: 'dimension' })),
        ...measures.map(key => {
          const definition = dataset.measures.find(item => item.key === key)
          return { key, label: definition?.label || key, type: 'measure', format: definition?.format || 'number' }
        })
      ],
      rows: [],
      totals: {},
      sourceRows: 0,
      groupCount: 0,
      elapsedMs: 12
    }
  }

  const groups = new Map()
  rows.forEach(row => {
    const groupKey = dimensions.length ? dimensions.map(key => row[key]).join('\u0001') : '__total__'
    if (!groups.has(groupKey)) {
      const entry = { __rows: [] }
      dimensions.forEach(key => {
        entry[key] = row[key]
      })
      groups.set(groupKey, entry)
    }
    groups.get(groupKey).__rows.push(row)
  })

  let resultRows = [...groups.values()].map(entry => {
    const output = {}
    dimensions.forEach(key => {
      output[key] = entry[key]
    })
    measures.forEach(key => {
      output[key] = aggregateValue(dataset, entry.__rows, key)
    })
    return output
  })

  const sorts = (body.sorts || []).filter(item => item && item.field)
  if (sorts.length) {
    resultRows.sort((left, right) => {
      for (const sort of sorts) {
        const leftValue = left[sort.field]
        const rightValue = right[sort.field]
        if (leftValue === rightValue) {
          continue
        }
        const direction = sort.direction === 'asc' ? 1 : -1
        if (typeof leftValue === 'number' && typeof rightValue === 'number') {
          return (leftValue - rightValue) * direction
        }
        return String(leftValue).localeCompare(String(rightValue), 'zh-CN') * direction
      }
      return 0
    })
  }

  const limit = Math.max(1, Math.min(500, Number(body.limit) || 100))
  const limited = resultRows.slice(0, limit)
  const totals = {}
  measures.forEach(key => {
    totals[key] = aggregateValue(dataset, rows, key)
  })

  return {
    datasetId: dataset.id,
    datasetName: dataset.name,
    columns: [
      ...dimensions.map(key => ({
        key,
        label: dataset.dimensions.find(item => item.key === key)?.label || key,
        type: 'dimension'
      })),
      ...measures.map(key => {
        const definition = dataset.measures.find(item => item.key === key)
        return {
          key,
          label: definition?.label || key,
          type: 'measure',
          format: definition?.format || 'number',
          aggregation: definition?.aggregation || 'SUM'
        }
      })
    ],
    rows: limited,
    totals,
    sourceRows: rows.length,
    groupCount: resultRows.length,
    elapsedMs: Math.max(12, Math.round(resultRows.length / 3) + 18)
  }
}

export function createMockTransport() {
  const state = createSeed()

  async function handle(path, { method = 'GET', body } = {}) {
    await delay(120 + Math.floor(Math.random() * 180))
    const { pathname, query } = splitPath(path)
    const verb = String(method).toUpperCase()

    if (pathname === '/api/bi/meta' && verb === 'GET') {
      return clone(state.meta)
    }

    // ---------- 驾驶舱 ----------
    if (pathname === '/api/bi/dashboards' && verb === 'GET') {
      const items = state.dashboards
        .filter(item => includesKeyword(query.keyword, [item.name, item.code, item.description, item.owner]))
        .filter(item => !query.status || query.status === 'ALL' || item.status === query.status)
        .filter(item => !query.domain || query.domain === 'ALL' || item.domain === query.domain)
        .sort((left, right) => String(right.updatedAt).localeCompare(String(left.updatedAt)))
        .map(dashboardSummary)
      return paginate(items, query)
    }

    const dashboardDetail = pathname.match(/^\/api\/bi\/dashboards\/([^/]+)$/)
    if (dashboardDetail && verb === 'GET') {
      const seed = state.dashboards.find(item => item.id === dashboardDetail[1])
      if (!seed) {
        throw fail(404, 'FL404404', '驾驶舱不存在或已被删除')
      }
      return buildDashboardDetail(seed, query)
    }

    const dashboardRefresh = pathname.match(/^\/api\/bi\/dashboards\/([^/]+)\/refresh$/)
    if (dashboardRefresh && verb === 'POST') {
      const seed = state.dashboards.find(item => item.id === dashboardRefresh[1])
      if (!seed) {
        throw fail(404, 'FL404404', '驾驶舱不存在或已被删除')
      }
      seed.refreshAt = nowText()
      seed.updatedAt = seed.refreshAt
      seed.kpis = seed.kpis.map(item => ({
        ...item,
        value: round2(item.value * 1.004),
        trend: item.trend.map((point, index) => (index === item.trend.length - 1 ? round2(point * 1.012) : point))
      }))
      return buildDashboardDetail(seed, { period: query.period, org: query.org, region: query.region })
    }

    const dashboardPublish = pathname.match(/^\/api\/bi\/dashboards\/([^/]+)\/publish$/)
    if (dashboardPublish && verb === 'POST') {
      const seed = state.dashboards.find(item => item.id === dashboardPublish[1])
      if (!seed) {
        throw fail(404, 'FL404404', '驾驶舱不存在或已被删除')
      }
      if (seed.status === 'PUBLISHED') {
        throw fail(409, 'FL409409', '驾驶舱已发布，无需重复发布')
      }
      seed.status = 'PUBLISHED'
      seed.publishedAt = nowText()
      seed.updatedAt = seed.publishedAt
      return buildDashboardDetail(seed)
    }

    // ---------- 数据集与查询 ----------
    if (pathname === '/api/bi/datasets' && verb === 'GET') {
      const items = state.datasets
        .filter(item => includesKeyword(query.keyword, [item.name, item.domain, item.description, item.owner]))
        .map(datasetSummary)
      return { items, total: items.length }
    }

    const datasetMatch = pathname.match(/^\/api\/bi\/datasets\/([^/]+)$/)
    if (datasetMatch && verb === 'GET') {
      const dataset = state.datasets.find(item => item.id === datasetMatch[1])
      if (!dataset) {
        throw fail(404, 'FL404404', '数据集不存在或已下线')
      }
      return {
        ...datasetSummary(dataset),
        preview: dataset.rows.slice(0, 5)
      }
    }

    if (pathname === '/api/bi/query' && verb === 'POST') {
      return runQuery(state, body)
    }

    // ---------- 报表与订阅 ----------
    if (pathname === '/api/bi/reports' && verb === 'GET') {
      const items = state.reports
        .filter(item => includesKeyword(query.keyword, [item.name, item.description, item.datasetName, item.owner]))
        .sort((left, right) => String(right.updatedAt).localeCompare(String(left.updatedAt)))
        .map(item => ({
          ...item,
          subscriptionCount: item.subscriptions.length
        }))
      return paginate(items, query)
    }

    if (pathname === '/api/bi/reports' && verb === 'POST') {
      const name = String(body?.name || '').trim()
      if (!name) {
        throw fail(400, 'FL400400', '请填写报表名称')
      }
      const dataset = state.datasets.find(item => item.id === body?.datasetId)
      if (!dataset) {
        throw fail(404, 'FL404404', '数据集不存在或已下线')
      }
      const report = {
        id: nextId('rep'),
        name,
        description: String(body?.description || '').trim(),
        datasetId: dataset.id,
        datasetName: dataset.name,
        owner: String(body?.owner || '当前用户'),
        updatedAt: nowText(),
        query: clone(body?.query || {}),
        subscriptions: []
      }
      state.reports.unshift(report)
      return clone(report)
    }

    const subscriptionMatch = pathname.match(/^\/api\/bi\/reports\/([^/]+)\/subscriptions$/)
    if (subscriptionMatch && verb === 'POST') {
      const report = state.reports.find(item => item.id === subscriptionMatch[1])
      if (!report) {
        throw fail(404, 'FL404404', '报表不存在或已被删除')
      }
      const recipients = String(body?.recipients || '').trim()
      if (!recipients) {
        throw fail(400, 'FL400400', '请填写订阅接收人')
      }
      const subscription = {
        id: nextId('sub'),
        frequency: body?.frequency || 'DAILY',
        time: body?.time || '09:00',
        recipients,
        format: body?.format || 'CSV',
        status: 'ACTIVE',
        createdAt: nowText()
      }
      report.subscriptions.push(subscription)
      report.updatedAt = subscription.createdAt
      return clone(subscription)
    }

    // ---------- 指标 ----------
    if (pathname === '/api/bi/metrics' && verb === 'GET') {
      const items = state.metrics
        .filter(item => includesKeyword(query.keyword, [item.name, item.code, item.english, item.definition, item.owner]))
        .filter(item => !query.domain || query.domain === 'ALL' || item.domain === query.domain)
        .filter(item => !query.status || query.status === 'ALL' || item.status === query.status)
        .map(metricSummary)
      return paginate(items, query)
    }

    const metricMatch = pathname.match(/^\/api\/bi\/metrics\/([^/]+)$/)
    if (metricMatch && verb === 'GET') {
      const metric = state.metrics.find(item => item.id === metricMatch[1])
      if (!metric) {
        throw fail(404, 'FL404404', '指标不存在或已下线')
      }
      return clone(metric)
    }

    if (metricMatch && verb === 'PUT') {
      const metric = state.metrics.find(item => item.id === metricMatch[1])
      if (!metric) {
        throw fail(404, 'FL404404', '指标不存在或已下线')
      }
      const caliber = String(body?.caliber || metric.caliber)
      if (caliber !== metric.caliber) {
        const next = `v${(Number(String(metric.version).replace('v', '')) || 1) + 1}.0`
        metric.version = next
        metric.caliber = caliber
        metric.versions = [
          {
            version: next,
            date: nowText(),
            author: '当前用户',
            change: String(body?.changeNote || '口径变更'),
            status: 'CURRENT'
          },
          ...(metric.versions || []).map(item => ({ ...item, status: 'HISTORY' }))
        ]
      }
      metric.updatedAt = nowText()
      return clone(metric)
    }

    // ---------- 数据资产 ----------
    if (pathname === '/api/bi/assets' && verb === 'GET') {
      const assetType = query.assetType || query.type
      const items = state.assets
        .filter(item => includesKeyword(query.keyword, [item.name, item.label, item.domain, item.description, item.owner]))
        .filter(item => !assetType || assetType === 'ALL' || item.type === assetType)
      return paginate(items, query, 20)
    }

    if (pathname === '/api/bi/quality-rules' && verb === 'GET') {
      const items = state.qualityRules
        .filter(item => includesKeyword(query.keyword, [item.name, item.asset, item.rule, item.owner]))
        .filter(item => !query.status || query.status === 'ALL'
          || query.status === 'ENABLED' || item.status === query.status)
      return { items, total: items.length }
    }

    const qualityCheckMatch = pathname.match(/^\/api\/bi\/quality-rules\/([^/]+)\/check$/)
    if (qualityCheckMatch && verb === 'POST') {
      const rule = state.qualityRules.find(item => item.id === qualityCheckMatch[1])
      if (!rule) {
        throw fail(404, 'FL404404', '质量规则不存在')
      }
      rule.lastRunAt = nowText()
      return {
        id: nextId('qck'),
        ruleId: rule.id,
        result: rule.status,
        totalRows: 120,
        failedRows: rule.status === 'FAIL' ? 12 : 0,
        message: rule.status === 'FAIL' ? '存在不满足规则的行' : '全部通过',
        checkedAt: rule.lastRunAt
      }
    }

    if (pathname === '/api/bi/glossary' && verb === 'GET') {
      const items = state.glossary
        .filter(item => includesKeyword(query.keyword, [item.term, item.english, item.definition, item.domain, item.owner]))
      return { items, total: items.length }
    }

    throw fail(404, 'FL404404', `接口不存在：${verb} ${pathname}`)
  }

  return {
    handles: path => String(path).startsWith('/api/bi/'),
    handle,
    state
  }
}
