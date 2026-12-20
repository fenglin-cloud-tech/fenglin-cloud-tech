# P2 批次一 GRC 扩展报告（P40：法务与诉讼 / 内控与审计）

## 1. 基线与交付结论

| 项 | 内容 |
| --- | --- |
| 基线 | `4814a60`（`p2-batch1-manufacturing`，P2 批次一制造闭环） |
| 工作分支 | `p40-grc-legal-audit`（本地，未 push、未打 tag） |
| 扩展范围 | `domains/grc`、`platform/iam`、`domains/workbench`、`ecosystem/contracts`、`scripts/smoke-test.py` |
| 未改动 | `web/`、`docs/`、仓库根 `README.md` |
| 测试 | `mvn -B test`：**466 通过 / 1 失败**；唯一失败为 MOM 预置日期型用例 `MomEquipmentTpmTest`（基线 `4814a60` 同样复现，见 4.1）；本次改动模块 `fl-biz-grc` 32、`fl-workbench` 36、`fl-iam` 19 全部通过 |
| 事件 | `fl.grc.legal.case.closed.v1`、`fl.grc.audit.finding.raised.v1`，经事务性 Outbox 投递 |

## 2. 数据模型（Flyway）

新增 `V4__legal_audit.sql`（19 张业务表，全部带 `tenant_id`）：

- GRC-02 法务与诉讼：`grc_legal_case`、`grc_legal_case_stage`、`grc_legal_law_firm`、
  `grc_legal_lawyer`、`grc_legal_fee`、`grc_legal_recovery`、`grc_legal_consultation`、
  `grc_legal_ip_asset`、`grc_legal_risk`。
- GRC-03 内控与审计：`grc_audit_risk`、`grc_audit_process`、`grc_audit_control_point`、
  `grc_audit_plan`、`grc_audit_project`、`grc_audit_workpaper`、`grc_audit_finding`、
  `grc_audit_rectification`、`grc_audit_report`、`grc_audit_investigation`。

`V101__grc_legal_audit_rls.sql` 对上述 19 张表逐一
`ENABLE/FORCE ROW LEVEL SECURITY`，策略统一为
`tenant_id = current_setting('app.tenant_id', true)`，与业务层
`WHERE tenant_id = ?` 形成双保险。

`V5__seed_legal_audit.sql`（租户 `tnt_demo`）：

- 5 起案件覆盖 `FILED`/`TRIAL`/`JUDGMENT`/`ENFORCEMENT`/`CLOSED` 全部阶段（15 条阶段流水）；
  2 家律所、3 名外聘律师、8 条案件费用（含已付/待付）、2 笔回款；
  3 张法律咨询工单（待受理/已答复/已关闭）、4 项知识产权（商标注册/商标临期/专利实审/软著）、
  3 条法律风险（高/中/低，含已关闭）。
- 2 份审计计划（执行中/草稿）、2 个审计项目、3 份底稿（已复核/已提交）、
  2 条内控流程与 5 个关键控制点、4 项风险矩阵（含重大）、3 个问题（待整改/整改中/已关闭）、
  3 条整改（待开始/待验证/已验证）、2 条匿名举报（`ANON-2026-0001/0002`）与 1 起已结案调查。
- 租户 `tnt_second` 不预置数据，用于跨租户隔离验证。

## 3. 接口与契约要点

契约文件：`ecosystem/contracts/openapi/grc.yaml`（62 个 path、103 个 schema，无悬空 `$ref`）。

### 3.1 权限矩阵

| 权限点 | 覆盖动作 |
| --- | --- |
| `grc:legal:read` | 案件/详情、律所、律师、咨询、知识产权、法律风险、法务看板 |
| `grc:legal:write` | 立案/修改/阶段推进、费用、回款、律所与律师登记、咨询建单/答复/关闭、知产与风险登记 |
| `grc:legal:close` | 案件结案（发布结案事件） |
| `grc:audit:read` | 审计看板、风险矩阵、内控流程、计划、项目、底稿、问题、整改、举报、调查 |
| `grc:audit:write` | 风险矩阵/流程/控制点/计划/项目/底稿/整改/举报的创建与维护 |
| `grc:audit:execute` | 计划批准、项目启动/结项、底稿提交/复核、问题提出、整改提交/验证、发起调查/结案 |

