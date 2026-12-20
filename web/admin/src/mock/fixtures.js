// 管理端演示数据：仅在 mock 模式（VITE_USE_MOCK=1 或 ?mock=1）下装载。
// 字段严格对齐 docs/design/04-接口与错误码.md：
//   §2.1.1 租户开通、§2.1.2 套件目录、§2.1.3 套件安装/升级/卸载、§2.1.4 权益。
// 套件内容来自 shared/suite-catalog.js（设计文档 01 §3），演示用主数据/示例单据为占位数据。

import { SUITES, UNIT_BY_CODE, unitEntriesOfSuite } from '../../../shared/suite-catalog.js'

// 套餐覆盖的单元（02-订阅计费与租户开通 §5 的 BASIC/PRO/ULTIMATE 口径）
export const PLAN_COVERAGE = {
  BASIC: ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8'],
  PRO: [
    'P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8',
    'P1-1', 'P1-2', 'P1-3', 'P1-4', 'P1-5', 'P1-6', 'P1-7', 'P1-8', 'P1-9', 'P1-10', 'P1-11',
    'P1-12', 'P1-13', 'P1-14', 'P1-15', 'P1-16', 'P1-17', 'P1-18', 'P1-19', 'P1-20', 'P1-21',
    'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05', 'P2-11', 'P2-12', 'P2-13', 'P2-14'
  ],
  ULTIMATE: Object.keys(UNIT_BY_CODE)
}

// 差异配置归属的单元：只用于把 suite.config 落到 suite_unit.config_json
const CONFIG_UNIT_HINTS = [
  [/^bom\.|^routing\.|^mrp\.|^mfg\./, 'P2-01'],
  [/^quality\./, 'P2-04'],
  [/^eam\./, 'P2-05'],
  [/^scm\./, 'P1-9'],
  [/^fin\./, 'P0-4'],
  [/^crm\.pricePolicy|^crm\.credit/, 'P1-10'],
  [/^crm\./, 'P1-14'],
  [/^pm\./, 'P1-15'],
  [/^grc\./, 'P0-6'],
  [/^org\./, 'P0-2'],
  [/^oac\./, 'P0-8'],
  [/^hcm\./, 'P0-2']
]

const SAMPLE_DOCUMENTS = {
  MFG_DISCRETE: [
    { docType: 'WORK_ORDER', sampleCode: 'WO-SAMPLE-001', unitCode: 'P2-03', scenario: '标准工单下达' },
    { docType: 'PURCHASE_ORDER', sampleCode: 'PO-SAMPLE-001', unitCode: 'P1-8', scenario: '原料采购' }
  ],
  MFG_PROCESS: [
    { docType: 'BATCH_WORK_ORDER', sampleCode: 'BWO-SAMPLE-001', unitCode: 'P2-03', scenario: '批次工单下达' },
    { docType: 'QUALITY_RELEASE', sampleCode: 'QR-SAMPLE-001', unitCode: 'P2-04', scenario: '批次放行' }
  ],
  TRADE_DISTRIBUTION: [
    { docType: 'SALES_ORDER', sampleCode: 'SO-SAMPLE-001', unitCode: 'P1-13', scenario: '渠道销售订单' },
    { docType: 'REBATE_SETTLEMENT', sampleCode: 'RB-SAMPLE-001', unitCode: 'P2-14', scenario: '返利结算' }
  ],
  RETAIL_CHAIN: [
    { docType: 'MEMBER_PROFILE', sampleCode: 'MB-SAMPLE-001', unitCode: 'P1-14', scenario: '会员档案' },
    { docType: 'STORE_REQUISITION', sampleCode: 'SR-SAMPLE-001', unitCode: 'P2-12', scenario: '门店要货' }
  ],
  CONSTRUCTION: [
    { docType: 'PROJECT_INITIATION', sampleCode: 'PI-SAMPLE-001', unitCode: 'P1-15', scenario: '项目立项' },
    { docType: 'PROGRESS_PAYMENT', sampleCode: 'PP-SAMPLE-001', unitCode: 'P1-3', scenario: '进度款申请' }
  ],
  PROFESSIONAL_SERVICE: [
    { docType: 'SOW_CONTRACT', sampleCode: 'SOW-SAMPLE-001', unitCode: 'P1-12', scenario: 'SOW 合同' },
    { docType: 'TIMESHEET', sampleCode: 'TS-SAMPLE-001', unitCode: 'P1-16', scenario: '工时单' }
  ],
  GROUP_HOLDING: [
    { docType: 'LEGAL_ENTITY', sampleCode: 'LE-SAMPLE-001', unitCode: 'P0-2', scenario: '法人档案' },
    { docType: 'ELIMINATION_ENTRY', sampleCode: 'EE-SAMPLE-001', unitCode: 'P2-08', scenario: '抵消分录' }
  ]
}

