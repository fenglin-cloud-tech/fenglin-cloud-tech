import { describe, expect, it } from 'vitest'
import {
  buildInstancePayload,
  buildMappingPayload,
  buildSyncJobPayload,
  emptyInstanceForm,
  emptyMappingForm,
  emptySyncJobForm,
  mappingFormFromDocument,
  mappingStats,
  parseJsonObject,
  statusMeta,
  validateInstanceForm,
  INSTANCE_STATUS_META
} from '../connector'

describe('connector 领域逻辑', () => {
  it('实例表单校验与请求体构造', () => {
    const form = emptyInstanceForm('his-fhir')
    form.name = '市一院 HIS'
    form.endpoint = 'https://his.example.cn/fhir'
    form.credentialText = '{"clientId":"fl","clientSecret":"***"}'
    form.tagsText = '生产, FHIR'
    expect(validateInstanceForm(form)).toEqual([])

    const payload = buildInstancePayload(form)
    expect(payload.connectorCode).toBe('his-fhir')
    expect(payload.credential.clientId).toBe('fl')
    expect(payload.tags).toEqual(['生产', 'FHIR'])
    expect(payload.rateLimit.maxRequestsPerSecond).toBe(10)
    expect(buildInstancePayload(form, { includeCredential: false }).credential).toBeUndefined()
  })

  it('实例必填与凭据 JSON 错误提示', () => {
    const form = emptyInstanceForm()
    form.credentialText = '[1,2]'
    const errors = validateInstanceForm(form)
    expect(errors.join('')).toContain('请选择连接器')
    expect(errors.join('')).toContain('实例名称必填')
    expect(errors.join('')).toContain('接入地址必填')
    expect(errors.join('')).toContain('必须是 JSON 对象')
    expect(() => parseJsonObject('{bad', '凭据')).toThrow(/不是合法 JSON/)
  })

  it('同步任务请求体按调度类型构造', () => {
    const form = emptySyncJobForm('customer')
    form.scheduleType = 'CRON'
    form.cron = '0 */5 * * * ?'
    const payload = buildSyncJobPayload(form)
    expect(payload.schedule).toEqual({ type: 'CRON', cron: '0 */5 * * * ?' })
    expect(payload.window.pageSize).toBe(100)
    expect(payload.conflictPolicy).toBe('NEWEST_WINS')
    expect(payload.loopPrevention.enabled).toBe(true)

    form.scheduleType = 'INTERVAL'
    form.intervalSeconds = 120
    expect(buildSyncJobPayload(form).schedule).toEqual({ type: 'INTERVAL', intervalSeconds: 120 })
  })

  it('映射文档与编辑表单互转', () => {
    const document = {
      objectCode: 'patient',
      direction: 'INBOUND',
      version: 3,
      mode: 'UPSERT',
      idempotencyKey: { fields: ['id'] },
      rules: [
        {
          source: 'name.family',
          target: 'patientName',
          transforms: [{ fn: 'trim', args: {} }],
          required: true,
          pii: true,
          onError: 'FAIL'
        }
      ],
      defaults: { sourceSystem: 'HIS' },
      postConditions: []
    }
    const form = mappingFormFromDocument(document, 'patient')
    expect(form.idempotencyFieldsText).toBe('id')
    expect(form.rules).toHaveLength(1)
    expect(JSON.parse(form.rules[0].transformsText)[0].fn).toBe('trim')

    const payload = buildMappingPayload(form)
    expect(payload.objectCode).toBe('patient')
    expect(payload.rules[0].pii).toBe(true)
    expect(payload.defaults.sourceSystem).toBe('HIS')
    expect(mappingStats(payload)).toEqual({
      ruleCount: 1,
      requiredCount: 1,
      piiCount: 1,
      transformCount: 1
    })
  })

  it('映射保存前拦截未知转换函数与空目标字段', () => {
    const form = emptyMappingForm('patient', 'INBOUND')
    form.rules = [
      {
        source: 'id',
        target: 'patientNo',
        transformsText: '[{"fn":"evalScript","args":{}}]',
        required: true,
        pii: false,
        onError: 'FAIL'
      }
    ]
    expect(() => buildMappingPayload(form)).toThrow(/白名单/)

    form.rules[0].transformsText = '[]'
    form.rules[0].target = ''
    expect(() => buildMappingPayload(form)).toThrow(/目标字段/)
  })

  it('状态元数据回退', () => {
    expect(statusMeta(INSTANCE_STATUS_META, 'ACTIVE').tone).toBe('ok')
    expect(statusMeta(INSTANCE_STATUS_META, 'WHATEVER').label).toBe('WHATEVER')
  })
})
