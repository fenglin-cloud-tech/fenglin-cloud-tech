// 行政服务适配层（FL-OAC-03）
// 真实模式严格对齐 ecosystem/contracts/openapi/oac.yaml 已发布的 /api/oac/admin/** 契约
// （operation 从 1791 行起、schema 从 4512 行起），演示模式沿用 mock transport 的既有路径。
// 视图模型（components/admin/*.vue 使用的字段）保持不变，路径、请求体与出参差异全部收敛在本层：
//   GET  /api/oac/admin/meta/options                          枚举字典（前端暂未消费）
//   GET  /api/oac/admin/vehicles?status&keyword               车辆列表（数组）
//   GET  /api/oac/admin/drivers?status&keyword                司机列表（数组，派车默认司机来源）
//   GET  /api/oac/admin/vehicle-requests?status&keyword&page&size
//   POST /api/oac/admin/vehicle-requests { purpose, origin, destination, passengerCount, startTime, endTime, departmentId }
//   GET  /api/oac/admin/vehicle-requests/{id}
//   POST /api/oac/admin/vehicle-requests/{id}/approve         派车前置审批（适配层自动补齐）
//   POST /api/oac/admin/vehicle-requests/{id}/dispatch { vehicleId, driverId, startMileage }
//   POST /api/oac/admin/vehicle-requests/{id}/return { endMileage, remark }
//   GET  /api/oac/admin/supply-items?status&keyword           用品目录（数组，类别在前端过滤）
//   GET  /api/oac/admin/supply-requests?status&keyword&page&size
//   POST /api/oac/admin/supply-requests { purpose, departmentId, lines[{ itemId, quantity }] }
//   POST /api/oac/admin/supply-requests/{id}/approve          出库前置审批（适配层自动补齐）
//   POST /api/oac/admin/supply-requests/{id}/issue { warehouseId, remark }
//   GET  /api/oac/admin/meal-menus?date&mealType              按日拉取后拼装成周视图
//   GET  /api/oac/admin/meal-orders?date&mealType&page&size
//   POST /api/oac/admin/meal-orders { menuId, quantity, remark }
//   POST /api/oac/admin/meal-orders/{id}/cancel
//   GET  /api/oac/admin/dorm-rooms?status&keyword
//   GET  /api/oac/admin/dorm-assignments?status&page&size
//   POST /api/oac/admin/dorm-assignments { roomId, employeeId, employeeName, departmentId, checkInDate, remark }
//   POST /api/oac/admin/dorm-assignments/{id}/check-out { checkOutDate, remark }
//   GET  /api/oac/admin/expenses?status&category&page&size
//   POST /api/oac/admin/expenses { category, title, amount, occurredOn, description }
//   POST /api/oac/admin/expenses/{id}/approve
//   POST /api/oac/admin/expenses/{id}/reject { reason }
//   GET  /api/oac/admin/service-catalogs?category&status
//   GET  /api/oac/admin/tickets?status&priority&keyword&page&size
//   POST /api/oac/admin/tickets { catalogId, title, description, priority }
//   POST /api/oac/admin/tickets/{id}/accept { assigneeName, remark }
//   POST /api/oac/admin/tickets/{id}/complete { solution }
import { dateOnly, listOf, localIso } from './shared'

const ADMIN = '/api/oac/admin'

// 契约枚举 → 视图枚举（视图枚举见 constants.js，字段名保持不变）
const VEHICLE_RESOURCE_STATUS = {
  AVAILABLE: 'AVAILABLE',
  IN_USE: 'DISPATCHED',
  MAINTENANCE: 'MAINTENANCE',
  DISABLED: 'MAINTENANCE'
}
const VEHICLE_REQUEST_STATUS = {
  PENDING: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED',
  DISPATCHED: 'DISPATCHED',
  RETURNED: 'RETURNED',
  CANCELLED: 'CANCELLED'
}
const MEAL_ORDER_STATUS = {
  ORDERED: 'RESERVED',
  CONSUMED: 'SERVED',
  CANCELLED: 'CANCELLED'
}
const MEAL_ORDER_QUERY_STATUS = {
  RESERVED: 'ORDERED',
  SERVED: 'CONSUMED',
  CANCELLED: 'CANCELLED'
}
const DORM_ROOM_STATUS = {
  ACTIVE: 'AVAILABLE',
  FULL: 'FULL',
  DISABLED: 'MAINTENANCE'
}
const DORM_ROOM_QUERY_STATUS = {
  AVAILABLE: 'ACTIVE',
  FULL: 'FULL',
  MAINTENANCE: 'DISABLED'
}
const TICKET_STATUS = {
  SUBMITTED: 'OPEN',
  ACCEPTED: 'ASSIGNED',
  PROCESSING: 'ASSIGNED',
  COMPLETED: 'RESOLVED',
  CLOSED: 'CLOSED',
  CANCELLED: 'CLOSED'
}
// ASSIGNED 对应 ACCEPTED/PROCESSING 两个契约状态，不做单值查询，改为前端过滤
const TICKET_QUERY_STATUS = {
  OPEN: 'SUBMITTED',
  RESOLVED: 'COMPLETED',
  CLOSED: 'CLOSED'
}
const EXPENSE_CATEGORIES = ['VEHICLE', 'MEAL', 'DORM', 'OFFICE', 'OTHER']

