# feat/qa-gap-close 最终合入验证报告

生成时间：2026-12-21 09:40 (Asia/Shanghai)
分支：`feat/qa-gap-close`（基于 `e67e72a`，未 push，未触碰 `main`）

## 1. 结论摘要

| 项目 | 结果 |
| --- | --- |
| 五个缺口补丁按序应用 | 0001→0005 全部 `git apply` 成功，**0 冲突**（`P47-GAP-CLOSE-REPORT.md` 已 `--exclude`） |
| 迁移号复核 | 无重号（重点 IAM V131–V135、SCM V10/V11 与 V103、CLN V9/V10 均无冲突） |
| 后端 `mvn -o -B test` | 23 模块 BUILD SUCCESS（872 例，0 失败，1 跳过）；另 3 个时钟敏感模块单独跑，仅 3 例**基线既有**失败 |
| 前端 `npm ci` + `npm run build` | 19/19 工作区构建成功 |
| 前端测试 | 18 个工作区 1161 例全部通过 |
| H2 冒烟 | 69/69 断言通过（含本轮新增 6 条链路） |
| squashed patch 复现 | 干净树 `git apply` + `git write-tree` = `3e983c25398cb3e0198f5626322b48be09337a16`，与分支 HEAD tree **完全一致** |

判定：**可推送**。

## 2. 补丁应用顺序

补丁目录：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gap-close/patches/`

| 序号 | 文件 | 结果 | 主要改动 |
| --- | --- | --- | --- |
| 1 | 0001-gap-close.patch | 成功 | 教育主数据聚合与字典、医疗挂号联表与科室字典、TMS 类目/搜索回填、IAM V131–V133、前端 cln/edu/pos/workbench |
| 2 | 0002-retest-gap-close.patch | 成功 | CLN 科室组织（V10）、EDU 退费与收费项目、SCM 客户主数据（V10）、前端表单校验中文提示 |
| 3 | 0003-retest2-gap-close.patch | 成功 | SCM TMS 支撑、IAM V134、POS 订单列表、TMS 时间本地化 |
| 4 | 0004-retest3-gap-close.patch | 成功 | SCM V11（司机准驾/站点经纬度）、TMS 派车与前端后端适配 |
| 5 | 0005-retest4-gap-close.patch | 成功 | IAM V135（调度员班次写权限）、班次时间显示、派车回写/运单快照投影 |

`P47-GAP-CLOSE-REPORT.md` 按约定排除，未纳入分支。

## 3. 迁移号复核

复核方式：逐模块扫描 `src/main/resources/db/migration` 与 `db/postgresql`，校验 `V{n}__` 是否重复。

| 模块 | 相关迁移 | 结论 |
| --- | --- | --- |
| IAM | 新增 `V131__tms_role_read_permissions`、`V132__cln_registration_create_permission`、`V133__tms_control_tower_freight_read`、`V134__tenant_admin_vertical_permissions`、`V135__tms_dispatcher_shift_write` | 与既有 V128/V129/V130 连续且唯一，无重号 |
| SCM | 新增 `V10__scm_customer_master`、`V11__tms_driver_license_and_site_geo`；`db/postgresql/V103__scm_tms_driver_rls` 为既有 RLS | V10/V11 与 V103 分属不同位置且版本不重叠，无重号 |
| CLN | 新增 `V10__cln_org_dictionary`；既有 `V9__cln_read_indexes` 未改动 | 无重号 |
| EDU | 新增 `V7__edu_org_master` | 与 V1–V6 连续，无重号 |
| 其余模块 | 未新增迁移 | 无重号 |

唯一“跨位置同版本号”为既有问题：`domains/workbench` 的 `V125__crm_app_unit_fix.sql`（migration）与 `V125__todo_message_rls.sql`（postgresql）。该状态在基线 `e67e72a` 即存在，且 `db/postgresql` 仅在 postgres profile 下追加加载，本次合并未改变。

## 4. 测试结果

### 4.1 后端

工具链：JDK 21.0.13.1+2、Maven 3.9.9，离线 `-o`。

1. 主仓 `mvn -o -B test -pl '!platform/billing,!domains/grc,!domains/crm'`
   - **BUILD SUCCESS**，23 个模块，872 例：0 失败 / 0 错误 / 1 跳过（`WorkbenchIdempotencyPostgresTest` 无 PG 自跳过）。
2. 时钟敏感模块单独执行（`TZ=UTC`，既有基线策略）
   - `platform/billing`：31 例全通过。
   - `domains/crm`：86 例，85 通过，1 失败（`CrmRetailShiftDaycloseTest#shiftCloseAndDaycloseAggregateCash`）。
   - `domains/grc`：33 例，31 通过，2 失败（`GrcReminderTest#expiringContractsGenerateIdempotentReminders`、`GrcEventIdempotencyTest#lifecycleTransitionsPublishSingleEventEach`）。

