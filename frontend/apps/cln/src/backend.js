// 真实接口适配层：把 healthcare.openapi.yaml 的出参转换为视图模型，把表单字段翻译为契约入参。
// 约定：字段名以契约 1.0.0 为准；枚举只传 code，展示层再取中文；金额为 number，时间为 ISO-8601。
// 演示用补充字段（patientName/departmentName 等）只读取不主动构造，缺失时由视图降级展示 ID。

function num(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : 0
}

function text(value) {
  return value === undefined || value === null ? '' : String(value)
}

function pickFirst(...values) {
  return values.find(value => value !== undefined && value !== null && value !== '')
}

function trimObject(source = {}) {
  const result = {}
  Object.entries(source).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') {
      return
    }
    if (Array.isArray(value) && value.length === 0) {
      return
    }
    result[key] = value
  })
  return result
}

export function pageOf(payload, fallback = {}) {
  if (Array.isArray(payload)) {
    return { items: payload, total: payload.length, page: 1, size: payload.length, pages: 1 }
  }
  const data = payload || {}
  return {
    items: data.items || [],
    total: num(data.total),
    page: num(data.page) || fallback.page || 1,
    size: num(data.size) || fallback.size || 10,
    pages: num(data.pages) || 1
  }
}

export function listOf(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  return payload?.items || []
}

/* ---------- EMPI 患者主索引 ---------- */

export function toPatientCandidate(raw = {}) {
  return {
    patientId: text(raw.patientId),
    patientNo: text(raw.patientNo),
    name: text(raw.name),
    gender: raw.gender || 'UNKNOWN',
    birthDate: text(raw.birthDate),
    idNoMasked: text(raw.idNoMasked),
    matchScore: num(raw.matchScore),
    matchedFields: Array.isArray(raw.matchedFields) ? raw.matchedFields.map(text) : []
  }
}

export function toPatient(raw = {}) {
  if (!raw) {
    return null
  }
  return {
    patientId: text(raw.patientId),
    patientNo: text(raw.patientNo),
    name: text(raw.name),
    gender: raw.gender || 'UNKNOWN',
    birthDate: text(raw.birthDate),
    idNoMasked: text(raw.idNoMasked),
    phoneMasked: text(raw.phoneMasked),
    insuranceType: raw.insuranceType || 'SELF_PAY',
    campusId: text(raw.campusId),
    status: raw.status || 'ACTIVE',
    mergedInto: raw.mergedInto || '',
    version: num(raw.version),
    duplicateCandidates: Array.isArray(raw.duplicateCandidates)
      ? raw.duplicateCandidates.map(toPatientCandidate)
      : []
  }
}

export function toPatientPage(payload) {
  return pageOf(payload)
}

export function toPatientCreateRequest(form = {}) {
  const idNo = text(form.idNo).trim()
  return trimObject({
    name: text(form.name).trim(),
    gender: form.gender || 'UNKNOWN',
    birthDate: form.birthDate || '',
    idType: idNo ? form.idType || '' : '',
    idNo,
    phone: text(form.phone).trim(),
    insuranceType: form.insuranceType || 'SELF_PAY',
    insuranceNo: text(form.insuranceNo).trim(),
    primaryCampusId: form.primaryCampusId || '',
    guardianName: text(form.guardianName).trim(),
    guardianPhone: text(form.guardianPhone).trim(),
    address: form.address && Object.values(form.address).some(Boolean) ? form.address : undefined,
    privacyConsent: Boolean(form.privacyConsent)
  })
}

export function toPatientMatchRequest(form = {}) {
  return trimObject({
    idType: form.idType || '',
    idNo: text(form.idNo).trim(),
    name: text(form.name).trim(),
    gender: form.gender || '',
    birthDate: form.birthDate || '',
    phone: text(form.phone).trim()
  })
}

export function toMatchResponse(raw = {}) {
  return {
    matchType: raw.matchType || 'NONE',
    patient: raw.patient ? toPatient(raw.patient) : null,
    candidates: Array.isArray(raw.candidates) ? raw.candidates.map(toPatientCandidate) : []
  }
}

export function toMergeRequest(form = {}) {
  return trimObject({
    targetPatientId: form.targetPatientId || '',
    reason: text(form.reason).trim(),
    confirmed: Boolean(form.confirmed)
  })
}

