# 丰麟云制造（Fenglin Cloud Manufacturing · MOM）交付文档集 · 总览

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 产品单元名称 | 丰麟云制造（Fenglin Cloud Manufacturing），简称 MOM |
| 产品域编号 | P2 制造域（MOM-01 ~ MOM-05、MOM-V01） |
| 所属产品 | 丰麟云枢（Fenglin Cloud Hub）· 企业综合管理操作系统 |
| 文档集版本 | V1.0 |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线提交 | `main` `3bc3683`（fix(qa): 闭环回归缺口（教育/物流/挂号/权限/令牌）） |
| 后端服务 | `backend/domains/mom`（Spring Boot，服务名 `fl-biz-mom`，端口 8098） |
| 前端应用 | `frontend/apps/mom-app`（Vue 3 + Vite 微应用，产物 `mom-app.js`） |
| 接口契约 | `ecosystem/contracts/openapi/mom.yaml` |
| 事件契约 | `ecosystem/contracts/events/fl.mom.*.v1.schema.json` |
| 交付日期 | 2026-12-22 |
| 文档语言 | 简体中文 |
| 编制依据 | 代码、数据库迁移、OpenAPI 契约、行业矩阵与流程制造套件，不含推测性内容 |

### 版本与责任人

| 角色 | 姓名/岗位 | 职责 |
| --- | --- | --- |
| 编制 | 业务域产品经理（制造域） | 需求边界、功能口径、流程与状态机、验收标准 |
| 会签 | 平台架构师 | 平台底座能力、多租户与 RLS、事件总线口径 |
| 会签 | 研发负责人（MOM） | 实现事实核对、接口与数据库口径 |
| 会签 | 质量与安全负责人 | 测试覆盖、性能与安全结论 |
| 批准 | 产品负责人 | 交付放行 |

## 目录

1. 文档集定位与阅读路径
2. 产品定位与能力边界
3. 事实来源与可追溯性
4. 能力实现状态矩阵
5. 明确未实现能力（不得对外承诺）
6. 单元与页签总览
7. 角色与权限总览
8. 文档清单与维护约定
9. 术语表
10. 变更记录

## 1. 文档集定位与阅读路径

本文件是「丰麟云制造 MOM」的交付文档集入口。文档集面向六类读者，建议按下表路径阅读，避免通读 13 份文档。

| 读者 | 建议阅读顺序 | 目的 |
| --- | --- | --- |
| 产品/售前 | 00 → 01 → 02 → 12 | 明确能卖什么、不能承诺什么、如何验收 |
| 研发（后端） | 02 → 03 → 04 → 08 | 流程状态机、表结构、接口契约、安全约束 |
| 研发（前端） | 02 → 04 → 05 | 状态机驱动的界面、契约字段、页签与枚举映射 |
| 测试 | 01 → 02 → 06 → 07 | 需求可测点、状态迁移、用例与性能基线 |
| 实施/运维 | 09 → 11 → 12 | 部署、参数、主数据准备、验收 |
| 最终用户 | 10 | 按角色操作手册执行日常作业 |

```mermaid
flowchart LR
  R[00 总览] --> S[01 需求规格]
  S --> W[02 工作流与状态机]
  W --> DB[03 数据库]
  W --> API[04 接口]
  API --> UI[05 UIUX]
  S --> T[06 测试用例]
  T --> P[07 性能]
  T --> SEC[08 安全]
  DB --> OPS[09 部署运维]
  API --> OPS
  OPS --> ADM[11 管理员]
  UI --> UM[10 用户手册]
  T --> ACC[12 验收清单]
  UM --> ACC
  ADM --> ACC
```

## 2. 产品定位与能力边界

### 2.1 定位

MOM 是丰麟云枢「业务域产品矩阵」中的制造运营域，承担**从工艺定义到成本结转**的制造执行与核算闭环，作为制造相关数据的系统记录源（SoR）：

