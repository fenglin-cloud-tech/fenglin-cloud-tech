// A 链路（用户端）物流 TMS：主数据（车辆建档）、建单（草稿→提交→确认）、派车
import { launch, newPage, loginWork, recorder, saveResults, bodyText, waitIdle, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
const rec = recorder('a5')
let gapMeta = false
// 车辆主数据写权限仅平台管理员具备，使用独立会话完成
const opsPage = await newPage(browser)
const ts = Date.now()
const suffix = String(ts).slice(-6)
const state = {}

await rec.run({
  id: 'A-20', title: 'TMS：车辆主数据建档',
  steps: ['进入 /apps/tms?tab=fleet', '点击车辆建档', '填写车牌/车型/载重', '保存车辆'],
  expected: '车辆建档成功并出现在车辆列表'
}, async ({ shot }) => {
  await loginWork(page, 'zhangsan')
  await loginWork(opsPage, 'platformadmin')
  await opsPage.goto(`${BASE}/apps/tms?tab=dispatch&tmsMock=0`, { waitUntil: 'networkidle' })
  await opsPage.waitForTimeout(2000)
  await opsPage.locator('button', { hasText: '车辆与班次' }).first().click()
  await opsPage.waitForTimeout(1500)
  const btn = opsPage.locator('button:has-text("车辆建档")').first()
  if (!(await btn.count())) { await shot(opsPage, 'tms-no-vehicle-btn'); return { result: 'FAIL', actual: '无“车辆建档”按钮（权限或页面异常）' } }
  await btn.click()
  await opsPage.waitForTimeout(900)
  const plate = `沪A·Q${suffix.slice(-4)}`
  const dlg = opsPage.locator('[role="dialog"], .tms-modal').filter({ hasText: '车辆建档' }).first()
  const scope = (await dlg.count()) ? dlg : opsPage
  const nodeSelect = scope.locator('.tms-field', { hasText: '所属网点' }).locator('select').first()
  const nodeOpts = (await nodeSelect.count()) ? await nodeSelect.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean)) : []
  if (!nodeOpts.length) {
    await scope.locator('.tms-field', { hasText: '车牌号' }).locator('input').first().fill(plate)
    await opsPage.locator('button:has-text("保存车辆")').first().click()
    await opsPage.waitForTimeout(1500)
    await shot(opsPage, 'tms-vehicle-blocked')
    return { result: 'BLOCKED', actual: '车辆主数据依赖“所属网点”，真实态网点目录为空（0 网点），保存被拦截“请填写车牌号与所属网点”' }
  }
  await scope.locator('.tms-field', { hasText: '车牌号' }).locator('input').first().fill(plate)
  const weight = scope.locator('.tms-field', { hasText: '额定载重' }).locator('input').first()
  if (!(await weight.inputValue())) await weight.fill('12000')
  await scope.locator('button:has-text("保存车辆")').first().click()
  await opsPage.waitForTimeout(3000)
  const text = await bodyText(opsPage)
  await shot(opsPage, 'tms-vehicle')
  if (!text.includes(plate)) return { result: 'FAIL', actual: `保存后车辆列表未见 ${plate}：${text.split('\n').filter(l => /失败|错误|必填/.test(l)).join(' ').slice(0, 200)}` }
  state.vehicleNo = plate
  return { actual: `车辆 ${plate} 建档成功（平台管理员会话）` }
})

