// 连接器控制台前端领域逻辑：对齐 fl-mid-integration 的 DTO 与错误语义。
// 纯函数放在这里，视图只做编排，测试可直接覆盖。

export const CONNECTOR_DOMAINS = [
  'HEALTHCARE',
  'RETAIL',
  'LOGISTICS',
  'OFFICE',
  'ERP',
  'FINANCE',
  'HR',
  'OTHER'
]

export const CONNECTOR_PROTOCOLS = ['REST', 'SOAP', 'JDBC', 'FILE', 'SFTP', 'MQ', 'HL7V2', 'FHIR']
export const CONNECTOR_DIRECTIONS = ['INBOUND', 'OUTBOUND', 'BIDIRECTIONAL']
export const AUTH_TYPES = ['NONE', 'API_KEY', 'BASIC', 'OAUTH2', 'BEARER', 'HMAC', 'AK_SK', 'CERT']
export const SYNC_POLICIES = ['SOURCE_WINS', 'TARGET_WINS', 'NEWEST_WINS', 'MANUAL']
export const DELETE_POLICIES = ['IGNORE', 'SOFT_DELETE', 'TOMBSTONE']
export const SYNC_MODES = ['DELTA', 'FULL', 'REPLAY_FAILED']

// TransformFunctions.WHITELIST（15 个，前端仅做提示，最终由服务端校验）
export const MAPPING_FUNCTIONS = [
  'trim',
  'upper',
  'lower',
  'dateFormat',
  'decimal',
  'divide',
  'multiply',
  'concat',
  'split',
  'substring',
  'codeMap',
  'lookup',
  'defaultIfNull',
  'mask',
  'encrypt'
]

export const INSTANCE_STATUS_META = {
  DRAFT: { label: '草稿', tone: 'gray' },
  ACTIVE: { label: '运行中', tone: 'ok' },
  DEGRADED: { label: '降级', tone: 'warn' },
  PAUSED: { label: '已暂停', tone: 'warn' },
  DISABLED: { label: '已停用', tone: 'gray' }
}

export const SYNC_JOB_STATUS_META = {
  ACTIVE: { label: '调度中', tone: 'ok' },
  PAUSED: { label: '已暂停', tone: 'gray' },
  RUNNING: { label: '执行中', tone: 'warn' },
  FAILED: { label: '失败', tone: 'bad' }
}

export const RUN_STATUS_META = {
  RUNNING: { label: '执行中', tone: 'warn' },
  SUCCEEDED: { label: '成功', tone: 'ok' },
  PARTIAL: { label: '部分成功', tone: 'warn' },
  FAILED: { label: '失败', tone: 'bad' },
  CANCELLED: { label: '已取消', tone: 'gray' }
}

export const DELIVERY_STATUS_META = {
  PENDING: { label: '待投递', tone: 'gray' },
  DELIVERING: { label: '投递中', tone: 'warn' },
  SUCCEEDED: { label: '成功', tone: 'ok' },
  RETRYING: { label: '重试中', tone: 'warn' },
  DEAD: { label: '死信', tone: 'bad' },
  DROPPED: { label: '已丢弃', tone: 'gray' }
}

export const DEAD_LETTER_STATUS_META = {
  OPEN: { label: '待处理', tone: 'bad' },
  REPLAYED: { label: '已重放', tone: 'ok' },
  DISCARDED: { label: '已丢弃', tone: 'gray' }
}

export const DEAD_LETTER_SOURCES = ['WEBHOOK', 'SYNC', 'EVENT']
export const WEBHOOK_EVENTS = ['created', 'updated', 'deleted', 'sync.failed', 'sync.succeeded']

export function statusMeta(map, status) {
  return map[status] || { label: status || '未知', tone: 'gray' }
}

export function emptyInstanceForm(connectorCode = '') {
  return {
    connectorCode,
    name: '',
    endpoint: '',
    authType: 'NONE',
    credentialText: '{}',
    networkProfile: 'PUBLIC',
    maxRequestsPerSecond: 10,
    maxConcurrency: 4,
    burst: 20,
    timezone: 'Asia/Shanghai',
    tagsText: ''
  }
}

export function parseJsonObject(text, label = 'JSON') {
  const raw = String(text ?? '').trim()
  if (!raw) {
    return {}
  }
  let parsed
  try {
    parsed = JSON.parse(raw)
  } catch (error) {
    throw new Error(`${label} 不是合法 JSON：${error.message}`)
  }
  if (!parsed || Array.isArray(parsed) || typeof parsed !== 'object') {
    throw new Error(`${label} 必须是 JSON 对象`)
  }
  return parsed
}

export function validateInstanceForm(form) {
  const errors = []
  if (!String(form.connectorCode || '').trim()) {
    errors.push('请选择连接器')
  }
  if (!String(form.name || '').trim()) {
    errors.push('实例名称必填')
  }
  if (!String(form.endpoint || '').trim()) {
    errors.push('接入地址必填')
  }
  try {
    parseJsonObject(form.credentialText, '凭据')
  } catch (error) {
    errors.push(error.message)
  }
  return errors
}