- **工艺与 BOM（MOM-05）**：物料制造属性、工厂/车间/工作中心、工作日历、多级 BOM、工艺路线、ECN 设计变更。
- **生产计划与排程（MOM-01）**：MPS 主生产计划、MRP 展开、产能负荷、简化 APS 排程、生产工单。
- **工单与车间执行（MOM-02）**：班组/工位、派工、工序报工、条码、在制 WIP、安灯、生产看板。
- **质量管理（MOM-03）**：IQC/IPQC/OQC 检验、抽样方案、检验项判定、NCR、8D、批次追溯、SPC 数据。
- **设备与 TPM（MOM-04）**：设备台账（对接 EAM 资产）、点检保养、维修工单、备件领用（对接 SCM）、停机与 OEE、IoT 数据接入。
- **制造成本核算（MOM-V01）**：标准成本与卷积、料工费归集、在制与完工结转、差异分析、成本还原、财务凭证衔接（事件）。

### 2.2 与相邻域的边界

| 相邻域 | 权威源（SoR） | MOM 侧行为 |
| --- | --- | --- |
| SCM 供应链 | 物料主数据、库存、采购 | MOM 保存 `scm_material_id` 引用与库存/在途快照；通过 `fl.scm.material.changed.v1` 接收物料变更；领料由 SCM 发起 |
| EAM 资产管理 | 资产卡片、折旧、金额 | MOM 仅维护设备运行属性，通过 `eam_asset_id` 关联，不复制资产金额与折旧 |
| FIN 财务 | 会计科目、凭证、期间 | MOM 只发布成本事件（归集/结算/差异），凭证由 FIN 生成；MOM 不做记账 |
| HCM/PAY 人力薪酬 | 人员、工时、薪资 | MOM 只记录报工工时与操作人标识，人工费率由成本核算侧给定 |
| QMS（含于 MOM-03） | 检验与不良 | MOM 为制造质量 SoR，NCR 事件对外发布 |

> 边界原则：**MOM 不重复维护其他域的权威数据**；跨域数据以 ID 引用 + 事件同步方式落地，避免数据孤岛与主数据双写。

## 3. 事实来源与可追溯性

本交付文档集的每一条能力描述均可回溯到下表所列材料。文档中所有端点、状态、表名、错误码均来自这些材料的原文。

| 编号 | 事实来源 | 路径 | 用于 |
| --- | --- | --- | --- |
| S1 | 接口实现 | `backend/domains/mom/src/main/java/com/fenglin/cloud/mom/MomController.java` | 端点、权限点、117 个接口 |
| S2 | 业务服务 | `backend/domains/mom/src/main/java/com/fenglin/cloud/mom/*.java`（23 个类，含 13 个 `*Service`） | 状态机、业务规则、计算公式 |
| S3 | 建表迁移 | `backend/domains/mom/src/main/resources/db/migration/V1__init.sql`、`V4__execution_quality_equipment.sql`、`V6__mfg_costing.sql` | 表结构、索引 |
| S4 | 行级安全迁移 | `backend/domains/mom/src/main/resources/db/postgresql/V100__mom_rls.sql`、`V101__mom_exec_quality_equipment_rls.sql`、`V104__mom_mrp_run_lock_rls.sql`、`V105__mom_mfg_costing_rls.sql` | 租户隔离 |
| S5 | 并发与种子 | `V103__mom_mrp_run_lock.sql`、`V3__seed.sql`、`V5__seed_execution_quality_equipment.sql`、`V2__outbox.sql` | MRP 串行锁、演示数据、事件投递 |
| S6 | 接口契约 | `ecosystem/contracts/openapi/mom.yaml`（3792 行，70 个 path / 104 个 operation） | 请求响应结构、错误响应 |
| S7 | 事件契约 | `ecosystem/contracts/events/fl.mom.bom.released.v1.schema.json` 等 5 个 mom 事件 | 事件字段 |
| S8 | 行业资料 | `docs/industry-matrix/01-unit-industry-matrix.md`、`industry-suites/process-manufacturing/suite.yaml`、`industry-suites/manufacturing/suite.yaml` | 行业适配与最小开通组合 |
| S9 | 自动化测试 | `backend/domains/mom/src/test/java/com/fenglin/cloud/mom/`（19 个测试类 / 39 个测试方法） | 测试用例与验证点 |
| S10 | 性能结果 | `docs/perf/results/after/mom-mrp-summary.json`、`docs/perf/results/after/mom-mrp-endpoints.json` | 性能基线数值 |
| S11 | 前端实现 | `frontend/apps/mom-app/src/constants.js`、`api.js`、`components/**` | 页签、枚举映射、交互 |
| S12 | 部署配置 | `deploy/docker-compose.yml`、`infra/images/Dockerfile.service`、`backend/domains/mom/src/main/resources/application.yml`、`config/env/.env.example` | 部署与参数 |

