import { webcrypto } from 'node:crypto'
import { describe, expect, it, beforeAll } from 'vitest'
import {
  REVIEW_STAGES,
  bundleStatusMeta,
  errorHint,
  exportFilename,
  formatBytes,
  formatDuration,
  fullChecklist,
  importProgress,
  nextReviewStage,
  publishBlocker,
  sha256Hex,
  validateFlsuiteFile
} from '../suiteFactory'

beforeAll(() => {
  if (!globalThis.crypto?.subtle) {
    globalThis.crypto = webcrypto
  }
})

describe('suiteFactory 领域逻辑', () => {
  it('校验 .flsuite 文件名与体积上限', () => {
    expect(validateFlsuiteFile(null)).toContain('请选择')
    expect(validateFlsuiteFile({ name: 'suite.zip', size: 10 })).toContain('.flsuite')
    expect(validateFlsuiteFile({ name: 'suite.flsuite', size: 0 })).toContain('为空')
    expect(
      validateFlsuiteFile({ name: 'suite.flsuite', size: 201 * 1024 * 1024 })
    ).toContain('200MB')
    expect(validateFlsuiteFile({ name: 'manufacturing-1.4.0.flsuite', size: 1024 })).toBe('')
  })

  it('计算 sha256 小写十六进制摘要', async () => {
    const bytes = new TextEncoder().encode('fenglin-cloud-hub')
    const digest = await sha256Hex(bytes.buffer)
    expect(digest).toMatch(/^[a-f0-9]{64}$/)
    expect(digest).toBe('3f415346fba331dce1b94e6777016158e5de6432a9ff3a061145174806d4b0e9')
  })

  it('导入进度按阶段完成数计算', () => {
    expect(importProgress(null)).toBe(0)
    expect(
      importProgress({
        stages: [
          { stage: 'FORMAT', status: 'PASSED' },
          { stage: 'SIGNATURE', status: 'RUNNING' },
          { stage: 'SCHEMA', status: 'PENDING' },
          { stage: 'DEPENDENCY', status: 'PENDING' },
          { stage: 'CONFLICT', status: 'PENDING' },
          { stage: 'SANDBOX', status: 'PENDING' }
        ]
      })
    ).toBe(17)
    expect(
      importProgress({ stages: ['FORMAT', 'SIGNATURE', 'SCHEMA'].map(stage => ({ stage, status: 'PASSED' })) })
    ).toBe(100)
  })

  it('评审阶段与清单由后端顺序决定', () => {
    expect(REVIEW_STAGES.map(stage => stage.code)).toEqual([
      'TECH_REVIEW',
      'SECURITY_REVIEW',
      'BUSINESS_REVIEW'
    ])
    expect(Object.keys(fullChecklist('SECURITY_REVIEW'))).toContain('signatureValid')
    expect(nextReviewStage({ reviewStatus: 'REVIEWING' }, [])).toBe('TECH_REVIEW')
    expect(nextReviewStage({ reviewStatus: 'REVIEWING' }, ['TECH_REVIEW'])).toBe('SECURITY_REVIEW')
    expect(
      nextReviewStage({ reviewStatus: 'REVIEWING' }, ['TECH_REVIEW', 'SECURITY_REVIEW'])
    ).toBe('BUSINESS_REVIEW')
    expect(
      nextReviewStage(
        { reviewStatus: 'REVIEWING' },
        ['TECH_REVIEW', 'SECURITY_REVIEW', 'BUSINESS_REVIEW']
      )
    ).toBeNull()
    // 召回后只允许重新走安全评审
    expect(nextReviewStage({ reviewStatus: 'REVOKED' }, [])).toBe('SECURITY_REVIEW')
  })

  it('发布必须绑定 reviewId', () => {
    expect(publishBlocker(null, 'rev_1')).toContain('市场条目')
    expect(publishBlocker({ suiteCode: 'a' }, '')).toContain('reviewId')
    expect(publishBlocker({ suiteCode: 'a' }, 'rev_1')).toBe('')
  })

  it('状态、错误码与展示格式化', () => {
    expect(bundleStatusMeta('PUBLISHED').tone).toBe('ok')
    expect(bundleStatusMeta('REVOKED').tone).toBe('bad')
    expect(bundleStatusMeta('UNKNOWN').label).toBe('UNKNOWN')
    expect(errorHint('FL130102')).toContain('签名')
    expect(errorHint('FL999999')).toContain('服务端')
    expect(formatBytes(512)).toBe('512 B')
    expect(formatBytes(2048)).toBe('2.0 KB')
    expect(formatBytes(3 * 1024 * 1024)).toBe('3.00 MB')
    expect(formatDuration(12)).toBe('12 ms')
    expect(formatDuration(1500)).toBe('1.50 s')
    expect(exportFilename({ exportId: 'exp_1' })).toBe('exp_1.flsuite')
  })
})