IAM 迁移 `V28__grc_legal_audit_permissions.sql` 为 `PLATFORM_ADMIN`、`TENANT_ADMIN` 授全量，
`LEGAL_COUNSEL`/`COMPLIANCE_OFFICER`/`AUDIT_MANAGER`/`AUDITOR`/`FINANCE_MANAGER`/`HR_MANAGER`
按职责最小授权；域内 `@RequirePermission` 二次校验，法务与审计权限互不越界。

### 3.2 状态机

- 法务案件：`FILED` → `TRIAL` → `JUDGMENT` → `ENFORCEMENT` → `CLOSED`。
  只允许向前推进（可跳阶，回退返回 409）；`JUDGMENT`/`ENFORCEMENT` 可结案，
  重复结案 409；进入判决/执行自动回填对应日期。
- 审计计划：`DRAFT` → `APPROVED` → `IN_PROGRESS` → `COMPLETED`（项目启动联动执行中，
  计划下项目全部结项自动完成）。
- 审计项目：`PLANNED` → `IN_PROGRESS` → `CLOSED`；存在未关闭问题时结项返回 409。
- 审计底稿：`DRAFT` → `SUBMITTED` → `REVIEWED`。
- 问题与整改：问题 `OPEN` → `RECTIFYING` → `VERIFIED` → `CLOSED`；
  整改 `PENDING` → `SUBMITTED` → `VERIFIED`/`REJECTED`，同一问题下整改全部验证通过后问题自动关闭。
- 举报与调查：举报 `RECEIVED` → `INVESTIGATING` → `CLOSED`；调查 `ONGOING` → `CLOSED`，
  结案需填写调查结论并联动关闭举报。

### 3.3 编号规则

`LGL-{年}-{4位}`（案件）、`LF-`（费用）、`LR-`（回款）、`LC-`（咨询）、`IP-`（知识产权）、
`LRK-`（法律风险）、`AR-`（风险矩阵）、`APL-`（审计计划）、`AP-`（审计项目）、`WP-`（底稿）、
`AF-`（问题）、`WB-`（举报）、`ANON-`（匿名编号）、`IV-`（调查）；按租户计数并在冲突时顺延。

### 3.4 事件契约

| 事件 | 触发点 | 关键字段 |
| --- | --- | --- |
| `fl.grc.legal.case.closed.v1` | 案件结案 | `caseId`、`caseNo`、`title`、`tenantId`、`caseType`、`stage=CLOSED`、`claimAmount`、`currency`、`result`、`lawFirmName`、`lawyerName`、`ownerName`、`recoveredAmount`、`closedAt`、`occurredAt` |
| `fl.grc.audit.finding.raised.v1` | 问题提出 | `findingId`、`findingNo`、`tenantId`、`projectId`、`projectNo`、`title`、`severity`、`category`、`responsibleDept`、`responsiblePerson`、`dueDate`、`status=OPEN`、`raisedBy`、`raisedAt` |

两者均写入 `outbox_event`（含 `eventId` 幂等键），schema 位于
`ecosystem/contracts/events/`；重复结案/重复推进被 409 拦截，保证同一业务事件只落一条。

### 3.5 工作台入口

`domains/workbench/V23__grc_legal_audit_apps.sql` 为两个租户新增并订阅：

| appId | 名称 | 入口 |
| --- | --- | --- |
| `fl-grc-legal` | 法务与诉讼 | `/apps/grc?tab=legal` |
| `fl-grc-audit` | 内控与审计 | `/apps/grc?tab=audit` |

原 `fl-ctr`（合同全生命周期，`/apps/grc`）保持不变；应用总数由 38/40 更新为 40/42，
已同步修正 `WorkbenchAppTest`、`WorkbenchTenantIsolationTest` 与 `scripts/smoke-test.py`。

## 4. 冒烟与测试覆盖

| 测试类 | 覆盖 |
| --- | --- |
| `GrcLegalFlowTest` | 立案 → 审理 → 判决 → 执行 → 关闭全链路；费用/回款；阶段回退 409；重复结案 409；结案事件 payload 校验 |
| `GrcAuditFlowTest` | 计划创建/批准 → 项目立项/启动 → 底稿编制/提交/复核 → 问题提出（事件）→ 整改提交/验证 → 问题关闭 → 项目结项/计划完成；未整改禁止结项；匿名举报 → 调查 → 结案 |
| `GrcLegalAuditPermissionTest` | 法务读/写/结案与审计读/写/执行分离；法务与审计权限互斥；缺租户 401 |
| `GrcLegalAuditTenantIsolationTest` | 列表按租户过滤；跨租户按 ID 读取 404 |
| `GrcLegalAuditRlsPolicyMigrationTest` | 19 张表均含 `tenant_id` 且启用/强制 RLS |
| `GrcLegalAuditSeedTest` | 案件全阶段、律师与费用、审计项目/问题/整改、匿名编号与调查种子覆盖 |

