// 丰麟云枢 · 医疗门诊：权限点、导航、状态枚举与演示视角
// 权限码与 docs/vertical-prd/01-healthcare/README.md §3 及 healthcare.openapi.yaml 对齐，
// 前端仅做入口隐藏与按钮禁用，最终鉴权以后端为准。

export const CLN_PERMISSIONS = {
  PATIENT_READ: 'cln:patient:read',
  PATIENT_WRITE: 'cln:patient:write',
  PATIENT_MERGE: 'cln:patient:merge',
  PATIENT_EXPORT: 'cln:patient:export',
  SCHEDULE_READ: 'cln:schedule:read',
  SCHEDULE_WRITE: 'cln:schedule:write',
  REGISTRATION_READ: 'cln:registration:read',
  REGISTRATION_WRITE: 'cln:registration:write',
  REGISTRATION_CANCEL: 'cln:registration:cancel',
  VISIT_READ: 'cln:visit:read',
  VISIT_START: 'cln:visit:start',
  VISIT_FINISH: 'cln:visit:finish',
  VISIT_TRIAGE: 'cln:visit:triage',
  QUEUE_CALL: 'cln:queue:call',
  ORDER_READ: 'cln:order:read',
  ORDER_WRITE: 'cln:order:write',
  ORDER_CANCEL: 'cln:order:cancel',
  ORDER_EXECUTE: 'cln:order:execute',
  EMR_READ: 'cln:emr:read',
  EMR_WRITE: 'cln:emr:write',
  EMR_SIGN: 'cln:emr:sign',
  LIS_READ: 'cln:lis:read',
  LIS_WRITE: 'cln:lis:write',
  PACS_READ: 'cln:pacs:read',
  PACS_WRITE: 'cln:pacs:write',
  FIN_READ: 'fin:medical:read',
  FIN_WRITE: 'fin:medical:write',
  FIN_CHARGE: 'fin:medical:charge',
  FIN_SETTLE: 'fin:medical:settle',
  FIN_CLAIM: 'fin:medical:claim',
  FIN_RECON: 'fin:medical:reconcile',
  FIN_CATALOG_WRITE: 'fin:medical:catalog:write',
  FIN_REFUND_APPROVE: 'fin:medical:refund:approve'
}

const P = CLN_PERMISSIONS

export const NAV_GROUPS = [
  {
    key: 'operation',
    label: '诊疗运营',
    tabs: [
      {
        key: 'overview',
        label: '诊疗总览',
        icon: '览',
        anyOf: [P.PATIENT_READ, P.VISIT_READ, P.FIN_READ]
      }
    ]
  },
  {
    key: 'patient',
    label: '患者中心',
    tabs: [{ key: 'patient', label: '患者主索引', icon: '患', anyOf: [P.PATIENT_READ] }]
  },
  {
    key: 'outpatient',
    label: '门诊业务',
    tabs: [
      {
        key: 'registration',
        label: '号源与挂号',
        icon: '号',
        anyOf: [P.REGISTRATION_READ, P.SCHEDULE_READ]
      },
      { key: 'visit', label: '就诊与叫号', icon: '诊', anyOf: [P.VISIT_READ] }
    ]
  },
  {
    key: 'clinical',
    label: '临床诊疗',
    tabs: [
      { key: 'emr', label: '医嘱与病历', icon: '嘱', anyOf: [P.ORDER_READ, P.EMR_READ] },
      { key: 'results', label: '检验与影像', icon: '检', anyOf: [P.LIS_READ, P.PACS_READ] }
    ]
  },
  {
    key: 'finance',
    label: '财务医保',
    tabs: [
      { key: 'charge', label: '医疗收费', icon: '费', anyOf: [P.FIN_READ] },
      { key: 'insurance', label: '医保结算', icon: '保', anyOf: [P.FIN_READ] }
    ]
  }
]

export const TABS = NAV_GROUPS.flatMap(group => group.tabs)

const enumOptions = entries => entries.map(([value, label, tone]) => ({ value, label, tone }))

const toMap = options =>
  options.reduce((result, item) => {
    result[item.value] = item
    return result
  }, {})

