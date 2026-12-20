// A 链路（用户端）医疗完整闭环：建档→号源→挂号→收费→签到→叫号→接诊→病历签名
// 说明：医疗闭环涉及号源管理（cln:schedule:write）与跨院区数据范围，统一使用具备全部临床权限的平台管理员账号在 tnt_demo 下操作
import { launch, newPage, loginWork, recorder, saveResults, bodyText, waitIdle, BASE } from './lib.mjs'

const browser = await launch()
const page = await newPage(browser)
page.on('dialog', d => d.accept())
const rec = recorder('a2')
const suffix = String(Date.now()).slice(-6)
const patientName = `回归患者${suffix}`
const state = {}

const field = (label, root = page) => root.locator('label.cln-field').filter({ has: root.locator('span', { hasText: new RegExp(`^${label}`) }) }).locator('input').first()

// 生成校验位合法的 18 位身份证号
function genIdNo (seq) {
  const base = `31010119900506${seq}`
  const weights = [7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2]
  const codes = '10X98765432'
  let sum = 0
  for (let i = 0; i < 17; i++) sum += Number(base[i]) * weights[i]
  return base + codes[sum % 11]
}

await rec.run({
  id: 'A-07', title: '医疗：患者建档（含隐私授权）',
  steps: ['进入 /apps/cln?tab=patient', '点击新建建档', '填写姓名/出生日期并勾选隐私授权', '保存建档'],
  expected: '建档成功提示，患者出现在主索引并生成患者号'
}, async ({ shot }) => {
  await loginWork(page, 'platformadmin')
  await page.goto(`${BASE}/apps/cln?tab=patient&clnMock=0`, { waitUntil: 'networkidle' })
  await page.waitForSelector('button:has-text("新建建档")', { timeout: 20000 })
  await page.click('button:has-text("新建建档")')
  await page.waitForSelector('text=患者建档', { timeout: 10000 })
  await field('姓名').fill(patientName)
  await field('出生日期').fill('1990-05-06')
  await field('证件号').fill(genIdNo(suffix.slice(-3)))
  await field('手机号').fill(`139${suffix}88`)
  await page.locator('label.cln-check', { hasText: '隐私政策' }).locator('input').check()
  await page.click('button:has-text("保存建档")')
  await page.waitForTimeout(2500)
  const text = await bodyText(page)
  await shot(page, 'patient-created')
  if (!/建档成功/.test(text)) return { result: 'FAIL', actual: `未见建档成功提示：${text.slice(-250)}` }
  state.patientNo = text.match(/P\d{6,}/)?.[0] || ''
  return { actual: `建档成功，患者 ${patientName}（${state.patientNo}）` }
})