3 例失败均**与本次补丁无关**，并已在基线 `e67e72a` 的独立 worktree 上复现：

```
baseline e67e72a / TZ=UTC / domains/crm
  CrmRetailShiftDaycloseTest#shiftCloseAndDaycloseAggregateCash
  JSON path "$.data.openingCash" expected:<500.0> but was:<0.0>

baseline e67e72a / domains/grc
  GrcReminderTest#expiringContractsGenerateIdempotentReminders
  3 份合同将在 30 天内到期 ==> expected: <3> but was: <2>
  GrcEventIdempotencyTest#lifecycleTransitionsPublishSingleEventEach
  续签提醒事件按合同去重 ==> expected: <3> but was: <2>
```

本轮补丁只触及 cln/edu/scm/iam 与前端，未修改 grc/crm 任何代码或种子；两处失败根因是“以当前日期推导 30 天到期窗口”的固定种子与日结开场现金投影，属基线缺陷，需另行修复。

### 4.2 前端

- `npm ci`：成功（237 包）。
- `npm run build`：19/19 工作区（含 expense-app、edu、cln、tms、pos）全部成功。
- `vitest run`（逐工作区）：18 个有测试的工作区 **1161 例全部通过**。其中 `@fl/pos-app` 在 `TZ=UTC` 下有 3 例促销金额断言失败，改回默认时区（Asia/Shanghai）后 73 例全通过；该用例在合并前即依赖本地时区，非本次改动引入。

## 5. H2 冒烟（真实网关 8080/8090，14 个服务进程）

脚本：`smoke.py`、`start-stack.sh`（H2 内存库 + 真实 JWT 网关签名 + 真实单元/租户鉴权）。

| 段落 | 覆盖点 | 结果 |
| --- | --- | --- |
| 1 登录与租户切换 | 员工/租户管理员/平台管理员登录、切换租户、权限点回带 | 通过 |
| 2 套件安装 | healthcare / logistics / retail-chain / education 四套件安装与记录 | 通过 |
| 3 工作台 | 首页统计、应用中心、权益快照 | 通过 |
| 4 报销 | 提交 → 待办生成 → 审批 → 回写费用域 | 通过 |
| 5 医疗挂号到收费 | 建档、号源、发布、挂号、收费单收款、**挂号列表患者/科室/医生中文名**（科室字典回带「内科」） | 通过 |
| 6 POS | 开单收款、订单查询、退货受理 | 通过 |
| 7 TMS 建单→确认→派车 | 调度员令牌、**新建司机班次（含准驾与姓名回带）**、建单/提交/确认承运/派车/指派（带 driverShiftId）、**派车明细 assignmentSynced=true**、**运单详情回写车辆司机** | 通过 |
| 8 统一搜索（经网关 8080） | 员工令牌 `search:read` 生效、按运单号命中、suggest | 通过 |
| 9 教育 | 主数据字典聚合、**新建收费项目（含生效日期）**、**新建招生计划（生成计划号）、列表可查** | 通过 |
| 10 租户开通 | 管理端开通编排 → BILLING_SUBSCRIBE → 激活 **ACTIVE** | 通过 |

汇总：**69 passed, 0 failed**。

## 6. 交付物与可复现性

- 分支：`feat/qa-gap-close`
- 提交：`40f4521516cc3101bd5aa6f45f3dacd7ce97b93c`
- Tree：`3e983c25398cb3e0198f5626322b48be09337a16`
- 基线：`e67e72a`（tree `e07c52a396e14e4cb0bffb9b2be44d29d0401cc9`）
- squashed patch：`feat-qa-gap-close-squashed.patch`
  - 字节数：`198979`
  - sha256：`ac587aa85f51b28caba1f82f90a73b0c900310c25f501c63da219fe7ff64df2b`
  - 变更规模：73 files changed, 2363 insertions(+), 169 deletions(-)

干净树验证：

```
git worktree add --detach /tmp/verify-clean e67e72a
git apply --check feat-qa-gap-close-squashed.patch   # 通过
git apply feat-qa-gap-close-squashed.patch
git add -A && git write-tree
-> 3e983c25398cb3e0198f5626322b48be09337a16         # 与分支 HEAD tree 一致
```

## 7. 未完成项与注意事项

- 未 push；未提交到 `main`；分支保留在本地。
- 三例基线既有失败（grc×2、crm×1）未在本轮修复，属合并前缺陷，未纳入本次范围；建议单独开修复单。
- `P47-GAP-CLOSE-REPORT.md` 按约定排除，缺口细节以本报告与补丁内容为准。
- 冒烟为 H2 + 网关真实鉴权形态，未覆盖 PostgreSQL RLS / 消息中间件与浏览器端交互。