## 4. 能力实现状态矩阵

图例：● 已实现并可从接口调用；◐ 已实现但口径简化；○ 仅数据/接口预留；✗ 未实现。

| 单元 | 能力 | 状态 | 实现依据 |
| --- | --- | --- | --- |
| MOM-05 | 物料制造属性、工厂/车间/工作中心、工作日历 | ● | `MomMasterDataService`、`mom_material`、`mom_work_center_calendar` |
| MOM-05 | 多级 BOM（版本、生效期、替代料、损耗率、多级展开） | ● | `MomBomService`、`/api/mom/boms/{bomId}/tree` |
| MOM-05 | 工艺路线（工序、工序参数、工时定额） | ● | `MomRoutingService`、`mom_routing_operation`、`mom_operation_parameter` |
| MOM-05 | ECN 设计变更（提交/审批/驳回/生效） | ● | `MomEcnService`，生效仅作用于草稿目标 BOM |
| MOM-01 | MPS 主生产计划（草稿/发布/关闭） | ● | `MomPlanningService` |
| MOM-01 | MRP（低层码展开、库存/在途抵扣、计划订单） | ● | `MomMrpService`，同租户串行 |
| MOM-01 | 产能负荷（工作日历 + 有限产能正排） | ● | `MomCapacityService#computeLoads` |
| MOM-01 | APS 排程（DUE_DATE/PRIORITY/FIFO 三种优先级） | ◐ | 有限产能正排，非多目标优化，详见 02 章 |
| MOM-01 | 生产工单（手工/MRP 转单、BOM 组件展开、下达、取消） | ● | `MomWorkOrderService` |
| MOM-02 | 班组、工位 | ● | `MomExecutionService` |
| MOM-02 | 派工（工序 → 工位/班组，工作中心一致性校验） | ● | `/api/mom/dispatches` |
| MOM-02 | 工序报工（良品/不良/返修/工时、派工进度回写、WIP 更新） | ● | `/api/mom/production-reports` |
| MOM-02 | 条码（工单/批次/工序三类） | ● | `/api/mom/barcodes` |
| MOM-02 | 在制 WIP、安灯、生产看板 | ● | `/api/mom/wip`、`/andon-calls`、`/execution/dashboard` |
| MOM-03 | 检验单（IQC/IPQC/OQC）、检验项判定 | ● | `MomQualityService#createInspection` |
| MOM-03 | 抽样方案（AQL 简化口径） | ◐ | 按批量区间 + 允收/拒收数，非完整 GB/T 2828.1 检索表 |
| MOM-03 | NCR、8D | ● | `/api/mom/ncrs`、`/8d-reports` |
| MOM-03 | 批次/序列号追溯（生产/消耗/检验/派工） | ● | `mom_traceability` |
| MOM-03 | SPC 子组数据（XBAR_R/XR/P/NP） | ◐ | 记录子组与控制限，不做判异规则引擎 |
| MOM-04 | 设备台账（关联 EAM 资产） | ● | `MomEquipmentService`、`eam_asset_id` |
| MOM-04 | 点检/保养计划与任务、维修工单、备件领用 | ● | `/equipment-check-plans`、`/maintenance-orders`、`/spare-part-issues` |
| MOM-04 | 停机记录与 OEE | ● | `/equipment/oee`，计划分钟 = 自然日 × 480 |
| MOM-04 | IoT 数据接入（点位上报落库） | ○ | `/api/mom/iot/readings` 仅接收与存储，未接入 PLC/网关驱动 |
| MOM-V01 | 标准成本（手工维护 + BOM 卷积） | ● | `MomCostStandardService#rollup` |
| MOM-V01 | 料工费归集（幂等来源去重） | ● | `MomCostService#collect` |
| MOM-V01 | 期间结算、在制滚动、完工结转、跨期结转 | ● | `MomCostService#settle` |
| MOM-V01 | 差异分析（价差/量差/工资率/效率/耗费/产量） | ● | `MomCostService#buildVariances` |
| MOM-V01 | 成本还原 | ● | `MomCostStandardService#restoration` |
| MOM-V01 | 财务凭证衔接 | ◐ | 仅发布 `fl.mom.cost.settled.v1` 等事件，凭证由 FIN 生成（MOM 内无凭证表） |

