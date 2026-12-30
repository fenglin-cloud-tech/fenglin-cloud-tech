# 丰麟云人力（Fenglin Cloud Talent，HCM）· 交付文档集总览

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-HCM-DOC-00 |
| 文档名称 | 丰麟云人力交付文档集 · 总览（README） |
| 版本 | v1.0.0 |
| 编写日期 | 2026-12-22 |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线分支 / commit | `main` / `3bc3683`（`3bc3683f4c9570b83d88a42be95ea5618c5e7654`，2026-12-21） |
| 服务 | `backend/domains/hcm`（`fl-biz-hcm`，缺省端口 8087） |
| 前端 | `frontend/apps/hcm-app`（`@fl/hcm-app`，端口 5176，微应用入口 `/apps/hcm`） |
| 契约 | `ecosystem/contracts/openapi/hcm.yaml`、`ecosystem/contracts/events/fl.hcm.*.v1.schema.json` |
| 适用范围 | 组织人事、考勤与排班、招聘与人才、绩效与目标、培训与学习五个产品单元 |
| 编制 | 业务域产品经理（业务域产品矩阵口径） |
| 评审状态 | 待评审（文档交付稿） |

## 目录

1. [产品定位](#1-产品定位)
2. [覆盖产品单元（P1-* 口径说明）](#2-覆盖产品单元p1--口径说明)
3. [模块清单](#3-模块清单)
4. [系统上下文与集成关系](#4-系统上下文与集成关系)
5. [文档索引](#5-文档索引)
6. [事实来源与标注约定](#6-事实来源与标注约定)
7. [交付边界与已知限制](#7-交付边界与已知限制)
8. [变更记录](#8-变更记录)

---

## 1. 产品定位

丰麟云人力（Fenglin Cloud Talent，简称 HCM）是「丰麟云枢（Fenglin Cloud Hub）」企业综合管理操作系统中的**人力业务域产品矩阵**，以「组织与任职为唯一权威源（SoR），考勤、招聘、绩效、培训围绕任职生命周期展开」为设计主线。

| 维度 | 定位说明 |
| --- | --- |
| 平台归属 | 丰麟云枢「微服务中台 + 业务域产品矩阵 + 开放API生态」三层架构中的业务域产品矩阵成员 |
| 域内 SoR | 法人、部门、岗位、编制、员工档案、任职异动、劳动合同、考勤与排班、招聘与人才、绩效与目标、培训与学习 |
| 对外定位 | 企业人力事务的统一工作入口：组织架构、花名册、入转调离、打卡请假、招聘面试、绩效评价、培训考试均在同一工作台完成，无需切换系统 |
| 上游依赖 | IAM（账号开通/停用、角色与权限）、租户中台（租户上下文）、审计中台（操作留痕） |
| 下游消费 | 费用报销（员工组织投影）、薪酬（考勤月度口径）、工作台（离职事件、应用清单）、协同办公（培训课件知识文章引用） |
| 部署形态 | SaaS 多租户原生；管理端（HR）与员工端（自助）同源分离视图；支持公有云 SaaS 与私有化混合部署 |
| 安全基线 | 全表 `tenant_id` 隔离 + PostgreSQL RLS 双保险；等保三级安全体系；统一权限码 + 数据范围三级收敛 |

一句话定位：**用一套组织与任职主数据，串起「进人—用人—评人—育人—留人」的人力全流程，并把人力的结果数据以事件与接口方式输送给费用、薪酬与工作台。**

## 2. 覆盖产品单元（P1-* 口径说明）

本域在团队单元矩阵中以「P0-x / P1-x / P2-xx 交付码 + FL-HCM-xx 官方码」双码标识。用户口径中的「P1-* 单元」指**产品单元（Product Unit）**，本域实际覆盖 5 个单元，其中 2 个为 P0 级底座单元、2 个为 P1 级、1 个为 P2 级；下表为唯一口径来源（与 `docs/industry-matrix/01-unit-industry-matrix.md` 第 52–56 行一致）。

| 交付码 | 官方码 | 单元名称 | 域内模块 | 代码位置 | 前端页签 | 优先级 | 本域交付状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P0-2 | FL-HCM-01 | 组织人事 | `org` / `employee` / `directory` | `backend/domains/hcm`（`HcmController`） | 组织架构、员工花名册、通讯录、我的信息 | P0 | 已实现（含种子数据） |
| P0-3 | FL-HCM-02 | 考勤与排班 | `attendance` | `backend/domains/hcm`（`AttController`） | 考勤与排班 | P0 | 已实现（含种子数据） |
| P1-1 | FL-HCM-03 | 招聘与人才 | `recruit` | `backend/domains/hcm`（`RecruitController`） | 招聘与人才 | P1 | 已实现（含种子数据） |
| P1-2 | FL-HCM-04 | 绩效与目标 | `performance` | `backend/domains/hcm`（`PerfController`） | 绩效与目标 | P1 | 已实现（含种子数据） |
| P2-15 | HCM-06 | 培训与学习 | `training` | `backend/domains/hcm`（`TrainingController`） | 培训与学习 | P2 | 已实现（含种子数据） |

> **口径说明**：`backend/domains/hcm` 的 Maven 工件为 `fl-biz-hcm`，五个单元共用同一个 Spring Boot 服务与同一个数据库 `fl_hcm`（SaaS 多租户），通过路径前缀 `/api/hcm`、`/api/hcm/attendance`、`/api/hcm/recruit`、`/api/hcm/performance`、`/api/hcm/training` 划分单元边界；前端为单一微应用 `frontend/apps/hcm-app`，通过页签与权限码裁出五个单元的展现面。

### 2.1 不在本域范围的相邻单元

| 单元 | 归属域 | 与本域关系 | 交接方式 |
| --- | --- | --- | --- |
| P0-7 / FL-PAY-01 薪酬与个税 | `backend/domains/pay` | 消费考勤月度口径与员工组织投影，本域**不实现**薪资核算、个税、工资条 | `GET /internal/hcm/attendance/payroll-summaries`、`GET /internal/hcm/employees`；事件 `fl.hcm.attendance.monthly_closed.v1` |
| P0-1 / FL-EXP-01 费用报销 | `backend/domains/expense` | 消费员工部门、成本中心、直属上级、在职状态 | 事件 `fl.hcm.employee.onboarded/changed/offboarded.v1` + 内部投影接口 |
| P0-8 / FL-OAC-01 协同办公 | `backend/domains/oac` | 培训课件与课程封面仅引用 OAC 知识文章 id，不在本域维护知识正文 | 字段 `trn_course.cover_article_id`、`trn_course_material.article_id` |
| 平台 IAM | `backend/platform/iam` | 账号开通、停用、角色权限 | `fl.hcm.iam-base-url`（缺省 `http://localhost:8081`）+ 权限码种子迁移 |

## 3. 模块清单

### 3.1 后端模块（`backend/domains/hcm`）

| 模块 | 主要类 | 数据库表前缀 | 表数 | 对外操作数 | 权限码 |
| --- | --- | --- | --- | --- | --- |
| 组织与任职 | `HcmOrgService`、`HcmEmployeeService`、`HcmRepository`、`HcmLookup`、`HcmScopeResolver` | `hcm_` | 7 | 23 | `hcm:read`、`hcm:org:write`、`hcm:employee:write`、`hcm:employee:offboard` |
| 考勤与排班 | `AttScheduleService`、`AttAttendanceService`、`AttLeaveService`、`AttSummaryService`、`AttClockRules` | `att_` | 11 | 24 | `att:read`、`att:clock`、`att:schedule:write`、`att:leave:approve`、`att:summary:close` |
| 招聘与人才 | `RecruitService`、`RecruitOfferService`、`RecruitSupport`、`RecruitRepository` | `rec_` | 4 | 20 | `hcm:recruit:read`、`hcm:recruit:write`、`hcm:recruit:approve` |
| 绩效与目标 | `PerfService`、`PerfRepository` | `perf_` | 6 | 13 | `hcm:perf:read`、`hcm:perf:write`、`hcm:perf:close` |
| 培训与学习 | `TrainingCatalogService`、`TrainingLearningService`、`TrainingRepository`、`TrainingAccess` | `trn_` | 14 | 36 | `hcm:training:read`、`hcm:training:write`、`hcm:training:publish` |
| 事件与基础设施 | `Outbox`（`fl-eventbus`）、`consumed_event` 幂等表 | `outbox_event`、`consumed_event` | 2 | — | — |
| 内部投影 | `HcmInternalController` | — | — | 2（内部） | 服务间受信头（不走用户端网关） |
| **合计** | 6 个 Controller、约 13.0k 行 Java | — | **44** | **116 对外 + 2 内部** | **18 个权限码** |

> 表数合计：`hcm_` 7 + `att_` 11 + `rec_` 4 + `perf_` 6 + `trn_` 14 + 基础设施 2 = 44 张（`CREATE TABLE` 实测 44，见 [03-数据库设计.md](03-数据库设计.md)）。

### 3.2 前端模块（`frontend/apps/hcm-app`）

| 目录 / 文件 | 职责 | 关键视图 |
| --- | --- | --- |
| `src/App.vue` | 单页壳：页签路由（URL 参数 `tab`/`att`/`rsec`/`psec`/`tsection`）、视角切换、权限裁剪 | — |
| `src/components/` | 组织架构树、花名册、员工详情、入职/转正/调岗/离职表单、通讯录 | `OrgView`、`RosterView`、`EmployeeDetail`、`EmployeeForm`、`DirectoryView` |
| `src/attendance/` | 考勤首页、我的考勤、申请、异常申诉、团队考勤、班次与排班 | `AttendanceHome`、`AttendanceMine`、`AttendanceRequests`、`AttendanceExceptions`、`AttendanceTeam`、`AttendanceAdmin` |
| `src/recruit/` | 招聘需求、候选人管道看板、面试安排、Offer 审批 | `RequisitionList`、`PipelineBoard`、`InterviewsView`、`OfferApprovals` |
| `src/performance/` | 绩效周期、目标与 OKR、评价表单、校准与结果 | `CycleList`、`GoalsView`、`ReviewForm`、`CalibrationView` |
| `src/training/` | 课程、讲师、计划预算、报名审批、班次排课、签到学时、考试题库、证书、档案、合规 | 10 个视图 |
| `src/permissions.js` | 权限码常量与视角派生（admin / manager / self / denied） | — |
| `src/api.js`、`src/mock/` | 真实接口客户端与演示数据开关（`?hcmMock=1`） | — |

### 3.3 交付物形态

| 形态 | 产物 | 说明 |
| --- | --- | --- |
| 后端服务 | `fl-biz-hcm-0.1.0-SNAPSHOT.jar` | Spring Boot 3 + JDBC + Flyway；H2 内存库（开发）/ PostgreSQL（生产） |
| 前端微应用 | `frontend/apps/hcm-app/dist/hcm-app.js`（ESM lib） | 由统一工作台在 `/apps/hcm` 动态装载 |
| 数据库 | `fl_hcm`（PostgreSQL 16） | 迁移 16 个脚本（`db/migration` 11 + `db/postgresql` 5） |
| 契约 | `hcm.yaml`（116 操作）+ 13 个事件 schema | OpenAPI 3.1、JSON Schema Draft 2020-12 |

## 4. 系统上下文与集成关系

```mermaid
flowchart LR
    subgraph 用户端
        WB["丰麟云枢工作台<br/>/apps/hcm"]
        HR["HR 管理员 / HR 经理"]
        EMP["员工自助"]
    end

    subgraph 平台底座
        GW["用户端网关 :8080<br/>鉴权 / 权限位图 / 限流"]
        IAM["IAM :8081<br/>账号 / 角色 / 权限码"]
        TEN["租户中台<br/>tenant_id 上下文"]
        AUD["审计中台 :8084"]
    end

    subgraph 人力域["丰麟云人力 fl-biz-hcm :8087"]
        HCM["组织人事<br/>/api/hcm"]
        ATT["考勤与排班<br/>/api/hcm/attendance"]
        REC["招聘与人才<br/>/api/hcm/recruit"]
        PERF["绩效与目标<br/>/api/hcm/performance"]
        TRN["培训与学习<br/>/api/hcm/training"]
        INT["内部投影<br/>/internal/hcm"]
        OUTBOX[("outbox_event")]
    end

    subgraph 消费方
        PAY["薪酬 fl-biz-pay :8092"]
        EXP["费用 fl-biz-expense"]
        OAC["协同办公 fl-biz-oac :8093"]
    end

    HR --> WB --> GW --> HCM
    EMP --> WB
    GW --> ATT & REC & PERF & TRN
    HCM & ATT & REC & PERF & TRN --> IAM
    HCM & ATT & REC & PERF & TRN --> TEN
    HCM & ATT & REC & PERF & TRN --> AUD
    HCM & ATT & REC & PERF & TRN --> OUTBOX
    OUTBOX -.->|"fl.hcm.* 事件"| PAY & EXP
    INT -->|"考勤月度口径 / 员工组织投影"| PAY & EXP
    TRN -.->|"article_id 引用"| OAC
```

关键集成事实：

- 入职即开通 IAM 账号并回写 `hcm_employee.iam_user_id`；离职停用账号；调岗同步组织归属（`IamAccountClient`，超时 1200ms，失败降级为「档案已建、账号待补」，见 02 文档异常章节）。
- 全部跨域事件先落 `outbox_event` 再投递，消费端按 `eventId` 幂等（`consumed_event` 主键 `(consumer, event_id)`）。
- 内部接口不经过用户端网关，调用方以受信头携带租户；跨租户读取直接 `403`（`HcmInternalController` 显式校验）。

## 5. 文档索引

| 序号 | 文档 | 主要读者 | 内容要点 |
| --- | --- | --- | --- |
| 00 | [00-README.md](00-README.md) | 全体 | 定位、单元覆盖、模块清单、索引、事实来源 |
| 01 | [01-需求规格说明书.md](01-需求规格说明书.md) | 产品、研发、测试 | 角色、场景、功能/非功能需求、验收标准 |
| 02 | [02-功能与工作流设计.md](02-功能与工作流设计.md) | 产品、研发 | 各模块流程、状态机、异常分支、跨域事件 |
| 03 | [03-数据库设计.md](03-数据库设计.md) | 研发、DBA | 44 张表字段、索引、RLS、迁移号 |
| 04 | [04-接口文档.md](04-接口文档.md) | 研发、联调方 | 逐接口方法/路径/权限码/请求/响应/错误码 |
| 05 | [05-UIUX设计.md](05-UIUX设计.md) | 设计、前端 | 页签清单、页面结构、关键交互、空态/错误态 |
| 06 | [06-测试用例.md](06-测试用例.md) | 测试 | 正常/异常/权限/边界用例与预期 |
| 07 | [07-性能测试报告.md](07-性能测试报告.md) | 研发、运维 | 本域实测数据与 SLO 对照、索引优化证据 |
| 08 | [08-安全评估报告.md](08-安全评估报告.md) | 安全、架构 | 敏感字段、权限、越权、脱敏、RLS |
| 09 | [09-部署运维手册.md](09-部署运维手册.md) | 运维 | 端口、依赖、启动、健康检查、常见故障 |
| 10 | [10-用户操作手册.md](10-用户操作手册.md) | HR、员工、经理 | 分角色操作步骤 |
| 11 | [11-系统管理员手册.md](11-系统管理员手册.md) | 租户管理员 | 组织、权限、字典、数据修复 |
| 12 | [12-交付与验收清单.md](12-交付与验收清单.md) | 交付双方 | 验收项、证据、签署 |

## 6. 事实来源与标注约定

### 6.1 事实来源清单

| 类别 | 路径 | 本次引用内容 |
| --- | --- | --- |
| 代码 | `backend/domains/hcm/src/main/java/com/fenglin/cloud/hcm/` | 6 个 Controller、13 个 Service/Repository、DTO 定义 |
| 迁移 | `backend/domains/hcm/src/main/resources/db/migration/`（V1–V11） | 44 张表、77 个索引、种子数据 |
| 迁移 | `backend/domains/hcm/src/main/resources/db/postgresql/`（V100–V104） | 42 条 RLS 策略、trigram 性能索引 |
| 配置 | `backend/domains/hcm/src/main/resources/application.yml` | 端口 8087、数据源、Flyway、IAM/事件/审计配置 |
| 契约 | `ecosystem/contracts/openapi/hcm.yaml` | 87 条路径 / 116 个操作 |
| 事件 | `ecosystem/contracts/events/fl.hcm.*.v1.schema.json` | 13 个事件主题 |
| 权限 | `backend/platform/iam/src/main/resources/db/migration/V7__hcm_permissions.sql`、`V11__attendance_permissions.sql`、`V16__talent_permissions.sql`、`V32__training_permissions.sql` | 18 个权限码与角色映射 |
| 前端 | `frontend/apps/hcm-app/src/` | 页签、视角派生、空态/错误态组件 |
| 架构 | `docs/architecture/01–07` | 三层架构、多租户、等保三级、SLO、事件机制、迁移规范 |
| 矩阵 | `docs/industry-matrix/01–05` | 单元行业适配、缺口模块、扩展架构 |
| 性能 | `docs/perf/03-结果与SLO对照.md`、`docs/perf/04-瓶颈定位与优化.md` | HCM 实测 P95 与优化幅度 |
| 部署 | `deploy/docker-compose.yml`、`infra/manifests/helm/`、`scripts/dev/start-local.sh` | 端口、依赖、健康检查 |

### 6.2 标注约定（贯穿全部文档）

| 标注 | 含义 | 处理要求 |
| --- | --- | --- |
| 无标注 | 已在基线代码/迁移/契约中实现，可直接研发与验收 | 按文档验收 |
| **【演示级】** | 代码中存在但仅满足演示与联调：种子数据固定、无审批流引擎、无附件实存等 | 上线前必须替换或明确告知客户 |
| **【未实现】** | 需求存在但基线未实现，文档只描述边界与缺口，不编造接口或表 | 进入需求池，不纳入本期验收 |
| **【跨域】** | 能力属于其它域（如薪酬在 `backend/domains/pay`），本域只提供契约或数据口径 | 按跨域契约验收 |

## 7. 交付边界与已知限制

| 编号 | 限制 | 影响 | 处置 |
| --- | --- | --- | --- |
| L-01 | 劳动合同附件仅保存元数据（`attachment_storage_key`），本域无文件服务与下载接口 | HR 无法在系统内预览合同原件 | 由 OAC/平台文件服务承接，见 02 文档 |
| L-02 | 招聘简历附件同样仅元数据 | 同上 | 同上 |
| L-03 | 无 BPM 审批引擎：请假/加班/Offer/培训计划审批为「单人审批 + 状态机」，非多级会签 | 复杂审批链需工作流中台 | 明确为演示级审批 |
| L-04 | 薪酬核算、个税、工资条不在本域（`backend/domains/pay`） | 「薪酬」页签不属于 HCM | 见 2.1 节跨域契约 |
| L-05 | 培训课件正文不落本域，仅引用 `article_id` | 需 OAC 在线 | 见 `trn_course_material` |
| L-06 | 劳务实名制、闸机/人脸考勤（`HCM-V01`）为行业缺失项 | 建筑工程行业不满足 | 见 `docs/industry-matrix/02-gap-module-catalog.md` |
| L-07 | 排班模板仅支持「模板 + 工作日集合」，无智能排班/客流预测 | 连锁零售排班效率受限 | 行业扩展 `CAND-20` |
| L-08 | 考勤打卡无防代打（人脸/设备指纹）校验，仅记录 IP/WiFi/经纬度/设备串 | 考勤真实性依赖制度 | 见 08 安全评估 |

## 8. 变更记录

| 版本 | 日期 | 变更人 | 变更内容 | 基线 commit |
| --- | --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 业务域产品经理 | 首次交付：建立 00–12 共 13 份文档，覆盖 5 个产品单元、44 张表、116 个对外操作、18 个权限码、13 个领域事件 | `3bc3683` |