function num(value, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function mapStatus(table, value, fallback = '') {
  return table[value] || fallback
}

function splitDishes(items) {
  return String(items || '')
    .split(/[,，、;；\n/]/)
    .map(item => item.trim())
    .filter(Boolean)
}

function dateRange(from, to) {
  const start = new Date(`${dateOnly(from)}T00:00:00`)
  const end = new Date(`${dateOnly(to)}T00:00:00`)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || end < start) {
    return []
  }
  const days = []
  const cursor = new Date(start.getTime())
  while (cursor <= end && days.length < 31) {
    days.push(dateOnly(cursor.toISOString()))
    cursor.setDate(cursor.getDate() + 1)
  }
  return days
}

function matchesKeyword(item, keyword, fields) {
  const text = String(keyword || '').trim().toLowerCase()
  if (!text) {
    return true
  }
  return fields.some(field => String(item[field] || '').toLowerCase().includes(text))
}

function pageResult(page, mapper) {
  if (Array.isArray(page)) {
    return {
      items: page.map(mapper),
      total: page.length,
      page: 1,
      size: page.length
    }
  }
  return {
    items: listOf(page?.items).map(mapper),
    total: Number(page?.total) || 0,
    page: Number(page?.page) || 1,
    size: Number(page?.size) || 20
  }
}

function listResult(payload, mapper) {
  return listOf(Array.isArray(payload) ? payload : payload?.items).map(mapper)
}

// ---------------------------------------------------------------- 演示模式出参规范化
// mock transport 已按视图模型返回，这里仅做兜底默认值，保持演示模式行为不变
export function mapVehicle(item) {
  return {
    id: item.id,
    name: item.name || item.vehicleName || '',
    plateNo: item.plateNo || item.plate || '',
    type: item.type || item.vehicleType || 'SEDAN',
    seats: Number(item.seats) || 0,
    driverId: item.driverId || '',
    driverName: item.driverName || item.driver || '',
    status: item.status || 'AVAILABLE'
  }
}

