// 契约响应 → 视图模型映射测试：样例数据取自 ecosystem/contracts/openapi/hcm.yaml 的 training schema
import { describe, expect, it } from 'vitest'
import {
  certificateStatusOf,
  checkinStatusOf,
  complianceStatusOf,
  toAttendanceRequest,
  toCertificateList,
  toCertificateView,
  toCheckinList,
  toCheckinView,
  toComplianceList,
  toComplianceView,
  toCourseCategoryParam,
  toCourseDetail,
  toCoursePage,
  toCourseRequest,
  toCourseView,
  toEnrollmentList,
  toEnrollmentRequest,
  toEnrollmentStatusParam,
  toEnrollmentView,
  toExamView,
  toInstructorList,
  toInstructorRequest,
  toInstructorView,
  toMaterialView,
  toPlanList,
  toPlanRequest,
  toPlanStatusParam,
  toPlanStatusRequest,
  toPlanView,
  toQuestionList,
  toQuestionRequest,
  toQuestionView,
  toSessionList,
  toSessionRequest,
  toSessionStatusParam,
  toSessionStatusRequest,
  toSessionView,
  toTrainingRecordList
} from '../backend'
import { TRAINING_PERMISSIONS } from '../constants'

// ---------------------------------------------------------------- 契约样例

function courseRow(overrides = {}) {
  return {
    id: 'crs_1',
    courseNo: 'TRAIN-2026-001',
    title: '云原生安全开发规范',
    category: 'TECHNICAL',
    deliveryMode: 'ONLINE',
    provider: 'INTERNAL',
    creditHours: 8,
    compliance: true,
    status: 'PUBLISHED',
    description: '面向研发的安全必修课',
    targetAudience: 'P5-P7 研发',
    coverArticleId: 'art_1001',
    ownerEmployeeId: 'emp_1002',
    ownerName: '王敏',
    materialCount: 2,
    createdAt: '2026-11-02T09:30:00',
    ...overrides
  }
}

function planRow(overrides = {}) {
  return {
    id: 'plan_1',
    planNo: 'PLN-2026-01',
    name: '2026 研发中心培训计划',
    year: 2026,
    periodStart: '2026-01-01',
    periodEnd: '2026-12-31',
    departmentId: 'd_rd',
    departmentName: '研发中心',
    ownerEmployeeId: 'emp_1003',
    ownerName: '陈立',
    budgetAmount: 480000,
    usedAmount: 312000,
    currency: 'CNY',
    budgetUsageRate: 65,
    status: 'SUBMITTED',
    approvalComment: null,
    approvedBy: null,
    approvedAt: null,
    createdBy: 'emp_1003',
    createdAt: '2025-12-20T10:20:00',
    ...overrides
  }
}

function sessionRow(overrides = {}) {
  return {
    id: 'ses_1',
    sessionNo: 'TR-SES-0001',
    planId: 'plan_1',
    planNo: 'PLN-2026-01',
    courseId: 'crs_1',
    courseTitle: '云原生安全开发规范',
    instructorId: null,
    instructorName: '王敏',
    title: '安全开发规范第 4 期',
    startAt: '2026-12-10T09:00:00',
    endAt: '2026-12-10T12:00:00',
    location: '上海总部 3F 培训室 A',
    deliveryMode: 'ONLINE',
    capacity: 40,
    enrolledCount: 36,
    costAmount: 12000,
    status: 'OPEN',
    scheduleNote: '需在 12-20 前完成结业考试',
    createdBy: 'emp_1003',
    createdAt: '2026-11-20T10:00:00',
    ...overrides
  }
}

function enrollmentRow(overrides = {}) {
  return {
    id: 'enr_1',
    sessionId: 'ses_1',
    sessionNo: 'TR-SES-0001',
    employeeId: 'emp_1001',
    employeeName: '张三',
    status: 'PENDING',
    source: 'SELF',
    approvalComment: null,
    approvedBy: null,
    approvedAt: null,
    enrolledAt: '2026-11-26T10:12:00',
    createdAt: '2026-11-26T10:12:00',
    ...overrides
  }
}

