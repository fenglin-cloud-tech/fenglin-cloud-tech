// 税务与发票演示数据与本地传输层：与 /api/fin/tax/** 请求/响应结构同形
// 仅在 mock 模式使用；真实模式统一走 api.js + backend.js 适配
// 说明：ecosystem/contracts/openapi/fin.yaml 目前尚未收录税务端点，
// 这里的路径按 /api/fin/** 的资源风格约定设计，待后端补齐契约后对齐。

import { TAX_PERMISSIONS } from './constants'

const PREFIX = '/api/fin/tax'
const AS_OF_DATE = '2026-12-18'
const CURRENT_PERIOD = '2026-12'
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

function invoice(direction, type, code, no, date, period, counterparty, taxNo, amount, taxRate, status, extra = {}) {
  const net = round2(amount)
  const tax = round2(net * taxRate)
  return {
    id: extra.id || `tinv_${code.slice(-4)}${no.slice(-4)}`,
    direction,
    type,
    code,
    no,
    invoiceDate: date,
    period,
    counterparty,
    taxNo,
    amount: net,
    taxRate,
    taxAmount: tax,
    total: round2(net + tax),
    status,
    verifiedAt: extra.verifiedAt || '',
    registeredAt: extra.registeredAt || '',
    voucherNo: extra.voucherNo || '',
    abnormalReason: extra.abnormalReason || '',
    memo: extra.memo || '',
    source: extra.source || 'POOL'
  }
}

