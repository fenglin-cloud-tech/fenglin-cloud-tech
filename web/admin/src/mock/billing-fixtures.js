// 管理端计费演示数据：字段对齐设计文档 02（表结构）与 04（接口字段/枚举）
// 仅在 mock 模式（?mock=1 / VITE_USE_MOCK=1 / localStorage fl.admin.mock=1）下装载。

const P0 = ['P0-1', 'P0-2', 'P0-3', 'P0-4', 'P0-5', 'P0-6', 'P0-7', 'P0-8']
const P1 = Array.from({ length: 21 }, (_, index) => `P1-${index + 1}`)
const P2 = Array.from({ length: 18 }, (_, index) => `P2-${String(index + 1).padStart(2, '0')}`)
const PRO_UNITS = [...P0, ...P1, 'P2-01', 'P2-02', 'P2-03', 'P2-04', 'P2-05', 'P2-11', 'P2-12', 'P2-13', 'P2-14']
const ADDON_P2 = P2.filter(code => !PRO_UNITS.includes(code))

function units(codes, options = {}) {
  return codes.map(unitCode => ({
    unitCode,
    included: options.included !== false,
    addonPrice: options.addonPrice || '0.0000',
    defaultSeats: options.defaultSeats ?? null
  }))
}

function meters({ seats, unitCount, apiCalls, storageGb, eventPushes }) {
  return [
    {
      meterCode: 'seat_active',
      includedQty: String(seats),
      overagePrice: '38.0000',
      aggregation: 'MAX',
      resetPeriod: 'MONTH',
      enforcement: 'HARD'
    },
    {
      meterCode: 'unit_subscribed',
      includedQty: String(unitCount),
      overagePrice: '0.0000',
      aggregation: 'MAX',
      resetPeriod: 'MONTH',
      enforcement: 'HARD'
    },
    {
      meterCode: 'api_calls',
      includedQty: String(apiCalls),
      overagePrice: '0.0000',
      aggregation: 'SUM',
      resetPeriod: 'MONTH',
      enforcement: 'SOFT'
    },
    {
      meterCode: 'storage_gb',
      includedQty: String(storageGb),
      overagePrice: '0.0000',
      aggregation: 'MAX',
      resetPeriod: 'MONTH',
      enforcement: 'SOFT'
    },
    {
      meterCode: 'event_pushes',
      includedQty: String(eventPushes),
      overagePrice: '0.0000',
      aggregation: 'SUM',
      resetPeriod: 'MONTH',
      enforcement: 'NONE'
    }
  ]
}

function version({
  version,
  billingCycle = 'MONTH',
  basePrice,
  minSeats,
  maxSeats,
  quota,
  status = 'PUBLISHED',
  effectiveFrom,
  effectiveTo = null,
  checksum,
  meterRows,
  unitRows
}) {
  return {
    version,
    billingCycle,
    currency: 'CNY',
    basePrice,
    minSeats,
    maxSeats,
    quota,
    effectiveFrom,
    effectiveTo,
    status,
    checksum,
    meters: meterRows,
    units: unitRows
  }
}

