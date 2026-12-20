// C 链路：订阅暂停/恢复对用户端权益生效；套件安装→卸载→重装后应用入口与深链同步
import { launch, newPage, loginWork, loginAdmin, recorder, saveResults, bodyText, BASE, ADMIN_BASE } from './lib.mjs'

const browser = await launch()
const rec = recorder('c5')
let adminPage = await newPage(browser)
let userPage = await newPage(browser)

async function userApps () {
  await userPage.goto(`${BASE}/workbench/apps`, { waitUntil: 'networkidle' })
  await userPage.waitForTimeout(1500)
  return bodyText(userPage)
}

await rec.run({
  id: 'C-05', title: '订阅暂停/恢复对用户端权益生效',
  steps: ['管理员在订阅页停用 demo 租户订阅', '用户端应用中心查看权益', '管理员恢复订阅', '用户端再次查看'],
  expected: '暂停后用户端提示订阅已停用/应用不可用；恢复后应用入口与已安装单元恢复'
}, async ({ shot }) => {
  await loginAdmin(adminPage, 'platformadmin')
  await adminPage.goto(`${ADMIN_BASE}/billing/subscriptions`, { waitUntil: 'networkidle' })
  await adminPage.waitForTimeout(1500)
  await adminPage.selectOption('#billing-tenant', 'tnt_demo')
  await adminPage.waitForTimeout(2000)
  const before = await bodyText(adminPage)
  if (!/ACTIVE/.test(before)) return { result: 'BLOCKED', actual: `demo 订阅状态不是 ACTIVE：${before.slice(0, 120)}` }
  const suspend = adminPage.locator('button:has-text("停用订阅")').first()
  if (!(await suspend.count())) return { result: 'FAIL', actual: '订阅页无“停用订阅”按钮' }
  await suspend.click()
  await adminPage.waitForTimeout(800)
  const reason = adminPage.locator('.field', { hasText: '原因' }).locator('input').last()
  if (await reason.count()) await reason.fill('QA 回归：验证暂停权益')
  await adminPage.locator('.action-panel button:has-text("确认执行")').first().click()
  await adminPage.waitForTimeout(3000)
  const suspended = await bodyText(adminPage)
  await shot(adminPage, 'suspended')
  if (!/SUSPENDED|已停用/.test(suspended)) return { result: 'FAIL', actual: '订阅停用未生效' }

  await loginWork(userPage, 'tenantadmin')
  const pausedText = await userApps()
  await shot(userPage, 'user-paused')
  const paused = /已停用|暂停|不可用|只读/.test(pausedText)

  // 恢复订阅
  await adminPage.reload({ waitUntil: 'networkidle' })
  await adminPage.waitForTimeout(1800)
  await adminPage.selectOption('#billing-tenant', 'tnt_demo')
  await adminPage.waitForTimeout(1500)
  const resume = adminPage.locator('button:has-text("恢复订阅")').first()
  if (!(await resume.count())) return { result: 'FAIL', actual: '停用后订阅页无“恢复订阅”按钮' }
  await resume.click()
  await adminPage.waitForTimeout(800)
  const reason2 = adminPage.locator('.field', { hasText: '原因' }).locator('input').last()
  if (await reason2.count()) await reason2.fill('QA 回归：恢复订阅')
  await adminPage.locator('.action-panel button:has-text("确认执行")').first().click()
  await adminPage.waitForTimeout(3000)
  const resumed = await bodyText(adminPage)
  await shot(adminPage, 'resumed')
  const restoredText = await userApps()
  await shot(userPage, 'user-resumed')
  const restored = /已安装 \d+ 个业务单元/.test(restoredText) && /丰麟云客户|丰麟云供应链/.test(restoredText)
  return {
    result: paused && /ACTIVE/.test(resumed) && restored ? 'PASS' : 'FAIL',
    actual: `暂停后用户端受限提示=${paused}；后台恢复为 ACTIVE=${/ACTIVE/.test(resumed)}；用户端应用恢复=${restored}`
  }
})

