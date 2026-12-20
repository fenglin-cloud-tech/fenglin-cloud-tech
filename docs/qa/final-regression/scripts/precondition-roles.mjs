// 前置：管理端为 zhangsan 授予医疗/物流/零售/教育行业角色（真实页面勾选）
import { createRequire } from 'node:module'
import fs from 'node:fs'
const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
const { chromium } = require('playwright')

const BASE = 'http://localhost:5174'
const OUT = new URL('../screenshots/', import.meta.url).pathname
fs.mkdirSync(OUT, { recursive: true })
const ROLES = process.env.FL_ROLES
  ? process.env.FL_ROLES.split(',')
  : ['EMPLOYEE', 'CLN_REGISTRATION_CLERK', 'CLN_DOCTOR', 'CLN_NURSE', 'CLN_CASHIER',
      'TMS_DISPATCHER', 'FLEET_MANAGER', 'SALES_REP',
      'EDU_ADMISSION_OFFICER', 'EDU_REGISTRAR', 'EDU_ACADEMIC_AFFAIRS']

const browser = await chromium.launch({ executablePath: '/opt/google/chrome/chrome', args: ['--no-sandbox', '--disable-dev-shm-usage'] })
const ctx = await browser.newContext({ viewport: { width: 1500, height: 1000 }, locale: 'zh-CN' })
const page = await ctx.newPage()
page.on('pageerror', e => console.log('[pageerror]', e.message.slice(0, 200)))
page.on('console', m => { if (m.type() === 'error') console.log('[console]', m.text().slice(0, 160)) })

await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[autocomplete="username"]', 'platformadmin')
await page.fill('input[autocomplete="current-password"]', process.env.FL_PASS || '')
await page.click('button:has-text("登录管理端")')
await page.waitForURL(u => !u.pathname.includes('/login'), { timeout: 20000 })

await page.goto(`${BASE}/tenants/members`, { waitUntil: 'networkidle' })
await page.waitForTimeout(1200)
await page.selectOption('[data-testid="tenant-select"]', 'tnt_demo')
await page.waitForTimeout(1200)
await page.screenshot({ path: `${OUT}/pre-roles-before.png`, fullPage: true })
const row = page.locator('tr[data-user="zhangsan"]')
console.log('zhangsan 行:', (await row.innerText()).replace(/\n/g, ' '))
await row.locator('button:has-text("授权角色")').click()
await page.waitForSelector('[data-testid="role-editor"]')
const available = await page.locator('[data-testid="role-editor"] input[type="checkbox"]').evaluateAll(nodes => nodes.map(n => n.getAttribute('data-role')))
console.log('可用角色:', available.join(','))
for (const role of ROLES) {
  const box = page.locator(`[data-role="${role}"]`)
  if (!(await box.count())) {
    // 角色未在候选中：用输入框补充
    await page.fill('[data-testid="role-input"]', role)
    await page.click('[data-testid="role-editor"] button:has-text("加入")')
    continue
  }
  if (!(await box.isChecked())) { await box.check() }
}
await page.screenshot({ path: `${OUT}/pre-roles-editor.png`, fullPage: true })
await page.click('[data-testid="save-roles"]')
await page.waitForTimeout(1500)
const notices = await page.locator('.pill').allInnerTexts()
console.log('保存结果:', notices.filter(t => t.includes('已更新')).join(' | ') || (await page.locator('body').innerText()).slice(0, 300))
await page.screenshot({ path: `${OUT}/pre-roles-after.png`, fullPage: true })
console.log('保存后 zhangsan 行:', (await page.locator('tr[data-user="zhangsan"]').innerText()).replace(/\n/g, ' '))
await browser.close()
