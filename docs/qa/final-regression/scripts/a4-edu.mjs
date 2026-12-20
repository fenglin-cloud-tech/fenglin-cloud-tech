// A 链路（用户端）教育：主数据（学籍/班级）与招生计划发布
import { launch, newPage, loginWork, recorder, saveResults, bodyText, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
const rec = recorder('a4')
let gapMeta = false
const suffix = String(Date.now()).slice(-6)

function genIdNo (seq) {
  const base = `31010120060901${seq}`
  const w = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
  const codes = '10X98765432'
  let sum = 0
  for (let i = 0; i < 17; i++) sum += Number(base[i]) * w[i]
  return base + codes[sum % 11]
}

const modal = () => page.locator('[role="dialog"], .edu-modal').last()
const field = (label) => modal().locator('.edu-field').filter({ has: page.locator('label', { hasText: new RegExp(`^${label}`) }) }).first()

async function fillField (label, value) {
  const input = field(label).locator('input').first()
  if (await input.count()) { await input.fill(value); return true }
  return false
}

async function selectField (label) {
  const select = field(label).locator('select').first()
  if (!(await select.count())) return ''
  let options = []
  for (let i = 0; i < 20; i++) {
    options = await select.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(v => v !== ''))
    if (options.length) break
    await page.waitForTimeout(300)
  }
  if (!options.length) return ''
  await select.selectOption(options[0])
  return options[0]
}

await rec.run({
  id: 'A-17', title: '教育：新建学籍主数据',
  steps: ['进入 /apps/edu?tab=student-roster', '点击新建学籍', '填写姓名/出生日期/证件号/手机号及校区院系专业', '提交建档'],
  expected: '建档成功，花名册出现该学生与学号'
}, async ({ shot }) => {
  await loginWork(page, 'platformadmin')
  await page.goto(`${BASE}/apps/edu?tab=student-roster&eduMock=0`, { waitUntil: 'networkidle' })
  await page.waitForSelector('button:has-text("新建学籍")', { timeout: 20000 })
  await page.locator('button:has-text("新建学籍")').first().click()
  await page.waitForTimeout(1500)
  const campusSelect = field('校区').locator('select').first()
  const campusOpts = (await campusSelect.count()) ? await campusSelect.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean)) : []
  const campusTexts = (await campusSelect.locator('option').evaluateAll(ns => ns.map(n => n.text))).filter(Boolean)
  if (campusOpts.length && !/学院|校区/.test(campusTexts.join(''))) {
    await shot(page, 'meta-not-chinese')
    return { result: 'FAIL', actual: `校区选项非中文：${campusTexts.join(',')}` }
  }
  if (!campusOpts.length) {
    gapMeta = true
    await shot(page, 'meta-empty')
    return { result: 'BLOCKED', actual: '真实模式下学籍表单“校区/院系/专业/年级”下拉均为空（前端仅在 mock 分支加载 meta，无 /api/edu/meta/options 接口），提交被拦截“请填写 campusId, departmentId, majorCode”' }
  }
  const name = `回归学生${suffix}`
  await fillField('姓名', name)
  await fillField('出生日期', '2006-09-01')
  await fillField('证件号', genIdNo(suffix.slice(-3)))
  await fillField('手机号', `139${suffix}00`)
  await selectField('校区')
  await selectField('院系')
  await selectField('专业')
  await selectField('年级')
  await shot(page, 'student-form')
  await modal().locator('button:has-text("提交建档")').first().click()
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'edu-student')
  if (!text.includes(name)) return { result: 'FAIL', actual: `保存后花名册未出现该学生：${text.split('\n').filter(l => /失败|错误|必填/.test(l)).join(' ').slice(0, 200)}` }
  return { actual: `学籍 ${name} 创建成功并出现在花名册` }
})

