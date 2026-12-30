import { describe, expect, it } from 'vitest'
import { createEcosystemTransport } from '../ecosystem'

const SHA = 'a'.repeat(64)

function uploadBody(fileName = 'demo-1.5.0.flsuite', sizeBytes = 16) {
  return { fileName, sizeBytes, sha256: SHA }
}

async function importBundle(transport, fileName = 'demo-1.5.0.flsuite', submitForReview = true) {
  const upload = await transport.handle('/api/admin/suite-bundles/uploads', {
    method: 'POST',
    body: uploadBody(fileName)
  })
  await transport.handle(`/api/admin/suite-bundles/uploads/${upload.uploadId}/content`, {
    method: 'PUT',
    binary: { size: 16 }
  })
  const task = await transport.handle('/api/admin/suite-bundles/imports', {
    method: 'POST',
    body: { uploadId: upload.uploadId, channel: 'GA', submitForReview }
  })
  transport.state.imports[task.importId]._startedMs = Date.now() - 10000
  return transport.handle(`/api/admin/suite-bundles/imports/${task.importId}`)
}

function checklistFor(stage) {
  const codes = {
    TECH_REVIEW: ['manifestSchema', 'dependenciesClosed', 'permissionsRegistered',
      'menuRoutesRegistered', 'upgradePath', 'sandboxPassed', 'gapsDeclared'],
    SECURITY_REVIEW: ['signatureValid', 'noExecutable', 'noPrivilegeEscalation',
      'noPiiInPackage', 'egressWhitelist', 'sbom'],
    BUSINESS_REVIEW: ['industryPricingAligned', 'noDuplicateSelling',
      'demoReproducible', 'slaDefined']
  }[stage]
  return Object.fromEntries(codes.map(code => [code, true]))
}

describe('套件工厂 mock 全链路', () => {
  it('上传登记校验文件名与摘要', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    await expect(
      transport.handle('/api/admin/suite-bundles/uploads', {
        method: 'POST',
        body: { fileName: 'bad.zip', sizeBytes: 10, sha256: SHA }
      })
    ).rejects.toMatchObject({ code: 'FL130101' })
  })

  it('导入成功后制品可评审，三阶段通过后可发布', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    const task = await importBundle(transport)
    expect(task.status).toBe('SUCCEEDED')
    expect(task.report.passed).toBe(true)
    expect(task.stages.every(stage => stage.status === 'PASSED')).toBe(true)

    const entries = await transport.handle('/api/admin/suite-market/entries')
    const entry = entries.items.find(item => item.suiteCode === 'manufacturing' && item.version === task.version)
    expect(entry).toBeTruthy()
    expect(entry.reviewStatus).toBe('REVIEWING')

    const reviewIds = {}
    for (const stage of ['TECH_REVIEW', 'SECURITY_REVIEW', 'BUSINESS_REVIEW']) {
      const review = await transport.handle(
        `/api/admin/suite-market/entries/${entry.entryId}/reviews`,
        {
          method: 'POST',
          body: { stage, decision: 'APPROVE', comment: '通过', checklist: checklistFor(stage) }
        }
      )
      expect(review.status).toBe('APPROVED')
      reviewIds[stage] = review.reviewId
    }

    const published = await transport.handle(
      `/api/admin/suite-bundles/${entry.suiteCode}/versions/${entry.version}/publish`,
      {
        method: 'POST',
        body: { reviewId: reviewIds.BUSINESS_REVIEW, releaseNotes: 'GA' }
      }
    )
    expect(published.status).toBe('PUBLISHED')

    const after = await transport.handle('/api/admin/suite-market/entries')
    expect(after.items.find(item => item.entryId === entry.entryId).reviewStatus).toBe('PUBLISHED')
  })

  it('清单缺项不能通过评审，非法制品在验签阶段失败', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    const task = await importBundle(transport, 'invalid-1.0.0.flsuite', true)
    expect(task.status).toBe('FAILED')
    expect(task.report.errors[0].code).toBe('FL130102')
    expect(task.stages[1].status).toBe('FAILED')
    expect(task.stages.slice(2).every(stage => stage.status === 'SKIPPED')).toBe(true)

    const entry = transport.state.entries.find(item => item.suiteCode === 'retail')
    await expect(
      transport.handle(`/api/admin/suite-market/entries/${entry.entryId}/reviews`, {
        method: 'POST',
        body: { stage: 'TECH_REVIEW', decision: 'APPROVE', checklist: { manifestSchema: true } }
      })
    ).rejects.toMatchObject({ code: 'FL130103' })
  })

  it('弃用与召回更新条目可见状态', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    const view = await transport.handle(
      '/api/admin/suite-bundles/manufacturing/versions/1.4.0/deprecate',
      { method: 'POST', body: { reason: '安全缺陷', revoke: true } }
    )
    expect(view.status).toBe('REVOKED')
    expect(transport.state.entries.find(item => item.entryId === 'ent_manufacturing_140').reviewStatus)
      .toBe('REVOKED')
  })
})

