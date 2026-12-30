export const TODO_TYPES = [
  { value: 'ALL', label: '全部类型' },
  { value: 'EXPENSE_APPROVAL', label: '费用审批' },
  { value: 'SYSTEM_TASK', label: '系统待办' }
]

export const TODO_STATUSES = [
  { value: 'ALL', label: '全部状态' },
  { value: 'PENDING', label: '待处理' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' }
]

export const TODO_PRIORITIES = [
  { value: 'ALL', label: '全部优先级' },
  { value: 'HIGH', label: '高' },
  { value: 'MEDIUM', label: '中' },
  { value: 'LOW', label: '低' }
]

export const MESSAGE_CATEGORIES = [
  { value: 'ALL', label: '全部消息' },
  { value: 'APPROVAL', label: '审批提醒' },
  { value: 'SYSTEM', label: '系统通知' },
  { value: 'ANNOUNCEMENT', label: '平台公告' },
  { value: 'SECURITY', label: '安全提醒' }
]

export const MESSAGE_FILTERS = [
  { value: 'ALL', label: '全部' },
  { value: 'UNREAD', label: '未读' }
]

export const TODO_STATUS_META = {
  PENDING: { label: '待处理', tone: 'warn' },
  APPROVED: { label: '已通过', tone: 'ok' },
  REJECTED: { label: '已驳回', tone: 'danger' }
}

export const TODO_PRIORITY_META = {
  HIGH: { label: '高优先级', tone: 'danger' },
  MEDIUM: { label: '中优先级', tone: 'warn' },
  LOW: { label: '低优先级', tone: 'gray' }
}

export const TODO_TYPE_LABELS = {
  EXPENSE_APPROVAL: '费用审批',
  SYSTEM_TASK: '系统待办'
}

export const MESSAGE_CATEGORY_LABELS = {
  APPROVAL: '审批提醒',
  SYSTEM: '系统通知',
  ANNOUNCEMENT: '平台公告',
  SECURITY: '安全提醒'
}

export function todoTypeLabel(type) {
  return TODO_TYPE_LABELS[type] || '系统待办'
}

export function messageCategoryLabel(category) {
  return MESSAGE_CATEGORY_LABELS[category] || '系统通知'
}

export function appInitial(app) {
  const name = app?.initial || (app?.brand || app?.name || '应用').replace('丰麟云', '')
  return name.charAt(0) || '应'
}

// 应用入口在工作台清单服务化之前由前端接管：
// 后端清单仍可能返回「丰麟云人力」「丰麟云财务」占位，这里统一为带业务域的全称并指向微应用路由
const APP_MANIFEST_OVERRIDES = {
  'fl-hcm': {
    name: '丰麟云人力·组织人事',
    description: '组织架构、编制、员工花名册、入转调离与通讯录',
    entryPath: '/apps/hcm'
  },
  'fl-hcm-att': {
    name: '丰麟云人力·考勤与排班',
    description: '打卡、我的考勤、请假加班、异常申诉、团队出勤与排班月结',
    entryPath: '/apps/hcm?tab=attendance'
  },
  'fl-hcm-recruit': {
    name: '丰麟云人力·招聘与人才',
    description: '招聘需求、候选人管道、面试安排与反馈、Offer 审批与转员工',
    entryPath: '/apps/hcm?tab=recruit'
  },
  'fl-hcm-perf': {
    name: '丰麟云人力·绩效与目标',
    description: '绩效周期、目标与 OKR、自评/上级评/互评、校准与结果发布',
    entryPath: '/apps/hcm?tab=performance'
  },
  'fl-hcm-training': {
    name: '丰麟云人力·培训与学习',
    description: '课程与课件、讲师、培训计划与预算、报名审批、排班签到、考试题库、证书到期提醒与合规完成率',
    entryPath: '/apps/hcm?tab=training'
  },
  'fl-fin': {
    name: '丰麟云财务·财务会计',
    description: '会计科目、凭证处理、期间关账与资产负债表/利润表/现金流量表',
    entryPath: '/apps/fin'
  },
  'fl-fin-ar': {
    name: '丰麟云财务·应收与收入',
    description: '客户主数据、销售发票、收款核销、账龄分析、信用额度与催收提醒',
    entryPath: '/apps/fin?tab=ar'
  },
  'fl-fin-ap': {
    name: '丰麟云财务·应付与结算',
    description: '供应商主数据、采购发票、付款核销、账龄分析、预付款与结算',
    entryPath: '/apps/fin?tab=ap'
  },
  'fl-fin-budget': {
    name: '丰麟云财务·全面预算',
    description: '预算模型与版本、按维度编制、提交审批锁定、执行数与差异分析、预算检查',
    entryPath: '/apps/fin?tab=budget'
  },
  'fl-fin-tax': {
    name: '丰麟云财务·税务与发票',
    description: '税率税码、销项/进项发票池、查验登记、增值税与附加税、企业所得税、税款缴纳与税务台账',
    entryPath: '/apps/fin?tab=tax'
  },
  'fl-fin-travel': {
    name: '丰麟云财务·商旅与差旅',
    description: '出差申请与审批、差旅标准对照、机票酒店用车预订、改签取消、月度对账与回写报销',
    entryPath: '/apps/fin?tab=travel'
  },
  'fl-fin-treasury': {
    name: '丰麟云财务·资金与银企',
    description: '银行账户、资金计划、收付款指令与执行、头寸与余额、票据管理与资金归集',
    entryPath: '/apps/fin?tab=treasury'
  },
  'fl-fin-consolidation': {
    name: '丰麟云财务·集团合并',
    description: '合并架构与持股、内部交易对账、抵消分录、合并三表与多口径披露',
    entryPath: '/apps/fin?tab=consolidation'
  },
  // 资产域占位由前端接管为可启动的固定资产微应用：后端清单仍为 PLANNED / 未订阅时也允许进入
  'fl-asset': {
    name: '丰麟云资产·固定资产',
    description: '固定资产台账、领用调拨、折旧计提与盘点差异处理',
    entryPath: '/apps/eam',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  'fl-asset-facility': {
    name: '丰麟云资产·设施与空间',
    description: '楼宇楼层房间与工位占用、工位分配、会议室预约与冲突提示、门禁通行、访客预约放行、能耗抄表分摊与物业工单',
    entryPath: '/apps/eam?tab=facility',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 后端 wb_app 清单口径为 fl-eam-facility，与前端 mock 的 fl-asset-facility 指向同一入口
  'fl-eam-facility': {
    name: '丰麟云资产·设施与空间',
    description: '楼宇楼层房间与工位占用、工位分配、会议室预约与冲突提示、门禁通行、访客预约放行、能耗抄表分摊与物业工单',
    entryPath: '/apps/eam?tab=facility',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 合同域占位由前端接管为可启动的合同全生命周期微应用
  'fl-ctr': {
    name: '丰麟云合同·合同全生命周期',
    description: '合同起草、审批、签署、变更续签、履约里程碑与到期归档',
    entryPath: '/apps/grc',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 法务与诉讼、内控与审计复用合同微应用，按页签深链（appId 与后端 wb_app 清单一致）
  'fl-grc-legal': {
    name: '丰麟云合同·法务与诉讼',
    description: '诉讼仲裁案件与阶段推进、外聘律师与律所、法律咨询、知识产权、法律风险与法律费用',
    entryPath: '/apps/grc?tab=legal',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  'fl-grc-audit': {
    name: '丰麟云合同·内控与审计',
    description: '风险矩阵、内控流程与关键控制点、审计计划与项目、审计底稿、问题整改与举报调查',
    entryPath: '/apps/grc?tab=audit',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 薪酬域占位由前端接管为可启动的薪酬与个税微应用
  'fl-pay': {
    name: '丰麟云人力·薪酬与个税',
    description: '薪资档案、薪资项目与社保、算薪向导、工资表、工资条、个税与银行代发',
    entryPath: '/apps/pay',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 协同域占位由前端接管为可启动的协同办公微应用
  'fl-oa': {
    name: '丰麟云协同·协同办公',
    description: '协同首页、公告与已读回执、文档库与版本、会议室预约与纪要、日程与任务协作、档案管理与知识库',
    entryPath: '/apps/oac',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 供应链域占位由前端接管为可启动的供应链微应用，供应商 / 采购 / 库存仓储 / 物流运输 / 需求补货并列入口
  'fl-scm': {
    name: '丰麟云供应链·供应商管理',
    description: '供应商档案、准入审核、分类等级、联系人银行、资质附件元数据、冻结黑名单与绩效评估',
    entryPath: '/apps/scm?tab=supplier',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  'fl-scm-purchase': {
    name: '丰麟云供应链·采购管理',
    description: '请购单、询价比价、采购订单、审批、收货退货与价格库历史价',
    entryPath: '/apps/scm?tab=purchase',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  'fl-scm-inventory': {
    name: '丰麟云供应链·库存与仓储',
    description: '仓库库位、物料档案、出入库调拨盘点、预留、安全库存预警与移动加权平均成本',
    entryPath: '/apps/scm?tab=inventory',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  'fl-scm-logistics': {
    name: '丰麟云供应链·物流与运输',
    description: '承运商与线路、运输计划与配载、运单轨迹、运费结算对账、运输异常与赔付',
    entryPath: '/apps/scm?tab=logistics',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  'fl-scm-replenishment': {
    name: '丰麟云供应链·需求计划与补货',
    description: '需求预测与准确率、安全库存与服务水平、补货与调拨建议、缺料与齐套预警',
    entryPath: '/apps/scm?tab=replenishment',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 客户域占位由前端接管为可启动的客户 360 微应用，客户 / 线索商机 / 报价合同并列入口
  'fl-crm': {
    name: '丰麟云客户·客户 360',
    description: '客户档案、联系人与标签、活动时间线、商机 / 报价 / 合同 / 发票 360 聚合快照',
    entryPath: '/apps/crm?tab=account',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 项目域占位由前端接管为可启动的项目域微应用：立项与计划 / 执行与工时 / 成本与收入并列入口
  'fl-prj': {
    name: '丰麟云项目·立项与计划',
    description: '项目台账与立项审批、项目章程、WBS 与任务树、里程碑与甘特、基线与资源预算',
    entryPath: '/apps/pm?tab=project',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 数据域由前端接管为可启动的经营分析微应用：驾驶舱 / 自助分析 / 指标资产并列入口
  'fl-bi': {
    name: '丰麟云数据·经营分析驾驶舱',
    description: '经营 KPI 驾驶舱、自助分析与报表、指标口径与数据资产治理',
    entryPath: '/apps/bi?tab=dashboard',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 智能域由前端接管为可启动的智能决策微应用：经营预测 / 风险预警 / 智能审单 / 智能问答并列入口
  'fl-ai': {
    name: '丰麟云智能·经营预测',
    description: '销售与现金流预测、客户流失与经营异常预警、智能审单与智能问答',
    entryPath: '/apps/ai?tab=forecast',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 制造域占位由前端接管为可启动的制造运营微应用：工艺与 BOM / 生产计划与排程并列入口
  'fl-mom': {
    name: '丰麟云制造·工艺与 BOM',
    description: 'BOM 清单与多级结构、版本与生效、替代料与用量损耗、工艺路线与工序参数、ECN 变更审批',
    entryPath: '/apps/mom?tab=bom',
    subscription: 'SUBSCRIBED',
    availability: 'READY'
  },
  // 教育行业套件（EDU-ADM/STU/ACA/FEE）由独立微应用 frontend/apps/edu 承载：招生、学籍、教务按页签深链
  'fl-edu': {
    name: '丰麟云教育·招生学籍教务收费',
    description: '招生计划与报名审核、录取缴费与报到注册、学籍异动、课程与排课考务、账单与退费',
    entryPath: '/apps/edu?tab=admission'
  },
  'fl-edu-admission': {
    name: '丰麟云教育·招生与录取',
    description: '招生计划、报名与审核、考试与面试、录取与确认、报到注册',
    entryPath: '/apps/edu?tab=admission'
  },
  'fl-edu-student': {
    name: '丰麟云教育·学籍与异动',
    description: '学籍花名册、异动办理、学期注册与学籍统计',
    entryPath: '/apps/edu?tab=student'
  },
  'fl-edu-academic': {
    name: '丰麟云教育·教务排课与考务',
    description: '课程库、教学计划、班级与名单、排课与课表、考试安排',
    entryPath: '/apps/edu?tab=academic'
  },
  // 物流运输套件（SCM-TMS-01~04）由独立微应用 frontend/apps/tms 承载：订单、调度、轨迹、计费按页签深链
  'fl-tms': {
    name: '丰麟云物流·运输控制塔',
    description: '运输订单、调度派车与出车、GPS 轨迹与温控、运费计费与对账',
    entryPath: '/apps/tms?tab=order'
  },
  'fl-scm-tms-order': {
    name: '丰麟云物流·TMS 运输订单',
    description: '运输订单受理、确认与取消、运单生成、货物与温控要求',
    entryPath: '/apps/tms?tab=order'
  },
  'fl-scm-tms-dispatch': {
    name: '丰麟云物流·调度与派车',
    description: '调度池、派车单、车辆与司机班次、指派与改派、发车与回单',
    entryPath: '/apps/tms?tab=dispatch'
  },
  'fl-scm-tms-tracking': {
    name: '丰麟云物流·GPS 轨迹与温控',
    description: '运单轨迹监控、地理围栏与告警、冷链温控曲线',
    entryPath: '/apps/tms?tab=tracking'
  },
  'fl-scm-freight': {
    name: '丰麟云物流·运费计费与对账',
    description: '计费单、运价规则、对账单与差异处理',
    entryPath: '/apps/tms?tab=freight'
  },
  // 医疗健康套件（CLN-V01/V02a/V02b/V03、FIN-V01a/V01b）由独立微应用 frontend/apps/cln 承载：
  // 建档、挂号、接诊、病历、收费、医保结算按页签深链，入口统一 /apps/cln
  'fl-cln': {
    name: '丰麟云临床·门诊工作站',
    description: '患者主索引、号源挂号、签到叫号、接诊病历、医疗收费与医保结算',
    entryPath: '/apps/cln?tab=patient'
  },
  'fl-cln-web': {
    name: '丰麟云临床·门诊工作站',
    description: '患者主索引、号源挂号、签到叫号、接诊病历、医疗收费与医保结算',
    entryPath: '/apps/cln?tab=patient'
  },
  'fl-cln-patient': {
    name: '丰麟云临床·患者主索引',
    description: '患者建档与身份匹配、重复患者合并/拆分、患者主索引与就诊历史',
    entryPath: '/apps/cln?tab=patient'
  },
  'fl-cln-registration': {
    name: '丰麟云临床·号源与挂号',
    description: '号源发布与停诊、选号挂号、收费提示、签到与退号',
    entryPath: '/apps/cln?tab=registration'
  },
  'fl-cln-visit': {
    name: '丰麟云临床·签到分诊与接诊',
    description: '签到与叫号、过号处理、分诊、接诊、转诊与结束就诊',
    entryPath: '/apps/cln?tab=visit'
  },
  'fl-cln-emr': {
    name: '丰麟云临床·医嘱与门诊病历',
    description: '开医嘱与处方、提交执行停嘱、门诊病历书写签名与修订、检验影像结果',
    entryPath: '/apps/cln?tab=emr'
  },
  'fl-fin-medical': {
    name: '丰麟云临床·医疗收费',
    description: '待收费试算、自费与医保分段、混合支付、退费审批、票据与日结',
    entryPath: '/apps/cln?tab=charge'
  },
  'fl-fin-insurance': {
    name: '丰麟云临床·医保结算',
    description: '医保结算试算、正式结算、申报批次、回款登记与差异处理',
    entryPath: '/apps/cln?tab=insurance'
  },
  // 零售 POS 套件（CRM-V01/V02/V03）由独立微应用 frontend/apps/pos 承载：收银台、促销分摊、
  // 全渠道履约与门店库存按页签深链，入口统一 /apps/pos，收银台页签为 tab=pos
  'fl-pos': {
    name: '丰麟云零售·门店收银',
    description: '门店与收银台开班交班、扫码开单与聚合支付、退货冲正与日结、促销叠加与分摊、全渠道订单接入与门店库存对账',
    entryPath: '/apps/pos?tab=pos'
  },
  'fl-crm-pos': {
    name: '丰麟云零售·POS 收银与门店日结',
    description: '门店与收银台开班交班、扫码开单、促销试算、聚合支付、退货冲正与日结',
    entryPath: '/apps/pos?tab=pos'
  },
  'fl-crm-omni': {
    name: '丰麟云零售·全渠道订单中心',
    description: '第三方渠道订单接入、门店路由锁库、多门店拆单、发货与自提备货核销',
    entryPath: '/apps/pos?tab=omni'
  },
  'fl-crm-promo': {
    name: '丰麟云零售·促销与价格引擎',
    description: '满减折扣与门槛促销、优惠分摊与价格试算、促销优先级与叠加控制',
    entryPath: '/apps/pos?tab=promo'
  }
}

// 考勤与排班、招聘与人才、绩效与目标复用人力微应用，作为并列独立入口
export const HCM_ATTENDANCE_APP_ID = 'fl-hcm-att'
export const HCM_RECRUIT_APP_ID = 'fl-hcm-recruit'
export const HCM_PERF_APP_ID = 'fl-hcm-perf'
export const HCM_TRAINING_APP_ID = 'fl-hcm-training'

// 设施与空间复用资产微应用，按页签深链（appId 与资产域 wb_app 清单口径一致）
export const ASSET_FACILITY_APP_ID = 'fl-asset-facility'

const ASSET_FACILITY_ENTRY = {
  appId: ASSET_FACILITY_APP_ID,
  name: '丰麟云资产·设施与空间',
  brand: '丰麟云资产',
  domain: 'AST',
  description: '楼宇楼层房间与工位占用、工位分配、会议室预约与冲突提示、门禁通行、访客预约放行、能耗抄表分摊与物业工单',
  initial: '设',
  entryPath: '/apps/eam?tab=facility'
}

const HCM_ATTENDANCE_ENTRY = {
  appId: HCM_ATTENDANCE_APP_ID,
  name: '丰麟云人力·考勤与排班',
  brand: '丰麟云人力',
  domain: 'ATT',
  description: '打卡、我的考勤、请假加班、异常申诉、团队出勤与排班月结',
  initial: '考',
  entryPath: '/apps/hcm?tab=attendance'
}

const HCM_RECRUIT_ENTRY = {
  appId: HCM_RECRUIT_APP_ID,
  name: '丰麟云人力·招聘与人才',
  brand: '丰麟云人力',
  domain: 'HCM',
  description: '招聘需求、候选人管道、面试安排与反馈、Offer 审批与转员工',
  initial: '招',
  entryPath: '/apps/hcm?tab=recruit'
}

const HCM_PERF_ENTRY = {
  appId: HCM_PERF_APP_ID,
  name: '丰麟云人力·绩效与目标',
  brand: '丰麟云人力',
  domain: 'HCM',
  description: '绩效周期、目标与 OKR、自评/上级评/互评、校准与结果发布',
  initial: '绩',
  entryPath: '/apps/hcm?tab=performance'
}

const HCM_TRAINING_ENTRY = {
  appId: HCM_TRAINING_APP_ID,
  name: '丰麟云人力·培训与学习',
  brand: '丰麟云人力',
  domain: 'HCM',
  description: '课程与课件、讲师、培训计划与预算、报名与审批、班次排课、签到学时、考试题库、证书到期提醒、培训档案与合规完成率',
  initial: '培',
  entryPath: '/apps/hcm?tab=training'
}

export const FIN_AR_APP_ID = 'fl-fin-ar'
export const FIN_AP_APP_ID = 'fl-fin-ap'
export const FIN_BUDGET_APP_ID = 'fl-fin-budget'
export const FIN_TAX_APP_ID = 'fl-fin-tax'
export const FIN_TRAVEL_APP_ID = 'fl-fin-travel'
export const FIN_TREASURY_APP_ID = 'fl-fin-treasury'
export const FIN_CONSOLIDATION_APP_ID = 'fl-fin-consolidation'

export const SCM_PURCHASE_APP_ID = 'fl-scm-purchase'
export const SCM_INVENTORY_APP_ID = 'fl-scm-inventory'
export const SCM_LOGISTICS_APP_ID = 'fl-scm-logistics'
export const SCM_REPLENISHMENT_APP_ID = 'fl-scm-replenishment'

export const CRM_LEAD_APP_ID = 'fl-crm-lead'
export const CRM_QUOTE_APP_ID = 'fl-crm-quote'
export const CRM_ORDER_APP_ID = 'fl-crm-order'
export const CRM_MEMBER_APP_ID = 'fl-crm-member'
export const CRM_SERVICE_APP_ID = 'fl-crm-service'
export const CRM_CHANNEL_APP_ID = 'fl-crm-channel'

export const PM_EXECUTION_APP_ID = 'fl-pm-execution'
export const PM_FINANCE_APP_ID = 'fl-pm-finance'

export const BI_DASHBOARD_APP_ID = 'fl-bi-dashboard'
export const BI_ANALYSIS_APP_ID = 'fl-bi-analysis'
export const BI_METRIC_APP_ID = 'fl-bi-metric'

export const AI_FORECAST_APP_ID = 'fl-ai'
export const AI_RISK_APP_ID = 'fl-ai-risk'
export const AI_AUDIT_APP_ID = 'fl-ai-audit'
export const AI_ASSISTANT_APP_ID = 'fl-ai-assistant'

export const OAC_ARCHIVE_APP_ID = 'fl-oac-archive'
export const OAC_KNOWLEDGE_APP_ID = 'fl-oac-knowledge'
export const OAC_ADMIN_APP_ID = 'fl-oac-admin'

export const MOM_BOM_APP_ID = 'fl-mom-bom'
// appId 与制造域 wb_app 清单（backend/domains/workbench V21__mom_apps.sql）保持一致，避免应用中心重复入口
export const MOM_PLAN_APP_ID = 'fl-mom-planning'
export const MOM_EXECUTION_APP_ID = 'fl-mom-execution'
export const MOM_QUALITY_APP_ID = 'fl-mom-quality'
export const MOM_EQUIPMENT_APP_ID = 'fl-mom-equipment'

// appId 与合同域 wb_app 清单（backend/domains/workbench V24__grc_legal_audit_apps.sql）保持一致
export const GRC_LEGAL_APP_ID = 'fl-grc-legal'
export const GRC_AUDIT_APP_ID = 'fl-grc-audit'

const GRC_LEGAL_ENTRY = {
  appId: GRC_LEGAL_APP_ID,
  name: '丰麟云合同·法务与诉讼',
  brand: '丰麟云合同',
  domain: 'GRC',
  description: '诉讼仲裁案件台账与阶段推进、外聘律师与律所、法律咨询工单、知识产权与法律风险台账、法律费用',
  initial: '法',
  entryPath: '/apps/grc?tab=legal'
}

const GRC_AUDIT_ENTRY = {
  appId: GRC_AUDIT_APP_ID,
  name: '丰麟云合同·内控与审计',
  brand: '丰麟云合同',
  domain: 'GRC',
  description: '风险矩阵、内控流程与关键控制点、审计计划与项目、审计底稿、问题与整改跟踪、举报与调查',
  initial: '审',
  entryPath: '/apps/grc?tab=audit'
}

const BI_DASHBOARD_ENTRY = {
  appId: BI_DASHBOARD_APP_ID,
  name: '经营分析驾驶舱',
  brand: '丰麟云数据',
  domain: 'BI',
  description: '面向经营层的 KPI 驾驶舱，聚合收入、成本、客户与交付指标，支持筛选、刷新与发布',
  initial: '舱',
  entryPath: '/apps/bi?tab=dashboard'
}

const BI_ANALYSIS_ENTRY = {
  appId: BI_ANALYSIS_APP_ID,
  name: '自助分析与报表',
  brand: '丰麟云数据',
  domain: 'BI',
  description: '选择数据集自由组合维度、度量、筛选与排序，保存报表、导出 CSV 并订阅定时报表',
  initial: '析',
  entryPath: '/apps/bi?tab=analysis'
}

const BI_METRIC_ENTRY = {
  appId: BI_METRIC_APP_ID,
  name: '指标与数据资产',
  brand: '丰麟云数据',
  domain: 'BI',
  description: '指标口径、版本与负责人、指标血缘，以及数据资产目录、质量规则与业务术语表',
  initial: '标',
  entryPath: '/apps/bi?tab=metric'
}

const AI_FORECAST_ENTRY = {
  appId: AI_FORECAST_APP_ID,
  name: '丰麟云智能·经营预测',
  brand: '丰麟云智能',
  domain: 'AI',
  description: '销售与现金流预测曲线、实际与预测对比、置信区间、多模型回测与手动重算',
  initial: '预',
  entryPath: '/apps/ai?tab=forecast'
}

const AI_RISK_ENTRY = {
  appId: AI_RISK_APP_ID,
  name: '丰麟云智能·风险预警',
  brand: '丰麟云智能',
  domain: 'AI',
  description: '客户流失分层看板与特征贡献、风险名单与跟进，经营异常检测与序列对比',
  initial: '险',
  entryPath: '/apps/ai?tab=risk'
}

const AI_AUDIT_ENTRY = {
  appId: AI_AUDIT_APP_ID,
  name: '丰麟云智能·智能审单',
  brand: '丰麟云智能',
  domain: 'AI',
  description: '待审队列、风险分与命中规则明细、建议动作、批量处理与审计留痕',
  initial: '审',
  entryPath: '/apps/ai?tab=audit'
}

const AI_ASSISTANT_ENTRY = {
  appId: AI_ASSISTANT_APP_ID,
  name: '丰麟云智能·智能问答',
  brand: '丰麟云智能',
  domain: 'AI',
  description: '对话式经营问答、答案附数据来源与口径引用、连续追问与历史会话',
  initial: '问',
  entryPath: '/apps/ai?tab=assistant'
}

const OAC_ARCHIVE_ENTRY = {
  appId: OAC_ARCHIVE_APP_ID,
  name: '丰麟云协同·档案管理',
  brand: '丰麟云协同',
  domain: 'OA',
  description: '档案分类、案卷与卷内文件、保管期限与到期提醒、借阅申请审批归还、版本与访问日志',
  initial: '案',
  entryPath: '/apps/oac?tab=archive'
}

const OAC_KNOWLEDGE_ENTRY = {
  appId: OAC_KNOWLEDGE_APP_ID,
  name: '丰麟云协同·知识库',
  brand: '丰麟云协同',
  domain: 'OA',
  description: '知识空间与分类、文章与版本历史、评论、附件元数据、全文检索、发布审核与可见性标识',
  initial: '知',
  entryPath: '/apps/oac?tab=knowledge'
}

const OAC_ADMIN_ENTRY = {
  appId: OAC_ADMIN_APP_ID,
  name: '丰麟云协同·行政服务',
  brand: '丰麟云协同',
  domain: 'OA',
  description: '用车申请与派车归还、办公用品领用与库存、食堂订餐、宿舍分配、行政费用申请与行政服务台',
  initial: '行',
  entryPath: '/apps/oac?tab=admin'
}

const MOM_BOM_ENTRY = {
  appId: MOM_BOM_APP_ID,
  name: '丰麟云制造·工艺与 BOM',
  brand: '丰麟云制造',
  domain: 'MOM',
  description: 'BOM 清单与多级结构、版本与生效状态、替代料与用量损耗、工艺路线与工序参数、ECN 发起与审批',
  initial: '工',
  entryPath: '/apps/mom?tab=bom'
}

const MOM_PLAN_ENTRY = {
  appId: MOM_PLAN_APP_ID,
  name: '丰麟云制造·生产计划与排程',
  brand: '丰麟云制造',
  domain: 'MOM',
  description: 'MPS 主计划维护、MRP 毛需求与净需求、计划订单、产能负荷、APS 排程甘特与工单下达',
  initial: '产',
  entryPath: '/apps/mom?tab=planning'
}

const MOM_EXECUTION_ENTRY = {
  appId: MOM_EXECUTION_APP_ID,
  name: '丰麟云制造·车间执行',
  brand: '丰麟云制造',
  domain: 'MOM',
  description: '工单派工、工序报工（良品 / 不良 / 工时）、条码信息、在制进度、安灯异常处理与生产看板',
  initial: '车',
  entryPath: '/apps/mom?tab=execution'
}

const MOM_QUALITY_ENTRY = {
  appId: MOM_QUALITY_APP_ID,
  name: '丰麟云制造·质量管理',
  brand: '丰麟云制造',
  domain: 'MOM',
  description: 'IQC / IPQC / OQC 检验单与检验项、抽样判定、NCR 与 8D、批次追溯与 SPC 控制图',
  initial: '质',
  entryPath: '/apps/mom?tab=quality'
}

const MOM_EQUIPMENT_ENTRY = {
  appId: MOM_EQUIPMENT_APP_ID,
  name: '丰麟云制造·设备与 TPM',
  brand: '丰麟云制造',
  domain: 'MOM',
  description: '设备台账、点检与保养计划、维修工单、备件领用、停机记录与 OEE 损失分析',
  initial: '设',
  entryPath: '/apps/mom?tab=equipment'
}

const PM_EXECUTION_ENTRY = {
  appId: PM_EXECUTION_APP_ID,
  name: '丰麟云项目·执行与工时',
  brand: '丰麟云项目',
  domain: 'PRJ',
  description: '任务看板与进度推进、工时填报与周视图审批、问题与风险台账、变更请求',
  initial: '执',
  entryPath: '/apps/pm?tab=execution'
}

const PM_FINANCE_ENTRY = {
  appId: PM_FINANCE_APP_ID,
  name: '丰麟云项目·成本与收入',
  brand: '丰麟云项目',
  domain: 'PRJ',
  description: '人工 / 费用 / 采购成本归集、里程碑与完工百分比收入确认、开票计划、项目损益与毛利率',
  initial: '成',
  entryPath: '/apps/pm?tab=finance'
}

const CRM_LEAD_ENTRY = {
  appId: CRM_LEAD_APP_ID,
  name: '丰麟云客户·线索与商机',
  brand: '丰麟云客户',
  domain: 'CRM',
  description: '线索培育与转客户、商机看板与阶段推进、金额概率加权预测、赢输原因与竞争对手',
  initial: '线',
  entryPath: '/apps/crm?tab=lead'
}

const CRM_QUOTE_ENTRY = {
  appId: CRM_QUOTE_APP_ID,
  name: '丰麟云客户·报价与销售合同',
  brand: '丰麟云客户',
  domain: 'CRM',
  description: '报价单多版本与行项目折扣、审批流转与转销售合同；销售合同签署与回款跟踪',
  initial: '价',
  entryPath: '/apps/crm?tab=quote'
}

const CRM_ORDER_ENTRY = {
  appId: CRM_ORDER_APP_ID,
  name: '丰麟云客户·订单与履约',
  brand: '丰麟云客户',
  domain: 'CRM',
  description: '销售订单从报价或合同转入，确认、发货、签收、退货全流程履约，回款状态与销售发票关联',
  initial: '单',
  entryPath: '/apps/crm?tab=order'
}

const CRM_MEMBER_ENTRY = {
  appId: CRM_MEMBER_APP_ID,
  name: '丰麟云客户·会员与营销',
  brand: '丰麟云客户',
  domain: 'CRM',
  description: '会员档案与等级、积分台账、优惠券、营销活动、客群分群、活动成员与 ROI 指标',
  initial: '会',
  entryPath: '/apps/crm?tab=member'
}

const CRM_SERVICE_ENTRY = {
  appId: CRM_SERVICE_APP_ID,
  name: '丰麟云客户·售后服务与工单',
  brand: '丰麟云客户',
  domain: 'CRM',
  description: '服务请求受理、派单与工程师、SLA 倒计时与升级、备件领用、服务记录与回访满意度、服务合同与保养计划',
  initial: '服',
  entryPath: '/apps/crm?tab=service'
}

const CRM_CHANNEL_ENTRY = {
  appId: CRM_CHANNEL_APP_ID,
  name: '丰麟云客户·渠道与经销',
  brand: '丰麟云客户',
  domain: 'CRM',
  description: '经销商列表与准入、等级与渠道政策、返利规则与结算单、渠道订单、库存上报视图与渠道门户数据',
  initial: '渠',
  entryPath: '/apps/crm?tab=channel'
}

const SCM_PURCHASE_ENTRY = {
  appId: SCM_PURCHASE_APP_ID,
  name: '丰麟云供应链·采购管理',
  brand: '丰麟云供应链',
  domain: 'SCM',
  description: '请购单、询价比价、采购订单、审批、收货退货与价格库历史价',
  initial: '采',
  entryPath: '/apps/scm?tab=purchase'
}

const SCM_INVENTORY_ENTRY = {
  appId: SCM_INVENTORY_APP_ID,
  name: '丰麟云供应链·库存与仓储',
  brand: '丰麟云供应链',
  domain: 'SCM',
  description: '仓库库位、物料档案、出入库调拨盘点、预留、安全库存预警与移动加权平均成本',
  initial: '仓',
  entryPath: '/apps/scm?tab=inventory'
}

const SCM_LOGISTICS_ENTRY = {
  appId: SCM_LOGISTICS_APP_ID,
  name: '丰麟云供应链·物流与运输',
  brand: '丰麟云供应链',
  domain: 'SCM',
  description: '承运商与线路、运输计划与配载、运单轨迹、运费结算对账、运输异常与赔付',
  initial: '运',
  entryPath: '/apps/scm?tab=logistics'
}

const SCM_REPLENISHMENT_ENTRY = {
  appId: SCM_REPLENISHMENT_APP_ID,
  name: '丰麟云供应链·需求计划与补货',
  brand: '丰麟云供应链',
  domain: 'SCM',
  description: '需求预测与准确率、安全库存与服务水平、补货与调拨建议、缺料与齐套预警',
  initial: '补',
  entryPath: '/apps/scm?tab=replenishment'
}

const FIN_AR_ENTRY = {
  appId: FIN_AR_APP_ID,
  name: '丰麟云财务·应收与收入',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '客户主数据、销售发票、收款核销、账龄分析、信用额度与催收提醒',
  initial: '应',
  entryPath: '/apps/fin?tab=ar'
}

const FIN_AP_ENTRY = {
  appId: FIN_AP_APP_ID,
  name: '丰麟云财务·应付与结算',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '供应商主数据、采购发票、付款核销、账龄分析、预付款与结算',
  initial: '付',
  entryPath: '/apps/fin?tab=ap'
}

const FIN_BUDGET_ENTRY = {
  appId: FIN_BUDGET_APP_ID,
  name: '丰麟云财务·全面预算',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '预算模型与版本、按维度编制、提交审批锁定、执行数与差异分析、预算检查',
  initial: '预',
  entryPath: '/apps/fin?tab=budget'
}

const FIN_TAX_ENTRY = {
  appId: FIN_TAX_APP_ID,
  name: '丰麟云财务·税务与发票',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '税率税码、销项/进项发票池、查验登记、增值税与附加税、企业所得税、税款缴纳与税务台账',
  initial: '税',
  entryPath: '/apps/fin?tab=tax'
}

const FIN_TRAVEL_ENTRY = {
  appId: FIN_TRAVEL_APP_ID,
  name: '丰麟云财务·商旅与差旅',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '出差申请与审批、差旅标准对照、机票酒店用车预订、改签取消、月度对账与回写报销',
  initial: '旅',
  entryPath: '/apps/fin?tab=travel'
}

const FIN_TREASURY_ENTRY = {
  appId: FIN_TREASURY_APP_ID,
  name: '丰麟云财务·资金与银企',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '银行账户、资金计划、收付款指令与执行、头寸与余额、票据管理与资金归集',
  initial: '资',
  entryPath: '/apps/fin?tab=treasury'
}

const FIN_CONSOLIDATION_ENTRY = {
  appId: FIN_CONSOLIDATION_APP_ID,
  name: '丰麟云财务·集团合并',
  brand: '丰麟云财务',
  domain: 'FIN',
  description: '合并架构与持股、内部交易对账、抵消分录、合并三表与多口径披露',
  initial: '并',
  entryPath: '/apps/fin?tab=consolidation'
}

export function normalizeAppManifest(app) {
  if (!app) {
    return app
  }
  const override = APP_MANIFEST_OVERRIDES[app.appId]
  if (!override) {
    return app
  }
  // 固定资产、合同全生命周期、法务与诉讼、内控与审计、薪酬与个税、协同办公、应收应付、全面预算、税务与发票、供应链、客户域为前端接管的可启动入口，不受后端 PLANNED / 未订阅占位限制
  if (['fl-asset', 'fl-asset-facility', 'fl-eam-facility', 'fl-ctr', 'fl-grc-legal', 'fl-grc-audit', 'fl-pay', 'fl-oa', 'fl-fin-ar', 'fl-fin-ap', 'fl-fin-budget', 'fl-fin-tax', 'fl-fin-travel', 'fl-fin-treasury', 'fl-fin-consolidation', 'fl-scm', 'fl-scm-purchase', 'fl-scm-inventory', 'fl-scm-logistics', 'fl-scm-replenishment', 'fl-crm', 'fl-prj', 'fl-bi', 'fl-ai', 'fl-mom', 'fl-edu', 'fl-edu-admission', 'fl-edu-student', 'fl-edu-academic', 'fl-tms', 'fl-scm-tms-order', 'fl-scm-tms-dispatch', 'fl-scm-tms-tracking', 'fl-scm-freight', 'fl-cln', 'fl-cln-web', 'fl-cln-patient', 'fl-cln-registration', 'fl-cln-visit', 'fl-cln-emr', 'fl-fin-medical', 'fl-fin-insurance', 'fl-pos', 'fl-crm-pos', 'fl-crm-omni', 'fl-crm-promo'].includes(app.appId)) {
    return { ...app, ...override, subscription: 'SUBSCRIBED', availability: 'READY' }
  }
  if (app.subscription !== 'SUBSCRIBED') {
    return app
  }
  return {
    ...app,
    ...override,
    availability: 'READY'
  }
}

// 已订阅清单展开：组织人事之后并列插入考勤、招聘、绩效入口；财务会计之后并列插入应收、应付、全面预算、税务与发票入口
export function expandAppEntries(apps = []) {
  const result = []
  const list = Array.isArray(apps) ? apps : []
  const existing = new Set(list.map(app => app?.appId))
  list.forEach(app => {
    result.push(app)
    if (app?.appId === 'fl-hcm' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(HCM_ATTENDANCE_APP_ID)) {
        result.push({ ...app, ...HCM_ATTENDANCE_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(HCM_RECRUIT_APP_ID)) {
        result.push({ ...app, ...HCM_RECRUIT_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(HCM_PERF_APP_ID)) {
        result.push({ ...app, ...HCM_PERF_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(HCM_TRAINING_APP_ID)) {
        result.push({ ...app, ...HCM_TRAINING_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-ctr' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(GRC_LEGAL_APP_ID)) {
        result.push({ ...app, ...GRC_LEGAL_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(GRC_AUDIT_APP_ID)) {
        result.push({ ...app, ...GRC_AUDIT_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-asset' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(ASSET_FACILITY_APP_ID) && !existing.has('fl-eam-facility')) {
        result.push({ ...app, ...ASSET_FACILITY_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-fin' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(FIN_AR_APP_ID)) {
        result.push({ ...app, ...FIN_AR_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(FIN_AP_APP_ID)) {
        result.push({ ...app, ...FIN_AP_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(FIN_BUDGET_APP_ID)) {
        result.push({ ...app, ...FIN_BUDGET_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(FIN_TAX_APP_ID)) {
        result.push({ ...app, ...FIN_TAX_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(FIN_TRAVEL_APP_ID)) {
        result.push({ ...app, ...FIN_TRAVEL_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(FIN_TREASURY_APP_ID)) {
        result.push({ ...app, ...FIN_TREASURY_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(FIN_CONSOLIDATION_APP_ID)) {
        result.push({ ...app, ...FIN_CONSOLIDATION_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-scm' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(SCM_PURCHASE_APP_ID)) {
        result.push({ ...app, ...SCM_PURCHASE_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(SCM_INVENTORY_APP_ID)) {
        result.push({ ...app, ...SCM_INVENTORY_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(SCM_LOGISTICS_APP_ID)) {
        result.push({ ...app, ...SCM_LOGISTICS_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(SCM_REPLENISHMENT_APP_ID)) {
        result.push({ ...app, ...SCM_REPLENISHMENT_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-crm' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(CRM_LEAD_APP_ID)) {
        result.push({ ...app, ...CRM_LEAD_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(CRM_QUOTE_APP_ID)) {
        result.push({ ...app, ...CRM_QUOTE_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(CRM_ORDER_APP_ID)) {
        result.push({ ...app, ...CRM_ORDER_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(CRM_MEMBER_APP_ID)) {
        result.push({ ...app, ...CRM_MEMBER_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(CRM_SERVICE_APP_ID)) {
        result.push({ ...app, ...CRM_SERVICE_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(CRM_CHANNEL_APP_ID)) {
        result.push({ ...app, ...CRM_CHANNEL_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-prj' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(PM_EXECUTION_APP_ID)) {
        result.push({ ...app, ...PM_EXECUTION_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(PM_FINANCE_APP_ID)) {
        result.push({ ...app, ...PM_FINANCE_ENTRY, lastUsedAt: '' })
      }
    }
    if (app?.appId === 'fl-ai' && app.subscription === 'SUBSCRIBED') {
      if (!existing.has(AI_RISK_APP_ID)) {
        result.push({ ...app, ...AI_RISK_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(AI_AUDIT_APP_ID)) {
        result.push({ ...app, ...AI_AUDIT_ENTRY, lastUsedAt: '' })
      }
      if (!existing.has(AI_ASSISTANT_APP_ID)) {
        result.push({ ...app, ...AI_ASSISTANT_ENTRY, lastUsedAt: '' })
      }
    }
  })
  return result
}

// 数据域清单由前端接管：后端清单未提供 fl-bi 时，仍然并列展示驾驶舱 / 自助分析 / 指标资产三个入口
export function appendBiEntries(apps = [], keyword = '') {
  const list = Array.isArray(apps) ? apps : []
  const existing = new Set(list.map(app => app?.appId))
  const text = String(keyword || '').trim().toLowerCase()
  const entries = [BI_DASHBOARD_ENTRY, BI_ANALYSIS_ENTRY, BI_METRIC_ENTRY]
    .filter(entry => !text || [entry.name, entry.brand, entry.domain]
      .some(value => String(value).toLowerCase().includes(text)))
    .filter(entry => !existing.has(entry.appId))
    .map(entry => ({ ...entry, subscription: 'SUBSCRIBED', availability: 'READY', lastUsedAt: '' }))
  return [...list, ...entries]
}

// 智能域清单由前端接管：后端清单未提供 fl-ai 时，仍然并列展示预测 / 风险 / 审单 / 问答四个入口
export function appendAiEntries(apps = [], keyword = '') {
  const list = Array.isArray(apps) ? apps : []
  const existing = new Set(list.map(app => app?.appId))
  const text = String(keyword || '').trim().toLowerCase()
  const entries = [AI_FORECAST_ENTRY, AI_RISK_ENTRY, AI_AUDIT_ENTRY, AI_ASSISTANT_ENTRY]
    .filter(entry => !text || [entry.name, entry.brand, entry.domain]
      .some(value => String(value).toLowerCase().includes(text)))
    .filter(entry => !existing.has(entry.appId))
    .map(entry => ({ ...entry, subscription: 'SUBSCRIBED', availability: 'READY', lastUsedAt: '' }))
  return [...list, ...entries]
}

// 协同域档案管理、知识库与行政服务复用协同办公微应用，按页签深链，后端清单未提供时也并列展示
export function appendOacEntries(apps = [], keyword = '') {
  const list = Array.isArray(apps) ? apps : []
  const existing = new Set(list.map(app => app?.appId))
  const text = String(keyword || '').trim().toLowerCase()
  const entries = [OAC_ARCHIVE_ENTRY, OAC_KNOWLEDGE_ENTRY, OAC_ADMIN_ENTRY]
    .filter(entry => !text || [entry.name, entry.brand, entry.domain]
      .some(value => String(value).toLowerCase().includes(text)))
    .filter(entry => !existing.has(entry.appId))
    .map(entry => ({ ...entry, subscription: 'SUBSCRIBED', availability: 'READY', lastUsedAt: '' }))
  return [...list, ...entries]
}

// 制造域工艺与 BOM / 生产计划与排程 / 车间执行 / 质量管理 / 设备与 TPM 复用制造微应用，按页签深链；
// 后端清单尚未提供 fl-mom 时也并列展示可启动入口
export function appendMomEntries(apps = [], keyword = '') {
  const list = Array.isArray(apps) ? apps : []
  const existing = new Set(list.map(app => app?.appId))
  const text = String(keyword || '').trim().toLowerCase()
  const entries = [MOM_BOM_ENTRY, MOM_PLAN_ENTRY, MOM_EXECUTION_ENTRY, MOM_QUALITY_ENTRY, MOM_EQUIPMENT_ENTRY]
    .filter(entry => !text || [entry.name, entry.brand, entry.domain]
      .some(value => String(value).toLowerCase().includes(text)))
    .filter(entry => !existing.has(entry.appId))
    .map(entry => ({ ...entry, subscription: 'SUBSCRIBED', availability: 'READY', lastUsedAt: '' }))
  return [...list, ...entries]
}