function attendanceRow(overrides = {}) {
  return {
    id: 'atd_1',
    sessionId: 'ses_1',
    employeeId: 'emp_1001',
    employeeName: '张三',
    checkInAt: '2026-12-10T08:52:00',
    checkOutAt: '2026-12-10T12:02:00',
    status: 'PRESENT',
    earnedHours: 8,
    remark: '扫码签到',
    ...overrides
  }
}

function certificateRow(overrides = {}) {
  return {
    id: 'cert_1',
    certificateNo: 'SEC-2025-0186',
    employeeId: 'emp_1001',
    employeeName: '张三',
    courseId: 'crs_1',
    courseTitle: '云原生安全开发规范',
    sessionId: 'ses_1',
    attemptId: 'att_1',
    title: '信息安全意识认证',
    issuer: '集团信息安全委员会',
    issuedAt: '2025-12-30T00:00:00',
    expiresOn: '2026-12-30',
    status: 'ISSUED',
    reminderDays: 30,
    daysToExpire: 11,
    lastRemindedAt: '2026-12-12T09:00:00',
    ...overrides
  }
}

function recordRow(overrides = {}) {
  return {
    id: 'rec_1',
    employeeId: 'emp_1001',
    employeeName: '张三',
    courseId: 'crs_1',
    courseTitle: '云原生安全开发规范',
    sessionId: 'ses_1',
    planId: 'plan_1',
    completionStatus: 'COMPLETED',
    earnedHours: 8,
    finalScore: 92,
    passed: true,
    certificateId: 'cert_1',
    completedAt: '2026-12-10T12:00:00',
    ...overrides
  }
}

// ---------------------------------------------------------------- 课程

describe('课程映射', () => {
  it('契约课程字段派生课程视图模型', () => {
    const view = toCourseView(courseRow())

    expect(view.code).toBe('TRAIN-2026-001')
    expect(view.title).toBe('云原生安全开发规范')
    // 契约 TECHNICAL ↔ 视图 PROFESSIONAL；ONLINE ↔ LIVE
    expect(view.category).toBe('PROFESSIONAL')
    expect(view.format).toBe('LIVE')
    expect(view.durationHours).toBe(8)
    expect(view.level).toBe('P5-P7 研发')
    // 契约无讲师字段：课程负责人作为讲师列展示
    expect(view.instructorName).toBe('王敏')
    expect(view.instructorId).toBe('emp_1002')
    // 契约无报名人数/完成率/评分
    expect(view.enrolledCount).toBe(0)
    expect(view.completionRate).toBe(0)
    expect(view.rating).toBe(0)
    expect(view.publishedAt).toBe('2026-11-02')
    expect(view.updatedAt).toBe('2026-11-02')
  })

  it('课程列表页统计课件数量取 materialCount', () => {
    const page = toCoursePage({
      items: [courseRow(), courseRow({ id: 'crs_2', status: 'DRAFT', materialCount: 3 })],
      total: 2,
      page: 1,
      size: 20
    })

    expect(page.total).toBe(2)
    expect(page.summary.published).toBe(1)
    expect(page.summary.draft).toBe(1)
    expect(page.summary.materials).toBe(5)
  })

  it('课程详情展开 {course, materials} 并映射课件元数据', () => {
    const detail = toCourseDetail({
      course: courseRow(),
      materials: [
        {
          id: 'mat_1',
          title: '安全开发规范 V3.2.pdf',
          materialType: 'DOC',
          file: { fileName: '安全开发规范 V3.2.pdf', sizeBytes: 4823449 },
          durationMinutes: null,
          sortOrder: 1
        },
        { id: 'mat_2', title: '合规知识库', materialType: 'LINK', articleId: 'art_2001', sortOrder: 2 }
      ]
    })

    expect(detail.title).toBe('云原生安全开发规范')
    expect(detail.materials).toHaveLength(2)
    expect(detail.materials[0].name).toBe('安全开发规范 V3.2.pdf')
    expect(detail.materials[0].type).toBe('DOC')
    expect(detail.materials[0].size).toBe('4.6 MB')
    // 视图没有「外部链接」类型，LINK 按文档展示
    expect(detail.materials[1].type).toBe('DOC')
    expect(detail.materials[1].size).toBe('—')
  })

  it('新建课程请求补齐 courseNo 与枚举映射', () => {
    const body = toCourseRequest({
      title: '数据合规与隐私保护',
      category: 'COMPLIANCE',
      format: 'RECORDED',
      level: '全员',
      durationHours: 3,
      description: '合规必修'
    })

    expect(body.courseNo).toMatch(/^CRS-\d{6}-\d{3}$/)
    expect(body.category).toBe('COMPLIANCE')
    expect(body.deliveryMode).toBe('SELF_PACED')
    expect(body.creditHours).toBe(3)
    // COMPLIANCE 分类默认标记为合规必修
    expect(body.compliance).toBe(true)
    expect(body.targetAudience).toBe('全员')
  })

  it('课程分类查询参数把 PROFESSIONAL 换成契约 TECHNICAL', () => {
    expect(toCourseCategoryParam('PROFESSIONAL')).toBe('TECHNICAL')
    expect(toCourseCategoryParam('COMPLIANCE')).toBe('COMPLIANCE')
    expect(toCourseCategoryParam('ALL')).toBe('ALL')
  })
})