const planDetails = [
  {
    planCode: 'BASIC',
    productCode: 'FL-HUB',
    planName: '基础版',
    edition: 'BASIC',
    status: 'PUBLISHED',
    latestVersion: 2,
    description: '小微企业起步套餐：P0 八个核心单元 + 统一工作台，席位与单元硬限制。',
    versions: [
      version({
        version: 1,
        basePrice: '3999.0000',
        minSeats: 10,
        maxSeats: 200,
        quota: { seat: 50, apiQps: 120, storageGb: 100 },
        status: 'DEPRECATED',
        effectiveFrom: '2025-01-01',
        checksum: 'sha256:8f21c0ac…basic-v1',
        meterRows: meters({ seats: 50, unitCount: 8, apiCalls: 1000000, storageGb: 100, eventPushes: 20000 }),
        unitRows: units(P0)
      }),
      version({
        version: 2,
        basePrice: '4999.0000',
        minSeats: 10,
        maxSeats: 200,
        quota: { seat: 50, apiQps: 120, storageGb: 100 },
        effectiveFrom: '2026-07-01',
        checksum: 'sha256:2b7e19d4…basic-v2',
        meterRows: meters({ seats: 50, unitCount: 8, apiCalls: 1000000, storageGb: 100, eventPushes: 20000 }),
        unitRows: units(P0)
      })
    ]
  },
  {
    planCode: 'PRO',
    productCode: 'FL-HUB',
    planName: '专业版',
    edition: 'PRO',
    status: 'PUBLISHED',
    latestVersion: 3,
    description: '中型企业主推套餐：P0 八单元 + P1 二十一单元 + 制造/供应链/渠道/售后九单元；集团合并、资金、法务、AI、设施、行政需加购。',
    versions: [
      version({
        version: 2,
        basePrice: '10800.0000',
        minSeats: 50,
        maxSeats: 500,
        quota: { seat: 500, apiQps: 120, storageGb: 500 },
        status: 'DEPRECATED',
        effectiveFrom: '2025-10-01',
        effectiveTo: '2026-09-30',
        checksum: 'sha256:ac41b09e…pro-v2',
        meterRows: meters({ seats: 500, unitCount: 38, apiCalls: 5000000, storageGb: 500, eventPushes: 100000 }),
        unitRows: [...units(PRO_UNITS), ...units(ADDON_P2, { included: false, addonPrice: '480.0000' })]
      }),
      version({
        version: 3,
        basePrice: '12800.0000',
        minSeats: 50,
        maxSeats: 500,
        quota: { seat: 500, apiQps: 120, storageGb: 500 },
        effectiveFrom: '2026-10-01',
        checksum: 'sha256:4d0f7b11…pro-v3',
        meterRows: meters({ seats: 500, unitCount: 38, apiCalls: 5000000, storageGb: 500, eventPushes: 100000 }),
        unitRows: [...units(PRO_UNITS), ...units(ADDON_P2, { included: false, addonPrice: '480.0000' })]
      })
    ]
  },
  {
    planCode: 'ULTIMATE',
    productCode: 'FL-HUB',
    planName: '旗舰版',
    edition: 'ULTIMATE',
    status: 'PUBLISHED',
    latestVersion: 1,
    description: '大型企业全量套餐：47 个单元（含 AI 智能预测），席位/单元硬限制，API 软限制。',
    versions: [
      version({
        version: 1,
        basePrice: '48800.0000',
        minSeats: 500,
        maxSeats: 2000,
        quota: { seat: 2000, apiQps: 240, storageGb: 2000 },
        effectiveFrom: '2026-01-01',
        checksum: 'sha256:77ca20f3…ultimate-v1',
        meterRows: meters({ seats: 2000, unitCount: 47, apiCalls: 20000000, storageGb: 2000, eventPushes: 500000 }),
        unitRows: units([...P0, ...P1, ...P2])
      })
    ]
  },
  {
    planCode: 'INTERNAL',
    productCode: 'FL-HUB',
    planName: '平台内部版',
    edition: 'INTERNAL',
    status: 'PUBLISHED',
    latestVersion: 1,
    description: '平台租户 tnt_platform 专用：全部单元，不计量、不生成账单。',
    versions: [
      version({
        version: 1,
        basePrice: '0.0000',
        minSeats: 1,
        maxSeats: null,
        quota: { seat: null, apiQps: 0, storageGb: null },
        effectiveFrom: '2026-01-01',
        checksum: 'sha256:1a9e55c2…internal-v1',
        meterRows: [],
        unitRows: units([...P0, ...P1, ...P2])
      })
    ]
  }
]

const tenants = [
  {
    tenantId: 'tnt_demo',
    tenantCode: 'demo',
    tenantName: '丰麟云创示范集团',
    planCode: 'PRO',
    isolationLevel: 2,
    seatQuota: 5000,
    status: 'ACTIVE'
  },
  {
    tenantId: 'tnt_second',
    tenantCode: 'second',
    tenantName: '丰麟云创制造示范',
    planCode: 'BASIC',
    isolationLevel: 1,
    seatQuota: 80,
    status: 'ACTIVE'
  },
  {
    tenantId: 'tnt_new',
    tenantCode: 'huadong',
    tenantName: '华东智造集团',
    planCode: 'ULTIMATE',
    isolationLevel: 2,
    seatQuota: 1200,
    status: 'PROVISIONING'
  },
  {
    tenantId: 'tnt_retail',
    tenantCode: 'xinghui',
    tenantName: '星汇零售集团',
    planCode: 'BASIC',
    isolationLevel: 1,
    seatQuota: 40,
    status: 'PROVISION_FAILED'
  }
]

