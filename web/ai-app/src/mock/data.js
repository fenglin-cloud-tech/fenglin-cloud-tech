// 智能域演示数据：预测、风险、审单与问答四类视图模型
// 数值按当前运行日期锚定，使用确定性伪随机，保证刷新、重算与测试结果稳定可复现

const DAY = 24 * 60 * 60 * 1000

function pad(value) {
  return String(value).padStart(2, '0')
}

export function isoNow() {
  const date = new Date()
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00+08:00`
}

export function isoAgo(days = 0, hours = 0) {
  const date = new Date(Date.now() - days * DAY - hours * 3600 * 1000)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00+08:00`
}

/** 确定性伪随机：同一 seed 永远返回同一序列 */
export function seeded(seed) {
  let value = seed % 2147483647
  if (value <= 0) {
    value += 2147483646
  }
  // 预热若干次，避免小种子在首个随机数上高度聚集
  for (let index = 0; index < 6; index += 1) {
    value = (value * 16807) % 2147483647
  }
  return () => {
    value = (value * 16807) % 2147483647
    return (value - 1) / 2147483646
  }
}

function round(value, digits = 1) {
  const factor = Math.pow(10, digits)
  return Math.round(Number(value) * factor) / factor
}

// ------------------------------------------------------------------ 预测

export const FORECAST_MODELS = [
  {
    id: 'ensemble',
    name: 'Fusion 集成加权',
    family: '模型融合',
    accuracy: 95.2,
    mape: 4.8,
    rmse: 186,
    coverage: 92.4,
    bias: 1.0,
    noise: 0.028,
    status: 'READY',
    description: '按误差倒数加权 Prophet、LightGBM 与 ARIMA，季度滚动校准，默认用于经营例会口径。',
    trainedAt: '2026-12-15T02:10:00+08:00'
  },
  {
    id: 'prophet',
    name: 'Prophet 季节分解',
    family: '时序分解',
    accuracy: 92.4,
    mape: 7.6,
    rmse: 254,
    coverage: 89.1,
    bias: 0.985,
    noise: 0.05,
    status: 'READY',
    description: '分解趋势、月度季节性与节假日效应，对促销与季度末冲量解释性较好。',
    trainedAt: '2026-12-14T23:40:00+08:00'
  },
  {
    id: 'lightgbm',
    name: 'LightGBM 多因子',
    family: '梯度提升',
    accuracy: 94.1,
    mape: 5.9,
    rmse: 208,
    coverage: 90.8,
    bias: 1.012,
    noise: 0.038,
    status: 'READY',
    description: '引入商机管道、区域景气与交付排期等 26 个因子，适合中短期滚动预测。',
    trainedAt: '2026-12-15T01:05:00+08:00'
  },
  {
    id: 'arima',
    name: 'ARIMA(2,1,1)',
    family: '经典时序',
    accuracy: 88.7,
    mape: 11.3,
    rmse: 342,
    coverage: 86.5,
    bias: 0.968,
    noise: 0.072,
    status: 'READY',
    description: '仅使用历史序列的差分自回归模型，作为稳定基线用于对比与异常识别。',
    trainedAt: '2026-12-13T20:30:00+08:00'
  }
]

export const FORECAST_DIMENSIONS = [
  { value: 'ALL', label: '全集团', factor: 1 },
  { value: 'region:EAST', label: '华东大区', factor: 0.42 },
  { value: 'region:SOUTH', label: '华南大区', factor: 0.26 },
  { value: 'region:NORTH', label: '北方大区', factor: 0.2 },
  { value: 'region:WEST', label: '西部大区', factor: 0.12 },
  { value: 'product:CLOUD', label: '云枢套件', factor: 0.55 },
  { value: 'product:SOLUTION', label: '行业解决方案', factor: 0.3 },
  { value: 'product:SERVICE', label: '增值服务', factor: 0.15 }
]

const SALES_SEASON = [0.82, 0.76, 0.94, 1.0, 1.03, 1.08, 0.97, 0.96, 1.09, 1.13, 1.19, 1.24]
const CASH_SEASON = [0.88, 0.79, 0.96, 1.02, 0.99, 1.05, 1.01, 0.94, 1.06, 1.1, 1.14, 1.2]

export function forecastMonthLabels(history = 12) {
  const labels = []
  const now = new Date()
  const startMonth = now.getMonth() - history + 1
  for (let index = 0; index < history; index += 1) {
    const date = new Date(now.getFullYear(), startMonth + index, 1)
    labels.push(`${date.getFullYear()}-${pad(date.getMonth() + 1)}`)
  }
  return labels
}

function futureMonthLabels(history, horizon) {
  const labels = []
  const now = new Date()
  const startMonth = now.getMonth() + 1
  for (let index = 0; index < horizon; index += 1) {
    const date = new Date(now.getFullYear(), startMonth + index, 1)
    labels.push(`${date.getFullYear()}-${pad(date.getMonth() + 1)}`)
  }
  return labels
}

function dominantSeason(period) {
  const month = Number(String(period).slice(5, 7)) || 1
  return month - 1
}