// ---------------------------------------------------------------- 讲师

describe('讲师映射', () => {
  it('契约讲师字段映射为讲师视图', () => {
    const view = toInstructorView({
      id: 'ins_1',
      instructorNo: 'INS-2026-001',
      name: '周启明',
      instructorType: 'EXTERNAL',
      employeeId: null,
      employeeName: null,
      organization: '启明管理咨询',
      title: '资深管理教练',
      mobile: '13900139021',
      email: 'zhouqm@partner.demo',
      expertise: '领导力、团队管理、行动学习',
      status: 'ACTIVE',
      createdAt: '2024-03-12T09:00:00'
    })

    expect(view.type).toBe('EXTERNAL')
    expect(view.departmentName).toBe('启明管理咨询')
    expect(view.expertise).toEqual(['领导力', '团队管理', '行动学习'])
    expect(view.phone).toBe('13900139021')
    expect(view.joinedAt).toBe('2024-03-12')
    // 契约无授课门数/场次/评分
    expect(view.courseCount).toBe(0)
    expect(view.rating).toBe(0)
  })

  it('讲师清单统计内外部数量', () => {
    const list = toInstructorList([
      { id: 'ins_1', name: '王敏', instructorType: 'INTERNAL' },
      { id: 'ins_2', name: '周启明', instructorType: 'EXTERNAL' }
    ])

    expect(list.summary.total).toBe(2)
    expect(list.summary.internal).toBe(1)
    expect(list.summary.external).toBe(1)
  })

  it('新增讲师请求补齐 instructorNo 并把专长拼成字符串', () => {
    const body = toInstructorRequest({
      name: '王敏',
      type: 'INTERNAL',
      employeeId: 'emp_1002',
      title: '平台研发部负责人',
      expertise: ['研发效能', '安全开发'],
      phone: '13800138002'
    })

    expect(body.instructorNo).toMatch(/^INS-\d{6}-\d{3}$/)
    expect(body.instructorType).toBe('INTERNAL')
    expect(body.expertise).toBe('研发效能、安全开发')
    expect(body.mobile).toBe('13800138002')
    expect(body.organization).toBeNull()
  })
})

// ---------------------------------------------------------------- 计划