await rec.run({
  id: 'A-08', title: '医疗：生成并发布号源',
  steps: ['切换“号源与挂号/号源看板”', '批量生成号源', '发布号源'],
  expected: '号源生成并发布，号源卡片显示已发布与余量（同医生同时段已存在时复用既有号源）'
}, async ({ shot }) => {
  await page.locator('button', { hasText: '号源与挂号' }).first().click()
  await page.waitForTimeout(1500)
  await page.locator('button:visible', { hasText: '批量生成号源' }).first().click()
  await page.waitForSelector('.cln-modal:has-text("批量生成号源")')
  const modal = page.locator('.cln-modal', { hasText: '批量生成号源' })
  const fillIfEmpty = async (label, value) => {
    const input = modal.locator('label.cln-field', { hasText: label }).locator('input').first()
    if (!(await input.inputValue())) await input.fill(value)
    return input
  }
  const campusOpts = await modal.locator('#cln-campus-options option').evaluateAll(ns => ns.map(n => n.value))
  const deptOpts = await modal.locator('#cln-department-options option').evaluateAll(ns => ns.map(n => n.value))
  const doctorOpts = await modal.locator('#cln-doctor-options option').evaluateAll(ns => ns.map(n => n.value))
  await fillIfEmpty('院区 *', campusOpts[0] || 'C001')
  await fillIfEmpty('科室 *', deptOpts[0] || 'D001')
  await fillIfEmpty('医生 *', doctorOpts[0] || 'DOC001')
  await fillIfEmpty('医生姓名 *', '张明')
  const dateInput = modal.locator('label.cln-field', { hasText: '日期 *' }).locator('input').first()
  if (!(await dateInput.inputValue())) await dateInput.fill(new Date().toISOString().slice(0, 10))
  state.slotDate = await dateInput.inputValue()
  await modal.locator('label.cln-field', { hasText: '挂号费' }).locator('input').first().fill('20')
  await modal.locator('label.cln-field', { hasText: '号源数' }).locator('input').first().fill('10')
  await page.locator('.cln-modal button', { hasText: '生成号源' }).first().click()
  await page.waitForTimeout(2500)
  let text = await bodyText(page)
  let reused = false
  if (/已存在/.test(text)) {
    reused = true
    await page.locator('.cln-modal button', { hasText: '关闭' }).first().click()
    await page.waitForTimeout(1500)
    text = await bodyText(page)
  } else if (!/号源已生成/.test(text)) {
    await shot(page, 'slot-generate-fail')
    return { result: 'FAIL', actual: `号源生成失败：${text.split('\n').filter(l => /失败|错误|不能/.test(l)).join(' ').slice(0, 200)}` }
  }
  const pubs = page.locator('button:visible', { hasText: '发布' })
  if (await pubs.count()) {
    await pubs.first().click()
    await page.waitForTimeout(2000)
    text = await bodyText(page)
  }
  await shot(page, 'slot-published')
  if (!/已发布/.test(text)) return { result: 'FAIL', actual: '号源状态未变为已发布' }
  if (!/去挂号/.test(text)) return { result: 'FAIL', actual: '已发布号源未提供“去挂号”入口' }
  return { actual: `${reused ? '同医生同时段号源已存在，复用既有已发布号源' : '号源已生成并发布'}（${state.slotDate}）` }
})

await rec.run({
  id: 'A-09', title: '医疗：为患者挂号并生成收费单',
  steps: ['号源卡片点击“去挂号”', '检索并选中患者', '确认挂号'],
  expected: '挂号成功，生成挂号单号与收费单，收费状态未支付'
}, async ({ shot }) => {
  const goReg = page.locator('button:visible', { hasText: '去挂号' }).first()
  if (!(await goReg.count())) { await shot(page, 'no-go-registration'); return { result: 'FAIL', actual: '号源看板无可见“去挂号”按钮' } }
  await goReg.click()
  await page.waitForTimeout(1200)
  await page.fill('input[aria-label="挂号患者关键字"]', patientName)
  await page.click('button:has-text("检索")')
  await page.waitForTimeout(2000)
  const candidate = page.locator('.cln-candidate-list button', { hasText: patientName }).first()
  if (!(await candidate.count())) { await shot(page, 'registration-no-candidate'); return { result: 'FAIL', actual: '挂号台未检索到刚建档患者' } }
  await candidate.click()
  // 选择 APP 渠道：产生“先挂号后支付”的待收费单，用于验证收费→签到链路
  const channel = page.locator('select').filter({ has: page.locator('option[value="APP"]') }).first()
  if (await channel.count()) await channel.selectOption('APP')
  await page.click('button:has-text("确认挂号")')
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'registration-receipt')
  if (!/挂号成功/.test(text)) return { result: 'FAIL', actual: `未见挂号成功提示：${text.split('\n').filter(l => /失败|错误|不能/.test(l)).join(' ')}` }
  state.regNo = text.match(/REG\d{6,}/)?.[0] || ''
  state.chargeId = (text.match(/chg_[A-Za-z0-9]+/) || [])[0] || ''
  if (!/未支付/.test(text)) return { result: 'FAIL', actual: '收费状态不是未支付' }
  return { actual: `挂号成功 ${state.regNo}，收费单 ${state.chargeId || '已生成'}，状态未支付` }
})

