// 教育 API 客户端：真实模式直连契约路径；演示模式走本地 mock 传输层。
// - VITE_EDU_MOCK=0/1
// - URL ?eduMock=0/1（兼容 ?mock=0/1）
// - 界面右上角开关写入 localStorage fl.edu.mock
// 未显式指定时：工作台嵌入且已有令牌走真实接口，独立预览无令牌走演示数据。
import { mockTransport } from './mock/transport'
import {
  toApplication,
  toApplicationPage,
  toArrearsPage,
  toBill,
  toBillPage,
  toClass,
  toClassPage,
  toCourse,
  toCoursePage,
  toEnrollmentPage,
  toExam,
  toExamPage,
  toFeeItem,
  toFeeItemPage,
  toFunnel,
  toMeta,
  toOffer,
  toOfferPage,
  toPayment,
  toPaymentPage,
  toPlan,
  toPlanPage,
  toQuote,
  toReduction,
  toReductionPage,
  toRefund,
  toRefundPage,
  toSchedule,
  toSchedulePage,
  toStatistics,
  toStudent,
  toStudentPage,
  toTeachingPlan,
  toTeachingPlanPage,
  toList
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.edu.mock'
const APP_ID = 'fl-edu'

export class ApiError extends Error {
  constructor(message, { status = 0, code = '', requestId = '', data = null } = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.requestId = requestId
    this.data = data
  }
}

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_EDU_MOCK
  if (env === '0' || env === 'false') {
    return false
  }
  if (env === '1' || env === 'true') {
    return true
  }
  if (typeof window === 'undefined') {
    return true
  }
  try {
    const search = new URLSearchParams(window.location.search)
    const flag = search.get('eduMock') ?? search.get('mock')
    if (flag === '0' || flag === 'false') {
      return false
    }
    if (flag === '1' || flag === 'true') {
      return true
    }
    const stored = window.localStorage.getItem(MOCK_STORAGE_KEY)
    if (stored === '0') {
      return false
    }
    if (stored === '1') {
      return true
    }
  } catch {
    return true
  }
  return !hasToken
}

