// 应付与结算演示数据与本地传输层：与 /api/fin/ap/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + backend.js 适配

import { buildAging } from '../shared/aging'
import { AP_PERMISSIONS } from './constants'

const PREFIX = '/api/fin/ap'
const AS_OF_DATE = '2026-12-18'
const DEFAULT_ACTOR = '林清'

const round2 = value => Math.round((Number(value) || 0) * 100) / 100

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
}

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

function splitPath(path) {
  const [rawPath, rawQuery = ''] = path.split('?')
  const query = {}
  new URLSearchParams(rawQuery).forEach((value, key) => {
    if (value !== '') {
      query[key] = value
    }
  })
  return { pathname: rawPath.replace(/\/+$/, ''), query }
}

function paginate(items, query) {
  const page = Math.max(1, Number(query.page) || 1)
  const size = Math.max(1, Number(query.size) || 10)
  const start = (page - 1) * size
  return { items: items.slice(start, start + size), total: items.length, page, size }
}

function dayDiff(from, to) {
  const start = new Date(`${from}T00:00:00`)
  const end = new Date(`${to}T00:00:00`)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
    return 0
  }
  return Math.round((end - start) / 86400000)
}

function nextId(prefix) {
  return `${prefix}_${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
}

function invoiceNo(seq) {
  return `PI-2026-${String(seq).padStart(4, '0')}`
}

function paymentNo(seq) {
  return `PAY-2026-${String(seq).padStart(4, '0')}`
}

function prepaymentNo(seq) {
  return `PRE-2026-${String(seq).padStart(4, '0')}`
}

function createSeed() {
  const suppliers = [
    {
      id: 'sup_2001',
      code: 'S-2024-001',
      name: '宝钢联合金属材料有限公司',
      shortName: '宝钢联合',
      category: 'MATERIAL',
      contact: '陆鸣',
      phone: '138-0188-2271',
      email: 'luming@bgmetal.com',
      taxNo: '91310113MA1GM8L52X',
      bankAccount: '工商银行 6222 **** 0102',
      paymentTerms: 45,
      status: 'ACTIVE',
      owner: '朱峰',
      createdAt: '2024-01-18'
    },
    {
      id: 'sup_2002',
      code: 'S-2024-006',
      name: '上海凌云云计算服务有限公司',
      shortName: '凌云云服务',
      category: 'SERVICE',
      contact: '范晓',
      phone: '139-1755-9012',
      email: 'fanxiao@lingyun-cloud.cn',
      taxNo: '91310115MA1K3R8N6T',
      bankAccount: '招商银行 6225 **** 7781',
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '林清',
      createdAt: '2024-05-22'
    },
    {
      id: 'sup_2003',
      code: 'S-2024-012',
      name: '苏州精工自动化设备有限公司',
      shortName: '精工自动化',
      category: 'EQUIPMENT',
      contact: '顾远',
      phone: '137-7602-3388',
      email: 'guyuan@jinggong-auto.com',
      taxNo: '91320594MA1W6K2J4H',
      bankAccount: '建设银行 6217 **** 3320',
      paymentTerms: 60,
      status: 'ACTIVE',
      owner: '朱峰',
      createdAt: '2024-09-06'
    },
    {
      id: 'sup_2004',
      code: 'S-2025-004',
      name: '顺丰供应链管理有限公司',
      shortName: '顺丰供应链',
      category: 'LOGISTICS',
      contact: '罗莎',
      phone: '136-1177-6650',
      email: 'luosha@sf-scm.com',
      taxNo: '91440300MA5F1Q8L9P',
      bankAccount: '中国银行 6217 **** 9098',
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '孙浩',
      createdAt: '2025-01-14'
    },
    {
      id: 'sup_2005',
      code: 'S-2025-011',
      name: '北京数安信息安全技术有限公司',
      shortName: '数安信息',
      category: 'SERVICE',
      contact: '高原',
      phone: '135-1102-7741',
      email: 'gaoyuan@shuan-sec.cn',
      taxNo: '91110108MA01H7T63M',
      bankAccount: '工商银行 6222 **** 5510',
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '林清',
      createdAt: '2025-03-28'
    },
    {
      id: 'sup_2006',
      code: 'S-2024-020',
      name: '广州南方电力工程有限公司',
      shortName: '南方电力',
      category: 'EQUIPMENT',
      contact: '曾浩',
      phone: '138-2601-4472',
      email: 'zenghao@nf-power.com',
      taxNo: '91440101MA5D2K7X8R',
      bankAccount: '农业银行 6228 **** 1203',
      paymentTerms: 45,
      status: 'FROZEN',
      owner: '孙浩',
      createdAt: '2024-11-19'
    }
  ]

  const invoices = [
    {
      id: 'api_2001',
      no: invoiceNo(1),
      supplierId: 'sup_2001',
      invoiceNo: '3100231130-0001',
      issueDate: '2026-12-02',
      dueDate: '2027-01-16',
      amount: 1130000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '冷轧钢板采购（12 月批次）',
      owner: '朱峰',
      lines: [{ name: '冷轧钢板 1.2mm', qty: 200, unitPrice: 5000, taxRate: 13, amount: 1130000 }]
    },
    {
      id: 'api_2002',
      no: invoiceNo(2),
      supplierId: 'sup_2001',
      invoiceNo: '3100231130-0002',
      issueDate: '2026-11-05',
      dueDate: '2026-12-05',
      amount: 678000,
      paidAmount: 300000,
      status: 'REGISTERED',
      memo: '镀锌钢板采购（11 月批次）',
      owner: '朱峰',
      lines: [{ name: '镀锌钢板 0.8mm', qty: 120, unitPrice: 5000, taxRate: 13, amount: 678000 }]
    },
    {
      id: 'api_2003',
      no: invoiceNo(3),
      supplierId: 'sup_2002',
      invoiceNo: '3100232230-0018',
      issueDate: '2026-10-18',
      dueDate: '2026-11-17',
      amount: 339000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '云主机与对象存储年费',
      owner: '林清',
      lines: [{ name: '云主机与对象存储年费', qty: 1, unitPrice: 300000, taxRate: 13, amount: 339000 }]
    },
    {
      id: 'api_2004',
      no: invoiceNo(4),
      supplierId: 'sup_2002',
      invoiceNo: '3100232230-0021',
      issueDate: '2026-12-01',
      dueDate: '2026-12-31',
      amount: 226000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: 'CDN 加速与安全防护服务',
      owner: '林清',
      lines: [{ name: 'CDN 加速与安全防护', qty: 1, unitPrice: 200000, taxRate: 13, amount: 226000 }]
    },
    {
      id: 'api_2005',
      no: invoiceNo(5),
      supplierId: 'sup_2003',
      invoiceNo: '3200231130-0007',
      issueDate: '2026-09-10',
      dueDate: '2026-10-10',
      amount: 1695000,
      paidAmount: 800000,
      status: 'REGISTERED',
      memo: '自动化装配线设备采购（一期）',
      owner: '朱峰',
      lines: [{ name: '自动化装配线设备', qty: 1, unitPrice: 1500000, taxRate: 13, amount: 1695000 }]
    },
    {
      id: 'api_2006',
      no: invoiceNo(6),
      supplierId: 'sup_2003',
      invoiceNo: '3200231130-0009',
      issueDate: '2026-11-20',
      dueDate: '2027-01-19',
      amount: 904000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '视觉检测工位（二期）',
      owner: '朱峰',
      lines: [{ name: '视觉检测工位', qty: 4, unitPrice: 200000, taxRate: 13, amount: 904000 }]
    },
    {
      id: 'api_2007',
      no: invoiceNo(7),
      supplierId: 'sup_2004',
      invoiceNo: '4400231130-0102',
      issueDate: '2026-11-25',
      dueDate: '2026-12-25',
      amount: 86000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '华东区域干线运输（11 月）',
      owner: '孙浩',
      lines: [{ name: '干线运输服务 11 月', qty: 1, unitPrice: 76106.19, taxRate: 13, amount: 86000 }]
    },
    {
      id: 'api_2008',
      no: invoiceNo(8),
      supplierId: 'sup_2004',
      invoiceNo: '4400231130-0103',
      issueDate: '2026-10-28',
      dueDate: '2026-11-27',
      amount: 52000,
      paidAmount: 52000,
      status: 'REGISTERED',
      memo: '华南区域配送（10 月）',
      owner: '孙浩',
      lines: [{ name: '区域配送服务 10 月', qty: 1, unitPrice: 46017.70, taxRate: 13, amount: 52000 }]
    },
    {
      id: 'api_2009',
      no: invoiceNo(9),
      supplierId: 'sup_2005',
      invoiceNo: '1100231130-0033',
      issueDate: '2026-08-05',
      dueDate: '2026-09-04',
      amount: 452000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '等保三级测评与整改服务',
      owner: '林清',
      lines: [{ name: '等保三级测评与整改', qty: 1, unitPrice: 400000, taxRate: 13, amount: 452000 }]
    },
    {
      id: 'api_2010',
      no: invoiceNo(10),
      supplierId: 'sup_2005',
      invoiceNo: '1100231130-0036',
      issueDate: '2026-12-08',
      dueDate: '2027-01-07',
      amount: 113000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '安全运营中心托管（Q4）',
      owner: '林清',
      lines: [{ name: '安全运营中心托管 Q4', qty: 1, unitPrice: 100000, taxRate: 13, amount: 113000 }]
    },
    {
      id: 'api_2011',
      no: invoiceNo(11),
      supplierId: 'sup_2006',
      invoiceNo: '4400231130-0088',
      issueDate: '2026-09-01',
      dueDate: '2026-10-16',
      amount: 791000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '配电增容工程施工',
      owner: '孙浩',
      lines: [{ name: '配电增容工程', qty: 1, unitPrice: 700000, taxRate: 13, amount: 791000 }]
    },
    {
      id: 'api_2012',
      no: invoiceNo(12),
      supplierId: 'sup_2001',
      invoiceNo: '3100231130-0012',
      issueDate: '2026-12-16',
      dueDate: '2027-01-31',
      amount: 565000,
      paidAmount: 0,
      status: 'DRAFT',
      memo: '不锈钢板采购（待到票登记）',
      owner: '朱峰',
      lines: [{ name: '不锈钢板 304', qty: 50, unitPrice: 10000, taxRate: 13, amount: 565000 }]
    },
    {
      id: 'api_2013',
      no: invoiceNo(13),
      supplierId: 'sup_2002',
      invoiceNo: '3100232230-0009',
      issueDate: '2026-10-05',
      dueDate: '2026-11-04',
      amount: 271000,
      paidAmount: 160000,
      status: 'REGISTERED',
      memo: '数据库运维与备份服务',
      owner: '林清',
      lines: [{ name: '数据库运维与备份服务', qty: 1, unitPrice: 239823.01, taxRate: 13, amount: 271000 }]
    },
    {
      id: 'api_2014',
      no: invoiceNo(14),
      supplierId: 'sup_2003',
      invoiceNo: '3200231130-0002',
      issueDate: '2026-07-01',
      dueDate: '2026-08-15',
      amount: 339000,
      paidAmount: 0,
      status: 'REGISTERED',
      memo: '旧线改造尾款（质量争议待处理）',
      owner: '朱峰',
      lines: [{ name: '旧线改造尾款', qty: 1, unitPrice: 300000, taxRate: 13, amount: 339000 }]
    }
  ]

  const payments = [
    {
      id: 'pay_1001',
      no: paymentNo(1),
      supplierId: 'sup_2001',
      date: '2026-12-06',
      amount: 300000,
      method: 'BANK',
      bankAccount: '工商银行 6222 **** 0102',
      memo: '镀锌钢板部分货款',
      owner: '朱峰',
      allocations: [{ invoiceId: 'api_2002', amount: 300000 }]
    },
    {
      id: 'pay_1002',
      no: paymentNo(2),
      supplierId: 'sup_2003',
      date: '2026-11-05',
      amount: 500000,
      method: 'ACCEPTANCE',
      bankAccount: '建设银行 6217 **** 3320',
      memo: '装配线设备首期款',
      owner: '朱峰',
      allocations: [{ invoiceId: 'api_2005', amount: 500000 }]
    },
    {
      id: 'pay_1003',
      no: paymentNo(3),
      supplierId: 'sup_2002',
      date: '2026-11-10',
      amount: 100000,
      method: 'BANK',
      bankAccount: '招商银行 6225 **** 7781',
      memo: '数据库运维服务部分付款',
      owner: '林清',
      allocations: [{ invoiceId: 'api_2013', amount: 100000 }]
    },
    {
      id: 'pay_1004',
      no: paymentNo(4),
      supplierId: 'sup_2004',
      date: '2026-12-01',
      amount: 52000,
      method: 'BANK',
      bankAccount: '中国银行 6217 **** 9098',
      memo: '10 月区域配送结清',
      owner: '孙浩',
      allocations: [{ invoiceId: 'api_2008', amount: 52000 }]
    },
    {
      id: 'pay_1005',
      no: paymentNo(5),
      supplierId: 'sup_2001',
      date: '2026-12-17',
      amount: 400000,
      method: 'BANK',
      bankAccount: '工商银行 6222 **** 0102',
      memo: '钢板采购预付款（待分配发票）',
      owner: '朱峰',
      allocations: []
    },
    {
      id: 'pay_1006',
      no: paymentNo(6),
      supplierId: 'sup_2005',
      date: '2026-12-18',
      amount: 60000,
      method: 'CASH',
      bankAccount: '现金',
      memo: '安全服务零星付款（待核销）',
      owner: '林清',
      allocations: []
    }
  ]

  const prepayments = [
    {
      id: 'pre_1001',
      no: prepaymentNo(1),
      supplierId: 'sup_2001',
      date: '2026-12-10',
      amount: 200000,
      appliedAmount: 0,
      method: 'BANK',
      memo: '2027 年一季度钢材预付款',
      purpose: '锁定一季度钢材价格',
      owner: '朱峰',
      allocations: []
    },
    {
      id: 'pre_1002',
      no: prepaymentNo(2),
      supplierId: 'sup_2003',
      date: '2026-11-15',
      amount: 300000,
      appliedAmount: 300000,
      method: 'BANK',
      memo: '装配线设备预付款',
      purpose: '设备采购合同预付 30%',
      owner: '朱峰',
      allocations: [{ invoiceId: 'api_2005', amount: 300000 }]
    },
    {
      id: 'pre_1003',
      no: prepaymentNo(3),
      supplierId: 'sup_2002',
      date: '2026-10-20',
      amount: 150000,
      appliedAmount: 60000,
      method: 'BANK',
      memo: '云服务年度框架预付款',
      purpose: '年度框架协议预付',
      owner: '林清',
      allocations: [{ invoiceId: 'api_2013', amount: 60000 }]
    }
  ]

  return {
    asOfDate: AS_OF_DATE,
    suppliers,
    invoices,
    payments,
    prepayments,
    invoiceSerial: 15,
    paymentSerial: 7,
    prepaymentSerial: 4,
    supplierSerial: 7
  }
}

export function createApMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function supplierById(id) {
    const supplier = state.suppliers.find(item => item.id === id || item.code === id)
    if (!supplier) {
      throw fail(404, 'FL404201', '供应商不存在')
    }
    return supplier
  }

  function invoiceById(id) {
    const invoice = state.invoices.find(item => item.id === id || item.no === id)
    if (!invoice) {
      throw fail(404, 'FL404202', '采购发票不存在')
    }
    return invoice
  }

  function paymentById(id) {
    const payment = state.payments.find(item => item.id === id || item.no === id)
    if (!payment) {
      throw fail(404, 'FL404203', '付款单不存在')
    }
    return payment
  }

  function prepaymentById(id) {
    const prepayment = state.prepayments.find(item => item.id === id || item.no === id)
    if (!prepayment) {
      throw fail(404, 'FL404204', '预付款单不存在')
    }
    return prepayment
  }

  function decorateInvoice(invoice) {
    const supplier = state.suppliers.find(item => item.id === invoice.supplierId) || {}
    const paidAmount = round2(invoice.paidAmount)
    const amount = round2(invoice.amount)
    const outstanding = round2(Math.max(0, amount - paidAmount))
    const overdueDays = outstanding > 0 && invoice.status !== 'DRAFT' && invoice.status !== 'VOID'
      ? Math.max(0, dayDiff(invoice.dueDate, asOfDate))
      : 0
    let status = invoice.status || 'DRAFT'
    if (status !== 'DRAFT' && status !== 'VOID') {
      if (outstanding <= 0) {
        status = 'PAID'
      } else if (paidAmount > 0) {
        status = 'PARTIAL'
      } else if (overdueDays > 0) {
        status = 'OVERDUE'
      } else {
        status = 'REGISTERED'
      }
    }
    const taxRate = invoice.lines?.[0]?.taxRate ?? 13
    const netAmount = round2(amount / (1 + taxRate / 100))
    return {
      ...invoice,
      supplierName: supplier.name || '',
      supplierCode: supplier.code || '',
      supplierStatus: supplier.status || 'ACTIVE',
      amount,
      paidAmount,
      outstanding,
      overdueDays,
      overdue: overdueDays > 0 && outstanding > 0,
      status,
      netAmount,
      taxAmount: round2(amount - netAmount),
      currency: 'CNY'
    }
  }

  function decoratePayment(payment) {
    const supplier = state.suppliers.find(item => item.id === payment.supplierId) || {}
    const allocatedAmount = round2((payment.allocations || [])
      .reduce((sum, item) => sum + (Number(item.amount) || 0), 0))
    const amount = round2(payment.amount)
    const remaining = round2(Math.max(0, amount - allocatedAmount))
    let status = 'DRAFT'
    if (remaining <= 0 && amount > 0) {
      status = 'ALLOCATED'
    } else if (allocatedAmount > 0) {
      status = 'PARTIAL'
    }
    return {
      ...payment,
      supplierName: supplier.name || '',
      supplierCode: supplier.code || '',
      amount,
      allocatedAmount,
      remaining,
      status,
      currency: 'CNY',
      allocations: (payment.allocations || []).map(item => {
        const invoice = state.invoices.find(row => row.id === item.invoiceId) || {}
        return {
          ...item,
          invoiceNo: invoice.no || item.invoiceNo || '',
          invoiceAmount: invoice.amount || 0
        }
      })
    }
  }

  function decoratePrepayment(prepayment) {
    const supplier = state.suppliers.find(item => item.id === prepayment.supplierId) || {}
    const amount = round2(prepayment.amount)
    const appliedAmount = round2(prepayment.appliedAmount)
    const remaining = round2(Math.max(0, amount - appliedAmount))
    let status = 'OPEN'
    if (remaining <= 0 && amount > 0) {
      status = 'APPLIED'
    } else if (appliedAmount > 0) {
      status = 'PARTIAL'
    }
    return {
      ...prepayment,
      supplierName: supplier.name || '',
      supplierCode: supplier.code || '',
      amount,
      appliedAmount,
      remaining,
      status,
      currency: 'CNY',
      allocations: (prepayment.allocations || []).map(item => {
        const invoice = state.invoices.find(row => row.id === item.invoiceId) || {}
        return {
          ...item,
          invoiceNo: invoice.no || item.invoiceNo || ''
        }
      })
    }
  }

  function supplierUsage(supplierId) {
    const invoices = state.invoices
      .map(decorateInvoice)
      .filter(item => item.supplierId === supplierId && item.status !== 'DRAFT' && item.status !== 'VOID')
    const outstanding = round2(invoices.reduce((sum, item) => sum + item.outstanding, 0))
    const overdueAmount = round2(invoices
      .filter(item => item.overdue)
      .reduce((sum, item) => sum + item.outstanding, 0))
    const prepaid = round2(state.prepayments
      .filter(item => item.supplierId === supplierId)
      .map(decoratePrepayment)
      .reduce((sum, item) => sum + item.remaining, 0))
    return { outstanding, overdueAmount, prepaid, invoiceCount: invoices.length }
  }

  function decorateSupplier(supplier) {
    const usage = supplierUsage(supplier.id)
    return {
      ...supplier,
      payableBalance: usage.outstanding,
      overdueAmount: usage.overdueAmount,
      prepaidBalance: usage.prepaid,
      invoiceCount: usage.invoiceCount
    }
  }

  function agingPayload() {
    const invoices = state.invoices
      .map(decorateInvoice)
      .filter(item => item.status !== 'DRAFT' && item.status !== 'VOID' && item.outstanding > 0)
    const { total, buckets } = buildAging(invoices, asOfDate)
    const suppliers = state.suppliers.map(supplier => {
      const rows = invoices.filter(item => item.supplierId === supplier.id)
      const bucketMap = {}
      buckets.forEach(bucket => {
        bucketMap[bucket.key] = round2(rows
          .filter(item => buildAging([item], asOfDate).buckets.find(b => b.amount > 0)?.key === bucket.key)
          .reduce((sum, item) => sum + item.outstanding, 0))
      })
      return {
        supplierId: supplier.id,
        supplierName: supplier.name,
        overdueDays: rows.reduce((max, item) => Math.max(max, item.overdueDays), 0),
        outstanding: round2(rows.reduce((sum, item) => sum + item.outstanding, 0)),
        buckets: bucketMap
      }
    }).filter(item => item.outstanding > 0)
    return { asOfDate, total, buckets, suppliers, invoices }
  }

  function dashboardPayload() {
    const invoices = state.invoices
      .map(decorateInvoice)
      .filter(item => item.status !== 'DRAFT' && item.status !== 'VOID')
    const totalPayable = round2(invoices.reduce((sum, item) => sum + item.outstanding, 0))
    const overdue = round2(invoices.filter(item => item.overdue).reduce((sum, item) => sum + item.outstanding, 0))
    const dueIn30 = round2(invoices
      .filter(item => !item.overdue && item.outstanding > 0 && dayDiff(asOfDate, item.dueDate) <= 30)
      .reduce((sum, item) => sum + item.outstanding, 0))
    const paidThisMonth = round2(state.payments
      .filter(item => item.date >= '2026-12-01' && item.date <= asOfDate)
      .reduce((sum, item) => sum + item.amount, 0))
    const prepaymentBalance = round2(state.prepayments
      .map(decoratePrepayment)
      .reduce((sum, item) => sum + item.remaining, 0))
    const suppliers = state.suppliers.map(decorateSupplier)
    return {
      asOfDate,
      currency: 'CNY',
      kpis: {
        totalPayable,
        overdue,
        dueIn30,
        paidThisMonth,
        invoiceCount: invoices.length,
        overdueCount: invoices.filter(item => item.overdue).length,
        prepaymentBalance,
        pendingPayments: state.payments.map(decoratePayment).filter(item => item.status !== 'ALLOCATED').length
      },
      aging: buildAging(invoices, asOfDate).buckets,
      topSuppliers: suppliers
        .filter(item => item.payableBalance > 0)
        .sort((a, b) => b.payableBalance - a.payableBalance)
        .slice(0, 5)
        .map(item => ({
          supplierId: item.id,
          supplierName: item.name,
          category: item.category,
          outstanding: item.payableBalance,
          overdueAmount: item.overdueAmount,
          prepaidBalance: item.prepaidBalance,
          status: item.status
        })),
      upcomingPayments: invoices
        .filter(item => !item.overdue && item.outstanding > 0)
        .sort((a, b) => a.dueDate.localeCompare(b.dueDate))
        .slice(0, 5)
        .map(item => ({
          invoiceId: item.id,
          invoiceNo: item.no,
          supplierName: item.supplierName,
          dueDate: item.dueDate,
          outstanding: item.outstanding,
          daysLeft: dayDiff(asOfDate, item.dueDate)
        })),
      prepayments: state.prepayments
        .map(decoratePrepayment)
        .filter(item => item.remaining > 0)
        .sort((a, b) => b.remaining - a.remaining)
        .slice(0, 4),
      trend: [
        { month: '2026-10', invoiced: 3180000, paid: 2260000 },
        { month: '2026-11', invoiced: 2760000, paid: 2080000 },
        { month: '2026-12', invoiced: 2413000, paid: 812000 }
      ]
    }
  }

  function invoiceDetail(invoice) {
    const decorated = decorateInvoice(invoice)
    const supplier = decorateSupplier(supplierById(invoice.supplierId))
    const payments = state.payments
      .map(decoratePayment)
      .filter(payment => payment.allocations.some(item => item.invoiceId === invoice.id))
    const prepayments = state.prepayments
      .map(decoratePrepayment)
      .filter(item => item.allocations.some(row => row.invoiceId === invoice.id))
    return {
      invoice: decorated,
      supplier,
      payments,
      prepayments,
      timeline: [
        { at: `${decorated.issueDate} 09:20`, title: '采购发票录入', by: decorated.owner || DEFAULT_ACTOR },
        ...(decorated.status !== 'DRAFT' ? [{ at: `${decorated.issueDate} 11:00`, title: '发票登记入账', by: '林清' }] : []),
        ...payments.map(payment => ({
          at: `${payment.date} 15:10`,
          title: `付款 ${payment.no} 核销 ${round2(payment.allocations.find(item => item.invoiceId === invoice.id)?.amount || 0).toFixed(2)} 元`,
          by: payment.owner || '林清'
        })),
        ...prepayments.map(item => ({
          at: `${item.date} 16:00`,
          title: `预付款 ${item.no} 核销`,
          by: item.owner || '林清'
        }))
      ]
    }
  }

  function applyAllocations(invoiceRows, paymentAmount, allocations = []) {
    let remaining = round2(paymentAmount)
    const applied = []
    allocations.forEach((item, index) => {
      const invoice = invoiceRows.find(row => row.id === item.invoiceId || row.no === item.invoiceId)
      if (!invoice) {
        throw fail(400, 'FL400201', `第 ${index + 1} 条核销对应的发票不存在`)
      }
      if (['DRAFT', 'VOID'].includes(invoice.status)) {
        throw fail(409, 'FL409201', `发票 ${invoice.no} 尚未登记或已作废，不可核销`)
      }
      const amount = round2(item.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400202', `第 ${index + 1} 条核销金额必须大于零`)
      }
      const outstanding = round2(invoice.amount - invoice.paidAmount)
      if (amount > outstanding) {
        throw fail(409, 'FL409202', `发票 ${invoice.no} 可核销金额不足，剩余 ${outstanding.toFixed(2)} 元`)
      }
      if (amount > remaining) {
        throw fail(409, 'FL409203', '核销金额超过付款单可用余额')
      }
      invoice.paidAmount = round2(invoice.paidAmount + amount)
      remaining = round2(remaining - amount)
      applied.push({ invoiceId: invoice.id, amount })
    })
    return applied
  }

  async function handle(path, { method = 'GET', body, actor } = {}) {
    if (latency) {
      await new Promise(resolve => setTimeout(resolve, latency))
    }
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()

    if (pathname === `${PREFIX}/dashboard` && verb === 'GET') {
      return dashboardPayload()
    }

    if (pathname === `${PREFIX}/suppliers` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.suppliers.map(decorateSupplier)
      if (keyword) {
        items = items.filter(item =>
          `${item.code} ${item.name} ${item.shortName} ${item.contact}`
            .toLowerCase().includes(keyword))
      }
      if (query.category && query.category !== 'ALL') {
        items = items.filter(item => item.category === query.category)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => b.payableBalance - a.payableBalance)
      return {
        ...paginate(items, { ...query, size: query.size || 50 }),
        summary: {
          total: items.length,
          frozen: items.filter(item => item.status === 'FROZEN').length,
          payable: round2(items.reduce((sum, item) => sum + item.payableBalance, 0)),
          prepaid: round2(items.reduce((sum, item) => sum + item.prepaidBalance, 0))
        }
      }
    }

    if (pathname === `${PREFIX}/suppliers` && verb === 'POST') {
      const name = String(body?.name || '').trim()
      if (!name) {
        throw fail(400, 'FL400210', '供应商名称不能为空')
      }
      if (state.suppliers.some(item => item.name === name)) {
        throw fail(409, 'FL409210', '供应商名称已存在')
      }
      const supplier = {
        id: nextId('sup'),
        code: `S-2026-${String(state.supplierSerial++).padStart(3, '0')}`,
        name,
        shortName: body?.shortName || name.slice(0, 4),
        category: body?.category || 'MATERIAL',
        contact: body?.contact || '',
        phone: body?.phone || '',
        email: body?.email || '',
        taxNo: body?.taxNo || '',
        bankAccount: body?.bankAccount || '',
        paymentTerms: Number(body?.paymentTerms) || 30,
        status: 'ACTIVE',
        owner: actor || DEFAULT_ACTOR,
        createdAt: asOfDate
      }
      state.suppliers.unshift(supplier)
      return decorateSupplier(supplier)
    }

    const supplierMatch = pathname.match(/^\/api\/fin\/ap\/suppliers\/([^/]+)$/)
    if (supplierMatch && verb === 'PUT') {
      const supplier = supplierById(supplierMatch[1])
      ;['contact', 'phone', 'email', 'bankAccount', 'owner', 'category', 'paymentTerms', 'status'].forEach(key => {
        if (body?.[key] !== undefined) {
          supplier[key] = body[key]
        }
      })
      return decorateSupplier(supplier)
    }

    if (pathname === `${PREFIX}/invoices` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.invoices.map(decorateInvoice)
      if (query.supplierId) {
        items = items.filter(item => item.supplierId === query.supplierId)
      }
      if (keyword) {
        items = items.filter(item =>
          `${item.no} ${item.invoiceNo} ${item.supplierName} ${item.memo}`.toLowerCase().includes(keyword))
      }
      if (query.status && query.status !== 'ALL') {
        items = query.status === 'OVERDUE'
          ? items.filter(item => item.overdue)
          : items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.issueDate === b.issueDate
        ? b.no.localeCompare(a.no)
        : b.issueDate.localeCompare(a.issueDate)))
      return {
        ...paginate(items, query),
        summary: {
          count: items.length,
          amount: round2(items.reduce((sum, item) => sum + item.amount, 0)),
          outstanding: round2(items.reduce((sum, item) => sum + item.outstanding, 0)),
          overdue: round2(items.filter(item => item.overdue).reduce((sum, item) => sum + item.outstanding, 0))
        }
      }
    }

    if (pathname === `${PREFIX}/invoices` && verb === 'POST') {
      const supplier = supplierById(body?.supplierId)
      const amount = round2(body?.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400220', '发票金额必须大于零')
      }
      if (body?.dueDate && body?.issueDate && body.dueDate < body.issueDate) {
        throw fail(400, 'FL400221', '到期日不能早于开票日')
      }
      const invoice = {
        id: nextId('api'),
        no: invoiceNo(state.invoiceSerial++),
        supplierId: supplier.id,
        invoiceNo: body?.invoiceNo || `待补录-${state.invoiceSerial}`,
        issueDate: body?.issueDate || asOfDate,
        dueDate: body?.dueDate || asOfDate,
        amount,
        paidAmount: 0,
        status: 'DRAFT',
        memo: body?.memo || '采购发票',
        owner: actor || DEFAULT_ACTOR,
        lines: Array.isArray(body?.lines) && body.lines.length
          ? body.lines
          : [{ name: body?.memo || '采购商品/服务', qty: 1, unitPrice: round2(amount / 1.13), taxRate: Number(body?.taxRate) || 13, amount }]
      }
      state.invoices.unshift(invoice)
      return decorateInvoice(invoice)
    }

    const registerMatch = pathname.match(/^\/api\/fin\/ap\/invoices\/([^/]+)\/register$/)
    if (registerMatch && verb === 'POST') {
      const invoice = invoiceById(registerMatch[1])
      if (invoice.status !== 'DRAFT') {
        throw fail(409, 'FL409220', '仅草稿状态的采购发票可登记入账')
      }
      invoice.status = 'REGISTERED'
      invoice.registeredAt = `${asOfDate} 11:00`
      return { invoice: decorateInvoice(invoice), supplier: decorateSupplier(supplierById(invoice.supplierId)) }
    }

    const invoiceMatch = pathname.match(/^\/api\/fin\/ap\/invoices\/([^/]+)$/)
    if (invoiceMatch && verb === 'GET') {
      return invoiceDetail(invoiceById(invoiceMatch[1]))
    }

    if (pathname === `${PREFIX}/payments` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.payments.map(decoratePayment)
      if (query.supplierId) {
        items = items.filter(item => item.supplierId === query.supplierId)
      }
      if (keyword) {
        items = items.filter(item =>
          `${item.no} ${item.supplierName} ${item.memo}`.toLowerCase().includes(keyword))
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.date === b.date ? b.no.localeCompare(a.no) : b.date.localeCompare(a.date)))
      return {
        ...paginate(items, query),
        summary: {
          count: items.length,
          amount: round2(items.reduce((sum, item) => sum + item.amount, 0)),
          unallocated: round2(items.reduce((sum, item) => sum + item.remaining, 0))
        }
      }
    }

    if (pathname === `${PREFIX}/payments` && verb === 'POST') {
      const supplier = supplierById(body?.supplierId)
      if (supplier.status === 'FROZEN') {
        throw fail(409, 'FL409231', `供应商「${supplier.name}」已冻结，不可登记付款`)
      }
      const amount = round2(body?.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400230', '付款金额必须大于零')
      }
      const invoiceRows = state.invoices.filter(item => item.supplierId === supplier.id)
      const allocations = applyAllocations(invoiceRows, amount, body?.allocations || [])
      const payment = {
        id: nextId('pay'),
        no: paymentNo(state.paymentSerial++),
        supplierId: supplier.id,
        date: body?.date || asOfDate,
        amount,
        method: body?.method || 'BANK',
        bankAccount: body?.bankAccount || supplier.bankAccount || '',
        memo: body?.memo || '',
        owner: actor || DEFAULT_ACTOR,
        allocations
      }
      state.payments.unshift(payment)
      return decoratePayment(payment)
    }

    const writeOffMatch = pathname.match(/^\/api\/fin\/ap\/payments\/([^/]+)\/write-off$/)
    if (writeOffMatch && verb === 'POST') {
      const payment = paymentById(writeOffMatch[1])
      const supplier = supplierById(payment.supplierId)
      if (supplier.status === 'FROZEN') {
        throw fail(409, 'FL409232', `供应商「${supplier.name}」已冻结，不可核销付款`)
      }
      const allocated = round2(payment.allocations
        .reduce((sum, item) => sum + (Number(item.amount) || 0), 0))
      const remaining = round2(payment.amount - allocated)
      if (remaining <= 0) {
        throw fail(409, 'FL409230', '该付款单已全部核销')
      }
      const invoiceRows = state.invoices.filter(item => item.supplierId === payment.supplierId)
      const applied = applyAllocations(invoiceRows, remaining, body?.allocations || [])
      payment.allocations = [...payment.allocations, ...applied]
      return decoratePayment(payment)
    }

    if (pathname === `${PREFIX}/prepayments` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.prepayments.map(decoratePrepayment)
      if (query.supplierId) {
        items = items.filter(item => item.supplierId === query.supplierId)
      }
      if (keyword) {
        items = items.filter(item =>
          `${item.no} ${item.supplierName} ${item.memo} ${item.purpose}`.toLowerCase().includes(keyword))
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => b.date.localeCompare(a.date))
      return {
        ...paginate(items, query),
        summary: {
          count: items.length,
          amount: round2(items.reduce((sum, item) => sum + item.amount, 0)),
          remaining: round2(items.reduce((sum, item) => sum + item.remaining, 0))
        }
      }
    }

    if (pathname === `${PREFIX}/prepayments` && verb === 'POST') {
      const supplier = supplierById(body?.supplierId)
      if (supplier.status === 'FROZEN') {
        throw fail(409, 'FL409241', `供应商「${supplier.name}」已冻结，不可登记预付款`)
      }
      const amount = round2(body?.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400240', '预付款金额必须大于零')
      }
      const prepayment = {
        id: nextId('pre'),
        no: prepaymentNo(state.prepaymentSerial++),
        supplierId: supplier.id,
        date: body?.date || asOfDate,
        amount,
        appliedAmount: 0,
        method: body?.method || 'BANK',
        memo: body?.memo || '',
        purpose: body?.purpose || '',
        owner: actor || DEFAULT_ACTOR,
        allocations: []
      }
      state.prepayments.unshift(prepayment)
      return decoratePrepayment(prepayment)
    }

    const applyPrepaymentMatch = pathname.match(/^\/api\/fin\/ap\/prepayments\/([^/]+)\/apply$/)
    if (applyPrepaymentMatch && verb === 'POST') {
      const prepayment = prepaymentById(applyPrepaymentMatch[1])
      const supplier = supplierById(prepayment.supplierId)
      if (supplier.status === 'FROZEN') {
        throw fail(409, 'FL409242', `供应商「${supplier.name}」已冻结，不可核销预付款`)
      }
      const remaining = round2(prepayment.amount - prepayment.appliedAmount)
      if (remaining <= 0) {
        throw fail(409, 'FL409240', '该预付款已全部核销')
      }
      const invoiceRows = state.invoices.filter(item => item.supplierId === prepayment.supplierId)
      const applied = applyAllocations(invoiceRows, remaining, body?.allocations || [])
      prepayment.appliedAmount = round2(prepayment.appliedAmount
        + applied.reduce((sum, item) => sum + item.amount, 0))
      prepayment.allocations = [...prepayment.allocations, ...applied]
      return decoratePrepayment(prepayment)
    }

    if (pathname === `${PREFIX}/aging` && verb === 'GET') {
      return agingPayload()
    }

    throw fail(404, 'FL404200', `未实现的应付接口：${verb} ${pathname}`)
  }

  return {
    handles(path) {
      return String(path || '').startsWith(PREFIX)
    },
    handle,
    state
  }
}

export { AP_PERMISSIONS }
