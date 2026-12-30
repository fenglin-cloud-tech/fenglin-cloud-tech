// 智能域微应用常量：页签、权限点、演示视角与筛选枚举
// 权限命名遵循平台约定：ai:<domain>:<action>，支持域通配 ai:forecast:* 与全局通配 ai:* / *

export const AI_PERMISSIONS = {
  FORECAST_READ: 'ai:forecast:read',
  FORECAST_RUN: 'ai:forecast:run',
  RISK_READ: 'ai:risk:read',
  AUDIT_READ: 'ai:audit:read',
  AUDIT_REVIEW: 'ai:audit:review',
  ASSISTANT_ASK: 'ai:assistant:ask'
}

export const ALL_AI_PERMISSIONS = Object.values(AI_PERMISSIONS)

export const MODULES = [
  {
    key: 'forecast',
    label: '经营预测',
    short: '预测',
    kicker: 'FORECAST STUDIO',
    icon: '01',
    permission: AI_PERMISSIONS.FORECAST_READ,
    description: '销售与现金流的多模型滚动预测，实际与预测同图对比并给出置信区间，支持维度、期间与模型切换及手动重算。'
  },
  {
    key: 'risk',
    label: '风险预警',
    short: '风险',
    kicker: 'RISK RADAR',
    icon: '02',
    permission: AI_PERMISSIONS.RISK_READ,
    description: '客户流失分层与特征贡献解释，经营指标异常检测与序列对比，支撑客户成功与经营复盘的日常动作。'
  },
  {
    key: 'audit',
    label: '智能审单',
    short: '审单',
    kicker: 'AUDIT COPILOT',
    icon: '03',
    permission: AI_PERMISSIONS.AUDIT_READ,
    description: '待审单据按风险分排序，逐条展示命中规则、证据与建议动作，支持单人复核、批量处理与全量审计留痕。'
  },
  {
    key: 'assistant',
    label: '智能问答',
    short: '问答',
    kicker: 'ASK FENGLIN',
    icon: '04',
    permission: AI_PERMISSIONS.ASSISTANT_ASK,
    description: '用自然语言查询经营数据，答案附带指标来源与统计口径引用，可连续追问并回溯历史会话。'
  }
]

export const MODULE_MAP = Object.fromEntries(MODULES.map(module => [module.key, module]))

export const PERSONAS = [
  {
    key: 'analyst',
    label: '智能分析员',
    description: '预测、风险、审单与问答全部可用，可手动重算模型并复核单据',
    permissions: [...ALL_AI_PERMISSIONS]
  },
  {
    key: 'forecaster',
    label: '预测分析师',
    description: '可运行预测模型、查看风险与问答；无审单入口',
    permissions: [
      AI_PERMISSIONS.FORECAST_READ,
      AI_PERMISSIONS.FORECAST_RUN,
      AI_PERMISSIONS.RISK_READ,
      AI_PERMISSIONS.ASSISTANT_ASK
    ]
  },
  {
    key: 'auditor',
    label: '风控审单员',
    description: '可查看风险与审单并执行通过 / 退回 / 转人工；预测只读不重算',
    permissions: [
      AI_PERMISSIONS.FORECAST_READ,
      AI_PERMISSIONS.RISK_READ,
      AI_PERMISSIONS.AUDIT_READ,
      AI_PERMISSIONS.AUDIT_REVIEW,
      AI_PERMISSIONS.ASSISTANT_ASK
    ]
  },
  {
    key: 'viewer',
    label: '只读访客',
    description: '可浏览预测、风险与审单结果并提问，不能重算模型或复核单据',
    permissions: [
      AI_PERMISSIONS.FORECAST_READ,
      AI_PERMISSIONS.RISK_READ,
      AI_PERMISSIONS.AUDIT_READ,
      AI_PERMISSIONS.ASSISTANT_ASK
    ]
  },
  {
    key: 'none',
    label: '未授权账号',
    description: '未授予任何 ai:* 权限，用于验证页签隐藏与权限说明',
    permissions: []
  }
]

export const PERMISSION_LABELS = {
  [AI_PERMISSIONS.FORECAST_READ]: '查看经营预测',
  [AI_PERMISSIONS.FORECAST_RUN]: '手动重算预测模型',
  [AI_PERMISSIONS.RISK_READ]: '查看风险预警与客户流失名单',
  [AI_PERMISSIONS.AUDIT_READ]: '查看智能审单队列',
  [AI_PERMISSIONS.AUDIT_REVIEW]: '复核与批量处理待审单据',
  [AI_PERMISSIONS.ASSISTANT_ASK]: '使用智能问答'
}