await rec.run({
  id: 'A-21', title: 'TMS：新建运输订单并确认建运单',
  steps: ['进入运输订单', '新建运输订单并填写收发地址/货物明细', '创建草稿订单', '提交', '选择承运商与线路确认订单并建运单'],
  expected: '订单草稿创建成功，提交并确认后生成运单号，状态为已确认/待调度'
}, async ({ shot }) => {
  // 前置：TMS 客户来自 CRM 客户档案，真实态先建一个客户
  await page.goto(`${BASE}/apps/crm?tab=accounts&crmMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2000)
  const createCustomer = page.locator('button:has-text("新建客户")').first()
  if (await createCustomer.count()) {
    await createCustomer.click()
    await page.waitForTimeout(800)
    await page.fill('input[aria-label="客户名称"]', `回归客户${suffix}`)
    const region = page.locator('input[aria-label="区域"]').first()
    if (await region.count()) await region.fill('华东 · 上海')
    await page.locator('button:has-text("创建客户")').first().click()
    await page.waitForTimeout(2500)
  }
  await page.goto(`${BASE}/apps/tms?tab=orders&tmsMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1500)
  await page.click('button:has-text("新建运输订单")')
  await page.waitForTimeout(1000)
  const dlg = page.locator('[role="dialog"], .tms-modal').filter({ hasText: '新建运输订单' }).first()
  const scope = (await dlg.count()) ? dlg : page
  // 必选：接单网点与客户
  for (const label of ['接单网点', '客户']) {
    const select = scope.locator('.tms-field', { hasText: label }).locator('select').first()
    if (!(await select.count())) continue
    let options = []
    for (let i = 0; i < 30; i++) {
      options = await select.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
      if (options.length) break
      await page.waitForTimeout(300)
    }
    if (options.length) await select.selectOption(options[0])
  }
  const networkSelect = scope.locator('.tms-field', { hasText: '接单网点' }).locator('select').first()
  const netOpts = (await networkSelect.count()) ? await networkSelect.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean)) : []
  if (!netOpts.length) {
    gapMeta = true
    await shot(page, 'meta-empty')
    return { result: 'BLOCKED', actual: '真实模式下新建运单弹窗“接单网点/客户/发货网点/收货网点”下拉为空（前端依赖的 /api/scm/tms/meta、/api/scm/tms/drivers 返回 404），提交被拦截“请选择接单网点与客户”' }
  }
  const setField = async (label, value) => {
    const input = scope.locator('.tms-field', { hasText: label }).locator('input').first()
    if (await input.count()) await input.fill(value)
  }
  await setField('地址', '上海市浦东新区回归路 1 号')
  await setField('城市', '上海')
  await setField('联系人', '回归联系人')
  await setField('电话', '13800000001')
  // 收货地址（第二组同名字段）
  const addrInputs = scope.locator('.tms-field', { hasText: '地址' }).locator('input')
  if (await addrInputs.count() > 1) await addrInputs.nth(1).fill('杭州市余杭区回归路 2 号')
  const cityInputs = scope.locator('.tms-field > span:text-is("城市")').locator('xpath=..').locator('input')
  if (await cityInputs.count() > 1) await cityInputs.nth(1).fill('杭州')
  const contactInputs = scope.locator('.tms-field > span:text-is("联系人")').locator('xpath=..').locator('input')
  if (await contactInputs.count() > 1) await contactInputs.nth(1).fill('收货联系人')
  const phoneInputs = scope.locator('.tms-field > span:text-is("电话")').locator('xpath=..').locator('input')
  if (await phoneInputs.count() > 1) await phoneInputs.nth(1).fill('13800000002')
  const matCode = scope.locator('input[aria-label="物料编码"]').first()
  if (await matCode.count() && !(await matCode.inputValue())) await matCode.fill(`MAT-${suffix}`)
  const matName = scope.locator('input[aria-label="物料名称"]').first()
  if (await matName.count() && !(await matName.inputValue())) await matName.fill('回归测试货物')
  const qty = scope.locator('input[aria-label="数量"]').first()
  if (await qty.count()) await qty.fill('10')
  const pkgs = scope.locator('input[aria-label="件数"]').first()
  if (await pkgs.count()) await pkgs.fill('2')
  await scope.locator('button:has-text("创建草稿订单")').first().click()
  await page.waitForTimeout(3000)
  let text = await bodyText(page)
  await shot(page, 'tms-order-created')
  const orderNo = (text.match(/TO\d{8,}|TMS\d{8,}|ORD\d{8,}/) || [])[0] || ''
  if (!/草稿|已创建|TO\d|TMS\d/.test(text)) return { result: 'FAIL', actual: `创建订单未成功：${text.slice(-300)}` }
  // 详情可能自动打开；否则打开首行详情
  let detail = page.locator('[role="dialog"], .tms-modal').filter({ hasText: '订单详情' }).first()
  if (!(await detail.count())) {
    const detailBtn = page.locator('button:has-text("详情")').first()
    if (await detailBtn.count()) { await detailBtn.click(); await page.waitForTimeout(1500) }
    detail = page.locator('[role="dialog"], .tms-modal').filter({ hasText: '订单' }).first()
  }
  const dscope = (await detail.count()) ? detail : page
  const submit = dscope.locator('button:text-is("提交")').first()
  if (await submit.count()) { await submit.click(); await page.waitForTimeout(2500) }
  text = await bodyText(page)
  const confirm = page.locator('button:has-text("确认并建计划")').first()
  if (!(await confirm.count())) { await shot(page, 'tms-no-confirm'); return { result: 'FAIL', actual: '订单详情无“确认并建计划”按钮' } }
  await confirm.click()
  await page.waitForTimeout(1200)
  const carrier = page.locator('.tms-field', { hasText: '承运商' }).locator('select').first()
  const carriers = await carrier.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
  if (!carriers.length) { await shot(page, 'tms-no-carrier'); return { result: 'FAIL', actual: '确认弹窗无可用承运商' } }
  await carrier.selectOption(carriers[0])
  await page.waitForTimeout(1200)
  const lane = page.locator('.tms-field', { hasText: '线路' }).locator('select').first()
  const lanes = await lane.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
  if (!lanes.length) { await shot(page, 'tms-no-lane'); return { result: 'FAIL', actual: '承运商无匹配线路，无法建运单' } }
  await lane.selectOption(lanes[0])
  await page.click('button:has-text("确认订单并建运单")')
  await page.waitForTimeout(3500)
  text = await bodyText(page)
  await shot(page, 'tms-order-confirmed')
  if (!/已确认|待调度|运单/.test(text)) return { result: 'FAIL', actual: `确认建运单后状态异常：${text.slice(-300)}` }
  state.orderNo = orderNo || (text.match(/TO\d{8,}|TMS\d{8,}|ORD\d{8,}/) || [])[0] || ''
  return { actual: `运输订单创建并确认，运单/订单 ${state.orderNo || '已生成'}，状态已确认` }
})

