import { describe, expect, it } from 'vitest'
import { createApi } from '../api'
import { createSeed } from '../mock/data'
import { createMockTransport, publicPatient } from '../mock/transport'
import { today } from '../format'

function createDemoApi() {
  const transport = createMockTransport(createSeed(), { delay: 0 })
  return { api: createApi({ mock: true, transport }), transport }
}

describe('医疗门诊 mock 闭环', () => {
  it('建档查重：相同证件号返回 409，不产生第二条主索引', async () => {
    const { api, transport } = createDemoApi()
    const before = transport.state.patients.length
    await expect(
      api.createPatient({
        name: '张伟',
        gender: 'MALE',
        birthDate: '1978-04-12',
        idNo: '310101197804120011',
        insuranceType: 'SELF_PAY',
        privacyConsent: true
      })
    ).rejects.toMatchObject({ status: 409, code: 'FL210209' })
    expect(transport.state.patients).toHaveLength(before)
  })

  it('查重候选命中同名同生日的历史记录', async () => {
    const { api } = createDemoApi()
    const result = await api.matchPatient({
      name: '张伟',
      gender: 'MALE',
      birthDate: '1978-04-12'
    })
    expect(result.matchType).toBe('CANDIDATE')
    expect(result.candidates.map(item => item.patientId)).toContain('pat_009')
    expect(result.candidates.every(item => item.matchScore >= 50)).toBe(true)
  })

  it('新建患者后可合并，再拆分回滚为正常状态', async () => {
    const { api } = createDemoApi()
    const patient = await api.createPatient({
      name: '测试患者',
      gender: 'FEMALE',
      birthDate: '1990-01-01',
      phone: '13700000001',
      insuranceType: 'SELF_PAY',
      privacyConsent: true
    })
    expect(patient.patientNo).toContain('P')
    expect(patient.status).toBe('ACTIVE')

    const merged = await api.mergePatient(patient.patientId, {
      targetPatientId: 'pat_001',
      reason: '重复建档',
      confirmed: true
    })
    expect(merged.targetPatientId).toBe('pat_001')
    expect((await api.getPatient(patient.patientId)).status).toBe('MERGED')

    await api.splitPatient(patient.patientId, { reason: '误合并回滚', restoreIdentifiers: true })
    const restored = await api.getPatient(patient.patientId)
    expect(restored.status).toBe('ACTIVE')
    expect(restored.mergedInto).toBe('')
  })

  it('号源满时挂号返回 FL210211，发布与停诊改变可约状态', async () => {
    const { api } = createDemoApi()
    await expect(
      api.createRegistration({ patientId: 'pat_008', slotId: 'slot_003', channel: 'WINDOW' })
    ).rejects.toMatchObject({ code: 'FL210211' })

    const created = await api.createSlots({
      campusId: 'c_main',
      departmentId: 'd_int',
      doctorId: 'doc_wang',
      slotDate: today(),
      period: 'NIGHT',
      regType: 'NORMAL',
      feeAmount: 15,
      capacity: 3
    })
    expect(created.created).toBe(1)
    const slotId = created.slotIds[0]
    await api.publishSlots([slotId])
    await api.closeSlot(slotId, { reason: '医生停诊' })
    const page = await api.listSlots({ status: 'CLOSED', slotDate: today(), size: 100 })
    expect(page.items.some(slot => slot.slotId === slotId)).toBe(true)
    await expect(
      api.createRegistration({ patientId: 'pat_008', slotId, channel: 'WINDOW' })
    ).rejects.toMatchObject({ code: 'FL210211' })
  })

  it('挂号→收费→签到→叫号→接诊→医嘱→病历签名→结束就诊→生成费用', async () => {
    const { api } = createDemoApi()
    const registration = await api.createRegistration({
      patientId: 'pat_008',
      slotId: 'slot_006',
      channel: 'WINDOW',
      insuranceType: 'RURAL'
    })
    expect(registration.status).toBe('REGISTERED')
    expect(registration.paymentStatus).toBe('UNPAID')
    expect(registration.chargeId).toBeTruthy()

    await expect(api.checkInRegistration(registration.registrationId)).rejects.toMatchObject({
      code: 'FL210601'
    })

    const charge = await api.getCharge(registration.chargeId)
    await api.payCharge(charge.chargeId, {
      payments: [{ method: 'CASH', amount: charge.selfPayAmount }],
      invoiceRequested: false
    })

    const checkIn = await api.checkInRegistration(registration.registrationId)
    expect(checkIn.queueNo).toBeTruthy()
    expect(checkIn.visitId).toBeTruthy()

    const queue = await api.getQueues({ departmentId: 'd_int', queueDate: today() })
    const ticket = queue.waiting.find(item => item.visitId === checkIn.visitId)
    expect(ticket).toBeTruthy()

    await api.callQueueTicket(ticket.ticketId)
    const called = await api.getQueues({ departmentId: 'd_int', queueDate: today() })
    expect(called.currentCalled.some(item => item.ticketId === ticket.ticketId)).toBe(true)

    const visit = await api.getVisit(checkIn.visitId)
    const started = await api.startVisit({
      registrationId: visit.registrationId,
      doctorId: visit.doctorId
    })
    expect(started.status).toBe('IN_PROGRESS')

    const batch = await api.createOrders(started.visitId, [
      {
        chargeItemId: 'mi_cbc',
        orderType: 'LAB',
        itemName: '血常规（五分类）',
        quantity: 1,
        priority: 'ROUTINE'
      }
    ])
    expect(batch.created).toHaveLength(1)
    const order = batch.created[0]
    await api.submitOrder(order.orderId)

    const document = await api.createEmrDocument({
      visitId: started.visitId,
      chiefComplaint: '发热 2 天',
      presentIllness: '受凉后发热，最高 38.5℃。',
      diagnosis: [
        { icdCode: 'J06.900', icdName: '急性上呼吸道感染', type: 'PRIMARY', certainty: 'CONFIRMED' }
      ]
    })
    await api.updateEmrDocument(document.documentId, {
      visitId: started.visitId,
      chiefComplaint: '发热 2 天，伴咽痛',
      presentIllness: document.presentIllness,
      diagnosis: document.diagnosis,
      revision: document.revision
    })
    await api.signEmrDocument(document.documentId, { confirm: true })

    const finished = await api.finishVisit(started.visitId, {
      diagnosisSummary: '急性上呼吸道感染',
      needFollowUp: true,
      followUpDays: 3
    })
    expect(finished.status).toBe('FINISHED')
    expect(finished.charge.chargeId).toBeTruthy()

    const generated = await api.getCharge(finished.charge.chargeId)
    expect(generated.status).toBe('PENDING_PAYMENT')
    expect(generated.totalAmount).toBe(35)
  })

  it('未提交医嘱或病历未签名时结束就诊返回 422', async () => {
    const { api } = createDemoApi()
    await expect(api.finishVisit('vis_003', {})).rejects.toMatchObject({
      status: 422,
      code: 'FL210601'
    })
  })

  it('收费试算、足额支付、退费审批与部分退费状态', async () => {
    const { api } = createDemoApi()
    const preview = await api.previewCharge('chg_pending_001', {})
    expect(preview.totalAmount).toBe(117)
    expect(preview.selfPayAmount).toBeCloseTo(19.1, 2)

    await expect(
      api.payCharge('chg_pending_001', {
        payments: [{ method: 'CASH', amount: 1 }]
      })
    ).rejects.toMatchObject({ code: 'FL240601' })

    const paid = await api.payCharge('chg_pending_001', {
      payments: [
        { method: 'CASH', amount: 10 },
        { method: 'WECHAT', amount: 9.1 }
      ],
      invoiceRequested: true
    })
    expect(paid.status).toBe('PAID')
    expect(paid.invoice.status).toBe('ISSUED')

    const refund = await api.createRefund('chg_pending_001', {
      amount: 5,
      reason: '患者放弃检查',
      refundMethod: 'ORIGINAL'
    })
    expect(refund.status).toBe('PENDING_APPROVAL')
    await api.approveRefund(refund.refundId, { approved: true, comment: '同意' })
    const after = await api.getCharge('chg_pending_001')
    expect(after.refundedAmount).toBe(5)
    expect(after.status).toBe('PARTIALLY_REFUNDED')
  })

  it('医保预结算、正式结算、申报提交与差异处理', async () => {
    const { api } = createDemoApi()
    const preview = await api.previewSettlement({
      visitId: 'vis_004',
      chargeId: 'chg_paid_001',
      regionCode: '310000',
      policyVersion: '2026.1'
    })
    expect(preview.fundAmount).toBeGreaterThan(0)
    expect(preview.totalAmount).toBe(80)

    const settlement = await api.createSettlement({
      visitId: 'vis_004',
      chargeId: 'chg_paid_001',
      regionCode: '310000',
      policyVersion: '2026.1'
    })
    expect(settlement.status).toBe('DRAFT')
    const confirmed = await api.confirmSettlement(settlement.settlementId)
    expect(confirmed.status).toBe('CONFIRMED')
    expect(confirmed.platformSerial).toContain('PLT')

    const claim = await api.createClaim({
      periodStart: today(),
      periodEnd: today(),
      regionCode: '310000',
      settlementIds: [settlement.settlementId]
    })
    expect(claim.settlementCount).toBe(1)
    const submitted = await api.submitClaim(claim.claimId)
    expect(submitted.status).toBe('SUBMITTED')
    expect(submitted.platformBatchNo).toContain('BATCH')

    const diffs = await api.listReconDiffs({ claimId: 'clm_001', status: 'OPEN' })
    expect(diffs.items.length).toBeGreaterThan(0)
    const resolved = await api.resolveReconDiff(diffs.items[0].diffId, {
      resolution: 'WRITE_OFF',
      reason: '金额较小，走核销',
      voucherRef: 'VCH-1'
    })
    expect(resolved.status).toBe('WRITTEN_OFF')
  })

  it('检验结果回写幂等，重复结果号返回 duplicated', async () => {
    const { api } = createDemoApi()
    const payload = {
      specimenNo: 'SP-DEMO-1',
      resultNo: 'LR-DEMO-1',
      patientId: 'pat_001',
      items: [{ code: 'WBC', name: '白细胞', value: '9.1', unit: '10^9/L', abnormalFlag: 'N' }]
    }
    const first = await api.receiveLisResult(payload)
    expect(first.accepted).toBe(true)
    expect(first.duplicated).toBe(false)
    const second = await api.receiveLisResult(payload)
    expect(second.duplicated).toBe(true)
  })

  it('患者时间线聚合挂号、就诊、收费、检验与影像事件', async () => {
    const { api } = createDemoApi()
    const timeline = await api.patientTimeline('pat_004', { page: 1, size: 50 })
    const kinds = new Set(timeline.items.map(item => item.kind))
    expect(kinds.has('REGISTRATION')).toBe(true)
    expect(kinds.has('VISIT')).toBe(true)
    expect(kinds.has('CHARGE')).toBe(true)
    expect(kinds.has('LIS')).toBe(true)
    expect(kinds.has('PACS')).toBe(true)
  })

  it('脱敏输出不回传明文证件号与手机号', () => {
    const seed = createSeed()
    const patient = publicPatient(seed.patients[0])
    expect(patient.idNoMasked).toContain('*')
    expect(patient).not.toHaveProperty('idNo')
    expect(patient).not.toHaveProperty('phone')
  })

  it('真实模式拒绝契约外的演示列表查询，避免打到网关', async () => {
    const api = createApi({ mock: false, token: 'token', apiBase: 'http://127.0.0.1:9' })
    await expect(api.supplement.lisResults({})).rejects.toThrow('不在 healthcare.openapi.yaml 契约内')
    await expect(api.supplement.listRefunds({})).rejects.toThrow('不在 healthcare.openapi.yaml 契约内')
  })

  it('挂号记录与收费单列表在真实模式走已有后端接口', async () => {
    const api = createApi({ mock: false, token: 'token', apiBase: 'http://127.0.0.1:9' })
    const calls = [() => api.supplement.listRegistrations({}), () => api.supplement.listCharges({})]
    for (const call of calls) {
      let message = ''
      try {
        await call()
      } catch (error) {
        message = error.message
      }
      expect(message).not.toContain('不在 healthcare.openapi.yaml 契约内')
    }
  })
})