export const GENDERS = enumOptions([
  ['MALE', '男'],
  ['FEMALE', '女'],
  ['UNKNOWN', '未知']
])

export const ID_TYPES = enumOptions([
  ['ID_CARD', '居民身份证'],
  ['PASSPORT', '护照'],
  ['HK_MACAO', '港澳通行证'],
  ['TAIWAN', '台湾通行证'],
  ['MILITARY', '军官证'],
  ['MEDICAL_CARD', '就诊卡'],
  ['INSURANCE', '医保卡'],
  ['OTHER', '其他']
])

export const INSURANCE_TYPES = enumOptions([
  ['URBAN_EMPLOYEE', '城镇职工医保'],
  ['URBAN_RESIDENT', '城乡居民医保'],
  ['RURAL', '新农合'],
  ['COMMERCIAL', '商业保险'],
  ['MILITARY', '军人保障'],
  ['SELF_PAY', '自费']
])

export const PATIENT_STATUSES = enumOptions([
  ['ACTIVE', '正常', 'ok'],
  ['MERGED', '已合并', 'gray'],
  ['INACTIVE', '停用', 'warn'],
  ['DECEASED', '已故', 'gray']
])

export const SLOT_PERIODS = enumOptions([
  ['AM', '上午'],
  ['PM', '下午'],
  ['NIGHT', '夜间']
])

export const REG_TYPES = enumOptions([
  ['NORMAL', '普通门诊'],
  ['EXPERT', '专家门诊'],
  ['EMERGENCY', '急诊'],
  ['FOLLOW_UP', '复诊']
])

export const REG_CHANNELS = enumOptions([
  ['WINDOW', '窗口'],
  ['SELF_KIOSK', '自助机'],
  ['APP', '线上'],
  ['PHONE', '电话'],
  ['HIS', 'HIS']
])

export const SLOT_STATUSES = enumOptions([
  ['DRAFT', '待发布', 'gray'],
  ['PUBLISHED', '已发布', 'ok'],
  ['FULL', '号满', 'warn'],
  ['CLOSED', '已停诊', 'danger']
])

export const REGISTRATION_STATUSES = enumOptions([
  ['PENDING_PAYMENT', '待支付', 'warn'],
  ['REGISTERED', '已挂号', 'ok'],
  ['CHECKED_IN', '已签到', 'info'],
  ['IN_VISIT', '就诊中', 'copper'],
  ['COMPLETED', '已完成', 'gray'],
  ['CANCELLED', '已退号', 'gray'],
  ['NO_SHOW', '爽约', 'danger']
])

export const PAYMENT_STATUSES = enumOptions([
  ['UNPAID', '未支付', 'warn'],
  ['PAID', '已支付', 'ok'],
  ['REFUND_PENDING', '退款中', 'info'],
  ['REFUNDED', '已退款', 'gray']
])

export const VISIT_STATUSES = enumOptions([
  ['WAITING', '候诊', 'warn'],
  ['IN_PROGRESS', '就诊中', 'ok'],
  ['FINISHED', '已完成', 'gray'],
  ['TRANSFERRED', '已转诊', 'info'],
  ['CANCELLED', '已取消', 'gray']
])

export const TICKET_STATUSES = enumOptions([
  ['WAITING', '候诊', 'warn'],
  ['CALLED', '已叫号', 'info'],
  ['SERVING', '就诊中', 'ok'],
  ['DONE', '已完成', 'gray'],
  ['SKIPPED', '已过号', 'danger'],
  ['NO_SHOW', '爽约', 'danger'],
  ['VOID', '已作废', 'gray']
])

export const TRIAGE_LEVELS = enumOptions([
  ['LEVEL_1', 'Ⅰ级 濒危', 'danger'],
  ['LEVEL_2', 'Ⅱ级 危重', 'warn'],
  ['LEVEL_3', 'Ⅲ级 急症', 'info'],
  ['LEVEL_4', 'Ⅳ级 非急症', 'ok']
])