export function persistMockEnabled(enabled) {
  try {
    window.localStorage.setItem(MOCK_STORAGE_KEY, enabled ? '1' : '0')
  } catch {
    // 隐私模式忽略
  }
}

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '' || value === 'ALL') {
      return
    }
    search.append(key, value)
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function requestId() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID()
  }
  return `req-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function idempotencyKey(method, path) {
  return `${APP_ID}:${method}:${path}:${Date.now()}`
}

function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    if (payload.code && payload.code !== 'OK') {
      throw new ApiError(payload.message || '接口返回业务错误', {
        code: payload.code,
        requestId: payload.requestId || ''
      })
    }
    return payload.data
  }
  return payload
}

export function createApi({ token = '', apiBase = BASE, tenantId = '', mock = false, transport } = {}) {
  const mockLayer = mock ? transport || mockTransport : null

  async function request(path, { method = 'GET', body } = {}) {
    const verb = String(method).toUpperCase()
    if (mockLayer) {
      try {
        return await mockLayer.handle(path, { method: verb, body })
      } catch (error) {
        if (error instanceof ApiError) {
          throw error
        }
        throw new ApiError(error.message || '演示数据层处理失败', {
          status: error.status || 500,
          code: error.code || 'FL100500',
          data: error.data || null
        })
      }
    }
    const headers = {
      'Content-Type': 'application/json',
      'X-FL-App-Id': APP_ID,
      'X-FL-Request-Id': requestId()
    }
    if (token) {
      headers.Authorization = `Bearer ${token}`
    }
    if (tenantId) {
      headers['X-FL-Tenant'] = tenantId
    }
    if (verb !== 'GET') {
      headers['Idempotency-Key'] = idempotencyKey(verb, path)
    }
    let response
    try {
      response = await fetch(`${apiBase}${withApiVersion(path)}`, {
        method: verb,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body)
      })
    } catch (cause) {
      throw new ApiError('无法连接教育服务，请确认网关与 /api/edu 已就绪', {
        status: 0,
        code: 'FL100503'
      })
    }
    const text = await response.text()
    let payload = null
    try {
      payload = text ? JSON.parse(text) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      throw new ApiError(payload?.message || `请求失败（HTTP ${response.status}）`, {
        status: response.status,
        code: payload?.code || '',
        requestId: payload?.requestId || response.headers.get('X-FL-Request-Id') || '',
        data: payload?.data || null
      })
    }
    if (payload === null && text) {
      throw new ApiError('教育接口返回非 JSON 数据，请确认网关与 /api/edu 服务已就绪', {
        status: response.status,
        code: 'FL100500'
      })
    }
    return unwrap(payload)
  }

  const api = {
    mock: Boolean(mockLayer),

    /** 主数据字典：演示数据层与真实 /api/edu/meta/options 使用同一聚合结构 */
    metaOptions: async () => toMeta(await request('/api/edu/meta/options')),

    /* ------------------------------ 招生录取 ------------------------------ */
    admissionPlans: async (params = {}) =>
      toPlanPage(await request(withQuery('/api/edu/admissions/plans', params))),
    admissionPlan: async id => toPlan(await request(`/api/edu/admissions/plans/${id}`)),
    createAdmissionPlan: async body =>
      toPlan(await request('/api/edu/admissions/plans', { method: 'POST', body })),
    updateAdmissionPlan: async (id, body) =>
      toPlan(await request(`/api/edu/admissions/plans/${id}`, { method: 'PATCH', body })),
    publishAdmissionPlan: async id =>
      toPlan(await request(`/api/edu/admissions/plans/${id}/publish`, { method: 'POST' })),
    closeAdmissionPlan: async id =>
      toPlan(await request(`/api/edu/admissions/plans/${id}/close`, { method: 'POST' })),

    applications: async (params = {}) =>
      toApplicationPage(await request(withQuery('/api/edu/admissions/applications', params))),
    application: async id =>
      toApplication(await request(`/api/edu/admissions/applications/${id}`)),
    createApplication: async body =>
      toApplication(await request('/api/edu/admissions/applications', { method: 'POST', body })),
    reviewApplication: async (id, body) =>
      request(`/api/edu/admissions/applications/${id}/review`, { method: 'POST', body }),
    recordApplicationExamResult: async (id, body) =>
      toApplication(await request(`/api/edu/admissions/applications/${id}/exam-result`, { method: 'POST', body })),
    cancelApplication: async (id, reason) =>
      toApplication(await request(`/api/edu/admissions/applications/${id}/cancel`, {
        method: 'POST', body: { reason }
      })),

    createAdmissionExam: async body =>
      request('/api/edu/admissions/exams', { method: 'POST', body }),
    publishAdmissionExam: async id =>
      request(`/api/edu/admissions/exams/${id}/publish`, { method: 'POST' }),

    offers: async (params = {}) =>
      toOfferPage(await request(withQuery('/api/edu/admissions/offers', params))),
    createOffers: async body =>
      request('/api/edu/admissions/offers', { method: 'POST', body }),
    confirmOffer: async (id, body = {}) =>
      toOffer(await request(`/api/edu/admissions/offers/${id}/confirm`, { method: 'POST', body })),
    declineOffer: async (id, reason) =>
      toOffer(await request(`/api/edu/admissions/offers/${id}/decline`, {
        method: 'POST', body: { reason }
      })),
    revokeOffer: async (id, reason) =>
      toOffer(await request(`/api/edu/admissions/offers/${id}/revoke`, {
        method: 'POST', body: { reason }
      })),

    enrollments: async (params = {}) =>
      toEnrollmentPage(await request(withQuery('/api/edu/admissions/enrollments', params))),
    createEnrollment: async body =>
      request('/api/edu/admissions/enrollments', { method: 'POST', body }),
    deferEnrollment: async (id, body) =>
      request(`/api/edu/admissions/enrollments/${id}/defer`, { method: 'POST', body }),
    admissionFunnel: async (params = {}) =>
      toFunnel(await request(withQuery('/api/edu/admissions/funnel', params))),

    /* ------------------------------ 学籍异动 ------------------------------ */
    students: async (params = {}) =>
      toStudentPage(await request(withQuery('/api/edu/students', params))),
    student: async id => toStudent(await request(`/api/edu/students/${id}`)),
    createStudent: async body =>
      toStudent(await request('/api/edu/students', { method: 'POST', body })),
    updateStudent: async (id, body) =>
      toStudent(await request(`/api/edu/students/${id}`, { method: 'PATCH', body })),
    studentStatus: async id => request(`/api/edu/students/${id}/status`),
    registerStudentTerm: async (id, body) =>
      request(`/api/edu/students/${id}/registrations`, { method: 'POST', body }),
    batchRegisterStudents: async body =>
      request('/api/edu/students/registrations/batch', { method: 'POST', body }),
    studentStatistics: async (params = {}) =>
      toStatistics(await request(withQuery('/api/edu/students/statistics', params))),
    statusChanges: async (studentId, params = {}) =>
      toList(await request(withQuery(`/api/edu/students/${studentId}/status-changes`, params))),
    createStatusChange: async (studentId, body) =>
      request(`/api/edu/students/${studentId}/status-changes`, { method: 'POST', body }),
    approveStatusChange: async (studentId, changeId, body) =>
      request(`/api/edu/students/${studentId}/status-changes/${changeId}/approve`, {
        method: 'POST', body
      }),
    cancelStatusChange: async (studentId, changeId, reason) =>
      request(`/api/edu/students/${studentId}/status-changes/${changeId}/cancel`, {
        method: 'POST', body: { reason }
      }),

    /* ------------------------------ 教务考务 ------------------------------ */
    courses: async (params = {}) =>
      toCoursePage(await request(withQuery('/api/edu/academic/courses', params))),
    createCourse: async body =>
      toCourse(await request('/api/edu/academic/courses', { method: 'POST', body })),
    updateCourse: async (id, body) =>
      toCourse(await request(`/api/edu/academic/courses/${id}`, { method: 'PATCH', body })),

    teachingPlans: async (params = {}) =>
      toTeachingPlanPage(await request(withQuery('/api/edu/academic/teaching-plans', params))),
    createTeachingPlan: async body =>
      toTeachingPlan(await request('/api/edu/academic/teaching-plans', { method: 'POST', body })),
    approveTeachingPlan: async (id, body) =>
      toTeachingPlan(await request(`/api/edu/academic/teaching-plans/${id}/approve`, {
        method: 'POST', body
      })),

    classes: async (params = {}) =>
      toClassPage(await request(withQuery('/api/edu/academic/classes', params))),
    createClass: async body =>
      toClass(await request('/api/edu/academic/classes', { method: 'POST', body })),
    updateClass: async (id, body) =>
      toClass(await request(`/api/edu/academic/classes/${id}`, { method: 'PATCH', body })),
    assignClassStudents: async (id, body) =>
      request(`/api/edu/academic/classes/${id}/students`, { method: 'POST', body }),

    schedules: async (params = {}) =>
      toSchedulePage(await request(withQuery('/api/edu/academic/schedules', params))),
    createSchedule: async body =>
      toSchedule(await request('/api/edu/academic/schedules', { method: 'POST', body })),
    batchCreateSchedules: async body =>
      request('/api/edu/academic/schedules/batch', { method: 'POST', body }),
    checkScheduleConflicts: async body =>
      request('/api/edu/academic/schedules/conflicts/check', { method: 'POST', body }),
    adjustSchedule: async (id, body) =>
      toSchedule(await request(`/api/edu/academic/schedules/${id}/adjust`, { method: 'POST', body })),
    substituteSchedule: async (id, body) =>
      toSchedule(await request(`/api/edu/academic/schedules/${id}/substitute`, { method: 'POST', body })),
    cancelSchedule: async (id, reason) =>
      toSchedule(await request(`/api/edu/academic/schedules/${id}/cancel`, {
        method: 'POST', body: { reason }
      })),
    publishSchedules: async body =>
      request('/api/edu/academic/schedules/publish', { method: 'POST', body }),
    unpublishSchedules: async body =>
      request('/api/edu/academic/schedules/unpublish', { method: 'POST', body }),
    timetable: async (params = {}) =>
      request(withQuery('/api/edu/academic/timetables', params)),

    exams: async (params = {}) =>
      toExamPage(await request(withQuery('/api/edu/academic/exams', params))),
    createExam: async body =>
      toExam(await request('/api/edu/academic/exams', { method: 'POST', body })),
    publishExam: async id =>
      toExam(await request(`/api/edu/academic/exams/${id}/publish`, { method: 'POST' })),
    cancelExam: async (id, reason) =>
      toExam(await request(`/api/edu/academic/exams/${id}/cancel`, {
        method: 'POST', body: { reason }
      })),

    /* ------------------------------ 收费退费 ------------------------------ */
    feeItems: async (params = {}) =>
      toFeeItemPage(await request(withQuery('/api/fin/education/fee-items', params))),
    createFeeItem: async body =>
      toFeeItem(await request('/api/fin/education/fee-items', { method: 'POST', body })),
    updateFeeItem: async (id, body) =>
      toFeeItem(await request(`/api/fin/education/fee-items/${id}`, { method: 'PATCH', body })),

    batchCreateBills: async body =>
      request('/api/fin/education/bills/batch', { method: 'POST', body }),
    billBatch: async batchNo =>
      request(`/api/fin/education/bill-batches/${batchNo}`),

    bills: async (params = {}) =>
      toBillPage(await request(withQuery('/api/fin/education/bills', params))),
    bill: async id => toBill(await request(`/api/fin/education/bills/${id}`)),
    createBill: async body =>
      toBill(await request('/api/fin/education/bills', { method: 'POST', body })),
    cancelBill: async (id, reason) =>
      toBill(await request(`/api/fin/education/bills/${id}/cancel`, {
        method: 'POST', body: { reason }
      })),
    recalculateBill: async id =>
      toBill(await request(`/api/fin/education/bills/${id}/recalculate`, { method: 'POST' })),

    payments: async (params = {}) =>
      toPaymentPage(await request(withQuery('/api/fin/education/payments', params))),
    createPayment: async body =>
      request('/api/fin/education/payments', { method: 'POST', body }),
    batchDeduct: async body =>
      request('/api/fin/education/payments/batch-deduct', { method: 'POST', body }),
    retryBatchDeduct: async batchNo =>
      request(`/api/fin/education/payments/batch-deduct/${batchNo}/retry`, { method: 'POST' }),
    reversePayment: async (id, reason) =>
      toPayment(await request(`/api/fin/education/payments/${id}/reverse`, {
        method: 'POST', body: { reason }
      })),
    recordPaymentReceipt: async (id, body) =>
      toPayment(await request(`/api/fin/education/payments/${id}/receipt`, {
        method: 'POST', body
      })),

    quoteRefund: async body =>
      toQuote(await request('/api/fin/education/refunds/quote', { method: 'POST', body })),
    refunds: async (params = {}) =>
      toRefundPage(await request(withQuery('/api/fin/education/refunds', params))),
    createRefund: async body =>
      toRefund(await request('/api/fin/education/refunds', { method: 'POST', body })),
    approveRefund: async (id, body) =>
      toRefund(await request(`/api/fin/education/refunds/${id}/approve`, { method: 'POST', body })),
    confirmRefundPaid: async (id, body) =>
      toRefund(await request(`/api/fin/education/refunds/${id}/confirm-paid`, { method: 'POST', body })),
    retryRefund: async id =>
      toRefund(await request(`/api/fin/education/refunds/${id}/retry`, { method: 'POST' })),

    reductions: async (params = {}) =>
      toReductionPage(await request(withQuery('/api/fin/education/reductions', params))),
    createReduction: async body =>
      toReduction(await request('/api/fin/education/reductions', { method: 'POST', body })),
    approveReduction: async (id, body) =>
      toReduction(await request(`/api/fin/education/reductions/${id}/approve`, {
        method: 'POST', body
      })),

    createInvoice: async body =>
      request('/api/fin/education/invoices', { method: 'POST', body }),
    redFlushInvoice: async (id, reason) =>
      request(`/api/fin/education/invoices/${id}/red-flush`, {
        method: 'POST', body: { reason }
      }),
    arrears: async (params = {}) =>
      toArrearsPage(await request(withQuery('/api/fin/education/arrears', params)))
  }

  return api
}