export function buildForecastSeries(state, { metric = 'sales', dimension = 'ALL', periods = 6, modelId = 'ensemble' } = {}) {
  const model = FORECAST_MODELS.find(item => item.id === modelId) || FORECAST_MODELS[0]
  const dimensionMeta = FORECAST_DIMENSIONS.find(item => item.value === dimension) || FORECAST_DIMENSIONS[0]
  const isSales = metric !== 'cashflow'
  const base = isSales ? 4260 : 980
  const growth = isSales ? 0.017 : 0.011
  const season = isSales ? SALES_SEASON : CASH_SEASON
  const historyLabels = forecastMonthLabels(12)
  const futureLabels = futureMonthLabels(12, Number(periods) || 6)
  const runs = (state.forecast.runs || []).filter(item => item.metric === metric && item.dimension === dimension)
  const shift = 1 + Math.min(runs.length, 6) * 0.003
  const rng = seeded(metric === 'sales' ? 97 : 53)

  const points = []
  let lastActual = 0
  historyLabels.forEach((period, index) => {
    const seasonal = season[dominantSeason(period)]
    const noise = 1 + (rng() - 0.5) * 0.035
    const actual = round(base * (1 + growth * index) * seasonal * dimensionMeta.factor * noise, 1)
    const error = Math.sin((index + 1) * 1.37) * model.noise * 2.4
    const fitted = round(actual * (1 + error), 1)
    lastActual = actual
    points.push({
      period,
      label: period.slice(2),
      actual,
      fitted,
      forecast: null,
      lower: null,
      upper: null,
      errorRate: round((fitted - actual) / actual * 100, 2),
      isFuture: false
    })
  })

  const lastSeason = season[dominantSeason(historyLabels[historyLabels.length - 1])]
  futureLabels.forEach((period, index) => {
    const seasonal = season[dominantSeason(period)]
    const trend = (1 + growth * (12 + index)) / (1 + growth * 11)
    const forecast = round(lastActual * trend * (seasonal / lastSeason) * model.bias * shift, 1)
    const spread = (isSales ? 0.052 : 0.066) + index * (isSales ? 0.011 : 0.014)
    points.push({
      period,
      label: period.slice(2),
      actual: null,
      fitted: null,
      forecast,
      lower: round(forecast * (1 - spread), 1),
      upper: round(forecast * (1 + spread), 1),
      errorRate: null,
      isFuture: true
    })
  })

  const actuals = points.filter(point => !point.isFuture).slice(-6)
  const backtest = actuals.map(point => ({
    period: point.period,
    actual: point.actual,
    fitted: point.fitted,
    errorRate: point.errorRate
  }))
  const mape = round(
    backtest.reduce((total, point) => total + Math.abs(point.errorRate), 0) / Math.max(1, backtest.length),
    1
  )

  return {
    modelId: model.id,
    dimension,
    dimensionLabel: dimensionMeta.label,
    periods: Number(periods) || 6,
    points,
    backtest: {
      samples: backtest.length,
      mape,
      rmse: model.rmse,
      coverage: model.coverage,
      points: backtest
    }
  }
}

export function buildForecastOverview(state, params = {}) {
  const metric = params.metric === 'cashflow' ? 'cashflow' : 'sales'
  const dimension = params.dimension || 'ALL'
  const periods = Number(params.periods) || 6
  const modelId = params.modelId || 'ensemble'
  const series = buildForecastSeries(state, { metric, dimension, periods, modelId })
  const future = series.points.filter(point => point.isFuture)
  const history = series.points.filter(point => !point.isFuture)
  const next = future[0] || null
  const lastActual = history[history.length - 1]?.actual || 0
  const cumulative3 = round(future.slice(0, 3).reduce((total, point) => total + point.forecast, 0), 1)
  const nextMonth = next?.period?.slice(5) || ''
  const sameMonthLastYear = history.find(point => point.period.slice(5) === nextMonth)
  const yoy = sameMonthLastYear && sameMonthLastYear.actual
    ? round((next.forecast - sameMonthLastYear.actual) / sameMonthLastYear.actual * 100, 1)
    : 0
  const unit = '万元'
  const label = metric === 'cashflow' ? '经营现金流' : '销售收入'

  return {
    metric: {
      key: metric,
      label,
      unit,
      format: 'currency'
    },
    dimension: series.dimension,
    dimensionLabel: series.dimensionLabel,
    periods: series.periods,
    modelId: series.modelId,
    dimensions: FORECAST_DIMENSIONS,
    periodsOptions: [6, 9, 12],
    models: FORECAST_MODELS.map(model => ({
      id: model.id,
      name: model.name,
      family: model.family,
      accuracy: model.accuracy,
      mape: model.mape,
      rmse: model.rmse,
      coverage: model.coverage,
      status: model.status,
      description: model.description,
      trainedAt: model.trainedAt
    })),
    series: series.points,
    backtest: series.backtest,
    summary: {
      nextPeriod: next?.period || '',
      forecastValue: next?.forecast || 0,
      lower: next?.lower || 0,
      upper: next?.upper || 0,
      mom: lastActual ? round((next.forecast - lastActual) / lastActual * 100, 1) : 0,
      yoy,
      cumulative3,
      confidence: 90,
      accuracy: FORECAST_MODELS.find(item => item.id === series.modelId)?.accuracy || 0
    },
    run: (state.forecast.runs || []).find(item => item.metric === metric && item.dimension === dimension) || null,
    updatedAt: isoNow()
  }
}

export function createForecastRun(state, body = {}, actor = '当前用户') {
  const metric = body.metric === 'cashflow' ? 'cashflow' : 'sales'
  const dimension = body.dimension || 'ALL'
  const modelId = body.modelId || 'ensemble'
  const model = FORECAST_MODELS.find(item => item.id === modelId) || FORECAST_MODELS[0]
  const run = {
    id: `fr_${Date.now().toString(36)}`,
    metric,
    dimension,
    dimensionLabel: FORECAST_DIMENSIONS.find(item => item.value === dimension)?.label || dimension,
    modelId,
    modelName: model.name,
    periods: Number(body.periods) || 6,
    at: isoNow(),
    by: actor,
    status: 'SUCCESS',
    durationMs: 2400 + Math.floor(seeded(Date.now() % 99991)() * 1800),
    message: '模型重算完成，已刷新预测曲线与置信区间'
  }
  state.forecast.runs = (state.forecast.runs || []).filter(
    item => !(item.metric === metric && item.dimension === dimension)
  )
  state.forecast.runs.unshift(run)
  return run
}

