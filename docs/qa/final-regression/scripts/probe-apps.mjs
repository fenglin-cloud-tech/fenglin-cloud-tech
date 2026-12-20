// 用户端应用中心与垂直应用装载探查（安装套件后）
import { createRequire } from 'node:module'
import fs from 'node:fs'
const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
const { chromium } = require('playwright')

const BASE = 'http://localhost:5173'
const OUT = new URL('../screenshots/', import.meta.url).pathname
fs.mkdirSync(OUT, { recursive: true })
const browser = await chromium.launch({ executablePath: '/opt/google/chrome/chrome', args: ['--no-sandbox', '--disable-dev-shm-usage'] })
const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, locale: 'zh-CN' })
const page = await ctx.newPage()
page.on('pageerror', e => console.log('[pageerror]', e.message.slice(0, 300)))
page.on('console', m => { if (m.type() === 'error') console.log('[console]', m.text().slice(0, 200)) })

await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[autocomplete="username"]', process.env.FL_USER || 'tenantadmin')
await page.fill('input[autocomplete="current-password"]', process.env.FL_PASS || '')
await page.click('button:has-text("登录")')
await page.waitForURL('**/tenants')
await page.locator('.tenant-card', { hasText: '示范集团' }).click()
await page.waitForURL('**/workbench')
await page.goto(`${BASE}/workbench/apps`, { waitUntil: 'networkidle' })
await page.waitForTimeout(1500)
await page.screenshot({ path: `${OUT}/probe-apps-after-suite.png`, fullPage: true })
const text = await page.locator('body').innerText()
console.log('SUBTITLE:', text.split('\n').find(l => l.includes('已订阅')) || '')
console.log('HAS CLN:', /医疗/.test(text), 'HAS TMS:', /物流|运输/.test(text), 'HAS POS:', /零售|POS|门店/.test(text), 'HAS EDU:', /教育/.test(text), 'HAS CRM:', /客户/.test(text), 'HAS SCM:', /供应链/.test(text))
console.log(text.slice(0, 1200))

for (const [url, name] of [['/apps/cln?tab=patient&clnMock=0', 'cln'], ['/apps/tms?tab=orders&tmsMock=0', 'tms'], ['/apps/pos?tab=workstation&posMock=0', 'pos'], ['/apps/edu?tab=student-roster&eduMock=0', 'edu']]) {
  await page.goto(`${BASE}${url}`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2500)
  await page.screenshot({ path: `${OUT}/probe-${name}.png`, fullPage: true })
  const body = await page.locator('body').innerText()
  console.log(`\n== ${name} ==\n`, body.replace(/\n{2,}/g, '\n').slice(0, 700))
}
await browser.close()
