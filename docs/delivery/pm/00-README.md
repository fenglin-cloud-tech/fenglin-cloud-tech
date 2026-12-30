# 丰麟云项目（Fenglin Cloud Project，PM）交付文档集 · 总览

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-PM-DOC-00 |
| 文档名称 | 丰麟云项目（PM）交付文档集总览与导航 |
| 产品单元 | P1-15 立项与计划（FL-PM-01）、P1-16 执行与工时（FL-PM-02）、P1-17 成本与收入（FL-PM-03）、PM-V01 工程进度计量与产值结算 |
| 所属产品 | 丰麟云枢（Fenglin Cloud Hub）· 业务域产品矩阵 · 项目域 |
| 基线仓库 | `fenglin-cloud-tech`，基线提交 `3bc3683`（main） |
| 代码范围 | 服务 `backend/domains/pm`（模块 `fl-biz-pm`，端口 8096）、前端微应用 `frontend/apps/pm-app` |
| 契约 | `ecosystem/contracts/openapi/pm.yaml`（OpenAPI 3.0.3）、`ecosystem/contracts/events/fl.pm.*.v1.schema.json` |
| 文档版本 | V1.0 |
| 密级 | 内部（含实现细节，不对外分发） |
| 编写 | 业务域产品经理 |
| 评审 | 产品规划师 / 平台架构师 / 研发负责人 / 测试负责人 |
| 编写日期 | 2026-12-22 |
| 适用范围 | 研发交付、售前方案、实施交付、验收测试、运维接管 |

## 目录

