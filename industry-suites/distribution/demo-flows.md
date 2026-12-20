# 商贸分销行业套件 · 端到端演示流程

演示租户：`tnt_demo`。单号前缀与页面均来自仓库已实现单元；经销商与商品取自本套件 `master-data/`（`DLR-DST-0001`、`SKU-DST-0001`）。
每条流程给出：参与角色、单据链、跨域联动事件、页面路径、验收断言、已知限制。

## 流程 1：经销商准入到渠道首单（准入→价格政策→渠道订单→发货签收→开票回款）

- 参与角色：SALES_MANAGER（渠道经理）、SALES_REP（经销商跟单员）、WAREHOUSE_KEEPER（仓储主管）、FINANCE_ACCOUNTANT（总账会计）
- 场景：新增区域经销商并完成首单履约与回款

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 经销商准入申请 | `DLR-DST-0005` 优选电商，等级 C，信用额度 300000，状态 `PENDING` | `/apps/crm?tab=channel&sub=dealers` |
| 2 | 准入审批 | 状态 `APPROVED`，记录审批人与时间 | `/apps/crm?tab=channel&sub=dealers` |
| 3 | 维护渠道政策与价格 | 按等级 C 绑定政策价与最小起订量 | `/apps/crm?tab=channel&sub=policies` |
| 4 | 渠道订单转内部订单 | 通道订单落 `crm_channel_order`，按政策价计价后转 `SO-2026-0056` | `/apps/crm?tab=channel&sub=orders` |
| 5 | 订单确认与库存分配 | 订单状态 `CONFIRMED`，占用区域仓库存 | `/apps/crm?tab=order&sub=orders` |
| 6 | 发货与签收 | 发货单出库，`scm_stock` 减少，签收后订单 `SHIPPED` | `/apps/crm?tab=order&sub=shipments` |
| 7 | 开票与收款核销 | 应收发票开具，收款核销后账龄清零 | `/apps/fin?tab=ar&asec=invoices` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 渠道 | CRM 订单 | `POST /api/crm/orders` | 渠道订单转内部订单并按政策价计价 |
| CRM 订单 | SCM 库存 | `POST /api/scm/stock/reservations` | 订单确认占用库存 |
| CRM 订单 | FIN 应收 | `fl.crm.order.shipped.v1` | 发货签收后进入开票与应收 |
| SCM 发货 | SCM 物流 | `fl.scm.shipment.delivered.v1` | 签收事实供运费结算与履约分析 |

验收断言：
- `DLR-DST-0005` 状态由 `PENDING` 变为 `APPROVED`，信用额度可查。
- 渠道订单经政策价计价后生成的订单金额与手工核算一致。
- 发货后 `scm_stock` 对应仓库 SKU 数量减少，订单状态为 `SHIPPED`。
- 收款核销后该客户账龄页未付金额下降。

已知限制：无经销商门户，渠道订单只能由内部代录（G-09）；无拆单与多仓履约，跨仓订单需人工拆成多张（G-10）。

## 流程 2：返利规则到返利结算（规则→周期→结算→冲减应收）

- 参与角色：SALES_MANAGER（渠道经理）、FINANCE_ACCOUNTANT（返利结算会计）、FINANCE_MANAGER（财务经理）
- 场景：季度销量返利按政策结算并冲减经销商应收

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 维护返利规则 | 按等级与销量档位设置返利规则（`crm_channel_rebate_rule`） | `/apps/crm?tab=channel&sub=policies` |
| 2 | 汇总周期销量 | 按结算周期统计经销商渠道订单销量 | `/apps/crm?tab=channel&sub=rebates` |
| 3 | 生成返利结算单 | 结算记录落 `crm_channel_rebate_settlement`，金额人工确认 | `/apps/crm?tab=channel&sub=rebates` |
| 4 | 结算审批 | 结算状态由待确认转已结算 | `/apps/crm?tab=channel&sub=rebates` |
| 5 | 冲减应收 | 返利金额冲减该经销商应收或转下期抵扣 | `/apps/fin?tab=ar&asec=invoices` |
| 6 | 返利台账核对 | 按经销商与周期核对已结算金额 | `/apps/bi?tab=analysis` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 渠道 | FIN 应收 | `fl.crm.channel.rebate.settled.v1` | 返利结算事实冲减经销商应收 |
| CRM 渠道 | BI | 结算记录 | 返利金额进入渠道费用分析 |

验收断言：
- 返利结算单金额与规则档位、周期销量三者可核算（当前需人工核算）。
- 结算完成后该经销商应收余额按返利金额下降。
- 返利台账中同一经销商同一周期只允许一条已结算记录。

