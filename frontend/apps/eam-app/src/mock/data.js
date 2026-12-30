// 固定资产演示数据：分类、地点、资产台账、折旧批次与盘点计划
// 数值按购置日期与年限动态计算，保证总览、明细与折旧预览口径一致
import { createFacilitySeed } from './facility'

export const CATEGORIES = [
  {
    id: 'cat_it',
    code: 'EAM-IT',
    name: '电子设备',
    method: 'STRAIGHT_LINE',
    usefulLifeMonths: 36,
    residualRate: 0.05,
    description: '服务器、终端、网络与会议设备'
  },
  {
    id: 'cat_office',
    code: 'EAM-OFF',
    name: '办公家具',
    method: 'STRAIGHT_LINE',
    usefulLifeMonths: 60,
    residualRate: 0.05,
    description: '工位、会议桌、座椅等办公家具'
  },
  {
    id: 'cat_vehicle',
    code: 'EAM-CAR',
    name: '运输工具',
    method: 'STRAIGHT_LINE',
    usefulLifeMonths: 48,
    residualRate: 0.05,
    description: '公务车辆、场内叉车与搬运设备'
  },
  {
    id: 'cat_machine',
    code: 'EAM-MFG',
    name: '生产设备',
    method: 'STRAIGHT_LINE',
    usefulLifeMonths: 120,
    residualRate: 0.05,
    description: '产线设备、测量仪器与制造装备'
  },
  {
    id: 'cat_building',
    code: 'EAM-BLD',
    name: '房屋建筑物',
    method: 'STRAIGHT_LINE',
    usefulLifeMonths: 240,
    residualRate: 0.03,
    description: '厂房、机房与配套设施'
  }
]

export const LOCATIONS = [
  { id: 'loc_sh_zj', code: 'LOC-SH-ZJ', name: '上海张江总部 · 3F 研发区', company: '上海总部', address: '上海市浦东新区张江路 88 号' },
  { id: 'loc_sh_hq', code: 'LOC-SH-HQ', name: '上海虹桥办公区 · 8F', company: '上海总部', address: '上海市闵行区申长路 618 号' },
  { id: 'loc_bj_zgc', code: 'LOC-BJ-ZGC', name: '北京分公司 · 中关村 12F', company: '北京分公司', address: '北京市海淀区中关村大街 32 号' },
  { id: 'loc_sz_ns', code: 'LOC-SZ-NS', name: '深圳分公司 · 南山 5F', company: '深圳分公司', address: '深圳市南山区科技南十二路 2 号' },
  { id: 'loc_gz_th', code: 'LOC-GZ-TH', name: '广州办事处 · 天河', company: '广州办事处', address: '广州市天河区珠江新城华夏路 8 号' },
  { id: 'loc_wh_factory', code: 'LOC-WH-FAC', name: '武汉制造基地 · A 厂房', company: '武汉制造基地', address: '武汉市东湖高新区高新大道 666 号' },
  { id: 'loc_sh_wh', code: 'LOC-SH-WH', name: '上海中心仓', company: '上海总部', address: '上海市浦东新区川沙路 1500 号' },
  { id: 'loc_vendor', code: 'LOC-VENDOR', name: '外部维修服务商', company: '外部', address: '服务商驻场或返厂维修' }
]

export const DEPARTMENTS = [
  { id: 'd_rd', name: '平台研发部' },
  { id: 'd_product', name: '产品设计部' },
  { id: 'd_fin', name: '财务部' },
  { id: 'd_hr', name: '人力资源部' },
  { id: 'd_sales', name: '华东销售部' },
  { id: 'd_mfg', name: '制造中心' },
  { id: 'd_admin', name: '行政管理部' },
  { id: 'd_cs', name: '客户成功部' }
]

