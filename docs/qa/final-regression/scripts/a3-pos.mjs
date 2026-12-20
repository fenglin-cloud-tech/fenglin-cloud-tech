// A 链路（用户端）零售 POS：促销新建与发布、组合支付、退货
import { launch, newPage, loginWork, recorder, saveResults, bodyText, waitIdle, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
const rec = recorder('a3')
const ts = Date.now()
const promoName = `回归满减${String(ts).slice(-6)}`
const state = {}

await rec.run({
  id: 'A-14', title: 'POS：新建促销并发布',
  steps: ['进入 /apps/pos?tab=promo', '点击新建促销', '填写活动名称/满减门槛/立减/生效时间', '保存草稿', '点击发布'],
  expected: '促销保存为草稿，发布后状态为已发布/已生效'
}, async ({ shot }) => {
  await loginWork(page, 'platformadmin')
  await page.goto(`${BASE}/apps/pos?tab=promo&posMock=0`, { waitUntil: 'networkidle' })
  await page.waitForSelector('button:has-text("新建促销")', { timeout: 20000 })
  await page.click('button:has-text("新建促销")')
  await page.waitForSelector('text=新建促销活动', { timeout: 10000 })
  const dialog = page.locator('.pos-modal, [role="dialog"]').filter({ hasText: '新建促销活动' }).first()
  const scope = dialog.count ? dialog : page
  await scope.locator('label.pos-field', { hasText: '活动名称' }).locator('input').fill(promoName)
  await scope.locator('label.pos-field', { hasText: '整单门槛金额' }).locator('input').fill('100')
  await scope.locator('label.pos-field', { hasText: '整单立减金额' }).locator('input').fill('10')
  const start = scope.locator('label.pos-field', { hasText: '开始时间' }).locator('input')
  const end = scope.locator('label.pos-field', { hasText: '结束时间' }).locator('input')
  const fmt = d => d.toISOString().slice(0, 16)
  if (await start.count()) await start.fill(fmt(new Date(ts - 3600_000)))
  if (await end.count()) await end.fill(fmt(new Date(ts + 7 * 86400_000)))
  await page.click('button:has-text("保存草稿")')
  await page.waitForTimeout(2500)
  let text = await bodyText(page)
  if (!text.includes(promoName)) { await shot(page, 'promo-save-fail'); return { result: 'FAIL', actual: `促销保存后列表未出现：${text.slice(-200)}` } }
  const row = page.locator('tr', { hasText: promoName }).first()
  const pub = row.locator('button:has-text("发布")')
  if (!(await pub.count())) { await shot(page, 'promo-no-publish'); return { result: 'FAIL', actual: '新促销行未出现“发布”按钮' } }
  await pub.click()
  await page.waitForTimeout(2500)
  text = await bodyText(page)
  await shot(page, 'promo-published')
  if (!/已发布|已生效/.test(text)) return { result: 'FAIL', actual: '发布后未见已发布状态' }
  state.promo = promoName
  return { actual: `促销「${promoName}」已保存并发布` }
})

await rec.run({
  id: 'A-15', title: 'POS：收银台组合支付（现金+微信）',
  steps: ['进入收银工作台', '开班', '扫码加入商品', '收款并选择组合支付', '填写两种支付方式金额并确认收款'],
  expected: '支付合计等于应收，收款成功生成已支付订单'
}, async ({ shot }) => {
  // 前置：门店商品初始可用库存为 0，先通过“门店库存”初始化 SKU 库存（真实页面操作）
  await page.goto(`${BASE}/apps/pos?tab=stock&posMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2000)
  const initBtn = page.locator('button:visible', { hasText: '初始化 / 调整库存' }).first()
  if (await initBtn.count()) {
    await initBtn.click()
    await page.waitForTimeout(800)
    const skuSelect = page.locator('.pos-field', { hasText: 'SKU *' }).locator('select').first()
    if (await skuSelect.count()) await skuSelect.selectOption('SKU-RAW-002')
    await page.locator('.pos-field', { hasText: '在手数量' }).locator('input').first().fill('50')
    await page.click('button:has-text("保存库存")')
    await page.waitForTimeout(2500)
  }
  await page.goto(`${BASE}/apps/pos?tab=pos&posMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2000)
  const openShift = page.locator('button:has-text("开班")').first()
  if (await openShift.count() && await openShift.isVisible()) {
    await openShift.click()
    await page.waitForTimeout(800)
    const cash = page.locator('label.pos-field', { hasText: '备用金' }).locator('input').first()
    if (await cash.count()) await cash.fill('0')
    await page.click('button:has-text("确认开班")')
    await page.waitForTimeout(2000)
  }
  const scanInput = page.locator('input[placeholder*="SKU-1001"]').first()
  await scanInput.fill('SKU-RAW-002')
  await scanInput.press('Enter')
  await page.waitForTimeout(1500)
  let text = await bodyText(page)
  if (!/应收合计/.test(text) || /购物车为空/.test(text)) {
    // 扫码未命中时点击门店商品卡片加入
    const card = page.locator('button', { hasText: 'SKU-RAW-002' }).first()
    if (await card.count()) { await card.click(); await page.waitForTimeout(800) }
    const add = page.locator('button', { hasText: '加入购物车' }).first()
    if (await add.count() && await add.isEnabled()) await add.click()
    await page.waitForTimeout(1500)
    text = await bodyText(page)
  }
  if (/购物车为空/.test(text)) { await shot(page, 'cart-fail'); return { result: 'FAIL', actual: `商品未加入购物车：${text.split('\n').filter(l => /未找到|错误|库存/.test(l)).join(' ').slice(0, 150)}` } }
  const payBtn = page.locator('button.pos-pay-btn').first()
  if (!(await payBtn.count())) { await shot(page, 'no-pay'); return { result: 'FAIL', actual: '无收款按钮（权限或班次问题）' } }
  await payBtn.click()
  await page.waitForSelector('text=聚合支付', { timeout: 10000 })
  await page.click('button:has-text("组合支付")')
  await page.waitForTimeout(600)
  const totalText = await page.locator('.pos-pay-total b').first().innerText()
  const total = Number(totalText.replace(/[^\d.]/g, ''))
  const half = Math.round(total * 50) / 100
  const method1 = page.locator('[data-test="pay-method"]').nth(0)
  const method2 = page.locator('[data-test="pay-method"]').nth(1)
  if (!(await method2.count())) { await shot(page, 'no-split'); return { result: 'FAIL', actual: '组合支付未生成第二笔支付行' } }
  await method1.selectOption('CASH')
  await page.locator('[data-test="pay-amount"]').nth(0).fill(String(half))
  await method2.selectOption('WECHAT')
  await page.locator('[data-test="pay-amount"]').nth(1).fill(String(Math.round((total - half) * 100) / 100))
  await page.waitForTimeout(400)
  await page.screenshot({ path: new URL('../screenshots/a3-A-15-split-pay.png', import.meta.url).pathname, fullPage: true })
  const submit = page.locator('[data-test="checkout-submit"]')
  if (!(await submit.isEnabled())) return { result: 'FAIL', actual: '组合支付金额仍不满足应收，确认收款禁用' }
  await submit.click()
  let toast = ''
  for (let i = 0; i < 16; i++) {
    await page.waitForTimeout(250)
    toast = (await page.locator('.pos-toast, [class*=toast]').allInnerTexts()).join(' ')
    if (/收款成功/.test(toast)) break
  }
  const text2 = await bodyText(page)
  await shot(page, 'checkout-done')
  if (!/收款成功|支付成功|已支付/.test(toast + text2)) return { result: 'FAIL', actual: `收款后未见成功提示：${toast.slice(0, 120)}` }
  const orderNo = (toast + text2).match(/POS-\d{4}-\d{4,}/)?.[0] || ''
  state.orderNo = orderNo
  return { actual: `组合支付成功（现金 ${half} + 微信 ${Math.round((total - half) * 100) / 100}，应收 ${total}）${orderNo ? `，订单 ${orderNo}` : ''}` }
})

await rec.run({
  id: 'A-16', title: 'POS：按订单退货',
  steps: ['进入订单与退货', '检索刚支付订单', '点击退货并填写退货数量/原因', '提交退货'],
  expected: '退货受理成功，退款金额与订单状态更新'
}, async ({ shot }) => {
  await page.goto(`${BASE}/apps/pos?tab=pos&posMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1500)
  await page.locator('button', { hasText: '订单与退货' }).first().click()
  await page.waitForTimeout(2000)
  const search = page.locator('input[placeholder*="订单号"]').first()
  if (state.orderNo && await search.count()) {
    await search.fill(state.orderNo)
    await search.press('Enter')
    await page.waitForTimeout(1500)
  }
  const row = state.orderNo
    ? page.locator('tbody tr', { hasText: state.orderNo }).first()
    : page.locator('tbody tr', { hasText: '已支付' }).first()
  if (!(await row.count())) { await shot(page, 'order-missing'); return { result: 'FAIL', actual: `订单列表未找到已支付订单 ${state.orderNo || ''}` } }
  const rowText = await row.innerText()
  if (!/已支付|部分退货/.test(rowText)) return { result: 'FAIL', actual: `订单状态不是已支付：${rowText.replace(/\n/g, ' ').slice(0, 120)}` }
  const refundBtn = row.locator('button:has-text("退货")')
  if (!(await refundBtn.count())) { await shot(page, 'refund-missing'); return { result: 'FAIL', actual: '订单行无“退货”按钮（权限不足）' } }
  await refundBtn.click()
  await page.waitForTimeout(1500)
  await shot(page, 'refund-dialog')
  const qty = page.locator('input[aria-label$="退货数量"]').first()
  if (!(await qty.count())) return { result: 'FAIL', actual: '退货弹窗无可退行（可退数量为 0 或明细缺失）' }
  await qty.fill('1')
  const reason = page.locator('input[placeholder*="尺码不合适"]').first()
  if (await reason.count()) await reason.fill('回归测试退货')
  const submitRefund = page.locator('button:has-text("确认退货")').first()
  if (!(await submitRefund.count())) return { result: 'FAIL', actual: '退货弹窗无确认按钮' }
  await submitRefund.click()
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'refund-done')
  if (!/退货完成|退款|已退货|部分退货/.test(text)) return { result: 'FAIL', actual: `退货未见成功提示：${text.slice(-200)}` }
  return { actual: '退货提交成功，页面显示退款与订单状态更新' }
})

const file = saveResults('a3-pos', { chain: 'A-14~A-16 零售 POS', cases: rec.cases })
console.log('saved', file)
await browser.close()