export const ORDER_TYPES = enumOptions([
  ['LAB', '检验'],
  ['EXAM', '检查'],
  ['PROCEDURE', '处置'],
  ['TREATMENT', '治疗'],
  ['PRESCRIPTION', '处方']
])

export const ORDER_STATUSES = enumOptions([
  ['DRAFT', '草稿', 'gray'],
  ['SUBMITTED', '已提交', 'info'],
  ['EXECUTING', '执行中', 'copper'],
  ['EXECUTED', '已执行', 'ok'],
  ['STOPPED', '已停嘱', 'warn'],
  ['CANCELLED', '已作废', 'gray']
])

export const ORDER_PRIORITIES = enumOptions([
  ['STAT', '加急', 'danger'],
  ['URGENT', '紧急', 'warn'],
  ['ROUTINE', '常规', 'info']
])

export const EMR_STATUSES = enumOptions([
  ['DRAFT', '草稿', 'warn'],
  ['SIGNED', '已签名', 'ok'],
  ['AMENDED', '已修订', 'info'],
  ['ARCHIVED', '已归档', 'gray']
])

export const DIAGNOSIS_TYPES = enumOptions([
  ['PRIMARY', '主要诊断'],
  ['SECONDARY', '次要诊断']
])

export const DIAGNOSIS_CERTAINTY = enumOptions([
  ['CONFIRMED', '确诊'],
  ['SUSPECTED', '疑似']
])

export const ABNORMAL_FLAGS = enumOptions([
  ['N', '正常', 'ok'],
  ['H', '偏高', 'warn'],
  ['L', '偏低', 'warn'],
  ['HH', '危急高', 'danger'],
  ['LL', '危急低', 'danger']
])

export const MEDICAL_ITEM_CATEGORIES = enumOptions([
  ['REGISTRATION', '挂号'],
  ['EXAM', '检查'],
  ['LAB', '检验'],
  ['TREATMENT', '治疗'],
  ['DRUG', '药品'],
  ['MATERIAL', '材料'],
  ['OTHER', '其他']
])

export const INSURANCE_CATEGORIES = enumOptions([
  ['A', '甲类', 'ok'],
  ['B', '乙类', 'info'],
  ['C', '丙类', 'warn'],
  ['SELF', '全自费', 'gray']
])

export const CHARGE_STATUSES = enumOptions([
  ['DRAFT', '草稿', 'gray'],
  ['PENDING_PAYMENT', '待收费', 'warn'],
  ['PAYING', '支付中', 'info'],
  ['PAID', '已收费', 'ok'],
  ['PARTIALLY_REFUNDED', '部分退费', 'copper'],
  ['REFUNDED', '已退费', 'gray'],
  ['CANCELLED', '已作废', 'gray']
])

export const PAY_METHODS = enumOptions([
  ['CASH', '现金'],
  ['WECHAT', '微信'],
  ['ALIPAY', '支付宝'],
  ['BANK_CARD', '银行卡'],
  ['INSURANCE_ACCOUNT', '医保个人账户']
])

export const INVOICE_STATUSES = enumOptions([
  ['NONE', '未开票', 'gray'],
  ['PENDING', '开票中', 'warn'],
  ['ISSUED', '已开票', 'ok'],
  ['VOIDED', '已作废', 'gray']
])

export const CHARGE_LINE_STATUSES = enumOptions([
  ['PENDING', '待收费', 'warn'],
  ['BILLED', '已收费', 'ok'],
  ['REFUNDED', '已退费', 'gray'],
  ['VOID', '已作废', 'gray']
])

export const REFUND_STATUSES = enumOptions([
  ['DRAFT', '草稿', 'gray'],
  ['PENDING_APPROVAL', '待审批', 'warn'],
  ['APPROVED', '已审批', 'info'],
  ['REFUNDING', '退款中', 'copper'],
  ['REFUNDED', '已退款', 'ok'],
  ['REJECTED', '已驳回', 'danger'],
  ['FAILED', '退款失败', 'danger']
])

