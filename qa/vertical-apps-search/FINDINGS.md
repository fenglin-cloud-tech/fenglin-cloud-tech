# 本片执行工作底稿（环境 / 缺陷 / 复现线索）

## 1. 环境与启动方式

后端只用 H2，按 `scripts/start-local.sh` 的方式注入环境变量；本片脚本：`.run/start-slice.sh`（已启动，勿跑全量）。

- 端口：gateway 8080、iam 8081、tenant 8082、workbench 8086、cln 8104、edu 8105、scm 8094、crm 8095、search 8102
- 日志：`.run/logs/<service>.log`；健康检查 `curl -s localhost:<port>/actuator/health`
- 账号口令：`.run/local-credentials.env`（一次性随机，勿外发）；`source .run/runtime.env` 可取 JWT 密钥
- JVM：`/home/trae/tools/jdk-21.0.13.1+2`；Maven：`/home/trae/tools/apache-maven-3.9.9/bin/mvn`
- 已构建模块：gateway/iam/tenant/search/workbench/cln/edu/scm/crm（`mvn -B -DskipTests -pl ... -am package`，约 55s）
- 前端（Vite dev，真实接口）：workbench 5173；cln 5185；tms 5188；edu 5189；pos 5190
  - `npm run dev -w @fl/workbench`
  - `VITE_CLN_MOCK=0 npm run dev -w @fl/cln-app`（tms/edu/pos 同理，变量分别为 VITE_TMS_MOCK/VITE_EDU_MOCK/VITE_POS_MOCK）
  - 工作台 dev 通过 `/api` 代理到 8080；微应用 apiBase 由工作台传 `location.origin`，同样走 5173 代理

### 租户权益（必须做，否则垂直接口 403 FL110602）

本地 `tnt_demo` 默认无单元订阅；直连租户服务（绕过网关）安装四个行业套件已完成：

```bash
for s in healthcare education logistics retail-chain; do
  curl -s -X POST http://localhost:8082/api/admin/tenants/tnt_demo/suite-installations \
    -H 'Content-Type: application/json' -H 'X-FL-Perms: admin.suite.install' \
    -H 'X-FL-Tenant: tnt_demo' -H 'X-FL-User: u_platform' \
    -H "Idempotency-Key: inst-$s-1" \
    -d "{\"suiteCode\":\"$s\",\"mode\":\"PRODUCTION\",\"sampleData\":true,\"confirmSampleData\":true}"
done
```

网关权益缓存 60s，安装后需等缓存过期或重启网关。当前四个套件均 `SUCCESS`。

### 登录 / 会话注入（Playwright 用）

- 登录 `POST /api/auth/login`（body: username/password/clientId=fl-work）→ token
- 切租户 `POST /api/auth/switch-tenant`（body: tenantId=tnt_demo）→ token + permissions
- 工作台会话存 **sessionStorage**：key `fl.workbench.session`，值 `{token,user,tenants,tenantId,tenantName,roles,permissions}`
- Playwright 用 `context.addInitScript` 写该 key，即可直达 `/apps/cln|edu|tms|pos` 与 `/workbench/*`
- 测试脚本目录：`/tmp/pwtest`（playwright-core@1.49.1，`/opt/google/chrome/chrome`，headless 截图正常）
  - `probe.js`：巡检 23 个页面，输出 `/tmp/pwtest/probe/*.json|png`
  - `diag.js <user> <path...>`：打印 pageerror/console error/HTTP>=400

## 2. 已修复缺陷

### D1（前端·阻断）医疗微应用真实模式整体白屏，所有 cln 页签不可用

