// 丰麟云制造域 · 微应用常量：权限点、导航、状态字典与演示视角
// 权限点与后端 /api/mom/** 鉴权口径一致，前端仅做入口隐藏与按钮禁用，最终以后端判定为准

export const MOM_PERMISSIONS = {
  BOM_READ: 'mom:bom:read',
  BOM_WRITE: 'mom:bom:write',
  BOM_RELEASE: 'mom:bom:release',
  PLAN_READ: 'mom:plan:read',
  PLAN_WRITE: 'mom:plan:write',
  PLAN_RUN: 'mom:plan:run',
  EXEC_READ: 'mom:execution:read',
  EXEC_WRITE: 'mom:execution:write',
  EXEC_REPORT: 'mom:execution:report',
  QUALITY_READ: 'mom:quality:read',
  QUALITY_WRITE: 'mom:quality:write',
  QUALITY_INSPECT: 'mom:quality:inspect',
  EQUIPMENT_READ: 'mom:equipment:read',
  EQUIPMENT_WRITE: 'mom:equipment:write',
  EQUIPMENT_MAINTAIN: 'mom:equipment:maintain',
  COST_READ: 'mom:cost:read',
  COST_RUN: 'mom:cost:run'
}

export const PERMISSION_LABELS = {
  'mom:bom:read': '查看 BOM、工艺路线与 ECN',
  'mom:bom:write': '维护 BOM、替代料与发起 ECN',
  'mom:bom:release': '发布 BOM / 工艺路线版本与 ECN 审批',
  'mom:plan:read': '查看 MPS、MRP、产能、APS 与工单',
  'mom:plan:write': '维护 MPS 主计划与工单下达',
  'mom:plan:run': '执行 MRP 运算与 APS 重新排程',
  'mom:execution:read': '查看派工、报工、条码、在制、安灯与生产看板',
  'mom:execution:write': '执行派工、工序报工与安灯异常处理',
  'mom:execution:report': '提交工序报工（良品 / 不良 / 返修与工时）',
  'mom:quality:read': '查看检验单、抽样判定、NCR / 8D、批次追溯与 SPC',
  'mom:quality:write': '发起 NCR 与推进 8D 措施',
  'mom:quality:inspect': '执行检验判定与 SPC 子组记录',
  'mom:equipment:read': '查看设备台账、点检保养、维修、备件、停机与 OEE',
  'mom:equipment:write': '维护设备台账与设备报修',
  'mom:equipment:maintain': '执行点检保养、维修完工与备件领用',
  'mom:cost:read': '查看标准成本、成本归集、结算、差异与成本还原',
  'mom:cost:run': '维护标准成本、执行卷积、归集与期间结算'
}

