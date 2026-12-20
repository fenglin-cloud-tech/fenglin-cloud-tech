// 生成最终回归报告（读取 results/*.json + 截图清单）
import fs from 'node:fs'
import path from 'node:path'

const dir = new URL('../', import.meta.url).pathname
const resultsDir = path.join(dir, 'results')
const shotDir = path.join(dir, 'screenshots')
const files = fs.readdirSync(resultsDir).filter(f => f.endsWith('.json')).sort()
const all = []
for (const f of files) {
  const r = JSON.parse(fs.readFileSync(path.join(resultsDir, f), 'utf8'))
  all.push(...r.cases)
}
const count = s => all.filter(c => c.result === s).length

const esc = s => String(s || '').replace(/\|/g, '\\|').replace(/\n/g, ' ')

function table (prefix) {
  const rows = all.filter(c => c.id.startsWith(prefix))
  const lines = [
    '| 用例 | 用例名称 | 关键步骤 | 预期 | 实际结果 | 结果 | 证据 |',
    '| --- | --- | --- | --- | --- | --- | --- |'
  ]
  for (const c of rows) {
    const shots = (c.screenshots || []).slice(-1).map(s => `[${s}](screenshots/${s})`).join('<br>')
    lines.push(`| ${c.id} | ${esc(c.title)} | ${esc((c.steps || []).join(' → '))} | ${esc(c.expected)} | ${esc(c.actual)} | **${c.result}** | ${shots || '—'} |`)
  }
  return lines.join('\n')
}

const scripts = fs.readdirSync(path.join(dir, 'scripts')).sort().map(s => `- \`scripts/${s}\``).join('\n')
const shots = fs.readdirSync(shotDir).sort()
const shotList = shots.map(s => `- [${s}](screenshots/${s})`).join('\n')