await rec.run({
  id: 'A-10', title: '医疗：收费台完成挂号费收款',
  steps: ['凭条点击“去收费”', '收费试算', '现金足额收款'],
  expected: '收费状态变为已收费，金额与应收一致'
}, async ({ shot }) => {
  const entry = page.locator('button:visible', { hasText: '去收费' }).first()
  if (!(await entry.count())) { await shot(page, 'no-go-charge'); return { result: 'FAIL', actual: '挂号凭条无可见“去收费”按钮' } }
  await entry.click()
  await page.waitForTimeout(2500)
  let text = await bodyText(page)
  if (!/收费台/.test(text)) return { result: 'FAIL', actual: '未进入医疗收费页签' }
  if (!/挂号费|收费单/.test(text)) return { result: 'FAIL', actual: '收费台未按收费单调单' }
  const preview = page.locator('button:visible', { hasText: '收费试算' }).first()
  if (await preview.count()) { await preview.click(); await page.waitForTimeout(1500) }
  const pay = page.locator('button:visible', { hasText: '收款' }).first()
  if (!(await pay.count())) { await shot(page, 'charge-no-pay'); return { result: 'FAIL', actual: '收费台无“收款”按钮' } }
  await pay.click()
  await page.waitForTimeout(3000)
  text = await bodyText(page)
  await shot(page, 'charge-paid')
  if (!/已收费|收费成功|支付成功/.test(text)) return { result: 'FAIL', actual: `收款后状态未变：${text.slice(-200)}` }
  return { actual: '挂号费收款成功，收费状态已收费' }
})

await rec.run({
  id: 'A-11', title: '医疗：挂号记录回查并签到',
  steps: ['回到“号源与挂号”', '挂号记录按单号查询并查看', '点击签到'],
  expected: '签到成功，生成就诊号与排队号'
}, async ({ shot }) => {
  await page.locator('button', { hasText: '号源与挂号' }).first().click()
  await page.waitForTimeout(1200)
  await page.locator('button:visible', { hasText: '挂号记录' }).first().click()
  await page.waitForTimeout(1200)
  await page.locator('button:visible', { hasText: '刷新' }).first().click()
  await page.waitForTimeout(2500)
  const row = page.locator('tbody tr', { hasText: state.regNo || 'REG' }).first()
  if (!(await row.count())) { await shot(page, 'record-missing'); return { result: 'FAIL', actual: '挂号记录未列出该挂号单' } }
  const rowText = await row.innerText()
  if (!/已支付|已收费/.test(rowText)) return { result: 'FAIL', actual: `挂号记录收费状态未同步：${rowText.replace(/\n/g, ' ')}` }
  await row.locator('button:has-text("查看")').click()
  await page.waitForTimeout(1200)
  const check = page.locator('button:visible', { hasText: '签到' }).first()
  if (!(await check.count())) { await shot(page, 'checkin-missing'); return { result: 'FAIL', actual: '凭条无“签到”按钮' } }
  if (await check.isDisabled()) { await shot(page, 'checkin-disabled'); return { result: 'FAIL', actual: '签到按钮禁用（收费状态未同步）' } }
  await check.click()
  await page.waitForTimeout(3000)
  const text = await bodyText(page)
  await shot(page, 'checked-in')
  if (!/已签到/.test(text)) return { result: 'FAIL', actual: '未见签到成功提示' }
  state.visitNo = text.match(/VIS\d{6,}/)?.[0] || ''
  state.queueNo = (text.match(/排队号\s*([A-Z]?\d+)/) || [])[1] || ''
  return { actual: `签到成功，就诊号 ${state.visitNo || '见凭条'}，排队号 ${state.queueNo || '见提示'}` }
})