- 现象：`/apps/cln?tab=*` 显示「临床诊疗应用加载失败：Cannot read properties of undefined (reading 'key')」
- 根因：`web/cln/src/constants.js` 用 `toMap(PERSONAS)` 生成 `PERSONA_MAP`，而 `toMap` 按 `item.value` 建索引、`PERSONAS` 只有 `key`，导致 `PERSONA_MAP.doctor` 等全部 `undefined`；真实模式 `personaLocked=true` 时 `personaByPermissions(...).key` 立即抛错。
- 修复：`PERSONA_MAP` 改为按 `key` 归并（`web/cln/src/constants.js`），并补回归用例（`web/cln/src/__tests__/permissions.spec.js` 新增 personaByPermissions 断言）。
- 复测：浏览器 `/apps/cln?tab=patient` 正常装载，左侧导航 8 个页签可见，无 pageerror。单测 45 passed / 1 failed（失败为既有 mock-flow 用例，见 D5）。

## 3. 未修复缺陷 / 缺口（待本片继续处理）

### D2（后端·小）未知 API 路径被 500 兜底，未返回 404

- 现象：`GET /api/scm/tms/meta`、`/api/scm/tms/drivers`、`/api/scm/products` 等未实现路径返回 `500 FL100500 服务内部错误`
- 根因：`GlobalExceptionHandler#handleOther` 捕获 `NoResourceFoundException` 当未知异常；缺 `@ExceptionHandler(NoResourceFoundException.class)` → 404/FL100404
- 影响：前端把 500 当服务故障，负向用例/边界探测语义失真；日志大量 ERROR 噪声
- 建议：common 增加 NoResourceFound→404 映射；重启受影响服务

### D3（功能缺口）TMS 依赖接口未实现

- 前端 `web/tms/src/api.js` 调用 `GET /api/scm/tms/meta`、`GET /api/scm/tms/drivers`、`GET /api/scm/tms/driver-shifts`、`/api/scm/carriers`
- 后端 scm 无对应 Controller 路径 → 500；页面「主数据 0 网点 · 3 承运商 · 0 线路」、司机下拉为空
- 归类：待补齐（契约→后端→前端），契约见 `docs/vertical-prd` 物流部分/OpenAPI（待核）

### D4（功能缺口）POS 商品源接口未实现

- `web/pos/src/api.js` 调用 `GET /api/scm/products`（商品与价格）→ 500
- 现象：收银台商品显示「待定价」，无法形成有效应收金额（依赖 crm 目录兜底）
- 归类：待补齐

### D5（单测红）cln mock-flow 队列用例失败（既有，与 D1 无关）

- `web/cln/src/__tests__/mock-flow.spec.js` 「签到后队列出现候诊票」失败：`queue.waiting` 找不到对应 visitId
- 已用 `git stash` 验证在基线 `82a0603` 同样失败
- 归类：缺陷（mock 流程与队列生成不一致）或测试过期，待定

### D6（功能缺口）统一搜索未覆盖垂直业务对象

- `platform/search` 索引注册表 `V2__index_def_seed.sql` 只有 47 个通用单元对象（crm.customer/scm.shipment/...），
  没有 `cln.patient`、`cln.registration`、`edu.admission_plan/student`、`scm.tms_order`、`crm.pos_order` 等
- 现象：搜索「张」命中 0；联想为空；工作台声称「四层过滤」但垂直对象根本未入索引
- 归类：待补齐（契约→索引注册→领域事件投递→前端结果卡片/深链）

### D7（环境/产品缺口）无租户角色绑定写入能力

- `iam_tenant_role_binding` 仅被查询、无写入接口；本地无法给 zhangsan 等账号下发 CLN_DOCTOR/CLN_CASHIER/EDU_*/TMS_DISPATCHER/DRIVER 等角色
- 影响：细粒度角色权限边界只能用「平台管理员全量 + 普通员工零垂直权限」两端验证
- 归类：待补齐（IAM 角色分配接口/管理端页面）

## 4. 当前数据现状（重要）

- cln：仅有收费项目/医保目录/病历模板种子；**无患者、无号源、无挂号/就诊** → 需先「生成号源」再走闭环
- edu：招生计划/学生/课程/账单均为 0 → 需先建计划、报名、录取、报到
- scm(TMS)：订单/派车/告警/计费均为 0 → 需先建单
- crm(POS)：有 1 张门店、3 个商品、1 个班次、1 张 POS 订单、全渠道订单、库存与对账种子
- workbench：待办/消息有种子（待办 2、消息 3，未读数可见）
- search：索引为空，且垂直对象未注册（见 D6）

