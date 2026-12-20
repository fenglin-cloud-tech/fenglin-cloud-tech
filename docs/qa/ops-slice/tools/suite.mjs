import { chromium } from 'playwright-core'
import fs from 'node:fs'
import path from 'node:path'

const ROOT = '/workspace/fenglin-cloud-tech-gddwjond'
const OUT = path.join(ROOT, 'docs/qa/ops-slice')
const SHOTS = path.join(OUT, 'screenshots')
fs.mkdirSync(SHOTS, { recursive: true })
const CRED = Object.fromEntries(
  fs.readFileSync(path.join(ROOT, '.run/local-credentials.env'), 'utf8')
    .split('\n').filter(l => l && !l.startsWith('#')).map(l => [l.split('=')[0], l.split('=').slice(1).join('=')])
)

const browser = await chromium.launch({
  executablePath: '/opt/google/chrome/chrome',
  headless: true,
  args: ['--no-sandbox', '--disable-dev-shm-usage']
})
const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
const page = await context.newPage()
const jsErrors = []
page.on('pageerror', e => jsErrors.push(e.message.slice(0, 300)))
page.on('console', m => { if (m.type() === 'error' && !m.text().includes('Failed to load resource')) jsErrors.push(m.text().slice(0, 300)) })

const results = []
function assert(cond, msg) { if (!cond) throw new Error(msg) }
async function bodyText() { return page.evaluate(() => document.body.innerText) }
async function has(text) { return (await bodyText()).includes(text) }
async function waitText(text, timeout = 8000) {
  await page.getByText(text, { exact: false }).first().waitFor({ state: 'visible', timeout })
}
async function shot(id) {
  await page.screenshot({ path: path.join(SHOTS, `${id}.png`), fullPage: true })
}
const ONLY = (process.env.ONLY || '').split(',').filter(Boolean)
async function test(id, title, fn) {
  if (ONLY.length && !ONLY.includes(id)) return
  const started = Date.now()
  try {
    await fn()
    await shot(id)
    results.push({ id, title, status: 'PASS', ms: Date.now() - started, detail: '' })
    console.log(`PASS ${id} ${title}`)
  } catch (e) {
    try { await shot(`${id}-FAIL`) } catch {}
    results.push({ id, title, status: 'FAIL', ms: Date.now() - started, detail: e.message.split('\n')[0].slice(0, 300) })
    console.log(`FAIL ${id} ${title} :: ${e.message.split('\n')[0]}`)
  }
}
async function loginAs(user, tenantName = '') {
  await page.goto('http://localhost:5173/login', { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => sessionStorage.clear())
  await page.goto('http://localhost:5173/login', { waitUntil: 'domcontentloaded' })
  await page.getByPlaceholder('请输入账号').fill(user)
  await page.getByPlaceholder('请输入密码').fill(CRED[user])
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.waitForURL('**/tenants', { timeout: 15000 })
  const card = tenantName ? page.locator('.tenant-card', { hasText: tenantName }).first() : page.locator('.tenant-card').first()
  await card.click()
  await page.waitForURL('**/workbench', { timeout: 15000 })
  await page.waitForTimeout(1200)
}
async function loginOnly(user) {
  await page.goto('http://localhost:5173/login', { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => sessionStorage.clear())
  await page.goto('http://localhost:5173/login', { waitUntil: 'domcontentloaded' })
  await page.getByPlaceholder('请输入账号').fill(user)
  await page.getByPlaceholder('请输入密码').fill(CRED[user])
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.waitForURL('**/tenants', { timeout: 15000 })
  await page.waitForTimeout(800)
}
async function go(url, wait = 3500) {
  await page.goto(url, { waitUntil: 'domcontentloaded' })
  await page.waitForTimeout(wait)
}
async function click(name, exact = false, timeout = 10000) {
  await page.getByRole('button', { name, exact }).first().click({ timeout })
  await page.waitForTimeout(1200)
}
async function session() {
  return page.evaluate(() => JSON.parse(sessionStorage.getItem('fl.workbench.session') || '{}'))
}
async function api(pathname) {
  const s = await session()
  const res = await fetch(`http://localhost:8080${pathname}`, {
    headers: { Authorization: `Bearer ${s.token}`, 'X-FL-Tenant': s.tenantId || '' }
  })
  return res.json()
}
async function closeDialog() {
  const close = page.getByRole('button', { name: '关闭', exact: true })
  if (await close.count()) { await close.first().click(); await page.waitForTimeout(500); return }
  const x = page.getByRole('button', { name: '×', exact: true })
  if (await x.count()) { await x.first().click(); await page.waitForTimeout(500); return }
  await page.keyboard.press('Escape')
}

// ============ A. 工作台 ============
await test('A01', '登录页渲染', async () => {
  await page.goto('http://localhost:5173/login', { waitUntil: 'domcontentloaded' })
  await page.evaluate(() => sessionStorage.clear())
  await page.reload({ waitUntil: 'domcontentloaded' })
  assert(await has('登录统一工作台'), '缺少登录标题')
  assert(await has('企业综合管理操作系统'), '缺少品牌定位文案')
  assert(await page.getByPlaceholder('请输入账号').isVisible(), '账号输入框不可见')
})

await test('A02', '空账号空密码提交', async () => {
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.waitForTimeout(1200)
  assert(page.url().includes('/login'), '空凭据不应离开登录页')
  assert(!page.url().includes('/workbench'), '空凭据不应进入工作台')
})

await test('A03', '错误口令提示', async () => {
  await page.getByPlaceholder('请输入账号').fill('tenantadmin')
  await page.getByPlaceholder('请输入密码').fill('Wrong@123456')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await waitText('用户名或密码错误', 10000)
  assert(page.url().includes('/login'), '错误口令应停留在登录页')
})

await test('A04', '员工登录进入租户选择', async () => {
  await loginOnly('zhangsan')
  assert(page.url().includes('/tenants'), '未跳转租户选择页')
  assert(await has('选择要进入的租户'), '缺少租户选择标题')
})

await test('A05', '租户卡片与角色标签', async () => {
  assert(await has('丰麟云创示范集团'), '缺少演示租户')
  assert(await has('员工'), '缺少员工角色标签')
})

await test('A06', '选择租户进入工作台', async () => {
  await page.locator('.tenant-card').first().click()
  await page.waitForURL('**/workbench', { timeout: 15000 })
  await page.waitForTimeout(1200)
  assert(await has('丰麟云创示范集团'), '工作台租户名缺失')
  assert(await has('张三'), '工作台用户名缺失')
  assert(await has('待办'), '工作台待办卡片缺失')
})

await test('A07', '未登录直访工作台重定向', async () => {
  await page.evaluate(() => sessionStorage.clear())
  await page.goto('http://localhost:5173/workbench', { waitUntil: 'domcontentloaded' })
  await page.waitForTimeout(1500)
  assert(page.url().includes('/login'), `未重定向登录页：${page.url()}`)
})

await test('A08', '工作台刷新数据一致性', async () => {
  await loginAs('zhangsan')
  const before = (await bodyText()).match(/待办\n(\d+) 条未读/)
  assert(before, '未找到待办计数')
  const stats = await api('/api/workbench/todos/stats')
  assert(stats.code === 'OK', `待办接口异常：${stats.code}`)
  await page.reload({ waitUntil: 'domcontentloaded' })
  await page.waitForTimeout(1800)
  const after = (await bodyText()).match(/待办\n(\d+) 条未读/)
  assert(after && after[1] === before[1], `刷新前后待办数不一致：${before?.[1]} → ${after?.[1]}`)
})

await test('A09', '应用中心装载四类运营入口', async () => {
  await go('http://localhost:5173/workbench/apps', 2500)
  const text = await bodyText()
  for (const name of ['丰麟云人力', '丰麟云供应链', '丰麟云客户', '丰麟云项目']) {
    assert(text.includes(name), `应用中心缺少 ${name}`)
  }
})

await test('A10', '人力微应用深链装载', async () => {
  await loginAs('hradmin')
  await go('http://localhost:5173/apps/hcm?tab=org', 4500)
  assert(await has('丰麟云人力·组织人事'), '深链未装载人力微应用')
  assert(await has('4 个部门'), '组织架构数据未加载')
})

await test('A11', '租户切换入口与重入（种子仅单租户，受限）', async () => {
  await loginAs('platformadmin')
  assert(await has('丰麟云创示范集团'), '首个租户缺失')
  await page.getByText('切换租户', { exact: true }).first().click()
  await page.waitForURL('**/tenants', { timeout: 8000 })
  assert((await page.locator('.tenant-card').count()) >= 1, '租户选择页无租户卡片')
  await page.locator('.tenant-card').first().click()
  await page.waitForURL('**/workbench', { timeout: 10000 })
  await page.waitForTimeout(1200)
  assert(await has('丰麟云创示范集团'), '重入后租户上下文丢失')
})

await test('A12', '退出登录清理会话', async () => {
  await page.getByRole('button', { name: '退出' }).first().click()
  await page.waitForURL('**/login', { timeout: 8000 })
  const s = await page.evaluate(() => sessionStorage.getItem('fl.workbench.session'))
  assert(!s, '退出后 sessionStorage 未清理')
})

// ============ B. HCM ============
await test('B01', '组织人事默认页', async () => {
  await loginAs('hradmin')
  await go('http://localhost:5173/apps/hcm?tab=org', 4500)
  assert(await has('HR 管理员视图'), '未识别 HR 管理员视图')
  assert(await has('4 个部门'), '部门数不符')
  assert(await has('岗位与编制'), '编制区块缺失')
})

await test('B02', '员工花名册列表与列头', async () => {
  await click('员工花名册')
  await page.waitForTimeout(1200)
  const text = await bodyText()
  for (const h of ['员工', '部门', '岗位', '状态', '入职日期', '操作']) assert(text.includes(h), `缺少列头 ${h}`)
  assert(text.includes('共 10 条'), `花名册总数不符：${text.match(/共 \d+ 条/)?.[0]}`)
  assert(text.includes('张三'), '种子员工张三未展示')
})

await test('B03', '花名册关键词搜索', async () => {
  await page.getByPlaceholder('姓名 / 工号 / 手机号 / 岗位').fill('张三')
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('共 1 条'), `搜索结果不是 1 条：${text.match(/共 \d+ 条/)?.[0]}`)
  assert(text.includes('张三'), '搜索结果缺少张三')
})

await test('B04', '花名册状态筛选', async () => {
  await click('重置')
  await page.getByLabel('状态').selectOption({ label: '在职' })
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('共 7 条'), `在职筛选数量不符：${text.match(/共 \d+ 条/)?.[0]}`)
  const rows = await page.locator('table tbody tr').allInnerTexts()
  assert(rows.length === 7, `在职筛选行数不符：${rows.length}`)
  assert(rows.every(r => r.includes('在职')), '在职筛选混入非在职行')
})

