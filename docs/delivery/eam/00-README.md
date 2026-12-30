# 丰麟云资产（Fenglin Cloud Asset，EAM）交付文档集 · 总览

## 文档信息

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-EAM-DOC-00 |
| 文档名称 | 丰麟云资产交付文档集总览（README） |
| 产品单元 | FL-EAM-01 固定资产（P0-5）、EAM-02 设施与空间（P2-16） |
| 所属业务域 | EAM 资产域 |
| 版本 | V1.0 |
| 密级 | 内部（交付对象：客户项目组、实施、运维、研发） |
| 编写 | 业务域产品经理（业务域产品负责人） |
| 评审 | 产品规划师、平台架构师、交付负责人 |
| 基线仓库 | `fenglin-cloud-tech`，main `3bc3683`（`3bc3683f4c9570b83d88a42be95ea5618c5e7654`） |
| 后端服务 | `backend/domains/eam`（`spring.application.name=fl-biz-eam`，端口 8089） |
| 前端应用 | `frontend/apps/eam-app`（微应用入口 `/apps/eam`、`/apps/eam?tab=facility`） |
| 接口契约 | `ecosystem/contracts/openapi/eam.yaml`（63 个路径、84 个操作） |
| 文档状态 | 已定稿（随基线代码同步） |

## 目录