const demoSubscription = {
  subscriptionId: 'sub_tnt_demo_pro',
  tenantId: 'tnt_demo',
  productCode: 'FL-HUB',
  planCode: 'PRO',
  planVersion: 3,
  status: 'ACTIVE',
  billingCycle: 'MONTH',
  startAt: '2025-06-01T00:00:00Z',
  currentPeriodStart: '2026-12-01T00:00:00Z',
  currentPeriodEnd: '2027-01-01T00:00:00Z',
  trialEndAt: null,
  cancelAtPeriodEnd: false,
  seats: 800,
  autoRenew: true,
  source: 'SALES',
  revision: 7,
  createdAt: '2025-05-26T03:12:00Z',
  updatedAt: '2026-12-01T00:05:00Z',
  units: [...PRO_UNITS],
  planSnapshot: {
    planCode: 'PRO',
    planVersion: 3,
    edition: 'PRO',
    seats: 800,
    quota: { seat: 500, apiQps: 120, storageGb: 500 },
    units: [...PRO_UNITS]
  }
}

const trialSubscription = {
  subscriptionId: 'sub_tnt_second_basic',
  tenantId: 'tnt_second',
  productCode: 'FL-HUB',
  planCode: 'BASIC',
  planVersion: 2,
  status: 'TRIAL',
  billingCycle: 'MONTH',
  startAt: '2026-12-13T00:00:00Z',
  currentPeriodStart: '2026-12-13T00:00:00Z',
  currentPeriodEnd: '2027-01-13T00:00:00Z',
  trialEndAt: '2026-12-27T00:00:00Z',
  cancelAtPeriodEnd: false,
  seats: 50,
  autoRenew: true,
  source: 'ADMIN',
  revision: 1,
  createdAt: '2026-12-13T00:00:00Z',
  updatedAt: '2026-12-13T00:00:00Z',
  units: [...P0],
  planSnapshot: {
    planCode: 'BASIC',
    planVersion: 2,
    edition: 'BASIC',
    seats: 50,
    quota: { seat: 50, apiQps: 120, storageGb: 100 },
    units: [...P0]
  }
}

function billLines(basePrice, seats, minSeats, seatPrice) {
  const extraSeats = Math.max(0, seats - minSeats)
  const seatsAmount = extraSeats * Number(seatPrice)
  const subtotal = Number(basePrice) + seatsAmount
  const taxAmount = subtotal * 0.06
  return {
    subtotal: subtotal.toFixed(4),
    taxAmount: taxAmount.toFixed(4),
    totalAmount: (subtotal + taxAmount).toFixed(4),
    lines: [
      {
        lineId: 'bl_plan',
        lineType: 'PLAN',
        itemCode: 'PRO',
        description: '专业版套餐基础价（月付）',
        quantity: '1.000000',
        unitPrice: basePrice,
        amount: basePrice,
        taxRate: '0.0600',
        taxAmount: (Number(basePrice) * 0.06).toFixed(4),
        sortOrder: 1
      },
      {
        lineId: 'bl_seat',
        lineType: 'SEAT',
        itemCode: 'SEAT',
        description: `超出席位 ${extraSeats} 席 × ¥38.00`,
        quantity: `${extraSeats}.000000`,
        unitPrice: seatPrice,
        amount: seatsAmount.toFixed(4),
        taxRate: '0.0600',
        taxAmount: (seatsAmount * 0.06).toFixed(4),
        sortOrder: 2
      },
      {
        lineId: 'bl_tax',
        lineType: 'TAX',
        itemCode: 'VAT6',
        description: '增值税 6%',
        quantity: '1.000000',
        unitPrice: taxAmount.toFixed(4),
        amount: taxAmount.toFixed(4),
        taxRate: '0.0600',
        taxAmount: taxAmount.toFixed(4),
        sortOrder: 9
      }
    ]
  }
}

