// 应收与收入演示数据与本地传输层：与 /api/fin/ar/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + backend.js 适配

import { buildAging } from '../shared/aging'
import { AR_PERMISSIONS } from './constants'

const PREFIX = '/api/fin/ar'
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
  return `SI-2026-${String(seq).padStart(4, '0')}`
}

function receiptNo(seq) {
  return `RC-2026-${String(seq).padStart(4, '0')}`
}

function createSeed() {
  const customers = [
    {
      id: 'cus_1001',
      code: 'C-2024-001',
      name: '上海云启智能科技有限公司',
      shortName: '云启智能',
      level: 'A',
      industry: '智能制造',
      contact: '陈立',
      phone: '138-0172-6621',
      email: 'chenli@yunqi-ai.com',
      taxNo: '91310115MA1K4Q7X2P',
      address: '上海市浦东新区张江高科技园区科苑路 88 号',
      creditLimit: 1200000,
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '林清',
      createdAt: '2024-03-12'
    },
    {
      id: 'cus_1002',
      code: 'C-2024-008',
      name: '苏州恒泰精密制造有限公司',
      shortName: '恒泰精密',
      level: 'B',
      industry: '精密制造',
      contact: '周敏',
      phone: '139-6228-1180',
      email: 'zhoumin@hengtai-mfg.com',
      taxNo: '91320505MA1WQ2H93K',
      address: '江苏省苏州市工业园区星湖街 218 号',
      creditLimit: 600000,
      paymentTerms: 45,
      status: 'ACTIVE',
      owner: '朱峰',
      createdAt: '2024-07-01'
    },
    {
      id: 'cus_1003',
      code: 'C-2025-012',
      name: '深圳前海数字金融科技有限公司',
      shortName: '前海数科',
      level: 'A',
      industry: '金融科技',
      contact: '黄蕾',
      phone: '136-3299-7742',
      email: 'huanglei@qhfintech.cn',
      taxNo: '91440300MA5FJ8L27C',
      address: '广东省深圳市前海深港合作区前湾一路 1 号',
      creditLimit: 1200000,
      paymentTerms: 60,
      status: 'ACTIVE',
      owner: '林清',
      createdAt: '2025-02-18'
    },
    {
      id: 'cus_1004',
      code: 'C-2025-021',
      name: '杭州青禾医疗科技有限公司',
      shortName: '青禾医疗',
      level: 'B',
      industry: '医疗健康',
      contact: '沈岚',
      phone: '137-5821-3390',
      email: 'shenlan@qinghe-med.com',
      taxNo: '91330108MA2GXK6P5N',
      address: '浙江省杭州市滨江区江陵路 1760 号',
      creditLimit: 600000,
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '孙浩',
      createdAt: '2025-04-09'
    },
    {
      id: 'cus_1005',
      code: 'C-2025-030',
      name: '北京中科智联信息技术有限公司',
      shortName: '中科智联',
      level: 'C',
      industry: '信息服务',
      contact: '赵宇',
      phone: '135-1108-2266',
      email: 'zhaoyu@zkzl-it.com',
      taxNo: '91110108MA01C9T42R',
      address: '北京市海淀区中关村南大街 5 号',
      creditLimit: 220000,
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '朱峰',
      createdAt: '2025-06-16'
    },
    {
      id: 'cus_1006',
      code: 'C-2024-015',
      name: '成都锦江建设工程有限公司',
      shortName: '锦江建设',
      level: 'C',
      industry: '工程建设',
      contact: '唐勇',
      phone: '139-8066-5512',
      email: 'tangyong@jj-construction.cn',
      taxNo: '91510104MA6C2K8X1D',
      address: '四川省成都市锦江区红星路三段 1 号',
      creditLimit: 200000,
      paymentTerms: 45,
      status: 'FROZEN',
      owner: '孙浩',
      createdAt: '2024-09-23'
    },
    {
      id: 'cus_1007',
      code: 'C-2025-044',
      name: '广州海丝供应链管理有限公司',
      shortName: '海丝供应链',
      level: 'B',
      industry: '供应链服务',
      contact: '梁欣',
      phone: '138-2608-9931',
      email: 'liangxin@haisi-scm.com',
      taxNo: '91440101MA5D3Q7B9L',
      address: '广东省广州市南沙区港前大道 5 号',
      creditLimit: 700000,
      paymentTerms: 30,
      status: 'ACTIVE',
      owner: '林清',
      createdAt: '2025-08-12'
    }
  ]

  const invoices = [
    {
      id: 'ari_1001',
      no: invoiceNo(1),
      customerId: 'cus_1001',
      issueDate: '2026-12-02',
      dueDate: '2027-01-01',
      amount: 452000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '企业协同平台年度订阅（2026-2027）',
      owner: '林清',
      lines: [
        { name: '丰麟云枢企业版年度订阅', qty: 1, unitPrice: 400000, taxRate: 13, amount: 452000 }
      ]
    },
    {
      id: 'ari_1002',
      no: invoiceNo(2),
      customerId: 'cus_1001',
      issueDate: '2026-11-08',
      dueDate: '2026-12-08',
      amount: 339000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '智能工厂数据中台实施服务',
      owner: '林清',
      lines: [
        { name: '数据中台实施服务（一期）', qty: 1, unitPrice: 300000, taxRate: 13, amount: 339000 }
      ]
    },
    {
      id: 'ari_1003',
      no: invoiceNo(3),
      customerId: 'cus_1002',
      issueDate: '2026-10-20',
      dueDate: '2026-11-19',
      amount: 565000,
      paidAmount: 300000,
      status: 'ISSUED',
      memo: '精密产线 MES 系统年度运维',
      owner: '朱峰',
      lines: [
        { name: 'MES 系统年度运维服务', qty: 1, unitPrice: 500000, taxRate: 13, amount: 565000 }
      ]
    },
    {
      id: 'ari_1004',
      no: invoiceNo(4),
      customerId: 'cus_1002',
      issueDate: '2026-09-15',
      dueDate: '2026-10-15',
      amount: 226000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '质量追溯模块许可',
      owner: '朱峰',
      lines: [
        { name: '质量追溯模块永久许可', qty: 1, unitPrice: 200000, taxRate: 13, amount: 226000 }
      ]
    },
    {
      id: 'ari_1005',
      no: invoiceNo(5),
      customerId: 'cus_1003',
      issueDate: '2026-08-01',
      dueDate: '2026-08-31',
      amount: 904000,
      paidAmount: 200000,
      status: 'ISSUED',
      memo: '金融风控平台建设项目',
      owner: '林清',
      lines: [
        { name: '风控平台建设（里程碑二）', qty: 1, unitPrice: 800000, taxRate: 13, amount: 904000 }
      ]
    },
    {
      id: 'ari_1006',
      no: invoiceNo(6),
      customerId: 'cus_1003',
      issueDate: '2026-11-25',
      dueDate: '2026-12-25',
      amount: 678000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '反洗钱模型年度订阅',
      owner: '林清',
      lines: [
        { name: '反洗钱模型年度订阅', qty: 1, unitPrice: 600000, taxRate: 13, amount: 678000 }
      ]
    },
    {
      id: 'ari_1007',
      no: invoiceNo(7),
      customerId: 'cus_1004',
      issueDate: '2026-12-05',
      dueDate: '2027-01-04',
      amount: 127000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '医院运营分析看板实施',
      owner: '孙浩',
      lines: [
        { name: '运营分析看板实施服务', qty: 1, unitPrice: 112389.38, taxRate: 13, amount: 127000 }
      ]
    },
    {
      id: 'ari_1008',
      no: invoiceNo(8),
      customerId: 'cus_1004',
      issueDate: '2026-11-01',
      dueDate: '2026-12-01',
      amount: 56000,
      paidAmount: 56000,
      status: 'ISSUED',
      memo: '医保结算接口联调',
      owner: '孙浩',
      lines: [
        { name: '医保结算接口联调', qty: 1, unitPrice: 49557.52, taxRate: 13, amount: 56000 }
      ]
    },
    {
      id: 'ari_1009',
      no: invoiceNo(9),
      customerId: 'cus_1005',
      issueDate: '2026-10-25',
      dueDate: '2026-11-24',
      amount: 113000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '门户网站改版项目尾款',
      owner: '朱峰',
      lines: [
        { name: '门户网站改版（尾款）', qty: 1, unitPrice: 100000, taxRate: 13, amount: 113000 }
      ]
    },
    {
      id: 'ari_1010',
      no: invoiceNo(10),
      customerId: 'cus_1005',
      issueDate: '2026-12-10',
      dueDate: '2027-01-09',
      amount: 87000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '运维托管服务（2026Q4）',
      owner: '朱峰',
      lines: [
        { name: '运维托管服务 2026Q4', qty: 1, unitPrice: 76991.15, taxRate: 13, amount: 87000 }
      ]
    },
    {
      id: 'ari_1011',
      no: invoiceNo(11),
      customerId: 'cus_1006',
      issueDate: '2026-09-01',
      dueDate: '2026-10-01',
      amount: 180000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '工程项目管理系统许可',
      owner: '孙浩',
      lines: [
        { name: '工程项目管理系统许可', qty: 1, unitPrice: 159292.04, taxRate: 13, amount: 180000 }
      ]
    },
    {
      id: 'ari_1012',
      no: invoiceNo(12),
      customerId: 'cus_1007',
      issueDate: '2026-12-15',
      dueDate: '2027-01-14',
      amount: 98500,
      paidAmount: 0,
      status: 'DRAFT',
      memo: '供应链协同平台订阅（待开票）',
      owner: '林清',
      lines: [
        { name: '供应链协同平台年度订阅', qty: 1, unitPrice: 87168.14, taxRate: 13, amount: 98500 }
      ]
    },
    {
      id: 'ari_1013',
      no: invoiceNo(13),
      customerId: 'cus_1007',
      issueDate: '2026-10-10',
      dueDate: '2026-11-09',
      amount: 420000,
      paidAmount: 200000,
      status: 'ISSUED',
      memo: '关务单证自动化项目',
      owner: '林清',
      lines: [
        { name: '关务单证自动化实施', qty: 1, unitPrice: 371681.42, taxRate: 13, amount: 420000 }
      ]
    },
    {
      id: 'ari_1014',
      no: invoiceNo(14),
      customerId: 'cus_1001',
      issueDate: '2026-07-01',
      dueDate: '2026-07-31',
      amount: 150000,
      paidAmount: 0,
      status: 'ISSUED',
      memo: '历史项目尾款（多次催收未回）',
      owner: '林清',
      lines: [
        { name: '历史项目尾款', qty: 1, unitPrice: 132743.36, taxRate: 13, amount: 150000 }
      ]
    }
  ]

  const receipts = [
    {
      id: 'arr_1001',
      no: receiptNo(1),
      customerId: 'cus_1002',
      date: '2026-12-05',
      amount: 300000,
      method: 'BANK',
      bankAccount: '招商银行 6225 **** 8890',
      memo: 'MES 运维首期回款',
      owner: '朱峰',
      allocations: [{ invoiceId: 'ari_1003', amount: 300000 }]
    },
    {
      id: 'arr_1002',
      no: receiptNo(2),
      customerId: 'cus_1003',
      date: '2026-11-28',
      amount: 200000,
      method: 'ACCEPTANCE',
      bankAccount: '中国银行 6217 **** 3321',
      memo: '风控平台里程碑回款',
      owner: '林清',
      allocations: [{ invoiceId: 'ari_1005', amount: 200000 }]
    },
    {
      id: 'arr_1003',
      no: receiptNo(3),
      customerId: 'cus_1004',
      date: '2026-12-01',
      amount: 56000,
      method: 'BANK',
      bankAccount: '工商银行 6222 **** 1188',
      memo: '医保接口联调结清',
      owner: '孙浩',
      allocations: [{ invoiceId: 'ari_1008', amount: 56000 }]
    },
    {
      id: 'arr_1004',
      no: receiptNo(4),
      customerId: 'cus_1007',
      date: '2026-12-16',
      amount: 200000,
      method: 'BANK',
      bankAccount: '建设银行 6217 **** 5502',
      memo: '关务项目进度款',
      owner: '林清',
      allocations: [{ invoiceId: 'ari_1013', amount: 200000 }]
    },
    {
      id: 'arr_1005',
      no: receiptNo(5),
      customerId: 'cus_1001',
      date: '2026-12-17',
      amount: 120000,
      method: 'BANK',
      bankAccount: '招商银行 6225 **** 8890',
      memo: '数据中台项目回款（待到账核销）',
      owner: '林清',
      allocations: []
    },
    {
      id: 'arr_1006',
      no: receiptNo(6),
      customerId: 'cus_1005',
      date: '2026-12-18',
      amount: 40000,
      method: 'CASH',
      bankAccount: '现金',
      memo: '门户改版项目部分回款',
      owner: '朱峰',
      allocations: []
    }
  ]

  const collectionStates = {
    ari_1002: { status: 'OPEN', lastContact: '2026-12-14', promiseDate: '' },
    ari_1003: { status: 'PROMISED', lastContact: '2026-12-15', promiseDate: '2026-12-24' },
    ari_1004: { status: 'OPEN', lastContact: '2026-12-10', promiseDate: '' },
    ari_1005: { status: 'ESCALATED', lastContact: '2026-12-12', promiseDate: '' },
    ari_1009: { status: 'OPEN', lastContact: '2026-12-16', promiseDate: '' },
    ari_1011: { status: 'ESCALATED', lastContact: '2026-12-08', promiseDate: '' },
    ari_1013: { status: 'OPEN', lastContact: '2026-12-13', promiseDate: '' },
    ari_1014: { status: 'PROMISED', lastContact: '2026-12-11', promiseDate: '2026-12-28' }
  }

  return {
    asOfDate: AS_OF_DATE,
    customers,
    invoices,
    receipts,
    collectionStates,
    collectionHistory: {},
    invoiceSerial: 15,
    receiptSerial: 7,
    customerSerial: 8
  }
}

