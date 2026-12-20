import { beforeEach, describe, expect, it } from 'vitest'
import { createMockTransport } from '../transport'

let transport

beforeEach(() => {
  transport = createMockTransport(undefined, { delay: 0 })
})

describe('财务会计 mock 接口', () => {
  it('科目树按父子层级汇总余额并支持类型筛选', async () => {
    const data = await transport.handle('/api/fin/accounts/tree?period=2026-12')
    const bank = data.roots.find(node => node.code === '1002')
    expect(bank.children.map(item => item.name)).toContain('基本存款账户')
    expect(bank.closing).toBe(2576310)
    expect(data.totals.debitClosing).toBe(data.totals.creditClosing)

    const assets = await transport.handle('/api/fin/accounts/tree?category=ASSET')
    expect(assets.roots.length).toBeGreaterThan(0)
    expect(assets.roots.every(node => node.category === 'ASSET')).toBe(true)

    const auxiliary = await transport.handle('/api/fin/accounts?auxiliary=LEGAL_ENTITY')
    expect(auxiliary.items.every(node => node.auxiliary.includes('LEGAL_ENTITY'))).toBe(true)
  })

  it('新增与编辑科目写入 mock 状态', async () => {
    const created = await transport.handle('/api/fin/accounts', {
      method: 'POST',
      body: { code: '660201', name: '业务招待费', category: 'PROFIT_LOSS', direction: 'DEBIT', auxiliary: ['DEPARTMENT'] }
    })
    expect(created.code).toBe('660201')

    const list = await transport.handle('/api/fin/accounts?keyword=业务招待费')
    expect(list.total).toBe(1)

    await transport.handle(`/api/fin/accounts/${created.id}`, {
      method: 'PUT',
      body: { name: '业务招待费（市场）', status: 'ACTIVE' }
    })
    const updated = await transport.handle('/api/fin/accounts?keyword=业务招待费')
    expect(updated.items[0].name).toBe('业务招待费（市场）')

    await expect(
      transport.handle('/api/fin/accounts', { method: 'POST', body: { code: '660201', name: '重复' } })
    ).rejects.toThrow('科目编码已存在')
  })

  it('凭证列表支持期间、状态、关键词与分页', async () => {
    const page = await transport.handle('/api/fin/vouchers?period=2026-12&page=1&size=5')
    expect(page.items).toHaveLength(5)
    expect(page.total).toBeGreaterThan(5)

    const pending = await transport.handle('/api/fin/vouchers?status=SUBMITTED')
    expect(pending.items.every(item => item.status === 'SUBMITTED')).toBe(true)

    const keyword = await transport.handle('/api/fin/vouchers?keyword=折旧')
    expect(keyword.items[0].summary).toContain('折旧')
  })

  it('凭证按三权分离流转：提交→审核→记账', async () => {
    const draft = await transport.handle('/api/fin/vouchers/vch_202612_0004')
    expect(draft.status).toBe('DRAFT')

    const submitted = await transport.handle('/api/fin/vouchers/vch_202612_0004/submit', {
      method: 'POST',
      actor: '林清'
    })
    expect(submitted.status).toBe('SUBMITTED')

    await expect(
      transport.handle('/api/fin/vouchers/vch_202612_0004/review', { method: 'POST', actor: '林清' })
    ).rejects.toThrow('制单人不可审核本人凭证')

    const reviewed = await transport.handle('/api/fin/vouchers/vch_202612_0004/review', {
      method: 'POST',
      actor: '朱峰'
    })
    expect(reviewed.status).toBe('REVIEWED')

    await expect(
      transport.handle('/api/fin/vouchers/vch_202612_0004/post', { method: 'POST', actor: '朱峰' })
    ).rejects.toThrow('审核人不可记账')

    const posted = await transport.handle('/api/fin/vouchers/vch_202612_0004/post', {
      method: 'POST',
      actor: '孙浩'
    })
    expect(posted.status).toBe('POSTED')
    expect(posted.postedBy).toBe('孙浩')
  })

  it('新增凭证校验借贷平衡并生成凭证号', async () => {
    const payload = {
      period: '2026-12',
      date: '2026-12-20',
      summary: '支付咨询服务费',
      lines: [
        { accountCode: '6602', debit: 12000, credit: 0 },
        { accountCode: '100201', debit: 0, credit: 12000 }
      ]
    }
    const created = await transport.handle('/api/fin/vouchers', {
      method: 'POST',
      body: payload,
      actor: '林清'
    })
    expect(created.no).toContain('2026-12')
    expect(created.debitTotal).toBe(12000)
    expect(created.status).toBe('DRAFT')

    await expect(
      transport.handle('/api/fin/vouchers', {
        method: 'POST',
        body: { ...payload, lines: [{ accountCode: '6602', debit: 100 }, { accountCode: '100201', credit: 90 }] }
      })
    ).rejects.toThrow('借贷不平衡')
  })

  it('红冲生成反向凭证并将原凭证置为已红冲', async () => {
    const result = await transport.handle('/api/fin/vouchers/vch_202612_0006/reverse', {
      method: 'POST',
      actor: '林清'
    })
    expect(result.voucher.status).toBe('REVERSED')
    expect(result.reversal.status).toBe('DRAFT')
    expect(result.reversal.lines[0].credit).toBe(212000)
    expect(result.reversal.lines[1].debit).toBe(212000)
  })

  it('关账需试算平衡且无未审核凭证，支持反关账', async () => {
    const periods = await transport.handle('/api/fin/periods')
    const december = periods.items.find(item => item.id === '2026-12')
    expect(december.pendingCount).toBeGreaterThan(0)
    expect(december.balanced).toBe(true)

    await expect(
      transport.handle('/api/fin/periods/2026-12/close', { method: 'POST', body: { action: 'CLOSE' }, actor: '林清' })
    ).rejects.toThrow('未审核凭证')

    const reopened = await transport.handle('/api/fin/periods/2026-11/close', {
      method: 'POST',
      body: { action: 'REOPEN' },
      actor: '林清'
    })
    expect(reopened.status).toBe('OPEN')

    const closed = await transport.handle('/api/fin/periods/2026-11/close', {
      method: 'POST',
      body: { action: 'CLOSE' },
      actor: '林清'
    })
    expect(closed.status).toBe('CLOSED')
    expect(closed.closedBy).toBe('林清')
  })

  it('三大报表与科目余额表/明细账数据自洽', async () => {
    const sheet = await transport.handle('/api/fin/reports/balance-sheet?period=2026-12')
    expect(sheet.balanced).toBe(true)
    expect(sheet.totals.assets.closing).toBe(8810310)
    expect(sheet.totals.liabilitiesAndEquity.closing).toBe(8810310)

    const profit = await transport.handle('/api/fin/reports/profit-loss?period=2026-12')
    expect(profit.totals.current).toBe(-84890)
    expect(profit.totals.year).toBe(372000)

    const cash = await transport.handle('/api/fin/reports/cash-flow?period=2026-12')
    expect(cash.totals.closing).toBe(2791310)

    const ledger = await transport.handle('/api/fin/reports/ledger?period=2026-12')
    expect(ledger.balanced).toBe(true)
    expect(ledger.rows.length).toBeGreaterThan(20)

    const journal = await transport.handle('/api/fin/reports/ledger?period=2026-12&accountId=acc_100201')
    expect(journal.account.code).toBe('100201')
    expect(journal.rows.length).toBeGreaterThan(0)
    expect(journal.rows.every(row => row.voucherNo)).toBe(true)
  })

  it('元数据返回可录入的明细科目与期间', async () => {
    const meta = await transport.handle('/api/fin/meta/options?period=2026-12')
    expect(meta.periods.length).toBe(4)
    expect(meta.accounts.some(item => item.code === '100201')).toBe(true)
    expect(meta.accounts.some(item => item.code === '1002')).toBe(false)
    expect(meta.categories.length).toBe(5)
  })
})