await test('B05', '筛选重置恢复全量', async () => {
  await click('重置')
  await page.waitForTimeout(800)
  assert(await has('共 10 条'), '重置后未恢复全量')
})

await test('B07', '入职办理必填校验', async () => {
  await click('入职办理')
  await click('下一步')
  const text = await bodyText()
  assert(text.includes('请输入员工姓名') || text.includes('请填写姓名'), '缺少姓名必填提示')
  assert(text.includes('请选择所属部门'), '缺少部门必填提示')
  assert(!text.includes('确认提交'), '校验未通过却进入确认步骤')
  await click('取消', true)
})

await test('B08', '入职办理提交与列表一致性', async () => {
  await click('入职办理')
  await page.getByPlaceholder('如：FL2026001').fill('FLQA001')
  await page.getByPlaceholder('请输入员工姓名').fill('测试员工甲')
  await page.getByPlaceholder('11 位手机号').fill('13900000001')
  await page.getByPlaceholder('name@fenglin.demo').fill('qa.a@fenglin.demo')
  await page.getByLabel(/所属部门/).selectOption({ index: 2 })
  await page.getByLabel(/任职岗位/).selectOption({ index: 1 })
  await click('下一步')
  assert(await has('测试员工甲'), '确认页未回显姓名')
  await click('确认提交')
  await page.waitForTimeout(1800)
  assert(await has('入职办理已提交') || await has('已提交'), '缺少提交成功提示')
  await go('http://localhost:5173/apps/hcm?tab=roster', 4000)
  await page.getByPlaceholder('姓名 / 工号 / 手机号 / 岗位').fill('测试员工甲')
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('测试员工甲'), '提交后花名册未出现新员工')
  assert(text.includes('共 1 条'), '新员工检索数量异常')
})