describe('培训计划映射', () => {
  it('契约 SUBMITTED 映射为视图审批中 PENDING', () => {
    const view = toPlanView(planRow())

    expect(view.code).toBe('PLN-2026-01')
    expect(view.status).toBe('PENDING')
    expect(view.budget).toBe(480000)
    expect(view.usedBudget).toBe(312000)
    expect(view.startDate).toBe('2026-01-01')
    expect(view.endDate).toBe('2026-12-31')
    expect(view.departmentName).toBe('研发中心')
    expect(view.ownerName).toBe('陈立')
    // 契约无课程明细/参训人数
    expect(view.courseCount).toBe(0)
    expect(view.courses).toEqual([])
  })

  it('计划清单统计审批中与预算合计', () => {
    const list = toPlanList({
      items: [planRow(), planRow({ id: 'plan_2', status: 'APPROVED', budgetAmount: 1000, usedAmount: 500 })],
      total: 2
    })

    expect(list.total).toBe(2)
    expect(list.summary.pending).toBe(1)
    expect(list.summary.approved).toBe(1)
    expect(list.summary.budget).toBe(481000)
    expect(list.summary.usedBudget).toBe(312500)
  })

  it('新建计划请求补齐 planNo 与周期（年度首末日）', () => {
    const body = toPlanRequest({
      name: '2027 研发中心培训计划',
      year: 2027,
      departmentId: 'd_rd',
      budget: 120000
    })

    expect(body.planNo).toMatch(/^PLN-\d{6}-\d{3}$/)
    expect(body.periodStart).toBe('2027-01-01')
    expect(body.periodEnd).toBe('2027-12-31')
    expect(body.budgetAmount).toBe(120000)
    expect(body.currency).toBe('CNY')
  })

  it('新建计划请求保留表单起止日期', () => {
    const body = toPlanRequest({
      name: '2027 新员工培养计划',
      year: 2027,
      departmentId: 'd_hr',
      budgetAmount: 30000,
      startDate: '2027-03-01',
      endDate: '2027-09-30'
    })

    expect(body.periodStart).toBe('2027-03-01')
    expect(body.periodEnd).toBe('2027-09-30')
    expect(body.budgetAmount).toBe(30000)
  })

  it('计划状态动作收敛到 /plans/{id}/status', () => {
    expect(toPlanStatusRequest('PENDING', '提交审批')).toEqual({
      status: 'SUBMITTED',
      comment: '提交审批'
    })
    expect(toPlanStatusRequest('APPROVED', undefined)).toEqual({
      status: 'APPROVED',
      comment: null
    })
    expect(toPlanStatusRequest('REJECTED', '预算超限').status).toBe('REJECTED')
    expect(toPlanStatusParam('PENDING')).toBe('SUBMITTED')
    expect(toPlanStatusParam('ALL')).toBe('ALL')
  })
})

// ---------------------------------------------------------------- 班次

describe('班次映射', () => {
  it('契约 OPEN 映射为视图待开课，交付方式与报名数按视图口径', () => {
    const view = toSessionView(sessionRow())

    expect(view.code).toBe('TR-SES-0001')
    expect(view.courseTitle).toBe('云原生安全开发规范')
    expect(view.startAt).toBe('2026-12-10 09:00')
    expect(view.endAt).toBe('2026-12-10 12:00')
    expect(view.status).toBe('PLANNED')
    expect(view.mode).toBe('LIVE')
    expect(view.enrolled).toBe(36)
    expect(view.capacity).toBe(40)
    expect(view.note).toBe('需在 12-20 前完成结业考试')
  })

  it('契约 COMPLETED/CANCELLED 映射为视图已结束/已取消', () => {
    expect(toSessionView(sessionRow({ status: 'COMPLETED' })).status).toBe('FINISHED')
    expect(toSessionView(sessionRow({ status: 'CANCELLED' })).status).toBe('CANCELED')
    expect(toSessionView(sessionRow({ status: 'ONGOING' })).status).toBe('ONGOING')
    expect(toSessionView(sessionRow({ status: 'DRAFT' })).status).toBe('PLANNED')
  })

  it('班次清单统计座位与状态分布', () => {
    const list = toSessionList({
      items: [
        sessionRow(),
        sessionRow({ id: 'ses_2', status: 'COMPLETED', capacity: 20, enrolledCount: 18 })
      ]
    })

    expect(list.summary.total).toBe(2)
    expect(list.summary.planned).toBe(1)
    expect(list.summary.finished).toBe(1)
    expect(list.summary.seats).toBe(60)
    expect(list.summary.enrolled).toBe(54)
  })

  it('新建班次请求补齐 sessionNo、planId 与秒级时间', () => {
    const body = toSessionRequest({
      courseId: 'crs_1',
      startAt: '2026-12-24T14:00',
      endAt: '2026-12-24 16:00',
      location: '线上直播',
      capacity: 60,
      note: '直播链接开课前推送',
      mode: 'LIVE'
    }, { planId: 'plan_1', courseTitle: '云原生安全开发规范' })

    expect(body.sessionNo).toMatch(/^SES-\d{6}-\d{3}$/)
    expect(body.planId).toBe('plan_1')
    expect(body.title).toBe('云原生安全开发规范')
    expect(body.startAt).toBe('2026-12-24T14:00:00')
    expect(body.endAt).toBe('2026-12-24T16:00:00')
    expect(body.deliveryMode).toBe('ONLINE')
    expect(body.capacity).toBe(60)
    expect(body.scheduleNote).toBe('直播链接开课前推送')
  })

  it('班次状态动作映射到契约枚举', () => {
    expect(toSessionStatusRequest('PLANNED', '开放报名')).toEqual({
      status: 'OPEN',
      note: '开放报名'
    })
    expect(toSessionStatusRequest('FINISHED').status).toBe('COMPLETED')
    expect(toSessionStatusRequest('CANCELED').status).toBe('CANCELLED')
    expect(toSessionStatusParam('FINISHED')).toBe('COMPLETED')
    expect(toSessionStatusParam('PLANNED')).toBeUndefined()
  })
})

