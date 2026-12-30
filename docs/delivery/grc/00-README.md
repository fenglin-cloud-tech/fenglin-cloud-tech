# 丰麟云合同（Fenglin Cloud Contract，GRC）· 交付文档集总览

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-GRC-DOC-00 |
| 文档名称 | 丰麟云合同交付文档集 · 总览（README） |
| 版本 | v1.0.0 |
| 编写日期 | 2026-12-22 |
| 编写人 | 业务域产品经理 |
| 评审状态 | 待评审（文档交付稿） |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线分支 / commit | `main` / `3bc3683`（`3bc3683f4c9570b83d88a42be95ea5618c5e7654`，2026-12-21） |
| 服务 | `backend/domains/grc`（Maven 工件 `fl-biz-grc`，`spring.application.name=fl-biz-grc`，缺省端口 8091） |
| 前端 | `frontend/apps/grc-app`（`@fl/grc-app` v0.1.0，端口 5179，微应用入口 `/apps/grc`） |
| 契约 | `ecosystem/contracts/openapi/grc.yaml`（62 path / 85 operation）、`ecosystem/contracts/events/fl.grc.*.v1.schema.json` |
| 适用范围 | 合同全生命周期（FL-GRC-01 / P0-6）、法务与诉讼（GRC-02 / P2-09）、内控与审计（GRC-03 / P2-10） |
| 编制口径 | 业务域产品矩阵（单元—能力—交付边界） |

## 目录