export function toMergeResult(raw = {}) {
  return {
    mergeLogId: text(raw.mergeLogId),
    sourcePatientId: text(raw.sourcePatientId),
    targetPatientId: text(raw.targetPatientId),
    affected: {
      visits: num(raw.affected?.visits),
      orders: num(raw.affected?.orders),
      charges: num(raw.affected?.charges)
    },
    mergedAt: text(raw.mergedAt)
  }
}

export function toIdentifierRequest(form = {}) {
  return trimObject({
    idType: form.idType || '',
    idNo: text(form.idNo).trim(),
    issuer: text(form.issuer).trim(),
    isPrimary: Boolean(form.isPrimary)
  })
}

export function toSplitRequest(form = {}) {
  return trimObject({
    reason: text(form.reason).trim(),
    restoreIdentifiers: form.restoreIdentifiers !== false
  })
}

export function toTimelineItem(raw = {}, index = 0) {
  return {
    id: text(raw.id) || `tl_${index}`,
    kind: raw.kind || raw.type || 'EVENT',
    title: text(pickFirst(raw.title, raw.eventLabel, raw.type)),
    detail: text(pickFirst(raw.detail, raw.summary, raw.remark)),
    at: text(pickFirst(raw.at, raw.occurredAt, raw.createdAt)),
    status: text(raw.status),
    refId: text(pickFirst(raw.refId, raw.visitId, raw.registrationId, raw.documentId)),
    amount: raw.amount === undefined ? null : num(raw.amount)
  }
}

export function toTimeline(payload, fallback = {}) {
  const data = payload || {}
  const items = (data.items || []).map(toTimelineItem)
  return {
    patientId: text(data.patientId) || fallback.patientId || '',
    items,
    total: num(data.total) || items.length,
    page: num(data.page) || fallback.page || 1,
    size: num(data.size) || fallback.size || 10,
    pages: num(data.pages) || 1
  }
}

/* ---------- 号源与挂号 ---------- */

export function toSlot(raw = {}) {
  return {
    slotId: text(raw.slotId),
    campusId: text(raw.campusId),
    campusName: text(raw.campusName),
    departmentId: text(raw.departmentId),
    departmentName: text(raw.departmentName),
    doctorId: text(raw.doctorId),
    doctorName: text(raw.doctorName),
    slotDate: text(raw.slotDate),
    period: raw.period || 'AM',
    startTime: text(raw.startTime),
    endTime: text(raw.endTime),
    regType: raw.regType || 'NORMAL',
    feeAmount: num(raw.feeAmount),
    capacity: num(raw.capacity),
    bookedCount: num(raw.bookedCount),
    heldCount: num(raw.heldCount),
    available:
      raw.available === undefined
        ? Math.max(0, num(raw.capacity) - num(raw.bookedCount) - num(raw.heldCount))
        : num(raw.available),
    status: raw.status || 'DRAFT',
    version: num(raw.version)
  }
}

export function toSlotPage(payload) {
  return pageOf(payload)
}

/** 契约查询参数：下拉占位「ALL」与空值不参与查询 */
export function toSlotQuery(params = {}) {
  const query = {}
  const keys = ['campusId', 'departmentId', 'doctorId', 'slotDate', 'status', 'page', 'size']
  keys.forEach(key => {
    const value = params[key]
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      query[key] = value
    }
  })
  return query
}

export function toSlotCreateRequest(form = {}) {
  return trimObject({
    campusId: form.campusId || '',
    departmentId: form.departmentId || '',
    doctorId: text(form.doctorId).trim(),
    doctorName: text(form.doctorName).trim(),
    slotDate: form.slotDate || '',
    period: form.period || 'AM',
    regType: form.regType || 'NORMAL',
    feeAmount: num(form.feeAmount),
    capacity: Math.max(1, num(form.capacity))
  })
}