// ------------------------------------------------------------------ 风险

const CUSTOMER_SEED = [
  ['华东智造股份有限公司', '高端装备制造', '华东', '陈涛', 420, 'HIGH', ['战略客户', '续约窗口']],
  ['恒远医药集团', '医药流通', '华东', '李思', 386, 'HIGH', ['集团多组织', '数据合规']],
  ['北辰新能源科技', '新能源', '华北', '王敏', 512, 'HIGH', ['年度大单', '高层关注']],
  ['云岭零售控股', '零售连锁', '西南', '周敏', 268, 'HIGH', ['门店扩张', '会员运营']],
  ['海川物流集团', '物流运输', '华南', '赵磊', 198, 'HIGH', ['多仓协同', '接口集成']],
  ['星野消费电子', '消费电子', '华南', '陈涛', 356, 'HIGH', ['出海业务', '供应链协同']],
  ['中原重工装备', '装备制造', '华中', '王敏', 288, 'MEDIUM', ['项目制交付']],
  ['锦江食品股份', '食品饮料', '华东', '李思', 176, 'MEDIUM', ['经销商管理']],
  ['长信保险经纪', '保险经纪', '华北', '周敏', 142, 'MEDIUM', ['合规审计']],
  ['木棉教育科技', '教育科技', '华南', '赵磊', 96, 'MEDIUM', ['季节性明显']],
  ['海纳半导体材料', '半导体材料', '华东', '陈涛', 468, 'MEDIUM', ['国产替代', '扩产周期']],
  ['联信供应链服务', '供应链服务', '华北', '王敏', 132, 'MEDIUM', ['账期较长']],
  ['绿洲环保工程', '环保工程', '西部', '李思', 88, 'MEDIUM', ['项目验收']],
  ['光谷软件园运营', '园区运营', '华中', '周敏', 74, 'LOW', ['稳定续费']],
  ['华美生物科技', '生物科技', '华东', '赵磊', 156, 'LOW', ['研发驱动']],
  ['天工精密仪器', '精密仪器', '华北', '陈涛', 118, 'LOW', ['设备联网']],
  ['启明数据服务', '数据服务', '华南', '王敏', 64, 'LOW', ['轻量部署']],
  ['瑞丰农业发展', '现代农业', '华中', '李思', 52, 'LOW', ['县域市场']],
  ['金穗文旅集团', '文化旅游', '西部', '周敏', 82, 'LOW', ['多业态']],
  ['云帆跨境电商', '跨境电商', '华南', '赵磊', 104, 'LOW', ['高速增长']]
]

const FEATURE_DEFS = [
  { key: 'loginFreq', label: '近 30 天登录频次', unit: '次', benchmark: '≥ 24 次', better: 'HIGH', influence: 0.31 },
  { key: 'activeUsers', label: '活跃账号占比', unit: '%', benchmark: '≥ 65%', better: 'HIGH', influence: 0.24 },
  { key: 'ticketTrend', label: '工单量环比', unit: '%', benchmark: '≤ +15%', better: 'LOW', influence: 0.18 },
  { key: 'paymentDelay', label: '回款逾期天数', unit: '天', benchmark: '≤ 10 天', better: 'LOW', influence: 0.16 },
  { key: 'execSponsor', label: '高层互动频次', unit: '次/季', benchmark: '≥ 2 次', better: 'HIGH', influence: 0.11 }
]

const FOLLOW_UP_CHANNELS = ['PHONE', 'EMAIL', 'WECHAT', 'VISIT']

function featureValue(key, signal) {
  switch (key) {
    case 'loginFreq':
      return round(42 - signal * 34, 0)
    case 'activeUsers':
      return round(92 - signal * 56, 0)
    case 'ticketTrend':
      return round(-8 + signal * 82, 0)
    case 'paymentDelay':
      return round(1 + signal * 44, 0)
    case 'execSponsor':
      return round(Math.max(0, 5.4 - signal * 5), 0)
    default:
      return 0
  }
}

function featureImpact(key, value) {
  if (key === 'loginFreq') {
    return value < 24 ? 'RISK' : 'SAFE'
  }
  if (key === 'activeUsers') {
    return value < 65 ? 'RISK' : 'SAFE'
  }
  if (key === 'ticketTrend') {
    return value > 15 ? 'RISK' : 'SAFE'
  }
  if (key === 'paymentDelay') {
    return value > 10 ? 'RISK' : 'SAFE'
  }
  return value < 2 ? 'RISK' : 'SAFE'
}

function reasonText(key, value) {
  switch (key) {
    case 'loginFreq':
      return `近 30 天登录 ${value} 次，低于同类客户基准 24 次，使用粘性下降`
    case 'activeUsers':
      return `活跃账号占比 ${value}%，较上月下降 6 个百分点，一线使用深度不足`
    case 'ticketTrend':
      return `服务工单量环比 ${value}%，集中在权限配置与第三方集成问题`
    case 'paymentDelay':
      return `最近一期回款逾期 ${value} 天，已超过合同账期 30 天`
    default:
      return `近一季高层互动 ${value} 次，关键决策人覆盖不足，续约推动力减弱`
  }
}

const SUGGESTIONS = {
  HIGH: [
    '48 小时内由客户成功经理上门回访，确认续约决策链与预算',
    '联合产品团队输出价值评估与迁移方案，覆盖高频工单问题',
    '启动高层对话，邀请客户参加云枢用户委员会季度闭门会'
  ],
  MEDIUM: [
    '两周内完成一次业务复盘电话，锁定下一次增购场景',
    '针对高频工单安排专项培训，降低使用阻力',
    '核对合同到期前 90 天续约动作清单并同步销售'
  ],
  LOW: [
    '保持季度回访节奏，关注组织与关键联系人变动',
    '推送新功能与同行业最佳实践，培育增购机会'
  ]
}