- [1. 文档集清单](#1-文档集清单)
- [2. 建议阅读路径](#2-建议阅读路径)
- [3. 事实基线与取证方式](#3-事实基线与取证方式)
- [4. 产品定位与单元边界](#4-产品定位与单元边界)
- [5. 能力总览](#5-能力总览)
- [6. 明确未实现的能力（缺口声明）](#6-明确未实现的能力缺口声明)
- [7. 文档间一致性约定](#7-文档间一致性约定)
- [8. 术语与缩写](#8-术语与缩写)
- [9. 交付物校验结果](#9-交付物校验结果)

## 变更记录

| 版本 | 日期 | 变更内容 | 作者 | 评审 |
| --- | --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 基于 main `3bc3683` 首次成集：13 份文档齐套，统一基线、口径与缺口声明 | 业务域产品经理 | 待评审 |

---

## 1. 文档集清单

| 序号 | 文件 | 文档定位 | 主要读者 | 主要事实来源 |
| --- | --- | --- | --- | --- |
| 00 | `00-README.md` | 文档集导航、基线、边界与一致性约定 | 全体 | 全仓库 |
| 01 | `01-需求规格说明书.md` | 需求范围、角色、用例、业务规则、非功能需求 | 产品、客户业务、测试 | `backend/domains/eam`、`ecosystem/contracts/openapi/eam.yaml` |
| 02 | `02-功能与工作流设计.md` | 资产全生命周期、工单与领用、折旧入账的状态机与领域事件 | 产品、研发、实施 | `EamAssetService`、`EamWorkOrderService`、`EamDepreciationService`、`EamTopics` |
| 03 | `03-数据库设计.md` | 26 张表、索引、约束、RLS 策略、迁移规范 | 研发、DBA、运维 | `db/migration/V1~V6`、`db/postgresql/V100~V101` |
| 04 | `04-接口文档.md` | 84 个对外操作 + 3 个内部接口、错误码、事件契约 | 研发、集成方 | `EamController`、`EamFacilityController`、`EamInternalController`、`eam.yaml` |
| 05 | `05-UIUX设计.md` | 六大页签信息架构、交互规则、权限态与空/错态 | 设计、前端、实施 | `frontend/apps/eam-app/src` |
| 06 | `06-测试用例.md` | 后端 31 个自动化用例与手工用例矩阵 | 测试、实施 | `backend/domains/eam/src/test`、`scripts/ci/smoke-test.py` |
| 07 | `07-性能测试报告.md` | 容量模型、SLO 阈值、压测方案与已执行结论 | 性能、运维、架构 | `docs/architecture/04-性能指标与SLO.md`、`scripts/perf` |
| 08 | `08-安全评估报告.md` | 等保三级映射、租户隔离、权限、审计、风险与整改 | 安全、合规、客户信息安全 | 代码、`docs/architecture/03-等保三级安全体系.md` |
| 09 | `09-部署运维手册.md` | SaaS/私有化部署、配置项、健康检查、备份恢复、排障 | 运维、实施 | `deploy/`、`backend/domains/eam/src/main/resources/application.yml` |
| 10 | `10-用户操作手册.md` | 资产管理员、维修工、使用人三类角色的操作步骤 | 最终用户、关键用户 | `frontend/apps/eam-app` 页面与交互 |
| 11 | `11-系统管理员手册.md` | 租户开通、应用上架、权限点与角色、主数据初始化 | 系统管理员、实施 | `backend/platform/iam`、`backend/platform/tenant`、`frontend/workbench` |
| 12 | `12-交付与验收清单.md` | 交付物清单、验收项与判定证据、遗留项 | 项目经理、客户、QA | 全部前序文档 |

## 2. 建议阅读路径

| 角色 | 建议顺序 | 说明 |
| --- | --- | --- |
| 客户业务负责人 | 00 → 01 → 02 → 10 | 先确认范围与流程，再看操作 |
| 产品/售前 | 00 → 01 → 02 → 05 → 12 | 关注能力边界与组合交付 |
| 后端研发 | 03 → 04 → 02 → 06 | 先落数据结构与契约，再看状态机 |
| 前端研发 | 04 → 05 → 02 | 契约与交互规则先行 |
| 测试 | 01 → 02 → 06 → 07 → 08 | 用例覆盖需求与状态机 |
| 实施/运维 | 09 → 11 → 10 → 12 | 部署与管理员配置优先 |
| 安全/合规 | 08 → 03 → 04 | 隔离、审计与接口暴露面 |

## 3. 事实基线与取证方式

本文档集**只描述仓库中真实存在的能力**，不写规划中的功能。取证方式如下：

| 事实类别 | 取证命令/路径 | 本文档集中的体现 |
| --- | --- | --- |
| 接口清单与操作数 | `grep -c '^  /' ecosystem/contracts/openapi/eam.yaml` → 63；`grep -c operationId` → 84 | 04 章逐条列出 |
| 后端接口实现 | `backend/domains/eam/src/main/java/com/fenglin/cloud/eam/EamController.java`、`EamFacilityController.java` | 04 章路径与权限点 |
| 表结构 | `backend/domains/eam/src/main/resources/db/migration/V1__init.sql`、`V4__facility.sql`、`V6__cross_domain.sql` | 03 章字段级说明 |
| 租户隔离 | `db/postgresql/V100__eam_rls.sql`（10 表）、`V101__eam_facility_rls.sql`（13 表） | 03、08 章 |
| 领域事件 | `backend/domains/eam/src/main/java/com/fenglin/cloud/eam/EamTopics.java`、`ecosystem/contracts/events/fl.eam.*.schema.json`（6 个） | 02、04 章 |
| 折旧与凭证联动 | `EamDepreciationService.java`、`backend/domains/fin/src/main/java/com/fenglin/cloud/fin/FinEventConsumer.java` | 02、04 章 |
| 前端页面与权限态 | `frontend/apps/eam-app/src/App.vue`、`constants.js`、`permissions.js` | 05 章 |
| 自动化测试 | `mvn -o -B -pl backend/domains/eam test` | 06 章与第 9 节 |
| 应用上架 | `frontend/workbench/src/constants.js`（`fl-asset`、`fl-eam-facility`）、`backend/platform/tenant/.../SuiteUnits.java` | 11 章 |

> 取证时间：2026-12-22；工作区处于基线提交 `3bc3683`，无本地改动。

## 4. 产品定位与单元边界

丰麟云资产是丰麟云枢「企业综合管理操作系统」中的资产域产品，采用「微服务中台 + 业务域产品矩阵 + 开放 API 生态」三层架构中的业务域层，多租户原生（所有业务表带 `tenant_id`，PostgreSQL 下叠加行级安全）。

```mermaid
flowchart LR
  subgraph 平台底座
    GW[用户端网关 :8080]
    IAM[fl-mid-iam 身份与权限]
    TEN[fl-mid-tenant 租户与套件]
    AUD[fl-mid-audit 审计 :8084]
  end
  subgraph 资产域 fl-biz-eam:8089
    E1[FL-EAM-01 固定资产]
    E2[EAM-02 设施与空间]
  end
  subgraph 协同域
    FIN[fl-biz-fin 财务会计 :8088]
    OAC[fl-biz-oac 协同办公 :8093]
    MOM[fl-biz-mom 制造运营 :8098]
    WB[工作台 fl-workbench]
  end
  GW --> E1
  GW --> E2
  IAM --> GW
  TEN --> WB
  E1 -- fl.eam.depreciation.run.v1 --> FIN
  OAC -- POST /api/internal/eam/work-orders --> E1
  OAC -- POST /api/internal/eam/assets/:assetId/issue --> E1
  E1 -- fl.eam.workorder.created.v1 / closed.v1 --> OAC
  E1 -- fl.eam.asset.issued.v1 --> OAC
  E1 --> AUD
  MOM -. mom_equipment.eam_asset_id 数据引用 .-> E1
  WB --> E1
```

| 单元 | 编码 | 交付批次 | 定位 | 入口 | 关键能力 |
| --- | --- | --- | --- | --- | --- |
| 固定资产 | FL-EAM-01 | P0-5（`tier: core`） | 企业固定资产账、卡、物一致与折旧入账 | `/apps/eam` | 资产分类/地点/来源主数据、资产卡片与附属设备、领用退库调拨借用维修报废、变更时间线、折旧试算与计提、盘点与盘盈盘亏差异处理 |
| 设施与空间 | EAM-02 | P2-16 | 办公楼宇空间、工位、会议、门禁、访客、能耗与物业工单 | `/apps/eam?tab=facility` | 楼宇/楼层/房间/工位台账与占用率、会议室预约与冲突校验、门禁权限与通行记录、访客预约登记放行离场、能耗抄表与分摊、物业工单闭环 |

**边界原则**

1. 资产域是固定资产**账与卡**的 SoR（记录系统），不承担采购订单、付款、总账凭证的记账职责——凭证由 FIN 生成。
2. 设施域只覆盖**办公与园区空间运营**，不覆盖生产设备运维（点检/保养/备件属 MOM-04）。
3. 资产维修在本域表现为「送修 / 维修完成」两个资产生命周期动作，**不生成独立维修工单实体**；独立工单实体只存在于设施域的物业工单。
4. 行业垂直扩展（如医疗设备计量质控、施工机械监测）以 `EAM-V01 / EAM-V02` 形式挂在宿主域上，**本期未实现**，见第 6 节。

## 5. 能力总览

| 能力域 | 能力项 | 实现位置 | 状态 |
| --- | --- | --- | --- |
| 主数据 | 资产分类（折旧方法/年限/残值率/科目映射） | `EamAssetService#categories/createCategory/updateCategory` | 已实现 |
| 主数据 | 存放地点、资产来源 | `EamAssetService#locations/sources` | 已实现（来源只读） |
| 台账 | 资产列表（关键词/分类/状态/部门/地点/分页 + 状态计数） | `GET /api/eam/assets` | 已实现 |
| 台账 | 资产卡片、附属设备增删改 | `GET/POST/PUT/DELETE /api/eam/assets/{id}/accessories` | 已实现 |
| 生命周期 | 购置入账、领用、退库、调拨、借用、归还、送修、维修完成、报废处置 | `EamAssetService#create/issue/returnAsset/transfer/borrow/giveBack/repair/dispose` | 已实现 |
| 生命周期 | 资产变更时间线 | `eam_asset_event`、`GET /api/eam/assets/{id}/timeline` | 已实现 |
| 折旧 | 试算、计提批次、批次明细、明细分页 | `EamDepreciationService` | 已实现 |
| 折旧 | 折旧凭证联动 FIN | 事件 `fl.eam.depreciation.run.v1` → `FinVoucherService#postEamDepreciation` | 已实现 |
| 盘点 | 计划/任务/结果录入/盘盈登记/差异处理/结束 | `EamInventoryService` | 已实现 |
| 总览 | 资产总览（规模、原值净值、本月折旧、分类/部门/状态分布、最近变更、计提与盘点状态） | `EamOverviewService` | 已实现 |
| 设施 | 楼宇/楼层/房间/工位、分配释放、占用率 | `EamSpaceService` | 已实现 |
| 设施 | 会议室与预约冲突校验 | `EamBookingService` | 已实现 |
| 设施 | 门禁权限与通行记录 | `EamAccessService` + mock 适配器 | 已实现（设备为 mock） |
| 设施 | 访客预约/登记/放行/离场/取消 | `EamVisitorService` | 已实现 |
| 设施 | 能耗表计/抄表/分摊 | `EamEnergyService` | 已实现 |
| 设施 | 物业工单（报修/保洁/安保）全流程 | `EamWorkOrderService` | 已实现 |
| 联动 | OAC 报修转 EAM 工单（幂等） | `POST /api/internal/eam/work-orders` | 已实现 |
| 联动 | OAC 资产领用转 EAM 领用（幂等） | `POST /api/internal/eam/assets/{assetId}/issue` | 已实现 |
| 联动 | 工单关闭回写 OAC | `POST /api/internal/eam/work-orders/{id}/close` + 事件 | 已实现 |

## 6. 明确未实现的能力（缺口声明）

以下能力在本基线中**没有代码、没有表、没有接口**，文档集中不作功能承诺。销售与实施不得据此承诺交付。

| 缺口 | 说明 | 当前替代路径 |
| --- | --- | --- |
| IoT 采集 | 无资产/设备 IoT 网关接入、无遥测数据表、无实时状态订阅；资产状态只能由人工动作推进 | 设备侧数据由 MOM-04 的 IoT 能力承载（生产设备），固定资产侧不采集 |
| 备件优化 | 无备件台账、无安全库存、无备件消耗与成本归集 | 备件由 SCM 域库存管理；资产维修只记录费用金额（`RepairRequest.cost`） |
| TPM / 点检保养 | EAM 域内无点检计划、保养计划、保养任务与周期提醒 | 由 MOM-04「设备与 TPM」承载（`backend/domains/mom`，点检/保养/维修/备件/停机/OEE/IoT）；EAM 与 MOM 通过 `mom_equipment.eam_asset_id` 数据引用关联 |
| 资产维修工单实体 | 仅「送修 / 维修完成」两个状态动作，无工单号、无派工、无工时 | 需要工单化管理时使用设施域物业工单（报修类型），二者不自动关联 |
| 资产采购与在建工程转固 | 无采购申请、验收转固流程 | 采购在 SCM，转固以「购置入账」手工建卡（来源可选 `CONSTRUCTION` 等种子字典） |
| 资产减值与重估 | 无减值准备、无公允价值重估 | 仅支持原值调整（不得低于已计提折旧） |
| 折旧方法扩展 | 只支持直线法与双倍余额递减法 | — |
| 盘点计划取消 | 表与枚举存在 `CANCELLED`，但无取消接口 | 只能结束（`COMPLETED`） |
| 会议室预约自动结束 | 枚举 `FINISHED` 仅用于字典展示，无定时任务置为已结束 | 预约到期后状态仍为 `BOOKED`，按日期查询时人工判断 |
| 真实门禁硬件 | 仅 `MockEamAccessDeviceAdapter`，按设备编号前缀模拟离线/访客闸机 | 实现 `EamAccessDeviceAdapter` 接口并注册 Bean 即可替换 |
| 多币种 | 事件固定 `currency=CNY` | — |
| 资产图片/附件 | 无对象存储集成、无附件表 | 附属设备为结构化子表，非文件附件 |

## 7. 文档间一致性约定

| 口径 | 约定 | 出现文档 |
| --- | --- | --- |
| 资产状态 | 六状态：`IDLE` 在库 / `IN_USE` 在用 / `BORROWED` 借出 / `REPAIRING` 维修中 / `LOST` 盘亏待处置 / `DISPOSED` 已处置 | 01/02/03/04/05/06/10 |
| 折旧公式 | 直线法 `原值×(1−残值率)÷使用月数`；双倍余额递减 `净值×2÷使用月数`，剩余 ≤24 月改为剩余可折旧额均摊；均不击穿预计净残值 | 01/02/04/06 |
| 事件主题 | `fl.eam.depreciation.run.v1`（不是 README 中的 `...posted.v1`）、`fl.eam.facility.booked.v1`、`fl.eam.visitor.checked_in.v1`、`fl.eam.workorder.created.v1`、`fl.eam.workorder.closed.v1`、`fl.eam.asset.issued.v1` | 02/04/09 |
| 错误码 | `FL100400/401/403/404/409/422/503`（见 `backend/platform/common/.../ApiException.java`） | 01/04/06/08 |
| 权限点 | 10 个：`eam:read`、`eam:asset:write`、`eam:asset:dispose`、`eam:depreciation:run`、`eam:inventory:write`、`eam:facility:read`、`eam:facility:write`、`eam:facility:book`、`eam:visitor:read`、`eam:visitor:write` | 01/04/05/08/11 |
| 编号规则 | 资产 `FL-{年}-{4 位}`、盘点计划 `PD-{年}-{3 位}`、工单 `WO-{年}-{4 位}`、访客 `VS-{年}-{4 位}`、访客证 `B-{访客号后 4 位}` | 02/03/10 |
| 金额与小数 | 金额 `DECIMAL(20,2)` 四舍五入；残值率 `DECIMAL(6,4)`；分摊比例 `DECIMAL(8,6)` | 03/04/06 |

**已发现并记录的口径差异**（以代码为准，文档不改代码）：

| 差异项 | 文档/说明中的表述 | 代码实际 | 处理 |
| --- | --- | --- | --- |
| 折旧事件主题 | `README.md` 第 11、58 行写作 `fl.eam.depreciation.posted.v1` | `EamTopics.DEPRECIATION_RUN = "fl.eam.depreciation.run.v1"`，且 FIN 订阅同名主题 | 文档统一按 `run.v1`；README 待后续单独修正 |
| 资产用例数量 | `README.md` 记录「EAM 18 个用例」 | 本基线实跑 31 个用例（见第 9 节） | 文档按实跑结果记录 |
| 工单来源唯一索引 | V6 定义 `(tenant_id, source_type, source_ref)` 唯一索引；索引对 NULL 不去重，普通手工建单 `source_type` 为空不受影响 | 与代码一致 | 已在 03 章注明索引语义 |

## 8. 术语与缩写

| 术语 | 含义 |
| --- | --- |
| SoR | System of Record，记录系统，本域为资产账与卡片的权威来源 |
| Outbox | 事务性发件箱，业务写入与事件写入同事务，由中继投递 |
| RLS | Row Level Security，PostgreSQL 行级安全策略 |
| 卡片 | 一项固定资产的完整档案（原值、折旧政策、责任部门/人、地点、状态） |
| 计提 | 按期间计算并写入折旧金额、累计折旧与净值 |
| 盘盈/盘亏 | 实盘多于/少于账面 |
| TPM | 全员生产维护，生产设备点检保养体系（本域未实现，见第 6 节） |
| OAC | 丰麟云协同办公域 |
| FIN | 丰麟云财务会计域 |
| MOM | 丰麟云制造运营域 |

## 9. 交付物校验结果

| 校验项 | 命令 | 结果 |
| --- | --- | --- |
| 后端单元/集成测试 | `mvn -o -B -pl backend/domains/eam test` | **BUILD SUCCESS**，`Tests run: 31, Failures: 0, Errors: 0, Skipped: 0`，耗时 26.585s（2026-12-22，JDK 21.0.13，Maven 3.9.9，H2 内存库） |
| 接口契约规模 | `grep -c '^  /' / grep -c operationId` | 63 个路径、84 个操作 |
| 领域事件契约 | `ls ecosystem/contracts/events/fl.eam.*` | 6 个 JSON Schema |
| 数据库表数量 | V1（10）+ V2（2）+ V4（13）+ V6（1） | 26 张表 |
| 租户隔离策略 | V100（10 表）+ V101（13 表） | 23 张业务表启用 `ENABLE/FORCE ROW LEVEL SECURITY` |
| 前端测试 | `vitest run`（`frontend/apps/eam-app`，16 个 spec 文件） | 未在本轮执行（环境无 `node_modules`，需联网安装）；用例清单见 06 章 |

> 说明：前端用例未执行属环境限制，不代表代码缺陷；执行方式见 06 章第 6 节。
