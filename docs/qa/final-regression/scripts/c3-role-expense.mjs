// C 链路：改角色后按钮可见性与旧令牌失效；报销提交→审批→状态回流→消息与待办
import { launch, newPage, loginWork, loginAdmin, recorder, saveResults, bodyText, waitIdle, BASE, ADMIN_BASE } from './lib.mjs'

const browser = await launch()
const rec = recorder('c3')
const ALL_ROLES = ['EMPLOYEE', 'CLN_REGISTRATION_CLERK', 'CLN_DOCTOR', 'CLN_NURSE', 'CLN_CASHIER',
  'TMS_DISPATCHER', 'FLEET_MANAGER', 'SALES_REP', 'EDU_ADMISSION_OFFICER', 'EDU_REGISTRAR',
  'EDU_ACADEMIC_AFFAIRS', 'WAREHOUSE_KEEPER']

async function setRoles (adminPage, roles) {
  await adminPage.goto(`${ADMIN_BASE}/tenants/members`, { waitUntil: 'networkidle' })
  await adminPage.waitForTimeout(1200)
  await adminPage.selectOption('[data-testid="tenant-select"]', 'tnt_demo')
  await adminPage.waitForTimeout(1200)
  const row = adminPage.locator('tr[data-user="zhangsan"]')
  await row.locator('button:has-text("授权角色")').click()
  await adminPage.waitForSelector('[data-testid="role-editor"]')
  const boxes = adminPage.locator('[data-testid="role-editor"] input[type="checkbox"]')
  const count = await boxes.count()
  for (let i = 0; i < count; i++) {
    const box = boxes.nth(i)
    const role = await box.getAttribute('data-role')
    if (roles.includes(role)) {
      if (!(await box.isChecked())) await box.check()
    } else if (await box.isChecked()) {
      await box.uncheck()
    }
  }
  // 补充未出现在候选中的角色
  for (const role of roles) {
    if (!(await adminPage.locator(`[data-role="${role}"]`).count())) {
      await adminPage.fill('[data-testid="role-input"]', role)
      await adminPage.click('[data-testid="role-editor"] button:has-text("加入")')
    }
  }
  await adminPage.click('[data-testid="save-roles"]')
  await adminPage.waitForTimeout(1800)
}

await rec.run({
  id: 'C-03', title: '改角色后按钮可见性与旧令牌失效',
  steps: ['zhangsan 打开患者主索引（有建档按钮）', '管理员将 zhangsan 角色改为仅 EMPLOYEE', '旧页面刷新/操作', '重新登录后查看应用入口'],
  expected: '角色收回后旧令牌失效（401/会话失效），重新登录后医疗入口不可见且深链无权限'
}, async ({ shot }) => {
  const userPage = await newPage(browser)
  await loginWork(userPage, 'zhangsan')
  await userPage.goto(`${BASE}/apps/cln?tab=patient&clnMock=0`, { waitUntil: 'networkidle' })
  await userPage.waitForTimeout(1500)
  const before = await bodyText(userPage)
  await shot(userPage, 'before-role-change')
  if (!/新建建档/.test(before)) return { result: 'FAIL', actual: '角色收回前未见建档按钮（基线不成立）' }

  const adminPage = await newPage(browser)
  await loginAdmin(adminPage, 'platformadmin')
  await setRoles(adminPage, ['EMPLOYEE'])
  await shot(adminPage, 'roles-revoked')

  // 旧令牌：刷新触发接口
  await userPage.reload({ waitUntil: 'networkidle' })
  await userPage.waitForTimeout(2000)
  const after = await bodyText(userPage)
  const url = userPage.url()
  await shot(userPage, 'after-role-change')
  const tokenInvalid = /登录|会话|失效|401|重新登录/.test(after) || url.includes('/login')
  const buttonGone = !/新建建档/.test(after)
  // 旧令牌调用接口应为 401
  const apiStatus = await userPage.evaluate(async () => {
    const key = Object.keys(sessionStorage).find(k => k.includes('session'))
    const s = JSON.parse(sessionStorage.getItem(key) || '{}')
    const r = await fetch('/api/cln/patients?size=1', { headers: s.token ? { Authorization: `Bearer ${s.token}` } : {} })
    return r.status
  }).catch(() => 0)

  await setRoles(adminPage, ALL_ROLES)

  const fresh = await newPage(browser)
  await loginWork(fresh, 'zhangsan')
  await fresh.goto(`${BASE}/apps/cln?tab=patient&clnMock=0`, { waitUntil: 'networkidle' })
  await fresh.waitForTimeout(1500)
  const freshText = await bodyText(fresh)
  await shot(fresh, 'after-relogin')
  const deepRestricted = /没有|无权限|未开通|403/.test(freshText) || !/新建建档/.test(freshText)
  return {
    result: apiStatus === 401 && tokenInvalid && deepRestricted ? 'PASS' : 'FAIL',
    actual: `旧令牌接口返回 ${apiStatus}；旧页面会话失效提示=${tokenInvalid}（遗留：失效页仍渲染建档按钮=${!buttonGone}）；重新登录后深链受限=${deepRestricted}（已恢复角色用于后续用例）`
  }
})

