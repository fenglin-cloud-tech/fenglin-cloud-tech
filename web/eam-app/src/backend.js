// 真实接口适配层：把 /api/eam/** 的契约出参转换为组件视图模型，并把表单字段翻译为契约入参。
// 契约文件 ecosystem/contracts/openapi/eam.yaml 由后端团队维护；本层对字段命名做了兼容性映射
// （originalCost/originalValue、netBookValue/netValue 等），路径保持 /api/eam/** 的 REST 布局。

import { DEPRECIATION_METHOD_LABELS, WORK_ORDER_SLA_HOURS } from './constants'
import { findBookingConflicts, workOrderOverdue } from './facility'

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

function pageOf(payload) {
  if (Array.isArray(payload)) {
    return { items: payload, total: payload.length, page: 1, size: payload.length }
  }
  return payload || {}
}

export function toAttachment(item, index = 0) {
  return {
    id: item.id || `att_${index}`,
    name: item.name || item.fileName || '附件',
    size: item.size || item.fileSize || '—',
    type: item.type || text(item.name || item.fileName).split('.').pop(),
    uploadedAt: item.uploadedAt || item.createdAt || '',
    placeholder: item.placeholder !== false
  }
}

export function toTimelineItem(item, index = 0) {
  return {
    id: item.id || `tl_${index}`,
    at: item.at || item.occurredAt || item.eventDate || item.createdAt || item.effectiveDate || '',
    type: item.type || item.eventType || item.action || 'EVENT',
    title:
      item.title || item.eventTypeLabel || item.eventLabel || item.actionLabel || '资产变更',
    operator: item.operator || item.operatorName || '',
    detail: item.detail || item.remark || ''
  }
}

export function toDepreciationRow(item) {
  return {
    period: item.period || item.periodNo || '',
    amount: num(pickFirst(item.amount, item.depreciation, item.monthlyAmount)),
    accumulated: num(pickFirst(item.accumulated, item.accumulatedDepreciation, item.accumulatedAfter)),
    netValue: num(pickFirst(item.netValue, item.netBookValue, item.netAfter)),
    status: item.status || 'POSTED'
  }
}

/** 折旧明细行：契约 DepreciationLine（assetName/netBefore/netAfter）与视图模型字段兼容 */
export function toDepreciationLine(item) {
  return {
    assetId: item.assetId || item.id || '',
    assetNo: text(item.assetNo),
    name: text(pickFirst(item.name, item.assetName)),
    categoryName: text(pickFirst(item.categoryName, item.categoryCode)),
    method: item.method || 'STRAIGHT_LINE',
    amount: num(pickFirst(item.amount, item.depreciation, item.monthlyAmount)),
    accumulatedBefore: num(pickFirst(item.accumulatedBefore, item.netBefore, 0)),
    accumulatedAfter: num(pickFirst(item.accumulatedAfter, item.accumulated)),
    netValueAfter: num(pickFirst(item.netValueAfter, item.netAfter, item.netValue)),
    status: item.status || 'NORMAL',
    reason: item.reason || ''
  }
}

export function toAsset(raw) {
  if (!raw) {
    return null
  }
  const category = raw.category || {}
  const department = raw.department || {}
  const location = raw.location || {}
  const originalValue = num(pickFirst(raw.originalValue, raw.originalCost, raw.purchaseValue, raw.cost))
  const accumulatedDepreciation = num(
    pickFirst(raw.accumulatedDepreciation, raw.accumulated, raw.depreciatedAmount)
  )
  const netValue = num(pickFirst(raw.netValue, raw.netBookValue, originalValue - accumulatedDepreciation))
  const residualRate = num(pickFirst(raw.residualRate, raw.salvageRate))
  const usefulLifeMonths = num(pickFirst(raw.usefulLifeMonths, raw.usefulLife)) || 60
  const monthlyDepreciation = num(
    pickFirst(
      raw.monthlyDepreciation,
      raw.monthlyAmount,
      raw.depreciationPerMonth,
      originalValue > 0
        ? (originalValue * (1 - residualRate)) / usefulLifeMonths
        : 0
    )
  )
  return {
    id: raw.id || raw.assetId || '',
    assetNo: text(pickFirst(raw.assetNo, raw.code, raw.number)),
    name: text(raw.name || raw.assetName),
    categoryId: text(pickFirst(raw.categoryId, category.id)),
    categoryName: text(pickFirst(raw.categoryName, category.name)),
    departmentId: text(pickFirst(raw.departmentId, department.id)),
    departmentName: text(pickFirst(raw.departmentName, department.name)),
    locationId: text(pickFirst(raw.locationId, location.id)),
    locationName: text(pickFirst(raw.locationName, location.name)),
    company: text(pickFirst(raw.company, location.company)),
    status: raw.status || 'IN_USE',
    spec: text(pickFirst(raw.spec, raw.specification, raw.model)),
    brand: text(raw.brand),
    unit: text(raw.unit) || '台',
    quantity: num(raw.quantity) || 1,
    originalValue,
    accumulatedDepreciation,
    netValue,
    residualRate,
    residualValue: num(pickFirst(raw.residualValue, raw.salvageValue, originalValue * residualRate)),
    monthlyDepreciation,
    method: raw.method || raw.depreciationMethod || 'STRAIGHT_LINE',
    methodLabel:
      raw.methodLabel || DEPRECIATION_METHOD_LABELS[raw.method || raw.depreciationMethod] || '',
    usefulLifeMonths: num(pickFirst(raw.usefulLifeMonths, raw.usefulLife)) || 60,
    usedMonths: num(pickFirst(raw.usedMonths, raw.depreciatedMonths)),
    remainingMonths: num(
      pickFirst(
        raw.remainingMonths,
        (num(pickFirst(raw.usefulLifeMonths, raw.usefulLife)) || 60) -
          num(pickFirst(raw.usedMonths, raw.depreciatedMonths))
      )
    ),
    purchaseDate: text(raw.purchaseDate),
    startDate: text(pickFirst(raw.startDate, raw.inServiceDate, raw.availableDate)),
    supplier: text(raw.supplier || raw.supplierName),
    keeperName: text(pickFirst(raw.keeperName, raw.custodian, raw.custodianName)),
    // 契约只有一个保管人字段：在用/借出时视为使用人，入账未领用时仅作保管人
    userName: text(
      pickFirst(
        raw.userName,
        ['IN_USE', 'BORROWED'].includes(raw.status) ? raw.custodianName : '',
        raw.employeeName,
        raw.holderName
      )
    ),
    userEmployeeNo: text(raw.userEmployeeNo || raw.employeeNo),
    warrantyEnd: text(raw.warrantyEnd || raw.warrantyExpireDate),
    borrowedBy: text(raw.borrowedBy || raw.borrower),
    borrowDate: text(raw.borrowDate),
    borrowDueDate: text(raw.borrowDueDate || raw.expectedReturnDate),
    repairVendor: text(raw.repairVendor || raw.vendor),
    repairReason: text(raw.repairReason || raw.repairRemark),
    repairDate: text(raw.repairDate),
    scrapReason: text(raw.scrapReason),
    scrapDate: text(pickFirst(raw.scrapDate, raw.disposedAt)),
    disposeType: text(raw.disposeType),
    remark: text(raw.remark),
    timeline: (raw.timeline || raw.movements || raw.events || []).map(toTimelineItem),
    attachments: (raw.attachments || raw.files || []).map(toAttachment),
    depreciationSchedule: (raw.depreciationSchedule || raw.depreciations || raw.depreciationRows || []).map(
      toDepreciationRow
    )
  }
}

