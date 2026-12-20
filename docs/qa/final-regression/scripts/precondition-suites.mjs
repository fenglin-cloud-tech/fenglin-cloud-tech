// 前置：管理端为本租户安装行业套件（真实页面操作，套件安装是权益闸门的前置）
import { createRequire } from 'node:module'
import fs from 'node:fs'

const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
const { chromium } = require('playwright')

const BASE = 'http://localhost:5174'
const OUT = new URL('../screenshots/', import.meta.url).pathname
fs.mkdirSync(OUT, { recursive: true })
const SUITES = ['healthcare', 'logistics', 'retail-chain', 'education']

const browser = await chromium.launch({ executablePath: '/opt/google/chrome/chrome',
  args: ['--no-sandbox', '--disable-dev-shm-usage'] })
const ctx = await browser.newContext({ viewport: { width: 1500, height: 950 }, locale: 'zh-CN' })
const page = await ctx.newPage()
page.on('pageerror', e => console.log('[pageerror]', e.message.slice(0, 200)))
page.on('console', m => { if (m.type() === 'error') console.log('[console]', m.text().slice(0, 200)) })

await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
await page.fill('input[autocomplete="username"]', 'platformadmin')
await page.fill('input[autocomplete="current-password"]', process.env.FL_PASS || '')
await page.click('button:has-text("登录管理端")')
await page.waitForURL(u => !u.pathname.includes('/login'), { timeout: 20000 })

await page.goto(`${BASE}/tenant-suites`, { waitUntil: 'networkidle' })
await page.waitForTimeout(1000)
// 选择 tnt_demo
const tenantSelect = page.locator('select').first()
await tenantSelect.selectOption('tnt_demo')
await page.waitForTimeout(1500)
await page.screenshot({ path: `${OUT}/pre-suite-before.png`, fullPage: true })

for (const code of SUITES) {
  const already = (await page.locator('body').innerText()).includes(code)
  if (already) {
    console.log(`${code} 已存在安装记录，跳过`)
    continue
  }
  await page.click('button:has-text("安装套件")')
  await page.waitForSelector('[data-testid="install-suite"]', { timeout: 10000 })
  await page.selectOption('[data-testid="install-suite"]', code)
  await page.screenshot({ path: `${OUT}/pre-suite-dialog-${code}.png`, fullPage: true })
  await page.click('[data-testid="submit-install"]')
  await page.waitForTimeout(1200)
  const notice = await page.locator('.notice-box').allInnerTexts()
  console.log(`安装 ${code} 提交结果:`, notice.join(' | ').replace(/\n/g, ' '))
  // 轮询状态直到 INSTALLED / FAILED / 超时
  for (let i = 0; i < 40; i++) {
    await page.waitForTimeout(1500)
    const text = await page.locator('body').innerText()
    if (/FAILED/.test(text)) { console.log(`${code} 安装失败`); break }
    const row = page.locator('tbody tr', { hasText: code }).first()
    if (await row.count()) {
      const rowText = await row.innerText()
      if (rowText.includes('INSTALLED')) { console.log(`${code} 安装完成: ${rowText.replace(/\n/g, ' ').slice(0, 120)}`); break }
    }
  }
  await page.screenshot({ path: `${OUT}/pre-suite-after-${code}.png`, fullPage: true })
}
const body = await page.locator('body').innerText()
console.log('FINAL TABLE:\n' + body.split('\n').filter(l => /INSTALLED|FAILED|healthcare|logistics|retail|education/.test(l)).join('\n'))
await browser.close()
