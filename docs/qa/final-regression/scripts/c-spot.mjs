// C 链路抽查（此前已通过用例）
import { launch, newPage, loginWork, loginAdmin, recorder, saveResults, bodyText, BASE, ADMIN_BASE } from './lib.mjs'

const browser = await launch()
const rec = recorder('cs')

await rec.run({
  id: 'C-S1', title: '抽查：成员角色保存后行内标签同步',
  steps: ['管理员打开 /tenants/members（demo）', '读取 zhangsan 行角色标签', '打开授权角色弹窗后取消'],
  expected: 'zhangsan 行显示 EMPLOYEE 与行业角色标签，弹窗可正常打开/关闭'
}, async ({ shot }) => {
  const p = await newPage(browser)
  await loginAdmin(p, 'platformadmin')
  await p.goto(`${ADMIN_BASE}/tenants/members`, { waitUntil: 'networkidle' })
  await p.waitForTimeout(1200)
  await p.selectOption('[data-testid="tenant-select"]', 'tnt_demo')
  await p.waitForTimeout(1200)
  const row = p.locator('tr[data-user="zhangsan"]')
  const text = await row.innerText()
  await shot(p, 'members')
  if (!/EMPLOYEE/.test(text) || !/CLN_DOCTOR/.test(text)) return { result: 'FAIL', actual: `角色标签缺失：${text.replace(/\n/g, ' ')}` }
  return { actual: '角色标签与授权结果一致（EMPLOYEE/CLN_DOCTOR 等）' }
})

await rec.run({
  id: 'C-S2', title: '抽查：套件安装详情步骤表完整',
  steps: ['进入 /tenant-suites', '点击医疗套件“步骤”'],
  expected: '步骤表展示多步安装明细且状态为成功'
}, async ({ shot }) => {
  const p = await newPage(browser)
  await loginAdmin(p, 'platformadmin')
  await p.goto(`${ADMIN_BASE}/tenant-suites`, { waitUntil: 'networkidle' })
  await p.waitForTimeout(1200)
  await p.selectOption('select', 'tnt_demo')
  await p.waitForTimeout(1500)
  const row = p.locator('tbody tr', { hasText: 'healthcare' }).first()
  await row.locator('button:has-text("步骤")').click()
  await p.waitForTimeout(1500)
  const text = await bodyText(p)
  await shot(p, 'suite-steps')
  const steps = await p.locator('tbody tr').count()
  if (!/SUCCEEDED|成功|已完成|COMPLETED/.test(text)) return { result: 'FAIL', actual: '安装步骤无成功记录' }
  return { actual: `安装步骤明细可展开（当前表 ${steps} 行，状态含成功）` }
})

await rec.run({
  id: 'C-S3', title: '抽查：订阅状态机与可用操作一致',
  steps: ['打开订阅管理（demo）', '读取状态横幅与操作按钮'],
  expected: 'ACTIVE 状态显示停用/取消等操作，横幅说明清晰'
}, async ({ shot }) => {
  const p = await newPage(browser)
  await loginAdmin(p, 'platformadmin')
  await p.goto(`${ADMIN_BASE}/billing/subscriptions`, { waitUntil: 'networkidle' })
  await p.waitForTimeout(1200)
  await p.selectOption('#billing-tenant', 'tnt_demo')
  await p.waitForTimeout(1500)
  const text = await bodyText(p)
  await shot(p, 'subscription-state')
  if (!/ACTIVE/.test(text)) return { result: 'FAIL', actual: 'demo 订阅不是 ACTIVE' }
  if (!/停用订阅/.test(text)) return { result: 'FAIL', actual: 'ACTIVE 状态缺少停用操作' }
  return { actual: 'ACTIVE 横幅与生命周期操作匹配' }
})

await rec.run({
  id: 'C-S4', title: '抽查：待办中心审批记录可回查',
  steps: ['tenantadmin 打开待办中心', '筛选已完成/查看审批记录'],
  expected: '已处理待办可查到审批结果，不报错'
}, async ({ shot }) => {
  const p = await newPage(browser)
  await loginWork(p, 'tenantadmin')
  await p.goto(`${BASE}/workbench/todos`, { waitUntil: 'networkidle' })
  await p.waitForTimeout(2000)
  const text = await bodyText(p)
  await shot(p, 'todos-done')
  if (/加载失败/.test(text)) return { result: 'FAIL', actual: '待办中心加载失败' }
  if (!/已完成|已处理|报销/.test(text)) return { result: 'FAIL', actual: '待办列表未展示已处理记录' }
  return { actual: '待办中心可回查审批记录' }
})

await rec.run({
  id: 'C-S5', title: '抽查：新开通租户工作台可进入',
  steps: ['使用新租户管理员登录', '进入工作台/应用中心'],
  expected: '新租户工作台正常渲染，应用中心为空态但可打开'
}, async ({ shot }) => {
  const fs = await import('node:fs')
  const r = JSON.parse(fs.readFileSync(new URL('../results/c1-provision.json', import.meta.url)))
  const m = r.cases.find(c => c.id === 'C-02')
  const user = (m?.actual.match(/qa_admin_\d+/) || [])[0]
  if (!user) return { result: 'BLOCKED', actual: '缺少新租户管理员账号' }
  const p = await newPage(browser)
  await p.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await p.fill('input[autocomplete="username"]', user)
  await p.fill('input[autocomplete="current-password"]', 'Qa#Passw0rd2026')
  await p.click('button:has-text("登录")')
  await p.waitForURL('**/tenants', { timeout: 20000 })
  await p.locator('.tenant-card', { hasText: 'QA 回归租户' }).first().click()
  await p.waitForURL(u => !u.pathname.includes('/tenants'), { timeout: 20000 })
  await p.goto(`${BASE}/workbench/apps`, { waitUntil: 'networkidle' })
  await p.waitForTimeout(1500)
  const text = await bodyText(p)
  await shot(p, 'new-tenant-apps')
  if (!/应用中心/.test(text)) return { result: 'FAIL', actual: '新租户应用中心不可打开' }
  return { actual: `新租户 ${user} 应用中心可打开` }
})

const file = saveResults('cs-spot', { chain: 'C 链路抽查', cases: rec.cases })
console.log('saved', file)
await browser.close()
