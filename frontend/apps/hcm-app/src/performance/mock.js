// 绩效与目标演示数据与本地传输层：与 /api/hcm/performance/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + backend.js 适配

import {
  CYCLE_TYPES,
  GRADE_MAP,
  RESULT_GRADES,
  REVIEW_TYPES
} from './constants'

const PREFIX = '/api/hcm/performance'

const CURRENT_EMPLOYEE = {
  id: 'emp_1001',
  name: '张三',
  employeeNo: 'FL2021001',
  departmentId: 'd_rd_platform',
  departmentName: '平台研发部',
  positionName: '高级前端工程师',
  managerName: '王敏'
}

function pad2(value) {
  return String(value).padStart(2, '0')
}

function dateKey(date = new Date()) {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

function dateTimeText(date = new Date()) {
  return `${dateKey(date)} ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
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

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

function round1(value) {
  return Math.round(Number(value || 0) * 10) / 10
}

function createSeed() {
  const cycles = [
    {
      id: 'cyc_2026h2',
      code: 'PC-2026-H2',
      name: '2026 下半年绩效周期',
      type: 'HALF_YEAR',
      periodStart: '2026-07-01',
      periodEnd: '2026-12-31',
      status: 'CALIBRATION',
      owner: '周琳',
      participants: 24,
      departmentCount: 8,
      createdAt: '2026-06-20',
      closeAt: '2027-01-20',
      description: '覆盖全员半年绩效，目标制定与过程跟踪已完成，当前处于校准与结果确认阶段。',
      phases: [
        { key: 'GOAL_SETTING', label: '目标制定', start: '2026-06-20', end: '2026-07-10', status: 'DONE' },
        { key: 'IN_PROGRESS', label: '执行与跟踪', start: '2026-07-11', end: '2026-11-30', status: 'DONE' },
        { key: 'SELF_REVIEW', label: '员工自评', start: '2026-12-01', end: '2026-12-10', status: 'DONE' },
        { key: 'MANAGER_REVIEW', label: '上级评价', start: '2026-12-11', end: '2026-12-18', status: 'DONE' },
        { key: 'CALIBRATION', label: '校准与结果', start: '2026-12-19', end: '2027-01-10', status: 'ACTIVE' },
        { key: 'CLOSED', label: '结果发布', start: '2027-01-11', end: '2027-01-20', status: 'PENDING' }
      ]
    },
    {
      id: 'cyc_2026q4',
      code: 'PC-2026-Q4',
      name: '2026 Q4 季度目标',
      type: 'QUARTER',
      periodStart: '2026-10-01',
      periodEnd: '2026-12-31',
      status: 'IN_PROGRESS',
      owner: '周琳',
      participants: 24,
      departmentCount: 8,
      createdAt: '2026-09-25',
      closeAt: '2027-01-15',
      description: '季度 OKR 跟踪，重点观察目标进度与信心指数，季度末与半年绩效合并校准。',
      phases: [
        { key: 'GOAL_SETTING', label: '目标制定', start: '2026-09-25', end: '2026-10-08', status: 'DONE' },
        { key: 'IN_PROGRESS', label: '执行与跟踪', start: '2026-10-09', end: '2026-12-25', status: 'ACTIVE' },
        { key: 'SELF_REVIEW', label: '员工自评', start: '2026-12-26', end: '2027-01-03', status: 'PENDING' },
        { key: 'MANAGER_REVIEW', label: '上级评价', start: '2027-01-04', end: '2027-01-10', status: 'PENDING' },
        { key: 'CALIBRATION', label: '校准与结果', start: '2027-01-11', end: '2027-01-14', status: 'PENDING' },
        { key: 'CLOSED', label: '结果发布', start: '2027-01-15', end: '2027-01-15', status: 'PENDING' }
      ]
    },
    {
      id: 'cyc_2026h1',
      code: 'PC-2026-H1',
      name: '2026 上半年绩效周期',
      type: 'HALF_YEAR',
      periodStart: '2026-01-01',
      periodEnd: '2026-06-30',
      status: 'CLOSED',
      owner: '周琳',
      participants: 22,
      departmentCount: 7,
      createdAt: '2025-12-18',
      closeAt: '2026-07-15',
      description: '已完成结果发布，绩效结果已同步薪酬与人才盘点。',
      phases: [
        { key: 'GOAL_SETTING', label: '目标制定', start: '2025-12-18', end: '2026-01-10', status: 'DONE' },
        { key: 'IN_PROGRESS', label: '执行与跟踪', start: '2026-01-11', end: '2026-05-31', status: 'DONE' },
        { key: 'SELF_REVIEW', label: '员工自评', start: '2026-06-01', end: '2026-06-10', status: 'DONE' },
        { key: 'MANAGER_REVIEW', label: '上级评价', start: '2026-06-11', end: '2026-06-20', status: 'DONE' },
        { key: 'CALIBRATION', label: '校准与结果', start: '2026-06-21', end: '2026-07-05', status: 'DONE' },
        { key: 'CLOSED', label: '结果发布', start: '2026-07-06', end: '2026-07-15', status: 'DONE' }
      ]
    },
    {
      id: 'cyc_2027q1',
      code: 'PC-2027-Q1',
      name: '2027 Q1 季度目标',
      type: 'QUARTER',
      periodStart: '2027-01-01',
      periodEnd: '2027-03-31',
      status: 'GOAL_SETTING',
      owner: '周琳',
      participants: 24,
      departmentCount: 8,
      createdAt: '2026-12-12',
      closeAt: '2027-04-15',
      description: '新季度目标制定中，待各业务域负责人完成目标对齐。',
      phases: [
        { key: 'GOAL_SETTING', label: '目标制定', start: '2026-12-12', end: '2027-01-08', status: 'ACTIVE' },
        { key: 'IN_PROGRESS', label: '执行与跟踪', start: '2027-01-09', end: '2027-03-20', status: 'PENDING' },
        { key: 'SELF_REVIEW', label: '员工自评', start: '2027-03-21', end: '2027-03-27', status: 'PENDING' },
        { key: 'MANAGER_REVIEW', label: '上级评价', start: '2027-03-28', end: '2027-04-05', status: 'PENDING' },
        { key: 'CALIBRATION', label: '校准与结果', start: '2027-04-06', end: '2027-04-12', status: 'PENDING' },
        { key: 'CLOSED', label: '结果发布', start: '2027-04-13', end: '2027-04-15', status: 'PENDING' }
      ]
    }
  ]

  const goals = [
    {
      id: 'goal_5001',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1001',
      ownerName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      scope: 'INDIVIDUAL',
      type: 'OKR',
      objective: '提升统一工作台首屏性能与稳定性',
      weight: 35,
      progress: 72,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-16',
      keyResults: [
        { id: 'kr_1', title: '首屏 LCP 降至 1.8s 以内', target: 1.8, current: 2.0, unit: 's', weight: 40, progress: 70 },
        { id: 'kr_2', title: '工作台模块加载失败率低于 0.5%', target: 0.5, current: 0.6, unit: '%', weight: 30, progress: 80 },
        { id: 'kr_3', title: '完成微前端装载异常自动降级', target: 100, current: 80, unit: '%', weight: 30, progress: 80 }
      ]
    },
    {
      id: 'goal_5002',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1001',
      ownerName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      scope: 'INDIVIDUAL',
      type: 'OKR',
      objective: '交付高质量人力微应用，支撑招聘与绩效场景上线',
      weight: 30,
      progress: 85,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-15',
      keyResults: [
        { id: 'kr_4', title: '招聘与人才核心流程可用率 100%', target: 100, current: 95, unit: '%', weight: 50, progress: 95 },
        { id: 'kr_5', title: '关键页面组件测试覆盖率达到 80%', target: 80, current: 70, unit: '%', weight: 30, progress: 85 },
        { id: 'kr_6', title: '移动端适配验收通过', target: 100, current: 70, unit: '%', weight: 20, progress: 70 }
      ]
    },
    {
      id: 'goal_5003',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1001',
      ownerName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      scope: 'INDIVIDUAL',
      type: 'KPI',
      objective: '前端工程化与组件复用率提升',
      weight: 20,
      progress: 64,
      confidence: 'AT_RISK',
      status: 'ACTIVE',
      updatedAt: '2026-12-12',
      keyResults: [
        { id: 'kr_7', title: '业务组件复用率达到 60%', target: 60, current: 52, unit: '%', weight: 60, progress: 60 },
        { id: 'kr_8', title: '构建耗时降至 90s 以内', target: 90, current: 105, unit: 's', weight: 40, progress: 70 }
      ]
    },
    {
      id: 'goal_5004',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1001',
      ownerName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      scope: 'INDIVIDUAL',
      type: 'MBO',
      objective: '团队技术分享与前端人才培养',
      weight: 15,
      progress: 90,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-10',
      keyResults: [
        { id: 'kr_9', title: '组织 6 场前端技术分享', target: 6, current: 6, unit: '场', weight: 60, progress: 100 },
        { id: 'kr_10', title: '完成 2 名新同学导师辅导', target: 2, current: 2, unit: '人', weight: 40, progress: 100 }
      ]
    },
    {
      id: 'goal_5011',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1002',
      ownerName: '王敏',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      scope: 'TEAM',
      type: 'OKR',
      objective: '平台研发部交付效能与质量双提升',
      weight: 40,
      progress: 68,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-14',
      keyResults: [
        { id: 'kr_11', title: '版本准时交付率 95%', target: 95, current: 88, unit: '%', weight: 50, progress: 75 },
        { id: 'kr_12', title: '线上 P1 故障数 ≤ 1', target: 1, current: 1, unit: '起', weight: 50, progress: 100 }
      ]
    },
    {
      id: 'goal_5012',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1002',
      ownerName: '王敏',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      scope: 'TEAM',
      type: 'MBO',
      objective: '核心人才保留与梯队建设',
      weight: 30,
      progress: 55,
      confidence: 'AT_RISK',
      status: 'ACTIVE',
      updatedAt: '2026-12-08',
      keyResults: [
        { id: 'kr_13', title: '核心人才保留率 95%', target: 95, current: 91, unit: '%', weight: 60, progress: 60 },
        { id: 'kr_14', title: '完成 3 名后备干部 IDP', target: 3, current: 1, unit: '人', weight: 40, progress: 40 }
      ]
    },
    {
      id: 'goal_5021',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1015',
      ownerName: '陈晨',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '前端工程师',
      scope: 'INDIVIDUAL',
      type: 'OKR',
      objective: '工作台组件库覆盖率提升',
      weight: 40,
      progress: 76,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-13',
      keyResults: [
        { id: 'kr_15', title: '组件覆盖率达到 70%', target: 70, current: 62, unit: '%', weight: 70, progress: 80 },
        { id: 'kr_16', title: '组件文档完整率 100%', target: 100, current: 80, unit: '%', weight: 30, progress: 75 }
      ]
    },
    {
      id: 'goal_5022',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1016',
      ownerName: '林悦',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '后端工程师',
      scope: 'INDIVIDUAL',
      type: 'KPI',
      objective: '网关接口性能优化',
      weight: 50,
      progress: 82,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-11',
      keyResults: [
        { id: 'kr_17', title: 'P95 响应时间降至 120ms', target: 120, current: 132, unit: 'ms', weight: 60, progress: 80 },
        { id: 'kr_18', title: '慢查询数量下降 50%', target: 50, current: 42, unit: '%', weight: 40, progress: 85 }
      ]
    },
    {
      id: 'goal_5031',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1004',
      ownerName: '刘洋',
      departmentId: 'd_rd_qa',
      departmentName: '质量保障部',
      positionName: '测试工程师',
      scope: 'INDIVIDUAL',
      type: 'KPI',
      objective: '测试自动化覆盖率提升',
      weight: 60,
      progress: 58,
      confidence: 'AT_RISK',
      status: 'ACTIVE',
      updatedAt: '2026-12-09',
      keyResults: [
        { id: 'kr_19', title: '核心链路自动化覆盖 75%', target: 75, current: 60, unit: '%', weight: 60, progress: 55 },
        { id: 'kr_20', title: '回归测试耗时下降 30%', target: 30, current: 18, unit: '%', weight: 40, progress: 60 }
      ]
    },
    {
      id: 'goal_5032',
      cycleId: 'cyc_2026h2',
      ownerId: 'emp_1005',
      ownerName: '赵敏',
      departmentId: 'd_rd_product',
      departmentName: '产品设计部',
      positionName: '产品设计部负责人',
      scope: 'TEAM',
      type: 'OKR',
      objective: '协同办公产品关键需求交付',
      weight: 50,
      progress: 88,
      confidence: 'ON_TRACK',
      status: 'ACTIVE',
      updatedAt: '2026-12-15',
      keyResults: [
        { id: 'kr_21', title: '协同 2.0 需求按期上线', target: 100, current: 90, unit: '%', weight: 60, progress: 90 },
        { id: 'kr_22', title: '用户满意度达到 4.5 分', target: 4.5, current: 4.3, unit: '分', weight: 40, progress: 85 }
      ]
    },
    {
      id: 'goal_5041',
      cycleId: 'cyc_2026h1',
      ownerId: 'emp_1001',
      ownerName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      scope: 'INDIVIDUAL',
      type: 'OKR',
      objective: '完成统一工作台 P0 骨架搭建',
      weight: 50,
      progress: 100,
      confidence: 'ON_TRACK',
      status: 'DONE',
      updatedAt: '2026-06-28',
      keyResults: [
        { id: 'kr_23', title: '工作台与 5 个微应用可启动', target: 5, current: 5, unit: '个', weight: 100, progress: 100 }
      ]
    },
    {
      id: 'goal_5042',
      cycleId: 'cyc_2026h1',
      ownerId: 'emp_1002',
      ownerName: '王敏',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      scope: 'TEAM',
      type: 'MBO',
      objective: '平台研发部研发规范落地',
      weight: 40,
      progress: 100,
      confidence: 'ON_TRACK',
      status: 'DONE',
      updatedAt: '2026-06-25',
      keyResults: [
        { id: 'kr_24', title: '代码评审覆盖率 100%', target: 100, current: 100, unit: '%', weight: 100, progress: 100 }
      ]
    }
  ]

  const reviews = [
    {
      id: 'rev_6001',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      type: 'SELF',
      reviewerId: 'emp_1001',
      reviewerName: '张三',
      status: 'SUBMITTED',
      dueDate: '2026-12-10',
      scores: { performance: 4.5, capability: 4.4, values: 4.6 },
      overall: 'A',
      highlights: '完成工作台 P0 收口与人力微应用扩展，首屏性能优化按期推进，组件复用率稳步提升。',
      improvements: '跨团队沟通与项目节奏把控仍需加强，季度目标中构建耗时未达标。',
      comment: '希望下半年在架构视野上有更大突破。',
      submittedAt: '2026-12-09 19:20'
    },
    {
      id: 'rev_6002',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      type: 'MANAGER',
      reviewerId: 'emp_1002',
      reviewerName: '王敏',
      status: 'PENDING',
      dueDate: '2026-12-18',
      scores: { performance: 0, capability: 0, values: 0 },
      overall: '',
      highlights: '',
      improvements: '',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6003',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      type: 'PEER',
      reviewerId: 'emp_1015',
      reviewerName: '陈晨',
      status: 'SUBMITTED',
      dueDate: '2026-12-16',
      scores: { performance: 4.3, capability: 4.2, values: 4.5 },
      overall: 'A',
      highlights: '在组件库共建中主动承担评审，帮助团队解决多个微前端装载问题。',
      improvements: '需求评审阶段可以更早介入，减少返工。',
      comment: '合作顺畅，技术判断可靠。',
      submittedAt: '2026-12-14 15:40'
    },
    {
      id: 'rev_6004',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      type: 'SELF',
      reviewerId: 'emp_1002',
      reviewerName: '王敏',
      status: 'SUBMITTED',
      dueDate: '2026-12-10',
      scores: { performance: 4.6, capability: 4.5, values: 4.7 },
      overall: 'S',
      highlights: '带领团队完成 P0 交付与两次大版本发布，核心人才保留稳定。',
      improvements: '后备干部培养进度偏慢。',
      comment: '继续加强梯队建设。',
      submittedAt: '2026-12-08 18:10'
    },
    {
      id: 'rev_6005',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      type: 'MANAGER',
      reviewerId: 'emp_1003',
      reviewerName: '陈立',
      status: 'PENDING',
      dueDate: '2026-12-18',
      scores: { performance: 0, capability: 0, values: 0 },
      overall: '',
      highlights: '',
      improvements: '',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6006',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      type: 'PEER',
      reviewerId: 'emp_1001',
      reviewerName: '张三',
      status: 'PENDING',
      dueDate: '2026-12-18',
      scores: { performance: 0, capability: 0, values: 0 },
      overall: '',
      highlights: '',
      improvements: '',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6007',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentName: '质量保障部',
      positionName: '测试工程师',
      type: 'SELF',
      reviewerId: 'emp_1004',
      reviewerName: '刘洋',
      status: 'DRAFT',
      dueDate: '2026-12-10',
      scores: { performance: 3.6, capability: 3.8, values: 4.0 },
      overall: 'B',
      highlights: '完成核心链路自动化用例补充。',
      improvements: '测试效率工具建设仍需推进。',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6008',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentName: '质量保障部',
      positionName: '测试工程师',
      type: 'MANAGER',
      reviewerId: 'emp_1002',
      reviewerName: '王敏',
      status: 'PENDING',
      dueDate: '2026-12-18',
      scores: { performance: 0, capability: 0, values: 0 },
      overall: '',
      highlights: '',
      improvements: '',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6009',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1015',
      employeeName: '陈晨',
      departmentName: '平台研发部',
      positionName: '前端工程师',
      type: 'SELF',
      reviewerId: 'emp_1015',
      reviewerName: '陈晨',
      status: 'SUBMITTED',
      dueDate: '2026-12-10',
      scores: { performance: 4.1, capability: 4.0, values: 4.2 },
      overall: 'B+',
      highlights: '组件库覆盖率提升明显，文档建设投入充分。',
      improvements: '复杂问题的独立拆解能力需要加强。',
      comment: '',
      submittedAt: '2026-12-10 10:05'
    },
    {
      id: 'rev_6010',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1015',
      employeeName: '陈晨',
      departmentName: '平台研发部',
      positionName: '前端工程师',
      type: 'MANAGER',
      reviewerId: 'emp_1002',
      reviewerName: '王敏',
      status: 'PENDING',
      dueDate: '2026-12-18',
      scores: { performance: 0, capability: 0, values: 0 },
      overall: '',
      highlights: '',
      improvements: '',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6011',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1016',
      employeeName: '林悦',
      departmentName: '平台研发部',
      positionName: '后端工程师',
      type: 'SELF',
      reviewerId: 'emp_1016',
      reviewerName: '林悦',
      status: 'SUBMITTED',
      dueDate: '2026-12-10',
      scores: { performance: 4.3, capability: 4.2, values: 4.3 },
      overall: 'A',
      highlights: '网关性能优化达成阶段目标，慢查询治理成效明显。',
      improvements: '跨团队接口对齐效率可提升。',
      comment: '',
      submittedAt: '2026-12-09 16:30'
    },
    {
      id: 'rev_6012',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1016',
      employeeName: '林悦',
      departmentName: '平台研发部',
      positionName: '后端工程师',
      type: 'MANAGER',
      reviewerId: 'emp_1002',
      reviewerName: '王敏',
      status: 'PENDING',
      dueDate: '2026-12-18',
      scores: { performance: 0, capability: 0, values: 0 },
      overall: '',
      highlights: '',
      improvements: '',
      comment: '',
      submittedAt: ''
    },
    {
      id: 'rev_6013',
      cycleId: 'cyc_2026h1',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      type: 'SELF',
      reviewerId: 'emp_1001',
      reviewerName: '张三',
      status: 'SUBMITTED',
      dueDate: '2026-06-10',
      scores: { performance: 4.2, capability: 4.1, values: 4.4 },
      overall: 'A',
      highlights: '完成工作台 P0 骨架与 5 个微应用接入。',
      improvements: '性能优化系统性不足。',
      comment: '',
      submittedAt: '2026-06-09 17:00'
    }
  ]

  const results = [
    {
      id: 'res_7001',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      selfScore: 4.5,
      managerScore: 4.3,
      peerScore: 4.2,
      finalScore: 4.35,
      grade: 'A',
      calibratedGrade: 'A',
      status: 'CALIBRATED',
      remark: '目标达成稳定，性能优化仍有提升空间。',
      updatedAt: '2026-12-17 10:20'
    },
    {
      id: 'res_7002',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      selfScore: 4.6,
      managerScore: 4.5,
      peerScore: 4.4,
      finalScore: 4.52,
      grade: 'S',
      calibratedGrade: '',
      status: 'PENDING',
      remark: '部门整体交付稳定，建议校准为 S。',
      updatedAt: '2026-12-17 09:40'
    },
    {
      id: 'res_7003',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentId: 'd_rd_qa',
      departmentName: '质量保障部',
      positionName: '测试工程师',
      selfScore: 3.6,
      managerScore: 3.8,
      peerScore: 3.7,
      finalScore: 3.71,
      grade: 'B',
      calibratedGrade: 'B',
      status: 'CALIBRATED',
      remark: '自动化建设需加速。',
      updatedAt: '2026-12-16 17:10'
    },
    {
      id: 'res_7004',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1015',
      employeeName: '陈晨',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '前端工程师',
      selfScore: 4.1,
      managerScore: 4.0,
      peerScore: 4.0,
      finalScore: 4.03,
      grade: 'B+',
      calibratedGrade: '',
      status: 'PENDING',
      remark: '',
      updatedAt: '2026-12-16 15:30'
    },
    {
      id: 'res_7005',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1016',
      employeeName: '林悦',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '后端工程师',
      selfScore: 4.3,
      managerScore: 4.1,
      peerScore: 4.2,
      finalScore: 4.2,
      grade: 'A',
      calibratedGrade: '',
      status: 'PENDING',
      remark: '',
      updatedAt: '2026-12-16 14:20'
    },
    {
      id: 'res_7006',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1025',
      employeeName: '邓超',
      departmentId: 'd_rd_qa',
      departmentName: '质量保障部',
      positionName: '测试开发工程师',
      selfScore: 3.4,
      managerScore: 3.5,
      peerScore: 3.4,
      finalScore: 3.45,
      grade: 'B',
      calibratedGrade: 'C',
      status: 'CALIBRATED',
      remark: '交付质量波动较大，校准下调为 C。',
      updatedAt: '2026-12-16 11:00'
    },
    {
      id: 'res_7007',
      cycleId: 'cyc_2026h2',
      employeeId: 'emp_1005',
      employeeName: '赵敏',
      departmentId: 'd_rd_product',
      departmentName: '产品设计部',
      positionName: '产品设计部负责人',
      selfScore: 4.4,
      managerScore: 4.5,
      peerScore: 4.3,
      finalScore: 4.41,
      grade: 'A',
      calibratedGrade: 'A',
      status: 'CALIBRATED',
      remark: '协同 2.0 交付质量高。',
      updatedAt: '2026-12-15 16:00'
    },
    {
      id: 'res_7008',
      cycleId: 'cyc_2026h1',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      selfScore: 4.2,
      managerScore: 4.2,
      peerScore: 4.1,
      finalScore: 4.18,
      grade: 'A',
      calibratedGrade: 'A',
      status: 'PUBLISHED',
      remark: 'P0 交付质量达标。',
      updatedAt: '2026-07-10 10:00'
    },
    {
      id: 'res_7009',
      cycleId: 'cyc_2026h1',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      selfScore: 4.5,
      managerScore: 4.4,
      peerScore: 4.3,
      finalScore: 4.42,
      grade: 'S',
      calibratedGrade: 'S',
      status: 'PUBLISHED',
      remark: '研发规范落地成效明显。',
      updatedAt: '2026-07-10 10:00'
    }
  ]

  return { cycles, goals, reviews, results }
}

export function createPerformanceMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)

  function cycleById(id) {
    return state.cycles.find(item => item.id === id)
  }

  function goalsOf(query = {}) {
    let items = [...state.goals]
    if (query.cycleId) {
      items = items.filter(item => item.cycleId === query.cycleId)
    }
    if (query.scope === 'PERSONAL') {
      items = items.filter(item => item.ownerId === CURRENT_EMPLOYEE.id)
    } else if (query.scope === 'TEAM') {
      items = items.filter(item => item.ownerId !== CURRENT_EMPLOYEE.id || item.scope === 'TEAM')
    }
    if (query.ownerId) {
      items = items.filter(item => item.ownerId === query.ownerId)
    }
    if (query.type && query.type !== 'ALL') {
      items = items.filter(item => item.type === query.type)
    }
    if (query.keyword) {
      const keyword = query.keyword.trim().toLowerCase()
      items = items.filter(item => `${item.objective} ${item.ownerName}`.toLowerCase().includes(keyword))
    }
    return items
  }

  function scoreAverage(scores = {}) {
    const values = [scores.performance, scores.capability, scores.values]
      .map(Number)
      .filter(value => value > 0)
    if (!values.length) {
      return 0
    }
    return round1(values.reduce((sum, value) => sum + value, 0) / values.length)
  }

  function reviewView(item) {
    return {
      ...item,
      score: scoreAverage(item.scores),
      typeLabel: REVIEW_TYPES.find(type => type.key === item.type)?.label || item.type
    }
  }

  function distributionOf(results) {
    const grades = ['S', 'A', 'B+', 'B', 'C']
    const total = results.length
    return grades.map(grade => {
      const count = results.filter(item => (item.calibratedGrade || item.grade) === grade).length
      return {
        grade,
        label: GRADE_MAP[grade]?.label || grade,
        count,
        ratio: total ? round1((count / total) * 100) : 0
      }
    })
  }

  function cycleStats(cycle) {
    const goals = state.goals.filter(item => item.cycleId === cycle.id)
    const reviews = state.reviews.filter(item => item.cycleId === cycle.id)
    const results = state.results.filter(item => item.cycleId === cycle.id)
    return {
      goalCount: goals.length,
      avgProgress: goals.length
        ? round1(goals.reduce((sum, item) => sum + Number(item.progress || 0), 0) / goals.length)
        : 0,
      reviewTotal: reviews.length,
      reviewSubmitted: reviews.filter(item => item.status === 'SUBMITTED').length,
      reviewPending: reviews.filter(item => item.status !== 'SUBMITTED').length,
      resultTotal: results.length,
      calibrated: results.filter(item => item.status !== 'PENDING').length,
      published: results.filter(item => item.status === 'PUBLISHED').length
    }
  }

  function enrichCycle(cycle) {
    const stats = cycleStats(cycle)
    return {
      ...cycle,
      stats,
      selfDone: state.reviews.filter(item => item.cycleId === cycle.id && item.type === 'SELF' && item.status === 'SUBMITTED').length,
      managerDone: state.reviews.filter(item => item.cycleId === cycle.id && item.type === 'MANAGER' && item.status === 'SUBMITTED').length,
      peerDone: state.reviews.filter(item => item.cycleId === cycle.id && item.type === 'PEER' && item.status === 'SUBMITTED').length
    }
  }

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (latency) {
      await new Promise(resolve => setTimeout(resolve, latency))
    }

    if (pathname === `${PREFIX}/meta` && verb === 'GET') {
      return {
        currentEmployee: clone(CURRENT_EMPLOYEE),
        cycleTypes: CYCLE_TYPES,
        grades: RESULT_GRADES,
        reviewTypes: REVIEW_TYPES
      }
    }

    if (pathname === `${PREFIX}/cycles` && verb === 'GET') {
      let items = [...state.cycles]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        items = items.filter(item => `${item.name} ${item.code}`.toLowerCase().includes(keyword))
      }
      items.sort((a, b) => (a.periodStart < b.periodStart ? 1 : -1))
      const enriched = items.map(enrichCycle)
      return {
        items: clone(enriched),
        total: enriched.length,
        summary: {
          active: state.cycles.filter(item => item.status !== 'CLOSED').length,
          closed: state.cycles.filter(item => item.status === 'CLOSED').length,
          calibration: state.cycles.filter(item => item.status === 'CALIBRATION').length
        }
      }
    }

    const cycleMatch = pathname.match(new RegExp(`^${PREFIX}/cycles/([^/]+)$`))
    if (cycleMatch && verb === 'GET') {
      const cycle = cycleById(cycleMatch[1])
      if (!cycle) {
        throw fail(404, 'FL100404', '绩效周期不存在')
      }
      const results = state.results.filter(item => item.cycleId === cycle.id)
      return {
        cycle: clone(enrichCycle(cycle)),
        goals: clone(state.goals.filter(item => item.cycleId === cycle.id)),
        reviews: clone(state.reviews.filter(item => item.cycleId === cycle.id).map(reviewView)),
        results: clone(results),
        distribution: distributionOf(results)
      }
    }

    const closeMatch = pathname.match(new RegExp(`^${PREFIX}/cycles/([^/]+)/close$`))
    if (closeMatch && verb === 'POST') {
      const cycle = cycleById(closeMatch[1])
      if (!cycle) {
        throw fail(404, 'FL100404', '绩效周期不存在')
      }
      if (cycle.status === 'CLOSED') {
        throw fail(409, 'FL100409', '该周期已关闭')
      }
      const results = state.results.filter(item => item.cycleId === cycle.id)
      if (results.some(item => !item.calibratedGrade)) {
        throw fail(409, 'FL100409', '仍有员工未完成校准，请完成校准后再关闭周期')
      }
      cycle.status = 'CLOSED'
      results.forEach(item => {
        item.status = 'PUBLISHED'
        item.updatedAt = dateTimeText(new Date())
      })
      cycle.phases = cycle.phases.map(phase => ({ ...phase, status: 'DONE' }))
      return clone(enrichCycle(cycle))
    }

    if (pathname === `${PREFIX}/goals` && verb === 'GET') {
      const items = goalsOf(query)
      items.sort((a, b) => (a.updatedAt < b.updatedAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: items.length,
          onTrack: items.filter(item => item.confidence === 'ON_TRACK').length,
          atRisk: items.filter(item => item.confidence !== 'ON_TRACK').length,
          avgProgress: items.length
            ? round1(items.reduce((sum, item) => sum + Number(item.progress || 0), 0) / items.length)
            : 0
        }
      }
    }

    if (pathname === `${PREFIX}/goals` && verb === 'POST') {
      if (!payload.cycleId || !cycleById(payload.cycleId)) {
        throw fail(400, 'FL100400', '请选择绩效周期')
      }
      if (!(payload.objective || '').trim()) {
        throw fail(400, 'FL100400', '请填写目标或 OKR 标题')
      }
      const keyResults = (payload.keyResults || []).map((item, index) => ({
        id: item.id || nextId(`kr_${index + 1}`),
        title: item.title || '关键结果',
        target: Number(item.target) || 0,
        current: Number(item.current) || 0,
        unit: item.unit || '',
        weight: Number(item.weight) || 0,
        progress: Math.min(100, Math.max(0, Number(item.progress) || 0))
      }))
      const ownerId = payload.ownerId || CURRENT_EMPLOYEE.id
      const goal = {
        id: nextId('goal'),
        cycleId: payload.cycleId,
        ownerId,
        ownerName: payload.ownerName || (ownerId === CURRENT_EMPLOYEE.id ? CURRENT_EMPLOYEE.name : ownerId),
        departmentId: payload.departmentId || CURRENT_EMPLOYEE.departmentId,
        departmentName: payload.departmentName || CURRENT_EMPLOYEE.departmentName,
        positionName: payload.positionName || CURRENT_EMPLOYEE.positionName,
        scope: payload.scope || 'INDIVIDUAL',
        type: payload.type || 'OKR',
        objective: payload.objective.trim(),
        weight: Number(payload.weight) || 20,
        progress: Number(payload.progress) || 0,
        confidence: payload.confidence || 'ON_TRACK',
        status: payload.status || 'ACTIVE',
        updatedAt: dateKey(new Date()),
        keyResults
      }
      state.goals.unshift(goal)
      return clone(goal)
    }

    const goalMatch = pathname.match(new RegExp(`^${PREFIX}/goals/([^/]+)$`))
    if (goalMatch && verb === 'PUT') {
      const goal = state.goals.find(item => item.id === goalMatch[1])
      if (!goal) {
        throw fail(404, 'FL100404', '目标不存在')
      }
      ;['objective', 'type', 'confidence', 'status', 'scope'].forEach(key => {
        if (payload[key] !== undefined) {
          goal[key] = payload[key]
        }
      })
      if (payload.weight !== undefined) {
        goal.weight = Number(payload.weight) || goal.weight
      }
      if (payload.progress !== undefined) {
        goal.progress = Math.min(100, Math.max(0, Number(payload.progress) || 0))
      }
      if (Array.isArray(payload.keyResults)) {
        goal.keyResults = payload.keyResults.map((item, index) => ({
          id: item.id || nextId(`kr_${index + 1}`),
          title: item.title || '关键结果',
          target: Number(item.target) || 0,
          current: Number(item.current) || 0,
          unit: item.unit || '',
          weight: Number(item.weight) || 0,
          progress: Math.min(100, Math.max(0, Number(item.progress) || 0))
        }))
      }
      goal.updatedAt = dateKey(new Date())
      return clone(goal)
    }

    const progressMatch = pathname.match(new RegExp(`^${PREFIX}/goals/([^/]+)/progress$`))
    if (progressMatch && verb === 'POST') {
      const goal = state.goals.find(item => item.id === progressMatch[1])
      if (!goal) {
        throw fail(404, 'FL100404', '目标不存在')
      }
      if (Array.isArray(payload.keyResults)) {
        goal.keyResults = goal.keyResults.map(kr => {
          const next = payload.keyResults.find(item => item.id === kr.id)
          if (!next) {
            return kr
          }
          return {
            ...kr,
            current: next.current === undefined ? kr.current : Number(next.current) || 0,
            progress: next.progress === undefined
              ? kr.progress
              : Math.min(100, Math.max(0, Number(next.progress) || 0))
          }
        })
      }
      if (payload.progress !== undefined) {
        goal.progress = Math.min(100, Math.max(0, Number(payload.progress) || 0))
      } else {
        const weights = goal.keyResults.reduce((sum, item) => sum + (Number(item.weight) || 0), 0)
        goal.progress = weights
          ? round1(goal.keyResults.reduce((sum, item) => sum + (Number(item.progress) || 0) * (Number(item.weight) || 0), 0) / weights)
          : round1(goal.keyResults.reduce((sum, item) => sum + (Number(item.progress) || 0), 0) / (goal.keyResults.length || 1))
      }
      if (payload.confidence) {
        goal.confidence = payload.confidence
      }
      goal.updatedAt = dateKey(new Date())
      return clone(goal)
    }

    if (pathname === `${PREFIX}/reviews` && verb === 'GET') {
      let items = [...state.reviews]
      if (query.cycleId) {
        items = items.filter(item => item.cycleId === query.cycleId)
      }
      if (query.scope === 'PERSONAL') {
        items = items.filter(item =>
          item.employeeId === CURRENT_EMPLOYEE.id || item.reviewerId === CURRENT_EMPLOYEE.id)
      } else if (query.scope === 'TEAM') {
        items = items.filter(item => item.employeeId !== CURRENT_EMPLOYEE.id || item.reviewerId !== CURRENT_EMPLOYEE.id)
      }
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.dueDate > b.dueDate ? -1 : 1))
      const views = items.map(reviewView)
      return {
        items: clone(views),
        total: views.length,
        summary: {
          total: views.length,
          submitted: views.filter(item => item.status === 'SUBMITTED').length,
          pending: views.filter(item => item.status !== 'SUBMITTED').length,
          self: views.filter(item => item.type === 'SELF').length,
          manager: views.filter(item => item.type === 'MANAGER').length,
          peer: views.filter(item => item.type === 'PEER').length
        }
      }
    }

    const reviewMatch = pathname.match(new RegExp(`^${PREFIX}/reviews/([^/]+)$`))
    if (reviewMatch && verb === 'GET') {
      const review = state.reviews.find(item => item.id === reviewMatch[1])
      if (!review) {
        throw fail(404, 'FL100404', '评价任务不存在')
      }
      return clone(reviewView(review))
    }

    const submitMatch = pathname.match(new RegExp(`^${PREFIX}/reviews/([^/]+)/submit$`))
    if (submitMatch && verb === 'POST') {
      const review = state.reviews.find(item => item.id === submitMatch[1])
      if (!review) {
        throw fail(404, 'FL100404', '评价任务不存在')
      }
      if (review.status === 'SUBMITTED') {
        throw fail(409, 'FL100409', '该评价已提交，不可重复提交')
      }
      const scores = {
        performance: Number(payload.scores?.performance) || 0,
        capability: Number(payload.scores?.capability) || 0,
        values: Number(payload.scores?.values) || 0
      }
      if ([scores.performance, scores.capability, scores.values].some(value => value < 1 || value > 5)) {
        throw fail(400, 'FL100400', '各项评分需在 1-5 分之间')
      }
      if (!(payload.highlights || '').trim()) {
        throw fail(400, 'FL100400', '请填写主要业绩与亮点')
      }
      if (!payload.overall) {
        throw fail(400, 'FL100400', '请选择评价等级')
      }
      review.scores = scores
      review.overall = payload.overall
      review.highlights = payload.highlights.trim()
      review.improvements = (payload.improvements || '').trim()
      review.comment = (payload.comment || '').trim()
      review.status = 'SUBMITTED'
      review.submittedAt = dateTimeText(new Date())
      return clone(reviewView(review))
    }

    const draftMatch = pathname.match(new RegExp(`^${PREFIX}/reviews/([^/]+)/draft$`))
    if (draftMatch && verb === 'POST') {
      const review = state.reviews.find(item => item.id === draftMatch[1])
      if (!review) {
        throw fail(404, 'FL100404', '评价任务不存在')
      }
      if (review.status === 'SUBMITTED') {
        throw fail(409, 'FL100409', '已提交的评价不可再存草稿')
      }
      review.scores = {
        performance: Number(payload.scores?.performance) || review.scores.performance,
        capability: Number(payload.scores?.capability) || review.scores.capability,
        values: Number(payload.scores?.values) || review.scores.values
      }
      review.overall = payload.overall || review.overall
      review.highlights = payload.highlights ?? review.highlights
      review.improvements = payload.improvements ?? review.improvements
      review.comment = payload.comment ?? review.comment
      review.status = 'DRAFT'
      return clone(reviewView(review))
    }

    if (pathname === `${PREFIX}/calibration` && verb === 'GET') {
      let items = [...state.results]
      if (query.cycleId) {
        items = items.filter(item => item.cycleId === query.cycleId)
      }
      if (query.scope === 'PERSONAL') {
        items = items.filter(item => item.employeeId === CURRENT_EMPLOYEE.id)
      }
      if (query.departmentId) {
        items = items.filter(item => item.departmentId === query.departmentId)
      }
      items.sort((a, b) => (b.finalScore - a.finalScore))
      return {
        items: clone(items),
        total: items.length,
        distribution: distributionOf(items),
        summary: {
          total: items.length,
          pending: items.filter(item => item.status === 'PENDING').length,
          calibrated: items.filter(item => item.status === 'CALIBRATED').length,
          published: items.filter(item => item.status === 'PUBLISHED').length
        }
      }
    }

    const calibrationMatch = pathname.match(new RegExp(`^${PREFIX}/calibration/([^/]+)$`))
    if (calibrationMatch && verb === 'POST') {
      const result = state.results.find(item => item.employeeId === calibrationMatch[1])
      if (!result) {
        throw fail(404, 'FL100404', '校准结果不存在')
      }
      if (result.status === 'PUBLISHED') {
        throw fail(409, 'FL100409', '结果已发布，不可再调整')
      }
      if (!payload.grade || !GRADE_MAP[payload.grade]) {
        throw fail(400, 'FL100400', '请选择校准等级')
      }
      if (!(payload.remark || '').trim()) {
        throw fail(400, 'FL100400', '请填写校准说明')
      }
      result.calibratedGrade = payload.grade
      result.remark = payload.remark.trim()
      result.status = 'CALIBRATED'
      result.updatedAt = dateTimeText(new Date())
      return clone(result)
    }

    throw fail(404, 'FL100404', `绩效 mock 未实现该接口：${verb} ${pathname}`)
  }

  return {
    handle,
    handles: path => String(path).startsWith(PREFIX),
    state
  }
}

export const performanceMockTransport = createPerformanceMockTransport()