export function toRegistration(raw = {}) {
  if (!raw) {
    return null
  }
  return {
    registrationId: text(raw.registrationId),
    registrationNo: text(raw.registrationNo),
    patientId: text(raw.patientId),
    patientName: text(raw.patientName),
    patientNo: text(raw.patientNo),
    slotId: text(raw.slotId),
    campusId: text(raw.campusId),
    departmentId: text(raw.departmentId),
    departmentName: text(raw.departmentName),
    doctorId: text(raw.doctorId),
    doctorName: text(raw.doctorName),
    visitDate: text(raw.visitDate),
    period: text(raw.period),
    queueNo: text(raw.queueNo),
    feeAmount: num(raw.feeAmount),
    chargeId: text(raw.chargeId),
    status: raw.status || 'REGISTERED',
    paymentStatus: raw.paymentStatus || 'UNPAID',
    holdExpiresAt: text(raw.holdExpiresAt),
    version: num(raw.version)
  }
}

export function toRegistrationCreateRequest(form = {}) {
  return trimObject({
    patientId: form.patientId || '',
    slotId: form.slotId || '',
    regType: form.regType || '',
    channel: form.channel || 'WINDOW',
    insuranceType: form.insuranceType || '',
    remark: text(form.remark).trim()
  })
}

export function toCancelRequest(form = {}) {
  return trimObject({
    reason: text(form.reason).trim(),
    refundFee: form.refundFee !== false
  })
}

export function toReassignRequest(form = {}) {
  return trimObject({
    targetSlotId: form.targetSlotId || '',
    reason: text(form.reason).trim()
  })
}

/* ---------- 队列与就诊 ---------- */

export function toQueueTicket(raw = {}) {
  return {
    ticketId: text(raw.ticketId),
    visitId: text(raw.visitId),
    queueNo: text(raw.queueNo),
    priority: num(raw.priority),
    status: raw.status || 'WAITING',
    callCount: num(raw.callCount),
    calledAt: text(raw.calledAt),
    // 演示/大屏常用扩展字段，真实接口缺失时降级展示
    patientName: text(raw.patientName),
    patientNo: text(raw.patientNo),
    visitNo: text(raw.visitNo),
    departmentId: text(raw.departmentId),
    departmentName: text(raw.departmentName),
    doctorName: text(raw.doctorName),
    waitingAhead: num(raw.waitingAhead),
    estimatedWaitMinutes: num(raw.estimatedWaitMinutes)
  }
}

export function toQueueView(raw = {}) {
  return {
    departmentId: text(raw.departmentId),
    departmentName: text(raw.departmentName),
    queueDate: text(raw.queueDate),
    currentCalled: Array.isArray(raw.currentCalled) ? raw.currentCalled.map(toQueueTicket) : [],
    waiting: Array.isArray(raw.waiting) ? raw.waiting.map(toQueueTicket) : [],
    estimatedWaitMinutes: num(raw.estimatedWaitMinutes)
  }
}

export function toVisit(raw = {}) {
  if (!raw) {
    return null
  }
  return {
    visitId: text(raw.visitId),
    visitNo: text(raw.visitNo),
    patientId: text(raw.patientId),
    patientName: text(raw.patientName),
    patientNo: text(raw.patientNo),
    registrationId: text(raw.registrationId),
    departmentId: text(raw.departmentId),
    departmentName: text(raw.departmentName),
    doctorId: text(raw.doctorId),
    doctorName: text(raw.doctorName),
    visitType: text(raw.visitType),
    triageLevel: raw.triageLevel || '',
    status: raw.status || 'WAITING',
    startedAt: text(raw.startedAt),
    finishedAt: text(raw.finishedAt),
    orderCount: num(raw.orderCount),
    chargeId: text(raw.chargeId),
    version: num(raw.version)
  }
}

export function toVisitPage(payload) {
  return pageOf(payload)
}

export function toCheckInResult(raw = {}) {
  return {
    visitId: text(raw.visitId),
    visitNo: text(raw.visitNo),
    queueTicketId: text(raw.queueTicketId),
    queueNo: text(raw.queueNo),
    departmentName: text(raw.departmentName),
    doctorName: text(raw.doctorName),
    waitingAhead: num(raw.waitingAhead),
    status: text(raw.status)
  }
}

export function toVisitFinishRequest(form = {}) {
  return trimObject({
    diagnosisSummary: text(form.diagnosisSummary).trim(),
    needFollowUp: form.needFollowUp === undefined ? undefined : Boolean(form.needFollowUp),
    followUpDays: form.followUpDays === '' || form.followUpDays === undefined
      ? undefined
      : num(form.followUpDays)
  })
}

