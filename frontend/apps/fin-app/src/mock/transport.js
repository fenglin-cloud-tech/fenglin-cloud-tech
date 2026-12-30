// 本地 mock 传输层：与 /api/fin/** 的请求/响应结构同形
// 通过 VITE_FIN_MOCK、?finMock=、localStorage fl.fin.mock 或界面开关显式切换
import {
  buildBalanceSheet,
  buildCashFlow,
  buildJournal,
  buildLedger,
  buildLedgerFromAccounts,
  buildPeriodAccounts,
  buildProfitLoss,
  buildTreeFromAccounts,
  createSeed
} from './data'
import {
  ACCOUNT_CATEGORIES,
  AUXILIARY_TYPES,
  BALANCE_DIRECTIONS,
  VOUCHER_STATUSES
} from '../constants'

const delay = ms => new Promise(resolve => setTimeout(resolve, ms))

function fail(status, code, message) {
  const error = new Error(message)
  error.status = status
  error.code = code
  return error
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

function clone(value) {
  return JSON.parse(JSON.stringify(value))
}

const round2 = value => Math.round((Number(value) || 0) * 100) / 100

function nowIso() {
  return new Date().toISOString()
}

function matchKeyword(account, keyword) {
  if (!keyword) {
    return true
  }
  const text = keyword.trim().toLowerCase()
  return `${account.code} ${account.name} ${account.remark || ''}`.toLowerCase().includes(text)
}

export function createMockTransport(seed = createSeed(), options = {}) {
  const latency = options.delay ?? 120
  const state = clone(seed)
  // 科目维护：新增科目与字段覆盖独立存放，便于按期间重算余额
  const overrides = new Map()
  const customAccounts = []

  function accountIdOf(code) {
    return `acc_${code}`
  }

  function accountsFor(period = '2026-12') {
    const base = buildPeriodAccounts(period).map(item => {
      const override = overrides.get(item.code)
      return {
        ...item,
        status: 'ACTIVE',
        ...(override || {})
      }
    })
    const extras = customAccounts.map(item => ({ ...item, opening: 0, debit: 0, credit: 0 }))
    return [...base, ...extras].map(item => ({
      ...item,
      id: accountIdOf(item.code)
    }))
  }

  function findAccount(period, identifier) {
    return accountsFor(period).find(item => item.id === identifier || item.code === identifier)
  }

  function periodMeta(period) {
    const meta = state.periods.find(item => item.id === period)
    if (!meta) {
      throw fail(404, 'FL404001', `会计期间 ${period} 不存在`)
    }
    return meta
  }

  function assertPeriodOpen(period) {
    const meta = periodMeta(period)
    if (meta.status === 'CLOSED') {
      throw fail(409, 'FL409001', `会计期间 ${meta.name} 已关账，禁止改动凭证`)
    }
    return meta
  }

  function voucherById(id) {
    const voucher = state.vouchers.find(item => item.id === id)
    if (!voucher) {
      throw fail(404, 'FL404002', '凭证不存在')
    }
    return voucher
  }

  function voucherTotals(voucher) {
    const debitTotal = round2(voucher.lines.reduce((sum, line) => sum + (line.debit || 0), 0))
    const creditTotal = round2(voucher.lines.reduce((sum, line) => sum + (line.credit || 0), 0))
    return { debitTotal, creditTotal }
  }

  function periodsPayload() {
    return {
      items: state.periods.map(item => {
        const ledger = buildLedger(item.id)
        const vouchers = state.vouchers.filter(voucher => voucher.period === item.id)
        return {
          ...item,
          voucherCount: vouchers.length,
          pendingCount: vouchers.filter(voucher => voucher.status === 'SUBMITTED').length,
          draftCount: vouchers.filter(voucher => voucher.status === 'DRAFT').length,
          debitTotal: ledger.totals.periodDebit,
          creditTotal: ledger.totals.periodCredit,
          balanced: ledger.balanced
        }
      })
    }
  }

  function listVouchers(query) {
    const page = Math.max(1, Number(query.page) || 1)
    const size = Math.max(1, Number(query.size) || 10)
    const keyword = (query.keyword || '').trim().toLowerCase()
    let items = [...state.vouchers]
    if (query.period) {
      items = items.filter(item => item.period === query.period)
    }
    if (query.status && query.status !== 'ALL') {
      items = items.filter(item => item.status === query.status)
    }
    if (keyword) {
      items = items.filter(item => {
        const text = `${item.no} ${item.summary} ${item.createdBy} ${item.lines.map(line => `${line.accountCode} ${line.accountName}`).join(' ')}`
        return text.toLowerCase().includes(keyword)
      })
    }
    items.sort((a, b) => (a.date === b.date ? b.no.localeCompare(a.no) : b.date.localeCompare(a.date)))
    const total = items.length
    const start = (page - 1) * size
    return { items: items.slice(start, start + size), total, page, size }
  }

  function buildLines(rawLines, period) {
    if (!Array.isArray(rawLines) || rawLines.length < 2) {
      throw fail(400, 'FL400001', '凭证至少需要两条分录')
    }
    return rawLines.map((line, index) => {
      const account = findAccount(period, line.accountId || line.accountCode)
      if (!account) {
        throw fail(400, 'FL400002', `第 ${index + 1} 行科目不存在`)
      }
      if (account.status === 'DISABLED') {
        throw fail(409, 'FL409002', `科目 ${account.code} 已停用，不可使用`)
      }
      const debit = round2(line.debit)
      const credit = round2(line.credit)
      if (debit < 0 || credit < 0) {
        throw fail(400, 'FL400003', `第 ${index + 1} 行金额不能为负数`)
      }
      if (debit > 0 && credit > 0) {
        throw fail(400, 'FL400004', `第 ${index + 1} 行不能同时填写借方与贷方金额`)
      }
      if (debit === 0 && credit === 0) {
        throw fail(400, 'FL400005', `第 ${index + 1} 行借贷金额不能同时为零`)
      }
      return {
        id: line.id || `line_${Date.now().toString(36)}_${index}`,
        summary: (line.summary || '').trim(),
        accountId: account.id,
        accountCode: account.code,
        accountName: account.name,
        direction: account.direction,
        debit,
        credit,
        auxiliary: line.auxiliary || {}
      }
    })
  }

  function saveVoucherBody(voucher, body) {
    const period = body.period || voucher.period
    assertPeriodOpen(period)
    const lines = buildLines(body.lines, period)
    const debitTotal = round2(lines.reduce((sum, line) => sum + line.debit, 0))
    const creditTotal = round2(lines.reduce((sum, line) => sum + line.credit, 0))
    if (debitTotal !== creditTotal) {
      throw fail(400, 'FL400006', `借贷不平衡：借方 ${debitTotal.toFixed(2)}，贷方 ${creditTotal.toFixed(2)}`)
    }
    if (debitTotal <= 0) {
      throw fail(400, 'FL400007', '凭证金额必须大于零')
    }
    voucher.period = period
    voucher.date = body.date || voucher.date
    voucher.summary = (body.summary || '').trim() || '手工凭证'
    voucher.lines = lines
    voucher.attachments = Array.isArray(body.attachments) ? body.attachments : (voucher.attachments || [])
    voucher.debitTotal = debitTotal
    voucher.creditTotal = creditTotal
    voucher.balanced = debitTotal === creditTotal
    voucher.updatedAt = nowIso()
    return voucher
  }

  function createVoucher(body, actor) {
    const period = body.period
    assertPeriodOpen(period)
    const seq = state.nextSerial
    state.nextSerial += 1
    const id = `vch_${period.replace('-', '')}_${String(seq).padStart(4, '0')}`
    const voucher = {
      id,
      no: `${body.type || '记'}-${period}-${String(seq).padStart(4, '0')}`,
      period,
      date: body.date || `${period}-01`,
      status: 'DRAFT',
      summary: body.summary || '手工凭证',
      createdBy: actor || body.createdBy || '当前用户',
      createdAt: nowIso(),
      reviewedBy: '',
      reviewedAt: '',
      postedBy: '',
      postedAt: '',
      attachments: Array.isArray(body.attachments) ? body.attachments : [],
      lines: []
    }
    saveVoucherBody(voucher, { ...body, period })
    state.vouchers.unshift(voucher)
    return voucher
  }

  function transition(id, action, actor) {
    const voucher = voucherById(id)
    const name = actor || '当前用户'
    if (action === 'submit') {
      if (voucher.status !== 'DRAFT') {
        throw fail(409, 'FL409010', '仅草稿凭证可提交审核')
      }
      assertPeriodOpen(voucher.period)
      const { debitTotal, creditTotal } = voucherTotals(voucher)
      if (debitTotal !== creditTotal) {
        throw fail(400, 'FL400006', '借贷不平衡，无法提交审核')
      }
      voucher.status = 'SUBMITTED'
      voucher.submittedAt = nowIso()
      return voucher
    }
    if (action === 'review') {
      if (voucher.status !== 'SUBMITTED') {
        throw fail(409, 'FL409011', '仅待审核凭证可审核')
      }
      if (name && voucher.createdBy === name) {
        throw fail(403, 'FL403001', '三权分离：制单人不可审核本人凭证')
      }
      voucher.status = 'REVIEWED'
      voucher.reviewedBy = name
      voucher.reviewedAt = nowIso()
      return voucher
    }
    if (action === 'post') {
      if (voucher.status !== 'REVIEWED') {
        throw fail(409, 'FL409012', '仅已审核凭证可记账')
      }
      if (name && voucher.createdBy === name) {
        throw fail(403, 'FL403002', '三权分离：制单人不可记账')
      }
      if (name && voucher.reviewedBy === name) {
        throw fail(403, 'FL403003', '三权分离：审核人不可记账')
      }
      assertPeriodOpen(voucher.period)
      voucher.status = 'POSTED'
      voucher.postedBy = name
      voucher.postedAt = nowIso()
      return voucher
    }
    if (action === 'reverse') {
      if (voucher.status !== 'POSTED') {
        throw fail(409, 'FL409013', '仅已记账凭证可红冲')
      }
      if (name && voucher.createdBy === name) {
        throw fail(403, 'FL403004', '三权分离：制单人不可发起红冲')
      }
      const period = periodMeta(voucher.period)
      if (period.status === 'CLOSED') {
        throw fail(409, 'FL409014', '所属期间已关账，不可发起红冲')
      }
      const seq = state.nextSerial
      state.nextSerial += 1
      const reversal = {
        id: `vch_${voucher.period.replace('-', '')}_${String(seq).padStart(4, '0')}`,
        no: `记-${voucher.period}-${String(seq).padStart(4, '0')}`,
        period: voucher.period,
        date: new Date().toISOString().slice(0, 10),
        status: 'DRAFT',
        summary: `红冲：${voucher.summary}`,
        createdBy: name,
        createdAt: nowIso(),
        reviewedBy: '',
        reviewedAt: '',
        postedBy: '',
        postedAt: '',
        reversalOf: voucher.id,
        attachments: [],
        lines: voucher.lines.map((line, index) => ({
          ...line,
          id: `line_${Date.now().toString(36)}_${index}`,
          debit: line.credit,
          credit: line.debit
        }))
      }
      state.vouchers.unshift(reversal)
      voucher.status = 'REVERSED'
      voucher.reversedBy = name
      voucher.reversedAt = nowIso()
      voucher.reversalOf = reversal.id
      return { voucher, reversal }
    }
    throw fail(400, 'FL400008', `未知的凭证操作：${action}`)
  }

  async function handle(path, { method = 'GET', body, actor } = {}) {
    if (latency) {
      await delay(latency)
    }
    const { pathname, query } = splitPath(path)
    const verb = method.toUpperCase()
    const period = query.period || '2026-12'

    if (pathname === '/api/fin/meta/options' && verb === 'GET') {
      const accounts = accountsFor(period)
      return {
        categories: ACCOUNT_CATEGORIES,
        directions: BALANCE_DIRECTIONS,
        auxiliaryTypes: AUXILIARY_TYPES,
        voucherStatuses: VOUCHER_STATUSES,
        periods: periodsPayload().items,
        accounts: accounts
          .filter(item => !accounts.some(child => child.parentCode === item.code) && item.status !== 'DISABLED')
          .map(item => ({
            id: item.id,
            code: item.code,
            name: item.name,
            direction: item.direction,
            category: item.category,
            auxiliary: item.auxiliary || []
          }))
      }
    }

    if (pathname === '/api/fin/accounts/tree' && verb === 'GET') {
      let accounts = accountsFor(period)
      if (query.keyword) {
        accounts = accounts.filter(item => matchKeyword(item, query.keyword) || item.parentCode === query.keyword)
      }
      if (query.category && query.category !== 'ALL') {
        accounts = accounts.filter(item => item.category === query.category)
      }
      if (query.direction && query.direction !== 'ALL') {
        accounts = accounts.filter(item => item.direction === query.direction)
      }
      if (query.auxiliary && query.auxiliary !== 'ALL') {
        accounts = accounts.filter(item => (item.auxiliary || []).includes(query.auxiliary))
      }
      const keep = new Set(accounts.map(item => item.code))
      accounts.forEach(item => {
        if (item.parentCode) {
          keep.add(item.parentCode)
        }
      })
      accounts = accountsFor(period).filter(item => keep.has(item.code))
      return buildTreeFromAccounts(accounts, period)
    }

    if (pathname === '/api/fin/accounts' && verb === 'GET') {
      const tree = buildTreeFromAccounts(accountsFor(period), period)
      let items = tree.items
      if (query.keyword) {
        items = items.filter(item => matchKeyword(item, query.keyword))
      }
      if (query.category && query.category !== 'ALL') {
        items = items.filter(item => item.category === query.category)
      }
      if (query.direction && query.direction !== 'ALL') {
        items = items.filter(item => item.direction === query.direction)
      }
      if (query.auxiliary && query.auxiliary !== 'ALL') {
        items = items.filter(item => (item.auxiliary || []).includes(query.auxiliary))
      }
      return { items, total: items.length }
    }

    if (pathname === '/api/fin/accounts' && verb === 'POST') {
      const code = String(body?.code || '').trim()
      const name = String(body?.name || '').trim()
      if (!/^\d{4,8}$/.test(code)) {
        throw fail(400, 'FL400020', '科目编码需为 4-8 位数字')
      }
      if (!name) {
        throw fail(400, 'FL400021', '科目名称不能为空')
      }
      if (accountsFor(period).some(item => item.code === code)) {
        throw fail(409, 'FL409020', '科目编码已存在')
      }
      const parentCode = body.parentId ? String(body.parentId).replace('acc_', '') : ''
      if (parentCode && !accountsFor(period).some(item => item.code === parentCode)) {
        throw fail(400, 'FL400022', '上级科目不存在')
      }
      customAccounts.push({
        code,
        name,
        category: body.category || 'ASSET',
        direction: body.direction || 'DEBIT',
        auxiliary: Array.isArray(body.auxiliary) ? body.auxiliary : [],
        parentCode,
        remark: body.remark || '',
        status: 'ACTIVE'
      })
      return { id: accountIdOf(code), code, name }
    }

    const accountMatch = pathname.match(/^\/api\/fin\/accounts\/([^/]+)$/)
    if (accountMatch && verb === 'PUT') {
      const target = accountsFor(period).find(item => item.id === accountMatch[1] || item.code === accountMatch[1])
      if (!target) {
        throw fail(404, 'FL404003', '科目不存在')
      }
      const custom = customAccounts.find(item => item.code === target.code)
      if (custom) {
        if (body?.name) {
          custom.name = String(body.name).trim()
        }
        if (body?.status) {
          custom.status = body.status
        }
        if (Array.isArray(body?.auxiliary)) {
          custom.auxiliary = body.auxiliary
        }
        if (body?.remark !== undefined) {
          custom.remark = body.remark
        }
        return { ...custom, id: accountIdOf(custom.code) }
      }
      const override = overrides.get(target.code) || {}
      if (body?.name) {
        override.name = String(body.name).trim()
      }
      if (body?.status) {
        override.status = body.status
      }
      if (Array.isArray(body?.auxiliary)) {
        override.auxiliary = body.auxiliary
      }
      if (body?.remark !== undefined) {
        override.remark = body.remark
      }
      overrides.set(target.code, override)
      return { ...target, ...override }
    }

    if (pathname === '/api/fin/periods' && verb === 'GET') {
      return periodsPayload()
    }

    const periodAction = pathname.match(/^\/api\/fin\/periods\/([^/]+)\/(close|reopen)$/)
    if (periodAction && verb === 'POST') {
      const meta = periodMeta(periodAction[1])
      const action = periodAction[2] === 'reopen'
        ? 'REOPEN'
        : (body?.action || 'CLOSE').toUpperCase()
      if (action === 'REOPEN') {
        if (meta.status !== 'CLOSED') {
          throw fail(409, 'FL409030', '仅已关账期间可反关账')
        }
        meta.status = 'OPEN'
        meta.closedBy = ''
        meta.closedAt = ''
        return { ...meta }
      }
      if (meta.status === 'CLOSED') {
        throw fail(409, 'FL409031', '本期已关账')
      }
      const ledger = buildLedger(meta.id)
      if (!ledger.balanced) {
        throw fail(409, 'FL409032', '试算不平衡，无法关账')
      }
      const vouchers = state.vouchers.filter(item => item.period === meta.id)
      const pending = vouchers.filter(item => item.status === 'SUBMITTED' || item.status === 'DRAFT')
      if (pending.length) {
        throw fail(409, 'FL409033', `存在 ${pending.length} 张未审核凭证，无法关账`)
      }
      meta.status = 'CLOSED'
      meta.closedBy = actor || body?.closedBy || '当前用户'
      meta.closedAt = nowIso()
      return { ...meta }
    }

    if (pathname === '/api/fin/vouchers' && verb === 'GET') {
      return listVouchers(query)
    }

    if (pathname === '/api/fin/vouchers' && verb === 'POST') {
      return createVoucher(body || {}, actor)
    }

    const voucherMatch = pathname.match(/^\/api\/fin\/vouchers\/([^/]+)$/)
    if (voucherMatch && verb === 'GET') {
      return voucherById(voucherMatch[1])
    }
    if (voucherMatch && verb === 'PUT') {
      const voucher = voucherById(voucherMatch[1])
      if (voucher.status !== 'DRAFT') {
        throw fail(409, 'FL409015', '仅草稿凭证可修改')
      }
      return saveVoucherBody(voucher, body || {})
    }

    const actionMatch = pathname.match(/^\/api\/fin\/vouchers\/([^/]+)\/(submit|review|post|reverse)$/)
    if (actionMatch && verb === 'POST') {
      return transition(actionMatch[1], actionMatch[2], actor)
    }

    if (pathname === '/api/fin/reports/balance-sheet' && verb === 'GET') {
      return buildBalanceSheet(period)
    }
    if (pathname === '/api/fin/reports/profit-loss' && verb === 'GET') {
      return buildProfitLoss(period)
    }
    if (pathname === '/api/fin/reports/cash-flow' && verb === 'GET') {
      return buildCashFlow(period)
    }
    if (pathname === '/api/fin/reports/ledger' && verb === 'GET') {
      if (query.accountId || query.accountCode) {
        const account = findAccount(period, query.accountId || query.accountCode)
        if (!account) {
          throw fail(404, 'FL404003', '科目不存在')
        }
        return buildJournal(period, account.code, state.vouchers, account)
      }
      return buildLedgerFromAccounts(accountsFor(period), period)
    }

    throw fail(404, 'FL404000', `未实现的财务会计接口：${verb} ${pathname}`)
  }

  return { handle, state }
}
