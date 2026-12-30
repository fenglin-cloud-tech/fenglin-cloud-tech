# 丰麟云枢·平台中台 交付文档集（README）

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-PLAT-00 |
| 文档版本 | V1.0.0 |
| 编制日期 | 2026-12-22 |
| 代码基线 | 仓库 `fenglin-cloud-tech`，分支 `main`，提交 `3bc3683`（`3bc3683f4c9570b83d88a42be95ea5618c5e7654`） |
| 交付对象 | 丰麟云创科技有限公司 · 丰麟云枢平台中台 |
| 文档状态 | 交付版（依据代码与仓库内既有设计/性能/合规材料编写，未修改任何代码） |
| 适用范围 | `backend/platform/` 下 12 个模块（gateway、iam、tenant、billing、authz、audit、eventbus、rls、workbench、search、suite、integration、common）及其配套迁移脚本、契约、前端管理端与工作台页面 |

---

## 目录

- [1. 产品概述](#1-产品概述)
- [2. 单元与模块清单](#2-单元与模块清单)
- [3. 交付文档索引](#3-交付文档索引)
- [4. 版本与基线](#4-版本与基线)
- [5. 文档编写口径与能力标注规则](#5-文档编写口径与能力标注规则)
- [6. 事实来源清单](#6-事实来源清单)
- [7. 阅读建议](#7-阅读建议)
- [8. 文档关系图](#8-文档关系图)

---

## 1. 产品概述

### 1.1 产品定位

**丰麟云枢（Fenglin Cloud Hub）** 定位为**企业综合管理操作系统 / 企业数字化中枢**。平台中台（以下简称"中台"）是云枢的底座：向上以单一工作入口聚合全部自研 SaaS 套件，向下统一多租户、身份、权限、计费、审计、事件、搜索与集成能力。

架构严格采用三层：

| 层 | 职责 | 代码落点 |
| --- | --- | --- |
| 微服务中台 | 身份、租户、计费、权限、审计、事件、搜索、集成等横切能力 | `backend/platform/*`（12 个 Maven 模块） |
| 业务域产品矩阵 | 15 个业务域服务（HCM/FIN/SCM/EAM/BI/OAC/CRM/MOM/PAY/AI/EXPENSE/CLN/EDU/WORKBENCH 等） + 行业垂直单元 | `backend/domains/*`（本文档集只覆盖其与中台的交互边界） |
| 开放 API 生态 | OpenAPI 3.1 契约 + 事件契约 + 连接器开放接入 | `ecosystem/contracts/openapi/*.yaml`、`ecosystem/contracts/events/*.schema.json` |

### 1.2 中台解决的核心问题

1. **单一入口**：用户登录后在工作台（`frontend/workbench`）内完成全部场景操作；套件安装后由 `wb_app` / `wb_app_subscription` 投影为应用磁贴，无需切换系统。
2. **多租户原生**：租户隔离分 L0（共享库 + 行级 RLS）/ L1（共享实例 + 独立 Schema）/ L2（独立实例）三级，支持在线迁移与 72 小时回滚窗口。
3. **管理端与用户端分离**：网关以 profile 拆分用户面（8080）与管理面（8090）；用户面显式拒绝 `/api/admin/**` 与 `/api/internal/**`。
4. **商业闭环**：套餐 → 订阅 → 账单 → 收款 → 发票 → 退款/调整，配套权益与配额下发到网关与业务域。
5. **可审计**：审计事件只追加、SHA-256 哈希链、日终签名锚定、180 天热留存 + 受控归档。

### 1.3 交付形态

| 形态 | 说明 | 代码/配置依据 |
| --- | --- | --- |
| 公有云 SaaS | 多租户 L0 池化为主，按需升级 L1/L2 | `docs/architecture/02-多租户与部署架构.md` |
| 私有化 / 混合部署 | `infra/manifests/k8s/*`（NetworkPolicy、ClusterIP、独立 PostgreSQL）与 `deploy/docker-compose.yml` | `deploy/` |
| 本地开发 | 各模块 H2（`MODE=PostgreSQL`）内存库 + Flyway `classpath:db/migration` | 各模块 `src/main/resources/application.yml` |

---

## 2. 单元与模块清单

### 2.1 中台模块与端口

端口取自各模块 `src/main/resources/application.yml` 的 `server.port`；网关路由见 `backend/platform/gateway/src/main/resources/application.yml`。

| 模块 | Maven 模块路径 | Spring 应用名 | 端口 | 职责 | 主要迁移号段 |
| --- | --- | --- | --- | --- | --- |
| 网关 | `backend/platform/gateway` | `fl-gateway` | **8080**（用户面）/ **8090**（`admin` profile） | JWT 校验、受信头覆盖、令牌吊销、权益门禁、租户限流、CORS、压缩 | 无（无数据库） |
| 身份 | `backend/platform/iam` | `fl-mid-iam` | 8081 | 登录/激活/改密/切租户、MFA(TOTP)、RBAC、三员分离、席位配额 | V1–V135、postgresql V100/V101/V105/V121 |
| 租户 | `backend/platform/tenant` | `fl-mid-tenant` | 8082 | 租户开通 Saga、套件目录/安装/升级/卸载、权益快照、功能开关、隔离与迁移、备份 | V1–V3、V120–V131、V200/V201、postgresql V100/V123/V132/V133 |
| 权限 | `backend/platform/authz` | `fl-mid-authz` | 8083 | 权限点查询与判定（`/api/authz/permissions`、`/api/authz/check`） | 无 |
| 审计 | `backend/platform/audit` | `fl-mid-audit` | 8084 | 审计采集、检索、导出、哈希链校验、锚定、留存归档 | V1/V2、V102、V104、postgresql V100/V101/V103/V105 |
| 计费 | `backend/platform/billing` | `fl-mid-billing` | 8100 | 套餐/订阅/账单/收款/发票/退款/调整/用量与配额 | V1–V6、postgresql V100 |
| 集成 | `backend/platform/integration` | `fl-mid-integration` | 8101 | 连接器目录、实例与凭据、映射、同步任务、Webhook、死信 | V1–V3、V101、V200、postgresql V100 |
| 搜索 | `backend/platform/search` | `fl-mid-search` | 8102 | 索引定义、文档索引、统一检索、联想、聚合、四层 ACL | V1–V4、postgresql V100/V101 |
| 套件工厂 | `backend/platform/suite` | `fl-mid-suite` | 8103 | 套件包上传/导入/校验/试装/发布/弃用/导出、市场与评审 | V1–V3、postgresql V100 |
| 行级安全 | `backend/platform/rls` | —（库） | — | `TenantRlsDataSource`、`TenantRoutingDataSource`、连接预算 | 无（由各模块 postgresql 迁移落地策略） |
| 事件总线 | `backend/platform/eventbus` | —（库） | — | `OutboxStore`、`OutboxRelay`、`ProcessedEventStore`、`EventEnvelope` | 无（各模块自带 `outbox_event` / `consumed_event`） |
| 公共能力 | `backend/platform/common` | —（库） | — | `ApiResponse`、`ApiException`、`GlobalExceptionHandler`、`JwtService`、`PermissionInterceptor`、`UnitEntitlementInterceptor`、`ServiceAuthFilter`、`AuditClient` | 无 |

> `workbench`（工作台）在仓库中实现于业务域服务 `backend/domains/workbench`（端口 **8086**），不属于 `backend/platform/`，但它是中台"统一待办/消息/应用磁贴"能力的运行体，本文档集按中台交付范围一并覆盖。

### 2.2 相关业务域端口（仅列边界）

| 服务 | 端口 | 服务 | 端口 | 服务 | 端口 |
| --- | --- | --- | --- | --- | --- |
| expense | 8085 | hcm | 8087 | fin | 8088 |
| eam | 8089 | grc | 8091 | pay | 8092 |
| oac | 8093 | scm | 8094 | crm | 8095 |
| pm | 8096 | bi | 8097 | mom | 8098 |
| ai | 8099 | cln | 8104 | edu | 8105 |

### 2.3 业务单元（unit_code）清单

网关权益门禁以"路径前缀 → 单元集合"映射（`fl.gateway.entitlement.routes`），单元来源为套餐 `plan_unit` 与租户 `tenant_unit_subscription`。

| 单元族 | 单元编码（取自网关配置） |
| --- | --- |
| 费用 | `P0-1` |
| 人力 | `P0-2`、`P0-3`、`P1-1`、`P1-2`、`P2-15` |
| 薪酬 | `P0-7` |
| 财务 | `P0-4`、`P1-3`、`P1-4`、`P1-5`、`P1-6`、`P2-06`、`P2-07`、`P2-08` |
| 资产 | `P0-5`、`P2-16` |
| 合同/法务 | `P0-6`、`P2-09`、`P2-10` |
| 协同 | `P0-8`、`P1-21`、`P2-17` |
| 供应链 | `P1-7`、`P1-8`、`P1-9`、`P2-11`、`P2-12`、`SCM-TMS-01`～`SCM-TMS-04` |
| 客户 | `P1-10`～`P1-14`、`P2-13`、`P2-14` |
| 项目 | `P1-15`～`P1-17` |
| 分析 | `P1-18`～`P1-20` |
| 制造 | `P2-01`～`P2-05` |
| 智能 | `P2-18` |
| 行业垂直 | `CLN-V01`、`CLN-V02a`、`CLN-V02b`、`CLN-V03`、`FIN-V01a`、`FIN-V01b`、`EDU-FEE`、`EDU-ADM`、`EDU-STU`、`EDU-ACA` |

### 2.4 行业套件目录（`industry-suites/`）

`construction`（建筑）、`distribution`（流通）、`education`（教育）、`healthcare`（医疗）、`holding-group`（集团）、`logistics`（物流）、`manufacturing`（离散制造）、`process-manufacturing`（流程制造）、`professional-services`（专业服务）、`retail-chain`（连锁零售）、`_candidates`（候选池，**未纳入交付目录**）。

---

## 3. 交付文档索引

| 编号 | 文件 | 内容 | 主要读者 |
| --- | --- | --- | --- |
| 00 | `00-README.md` | 产品概述、单元与模块清单、文档索引、版本与基线 | 全体 |
| 01 | [`01-需求规格说明书.md`](01-需求规格说明书.md) | 干系人、功能/非功能需求、用例、约束与验收标准 | 产品、架构、测试 |
| 02 | [`02-功能与工作流设计.md`](02-功能与工作流设计.md) | 12 类核心流程、状态机、异常与补偿 | 研发、测试、运维 |
| 03 | [`03-数据库设计.md`](03-数据库设计.md) | 表清单、关键字段、索引、RLS、迁移号 | 研发、DBA |
| 04 | [`04-接口文档.md`](04-接口文档.md) | 按模块的方法/路径/权限码/请求响应/错误码，指向 OpenAPI | 前后端、集成方 |
| 05 | [`05-UIUX设计.md`](05-UIUX设计.md) | 管理端 9 个页面 + 工作台 5 个页面结构与交互 | 设计、前端 |
| 06 | [`06-测试用例.md`](06-测试用例.md) | 正常/异常/权限/幂等/并发用例（编号、前置、步骤、预期） | 测试、QA |
| 07 | [`07-性能测试报告.md`](07-性能测试报告.md) | `docs/perf` 实测值、SLO 对照、未达标项与缺陷 | 架构、运维、客户 |
| 08 | [`08-安全评估报告.md`](08-安全评估报告.md) | 等保三级 101 项控制点现状、TLS/KMS/审计/越权测试 | 安全、合规、客户 |
| 09 | [`09-部署运维手册.md`](09-部署运维手册.md) | 端口、依赖、启动、健康检查、扩缩容、故障处理 | 运维 |
| 10 | [`10-用户操作手册.md`](10-用户操作手册.md) | 租户管理员、平台管理员操作路径 | 客户管理员 |
| 11 | [`11-系统管理员手册.md`](11-系统管理员手册.md) | 运维与治理：三员分工、密钥、审计、容量、变更 | 平台运维/安全/审计 |
| 12 | [`12-交付与验收清单.md`](12-交付与验收清单.md) | 交付物清单、验收项、已知缺口与签收 | 项目经理、客户 |

---

## 4. 版本与基线

| 项 | 值 |
| --- | --- |
| 仓库 | `fenglin-cloud-tech`（团队登记 id `registrationb8a1684561ff08a6567346c91fc34103cdd285c1`） |
| 分支 / 提交 | `main` / `3bc3683`（提交说明：`fix(qa): 闭环回归缺口（教育/物流/挂号/权限/令牌）`） |
| 提交时间 | 2026-12-22（仓库工作副本时间戳） |
| 平台版本号（套件兼容基线） | `fl.suite.platform-version` 默认 `5.0.0` |
| 契约版本 | OpenAPI `info.version` 0.1.0（P0 基线，见 `ecosystem/contracts/README.md`） |
| 事件信封 | `event-envelope.v1`（`ecosystem/contracts/events/event-envelope.schema.json`） |
| 迁移总量（platform） | 109 个 `.sql`（`db/migration` 92 个 + `db/postgresql` 17 个 PostgreSQL-only RLS/加固脚本） |
| 测试规模（platform） | 82 个测试类、285 个 `@Test` 方法（按基线提交实测统计） |
| 文档基线材料 | `docs/architecture/`、`docs/design/`、`docs/design-any/`、`docs/perf/`、`docs/compliance/` |

> 说明：`docs/compliance/01-等保三级差距评估报告.md` 记录其评估基线为 `p4-compliance-final` / `5612695`，`docs/perf/*` 记录其压测基线更早。本交付文档集统一以 `main` `3bc3683` 为代码基线，引用这些材料时保留其原始口径并标注差异。

---

## 5. 文档编写口径与能力标注规则

本交付集遵循"**只写真实存在的能力**"原则，所有结论均可回溯到代码、迁移脚本、契约或实测报告。文中使用以下标注：

| 标注 | 含义 | 判定依据 |
| --- | --- | --- |
| 【已实现】 | 代码/迁移/配置存在且默认生效，有测试或可执行入口 | 能定位到类、接口、迁移号 |
| 【部分实现】 | 有实现但默认关闭、覆盖不全、或缺管理界面/流程 | 能定位实现，并说明缺口 |
| 【留桩】 | 接口与表结构就绪，核心逻辑按占位处理（如按 0 计价） | 代码注释与实现双重确认 |
| 【未实现】 | 仓库内无实现，仅设计描述 | 全仓检索无落点 |
| 【依赖客户侧】 | 责任在云商/客户机房，平台只提供责任共担说明 | 见合规评估报告 |

已知的重要"留桩/占位"（详见各文档对应章节）：

1. **用量计费按 0 计价**：`backend/platform/billing/.../service/UsageService.java`（"API/存储/事件计量本期只采集与展示，按 0 计价（留桩）"）、`BillService.java`（"用量计费本期留桩：写入 0 金额行并标注 `usageIncomplete`"）。
2. **支付渠道对账文件解析**：`backend/platform/billing/.../service/payment/HttpChannelStatementProvider.java`（"生产对账适配留桩"）。
3. **OpenSearch 检索后端**：`backend/platform/search/.../OpenSearchBackend.java`（"OpenSearch 2.x 适配器占位"），默认后端为 `PostgresSearchBackend`。
4. **拼音检索**：`backend/platform/search/.../SearchText.java`（"拼音字段占位：内置后端只保留标题中的编码/英文"）。

---

## 6. 事实来源清单

| 类别 | 路径 | 用途 |
| --- | --- | --- |
| 代码 | `platform/{gateway,iam,tenant,billing,authz,audit,eventbus,rls,search,suite,integration,common}/src/main/java` | 类名、接口、状态机、错误码 |
| 迁移 | 各模块 `src/main/resources/db/migration`、`db/postgresql` | 表、索引、RLS、迁移号 |
| 配置 | 各模块 `application.yml`、`config/env/.env.example` | 端口、开关、默认阈值 |
| 契约 | `ecosystem/contracts/openapi/*.yaml`、`ecosystem/contracts/events/*.schema.json`、`ecosystem/contracts/adr/*.md` | 接口与事件规范 |
| 架构 | `docs/architecture/01`～`07` | 三层架构、多租户、等保、SLO、路线图、迁移规范 |
| 设计 | `docs/design/01`～`05`、`docs/design-any/contracts/*.yaml` | 套件、计费、事件契约、错误码、待办消息契约 |
| 性能 | `docs/perf/03`、`09`、`10`、`11`、`docs/perf/results/*` | 实测 P95/吞吐/缺陷 |
| 合规 | `docs/compliance/01`、`02`、`09`、`13`、`15` | 等保控制项状态与证据 |
| 前端 | `frontend/admin/src/views/*`、`frontend/workbench/src/views/*` | 页面清单与交互 |
| ADR | `ADR-P1-001`～`ADR-P1-005`、`ADR-P5-001` | Flyway/PostgreSQL profile、RLS、事务性 Outbox、管理端 MFA、网关租户限流 |

---

## 7. 阅读建议

- **产品/客户**：00 → 01 → 05 → 10 → 12。
- **研发**：00 → 02 → 03 → 04 → 06。
- **测试/QA**：01 → 02 → 06 → 07。
- **运维/安全**：00 → 08 → 09 → 11 → 12。
- **架构评审**：00 → 01（非功能）→ 02（状态机与补偿）→ 07 → 08。

---

## 8. 文档关系图

```mermaid
flowchart TB
  R[00 产品概述与索引] --> A[01 需求规格]
  A --> B[02 功能与工作流]
  A --> C[03 数据库设计]
  A --> D[04 接口文档]
  B --> C
  B --> D
  A --> E[05 UIUX 设计]
  D --> E
  B --> F[06 测试用例]
  D --> F
  F --> G[07 性能测试报告]
  C --> H[08 安全评估报告]
  G --> H
  H --> I[09 部署运维手册]
  E --> J[10 用户操作手册]
  I --> K[11 系统管理员手册]
  G --> L[12 交付与验收清单]
  H --> L
  K --> L
```

---

## 变更记录

| 版本 | 日期 | 编制 | 变更内容 |
| --- | --- | --- | --- |
| V1.0.0 | 2026-12-22 | 平台架构组 | 首版：基于 `3bc3683` 建立 13 份交付文档与统一编写口径 |