export function toVisitFinishResult(raw = {}) {
  return {
    visitId: text(raw.visitId),
    status: text(raw.status),
    finishedAt: text(raw.finishedAt),
    charge: {
      chargeId: raw.charge?.chargeId || '',
      status: raw.charge?.status || 'PENDING'
    }
  }
}

export function toTriageRequest(form = {}) {
  const numeric = ['temperature', 'pulse', 'respiration', 'systolic', 'diastolic', 'height', 'weight', 'painScore']
  const body = { triageLevel: form.triageLevel || '' }
  numeric.forEach(key => {
    if (form[key] !== '' && form[key] !== undefined && form[key] !== null) {
      body[key] = Number(form[key])
    }
  })
  if (text(form.overrideReason).trim()) {
    body.overrideReason = text(form.overrideReason).trim()
  }
  if (text(form.note).trim()) {
    body.note = text(form.note).trim()
  }
  return trimObject(body)
}

export function toTransferRequest(form = {}) {
  return trimObject({
    toDepartmentId: form.toDepartmentId || '',
    toDoctorId: form.toDoctorId || '',
    reason: text(form.reason).trim()
  })
}

/* ---------- 医嘱与病历 ---------- */

export function toOrder(raw = {}) {
  return {
    orderId: text(raw.orderId),
    orderNo: text(raw.orderNo),
    visitId: text(raw.visitId),
    orderType: raw.orderType || 'LAB',
    itemName: text(raw.itemName),
    spec: text(raw.spec),
    unit: text(raw.unit),
    quantity: num(raw.quantity),
    amount: num(raw.amount),
    priority: raw.priority || 'ROUTINE',
    dosage: raw.dosage === undefined ? null : num(raw.dosage),
    dosageUnit: text(raw.dosageUnit),
    frequency: text(raw.frequency),
    route: text(raw.route),
    days: raw.days === undefined ? null : num(raw.days),
    clinicalNote: text(raw.clinicalNote),
    status: raw.status || 'DRAFT',
    revision: num(raw.revision)
  }
}

export function toOrderBatchRequest(visitId, lines = []) {
  return {
    visitId,
    orders: (Array.isArray(lines) ? lines : []).map(line =>
      trimObject({
        orderType: line.orderType || 'LAB',
        chargeItemId: line.chargeItemId || '',
        itemName: text(line.itemName).trim(),
        spec: text(line.spec).trim(),
        unit: text(line.unit).trim(),
        quantity: num(line.quantity) || 1,
        priority: line.priority || 'ROUTINE',
        dosage: line.dosage === '' || line.dosage === undefined ? undefined : num(line.dosage),
        dosageUnit: text(line.dosageUnit).trim(),
        frequency: text(line.frequency).trim(),
        route: text(line.route).trim(),
        days: line.days === '' || line.days === undefined ? undefined : num(line.days),
        clinicalNote: text(line.clinicalNote).trim()
      })
    )
  }
}

export function toOrderBatchResult(raw = {}) {
  return {
    visitId: text(raw.visitId),
    created: Array.isArray(raw.created) ? raw.created.map(toOrder) : [],
    rejected: Array.isArray(raw.rejected)
      ? raw.rejected.map(item => ({
          index: num(item.index),
          code: text(item.code),
          message: text(item.message)
        }))
      : []
  }
}

export function toDiagnosis(raw = {}) {
  return {
    icdCode: text(raw.icdCode),
    icdName: text(raw.icdName),
    type: raw.type || 'PRIMARY',
    certainty: raw.certainty || 'CONFIRMED'
  }
}

export function toEmrDocument(raw = {}) {
  if (!raw) {
    return null
  }
  return {
    documentId: text(raw.documentId),
    visitId: text(raw.visitId),
    patientId: text(raw.patientId),
    templateId: text(raw.templateId),
    chiefComplaint: text(raw.chiefComplaint),
    presentIllness: text(raw.presentIllness),
    diagnosis: Array.isArray(raw.diagnosis) ? raw.diagnosis.map(toDiagnosis) : [],
    status: raw.status || 'DRAFT',
    signedAt: text(raw.signedAt),
    signatureHash: text(raw.signatureHash),
    revision: num(raw.revision),
    updatedAt: text(raw.updatedAt),
    history: Array.isArray(raw.history) ? raw.history : []
  }
}

