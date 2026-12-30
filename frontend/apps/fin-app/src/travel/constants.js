// 商旅与差旅常量：权限点、申请/预订/对账状态、差旅标准与费用类型
// 真实模式接口位于 /api/fin/travel/**，与财务会计共用同一租户与登录态

export const TRAVEL_PERMISSIONS = {
  READ: 'fin:travel:read',
  WRITE: 'fin:travel:write',
  APPROVE: 'fin:travel:approve'
}

export const TRAVEL_PERMISSION_LABELS = {
  [TRAVEL_PERMISSIONS.READ]: '查看商旅与差旅',
  [TRAVEL_PERMISSIONS.WRITE]: '编制出差申请与预订变更',
  [TRAVEL_PERMISSIONS.APPROVE]: '审批出差申请'
}

export const TRAVEL_SECTIONS = [
  { key: 'dashboard', label: '差旅看板' },
  { key: 'requests', label: '出差申请与审批' },
  { key: 'standards', label: '差旅标准对照' },
  { key: 'bookings', label: '预订与变更' },
  { key: 'reconciliation', label: '月度对账与回写' }
]

export const TRAVEL_REQUEST_STATUSES = [
  { value: 'DRAFT', label: '草稿', tone: 'gray' },
  { value: 'SUBMITTED', label: '待审批', tone: 'warn' },
  { value: 'APPROVED', label: '已批准', tone: 'ok' },
  { value: 'REJECTED', label: '已驳回', tone: 'danger' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' },
  { value: 'CLOSED', label: '已关闭', tone: 'gray' }
]

export const TRAVEL_REQUEST_STATUS_MAP = TRAVEL_REQUEST_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TRAVEL_BOOKING_TYPES = [
  { value: 'FLIGHT', label: '机票', tone: 'info', initial: '机' },
  { value: 'HOTEL', label: '酒店', tone: 'ok', initial: '酒' },
  { value: 'CAR', label: '用车', tone: 'warn', initial: '车' }
]

export const TRAVEL_BOOKING_TYPE_MAP = TRAVEL_BOOKING_TYPES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TRAVEL_BOOKING_STATUSES = [
  { value: 'BOOKED', label: '已预订', tone: 'info' },
  { value: 'CHANGED', label: '已改签', tone: 'warn' },
  { value: 'CONFIRMED', label: '已对账', tone: 'ok' },
  { value: 'CANCELLED', label: '已取消', tone: 'gray' },
  { value: 'USED', label: '已出行', tone: 'ok' }
]

export const TRAVEL_BOOKING_STATUS_MAP = TRAVEL_BOOKING_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TRAVEL_RECON_STATUSES = [
  { value: 'PENDING', label: '待确认', tone: 'warn' },
  { value: 'CONFIRMED', label: '已确认', tone: 'info' },
  { value: 'WRITTEN_BACK', label: '已回写报销', tone: 'ok' }
]

export const TRAVEL_RECON_STATUS_MAP = TRAVEL_RECON_STATUSES.reduce((acc, item) => {
  acc[item.value] = item
  return acc
}, {})

export const TRAVEL_CITY_TIERS = [
  { value: 'A', label: 'A 类城市（一线）' },
  { value: 'B', label: 'B 类城市（新一线 / 省会）' },
  { value: 'C', label: 'C 类城市（其他）' }
]

export const TRAVEL_LEVELS = [
  { value: 'P1', label: 'P1 · 董事长 / CEO' },
  { value: 'P2', label: 'P2 · 副总裁' },
  { value: 'P3', label: 'P3 · 总监' },
  { value: 'P4', label: 'P4 · 经理' },
  { value: 'P5', label: 'P5 · 主管 / 资深' },
  { value: 'P6', label: 'P6 · 员工' }
]

export const TRAVEL_FLIGHT_CLASSES = [
  { value: 'ECONOMY', label: '经济舱' },
  { value: 'PREMIUM', label: '超级经济舱' },
  { value: 'BUSINESS', label: '公务舱' },
  { value: 'FIRST', label: '头等舱' }
]

export const TRAVEL_EXPENSE_TYPES = [
  { value: 'TRANSPORT', label: '城市间交通' },
  { value: 'HOTEL', label: '住宿费' },
  { value: 'MEAL', label: '伙食补助' },
  { value: 'LOCAL', label: '市内交通' },
  { value: 'OTHER', label: '其他差旅费用' }
]

export function travelRequestStatusMeta(status) {
  return TRAVEL_REQUEST_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function travelBookingTypeMeta(type) {
  return TRAVEL_BOOKING_TYPE_MAP[type] || { value: type, label: type || '预订', tone: 'gray', initial: '订' }
}

export function travelBookingStatusMeta(status) {
  return TRAVEL_BOOKING_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function travelReconStatusMeta(status) {
  return TRAVEL_RECON_STATUS_MAP[status] || { value: status, label: status || '未知', tone: 'gray' }
}

export function travelLevelLabel(level) {
  return TRAVEL_LEVELS.find(item => item.value === level)?.label || level || '未定级'
}

export function travelFlightClassLabel(value) {
  return TRAVEL_FLIGHT_CLASSES.find(item => item.value === value)?.label || value || '经济舱'
}

export function travelCityTierLabel(value) {
  return TRAVEL_CITY_TIERS.find(item => item.value === value)?.label || value || '未分类'
}
