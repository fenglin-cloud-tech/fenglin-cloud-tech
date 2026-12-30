// 医疗门诊接口客户端：契约路径 docs/vertical-prd/contracts/healthcare.openapi.yaml
// - 默认演示数据；显式开关切换真实接口 /api/cln/** 与 /api/fin/medical/**
// - 环境变量 VITE_CLN_MOCK=0/1、URL ?clnMock=0/1（兼容 ?mock=0/1）、localStorage fl.cln.mock
// - 未显式指定时：工作台嵌入且已有登录态走真实接口，独立预览无令牌走演示数据
import { mockTransport } from './mock/transport'
import {
  pageOf,
  toCancelRequest,
  toCharge,
  toChargeCreateRequest,
  toChargePayRequest,
  toChargePayResult,
  toChargePreview,
  toChargePreviewRequest,
  toCheckInResult,
  toClaim,
  toClaimCreateRequest,
  toDayClose,
  toDayCloseRequest,
  toDrgSimulation,
  toEmrAmendRequest,
  toEmrCreateRequest,
  toEmrDocument,
  toEmrSignRequest,
  toEmrTemplate,
  toEmrUpdateRequest,
  toInsuranceCatalog,
  toInsuranceCatalogRequest,
  toInsuranceMappingRequest,
  toInvoiceRequest,
  toLisResult,
  toLisResultRequest,
  toMatchResponse,
  toMedicalItem,
  toMergeRequest,
  toMergeResult,
  toOrder,
  toOrderBatchRequest,
  toOrderBatchResult,
  toPacsReport,
  toPacsReportRequest,
  toPatient,
  toPatientCreateRequest,
  toPatientMatchRequest,
  toQueueTicket,
  toQueueView,
  toReassignRequest,
  toReceiptRequest,
  toReconDiff,
  toReconResolveRequest,
  toRefund,
  toRefundRequest,
  toRegistration,
  toRegistrationCreateRequest,
  toResultAck,
  toSettlement,
  toSettlementCreateRequest,
  toSettlementPreview,
  toSettlementPreviewRequest,
  toSlot,
  toSlotCreateRequest,
  toSlotQuery,
  toTimeline,
  toTimelineItem,
  toTriageRequest,
  toTransferRequest,
  toVisit,
  toVisitFinishRequest,
  toVisitFinishResult
} from './backend'

// URL 版本化：对外统一使用 /api/v1 前缀；网关与服务端保留 /api 兼容别名，存量调用不受影响
function withApiVersion(path) {
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/v1/')) {
    return path
  }
  return `/api/v1${path.slice(4)}`
}

const BASE = import.meta.env.VITE_API_BASE || ''
const MOCK_STORAGE_KEY = 'fl.cln.mock'
const APP_ID = 'fl-cln-web'

export function isMockEnabled(hasToken = false) {
  const env = import.meta.env.VITE_CLN_MOCK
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
    const flag = search.get('clnMock') ?? search.get('mock')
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
    // 隐私模式下忽略
  }
}

export function newRequestId() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return crypto.randomUUID()
  }
  return `req_${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`
}

export function newIdempotencyKey(prefix = 'cln') {
  return `${prefix}_${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`.slice(0, 80)
}

function withQuery(path, params = {}) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      search.append(key, value)
    }
  })
  const text = search.toString()
  return text ? `${path}?${text}` : path
}

function unwrap(payload) {
  if (payload && typeof payload === 'object' && 'data' in payload) {
    return payload.data
  }
  return payload
}

function toPage(payload, mapper, fallback = {}) {
  const page = pageOf(payload, fallback)
  return { ...page, items: page.items.map(mapper) }
}

function listOf(payload) {
  if (Array.isArray(payload)) {
    return payload
  }
  return payload?.items || []
}

const MOCK_ONLY_MESSAGE = '该列表接口不在 healthcare.openapi.yaml 契约内，仅在演示数据模式可用'