## 5. 明确未实现能力（不得对外承诺）

以下能力在本基线中**没有实现**，对外沟通、投标与验收口径中必须明确标注为「规划中 / 未实现」。经代码核查确认：

| 编号 | 未实现能力 | 现状 | 代码事实 |
| --- | --- | --- | --- |
| N-01 | PLC / SCADA 设备数据自动采集 | 未实现 | `mom_iot_reading` 仅提供 HTTP 上报接口 `/api/mom/iot/readings`，无驱动、无采集网关、无协议适配层 |
| N-02 | 有限产能优化排程（多目标、遗传/启发式、模具与人力约束） | 未实现 | `MomCapacityService#schedule` 为按优先级排序的**正排贪心**，只考虑工作中心日可用工时 |
| N-03 | 联产品 / 副产品成本分摊 | 未实现 | `mom_cost_settlement` 仅有单一 `material_id`，无联副产品分摊行；结算是「单工单单产出品」模型 |
| N-04 | 自动费用分配引擎（按动因自动分摊制造费用） | 未实现 | 制造费用只能通过 `/api/mom/cost/collect` 以 `OVERHEAD` 要素按来源单号归集，或由卷积按工时 × 费率形成标准费用；无分配规则表与批处理 |
| N-05 | 完整 AQL 抽样检索表（GB/T 2828.1） | 未实现 | `mom_sampling_plan` 为「批量区间 + 样本量 + 允收/拒收数」简化表 |
| N-06 | SPC 判异规则（8 大判异、CPK/PPK 计算） | 未实现 | `mom_spc_sample` 存储子组、均值、极差、标准差、UCL/LCL/CL，未实现判异与过程能力指数 |
| N-07 | 配方主数据 / EBR 电子批记录 / 批次效期管理 | 未实现 | 流程制造套件缺口项，见 `industry-suites/process-manufacturing/gaps.md` |
| N-08 | 车间领料/退料与库存事务过账 | 未实现 | MOM 仅有库存快照（`mom_inventory`）与同步接口，实际领退料归 SCM |
| N-09 | 成本期间关账与反结账 | 未实现 | 同期间同工厂已 `COMPLETED` 的结算只做拒绝（409），无冲销/反结账接口 |
| N-10 | 成本 API 的 OpenAPI 契约 | 未实现 | `mom.yaml` 共 70 个 path / 104 operation，**不含** `/api/mom/cost/**` 的 13 个接口（详见 04 章 6 节） |

## 6. 单元与页签总览

前端 `frontend/apps/mom-app/src/constants.js` 定义 6 个顶层模块、31 个子页签：

| 模块 key | 模块名称 | 子页签 | 页签数 |
| --- | --- | --- | --- |
| `bom` | 工艺与 BOM | BOM 清单、多级结构、工艺路线、ECN 变更 | 4 |
| `planning` | 生产计划与排程 | MPS 主计划、MRP 运算、产能负荷、APS 排程、工单下达 | 5 |
| `execution` | 车间执行 | 工单派工、工序报工、条码信息、在制与进度、安灯异常、生产看板 | 6 |
| `quality` | 质量管理 | 检验单、抽样与判定、NCR 与 8D、批次追溯、SPC 图 | 5 |
| `equipment` | 设备与 TPM | 设备台账、点检与保养、维修工单、备件领用、停机与 OEE | 5 |
| `cost` | 成本核算 | 标准成本与版本、BOM 逐层卷积、料工费归集、在制与完工结转、价差量差、成本还原 | 6 |

