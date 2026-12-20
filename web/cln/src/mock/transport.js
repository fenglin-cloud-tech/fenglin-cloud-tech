// 医疗门诊本地 mock 传输层：路径与 healthcare.openapi.yaml 同形，另补充少量演示列表查询。
// 覆盖 EMPI 建档/匹配/合并/拆分、号源、挂号、签到、队列叫号、接诊、医嘱、病历签名、
// 检验/影像回写、收费与混合支付、医保预结算/结算/申报/对账/目录。
import { createSeed } from './data'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function todayText() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(
    now.getDate()
  ).padStart(2, '0')}`
}

function nowText() {
  return new Date().toISOString()
}

function dateAt(day, time = '08:00') {
  return `${day}T${time}:00+08:00`
}

function padNo(value) {
  return String(value).padStart(3, '0')
}

function pageOf(items, query) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.min(100, Math.max(1, Number(query.size) || 20))
  const total = items.length
  return {
    items: items.slice((page - 1) * size, page * size),
    total,
    page,
    size,
    pages: Math.max(1, Math.ceil(total / size))
  }
}

function maskId(idNo) {
  if (!idNo) {
    return ''
  }
  if (idNo.length <= 7) {
    return `${idNo.slice(0, 1)}****${idNo.slice(-1)}`
  }
  return `${idNo.slice(0, 3)}${'*'.repeat(Math.max(4, idNo.length - 7))}${idNo.slice(-4)}`
}

function maskPhone(phone) {
  if (!phone) {
    return ''
  }
  return phone.length >= 11 ? `${phone.slice(0, 3)}****${phone.slice(-4)}` : `${phone.slice(0, 2)}****`
}

export function publicPatient(patient, candidates = []) {
  return {
    patientId: patient.patientId,
    patientNo: patient.patientNo,
    name: patient.name,
    gender: patient.gender,
    birthDate: patient.birthDate,
    idNoMasked: maskId(patient.idNo),
    phoneMasked: maskPhone(patient.phone),
    insuranceType: patient.insuranceType,
    campusId: patient.campusId,
    status: patient.status,
    mergedInto: patient.mergedInto || null,
    version: patient.version || 1,
    duplicateCandidates: candidates
  }
}

function nextNo(prefix, seq) {
  const day = todayText().replaceAll('-', '')
  return `${prefix}${day}${String(seq).padStart(6, '0')}`
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 80
  const state = clone(seed)

  function requirePatient(patientId) {
    const patient = state.patients.find(item => item.patientId === patientId)
    if (!patient) {
      throw fail(404, 'FL210404', '患者主索引不存在')
    }
    return patient
  }

  function requireSlot(slotId) {
    const slot = state.slots.find(item => item.slotId === slotId)
    if (!slot) {
      throw fail(404, 'FL210404', '号源不存在')
    }
    return slot
  }

  function requireRegistration(id) {
    const registration = state.registrations.find(item => item.registrationId === id)
    if (!registration) {
      throw fail(404, 'FL210404', '挂号单不存在')
    }
    return registration
  }

  function requireVisit(id) {
    const visit = state.visits.find(item => item.visitId === id)
    if (!visit) {
      throw fail(404, 'FL210404', '就诊记录不存在')
    }
    return visit
  }

  function requireOrder(id) {
    const order = state.orders.find(item => item.orderId === id)
    if (!order) {
      throw fail(404, 'FL210404', '医嘱不存在')
    }
    return order
  }

  function requireEmr(id) {
    const document = state.emrDocuments.find(item => item.documentId === id)
    if (!document) {
      throw fail(404, 'FL210404', '病历文书不存在')
    }
    return document
  }

  function requireCharge(id) {
    const charge = state.charges.find(item => item.chargeId === id)
    if (!charge) {
      throw fail(404, 'FL240404', '收费单不存在')
    }
    return charge
  }

  function requireSettlement(id) {
    const settlement = state.settlements.find(item => item.settlementId === id)
    if (!settlement) {
      throw fail(404, 'FL240404', '医保结算单不存在')
    }
    return settlement
  }

  function requireClaim(id) {
    const claim = state.claims.find(item => item.claimId === id)
    if (!claim) {
      throw fail(404, 'FL240404', '医保申报批次不存在')
    }
    return claim
  }

  function requireItem(id) {
    const item = state.medicalItems.find(row => row.itemId === id)
    if (!item) {
      throw fail(404, 'FL240404', '收费项目不存在')
    }
    return item
  }

  function nextSeq(key) {
    state.sequences[key] = (state.sequences[key] || 0) + 1
    return state.sequences[key]
  }

  function patientCandidates(form) {
    const scored = state.patients
      .filter(patient => patient.status === 'ACTIVE')
      .map(patient => {
        let score = 0
        const fields = []
        if (form.idNo && patient.idNo === form.idNo) {
          score += 100
          fields.push('idNo')
        }
        if (form.name && patient.name === form.name) {
          score += 25
          fields.push('name')
        }
        if (form.birthDate && patient.birthDate === form.birthDate) {
          score += 25
          fields.push('birthDate')
        }
        if (form.phone && patient.phone === form.phone) {
          score += 30
          fields.push('phone')
        }
        if (form.gender && patient.gender === form.gender) {
          score += 10
          fields.push('gender')
        }
        return {
          patient,
          score: Math.min(99, score),
          matchedFields: fields,
          exact: Boolean(
            (form.idNo && patient.idNo === form.idNo) ||
              (form.name &&
                form.birthDate &&
                form.phone &&
                patient.name === form.name &&
                patient.birthDate === form.birthDate &&
                patient.phone === form.phone)
          )
        }
      })
      .filter(item => item.score >= 50)

    return scored
  }

  function ticketView(ticket) {
    const visit = state.visits.find(item => item.visitId === ticket.visitId)
    const patient = visit ? state.patients.find(item => item.patientId === visit.patientId) : null
    return {
      ...ticket,
      patientName: patient?.name || visit?.patientName || '',
      patientNo: patient?.patientNo || visit?.patientNo || '',
      visitNo: visit?.visitNo || '',
      departmentId: visit?.departmentId || '',
      departmentName: visit?.departmentName || '',
      doctorName: visit?.doctorName || ''
    }
  }

  function insuranceRatio(insuranceType) {
    return {
      URBAN_EMPLOYEE: 0.7,
      URBAN_RESIDENT: 0.55,
      RURAL: 0.5,
      COMMERCIAL: 0.6,
      MILITARY: 0.85,
      SELF_PAY: 0
    }[insuranceType] || 0
  }

  function totalsOf(lines = []) {
    const total = round2(lines.reduce((sum, line) => sum + Number(line.amount || 0), 0))
    const insurance = round2(
      lines.reduce(
        (sum, line) => sum + Number(line.amount || 0) * (1 - Number(line.selfPayRatio || 0)),
        0
      )
    )
    return { total, insurance, selfPay: round2(total - insurance) }
  }

  function recalcCharge(charge) {
    const totals = totalsOf(charge.lines)
    charge.totalAmount = totals.total
    charge.insuranceAmount = totals.insurance
    charge.selfPayAmount = totals.selfPay
    return charge
  }

  function chargeForVisit(visitId) {
    return state.charges.find(item => item.visitId === visitId && item.status !== 'CANCELLED')
  }

  function addOrderChargeLine(order) {
    let charge = chargeForVisit(order.visitId)
    if (!charge) {
      const visit = requireVisit(order.visitId)
      charge = {
        chargeId: `chg_${Date.now().toString(36)}${nextSeq('charge')}`,
        chargeNo: nextNo('CHG', nextSeq('charge')),
        visitId: order.visitId,
        patientId: visit.patientId,
        patientName: visit.patientName || '',
        totalAmount: 0,
        discountAmount: 0,
        insuranceAmount: 0,
        selfPayAmount: 0,
        paidAmount: 0,
        refundedAmount: 0,
        status: 'PENDING_PAYMENT',
        paymentMethod: '',
        invoiceStatus: 'NONE',
        lines: [],
        version: 1
      }
      state.charges.unshift(charge)
    }
    if (!charge.lines.some(line => line.sourceOrderId === order.orderId)) {
      charge.lines.push({
        lineId: `chl_${Date.now().toString(36)}${charge.lines.length + 1}`,
        sourceOrderId: order.orderId,
        itemId: order.chargeItemId,
        itemName: order.itemName,
        quantity: order.quantity,
        unitPrice: round2(order.amount / (order.quantity || 1)),
        amount: order.amount,
        insuranceCategory: order.insuranceCategory || 'B',
        selfPayRatio: 0.3,
        status: 'PENDING'
      })
    }
    recalcCharge(charge)
    return charge
  }

  function timelineItems(patientId) {
    const events = []
    state.registrations
      .filter(item => item.patientId === patientId)
      .forEach(item => {
        events.push({
          id: `reg_evt_${item.registrationId}`,
          kind: 'REGISTRATION',
          title: `挂号 · ${item.departmentName} ${item.doctorName}`,
          detail: `${item.visitDate} ${item.period} · 排队号 ${item.queueNo}`,
          at: dateAt(item.visitDate, '08:00'),
          status: item.status,
          refId: item.registrationId
        })
      })
    state.visits
      .filter(item => item.patientId === patientId)
      .forEach(item => {
        events.push({
          id: `vis_evt_${item.visitId}`,
          kind: 'VISIT',
          title: `就诊 · ${item.visitNo}`,
          detail: `${item.departmentName} ${item.doctorName} · ${item.status}`,
          at: item.startedAt || dateAt(todayText(), '09:00'),
          status: item.status,
          refId: item.visitId
        })
        state.orders
          .filter(order => order.visitId === item.visitId)
          .forEach(order => {
            events.push({
              id: `ord_evt_${order.orderId}`,
              kind: 'ORDER',
              title: `医嘱 · ${order.itemName}`,
              detail: `${order.orderType} × ${order.quantity} · ${order.status}`,
              at: item.startedAt || dateAt(todayText(), '09:10'),
              status: order.status,
              refId: order.orderId,
              amount: order.amount
            })
          })
        state.emrDocuments
          .filter(doc => doc.visitId === item.visitId)
          .forEach(doc => {
            events.push({
              id: `emr_evt_${doc.documentId}`,
              kind: 'EMR',
              title: '门诊病历',
              detail: doc.diagnosis?.map(row => row.icdName).join('、') || doc.status,
              at: doc.signedAt || doc.updatedAt || item.startedAt,
              status: doc.status,
              refId: doc.documentId
            })
          })
      })
    state.charges
      .filter(item => item.patientId === patientId)
      .forEach(item => {
        events.push({
          id: `chg_evt_${item.chargeId}`,
          kind: 'CHARGE',
          title: `收费 · ${item.chargeNo}`,
          detail: `合计 ${item.totalAmount.toFixed(2)} · 自付 ${item.selfPayAmount.toFixed(2)}`,
          at: dateAt(todayText(), '09:50'),
          status: item.status,
          refId: item.chargeId,
          amount: item.totalAmount
        })
      })
    state.lisResults
      .filter(item => item.patientId === patientId)
      .forEach(item => {
        events.push({
          id: `lis_evt_${item.resultId}`,
          kind: 'LIS',
          title: `检验结果 · ${item.resultNo}`,
          detail: item.items.map(row => row.name).join('、'),
          at: item.reportedAt,
          status: item.criticalFlag ? 'CRITICAL' : 'RELEASED',
          refId: item.resultId
        })
      })
    state.pacsReports
      .filter(item => item.patientId === patientId)
      .forEach(item => {
        events.push({
          id: `pacs_evt_${item.reportId}`,
          kind: 'PACS',
          title: `影像报告 · ${item.modality}`,
          detail: item.conclusion,
          at: item.releasedAt,
          status: 'RELEASED',
          refId: item.reportId
        })
      })
    return events.sort((left, right) => String(right.at).localeCompare(String(left.at)))
  }

  async function handle(path, { method = 'GET', body } = {}) {
    if (latency) {
      await delay(latency)
    }
    const { pathname, query } = splitPath(path)
    const payload = body ? clone(body) : {}
    const upper = method.toUpperCase()

    /* ---------- 患者主索引 ---------- */
    if (pathname === '/api/cln/patients' && upper === 'GET') {
      const keyword = query.keyword || ''
      const status = query.status || ''
      const rows = state.patients
        .filter(patient => (!status || patient.status === status))
        .filter(patient => {
          if (!keyword) {
            return true
          }
          return (
            patient.name.includes(keyword) ||
            patient.patientNo.includes(keyword) ||
            (patient.phone || '').includes(keyword)
          )
        })
        .sort((left, right) => left.patientNo.localeCompare(right.patientNo))
        .map(patient =>
          publicPatient(
            patient,
            patientCandidates({ name: patient.name, birthDate: patient.birthDate }).map(item => ({
              patientId: item.patient.patientId,
              patientNo: item.patient.patientNo,
              name: item.patient.name,
              gender: item.patient.gender,
              birthDate: item.patient.birthDate,
              idNoMasked: maskId(item.patient.idNo),
              matchScore: item.score,
              matchedFields: item.matchedFields
            }))
          )
        )
      return pageOf(rows, query)
    }

    if (pathname === '/api/cln/patients' && upper === 'POST') {
      if (!payload.name || !payload.gender || !payload.birthDate || !payload.insuranceType) {
        throw fail(400, 'FL210101', '姓名、性别、出生日期与医保类型为必填项')
      }
      if (payload.privacyConsent !== true) {
        throw fail(422, 'FL210601', '未取得患者隐私授权，不能建立主索引')
      }
      const exact = state.patients.find(patient => {
        if (patient.status !== 'ACTIVE') {
          return false
        }
        if (payload.idNo && patient.idNo === payload.idNo) {
          return true
        }
        return Boolean(
          payload.name &&
            payload.birthDate &&
            payload.phone &&
            patient.name === payload.name &&
            patient.birthDate === payload.birthDate &&
            patient.phone === payload.phone
        )
      })
      if (exact) {
        throw fail(409, 'FL210209', `已存在相同身份患者 ${exact.patientNo}，请直接使用或发起合并`)
      }
      const seq = nextSeq('patient')
      const patient = {
        patientId: `pat_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`,
        patientNo: `P${todayText().replaceAll('-', '')}${String(seq).padStart(3, '0')}`,
        name: payload.name.trim(),
        gender: payload.gender,
        birthDate: payload.birthDate,
        idNo: payload.idNo || '',
        phone: payload.phone || '',
        insuranceType: payload.insuranceType,
        insuranceNo: payload.insuranceNo || '',
        campusId: payload.primaryCampusId || '',
        guardianName: payload.guardianName || '',
        guardianPhone: payload.guardianPhone || '',
        address: payload.address || null,
        identifiers: payload.idNo
          ? [{ idType: payload.idType || 'ID_CARD', idNo: payload.idNo, isPrimary: true }]
          : [],
        status: 'ACTIVE',
        version: 1
      }
      state.patients.push(patient)
      return publicPatient(patient)
    }

    if (pathname === '/api/cln/patients/match' && upper === 'POST') {
      const scored = patientCandidates(payload)
      const exact = scored.find(item => item.exact)
      if (exact) {
        return {
          matchType: 'EXACT',
          patient: publicPatient(exact.patient),
          candidates: [exact].map(item => ({
            patientId: item.patient.patientId,
            patientNo: item.patient.patientNo,
            name: item.patient.name,
            gender: item.patient.gender,
            birthDate: item.patient.birthDate,
            idNoMasked: maskId(item.patient.idNo),
            matchScore: item.score,
            matchedFields: item.matchedFields
          }))
        }
      }
      const candidates = scored
        .sort((left, right) => right.score - left.score)
        .map(item => ({
          patientId: item.patient.patientId,
          patientNo: item.patient.patientNo,
          name: item.patient.name,
          gender: item.patient.gender,
          birthDate: item.patient.birthDate,
          idNoMasked: maskId(item.patient.idNo),
          matchScore: item.score,
          matchedFields: item.matchedFields
        }))
      return {
        matchType: candidates.length ? 'CANDIDATE' : 'NONE',
        patient: null,
        candidates
      }
    }

    const patientDetail = pathname.match(/^\/api\/cln\/patients\/([^/]+)$/)
    if (patientDetail && upper === 'GET') {
      return publicPatient(requirePatient(patientDetail[1]))
    }

    const patientMerge = pathname.match(/^\/api\/cln\/patients\/([^/]+)\/merge$/)
    if (patientMerge && upper === 'POST') {
      const source = requirePatient(patientMerge[1])
      if (source.status === 'MERGED') {
        throw fail(409, 'FL210203', '该患者已合并，请勿重复操作')
      }
      if (!payload.targetPatientId || payload.targetPatientId === source.patientId) {
        throw fail(400, 'FL210101', '请选择不同的目标主索引')
      }
      if (payload.confirmed !== true) {
        throw fail(400, 'FL210102', '合并需显式确认')
      }
      const target = requirePatient(payload.targetPatientId)
      if (target.status !== 'ACTIVE') {
        throw fail(409, 'FL210203', '目标患者不是正常状态，不能作为主索引')
      }
      const visits = state.visits.filter(item => item.patientId === source.patientId)
      const orders = state.orders.filter(order =>
        visits.some(visit => visit.visitId === order.visitId)
      )
      const charges = state.charges.filter(item => item.patientId === source.patientId)
      const registrations = state.registrations.filter(item => item.patientId === source.patientId)
      visits.forEach(item => {
        item.patientId = target.patientId
        item.patientName = target.name
        item.patientNo = target.patientNo
      })
      registrations.forEach(item => {
        item.patientId = target.patientId
        item.patientName = target.name
        item.patientNo = target.patientNo
      })
      charges.forEach(item => {
        item.patientId = target.patientId
        item.patientName = target.name
      })
      source.status = 'MERGED'
      source.mergedInto = target.patientId
      source.version += 1
      const log = {
        mergeLogId: `mrg_${String(nextSeq('merge')).padStart(4, '0')}`,
        sourcePatientId: source.patientId,
        targetPatientId: target.patientId,
        affected: { visits: visits.length, orders: orders.length, charges: charges.length },
        mergedAt: nowText(),
        reason: payload.reason || ''
      }
      state.mergeLogs.unshift(log)
      return log
    }

    const patientIdentifiers = pathname.match(/^\/api\/cln\/patients\/([^/]+)\/identifiers$/)
    if (patientIdentifiers && upper === 'POST') {
      const patient = requirePatient(patientIdentifiers[1])
      if (!payload.idType || !payload.idNo) {
        throw fail(400, 'FL210101', '标识类型与标识号为必填项')
      }
      const occupied = state.patients.find(
        item => item.patientId !== patient.patientId && item.idNo === payload.idNo
      )
      if (occupied) {
        throw fail(409, 'FL210209', `该证件号已绑定患者 ${occupied.patientNo}`)
      }
      patient.identifiers = patient.identifiers || []
      patient.identifiers.push({
        idType: payload.idType,
        idNo: payload.idNo,
        issuer: payload.issuer || '',
        isPrimary: Boolean(payload.isPrimary)
      })
      if (payload.isPrimary) {
        patient.idNo = payload.idNo
      }
      patient.version += 1
      return { patientId: patient.patientId, identifierCount: patient.identifiers.length }
    }

    const patientSplit = pathname.match(/^\/api\/cln\/patients\/([^/]+)\/split$/)
    if (patientSplit && upper === 'POST') {
      if (!payload.reason) {
        throw fail(400, 'FL210101', '拆分原因必填')
      }
      const current = requirePatient(patientSplit[1])
      let source = null
      let target = current
      if (current.status === 'MERGED' && current.mergedInto) {
        source = current
        target = requirePatient(current.mergedInto)
      } else {
        const log = state.mergeLogs.find(
          item => item.targetPatientId === current.patientId && !item.restoredAt
        )
        if (log) {
          source = requirePatient(log.sourcePatientId)
          log.restoredAt = nowText()
        }
      }
      if (!source) {
        throw fail(409, 'FL210203', '未找到可拆分的合并记录')
      }
      source.status = 'ACTIVE'
      source.mergedInto = ''
      source.version += 1
      return {
        mergeLogId: `mrg_split_${Date.now().toString(36)}`,
        sourcePatientId: source.patientId,
        targetPatientId: target.patientId,
        affected: { visits: 0, orders: 0, charges: 0 },
        mergedAt: nowText()
      }
    }

    const patientTimeline = pathname.match(/^\/api\/cln\/patients\/([^/]+)\/timeline$/)
    if (patientTimeline && upper === 'GET') {
      const patient = requirePatient(patientTimeline[1])
      const events = timelineItems(patient.patientId)
      return { patientId: patient.patientId, ...pageOf(events, query) }
    }

    const patientTimelineEvents = pathname.match(
      /^\/api\/cln\/patients\/([^/]+)\/timeline-events$/
    )
    if (patientTimelineEvents && upper === 'GET') {
      const patient = requirePatient(patientTimelineEvents[1])
      return pageOf(timelineItems(patient.patientId), query)
    }

    /* ---------- 号源 ---------- */
    if (pathname === '/api/cln/schedule-slots' && upper === 'GET') {
      const rows = state.slots
        .filter(slot => (!query.campusId || slot.campusId === query.campusId))
        .filter(slot => (!query.departmentId || slot.departmentId === query.departmentId))
        .filter(slot => (!query.doctorId || slot.doctorId === query.doctorId))
        .filter(slot => (!query.slotDate || slot.slotDate === query.slotDate))
        .filter(slot => (!query.status || slot.status === query.status))
        .sort((left, right) =>
          `${left.slotDate}${left.period}${left.doctorName}`.localeCompare(
            `${right.slotDate}${right.period}${right.doctorName}`
          )
        )
      return pageOf(rows, query)
    }

    if (pathname === '/api/cln/schedule-slots' && upper === 'POST') {
      const required = ['campusId', 'departmentId', 'doctorId', 'slotDate', 'period', 'regType']
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL210101', `号源必填项缺失：${missing.join('、')}`)
      }
      const duplicate = state.slots.find(
        slot =>
          slot.doctorId === payload.doctorId &&
          slot.slotDate === payload.slotDate &&
          slot.period === payload.period
      )
      if (duplicate) {
        throw fail(409, 'FL210301', '同一医生同一时段已存在号源')
      }
      const campus = state.campuses.find(item => item.campusId === payload.campusId)
      const department = state.departments.find(
        item => item.departmentId === payload.departmentId
      )
      const doctor = state.doctors.find(item => item.doctorId === payload.doctorId)
      const capacity = Math.max(1, Number(payload.capacity) || 1)
      const slot = {
        slotId: `slot_${String(nextSeq('slot')).padStart(3, '0')}`,
        campusId: payload.campusId,
        campusName: campus?.name || '',
        departmentId: payload.departmentId,
        departmentName: department?.name || '',
        doctorId: payload.doctorId,
        doctorName: doctor?.name || payload.doctorId,
        slotDate: payload.slotDate,
        period: payload.period,
        startTime: payload.period === 'AM' ? '08:30' : payload.period === 'PM' ? '13:30' : '18:00',
        endTime: payload.period === 'AM' ? '12:00' : payload.period === 'PM' ? '17:00' : '21:00',
        regType: payload.regType,
        feeAmount: Number(payload.feeAmount) || 0,
        capacity,
        bookedCount: 0,
        heldCount: 0,
        available: capacity,
        status: 'DRAFT',
        version: 1
      }
      state.slots.push(slot)
      return { created: 1, skipped: 0, slotIds: [slot.slotId] }
    }

    if (pathname === '/api/cln/schedule-slots/publish' && upper === 'POST') {
      const ids = Array.isArray(payload.slotIds) ? payload.slotIds : []
      if (!ids.length) {
        throw fail(400, 'FL210101', '请选择需要发布的号源')
      }
      const published = []
      ids.forEach(id => {
        const slot = requireSlot(id)
        if (slot.status === 'DRAFT') {
          slot.status = 'PUBLISHED'
          published.push(id)
        }
      })
      return { created: published.length, skipped: ids.length - published.length, slotIds: published }
    }

    const slotClose = pathname.match(/^\/api\/cln\/schedule-slots\/([^/]+)\/close$/)
    if (slotClose && upper === 'POST') {
      if (!payload.reason) {
        throw fail(400, 'FL210101', '停诊原因必填')
      }
      const slot = requireSlot(slotClose[1])
      if (slot.status === 'CLOSED') {
        throw fail(409, 'FL210203', '号源已停诊')
      }
      slot.status = 'CLOSED'
      slot.version += 1
      return slot
    }

    /* ---------- 挂号 ---------- */
    if (pathname === '/api/cln/registrations' && upper === 'POST') {
      const patient = requirePatient(payload.patientId)
      if (patient.status !== 'ACTIVE') {
        throw fail(409, 'FL210203', '患者主索引状态异常，不能挂号')
      }
      const slot = requireSlot(payload.slotId)
      if (slot.status !== 'PUBLISHED') {
        throw fail(409, 'FL210211', '号源未发布或已停诊')
      }
      if (slot.available <= 0) {
        throw fail(409, 'FL210211', '号源已满，请选择其他时段')
      }
      slot.available -= 1
      slot.bookedCount += 1
      slot.version += 1
      if (slot.available === 0) {
        slot.status = 'FULL'
      }
      const seq = nextSeq('registration')
      const queueNo = padNo(
        state.registrations.filter(item => item.visitDate === slot.slotDate).length + 1
      )
      const chargeSeq = nextSeq('charge')
      const charge = {
        chargeId: `chg_reg_${String(chargeSeq).padStart(3, '0')}`,
        chargeNo: nextNo('CHG', chargeSeq),
        visitId: '',
        patientId: patient.patientId,
        patientName: patient.name,
        totalAmount: slot.feeAmount,
        discountAmount: 0,
        insuranceAmount: 0,
        selfPayAmount: slot.feeAmount,
        paidAmount: 0,
        refundedAmount: 0,
        status: 'PENDING_PAYMENT',
        paymentMethod: '',
        invoiceStatus: 'NONE',
        lines: [
          {
            lineId: `chl_reg_${chargeSeq}`,
            itemId: slot.regType === 'EXPERT' ? 'mi_reg_expert' : 'mi_reg_normal',
            itemName: slot.regType === 'EXPERT' ? '专家门诊挂号费' : '普通门诊挂号费',
            quantity: 1,
            unitPrice: slot.feeAmount,
            amount: slot.feeAmount,
            insuranceCategory: slot.regType === 'EXPERT' ? 'B' : 'A',
            selfPayRatio: slot.regType === 'EXPERT' ? 0.3 : 0.1,
            status: 'PENDING'
          }
        ],
        version: 1
      }
      recalcCharge(charge)
      state.charges.unshift(charge)
      const registration = {
        registrationId: `reg_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`,
        registrationNo: nextNo('REG', seq),
        patientId: patient.patientId,
        patientName: patient.name,
        patientNo: patient.patientNo,
        slotId: slot.slotId,
        campusId: slot.campusId,
        departmentId: slot.departmentId,
        departmentName: slot.departmentName,
        doctorId: slot.doctorId,
        doctorName: slot.doctorName,
        visitDate: slot.slotDate,
        period: slot.period,
        queueNo,
        feeAmount: slot.feeAmount,
        chargeId: charge.chargeId,
        status: 'PENDING_PAYMENT',
        paymentStatus: 'UNPAID',
        version: 1
      }
      registration.status = 'REGISTERED'
      state.registrations.unshift(registration)
      return registration
    }

    if (pathname === '/api/cln/registrations' && upper === 'GET') {
      const rows = state.registrations
        .filter(item => (!query.patientId || item.patientId === query.patientId))
        .filter(item => (!query.departmentId || item.departmentId === query.departmentId))
        .filter(item => (!query.campusId || item.campusId === query.campusId))
        .filter(item => (!query.status || item.status === query.status))
        .filter(item => (!query.visitDate || item.visitDate === query.visitDate))
        .sort((left, right) => right.registrationNo.localeCompare(left.registrationNo))
      return pageOf(rows, query)
    }

    const registrationDetail = pathname.match(/^\/api\/cln\/registrations\/([^/]+)$/)
    if (registrationDetail && upper === 'GET') {
      return requireRegistration(registrationDetail[1])
    }

    const registrationCancel = pathname.match(/^\/api\/cln\/registrations\/([^/]+)\/cancel$/)
    if (registrationCancel && upper === 'POST') {
      const registration = requireRegistration(registrationCancel[1])
      if (!payload.reason) {
        throw fail(400, 'FL210101', '退号原因必填')
      }
      if (['CHECKED_IN', 'IN_VISIT'].includes(registration.status)) {
        throw fail(409, 'FL210210', '患者已签到，不能直接退号')
      }
      if (['CANCELLED', 'COMPLETED', 'NO_SHOW'].includes(registration.status)) {
        throw fail(409, 'FL210210', '挂号单已结束，不能退号')
      }
      const slot = state.slots.find(item => item.slotId === registration.slotId)
      if (slot) {
        slot.available = Math.min(slot.capacity, slot.available + 1)
        slot.bookedCount = Math.max(0, slot.bookedCount - 1)
        if (slot.status === 'FULL') {
          slot.status = 'PUBLISHED'
        }
      }
      const refundAmount =
        registration.paymentStatus === 'PAID' && payload.refundFee !== false
          ? registration.feeAmount
          : 0
      registration.status = 'CANCELLED'
      registration.paymentStatus = refundAmount ? 'REFUNDED' : 'UNPAID'
      registration.version += 1
      return {
        registrationId: registration.registrationId,
        status: registration.status,
        paymentStatus: registration.paymentStatus,
        refundAmount,
        slotReleased: Boolean(slot)
      }
    }

    const registrationCheckIn = pathname.match(
      /^\/api\/cln\/registrations\/([^/]+)\/check-in$/
    )
    if (registrationCheckIn && upper === 'POST') {
      const registration = requireRegistration(registrationCheckIn[1])
      if (registration.status !== 'REGISTERED') {
        throw fail(409, 'FL210203', '仅已挂号状态可签到')
      }
      if (registration.paymentStatus !== 'PAID') {
        throw fail(422, 'FL210601', '挂号费未支付，完成收费后方可签到')
      }
      const seq = nextSeq('visit')
      const visitId = `vis_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`
      const visit = {
        visitId,
        visitNo: nextNo('VIS', seq),
        patientId: registration.patientId,
        patientName: registration.patientName,
        patientNo: registration.patientNo,
        registrationId: registration.registrationId,
        departmentId: registration.departmentId,
        departmentName: registration.departmentName,
        doctorId: registration.doctorId,
        doctorName: registration.doctorName,
        visitType: 'OUTPATIENT',
        triageLevel: '',
        status: 'WAITING',
        startedAt: nowText(),
        version: 1
      }
      state.visits.unshift(visit)
      const ticket = {
        ticketId: `tkt_${String(nextSeq('ticket')).padStart(3, '0')}`,
        visitId,
        queueNo: registration.queueNo,
        priority: 0,
        status: 'WAITING',
        callCount: 0
      }
      state.tickets.push(ticket)
      registration.status = 'CHECKED_IN'
      registration.version += 1
      const waitingAhead = state.tickets.filter(
        item =>
          item.status === 'WAITING' &&
          item.ticketId !== ticket.ticketId &&
          state.visits.find(
            visitRow =>
              visitRow.visitId === item.visitId &&
              visitRow.departmentId === registration.departmentId
          )
      ).length
      return {
        visitId,
        visitNo: visit.visitNo,
        queueTicketId: ticket.ticketId,
        queueNo: ticket.queueNo,
        departmentName: registration.departmentName,
        doctorName: registration.doctorName,
        waitingAhead,
        status: 'WAITING'
      }
    }

    const registrationReassign = pathname.match(
      /^\/api\/cln\/registrations\/([^/]+)\/reassign$/
    )
    if (registrationReassign && upper === 'POST') {
      const registration = requireRegistration(registrationReassign[1])
      if (!payload.targetSlotId) {
        throw fail(400, 'FL210101', '目标号源必填')
      }
      if (!['REGISTERED', 'CHECKED_IN'].includes(registration.status)) {
        throw fail(409, 'FL210203', '当前挂号状态不可改约')
      }
      const target = requireSlot(payload.targetSlotId)
      if (target.status !== 'PUBLISHED' || target.available <= 0) {
        throw fail(409, 'FL210211', '目标号源不可用')
      }
      const previous = state.slots.find(item => item.slotId === registration.slotId)
      if (previous) {
        previous.available = Math.min(previous.capacity, previous.available + 1)
        previous.bookedCount = Math.max(0, previous.bookedCount - 1)
        if (previous.status === 'FULL') {
          previous.status = 'PUBLISHED'
        }
      }
      target.available -= 1
      target.bookedCount += 1
      if (target.available === 0) {
        target.status = 'FULL'
      }
      registration.slotId = target.slotId
      registration.campusId = target.campusId
      registration.departmentId = target.departmentId
      registration.departmentName = target.departmentName
      registration.doctorId = target.doctorId
      registration.doctorName = target.doctorName
      registration.visitDate = target.slotDate
      registration.period = target.period
      registration.feeAmount = target.feeAmount
      registration.version += 1
      return registration
    }

    /* ---------- 队列 ---------- */
    if (pathname === '/api/cln/queues' && upper === 'GET') {
      if (!query.departmentId) {
        throw fail(400, 'FL210101', '科室为必填查询条件')
      }
      const queueDate = query.queueDate || todayText()
      const visits = state.visits.filter(
        visit =>
          visit.departmentId === query.departmentId &&
          String(visit.startedAt || '').slice(0, 10) === queueDate
      )
      const rows = state.tickets
        .filter(ticket => visits.some(visit => visit.visitId === ticket.visitId))
        .filter(ticket => ticket.status !== 'VOID')
        .map(ticketView)
      return {
        departmentId: query.departmentId,
        departmentName:
          state.departments.find(item => item.departmentId === query.departmentId)?.name || '',
        queueDate,
        currentCalled: rows.filter(ticket => ['CALLED', 'SERVING'].includes(ticket.status)),
        waiting: rows
          .filter(ticket => ticket.status === 'WAITING')
          .sort((left, right) => right.priority - left.priority || left.queueNo.localeCompare(right.queueNo)),
        estimatedWaitMinutes: rows.filter(ticket => ticket.status === 'WAITING').length * 8
      }
    }

    const ticketAction = pathname.match(/^\/api\/cln\/queue-tickets\/([^/]+)\/(call|skip|complete)$/)
    if (ticketAction && upper === 'POST') {
      const [, ticketId, action] = ticketAction
      const ticket = state.tickets.find(item => item.ticketId === ticketId)
      if (!ticket) {
        throw fail(404, 'FL210404', '队列票不存在')
      }
      if (action === 'call') {
        if (!['WAITING', 'CALLED', 'SERVING'].includes(ticket.status)) {
          throw fail(409, 'FL210203', '当前队列状态不可叫号')
        }
        ticket.status = 'CALLED'
        ticket.callCount += 1
        ticket.calledAt = nowText()
      }
      if (action === 'skip') {
        if (!['WAITING', 'CALLED'].includes(ticket.status)) {
          throw fail(409, 'FL210203', '当前队列状态不可过号')
        }
        ticket.status = 'SKIPPED'
      }
      if (action === 'complete') {
        if (!['WAITING', 'CALLED', 'SERVING'].includes(ticket.status)) {
          throw fail(409, 'FL210203', '当前队列状态不可完成')
        }
        ticket.status = 'DONE'
      }
      return ticketView(ticket)
    }

    /* ---------- 就诊 ---------- */
    if (pathname === '/api/cln/visits' && upper === 'POST') {
      const registration = requireRegistration(payload.registrationId)
      if (!['REGISTERED', 'CHECKED_IN'].includes(registration.status)) {
        throw fail(409, 'FL210203', '当前挂号状态不可接诊')
      }
      const active = state.visits.find(
        visit =>
          visit.registrationId === registration.registrationId &&
          visit.status === 'IN_PROGRESS'
      )
      if (active) {
        throw fail(409, 'FL210203', '该挂号单已有进行中的就诊')
      }
      let visit = state.visits.find(
        visit =>
          visit.registrationId === registration.registrationId &&
          visit.status === 'WAITING'
      )
      if (!visit) {
        const seq = nextSeq('visit')
        visit = {
          visitId: `vis_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`,
          visitNo: nextNo('VIS', seq),
          patientId: registration.patientId,
          patientName: registration.patientName,
          patientNo: registration.patientNo,
          registrationId: registration.registrationId,
          departmentId: registration.departmentId,
          departmentName: registration.departmentName,
          doctorId: payload.doctorId || registration.doctorId,
          doctorName: registration.doctorName,
          visitType: 'OUTPATIENT',
          triageLevel: '',
          status: 'WAITING',
          startedAt: nowText(),
          version: 1
        }
        state.visits.unshift(visit)
      }
      visit.status = 'IN_PROGRESS'
      visit.startedAt = visit.startedAt || nowText()
      visit.version += 1
      registration.status = 'IN_VISIT'
      registration.version += 1
      const ticket = state.tickets.find(item => item.visitId === visit.visitId)
      if (ticket) {
        ticket.status = 'SERVING'
      }
      return visit
    }

    if (pathname === '/api/cln/visits' && upper === 'GET') {
      const rows = state.visits
        .filter(item => (!query.departmentId || item.departmentId === query.departmentId))
        .filter(item => (!query.doctorId || item.doctorId === query.doctorId))
        .filter(item => (!query.status || item.status === query.status))
        .filter(
          item =>
            !query.visitDate || String(item.startedAt || '').slice(0, 10) === query.visitDate
        )
        .filter(
          item =>
            !query.keyword ||
            item.patientName?.includes(query.keyword) ||
            item.visitNo?.includes(query.keyword)
        )
        .sort((left, right) => String(right.startedAt).localeCompare(String(left.startedAt)))
      return pageOf(rows, query)
    }

    const visitDetail = pathname.match(/^\/api\/cln\/visits\/([^/]+)$/)
    if (visitDetail && upper === 'GET') {
      return requireVisit(visitDetail[1])
    }

    const visitOrders = pathname.match(/^\/api\/cln\/visits\/([^/]+)\/orders$/)
    if (visitOrders && upper === 'GET') {
      requireVisit(visitOrders[1])
      return pageOf(
        state.orders.filter(item => item.visitId === visitOrders[1]),
        { page: 1, size: 100 }
      )
    }

    const visitEmr = pathname.match(/^\/api\/cln\/visits\/([^/]+)\/emr-documents$/)
    if (visitEmr && upper === 'GET') {
      requireVisit(visitEmr[1])
      return pageOf(
        state.emrDocuments.filter(item => item.visitId === visitEmr[1]),
        { page: 1, size: 100 }
      )
    }

    const visitFinish = pathname.match(/^\/api\/cln\/visits\/([^/]+)\/finish$/)
    if (visitFinish && upper === 'POST') {
      const visit = requireVisit(visitFinish[1])
      if (visit.status === 'FINISHED') {
        throw fail(409, 'FL210203', '就诊已结束')
      }
      const orders = state.orders.filter(item => item.visitId === visit.visitId)
      if (orders.some(item => item.status === 'DRAFT')) {
        throw fail(422, 'FL210601', '存在未提交医嘱，不能结束就诊')
      }
      const documents = state.emrDocuments.filter(item => item.visitId === visit.visitId)
      if (!documents.length) {
        throw fail(422, 'FL210601', '门诊病历未完成，不能结束就诊')
      }
      if (documents.some(item => item.status === 'DRAFT')) {
        throw fail(422, 'FL210601', '门诊病历未签名，不能结束就诊')
      }
      if (!orders.some(item => ['SUBMITTED', 'EXECUTING', 'EXECUTED'].includes(item.status))) {
        throw fail(422, 'FL210601', '未提交任何医嘱，不能结束就诊')
      }
      let charge = chargeForVisit(visit.visitId)
      if (!charge) {
        orders
          .filter(item => ['SUBMITTED', 'EXECUTING', 'EXECUTED'].includes(item.status))
          .forEach(addOrderChargeLine)
        charge = chargeForVisit(visit.visitId)
      }
      visit.status = 'FINISHED'
      visit.finishedAt = nowText()
      visit.chargeId = charge?.chargeId || ''
      visit.version += 1
      const registration = state.registrations.find(
        item => item.registrationId === visit.registrationId
      )
      if (registration) {
        registration.status = 'COMPLETED'
        registration.version += 1
      }
      const ticket = state.tickets.find(item => item.visitId === visit.visitId)
      if (ticket) {
        ticket.status = 'DONE'
      }
      return {
        visitId: visit.visitId,
        status: visit.status,
        finishedAt: visit.finishedAt,
        charge: { chargeId: charge?.chargeId || null, status: charge ? 'GENERATED' : 'PENDING' }
      }
    }

    const visitTriage = pathname.match(/^\/api\/cln\/visits\/([^/]+)\/triage$/)
    if (visitTriage && upper === 'POST') {
      const visit = requireVisit(visitTriage[1])
      if (!payload.triageLevel) {
        throw fail(400, 'FL210101', '分诊级别必填')
      }
      const record = {
        recordId: `tri_${Date.now().toString(36)}`,
        visitId: visit.visitId,
        ...payload,
        recordedAt: nowText()
      }
      state.triageRecords.unshift(record)
      visit.triageLevel = payload.triageLevel
      visit.version += 1
      return record
    }

    const visitTransfer = pathname.match(/^\/api\/cln\/visits\/([^/]+)\/transfer$/)
    if (visitTransfer && upper === 'POST') {
      const visit = requireVisit(visitTransfer[1])
      if (!payload.toDepartmentId || !payload.reason) {
        throw fail(400, 'FL210101', '目标科室与转诊原因必填')
      }
      const department = state.departments.find(
        item => item.departmentId === payload.toDepartmentId
      )
      if (!department) {
        throw fail(404, 'FL210404', '目标科室不存在')
      }
      visit.departmentId = department.departmentId
      visit.departmentName = department.name
      if (payload.toDoctorId) {
        visit.doctorId = payload.toDoctorId
        visit.doctorName =
          state.doctors.find(item => item.doctorId === payload.toDoctorId)?.name ||
          payload.toDoctorId
      }
      visit.status = 'TRANSFERRED'
      visit.finishedAt = nowText()
      visit.version += 1
      return visit
    }

    /* ---------- 医嘱 ---------- */
    if (pathname === '/api/cln/orders' && upper === 'POST') {
      const visit = requireVisit(payload.visitId)
      if (visit.status !== 'IN_PROGRESS') {
        throw fail(409, 'FL210203', '仅就诊中的患者可开医嘱')
      }
      if (!Array.isArray(payload.orders) || !payload.orders.length) {
        throw fail(400, 'FL210101', '至少需要一条医嘱')
      }
      const created = []
      const rejected = []
      payload.orders.forEach((line, index) => {
        const item = state.medicalItems.find(row => row.itemId === line.chargeItemId)
        if (!item) {
          rejected.push({ index, code: 'FL210101', message: '收费项目不存在或已停用' })
          return
        }
        const seq = nextSeq('order')
        const order = {
          orderId: `ord_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`,
          orderNo: nextNo('ORD', seq),
          visitId: visit.visitId,
          orderType: line.orderType || 'LAB',
          chargeItemId: item.itemId,
          itemName: item.itemName,
          spec: item.spec || line.spec || '',
          unit: item.unit || line.unit || '',
          quantity: Number(line.quantity) || 1,
          amount: round2(item.currentPrice * (Number(line.quantity) || 1)),
          priority: line.priority || 'ROUTINE',
          dosage: line.dosage,
          dosageUnit: line.dosageUnit || '',
          frequency: line.frequency || '',
          route: line.route || '',
          days: line.days,
          clinicalNote: line.clinicalNote || '',
          insuranceCategory: item.insuranceCategory,
          status: 'DRAFT',
          revision: 1
        }
        state.orders.push(order)
        created.push(order)
      })
      if (!created.length) {
        throw fail(400, 'FL210101', '医嘱全部被拒绝，请检查收费项目')
      }
      visit.orderCount = state.orders.filter(item => item.visitId === visit.visitId).length
      return { visitId: visit.visitId, created, rejected }
    }

    const orderAction = pathname.match(/^\/api\/cln\/orders\/([^/]+)\/(submit|cancel|execute|stop)$/)
    if (orderAction && upper === 'POST') {
      const order = requireOrder(orderAction[1])
      const action = orderAction[2]
      if (action === 'submit') {
        if (order.status !== 'DRAFT') {
          throw fail(409, 'FL210203', '医嘱不是草稿状态，不能提交')
        }
        order.status = 'SUBMITTED'
        addOrderChargeLine(order)
      }
      if (action === 'cancel') {
        if (!['DRAFT', 'SUBMITTED'].includes(order.status)) {
          throw fail(409, 'FL210203', '当前医嘱状态不可作废')
        }
        if (!payload.reason) {
          throw fail(400, 'FL210101', '作废原因必填')
        }
        order.status = 'CANCELLED'
        const charge = chargeForVisit(order.visitId)
        if (charge) {
          charge.lines = charge.lines.filter(line => line.sourceOrderId !== order.orderId)
          recalcCharge(charge)
        }
      }
      if (action === 'execute') {
        if (!['SUBMITTED', 'EXECUTING'].includes(order.status)) {
          throw fail(409, 'FL210203', '当前医嘱状态不可执行')
        }
        order.status = 'EXECUTED'
      }
      if (action === 'stop') {
        if (!['SUBMITTED', 'EXECUTING'].includes(order.status)) {
          throw fail(409, 'FL210203', '当前医嘱状态不可停嘱')
        }
        if (!payload.reason) {
          throw fail(400, 'FL210101', '停嘱原因必填')
        }
        order.status = 'STOPPED'
      }
      order.revision += 1
      return order
    }

    /* ---------- 病历 ---------- */
    if (pathname === '/api/cln/emr/documents' && upper === 'POST') {
      const visit = requireVisit(payload.visitId)
      if (state.emrDocuments.some(item => item.visitId === visit.visitId && item.status === 'DRAFT')) {
        throw fail(409, 'FL210203', '该就诊已存在病历草稿，请直接编辑')
      }
      const seq = nextSeq('emr')
      const document = {
        documentId: `emr_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`,
        visitId: visit.visitId,
        patientId: visit.patientId,
        templateId: payload.templateId || '',
        chiefComplaint: payload.chiefComplaint || '',
        presentIllness: payload.presentIllness || '',
        diagnosis: Array.isArray(payload.diagnosis) ? payload.diagnosis : [],
        status: 'DRAFT',
        revision: 1,
        updatedAt: nowText()
      }
      state.emrDocuments.unshift(document)
      return document
    }

    const emrDetail = pathname.match(/^\/api\/cln\/emr\/documents\/([^/]+)$/)
    if (emrDetail && upper === 'GET') {
      return requireEmr(emrDetail[1])
    }
    if (emrDetail && upper === 'PUT') {
      const document = requireEmr(emrDetail[1])
      if (document.status !== 'DRAFT') {
        throw fail(409, 'FL210203', '病历已签名，不能直接保存')
      }
      ;['chiefComplaint', 'presentIllness', 'diagnosis'].forEach(key => {
        if (payload[key] !== undefined) {
          document[key] = payload[key]
        }
      })
      document.revision += 1
      document.updatedAt = nowText()
      return document
    }

    const emrSign = pathname.match(/^\/api\/cln\/emr\/documents\/([^/]+)\/sign$/)
    if (emrSign && upper === 'POST') {
      const document = requireEmr(emrSign[1])
      if (document.status !== 'DRAFT') {
        throw fail(409, 'FL210203', '病历已签名，不可重复签名')
      }
      if (payload.confirm === false) {
        throw fail(422, 'FL210601', '签名需二次确认')
      }
      document.status = 'SIGNED'
      document.signedAt = nowText()
      document.signatureHash = `sha256:demo-${document.documentId}-${Date.now().toString(36)}`
      document.revision += 1
      return document
    }

    const emrAmend = pathname.match(/^\/api\/cln\/emr\/documents\/([^/]+)\/amend$/)
    if (emrAmend && upper === 'POST') {
      const document = requireEmr(emrAmend[1])
      if (!['SIGNED', 'AMENDED'].includes(document.status)) {
        throw fail(409, 'FL210203', '仅已签名病历可修订')
      }
      if (!payload.reason || !payload.changes) {
        throw fail(400, 'FL210101', '修订原因与修订内容必填')
      }
      document.history = document.history || []
      document.history.push({
        revision: document.revision,
        chiefComplaint: document.chiefComplaint,
        presentIllness: document.presentIllness,
        diagnosis: document.diagnosis,
        signedAt: document.signedAt,
        reason: payload.reason
      })
      Object.entries(payload.changes).forEach(([key, value]) => {
        if (['chiefComplaint', 'presentIllness', 'diagnosis'].includes(key)) {
          document[key] = value
        }
      })
      document.status = 'AMENDED'
      document.revision += 1
      document.signedAt = nowText()
      document.signatureHash = `sha256:demo-amend-${document.documentId}-${Date.now().toString(36)}`
      return document
    }

    if (pathname === '/api/cln/emr/templates' && upper === 'GET') {
      return [
        {
          templateId: 'tpl_common',
          name: '内科门诊通用模板',
          departmentId: 'd_int',
          chiefComplaint: '发热、咳嗽 ___ 天',
          presentIllness: '患者 ___ 天前出现发热，最高体温 ___℃，伴咳嗽、咽痛。',
          diagnosis: [{ icdCode: 'J06.900', icdName: '急性上呼吸道感染', type: 'PRIMARY', certainty: 'CONFIRMED' }]
        },
        {
          templateId: 'tpl_ped',
          name: '儿科门诊模板',
          departmentId: 'd_ped',
          chiefComplaint: '咳嗽 ___ 天',
          presentIllness: '患儿 ___ 天前出现咳嗽，无发热，精神可。',
          diagnosis: [{ icdCode: 'J20.900', icdName: '急性支气管炎', type: 'PRIMARY', certainty: 'CONFIRMED' }]
        }
      ]
    }

    /* ---------- LIS / PACS ---------- */
    if (pathname === '/api/cln/lis/results' && upper === 'POST') {
      if (!payload.specimenNo || !payload.resultNo || !payload.patientId) {
        throw fail(400, 'FL210101', '标本号、结果号与患者为必填项')
      }
      const duplicated = state.lisResults.some(item => item.resultNo === payload.resultNo)
      if (duplicated) {
        return { accepted: true, resultId: '', orderStatus: 'EXECUTED', duplicated: true }
      }
      requirePatient(payload.patientId)
      const result = {
        resultId: `lrs_${Date.now().toString(36)}`,
        specimenNo: payload.specimenNo,
        resultNo: payload.resultNo,
        patientId: payload.patientId,
        patientName: state.patients.find(item => item.patientId === payload.patientId)?.name || '',
        visitId: payload.visitId || '',
        orderId: payload.orderId || '',
        reportedAt: payload.reportedAt || nowText(),
        criticalFlag: Boolean(payload.criticalFlag),
        items: Array.isArray(payload.items) ? payload.items : []
      }
      state.lisResults.unshift(result)
      const order = state.orders.find(item => item.orderId === payload.orderId)
      if (order) {
        order.status = 'EXECUTED'
      }
      return { accepted: true, resultId: result.resultId, orderStatus: 'EXECUTED', duplicated: false }
    }

    if (pathname === '/api/cln/lis/results' && upper === 'GET') {
      const rows = state.lisResults
        .filter(item => (!query.patientId || item.patientId === query.patientId))
        .filter(item => (!query.visitId || item.visitId === query.visitId))
        .sort((left, right) => String(right.reportedAt).localeCompare(String(left.reportedAt)))
      return pageOf(rows, query)
    }

    if (pathname === '/api/cln/pacs/reports' && upper === 'POST') {
      if (!payload.studyInstanceUid || !payload.reportVersion) {
        throw fail(400, 'FL210101', '检查号与报告版本为必填项')
      }
      const existing = state.pacsReports.find(
        item =>
          item.studyInstanceUid === payload.studyInstanceUid &&
          item.reportVersion === Number(payload.reportVersion)
      )
      if (existing) {
        return { accepted: true, resultId: existing.reportId, orderStatus: 'EXECUTED', duplicated: true }
      }
      const report = {
        reportId: `pacs_${Date.now().toString(36)}`,
        studyInstanceUid: payload.studyInstanceUid,
        patientId: payload.visitId
          ? state.visits.find(item => item.visitId === payload.visitId)?.patientId || ''
          : '',
        patientName: payload.visitId
          ? state.visits.find(item => item.visitId === payload.visitId)?.patientName || ''
          : '',
        visitId: payload.visitId || '',
        orderId: payload.orderId || '',
        modality: payload.modality || '',
        reportVersion: Number(payload.reportVersion),
        conclusion: payload.conclusion || '',
        reportUrl: payload.reportUrl || '',
        releasedAt: payload.releasedAt || nowText()
      }
      state.pacsReports.unshift(report)
      const order = state.orders.find(item => item.orderId === payload.orderId)
      if (order) {
        order.status = 'EXECUTED'
      }
      return { accepted: true, resultId: report.reportId, orderStatus: 'EXECUTED', duplicated: false }
    }

    if (pathname === '/api/cln/pacs/reports' && upper === 'GET') {
      const rows = state.pacsReports
        .filter(item => !query.patientId || item.patientId === query.patientId)
        .filter(item => !query.visitId || item.visitId === query.visitId)
        .sort((left, right) => String(right.releasedAt).localeCompare(String(left.releasedAt)))
      return pageOf(rows, query)
    }

    /* ---------- 收费项目与价表 ---------- */
    if (pathname === '/api/fin/medical/items' && upper === 'GET') {
      const keyword = query.keyword || ''
      const rows = state.medicalItems
        .filter(item => !query.category || item.category === query.category)
        .filter(item => !query.status || item.status === query.status)
        .filter(
          item =>
            !keyword || item.itemName.includes(keyword) || item.itemCode.includes(keyword)
        )
      return pageOf(rows, query)
    }

    if (pathname === '/api/fin/medical/items' && upper === 'POST') {
      const required = ['itemCode', 'itemName', 'category', 'insuranceCategory']
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL240101', `收费项目必填项缺失：${missing.join('、')}`)
      }
      if (state.medicalItems.some(item => item.itemCode === payload.itemCode)) {
        throw fail(409, 'FL240203', '收费项目编码已存在')
      }
      const item = {
        itemId: `mi_${Date.now().toString(36)}`,
        itemCode: payload.itemCode,
        itemName: payload.itemName,
        category: payload.category,
        spec: payload.spec || '',
        unit: payload.unit || '',
        currentPrice: Number(payload.currentPrice) || 0,
        insuranceCategory: payload.insuranceCategory,
        taxRate: Number(payload.taxRate) || 0,
        status: payload.status || 'ACTIVE'
      }
      state.medicalItems.push(item)
      return item
    }

    const itemDetail = pathname.match(/^\/api\/fin\/medical\/items\/([^/]+)$/)
    if (itemDetail && upper === 'PUT') {
      const item = requireItem(itemDetail[1])
      Object.entries(payload).forEach(([key, value]) => {
        if (key !== 'itemId') {
          item[key] = value
        }
      })
      return item
    }

    const itemPrice = pathname.match(/^\/api\/fin\/medical\/items\/([^/]+)\/prices$/)
    if (itemPrice && upper === 'POST') {
      const item = requireItem(itemPrice[1])
      if (payload.price === undefined || !payload.effectiveFrom) {
        throw fail(400, 'FL240101', '价格与生效日期必填')
      }
      item.currentPrice = Number(payload.price)
      item.priceHistory = item.priceHistory || []
      item.priceHistory.push({
        price: Number(payload.price),
        effectiveFrom: payload.effectiveFrom,
        createdAt: nowText()
      })
      return {
        itemId: item.itemId,
        price: item.currentPrice,
        effectiveFrom: payload.effectiveFrom,
        version: item.priceHistory.length
      }
    }

    const itemMapping = pathname.match(
      /^\/api\/fin\/medical\/items\/([^/]+)\/insurance-mapping$/
    )
    if (itemMapping && upper === 'POST') {
      const item = requireItem(itemMapping[1])
      const required = ['regionCode', 'policyVersion', 'insuranceCode', 'grade']
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL240101', `映射必填项缺失：${missing.join('、')}`)
      }
      item.insuranceMapping = {
        regionCode: payload.regionCode,
        policyVersion: payload.policyVersion,
        insuranceCode: payload.insuranceCode,
        grade: payload.grade
      }
      return { itemId: item.itemId, ...item.insuranceMapping }
    }

    /* ---------- 收费单 ---------- */
    if (pathname === '/api/fin/medical/charges' && upper === 'GET') {
      const keyword = query.keyword || ''
      const rows = state.charges
        .filter(item => !query.status || item.status === query.status)
        .filter(item => !query.visitId || item.visitId === query.visitId)
        .filter(item => !query.patientId || item.patientId === query.patientId)
        .filter(
          item =>
            !keyword ||
            item.chargeNo.includes(keyword) ||
            (item.patientName || '').includes(keyword)
        )
        .sort((left, right) => right.chargeNo.localeCompare(left.chargeNo))
      return pageOf(rows, query)
    }

    if (pathname === '/api/fin/medical/charges' && upper === 'POST') {
      const lines = Array.isArray(payload.lines) ? payload.lines : []
      if (!lines.length) {
        throw fail(400, 'FL240101', '收费明细不能为空')
      }
      const visit = payload.visitId ? requireVisit(payload.visitId) : null
      const patient = payload.patientId ? requirePatient(payload.patientId) : null
      if (!visit && !patient) {
        throw fail(400, 'FL240101', '就诊或患者至少填写一项')
      }
      const chargeLines = lines.map((line, index) => {
        const item = requireItem(line.itemId)
        const quantity = Number(line.quantity) || 1
        return {
          lineId: `chl_${Date.now().toString(36)}${index}`,
          itemId: item.itemId,
          itemName: item.itemName,
          quantity,
          unitPrice: item.currentPrice,
          amount: round2(item.currentPrice * quantity),
          insuranceCategory: item.insuranceCategory,
          selfPayRatio:
            { A: 0.1, B: 0.3, C: 0.5, SELF: 1 }[item.insuranceCategory] ?? 1,
          status: 'PENDING'
        }
      })
      const seq = nextSeq('charge')
      const charge = {
        chargeId: `chg_${String(seq).padStart(3, '0')}_${Date.now().toString(36).slice(-4)}`,
        chargeNo: nextNo('CHG', seq),
        visitId: visit?.visitId || '',
        patientId: visit?.patientId || patient.patientId,
        patientName: visit?.patientName || patient.name,
        totalAmount: 0,
        discountAmount: 0,
        insuranceAmount: 0,
        selfPayAmount: 0,
        paidAmount: 0,
        refundedAmount: 0,
        status: 'DRAFT',
        paymentMethod: '',
        invoiceStatus: 'NONE',
        lines: chargeLines,
        version: 1
      }
      recalcCharge(charge)
      state.charges.unshift(charge)
      return charge
    }

    const chargeDetail = pathname.match(/^\/api\/fin\/medical\/charges\/([^/]+)$/)
    if (chargeDetail && upper === 'GET') {
      return requireCharge(chargeDetail[1])
    }

    const chargePreview = pathname.match(/^\/api\/fin\/medical\/charges\/([^/]+)\/preview$/)
    if (chargePreview && upper === 'POST') {
      const charge = requireCharge(chargePreview[1])
      if (!['DRAFT', 'PENDING_PAYMENT'].includes(charge.status)) {
        throw fail(409, 'FL240203', '当前收费单状态不可试算')
      }
      recalcCharge(charge)
      const patient = state.patients.find(item => item.patientId === charge.patientId)
      const ratio = insuranceRatio(patient?.insuranceType)
      const personalAccountAmount =
        patient?.insuranceType === 'SELF_PAY' ? 0 : round2(charge.selfPayAmount * 0.2)
      return {
        chargeId: charge.chargeId,
        totalAmount: charge.totalAmount,
        insuranceAmount: charge.insuranceAmount,
        selfPayAmount: charge.selfPayAmount,
        personalAccountAmount,
        roundingAdjustment: 0,
        lines: charge.lines,
        reimburseRatio: ratio
      }
    }

    const chargePay = pathname.match(/^\/api\/fin\/medical\/charges\/([^/]+)\/pay$/)
    if (chargePay && upper === 'POST') {
      const charge = requireCharge(chargePay[1])
      if (!['DRAFT', 'PENDING_PAYMENT'].includes(charge.status)) {
        throw fail(409, 'FL240203', '收费单已收款或已作废')
      }
      if (!Array.isArray(payload.payments) || !payload.payments.length) {
        throw fail(400, 'FL240101', '支付方式与金额必填')
      }
      const paid = round2(
        payload.payments.reduce((sum, item) => sum + Number(item.amount || 0), 0)
      )
      if (paid <= 0) {
        throw fail(400, 'FL240101', '支付金额必须大于 0')
      }
      if (paid + 0.001 < charge.selfPayAmount) {
        throw fail(422, 'FL240601', `支付金额不足，应收 ${charge.selfPayAmount.toFixed(2)} 元`)
      }
      charge.status = 'PAID'
      charge.paidAmount = paid
      charge.paymentMethod = payload.payments.map(item => item.method).join('+')
      charge.version += 1
      if (payload.invoiceRequested) {
        charge.invoiceStatus = 'ISSUED'
        charge.invoiceNo = nextNo('INV', nextSeq('charge'))
      }
      const registration = state.registrations.find(item => item.chargeId === charge.chargeId)
      if (registration) {
        registration.paymentStatus = 'PAID'
        registration.version += 1
      }
      return {
        chargeId: charge.chargeId,
        chargeNo: charge.chargeNo,
        status: charge.status,
        totalAmount: charge.totalAmount,
        paidAmount: charge.paidAmount,
        insuranceAmount: charge.insuranceAmount,
        selfPayAmount: charge.selfPayAmount,
        invoice: {
          status: charge.invoiceStatus,
          invoiceNo: charge.invoiceNo || ''
        },
        paidAt: nowText(),
        changeAmount: round2(paid - charge.selfPayAmount)
      }
    }

    const chargeRefunds = pathname.match(/^\/api\/fin\/medical\/charges\/([^/]+)\/refunds$/)
    if (chargeRefunds && upper === 'POST') {
      const charge = requireCharge(chargeRefunds[1])
      if (!['PAID', 'PARTIALLY_REFUNDED'].includes(charge.status)) {
        throw fail(409, 'FL240203', '仅已收费单据可退费')
      }
      const amount = round2(payload.amount)
      if (amount <= 0 || !payload.reason) {
        throw fail(400, 'FL240101', '退费金额与原因必填')
      }
      if (amount > round2(charge.paidAmount - charge.refundedAmount)) {
        throw fail(422, 'FL240601', '退费金额超过可退余额')
      }
      const refund = {
        refundId: `rfd_${String(nextSeq('refund')).padStart(3, '0')}`,
        refundNo: nextNo('RFD', nextSeq('refund')),
        chargeId: charge.chargeId,
        amount,
        reason: payload.reason,
        refundMethod: payload.refundMethod || 'ORIGINAL',
        status: 'PENDING_APPROVAL',
        createdAt: nowText()
      }
      state.refunds.unshift(refund)
      return refund
    }

    if (pathname === '/api/fin/medical/refunds' && upper === 'GET') {
      const rows = state.refunds
        .filter(item => !query.chargeId || item.chargeId === query.chargeId)
        .filter(item => !query.status || item.status === query.status)
      return pageOf(rows, query)
    }

    const refundApprove = pathname.match(/^\/api\/fin\/medical\/refunds\/([^/]+)\/approve$/)
    if (refundApprove && upper === 'POST') {
      const refund = state.refunds.find(item => item.refundId === refundApprove[1])
      if (!refund) {
        throw fail(404, 'FL240404', '退费单不存在')
      }
      if (refund.status !== 'PENDING_APPROVAL') {
        throw fail(409, 'FL240203', '退费单已处理')
      }
      if (payload.approved) {
        refund.status = 'REFUNDED'
        const charge = requireCharge(refund.chargeId)
        charge.refundedAmount = round2(charge.refundedAmount + refund.amount)
        charge.status =
          charge.refundedAmount >= charge.paidAmount ? 'REFUNDED' : 'PARTIALLY_REFUNDED'
        charge.lines.forEach(line => {
          if (charge.status === 'REFUNDED') {
            line.status = 'REFUNDED'
          }
        })
      } else {
        refund.status = 'REJECTED'
      }
      refund.comment = payload.comment || ''
      return refund
    }

    const chargeCancel = pathname.match(/^\/api\/fin\/medical\/charges\/([^/]+)\/cancel$/)
    if (chargeCancel && upper === 'POST') {
      const charge = requireCharge(chargeCancel[1])
      if (!['DRAFT', 'PENDING_PAYMENT'].includes(charge.status)) {
        throw fail(409, 'FL240203', '已收款收费单不可作废')
      }
      if (!payload.reason) {
        throw fail(400, 'FL240101', '作废原因必填')
      }
      charge.status = 'CANCELLED'
      charge.lines.forEach(line => {
        line.status = 'VOID'
      })
      charge.version += 1
      return charge
    }

    const chargeInvoice = pathname.match(/^\/api\/fin\/medical\/charges\/([^/]+)\/invoice$/)
    if (chargeInvoice && upper === 'POST') {
      const charge = requireCharge(chargeInvoice[1])
      if (charge.status !== 'PAID') {
        throw fail(409, 'FL240203', '仅已收费单据可开票')
      }
      charge.invoiceStatus = 'ISSUED'
      charge.invoiceNo = charge.invoiceNo || nextNo('INV', nextSeq('charge'))
      return {
        chargeId: charge.chargeId,
        invoiceStatus: charge.invoiceStatus,
        invoiceNo: charge.invoiceNo,
        invoiceType: payload.invoiceType || 'ELECTRONIC'
      }
    }

    if (pathname === '/api/fin/medical/charges/draft-lines' && upper === 'POST') {
      const visit = requireVisit(payload.visitId)
      const orderIds = Array.isArray(payload.orderIds) ? payload.orderIds : []
      const orders = state.orders.filter(
        order => order.visitId === visit.visitId && orderIds.includes(order.orderId)
      )
      if (!orders.length) {
        throw fail(400, 'FL240101', '未找到可生成费用的医嘱')
      }
      orders.forEach(addOrderChargeLine)
      return chargeForVisit(visit.visitId)
    }

    if (pathname === '/api/fin/medical/day-closes' && upper === 'POST') {
      if (!payload.closeDate || !payload.cashierId) {
        throw fail(400, 'FL240101', '日结日期与收费员必填')
      }
      const charges = state.charges.filter(item => item.status === 'PAID')
      const cash = round2(
        charges
          .filter(item => item.paymentMethod.includes('CASH'))
          .reduce((sum, item) => sum + item.paidAmount, 0)
      )
      const electronic = round2(
        charges
          .filter(item => !item.paymentMethod.includes('CASH'))
          .reduce((sum, item) => sum + item.paidAmount, 0)
      )
      const refundAmount = round2(
        state.refunds
          .filter(item => item.status === 'REFUNDED')
          .reduce((sum, item) => sum + item.amount, 0)
      )
      const dayClose = {
        dayCloseId: `dc_${String(nextSeq('dayClose')).padStart(3, '0')}`,
        closeNo: nextNo('DAY', nextSeq('dayClose')),
        campusId: charges[0]?.campusId || '',
        cashierId: payload.cashierId,
        cashierName: payload.cashierId,
        closeDate: payload.closeDate,
        chargeCount: charges.length,
        totalAmount: round2(charges.reduce((sum, item) => sum + item.paidAmount, 0)),
        cashAmount: cash,
        electronicAmount: electronic,
        refundAmount,
        differenceAmount: 0,
        status: 'OPEN'
      }
      state.dayCloses.unshift(dayClose)
      return dayClose
    }

    if (pathname === '/api/fin/medical/day-closes' && upper === 'GET') {
      const rows = state.dayCloses
        .filter(item => !query.closeDate || item.closeDate === query.closeDate)
        .filter(item => !query.cashierId || item.cashierId === query.cashierId)
      return pageOf(rows, query)
    }

    const dayCloseDetail = pathname.match(/^\/api\/fin\/medical\/day-closes\/([^/]+)$/)
    if (dayCloseDetail && upper === 'GET') {
      const row = state.dayCloses.find(item => item.dayCloseId === dayCloseDetail[1])
      if (!row) {
        throw fail(404, 'FL240404', '日结单不存在')
      }
      return row
    }

    /* ---------- 医保结算 ---------- */
    if (pathname === '/api/fin/medical/settlements/preview' && upper === 'POST') {
      const required = ['visitId', 'chargeId', 'regionCode']
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL240101', `预结算必填项缺失：${missing.join('、')}`)
      }
      const charge = requireCharge(payload.chargeId)
      const patient = requirePatient(charge.patientId)
      const ratio = insuranceRatio(patient.insuranceType)
      const total = charge.totalAmount
      const fund = round2(total * ratio)
      const account = round2(patient.insuranceType === 'SELF_PAY' ? 0 : charge.selfPayAmount * 0.2)
      const selfPay = round2(Math.max(0, total - fund - account))
      return {
        preview: true,
        totalAmount: total,
        fundAmount: fund,
        accountAmount: account,
        selfPayAmount: selfPay,
        selfFundAmount: 0,
        deductibleAmount: round2(total * 0.05),
        reimburseRatio: total ? round2(fund / total) : 0,
        source: 'LOCAL_RULE',
        lines: charge.lines.map(line => ({
          chargeLineId: line.lineId,
          insuranceCode: line.itemId,
          grade: line.insuranceCategory,
          amount: line.amount,
          fundAmount: round2(line.amount * ratio),
          selfPayAmount: round2(line.amount * (1 - ratio)),
          selfFundAmount: 0,
          rejectReason: ''
        }))
      }
    }

    if (pathname === '/api/fin/medical/settlements' && upper === 'POST') {
      const required = ['chargeId', 'visitId', 'regionCode']
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL240101', `结算必填项缺失：${missing.join('、')}`)
      }
      const charge = requireCharge(payload.chargeId)
      const patient = requirePatient(charge.patientId)
      const ratio = insuranceRatio(patient.insuranceType)
      const total = charge.totalAmount
      const fund = round2(total * ratio)
      const account = round2(patient.insuranceType === 'SELF_PAY' ? 0 : charge.selfPayAmount * 0.2)
      const seq = nextSeq('settlement')
      const settlement = {
        settlementId: `stl_${String(seq).padStart(3, '0')}`,
        settlementNo: nextNo('STL', seq),
        visitId: payload.visitId,
        chargeId: charge.chargeId,
        fundAmount: fund,
        accountAmount: account,
        selfPayAmount: round2(Math.max(0, total - fund - account)),
        selfFundAmount: 0,
        policyVersion: payload.policyVersion || '2026.1',
        platformSerial: '',
        status: 'DRAFT',
        settledAt: '',
        regionCode: payload.regionCode,
        revision: 1
      }
      state.settlements.unshift(settlement)
      return settlement
    }

    const settlementConfirm = pathname.match(
      /^\/api\/fin\/medical\/settlements\/([^/]+)\/confirm$/
    )
    if (settlementConfirm && upper === 'POST') {
      const settlement = requireSettlement(settlementConfirm[1])
      if (settlement.status !== 'DRAFT') {
        throw fail(409, 'FL240203', '结算单不是草稿状态')
      }
      settlement.status = 'CONFIRMED'
      settlement.platformSerial = nextNo('PLT', nextSeq('settlement'))
      settlement.settledAt = nowText()
      settlement.revision += 1
      return settlement
    }

    const settlementVoid = pathname.match(/^\/api\/fin\/medical\/settlements\/([^/]+)\/void$/)
    if (settlementVoid && upper === 'POST') {
      const settlement = requireSettlement(settlementVoid[1])
      if (!['DRAFT', 'CONFIRMED'].includes(settlement.status)) {
        throw fail(409, 'FL240203', '当前结算单不可撤销')
      }
      if (!payload.reason) {
        throw fail(400, 'FL240101', '撤销原因必填')
      }
      settlement.status = 'VOIDED'
      settlement.revision += 1
      return settlement
    }

    const settlementDetail = pathname.match(/^\/api\/fin\/medical\/settlements\/([^/]+)$/)
    if (settlementDetail && upper === 'GET') {
      return requireSettlement(settlementDetail[1])
    }

    if (pathname === '/api/fin/medical/settlements' && upper === 'GET') {
      const rows = state.settlements
        .filter(item => !query.status || item.status === query.status)
        .filter(item => !query.visitId || item.visitId === query.visitId)
        .filter(item => !query.chargeId || item.chargeId === query.chargeId)
      return pageOf(rows, query)
    }

    /* ---------- 医保申报与对账 ---------- */
    if (pathname === '/api/fin/medical/claims' && upper === 'POST') {
      const required = ['periodStart', 'periodEnd', 'regionCode']
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL240101', `申报必填项缺失：${missing.join('、')}`)
      }
      const included = state.settlements.filter(item => {
        if (Array.isArray(payload.settlementIds) && payload.settlementIds.length) {
          return payload.settlementIds.includes(item.settlementId)
        }
        return (
          item.status === 'CONFIRMED' &&
          String(item.settledAt || '').slice(0, 10) >= payload.periodStart &&
          String(item.settledAt || '').slice(0, 10) <= payload.periodEnd
        )
      })
      if (!included.length) {
        throw fail(422, 'FL240601', '所选期间没有可申报的已结算单据')
      }
      const seq = nextSeq('claim')
      const claim = {
        claimId: `clm_${String(seq).padStart(3, '0')}`,
        claimNo: nextNo('CLM', seq),
        settlementCount: included.length,
        totalAmount: round2(included.reduce((sum, item) => sum + item.fundAmount + item.selfPayAmount, 0)),
        fundAmount: round2(included.reduce((sum, item) => sum + item.fundAmount, 0)),
        status: 'DRAFT',
        platformBatchNo: '',
        submittedAt: '',
        rejectReason: '',
        periodStart: payload.periodStart,
        periodEnd: payload.periodEnd,
        regionCode: payload.regionCode,
        settlementIds: included.map(item => item.settlementId)
      }
      state.claims.unshift(claim)
      return claim
    }

    if (pathname === '/api/fin/medical/claims' && upper === 'GET') {
      const rows = state.claims.filter(item => !query.status || item.status === query.status)
      return pageOf(rows, query)
    }

    const claimSubmit = pathname.match(/^\/api\/fin\/medical\/claims\/([^/]+)\/submit$/)
    if (claimSubmit && upper === 'POST') {
      const claim = requireClaim(claimSubmit[1])
      if (claim.status !== 'DRAFT') {
        throw fail(409, 'FL240203', '申报批次已提交')
      }
      claim.status = 'SUBMITTED'
      claim.platformBatchNo = nextNo('BATCH', nextSeq('claim'))
      claim.submittedAt = nowText()
      ;(claim.settlementIds || []).forEach(id => {
        const settlement = state.settlements.find(item => item.settlementId === id)
        if (settlement) {
          settlement.status = 'CLAIMED'
        }
      })
      return claim
    }

    const claimDetail = pathname.match(/^\/api\/fin\/medical\/claims\/([^/]+)$/)
    if (claimDetail && upper === 'GET') {
      return requireClaim(claimDetail[1])
    }

    if (pathname === '/api/fin/medical/receipts' && upper === 'POST') {
      const claim = requireClaim(payload.claimId)
      if (!payload.amount || !payload.receivedDate) {
        throw fail(400, 'FL240101', '回款金额与到账日期必填')
      }
      const receipt = {
        receiptId: `rcp_${String(nextSeq('receipt')).padStart(3, '0')}`,
        claimId: claim.claimId,
        amount: round2(payload.amount),
        receivedDate: payload.receivedDate,
        bankReference: payload.bankReference || '',
        status: 'RECORDED'
      }
      state.receipts.unshift(receipt)
      const received = state.receipts
        .filter(item => item.claimId === claim.claimId)
        .reduce((sum, item) => sum + item.amount, 0)
      if (received + 0.001 >= claim.fundAmount) {
        claim.status = 'RECONCILED'
        receipt.status = 'RECONCILED'
      }
      return receipt
    }

    if (pathname === '/api/fin/medical/receipts' && upper === 'GET') {
      const rows = state.receipts.filter(
        item => !query.claimId || item.claimId === query.claimId
      )
      return pageOf(rows, query)
    }

    if (pathname === '/api/fin/medical/recon/diffs' && upper === 'GET') {
      const rows = state.reconDiffs
        .filter(item => !query.claimId || item.claimId === query.claimId)
        .filter(item => !query.status || item.status === query.status)
      return pageOf(rows, query)
    }

    const reconResolve = pathname.match(/^\/api\/fin\/medical\/recon\/diffs\/([^/]+)\/resolve$/)
    if (reconResolve && upper === 'POST') {
      const diff = state.reconDiffs.find(item => item.diffId === reconResolve[1])
      if (!diff) {
        throw fail(404, 'FL240404', '对账差异不存在')
      }
      if (!['OPEN', 'PROCESSING'].includes(diff.status)) {
        throw fail(409, 'FL240203', '该差异已处理')
      }
      if (!payload.resolution || !payload.reason) {
        throw fail(400, 'FL240101', '处理方式与原因必填')
      }
      diff.status = payload.resolution === 'WRITE_OFF' ? 'WRITTEN_OFF' : 'RESOLVED'
      diff.resolvedBy = '医保专员'
      diff.resolvedAt = nowText()
      diff.voucherRef = payload.voucherRef || ''
      diff.resolution = payload.resolution
      diff.resolveReason = payload.reason
      return diff
    }

    if (pathname === '/api/fin/medical/insurance-catalogs' && upper === 'GET') {
      const rows = state.insuranceCatalogs
        .filter(item => !query.regionCode || item.regionCode === query.regionCode)
        .filter(item => !query.policyVersion || item.policyVersion === query.policyVersion)
        .filter(item => !query.catalogType || item.catalogType === query.catalogType)
      return pageOf(rows, query)
    }

    if (pathname === '/api/fin/medical/insurance-catalogs' && upper === 'POST') {
      const required = [
        'regionCode',
        'policyVersion',
        'catalogType',
        'insuranceCode',
        'reimburseGrade',
        'effectiveFrom'
      ]
      const missing = required.filter(key => !payload[key])
      if (missing.length) {
        throw fail(400, 'FL240101', `医保目录必填项缺失：${missing.join('、')}`)
      }
      const duplicate = state.insuranceCatalogs.find(
        item =>
          item.regionCode === payload.regionCode &&
          item.policyVersion === payload.policyVersion &&
          item.insuranceCode === payload.insuranceCode
      )
      if (duplicate) {
        throw fail(409, 'FL240203', '同一版本下医保编码已存在')
      }
      const catalog = {
        catalogId: `cat_${String(nextSeq('catalog')).padStart(3, '0')}`,
        regionCode: payload.regionCode,
        policyVersion: payload.policyVersion,
        catalogType: payload.catalogType,
        insuranceCode: payload.insuranceCode,
        itemCode: payload.itemCode || '',
        reimburseGrade: payload.reimburseGrade,
        selfPayRatio: Number(payload.selfPayRatio) || 0,
        limitAmount: payload.limitAmount === undefined ? null : Number(payload.limitAmount),
        effectiveFrom: payload.effectiveFrom,
        effectiveTo: payload.effectiveTo || '',
        status: payload.status || 'ACTIVE'
      }
      state.insuranceCatalogs.unshift(catalog)
      return catalog
    }

    if (pathname === '/api/fin/medical/drg/simulate' && upper === 'GET') {
      if (!query.visitId) {
        throw fail(400, 'FL240101', '就诊标识必填')
      }
      const visit = requireVisit(query.visitId)
      const charge = chargeForVisit(visit.visitId)
      const feeForService = charge?.totalAmount || 320
      return {
        visitId: visit.visitId,
        available: true,
        drgCode: 'ES15',
        drgName: '呼吸系统感染/炎症，不伴合并症',
        weight: 1.05,
        estimatedPayment: round2(feeForService * 1.08),
        feeForServiceAmount: feeForService,
        diffAmount: round2(feeForService * 0.08),
        source: 'LOCAL'
      }
    }

    throw fail(404, 'FL210404', `未实现的演示接口：${method} ${pathname}`)
  }

  return {
    state,
    handle
  }
}

const defaultTransport = createMockTransport()

export const mockTransport = {
  handle: (...args) => defaultTransport.handle(...args)
}