function makeFeatures(level, seedValue) {
  const rng = seeded(seedValue)
  const base = level === 'HIGH' ? 0.78 : level === 'MEDIUM' ? 0.46 : 0.18
  const raw = FEATURE_DEFS.map(def => ({
    ...def,
    signal: Math.min(0.97, Math.max(0.03, base + (rng() - 0.5) * 0.42))
  }))
  const total = raw.reduce((sum, item) => sum + item.influence * item.signal, 0)
  return raw
    .map(item => {
      const value = featureValue(item.key, item.signal)
      return {
        key: item.key,
        label: item.label,
        unit: item.unit,
        benchmark: item.benchmark,
        value,
        impact: featureImpact(item.key, value),
        contribution: round(item.influence * item.signal / total * 100, 1)
      }
    })
    .sort((a, b) => b.contribution - a.contribution)
}

function makeCustomer(row, index) {
  const [name, industry, region, owner, arr, level, tags] = row
  const rng = seeded(1200 + index * 37)
  const scoreBase = level === 'HIGH' ? 84 : level === 'MEDIUM' ? 61 : 28
  const churnScore = Math.min(96, Math.max(12, Math.round(scoreBase + (rng() - 0.5) * 14)))
  const healthScore = Math.max(8, Math.min(95, 100 - churnScore - Math.round((rng() - 0.5) * 8)))
  const features = makeFeatures(level, 3300 + index * 53)
  const reasons = features.filter(item => item.impact === 'RISK').slice(0, 3).map(item => reasonText(item.key, item.value))
  const followUps = []
  const status = index % 5 === 0 ? 'FOLLOWING' : 'OPEN'
  if (index % 5 === 0) {
    followUps.push({
      id: `fu_${index}_1`,
      at: isoAgo(3 + (index % 4), 2),
      by: owner,
      channel: FOLLOW_UP_CHANNELS[index % FOLLOW_UP_CHANNELS.length],
      note: '已完成续约前业务复盘，客户关注权限治理与报表口径统一，约定下周输出方案。',
      result: '客户同意安排信息化与财务联合评审'
    })
  }
  if (index % 7 === 0) {
    followUps.push({
      id: `fu_${index}_2`,
      at: isoAgo(9 + (index % 3), 4),
      by: owner,
      channel: 'EMAIL',
      note: '发送季度使用报告与行业标杆案例，抄送客户信息化负责人。',
      result: '客户回复希望补充同业集成案例'
    })
  }
  const activeUsers = features.find(item => item.key === 'activeUsers')?.value || 60
  return {
    id: `cus_${String(index + 1).padStart(3, '0')}`,
    name,
    shortName: name.replace(/(股份有限公司|集团|有限公司|股份)$/, ''),
    industry,
    region,
    owner,
    level,
    churnScore,
    healthScore,
    arr,
    contractStart: `${2023 + (index % 3)}-0${(index % 8) + 1}-01`,
    contractEnd: `2027-0${(index % 9) + 1}-30`,
    renewalDays: 40 + ((index * 17) % 210),
    seats: 120 + ((index * 43) % 900),
    activeUsers,
    lastActiveAt: isoAgo(index % 9, index % 12),
    openTickets: 2 + ((index * 5) % 14),
    nps: level === 'HIGH' ? 12 + (index % 9) : level === 'MEDIUM' ? 28 + (index % 15) : 52 + (index % 20),
    status,
    tags,
    features,
    reasons,
    suggestions: SUGGESTIONS[level],
    contacts: [
      { name: ['张伟', '刘洋', '王倩', '陈立', '周航'][index % 5], title: '信息化总监', phone: `138****${2200 + index}` },
      { name: ['孙敏', '李强', '赵琳', '吴磊'][index % 4], title: '财务共享负责人', phone: `139****${3300 + index}` }
    ],
    followUps,
    updatedAt: isoAgo(index % 2, index % 6)
  }
}

function makeAnomaly(index, seedRow) {
  const [title, metricName, entity, level, deviation, direction, cause, impact] = seedRow
  const status = index === 2 ? 'CONFIRMED' : index === 5 ? 'IGNORED' : 'OPEN'
  const rng = seeded(7700 + index * 29)
  const points = []
  const base = metricName === '回款率' ? 68 : metricName === '毛利率' ? 38 : metricName === '库存周转天数' ? 42 : 1200
  for (let step = 0; step < 14; step += 1) {
    const expected = round(base * (1 + Math.sin(step / 3.1) * 0.03), 1)
    const drift = direction === 'DOWN' ? -1 : 1
    const actual = round(expected * (1 + drift * (0.012 + step * 0.0035) + (rng() - 0.5) * 0.018), 1)
    const spread = metricName === '回款率' ? 2.2 : base * 0.045
    points.push({
      period: `12-${pad(step + 1)}`,
      actual,
      expected,
      lower: round(expected - spread, 1),
      upper: round(expected + spread, 1)
    })
  }
  return {
    id: `ano_${String(index + 1).padStart(3, '0')}`,
    title,
    metric: metricName,
    entity,
    level,
    status,
    deviation,
    direction,
    window: '2026-12-01 ~ 2026-12-14',
    detectedAt: isoAgo(index, index + 1),
    owner: ['财务共享中心', '客户成功部', '供应链运营部', '区域经营部'][index % 4],
    impact,
    cause,
    points,
    related: ['cus_001', 'cus_003', 'cus_007'].slice(0, (index % 3) + 1),
    suggestion: '建议在经营周会上确认异常原因，并对相关客户与合同执行逐项复盘。'
  }
}

// ------------------------------------------------------------------ 审单

