// B 链路（管理端）回归：计费套餐/订阅、平台账号、安全策略、连接器、套件工厂/审计、未知 API 404
import { launch, newPage, loginAdmin, recorder, saveResults, bodyText, waitIdle, ADMIN_BASE } from './lib.mjs'

const browser = await launch()
const rec = recorder('b1')
let page = await newPage(browser)

async function asAdmin (username) {
  // 每个账号使用独立上下文，避免残留会话干扰
  if (page) await page.context().close().catch(() => {})
  page = await newPage(browser)
  await loginAdmin(page, username)
  return page
}

await rec.run({
  id: 'B-01', title: '计费套餐详情与版本卡有数据、不白屏',
  steps: ['管理端登录 platformadmin', '进入 /billing/plans', '读取套餐与版本卡片'],
  expected: '套餐目录 4 个套餐；详情展示版本号、周期/价格/席位/计量项，不白屏'
}, async ({ shot }) => {
  await asAdmin('platformadmin')
  await page.goto(`${ADMIN_BASE}/billing/plans`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'plans')
  if (!/套餐与版本目录/.test(text)) return { result: 'FAIL', actual: '套餐页未加载（白屏或错误）' }
  if (!/4 个套餐/.test(text)) return { result: 'FAIL', actual: '套餐数量不是 4' }
  if (!/版本 v\d/.test(text)) return { result: 'FAIL', actual: '版本卡片无版本号' }
  if (!/计量项/.test(text)) return { result: 'FAIL', actual: '版本卡片缺计量项' }
  return { actual: `套餐目录与版本卡片正常（版本 ${text.match(/版本 v\d+/)?.[0]}）` }
})

await rec.run({
  id: 'B-02', title: '订阅页与订阅详情不白屏',
  steps: ['进入 /billing/subscriptions', '读取订阅概览与单元'],
  expected: '订阅列表与详情展示订阅 ID、套餐、席位、单元清单'
}, async ({ shot }) => {
  await page.goto(`${ADMIN_BASE}/billing/subscriptions`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'subscriptions')
  if (!/订阅管理/.test(text)) return { result: 'FAIL', actual: '订阅页未加载' }
  if (!/sub_demo_pro|订阅 ID/.test(text)) return { result: 'FAIL', actual: '订阅详情缺少订阅 ID' }
  if (!/个单元/.test(text)) return { result: 'FAIL', actual: '订阅详情缺少单元清单' }
  return { actual: '订阅列表与详情正常（含套餐、席位与单元清单）' }
})

await rec.run({
  id: 'B-03', title: '平台账号列表每个账号一行',
  steps: ['qa_sysadmin（SYSTEM_ADMIN）登录', '进入 /console/users', '统计账号行'],
  expected: '账号列表按账号维度去重，每账号一行（platformadmin 跨两租户只出现一次）'
}, async ({ shot }) => {
  await asAdmin('qa_sysadmin')
  await page.goto(`${ADMIN_BASE}/console/users`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'users')
  const rows = await page.locator('tbody tr:visible').allInnerTexts()
  if (!rows.length) return { result: 'FAIL', actual: `平台账号列表为空：${text.slice(-200)}` }
  const usernames = rows.map(r => r.split('\t')[0].trim()).filter(Boolean)
  const dup = usernames.filter((u, i) => usernames.indexOf(u) !== i)
  if (dup.length) return { result: 'FAIL', actual: `账号重复行：${dup.join(',')}` }
  const platformCount = usernames.filter(u => u === 'platformadmin').length
  if (platformCount !== 1) return { result: 'FAIL', actual: `platformadmin 出现 ${platformCount} 行（应为 1 行）` }
  return { actual: `共 ${usernames.length} 个账号，每账号一行：${usernames.join('/')}` }
})

