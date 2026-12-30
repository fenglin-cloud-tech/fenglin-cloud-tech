// 招聘与人才演示数据与本地传输层：与 /api/hcm/recruit/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + backend.js 适配

import {
  CANDIDATE_SOURCES,
  CHANNELS,
  INTERVIEW_TYPE_MAP,
  PIPELINE_STAGES,
  STAGE_MAP,
  nextStage,
  stageIndex
} from './constants'

const PREFIX = '/api/hcm/recruit'

const now = new Date()

function pad2(value) {
  return String(value).padStart(2, '0')
}

function dateKey(date = new Date()) {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

function addDays(date, amount) {
  const next = new Date(date.getTime())
  next.setDate(next.getDate() + amount)
  return next
}

function dateTimeText(date) {
  return `${dateKey(date)} ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

function clockText(date, hour, minute = 0) {
  const next = new Date(date.getTime())
  next.setHours(hour, minute, 0, 0)
  return dateTimeText(next)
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

function paginate(items, query) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || 20)
  const start = (page - 1) * size
  return {
    items: clone(items.slice(start, start + size)),
    total: items.length,
    page,
    size
  }
}

function createSeed() {
  const requisitions = [
    {
      id: 'req_1001',
      code: 'RR-2026-001',
      title: '高级前端工程师',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_fe',
      positionName: '前端工程师',
      headcount: 2,
      hired: 0,
      priority: 'HIGH',
      status: 'OPEN',
      owner: '徐婷',
      channel: '社会招聘',
      location: '上海',
      createdAt: '2026-11-18',
      targetDate: '2027-01-15',
      salaryRange: '28-42K · 14 薪',
      description: '负责统一工作台与人力微应用的前端架构演进，建设可复用的业务组件与微前端装载能力。',
      requirements: '5 年以上前端经验；精通 Vue 3 / TypeScript；有微前端或大型 SaaS 工作台经验优先。'
    },
    {
      id: 'req_1002',
      code: 'RR-2026-002',
      title: '后端工程师（平台方向）',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_be',
      positionName: '后端工程师',
      headcount: 1,
      hired: 1,
      priority: 'MEDIUM',
      status: 'OPEN',
      owner: '徐婷',
      channel: '社会招聘',
      location: '上海',
      createdAt: '2026-10-26',
      targetDate: '2026-12-31',
      salaryRange: '25-38K · 14 薪',
      description: '负责租户、权限与工作台聚合服务，保障中大型企业高并发场景下的稳定性。',
      requirements: '熟悉 Java / Spring Cloud；有 SaaS 多租户与等保三级项目经验优先。'
    },
    {
      id: 'req_1003',
      code: 'RR-2026-003',
      title: '产品经理（协同办公）',
      departmentId: 'd_rd_product',
      departmentName: '产品设计部',
      positionId: 'p_pd_pm',
      positionName: '产品经理',
      headcount: 1,
      hired: 0,
      priority: 'MEDIUM',
      status: 'OPEN',
      owner: '徐婷',
      channel: '内部竞聘',
      location: '上海',
      createdAt: '2026-11-30',
      targetDate: '2027-02-10',
      salaryRange: '24-36K · 14 薪',
      description: '负责协同办公产品的需求规划与版本节奏，串联公告、会议、文档与任务场景。',
      requirements: '3 年以上 B 端产品经验；具备复杂业务抽象与跨团队推动能力。'
    },
    {
      id: 'req_1004',
      code: 'RR-2026-004',
      title: '招聘专员',
      departmentId: 'd_hr',
      departmentName: '人力资源部',
      positionId: 'p_hr_rec',
      positionName: '招聘专员',
      headcount: 1,
      hired: 0,
      priority: 'LOW',
      status: 'PAUSED',
      owner: '周琳',
      channel: '社会招聘',
      location: '上海',
      createdAt: '2026-11-08',
      targetDate: '2027-01-31',
      salaryRange: '12-18K · 14 薪',
      description: '支持研发与产品线的社会招聘，维护候选人管道与面试体验。',
      requirements: '2 年以上互联网招聘经验；熟悉技术岗位画像与面试流程。'
    },
    {
      id: 'req_1005',
      code: 'RR-2026-005',
      title: '客户成功经理',
      departmentId: 'd_sales_ka',
      departmentName: '客户成功部',
      positionId: 'p_ka_mgr',
      positionName: '客户成功经理',
      headcount: 1,
      hired: 0,
      priority: 'HIGH',
      status: 'OPEN',
      owner: '徐婷',
      channel: '社会招聘',
      location: '杭州',
      createdAt: '2026-12-02',
      targetDate: '2027-01-20',
      salaryRange: '18-26K · 提成',
      description: '负责中大型客户的上线交付与续约经营，推动产品价值落地。',
      requirements: '3 年以上 B 端客户成功经验；具备方案表达与数据分析能力。'
    },
    {
      id: 'req_1006',
      code: 'RR-2026-006',
      title: '财务分析师',
      departmentId: 'd_fin',
      departmentName: '财务部',
      positionId: 'p_fin_acc',
      positionName: '会计',
      headcount: 1,
      hired: 0,
      priority: 'LOW',
      status: 'DRAFT',
      owner: '周琳',
      channel: '校园招聘',
      location: '上海',
      createdAt: '2026-12-10',
      targetDate: '2027-03-01',
      salaryRange: '14-20K · 14 薪',
      description: '支持经营分析与预算编制，完善财务共享中心的报表体系。',
      requirements: '财务、会计相关专业；熟悉合并报表与经营分析。'
    }
  ]

  const candidates = [
    {
      id: 'cand_2001',
      name: '林嘉',
      gender: '女',
      phone: '13900139001',
      email: 'linjia@example.com',
      years: 6,
      education: '本科',
      school: '同济大学',
      currentCompany: '某 SaaS 服务商',
      expectedSalary: '35K',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_fe',
      positionName: '前端工程师',
      stage: 'INTERVIEW',
      status: 'ACTIVE',
      source: '内推',
      owner: '徐婷',
      appliedAt: '2026-12-01',
      updatedAt: '2026-12-15',
      rating: 4.6,
      skills: ['Vue 3', 'TypeScript', '微前端', '性能优化'],
      resumeSummary: '6 年前端经验，主导过 3 个中后台工作台从 0 到 1 建设，熟悉微前端与设计体系落地。',
      note: '内推人：张三；技术初面评价较高，待主管面。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2002',
      name: '周凯',
      gender: '男',
      phone: '13900139002',
      email: 'zhoukai@example.com',
      years: 5,
      education: '硕士',
      school: '上海交通大学',
      currentCompany: '某云计算公司',
      expectedSalary: '38K',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_fe',
      positionName: '前端工程师',
      stage: 'SCREENING',
      status: 'ACTIVE',
      source: '猎头',
      owner: '徐婷',
      appliedAt: '2026-12-05',
      updatedAt: '2026-12-12',
      rating: 4.1,
      skills: ['React', 'Node.js', '低代码'],
      resumeSummary: '负责云端控制台前端架构，具备低代码平台与可视化搭建经验。',
      note: '期望薪资偏高，需确认职级空间。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2003',
      name: '许文',
      gender: '男',
      phone: '13900139003',
      email: 'xuwen@example.com',
      years: 7,
      education: '本科',
      school: '浙江大学',
      currentCompany: '某 ERP 厂商',
      expectedSalary: '40K',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_fe',
      positionName: '前端工程师',
      stage: 'OFFER',
      status: 'ACTIVE',
      source: '招聘平台',
      owner: '徐婷',
      appliedAt: '2026-11-22',
      updatedAt: '2026-12-16',
      rating: 4.8,
      skills: ['Vue 2/3', '工程化', '微前端', '团队管理'],
      resumeSummary: '7 年前端经验，带过 6 人团队，主导 ERP 前端中台与微前端改造。',
      note: '综合面通过，Offer 审批中。',
      convertedEmployeeId: '',
      offerId: 'off_4001'
    },
    {
      id: 'cand_2004',
      name: '陈曦',
      gender: '女',
      phone: '13900139004',
      email: 'chenxi@example.com',
      years: 4,
      education: '本科',
      school: '华东师范大学',
      currentCompany: '某在线教育公司',
      expectedSalary: '26K',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_fe',
      positionName: '前端工程师',
      stage: 'NEW',
      status: 'ACTIVE',
      source: '招聘官网',
      owner: '徐婷',
      appliedAt: '2026-12-14',
      updatedAt: '2026-12-14',
      rating: 3.8,
      skills: ['Vue 2', '小程序'],
      resumeSummary: '4 年前端经验，负责课程中台与小程序端开发。',
      note: '待简历初筛。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2005',
      name: '邓宇',
      gender: '男',
      phone: '13900139005',
      email: 'dengyu@example.com',
      years: 8,
      education: '硕士',
      school: '复旦大学',
      currentCompany: '某金融科技公司',
      expectedSalary: '40K',
      requisitionId: 'req_1002',
      requisitionTitle: '后端工程师（平台方向）',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_be',
      positionName: '后端工程师',
      stage: 'ONBOARD',
      status: 'ACTIVE',
      source: '猎头',
      owner: '徐婷',
      appliedAt: '2026-11-10',
      updatedAt: '2026-12-15',
      rating: 4.7,
      skills: ['Java', 'Spring Cloud', '多租户', '等保三级'],
      resumeSummary: '8 年后端经验，主导金融级多租户平台与权限体系建设。',
      note: 'Offer 已接受，预计 12 月 22 日入职。',
      convertedEmployeeId: '',
      offerId: 'off_4002'
    },
    {
      id: 'cand_2006',
      name: '宋楠',
      gender: '女',
      phone: '13900139006',
      email: 'songnan@example.com',
      years: 5,
      education: '本科',
      school: '武汉大学',
      currentCompany: '某协同办公厂商',
      expectedSalary: '30K',
      requisitionId: 'req_1003',
      requisitionTitle: '产品经理（协同办公）',
      departmentId: 'd_rd_product',
      departmentName: '产品设计部',
      positionId: 'p_pd_pm',
      positionName: '产品经理',
      stage: 'INTERVIEW',
      status: 'ACTIVE',
      source: '内推',
      owner: '徐婷',
      appliedAt: '2026-12-03',
      updatedAt: '2026-12-14',
      rating: 4.3,
      skills: ['B 端产品', '协同办公', '需求分析'],
      resumeSummary: '5 年 B 端产品经验，负责文档与会议产品线。',
      note: '一面通过，待 HR 面。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2007',
      name: '唐悦',
      gender: '女',
      phone: '13900139007',
      email: 'tangyue@example.com',
      years: 3,
      education: '本科',
      school: '南京大学',
      currentCompany: '某电商公司',
      expectedSalary: '22K',
      requisitionId: 'req_1003',
      requisitionTitle: '产品经理（协同办公）',
      departmentId: 'd_rd_product',
      departmentName: '产品设计部',
      positionId: 'p_pd_pm',
      positionName: '产品经理',
      stage: 'NEW',
      status: 'ACTIVE',
      source: '招聘平台',
      owner: '徐婷',
      appliedAt: '2026-12-13',
      updatedAt: '2026-12-13',
      rating: 3.9,
      skills: ['电商后台', '数据分析'],
      resumeSummary: '3 年电商后台产品经验，主导订单与履约模块。',
      note: '待初筛。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2008',
      name: '冯佳',
      gender: '女',
      phone: '13900139008',
      email: 'fengjia@example.com',
      years: 4,
      education: '本科',
      school: '苏州大学',
      currentCompany: '某招聘平台',
      expectedSalary: '16K',
      requisitionId: 'req_1004',
      requisitionTitle: '招聘专员',
      departmentId: 'd_hr',
      departmentName: '人力资源部',
      positionId: 'p_hr_rec',
      positionName: '招聘专员',
      stage: 'SCREENING',
      status: 'ACTIVE',
      source: '招聘官网',
      owner: '周琳',
      appliedAt: '2026-12-08',
      updatedAt: '2026-12-09',
      rating: 4.0,
      skills: ['技术招聘', '雇主品牌', '面试运营'],
      resumeSummary: '4 年互联网招聘经验，负责研发岗位全流程交付。',
      note: '需求暂停中，候选人保持跟进。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2009',
      name: '罗成',
      gender: '男',
      phone: '13900139009',
      email: 'luocheng@example.com',
      years: 5,
      education: '本科',
      school: '厦门大学',
      currentCompany: '某财税 SaaS 公司',
      expectedSalary: '28K',
      requisitionId: 'req_1005',
      requisitionTitle: '客户成功经理',
      departmentId: 'd_sales_ka',
      departmentName: '客户成功部',
      positionId: 'p_ka_mgr',
      positionName: '客户成功经理',
      stage: 'INTERVIEW',
      status: 'ACTIVE',
      source: '猎头',
      owner: '徐婷',
      appliedAt: '2026-12-06',
      updatedAt: '2026-12-16',
      rating: 4.4,
      skills: ['大客户经营', '续约管理', '方案交付'],
      resumeSummary: '5 年 B 端客户成功经验，服务过 30+ 中大型客户。',
      note: '二面安排在本周。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2010',
      name: '蒋琳',
      gender: '女',
      phone: '13900139010',
      email: 'jianglin@example.com',
      years: 6,
      education: '硕士',
      school: '中山大学',
      currentCompany: '某咨询公司',
      expectedSalary: '32K',
      requisitionId: 'req_1005',
      requisitionTitle: '客户成功经理',
      departmentId: 'd_sales_ka',
      departmentName: '客户成功部',
      positionId: 'p_ka_mgr',
      positionName: '客户成功经理',
      stage: 'NEW',
      status: 'ACTIVE',
      source: '内推',
      owner: '徐婷',
      appliedAt: '2026-12-15',
      updatedAt: '2026-12-15',
      rating: 4.2,
      skills: ['咨询', '客户经营', '数据分析'],
      resumeSummary: '6 年管理咨询经验，聚焦企业数字化与客户成功体系。',
      note: '跨行业候选人，待评估。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2011',
      name: '韩雪',
      gender: '女',
      phone: '13900139011',
      email: 'hanxue@example.com',
      years: 2,
      education: '本科',
      school: '上海财经大学',
      currentCompany: '某会计师事务所',
      expectedSalary: '15K',
      requisitionId: 'req_1006',
      requisitionTitle: '财务分析师',
      departmentId: 'd_fin',
      departmentName: '财务部',
      positionId: 'p_fin_acc',
      positionName: '会计',
      stage: 'NEW',
      status: 'ACTIVE',
      source: '校园招聘',
      owner: '周琳',
      appliedAt: '2026-12-11',
      updatedAt: '2026-12-11',
      rating: 3.6,
      skills: ['财务报表', 'Excel', '审计'],
      resumeSummary: '2 年审计经验，熟悉合并报表与内控流程。',
      note: '需求仍为草稿，储备候选人。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2012',
      name: '曹阳',
      gender: '男',
      phone: '13900139012',
      email: 'caoyang@example.com',
      years: 3,
      education: '本科',
      school: '北京邮电大学',
      currentCompany: '某 ToB 创业公司',
      expectedSalary: '24K',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_fe',
      positionName: '前端工程师',
      stage: 'SCREENING',
      status: 'REJECTED',
      source: '招聘平台',
      owner: '徐婷',
      appliedAt: '2026-11-28',
      updatedAt: '2026-12-04',
      rating: 2.8,
      skills: ['Vue 2', 'jQuery'],
      resumeSummary: '3 年前端经验，技术栈偏传统。',
      note: '简历与岗位要求差距较大，已淘汰。',
      convertedEmployeeId: '',
      offerId: ''
    },
    {
      id: 'cand_2013',
      name: '沈一',
      gender: '男',
      phone: '13900139013',
      email: 'shenyi@example.com',
      years: 5,
      education: '硕士',
      school: '电子科技大学',
      currentCompany: '某安全厂商',
      expectedSalary: '34K',
      requisitionId: 'req_1002',
      requisitionTitle: '后端工程师（平台方向）',
      departmentId: 'd_rd_platform',
      departmentName: '平台研发部',
      positionId: 'p_pf_be',
      positionName: '后端工程师',
      stage: 'HIRED',
      status: 'HIRED',
      source: '内推',
      owner: '徐婷',
      appliedAt: '2026-10-30',
      updatedAt: '2026-11-25',
      rating: 4.5,
      skills: ['Java', 'Kafka', '安全合规'],
      resumeSummary: '5 年后端经验，负责安全审计与数据合规平台。',
      note: '已于 11 月 25 日入职平台研发部。',
      convertedEmployeeId: 'emp_1030',
      offerId: 'off_4003'
    },
    {
      id: 'cand_2014',
      name: '袁媛',
      gender: '女',
      phone: '13900139014',
      email: 'yuanyuan@example.com',
      years: 4,
      education: '本科',
      school: '华南理工大学',
      currentCompany: '某 HR SaaS 公司',
      expectedSalary: '20K',
      requisitionId: 'req_1004',
      requisitionTitle: '招聘专员',
      departmentId: 'd_hr',
      departmentName: '人力资源部',
      positionId: 'p_hr_rec',
      positionName: '招聘专员',
      stage: 'OFFER',
      status: 'ACTIVE',
      source: '内推',
      owner: '周琳',
      appliedAt: '2026-11-26',
      updatedAt: '2026-12-15',
      rating: 4.3,
      skills: ['HR SaaS', '校园招聘', '面试官赋能'],
      resumeSummary: '4 年 HR SaaS 招聘经验，主导过校招与面试官培训。',
      note: 'Offer 已审批通过，待候选人确认。',
      convertedEmployeeId: '',
      offerId: 'off_4004'
    }
  ]

  const day = dateKey(now)
  const interviews = [
    {
      id: 'int_3001',
      candidateId: 'cand_2001',
      candidateName: '林嘉',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      round: 2,
      type: 'MANAGER',
      scheduledAt: clockText(addDays(now, 1), 14, 0),
      duration: 60,
      interviewer: '王敏',
      location: '上海总部 12F · 会议室 A',
      status: 'SCHEDULED',
      result: 'PENDING',
      feedback: null
    },
    {
      id: 'int_3002',
      candidateId: 'cand_2001',
      candidateName: '林嘉',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      round: 1,
      type: 'TECH',
      scheduledAt: clockText(addDays(now, -3), 10, 30),
      duration: 60,
      interviewer: '张三',
      location: '飞书会议',
      status: 'COMPLETED',
      result: 'PASS',
      feedback: {
        score: 4.5,
        strengths: '微前端拆分与性能优化经验扎实，对工作台场景理解到位。',
        concerns: '跨团队推动经验需要进一步确认。',
        conclusion: '建议进入主管面。',
        interviewer: '张三',
        submittedAt: clockText(addDays(now, -3), 16, 20)
      }
    },
    {
      id: 'int_3003',
      candidateId: 'cand_2003',
      candidateName: '许文',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      round: 3,
      type: 'FINAL',
      scheduledAt: clockText(addDays(now, -5), 15, 0),
      duration: 45,
      interviewer: '陈立',
      location: '上海总部 12F · 会议室 B',
      status: 'COMPLETED',
      result: 'PASS',
      feedback: {
        score: 4.8,
        strengths: '技术视野完整，具备团队管理与前端中台建设经验。',
        concerns: '薪资期望接近区间上限。',
        conclusion: '建议按 P6 发放 Offer。',
        interviewer: '陈立',
        submittedAt: clockText(addDays(now, -5), 17, 10)
      }
    },
    {
      id: 'int_3004',
      candidateId: 'cand_2006',
      candidateName: '宋楠',
      requisitionId: 'req_1003',
      requisitionTitle: '产品经理（协同办公）',
      round: 2,
      type: 'HR',
      scheduledAt: clockText(addDays(now, 2), 11, 0),
      duration: 45,
      interviewer: '周琳',
      location: '飞书会议',
      status: 'SCHEDULED',
      result: 'PENDING',
      feedback: null
    },
    {
      id: 'int_3005',
      candidateId: 'cand_2009',
      candidateName: '罗成',
      requisitionId: 'req_1005',
      requisitionTitle: '客户成功经理',
      round: 2,
      type: 'MANAGER',
      scheduledAt: clockText(addDays(now, 1), 10, 0),
      duration: 60,
      interviewer: '李思',
      location: '杭州分公司 · 会议室 3',
      status: 'SCHEDULED',
      result: 'PENDING',
      feedback: null
    },
    {
      id: 'int_3006',
      candidateId: 'cand_2014',
      candidateName: '袁媛',
      requisitionId: 'req_1004',
      requisitionTitle: '招聘专员',
      round: 1,
      type: 'TECH',
      scheduledAt: clockText(addDays(now, -8), 14, 0),
      duration: 45,
      interviewer: '徐婷',
      location: '上海总部 10F · 面试间',
      status: 'COMPLETED',
      result: 'PASS',
      feedback: {
        score: 4.2,
        strengths: '招聘流程运营经验完整，对研发岗位画像有实操。',
        concerns: '校招项目深度一般。',
        conclusion: '建议进入 HR 面。',
        interviewer: '徐婷',
        submittedAt: clockText(addDays(now, -8), 16, 0)
      }
    },
    {
      id: 'int_3007',
      candidateId: 'cand_2012',
      candidateName: '曹阳',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      round: 1,
      type: 'TECH',
      scheduledAt: clockText(addDays(now, -10), 10, 0),
      duration: 60,
      interviewer: '张三',
      location: '飞书会议',
      status: 'COMPLETED',
      result: 'FAIL',
      feedback: {
        score: 2.5,
        strengths: '沟通表达清晰。',
        concerns: '工程化与框架原理掌握不足，未达到岗位要求。',
        conclusion: '不通过。',
        interviewer: '张三',
        submittedAt: clockText(addDays(now, -10), 11, 30)
      }
    }
  ]

  const offers = [
    {
      id: 'off_4001',
      candidateId: 'cand_2003',
      candidateName: '许文',
      requisitionId: 'req_1001',
      requisitionTitle: '高级前端工程师',
      departmentName: '平台研发部',
      level: 'P6',
      salary: '36K · 14 薪',
      bonus: '3 个月',
      expectedOnboardDate: dateKey(addDays(now, 18)),
      status: 'PENDING_APPROVAL',
      createdBy: '徐婷',
      createdAt: clockText(addDays(now, -1), 17, 30),
      approver: '',
      approvedAt: '',
      comment: '',
      trail: [
        { action: '提交审批', operator: '徐婷', at: clockText(addDays(now, -1), 17, 30), comment: '综合面通过，按 P6 发放。' }
      ]
    },
    {
      id: 'off_4002',
      candidateId: 'cand_2005',
      candidateName: '邓宇',
      requisitionId: 'req_1002',
      requisitionTitle: '后端工程师（平台方向）',
      departmentName: '平台研发部',
      level: 'P7',
      salary: '40K · 14 薪',
      bonus: '4 个月',
      expectedOnboardDate: '2026-12-22',
      status: 'ACCEPTED',
      createdBy: '徐婷',
      createdAt: clockText(addDays(now, -12), 15, 0),
      approver: '周琳',
      approvedAt: clockText(addDays(now, -11), 10, 20),
      comment: '关键岗位，按 P7 审批通过。',
      trail: [
        { action: '提交审批', operator: '徐婷', at: clockText(addDays(now, -12), 15, 0), comment: '技术与管理能力匹配。' },
        { action: '审批通过', operator: '周琳', at: clockText(addDays(now, -11), 10, 20), comment: '关键岗位，按 P7 审批通过。' },
        { action: '候选人接受', operator: '邓宇', at: clockText(addDays(now, -9), 9, 10), comment: '已确认 12 月 22 日入职。' }
      ]
    },
    {
      id: 'off_4003',
      candidateId: 'cand_2013',
      candidateName: '沈一',
      requisitionId: 'req_1002',
      requisitionTitle: '后端工程师（平台方向）',
      departmentName: '平台研发部',
      level: 'P6',
      salary: '34K · 14 薪',
      bonus: '3 个月',
      expectedOnboardDate: '2026-11-25',
      status: 'ACCEPTED',
      createdBy: '徐婷',
      createdAt: clockText(addDays(now, -35), 14, 0),
      approver: '周琳',
      approvedAt: clockText(addDays(now, -34), 9, 40),
      comment: '安全合规背景符合平台需求。',
      trail: [
        { action: '提交审批', operator: '徐婷', at: clockText(addDays(now, -35), 14, 0), comment: '' },
        { action: '审批通过', operator: '周琳', at: clockText(addDays(now, -34), 9, 40), comment: '安全合规背景符合平台需求。' },
        { action: '候选人接受', operator: '沈一', at: clockText(addDays(now, -32), 18, 0), comment: '已入职。' }
      ]
    },
    {
      id: 'off_4004',
      candidateId: 'cand_2014',
      candidateName: '袁媛',
      requisitionId: 'req_1004',
      requisitionTitle: '招聘专员',
      departmentName: '人力资源部',
      level: 'P4',
      salary: '18K · 14 薪',
      bonus: '2 个月',
      expectedOnboardDate: dateKey(addDays(now, 12)),
      status: 'APPROVED',
      createdBy: '周琳',
      createdAt: clockText(addDays(now, -4), 16, 0),
      approver: '周远',
      approvedAt: clockText(addDays(now, -3), 11, 15),
      comment: '同意按 P4 录用。',
      trail: [
        { action: '提交审批', operator: '周琳', at: clockText(addDays(now, -4), 16, 0), comment: '面试评价优秀。' },
        { action: '审批通过', operator: '周远', at: clockText(addDays(now, -3), 11, 15), comment: '同意按 P4 录用。' }
      ]
    }
  ]

  return { requisitions, candidates, interviews, offers, seq: 0 }
}

export function createRecruitMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)

  function requisitionById(id) {
    return state.requisitions.find(item => item.id === id)
  }

  function candidateById(id) {
    return state.candidates.find(item => item.id === id)
  }

  function interviewsOf(candidateId) {
    return state.interviews.filter(item => item.candidateId === candidateId)
  }

  function offerOf(candidateId) {
    return state.offers.find(item => item.candidateId === candidateId) || null
  }

  function activeCandidates() {
    return state.candidates.filter(item => item.status !== 'REJECTED')
  }

  function stageCounts(items) {
    const counts = {}
    PIPELINE_STAGES.forEach(stage => {
      counts[stage.key] = items.filter(item => item.stage === stage.key && item.status !== 'REJECTED').length
    })
    return counts
  }

  function candidateView(candidate) {
    const requisition = requisitionById(candidate.requisitionId)
    return {
      ...candidate,
      requisitionTitle: requisition?.title || candidate.requisitionTitle,
      departmentName: requisition?.departmentName || candidate.departmentName,
      positionName: requisition?.positionName || candidate.positionName,
      offer: offerOf(candidate.id) ? clone(offerOf(candidate.id)) : null,
      interviewCount: interviewsOf(candidate.id).length,
      pendingFeedback: interviewsOf(candidate.id)
        .filter(item => item.status === 'COMPLETED' && item.result === 'PENDING').length,
      nextInterviewAt: interviewsOf(candidate.id)
        .filter(item => item.status === 'SCHEDULED')
        .sort((a, b) => (a.scheduledAt > b.scheduledAt ? 1 : -1))[0]?.scheduledAt || ''
    }
  }

  function requisitionView(requisition) {
    const candidates = activeCandidates().filter(item => item.requisitionId === requisition.id)
    return {
      ...requisition,
      inPipeline: candidates.length,
      offerCount: state.offers.filter(item => item.requisitionId === requisition.id).length,
      interviewCount: state.interviews.filter(item => item.requisitionId === requisition.id).length,
      stageCounts: stageCounts(candidates),
      updatedAt: candidates
        .map(item => item.updatedAt)
        .sort()
        .pop() || requisition.createdAt
    }
  }

  function nextRequisitionCode() {
    const year = now.getFullYear()
    const used = state.requisitions
      .filter(item => item.code.includes(String(year)))
      .map(item => Number(item.code.split('-').pop()) || 0)
    const serial = String(Math.max(0, ...used) + 1).padStart(3, '0')
    return `RR-${year}-${serial}`
  }

  function createRequisition(payload) {
    if (!(payload.title || '').trim()) {
      throw fail(400, 'FL100400', '请填写招聘岗位名称')
    }
    if (!payload.departmentId) {
      throw fail(400, 'FL100400', '请选择用人部门')
    }
    if (!Number(payload.headcount)) {
      throw fail(400, 'FL100400', '招聘人数需大于 0')
    }
    const item = {
      id: nextId('req'),
      code: payload.code || nextRequisitionCode(),
      title: payload.title.trim(),
      departmentId: payload.departmentId,
      departmentName: payload.departmentName || payload.departmentId,
      positionId: payload.positionId || '',
      positionName: payload.positionName || payload.title.trim(),
      headcount: Number(payload.headcount),
      hired: 0,
      priority: payload.priority || 'MEDIUM',
      status: payload.status || 'OPEN',
      owner: payload.owner || '徐婷',
      channel: payload.channel || '社会招聘',
      location: payload.location || '上海',
      createdAt: dateKey(now),
      targetDate: payload.targetDate || dateKey(addDays(now, 45)),
      salaryRange: payload.salaryRange || '面议',
      description: payload.description || '',
      requirements: payload.requirements || ''
    }
    state.requisitions.unshift(item)
    return clone(requisitionView(item))
  }

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}

    if (latency) {
      await new Promise(resolve => setTimeout(resolve, latency))
    }

    if (pathname === `${PREFIX}/meta` && verb === 'GET') {
      const seen = new Set()
      const departments = state.requisitions
        .filter(item => item.departmentId && !seen.has(item.departmentId))
        .map(item => {
          seen.add(item.departmentId)
          return { id: item.departmentId, name: item.departmentName }
        })
      return {
        departments,
        positions: state.requisitions.map(item => ({
          id: item.positionId || item.id,
          name: item.positionName,
          departmentId: item.departmentId
        })),
        stages: clone(PIPELINE_STAGES),
        sources: CANDIDATE_SOURCES,
        channels: CHANNELS
      }
    }

    if (pathname === `${PREFIX}/requisitions` && verb === 'GET') {
      let items = [...state.requisitions]
      const keyword = (query.keyword || '').trim().toLowerCase()
      if (keyword) {
        items = items.filter(item =>
          `${item.code} ${item.title} ${item.departmentName} ${item.owner}`
            .toLowerCase()
            .includes(keyword))
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.departmentId) {
        items = items.filter(item => item.departmentId === query.departmentId)
      }
      items.sort((a, b) => (a.createdAt < b.createdAt ? 1 : -1))
      const page = paginate(items, query)
      return {
        ...page,
        items: page.items.map(item => clone(requisitionView(item))),
        summary: {
          open: state.requisitions.filter(item => item.status === 'OPEN').length,
          paused: state.requisitions.filter(item => item.status === 'PAUSED').length,
          headcount: state.requisitions
            .filter(item => item.status !== 'CLOSED' && item.status !== 'DRAFT')
            .reduce((sum, item) => sum + item.headcount, 0),
          inPipeline: activeCandidates().length
        }
      }
    }

    if (pathname === `${PREFIX}/requisitions` && verb === 'POST') {
      return createRequisition(payload)
    }

    const reqMatch = pathname.match(new RegExp(`^${PREFIX}/requisitions/([^/]+)$`))
    if (reqMatch && verb === 'GET') {
      const requisition = requisitionById(reqMatch[1])
      if (!requisition) {
        throw fail(404, 'FL100404', '招聘需求不存在或已归档')
      }
      const candidates = activeCandidates()
        .filter(item => item.requisitionId === requisition.id)
        .map(candidateView)
      return {
        requisition: clone(requisitionView(requisition)),
        candidates,
        stageCounts: stageCounts(candidates),
        interviews: clone(state.interviews.filter(item => item.requisitionId === requisition.id)),
        offers: clone(state.offers.filter(item => item.requisitionId === requisition.id))
      }
    }

    if (reqMatch && verb === 'PUT') {
      const requisition = requisitionById(reqMatch[1])
      if (!requisition) {
        throw fail(404, 'FL100404', '招聘需求不存在或已归档')
      }
      if (payload.status && !['DRAFT', 'OPEN', 'PAUSED', 'CLOSED'].includes(payload.status)) {
        throw fail(400, 'FL100400', '招聘需求状态不合法')
      }
      ;['title', 'priority', 'status', 'owner', 'targetDate', 'salaryRange', 'description', 'requirements']
        .forEach(key => {
          if (payload[key] !== undefined) {
            requisition[key] = key === 'title' ? String(payload[key]).trim() : payload[key]
          }
        })
      if (payload.headcount !== undefined) {
        requisition.headcount = Number(payload.headcount) || requisition.headcount
      }
      return clone(requisitionView(requisition))
    }

    if (pathname === `${PREFIX}/candidates` && verb === 'GET') {
      let items = [...state.candidates]
      if (query.includeRejected !== '1') {
        items = items.filter(item => item.status !== 'REJECTED')
      }
      if (query.requisitionId) {
        items = items.filter(item => item.requisitionId === query.requisitionId)
      }
      if (query.stage && query.stage !== 'ALL') {
        items = items.filter(item => item.stage === query.stage)
      }
      if (query.keyword) {
        const keyword = query.keyword.trim().toLowerCase()
        items = items.filter(item =>
          `${item.name} ${item.phone} ${item.email} ${item.requisitionTitle}`
            .toLowerCase()
            .includes(keyword))
      }
      items.sort((a, b) => (a.updatedAt < b.updatedAt ? 1 : -1))
      const page = paginate(items, query)
      const all = state.candidates.filter(item => item.status !== 'REJECTED')
      return {
        ...page,
        items: page.items.map(item => clone(candidateView(item))),
        stageCounts: stageCounts(all),
        summary: {
          total: all.length,
          interview: all.filter(item => item.stage === 'INTERVIEW').length,
          offer: all.filter(item => item.stage === 'OFFER').length,
          onboard: all.filter(item => item.stage === 'ONBOARD').length
        }
      }
    }

    const candidateMatch = pathname.match(new RegExp(`^${PREFIX}/candidates/([^/]+)$`))
    if (candidateMatch && verb === 'GET') {
      const candidate = candidateById(candidateMatch[1])
      if (!candidate) {
        throw fail(404, 'FL100404', '候选人不存在或已归档')
      }
      const interviews = interviewsOf(candidate.id).sort((a, b) => (a.scheduledAt > b.scheduledAt ? 1 : -1))
      const timeline = [
        { at: candidate.appliedAt, title: `通过${candidate.source}投递简历`, operator: candidate.owner },
        ...interviews
          .filter(item => item.status === 'COMPLETED')
          .map(item => ({
            at: item.feedback?.submittedAt || item.scheduledAt,
            title: `第 ${item.round} 轮${INTERVIEW_TYPE_MAP[item.type] || '面试'}反馈已提交`,
            operator: item.interviewer
          })),
        ...(offerOf(candidate.id)
          ? [{ at: offerOf(candidate.id).createdAt, title: '发起 Offer 审批', operator: offerOf(candidate.id).createdBy }]
          : []),
        { at: `${candidate.updatedAt} 00:00`, title: `进入「${STAGE_MAP[candidate.stage]?.label || candidate.stage}」阶段`, operator: candidate.owner }
      ].sort((a, b) => (a.at < b.at ? 1 : -1))
      return {
        candidate: clone(candidateView(candidate)),
        interviews: clone(interviews),
        offer: offerOf(candidate.id) ? clone(offerOf(candidate.id)) : null,
        timeline
      }
    }

    const stageMatch = pathname.match(new RegExp(`^${PREFIX}/candidates/([^/]+)/stage$`))
    if (stageMatch && verb === 'POST') {
      const candidate = candidateById(stageMatch[1])
      if (!candidate) {
        throw fail(404, 'FL100404', '候选人不存在或已归档')
      }
      if (!STAGE_MAP[payload.stage]) {
        throw fail(400, 'FL100400', '目标阶段不合法')
      }
      if (payload.stage === 'HIRED' && !candidate.convertedEmployeeId) {
        throw fail(409, 'FL100409', '请先通过「转员工」完成入职建档')
      }
      candidate.stage = payload.stage
      candidate.status = payload.stage === 'HIRED' ? 'HIRED' : 'ACTIVE'
      candidate.updatedAt = dateKey(now)
      if (payload.note) {
        candidate.note = payload.note
      }
      return clone(candidateView(candidate))
    }

    const advanceMatch = pathname.match(new RegExp(`^${PREFIX}/candidates/([^/]+)/advance$`))
    if (advanceMatch && verb === 'POST') {
      const candidate = candidateById(advanceMatch[1])
      if (!candidate) {
        throw fail(404, 'FL100404', '候选人不存在或已归档')
      }
      const target = nextStage(candidate.stage)
      if (!target) {
        throw fail(409, 'FL100409', '候选人已处于最后阶段')
      }
      if (target === 'HIRED' && !candidate.convertedEmployeeId) {
        throw fail(409, 'FL100409', '请先通过「转员工」完成入职建档')
      }
      candidate.stage = target
      candidate.updatedAt = dateKey(now)
      return clone(candidateView(candidate))
    }

    const rejectMatch = pathname.match(new RegExp(`^${PREFIX}/candidates/([^/]+)/reject$`))
    if (rejectMatch && verb === 'POST') {
      const candidate = candidateById(rejectMatch[1])
      if (!candidate) {
        throw fail(404, 'FL100404', '候选人不存在或已归档')
      }
      if (!(payload.reason || '').trim()) {
        throw fail(400, 'FL100400', '请填写淘汰原因')
      }
      candidate.status = 'REJECTED'
      candidate.note = payload.reason.trim()
      candidate.updatedAt = dateKey(now)
      return clone(candidateView(candidate))
    }

    const restoreMatch = pathname.match(new RegExp(`^${PREFIX}/candidates/([^/]+)/restore$`))
    if (restoreMatch && verb === 'POST') {
      const candidate = candidateById(restoreMatch[1])
      if (!candidate) {
        throw fail(404, 'FL100404', '候选人不存在或已归档')
      }
      candidate.status = candidate.stage === 'HIRED' ? 'HIRED' : 'ACTIVE'
      candidate.updatedAt = dateKey(now)
      return clone(candidateView(candidate))
    }

    const convertMatch = pathname.match(new RegExp(`^${PREFIX}/candidates/([^/]+)/convert$`))
    if (convertMatch && verb === 'POST') {
      const candidate = candidateById(convertMatch[1])
      if (!candidate) {
        throw fail(404, 'FL100404', '候选人不存在或已归档')
      }
      if (candidate.convertedEmployeeId) {
        throw fail(409, 'FL100409', '该候选人已完成转员工')
      }
      candidate.convertedEmployeeId = payload.employeeId || nextId('emp')
      candidate.stage = 'HIRED'
      candidate.status = 'HIRED'
      candidate.updatedAt = dateKey(now)
      const requisition = requisitionById(candidate.requisitionId)
      if (requisition) {
        requisition.hired += 1
        if (requisition.hired >= requisition.headcount) {
          requisition.status = 'CLOSED'
        }
      }
      return clone(candidateView(candidate))
    }

    if (pathname === `${PREFIX}/interviews` && verb === 'GET') {
      let items = [...state.interviews]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.candidateId) {
        items = items.filter(item => item.candidateId === query.candidateId)
      }
      if (query.requisitionId) {
        items = items.filter(item => item.requisitionId === query.requisitionId)
      }
      items.sort((a, b) => (a.scheduledAt > b.scheduledAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          scheduled: items.filter(item => item.status === 'SCHEDULED').length,
          completed: items.filter(item => item.status === 'COMPLETED').length,
          pendingFeedback: items.filter(item => item.status === 'COMPLETED' && item.result === 'PENDING').length
        }
      }
    }

    if (pathname === `${PREFIX}/interviews` && verb === 'POST') {
      const candidate = candidateById(payload.candidateId)
      if (!candidate) {
        throw fail(400, 'FL100400', '请选择候选人')
      }
      if (!(payload.interviewer || '').trim()) {
        throw fail(400, 'FL100400', '请填写面试官')
      }
      if (!payload.scheduledAt) {
        throw fail(400, 'FL100400', '请选择面试时间')
      }
      const interview = {
        id: nextId('int'),
        candidateId: candidate.id,
        candidateName: candidate.name,
        requisitionId: candidate.requisitionId,
        requisitionTitle: candidate.requisitionTitle,
        round: Number(payload.round) || interviewsOf(candidate.id).length + 1,
        type: payload.type || 'TECH',
        scheduledAt: payload.scheduledAt,
        duration: Number(payload.duration) || 60,
        interviewer: payload.interviewer.trim(),
        location: payload.location || '飞书会议',
        status: 'SCHEDULED',
        result: 'PENDING',
        feedback: null
      }
      state.interviews.push(interview)
      if (stageIndex(candidate.stage) < stageIndex('INTERVIEW')) {
        candidate.stage = 'INTERVIEW'
      }
      candidate.updatedAt = dateKey(now)
      return clone(interview)
    }

    const feedbackMatch = pathname.match(new RegExp(`^${PREFIX}/interviews/([^/]+)/feedback$`))
    if (feedbackMatch && verb === 'POST') {
      const interview = state.interviews.find(item => item.id === feedbackMatch[1])
      if (!interview) {
        throw fail(404, 'FL100404', '面试安排不存在')
      }
      if (interview.status === 'CANCELED') {
        throw fail(409, 'FL100409', '已取消的面试不可提交反馈')
      }
      const score = Number(payload.score)
      if (!(score >= 1 && score <= 5)) {
        throw fail(400, 'FL100400', '面试评分需在 1-5 分之间')
      }
      if (!(payload.conclusion || '').trim()) {
        throw fail(400, 'FL100400', '请填写面试结论')
      }
      interview.status = 'COMPLETED'
      interview.result = payload.result || 'PENDING'
      interview.feedback = {
        score,
        strengths: (payload.strengths || '').trim(),
        concerns: (payload.concerns || '').trim(),
        conclusion: payload.conclusion.trim(),
        interviewer: payload.interviewer || interview.interviewer,
        submittedAt: dateTimeText(new Date())
      }
      const candidate = candidateById(interview.candidateId)
      if (candidate) {
        candidate.updatedAt = dateKey(now)
      }
      return clone(interview)
    }

    if (pathname === `${PREFIX}/offers` && verb === 'GET') {
      let items = [...state.offers]
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.requisitionId) {
        items = items.filter(item => item.requisitionId === query.requisitionId)
      }
      items.sort((a, b) => (a.createdAt < b.createdAt ? 1 : -1))
      return {
        items: clone(items),
        total: items.length,
        summary: {
          pending: items.filter(item => item.status === 'PENDING_APPROVAL').length,
          approved: items.filter(item => ['APPROVED', 'ACCEPTED'].includes(item.status)).length,
          rejected: items.filter(item => item.status === 'REJECTED').length
        }
      }
    }

    if (pathname === `${PREFIX}/offers` && verb === 'POST') {
      const candidate = candidateById(payload.candidateId)
      if (!candidate) {
        throw fail(400, 'FL100400', '请选择候选人')
      }
      if (offerOf(candidate.id)) {
        throw fail(409, 'FL100409', '该候选人已存在 Offer')
      }
      const offer = {
        id: nextId('off'),
        candidateId: candidate.id,
        candidateName: candidate.name,
        requisitionId: candidate.requisitionId,
        requisitionTitle: candidate.requisitionTitle,
        departmentName: candidate.departmentName,
        level: payload.level || 'P5',
        salary: payload.salary || candidate.expectedSalary || '面议',
        bonus: payload.bonus || '2 个月',
        expectedOnboardDate: payload.expectedOnboardDate || dateKey(addDays(now, 20)),
        status: 'PENDING_APPROVAL',
        createdBy: payload.createdBy || '徐婷',
        createdAt: dateTimeText(new Date()),
        approver: '',
        approvedAt: '',
        comment: '',
        trail: [
          {
            action: '提交审批',
            operator: payload.createdBy || '徐婷',
            at: dateTimeText(new Date()),
            comment: payload.comment || ''
          }
        ]
      }
      state.offers.unshift(offer)
      candidate.offerId = offer.id
      candidate.stage = 'OFFER'
      candidate.updatedAt = dateKey(now)
      return clone(offer)
    }

    const offerActionMatch = pathname.match(new RegExp(`^${PREFIX}/offers/([^/]+)/(approve|reject|accept)$`))
    if (offerActionMatch && verb === 'POST') {
      const offer = state.offers.find(item => item.id === offerActionMatch[1])
      if (!offer) {
        throw fail(404, 'FL100404', 'Offer 不存在')
      }
      const action = offerActionMatch[2]
      if (action === 'accept') {
        if (offer.status !== 'APPROVED') {
          throw fail(409, 'FL100409', '仅审批通过的 Offer 可确认接受')
        }
        offer.status = 'ACCEPTED'
        offer.trail.push({
          action: '候选人接受',
          operator: payload.operator || offer.candidateName,
          at: dateTimeText(new Date()),
          comment: payload.comment || ''
        })
        const candidate = candidateById(offer.candidateId)
        if (candidate) {
          candidate.stage = 'ONBOARD'
          candidate.updatedAt = dateKey(now)
        }
        return clone(offer)
      }
      if (offer.status !== 'PENDING_APPROVAL') {
        throw fail(409, 'FL100409', '该 Offer 已处理，请刷新后重试')
      }
      if (action === 'reject' && !(payload.comment || '').trim()) {
        throw fail(400, 'FL100400', '驳回时请填写原因')
      }
      offer.status = action === 'approve' ? 'APPROVED' : 'REJECTED'
      offer.approver = payload.approver || '周琳'
      offer.approvedAt = dateTimeText(new Date())
      offer.comment = (payload.comment || '').trim()
      offer.trail.push({
        action: action === 'approve' ? '审批通过' : '审批驳回',
        operator: offer.approver,
        at: offer.approvedAt,
        comment: offer.comment
      })
      const candidate = candidateById(offer.candidateId)
      if (candidate) {
        candidate.stage = action === 'approve' ? 'ONBOARD' : 'INTERVIEW'
        candidate.updatedAt = dateKey(now)
      }
      return clone(offer)
    }

    throw fail(404, 'FL100404', `招聘 mock 未实现该接口：${verb} ${pathname}`)
  }

  return {
    handle,
    handles: path => String(path).startsWith(PREFIX),
    state
  }
}

export const recruitMockTransport = createRecruitMockTransport()