- [1. 文档集清单](#1-文档集清单)
- [2. 事实来源与取证方式](#2-事实来源与取证方式)
- [3. 能力总览（已实现）](#3-能力总览已实现)
- [4. 明确未实现能力](#4-明确未实现能力)
- [5. 产品单元与行业适配](#5-产品单元与行业适配)
- [6. 关键口径约定](#6-关键口径约定)
- [7. 阅读路径](#7-阅读路径)
- [8. 文档维护规则](#8-文档维护规则)
- [9. 变更记录](#9-变更记录)

## 1. 文档集清单

| 序号 | 文件 | 文档编号 | 主要内容 | 主要读者 |
| --- | --- | --- | --- | --- |
| 00 | [00-README.md](./00-README.md) | FL-PM-DOC-00 | 文档集导航、能力边界、口径约定 | 全体 |
| 01 | [01-需求规格说明书.md](./01-需求规格说明书.md) | FL-PM-DOC-01 | 角色、功能需求 FR、非功能需求、验收标准、追溯矩阵 | 产品、研发、测试 |
| 02 | [02-功能与工作流设计.md](./02-功能与工作流设计.md) | FL-PM-DOC-02 | 端到端流程、状态机、时序、事件、权限矩阵 | 研发、产品、实施 |
| 03 | [03-数据库设计.md](./03-数据库设计.md) | FL-PM-DOC-03 | 27 张业务表、ER 图、索引、RLS、迁移版本 | 研发、DBA |
| 04 | [04-接口文档.md](./04-接口文档.md) | FL-PM-DOC-04 | 80 个接口操作、错误码、请求响应示例、契约差异 | 研发、集成方 |
| 05 | [05-UIUX设计.md](./05-UIUX设计.md) | FL-PM-DOC-05 | 设计语言、信息架构、页面结构、交互规则 | 设计、前端、实施 |
| 06 | [06-测试用例.md](./06-测试用例.md) | FL-PM-DOC-06 | 78 条用例（后端 44 + 前端 34）与补充用例 | 测试、研发 |
| 07 | [07-性能测试报告.md](./07-性能测试报告.md) | FL-PM-DOC-07 | 压测口径、未覆盖声明、静态性能分析、SLO 建议 | 性能、架构、运维 |
| 08 | [08-安全评估报告.md](./08-安全评估报告.md) | FL-PM-DOC-08 | 威胁模型、认证授权、租户隔离、风险登记 | 安全、架构、审计 |
| 09 | [09-部署运维手册.md](./09-部署运维手册.md) | FL-PM-DOC-09 | 拓扑、部署步骤、环境变量、排障、回滚 | 运维、实施 |
| 10 | [10-用户操作手册.md](./10-用户操作手册.md) | FL-PM-DOC-10 | 项目经理 / 施工员 / 商务 三类角色操作 | 最终用户、实施 |
| 11 | [11-系统管理员手册.md](./11-系统管理员手册.md) | FL-PM-DOC-11 | 单元开通、权限分配、租户与审计管理 | 系统管理员、运维 |
| 12 | [12-交付与验收清单.md](./12-交付与验收清单.md) | FL-PM-DOC-12 | 交付物清单、验收项、遗留事项、签字页 | 交付经理、客户 |

## 2. 事实来源与取证方式

本文档集只描述仓库中真实存在的能力，所有结论均可回溯到下列来源：

| 来源类型 | 具体路径 | 用于取证的内容 |
| --- | --- | --- |
| 服务入口与配置 | `backend/domains/pm/src/main/resources/application.yml` | 服务名 `fl-biz-pm`、端口 8096、H2/PG 双档、Flyway 位置、事件传输、审计地址 |
| 数据库迁移 | `backend/domains/pm/src/main/resources/db/migration/V1__init.sql`、`V2__outbox.sql`、`V3__seed.sql`、`V4__cross_domain.sql`、`V5__construction_progress.sql` | 表结构、索引、唯一约束、种子数据 |
| 行级安全 | `backend/domains/pm/src/main/resources/db/postgresql/V100__pm_rls.sql`、`V101__construction_progress_rls.sql` | 17 + 9 张表的 RLS 策略（`pm_project_contract` 未覆盖） |
| 控制器 | `backend/domains/pm/src/main/java/com/fenglin/cloud/pm/PmController.java`、`PmConstructionController.java`、`PmEventController.java`、`PmInternalController.java` | 80 个对外操作、权限点、事件入口 |
| 领域服务 | `PmProjectService.java`、`PmExecutionService.java`、`PmTimesheetService.java`、`PmFinanceService.java`、`PmProgressService.java`、`PmMeasurementService.java`、`PmSubcontractService.java`、`PmRevenueRecorder.java` | 业务规则、状态守卫、金额校验、事件载荷 |
| 领域常量 | `PmSupport.java`、`PmTopics.java` | 枚举字典、精度口径、错误码、11 个事件 topic |
| 契约 | `ecosystem/contracts/openapi/pm.yaml` | 接口契约、字段定义、示例、契约级说明 |
| 事件契约 | `ecosystem/contracts/events/fl.pm.*.v1.schema.json`（11 个） | 事件字段与版本 |
| 跨域消费方 | `backend/domains/fin/src/main/java/com/fenglin/cloud/fin/FinEventConsumer.java`、`FinCrossDomainService.java`、`backend/domains/grc/src/main/java/com/fenglin/cloud/grc/GrcInternalService.java`、`backend/domains/expense/src/main/java/com/fenglin/cloud/expense/ExpenseController.java` | PM→FIN、GRC→PM、EXPENSE→PM 的真实联动字段 |
| 网关 | `backend/platform/gateway/src/main/resources/application.yml` | 路由 `/api/pm/**` → 8096、权益单元 `P1-15/P1-16/P1-17` |
| 单元登记 | `backend/platform/tenant/src/main/java/com/fenglin/cloud/tenant/suite/SuiteUnits.java`、`industry-suites/construction/suite.yaml`、`menus.yaml` | 单元编码、入口路径、权限清单 |
| 测试 | `backend/domains/pm/src/test/java/com/fenglin/cloud/pm/*.java`（17 个类、44 个用例）、`frontend/apps/pm-app/src/**/*.spec.js`（6 个文件、34 个用例） | 已有验证覆盖 |
| 行业矩阵 | `docs/industry-matrix/01-unit-industry-matrix.md`、`02-gap-module-catalog.md` | 行业适配口径、PM-V01 交付状态 |
| 部署 | `deploy/docker-compose.yml`（`fl-biz-pm`）、`infra/manifests/helm/fenglin-cloud-hub/values.yaml`、`infra/images/Dockerfile.service` | 部署形态、依赖、探针 |

> 取证原则：代码与迁移为第一优先，契约次之，矩阵文档再次；三者冲突时以代码为准，并在各文档「契约与实现差异」章节记录差异，不做修饰性表述。

## 3. 能力总览（已实现）

### 3.1 立项与计划（P1-15 / FL-PM-01）

| 能力 | 实现要点 | 代码位置 |
| --- | --- | --- |
| 项目台账与分页检索 | 关键字（编号/名称/客户）、状态、项目经理过滤；分页 `page`/`size`（1–100）；返回 `statusCounts` 四态计数 | `PmProjectService.projects` |
| 项目立项与审批 | `DRAFT → PENDING → APPROVED / REJECTED`；仅草稿或已驳回可修改；审批通过发布 `fl.pm.project.approved.v1` | `PmProjectService.create/update/submit/approve/reject` |
| 项目章程 | 单项目单条，每次保存版本号 +1，支持 `DRAFT/CONFIRMED` | `PmProjectService.saveCharter` |
| WBS 结构 | 多级（按 `parent_id` 推导层级）、权重 0–1、编码项目内唯一 | `PmProjectService.createWbs` |
| 里程碑与依赖 | 里程碑权重与收入金额；依赖支持 `TASK/MILESTONE` × `FS/SS/FF/SF` + 滞后天数；达成只允许一次并自动确认收入 | `PmProjectService.reachMilestone` |
| 项目基线 | 快照任务计划工时与里程碑计划日期，成本按项目默认费率折算，`DRAFT → APPROVED` | `PmProjectService.createBaseline/approveBaseline` |
| 资源计划与预算 | 资源角色/人员计划工时与费率；预算科目 `LABOR/EXPENSE/PURCHASE/OTHER` 唯一 | `PmProjectService.createResource/createBudget` |

### 3.2 执行与工时（P1-16 / FL-PM-02）

| 能力 | 实现要点 | 代码位置 |
| --- | --- | --- |
| 任务与进度 | 状态 `TODO/IN_PROGRESS/BLOCKED/DONE`；完成不可回退；完成即进度 100 并记实际完成日期 | `PmExecutionService.updateTaskStatus` |
| 工时填报 | 按周填报（`weekStart` 起 7 天），单条 0.5–24 小时，费率取资源计划费率、缺省取项目默认费率 | `PmTimesheetService.create` |
| 工时审批 | 审批通过：回写任务实际工时 + 同事务归集 `LABOR` 成本 + 发布工时/成本两个事件 | `PmTimesheetService.approve` |
| 问题与风险 | 同一台账承载 `ISSUE/RISK`，状态 `OPEN/IN_PROGRESS/RESOLVED/CLOSED`，关闭后不可变更 | `PmExecutionService.createIssue/updateIssueStatus` |
| 变更请求 | 记录影响金额与影响天数，`DRAFT → SUBMITTED → APPROVED/REJECTED`，驳回必填原因 | `PmExecutionService.createChange/decideChange` |

### 3.3 成本与收入（P1-17 / FL-PM-03）

| 能力 | 实现要点 | 代码位置 |
| --- | --- | --- |
| 成本归集 | 人工成本由工时审批自动生成；手工仅允许 `EXPENSE/PURCHASE/OTHER`；唯一索引防重复入账 | `PmFinanceService.createCost`、`PmTimesheetService.insertLaborCost` |
| 报销成本回集 | 消费 `fl.expense.report.approved(.v1)`，按 `source_type=EXPENSE + source_id=报表ID` 幂等 | `PmEventController.applyExpenseApproved` |
| 收入确认 | 按里程碑（须已达成、同里程碑仅一次）或按完工百分比（累计 ≤100%、累计 ≤合同额） | `PmFinanceService.recognizeRevenue` |
| 开票计划 | `PLANNED → INVOICED`，仅待开票可开票并回填发票号 | `PmFinanceService.markInvoiceIssued` |
| 项目损益 | 收入 − 四类成本 = 毛利，毛利率四位小数，预算偏差 = 预算 − 实际总成本 | `PmFinanceService.profitLoss` |

### 3.4 施工进度计量（PM-V01）

| 能力 | 实现要点 | 代码位置 |
| --- | --- | --- |
| 工程量清单（BOQ） | 清单编码项目内唯一；清单累计金额不得超过合同金额；四维数量口径（合同/变更/已计量/剩余） | `PmMeasurementService.createBoqItem` |
| WBS 进度填报 | 按（项目, WBS, 计量期）唯一，审批通过累计 ≤100%，驳回可同期限重填 | `PmProgressService.createWbsReport` |
| 形象进度 | 按（项目, 计量期, 节点名）唯一，`DRAFT → CONFIRMED`，可按里程碑挂接 | `PmProgressService.createVisualProgress` |
| 变更签证 | 设计变更/现场签证；批准后增量计入清单可用量；涉及工程量必须挂清单项 | `PmMeasurementService.decideChangeOrder` |
| 月度计量 | 同一项目同一计量期唯一（数据库唯一索引兜底）；超计量、超合同+变更总额均阻断；审批时行锁二次校验 | `PmMeasurementService.approveMeasurementSheet` |
| 产值确认 | 累计已批准计量产值 / 合同金额（四位小数），并汇总 WBS 加权进度与形象进度 | `PmMeasurementService.outputValue` |
| 分包计量与结算 | 分包合同额度受项目预算与主合同双重约束；计量/结算按（分包合同, 期间）唯一；结算确认发布应付事件 | `PmSubcontractService` |

## 4. 明确未实现能力

以下能力**不在本次交付范围**，代码与迁移中不存在对应实现，禁止在售前与实施中承诺：

| 能力 | 证据（缺失点） | 影响与替代方案 |
| --- | --- | --- |
| BIM 模型与图纸会审（PM-V02） | 无 `pm_bim_model` / `pm_bim_version` / `pm_drawing_review` / `pm_clash_issue` / `pm_asbuilt_drawing` 表与接口；`docs/industry-matrix/02-gap-module-catalog.md` PM-V02 标注为 `P1` 未交付 | 图纸与模型仍走 OAC 档案与外部 BIM 平台；接口层无占位 |
| 智慧工地（劳务实名、闸机考勤） | 无劳务实名/考勤表与接口；矩阵标注依赖 HCM-V01 缺口 | 人员出勤以工时单为准，无门禁数据 |
| 多级 BPM 审批流 | 所有审批为单级、单人动作（`approved_by` 单字段），无流程定义、会签、转办、加签、条件分支 | 复杂审批需外部 BPM/OAC 流程承接后在 PM 执行状态流转 |
| 质保金台账 | 仅 `pm_measurement_sheet.retention_rate/retention_amount`、`pm_subcontract*.retention_*` 金额字段；无 `pm_retention` 台账、无质保金到期/退还/扣罚流程 | 质保金仅作为计量与结算的扣留比例计算，退还须线下管理 |
| 业主结算书（Owner Settlement） | 无 `pm_owner_settlement` 表与接口；`industry-suites/construction/suite.yaml` 能力描述中的「业主结算书与质保金」无后端实现 | 业主结算以「计量单累计 + 变更签证」口径替代，结算书线下出具 |
| 项目计费引擎（PM-V03，T&M/封顶价/费率卡） | 无 `pm_billing_rule` / `pm_rate_card` / `pm_billing_calc`；开票计划为手工录入金额 | 计费在线下或 CRM 报价侧完成，PM 仅登记开票计划 |
| 资源排班与利用率（PM-V04） | 仅 `pm_resource_plan` 计划工时，无排班、冲突校验、利用率统计 | 资源冲突需人工判断 |
| 项目结项/挂起状态 | 后端项目状态仅 `DRAFT/PENDING/APPROVED/REJECTED`；无 `CLOSED/ON_HOLD` 流转接口；前端字典保留视图态但不落库 | 结项通过归档与权限回收实现，系统内无结项动作 |
| 项目/WBS/清单删除与修改 | 控制器无 DELETE，WBS/里程碑/清单/分包均只有创建接口 | 录错需重建项目或通过变更签证纠偏 |
| 计量单作废与红冲 | 仅支持驳回后同期限重编（复用单号并清空明细），无作废、红冲、反向计量 | 超计量只能在下期负数场景不被支持，须线下调整 |

## 5. 产品单元与行业适配

| 单元编码 | 单元名称 | 域 | 套装内必选 | 入口 | 服务 | 契约 | 权限点 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P1-15 | 立项与计划 | PM | 通用单元 | `/apps/pm?tab=project` | `fl-biz-pm:8096` | `pm.yaml` | `pm:project:read/write/approve` |
| P1-16 | 执行与工时 | PM | 通用单元 | `/apps/pm?tab=execution` | `fl-biz-pm:8096` | `pm.yaml` | `pm:task:write`、`pm:timesheet:read/write/approve` |
| P1-17 | 成本与收入 | PM | 通用单元 | `/apps/pm?tab=finance` | `fl-biz-pm:8096` | `pm.yaml` | `pm:cost:write`、`pm:revenue:write` |
| PM-V01 | 工程进度计量与产值结算 | PM | 建筑套件 `required: true` | `/apps/pm?tab=measurement` | `fl-biz-pm:8096` | `pm.yaml` | 复用上述权限点（`pm:project:approve` 统一审批） |

行业适配口径（摘自 `docs/industry-matrix/01-unit-industry-matrix.md`）：P1-15/P1-16 为「通用」，P1-17 在多数行业需配置；建筑工程行业 47 个通用单元覆盖 9 个、缺口 35 个，其中「进度计量与产值结算」已由 PM-V01 补齐。

## 6. 关键口径约定

| 口径 | 约定 | 代码依据 |
| --- | --- | --- |
| 金额精度 | `DECIMAL(20,2)`，`HALF_UP` | `PmSupport.amount` |
| 工程量精度 | `DECIMAL(18,4)`，必须 > 0（变更可为 0） | `PmSupport.quantity/nonNegativeQuantity` |
| 工时精度 | `DECIMAL(10,2)`；单条 0.5–24 小时 | `PmSupport.entryHours` |
| 比例/权重/质保金 | 小数字面量，范围 0–1（`0.20` = 20%），四位小数 | `PmSupport.ratio` |
| 质保金上限 | 不得超过 20% | `PmMeasurementService`、`PmSubcontractService` |
| 计量期 | `yyyy-MM` | `PmSupport.period` |
| 币种 | 固定 `CNY` | `PmSupport.CURRENCY` |
| 单号规则 | `PRJ-YYYY-NNNN`、`T-0001`、`CO-`、`MS-`、`SM-`、`ST-`、`TS-`、`COST-`、`REV-`、`ISS-/RISK-`、`CR-`、`SUB-`（按租户计数 + 冲突重试，最多 500 次） | 各服务 `nextNo/nextProjectNo` |
| 错误码 | `FL100400/401/403/404/409/422/503`，业务冲突统一 `FL100409` | `backend/platform/common/.../ApiException.java`、`PmSupport.conflict` |
| 事件投递 | 事务性 Outbox，消费端按 `eventId` 幂等 | `PmTopics`、`V2__outbox.sql` |

## 7. 阅读路径

| 角色 | 建议顺序 |
| --- | --- |
| 产品/售前 | 00 → 01 → 02 → 12（关注范围、未实现项、验收边界） |
| 后端研发 | 02 → 03 → 04 → 06（关注状态机、表结构、接口与用例） |
| 前端研发 | 05 → 04 → 02（关注信息架构、视图字典与接口映射） |
| 测试 | 01 → 06 → 08（关注 FR 追溯、用例、越权用例） |
| 运维/实施 | 09 → 11 → 10（关注部署、开通、操作） |
| 安全/审计 | 08 → 03（RLS） → 04（鉴权与错误码） |

## 8. 文档维护规则

1. 任何接口、表结构、状态机变更必须同步更新 02/03/04 三份文档，并在变更记录追加一行。
2. 「未实现能力」章节只能在代码与迁移落地后删除条目，不接受仅凭路线图删除。
3. 契约与实现冲突时以代码为事实，差异必须写入 04 的「契约与实现差异」章节。
4. 文档内路径一律使用仓库相对路径，便于研发在基线上直接检索。

## 9. 变更记录

| 版本 | 日期 | 变更人 | 变更内容 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 业务域产品经理 | 首次编写：基于 `3bc3683` 建立 13 份交付文档，覆盖立项、计划、执行、工时、成本收入、施工计量与分包结算，明确 BIM/智慧工地/多级 BPM/质保金台账未实现 |
