# 丰麟云医疗（门诊诊疗 MVP）· 交付文档集总览

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-CLN-DOC-00 |
| 文档名称 | 丰麟云医疗（门诊诊疗 MVP）交付文档集总览 |
| 产品名称 | 丰麟云医疗 · 门诊诊疗 MVP（垂直产品，套件 `healthcare` 2.0.0） |
| 产品单元 | CLN-V01 患者主索引、CLN-V02a 号源与挂号、CLN-V02b 签到分诊接诊、CLN-V03 医嘱与门诊 EMR、FIN-V01a 医疗收费、FIN-V01b 医保结算、CON 临床连接器 |
| 所属平台 | 丰麟云枢（Fenglin Cloud Hub）企业综合管理操作系统 |
| 基线仓库 | `github.com/fenglin-cloud-tech/fenglin-cloud-tech`，main `3bc3683`（`fix(qa): 闭环回归缺口（教育/物流/挂号/权限/令牌）`） |
| 事实来源 | `backend/domains/cln`（53 文件）、迁移 V1–V10 + `db/postgresql/V100`、`frontend/apps/cln`（31 文件）、`docs/vertical-prd/01-healthcare`、`docs/vertical-prd/contracts/healthcare.openapi.yaml`、`docs/industry-matrix`、`industry-suites/healthcare`、`deploy/`、`docs/architecture`、`docs/perf` |
| 版本 | v1.0.0 |
| 状态 | 已评审（交付冻结） |
| 密级 | 内部 · 含患者隐私设计说明，对外发放需脱敏 |
| 编写 | 业务域产品经理（团队 Agent） |
| 评审 | 产品规划师（矩阵口径）、平台架构师（底座能力）、财务领域专家（收费与医保） |
| 编制日期 | 2026-12-22 |

## 目录