模块与页签均按权限码过滤：无对应 `mom:*:read` 时入口隐藏，后端仍是最终判定方。

## 7. 角色与权限总览

MOM 共 17 个权限码（`frontend/apps/mom-app/src/constants.js` 与 `MomController` 一致）；其中成本域新增 2 个：`mom:cost:read`、`mom:cost:run`。

| 权限码 | 说明 | 主要接口 |
| --- | --- | --- |
| `mom:bom:read` | 查看 BOM、工艺路线与 ECN | `/api/mom/materials`、`/boms`、`/routings`、`/ecns` |
| `mom:bom:write` | 维护 BOM、替代料与发起 ECN | `POST/PUT /boms`、`/routings`、`/ecns` |
| `mom:bom:release` | 发布 BOM/工艺路线版本与 ECN 审批 | `/boms/{id}/release`、`/ecns/{id}/approve` |
| `mom:plan:read` | 查看 MPS、MRP、产能、APS 与工单 | `/mps`、`/mrp/runs`、`/capacity/loads`、`/schedules`、`/production-orders` |
| `mom:plan:write` | 维护 MPS 与工单下达 | `POST /mps`、`/mps/{id}/release`、`/production-orders/{id}/release` |
| `mom:plan:run` | 执行 MRP 与 APS | `POST /mrp/runs`、`/capacity/loads`、`/schedules` |
| `mom:execution:read` | 查看派工、报工、条码、在制、安灯、看板 | `/dispatches`、`/production-reports`、`/wip`、`/andon-calls` |
| `mom:execution:write` | 派工、开工完工、安灯处理 | `/dispatches`、`/andon-calls/{id}/respond` |
| `mom:execution:report` | 提交工序报工 | `POST /production-reports` |
| `mom:quality:read` | 查看检验、NCR/8D、追溯、SPC | `/inspections`、`/ncrs`、`/traceability`、`/spc/samples` |
| `mom:quality:write` | 发起 NCR、推进 8D | `POST /ncrs`、`/ncrs/{id}/dispose`、`/8d-reports` |
| `mom:quality:inspect` | 检验判定与 SPC 子组记录 | `POST /inspections`、`/spc/samples` |
| `mom:equipment:read` | 查看设备、点检、维修、备件、停机、OEE | `/equipment`、`/equipment/oee` |
| `mom:equipment:write` | 维护设备台账与报修 | `POST /equipment`、`/maintenance-orders` |
| `mom:equipment:maintain` | 点检保养执行、维修完工、备件领用 | `/equipment-check-tasks/{id}/execute`、`/maintenance-orders/{id}/complete` |
| `mom:cost:read` | 查看标准成本、归集、结算、差异、还原 | `GET /cost/**` |
| `mom:cost:run` | 维护标准成本、卷积、归集、期间结算 | `POST /cost/**` |

内置 9 个演示视角（`PERSONAS`）：制造运营经理、工艺工程师、生产计划员、车间主管、质量工程师、设备工程师、成本会计、只读访客、无制造域权限。

## 8. 文档清单与维护约定