await test('B06', '花名册分页', async () => {
  await click('重置')
  await page.waitForTimeout(800)
  assert(await has('共 11 条'), `分页前总数不符：${(await bodyText()).match(/共 \d+ 条/)?.[0]}`)
  await click('下一页')
  await page.waitForTimeout(1000)
  assert(await has('第 11-11 条 / 共 11 条'), '第二页区间文案不符')
})

await test('B09', '通讯录搜索', async () => {
  await click('通讯录')
  await page.waitForTimeout(1200)
  await page.getByPlaceholder('姓名 / 手机号 / 邮箱 / 岗位').fill('张三')
  await page.waitForTimeout(1200)
  assert(await has('张三'), '通讯录未命中张三')
  assert(!(await has('李四')), '通讯录搜索未收敛')
})

await test('B10', '员工自助视图权限收敛', async () => {
  await loginAs('zhangsan')
  await go('http://localhost:5173/apps/hcm', 4000)
  assert(await has('员工自助视图'), '未识别员工自助视图')
  assert(!(await has('入职办理')), '员工自助不应出现入职办理')
  assert(await has('我的信息'), '自助视图缺少我的信息页签')
})

await test('B11', 'HR 经理视图', async () => {
  await loginAs('hrmanager')
  await go('http://localhost:5173/apps/hcm?tab=org', 4000)
  assert(await has('部门经理简化视图'), '未识别部门经理视图')
  assert(await has('入职办理'), 'HR 经理缺少员工写入口')
  assert(!(await has('新建部门')), 'HR 经理不应拥有组织写入口')
})

