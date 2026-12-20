// 真实接口适配层：/api/bi/** 契约（ecosystem/contracts/openapi/bi.yaml）由后端产出，
// 所有字段映射集中在此文件，页面组件只消费统一的视图模型。
//
// 契约与视图模型的差异（适配点）：
// - Dataset 用 sourceDomain/ownerName/fields[role]，视图模型用 domain/owner/dimensions/measures
// - QuerySpec 的度量为 {field, aggregation}，视图模型用字段编码数组，保存时统一补 SUM
// - QueryResult 的列为 {field, role, dataType}，视图模型用 {key, type, format}
// - Report 用 definition(QuerySpec)，视图模型用 query；订阅走 /schedules 且 recipients 为数组
// - MetricVersion 用 versionNo/changedAt/changedBy/changeNote，视图模型用 version/date/author/change
// - Metric.lineage 为上游列表，视图模型拆成 lineage.upstream / lineage.downstream
// - Dashboard 只有 widgets，KPI 数值来自 POST /refresh 的 widgetValue.value

function listOf(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  if (!payload || typeof payload !== 'object') {
    return []
  }
  return payload.items || payload.content || payload.records || payload.list || []
}

function pageOf(payload, fallbackSize = 12) {
  if (Array.isArray(payload)) {
    return { items: payload, total: payload.length, page: 1, size: payload.length }
  }
  const items = listOf(payload)
  return {
    items,
    total: Number(payload?.total ?? payload?.totalElements ?? items.length),
    page: Number(payload?.page ?? payload?.pageNo ?? 1),
    size: Number(payload?.size ?? payload?.pageSize ?? fallbackSize)
  }
}

function text(value, fallback = '') {
  return value === null || value === undefined ? fallback : String(value)
}

