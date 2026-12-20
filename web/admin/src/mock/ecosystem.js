// 管理端生态控制台 mock：套件工厂 + 连接器 + 内部冲突裁决。
// 与 P7 后端接口同形，仅用于独立演示/自动化测试；生产构建默认走真实网关。

const STEP_INTERVAL = 360
const CATALOG_OBJECTS = [
  {
    objectCode: 'patient',
    name: '患者',
    direction: 'BIDIRECTIONAL',
    primaryKey: '$.id',
    watermarkField: '$.meta.lastUpdated',
    fields: [
      { path: '$.id', name: '患者主键', type: 'STRING', required: true, pii: false },
      { path: '$.identifier', name: '患者标识', type: 'STRING', required: true, pii: true },
      { path: '$.name.family', name: '姓名', type: 'STRING', required: true, pii: true },
      { path: '$.birthDate', name: '出生日期', type: 'DATE', required: false, pii: true },
      { path: '$.meta.lastUpdated', name: '更新时间', type: 'DATETIME', required: true, pii: false }
    ]
  },
  {
    objectCode: 'encounter',
    name: '就诊',
    direction: 'INBOUND',
    primaryKey: '$.id',
    watermarkField: '$.period.start',
    fields: [
      { path: '$.id', name: '就诊主键', type: 'STRING', required: true, pii: false },
      { path: '$.subject.reference', name: '患者引用', type: 'STRING', required: true, pii: false },
      { path: '$.period.start', name: '开始时间', type: 'DATETIME', required: true, pii: false }
    ]
  }
]