await test('B12', '员工考勤打卡', async () => {
  await loginAs('zhangsan')
  await go('http://localhost:5173/apps/hcm?tab=attendance', 4500)
  const place = page.getByLabel('打卡地点')
  await place.selectOption({ label: '上海总部 · 丰麟大厦' })
  await click('上班打卡')
  await page.waitForTimeout(1800)
  const text = await bodyText()
  assert(text.includes('打卡成功'), `打卡未成功：${text.slice(-200)}`)
  assert(text.includes('下班打卡'), '打卡后未出现下班打卡入口')
})

await test('B13', '第二租户员工权限隔离', async () => {
  await loginAs('lisi')
  await go('http://localhost:5173/apps/hcm', 4000)
  assert(await has('员工自助视图'), 'lisi 未进入自助视图')
  assert(!(await has('入职办理')), 'lisi 不应出现入职办理')
})

// ============ C. SCM ============
await test('C01', '供应商管理默认页', async () => {
  await loginAs('tenantadmin')
  await go('http://localhost:5173/apps/scm?tab=supplier&sub=list', 4500)
  assert(await has('SUPPLIER GOVERNANCE'), '未进入供应商管理')
  assert(await has('供应商档案'), '缺少供应商档案页签')
  assert(await has('共 6 条'), `供应商总数不符：${(await bodyText()).match(/共 \d+ 条/)?.[0]}`)
})

