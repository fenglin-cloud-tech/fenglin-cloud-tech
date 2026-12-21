# 浏览器回归 6 项缺口闭环报告（基线 e67e72a）

- 仓库：`fenglin-cloud-hub`
- 基线提交：`e67e72a feat(qa): 三条链路浏览器测试修复与缺口补齐`
- 闭环提交：`c6f0f98 fix(gap-close): 闭环浏览器回归 6 项缺口（教育/TMS/搜索/挂号/P3）`（本地分支 `trae/agent-20e111aeb6ff64f9`，未 push）
- 验证环境：JDK 21 + Maven 3.9.9，H2 内存库（`MODE=PostgreSQL`）真实起栈；用户端网关 `:8080`、管理端 `:8090`；服务 `iam:8081 / tenant:8082 / audit:8084 / search:8102 / cln:8104 / edu:8105 / scm:8094 / workbench:8086`；前端 dev `workbench:5173`（微应用 cln/edu/tms/pos 经工作台加载）
- 交付物：
  - 补丁：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gap-close/patches/0001-fix-gap-close-6-TMS-P3.patch`（git format-patch）
  - 等价的纯 diff：同目录 `gap-close.diff`（已在 `e67e72a` 的干净工作树上 `git apply --check` 通过）

---

## 1. 教育主数据前后端不一致（`/api/edu/meta/options`）

**修复前**：后端只有 `/api/edu/master/{campuses,semesters,grades,courses,classes}`，`GET /api/edu/meta/options` 不存在（`git grep "meta/options" e67e72a -- domains/edu` 无匹配）；前端真实态请求 404，页面提示缺 `campusId/departmentId/majorCode`，表单全空。另有前端缺陷：工作台注入的 props 默认空数组是 truthy，遮蔽了后端字典，下拉只剩业务记录聚合出的裸 ID。

**修复**：
- 新增 `EduMetaController`（`GET /api/edu/meta/options`，权限 `edu:academic:read|edu:admission:read|edu:student:read`）与 `EduMasterDataService.metaOptions()`，返回 campuses/departments/majors/grades/terms（含 id/code/name/label/关联键）与 `currentTerm`；学期只返回非 CLOSED；保留全部 master 接口。
- 新增迁移 `V7__edu_org_master.sql`：`edu_department`、`edu_major` 建表 + 唯一索引 + tnt_demo/tnt_edu 种子（信息工程学院/财经管理学院、大数据技术/大数据与会计）。
- 前端 `web/edu/src/api.js` 真实态改走 `/api/edu/meta/options`；`web/edu/src/meta.js` 用 `firstFilled()` 忽略空数组，`App.vue` 去掉“真实模式不 bootstrap”的短路。

**修复后证据**（管理员令牌经 8080）：

```
GET /api/edu/meta/options  -> code OK
campuses 2  ['丰麟示范学院·浦东校区', '丰麟示范学院·松江校区']
departments 2 ['信息工程学院', '财经管理学院']
majors 2    ['大数据技术', '大数据与会计']
grades 3    ['2026 级', '2025 级', '2024 级']
terms 2     ['2026-2027 学年第二学期', '2026-2027 学年第一学期']
currentTerm 2026-2027-1
```

三类表单真实创建（全部经网关 8080）：

| 表单 | 请求 | 结果 |
| --- | --- | --- |
| 招生计划 | `POST /api/edu/admissions/plans` | `plan_d3271218101d4820 / PLN2026FALL000001`，DRAFT，majorName=大数据技术 |
| 班级 | `POST /api/edu/academic/classes` | `CLS-GAP-0921 / 2026 级大数据技术闭环验证班`，status=OPEN |
| 学籍建档 | `POST /api/edu/students` | `stu_7344c0471ae047e0 / 2026510201000001`，ENROLLED；列表回读 `name=李闭环`、`majorName=大数据技术` |

页面级（浏览器实测 `/apps/edu`）：新建计划弹窗「校区」显示 `丰麟示范学院·浦东校区/松江校区`、「院系」`财经管理学院/信息工程学院`、「专业」`大数据技术/大数据与会计`；选择“松江校区 + 信息工程学院 + 大数据与会计”保存成功，提示“招生计划 PLN2026FALL000002 已创建（草稿）”，列表由 1 条变 2 条。

**结论**：闭环。

## 2. 物流 TMS 主数据 404 与派车员 403

**修复前**：前端请求 `GET /api/scm/tms/meta` 得 404（`e67e72a` 只存在 `/tms/meta/drivers`、`/tms/meta/carriers`）；`TMS_DISPATCHER` 只有 `scm:tms:order:write/dispatch:write`，缺读权限，订单池/派车单/车辆/班次全 403；控制塔 KPI 的 `/api/scm/freight/calcs`、`/api/scm/freight/reconciliations` 亦 403。

**修复**：
- 新增 `GET /api/scm/tms/meta` 聚合（网点 `scm_warehouse` 按站点范围、客户按订单聚合去重、承运商、车辆、司机、线路、班次），权限 `scm:tms:read|order:read|dispatch:read|vehicle:read|shift:read`；`/meta/drivers`、`/meta/carriers` 原样保留。
- `V131__tms_role_read_permissions.sql`：`TMS_DISPATCHER` 补 `order:read/dispatch:read/vehicle:read/shift:read/alert:read/geofence:read`；`FLEET_MANAGER`、`DRIVER` 同步补读权限。
- `V133__tms_control_tower_freight_read.sql`：`TMS_DISPATCHER`、`FLEET_MANAGER` 补 `scm:freight:calc:read`、`scm:freight:recon:read`（回归中浏览器网络面板捕获的两个 403）。
- `industry-suites/logistics/roles.yaml` 与 IAM 种子测试断言同步。

**修复后证据**（`zhangsan` 持有 `TMS_DISPATCHER`，经 8080）：

```
GET /api/scm/tms/meta                     -> 200
sites 2 / customers 1 / carriers 3 / vehicles 1 / drivers 3 / lanes 3 / shifts 1
GET /api/scm/freight/calcs?...            -> 200（修复前 403）
GET /api/scm/freight/reconciliations?...  -> 200（修复前 403）
```

建单派车闭环（同一令牌）：`POST /api/scm/tms/orders` → `TMS20261221000002`（DRAFT，totalWeight 200）→ `submit` → SUBMITTED → `confirm` → CONFIRMED → `POST /api/scm/tms/dispatches` → `DSP20261221000002`（vehicleId=`veh_e0f6baf182e94101`，driverId=`drv_demo_001`，routeMode=SINGLE）。

页面级（浏览器实测 `/apps/tms`，`zhangsan` 登录）：侧栏“主数据 2 网点 · 3 承运商 · 3 线路”，网点/客户下拉有值，“车辆与班次”显示车辆 1 台，新建运输订单表单可打开，页面无 403/404 文案。

**结论**：闭环（页面网络层残留的运费 KPI 403 已由 V133 消除，改后以 HTTP 200 复验）。

## 3. 统一搜索垂直对象 0 命中

**修复前**：索引类型 `cln.patient`、`scm.waybill` 已定义，但本地栈未把域事件投递给搜索中台（cln 未注入 `FL_EVENTS_TRANSPORT`、`FL_CLN_EVENT_SUBSCRIBERS`；scm 订阅为空），也无法回填历史数据 → 真实链路 0 命中。

**修复**：
- `scripts/start-local.sh`：cln 启动前注入 `FL_EVENTS_TRANSPORT` 与 `FL_CLN_EVENT_SUBSCRIBERS=http://localhost:8102/internal/events`（用后 unset）；`FL_SCM_EVENT_SUBSCRIBERS` 默认改为搜索中台 `/internal/events`。事件 topic `fl.search.document.changed.v1`，按 docId+version 幂等。
- 新增启动回填：`ClnSearchBackfillRunner` / `ScmSearchBackfillRunner`（`fl.search.backfill.enabled`，异常仅告警）+ `PatientService.reindexAll()` / `ScmTmsOrderService.reindexAll()`，按租户遍历重投索引事件。
- 管理端重建：搜索服务已有索引任务接口（`IndexTaskRequest[mode=FULL_REBUILD]`，测试日志可见），运维可直接触发全量重建，无需重启。

