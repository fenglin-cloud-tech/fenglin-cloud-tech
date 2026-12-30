// 套件工厂前端领域逻辑：与 fl-mid-suite 的导入阶段/评审阶段/错误码一一对应。
// 仅放纯函数，便于 vitest 直接覆盖，不依赖 Vue 运行时。

export const MAX_ARCHIVE_BYTES = 200 * 1024 * 1024

// BundleImportService.STAGES：FORMAT → SIGNATURE → SCHEMA → DEPENDENCY → CONFLICT → SANDBOX
export const IMPORT_STAGES = [
  { code: 'FORMAT', label: '解包与白名单', hint: 'zip 结构、路径穿越、脚本/可执行文件拦截' },
  { code: 'SIGNATURE', label: '摘要与验签', hint: 'checksums.sha256、manifest.fileChecksums、SM2/Ed25519 签名' },
  { code: 'SCHEMA', label: '清单结构', hint: 'manifest.json 与 configSchema 的 JSON Schema 校验' },
  { code: 'DEPENDENCY', label: '依赖闭合', hint: '平台版本、单元、套件与连接器依赖' },
  { code: 'CONFLICT', label: '冲突检测', hint: '版本不可变、菜单/权限码/开关命名空间/主数据' },
  { code: 'SANDBOX', label: '沙箱试装', hint: '__sandbox__ 租户试装，不写正式安装记录' }
]

export const IMPORT_STATUS_META = {
  PENDING: { label: '排队中', tone: 'gray' },
  VALIDATING: { label: '校验中', tone: 'warn' },
  SANDBOX_RUNNING: { label: '沙箱试装中', tone: 'warn' },
  VALIDATED: { label: '校验通过', tone: 'ok' },
  SUCCEEDED: { label: '导入成功', tone: 'ok' },
  FAILED: { label: '导入失败', tone: 'bad' }
}

export const BUNDLE_STATUS_META = {
  VALIDATED: { label: '待评审', tone: 'warn' },
  REVIEWING: { label: '评审中', tone: 'warn' },
  APPROVED: { label: '评审通过', tone: 'ok' },
  REJECTED: { label: '评审驳回', tone: 'bad' },
  PUBLISHED: { label: '已发布', tone: 'ok' },
  DEPRECATED: { label: '已弃用', tone: 'gray' },
  REVOKED: { label: '已召回', tone: 'bad' }
}

export const CHANNELS = [
  { value: 'GA', label: 'GA（可售）' },
  { value: 'BETA', label: 'BETA（试点白名单）' },
  { value: 'INTERNAL', label: 'INTERNAL（内部验证）' }
]

// ReviewService.STAGES 与 REQUIRED_CHECKLIST（三阶段评审，任一阶段缺项即不通过）
export const REVIEW_STAGES = [
  {
    code: 'TECH_REVIEW',
    label: '技术评审',
    owner: '平台架构组',
    sla: '3 个工作日',
    checklist: [
      { code: 'manifestSchema', label: '清单 schema 合法' },
      { code: 'dependenciesClosed', label: '依赖闭合' },
      { code: 'permissionsRegistered', label: '权限码均已登记' },
      { code: 'menuRoutesRegistered', label: '菜单路由已注册' },
      { code: 'upgradePath', label: '升级/降级路径可验证' },
      { code: 'sandboxPassed', label: '沙箱试装通过' },
      { code: 'gapsDeclared', label: 'gaps.md 声明缺口' }
    ]
  },
  {
    code: 'SECURITY_REVIEW',
    label: '安全评审',
    owner: '安全组',
    sla: '5 个工作日',
    checklist: [
      { code: 'signatureValid', label: '签名有效' },
      { code: 'noExecutable', label: '无脚本/可执行文件' },
      { code: 'noPrivilegeEscalation', label: '无越权权限声明' },
      { code: 'noPiiInPackage', label: '包内无 PII 明文' },
      { code: 'egressWhitelist', label: '出口域名在白名单' },
      { code: 'sbom', label: '已提供 SBOM' }
    ]
  },
  {
    code: 'BUSINESS_REVIEW',
    label: '商务评审',
    owner: '产品规划 + 商务',
    sla: '3 个工作日',
    checklist: [
      { code: 'industryPricingAligned', label: '行业口径与定价一致' },
      { code: 'noDuplicateSelling', label: '与已有套件不重复售卖' },
      { code: 'demoReproducible', label: '客户案例/演示可复现' },
      { code: 'slaDefined', label: 'SLA 与支持边界明确' }
    ]
  }
]

export const REVIEW_DECISIONS = [
  { value: 'APPROVE', label: '通过' },
  { value: 'RETURN', label: '退回补件' },
  { value: 'REJECT', label: '驳回' }
]