await rec.run({
  id: 'A-12', title: '医疗：叫号并接诊',
  steps: ['进入“就诊与叫号”', '选择科室加载队列', '叫号', '接诊'],
  expected: '叫号成功，接诊后生成就诊单'
}, async ({ shot }) => {
  await page.locator('button', { hasText: '就诊与叫号' }).first().click()
  await page.waitForTimeout(1800)
  const dept = page.locator('select[aria-label="队列科室"]')
  const options = await dept.locator('option').evaluateAll(ns => ns.map(n => n.value).filter(Boolean))
  if (!options.length) { await shot(page, 'no-department'); return { result: 'FAIL', actual: '队列科室为空' } }
  await dept.selectOption(options[0])
  await page.waitForTimeout(2500)
  const ticket = page.locator('.cln-ticket', { hasText: state.queueNo || 'A' }).first()
  if (!(await ticket.count())) { await shot(page, 'no-ticket'); return { result: 'FAIL', actual: `候诊队列未找到排队号 ${state.queueNo}` } }
  const call = ticket.locator('button', { hasText: '叫号' }).first()
  if (!(await call.count())) { await shot(page, 'no-call'); return { result: 'FAIL', actual: '候诊卡片无“叫号”按钮' } }
  await call.click()
  let text = ''
  for (let i = 0; i < 12; i++) {
    await page.waitForTimeout(250)
    text = (await page.locator('.cln-toast').allInnerTexts()).join(' ')
    if (/已叫号/.test(text)) break
  }
  await shot(page, 'called')
  if (!/已叫号/.test(text)) return { result: 'FAIL', actual: `未见“已叫号”提示（实际：${text || '无提示'}）` }
  const called = page.locator('.cln-called-card', { hasText: state.queueNo || 'A' }).first()
  if (!(await called.count())) return { result: 'FAIL', actual: '叫号后当前叫号区未显示该患者' }
  await called.locator('button', { hasText: '接诊' }).first().click()
  await page.waitForTimeout(3000)
  const bodyNow = await bodyText(page)
  await shot(page, 'visit-started')
  if (!/就诊工作台/.test(bodyNow)) return { result: 'FAIL', actual: '接诊后未打开就诊工作台' }
  state.visitNo = bodyNow.match(/VIS\d{6,}/)?.[0] || state.visitNo
  return { actual: `叫号与接诊成功（${state.visitNo || '就诊中'}）` }
})

await rec.run({
  id: 'A-13', title: '医疗：病历书写并签名',
  steps: ['进入“医嘱与病历”', '选择就诊', '填写主诉/现病史与诊断', '保存草稿', '病历签名'],
  expected: '草稿保存成功，签名后病历为已签名只读状态'
}, async ({ shot }) => {
  const enterEmr = page.locator('button:visible', { hasText: '进入医嘱与病历' }).first()
  if (await enterEmr.count()) {
    await enterEmr.click()
  } else {
    await page.locator('button', { hasText: '医嘱与病历' }).first().click()
  }
  await page.waitForTimeout(3000)
  const visitItem = page.locator('.cln-visit-list li').first()
  if (await visitItem.count()) await visitItem.click()
  await page.waitForTimeout(1500)
  if (!(await page.locator('label.cln-field', { hasText: '主诉' }).count())) {
    await shot(page, 'emr-no-editor')
    return { result: 'FAIL', actual: '病历编辑区未打开（未选中就诊）' }
  }
  await page.locator('label.cln-field', { hasText: '主诉' }).locator('input').first().fill('反复咳嗽三天，加重一天')
  await page.locator('label.cln-field', { hasText: '现病史' }).locator('textarea').first().fill('三天前受凉后出现咳嗽，伴咽痛，无发热。')
  const add = page.locator('button:visible', { hasText: '添加诊断' }).first()
  if (await add.count()) await add.click()
  if (await page.locator('input[placeholder="ICD 编码"]').count()) {
    await page.locator('input[placeholder="ICD 编码"]').first().fill('J06.9')
    await page.locator('input[placeholder="诊断名称"]').first().fill('急性上呼吸道感染')
  }
  await page.click('button:has-text("保存草稿")')
  await page.waitForTimeout(2500)
  let text = await bodyText(page)
  await shot(page, 'emr-saved')
  if (!/已保存|草稿/.test(text)) return { result: 'FAIL', actual: `病历草稿保存失败：${text.slice(-200)}` }
  const sign = page.locator('button:visible', { hasText: '病历签名' }).first()
  if (!(await sign.count())) return { result: 'FAIL', actual: '无“病历签名”按钮' }
  await sign.click()
  await page.waitForTimeout(3000)
  text = await bodyText(page)
  await shot(page, 'emr-signed')
  if (!/已签名/.test(text)) return { result: 'FAIL', actual: '签名后未见“已签名”状态' }
  return { actual: '病历保存并签名成功，页面显示已签名' }
})

const file = saveResults('a2-medical', { chain: 'A-07~A-13 医疗闭环', cases: rec.cases })
console.log('saved', file)
await browser.close()