await test('C02', '供应商列表列头与数据', async () => {
  const text = await bodyText()
  for (const h of ['供应商', '分类 / 等级', '状态', '联系人', '采购员', '绩效评分', '年度采购额', '最近更新', '操作']) {
    assert(text.includes(h), `缺少列头 ${h}`)
  }
  assert(text.includes('华东精工材料有限公司'), '缺少种子供应商')
})

await test('C03', '供应商关键词搜索', async () => {
  await page.getByPlaceholder('供应商编码 / 名称 / 联系人 / 税号').fill('华东')
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('共 1 条'), `搜索未收敛：${text.match(/共 \d+ 条/)?.[0]}`)
  assert(text.includes('华东精工材料有限公司'), '搜索结果不含目标供应商')
})

await test('C04', '供应商状态筛选', async () => {
  await click('重置')
  await page.getByLabel('状态').selectOption({ label: '待准入审核' })
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('共 1 条'), `状态筛选数量不符：${text.match(/共 \d+ 条/)?.[0]}`)
  assert(text.includes('立信办公用品有限公司'), '待准入供应商缺失')
})

await test('C05', '供应商详情抽屉', async () => {
  await click('重置')
  await page.waitForTimeout(800)
  await click('详情')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('供应商全称') || text.includes('统一社会信用代码'), '详情未展示工商信息')
  assert(text.includes('SUP-2026-0001'), '详情未展示供应商编码')
  await page.getByRole('button', { name: '供应商档案', exact: true }).first().click()
  await page.waitForTimeout(1200)
})

await test('C06', '新建供应商必填校验', async () => {
  await go('http://localhost:5173/apps/scm?tab=supplier&sub=list', 3500)
  await click('新建供应商')
  await click('保存草稿')
  await page.waitForTimeout(800)
  const text = await bodyText()
  assert(text.includes('请填写') || text.includes('请选择'), '缺少必填校验提示')
  assert(text.includes('保存草稿'), '校验失败后弹窗不应关闭')
  await click('取消', true)
})

await test('C07', '新建供应商提交与列表一致性', async () => {
  await go('http://localhost:5173/apps/scm?tab=supplier&sub=list', 3500)
  await click('新建供应商')
  await page.getByPlaceholder('与营业执照一致').fill('QA测试供应商')
  await page.getByPlaceholder('18 位统一社会信用代码').fill('91310000QA0000001X')
  await page.getByPlaceholder('省 / 市 / 区 / 详细地址').fill('上海市浦东新区测试路 1 号')
  const dialog = page.locator('[role=dialog]')
  await dialog.getByLabel('联系人').first().fill('测试联系人')
  await dialog.getByLabel('联系电话').first().fill('13900000002')
  await click('保存草稿')
  await page.waitForTimeout(1800)
  assert(await has('已保存为草稿'), '缺少保存成功提示')
  await go(`http://localhost:5173/apps/scm?tab=supplier&sub=list&r=${Date.now()}`, 4000)
  const kw2 = page.getByPlaceholder('供应商编码 / 名称 / 联系人 / 税号')
  await kw2.fill('QA测试供应商')
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('QA测试供应商'), '列表未出现新建供应商')
  assert(text.includes('共 1 条'), '新建供应商检索数量异常')
})

await test('C08', '供应商准入审核', async () => {
  await go('http://localhost:5173/apps/scm?tab=supplier&sub=review', 4000)
  assert(await has('立信办公用品有限公司'), '审核队列缺少待审供应商')
  await page.locator('table tbody tr', { hasText: '立信办公用品有限公司' })
    .getByRole('button', { name: '办理审核' }).first().click()
  await page.waitForTimeout(1500)
  assert(await has('通过准入'), '审核弹窗未打开')
  await page.getByPlaceholder('说明资质核验、现场审核与准入结论').fill('资质核验通过，现场审核无异常，同意准入')
  await page.getByRole('button', { name: '通过准入', exact: true }).last().click()
  await page.waitForTimeout(2000)
  assert(await has('准入审核结果已保存'), '缺少审核保存提示')
  await page.reload({ waitUntil: 'domcontentloaded' })
  await page.waitForTimeout(2500)
  assert(!(await has('立信办公用品有限公司')), '审核通过后仍在待审队列')
})