// 顶层页签对应工作台两个入口：工艺与 BOM / 生产计划与排程
export const MODULES = [
  {
    key: 'bom',
    label: '工艺与 BOM',
    icon: '工',
    permission: MOM_PERMISSIONS.BOM_READ,
    kicker: 'MOM-05 · PROCESS & BOM',
    desc: 'BOM 清单与多级结构、版本与生效状态、替代料与用量损耗、工艺路线与工序参数、ECN 变更发起与审批。',
    tabs: [
      { key: 'boms', label: 'BOM 清单', permission: MOM_PERMISSIONS.BOM_READ },
      { key: 'tree', label: '多级结构', permission: MOM_PERMISSIONS.BOM_READ },
      { key: 'routing', label: '工艺路线', permission: MOM_PERMISSIONS.BOM_READ },
      { key: 'ecn', label: 'ECN 变更', permission: MOM_PERMISSIONS.BOM_READ }
    ]
  },
  {
    key: 'planning',
    label: '生产计划与排程',
    icon: '产',
    permission: MOM_PERMISSIONS.PLAN_READ,
    kicker: 'MOM-01 · PLANNING & SCHEDULING',
    desc: 'MPS 主计划维护、MRP 运算参数与毛/净需求、计划订单、产能负荷、APS 排程甘特与工单下达。',
    tabs: [
      { key: 'mps', label: 'MPS 主计划', permission: MOM_PERMISSIONS.PLAN_READ },
      { key: 'mrp', label: 'MRP 运算', permission: MOM_PERMISSIONS.PLAN_READ },
      { key: 'capacity', label: '产能负荷', permission: MOM_PERMISSIONS.PLAN_READ },
      { key: 'aps', label: 'APS 排程', permission: MOM_PERMISSIONS.PLAN_READ },
      { key: 'orders', label: '工单下达', permission: MOM_PERMISSIONS.PLAN_READ }
    ]
  },
  {
    key: 'execution',
    label: '车间执行',
    icon: '车',
    permission: MOM_PERMISSIONS.EXEC_READ,
    kicker: 'MOM-02 · SHOP FLOOR EXECUTION',
    desc: '工单派工到班组与工位、工序报工（良品 / 不良 / 工时）、条码与批次、在制进度、安灯异常上报处理与生产看板。',
    tabs: [
      { key: 'dispatch', label: '工单派工', permission: MOM_PERMISSIONS.EXEC_READ },
      { key: 'report', label: '工序报工', permission: MOM_PERMISSIONS.EXEC_READ },
      { key: 'barcode', label: '条码信息', permission: MOM_PERMISSIONS.EXEC_READ },
      { key: 'wip', label: '在制与进度', permission: MOM_PERMISSIONS.EXEC_READ },
      { key: 'andon', label: '安灯异常', permission: MOM_PERMISSIONS.EXEC_READ },
      { key: 'board', label: '生产看板', permission: MOM_PERMISSIONS.EXEC_READ }
    ]
  },
  {
    key: 'quality',
    label: '质量管理',
    icon: '质',
    permission: MOM_PERMISSIONS.QUALITY_READ,
    kicker: 'MOM-03 · QUALITY MANAGEMENT',
    desc: 'IQC / IPQC / OQC 检验单与检验项、抽样方案与判定、NCR 与 8D 闭环、正向批次追溯与 SPC 控制图。',
    tabs: [
      { key: 'inspection', label: '检验单', permission: MOM_PERMISSIONS.QUALITY_READ },
      { key: 'sampling', label: '抽样与判定', permission: MOM_PERMISSIONS.QUALITY_READ },
      { key: 'ncr', label: 'NCR 与 8D', permission: MOM_PERMISSIONS.QUALITY_READ },
      { key: 'trace', label: '批次追溯', permission: MOM_PERMISSIONS.QUALITY_READ },
      { key: 'spc', label: 'SPC 图', permission: MOM_PERMISSIONS.QUALITY_READ }
    ]
  },
  {
    key: 'equipment',
    label: '设备与 TPM',
    icon: '设',
    permission: MOM_PERMISSIONS.EQUIPMENT_READ,
    kicker: 'MOM-04 · EQUIPMENT & TPM',
    desc: '设备台账与关键度、点检与保养计划执行、维修工单、备件领用、停机记录与 OEE 可用率 / 性能 / 质量损失分析。',
    tabs: [
      { key: 'assets', label: '设备台账', permission: MOM_PERMISSIONS.EQUIPMENT_READ },
      { key: 'maintenance', label: '点检与保养', permission: MOM_PERMISSIONS.EQUIPMENT_READ },
      { key: 'repair', label: '维修工单', permission: MOM_PERMISSIONS.EQUIPMENT_READ },
      { key: 'spare', label: '备件领用', permission: MOM_PERMISSIONS.EQUIPMENT_READ },
      { key: 'downtime', label: '停机与 OEE', permission: MOM_PERMISSIONS.EQUIPMENT_READ }
    ]
  },
  {
    key: 'cost',
    label: '成本核算',
    icon: '本',
    permission: MOM_PERMISSIONS.COST_READ,
    kicker: 'MOM-V01 · MANUFACTURING COSTING',
    desc: '标准成本与版本、BOM 逐层卷积、料工费归集、在制与完工结转、价差量差分析与成本还原。',
    tabs: [
      { key: 'standards', label: '标准成本与版本', permission: MOM_PERMISSIONS.COST_READ },
      { key: 'rollup', label: 'BOM 逐层卷积', permission: MOM_PERMISSIONS.COST_READ },
      { key: 'collect', label: '料工费归集', permission: MOM_PERMISSIONS.COST_READ },
      { key: 'settle', label: '在制与完工结转', permission: MOM_PERMISSIONS.COST_READ },
      { key: 'variance', label: '价差量差', permission: MOM_PERMISSIONS.COST_READ },
      { key: 'restoration', label: '成本还原', permission: MOM_PERMISSIONS.COST_READ }
    ]
  }
]

export const MODULE_MAP = MODULES.reduce((result, item) => {
  result[item.key] = item
  return result
}, {})

export const BOM_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'RELEASED', label: '已发布', tone: 'ok' },
  { value: 'INACTIVE', label: '已停用', tone: 'danger' }
]

export const ROUTE_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'RELEASED', label: '已发布', tone: 'ok' },
  { value: 'INACTIVE', label: '已停用', tone: 'danger' }
]