export const AUDIT_RULES = [
  { code: 'R-AMT-01', name: '金额超预算阈值', weight: 18, description: '单笔金额超过部门月度预算剩余额度 80%' },
  { code: 'R-INV-02', name: '发票与费用科目不匹配', weight: 22, description: '发票品名与报销费用科目语义不一致' },
  { code: 'R-DUP-03', name: '疑似重复报销', weight: 25, description: '与历史单据在金额、供应商与日期上高度相似' },
  { code: 'R-VEN-04', name: '供应商关联关系', weight: 20, description: '供应商联系人与申请人存在同组织或同通讯录关系' },
  { code: 'R-TIME-05', name: '非常规时段提交', weight: 8, description: '提交时间不在 09:00–21:00 常规工作时段' },
  { code: 'R-TRAVEL-06', name: '差旅标准超标', weight: 12, description: '住宿或交通单价超过城市差旅标准' },
  { code: 'R-CONTRACT-07', name: '合同付款节点未到', weight: 24, description: '付款申请早于合同约定付款节点' },
  { code: 'R-TAX-08', name: '发票税率异常', weight: 15, description: '发票税率与应税服务类型不匹配' }
]

const TICKET_SEED = [
  ['AU-20261219-011', '采购付款', '王敏', '供应链中心 / 采购一部', 1286000, '海川工业设备有限公司', 'HIGH', 'PENDING', 0, 92],
  ['AU-20261219-010', '合同付款', '陈涛', '解决方案中心 / 交付二部', 860000, '北辰智造服务有限公司', 'HIGH', 'PENDING', 0, 88],
  ['AU-20261219-009', '费用报销', '李思', '华东大区 / 客户成功部', 4860.5, '差旅平台', 'LOW', 'PENDING', 0, 24],
  ['AU-20261218-008', '费用报销', '刘洋', '研发中心 / 平台研发部', 18600, '云采办公用品', 'MEDIUM', 'PENDING', 1, 63],
  ['AU-20261218-007', '差旅报销', '周敏', '西部大区 / 区域销售部', 12480, '商旅平台', 'MEDIUM', 'PENDING', 1, 57],
  ['AU-20261218-006', '采购付款', '赵磊', '制造中心 / 设备管理部', 720000, '天工精密仪器有限公司', 'HIGH', 'PENDING', 1, 84],
  ['AU-20261218-005', '费用报销', '孙敏', '财务共享中心 / 费用核算组', 2360, '本地餐饮', 'LOW', 'PENDING', 1, 19],
  ['AU-20261217-004', '合同付款', '王倩', '客户成功部 / 大客户组', 1560000, '华东智造股份有限公司', 'HIGH', 'PENDING', 2, 95],
  ['AU-20261217-003', '差旅报销', '陈立', '人力资源部 / 招聘组', 8940, '商旅平台', 'MEDIUM', 'PENDING', 2, 51],
  ['AU-20261217-002', '费用报销', '吴磊', '供应链中心 / 供应商管理部', 6800, '云采办公用品', 'LOW', 'PENDING', 2, 31],
  ['AU-20261216-001', '费用报销', '张伟', '解决方案中心 / 售前咨询部', 32600, '行业峰会会务组', 'MEDIUM', 'PENDING', 3, 66],
  ['AU-20261215-012', '采购付款', '李强', '制造中心 / 采购二部', 458000, '中原重工备件有限公司', 'MEDIUM', 'APPROVED', 4, 54],
  ['AU-20261215-011', '费用报销', '周航', '华东大区 / 区域销售部', 1580, '差旅平台', 'LOW', 'APPROVED', 4, 16],
  ['AU-20261214-010', '差旅报销', '孙敏', '财务共享中心 / 费用核算组', 22600, '商旅平台', 'HIGH', 'RETURNED', 5, 79],
  ['AU-20261214-009', '合同付款', '王敏', '供应链中心 / 采购一部', 980000, '云岭零售服务有限公司', 'HIGH', 'ESCALATED', 5, 86],
  ['AU-20261213-008', '费用报销', '刘洋', '研发中心 / 平台研发部', 4200, '云采办公用品', 'LOW', 'APPROVED', 6, 22]
]

function ticketRules(level, seedValue, amount, vendor) {
  const rng = seeded(seedValue)
  const hits = level === 'HIGH' ? 3 : level === 'MEDIUM' ? 2 : 1
  const shuffled = [...AUDIT_RULES].sort((a, b) => a.weight - b.weight)
  const selected = []
  while (selected.length < Math.min(5, AUDIT_RULES.length)) {
    const candidate = shuffled[Math.floor(rng() * shuffled.length)]
    if (!selected.some(item => item.code === candidate.code)) {
      selected.push(candidate)
    }
  }
  const ordered = selected.sort((a, b) => b.weight - a.weight)
  return ordered.map((rule, index) => {
    const hit = index < hits
    let evidence = ''
    if (hit) {
      if (rule.code === 'R-AMT-01') {
        evidence = `金额 ¥${Number(amount).toLocaleString('zh-CN')} 占部门月度剩余预算 86%`
      } else if (rule.code === 'R-INV-02') {
        evidence = '发票品名为「办公用品」，报销科目为「业务招待费」'
      } else if (rule.code === 'R-DUP-03') {
        evidence = '与 2026-11-28 单据相似度 91%，金额与供应商一致'
      } else if (rule.code === 'R-VEN-04') {
        evidence = `供应商「${vendor}」联系人与申请人同属集团通讯录`
      } else if (rule.code === 'R-TIME-05') {
        evidence = '提交时间 23:47，超出 09:00–21:00 常规时段'
      } else if (rule.code === 'R-TRAVEL-06') {
        evidence = '住宿单价 ¥860 超过一线城市标准 ¥680'
      } else if (rule.code === 'R-CONTRACT-07') {
        evidence = '合同约定付款节点 2026-12-30，尚未到达'
      } else {
        evidence = '发票税率 1% 与信息技术服务 6% 不匹配'
      }
    }
    return {
      code: rule.code,
      name: rule.name,
      weight: rule.weight,
      description: rule.description,
      hit,
      evidence: hit ? evidence : '本条规则未命中',
      contribution: hit ? rule.weight : 0
    }
  })
}

