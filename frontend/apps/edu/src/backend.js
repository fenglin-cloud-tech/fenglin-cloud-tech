// 契约响应归一化：字段名保持 education.openapi.yaml 原样，仅做分页兜底与数值化，
// 避免页面直接依赖可空字段导致渲染异常。

export function toPage(payload, defaultSize = 20) {
  const source = payload || {}
  const items = Array.isArray(source.items) ? source.items : []
  const total = Number(source.total ?? items.length) || 0
  const size = Number(source.size ?? defaultSize) || defaultSize
  const page = Number(source.page ?? 1) || 1
  const pages = Number(source.pages ?? Math.max(1, Math.ceil(total / size))) || 1
  return { items, total, page, size, pages }
}

export function toList(payload) {
  return Array.isArray(payload) ? payload : []
}

function num(value, fallback = 0) {
  const number = Number(value)
  return Number.isFinite(number) ? number : fallback
}

export function toPlan(plan) {
  if (!plan) {
    return null
  }
  const planCount = num(plan.planCount)
  const occupied = num(plan.issuedCount) + num(plan.acceptedCount)
  return {
    ...plan,
    planCount,
    issuedCount: num(plan.issuedCount),
    acceptedCount: num(plan.acceptedCount),
    enrollCount: num(plan.enrollCount),
    deferredCount: num(plan.deferredCount),
    remaining: plan.remaining !== undefined ? num(plan.remaining) : Math.max(0, planCount - occupied),
    occupancy: planCount > 0 ? Math.min(1, occupied / planCount) : 0,
    depositAmount: num(plan.depositAmount),
    minScore: num(plan.minScore)
  }
}

export function toPlanPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toPlan) }
}

export function toApplication(application) {
  if (!application) {
    return null
  }
  return {
    ...application,
    examScore: application.examScore !== undefined ? num(application.examScore) : null,
    interviewScore: application.interviewScore !== undefined ? num(application.interviewScore) : null,
    totalScore: application.totalScore !== undefined ? num(application.totalScore) : null
  }
}

export function toApplicationPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toApplication) }
}

export function toOffer(offer) {
  if (!offer) {
    return null
  }
  return {
    ...offer,
    depositAmount: num(offer.depositAmount),
    paidAmount: num(offer.paidAmount),
    unpaidAmount: Math.max(0, num(offer.depositAmount) - num(offer.paidAmount))
  }
}

export function toOfferPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toOffer) }
}

export function toEnrollmentPage(payload) {
  return toPage(payload)
}

export function toStudent(student) {
  if (!student) {
    return null
  }
  return { ...student }
}

export function toStudentPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toStudent) }
}

export function toBill(bill) {
  if (!bill) {
    return null
  }
  const payable = num(bill.payableAmount)
  const paid = num(bill.paidAmount)
  return {
    ...bill,
    totalAmount: num(bill.totalAmount),
    reductionAmount: num(bill.reductionAmount),
    payableAmount: payable,
    paidAmount: paid,
    refundedAmount: num(bill.refundedAmount),
    arrearsAmount: Math.max(0, payable - paid),
    lines: Array.isArray(bill.lines)
      ? bill.lines.map((line, index) => ({
        ...line,
        lineNo: num(line.lineNo, index + 1),
        quantity: num(line.quantity, 1),
        unitPrice: num(line.unitPrice),
        amount: num(line.amount),
        reductionAmount: num(line.reductionAmount),
        payableAmount: num(line.payableAmount, num(line.amount))
      }))
      : []
  }
}

export function toBillPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toBill) }
}

export function toPayment(payment) {
  if (!payment) {
    return null
  }
  return { ...payment, amount: num(payment.amount) }
}

export function toPaymentPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toPayment) }
}

export function toRefund(refund) {
  if (!refund) {
    return null
  }
  return {
    ...refund,
    baseAmount: num(refund.baseAmount),
    refundAmount: num(refund.refundAmount),
    deductedAmount: num(refund.deductedAmount),
    refundRatio: num(refund.refundRatio),
    consumedHours: num(refund.consumedHours),
    totalHours: num(refund.totalHours)
  }
}

export function toRefundPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toRefund) }
}

export function toReduction(reduction) {
  if (!reduction) {
    return null
  }
  return { ...reduction, amount: num(reduction.amount), ratio: num(reduction.ratio) }
}

export function toReductionPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toReduction) }
}

