# 丰麟云客户（Fenglin Cloud Customer，CRM）交付文档集总览

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-CRM-DOC-00 |
| 文档名称 | 交付文档集总览（README） |
| 产品单元 | 丰麟云客户 CRM（客户与商机域 + 销售订单域 + 零售 POS 扩展域） |
| 所属产品 | 丰麟云枢（Fenglin Cloud Hub）业务域产品矩阵 |
| 文档版本 | V1.0 |
| 基线仓库 | `fenglin-cloud-tech` |
| 基线分支 / 提交 | `main` / `3bc3683` |
| 服务代码 | `backend/domains/crm`（服务名 `fl-biz-crm`，端口 `8095`） |
| 前端代码 | `frontend/apps/crm-app`、`frontend/apps/pos` |
| 契约文件 | `ecosystem/contracts/openapi/crm.yaml`、`ecosystem/contracts/openapi/crm-retail.yaml` |
| 编写角色 | 业务域产品经理 |
| 评审角色 | 产品规划师、平台架构师、研发负责人、质量负责人、安全负责人 |
| 编写日期 | 2026-12-22 |
| 文档状态 | 待评审（Review Pending） |
| 适用范围 | 中大型企业客户经营与零售门店一体化场景；公有云 SaaS 与私有化混合部署均适用 |

---

## 目录