function makeTicket(row, index) {
  const [id, type, applicant, department, amount, vendor, level, status, daysAgo, riskScore] = row
  const suggestions = {
    HIGH: {
      action: riskScore >= 90 ? 'ESCALATE' : 'RETURN',
      confidence: 0.88,
      reason: riskScore >= 90
        ? '命中重复报销与合同节点规则，金额较大，建议转人工专家复核'
        : '命中金额与发票规则，建议退回补充合同与验收材料'
    },
    MEDIUM: {
      action: 'RETURN',
      confidence: 0.74,
      reason: '命中费用科目与差旅标准规则，建议退回补充说明后重新提交'
    },
    LOW: {
      action: 'APPROVE',
      confidence: 0.93,
      reason: '风险分较低，未命中高权重规则，建议按常规流程通过'
    }
  }
  const types = {
    费用报销: { code: 'EXP', attachments: ['发票影像.pdf', '费用明细.xlsx'] },
    采购付款: { code: 'PO', attachments: ['采购合同.pdf', '验收单.pdf', '发票影像.pdf'] },
    合同付款: { code: 'CTR', attachments: ['合同正文.pdf', '付款节点确认单.pdf'] },
    差旅报销: { code: 'TRV', attachments: ['行程单.pdf', '住宿发票.pdf'] }
  }
  return {
    id,
    type,
    typeCode: types[type]?.code || 'EXP',
    applicant,
    department,
    amount,
    currency: 'CNY',
    vendor,
    level,
    riskScore,
    status,
    submittedAt: isoAgo(daysAgo, (index * 3) % 12),
    summary: `${type} · ${vendor} · ${applicant} 提交`,
    rules: ticketRules(level, 4100 + index * 17, amount, vendor),
    hitCount: level === 'HIGH' ? 3 : level === 'MEDIUM' ? 2 : 1,
    suggestion: suggestions[level],
    attachments: (types[type]?.attachments || []).map((name, position) => ({
      name,
      size: `${84 + position * 46} KB`,
      type: position === 0 ? 'PRIMARY' : 'SUPPORT'
    })),
    history: [
      {
        at: isoAgo(daysAgo, 6),
        actor: applicant,
        action: 'SUBMIT',
        label: '提交单据',
        note: `提交${type}，金额 ¥${Number(amount).toLocaleString('zh-CN')}`
      },
      {
        at: isoAgo(daysAgo, 5),
        actor: '智能审单模型',
        action: 'AUTO_SCAN',
        label: '自动预审',
        note: `命中 ${level === 'HIGH' ? 3 : level === 'MEDIUM' ? 2 : 1} 条规则，风险分 ${riskScore}`
      }
    ],
    reviewedAt: status === 'PENDING' ? '' : isoAgo(Math.max(0, daysAgo - 1), 2),
    reviewer: status === 'PENDING' ? '' : '王敏',
    reviewComment: status === 'PENDING' ? '' : '按预审建议处理，留痕已归档'
  }
}

function createAuditTrail(state) {
  const seeds = [
    ['王敏', 'APPROVE', 'APPROVED', 'AU-20261215-012', '发票与验收单齐全，按常规流程通过'],
    ['李思', 'RETURN', 'RETURNED', 'AU-20261214-010', '差旅住宿超标，退回补充审批单'],
    ['陈涛', 'ESCALATE', 'ESCALATED', 'AU-20261214-009', '合同付款节点存在争议，转法务与财务联合复核'],
    ['王敏', 'APPROVE', 'APPROVED', 'AU-20261213-008', '金额较小且规则全部通过'],
    ['系统', 'AUTO_SCAN', 'PENDING', 'AU-20261219-011', '命中 3 条规则，风险分 92，自动进入高风险队列']
  ]
  return seeds.map(([actor, action, toStatus, ticketId, comment], index) => ({
    id: `tr_${String(index + 1).padStart(3, '0')}`,
    ticketId,
    actor,
    action,
    actionLabel: action === 'APPROVE' ? '通过' : action === 'RETURN' ? '退回' : action === 'ESCALATE' ? '转人工' : '自动预审',
    fromStatus: action === 'AUTO_SCAN' ? 'SUBMITTED' : 'PENDING',
    toStatus,
    comment,
    at: isoAgo(index + 1, index * 2),
    ip: `10.20.${18 + index}.${36 + index}`
  }))
}

// ------------------------------------------------------------------ 问答