const DEFAULTS = {
  bundles: [
    {
      suiteCode: 'manufacturing',
      suiteName: '离散制造套件',
      industryCode: 'MANUFACTURING_DISCRETE',
      latestVersion: '1.4.0',
      channel: 'GA',
      status: 'PUBLISHED',
      installedTenantCount: 12
    },
    {
      suiteCode: 'healthcare',
      suiteName: '医疗服务套件',
      industryCode: 'HEALTHCARE',
      latestVersion: '1.2.0',
      channel: 'GA',
      status: 'REVIEWING',
      installedTenantCount: 4
    },
    {
      suiteCode: 'retail',
      suiteName: '零售连锁套件',
      industryCode: 'RETAIL',
      latestVersion: '0.9.0',
      channel: 'BETA',
      status: 'VALIDATED',
      installedTenantCount: 1
    }
  ],
  entries: [
    {
      entryId: 'ent_manufacturing_140',
      suiteCode: 'manufacturing',
      version: '1.4.0',
      title: '离散制造套件',
      industryCode: 'MANUFACTURING_DISCRETE',
      pricing: 'PAID',
      certified: true,
      installCount: 12,
      rating: 4.6,
      reviewStatus: 'PUBLISHED',
      listedAt: '2026-11-02T02:00:00.000Z'
    },
    {
      entryId: 'ent_healthcare_120',
      suiteCode: 'healthcare',
      version: '1.2.0',
      title: '医疗服务套件',
      industryCode: 'HEALTHCARE',
      pricing: 'PAID',
      certified: false,
      installCount: 4,
      rating: 4.2,
      reviewStatus: 'REVIEWING',
      listedAt: null
    },
    {
      entryId: 'ent_retail_090',
      suiteCode: 'retail',
      version: '0.9.0',
      title: '零售连锁套件',
      industryCode: 'RETAIL',
      pricing: 'FREE',
      certified: false,
      installCount: 1,
      rating: null,
      reviewStatus: 'VALIDATED',
      listedAt: null
    }
  ],
  catalog: [
    {
      connectorCode: 'his-fhir',
      name: 'HIS 医院信息系统（FHIR R4）',
      vendor: 'HL7 International',
      domain: 'HEALTHCARE',
      protocol: 'FHIR',
      direction: 'BIDIRECTIONAL',
      authTypes: ['OAUTH2', 'CERT'],
      certified: true,
      version: '1.0.0',
      status: 'ACTIVE',
      description: 'FHIR R4 标准资源双向同步，打通患者、就诊与医嘱。',
      objects: CATALOG_OBJECTS
    },
    {
      connectorCode: 'emr-doc',
      name: '电子病历文书',
      vendor: 'Fenglin',
      domain: 'HEALTHCARE',
      protocol: 'REST',
      direction: 'INBOUND',
      authTypes: ['HMAC'],
      certified: true,
      version: '1.0.0',
      status: 'ACTIVE',
      description: '病历文书结构化入站，按患者与就诊归档。',
      objects: [CATALOG_OBJECTS[1]]
    },
    {
      connectorCode: 'pos-rest',
      name: 'POS 零售收银',
      vendor: 'Fenglin',
      domain: 'RETAIL',
      protocol: 'REST',
      direction: 'INBOUND',
      authTypes: ['API_KEY'],
      certified: true,
      version: '1.1.0',
      status: 'ACTIVE',
      description: '零售流水近实时入站，用于销售与库存对账。',
      objects: [
        {
          objectCode: 'sale',
          name: '销售流水',
          direction: 'INBOUND',
          primaryKey: '$.saleNo',
          watermarkField: '$.occurredAt',
          fields: [
            { path: '$.saleNo', name: '流水号', type: 'STRING', required: true, pii: false },
            { path: '$.amount', name: '金额', type: 'DECIMAL', required: true, pii: false },
            { path: '$.occurredAt', name: '发生时间', type: 'DATETIME', required: true, pii: false }
          ]
        }
      ]
    },
    {
      connectorCode: 'erp-kingdee',
      name: '金蝶云星空',
      vendor: 'Kingdee',
      domain: 'ERP',
      protocol: 'REST',
      direction: 'BIDIRECTIONAL',
      authTypes: ['AK_SK'],
      certified: true,
      version: '1.0.0',
      status: 'ACTIVE',
      description: '客户、物料与供应商主数据双向同步。',
      objects: [
        {
          objectCode: 'customer',
          name: '客户',
          direction: 'BIDIRECTIONAL',
          primaryKey: '$.custId',
          watermarkField: '$.modifyTime',
          fields: [
            { path: '$.custId', name: '客户编码', type: 'STRING', required: true, pii: false },
            { path: '$.custName', name: '客户名称', type: 'STRING', required: true, pii: false },
            { path: '$.taxNo', name: '税号', type: 'STRING', required: false, pii: true },
            { path: '$.modifyTime', name: '更新时间', type: 'DATETIME', required: true, pii: false }
          ]
        }
      ]
    },
    {
      connectorCode: 'generic-rest',
      name: '通用 REST 接入',
      vendor: 'Fenglin',
      domain: 'OTHER',
      protocol: 'REST',
      direction: 'BIDIRECTIONAL',
      authTypes: ['NONE', 'API_KEY', 'BASIC', 'OAUTH2', 'BEARER'],
      certified: false,
      version: '1.0.0',
      status: 'ACTIVE',
      description: '任意 REST 对端的最小接入方式，需自行配置字段映射。',
      objects: [
        {
          objectCode: 'customer',
          name: '客户',
          direction: 'BIDIRECTIONAL',
          primaryKey: '$.id',
          watermarkField: '$.updatedAt',
          fields: [
            { path: '$.id', name: '主键', type: 'STRING', required: true, pii: false },
            { path: '$.name', name: '名称', type: 'STRING', required: true, pii: false },
            { path: '$.updatedAt', name: '更新时间', type: 'DATETIME', required: true, pii: false }
          ]
        }
      ]
    }
  ],
  instances: [
    {
      instanceId: 'inst_his_01',
      connectorCode: 'his-fhir',
      name: '市一院 HIS 生产',
      endpoint: 'https://his.example-hospital.cn/fhir/r4',
      status: 'ACTIVE',
      authType: 'OAUTH2',
      credentialFingerprint: 'sha256:9f2c…a71e',
      credentialRotatedAt: '2026-11-28T03:10:00.000Z',
      networkProfile: 'PRIVATE_VPC',
      rateLimit: { maxRequestsPerSecond: 20, maxConcurrency: 8, burst: 40 },
      timezone: 'Asia/Shanghai',
      tags: ['生产', 'FHIR'],
      health: { lastCheckAt: '2026-12-20T01:00:00.000Z', status: 'HEALTHY', message: 'OK' },
      createdAt: '2026-10-01T02:00:00.000Z',
      updatedAt: '2026-12-20T01:00:00.000Z'
    },
    {
      instanceId: 'inst_pos_01',
      connectorCode: 'pos-rest',
      name: '华东门店 POS',
      endpoint: 'https://pos.example-retail.cn/api',
      status: 'DEGRADED',
      authType: 'API_KEY',
      credentialFingerprint: 'sha256:31ab…5cd0',
      credentialRotatedAt: '2026-09-12T06:20:00.000Z',
      networkProfile: 'PUBLIC',
      rateLimit: { maxRequestsPerSecond: 5, maxConcurrency: 2, burst: 10 },
      timezone: 'Asia/Shanghai',
      tags: ['零售'],
      health: { lastCheckAt: '2026-12-20T00:40:00.000Z', status: 'DEGRADED', message: '401 凭据待轮换' },
      createdAt: '2026-08-02T02:00:00.000Z',
      updatedAt: '2026-12-20T00:40:00.000Z'
    }
  ],
  mappings: {
    'inst_his_01:patient:INBOUND': {
      objectCode: 'patient',
      direction: 'INBOUND',
      version: 3,
      mode: 'UPSERT',
      idempotencyKey: { fields: ['id'] },
      rules: [
        { source: 'id', target: 'patientNo', transforms: [], required: true, pii: false, onError: 'FAIL' },
        {
          source: 'name.family',
          target: 'patientName',
          transforms: [{ fn: 'trim', args: {} }],
          required: true,
          pii: true,
          onError: 'FAIL'
        },
        {
          source: 'birthDate',
          target: 'birthday',
          transforms: [{ fn: 'dateFormat', args: { out: 'yyyy-MM-dd' } }],
          required: false,
          pii: true,
          onError: 'SKIP'
        }
      ],
      defaults: { sourceSystem: 'HIS' },
      postConditions: []
    }
  },
  syncJobs: [
    {
      jobId: 'job_his_patient',
      instanceId: 'inst_his_01',
      objectCode: 'patient',
      direction: 'INBOUND',
      status: 'ACTIVE',
      schedule: { type: 'INTERVAL', intervalSeconds: 300 },
      cursor: { watermark: '2026-12-20T00:50:00.000Z', lastExternalId: 'pat_0193' },
      stats: {
        lastRunAt: '2026-12-20T01:00:00.000Z',
        lastSuccessAt: '2026-12-20T01:00:00.000Z',
        successRate24h: 99.2,
        lagSeconds: 42
      }
    },
    {
      jobId: 'job_pos_sale',
      instanceId: 'inst_pos_01',
      objectCode: 'sale',
      direction: 'INBOUND',
      status: 'PAUSED',
      schedule: { type: 'INTERVAL', intervalSeconds: 600 },
      cursor: { watermark: '2026-12-19T22:00:00.000Z', lastExternalId: 'sale_88213' },
      stats: {
        lastRunAt: '2026-12-19T22:00:00.000Z',
        lastSuccessAt: '2026-12-19T21:50:00.000Z',
        successRate24h: 86.4,
        lagSeconds: 10800
      }
    }
  ],
  runs: {
    job_his_patient: [
      {
        runId: 'run_his_001',
        jobId: 'job_his_patient',
        mode: 'DELTA',
        status: 'SUCCEEDED',
        counters: { read: 120, written: 118, skipped: 2, failed: 0, conflicts: 0 },
        startedAt: '2026-12-20T01:00:00.000Z',
        finishedAt: '2026-12-20T01:00:08.000Z',
        errorCode: null,
        errorMessage: null
      }
    ],
    job_pos_sale: [
      {
        runId: 'run_pos_001',
        jobId: 'job_pos_sale',
        mode: 'DELTA',
        status: 'PARTIAL',
        counters: { read: 300, written: 280, skipped: 5, failed: 15, conflicts: 2 },
        startedAt: '2026-12-19T22:00:00.000Z',
        finishedAt: '2026-12-19T22:00:31.000Z',
        errorCode: 'FL140104',
        errorMessage: '对端 429 限流，剩余记录转死信'
      }
    ]
  },
  subscriptions: [
    {
      subscriptionId: 'sub_his_patient',
      instanceId: 'inst_his_01',
      objectCode: 'patient',
      events: ['created', 'updated'],
      url: 'https://his.example-hospital.cn/hooks/fl',
      status: 'ACTIVE',
      secretLast4: 'c7d1',
      createdAt: '2026-10-02T02:00:00.000Z'
    }
  ],
  deliveries: [
    {
      deliveryId: 'dlv_0001',
      subscriptionId: 'sub_his_patient',
      eventId: 'evt_0001',
      status: 'SUCCEEDED',
      attempts: 1,
      nextAttemptAt: null,
      lastHttpStatus: 200,
      lastError: null,
      createdAt: '2026-12-20T01:00:01.000Z'
    },
    {
      deliveryId: 'dlv_0002',
      subscriptionId: 'sub_his_patient',
      eventId: 'evt_0002',
      status: 'DEAD',
      attempts: 8,
      nextAttemptAt: null,
      lastHttpStatus: 503,
      lastError: 'upstream unavailable',
      createdAt: '2026-12-19T18:00:00.000Z'
    }
  ],
  deadLetters: [
    {
      deadLetterId: 'dl_0001',
      source: 'WEBHOOK',
      refId: 'dlv_0002',
      errorCode: 'FL140104',
      errorMessage: '重试 8 次仍失败：503',
      payloadHash: 'sha256:aa11…',
      status: 'OPEN',
      attempts: 8,
      createdAt: '2026-12-19T18:00:00.000Z',
      replayedAt: null
    },
    {
      deadLetterId: 'dl_0002',
      source: 'SYNC',
      refId: 'run_pos_001',
      errorCode: 'FL140102',
      errorMessage: '字段 amount 类型不符',
      payloadHash: 'sha256:bb22…',
      status: 'OPEN',
      attempts: 1,
      createdAt: '2026-12-19T22:00:20.000Z',
      replayedAt: null
    }
  ],
  conflicts: [
    {
      conflictId: 'cf_0001',
      jobId: 'job_pos_sale',
      objectCode: 'sale',
      externalId: 'sale_88213',
      fieldCode: '',
      localValue: '{"amount":128.00,"status":"CONFIRMED"}',
      remoteValue: '{"amount":138.00,"status":"CONFIRMED"}',
      status: 'OPEN',
      createdAt: '2026-12-19T22:00:18.000Z'
    }
  ]
}