export const SETTLEMENT_STATUSES = enumOptions([
  ['DRAFT', '草稿', 'gray'],
  ['CONFIRMED', '已结算', 'ok'],
  ['FAILED', '结算失败', 'danger'],
  ['CLAIMED', '已申报', 'info'],
  ['RECONCILED', '已对账', 'ok'],
  ['VOIDED', '已撤销', 'gray']
])

export const CLAIM_STATUSES = enumOptions([
  ['DRAFT', '草稿', 'gray'],
  ['SUBMITTED', '已提交', 'info'],
  ['ACCEPTED', '已受理', 'ok'],
  ['REJECTED', '已拒付', 'danger'],
  ['RECONCILED', '已对账', 'ok'],
  ['CANCELLED', '已取消', 'gray']
])

export const RECON_DIFF_TYPES = enumOptions([
  ['SHORT_PAY', '少付'],
  ['REJECT', '拒付'],
  ['AMOUNT_MISMATCH', '金额不符'],
  ['OTHER', '其他']
])

export const RECON_DIFF_STATUSES = enumOptions([
  ['OPEN', '待处理', 'danger'],
  ['PROCESSING', '处理中', 'warn'],
  ['RESOLVED', '已处理', 'ok'],
  ['WRITTEN_OFF', '已核销', 'gray']
])

export const RECON_RESOLUTIONS = enumOptions([
  ['RE_CLAIM', '重新申报'],
  ['WRITE_OFF', '差异核销'],
  ['ADJUST', '调整凭证']
])

export const CATALOG_TYPES = enumOptions([
  ['DRUG', '药品'],
  ['TREATMENT', '诊疗'],
  ['MATERIAL', '耗材']
])

export const CATALOG_GRADES = enumOptions([
  ['A', '甲类'],
  ['B', '乙类'],
  ['C', '丙类'],
  ['SELF', '自费']
])

export const DAY_CLOSE_STATUSES = enumOptions([
  ['OPEN', '待确认', 'warn'],
  ['CONFIRMED', '已确认', 'ok'],
  ['REOPENED', '已重开', 'info']
])

export const DRG_SOURCES = enumOptions([
  ['LOCAL', '本地测算'],
  ['CONNECTOR', '医保平台'],
  ['NOT_AVAILABLE', '不可用']
])

// 展示辅助：状态枚举统一从 map 取中文与色调
export const LABELS = {
  GENDERS: toMap(GENDERS),
  ID_TYPES: toMap(ID_TYPES),
  INSURANCE_TYPES: toMap(INSURANCE_TYPES),
  PATIENT_STATUSES: toMap(PATIENT_STATUSES),
  SLOT_PERIODS: toMap(SLOT_PERIODS),
  REG_TYPES: toMap(REG_TYPES),
  REG_CHANNELS: toMap(REG_CHANNELS),
  SLOT_STATUSES: toMap(SLOT_STATUSES),
  REGISTRATION_STATUSES: toMap(REGISTRATION_STATUSES),
  PAYMENT_STATUSES: toMap(PAYMENT_STATUSES),
  VISIT_STATUSES: toMap(VISIT_STATUSES),
  TICKET_STATUSES: toMap(TICKET_STATUSES),
  TRIAGE_LEVELS: toMap(TRIAGE_LEVELS),
  ORDER_TYPES: toMap(ORDER_TYPES),
  ORDER_STATUSES: toMap(ORDER_STATUSES),
  ORDER_PRIORITIES: toMap(ORDER_PRIORITIES),
  EMR_STATUSES: toMap(EMR_STATUSES),
  DIAGNOSIS_TYPES: toMap(DIAGNOSIS_TYPES),
  DIAGNOSIS_CERTAINTY: toMap(DIAGNOSIS_CERTAINTY),
  ABNORMAL_FLAGS: toMap(ABNORMAL_FLAGS),
  MEDICAL_ITEM_CATEGORIES: toMap(MEDICAL_ITEM_CATEGORIES),
  INSURANCE_CATEGORIES: toMap(INSURANCE_CATEGORIES),
  CHARGE_STATUSES: toMap(CHARGE_STATUSES),
  PAY_METHODS: toMap(PAY_METHODS),
  INVOICE_STATUSES: toMap(INVOICE_STATUSES),
  CHARGE_LINE_STATUSES: toMap(CHARGE_LINE_STATUSES),
  REFUND_STATUSES: toMap(REFUND_STATUSES),
  SETTLEMENT_STATUSES: toMap(SETTLEMENT_STATUSES),
  CLAIM_STATUSES: toMap(CLAIM_STATUSES),
  RECON_DIFF_TYPES: toMap(RECON_DIFF_TYPES),
  RECON_DIFF_STATUSES: toMap(RECON_DIFF_STATUSES),
  RECON_RESOLUTIONS: toMap(RECON_RESOLUTIONS),
  CATALOG_TYPES: toMap(CATALOG_TYPES),
  CATALOG_GRADES: toMap(CATALOG_GRADES),
  DAY_CLOSE_STATUSES: toMap(DAY_CLOSE_STATUSES),
  DRG_SOURCES: toMap(DRG_SOURCES)
}