await test('C09', '采购请购单列表与筛选', async () => {
  await go('http://localhost:5173/apps/scm?tab=purchase&sub=requisitions', 4000)
  await page.locator('.scm-nav-module', { hasText: '采购管理' }).click()
  await page.waitForTimeout(800)
  await page.getByRole('button', { name: '请购单', exact: true }).first().click()
  await page.waitForTimeout(1800)
  const text = await bodyText()
  for (const h of ['请购单', '部门 / 申请人', '需求日期', '优先级', '预算金额', '状态', '审批', '操作']) {
    assert(text.includes(h), `请购单缺少列头 ${h}`)
  }
  assert(text.includes('PR-202612-0002'), '缺少种子请购单')
})

await test('C10', '新建请购单校验与提交', async () => {
  await go('http://localhost:5173/apps/scm?tab=purchase&sub=requisitions', 4000)
  await click('新建请购单')
  await click('保存请购单')
  await page.waitForTimeout(900)
  assert(await has('请填写请购用途'), '缺少用途必填提示')
  await page.getByPlaceholder('如 Q1 产线扩产备料').fill('QA 联调测试请购')
  const mat = page.getByLabel('选择物料')
  const options = await mat.locator('option').count()
  assert(options > 1, '物料下拉无可用选项')
  await mat.selectOption({ index: 1 })
  await click('保存请购单')
  await page.waitForTimeout(1800)
  const text = await bodyText()
  assert(text.includes('已保存为草稿'), '请购单未保存成功')
  await page.reload({ waitUntil: 'domcontentloaded' })
  await page.waitForTimeout(2500)
  assert(await has('QA 联调测试请购'), '列表未出现新请购单')
})

await test('C11', '采购订单列表与详情', async () => {
  await go('http://localhost:5173/apps/scm?tab=purchase&sub=orders', 4000)
  await page.getByRole('button', { name: '采购订单', exact: true }).first().click()
  await page.waitForTimeout(1800)
  const text = await bodyText()
  assert(text.includes('订单号') || text.includes('采购订单'), '订单列表未加载')
  const detail = page.getByRole('button', { name: '详情', exact: true })
  if (await detail.count()) {
    await detail.first().click()
    await page.waitForTimeout(1200)
    assert(await has('明细') || await has('订单'), '订单详情未打开')
    await closeDialog()
  }
})

await test('C12', '库存物料档案搜索', async () => {
  await go('http://localhost:5173/apps/scm?tab=inventory&sub=materials', 4000)
  await page.locator('.scm-nav-module', { hasText: '库存与仓储' }).click()
  await page.waitForTimeout(700)
  await page.getByRole('button', { name: '物料档案', exact: true }).first().click()
  await page.waitForTimeout(1800)
  const text = await bodyText()
  assert(text.includes('物料') && (text.includes('安全库存') || text.includes('库存')), '物料档案未加载')
  const kw = page.getByPlaceholder(/物料|编码|名称/)
  if (await kw.count()) {
    await kw.first().fill('钢')
    await click('查询')
    await page.waitForTimeout(1000)
  }
  assert(!(await has('加载失败')), '物料档案加载失败')
})

await test('C13', '物流与补货页签装载', async () => {
  await go('http://localhost:5173/apps/scm?tab=logistics&sub=carriers', 4000)
  await page.locator('.scm-nav-module', { hasText: '物流与运输' }).click()
  await page.waitForTimeout(1200)
  assert(await has('承运商与线路'), '物流模块未装载')
  await page.locator('.scm-nav-module', { hasText: '需求计划与补货' }).click()
  await page.waitForTimeout(1200)
  assert(await has('需求预测与准确率'), '补货模块未装载')
  assert(!(await has('加载失败')), '物流/补货数据加载失败')
})

