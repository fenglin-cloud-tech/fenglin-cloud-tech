// 数据域微应用常量：页签、权限点、演示视角与仪表盘元信息
// 权限命名遵循平台约定：bi:<domain>:<action>，支持域通配 bi:dashboard:* 与全局通配 bi:* / *

export const BI_PERMISSIONS = {
  DASHBOARD_READ: 'bi:dashboard:read',
  DASHBOARD_WRITE: 'bi:dashboard:write',
  DASHBOARD_PUBLISH: 'bi:dashboard:publish',
  REPORT_READ: 'bi:report:read',
  REPORT_WRITE: 'bi:report:write',
  METRIC_READ: 'bi:metric:read',
  METRIC_WRITE: 'bi:metric:write',
  ASSET_READ: 'bi:asset:read'
}

export const ALL_BI_PERMISSIONS = Object.values(BI_PERMISSIONS)

export const DASHBOARD_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'DRAFT', label: '草稿' }
]

export const DASHBOARD_DOMAINS = [
  { value: 'ALL', label: '全部业务域' },
  { value: '经营分析', label: '经营分析' },
  { value: '财务', label: '财务' },
  { value: '供应链', label: '供应链' },
  { value: '人力', label: '人力' },
  { value: '客户', label: '客户' },
  { value: '项目', label: '项目' }
]

export const METRIC_DOMAINS = [
  { value: 'ALL', label: '全部主题域' },
  { value: 'FIN', label: '财务' },
  { value: 'CRM', label: '客户' },
  { value: 'SCM', label: '供应链' },
  { value: 'HCM', label: '人力' },
  { value: 'PM', label: '项目' }
]

export const METRIC_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'ACTIVE', label: '在用' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'DEPRECATED', label: '已下线' }
]

export const ASSET_TYPES = [
  { value: 'ALL', label: '全部资产类型' },
  { value: 'TABLE', label: '数据表' },
  { value: 'FIELD', label: '字段' }
]

export const QUALITY_STATUSES = [
  { value: 'ALL', label: '全部规则状态' },
  { value: 'ENABLED', label: '已启用' },
  { value: 'DISABLED', label: '已停用' }
]

export const REPORT_FREQUENCIES = [
  { value: 'DAILY', label: '每日' },
  { value: 'WEEKLY', label: '每周一' },
  { value: 'MONTHLY', label: '每月 1 日' }
]

export const REPORT_FORMATS = [
  { value: 'CSV', label: 'CSV 明细' }
]

export const MODULES = [
  {
    key: 'dashboard',
    label: '经营分析驾驶舱',
    short: '驾驶舱',
    icon: '01',
    kicker: 'EXECUTIVE COCKPIT',
    permission: BI_PERMISSIONS.DASHBOARD_READ,
    description: '面向经营层与管理者的统一指标视图，聚合 KPI、趋势、结构与重点明细，支持筛选、刷新与发布。',
    tabs: [{ key: 'list', label: '驾驶舱列表', permission: BI_PERMISSIONS.DASHBOARD_READ }]
  },
  {
    key: 'analysis',
    label: '自助分析与报表',
    short: '自助分析',
    icon: '02',
    kicker: 'SELF-SERVICE ANALYTICS',
    permission: BI_PERMISSIONS.REPORT_READ,
    description: '选择数据集后自由组合维度、度量、筛选与排序，即时查看结果并保存为报表、导出 CSV 或订阅定时推送。',
    tabs: [
      { key: 'query', label: '查询构建', permission: BI_PERMISSIONS.REPORT_READ },
      { key: 'reports', label: '已保存报表', permission: BI_PERMISSIONS.REPORT_READ }
    ]
  },
  {
    key: 'metric',
    label: '指标与数据资产',
    short: '指标资产',
    icon: '03',
    kicker: 'METRIC GOVERNANCE',
    permission: BI_PERMISSIONS.METRIC_READ,
    description: '统一指标口径、版本与负责人，追溯指标血缘；管理数据资产目录、质量规则与业务术语表。',
    tabs: [
      { key: 'metrics', label: '指标目录', permission: BI_PERMISSIONS.METRIC_READ },
      { key: 'assets', label: '数据资产', permission: BI_PERMISSIONS.ASSET_READ },
      { key: 'quality', label: '质量规则', permission: BI_PERMISSIONS.ASSET_READ },
      { key: 'glossary', label: '业务术语表', permission: BI_PERMISSIONS.ASSET_READ }
    ]
  }
]

export const MODULE_MAP = Object.fromEntries(MODULES.map(module => [module.key, module]))

export const PERSONAS = [
  {
    key: 'analyst',
    label: '经营分析师',
    description: '可维护驾驶舱、发布看板、保存与订阅报表，并治理指标口径',
    permissions: [...ALL_BI_PERMISSIONS]
  },
  {
    key: 'manager',
    label: '业务经理',
    description: '可查看驾驶舱、自助分析并保存/导出/订阅报表，指标与资产只读',
    permissions: [
      BI_PERMISSIONS.DASHBOARD_READ,
      BI_PERMISSIONS.REPORT_READ,
      BI_PERMISSIONS.REPORT_WRITE,
      BI_PERMISSIONS.REPORT_EXPORT,
      BI_PERMISSIONS.REPORT_SUBSCRIBE,
      BI_PERMISSIONS.METRIC_READ,
      BI_PERMISSIONS.ASSET_READ
    ]
  },
  {
    key: 'governor',
    label: '数据治理专员',
    description: '可维护指标与查看资产质量，驾驶舱与报表只读',
    permissions: [
      BI_PERMISSIONS.DASHBOARD_READ,
      BI_PERMISSIONS.REPORT_READ,
      BI_PERMISSIONS.REPORT_EXPORT,
      BI_PERMISSIONS.METRIC_READ,
      BI_PERMISSIONS.METRIC_WRITE,
      BI_PERMISSIONS.ASSET_READ
    ]
  },
  {
    key: 'viewer',
    label: '只读访客',
    description: '仅可查看驾驶舱、运行既有报表、浏览指标与资产目录',
    permissions: [
      BI_PERMISSIONS.DASHBOARD_READ,
      BI_PERMISSIONS.REPORT_READ,
      BI_PERMISSIONS.METRIC_READ,
      BI_PERMISSIONS.ASSET_READ
    ]
  },
  {
    key: 'none',
    label: '无数据权限账号',
    description: '未授予任何 bi:* 权限，用于验证无权限时的隐藏与说明',
    permissions: []
  }
]

export const PERMISSION_LABELS = {
  [BI_PERMISSIONS.DASHBOARD_READ]: '查看经营分析驾驶舱',
  [BI_PERMISSIONS.DASHBOARD_WRITE]: '刷新与维护驾驶舱',
  [BI_PERMISSIONS.DASHBOARD_PUBLISH]: '发布驾驶舱',
  [BI_PERMISSIONS.REPORT_READ]: '查看与运行自助分析',
  [BI_PERMISSIONS.REPORT_WRITE]: '保存自助分析报表',
  [BI_PERMISSIONS.REPORT_EXPORT]: '导出报表 CSV',
  [BI_PERMISSIONS.REPORT_SUBSCRIBE]: '订阅定时报表',
  [BI_PERMISSIONS.METRIC_READ]: '查看指标目录与口径',
  [BI_PERMISSIONS.METRIC_WRITE]: '维护指标版本与负责人',
  [BI_PERMISSIONS.ASSET_READ]: '查看数据资产、质量规则与术语'
}

export function permissionLabel(permission) {
  return PERMISSION_LABELS[permission] || permission
}