// ---------------------------------------------------------------- 报名

describe('报名映射', () => {
  const reference = {
    sessionsById: { ses_1: sessionRow() },
    coursesById: { crs_1: courseRow() }
  }

  it('契约报名按 sessionId 回填课程、班次与学时', () => {
    const view = toEnrollmentView(enrollmentRow(), {
      session: reference.sessionsById.ses_1,
      course: reference.coursesById.crs_1
    })

    expect(view.employeeName).toBe('张三')
    expect(view.courseId).toBe('crs_1')
    expect(view.courseTitle).toBe('云原生安全开发规范')
    expect(view.sessionId).toBe('ses_1')
    expect(view.sessionName).toBe('12-10 云原生安全开发规范')
    expect(view.type).toBe('SELF')
    expect(view.status).toBe('PENDING')
    expect(view.appliedAt).toBe('2026-11-26 10:12')
    expect(view.creditHours).toBe(8)
    // 契约只有审批人 id，无法反解姓名
    expect(view.approverName).toBe('')
    expect(view.departmentName).toBe('')
  })

  it('契约 CANCELLED 映射为视图 CANCELED', () => {
    expect(toEnrollmentView(enrollmentRow({ status: 'CANCELLED' })).status).toBe('CANCELED')
    expect(toEnrollmentStatusParam('CANCELED')).toBe('CANCELLED')
    expect(toEnrollmentStatusParam('ALL')).toBeUndefined()
  })

  it('报名清单按视图状态汇总', () => {
    const list = toEnrollmentList({
      items: [
        enrollmentRow(),
        enrollmentRow({ id: 'enr_2', status: 'APPROVED' }),
        enrollmentRow({ id: 'enr_3', status: 'REJECTED' }),
        enrollmentRow({ id: 'enr_4', status: 'COMPLETED' })
      ],
      total: 4
    }, reference)

    expect(list.summary).toMatchObject({
      total: 4,
      pending: 1,
      approved: 1,
      rejected: 1,
      completed: 1
    })
  })

  it('报名入参只保留 sessionId 与 employeeId', () => {
    expect(toEnrollmentRequest({ courseId: 'crs_1', sessionId: 'ses_1', type: 'SELF' }))
      .toEqual({ sessionId: 'ses_1', employeeId: null })
  })
})

// ---------------------------------------------------------------- 签到