**修复后证据**（经网关 8080，`q=` 参数）：

| 身份 | `cln.patient`（张三丰） | `scm.waybill`（TMS2026） |
| --- | --- | --- |
| 管理员（PLATFORM_ADMIN，数据范围 ALL） | 2 条 | 2 条（含新建 `TMS20261221000002`） |
| 员工 zhangsan（SELF） | 0 条（ACL 预期，非自己建档） | 2 条（自己建的运单） |

新建运单无需回填即可被管理员检索到，说明 `fl.search.document.changed.v1` 实时投递链路已生效；启动日志另有“统一搜索患者索引回填完成：0 条”（空库启动，证明 Runner 执行）。

**结论**：闭环。

## 4. 挂号列表患者姓名、科室、医生为空

**修复前**：挂号/就诊/号源查询只回 `patientId`、`departmentId`、`doctorId`，页面显示 ID 与“/”。

**修复**：
- `ClnDtos.VisitView` 增加 `patientName/departmentName/doctorName`，`SlotView` 增加 `campusName/departmentName`，契约同步扩展（仅新增字段）。
- `RegistrationService` 列表/详情/创建/重复挂号/幂等重放/改约统一走 join（`cln_patient`、`cln_department`、`cln_schedule_slot`，`COALESCE(d.name, r.department_id)`、`COALESCE(s.doctor_name, r.doctor_id)` 兜底）。
- `ScheduleService`、`VisitService` 同步 join；新增 `V10__cln_org_dictionary.sql`（院区/科室字典）。
- 顺带补齐回归发现的权限缺口 `V132__cln_registration_create_permission.sql`：`CLN_REGISTRATION_CLERK` 增 `cln:registration:create`（控制器要求 create|self，原先只有 write，挂号员提交 403）。

**修复后证据**（经 8080，管理员令牌）：

```
GET /api/cln/registrations?date=2026-12-21
  REG20261221000002  张三丰 / 内科 / 王明（IN_VISIT）
  REG20261221000001  张三丰 / 内科 / 王明（REGISTERED）
GET /api/cln/visits
  VIS20261221000001  张三丰 / 内科 / 王明
```

页面级（浏览器实测 `/apps/cln` 挂号记录）：首行“张三丰 | 内科 / 王明”，不再出现 patientId 或“/”（截图 `/data/tool/browser_outputs/registration_records.jpg`）。

**结论**：闭环。

## 5. 旧令牌失效后页面仍保留操作按钮