const MASTER_DATA = [
  { dataSet: 'UNIT', naturalKey: 'PCS', ownerDomain: 'SCM', applyOrder: 10, row: { code: 'PCS', name: '件', precision: 0 } },
  { dataSet: 'WAREHOUSE', naturalKey: 'WH-RAW', ownerDomain: 'SCM', applyOrder: 20, row: { code: 'WH-RAW', name: '原料仓', type: 'RAW' } },
  { dataSet: 'TAX_CODE', naturalKey: 'VAT13', ownerDomain: 'FIN', applyOrder: 30, row: { code: 'VAT13', name: '增值税 13%', rate: '0.1300' } },
  { dataSet: 'COST_CENTER', naturalKey: 'CC-HQ', ownerDomain: 'FIN', applyOrder: 40, row: { code: 'CC-HQ', name: '总部成本中心' } }
]

function configUnitCode(key) {
  const hit = CONFIG_UNIT_HINTS.find(([pattern]) => pattern.test(key))
  return hit ? hit[1] : null
}

function checksumOf(text) {
  // 演示用稳定伪校验和（64 位十六进制），真实校验由 tenant 服务按 manifest 规范化 JSON 计算 SHA-256
  let seed = 0
  for (let i = 0; i < text.length; i += 1) {
    seed = (seed * 31 + text.charCodeAt(i)) % 0xffffffff
  }
  return Array.from({ length: 8 }, (_, index) => ((seed * (index + 7)) % 0xffffffff).toString(16).padStart(8, '0')).join('')
}

// GET /api/admin/suites/{suiteCode} 的响应体（04 §2.1.2 字段）
export function buildSuiteDetail(suite) {
  const units = unitEntriesOfSuite(suite).map(unit => {
    const config = {}
    Object.entries(suite.config || {}).forEach(([key, value]) => {
      if (configUnitCode(key) === unit.unitCode) {
        config[key] = value
      }
    })
    return { ...unit, config }
  })

  const roles = (suite.roles || []).map(role => ({
    roleCode: role.roleCode,
    roleName: role.roleName || role.roleCode,
    roleType: role.roleType,
    permissions: role.permissions || [],
    dataScope: { type: role.roleType === 'TENANT' ? 'ORG' : 'TENANT' },
    description: role.roleType === 'TENANT' ? '套件创建租户角色（不与全局 29 个角色同名）' : '映射既有 IAM 全局角色'
  }))

  const menus = units.map((unit, index) => ({
    menuId: `${suite.suiteCode.toLowerCase()}.${unit.unitCode.toLowerCase()}`,
    parentId: null,
    name: unit.name,
    appId: unit.appIds[0],
    entryPath: unit.entryPath,
    permissionCode: null,
    featureFlag: null,
    sortOrder: (index + 1) * 10
  }))

  const kpis = (suite.kpis || []).map(kpi => ({
    ...kpi,
    permissionCode: 'bi:dashboard:read'
  }))

  const featureFlags = Object.entries(suite.config || {})
    .filter(([, value]) => typeof value === 'boolean')
    .map(([flagKey, defaultValue]) => ({
      flagKey,
      defaultValue,
      valueType: 'BOOLEAN',
      unitCode: configUnitCode(flagKey),
      description: '套件差异功能开关'
    }))

  return {
    suiteCode: suite.suiteCode,
    suiteName: suite.suiteName,
    industryCode: suite.industryCode,
    vendor: suite.vendor,
    latestVersion: suite.latestVersion,
    status: suite.status,
    description: suite.description,
    minPlatformVersion: suite.minPlatformVersion,
    version: {
      status: 'PUBLISHED',
      checksum: checksumOf(`${suite.suiteCode}@${suite.latestVersion}`),
      publishedAt: '2026-12-01T02:00:00Z',
      publishedBy: 'platform-admin'
    },
    units,
    menus,
    roles,
    kpis,
    masterData: MASTER_DATA,
    sampleDocuments: SAMPLE_DOCUMENTS[suite.suiteCode] || [],
    featureFlags
  }
}

export const SUITE_DETAILS = SUITES.map(buildSuiteDetail)

