// 真实接口适配层：把 ecosystem/contracts/openapi/hcm.yaml 的出参转换为组件视图模型，
// 并把组件表单字段翻译为契约入参。mock 模式不经过本层（mock 数据已按视图模型构造）。

const STATUS_TO_VIEW = { PROBATION: 'PROBATION', ACTIVE: 'ACTIVE', LEFT: 'OFFBOARDED' }
const STATUS_TO_QUERY = {
  ALL: 'ALL',
  ACTIVE: 'ACTIVE',
  PROBATION: 'PROBATION',
  OFFBOARDED: 'LEFT',
  PENDING_ONBOARD: 'ALL'
}
const GENDER_TO_VIEW = { MALE: '男', FEMALE: '女' }
const GENDER_TO_API = { 男: 'MALE', 女: 'FEMALE' }
const EMPLOYMENT_TO_VIEW = {
  FULL_TIME: '全职',
  PART_TIME: '劳务',
  INTERN: '实习',
  DISPATCH: '外包'
}
const EMPLOYMENT_TO_API = {
  全职: 'FULL_TIME',
  实习: 'INTERN',
  外包: 'DISPATCH',
  劳务: 'PART_TIME'
}
const CONTRACT_TO_VIEW = {
  FIXED_TERM: '固定期限',
  OPEN_ENDED: '无固定期限',
  INTERNSHIP: '实习协议'
}
const MOVEMENT_TYPE = {
  ONBOARDED: 'ONBOARD',
  REGULARIZED: 'REGULARIZE',
  TRANSFERRED: 'TRANSFER',
  OFFBOARDED: 'OFFBOARD'
}

function monthsBetween(dateText) {
  if (!dateText) {
    return 0
  }
  const start = new Date(`${dateText}T00:00:00`)
  if (Number.isNaN(start.getTime())) {
    return 0
  }
  const now = new Date()
  const months = (now.getFullYear() - start.getFullYear()) * 12 + (now.getMonth() - start.getMonth())
  return Math.max(0, now.getDate() >= start.getDate() ? months : months - 1)
}