export function createApi({
  token,
  apiBase = BASE,
  tenantId = '',
  mock = isMockEnabled(),
  transport,
  onAuthError
} = {}) {
  const mockLayer = mock ? transport || mockTransport : null

  async function request(path, { method = 'GET', body, idempotencyKey } = {}) {
    if (mockLayer) {
      return mockLayer.handle(path, { method, body, idempotencyKey })
    }
    const headers = {
      'Content-Type': 'application/json',
      'X-FL-Request-Id': newRequestId(),
      'X-FL-App-Id': APP_ID
    }
    if (token) {
      headers.Authorization = `Bearer ${token}`
    }
    if (tenantId) {
      headers['X-FL-Tenant'] = tenantId
    }
    if (method !== 'GET') {
      headers['Idempotency-Key'] = idempotencyKey || newIdempotencyKey()
    }
    const response = await fetch(`${apiBase}${withApiVersion(path)}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
    const text = await response.text()
    let payload = null
    try {
      payload = text ? JSON.parse(text) : null
    } catch {
      payload = null
    }
    if (!response.ok) {
      if (response.status === 401 || payload?.code === 'FL100401') {
        // 令牌过期或 token_version 失效：通知壳层清理会话并收起操作入口
        onAuthError?.()
      }
      const error = new Error(payload?.message || `请求失败（HTTP ${response.status}）`)
      error.code = payload?.code
      error.status = response.status
      error.requestId = payload?.requestId
      throw error
    }
    if (payload && typeof payload === 'object' && payload.code && payload.code !== 'OK') {
      const error = new Error(payload.message || `业务处理失败（${payload.code}）`)
      error.code = payload.code
      error.status = response.status
      error.requestId = payload.requestId
      throw error
    }
    if (payload === null) {
      throw new Error('医疗接口返回非 JSON 数据或空响应，请确认网关与 /api/cln 服务已就绪')
    }
    return unwrap(payload)
  }

  /** 演示数据补充查询：真实模式明确拒绝，避免调用契约外路径 */
  function requireMock(name) {
    if (!mockLayer) {
      throw new Error(`${name}：${MOCK_ONLY_MESSAGE}`)
    }
  }

  return {
    mock: Boolean(mockLayer),

    /* ---------- 患者主索引 ---------- */
    listPatients: async (params = {}) =>
      toPage(
        await request(
          withQuery('/api/cln/patients', {
            keyword: params.keyword,
            idNoHash: params.idNoHash,
            phoneHash: params.phoneHash,
            status: params.status,
            page: params.page,
            size: params.size
          })
        ),
        toPatient
      ),

    createPatient: async (form = {}) =>
      toPatient(
        await request('/api/cln/patients', {
          method: 'POST',
          body: toPatientCreateRequest(form),
          idempotencyKey: form.idempotencyKey
        })
      ),

    matchPatient: async (form = {}) =>
      toMatchResponse(
        await request('/api/cln/patients/match', {
          method: 'POST',
          body: toPatientMatchRequest(form)
        })
      ),

    getPatient: async patientId => toPatient(await request(`/api/cln/patients/${patientId}`)),

    mergePatient: async (patientId, form = {}) =>
      toMergeResult(
        await request(`/api/cln/patients/${patientId}/merge`, {
          method: 'POST',
          body: toMergeRequest(form),
          idempotencyKey: form.idempotencyKey
        })
      ),

    addPatientIdentifier: async (patientId, form = {}) =>
      request(`/api/cln/patients/${patientId}/identifiers`, {
        method: 'POST',
        body: {
          idType: form.idType,
          idNo: form.idNo,
          issuer: form.issuer || undefined,
          isPrimary: Boolean(form.isPrimary)
        }
      }),

    splitPatient: async (patientId, form = {}) =>
      toMergeResult(
        await request(`/api/cln/patients/${patientId}/split`, {
          method: 'POST',
          body: { reason: form.reason, restoreIdentifiers: form.restoreIdentifiers !== false }
        })
      ),

    patientTimeline: async (patientId, params = {}) => {
      const payload = await request(
        withQuery(`/api/cln/patients/${patientId}/timeline`, {
          page: params.page,
          size: params.size
        })
      )
      return toTimeline(payload, { patientId, ...params })
    },

    /* ---------- 号源与挂号 ---------- */
    orgOptions: async () => request('/api/cln/org/options'),

    listSlots: async (params = {}) =>
      toPage(
        await request(withQuery('/api/cln/schedule-slots', toSlotQuery(params))),
        toSlot
      ),

    createSlots: async form =>
      request('/api/cln/schedule-slots', {
        method: 'POST',
        body: toSlotCreateRequest(form),
        idempotencyKey: form.idempotencyKey
      }),

    publishSlots: async slotIds =>
      request('/api/cln/schedule-slots/publish', {
        method: 'POST',
        body: { slotIds }
      }),

    closeSlot: async (slotId, form = {}) =>
      toSlot(
        await request(`/api/cln/schedule-slots/${slotId}/close`, {
          method: 'POST',
          body: { reason: form.reason }
        })
      ),

    createRegistration: async form =>
      toRegistration(
        await request('/api/cln/registrations', {
          method: 'POST',
          body: toRegistrationCreateRequest(form),
          idempotencyKey: form.idempotencyKey
        })
      ),

    getRegistration: async registrationId =>
      toRegistration(await request(`/api/cln/registrations/${registrationId}`)),

    cancelRegistration: async (registrationId, form = {}) =>
      request(`/api/cln/registrations/${registrationId}/cancel`, {
        method: 'POST',
        body: toCancelRequest(form),
        idempotencyKey: form.idempotencyKey
      }),

    checkInRegistration: async registrationId =>
      toCheckInResult(
        await request(`/api/cln/registrations/${registrationId}/check-in`, {
          method: 'POST'
        })
      ),

    reassignRegistration: async (registrationId, form = {}) =>
      toRegistration(
        await request(`/api/cln/registrations/${registrationId}/reassign`, {
          method: 'POST',
          body: toReassignRequest(form)
        })
      ),

    /* ---------- 队列与就诊 ---------- */
    getQueues: async (params = {}) =>
      toQueueView(
        await request(
          withQuery('/api/cln/queues', {
            departmentId: params.departmentId,
            queueDate: params.queueDate
          })
        )
      ),

    callQueueTicket: async ticketId =>
      toQueueTicket(
        await request(`/api/cln/queue-tickets/${ticketId}/call`, { method: 'POST' })
      ),

    skipQueueTicket: async (ticketId, form = {}) =>
      toQueueTicket(
        await request(`/api/cln/queue-tickets/${ticketId}/skip`, {
          method: 'POST',
          body: { reason: form.reason || '' }
        })
      ),

    completeQueueTicket: async ticketId =>
      toQueueTicket(
        await request(`/api/cln/queue-tickets/${ticketId}/complete`, { method: 'POST' })
      ),

    startVisit: async form =>
      toVisit(
        await request('/api/cln/visits', {
          method: 'POST',
          body: { registrationId: form.registrationId, doctorId: form.doctorId || undefined }
        })
      ),

    getVisit: async visitId => toVisit(await request(`/api/cln/visits/${visitId}`)),

    finishVisit: async (visitId, form = {}) =>
      toVisitFinishResult(
        await request(`/api/cln/visits/${visitId}/finish`, {
          method: 'POST',
          body: toVisitFinishRequest(form)
        })
      ),

    recordTriage: async (visitId, form = {}) =>
      request(`/api/cln/visits/${visitId}/triage`, {
        method: 'POST',
        body: toTriageRequest(form)
      }),

    transferVisit: async (visitId, form = {}) =>
      toVisit(
        await request(`/api/cln/visits/${visitId}/transfer`, {
          method: 'POST',
          body: toTransferRequest(form)
        })
      ),

    /* ---------- 医嘱与病历 ---------- */
    createOrders: async (visitId, lines = []) =>
      toOrderBatchResult(
        await request('/api/cln/orders', {
          method: 'POST',
          body: toOrderBatchRequest(visitId, lines)
        })
      ),

    submitOrder: async orderId =>
      toOrder(await request(`/api/cln/orders/${orderId}/submit`, { method: 'POST' })),

    cancelOrder: async (orderId, form = {}) =>
      toOrder(
        await request(`/api/cln/orders/${orderId}/cancel`, {
          method: 'POST',
          body: { reason: form.reason }
        })
      ),

    executeOrder: async (orderId, form = {}) =>
      toOrder(
        await request(`/api/cln/orders/${orderId}/execute`, {
          method: 'POST',
          body: {
            executionNote: form.executionNote || undefined,
            executedAt: form.executedAt || undefined
          }
        })
      ),

    stopOrder: async (orderId, form = {}) =>
      toOrder(
        await request(`/api/cln/orders/${orderId}/stop`, {
          method: 'POST',
          body: { reason: form.reason }
        })
      ),

    createEmrDocument: async form =>
      toEmrDocument(
        await request('/api/cln/emr/documents', {
          method: 'POST',
          body: toEmrCreateRequest(form)
        })
      ),

    getEmrDocument: async documentId =>
      toEmrDocument(await request(`/api/cln/emr/documents/${documentId}`)),

    updateEmrDocument: async (documentId, form = {}) =>
      toEmrDocument(
        await request(`/api/cln/emr/documents/${documentId}`, {
          method: 'PUT',
          body: toEmrUpdateRequest({ ...form, documentId })
        })
      ),

    signEmrDocument: async (documentId, form = {}) =>
      toEmrDocument(
        await request(`/api/cln/emr/documents/${documentId}/sign`, {
          method: 'POST',
          body: toEmrSignRequest(form)
        })
      ),

    amendEmrDocument: async (documentId, form = {}) =>
      toEmrDocument(
        await request(`/api/cln/emr/documents/${documentId}/amend`, {
          method: 'POST',
          body: toEmrAmendRequest(form)
        })
      ),

    emrTemplates: async (params = {}) => {
      const payload = await request(
        withQuery('/api/cln/emr/templates', { departmentId: params.departmentId })
      )
      return listOf(payload).map(toEmrTemplate)
    },

    /* ---------- LIS / PACS 回写 ---------- */
    receiveLisResult: async form =>
      toResultAck(
        await request('/api/cln/lis/results', {
          method: 'POST',
          body: toLisResultRequest(form)
        })
      ),

    receivePacsReport: async form =>
      toResultAck(
        await request('/api/cln/pacs/reports', {
          method: 'POST',
          body: toPacsReportRequest(form)
        })
      ),

    /* ---------- 医疗收费 ---------- */
    listMedicalItems: async (params = {}) =>
      toPage(
        await request(
          withQuery('/api/fin/medical/items', {
            keyword: params.keyword,
            category: params.category,
            status: params.status,
            page: params.page,
            size: params.size
          })
        ),
        toMedicalItem
      ),

    createMedicalItem: async form =>
      toMedicalItem(
        await request('/api/fin/medical/items', { method: 'POST', body: form })
      ),

    updateMedicalItem: async (itemId, form = {}) =>
      toMedicalItem(
        await request(`/api/fin/medical/items/${itemId}`, { method: 'PUT', body: form })
      ),

    createMedicalItemPrice: async (itemId, form = {}) =>
      request(`/api/fin/medical/items/${itemId}/prices`, {
        method: 'POST',
        body: { price: Number(form.price), effectiveFrom: form.effectiveFrom }
      }),

    mapMedicalItemInsurance: async (itemId, form = {}) =>
      request(`/api/fin/medical/items/${itemId}/insurance-mapping`, {
        method: 'POST',
        body: toInsuranceMappingRequest(form)
      }),

    createCharge: async form =>
      toCharge(
        await request('/api/fin/medical/charges', {
          method: 'POST',
          body: toChargeCreateRequest(form)
        })
      ),

    getCharge: async chargeId => toCharge(await request(`/api/fin/medical/charges/${chargeId}`)),

    previewCharge: async (chargeId, form = {}) =>
      toChargePreview(
        await request(`/api/fin/medical/charges/${chargeId}/preview`, {
          method: 'POST',
          body: toChargePreviewRequest(form)
        })
      ),

    payCharge: async (chargeId, form = {}) =>
      toChargePayResult(
        await request(`/api/fin/medical/charges/${chargeId}/pay`, {
          method: 'POST',
          body: toChargePayRequest(form)
        })
      ),

    createRefund: async (chargeId, form = {}) =>
      toRefund(
        await request(`/api/fin/medical/charges/${chargeId}/refunds`, {
          method: 'POST',
          body: toRefundRequest(form)
        })
      ),

    approveRefund: async (refundId, form = {}) =>
      toRefund(
        await request(`/api/fin/medical/refunds/${refundId}/approve`, {
          method: 'POST',
          body: { approved: Boolean(form.approved), comment: form.comment || undefined }
        })
      ),

    cancelCharge: async (chargeId, form = {}) =>
      toCharge(
        await request(`/api/fin/medical/charges/${chargeId}/cancel`, {
          method: 'POST',
          body: { reason: form.reason }
        })
      ),

    issueInvoice: async (chargeId, form = {}) =>
      request(`/api/fin/medical/charges/${chargeId}/invoice`, {
        method: 'POST',
        body: toInvoiceRequest(form)
      }),

    createDraftLines: async form =>
      toCharge(
        await request('/api/fin/medical/charges/draft-lines', {
          method: 'POST',
          body: { visitId: form.visitId, orderIds: form.orderIds || [] }
        })
      ),

    createDayClose: async form =>
      toDayClose(
        await request('/api/fin/medical/day-closes', {
          method: 'POST',
          body: toDayCloseRequest(form)
        })
      ),

    /* ---------- 医保结算 ---------- */
    previewSettlement: async form =>
      toSettlementPreview(
        await request('/api/fin/medical/settlements/preview', {
          method: 'POST',
          body: toSettlementPreviewRequest(form)
        })
      ),

    createSettlement: async form =>
      toSettlement(
        await request('/api/fin/medical/settlements', {
          method: 'POST',
          body: toSettlementCreateRequest(form)
        })
      ),

    getSettlement: async settlementId =>
      toSettlement(await request(`/api/fin/medical/settlements/${settlementId}`)),

    confirmSettlement: async settlementId =>
      toSettlement(
        await request(`/api/fin/medical/settlements/${settlementId}/confirm`, {
          method: 'POST'
        })
      ),

    voidSettlement: async (settlementId, form = {}) =>
      toSettlement(
        await request(`/api/fin/medical/settlements/${settlementId}/void`, {
          method: 'POST',
          body: { reason: form.reason }
        })
      ),

    createClaim: async form =>
      toClaim(
        await request('/api/fin/medical/claims', {
          method: 'POST',
          body: toClaimCreateRequest(form)
        })
      ),

    getClaim: async claimId => toClaim(await request(`/api/fin/medical/claims/${claimId}`)),

    submitClaim: async claimId =>
      toClaim(
        await request(`/api/fin/medical/claims/${claimId}/submit`, { method: 'POST' })
      ),

    createInsuranceReceipt: async form =>
      request('/api/fin/medical/receipts', {
        method: 'POST',
        body: toReceiptRequest(form)
      }),

    listReconDiffs: async (params = {}) =>
      toPage(
        await request(
          withQuery('/api/fin/medical/recon/diffs', {
            claimId: params.claimId,
            status: params.status,
            page: params.page,
            size: params.size
          })
        ),
        toReconDiff
      ),

    resolveReconDiff: async (diffId, form = {}) =>
      toReconDiff(
        await request(`/api/fin/medical/recon/diffs/${diffId}/resolve`, {
          method: 'POST',
          body: toReconResolveRequest(form)
        })
      ),

    listInsuranceCatalogs: async (params = {}) =>
      toPage(
        await request(
          withQuery('/api/fin/medical/insurance-catalogs', {
            regionCode: params.regionCode,
            policyVersion: params.policyVersion,
            catalogType: params.catalogType,
            page: params.page,
            size: params.size
          })
        ),
        toInsuranceCatalog
      ),

    createInsuranceCatalog: async form =>
      toInsuranceCatalog(
        await request('/api/fin/medical/insurance-catalogs', {
          method: 'POST',
          body: toInsuranceCatalogRequest(form)
        })
      ),

    simulateDrg: async visitId =>
      toDrgSimulation(
        await request(withQuery('/api/fin/medical/drg/simulate', { visitId }))
      ),

    /* ---------- 演示数据补充查询（契约未提供列表） ---------- */
    supplement: {
      listRegistrations: async (params = {}) => {
        return toPage(
          await request(
            withQuery('/api/cln/registrations', {
              patientId: params.patientId,
              departmentId: params.departmentId,
              campusId: params.campusId,
              status: params.status,
              visitDate: params.visitDate,
              page: params.page,
              size: params.size
            })
          ),
          toRegistration
        )
      },
      listVisits: async (params = {}) => {
        requireMock('就诊列表')
        return toPage(
          await request(
            withQuery('/api/cln/visits', {
              departmentId: params.departmentId,
              doctorId: params.doctorId,
              status: params.status,
              visitDate: params.visitDate,
              keyword: params.keyword,
              page: params.page,
              size: params.size
            })
          ),
          toVisit
        )
      },
      visitOrders: async visitId => {
        return listOf(await request(withQuery('/api/cln/orders', { visitId, size: 200 }))).map(toOrder)
      },
      visitEmrDocuments: async visitId => {
        requireMock('就诊病历列表')
        return listOf(await request(`/api/cln/visits/${visitId}/emr-documents`)).map(
          toEmrDocument
        )
      },
      listCharges: async (params = {}) => {
        return toPage(
          await request(
            withQuery('/api/fin/medical/charges', {
              status: params.status,
              visitId: params.visitId,
              patientId: params.patientId,
              keyword: params.keyword,
              page: params.page,
              size: params.size
            })
          ),
          toCharge
        )
      },
      listRefunds: async (params = {}) => {
        requireMock('退费单列表')
        return listOf(
          await request(
            withQuery('/api/fin/medical/refunds', {
              chargeId: params.chargeId,
              status: params.status
            })
          )
        ).map(toRefund)
      },
      listDayCloses: async (params = {}) => {
        requireMock('日结单列表')
        return toPage(
          await request(
            withQuery('/api/fin/medical/day-closes', {
              closeDate: params.closeDate,
              cashierId: params.cashierId,
              page: params.page,
              size: params.size
            })
          ),
          toDayClose
        )
      },
      listSettlements: async (params = {}) => {
        requireMock('结算单列表')
        return toPage(
          await request(
            withQuery('/api/fin/medical/settlements', {
              status: params.status,
              visitId: params.visitId,
              chargeId: params.chargeId,
              page: params.page,
              size: params.size
            })
          ),
          toSettlement
        )
      },
      listClaims: async (params = {}) => {
        requireMock('申报批次列表')
        return toPage(
          await request(
            withQuery('/api/fin/medical/claims', {
              status: params.status,
              page: params.page,
              size: params.size
            })
          ),
          toClaim
        )
      },
      listReceipts: async (params = {}) => {
        requireMock('医保回款列表')
        return listOf(
          await request(withQuery('/api/fin/medical/receipts', { claimId: params.claimId }))
        )
      },
      lisResults: async (params = {}) => {
        requireMock('检验结果查询')
        return listOf(
          await request(
            withQuery('/api/cln/lis/results', {
              patientId: params.patientId,
              visitId: params.visitId
            })
          )
        ).map(toLisResult)
      },
      pacsReports: async (params = {}) => {
        requireMock('影像报告查询')
        return listOf(
          await request(
            withQuery('/api/cln/pacs/reports', {
              patientId: params.patientId,
              visitId: params.visitId
            })
          )
        ).map(toPacsReport)
      },
      patientTimelineEvents: async (params = {}) => {
        requireMock('患者时间线事件')
        return listOf(
          await request(
            withQuery(`/api/cln/patients/${params.patientId}/timeline-events`, {
              page: params.page,
              size: params.size
            })
          )
        ).map(toTimelineItem)
      }
    }
  }
}