await test('C14', '无权限账号访问供应链', async () => {
  await loginAs('zhangsan')
  await go('http://localhost:5173/apps/scm', 3500)
  assert(await has('无供应链微应用访问权限'), '未展示无权限提示')
  assert(await has('scm:supplier:read'), '未提示所需权限点')
})

// ============ D. CRM ============
await test('D01', '客户 360 客户列表', async () => {
  await loginAs('tenantadmin')
  await go('http://localhost:5173/apps/crm?tab=account&sub=list', 4500)
  assert(await has('CUSTOMER 360'), '未进入客户 360')
  assert(await has('第 1-4 条 / 共 4 条'), '客户列表数量不符')
})

await test('D02', '客户搜索刷新', async () => {
  await page.getByPlaceholder('客户名称 / 编码 / 负责人 / 联系人').fill('华东')
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('第 1-1 条 / 共 1 条'), `客户搜索未收敛：${text.match(/共 \d+ 条/)?.[0]}`)
  assert(text.includes('华东智造集团有限公司'), '搜索结果缺少华东智造')
})

await test('D03', '客户 360 详情聚合', async () => {
  await click('360 视图')
  await page.waitForTimeout(1500)
  const text = await bodyText()
  assert(text.includes('客户 360') || text.includes('360'), '详情未打开')
  assert(text.includes('联系人') || text.includes('商机') || text.includes('合同'), '缺少聚合信息')
  await closeDialog()
})

await test('D04', '新建客户校验与提交', async () => {
  await click('重置')
  await page.waitForTimeout(800)
  await click('+ 新建客户')
  await page.waitForTimeout(600)
  const submit = page.getByRole('button', { name: '创建客户', exact: true })
  assert(await submit.isDisabled(), '空表单时创建按钮应禁用')
  await page.getByLabel(/客户名称/).fill('QA测试客户')
  await click('创建客户')
  await page.waitForTimeout(1800)
  assert(await has('已创建'), '缺少创建成功提示')
  await go('http://localhost:5173/apps/crm?tab=account&sub=list', 3500)
  await page.getByPlaceholder('客户名称 / 编码 / 负责人 / 联系人').fill('QA测试客户')
  await click('查询')
  await page.waitForTimeout(1000)
  assert(await has('QA测试客户'), '列表未出现新建客户')
})

await test('D05', '线索池与商机看板', async () => {
  await page.locator('.crm-nav-module', { hasText: '线索与商机' }).click().catch(async () => {
    await go('http://localhost:5173/apps/crm?tab=lead&sub=leads', 3500)
  })
  await page.waitForTimeout(1500)
  assert(await has('线索池') || await has('线索'), '线索模块未加载')
  assert(!(await has('加载失败')), '线索数据加载失败')
})

await test('D06', '报价单与销售合同列表', async () => {
  await go('http://localhost:5173/apps/crm?tab=quote&sub=quotes', 4000)
  const text = await bodyText()
  assert(text.includes('报价单'), '报价单页签缺失')
  assert(!text.includes('加载失败'), '报价数据加载失败')
  await page.getByRole('button', { name: '销售合同', exact: true }).first().click()
  await page.waitForTimeout(1500)
  assert(await has('销售合同'), '销售合同页签未加载')
})

await test('D07', '无权限账号访问客户域', async () => {
  await loginAs('zhangsan')
  await go('http://localhost:5173/apps/crm', 3500)
  const text = await bodyText()
  assert(text.includes('无') && text.includes('权限'), '未展示客户域无权限提示')
})

// ============ E. PM ============
await test('E01', '项目台账默认页', async () => {
  await loginAs('tenantadmin')
  await go('http://localhost:5173/apps/pm?tab=project&sub=list', 4500)
  assert(await has('INITIATION & PLANNING'), '未进入立项与计划')
  assert(await has('第 1-4 条 / 共 4 条'), '项目列表数量不符')
})