await rec.run({
  id: 'A-18', title: '教育：新建班级主数据',
  steps: ['进入 /apps/edu?tab=academic-classes', '点击新建班级', '填写班级编号/名称并选择校区', '创建班级'],
  expected: '班级创建成功并出现在班级列表'
}, async ({ shot }) => {
  if (gapMeta) return { result: 'BLOCKED', actual: '同 GAP-EDU-01：校区主数据为空，班级无法创建' }
  await page.goto(`${BASE}/apps/edu?tab=academic-classes&eduMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1800)
  const btn = page.locator('button:has-text("新建班级")').first()
  if (!(await btn.count())) { await shot(page, 'edu-class-no-btn'); return { result: 'FAIL', actual: '无“新建班级”按钮' } }
  await btn.click()
  await page.waitForTimeout(900)
  const classNo = `XZ-${suffix}`
  const className = `回归班级${suffix}`
  await fillField('班级编号', classNo)
  await fillField('班级名称', className)
  await selectField('校区')
  await shot(page, 'class-form')
  await modal().locator('button:has-text("创建班级")').first().click()
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'edu-class')
  if (!text.includes(classNo) && !text.includes(className)) return { result: 'FAIL', actual: `创建后班级列表未出现新班级：${text.split('\n').filter(l => /失败|错误/.test(l)).join(' ').slice(0, 200)}` }
  return { actual: `班级 ${classNo} 创建成功` }
})

await rec.run({
  id: 'A-19', title: '教育：新建招生计划并发布',
  steps: ['进入 /apps/edu?tab=admission-plans', '点击新建计划', '填写学年/批次/校区/院系/专业/计划数/收费项目/报名时间', '保存', '列表点击发布'],
  expected: '计划保存为草稿，发布后状态为已发布'
}, async ({ shot }) => {
  if (gapMeta) return { result: 'BLOCKED', actual: '同 GAP-EDU-01：校区/院系/专业主数据为空，招生计划无法创建' }
  // 前置：招生计划必须选择 FIN 教育收费项目，真实态先建一个收费项目
  await page.goto(`${BASE}/apps/edu?tab=finance-fee-items&eduMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2000)
  if (!(await page.locator('tbody tr:visible').count())) {
    const createFee = page.locator('button:has-text("新建收费项目")').first()
    if (await createFee.count()) {
      await createFee.click()
      await page.waitForTimeout(900)
      const m = page.locator('.edu-modal, [role="dialog"]').last()
      await m.locator('.edu-field').filter({ has: page.locator('label', { hasText: /^项目编码/ }) }).locator('input').fill(`FEE-${suffix}`)
      await m.locator('.edu-field').filter({ has: page.locator('label', { hasText: /^项目名称/ }) }).locator('input').fill(`回归学费${suffix}`)
      await m.locator('.edu-field').filter({ has: page.locator('label', { hasText: /^标准金额/ }) }).locator('input').fill('4000')
      await m.locator('button:has-text("保存")').first().click()
      await page.waitForTimeout(2500)
    }
  }
  await page.goto(`${BASE}/apps/edu?tab=admission-plans&eduMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(1800)
  const btn = page.locator('button:has-text("新建计划")').first()
  if (!(await btn.count())) { await shot(page, 'edu-plan-no-btn'); return { result: 'FAIL', actual: '无“新建计划”按钮' } }
  await btn.click()
  await page.waitForTimeout(1000)
  await selectField('学年')
  await selectField('批次')
  await selectField('校区')
  await selectField('院系')
  await selectField('专业')
  await selectField('层次')
  await fillField('专业名称', `回归专业${suffix}`)
  await fillField('计划数', '30')
  await selectField('收费项目')
  const fmt = d => new Date(d).toISOString().slice(0, 16)
  await fillField('报名开始', fmt(Date.now() - 3600_000))
  await fillField('报名截止', fmt(Date.now() + 30 * 86400_000))
  await shot(page, 'plan-form')
  await modal().locator('button:has-text("保存")').first().click()
  await page.waitForTimeout(3000)
  let text = await bodyText(page)
  if (!/草稿|已保存/.test(text)) { await shot(page, 'edu-plan-save'); return { result: 'FAIL', actual: `计划保存失败：${text.split('\n').filter(l => /失败|错误|必填/.test(l)).join(' ').slice(0, 200)}` } }
  const row = page.locator('tr').filter({ hasText: /草稿|DRAFT/ }).first()
  if (!(await row.count())) { await shot(page, 'edu-plan-row'); return { result: 'FAIL', actual: '未找到草稿状态计划行（页面状态：' + (await bodyText(page)).split('\n').filter(l => /计划|状态/.test(l)).slice(0, 6).join(' ') + '）' } }
  const pub = row.locator('button:has-text("发布")')
  if (!(await pub.count())) return { result: 'FAIL', actual: '计划行无“发布”按钮' }
  await pub.click()
  await page.waitForTimeout(2500)
  const after = await bodyText(page)
  await shot(page, 'edu-plan-published')
  if (!/已发布/.test(after)) return { result: 'FAIL', actual: '发布后状态未变为已发布' }
  return { actual: '招生计划已保存并发布，状态已发布' }
})

const file = saveResults('a4-edu', { chain: 'A-17~A-19 教育', cases: rec.cases })
console.log('saved', file)
await browser.close()