function makeBill({ billId, billNo, periodStart, periodEnd, status, paidAmount, issuedAt, dueDate, paidAt = null }) {
  const totals = billLines('12800.0000', 800, 50, '38.0000')
  return {
    billId,
    tenantId: 'tnt_demo',
    subscriptionId: demoSubscription.subscriptionId,
    billNo,
    periodStart,
    periodEnd,
    currency: 'CNY',
    subtotal: totals.subtotal,
    discount: '0.0000',
    taxRate: '0.0600',
    taxAmount: totals.taxAmount,
    totalAmount: totals.totalAmount,
    paidAmount,
    status,
    dueDate,
    issuedAt,
    paidAt,
    usageIncomplete: false,
    remark: '',
    createdBy: 'platformadmin',
    lines: totals.lines
  }
}

const bills = [
  makeBill({
    billId: 'bill_202612_demo',
    billNo: 'BILL-202612-demo-0001',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    status: 'PARTIALLY_PAID',
    paidAmount: '20000.0000',
    issuedAt: '2026-12-01T03:02:00Z',
    dueDate: '2026-12-15'
  }),
  makeBill({
    billId: 'bill_202611_demo',
    billNo: 'BILL-202611-demo-0002',
    periodStart: '2026-11-01T00:00:00Z',
    periodEnd: '2026-12-01T00:00:00Z',
    status: 'PAID',
    paidAmount: '43778.0000',
    issuedAt: '2026-11-01T03:01:00Z',
    dueDate: '2026-11-15',
    paidAt: '2026-11-12T06:20:00Z'
  }),
  makeBill({
    billId: 'bill_202610_demo',
    billNo: 'BILL-202610-demo-0003',
    periodStart: '2026-10-01T00:00:00Z',
    periodEnd: '2026-11-01T00:00:00Z',
    status: 'OVERDUE',
    paidAmount: '0.0000',
    issuedAt: '2026-10-01T03:00:00Z',
    dueDate: '2026-10-15'
  }),
  makeBill({
    billId: 'bill_202701_demo',
    billNo: 'BILL-202701-demo-0004',
    periodStart: '2027-01-01T00:00:00Z',
    periodEnd: '2027-02-01T00:00:00Z',
    status: 'DRAFT',
    paidAmount: '0.0000',
    issuedAt: null,
    dueDate: '2027-01-15'
  })
]

const payments = [
  {
    paymentId: 'pay_20261218_001',
    billId: 'bill_202612_demo',
    tenantId: 'tnt_demo',
    amount: '20000.0000',
    currency: 'CNY',
    method: 'BANK_TRANSFER',
    referenceNo: 'PAY-20261218-001',
    paidAt: '2026-12-18T02:40:00Z',
    status: 'CONFIRMED',
    idempotencyKey: 'pay-demo-001',
    remark: '首笔银行转账'
  },
  {
    paymentId: 'pay_20261112_001',
    billId: 'bill_202611_demo',
    tenantId: 'tnt_demo',
    amount: '43778.0000',
    currency: 'CNY',
    method: 'BANK_TRANSFER',
    referenceNo: 'PAY-20261112-001',
    paidAt: '2026-11-12T06:20:00Z',
    status: 'CONFIRMED',
    idempotencyKey: 'pay-demo-002',
    remark: ''
  }
]

const invoices = [
  {
    invoiceId: 'inv_202612_001',
    tenantId: 'tnt_demo',
    billId: 'bill_202612_demo',
    invoiceNo: 'INV-202612-0001',
    invoiceType: 'VAT_SPECIAL',
    title: '丰麟云创示范集团',
    taxNo: '91310000MA1FL8X21C',
    amount: '20000.0000',
    taxAmount: '1200.0000',
    totalAmount: '21200.0000',
    status: 'ISSUED',
    appliedAt: '2026-12-05T01:10:00Z',
    issuedAt: '2026-12-06T02:30:00Z',
    sentAt: null,
    fileRef: 'mock://invoice/INV-202612-0001',
    remark: '首期款开票'
  },
  {
    invoiceId: 'inv_202612_002',
    tenantId: 'tnt_demo',
    billId: 'bill_202612_demo',
    invoiceNo: null,
    invoiceType: 'VAT_NORMAL',
    title: '丰麟云创示范集团',
    taxNo: '91310000MA1FL8X21C',
    amount: '10000.0000',
    taxAmount: '600.0000',
    totalAmount: '10600.0000',
    status: 'APPLIED',
    appliedAt: '2026-12-18T03:00:00Z',
    issuedAt: null,
    sentAt: null,
    fileRef: null,
    remark: '尾款待开票'
  },
  {
    invoiceId: 'inv_202611_001',
    tenantId: 'tnt_demo',
    billId: 'bill_202611_demo',
    invoiceNo: 'INV-202611-0001',
    invoiceType: 'ELECTRONIC',
    title: '丰麟云创示范集团',
    taxNo: '91310000MA1FL8X21C',
    amount: '41300.0000',
    taxAmount: '2478.0000',
    totalAmount: '43778.0000',
    status: 'SENT',
    appliedAt: '2026-11-02T01:00:00Z',
    issuedAt: '2026-11-03T02:00:00Z',
    sentAt: '2026-11-03T02:05:00Z',
    fileRef: 'mock://invoice/INV-202611-0001',
    remark: ''
  }
]

