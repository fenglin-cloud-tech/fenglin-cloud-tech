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