**修复**：
- 工作台 `web/workbench/src/api.js` 增加 `onAuthError` 注册点，`401`/`FL100401`/`FL100403` 统一回调；`router.js` 注册处理器：`logout()` + 跳 `/login?redirect=…`。
- `ClnAppView`、`PosAppView`、`ExpenseAppView` 壳层把 `onAuthError` 下发给微应用，自身也清理会话并跳登录。
- 报销 `web/expense-app/src/main.js`：`authExpired` 状态下 `canSubmit=false`、清空员工信息、显示失效提示；医疗 `web/cln`、`web/pos` 的 api 客户端在 401/`FL100401` 时回调，`App.vue` 用 `sessionExpired` 收起权限与操作入口并显示失效面板（业务错误码如 `FL210209`、`FL110602` 不误触发）。

**修复后证据**：
- 单元测试：`web/workbench/src/__tests__/auth-expiry.spec.js` 4 例（401、`FL100403` 触发；`FL110602` 与成功不触发）；`web/cln/src/__tests__/api.spec.js` 新增 2 例。
- 运行时：管理端重新分配角色触发令牌版本 bump 后，旧令牌请求返回 `FL100401 登录态已失效`；浏览器用旧会话打开 `/workbench` 自动跳转 `/login`，页面无工作台操作按钮。

**结论**：闭环（要求覆盖的工作台 + 报销/医疗/POS 壳层均已处理）。

## 6. P3 其他页面同类空字段排查

按“同类查询侧缺 join”排查，未扩大重构：

| 页面 | 修复前 | 修复后 |
| --- | --- | --- |
| 医疗·号源列表 | 仅 campusId/departmentId | 新增 `campusName`、`departmentName`（join `cln_campus`/`cln_department`） |
| 医疗·就诊列表 | 仅 patientId/departmentId/doctorId | 新增 `patientName`、`departmentName`、`doctorName`（join 患者 + 挂号→号源取医生） |
| 教育·招生计划列表 | 仅 campusId/departmentId/majorCode | 后端补 `majorName`；校区/院系中文名由前端字典（第 1 条修复）解析 |
| 教育·学籍列表 | — | 实测返回 `name`、`majorName` 等字段完整 |

**结论**：已按同类问题收敛，未发现新的空字段页面。

---

## 测试与构建

后端（`mvn -B -o -pl domains/edu,domains/cln,domains/scm,platform/iam,platform/search test`，最终一次）：

```
fl-mid-iam     Tests run: 57, Failures: 0, Errors: 0, Skipped: 0
fl-mid-search  Tests run: 26, Failures: 0, Errors: 0, Skipped: 0
fl-biz-scm     Tests run: 55, Failures: 0, Errors: 0, Skipped: 0
fl-biz-cln     Tests run: 36, Failures: 0, Errors: 0, Skipped: 0
fl-biz-edu     Tests run: 31, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS（合计 205 例）
```

新增/加强用例：`EduMasterDataTest.metaOptionsAggregateCampusDepartmentMajorGradeAndTerm`、`ScmMasterDataTest.tmsMetaAggregatesSitesCustomersCarriersLanesVehiclesDriversShifts`、`ScmTmsMvpTest.searchBackfillRepublishesExistingWaybills`、`ClnRegistrationViewAndBackfillTest`（3 例）、`VerticalSuitePermissionSeedTest`（V131/V133 断言）。

前端：

| 应用 | 单元测试 | 构建 |
| --- | --- | --- |
| workbench | 84/84 通过 | 成功 |
| edu | 66/66 通过 | 成功 |
| tms | 39/39 通过 | 成功 |
| cln | 48 通过 / 1 失败（基线既有，见下） | 成功 |
| pos | 71/71 通过 | 成功 |

`cln` 的 1 例失败为 `src/__tests__/mock-flow.spec.js`「挂号→…→生成费用」，在基线 `e67e72a` 的干净工作树复跑同样失败（46 通过 / 1 失败），非本轮引入，属演示数据层缺陷，未在本轮修复。

## 未闭环与说明（如实标注）

1. **员工账号无院区声明**：员工（如 zhangsan）无 campus claim，网关会剥离客户端 `X-FL-Campus`，因此员工侧新建患者/号源仍返回 403。本轮以管理员账号完成建档与挂号，员工侧用于验证搜索 SELF 数据范围。属既有会话声明设计，未在本轮改动。
2. **搜索启动回填在空库为 0 条**：H2 栈是每次启动的新库，日志“回填完成：0 条”只证明 Runner 执行；有数据场景由集成测试（`reindexAll` 新增 `fl.search.document.changed.v1` 事件）与实时事件命中共同证明。生产首次部署后建议触发一次全量重建或等待启动回填。
3. **教育招生计划接口仍要求 `majorName`**：后端校验要求显式传 `majorName`（前端由字典提供，页面创建正常）。为保持契约兼容未改后端校验。
4. **401 处理未覆盖 edu/tms 微应用自身请求**：本轮按任务要求覆盖工作台与报销/医疗/POS 壳层；edu、tms 页面内的 401 目前只在各自 api 客户端抛错，不会主动收起入口（后续可复用同一 `onAuthError` 机制）。
5. **TMS 班次展示**：页面“今日暂无班次”是因为种子班次日期为 2026-12-22（非今日 2026-12-21），属数据日期差异，不是字段缺失。

## 复现方式（本地 H2 栈）

