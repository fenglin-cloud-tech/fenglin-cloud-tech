// 定向复测：挂号列表中文姓名/科室/医生；统一搜索管理端命中与员工 ACL
import { launch, newPage, loginWork, recorder, saveResults, bodyText, BASE } from './lib.mjs'

const browser = await launch()
const rec = recorder('g')
const state = {}

await rec.run({
  id: 'G-01', title: '挂号记录列表显示患者姓名、科室、医生中文',
  steps: ['平台管理员进入医疗“号源与挂号/挂号记录”', '刷新列表', '读取首行患者/科室/医生列'],
  expected: '患者列显示姓名、科室与医生显示中文名称，不再出现 pat_/“/”'
}, async ({ shot }) => {
  const page = await newPage(browser)
  await loginWork(page, 'platformadmin')
  await page.goto(`${BASE}/apps/cln?tab=registration&clnMock=0`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2000)
  await page.locator('button:visible', { hasText: '挂号记录' }).first().click()
  await page.waitForTimeout(1500)
  await page.locator('button:visible', { hasText: '刷新' }).first().click()
  await page.waitForTimeout(2000)
  const rows = await page.locator('tbody tr:visible').allInnerTexts()
  await shot(page, 'records')
  if (!rows.length) return { result: 'FAIL', actual: '挂号记录无数据行' }
  const first = rows[0].replace(/\t/g, ' | ')
  state.registrationRow = first
  if (/pat_[a-z0-9]/i.test(first)) return { result: 'FAIL', actual: `患者列仍显示患者 ID：${first}` }
  if (/回归患者/.test(first) === false) return { result: 'FAIL', actual: `患者列未显示姓名：${first}` }
  if (/\|\s*\/\s*\|/.test(first)) return { result: 'FAIL', actual: `科室或医生列仍为“/”：${first}` }
  if (!/门诊|内科|外科|儿科|全科/.test(first)) return { result: 'FAIL', actual: `科室列仍显示编码而非中文名称：${first}` }
  return { actual: `首行：${first.slice(0, 120)}` }
})

await rec.run({
  id: 'G-02', title: '统一搜索：管理员经网关命中患者',
  steps: ['管理员打开工作台搜索“回归患者”', '读取命中条数与对象类型'],
  expected: '命中 ≥1 条，结果展示患者姓名与 cln.patient 类型'
}, async ({ shot }) => {
  const page = await newPage(browser)
  await loginWork(page, 'platformadmin')
  const q = (state.registrationRow?.match(/回归患者\d+/) || [])[0] || '回归患者'
  await page.goto(`${BASE}/workbench/search?q=${encodeURIComponent(q)}`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'search-patient-admin')
  const total = Number((text.match(/共命中\s*(\d+)\s*条/) || [])[1] || 0)
  if (!total) return { result: 'FAIL', actual: `管理员搜索 ${q} 命中 0 条：${text.slice(0, 200)}` }
  if (!/cln\.patient|患者/.test(text)) return { result: 'FAIL', actual: '命中结果未展示患者对象' }
  return { actual: `管理员搜索 ${q} 命中 ${total} 条，含患者对象` }
})

await rec.run({
  id: 'G-03', title: '统一搜索：员工按 ACL 获取结果（运单依赖上游建单）',
  steps: ['员工 zhangsan 搜索同一患者', '检查是否按数据范围裁剪'],
  expected: '员工仅能看到授权范围内对象；运单需先可建单后才可验证'
}, async ({ shot }) => {
  const page = await newPage(browser)
  await loginWork(page, 'zhangsan')
  const q = (state.registrationRow?.match(/回归患者\d+/) || [])[0] || '回归患者'
  await page.goto(`${BASE}/workbench/search?q=${encodeURIComponent(q)}`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'search-employee')
  const total = Number((text.match(/共命中\s*(\d+)\s*条/) || [])[1] || 0)
  if (/403|无权限/.test(text)) return { result: 'FAIL', actual: '员工搜索出现 403/无权限' }
  if (total > 0) return { result: 'FAIL', actual: `员工越权命中 ${total} 条（患者由管理员创建，应被 ACL 裁剪）` }
  return { result: 'BLOCKED', actual: `员工搜索返回 200 且患者被 ACL 裁剪（0 条）；运单因上游无客户主数据无法建单，正向“员工命中运单”未能验证（见 D-11）` }
})

const file = saveResults('gap-targeted', { chain: 'G 定向复测', cases: rec.cases })
console.log('saved', file)
await browser.close()