/** 工号默认值：入职表单与适配层共用，形如 FL20261217001 */
export function defaultEmployeeNo(prefix = 'FL') {
  const now = new Date()
  const date = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}`
  const serial = String(Math.floor(Math.random() * 900) + 100)
  return `${prefix}${date}${serial}`
}

export function toEmployeeView(employee) {
  if (!employee) {
    return null
  }
  return {
    id: employee.id,
    employeeNo: employee.employeeNo,
    name: employee.name,
    gender: GENDER_TO_VIEW[employee.gender] || '',
    phone: employee.mobile || '',
    email: employee.email || '',
    idCardMasked: employee.idCardMasked || '',
    departmentId: employee.department?.id || '',
    departmentName: employee.department?.name || '',
    positionId: employee.position?.id || '',
    positionName: employee.position?.name || '',
    managerName: employee.manager?.name || '',
    level: '',
    status: STATUS_TO_VIEW[employee.status] || employee.status,
    hireDate: employee.hireDate || '',
    regularDate: employee.regularizationDate || '',
    probationEndDate: employee.probationEndDate || '',
    leaveDate: employee.leaveDate || '',
    leaveReason: employee.leaveReason || '',
    employmentType: EMPLOYMENT_TO_VIEW[employee.employmentType] || employee.employmentType || '',
    workLocation: '',
    iamAccount: employee.iamAccount || null
  }
}

export function toEmployeePage(page) {
  return {
    items: (page?.items || []).map(toEmployeeView),
    total: page?.total || 0,
    page: page?.page || 1,
    size: page?.size || 20
  }
}

export function toRosterQuery(params = {}) {
  return { ...params, status: STATUS_TO_QUERY[params.status] || 'ALL' }
}

/** 员工详情：契约返回 {employee, directReports, contracts}，时间线需单独取 */
export function toEmployeeDetail(payload, timelineItems = []) {
  const view = toEmployeeView(payload?.employee)
  if (!view) {
    return null
  }
  const contracts = payload.contracts || []
  const first = contracts[0] || null
  const employment = {
    departmentName: view.departmentName,
    departmentPath: view.departmentName,
    positionName: view.positionName,
    level: '',
    managerName: view.managerName,
    hireDate: view.hireDate,
    regularDate: view.regularDate,
    employmentType: view.employmentType,
    workLocation: '',
    tenureMonths: monthsBetween(view.hireDate)
  }
  const contract = {
    contractNo: first?.contractNo || '—',
    type: first ? CONTRACT_TO_VIEW[first.contractType] || first.contractType : '—',
    startDate: first?.startDate || '—',
    endDate: first?.endDate || '—',
    signCount: contracts.length,
    status: first?.status || '—'
  }
  const items = timelineItems || []
  const timeline = items.map(item => ({
    id: item.id,
    title: item.eventLabel,
    detail: item.remark || '',
    at: item.effectiveDate,
    operator: item.operator || ''
  }))
  const movements = items.map(item => ({
    id: item.id,
    type: MOVEMENT_TYPE[item.eventType] || item.eventType,
    effectiveDate: item.effectiveDate,
    fromDepartment: item.fromDepartment?.name || '—',
    toDepartment: item.toDepartment?.name || '—',
    fromPosition: item.fromPosition?.name || '—',
    toPosition: item.toPosition?.name || '—',
    operator: item.operator || '',
    remark: item.remark || ''
  }))
  return {
    employee: view,
    employment,
    contract,
    timeline,
    movements,
    directReports: payload.directReports || [],
    contracts
  }
}

/** 组织树 + 编制：契约 OrgTree 不含编制落位，编制数据由 /api/hcm/headcount 补齐 */
export function toOrgView(tree, headcounts = []) {
  const byDepartment = new Map()
  ;(headcounts || []).forEach(item => {
    if (!byDepartment.has(item.departmentId)) {
      byDepartment.set(item.departmentId, [])
    }
    byDepartment.get(item.departmentId).push(item)
  })
  let establishmentTotal = 0
  const convert = node => {
    const rows = byDepartment.get(node.id) || []
    const establishment = rows.reduce((sum, item) => sum + (item.plannedCount || 0), 0)
    establishmentTotal += establishment
    const headcount = node.employeeCount || 0
    return {
      id: node.id,
      code: node.code,
      name: node.name,
      leader: node.managerName || '',
      location: '',
      headcount,
      establishment,
      vacancy: Math.max(0, establishment - headcount),
      positions: rows.map(item => ({
        id: item.positionId,
        name: item.positionName || item.positionId,
        code: '',
        level: '',
        departmentId: item.departmentId,
        headcount: item.filledCount || 0,
        establishment: item.plannedCount || 0,
        vacancy: Math.max(0, (item.plannedCount || 0) - (item.filledCount || 0))
      })),
      children: (node.children || []).map(convert)
    }
  }
  const departments = (tree?.legalEntities || []).flatMap(entity =>
    (entity.departments || []).map(convert)
  )
  const headcount = tree?.employeeCount || 0
  return {
    departments,
    totals: {
      departmentCount: tree?.departmentCount || 0,
      headcount,
      establishment: establishmentTotal,
      vacancy: Math.max(0, establishmentTotal - headcount)
    }
  }
}

export function toDirectoryPage(page) {
  return {
    items: (page?.items || []).map(item => ({
      id: item.employeeId,
      employeeId: item.employeeId,
      employeeNo: item.employeeNo,
      name: item.name,
      departmentName: item.departmentName || '',
      positionName: item.positionName || '',
      managerName: item.managerName || '',
      phone: item.mobile || '',
      email: item.email || '',
      status: 'ACTIVE'
    })),
    total: page?.total || 0,
    page: page?.page || 1,
    size: page?.size || 20
  }
}

/** 表单元数据：状态/枚举选项沿用前端中文常量，仅回填空的部门与岗位占位 */
export function toMetaView() {
  return { departments: [], positions: [] }
}

export function toDepartmentRequest(body = {}) {
  return {
    code: body.code,
    name: body.name,
    parentId: body.parentId || null,
    legalEntityId: null,
    managerEmployeeId: null,
    sortOrder: Number(body.sortOrder) || 0
  }
}

export function toDepartmentUpdate(body = {}) {
  return { name: body.name, status: body.status || 'ACTIVE' }
}

export function toPositionRequest(body = {}) {
  return {
    code: body.code || `POS-${Date.now().toString(36).toUpperCase()}`,
    name: body.name,
    jobFamily: body.jobFamily || null,
    jobLevel: body.level || body.jobLevel || null
  }
}

export function toPositionUpdate(body = {}) {
  return { name: body.name, jobLevel: body.level || body.jobLevel || null, status: body.status || 'ACTIVE' }
}

export function toOnboardRequest(body = {}) {
  return {
    employeeNo: (body.employeeNo || '').trim() || defaultEmployeeNo(),
    name: (body.name || '').trim(),
    gender: GENDER_TO_API[body.gender] || null,
    mobile: body.phone || null,
    email: body.email || null,
    departmentId: body.departmentId || null,
    positionId: body.positionId || null,
    hireDate: body.hireDate || null,
    employmentType: EMPLOYMENT_TO_API[body.employmentType] || 'FULL_TIME',
    username: null
  }
}

export function toRegularizeRequest(body = {}) {
  const result = (body.result || '').trim()
  const comment = (body.comment || '').trim()
  return {
    effectiveDate: body.effectiveDate || null,
    remark: result ? `${result}：${comment}` : comment
  }
}

export function toTransferRequest(body = {}) {
  return {
    departmentId: body.toDepartmentId || null,
    positionId: body.toPositionId || null,
    effectiveDate: body.effectiveDate || null,
    remark: body.reason || null
  }
}

export function toOffboardRequest(body = {}) {
  const reason = [body.type, body.reason].filter(Boolean).join('：')
  const handover = body.handoverTo ? `（工作交接：${body.handoverTo}）` : ''
  return {
    leaveDate: body.leaveDate || null,
    reason: `${reason}${handover}`.trim() || null
  }
}
