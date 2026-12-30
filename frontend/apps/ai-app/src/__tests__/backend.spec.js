import { describe, expect, it } from 'vitest'
import {
  anomalyKey,
  toAnomalyDetail,
  toAnomalyList,
  toAssistantAnswer,
  toAssistantSession,
  toAssistantSessions,
  toAuditBatchResult,
  toAuditOverview,
  toAuditReviewResult,
  toAuditTicketDetail,
  toForecastOverview,
  toForecastRunResult,
  toRiskCustomerDetail,
  toRiskOverview
} from '../backend'

const modelProfile = {
  id: 'mdl_fcst_sales_lr_tnt_demo',
  code: 'fcst_sales_lr',
  name: '销售预测·线性回归基线',
  targetType: 'SALES',
  algorithm: 'LINEAR_REGRESSION',
  windowSize: 3,
  alpha: 0.4,
  confidenceLevel: 0.95,
  minHistoryPoints: 6,
  status: 'ACTIVE',
  description: '最小二乘趋势外推',
  modelVersion: 1,
  updatedAt: '2026-12-18T09:00:00Z'
}

const forecastRun = {
  id: 'fcst_demo_run_001',
  runNo: 'FC202612180001',
  targetType: 'SALES',
  subjectType: 'REGION',
  subjectId: 'rg_east',
  subjectName: '华东',
  algorithm: 'LINEAR_REGRESSION',
  modelCode: 'fcst_sales_lr',
  horizon: 3,
  periodFrom: '2026-12',
  periodTo: '2027-02',
  historyPoints: 11,
  backtestPoints: 3,
  confidenceLevel: 0.95,
  mape: 1.85,
  biasRate: -1.72,
  accuracyRate: 98.15,
  status: 'SUCCEEDED',
  triggeredBy: 'MANUAL',
  operatorName: '数据运营组',
  createdAt: '2026-12-18T09:00:00Z',
  completedAt: '2026-12-18T09:00:01Z'
}