await rec.run({
  id: 'A-22', title: 'TMS：调度池生成派车单并指派车辆',
  steps: ['进入调度池', '勾选已确认订单', '生成派车单（选择车辆/司机）', '查看派车单'],
  expected: '派车单生成成功，状态为待出车/已派车，车辆与司机回写'
}, async ({ shot }) => {
  if (gapMeta) return { result: 'BLOCKED', actual: 'GAP-TMS-01：运单无法创建，派车链路缺少已确认订单' }
  await page.goto(`${BASE}/apps/tms?tab=pool&tmsMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2000)
  const checkboxes = page.locator('tbody input[type="checkbox"]')
  if (!(await checkboxes.count())) { await shot(page, 'tms-pool-empty'); return { result: 'FAIL', actual: '调度池无已确认订单' } }
  await checkboxes.first().check()
  await page.waitForTimeout(600)
  await page.click('button:has-text("生成派车单")')
  await page.waitForTimeout(1200)
  const dlg = page.locator('[role="dialog"], .tms-modal').filter({ hasText: '生成派车单' }).first()
  const scope = (await dlg.count()) ? dlg : page
  const vehicle = scope.locator('.tms-field', { hasText: '车辆' }).locator('select').first()
  const vehicles = await vehicle.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
  if (vehicles.length) await vehicle.selectOption(vehicles[0])
  const driver = scope.locator('.tms-field', { hasText: '司机' }).locator('select').first()
  const drivers = await driver.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
  if (drivers.length) await driver.selectOption(drivers[0])
  await page.locator('button:has-text("生成派车单")').last().click()
  await page.waitForTimeout(3500)
  let text = await bodyText(page)
  await shot(page, 'tms-dispatch')
  if (/生成失败|无可用|请选择/.test(text)) return { result: 'FAIL', actual: `派车单生成失败：${text.slice(-300)}` }
  if (!/派车单|待出车|已派车|已指派/.test(text)) return { result: 'FAIL', actual: '未见派车单生成结果' }
  const dispatchNo = (text.match(/DP\d{8,}|PD\d{8,}/) || [])[0] || ''
  return { actual: `派车单生成成功${dispatchNo ? `（${dispatchNo}）` : ''}，车辆/司机已选择` }
})

const file = saveResults('a5-tms', { chain: 'A-20~A-22 物流 TMS', cases: rec.cases })
console.log('saved', file)
await browser.close()