| 序号 | 文件 | 内容 | 主要读者 |
| --- | --- | --- | --- |
| 00 | `00-README.md` | 文档集总览、能力状态、未实现清单 | 全部 |
| 01 | `01-需求规格说明书.md` | 范围、角色、功能需求 FR、非功能需求、验收标准 | 产品、测试 |
| 02 | `02-功能与工作流设计.md` | 六大流程、状态机、事件、时序与异常分支 | 研发、测试 |
| 03 | `03-数据库设计.md` | 52 张表、ER 图、字段、索引、RLS、迁移顺序 | 研发、DBA |
| 04 | `04-接口文档.md` | 117 个端点、错误码、示例、事件契约、契约缺口 | 研发、集成方 |
| 05 | `05-UIUX设计.md` | 信息架构、页签、枚举映射、令牌、交互与空态 | 前端、设计 |
| 06 | `06-测试用例.md` | 测试策略与 60+ 条用例，映射真实测试类 | 测试 |
| 07 | `07-性能测试报告.md` | k6 场景、实测数值、瓶颈、优化与结论 | 研发、运维 |
| 08 | `08-安全评估报告.md` | 鉴权、RLS、审计、幂等、等保对照、风险清单 | 安全、架构 |
| 09 | `09-部署运维手册.md` | 拓扑、构建、配置、迁移、巡检、备份、故障 | 运维 |
| 10 | `10-用户操作手册.md` | 计划员/车间主管/成本会计操作步骤 | 最终用户 |
| 11 | `11-系统管理员手册.md` | 租户、权限、主数据、日历、期间、集成、排障 | 系统管理员 |
| 12 | `12-交付与验收清单.md` | 交付物清单、验收条目、偏差与签字 | 全部 |

维护约定：

1. 文档版本与代码基线绑定，基线提交变化时须复核 03/04 章的字段与端点。
2. 未实现能力（第 5 章）为**受控清单**，任何新增宣传口径须先在本文档登记。
3. 数值口径（精度、公式、期间格式）以 02/03 章为准，不得在对外材料中自行简化。

## 9. 术语表

| 术语 | 全称/含义 | 在本产品中的落点 |
| --- | --- | --- |
| MOM | Manufacturing Operations Management，制造运营管理 | 产品整体 |
| BOM | Bill of Material，物料清单 | `mom_bom` / `mom_bom_line` |
| ECN | Engineering Change Notice，设计变更单 | `mom_ecn` / `mom_ecn_line` |
| MPS | Master Production Schedule，主生产计划 | `mom_mps` / `mom_mps_line` |
| MRP | Material Requirements Planning，物料需求计划 | `mom_mrp_run` / `mom_mrp_demand` / `mom_planned_order` |
| APS | Advanced Planning and Scheduling，高级排程 | `mom_schedule`（本基线为简化正排） |
| 低层码 | Low-Level Code，物料在 BOM 中的最深层级 | `MomMrpService#lowLevelCodes` |
| 派工 | Dispatch，把工序任务下到工位/班组 | `mom_dispatch` |
| 报工 | 工序完工数量与工时申报 | `mom_production_report` |
| WIP | Work In Process，在制品 | `mom_wip`、`mom_wip_balance` |
| 安灯 | Andon，现场异常呼叫 | `mom_andon_call` |
| IQC/IPQC/OQC | 来料/过程/出货检验 | `mom_inspection` + `inspection_type` |
| NCR | Non-Conformance Report，不合格品报告 | `mom_ncr` |
| 8D | 八步纠正措施方法 | `mom_8d_report`（d1~d8） |
| TPM | Total Productive Maintenance，全员生产维护 | MOM-04 设备与 TPM |
| OEE | Overall Equipment Effectiveness | `EquipmentOee` |
| 卷积 | Cost Roll-up，按 BOM 逐层汇总标准成本 | `MomCostStandardService#rollup` |
| 约当产量 | 完工数量 / 工单数量，用于完工与在制分摊 | `MomCostService#settle` 的 `ratio` |
| 价差/量差 | 材料实际价与标准价差、实际量与标准量差 | `mom_cost_variance` |
| RLS | Row Level Security，PostgreSQL 行级安全 | `V100/V101/V104/V105` |

## 10. 变更记录

| 版本 | 日期 | 变更内容 | 变更人 | 影响文档 |
| --- | --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 首次交付：基于 `3bc3683` 全量核查，建立 13 份交付文档；登记 N-01~N-10 未实现能力；固定 117 端点/52 表/8 事件口径 | 业务域产品经理（制造域） | 全部 |
