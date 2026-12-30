# 丰麟云供应链（Fenglin Cloud Supply Chain，SCM）· 交付文档集总览

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-SCM-DOC-00 |
| 文档名称 | 丰麟云供应链交付文档集 · 总览（README） |
| 版本 | v1.0.0 |
| 编写日期 | 2026-12-22 |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线分支 / commit | `main` / `3bc3683` |
| 服务 | `backend/domains/scm`（`fl-biz-scm`，缺省端口 8094） |
| 前端 | `frontend/apps/scm-app`（`@fl/scm-app`，端口 5182，微应用入口 `/apps/scm`） |
| 契约 | `ecosystem/contracts/openapi/scm.yaml`（92 个路径）、`docs/vertical-prd/contracts/logistics.openapi.yaml`（58 个路径） |
| 数据库 | `db/migration` V1–V11（H2/PG 通用）+ `db/postgresql` V100–V103（RLS） |
| 适用范围 | 供应商管理、采购管理、库存与仓储、物流与运输（SCM-04）、需求计划与补货（SCM-05）、运输闭环 TMS（SCM-V01a/V01b/V02/V03） |
| 编制 | 业务域产品经理（业务域产品矩阵口径） |
| 评审状态 | 待评审（文档交付稿） |

## 目录

1. [产品定位](#1-产品定位)
2. [能力矩阵与产品单元](#2-能力矩阵与产品单元)
3. [系统上下文与集成关系](#3-系统上下文与集成关系)
4. [代码与契约映射](#4-代码与契约映射)
5. [文档索引](#5-文档索引)
6. [事实来源与标注约定](#6-事实来源与标注约定)
7. [交付边界与已知限制](#7-交付边界与已知限制)
8. [阅读路径](#8-阅读路径)
9. [变更记录](#9-变更记录)

---

## 1. 产品定位

丰麟云供应链（SCM）是「丰麟云枢（Fenglin Cloud Hub）」企业综合管理操作系统中**唯一承担「采—存—运—付」实物与运力链路**的业务域产品，以「单据驱动库存、库存驱动成本、运单驱动运费」为设计主线。

| 维度 | 定位说明 |
| --- | --- |
| 平台归属 | 三层架构（微服务中台 + 业务域产品矩阵 + 开放 API 生态）中的业务域产品矩阵成员，服务名 `fl-biz-scm` |
| 域内 SoR | 供应商档案、采购请购/询价/订单/收货、仓库库位、物料、库存余额与流水、预留、盘点、承运商与线路、运输计划、运单、轨迹节点、运费结算、补货策略与建议 |
| 明确不在域内 | 销售订单（CRM 为 SoR）、生产工单与 BOM 展开式 MRP（MOM 为 SoR）、应付发票（FIN 为 SoR）、合同正文（GRC 为 SoR） |
| 对外定位 | 供应链岗位的统一工作入口：采购员建单审批、仓管员收发存盘、调度员派车、承运商对账均在同一工作台完成 |
| 上游依赖 | 网关（受信头与权限位图）、IAM（权限点与角色）、租户中台（`tenant_id`）、审计中台（`AuditClient`）、事件总线（Outbox） |
| 下游消费 | FIN（收货生成应付、运费抛账）、CRM（销售发货预留/出库/退货）、MOM（库存快照）、BI（库存与运费分析）、工作台（待办与应用清单） |
| 部署形态 | SaaS 多租户原生；公有云与私有化混合部署；管理动作与作业动作同源分权 |
| 安全基线 | 全表 `tenant_id` + PostgreSQL RLS 强制隔离（V100–V103）；`@RequirePermission` 域内二次校验；等保三级 |

一句话定位：**用一套「请购—订单—收货—库存—运单—运费」的单据链，把企业的货物、资金占用与运力成本串成可核对、可追溯、可结算的闭环。**

## 2. 能力矩阵与产品单元

SCM 按「业务域产品单元」切分，每个单元可独立开通、独立报价、独立验收；单元之间通过单据引用与领域事件联动，不共享可变状态。

| 单元编号 | 产品单元 | 核心能力 | 独立交付 | 代码位置 | 前端页签 |
| --- | --- | --- | --- | --- | --- |
| SCM-01 | 供应商管理 | 供应商分类、档案、准入审核（提交/通过/驳回）、冻结/解冻、黑名单/恢复、资质附件元数据、季度绩效评估与评级 | 是 | `ScmSupplierService` / `ScmController`（供应商段） | `tab=supplier` |
| SCM-02 | 采购管理 | 请购→审批、询价→报价→比价定标、采购订单→审批→取消、收货/退货建单与过账、价格库与历史价、询价定标自动建单 | 是（依赖 SCM-01 主数据） | `ScmPurchaseService` / `ScmController`（采购段） | `tab=purchase` |
| SCM-03 | 库存与仓储 | 仓库/库位、物料档案、库存余额与流水、领用出库、调拨、预留与释放、盘点（建单→开始→录入→完成→调整）、安全库存预警、移动加权平均成本 | 是（依赖 SCM-02 入库来源） | `ScmInventoryService` / `ScmController`（库存段） | `tab=inventory` |
| SCM-04 | 物流与运输 | 承运商与承运线路、运输计划与配载、运单与轨迹节点、运费试算、结算单对账与确认、运输异常与赔付 | 是 | `ScmLogisticsService` / `ScmLogisticsController` | `tab=logistics` |
| SCM-05 | 需求计划与补货 | 需求历史、需求预测（移动平均/指数平滑）、准确率回算、安全库存与服务水平、补货策略（最小最大/再订货点）、补货与调拨建议、缺料与齐套预警 | 是（依赖 SCM-03 库存） | `ScmReplenishmentService` / `ScmReplenishmentController` | `tab=replenishment` |
| SCM-V01a | TMS 运输订单 | 运输订单受理、提交、确认（生成运输计划）、取消、拆单、镜像回查 | 是（依赖 SCM-04） | `ScmTmsOrderService` / `ScmTmsController` | 契约入口（TMS 页） |
| SCM-V01b | TMS 调度派车 | 调度单、车辆台账、司机班次、候选评分、派车/改派/出车/完结/更正/取消、运力 30 分钟槽位占用 | 是（依赖 SCM-V01a、SCM-04） | `ScmTmsDispatchService` | 同上 |
| SCM-V02 | TMS 轨迹围栏温控 | 遥测批量入站与幂等、轨迹聚合查询、电子围栏、偏航/停留/GPS 失联/温度越界告警、告警确认/关闭/升级、温度曲线导出 | 是 | `ScmTmsTrackingService` | 同上 |
| SCM-V03 | TMS 运费计费对账 | 计费规则与费率阶梯、附加费、计费单（试算/正式/确认/调整/作废）、对账单与差异处理、抛账 FIN/SCM-04 结算 | 是 | `ScmFreightService` / `ScmFreightController` | `tab=freight` |
| SCM-MD | 主数据补充 | 司机档案、承运商（TMS 权限口径）、商品目录（含最新有效售价，供零售 POS） | 是 | `ScmMasterDataService` / `ScmMasterDataController` | 各页下拉 |
| SCM-X | 跨域库存服务 | 库存快照（MOM）、按来源预留/出库/退货/释放（CRM） | 随 SCM-03 交付 | `ScmInternalController` | 无界面 |

**能力开通组合建议**（与产品规划矩阵口径一致，仅列真实可交付组合）：

| 客户类型 | 最小开通组合 | 说明 |
| --- | --- | --- |
| 中小制造/贸易（单仓） | SCM-01 + SCM-02 + SCM-03 | 跑通「请购—订单—收货—库存—盘点」；补货用物料安全库存字段即可 |
| 多仓分销 | SCM-01 + SCM-02 + SCM-03 + SCM-05 | 增加补货/调拨建议与缺料预警 |
| 3PL / 专线运输 | SCM-04（+SCM-V03 计费对账） | 只做承运与计费；已有 TMS 时按 BOUNDARY 只上计费对账 |
| 仓配一体 | SCM-03 + SCM-04 + SCM-V01a/V01b | 仓到店配送与派车；GPS 轨迹需额外连接器（未实现，见 §7） |
| 全链 | SCM-01…05 + SCM-V01a/V01b/V02/V03 | 采购到付款 + 订单到发货 + 运输到结算 |

## 3. 系统上下文与集成关系

```mermaid
flowchart LR
    subgraph 接入层
        GW[用户端网关 :8080]
        APP[SCM 微应用<br/>frontend/apps/scm-app :5182]
    end
    subgraph 供应链域 fl-biz-scm :8094
        CORE[采购/库存/供应商<br/>SCM-01/02/03]
        LOG[物流运输 SCM-04]
        REP[需求与补货 SCM-05]
        TMS[TMS V01a/V01b/V02/V03]
        ING[跨域库存内部接口]
    end
    subgraph 平台与其它域
        IAM[IAM 权限/租户]
        AUD[审计中台]
        BUS[(Outbox / 事件总线)]
        FIN[FIN 应付与总账]
        CRM[CRM 销售订单]
        MOM[MOM 制造/MRP]
        BI[BI 分析]
        WKB[工作台]
    end
    APP --> GW --> CORE
    APP --> GW --> LOG
    APP --> GW --> REP
    APP --> GW --> TMS
    GW --> IAM
    CORE --> AUD
    LOG --> AUD
    REP --> AUD
    TMS --> AUD
    CORE --> BUS
    LOG --> BUS
    REP --> BUS
    TMS --> BUS
    BUS --> FIN
    BUS --> BI
    BUS --> WKB
    CRM -- 内部接口 预留/出库/退货/释放 --> ING
    ING --> CORE
    MOM -- 只读快照 --> ING
    CORE -. 预算占用/释放（可选） .-> FIN
    TMS -. 运费抛账 .-> FIN
```

关键集成事实（均可在代码中定位）：

| 集成 | 方向 | 实现 | 证据 |
| --- | --- | --- | --- |
| 采购收货 → 应付 | SCM → FIN（事件） | `fl.scm.goods.receipt.v1`；FIN 登记应付后回写 `scm_goods_receipt.ap_invoice_id/ap_invoice_no/ap_sync_status` | `ScmPurchaseService#confirmReceipt`、`ScmEventController#applyApRegistered` |
| 销售发货 | CRM → SCM（内部接口） | `POST /api/internal/scm/stock-reservations`、`/stock-issues`、`/stock-returns`、`/stock-reservations/release` | `ScmInternalController` |
| 库存快照 | MOM → SCM（只读） | `GET /internal/scm/stock-snapshot`，跨租户读取直接 403 | `ScmInternalController#stockSnapshot` |
| 运单签收镜像 | SCM-04 → SCM TMS（事件） | `fl.scm.shipment.delivered.v1` → `markDelivered` | `ScmEventController#applyTmsDelivered` |
| 运费抛账 | SCM-V03 → FIN / SCM-04 | 对账确认写 `ar_ref/ap_ref/settlement_id`，失败置 `post_status=PENDING` | `ScmFreightService#confirmRecon` |
| 客户主数据 | CRM → SCM（HTTP 回源） | `fl.scm.crm-base-url` 存在时先读 CRM 客户，再回落 `scm_customer`，最后回落到运单快照 | `ScmCustomerDirectory` |
| 采购预算 | SCM → FIN（HTTP，可选） | `fl.scm.purchase.budget-check-enabled` 为真时提交占用、取消释放 | `ScmPurchaseService#commitBudget`、`ScmIntegrationClient` |

## 4. 代码与契约映射

| 层 | 路径 | 规模（基线 `3bc3683`） |
| --- | --- | --- |
| 服务实现 | `backend/domains/scm/src/main/java/com/fenglin/cloud/scm/` | 35 个 Java 文件，约 16,600 行 |
| 控制器与端点 | 同上（8 个 `*Controller`） | 180 个 `@GetMapping/@PostMapping/@PutMapping/@PatchMapping` |
| 数据库迁移 | `backend/domains/scm/src/main/resources/db/migration/V1–V11` | 11 个脚本，65 张表（含 2 张平台表） |
| 行级安全 | `backend/domains/scm/src/main/resources/db/postgresql/V100–V103` | 4 个脚本，覆盖全部业务表 |
| 后端测试 | `backend/domains/scm/src/test/java/com/fenglin/cloud/scm/` | 21 个测试类，58 个 `@Test` |
| 前端 | `frontend/apps/scm-app/` | 41 个 `.vue`（5 个模块容器 + 31 个视图 + 5 个通用组件）+ 10 个测试文件 |
| 契约 | `ecosystem/contracts/openapi/scm.yaml` | 92 个路径、4,630 行、`version 0.3.0` |
| TMS 契约 | `docs/vertical-prd/contracts/logistics.openapi.yaml` | 58 个路径 |
| 设计与架构依据 | `docs/vertical-prd/03-logistics/`、`docs/architecture/` | 5 篇 TMS PRD + 8 篇架构文档 |

## 5. 文档索引

| # | 文档 | 主要读者 | 内容要点 |
| --- | --- | --- | --- |
| 00 | [00-README.md](00-README.md) | 全员 | 定位、能力矩阵、集成、索引、边界 |
| 01 | [01-需求规格说明书.md](01-需求规格说明书.md) | 产品/研发/测试 | 范围、角色、FR/NFR 编号、验收标准、追踪矩阵 |
| 02 | [02-功能与工作流设计.md](02-功能与工作流设计.md) | 研发/测试/实施 | 五条主链的状态机、时序、事件、异常分支 |
| 03 | [03-数据库设计.md](03-数据库设计.md) | 研发/DBA | 65 张表、ER 图、索引、RLS、成本口径、迁移 |
| 04 | [04-接口文档.md](04-接口文档.md) | 前端/集成方 | 180 端点清单、48 个 FL23 错误码、内部接口、事件 |
| 05 | [05-UIUX设计.md](05-UIUX设计.md) | 设计/前端 | 信息架构、页面清单、状态字典差异、空态与权限态 |
| 06 | [06-测试用例.md](06-测试用例.md) | 测试 | 分层策略、用例表、追溯、缺陷清单 |
| 07 | [07-性能测试报告.md](07-性能测试报告.md) | 研发/运维/售前 | 实测数据、SLO 对照、瓶颈、MRP 687ms 未达标 |
| 08 | [08-安全评估报告.md](08-安全评估报告.md) | 安全/合规 | 认证授权、RLS、审计、数据范围、风险与整改 |
| 09 | [09-部署运维手册.md](09-部署运维手册.md) | 运维/实施 | 构建、配置、迁移、启停、巡检、故障处置 |
| 10 | [10-用户操作手册.md](10-用户操作手册.md) | 采购/仓库/调度/承运商 | 分角色逐步操作与错误处理 |
| 11 | [11-系统管理员手册.md](11-系统管理员手册.md) | 系统管理员 | 权限授予、主数据初始化、参数、审计、修复 |
| 12 | [12-交付与验收清单.md](12-交付与验收清单.md) | 甲乙双方 | 交付物、验收项、结果、承诺边界、签字 |

## 6. 事实来源与标注约定

| 标注 | 含义 |
| --- | --- |
| 【实现】 | 代码/迁移/契约中可直接验证的能力 |
| 【部分实现】 | 主链可用但存在字段、权限或边界缺口，正文写明缺口位置 |
| 【未实现】 | 仓库内无对应实现，仅有规划或文档描述 |
| 【域外】 | 由其它业务域承担，本域只做引用或内部接口对接 |

事实来源优先级：**代码 > 数据库迁移 > OpenAPI 契约 > `docs/vertical-prd` PRD > `docs/architecture` 架构文档 > 历史集成报告**。当四者冲突时，以代码为准，并在正文标注差异（例如前后端状态字典差异见 [05-UIUX设计.md](05-UIUX设计.md) §4）。

## 7. 交付边界与已知限制

以下事项在基线中**未实现**，售前与验收不得承诺：

| # | 事项 | 现状 | 影响 |
| --- | --- | --- | --- |
| 1 | 销售订单实体 | 【域外】SCM 无销售订单表与接口；仅通过内部接口接收 CRM 的预留/出库/退货/释放 | 「订单到发货」在 SCM 侧是库存动作，不含订单管理 |
| 2 | BOM 展开式 MRP | 【域外】MRP 运算在 MOM（`POST /api/mom/mrp/runs`）；SCM-05 是需求预测与补货（MRP-lite） | 生产排程、计划订单转工单不在 SCM |
| 3 | GPS 硬件接入 / JT808 连接器 | 【未实现】仅提供遥测入站接口（`source=JT808/DRIVER_APP/MANUAL`），无协议解析与连接器进程 | 轨迹依赖设备或司机端按契约上报 |
| 4 | VRP 全局最优调度 | 【部分实现】`optimize` 为「约束过滤 + 贪心评分 + Top3（600 分制）」，允许人工覆盖 | 不做多目标全局最优，跨区多车路径需人工决策 |
| 5 | 开放 API 生态 | 【未实现】无对外开放网关、OAuth 客户端管理、配额计费；仅有 OpenAPI 契约文件 | 第三方对接需走网关既有能力或定制 |
| 6 | WMS 波次/拣选路径/库位策略 | 【未实现】库位仅作为库存维度，无上架/拣选策略 | 高频拣选场景需人工或外部 WMS |
| 7 | 多式联运、报关、危险品资质 | 【未实现】仅保留 `transport_mode` 字段与承运类型枚举 | 跨境/危险品不适用 |
| 8 | 承运商自助门户 | 【未实现】对账依赖内部录入对方账单金额 | 承运商侧无独立登录入口 |
| 9 | 运费差异独立「申诉」动作 | 【部分实现】差异通过 `reconcile` 记录申报额，无独立 `DISPUTED` 动作端点 | 申诉流程需线下补充 |
| 10 | 前端 `scm:logistics:claim` 权限点 | 【部分实现】前端定义该权限，后端赔付接口实际校验 `scm:logistics:settle` | 授权时需同时授予 settle，见 [08-安全评估报告.md](08-安全评估报告.md) §7 |

## 8. 阅读路径

| 角色 | 建议顺序 |
| --- | --- |
| 产品/售前 | 00 → 01 → 02 → 12 |
| 后端研发 | 03 → 02 → 04 → 09 |
| 前端研发 | 04 → 05 → 02 |
| 测试 | 01 §5 追踪矩阵 → 02 → 06 → 07 |
| 实施/运维 | 09 → 11 → 10 |
| 安全/合规 | 08 → 03 §6 → 04 §3 |

## 9. 变更记录

| 版本 | 日期 | 变更人 | 变更内容 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 业务域产品经理 | 首版：基于 `main@3bc3683` 输出 13 份文档；建立能力矩阵、状态机、错误码与表清单；如实记录 MRP 687ms 未达标与 10 项未实现/部分实现边界 |