function numberOr(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function normalizeFilterOptions(payload, defaults = {}) {
  const options = payload?.filterOptions || payload?.filters || {}
  return {
    periods: options.periods || ['2026-12', '2026-11', '2026-10', '2026Q4'],
    orgs: options.orgs || ['集团', '华东大区', '华南大区', '北方大区', '西部大区'],
    regions: options.regions || ['全部', '华东', '华南', '华北', '西部']
  }
}

// ------------------------------------------------------------------ 数据集

function roleFields(item = {}) {
  const fields = Array.isArray(item.fields) ? item.fields : []
  const dimensions = fields
    .filter(field => text(field.role, 'DIMENSION').toUpperCase() === 'DIMENSION')
    .map(field => ({
      key: text(field.fieldCode),
      label: text(field.name, field.fieldCode),
      dataType: text(field.dataType, 'STRING'),
      unit: text(field.unit)
    }))
  const measures = fields
    .filter(field => text(field.role).toUpperCase() === 'MEASURE')
    .map(field => ({
      key: text(field.fieldCode),
      label: text(field.name, field.fieldCode),
      dataType: text(field.dataType, 'NUMBER'),
      unit: text(field.unit),
      // 契约要求度量显式声明聚合方式；自助分析默认求和
      aggregation: 'SUM'
    }))
  return { dimensions, measures }
}

export function toDataset(item = {}) {
  const { dimensions, measures } = roleFields(item)
  return {
    id: text(item.id),
    code: text(item.code),
    name: text(item.name, '未命名数据集'),
    domain: text(item.sourceDomain),
    description: text(item.description),
    owner: text(item.ownerName),
    updatedAt: text(item.lastSyncedAt || item.updatedAt),
    rowCount: numberOr(item.rowCount),
    status: text(item.status, 'ACTIVE').toUpperCase(),
    dimensions,
    measures,
    dimensionCount: dimensions.length,
    measureCount: measures.length
  }
}

export function toDatasetList(payload) {
  const items = listOf(payload).map(toDataset)
  return {
    items,
    total: Number(payload?.total ?? items.length)
  }
}

export function toDatasetDetail(payload) {
  return payload ? toDataset(payload) : null
}

// ------------------------------------------------------------------ 查询构建

/** 视图模型的排序/度量以字段编码表达，契约要求度量参数带聚合方式与别名。 */
function measureSpecOf(key) {
  return { field: text(key), aggregation: 'SUM' }
}

function measureAliasOf(key) {
  return `sum_${text(key)}`
}

function operatorOf(operator) {
  const value = text(operator, 'EQ').toUpperCase()
  // 视图模型沿用 CONTAINS 表达模糊匹配，契约枚举为 LIKE
  return value === 'CONTAINS' ? 'LIKE' : value
}

function operatorToView(operator) {
  const value = text(operator, 'EQ').toUpperCase()
  return value === 'LIKE' ? 'CONTAINS' : value
}

export function toQuerySpec(query = {}) {
  const measureKeys = (query.measures || []).map(key => text(key))
  return {
    dimensions: (query.dimensions || []).map(key => text(key)),
    measures: measureKeys.map(measureSpecOf),
    filters: (query.filters || [])
      .filter(filter => filter && filter.field && filter.value !== '' && filter.value !== null && filter.value !== undefined)
      .map(filter => ({
        field: text(filter.field),
        operator: operatorOf(filter.operator),
        values: [text(filter.value)]
      })),
    sorts: (query.sorts || [])
      .filter(sort => sort && sort.field)
      .map(sort => ({
        field: measureKeys.includes(text(sort.field)) ? measureAliasOf(sort.field) : text(sort.field),
        direction: text(sort.direction, 'asc').toUpperCase()
      })),
    limit: numberOr(query.limit, 100)
  }
}

export function toQueryView(definition = {}) {
  return {
    dimensions: (definition.dimensions || []).map(key => text(key)),
    measures: (definition.measures || []).map(measure =>
      (typeof measure === 'string' ? measure : text(measure?.field))),
    filters: (definition.filters || []).map(filter => ({
      field: text(filter.field),
      operator: operatorToView(filter.operator),
      value: text((filter.values || [])[0])
    })),
    sorts: (definition.sorts || []).map(sort => ({
      field: text(sort.field).replace(/^sum_/, ''),
      direction: text(sort.direction, 'ASC').toLowerCase()
    })),
    limit: numberOr(definition.limit, 100)
  }
}

export function toQueryResult(payload) {
  if (!payload) {
    return null
  }
  const rows = payload.rows || payload.items || []
  return {
    datasetId: text(payload.datasetId),
    datasetName: text(payload.datasetName || payload.datasetCode),
    columns: (payload.columns || []).map(column => {
      const role = text(column.role, 'DIMENSION').toUpperCase()
      return {
        key: text(column.field || column.key),
        label: text(column.label || column.title || column.field),
        type: role === 'MEASURE' ? 'measure' : 'dimension',
        format: role === 'MEASURE' ? 'number' : 'text',
        dataType: text(column.dataType),
        aggregation: text(column.aggregation)
      }
    }),
    rows,
    totals: payload.totals || {},
    sourceRows: numberOr(payload.rowCount ?? payload.total, rows.length),
    groupCount: rows.length,
    elapsedMs: numberOr(payload.elapsedMs, 0)
  }
}

// ------------------------------------------------------------------ 报表与订阅

export function toReport(payload = {}) {
  return {
    id: text(payload.id),
    code: text(payload.code),
    name: text(payload.name, '未命名报表'),
    description: text(payload.description),
    datasetId: text(payload.datasetId),
    datasetName: text(payload.datasetCode || payload.datasetName),
    owner: text(payload.ownerName),
    status: text(payload.status, 'DRAFT').toUpperCase(),
    updatedAt: text(payload.updatedAt),
    query: toQueryView(payload.definition || payload.query),
    subscriptions: (payload.subscriptions || []).map(item => toSubscription(item))
  }
}

export function toReportPage(payload, schedules = []) {
  const page = pageOf(payload)
  const subscriptionsOf = reportId => (schedules || [])
    .filter(item => text(item.reportId) === text(reportId))
    .map(item => toSubscription(item))
  return {
    ...page,
    items: page.items.map(item => {
      const report = toReport(item)
      if (!report.subscriptions.length) {
        report.subscriptions = subscriptionsOf(report.id)
      }
      report.subscriptionCount = report.subscriptions.length
      return report
    })
  }
}

export function toReportRequest(body = {}) {
  return {
    name: text(body.name),
    datasetId: text(body.datasetId),
    description: text(body.description),
    definition: toQuerySpec(body.query || {}),
    status: 'SAVED',
    ownerName: text(body.owner)
  }
}

function splitRecipients(value) {
  const list = Array.isArray(value) ? value : text(value).split(/[,，;；]/)
  return list.map(item => text(item).trim()).filter(Boolean)
}

export function toScheduleRequest(body = {}) {
  return {
    name: text(body.name),
    frequency: text(body.frequency, 'DAILY').toUpperCase(),
    format: 'CSV',
    recipients: splitRecipients(body.recipients)
  }
}

export function toSubscription(payload = {}, fallback = {}) {
  return {
    id: text(payload.id),
    frequency: text(payload.frequency, 'DAILY').toUpperCase(),
    // 契约的订阅以频率+计划时间表达，时间取 fallback（表单值）或 cron
    time: text(fallback.time || payload.cron, '09:00'),
    recipients: splitRecipients(payload.recipients ?? fallback.recipients).join('，'),
    format: text(payload.format, 'CSV').toUpperCase(),
    status: text(payload.status, 'ACTIVE').toUpperCase(),
    createdAt: text(payload.createdAt)
  }
}

// ------------------------------------------------------------------ 指标与数据资产

export function toMetricSummary(payload = {}) {
  return {
    id: text(payload.id),
    code: text(payload.code),
    name: text(payload.name, '未命名指标'),
    english: text(payload.english),
    domain: text(payload.domain, '未分类'),
    type: text(payload.type, 'ATOMIC').toUpperCase(),
    unit: text(payload.unit),
    status: text(payload.status, 'DRAFT').toUpperCase(),
    owner: text(payload.ownerName),
    ownerDept: text(payload.ownerDept),
    version: payload.version === null || payload.version === undefined ? '' : `v${payload.version}`,
    versionNo: numberOr(payload.version),
    updatedAt: text(payload.updatedAt),
    freshness: text(payload.freshness),
    qualityScore: numberOr(payload.qualityScore),
    definition: text(payload.description),
    tags: payload.tags || []
  }
}

export function toMetricPage(payload) {
  const page = pageOf(payload)
  return {
    ...page,
    items: page.items.map(toMetricSummary)
  }
}

export function toMetricDetail(payload) {
  if (!payload) {
    return null
  }
  const currentVersion = numberOr(payload.version)
  return {
    ...toMetricSummary(payload),
    steward: text(payload.ownerName),
    caliber: text(payload.caliber),
    formula: text(payload.formula),
    dimensions: payload.dimensions || [],
    sourceTables: payload.sourceDatasetId ? [text(payload.sourceDatasetId)] : [],
    versions: (payload.versions || []).map(item => ({
      version: `v${text(item.versionNo)}`,
      date: text(item.changedAt),
      author: text(item.changedBy),
      change: text(item.changeNote),
      status: numberOr(item.versionNo) === currentVersion ? 'CURRENT' : 'HISTORY'
    })),
    lineage: {
      // 契约以「上游列表」表达血缘，下游消费方由驾驶舱/报表侧反查，此处保持为空
      upstream: (payload.lineage || []).map(item => ({
        id: text(item.upstreamId),
        type: text(item.upstreamType, 'DATASET').toUpperCase(),
        name: text(item.upstreamName),
        domain: text(item.domain)
      })),
      downstream: []
    },
    related: payload.related || []
  }
}

export function toMetricRequest(metric = {}, body = {}) {
  return {
    name: text(body.name || metric.name),
    domain: text(body.domain || metric.domain),
    type: text(metric.type, 'ATOMIC').toUpperCase(),
    formula: text(body.formula || metric.formula),
    caliber: text(body.caliber || metric.caliber),
    unit: text(body.unit || metric.unit),
    sourceDatasetId: text(metric.sourceTables?.[0]) || null,
    dimensions: metric.dimensions || [],
    status: text(metric.status, 'ACTIVE').toUpperCase(),
    ownerName: text(metric.owner),
    description: text(metric.definition),
    changeNote: text(body.changeNote)
  }
}

export function toAssetPage(payload) {
  const page = pageOf(payload, 20)
  return {
    ...page,
    items: page.items.map(item => ({
      id: text(item.id),
      code: text(item.code),
      name: text(item.name),
      label: text(item.tableName || item.fieldName || item.code),
      type: text(item.assetType, 'TABLE').toUpperCase(),
      domain: text(item.domain),
      owner: text(item.ownerName),
      rows: item.rowCount === null || item.rowCount === undefined ? null : numberOr(item.rowCount),
      size: text(item.sourceSystem),
      updatedAt: text(item.updatedAt || item.lastSyncedAt),
      sensitivity: text(item.sensitivity),
      qualityScore: numberOr(item.qualityScore),
      status: text(item.status, 'ACTIVE').toUpperCase(),
      description: text(item.description)
    }))
  }
}

const RULE_DIMENSIONS = {
  NOT_NULL: '完整性',
  UNIQUE: '唯一性',
  RANGE: '有效性',
  REGEX: '规范性',
  FRESHNESS: '及时性'
}

export function toQualityRuleList(payload) {
  const items = listOf(payload).map(item => {
    const result = text(item.lastResult).toUpperCase()
    const failCount = numberOr(item.failCount)
    return {
      id: text(item.id),
      name: text(item.name),
      asset: text(item.assetName || item.datasetCode),
      dimension: RULE_DIMENSIONS[text(item.ruleType).toUpperCase()] || text(item.ruleType),
      rule: text(item.expression) || `${text(item.ruleType)}(${text(item.fieldCode)})`,
      // 契约只返回最近一次结果与失败行数，通过率按「有失败即 0，否则 100」呈现
      passRate: result === 'FAIL' || (!result && failCount > 0) ? 0 : 100,
      threshold: numberOr(item.threshold),
      status: result || (text(item.status).toUpperCase() === 'DISABLED' ? 'FAIL' : 'PASS'),
      ruleStatus: text(item.status, 'ENABLED').toUpperCase(),
      lastRunAt: text(item.lastCheckedAt),
      owner: text(item.ownerName),
      failCount
    }
  })
  return {
    items,
    total: Number(payload?.total ?? items.length)
  }
}

export function toGlossaryList(payload) {
  const items = listOf(payload).map(item => ({
    id: text(item.id),
    code: text(item.code),
    term: text(item.term),
    english: text(item.english),
    domain: text(item.domain),
    definition: text(item.definition),
    synonyms: item.synonyms || [],
    owner: text(item.ownerName),
    relatedMetrics: item.relatedMetricCode ? [text(item.relatedMetricCode)] : [],
    status: text(item.status, 'ACTIVE').toUpperCase(),
    updatedAt: text(item.updatedAt)
  }))
  return {
    items,
    total: Number(payload?.total ?? items.length)
  }
}

// ------------------------------------------------------------------ 驾驶舱

function cadenceOf(seconds) {
  const value = numberOr(seconds)
  if (!value) {
    return ''
  }
  if (value % 3600 === 0) {
    return `每 ${value / 3600} 小时刷新`
  }
  return `每 ${Math.max(1, Math.round(value / 60))} 分钟刷新`
}

function widgetTypeOf(widget) {
  return text(widget?.type).toUpperCase()
}

export function toDashboardPage(payload) {
  const page = pageOf(payload)
  return {
    ...page,
    items: page.items.map(item => {
      const widgets = Array.isArray(item.widgets) ? item.widgets : []
      const kpiCount = widgets.filter(widget => widgetTypeOf(widget) === 'KPI').length
      return {
        id: text(item.id),
        code: text(item.code),
        name: text(item.name, '未命名驾驶舱'),
        domain: text(item.domain),
        description: text(item.description),
        status: text(item.status, 'DRAFT').toUpperCase(),
        owner: text(item.ownerName),
        ownerDept: text(item.ownerDept),
        updatedAt: text(item.updatedAt),
        publishedAt: text(item.publishedAt),
        refreshAt: text(item.lastRefreshedAt || item.updatedAt),
        cadence: cadenceOf(item.refreshIntervalSec),
        kpiCount,
        chartCount: widgets.filter(widget =>
          ['LINE', 'BAR', 'PIE'].includes(widgetTypeOf(widget))).length
      }
    })
  }
}

function chartRows(values, widget) {
  const entry = (values || []).find(item =>
    text(item.widgetCode) === text(widget.code) || text(item.widgetId) === text(widget.id))
  return entry?.rows || []
}

function kpiValueOf(values, widget) {
  const entry = (values || []).find(item =>
    text(item.widgetCode) === text(widget.code) || text(item.widgetId) === text(widget.id))
  return numberOr(entry?.value)
}

function seriesOf(widget, rows) {
  return [{
    name: text(widget.title, '系列'),
    color: '#4ee1c1',
    values: rows.map(row => numberOr(row.value))
  }]
}

export function toDashboardDetail(payload, refreshWidgets = []) {
  if (!payload) {
    return null
  }
  const widgets = Array.isArray(payload.widgets) ? payload.widgets : []
  const findWidget = types => widgets.find(widget => types.includes(widgetTypeOf(widget)))

  const kpis = widgets
    .filter(widget => widgetTypeOf(widget) === 'KPI')
    .map((widget, index) => ({
      key: text(widget.code, `kpi_${index}`),
      label: text(widget.title, '未命名指标'),
      value: kpiValueOf(refreshWidgets, widget),
      format: text(widget.unit).toUpperCase() === 'CNY' ? 'currency' : 'number',
      target: numberOr(widget.config?.target),
      delta: numberOr(widget.config?.delta),
      status: text(widget.config?.status, 'flat'),
      hint: text(widget.config?.hint),
      trend: (widget.config?.trend || []).map(value => numberOr(value))
    }))

  const lineWidget = findWidget(['LINE', 'AREA', 'TREND'])
  const barWidget = findWidget(['BAR', 'COLUMN'])
  const pieWidget = findWidget(['PIE', 'DONUT'])
  const tableWidget = findWidget(['TABLE'])

  const lineRows = lineWidget ? chartRows(refreshWidgets, lineWidget) : []
  const barRows = barWidget ? chartRows(refreshWidgets, barWidget) : []
  const pieRows = pieWidget ? chartRows(refreshWidgets, pieWidget) : []
  const tableRows = tableWidget ? chartRows(refreshWidgets, tableWidget) : []

  const filters = Array.isArray(payload.filters) ? payload.filters : []
  const valuesOf = field => (filters.find(item => text(item.field) === field)?.values || []).map(value => text(value))
  const periods = valuesOf('period')
  const orgs = valuesOf('org')
  const regions = valuesOf('region')
  const filterOptions = normalizeFilterOptions({ filterOptions: {
    periods: periods.length ? periods : undefined,
    orgs: orgs.length ? orgs : undefined,
    regions: regions.length ? regions : undefined
  } })
  const tableColumns = Object.keys(tableRows[0] || {}).map(key => ({
    key,
    label: key,
    format: typeof tableRows[0][key] === 'number' ? 'number' : 'text'
  }))

  return {
    id: text(payload.id),
    code: text(payload.code),
    name: text(payload.name, '未命名驾驶舱'),
    domain: text(payload.domain),
    description: text(payload.description),
    status: text(payload.status, 'DRAFT').toUpperCase(),
    owner: text(payload.ownerName),
    ownerDept: text(payload.ownerDept),
    updatedAt: text(payload.updatedAt),
    publishedAt: text(payload.publishedAt),
    refreshAt: text(payload.lastRefreshedAt || payload.updatedAt),
    cadence: cadenceOf(payload.refreshIntervalSec),
    filterOptions,
    filtersActive: filters.length > 0,
    appliedFilters: {
      period: text(filterOptions.periods[0]),
      org: text(filterOptions.orgs[0]),
      region: text(filterOptions.regions[0])
    },
    kpis,
    trend: {
      title: text(lineWidget?.title, '趋势'),
      subtitle: '',
      labels: lineRows.map(row => text(row[text(lineWidget?.dimension)])),
      series: lineWidget ? seriesOf(lineWidget, lineRows) : []
    },
    bar: {
      title: text(barWidget?.title, '分布'),
      subtitle: '',
      items: barRows.map(row => ({
        label: text(row[text(barWidget?.dimension)]),
        value: numberOr(row.value)
      }))
    },
    donut: {
      title: text(pieWidget?.title, '结构'),
      subtitle: '',
      items: pieRows.map((row, index) => ({
        label: text(row[text(pieWidget?.dimension)]),
        value: numberOr(row.value),
        color: ['#4ee1c1', '#f5b45c', '#7aa2ff', '#f0709a', '#8b9bb4'][index % 5]
      }))
    },
    table: {
      title: text(tableWidget?.title, '重点明细'),
      subtitle: '',
      columns: tableColumns,
      rows: tableRows
    },
    insight: []
  }
}