## 5. 下一步

1. 用 `/tmp/pwtest` 扩展端到端脚本，按 `CHECKLIST.md` 跑 59 条；截图落 `qa/vertical-apps-search/screenshots/`
2. 先做 CLN 闭环（生成号源→建档→挂号→收费→签到→接诊→医嘱→病历签名→收费/退费→医保）
3. 再做 EDU / TMS / POS / 工作台聚合
4. 小缺陷（D2）修 common 404 映射 → `mvn -pl platform/common,domains/... -am package` → 重启服务 → 浏览器复测
5. 汇总报告：用例统计、缺陷明细、修复复测、截图目录、未完成项（不 push）

## 6. 本轮新增发现与修复（D8 起）

| 编号 | 类型 | 现象 | 处置 |
| --- | --- | --- | --- |
| D8 | 前端 | 号源生成弹窗院区/科室下拉空数据不可选；未传 doctorName 导致 400；成功提示 undefined | 已修复（`RegistrationView.vue`、`backend.js`）并浏览器复测 |
| D9 | 前端 | 真实模式挂号记录/收费单列表被 requireMock 屏蔽（后端已有接口） | 已修复（`api.js`、两个视图）并复测 |
| D10 | 后端缺失 | 缺 `GET /api/cln/visits`、LIS/PACS 结果查询、退费单列表 | 待补齐 |
| D11 | 后端 | 不带证件号建档 500（Map.of null） | 已修复 + `ClnPatientMergeTest` 新用例 |
| D12 | 前端 | 医嘱列表请求路径错误 `/visits/{id}/orders` | 已修复为 `/orders?visitId=` |
| D13 | 前端 | 默认证件类型导致「证件类型与证件号必须同时提供」400 | 已修复（无证件号则不传类型） |
| D14 | 后端 | 线上挂号收费后未回写挂号支付状态，签到永久阻塞 | 已修复 + `ClnOutpatientFlowTest` 新用例 + 浏览器复测签到成功 |
| D15 | 前端 | POS 试算/下单/促销时间本地格式，后端要求 ISO-8601 | 已修复（`toInstant`）并复测收款、促销 |
| D16 | 后端 | 组合支付两笔未传渠道流水时支付单号重复 409 | 已修复 + `CrmRetailPosPaymentTest` 新用例 + 浏览器复测 |
| D17 | 前端 | 教育收费项目字段 `feeItemId` / `itemId` 不一致 | 已修复（`toFeatureItem` 别名） |
| D18 | 后端缺失 | 无 `/api/edu/meta/options`，校区/院系/专业为空 | 待补齐 |
| D19 | 测试 | `web/pos` 3 条 mock 单测金额不一致（基线同样失败） | 待定 |
| D20 | 观察 | 工作台搜索分页未与 URL 同步 | 待产品确认 |
| D21 | 前端 | 叫号后「当前叫号」卡片没有接诊入口，叫号→接诊断链 | 已修复（`VisitView.vue` 增加接诊按钮）并复测通过 |

### 教育/零售补充缺陷

- EDU：`toList` 只接受数组，`status-changes` 返回 `{items,total}` 导致异动台账恒 0；`changeId`/`statusChangeId` 字段不一致。
- EDU：学期注册状态取最新学期快照，与目标学期脱节，可重复注册。
- EDU：账单视图缺 `studentName`/`arrearsAmount`；出账批次号与文案不符；在线确认缺凭证提示；退款去向 `ORIGINAL` 不在后端枚举。
- EDU：退费审批 403 `FL240421 无收费/退费权限或越权访问`（权限矩阵缺口）。
- POS：订单列表行内「退货」传入的 `lines` 为空，退货对话框无明细，须从详情进入。
- POS：`GET /api/scm/products` 500，商品「待定价」，需手工改价。