await rec.run({
  id: 'B-04', title: '安全策略输入 abc 被拒并提示',
  steps: ['qa_secadmin（SECURITY_ADMIN）登录', '进入 /console/security', '口令最小长度填 abc 并保存'],
  expected: '保存被拒绝，页面提示策略值需为整数/范围，策略值不被写入'
}, async ({ shot }) => {
  await asAdmin('qa_secadmin')
  await page.goto(`${ADMIN_BASE}/console/security`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const row = page.locator('tr', { hasText: 'password.min.length' }).first()
  if (!(await row.count())) { await shot(page, 'security-missing'); return { result: 'FAIL', actual: '安全策略表未渲染' } }
  const input = row.locator('input').first()
  const before = await input.inputValue()
  await input.fill('abc')
  await row.locator('button:has-text("保存")').click()
  await page.waitForTimeout(1800)
  const text = await bodyText(page)
  await shot(page, 'security-abc')
  if (!/整数|范围|只能是|不支持|失败/.test(text)) return { result: 'FAIL', actual: `非法值未被拒绝：${text.slice(-200)}` }
  const line = text.split('\n').find(l => /整数|范围|只能是|不支持|失败/.test(l)) || ''
  return { actual: `非法值 abc 被拒绝：${line}（原值 ${before}）` }
})

await rec.run({
  id: 'B-05', title: '连接器实例列表不 500，且能新建实例',
  steps: ['进入 /ecosystem/connectors', '切换“实例与认证”', '新建实例并创建'],
  expected: '实例列表正常返回（无 500/加载失败）；新建实例成功出现在列表'
}, async ({ shot }) => {
  await asAdmin('platformadmin')
  await page.goto(`${ADMIN_BASE}/ecosystem/connectors`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1500)
  await page.click('button:has-text("实例与认证")')
  await page.waitForTimeout(1800)
  let text = await bodyText(page)
  await shot(page, 'connectors-instances')
  if (/500|加载失败|服务器错误/.test(text)) return { result: 'FAIL', actual: '实例列表出现 500/加载失败' }
  const name = `QA实例${String(Date.now()).slice(-5)}`
  await page.click('button:has-text("新建实例")')
  await page.waitForTimeout(800)
  const select = page.locator('.field', { hasText: '连接器' }).locator('select').first()
  const options = await select.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
  if (!options.length) return { result: 'FAIL', actual: '连接器目录为空，无法新建实例' }
  await select.selectOption(options[0])
  const authSelect = page.locator('.field', { hasText: '认证方式' }).locator('select').first()
  await authSelect.selectOption('API_KEY')
  await page.locator('.field', { hasText: '实例名称' }).locator('input').first().fill(name)
  await page.locator('.field', { hasText: '接入地址' }).locator('input').first().fill('https://qa.example.com/api')
  await page.locator('.field', { hasText: '凭据' }).locator('textarea').first().fill('{"apiKeyName":"X-API-Key","apiKeyValue":"qa-test-key"}')
  await page.click('button:has-text("创建")')
  await page.waitForTimeout(3000)
  text = await bodyText(page)
  await shot(page, 'connector-created')
  if (page.__errors.some(e => /500/.test(e))) return { result: 'FAIL', actual: `创建实例请求返回 500：${page.__errors.find(e => /500/.test(e))}` }
  if (!text.includes(name)) return { result: 'FAIL', actual: `新建实例未出现在列表：${text.slice(-300)}` }
  return { actual: `实例列表正常，新建实例 ${name} 成功` }
})

await rec.run({
  id: 'B-06', title: '套件工厂与审计页面可达',
  steps: ['进入 /ecosystem/suite-factory', 'qa_auditor 登录并进入 /console/audit'],
  expected: '套件工厂展示制品/评审/市场区块；审计页展示审计检索结果'
}, async ({ shot }) => {
  await asAdmin('platformadmin')
  await page.goto(`${ADMIN_BASE}/ecosystem/suite-factory`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const factory = await bodyText(page)
  await shot(page, 'suite-factory')
  await asAdmin('qa_auditor')
  await page.goto(`${ADMIN_BASE}/console/audit`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1500)
  const audit = await bodyText(page)
  await shot(page, 'audit')
  if (!/套件工厂|制品/.test(factory)) return { result: 'FAIL', actual: '套件工厂页面不可达' }
  if (!/审计检索/.test(audit)) return { result: 'FAIL', actual: '审计页面不可达' }
  if (!/共 \d+ 条|AUTH_LOGIN|TENANT_LIST_VIEW/.test(audit)) return { result: 'FAIL', actual: '审计检索无数据' }
  return { actual: '套件工厂与审计页面可达，审计检索有数据' }
})

await rec.run({
  id: 'B-07', title: '未知 API 路径返回 404（登录态真实请求）',
  steps: ['qa_sysadmin 登录管理端', '在页面内以当前令牌请求 /api/admin/not-exist-qa'],
  expected: '返回 HTTP 404（非 500/401），响应为统一错误结构'
}, async ({ shot }) => {
  await asAdmin('qa_sysadmin')
  const result = await page.evaluate(async () => {
    const raw = sessionStorage.getItem('fl.admin.session') || '{}'
    const token = JSON.parse(raw).token || ''
    const resp = await fetch('/api/admin/not-exist-qa', { headers: token ? { Authorization: `Bearer ${token}` } : {} })
    return { status: resp.status, body: (await resp.text()).slice(0, 200), token: !!token }
  })
  await page.goto(`${ADMIN_BASE}/api/admin/not-exist-qa`)
  await page.screenshot({ path: new URL('../screenshots/b1-B-07-unknown-api.png', import.meta.url).pathname })
  if (result.status !== 404) return { result: 'FAIL', actual: `未知 API 返回 ${result.status}（token=${result.token}），期望 404：${result.body}` }
  return { actual: `未知 API 返回 404：${result.body.replace(/\n/g, ' ').slice(0, 100)}` }
})

// 抽查
await rec.run({
  id: 'B-S1', title: '抽查：套件目录可打开且详情有单元',
  steps: ['platformadmin 进入 /suites'],
  expected: '套件目录与选中套件详情（单元覆盖率）渲染'
}, async ({ shot }) => {
  await asAdmin('platformadmin')
  await page.goto(`${ADMIN_BASE}/suites`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'suite-catalog')
  if (!/行业套件目录/.test(text)) return { result: 'FAIL', actual: '套件目录不可达' }
  if (!/单元/.test(text)) return { result: 'FAIL', actual: '套件详情缺单元信息' }
  return { actual: '套件目录与详情正常' }
})

await rec.run({
  id: 'B-S2', title: '抽查：用量与配额页正常',
  steps: ['进入 /billing/usage'],
  expected: '展示用量/配额数据或明确空状态'
}, async ({ shot }) => {
  await page.goto(`${ADMIN_BASE}/billing/usage`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'billing-usage')
  if (/加载失败|HTTP 500|服务器错误/.test(text)) return { result: "FAIL", actual: `用量页加载失败：${text.split('\n').filter(l => /失败|500/.test(l)).join(' ').slice(0, 200)}` }
  if (!/用量|配额/.test(text)) return { result: 'FAIL', actual: '用量页内容缺失' }
  return { actual: '用量与配额页正常' }
})

await rec.run({
  id: 'B-S3', title: '抽查：账单与发票页正常',
  steps: ['进入 /billing/bills 与 /billing/invoices'],
  expected: '两页均渲染列表或空状态，无 500'
}, async ({ shot }) => {
  await page.goto(`${ADMIN_BASE}/billing/bills`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1000)
  const bills = await bodyText(page)
  await shot(page, 'billing-bills')
  await page.goto(`${ADMIN_BASE}/billing/invoices`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1000)
  const invoices = await bodyText(page)
  await shot(page, 'billing-invoices')
  if (/加载失败|HTTP 500|服务器错误/.test(bills + invoices)) return { result: 'FAIL', actual: `账单/发票页加载失败：${(bills + invoices).split('\n').filter(l => /失败|HTTP 500/.test(l)).join(' ').slice(0, 200)}` }
  return { actual: '账单与发票页正常' }
})

await rec.run({
  id: 'B-S4', title: '抽查：租户成员与角色页可读取成员',
  steps: ['进入 /tenants/members'],
  expected: 'demo 租户成员列表渲染（含 zhangsan）'
}, async ({ shot }) => {
  await page.goto(`${ADMIN_BASE}/tenants/members`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'tenant-members')
  if (!/zhangsan/.test(text)) return { result: 'FAIL', actual: '成员列表未渲染 zhangsan' }
  return { actual: '租户成员列表正常' }
})

await rec.run({
  id: 'B-S5', title: '抽查：租户开通向导首步可加载套件',
  steps: ['进入 /tenants/provision'],
  expected: '向导首步列出可选套件'
}, async ({ shot }) => {
  await page.goto(`${ADMIN_BASE}/tenants/provision`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'provision-step1')
  if (!/选套件|套件/.test(text)) return { result: 'FAIL', actual: '开通向导不可用' }
  return { actual: '开通向导首步正常' }
})

const file = saveResults('b1-admin', { chain: 'B-01~B-07 + 抽查', cases: rec.cases })
console.log('saved', file)
await browser.close()