```bash
# 1) 装依赖与起栈（脚本在仓库内）
scripts/start-local.sh
# 2) 管理端安装行业套件（education / healthcare / logistics，mode=PRODUCTION）
curl -X POST http://localhost:8090/api/admin/tenants/tnt_demo/suite-installations \
  -H "Authorization: Bearer <admin-token>" -H 'Content-Type: application/json' \
  -d '{"suiteCode":"logistics","mode":"PRODUCTION"}'
# 3) 前端
npm run dev -w @fenglin/workbench   # 5173
```

关键验证命令示例：

```bash
# 教育主数据
curl -H "Authorization: Bearer $T" -H "X-FL-Tenant: tnt_demo" \
  http://localhost:8080/api/edu/meta/options
# TMS 主数据（派车员）
curl -H "Authorization: Bearer $T" http://localhost:8080/api/scm/tms/meta
# 统一搜索
curl -H "Authorization: Bearer $T" "http://localhost:8080/api/search?q=TMS2026&types=scm.waybill"
# 挂号列表
curl -H "Authorization: Bearer $T" "http://localhost:8080/api/cln/registrations?date=2026-12-21"
```

---

# 复测轮（补丁 0002，基于 0001）

复测暴露 3 个必须闭环的点 + 1 条设计行为记录，全部在 `0001` 之上修复；提交 `6a13404`，补丁 `0002-retest-gap-close.patch`，报告更新为 `0003-retest-report.patch`。应用顺序：`0001` → `0002` → `0003`。

## A. 教育收费项目生效日期

**修复前**：表单未给「生效日期」默认值（提交空串），后端 `effectiveFrom` 空串被拒绝，返回 `400 FL100400 effectiveFrom不能为空`；无收费项目导致招生计划连带提示「请填写 feeStandardItemId」。

**修复**：
- 前端 `FeeItemsView`：「生效日期」默认今日（`todayText()`）、标必填、纳入提交校验；必填提示改为中文字段名。
- 后端 `EduSupport.requireDate(value, field, label)` 增中文标签重载，`TuitionService` 生效/失效日期分别提示「生效日期 / 失效日期」并回显契约字段名；失效日期留空按未设置处理（可选）。
- 收费项目视图补 `refundRuleCode`、`effectiveFrom`、`effectiveTo`（此前列表「有效期」列空白，同属 P3 空字段）。
- `AdmissionPlansView`：必填提示改中文标签，无收费项目时提示「请先到收费项目新建（含生效日期）」。

**修复后真实返回**（经网关 8080，管理员令牌）：

```
POST /api/fin/education/fee-items  {"effectiveFrom":""}
 -> 400 {"code":"FL100400","message":"生效日期不能为空（字段 effectiveFrom）"}

POST /api/fin/education/fee-items  {"itemCode":"FEE-GAP-01","term":"2026-2027-1",
  "level":"HIGHER_VOCATIONAL","majorCode":"510201","amount":6800,
  "invoiceType":"FINANCIAL_RECEIPT","effectiveFrom":"2026-12-21"}
 -> 200 {"feeItemId":"fee_0896959f2a1f4df0","itemCode":"FEE-GAP-01",
         "effectiveFrom":"2026-12-21","effectiveTo":null,"refundRuleCode":null}

POST /api/edu/admissions/plans (feeStandardItemId=fee_0896959f2a1f4df0)
 -> 200 {"planNo":"PLN2026FALL000001","majorName":"大数据技术",
         "feeStandardItemId":"fee_0896959f2a1f4df0","status":"DRAFT"}
```

页面级（浏览器实测 `/apps/edu` 收费项目）：新建弹窗「生效日期」默认 `2026-12-21`，保存后提示「收费项目 FEE-UI-01 已创建」，列表新增一行且有效期列显示 `2026-12-21 → —`。

**结论**：闭环。

## B. TMS 客户主数据

**修复前**：`GET /api/scm/tms/meta` 的 `customers` 仅由历史运单快照聚合，新租户/新库为 `[]`，建单被拦「请选择接单网点与客户」。

**修复**：
- 新增迁移 `V10__scm_customer_master.sql`：`scm_customer` 客户主数据（`source` 区分 CRM/SCM）+ tnt_demo 三个客户种子。
- 新增 `ScmCustomerDirectory`：读取顺序 **CRM 客户域（`fl.scm.crm-base-url`，服务间调用，失败仅告警）→ SCM 客户主数据（CRM 来源优先）→ 运单快照兜底**；`ScmMasterDataService.meta()` 改用该目录。
- 前端 TMS 已有 `meta.customers` 消费逻辑，无需改动即可渲染下拉。

**修复后真实返回**（派车员 zhangsan 令牌）：

```
GET /api/scm/tms/meta -> 200
sites 2 / customers 3 / carriers 3 / drivers 3 / lanes 3
customers:
 [{"id":"cus_demo_001","name":"丰麟回归客户","contactName":"李经理"},
  {"id":"cus_demo_002","name":"华东制造集团","contactName":"陈主管"},
  {"id":"cus_demo_003","name":"星河零售连锁","contactName":"周经理"}]
```

建单→提交→确认→派车（同一派车员令牌，车辆/班次由管理员建档）：

```
POST /api/scm/tms/orders   -> TMS20261221000001 DRAFT (customerName 丰麟回归客户)
POST .../submit {version:0} -> SUBMITTED v1
POST .../confirm {version:1} -> CONFIRMED v2
POST /api/scm/tms/dispatches -> DSP20261221000001
   {"vehicleId":"veh_de4994c8b0af4f36","driverId":"drv_demo_001","dispatchDate":"2026-12-22"}
```