`mvn -B test`：466 通过 / 1 失败（全仓 467 个），其中 `fl-biz-grc` 32 个（基线 15 + 新增 17）、
`fl-workbench` 36 个、`fl-iam` 19 个全部通过；`scripts/smoke-test.py` 语法校验通过，
并将应用清单断言更新为 40 已订阅 / 2 未开通 / 42 总数，新增两个 GRC 应用入口断言。

### 4.1 唯一失败用例：MOM 预置日期型用例（非本次改动引入）

`fl-biz-mom` 的 `MomEquipmentTpmTest.checkMaintenanceDowntimeAndOee` 失败：
OEE 查询窗口硬编码 `from=to=2026-12-18`，但报工记录使用服务端当前时间；跨过
2026-12-18 24:00 后质量率由 90.0 变为 0.0（`$.data.quality expected:<90.0> but was:<0.0>`）。

- 在基线 `4814a60` 的独立 worktree 上执行
  `mvn -pl domains/mom test -Dtest=MomEquipmentTpmTest`，**同样失败**，证明属基线日期敏感缺陷。
- 该用例与 GRC 改动无代码交集（本次未修改 `domains/mom`），故未在本批次内改动；
  建议后续将 MOM 该用例的 OEE 查询窗口与报工时间统一为 `LocalDate.now()`。
- 本次改动模块回归命令：
  `mvn -B -pl domains/grc,domains/workbench,platform/iam test` → BUILD SUCCESS（87 个用例全绿）。

## 5. 已知缺口（未完成项）

1. 案件阶段不支持回退与撤销，也无文书附件、在线用印与法院文书 OCR 归档，仅结构化台账。
2. 费用仅登记状态（待付/已付），未接财务付款审批与凭证生成；回款未与 AR 核销联动。
3. 知识产权无续展提醒定时任务与事件，仅提供 `EXPIRING` 状态查询；专利/商标官文未接入。
4. 审计计划为单版本，未做年度版本管理与多级会签；项目结项不强制底稿全部复核。
5. 整改为单轮计划，不支持同一问题多轮整改版本与逾期升级；验证仅通过/驳回两态。
6. 举报无对外匿名门户与内容加密存储，调查未提供取证材料附件与访谈笔录。
7. 本次仅交付后端与工作台入口，`/apps/grc?tab=legal|audit` 前端页签由 `web/` 侧对接（按要求未改 `web/`）。
8. 网关沿用现有 `/api/grc` 路由，未调整部署清单；PostgreSQL 仅做迁移静态校验，运行验证使用
   H2 PostgreSQL 模式（全绿），未起独立 PG 实例联调。

## 6. 交付物

| 类型 | 路径 |
| --- | --- |
| 代码提交 | `p40-grc-legal-audit` 分支（见报告末尾提交 SHA） |
| bundle | `/trae/shared/agv2_2b79e26a53b68d473aa0f3007f1e529b8f0a328d/p40-grc-legal-audit-backend/fenglin-cloud-hub-p40-grc-legal-audit.bundle`（增量包，前置引用 `4814a60`） |
| patch（基于 `4814a60`） | `/trae/shared/agv2_2b79e26a53b68d473aa0f3007f1e529b8f0a328d/p40-grc-legal-audit-backend/p40-grc-legal-audit-on-4814a60.patch` |
| 本报告 | 仓库根 `P40-GRC-LEGAL-AUDIT-REPORT.md`（同份复制到共享目录） |

## 7. 提交

| 项 | 值 |
| --- | --- |
| 代码提交 SHA | `d3885c02f7d3e70c3a56882b8a244052f898ee4d` |
| 基线 | `4814a60088dd859d4ca899983f0b0829f0efeda9` |
| 分支 | `p40-grc-legal-audit`（仅本地，未 push、未打 tag） |
| 说明 | 本报告在代码提交之后单独提交，代码 SHA 不含本文件 |
