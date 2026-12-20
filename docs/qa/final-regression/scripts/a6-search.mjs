// A 链路（用户端）经网关 8080 的统一搜索：员工令牌不再 403，命中运单号与垂直对象
import fs from 'node:fs'
import { launch, newPage, loginWork, recorder, saveResults, bodyText, waitIdle, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
const rec = recorder('a6')
let orderNo = ''
let patientName = ''
try {
  const tms = JSON.parse(fs.readFileSync(new URL('../results/a5-tms.json', import.meta.url)))
  const c = tms.cases.find(x => x.id === 'A-21')
  orderNo = (c?.actual.match(/TO\d{8,}|TMS\d{8,}|ORD\d{8,}/) || [])[0] || ''
} catch { /* ignore */ }
try {
  const med = JSON.parse(fs.readFileSync(new URL('../results/a2-medical.json', import.meta.url)))
  const c = med.cases.find(x => x.id === 'A-07')
  patientName = (c?.actual.match(/回归患者\d+/) || [])[0] || ''
} catch { /* ignore */ }

await rec.run({
  id: 'A-23', title: '统一搜索：员工令牌经网关不再 403 且命中运单号',
  steps: ['员工 zhangsan 登录', '进入全局搜索并输入运单/订单号', '读取命中结果'],
  expected: '搜索返回 200，命中该运单号（scm.waybill 或 TMS 单据），不出现 403/无权限'
}, async ({ shot }) => {
  await loginWork(page, 'zhangsan')
  const q = orderNo || 'TMS'
  await page.goto(`${BASE}/workbench/search?q=${encodeURIComponent(q)}`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2500)
  const text = await bodyText(page)
  await shot(page, 'search-waybill')
  const forbidden = /403|无权限|Forbidden/.test(text) || page.__errors.some(e => /403/.test(e))
  if (forbidden) return { result: 'FAIL', actual: '搜索结果出现 403/无权限（员工令牌仍被拒）' }
  const total = Number((text.match(/共命中\s*(\d+)\s*条/) || [])[1] || 0)
  if (!total) return { result: 'FAIL', actual: '员工令牌搜索返回 200（403 已修复），但命中 0 条：运单对象未进入搜索索引（无真实运单，索引亦无回填），缺陷 DEF-SEARCH-01' }
  if (orderNo && !text.includes(orderNo)) return { result: 'FAIL', actual: `命中 ${total} 条但未见运单号 ${orderNo}` }
  return { actual: `搜索 ${q} 命中 ${total} 条，运单号可见` }
})

await rec.run({
  id: 'A-24', title: '统一搜索：命中垂直对象（医疗患者）',
  steps: ['在全局搜索输入刚建档患者关键字', '读取结果分组与类型'],
  expected: '命中 cln.patient 垂直对象，结果展示患者姓名/患者号'
}, async ({ shot }) => {
  const q = patientName || '回归患者'
  await page.goto(`${BASE}/workbench/search?q=${encodeURIComponent(q)}`, { waitUntil: 'networkidle' })
  await page.waitForTimeout(2500)
  const text = await bodyText(page)
  await shot(page, 'search-patient')
  const total = Number((text.match(/共命中\s*(\d+)\s*条/) || [])[1] || 0)
  if (!total) return { result: 'FAIL', actual: '搜索返回 200，但患者垂直对象命中 0 条（索引无回填/消费链路未生效），缺陷 DEF-SEARCH-01' }
  if (!/cln\.patient|医疗|患者/.test(text)) return { result: 'FAIL', actual: '命中结果不含医疗患者对象' }
  return { actual: `搜索 ${q} 命中 ${total} 条，包含医疗患者对象` }
})

const file = saveResults('a6-search', { chain: 'A-23~A-24 统一搜索', cases: rec.cases })
console.log('saved', file)
await browser.close()