describe('连接器 mock 控制台', () => {
  it('目录、实例、凭据轮换与连通性探测', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    const catalog = await transport.handle('/api/admin/connectors/catalog')
    expect(catalog.items.map(item => item.connectorCode)).toContain('his-fhir')

    const instance = await transport.handle('/api/admin/connectors/instances', {
      method: 'POST',
      body: {
        connectorCode: 'his-fhir',
        name: '测试实例',
        endpoint: 'https://his.test/fhir',
        authType: 'OAUTH2',
        credential: { clientId: 'x' },
        rateLimit: { maxRequestsPerSecond: 5, maxConcurrency: 2, burst: 10 }
      }
    })
    expect(instance.status).toBe('DRAFT')

    const rotated = await transport.handle(
      `/api/admin/connectors/instances/${instance.instanceId}/credentials/rotate`,
      { method: 'POST', body: { authType: 'OAUTH2', credential: { clientId: 'y' }, overlapMinutes: 5 } }
    )
    expect(rotated.credentialFingerprint).toContain('sha256:')

    const test = await transport.handle(
      `/api/admin/connectors/instances/${instance.instanceId}/test-connection`,
      { method: 'POST', body: { dryRunLimit: 1 } }
    )
    expect(test.ok).toBe(true)
  })

  it('映射保存、校验与样本预览', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    const document = {
      objectCode: 'patient',
      direction: 'INBOUND',
      version: 1,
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
      defaults: {},
      postConditions: []
    }
    await transport.handle('/api/admin/connectors/instances/inst_his_01/mappings/patient', {
      method: 'PUT',
      body: document
    })
    const loaded = await transport.handle('/api/admin/connectors/instances/inst_his_01/mappings/patient')
    expect(loaded.rules).toHaveLength(1)

    const validation = await transport.handle(
      '/api/admin/connectors/instances/inst_his_01/mappings/patient/validate',
      { method: 'POST' }
    )
    expect(validation.passed).toBe(true)
    expect(validation.warnings[0]).toContain('PII')

    const preview = await transport.handle(
      '/api/admin/connectors/instances/inst_his_01/mappings/patient/preview',
      { method: 'POST', body: { limit: 3 } }
    )
    expect(preview.sampled).toBeGreaterThan(0)
    expect(preview.rows[0].target.patientName).toBe('患者1')
  })

  it('同步任务执行、死信重放与冲突裁决', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    const job = await transport.handle('/api/admin/connectors/instances/inst_his_01/sync-jobs', {
      method: 'POST',
      body: {
        objectCode: 'patient',
        direction: 'INBOUND',
        schedule: { type: 'INTERVAL', intervalSeconds: 300 },
        window: { lookbackMinutes: 30, pageSize: 100 },
        conflictPolicy: 'MANUAL',
        deletePolicy: 'SOFT_DELETE',
        loopPrevention: { enabled: true, windowMinutes: 10 }
      }
    })
    const run = await transport.handle(`/api/admin/connectors/sync-jobs/${job.jobId}/runs`, {
      method: 'POST',
      body: { mode: 'FULL' }
    })
    expect(run.status).toBe('SUCCEEDED')
    const runs = await transport.handle(`/api/admin/connectors/sync-jobs/${job.jobId}/runs`)
    expect(runs.items[0].runId).toBe(run.runId)

    const deadLetters = await transport.handle('/api/admin/connectors/dead-letters?status=OPEN')
    expect(deadLetters.items.length).toBeGreaterThan(0)
    const replayed = await transport.handle(
      `/api/admin/connectors/dead-letters/${deadLetters.items[0].deadLetterId}/replay`,
      { method: 'POST' }
    )
    expect(replayed.status).toBe('REPLAYED')

    const conflicts = await transport.handle('/api/internal/integration/conflicts')
    expect(conflicts.items[0].conflictId).toBe('cf_0001')
    const resolved = await transport.handle(
      '/api/internal/integration/conflicts/cf_0001/resolve',
      { method: 'POST', body: { resolution: 'REMOTE' } }
    )
    expect(resolved.status).toBe('RESOLVED')
    expect(transport.state.conflicts[0].status).toBe('RESOLVED')
  })

  it('Webhook 目标必须是 https，重放投递更新状态', async () => {
    const transport = createEcosystemTransport({ delay: 0 })
    await expect(
      transport.handle('/api/admin/connectors/instances/inst_his_01/webhooks', {
        method: 'POST',
        body: { objectCode: 'patient', events: ['created'], url: 'http://insecure.example' }
      })
    ).rejects.toMatchObject({ code: 'FL140101' })

    const delivery = await transport.handle(
      '/api/admin/connectors/webhook-deliveries/dlv_0002/replay',
      { method: 'POST' }
    )
    expect(delivery.status).toBe('SUCCEEDED')
    expect(delivery.lastHttpStatus).toBe(200)
  })
})