页面级（浏览器实测 `/apps/tms`，zhangsan）：新建运输订单客户下拉三项中文名，可选中「华东制造集团」，页面无「请选择接单网点与客户」提示。

**结论**：闭环（CRM 实时读取受 `fl.scm.crm-base-url` 控制；本地栈未部署 CRM，已验证回落链路）。

## C. 挂号列表科室显示 D001

**根因**：号源表单的院区/科室是可自由输入的 datalist，复测时手填 `D001`；挂号科室继承号源，联表按 `id` 匹配不到就回退显示原始标识。

**修复**：
- 新增 `GET /api/cln/org/options`（院区/科室/医生字典，院区按数据范围裁剪）。
- 号源写入按 **id 或 code** 归一化为 id；字典未登记返回 `FL210111 科室不存在：D001，请从科室字典选择…`（不再落库裸标识）。
- 挂号/号源/就诊联表在 id 命中失败后按 `code` 兜底匹配，保证历史数据也能显示中文名。
- 前端：号源表单院区/科室改为字典下拉（按院区联动），`App.loadOrg` 合并字典接口，避免无当日号源时下拉为空。

**修复后真实返回**（管理员令牌）：

```
GET /api/cln/org/options -> 200
campuses    [("cmp_xh","丰麟示范医院·徐汇院区"),("cmp_demo_001","丰麟示范医院·总院")]
departments [("dep_info","DEP-INF","信息科"),("dep_internal","DEP-INT","内科"),
             ("dep_pediatrics","DEP-PED","儿科"),("dep_surgery","DEP-SUR","外科")]

POST /api/cln/schedule-slots {"departmentId":"DEP-INT"} 
 -> 200 {"departmentId":"dep_internal","departmentName":"内科","campusName":"丰麟示范医院·徐汇院区"}

POST /api/cln/schedule-slots {"departmentId":"D001"}
 -> 400 {"code":"FL210111","message":"科室不存在：D001，请从科室字典选择（如不显示请联系管理员维护组织字典）"}

GET /api/cln/registrations?date=2026-12-21
 -> {"registrationNo":"REG20261221000001","patientName":"张三丰",
     "departmentId":"dep_internal","departmentName":"内科","doctorName":"王明"}
```

页面级（浏览器实测 `/apps/cln`）：号源弹窗院区/科室为下拉（徐汇院区下仅显示本院区科室），挂号记录行显示「张三丰 | 内科 / 王明」（截图 `/data/tool/browser_outputs/registration_records.jpg`、`generate_schedule_dialog.jpg`）。

**结论**：闭环。

## D. 教育校区字典按院区范围裁剪（设计行为记录）

- 现状：`PLATFORM_ADMIN/TENANT_ADMIN/EDU_ADMISSION_MANAGER/EDU_ACADEMIC_MANAGER/FINANCE_*` 为全院区角色；其余角色只返回 `X-FL-Campus/Campuses` 声明的院区，未声明则为空。未放开数据范围（避免越权）。
- 可读提示：真实模式下 `meta.campuses` 为空时，教育页展示「未分配院区，请联系管理员。当前账号的院区数据范围为空…」。
- 实测：员工 zhangsan 追加 `EDU_TEACHER`（非全院区角色）且无院区声明时 `GET /api/edu/meta/options` 返回 `campuses 0 / departments 2 / majors 2`；前端单测 `App.spec.js` 新增「真实模式下未分配院区给出可读提示」通过。

**结论**：按要求保留数据范围，仅补可读提示。

## 复测轮测试与构建

```
mvn -B -o -pl domains/cln,domains/scm,domains/edu test
fl-biz-scm Tests run: 55, Failures: 0, Errors: 0
fl-biz-cln Tests run: 39, Failures: 0, Errors: 0   （新增 ClnOrgDictionaryTest 3 例）
fl-biz-edu Tests run: 32, Failures: 0, Errors: 0   （新增生效日期校验 1 例）
BUILD SUCCESS
```

前端：edu 67/67 通过（新增院区提示 1 例）、cln 48 通过 + 1 例基线既有失败、tms 39/39 通过；`edu/cln/tms` 构建成功。

---

# 复测第二轮（补丁 0003，基于 0002）

本轮 1 个阻断 + 3 个小项，提交 `6e4a248`；补丁 `0003-retest2-gap-close.patch`（基于 `0002-retest-gap-close.patch`）。应用顺序：`0001` → `0002` → `0003`。

## E. P0 物流建单时间格式

**根因**：`web/tms/src/components/OrderModule.vue` 直接把 `datetime-local` 的无时区值拼成 `2026-12-22T09:00:00` 提交，后端 `ScmTmsSupport.timestamp` 只接受 `Instant.parse`（必须带 Z），因此建单 400。

**修复**：
- 前端 `format.js` 新增 `toUtcIso()`：按浏览器本地时区解析后转 `toISOString()` 并去掉毫秒，统一输出 `2026-12-22T01:00:00Z`。覆盖建单提货/送达、派车窗口、交车/完成时间、司机班次起止。
- 后端 `ScmTmsSupport.timestamp` 改为三段解析：`OffsetDateTime.parse`（兼容 `Z` 与 `+08:00`）→ `LocalDateTime.parse` 按租户时区解释（`-Dfl.scm.tenant-zone` / `FL_SCM_TENANT_ZONE`，缺省 JVM 时区）→ 失败抛可读错误，写明三种可接受格式。
- 新增测试：`ScmTmsMvpTest.orderAcceptsOffsetAndZoneLessTimestamps`（无时区 + 偏移量均 200，非法值 400 且提示含 ISO-8601）、`web/tms/src/format.spec.js`（2 例）。