1. [产品定位](#1-产品定位)
2. [覆盖产品单元](#2-覆盖产品单元)
3. [模块清单](#3-模块清单)
4. [系统上下文与集成关系](#4-系统上下文与集成关系)
5. [文档索引](#5-文档索引)
6. [事实来源与标注约定](#6-事实来源与标注约定)
7. [交付边界与已知限制](#7-交付边界与已知限制)
8. [本次实测证据](#8-本次实测证据)
9. [变更记录](#9-变更记录)

---

## 1. 产品定位

丰麟云合同（Fenglin Cloud Contract，简称 GRC）是「丰麟云枢（Fenglin Cloud Hub）」企业综合管理操作系统中的**合同 / 法务 / 内控业务域产品矩阵**。官方统一标准定位为「企业综合管理操作系统 / 企业数字化中枢」的合同风控域成员，不单独对外改变平台定位。

| 维度 | 定位说明 |
| --- | --- |
| 平台归属 | 丰麟云枢「微服务中台 + 业务域产品矩阵 + 开放 API 生态」三层架构中的业务域产品矩阵成员 |
| 域内 SoR | 合同主数据（编号、类型、相对方、金额、起止、状态）、合同审批流水、签署登记、变更/续签/里程碑、合同到期提醒；法务案件与费用/回款；审计计划/项目/底稿/问题/整改/举报 |
| 对外定位 | 合同事务的统一工作入口：起草、审批、签署、生效、履约、变更、续签、终止、归档，以及法务案件与内控审计闭环，均在统一工作台 `/apps/grc` 内完成，无需切换系统 |
| 上游依赖 | IAM（账号、角色、11 个 GRC 权限码）、租户中台（`tenant_id` 上下文）、审计中台（`FL_AUDIT_URI`，缺省 `http://localhost:8084`）、工作台（应用注册 `fl-ctr`/`fl-grc-legal`/`fl-grc-audit`） |
| 下游消费 | CRM（合同 SoR 投影回写 `crm_sales_contract.grc_sync_status`）、FIN（生效事件生成 `fin_ar_plan` 应收计划）、PM（生效事件 upsert `pm_project_contract`）、工作台（事件驱动待办与提醒） |
| 部署形态 | SaaS 多租户原生；管理端（合同/法务/审计管理员）与用户端（业务负责人、审批人）分离视图；支持公有云 SaaS 与私有化混合部署 |
| 安全基线 | 全表 `tenant_id` 隔离 + PostgreSQL RLS 双保险（31 张业务表全部 `ENABLE/FORCE ROW LEVEL SECURITY`）；等保三级；统一权限码 + 域内 `@RequirePermission` 二次校验 |

一句话定位：**用一份合同主数据串起「起草—审批—签署—生效—履约—变更/续签—终止—归档」，并把生效结果以事件方式输送给应收、项目与销售合同，同时以法务与内控单元兜住合同风险的后端处置。**

## 2. 覆盖产品单元

本域在团队单元矩阵中以「交付码 + 官方码」双码标识，口径来源 `docs/industry-matrix/01-unit-industry-matrix.md` 第 80–82 行。

| 交付码 | 官方码 | 单元名称 | 工作台应用 | 路由 | 代码位置 | 优先级 | 交付状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P0-6 | FL-GRC-01 | 合同全生命周期 | `fl-ctr` | `/apps/grc` | `backend/domains/grc`（`GrcController`、`GrcContractService` 等）、`frontend/apps/grc-app` | P0 | 已实现（含种子数据） |
| P2-09 | GRC-02 | 法务与诉讼 | `fl-grc-legal` | `/apps/grc?tab=legal` | `backend/domains/grc`（`GrcLegalController`、`GrcLegalService`）、`frontend/apps/grc-app/src/legal` | P2 | 已实现（含种子数据） |
| P2-10 | GRC-03 | 内控与审计 | `fl-grc-audit` | `/apps/grc?tab=audit` | `backend/domains/grc`（`GrcAuditController`、`GrcAuditService`）、`frontend/apps/grc-app/src/audit` | P2 | 已实现（含种子数据） |

矩阵统计（`docs/industry-matrix/01-unit-industry-matrix.md` 第 136 行）：`GRC 合同风控 | 3 单元 | 27 项能力 | 22 通用 | 5 需配置 | 0 行业专属 | 0 未覆盖`。

行业缺口（`docs/industry-matrix/02-gap-module-catalog.md` 第 484–486 行）：`GRC-V01 分包合同与结算`（建筑工程行业，P1，估算 6–8 人周）——**当前未实现，不在本期交付范围**。

三单元共用同一个 Spring Boot 服务与同一个数据库 `fl_grc`，通过路径前缀划分单元边界：

| 单元 | 路径前缀 | 控制器 | 权限码 |
| --- | --- | --- | --- |
| 合同全生命周期 | `/api/grc` | `GrcController`、`GrcInternalController`（内部） | `grc:read`、`grc:contract:write`、`grc:contract:approve`、`grc:contract:sign`、`grc:contract:archive` |
| 法务与诉讼 | `/api/grc/legal` | `GrcLegalController` | `grc:legal:read`、`grc:legal:write`、`grc:legal:close` |
| 内控与审计 | `/api/grc/audit` | `GrcAuditController` | `grc:audit:read`、`grc:audit:write`、`grc:audit:execute` |

### 2.1 不在本域范围的相邻单元

| 单元 | 归属域 | 与本域关系 | 交接方式 |
| --- | --- | --- | --- |
| 销售合同台账 | `backend/domains/crm` | GRC 模式下 GRC 为合同 SoR，CRM 只保留商机与销售合同壳 | `POST /api/internal/grc/contracts`；事件 `fl.grc.contract.signed/terminated.v1` |
| 应收与开票 | `backend/domains/fin` | 本域**不落**应收计划，只发 `effective` 事件与税率/账期字段 | `fl.grc.contract.effective.v1` → `fin_ar_plan` |
| 项目合同 | `backend/domains/pm` | 本域**不维护**项目合同台账，只提供合同金额/税率/客户名投影 | `fl.grc.contract.effective.v1` → `pm_project_contract` |
| 电子签章平台 | 第三方 / 平台生态 | 本域**未实现**电子签章（无 CA、无时间戳、无签章图） | 【缺口】见 07 章与 02 文档 |
| 文件存储 | 平台对象存储 | 本域**未实现**合同文件本体存储，仅登记 `file_name/file_ref/file_hash` | 【缺口】 |

## 3. 模块清单

### 3.1 后端（`backend/domains/grc`，18 个 Java 类）

| 模块 | 主要类 | 数据表 | 表数 | 对外操作 |
| --- | --- | --- | --- | --- |
| 合同主流程 | `GrcController`、`GrcContractService`、`GrcSupport`、`GrcDtos` | `grc_contract*` | 6 | 20 |
| 合同资产（主数据） | `GrcMasterDataService`（类型/模板/条款/相对方） | `grc_contract_type`、`grc_contract_template`、`grc_clause`、`grc_template_clause`、`grc_counterparty` | 5 | 14 |
| 里程碑与提醒 | `GrcMilestoneService`、`GrcReminderService` | `grc_contract_milestone`、`grc_contract_reminder` | 2 | 6 |
| 内部接口 | `GrcInternalController`、`GrcInternalService` | — | — | 6（内部，未进 OpenAPI） |
| 法务与诉讼 | `GrcLegalController`、`GrcLegalService`、`GrcLegalAuditSupport`、`GrcLegalAuditDtos` | `grc_legal_*` | 9 | 23 |
| 内控与审计 | `GrcAuditController`、`GrcAuditService` | `grc_audit_*` | 10 | 28 |
| 事件与仓储 | `GrcTopics`、`GrcRepository`、`Outbox`（`fl-eventbus`） | `outbox_event`、`consumed_event` | 2 | — |
| **合计** | 3 个对外 Controller + 1 个内部 Controller | — | **33**（31 业务 + 2 基础设施） | **85 对外 + 6 内部** |

> 表数实测：`db/migration/V1__init.sql` 12 张、`V4__legal_audit.sql` 19 张、`V2__outbox.sql` 2 张，合计 33 张；RLS 覆盖 31 张业务表（`postgresql/V100__grc_rls.sql` 12 张、`V101__grc_legal_audit_rls.sql` 19 张）。

### 3.2 前端（`frontend/apps/grc-app`）

| 目录 / 文件 | 职责 | 关键视图 |
| --- | --- | --- |
| `src/App.vue`（771 行） | 单页壳：页签路由（`tab`/`section`）、视角切换、权限裁剪、动作可用性判定 | — |
| `src/components/` | 合同看板、合同列表、合同详情、起草/动作弹窗、模板库、相对方、提醒、状态徽标 | `DashboardView`、`ContractListView`、`ContractDetail`、`ContractFormDialog`、`ContractActionDialog`、`TemplateLibraryView`、`PartyView`、`ReminderView` |
| `src/legal/` | 法务工作台：案件、律所律师、费用、回款、咨询、知识产权、法律风险 | `LegalCaseView`、`LawyerView`、`LegalFeeView`、`ConsultationView`、`IpAssetView`、`LegalRiskView` |
| `src/audit/` | 审计工作台：风险矩阵、流程与控制点、计划、项目、底稿、问题与整改、举报调查 | `RiskMatrixView`、`ControlView`、AuditPlanView、`WorkpaperView`、`IssueView`、`WhistleView` |
| `src/permissions.js` | 11 个权限码常量与视角派生（`resolveViewMode`） | — |
| `src/api.js`、`src/mock/` | 真实接口客户端与演示数据（`src/mock/data.js` 2356 行） | mock 开关 `?grcMock=0|1` |

### 3.3 交付物形态

| 形态 | 产物 | 说明 |
| --- | --- | --- |
| 后端服务 | `fl-biz-grc`（Spring Boot 3 + JDBC + Flyway） | H2 内存库（开发）/ PostgreSQL（`postgres` profile） |
| 前端微应用 | `frontend/apps/grc-app/dist/grc-app.js`（ESM lib，`name=FlGrcApp`）+ `grc-app.css` | 统一工作台在 `/apps/grc` 动态装载 |
| 数据库 | `fl_grc` | 迁移 8 个脚本（`db/migration` 6 + `db/postgresql` 2） |
| 契约 | `grc.yaml`（62 path / 85 op）+ 8 个事件 schema | OpenAPI 3.0.3、JSON Schema |

## 4. 系统上下文与集成关系

```mermaid
flowchart LR
    subgraph 用户端
        WB["丰麟云枢工作台<br/>/apps/grc"]
        BIZ["商务 / 合同管理员"]
        LEGAL["法务专员"]
        AUD["内控审计"]
        APP["审批人"]
    end

    subgraph 平台底座
        GW["用户端网关<br/>鉴权 / 权限位图"]
        IAM["IAM<br/>11 个 GRC 权限码"]
        TEN["租户中台<br/>tenant_id"]
        AUDIT["审计中台 :8084"]
    end

    subgraph 合同域["丰麟云合同 fl-biz-grc :8091"]
        CTR["合同全生命周期<br/>/api/grc"]
        LEG["法务与诉讼<br/>/api/grc/legal"]
        AUDM["内控与审计<br/>/api/grc/audit"]
        INT["内部接口<br/>/api/internal/grc"]
        OUTBOX[("outbox_event")]
    end

    subgraph 消费方
        CRM["CRM fl-biz-crm"]
        FIN["FIN（应收）"]
        PM["PM（项目）"]
    end

    BIZ --> WB --> GW --> CTR
    APP --> WB
    LEGAL --> WB
    AUD --> WB
    GW --> LEG & AUDM
    CTR & LEG & AUDM --> IAM
    CTR & LEG & AUDM --> TEN
    CTR & LEG & AUDM --> AUDIT
    CTR & LEG & AUDM --> OUTBOX
    OUTBOX -.->|"signed / terminated"| CRM
    OUTBOX -.->|"effective"| FIN
    OUTBOX -.->|"effective"| PM
    CRM -->|"建单 / 提交 / 签署 / 终止"| INT
```

关键集成事实（均来自基线代码）：

| 集成点 | 触发 | 落地方 | 幂等键 |
| --- | --- | --- | --- |
| CRM 建合同 | `fl.crm.contract-mode=GRC` 时 CRM 调 `POST /api/internal/grc/contracts` | `grc_contract`（`crm_contract_id`） | 唯一索引 `uk_grc_contract_crm(tenant_id, crm_contract_id)`，重复返回 `duplicated=true` |
| CRM 签署/终止 | CRM 调内部 `submit`→`sign` / `terminate` | `grc_contract_signature`、`grc_contract.status` | 状态机校验，越界 409 |
| 合同生效 | 用户侧 `perform` 或内部 `effective` 发 `fl.grc.contract.effective.v1` | FIN `fin_ar_plan`、PM `pm_project_contract` | FIN `source_ref=grc-contract:{id}:effective:{revision}`；PM `source_ref=grc-contract:{id}` |
| 合同签署/终止回写 | 事件 `signed`/`terminated` | CRM `crm_sales_contract.grc_sync_status` | 消费端 `consumed_event(consumer,event_id)` |
| 操作留痕 | 全部写操作 | 审计中台 `FL_AUDIT_URI` | `requestId` |

## 5. 文档索引

| 序号 | 文档 | 主要读者 | 内容要点 |
| --- | --- | --- | --- |
| 00 | [00-README.md](00-README.md) | 全体 | 定位、单元覆盖、模块清单、索引、事实来源、交付边界 |
| 01 | [01-需求规格说明书.md](01-需求规格说明书.md) | 产品、研发、测试 | 角色、场景、FR/NFR 编号、验收标准 |
| 02 | [02-功能与工作流设计.md](02-功能与工作流设计.md) | 产品、研发 | 合同全生命周期状态机、GRC/CRM 双签署模式、FIN 应收与 PM 项目投影、法务与审计闭环、异常分支 |
| 03 | [03-数据库设计.md](03-数据库设计.md) | 研发、DBA | 33 张表逐表字段、索引、RLS、迁移号、编号规则、种子数据 |
| 04 | [04-接口文档.md](04-接口文档.md) | 研发、联调方 | 85 个对外操作 + 6 个内部操作、错误码、幂等、事件 schema |
| 05 | [05-UIUX设计.md](05-UIUX设计.md) | 设计、前端 | 页签地图、页面结构、关键交互、权限与空态/错误态、演示视角 |
| 06 | [06-测试用例.md](06-测试用例.md) | 测试 | 按 17 个后端测试类 + 12 个前端 spec 组织的用例表 |
| 07 | [07-性能测试报告.md](07-性能测试报告.md) | 研发、运维 | SLO 对照、代码级性能分析、实测/未实测标注、容量模型 |
| 08 | [08-安全评估报告.md](08-安全评估报告.md) | 安全、架构 | 等保三级映射、权限矩阵、租户隔离、敏感字段、内部接口缺陷 |
| 09 | [09-部署运维手册.md](09-部署运维手册.md) | 运维 | 端口、依赖、启动、健康检查、日志、事件传输、备份、故障排查 |
| 10 | [10-用户操作手册.md](10-用户操作手册.md) | 法务、商务、审批人 | 分角色分步操作（含界面路径与按钮） |
| 11 | [11-系统管理员手册.md](11-系统管理员手册.md) | 租户管理员 | 模板、编号、权限、提醒四类管理任务 + 主数据维护 |
| 12 | [12-交付与验收清单.md](12-交付与验收清单.md) | 交付双方 | 验收项、证据、签署表 |

## 6. 事实来源与标注约定

### 6.1 事实来源清单

| 类别 | 路径 | 本次引用内容 |
| --- | --- | --- |
| 代码 | `backend/domains/grc/src/main/java/com/fenglin/cloud/grc/` | `GrcController`、`GrcContractService`、`GrcMasterDataService`、`GrcMilestoneService`、`GrcReminderService`、`GrcInternalController/Service`、`GrcLegalController/Service`、`GrcAuditController/Service`、`GrcSupport`、`GrcLegalAuditSupport`、`GrcRepository`、`GrcTopics` |
| 迁移 | `backend/domains/grc/src/main/resources/db/migration/V1__init.sql`（12 表）、`V2__outbox.sql`、`V3__seed.sql`、`V4__legal_audit.sql`（19 表）、`V5__seed_legal_audit.sql`、`V6__cross_domain.sql` | 33 张表、索引、种子、跨域字段 |
| 迁移 | `backend/domains/grc/src/main/resources/db/postgresql/V100__grc_rls.sql`、`V101__grc_legal_audit_rls.sql` | 31 张业务表 RLS |
| 配置 | `backend/domains/grc/src/main/resources/application.yml` | 端口 8091、数据源、Flyway、事件、审计、32KB 请求头 |
| 契约 | `ecosystem/contracts/openapi/grc.yaml` | 62 path / 85 operation |
| 事件 | `ecosystem/contracts/events/fl.grc.*.v1.schema.json` | 8 个事件主题 |
| 权限 | `backend/platform/iam/src/main/resources/db/migration/V13__grc_permissions.sql`、`V29__grc_legal_audit_permissions.sql` | 11 个权限码与角色映射 |
| 前端 | `frontend/apps/grc-app/src/`（`App.vue`、`permissions.js`、`api.js`、`constants.js`、`components/`、`legal/`、`audit/`、`mock/`） | 页签、视角、组件行数、mock 开关 |
| 工作台 | `backend/domains/workbench/src/main/resources/db/migration/V23__grc_legal_audit_apps.sql` | 三个应用注册 |
| 架构 | `docs/architecture/01–07` | 三层架构、多租户、等保三级、SLO、事件机制 |
| 矩阵 | `docs/industry-matrix/01-unit-industry-matrix.md`、`02-gap-module-catalog.md` | 单元行、缺口模块 `GRC-V01` |
| 性能 | `docs/perf/` | 无 GRC 专项压测（见 07 文档标注） |
| 部署 | `deploy/docker-compose.yml`、`infra/manifests/helm/fenglin-cloud-hub/values.yaml`、`frontend/apps/grc-app/scripts/dev/start-local.sh` | 服务定义、库列表、本地启动 |
| 测试 | `backend/domains/grc/src/test/java/com/fenglin/cloud/grc/`（17 个测试类）、`frontend/apps/grc-app/src/**/__tests__`（12 个 spec） | 33 个后端用例、前端单测 |

### 6.2 标注约定（贯穿全部文档）

| 标注 | 含义 | 处理要求 |
| --- | --- | --- |
| 无标注 | 已在基线代码/迁移/契约中实现，可直接研发与验收 | 按文档验收 |
| **【演示级】** | 代码存在但仅满足演示与联调（种子固定、视角模拟、无外部集成） | 上线前必须替换或书面告知客户 |
| **【未实现】** | 需求存在但基线未实现，文档只写边界与缺口，不编造接口或表 | 进入需求池，不纳入本期验收 |
| **【跨域】** | 能力属其它域（CRM/FIN/PM），本域只提供契约或数据口径 | 按跨域契约验收 |
| **【缺口】** | 已确认的实现缺失，且影响交付完整性 | 在 12 文档中作为「不通过项」或「带条件通过」 |

## 7. 交付边界与已知限制

基线代码实测确认的 14 项限制（详细论证见 [08-安全评估报告.md](08-安全评估报告.md) 与各专题文档）：

| 编号 | 限制 | 影响 | 标注 |
| --- | --- | --- | --- |
| L-01 | 合同文件本体不落库：`grc_contract_signature` 仅存 `file_name/file_ref/file_hash`，无上传/下载/预览接口，无对象存储对接 | 无法在系统内查看合同原件 | 【未实现】 |
| L-02 | 无电子签章：`INTERNAL` 仅登记「内部电子签署」，无 CA、无时间戳、无签章图、无签署方身份核验；`SCAN` 仅登记扫描件引用 | 不具备法律意义的电子签名能力 | 【未实现】 |
| L-03 | 无多级 BPM：审批为「提交 → 单人审批（APPROVE/REJECT）→ 回 DRAFT 或 APPROVED」，无会签/或签/加签/转办/审批链配置/超时升级；`grc_contract_approval` 仅为流水 | 复杂审批组织需线下补位 | 【未实现】 |
| L-04 | 无定时任务：提醒扫描、到期状态推进（无 `EXPIRED` 落库）、里程碑逾期刷新依赖读取时或手工 `POST /reminders/scan` | 提醒不及时 | 【缺口】 |
| L-05 | 模板 `content` 为 `VARCHAR(4000)` 纯文本，无富文本/占位符渲染/版本对比；合同表无 `template_id`，模板与合同无落库关联 | 模板只能作为文案参考 | 【演示级】 |
| L-06 | 相对方无准入/黑名单审批流、无工商外部核验、无与 SCM/CRM 主数据同步 | 相对方风险控制弱 | 【未实现】 |
| L-07 | 合同无附件表、无履约收付款台账（应收由 FIN 生成）、无发票/验收单关联 | 履约过程缺凭证 | 【未实现】/【跨域】 |
| L-08 | 法务：案件无文书附件、无阶段回退、费用不接财务付款审批、回款不联动 AR 核销、知识产权无续展提醒任务 | 法务闭环不完整 | 【未实现】 |
| L-09 | 审计：计划无多级会签、项目结项不强制底稿全部复核、整改单轮、举报无对外匿名门户与加密存储、无取证附件 | 审计证据链弱 | 【未实现】 |
| L-10 | 内部接口 `GET /api/internal/grc/contracts/{id}` 复用 `internalService.submit()`，GET 存在写副作用；内部 submit 写 `PENDING`（不在契约状态枚举内） | 接口语义错误、状态越界 | 【缺口】 |
| L-11 | 合同日期仅校验 `endDate >= startDate`；金额仅校验非负，允许 0，无精度/币种换算 | 脏数据风险 | 【缺口】 |
| L-12 | 合同变更无审批：变更直接 `EFFECTIVE`，无前后快照表（快照仅时间线文字） | 变更不可追溯审批 | 【未实现】 |
| L-13 | 无数据导出/报表接口（看板为聚合查询） | 无法导出对账 | 【未实现】 |
| L-14 | `docs/perf` 无 GRC 专项压测数据 | 性能结论只能给设计目标 | 【未实测】 |

## 8. 本次实测证据

本文档集引用的唯一一手执行证据为 2026-12-22 在本工作区执行的后端测试：

```bash
JAVA_HOME=/home/trae/toolchain/jdk-21.0.13.1+2 \
PATH=$JAVA_HOME/bin:/home/trae/toolchain/apache-maven-3.9.9/bin:$PATH \
mvn -o -pl backend/domains/grc test
```

结果：`Tests run: 33, Failures: 2, Errors: 0, Skipped: 0`（通过 31，失败 2）。两条失败均为**日期敏感用例**，非功能缺陷：

| 用例 | 断言 | 实际 | 成因 |
| --- | --- | --- | --- |
| `GrcEventIdempotencyTest.lifecycleTransitionsPublishSingleEventEach:98` | 30 天内到期合同 = 3 | 2 | 种子 `ctr_demo_007` 到期日 2026-12-20 早于执行日 2026-12-22，被 `end_date BETWEEN now AND now+30` 排除 |
| `GrcReminderTest.expiringContractsGenerateIdempotentReminders:42` | 同上 | 2 | 同上 |

处置：不改代码、不改种子，在 [06-测试用例.md](06-测试用例.md) 与 [07-性能测试报告.md](07-性能测试报告.md) 中作为「已知基线失败」登记，交付验收按「带条件通过」处理。

## 9. 变更记录

| 版本 | 日期 | 变更内容 | 编写人 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 首次交付：基于 `main@3bc3683` 实测代码/迁移/契约生成 13 份文档 | 业务域产品经理 |
