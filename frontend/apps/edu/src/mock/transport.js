// 教育本地 mock 传输层：路径、状态机与响应字段与 education.openapi.yaml 对齐
// 仅在演示模式启用；真实模式由 api.js 直接请求 /api/edu/** 与 /api/fin/education/**。
import { createSeed } from './data'
import {
  todayText,
  nowText,
  termOfDate,
  termIndex,
  schoolYearOfTerm
} from '../format'

const EPS = 0.00005

function delay(ms) {
  return new Promise(resolve => setTimeout(resolve, ms))
}

function fail(status, code, message, data = null) {
  const error = new Error(message)
  error.status = status
  error.code = code
  error.data = data
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function round4(value) {
  return Math.round((Number(value) || 0) * 10000) / 10000
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = String(path).split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    query[key] = value
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function toNumber(value, fallback = 0) {
  const number = Number(value)
  return Number.isFinite(number) ? number : fallback
}

function pageOf(items, query = {}, defaultSize = 20) {
  const size = Math.min(100, Math.max(1, toNumber(query.size, defaultSize)))
  const page = Math.max(1, toNumber(query.page, 1))
  const total = items.length
  const pages = Math.max(1, Math.ceil(total / size))
  return {
    items: items.slice((page - 1) * size, page * size),
    total,
    page,
    size,
    pages
  }
}

function sortByDesc(list, key) {
  return [...list].sort((a, b) => String(b[key] || '').localeCompare(String(a[key] || '')))
}

function maskIdCard(value) {
  const text = String(value || '')
  if (text.length < 8) {
    return text
  }
  return `${text.slice(0, 4)}${'*'.repeat(Math.max(4, text.length - 8))}${text.slice(-4)}`
}

function maskPhone(value) {
  const text = String(value || '')
  if (text.length < 7) {
    return text
  }
  return `${text.slice(0, 3)}****${text.slice(-4)}`
}

function requireFields(payload, fields) {
  const missing = fields.filter(field => {
    const value = payload[field]
    return value === undefined || value === null || value === ''
  })
  if (missing.length) {
    throw fail(400, 'FL100400', `缺少必填字段：${missing.join('、')}`)
  }
}

function expandWeeks(schedule) {
  if (Array.isArray(schedule.weekSet) && schedule.weekSet.length) {
    return schedule.weekSet.map(Number)
  }
  const weeks = []
  const start = toNumber(schedule.weekStart, 1)
  const end = toNumber(schedule.weekEnd, 18)
  for (let week = start; week <= end; week += 1) {
    if (schedule.weekPattern === 'ODD' && week % 2 === 0) {
      continue
    }
    if (schedule.weekPattern === 'EVEN' && week % 2 === 1) {
      continue
    }
    weeks.push(week)
  }
  return weeks
}

function overlapWeeks(a, b) {
  const set = new Set(expandWeeks(a))
  return expandWeeks(b).filter(week => set.has(week))
}

function periodsOverlap(a, b) {
  return Number(a.periodStart) <= Number(b.periodEnd) && Number(b.periodStart) <= Number(a.periodEnd)
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)
  let sequence = 5000

  // 种子计划的名额计数包含历史批次，不能仅由当前演示单据统计；
  // 记录「种子计数 − 种子单据派生值」作为基线，后续变更只在基线上增减。
  const planBaselines = new Map()
  state.plans.forEach(plan => {
    const offers = state.offers.filter(item => item.planId === plan.planId && item.status !== 'REVOKED')
    const enrollments = state.enrollments.filter(item => item.status === 'CHECKED_IN'
      && offers.some(offer => offer.offerId === item.offerId))
    const deferred = state.enrollments.filter(item => item.status === 'DEFERRED'
      && offers.some(offer => offer.offerId === item.offerId))
    planBaselines.set(plan.planId, {
      issued: plan.issuedCount - offers.filter(item => ['ISSUED', 'ACCEPTED'].includes(item.status)).length,
      accepted: plan.acceptedCount - offers.filter(item => item.status === 'ACCEPTED').length,
      enrolled: plan.enrollCount - enrollments.length,
      deferred: plan.deferredCount - deferred.length
    })
  })

  function nextId(prefix) {
    sequence += 1
    return `${prefix}_${sequence}`
  }

  function nextNo(prefix) {
    sequence += 1
    return `${prefix}${new Date().getFullYear()}${String(sequence).padStart(5, '0')}`
  }

  function studentById(id) {
    const student = state.students.find(item => item.studentId === id)
    if (!student) {
      throw fail(404, 'FL220411', '学生不存在或不在数据范围内')
    }
    return student
  }

  function billById(id) {
    const bill = state.bills.find(item => item.billId === id)
    if (!bill) {
      throw fail(404, 'FL240421', '账单不存在')
    }
    return bill
  }

  function planById(id) {
    const plan = state.plans.find(item => item.planId === id)
    if (!plan) {
      throw fail(404, 'FL220101', '招生计划不存在')
    }
    return plan
  }

  function feeItemById(id) {
    const item = state.feeItems.find(entry => entry.itemId === id)
    if (!item) {
      throw fail(404, 'FL240421', '收费项目不存在')
    }
    return item
  }

  function syncPlan(plan) {
    const baseline = planBaselines.get(plan.planId)
      || { issued: 0, accepted: 0, enrolled: 0, deferred: 0 }
    const offers = state.offers.filter(item => item.planId === plan.planId && item.status !== 'REVOKED')
    const enrolled = state.enrollments.filter(item => item.status === 'CHECKED_IN'
      && state.offers.some(offer => offer.offerId === item.offerId && offer.planId === plan.planId)).length
    const deferred = state.enrollments.filter(item => item.status === 'DEFERRED'
      && state.offers.some(offer => offer.offerId === item.offerId && offer.planId === plan.planId)).length
    plan.issuedCount = baseline.issued + offers.filter(item => ['ISSUED', 'ACCEPTED'].includes(item.status)).length
    plan.acceptedCount = baseline.accepted + offers.filter(item => item.status === 'ACCEPTED').length
    plan.enrollCount = baseline.enrolled + enrolled
    plan.deferredCount = baseline.deferred + deferred
    plan.remaining = Math.max(0, plan.planCount - plan.issuedCount - plan.acceptedCount)
  }

  function syncStudentFee(studentId) {
    const student = state.students.find(item => item.studentId === studentId)
    if (!student) {
      return
    }
    const bills = state.bills.filter(item => item.studentId === studentId
      && item.term === state.meta.currentTerm && item.status !== 'CANCELLED')
    if (!bills.length) {
      student.feeStatus = 'CLEAR'
      return
    }
    const outstanding = bills.reduce((total, bill) => total + Math.max(0, bill.payableAmount - bill.paidAmount), 0)
    const paid = bills.reduce((total, bill) => total + bill.paidAmount, 0)
    student.feeStatus = outstanding > EPS ? (paid > EPS ? 'PARTIAL' : 'ARREARS') : 'CLEAR'
  }

  function recalcBill(bill) {
    bill.payableAmount = round4(Math.max(0, bill.totalAmount - bill.reductionAmount))
    if (bill.status === 'CANCELLED') {
      return bill
    }
    const outstanding = round4(bill.payableAmount - bill.paidAmount)
    if (bill.refundedAmount > EPS && bill.refundedAmount >= bill.paidAmount - EPS) {
      bill.status = 'REFUNDED'
      bill.paymentStatus = 'REFUNDED'
    } else if (bill.refundedAmount > EPS) {
      bill.status = 'PARTIALLY_REFUNDED'
      bill.paymentStatus = 'PARTIALLY_REFUNDED'
    } else if (outstanding <= EPS) {
      bill.status = 'PAID'
      bill.paymentStatus = 'PAID'
    } else if (bill.paidAmount > EPS) {
      bill.status = 'PARTIALLY_PAID'
      bill.paymentStatus = 'PARTIALLY_PAID'
    } else {
      bill.status = bill.dueDate && bill.dueDate < todayText() ? 'OVERDUE' : 'ISSUED'
      bill.paymentStatus = 'UNPAID'
    }
    syncStudentFee(bill.studentId)
    return bill
  }

  function conflictsFor(candidate, excludeScheduleId = '') {
    const list = []
    state.schedules.forEach(existing => {
      if (existing.scheduleId === excludeScheduleId || existing.scheduleId === candidate.scheduleId) {
        return
      }
      if (existing.term !== candidate.term || existing.status === 'CANCELLED') {
        return
      }
      if (Number(existing.weekday) !== Number(candidate.weekday) || !periodsOverlap(existing, candidate)) {
        return
      }
      const weekOverlap = overlapWeeks(existing, candidate)
      if (!weekOverlap.length) {
        return
      }
      if (candidate.teacherId && existing.teacherId === candidate.teacherId) {
        list.push({
          type: 'TEACHER', scheduleId: candidate.scheduleId,
          conflictingScheduleId: existing.scheduleId, courseName: existing.courseName,
          className: existing.className, teacherName: existing.teacherName, roomName: existing.roomName,
          weekday: existing.weekday, periodStart: existing.periodStart, periodEnd: existing.periodEnd,
          weekOverlap, detail: `教师 ${existing.teacherName} 在第 ${weekOverlap.join('、')} 周同一时段已有课`
        })
      }
      if (candidate.classId && existing.classId === candidate.classId) {
        list.push({
          type: 'CLASS', scheduleId: candidate.scheduleId,
          conflictingScheduleId: existing.scheduleId, courseName: existing.courseName,
          className: existing.className, teacherName: existing.teacherName, roomName: existing.roomName,
          weekday: existing.weekday, periodStart: existing.periodStart, periodEnd: existing.periodEnd,
          weekOverlap, detail: `班级 ${existing.className} 在同一时段已有排课`
        })
      }
      if (candidate.roomId && existing.roomId === candidate.roomId) {
        list.push({
          type: 'ROOM', scheduleId: candidate.scheduleId,
          conflictingScheduleId: existing.scheduleId, courseName: existing.courseName,
          className: existing.className, teacherName: existing.teacherName, roomName: existing.roomName,
          weekday: existing.weekday, periodStart: existing.periodStart, periodEnd: existing.periodEnd,
          weekOverlap, detail: `教室 ${existing.roomName} 在同一时段已被占用`
        })
      }
    })
    return list
  }

  function suggestionsFor(candidate) {
    const result = []
    for (let weekday = 1; weekday <= 5 && result.length < 3; weekday += 1) {
      for (let period = 1; period <= 8 && result.length < 3; period += 2) {
        if (weekday === Number(candidate.weekday) && period === Number(candidate.periodStart)) {
          continue
        }
        const probe = { ...candidate, weekday, periodStart: period, periodEnd: period + 1 }
        if (!conflictsFor(probe).length) {
          result.push({ weekday, periodStart: period, periodEnd: period + 1, freeRooms: [] })
        }
      }
    }
    return result
  }

  function applyStatusChange(change) {
    const student = studentById(change.studentId)
    switch (change.changeType) {
      case 'MAJOR_TRANSFER':
        if (change.toMajor) {
          student.majorCode = change.toMajor
        }
        if (change.toDepartmentId) {
          student.departmentId = change.toDepartmentId
        }
        if (change.toClassId) {
          student.classId = change.toClassId
        }
        break
      case 'CLASS_ADJUST':
        if (change.toClassId) {
          student.classId = change.toClassId
        }
        break
      case 'SUSPEND':
        student.status = 'SUSPENDED'
        break
      case 'RESUME':
        student.status = 'ENROLLED'
        break
      case 'WITHDRAW':
      case 'TRANSFER_OUT':
        student.status = 'WITHDRAWN'
        break
      case 'TRANSFER_IN':
        student.status = 'ENROLLED'
        break
      case 'EXTEND':
        student.expectedGraduationDate = change.expectedGraduationDate
          || student.expectedGraduationDate
        break
      case 'STATUS_CORRECT':
        if (change.toStatus) {
          student.status = change.toStatus
        }
        break
      default:
        break
    }
    const klass = state.classes.find(item => item.classId === student.classId)
    student.className = klass?.className || student.className
    student.version = (student.version || 1) + 1
    student.updatedAt = nowText()
    return student
  }

  function computeArrears(query = {}) {
    const today = todayText()
    const rows = state.bills
      .filter(bill => bill.status !== 'CANCELLED' && bill.payableAmount - bill.paidAmount > EPS)
      .filter(bill => !query.term || bill.term === query.term)
      .filter(bill => !query.campusId || bill.campusId === query.campusId)
      .filter(bill => !query.grade || bill.grade === query.grade)
      .map(bill => {
        const student = state.students.find(item => item.studentId === bill.studentId)
        const due = bill.dueDate || today
        const overdueDays = Math.max(0, Math.floor((new Date(today) - new Date(due)) / 86400000))
        const agingBucket = overdueDays <= 30 ? 'D0_30' : overdueDays <= 60 ? 'D31_60'
          : overdueDays <= 90 ? 'D61_90' : 'D90_PLUS'
        return {
          studentId: bill.studentId,
          studentNo: bill.studentNo,
          nameMasked: student ? `${student.name.slice(0, 1)}${'*'.repeat(Math.max(0, student.name.length - 1))}` : '',
          campusId: bill.campusId,
          grade: bill.grade,
          majorCode: bill.majorCode,
          term: bill.term,
          billId: bill.billId,
          payableAmount: bill.payableAmount,
          paidAmount: bill.paidAmount,
          arrearsAmount: round4(bill.payableAmount - bill.paidAmount),
          dueDate: bill.dueDate,
          overdueDays,
          agingBucket
        }
      })
      .filter(row => !query.agingBucket || row.agingBucket === query.agingBucket)
    const buckets = ['D0_30', 'D31_60', 'D61_90', 'D90_PLUS'].map(bucket => {
      const items = rows.filter(row => row.agingBucket === bucket)
      return {
        bucket,
        amount: round4(items.reduce((total, row) => total + row.arrearsAmount, 0)),
        count: new Set(items.map(item => item.studentId)).size
      }
    })
    return {
      ...pageOf(rows, query),
      summary: {
        totalArrears: round4(rows.reduce((total, row) => total + row.arrearsAmount, 0)),
        studentCount: new Set(rows.map(row => row.studentId)).size,
        byBucket: buckets
      }
    }
  }

  function computeQuote(payload) {
    const bill = billById(payload.billId)
    const paidNet = round4(Math.max(0, bill.paidAmount - bill.refundedAmount))
    let ratio = 1
    if (payload.calcMode === 'BY_COURSE_HOURS') {
      const total = toNumber(payload.totalHours, 0)
      const consumed = toNumber(payload.consumedHours, 0)
      ratio = total > 0 ? Math.max(0, Math.min(1, (total - consumed) / total)) : 1
    } else if (payload.calcMode === 'BY_TERM_RATIO') {
      const start = payload.termStartDate ? new Date(payload.termStartDate) : null
      const end = start ? new Date(start.getTime() + 180 * 86400000) : null
      const effective = new Date(payload.effectiveDate || todayText())
      ratio = start && end && end > start
        ? Math.max(0, Math.min(1, (end - effective) / (end - start)))
        : 1
    } else if (payload.calcMode === 'CUSTOM') {
      const base = Math.min(paidNet, Math.max(0, toNumber(payload.customAmount, 0)))
      return {
        billId: bill.billId, paidNetAmount: paidNet, baseAmount: paidNet,
        totalHours: toNumber(payload.totalHours, 0), consumedHours: toNumber(payload.consumedHours, 0),
        refundRatio: paidNet > 0 ? base / paidNet : 0, refundAmount: round4(base),
        deductedAmount: round4(paidNet - base), ruleCode: payload.calcMode, tailDiff: 0,
        breakdown: [{ lineNo: 1, feeType: 'TUITION', base: paidNet, refund: round4(base) }]
      }
    }
    const refundAmount = round4(paidNet * ratio)
    return {
      billId: bill.billId,
      paidNetAmount: paidNet,
      baseAmount: paidNet,
      totalHours: toNumber(payload.totalHours, 0),
      consumedHours: toNumber(payload.consumedHours, 0),
      refundRatio: Number(ratio.toFixed(4)),
      refundAmount,
      deductedAmount: round4(paidNet - refundAmount),
      ruleCode: payload.calcMode,
      tailDiff: 0,
      breakdown: [{ lineNo: 1, feeType: 'TUITION', base: paidNet, refund: refundAmount }]
    }
  }

  /* ------------------------------ 路由表 ------------------------------ */

  const routes = []
  const route = (method, pattern, handler) => {
    routes.push({ method, pattern, handler })
  }

  // 元数据（演示数据层专属，真实模式由工作台注入组织与学期）
  route('GET', /^\/api\/edu\/meta\/options$/, () => clone(state.meta))

  // 招生计划
  route('GET', /^\/api\/edu\/admissions\/plans$/, (m, query) => {
    const items = sortByDesc(state.plans.filter(plan =>
      (!query.schoolYear || plan.schoolYear === query.schoolYear)
      && (!query.campusId || plan.campusId === query.campusId)
      && (!query.majorCode || plan.majorCode === query.majorCode)
      && (!query.status || plan.status === query.status)
    ), 'createdAt')
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/admissions\/plans$/, (m, query, payload) => {
    requireFields(payload, ['schoolYear', 'batchCode', 'campusId', 'departmentId', 'majorCode',
      'majorName', 'level', 'planCount', 'feeStandardItemId', 'applicationStartAt',
      'applicationEndAt', 'examRequired'])
    const duplicate = state.plans.find(plan => plan.schoolYear === payload.schoolYear
      && plan.batchCode === payload.batchCode && plan.campusId === payload.campusId
      && plan.majorCode === payload.majorCode && plan.level === payload.level
      && plan.status !== 'CLOSED')
    if (duplicate) {
      throw fail(409, 'FL220101', '同校区、同学年、同批次、同专业与层次已存在招生计划')
    }
    const plan = {
      planId: nextId('plan'),
      planNo: nextNo('PLN'),
      ...payload,
      planCount: toNumber(payload.planCount, 1),
      depositAmount: toNumber(payload.depositAmount, 0),
      minScore: toNumber(payload.minScore, 0),
      issuedCount: 0, acceptedCount: 0, enrollCount: 0, deferredCount: 0,
      remaining: toNumber(payload.planCount, 1),
      status: 'DRAFT', version: 1, createdAt: nowText()
    }
    state.plans.unshift(plan)
    return clone(plan)
  })
  route('GET', /^\/api\/edu\/admissions\/plans\/([^/]+)$/, m => clone(planById(m[1])))
  route('PATCH', /^\/api\/edu\/admissions\/plans\/([^/]+)$/, (m, query, payload) => {
    const plan = planById(m[1])
    if (payload.version !== undefined && Number(payload.version) !== Number(plan.version)) {
      throw fail(409, 'FL220102', '计划已被他人修改，请刷新后重试')
    }
    Object.assign(plan, payload, {
      planCount: payload.planCount !== undefined ? toNumber(payload.planCount, plan.planCount) : plan.planCount,
      version: Number(plan.version) + 1
    })
    plan.remaining = Math.max(0, plan.planCount - plan.issuedCount - plan.acceptedCount)
    return clone(plan)
  })
  route('POST', /^\/api\/edu\/admissions\/plans\/([^/]+)\/publish$/, m => {
    const plan = planById(m[1])
    if (plan.status !== 'DRAFT') {
      throw fail(409, 'FL220103', '仅草稿计划可发布')
    }
    plan.status = 'PUBLISHED'
    plan.version += 1
    return clone(plan)
  })
  route('POST', /^\/api\/edu\/admissions\/plans\/([^/]+)\/close$/, m => {
    const plan = planById(m[1])
    if (plan.status !== 'PUBLISHED') {
      throw fail(409, 'FL220104', '仅已发布计划可关闭')
    }
    plan.status = 'CLOSED'
    plan.version += 1
    return clone(plan)
  })

  // 报名
  route('GET', /^\/api\/edu\/admissions\/applications$/, (m, query) => {
    const keyword = String(query.keyword || '').trim()
    const items = state.applications.filter(item =>
      (!query.planId || item.planId === query.planId)
      && (!query.status || item.status === query.status)
      && (!query.channel || item.channel === query.channel)
      && (!keyword || item.applicantName.includes(keyword) || item.applicationNo.includes(keyword)
        || String(item.phoneMasked || '').includes(keyword))
    )
    return pageOf(sortByDesc(items, 'submittedAt'), query)
  })
  route('POST', /^\/api\/edu\/admissions\/applications$/, (m, query, payload) => {
    requireFields(payload, ['planId', 'applicantName', 'idCard', 'gender', 'birthDate', 'phone',
      'channel', 'firstChoiceMajor'])
    const plan = planById(payload.planId)
    if (plan.status !== 'PUBLISHED') {
      throw fail(422, 'FL220201', '招生计划未开放报名')
    }
    const duplicate = state.applications.find(item => item.planId === payload.planId
      && item.applicantName === payload.applicantName
      && !['CANCELLED', 'REVIEW_REJECTED'].includes(item.status))
    if (duplicate) {
      throw fail(409, 'FL220202', '该考生在本计划已有有效报名', {
        applicationId: duplicate.applicationId,
        applicationNo: duplicate.applicationNo
      })
    }
    const application = {
      applicationId: nextId('app'),
      applicationNo: nextNo('APL'),
      planId: plan.planId,
      campusId: plan.campusId,
      departmentId: plan.departmentId,
      applicantName: payload.applicantName,
      idCardMasked: maskIdCard(payload.idCard),
      gender: payload.gender,
      birthDate: payload.birthDate,
      phoneMasked: maskPhone(payload.phone),
      guardianPhoneMasked: payload.guardianPhone ? maskPhone(payload.guardianPhone) : '',
      channel: payload.channel,
      crmLeadId: payload.crmLeadId || '',
      firstChoiceMajor: payload.firstChoiceMajor,
      secondChoiceMajor: payload.secondChoiceMajor || '',
      status: 'SUBMITTED',
      paymentStatus: 'UNPAID',
      submittedAt: nowText(),
      reviewDeadline: payload.reviewDeadline || '',
      remark: payload.remark || '',
      version: 1
    }
    state.applications.unshift(application)
    return clone(application)
  })
  route('GET', /^\/api\/edu\/admissions\/applications\/([^/]+)$/, m => {
    const item = state.applications.find(entry => entry.applicationId === m[1])
    if (!item) {
      throw fail(404, 'FL220201', '报名单不存在')
    }
    return clone(item)
  })
  route('POST', /^\/api\/edu\/admissions\/applications\/([^/]+)\/review$/, (m, query, payload) => {
    const application = state.applications.find(entry => entry.applicationId === m[1])
    if (!application) {
      throw fail(404, 'FL220201', '报名单不存在')
    }
    if (!['SUBMITTED', 'UNDER_REVIEW', 'RETURNED'].includes(application.status)) {
      throw fail(409, 'FL220203', '当前报名状态不可审核')
    }
    if (!['APPROVED', 'RETURNED', 'REJECTED'].includes(payload.result)) {
      throw fail(400, 'FL100400', '审核结果不合法')
    }
    if (payload.result === 'RETURNED') {
      requireFields(payload, ['reason'])
    }
    application.status = payload.result === 'APPROVED' ? 'REVIEW_PASSED'
      : payload.result === 'RETURNED' ? 'RETURNED' : 'REVIEW_REJECTED'
    application.version += 1
    application.reviewedAt = nowText()
    application.reviewedBy = payload.operatorName || '当前用户'
    application.reviewReason = payload.reason || ''
    application.reviewLog = [
      ...(application.reviewLog || []),
      {
        logId: nextId('log'),
        result: payload.result,
        reasonCode: payload.reasonCode || '',
        reason: payload.reason || '',
        operatorName: payload.operatorName || '当前用户',
        reviewedAt: nowText()
      }
    ]
    return {
      applicationId: application.applicationId,
      status: application.status,
      logId: application.reviewLog[application.reviewLog.length - 1].logId,
      operatorName: application.reviewLog[application.reviewLog.length - 1].operatorName,
      reviewedAt: application.reviewLog[application.reviewLog.length - 1].reviewedAt
    }
  })
  route('POST', /^\/api\/edu\/admissions\/applications\/([^/]+)\/exam-result$/, (m, query, payload) => {
    const application = state.applications.find(entry => entry.applicationId === m[1])
    if (!application) {
      throw fail(404, 'FL220201', '报名单不存在')
    }
    if (!['REVIEW_PASSED', 'EXAM_SCHEDULED', 'UNDER_REVIEW'].includes(application.status)) {
      throw fail(409, 'FL220301', '当前状态不可录入成绩')
    }
    application.examId = payload.examId || application.examId || ''
    application.examScore = toNumber(payload.examScore, 0)
    application.interviewScore = toNumber(payload.interviewScore, 0)
    application.totalScore = application.examScore + application.interviewScore
    const plan = planById(application.planId)
    application.qualified = application.totalScore >= toNumber(plan.minScore, 0)
    application.status = application.status === 'UNDER_REVIEW' ? 'EXAM_SCHEDULED' : application.status
    if (application.status === 'REVIEW_PASSED') {
      application.status = 'EXAM_SCHEDULED'
    }
    application.version += 1
    return clone(application)
  })
  route('POST', /^\/api\/edu\/admissions\/applications\/([^/]+)\/cancel$/, (m, query, payload) => {
    const application = state.applications.find(entry => entry.applicationId === m[1])
    if (!application) {
      throw fail(404, 'FL220201', '报名单不存在')
    }
    if (['CANCELLED', 'CHECKED_IN'].includes(application.status)) {
      throw fail(409, 'FL220206', '当前报名状态不可取消')
    }
    requireFields(payload, ['reason'])
    application.status = 'CANCELLED'
    application.cancelReason = payload.reason
    application.version += 1
    return clone(application)
  })

  // 入学考试场次
  route('POST', /^\/api\/edu\/admissions\/exams$/, (m, query, payload) => {
    requireFields(payload, ['planId', 'campusId', 'examType', 'examDate', 'startTime', 'endTime',
      'venueText', 'capacity'])
    const plan = planById(payload.planId)
    const exam = {
      examId: nextId('aex'),
      examNo: nextNo('AEX'),
      planId: plan.planId,
      campusId: payload.campusId,
      examType: payload.examType,
      examDate: payload.examDate,
      startTime: payload.startTime,
      endTime: payload.endTime,
      venueRoomId: payload.venueRoomId || '',
      venueText: payload.venueText,
      capacity: toNumber(payload.capacity, 1),
      applicantCount: 0,
      invigilatorIds: payload.invigilatorIds || [],
      status: 'PLANNED'
    }
    state.admissionExams.unshift(exam)
    return clone(exam)
  })
  route('POST', /^\/api\/edu\/admissions\/exams\/([^/]+)\/publish$/, m => {
    const exam = state.admissionExams.find(item => item.examId === m[1])
    if (!exam) {
      throw fail(404, 'FL220301', '考试场次不存在')
    }
    if (exam.status !== 'PLANNED') {
      throw fail(409, 'FL220302', '仅已计划场次可发布')
    }
    exam.status = 'PUBLISHED'
    return clone(exam)
  })

  // 录取
  route('GET', /^\/api\/edu\/admissions\/offers$/, (m, query) => {
    const items = sortByDesc(state.offers.filter(item =>
      (!query.planId || item.planId === query.planId)
      && (!query.status || item.status === query.status)
    ), 'issuedAt')
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/admissions\/offers$/, (m, query, payload) => {
    requireFields(payload, ['applicationIds', 'acceptDeadline', 'depositAmount'])
    if (!Array.isArray(payload.applicationIds) || !payload.applicationIds.length) {
      throw fail(400, 'FL100400', '请选择至少一名考生')
    }
    const succeeded = []
    const failed = []
    payload.applicationIds.forEach(applicationId => {
      const application = state.applications.find(item => item.applicationId === applicationId)
      if (!application) {
        failed.push({ applicationId, code: 'FL220201', message: '报名单不存在' })
        return
      }
      const plan = planById(application.planId)
      if (!['REVIEW_PASSED', 'EXAM_SCHEDULED'].includes(application.status)) {
        failed.push({ applicationId, code: 'FL220203', message: '仅审核通过或已排考试的报名可录取' })
        return
      }
      syncPlan(plan)
      if (plan.remaining <= 0) {
        failed.push({ applicationId, code: 'FL220204', message: '招生计划名额不足' })
        return
      }
      const offer = {
        offerId: nextId('offer'),
        offerNo: nextNo('OFR'),
        applicationId,
        planId: plan.planId,
        campusId: plan.campusId,
        departmentId: plan.departmentId,
        majorCode: plan.majorCode,
        level: plan.level,
        acceptDeadline: payload.acceptDeadline,
        depositAmount: toNumber(payload.depositAmount, 0),
        paidAmount: 0,
        billId: '',
        status: 'ISSUED',
        issuedAt: nowText(),
        version: 1
      }
      const bill = {
        billId: nextId('bill'),
        billNo: nextNo('TBL'),
        studentId: '',
        studentNo: '',
        applicantRef: offer.offerId,
        campusId: plan.campusId,
        departmentId: plan.departmentId,
        majorCode: plan.majorCode,
        grade: '',
        term: state.meta.currentTerm,
        billType: 'ONE_TIME',
        totalAmount: offer.depositAmount,
        reductionAmount: 0,
        payableAmount: offer.depositAmount,
        paidAmount: 0,
        refundedAmount: 0,
        status: 'ISSUED',
        paymentStatus: 'UNPAID',
        dueDate: String(payload.acceptDeadline).slice(0, 10),
        issuedAt: nowText(),
        batchNo: '',
        sourceType: 'ADMISSION',
        arInvoiceId: '',
        arSyncStatus: 'PENDING',
        currency: 'CNY',
        version: 1,
        lines: [{
          billLineId: nextId('bl'), lineNo: 1, feeItemId: plan.feeStandardItemId,
          itemName: '录取定金', feeType: 'TUITION', quantity: 1,
          unitPrice: offer.depositAmount, amount: offer.depositAmount,
          reductionAmount: 0, payableAmount: offer.depositAmount,
          refundRuleCode: 'FULL'
        }]
      }
      state.bills.unshift(bill)
      offer.billId = bill.billId
      state.offers.unshift(offer)
      application.status = 'OFFERED'
      application.offerId = offer.offerId
      application.billId = bill.billId
      application.version += 1
      syncPlan(plan)
      succeeded.push(clone(offer))
    })
    return {
      succeeded,
      failed,
      planRemaining: succeeded.length
        ? planById(succeeded[0].planId).remaining
        : undefined
    }
  })
  route('POST', /^\/api\/edu\/admissions\/offers\/([^/]+)\/confirm$/, (m, query, payload = {}) => {
    const offer = state.offers.find(item => item.offerId === m[1])
    if (!offer) {
      throw fail(404, 'FL220401', '录取通知不存在')
    }
    if (offer.status !== 'ISSUED') {
      throw fail(409, 'FL220402', '仅已发放录取可确认')
    }
    if (offer.acceptDeadline && String(offer.acceptDeadline).slice(0, 10) < todayText()) {
      throw fail(422, 'FL220205', '录取确认已过截止时间')
    }
    const amount = toNumber(payload.manualAmount, offer.depositAmount)
    const payment = {
      paymentId: nextId('pay'),
      paymentNo: nextNo('TPY'),
      billId: offer.billId,
      studentId: '',
      studentNo: '',
      amount,
      currency: 'CNY',
      channel: payload.manualPaymentNo ? 'CASH' : 'AGGREGATE',
      channelTradeNo: payload.manualPaymentNo || `AGG${Date.now()}`,
      paidAt: nowText(),
      status: 'SUCCESS',
      batchNo: '',
      receiptNo: '',
      receiptStatus: 'NONE',
      operatorName: payload.operatorName || '招生缴费确认'
    }
    state.payments.unshift(payment)
    offer.paymentId = payment.paymentId
    offer.paidAmount = amount
    offer.status = 'ACCEPTED'
    offer.acceptedAt = nowText()
    offer.version += 1
    const bill = state.bills.find(item => item.billId === offer.billId)
    if (bill) {
      bill.paidAmount = amount
      recalcBill(bill)
    }
    const application = state.applications.find(item => item.applicationId === offer.applicationId)
    if (application) {
      application.status = 'CONFIRMED'
      application.paymentStatus = 'PAID'
      application.confirmedAt = nowText()
      application.version += 1
    }
    syncPlan(planById(offer.planId))
    return clone(offer)
  })
  route('POST', /^\/api\/edu\/admissions\/offers\/([^/]+)\/decline$/, (m, query, payload) => {
    const offer = state.offers.find(item => item.offerId === m[1])
    if (!offer) {
      throw fail(404, 'FL220401', '录取通知不存在')
    }
    if (offer.status !== 'ISSUED') {
      throw fail(409, 'FL220402', '仅待确认录取可放弃')
    }
    requireFields(payload, ['reason'])
    offer.status = 'DECLINED'
    offer.declineReason = payload.reason
    offer.version += 1
    const application = state.applications.find(item => item.applicationId === offer.applicationId)
    if (application) {
      application.status = 'CANCELLED'
      application.version += 1
    }
    syncPlan(planById(offer.planId))
    return clone(offer)
  })
  route('POST', /^\/api\/edu\/admissions\/offers\/([^/]+)\/revoke$/, (m, query, payload) => {
    const offer = state.offers.find(item => item.offerId === m[1])
    if (!offer) {
      throw fail(404, 'FL220401', '录取通知不存在')
    }
    if (!['ISSUED', 'ACCEPTED'].includes(offer.status)) {
      throw fail(409, 'FL220403', '当前录取不可撤回')
    }
    requireFields(payload, ['reason'])
    offer.status = 'REVOKED'
    offer.revokedAt = nowText()
    offer.revokeReason = payload.reason
    offer.version += 1
    const application = state.applications.find(item => item.applicationId === offer.applicationId)
    if (application) {
      application.status = 'REVIEW_PASSED'
      application.offerId = ''
      application.version += 1
    }
    syncPlan(planById(offer.planId))
    return clone(offer)
  })

  // 报到
  route('GET', /^\/api\/edu\/admissions\/enrollments$/, (m, query) => {
    const items = state.enrollments.filter(item =>
      (!query.campusId || item.campusId === query.campusId)
      && (!query.status || item.status === query.status)
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/admissions\/enrollments$/, (m, query, payload) => {
    requireFields(payload, ['offerId', 'campusId', 'departmentId', 'majorCode'])
    const offer = state.offers.find(item => item.offerId === payload.offerId)
    if (!offer) {
      throw fail(404, 'FL220401', '录取通知不存在')
    }
    if (offer.status !== 'ACCEPTED') {
      throw fail(422, 'FL220501', '录取尚未缴费确认，不能报到')
    }
    if (state.enrollments.some(item => item.offerId === offer.offerId)) {
      throw fail(409, 'FL220502', '该录取已存在报到单')
    }
    const application = state.applications.find(item => item.applicationId === offer.applicationId)
    const campus = state.meta.campuses.find(item => item.campusId === payload.campusId)
    const major = state.meta.majors.find(item => item.majorCode === payload.majorCode)
    const year = String(nowText()).slice(0, 4)
    const studentNo = `${year}${campus?.campusCode || 'ED'}${String(sequence + 1).padStart(6, '0')}`
    const student = {
      studentId: nextId('stu'),
      studentNo,
      name: application?.applicantName || '待补录姓名',
      gender: application?.gender || 'UNKNOWN',
      birthDate: application?.birthDate || '',
      idCardMasked: application?.idCardMasked || '',
      phoneMasked: application?.phoneMasked || '',
      campusId: payload.campusId,
      departmentId: payload.departmentId,
      majorCode: payload.majorCode,
      majorName: major?.name || '',
      classId: payload.classId || '',
      className: state.classes.find(item => item.classId === payload.classId)?.className || '',
      grade: year,
      level: offer.level,
      studyForm: 'FULL_TIME',
      enrollmentDate: String(payload.checkinAt || todayText()).slice(0, 10),
      expectedGraduationDate: `${Number(year) + 3}-06-30`,
      status: 'ENROLLED',
      feeStatus: 'CLEAR',
      term: state.meta.currentTerm,
      registrationStatus: 'UNREGISTERED',
      sourceType: 'ADMISSION',
      version: 1,
      createdAt: nowText()
    }
    state.students.unshift(student)
    const enrollment = {
      enrollmentId: nextId('enr'),
      enrollmentNo: nextNo('ENR'),
      offerId: offer.offerId,
      applicationId: offer.applicationId,
      studentId: student.studentId,
      studentNo: student.studentNo,
      campusId: payload.campusId,
      departmentId: payload.departmentId,
      majorCode: payload.majorCode,
      classId: payload.classId || '',
      checkinAt: payload.checkinAt || nowText(),
      status: 'CHECKED_IN',
      deferToYear: '',
      term: state.meta.currentTerm,
      billId: offer.billId || ''
    }
    state.enrollments.unshift(enrollment)
    if (application) {
      application.status = 'CHECKED_IN'
      application.studentId = student.studentId
      application.checkedInAt = enrollment.checkinAt
      application.version += 1
    }
    offer.enrollmentId = enrollment.enrollmentId
    syncPlan(planById(offer.planId))
    syncStudentFee(student.studentId)
    return clone(enrollment)
  })
  route('POST', /^\/api\/edu\/admissions\/enrollments\/([^/]+)\/defer$/, (m, query, payload) => {
    const enrollment = state.enrollments.find(item => item.enrollmentId === m[1])
    if (!enrollment) {
      throw fail(404, 'FL220503', '报到单不存在')
    }
    if (enrollment.status !== 'PENDING') {
      throw fail(409, 'FL220504', '仅待报到可保留入学资格')
    }
    requireFields(payload, ['deferToYear', 'reason'])
    enrollment.status = 'DEFERRED'
    enrollment.deferToYear = payload.deferToYear
    enrollment.deferReason = payload.reason
    const offer = state.offers.find(item => item.offerId === enrollment.offerId)
    if (offer) {
      syncPlan(planById(offer.planId))
    }
    return clone(enrollment)
  })

  route('GET', /^\/api\/edu\/admissions\/funnel$/, (m, query) => {
    const plan = query.planId ? planById(query.planId) : null
    const schoolYear = query.schoolYear || plan?.schoolYear || ''
    const planIds = state.plans
      .filter(item => (!plan || item.planId === plan.planId) && (!schoolYear || item.schoolYear === schoolYear))
      .map(item => item.planId)
    const applications = state.applications.filter(item => planIds.includes(item.planId))
    const count = statuses => applications.filter(item => statuses.includes(item.status)).length
    const enrolled = count(['CHECKED_IN'])
    const applied = applications.filter(item => item.status !== 'CANCELLED').length
    const byChannel = ['ONLINE', 'ONSITE', 'PARTNER', 'CRM_LEAD'].map(channel => {
      const rows = applications.filter(item => item.channel === channel)
      return {
        channel,
        applied: rows.length,
        confirmed: rows.filter(item => ['CONFIRMED', 'CHECKED_IN'].includes(item.status)).length
      }
    })
    return {
      planId: plan?.planId || '',
      schoolYear,
      applied,
      reviewPassed: count(['REVIEW_PASSED', 'EXAM_SCHEDULED', 'OFFERED', 'CONFIRMED', 'CHECKED_IN']),
      offered: state.offers.filter(item => planIds.includes(item.planId) && item.status !== 'REVOKED').length,
      confirmed: count(['CONFIRMED', 'CHECKED_IN']),
      enrolled,
      conversionRate: applied > 0 ? Number((enrolled / applied).toFixed(4)) : 0,
      byChannel
    }
  })

  /* ------------------------------ 学籍 ------------------------------ */

  route('GET', /^\/api\/edu\/students$/, (m, query) => {
    const keyword = String(query.keyword || '').trim()
    const items = state.students.filter(item =>
      (!query.campusId || item.campusId === query.campusId)
      && (!query.departmentId || item.departmentId === query.departmentId)
      && (!query.majorCode || item.majorCode === query.majorCode)
      && (!query.grade || item.grade === query.grade)
      && (!query.classId || item.classId === query.classId)
      && (!query.status || item.status === query.status)
      && (!keyword || item.studentNo.includes(keyword) || item.name.includes(keyword))
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/students$/, (m, query, payload) => {
    requireFields(payload, ['name', 'gender', 'birthDate', 'idCard', 'phone', 'campusId',
      'departmentId', 'majorCode', 'grade', 'level', 'studyForm', 'enrollmentDate'])
    const campus = state.meta.campuses.find(item => item.campusId === payload.campusId)
    const major = state.meta.majors.find(item => item.majorCode === payload.majorCode)
    if (!campus || !major) {
      throw fail(422, 'FL220601', '校区或专业不在主数据范围内')
    }
    const duplicate = state.students.find(item => item.name === payload.name
      && item.birthDate === payload.birthDate && item.majorCode === payload.majorCode)
    if (duplicate) {
      return clone({ ...duplicate, duplicated: true })
    }
    const student = {
      studentId: nextId('stu'),
      studentNo: `${payload.grade}${campus.campusCode}${String(state.students.length + 1).padStart(6, '0')}`,
      name: payload.name,
      gender: payload.gender,
      birthDate: payload.birthDate,
      idCardMasked: maskIdCard(payload.idCard),
      phoneMasked: maskPhone(payload.phone),
      guardianName: payload.guardianName || '',
      guardianPhoneMasked: payload.guardianPhone ? maskPhone(payload.guardianPhone) : '',
      campusId: payload.campusId,
      departmentId: payload.departmentId,
      majorCode: payload.majorCode,
      majorName: major.name,
      classId: payload.classId || '',
      className: state.classes.find(item => item.classId === payload.classId)?.className || '',
      grade: payload.grade,
      level: payload.level,
      studyForm: payload.studyForm,
      enrollmentDate: payload.enrollmentDate,
      expectedGraduationDate: payload.expectedGraduationDate || '',
      status: payload.sourceType === 'TRANSFER_IN' ? 'ENROLLED' : 'PRE_ENROLLED',
      feeStatus: 'CLEAR',
      term: state.meta.currentTerm,
      registrationStatus: 'UNREGISTERED',
      sourceType: payload.sourceType || 'MANUAL',
      version: 1,
      createdAt: nowText()
    }
    state.students.unshift(student)
    return clone(student)
  })
  route('POST', /^\/api\/edu\/students\/import$/, (m, query, payload) => {
    requireFields(payload, ['fileId', 'term'])
    if (payload.fileId.includes('too-large')) {
      throw fail(422, 'FL220811', '导入行数超过 5000 行上限')
    }
    return {
      total: payload.dryRun ? 3 : 2,
      succeeded: payload.dryRun ? 0 : 2,
      failed: payload.dryRun ? 1 : 0,
      failedItems: payload.dryRun
        ? [{ rowNo: 2, studentNo: '2026YL010099', code: 'FL220601', message: '证件号格式不正确' }]
        : [],
      failFileUrl: ''
    }
  })
  route('POST', /^\/api\/edu\/students\/registrations\/batch$/, (m, query, payload) => {
    requireFields(payload, ['term'])
    if (payload.term !== state.meta.currentTerm && termIndex(payload.term) < termIndex(state.meta.currentTerm)) {
      throw fail(409, 'FL220701', '目标学期已关闭，不可注册')
    }
    const targets = state.students.filter(student => {
      if (payload.studentIds?.length) {
        return payload.studentIds.includes(student.studentId)
      }
      return (!payload.campusIds?.length || payload.campusIds.includes(student.campusId))
        && (!payload.grades?.length || payload.grades.includes(student.grade))
        && (!payload.majorCodes?.length || payload.majorCodes.includes(student.majorCode))
        && (!payload.classIds?.length || payload.classIds.includes(student.classId))
    })
    const failedItems = []
    let succeeded = 0
    targets.forEach(student => {
      if (student.registrationStatus === 'REGISTERED') {
        return
      }
      if (student.status !== 'ENROLLED') {
        failedItems.push({ studentId: student.studentId, studentNo: student.studentNo, code: 'FL220702', message: `学籍状态为 ${student.status}，不可注册` })
        return
      }
      if (!payload.ignoreFeeGate && student.feeStatus === 'ARREARS') {
        failedItems.push({ studentId: student.studentId, studentNo: student.studentNo, code: 'FL220703', message: '存在欠费，需缴清或特批豁免' })
        return
      }
      student.registrationStatus = 'REGISTERED'
      student.registeredAt = nowText()
      student.registeredTerm = payload.term
      succeeded += 1
    })
    return { total: targets.length, succeeded, failed: failedItems.length, failedItems }
  })
  route('GET', /^\/api\/edu\/students\/statistics$/, (m, query) => {
    const groupBy = query.groupBy || 'DEPARTMENT'
    const students = state.students.filter(item => !query.campusId || item.campusId === query.campusId)
    const keyOf = student => {
      if (groupBy === 'MAJOR') return student.majorCode
      if (groupBy === 'GRADE') return student.grade
      if (groupBy === 'CLASS') return student.classId
      if (groupBy === 'STATUS') return student.status
      return student.departmentId
    }
    const labelOf = key => {
      if (groupBy === 'MAJOR') return state.meta.majors.find(item => item.majorCode === key)?.name || key
      if (groupBy === 'CLASS') return state.classes.find(item => item.classId === key)?.className || key || '未分班'
      if (groupBy === 'DEPARTMENT') return state.meta.departments.find(item => item.departmentId === key)?.name || key
      if (groupBy === 'GRADE') return `${key} 级`
      return key
    }
    const keys = [...new Set(students.map(keyOf))]
    const groups = keys.map(key => {
      const rows = students.filter(item => keyOf(item) === key)
      return {
        key,
        label: labelOf(key),
        enrolled: rows.filter(item => item.status === 'ENROLLED').length,
        suspended: rows.filter(item => item.status === 'SUSPENDED').length,
        withdrawn: rows.filter(item => item.status === 'WITHDRAWN').length,
        graduated: rows.filter(item => item.status === 'GRADUATED').length,
        registered: rows.filter(item => item.registrationStatus === 'REGISTERED').length
      }
    })
    return { term: query.term || state.meta.currentTerm, total: students.length, groups }
  })
  route('GET', /^\/api\/edu\/students\/([^/]+)$/, m => clone(studentById(m[1])))
  route('GET', /^\/api\/edu\/students\/([^/]+)\/status$/, m => {
    const student = studentById(m[1])
    const changes = state.statusChanges.filter(item => item.studentId === student.studentId)
    return {
      studentId: student.studentId,
      studentNo: student.studentNo,
      status: student.status,
      feeStatus: student.feeStatus,
      terms: [{
        studentId: student.studentId,
        term: student.registeredTerm || student.term,
        schoolYear: schoolYearOfTerm(student.registeredTerm || student.term),
        status: student.status,
        registrationStatus: student.registrationStatus,
        registeredAt: student.registeredAt || '',
        registeredBy: student.registeredBy || '',
        feeStatus: student.feeStatus,
        grade: student.grade,
        majorCode: student.majorCode,
        classId: student.classId
      }],
      pendingChanges: changes.filter(item => ['DRAFT', 'PENDING', 'APPROVED'].includes(item.approvalStatus))
    }
  })
  route('POST', /^\/api\/edu\/students\/([^/]+)\/registrations$/, (m, query, payload) => {
    const student = studentById(m[1])
    requireFields(payload, ['term'])
    if (student.status !== 'ENROLLED') {
      throw fail(422, 'FL220702', '仅在籍学生可学期注册')
    }
    if (student.feeStatus === 'ARREARS') {
      throw fail(422, 'FL220703', '存在欠费，需缴清或特批豁免')
    }
    student.registrationStatus = 'REGISTERED'
    student.registeredAt = nowText()
    student.registeredTerm = payload.term
    return {
      studentId: student.studentId,
      term: payload.term,
      schoolYear: schoolYearOfTerm(payload.term),
      status: student.status,
      registrationStatus: student.registrationStatus,
      registeredAt: student.registeredAt,
      registeredBy: student.registeredBy || '当前用户',
      feeStatus: student.feeStatus,
      grade: student.grade,
      majorCode: student.majorCode,
      classId: student.classId
    }
  })
  route('GET', /^\/api\/edu\/students\/([^/]+)\/status-changes$/, (m, query) => {
    studentById(m[1])
    const items = state.statusChanges.filter(item => item.studentId === m[1]
      && (!query.changeType || item.changeType === query.changeType)
      && (!query.approvalStatus || item.approvalStatus === query.approvalStatus))
    return clone(sortByDesc(items, 'applyDate'))
  })
  route('POST', /^\/api\/edu\/students\/([^/]+)\/status-changes$/, (m, query, payload) => {
    const student = studentById(m[1])
    requireFields(payload, ['changeType', 'effectiveDate', 'term', 'reason'])
    if (payload.changeType === 'SUSPEND') {
      requireFields(payload, ['suspendReason'])
    }
    if (payload.changeType === 'WITHDRAW') {
      requireFields(payload, ['withdrawReason'])
    }
    if (state.statusChanges.some(item => item.studentId === student.studentId
      && ['DRAFT', 'PENDING', 'APPROVED'].includes(item.approvalStatus)
      && item.changeType === payload.changeType)) {
      throw fail(409, 'FL220801', '该学生已有同类在办异动')
    }
    const change = {
      statusChangeId: nextId('chg'),
      changeNo: nextNo('STC'),
      studentId: student.studentId,
      studentNo: student.studentNo,
      changeType: payload.changeType,
      applyDate: todayText(),
      effectiveDate: payload.effectiveDate,
      effectiveAt: `${payload.effectiveDate}T00:00:00`,
      term: payload.term,
      fromStatus: student.status,
      toStatus: payload.toStatus || (payload.changeType === 'SUSPEND' ? 'SUSPENDED'
        : payload.changeType === 'WITHDRAW' ? 'WITHDRAWN' : student.status),
      fromMajor: student.majorCode,
      toMajor: payload.toMajor || student.majorCode,
      fromDepartmentId: student.departmentId,
      toDepartmentId: payload.toDepartmentId || student.departmentId,
      fromClassId: student.classId,
      toClassId: payload.toClassId || student.classId,
      suspendReason: payload.suspendReason || '',
      expectedResumeDate: payload.expectedResumeDate || '',
      withdrawReason: payload.withdrawReason || '',
      extendToTerm: payload.extendToTerm || '',
      approvalStatus: 'PENDING',
      approvalChain: [],
      reason: payload.reason,
      version: 1
    }
    state.statusChanges.unshift(change)
    return clone(change)
  })
  route('POST', /^\/api\/edu\/students\/([^/]+)\/status-changes\/([^/]+)\/approve$/, (m, query, payload) => {
    const student = studentById(m[1])
    const change = state.statusChanges.find(item => item.statusChangeId === m[2])
      || state.statusChanges.find(item => item.studentId === student.studentId && item.statusChangeId === m[2])
    if (!change) {
      throw fail(404, 'FL220802', '异动单不存在')
    }
    if (change.approvalStatus !== 'PENDING') {
      throw fail(409, 'FL220803', '仅待审批异动可审批')
    }
    change.approvalChain.push({
      node: '学籍终审',
      approverId: payload.approverId || 'current',
      approverName: payload.approverName || '当前用户',
      decision: payload.decision,
      comment: payload.comment || '',
      at: nowText()
    })
    if (payload.decision === 'REJECTED') {
      change.approvalStatus = 'REJECTED'
      change.version += 1
      return clone(change)
    }
    if (change.effectiveDate <= todayText()) {
      change.approvalStatus = 'EFFECTIVE'
      change.effectiveAt = nowText()
      applyStatusChange(change)
    } else {
      change.approvalStatus = 'APPROVED'
    }
    change.version += 1
    return clone(change)
  })
  route('POST', /^\/api\/edu\/students\/([^/]+)\/status-changes\/([^/]+)\/cancel$/, (m, query, payload) => {
    studentById(m[1])
    const change = state.statusChanges.find(item => item.statusChangeId === m[2])
    if (!change) {
      throw fail(404, 'FL220802', '异动单不存在')
    }
    if (!['DRAFT', 'PENDING', 'APPROVED'].includes(change.approvalStatus)) {
      throw fail(409, 'FL220804', '该异动已生效或已结束，不可撤回')
    }
    requireFields(payload, ['reason'])
    change.approvalStatus = 'CANCELLED'
    change.cancelReason = payload.reason
    change.version += 1
    return clone(change)
  })

  /* ------------------------------ 教务 ------------------------------ */

  route('GET', /^\/api\/edu\/academic\/courses$/, (m, query) => {
    const keyword = String(query.keyword || '').trim()
    const items = state.courses.filter(item =>
      (!query.departmentId || item.departmentId === query.departmentId)
      && (!query.courseType || item.courseType === query.courseType)
      && (!keyword || item.name.includes(keyword) || item.courseCode.includes(keyword))
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/academic\/courses$/, (m, query, payload) => {
    requireFields(payload, ['courseCode', 'name', 'credits', 'totalHours', 'theoryHours',
      'practiceHours', 'courseType', 'assessmentType', 'departmentId'])
    if (state.courses.some(item => item.courseCode === payload.courseCode)) {
      throw fail(409, 'FL220901', '课程编码已存在')
    }
    const course = {
      courseId: nextId('crs'),
      ...payload,
      credits: toNumber(payload.credits, 1),
      totalHours: toNumber(payload.totalHours, 1),
      theoryHours: toNumber(payload.theoryHours, 0),
      practiceHours: toNumber(payload.practiceHours, 0),
      isActive: payload.isActive !== false,
      version: 1
    }
    state.courses.unshift(course)
    return clone(course)
  })
  route('PATCH', /^\/api\/edu\/academic\/courses\/([^/]+)$/, (m, query, payload) => {
    const course = state.courses.find(item => item.courseId === m[1])
    if (!course) {
      throw fail(404, 'FL220902', '课程不存在')
    }
    if (payload.courseCode && state.courses.some(item => item.courseCode === payload.courseCode
      && item.courseId !== course.courseId)) {
      throw fail(409, 'FL220901', '课程编码已存在')
    }
    Object.assign(course, payload, { credits: payload.credits !== undefined ? toNumber(payload.credits, course.credits) : course.credits, version: course.version + 1 })
    return clone(course)
  })

  route('GET', /^\/api\/edu\/academic\/teaching-plans$/, (m, query) => {
    const items = state.teachingPlans.filter(item =>
      (!query.term || item.term === query.term)
      && (!query.majorCode || item.majorCode === query.majorCode)
      && (!query.grade || item.grade === query.grade)
      && (!query.status || item.status === query.status)
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/academic\/teaching-plans$/, (m, query, payload) => {
    requireFields(payload, ['term', 'courseId', 'departmentId', 'majorCode', 'grade', 'credits',
      'totalHours', 'weeklyHours', 'startWeek', 'endWeek', 'weekPattern'])
    const course = state.courses.find(item => item.courseId === payload.courseId)
    if (!course) {
      throw fail(404, 'FL220902', '课程不存在')
    }
    const plan = {
      planId: nextId('tp'),
      planNo: nextNo('TP'),
      schoolYear: schoolYearOfTerm(payload.term),
      ...payload,
      courseName: course.name,
      teacherName: state.meta.teachers.find(item => item.teacherId === payload.teacherId)?.name || '',
      status: 'DRAFT',
      version: 1
    }
    state.teachingPlans.unshift(plan)
    return clone(plan)
  })
  route('POST', /^\/api\/edu\/academic\/teaching-plans\/([^/]+)\/approve$/, (m, query, payload) => {
    const plan = state.teachingPlans.find(item => item.planId === m[1])
    if (!plan) {
      throw fail(404, 'FL220903', '教学计划不存在')
    }
    if (!['DRAFT', 'PENDING'].includes(plan.status)) {
      throw fail(409, 'FL220904', '该教学计划已审核或已关闭')
    }
    plan.status = payload.decision === 'APPROVED' ? 'APPROVED' : 'DRAFT'
    plan.version += 1
    return clone(plan)
  })

  route('GET', /^\/api\/edu\/academic\/classes$/, (m, query) => {
    const items = state.classes
      .filter(item =>
        (!query.term || item.term === query.term)
        && (!query.classType || item.classType === query.classType)
        && (!query.teacherId || item.teacherId === query.teacherId)
        && (!query.campusId || item.campusId === query.campusId)
      )
      .map(item => ({
        ...item,
        studentCount: item.classType === 'ADMIN'
          ? state.students.filter(student => student.classId === item.classId).length
          : item.studentCount
      }))
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/academic\/classes$/, (m, query, payload) => {
    requireFields(payload, ['classType', 'classNo', 'className', 'term', 'campusId',
      'departmentId', 'capacity'])
    if (state.classes.some(item => item.classNo === payload.classNo)) {
      throw fail(409, 'FL220905', '班级编号已存在')
    }
    const klass = {
      classId: nextId('cls'),
      ...payload,
      capacity: toNumber(payload.capacity, 1),
      studentCount: 0,
      courseName: state.courses.find(item => item.courseId === payload.courseId)?.name || '',
      teacherName: state.meta.teachers.find(item => item.teacherId === payload.teacherId)?.name || '',
      status: 'DRAFT',
      publishStatus: 'UNPUBLISHED',
      version: 1
    }
    state.classes.unshift(klass)
    return clone(klass)
  })
  route('PATCH', /^\/api\/edu\/academic\/classes\/([^/]+)$/, (m, query, payload) => {
    const klass = state.classes.find(item => item.classId === m[1])
    if (!klass) {
      throw fail(404, 'FL220906', '班级不存在')
    }
    Object.assign(klass, payload, {
      capacity: payload.capacity !== undefined ? toNumber(payload.capacity, klass.capacity) : klass.capacity,
      version: klass.version + 1
    })
    return clone(klass)
  })
  route('POST', /^\/api\/edu\/academic\/classes\/([^/]+)\/students$/, (m, query, payload) => {
    const klass = state.classes.find(item => item.classId === m[1])
    if (!klass) {
      throw fail(404, 'FL220906', '班级不存在')
    }
    requireFields(payload, ['action', 'studentIds'])
    if (!['ADD', 'REMOVE'].includes(payload.action)) {
      throw fail(400, 'FL100400', 'action 仅支持 ADD 或 REMOVE')
    }
    const failedItems = []
    let succeeded = 0
    if (payload.action === 'ADD') {
      const current = state.students.filter(item => item.classId === klass.classId).length
      if (current + payload.studentIds.length > klass.capacity) {
        throw fail(422, 'FL220907', `班级容量不足：剩余 ${klass.capacity - current} 个名额`)
      }
    }
    payload.studentIds.forEach(studentId => {
      const student = state.students.find(item => item.studentId === studentId)
      if (!student) {
        failedItems.push({ studentId, studentNo: '', code: 'FL220411', message: '学生不存在' })
        return
      }
      if (payload.action === 'ADD' && student.campusId !== klass.campusId) {
        failedItems.push({ studentId, studentNo: student.studentNo, code: 'FL220401', message: '跨校区编班被拒绝' })
        return
      }
      if (payload.action === 'ADD' && student.registrationStatus !== 'REGISTERED') {
        failedItems.push({ studentId, studentNo: student.studentNo, code: 'FL220908', message: '学生本学期未注册，不能编入教学班' })
        return
      }
      if (klass.classType === 'ADMIN') {
        student.classId = payload.action === 'ADD' ? klass.classId : ''
        student.className = payload.action === 'ADD' ? klass.className : ''
      } else if (payload.action === 'ADD') {
        klass.memberIds = [...new Set([...(klass.memberIds || []), student.studentId])]
      } else {
        klass.memberIds = (klass.memberIds || []).filter(id => id !== student.studentId)
      }
      student.version += 1
      succeeded += 1
    })
    if (klass.classType === 'ADMIN') {
      klass.studentCount = state.students.filter(item => item.classId === klass.classId).length
    } else {
      klass.studentCount = Math.max(0, klass.studentCount + (payload.action === 'ADD' ? succeeded : -succeeded))
    }
    return { total: payload.studentIds.length, succeeded, failed: failedItems.length, failedItems }
  })

  route('GET', /^\/api\/edu\/academic\/schedules$/, (m, query) => {
    const items = state.schedules.filter(item =>
      (!query.term || item.term === query.term)
      && (!query.classId || item.classId === query.classId)
      && (!query.teacherId || item.teacherId === query.teacherId)
      && (!query.roomId || item.roomId === query.roomId)
      && (!query.weekday || Number(item.weekday) === Number(query.weekday))
      && (!query.status || item.status === query.status)
    )
    return pageOf(items, query, 50)
  })
  route('POST', /^\/api\/edu\/academic\/schedules$/, (m, query, payload) => {
    requireFields(payload, ['term', 'classId', 'teacherId', 'weekday', 'periodStart',
      'periodEnd', 'weekStart', 'weekEnd', 'weekPattern'])
    const klass = state.classes.find(item => item.classId === payload.classId)
    if (!klass) {
      throw fail(404, 'FL220906', '教学班不存在')
    }
    if (termIndex(payload.term) < termIndex(state.meta.currentTerm)) {
      throw fail(409, 'FL220221', '学期已关闭，不可排课')
    }
    const candidate = {
      scheduleId: nextId('sch'),
      scheduleNo: nextNo('SCH'),
      ...payload,
      className: klass.className,
      courseId: klass.courseId,
      courseName: klass.courseName,
      teacherName: state.meta.teachers.find(item => item.teacherId === payload.teacherId)?.name || '',
      campusId: klass.campusId,
      roomName: state.meta.rooms.find(item => item.roomId === payload.roomId)?.name || payload.roomText || '',
      roomCapacity: state.meta.rooms.find(item => item.roomId === payload.roomId)?.capacity || 0,
      weekSet: payload.weeks || [],
      status: 'DRAFT',
      conflictStatus: 'NONE',
      supersedesScheduleId: '',
      supersededBy: '',
      adjustReason: '',
      publishedAt: '',
      version: 1
    }
    const conflicts = conflictsFor(candidate)
    if (conflicts.length) {
      throw fail(409, 'FL220221', '教师、班级或教室存在排课冲突', {
        conflicts, suggestions: suggestionsFor(candidate)
      })
    }
    state.schedules.unshift(candidate)
    return clone(candidate)
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/conflicts\/check$/, (m, query, payload) => {
    requireFields(payload, ['term', 'classId', 'teacherId', 'weekday', 'periodStart',
      'periodEnd', 'weekStart', 'weekEnd', 'weekPattern'])
    const conflicts = conflictsFor({ ...payload, scheduleId: 'probe' }, payload.excludeScheduleId || '')
    return { hasConflict: conflicts.length > 0, conflicts, suggestions: suggestionsFor(payload) }
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/batch$/, (m, query, payload) => {
    requireFields(payload, ['term', 'items'])
    const created = []
    const conflicts = []
    payload.items.forEach((item, index) => {
      try {
        const klass = state.classes.find(entry => entry.classId === item.classId)
        if (!klass) {
          throw fail(404, 'FL220906', '教学班不存在')
        }
        const candidate = {
          scheduleId: nextId('sch'),
          scheduleNo: nextNo('SCH'),
          ...item,
          className: klass.className,
          courseName: klass.courseName,
          teacherName: state.meta.teachers.find(entry => entry.teacherId === item.teacherId)?.name || '',
          campusId: klass.campusId,
          weekSet: item.weeks || [],
          status: 'DRAFT',
          conflictStatus: 'NONE',
          version: 1
        }
        const found = conflictsFor(candidate)
        if (found.length) {
          conflicts.push({ index, classId: item.classId, code: 'FL220221', message: '排课冲突', conflicts: found })
          return
        }
        if (!payload.dryRun) {
          state.schedules.unshift(candidate)
        }
        created.push(clone(candidate))
      } catch (error) {
        conflicts.push({ index, classId: item.classId, code: error.code || 'FL220221', message: error.message, conflicts: [] })
      }
    })
    return {
      total: payload.items.length,
      succeeded: created.length,
      conflicted: conflicts.length,
      created,
      conflicts,
      elapsedMs: 42
    }
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/([^/]+)\/adjust$/, (m, query, payload) => {
    const original = state.schedules.find(item => item.scheduleId === m[1])
    if (!original) {
      throw fail(404, 'FL220910', '排课记录不存在')
    }
    requireFields(payload, ['reason'])
    const candidate = {
      ...clone(original),
      scheduleId: nextId('sch'),
      scheduleNo: nextNo('SCH'),
      weekday: payload.weekday ?? original.weekday,
      periodStart: payload.periodStart ?? original.periodStart,
      periodEnd: payload.periodEnd ?? original.periodEnd,
      weekStart: payload.weekStart ?? original.weekStart,
      weekEnd: payload.weekEnd ?? original.weekEnd,
      weekPattern: payload.weekPattern || original.weekPattern,
      roomId: payload.roomId !== undefined ? payload.roomId : original.roomId,
      roomText: payload.roomText || original.roomText || '',
      roomName: payload.roomId
        ? state.meta.rooms.find(item => item.roomId === payload.roomId)?.name || original.roomName
        : (payload.roomText || original.roomName),
      conflictStatus: 'NONE',
      status: 'DRAFT',
      supersedesScheduleId: original.scheduleId,
      supersededBy: '',
      adjustReason: payload.reason,
      publishedAt: '',
      version: 1
    }
    const conflicts = conflictsFor(candidate)
    if (conflicts.length) {
      throw fail(409, 'FL220221', '调课后存在排课冲突', { conflicts, suggestions: suggestionsFor(candidate) })
    }
    original.status = 'ADJUSTED'
    original.supersededBy = candidate.scheduleId
    original.version += 1
    state.schedules.unshift(candidate)
    return clone(candidate)
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/([^/]+)\/substitute$/, (m, query, payload) => {
    const original = state.schedules.find(item => item.scheduleId === m[1])
    if (!original) {
      throw fail(404, 'FL220910', '排课记录不存在')
    }
    requireFields(payload, ['teacherId', 'reason'])
    const candidate = {
      ...clone(original),
      scheduleId: nextId('sch'),
      scheduleNo: nextNo('SCH'),
      teacherId: payload.teacherId,
      teacherName: state.meta.teachers.find(item => item.teacherId === payload.teacherId)?.name || '',
      status: 'DRAFT',
      conflictStatus: 'NONE',
      supersedesScheduleId: original.scheduleId,
      supersededBy: '',
      adjustReason: payload.reason,
      publishedAt: '',
      version: 1
    }
    const conflicts = conflictsFor(candidate)
    if (conflicts.length) {
      throw fail(409, 'FL220221', '代课教师存在排课冲突', { conflicts, suggestions: suggestionsFor(candidate) })
    }
    original.status = 'ADJUSTED'
    original.supersededBy = candidate.scheduleId
    original.version += 1
    state.schedules.unshift(candidate)
    return clone(candidate)
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/([^/]+)\/cancel$/, (m, query, payload) => {
    const schedule = state.schedules.find(item => item.scheduleId === m[1])
    if (!schedule) {
      throw fail(404, 'FL220910', '排课记录不存在')
    }
    requireFields(payload, ['reason'])
    schedule.status = 'CANCELLED'
    schedule.cancelReason = payload.reason
    schedule.version += 1
    return clone(schedule)
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/publish$/, (m, query, payload) => {
    requireFields(payload, ['term'])
    const targets = state.schedules.filter(item => item.term === payload.term
      && (!payload.classIds?.length || payload.classIds.includes(item.classId))
      && (!payload.campusId || item.campusId === payload.campusId)
      && item.status !== 'CANCELLED')
    const blocked = targets.filter(item => item.conflictStatus === 'DETECTED')
    if (blocked.length) {
      throw fail(409, 'FL220221', '存在未解决的排课冲突，发布被拦截', {
        blocked: blocked.map(item => ({ scheduleId: item.scheduleId, code: 'FL220221', message: '教师/班级/教室冲突未解决' }))
      })
    }
    targets.forEach(item => {
      item.status = 'PUBLISHED'
      item.publishedAt = nowText()
      item.version += 1
    })
    return {
      term: payload.term,
      classCount: new Set(targets.map(item => item.classId)).size,
      scheduleCount: targets.length,
      blocked: [],
      effectiveAt: todayText()
    }
  })
  route('POST', /^\/api\/edu\/academic\/schedules\/unpublish$/, (m, query, payload) => {
    requireFields(payload, ['term'])
    const targets = state.schedules.filter(item => item.term === payload.term
      && (!payload.classIds?.length || payload.classIds.includes(item.classId)))
    targets.forEach(item => {
      if (item.status === 'PUBLISHED') {
        item.status = 'DRAFT'
      }
    })
    return {
      term: payload.term,
      classCount: new Set(targets.map(item => item.classId)).size,
      scheduleCount: targets.length,
      blocked: [],
      effectiveAt: todayText()
    }
  })
  route('GET', /^\/api\/edu\/academic\/timetables$/, (m, query) => {
    if (!query.term || !query.week) {
      throw fail(400, 'FL100400', 'term 与 week 为必填参数')
    }
    const week = Number(query.week)
    const items = state.schedules.filter(item => item.term === query.term
      && item.status !== 'CANCELLED'
      && (!query.classId || item.classId === query.classId)
      && (!query.teacherId || item.teacherId === query.teacherId)
      && expandWeeks(item).includes(week))
    const viewType = query.classId ? 'CLASS' : query.teacherId ? 'TEACHER' : 'STUDENT'
    return {
      term: query.term,
      week,
      viewType,
      targetId: query.classId || query.teacherId || query.studentId || '',
      items: items.map(item => ({
        scheduleId: item.scheduleId,
        courseName: item.courseName,
        teacherName: item.teacherName,
        className: item.className,
        roomName: item.roomName || item.roomText || '',
        weekday: item.weekday,
        periodStart: item.periodStart,
        periodEnd: item.periodEnd,
        weekPattern: item.weekPattern,
        status: item.status,
        isSubstitute: Boolean(item.supersedesScheduleId)
      })),
      conflicts: items.filter(item => item.conflictStatus === 'DETECTED').map(item => ({
        type: 'TEACHER',
        scheduleId: item.scheduleId,
        conflictingScheduleId: '',
        courseName: item.courseName,
        className: item.className,
        teacherName: item.teacherName,
        roomName: item.roomName,
        weekday: item.weekday,
        periodStart: item.periodStart,
        periodEnd: item.periodEnd,
        weekOverlap: expandWeeks(item),
        detail: '该排课存在未解决冲突'
      }))
    }
  })

  route('GET', /^\/api\/edu\/academic\/exams$/, (m, query) => {
    const items = state.academicExams.filter(item =>
      (!query.term || item.term === query.term)
      && (!query.classId || item.classId === query.classId)
      && (!query.examDate || item.examDate === query.examDate)
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/edu\/academic\/exams$/, (m, query, payload) => {
    requireFields(payload, ['term', 'classId', 'courseId', 'examType', 'examDate',
      'startTime', 'endTime', 'invigilatorIds'])
    const klass = state.classes.find(item => item.classId === payload.classId)
    const course = state.courses.find(item => item.courseId === payload.courseId)
    if (!klass || !course) {
      throw fail(422, 'FL220911', '教学班或课程不存在')
    }
    const duplicate = state.academicExams.find(item => item.term === payload.term
      && item.classId === payload.classId && item.examDate === payload.examDate
      && item.startTime === payload.startTime && item.status !== 'CANCELLED')
    if (duplicate) {
      throw fail(409, 'FL220912', '该班级同一时段已有考试安排')
    }
    const exam = {
      examId: nextId('exam'),
      examNo: nextNo('EXM'),
      term: payload.term,
      courseId: payload.courseId,
      courseName: course.name,
      classId: payload.classId,
      className: klass.className,
      examType: payload.examType,
      examDate: payload.examDate,
      startTime: payload.startTime,
      endTime: payload.endTime,
      roomId: payload.roomId || '',
      roomText: payload.roomText || state.meta.rooms.find(item => item.roomId === payload.roomId)?.name || '',
      invigilatorIds: payload.invigilatorIds,
      studentCount: toNumber(payload.studentCount, klass.studentCount || 0),
      status: 'PLANNED'
    }
    state.academicExams.unshift(exam)
    return clone(exam)
  })
  route('POST', /^\/api\/edu\/academic\/exams\/([^/]+)\/publish$/, m => {
    const exam = state.academicExams.find(item => item.examId === m[1])
    if (!exam) {
      throw fail(404, 'FL220913', '考试安排不存在')
    }
    if (exam.status !== 'PLANNED') {
      throw fail(409, 'FL220914', '仅已计划考试可发布')
    }
    exam.status = 'PUBLISHED'
    return clone(exam)
  })
  route('POST', /^\/api\/edu\/academic\/exams\/([^/]+)\/cancel$/, (m, query, payload) => {
    const exam = state.academicExams.find(item => item.examId === m[1])
    if (!exam) {
      throw fail(404, 'FL220913', '考试安排不存在')
    }
    requireFields(payload, ['reason'])
    exam.status = 'CANCELLED'
    exam.cancelReason = payload.reason
    return clone(exam)
  })

  /* ------------------------------ 收费 ------------------------------ */

  route('GET', /^\/api\/fin\/education\/fee-items$/, (m, query) => {
    const items = state.feeItems.filter(item =>
      (!query.term || item.term === query.term)
      && (!query.level || item.level === query.level)
      && (!query.majorCode || item.majorCode === query.majorCode)
      && (!query.feeType || item.feeType === query.feeType)
      && (!query.status || item.status === query.status)
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/fin\/education\/fee-items$/, (m, query, payload) => {
    requireFields(payload, ['itemCode', 'name', 'feeType', 'level', 'amount', 'invoiceType'])
    if (state.feeItems.some(item => item.itemCode === payload.itemCode)) {
      throw fail(409, 'FL240901', '收费项目编码已存在')
    }
    const item = {
      itemId: nextId('fi'),
      ...payload,
      amount: toNumber(payload.amount, 0),
      currency: payload.currency || 'CNY',
      status: payload.status || 'ACTIVE',
      version: 1
    }
    state.feeItems.unshift(item)
    return clone(item)
  })
  route('PATCH', /^\/api\/fin\/education\/fee-items\/([^/]+)$/, (m, query, payload) => {
    const item = state.feeItems.find(entry => entry.itemId === m[1])
    if (!item) {
      throw fail(404, 'FL240902', '收费项目不存在')
    }
    Object.assign(item, payload, {
      amount: payload.amount !== undefined ? toNumber(payload.amount, item.amount) : item.amount,
      version: item.version + 1
    })
    return clone(item)
  })

  route('POST', /^\/api\/fin\/education\/bills\/batch$/, (m, query, payload) => {
    requireFields(payload, ['term', 'feeItemIds', 'dueDate'])
    if (!Array.isArray(payload.feeItemIds) || !payload.feeItemIds.length) {
      throw fail(400, 'FL100400', '至少选择一个收费项目')
    }
    if (payload.batchNo) {
      const existing = state.billBatches.find(item => item.batchNo === payload.batchNo)
      if (existing) {
        return clone(existing)
      }
    }
    const items = payload.feeItemIds.map(feeItemById)
    const targets = state.students.filter(student => {
      if (payload.studentIds?.length) {
        return payload.studentIds.includes(student.studentId)
      }
      const statuses = payload.includeStatuses || ['ENROLLED']
      return statuses.includes(student.status)
        && (!payload.campusIds?.length || payload.campusIds.includes(student.campusId))
        && (!payload.grades?.length || payload.grades.includes(student.grade))
        && (!payload.majorCodes?.length || payload.majorCodes.includes(student.majorCode))
        && (!payload.classIds?.length || payload.classIds.includes(student.classId))
    })
    if (targets.length > 5000) {
      throw fail(422, 'FL240903', '单批学生数超过 5000 上限')
    }
    const batchNo = payload.batchNo || `BB${todayText().replace(/-/g, '')}${String(state.billBatches.length + 1).padStart(4, '0')}`
    let succeeded = 0
    let skipped = 0
    let totalAmount = 0
    const failedItems = []
    targets.forEach(student => {
      const existing = state.bills.find(bill => bill.studentId === student.studentId
        && bill.term === payload.term && bill.batchNo === batchNo)
      if (existing) {
        skipped += 1
        return
      }
      const applicable = items.filter(item => !item.majorCode || item.majorCode === student.majorCode)
      if (!applicable.length) {
        skipped += 1
        return
      }
      const lines = applicable.map((item, index) => ({
        billLineId: nextId('bl'),
        lineNo: index + 1,
        feeItemId: item.itemId,
        itemName: item.name,
        feeType: item.feeType,
        quantity: 1,
        unitPrice: item.amount,
        amount: item.amount,
        reductionAmount: 0,
        payableAmount: item.amount,
        refundRuleCode: item.refundRuleCode || 'FULL'
      }))
      const total = round4(lines.reduce((sum, line) => sum + line.amount, 0))
      const bill = {
        billId: nextId('bill'),
        billNo: nextNo('TBL'),
        studentId: student.studentId,
        studentNo: student.studentNo,
        campusId: student.campusId,
        departmentId: student.departmentId,
        majorCode: student.majorCode,
        grade: student.grade,
        term: payload.term,
        billType: 'TERM',
        totalAmount: total,
        reductionAmount: 0,
        payableAmount: total,
        paidAmount: 0,
        refundedAmount: 0,
        status: payload.dueDate < todayText() ? 'OVERDUE' : 'ISSUED',
        paymentStatus: 'UNPAID',
        dueDate: payload.dueDate,
        issuedAt: nowText(),
        batchNo,
        sourceType: 'TERM',
        arInvoiceId: '',
        arSyncStatus: 'PENDING',
        currency: 'CNY',
        version: 1,
        lines,
        studentName: student.name
      }
      state.bills.unshift(bill)
      succeeded += 1
      totalAmount = round4(totalAmount + total)
      syncStudentFee(student.studentId)
    })
    const result = {
      batchNo,
      total: targets.length,
      succeeded,
      skipped,
      failed: failedItems.length,
      totalAmount,
      elapsedMs: 12,
      status: failedItems.length ? 'PARTIAL_FAILED' : 'COMPLETED',
      failedItems
    }
    const existingBatch = state.billBatches.find(item => item.batchNo === batchNo)
    if (existingBatch) {
      Object.assign(existingBatch, result)
    } else {
      state.billBatches.unshift({ ...result, term: payload.term, createdAt: nowText(), dueDate: payload.dueDate, feeItemIds: payload.feeItemIds })
    }
    return result
  })
  route('GET', /^\/api\/fin\/education\/bill-batches\/([^/]+)$/, m => {
    const batch = state.billBatches.find(item => item.batchNo === m[1])
    if (!batch) {
      throw fail(404, 'FL240904', '出账批次不存在')
    }
    return clone(batch)
  })
  route('GET', /^\/api\/fin\/education\/bills$/, (m, query) => {
    const dueFilter = query['filter[dueDate]'] || ''
    let dueLimit = ''
    if (dueFilter.startsWith('lte:')) {
      dueLimit = dueFilter.slice(4)
    }
    const items = state.bills.filter(item =>
      (!query.term || item.term === query.term)
      && (!query.campusId || item.campusId === query.campusId)
      && (!query.studentNo || item.studentNo.includes(query.studentNo))
      && (!query.status || item.status === query.status)
      && (!query.paymentStatus || item.paymentStatus === query.paymentStatus)
      && (!dueLimit || item.dueDate <= dueLimit)
    )
    return pageOf(items, query)
  })
  route('POST', /^\/api\/fin\/education\/bills$/, (m, query, payload) => {
    requireFields(payload, ['term', 'billType', 'items', 'dueDate'])
    if (!payload.studentId && !payload.applicantRef) {
      throw fail(400, 'FL100400', 'studentId 与 applicantRef 至少提供一个')
    }
    const student = payload.studentId ? studentById(payload.studentId) : null
    const lines = payload.items.map((entry, index) => {
      const item = feeItemById(entry.feeItemId)
      const amount = round4(toNumber(entry.amount, item.amount * toNumber(entry.quantity, 1)))
      return {
        billLineId: nextId('bl'),
        lineNo: index + 1,
        feeItemId: item.itemId,
        itemName: item.name,
        feeType: item.feeType,
        quantity: toNumber(entry.quantity, 1),
        unitPrice: toNumber(entry.unitPrice, item.amount),
        amount,
        reductionAmount: 0,
        payableAmount: amount,
        refundRuleCode: item.refundRuleCode || 'FULL'
      }
    })
    if (!lines.length) {
      throw fail(400, 'FL100400', '账单至少包含一条明细')
    }
    const total = round4(lines.reduce((sum, line) => sum + line.amount, 0))
    const bill = {
      billId: nextId('bill'),
      billNo: nextNo('TBL'),
      studentId: payload.studentId || '',
      studentNo: student?.studentNo || '',
      applicantRef: payload.applicantRef || '',
      campusId: student?.campusId || 'c_yl',
      departmentId: student?.departmentId || '',
      majorCode: student?.majorCode || '',
      grade: student?.grade || '',
      term: payload.term,
      billType: payload.billType,
      totalAmount: total,
      reductionAmount: 0,
      payableAmount: total,
      paidAmount: 0,
      refundedAmount: 0,
      status: payload.dueDate < todayText() ? 'OVERDUE' : 'ISSUED',
      paymentStatus: 'UNPAID',
      dueDate: payload.dueDate,
      issuedAt: nowText(),
      batchNo: '',
      sourceType: payload.sourceType || 'MANUAL',
      arInvoiceId: '',
      arSyncStatus: 'PENDING',
      currency: 'CNY',
      version: 1,
      lines,
      studentName: student?.name || ''
    }
    state.bills.unshift(bill)
    if (payload.studentId) {
      syncStudentFee(payload.studentId)
    }
    return clone(bill)
  })
  route('GET', /^\/api\/fin\/education\/bills\/([^/]+)$/, m => {
    const bill = billById(m[1])
    return clone({
      ...bill,
      payments: state.payments.filter(item => item.billId === bill.billId),
      reductions: state.reductions.filter(item => item.billId === bill.billId),
      refunds: state.refunds.filter(item => item.billId === bill.billId)
    })
  })
  route('POST', /^\/api\/fin\/education\/bills\/([^/]+)\/cancel$/, (m, query, payload) => {
    const bill = billById(m[1])
    if (bill.paidAmount > EPS) {
      throw fail(409, 'FL240411', '账单已有成功缴费，不可作废')
    }
    requireFields(payload, ['reason'])
    bill.status = 'CANCELLED'
    bill.cancelReason = payload.reason
    bill.version += 1
    syncStudentFee(bill.studentId)
    return clone(bill)
  })
  route('POST', /^\/api\/fin\/education\/bills\/([^/]+)\/recalculate$/, m => {
    const bill = billById(m[1])
    const applied = state.reductions.filter(item => item.billId === bill.billId
      && ['APPROVED', 'APPLIED'].includes(item.status))
    bill.reductionAmount = round4(applied.reduce((sum, item) => sum + toNumber(item.amount, 0), 0))
    recalcBill(bill)
    bill.version += 1
    return clone(bill)
  })

  route('GET', /^\/api\/fin\/education\/payments$/, (m, query) => {
    const items = state.payments.filter(item =>
      (!query.billId || item.billId === query.billId)
      && (!query.studentNo || item.studentNo.includes(query.studentNo))
      && (!query.channel || item.channel === query.channel)
      && (!query.status || item.status === query.status)
      && (!query.batchNo || item.batchNo === query.batchNo)
    )
    return pageOf(sortByDesc(items, 'paidAt'), query)
  })
  route('POST', /^\/api\/fin\/education\/payments$/, (m, query, payload) => {
    requireFields(payload, ['billId', 'amount', 'channel'])
    const bill = billById(payload.billId)
    if (['CANCELLED', 'PAID', 'REFUNDED'].includes(bill.status)) {
      throw fail(422, 'FL240412', '账单已作废、已缴清或已退费，不能收款')
    }
    const amount = toNumber(payload.amount, 0)
    if (amount <= 0) {
      throw fail(400, 'FL240413', '收款金额必须大于 0')
    }
    const outstanding = round4(bill.payableAmount - bill.paidAmount)
    if (amount > outstanding + EPS) {
      throw fail(422, 'FL240414', `收款金额超过应收余额 ${outstanding}`)
    }
    if (payload.channelTradeNo && state.payments.some(item => item.channelTradeNo === payload.channelTradeNo)) {
      throw fail(409, 'FL240415', '渠道流水号已存在，禁止重复入账')
    }
    const payment = {
      paymentId: nextId('pay'),
      paymentNo: nextNo('TPY'),
      billId: bill.billId,
      studentId: bill.studentId,
      studentNo: bill.studentNo,
      amount,
      currency: 'CNY',
      channel: payload.channel,
      channelTradeNo: payload.channelTradeNo || '',
      paidAt: payload.paidAt || nowText(),
      status: 'SUCCESS',
      batchNo: '',
      receiptNo: '',
      receiptStatus: 'NONE',
      operatorName: payload.operatorName || '当前用户',
      remark: payload.remark || ''
    }
    state.payments.unshift(payment)
    bill.paidAmount = round4(bill.paidAmount + amount)
    recalcBill(bill)
    return {
      paymentId: payment.paymentId,
      paymentNo: payment.paymentNo,
      billId: bill.billId,
      amount,
      status: 'SUCCESS',
      paidAt: payment.paidAt,
      billStatus: bill.status,
      paymentStatus: bill.paymentStatus,
      payableAmount: bill.payableAmount,
      paidAmount: bill.paidAmount,
      receiptStatus: payment.receiptStatus,
      receiptNo: payment.receiptNo
    }
  })
  route('POST', /^\/api\/fin\/education\/payments\/batch-deduct$/, (m, query, payload) => {
    requireFields(payload, ['term', 'deductDate'])
    const targets = state.bills.filter(bill => bill.term === payload.term
      && bill.status !== 'CANCELLED'
      && bill.payableAmount - bill.paidAmount > EPS
      && (payload.billIds?.length ? payload.billIds.includes(bill.billId) : true)
      && (!payload.campusIds?.length || payload.campusIds.includes(bill.campusId))
      && (!payload.grades?.length || payload.grades.includes(bill.grade))
    )
    if (!targets.length) {
      throw fail(409, 'FL240416', '没有可代扣的未缴账单')
    }
    if (targets.length > 5000) {
      throw fail(422, 'FL240903', '单批代扣账单数超过 5000 上限')
    }
    const batchNo = payload.batchNo || `BD${todayText().replace(/-/g, '')}${String(state.deductBatches.length + 1).padStart(4, '0')}`
    const failedItems = []
    let succeeded = 0
    let totalAmount = 0
    targets.forEach((bill, index) => {
      const amount = round4(bill.payableAmount - bill.paidAmount)
      totalAmount = round4(totalAmount + amount)
      // 演示：每 7 笔制造一笔余额不足，用于展示失败重试；不涉及业务规则
      if (index > 0 && index % 7 === 0) {
        failedItems.push({
          studentNo: bill.studentNo, billId: bill.billId, failCode: 'INSUFFICIENT_FUNDS',
          failReason: '银行卡余额不足'
        })
        state.payments.unshift({
          paymentId: nextId('pay'), paymentNo: nextNo('TPY'), billId: bill.billId,
          studentId: bill.studentId, studentNo: bill.studentNo, amount, currency: 'CNY',
          channel: 'BATCH_DEDUCT', channelTradeNo: `BD${batchNo}-${bill.billId}`,
          paidAt: nowText(), status: 'FAILED', batchNo, failCode: 'INSUFFICIENT_FUNDS',
          failReason: '银行卡余额不足', receiptNo: '', receiptStatus: 'NONE',
          operatorName: '批量代扣'
        })
        return
      }
      state.payments.unshift({
        paymentId: nextId('pay'), paymentNo: nextNo('TPY'), billId: bill.billId,
        studentId: bill.studentId, studentNo: bill.studentNo, amount, currency: 'CNY',
        channel: 'BATCH_DEDUCT', channelTradeNo: `BD${batchNo}-${bill.billId}`,
        paidAt: nowText(), status: 'SUCCESS', batchNo, receiptNo: '',
        receiptStatus: 'NONE', operatorName: '批量代扣'
      })
      bill.paidAmount = round4(bill.paidAmount + amount)
      recalcBill(bill)
      succeeded += 1
    })
    const result = {
      batchNo,
      total: targets.length,
      submitted: targets.length,
      succeeded,
      failed: failedItems.length,
      successRate: targets.length ? Number((succeeded / targets.length).toFixed(4)) : 0,
      totalAmount,
      status: failedItems.length ? 'PARTIAL_FAILED' : 'COMPLETED',
      failedItems
    }
    state.deductBatches.unshift({ ...result, term: payload.term, createdAt: nowText() })
    return result
  })
  route('POST', /^\/api\/fin\/education\/payments\/batch-deduct\/([^/]+)\/retry$/, m => {
    const batch = state.deductBatches.find(item => item.batchNo === m[1])
    if (!batch) {
      throw fail(404, 'FL240417', '代扣批次不存在')
    }
    const failedItems = batch.failedItems || []
    let succeeded = 0
    failedItems.forEach(item => {
      const bill = state.bills.find(entry => entry.billId === item.billId)
      if (!bill) {
        return
      }
      const payment = state.payments.find(entry => entry.billId === bill.billId
        && entry.status === 'FAILED' && entry.batchNo === batch.batchNo)
      if (payment) {
        payment.status = 'SUCCESS'
        payment.failCode = ''
        payment.failReason = ''
      }
      const amount = round4(bill.payableAmount - bill.paidAmount)
      bill.paidAmount = round4(bill.paidAmount + amount)
      recalcBill(bill)
      succeeded += 1
    })
    batch.failedItems = []
    batch.failed = 0
    batch.succeeded = batch.total
    batch.successRate = 1
    batch.status = 'COMPLETED'
    return clone(batch)
  })
  route('POST', /^\/api\/fin\/education\/payments\/([^/]+)\/reverse$/, (m, query, payload) => {
    const payment = state.payments.find(item => item.paymentId === m[1])
    if (!payment) {
      throw fail(404, 'FL240418', '缴费流水不存在')
    }
    if (payment.status !== 'SUCCESS') {
      throw fail(409, 'FL240419', '仅成功缴费可冲正')
    }
    requireFields(payload, ['reason'])
    payment.status = 'REVERSED'
    payment.reverseReason = payload.reason
    const bill = billById(payment.billId)
    bill.paidAmount = round4(Math.max(0, bill.paidAmount - payment.amount))
    recalcBill(bill)
    return clone(payment)
  })
  route('POST', /^\/api\/fin\/education\/payments\/([^/]+)\/receipt$/, (m, query, payload) => {
    const payment = state.payments.find(item => item.paymentId === m[1])
    if (!payment) {
      throw fail(404, 'FL240418', '缴费流水不存在')
    }
    requireFields(payload, ['receiptNo'])
    payment.receiptNo = payload.receiptNo
    payment.receiptStatus = 'MANUAL'
    payment.receiptType = payload.receiptType || 'FINANCIAL_RECEIPT'
    return clone(payment)
  })

  route('POST', /^\/api\/fin\/education\/refunds\/quote$/, (m, query, payload) => {
    requireFields(payload, ['billId', 'refundType', 'calcMode', 'effectiveDate'])
    if (payload.calcMode === 'BY_COURSE_HOURS') {
      requireFields(payload, ['consumedHours', 'totalHours'])
    }
    if (payload.calcMode === 'CUSTOM') {
      requireFields(payload, ['customAmount'])
    }
    return computeQuote(payload)
  })
  route('GET', /^\/api\/fin\/education\/refunds$/, (m, query) => {
    const items = state.refunds.filter(item =>
      (!query.billId || item.billId === query.billId)
      && (!query.term || item.term === query.term)
      && (!query.status || item.status === query.status)
    )
    return pageOf(sortByDesc(items, 'refundNo'), query)
  })
  route('POST', /^\/api\/fin\/education\/refunds$/, (m, query, payload) => {
    requireFields(payload, ['billId', 'refundType', 'calcMode', 'effectiveDate', 'reason'])
    const bill = billById(payload.billId)
    const quote = computeQuote(payload)
    if (quote.refundAmount <= 0) {
      throw fail(422, 'FL240421', '可退金额为 0，不能提交退费')
    }
    const refund = {
      refundId: nextId('ref'),
      refundNo: nextNo('TRF'),
      billId: bill.billId,
      studentId: bill.studentId,
      studentNo: bill.studentNo,
      term: bill.term,
      refundType: payload.refundType,
      calcMode: payload.calcMode,
      baseAmount: quote.baseAmount,
      consumedHours: quote.consumedHours,
      totalHours: quote.totalHours,
      refundRatio: quote.refundRatio,
      refundAmount: quote.refundAmount,
      deductedAmount: quote.deductedAmount,
      effectiveDate: payload.effectiveDate,
      status: 'PENDING_APPROVAL',
      approvalChain: [],
      originalPaymentId: payload.originalPaymentId || '',
      payeeChannel: payload.payeeChannel || 'ORIGINAL',
      payeeAccountMasked: payload.payeeAccount
        ? `**** ${String(payload.payeeAccount).slice(-4)}`
        : '',
      invoiceAction: payload.invoiceAction || 'NONE',
      invoiceNo: '',
      paidAt: '',
      voucherNo: '',
      reason: payload.reason,
      applicantName: payload.operatorName || '当前用户',
      version: 1
    }
    state.refunds.unshift(refund)
    return clone(refund)
  })
  route('POST', /^\/api\/fin\/education\/refunds\/([^/]+)\/approve$/, (m, query, payload) => {
    const refund = state.refunds.find(item => item.refundId === m[1])
    if (!refund) {
      throw fail(404, 'FL240422', '退费单不存在')
    }
    if (refund.status !== 'PENDING_APPROVAL') {
      throw fail(409, 'FL240423', '仅待审批退费单可审批')
    }
    refund.approvalChain.push({
      level: refund.approvalChain.length + 1,
      node: '财务终审',
      approverId: payload.approverId || 'current',
      approverName: payload.approverName || '当前用户',
      decision: payload.decision,
      comment: payload.comment || '',
      at: nowText()
    })
    refund.status = payload.decision === 'APPROVED' ? 'APPROVED' : 'REJECTED'
    refund.version += 1
    return clone(refund)
  })
  route('POST', /^\/api\/fin\/education\/refunds\/([^/]+)\/confirm-paid$/, (m, query, payload) => {
    const refund = state.refunds.find(item => item.refundId === m[1])
    if (!refund) {
      throw fail(404, 'FL240422', '退费单不存在')
    }
    if (refund.status !== 'APPROVED') {
      throw fail(409, 'FL240424', '仅已批准退费单可确认退回')
    }
    requireFields(payload, ['voucherNo', 'paidAt'])
    refund.status = 'PAID'
    refund.voucherNo = payload.voucherNo
    refund.paidAt = payload.paidAt
    refund.invoiceAction = payload.invoiceAction || refund.invoiceAction
    const bill = billById(refund.billId)
    bill.refundedAmount = round4(bill.refundedAmount + refund.refundAmount)
    recalcBill(bill)
    if (refund.invoiceAction === 'RED_FLUSH' && refund.originalPaymentId) {
      const payment = state.payments.find(item => item.paymentId === refund.originalPaymentId)
      if (payment) {
        payment.receiptStatus = 'RED_FLUSHED'
        const invoice = state.invoices.find(item => item.paymentId === payment.paymentId)
        if (invoice) {
          invoice.status = 'RED_FLUSHED'
          invoice.redFlushedAt = nowText()
        }
      }
    }
    refund.version += 1
    return clone(refund)
  })
  route('POST', /^\/api\/fin\/education\/refunds\/([^/]+)\/retry$/, m => {
    const refund = state.refunds.find(item => item.refundId === m[1])
    if (!refund) {
      throw fail(404, 'FL240422', '退费单不存在')
    }
    if (refund.status !== 'FAILED') {
      throw fail(409, 'FL240425', '仅退回失败可重试')
    }
    refund.status = 'PAID'
    refund.paidAt = nowText()
    return clone(refund)
  })

  route('GET', /^\/api\/fin\/education\/reductions$/, (m, query) => {
    const items = state.reductions.filter(item =>
      (!query.studentNo || item.studentNo.includes(query.studentNo))
      && (!query.term || item.term === query.term)
      && (!query.status || item.status === query.status)
    )
    return pageOf(sortByDesc(items, 'reductionNo'), query)
  })
  route('POST', /^\/api\/fin\/education\/reductions$/, (m, query, payload) => {
    requireFields(payload, ['studentId', 'term', 'reductionType'])
    const student = studentById(payload.studentId)
    if (student.feeStatus === 'CLEAR' && !payload.billId) {
      throw fail(422, 'FL240431', '学生本学期已缴清且未指定账单，无需减免')
    }
    const reduction = {
      reductionId: nextId('red'),
      reductionNo: nextNo('RDC'),
      studentId: student.studentId,
      studentNo: student.studentNo,
      billId: payload.billId || '',
      feeItemId: payload.feeItemId || '',
      term: payload.term,
      reductionType: payload.reductionType,
      amount: toNumber(payload.amount, 0),
      ratio: toNumber(payload.ratio, 0),
      deferToDate: payload.deferToDate || '',
      status: 'PENDING_APPROVAL',
      reason: payload.reason || '',
      approvalChain: [],
      version: 1
    }
    state.reductions.unshift(reduction)
    return clone(reduction)
  })
  route('POST', /^\/api\/fin\/education\/reductions\/([^/]+)\/approve$/, (m, query, payload) => {
    const reduction = state.reductions.find(item => item.reductionId === m[1])
    if (!reduction) {
      throw fail(404, 'FL240432', '减免单不存在')
    }
    if (reduction.status !== 'PENDING_APPROVAL') {
      throw fail(409, 'FL240433', '仅待审批减免可审批')
    }
    reduction.approvalChain.push({
      approverId: payload.approverId || 'current',
      approverName: payload.approverName || '当前用户',
      decision: payload.decision,
      comment: payload.comment || '',
      at: nowText()
    })
    if (payload.decision === 'APPROVED') {
      reduction.status = reduction.reductionType === 'DEFER' ? 'DEFERRED' : 'APPLIED'
      if (reduction.billId && reduction.amount > 0) {
        const bill = billById(reduction.billId)
        bill.reductionAmount = round4(bill.reductionAmount + reduction.amount)
        recalcBill(bill)
      }
    } else {
      reduction.status = 'REJECTED'
    }
    reduction.version += 1
    return clone(reduction)
  })

  route('POST', /^\/api\/fin\/education\/invoices$/, (m, query, payload) => {
    requireFields(payload, ['paymentId', 'invoiceType'])
    const payment = state.payments.find(item => item.paymentId === payload.paymentId)
    if (!payment || payment.status !== 'SUCCESS') {
      throw fail(409, 'FL240441', '仅成功缴费可开票')
    }
    if (!['NONE', 'MANUAL'].includes(payment.receiptStatus || 'NONE')) {
      throw fail(409, 'FL240442', '该缴费已开票或已红冲')
    }
    const invoice = {
      invoiceId: nextId('inv'),
      paymentId: payment.paymentId,
      invoiceType: payload.invoiceType,
      invoiceNo: payload.invoiceNo || nextNo('FS'),
      status: 'ISSUED',
      issuedAt: nowText(),
      redFlushedAt: '',
      failReason: ''
    }
    state.invoices.unshift(invoice)
    payment.receiptNo = invoice.invoiceNo
    payment.receiptStatus = 'ISSUED'
    return clone(invoice)
  })
  route('POST', /^\/api\/fin\/education\/invoices\/([^/]+)\/red-flush$/, (m, query, payload) => {
    const invoice = state.invoices.find(item => item.invoiceId === m[1])
    if (!invoice) {
      throw fail(404, 'FL240443', '票据不存在')
    }
    requireFields(payload, ['reason'])
    invoice.status = 'RED_FLUSHED'
    invoice.redFlushedAt = nowText()
    const payment = state.payments.find(item => item.paymentId === invoice.paymentId)
    if (payment) {
      payment.receiptStatus = 'RED_FLUSHED'
    }
    return clone(invoice)
  })

  route('GET', /^\/api\/fin\/education\/arrears$/, (m, query) => computeArrears(query))

  async function handle(path, { method = 'GET', body } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = String(method || 'GET').toUpperCase()
    const payload = body || {}
    if (latency) {
      await delay(latency)
    }
    const hit = routes.find(item => item.method === verb && item.pattern.test(pathname))
    if (!hit) {
      throw fail(404, 'FL100404', `演示数据层未实现该接口：${verb} ${pathname}`)
    }
    const match = pathname.match(hit.pattern)
    return clone(hit.handler(match, query, payload, { verb, pathname }))
  }

  return { handle, state, meta: state.meta }
}

export const mockTransport = createMockTransport(createSeed(), { delay: 60 })