**修复后真实返回**（经网关 8080）：

```
POST /api/scm/tms/orders  无时区 09:00 + 偏移 19:00+08:00
 -> 200 TMS20261221000001
    requiredPickupAt=2026-12-22T01:00:00Z   requiredDeliveryAt=2026-12-22T11:00:00Z

POST /api/scm/tms/orders  requiredPickupAt="22/12/2026 09:00"
 -> 400 FL230102：最早提货时间 必须为 ISO-8601 时间（如 2026-12-22T09:00:00Z、
    2026-12-22T17:00:00+08:00，或省略时区按租户时区 2026-12-22T09:00:00）：22/12/2026 09:00
```

派车员全链路（zhangsan，TMS_DISPATCHER）：`TMS20261221000002`（UTC 时间入参）→ `submit` SUBMITTED v1 → `confirm` CONFIRMED v2 → `DSP20261221000001`（veh_c3067a73fead4ac3 / drv_demo_001）。

**结论**：闭环。

## F. P2 POS 列表行退货空弹窗

**根因**：列表接口只返回订单汇总（无 `lines`/可退数量），行内「退货」直接把汇总对象塞进弹窗，弹窗内明细为空。

**修复**：`PosOrderList.openRefund` 改为先 `client.order(order.id)` 拉详情，成功后再打开弹窗；失败时 `toast` 提示「无法打开退货：…。请先打开订单详情后重试」，不再出现空弹窗。

**验证**：
- 单测 `web/pos/src/components/pos/PosOrderList.spec.js` 2 例：点击退货调用 `order(id)` 且弹窗渲染商品行；详情失败时 emit toast 含「请先打开订单详情」。
- 页面实测（http://localhost:5190）：订单列表 3 行，点击首行「退货」弹出「退货冲正」对话框，显示 `SO-20261221-0002 · 已支付 ¥1,005.10 · 已退 ¥151.05` 与商品明细「蓝牙降噪耳机 Air / SKU-1004 / 可退 1」，退款合计 ¥854.05。

**结论**：闭环。

## G. 权限补齐（TENANT_ADMIN / FINANCE_MANAGER）

**修复**：`V134__tenant_admin_vertical_permissions.sql`
- `TENANT_ADMIN` 补齐全部 `cln:*`（按既有权限码 `INSERT ... SELECT` + `NOT EXISTS` 幂等）；
- `FINANCE_MANAGER` 补 `fin:education:read`（**只读**；首版曾按 `fin:education:%` 授权导致财务经理可改收费项目，已收紧为单码）。
- 种子测试加断言：TENANT_ADMIN 持有全部 cln:* 且数量等于字典中 cln:* 总数；FINANCE_MANAGER 含 `fin:education:read` 且不含 `fin:education:write/refund`。

**修复后真实返回**：

```
TENANT_ADMIN   GET /api/cln/patients      -> 200（修复前 403）
TENANT_ADMIN   GET /api/cln/org/options   -> 200
FINANCE_MANAGER GET /api/fin/education/fee-items -> 200
FINANCE_MANAGER POST /api/fin/education/fee-items -> 403 FL100403 无权限访问该资源：fin:education:write
```

**结论**：闭环。

## H. 实名建档证件前置校验

**修复**：`PatientView` 建档表单「证件类型 / 证件号」标必填，号段按类型给出示例提示（身份证 18 位末位可为 X、护照/就诊卡 4-64 位字母数字等）；提交前本地校验，缺失或格式不符直接给出中文提示，不再提交到后端才 500/400。

**结论**：闭环（前端校验 + 既有后端 `idInvalid` 兜底）。

## 本轮测试与构建

```
mvn -B -o -pl platform/iam,domains/scm,domains/cln test
fl-mid-iam  57 / fl-biz-scm 56 / fl-biz-cln 39  全部通过，BUILD SUCCESS
```

前端：tms 41/41（新增时间格式 2 例）、pos 73/73（新增退货 2 例）、cln 48 通过 + 1 例基线既有失败；`tms/pos/cln` 构建全部成功。

---

# 复测第三轮（补丁 0004，基于 0003）

本轮 1 个阻断 + 2 个小项，提交 `ec1acc7`；补丁 `0004-retest3-gap-close.patch`（基于 `0003-retest2-gap-close.patch`）。应用顺序：`0001` → `0002` → `0003` → `0004`。

## I. DEF-05 派车被「司机准驾车型未登记」阻断

**根因**：司机主数据（`scm_tms_driver`）已有 `driver_license_type`，但班次创建只接受请求体显式传入，页面「新建司机班次」没有该字段 → 班次行 `driver_license_type` 为空 → `assign` 无条件校验直接 409，任何班次都派不了车。