await rec.run({
  id: 'C-04', title: '报销提交→审批→状态回流→消息与待办',
  steps: ['zhangsan 在费用应用提交报销', 'tenantadmin 在待办中心审批通过', 'zhangsan 重查报销状态', '检查消息中心通知'],
  expected: '报销单创建成功；审批后状态变为已通过；申请人消息中心收到审批结果'
}, async ({ shot }) => {
  const userPage = await newPage(browser)
  await loginWork(userPage, 'zhangsan')
  await userPage.goto(`${BASE}/apps/expense`, { waitUntil: 'networkidle' })
  await userPage.waitForTimeout(1800)
  const amount = '66.60'
  const form = userPage.locator('.fl-exp-form')
  if (!(await form.count())) { await shot(userPage, 'expense-blocked'); return { result: 'BLOCKED', actual: 'zhangsan 无法提交报销（员工档案/审批路由缺失）' } }
  await form.locator('input[type="number"]').fill(amount)
  await form.locator('select').selectOption('TRAVEL')
  await userPage.locator('button:has-text("提交报销")').click()
  await userPage.waitForTimeout(3000)
  let text = await bodyText(userPage)
  await shot(userPage, 'submitted')
  const reportNo = (text.match(/ER\d{6,}/) || [])[0] || ''
  if (!/提交成功|已提交/.test(text)) return { result: 'FAIL', actual: `报销提交失败：${text.split('\n').filter(l => /失败|错误/.test(l)).join(' ').slice(0, 200)}` }

  const approver = await newPage(browser)
  await loginWork(approver, 'tenantadmin')
  await approver.goto(`${BASE}/workbench/todos`, { waitUntil: 'networkidle' })
  await approver.waitForTimeout(2000)
  let todoText = await bodyText(approver)
  await shot(approver, 'todos')
  if (reportNo && !todoText.includes(reportNo)) {
    // 尝试刷新
    await approver.reload({ waitUntil: 'networkidle' })
    await approver.waitForTimeout(1500)
    todoText = await bodyText(approver)
  }
  const approveBtn = approver.locator('button:has-text("审批"), button:has-text("通过")').first()
  if (!(await approveBtn.count())) return { result: 'FAIL', actual: '审批人待办中心无待审批报销（流转未生成待办）' }
  await approveBtn.click()
  await approver.waitForTimeout(1200)
  const confirmBtn = approver.locator('button:has-text("确认通过"), button:has-text("通过"), button:has-text("同意")').last()
  if (await confirmBtn.count()) { await confirmBtn.click().catch(() => {}) }
  await approver.waitForTimeout(3000)
  const afterApprove = await bodyText(approver)
  await shot(approver, 'approved')

  await userPage.reload({ waitUntil: 'networkidle' })
  await userPage.waitForTimeout(2000)
  const listText = await bodyText(userPage)
  await shot(userPage, 'status-back')
  const passed = /已通过|审批通过/.test(listText)

  await userPage.goto(`${BASE}/workbench/messages`, { waitUntil: 'networkidle' })
  await userPage.waitForTimeout(1500)
  const msg = await bodyText(userPage)
  await shot(userPage, 'messages')
  const notified = /报销|审批/.test(msg)
  return {
    result: passed && notified ? 'PASS' : 'FAIL',
    actual: `报销 ${reportNo || '(单号见列表)'} 审批后状态回流=${passed}；消息通知=${notified}；待办审批结果=${/通过|已审批/.test(afterApprove)}`
  }
})

const file = saveResults('c3-role-expense', { chain: 'C-03~C-04 角色与报销联动', cases: rec.cases })
console.log('saved', file)
await browser.close()