await test('E02', '项目搜索', async () => {
  await page.getByPlaceholder('项目名称 / 编号 / 客户 / 负责人').fill('华东')
  await click('查询')
  await page.waitForTimeout(1000)
  const text = await bodyText()
  assert(text.includes('第 1-1 条 / 共 1 条'), `项目搜索未收敛：${text.match(/共 \d+ 条/)?.[0]}`)
  assert(text.includes('华东智造 MES 升级实施项目'), '搜索结果缺少目标项目')
})

await test('E03', '新建项目校验与提交', async () => {
  await go('http://localhost:5173/apps/pm?tab=project&sub=list', 4000)
  await click('重置')
  await page.waitForTimeout(600)
  await click('+ 新建项目')
  await click('保存草稿')
  await page.waitForTimeout(800)
  assert(await has('项目名称不能为空'), '缺少项目名称必填校验')
  await page.getByLabel(/项目名称/).fill('QA测试项目')
  await click('保存草稿')
  await page.waitForTimeout(1800)
  assert(await has('已创建'), '项目创建成功提示缺失')
  await go('http://localhost:5173/apps/pm?tab=project&sub=list', 3500)
  await page.getByPlaceholder('项目名称 / 编号 / 客户 / 负责人').fill('QA测试项目')
  await click('查询')
  await page.waitForTimeout(1000)
  assert(await has('QA测试项目'), '列表未出现新建项目')
})

await test('E04', '立项审批通过', async () => {
  await go('http://localhost:5173/apps/pm?tab=project&sub=list', 4000)
  await click('重置')
  await page.waitForTimeout(800)
  await page.getByRole('button', { name: '审批', exact: true }).first().click()
  await page.waitForTimeout(1200)
  assert(await has('立项审批'), '审批弹窗未打开')
  await page.getByRole('button', { name: '通过审批', exact: true }).click()
  await page.waitForTimeout(2000)
  assert(await has('立项审批已通过'), '审批结果提示缺失')
})

await test('E05', '任务看板与工时页签', async () => {
  await page.locator('.pm-nav-module', { hasText: '执行与工时' }).click().catch(async () => {
    await go('http://localhost:5173/apps/pm?tab=execution&sub=board', 3500)
  })
  await page.waitForTimeout(1500)
  assert(await has('任务看板') || await has('任务'), '任务看板未加载')
  await page.getByRole('button', { name: '工时填报与审批', exact: true }).first().click().catch(async () => {
    await go('http://localhost:5173/apps/pm?tab=execution&sub=timesheet', 3500)
  })
  await page.waitForTimeout(1500)
  assert(!(await has('加载失败')), '工时数据加载失败')
})

await test('E06', '成本与收入页签', async () => {
  await go('http://localhost:5173/apps/pm?tab=finance&sub=cost', 4000)
  assert(await has('成本归集') || await has('成本'), '成本归集未加载')
  assert(!(await has('加载失败')), '成本数据加载失败')
  await page.getByRole('button', { name: '项目损益', exact: true }).first().click().catch(async () => {
    await go('http://localhost:5173/apps/pm?tab=finance&sub=profit', 3500)
  })
  await page.waitForTimeout(1500)
  assert(!(await has('加载失败')), '损益数据加载失败')
})

await browser.close()

const summary = {
  generatedAt: new Date().toISOString(),
  baseCommit: '82a0603',
  total: results.length,
  pass: results.filter(r => r.status === 'PASS').length,
  fail: results.filter(r => r.status === 'FAIL').length,
  jsErrors,
  results
}
fs.writeFileSync(path.join(OUT, 'results.json'), JSON.stringify(summary, null, 2))
console.log(`\nTOTAL ${summary.total} PASS ${summary.pass} FAIL ${summary.fail}`)
console.log(JSON.stringify(results.filter(r => r.status === 'FAIL'), null, 2))
