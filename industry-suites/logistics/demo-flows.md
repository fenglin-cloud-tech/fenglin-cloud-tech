# 物流运输行业套件 · 端到端演示流程

演示租户：`tnt_demo`。流程 1–3 为本次 MVP 已交付的运输闭环；流程 4–5 为仓配与客户服务运营。
前端入口：`frontend/apps/tms` 挂载 `/apps/scm?tab=tms`，页签 `order / dispatch / tracking`；计费页 `/apps/scm?tab=freight`。

## 流程 1：接单到派车（SCM-TMS-01 → SCM-TMS-02）

- 参与角色：TMS_DISPATCHER（调度员）、FLEET_MANAGER（车队主管）
- 场景：客户订单发货触发运输需求，确认后进入调度池并完成派车

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 录入/导入运输需求 | `DRAFT` 运输订单，调用计费试算参考价 | `/apps/scm?tab=tms&tv=order` |
| 2 | 提交订单 | `SUBMITTED`，校验客户合同计费规则与时效 | 同上 |
| 3 | 确认订单 | 生成/关联 SCM-04 运输计划，订单 `CONFIRMED` | 同上 |
| 4 | 打开调度池 | 按车型/载重/体积/线路/司机资质/工时余额过滤与评分，返回 Top3 | `/apps/scm?tab=tms&tv=dispatch` |
| 5 | 确认派车 | 调度单 + 路线 + 分段，占用车辆与司机班次 | 同上 |
| 6 | 回写运单 | `PATCH /api/scm/shipments/{id}/assignment` 写车辆/司机与状态 | 自动 |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 订单 | SCM-TMS-01 | `fl.crm.order.shipped.v1` | 发货自动建运输需求 |
| SCM-TMS-01 | SCM-TMS-02 | `fl.scm.tms.order.confirmed.v1` | 订单确认进入调度池 |
| SCM-TMS-02 | SCM-04 | `PATCH /shipments/{id}/assignment` | 派车结果回写运单 |

验收断言：
- 同一车辆/同一时段 20 并发派车仅 1 单成功，其余返回冲突码，无重复占用。
- 调度耗时 ≤ 3.6 分钟/单，改派留痕。
- 运单车辆/司机快照与调度单一致。

已知限制：路径优化与车辆维保计划未交付（G-01）。

## 流程 2：出车、轨迹与签收（SCM-TMS-02 → SCM-TMS-03 → SCM-04）

- 参与角色：DRIVER（司机）、TMS_DISPATCHER、FLEET_MANAGER
- 场景：司机接单出车、设备上报轨迹、围栏与温度告警、签收回写

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 司机接单并出车 | 校验连续驾驶/日累计工时，运单发车 | `/apps/scm?tab=tms&tv=dispatch` |
| 2 | 上报定位与温度 | 轨迹点、围栏进出、偏航/停留、温度越界 | `/apps/scm?tab=tms&tv=tracking` |
| 3 | 异常处理 | 告警确认、调度干预与改派 | 同上 |
| 4 | 签收 | 复用 SCM-04 签收，节点回写运单 | `/apps/scm?tab=tms&tv=tracking` |
| 5 | 行程结账 | 汇总里程/工时/异常，`trip.completed` | `/apps/scm?tab=tms&tv=dispatch` |

验收断言：断连 2h 后补传点按原始时间落库且不重复；轨迹完整率 ≥ 95%（降级 ≥ 80%）；温控越界 10 分钟内产生告警与事件。
已知限制：电子回单影像与 POD 归档未交付（G-04）。

## 流程 3：计费与对账（SCM-TMS-04 → FIN）

- 参与角色：FREIGHT_AUDITOR（运费审核）、FINANCE_MANAGER（财务经理）、FINANCE_ACCOUNTANT（运费会计）
- 场景：签收后触发计费、客户与承运商对账、生成应收应付

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 维护计费规则 | 规则版本、生效期、阶梯与附加费 | `/apps/scm?tab=freight` |
| 2 | 触发计费 | 按规则快照生成计费单与明细 | 同上 |
| 3 | 客户/承运商对账 | 导入对方账单，逐单比对差异并登记原因 | 同上 |
| 4 | 确认对账 | 生成 FIN 应收（客户）/应付（承运商）与 SCM-04 结算行 | 同上 → `/apps/fin?tab=ar` |
| 5 | 开票与收付款 | 运费发票、收款核销、付款核销 | `/apps/fin?tab=tax` |

验收断言：计费单与客户/承运商账单差异 ≤ 1%，每笔差异可下钻到规则/费率/重量来源；规则发布有版本与操作人；历史计费单按快照重算一致。
已知限制：多式联运计费与客户自助对账未交付（G-07/G-08）。

## 流程 4：仓配一体（SCM-03 → SCM-05 → SCM-TMS-01）

- 参与角色：WAREHOUSE_KEEPER（仓管）、TMS_DISPATCHER
- 场景：中心仓入库、库存预警、补货建议、门店配送运输需求

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 采购收货入库 | 批次/库位入库 | `/apps/scm?tab=purchase&sub=receipts` |
| 2 | 库存与盘点 | 出入库、调拨、盘点差异 | `/apps/scm?tab=inventory` |
| 3 | 需求预测与补货 | 安全库存、补货建议、缺料预警 | `/apps/scm?tab=replenishment` |
| 4 | 生成配送运输需求 | 由补货/门店要货生成运输订单 | `/apps/scm?tab=tms&tv=order` |
| 5 | 运单签收过账 | 签收后库存出库/入库过账 | 自动 |

验收断言：库存与运单签收一致；补货建议可追溯到预测版本；盘点差异有处理记录。
已知限制：WMS 波次与拣选路径未交付（G-05）。

## 流程 5：客户服务与异常回溯（CRM → TMS）

- 参与角色：CRM_ACCOUNT_MANAGER（客户经理）、TMS_DISPATCHER
- 场景：客户投诉时效或货损，回溯运单轨迹与温度曲线并生成服务工单

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 创建服务工单 | 关联客户、运单号与投诉类型 | `/apps/crm?tab=service` |
| 2 | 回溯运单 | 按 `shipment_id` 查轨迹、节点与温度曲线 | `/apps/scm?tab=tms&tv=tracking` |
| 3 | 异常处理与赔付 | 运输异常、赔付金额进入应付 | `/apps/scm?tab=logistics` → `/apps/fin?tab=ap` |
| 4 | 回访与关闭 | 满意度记录，工单关闭 | `/apps/crm?tab=service` |

验收断言：投诉可回溯到具体运单与节点；赔付有审批与凭证；SLA 超时可见。
已知限制：客户自助门户与 EDI 对账未交付（G-08）。