const RAW_ASSETS = [
  {
    id: 'ast_0001',
    assetNo: 'FA-2023-0001',
    name: '研发图形工作站',
    categoryId: 'cat_it',
    departmentId: 'd_rd',
    locationId: 'loc_sh_zj',
    status: 'IN_USE',
    spec: 'Dell Precision 7960 / 64G / RTX A5000',
    brand: 'Dell',
    unit: '台',
    quantity: 1,
    originalValue: 168000,
    purchaseDate: '2023-02-20',
    startDate: '2023-03-15',
    supplier: '戴尔（中国）有限公司',
    keeperName: '陈涛',
    userName: '陈涛',
    userEmployeeNo: 'FL20210018',
    warrantyEnd: '2026-03-14'
  },
  {
    id: 'ast_0002',
    assetNo: 'FA-2023-0002',
    name: '会议室激光投影系统',
    categoryId: 'cat_it',
    departmentId: 'd_admin',
    locationId: 'loc_sh_hq',
    status: 'IN_USE',
    spec: 'Epson EB-PU1007B / 电动幕布 / 中控',
    brand: 'Epson',
    unit: '套',
    quantity: 1,
    originalValue: 86000,
    purchaseDate: '2023-05-10',
    startDate: '2023-06-01',
    supplier: '爱普生（中国）有限公司',
    keeperName: '周敏',
    userName: '行政管理部',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2026-05-31'
  },
  {
    id: 'ast_0003',
    assetNo: 'FA-2023-0003',
    name: '智能仓储 AGV 搬运机器人',
    categoryId: 'cat_machine',
    departmentId: 'd_mfg',
    locationId: 'loc_wh_factory',
    status: 'IN_USE',
    spec: 'AGV-T500 / 载重 500kg / 激光导航',
    brand: '海康机器人',
    unit: '台',
    quantity: 2,
    originalValue: 460000,
    purchaseDate: '2023-08-12',
    startDate: '2023-09-10',
    supplier: '杭州海康机器人股份有限公司',
    keeperName: '刘建国',
    userName: '制造中心 A 班组',
    userEmployeeNo: 'DEPT-MFG',
    warrantyEnd: '2026-09-09'
  },
  {
    id: 'ast_0004',
    assetNo: 'FA-2023-0004',
    name: '商务笔记本电脑批次（20 台）',
    categoryId: 'cat_it',
    departmentId: 'd_sales',
    locationId: 'loc_sh_hq',
    status: 'IN_USE',
    spec: 'ThinkPad X1 Carbon Gen 11 / i7 / 32G',
    brand: 'Lenovo',
    unit: '批',
    quantity: 20,
    originalValue: 260000,
    purchaseDate: '2023-01-05',
    startDate: '2023-01-20',
    supplier: '联想（北京）有限公司',
    keeperName: '李思',
    userName: '华东销售部',
    userEmployeeNo: 'DEPT-SALES',
    warrantyEnd: '2026-01-19'
  },
  {
    id: 'ast_0005',
    assetNo: 'FA-2024-0005',
    name: '升降办公工位组（40 套）',
    categoryId: 'cat_office',
    departmentId: 'd_admin',
    locationId: 'loc_sh_zj',
    status: 'IN_USE',
    spec: '1.4m 升降桌 + 人体工学椅',
    brand: 'Steelcase',
    unit: '套',
    quantity: 40,
    originalValue: 320000,
    purchaseDate: '2024-01-08',
    startDate: '2024-02-01',
    supplier: '上海办公家具有限公司',
    keeperName: '周敏',
    userName: '上海张江总部',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2029-01-31'
  },
  {
    id: 'ast_0006',
    assetNo: 'FA-2024-0006',
    name: '新能源商务车',
    categoryId: 'cat_vehicle',
    departmentId: 'd_admin',
    locationId: 'loc_sh_zj',
    status: 'IN_USE',
    spec: '比亚迪汉 EV 2024 款 / 沪 A·D8F26',
    brand: 'BYD',
    unit: '辆',
    quantity: 1,
    originalValue: 239800,
    purchaseDate: '2024-04-02',
    startDate: '2024-04-18',
    supplier: '上海比亚迪汽车销售有限公司',
    keeperName: '王师傅',
    userName: '行政管理部',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2028-04-17'
  },
  {
    id: 'ast_0007',
    assetNo: 'FA-2024-0007',
    name: '核心三层交换机',
    categoryId: 'cat_it',
    departmentId: 'd_rd',
    locationId: 'loc_sh_zj',
    status: 'REPAIRING',
    spec: 'Cisco Catalyst 9300-48P / 双电源',
    brand: 'Cisco',
    unit: '台',
    quantity: 2,
    originalValue: 128000,
    purchaseDate: '2024-04-22',
    startDate: '2024-05-09',
    supplier: '思科系统（中国）网络技术有限公司',
    keeperName: '陈涛',
    userName: '平台研发部',
    userEmployeeNo: 'DEPT-RD',
    warrantyEnd: '2027-05-08',
    repairVendor: '上海联讯网络服务有限公司',
    repairReason: '端口模块异常，返厂更换电源模块',
    repairDueDate: '2026-12-26'
  },
  {
    id: 'ast_0008',
    assetNo: 'FA-2024-0008',
    name: '工业级 3D 打印机',
    categoryId: 'cat_machine',
    departmentId: 'd_product',
    locationId: 'loc_sh_zj',
    status: 'IDLE',
    spec: 'Raise3D Pro3 Plus / 双喷头',
    brand: 'Raise3D',
    unit: '台',
    quantity: 1,
    originalValue: 186000,
    purchaseDate: '2024-06-18',
    startDate: '2024-07-01',
    supplier: '上海复志信息科技股份有限公司',
    keeperName: '林清',
    userName: '',
    userEmployeeNo: '',
    warrantyEnd: '2026-06-30'
  },
  {
    id: 'ast_0009',
    assetNo: 'FA-2024-0009',
    name: '视频会议终端',
    categoryId: 'cat_it',
    departmentId: 'd_cs',
    locationId: 'loc_sz_ns',
    status: 'IN_USE',
    spec: '华为 Box 610 + Camera 200 + Mic 500',
    brand: 'HUAWEI',
    unit: '套',
    quantity: 1,
    originalValue: 76000,
    purchaseDate: '2024-08-01',
    startDate: '2024-08-15',
    supplier: '华为技术有限公司',
    keeperName: '赵芊',
    userName: '客户成功部',
    userEmployeeNo: 'DEPT-CS',
    warrantyEnd: '2027-08-14'
  },
  {
    id: 'ast_0010',
    assetNo: 'FA-2024-0010',
    name: '精密三坐标测量仪',
    categoryId: 'cat_machine',
    departmentId: 'd_mfg',
    locationId: 'loc_wh_factory',
    status: 'IN_USE',
    spec: 'Hexagon Global S 07.10.07',
    brand: 'Hexagon',
    unit: '台',
    quantity: 1,
    originalValue: 528000,
    purchaseDate: '2024-11-06',
    startDate: '2024-11-20',
    supplier: '海克斯康测量技术（青岛）有限公司',
    keeperName: '刘建国',
    userName: '质量检验组',
    userEmployeeNo: 'DEPT-MFG',
    warrantyEnd: '2027-11-19'
  },
  {
    id: 'ast_0011',
    assetNo: 'FA-2025-0011',
    name: '设计用笔记本电脑',
    categoryId: 'cat_it',
    departmentId: 'd_product',
    locationId: 'loc_sh_zj',
    status: 'IN_USE',
    spec: 'MacBook Pro 16 / M4 Pro / 48G',
    brand: 'Apple',
    unit: '台',
    quantity: 1,
    originalValue: 28999,
    purchaseDate: '2024-12-20',
    startDate: '2025-01-06',
    supplier: '苹果电脑贸易（上海）有限公司',
    keeperName: '林清',
    userName: '林清',
    userEmployeeNo: 'FL20220036',
    warrantyEnd: '2028-01-05'
  },
  {
    id: 'ast_0012',
    assetNo: 'FA-2025-0012',
    name: '会议桌（北京办公区）',
    categoryId: 'cat_office',
    departmentId: 'd_admin',
    locationId: 'loc_bj_zgc',
    status: 'IN_USE',
    spec: '4.2m 岩板会议桌 + 16 把会议椅',
    brand: '震旦',
    unit: '套',
    quantity: 1,
    originalValue: 46000,
    purchaseDate: '2025-02-26',
    startDate: '2025-03-12',
    supplier: '震旦（中国）有限公司',
    keeperName: '孙楠',
    userName: '北京分公司',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2030-03-11'
  },
  {
    id: 'ast_0013',
    assetNo: 'FA-2025-0013',
    name: '研发测试服务器集群',
    categoryId: 'cat_it',
    departmentId: 'd_rd',
    locationId: 'loc_sh_zj',
    status: 'IN_USE',
    spec: '8 节点 / 2×AMD EPYC 9754 / 1.5T 内存',
    brand: 'Supermicro',
    unit: '套',
    quantity: 1,
    originalValue: 680000,
    purchaseDate: '2025-04-18',
    startDate: '2025-05-08',
    supplier: '超微电脑（上海）有限公司',
    keeperName: '陈涛',
    userName: '平台研发部',
    userEmployeeNo: 'DEPT-RD',
    warrantyEnd: '2028-05-07'
  },
  {
    id: 'ast_0014',
    assetNo: 'FA-2025-0014',
    name: '电动平衡重叉车',
    categoryId: 'cat_vehicle',
    departmentId: 'd_mfg',
    locationId: 'loc_wh_factory',
    status: 'IN_USE',
    spec: '林德 E16 / 载重 1.6t / 锂电池',
    brand: 'Linde',
    unit: '台',
    quantity: 1,
    originalValue: 158000,
    purchaseDate: '2025-06-10',
    startDate: '2025-06-25',
    supplier: '林德（中国）叉车有限公司',
    keeperName: '刘建国',
    userName: '制造中心仓储组',
    userEmployeeNo: 'DEPT-MFG',
    warrantyEnd: '2028-06-24'
  },
  {
    id: 'ast_0015',
    assetNo: 'FA-2025-0015',
    name: '展厅 LED 拼接屏',
    categoryId: 'cat_it',
    departmentId: 'd_cs',
    locationId: 'loc_sz_ns',
    status: 'BORROWED',
    spec: 'P1.86 小间距 / 5.4m×2.0m',
    brand: '利亚德',
    unit: '套',
    quantity: 1,
    originalValue: 320000,
    purchaseDate: '2025-08-05',
    startDate: '2025-08-19',
    supplier: '利亚德光电股份有限公司',
    keeperName: '赵芊',
    userName: '客户成功部',
    userEmployeeNo: 'DEPT-CS',
    warrantyEnd: '2028-08-18',
    borrowedBy: '广州办事处',
    borrowDate: '2026-11-28',
    borrowDueDate: '2026-12-31'
  },
  {
    id: 'ast_0016',
    assetNo: 'FA-2025-0016',
    name: '新员工笔记本批次（8 台）',
    categoryId: 'cat_it',
    departmentId: 'd_hr',
    locationId: 'loc_sh_zj',
    status: 'IDLE',
    spec: 'ThinkPad T14 Gen 5 / i7 / 16G',
    brand: 'Lenovo',
    unit: '批',
    quantity: 8,
    originalValue: 96000,
    purchaseDate: '2025-09-28',
    startDate: '2025-10-11',
    supplier: '联想（北京）有限公司',
    keeperName: '吴倩',
    userName: '',
    userEmployeeNo: '',
    warrantyEnd: '2028-10-10'
  },
  {
    id: 'ast_0017',
    assetNo: 'FA-2025-0017',
    name: '中央空调机组',
    categoryId: 'cat_building',
    departmentId: 'd_admin',
    locationId: 'loc_sh_hq',
    status: 'IN_USE',
    spec: '约克 YVAG 风冷螺杆机组 / 380RT',
    brand: 'York',
    unit: '套',
    quantity: 1,
    originalValue: 780000,
    purchaseDate: '2025-10-16',
    startDate: '2025-11-02',
    supplier: '约克（中国）商贸有限公司',
    keeperName: '周敏',
    userName: '上海虹桥办公区',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2030-11-01'
  },
  {
    id: 'ast_0018',
    assetNo: 'FA-2026-0018',
    name: '智能门禁与访客系统',
    categoryId: 'cat_it',
    departmentId: 'd_admin',
    locationId: 'loc_sh_zj',
    status: 'IN_USE',
    spec: '人脸识别闸机 6 通道 + 访客一体机',
    brand: '海康威视',
    unit: '套',
    quantity: 1,
    originalValue: 132000,
    purchaseDate: '2025-12-30',
    startDate: '2026-01-15',
    supplier: '杭州海康威视数字技术股份有限公司',
    keeperName: '周敏',
    userName: '上海张江总部',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2029-01-14'
  },
  {
    id: 'ast_0019',
    assetNo: 'FA-2019-0019',
    name: '复印打印一体机',
    categoryId: 'cat_it',
    departmentId: 'd_admin',
    locationId: 'loc_sh_wh',
    status: 'LOST',
    spec: 'Ricoh MP C3004 / 月印量超 6 万页',
    brand: 'Ricoh',
    unit: '台',
    quantity: 1,
    originalValue: 42000,
    purchaseDate: '2019-03-20',
    startDate: '2019-04-08',
    supplier: '理光（中国）投资有限公司',
    keeperName: '周敏',
    userName: '上海中心仓',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2022-04-07',
    scrapReason: '设备老化、维修成本超过净值，申请报废处置'
  },
  {
    id: 'ast_0020',
    assetNo: 'FA-2018-0020',
    name: '早期台式机批次（50 台）',
    categoryId: 'cat_it',
    departmentId: 'd_rd',
    locationId: 'loc_sh_wh',
    status: 'DISPOSED',
    spec: 'Dell OptiPlex 7050 / i5 / 8G',
    brand: 'Dell',
    unit: '批',
    quantity: 50,
    originalValue: 150000,
    purchaseDate: '2018-04-12',
    startDate: '2018-05-01',
    supplier: '戴尔（中国）有限公司',
    keeperName: '陈涛',
    userName: '',
    userEmployeeNo: '',
    warrantyEnd: '2021-04-30',
    scrapReason: '超过使用年限且无维修价值，已完成报废处置',
    scrapDate: '2026-09-30'
  },
  {
    id: 'ast_0021',
    assetNo: 'FA-2024-0021',
    name: '人体工学办公椅（50 把）',
    categoryId: 'cat_office',
    departmentId: 'd_admin',
    locationId: 'loc_bj_zgc',
    status: 'IN_USE',
    spec: 'Herman Miller Aeron / 中号',
    brand: 'Herman Miller',
    unit: '批',
    quantity: 50,
    originalValue: 68000,
    purchaseDate: '2024-02-18',
    startDate: '2024-03-05',
    supplier: '北京办公环境设计有限公司',
    keeperName: '孙楠',
    userName: '北京分公司',
    userEmployeeNo: 'DEPT-ADMIN',
    warrantyEnd: '2029-03-04'
  },
  {
    id: 'ast_0022',
    assetNo: 'FA-2025-0022',
    name: '会议室音响系统',
    categoryId: 'cat_it',
    departmentId: 'd_sales',
    locationId: 'loc_gz_th',
    status: 'IDLE',
    spec: 'Bose EdgeMax + 数字功放 + 无线麦',
    brand: 'Bose',
    unit: '套',
    quantity: 1,
    originalValue: 58000,
    purchaseDate: '2025-04-06',
    startDate: '2025-04-22',
    supplier: '博士视听系统（上海）有限公司',
    keeperName: '何静',
    userName: '',
    userEmployeeNo: '',
    warrantyEnd: '2028-04-21'
  }
]