**修复**：
- 迁移 `V11__tms_driver_license_and_site_geo.sql`：司机主数据新增 `license_class`（A1/A2/B1/B2/C1…）与 `license_valid_to`，按既有列回填并补演示司机有效期（drv_demo_001 A2→2029-12-31 等）。
- `/meta` 与 `/meta/drivers` 详情返回 `licenseClass` / `licenseValidTo`。
- 班次创建：请求未带准驾资质时，从司机档案带出准驾车型与有效期。
- `assign` 校验（`assertQualified`）：从业资格过期仍拦截；**班次未登记且司机档案也未登记 → 默认宽松放行并记 WARN**（可用 `-Dfl.scm.tms.driver-license-strict=true` 开强校验，此时提示“请在司机主数据补 license_class（如 A1/A2/B1/B2/C1）或在班次填写准驾车型”）；班次与司机档案车型不一致 → 拦截并列出差异。
- 前端「新建司机班次」新增准驾车型下拉与驾驶证/资格有效期，选司机自动带出；司机下拉展示「· 准驾 A2」。

**修复后真实返回**（经网关 8080，派车员令牌）：

```
GET  /api/scm/tms/meta      -> 200 drivers[0] = drv_demo_001 licenseClass=A2 licenseValidTo=2029-12-31
POST /api/scm/tms/driver-shifts {"driverId":"drv_demo_001", 不带准驾字段}
 -> 200 dsf_58f7fe79eb5c40a1 driverLicenseType=A2 qualificationValidTo=2029-12-31 status=PLANNED
POST /api/scm/tms/dispatches/{dsp}/assign
 -> 200 status=ASSIGNED vehicleNo=沪B-R4A01 version=1
        lines[0] = {orderNo: TMS20261221000001, shipmentNo: SHP-202612-0003}
```

**结论**：闭环，派车成功并回写 `shipmentNo`。

## J. DEF-06 网点缺城市导致建单失败

**根因**：`scm_warehouse` 没有城市/经纬度列，TMS 主数据把 `city` 硬编码为 `null`，前端选择网点带不出城市，后端 `requireAddress` 抛「提货地址无法解析坐标」。

**修复**：`V11` 为网点补 `city`/`lat`/`lng` 并填演示坐标（上海 31.2304/121.4737、苏州 31.2989/120.5853、南京 32.0603/118.7969）；`TmsSite` 增加 `lat`/`lng`，主数据返回城市与坐标；`requireAddress` 拆成「缺详细地址 / 缺城市 / 缺经纬度」三条字段级提示，不再用「无法解析坐标」笼统报错。

**修复后真实返回**：

```
GET /api/scm/tms/meta
 -> sites = [('wh_demo_001','上海',31.2304,121.4737), ('wh_demo_002','苏州',31.2989,120.5853)]
POST /api/scm/tms/orders（地址城市/坐标由网点带出）
 -> 200 TMS20261221000001 DRAFT
```

**结论**：闭环。

## K. DEF-07 详情时间按 UTC 显示

**根因**：`timeText()` 直接 `replace('T',' ').slice(0,16)` 截取 UTC 串，本地 08:00 提交后显示成 00:00。

**修复**：`timeText()` 改为按浏览器本地时区还原 `YYYY-MM-DD HH:mm`；新增 `toLocalInput()` 供派车窗口回填 `datetime-local`（提交仍走 `toUtcIso()` 转 UTC）。纯日期与非法值降级展示。

**修复后效果**：`2026-12-23T01:00:00Z` → 本地 `2026-12-23 09:00`；`toUtcIso(toLocalInput(iso))` 往返一致（2 例单测覆盖）。

**结论**：闭环。

## 本轮测试与构建

```
mvn -B -o -pl domains/scm test        -> 58 通过，BUILD SUCCESS（新增 2 例）
cd web/tms && npx vitest run          -> 43 通过（新增 2 例）
cd web/tms && npm run build           -> 成功（tms-app.js 631.88 kB / gzip 141.15 kB）
```

## L. 页面实测发现并修复的连带问题（主数据归一化丢字段）

页面复验班次弹窗时，准驾车型仍显示「未登记」：`backend.normalizeMeta` 与 `api.js` 的分源兜底映射把
`licenseClass`/`licenseValidTo` 丢弃，选中司机后带不出资质（同时有效期回退成了从业资格日期）。
补齐两处映射并新增 1 例归一化单测；修复后页面弹窗自动带出 **A2** 与 **2029-12-31**。

页面级证据（http://localhost:5173/apps/tms，platformadmin）：
- 「车辆与班次」→「+ 新建班次」：司机张建国、准驾 A2、有效期 2029-12-31（PASS）
- 派车单 DSP20261221000001 详情：状态「已派车」，承运订单 TMS20261221000001 → SCM 运单 SHP-202612-0003（PASS）
- 今日司机班次列表：drv_demo_001 准驾 A2（PASS）

本轮最终测试：scm 58 通过；tms 44 通过（新增 3 例）；tms 构建成功。补丁 `0004` 已包含上述修正。

## M. DEF-08 派车员缺班次写权限（建班次 403）

**现象**：TMS_DISPATCHER（张三）在「车辆与班次」页新建司机班次，接口 `POST /api/scm/tms/driver-shifts`
返回 `FL100403 无权限访问该资源：scm:tms:shift:write`。

**根因**：V131 只按职责补齐了调度员的读权限（order/dispatch/vehicle/shift/alert/geofence read），
班次写权限仍只授予 PLATFORM_ADMIN；班次排班属调度职责，属权限模型漏项而非设计约束。

**修复**：
- 新增迁移 `V135__tms_dispatcher_shift_write.sql`：为 `TMS_DISPATCHER` 授予 `scm:tms:shift:write`
  （`INSERT ... WHERE NOT EXISTS` 幂等，仅补此一个权限点）。