export const DEFAULT_PAGE_SIZE = 10

// 演示视角：仅在 mock 模式下可切换，真实模式完全由登录态权限点决定
export const PERSONAS = [
  {
    key: 'admin',
    label: '信息科管理员',
    description: '全量诊疗、收费与医保权限，用于端到端演示',
    permissions: Object.values(P)
  },
  {
    key: 'clerk',
    label: '挂号员',
    description: '患者建档、号源查询、挂号/退号与签到',
    permissions: [
      P.PATIENT_READ,
      P.PATIENT_WRITE,
      P.PATIENT_MERGE,
      P.SCHEDULE_READ,
      P.REGISTRATION_READ,
      P.REGISTRATION_WRITE,
      P.REGISTRATION_CANCEL,
      P.VISIT_READ
    ]
  },
  {
    key: 'doctor',
    label: '门诊医生',
    description: '接诊、医嘱、门诊病历签名与检验影像查看',
    permissions: [
      P.PATIENT_READ,
      P.VISIT_READ,
      P.VISIT_START,
      P.VISIT_FINISH,
      P.ORDER_READ,
      P.ORDER_WRITE,
      P.ORDER_CANCEL,
      P.EMR_READ,
      P.EMR_WRITE,
      P.EMR_SIGN,
      P.LIS_READ,
      P.PACS_READ,
      P.FIN_READ
    ]
  },
  {
    key: 'nurse',
    label: '分诊护士',
    description: '队列叫号、分诊体征录入与医嘱执行',
    permissions: [
      P.PATIENT_READ,
      P.VISIT_READ,
      P.VISIT_TRIAGE,
      P.QUEUE_CALL,
      P.ORDER_READ,
      P.ORDER_EXECUTE,
      P.EMR_READ,
      P.LIS_READ
    ]
  },
  {
    key: 'cashier',
    label: '收费员',
    description: '收费台、试算、混合支付、退费与日结',
    permissions: [
      P.PATIENT_READ,
      P.VISIT_READ,
      P.FIN_READ,
      P.FIN_WRITE,
      P.FIN_CHARGE,
      P.FIN_CATALOG_WRITE
    ]
  },
  {
    key: 'insurance',
    label: '医保专员',
    description: '医保预结算、正式结算、申报、回款对账与目录',
    permissions: [
      P.PATIENT_READ,
      P.VISIT_READ,
      P.FIN_READ,
      P.FIN_SETTLE,
      P.FIN_CLAIM,
      P.FIN_RECON,
      P.FIN_CATALOG_WRITE
    ]
  },
  {
    key: 'viewer',
    label: '质控只读',
    description: '只读查看患者、就诊、病历与收费信息',
    permissions: [
      P.PATIENT_READ,
      P.VISIT_READ,
      P.ORDER_READ,
      P.EMR_READ,
      P.LIS_READ,
      P.PACS_READ,
      P.FIN_READ
    ]
  }
]

// 视角以 key 为唯一标识（toMap 按 value 建索引，会把所有视角折叠成 undefined，真实模式下 personaByPermissions 取不到值）
export const PERSONA_MAP = PERSONAS.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})