export function toEmrCreateRequest(form = {}) {
  return trimObject({
    visitId: form.visitId || '',
    templateId: form.templateId || '',
    chiefComplaint: text(form.chiefComplaint).trim(),
    presentIllness: text(form.presentIllness).trim(),
    diagnosis: Array.isArray(form.diagnosis) && form.diagnosis.length
      ? form.diagnosis.map(toDiagnosis)
      : undefined
  })
}

export function toEmrUpdateRequest(form = {}) {
  return trimObject({
    documentId: form.documentId || '',
    visitId: form.visitId || '',
    patientId: form.patientId || '',
    chiefComplaint: text(form.chiefComplaint).trim(),
    presentIllness: text(form.presentIllness).trim(),
    diagnosis: Array.isArray(form.diagnosis) ? form.diagnosis.map(toDiagnosis) : [],
    status: 'DRAFT',
    revision: num(form.revision)
  })
}

export function toEmrSignRequest(form = {}) {
  return {
    confirm: form.confirm !== false,
    signatureMethod: form.signatureMethod || 'PASSWORD'
  }
}

export function toEmrAmendRequest(form = {}) {
  return trimObject({
    reason: text(form.reason).trim(),
    changes: form.changes || {}
  })
}

export function toEmrTemplate(raw = {}, index = 0) {
  return {
    templateId: text(raw.templateId) || `tpl_${index}`,
    name: text(raw.name) || '未命名模板',
    departmentId: text(raw.departmentId),
    chiefComplaint: text(raw.chiefComplaint),
    presentIllness: text(raw.presentIllness),
    diagnosis: Array.isArray(raw.diagnosis) ? raw.diagnosis.map(toDiagnosis) : []
  }
}

/* ---------- LIS / PACS ---------- */

export function toLisItem(raw = {}) {
  return {
    code: text(raw.code),
    name: text(raw.name),
    value: text(raw.value),
    unit: text(raw.unit),
    refRange: text(raw.refRange),
    abnormalFlag: raw.abnormalFlag || 'N'
  }
}

export function toLisResult(raw = {}) {
  return {
    resultId: text(raw.resultId),
    specimenNo: text(raw.specimenNo),
    resultNo: text(raw.resultNo),
    patientId: text(raw.patientId),
    patientName: text(raw.patientName),
    visitId: text(raw.visitId),
    orderId: text(raw.orderId),
    reportedAt: text(raw.reportedAt),
    criticalFlag: Boolean(raw.criticalFlag),
    items: Array.isArray(raw.items) ? raw.items.map(toLisItem) : []
  }
}

export function toLisResultRequest(form = {}) {
  return trimObject({
    specimenNo: text(form.specimenNo).trim(),
    resultNo: text(form.resultNo).trim(),
    patientId: form.patientId || '',
    visitId: form.visitId || '',
    orderId: form.orderId || '',
    reportedAt: form.reportedAt || undefined,
    criticalFlag: Boolean(form.criticalFlag),
    items: (Array.isArray(form.items) ? form.items : []).map(item =>
      trimObject({
        code: text(item.code).trim(),
        name: text(item.name).trim(),
        value: text(item.value).trim(),
        unit: text(item.unit).trim(),
        refRange: text(item.refRange).trim(),
        abnormalFlag: item.abnormalFlag || 'N'
      })
    )
  })
}

export function toPacsReport(raw = {}) {
  return {
    reportId: text(raw.reportId),
    studyInstanceUid: text(raw.studyInstanceUid),
    patientId: text(raw.patientId),
    patientName: text(raw.patientName),
    visitId: text(raw.visitId),
    orderId: text(raw.orderId),
    modality: text(raw.modality),
    reportVersion: num(raw.reportVersion),
    conclusion: text(raw.conclusion),
    reportUrl: text(raw.reportUrl),
    releasedAt: text(raw.releasedAt)
  }
}

export function toPacsReportRequest(form = {}) {
  return trimObject({
    studyInstanceUid: text(form.studyInstanceUid).trim(),
    visitId: form.visitId || '',
    orderId: form.orderId || '',
    modality: text(form.modality).trim(),
    reportVersion: Math.max(1, num(form.reportVersion)),
    conclusion: text(form.conclusion).trim(),
    reportUrl: text(form.reportUrl).trim(),
    releasedAt: form.releasedAt || undefined
  })
}

