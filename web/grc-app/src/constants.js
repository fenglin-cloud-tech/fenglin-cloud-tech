// 丰麟云合同 · 合同全生命周期：权限点、导航、状态、动作与演示视角
// 权限点与 /api/grc/** 的鉴权口径一致，前端仅做入口隐藏与按钮禁用

export const GRC_PERMISSIONS = {
  READ: 'grc:read',
  CONTRACT_WRITE: 'grc:contract:write',
  CONTRACT_APPROVE: 'grc:contract:approve',
  CONTRACT_SIGN: 'grc:contract:sign',
  CONTRACT_ARCHIVE: 'grc:contract:archive',
  LEGAL_READ: 'grc:legal:read',
  LEGAL_WRITE: 'grc:legal:write',
  // 后端契约：案件结案接口 /legal/cases/{id}/close 需 grc:legal:close
  LEGAL_CLOSE: 'grc:legal:close',
  AUDIT_READ: 'grc:audit:read',
  AUDIT_WRITE: 'grc:audit:write',
  // 后端契约：计划批准、项目启动/结项、底稿提交/复核、问题提出、整改验证、调查发起/结案需 grc:audit:execute
  AUDIT_EXECUTE: 'grc:audit:execute'
}

export const PERMISSION_LABELS = {
  [GRC_PERMISSIONS.READ]: '合同读取',
  [GRC_PERMISSIONS.CONTRACT_WRITE]: '合同起草与维护',
  [GRC_PERMISSIONS.CONTRACT_APPROVE]: '合同审批',
  [GRC_PERMISSIONS.CONTRACT_SIGN]: '合同签署',
  [GRC_PERMISSIONS.CONTRACT_ARCHIVE]: '合同归档',
  [GRC_PERMISSIONS.LEGAL_READ]: '法务与诉讼读取',
  [GRC_PERMISSIONS.LEGAL_WRITE]: '法务事项办理',
  [GRC_PERMISSIONS.LEGAL_CLOSE]: '案件结案',
  [GRC_PERMISSIONS.AUDIT_READ]: '内控与审计读取',
  [GRC_PERMISSIONS.AUDIT_WRITE]: '内控与审计办理',
  [GRC_PERMISSIONS.AUDIT_EXECUTE]: '审计执行（批准/启动/结项/复核/验证/调查）'
}

export const NAV_GROUPS = [
  {
    key: 'operation',
    label: '合同运营',
    tabs: [
      { key: 'dashboard', label: '合同看板', icon: '看', permission: GRC_PERMISSIONS.READ },
      { key: 'contracts', label: '合同列表', icon: '约', permission: GRC_PERMISSIONS.READ },
      { key: 'reminders', label: '到期提醒', icon: '期', permission: GRC_PERMISSIONS.READ }
    ]
  },
  {
    key: 'library',
    label: '合同资产',
    tabs: [
      { key: 'templates', label: '模板与条款', icon: '模', permission: GRC_PERMISSIONS.READ },
      { key: 'parties', label: '相对方', icon: '方', permission: GRC_PERMISSIONS.READ }
    ]
  },
  {
    key: 'legal',
    label: '法务与诉讼',
    tabs: [
      { key: 'legal', label: '法务与诉讼', icon: '法', permission: GRC_PERMISSIONS.LEGAL_READ }
    ]
  },
  {
    key: 'audit',
    label: '内控与审计',
    tabs: [
      { key: 'audit', label: '内控与审计', icon: '审', permission: GRC_PERMISSIONS.AUDIT_READ }
    ]
  }
]

export const LEGAL_SCENES = [
  { key: 'cases', label: '案件管理', desc: '诉讼与仲裁案件台账，按阶段推进并留存证据与时间线' },
  { key: 'lawyers', label: '外聘律师与律所', desc: '律所与承办律师名册、专长领域、费率与合作评价' },
  { key: 'consultations', label: '法律咨询工单', desc: '业务部门法律咨询受理、法务答复与办结归档' },
  { key: 'ip', label: '知识产权台账', desc: '专利、商标、著作权与软件著作权申请、授权与年费' },
  { key: 'risks', label: '法律风险台账', desc: '按可能性与影响评估法律风险，跟踪缓释措施与责任人' },
  { key: 'fees', label: '法律费用', desc: '诉讼费、律师费、公证与知识产权费用的预算、审批与支付' }
]