const WARRANTY_ATTACHMENTS = {
  cat_it: ['采购合同.pdf', '增值税专用发票.pdf', '设备验收单.pdf'],
  cat_office: ['采购合同.pdf', '家具清单.xlsx'],
  cat_vehicle: ['购车合同.pdf', '机动车登记证.jpg', '保险单.pdf'],
  cat_machine: ['采购合同.pdf', '安装调试验收报告.pdf'],
  cat_building: ['工程合同.pdf', '竣工结算书.pdf']
}

function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

function parseDate(text) {
  const date = new Date(`${text}T00:00:00`)
  return Number.isNaN(date.getTime()) ? null : date
}

function monthsBetween(startDate, endDate) {
  const start = parseDate(startDate)
  if (!start || !endDate) {
    return 0
  }
  const months = (endDate.getFullYear() - start.getFullYear()) * 12 + (endDate.getMonth() - start.getMonth())
  return Math.max(0, endDate.getDate() >= start.getDate() ? months : months - 1)
}

function periodKey(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
}

function periodBefore(period, offset) {
  const [year, month] = period.split('-').map(Number)
  const date = new Date(year, month - 1 - offset, 1)
  return periodKey(date)
}

function dateText(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function buildAttachments(raw, categoryId) {
  const names = WARRANTY_ATTACHMENTS[categoryId] || ['采购凭证.pdf']
  return names.map((name, index) => ({
    id: `${raw.id}_att${index + 1}`,
    name,
    size: index === 0 ? '486 KB' : index === 1 ? '1.2 MB' : '218 KB',
    type: name.split('.').pop(),
    uploadedAt: `${raw.purchaseDate}T09:30:00`,
    placeholder: true
  }))
}

function buildTimeline(raw, extra = []) {
  const items = [
    {
      id: `${raw.id}_tl_purchase`,
      at: `${raw.purchaseDate}T10:00:00`,
      type: 'PURCHASE',
      title: '资产购置入账',
      operator: '系统自动',
      detail: `采购金额 ${raw.originalValue} 元，供应商 ${raw.supplier}`
    },
    {
      id: `${raw.id}_tl_start`,
      at: `${raw.startDate}T09:00:00`,
      type: 'START',
      title: '开始使用并计提折旧',
      operator: '资产管理员',
      detail: `启用日期 ${raw.startDate}，折旧年限 ${raw.usefulLifeMonths} 个月`
    }
  ]
  if (raw.status === 'BORROWED') {
    items.push({
      id: `${raw.id}_tl_borrow`,
      at: `${raw.borrowDate}T14:20:00`,
      type: 'BORROW',
      title: `借出至${raw.borrowedBy}`,
      operator: '资产管理员',
      detail: `预计归还日期 ${raw.borrowDueDate}`
    })
  }
  if (raw.status === 'REPAIRING') {
    items.push({
      id: `${raw.id}_tl_repair`,
      at: '2026-12-08T11:00:00',
      type: 'REPAIR',
      title: '送修登记',
      operator: '资产管理员',
      detail: `${raw.repairVendor}：${raw.repairReason}`
    })
  }
  if (raw.status === 'LOST') {
    items.push({
      id: `${raw.id}_tl_scrap`,
      at: '2026-12-10T16:00:00',
      type: 'SCRAP',
      title: '提交报废申请',
      operator: '资产管理员',
      detail: raw.scrapReason
    })
  }
  if (raw.status === 'DISPOSED') {
    items.push({
      id: `${raw.id}_tl_scrapped`,
      at: `${raw.scrapDate}T15:00:00`,
      type: 'SCRAP',
      title: '报废处置完成',
      operator: '资产管理员',
      detail: raw.scrapReason
    })
  }
  return [...items, ...extra].sort((a, b) => String(b.at).localeCompare(String(a.at)))
}

function buildDepreciation(raw, { monthly, accumulated, netValue, usedMonths, residualRate, currentPeriod }) {
  const rows = []
  for (let index = 0; index < 6; index += 1) {
    const period = periodBefore(currentPeriod, 5 - index)
    const before = Math.max(0, usedMonths - (5 - index))
    const rowAccumulated = Math.min(round2(monthly * before), round2(raw.originalValue * (1 - residualRate)))
    rows.push({
      period,
      amount: monthly,
      accumulated: index === 5 ? accumulated : rowAccumulated,
      netValue: index === 5 ? netValue : round2(raw.originalValue - rowAccumulated),
      status: period < currentPeriod ? 'POSTED' : 'PENDING'
    })
  }
  return rows
}

export function buildAssetRecord(raw, { categories, locations, departments, currentPeriod, now = new Date() }) {
  const category = categories.find(item => item.id === raw.categoryId)
  const location = locations.find(item => item.id === raw.locationId)
  const department = departments.find(item => item.id === raw.departmentId)
  const usefulLifeMonths = category?.usefulLifeMonths || 60
  const residualRate = category?.residualRate ?? 0.05
  const depreciable = round2(raw.originalValue * (1 - residualRate))
  const monthly = round2(depreciable / usefulLifeMonths)
  const usedMonths = Math.min(usefulLifeMonths, monthsBetween(raw.startDate, now))
  let accumulated = Math.min(round2(monthly * usedMonths), depreciable)
  let netValue = round2(raw.originalValue - accumulated)
  if (raw.status === 'DISPOSED') {
    accumulated = depreciable
    netValue = 0
  }
  return {
    ...raw,
    categoryName: category?.name || '',
    departmentName: department?.name || '',
    locationName: location?.name || '',
    company: location?.company || '',
    method: category?.method || 'STRAIGHT_LINE',
    usefulLifeMonths,
    residualRate,
    residualValue: round2(raw.originalValue * residualRate),
    monthlyDepreciation: monthly,
    usedMonths,
    remainingMonths: Math.max(0, usefulLifeMonths - usedMonths),
    accumulatedDepreciation: accumulated,
    netValue,
    timeline: raw.timeline || buildTimeline({ ...raw, usefulLifeMonths }),
    attachments: raw.attachments || buildAttachments(raw, raw.categoryId),
    depreciationSchedule: buildDepreciation(raw, {
      monthly,
      accumulated,
      netValue,
      usedMonths,
      residualRate,
      currentPeriod
    })
  }
}

export function createSeed(now = new Date()) {
  const currentPeriod = periodKey(now)
  const categories = CATEGORIES.map(item => ({ ...item }))
  const locations = LOCATIONS.map(item => ({ ...item }))
  const departments = DEPARTMENTS.map(item => ({ ...item }))

  const assets = RAW_ASSETS.map(raw =>
    buildAssetRecord(raw, { categories, locations, departments, currentPeriod, now })
  )

  const postedPeriods = [periodBefore(currentPeriod, 2), periodBefore(currentPeriod, 1)]
  const depreciationRuns = postedPeriods.map((period, index) => {
    const items = assets.filter(asset => !['DISPOSED'].includes(asset.status))
    const total = round2(items.reduce((sum, asset) => sum + asset.monthlyDepreciation, 0))
    return {
      id: `dep_run_${period.replace('-', '')}`,
      period,
      runAt: `${period}-28T20:30:00`,
      operator: index === 0 ? '财务共享中心 · 王会计' : '财务共享中心 · 王会计',
      assetCount: items.length,
      amount: total,
      status: 'POSTED',
      items: items.slice(0, 6).map(asset => ({
        assetId: asset.id,
        assetNo: asset.assetNo,
        name: asset.name,
        categoryName: asset.categoryName,
        monthlyDepreciation: asset.monthlyDepreciation,
        accumulatedDepreciation: asset.accumulatedDepreciation,
        netValue: asset.netValue
      }))
    }
  })

  const taskSource = assets.filter(asset => asset.status !== 'DISPOSED').slice(0, 10)
  const inventoryPlans = [
    {
      id: 'inv_202612',
      code: 'INV-2026-012',
      name: '2026 年末固定资产全面盘点',
      scope: '全公司',
      categoryId: '',
      locationId: '',
      departmentId: '',
      owner: '周敏',
      plannedDate: '2026-12-20',
      status: 'IN_PROGRESS',
      remark: '覆盖上海、北京、深圳、武汉四地资产，重点核对高价值设备',
      tasks: taskSource.map((asset, index) => {
        // 第 3 项演示「账实地点不一致」，契约里仍记为 FOUND，只是实盘地点与台账不同
        const results = ['FOUND', 'FOUND', 'FOUND', 'FOUND', 'SURPLUS', 'MISSING', 'FOUND', 'PENDING', 'PENDING', 'PENDING']
        const result = results[index] || 'PENDING'
        const moved = index === 2
        return {
          id: `inv_202612_t${index + 1}`,
          assetId: asset.id,
          assetNo: asset.assetNo,
          name: asset.name,
          categoryName: asset.categoryName,
          departmentName: asset.departmentName,
          expectedLocationId: asset.locationId,
          expectedLocationName: asset.locationName,
          actualLocationId: moved ? 'loc_sh_wh' : asset.locationId,
          actualLocationName: moved ? '上海中心仓' : asset.locationName,
          result,
          handled: result === 'FOUND',
          remark: moved ? '实物在上海中心仓，台账未及时更新' : '',
          checkedBy: result === 'PENDING' ? '' : '盘点小组 · 吴倩',
          checkedAt: result === 'PENDING' ? '' : '2026-12-16T15:20:00'
        }
      })
    },
    {
      id: 'inv_202606',
      code: 'INV-2026-006',
      name: '2026 年中资产抽盘',
      scope: '上海张江总部',
      categoryId: 'cat_it',
      locationId: 'loc_sh_zj',
      departmentId: '',
      owner: '陈涛',
      plannedDate: '2026-06-25',
      status: 'COMPLETED',
      remark: 'IT 设备抽盘，差异已在 6 月完成账务调整',
      tasks: assets.filter(asset => asset.locationId === 'loc_sh_zj' && asset.categoryId === 'cat_it').map((asset, index) => ({
        id: `inv_202606_t${index + 1}`,
        assetId: asset.id,
        assetNo: asset.assetNo,
        name: asset.name,
        categoryName: asset.categoryName,
        departmentName: asset.departmentName,
        expectedLocationId: asset.locationId,
        expectedLocationName: asset.locationName,
        actualLocationId: asset.locationId,
        actualLocationName: asset.locationName,
        result: index === 0 ? 'SURPLUS' : 'FOUND',
        handled: true,
        remark: index === 0 ? '账外设备已补录' : '',
        checkedBy: '盘点小组 · 陈涛',
        checkedAt: '2026-06-25T17:10:00'
      }))
    },
    {
      id: 'inv_202701',
      code: 'INV-2027-001',
      name: '2027 年 Q1 生产设备专项盘点',
      scope: '武汉制造基地',
      categoryId: 'cat_machine',
      locationId: 'loc_wh_factory',
      departmentId: 'd_mfg',
      owner: '刘建国',
      plannedDate: '2027-01-15',
      status: 'DRAFT',
      remark: '待盘点计划审批后下发任务',
      tasks: []
    }
  ]

  return {
    currentPeriod,
    categories,
    locations,
    departments,
    assets,
    depreciationRuns,
    inventoryPlans,
    // 设施与空间：楼宇工位、会议室、门禁、访客、能耗与物业工单
    facility: createFacilitySeed(now),
    meta: {
      statuses: [
        { value: 'IDLE', label: '在库' },
        { value: 'IN_USE', label: '在用' },
        { value: 'BORROWED', label: '借出' },
        { value: 'REPAIRING', label: '维修中' },
        { value: 'LOST', label: '盘亏待处置' },
        { value: 'DISPOSED', label: '已处置' }
      ],
      methods: [
        { value: 'STRAIGHT_LINE', label: '直线法' },
        { value: 'DOUBLE_DECLINING', label: '双倍余额递减法' }
      ]
    }
  }
}