- [1. 文档集定位](#1-文档集定位)
- [2. 交付物清单与阅读路径](#2-交付物清单与阅读路径)
- [3. 事实来源与取证方法](#3-事实来源与取证方法)
- [4. 产品单元边界速览](#4-产品单元边界速览)
- [5. 能力实现状态分级定义](#5-能力实现状态分级定义)
- [6. 未实现能力与已知差异总表](#6-未实现能力与已知差异总表)
- [7. 文档编写约定](#7-文档编写约定)
- [8. 术语与缩写表](#8-术语与缩写表)
- [9. 版本基线与变更控制](#9-版本基线与变更控制)
- [变更记录](#变更记录)

---

## 1. 文档集定位

本交付文档集针对丰麟云枢业务域产品「丰麟云客户（CRM）」的**已落地实现**编写，覆盖从客户主数据、线索商机、报价合同、销售订单履约，到零售门店 POS 收银、促销定价、全渠道订单拆单履约、渠道库存对账的完整链路。

文档集遵循三条硬约束：

1. **只写真实能力。** 所有功能描述、接口路径、字段、错误码、状态机迁移均可在基线提交 `3bc3683` 的代码、迁移脚本或 OpenAPI 契约中定位到出处；无出处的能力一律不写。
2. **未实现项显式标注。** 凡属设计预期但代码未实现、或前端演示与后端口径不一致的部分，在正文中以 `⚠ 未实现` / `⚠ 口径差异` 标记，并统一登记到第 6 章总表。
3. **可研发、可销售、可验收。** 功能边界落到"可独立开通、可独立报价、可独立验收"的粒度，交付清单（文档 12）中的每一项均有可执行的验证方法。

> 本交付文档集**不修改任何代码**，不产生提交，不推送远端。基线仓库工作区在本轮交付后保持干净。

---

## 2. 交付物清单与阅读路径

### 2.1 交付物清单

| 编号 | 文件名 | 文档名称 | 主要读者 | 核心内容 |
| --- | --- | --- | --- | --- |
| 00 | `00-README.md` | 交付文档集总览 | 全部角色 | 文档体系、事实来源、未实现项总表、术语 |
| 01 | `01-需求规格说明书.md` | 需求规格说明书 | 产品、研发、测试、售前 | 业务背景、角色、功能需求清单（FR）、非功能需求（NFR）、验收口径 |
| 02 | `02-功能与工作流设计.md` | 功能与工作流设计 | 研发、架构、测试 | 四条主流程（线索到回款、POS 开单支付退货交班、全渠道拆单履约、客户 360 聚合）、状态机、事件、幂等 |
| 03 | `03-数据库设计.md` | 数据库设计 | 研发、DBA、实施 | 表清单、字段、唯一键、索引、RLS 行级安全、迁移版本演进 |
| 04 | `04-接口文档.md` | 接口文档 | 研发、集成方、测试 | REST 接口清单、请求响应、错误码、事件信封、鉴权与权限点 |
| 05 | `05-UIUX设计.md` | UI/UX 设计 | 设计、前端、实施 | CRM 页签信息架构、POS 收银台交互、组件清单、交互状态与空态 |
| 06 | `06-测试用例.md` | 测试用例 | 测试、研发、验收 | 功能用例、状态机用例、幂等与并发用例、权限与租户隔离用例 |
| 07 | `07-性能测试报告.md` | 性能测试报告 | 架构、运维、客户 | 场景模型、压测结果、SLO 对照、瓶颈与容量结论 |
| 08 | `08-安全评估报告.md` | 安全评估报告 | 安全、架构、客户 | 支付安全、退款风控、越权防护、跨租户隔离、等保三级对照 |
| 09 | `09-部署运维手册.md` | 部署运维手册 | 运维、实施 | 部署拓扑、配置项、启停、监控告警、备份恢复、故障处置 |
| 10 | `10-用户操作手册.md` | 用户操作手册 | 销售、客服、店长、收银员 | 分角色操作步骤、常见问题 |
| 11 | `11-系统管理员手册.md` | 系统管理员手册 | 租户管理员、实施 | 门店与收银台配置、促销配置、权限分配、日结与对账管理 |
| 12 | `12-交付与验收清单.md` | 交付与验收清单 | 项目经理、客户、质量 | 交付物核对表、验收项、签署页 |

### 2.2 阅读路径

```mermaid
graph LR
    A["售前 / 产品"] --> B["01 需求规格"]
    B --> C["02 工作流设计"]
    C --> D["05 UIUX 设计"]
    C --> E["03 数据库设计"]
    C --> F["04 接口文档"]
    E --> G["06 测试用例"]
    F --> G
    G --> H["07 性能测试"]
    G --> I["08 安全评估"]
    H --> J["12 交付验收"]
    I --> J
    J --> K["09 部署运维"]
    J --> L["10 用户手册"]
    J --> M["11 管理员手册"]
```

| 场景 | 建议阅读顺序 |
| --- | --- |
| 售前方案与报价 | 00 → 01 → 02（第 1、2 章）→ 12（第 3 章交付边界） |
| 研发接手实现 | 02 → 03 → 04 → 05 |
| 测试与验收 | 01（FR 清单）→ 06 → 12 |
| 安全与合规评审 | 08 → 04（鉴权章节）→ 03（RLS 章节） |
| 上线实施 | 09 → 11 → 10 |
| 门店一线培训 | 10（第 3、4 章）→ 11（促销配置章节） |

---

## 3. 事实来源与取证方法

### 3.1 事实来源优先级

| 优先级 | 来源类型 | 具体路径 | 采信规则 |
| --- | --- | --- | --- |
| P0 | 数据库迁移脚本 | `backend/domains/crm/src/main/resources/db/migration/V1__init.sql` ~ `V10__seed_retail.sql`、`db/postgresql/V100__crm_rls.sql` ~ `V103__crm_retail_rls.sql` | 表结构、字段、唯一键以迁移为准 |
| P0 | 后端源码 | `backend/domains/crm/src/main/java/com/fenglin/cloud/crm/` | 状态机迁移、校验规则、幂等键、错误码以源码为准 |
| P0 | OpenAPI 契约 | `ecosystem/contracts/openapi/crm.yaml`、`crm-retail.yaml` | 对外接口路径、参数、响应结构以契约为准 |
| P1 | 事件 Schema | `ecosystem/contracts/events/fl.crm.*.v1.schema.json`（24 个） | 事件字段与语义以 Schema 为准 |
| P1 | 权限迁移 | `backend/platform/iam/src/main/resources/db/migration/V126__crm_retail_permissions.sql` | 权限点与角色分配以迁移为准 |
| P1 | 前端源码 | `frontend/apps/crm-app/src/`、`frontend/apps/pos/src/` | 页面结构、交互、视角权限以前端为准 |
| P2 | 既有设计文档 | `docs/design/04-接口与错误码.md`、`docs/architecture/`、`docs/industry-matrix/01-unit-industry-matrix.md`、`02-gap-module-catalog.md` | 仅作交叉印证；与 P0 冲突时以 P0 为准 |
| P2 | 性能文档 | `docs/perf/01-压测方案.md`、`03-结果与SLO对照.md`、`04-瓶颈定位与优化.md`、`05-容量模型`、`09-第二轮性能补强`、`10-P4-release 收口`、`docs/architecture/04-性能指标与SLO.md` | 性能数据引用来源 |

### 3.2 冲突处置记录

调研中发现 3 处需要以代码为准的口径修正，处置如下：

| 冲突点 | 其他来源记载 | P0 代码实证 | 采信结论 |
| --- | --- | --- | --- |
| POS 前端交付状态 | `docs/industry-matrix/02-gap-module-catalog.md` 记载"POS 前端页签待交付、离线补单未实现" | `frontend/apps/pos` 已交付 4 个模块（收银台/促销/全渠道/门店库存，61 文件）；`CrmRetailPosService` 已实现 `offline=true` + `clientOrderNo` 幂等补传 | 以代码为准：POS 前端已交付；离线能力为"幂等补传"，**无本地队列**，矩阵文档记载已过时 |
| `SALES_REP` 零售权限点数量 | 早期设计口径为 10 个权限点 | `backend/platform/iam/src/main/resources/db/migration/V126__crm_retail_permissions.sql` 实为 **9 个**，且**未包含 `crm:pos:shift`** | 以迁移为准：9 点；以 `SALES_REP` 登录的收银员无法自助开班与交班，须由 `SALES_MANAGER` 或管理员代操作。如需收银员自助交班，须新增 IAM 增量迁移补授该权限点 |
| 零售域表数量 | 早期设计口径为 22 张 | `backend/domains/crm/src/main/resources/db/migration/V9__retail_pos.sql` 实为 **23 张** `CREATE TABLE` | 以迁移为准：23 张（详见 `03-数据库设计.md`） |

> 建议由产品规划师在下一轮矩阵基线中同步修订"POS 前端待交付"条目，避免售前口径偏差；`SALES_REP` 交班权限缺口需在实施配置阶段明确责任分工。

---

## 4. 产品单元边界速览

### 4.1 单元划分

| 单元编号 | 单元名称 | 后端入口 | 前端模块 | 独立交付能力 |
| --- | --- | --- | --- | --- |
| CRM-V01 | 客户与联系人 | `CrmAccountService`、`CrmController` | `frontend/apps/crm-app` account（客户 360 / 时间线） | 客户主数据、联系人、活动轨迹、客户 360 聚合 |
| CRM-V02 | 线索与商机 | `CrmLeadService`、`CrmOpportunityService` | `frontend/apps/crm-app` lead（列表 / 看板） | 线索登记与转化、商机阶段推进与赢单/丢单、销售漏斗 |
| CRM-V03 | 报价与合同 | `CrmQuoteService`、`CrmContractService` | `frontend/apps/crm-app` quote（报价 / 合同） | 报价多版本、折扣审批、转合同、合同生命周期、GRC 联动 |
| CRM-V05 | 销售订单与履约 | `CrmOrderService`、`CrmOrderController` | `frontend/apps/crm-app` order（订单 / 履约） | 订单确认、库存分配、发货签收、退货、回款、开票 |
| CRM-V09 | 会员与营销 | `CrmMemberService`、`CrmCampaignService` | `frontend/apps/crm-app` member | 会员等级、积分台账、优惠券核销、分群、活动与 ROI |
| CRM-V10 | 售后服务 | `CrmServiceService` | `frontend/apps/crm-app` service | 服务工单、派单、服务合同、维保计划、备件、回访 |
| CRM-V11 | 渠道管理 | `CrmChannelService` | `frontend/apps/crm-app` channel | 经销商准入、渠道政策与价格、返利规则与结算、渠道订单、库存上报 |
| CRM-R01 | 零售门店与 POS | `CrmRetailPosService`、`CrmPosController` | `frontend/apps/pos` cashier | 门店/收银台主数据、班次、开单、混合支付、退款、交班、日结 |
| CRM-R02 | 促销与定价 | `CrmRetailPromotionService` | `frontend/apps/pos` promo | 促销活动与规则、优先级计算、优惠分摊、定价试算与留痕 |
| CRM-R03 | 全渠道订单与履约 | `CrmRetailOmniService`、`CrmOmniController` | `frontend/apps/pos` omni | 渠道接入、订单路由、拆单、发货/备货/自提核销 |
| CRM-R04 | 渠道库存与对账 | `CrmRetailInventoryService` | `frontend/apps/pos` stock | 门店库存台账、预留与出库、库存对账与确认 |

### 4.2 与相邻产品域的边界

| 相邻域 | 契约文件 | CRM 侧职责 | 对方职责 | 联动开关 |
| --- | --- | --- | --- | --- |
| 供应链 SCM | `ecosystem/contracts/openapi/scm.yaml` | 发起预留/出库/退货/释放请求，处理失败回滚 | 真实库存持有与仓库作业 | `fl.crm.order-inventory-sync`（默认 `false`） |
| 财务 FIN | `ecosystem/contracts/openapi/fin.yaml` | 发起开票/收款请求，接收发票与收款投影 | 总账、发票、收款核销 | `fl.crm.order-finance-sync`（默认 `false`） |
| 治理合规 GRC | `ecosystem/contracts/openapi/grc.yaml` | 合同创建、提交、签署、生效、终止 | 合同合规审查与归档 | 无独立开关，地址 `fl.crm.grc-base-url` |
| 平台 IAM | `backend/platform/iam/.../V126__crm_retail_permissions.sql` | 声明权限点，消费鉴权结果 | 身份、租户、角色、权限 | `fl.tenancy.rls.enabled`（默认 `true`） |
| 商品中心 | ⚠ 未实现（CRM-V04 未交付） | 通过 SCM 商品接口或本地库存 SKU 兜底 | 商品主数据、品类、条码 | — |
| 电商连接器 | ⚠ 未实现（PLT-V04 未交付） | 通过全渠道接入 API 被动接收订单 | 平台订单拉取与映射 | — |

---

## 5. 能力实现状态分级定义

本交付文档集统一使用以下四级状态标记，全文一致：

| 标记 | 含义 | 判定标准 |
| --- | --- | --- |
| ✅ 已实现 | 后端逻辑、接口、前端页面、自动化测试四者齐备 | 可在基线提交中同时找到 Controller、Service 分支、前端调用点、测试类 |
| ◐ 部分实现 | 后端已实现，但存在明确的能力缺口（如缺前端入口、缺某类渠道、缺批量能力） | 后端可调通，缺口在正文显式说明 |
| ⚠ 未实现 | 设计预期内但代码中无对应实现 | 无接口、无表、无前端入口 |
| ⚠ 口径差异 | 前后端对同一枚举/字段的定义不一致 | 前端 `constants.js` 与后端 `CrmSupport` / `CrmRetailSupport` 枚举字面量不同 |

---

## 6. 未实现能力与已知差异总表

> 本章为全文唯一的未实现项权威登记表。各分册正文中的 `⚠` 标记均指向本表序号。

| 序号 | 类别 | 能力项 | 状态 | 事实依据 | 影响与规避 |
| --- | --- | --- | --- | --- | --- |
| G-01 | 零售定价 | 会员价 / 会员等级折扣 | ⚠ 未实现 | `CrmRetailPromotionService` 定价链路不读取会员等级；`memberId` 仅作为入参与订单记录字段透传 | 会员权益需通过促销活动变通实现；售前不得承诺"会员自动折扣" |
| G-02 | 零售定价 | 优惠券叠加与 POS 抵扣 | ⚠ 未实现 | 券仅有独立核销接口 `POST /api/crm/coupons/{id}/redeem`，不参与 `pricing/calculate`，不抵扣 POS 订单金额 | 券用于会员运营闭环，不用于收银台结算 |
| G-03 | 全渠道 | 线上订单退货 / 全渠道退货 | ⚠ 未实现 | `CrmOmniController` 无退货端点；退货仅存在于销售订单（`/orders/returns`）与 POS 退款（`/pos/orders/{id}/refunds`） | 线上退货需走销售订单退货流程或线下 POS 退款 |
| G-04 | POS 离线 | 断网本地队列与自动补传 | ⚠ 未实现 | 前端无 IndexedDB / localStorage 队列；仅支持 `offline=true` 标记 + `clientOrderNo` 幂等，需人工重新提交 | 弱网门店需保证网络；断网期间开单须记录纸质单并事后补录 |
| G-05 | 商品主数据 | 称重商品、条码主数据、品类中心（CRM-V04） | ⚠ 未实现 | `crm-retail.yaml` 无商品接口；`frontend/apps/pos` 商品来源为 `/api/scm/products`，失败回退 `/api/crm/retail/inventory`；无条码字段主数据 | 条码仅作为 `skuCode` 手工录入/扫码枪输入；称重商品需按整件 SKU 建档 |
| G-06 | POS 交互 | 挂单取单列表持久化 | ◐ 部分实现 | 挂单即创建 `PENDING_PAYMENT` 订单，通过订单列表继续收款；无独立"挂单池"视图 | 收银员用"待支付订单"入口恢复挂单 |
| G-07 | 促销 | 组合促销、满赠、限时特价、渠道返利表达式 | ⚠ 未实现 | 促销类型枚举仅 `FULL_REDUCTION` / `PERCENT_DISCOUNT` / `THRESHOLD_DISCOUNT` 三类 | 复杂促销需拆为多条规则或线下执行 |
| G-08 | 生态 | 电商平台连接器（PLT-V04） | ⚠ 未实现 | 全渠道订单仅通过 `POST /api/crm/omni/orders` 被动接入，无平台拉单/推送适配器 | 需由集成方自行完成平台订单到 CRM 契约的映射 |
| G-09 | 前端口径 | CRM 前端字典与后端枚举不一致（9 组） | ⚠ 口径差异 | 见下表 6.1 | Mock 演示自洽；切真实接口需以后端枚举为准，前端字典需整改 |
| G-10 | 文档 | 行业矩阵记载过时 | ⚠ 待修订 | `docs/industry-matrix/02-gap-module-catalog.md` | 见第 3.2 节 |

### 6.1 前后端枚举口径差异明细（G-09）

| 序号 | 字典项 | 前端 `frontend/apps/crm-app` 取值 | 后端枚举取值 | 处置建议 |
| --- | --- | --- | --- | --- |
| 1 | 客户等级 `ACCOUNT_LEVELS` | `A/B/C/D` | `KA/A/B/C` | 前端改为 `KA/A/B/C` |
| 2 | 线索状态 `LEAD_STATUSES` | 含 `CONTACTED`、`LOST` | `NEW/QUALIFIED/CONVERTED/INVALID` | 去掉 `CONTACTED/LOST`，补 `INVALID` |
| 3 | 商机阶段 `OPPORTUNITY_STAGES` | `QUALIFY/PROPOSAL/...` | `QUALIFICATION/SOLUTION/NEGOTIATION/WON/LOST` | 前端对齐后端字面量 |
| 4 | 报价状态 `QUOTE_STATUSES` | 含 `PENDING_APPROVAL`、`CONVERTED` | `DRAFT/PENDING/APPROVED/REJECTED`；已转合同由 `convertedContractId` 表达 | 前端去掉两个伪状态 |
| 5 | 合同状态 `CONTRACT_STATUSES` | `PENDING_SIGN/ACTIVE/CLOSED` | `DRAFT/PENDING/SIGNED/PERFORMING/COMPLETED/TERMINATED` | 前端全量对齐 |
| 6 | 经销商等级 `DEALER_LEVELS` | `STRATEGIC/GOLD/SILVER/BRONZE` | `S/A/B/C` | 前端对齐或后端增映射层 |
| 7 | 返利依据 `REBATE_BASIS` | `SALES/PAYMENT/GROWTH` | `ORDER_AMOUNT/SALES_AMOUNT` | 前端对齐 |
| 8 | 服务优先级 `SERVICE_PRIORITIES` | `P1/P2/P3/P4` | `URGENT/HIGH/NORMAL/LOW` | 前端增加显示映射 |
| 9 | 服务类型 `SERVICE_TYPES` / `SERVICE_ISSUE_TYPES` | 自定义分类 | `REPAIR/INSTALL/MAINTENANCE/CONSULT/OTHER` | 统一为后端口径 |

---

## 7. 文档编写约定

| 约定项 | 规则 |
| --- | --- |
| 语言 | 简体中文；专有名词首次出现给出英文或代码标识 |
| 文档头 | 每份文档首部为「文档信息表」，字段固定 12 项：文档编号、文档名称、产品单元、所属产品、文档版本、基线仓库、基线提交、编写角色、评审角色、编写日期、文档状态、适用范围 |
| 目录 | 每份文档第 2 段为「目录」，锚点链接形式 |
| 变更记录 | 每份文档末段为「变更记录」表，字段：版本、日期、修订人、修订说明、影响章节 |
| 图表 | 流程/状态/架构用 Mermaid；结构化信息用表格；不引入外部图片依赖 |
| 路径引用 | 一律使用仓库相对路径，形如 `backend/domains/crm/src/main/java/com/fenglin/cloud/crm/CrmRetailPosService.java`，不回链到外部地址 |
| 错误码 | 统一使用 `FL1004xx` / `FL1005xx` / `FL1106xx` / `FL1107xx` 段位，与 `docs/design/04-接口与错误码.md` 一致 |
| 金额与比率 | 金额 `DECIMAL(20,2)` 单位元；折扣率 `DECIMAL(8,4)` 小数口径（`0.10` = 10%）；数量与单价 `DECIMAL(20,4)` |
| 状态标记 | 使用第 5 章四级标记，不自定义 |
| 时间口径 | 所有时间为 `Asia/Shanghai`；接口时间为 ISO-8601 带时区 |

---

## 8. 术语与缩写表

| 术语 / 缩写 | 全称 | 说明 |
| --- | --- | --- |
| 丰麟云枢 | Fenglin Cloud Hub | 企业综合管理操作系统，统一工作入口与业务域产品矩阵的承载平台 |
| CRM | Customer Relationship Management | 客户关系管理，本交付物主体 |
| POS | Point of Sale | 零售收银终端与收银业务 |
| 客户 360 | Account 360 | 单客户的聚合视图：主数据、联系人、活动、商机、报价、合同、订单、发票 |
| 线索 | Lead | 未验证的潜在客户信息，可转化为客户/商机 |
| 商机 | Opportunity | 有明确销售机会与金额的跟进对象 |
| 报价 | Quote | 面向客户的价格方案，支持多版本与折扣审批 |
| 交班 | Shift Close | 收银员结束当班，核对现金与账面 |
| 日结 | Day Close | 门店按营业日汇总收银数据并锁定 |
| 拆单 | Order Split | 全渠道订单按门店可用库存拆为多个履约单 |
| 路由 | Route | 为订单选择履约门店并锁定库存 |
| 自提核销 | Pickup Verify | 自提码校验并将履约单置为已自提 |
| 预留 | Reservation | 在门店库存上锁定数量，形成 `reserved_qty` |
| 超卖防护 | Oversell Guard | 通过条件 `UPDATE ... WHERE available >= qty` 保证并发下不超卖 |
| 幂等键 | Idempotency Key | 用于重复请求去重的业务唯一键 |
| RLS | Row Level Security | PostgreSQL 行级安全策略，按 `tenant_id` 隔离 |
| SLO | Service Level Objective | 服务等级目标 |
| Outbox | Transactional Outbox | 事务内写事件表、异步投递的可靠事件模式 |
| FR / NFR | Functional / Non-Functional Requirement | 功能需求 / 非功能需求 |

---

## 9. 版本基线与变更控制

| 项目 | 规则 |
| --- | --- |
| 基线锚定 | 全部文档锚定 `fenglin-cloud-tech` 仓库 `main` 分支提交 `3bc3683` |
| 变更触发 | 代码基线迁移、接口契约变更、权限点增减、状态机调整、未实现项交付 |
| 变更流程 | 提出变更单 → 业务域产品经理修订受影响分册 → 产品规划师校验矩阵口径 → 平台架构师校验底座口径 → 版本号 +0.1 |
| 版本号规则 | 主版本：产品单元边界或交付范围变更；次版本：能力新增/删除；修订号：文字与表格勘误 |
| 存档 | 每轮评审后归档对应提交号的文档快照，文档信息表中的"基线提交"字段必须与实际提交一致 |

---

## 变更记录

| 版本 | 日期 | 修订人 | 修订说明 | 影响章节 |
| --- | --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 业务域产品经理 | 首版创建。基于 `fenglin-cloud-tech@3bc3683` 全量取证，建立 12 份交付文档体系、能力状态分级、未实现项总表（G-01~G-10）、术语表与变更控制规则 | 全文 |
