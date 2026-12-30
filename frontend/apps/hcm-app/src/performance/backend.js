// 绩效真实接口适配层：把 /api/hcm/performance/** 的契约响应转换为组件视图模型。
// 仅真实模式使用；mock 传输层已直接返回视图模型，两者字段保持一致。
// 字段以 ecosystem/contracts/openapi/hcm.yaml 的 performance 部分为准：
// 周期 DRAFT/ACTIVE/CALIBRATION/CLOSED、目标 DRAFT/ACTIVE/ACHIEVED/CLOSED、
// 评价 SELF/MANAGER/PEER（DRAFT/SUBMITTED，单值 score 0-100 与 A/B/C/D 等级）。

const GRADE_ALIASES = {
  S: 'A',
  A: 'A',
  'B+': 'B',
  B: 'B',
  C: 'C',
  D: 'D'
}

function num(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function round1(value) {
  return Math.round(num(value) * 10) / 10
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

function formatDateTime(value) {
  if (!value) {
    return ''
  }
  return String(value).replace('T', ' ').slice(0, 19)
}

function employeeOf(source = {}) {
  const employee = source.employee || {}
  return {
    id: employee.id || source.employeeId || '',
    name: employee.name || source.employeeName || '',
    departmentName: source.department?.name || source.departmentName || '',
    positionName: source.position?.name || source.positionName || ''
  }
}

function cycleCore(item = {}) {
  const periodType = item.periodType || 'ANNUAL'
  return {
    id: item.id,
    code: item.code || '',
    name: item.name || '',
    type: periodType,
    periodStart: item.periodStart || '',
    periodEnd: item.periodEnd || '',
    status: item.status || 'DRAFT',
    owner: item.closedBy || '',
    participants: num(item.goalCount ?? item.reviewCount),
    goalCount: num(item.goalCount),
    reviewCount: num(item.reviewCount),
    departmentCount: 0,
    description: item.scopeType === 'DEPARTMENT' ? `范围：${item.scopeDepartmentName || '指定部门'}` : '',
    scopeType: item.scopeType || 'ALL',
    createdAt: formatDateTime(item.createdAt),
    closeAt: formatDateTime(item.closedAt),
    selfReviewDue: item.selfReviewDue || '',
    managerReviewDue: item.managerReviewDue || '',
    phases: [
      { key: 'DRAFT', label: '目标制定', status: item.status === 'DRAFT' ? 'CURRENT' : 'DONE' },
      { key: 'ACTIVE', label: '执行与评价', status: item.status === 'ACTIVE' ? 'CURRENT' : (item.status === 'DRAFT' ? 'PENDING' : 'DONE') },
      { key: 'CALIBRATION', label: '校准', status: item.status === 'CALIBRATION' ? 'CURRENT' : (['DRAFT', 'ACTIVE'].includes(item.status) ? 'PENDING' : 'DONE') },
      { key: 'CLOSED', label: '结果发布', status: item.status === 'CLOSED' ? 'CURRENT' : 'PENDING' }
    ],
    stats: {},
    selfDone: 0,
    managerDone: 0,
    peerDone: 0
  }
}

export function toCycleView(item) {
  return cycleCore(item)
}

export function toCycleList(payload) {
  const items = listOf(payload).map(toCycleView)
  return {
    items,
    total: num(payload?.total, items.length),
    summary: {
      active: items.filter(item => item.status === 'ACTIVE').length,
      closed: items.filter(item => item.status === 'CLOSED').length,
      calibration: items.filter(item => item.status === 'CALIBRATION').length,
      draft: items.filter(item => item.status === 'DRAFT').length
    }
  }
}

export function toCycleDetail(payload) {
  if (!payload) {
    return null
  }
  const reviews = listOf(payload, ['reviews']).map(toReviewView)
  const results = listOf(payload, ['results'])
  return {
    cycle: toCycleView(payload.cycle || payload),
    goals: listOf(payload, ['goals']).map(toGoalView),
    reviews,
    results: results.map(toCalibrationRow),
    calibrations: listOf(payload, ['calibrations']),
    distribution: buildDistribution(results)
  }
}

export function toGoalView(item = {}) {
  const owner = employeeOf(item)
  const progress = num(item.progress)
  const keyResults = listOf(item, ['keyResults', 'krs']).map((kr, index) => ({
    id: kr.id || `kr_${index + 1}`,
    title: kr.title || '',
    target: kr.targetValue === null || kr.targetValue === undefined ? 0 : num(kr.targetValue),
    current: kr.currentValue === null || kr.currentValue === undefined ? 0 : num(kr.currentValue),
    unit: kr.unit || '',
    weight: num(kr.weight),
    progress: num(kr.progress)
  }))
  return {
    id: item.id,
    cycleId: item.cycleId || '',
    ownerId: owner.id,
    ownerName: owner.name,
    departmentId: item.departmentId || '',
    departmentName: owner.departmentName,
    positionName: owner.positionName,
    scope: 'INDIVIDUAL',
    type: item.category || 'OKR',
    objective: item.objective || '',
    weight: num(item.weight),
    progress,
    confidence: progress >= 80 ? 'ON_TRACK' : progress >= 60 ? 'AT_RISK' : 'OFF_TRACK',
    status: item.status || 'ACTIVE',
    updatedAt: formatDateTime(item.updatedAt || item.createdAt),
    keyResults
  }
}

export function toGoalList(payload) {
  const items = listOf(payload).map(toGoalView)
  return {
    items,
    total: items.length,
    summary: {
      total: items.length,
      onTrack: items.filter(item => item.confidence === 'ON_TRACK').length,
      atRisk: items.filter(item => item.confidence !== 'ON_TRACK').length,
      avgProgress: items.length
        ? round1(items.reduce((sum, item) => sum + item.progress, 0) / items.length)
        : 0
    }
  }
}

export function toGoalRequest(body = {}, employeeId) {
  return {
    employeeId: body.ownerId || body.employeeId || employeeId,
    objective: body.objective,
    category: body.type || 'OKR',
    weight: num(body.weight, 100),
    progress: num(body.progress),
    status: body.status === 'DONE' ? 'ACHIEVED' : (body.status || 'ACTIVE'),
    keyResults: (body.keyResults || []).map(kr => ({
      title: kr.title,
      targetValue: kr.target === undefined ? null : num(kr.target),
      currentValue: kr.current === undefined ? null : num(kr.current),
      unit: kr.unit || null,
      weight: num(kr.weight),
      progress: num(kr.progress)
    }))
  }
}

export function toGoalUpdate(body = {}) {
  return {
    objective: body.objective,
    category: body.type,
    weight: body.weight === undefined ? undefined : num(body.weight),
    progress: body.progress === undefined ? undefined : num(body.progress),
    status: body.status === 'DONE' ? 'ACHIEVED' : body.status,
    keyResults: Array.isArray(body.keyResults)
      ? body.keyResults.map(kr => ({
          title: kr.title,
          targetValue: kr.target === undefined ? null : num(kr.target),
          currentValue: kr.current === undefined ? null : num(kr.current),
          unit: kr.unit || null,
          weight: num(kr.weight),
          progress: num(kr.progress)
        }))
      : undefined
  }
}

export function toGoalProgressRequest(body = {}) {
  return {
    progress: body.progress === undefined ? undefined : num(body.progress),
    status: body.status === 'DONE' ? 'ACHIEVED' : body.status,
    keyResults: Array.isArray(body.keyResults)
      ? body.keyResults.map(kr => ({
          title: kr.title,
          targetValue: kr.target === undefined ? null : num(kr.target),
          currentValue: kr.current === undefined ? null : num(kr.current),
          unit: kr.unit || null,
          weight: num(kr.weight),
          progress: num(kr.progress)
        }))
      : undefined
  }
}

export function toReviewView(item = {}) {
  const employee = employeeOf(item)
  const score = item.score === null || item.score === undefined ? null : num(item.score)
  // 契约使用单值 score（0-100），前端表单按三维 1-5 分展示，等分还原
  const dimension = score === null ? 0 : Math.max(1, Math.round(score / 20))
  return {
    id: item.id,
    cycleId: item.cycleId || '',
    employeeId: employee.id,
    employeeName: employee.name,
    departmentName: employee.departmentName,
    positionName: employee.positionName,
    type: item.reviewType || 'SELF',
    reviewerId: item.reviewerEmployeeId || '',
    reviewerName: item.reviewerName || '',
    status: item.status || 'DRAFT',
    dueDate: '',
    scores: { performance: dimension, capability: dimension, values: dimension },
    score: score === null ? 0 : score,
    overall: item.grade || '',
    highlights: '',
    improvements: '',
    comment: item.comment || '',
    submittedAt: formatDateTime(item.submittedAt)
  }
}

export function toReviewList(payload, cycle) {
  const items = listOf(payload).map(toReviewView)
  const total = items.length
  return {
    items,
    total,
    summary: {
      total,
      submitted: items.filter(item => item.status === 'SUBMITTED').length,
      pending: items.filter(item => item.status !== 'SUBMITTED').length,
      self: items.filter(item => item.type === 'SELF').length,
      manager: items.filter(item => item.type === 'MANAGER').length,
      peer: items.filter(item => item.type === 'PEER').length,
      cycleStatus: cycle?.status || ''
    }
  }
}

export function toReviewSubmitRequest(body = {}, submit = true) {
  const values = [body.scores?.performance, body.scores?.capability, body.scores?.values]
    .map(Number)
    .filter(value => Number.isFinite(value) && value > 0)
  const average = values.length ? values.reduce((sum, value) => sum + value, 0) / values.length : 0
  const comment = [body.highlights ? `亮点：${body.highlights}` : '',
    body.improvements ? `改进：${body.improvements}` : '',
    body.comment || ''].filter(Boolean).join('；')
  return {
    score: Math.round((average / 5) * 100),
    grade: GRADE_ALIASES[body.overall] || null,
    comment: comment || null,
    submit
  }
}

function buildDistribution(results = []) {
  const counts = results.reduce((acc, item) => {
    const grade = item.grade || '未评级'
    acc[grade] = (acc[grade] || 0) + 1
    return acc
  }, {})
  const total = results.length || 1
  return Object.entries(counts).map(([grade, count]) => ({
    grade,
    count,
    ratio: round1((count / total) * 100)
  }))
}

export function toCalibrationRow(item = {}) {
  const employee = employeeOf(item)
  return {
    id: item.id,
    cycleId: item.cycleId || '',
    employeeId: employee.id,
    employeeName: employee.name,
    departmentId: '',
    departmentName: employee.departmentName,
    positionName: employee.positionName,
    selfScore: num(item.selfScore),
    managerScore: num(item.managerScore),
    peerScore: 0,
    finalScore: num(item.finalScore, num(item.calibratedScore)),
    grade: item.grade || '',
    calibratedGrade: item.calibratedGrade || (item.status === 'CALIBRATED' ? item.grade : ''),
    status: item.status || 'PENDING',
    remark: item.comment || '',
    updatedAt: formatDateTime(item.updatedAt || item.createdAt)
  }
}

export function toCalibrationList(detail) {
  if (!detail) {
    return { items: [], total: 0, distribution: [], summary: {} }
  }
  const cycle = detail.cycle || {}
  const reviews = listOf(detail, ['reviews'])
  const calibrations = listOf(detail, ['calibrations'])
  const results = listOf(detail, ['results'])
  const rows = new Map()
  const ensure = (employeeId, employeeName) => {
    if (!rows.has(employeeId)) {
      rows.set(employeeId, {
        id: `cal_${employeeId}`,
        cycleId: cycle.id || '',
        employeeId,
        employeeName: employeeName || '',
        departmentId: '',
        departmentName: '',
        positionName: '',
        selfScore: 0,
        managerScore: 0,
        peerScore: 0,
        finalScore: 0,
        grade: '',
        calibratedGrade: '',
        status: 'PENDING',
        remark: '',
        updatedAt: ''
      })
    }
    return rows.get(employeeId)
  }
  reviews.filter(item => item.status === 'SUBMITTED').forEach(item => {
    const row = ensure(item.employeeId, item.employeeName)
    if (item.reviewType === 'SELF') {
      row.selfScore = num(item.score)
    } else if (item.reviewType === 'MANAGER') {
      row.managerScore = num(item.score)
    }
  })
  calibrations.forEach(item => {
    const row = ensure(item.employeeId, item.employeeName)
    row.calibratedGrade = item.calibratedGrade || row.calibratedGrade
    row.remark = item.comment || row.remark
    row.status = 'CALIBRATED'
    row.updatedAt = formatDateTime(item.createdAt)
  })
  results.forEach(item => {
    const row = ensure(item.employeeId, item.employeeName)
    row.selfScore = item.selfScore === null || item.selfScore === undefined ? row.selfScore : num(item.selfScore)
    row.managerScore = item.managerScore === null || item.managerScore === undefined ? row.managerScore : num(item.managerScore)
    row.finalScore = num(item.finalScore)
    row.grade = item.grade || row.grade
    row.calibratedGrade = row.calibratedGrade || item.grade || ''
    row.status = 'PUBLISHED'
  })
  const items = Array.from(rows.values()).map(row => {
    if (!row.finalScore) {
      row.finalScore = row.managerScore || row.selfScore
    }
    if (!row.grade && row.finalScore) {
      row.grade = row.calibratedGrade || gradeOf(row.finalScore)
    }
    return row
  })
  return {
    items,
    total: items.length,
    distribution: buildDistribution(results),
    summary: {
      total: items.length,
      pending: items.filter(item => item.status === 'PENDING').length,
      calibrated: items.filter(item => item.status === 'CALIBRATED').length,
      published: items.filter(item => item.status === 'PUBLISHED').length,
      cycleStatus: cycle.status || ''
    }
  }
}

function gradeOf(score) {
  const value = num(score)
  if (value >= 90) {
    return 'A'
  }
  if (value >= 80) {
    return 'B'
  }
  if (value >= 70) {
    return 'C'
  }
  return 'D'
}

export function toCalibrationRequest(body = {}, calibratedScore) {
  return {
    employeeId: body.employeeId,
    calibratedScore: body.calibratedScore === undefined
      ? num(calibratedScore)
      : num(body.calibratedScore),
    grade: GRADE_ALIASES[body.grade] || body.grade || null,
    comment: body.remark || body.comment || null
  }
}