export const ECN_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'PENDING', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已通过', tone: 'ok' },
  { value: 'EFFECTIVE', label: '已生效', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' }
]

export const ECN_TYPES = [
  { value: 'BOM', label: 'BOM 变更' },
  { value: 'ROUTING', label: '工艺路线变更' }
]

export const MPS_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'CONFIRMED', label: '已确认', tone: 'ok' },
  { value: 'CLOSED', label: '已关闭', tone: 'danger' }
]

export const PRIORITIES = [
  { value: 'HIGH', label: '高', tone: 'danger' },
  { value: 'MEDIUM', label: '中', tone: 'warn' },
  { value: 'LOW', label: '低', tone: 'gray' }
]

export const LOT_POLICIES = [
  { value: 'LOT_FOR_LOT', label: '逐批（L4L）' },
  { value: 'FIXED', label: '固定批量' },
  { value: 'WEEKLY', label: '周批量' }
]

export const MRP_ORDER_TYPES = [
  { value: 'MAKE', label: '自制', tone: 'info' },
  { value: 'BUY', label: '采购', tone: 'warn' }
]

export const WORK_ORDER_STATUSES = [
  { value: 'PLANNED', label: '计划', tone: 'gray' },
  { value: 'RELEASED', label: '已下达', tone: 'info' },
  { value: 'IN_PROGRESS', label: '生产中', tone: 'warn' },
  { value: 'DONE', label: '已完工', tone: 'ok' }
]

// ---------- 车间执行
export const DISPATCH_STATUSES = [
  { value: 'PENDING', label: '待派工', tone: 'gray' },
  { value: 'DISPATCHED', label: '已派工', tone: 'info' },
  { value: 'IN_PROGRESS', label: '生产中', tone: 'warn' },
  { value: 'DONE', label: '已完工', tone: 'ok' }
]

export const SHIFTS = [
  { value: 'A', label: '早班 A' },
  { value: 'B', label: '中班 B' },
  { value: 'C', label: '夜班 C' }
]

export const BARCODE_STATUSES = [
  { value: 'CREATED', label: '已生成', tone: 'gray' },
  { value: 'IN_PROCESS', label: '在制', tone: 'warn' },
  { value: 'FINISHED', label: '已完工', tone: 'ok' },
  { value: 'HOLD', label: '冻结', tone: 'danger' }
]

export const ANDON_TYPES = [
  { value: 'EQUIPMENT', label: '设备异常', tone: 'danger' },
  { value: 'MATERIAL', label: '物料短缺', tone: 'warn' },
  { value: 'QUALITY', label: '质量异常', tone: 'danger' },
  { value: 'PROCESS', label: '工艺异常', tone: 'info' },
  { value: 'SAFETY', label: '安全环境', tone: 'danger' }
]

export const ANDON_LEVELS = [
  { value: 'HIGH', label: '一级（停线）', tone: 'danger' },
  { value: 'MEDIUM', label: '二级（降速）', tone: 'warn' },
  { value: 'LOW', label: '三级（提醒）', tone: 'gray' }
]

export const ANDON_STATUSES = [
  { value: 'OPEN', label: '待响应', tone: 'danger' },
  { value: 'ACK', label: '处理中', tone: 'warn' },
  { value: 'CLOSED', label: '已关闭', tone: 'ok' }
]

// ---------- 质量管理
export const INSPECTION_TYPES = [
  { value: 'IQC', label: 'IQC 来料检验' },
  { value: 'IPQC', label: 'IPQC 过程检验' },
  { value: 'OQC', label: 'OQC 出货检验' }
]

export const INSPECTION_STATUSES = [
  { value: 'PENDING', label: '待判定', tone: 'warn' },
  { value: 'PASS', label: '合格', tone: 'ok' },
  { value: 'FAIL', label: '不合格', tone: 'danger' },
  { value: 'CONCESSION', label: '让步接收', tone: 'info' }
]

export const AQL_LEVELS = [
  { value: 'I', label: '一般检验水平 I' },
  { value: 'II', label: '一般检验水平 II' },
  { value: 'III', label: '一般检验水平 III' },
  { value: 'S-1', label: '特殊检验水平 S-1' }
]

export const NCR_STATUSES = [
  { value: 'OPEN', label: '已开启', tone: 'danger' },
  { value: 'ANALYSIS', label: '原因分析', tone: 'warn' },
  { value: 'ACTION', label: '措施执行', tone: 'info' },
  { value: 'CLOSED', label: '已关闭', tone: 'ok' }
]

export const NCR_SEVERITIES = [
  { value: 'CRITICAL', label: '严重', tone: 'danger' },
  { value: 'MAJOR', label: '主要', tone: 'warn' },
  { value: 'MINOR', label: '轻微', tone: 'gray' }
]

