// 本地 mock 传输层：与 /api/ai/** 的 REST 约定同形，返回与真实适配层一致的视图模型
// 通过 VITE_AI_MOCK、?aiMock=、localStorage fl.ai.mock 或界面开关显式切换
import {
  assistantCitationLibrary,
  buildForecastOverview,
  createForecastRun,
  createSeed,
  isoNow,
  seeded
} from './data'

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

function includesKeyword(keyword, values) {
  if (!keyword) {
    return true
  }
  const text = String(keyword).trim().toLowerCase()
  return values.some(value => String(value || '').toLowerCase().includes(text))
}

function paginate(items, query = {}, defaultSize = 20) {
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

function riskLevelMeta(level) {
  return level === 'HIGH'
    ? { label: '高风险', tone: 'danger' }
    : level === 'MEDIUM'
      ? { label: '中风险', tone: 'warn' }
      : { label: '低风险', tone: 'ok' }
}

function riskBoard(customers) {
  const total = customers.length || 1
  return ['HIGH', 'MEDIUM', 'LOW'].map(level => {
    const rows = customers.filter(item => item.level === level)
    return {
      level,
      label: riskLevelMeta(level).label,
      tone: riskLevelMeta(level).tone,
      count: rows.length,
      share: Math.round(rows.length / total * 1000) / 10,
      arr: Math.round(rows.reduce((sum, item) => sum + item.arr, 0) * 10) / 10,
      avgScore: rows.length
        ? Math.round(rows.reduce((sum, item) => sum + item.churnScore, 0) / rows.length)
        : 0
    }
  })
}

function riskDrivers(customers) {
  const focus = customers.filter(item => item.level !== 'LOW')
  const rows = focus.length ? focus : customers
  const total = rows.length || 1
  return ['loginFreq', 'activeUsers', 'ticketTrend', 'paymentDelay', 'execSponsor'].map(key => {
    const sample = rows.map(item => item.features.find(feature => feature.key === key)).filter(Boolean)
    const contribution = sample.reduce((sum, item) => sum + item.contribution, 0) / total
    const riskCount = sample.filter(item => item.impact === 'RISK').length
    return {
      key,
      label: sample[0]?.label || key,
      contribution: Math.round(contribution * 10) / 10,
      benchmark: sample[0]?.benchmark || '',
      impact: riskCount > sample.length / 2 ? 'RISK' : 'SAFE',
      riskCount
    }
  }).sort((a, b) => b.contribution - a.contribution)
}

function auditSummary(tickets) {
  const pending = tickets.filter(item => item.status === 'PENDING')
  const high = pending.filter(item => item.level === 'HIGH')
  return {
    pending: pending.length,
    highRisk: high.length,
    reviewedToday: tickets.filter(item => item.status !== 'PENDING').length,
    avgScore: pending.length
      ? Math.round(pending.reduce((sum, item) => sum + item.riskScore, 0) / pending.length)
      : 0,
    pendingAmount: Math.round(pending.reduce((sum, item) => sum + item.amount, 0)),
    highRiskAmount: Math.round(high.reduce((sum, item) => sum + item.amount, 0)),
    total: tickets.length
  }
}

function sessionMeta(session) {
  return {
    id: session.id,
    title: session.title,
    pinned: Boolean(session.pinned),
    messageCount: session.messages.length,
    updatedAt: session.updatedAt,
    lastQuestion: [...session.messages].reverse().find(item => item.role === 'user')?.text || ''
  }
}

function formatWan(value, digits = 1) {
  return `${Number(value).toLocaleString('zh-CN', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits
  })} 万元`
}

function salesAnswer(state) {
  const forecast = buildForecastOverview(state, { metric: 'sales', periods: 6, modelId: 'ensemble' })
  const next = forecast.summary
  return {
    text: `截至今日，集团本月销售收入 4,286.4 万元，同比 +12.4%，环比 +3.1%，年度累计 4.62 亿元，完成年度目标的 96.3%。\n\n按 Fusion 集成模型，下期（${next.nextPeriod}）销售收入预测为 ${formatWan(next.forecastValue)}，90% 置信区间 ${formatWan(next.lower)}–${formatWan(next.upper)}，环比 ${next.mom > 0 ? '+' : ''}${next.mom}%。增长主要来自云枢套件续约与行业解决方案交付。`,
    points: [
      { label: '本月销售收入', value: '¥4,286.4 万', note: '同比 +12.4% / 环比 +3.1%' },
      { label: '年度累计', value: '¥4.62 亿', note: '完成年度目标 96.3%' },
      { label: `下期预测（${next.nextPeriod}）`, value: `¥${next.forecastValue} 万`, note: `区间 ${next.lower}–${next.upper} 万` }
    ],
    citations: [
      state.assistant.citationLibrary.salesMetric,
      state.assistant.citationLibrary.salesTable,
      state.assistant.citationLibrary.revenueCaliber
    ],
    followUps: ['华东大区的贡献是多少？', '毛利率提升主要来自哪些产品线？']
  }
}

function cashflowAnswer(state) {
  const forecast = buildForecastOverview(state, { metric: 'cashflow', periods: 6, modelId: 'ensemble' })
  const points = forecast.series.filter(item => item.isFuture).slice(0, 3)
  return {
    text: `按 Fusion 集成模型，未来三个月经营现金流预测分别为 ${formatWan(points[0]?.forecast)}、${formatWan(points[1]?.forecast)} 与 ${formatWan(points[2]?.forecast)}。\n\n90% 置信区间分别为 ${points[0]?.lower}–${points[0]?.upper} 万元、${points[1]?.lower}–${points[1]?.upper} 万元与 ${points[2]?.lower}–${points[2]?.upper} 万元。模型已考虑年末集中回款与一季度交付节奏，若华东大区两笔逾期回款在月底前到账，下月预测可上修约 4.2%。`,
    points: points.map(item => ({
      label: `${item.period} 预测`,
      value: `¥${item.forecast} 万`,
      note: `区间 ${item.lower}–${item.upper} 万`
    })),
    citations: [
      state.assistant.citationLibrary.cashMetric,
      state.assistant.citationLibrary.forecastModel,
      state.assistant.citationLibrary.revenueCaliber
    ],
    followUps: ['如果回款延迟两周，预测会怎么变化？', '现金流预测的主要假设有哪些？']
  }
}

function riskAnswer(state) {
  const board = riskBoard(state.risk.customers)
  const high = board.find(item => item.level === 'HIGH')
  const top = [...state.risk.customers].sort((a, b) => b.churnScore - a.churnScore).slice(0, 3)
  const drivers = riskDrivers(state.risk.customers).slice(0, 3)
  return {
    text: `当前高风险客户 ${high?.count || 0} 家，合计 ARR ${high?.arr || 0} 万元，占在管客户 ARR 的 ${high?.share || 0}%。风险最高的是${top[0]?.name}（风险分 ${top[0]?.churnScore}）、${top[1]?.name}（${top[1]?.churnScore}）与${top[2]?.name}（${top[2]?.churnScore}）。\n\n共同特征集中在${drivers.map(item => item.label).join('、')}，其中「${drivers[0]?.label}」平均贡献度 ${drivers[0]?.contribution}%。建议优先安排高层回访，并输出续约价值评估与问题闭环计划。`,
    points: [
      { label: '高风险客户', value: `${high?.count || 0} 家`, note: `合计 ARR ¥${high?.arr || 0} 万` },
      { label: '最高风险分', value: `${top[0]?.churnScore || 0}`, note: top[0]?.name || '' },
      { label: '首要特征', value: drivers[0]?.label || '', note: `贡献度 ${drivers[0]?.contribution || 0}%` }
    ],
    citations: [state.assistant.citationLibrary.riskMetric, state.assistant.citationLibrary.riskModel],
    followUps: [`${top[0]?.shortName}最近三个月的工单情况？`, '生成本周客户成功跟进清单']
  }
}

function auditAnswer(state) {
  const pending = state.audit.tickets.filter(item => item.status === 'PENDING')
  const high = pending.filter(item => item.level === 'HIGH').sort((a, b) => b.riskScore - a.riskScore)
  const leader = high[0]
  const totalAmount = high.reduce((sum, item) => sum + item.amount, 0)
  return {
    text: `当前待审单据 ${pending.length} 单，其中高风险 ${high.length} 单。风险最高的是 ${leader?.id}（${leader?.type}，风险分 ${leader?.riskScore}，命中「${leader?.rules.find(rule => rule.hit)?.name || '规则'}」），其次是 ${high[1]?.id || '—'}（${high[1]?.riskScore || '—'}）与 ${high[2]?.id || '—'}（${high[2]?.riskScore || '—'}）。\n\n高风险单据合计金额 ¥${(totalAmount / 10000).toFixed(1)} 万元，建议全部转人工复核，并在处理意见中保留命中规则与证据，审计留痕将同步归档。`,
    points: [
      { label: '待审单据', value: `${pending.length} 单`, note: `高风险 ${high.length} 单` },
      { label: '最高风险分', value: `${leader?.riskScore || 0}`, note: leader?.id || '' },
      { label: '高风险金额', value: `¥${(totalAmount / 10000).toFixed(1)} 万`, note: '建议转人工复核' }
    ],
    citations: [state.assistant.citationLibrary.auditQueue, state.assistant.citationLibrary.auditRule],
    followUps: ['按命中规则统计待审分布', '哪些供应商频繁触发规则？']
  }
}

function forecastAnswer(state) {
  const forecast = buildForecastOverview(state, { metric: 'sales', periods: 6, modelId: 'ensemble' })
  const future = forecast.series.filter(item => item.isFuture).slice(0, 3)
  return {
    text: `按 Fusion 集成模型（回测准确率 ${forecast.summary.accuracy}%），未来三个月销售收入预测为 ${future.map(item => formatWan(item.forecast)).join('、')}。\n\n90% 置信区间随预测步长逐步扩大：${future[0]?.lower}–${future[0]?.upper} 万元（首月）、${future[2]?.lower}–${future[2]?.upper} 万元（第三月）。模型综合 Prophet、LightGBM 与 ARIMA，季度滚动校准。`,
    points: future.map(item => ({
      label: `${item.period} 预测`,
      value: `¥${item.forecast} 万`,
      note: `区间 ${item.lower}–${item.upper} 万`
    })),
    citations: [
      state.assistant.citationLibrary.forecastModel,
      state.assistant.citationLibrary.salesMetric,
      state.assistant.citationLibrary.revenueCaliber
    ],
    followUps: ['如果汇率波动 3%，预测会怎么变化？', '手动重算会影响已发布的预测吗？']
  }
}

function marginAnswer(state) {
  const forecast = buildForecastOverview(state, { metric: 'sales', periods: 6, modelId: 'ensemble' })
  return {
    text: '本月集团毛利率 38.7%，较上月提升 0.9 个百分点，主要由云枢套件订阅收入占比提升与交付成本优化贡献。\n\n行业解决方案毛利率 31.2%，仍低于集团平均，主要受两个项目外包人力投入影响；增值服务毛利率 46.8%，保持稳定。建议在经营例会上复核解决方案交付资源投入与外包成本。',
    points: [
      { label: '集团毛利率', value: '38.7%', note: '环比 +0.9pct' },
      { label: '云枢套件', value: '42.4%', note: '订阅收入占比提升' },
      { label: '行业解决方案', value: '31.2%', note: '外包成本偏高' }
    ],
    citations: [
      state.assistant.citationLibrary.salesMetric,
      state.assistant.citationLibrary.revenueCaliber,
      state.assistant.citationLibrary.salesTable
    ],
    followUps: [`${forecast.summary.nextPeriod} 的毛利预测是多少？`, '哪些项目的交付成本超预算？']
  }
}

function fallbackAnswer() {
  return {
    text: '我可以基于丰麟云枢的统一指标口径回答经营预测、客户流失、经营异常、智能审单与现金流相关问题。\n\n例如可以问「本月销售收入完成情况如何」「哪些客户流失风险最高」「待审单据风险分布」或「未来三个月现金流预测」。每条答案都会附上指标、数据表与口径引用，便于回到原始数据核对。',
    points: [],
    citations: [assistantCitationLibrary().salesMetric, assistantCitationLibrary().revenueCaliber],
    followUps: ['本月销售收入完成情况如何？', '哪些客户的流失风险最高？']
  }
}

function buildAnswer(state, question) {
  const text = String(question || '').toLowerCase()
  if (/(现金流|回款|资金)/.test(text)) {
    return cashflowAnswer(state)
  }
  if (/(流失|风险客户|客户风险|churn)/.test(text)) {
    return riskAnswer(state)
  }
  if (/(审单|待审|报销单|单据|审核)/.test(text)) {
    return auditAnswer(state)
  }
  if (/(毛利|成本|利润)/.test(text)) {
    return marginAnswer(state)
  }
  if (/(预测|forecast)/.test(text) && !/(销售|收入)/.test(text)) {
    return forecastAnswer(state)
  }
  if (/(销售|收入|营收|业绩)/.test(text)) {
    return salesAnswer(state)
  }
  return fallbackAnswer()
}

function sessionTitle(question) {
  const text = String(question || '').trim()
  return text.length > 18 ? `${text.slice(0, 18)}…` : text || '新的对话'
}

export function createMockTransport({ latency = 260 } = {}) {
  const state = createSeed()
  let sequence = 0

  function nextId(prefix) {
    sequence += 1
    return `${prefix}_${Date.now().toString(36)}${sequence}`
  }

  function findTicket(id) {
    const ticket = state.audit.tickets.find(item => item.id === id)
    if (!ticket) {
      throw fail(404, 'FL404404', '单据不存在或已被归档')
    }
    return ticket
  }

  function reviewTicket(ticket, action, comment, actor) {
    if (ticket.status !== 'PENDING') {
      throw fail(409, 'FL409409', '该单据已完成复核，不能重复处理')
    }
    const mapping = {
      APPROVE: { status: 'APPROVED', label: '通过' },
      RETURN: { status: 'RETURNED', label: '退回' },
      ESCALATE: { status: 'ESCALATED', label: '转人工' }
    }
    const target = mapping[action]
    if (!target) {
      throw fail(400, 'FL400400', '不支持的复核动作')
    }
    const fromStatus = ticket.status
    ticket.status = target.status
    ticket.reviewedAt = isoNow()
    ticket.reviewer = actor || '当前用户'
    ticket.reviewComment = String(comment || '').trim()
    ticket.history.push({
      at: ticket.reviewedAt,
      actor: ticket.reviewer,
      action,
      label: target.label,
      note: ticket.reviewComment || `按建议${target.label}`
    })
    const trail = {
      id: nextId('tr'),
      ticketId: ticket.id,
      actor: ticket.reviewer,
      action,
      actionLabel: target.label,
      fromStatus,
      toStatus: target.status,
      comment: ticket.reviewComment || '未填写复核意见',
      at: ticket.reviewedAt,
      ip: '10.20.18.36'
    }
    state.audit.trail.unshift(trail)
    state.audit.updatedAt = isoNow()
    return trail
  }

  return {
    handles(path) {
      return String(path || '').startsWith('/api/ai/')
    },

    async handle(path, { method = 'GET', body = {}, actor = '当前用户' } = {}) {
      if (latency) {
        await delay(latency)
      }
      const { pathname, query } = splitPath(path)
      const verb = String(method).toUpperCase()

      // ---------------------------------------------------------- 预测
      if (pathname === '/api/ai/forecast/overview' && verb === 'GET') {
        return buildForecastOverview(state, {
          metric: query.metric,
          dimension: query.dimension,
          periods: query.periods,
          modelId: query.modelId
        })
      }

      if (pathname === '/api/ai/forecast/runs' && verb === 'POST') {
        const run = createForecastRun(state, body, actor)
        const overview = buildForecastOverview(state, {
          metric: body.metric,
          dimension: body.dimension,
          periods: body.periods,
          modelId: body.modelId
        })
        return { run, overview }
      }

      // ---------------------------------------------------------- 风险
      if (pathname === '/api/ai/risk/customers' && verb === 'GET') {
        const level = query.level || 'ALL'
        const rows = state.risk.customers.filter(item => {
          if (level && level !== 'ALL' && item.level !== level) {
            return false
          }
          if (query.owner && item.owner !== query.owner) {
            return false
          }
          return includesKeyword(query.keyword, [item.name, item.industry, item.owner, item.region])
        })
        const sorted = [...rows].sort((a, b) => b.churnScore - a.churnScore)
        return {
          items: paginate(sorted, query, 20).items.map(item => ({
            ...item,
            features: item.features,
            reasons: item.reasons
          })),
          total: sorted.length,
          board: riskBoard(state.risk.customers),
          drivers: riskDrivers(state.risk.customers),
          owners: [...new Set(state.risk.customers.map(item => item.owner))],
          updatedAt: state.risk.updatedAt
        }
      }

      const customerMatch = pathname.match(/^\/api\/ai\/risk\/customers\/([^/]+)(?:\/(follow-ups))?$/)
      if (customerMatch) {
        const customer = state.risk.customers.find(item => item.id === customerMatch[1])
        if (!customer) {
          throw fail(404, 'FL404404', '客户不存在或已移出风险名单')
        }
        if (!customerMatch[2] && verb === 'GET') {
          return customer
        }
        if (customerMatch[2] === 'follow-ups' && verb === 'POST') {
          if (!body.note || !String(body.note).trim()) {
            throw fail(400, 'FL400400', '请填写跟进记录后再提交')
          }
          const followUp = {
            id: nextId('fu'),
            at: isoNow(),
            by: actor,
            channel: body.channel || 'PHONE',
            note: String(body.note).trim(),
            result: body.result || '',
            nextAction: body.nextAction || ''
          }
          customer.followUps.unshift(followUp)
          customer.status = 'FOLLOWING'
          customer.updatedAt = isoNow()
          return { followUp, customer }
        }
      }

      if (pathname === '/api/ai/risk/anomalies' && verb === 'GET') {
        const level = query.level || 'ALL'
        const status = query.status || 'ALL'
        const rows = state.risk.anomalies.filter(item => {
          if (level !== 'ALL' && item.level !== level) {
            return false
          }
          if (status !== 'ALL' && item.status !== status) {
            return false
          }
          return includesKeyword(query.keyword, [item.title, item.metric, item.entity])
        })
        return {
          items: rows.map(({ points, ...rest }) => rest),
          total: rows.length,
          summary: {
            open: state.risk.anomalies.filter(item => item.status === 'OPEN').length,
            p1: state.risk.anomalies.filter(item => item.level === 'P1').length,
            confirmed: state.risk.anomalies.filter(item => item.status === 'CONFIRMED').length,
            total: state.risk.anomalies.length
          },
          updatedAt: state.risk.updatedAt
        }
      }

      const anomalyMatch = pathname.match(/^\/api\/ai\/risk\/anomalies\/([^/]+)$/)
      if (anomalyMatch && verb === 'GET') {
        const anomaly = state.risk.anomalies.find(item => item.id === anomalyMatch[1])
        if (!anomaly) {
          throw fail(404, 'FL404404', '异常事件不存在')
        }
        return {
          ...anomaly,
          relatedCustomers: anomaly.related
            .map(id => state.risk.customers.find(item => item.id === id))
            .filter(Boolean)
            .map(item => ({ id: item.id, name: item.name, level: item.level, churnScore: item.churnScore }))
        }
      }

      if (pathname === '/api/ai/risk/anomalies/summary' && verb === 'GET') {
        return {
          summary: {
            open: state.risk.anomalies.filter(item => item.status === 'OPEN').length,
            p1: state.risk.anomalies.filter(item => item.level === 'P1').length
          }
        }
      }

      // ---------------------------------------------------------- 审单
      if (pathname === '/api/ai/audit/overview' && verb === 'GET') {
        const status = query.status || 'ALL'
        const level = query.level || 'ALL'
        const rows = state.audit.tickets.filter(item => {
          if (status !== 'ALL' && item.status !== status) {
            return false
          }
          if (level !== 'ALL' && item.level !== level) {
            return false
          }
          if (query.type && item.type !== query.type) {
            return false
          }
          return includesKeyword(query.keyword, [item.id, item.applicant, item.department, item.vendor, item.type])
        })
        const sorted = [...rows].sort((a, b) => b.riskScore - a.riskScore)
        return {
          items: sorted,
          total: sorted.length,
          summary: auditSummary(state.audit.tickets),
          types: [...new Set(state.audit.tickets.map(item => item.type))],
          trail: state.audit.trail.slice(0, 10),
          updatedAt: state.audit.updatedAt
        }
      }

      const ticketMatch = pathname.match(/^\/api\/ai\/audit\/tickets\/([^/]+)$/)
      if (ticketMatch && verb === 'GET') {
        const ticket = findTicket(ticketMatch[1])
        return {
          ...ticket,
          trail: state.audit.trail.filter(item => item.ticketId === ticket.id)
        }
      }

      const reviewMatch = pathname.match(/^\/api\/ai\/audit\/tickets\/([^/]+)\/review$/)
      if (reviewMatch && verb === 'POST') {
        const ticket = findTicket(reviewMatch[1])
        const trail = reviewTicket(ticket, body.action, body.comment, actor)
        return {
          ticket,
          trail,
          summary: auditSummary(state.audit.tickets)
        }
      }

      if ((pathname === '/api/ai/audit/reviews/batch' || pathname === '/api/ai/audit/batch-review') && verb === 'POST') {
        const ids = Array.isArray(body.ids) ? body.ids : []
        if (!ids.length) {
          throw fail(400, 'FL400400', '请先勾选待审单据')
        }
        if (!body.action) {
          throw fail(400, 'FL400400', '请选择批量处理动作')
        }
        const processed = []
        const skipped = []
        ids.forEach(id => {
          const ticket = state.audit.tickets.find(item => item.id === id)
          if (!ticket || ticket.status !== 'PENDING') {
            skipped.push({ id, reason: ticket ? '已完成复核' : '单据不存在' })
            return
          }
          try {
            reviewTicket(ticket, body.action, body.comment, actor)
            processed.push(id)
          } catch (error) {
            skipped.push({ id, reason: error.message })
          }
        })
        return {
          processed,
          skipped,
          summary: auditSummary(state.audit.tickets),
          trail: state.audit.trail.slice(0, 10)
        }
      }

      // ---------------------------------------------------------- 问答
      if (pathname === '/api/ai/assistant/sessions' && verb === 'GET') {
        const sessions = [...state.assistant.sessions]
          .sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt))
          .map(sessionMeta)
        return { items: sessions, total: sessions.length }
      }

      const sessionMatch = pathname.match(/^\/api\/ai\/assistant\/sessions\/([^/]+)$/)
      if (sessionMatch && verb === 'GET') {
        const session = state.assistant.sessions.find(item => item.id === sessionMatch[1])
        if (!session) {
          throw fail(404, 'FL404404', '会话不存在或已删除')
        }
        return session
      }

      if (pathname === '/api/ai/assistant/ask' && verb === 'POST') {
        const question = String(body.question || '').trim()
        if (!question) {
          throw fail(400, 'FL400400', '请输入问题后再发送')
        }
        let session = body.sessionId
          ? state.assistant.sessions.find(item => item.id === body.sessionId)
          : null
        if (!session) {
          session = {
            id: nextId('ses'),
            title: sessionTitle(question),
            pinned: false,
            messages: [],
            updatedAt: isoNow()
          }
          state.assistant.sessions.unshift(session)
        }
        const askedAt = isoNow()
        const userMessage = {
          id: nextId('msg'),
          role: 'user',
          text: question,
          at: askedAt
        }
        session.messages.push(userMessage)
        const rng = seeded(question.length * 97 + session.messages.length * 13)
        const answerSource = buildAnswer(state, question)
        const answer = {
          id: nextId('msg'),
          role: 'assistant',
          text: answerSource.text,
          at: isoNow(),
          points: answerSource.points,
          citations: answerSource.citations.filter(Boolean),
          followUps: answerSource.followUps,
          latencyMs: 1200 + Math.floor(rng() * 900),
          followUpOf: body.followUpOf || ''
        }
        session.messages.push(answer)
        session.updatedAt = answer.at
        if (session.title === '新的对话' || !session.title) {
          session.title = sessionTitle(question)
        }
        return {
          sessionId: session.id,
          session: sessionMeta(session),
          userMessage,
          answer
        }
      }

      throw fail(404, 'FL404404', `智能域接口不存在：${pathname}`)
    }
  }
}