export function createArMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function customerById(id) {
    const customer = state.customers.find(item => item.id === id || item.code === id)
    if (!customer) {
      throw fail(404, 'FL404101', '客户不存在')
    }
    return customer
  }

  function invoiceById(id) {
    const invoice = state.invoices.find(item => item.id === id || item.no === id)
    if (!invoice) {
      throw fail(404, 'FL404102', '销售发票不存在')
    }
    return invoice
  }

  function receiptById(id) {
    const receipt = state.receipts.find(item => item.id === id || item.no === id)
    if (!receipt) {
      throw fail(404, 'FL404103', '收款单不存在')
    }
    return receipt
  }

  function decorateInvoice(invoice) {
    const customer = state.customers.find(item => item.id === invoice.customerId) || {}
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
        status = 'ISSUED'
      }
    }
    const taxRate = invoice.lines?.[0]?.taxRate ?? 13
    const netAmount = round2(amount / (1 + taxRate / 100))
    return {
      ...invoice,
      customerName: customer.name || '',
      customerCode: customer.code || '',
      customerLevel: customer.level || '',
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

  function decorateReceipt(receipt) {
    const customer = state.customers.find(item => item.id === receipt.customerId) || {}
    const allocatedAmount = round2((receipt.allocations || [])
      .reduce((sum, item) => sum + (Number(item.amount) || 0), 0))
    const amount = round2(receipt.amount)
    const remaining = round2(Math.max(0, amount - allocatedAmount))
    let status = 'DRAFT'
    if (remaining <= 0 && amount > 0) {
      status = 'ALLOCATED'
    } else if (allocatedAmount > 0) {
      status = 'PARTIAL'
    }
    return {
      ...receipt,
      customerName: customer.name || '',
      customerCode: customer.code || '',
      amount,
      allocatedAmount,
      remaining,
      status,
      currency: 'CNY',
      allocations: (receipt.allocations || []).map(item => {
        const invoice = state.invoices.find(row => row.id === item.invoiceId) || {}
        return {
          ...item,
          invoiceNo: invoice.no || item.invoiceNo || '',
          invoiceAmount: invoice.amount || 0
        }
      })
    }
  }

  function customerUsage(customerId) {
    const invoices = state.invoices
      .map(decorateInvoice)
      .filter(item => item.customerId === customerId && item.status !== 'DRAFT' && item.status !== 'VOID')
    const usedCredit = round2(invoices.reduce((sum, item) => sum + item.outstanding, 0))
    const overdueAmount = round2(invoices
      .filter(item => item.overdue)
      .reduce((sum, item) => sum + item.outstanding, 0))
    return { usedCredit, overdueAmount, invoiceCount: invoices.length }
  }

  function decorateCustomer(customer) {
    const usage = customerUsage(customer.id)
    const creditLimit = round2(customer.creditLimit)
    const ratio = creditLimit > 0 ? usage.usedCredit / creditLimit : 0
    let creditStatus = 'NORMAL'
    if (ratio >= 1) {
      creditStatus = 'EXCEEDED'
    } else if (ratio >= 0.8) {
      creditStatus = 'WARNING'
    }
    return {
      ...customer,
      creditLimit,
      usedCredit: usage.usedCredit,
      availableCredit: round2(Math.max(0, creditLimit - usage.usedCredit)),
      creditRatio: Math.round(ratio * 1000) / 10,
      creditStatus,
      overdueAmount: usage.overdueAmount,
      invoiceCount: usage.invoiceCount
    }
  }

  function collectionLevel(overdueDays) {
    if (overdueDays > 90) {
      return 'ESCALATED'
    }
    return overdueDays > 30 ? 'URGENT' : 'NORMAL'
  }

  function collectionItems() {
    return state.invoices
      .map(decorateInvoice)
      .filter(item => item.overdue)
      .sort((a, b) => b.overdueDays - a.overdueDays)
      .map(invoice => {
        const saved = state.collectionStates[invoice.id] || {}
        return {
          id: `col_${invoice.id}`,
          invoiceId: invoice.id,
          invoiceNo: invoice.no,
          customerId: invoice.customerId,
          customerName: invoice.customerName,
          dueDate: invoice.dueDate,
          overdueDays: invoice.overdueDays,
          outstanding: invoice.outstanding,
          level: collectionLevel(invoice.overdueDays),
          status: saved.status || 'OPEN',
          lastContact: saved.lastContact || '',
          promiseDate: saved.promiseDate || '',
          owner: invoice.owner,
          history: state.collectionHistory[invoice.id] || []
        }
      })
  }

  function agingPayload() {
    const invoices = state.invoices
      .map(decorateInvoice)
      .filter(item => item.status !== 'DRAFT' && item.status !== 'VOID' && item.outstanding > 0)
    const { total, buckets } = buildAging(invoices, asOfDate)
    const customers = state.customers.map(customer => {
      const rows = invoices.filter(item => item.customerId === customer.id)
      const bucketMap = {}
      buckets.forEach(bucket => {
        bucketMap[bucket.key] = round2(rows
          .filter(item => buildAging([item], asOfDate).buckets.find(b => b.amount > 0)?.key === bucket.key)
          .reduce((sum, item) => sum + item.outstanding, 0))
      })
      return {
        customerId: customer.id,
        customerName: customer.name,
        overdueDays: rows.reduce((max, item) => Math.max(max, item.overdueDays), 0),
        outstanding: round2(rows.reduce((sum, item) => sum + item.outstanding, 0)),
        buckets: bucketMap
      }
    }).filter(item => item.outstanding > 0)
    return { asOfDate, total, buckets, customers, invoices }
  }

  function dashboardPayload() {
    const invoices = state.invoices
      .map(decorateInvoice)
      .filter(item => item.status !== 'DRAFT' && item.status !== 'VOID')
    const totalOutstanding = round2(invoices.reduce((sum, item) => sum + item.outstanding, 0))
    const overdue = round2(invoices.filter(item => item.overdue).reduce((sum, item) => sum + item.outstanding, 0))
    const dueIn30 = round2(invoices
      .filter(item => !item.overdue && item.outstanding > 0 && dayDiff(asOfDate, item.dueDate) <= 30)
      .reduce((sum, item) => sum + item.outstanding, 0))
    const collectedThisMonth = round2(state.receipts
      .filter(item => item.date >= '2026-12-01' && item.date <= asOfDate)
      .reduce((sum, item) => sum + item.amount, 0))
    const customers = state.customers.map(decorateCustomer)
    const alerts = customers
      .filter(item => item.creditStatus !== 'NORMAL')
      .sort((a, b) => b.creditRatio - a.creditRatio)
      .map(item => ({
        customerId: item.id,
        customerName: item.name,
        creditLimit: item.creditLimit,
        usedCredit: item.usedCredit,
        creditRatio: item.creditRatio,
        creditStatus: item.creditStatus,
        overdueAmount: item.overdueAmount
      }))
    const collections = collectionItems()
    return {
      asOfDate,
      currency: 'CNY',
      kpis: {
        totalOutstanding,
        overdue,
        dueIn30,
        collectedThisMonth,
        invoiceCount: invoices.length,
        overdueCount: invoices.filter(item => item.overdue).length,
        creditAlerts: alerts.length,
        collectionOpen: collections.filter(item => item.status !== 'CLOSED').length
      },
      aging: buildAging(invoices, asOfDate).buckets,
      topCustomers: customers
        .filter(item => item.usedCredit > 0)
        .sort((a, b) => b.usedCredit - a.usedCredit)
        .slice(0, 5)
        .map(item => ({
          customerId: item.id,
          customerName: item.name,
          level: item.level,
          outstanding: item.usedCredit,
          overdueAmount: item.overdueAmount,
          creditLimit: item.creditLimit,
          creditRatio: item.creditRatio,
          creditStatus: item.creditStatus
        })),
      creditAlerts: alerts,
      collectionReminders: collections.slice(0, 5),
      trend: [
        { month: '2026-10', issued: 2860000, collected: 1980000 },
        { month: '2026-11', issued: 3120000, collected: 2450000 },
        { month: '2026-12', issued: 2280000, collected: 1236000 }
      ]
    }
  }

  function invoiceDetail(invoice) {
    const decorated = decorateInvoice(invoice)
    const customer = decorateCustomer(customerById(invoice.customerId))
    const receipts = state.receipts
      .map(decorateReceipt)
      .filter(receipt => receipt.allocations.some(item => item.invoiceId === invoice.id))
    const projected = round2(customer.usedCredit + decorated.outstanding)
    return {
      invoice: decorated,
      customer,
      receipts,
      credit: {
        creditLimit: customer.creditLimit,
        usedCredit: customer.usedCredit,
        availableCredit: customer.availableCredit,
        creditRatio: customer.creditRatio,
        creditStatus: customer.creditStatus,
        projected,
        projectedRatio: customer.creditLimit > 0
          ? Math.round((projected / customer.creditLimit) * 1000) / 10
          : 0
      },
      timeline: [
        { at: `${decorated.issueDate} 09:30`, title: '发票创建', by: decorated.owner || DEFAULT_ACTOR },
        ...(decorated.status !== 'DRAFT' ? [{ at: `${decorated.issueDate} 10:05`, title: '确认开票并确认收入', by: '朱峰' }] : []),
        ...receipts.map(receipt => ({
          at: `${receipt.date} 14:20`,
          title: `收款 ${receipt.no} 核销 ${round2(receipt.allocations.find(item => item.invoiceId === invoice.id)?.amount || 0).toFixed(2)} 元`,
          by: receipt.owner || '林清'
        }))
      ]
    }
  }

  function applyAllocations(invoiceRows, receiptAmount, allocations = []) {
    let remaining = round2(receiptAmount)
    const applied = []
    allocations.forEach((item, index) => {
      const invoice = invoiceRows.find(row => row.id === item.invoiceId || row.no === item.invoiceId)
      if (!invoice) {
        throw fail(400, 'FL400101', `第 ${index + 1} 条核销对应的发票不存在`)
      }
      if (['DRAFT', 'VOID'].includes(invoice.status)) {
        throw fail(409, 'FL409101', `发票 ${invoice.no} 尚未开票或已作废，不可核销`)
      }
      const amount = round2(item.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400102', `第 ${index + 1} 条核销金额必须大于零`)
      }
      const outstanding = round2(invoice.amount - invoice.paidAmount)
      if (amount > outstanding) {
        throw fail(409, 'FL409102', `发票 ${invoice.no} 可核销金额不足，剩余 ${outstanding.toFixed(2)} 元`)
      }
      if (amount > remaining) {
        throw fail(409, 'FL409103', '核销金额超过收款单可用余额')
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

    if (pathname === `${PREFIX}/customers` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.customers.map(decorateCustomer)
      if (keyword) {
        items = items.filter(item =>
          `${item.code} ${item.name} ${item.shortName} ${item.contact} ${item.industry}`
            .toLowerCase().includes(keyword))
      }
      if (query.level && query.level !== 'ALL') {
        items = items.filter(item => item.level === query.level)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => b.usedCredit - a.usedCredit)
      return {
        ...paginate(items, { ...query, size: query.size || 50 }),
        summary: {
          total: items.length,
          exceeded: items.filter(item => item.creditStatus === 'EXCEEDED').length,
          warning: items.filter(item => item.creditStatus === 'WARNING').length,
          frozen: items.filter(item => item.status === 'FROZEN').length
        }
      }
    }

    if (pathname === `${PREFIX}/customers` && verb === 'POST') {
      const name = String(body?.name || '').trim()
      if (!name) {
        throw fail(400, 'FL400110', '客户名称不能为空')
      }
      if (state.customers.some(item => item.name === name)) {
        throw fail(409, 'FL409110', '客户名称已存在')
      }
      const creditLimit = round2(body?.creditLimit)
      if (creditLimit < 0) {
        throw fail(400, 'FL400111', '信用额度不能为负数')
      }
      const customer = {
        id: nextId('cus'),
        code: `C-2026-${String(state.customerSerial++).padStart(3, '0')}`,
        name,
        shortName: body?.shortName || name.slice(0, 4),
        level: body?.level || 'C',
        industry: body?.industry || '其他',
        contact: body?.contact || '',
        phone: body?.phone || '',
        email: body?.email || '',
        taxNo: body?.taxNo || '',
        address: body?.address || '',
        creditLimit,
        paymentTerms: Number(body?.paymentTerms) || 30,
        status: 'ACTIVE',
        owner: actor || DEFAULT_ACTOR,
        createdAt: asOfDate
      }
      state.customers.unshift(customer)
      return decorateCustomer(customer)
    }

    const customerMatch = pathname.match(/^\/api\/fin\/ar\/customers\/([^/]+)$/)
    if (customerMatch && verb === 'PUT') {
      const customer = customerById(customerMatch[1])
      if (body?.creditLimit !== undefined) {
        const creditLimit = round2(body.creditLimit)
        if (creditLimit < 0) {
          throw fail(400, 'FL400111', '信用额度不能为负数')
        }
        customer.creditLimit = creditLimit
      }
      if (body?.status) {
        customer.status = body.status
      }
      ;['contact', 'phone', 'email', 'address', 'owner', 'level', 'paymentTerms'].forEach(key => {
        if (body?.[key] !== undefined) {
          customer[key] = body[key]
        }
      })
      return decorateCustomer(customer)
    }

    if (pathname === `${PREFIX}/invoices` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.invoices.map(decorateInvoice)
      if (query.customerId) {
        items = items.filter(item => item.customerId === query.customerId)
      }
      if (keyword) {
        items = items.filter(item =>
          `${item.no} ${item.customerName} ${item.memo}`.toLowerCase().includes(keyword))
      }
      if (query.status && query.status !== 'ALL') {
        items = query.status === 'OVERDUE'
          ? items.filter(item => item.overdue)
          : items.filter(item => item.status === query.status)
      }
      items.sort((a, b) => (a.issueDate === b.issueDate
        ? b.no.localeCompare(a.no)
        : b.issueDate.localeCompare(a.issueDate)))
      const summary = {
        count: items.length,
        amount: round2(items.reduce((sum, item) => sum + item.amount, 0)),
        outstanding: round2(items.reduce((sum, item) => sum + item.outstanding, 0)),
        overdue: round2(items.filter(item => item.overdue).reduce((sum, item) => sum + item.outstanding, 0))
      }
      return { ...paginate(items, query), summary }
    }

    if (pathname === `${PREFIX}/invoices` && verb === 'POST') {
      const customer = customerById(body?.customerId)
      if (!customer) {
        throw fail(400, 'FL400120', '请选择客户')
      }
      const amount = round2(body?.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400121', '发票金额必须大于零')
      }
      if (body?.dueDate && body?.issueDate && body.dueDate < body.issueDate) {
        throw fail(400, 'FL400122', '到期日不能早于开票日')
      }
      const invoice = {
        id: nextId('ari'),
        no: invoiceNo(state.invoiceSerial++),
        customerId: customer.id,
        issueDate: body?.issueDate || asOfDate,
        dueDate: body?.dueDate || asOfDate,
        amount,
        paidAmount: 0,
        status: 'DRAFT',
        memo: body?.memo || '销售发票',
        owner: actor || DEFAULT_ACTOR,
        lines: Array.isArray(body?.lines) && body.lines.length
          ? body.lines
          : [{ name: body?.memo || '销售商品/服务', qty: 1, unitPrice: round2(amount / 1.13), taxRate: Number(body?.taxRate) || 13, amount }]
      }
      state.invoices.unshift(invoice)
      return decorateInvoice(invoice)
    }

    const invoiceActionMatch = pathname.match(/^\/api\/fin\/ar\/invoices\/([^/]+)\/issue$/)
    if (invoiceActionMatch && verb === 'POST') {
      const invoice = invoiceById(invoiceActionMatch[1])
      if (invoice.status !== 'DRAFT') {
        throw fail(409, 'FL409120', '仅草稿状态的销售发票可确认开票')
      }
      const customer = customerById(invoice.customerId)
      if (customer.status === 'FROZEN') {
        throw fail(409, 'FL409121', `客户「${customer.name}」已冻结，需解除冻结后再开票`)
      }
      invoice.status = 'ISSUED'
      invoice.issuedAt = `${asOfDate} 10:00`
      return { invoice: decorateInvoice(invoice), customer: decorateCustomer(customer) }
    }

    const invoiceMatch = pathname.match(/^\/api\/fin\/ar\/invoices\/([^/]+)$/)
    if (invoiceMatch && verb === 'GET') {
      return invoiceDetail(invoiceById(invoiceMatch[1]))
    }

    if (pathname === `${PREFIX}/receipts` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.receipts.map(decorateReceipt)
      if (query.customerId) {
        items = items.filter(item => item.customerId === query.customerId)
      }
      if (keyword) {
        items = items.filter(item =>
          `${item.no} ${item.customerName} ${item.memo}`.toLowerCase().includes(keyword))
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

    if (pathname === `${PREFIX}/receipts` && verb === 'POST') {
      const customer = customerById(body?.customerId)
      const amount = round2(body?.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400130', '收款金额必须大于零')
      }
      const invoiceRows = state.invoices.filter(item => item.customerId === customer.id)
      const allocations = applyAllocations(invoiceRows, amount, body?.allocations || [])
      const receipt = {
        id: nextId('arr'),
        no: receiptNo(state.receiptSerial++),
        customerId: customer.id,
        date: body?.date || asOfDate,
        amount,
        method: body?.method || 'BANK',
        bankAccount: body?.bankAccount || '',
        memo: body?.memo || '',
        owner: actor || DEFAULT_ACTOR,
        allocations
      }
      state.receipts.unshift(receipt)
      return decorateReceipt(receipt)
    }

    const writeOffMatch = pathname.match(/^\/api\/fin\/ar\/receipts\/([^/]+)\/write-off$/)
    if (writeOffMatch && verb === 'POST') {
      const receipt = receiptById(writeOffMatch[1])
      const allocated = round2(receipt.allocations
        .reduce((sum, item) => sum + (Number(item.amount) || 0), 0))
      const remaining = round2(receipt.amount - allocated)
      if (remaining <= 0) {
        throw fail(409, 'FL409130', '该收款单已全部核销')
      }
      const invoiceRows = state.invoices.filter(item => item.customerId === receipt.customerId)
      const applied = applyAllocations(invoiceRows, remaining, body?.allocations || [])
      receipt.allocations = [...receipt.allocations, ...applied]
      return decorateReceipt(receipt)
    }

    if (pathname === `${PREFIX}/aging` && verb === 'GET') {
      return agingPayload()
    }

    if (pathname === `${PREFIX}/collections` && verb === 'GET') {
      let items = collectionItems()
      if (query.level && query.level !== 'ALL') {
        items = items.filter(item => item.level === query.level)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      return {
        asOfDate,
        items,
        summary: {
          open: items.filter(item => item.status !== 'CLOSED').length,
          promised: items.filter(item => item.status === 'PROMISED').length,
          escalated: items.filter(item => item.status === 'ESCALATED').length,
          amount: round2(items.reduce((sum, item) => sum + item.outstanding, 0))
        }
      }
    }

    const remindMatch = pathname.match(/^\/api\/fin\/ar\/collections\/([^/]+)\/remind$/)
    if (remindMatch && verb === 'POST') {
      const invoiceId = remindMatch[1].replace(/^col_/, '')
      const invoice = invoiceById(invoiceId)
      const saved = state.collectionStates[invoice.id] || { status: 'OPEN', history: [] }
      const entry = {
        at: `${asOfDate} 16:00`,
        channel: body?.channel || '电话',
        note: body?.note || '已电话提醒客户财务安排付款',
        by: actor || DEFAULT_ACTOR
      }
      saved.lastContact = asOfDate
      saved.status = body?.status || saved.status || 'OPEN'
      saved.promiseDate = body?.promiseDate || saved.promiseDate || ''
      state.collectionStates[invoice.id] = saved
      state.collectionHistory[invoice.id] = [...(state.collectionHistory[invoice.id] || []), entry]
      return collectionItems().find(item => item.invoiceId === invoice.id)
    }

    throw fail(404, 'FL404100', `未实现的应收接口：${verb} ${pathname}`)
  }

  return {
    handles(path) {
      return String(path || '').startsWith(PREFIX)
    },
    handle,
    state
  }
}

export { AR_PERMISSIONS }