export function toResultAck(raw = {}) {
  return {
    accepted: Boolean(raw.accepted),
    resultId: text(raw.resultId),
    orderStatus: text(raw.orderStatus),
    duplicated: Boolean(raw.duplicated)
  }
}

/* ---------- 医疗收费 ---------- */

export function toMedicalItem(raw = {}) {
  return {
    itemId: text(raw.itemId),
    itemCode: text(raw.itemCode),
    itemName: text(raw.itemName),
    category: raw.category || 'OTHER',
    spec: text(raw.spec),
    unit: text(raw.unit),
    currentPrice: num(raw.currentPrice),
    insuranceCategory: raw.insuranceCategory || 'SELF',
    taxRate: num(raw.taxRate),
    status: raw.status || 'ACTIVE'
  }
}

export function toMedicalItemPage(payload) {
  return pageOf(payload)
}

export function toChargeLine(raw = {}) {
  return {
    lineId: text(raw.lineId),
    sourceOrderId: text(raw.sourceOrderId),
    itemId: text(raw.itemId),
    itemName: text(raw.itemName),
    quantity: num(raw.quantity),
    unitPrice: num(raw.unitPrice),
    amount: num(raw.amount),
    insuranceCategory: raw.insuranceCategory || 'SELF',
    selfPayRatio: num(raw.selfPayRatio),
    status: raw.status || 'PENDING'
  }
}

export function toCharge(raw = {}) {
  if (!raw) {
    return null
  }
  return {
    chargeId: text(raw.chargeId),
    chargeNo: text(raw.chargeNo),
    visitId: text(raw.visitId),
    patientId: text(raw.patientId),
    patientName: text(raw.patientName),
    totalAmount: num(raw.totalAmount),
    discountAmount: num(raw.discountAmount),
    insuranceAmount: num(raw.insuranceAmount),
    selfPayAmount: num(raw.selfPayAmount),
    paidAmount: num(raw.paidAmount),
    refundedAmount: num(raw.refundedAmount),
    status: raw.status || 'DRAFT',
    paymentMethod: text(raw.paymentMethod),
    invoiceStatus: raw.invoiceStatus || 'NONE',
    lines: Array.isArray(raw.lines) ? raw.lines.map(toChargeLine) : [],
    version: num(raw.version)
  }
}

export function toChargePage(payload) {
  return pageOf(payload)
}

export function toChargeCreateRequest(form = {}) {
  return trimObject({
    visitId: form.visitId || '',
    registrationId: form.registrationId || '',
    patientId: form.patientId || '',
    source: form.source || 'OUTPATIENT',
    lines: (Array.isArray(form.lines) ? form.lines : []).map(line =>
      trimObject({ itemId: line.itemId || '', quantity: num(line.quantity) || 1 })
    )
  })
}

export function toChargePreviewRequest(form = {}) {
  return trimObject({
    regionCode: text(form.regionCode).trim(),
    policyVersion: text(form.policyVersion).trim()
  })
}

export function toChargePreview(raw = {}) {
  return {
    chargeId: text(raw.chargeId),
    totalAmount: num(raw.totalAmount),
    insuranceAmount: num(raw.insuranceAmount),
    selfPayAmount: num(raw.selfPayAmount),
    personalAccountAmount: num(raw.personalAccountAmount),
    roundingAdjustment: num(raw.roundingAdjustment),
    lines: Array.isArray(raw.lines) ? raw.lines.map(toChargeLine) : []
  }
}

export function toChargePayRequest(form = {}) {
  return trimObject({
    payments: (Array.isArray(form.payments) ? form.payments : []).map(item =>
      trimObject({
        method: item.method || 'CASH',
        amount: num(item.amount),
        transactionNo: text(item.transactionNo).trim()
      })
    ),
    invoiceRequested: Boolean(form.invoiceRequested),
    remark: text(form.remark).trim()
  })
}