export function permissionLabel(permission) {
  return PERMISSION_LABELS[permission] || permission
}

// ------------------------------------------------------------------ 预测

export const FORECAST_METRICS = [
  { value: 'sales', label: '销售收入', unit: '万元', format: 'currency' },
  { value: 'cashflow', label: '经营现金流', unit: '万元', format: 'currency' }
]

export const FORECAST_PERIODS = [
  { value: 6, label: '未来 6 个月' },
  { value: 9, label: '未来 9 个月' },
  { value: 12, label: '未来 12 个月' }
]

// ------------------------------------------------------------------ 风险

export const RISK_LEVELS = [
  { value: 'HIGH', label: '高风险', tone: 'danger' },
  { value: 'MEDIUM', label: '中风险', tone: 'warn' },
  { value: 'LOW', label: '低风险', tone: 'ok' }
]

export const RISK_LEVEL_MAP = Object.fromEntries(RISK_LEVELS.map(item => [item.value, item]))

export const RISK_TABS = [
  { key: 'churn', label: '客户流失风险' },
  { key: 'anomaly', label: '经营异常检测' }
]

export const FOLLOW_UP_CHANNELS = [
  { value: 'PHONE', label: '电话' },
  { value: 'EMAIL', label: '邮件' },
  { value: 'WECHAT', label: '企业微信' },
  { value: 'VISIT', label: '上门拜访' }
]

export const ANOMALY_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'OPEN', label: '待确认' },
  { value: 'CONFIRMED', label: '已确认' },
  { value: 'IGNORED', label: '已忽略' }
]

export const ANOMALY_LEVELS = [
  { value: 'ALL', label: '全部级别' },
  { value: 'P1', label: 'P1 紧急' },
  { value: 'P2', label: 'P2 重要' },
  { value: 'P3', label: 'P3 关注' }
]

// ------------------------------------------------------------------ 审单

export const AUDIT_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PENDING', label: '待审' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'RETURNED', label: '已退回' },
  { value: 'ESCALATED', label: '转人工' }
]

export const AUDIT_RISK_LEVELS = [
  { value: 'ALL', label: '全部风险' },
  { value: 'HIGH', label: '高风险' },
  { value: 'MEDIUM', label: '中风险' },
  { value: 'LOW', label: '低风险' }
]

export const AUDIT_ACTIONS = [
  {
    value: 'APPROVE',
    label: '通过',
    tone: 'ok',
    description: '确认单据合规，写入审批结果与审计留痕'
  },
  {
    value: 'RETURN',
    label: '退回',
    tone: 'warn',
    description: '退回申请人补充材料，保留命中规则与复核意见'
  },
  {
    value: 'ESCALATE',
    label: '转人工',
    tone: 'info',
    description: '升级至人工专家复核，进入转人工队列'
  }
]

export const AUDIT_ACTION_MAP = Object.fromEntries(AUDIT_ACTIONS.map(item => [item.value, item]))

export const AUDIT_STATUS_LABELS = {
  PENDING: '待审',
  APPROVED: '已通过',
  RETURNED: '已退回',
  ESCALATED: '转人工'
}

// ------------------------------------------------------------------ 问答

export const ASSISTANT_STARTERS = [
  '本月销售收入完成情况如何？同比与环比分别是多少？',
  '哪些客户的流失风险最高？主要影响特征是什么？',
  '当前待审单据里风险最高的是哪几单？',
  '未来三个月现金流预测与置信区间是多少？'
]

export const ASSISTANT_SCOPES = [
  { value: 'GROUP', label: '集团口径' },
  { value: 'REGION', label: '区域口径' }
]

export const ANSWER_SOURCE_TYPES = {
  METRIC: '指标',
  TABLE: '数据表',
  CALIBER: '口径',
  REPORT: '报表',
  MODEL: '模型',
  // 契约 AnswerSource.type 枚举
  OBSERVATION_SERIES: '数据序列',
  FORECAST_RUN: '预测批次',
  CHURN_SCORE: '流失评分',
  ANOMALY_POINT: '异常点',
  REVIEW_RULE_SET: '审单规则',
  REVIEW_CASE: '审单批次',
  AI_RISK_MODEL: '风险模型'
}