- [1. 交付概览](#1-交付概览)
- [2. 文档清单与阅读路径](#2-文档清单与阅读路径)
- [3. 事实基线（可复核）](#3-事实基线可复核)
- [4. 能力地图：已实现 / 部分实现 / 未实现](#4-能力地图已实现--部分实现--未实现)
- [5. 全局口径约定](#5-全局口径约定)
- [6. 交付物与代码的对应关系](#6-交付物与代码的对应关系)
- [7. 已知遗留项与风险提示](#7-已知遗留项与风险提示)
- [8. 变更记录](#8-变更记录)

---

## 1. 交付概览

### 1.1 产品定位

丰麟云医疗是丰麟云枢在**医疗健康行业**的垂直产品，本期交付形态为**门诊诊疗闭环 MVP**：在一个微应用内完成「建档 → 挂号 → 签到 → 接诊 → 医嘱 → 收费 → 医保结算 → 回款对账」的门诊全链，并通过临床连接器与客户既有 HIS/LIS/PACS/医保平台对接。

它**不是**全院 HIS，也**不替代**住院、手术、护理、病案、院感、体检系统。这一定位在 [01-需求规格说明书](01-需求规格说明书.md) §1.2 与 [12-交付与验收清单](12-交付与验收清单.md) §2 中以书面边界形式固化，售前必须同步声明。

### 1.2 交付技术形态

| 层 | 交付物 | 物理位置 | 说明 |
| --- | --- | --- | --- |
| 业务服务 | `fl-biz-cln`（Spring Boot 3 / Java 21） | `backend/domains/cln` | 端口 **8104**，单进程同时承载临床域（`/api/cln/**`）与医疗财务扩展（`/api/fin/medical/**`） |
| 数据层 | PostgreSQL 16（生产）/ H2 `MODE=PostgreSQL`（开发与测试） | `backend/domains/cln/src/main/resources/db` | Flyway：`migration/V1–V10` + `postgresql/V100`（RLS，仅 postgres profile 生效） |
| 用户端 | Vue 3 单页微应用，8 个页签 | `frontend/apps/cln` | 构建产物由 `fl-web` 单镜像托管，用户端 5173 |
| 网关 | `fl-gateway` 路由 `FL_CLN_URI=http://fl-biz-cln:8104` | `deploy/docker-compose.yml` | 统一鉴权、租户与权限位透传、限流 |
| 事件 | 事务性 Outbox → `fl-eventbus`（logging/HTTP/Kafka 三种传输） | `outbox_event`、`consumed_event` | 33 个领域事件 topic + 搜索索引投影 |
| 部署 | Docker Compose / K8s（`infra/manifests/k8s`）/ Helm（`infra/manifests/helm/fenglin-cloud-hub`） | `deploy` | 公有云 SaaS 与私有化同构 |

### 1.3 交付规模

| 维度 | 数量 | 复核方式 |
| --- | --- | --- |
| 后端 Java 源文件 | **28 个主代码文件 + 12 个测试文件** | `find backend/domains/cln -name '*.java'` |
| 后端主代码行数 | **8,825 行**（8 个 Controller + 9 个 Service + 11 个支撑/DTO/启动类） | `wc -l backend/domains/cln/src/main/java/...` |
| 数据库表 | **43 张**（37 张启用 RLS + 4 张平台表 + 2 张组织字典） | `V1`–`V10`、`V100` |
| HTTP 接口 | **93 个接口方法**（95 条 URI，含 2 条别名路径） | 8 个 Controller 的映射注解 |
| 领域事件 | 33 个业务 topic + 1 个搜索索引 topic | `ClnTopics.java`、`SearchIndexEvents` |
| 错误码 | **81 个**（`FL21xxxx` 55 个 + `FL24xxxx` 26 个） | `ClnErrors.java` |
| 后端自动化测试 | **39 个用例 / 11 个测试类，全部通过** | 本次实测：`Tests run: 39, Failures: 0, Errors: 0`，`Total time: 15.9 s` |
| 前端自动化测试 | 49 个用例 / 6 个 spec 文件（静态盘点，本环境未安装 `node_modules` 未执行） | `frontend/apps/cln/src/**/__tests__` |
| 前端页面 | 8 个页签 / 5 个导航组 | `frontend/apps/cln/src/App.vue`、`constants.js` |

> 复核说明：后端测试由本次交付在 `backend/domains/cln` 目录以 `mvn -o -pl backend/domains/cln test` 实测执行，H2 内存库 + Flyway 全量迁移，结果见 [07-性能测试报告](07-性能测试报告.md) §3 与 [06-测试用例](06-测试用例.md) §2。文档中所有「已实现」结论均可由源码/迁移/Surefire 报告直接复核。

---

## 2. 文档清单与阅读路径

### 2.1 文档清单

| 编号 | 文件 | 主要读者 | 核心内容 | 建议篇幅权重 |
| --- | --- | --- | --- | --- |
| 00 | [00-README.md](00-README.md) | 全员 | 总览、事实基线、能力地图、口径约定 | 索引 |
| 01 | [01-需求规格说明书.md](01-需求规格说明书.md) | 产品、售前、客户信息科 | 范围与边界、角色权限、FR 需求条目、非功能、验收标准、追踪矩阵 | 高 |
| 02 | [02-功能与工作流设计.md](02-功能与工作流设计.md) | 研发、测试、实施 | 端到端流程、10 组状态机、Saga 与补偿、事件表、并发与幂等 | 高 |
| 03 | [03-数据库设计.md](03-数据库设计.md) | 研发、DBA | 43 张表结构、ER 图、索引与唯一约束语义、RLS、加密字段、迁移管理 | 高 |
| 04 | [04-接口文档.md](04-接口文档.md) | 研发、集成方 | 93 个接口、统一约定、81 个错误码、请求响应示例、幂等与权限 | 高 |
| 05 | [05-UIUX设计.md](05-UIUX设计.md) | 设计、前端、实施 | 8 个页签的信息架构、交互与状态设计、权限态、视觉规范、可访问性 | 中 |
| 06 | [06-测试用例.md](06-测试用例.md) | 测试、QA、客户验收 | 测试策略、39 个自动化用例映射、手工用例集、回归矩阵、缺陷清单 | 高 |
| 07 | [07-性能测试报告.md](07-性能测试报告.md) | 架构、运维、客户技术 | 口径与环境、实测证据、SLO 对照、容量模型、瓶颈与优化建议 | 中 |
| 08 | [08-安全评估报告.md](08-安全评估报告.md) | 安全、合规、客户信息科 | 威胁建模、隐私与加密、越权与院区隔离、审计、等保三级对照、整改建议 | 高 |
| 09 | [09-部署运维手册.md](09-部署运维手册.md) | 实施、运维 | 拓扑、依赖、环境变量、迁移、启停、监控、备份恢复、故障处置 | 中 |
| 10 | [10-用户操作手册.md](10-用户操作手册.md) | 挂号员、医生、收费员、医保办 | 四角色分步操作、界面路径、异常提示与处理 | 中 |
| 11 | [11-系统管理员手册.md](11-系统管理员手册.md) | 客户信息科、实施 | 院区、科室、价表、号源、权限、参数、日结与初始化 | 中 |
| 12 | [12-交付与验收清单.md](12-交付与验收清单.md) | 项目经理、客户 | 交付物清单、环境清单、验收项与判定、签署表、遗留项 | 中 |

### 2.2 阅读路径

```mermaid
flowchart LR
    A[售前/客户] --> B[00 总览]
    B --> C[01 需求规格]
    C --> D[12 交付与验收清单]
    E[产品/研发] --> B
    B --> F[02 功能与工作流]
    F --> G[03 数据库设计]
    G --> H[04 接口文档]
    H --> I[06 测试用例]
    J[实施/运维] --> B
    B --> K[09 部署运维]
    K --> L[11 系统管理员]
    L --> M[10 用户操作手册]
    N[安全/合规] --> B
    B --> O[08 安全评估]
    P[架构/性能] --> B
    B --> Q[07 性能测试报告]
```

---

## 3. 事实基线（可复核）

### 3.1 后端代码结构

| 类别 | 文件 | 职责 |
| --- | --- | --- |
| 控制器 | `ClnPatientController` | 患者主索引：建档、匹配、合并、拆分、标识、时间线 |
| 控制器 | `ClnRegistrationController` | 号源查询/创建/发布/停诊、挂号、退号、改约 |
| 控制器 | `ClnVisitController` | 签到、队列、叫号/过号/完成、接诊、分诊、结束、转诊 |
| 控制器 | `ClnOrderController` | 医嘱批量开立、提交、执行、停嘱、作废、处方审核/发药、LIS/PACS 读取 |
| 控制器 | `ClnEmrController` | 门诊病历创建、保存、签名、修订、模板 |
| 控制器 | `ClnConnectorController` | LIS 结果/标本、PACS 检查/报告、HIS 患者回写回调 |
| 控制器 | `ClnOrgController` | 院区/科室/医生下拉字典 |
| 控制器 | `FinMedicalController` | 收费项目与价表、收费单、支付、退费、票据、日结、医保结算/申报/对账/DRG |
| 服务 | `PatientService`、`ScheduleService`、`RegistrationService`、`VisitService`、`OrderService`、`EmrService`、`ChargeService`、`InsuranceService`、`ClnOrgService` | 领域逻辑（JdbcTemplate 直写 SQL，无 ORM） |
| 支撑 | `ClnSupport`（枚举/校验/院区范围/脱敏）、`ClnCrypto`（AES-GCM + HMAC）、`ClnIdempotency`（写接口幂等）、`ClnSequence`（单号序列）、`ClnRows`（行映射）、`ClnErrors`（错误码）、`ClnTopics`（事件） | 横切能力 |
| 启动任务 | `ClnSearchBackfillRunner` | 启动时回填患者搜索索引（`fl.search.backfill.enabled`，默认开） |

### 3.2 数据库迁移

| 版本 | 文件 | 内容 |
| --- | --- | --- |
| V1 | `V1__cln_patient.sql` | `cln_patient`、`cln_patient_identifier`、`cln_patient_merge_log`、`cln_patient_split_log` |
| V2 | `V2__cln_outbox.sql` | `outbox_event`、`consumed_event`、`cln_sequence`、`cln_idempotency` |
| V3 | `V3__cln_registration.sql` | `cln_schedule_slot`、`cln_registration`、`cln_registration_log` |
| V4 | `V4__cln_visit.sql` | `cln_visit`、`cln_queue_ticket`、`cln_triage_record`、`cln_visit_transfer` |
| V5 | `V5__cln_order_emr.sql` | `cln_order`、`cln_order_execution`、`cln_emr_document`、`cln_emr_document_version`、`cln_emr_template`、`cln_prescription`、`cln_prescription_item`、`cln_lis_request`、`cln_lis_result`、`cln_pacs_study`、`cln_pacs_report` |
| V6 | `V6__fin_medical_charge.sql` | `fin_med_item`、`fin_med_item_price`、`fin_med_charge`、`fin_med_charge_line`、`fin_med_payment`、`fin_med_refund`、`fin_med_day_close` |
| V7 | `V7__fin_medical_insurance.sql` | `fin_med_insurance_catalog`、`fin_med_settlement`、`fin_med_settlement_line`、`fin_med_claim`、`fin_med_claim_line`、`fin_med_receipt`、`fin_med_recon_diff`、`fin_med_drg_group` |
| V8 | `V8__cln_seed.sql` | 演示租户 `tnt_demo`：5 个收费项目 + 5 条价表 + 5 条医保目录 + 1 个病历模板 + 1 个 DRG 组 |
| V9 | `V9__cln_read_indexes.sql` | `cln_lis_result.abnormal_count` 列与读路径索引补强 |
| V10 | `V10__cln_org_dictionary.sql` | `cln_campus`、`cln_department` + 演示院区/科室种子 |
| V100 | `postgresql/V100__cln_rls.sql` | 37 张业务表 `ENABLE/FORCE ROW LEVEL SECURITY` 与租户策略 |

### 3.3 契约与套件

| 来源 | 用途 | 与代码的关系 |
| --- | --- | --- |
| `docs/vertical-prd/contracts/healthcare.openapi.yaml`（3,051 行） | 门诊闭环 API 契约 | 85 个 path 条目；代码中 93 个接口方法为主要实现超集（见 04 §1.3 差异说明） |
| `docs/vertical-prd/01-healthcare/`（7 份 PRD + README） | 单元级 PRD | 错误码、事件名、表名与代码一一对应 |
| `industry-suites/healthcare/`（9 份） | 行业套件：菜单、角色、KPI、差异、缺口、演示流 | 角色码与权限点与 01 §4 一致；缺口清单与本文件 §4 一致 |
| `docs/industry-matrix/`（6 份） | 单元×行业矩阵、缺口目录、扩展架构、路线图 | 用于确定「单元—行业」归属与扩展边界 |

### 3.4 本次实测证据

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 编译 | `mvn -o -q -pl backend/domains/cln -am -DskipTests install` | BUILD SUCCESS（离线依赖） |
| 单元/集成测试 | `mvn -o -pl backend/domains/cln test` | `Tests run: 39, Failures: 0, Errors: 0, Skipped: 0`，`Total time: 15.907 s` |
| 运行环境 | Java 21.0.13 / Maven 3.9.9 / H2 `MODE=PostgreSQL` + Flyway V1–V10 | 每个测试类启动独立 Spring 上下文，`@Sql` 前置清理 |

> 未在本环境执行的部分：PostgreSQL 真实库压测、前端 Vitest（缺 `node_modules`）、连接器联调（无第三方 LIS/PACS/医保平台）。相关结论在 06/07 中一律标注「未实测」，不作通过性声明。

---

## 4. 能力地图：已实现 / 部分实现 / 未实现

### 4.1 已实现（可由代码与接口直接验证）

| 单元 | 已实现能力 | 主要接口 |
| --- | --- | --- |
| CLN-V01 EMPI | 建档（隐私授权强制、未成年监护人强制、身份证校验位校验）、证件/手机号 AES-256-GCM 加密 + HMAC 盲索引、一证一人唯一索引、精确/候选匹配（姓名+生日+手机加权评分）、合并（含进行中就诊拦截）、30 天内拆分回滚、多标识与主标识唯一、就诊时间线、搜索索引投影与启动回填 | `/api/cln/patients*` |
| CLN-V02a 号源与挂号 | 号源创建（院区/科室按字典归一化）、批量发布、停诊、余量=capacity−booked−held、带条件原子 UPDATE 防超卖、重复挂号返回原单、渠道（窗口/自助/线上/电话/HIS）、线上待支付占号、退号（截止时间校验 + 退费 + 释放号源）、改约、挂号日志 | `/api/cln/schedule-slots*`、`/api/cln/registrations*` |
| CLN-V02b 就诊 | 签到幂等（同挂号单返回同 visitId）、队列票与叫号/过号/完成、3 次过号自动 `NO_SHOW`、分诊（生命体征范围校验、降级须填理由、按级别调整优先级）、接诊（医生归属校验）、结束就诊（病历已签名 + 无草稿医嘱强校验 + 费用汇总）、转诊（生成新就诊并作废原队列票） | `/api/cln/registrations/{id}/check-in`、`/api/cln/queues`、`/api/cln/queue-tickets/*`、`/api/cln/visits*` |
| CLN-V03 医嘱与 EMR | 批量开医嘱（≤50 行/次，行级失败不整体回滚）、金额取价表快照、提交生成待收费明细（一条医嘱只计费一次）、执行记录、停嘱、作废、处方（PENDING_SIGN→ISSUED→VERIFIED→DISPENSED/REJECTED）、发药库存校验、病历草稿版本快照、签名（主诉+诊断必填、非接诊医生拒绝、SHA-256 内容摘要）、修订生成新版本、LIS 结果索引（异常计数、危急值事件）、PACS 检查与报告索引 | `/api/cln/orders*`、`/api/cln/prescriptions/*`、`/api/cln/emr/*`、`/api/cln/lis/results`、`/api/cln/pacs/reports` |
| FIN-V01a 医疗收费 | 收费项目与多版本价表（调价自动失效旧价）、挂号费即时收款、待收费明细汇总、混合支付（金额必须等于应收）、支付流水唯一、退费（可退余额校验、500 元阈值自动/人工审批、已日结禁止退费）、票据号生成、日结（现金/电子/退费/长短款登记） | `/api/fin/medical/items*`、`/api/fin/medical/charges*`、`/api/fin/medical/refunds*`、`/api/fin/medical/day-closes*` |
| FIN-V01b 医保结算 | 医保目录（参保地 + 政策版本 + 目录类型 + 医保编码唯一）、项目映射、收费单预试算、结算测算（按甲/乙/丙/自费分段）、结算单（收费单唯一）、确认（回写收费单医保/自费金额）、撤销冲正（已申报禁止）、申报批次、回款登记（足额自动对账，少付生成差异单）、差异处理、DRG 模拟 | `/api/fin/medical/insurance/*`、`/api/fin/medical/settlements*`、`/api/fin/medical/claims*`、`/api/fin/medical/recon/*`、`/api/fin/medical/drg/simulate` |
| 连接器 | LIS 结果/标本、PACS 检查/报告、HIS 患者回调，均幂等（重复推送 `duplicated=true`），权限点 `cln:connector:write` | `/api/cln/lis/*`、`/api/cln/pacs/*`、`/api/cln/his/patients` |
| 平台能力 | 多租户 `tenant_id` 全表落库 + RLS 双保险、院区数据范围（`X-FL-Campus/X-FL-Campuses` + 7 个全院区角色）、科室范围头 `X-FL-Department`、写接口 `Idempotency-Key` 回放、版本号乐观锁、审计（患者建档/合并/拆分）、搜索索引、Outbox 事件 | 见 02、08 |

### 4.2 部分实现（主链可用、深度不足）

| 能力 | 已做 | 未做（必须在售前声明） |
| --- | --- | --- |
| 检验（LIS） | 结果索引表、异常值统计与「仅看异常」、危急值事件、标本状态回调、结果读取接口 | **无检验申请单落库**（`cln_lis_request` 只有 UPDATE，没有 INSERT 路径）；无标本条码/流转、无仪器双向接口、无报告编辑与审核 |
| 影像（PACS） | 检查索引（StudyInstanceUID）、报告多版本索引、报告 URL 外链、读接口 | 不存影像文件、无 DICOM 网关/阅片器、无报告结构化模板 |
| 医保 | 本地规则试算（`source=LOCAL_RULE`）、目录版本、结算/申报/回款/差异全链落库 | **未直连医保平台**：`platform_serial` 为 `SIM+结算号` 本地生成；申报无真实报文与平台回调驱动（`ACCEPTED/REJECTED` 无写入路径）；起付线 `deductible_amount` 恒 0；`account_amount`（个人账户）恒 0 |
| DRG | `fin_med_drg_group` 组表、`drgSimulate` 按权重×费率测算 | **无入组器**：不读诊断/手术、不做 CC/MCC 判定、不支持 DIP 病种分值 |
| 电子签名 | 签名时生成 `signature_hash`（主诉+现病史+诊断+医生+时间 的 SHA-256）、`signed_by/signed_at` 留痕 | **无 CA 电子签章**；请求字段 `confirm/signatureMethod` 接收但不校验 |
| 处方 | 处方与明细、审核、驳回、发药状态 | 无审方规则/合理用药；`RETURNED`（退药）状态仅枚举，无接口 |
| 排班 | 号源单条/批量创建、发布、停诊 | 无排班模板、周期排班、加号审批、停诊批量退号通知 |
| 发票 | 收费单票据状态与票号 | 无税控/电子发票对接，票号为 `INV+收费单号` 本地生成 |
| 支付 | 记录支付方式与流水号，混合支付校验 | 无微信/支付宝/银行下单与异步回调，流水号由前端或收费员提供 |

### 4.3 明确未实现（不承诺、不报价、不验收）

| 项 | 说明 | 依据 |
| --- | --- | --- |
| **HIS/EMR 完整能力** | 仅门诊病历文书（主诉、现病史、既往史、体格检查、诊断列表、治疗计划）；无病程记录、会诊、知情同意、临床路径、CDR、结构化医学术语、ICD 字典表（诊断仅存 `icdCode/icdName` 字符串） | 无对应表与接口；`cln_emr_document` 字段即全部文书范围 |
| **住院** | 无床位、住院医嘱、住院费用、出院小结 | `gaps.md` G-01 |
| **手术麻醉 / 护理记录** | 无手术排程、麻醉记录、护理评估 | G-01 |
| **病案与 ICD 质控** | 无病案首页、编码、质控、上报 | G-05 |
| **院感** | 无感染监测与上报 | G-06 |
| **体检** | 无套餐、总检、体检报告、随访 | G-07 |
| **LIS/PACS 自建** | 只做申请与结果索引，第三方系统为 SoR | G-02；`V5` 注释「红线：不建检查检验主数据与影像存储」 |
| **DRG/DIP 入组器** | 仅模拟测算 | G-03 |
| 药事管理（审方/合理用药/抗菌药物/近效期） | 无 | G-04 |
| 耗材 SPD / UDI 追溯 | 无 | G-09 |
| 患者随访与满意度 | 无 | G-10 |
| 科研项目与经费 | 无 | G-11 |
| 跨机构 MPI | 仅租户内 EMPI，无区域主索引 | `cln_patient` 唯一索引以 `tenant_id` 为前缀 |
| 发药库存扣减 | 只返回 `stockMovementId` 字符串（`stm_` + 处方号尾 12 位），未调用 SCM | `OrderService#dispense` |
| 打印（挂号条/发票/病历） | 无打印模板与指令 | 前端无打印组件 |
| 待支付超时自动取消 | `RegistrationService#expirePending()` 已实现，但**无调度器调用**（服务未启用 `@Scheduling`） | 全仓 `grep expirePending` 仅定义处命中 |
| 日结反结账 | 退费报错提示「需先反结账」，但无反结账接口 | `ClnErrors.dayClosed()` |
| 病历归档 `ARCHIVED` | 状态枚举存在，无归档流程 | `ClnSupport.EMR_STATUSES` |
| 患者照片 | `cln_patient.photo_file_id` 字段存在，恒为 NULL，无上传接口 | `PatientService#create` 写入 NULL |

---

## 5. 全局口径约定

| 口径 | 约定 | 落地位置 |
| --- | --- | --- |
| 租户 | 所有业务表首列 `tenant_id`；业务层 `WHERE tenant_id = ?` + PostgreSQL RLS 双保险 | 03 §6、08 §6 |
| 院区 | 7 个角色（`TENANT_ADMIN`、`PLATFORM_ADMIN`、`CLN_DATA_STEWARD`、`FINANCE_MANAGER`、`FINANCE_AUDITOR`、`CLN_INSURANCE_OFFICER`、`CLN_MEDICAL_DIRECTOR`）全院区；其余角色按 `X-FL-Campus`/`X-FL-Campuses` 收敛。**读路径口径不一致**：就诊/医嘱/结果缺头返回 403，患者与挂号列表缺头返回 `AND 1 = 0` 空页；**写路径**按资源院区校验，资源院区为空时放行（fail-open） | `ClnSupport.ALL_CAMPUS_ROLES/assertCampus/campusScope`、`PatientService/RegistrationService#appendCampusScope`，风险见 08 的 R-06、R-13 |
| 科室 | `X-FL-Department` 有值时仅允许本科室接诊 | `VisitService#start` |
| 金额 | `DECIMAL(20,4)`，全链路 `BigDecimal`，`HALF_UP` 保留 4 位 | 03 §5.1 |
| 时间 | 存储 `TIMESTAMP`（UTC 瞬时），业务日按 `Asia/Shanghai` 切分；接口返回 ISO-8601 | `ClnSupport.ZONE/toUtc` |
| 单号 | `{前缀}{yyyyMMdd}{6 位}`，租户 + 类型级原子自增（`cln_sequence`） | `ClnSequence` |
| 主键 | `{前缀}_{16 位 UUID 去横线}`，如 `pat_`、`reg_`、`vis_`、`ord_`、`chg_`、`stl_` | `ClnSupport.id()` |
| 幂等 | 写接口必带 `Idempotency-Key`（≤80 字符）；同键同请求回放首次响应，同键异请求 409 `FL100409` | `ClnIdempotency` |
| 并发 | 关键表带 `version` 乐观锁；号源扣减用条件 UPDATE | 02 §7 |
| 分页 | `page` 缺省 1；`size` 缺省 20、取值 1–100（越界返回 400，不做截断） | `ClnSupport.page/size` |
| 错误码 | `FL21xxxx`（临床）/`FL24xxxx`（医疗财务）；类别位 1 参数、2 状态、3 并发、4 权限、5 不存在、6 前置、7 依赖 | `ClnErrors`，04 §2 |
| 状态机 | 挂号 7 态、就诊 5 态、队列 7 态、医嘱 6 态、处方 7 态、病历 4 态、收费 7 态、退费 3 态、结算 6 态、申报 6 态 | 02 §4 |

---

## 6. 交付物与代码的对应关系

| 文档章节 | 事实来源（路径） |
| --- | --- |
| 01 §4 功能需求 | `docs/vertical-prd/01-healthcare/*.md`、`industry-suites/healthcare/suite.yaml`、`roles.yaml`、`menus.yaml` |
| 02 状态机与事件 | `RegistrationService`、`VisitService`、`OrderService`、`EmrService`、`ChargeService`、`InsuranceService`、`ClnTopics` |
| 03 表结构 | `db/migration/V1–V10`、`db/postgresql/V100__cln_rls.sql` |
| 04 接口 | 8 个 Controller + `ClnDtos`/`FinDtos` + `healthcare.openapi.yaml` + `ClnErrors` |
| 05 界面 | `frontend/apps/cln/src/App.vue`、`constants.js`、`permissions.js`、`components/*.vue`、`styles.css` |
| 06 测试 | `backend/domains/cln/src/test/java/**`（39 用例）+ `frontend/apps/cln/src/**/__tests__`（49 用例）+ 本次实测输出 |
| 07 性能 | `docs/perf/03-结果与SLO对照.md`（平台基线）、`docs/architecture/04-性能指标与SLO.md`、`V9` 索引、`ChargeService`/`RegistrationService` SQL |
| 08 安全 | `ClnCrypto`、`ClnSupport`（脱敏/院区）、`ClnIdempotency`、`V100` RLS、`docs/architecture/03-等保三级安全体系.md` |
| 09 部署 | `deploy/docker-compose.yml`（`fl-biz-cln` 段）、`infra/manifests/k8s/*`、`infra/manifests/helm/fenglin-cloud-hub`、`scripts/dev/start-local.sh` |
| 10/11 操作 | `frontend/apps/cln` 页面动作、`ClnErrors` 提示文案、`ClnOrgService`、`ScheduleService`、`ChargeService` |
| 12 验收 | `01-healthcare/README.md` §6（H-1…H-10）、`industry-suites/healthcare/kpis.yaml`、`demo-flows.md` |

---

## 7. 已知遗留项与风险提示

| 编号 | 遗留项 | 影响 | 建议 | 归属 |
| --- | --- | --- | --- | --- |
| D-01 | `expirePending()` 无调度入口，线上待支付占号不会自动释放 | 线上号源可能被占满直至人工退号 | 挂 `@Scheduled`（建议 60s）或由集成平台定时任务调用 | 研发 |
| D-02 | `fl.cln.registration.hold-minutes`、`cancel-before-minutes` 配置项存在但代码硬编码 600s / 30min | 参数改了不生效 | 改为注入配置 | 研发 |
| D-03 | `cln_lis_request` 无创建路径 | 检验申请无法在平台内追踪 | 提交 LAB 医嘱时落申请单 | 研发 |
| D-04 | 医保平台未直连，`platform_serial` 为模拟值 | 不能作为真实医保结算凭证 | 交付时明确「本地规则试算 + 平台对接另立项」 | 产品/售前 |
| D-05 | 无 CA 电子签章 | 病历法律效力需合同约定 | 复用平台签章能力或按「二次确认 + 留痕」降级并书面确认 | 产品/法务 |
| D-06 | `deductible_amount`、`account_amount` 恒 0 | 起付线与个人账户分段缺失 | 医保规则库版本化（G-03） | 产品 |
| D-07 | 部分错误码复用（如 `FL240204` 同时表示「项目停用」与「编码重复」；`FL240205` 同时表示「状态不允许」与「当日已日结」） | 前端提示可能不精确 | 后续拆分专用码，保持向后兼容 | 研发 |
| D-08 | 前端 49 个用例未在本环境执行 | 无法声明前端回归通过 | 交付环境执行 `npm test` 并归档报告 | 研发 |
| D-09 | 前端权限码与后端权限点不完全一致（例：前端 `cln:visit:triage`/`fin:medical:charge`，后端 `cln:triage:write`/`fin:medical:charge:pay`） | 入口可见但操作 403，或入口被误隐藏 | 交付前统一权限码并同步 IAM 角色；演示环境按后端权限串配置 | 产品/研发 |
| D-10 | `cln_schedule_slot.held_count` 无写入路径 | 预留占位能力未启用 | 保留字段或在使用前补齐 | 研发 |
| D-11 | 备份脚本 `scripts/ops/backup/pg-backup.sh` 的 `DATABASES` 未包含 `fl_cln`，且仓库无 WAL 归档配置 | 现有备份不覆盖医疗库，RPO ≤5 分钟无法达成 | 交付时把 `fl_cln` 加入备份清单并开启归档 | 运维 |
| D-12 | `deploy/docker-compose.yml` 中 `fl-biz-cln` 未定义 healthcheck；`Dockerfile.service` 声明 `EXPOSE 8080` 与实际 8104 不一致 | 编排层无法判断就绪，探针易配错端口 | 增加 healthcheck；探针按 8104 配置，忽略 EXPOSE | 运维/研发 |

---

## 8. 变更记录

| 版本 | 日期 | 变更内容 | 作者 | 评审 |
| --- | --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 首次交付：基于 `3bc3683` 建立 13 份文档基线，完成事实核对与能力地图 | 业务域产品经理 | 产品规划师、平台架构师、财务领域专家 |
