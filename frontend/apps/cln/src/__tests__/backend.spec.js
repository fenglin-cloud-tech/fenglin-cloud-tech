import { describe, expect, it } from 'vitest'
import {
  toChargePayRequest,
  toChargePreview,
  toEmrUpdateRequest,
  toLisResultRequest,
  toMatchResponse,
  toOrderBatchRequest,
  toPatient,
  toPatientCreateRequest,
  toQueueView,
  toRegistrationCreateRequest,
  toSettlementPreviewRequest,
  toSlot,
  toSlotQuery
} from '../backend'

describe('healthcare 契约适配', () => {
  it('建档请求只保留契约字段并清理空值', () => {
    const body = toPatientCreateRequest({
      name: ' 张伟 ',
      gender: 'MALE',
      birthDate: '1978-04-12',
      idType: 'ID_CARD',
      idNo: '310101197804120011',
      phone: '',
      insuranceType: 'URBAN_EMPLOYEE',
      primaryCampusId: 'c_main',
      privacyConsent: true,
      address: { province: '', city: '', district: '', detail: '' }
    })
    expect(body).toEqual({
      name: '张伟',
      gender: 'MALE',
      birthDate: '1978-04-12',
      idType: 'ID_CARD',
      idNo: '310101197804120011',
      insuranceType: 'URBAN_EMPLOYEE',
      primaryCampusId: 'c_main',
      privacyConsent: true
    })
  })

  it('患者出参把脱敏字段与版本原样映射', () => {
    const patient = toPatient({
      patientId: 'pat_1',
      patientNo: 'P1',
      name: '张伟',
      gender: 'MALE',
      birthDate: '1978-04-12',
      idNoMasked: '310**********0011',
      phoneMasked: '138****1001',
      insuranceType: 'URBAN_EMPLOYEE',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 3,
      duplicateCandidates: [{ patientId: 'pat_2', name: '张伟', matchScore: 60 }]
    })
    expect(patient.idNoMasked).toBe('310**********0011')
    expect(patient.version).toBe(3)
    expect(patient.duplicateCandidates[0].matchScore).toBe(60)
  })

  it('查重结果区分 EXACT / CANDIDATE / NONE', () => {
    expect(toMatchResponse({ matchType: 'EXACT', patient: { patientId: 'p1' } }).matchType).toBe(
      'EXACT'
    )
    expect(toMatchResponse({ matchType: 'CANDIDATE', candidates: [{}] }).candidates).toHaveLength(1)
    expect(toMatchResponse({}).matchType).toBe('NONE')
  })

  it('号源查询过滤 ALL 与空字符串，不把占位值发给后端', () => {
    expect(
      toSlotQuery({
        campusId: 'ALL',
        departmentId: '',
        doctorId: 'doc_li',
        slotDate: '2026-12-20',
        status: 'PUBLISHED',
        page: 1
      })
    ).toEqual({
      doctorId: 'doc_li',
      slotDate: '2026-12-20',
      status: 'PUBLISHED',
      page: 1
    })
  })

  it('号源出参缺省 available 时按容量减已约计算', () => {
    const slot = toSlot({ capacity: 20, bookedCount: 5, heldCount: 2 })
    expect(slot.available).toBe(13)
  })

  it('挂号请求固定渠道与备注字段', () => {
    expect(
      toRegistrationCreateRequest({
        patientId: 'pat_1',
        slotId: 'slot_1',
        channel: 'WINDOW',
        insuranceType: 'URBAN_EMPLOYEE',
        remark: ' 首诊 '
      })
    ).toEqual({
      patientId: 'pat_1',
      slotId: 'slot_1',
      channel: 'WINDOW',
      insuranceType: 'URBAN_EMPLOYEE',
      remark: '首诊'
    })
  })

  it('队列视图拆出当前叫号与候诊', () => {
    const view = toQueueView({
      departmentId: 'd_int',
      queueDate: '2026-12-20',
      currentCalled: [{ ticketId: 't1', queueNo: '001', status: 'CALLED' }],
      waiting: [{ ticketId: 't2', queueNo: '002', status: 'WAITING' }],
      estimatedWaitMinutes: 8
    })
    expect(view.currentCalled[0].queueNo).toBe('001')
    expect(view.waiting).toHaveLength(1)
    expect(view.departmentId).toBe('d_int')
  })

  it('批量医嘱请求保留剂量与数量并剔除空值', () => {
    const body = toOrderBatchRequest('vis_1', [
      {
        chargeItemId: 'mi_cbc',
        orderType: 'LAB',
        itemName: '血常规',
        quantity: 1,
        dosage: '',
        frequency: '',
        days: ''
      }
    ])
    expect(body.visitId).toBe('vis_1')
    expect(body.orders[0]).toMatchObject({ chargeItemId: 'mi_cbc', quantity: 1, orderType: 'LAB' })
    expect(body.orders[0]).not.toHaveProperty('dosage')
    expect(body.orders[0]).not.toHaveProperty('frequency')
  })

  it('病历更新固定草稿状态并带版本', () => {
    const body = toEmrUpdateRequest({
      documentId: 'emr_1',
      visitId: 'vis_1',
      chiefComplaint: '发热',
      diagnosis: [{ icdCode: 'J06.9', icdName: '上感', type: 'PRIMARY', certainty: 'CONFIRMED' }],
      revision: 2
    })
    expect(body.status).toBe('DRAFT')
    expect(body.revision).toBe(2)
    expect(body.diagnosis[0]).toMatchObject({ icdCode: 'J06.9', type: 'PRIMARY' })
  })

  it('检验回写保留项目异常标记', () => {
    const body = toLisResultRequest({
      specimenNo: 'SP1',
      resultNo: 'LR1',
      patientId: 'pat_1',
      criticalFlag: true,
      items: [{ code: 'WBC', name: '白细胞', value: '12.1', unit: '10^9/L', abnormalFlag: 'H' }]
    })
    expect(body.criticalFlag).toBe(true)
    expect(body.items[0].abnormalFlag).toBe('H')
  })

  it('收费支付金额转数字、票据开关保留布尔', () => {
    const body = toChargePayRequest({
      payments: [{ method: 'CASH', amount: '10.50' }],
      invoiceRequested: true
    })
    expect(body.payments[0].amount).toBe(10.5)
    expect(body.invoiceRequested).toBe(true)
  })

  it('试算出参保留四段金额与明细', () => {
    const preview = toChargePreview({
      chargeId: 'chg_1',
      totalAmount: 117,
      insuranceAmount: 97.9,
      selfPayAmount: 19.1,
      personalAccountAmount: 3.82,
      lines: [{ lineId: 'l1', amount: 35 }]
    })
    expect(preview.selfPayAmount).toBe(19.1)
    expect(preview.lines[0].lineId).toBe('l1')
  })

  it('医保预结算请求包含地区与政策版本', () => {
    expect(
      toSettlementPreviewRequest({
        visitId: 'vis_1',
        chargeId: 'chg_1',
        regionCode: '310000',
        policyVersion: '2026.1'
      })
    ).toEqual({
      visitId: 'vis_1',
      chargeId: 'chg_1',
      regionCode: '310000',
      policyVersion: '2026.1'
    })
  })
})
