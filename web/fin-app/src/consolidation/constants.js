// 集团合并常量：权限点、合并方法、内部交易/抵消状态与披露口径
// 真实模式接口位于 /api/fin/consolidation/**，与财务会计共用同一租户与登录态

export const CONSOLIDATION_PERMISSIONS = {
  READ: 'fin:consolidation:read',
  WRITE: 'fin:consolidation:write',
  // 契约权限点为 fin:consolidation:run（执行合并批次），覆盖抵消分录过账与合并运行
  APPROVE: 'fin:consolidation:run'
}

export const CONSOLIDATION_PERMISSION_LABELS = {
  [CONSOLIDATION_PERMISSIONS.READ]: '查看集团合并',
  [CONSOLIDATION_PERMISSIONS.WRITE]: '维护内部交易对账与抵消分录',
  [CONSOLIDATION_PERMISSIONS.APPROVE]: '审批抵消分录'
}

export const CONSOLIDATION_SECTIONS = [
  { key: 'structure', label: '合并架构与持股' },
  { key: 'intercompany', label: '内部交易对账' },
  { key: 'eliminations', label: '抵消分录' },
  { key: 'statements', label: '合并三表' },
  { key: 'disclosure', label: '多口径披露' }
]

export const CONSOLIDATION_METHODS = [
  { value: 'FULL', label: '全资 / 控制合并', tone: 'info' },
  { value: 'EQUITY', label: '权益法', tone: 'warn' },
  { value: 'COST', label: '成本法', tone: 'gray' }
]

export const CONSOLIDATION_METHOD_MAP = CONSOLIDATION_METHODS.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const INTERCOMPANY_STATUSES = [
  { value: 'MATCHED', label: '已对平', tone: 'ok' },
  { value: 'DIFF', label: '存在差异', tone: 'danger' },
  { value: 'UNMATCHED', label: '未对账', tone: 'warn' }
]

export const INTERCOMPANY_STATUS_MAP = INTERCOMPANY_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const INTERCOMPANY_TYPES = [
  // 契约内部交易类型：GOODS/SERVICE/ASSET/FUND/LOAN（SALE/PURCHASE 为历史视图枚举，保留兼容）
  { value: 'GOODS', label: '内部购销' },
  { value: 'SALE', label: '内部购销' },
  { value: 'PURCHASE', label: '内部采购' },
  { value: 'SERVICE', label: '内部服务' },
  { value: 'LOAN', label: '内部借贷' },
  { value: 'FUND', label: '内部资金往来' },
  { value: 'ASSET', label: '内部资产转让' }
]

export const ELIMINATION_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'POSTED', label: '已过账', tone: 'ok' },
  { value: 'REVERSED', label: '已冲销', tone: 'danger' }
]

export const ELIMINATION_STATUS_MAP = ELIMINATION_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const ELIMINATION_TYPES = [
  { value: 'INTERCOMPANY_AR_AP', label: '内部往来抵销' },
  { value: 'REVENUE_COST', label: '内部收入成本抵销' },
  { value: 'INVESTMENT_EQUITY', label: '长期投资与权益抵销' },
  { value: 'UNREALIZED_PROFIT', label: '未实现内部损益抵销' }
]

export const CONSOLIDATION_STANDARDS = [
  { value: 'CAS', label: '中国企业会计准则（CAS）' },
  { value: 'IFRS', label: '国际财务报告准则（IFRS）' },
  { value: 'MGMT', label: '集团管理口径' }
]

export const CONSOLIDATION_STATEMENTS = [
  { key: 'balance-sheet', label: '合并资产负债表' },
  { key: 'income-statement', label: '合并利润表' },
  { key: 'cash-flow', label: '合并现金流量表' }
]

export function consolidationMethodMeta(method) {
  return CONSOLIDATION_METHOD_MAP[method] || { value: method, label: method || '未设置', tone: 'gray' }
}

export function intercompanyStatusMeta(status) {
  return INTERCOMPANY_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function intercompanyTypeLabel(type) {
  return INTERCOMPANY_TYPES.find(item => item.value === type)?.label || type || '内部交易'
}

export function eliminationStatusMeta(status) {
  return ELIMINATION_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function eliminationTypeLabel(type) {
  return ELIMINATION_TYPES.find(item => item.value === type)?.label || type || '抵消'
}

export function consolidationStandardLabel(value) {
  return CONSOLIDATION_STANDARDS.find(item => item.value === value)?.label || value || 'CAS'
}