function createSeed() {
  const invoices = [
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600111', '23889901', '2026-12-03', '2026-12', '上海云启智能科技有限公司', '91310115MA1K4Q7X2P', 400000, 0.13, 'REGISTERED', { verifiedAt: '2026-12-03 10:20', registeredAt: '2026-12-03 15:00', voucherNo: '记-2026-12-0003', memo: '企业协同平台年度订阅' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600112', '23889902', '2026-12-08', '2026-12', '苏州恒泰精密制造有限公司', '91320505MA1WQ2H93K', 300000, 0.06, 'REGISTERED', { verifiedAt: '2026-12-08 09:40', registeredAt: '2026-12-08 14:10', voucherNo: '记-2026-12-0011', memo: '智能工厂数据中台实施' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600113', '23889903', '2026-12-10', '2026-12', '深圳前海数字金融科技有限公司', '91440300MA5FJ8L27C', 800000, 0.06, 'VERIFIED', { verifiedAt: '2026-12-10 11:30', memo: '风控平台二期建设' }),
    invoice('OUTPUT', 'VAT_NORMAL', '031002600114', '23889904', '2026-12-11', '2026-12', '杭州青禾医疗科技有限公司', '91330108MA2GXK6P5N', 200000, 0.13, 'VERIFIED', { verifiedAt: '2026-12-11 16:20', memo: '医疗数据平台运维服务' }),
    invoice('OUTPUT', 'E_INVOICE', '031002600115', '23889905', '2026-12-13', '2026-12', '北京中科智联信息技术有限公司', '91110108MA01C9T42R', 120000, 0.06, 'PENDING', { memo: '协同办公模块许可' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600116', '23889906', '2026-12-14', '2026-12', '广州海丝供应链管理有限公司', '91440101MA5D3Q7B9L', 500000, 0.09, 'REGISTERED', { verifiedAt: '2026-12-14 10:00', registeredAt: '2026-12-15 09:30', voucherNo: '记-2026-12-0018', memo: '供应链协同平台部署' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600117', '23889907', '2026-12-15', '2026-12', '上海云启智能科技有限公司', '91310115MA1K4Q7X2P', 260000, 0.13, 'ABNORMAL', { abnormalReason: '发票金额与合同约定不一致，需作废重开', memo: '智能工厂二期服务' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600118', '23889908', '2026-12-16', '2026-12', '华东制造集团有限公司', '91310000MA1FL2X67Y', 350000, 0.09, 'VERIFIED', { verifiedAt: '2026-12-16 15:40', memo: '产线数字化改造服务' }),
    invoice('OUTPUT', 'E_INVOICE', '031002600119', '23889909', '2026-12-17', '2026-12', '苏州恒泰精密制造有限公司', '91320505MA1WQ2H93K', 150000, 0.13, 'PENDING', { memo: '设备联网模块' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600090', '23889010', '2026-11-18', '2026-11', '深圳前海数字金融科技有限公司', '91440300MA5FJ8L27C', 280000, 0.13, 'REGISTERED', { verifiedAt: '2026-11-18 10:00', registeredAt: '2026-11-18 14:00', voucherNo: '记-2026-11-0015' }),
    invoice('OUTPUT', 'VAT_NORMAL', '031002600091', '23889011', '2026-11-25', '2026-11', '杭州青禾医疗科技有限公司', '91330108MA2GXK6P5N', 420000, 0.06, 'REGISTERED', { verifiedAt: '2026-11-25 09:30', registeredAt: '2026-11-26 10:10', voucherNo: '记-2026-11-0021' }),
    invoice('OUTPUT', 'VAT_SPECIAL', '031002600070', '23889001', '2026-10-20', '2026-10', '华东制造集团有限公司', '91310000MA1FL2X67Y', 360000, 0.13, 'REGISTERED', { verifiedAt: '2026-10-20 11:00', registeredAt: '2026-10-21 09:00', voucherNo: '记-2026-10-0018' }),

    invoice('INPUT', 'VAT_SPECIAL', '031002600211', '24880001', '2026-12-04', '2026-12', '宁波金属材料有限公司', '91330201MA2AF3K88L', 88000, 0.13, 'REGISTERED', { verifiedAt: '2026-12-04 09:20', registeredAt: '2026-12-04 10:00', voucherNo: '记-2026-12-0004', memo: '生产用原材料采购' }),
    invoice('INPUT', 'VAT_SPECIAL', '031002600212', '24880002', '2026-12-06', '2026-12', '宝钢联合金属材料有限公司', '91310000MA1GX8T21N', 200000, 0.13, 'VERIFIED', { verifiedAt: '2026-12-06 14:10', memo: '钢板采购' }),
    invoice('INPUT', 'VAT_SPECIAL', '031002600213', '24880003', '2026-12-07', '2026-12', '苏州精密机械有限公司', '91320505MA1NQ7R36D', 120000, 0.13, 'VERIFIED', { verifiedAt: '2026-12-07 10:30', memo: '机械零部件采购' }),
    invoice('INPUT', 'E_INVOICE', '031002600214', '24880004', '2026-12-09', '2026-12', '阿里云计算有限公司', '91330100799655058B', 60000, 0.06, 'REGISTERED', { verifiedAt: '2026-12-09 09:00', registeredAt: '2026-12-09 11:20', voucherNo: '记-2026-12-0012', memo: '云资源服务费' }),
    invoice('INPUT', 'VAT_SPECIAL', '031002600215', '24880005', '2026-12-10', '2026-12', '上海丰麟物业管理有限公司', '91310115MA1H8YQ62K', 150000, 0.09, 'VERIFIED', { verifiedAt: '2026-12-10 16:00', memo: '办公场地租金' }),
    invoice('INPUT', 'E_INVOICE', '031002600216', '24880006', '2026-12-12', '2026-12', '中国移动通信集团上海有限公司', '91310000100000000X', 24000, 0.09, 'PENDING', { memo: '专线通信费' }),
    invoice('INPUT', 'E_INVOICE', '031002600217', '24880007', '2026-12-13', '2026-12', '丰麟商旅服务平台', '91310101MA1K9WQ30H', 45000, 0.06, 'PENDING', { memo: '差旅订票服务费' }),
    invoice('INPUT', 'VAT_NORMAL', '031002600218', '24880008', '2026-12-15', '2026-12', '上海办公用品有限公司', '91310104MA1FL8X22C', 32000, 0.13, 'ABNORMAL', { abnormalReason: '开票方纳税人识别号异常，需换开', memo: '办公耗材采购' }),
    invoice('INPUT', 'VAT_SPECIAL', '031002600190', '24889001', '2026-11-15', '2026-11', '宝钢联合金属材料有限公司', '91310000MA1GX8T21N', 180000, 0.13, 'REGISTERED', { verifiedAt: '2026-11-15 10:20', registeredAt: '2026-11-16 09:10', voucherNo: '记-2026-11-0008' }),
    invoice('INPUT', 'E_INVOICE', '031002600191', '24889002', '2026-11-22', '2026-11', '阿里云计算有限公司', '91330100799655058B', 90000, 0.06, 'REGISTERED', { verifiedAt: '2026-11-22 11:00', registeredAt: '2026-11-23 09:40', voucherNo: '记-2026-11-0012' }),
    invoice('INPUT', 'VAT_SPECIAL', '031002600170', '24888001', '2026-10-18', '2026-10', '苏州精密机械有限公司', '91320505MA1NQ7R36D', 160000, 0.13, 'REGISTERED', { verifiedAt: '2026-10-18 10:00', registeredAt: '2026-10-19 09:20', voucherNo: '记-2026-10-0009' })
  ]

  return {
    asOfDate: AS_OF_DATE,
    currentPeriod: CURRENT_PERIOD,
    periods: ['2026-10', '2026-11', '2026-12'],
    rates: [
      { id: 'tr_vat13', code: 'VAT13', name: '增值税 13%', category: 'VAT', kind: 'STANDARD', rate: 0.13, effectiveFrom: '2019-04-01', status: 'ACTIVE', system: true, remark: '货物销售、加工修理修配劳务' },
      { id: 'tr_vat09', code: 'VAT09', name: '增值税 9%', category: 'VAT', kind: 'STANDARD', rate: 0.09, effectiveFrom: '2019-04-01', status: 'ACTIVE', system: true, remark: '交通运输、建筑、不动产租赁' },
      { id: 'tr_vat06', code: 'VAT06', name: '增值税 6%', category: 'VAT', kind: 'STANDARD', rate: 0.06, effectiveFrom: '2019-04-01', status: 'ACTIVE', system: true, remark: '现代服务、研发与信息技术服务' },
      { id: 'tr_vat03', code: 'VAT03', name: '增值税征收率 3%', category: 'VAT', kind: 'SIMPLIFIED', rate: 0.03, effectiveFrom: '2023-01-01', status: 'ACTIVE', system: false, remark: '小规模纳税人简易计税' },
      { id: 'tr_vat00', code: 'VAT00', name: '免税 / 零税率', category: 'VAT', kind: 'EXEMPT', rate: 0, effectiveFrom: '2016-05-01', status: 'ACTIVE', system: true, remark: '出口服务与技术转让' },
      { id: 'tr_cit25', code: 'CIT25', name: '企业所得税 25%', category: 'CIT', kind: 'STANDARD', rate: 0.25, effectiveFrom: '2008-01-01', status: 'ACTIVE', system: true, remark: '居民企业法定税率' },
      { id: 'tr_cit15', code: 'CIT15', name: '高新技术企业所得税 15%', category: 'CIT', kind: 'STANDARD', rate: 0.15, effectiveFrom: '2024-01-01', status: 'ACTIVE', system: false, remark: '需取得高新技术企业资格' },
      { id: 'tr_surtax7', code: 'SURTAX07', name: '城市维护建设税 7%', category: 'SURTAX', kind: 'LEVY', rate: 0.07, effectiveFrom: '2021-09-01', status: 'ACTIVE', system: true, remark: '市区适用税率' },
      { id: 'tr_surtax3', code: 'SURTAX03', name: '教育费附加 3%', category: 'SURTAX', kind: 'LEVY', rate: 0.03, effectiveFrom: '2021-09-01', status: 'ACTIVE', system: true, remark: '以增值税为计征依据' },
      { id: 'tr_surtax2', code: 'SURTAX02', name: '地方教育附加 2%', category: 'SURTAX', kind: 'LEVY', rate: 0.02, effectiveFrom: '2021-09-01', status: 'ACTIVE', system: true, remark: '以增值税为计征依据' },
      { id: 'tr_stamp03', code: 'STAMP003', name: '印花税 0.03%', category: 'STAMP', kind: 'LEVY', rate: 0.0003, effectiveFrom: '2022-07-01', status: 'ACTIVE', system: true, remark: '买卖合同' },
      { id: 'tr_stamp05', code: 'STAMP005', name: '印花税 0.05%', category: 'STAMP', kind: 'LEVY', rate: 0.0005, effectiveFrom: '2022-07-01', status: 'DISABLED', system: false, remark: '已停用，按新税目执行' }
    ],
    invoices,
    payments: [
      { id: 'tp_202612_vat', no: 'TAX-2026-12-VAT', taxType: 'VAT', period: '2026-12', dueDate: '2027-01-15', amount: 0, status: 'PENDING', paidAt: '', method: '', voucherNo: '', memo: '2026 年 12 月增值税' },
      { id: 'tp_202612_surtax', no: 'TAX-2026-12-SUR', taxType: 'SURTAX', period: '2026-12', dueDate: '2027-01-15', amount: 0, status: 'PENDING', paidAt: '', method: '', voucherNo: '', memo: '2026 年 12 月附加税费' },
      { id: 'tp_2026q4_cit', no: 'TAX-2026Q4-CIT', taxType: 'CIT', period: '2026-12', dueDate: '2027-01-15', amount: 426500, status: 'PENDING', paidAt: '', method: '', voucherNo: '', memo: '2026 年第四季度企业所得税预缴' },
      { id: 'tp_202612_stamp', no: 'TAX-2026-12-STAMP', taxType: 'STAMP', period: '2026-12', dueDate: '2026-12-10', amount: 12600, status: 'OVERDUE', paidAt: '', method: '', voucherNo: '', memo: '2026 年 12 月印花税' },
      { id: 'tp_202611_vat', no: 'TAX-2026-11-VAT', taxType: 'VAT', period: '2026-11', dueDate: '2026-12-15', amount: 172300, status: 'PAID', paidAt: '2026-12-12 10:00', method: 'TIPS', voucherNo: '记-2026-12-0020', memo: '2026 年 11 月增值税' },
      { id: 'tp_202611_surtax', no: 'TAX-2026-11-SUR', taxType: 'SURTAX', period: '2026-11', dueDate: '2026-12-15', amount: 20676, status: 'PAID', paidAt: '2026-12-12 10:05', method: 'TIPS', voucherNo: '记-2026-12-0021', memo: '2026 年 11 月附加税费' },
      { id: 'tp_2026q3_cit', no: 'TAX-2026Q3-CIT', taxType: 'CIT', period: '2026-10', dueDate: '2026-10-15', amount: 398000, status: 'PAID', paidAt: '2026-10-13 14:20', method: 'TIPS', voucherNo: '记-2026-10-0026', memo: '2026 年第三季度企业所得税预缴' }
    ],
    citHistory: [
      { quarter: '2026Q1', revenue: 9800000, cost: 7320000, profit: 2480000, taxRate: 0.25, taxPayable: 620000, prepaid: 620000, paidAt: '2026-04-12', status: 'PAID', voucherNo: '记-2026-04-0031' },
      { quarter: '2026Q2', revenue: 10800000, cost: 8060000, profit: 2740000, taxRate: 0.25, taxPayable: 685000, prepaid: 685000, paidAt: '2026-07-14', status: 'PAID', voucherNo: '记-2026-07-0022' },
      { quarter: '2026Q3', revenue: 11600000, cost: 8660000, profit: 2940000, taxRate: 0.25, taxPayable: 735000, prepaid: 398000, paidAt: '2026-10-13', status: 'PAID', voucherNo: '记-2026-10-0026' },
      { quarter: '2026Q4', revenue: 12600000, cost: 10150000, profit: 2450000, taxRate: 0.25, taxPayable: 612500, prepaid: 186000, paidAt: '', status: 'PENDING', voucherNo: '' }
    ],
    ledger: [
      { id: 'tl_01', date: '2026-12-03', period: '2026-12', taxType: 'VAT', summary: '确认销售收入并计提销项税额', debit: 0, credit: 52000, voucherNo: '记-2026-12-0003' },
      { id: 'tl_02', date: '2026-12-04', period: '2026-12', taxType: 'VAT', summary: '采购原材料认证进项税额', debit: 11440, credit: 0, voucherNo: '记-2026-12-0004' },
      { id: 'tl_03', date: '2026-12-08', period: '2026-12', taxType: 'VAT', summary: '实施服务收入计提销项税额', debit: 0, credit: 18000, voucherNo: '记-2026-12-0011' },
      { id: 'tl_04', date: '2026-12-09', period: '2026-12', taxType: 'VAT', summary: '云资源服务认证进项税额', debit: 3600, credit: 0, voucherNo: '记-2026-12-0012' },
      { id: 'tl_05', date: '2026-12-12', period: '2026-12', taxType: 'VAT', summary: '缴纳 2026 年 11 月增值税', debit: 172300, credit: 0, voucherNo: '记-2026-12-0020' },
      { id: 'tl_06', date: '2026-12-12', period: '2026-12', taxType: 'SURTAX', summary: '缴纳 2026 年 11 月附加税费', debit: 20676, credit: 0, voucherNo: '记-2026-12-0021' },
      { id: 'tl_07', date: '2026-12-15', period: '2026-12', taxType: 'SURTAX', summary: '计提城市维护建设税', debit: 0, credit: 13920.2, voucherNo: '记-2026-12-0022' },
      { id: 'tl_08', date: '2026-12-15', period: '2026-12', taxType: 'SURTAX', summary: '计提教育费附加与地方教育附加', debit: 0, credit: 5965.8, voucherNo: '记-2026-12-0023' },
      { id: 'tl_09', date: '2026-12-18', period: '2026-12', taxType: 'CIT', summary: '预缴 2026 年第四季度企业所得税', debit: 186000, credit: 0, voucherNo: '记-2026-12-0025' },
      { id: 'tl_10', date: '2026-12-18', period: '2026-12', taxType: 'CIT', summary: '计提第四季度企业所得税', debit: 0, credit: 426500, voucherNo: '记-2026-12-0026' }
    ]
  }
}

export function createTaxMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 90
  const state = clone(seed)
  const asOfDate = state.asOfDate || AS_OF_DATE

  function currentPeriod(query = {}) {
    return query.period || state.currentPeriod || CURRENT_PERIOD
  }

  function countableInvoices(period) {
    return state.invoices.filter(item =>
      item.period === period && ['VERIFIED', 'REGISTERED'].includes(item.status))
  }

  function vatPayload(period) {
    const countable = countableInvoices(period)
    const output = countable.filter(item => item.direction === 'OUTPUT')
    const input = countable.filter(item => item.direction === 'INPUT')
    const outputTax = round2(output.reduce((sum, item) => sum + item.taxAmount, 0))
    const inputTax = round2(input.reduce((sum, item) => sum + item.taxAmount, 0))
    const inputTransferOut = period === CURRENT_PERIOD ? 12000 : 0
    const previousCredit = period === CURRENT_PERIOD ? 24000 : 0
    const payable = round2(Math.max(0, outputTax - inputTax + inputTransferOut - previousCredit))
    const rates = [...new Set(countable.map(item => item.taxRate))].sort((a, b) => b - a)
    const byRate = rates.map(rate => {
      const rateOutput = output.filter(item => item.taxRate === rate)
      const rateInput = input.filter(item => item.taxRate === rate)
      const rateOutputTax = round2(rateOutput.reduce((sum, item) => sum + item.taxAmount, 0))
      const rateInputTax = round2(rateInput.reduce((sum, item) => sum + item.taxAmount, 0))
      return {
        rate,
        outputNet: round2(rateOutput.reduce((sum, item) => sum + item.amount, 0)),
        outputTax: rateOutputTax,
        inputNet: round2(rateInput.reduce((sum, item) => sum + item.amount, 0)),
        inputTax: rateInputTax,
        netTax: round2(rateOutputTax - rateInputTax)
      }
    })
    return {
      period,
      outputNet: round2(output.reduce((sum, item) => sum + item.amount, 0)),
      outputTax,
      inputNet: round2(input.reduce((sum, item) => sum + item.amount, 0)),
      inputTax,
      inputTransferOut,
      previousCredit,
      payable,
      outputCount: output.length,
      inputCount: input.length,
      pendingCount: state.invoices.filter(item => item.period === period && item.status === 'PENDING').length,
      abnormalCount: state.invoices.filter(item => item.period === period && item.status === 'ABNORMAL').length,
      byRate
    }
  }

  function surtaxPayload(period) {
    const vat = vatPayload(period)
    const base = vat.payable
    const items = [
      { key: 'CITY', name: '城市维护建设税', rate: 0.07, base, amount: round2(base * 0.07) },
      { key: 'EDU', name: '教育费附加', rate: 0.03, base, amount: round2(base * 0.03) },
      { key: 'LOCAL_EDU', name: '地方教育附加', rate: 0.02, base, amount: round2(base * 0.02) }
    ]
    return {
      period,
      vatPayable: base,
      items,
      total: round2(items.reduce((sum, item) => sum + item.amount, 0)),
      note: '附加税费以当期实际应纳增值税为计征依据，税率按纳税人所在地执行。'
    }
  }

  function citPayload(period) {
    const row = state.citHistory.find(item => item.quarter === '2026Q4')
      || state.citHistory[state.citHistory.length - 1]
    return {
      period,
      quarter: row.quarter,
      revenue: row.revenue,
      cost: row.cost,
      profit: row.profit,
      taxRate: row.taxRate,
      taxPayable: row.taxPayable,
      prepaid: row.prepaid,
      due: round2(row.taxPayable - row.prepaid),
      status: row.status,
      history: state.citHistory.map(item => ({ ...item, due: round2(item.taxPayable - item.prepaid) }))
    }
  }

  function invoiceStats(period) {
    const rows = state.invoices.filter(item => item.period === period)
    return {
      total: rows.length,
      outputCount: rows.filter(item => item.direction === 'OUTPUT').length,
      inputCount: rows.filter(item => item.direction === 'INPUT').length,
      pending: rows.filter(item => item.status === 'PENDING').length,
      abnormal: rows.filter(item => item.status === 'ABNORMAL').length,
      verified: rows.filter(item => item.status === 'VERIFIED').length,
      registered: rows.filter(item => item.status === 'REGISTERED').length,
      outputAmount: round2(rows.filter(item => item.direction === 'OUTPUT').reduce((sum, item) => sum + item.total, 0)),
      inputAmount: round2(rows.filter(item => item.direction === 'INPUT').reduce((sum, item) => sum + item.total, 0))
    }
  }

  function refreshPaymentAmounts() {
    const vat = vatPayload(CURRENT_PERIOD)
    const surtax = surtaxPayload(CURRENT_PERIOD)
    const cit = citPayload(CURRENT_PERIOD)
    const map = { VAT: vat.payable, SURTAX: surtax.total, CIT: cit.due }
    state.payments.forEach(payment => {
      if (payment.period === CURRENT_PERIOD && payment.status !== 'PAID' && map[payment.taxType] !== undefined) {
        payment.amount = map[payment.taxType]
      }
    })
  }

  function dashboardPayload() {
    refreshPaymentAmounts()
    const period = CURRENT_PERIOD
    const vat = vatPayload(period)
    const surtax = surtaxPayload(period)
    const cit = citPayload(period)
    const stats = invoiceStats(period)
    const pendingPayments = state.payments.filter(item => item.status !== 'PAID')
    const overduePayments = state.payments.filter(item => item.status === 'OVERDUE')
    const alerts = []
    if (pendingPayments.length) {
      alerts.push({
        id: 'alert_pending_payment',
        tone: 'warn',
        title: `待缴税款 ${pendingPayments.length} 笔`,
        detail: `合计 ${round2(pendingPayments.reduce((sum, item) => sum + item.amount, 0)).toFixed(2)} 元，申报期限 ${pendingPayments[0].dueDate}`,
        action: 'payments'
      })
    }
    overduePayments.forEach(item => {
      alerts.push({
        id: `alert_overdue_${item.id}`,
        tone: 'danger',
        title: `逾期税款：${item.memo}`,
        detail: `应缴 ${item.amount.toFixed(2)} 元，申报期限 ${item.dueDate}，请尽快补缴并关注滞纳金`,
        action: 'payments'
      })
    })
    if (stats.abnormal) {
      alerts.push({
        id: 'alert_abnormal',
        tone: 'danger',
        title: `异常发票 ${stats.abnormal} 张`,
        detail: '异常发票不可抵扣或入账，请在发票池中作废后重新登记',
        action: 'invoices'
      })
    }
    if (stats.pending) {
      alerts.push({
        id: 'alert_pending_invoice',
        tone: 'warn',
        title: `待查验发票 ${stats.pending} 张`,
        detail: '请完成发票查验登记后再入账，避免影响当期进项抵扣',
        action: 'invoices'
      })
    }
    return {
      asOfDate,
      period,
      currency: 'CNY',
      kpis: {
        outputTax: vat.outputTax,
        inputTax: vat.inputTax,
        vatPayable: vat.payable,
        surtaxTotal: surtax.total,
        citPrepaid: cit.prepaid,
        citDue: cit.due,
        pendingPaymentCount: pendingPayments.length,
        pendingPaymentAmount: round2(pendingPayments.reduce((sum, item) => sum + item.amount, 0)),
        invoiceCount: stats.total,
        pendingInvoice: stats.pending,
        abnormalInvoice: stats.abnormal,
        taxBurdenRate: vat.outputNet > 0 ? vat.payable / vat.outputNet : 0
      },
      invoiceStats: stats,
      vat,
      surtax,
      cit,
      alerts,
      filingCalendar: [
        { key: 'vat', title: '增值税及附加税费申报', period, dueDate: '2027-01-15', status: '待申报' },
        { key: 'cit', title: '企业所得税季度预缴', period: '2026Q4', dueDate: '2027-01-15', status: cit.due > 0 ? '待预缴' : '已完成' },
        { key: 'stamp', title: '印花税申报', period, dueDate: '2026-12-10', status: '已逾期' }
      ],
      recentLedger: state.ledger.slice(-5).reverse()
    }
  }

  async function handle(path, { method = 'GET', body, actor } = {}) {
    if (latency) {
      await new Promise(resolve => setTimeout(resolve, latency))
    }
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const currentActor = actor || DEFAULT_ACTOR

    if (pathname === `${PREFIX}/dashboard` && verb === 'GET') {
      return dashboardPayload()
    }

    if (pathname === `${PREFIX}/periods` && verb === 'GET') {
      return { items: state.periods.map(period => ({ id: period, name: period })) }
    }

    if (pathname === `${PREFIX}/rates` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.rates.map(item => ({ ...item }))
      if (keyword) {
        items = items.filter(item => `${item.code} ${item.name} ${item.remark}`.toLowerCase().includes(keyword))
      }
      if (query.category && query.category !== 'ALL') {
        items = items.filter(item => item.category === query.category)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      return { items, total: items.length, summary: { active: items.filter(item => item.status === 'ACTIVE').length } }
    }

    if (pathname === `${PREFIX}/rates` && verb === 'POST') {
      const code = String(body?.code || '').trim().toUpperCase()
      const name = String(body?.name || '').trim()
      if (!code || !name) {
        throw fail(400, 'FL400301', '税码编码与名称不能为空')
      }
      if (state.rates.some(item => item.code === code)) {
        throw fail(409, 'FL409301', `税码 ${code} 已存在`)
      }
      const rate = Number(body?.rate)
      if (!Number.isFinite(rate) || rate < 0 || rate > 1) {
        throw fail(400, 'FL400302', '税率必须为 0 到 1 之间的小数')
      }
      const created = {
        id: `tr_${Date.now().toString(36)}`,
        code,
        name,
        category: body?.category || 'VAT',
        kind: body?.kind || 'STANDARD',
        rate,
        effectiveFrom: body?.effectiveFrom || asOfDate,
        status: 'ACTIVE',
        system: false,
        remark: body?.remark || ''
      }
      state.rates.unshift(created)
      return { ...created }
    }

    const rateMatch = pathname.match(/^\/api\/fin\/tax\/rates\/([^/]+)$/)
    if (rateMatch && verb === 'PUT') {
      const rate = state.rates.find(item => item.id === rateMatch[1] || item.code === rateMatch[1])
      if (!rate) {
        throw fail(404, 'FL404301', '税码不存在')
      }
      if (rate.system) {
        throw fail(409, 'FL409302', '系统预置税码不可修改，如有调整请新增税码')
      }
      if (body?.name !== undefined) {
        rate.name = String(body.name).trim()
      }
      if (body?.rate !== undefined) {
        const value = Number(body.rate)
        if (!Number.isFinite(value) || value < 0 || value > 1) {
          throw fail(400, 'FL400302', '税率必须为 0 到 1 之间的小数')
        }
        rate.rate = value
      }
      ;['category', 'kind', 'effectiveFrom', 'status', 'remark'].forEach(key => {
        if (body?.[key] !== undefined) {
          rate[key] = body[key]
        }
      })
      return { ...rate }
    }

    if (pathname === `${PREFIX}/invoices` && verb === 'GET') {
      const keyword = (query.keyword || '').trim().toLowerCase()
      let items = state.invoices.map(item => ({ ...item }))
      if (query.direction && query.direction !== 'ALL') {
        items = items.filter(item => item.direction === query.direction)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      if (query.period) {
        items = items.filter(item => item.period === query.period)
      }
      if (keyword) {
        items = items.filter(item =>
          `${item.code} ${item.no} ${item.counterparty} ${item.memo}`.toLowerCase().includes(keyword))
      }
      items.sort((a, b) => (a.invoiceDate === b.invoiceDate
        ? b.no.localeCompare(a.no)
        : b.invoiceDate.localeCompare(a.invoiceDate)))
      return {
        items,
        total: items.length,
        summary: {
          count: items.length,
          amount: round2(items.reduce((sum, item) => sum + item.total, 0)),
          taxAmount: round2(items.reduce((sum, item) => sum + item.taxAmount, 0)),
          pending: items.filter(item => item.status === 'PENDING').length,
          abnormal: items.filter(item => item.status === 'ABNORMAL').length
        }
      }
    }

    if (pathname === `${PREFIX}/invoices/verify` && verb === 'POST') {
      const code = String(body?.code || '').trim()
      const no = String(body?.no || '').trim()
      if (!/^\d{12}$/.test(code)) {
        throw fail(400, 'FL400303', '发票代码必须为 12 位数字')
      }
      if (!/^\d{8,20}$/.test(no)) {
        throw fail(400, 'FL400304', '发票号码必须为 8-20 位数字')
      }
      if (!['OUTPUT', 'INPUT'].includes(body?.direction)) {
        throw fail(400, 'FL400305', '请选择销项或进项发票')
      }
      if (state.invoices.some(item => item.code === code && item.no === no)) {
        throw fail(409, 'FL409303', `发票 ${code}-${no} 已登记，请勿重复查验`)
      }
      const amount = round2(body?.amount)
      if (amount <= 0) {
        throw fail(400, 'FL400306', '发票金额必须大于零')
      }
      const taxRate = Number(body?.taxRate)
      if (!Number.isFinite(taxRate) || taxRate < 0 || taxRate > 1) {
        throw fail(400, 'FL400307', '请选择有效的税率')
      }
      const invoiceDate = body?.invoiceDate || asOfDate
      const created = invoice(
        body.direction,
        body?.type || 'VAT_SPECIAL',
        code,
        no,
        invoiceDate,
        invoiceDate.slice(0, 7),
        String(body?.counterparty || '').trim(),
        String(body?.taxNo || '').trim(),
        amount,
        taxRate,
        'VERIFIED',
        {
          id: `tinv_${Date.now().toString(36)}`,
          verifiedAt: `${asOfDate} 11:00`,
          memo: body?.memo || '',
          source: 'MANUAL'
        }
      )
      if (!created.counterparty) {
        throw fail(400, 'FL400308', '往来单位不能为空')
      }
      state.invoices.unshift(created)
      return { invoice: { ...created }, verifyResult: { code, no, result: '一致', checkedAt: `${asOfDate} 11:00` } }
    }

    const invoiceVerifyMatch = pathname.match(/^\/api\/fin\/tax\/invoices\/([^/]+)\/verify$/)
    if (invoiceVerifyMatch && verb === 'POST') {
      const target = state.invoices.find(item => item.id === invoiceVerifyMatch[1] || item.no === invoiceVerifyMatch[1])
      if (!target) {
        throw fail(404, 'FL404305', '发票不存在')
      }
      if (target.status === 'VERIFIED' || target.status === 'REGISTERED') {
        throw fail(409, 'FL409307', '该发票已完成查验，无需重复查验')
      }
      if (target.status === 'ABNORMAL') {
        throw fail(409, 'FL409308', '异常发票需作废后重新登记查验')
      }
      target.status = 'VERIFIED'
      target.verifiedAt = `${asOfDate} 11:20`
      return { ...target, verifyResult: { code: target.code, no: target.no, result: '一致', checkedAt: `${asOfDate} 11:20` } }
    }

    const registerMatch = pathname.match(/^\/api\/fin\/tax\/invoices\/([^/]+)\/register$/)
    if (registerMatch && verb === 'POST') {
      const target = state.invoices.find(item => item.id === registerMatch[1] || item.no === registerMatch[1])
      if (!target) {
        throw fail(404, 'FL404302', '发票不存在')
      }
      if (target.status === 'REGISTERED') {
        throw fail(409, 'FL409304', '该发票已登记入账')
      }
      if (target.status !== 'VERIFIED') {
        throw fail(409, 'FL409305', '请先完成发票查验后再登记入账')
      }
      target.status = 'REGISTERED'
      target.registeredAt = `${asOfDate} 14:30`
      target.voucherNo = target.voucherNo || `记-2026-12-${String(30 + state.invoices.filter(item => item.voucherNo).length).padStart(4, '0')}`
      return { ...target }
    }

    if (pathname === `${PREFIX}/vat-summary` && verb === 'GET') {
      return vatPayload(currentPeriod(query))
    }

    if (pathname === `${PREFIX}/surtax` && verb === 'GET') {
      return surtaxPayload(currentPeriod(query))
    }

    if (pathname === `${PREFIX}/cit` && verb === 'GET') {
      return citPayload(currentPeriod(query))
    }

    if (pathname === `${PREFIX}/payments` && verb === 'GET') {
      refreshPaymentAmounts()
      let items = state.payments.map(item => ({ ...item }))
      if (query.period) {
        items = items.filter(item => item.period === query.period)
      }
      if (query.status && query.status !== 'ALL') {
        items = items.filter(item => item.status === query.status)
      }
      return {
        items,
        total: items.length,
        summary: {
          pending: items.filter(item => item.status !== 'PAID').length,
          paid: items.filter(item => item.status === 'PAID').length,
          overdue: items.filter(item => item.status === 'OVERDUE').length,
          pendingAmount: round2(items.filter(item => item.status !== 'PAID').reduce((sum, item) => sum + item.amount, 0)),
          paidAmount: round2(items.filter(item => item.status === 'PAID').reduce((sum, item) => sum + item.amount, 0))
        }
      }
    }

    const payMatch = pathname.match(/^\/api\/fin\/tax\/payments\/([^/]+)\/pay$/)
    if (payMatch && verb === 'POST') {
      const payment = state.payments.find(item => item.id === payMatch[1] || item.no === payMatch[1])
      if (!payment) {
        throw fail(404, 'FL404303', '税款记录不存在')
      }
      if (payment.status === 'PAID') {
        throw fail(409, 'FL409306', '该笔税款已缴纳，请勿重复操作')
      }
      const method = body?.method || 'TIPS'
      payment.status = 'PAID'
      payment.method = method
      payment.paidAt = body?.paidAt || `${asOfDate} 16:00`
      payment.voucherNo = payment.voucherNo || `记-2026-12-${String(40 + state.payments.filter(item => item.status === 'PAID').length).padStart(4, '0')}`
      state.ledger.push({
        id: `tl_${Date.now().toString(36)}`,
        date: payment.paidAt.slice(0, 10),
        period: payment.period,
        taxType: payment.taxType,
        summary: `缴纳${payment.memo || '税款'}`,
        debit: payment.amount,
        credit: 0,
        voucherNo: payment.voucherNo
      })
      return { ...payment, paidBy: currentActor }
    }

    if (pathname === `${PREFIX}/ledger` && verb === 'GET') {
      let items = state.ledger.map(item => ({ ...item }))
      if (query.period) {
        items = items.filter(item => item.period === query.period)
      }
      if (query.taxType && query.taxType !== 'ALL') {
        items = items.filter(item => item.taxType === query.taxType)
      }
      items.sort((a, b) => (a.date === b.date ? a.id.localeCompare(b.id) : a.date.localeCompare(b.date)))
      let balance = 0
      const rows = items.map(item => {
        balance = round2(balance + item.credit - item.debit)
        return { ...item, balance }
      })
      return {
        items: rows.reverse(),
        total: rows.length,
        summary: {
          debit: round2(items.reduce((sum, item) => sum + item.debit, 0)),
          credit: round2(items.reduce((sum, item) => sum + item.credit, 0)),
          balance
        }
      }
    }

    throw fail(404, 'FL404304', `未实现的税务接口：${verb} ${pathname}`)
  }

  return {
    handles(path) {
      return String(path || '').startsWith(PREFIX)
    },
    handle,
    state,
    permissions: TAX_PERMISSIONS
  }
}

export { TAX_PERMISSIONS }