export function buildInstancePayload(form, { includeCredential = true } = {}) {
  const payload = {
    connectorCode: form.connectorCode,
    name: String(form.name || '').trim(),
    endpoint: String(form.endpoint || '').trim(),
    authType: form.authType || 'NONE',
    networkProfile: form.networkProfile || 'PUBLIC',
    timezone: form.timezone || 'Asia/Shanghai',
    rateLimit: {
      maxRequestsPerSecond: Number(form.maxRequestsPerSecond) || 1,
      maxConcurrency: Number(form.maxConcurrency) || 1,
      burst: Number(form.burst) || 1
    },
    tags: String(form.tagsText || '')
      .split(/[,\s]+/)
      .map(item => item.trim())
      .filter(Boolean)
  }
  if (includeCredential) {
    payload.credential = parseJsonObject(form.credentialText, '凭据')
  }
  return payload
}

export function emptySyncJobForm(objectCode = 'customer') {
  return {
    objectCode,
    direction: 'INBOUND',
    scheduleType: 'INTERVAL',
    intervalSeconds: 300,
    cron: '',
    lookbackMinutes: 30,
    pageSize: 100,
    conflictPolicy: 'NEWEST_WINS',
    deletePolicy: 'SOFT_DELETE',
    loopPreventionEnabled: true,
    loopPreventionWindowMinutes: 10
  }
}

export function buildSyncJobPayload(form) {
  const schedule = form.scheduleType === 'CRON'
    ? { type: 'CRON', cron: String(form.cron || '').trim() }
    : { type: 'INTERVAL', intervalSeconds: Number(form.intervalSeconds) || 300 }
  return {
    objectCode: String(form.objectCode || '').trim(),
    direction: form.direction,
    schedule,
    window: {
      lookbackMinutes: Number(form.lookbackMinutes) || 30,
      pageSize: Number(form.pageSize) || 100
    },
    conflictPolicy: form.conflictPolicy,
    deletePolicy: form.deletePolicy,
    loopPrevention: {
      enabled: Boolean(form.loopPreventionEnabled),
      windowMinutes: Number(form.loopPreventionWindowMinutes) || 10
    }
  }
}

export function emptyMappingRule() {
  return {
    source: '',
    target: '',
    transformsText: '[]',
    required: false,
    pii: false,
    onError: 'FAIL'
  }
}

export function emptyMappingForm(objectCode = '', direction = 'INBOUND') {
  return {
    objectCode,
    direction,
    version: 1,
    mode: 'UPSERT',
    idempotencyFieldsText: '',
    defaultsText: '{}',
    rules: [emptyMappingRule()]
  }
}

export function mappingFormFromDocument(document, fallbackObjectCode = '') {
  const doc = document || {}
  const rules = (doc.rules || []).map(rule => ({
    source: rule.source || '',
    target: rule.target || '',
    transformsText: JSON.stringify(rule.transforms || [], null, 2),
    required: Boolean(rule.required),
    pii: Boolean(rule.pii),
    onError: rule.onError || 'FAIL'
  }))
  return {
    objectCode: doc.objectCode || fallbackObjectCode,
    direction: doc.direction || 'INBOUND',
    version: Number(doc.version) || 1,
    mode: doc.mode || 'UPSERT',
    idempotencyFieldsText: (doc.idempotencyKey?.fields || []).join(','),
    defaultsText: JSON.stringify(doc.defaults || {}, null, 2),
    rules: rules.length ? rules : [emptyMappingRule()]
  }
}

export function buildMappingPayload(form) {
  const rules = (form.rules || []).map(rule => {
    let transforms
    try {
      transforms = JSON.parse(String(rule.transformsText || '[]'))
    } catch {
      throw new Error(`字段 ${rule.target || rule.source || '未命名'} 的 transforms 不是合法 JSON`)
    }
    if (!Array.isArray(transforms)) {
      throw new Error('transforms 必须是数组')
    }
    const unknown = transforms
      .map(item => item?.fn)
      .filter(fn => fn && !MAPPING_FUNCTIONS.includes(fn))
    if (unknown.length) {
      throw new Error(`函数不在白名单：${unknown.join(', ')}`)
    }
    return {
      source: String(rule.source || '').trim(),
      target: String(rule.target || '').trim(),
      transforms,
      required: Boolean(rule.required),
      pii: Boolean(rule.pii),
      onError: rule.onError || 'FAIL'
    }
  })
  const missingTarget = rules.find(rule => !rule.target)
  if (missingTarget) {
    throw new Error('每条映射规则都必须填写目标字段 target')
  }
  const fields = String(form.idempotencyFieldsText || '')
    .split(/[,\s]+/)
    .map(item => item.trim())
    .filter(Boolean)
  return {
    objectCode: String(form.objectCode || '').trim(),
    direction: form.direction,
    version: Number(form.version) || 1,
    mode: form.mode || 'UPSERT',
    idempotencyKey: { fields },
    rules,
    defaults: parseJsonObject(form.defaultsText, '默认值'),
    postConditions: []
  }
}

export function mappingStats(document) {
  const rules = document?.rules || []
  return {
    ruleCount: rules.length,
    requiredCount: rules.filter(rule => rule.required).length,
    piiCount: rules.filter(rule => rule.pii).length,
    transformCount: rules.reduce((sum, rule) => sum + (rule.transforms?.length || 0), 0)
  }
}

export function conflictResolutionLabel(resolution) {
  return resolution === 'REMOTE' ? '采用对端值' : '保留本地值'
}