export const AUDIT_SCENES = [
  { key: 'matrix', label: '风险矩阵', desc: '固有风险与剩余风险五级矩阵，定位高风险流程与责任部门' },
  { key: 'controls', label: '内控流程与关键控制点', desc: '流程关键控制点、控制类型、执行频率与有效性测试结论' },
  { key: 'plans', label: '审计计划与项目', desc: '年度与专项审计计划、项目范围、团队与执行进度' },
  { key: 'workpapers', label: '审计底稿', desc: '审计程序、样本、证据与复核意见的底稿索引' },
  { key: 'issues', label: '问题与整改跟踪', desc: '审计发现、整改责任、期限与验证闭环' },
  { key: 'whistleblowing', label: '举报与调查', desc: '举报受理、调查进展、结论与举报人保护' }
]

export const LEGAL_CASE_STAGES = [
  { value: 'INTAKE', label: '立案受理', tone: 'info' },
  { value: 'EVIDENCE', label: '证据准备', tone: 'copper' },
  { value: 'FIRST_HEARING', label: '一审开庭', tone: 'warn' },
  { value: 'JUDGMENT', label: '判决裁决', tone: 'danger' },
  { value: 'ENFORCEMENT', label: '执行阶段', tone: 'warn' },
  { value: 'CLOSED', label: '已结案', tone: 'ok' },
  // 后端契约阶段枚举（grc.yaml LegalCaseStage：FILED/TRIAL/JUDGMENT/ENFORCEMENT/CLOSED），
  // 视图沿用更细的阶段，保留这两项仅用于后端回传值的标签兜底
  { value: 'FILED', label: '已立案', tone: 'info' },
  { value: 'TRIAL', label: '审理中', tone: 'warn' }
]

export const LEGAL_CASE_STAGE_MAP = LEGAL_CASE_STAGES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 视图阶段推进链路（不含后端专属阶段，避免"下一阶段"落到 FILED/TRIAL）
export const LEGAL_CASE_STAGE_FLOW = [
  'INTAKE',
  'EVIDENCE',
  'FIRST_HEARING',
  'JUDGMENT',
  'ENFORCEMENT',
  'CLOSED'
]

// 视图阶段 → 后端契约阶段（EVIDENCE/FIRST_HEARING 均归入 TRIAL）
export const LEGAL_CASE_STAGE_BACKEND = {
  INTAKE: 'FILED',
  EVIDENCE: 'TRIAL',
  FIRST_HEARING: 'TRIAL',
  JUDGMENT: 'JUDGMENT',
  ENFORCEMENT: 'ENFORCEMENT',
  CLOSED: 'CLOSED'
}

// 后端契约阶段 → 视图阶段（保证"下一阶段"仍按后端只允许向前推进的约束生成）
export const LEGAL_CASE_STAGE_VIEW = { FILED: 'INTAKE', TRIAL: 'FIRST_HEARING' }

export const LEGAL_CASE_TYPES = [
  { value: 'CONTRACT', label: '合同纠纷' },
  { value: 'LABOR', label: '劳动争议' },
  { value: 'IP', label: '知识产权' },
  { value: 'TORT', label: '侵权责任' },
  { value: 'ADMIN', label: '行政争议' },
  { value: 'ARBITRATION', label: '商事仲裁' },
  // 后端契约案件类型枚举（grc.yaml LegalCaseType：LITIGATION/ARBITRATION/ENFORCEMENT/LABOR/OTHER）
  { value: 'LITIGATION', label: '诉讼' },
  { value: 'ENFORCEMENT', label: '强制执行' },
  { value: 'OTHER', label: '其他' }
]

