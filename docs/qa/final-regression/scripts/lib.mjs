// 回归测试公共库：真实 Chrome（Playwright）驱动，所有结果落 JSON + 截图
import { createRequire } from 'node:module'
import fs from 'node:fs'
import path from 'node:path'

const require = createRequire(process.env.FL_PW_ROOT || '/home/trae/.npm/_npx/e41f203b7505f1fb/node_modules/')
export const { chromium } = require('playwright')

export const BASE = process.env.FL_BASE || 'http://localhost:5173'
export const ADMIN_BASE = process.env.FL_ADMIN_BASE || 'http://localhost:5174'
export const SHOT_DIR = new URL('../screenshots/', import.meta.url).pathname
export const RESULT_DIR = new URL('../results/', import.meta.url).pathname
fs.mkdirSync(SHOT_DIR, { recursive: true })
fs.mkdirSync(RESULT_DIR, { recursive: true })

export const CREDS = {
  platformadmin: process.env.FL_P_PLATFORM || 'Fl9@SqHy62UmqtSn',
  tenantadmin: process.env.FL_P_TENANT || 'Fl9@IjBR0wJ9B1V6',
  zhangsan: process.env.FL_P_EMP || 'Fl9@BKUMfN1DMhEK',
  caiwu: process.env.FL_P_FIN || 'Fl9@pq1m8GC4vnDt',
  caiwuzhuguan: process.env.FL_P_FINMGR || 'Fl9@P9b8zHpBpRx0',
  qa_sysadmin: 'Fl9@QaSys#2026',
  qa_secadmin: 'Fl9@QaSec#2026',
  qa_auditor: 'Fl9@QaAud#2026'
}

export async function launch () {
  return chromium.launch({
    executablePath: '/opt/google/chrome/chrome',
    args: ['--no-sandbox', '--disable-dev-shm-usage']
  })
}

export async function newPage (browser, { width = 1500, height = 1000 } = {}) {
  const ctx = await browser.newContext({ viewport: { width, height }, locale: 'zh-CN' })
  const page = await ctx.newPage()
  const errors = []
  page.on('pageerror', e => errors.push(`pageerror: ${e.message}`))
  page.on('console', m => { if (m.type() === 'error') errors.push(`console: ${m.text().slice(0, 200)}`) })
  page.__errors = errors
  return page
}

export async function loginWork (page, username, tenantName = '示范集团') {
  await page.goto(`${BASE}/login`, { waitUntil: 'networkidle' })
  await page.fill('input[autocomplete="username"]', username)
  await page.fill('input[autocomplete="current-password"]', CREDS[username] || '')
  await page.click('button:has-text("登录")')
  await page.waitForURL('**/tenants', { timeout: 20000 })
  await page.locator('.tenant-card', { hasText: tenantName }).first().click()
  await page.waitForURL(u => !u.pathname.includes('/tenants'), { timeout: 20000 })
  await page.waitForLoadState('networkidle').catch(() => {})
  return page
}

export async function loginAdmin (page, username) {
  await page.goto(`${ADMIN_BASE}/login`, { waitUntil: 'networkidle' })
  await page.fill('input[autocomplete="username"]', username)
  await page.fill('input[autocomplete="current-password"]', CREDS[username] || '')
  await page.click('button:has-text("登录管理端")')
  await page.waitForURL(u => !u.pathname.includes('/login'), { timeout: 20000 })
  await page.waitForLoadState('networkidle').catch(() => {})
  return page
}

export function recorder (chain) {
  const cases = []
  return {
    cases,
    async run (meta, fn) {
      const started = Date.now()
      const shots = []
      const record = {
        id: meta.id,
        title: meta.title,
        steps: meta.steps || [],
        expected: meta.expected || '',
        actual: '',
        result: 'PASS',
        defects: [],
        screenshots: shots,
        errors: [],
        ms: 0
      }
      try {
        const out = await fn({
          shot: async (page, name) => {
            const file = `${chain}-${meta.id}-${name}.png`
            await page.screenshot({ path: path.join(SHOT_DIR, file), fullPage: true })
            shots.push(file)
            return file
          },
          fail: message => {
            record.result = 'FAIL'
            record.actual = message
          },
          block: message => {
            record.result = 'BLOCKED'
            record.actual = message
          }
        })
        if (out) {
          if (typeof out === 'string') record.actual = out
          else {
            if (out.result) record.result = out.result
            if (out.actual) record.actual = out.actual
            if (out.defects) record.defects.push(...out.defects)
          }
        }
        record.errors = (meta.page ? meta.page.__errors || [] : []).slice(-6)
      } catch (e) {
        record.result = 'FAIL'
        record.actual = `执行异常：${String(e.message).split('\n')[0]}`
      }
      record.ms = Date.now() - started
      cases.push(record)
      console.log(`[${record.result}] ${record.id} ${record.title} — ${record.actual}`)
      return record
    }
  }
}

export function saveResults (chain, payload) {
  const file = path.join(RESULT_DIR, `${chain}.json`)
  fs.writeFileSync(file, JSON.stringify(payload, null, 2), 'utf8')
  return file
}

export async function bodyText (page) {
  return (await page.locator('body').innerText()).replace(/\n{2,}/g, '\n')
}

export async function waitIdle (page, ms = 800) {
  await page.waitForLoadState('networkidle').catch(() => {})
  await page.waitForTimeout(ms)
}