const CITATION = {
  salesMetric: {
    id: 'cit_sales_metric',
    type: 'METRIC',
    name: '销售收入',
    ref: 'METRIC-SALES-V3',
    detail: '指标版本 v3，按签收日期确认收入，含税口径折算为不含税金额，单位万元',
    period: '2026-12',
    owner: '数据治理委员会 / 财务 BP'
  },
  salesTable: {
    id: 'cit_sales_table',
    type: 'TABLE',
    name: 'dws_sales_monthly',
    ref: 'dw.dws_sales_monthly',
    detail: '按区域、产品线与客户群汇总的月度销售宽表，T+1 更新，已通过质量规则校验',
    period: '2026-12',
    owner: '数据平台组'
  },
  revenueCaliber: {
    id: 'cit_revenue_caliber',
    type: 'CALIBER',
    name: '收入确认口径',
    ref: 'CAL-REV-2026',
    detail: '以客户签收或服务验收为确认时点；跨期合同按履约进度分摊；折扣与返利冲减收入',
    period: '2026-01 起生效',
    owner: '财务核算中心'
  },
  riskMetric: {
    id: 'cit_churn_metric',
    type: 'METRIC',
    name: '客户流失风险分',
    ref: 'METRIC-CHURN-V2',
    detail: '由登录频次、活跃账号占比、工单趋势、回款逾期与高层互动五类特征加权，月度滚动校准',
    period: '2026-12',
    owner: '客户成功部 / 智能域'
  },
  riskModel: {
    id: 'cit_churn_model',
    type: 'MODEL',
    name: 'ChurnGuard 流失预警模型',
    ref: 'MODEL-CHURN-2.4',
    detail: 'LightGBM 二分类，训练窗口 24 个月，AUC 0.91，按周批量打分',
    period: '2026-12-15 训练',
    owner: '智能域算法组'
  },
  auditQueue: {
    id: 'cit_audit_queue',
    type: 'REPORT',
    name: '待审单据风险队列',
    ref: 'RPT-AUDIT-QUEUE',
    detail: '费用与付款单据进入审批流前的智能预审结果，按风险分降序排列',
    period: '2026-12-19',
    owner: '财务共享中心'
  },
  auditRule: {
    id: 'cit_audit_rule',
    type: 'CALIBER',
    name: '审单规则口径',
    ref: 'CAL-AUDIT-RULES-2026',
    detail: '8 条规则按权重累加风险分，命中 2 条及以上进入人工复核；转人工需保留复核意见',
    period: '2026-10 修订',
    owner: '内控与审计部'
  },
  cashMetric: {
    id: 'cit_cash_metric',
    type: 'METRIC',
    name: '经营现金流',
    ref: 'METRIC-CASHFLOW-V2',
    detail: '经营活动现金流入减流出，剔除票据贴现与内部往来，单位万元',
    period: '2026-12',
    owner: '资金管理部'
  },
  forecastModel: {
    id: 'cit_forecast_model',
    type: 'MODEL',
    name: 'Fusion 集成预测模型',
    ref: 'MODEL-FORECAST-3.1',
    detail: 'Prophet、LightGBM 与 ARIMA 按误差倒数加权，90% 置信区间，季度回测校准',
    period: '2026-12-15 重算',
    owner: '智能域算法组'
  }
}

const SESSION_SEED = [
  {
    id: 'ses_001',
    title: '本月销售收入与同比表现',
    pinned: true,
    messages: [
      {
        id: 'msg_001_1',
        role: 'user',
        text: '本月销售收入完成情况如何？同比与环比分别是多少？',
        at: isoAgo(0, 3)
      },
      {
        id: 'msg_001_2',
        role: 'assistant',
        text: '截至 2026-12-18，集团本月销售收入 4,286.4 万元，同比 +12.4%，环比 +3.1%。\n\n年度累计 4.62 亿元，完成年度目标的 96.3%，按当前在手订单与签收节奏，预计全年可超额完成 1.8%。\n\n增长主要来自云枢套件续约与行业解决方案交付，华东大区贡献 41.2%，华南大区贡献 24.8%。',
        at: isoAgo(0, 3),
        points: [
          { label: '本月销售收入', value: '¥4,286.4 万', note: '同比 +12.4% / 环比 +3.1%' },
          { label: '年度累计', value: '¥4.62 亿', note: '完成年度目标 96.3%' },
          { label: '毛利率', value: '38.7%', note: '较上月 +0.9pct' }
        ],
        citations: [CITATION.salesMetric, CITATION.salesTable, CITATION.revenueCaliber],
        followUps: ['华东大区的贡献是多少？', '毛利率提升主要来自哪些产品线？'],
        latencyMs: 1680
      },
      {
        id: 'msg_001_3',
        role: 'user',
        text: '华东大区的贡献是多少？',
        at: isoAgo(0, 2)
      },
      {
        id: 'msg_001_4',
        role: 'assistant',
        text: '华东大区本月销售收入 1,766.2 万元，占集团 41.2%，同比 +15.8%，高于集团平均 3.4 个百分点。\n\n其中云枢套件 1,024.5 万元，行业解决方案 612.7 万元，增值服务 129.0 万元。客户成功部续约贡献 486 万元，新签贡献 320 万元。',
        at: isoAgo(0, 2),
        points: [
          { label: '华东大区收入', value: '¥1,766.2 万', note: '占集团 41.2%' },
          { label: '同比', value: '+15.8%', note: '高于集团 3.4pct' },
          { label: '续约贡献', value: '¥486 万', note: '续约率 92.4%' }
        ],
        citations: [CITATION.salesMetric, CITATION.salesTable, CITATION.revenueCaliber],
        followUps: ['华东大区续约率趋势如何？', '哪些客户贡献了主要新签？'],
        latencyMs: 1420,
        followUpOf: 'msg_001_1'
      }
    ],
    updatedAt: isoAgo(0, 2)
  },
  {
    id: 'ses_002',
    title: '高流失风险客户跟进建议',
    pinned: false,
    messages: [
      {
        id: 'msg_002_1',
        role: 'user',
        text: '哪些客户的流失风险最高？主要影响特征是什么？',
        at: isoAgo(1, 4)
      },
      {
        id: 'msg_002_2',
        role: 'assistant',
        text: '当前高风险客户 6 家，合计 ARR 2,140 万元，占在管客户 ARR 的 18.6%。风险最高的是华东智造股份有限公司（风险分 92）、北辰新能源科技（89）与恒远医药集团（86）。\n\n共同特征集中在近 30 天登录频次下降、活跃账号占比不足 55%、回款逾期超过 20 天。建议优先安排高层回访并输出续约价值评估。',
        at: isoAgo(1, 4),
        points: [
          { label: '高风险客户', value: '6 家', note: '合计 ARR ¥2,140 万' },
          { label: '最高风险分', value: '92', note: '华东智造股份有限公司' },
          { label: '主要特征', value: '登录频次↓', note: '贡献度 31.4%' }
        ],
        citations: [CITATION.riskMetric, CITATION.riskModel],
        followUps: ['华东智造最近三个月的工单情况？', '生成本周客户成功跟进清单'],
        latencyMs: 1930
      }
    ],
    updatedAt: isoAgo(1, 4)
  },
  {
    id: 'ses_003',
    title: '待审单据风险分布',
    pinned: false,
    messages: [
      {
        id: 'msg_003_1',
        role: 'user',
        text: '当前待审单据里风险最高的是哪几单？',
        at: isoAgo(2, 6)
      },
      {
        id: 'msg_003_2',
        role: 'assistant',
        text: '当前待审 11 单，其中高风险 4 单。风险最高的是 AU-20261217-004（合同付款，风险分 95，命中重复报销与合同节点规则），其次是 AU-20261219-011（采购付款，92）与 AU-20261219-010（合同付款，88）。\n\n4 单高风险合计金额 528.6 万元，建议全部转人工复核，并在处理意见中保留命中规则与证据。',
        at: isoAgo(2, 6),
        points: [
          { label: '待审单据', value: '11 单', note: '高风险 4 单' },
          { label: '最高风险分', value: '95', note: 'AU-20261217-004' },
          { label: '高风险金额', value: '¥528.6 万', note: '建议转人工' }
        ],
        citations: [CITATION.auditQueue, CITATION.auditRule],
        followUps: ['按命中规则统计待审分布', '哪些供应商频繁触发规则？'],
        latencyMs: 1510
      }
    ],
    updatedAt: isoAgo(2, 6)
  },
  {
    id: 'ses_004',
    title: '未来三个月现金流预测',
    pinned: false,
    messages: [
      {
        id: 'msg_004_1',
        role: 'user',
        text: '未来三个月现金流预测与置信区间是多少？',
        at: isoAgo(4, 2)
      },
      {
        id: 'msg_004_2',
        role: 'assistant',
        text: '按 Fusion 集成模型，未来三个月经营现金流预测为 1,086.4 万、1,142.8 万与 1,208.6 万元，90% 置信区间分别为 1,012–1,161 万、1,048–1,238 万与 1,092–1,325 万元。\n\n预测已考虑年末集中回款与一季度交付节奏，若华东大区两笔逾期回款在 12 月底前到账，下月预测可上修约 4.2%。',
        at: isoAgo(4, 2),
        points: [
          { label: '2027-01 预测', value: '¥1,086.4 万', note: '区间 1,012–1,161 万' },
          { label: '2027-02 预测', value: '¥1,142.8 万', note: '区间 1,048–1,238 万' },
          { label: '2027-03 预测', value: '¥1,208.6 万', note: '区间 1,092–1,325 万' }
        ],
        citations: [CITATION.cashMetric, CITATION.forecastModel, CITATION.revenueCaliber],
        followUps: ['如果回款延迟两周，预测会怎么变化？', '现金流预测的主要假设有哪些？'],
        latencyMs: 1760
      }
    ],
    updatedAt: isoAgo(4, 2)
  }
]

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