- `industry-suites/logistics/roles.yaml`：TMS_DISPATCHER 权限清单补 `scm:tms:shift:write`（13 → 14）。
- `VerticalSuitePermissionSeedTest` 增加断言 `TMS_DISPATCHER` 持有 `scm:tms:shift:write`。

**复验（真实接口，zhangsan / TMS_DISPATCHER，tenant tnt_demo）**：
- 登录后 `permissions` 含 `scm:tms:shift:write`；
- `POST /api/scm/tms/driver-shifts` → **200**，返回 `driverName=张建国`、`driverLicenseType=A2`、
  `qualificationValidTo=2029-12-31`（此前 403）。
- `mvn -pl platform/iam test -Dtest=VerticalSuitePermissionSeedTest` → 2 通过。

**结论**：闭环。

## N. DEF-09 指派弹窗班次下拉仍按 UTC 显示

**现象**：指派弹窗「司机班次」选项显示 `00:00-10:00`（本地 08:00-18:00 的班次）。

**根因**：`DispatchModule.vue` 选项标签直接 `shift.startAt.slice(11, 16)` 截取 UTC 字符串，
未走 DEF-07 的本地化通道。

**修复**：`format.js` 新增 `timeOfDay()`（内部复用 `timeText()` 的本地时区还原，仅取 `HH:mm`，
空值降级 `—`）；指派弹窗改用 `timeOfDay(shift.startAt)-timeOfDay(shift.endAt)`；新增 1 例单测
（东八区下 `2026-12-22T00:00:00Z` → `08:00`）。

**页面证据（http://localhost:5173，zhangsan）**：派车单 DSP20261221000002「指派车辆与司机」弹窗，
司机班次下拉显示「张建国 · **08:00-18:00**」，不再是 00:00-10:00（PASS）。

**结论**：闭环。

## O. DEF-10 派车后「回写待同步」「订单详情待派车」

**现象**：指派成功后派车单详情「回写」列仍为「待同步」；订单详情车辆/司机仍为「待派车」。

**根因（两处均为投影缺失，非事件延迟）**：
1. 派车单详情 DTO `TmsDispatchDetail` 只含 dispatch/lines/route/stops/segments，**没有 shipments 字段**；
   前端 `detail.shipments?.find(...)?.assignmentSynced` 恒为 undefined → 永远「待同步」。
   实际上 assign 已在同一事务写入 `shipment_id`/`shipment_no` 并回写 SCM-04 车辆/司机。
2. 订单详情 DTO `TmsOrderDetail` 只有 order/lines，**没有 shipment 快照**；前端 `detail.shipment` 恒为 null
   → 车辆/司机显示「待派车」。另：班次表单未提交 `driverName` 时后端以 driverId 落库，
   运单 `driver` 会被写成 `drv_xxx`，派车单/运单上的司机展示不友好。

**修复**：
- `TmsDispatchLine` 增加 `assignmentSynced`（`shipmentId` 与 `shipmentNo` 齐备即 true），
  `GET /api/scm/tms/dispatches/{id}` 与 assign 响应如实返回回写状态。
- `TmsOrderDetail` 增加 `shipment`（SCM-04 运单快照：shipmentNo/vehicleNo/driver/status），
  订单详情在已派车后直接显示车辆、司机与运单号；未派车仍为 null。
- `createShift` 未带 `driverName` 时按主数据回查姓名（缺失才退回 driverId）。
- 前端：新增 `syncedOf(line)`（优先 `line.assignmentSynced`，历史/演示数据回退 shipments 投影），
  `backend.normalizeDispatchDetail` 保留明细布尔原值；新增 1 例归一化单测。
- 前端刷新链路已核实：assign 后 `refreshAfterAction()` 会重新 `GET` 派车单详情并刷新列表，
  订单详情每次打开均重新拉取，无需额外轮询。

**复验（真实接口 + 页面）**：
- assign → `200 ASSIGNED 沪B-R4A01 张建国`，响应 `lines[0].assignmentSynced=true`、
  `shipmentNo=SHP-202612-0003`；
- `GET /api/scm/tms/dispatches/dsp_f40ae8a9f6754103` → `lines[0].assignmentSynced=true`；
- `GET /api/scm/tms/orders/tms_cca0275481734a38` → `order.status=DISPATCHED`、
  `order.shipmentNo=SHP-202612-0003`、`shipment.vehicleNo=沪B-R4A01`、`shipment.driver=张建国`；
- 页面：派车单 DSP20261221000001 详情「回写」列 **已同步**；订单 TMS20261221000001 详情
  「车辆/司机 沪B-R4A01 张建国」「SCM 运单 SHP-202612-0003」（PASS）。

**结论**：闭环。

## 本轮测试与构建

```
mvn -B -o -pl domains/scm test                                   -> 58 通过，BUILD SUCCESS
mvn -B -o -pl platform/iam test -Dtest=VerticalSuitePermissionSeedTest -> 2 通过，BUILD SUCCESS
cd web/tms && npx vitest run                                     -> 46 通过（新增 2 例）
cd web/tms && npm run build                                      -> 成功（tms-app.js 632.44 kB / gzip 141.46 kB）
```

本地栈已重打包并重启 scm/iam 后复测：DEF-08 / DEF-09 / DEF-10 三项均按上述证据闭环，
补丁 `0005-retest4-gap-close.patch` 基于 `0004`，仅包含本轮三项修正与本节报告。