export function toChargePayResult(raw = {}) {
  return {
    chargeId: text(raw.chargeId),
    chargeNo: text(raw.chargeNo),
    status: text(raw.status),
    totalAmount: num(raw.totalAmount),
    paidAmount: num(raw.paidAmount),
    insuranceAmount: num(raw.insuranceAmount),
    selfPayAmount: num(raw.selfPayAmount),
    invoice: {
      status: text(raw.invoice?.status),
      invoiceNo: text(raw.invoice?.invoiceNo)
    },
    paidAt: text(raw.paidAt)
  }
}

export function toRefundRequest(form = {}) {
  return trimObject({
    amount: num(form.amount),
    lines: Array.isArray(form.lines) && form.lines.length ? form.lines : undefined,
    reason: text(form.reason).trim(),
    refundMethod: form.refundMethod || 'ORIGINAL'
  })
}

export function toRefund(raw = {}) {
  return {
    refundId: text(raw.refundId),
    refundNo: text(raw.refundNo),
    status: raw.status || 'DRAFT',
    amount: num(raw.amount),
    reason: text(raw.reason),
    refundMethod: text(raw.refundMethod),
    chargeId: text(raw.chargeId),
    createdAt: text(raw.createdAt)
  }
}

export function toInvoiceRequest(form = {}) {
  return trimObject({
    invoiceType: form.invoiceType || 'ELECTRONIC',
    buyerTitle: text(form.buyerTitle).trim()
  })
}

export function toDayCloseRequest(form = {}) {
  return trimObject({
    closeDate: form.closeDate || '',
    cashierId: text(form.cashierId).trim()
  })
}

export function toDayClose(raw = {}) {
  return {
    dayCloseId: text(raw.dayCloseId),
    closeNo: text(raw.closeNo),
    campusId: text(raw.campusId),
    cashierId: text(raw.cashierId),
    cashierName: text(raw.cashierName),
    closeDate: text(raw.closeDate),
    chargeCount: num(raw.chargeCount),
    totalAmount: num(raw.totalAmount),
    cashAmount: num(raw.cashAmount),
    electronicAmount: num(raw.electronicAmount),
    refundAmount: num(raw.refundAmount),
    differenceAmount: num(raw.differenceAmount),
    status: raw.status || 'OPEN',
    confirmedAt: text(raw.confirmedAt)
  }
}

/* ---------- 医保结算 ---------- */

export function toSettlementPreviewRequest(form = {}) {
  return trimObject({
    visitId: form.visitId || '',
    chargeId: form.chargeId || '',
    regionCode: text(form.regionCode).trim(),
    policyVersion: text(form.policyVersion).trim()
  })
}

export function toSettlementPreview(raw = {}) {
  return {
    preview: raw.preview !== false,
    totalAmount: num(raw.totalAmount),
    fundAmount: num(raw.fundAmount),
    accountAmount: num(raw.accountAmount),
    selfPayAmount: num(raw.selfPayAmount),
    selfFundAmount: num(raw.selfFundAmount),
    deductibleAmount: num(raw.deductibleAmount),
    reimburseRatio: num(raw.reimburseRatio),
    source: raw.source || 'LOCAL_RULE',
    lines: Array.isArray(raw.lines)
      ? raw.lines.map(item => ({
          chargeLineId: text(item.chargeLineId),
          insuranceCode: text(item.insuranceCode),
          grade: text(item.grade),
          amount: num(item.amount),
          fundAmount: num(item.fundAmount),
          selfPayAmount: num(item.selfPayAmount),
          selfFundAmount: num(item.selfFundAmount),
          rejectReason: text(item.rejectReason)
        }))
      : []
  }
}

export function toSettlementCreateRequest(form = {}) {
  return trimObject({
    chargeId: form.chargeId || '',
    visitId: form.visitId || '',
    regionCode: text(form.regionCode).trim(),
    policyVersion: text(form.policyVersion).trim()
  })
}

export function toSettlement(raw = {}) {
  return {
    settlementId: text(raw.settlementId),
    settlementNo: text(raw.settlementNo),
    visitId: text(raw.visitId),
    chargeId: text(raw.chargeId),
    fundAmount: num(raw.fundAmount),
    accountAmount: num(raw.accountAmount),
    selfPayAmount: num(raw.selfPayAmount),
    selfFundAmount: num(raw.selfFundAmount),
    policyVersion: text(raw.policyVersion),
    platformSerial: text(raw.platformSerial),
    status: raw.status || 'DRAFT',
    settledAt: text(raw.settledAt),
    revision: num(raw.revision)
  }
}