export function mapVehicleRequest(item) {
  return {
    id: item.id,
    code: item.code || item.requestNo || `CAR-${item.id}`,
    purpose: item.purpose || '',
    destination: item.destination || '',
    passengerCount: Number(item.passengerCount ?? item.passengers) || 0,
    vehicleType: item.vehicleType || 'SEDAN',
    startAt: localIso(item.startTime || item.startAt),
    endAt: localIso(item.endTime || item.endAt),
    applicant: item.applicantName || item.applicant || '',
    department: item.department || item.departmentName || '',
    status: item.status || 'PENDING',
    vehicleId: item.vehicleId || '',
    vehicleName: item.vehicleName || '',
    plateNo: item.plateNo || '',
    driverId: item.driverId || '',
    driverName: item.driverName || '',
    dispatchNote: item.dispatchNote || '',
    dispatchedAt: localIso(item.dispatchedAt),
    returnedAt: localIso(item.returnedAt),
    mileage: item.mileage === undefined || item.mileage === null ? null : Number(item.mileage),
    returnNote: item.returnNote || '',
    note: item.note || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapSupplyItem(item) {
  return {
    id: item.id,
    code: item.code || item.sku || '',
    name: item.name || '',
    category: item.category || 'STATIONERY',
    unit: item.unit || '件',
    stock: Number(item.stock) || 0,
    safetyStock: Number(item.safetyStock) || 0,
    location: item.location || '',
    monthlyIssued: Number(item.monthlyIssued) || 0
  }
}

export function mapSupplyRequest(item) {
  return {
    id: item.id,
    code: item.code || item.requestNo || `SUP-${item.id}`,
    itemId: item.itemId || '',
    itemName: item.itemName || '',
    unit: item.unit || '件',
    quantity: Number(item.quantity) || 0,
    reason: item.reason || item.purpose || '',
    neededBy: dateOnly(item.neededBy),
    applicant: item.applicantName || item.applicant || '',
    department: item.department || item.departmentName || '',
    status: item.status || 'PENDING',
    issuedQuantity: item.issuedQuantity === undefined ? null : Number(item.issuedQuantity),
    issuedAt: localIso(item.issuedAt),
    note: item.note || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapMealMenu(item) {
  const quota = Number(item.quota) || 0
  const ordered = Number(item.ordered) || 0
  return {
    id: item.id,
    date: dateOnly(item.date),
    mealType: item.mealType || 'LUNCH',
    title: item.title || '',
    dishes: listOf(item.dishes),
    price: Number(item.price) || 0,
    quota,
    ordered,
    remaining: Math.max(0, quota - ordered)
  }
}

export function mapMealOrder(item) {
  return {
    id: item.id,
    code: item.code || `MEAL-${item.id}`,
    date: dateOnly(item.date),
    mealType: item.mealType || 'LUNCH',
    menuId: item.menuId || '',
    menuTitle: item.menuTitle || '',
    applicant: item.applicantName || item.applicant || '',
    department: item.department || item.departmentName || '',
    status: item.status || 'RESERVED',
    note: item.note || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapDormRoom(item) {
  const capacity = Number(item.capacity) || 0
  const occupied = Number(item.occupied ?? item.occupants) || 0
  const status = item.status
    || (occupied >= capacity ? 'FULL' : 'AVAILABLE')
  return {
    id: item.id,
    building: item.building || '',
    floor: Number(item.floor) || 0,
    roomNo: item.roomNo || item.name || '',
    capacity,
    occupied,
    gender: item.gender || 'MIXED',
    monthlyFee: Number(item.monthlyFee) || 0,
    status
  }
}

export function mapDormAssignment(item) {
  return {
    id: item.id,
    employeeId: item.employeeId || '',
    employeeName: item.employeeName || item.employee || '',
    department: item.department || item.departmentName || '',
    roomId: item.roomId || '',
    building: item.building || '',
    roomNo: item.roomNo || '',
    checkInDate: dateOnly(item.checkInDate),
    checkOutDate: dateOnly(item.checkOutDate),
    status: item.status || 'ACTIVE',
    note: item.note || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapExpense(item) {
  return {
    id: item.id,
    code: item.code || item.expenseNo || `EXP-${item.id}`,
    category: item.category || 'OFFICE',
    amount: Number(item.amount) || 0,
    reason: item.reason || '',
    occurredAt: dateOnly(item.occurredAt),
    applicant: item.applicantName || item.applicant || '',
    department: item.department || item.departmentName || '',
    status: item.status || 'PENDING',
    approver: item.approverName || item.approver || '',
    approvedAt: localIso(item.approvedAt),
    comment: item.comment || '',
    note: item.note || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapCatalog(item) {
  return {
    id: item.id,
    code: item.code || '',
    name: item.name || '',
    category: item.category || '',
    description: item.description || '',
    sla: item.sla || '',
    owner: item.owner || '',
    icon: item.icon || String(item.name || '服').charAt(0)
  }
}

export function mapTicket(item) {
  return {
    id: item.id,
    code: item.code || item.ticketNo || `TKT-${item.id}`,
    catalogId: item.catalogId || '',
    catalogName: item.catalogName || '',
    title: item.title || '',
    description: item.description || '',
    priority: item.priority || 'MEDIUM',
    status: item.status || 'OPEN',
    requester: item.requesterName || item.requester || '',
    department: item.department || item.departmentName || '',
    assignee: item.assignee || item.assigneeName || '',
    solution: item.solution || '',
    createdAt: localIso(item.createdAt),
    resolvedAt: localIso(item.resolvedAt)
  }
}

// ---------------------------------------------------------------- 契约出参 → 视图模型
export function mapAdminVehicle(item, driver = null) {
  return {
    id: item.id,
    // 契约无车辆名称字段，以型号兜底
    name: item.model || item.plateNo || '',
    plateNo: item.plateNo || '',
    // 契约 AdminVehicle 无车型字段，视图固定按轿车展示
    type: 'SEDAN',
    seats: num(item.seats),
    // 契约无车辆上下文的司机关联，按司机列表顺序配对供派车默认选择
    driverId: driver?.id || '',
    driverName: driver?.name || '',
    status: mapStatus(VEHICLE_RESOURCE_STATUS, item.status, 'AVAILABLE')
  }
}

export function mapAdminVehicleRequest(item) {
  const plateNo = item.vehiclePlate || ''
  return {
    id: item.id,
    code: item.requestNo || `CAR-${item.id}`,
    purpose: item.purpose || '',
    destination: item.destination || '',
    passengerCount: num(item.passengerCount),
    // 契约无车型字段，视图固定按轿车展示
    vehicleType: 'SEDAN',
    startAt: localIso(item.startTime),
    endAt: localIso(item.endTime),
    applicant: item.applicantName || '',
    department: item.departmentId || '',
    status: mapStatus(VEHICLE_REQUEST_STATUS, item.status, 'PENDING'),
    vehicleId: item.vehicleId || '',
    vehicleName: plateNo,
    plateNo,
    driverId: item.driverId || '',
    driverName: item.driverName || '',
    dispatchNote: '',
    dispatchedAt: localIso(item.dispatchedAt),
    returnedAt: localIso(item.returnedAt),
    mileage: item.endMileage === undefined || item.endMileage === null
      ? null : Number(item.endMileage),
    returnNote: '',
    note: '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapAdminSupplyItem(item) {
  return {
    id: item.id,
    code: item.code || '',
    name: item.name || '',
    category: item.category || 'OTHER',
    unit: item.unit || '件',
    // 契约无实时库存与库位，视图降级为 0/空
    stock: 0,
    safetyStock: num(item.safetyStock),
    location: '',
    monthlyIssued: 0
  }
}

export function mapAdminSupplyRequest(item) {
  const lines = listOf(item.lines)
  const first = lines[0] || {}
  const lineQuantity = lines.reduce((sum, line) => sum + num(line.quantity), 0)
  const lineIssued = lines.reduce((sum, line) => sum + num(line.issuedQuantity), 0)
  const issued = item.issue?.totalQuantity ?? (lineIssued || null)
  return {
    id: item.id,
    code: item.requestNo || `SUP-${item.id}`,
    itemId: first.itemId || '',
    itemName: lines.map(line => line.itemName).filter(Boolean).join('、'),
    unit: first.unit || '件',
    quantity: item.totalQuantity === undefined || item.totalQuantity === null
      ? lineQuantity : num(item.totalQuantity),
    reason: item.purpose || '',
    // 契约无需求日期字段
    neededBy: '',
    applicant: item.requesterName || '',
    department: item.departmentId || '',
    status: item.status || 'PENDING',
    issuedQuantity: issued === null ? null : num(issued),
    issuedAt: localIso(item.issuedAt),
    note: '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapAdminMealMenu(item) {
  const dishes = splitDishes(item.items)
  return {
    id: item.id,
    date: dateOnly(item.menuDate),
    mealType: item.mealType || 'LUNCH',
    title: dishes.length > 1 ? `${dishes[0]} 等 ${dishes.length} 道` : (dishes[0] || ''),
    dishes,
    price: num(item.price),
    // 契约菜单无配额与已订份数，remaining 置 null 由视图按“不限量”降级
    quota: null,
    ordered: null,
    remaining: null
  }
}

export function mapAdminMealOrder(item) {
  return {
    id: item.id,
    code: item.orderNo || `MEAL-${item.id}`,
    date: dateOnly(item.menuDate),
    mealType: item.mealType || 'LUNCH',
    menuId: item.menuId || '',
    // 契约订餐单不含菜单标题，列表按餐次展示
    menuTitle: '',
    applicant: item.userName || '',
    department: item.departmentId || '',
    status: mapStatus(MEAL_ORDER_STATUS, item.status, 'RESERVED'),
    note: item.remark || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapAdminDormRoom(item) {
  return {
    id: item.id,
    building: item.building || '',
    // 契约宿舍房间无楼层字段
    floor: 0,
    roomNo: item.roomNo || '',
    capacity: num(item.capacity),
    occupied: num(item.occupied),
    gender: item.gender || 'MIXED',
    // 契约无月租字段
    monthlyFee: 0,
    status: mapStatus(DORM_ROOM_STATUS, item.status, 'AVAILABLE')
  }
}

export function mapAdminDormAssignment(item) {
  return {
    id: item.id,
    employeeId: item.employeeId || '',
    employeeName: item.employeeName || '',
    department: item.departmentId || '',
    roomId: item.roomId || '',
    building: item.building || '',
    roomNo: item.roomNo || '',
    checkInDate: dateOnly(item.checkInDate),
    checkOutDate: dateOnly(item.checkOutDate),
    status: item.status || 'ACTIVE',
    note: item.remark || '',
    createdAt: localIso(item.createdAt)
  }
}

// 契约费用状态 DRAFT/PENDING/SUBMITTED 在视图里都归入「待审批」
const EXPENSE_VIEW_STATUS = {
  DRAFT: 'PENDING',
  PENDING: 'PENDING',
  SUBMITTED: 'PENDING',
  APPROVED: 'APPROVED',
  REJECTED: 'REJECTED'
}

export function mapAdminExpense(item) {
  return {
    id: item.id,
    code: item.expenseNo || `EXP-${item.id}`,
    category: item.category || 'OTHER',
    amount: num(item.amount),
    reason: item.title || item.description || '',
    occurredAt: dateOnly(item.occurredOn),
    applicant: item.applicantName || '',
    department: item.departmentId || '',
    status: EXPENSE_VIEW_STATUS[item.status] || 'PENDING',
    approver: item.approverName || '',
    approvedAt: localIso(item.approvedAt),
    comment: item.rejectReason || '',
    note: item.description || '',
    createdAt: localIso(item.createdAt)
  }
}

export function mapAdminCatalog(item) {
  return {
    id: item.id,
    code: item.code || '',
    name: item.name || '',
    category: item.categoryLabel || item.category || '',
    description: item.description || '',
    sla: item.slaHours ? `${item.slaHours} 小时` : '',
    // 契约服务目录无负责人字段
    owner: '',
    icon: String(item.name || '服').charAt(0)
  }
}

export function mapAdminTicket(item) {
  return {
    id: item.id,
    code: item.ticketNo || `TKT-${item.id}`,
    catalogId: item.catalogId || '',
    catalogName: item.catalogName || '',
    title: item.title || '',
    description: item.description || '',
    priority: item.priority || 'MEDIUM',
    status: mapStatus(TICKET_STATUS, item.status, 'OPEN'),
    requester: item.requesterName || '',
    department: item.departmentId || '',
    assignee: item.assigneeName || '',
    solution: item.solution || '',
    createdAt: localIso(item.submittedAt || item.createdAt),
    resolvedAt: localIso(item.completedAt)
  }
}

// ---------------------------------------------------------------- 演示模式接口
// mock transport 仍按原 REST 约定返回视图模型，此处只做兜底规范化
function createMockAdminApi({ request, withQuery }) {
  return {
    adminVehicles: async () =>
      listResult(await request('/api/oac/vehicles'), mapVehicle),

    adminVehicleRequests: async (params = {}) => pageResult(
      await request(withQuery('/api/oac/vehicle-requests', {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      })),
      mapVehicleRequest
    ),
    adminCreateVehicleRequest: async body => mapVehicleRequest(
      await request('/api/oac/vehicle-requests', { method: 'POST', body })
    ),
    adminDispatchVehicle: async ({ id, vehicleId, driverId, note }) => mapVehicleRequest(
      await request(`/api/oac/vehicle-requests/${id}/dispatch`, {
        method: 'POST',
        body: { vehicleId, driverId, note }
      })
    ),
    adminReturnVehicle: async ({ id, mileage, returnAt, note }) => mapVehicleRequest(
      await request(`/api/oac/vehicle-requests/${id}/return`, {
        method: 'POST',
        body: { mileage, returnAt, note }
      })
    ),

    adminSupplyItems: async (params = {}) => listResult(
      await request(withQuery('/api/oac/supply-items', {
        category: params.category === 'ALL' ? undefined : params.category,
        keyword: params.keyword
      })),
      mapSupplyItem
    ),
    adminRestockSupplyItem: async ({ id, quantity, note }) => mapSupplyItem(
      await request(`/api/oac/supply-items/${id}/restock`, {
        method: 'POST',
        body: { quantity, note }
      })
    ),
    adminSupplyRequests: async (params = {}) => pageResult(
      await request(withQuery('/api/oac/supply-requests', {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      })),
      mapSupplyRequest
    ),
    adminCreateSupplyRequest: async body => mapSupplyRequest(
      await request('/api/oac/supply-requests', { method: 'POST', body })
    ),
    adminIssueSupplyRequest: async ({ id, issuedQuantity, note }) => mapSupplyRequest(
      await request(`/api/oac/supply-requests/${id}/issue`, {
        method: 'POST',
        body: { issuedQuantity, note }
      })
    ),

    adminMealMenus: async (params = {}) => listResult(
      await request(withQuery('/api/oac/meal-menus', {
        from: params.from,
        to: params.to
      })),
      mapMealMenu
    ),
    adminMealOrders: async (params = {}) => pageResult(
      await request(withQuery('/api/oac/meal-orders', {
        date: params.date,
        status: params.status === 'ALL' ? undefined : params.status,
        page: params.page,
        size: params.size || 100
      })),
      mapMealOrder
    ),
    adminCreateMealOrder: async body => mapMealOrder(
      await request('/api/oac/meal-orders', { method: 'POST', body })
    ),
    adminCancelMealOrder: async id => mapMealOrder(
      await request(`/api/oac/meal-orders/${id}/cancel`, { method: 'POST' })
    ),

    adminDormRooms: async (params = {}) => listResult(
      await request(withQuery('/api/oac/dorm-rooms', {
        status: params.status === 'ALL' ? undefined : params.status
      })),
      mapDormRoom
    ),
    adminDormAssignments: async (params = {}) => pageResult(
      await request(withQuery('/api/oac/dorm-assignments', {
        status: params.status === 'ALL' ? undefined : params.status,
        page: params.page,
        size: params.size || 100
      })),
      mapDormAssignment
    ),
    adminCreateDormAssignment: async body => mapDormAssignment(
      await request('/api/oac/dorm-assignments', { method: 'POST', body })
    ),
    adminCheckoutDormAssignment: async ({ id, checkOutDate, note }) => mapDormAssignment(
      await request(`/api/oac/dorm-assignments/${id}/checkout`, {
        method: 'POST',
        body: { checkOutDate, note }
      })
    ),

    adminExpenses: async (params = {}) => pageResult(
      await request(withQuery('/api/oac/admin-expenses', {
        status: params.status === 'ALL' ? undefined : params.status,
        category: params.category === 'ALL' ? undefined : params.category,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      })),
      mapExpense
    ),
    adminCreateExpense: async body => mapExpense(
      await request('/api/oac/admin-expenses', { method: 'POST', body })
    ),
    adminReviewExpense: async ({ id, approved, comment }) => mapExpense(
      await request(`/api/oac/admin-expenses/${id}/approve`, {
        method: 'POST',
        body: { approved, comment }
      })
    ),

    adminServiceCatalog: async () =>
      listResult(await request('/api/oac/service-catalog'), mapCatalog),
    adminServiceTickets: async (params = {}) => pageResult(
      await request(withQuery('/api/oac/service-tickets', {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      })),
      mapTicket
    ),
    adminCreateServiceTicket: async body => mapTicket(
      await request('/api/oac/service-tickets', { method: 'POST', body })
    ),
    adminAssignServiceTicket: async ({ id, assignee, note }) => mapTicket(
      await request(`/api/oac/service-tickets/${id}/assign`, {
        method: 'POST',
        body: { assignee, note }
      })
    ),
    adminResolveServiceTicket: async ({ id, solution }) => mapTicket(
      await request(`/api/oac/service-tickets/${id}/resolve`, {
        method: 'POST',
        body: { solution }
      })
    )
  }
}

// ---------------------------------------------------------------- 真实模式接口
async function ticketOf(request, id) {
  const detail = await request(`${ADMIN}/tickets/${id}`)
  return detail?.ticket || detail
}

function createLiveAdminApi({ request, withQuery }) {
  return {
    adminVehicles: async (params = {}) => {
      const [vehicles, drivers] = await Promise.all([
        request(withQuery(`${ADMIN}/vehicles`, {
          status: params.status === 'ALL' ? undefined : params.status,
          keyword: params.keyword
        })),
        // 契约车辆无司机关联，单独取司机列表用于派车默认选择
        request(`${ADMIN}/drivers`).catch(() => [])
      ])
      const driverList = listOf(drivers)
      const availableDrivers = driverList.filter(driver => driver.status === 'AVAILABLE')
      const pool = availableDrivers.length ? availableDrivers : driverList
      return listOf(vehicles).map((item, index) => mapAdminVehicle(
        item,
        pool.length ? pool[index % pool.length] : null
      ))
    },

    adminVehicleRequests: async (params = {}) => pageResult(
      await request(withQuery(`${ADMIN}/vehicle-requests`, {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      })),
      mapAdminVehicleRequest
    ),
    adminCreateVehicleRequest: async body => mapAdminVehicleRequest(
      await request(`${ADMIN}/vehicle-requests`, {
        method: 'POST',
        body: {
          purpose: body.purpose,
          origin: body.origin,
          destination: body.destination,
          passengerCount: num(body.passengerCount, 1),
          startTime: body.startTime,
          endTime: body.endTime,
          departmentId: body.departmentId
        }
      })
    ),
    // 契约派车要求申请已批准（APPROVED），界面只有派车按钮，待审批时由适配层补齐审批
    adminDispatchVehicle: async ({ id, vehicleId, driverId, startMileage }) => {
      const current = await request(`${ADMIN}/vehicle-requests/${id}`)
      if (current?.status === 'PENDING') {
        await request(`${ADMIN}/vehicle-requests/${id}/approve`, { method: 'POST' })
      }
      const body = { vehicleId, driverId }
      if (startMileage !== undefined && startMileage !== null && startMileage !== '') {
        body.startMileage = Number(startMileage)
      }
      return mapAdminVehicleRequest(
        await request(`${ADMIN}/vehicle-requests/${id}/dispatch`, { method: 'POST', body })
      )
    },
    // 契约归还体为 { endMileage, remark }，视图 mileage/note 在此换算
    adminReturnVehicle: async ({ id, mileage, note }) => mapAdminVehicleRequest(
      await request(`${ADMIN}/vehicle-requests/${id}/return`, {
        method: 'POST',
        body: { endMileage: Number(mileage), remark: note }
      })
    ),

    adminSupplyItems: async (params = {}) => {
      const list = listOf(await request(withQuery(`${ADMIN}/supply-items`, {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword
      })))
      // 契约用品目录仅支持 status/keyword，类别在前端过滤
      const category = params.category && params.category !== 'ALL'
        ? String(params.category).toUpperCase() : ''
      return list
        .filter(item => !category || String(item.category || '').toUpperCase() === category)
        .map(mapAdminSupplyItem)
    },
    // 契约无库存补货接口（/supply-items 仅 GET/POST 新增），显式降级并提示
    adminRestockSupplyItem: async () => {
      throw new Error('契约未提供办公用品补货接口，库存补货请在 SCM 侧办理')
    },
    adminSupplyRequests: async (params = {}) => pageResult(
      await request(withQuery(`${ADMIN}/supply-requests`, {
        status: params.status === 'ALL' ? undefined : params.status,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      })),
      mapAdminSupplyRequest
    ),
    // 视图单行领用 → 契约 lines 明细
    adminCreateSupplyRequest: async body => mapAdminSupplyRequest(
      await request(`${ADMIN}/supply-requests`, {
        method: 'POST',
        body: {
          departmentId: body.departmentId,
          purpose: body.reason,
          lines: [{
            itemId: body.itemId,
            quantity: num(body.quantity, 1)
          }]
        }
      })
    ),
    // 契约出库要求已批准（APPROVED）且整单出库，issuedQuantity 由后端按 line 计算
    adminIssueSupplyRequest: async ({ id, note }) => {
      const current = await request(`${ADMIN}/supply-requests/${id}`)
      if (current?.status === 'PENDING') {
        await request(`${ADMIN}/supply-requests/${id}/approve`, { method: 'POST' })
      }
      const body = {}
      if (current?.warehouseId) {
        body.warehouseId = current.warehouseId
      }
      if (note) {
        body.remark = note
      }
      return mapAdminSupplyRequest(
        await request(`${ADMIN}/supply-requests/${id}/issue`, { method: 'POST', body })
      )
    },

    // 契约菜单按 date 查询，周视图按日期区间逐日拉取后合并
    adminMealMenus: async (params = {}) => {
      const days = params.from && params.to ? dateRange(params.from, params.to) : []
      if (!days.length) {
        return listResult(await request(withQuery(`${ADMIN}/meal-menus`, {
          date: params.date,
          mealType: params.mealType
        })), mapAdminMealMenu)
      }
      const pages = await Promise.all(days.map(day =>
        request(withQuery(`${ADMIN}/meal-menus`, { date: day }))))
      return pages.flatMap(page => listOf(page)).map(mapAdminMealMenu)
    },
    // 契约订餐分页无 status 参数，视图状态在映射后前端过滤
    adminMealOrders: async (params = {}) => {
      const page = await request(withQuery(`${ADMIN}/meal-orders`, {
        date: params.date,
        mealType: params.mealType,
        page: params.page,
        size: params.size || 100
      }))
      let items = listOf(page?.items).map(mapAdminMealOrder)
      const status = params.status
      const clientFiltered = Boolean(status && status !== 'ALL' && MEAL_ORDER_QUERY_STATUS[status])
      if (clientFiltered) {
        items = items.filter(item => item.status === status)
      }
      return {
        items,
        total: clientFiltered ? items.length : (Number(page?.total) || items.length),
        page: Number(page?.page) || 1,
        size: Number(page?.size) || 100
      }
    },
    adminCreateMealOrder: async body => mapAdminMealOrder(
      await request(`${ADMIN}/meal-orders`, {
        method: 'POST',
        body: {
          menuId: body.menuId,
          quantity: num(body.quantity, 1),
          remark: body.note
        }
      })
    ),
    adminCancelMealOrder: async id => mapAdminMealOrder(
      await request(`${ADMIN}/meal-orders/${id}/cancel`, { method: 'POST' })
    ),

    adminDormRooms: async (params = {}) => listResult(
      await request(withQuery(`${ADMIN}/dorm-rooms`, {
        status: DORM_ROOM_QUERY_STATUS[params.status] || undefined,
        keyword: params.keyword
      })),
      mapAdminDormRoom
    ),
    adminDormAssignments: async (params = {}) => pageResult(
      await request(withQuery(`${ADMIN}/dorm-assignments`, {
        status: params.status === 'ALL' ? undefined : params.status,
        employeeId: params.employeeId,
        roomId: params.roomId,
        page: params.page,
        size: params.size || 100
      })),
      mapAdminDormAssignment
    ),
    adminCreateDormAssignment: async body => mapAdminDormAssignment(
      await request(`${ADMIN}/dorm-assignments`, {
        method: 'POST',
        body: {
          roomId: body.roomId,
          employeeId: body.employeeId,
          employeeName: body.employeeName,
          departmentId: body.department,
          checkInDate: body.checkInDate,
          remark: body.note
        }
      })
    ),
    adminCheckoutDormAssignment: async ({ id, checkOutDate, note }) => mapAdminDormAssignment(
      await request(`${ADMIN}/dorm-assignments/${id}/check-out`, {
        method: 'POST',
        body: { checkOutDate, remark: note }
      })
    ),

    adminExpenses: async (params = {}) => {
      const category = params.category && params.category !== 'ALL'
        ? String(params.category).toUpperCase() : ''
      const queryCategory = EXPENSE_CATEGORIES.includes(category) ? category : undefined
      const page = await request(withQuery(`${ADMIN}/expenses`, {
        status: params.status === 'ALL' ? undefined : params.status,
        category: queryCategory,
        page: params.page,
        size: params.size || 100
      }))
      let items = listOf(page?.items).map(mapAdminExpense)
      let clientFiltered = false
      // 契约无 keyword 参数，按单号/事由/申请人前端过滤
      if (params.keyword) {
        const source = listOf(page?.items)
        const matched = new Set(source
          .filter(item => matchesKeyword(item, params.keyword,
            ['expenseNo', 'title', 'description', 'applicantName']))
          .map(item => item.id))
        items = items.filter(item => matched.has(item.id))
        clientFiltered = true
      }
      // 视图类别（差旅/招待/福利）契约无对应枚举，过滤后为空即为无数据
      if (category && !queryCategory) {
        items = items.filter(item => item.category === category)
        clientFiltered = true
      }
      return {
        items,
        total: clientFiltered ? items.length : (Number(page?.total) || items.length),
        page: Number(page?.page) || 1,
        size: Number(page?.size) || 100,
        statusCounts: page?.statusCounts
      }
    },
    adminCreateExpense: async body => {
      const category = String(body.category || '').toUpperCase()
      return mapAdminExpense(
        await request(`${ADMIN}/expenses`, {
          method: 'POST',
          body: {
            // 契约类别枚举为 VEHICLE/MEAL/DORM/OFFICE/OTHER，视图其他类别归入 OTHER
            category: EXPENSE_CATEGORIES.includes(category) ? category : 'OTHER',
            title: body.reason,
            amount: Number(body.amount),
            occurredOn: body.occurredAt,
            departmentId: body.departmentId,
            description: body.note
          }
        })
      )
    },
    // 视图 approved 布尔 → 契约 submit/approve/reject 三个接口
    adminReviewExpense: async ({ id, approved, comment }) => {
      // 新建费用为 DRAFT，契约要求先提交为 PENDING 才能审批
      const detail = await request(`${ADMIN}/expenses/${id}`).catch(() => null)
      if (detail && detail.status === 'DRAFT') {
        await request(`${ADMIN}/expenses/${id}/submit`, { method: 'POST' })
      }
      return mapAdminExpense(
        approved
          ? await request(`${ADMIN}/expenses/${id}/approve`, { method: 'POST' })
          : await request(`${ADMIN}/expenses/${id}/reject`, {
            method: 'POST',
            body: { reason: comment || '未通过审批' }
          })
      )
    },

    adminServiceCatalog: async (params = {}) => listResult(
      await request(withQuery(`${ADMIN}/service-catalogs`, {
        category: params.category === 'ALL' ? undefined : params.category,
        status: params.status === 'ALL' ? undefined : params.status
      })),
      mapAdminCatalog
    ),
    adminServiceTickets: async (params = {}) => {
      const status = params.status
      const queryStatus = status && status !== 'ALL' ? TICKET_QUERY_STATUS[status] : undefined
      const page = await request(withQuery(`${ADMIN}/tickets`, {
        status: queryStatus,
        priority: params.priority === 'ALL' ? undefined : params.priority,
        keyword: params.keyword,
        page: params.page,
        size: params.size || 100
      }))
      let items = listOf(page?.items).map(mapAdminTicket)
      // ASSIGNED 对应契约 ACCEPTED/PROCESSING，多值状态前端过滤
      const clientFiltered = Boolean(status && status !== 'ALL' && !queryStatus)
      if (clientFiltered) {
        items = items.filter(item => item.status === status)
      }
      return {
        items,
        total: clientFiltered ? items.length : (Number(page?.total) || items.length),
        page: Number(page?.page) || 1,
        size: Number(page?.size) || 100,
        statusCounts: page?.statusCounts
      }
    },
    adminCreateServiceTicket: async body => mapAdminTicket(
      await request(`${ADMIN}/tickets`, {
        method: 'POST',
        body: {
          catalogId: body.catalogId,
          title: body.title,
          description: body.description,
          priority: body.priority,
          departmentId: body.departmentId
        }
      })
    ),
    // 视图“指派” → 契约受理接口 accept（仅已提交工单可受理）
    adminAssignServiceTicket: async ({ id, assignee, note }) => {
      const ticket = await ticketOf(request, id)
      if (ticket?.status !== 'SUBMITTED') {
        throw new Error('工单已受理，契约仅提供 /tickets/{id}/accept 受理接口，暂不支持改派')
      }
      return mapAdminTicket(
        await request(`${ADMIN}/tickets/${id}/accept`, {
          method: 'POST',
          body: { assigneeName: assignee, remark: note }
        })
      )
    },
    // 视图“办结” → 契约 complete；未受理工单先受理再办结
    adminResolveServiceTicket: async ({ id, solution }) => {
      const ticket = await ticketOf(request, id)
      if (ticket?.status === 'SUBMITTED') {
        await request(`${ADMIN}/tickets/${id}/accept`, { method: 'POST', body: {} })
      }
      return mapAdminTicket(
        await request(`${ADMIN}/tickets/${id}/complete`, {
          method: 'POST',
          body: { solution }
        })
      )
    }
  }
}

export function createAdminApi({ request, withQuery, mock = false }) {
  return mock ? createMockAdminApi({ request, withQuery }) : createLiveAdminApi({ request, withQuery })
}