const md = `# 丰麟云枢 · 最终真实浏览器回归报告（main e67e72a）

- 被测版本：\`e67e72a\`（feat(qa): 三条链路浏览器测试修复与缺口补齐），仓库 fenglin-cloud-tech
- 回归分支（本地）：\`qa/final-regression-fixes\`，修复提交 \`ac5de03\`
- 执行方式：真实 Chrome（157.0.7151.55）+ Playwright 1.66，全部结论来自页面点击/页面内真实请求；未使用 curl 代替页面操作，未启用任何 mock（URL 统一带 \`?<app>Mock=0\`）
- 执行时间：2026-12-21（Asia/Shanghai）
- 用例总数：${all.length}；**通过 ${count('PASS')}**，失败 ${count('FAIL')}，阻塞 ${count('BLOCKED')}

## 一、结论

1. 前几轮修复在合并后整体成立：A/B 链路 31 条核心用例通过，C 链路租户开通、激活、角色与旧令牌、报销审批回流、订阅暂停/恢复、套件安装/卸载/重装全部通过。
2. 本轮新发现并**当场修复** 2 个前端阻断缺陷（均已复测通过，见第四节）：
   - POS 订单列表进入退货未加载订单明细，可退行为空 → 无法退货；
   - 租户激活页调用不存在的 \`api.activate\`，页内报 \`activate is not a function\` → 激活链接不可用。
3. 仍有 4 类**真实态（非 mock）缺口**阻断部分垂直链路，建议合并前处理：
   - 教育：表单主数据（校区/院系/专业/年级）仅在 mock 分支加载，真实态无 \`/api/edu/meta/options\`，学籍/班级/招生计划无法提交；
   - 物流：新建运单/车辆建档依赖的网点、客户主数据为空，\`/api/scm/tms/meta\`、\`/api/scm/tms/drivers\` 返回 404；
   - 统一搜索：员工令牌 403 已修复（现返回 200），但索引无垂直对象数据（患者/运单 0 命中，平台管理员同样 0 命中）；
   - 权限目录：TMS_DISPATCHER/FLEET_MANAGER 缺少 \`scm:tms:order:read\` 等读权限，订单接口 403。
4. 结论口径：构建通过、mock 数据、接口 200 均不单独记为通过；失败/阻塞项均附页面实际提示与截图。

## 二、环境与前置

| 项 | 值 |
| --- | --- |
| 后端 | 27 个 Spring Boot 服务 + H2，\`scripts/start-local.sh --no-build --keep-alive\`（setsid 常驻） |
| 端口 | 用户端 5173 → 网关 8080；管理端 5174 → 网关 8090；HCM 18087、FIN 18088（8087/8088 被 browser-ctrl 占用） |
| JDK/Maven | JDK 21（workspace 内 \`/home/trae/.toolchain/jdk-21.0.13.1+2\`）、Maven 3.9.9 离线仓库 |
| 环境变量 | \`FL_KMS_KEY_FILE="" FL_HCM_PORT=18087 FL_FIN_PORT=18088\` |
| 浏览器 | /opt/google/chrome/chrome（Playwright \`executablePath\`，headless，1440×900/1500×1000） |
| 演示租户 | \`tnt_demo\`（丰麟云创示范集团），经管理端安装 healthcare / logistics / retail-chain / education 四个行业套件 |
| 测试账号 | platformadmin、tenantadmin、zhangsan（补齐行业角色）、qa_sysadmin/qa_secadmin/qa_auditor（本地 H2 测试夹具，仅用于三员控制台） |

环境前置修复（非产品缺陷，已随修复分支提交）：\`scripts/serve-spa.mjs\` 的 MICRO_APPS 缺少 cln/edu/tms/pos，且行业微应用目录为 \`web/<app>/dist\`（无 \`-app\` 后缀），补齐后四类行业应用可通过 \`/micro/<app>/<app>-app.js\` 装载。

## 三、逐条用例

### A. 用户端（24 条）

${table('A-0')}
${table('A-1')}
${table('A-2')}
${table('A-S')}

### B. 管理端（12 条）

${table('B-')}

### C. 两端联动（11 条）

${table('C-0')}
${table('C-S')}

## 四、缺陷清单、分类与修复复测

| 编号 | 缺陷 | 分类 | 严重度 | 状态 | 证据 |
| --- | --- | --- | --- | --- | --- |
| D-01 | POS 订单列表点击“退货”时未拉取订单详情，退货弹窗可退行为空，无法提交退货（mock 有明细故历史用例通过） | 前端 | P1 | **已修复** \`ac5de03\`，A-16 复测通过 | [修复前](screenshots/a3-A-16-refund-dialog.png) / [修复后](screenshots/a3-A-16-refund-done.png) |
| D-02 | 租户激活页调用不存在的 api.activate，点击“激活并设置口令”报 \`activate is not a function\`，新租户管理员无法激活登录 | 前端 | P1 | **已修复** \`ac5de03\`，C-01/C-02 复测通过 | [激活成功页](screenshots/c1-C-02-activated.png)（修复前页面提示为 \`Te.activate is not a function\`） |
| D-03 | 教育真实态表单主数据缺失：校区/院系/专业/年级下拉全空，提交提示“请填写 campusId, departmentId, majorCode”，学籍/班级/招生计划均无法创建 | 前后端契约缺口（缺 \`/api/edu/meta/options\`，前端仅 mock 分支加载 meta） | P1 | 遗留 | [空下拉与报错](screenshots/a4-A-17-meta-empty.png) |
| D-04 | 物流真实态主数据缺失：新建运单“接单网点/客户/发货网点/收货网点”为空，保存车辆提示“请填写车牌号与所属网点”；\`/api/scm/tms/meta\`、\`/api/scm/tms/drivers\` 404 | 后端接口缺口 + 演示数据 | P1 | 遗留 | [运单弹窗](screenshots/a5-A-21-meta-empty.png) / [车辆建档](screenshots/a5-A-20-tms-vehicle-blocked.png) |
| D-05 | 统一搜索索引无垂直对象：患者/运单均 0 命中，员工与平台管理员结果一致；403 已修复（返回 200，四层过滤提示正常） | 后端索引/事件消费 | P1 | 遗留 | [运单搜索](screenshots/a6-A-23-search-waybill.png) / [患者搜索](screenshots/a6-A-24-search-patient.png) |
| D-06 | 权限目录缺口：TMS_DISPATCHER/FLEET_MANAGER 无 \`scm:tms:order:read\`、\`scm:tms:vehicle:read\`、\`scm:tms:shift:read\`，TMS 列表接口 403（平台管理员正常） | 后端权限目录 | P2 | 遗留 | a5 网络记录：\`GET /api/scm/tms/orders 403\`、\`/api/scm/tms/vehicles 403\` |
| D-07 | 挂号记录列表“患者”列显示 patientId（pat_xxx）而非姓名，“科室/医生”列为“/” | 前端/后端返回字段 | P3 | 遗留 | [挂号记录](screenshots/a2-A-11-record-missing.png) |
| D-08 | 角色收回后旧令牌已失效（接口 401、页面提示会话失效），但失效页面仍保留“新建建档”等操作按钮 | 前端 | P3 | 遗留 | [改角色后旧页面](screenshots/c3-C-03-after-role-change.png) |
| D-09 | 行业角色均无 \`cln:schedule:write\`，号源生成/发布只能由平台管理员完成（医疗链路因此使用运营账号生成号源、挂号员/收费/医生角色完成后续步骤） | 权限目录设计观察 | P3 | 记录 | [号源看板](screenshots/a2-A-08-slot-published.png) |

修复复测明细：
- D-01：\`web/pos/src/components/pos/PosOrderList.vue\` 将 \`openRefund\` 改为异步先取订单详情；重新构建 POS 后 A-16 全链路（订单检索→退货弹窗→填写数量→确认退货）通过。
- D-02：\`web/workbench/src/api.js\` 增加 \`activate(activationToken, newPassword)\` 调用 \`POST /api/auth/activate\`；重新构建 workbench 后 C-01（5 步开通+结果）与 C-02（激活+登录新租户）通过。
- 修复补丁：\`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/final-regression/patches/final-regression-fixes.patch\`（未 push）。

## 五、重点结论核对

| 回归要求 | 结论 | 说明 |
| --- | --- | --- |
| 登录/租户切换 | 通过 | 错误口令有提示；切换租户往返正常 |
| 工作台应用中心 | 通过 | 按已安装单元渲染（已安装 38 个业务单元），客户域/供应链入口可见 |
| 统一搜索（员工令牌不再 403、命中运单号与垂直对象） | 部分通过 | 403 已修复（200，四层过滤提示）；命中 0 条，D-05 |
| 报销类型列中文 | 通过 | 差旅/餐饮/设备/会议，无枚举值 |
| 财务应收首屏 1 秒 + KPI | 通过 | KPI 首次可见 835ms，页内数值型 KPI ≥5 |
| HCM \`?tab=roster\` | 通过 | 页签激活，表格有员工行 |
| 医疗完整链路 | 通过 | 建档→号源→挂号（APP 渠道待支付）→收费→签到→叫号→接诊→病历签名 |
| POS 促销/组合支付/退货 | 通过 | 促销保存并发布；现金+微信组合支付；退货（D-01 修复后） |
| 教育主数据与招生计划发布 | 阻塞 | D-03 |
| 物流主数据、建单、派车 | 阻塞 | D-04/D-06 |
| 计费套餐/订阅不白屏、版本卡有数据 | 通过 | 4 套餐，版本卡含计量项；订阅含 ID/席位/38 单元 |
| 平台账号每账号一行 | 通过 | 4 个账号，platformadmin 跨双租户仅 1 行 |
| 安全策略 abc 被拒 | 通过 | 提示需整数/范围，原值未被覆盖 |
| 连接器实例不 500、可新建 | 通过 | 实例列表正常，新建 QA 实例成功 |
| 套件工厂/审计可达 | 通过 | 审计检索有数据（AUTH_LOGIN 等） |
| 未知 API 404 | 通过 | 登录态真实请求 \`/api/admin/not-exist-qa\` 返回 404 |
| 租户开通 5 步（向导含结果页 6 段）成功并可激活登录 | 通过 | C-01/C-02，激活修复后可用 |
| 安装/卸载/重装套件入口与深链同步 | 通过 | manufacturing：入口出现→卸载后入口消失且深链受限→重装恢复 |
| 改角色按钮可见性与旧令牌失效 | 通过 | 接口 401、深链受限；遗留 D-08 |
| 报销提交→审批→状态回流→消息待办 | 通过 | 审批后状态回流、消息通知、待办可回查 |
| 订阅暂停/恢复对权益生效 | 通过 | 暂停后用户端受限提示，恢复后应用与单元恢复 |

## 六、复现方式

1. 安装依赖并构建：\`npm install && npm run build\`；后端 \`mvn -o -B -DskipTests package\`（离线仓库）。
2. 启动：\`setsid env JAVA_HOME=<jdk21> PATH=<jdk>/bin:$PATH FL_KMS_KEY_FILE=\"\" FL_HCM_PORT=18087 FL_FIN_PORT=18088 JAVA_TOOL_OPTIONS=\"-Xmx256m\" bash scripts/start-local.sh --no-build --keep-alive\`。
3. 账号：\`.run/local-credentials.env\`（platformadmin/tenantadmin/zhangsan 等随机口令）；三员控制台夹具账号见 \`/tmp/qa-fixture/V900__qa_admin_accounts.sql\`（仅本地 H2，重启 IAM 时通过 \`--spring.flyway.locations=classpath:db/migration,filesystem:/tmp/qa-fixture\` 注入）。
4. 前置：管理端为 \`tnt_demo\` 安装 healthcare/logistics/retail-chain/education 套件；为 zhangsan 授予 EMPLOYEE/CLN_*/TMS_DISPATCHER/FLEET_MANAGER/SALES_REP/EDU_*/WAREHOUSE_KEEPER 角色；POS 收银前在“门店库存”为 SKU-RAW-002 初始化库存（演示数据初始为 0）。
5. 执行：
${scripts}
   统一入口：\`FL_PW_ROOT=<playwright node_modules> node docs/qa/final-regression/scripts/a1-user-core.mjs\`（其余脚本同理）。
6. 结果与截图：\`docs/qa/final-regression/results/*.json\`（逐用例步骤/预期/实际/耗时）、\`docs/qa/final-regression/screenshots/\`。

## 七、截图清单（${shots.length} 张）

${shotList}
`

fs.writeFileSync(path.join(dir, 'REPORT.md'), md, 'utf8')
console.log('report written', all.length, count('PASS'), count('FAIL'), count('BLOCKED'))