describe('签到映射', () => {
  const sessionsById = { ses_1: sessionRow() }

  it('PRESENT 映射为已签到，学时取 earnedHours', () => {
    const view = toCheckinView(attendanceRow(), { session: sessionsById.ses_1 })

    expect(view.status).toBe('SIGNED')
    expect(view.checkinAt).toBe('2026-12-10 08:52')
    expect(view.hours).toBe(8)
    expect(view.method).toBe('扫码签到')
    expect(view.verified).toBe(true)
    expect(view.sessionName).toBe('12-10 云原生安全开发规范')
    expect(view.courseTitle).toBe('云原生安全开发规范')
  })

  it('LEAVE（请假）映射为待处理 PENDING，而不是缺勤', () => {
    expect(checkinStatusOf('LEAVE')).toBe('PENDING')
    expect(toCheckinView(attendanceRow({ status: 'LEAVE', earnedHours: 0 })).status).toBe('PENDING')
    expect(toCheckinView(attendanceRow({ status: 'ABSENT', earnedHours: 0 })).status).toBe('ABSENT')
    expect(toCheckinView(attendanceRow({ status: 'LATE' })).status).toBe('LATE')
  })

  it('签到清单汇总已签到/迟到/缺勤/待处理与总学时', () => {
    const list = toCheckinList([
      attendanceRow(),
      attendanceRow({ id: 'atd_2', status: 'LATE', earnedHours: 7 }),
      attendanceRow({ id: 'atd_3', status: 'ABSENT', earnedHours: 0 }),
      attendanceRow({ id: 'atd_4', status: 'LEAVE', earnedHours: 0 })
    ], sessionsById)

    expect(list.summary).toMatchObject({
      total: 4,
      signed: 1,
      late: 1,
      absent: 1,
      pending: 1,
      hours: 15
    })
  })

  it('签到入参映射为班次签到接口的请求体', () => {
    const body = toAttendanceRequest({
      employeeId: 'emp_1001',
      status: 'SIGNED',
      hours: 4,
      method: '手动补录'
    })

    expect(body.status).toBe('PRESENT')
    expect(body.earnedHours).toBe(4)
    expect(body.remark).toBe('手动补录')
    expect(body.checkInAt).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/)
  })
})

// ---------------------------------------------------------------- 考试与题库

describe('考试与题库映射', () => {
  it('契约考试映射时长并给出通过率默认值', () => {
    const view = toExamView({
      id: 'exam_1',
      courseId: 'crs_1',
      courseTitle: '云原生安全开发规范',
      sessionId: 'ses_1',
      title: '云原生安全开发规范结业考试',
      examType: 'EXAM',
      passScore: 80,
      durationMinutes: 45,
      questionCount: 20,
      totalScore: 100,
      status: 'PUBLISHED',
      publishedAt: '2026-12-10T00:00:00',
      createdAt: '2026-12-01T09:00:00'
    })

    expect(view.duration).toBe(45)
    expect(view.questionCount).toBe(20)
    // 契约无参考人数与通过率，需由 attempts 汇总
    expect(view.participants).toBe(0)
    expect(view.passRate).toBe(0)
    expect(view.publishedAt).toBe('2026-12-10')
  })

  it('契约没有题库列表接口：空态不携带考试与题目', () => {
    const list = toQuestionList({ exam: null, items: [], total: 0 })

    expect(list.exam).toBeNull()
    expect(list.items).toEqual([])
    expect(list.total).toBe(0)
  })

  it('题目 optionsJson 解析为选项数组，TRUE_FALSE 映射为判断题', () => {
    const view = toQuestionView({
      id: 'q_1',
      courseId: 'crs_1',
      questionType: 'TRUE_FALSE',
      stem: '越权访问只需要在前端隐藏入口即可防御。',
      optionsJson: '[{"key":"A","text":"正确"},{"key":"B","text":"错误"}]',
      answer: 'B',
      score: 5,
      difficulty: 'MEDIUM'
    })

    expect(view.type).toBe('JUDGE')
    expect(view.options).toEqual([
      { key: 'A', text: '正确' },
      { key: 'B', text: '错误' }
    ])
    expect(view.answer).toBe('B')
    // 契约题目无解析文本
    expect(view.analysis).toBe('')
  })

  it('新增试题请求序列化选项并映射题型', () => {
    const body = toQuestionRequest({
      type: 'MULTIPLE',
      stem: '以下哪些措施可以降低依赖漏洞风险？',
      options: [
        { key: 'A', text: '在 CI 中接入依赖漏洞扫描' },
        { key: 'B', text: '锁定依赖版本并定期升级' }
      ],
      answer: 'AB',
      score: 5
    })

    expect(body.questionType).toBe('MULTIPLE')
    expect(JSON.parse(body.optionsJson)).toHaveLength(2)
    expect(body.answer).toBe('AB')
    expect(body.score).toBe(5)
    expect(body.difficulty).toBe('MEDIUM')
    expect(toQuestionRequest({ type: 'JUDGE', stem: '题干', answer: 'A' }).questionType)
      .toBe('TRUE_FALSE')
  })
})

