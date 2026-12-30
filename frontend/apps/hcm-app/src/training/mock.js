// 培训与学习演示数据与本地传输层：与 /api/hcm/training/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + training/backend.js 适配

import {
  CERTIFICATE_STATUSES,
  CHECKIN_STATUSES,
  COURSE_CATEGORIES,
  COURSE_FORMATS,
  COURSE_STATUSES,
  ENROLLMENT_STATUSES,
  EXAM_STATUSES,
  INSTRUCTOR_TYPES,
  MATERIAL_TYPES,
  PLAN_STATUSES,
  QUESTION_TYPES,
  TRAINING_PERMISSIONS,
  COMPLIANCE_RULE_TYPES
} from './constants'

const PREFIX = '/api/hcm/training'

const CURRENT_EMPLOYEE = {
  id: 'emp_1001',
  name: '张三',
  employeeNo: 'FL2021001',
  departmentId: 'd_rd_platform',
  departmentName: '平台研发部',
  positionName: '高级前端工程师'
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

function plusYears(value, years) {
  if (!value) {
    return dateKey(new Date())
  }
  const date = new Date(`${String(value).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  date.setFullYear(date.getFullYear() + years)
  return dateKey(date)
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

function num(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function round1(value) {
  return Math.round(num(value) * 10) / 10
}

function daysLeft(expireAt) {
  if (!expireAt) {
    return null
  }
  const target = new Date(`${String(expireAt).slice(0, 10)}T00:00:00`)
  if (Number.isNaN(target.getTime())) {
    return null
  }
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  return Math.round((target.getTime() - start.getTime()) / 86400000)
}

function certificateStatus(expireAt, revoked = false) {
  if (revoked) {
    return 'REVOKED'
  }
  const left = daysLeft(expireAt)
  if (left === null) {
    return 'VALID'
  }
  if (left < 0) {
    return 'EXPIRED'
  }
  if (left <= 30) {
    return 'EXPIRING'
  }
  return 'VALID'
}

function complianceStatus(rate, dueDate) {
  const left = daysLeft(dueDate)
  if (left !== null && left < 0 && rate < 100) {
    return 'OVERDUE'
  }
  if (rate >= 90) {
    return 'ON_TRACK'
  }
  if (rate >= 75) {
    return 'AT_RISK'
  }
  return 'OVERDUE'
}

function createSeed() {
  const courses = [
    {
      id: 'crs_9001',
      code: 'TR-CRS-0001',
      title: '云原生安全开发规范',
      category: 'COMPLIANCE',
      format: 'BLENDED',
      status: 'PUBLISHED',
      level: '全员必修',
      durationHours: 8,
      instructorId: 'ins_1',
      instructorName: '王敏',
      departmentName: '平台研发部',
      objectives: [
        '掌握等保三级下的安全编码基线',
        '识别常见注入、越权与敏感信息泄露风险',
        '在 CI 流水线中接入安全扫描与门禁'
      ],
      description: '面向研发与运维的安全必修课，覆盖身份认证、数据加密、依赖治理与安全发布流程。',
      enrolledCount: 86,
      completionRate: 78,
      rating: 4.7,
      publishedAt: '2026-11-02',
      updatedAt: '2026-12-16',
      materials: [
        { id: 'mat_1', name: '云原生安全开发规范 V3.2.pdf', type: 'DOC', size: '4.6 MB', version: 'V3.2', updatedAt: '2026-12-16' },
        { id: 'mat_2', name: '安全编码演示课件.pptx', type: 'SLIDE', size: '12.8 MB', version: 'V2.0', updatedAt: '2026-12-10' },
        { id: 'mat_3', name: '依赖漏洞治理录像.mp4', type: 'VIDEO', size: '186 MB', version: 'V1.0', updatedAt: '2026-11-28' }
      ]
    },
    {
      id: 'crs_9002',
      code: 'TR-CRS-0002',
      title: '新任管理者领导力训练营',
      category: 'LEADERSHIP',
      format: 'OFFLINE',
      status: 'PUBLISHED',
      level: 'M1 新任经理',
      durationHours: 16,
      instructorId: 'ins_2',
      instructorName: '周启明',
      departmentName: '人力资源部',
      objectives: [
        '完成从个人贡献者到团队管理者的角色转换',
        '掌握目标拆解、绩效反馈与一对一沟通',
        '形成团队人才盘点与梯队建设方法'
      ],
      description: '两天地面训练营，采用案例研讨、角色扮演与行动学习结合的方式，配套 90 天落地任务。',
      enrolledCount: 24,
      completionRate: 62,
      rating: 4.8,
      publishedAt: '2026-10-18',
      updatedAt: '2026-12-12',
      materials: [
        { id: 'mat_4', name: '管理者角色转换课件.pptx', type: 'SLIDE', size: '9.4 MB', version: 'V1.4', updatedAt: '2026-12-12' },
        { id: 'mat_5', name: '一对一沟通工具卡.pdf', type: 'DOC', size: '1.2 MB', version: 'V1.0', updatedAt: '2026-11-20' }
      ]
    },
    {
      id: 'crs_9003',
      code: 'TR-CRS-0003',
      title: '平台前端性能优化实战',
      category: 'PROFESSIONAL',
      format: 'LIVE',
      status: 'PUBLISHED',
      level: 'P5-P7',
      durationHours: 6,
      instructorId: 'ins_3',
      instructorName: '张三',
      departmentName: '平台研发部',
      objectives: [
        '建立首屏性能指标与监控基线',
        '掌握资源拆分、缓存与预加载策略',
        '通过性能专项把 LCP 降到 1.8s 以内'
      ],
      description: '结合丰麟云枢工作台真实案例，讲解微前端装载、模块懒加载与长任务治理。',
      enrolledCount: 42,
      completionRate: 71,
      rating: 4.6,
      publishedAt: '2026-11-24',
      updatedAt: '2026-12-15',
      materials: [
        { id: 'mat_6', name: '性能优化实战课件.pdf', type: 'DOC', size: '6.1 MB', version: 'V2.1', updatedAt: '2026-12-15' },
        { id: 'mat_7', name: '性能剖析实验手册.pdf', type: 'DOC', size: '2.3 MB', version: 'V1.0', updatedAt: '2026-11-30' }
      ]
    },
    {
      id: 'crs_9004',
      code: 'TR-CRS-0004',
      title: '新员工入职必修',
      category: 'ONBOARDING',
      format: 'RECORDED',
      status: 'PUBLISHED',
      level: '新入职员工',
      durationHours: 4,
      instructorId: 'ins_4',
      instructorName: '周琳',
      departmentName: '人力资源部',
      objectives: [
        '了解公司发展历程、组织架构与价值观',
        '熟悉人事制度、考勤假期与信息安全要求',
        '完成入职 30 天融入任务清单'
      ],
      description: '录播课程，入职 7 天内完成，配套入职考试与导师带教任务。',
      enrolledCount: 18,
      completionRate: 92,
      rating: 4.5,
      publishedAt: '2026-01-08',
      updatedAt: '2026-12-01',
      materials: [
        { id: 'mat_8', name: '入职必修课录像.mp4', type: 'VIDEO', size: '324 MB', version: 'V4.0', updatedAt: '2026-12-01' },
        { id: 'mat_9', name: '员工手册 2026 版.pdf', type: 'DOC', size: '3.8 MB', version: '2026', updatedAt: '2026-01-08' }
      ]
    },
    {
      id: 'crs_9005',
      code: 'TR-CRS-0005',
      title: '数据合规与隐私保护',
      category: 'COMPLIANCE',
      format: 'LIVE',
      status: 'DRAFT',
      level: '全员',
      durationHours: 3,
      instructorId: 'ins_1',
      instructorName: '王敏',
      departmentName: '综合管理部',
      objectives: [
        '理解个人信息保护法与数据分类分级',
        '掌握数据跨境与第三方共享的合规要求'
      ],
      description: '草稿课程，等待法务与安全团队完成课件评审后发布。',
      enrolledCount: 0,
      completionRate: 0,
      rating: 0,
      publishedAt: '',
      updatedAt: '2026-12-17',
      materials: [
        { id: 'mat_10', name: '数据合规要点（草稿）.pptx', type: 'SLIDE', size: '5.2 MB', version: 'V0.3', updatedAt: '2026-12-17' }
      ]
    }
  ]

  const instructors = [
    {
      id: 'ins_1',
      name: '王敏',
      type: 'INTERNAL',
      title: '平台研发部负责人',
      departmentName: '平台研发部',
      expertise: ['研发效能', '安全开发', '云原生架构'],
      courseCount: 6,
      sessionCount: 12,
      rating: 4.8,
      phone: '13800138002',
      email: 'wangmin@fenglin.demo',
      status: 'ACTIVE',
      joinedAt: '2020-07-01',
      bio: '负责平台研发与安全基线建设，长期承担研发规范与安全开发内训。'
    },
    {
      id: 'ins_2',
      name: '周启明',
      type: 'EXTERNAL',
      title: '资深管理教练',
      departmentName: '外部合作机构',
      expertise: ['领导力', '团队管理', '行动学习'],
      courseCount: 4,
      sessionCount: 9,
      rating: 4.9,
      phone: '13900139021',
      email: 'zhouqm@partner.demo',
      status: 'ACTIVE',
      joinedAt: '2024-03-12',
      bio: '服务多家制造业与科技企业管理者培养项目，擅长案例研讨与行动学习。'
    },
    {
      id: 'ins_3',
      name: '张三',
      type: 'INTERNAL',
      title: '高级前端工程师',
      departmentName: '平台研发部',
      expertise: ['前端工程化', '性能优化', '微前端'],
      courseCount: 3,
      sessionCount: 8,
      rating: 4.7,
      phone: '13800138001',
      email: 'zhangsan@fenglin.demo',
      status: 'ACTIVE',
      joinedAt: '2021-03-15',
      bio: '丰麟云枢工作台前端负责人，负责性能专项与前端规范内训。'
    },
    {
      id: 'ins_4',
      name: '周琳',
      type: 'INTERNAL',
      title: '人力资源部负责人',
      departmentName: '人力资源部',
      expertise: ['入职培训', '企业文化', '人才发展'],
      courseCount: 5,
      sessionCount: 11,
      rating: 4.6,
      phone: '13800138006',
      email: 'zhoulin@fenglin.demo',
      status: 'ACTIVE',
      joinedAt: '2020-05-06',
      bio: '负责新员工融入与人才发展体系，主讲入职必修与文化课程。'
    }
  ]

  const plans = [
    {
      id: 'plan_2026_rd',
      code: 'TR-PLAN-2026-01',
      name: '2026 研发中心年度培训计划',
      year: 2026,
      departmentId: 'd_rd',
      departmentName: '研发中心',
      ownerName: '陈立',
      status: 'APPROVED',
      budget: 480000,
      usedBudget: 312000,
      committedBudget: 96000,
      courseCount: 6,
      participantTarget: 120,
      participantActual: 98,
      startDate: '2026-01-01',
      endDate: '2026-12-31',
      approvalComment: '预算与课程结构合理，按季度跟踪执行率。',
      submittedAt: '2025-12-20 10:20',
      approvedAt: '2025-12-24 15:40',
      updatedAt: '2026-12-16',
      courses: [
        { id: 'crs_9001', title: '云原生安全开发规范', budget: 60000, sessions: 4 },
        { id: 'crs_9003', title: '平台前端性能优化实战', budget: 36000, sessions: 2 },
        { id: 'crs_9002', title: '新任管理者领导力训练营', budget: 120000, sessions: 2 }
      ]
    },
    {
      id: 'plan_2026_sales',
      code: 'TR-PLAN-2026-02',
      name: '2026 销售赋能专项计划',
      year: 2026,
      departmentId: 'd_sales',
      departmentName: '华东大区',
      ownerName: '李思',
      status: 'PENDING',
      budget: 260000,
      usedBudget: 0,
      committedBudget: 180000,
      courseCount: 4,
      participantTarget: 48,
      participantActual: 0,
      startDate: '2026-12-01',
      endDate: '2027-06-30',
      approvalComment: '',
      submittedAt: '2026-12-15 09:30',
      approvedAt: '',
      updatedAt: '2026-12-15',
      courses: [
        { id: 'crs_9002', title: '新任管理者领导力训练营', budget: 80000, sessions: 1 },
        { id: 'crs_9004', title: '新员工入职必修', budget: 20000, sessions: 2 }
      ]
    },
    {
      id: 'plan_2026_hse',
      code: 'TR-PLAN-2026-03',
      name: '2026 安全合规必修计划',
      year: 2026,
      departmentId: 'd_root',
      departmentName: '集团总部',
      ownerName: '钱伟',
      status: 'APPROVED',
      budget: 150000,
      usedBudget: 96000,
      committedBudget: 24000,
      courseCount: 3,
      participantTarget: 128,
      participantActual: 104,
      startDate: '2026-01-01',
      endDate: '2026-12-31',
      approvalComment: '按等保三级要求执行，季度向安全委员会汇报。',
      submittedAt: '2025-12-18 14:10',
      approvedAt: '2025-12-22 11:05',
      updatedAt: '2026-12-14',
      courses: [
        { id: 'crs_9001', title: '云原生安全开发规范', budget: 48000, sessions: 3 },
        { id: 'crs_9005', title: '数据合规与隐私保护', budget: 36000, sessions: 2 }
      ]
    },
    {
      id: 'plan_2026_np',
      code: 'TR-PLAN-2026-04',
      name: '2026 新员工培养计划',
      year: 2026,
      departmentId: 'd_hr',
      departmentName: '人力资源部',
      ownerName: '周琳',
      status: 'DRAFT',
      budget: 120000,
      usedBudget: 0,
      committedBudget: 0,
      courseCount: 2,
      participantTarget: 30,
      participantActual: 0,
      startDate: '2027-01-01',
      endDate: '2027-12-31',
      approvalComment: '',
      submittedAt: '',
      approvedAt: '',
      updatedAt: '2026-12-18',
      courses: [
        { id: 'crs_9004', title: '新员工入职必修', budget: 30000, sessions: 6 }
      ]
    }
  ]

  const enrollments = [
    {
      id: 'enr_7001',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      courseId: 'crs_9001',
      courseTitle: '云原生安全开发规范',
      sessionId: 'ses_8001',
      sessionName: '12-10 安全开发规范第 4 期',
      type: 'SELF',
      status: 'COMPLETED',
      appliedAt: '2026-11-26 10:12',
      approverName: '王敏',
      approvedAt: '2026-11-26 14:30',
      comment: '已完成全部课件与结业考试。',
      creditHours: 8
    },
    {
      id: 'enr_7002',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      courseId: 'crs_9003',
      courseTitle: '平台前端性能优化实战',
      sessionId: 'ses_8003',
      sessionName: '12-24 前端性能优化直播课',
      type: 'SELF',
      status: 'APPROVED',
      appliedAt: '2026-12-15 09:08',
      approverName: '王敏',
      approvedAt: '2026-12-15 11:20',
      comment: '已通过，请准时参加直播。',
      creditHours: 6
    },
    {
      id: 'enr_7003',
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentName: '质量保障部',
      courseId: 'crs_9001',
      courseTitle: '云原生安全开发规范',
      sessionId: 'ses_8001',
      sessionName: '12-10 安全开发规范第 4 期',
      type: 'ASSIGNED',
      status: 'PENDING',
      appliedAt: '2026-12-16 16:40',
      approverName: '',
      approvedAt: '',
      comment: '',
      creditHours: 8
    },
    {
      id: 'enr_7004',
      employeeId: 'emp_1005',
      employeeName: '赵敏',
      departmentName: '产品设计部',
      courseId: 'crs_9002',
      courseTitle: '新任管理者领导力训练营',
      sessionId: 'ses_8002',
      sessionName: '12-19 领导力训练营（第二天）',
      type: 'ASSIGNED',
      status: 'APPROVED',
      appliedAt: '2026-12-02 11:15',
      approverName: '周琳',
      approvedAt: '2026-12-03 09:40',
      comment: '纳入 M1 管理者培养计划。',
      creditHours: 16
    },
    {
      id: 'enr_7005',
      employeeId: 'emp_1007',
      employeeName: '孙浩',
      departmentName: '财务部',
      courseId: 'crs_9002',
      courseTitle: '新任管理者领导力训练营',
      sessionId: 'ses_8002',
      sessionName: '12-19 领导力训练营（第二天）',
      type: 'SELF',
      status: 'REJECTED',
      appliedAt: '2026-12-05 15:22',
      approverName: '周琳',
      approvedAt: '2026-12-06 10:05',
      comment: '本期名额已满，建议参加 2027 年 3 月班次。',
      creditHours: 0
    },
    {
      id: 'enr_7006',
      employeeId: 'emp_1008',
      employeeName: '钱伟',
      departmentName: '综合管理部',
      courseId: 'crs_9005',
      courseTitle: '数据合规与隐私保护',
      sessionId: '',
      sessionName: '待排课',
      type: 'SELF',
      status: 'PENDING',
      appliedAt: '2026-12-18 08:55',
      approverName: '',
      approvedAt: '',
      comment: '',
      creditHours: 3
    }
  ]

  const sessions = [
    {
      id: 'ses_8001',
      code: 'TR-SES-0001',
      courseId: 'crs_9001',
      courseTitle: '云原生安全开发规范',
      startAt: '2026-12-10 09:00',
      endAt: '2026-12-10 12:00',
      location: '上海总部 3F 培训室 A',
      instructorName: '王敏',
      capacity: 40,
      enrolled: 36,
      status: 'FINISHED',
      mode: 'OFFLINE',
      note: '配套线上课件与结业考试，需在 12-20 前完成考试。'
    },
    {
      id: 'ses_8002',
      code: 'TR-SES-0002',
      courseId: 'crs_9002',
      courseTitle: '新任管理者领导力训练营',
      startAt: '2026-12-19 13:30',
      endAt: '2026-12-19 17:30',
      location: '上海总部 5F 报告厅',
      instructorName: '周启明',
      capacity: 24,
      enrolled: 24,
      status: 'ONGOING',
      mode: 'OFFLINE',
      note: '第二天课程，含角色扮演与行动学习复盘。'
    },
    {
      id: 'ses_8003',
      code: 'TR-SES-0003',
      courseId: 'crs_9003',
      courseTitle: '平台前端性能优化实战',
      startAt: '2026-12-24 14:00',
      endAt: '2026-12-24 16:00',
      location: '线上直播（丰麟云会议）',
      instructorName: '张三',
      capacity: 60,
      enrolled: 42,
      status: 'PLANNED',
      mode: 'LIVE',
      note: '直播链接将在开课前一天通过消息中心推送。'
    },
    {
      id: 'ses_8004',
      code: 'TR-SES-0004',
      courseId: 'crs_9004',
      courseTitle: '新员工入职必修',
      startAt: '2026-12-26 09:00',
      endAt: '2026-12-26 11:00',
      location: '上海总部 3F 培训室 B',
      instructorName: '周琳',
      capacity: 30,
      enrolled: 18,
      status: 'PLANNED',
      mode: 'OFFLINE',
      note: '面向 12 月新入职员工，含企业文化与制度宣讲。'
    },
    {
      id: 'ses_8005',
      code: 'TR-SES-0005',
      courseId: 'crs_9005',
      courseTitle: '数据合规与隐私保护',
      startAt: '2026-12-28 10:00',
      endAt: '2026-12-28 12:00',
      location: '上海总部 5F 报告厅',
      instructorName: '王敏',
      capacity: 80,
      enrolled: 0,
      status: 'CANCELED',
      mode: 'OFFLINE',
      note: '课件评审未完成，班次顺延至 2027 年 1 月。'
    }
  ]

  const checkins = [
    {
      id: 'chk_6001',
      sessionId: 'ses_8001',
      sessionName: '12-10 安全开发规范第 4 期',
      courseTitle: '云原生安全开发规范',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      status: 'SIGNED',
      checkinAt: '2026-12-10 08:52',
      method: '扫码签到',
      hours: 8,
      verified: true
    },
    {
      id: 'chk_6002',
      sessionId: 'ses_8001',
      sessionName: '12-10 安全开发规范第 4 期',
      courseTitle: '云原生安全开发规范',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentName: '平台研发部',
      status: 'SIGNED',
      checkinAt: '2026-12-10 08:40',
      method: '人脸识别',
      hours: 8,
      verified: true
    },
    {
      id: 'chk_6003',
      sessionId: 'ses_8001',
      sessionName: '12-10 安全开发规范第 4 期',
      courseTitle: '云原生安全开发规范',
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentName: '质量保障部',
      status: 'LATE',
      checkinAt: '2026-12-10 09:26',
      method: '扫码签到',
      hours: 7,
      verified: false
    },
    {
      id: 'chk_6004',
      sessionId: 'ses_8001',
      sessionName: '12-10 安全开发规范第 4 期',
      courseTitle: '云原生安全开发规范',
      employeeId: 'emp_1005',
      employeeName: '赵敏',
      departmentName: '产品设计部',
      status: 'ABSENT',
      checkinAt: '',
      method: '',
      hours: 0,
      verified: false
    },
    {
      id: 'chk_6005',
      sessionId: 'ses_8002',
      sessionName: '12-19 领导力训练营（第二天）',
      courseTitle: '新任管理者领导力训练营',
      employeeId: 'emp_1005',
      employeeName: '赵敏',
      departmentName: '产品设计部',
      status: 'SIGNED',
      checkinAt: '2026-12-19 13:12',
      method: '线下点名',
      hours: 4,
      verified: true
    },
    {
      id: 'chk_6006',
      sessionId: 'ses_8002',
      sessionName: '12-19 领导力训练营（第二天）',
      courseTitle: '新任管理者领导力训练营',
      employeeId: 'emp_1007',
      employeeName: '孙浩',
      departmentName: '财务部',
      status: 'PENDING',
      checkinAt: '',
      method: '',
      hours: 0,
      verified: false
    }
  ]

  const exams = [
    {
      id: 'exam_5001',
      title: '云原生安全开发规范结业考试',
      courseId: 'crs_9001',
      courseTitle: '云原生安全开发规范',
      status: 'PUBLISHED',
      questionCount: 20,
      totalScore: 100,
      passScore: 80,
      duration: 45,
      participants: 86,
      passRate: 82,
      publishedAt: '2026-12-10',
      updatedAt: '2026-12-16',
      questions: [
        {
          id: 'q_1',
          type: 'SINGLE',
          stem: '在等保三级要求下，以下哪项属于敏感数据存储的正确做法？',
          options: [
            { key: 'A', text: '明文存储以便快速检索' },
            { key: 'B', text: '按数据分级加密存储并隔离密钥' },
            { key: 'C', text: '统一存放在业务库的备注字段' },
            { key: 'D', text: '通过日志输出便于审计' }
          ],
          answer: 'B',
          score: 5,
          analysis: '敏感数据需按分级加密存储，密钥与密文分离管理。'
        },
        {
          id: 'q_2',
          type: 'MULTIPLE',
          stem: '以下哪些措施可以降低依赖漏洞风险？',
          options: [
            { key: 'A', text: '在 CI 中接入依赖漏洞扫描' },
            { key: 'B', text: '锁定依赖版本并定期升级' },
            { key: 'C', text: '关闭安全告警减少噪音' },
            { key: 'D', text: '建立第三方组件准入清单' }
          ],
          answer: 'ABD',
          score: 5,
          analysis: '关闭安全告警会放大风险，其余均为有效治理措施。'
        },
        {
          id: 'q_3',
          type: 'JUDGE',
          stem: '越权访问只需要在前端隐藏入口即可防御。',
          options: [
            { key: 'A', text: '正确' },
            { key: 'B', text: '错误' }
          ],
          answer: 'B',
          score: 5,
          analysis: '越权防御必须在服务端做鉴权，前端隐藏入口不能作为安全边界。'
        }
      ]
    },
    {
      id: 'exam_5002',
      title: '新任管理者领导力测评',
      courseId: 'crs_9002',
      courseTitle: '新任管理者领导力训练营',
      status: 'PUBLISHED',
      questionCount: 12,
      totalScore: 60,
      passScore: 42,
      duration: 30,
      participants: 24,
      passRate: 91,
      publishedAt: '2026-12-12',
      updatedAt: '2026-12-18',
      questions: [
        {
          id: 'q_10',
          type: 'SINGLE',
          stem: '一对一沟通中，最有效的开场方式是？',
          options: [
            { key: 'A', text: '直接指出上周的失误' },
            { key: 'B', text: '先倾听员工近况与困难' },
            { key: 'C', text: '只谈业绩数字' },
            { key: 'D', text: '让员工自行总结后结束' }
          ],
          answer: 'B',
          score: 5,
          analysis: '先建立信任与倾听，再进入目标与反馈讨论。'
        }
      ]
    },
    {
      id: 'exam_5003',
      title: '新员工入职考试',
      courseId: 'crs_9004',
      courseTitle: '新员工入职必修',
      status: 'DRAFT',
      questionCount: 25,
      totalScore: 100,
      passScore: 80,
      duration: 60,
      participants: 0,
      passRate: 0,
      publishedAt: '',
      updatedAt: '2026-12-17',
      questions: []
    }
  ]

  const certificates = [
    {
      id: 'cert_4001',
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      certificateName: '信息安全意识认证',
      certificateNo: 'SEC-2025-0186',
      issuer: '集团信息安全委员会',
      courseTitle: '云原生安全开发规范',
      issuedAt: '2025-12-30',
      expireAt: '2026-12-30',
      revoked: false,
      remindedAt: '2026-12-12 09:00'
    },
    {
      id: 'cert_4002',
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentName: '平台研发部',
      certificateName: '云原生架构师认证',
      certificateNo: 'CNA-2024-0032',
      issuer: '云原生技术联盟',
      courseTitle: '云原生安全开发规范',
      issuedAt: '2024-06-15',
      expireAt: '2027-06-14',
      revoked: false,
      remindedAt: ''
    },
    {
      id: 'cert_4003',
      employeeId: 'emp_1003',
      employeeName: '陈立',
      departmentName: '研发中心',
      certificateName: '项目管理专业人士（PMP）',
      certificateNo: 'PMP-2023-1120',
      issuer: 'PMI',
      courseTitle: '新任管理者领导力训练营',
      issuedAt: '2023-03-01',
      expireAt: '2026-02-28',
      revoked: false,
      remindedAt: '2026-01-20 10:00'
    },
    {
      id: 'cert_4004',
      employeeId: 'emp_1005',
      employeeName: '赵敏',
      departmentName: '产品设计部',
      certificateName: '数据合规官认证',
      certificateNo: 'DCO-2026-0078',
      issuer: '数据治理协会',
      courseTitle: '数据合规与隐私保护',
      issuedAt: '2026-01-10',
      expireAt: '2027-01-09',
      revoked: false,
      remindedAt: ''
    },
    {
      id: 'cert_4005',
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentName: '质量保障部',
      certificateName: '安全生产培训合格证',
      certificateNo: 'SAF-2025-0455',
      issuer: '上海市应急管理局',
      courseTitle: '云原生安全开发规范',
      issuedAt: '2025-12-20',
      expireAt: '2026-12-20',
      revoked: false,
      remindedAt: '2026-12-15 09:30'
    }
  ]

  const records = [
    {
      employeeId: 'emp_1001',
      employeeName: '张三',
      departmentName: '平台研发部',
      positionName: '高级前端工程师',
      requiredHours: 40,
      completedHours: 32,
      courseCount: 4,
      certificateCount: 2,
      lastTrainingAt: '2026-12-10',
      records: [
        { id: 'rec_1', courseTitle: '云原生安全开发规范', category: 'COMPLIANCE', hours: 8, score: 92, result: '通过', finishedAt: '2026-12-10' },
        { id: 'rec_2', courseTitle: '平台前端性能优化实战', category: 'PROFESSIONAL', hours: 6, score: 88, result: '通过', finishedAt: '2026-11-28' },
        { id: 'rec_3', courseTitle: '信息安全意识年度必修', category: 'COMPLIANCE', hours: 4, score: 95, result: '通过', finishedAt: '2026-09-18' }
      ]
    },
    {
      employeeId: 'emp_1002',
      employeeName: '王敏',
      departmentName: '平台研发部',
      positionName: '平台研发部负责人',
      requiredHours: 40,
      completedHours: 46,
      courseCount: 5,
      certificateCount: 3,
      lastTrainingAt: '2026-12-10',
      records: [
        { id: 'rec_4', courseTitle: '云原生安全开发规范', category: 'COMPLIANCE', hours: 8, score: 96, result: '通过', finishedAt: '2026-12-10' },
        { id: 'rec_5', courseTitle: '管理者教练技术', category: 'LEADERSHIP', hours: 12, score: 90, result: '通过', finishedAt: '2026-10-22' }
      ]
    },
    {
      employeeId: 'emp_1004',
      employeeName: '刘洋',
      departmentName: '质量保障部',
      positionName: '测试工程师',
      requiredHours: 40,
      completedHours: 12,
      courseCount: 2,
      certificateCount: 1,
      lastTrainingAt: '2026-11-12',
      records: [
        { id: 'rec_6', courseTitle: '新员工入职必修', category: 'ONBOARDING', hours: 4, score: 84, result: '通过', finishedAt: '2026-10-15' },
        { id: 'rec_7', courseTitle: '测试用例设计基础', category: 'PROFESSIONAL', hours: 8, score: 79, result: '通过', finishedAt: '2026-11-12' }
      ]
    },
    {
      employeeId: 'emp_1005',
      employeeName: '赵敏',
      departmentName: '产品设计部',
      positionName: '产品设计部负责人',
      requiredHours: 40,
      completedHours: 38,
      courseCount: 4,
      certificateCount: 2,
      lastTrainingAt: '2026-12-19',
      records: [
        { id: 'rec_8', courseTitle: '新任管理者领导力训练营', category: 'LEADERSHIP', hours: 16, score: 94, result: '通过', finishedAt: '2026-12-19' },
        { id: 'rec_9', courseTitle: '数据合规与隐私保护', category: 'COMPLIANCE', hours: 3, score: 90, result: '通过', finishedAt: '2026-11-05' }
      ]
    },
    {
      employeeId: 'emp_1003',
      employeeName: '陈立',
      departmentName: '研发中心',
      positionName: '研发总监',
      requiredHours: 40,
      completedHours: 28,
      courseCount: 3,
      certificateCount: 2,
      lastTrainingAt: '2026-12-08',
      records: [
        { id: 'rec_10', courseTitle: '研发效能度量工作坊', category: 'LEADERSHIP', hours: 12, score: 89, result: '通过', finishedAt: '2026-12-08' }
      ]
    }
  ]

  const compliance = [
    {
      id: 'cmp_3001',
      name: '2026 年度信息安全必修',
      ruleType: 'ANNUAL',
      targetGroup: '全体在职员工',
      requiredCourseCount: 2,
      requiredHours: 8,
      totalEmployees: 128,
      completedEmployees: 104,
      overdueEmployees: 9,
      dueDate: '2026-12-31',
      lastRemindedAt: '2026-12-15 09:00',
      departments: [
        { name: '平台研发部', total: 24, completed: 21 },
        { name: '华东大区', total: 32, completed: 25 },
        { name: '制造中心', total: 28, completed: 22 },
        { name: '职能中心', total: 44, completed: 36 }
      ]
    },
    {
      id: 'cmp_3002',
      name: '研发岗位安全开发必修',
      ruleType: 'ROLE',
      targetGroup: '研发中心全体',
      requiredCourseCount: 1,
      requiredHours: 8,
      totalEmployees: 42,
      completedEmployees: 33,
      overdueEmployees: 4,
      dueDate: '2026-12-31',
      lastRemindedAt: '',
      departments: [
        { name: '平台研发部', total: 18, completed: 15 },
        { name: '产品设计部', total: 9, completed: 7 },
        { name: '质量保障部', total: 15, completed: 11 }
      ]
    },
    {
      id: 'cmp_3003',
      name: '新员工 30 天入职培训合规',
      ruleType: 'ROLE',
      targetGroup: '2026 年新入职员工',
      requiredCourseCount: 1,
      requiredHours: 4,
      totalEmployees: 18,
      completedEmployees: 15,
      overdueEmployees: 1,
      dueDate: '2026-12-25',
      lastRemindedAt: '2026-12-18 08:40',
      departments: [
        { name: '研发中心', total: 8, completed: 7 },
        { name: '制造中心', total: 6, completed: 5 },
        { name: '职能中心', total: 4, completed: 3 }
      ]
    }
  ]

  return { courses, instructors, plans, enrollments, sessions, checkins, exams, certificates, records, compliance }
}

function decorateCertificate(item) {
  const status = certificateStatus(item.expireAt, item.revoked)
  return { ...item, status, daysLeft: daysLeft(item.expireAt) }
}

function decorateCompliance(item) {
  const rate = item.totalEmployees
    ? round1((item.completedEmployees / item.totalEmployees) * 100)
    : 0
  return {
    ...item,
    completionRate: rate,
    status: complianceStatus(rate, item.dueDate),
    departments: item.departments.map(row => ({
      ...row,
      rate: row.total ? round1((row.completed / row.total) * 100) : 0
    }))
  }
}

export function createTrainingMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)

  function courseById(id) {
    return state.courses.find(item => item.id === id)
  }

  function sessionById(id) {
    return state.sessions.find(item => item.id === id)
  }

  function enrollmentById(id) {
    return state.enrollments.find(item => item.id === id)
  }

  function planById(id) {
    return state.plans.find(item => item.id === id)
  }

  function examById(id) {
    return state.exams.find(item => item.id === id)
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
        permissions: TRAINING_PERMISSIONS,
        courseStatuses: COURSE_STATUSES,
        courseCategories: COURSE_CATEGORIES,
        courseFormats: COURSE_FORMATS,
        materialTypes: MATERIAL_TYPES,
        instructorTypes: INSTRUCTOR_TYPES,
        planStatuses: PLAN_STATUSES,
        enrollmentStatuses: ENROLLMENT_STATUSES,
        examStatuses: EXAM_STATUSES,
        questionTypes: QUESTION_TYPES,
        certificateStatuses: CERTIFICATE_STATUSES,
        checkinStatuses: CHECKIN_STATUSES,
        complianceRuleTypes: COMPLIANCE_RULE_TYPES
      }
    }

    if (pathname === `${PREFIX}/courses` && verb === 'GET') {
      let items = [...state.courses]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.category && query.category !== 'ALL') {
        items = items.filter(item => item.category === query.category)
      }
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        items = items.filter(item => `${item.title} ${item.code} ${item.instructorName}`.toLowerCase().includes(keyword))
      }
      items.sort((a, b) => (a.updatedAt < b.updatedAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: state.courses.length,
          published: state.courses.filter(item => item.status === 'PUBLISHED').length,
          draft: state.courses.filter(item => item.status === 'DRAFT').length,
          materials: state.courses.reduce((sum, item) => sum + (item.materials?.length || 0), 0),
          avgCompletion: state.courses.filter(item => item.enrolledCount > 0).length
            ? round1(state.courses.filter(item => item.enrolledCount > 0)
              .reduce((sum, item) => sum + num(item.completionRate), 0)
              / state.courses.filter(item => item.enrolledCount > 0).length)
            : 0
        }
      }
    }

    if (pathname === `${PREFIX}/courses` && verb === 'POST') {
      if (!(payload.title || '').trim()) {
        throw fail(400, 'FL200400', '请填写课程名称')
      }
      if (!payload.instructorName && !payload.instructorId) {
        throw fail(400, 'FL200400', '请选择讲师')
      }
      const instructor = state.instructors.find(item => item.id === payload.instructorId)
      const course = {
        id: nextId('crs'),
        code: payload.code || `TR-CRS-${String(state.courses.length + 1).padStart(4, '0')}`,
        title: payload.title.trim(),
        category: payload.category || 'PROFESSIONAL',
        format: payload.format || 'LIVE',
        status: payload.status || 'DRAFT',
        level: payload.level || '全员',
        durationHours: num(payload.durationHours, 4),
        instructorId: payload.instructorId || '',
        instructorName: payload.instructorName || instructor?.name || '',
        departmentName: payload.departmentName || instructor?.departmentName || '',
        objectives: Array.isArray(payload.objectives) ? payload.objectives : [],
        description: (payload.description || '').trim(),
        enrolledCount: 0,
        completionRate: 0,
        rating: 0,
        publishedAt: payload.status === 'PUBLISHED' ? dateKey(new Date()) : '',
        updatedAt: dateKey(new Date()),
        materials: []
      }
      state.courses.unshift(course)
      return clone(course)
    }

    const courseMatch = pathname.match(new RegExp(`^${PREFIX}/courses/([^/]+)$`))
    if (courseMatch && verb === 'GET') {
      const course = courseById(courseMatch[1])
      if (!course) {
        throw fail(404, 'FL200404', '课程不存在')
      }
      return clone(course)
    }

    if (pathname === `${PREFIX}/instructors` && verb === 'GET') {
      let items = [...state.instructors]
      if (query.type && query.type !== 'ALL') {
        items = items.filter(item => item.type === query.type)
      }
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        items = items.filter(item => `${item.name} ${item.title} ${item.expertise.join(' ')}`.toLowerCase().includes(keyword))
      }
      items.sort((a, b) => b.rating - a.rating)
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: state.instructors.length,
          internal: state.instructors.filter(item => item.type === 'INTERNAL').length,
          external: state.instructors.filter(item => item.type === 'EXTERNAL').length,
          avgRating: state.instructors.length
            ? round1(state.instructors.reduce((sum, item) => sum + num(item.rating), 0) / state.instructors.length)
            : 0,
          sessions: state.instructors.reduce((sum, item) => sum + num(item.sessionCount), 0)
        }
      }
    }

    if (pathname === `${PREFIX}/instructors` && verb === 'POST') {
      if (!(payload.name || '').trim()) {
        throw fail(400, 'FL200400', '请填写讲师姓名')
      }
      if (!(payload.title || '').trim()) {
        throw fail(400, 'FL200400', '请填写讲师职称或专长')
      }
      const instructor = {
        id: nextId('ins'),
        name: payload.name.trim(),
        type: payload.type || 'INTERNAL',
        title: payload.title.trim(),
        departmentName: payload.departmentName || '内部讲师池',
        expertise: Array.isArray(payload.expertise)
          ? payload.expertise.filter(Boolean)
          : String(payload.expertise || '').split(/[,，\s]+/).filter(Boolean),
        courseCount: 0,
        sessionCount: 0,
        rating: 0,
        phone: payload.phone || '',
        email: payload.email || '',
        status: 'ACTIVE',
        joinedAt: dateKey(new Date()),
        bio: (payload.bio || '').trim()
      }
      state.instructors.push(instructor)
      return clone(instructor)
    }

    if (pathname === `${PREFIX}/plans` && verb === 'GET') {
      let items = [...state.plans]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.year && query.year !== 'ALL') {
        items = items.filter(item => String(item.year) === String(query.year))
      }
      items.sort((a, b) => (a.updatedAt < b.updatedAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: state.plans.length,
          pending: state.plans.filter(item => item.status === 'PENDING').length,
          approved: state.plans.filter(item => item.status === 'APPROVED').length,
          budget: state.plans.reduce((sum, item) => sum + num(item.budget), 0),
          usedBudget: state.plans.reduce((sum, item) => sum + num(item.usedBudget), 0)
        }
      }
    }

    if (pathname === `${PREFIX}/plans` && verb === 'POST') {
      if (!(payload.name || '').trim()) {
        throw fail(400, 'FL200400', '请填写培训计划名称')
      }
      if (num(payload.budget) <= 0) {
        throw fail(400, 'FL200400', '请填写大于 0 的培训预算')
      }
      const plan = {
        id: nextId('plan'),
        code: payload.code || `TR-PLAN-${new Date().getFullYear()}-${String(state.plans.length + 1).padStart(2, '0')}`,
        name: payload.name.trim(),
        year: num(payload.year, new Date().getFullYear()),
        departmentId: payload.departmentId || '',
        departmentName: payload.departmentName || '集团总部',
        ownerName: payload.ownerName || CURRENT_EMPLOYEE.name,
        status: 'DRAFT',
        budget: num(payload.budget),
        usedBudget: 0,
        committedBudget: 0,
        courseCount: Array.isArray(payload.courses) ? payload.courses.length : 0,
        participantTarget: num(payload.participantTarget, 0),
        participantActual: 0,
        startDate: payload.startDate || dateKey(new Date()),
        endDate: payload.endDate || '',
        approvalComment: '',
        submittedAt: '',
        approvedAt: '',
        updatedAt: dateKey(new Date()),
        courses: Array.isArray(payload.courses) ? payload.courses : []
      }
      state.plans.unshift(plan)
      return clone(plan)
    }

    const planActionMatch = pathname.match(new RegExp(`^${PREFIX}/plans/([^/]+)/(submit|approve|reject)$`))
    if (planActionMatch && verb === 'POST') {
      const plan = planById(planActionMatch[1])
      if (!plan) {
        throw fail(404, 'FL200404', '培训计划不存在')
      }
      const action = planActionMatch[2]
      if (action === 'submit') {
        if (!['DRAFT', 'REJECTED'].includes(plan.status)) {
          throw fail(409, 'FL200409', '当前状态不可提交审批')
        }
        plan.status = 'PENDING'
        plan.submittedAt = dateTimeText(new Date())
        plan.approvalComment = ''
      } else if (action === 'approve') {
        if (plan.status !== 'PENDING') {
          throw fail(409, 'FL200409', '仅审批中的计划可通过')
        }
        plan.status = 'APPROVED'
        plan.approvedAt = dateTimeText(new Date())
        plan.approvalComment = (payload.comment || '预算与课程结构符合年度培训规划。').trim()
      } else {
        if (plan.status !== 'PENDING') {
          throw fail(409, 'FL200409', '仅审批中的计划可驳回')
        }
        if (!(payload.comment || '').trim()) {
          throw fail(400, 'FL200400', '请填写驳回原因')
        }
        plan.status = 'REJECTED'
        plan.approvedAt = ''
        plan.approvalComment = payload.comment.trim()
      }
      plan.updatedAt = dateKey(new Date())
      return clone(plan)
    }

    if (pathname === `${PREFIX}/enrollments` && verb === 'GET') {
      let items = [...state.enrollments]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.courseId) {
        items = items.filter(item => item.courseId === query.courseId)
      }
      if (query.mine === '1' || query.mine === 'true') {
        items = items.filter(item => item.employeeId === CURRENT_EMPLOYEE.id)
      }
      items.sort((a, b) => (a.appliedAt < b.appliedAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: state.enrollments.length,
          pending: state.enrollments.filter(item => item.status === 'PENDING').length,
          approved: state.enrollments.filter(item => item.status === 'APPROVED').length,
          completed: state.enrollments.filter(item => item.status === 'COMPLETED').length,
          rejected: state.enrollments.filter(item => item.status === 'REJECTED').length
        }
      }
    }

    if (pathname === `${PREFIX}/enrollments` && verb === 'POST') {
      const course = courseById(payload.courseId)
      if (!course) {
        throw fail(400, 'FL200400', '请选择课程')
      }
      const session = payload.sessionId ? sessionById(payload.sessionId) : null
      if (payload.sessionId && !session) {
        throw fail(400, 'FL200400', '班次不存在')
      }
      if (session && session.enrolled >= session.capacity) {
        throw fail(409, 'FL200409', '该班次名额已满，请选择其他班次')
      }
      const employeeId = payload.employeeId || CURRENT_EMPLOYEE.id
      const duplicated = state.enrollments.find(item =>
        item.employeeId === employeeId
        && item.courseId === course.id
        && item.sessionId === (payload.sessionId || '')
        && !['CANCELED', 'REJECTED'].includes(item.status))
      if (duplicated) {
        throw fail(409, 'FL200409', '该员工已报名此课程班次，请勿重复提交')
      }
      const enrollment = {
        id: nextId('enr'),
        employeeId,
        employeeName: payload.employeeName || (employeeId === CURRENT_EMPLOYEE.id ? CURRENT_EMPLOYEE.name : employeeId),
        departmentName: payload.departmentName || CURRENT_EMPLOYEE.departmentName,
        courseId: course.id,
        courseTitle: course.title,
        sessionId: session?.id || '',
        sessionName: session ? `${session.startAt.slice(5, 10)} ${course.title}班次` : '待排课',
        type: payload.type || 'SELF',
        status: 'PENDING',
        appliedAt: dateTimeText(new Date()),
        approverName: '',
        approvedAt: '',
        comment: '',
        creditHours: num(course.durationHours)
      }
      state.enrollments.unshift(enrollment)
      return clone(enrollment)
    }

    const enrollmentActionMatch = pathname.match(new RegExp(`^${PREFIX}/enrollments/([^/]+)/(approve|reject)$`))
    if (enrollmentActionMatch && verb === 'POST') {
      const enrollment = enrollmentById(enrollmentActionMatch[1])
      if (!enrollment) {
        throw fail(404, 'FL200404', '报名记录不存在')
      }
      if (enrollment.status !== 'PENDING') {
        throw fail(409, 'FL200409', '仅待审批的报名可通过或驳回')
      }
      const action = enrollmentActionMatch[2]
      if (action === 'approve') {
        const session = enrollment.sessionId ? sessionById(enrollment.sessionId) : null
        if (session && session.enrolled >= session.capacity) {
          throw fail(409, 'FL200409', '该班次名额已满，无法通过报名')
        }
        if (session) {
          session.enrolled += 1
        }
        enrollment.status = 'APPROVED'
        enrollment.approverName = payload.approverName || '周琳'
        enrollment.approvedAt = dateTimeText(new Date())
        enrollment.comment = (payload.comment || '报名信息符合课程要求，已通过。').trim()
      } else {
        if (!(payload.comment || '').trim()) {
          throw fail(400, 'FL200400', '请填写驳回原因')
        }
        enrollment.status = 'REJECTED'
        enrollment.approverName = payload.approverName || '周琳'
        enrollment.approvedAt = dateTimeText(new Date())
        enrollment.comment = payload.comment.trim()
      }
      return clone(enrollment)
    }

    if (pathname === `${PREFIX}/sessions` && verb === 'GET') {
      let items = [...state.sessions]
      if (query.courseId) {
        items = items.filter(item => item.courseId === query.courseId)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.startAt < b.startAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: state.sessions.length,
          planned: state.sessions.filter(item => item.status === 'PLANNED').length,
          ongoing: state.sessions.filter(item => item.status === 'ONGOING').length,
          finished: state.sessions.filter(item => item.status === 'FINISHED').length,
          seats: state.sessions.reduce((sum, item) => sum + num(item.capacity), 0),
          enrolled: state.sessions.reduce((sum, item) => sum + num(item.enrolled), 0)
        }
      }
    }

    if (pathname === `${PREFIX}/sessions` && verb === 'POST') {
      const course = courseById(payload.courseId)
      if (!course) {
        throw fail(400, 'FL200400', '请选择课程')
      }
      if (!payload.startAt || !payload.endAt) {
        throw fail(400, 'FL200400', '请填写开始与结束时间')
      }
      if (String(payload.endAt) <= String(payload.startAt)) {
        throw fail(400, 'FL200400', '结束时间需晚于开始时间')
      }
      if (num(payload.capacity) <= 0) {
        throw fail(400, 'FL200400', '请填写大于 0 的班次人数上限')
      }
      const session = {
        id: nextId('ses'),
        code: `TR-SES-${String(state.sessions.length + 1).padStart(4, '0')}`,
        courseId: course.id,
        courseTitle: course.title,
        startAt: String(payload.startAt),
        endAt: String(payload.endAt),
        location: payload.location || '待定',
        instructorName: payload.instructorName || course.instructorName,
        capacity: num(payload.capacity),
        enrolled: 0,
        status: 'PLANNED',
        mode: payload.mode || course.format,
        note: (payload.note || '').trim()
      }
      state.sessions.unshift(session)
      return clone(session)
    }

    if (pathname === `${PREFIX}/checkins` && verb === 'GET') {
      let items = [...state.checkins]
      if (query.sessionId) {
        items = items.filter(item => item.sessionId === query.sessionId)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.checkinAt < b.checkinAt ? 1 : -1))
      const hours = items.reduce((sum, item) => sum + num(item.hours), 0)
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: items.length,
          signed: items.filter(item => item.status === 'SIGNED').length,
          late: items.filter(item => item.status === 'LATE').length,
          absent: items.filter(item => item.status === 'ABSENT').length,
          pending: items.filter(item => item.status === 'PENDING').length,
          hours: round1(hours)
        }
      }
    }

    const checkinMatch = pathname.match(new RegExp(`^${PREFIX}/checkins/([^/]+)/checkin$`))
    if (checkinMatch && verb === 'POST') {
      const checkin = state.checkins.find(item => item.id === checkinMatch[1])
      if (!checkin) {
        throw fail(404, 'FL200404', '签到记录不存在')
      }
      if (checkin.status === 'SIGNED') {
        throw fail(409, 'FL200409', '该学员已签到')
      }
      const method = payload.method || '扫码签到'
      checkin.status = payload.late ? 'LATE' : 'SIGNED'
      checkin.method = method
      checkin.checkinAt = dateTimeText(new Date())
      checkin.hours = num(payload.hours, checkin.hours || 4)
      checkin.verified = method !== '手动补录'
      return clone(checkin)
    }

    if (pathname === `${PREFIX}/exams` && verb === 'GET') {
      let items = [...state.exams]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.updatedAt < b.updatedAt ? 1 : -1))
      return {
        items: clone(items.map(item => ({ ...item, questions: undefined }))),
        total: items.length,
        summary: {
          total: state.exams.length,
          published: state.exams.filter(item => item.status === 'PUBLISHED').length,
          draft: state.exams.filter(item => item.status === 'DRAFT').length,
          questions: state.exams.reduce((sum, item) => sum + num(item.questionCount), 0),
          avgPassRate: state.exams.filter(item => item.participants > 0).length
            ? round1(state.exams.filter(item => item.participants > 0)
              .reduce((sum, item) => sum + num(item.passRate), 0)
              / state.exams.filter(item => item.participants > 0).length)
            : 0
        }
      }
    }

    const questionMatch = pathname.match(new RegExp(`^${PREFIX}/exams/([^/]+)/questions$`))
    if (questionMatch && verb === 'GET') {
      const exam = examById(questionMatch[1])
      if (!exam) {
        throw fail(404, 'FL200404', '考试不存在')
      }
      return {
        exam: clone({ ...exam, questions: undefined }),
        items: clone(exam.questions || []),
        total: (exam.questions || []).length
      }
    }

    if (questionMatch && verb === 'POST') {
      const exam = examById(questionMatch[1])
      if (!exam) {
        throw fail(404, 'FL200404', '考试不存在')
      }
      if (!(payload.stem || '').trim()) {
        throw fail(400, 'FL200400', '请填写题干')
      }
      if (!payload.answer) {
        throw fail(400, 'FL200400', '请设置正确答案')
      }
      const options = Array.isArray(payload.options)
        ? payload.options
        : ['A', 'B', 'C', 'D'].map(key => ({ key, text: '' }))
      const question = {
        id: nextId('q'),
        type: payload.type || 'SINGLE',
        stem: payload.stem.trim(),
        options,
        answer: payload.answer,
        score: num(payload.score, 5),
        analysis: (payload.analysis || '').trim()
      }
      exam.questions = [...(exam.questions || []), question]
      exam.questionCount = exam.questions.length
      exam.updatedAt = dateKey(new Date())
      return clone(question)
    }

    if (pathname === `${PREFIX}/certificates` && verb === 'GET') {
      let items = state.certificates.map(decorateCertificate)
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.expiring === '1' || query.expiring === 'true') {
        items = items.filter(item => item.status === 'EXPIRING' || item.status === 'EXPIRED')
      }
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        items = items.filter(item =>
          `${item.employeeName} ${item.certificateName} ${item.certificateNo}`.toLowerCase().includes(keyword))
      }
      items.sort((a, b) => (a.expireAt < b.expireAt ? -1 : 1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          total: items.length,
          valid: items.filter(item => item.status === 'VALID').length,
          expiring: items.filter(item => item.status === 'EXPIRING').length,
          expired: items.filter(item => item.status === 'EXPIRED').length,
          revoked: items.filter(item => item.status === 'REVOKED').length
        }
      }
    }

    const certificateActionMatch = pathname.match(new RegExp(`^${PREFIX}/certificates/([^/]+)/(renew|remind)$`))
    if (certificateActionMatch && verb === 'POST') {
      const certificate = state.certificates.find(item => item.id === certificateActionMatch[1])
      if (!certificate) {
        throw fail(404, 'FL200404', '证书不存在')
      }
      if (certificateActionMatch[2] === 'renew') {
        if (certificate.revoked) {
          throw fail(409, 'FL200409', '已吊销证书不可续期')
        }
        const base = certificate.expireAt && daysLeft(certificate.expireAt) >= 0
          ? certificate.expireAt
          : dateKey(new Date())
        certificate.expireAt = plusYears(base, 1)
        certificate.issuedAt = dateKey(new Date())
        certificate.remindedAt = ''
      } else {
        certificate.remindedAt = dateTimeText(new Date())
      }
      return clone(decorateCertificate(certificate))
    }

    if (pathname === `${PREFIX}/records` && verb === 'GET') {
      let items = [...state.records]
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        items = items.filter(item =>
          `${item.employeeName} ${item.departmentName}`.toLowerCase().includes(keyword))
      }
      const views = items.map(item => ({
        ...item,
        completionRate: item.requiredHours
          ? round1((item.completedHours / item.requiredHours) * 100)
          : 0,
        gapHours: round1(Math.max(0, num(item.requiredHours) - num(item.completedHours)))
      }))
      views.sort((a, b) => b.completedHours - a.completedHours)
      return {
        items: clone(views),
        total: views.length,
        summary: {
          employees: views.length,
          requiredHours: round1(views.reduce((sum, item) => sum + num(item.requiredHours), 0)),
          completedHours: round1(views.reduce((sum, item) => sum + num(item.completedHours), 0)),
          avgCompletion: views.length
            ? round1(views.reduce((sum, item) => sum + item.completionRate, 0) / views.length)
            : 0,
          courses: views.reduce((sum, item) => sum + num(item.courseCount), 0)
        }
      }
    }

    if (pathname === `${PREFIX}/compliance` && verb === 'GET') {
      let items = state.compliance.map(decorateCompliance)
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      return {
        items: clone(items),
        total: items.length,
        summary: {
          rules: items.length,
          employees: items.reduce((sum, item) => sum + num(item.totalEmployees), 0),
          completed: items.reduce((sum, item) => sum + num(item.completedEmployees), 0),
          overdue: items.reduce((sum, item) => sum + num(item.overdueEmployees), 0),
          avgRate: items.length
            ? round1(items.reduce((sum, item) => sum + item.completionRate, 0) / items.length)
            : 0
        }
      }
    }

    const complianceMatch = pathname.match(new RegExp(`^${PREFIX}/compliance/([^/]+)/remind$`))
    if (complianceMatch && verb === 'POST') {
      const rule = state.compliance.find(item => item.id === complianceMatch[1])
      if (!rule) {
        throw fail(404, 'FL200404', '合规规则不存在')
      }
      rule.lastRemindedAt = dateTimeText(new Date())
      return clone(decorateCompliance(rule))
    }

    throw fail(404, 'FL200404', `培训 mock 未实现该接口：${verb} ${pathname}`)
  }

  return {
    handle,
    handles: path => String(path).startsWith(PREFIX),
    state
  }
}

export const trainingMockTransport = createTrainingMockTransport()
