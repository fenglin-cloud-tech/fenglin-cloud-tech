// 页面结构探查：登录后打开指定 URL，输出按钮/输入框/表头等交互元素
import { createRequire } from 'node:module'
const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
const { chromium } = require('playwright')

const url = process.argv[2]
const user = process.env.FL_USER || 'zhangsan'
const pass = process.env.FL_PASS || ''
const browser = await chromium.launch({ executablePath: '/opt/google/chrome/chrome', args: ['--no-sandbox', '--disable-dev-shm-usage'] })
const ctx = await browser.newContext({ viewport: { width: 1500, height: 1000 }, locale: 'zh-CN' })
const page = await ctx.newPage()
page.on('pageerror', e => console.log('[pageerror]', e.message.slice(0, 200)))

await page.goto('http://localhost:5173/login', { waitUntil: 'networkidle' })
await page.fill('input[autocomplete="username"]', user)
await page.fill('input[autocomplete="current-password"]', pass)
await page.click('button:has-text("登录")')
await page.waitForURL('**/tenants')
await page.locator('.tenant-card', { hasText: '示范集团' }).click()
await page.waitForURL('**/workbench')
await page.goto(`http://localhost:5173${url}`, { waitUntil: 'networkidle' })
await page.waitForTimeout(2500)

const buttons = await page.locator('button:visible').evaluateAll(ns => ns.map(n => n.innerText.trim()).filter(Boolean))
const inputs = await page.locator('input:visible, select:visible, textarea:visible').evaluateAll(ns => ns.map(n => ({
  tag: n.tagName.toLowerCase(), type: n.type || '', label: n.closest('label')?.innerText?.trim().slice(0, 40) || '',
  placeholder: n.placeholder || '', name: n.name || '', value: n.value?.slice(0, 40) || '',
  options: n.tagName === 'SELECT' ? [...n.options].map(o => o.text.trim()).slice(0, 12) : undefined
})))
const ths = await page.locator('th:visible').evaluateAll(ns => ns.map(n => n.innerText.trim()))
console.log('BUTTONS:', JSON.stringify(buttons))
console.log('INPUTS:', JSON.stringify(inputs, null, 1))
console.log('TH:', JSON.stringify(ths))
console.log('TEXT:', (await page.locator('body').innerText()).replace(/\n{2,}/g, '\n').slice(0, 2500))
await page.screenshot({ path: '/tmp/dom-dump.png', fullPage: true })
await browser.close()
