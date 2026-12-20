// 招聘真实接口适配层：把 /api/hcm/recruit/** 的契约响应转换为组件视图模型。
// 仅真实模式使用；mock 传输层已直接返回视图模型，两者字段保持一致。
// 字段以 ecosystem/contracts/openapi/hcm.yaml 的 recruit 部分为准：
// 需求 DRAFT/OPEN/PAUSED/CLOSED、候选人 NEW/SCREENING/INTERVIEW/OFFER/HIRED/REJECTED、
// 面试 SCHEDULED/DONE/CANCELLED、Offer PENDING_APPROVAL/APPROVED/REJECTED/ACCEPTED/DECLINED。

const SOURCE_LABELS = {
  JOB_BOARD: '招聘平台',
  REFERRAL: '内推',
  HEADHUNTER: '猎头',
  CAMPUS: '校园招聘',
  INTERNAL: '内部竞聘'
}

const SOURCE_VALUES = Object.entries(SOURCE_LABELS).reduce((acc, [value, label]) => {
  acc[label] = value
  return acc
}, {})

const EMPLOYMENT_LABELS = {
  FULL_TIME: '全职',
  PART_TIME: '兼职',
  INTERN: '实习',
  DISPATCH: '劳务派遣'
}

const EMPLOYMENT_VALUES = Object.entries(EMPLOYMENT_LABELS).reduce((acc, [value, label]) => {
  acc[label] = value
  return acc
}, {})

const MODE_LABELS = { ONSITE: '现场面试', VIDEO: '飞书会议', PHONE: '电话面试' }

function pickName(value) {
  if (!value) {
    return ''
  }
  if (typeof value === 'string') {
    return value
  }
  return value.name || value.displayName || value.id || ''
}

