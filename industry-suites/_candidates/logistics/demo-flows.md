# 物流运输行业套件 · 端到端演示流程

演示租户：`tnt_demo`。运输单号前缀 `TP-`（计划）、`SHP-`（运单）、`FS-`（运费结算）、`EX-`（异常）与 SCM 种子一致。

## 流程 1：客户订单到运单签收（CRM→SCM→FIN）

- 参与角色：SALES_REP（客户经理）、WAREHOUSE_KEEPER（仓管员）、FINANCE_ACCOUNTANT（结算会计）
- 场景：客户下单后安排干线运输并签收

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 客户订单确认 | 订单确认，生成发货需求 | `/apps/crm?tab=order&sub=orders` |
| 2 | 创建运输计划 | `TP-202612-0001`，线路上海→广州，选择承运商与配载明细 | `/apps/scm?tab=logistics&sub=plans` |
| 3 | 生成运单 | `SHP-202612-0001`，状态 `CREATED` | `/apps/scm?tab=logistics&sub=waybills` |
| 4 | 发车 | 登记司机与车牌，状态 `IN_TRANSIT`，写轨迹 `DEPART` | 同上 |
| 5 | 在途节点 | 登记 `TRANSIT` 节点，位置与时间可查 | 同上 |
| 6 | 签收 | 状态 `DELIVERED`，记录签收人与到达时间 | 同上 |
| 7 | 库存过账 | 按运单签收完成出库/入库 | `/apps/scm?tab=inventory&sub=movements` |
| 8 | 开票与收款 | 客户运费开票、收款核销 | `/apps/fin?tab=ar&asec=invoices` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 订单 | SCM 运输 | `fl.crm.order.shipped.v1` | 发货生成运输需求 |
| SCM 运单 | SCM 库存 | `POST /api/scm/shipments/{id}/deliver` | 签收触发库存过账 |
| SCM 运单 | FIN 应收 | `fl.scm.shipment.delivered.v1` | 签收后可开票 |

验收断言：
- 运单状态 `CREATED→IN_TRANSIT→DELIVERED`，轨迹至少 3 个节点。
- 签收后库存数量按运单方向变化。
- 应收发票金额与运单运费一致。

已知限制：无 GPS 自动轨迹，节点为人工或接口登记（G-02）。

## 流程 2：运费对账到应付结算（SCM→FIN）

- 参与角色：PROCUREMENT_MANAGER（运力采购经理）、FINANCE_ACCOUNTANT（结算会计）
- 场景：月度承运商运费对账与付款

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 发起结算 | `FS-202612-0001`，按承运商与期间归集运单 | `/apps/scm?tab=logistics&sub=freight` |
| 2 | 逐单匹配 | `matched/mismatch` 行标记，差异金额落库 | 同上 |
| 3 | 确认结算 | 状态 `CONFIRMED`，应付金额确定 | 同上 |
| 4 | 应付登记 | 承运商发票登记 | `/apps/fin?tab=ap&psec=invoices` |
| 5 | 付款核销 | 付款并核销应付 | `/apps/fin?tab=ap&psec=payments` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| 运费结算 | FIN 应付 | `运费结算确认（结算单状态流转，无独立事件）` | 结算确认形成应付 |
| FIN 应付 | FIN 资金 | `fl.fin.ap.payment.completed.v1` | 付款完成 |

验收断言：
- 结算单 `shipment_count` = 明细行数，`variance_amount` 可回算。
- 应付发票金额 = 结算单应付金额。
- 付款后应付余额下降。

已知限制：无计费引擎，运费取运单 `freight_amount` 与线路价格，复杂计费（体积重、阶梯价、附加费）不支持（G-03）。

## 流程 3：运输异常到赔付（SCM→CRM→GRC）

- 参与角色：SALES_REP（客服专员）、PROCUREMENT_MANAGER（运力经理）、LEGAL_COUNSEL（法务）
- 场景：货损异常，向承运商索赔并向客户赔付

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 登记异常 | `EX-202612-0001`，类型 `DAMAGE`，严重度与发生时间 | `/apps/scm?tab=logistics&sub=exceptions` |
| 2 | 客户工单 | 关联运单创建服务工单，SLA 计时 | `/apps/crm?tab=service&sub=requests` |
| 3 | 索赔登记 | 填写索赔金额与承运商，状态进入索赔中 | `/apps/scm?tab=logistics&sub=exceptions` |
| 4 | 赔付确认 | 记录赔付金额与关闭时间 | 同上 |
| 5 | 争议升级（可选） | 进入法务案件台账 | `/apps/grc?tab=legal` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| SCM 异常 | CRM 工单 | `crm_service_request.source_ref` | 工单回溯运单 |
| SCM 异常 | 运费结算 | 结算行 `deduction_amount` | 赔付与扣款进入对账 |
| SCM 异常 | GRC 法务 | `异常索赔动作（异常单状态流转，无独立事件）` | 争议升级法务 |

验收断言：
- 异常单状态可流转至关闭，`claim_amount` 与 `compensation_amount` 有值。
- 对应服务工单 SLA 记录存在。
- 结算单扣款金额与赔付一致。

已知限制：赔付不自动生成财务凭证。

## 流程 4：仓配补货到库存预警（SCM）

- 参与角色：WAREHOUSE_KEEPER（仓管员）、PROCUREMENT_MANAGER（采购）
- 场景：区域仓补货与缺料预警

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 运行需求预测 | 生成预测批次与准确率 | `/apps/scm?tab=replenishment&sub=forecast` |
| 2 | 维护安全库存 | 服务水平、提前期、再订货点 | `/apps/scm?tab=replenishment&sub=policy` |
| 3 | 生成补货建议 | 建议数量与建议日期 | `/apps/scm?tab=replenishment&sub=suggestions` |
| 4 | 执行建议 | 转采购订单或调拨 | 同上 |
| 5 | 收货入库 | 库存增加，成本更新 | `/apps/scm?tab=inventory&sub=movements` |
| 6 | 缺料预警 | 关闭已解决预警 | `/apps/scm?tab=replenishment&sub=shortage` |

跨域联动：建议→采购/调拨；收货→库存；库存低于安全库存→缺料预警。

验收断言：
- 预测准确率字段有值。
- 补货建议执行后目标仓库存增加。
- 缺料预警状态流转到 CLOSED。

已知限制：补货策略不含波次与拣选优化（G-05）。

## 流程 5：承运商准入到绩效评估（SCM）

- 参与角色：PROCUREMENT_MANAGER（运力采购经理）、FINANCE_MANAGER（结算主管）
- 场景：新增外协承运商并纳入月度评估

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 承运商准入 | `CAR-LOG-0001`，资质与结算周期 | `/apps/scm?tab=supplier&sub=review` |
| 2 | 线路与价格 | 维护线路、里程、时效与价格 | `/apps/scm?tab=logistics&sub=carriers` |
| 3 | 运单履约 | 运单签收与异常记录 | `/apps/scm?tab=logistics&sub=waybills` |
| 4 | 绩效评估 | 录入交付/质量/价格/服务评分与评级 | `/apps/scm?tab=supplier&sub=performance` |
| 5 | 结算与冻结 | 结算对账；不合格可冻结 | `/apps/scm?tab=logistics&sub=freight` |

验收断言：
- 承运商状态 `APPROVED`，线路价格可查。
- 绩效评分落库并影响评级。
- 冻结后不可新建运单。

已知限制：绩效评分人工录入，未按运单自动计算准时率（G-06）。