/** 详情接口返回 { asset, timeline }；兼容直接返回资产卡片的实现 */
export function toAssetDetail(raw) {
  if (!raw) {
    return null
  }
  const asset = toAsset(raw.asset || raw)
  if (!asset) {
    return null
  }
  const timeline = raw.timeline || asset.timeline || []
  return { ...asset, timeline: timeline.map(toTimelineItem) }
}

export function toAssetPage(payload) {
  const page = pageOf(payload)
  return {
    items: (page.items || page.records || []).map(toAsset),
    total: num(page.total),
    page: num(page.page) || 1,
    size: num(page.size) || 10,
    summary: page.summary
      ? {
          count: num(page.summary.count),
          originalValue: num(pickFirst(page.summary.originalValue, page.summary.originalCost)),
          netValue: num(pickFirst(page.summary.netValue, page.summary.netBookValue))
        }
      : null
  }
}

export function toOverview(raw) {
  if (!raw) {
    return null
  }
  const totals = raw.totals || {}
  return {
    period: raw.period || '',
    totals: {
      count: num(pickFirst(totals.count, totals.assetCount)),
      originalValue: num(pickFirst(totals.originalValue, totals.originalCost)),
      netValue: num(pickFirst(totals.netValue, totals.netBookValue)),
      accumulatedDepreciation: num(totals.accumulatedDepreciation),
      monthlyDepreciation: num(pickFirst(totals.monthlyDepreciation, totals.currentMonthDepreciation)),
      idleCount: num(totals.idleCount),
      repairingCount: num(totals.repairingCount),
      borrowedCount: num(totals.borrowedCount),
      lostCount: num(totals.lostCount),
      disposedCount: num(totals.disposedCount)
    },
    byCategory: (raw.byCategory || raw.categories || []).map(item => ({
      categoryId: text(pickFirst(item.categoryId, item.id)),
      name: text(pickFirst(item.name, item.categoryName)),
      count: num(item.count),
      originalValue: num(pickFirst(item.originalValue, item.originalCost)),
      netValue: num(pickFirst(item.netValue, item.netBookValue)),
      ratio: num(item.ratio)
    })),
    byDepartment: (raw.byDepartment || raw.departments || []).map(item => ({
      departmentId: text(pickFirst(item.departmentId, item.id)),
      name: text(pickFirst(item.name, item.departmentName)),
      count: num(item.count),
      netValue: num(pickFirst(item.netValue, item.netBookValue)),
      originalValue: num(pickFirst(item.originalValue, item.originalCost))
    })),
    byStatus: (raw.byStatus || raw.statuses || []).map(item => ({
      status: item.status || item.value,
      name: item.name || item.label || item.status,
      count: num(item.count),
      ratio: num(item.ratio)
    })),
    recentMovements: (raw.recentMovements || raw.movements || []).map((item, index) => ({
      id: item.id || `mv_${index}`,
      assetId: item.assetId || '',
      assetNo: text(item.assetNo),
      assetName: text(pickFirst(item.assetName, item.name)),
      at: item.at || item.occurredAt || '',
      type: item.type || item.action || 'EVENT',
      title: item.title || item.actionLabel || '资产变更',
      operator: item.operator || '',
      detail: item.detail || item.remark || ''
    })),
    depreciation: { posted: Boolean(raw.depreciation?.posted || raw.depreciationPosted) },
    inventory: {
      activePlanCount: num(raw.inventory?.activePlanCount),
      pendingTaskCount: num(raw.inventory?.pendingTaskCount)
    }
  }
}

export function toDepreciationPreview(raw) {
  if (!raw) {
    return null
  }
  const items = (raw.items || []).map(toDepreciationLine)
  return {
    period: raw.period || '',
    alreadyRun: Boolean(raw.alreadyRun || raw.posted),
    assetCount: num(pickFirst(raw.assetCount, items.length)),
    skippedCount: num(raw.skippedCount),
    amount: num(pickFirst(raw.amount, raw.totalAmount)),
    items,
    run: raw.run || null
  }
}

export function toDepreciationRun(raw) {
  if (!raw) {
    return null
  }
  return {
    id: raw.id || raw.period || '',
    period: raw.period || raw.periodNo || '',
    status: raw.status || 'POSTED',
    assetCount: num(raw.assetCount),
    amount: num(pickFirst(raw.amount, raw.totalAmount)),
    eventId: raw.eventId || '',
    operator: raw.operator || '',
    runAt: raw.runAt || raw.createdAt || '',
    remark: raw.remark || '',
    items: (raw.items || []).map(toDepreciationLine)
  }
}

export function toDepreciationRuns(payload) {
  const page = pageOf(payload)
  return (page.items || []).map(item => ({
    id: item.id || item.period,
    period: item.period || item.periodNo || '',
    runAt: item.runAt || item.createdAt || '',
    operator: item.operator || '',
    assetCount: num(item.assetCount),
    amount: num(pickFirst(item.amount, item.totalAmount)),
    status: item.status || 'POSTED'
  }))
}

/** 折旧明细分页 → 资产卡片折旧明细行（按期间倒序展示） */
export function toDepreciationRows(payload) {
  const page = pageOf(payload)
  return (page.items || []).map(item => ({
    period: item.period || item.periodNo || '',
    amount: num(item.amount),
    accumulated: num(pickFirst(item.accumulatedAfter, item.accumulated)),
    netValue: num(pickFirst(item.netAfter, item.netValue)),
    status: item.status || 'POSTED'
  }))
}