function num(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function listOf(payload, keys = ['items']) {
  if (Array.isArray(payload)) {
    return payload
  }
  for (const key of keys) {
    if (Array.isArray(payload?.[key])) {
      return payload[key]
    }
  }
  return []
}

function listPayload(payload, mapper) {
  return {
    items: listOf(payload).map(mapper),
    total: num(payload?.total, listOf(payload).length),
    page: num(payload?.page, 1),
    size: num(payload?.size, 20)
  }
}

function formatDateTime(value) {
  if (!value) {
    return ''
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

function toIsoDateTime(value) {
  if (!value) {
    return null
  }
  const text = String(value).trim().replace(' ', 'T')
  return text.length === 16 ? `${text}:00` : text
}

export function parseMoney(value) {
  if (value === null || value === undefined || value === '') {
    return null
  }
  if (typeof value === 'number') {
    return value
  }
  const text = String(value).replace(/[,，\s]/g, '')
  const matched = text.match(/(\d+(?:\.\d+)?)/)
  if (!matched) {
    return null
  }
  const base = Number(matched[1])
  if (!Number.isFinite(base)) {
    return null
  }
  if (/[kK]/.test(text)) {
    return Math.round(base * 1000)
  }
  if (/[wW万]/.test(text)) {
    return Math.round(base * 10000)
  }
  return base
}

function offerStatusOf(offers = []) {
  if (!offers.length) {
    return null
  }
  const sorted = offers.slice().sort((left, right) =>
    String(right.createdAt || '').localeCompare(String(left.createdAt || '')))
  return sorted[0]
}

function stageOf(candidate, offer) {
  const stage = candidate?.stage || 'NEW'
  if (stage === 'REJECTED') {
    return 'REJECTED'
  }
  if (stage === 'OFFER' && offer?.status === 'ACCEPTED') {
    // 契约中候选人接受 Offer 后仍为 OFFER，前端「待入职」列据此派生
    return 'ONBOARD'
  }
  return stage
}

function departmentOf(source) {
  return {
    id: source?.department?.id || source?.departmentId || '',
    name: source?.department?.name || source?.departmentName || ''
  }
}

function positionOf(source) {
  return {
    id: source?.position?.id || source?.positionId || '',
    name: source?.position?.name || source?.positionName || ''
  }
}

function requisitionCore(item = {}) {
  const department = departmentOf(item)
  const position = positionOf(item)
  return {
    id: item.id,
    code: item.requisitionNo || '',
    title: item.title || '',
    departmentId: department.id,
    departmentName: department.name,
    positionId: position.id,
    positionName: position.name,
    headcount: num(item.headcount),
    hired: num(item.filledCount),
    inPipeline: num(item.inPipeline),
    priority: 'MEDIUM',
    status: item.status || 'DRAFT',
    employmentType: EMPLOYMENT_LABELS[item.employmentType] || item.employmentType || '',
    owner: item.ownerName || '',
    channel: EMPLOYMENT_LABELS[item.employmentType] || '',
    location: '',
    createdAt: formatDateTime(item.createdAt),
    targetDate: '',
    salaryRange: '',
    description: item.description || '',
    requirements: '',
    offerCount: num(item.offerCount),
    interviewCount: num(item.interviewCount),
    openedAt: formatDateTime(item.openedAt),
    closedAt: formatDateTime(item.closedAt),
    stageCounts: item.stageCounts || {}
  }
}

export function toRequisitionView(item) {
  return requisitionCore(item)
}

export function toRequisitionPage(payload) {
  return listPayload(payload, toRequisitionView)
}

export function toRequisitionDetail(payload, candidatesPayload, offersPayload) {
  if (!payload) {
    return null
  }
  const raw = payload.requisition || payload
  const offers = listOf(offersPayload)
    .filter(offer => !raw.id || offer.requisitionId === raw.id)
  const candidates = listOf(candidatesPayload).map(item => {
    const related = offers.filter(offer => offer.candidateId === item.id)
    return toCandidateView(item, offerStatusOf(related))
  })
  const stageCounts = candidates.reduce((acc, item) => {
    if (item.status === 'REJECTED') {
      return acc
    }
    acc[item.stage] = (acc[item.stage] || 0) + 1
    return acc
  }, {})
  const requisition = {
    ...toRequisitionView(raw),
    inPipeline: candidates.filter(item => item.status !== 'REJECTED').length,
    offerCount: offers.length,
    interviewCount: num(raw.interviewCount),
    stageCounts
  }
  return {
    requisition,
    candidates,
    stageCounts,
    interviews: [],
    offers: offers.map(toOfferView)
  }
}

export function toRequisitionRequest(body = {}) {
  const employmentType = EMPLOYMENT_VALUES[body.channel] || EMPLOYMENT_VALUES[body.employmentType]
    || 'FULL_TIME'
  const description = [body.description, body.requirements ? `岗位要求：${body.requirements}` : '']
    .filter(Boolean)
    .join('\n')
  return {
    requisitionNo: body.code || body.requisitionNo || '',
    title: body.title,
    departmentId: body.departmentId,
    positionId: body.positionId,
    headcount: num(body.headcount, 1),
    employmentType,
    ownerEmployeeId: body.ownerEmployeeId || null,
    description: description || null
  }
}

export function toRequisitionUpdate(body = {}) {
  const patch = {}
  if (body.title !== undefined) {
    patch.title = body.title
  }
  if (body.headcount !== undefined) {
    patch.headcount = num(body.headcount, 1)
  }
  if (body.description !== undefined) {
    patch.description = body.description
  }
  if (body.channel !== undefined) {
    patch.employmentType = EMPLOYMENT_VALUES[body.channel] || 'FULL_TIME'
  }
  return patch
}

export function toCandidateView(item = {}, offer = null) {
  const requisition = item.requisition || {}
  const department = departmentOf(requisition.id ? requisition : item)
  const position = positionOf(requisition.id ? requisition : item)
  const stage = stageOf(item, offer)
  return {
    id: item.id,
    name: item.name || '',
    phone: item.mobile || '',
    email: item.email || '',
    currentCompany: item.currentCompany || '',
    expectedSalary: item.expectedSalary === null || item.expectedSalary === undefined
      ? ''
      : String(item.expectedSalary),
    requisitionId: requisition.id || item.requisitionId || '',
    requisitionTitle: requisition.title || item.requisitionTitle || item.requisitionNo || '',
    departmentId: department.id,
    departmentName: department.name,
    positionId: position.id,
    positionName: position.name,
    stage,
    status: item.stage === 'REJECTED' ? 'REJECTED' : 'ACTIVE',
    source: SOURCE_LABELS[item.source] || item.source || '',
    owner: item.ownerName || '',
    appliedAt: formatDateTime(item.createdAt),
    updatedAt: formatDateTime(item.updatedAt),
    rating: 0,
    skills: [],
    resumeSummary: item.resume?.fileName ? `简历附件：${item.resume.fileName}` : '',
    note: item.rejectReason || '',
    rejectReason: item.rejectReason || '',
    convertedEmployeeId: item.employeeId || '',
    offerId: offer?.id || '',
    offer: offer ? toOfferView(offer) : null,
    interviewCount: num(item.interviewCount),
    pendingFeedback: 0,
    nextInterviewAt: ''
  }
}

export function toCandidatePage(payload, offersPayload) {
  const offers = listOf(offersPayload)
  const items = listOf(payload).map(item =>
    toCandidateView(item, offerStatusOf(offers.filter(offer => offer.candidateId === item.id))))
  const stageCounts = items.reduce((acc, item) => {
    if (item.status === 'REJECTED') {
      return acc
    }
    acc[item.stage] = (acc[item.stage] || 0) + 1
    return acc
  }, {})
  return {
    ...listPayload(payload, item => toCandidateView(item, offerStatusOf(
      offers.filter(offer => offer.candidateId === item.id)))),
    items,
    stageCounts,
    summary: {
      total: items.filter(item => item.status !== 'REJECTED').length,
      interview: stageCounts.INTERVIEW || 0,
      offer: (stageCounts.OFFER || 0) + (stageCounts.ONBOARD || 0),
      onboard: stageCounts.ONBOARD || 0,
      rejected: items.filter(item => item.status === 'REJECTED').length
    }
  }
}

export function toCandidateDetail(payload) {
  if (!payload) {
    return null
  }
  const raw = payload.candidate || payload
  const offers = listOf(payload, ['offers'])
  const offer = offerStatusOf(offers)
  const interviews = listOf(payload, ['interviews']).map(toInterviewView)
  const timeline = []
  if (raw.createdAt) {
    timeline.push({ at: formatDateTime(raw.createdAt), title: '候选人入库', operator: raw.ownerName || '' })
  }
  interviews.slice().sort((left, right) => left.scheduledAt.localeCompare(right.scheduledAt))
    .forEach(item => {
      timeline.push({
        at: item.scheduledAt,
        title: `安排第 ${item.round} 轮面试`,
        operator: item.interviewer
      })
      if (item.feedback) {
        timeline.push({ at: item.feedback.submittedAt || item.scheduledAt, title: '面试反馈已提交', operator: item.feedback.interviewer })
      }
    })
  offers.forEach(item => {
    timeline.push({
      at: formatDateTime(item.approvedAt || item.createdAt),
      title: `Offer ${item.status}`,
      operator: item.approver || item.createdBy
    })
  })
  if (raw.employeeId) {
    timeline.push({ at: '', title: '已转员工建档', operator: raw.employeeId })
  }
  return {
    candidate: toCandidateView({ ...raw, requisition: payload.requisition || raw.requisition }, offer),
    interviews,
    offer: offer ? toOfferView(offer) : null,
    offers: offers.map(toOfferView),
    timeline,
    // 契约候选人状态机 REJECTED 为终态，不支持恢复
    canRestore: false
  }
}

export function toInterviewView(item = {}) {
  const candidate = item.candidate || {}
  const requisition = item.requisition || {}
  const status = item.status === 'DONE' ? 'COMPLETED'
    : item.status === 'CANCELLED' ? 'CANCELED' : (item.status || 'SCHEDULED')
  const score = item.score === null || item.score === undefined ? null : num(item.score)
  let result = 'PENDING'
  if (item.feedback) {
    if (score === null) {
      result = 'PASS'
    } else if (score >= 80) {
      result = 'PASS'
    } else if (score >= 60) {
      result = 'HOLD'
    } else {
      result = 'FAIL'
    }
  }
  return {
    id: item.id,
    candidateId: candidate.id || item.candidateId || '',
    candidateName: candidate.name || item.candidateName || '',
    requisitionId: requisition.id || item.requisitionId || '',
    requisitionTitle: requisition.title || item.requisitionNo || '',
    round: num(item.roundNo, 1),
    type: item.roundName || 'TECH',
    scheduledAt: formatDateTime(item.scheduledAt),
    duration: num(item.durationMinutes, 60),
    interviewer: item.interviewerName || '',
    location: MODE_LABELS[item.mode] || item.mode || '',
    status,
    result,
    feedback: item.feedback
      ? {
          score: score === null ? 0 : Math.max(1, Math.round(score / 20)),
          strengths: '',
          concerns: '',
          conclusion: item.feedback,
          interviewer: item.interviewerName || '',
          submittedAt: formatDateTime(item.updatedAt || item.scheduledAt)
        }
      : null
  }
}

export function toInterviewList(items, candidatesPayload) {
  const candidateMap = new Map(listOf(candidatesPayload).map(item => [item.id, item]))
  const list = listOf(items).map(item => {
    const candidate = candidateMap.get(item.candidateId)
    const view = toInterviewView(item)
    if (candidate) {
      view.candidateName = view.candidateName || candidate.name || ''
      view.requisitionTitle = view.requisitionTitle || candidate.requisitionTitle || ''
    }
    return view
  })
  return {
    items: list,
    total: list.length,
    summary: {
      scheduled: list.filter(item => item.status === 'SCHEDULED').length,
      completed: list.filter(item => item.status === 'COMPLETED').length,
      pendingFeedback: list.filter(item => item.status === 'COMPLETED' && item.result === 'PENDING').length
    }
  }
}

export function toInterviewRequest(body = {}) {
  const location = String(body.location || '')
  const mode = /电话/.test(location) ? 'PHONE'
    : /飞书|视频|腾讯|会议/.test(location) ? 'VIDEO' : 'ONSITE'
  return {
    roundNo: num(body.round, 1),
    roundName: body.type || null,
    interviewerEmployeeId: body.interviewerEmployeeId || null,
    scheduledAt: toIsoDateTime(body.scheduledAt),
    durationMinutes: num(body.duration, 60),
    mode
  }
}

export function toFeedbackRequest(body = {}) {
  const score = Math.round((num(body.score, 3) / 5) * 100)
  const parts = [body.conclusion ? `结论：${body.conclusion}` : '']
  if (body.strengths) {
    parts.push(`亮点：${body.strengths}`)
  }
  if (body.concerns) {
    parts.push(`顾虑：${body.concerns}`)
  }
  return {
    feedback: parts.filter(Boolean).join('；') || '面试反馈',
    score,
    result: body.result || null
  }
}

export function toOfferView(item = {}) {
  const trail = []
  if (item.createdAt) {
    trail.push({
      action: '提交审批',
      operator: item.createdBy || '',
      at: formatDateTime(item.createdAt),
      comment: ''
    })
  }
  if (item.approvedAt) {
    trail.push({
      action: item.status === 'REJECTED' ? '审批驳回' : '审批通过',
      operator: item.approverName || '',
      at: formatDateTime(item.approvedAt),
      comment: item.approvalComment || ''
    })
  }
  if (item.acceptedAt) {
    trail.push({ action: '候选人接受', operator: item.candidateName || '', at: formatDateTime(item.acceptedAt), comment: '' })
  }
  if (item.declinedAt) {
    trail.push({
      action: '候选人拒绝',
      operator: item.candidateName || '',
      at: formatDateTime(item.declinedAt),
      comment: item.declineReason || ''
    })
  }
  return {
    id: item.id,
    candidateId: item.candidateId || '',
    candidateName: item.candidateName || '',
    requisitionId: item.requisitionId || '',
    requisitionTitle: item.requisitionNo || '',
    departmentName: '',
    level: '',
    salary: item.baseSalary === null || item.baseSalary === undefined
      ? ''
      : `${item.baseSalary} ${item.currency || 'CNY'}`,
    baseSalary: item.baseSalary,
    currency: item.currency || 'CNY',
    bonus: item.bonus === null || item.bonus === undefined ? '' : String(item.bonus),
    expectedOnboardDate: item.expiresOn || '',
    status: item.status || 'PENDING_APPROVAL',
    createdBy: item.createdBy || '',
    createdAt: formatDateTime(item.createdAt),
    approver: item.approverName || '',
    approvedAt: formatDateTime(item.approvedAt),
    comment: item.approvalComment || '',
    acceptedAt: formatDateTime(item.acceptedAt),
    trail
  }
}

export function toOfferList(payload) {
  const items = listOf(payload).map(toOfferView)
  return {
    items,
    total: num(payload?.total, items.length),
    page: num(payload?.page, 1),
    size: num(payload?.size, 20),
    summary: {
      pending: items.filter(item => item.status === 'PENDING_APPROVAL').length,
      approved: items.filter(item => ['APPROVED', 'ACCEPTED'].includes(item.status)).length,
      rejected: items.filter(item => item.status === 'REJECTED').length,
      accepted: items.filter(item => item.status === 'ACCEPTED').length
    }
  }
}

export function toOfferRequest(body = {}) {
  return {
    baseSalary: parseMoney(body.salary) || parseMoney(body.baseSalary) || 0,
    bonus: parseMoney(body.bonus),
    currency: body.currency || 'CNY',
    expiresOn: body.expectedOnboardDate || body.expiresOn || null
  }
}

export function toCandidateConvertRequest(body = {}) {
  return {
    employeeNo: body.employeeNo || null,
    departmentId: body.departmentId || null,
    positionId: body.positionId || null,
    managerId: body.managerId || null,
    legalEntityId: body.legalEntityId || null,
    hireDate: body.hireDate || null,
    probationMonths: body.probationMonths === undefined || body.probationMonths === null
      ? null
      : num(body.probationMonths, 3),
    username: body.username || null,
    gender: body.gender === '男' ? 'MALE' : body.gender === '女' ? 'FEMALE' : (body.gender || null),
    mobile: body.phone || body.mobile || null,
    email: body.email || null,
    birthDate: body.birthDate || null,
    idCardNo: body.idCardNo || null
  }
}

export function toRequisitionStatusRequest(stage) {
  return { status: stage, reason: null }
}
