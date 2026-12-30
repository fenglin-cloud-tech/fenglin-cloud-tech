import { describe, expect, it } from 'vitest'
import { buildProvisionRequest, validateProvisionForm } from '../provisioning'

const baseForm = {
  tenantCode: 'acme',
  tenantName: 'ACME 精密制造有限公司',
  planCode: 'PRO',
  industryCode: 'MANUFACTURING_DISCRETE',
  suiteCodes: ['manufacturing'],
  isolationLevel: 0,
  seatQuota: 200,
  trialDays: 14,
  sampleData: false,
  confirmSampleData: false,
  timezone: 'Asia/Shanghai',
  currency: 'CNY',
  locale: 'zh-CN',
  admin: { username: 'acme_admin', displayName: 'ACME 管理员', mobile: '', email: '' }
}

describe('租户开通请求', () => {
  it('只输出 04 §2.1.1 定义的字段', () => {
    const payload = buildProvisionRequest({ ...baseForm, optionalUnits: ['P1-14'] })
    expect(Object.keys(payload).sort()).toEqual([
      'admin', 'industryCode', 'isolationLevel', 'options', 'planCode', 'sampleData',
      'seatQuota', 'suiteCodes', 'tenantCode', 'tenantName', 'trialDays'
    ].sort())
    expect(Object.keys(payload.options).sort()).toEqual(['currency', 'locale', 'timezone'])
    expect(Object.keys(payload.admin).sort()).toEqual(['displayName', 'username'])
    expect(payload.confirmSampleData).toBeUndefined()
  })

  it('sampleData=true 时补 confirmSampleData，并保留管理员联系方式', () => {
    const payload = buildProvisionRequest({
      ...baseForm,
      sampleData: true,
      confirmSampleData: true,
      admin: { ...baseForm.admin, mobile: '+8613800138000', email: 'admin@acme.example' }
    })
    expect(payload.sampleData).toBe(true)
    expect(payload.confirmSampleData).toBe(true)
    expect(payload.admin.mobile).toBe('+8613800138000')
    expect(payload.admin.email).toBe('admin@acme.example')
  })

  it('空值字段不落库（不传空字符串）', () => {
    const payload = buildProvisionRequest({ ...baseForm, seatQuota: '', trialDays: '' })
    expect(payload.seatQuota).toBeUndefined()
    expect(payload.trialDays).toBeUndefined()
    expect(payload.admin.mobile).toBeUndefined()
  })
})

describe('开通向导校验', () => {
  it('合法表单通过校验', () => {
    expect(validateProvisionForm(baseForm)).toEqual([])
  })

  it('租户编码、必选套件、管理员信息缺失时报错', () => {
    const errors = validateProvisionForm({
      ...baseForm,
      tenantCode: 'ACME!',
      suiteCodes: [],
      admin: { username: 'a', displayName: '' }
    })
    expect(errors.length).toBeGreaterThanOrEqual(3)
  })

  it('示例数据需二次确认，试用天数越界报错', () => {
    const errors = validateProvisionForm({ ...baseForm, sampleData: true, trialDays: 60 })
    expect(errors.some(item => item.includes('二次确认'))).toBe(true)
    expect(errors.some(item => item.includes('试用天数'))).toBe(true)
  })
})
