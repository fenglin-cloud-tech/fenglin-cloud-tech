// 环境探查：真实 Chrome 登录用户端，输出工作台/应用中心首屏文本与截图
import { createRequire } from 'node:module'
import fs from 'node:fs'

const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
const { chromium } = require('playwright')

const BASE = process.env.FL_WEB || 'http://localhost:5173'
const OUT = new URL('../screenshots/', import.meta.url).pathname
fs.mkdirSync(OUT, { recursive: true })

const USER = process.env.FL_USER || 'tenantadmin'
const PASS = process.env.FL_PASS || ''

const browser = await chromium.launch({
  executablePath: '/opt/google/chrome/chrome',
  args: ['--no-sandbox', '--disable-dev-shm-usage']
})
const context = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
const page = await context.newPage()
page.on('console', msg => {
  if (msg.type() === 'error') console.log('[console.error]', msg.text().slice(0, 300))
})
page.on('pageerror', err => console.log('[pageerror]', err.message.slice(0, 300)))

await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[autocomplete="username"]', USER)
await page.fill('input[autocomplete="current-password"]', PASS)
await page.click('button:has-text("登录")')
await page.waitForURL('**/tenants', { timeout: 15000 })
await page.screenshot({ path: `${OUT}/probe-01-tenants.png`, fullPage: true })
console.log('TENANTS TEXT:', (await page.locator('body').innerText()).slice(0, 800))

const cards = page.locator('.tenant-card')
const count = await cards.count()
for (let i = 0; i < count; i++) {
  const text = await cards.nth(i).innerText()
  if (text.includes('示范集团')) {
    await cards.nth(i).click()
    break
  }
}
await page.waitForURL('**/workbench', { timeout: 20000 })
await page.waitForLoadState('networkidle')
await page.screenshot({ path: `${OUT}/probe-02-workbench.png`, fullPage: true })
console.log('WORKBENCH TEXT:', (await page.locator('body').innerText()).slice(0, 1500))

await page.goto(`${BASE}/workbench/apps`, { waitUntil: 'networkidle' })
await page.waitForTimeout(800)
await page.screenshot({ path: `${OUT}/probe-03-apps.png`, fullPage: true })
console.log('APPS TEXT:', (await page.locator('body').innerText()).slice(0, 2000))

await browser.close()
