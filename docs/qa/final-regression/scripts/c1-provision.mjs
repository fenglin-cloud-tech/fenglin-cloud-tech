// C 链路：租户开通向导（五步）→ 开通完成 → 激活管理员并登录
import { launch, newPage, loginAdmin, recorder, saveResults, bodyText, ADMIN_BASE, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
const rec = recorder('c1')
const ts = String(Date.now()).slice(-5)
const code = `qa${ts}`
const adminUser = `qa_admin_${ts}`
const state = {}

await rec.run({
  id: 'C-01', title: '租户开通向导全流程并可激活登录',
  steps: ['platformadmin 进入 /tenants/provision', '选套件→选单元→预置数据→企业信息→提交', '轮询开通进度', '复制激活链接并设置口令', '用新租户管理员登录工作台'],
  expected: '开通成功（步骤全部成功、租户管理员已创建），激活链接可用，新管理员可登录并看到该租户'
}, async ({ shot }) => {
  await loginAdmin(page, 'platformadmin')
  await page.goto(`${ADMIN_BASE}/tenants/provision`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1500)
  const suites = page.locator('.suite-pick')
  if (!(await suites.count())) { await shot(page, 'provision-no-suite'); return { result: 'FAIL', actual: '开通向导未加载套件目录' } }
  await suites.first().click()
  await page.click('button:has-text("下一步")')
  await page.waitForTimeout(1500)
  if (!/确认开通单元/.test(await bodyText(page))) return { result: 'FAIL', actual: '第 2 步（选单元）未加载' }
  await page.click('button:has-text("下一步")')
  await page.waitForTimeout(1200)
  await page.locator('label.check-line', { hasText: '预置示例数据' }).locator('input').check()
  await page.locator('label.check-line', { hasText: '二次确认' }).locator('input').check()
  await page.click('button:has-text("下一步")')
  await page.waitForTimeout(1200)
  const fill = async (label, value) => {
    const input = page.locator('.field', { has: page.locator('label', { hasText: label }) }).locator('input').first()
    if (await input.count()) await input.fill(value)
  }
  await fill('租户编码', code)
  await fill('企业名称', `QA 回归租户 ${code}`)
  await page.locator('.field', { has: page.locator('label', { hasText: '套餐' }) }).locator('select').first().selectOption('PRO')
  await fill('席位数', '20')
  await fill('试用天数', '7')
  await fill('管理员登录名', adminUser)
  await fill('管理员姓名', 'QA 租户管理员')
  await fill('管理员手机', '+8613800138000')
  await fill('管理员邮箱', 'qa-admin@example.com')
  await shot(page, 'confirm')
  await page.click('button:has-text("提交开通")')
  await page.waitForTimeout(3000)
  let text = await bodyText(page)
  const link = await page.locator('[data-testid="activation-link"]').inputValue().catch(() => '')
  // 轮询开通进度
  for (let i = 0; i < 60; i++) {
    text = await bodyText(page)
    if (/ACTIVE|COMPLETED|SUCCEEDED|开通成功/.test(text) && link) break
    await page.waitForTimeout(1500)
  }
  await shot(page, 'result')
  if (/PROVISION_FAILED|FAILED/.test(text)) return { result: 'FAIL', actual: `开通失败：${text.split('\n').filter(l => /FAILED|失败|错误/.test(l)).join(' ').slice(0, 200)}` }
  if (!/ACTIVE|COMPLETED|SUCCEEDED/.test(text)) return { result: 'FAIL', actual: '开通进度未在 90 秒内完成' }
  state.link = await page.locator('[data-testid="activation-link"]').inputValue().catch(() => link)
  if (!state.link) return { result: 'FAIL', actual: '开通成功但未返回激活链接' }
  const stepRows = await page.locator('tbody tr').count()
  return { actual: `开通成功，租户 ${code}，管理员 ${adminUser}，进度表 ${stepRows} 行，已返回激活链接` }
})

await rec.run({
  id: 'C-02', title: '激活链接设置口令并以新租户管理员登录',
  steps: ['打开激活链接', '设置新口令', '登录工作台并选择新租户'],
  expected: '激活成功，新管理员可登录并进入“QA 回归租户”'
}, async ({ shot }) => {
  if (!state.link) return { result: 'BLOCKED', actual: '缺少激活链接' }
  const ctx = await newPage(browser)
  const url = state.link.replace(ADMIN_BASE, BASE).replace('/admin', '')
  await ctx.goto(url, { waitUntil: 'networkidle' })
  await ctx.waitForTimeout(1200)
  const pwd = 'Qa#Passw0rd2026'
  await ctx.locator('input[placeholder="请输入新口令"]').fill(pwd)
  await ctx.locator('input[placeholder="请再次输入新口令"]').fill(pwd)
  await ctx.locator('button', { hasText: '激活并设置口令' }).first().click()
  await ctx.waitForTimeout(3000)
  const t = await bodyText(ctx)
  await shot(ctx, 'activated')
  if (!/激活成功/.test(t)) return { result: 'FAIL', actual: `激活失败：${t.split('\n').filter(l => /失败|错误|无效/.test(l)).join(' ').slice(0, 200)}` }
  await ctx.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await ctx.fill('input[autocomplete="username"]', adminUser)
  await ctx.fill('input[autocomplete="current-password"]', pwd)
  await ctx.click('button:has-text("登录")')
  await ctx.waitForURL('**/tenants', { timeout: 20000 })
  const tenants = await bodyText(ctx)
  await shot(ctx, 'tenant-list')
  if (!tenants.includes(`QA 回归租户 ${code}`)) return { result: 'FAIL', actual: `租户列表未见新租户：${tenants.slice(0, 200)}` }
  await ctx.locator('.tenant-card', { hasText: `QA 回归租户 ${code}` }).first().click()
  await ctx.waitForURL(u => !u.pathname.includes('/tenants'), { timeout: 20000 })
  await ctx.waitForTimeout(1500)
  const wb = await bodyText(ctx)
  await shot(ctx, 'workbench')
  if (!wb.includes(`QA 回归租户 ${code}`)) return { result: 'FAIL', actual: '新租户管理员进入工作台后租户名异常' }
  return { actual: `激活成功，${adminUser} 可登录并进入新租户工作台` }
})

const file = saveResults('c1-provision', { chain: 'C-01~C-02 租户开通与激活', cases: rec.cases })
console.log('saved', file)
await browser.close()