export const TENANTS = [
  {
    tenantId: 'tnt_demo',
    tenantCode: 'demo',
    tenantName: '丰麟云创示范集团',
    industryCode: 'GROUP_HOLDING',
    planCode: 'ULTIMATE',
    isolationLevel: 0,
    seatQuota: 500,
    status: 'ACTIVE'
  },
  {
    tenantId: 'tnt_second',
    tenantCode: 'second',
    tenantName: '丰麟云创制造示范',
    industryCode: 'MANUFACTURING_DISCRETE',
    planCode: 'PRO',
    isolationLevel: 1,
    seatQuota: 200,
    status: 'ACTIVE'
  },
  {
    tenantId: 'tnt_partner',
    tenantCode: 'partner',
    tenantName: '华东商贸伙伴',
    industryCode: 'TRADE_DISTRIBUTION',
    planCode: 'PRO',
    isolationLevel: 0,
    seatQuota: 120,
    status: 'PROVISION_FAILED'
  }
]

export const INSTALL_STEPS = [
  'VALIDATE', 'CREATE_INSTALL', 'MATERIALIZE_APPS', 'BILLING_ADDON', 'APPLY_ROLES', 'APPLY_ENTITLEMENTS',
  'BOOTSTRAP_MASTER_DATA', 'BOOTSTRAP_KPI', 'SAMPLE_DOCS', 'PUBLISH_EVENT', 'ACTIVATE'
]

export const UNINSTALL_STEPS = [
  'VALIDATE', 'DISABLE_APPS', 'REVOKE_ENTITLEMENTS', 'DISABLE_ROLES', 'BILLING_REMOVE_ADDON',
  'MARK_DISABLED', 'PUBLISH_EVENT', 'FINALIZE'
]

export const UPGRADE_STEPS = [
  'VALIDATE_UPGRADE', 'SNAPSHOT_CONFIG', 'APPLY_UNIT_ADD', 'APPLY_UNIT_DEPRECATE', 'APPLY_CONFIG',
  'APPLY_ROLES', 'APPLY_KPI', 'PUBLISH_EVENT', 'FINALIZE'
]

export const PROVISION_STEPS = [
  'TENANT_RECORD', 'BILLING_SUBSCRIBE', 'IAM_TENANT_ADMIN', 'ORG_ROOT', 'ENTITLEMENT',
  'SUITE_INSTALL', 'APP_MATERIALIZE', 'ACTIVATE'
]

function makeSteps(codes, status = 'DONE') {
  return codes.map(stepCode => ({
    stepCode,
    status,
    attempts: status === 'PENDING' ? 0 : 1,
    startedAt: null,
    finishedAt: null,
    error: null
  }))
}

function installResult(suiteCode) {
  const suite = SUITES.find(item => item.suiteCode === suiteCode)
  if (!suite) {
    return { units: [], appIds: [], roles: [] }
  }
  const units = unitEntriesOfSuite(suite)
  return {
    units: units.map(unit => unit.unitCode),
    appIds: [...new Set(units.flatMap(unit => unit.appIds))],
    roles: (suite.roles || []).map(role => role.roleCode)
  }
}

export function createInstallations() {
  return [
    {
      installId: 'ins_demo_mfg',
      tenantId: 'tnt_demo',
      suiteCode: 'MFG_DISCRETE',
      suiteVersion: '0.9.0',
      status: 'INSTALLED',
      mode: 'PRODUCTION',
      sampleData: false,
      currentStep: 'ACTIVATE',
      lastError: null,
      startedAt: '2026-11-28T02:10:00Z',
      finishedAt: '2026-11-28T02:11:20Z',
      operation: 'INSTALL',
      steps: INSTALL_STEPS.map((stepCode, index) => ({
        stepCode,
        status: 'DONE',
        attempts: 1,
        startedAt: `2026-11-28T02:10:${String(index * 7).padStart(2, '0')}Z`,
        finishedAt: `2026-11-28T02:10:${String(index * 7 + 5).padStart(2, '0')}Z`,
        error: null
      })),
      result: installResult('MFG_DISCRETE')
    },
    {
      installId: 'ins_demo_grp',
      tenantId: 'tnt_demo',
      suiteCode: 'GROUP_HOLDING',
      suiteVersion: '1.0.0',
      status: 'INSTALLED',
      mode: 'PRODUCTION',
      sampleData: false,
      currentStep: 'ACTIVATE',
      lastError: null,
      startedAt: '2026-12-02T06:00:00Z',
      finishedAt: '2026-12-02T06:01:05Z',
      operation: 'INSTALL',
      steps: INSTALL_STEPS.map(stepCode => ({
        stepCode,
        status: 'DONE',
        attempts: 1,
        startedAt: '2026-12-02T06:00:10Z',
        finishedAt: '2026-12-02T06:00:50Z',
        error: null
      })),
      result: installResult('GROUP_HOLDING')
    },
    {
      installId: 'ins_second_retail',
      tenantId: 'tnt_second',
      suiteCode: 'RETAIL_CHAIN',
      suiteVersion: '1.0.0',
      status: 'FAILED',
      mode: 'TRIAL',
      sampleData: true,
      currentStep: 'BOOTSTRAP_MASTER_DATA',
      lastError: 'HCM 组织根初始化超时（FL110701）',
      startedAt: '2026-12-18T01:00:00Z',
      finishedAt: null,
      operation: 'INSTALL',
      steps: INSTALL_STEPS.map((stepCode, index) => ({
        stepCode,
        status: index < 6 ? 'DONE' : index === 6 ? 'FAILED' : 'PENDING',
        attempts: index <= 6 ? 1 : 0,
        startedAt: index <= 6 ? '2026-12-18T01:00:10Z' : null,
        finishedAt: index < 6 ? '2026-12-18T01:01:00Z' : null,
        error: index === 6 ? 'HCM 组织根初始化超时（FL110701）' : null
      })),
      result: null
    }
  ]
}