// ---------------------------------------------------------------- 证书

describe('证书映射', () => {
  it('契约证书字段映射到视图模型并按剩余天数派生状态', () => {
    const view = toCertificateView(certificateRow())

    expect(view.certificateName).toBe('信息安全意识认证')
    expect(view.certificateNo).toBe('SEC-2025-0186')
    expect(view.expireAt).toBe('2026-12-30')
    expect(view.issuedAt).toBe('2025-12-30')
    expect(view.remindedAt).toBe('2026-12-12 09:00')
    // ISSUED + daysToExpire 11 → 即将到期
    expect(view.status).toBe('EXPIRING')
    expect(view.daysLeft).toBe(11)
    expect(view.statusLabel).toBe('即将到期')
  })

  it('ISSUED 且已过期/长期有效、REVOKED 的状态派生', () => {
    expect(certificateStatusOf({ status: 'ISSUED', daysToExpire: -1 })).toBe('EXPIRED')
    expect(certificateStatusOf({ status: 'ISSUED', daysToExpire: 200 })).toBe('VALID')
    expect(certificateStatusOf({ status: 'REVOKED', daysToExpire: 100 })).toBe('REVOKED')
    expect(certificateStatusOf({ status: 'EXPIRED', daysToExpire: null })).toBe('EXPIRED')
  })

  it('证书清单汇总有效/即将到期/过期/吊销数量', () => {
    const list = toCertificateList([
      certificateRow(),
      certificateRow({ id: 'cert_2', daysToExpire: 300 }),
      certificateRow({ id: 'cert_3', status: 'EXPIRED', daysToExpire: -30 }),
      certificateRow({ id: 'cert_4', status: 'REVOKED', daysToExpire: 100 })
    ])

    expect(list.summary).toMatchObject({ total: 4, valid: 1, expiring: 1, expired: 1, revoked: 1 })
  })
})

// ---------------------------------------------------------------- 档案与合规

describe('培训档案映射', () => {
  it('按员工聚合「员工×课程×班次」粒度的档案行', () => {
    const list = toTrainingRecordList({
      items: [
        recordRow(),
        recordRow({
          id: 'rec_2',
          courseId: 'crs_2',
          courseTitle: '平台前端性能优化实战',
          sessionId: 'ses_2',
          earnedHours: 6,
          finalScore: 88,
          certificateId: 'cert_2',
          completedAt: '2026-11-28T17:00:00'
        }),
        recordRow({
          id: 'rec_3',
          employeeId: 'emp_1004',
          employeeName: '刘洋',
          sessionId: 'ses_3',
          completionStatus: 'ABSENT',
          earnedHours: 0,
          finalScore: null,
          passed: false,
          certificateId: null,
          completedAt: null
        })
      ],
      total: 3
    })

    expect(list.items).toHaveLength(2)
    const zhang = list.items.find(item => item.employeeId === 'emp_1001')
    expect(zhang.completedHours).toBe(14)
    // 契约无必修学时口径：以已完成学时作为基数
    expect(zhang.requiredHours).toBe(14)
    expect(zhang.gapHours).toBe(0)
    expect(zhang.completionRate).toBe(100)
    expect(zhang.courseCount).toBe(2)
    expect(zhang.certificateCount).toBe(2)
    expect(zhang.lastTrainingAt).toBe('2026-12-10')
    expect(zhang.records).toHaveLength(2)
    expect(zhang.records[0]).toMatchObject({
      courseTitle: '云原生安全开发规范',
      hours: 8,
      score: 92,
      result: '通过',
      finishedAt: '2026-12-10'
    })

    const liu = list.items.find(item => item.employeeId === 'emp_1004')
    expect(liu.records[0].result).toBe('缺勤')
    expect(list.summary.employees).toBe(2)
    expect(list.summary.completedHours).toBe(14)
  })

  it('档案关键词按员工姓名过滤', () => {
    const payload = {
      items: [recordRow(), recordRow({ id: 'rec_9', employeeId: 'emp_1004', employeeName: '刘洋' })],
      total: 2
    }

    expect(toTrainingRecordList(payload).items).toHaveLength(2)
    const filtered = toTrainingRecordList(payload, { keyword: '刘洋' })
    expect(filtered.items).toHaveLength(1)
    expect(filtered.items[0].employeeName).toBe('刘洋')
    expect(filtered.summary.employees).toBe(1)
  })
})

