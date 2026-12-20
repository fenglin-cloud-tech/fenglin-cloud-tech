# 连锁零售行业套件 · 端到端演示流程

演示租户：`tnt_demo`。所有单号前缀与页面均可在仓库种子数据与前端路由中找到对应实现。

## 流程 1：会员拉新到活动 ROI（会员→客群→优惠券→活动→ROI）

- 参与角色：SALES_MANAGER（会员运营经理）、SALES_REP（门店导购主管）
- 场景：季度会员增长活动，投放满减券并复盘 ROI

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 建立会员档案 | `MB-2026-0001` 等会员，绑定等级与入会日期 | `/apps/crm?tab=member&sub=members` |
| 2 | 会员等级调整 | 依据累计积分调整等级，生成等级变更事件 | `/apps/crm?tab=member&sub=members` |
| 3 | 建立客群 | `SEG-2026-0001`，按等级与消费特征圈选 | `/apps/crm?tab=member&sub=segments` |
| 4 | 发放优惠券 | `CP-2026-0001`，绑定活动与有效期 | `/apps/crm?tab=member&sub=coupons` |
| 5 | 创建并启动活动 | `CP-2026-0001` 活动，渠道与预算落库 | `/apps/crm?tab=member&sub=campaigns` |
| 6 | 查看活动指标与 ROI | 曝光/点击/线索/转化、成本、收入与 ROI | `/apps/crm?tab=member&sub=campaigns` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| 会员 | 营销活动 | `fl.crm.member.level_changed.v1` | 等级变更可触发定向活动 |
| 营销活动 | 数据域 | `fl.crm.campaign.launched.v1` | 活动启动事实供 BI 消费 |
| 营销活动 | 订单 | `crm_campaign_metric.revenue` | 活动收入按日累计，用于 ROI |

验收断言：
- 会员档案存在且等级与积分余额可查。
- 活动 ROI 接口返回 `cost`、`revenue`、`roi` 三个非空字段。
- 优惠券核销后 `used_at` 非空且状态变为已使用。

已知限制：活动收入依赖手工或外部回传的 campaign_metric，未与销售订单自动对账（G-05）。

## 流程 2：门店补货（预测→安全库存→补货建议→调拨/采购→入库）

- 参与角色：PROCUREMENT_MANAGER（商品企划）、WAREHOUSE_KEEPER（门店库管）
- 场景：区域仓向门店仓补货，缺货 SKU 优先

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 运行需求预测 | 生成预测批次，逐物料 forecast_qty 与准确率 | `/apps/scm?tab=replenishment&sub=forecast` |
| 2 | 维护安全库存策略 | 服务水平、提前期、安全库存与再订货点 | `/apps/scm?tab=replenishment&sub=policy` |
| 3 | 生成补货建议 | 建议类型为补货或调拨，含建议数量与优先级 | `/apps/scm?tab=replenishment&sub=suggestions` |
| 4 | 接受并执行建议 | 建议转采购订单或调拨单 | `/apps/scm?tab=replenishment&sub=suggestions` |
| 5 | 门店收货入库 | 门店仓库存增加，移动加权成本更新 | `/apps/scm?tab=inventory&sub=movements` |
| 6 | 查看缺料预警 | 关闭已解决缺料，保留未解决记录 | `/apps/scm?tab=replenishment&sub=shortage` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| 补货建议 | 采购 | `fl.scm.replenishment.suggested.v1` | 建议生成后可转采购 |
| 采购收货 | 库存 | `fl.scm.goods.receipt.v1` | 收货确认后入库 |
| 库存 | 预警 | `fl.scm.stock.low.v1` | 低于安全库存触发预警 |

验收断言：
- 预测批次 `avg_accuracy` 有值，行级 `accuracy_rate` 可回算。
- 补货建议执行后目标门店仓库存数量增加。
- 缺料预警关闭后状态不再为 OPEN。

已知限制：补货建议执行率无汇总接口，需 BI 数据集（G-06）。

## 流程 3：经销商准入到返利结算（渠道）

- 参与角色：SALES_MANAGER（渠道经理）、FINANCE_ACCOUNTANT（应收会计）
- 场景：新增加盟经销商并完成季度返利结算

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 经销商准入申请 | `DL-2026-0001`，提交资质与信用额度 | `/apps/crm?tab=channel&sub=dealers` |
| 2 | 准入审批 | 状态 `APPROVED`，等级与区域生效 | `/apps/crm?tab=channel&sub=dealers` |
| 3 | 维护渠道政策 | 等级折扣、最低售价与生效区间 | `/apps/crm?tab=channel&sub=policies` |
| 4 | 渠道订单 | 渠道订单确认并生成 CRM 订单关联 | `/apps/crm?tab=channel&sub=orders` |
| 5 | 返利规则与结算 | 按订单金额与返利比例生成结算单 | `/apps/crm?tab=channel&sub=rebates` |
| 6 | 渠道库存上报 | 经销商上报在库与在途，形成渠道库存视图 | `/apps/crm?tab=channel&sub=inventory` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| 渠道订单 | 订单与履约 | `crm_channel_order.crm_order_id` | 渠道订单可关联正式销售订单 |
| 返利结算 | 财务 | `fl.crm.channel.rebate.settled.v1` | 返利结算进入应收/应付处理 |
| 渠道订单 | 库存 | `POST /api/crm/orders/{id}/allocate` | 订单确认后分配库存 |

验收断言：
- 经销商状态 `APPROVED` 且等级与信用额度可查。
- 返利结算单金额 = 订单金额 × 返利比例（四舍五入到分）。
- 渠道库存上报记录可按经销商与日期检索。

已知限制：返利结算不自动生成财务凭证，需人工在 FIN 处理。

## 流程 4：售后工单到备件核销（服务）

- 参与角色：SALES_REP（客服专员）、WAREHOUSE_KEEPER（备件库管）
- 场景：门店设备故障报修，工程师上门更换备件

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 受理服务请求 | `SR-2026-0001`，记录服务类型与优先级 | `/apps/crm?tab=service&sub=requests` |
| 2 | 派单 | 指派工程师并启动 SLA 计时 | `/apps/crm?tab=service&sub=requests` |
| 3 | 领用备件 | 备件领用关联 SCM 物料与仓库 | `/apps/crm?tab=service&sub=parts` |
| 4 | 完成与回访 | 服务记录、满意度与回访结果 | `/apps/crm?tab=service&sub=records` |
| 5 | 关闭工单 | 状态关闭，SLA 达成情况留痕 | `/apps/crm?tab=service&sub=requests` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| 服务工单 | SCM 库存 | `POST /api/crm/service-requests/{id}/parts` | 备件领用扣减库存 |
| 服务工单 | 客户 360 | `crm_service_request.account_id` | 工单回到客户时间线 |
| 服务工单 | 数据域 | `fl.crm.service.request.closed.v1` | 关闭事件供满意度与 SLA 分析 |

验收断言：
- 工单响应/解决分钟数与超时标记可查。
- 备件领用后库存数量减少。
- 关闭后满意度分值与回访记录存在。

已知限制：SLA 超时只升级标记，不自动改派。
