# P46 垂直缺口补齐报告（SCM 主数据 / 搜索索引 / 教育主数据与退费审批）

- 仓库：`fenglin-cloud-tech`，基线 `main 82a0603`
- 分支状态：工作区改动未提交、未 push；未在 main 上 commit
- patch：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gaps/ops/patches/2026-12-21-p46-vertical-gaps.patch`（157 KB，`git apply --check --reverse` 通过）
- 文件数：**34**（修改 18 / 新增 16）

## 1. 变更清单

### 1.1 SCM：TMS 主数据与商品目录（8 个文件）

| 文件 | 说明 |
| --- | --- |
| `domains/scm/.../ScmMasterDataController.java` | 新增 `GET /api/scm/tms/meta/drivers`、`GET /api/scm/tms/meta/carriers`、`GET /api/scm/products` |
| `domains/scm/.../ScmMasterDataService.java` | 司机/承运商/商品查询；商品 LEFT JOIN 价格库取“当前有效最新价” |
| `domains/scm/.../ScmMasterDataDtos.java` | `TmsDriver` / `ScmProduct` / `ScmProductPage`，兼容 web/tms 与 web/pos 取值别名 |
| `db/migration/V9__tms_driver_master.sql` | 新增 `scm_tms_driver` 主表 + 唯一键 + `tnt_demo`/`tnt_second` 种子 |
| `db/postgresql/V103__scm_tms_driver_rls.sql` | 新表 RLS（ENABLE + FORCE + tenant policy） |
| `ScmTmsOrderService.java` | 运单创建/更新后发布搜索索引投影事件 |
| `ScmMasterDataTest.java` | 7 个用例：契约字段、租户/网点隔离、权限任一命中、分页、空结果、size 边界 |

契约对齐：
- 司机返回 `id/driverNo/name/phone/driverLicenseType/qualificationValidTo/siteId/status`，与 `web/tms` 取值一致。
- 承运商复用 SCM-04 `Carrier`，改走 TMS 权限点，调度员无需 `scm:logistics:read`。
- 商品返回 `skuCode/skuName/unit/category/barcode/salePrice/price/currency`，`size` 上限 200（POS 首屏 `size=200` 不再 400）。
- 权限采用“任一命中”：TMS、仓配、POS 三类角色可各取所需。

### 1.2 搜索中台：6 类垂直对象注册与索引生产者（8 个文件）

| 文件 | 说明 |
| --- | --- |
| `platform/search/.../V4__vertical_object_index_def.sql` | 注册 `cln.patient`(CLN-V01)、`cln.registration`(CLN-V02a)、`edu.student`(EDU-STU)、`edu.class`(EDU-ACA)、`scm.waybill`(SCM-TMS-01)、`crm.pos_order`(CRM-V01)，含字段模板/过滤字段/卡片模板 |
| `platform/eventbus/.../SearchIndexEvents.java` | 索引投影事件契约：topic `fl.search.document.changed.v1`，updated/deleted 两类事件，统一 docId 前缀与 ACL 字段 |
| `PatientService.java` / `RegistrationService.java` | 患者创建/更新、挂号创建/取消（墓碑）发布索引事件 |
| `StudentService.java` / `AcademicService.java` | 学生创建/更新、班级创建/更新发布索引事件 |
| `ScmTmsOrderService.java` | 运单创建/更新发布索引事件 |
| `CrmRetailPosService.java` | POS 订单创建发布索引事件 |
| `SearchVerticalObjectsTest.java` | 4 个用例：6 类对象检索/联想命中、四层 ACL、分页/空结果、事件投影与删除墓碑 |
| `SearchApiTest.java` | 注册表断言更新为 53 单元 / ≥65 对象 |

四层 ACL 沿用现有实现：租户（信封/`X-FL-Tenant`）→ 单元（`unit_code`）→ 数据范围（`ownerId`/`orgPath`）→ 权限码（`permissionCode`）。

### 1.3 教育：主数据接口与退费审批权限点（9 个文件）

| 文件 | 说明 |
| --- | --- |
| `EduMasterDataController.java` | `/api/edu/master/{campuses,semesters,grades,courses,classes}` 列表 + `/{id}` 详情 |
| `EduMasterDataService.java` | 只读查询；`tenant_id` 强制过滤；校区/班级按 `X-FL-Campus(es)` 数据范围下推；跨租户按 404 |
| `EduMasterDtos.java` | 5 类视图 + 通用分页 |
| `V6__edu_master_data.sql` | 新增 `edu_campus`/`edu_semester`/`edu_grade` 及索引；`tnt_demo`、`tnt_edu` 种子（含 2 课程、1 班级） |
| `V101__edu_master_rls.sql` | 3 张新表 PostgreSQL RLS |
| `EduMasterDataTest.java` | 5 个用例：列表/详情、分页、空结果、校区越权 403、跨租户 404/0 条、非法枚举 400 |
| `V128__edu_refund_approve_permission.sql` | 新权限 `edu:tuition:refund:approve`，绑定 PLATFORM_ADMIN/TENANT_ADMIN/FINANCE_MANAGER/FINANCE_ACCOUNTANT |
| `TuitionController.java` | 审批接口改为任一命中新/旧权限点，旧授权不失效 |
| `web/edu/{constants.js,permissions.js}` | 新增 `EDU_REFUND_APPROVE`；审批守卫接受 `edu:*refund*` 或历史 `fin:education:refund` |

权限目录同步：`platform/suite/src/main/resources/suite/permission-catalog.txt`、`industry-suites/education/{roles.yaml,suite.yaml}`；IAM 用例计数 106 → 107 并新增两条角色断言。

### 1.4 OpenAPI（4 个文件）

- `ecosystem/contracts/openapi/scm.yaml`：新增 `/api/scm/products` + `Product`/`ProductPage`，版本 0.3.0。
- `docs/vertical-prd/contracts/logistics.openapi.yaml`：新增 `/api/scm/tms/meta/drivers`、`/carriers` + `TmsDriver`/`TmsMetaCarrier`，版本 1.1.0。
- `docs/vertical-prd/contracts/education.openapi.yaml`：新增 `/api/edu/master/**` 10 个路径 + 10 个 schema；退费审批权限说明更新，版本 1.1.0。
- `docs/design-any/contracts/search.openapi.yaml`：登记 6 类垂直对象、索引事件写入路径与四层 ACL 口径，版本 1.1.0。

所有 4 份 YAML 已用 PyYAML 解析校验通过。

## 2. 测试命令与结果

```bash
export JAVA_HOME=~/tools/jdk-21.0.13.1+2
export PATH=$JAVA_HOME/bin:~/tools/apache-maven-3.9.9/bin:$PATH
mvn -o -pl platform/eventbus,domains/scm,domains/edu,domains/cln,domains/crm,platform/search,platform/iam,platform/suite test -fae
```

| 模块 | 用例数 | 结果 |
| --- | --- | --- |
| fl-eventbus | 15 | 全通过 |
| fl-mid-iam | 51 | 全通过（含 V128 权限点与角色绑定断言） |
| fl-mid-suite | 15 | 全通过 |
| fl-mid-search | 26 | 全通过（含新增 4 个垂直对象用例） |
| fl-biz-scm | 53 | 全通过（含新增 7 个主数据用例） |
| fl-biz-cln | 16 | 全通过（索引事件未破坏既有流程） |
| fl-biz-edu | 30 | 全通过（含新增 5 个主数据用例） |
| fl-biz-crm | 85 | 84 通过，1 失败 |

失败项 `CrmRetailShiftDaycloseTest.shiftCloseAndDaycloseAggregateCash`：`openingCash` 期望 500 实得 0。已在基线 `HEAD 82a0603` 的独立 worktree 复现同样失败（`businessDate` 取本地日期 2026-12-21，而班次 `opened_at` 按 UTC 存成 2026-12-20，跨日聚合为空），**非本次改动引入**。

## 3. H2 真实 HTTP 冒烟

启动方式：4 个 Spring Boot 进程，均使用 H2 文件库（`MODE=PostgreSQL`）与真实网关签名校验（HS256 JWT，`kid` = 密钥 SHA-256 前 8 字节）。

| 服务 | 端口 | 健康检查 |
| --- | --- | --- |
| fl-gateway | 8080 | 200 |
| fl-biz-scm | 8094 | 200 |
| fl-biz-edu | 8105 | 200 |
| fl-mid-search | 8102 | 200 |

网关关闭 `token-status` / `entitlement` 外呼（无 IAM/租户服务），其余鉴权链路保持真实。冒烟脚本 24 项断言 **24 通过 / 0 失败**，关键证据：

```text
PASS gateway GET /api/scm/tms/meta/drivers :: 200, 3 条, drv_demo_001/DRV-0001/A2/2027-12-31/site_sh_01
PASS gateway GET /api/scm/tms/meta/carriers :: 200, 3 条
PASS gateway GET /api/scm/products?size=200 :: 200, total=5, 带价 SKU
     [('SKU-IT-001', 1500.0), ('SKU-PKG-001', 4.0), ('SKU-RAW-001', 12.2), ('SKU-RAW-002', 17.1)]
PASS gateway GET /api/edu/master/campuses :: 200, total=2
PASS gateway GET /api/edu/master/semesters :: 200, total=2
PASS gateway GET /api/edu/master/grades :: 200, total=3
PASS gateway GET /api/edu/master/courses :: 200, total=2
PASS gateway GET /api/edu/master/classes :: 200, total=1
PASS gateway GET /api/edu/master/classes/{id} :: 200, CLS2026001
PASS tenant isolation drivers (tnt_second) :: 200, 仅 drv_second_001
PASS tenant isolation campuses (tnt_second) :: 200, total=0
PASS permission denied drivers :: 403 FL100403
PASS gateway POST /api/scm/tms/orders :: 200, tms_880ead12b3de4b3f
PASS SCM outbox emits search index projection :: type=scm.waybill, unit=SCM-TMS-01,
     permission=scm:tms:order:read, orgPath=/site_sh_01
PASS search /internal/events indexes scm.waybill :: handled=true, reason=APPLIED
PASS search finds scm.waybill by orderNo :: docId=scm.waybill:tms_...
PASS search tenant isolation (tnt_other) :: 0
PASS search unit isolation (EDU-STU only) :: 0
PASS search hits cln.patient / cln.registration / edu.student / edu.class / crm.pos_order
PASS search suggest cln.patient :: 张伟 / count=1
SUMMARY: 24 passed, 0 failed, 24 total
```

其中“SCM outbox → 搜索索引 → 检索命中”为真实链路：网关创建运单 → 查询 SCM H2 `outbox_event` 中 `fl.search.document.changed.v1` 的实际 payload（含 `type/docId/unitCode/permissionCode/orgPath`）→ 投递搜索 `/internal/events` → 搜索 API 命中该运单号。cln/edu/crm 的索引文档用同一内部 upsert 契约写入后检索命中，验证 6 类对象注册、四层 ACL 与租户/单元隔离。

## 4. 剩余风险

1. **搜索查询依赖单元头**：`X-FL-Units` 由网关权益过滤器注入。本次冒烟关闭权益外呼，故搜索 API 走直连 8102 并显式带单元头；生产必须确认 `FL_ENTITLEMENT_ENABLED=true` 且 `/api/search` 前缀已配置，否则单元为空会 fail-closed 返回 0 条。建议在部署验收单中增加该项。
2. **索引最终一致**：索引经 outbox relay 异步投递，需在事件适配器中订阅 `fl.search.document.changed.v1` 并路由到 `/internal/events`；本次未改部署编排/订阅清单，上线前需补齐。
3. **ORG 数据范围口径**：垂直对象 `orgPath` 使用 `/{campusId|siteId|storeId}` 单层路径。若网关下发的 `X-FL-Org-Path` 是组织树路径，ORG/ORG_SUB 范围会查不到（安全但影响可用性），建议后续增加“业务单元 → 组织节点”映射。
4. **司机证件号**：`driverLicenseNo` 目前明文入库并按接口返回，与等保三级“敏感字段加密/脱敏”仍有差距；建议后续接 KMS 字段加密并只返回后四位。
5. **跨域权限借用**：`/api/scm/products` 为让 POS 收银读取，放行了 `crm:pos:read`；属于跨域权限耦合，后续可拆分独立 `scm:product:read` 并绑定零售/仓配角色。
6. **前端未跑 vitest**：`web/edu` 无 `node_modules`，未执行前端单测；改动仅为权限常量与审批守卫，后端 IAM 种子测试与接口测试已覆盖同一语义。
7. **CRM 既有失败**：`CrmRetailShiftDaycloseTest` 在基线同样失败（营业日期与班次开始时间跨 UTC 日），建议单独修“业务日期统一按门店时区归一化”，不纳入本次 patch。
8. **PostgreSQL RLS 未实测**：新增 `V103`/`V101` RLS 脚本已按既有 V100 口径编写并在 H2 冒烟中间接验证表结构，但未在真实 PostgreSQL 上执行；灰度前需验证 `app.tenant_id` 会话变量设置顺序。

## 5. 应用与回滚

```bash
git apply /trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gaps/ops/patches/2026-12-21-p46-vertical-gaps.patch
# 回滚
git apply -R /trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gaps/ops/patches/2026-12-21-p46-vertical-gaps.patch
```

数据库回滚（仅新库/测试）：删除 6 条 `search_index_def` 垂直对象记录、`scm_tms_driver`、`edu_campus`/`edu_semester`/`edu_grade`，并删除 `role_permission` 中 `edu:tuition:refund:approve`。生产已应用迁移不建议回退，采用向前修复。