const usage = [
  {
    tenantId: 'tnt_demo',
    subscriptionId: demoSubscription.subscriptionId,
    meterCode: 'seat_active',
    quantity: '137.000000',
    includedQty: '800.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_demo',
    subscriptionId: demoSubscription.subscriptionId,
    meterCode: 'unit_subscribed',
    quantity: '38.000000',
    includedQty: '38.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_demo',
    subscriptionId: demoSubscription.subscriptionId,
    meterCode: 'api_calls',
    quantity: '2350000.000000',
    includedQty: '5000000.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_demo',
    subscriptionId: demoSubscription.subscriptionId,
    meterCode: 'storage_gb',
    quantity: '412.400000',
    includedQty: '500.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_demo',
    subscriptionId: demoSubscription.subscriptionId,
    meterCode: 'event_pushes',
    quantity: '53210.000000',
    includedQty: '100000.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-01T00:00:00Z',
    periodEnd: '2027-01-01T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_second',
    subscriptionId: trialSubscription.subscriptionId,
    meterCode: 'seat_active',
    quantity: '42.000000',
    includedQty: '50.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-13T00:00:00Z',
    periodEnd: '2027-01-13T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_second',
    subscriptionId: trialSubscription.subscriptionId,
    meterCode: 'unit_subscribed',
    quantity: '8.000000',
    includedQty: '8.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-13T00:00:00Z',
    periodEnd: '2027-01-13T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_second',
    subscriptionId: trialSubscription.subscriptionId,
    meterCode: 'api_calls',
    quantity: '320000.000000',
    includedQty: '1000000.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-13T00:00:00Z',
    periodEnd: '2027-01-13T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  },
  {
    tenantId: 'tnt_second',
    subscriptionId: trialSubscription.subscriptionId,
    meterCode: 'storage_gb',
    quantity: '61.700000',
    includedQty: '100.000000',
    overageQty: '0.000000',
    periodStart: '2026-12-13T00:00:00Z',
    periodEnd: '2027-01-13T00:00:00Z',
    status: 'OPEN',
    closedAt: null
  }
]

function step(stepCode, status, startedAt, finishedAt = null, error = null) {
  return { stepCode, status, attempts: status === 'FAILED' ? 2 : 1, startedAt, finishedAt, error }
}

const provisioning = {
  tnt_demo: {
    provisioningId: 'prv_20250601_demo',
    tenantId: 'tnt_demo',
    status: 'PROVISIONED',
    currentStep: 'COMPUTE_ENTITLEMENT',
    startedAt: '2025-06-01T01:00:00Z',
    finishedAt: '2025-06-01T01:08:00Z',
    lastError: null,
    steps: [
      step('CREATE_TENANT', 'DONE', '2025-06-01T01:00:00Z', '2025-06-01T01:01:00Z'),
      step('BILLING_SUBSCRIBE', 'DONE', '2025-06-01T01:01:00Z', '2025-06-01T01:02:00Z'),
      step('INSTALL_SUITES', 'DONE', '2025-06-01T01:02:00Z', '2025-06-01T01:05:00Z'),
      step('MATERIALIZE_APPS', 'DONE', '2025-06-01T01:05:00Z', '2025-06-01T01:06:00Z'),
      step('BOOTSTRAP_ADMIN', 'DONE', '2025-06-01T01:06:00Z', '2025-06-01T01:07:00Z'),
      step('BOOTSTRAP_MASTER_DATA', 'DONE', '2025-06-01T01:07:00Z', '2025-06-01T01:08:00Z'),
      step('COMPUTE_ENTITLEMENT', 'DONE', '2025-06-01T01:08:00Z', '2025-06-01T01:08:30Z')
    ]
  },
  tnt_second: {
    provisioningId: 'prv_20261213_second',
    tenantId: 'tnt_second',
    status: 'PROVISIONED',
    currentStep: 'COMPUTE_ENTITLEMENT',
    startedAt: '2026-12-13T00:00:00Z',
    finishedAt: '2026-12-13T00:09:00Z',
    lastError: null,
    steps: [
      step('CREATE_TENANT', 'DONE', '2026-12-13T00:00:00Z', '2026-12-13T00:01:00Z'),
      step('BILLING_SUBSCRIBE', 'DONE', '2026-12-13T00:01:00Z', '2026-12-13T00:02:00Z'),
      step('INSTALL_SUITES', 'DONE', '2026-12-13T00:02:00Z', '2026-12-13T00:06:00Z'),
      step('MATERIALIZE_APPS', 'DONE', '2026-12-13T00:06:00Z', '2026-12-13T00:07:00Z'),
      step('BOOTSTRAP_ADMIN', 'DONE', '2026-12-13T00:07:00Z', '2026-12-13T00:08:00Z'),
      step('BOOTSTRAP_MASTER_DATA', 'DONE', '2026-12-13T00:08:00Z', '2026-12-13T00:09:00Z'),
      step('COMPUTE_ENTITLEMENT', 'DONE', '2026-12-13T00:09:00Z', '2026-12-13T00:09:30Z')
    ]
  },
  tnt_new: {
    provisioningId: 'prv_20261220_huadong',
    tenantId: 'tnt_new',
    status: 'PROVISIONING',
    currentStep: 'APPLY_ROLES',
    startedAt: '2026-12-20T06:30:00Z',
    finishedAt: null,
    lastError: null,
    steps: [
      step('CREATE_TENANT', 'DONE', '2026-12-20T06:30:00Z', '2026-12-20T06:31:00Z'),
      step('BILLING_SUBSCRIBE', 'DONE', '2026-12-20T06:31:00Z', '2026-12-20T06:32:00Z'),
      step('INSTALL_SUITES', 'DONE', '2026-12-20T06:32:00Z', '2026-12-20T06:39:00Z'),
      step('MATERIALIZE_APPS', 'DONE', '2026-12-20T06:39:00Z', '2026-12-20T06:41:00Z'),
      step('BOOTSTRAP_ADMIN', 'DONE', '2026-12-20T06:41:00Z', '2026-12-20T06:42:00Z'),
      step('BOOTSTRAP_MASTER_DATA', 'RUNNING', '2026-12-20T06:42:00Z'),
      step('COMPUTE_ENTITLEMENT', 'PENDING', null)
    ]
  },
  tnt_retail: {
    provisioningId: 'prv_20261219_xinghui',
    tenantId: 'tnt_retail',
    status: 'PROVISION_FAILED',
    currentStep: 'BILLING_SUBSCRIBE',
    startedAt: '2026-12-19T02:10:00Z',
    finishedAt: null,
    lastError: '套餐未覆盖套件必选单元 P2-01，需加购或更换套餐',
    steps: [
      step('CREATE_TENANT', 'DONE', '2026-12-19T02:10:00Z', '2026-12-19T02:11:00Z'),
      step('BILLING_SUBSCRIBE', 'FAILED', '2026-12-19T02:11:00Z', '2026-12-19T02:11:40Z', 'FL110601 套餐未覆盖套件必选单元 P2-01'),
      step('INSTALL_SUITES', 'PENDING', null),
      step('MATERIALIZE_APPS', 'PENDING', null),
      step('BOOTSTRAP_ADMIN', 'PENDING', null),
      step('BOOTSTRAP_MASTER_DATA', 'PENDING', null),
      step('COMPUTE_ENTITLEMENT', 'PENDING', null)
    ]
  }
}

export function createSeed() {
  return {
    user: {
      userId: 'usr_platformadmin',
      username: 'platformadmin',
      displayName: '平台管理员'
    },
    planDetails,
    tenants,
    subscriptions: {
      tnt_demo: demoSubscription,
      tnt_second: trialSubscription
    },
    bills,
    payments,
    invoices,
    usage,
    provisioning
  }
}

export { planDetails, tenants }