export function createSeed() {
  const customers = CUSTOMER_SEED.map((row, index) => makeCustomer(row, index))
  const anomalies = [
    makeAnomaly(0, ['华东大区回款率连续两周低于基线', '回款率', '华东大区', 'P1', -18.6, 'DOWN', '前 5 大客户中 2 家延迟付款，账期平均延长 9 天', '预计影响现金流 ¥1,240 万']),
    makeAnomaly(1, ['云枢套件毛利率环比异常下滑', '毛利率', '云枢套件', 'P2', -3.8, 'DOWN', '交付人力投入超预算，外包成本占比上升 6.2 个百分点', '预计影响毛利 ¥286 万']),
    makeAnomaly(2, ['华南大区新签转化率低于预测', '新签转化率', '华南大区', 'P2', -12.4, 'DOWN', '两条重点商机推迟至下季度，售前资源投入不足', '预计影响收入 ¥680 万']),
    makeAnomaly(3, ['库存周转天数高于基线', '库存周转天数', '供应链中心', 'P3', 9.2, 'UP', '备件安全库存策略调整，三个仓库周转放缓', '占用资金约 ¥420 万']),
    makeAnomaly(4, ['西部大区费用率异常上升', '费用率', '西部大区', 'P3', 4.6, 'UP', '区域市场活动集中投放，差旅与会议费用增加', '预计超预算 ¥96 万']),
    makeAnomaly(5, ['客户工单量突增', '工单量', '客户成功部', 'P2', 28.4, 'UP', '版本升级后权限配置类工单集中爆发', '影响 42 家客户，SLA 风险上升'])
  ]

  const tickets = TICKET_SEED.map((row, index) => makeTicket(row, index))

  return {
    forecast: {
      runs: [
        {
          id: 'fr_seed_001',
          metric: 'sales',
          dimension: 'ALL',
          dimensionLabel: '全集团',
          modelId: 'ensemble',
          modelName: 'Fusion 集成加权',
          periods: 6,
          at: isoAgo(1, 5),
          by: '周衡',
          status: 'SUCCESS',
          durationMs: 3120,
          message: '模型重算完成，已刷新预测曲线与置信区间'
        }
      ]
    },
    risk: {
      customers,
      anomalies,
      updatedAt: isoNow()
    },
    audit: {
      tickets,
      trail: createAuditTrail(),
      updatedAt: isoNow()
    },
    assistant: {
      sessions: clone(SESSION_SEED),
      citationLibrary: CITATION
    }
  }
}

export function assistantCitationLibrary() {
  return CITATION
}