export function toInventoryTask(raw) {
  return {
    id: raw.id || '',
    planId: raw.planId || '',
    assetId: raw.assetId || '',
    assetNo: text(raw.assetNo),
    name: text(pickFirst(raw.name, raw.assetName, raw.surplusName)),
    categoryId: text(raw.categoryId || raw.surplusCategoryId),
    categoryName: text(raw.categoryName),
    departmentName: text(raw.departmentName),
    expectedLocationId: text(raw.expectedLocationId),
    expectedLocationName: text(raw.expectedLocationName),
    actualLocationId: text(raw.actualLocationId),
    actualLocationName: text(raw.actualLocationName),
    result: raw.result || raw.checkResult || 'PENDING',
    differenceType: raw.differenceType || '',
    surplusName: text(raw.surplusName),
    surplusSpec: text(raw.surplusSpec),
    surplusCategoryId: text(raw.surplusCategoryId),
    surplusOriginalCost: num(raw.surplusOriginalCost),
    handled: Boolean(raw.handled),
    handler: text(raw.handler),
    handledAt: text(raw.handledAt),
    remark: text(raw.remark),
    handleRemark: text(raw.handleRemark || raw.remark),
    checkedBy: text(raw.checkedBy || raw.handler),
    checkedAt: text(raw.checkedAt)
  }
}

/** 详情接口返回 { plan, tasks }；兼容直接返回计划（含 tasks）的实现 */
export function toInventoryPlan(raw, { withTasks = false } = {}) {
  if (!raw) {
    return null
  }
  const source = raw.plan || raw
  const tasks = (raw.tasks || source.tasks || []).map(toInventoryTask)
  return {
    id: source.id || '',
    code: text(pickFirst(source.code, source.planNo)),
    name: text(source.name),
    scope: text(pickFirst(source.scope, source.scopeDepartmentName)),
    categoryId: text(source.categoryId),
    locationId: text(source.locationId),
    departmentId: text(pickFirst(source.departmentId, source.scopeDepartmentId)),
    owner: text(source.owner || source.ownerName),
    startDate: text(pickFirst(source.startDate, source.plannedDate)),
    endDate: text(source.endDate),
    plannedDate: text(pickFirst(source.plannedDate, source.startDate)),
    status: source.status || 'DRAFT',
    remark: text(source.remark),
    taskCount: num(pickFirst(source.taskCount, tasks.length)),
    checkedCount: num(source.checkedCount),
    surplusCount: num(pickFirst(source.surplusCount, source.gainCount)),
    deficitCount: num(pickFirst(source.deficitCount, source.lossCount)),
    pendingHandleCount: num(source.pendingHandleCount),
    tasks: withTasks ? tasks : undefined
  }
}

export function toInventoryPlans(payload) {
  const page = pageOf(payload)
  return (page.items || []).map(item => toInventoryPlan(item))
}

function optionsOf(list = []) {
  return list.map(item => ({
    value: item.code || item.value || '',
    label: item.name || item.label || item.code || ''
  }))
}

export function toMeta(raw) {
  const data = raw || {}
  return {
    currentPeriod: data.currentPeriod || '',
    statuses: optionsOf(data.statuses || data.assetStatuses),
    methods: optionsOf(data.methods || data.depreciationMethods),
    categories: (data.categories || []).map(item => ({
      id: item.id,
      code: text(item.code),
      name: text(item.name),
      method: item.method || item.depreciationMethod || 'STRAIGHT_LINE',
      usefulLifeMonths: num(pickFirst(item.usefulLifeMonths, item.usefulLife)),
      residualRate: num(pickFirst(item.residualRate, item.salvageRate)),
      description: text(item.description),
      assetCount: num(item.assetCount)
    })),
    locations: (data.locations || []).map(item => ({
      id: item.id,
      code: text(item.code),
      name: text(item.name),
      address: text(item.address),
      assetCount: num(item.assetCount)
    })),
    departments: (data.departments || []).map(item => ({
      id: item.id,
      name: text(item.name),
      code: text(item.code)
    }))
  }
}

/** 购置入账入参：契约 CreateAssetRequest，仅提交后端落库字段 */
export function toAssetRequest(body = {}) {
  return {
    name: text(body.name).trim(),
    categoryId: body.categoryId || null,
    departmentId: body.departmentId || null,
    departmentName: body.departmentName || null,
    locationId: body.locationId || null,
    spec: body.spec || null,
    purchaseDate: body.purchaseDate || null,
    originalCost: Number(body.originalValue ?? body.originalCost) || 0,
    custodianName: body.keeperName || body.userName || null,
    remark: body.remark || null
  }
}

/** 动作入参：与 /api/eam/assets/{id}/{action} 的请求体一致 */
export function toActionRequest(action, body = {}) {
  switch (action) {
    case 'issue':
      return {
        departmentId: body.departmentId || null,
        departmentName: body.departmentName || null,
        custodianId: body.custodianId || null,
        custodianName: body.custodianName || body.userName || null,
        locationId: body.locationId || null,
        date: body.date || null,
        remark: body.remark || null
      }
    case 'return':
      return {
        locationId: body.locationId || null,
        date: body.date || null,
        remark: body.remark || null
      }
    case 'transfer':
      return {
        departmentId: body.departmentId || null,
        departmentName: body.departmentName || null,
        custodianId: body.custodianId || null,
        custodianName: body.custodianName || null,
        locationId: body.locationId || null,
        date: body.date || null,
        reason: body.reason || body.remark || null
      }
    case 'borrow':
      return {
        borrower: body.borrower || body.borrowedBy || null,
        borrowerDepartment: body.borrowerDepartment || null,
        date: body.date || null,
        remark: body.remark || null
      }
    case 'give-back':
      return {
        date: body.date || null,
        remark: body.remark || null
      }
    case 'repair':
      return {
        action: body.action || 'START',
        vendor: body.vendor || body.repairVendor || null,
        cost: Number(body.cost) || 0,
        date: body.date || null,
        remark: body.remark || body.repairReason || null
      }
    case 'dispose':
      return {
        disposeType: body.disposeType || 'SCRAP',
        disposeDate: body.disposeDate || body.scrapDate || body.date || null,
        income: Number(body.income) || 0,
        reason: body.reason || body.scrapReason || null
      }
    default:
      return { ...body }
  }
}

/** 新建盘点计划入参：契约 CreatePlanRequest（范围按部门 + 计划起止日期） */
export function toInventoryRequest(body = {}) {
  const plannedDate = body.plannedDate || body.startDate || null
  return {
    name: text(body.name).trim(),
    startDate: plannedDate,
    endDate: body.endDate || plannedDate,
    scopeDepartmentId: body.departmentId || body.scopeDepartmentId || null,
    scopeDepartmentName: body.departmentName || body.scopeDepartmentName || null,
    owner: body.owner || null,
    remark: body.remark || null
  }
}