const ERROR_HINTS = {
  FL130101: '套件包格式或清单非法，请按校验报告的 path 修正后重传。',
  FL130102: '校验和不符或验签失败，禁止重试；请核对制品来源与签名密钥。',
  FL130103: '存在版本/对象冲突（菜单复用、权限码未登记或并发编辑），需人工裁决或升级版本号。',
  FL130104: '升级预检未通过（失效覆盖或依赖不满足），请先修配置或补依赖。',
  FL130105: '沙箱试装失败，请查看步骤明细并修复后重新试装。',
  FL130106: '平台版本不兼容，请升级平台或改用兼容套件版本。',
  FL130107: '评审权限不足或阶段越权，请使用对应角色的账号。',
  FL130108: '导入/试装并发超限，请按 Retry-After 稍后重试。'
}

export function errorHint(code) {
  return ERROR_HINTS[code] || '请查看服务端返回的错误明细，或联系平台管理员。'
}

export function importStatusMeta(status) {
  return IMPORT_STATUS_META[status] || { label: status || '未知', tone: 'gray' }
}

export function bundleStatusMeta(status) {
  return BUNDLE_STATUS_META[status] || { label: status || '未知', tone: 'gray' }
}

export function stageView(stages, code) {
  return (stages || []).find(item => item.stage === code) || { stage: code, status: 'PENDING' }
}

export function importProgress(task) {
  const stages = task?.stages || []
  if (!stages.length) {
    return 0
  }
  const finished = stages.filter(item => ['PASSED', 'FAILED', 'SKIPPED'].includes(item.status)).length
  return Math.round((finished / stages.length) * 100)
}

export function isTerminalImport(status) {
  return ['SUCCEEDED', 'VALIDATED', 'FAILED'].includes(status)
}

export function summarizeReport(report) {
  if (!report) {
    return { passed: false, errors: [], warnings: [], unitDiff: null }
  }
  return {
    passed: Boolean(report.passed),
    errors: report.errors || [],
    warnings: report.warnings || [],
    unitDiff: report.unitDiff || null
  }
}

// 依据市场条目状态判断下一评审阶段；评审通过后条目保持 REVIEWING，需按顺序继续。
export function nextReviewStage(entry, approvals = []) {
  if (!entry) {
    return null
  }
  if (['REVOKED', 'DEPRECATED'].includes(entry.reviewStatus) || ['REVOKED', 'DEPRECATED'].includes(entry.status)) {
    return 'SECURITY_REVIEW'
  }
  const approved = new Set(approvals)
  return REVIEW_STAGES.find(stage => !approved.has(stage.code))?.code || null
}

export function reviewStageMeta(code) {
  return REVIEW_STAGES.find(stage => stage.code === code) || null
}

export function fullChecklist(stageCode) {
  const stage = reviewStageMeta(stageCode)
  if (!stage) {
    return {}
  }
  return Object.fromEntries(stage.checklist.map(item => [item.code, false]))
}

// 上传前置检查：文件名、体积；大小上限与 SuiteUploadService 一致（200MB）。
export function validateFlsuiteFile(file) {
  if (!file) {
    return '请选择 .flsuite 制品包'
  }
  if (!/^[A-Za-z0-9._-]+\.flsuite$/.test(file.name || '')) {
    return '文件名必须匹配 ^[A-Za-z0-9._-]+\\\\.flsuite$'
  }
  if (!file.size) {
    return '制品包为空'
  }
  if (file.size > MAX_ARCHIVE_BYTES) {
    return `单包不得超过 ${MAX_ARCHIVE_BYTES / 1024 / 1024}MB`
  }
  return ''
}

export async function sha256Hex(arrayBuffer) {
  if (!globalThis.crypto?.subtle) {
    throw new Error('当前浏览器不支持 Web Crypto，无法计算 sha256')
  }
  const digest = await globalThis.crypto.subtle.digest('SHA-256', arrayBuffer)
  return [...new Uint8Array(digest)].map(byte => byte.toString(16).padStart(2, '0')).join('')
}

export function formatBytes(bytes) {
  if (!bytes && bytes !== 0) {
    return '—'
  }
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`
}

export function formatDuration(ms) {
  if (ms === null || ms === undefined) {
    return '—'
  }
  if (ms < 1000) {
    return `${ms} ms`
  }
  return `${(ms / 1000).toFixed(2)} s`
}

export function exportFilename(exportView) {
  if (exportView?.downloadUrl) {
    const segment = String(exportView.downloadUrl).split('/').pop()
    if (segment) {
      return segment
    }
  }
  return `${exportView?.exportId || 'suite'}.flsuite`
}

// 发布前置：后端要求 reviewId 必须指向商务评审通过记录。
export function publishBlocker(entry, reviewId) {
  if (!entry) {
    return '请选择市场条目'
  }
  if (!reviewId || !String(reviewId).trim()) {
    return '发布必须关联商务评审通过记录（reviewId）'
  }
  return ''
}