export const LEGAL_CASE_TYPE_LABELS = LEGAL_CASE_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const LAWYER_STATUSES = [
  { value: 'ACTIVE', label: '合作中', tone: 'ok' },
  { value: 'REVIEW', label: '待复核', tone: 'warn' },
  { value: 'SUSPENDED', label: '暂停合作', tone: 'gray' },
  // 后端契约律师状态枚举为 ACTIVE/DISABLED
  { value: 'DISABLED', label: '已停用', tone: 'gray' }
]

export const LAWYER_STATUS_MAP = LAWYER_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const CONSULTATION_STATUSES = [
  { value: 'OPEN', label: '待受理', tone: 'warn' },
  { value: 'ASSIGNED', label: '处理中', tone: 'info' },
  { value: 'ANSWERED', label: '已答复', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const CONSULTATION_STATUS_MAP = CONSULTATION_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const CONSULTATION_PRIORITIES = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const CONSULTATION_PRIORITY_MAP = CONSULTATION_PRIORITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const IP_TYPES = [
  { value: 'PATENT', label: '专利' },
  { value: 'TRADEMARK', label: '商标' },
  { value: 'COPYRIGHT', label: '著作权' },
  { value: 'SOFTWARE', label: '软件著作权' },
  // 后端契约知识产权类型枚举为 TRADEMARK/PATENT/SOFTWARE_COPYRIGHT
  { value: 'SOFTWARE_COPYRIGHT', label: '软件著作权' }
]

export const IP_TYPE_LABELS = IP_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const IP_STATUSES = [
  { value: 'DRAFT', label: '拟申请', tone: 'gray' },
  { value: 'PENDING', label: '审查中', tone: 'warn' },
  { value: 'GRANTED', label: '已授权', tone: 'ok' },
  { value: 'EXPIRED', label: '已失效', tone: 'danger' },
  { value: 'ABANDONED', label: '已放弃', tone: 'gray' },
  // 后端契约知识产权状态枚举为 APPLYING/REGISTERED/EXPIRING/EXPIRED/INVALID
  { value: 'APPLYING', label: '申请中', tone: 'warn' },
  { value: 'REGISTERED', label: '已登记', tone: 'ok' },
  { value: 'EXPIRING', label: '即将到期', tone: 'warn' },
  { value: 'INVALID', label: '已无效', tone: 'danger' }
]

export const IP_STATUS_MAP = IP_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const RISK_LEVELS = [
  { value: 'LOW', label: '低风险', tone: 'ok' },
  { value: 'MEDIUM', label: '中风险', tone: 'warn' },
  { value: 'HIGH', label: '高风险', tone: 'danger' },
  { value: 'CRITICAL', label: '重大风险', tone: 'danger' }
]

export const RISK_LEVEL_MAP = RISK_LEVELS.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const LEGAL_RISK_STATUSES = [
  { value: 'OPEN', label: '待处置', tone: 'danger' },
  { value: 'MONITORING', label: '监控中', tone: 'warn' },
  { value: 'MITIGATED', label: '已缓释', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' },
  // 后端契约风险状态枚举为 OPEN/MITIGATING/CLOSED
  { value: 'MITIGATING', label: '缓释中', tone: 'warn' }
]

export const LEGAL_RISK_STATUS_MAP = LEGAL_RISK_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const LEGAL_FEE_TYPES = [
  { value: 'LITIGATION', label: '诉讼费' },
  { value: 'COUNSEL', label: '律师费' },
  { value: 'ARBITRATION', label: '仲裁费' },
  { value: 'NOTARY', label: '公证费' },
  { value: 'IP', label: '知识产权费用' },
  { value: 'OTHER', label: '其他' },
  // 后端契约费用类型枚举（grc.yaml LegalFeeRequest.feeType：AGENCY/SUCCESS/CONSULTING/COURT/PRESERVATION/OTHER）
  { value: 'AGENCY', label: '代理费' },
  { value: 'SUCCESS', label: '风险代理费' },
  { value: 'CONSULTING', label: '咨询费' },
  { value: 'COURT', label: '诉讼费（法院）' },
  { value: 'PRESERVATION', label: '保全费' }
]

export const LEGAL_FEE_TYPE_LABELS = LEGAL_FEE_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const LEGAL_FEE_STATUSES = [
  { value: 'PLANNED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'info' },
  { value: 'PAID', label: '已支付', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  // 后端契约费用状态枚举为 PENDING/PAID
  { value: 'PENDING', label: '待支付', tone: 'warn' }
]

export const LEGAL_FEE_STATUS_MAP = LEGAL_FEE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const AUDIT_PLAN_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'APPROVED', label: '已批准', tone: 'info' },
  { value: 'IN_PROGRESS', label: '执行中', tone: 'warn' },
  { value: 'REVIEW', label: '复核中', tone: 'copper' },
  { value: 'CLOSED', label: '已关闭', tone: 'ok' },
  // 后端契约计划状态枚举为 DRAFT/APPROVED/IN_PROGRESS/COMPLETED
  { value: 'COMPLETED', label: '已完成', tone: 'ok' }
]

// 前端历史状态 → 后端契约计划状态（REVIEW 在后端不存在，归入 IN_PROGRESS）
export const AUDIT_PLAN_STATUS_BACKEND = { REVIEW: 'IN_PROGRESS', CLOSED: 'COMPLETED' }

export const AUDIT_PLAN_STATUS_MAP = AUDIT_PLAN_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const AUDIT_WORKPAPER_STATUSES = [
  { value: 'DRAFT', label: '编制中', tone: 'gray' },
  { value: 'SUBMITTED', label: '待复核', tone: 'warn' },
  { value: 'REVIEWED', label: '已复核', tone: 'ok' },
  { value: 'ARCHIVED', label: '已归档', tone: 'gray' }
]

export const AUDIT_WORKPAPER_STATUS_MAP = AUDIT_WORKPAPER_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const AUDIT_CONTROL_STATUSES = [
  { value: 'EFFECTIVE', label: '有效', tone: 'ok' },
  { value: 'WATCH', label: '需关注', tone: 'warn' },
  { value: 'INEFFECTIVE', label: '失效', tone: 'danger' },
  { value: 'PENDING', label: '待测试', tone: 'gray' }
]

export const AUDIT_CONTROL_STATUS_MAP = AUDIT_CONTROL_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const AUDIT_ISSUE_STATUSES = [
  { value: 'OPEN', label: '待整改', tone: 'danger' },
  { value: 'RECTIFYING', label: '整改中', tone: 'warn' },
  { value: 'PENDING_VERIFY', label: '待验证', tone: 'info' },
  { value: 'CLOSED', label: '已关闭', tone: 'ok' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' },
  // 后端契约问题状态枚举为 OPEN/RECTIFYING/VERIFIED/CLOSED
  { value: 'VERIFIED', label: '已验证', tone: 'ok' }
]

export const AUDIT_ISSUE_STATUS_MAP = AUDIT_ISSUE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const AUDIT_ISSUE_SEVERITIES = [
  { value: 'HIGH', label: '重大', tone: 'danger' },
  { value: 'MEDIUM', label: '重要', tone: 'warn' },
  { value: 'LOW', label: '一般', tone: 'gray' }
]

export const AUDIT_ISSUE_SEVERITY_MAP = AUDIT_ISSUE_SEVERITIES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const WHISTLE_STATUSES = [
  { value: 'RECEIVED', label: '已受理', tone: 'info' },
  { value: 'INVESTIGATING', label: '调查中', tone: 'warn' },
  { value: 'REVIEW', label: '待审议', tone: 'copper' },
  { value: 'CLOSED', label: '已结案', tone: 'ok' },
  { value: 'DISMISSED', label: '不予立案', tone: 'gray' }
]

export const WHISTLE_STATUS_MAP = WHISTLE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const WHISTLE_CHANNELS = [
  { value: 'HOTLINE', label: '举报热线' },
  { value: 'EMAIL', label: '举报邮箱' },
  { value: 'LETTER', label: '来信来访' },
  { value: 'ONLINE', label: '在线平台' }
]

export const WHISTLE_CHANNEL_LABELS = WHISTLE_CHANNELS.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const TABS = NAV_GROUPS.flatMap(group => group.tabs)

export const CONTRACT_TYPES = [
  { value: 'SALES', label: '销售合同', tone: 'info' },
  { value: 'PURCHASE', label: '采购合同', tone: 'copper' },
  { value: 'SERVICE', label: '服务合同', tone: 'ok' },
  { value: 'LEASE', label: '租赁合同', tone: 'warn' },
  { value: 'FRAMEWORK', label: '框架协议', tone: 'gray' },
  { value: 'NDA', label: '保密协议', tone: 'gray' }
]

export const CONTRACT_TYPE_MAP = CONTRACT_TYPES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const CONTRACT_TYPE_LABELS = CONTRACT_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const CONTRACT_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING_APPROVAL', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '待签署', tone: 'info' },
  { value: 'ACTIVE', label: '执行中', tone: 'ok' },
  { value: 'RENEWED', label: '已续签', tone: 'gray' },
  { value: 'EXPIRED', label: '已到期', tone: 'danger' },
  { value: 'TERMINATED', label: '已终止', tone: 'danger' },
  { value: 'ARCHIVED', label: '已归档', tone: 'gray' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const CONTRACT_STATUS_MAP = CONTRACT_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const CONTRACT_STATUS_LABELS = CONTRACT_STATUSES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const CLAUSE_RISKS = [
  { value: 'LOW', label: '低风险', tone: 'ok' },
  { value: 'MEDIUM', label: '中风险', tone: 'warn' },
  { value: 'HIGH', label: '高风险', tone: 'danger' }
]

export const CLAUSE_RISK_MAP = CLAUSE_RISKS.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

export const PARTY_TYPES = [
  { value: 'CUSTOMER', label: '客户' },
  { value: 'SUPPLIER', label: '供应商' },
  { value: 'PARTNER', label: '合作伙伴' },
  { value: 'OTHER', label: '其他' }
]

export const PARTY_TYPE_LABELS = PARTY_TYPES.reduce((result, item) => {
  result[item.value] = item.label
  return result
}, {})

export const PARTY_STATUSES = [
  { value: 'ACTIVE', label: '合作中', tone: 'ok' },
  { value: 'WATCH', label: '重点关注', tone: 'warn' },
  { value: 'BLACKLIST', label: '黑名单', tone: 'danger' }
]

export const MILESTONE_STATUSES = [
  { value: 'PENDING', label: '待开始', tone: 'gray' },
  { value: 'IN_PROGRESS', label: '进行中', tone: 'warn' },
  { value: 'DONE', label: '已完成', tone: 'ok' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' }
]

export const MILESTONE_STATUS_MAP = MILESTONE_STATUSES.reduce((result, item) => {
  result[item.value] = item
  return result
}, {})

// 业务动作：key 即后端 /api/grc/contracts/{id}/{action} 的动作名
export const CONTRACT_ACTIONS = [
  {
    key: 'submit',
    label: '提交审批',
    permission: GRC_PERMISSIONS.CONTRACT_WRITE,
    description: '将起草完成的合同提交审批流，进入法务与商务会签。'
  },
  {
    key: 'approve',
    label: '审批',
    permission: GRC_PERMISSIONS.CONTRACT_APPROVE,
    description: '审批合同条款、金额与相对方资质，通过或驳回并记录意见。'
  },
  {
    key: 'sign',
    label: '签署',
    permission: GRC_PERMISSIONS.CONTRACT_SIGN,
    description: '登记双方签署信息，签署完成后合同进入执行中。'
  },
  {
    key: 'change',
    label: '变更',
    permission: GRC_PERMISSIONS.CONTRACT_WRITE,
    description: '变更合同金额、到期日或补充条款，保留变更前后快照。'
  },
  {
    key: 'renew',
    label: '续签',
    permission: GRC_PERMISSIONS.CONTRACT_WRITE,
    description: '延长合同有效期并登记续签金额，自动写入续签记录。'
  },
  {
    key: 'terminate',
    label: '终止',
    permission: GRC_PERMISSIONS.CONTRACT_WRITE,
    description: '提前终止执行中的合同，需登记终止原因与生效日期。'
  },
  {
    key: 'archive',
    label: '归档',
    permission: GRC_PERMISSIONS.CONTRACT_ARCHIVE,
    description: '将已签署、履约中、已续签、已到期或已终止合同归档留存，归档后不可再办理业务。'
  }
]

export const ACTION_MAP = CONTRACT_ACTIONS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const TIMELINE_TYPE_LABELS = {
  CREATE: '起草',
  SUBMIT: '提交审批',
  APPROVE: '审批通过',
  REJECT: '审批驳回',
  SIGN: '签署完成',
  CHANGE: '合同变更',
  RENEW: '合同续签',
  TERMINATE: '合同终止',
  ARCHIVE: '合同归档',
  EXPIRED: '合同到期',
  REMINDER: '到期提醒'
}

// 演示视角：仅 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'admin',
    label: '合同管理员',
    description: '合同全生命周期与法务、内控审计全量读写权限',
    permissions: [
      GRC_PERMISSIONS.READ,
      GRC_PERMISSIONS.CONTRACT_WRITE,
      GRC_PERMISSIONS.CONTRACT_APPROVE,
      GRC_PERMISSIONS.CONTRACT_SIGN,
      GRC_PERMISSIONS.CONTRACT_ARCHIVE,
      GRC_PERMISSIONS.LEGAL_READ,
      GRC_PERMISSIONS.LEGAL_WRITE,
      GRC_PERMISSIONS.LEGAL_CLOSE,
      GRC_PERMISSIONS.AUDIT_READ,
      GRC_PERMISSIONS.AUDIT_WRITE,
      GRC_PERMISSIONS.AUDIT_EXECUTE
    ]
  },
  {
    key: 'owner',
    label: '业务负责人',
    description: '起草、变更、续签与终止合同，不可审批、签署与归档',
    permissions: [GRC_PERMISSIONS.READ, GRC_PERMISSIONS.CONTRACT_WRITE]
  },
  {
    key: 'legal',
    label: '法务专员',
    description: '合同审批签署与法务诉讼、咨询、风险、费用全流程办理',
    permissions: [
      GRC_PERMISSIONS.READ,
      GRC_PERMISSIONS.CONTRACT_APPROVE,
      GRC_PERMISSIONS.CONTRACT_SIGN,
      GRC_PERMISSIONS.LEGAL_READ,
      GRC_PERMISSIONS.LEGAL_WRITE,
      GRC_PERMISSIONS.LEGAL_CLOSE,
      GRC_PERMISSIONS.AUDIT_READ
    ]
  },
  {
    key: 'auditor',
    label: '内控审计',
    description: '风险矩阵、控制点、审计项目、底稿、整改与举报调查办理',
    permissions: [GRC_PERMISSIONS.AUDIT_READ, GRC_PERMISSIONS.AUDIT_WRITE, GRC_PERMISSIONS.AUDIT_EXECUTE]
  },
  {
    key: 'viewer',
    label: '只读查看',
    description: '可查看合同、法务与内控审计全部页签，不可办理业务',
    permissions: [GRC_PERMISSIONS.READ, GRC_PERMISSIONS.LEGAL_READ, GRC_PERMISSIONS.AUDIT_READ]
  }
]

export const PERSONA_MAP = PERSONAS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const DEFAULT_PAGE_SIZE = 10

export const REMINDER_WINDOWS = [
  { value: 30, label: '30 天内' },
  { value: 60, label: '60 天内' },
  { value: 90, label: '90 天内' }
]