export function createProvisioning() {
  return {
    tnt_partner: {
      provisioningId: 'prv_partner_001',
      tenantId: 'tnt_partner',
      status: 'PROVISION_FAILED',
      currentStep: 'ORG_ROOT',
      lastError: 'IAM 创建租户管理员失败：席位额度不足（FL120601）',
      startedAt: '2026-12-17T03:00:00Z',
      finishedAt: '2026-12-17T03:02:10Z',
      steps: PROVISION_STEPS.map((stepCode, index) => ({
        stepCode,
        status: index < 3 ? 'DONE' : index === 3 ? 'FAILED' : 'PENDING',
        attempts: index <= 3 ? 1 : 0,
        startedAt: index <= 3 ? '2026-12-17T03:00:10Z' : null,
        finishedAt: index < 3 ? '2026-12-17T03:01:30Z' : null,
        error: index === 3 ? 'IAM 创建租户管理员失败：席位额度不足（FL120601）' : null
      }))
    }
  }
}

export const AUDIT_EVENTS = [
  {
    id: 'aud_001',
    occurredAt: '2026-12-18T01:01:05Z',
    actorName: '平台运营',
    action: 'SUITE_INSTALL_FAILED',
    objectType: 'SUITE_INSTALL',
    objectId: 'ins_second_retail',
    result: 'FAILURE',
    tenantId: 'tnt_second',
    requestId: 'req_01HZ8A1'
  },
  {
    id: 'aud_002',
    occurredAt: '2026-12-02T06:01:05Z',
    actorName: '平台运营',
    action: 'SUITE_INSTALLED',
    objectType: 'SUITE_INSTALL',
    objectId: 'ins_demo_grp',
    result: 'SUCCESS',
    tenantId: 'tnt_demo',
    requestId: 'req_01HZ7B2'
  },
  {
    id: 'aud_003',
    occurredAt: '2026-11-28T02:11:20Z',
    actorName: '平台运营',
    action: 'SUITE_INSTALLED',
    objectType: 'SUITE_INSTALL',
    objectId: 'ins_demo_mfg',
    result: 'SUCCESS',
    tenantId: 'tnt_demo',
    requestId: 'req_01HZ6C3'
  },
  {
    id: 'aud_004',
    occurredAt: '2026-11-27T09:20:00Z',
    actorName: '平台管理员',
    action: 'SUITE_VERSION_PUBLISHED',
    objectType: 'SUITE',
    objectId: 'MFG_DISCRETE@1.0.0',
    result: 'SUCCESS',
    tenantId: null,
    requestId: 'req_01HZ5D4'
  }
]

export function createSeed() {
  return {
    user: {
      id: 'usr_platform_ops',
      username: 'platform.ops',
      displayName: '平台运营',
      roles: ['PLATFORM_ADMIN', 'OPERATOR']
    },
    tenants: TENANTS.map(tenant => ({ ...tenant })),
    suites: SUITE_DETAILS.map(detail => JSON.parse(JSON.stringify(detail))),
    installations: createInstallations(),
    provisioning: createProvisioning(),
    audits: AUDIT_EVENTS.map(event => ({ ...event })),
    idempotency: {}
  }
}
