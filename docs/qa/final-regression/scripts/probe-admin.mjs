// 管理端探查：登录并逐页截图，输出首屏文本，定位阻断性问题
import { createRequire } from 'node:module'
import fs from 'node:fs'

const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
const { chromium } = require('playwright')

const BASE = process.env.FL_ADMIN || 'http://localhost:5174'
const OUT = new URL('../screenshots/', import.meta.url).pathname
fs.mkdirSync(OUT, { recursive: true })
const USER = process.env.FL_USER || 'platformadmin'
const PASS = process.env.FL_PASS || ''

const browser = await chromium.launch({
  executablePath: '/opt/google/chrome/chrome',
  args: ['--no-sandbox', '--disable-dev-shm-usage']
})
const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
const page = await context.newPage()
const errors = []
page.on('console', msg => { if (msg.type() === 'error') errors.push(`[console] ${msg.text().slice(0, 200)}`) })
page.on('pageerror', err => errors.push(`[pageerror] ${err.message.slice(0, 400)}`))

await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[autocomplete="username"]', USER)
await page.fill('input[autocomplete="current-password"]', PASS)
await page.click('button:has-text("登录管理端")')
await page.waitForURL(u => !u.pathname.includes('/login'), { timeout: 20000 })
await page.waitForLoadState('networkidle')
await page.screenshot({ path: `${OUT}/probe-admin-01-dashboard.png`, fullPage: true })
console.log('DASHBOARD:', (await page.locator('body').innerText()).slice(0, 700))

const pages = [
  ['/billing/plans', 'billing-plans'],
  ['/billing/subscriptions', 'billing-subscriptions'],
  ['/console/users', 'console-users'],
  ['/console/security', 'console-security'],
  ['/ecosystem/connectors', 'connectors'],
  ['/ecosystem/suite-factory', 'suite-factory'],
  ['/console/audit', 'console-audit'],
  ['/tenant-suites', 'tenant-suites'],
  ['/tenants/provision', 'provision']
]
for (const [path, name] of pages) {
  errors.length = 0
  await page.goto(`${BASE}${path}`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1200)
  await page.screenshot({ path: `${OUT}/probe-admin-${name}.png`, fullPage: true })
  const text = (await page.locator('body').innerText()).replace(/\n{2,}/g, '\n').slice(0, 900)
  console.log(`\n=== ${path} ===\n${text}\nERRORS: ${errors.slice(0, 4).join(' | ') || 'none'}`)
}

await browser.close()