export function toCategoryRequest(body = {}) {
  return {
    code: body.code || null,
    name: text(body.name).trim(),
    method: body.method || 'STRAIGHT_LINE',
    usefulLifeMonths: Number(body.usefulLifeMonths) || 0,
    residualRate: Number(body.residualRate) || 0
  }
}

export function toLocationRequest(body = {}) {
  return {
    code: body.code || null,
    name: text(body.name).trim(),
    address: body.address || null
  }
}

/* ---------- 设施与空间 ---------- */

function listPayload(payload) {
  const page = pageOf(payload)
  return page.items || page.records || (Array.isArray(payload) ? payload : [])
}

function pad2(value) {
  return String(value).padStart(2, '0')
}

function dateTextOf(date = new Date()) {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

function dateTimeTextOf(date) {
  return `${dateTextOf(date)}T${pad2(date.getHours())}:${pad2(date.getMinutes())}:${pad2(
    date.getSeconds()
  )}`
}

/** 拆分契约的 date-time：兼容 2026-12-19T10:00:00 与 2026-12-19 10:00 两种写法 */
function splitDateTime(value) {
  const source = text(value).replace('T', ' ').trim()
  if (!source) {
    return { date: '', time: '' }
  }
  const [datePart, timePart = ''] = source.split(' ')
  return { date: datePart, time: timePart.slice(0, 5) }
}

function shiftHours(value, hours) {
  const target = new Date(text(value).replace(' ', 'T'))
  if (Number.isNaN(target.getTime())) {
    return text(value)
  }
  target.setHours(target.getHours() + hours)
  return dateTimeTextOf(target)
}

/** 契约楼宇只有地址，视图展示城市：从「上海市…」这类地址前缀推导 */
function cityOf(address) {
  const matched = text(address).match(/^([\u4e00-\u9fa5]{2,4})市/)
  return matched ? matched[1] : ''
}

function countByStatus(items, status) {
  return items.filter(item => item.status === status).length
}

// 契约枚举 → 视图枚举（视图模型保持不变）
const BOOKING_STATUS_TO_VIEW = { BOOKED: 'CONFIRMED', FINISHED: 'CONFIRMED', CANCELLED: 'CANCELLED' }
const VISITOR_STATUS_TO_VIEW = {
  PENDING: 'PENDING',
  REGISTERED: 'APPROVED',
  CHECKED_IN: 'CHECKED_IN',
  CHECKED_OUT: 'CHECKED_OUT',
  CANCELLED: 'CANCELLED'
}
const ACCESS_RESULT_TO_VIEW = { ALLOWED: 'PASS', DENIED: 'DENIED' }
const WORK_ORDER_STATUS_TO_VIEW = {
  SUBMITTED: 'PENDING',
  ACCEPTED: 'ACCEPTED',
  IN_PROGRESS: 'PROCESSING',
  COMPLETED: 'COMPLETED',
  CLOSED: 'COMPLETED'
}
const WORK_ORDER_PRIORITY_TO_VIEW = { LOW: 'LOW', NORMAL: 'MEDIUM', HIGH: 'HIGH', URGENT: 'HIGH' }
// 视图枚举 → 契约枚举（提交时使用）
const WORK_ORDER_PRIORITY_TO_API = { LOW: 'LOW', MEDIUM: 'NORMAL', HIGH: 'HIGH', URGENT: 'URGENT' }
const ALLOCATION_BASIS_LABELS = { AREA: '按面积分摊', HEADCOUNT: '按人数分摊' }

export function toFacilityOverview(raw) {
  if (!raw) {
    return null
  }
  const totals = raw.totals || {}
  const seats = raw.seats || {}
  const meeting = raw.meeting || raw.meetingRooms || {}
  const access = raw.access || {}
  const visitors = raw.visitors || {}
  const energy = raw.energy || {}
  const workOrders = raw.workOrders || {}
  const todayBookings = (raw.todayBookings || raw.bookings || []).map(toBooking)
  const activeVisitors = (raw.activeVisitors || []).map(toVisitor)
  const openOrders = (raw.openWorkOrders || []).map(toWorkOrder)
  const allocations = (raw.energyAllocations || []).map(toEnergyAllocation)
  const totalSeats = num(pickFirst(seats.total, seats.count, totals.totalSeats))
  const occupiedSeats = num(pickFirst(seats.occupied, seats.occupiedCount, totals.occupiedSeats))
  return {
    updatedAt: text(pickFirst(raw.updatedAt, raw.generatedAt)),
    buildings: num(pickFirst(raw.buildings, raw.buildingCount, totals.buildings)),
    floors: num(pickFirst(raw.floors, raw.floorCount, totals.floors)),
    rooms: num(pickFirst(raw.rooms, raw.roomCount, totals.rooms)),
    seats: {
      total: totalSeats,
      occupied: occupiedSeats,
      vacant: num(
        pickFirst(seats.vacant, seats.vacantCount, totals.vacantSeats, totalSeats - occupiedSeats)
      ),
      reserved: num(pickFirst(seats.reserved, totals.reservedSeats)),
      maintenance: num(pickFirst(seats.maintenance, totals.maintenanceSeats)),
      occupancyRate: num(pickFirst(seats.occupancyRate, seats.rate, totals.occupancyRate))
    },
    meeting: {
      roomCount: num(pickFirst(meeting.roomCount, meeting.total, totals.meetingRooms)),
      todayBookingCount: num(
        pickFirst(
          meeting.todayBookingCount,
          meeting.bookingCount,
          totals.bookingsToday,
          todayBookings.length
        )
      ),
      conflictCount: num(
        pickFirst(meeting.conflictCount, meeting.conflicts, findBookingConflicts(todayBookings).length)
      )
    },
    // 契约总览未提供门禁统计：缺失时按 0 展示，门禁页签仍由 /access-rules、/access-records 取数
    access: {
      permissionCount: num(pickFirst(access.permissionCount, access.activeCount)),
      todayRecordCount: num(pickFirst(access.todayRecordCount, access.recordCount)),
      deniedCount: num(pickFirst(access.deniedCount, access.denied))
    },
    visitors: {
      total: num(pickFirst(visitors.total, totals.visitorsToday, activeVisitors.length)),
      pending: num(pickFirst(visitors.pending, totals.pendingVisitors)),
      approved: num(pickFirst(visitors.approved, countByStatus(activeVisitors, 'APPROVED'))),
      onSite: num(
        pickFirst(visitors.onSite, visitors.checkedIn, countByStatus(activeVisitors, 'CHECKED_IN'))
      ),
      finished: num(
        pickFirst(visitors.finished, visitors.checkedOut, countByStatus(activeVisitors, 'CHECKED_OUT'))
      )
    },
    energy: {
      period: text(pickFirst(energy.period, raw.period)),
      meterCount: num(pickFirst(energy.meterCount, energy.meters, 0)),
      pendingMeterCount: num(pickFirst(energy.pendingMeterCount, 0)),
      usage: num(
        pickFirst(energy.usage, allocations.reduce((total, item) => total + item.usage, 0))
      ),
      amount: num(pickFirst(energy.amount, energy.totalAmount, totals.energyAmount))
    },
    workOrders: {
      total: num(pickFirst(workOrders.total, openOrders.length)),
      pending: num(pickFirst(workOrders.pending, countByStatus(openOrders, 'PENDING'))),
      active: num(
        pickFirst(workOrders.active, workOrders.open, totals.openWorkOrders, openOrders.length)
      ),
      completed: num(pickFirst(workOrders.completed, 0)),
      overdue: num(pickFirst(workOrders.overdue, openOrders.filter(item => item.overdue).length))
    }
  }
}

/** 工位按房间汇总，用于回填房间的空闲 / 占用数量（契约房间只有 capacity，无工位统计） */
function seatStatsByRoom(seats = []) {
  const stats = {}
  ;(Array.isArray(seats) ? seats : []).forEach(seat => {
    const roomId = text(seat?.roomId)
    if (!roomId) {
      return
    }
    if (!stats[roomId]) {
      stats[roomId] = { total: 0, occupied: 0, vacant: 0, reserved: 0, maintenance: 0 }
    }
    const entry = stats[roomId]
    entry.total += 1
    if (seat.status === 'OCCUPIED') {
      entry.occupied += 1
    } else if (seat.status === 'VACANT') {
      entry.vacant += 1
    } else if (seat.status === 'RESERVED') {
      entry.reserved += 1
    } else if (seat.status === 'MAINTENANCE') {
      entry.maintenance += 1
    }
  })
  return stats
}

export function toSpaceRoom(raw, stats = null) {
  const seatTotal = stats
    ? stats.total
    : num(pickFirst(raw.seatTotal, raw.capacity, raw.seats, raw.seatCount))
  const seatOccupied = stats
    ? stats.occupied
    : num(pickFirst(raw.seatOccupied, raw.occupied, raw.occupiedCount))
  const seatVacant = stats
    ? stats.vacant
    : num(pickFirst(raw.seatVacant, raw.vacant, Math.max(0, seatTotal - seatOccupied)))
  return {
    id: text(raw.id || raw.roomId),
    code: text(pickFirst(raw.code, raw.roomNo)),
    name: text(raw.name || raw.roomName),
    type: raw.type || raw.roomType || 'OFFICE',
    area: num(pickFirst(raw.area, raw.areaSqm)),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    floorName: text(pickFirst(raw.floorName, raw.floor)),
    capacity: num(raw.capacity),
    seatTotal,
    seatOccupied,
    seatVacant,
    seatReserved: stats ? stats.reserved : num(raw.seatReserved),
    seatMaintenance: stats ? stats.maintenance : num(raw.seatMaintenance)
  }
}

/**
 * 楼宇层级 → 空间视图模型。
 * 兼容三种出参：楼宇汇总数组、FacilityBuildingDetail（{building,floors,rooms}）与已嵌套 floors 的演示数据；
 * seats 为工位列表，用于按房间回填工位占用数量。
 */
export function toFacilityBuildings(payload, { seats = [] } = {}) {
  const stats = seatStatsByRoom(seats)
  return listPayload(payload).map(entry => {
    const building = entry.building || entry
    const floors = entry.floors || building.floors || building.children || []
    const rooms = entry.rooms || []
    const roomOf = floor =>
      floor.rooms || floor.children || rooms.filter(item => item.floorId === floor.id)
    return {
      id: text(building.id || building.buildingId),
      code: text(building.code),
      name: text(building.name || building.buildingName),
      city: text(pickFirst(building.city, cityOf(building.address))),
      address: text(building.address),
      status: building.status || 'ACTIVE',
      area: num(pickFirst(building.area, building.areaSqm)),
      seatTotal: num(building.seatTotal),
      seatOccupied: num(building.seatOccupied),
      occupancyRate: num(building.occupancyRate),
      floors: floors.map(floor => ({
        id: text(floor.id || floor.floorId),
        name: text(pickFirst(floor.name, floor.floorName)),
        level: num(pickFirst(floor.level, floor.floorNo)),
        area: num(pickFirst(floor.area, floor.areaSqm)),
        rooms: roomOf(floor).map(room => toSpaceRoom(room, stats[text(room.id)] || null))
      }))
    }
  })
}

/** FacilityWorkstation → 工位视图模型；room 用于补齐房间名称与类型（契约工位只有 roomId） */
export function toSeat(raw, { room = null } = {}) {
  return {
    id: text(raw.id || raw.seatId || raw.workstationId),
    code: text(pickFirst(raw.code, raw.seatNo, raw.workstationNo)),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    floorName: text(pickFirst(raw.floorName, raw.floor)),
    roomId: text(raw.roomId),
    roomName: text(pickFirst(raw.roomName, room?.name)),
    roomType: raw.roomType || room?.roomType || room?.type || 'OFFICE',
    seatType: raw.seatType || 'FIXED',
    zone: text(pickFirst(raw.zone, raw.zoneName)),
    status: raw.status || 'VACANT',
    assignee: text(pickFirst(raw.assignee, raw.occupantName, raw.occupant, raw.userName)),
    employeeNo: text(pickFirst(raw.employeeNo, raw.occupantNo)),
    department: text(pickFirst(raw.department, raw.departmentName)),
    assignedAt: text(pickFirst(raw.assignedAt, raw.assignedDate)),
    remark: text(raw.remark)
  }
}

export function toSeatPage(payload, { rooms = [] } = {}) {
  const page = pageOf(payload)
  const roomById = (Array.isArray(rooms) ? rooms : []).reduce((result, room) => {
    result[text(room?.id)] = room
    return result
  }, {})
  const items = (page.items || page.records || []).map(item =>
    toSeat(item, { room: roomById[text(item?.roomId)] || null })
  )
  return {
    items,
    total: num(page.total) || items.length,
    summary: {
      total: num(pickFirst(page.summary?.total, items.length)),
      occupied: num(pickFirst(page.summary?.occupied, countByStatus(items, 'OCCUPIED'))),
      vacant: num(pickFirst(page.summary?.vacant, countByStatus(items, 'VACANT')))
    }
  }
}

export function toMeetingRoom(raw) {
  // 契约 equipment 为字符串（如「投影、白板」），视图按标签数组渲染
  const equipment = Array.isArray(raw.equipment)
    ? raw.equipment
    : text(raw.equipment)
        .split(/[,，、;；/]/)
        .map(item => item.trim())
        .filter(Boolean)
  return {
    id: text(raw.id || raw.roomId),
    code: text(raw.code),
    name: text(raw.name || raw.roomName),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    floorName: text(pickFirst(raw.floorName, raw.floor)),
    capacity: num(pickFirst(raw.capacity, raw.seatTotal)),
    equipment,
    openTime: text(raw.openTime),
    closeTime: text(raw.closeTime),
    allowWeekend: Boolean(raw.allowWeekend),
    status: raw.status && raw.status !== 'ACTIVE' ? raw.status : 'AVAILABLE'
  }
}

export function toMeetingRooms(payload) {
  return listPayload(payload).map(toMeetingRoom)
}

export function toBooking(raw) {
  const status = text(raw.status)
  return {
    id: text(raw.id || raw.bookingId),
    roomId: text(pickFirst(raw.roomId, raw.meetingRoomId)),
    roomCode: text(raw.roomCode),
    roomName: text(raw.roomName),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    floorName: text(pickFirst(raw.floorName, raw.floor)),
    date: text(pickFirst(raw.date, raw.bookingDate)),
    startTime: text(pickFirst(raw.startTime, raw.start, raw.beginTime)),
    endTime: text(pickFirst(raw.endTime, raw.end, raw.finishTime)),
    title: text(raw.title || raw.subject),
    organizer: text(pickFirst(raw.organizer, raw.organizerName, raw.creator)),
    organizerId: text(raw.organizerId),
    department: text(raw.department || raw.departmentName),
    attendees: num(pickFirst(raw.attendees, raw.attendeeCount)) || 1,
    status: BOOKING_STATUS_TO_VIEW[status] || status || 'CONFIRMED',
    remark: text(raw.remark),
    cancelReason: text(raw.cancelReason),
    createdAt: text(raw.createdAt)
  }
}

export function toBookingPage(payload, { date = '' } = {}) {
  const page = pageOf(payload)
  const items = (page.items || page.records || []).map(toBooking)
  return {
    items,
    total: num(page.total) || items.length,
    date: text(pickFirst(page.date, date))
  }
}

/** FacilityAccessRule → 门禁权限视图模型；视图按 ACTIVE / EXPIRING / EXPIRED / SUSPENDED 展示 */
export function toAccessPermission(raw) {
  const validTo = text(raw.validTo)
  const doorGroups = Array.isArray(raw.doorGroups)
    ? raw.doorGroups.join(' / ')
    : text(pickFirst(raw.doorGroups, raw.doors, raw.doorGroup))
  const timeWindow =
    raw.timeStart && raw.timeEnd ? `${text(raw.timeStart)}-${text(raw.timeEnd)}` : ''
  return {
    id: text(raw.id),
    subject: text(pickFirst(raw.subject, raw.subjectName, raw.personName, raw.name, raw.subjectId)),
    subjectType: raw.subjectType || 'EMPLOYEE',
    subjectId: text(raw.subjectId),
    department: text(pickFirst(raw.department, raw.departmentName)),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    floorName: text(raw.floorName),
    zoneName: text(raw.zoneName),
    scope: text(pickFirst(raw.scope, raw.areaScope, raw.zoneName, raw.floorName, raw.buildingName)),
    doorGroups:
      doorGroups ||
      [text(raw.floorName), text(raw.zoneName), timeWindow].filter(Boolean).join(' / '),
    validFrom: text(raw.validFrom),
    validTo,
    timeStart: text(raw.timeStart),
    timeEnd: text(raw.timeEnd),
    credential: text(pickFirst(raw.credential, raw.credentialType)),
    status: accessRuleStatus(raw),
    remark: text(raw.remark),
    updatedAt: text(raw.updatedAt)
  }
}

function accessRuleStatus(raw) {
  const status = text(raw.status)
  if (status === 'DISABLED') {
    return 'SUSPENDED'
  }
  if (status && status !== 'ACTIVE') {
    return status
  }
  const validTo = text(raw.validTo)
  if (!validTo) {
    return 'ACTIVE'
  }
  const today = dateTextOf()
  if (validTo < today) {
    return 'EXPIRED'
  }
  const limit = new Date()
  limit.setDate(limit.getDate() + 30)
  return validTo <= dateTextOf(limit) ? 'EXPIRING' : 'ACTIVE'
}

export function toAccessPermissions(payload) {
  return listPayload(payload).map(toAccessPermission)
}

export function toAccessRecord(raw) {
  const result = text(raw.result)
  return {
    id: text(raw.id),
    at: text(pickFirst(raw.at, raw.occurredAt, raw.time)),
    person: text(pickFirst(raw.person, raw.personName, raw.subjectName, raw.subjectId)),
    subjectType: raw.subjectType || 'EMPLOYEE',
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    door: text(pickFirst(raw.door, raw.doorName, raw.deviceName, raw.deviceId)),
    direction: raw.direction || 'IN',
    result: ACCESS_RESULT_TO_VIEW[result] || result || (raw.passed === false ? 'DENIED' : 'PASS'),
    credential: text(pickFirst(raw.credential, raw.credentialType)),
    reason: text(raw.reason || raw.denyReason)
  }
}

export function toAccessRecords(payload) {
  return listPayload(payload).map(toAccessRecord)
}

export function toVisitor(raw) {
  const scheduled = splitDateTime(pickFirst(raw.scheduledStart, raw.visitDate))
  return {
    id: text(raw.id),
    visitNo: text(raw.visitNo),
    name: text(pickFirst(raw.name, raw.visitorName)),
    company: text(pickFirst(raw.company, raw.visitorCompany)),
    phone: text(pickFirst(raw.phone, raw.visitorPhone)),
    host: text(pickFirst(raw.host, raw.hostName, raw.receptionist)),
    hostId: text(raw.hostId),
    hostDept: text(pickFirst(raw.hostDept, raw.hostDepartment)),
    purpose: text(raw.purpose || raw.visitPurpose),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    roomId: text(raw.roomId),
    visitDate: text(pickFirst(raw.visitDate, scheduled.date)),
    visitTime: text(pickFirst(raw.visitTime, raw.time, scheduled.time, raw.startTime)),
    scheduledStart: text(raw.scheduledStart),
    scheduledEnd: text(raw.scheduledEnd),
    // 契约没有门岗字段，退化为来访楼宇
    gate: text(pickFirst(raw.gate, raw.buildingName, raw.floorName)),
    badgeNo: text(pickFirst(raw.badgeNo, raw.badge)),
    companions: num(raw.companions),
    status: VISITOR_STATUS_TO_VIEW[text(raw.status)] || raw.status || 'PENDING',
    registeredBy: text(raw.registeredBy),
    registeredAt: text(raw.registeredAt),
    approvedBy: text(raw.approvedBy),
    approvedAt: text(raw.approvedAt),
    checkInAt: text(pickFirst(raw.checkInAt, raw.checkedInAt)),
    checkOutAt: text(pickFirst(raw.checkOutAt, raw.checkedOutAt)),
    remark: text(raw.remark)
  }
}

export function toVisitors(payload) {
  return listPayload(payload).map(toVisitor)
}

function meterStatusOf(raw, hasReading) {
  const status = text(raw.status)
  if (status === 'DISABLED') {
    return 'DISABLED'
  }
  if (status === 'NORMAL' || status === 'PENDING') {
    return status
  }
  return hasReading ? 'NORMAL' : 'PENDING'
}

/** FacilityEnergyMeter + 当期抄表记录 → 表计视图模型（上次/本次读数与本期用量来自抄表） */
export function toEnergyMeter(raw, { reading = null } = {}) {
  const hasReading = Boolean(reading)
  return {
    id: text(raw.id),
    meterNo: text(pickFirst(raw.meterNo, raw.code)),
    type: raw.meterType || raw.type || 'ELECTRICITY',
    name: text(raw.name || raw.meterName),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    scope: text(pickFirst(raw.scope, raw.floorName, raw.buildingName)),
    unit: text(raw.unit),
    multiplier: num(raw.multiplier) || 1,
    previousReading: num(pickFirst(reading?.previousReading, raw.previousReading, raw.lastReadingBefore)),
    lastReading: num(pickFirst(reading?.currentReading, raw.lastReading, raw.reading)),
    lastReadAt: text(pickFirst(reading?.readingDate, raw.lastReadAt, raw.readAt)),
    periodUsage: num(pickFirst(reading?.usageAmount, raw.periodUsage, raw.usage)),
    price: num(pickFirst(raw.unitPrice, raw.price)),
    status: meterStatusOf(raw, hasReading)
  }
}

export function toEnergyMeters(payload, { readings = [] } = {}) {
  const latest = (Array.isArray(readings) ? readings : []).reduce((result, item) => {
    const key = text(item?.meterId)
    if (key && (!result[key] || text(item?.readingDate) >= text(result[key]?.readingDate))) {
      result[key] = item
    }
    return result
  }, {})
  return listPayload(payload).map(item => toEnergyMeter(item, { reading: latest[text(item?.id)] || null }))
}

/** FacilityEnergyAllocation → 分摊视图模型（契约按楼层/楼宇分摊，无部门与状态字段） */
export function toEnergyAllocation(raw) {
  const buildingName = text(raw.buildingName)
  const floorName = text(raw.floorName)
  return {
    id: text(raw.id),
    period: text(pickFirst(raw.period, raw.periodNo)),
    department: text(pickFirst(raw.department, raw.departmentName, floorName, buildingName)),
    scope: text(
      pickFirst(raw.scope, [buildingName, floorName].filter(Boolean).join(' · '), buildingName)
    ),
    buildingId: text(raw.buildingId),
    buildingName,
    floorId: text(raw.floorId),
    floorName,
    meterType: text(raw.meterType),
    basis: text(raw.basis),
    usage: num(pickFirst(raw.usage, raw.usageAmount)),
    ratio: num(pickFirst(raw.ratio, raw.shareRatio)),
    amount: num(pickFirst(raw.amount, raw.cost, raw.allocatedAmount)),
    method: text(
      pickFirst(raw.method, raw.allocationMethod, raw.basisLabel, ALLOCATION_BASIS_LABELS[raw.basis])
    ),
    status: raw.status || 'POSTED'
  }
}

export function toEnergyAllocations(payload, { period = '' } = {}) {
  const page = pageOf(payload)
  const items = (page.items || page.records || []).map(toEnergyAllocation)
  return {
    period: text(pickFirst(page.period, period)),
    items,
    totalAmount: num(
      pickFirst(
        page.totalAmount,
        page.amount,
        items.reduce((total, item) => total + item.amount, 0)
      )
    ),
    totalUsage: num(
      pickFirst(page.totalUsage, page.usage, items.reduce((total, item) => total + item.usage, 0))
    )
  }
}

export function toWorkOrder(raw) {
  const priority = WORK_ORDER_PRIORITY_TO_VIEW[text(raw.priority)] || text(raw.priority) || 'MEDIUM'
  const status = WORK_ORDER_STATUS_TO_VIEW[text(raw.status)] || text(raw.status) || 'PENDING'
  const order = {
    id: text(raw.id),
    no: text(pickFirst(raw.no, raw.orderNo, raw.code)),
    type: raw.type || raw.orderType || 'REPAIR',
    title: text(raw.title),
    buildingId: text(raw.buildingId),
    buildingName: text(raw.buildingName),
    floorId: text(raw.floorId),
    roomId: text(raw.roomId),
    // 契约用 locationText 描述位置，缺省回落到楼宇名称
    location: text(pickFirst(raw.location, raw.locationText, raw.buildingName)),
    priority,
    status,
    reporter: text(pickFirst(raw.reporter, raw.reporterName)),
    reporterDept: text(pickFirst(raw.reporterDept, raw.reporterDepartment)),
    assignee: text(pickFirst(raw.assignee, raw.assigneeName, raw.vendor, raw.handler)),
    createdAt: text(pickFirst(raw.createdAt, raw.submittedAt)),
    acceptedAt: text(pickFirst(raw.acceptedAt, raw.startedAt)),
    completedAt: text(pickFirst(raw.completedAt, raw.closedAt)),
    slaHours: num(raw.slaHours) || WORK_ORDER_SLA_HOURS[priority] || 24,
    description: text(raw.description || raw.content),
    result: text(pickFirst(raw.result, raw.resolution)),
    overdue: false
  }
  return {
    ...order,
    overdue: raw.overdue === undefined || raw.overdue === null ? workOrderOverdue(order) : Boolean(raw.overdue)
  }
}

export function toWorkOrders(payload) {
  return listPayload(payload).map(toWorkOrder)
}

/** 抄表回执 → 视图提示所需的表计摘要（FacilityEnergyReading，不含表计名称） */
export function toMeterReading(raw) {
  if (!raw) {
    return null
  }
  return {
    id: text(pickFirst(raw.meterId, raw.id)),
    meterId: text(raw.meterId),
    meterNo: text(raw.meterNo),
    name: text(pickFirst(raw.meterName, raw.name, raw.meterNo)),
    period: text(raw.period),
    previousReading: num(raw.previousReading),
    lastReading: num(pickFirst(raw.currentReading, raw.lastReading)),
    periodUsage: num(pickFirst(raw.usageAmount, raw.periodUsage)),
    unit: text(raw.unit),
    readAt: text(pickFirst(raw.readingDate, raw.createdAt))
  }
}

/** FacilityAssignRequest：occupantId / occupantName 必填，缺工号时以姓名兜底保证必填非空 */
export function toSeatAssignRequest(body = {}) {
  const occupantName = text(pickFirst(body.occupantName, body.assignee, body.userName)).trim()
  return {
    occupantId: text(pickFirst(body.occupantId, body.employeeNo, occupantName)),
    occupantName,
    departmentId: body.departmentId || null,
    departmentName: body.departmentName || body.department || null
  }
}

/** FacilityBookingRequest：meetingRoomId / title / bookingDate / startTime / endTime 必填 */
export function toBookingRequest(body = {}) {
  return {
    meetingRoomId: body.meetingRoomId || body.roomId || null,
    title: text(body.title).trim(),
    bookingDate: body.bookingDate || body.date || null,
    startTime: body.startTime || null,
    endTime: body.endTime || null,
    organizerId: body.organizerId || null,
    organizerName: body.organizerName || body.organizer || null,
    departmentName: body.departmentName || body.department || null,
    attendeeCount: Number(pickFirst(body.attendeeCount, body.attendees)) || 1,
    remark: body.remark || null
  }
}

/** FacilityCancelRequest：取消预约 / 访客 / 工单统一只用 reason */
export function toCancelRequest(body = {}) {
  return { reason: text(pickFirst(body.reason, body.remark)).trim() || null }
}

/** FacilityVisitorRequest：表单的来访日期 + 时间合成 scheduledStart，缺结束时间默认 1 小时 */
export function toVisitorRequest(body = {}) {
  const visitDate = text(pickFirst(body.scheduledStart, body.visitDate))
  const visitTime = text(pickFirst(body.visitTime, body.startTime))
  const composed = visitDate ? `${splitDateTime(visitDate).date}T${visitTime || '09:00'}:00` : ''
  const scheduledStart = text(pickFirst(body.scheduledStart, composed))
  return {
    visitorName: text(pickFirst(body.visitorName, body.name)).trim(),
    visitorPhone: pickFirst(body.visitorPhone, body.phone) || null,
    visitorCompany: pickFirst(body.visitorCompany, body.company) || null,
    hostId: body.hostId || null,
    hostName: pickFirst(body.hostName, body.host) || null,
    hostDepartment: pickFirst(body.hostDepartment, body.hostDept) || null,
    purpose: body.purpose || null,
    buildingId: body.buildingId || null,
    floorId: body.floorId || null,
    roomId: body.roomId || null,
    scheduledStart,
    scheduledEnd: text(pickFirst(body.scheduledEnd, shiftHours(scheduledStart, 1))),
    remark: body.remark || null
  }
}

/** 访客动作 → 契约动作名：审批通过走 register（生成证件号并置 REGISTERED），驳回退化为取消 */
const VISITOR_ACTION_TO_API = {
  approve: 'register',
  reject: 'cancel',
  'check-in': 'check-in',
  'check-out': 'check-out',
  cancel: 'cancel'
}

export function visitorActionPath(action) {
  return VISITOR_ACTION_TO_API[action] || action
}

export function toVisitorActionRequest(action, body = {}) {
  const mapped = visitorActionPath(action)
  if (mapped === 'check-in') {
    return { deviceId: body.deviceId || null }
  }
  if (mapped === 'cancel') {
    return toCancelRequest(body)
  }
  return {}
}

/** FacilityReadingRequest：期间与抄表日期由抄表时间推导 */
export function toMeterReadingRequest(body = {}) {
  const readAt = splitDateTime(pickFirst(body.readAt, body.readingDate))
  const readingDate = readAt.date || dateTextOf()
  return {
    meterId: body.meterId || null,
    period: text(body.period) || readingDate.slice(0, 7),
    readingDate,
    currentReading: num(pickFirst(body.currentReading, body.reading)),
    reader: text(pickFirst(body.reader, body.operator)).trim() || null,
    remark: body.remark || null
  }
}

/** FacilityAllocationRequest：期间必填，分摊依据可选 */
export function toAllocationRequest(body = {}) {
  const period = text(body.period)
  const basis = ['AREA', 'HEADCOUNT'].includes(body.basis) ? body.basis : ''
  return basis ? { period, basis } : { period }
}

/** FacilityWorkOrderRequest：orderType / title / description 必填，描述缺省用标题 */
export function toWorkOrderRequest(body = {}) {
  const title = text(body.title).trim()
  return {
    orderType: body.orderType || body.type || 'REPAIR',
    title,
    description: text(pickFirst(body.description, body.content, body.remark)).trim() || title,
    buildingId: body.buildingId || null,
    floorId: body.floorId || null,
    roomId: body.roomId || null,
    locationText: pickFirst(body.locationText, body.location) || null,
    priority: WORK_ORDER_PRIORITY_TO_API[body.priority] || 'NORMAL',
    reporterId: body.reporterId || null,
    reporterName: pickFirst(body.reporterName, body.reporter) || null,
    vendor: body.vendor || null,
    remark: body.remark || null
  }
}

/** 工单动作请求体：accept / complete / close / cancel 各自的契约字段 */
export function toWorkOrderActionRequest(action, body = {}) {
  switch (action) {
    case 'accept':
      return {
        assigneeId: body.assigneeId || null,
        assigneeName: pickFirst(body.assigneeName, body.assignee, body.handler) || null,
        vendor: body.vendor || null
      }
    case 'start':
      return {}
    case 'complete':
      return {
        // resolution 必填：以备注兜底，避免前端仅传处理说明时被 400 拒绝
        resolution:
          text(pickFirst(body.resolution, body.result, body.remark)).trim() || '物业已处理完成',
        cost: num(body.cost)
      }
    case 'close': {
      const rating = Number(pickFirst(body.rating, 0))
      return rating >= 1 && rating <= 5 ? { rating, remark: body.remark || null } : {}
    }
    case 'cancel':
      return toCancelRequest(body)
    default:
      return { ...body }
  }
}