已知限制：仓库无返利计算引擎，档位与金额均需人工计算录入（G-01）；返利不自动开红字发票（G-11）。

## 流程 3：区域仓补货到门店（预测→补货建议→采购→收货→调拨→缺货关闭）

- 参与角色：PROCUREMENT_MANAGER（商品采购）、WAREHOUSE_KEEPER（区域仓管）、LOGISTICS（物流调度员）
- 场景：旺季前区域仓补货并向城市前置仓调拨

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 运行需求预测 | 预测批次生成，逐 SKU `forecast_qty` 与准确率 | `/apps/scm?tab=replenishment&sub=forecast` |
| 2 | 维护安全库存策略 | 服务水平、提前期、再订货点 | `/apps/scm?tab=replenishment&sub=policy` |
| 3 | 生成补货建议 | 建议类型为采购或调拨，含数量与优先级 | `/apps/scm?tab=replenishment&sub=suggestions` |
| 4 | 建议转采购订单 | `PR-202612-0002` → `PO-202612-0002` | `/apps/scm?tab=purchase&sub=orders` |
| 5 | 收货入库 | `GR-202612-0002`，中心仓库存增加，移动加权成本更新 | `/apps/scm?tab=purchase&sub=receipts` |
| 6 | 调拨到区域仓 | 调拨单出库→在途→入库，区域仓库存增加 | `/apps/scm?tab=inventory&sub=transfers` |
| 7 | 运输执行与运费结算 | 运输计划配载，签收后生成运费结算单 | `/apps/scm?tab=logistics&sub=settlements` |
| 8 | 关闭缺料预警 | 补货到货后关闭 `scm_shortage_alert` | `/apps/scm?tab=replenishment&sub=shortage` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| 补货建议 | 采购 | `fl.scm.replenishment.suggested.v1` | 建议生成后可转采购 |
| 采购收货 | 应付 | `fl.scm.goods.receipt.v1` | 收货确认形成应付登记依据 |
| 采购到货 | 运输 | `POST /api/scm/transport/plans` | 到货与分销发货共用运输计划 |
| 库存 | 预警 | `fl.scm.stock.low.v1` | 低于安全库存触发预警 |

验收断言：
- 预测批次 `avg_accuracy` 有值，行级 `accuracy_rate` 可回算。
- 补货建议执行后目标仓库存数量增加，缺料预警状态不再为 `OPEN`。
- 运费结算单金额与运单计费重量一致（按现有结算模型）。

已知限制：渠道上报库存不参与补货计算（G-03）；无订单拆分与跨仓智能分配，调拨需人工判断（G-10）。

## 流程 4：信用额度与应收催收（授信→超额拦截→账龄→催收→合同/法务）

- 参与角色：FINANCE_MANAGER（信用与应收负责人）、FINANCE_ACCOUNTANT（总账会计）、GRC（合同与法务专员）、SALES_REP（经销商跟单员）
- 场景：经销商超信用额度下单与逾期账款催收

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 维护信用额度 | 客户 360 与应收侧分别维护信用额度 | `/apps/crm?tab=account&sub=list`、`/apps/fin?tab=ar` |
| 2 | 下单与超额判断 | 销售订单提交时按现有规则校验应收账款余额 | `/apps/crm?tab=order&sub=orders` |
| 3 | 账龄分析 | 按 30/60/90/90+ 天区间输出未收金额 | `/apps/fin?tab=ar&asec=aging` |
| 4 | 催收登记 | 发起催收记录（`fin_ar_dunning`），记录沟通与承诺回款日 | `/apps/fin?tab=ar&asec=dunning` |
| 5 | 合同履约核对 | 核对经销合同账期与返利条款 | `/apps/grc` |
| 6 | 逾期升级法务 | 逾期超阈值转法务案件登记 | `/apps/grc?tab=legal&sub=cases` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 订单 | FIN 应收 | `fl.crm.order.shipped.v1` | 发货后形成应收，进入账龄 |
| FIN 应收 | FIN 总账 | `fl.fin.ar.receipt.registered.v1` | 收款登记生成凭证 |
| FIN 应收 | GRC 合同 | 人工核对 | 账期与返利条款以合同为准 |
| GRC 合同 | FIN 应收 | `fl.grc.contract.renewal.due.v1` | 合同到期提醒触发账期重签 |

验收断言：
- 账龄页输出该经销商 30/60/90/90+ 四档金额，合计等于未收余额。
- 催收记录存在且承诺回款日非空。
- 转法务后可在 GRC 法务台账检索到对应案件。

已知限制：信用额度在 CRM 渠道与 FIN 应收两处分别维护、未打通，超额拦截依赖订单侧人工判断（见 differences.md 第 3 节与 gaps.md G-04）。
