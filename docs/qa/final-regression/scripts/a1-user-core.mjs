// A 链路（用户端）核心回归：登录/租户切换、应用中心、报销类型列、财务应收首屏、HCM 深链、客户/供应链入口
import { launch, newPage, loginWork, recorder, saveResults, bodyText, waitIdle, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
const rec = recorder('a1')

await rec.run({
  id: 'A-01', title: '登录统一工作台并选择租户',
  steps: ['打开 5173/login', '输入账号/口令', '点击登录', '选择“丰麟云创示范集团”进入'],
  expected: '登录成功进入租户选择页，进入后工作台显示租户名与角色，无空白页'
}, async ({ shot }) => {
  await loginWork(page, 'tenantadmin')
  await waitIdle(page)
  const text = await bodyText(page)
  await shot(page, 'workbench')
  if (!/丰麟云创示范集团/.test(text)) return { result: 'FAIL', actual: '工作台未显示租户名称' }
  if (!/租户管理员/.test(text)) return { result: 'FAIL', actual: '工作台未显示当前角色' }
  return { actual: '进入工作台，显示“丰麟云创示范集团 / 租户管理员”' }
})

await rec.run({
  id: 'A-02', title: '切换租户入口可返回租户选择并再次进入',
  steps: ['工作台点击“切换租户”', '租户卡片点击“进入租户”'],
  expected: '回到租户选择页并可再次进入，不丢登录态、不白屏'
}, async ({ shot }) => {
  await page.click('text=切换租户')
  await page.waitForURL('**/tenants', { timeout: 15000 })
  const text = await bodyText(page)
  await shot(page, 'tenant-select')
  if (!/选择要进入的租户/.test(text)) return { result: 'FAIL', actual: '未回到租户选择页' }
  await page.locator('.tenant-card', { hasText: '示范集团' }).first().click()
  await page.waitForURL(u => !u.pathname.includes('/tenants'), { timeout: 20000 })
  await waitIdle(page)
  return { actual: '切换租户往返正常，重新进入工作台' }
})

await rec.run({
  id: 'A-03', title: '工作台应用中心按已安装单元渲染，客户/供应链入口可见',
  steps: ['进入 /workbench/apps', '检查已订阅应用区', '查找客户域与供应链入口'],
  expected: '显示“已订阅应用”与已安装单元数量；客户域（CRM）与供应链（SCM）入口可见'
}, async ({ shot }) => {
  await page.goto(`${BASE}/workbench/apps`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'apps')
  if (!/已订阅应用/.test(text)) return { result: 'FAIL', actual: '未渲染“已订阅应用”分区' }
  if (!/已安装 \d+ 个业务单元/.test(text)) return { result: 'FAIL', actual: '未按已安装单元渲染（权益快照缺失）' }
  const crm = /丰麟云客户/.test(text)
  const scm = /丰麟云供应链/.test(text)
  if (!crm || !scm) return { result: 'FAIL', actual: `客户域入口=${crm}，供应链入口=${scm}` }
  return { actual: `应用中心正常；客户域入口与供应链入口均可见（${text.match(/已安装 \d+ 个业务单元/)?.[0]}）` }
})

await rec.run({
  id: 'A-04', title: '报销单列表“类型”列显示中文',
  steps: ['进入 /apps/expense', '读取报销单列表类型列'],
  expected: '类型列显示 差旅/餐饮/设备/会议 等中文，不出现 TRAVEL/MEAL 等枚举值'
}, async ({ shot }) => {
  await page.goto(`${BASE}/apps/expense`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1500)
  const ths = await page.locator('th:visible').allInnerTexts()
  await shot(page, 'expense-list')
  if (!ths.some(t => t.trim() === '类型')) return { result: 'FAIL', actual: `列表表头缺少“类型”列：${ths.join(',')}` }
  const rows = await page.locator('tbody tr:visible').allInnerTexts()
  if (!rows.length) return { result: 'FAIL', actual: '报销单列表无数据行' }
  const types = rows.map(r => r.split('\t')[2]).filter(Boolean)
  const bad = types.filter(t => /^[A-Z_]+$/.test(t.trim()))
  if (bad.length) return { result: 'FAIL', actual: `类型列出现枚举值：${bad.join(',')}` }
  return { actual: `类型列中文正常：${[...new Set(types.map(t => t.trim()))].join('/')}（共 ${rows.length} 行）` }
})

await rec.run({
  id: 'A-05', title: '财务应收页签首屏 1 秒内可读且 KPI 正常',
  steps: ['计时进入 /apps/fin?tab=ar', '统计 KPI 首次可见耗时', '读取 KPI 数值'],
  expected: '首屏 KPI 在 1 秒内可见；应收余额/逾期/开票等 KPI 有数值且不为 0 或异常'
}, async ({ shot }) => {
  const started = Date.now()
  await page.goto(`${BASE}/apps/fin?tab=ar`, { waitUntil: 'commit' })
  await page.waitForSelector('text=应收与收入', { timeout: 15000 })
  await page.waitForSelector('text=应收余额', { timeout: 15000 })
  const elapsed = Date.now() - started
  await page.waitForLoadState('networkidle').catch(() => {})
  const text = await bodyText(page)
  await shot(page, 'fin-ar')
  const kpiNumbers = (text.match(/\d{1,3}(,\d{3})*(\.\d+)?/g) || []).length
  if (elapsed > 1000) return { result: 'FAIL', actual: `KPI 首屏可见耗时 ${elapsed}ms > 1000ms` }
  if (kpiNumbers < 5) return { result: 'FAIL', actual: `KPI 数值过少（${kpiNumbers} 个），疑似未加载` }
  if (/加载失败|无应收与收入访问权限/.test(text)) return { result: 'FAIL', actual: '页面出现加载失败/无权限提示' }
  return { actual: `KPI 首屏可见 ${elapsed}ms，页内含 ${kpiNumbers} 个数值型 KPI` }
})

await rec.run({
  id: 'A-06', title: 'HCM 深链 ?tab=roster 首屏有员工数据',
  steps: ['直达 /apps/hcm?tab=roster&hcmMock=0', '等待花名册表格渲染'],
  expected: '员工花名册页签激活，表格出现员工行（姓名/部门/状态等）'
}, async ({ shot }) => {
  await page.goto(`${BASE}/apps/hcm?tab=roster&hcmMock=0`, { waitUntil: 'networkidle' })
  await page.waitForSelector('text=员工花名册', { timeout: 15000 })
  await page.waitForTimeout(1500)
  const ths = await page.locator('th:visible').allInnerTexts()
  const rows = await page.locator('tbody tr:visible').allInnerTexts()
  await shot(page, 'hcm-roster')
  if (!rows.length) return { result: 'FAIL', actual: '花名册首屏无数据行' }
  if (!ths.some(t => t.includes('员工'))) return { result: 'FAIL', actual: `表头异常：${ths.join(',')}` }
  return { actual: `花名册首屏 ${rows.length} 行，表头 ${ths.join('/')}` }
})

// 抽查（此前已通过用例）
await rec.run({
  id: 'A-S1', title: '抽查：错误口令登录提示',
  steps: ['登录页输入错误口令', '点击登录'],
  expected: '停留在登录页并显示错误提示，不出现白屏'
}, async ({ shot }) => {
  const ctx = await browser.newContext({ viewport: { width: 1400, height: 900 } })
  const p = await ctx.newPage()
  await p.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await p.fill('input[autocomplete="username"]', 'tenantadmin')
  await p.fill('input[autocomplete="current-password"]', 'Wrong#Pass2026')
  await p.click('button:has-text("登录")')
  await p.waitForTimeout(1500)
  const text = (await p.locator('body').innerText()).replace(/\n{2,}/g, '\n')
  await p.screenshot({ path: new URL(`../screenshots/a1-A-S1-login-error.png`, import.meta.url).pathname, fullPage: true })
  await ctx.close()
  if (!/错误|失败|锁定/.test(text)) return { result: 'FAIL', actual: '未显示登录失败提示' }
  return { actual: '错误口令被拒绝并给出提示' }
})

await rec.run({
  id: 'A-S2', title: '抽查：待办中心与消息中心可打开',
  steps: ['进入 /workbench/todos', '进入 /workbench/messages'],
  expected: '两个页面均渲染列表或空状态，无错误提示'
}, async ({ shot }) => {
  await page.goto(`${BASE}/workbench/todos`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1000)
  const todo = await bodyText(page)
  await shot(page, 'todos')
  await page.goto(`${BASE}/workbench/messages`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1000)
  const msg = await bodyText(page)
  await shot(page, 'messages')
  if (/加载失败/.test(todo + msg)) return { result: 'FAIL', actual: '待办或消息中心出现加载失败' }
  return { actual: '待办中心与消息中心均可打开' }
})

await rec.run({
  id: 'A-S3', title: '抽查：未知前端路由显示 404 兜底',
  steps: ['访问 /not-exist-page'],
  expected: '显示 404 页面与返回入口，不白屏'
}, async ({ shot }) => {
  await page.goto(`${BASE}/not-exist-page`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(600)
  const text = await bodyText(page)
  await shot(page, 'notfound')
  if (!/404|未找到|不存在/.test(text)) return { result: 'FAIL', actual: '未显示 404 兜底页' }
  return { actual: '未知路由显示 404 兜底页' }
})

await rec.run({
  id: 'A-S4', title: '抽查：订阅与用量页可打开',
  steps: ['进入 /workbench/billing'],
  expected: '显示订阅与用量信息或明确的无权限提示，不白屏'
}, async ({ shot }) => {
  await page.goto(`${BASE}/workbench/billing`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1200)
  const text = await bodyText(page)
  await shot(page, 'billing-self')
  if (!/订阅|用量|套餐/.test(text)) return { result: 'FAIL', actual: '订阅与用量页内容缺失' }
  return { actual: '订阅与用量页可读' }
})

await rec.run({
  id: 'A-S5', title: '抽查：工作台摘要（待办/消息/应用数）加载',
  steps: ['进入 /workbench', '读取摘要卡片'],
  expected: '摘要卡片显示待办、消息、已订阅应用数量，不长期停留在加载中'
}, async ({ shot }) => {
  await page.goto(`${BASE}/workbench`, { waitUntil: 'networkidle' })
  await waitIdle(page, 1800)
  const text = await bodyText(page)
  await shot(page, 'workbench-summary')
  if (/正在加载工作台数据/.test(text)) return { result: 'FAIL', actual: '工作台摘要长期停留在加载中' }
  if (!/待办|消息|应用/.test(text)) return { result: 'FAIL', actual: '缺少待办/消息/应用摘要' }
  return { actual: '工作台摘要正常加载' }
})

const file = saveResults('a1-user-core', { chain: 'A-01~A-06 + 抽查', cases: rec.cases })
console.log('saved', file)
await browser.close()