await rec.run({
  id: 'C-06', title: '安装/卸载/重装套件后应用入口与深链同步',
  steps: ['为 demo 租户安装制造套件', '用户端应用中心出现制造入口', '卸载套件', '用户端入口消失且深链受限', '重新安装套件', '入口恢复'],
  expected: '安装后入口出现；卸载后入口停用且深链无权限；重装后入口恢复'
}, async ({ shot }) => {
  await adminPage.context().close().catch(() => {})
  await userPage.context().close().catch(() => {})
  adminPage = await newPage(browser)
  userPage = await newPage(browser)
  const SUITE = 'manufacturing'
  const ENTRY = /丰麟云制造/
  await loginAdmin(adminPage, 'platformadmin')
  await adminPage.goto(`${ADMIN_BASE}/tenant-suites`, { waitUntil: 'networkidle' })
  await adminPage.waitForTimeout(1200)
  await adminPage.selectOption('select', 'tnt_demo')
  await adminPage.waitForTimeout(1500)

  const installSuite = async () => {
    await adminPage.click('button:has-text("安装套件")')
    await adminPage.waitForSelector('[data-testid="install-suite"]')
    await adminPage.selectOption('[data-testid="install-suite"]', SUITE)
    await adminPage.click('[data-testid="submit-install"]')
    await adminPage.waitForTimeout(1500)
    for (let i = 0; i < 40; i++) {
      await adminPage.waitForTimeout(1500)
      const t = await bodyText(adminPage)
      if (t.includes('FAILED')) return false
      const row = adminPage.locator('tbody tr', { hasText: SUITE }).first()
      if (await row.count() && /INSTALLED/.test(await row.innerText())) return true
      if (await adminPage.locator('button:has-text("安装套件")').count() === 0) break
    }
    return false
  }

  const alreadyRow = adminPage.locator('tbody tr', { hasText: SUITE }).first()
  const already = (await alreadyRow.count()) && /INSTALLED/.test(await alreadyRow.innerText())
  const okInstall = already || await installSuite()
  if (!okInstall) { await shot(adminPage, 'install-fail'); return { result: 'FAIL', actual: '制造套件安装未在 60 秒内完成' } }
  await loginWork(userPage, 'tenantadmin')
  let text = await userApps()
  await shot(userPage, 'installed')
  const entryAfterInstall = ENTRY.test(text)
  if (!entryAfterInstall) return { result: 'FAIL', actual: '安装后用户端应用中心未出现制造入口' }
  await userPage.goto(`${BASE}/apps/mom?tab=craft&momMock=0`, { waitUntil: 'networkidle' })
  await userPage.waitForTimeout(1500)
  const deepOk = !/未开通|无权限|403/.test(await bodyText(userPage))
  await shot(userPage, 'deep-installed')

  await adminPage.reload({ waitUntil: 'networkidle' })
  await adminPage.waitForTimeout(1500)
  const row = adminPage.locator('tbody tr', { hasText: SUITE }).first()
  await row.locator('button:has-text("卸载")').first().click()
  await adminPage.waitForTimeout(800)
  await adminPage.locator('label.check-line input[type="checkbox"]').check()
  await adminPage.locator('button:has-text("确认卸载")').click()
  await adminPage.waitForTimeout(2000)
  for (let i = 0; i < 30; i++) {
    await adminPage.waitForTimeout(1500)
    const t = await bodyText(adminPage)
    if (/已卸载|UNINSTALLED/.test(t)) break
  }
  const afterUninstall = await bodyText(adminPage)
  await shot(adminPage, 'uninstalled')
  const uninstalled = /已卸载|UNINSTALLED|重新安装/.test(afterUninstall)

  const userAfter = await userApps()
  await shot(userPage, 'uninstalled')
  const entryGone = !ENTRY.test(userAfter)
  await userPage.goto(`${BASE}/apps/mom?tab=craft&momMock=0`, { waitUntil: 'networkidle' })
  await userPage.waitForTimeout(1200)
  const deepBlocked = /未开通|无权限|403|停用/.test(await bodyText(userPage))
  await shot(userPage, 'deep-uninstalled')

  // 重新安装
  await adminPage.click('button:has-text("安装套件")')
  await adminPage.waitForSelector('[data-testid="install-suite"]')
  await adminPage.selectOption('[data-testid="install-suite"]', SUITE)
  await adminPage.click('[data-testid="submit-install"]')
  await adminPage.waitForTimeout(2000)
  let reinstalled = false
  for (let i = 0; i < 40; i++) {
    await adminPage.waitForTimeout(1500)
    const t = await bodyText(adminPage)
    if (t.includes('FAILED')) break
    if (/INSTALLED/.test(t) && !/已卸载|UNINSTALLED/.test(t)) { reinstalled = true; break }
  }
  const reRow = adminPage.locator('tbody tr', { hasText: SUITE }).first()
  if (await reRow.count() && /INSTALLED/.test(await reRow.innerText())) reinstalled = true
  await shot(adminPage, 'reinstalled')
  const userBack = await userApps()
  await shot(userPage, 'user-back')
  const entryBack = ENTRY.test(userBack)
  return {
    result: uninstalled && entryGone && deepBlocked && reinstalled && entryBack ? 'PASS' : 'FAIL',
    actual: `安装后入口=${entryAfterInstall}（深链可用=${deepOk}）；卸载完成=${uninstalled}，入口消失=${entryGone}，深链受限=${deepBlocked}；重装=${reinstalled}，入口恢复=${entryBack}`
  }
})

const file = saveResults('c5-suite-subscription', { chain: 'C-05~C-06 订阅与套件联动', cases: rec.cases })
console.log('saved', file)
await browser.close()