export function toArrearsPage(payload) {
  const page = toPage(payload)
  return {
    ...page,
    items: page.items.map(item => ({
      ...item,
      payableAmount: num(item.payableAmount),
      paidAmount: num(item.paidAmount),
      arrearsAmount: num(item.arrearsAmount),
      overdueDays: num(item.overdueDays)
    })),
    summary: payload?.summary || { totalArrears: 0, studentCount: 0, byBucket: [] }
  }
}

export function toFunnel(funnel) {
  if (!funnel) {
    return null
  }
  return {
    ...funnel,
    applied: num(funnel.applied),
    reviewPassed: num(funnel.reviewPassed),
    offered: num(funnel.offered),
    confirmed: num(funnel.confirmed),
    enrolled: num(funnel.enrolled),
    conversionRate: num(funnel.conversionRate),
    byChannel: Array.isArray(funnel.byChannel) ? funnel.byChannel : []
  }
}

export function toStatistics(statistics) {
  if (!statistics) {
    return null
  }
  return {
    ...statistics,
    total: num(statistics.total),
    groups: Array.isArray(statistics.groups) ? statistics.groups : []
  }
}

export function toSchedule(schedule) {
  if (!schedule) {
    return null
  }
  return {
    ...schedule,
    weekday: num(schedule.weekday),
    periodStart: num(schedule.periodStart),
    periodEnd: num(schedule.periodEnd),
    weekStart: num(schedule.weekStart),
    weekEnd: num(schedule.weekEnd),
    roomCapacity: num(schedule.roomCapacity)
  }
}

export function toSchedulePage(payload) {
  const page = toPage(payload, 50)
  return { ...page, items: page.items.map(toSchedule) }
}

export function toClass(klass) {
  if (!klass) {
    return null
  }
  return {
    ...klass,
    capacity: num(klass.capacity),
    studentCount: num(klass.studentCount),
    occupancy: num(klass.capacity) > 0 ? num(klass.studentCount) / num(klass.capacity) : 0
  }
}

export function toClassPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toClass) }
}

export function toCourse(course) {
  if (!course) {
    return null
  }
  return {
    ...course,
    credits: num(course.credits),
    totalHours: num(course.totalHours),
    theoryHours: num(course.theoryHours),
    practiceHours: num(course.practiceHours),
    isActive: course.isActive !== false
  }
}

export function toCoursePage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toCourse) }
}

export function toTeachingPlan(plan) {
  if (!plan) {
    return null
  }
  return {
    ...plan,
    credits: num(plan.credits),
    totalHours: num(plan.totalHours),
    weeklyHours: num(plan.weeklyHours),
    startWeek: num(plan.startWeek),
    endWeek: num(plan.endWeek)
  }
}

export function toTeachingPlanPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toTeachingPlan) }
}

export function toExam(exam) {
  if (!exam) {
    return null
  }
  return { ...exam, studentCount: num(exam.studentCount) }
}

export function toExamPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toExam) }
}

export function toFeeItem(item) {
  if (!item) {
    return null
  }
  // 后端返回 feeItemId，页面统一按 itemId 使用
  return { ...item, itemId: item.feeItemId || item.itemId || '', amount: num(item.amount) }
}

export function toFeeItemPage(payload) {
  const page = toPage(payload)
  return { ...page, items: page.items.map(toFeeItem) }
}

export function toQuote(quote) {
  if (!quote) {
    return null
  }
  return {
    ...quote,
    paidNetAmount: num(quote.paidNetAmount),
    baseAmount: num(quote.baseAmount),
    refundAmount: num(quote.refundAmount),
    deductedAmount: num(quote.deductedAmount),
    refundRatio: num(quote.refundRatio),
    consumedHours: num(quote.consumedHours),
    totalHours: num(quote.totalHours),
    breakdown: Array.isArray(quote.breakdown) ? quote.breakdown : []
  }
}

export function toMeta(payload) {
  if (!payload) {
    return {}
  }
  return {
    currentTerm: payload.currentTerm || '',
    campuses: Array.isArray(payload.campuses) ? payload.campuses : [],
    departments: Array.isArray(payload.departments) ? payload.departments : [],
    majors: Array.isArray(payload.majors) ? payload.majors : [],
    terms: Array.isArray(payload.terms) ? payload.terms : [],
    grades: Array.isArray(payload.grades) ? payload.grades : [],
    teachers: Array.isArray(payload.teachers) ? payload.teachers : [],
    rooms: Array.isArray(payload.rooms) ? payload.rooms : [],
    schoolYears: Array.isArray(payload.schoolYears) ? payload.schoolYears : [],
    batches: Array.isArray(payload.batches) ? payload.batches : []
  }
}