export function toClaimCreateRequest(form = {}) {
  return trimObject({
    periodStart: form.periodStart || '',
    periodEnd: form.periodEnd || '',
    regionCode: text(form.regionCode).trim(),
    settlementIds: Array.isArray(form.settlementIds) && form.settlementIds.length
      ? form.settlementIds
      : undefined
  })
}

export function toClaim(raw = {}) {
  return {
    claimId: text(raw.claimId),
    claimNo: text(raw.claimNo),
    settlementCount: num(raw.settlementCount),
    totalAmount: num(raw.totalAmount),
    fundAmount: num(raw.fundAmount),
    status: raw.status || 'DRAFT',
    platformBatchNo: text(raw.platformBatchNo),
    submittedAt: text(raw.submittedAt),
    rejectReason: text(raw.rejectReason),
    periodStart: text(raw.periodStart),
    periodEnd: text(raw.periodEnd),
    regionCode: text(raw.regionCode)
  }
}

export function toReceiptRequest(form = {}) {
  return trimObject({
    claimId: form.claimId || '',
    amount: num(form.amount),
    receivedDate: form.receivedDate || '',
    bankReference: text(form.bankReference).trim()
  })
}

export function toInsuranceCatalog(raw = {}) {
  return {
    catalogId: text(raw.catalogId),
    regionCode: text(raw.regionCode),
    policyVersion: text(raw.policyVersion),
    catalogType: raw.catalogType || 'DRUG',
    insuranceCode: text(raw.insuranceCode),
    itemCode: text(raw.itemCode),
    reimburseGrade: raw.reimburseGrade || 'SELF',
    selfPayRatio: num(raw.selfPayRatio),
    limitAmount: raw.limitAmount === undefined ? null : num(raw.limitAmount),
    effectiveFrom: text(raw.effectiveFrom),
    effectiveTo: text(raw.effectiveTo),
    status: raw.status || 'ACTIVE'
  }
}

export function toInsuranceCatalogRequest(form = {}) {
  return trimObject({
    regionCode: text(form.regionCode).trim(),
    policyVersion: text(form.policyVersion).trim(),
    catalogType: form.catalogType || 'DRUG',
    insuranceCode: text(form.insuranceCode).trim(),
    itemCode: text(form.itemCode).trim(),
    reimburseGrade: form.reimburseGrade || 'SELF',
    selfPayRatio: num(form.selfPayRatio),
    limitAmount: form.limitAmount === '' || form.limitAmount === undefined
      ? undefined
      : num(form.limitAmount),
    effectiveFrom: form.effectiveFrom || '',
    effectiveTo: form.effectiveTo || undefined,
    status: form.status || 'ACTIVE'
  })
}

export function toInsuranceMappingRequest(form = {}) {
  return trimObject({
    regionCode: text(form.regionCode).trim(),
    policyVersion: text(form.policyVersion).trim(),
    insuranceCode: text(form.insuranceCode).trim(),
    grade: form.grade || 'B'
  })
}

export function toReconDiff(raw = {}) {
  return {
    diffId: text(raw.diffId),
    claimId: text(raw.claimId),
    settlementId: text(raw.settlementId),
    diffType: raw.diffType || 'OTHER',
    diffAmount: num(raw.diffAmount),
    reason: text(raw.reason),
    status: raw.status || 'OPEN',
    resolvedBy: text(raw.resolvedBy),
    resolvedAt: text(raw.resolvedAt),
    voucherRef: text(raw.voucherRef)
  }
}

export function toReconResolveRequest(form = {}) {
  return trimObject({
    resolution: form.resolution || 'ADJUST',
    reason: text(form.reason).trim(),
    voucherRef: text(form.voucherRef).trim()
  })
}

export function toDrgSimulation(raw = {}) {
  return {
    visitId: text(raw.visitId),
    available: Boolean(raw.available),
    drgCode: text(raw.drgCode),
    drgName: text(raw.drgName),
    weight: num(raw.weight),
    estimatedPayment: num(raw.estimatedPayment),
    feeForServiceAmount: num(raw.feeForServiceAmount),
    diffAmount: num(raw.diffAmount),
    source: raw.source || 'NOT_AVAILABLE'
  }
}