export const EIGHT_D_STAGES = [
  { key: 'D1', label: '成立小组' },
  { key: 'D2', label: '描述问题' },
  { key: 'D3', label: '临时围堵' },
  { key: 'D4', label: '根本原因' },
  { key: 'D5', label: '纠正措施' },
  { key: 'D6', label: '实施验证' },
  { key: 'D7', label: '预防再发' },
  { key: 'D8', label: '总结表彰' }
]

// ---------- 设备与 TPM
export const EQUIPMENT_STATUSES = [
  { value: 'RUNNING', label: '运行', tone: 'ok' },
  { value: 'IDLE', label: '待机', tone: 'gray' },
  { value: 'MAINTENANCE', label: '保养中', tone: 'info' },
  { value: 'FAULT', label: '故障', tone: 'danger' },
  { value: 'SCRAPPED', label: '已报废', tone: 'gray' }
]

export const CRITICALITIES = [
  { value: 'A', label: 'A 类（关键）', tone: 'danger' },
  { value: 'B', label: 'B 类（重要）', tone: 'warn' },
  { value: 'C', label: 'C 类（一般）', tone: 'gray' }
]

export const MAINTENANCE_TYPES = [
  { value: 'DAILY', label: '日常点检' },
  { value: 'WEEKLY', label: '周保养' },
  { value: 'MONTHLY', label: '月度保养' }
]

export const MAINTENANCE_STATUSES = [
  { value: 'PENDING', label: '待执行', tone: 'info' },
  { value: 'OVERDUE', label: '已逾期', tone: 'danger' },
  { value: 'DONE', label: '已完成', tone: 'ok' }
]

export const REPAIR_STATUSES = [
  { value: 'OPEN', label: '待受理', tone: 'danger' },
  { value: 'PROCESSING', label: '维修中', tone: 'warn' },
  { value: 'WAITING_PARTS', label: '待备件', tone: 'info' },
  { value: 'DONE', label: '已完工', tone: 'ok' }
]

export const REPAIR_LEVELS = [
  { value: 'URGENT', label: '紧急', tone: 'danger' },
  { value: 'NORMAL', label: '一般', tone: 'warn' },
  { value: 'PLAN', label: '计划', tone: 'gray' }
]

export const DOWNTIME_REASONS = [
  { value: 'FAULT', label: '设备故障', tone: 'danger' },
  { value: 'SETUP', label: '换型调机', tone: 'warn' },
  { value: 'MATERIAL', label: '缺料待工', tone: 'info' },
  { value: 'MAINTENANCE', label: '计划保养', tone: 'gray' },
  { value: 'NO_ORDER', label: '无订单停机', tone: 'gray' }
]

// ---------- 成本核算
export const COST_ELEMENTS = [
  { value: 'MATERIAL', label: '材料成本', tone: 'info' },
  { value: 'LABOR', label: '人工成本', tone: 'gray' },
  { value: 'OVERHEAD', label: '制造费用', tone: 'warn' }
]

export const COST_STANDARD_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'RELEASED', label: '已发布', tone: 'ok' },
  { value: 'OBSOLETE', label: '已废止', tone: 'danger' }
]

export const COST_SOURCES = [
  { value: 'ROLLUP', label: 'BOM 卷积' },
  { value: 'MANUAL', label: '手工维护' }
]

export const COST_COLLECT_SOURCES = [
  { value: 'MATERIAL_ISSUE', label: '生产领料' },
  { value: 'LABOR_REPORT', label: '工时报工' },
  { value: 'OVERHEAD_ALLOC', label: '费用分配' },
  { value: 'MANUAL', label: '手工归集' }
]

export const COST_RUN_STATUSES = [
  { value: 'COMPLETED', label: '结算完成', tone: 'ok' },
  { value: 'FAILED', label: '结算失败', tone: 'danger' }
]

export const WIP_STATUSES = [
  { value: 'WIP', label: '在制', tone: 'warn' },
  { value: 'SETTLED', label: '已结转', tone: 'ok' }
]

export const COST_VARIANCE_TYPES = [
  { value: 'PRICE', label: '材料价差', tone: 'info' },
  { value: 'QUANTITY', label: '材料量差', tone: 'warn' },
  { value: 'RATE', label: '工资率差异', tone: 'gray' },
  { value: 'EFFICIENCY', label: '人工效率差异', tone: 'warn' },
  { value: 'SPENDING', label: '费用耗费差异', tone: 'info' },
  { value: 'VOLUME', label: '费用产量差异', tone: 'warn' }
]

