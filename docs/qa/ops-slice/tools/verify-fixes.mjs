import { chromium } from 'playwright-core'
import fs from 'node:fs'
const ROOT='/workspace/fenglin-cloud-tech-gddwjond'
const CRED=Object.fromEntries(fs.readFileSync(ROOT+'/.run/local-credentials.env','utf8').split('\n').filter(l=>l&&!l.startsWith('#')).map(l=>[l.split('=')[0],l.split('=').slice(1).join('=')]))
const b=await chromium.launch({executablePath:'/opt/google/chrome/chrome',headless:true,args:['--no-sandbox']})
const p=await (await b.newContext({viewport:{width:1440,height:900}})).newPage()
await p.goto('http://localhost:5173/login'); await p.evaluate(()=>sessionStorage.clear()); await p.goto('http://localhost:5173/login')
await p.getByPlaceholder('请输入账号').fill('hradmin'); await p.getByPlaceholder('请输入密码').fill(CRED.hradmin)
await p.getByRole('button',{name:'登录',exact:true}).click(); await p.waitForURL('**/tenants'); await p.locator('.tenant-card').first().click(); await p.waitForURL('**/workbench')
await p.goto('http://localhost:5173/apps/hcm?tab=roster',{waitUntil:'domcontentloaded'}); await p.waitForTimeout(4500)
const roster=await p.evaluate(()=>document.body.innerText)
await p.screenshot({path:ROOT+'/docs/qa/ops-slice/screenshots/defects/FE-01-after-hcm-deeplink-roster.png',fullPage:true})
const r404=await p.evaluate(async()=>{
  const s=JSON.parse(sessionStorage.getItem('fl.workbench.session')||'{}')
  const res=await fetch('/api/hcm/org/departments',{headers:{Authorization:'Bearer '+s.token,'X-FL-Tenant':s.tenantId}})
  let body=null; try{body=await res.json()}catch{}
  return {status:res.status,code:body?.code,message:body?.message}
})
await p.goto('http://localhost:5173/workbench/apps',{waitUntil:'domcontentloaded'}); await p.waitForTimeout(3000)
const apps=await p.evaluate(()=>document.body.innerText)
await p.screenshot({path:ROOT+'/docs/qa/ops-slice/screenshots/defects/BE-01-after-appcenter-crm.png',fullPage:true})
const total=roster.match(/共 \d+ 条/)?.[0]||'未渲染'
const out=[`HCM 深链花名册：${roster.includes('测试员工甲')&&total!=='未渲染'?total+' 且含新建员工 测试员工甲 ✓':'异常：'+total}`,
`未知接口状态：${r404.status} ${r404.code} ${r404.message}`,
`应用中心客户入口：${apps.includes('丰麟云客户')?'丰麟云客户 ✓':'缺失 ✗'}`].join('\n')
fs.writeFileSync(ROOT+'/docs/qa/ops-slice/logs/fix-verification.txt',out+'\n')
console.log(out)
await b.close()