const IMPORT_STAGES = ['FORMAT', 'SIGNATURE', 'SCHEMA', 'DEPENDENCY', 'CONFLICT', 'SANDBOX']

function fail(status, code, message, details = null) {
  const error = new Error(message)
  error.status = status
  error.code = code
  error.details = details
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    query[key] = value
  })
  return { pathname: rawPath, query }
}

function paginate(items, query) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || 20)
  return {
    items: items.slice((page - 1) * size, (page - 1) * size + size),
    page: { page, size, total: items.length }
  }
}

function nowIso(offset = 0) {
  return new Date(Date.now() + offset).toISOString()
}

export function createEcosystemSeed() {
  return clone(DEFAULTS)
}

export function createEcosystemTransport(options = {}) {
  const state = options.seed ? clone(options.seed) : createEcosystemSeed()
  state.uploads = state.uploads || {}
  state.imports = state.imports || {}
  state.reviews = state.reviews || {}
  state.exports = state.exports || {}
  const latency = options.delay ?? 120

  function initialStages() {
    return IMPORT_STAGES.map(stage => ({ stage, status: 'PENDING', message: null, durationMs: 0 }))
  }

  function advanceImport(task) {
    if (['SUCCEEDED', 'FAILED', 'VALIDATED'].includes(task.status)) {
      return task
    }
    const elapsed = Date.now() - task._startedMs
    const index = Math.floor(elapsed / STEP_INTERVAL)
    const failing = task._failAt
    if (failing !== null && index >= failing) {
      task.stages = task.stages.map((stage, i) => {
        if (i < failing) {
          return { ...stage, status: 'PASSED', message: '通过', durationMs: 120 }
        }
        if (i === failing) {
          return { ...stage, status: 'FAILED', message: task._failMessage, durationMs: 90 }
        }
        return { ...stage, status: 'SKIPPED', message: '前序步骤失败', durationMs: 0 }
      })
      task.status = 'FAILED'
      task.finishedAt = nowIso()
      task.report = {
        passed: false,
        errors: [{ code: task._failCode, path: IMPORT_STAGES[failing], message: task._failMessage, severity: 'ERROR' }],
        warnings: [],
        unitDiff: null
      }
      return task
    }
    if (index >= IMPORT_STAGES.length) {
      task.stages = task.stages.map(stage => ({
        ...stage,
        status: 'PASSED',
        message: '通过',
        durationMs: 140
      }))
      task.status = 'SUCCEEDED'
      task.finishedAt = nowIso()
      task.report = {
        passed: true,
        errors: [],
        warnings: [],
        unitDiff: { added: ['P0-1', 'P0-4'], removed: [], changed: [] }
      }
      promoteImport(task)
      return task
    }
    task.stages = task.stages.map((stage, i) => {
      if (i < index) {
        return { ...stage, status: 'PASSED', message: '通过', durationMs: 130 }
      }
      if (i === index) {
        return { ...stage, status: 'RUNNING', message: '执行中', durationMs: 0 }
      }
      return { ...stage, status: 'PENDING', message: null, durationMs: 0 }
    })
    task.status = index >= 5 ? 'SANDBOX_RUNNING' : 'VALIDATING'
    return task
  }

  function promoteImport(task) {
    task.suiteCode = task._suiteCode
    task.version = task._version
    const existed = state.bundles.find(item => item.suiteCode === task._suiteCode)
    if (existed) {
      existed.latestVersion = task._version
      existed.status = 'VALIDATED'
      existed.channel = task._channel
    } else {
      state.bundles.push({
        suiteCode: task._suiteCode,
        suiteName: task._suiteName,
        industryCode: task._industryCode,
        latestVersion: task._version,
        channel: task._channel,
        status: 'VALIDATED',
        installedTenantCount: 0
      })
    }
    let entry = state.entries.find(
      item => item.suiteCode === task._suiteCode && item.version === task._version
    )
    if (!entry) {
      entry = {
        entryId: `ent_${task._suiteCode}_${task._version.replace(/\./g, '')}`,
        suiteCode: task._suiteCode,
        version: task._version,
        title: task._suiteName,
        industryCode: task._industryCode,
        pricing: 'FREE',
        certified: false,
        installCount: 0,
        rating: null,
        reviewStatus: task._submitForReview ? 'REVIEWING' : 'VALIDATED',
        listedAt: null
      }
      state.entries.push(entry)
    } else if (task._submitForReview) {
      entry.reviewStatus = 'REVIEWING'
    }
    if (task._submitForReview) {
      task._suggestedStage = 'TECH_REVIEW'
    }
  }

  function publicImport(task) {
    const { _startedMs, _failAt, _failCode, _failMessage, _suiteCode, _suiteName, _version,
      _channel, _industryCode, _submitForReview, ...rest } = task
    return clone(rest)
  }

  function findInstance(instanceId) {
    return state.instances.find(item => item.instanceId === instanceId)
  }

  function mappingKey(instanceId, objectCode, direction) {
    return `${instanceId}:${objectCode}:${direction || 'INBOUND'}`
  }

  function catalogItem(def) {
    return {
      connectorCode: def.connectorCode,
      name: def.name,
      vendor: def.vendor,
      domain: def.domain,
      protocol: def.protocol,
      direction: def.direction,
      authTypes: def.authTypes,
      objectCount: (def.objects || []).length,
      certified: def.certified,
      version: def.version
    }
  }

  function applyRule(rule, source) {
    const path = String(rule.source || '').split('.')
    let value = source
    for (const key of path) {
      value = value == null ? null : value[key]
    }
    for (const transform of rule.transforms || []) {
      if (transform.fn === 'trim' && typeof value === 'string') {
        value = value.trim()
      } else if (transform.fn === 'upper' && typeof value === 'string') {
        value = value.toUpperCase()
      } else if (transform.fn === 'lower' && typeof value === 'string') {
        value = value.toLowerCase()
      }
    }
    return value
  }

  async function handle(path, { method = 'GET', body, binary } = {}) {
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const payload = body || {}
    if (latency) {
      await new Promise(resolve => setTimeout(resolve, latency))
    }

    // ------------------------------------------------------------ 套件制品
    if (pathname === '/api/admin/suite-bundles' && verb === 'GET') {
      const keyword = String(query.q || '').trim().toLowerCase()
      const items = state.bundles.filter(item => {
        if (query.channel && item.channel !== query.channel) return false
        if (query.status && item.status !== query.status) return false
        if (keyword && !`${item.suiteCode} ${item.suiteName}`.toLowerCase().includes(keyword)) return false
        return true
      })
      return paginate(clone(items), query)
    }

    if (pathname === '/api/admin/suite-bundles/uploads' && verb === 'POST') {
      if (!/^[A-Za-z0-9._-]+\.flsuite$/.test(payload.fileName || '')) {
        throw fail(400, 'FL130101', '文件名必须匹配 ^[A-Za-z0-9._-]+\\\\.flsuite$')
      }
      if (!payload.sizeBytes || !/^[a-f0-9]{64}$/.test(payload.sha256 || '')) {
        throw fail(400, 'FL130101', 'sizeBytes / sha256 非法')
      }
      const uploadId = `upl_${Date.now().toString(36)}`
      state.uploads[uploadId] = {
        uploadId,
        fileName: payload.fileName,
        sizeBytes: payload.sizeBytes,
        sha256: payload.sha256,
        status: 'PENDING'
      }
      return {
        uploadId,
        uploadUrl: `/api/admin/suite-bundles/uploads/${uploadId}/content`,
        expiresAt: nowIso(86400000)
      }
    }

    const uploadMatch = pathname.match(/^\/api\/admin\/suite-bundles\/uploads\/([^/]+)\/content$/)
    if (uploadMatch && verb === 'PUT') {
      const upload = state.uploads[uploadMatch[1]]
      if (!upload) throw fail(404, 'FL100404', '上传记录不存在')
      const size = binary?.size ?? binary?.byteLength ?? 0
      if (size !== upload.sizeBytes) {
        throw fail(400, 'FL130101', '上传大小与登记不一致')
      }
      upload.status = 'UPLOADED'
      return { uploadId: upload.uploadId, uploadUrl: null, expiresAt: null }
    }

    if (pathname === '/api/admin/suite-bundles/imports' && verb === 'POST') {
      const upload = state.uploads[payload.uploadId]
      if (!upload || upload.status !== 'UPLOADED') {
        throw fail(409, 'FL130103', '上传尚未完成，不能导入')
      }
      const importId = `imp_${Date.now().toString(36)}`
      const invalid = /invalid/i.test(upload.fileName)
      const task = {
        importId,
        suiteCode: null,
        version: null,
        status: 'PENDING',
        stages: initialStages(),
        report: null,
        startedAt: nowIso(),
        finishedAt: null,
        _startedMs: Date.now(),
        _failAt: invalid ? 1 : null,
        _failCode: 'FL130102',
        _failMessage: '文件校验和不符：contents/menus.json',
        _suiteCode: invalid ? 'demo-invalid' : 'manufacturing',
        _suiteName: invalid ? '演示非法套件' : '离散制造套件',
        _version: invalid ? '9.9.9' : `1.${4 + Object.keys(state.imports).length}.0`,
        _channel: payload.channel || 'GA',
        _industryCode: 'MANUFACTURING_DISCRETE',
        _submitForReview: Boolean(payload.submitForReview)
      }
      state.imports[importId] = task
      return publicImport(advanceImport(task))
    }

    const importMatch = pathname.match(/^\/api\/admin\/suite-bundles\/imports\/([^/]+)$/)
    if (importMatch && verb === 'GET') {
      const task = state.imports[importMatch[1]]
      if (!task) throw fail(404, 'FL100404', '导入任务不存在')
      return publicImport(advanceImport(task))
    }

    const validateMatch = pathname.match(
      /^\/api\/admin\/suite-bundles\/([^/]+)\/versions\/([^/]+)\/validate$/
    )
    if (validateMatch && verb === 'POST') {
      return {
        passed: true,
        errors: [],
        warnings: [],
        unitDiff: { added: [], removed: [], changed: ['P0-4'] }
      }
    }

    const dryRunMatch = pathname.match(
      /^\/api\/admin\/suite-bundles\/([^/]+)\/versions\/([^/]+)\/dry-run$/
    )
    if (dryRunMatch && verb === 'POST') {
      return {
        dryRunId: `dry_${Date.now().toString(36)}`,
        status: 'SUCCEEDED',
        sandboxTenantId: payload.dryRunTenantId || '__sandbox__',
        steps: [
          { stepCode: 'MENU_RENDER', status: 'PASSED', durationMs: 42, message: '菜单树可渲染' },
          { stepCode: 'ROLE_RESOLVE', status: 'PASSED', durationMs: 31, message: '角色权限可解析' },
          { stepCode: 'MASTER_DATA', status: 'PASSED', durationMs: 88, message: '主数据导入通过' },
          { stepCode: 'KPI_COMPILE', status: 'PASSED', durationMs: 26, message: 'KPI 公式可编译' },
          { stepCode: 'SAMPLE_OPEN', status: 'PASSED', durationMs: 18, message: '示例单据可打开' }
        ],
        menuPreview: [
          { menuId: 'mfg.root', name: '生产制造', children: [
            { menuId: 'mfg.plan', name: '生产计划' },
            { menuId: 'mfg.exec', name: '车间执行' }
          ] },
          { menuId: 'mfg.quality', name: '质量管理', children: [] }
        ]
      }
    }

    const publishMatch = pathname.match(
      /^\/api\/admin\/suite-bundles\/([^/]+)\/versions\/([^/]+)\/publish$/
    )
    if (publishMatch && verb === 'POST') {
      const suiteCode = decodeURIComponent(publishMatch[1])
      const version = decodeURIComponent(publishMatch[2])
      const review = state.reviews[payload.reviewId]
      if (!review || review.stage !== 'BUSINESS_REVIEW' || review.status !== 'APPROVED') {
        throw fail(403, 'FL130107', '发布需要商务评审通过记录')
      }
      const bundle = state.bundles.find(item => item.suiteCode === suiteCode)
      if (bundle) {
        bundle.status = 'PUBLISHED'
        bundle.latestVersion = version
      }
      const entry = state.entries.find(item => item.suiteCode === suiteCode && item.version === version)
      if (entry) {
        entry.reviewStatus = 'PUBLISHED'
        entry.listedAt = nowIso()
      }
      return {
        suiteCode,
        version,
        channel: bundle?.channel || 'GA',
        status: 'PUBLISHED',
        checksum: 'sha256:6c7b8f0d3e5a2b1c9d4e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b7c',
        signatureKeyId: 'key-platform-01',
        minPlatformVersion: '5.0.0',
        unitCount: 24,
        menuCount: 86,
        publishedAt: nowIso(),
        createdAt: nowIso(-86400000)
      }
    }

    const deprecateMatch = pathname.match(
      /^\/api\/admin\/suite-bundles\/([^/]+)\/versions\/([^/]+)\/deprecate$/
    )
    if (deprecateMatch && verb === 'POST') {
      if (!String(payload.reason || '').trim()) {
        throw fail(400, 'FL130101', '弃用/召回必须填写原因')
      }
      const suiteCode = decodeURIComponent(deprecateMatch[1])
      const version = decodeURIComponent(deprecateMatch[2])
      const status = payload.revoke ? 'REVOKED' : 'DEPRECATED'
      const bundle = state.bundles.find(item => item.suiteCode === suiteCode)
      if (bundle) bundle.status = status
      const entry = state.entries.find(item => item.suiteCode === suiteCode && item.version === version)
      if (entry) entry.reviewStatus = status
      return {
        suiteCode,
        version,
        channel: bundle?.channel || 'GA',
        status,
        checksum: 'sha256:deprecated',
        signatureKeyId: 'key-platform-01',
        minPlatformVersion: '5.0.0',
        unitCount: 24,
        menuCount: 86,
        publishedAt: nowIso(-86400000),
        createdAt: nowIso(-172800000)
      }
    }

    const exportMatch = pathname.match(
      /^\/api\/admin\/suite-bundles\/([^/]+)\/versions\/([^/]+)\/export$/
    )
    if (exportMatch && verb === 'POST') {
      const exportId = `exp_${Date.now().toString(36)}`
      state.exports[exportId] = {
        filename: `${decodeURIComponent(exportMatch[1])}-${decodeURIComponent(exportMatch[2])}.flsuite`
      }
      return {
        exportId,
        status: 'SUCCEEDED',
        downloadUrl: `/api/admin/suite-bundles/exports/${exportId}/download`,
        sha256: 'sha256:9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b',
        expiresAt: nowIso(86400000)
      }
    }

    // ------------------------------------------------------------ 市场与评审
    if (pathname === '/api/admin/suite-market/entries' && verb === 'GET') {
      const items = state.entries.filter(entry => {
        if (query.industryCode && entry.industryCode !== query.industryCode) return false
        if (query.pricing && entry.pricing !== query.pricing) return false
        return true
      })
      return paginate(clone(items), query)
    }

    const reviewMatch = pathname.match(/^\/api\/admin\/suite-market\/entries\/([^/]+)\/reviews$/)
    if (reviewMatch && verb === 'POST') {
      const entry = state.entries.find(item => item.entryId === reviewMatch[1])
      if (!entry) throw fail(403, 'FL130107', '市场条目不存在')
      if (!['TECH_REVIEW', 'SECURITY_REVIEW', 'BUSINESS_REVIEW'].includes(payload.stage)) {
        throw fail(403, 'FL130107', '评审阶段非法')
      }
      if (payload.decision === 'APPROVE') {
        const required = {
          TECH_REVIEW: ['manifestSchema', 'dependenciesClosed', 'permissionsRegistered',
            'menuRoutesRegistered', 'upgradePath', 'sandboxPassed', 'gapsDeclared'],
          SECURITY_REVIEW: ['signatureValid', 'noExecutable', 'noPrivilegeEscalation',
            'noPiiInPackage', 'egressWhitelist', 'sbom'],
          BUSINESS_REVIEW: ['industryPricingAligned', 'noDuplicateSelling',
            'demoReproducible', 'slaDefined']
        }[payload.stage]
        const missing = required.filter(code => !payload.checklist?.[code])
        if (missing.length) {
          throw fail(409, 'FL130103', `评审清单存在未通过项，不能通过：${missing.join(',')}`)
        }
      }
      const reviewId = `rev_${Date.now().toString(36)}`
      const status = payload.decision === 'APPROVE' ? 'APPROVED'
        : payload.decision === 'REJECT' ? 'REJECTED' : 'RETURNED'
      state.reviews[reviewId] = {
        reviewId,
        entryId: entry.entryId,
        suiteCode: entry.suiteCode,
        version: entry.version,
        stage: payload.stage,
        status
      }
      entry.reviewStatus = status === 'APPROVED' ? 'REVIEWING'
        : status === 'REJECTED' ? 'REJECTED' : 'VALIDATED'
      return {
        reviewId,
        entryId: entry.entryId,
        stage: payload.stage,
        status,
        reviewer: 'mock-admin',
        comment: payload.comment || '',
        updatedAt: nowIso()
      }
    }

    // ------------------------------------------------------------ 连接器目录
    if (pathname === '/api/admin/connectors/catalog' && verb === 'GET') {
      const items = state.catalog.filter(item => {
        if (query.domain && item.domain !== query.domain) return false
        if (query.protocol && item.protocol !== query.protocol) return false
        if (query.direction && item.direction !== query.direction) return false
        return true
      }).map(catalogItem)
      return paginate(items, query)
    }

    const catalogMatch = pathname.match(/^\/api\/admin\/connectors\/catalog\/([^/]+)$/)
    if (catalogMatch && verb === 'GET') {
      const def = state.catalog.find(item => item.connectorCode === decodeURIComponent(catalogMatch[1]))
      if (!def) throw fail(404, 'FL100404', '连接器不存在')
      return clone(def)
    }

    // ------------------------------------------------------------ 实例
    if (pathname === '/api/admin/connectors/instances' && verb === 'GET') {
      const items = state.instances.filter(item => {
        if (query.status && item.status !== query.status) return false
        if (query.connectorCode && item.connectorCode !== query.connectorCode) return false
        return true
      })
      return paginate(clone(items), query)
    }

    if (pathname === '/api/admin/connectors/instances' && verb === 'POST') {
      const def = state.catalog.find(item => item.connectorCode === payload.connectorCode)
      if (!def) throw fail(404, 'FL100404', '连接器不存在')
      if (!payload.name || !payload.endpoint) {
        throw fail(422, 'FL140101', '实例名称与接入地址必填')
      }
      const instance = {
        instanceId: `inst_${Date.now().toString(36)}`,
        connectorCode: payload.connectorCode,
        name: payload.name,
        endpoint: payload.endpoint,
        status: 'DRAFT',
        authType: payload.authType || 'NONE',
        credentialFingerprint: 'sha256:mock…0001',
        credentialRotatedAt: null,
        networkProfile: payload.networkProfile || 'PUBLIC',
        rateLimit: payload.rateLimit || { maxRequestsPerSecond: 5, maxConcurrency: 2, burst: 10 },
        timezone: payload.timezone || 'Asia/Shanghai',
        tags: payload.tags || [],
        health: { lastCheckAt: null, status: 'UNKNOWN', message: null },
        createdAt: nowIso(),
        updatedAt: nowIso()
      }
      state.instances.push(instance)
      return clone(instance)
    }

    const instanceMatch = pathname.match(/^\/api\/admin\/connectors\/instances\/([^/]+)$/)
    if (instanceMatch) {
      const instance = findInstance(instanceMatch[1])
      if (!instance) throw fail(404, 'FL100404', '连接器实例不存在')
      if (verb === 'GET') return clone(instance)
      if (verb === 'PUT') {
        Object.assign(instance, payload, { updatedAt: nowIso() })
        return clone(instance)
      }
      if (verb === 'DELETE') {
        instance.status = 'DISABLED'
        instance.updatedAt = nowIso()
        return null
      }
    }

    const testMatch = pathname.match(/^\/api\/admin\/connectors\/instances\/([^/]+)\/test-connection$/)
    if (testMatch && verb === 'POST') {
      const instance = findInstance(testMatch[1])
      if (!instance) throw fail(404, 'FL100404', '连接器实例不存在')
      const degraded = instance.status === 'DEGRADED'
      return {
        ok: !degraded,
        latencyMs: degraded ? 880 : 126,
        checks: [
          { name: 'CONNECT', ok: true, message: 'TCP/TLS 连接成功' },
          { name: 'AUTH', ok: !degraded, message: degraded ? '401 凭据失效' : '凭据有效' },
          { name: 'SCHEMA', ok: true, message: '对象模型匹配' }
        ],
        sampleCount: 1
      }
    }

    const rotateMatch = pathname.match(
      /^\/api\/admin\/connectors\/instances\/([^/]+)\/credentials\/rotate$/
    )
    if (rotateMatch && verb === 'POST') {
      const instance = findInstance(rotateMatch[1])
      if (!instance) throw fail(404, 'FL100404', '连接器实例不存在')
      if (!payload.authType || !payload.credential) {
        throw fail(422, 'FL140101', 'authType 与 credential 必填')
      }
      instance.authType = payload.authType
      instance.credentialFingerprint = `sha256:${Math.random().toString(16).slice(2, 6)}…rot1`
      instance.credentialRotatedAt = nowIso()
      return {
        credentialFingerprint: instance.credentialFingerprint,
        rotatedAt: instance.credentialRotatedAt,
        oldCredentialExpiresAt: nowIso((Number(payload.overlapMinutes) || 10) * 60000)
      }
    }

    // ------------------------------------------------------------ 映射
    const mappingMatch = pathname.match(
      /^\/api\/admin\/connectors\/instances\/([^/]+)\/mappings\/([^/]+)(\/preview|\/validate)?$/
    )
    if (mappingMatch) {
      const instance = findInstance(mappingMatch[1])
      if (!instance) throw fail(404, 'FL100404', '连接器实例不存在')
      const objectCode = decodeURIComponent(mappingMatch[2])
      const action = mappingMatch[3]
      const direction = payload.direction || query.direction || 'INBOUND'
      const key = mappingKey(instance.instanceId, objectCode, direction)
      if (action === '/preview' && verb === 'POST') {
        const doc = state.mappings[key] || { rules: [], defaults: {} }
        const limit = Math.min(20, Number(payload.limit) || 10)
        const rows = Array.from({ length: Math.min(limit, 3) }, (_, index) => {
          const source = {
            id: `pat_${1000 + index}`,
            name: { family: ` 患者${index + 1} ` },
            birthDate: '1990-01-0' + ((index % 9) + 1)
          }
          const target = {}
          const errors = []
          for (const rule of doc.rules || []) {
            if (!rule.target) continue
            const value = applyRule(rule, source)
            if (rule.required && (value === null || value === undefined || value === '')) {
              errors.push(`${rule.source} 必填但为空`)
            }
            target[rule.target] = value
          }
          return { source, target, errors }
        })
        const failed = rows.filter(row => row.errors.length).length
        return { sampled: rows.length, mapped: rows.length - failed, failed, rows }
      }
      if (action === '/validate' && verb === 'POST') {
        const doc = state.mappings[key]
        if (!doc) throw fail(404, 'FL100404', '映射不存在')
        const errors = []
        const warnings = []
        for (const rule of doc.rules || []) {
          if (!rule.target) {
            errors.push({ sourcePath: rule.source, targetField: '', reason: '目标字段为空' })
          }
          for (const transform of rule.transforms || []) {
            if (!['trim', 'upper', 'lower', 'dateFormat', 'decimal', 'divide', 'multiply',
              'concat', 'split', 'substring', 'codeMap', 'lookup', 'defaultIfNull', 'mask',
              'encrypt'].includes(transform.fn)) {
              errors.push({ sourcePath: rule.source, targetField: rule.target, reason: `函数不在白名单：${transform.fn}` })
            }
          }
          if (rule.pii && !(rule.transforms || []).some(item => ['mask', 'encrypt'].includes(item.fn))) {
            warnings.push(`${rule.target} 标记 PII 但未配置脱敏/加密`)
          }
        }
        return { passed: errors.length === 0, errors, warnings }
      }
      if (verb === 'GET') {
        const doc = state.mappings[key]
        if (!doc) throw fail(404, 'FL100404', '尚无生效映射')
        return clone(doc)
      }
      if (verb === 'PUT') {
        const saved = {
          ...clone(payload),
          objectCode,
          direction,
          version: Number(payload.version) || 1
        }
        state.mappings[key] = saved
        return clone(saved)
      }
    }

    // ------------------------------------------------------------ 同步任务
    const syncJobsMatch = pathname.match(
      /^\/api\/admin\/connectors\/instances\/([^/]+)\/sync-jobs$/
    )
    if (syncJobsMatch) {
      const instance = findInstance(syncJobsMatch[1])
      if (!instance) throw fail(404, 'FL100404', '连接器实例不存在')
      if (verb === 'GET') {
        return {
          items: clone(state.syncJobs.filter(job => job.instanceId === instance.instanceId))
        }
      }
      if (verb === 'POST') {
        if (!payload.objectCode || !payload.direction) {
          throw fail(422, 'FL140101', 'objectCode / direction 必填')
        }
        const job = {
          jobId: `job_${Date.now().toString(36)}`,
          instanceId: instance.instanceId,
          objectCode: payload.objectCode,
          direction: payload.direction,
          status: 'ACTIVE',
          schedule: payload.schedule || { type: 'INTERVAL', intervalSeconds: 300 },
          cursor: { watermark: null, lastExternalId: null },
          stats: { lastRunAt: null, lastSuccessAt: null, successRate24h: 100, lagSeconds: 0 }
        }
        state.syncJobs.push(job)
        state.runs[job.jobId] = []
        return clone(job)
      }
    }

    const syncRunMatch = pathname.match(/^\/api\/admin\/connectors\/sync-jobs\/([^/]+)\/runs$/)
    if (syncRunMatch) {
      const job = state.syncJobs.find(item => item.jobId === syncRunMatch[1])
      if (!job) throw fail(404, 'FL100404', '同步任务不存在')
      if (verb === 'POST') {
        if (job.status === 'RUNNING') {
          throw fail(409, 'FL140103', '任务执行中')
        }
        const run = {
          runId: `run_${Date.now().toString(36)}`,
          jobId: job.jobId,
          mode: payload.mode || 'DELTA',
          status: 'SUCCEEDED',
          counters: { read: 48, written: 47, skipped: 1, failed: 0, conflicts: 0 },
          startedAt: nowIso(),
          finishedAt: nowIso(3000),
          errorCode: null,
          errorMessage: null
        }
        state.runs[job.jobId] = [run, ...(state.runs[job.jobId] || [])]
        job.stats = { ...job.stats, lastRunAt: run.startedAt, lastSuccessAt: run.finishedAt, lagSeconds: 3 }
        return clone(run)
      }
      if (verb === 'GET') {
        const items = state.runs[job.jobId] || []
        const filtered = query.status ? items.filter(item => item.status === query.status) : items
        return paginate(clone(filtered), query)
      }
    }

    const pauseMatch = pathname.match(/^\/api\/admin\/connectors\/sync-jobs\/([^/]+)\/pause$/)
    if (pauseMatch && verb === 'POST') {
      const job = state.syncJobs.find(item => item.jobId === pauseMatch[1])
      if (!job) throw fail(404, 'FL100404', '同步任务不存在')
      job.status = 'PAUSED'
      return clone(job)
    }

    // ------------------------------------------------------------ Webhook / 死信
    const webhookMatch = pathname.match(/^\/api\/admin\/connectors\/instances\/([^/]+)\/webhooks$/)
    if (webhookMatch) {
      const instance = findInstance(webhookMatch[1])
      if (!instance) throw fail(404, 'FL100404', '连接器实例不存在')
      if (verb === 'GET') {
        return {
          items: clone(state.subscriptions.filter(item => item.instanceId === instance.instanceId))
        }
      }
      if (verb === 'POST') {
        if (!payload.url || !/^https:\/\//.test(payload.url)) {
          throw fail(422, 'FL140101', 'Webhook 目标地址必须是 https')
        }
        const subscription = {
          subscriptionId: `sub_${Date.now().toString(36)}`,
          instanceId: instance.instanceId,
          objectCode: payload.objectCode,
          events: payload.events || [],
          url: payload.url,
          status: 'ACTIVE',
          secretLast4: 'a9f2',
          secret: `whsec_mock_${Math.random().toString(36).slice(2, 18)}`,
          createdAt: nowIso()
        }
        state.subscriptions.push(subscription)
        return clone(subscription)
      }
    }

    if (pathname === '/api/admin/connectors/webhook-deliveries' && verb === 'GET') {
      const items = state.deliveries.filter(item => {
        if (query.subscriptionId && item.subscriptionId !== query.subscriptionId) return false
        if (query.status && item.status !== query.status) return false
        return true
      })
      return paginate(clone(items), query)
    }

    const replayDeliveryMatch = pathname.match(
      /^\/api\/admin\/connectors\/webhook-deliveries\/([^/]+)\/replay$/
    )
    if (replayDeliveryMatch && verb === 'POST') {
      const delivery = state.deliveries.find(item => item.deliveryId === replayDeliveryMatch[1])
      if (!delivery) throw fail(404, 'FL100404', '投递记录不存在')
      if (delivery.status === 'DELIVERING') throw fail(409, 'FL140103', '投递进行中')
      delivery.status = 'SUCCEEDED'
      delivery.attempts += 1
      delivery.lastHttpStatus = 200
      delivery.lastError = null
      return clone(delivery)
    }

    if (pathname === '/api/admin/connectors/dead-letters' && verb === 'GET') {
      const items = state.deadLetters.filter(item => {
        if (query.source && item.source !== query.source) return false
        if (query.status && item.status !== query.status) return false
        return true
      })
      return paginate(clone(items), query)
    }

    const replayDeadMatch = pathname.match(
      /^\/api\/admin\/connectors\/dead-letters\/([^/]+)\/replay$/
    )
    if (replayDeadMatch && verb === 'POST') {
      const item = state.deadLetters.find(letter => letter.deadLetterId === replayDeadMatch[1])
      if (!item) throw fail(404, 'FL100404', '死信不存在')
      item.status = 'REPLAYED'
      item.replayedAt = nowIso()
      return clone(item)
    }

    const discardDeadMatch = pathname.match(
      /^\/api\/admin\/connectors\/dead-letters\/([^/]+)\/discard$/
    )
    if (discardDeadMatch && verb === 'POST') {
      if (!String(payload.reason || '').trim()) {
        throw fail(422, 'FL140101', '丢弃原因必填')
      }
      const item = state.deadLetters.find(letter => letter.deadLetterId === discardDeadMatch[1])
      if (!item) throw fail(404, 'FL100404', '死信不存在')
      item.status = 'DISCARDED'
      return clone(item)
    }

    // ------------------------------------------------------------ 内部冲突裁决
    if (pathname === '/api/internal/integration/conflicts' && verb === 'GET') {
      return { items: clone(state.conflicts.filter(item => item.status === 'OPEN')) }
    }

    const resolveMatch = pathname.match(
      /^\/api\/internal\/integration\/conflicts\/([^/]+)\/resolve$/
    )
    if (resolveMatch && verb === 'POST') {
      const item = state.conflicts.find(conflict => conflict.conflictId === resolveMatch[1])
      if (!item) throw fail(404, 'FL100404', '冲突不存在')
      if (!['LOCAL', 'REMOTE'].includes(payload.resolution)) {
        throw fail(400, 'FL100400', 'resolution 只能是 LOCAL / REMOTE')
      }
      item.status = 'RESOLVED'
      item.resolution = payload.resolution
      return { conflictId: item.conflictId, resolution: payload.resolution, status: 'RESOLVED' }
    }

    throw fail(404, 'FL100404', `mock 未实现该接口：${verb} ${pathname}`)
  }

  function download(path) {
    const match = path.match(/^\/api\/admin\/suite-bundles\/exports\/([^/]+)\/download$/)
    if (!match) {
      throw fail(404, 'FL100404', '导出不存在')
    }
    const record = state.exports[match[1]]
    return {
      blob: new Blob(['FLSUITE mock export'], { type: 'application/octet-stream' }),
      filename: record?.filename || `${match[1]}.flsuite`
    }
  }

  return { handle, download, state }
}