// 制造域演示视角：mock 模式可切换，真实模式以工作台透传权限为准
export const PERSONAS = [
  {
    key: 'manager',
    label: '制造运营经理',
    description: '工艺、计划、执行、质量与设备全权限',
    permissions: Object.values(MOM_PERMISSIONS)
  },
  {
    key: 'engineer',
    label: '工艺工程师',
    description: 'BOM 与工艺全权限，其余业务域只读',
    permissions: [
      MOM_PERMISSIONS.BOM_READ,
      MOM_PERMISSIONS.BOM_WRITE,
      MOM_PERMISSIONS.BOM_RELEASE,
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.QUALITY_READ,
      MOM_PERMISSIONS.EQUIPMENT_READ
    ]
  },
  {
    key: 'planner',
    label: '生产计划员',
    description: '计划与排程全权限，执行 / 质量 / 设备只读',
    permissions: [
      MOM_PERMISSIONS.BOM_READ,
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.PLAN_WRITE,
      MOM_PERMISSIONS.PLAN_RUN,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.QUALITY_READ,
      MOM_PERMISSIONS.EQUIPMENT_READ
    ]
  },
  {
    key: 'shopfloor',
    label: '车间主管',
    description: '派工、报工与安灯处理，质量与设备只读',
    permissions: [
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.EXEC_WRITE,
      MOM_PERMISSIONS.QUALITY_READ,
      MOM_PERMISSIONS.EQUIPMENT_READ
    ]
  },
  {
    key: 'quality',
    label: '质量工程师',
    description: '检验判定与 NCR / 8D 全权限，其余只读',
    permissions: [
      MOM_PERMISSIONS.BOM_READ,
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.QUALITY_READ,
      MOM_PERMISSIONS.QUALITY_WRITE,
      MOM_PERMISSIONS.EQUIPMENT_READ
    ]
  },
  {
    key: 'equipment',
    label: '设备工程师',
    description: '点检保养、维修与备件全权限，其余只读',
    permissions: [
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.QUALITY_READ,
      MOM_PERMISSIONS.EQUIPMENT_READ,
      MOM_PERMISSIONS.EQUIPMENT_WRITE
    ]
  },
  {
    key: 'cost',
    label: '成本会计',
    description: '标准成本、BOM 卷积、成本归集与期间结算全权限，BOM 与执行数据只读',
    permissions: [
      MOM_PERMISSIONS.BOM_READ,
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.COST_READ,
      MOM_PERMISSIONS.COST_RUN
    ]
  },
  {
    key: 'viewer',
    label: '只读访客',
    description: '仅查看，所有维护与处理入口隐藏或禁用',
    permissions: [
      MOM_PERMISSIONS.BOM_READ,
      MOM_PERMISSIONS.PLAN_READ,
      MOM_PERMISSIONS.EXEC_READ,
      MOM_PERMISSIONS.QUALITY_READ,
      MOM_PERMISSIONS.EQUIPMENT_READ,
      MOM_PERMISSIONS.COST_READ
    ]
  },
  {
    key: 'denied',
    label: '无制造域权限',
    description: '无 mom:* 权限，微应用展示无权限说明',
    permissions: []
  }
]

export function metaOf(list, value) {
  return list.find(item => item.value === value) || { value, label: value || '—', tone: 'gray' }
}

export const WORK_CENTER_LABELS = {
  'WC-SMT-01': 'SMT 贴片一线',
  'WC-WAVE-01': '波峰焊线',
  'WC-ASM-02': '总装二线',
  'WC-TEST-01': '老化测试间',
  'WC-PACK-01': '包装线',
  'WC-CNC-01': '精密加工中心'
}

export const TEAMS = [
  { value: 'A-01', label: 'SMT 早班一组' },
  { value: 'A-02', label: '总装早班二组' },
  { value: 'B-01', label: '焊接中班一组' },
  { value: 'B-02', label: '总装中班二组' },
  { value: 'C-01', label: '测试夜班一组' },
  { value: 'C-02', label: '包装夜班二组' }
]

export const OPERATORS = ['王海', '李芸', '陈志强', '周敏', '赵鹏', '孙倩', '吴磊', '郑霞']

export const DEFECT_REASONS = [
  { value: 'SOLDER', label: '焊接不良' },
  { value: 'DIMENSION', label: '尺寸超差' },
  { value: 'APPEARANCE', label: '外观划伤' },
  { value: 'FUNCTION', label: '功能失效' },
  { value: 'MATERIAL', label: '来料不良' },
  { value: 'OTHER', label: '其他' }
]