describe('智能域契约适配层（事实源 ai.yaml）', () => {
  it('预测总览：回测样本转历史、预测点转未来期并保留置信区间', () => {
    const overview = toForecastOverview({
      models: [modelProfile],
      runs: [forecastRun],
      detail: {
        run: forecastRun,
        points: [
          { period: '2026-12', forecastValue: 1308900, lowerBound: 1268900, upperBound: 1348900, actualValue: null },
          { period: '2027-01', forecastValue: 1336900, lowerBound: 1296900, upperBound: 1376900, actualValue: null },
          { period: '2027-02', forecastValue: 1364900, lowerBound: 1324900, upperBound: 1404900, actualValue: null }
        ],
        backtest: [
          { period: '2026-09', actual: 1210000, predicted: 1198900, errorRate: 0.92 },
          { period: '2026-10', actual: 1250000, predicted: 1226900, errorRate: 1.85 },
          { period: '2026-11', actual: 1280000, predicted: 1254900, errorRate: 1.96 }
        ]
      },
      accuracy: { accuracyRate: 98.15, mape: 1.85, biasRate: -1.72, samples: [] },
      query: { metric: 'sales', dimension: 'ALL', periods: 3, modelId: 'fcst_sales_lr' }
    })

    expect(overview.metric).toMatchObject({ key: 'sales', label: '销售收入', unit: '元' })
    expect(overview.dimensionLabel).toBe('华东')
    expect(overview.models[0]).toMatchObject({
      id: 'fcst_sales_lr',
      family: '线性回归',
      accuracy: 98.15,
      mape: 1.85,
      rmse: null
    })
    expect(overview.series).toHaveLength(6)
    expect(overview.series[0]).toMatchObject({
      period: '2026-09', actual: 1210000, fitted: 1198900, forecast: null, isFuture: false
    })
    expect(overview.series[5]).toMatchObject({
      period: '2027-02', forecast: 1364900, lower: 1324900, upper: 1404900, isFuture: true
    })
    expect(overview.summary).toMatchObject({
      nextPeriod: '2026-12',
      forecastValue: 1308900,
      confidence: 95,
      accuracy: 98.15,
      yoy: null
    })
    expect(overview.summary.cumulative3).toBe(4010700)
    expect(overview.run).toMatchObject({
      id: 'fcst_demo_run_001',
      by: '数据运营组',
      durationMs: 1000,
      periods: 3
    })
    expect(overview.dimensions.map(item => item.value)).toContain('REGION:rg_east')
  })

  it('预测总览：无批次时保持空序列并给出默认对象', () => {
    const overview = toForecastOverview({
      models: [modelProfile],
      runs: [],
      detail: null,
      accuracy: null,
      query: { metric: 'cashflow' }
    })
    expect(overview.metric.key).toBe('cashflow')
    expect(overview.series).toHaveLength(0)
    expect(overview.run).toBeNull()
    expect(overview.dimensions[0]).toMatchObject({ value: 'ALL' })
    expect(toForecastRunResult({ overview }).run).toBeNull()
  })

  it('流失分层：按评分分层、聚合特征贡献并映射预警状态', () => {
    const overview = toRiskOverview({
      churn: [
        {
          customerId: 'cus_demo_001',
          customerName: '华辰制造',
          region: '华东',
          level: 'HIGH',
          score: 71.69,
          orderCountRecent: 2,
          orderCountPrevious: 6,
          amountRecent: 180000,
          amountPrevious: 520000,
          complaintCount: 2,
          ticketCount: 3,
          lastOrderPeriod: '2026-07',
          modelCode: 'risk_churn_v1',
          evaluatedAt: '2026-12-18T08:00:00Z',
          features: [
            { code: 'activity', label: '活跃度', weight: 0.25, dimensionScore: 75, contribution: 18.75, value: '距最近成交 4 个月' },
            { code: 'decline', label: '金额下滑', weight: 0.3, dimensionScore: 65.38, contribution: 19.61, value: '近期 18.00 万 / 前期 52.00 万' }
          ]
        },
        {
          customerId: 'cus_demo_002',
          customerName: '恒远软件',
          region: '华南',
          level: 'LOW',
          score: 2.5,
          evaluatedAt: '2026-12-18T08:00:00Z',
          features: [
            { code: 'activity', label: '活跃度', weight: 0.25, dimensionScore: 0, contribution: 0, value: '距最近成交 1 个月' }
          ]
        }
      ],
      alerts: [
        { id: 'alert_demo_004', riskType: 'CHURN', subjectId: 'cus_demo_001', status: 'ACKNOWLEDGED', detectedAt: '2026-12-18T08:00:00Z' }
      ]
    })

    expect(overview.total).toBe(2)
    expect(overview.items[0]).toMatchObject({
      id: 'cus_demo_001',
      level: 'HIGH',
      churnScore: 71.69,
      status: 'FOLLOWING',
      arr: null,
      orderCountRecent: 2,
      lastOrderPeriod: '2026-07'
    })
    expect(overview.items[0].reasons[0]).toContain('活跃度')
    expect(overview.board.find(item => item.level === 'HIGH')).toMatchObject({
      count: 1,
      arr: null,
      avgScore: 71.7
    })
    expect(overview.drivers.find(item => item.key === 'activity')).toMatchObject({
      contribution: 9.4,
      riskCount: 1,
      impact: 'SAFE'
    })
    expect(toRiskCustomerDetail({ customerId: 'cus_demo_003', customerName: '云岭科技', level: 'MEDIUM', score: 38.18 }, null))
      .toMatchObject({ id: 'cus_demo_003', level: 'MEDIUM', churnScore: 38.18, status: 'OPEN', features: [] })
  })

  it('经营异常：偏离率转百分比、严重程度转 P 级、预警状态映射', () => {
    const point = {
      seriesType: 'REVENUE',
      subjectId: 'all',
      subjectName: '全公司',
      period: '2026-09',
      actualValue: 620000,
      expectedValue: 1138333.33,
      deviationRate: -0.4553,
      zscore: -11.1,
      direction: 'LOW',
      severity: 'HIGH',
      method: 'ZSCORE',
      detectedAt: '2026-12-18T08:20:00Z'
    }
    const list = toAnomalyList({
      items: [point],
      alerts: [{ id: 'alert_demo_002', sourceId: anomalyKey(point), status: 'ACKNOWLEDGED' }]
    })

    expect(anomalyKey(point)).toBe('REVENUE:all:2026-09')
    expect(list.items[0]).toMatchObject({
      id: 'REVENUE:all:2026-09',
      level: 'P1',
      severity: 'HIGH',
      status: 'CONFIRMED',
      deviation: -45.53,
      actual: 620000,
      expected: 1138333.33
    })
    expect(list.summary).toMatchObject({ open: 0, p1: 1, confirmed: 1, total: 1 })
    expect(toAnomalyDetail({ point, alert: null }).status).toBe('OPEN')
    expect(toAnomalyDetail({ point: null })).toBeNull()
  })

  it('审单：规则命中转明细、状态映射为页面状态并汇总队列', () => {
    const pending = {
      id: 'case_demo_exp_001',
      caseNo: 'AIC202612150001',
      docType: 'EXPENSE',
      docId: 'exp_demo_001',
      docNo: 'EXP202612010001',
      title: '华东区域客户拜访差旅报销',
      applicantName: '张三',
      department: '财务共享中心',
      amount: 8600,
      currency: 'CNY',
      vendorName: '康辉商旅',
      attachmentCount: 0,
      status: 'PENDING',
      riskScore: 60,
      riskLevel: 'HIGH',
      modelCode: 'rule_model_v1',
      recommendation: '建议退回补充附件并说明超标准原因',
      submittedAt: '2026-12-15T09:00:00Z'
    }
    const findings = [
      {
        id: 'find_demo_exp_limit',
        ruleCode: 'rule_expense_limit',
        findingType: 'LIMIT',
        severity: 'HIGH',
        message: '报销金额 8,600.00 元超过单笔标准 5,000.00 元',
        suggestion: '超标准部分需补充审批说明后再确认',
        evidence: '{"amount":8600.00,"threshold":5000.00}',
        source: 'RULE',
        createdAt: '2026-12-15T09:00:00Z'
      }
    ]
    const reviewed = {
      ...pending,
      id: 'case_demo_inv_001',
      caseNo: 'AIC202612010001',
      docType: 'INVOICE',
      status: 'CONFIRMED',
      riskLevel: 'LOW',
      reviewerName: '赵敏',
      decision: 'CONFIRM',
      reviewComment: '票据齐全，同意确认',
      reviewedAt: '2026-12-16T10:00:00Z'
    }

    const overview = toAuditOverview({ cases: [pending], allCases: [pending, reviewed] })
    expect(overview.items[0]).toMatchObject({
      id: 'case_demo_exp_001',
      no: 'AIC202612150001',
      type: '报销单',
      status: 'PENDING',
      hitCount: null,
      attachmentCount: 0
    })
    expect(overview.summary).toMatchObject({
      pending: 1,
      highRisk: 1,
      reviewedToday: 1,
      avgScore: 60,
      total: 2
    })
    expect(overview.types).toEqual([
      { value: 'EXPENSE', label: '报销单' },
      { value: 'INVOICE', label: '发票' }
    ])
    expect(overview.trail[0]).toMatchObject({
      ticketId: 'case_demo_inv_001',
      actor: '赵敏',
      actionLabel: '通过',
      comment: '票据齐全，同意确认'
    })

    const detail = toAuditTicketDetail({ reviewCase: pending, findings })
    expect(detail.rules[0]).toMatchObject({
      code: 'rule_expense_limit',
      level: 'HIGH',
      hit: true,
      evidence: '{"amount":8600.00,"threshold":5000.00}'
    })
    expect(detail.suggestion).toMatchObject({
      action: null,
      reason: '建议退回补充附件并说明超标准原因'
    })
    expect(detail.trail).toHaveLength(0)

    const review = toAuditReviewResult({ reviewCase: reviewed, findings: [] })
    expect(review.ticket.status).toBe('APPROVED')
    expect(review.trail).toMatchObject({ action: 'APPROVE', toStatus: 'APPROVED' })
    expect(toAuditBatchResult({
      processed: [reviewed],
      skipped: [{ id: 'case_x', reason: '状态已流转' }]
    })).toMatchObject({
      skipped: [{ id: 'case_x', reason: '状态已流转' }],
      trail: []
    })
  })

  it('问答：来源与口径分别映射为引用，NO_DATA 不带引用', () => {
    const record = {
      questionId: 'q_demo_001',
      questionNo: 'QA202612180001',
      question: '华东区域下一季度销售预测是多少？',
      category: 'SALES',
      intent: 'FORECAST',
      status: 'ANSWERED',
      answer: '华东区域 2026-12 至 2027-02 销售预测（线性回归）：2026-12 约 1,308,900.00 元。',
      confidence: 0.92,
      sources: [
        { type: 'FORECAST_RUN', id: 'fcst_demo_run_001', name: '华东区域销售预测 FC202612180001', detail: '线性回归，3 期预测' }
      ],
      calibers: [
        { code: 'forecast_sales', name: '销售预测口径', caliber: '按客户/物料/区域历史序列建模', sourceDomain: 'AI', version: 1 }
      ],
      askedAt: '2026-12-18T11:10:00Z'
    }

    const result = toAssistantAnswer({ record })
    expect(result.answer).toMatchObject({ id: 'q_demo_001', status: 'ANSWERED', confidence: 0.92 })
    expect(result.answer.citations).toHaveLength(2)
    expect(result.answer.citations[0]).toMatchObject({
      type: 'FORECAST_RUN',
      ref: 'fcst_demo_run_001',
      name: '华东区域销售预测 FC202612180001'
    })
    expect(result.answer.citations[1]).toMatchObject({
      type: 'CALIBER',
      ref: 'forecast_sales',
      detail: '按客户/物料/区域历史序列建模（口径版本 v1）'
    })
    expect(result.userMessage).toMatchObject({ role: 'user', text: '华东区域下一季度销售预测是多少？' })

    const noData = toAssistantAnswer({
      record: {
        questionId: 'q_demo_002',
        question: '昨天火星基地的收入是多少？',
        status: 'NO_DATA',
        answer: '当前租户数据中没有与「火星基地」匹配的指标或业务数据。',
        confidence: 0,
        sources: [],
        calibers: [],
        askedAt: '2026-12-18T11:20:00Z'
      }
    })
    expect(noData.answer.status).toBe('NO_DATA')
    expect(noData.answer.citations).toHaveLength(0)

    const sessions = toAssistantSessions({ questions: [record] })
    expect(sessions.items[0]).toMatchObject({ id: 'q_demo_001', messageCount: 2 })
    const session = toAssistantSession({ record })
    expect(session.messages).toHaveLength(2)
    expect(session.messages[0].role).toBe('user')
    expect(session.messages[1].role).toBe('assistant')
  })
})