describe('合规完成率映射', () => {
  function complianceRow(overrides = {}) {
    return {
      id: 'cmp_1',
      name: '2026 年度信息安全必修',
      courseId: 'crs_1',
      courseTitle: '云原生安全开发规范',
      targetType: 'ALL',
      targetId: null,
      targetName: '全体在职员工',
      requiredBy: '2099-12-31',
      targetCount: 128,
      completedCount: 118,
      completionRate: 92.2,
      status: 'ACTIVE',
      ...overrides
    }
  }

  it('契约合规行映射到视图字段', () => {
    const view = toComplianceView(complianceRow())

    expect(view.ruleType).toBe('ANNUAL')
    expect(view.targetGroup).toBe('全体在职员工')
    expect(view.totalEmployees).toBe(128)
    expect(view.completedEmployees).toBe(118)
    expect(view.completionRate).toBe(92.2)
    expect(view.dueDate).toBe('2099-12-31')
    // 契约一行对应一门必修课程
    expect(view.requiredCourseCount).toBe(1)
    // 契约无逾期人数、必修学时与部门明细
    expect(view.overdueEmployees).toBe(0)
    expect(view.requiredHours).toBe(0)
    expect(view.departments).toEqual([])
    expect(view.status).toBe('ON_TRACK')
  })

  it('部门目标映射为岗位必修并派生预警状态', () => {
    const view = toComplianceView(complianceRow({
      targetType: 'DEPARTMENT',
      targetName: '研发中心',
      targetCount: 40,
      completedCount: 31,
      completionRate: 77.5,
      requiredBy: '2099-12-31'
    }))

    expect(view.ruleType).toBe('ROLE')
    expect(view.status).toBe('AT_RISK')
    expect(complianceStatusOf({ targetCount: 10, completedCount: 5, requiredBy: '2000-01-01' }))
      .toBe('OVERDUE')
  })

  it('合规报告整体完成率进入摘要，并支持按状态筛选', () => {
    const payload = {
      items: [
        complianceRow(),
        complianceRow({ id: 'cmp_2', name: '新员工 30 天入职培训', targetCount: 20, completedCount: 10, completionRate: 50 })
      ],
      overallRate: 84.6,
      requirementCount: 2
    }

    const report = toComplianceList(payload)
    expect(report.total).toBe(2)
    expect(report.summary.avgRate).toBe(84.6)
    expect(report.summary.employees).toBe(148)

    const filtered = toComplianceList(payload, { status: 'OVERDUE' })
    expect(filtered.items).toHaveLength(1)
    expect(filtered.items[0].id).toBe('cmp_2')
    expect(filtered.summary.rules).toBe(1)
  })
})

// ---------------------------------------------------------------- 权限点

describe('培训权限点', () => {
  it('审批与管理统一指向契约唯一的高阶权限 hcm:training:publish', () => {
    expect(TRAINING_PERMISSIONS.READ).toBe('hcm:training:read')
    expect(TRAINING_PERMISSIONS.WRITE).toBe('hcm:training:write')
    expect(TRAINING_PERMISSIONS.PUBLISH).toBe('hcm:training:publish')
    expect(TRAINING_PERMISSIONS.APPROVE).toBe('hcm:training:publish')
    expect(TRAINING_PERMISSIONS.MANAGE).toBe('hcm:training:publish')
  })
})
