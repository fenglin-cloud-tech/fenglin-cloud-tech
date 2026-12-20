# 离散制造行业套件 · 端到端演示流程

演示租户：`tnt_demo`（丰麟云创示范集团）；所有单号与页面均来自仓库已实现单元，可直接在本地运行环境复现。
每条流程给出：参与角色、单据链、跨域联动事件、页面路径、验收断言、已知限制。

## 流程 1：销售订单到交付（计划→排程→工单→派工→报工→质量→追溯）

- 参与角色：SALES_MANAGER（销售总监）、PRODUCTION_PLANNER（生产计划员）、WORKSHOP_SUPERVISOR（车间主任）、OPERATOR（操作工）、QUALITY_INSPECTOR（质检员）
- 适用场景：按库存生产（MTS）的月度补库与插单

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 销售订单确认（可选前置） | `SO-2026-0055` 确认，履约看板出现待发货 | `/apps/crm?tab=order&sub=orders` |
| 2 | 新建并确认 MPS | `MPS-2026-0002`，物料 `FG-CTRL-CAB`，数量 10 台 | `/apps/mom?tab=planning&sub=mps` |
| 3 | 执行 MRP | 生成毛/净需求与计划订单，`RM-STEEL-01`、`SF-CTRL-MOD` 逐层展开 | `/apps/mom?tab=planning&sub=mrp` |
| 4 | 查看产能负荷 | 3 个工作中心 × 2 周矩阵，总装线为瓶颈 | `/apps/mom?tab=planning&sub=capacity` |
| 5 | APS 排程 | `APS-2026-0001`，3 个工作中心 5 项任务 | `/apps/mom?tab=planning&sub=aps` |
| 6 | 工单下达 | `WO-2026-0001` 状态「已下达」 | `/apps/mom?tab=planning&sub=orders` |
| 7 | 派工 | `DSP-2026-0001`，工位 `wst_demo_cut_01`，操作工 `u_demo_operator` | `/apps/mom?tab=execution&sub=dispatch` |
| 8 | 报工 | `RPT-2026-0001`：良品 18 / 不良 2 / 190 分钟；派工单转 `COMPLETED` | `/apps/mom?tab=execution&sub=report` |
| 9 | 发起 NCR | `NCR-2026-0001`，批次 `FG-CTRL-CAB-B20261218`，严重度 `MAJOR` | `/apps/mom?tab=quality&sub=ncr` |
| 10 | 批次追溯 | 批次链路含 `PRODUCE/INSPECT` 事件，关联检验 `QC-2026-0002 FAIL` | `/apps/mom?tab=quality&sub=trace` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 订单与履约 | MOM 计划 | `fl.crm.order.confirmed.v1` | 订单确认后可作为 MPS 需求来源 |
| MOM 计划 | MOM 执行 | `fl.mom.workorder.released.v1` | 工单下达后可派工 |
| MOM 执行 | MOM 质量 | `fl.mom.production.reported.v1` | 报工不良触发检验/NCR |
| MOM 质量 | MOM 执行 | `fl.mom.quality.ncr.v1` | NCR 回写批次与工单状态 |

验收断言：
- `WO-2026-0001` 状态为「已下达」，其派工单 `DSP-2026-0001` 存在且已完工。
- `RPT-2026-0001` 良品 18 + 不良 2 = 20，工时 190 分钟。
- `NCR-2026-0001` 关联批次可追溯出至少 2 个工序事件。

已知限制：报工不良不会自动锁定批次入库，需人工在 NCR 处置后放行（见 differences.md 第 4 节）。

## 流程 2：采购到付款（请购→询价→订单→收货→入库→应付→付款）

- 参与角色：PROCUREMENT_MANAGER（采购经理）、WAREHOUSE_KEEPER（仓库管理员）、FINANCE_ACCOUNTANT（会计）、FINANCE_MANAGER（财务经理）
- 适用场景：原料月度补库与账期结算

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 提交请购 | `PR-202612-0001`，钢板与型材补库，金额 4,240.00 | `/apps/scm?tab=purchase&sub=requisitions` |
| 2 | 审批请购 | 状态 `APPROVED` | `/apps/scm?tab=purchase&sub=requisitions` |
| 3 | 询价比价 | `RFQ-202612-0001`，两家比价后选定 `SUP-2026-0001` 华东精工 | `/apps/scm?tab=purchase&sub=rfq` |
| 4 | 下达采购订单 | `PO-202612-0001`，含税金额按订单行汇总 | `/apps/scm?tab=purchase&sub=orders` |
| 5 | 收货确认 | `GR-202612-0001`，数量 2,930.00，状态 `CONFIRMED` | `/apps/scm?tab=purchase&sub=receipts` |
| 6 | 库存过账 | `scm_stock` 增加对应批次，移动加权平均成本更新 | `/apps/scm?tab=inventory&sub=movements` |
| 7 | 登记采购发票 | 应付发票登记，形成账龄 | `/apps/fin?tab=ap&psec=invoices` |
| 8 | 付款核销 | 付款单核销，余额转入已付 | `/apps/fin?tab=ap&psec=payments` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| SCM 采购 | SCM 库存 | 收货确认 | 同域库存过账 |
| SCM 收货 | FIN 应付 | `fl.scm.goods.receipt.v1` | 收货事实驱动应付发票登记 |
| FIN 应付 | FIN 总账 | `fl.fin.ap.payment.completed.v1` | 付款完成生成凭证 |
| FIN 应付 | FIN 资金 | `POST /api/fin/treasury/instructions` | 付款指令进入银企支付 |

验收断言：
- `PR-202612-0001` 状态 `APPROVED`，`RFQ-202612-0001` 已授予 `sup_demo_001`。
- 收货后 `scm_stock` 对应仓库物料数量增加且 `avg_cost` 变化。
- 应付发票与付款核销后账龄页面未付金额下降。

已知限制：收货与 IQC 待检为两步人工操作，系统不自动冻结来料库存。

## 流程 3：来料不合格到供应商改进（IQC→NCR→8D→供应商绩效）

- 参与角色：QUALITY_INSPECTOR（检验员）、QUALITY_MANAGER（质量经理）、PROCUREMENT_MANAGER（采购经理）
- 适用场景：关键原料批次不良，需要 8D 与供应商扣款/退货

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 创建 IQC 检验 | 检验单 `QC-2026-0002`，物料 `RM-STEEL-01`，批次 `RM-STEEL-01-B20261212` | `/apps/mom?tab=quality&sub=inspection` |
| 2 | 判定不合格 | 检验项缺陷数 > 0，整体 `FAIL` | 同上 |
| 3 | 发起 NCR | `NCR-2026-0001`，缺陷类型与数量落库 | `/apps/mom?tab=quality&sub=ncr` |
| 4 | 建立 8D | 8D 报告 D1-D8 填写，结案后 NCR 可关闭 | `/apps/mom?tab=quality&sub=ncr` |
| 5 | 处置与退货 | 在 SCM 收货单发起退货（`scm_goods_receipt.type=RETURN`） | `/apps/scm?tab=purchase&sub=receipts` |
| 6 | 供应商绩效 | 录入本期质量评分，更新评级 | `/apps/scm?tab=supplier&sub=performance` |
| 7 | 合同索赔（可选） | 依合同条款发起索赔，法务台账登记 | `/apps/grc` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| MOM 质量 | MOM 执行 | `fl.mom.quality.ncr.v1` | NCR 影响工单与批次 |
| SCM 收货 | MOM 质量 | 人工触发 IQC | 待检批次进入检验 |
| MOM 质量 | SCM 供应商 | 人工录入评分 | 质量结果影响供应商评级（未自动计算，G-05） |

验收断言：
- `QC-2026-0002` 结果为 `FAIL`，存在至少 1 个不合格检验项。
- `NCR-2026-0001` 可关联 8D 报告并完成关闭。
- 供应商 `SUP-2026-0001` 当期质量评分被更新。

已知限制：质量评分需人工录入，系统未按检验结果自动计算供应商质量分（G-05）。

## 流程 4：设备点检到 OEE（点检→维修→停机→OEE→备件领用）

- 参与角色：MAINTENANCE_TECHNICIAN（维修技师）、EQUIPMENT_ENGINEER（设备工程师）、WAREHOUSE_KEEPER（仓库管理员）
- 适用场景：关键设备故障停机与备件消耗分析

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 执行点检任务 | 点检任务完成，记录消耗工时 | `/apps/mom?tab=equipment&sub=maintenance` |
| 2 | 发起维修工单 | 维修工单记录故障描述、优先级与指派 | `/apps/mom?tab=equipment&sub=repair` |
| 3 | 领用备件 | 备件领用单关联 SCM 物料与仓库，扣减库存 | `/apps/mom?tab=equipment&sub=spare` |
| 4 | 登记停机 | 停机记录选择类型与原因码，起止时间落库 | `/apps/mom?tab=equipment&sub=downtime` |
| 5 | 查看 OEE | 可用率/性能/质量与综合 OEE | `/apps/mom?tab=equipment&sub=downtime` |
| 6 | 资产核对 | 设备关联的 EAM 资产卡片可查看原值与折旧 | `/apps/eam` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| MOM 设备 | SCM 库存 | `POST /api/mom/spare-parts/issues` | 备件领用扣减库存 |
| MOM 设备 | EAM 资产 | `mom_equipment.eam_asset_id` | 设备与资产卡片关联 |
| MOM 设备 | BI | `fl.mom.equipment.downtime.v1` | 停机事件可用于 OEE 与异常分析 |

验收断言：
- 维修工单完成后停机分钟数 > 0，OEE 可用率下降。
- 备件领用后 `scm_stock` 对应物料数量减少。
- 设备台账可反查 EAM 资产编号。

已知限制：OEE 依赖人工停机记录，未接设备实时采集（G-03）。

## 流程 5：招聘入职到算薪（招聘→入职→考勤→算薪→工资凭证）

- 参与角色：HR_ADMIN（人事专员）、EMPLOYEE（员工）、FINANCE_ACCOUNTANT（会计）
- 适用场景：月度新增人员与工资发放

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 招聘需求与 Offer | 需求开启，候选人转「待入职」 | `/apps/hcm?tab=recruit&rsec=requisitions` |
| 2 | 候选人转员工 | 生成员工档案与工号，状态 `PROBATION` | `/apps/hcm?tab=recruit&rsec=pipeline` |
| 3 | 排班与打卡 | 班次排班生效，员工打卡产生考勤记录 | `/apps/hcm?tab=attendance&att=admin` |
| 4 | 月度考勤汇总 | 汇总关闭，异常与请假计入 | `/apps/hcm?tab=attendance&att=admin` |
| 5 | 算薪 | 批次 `PAY-202612-001` 试算→提交→审批→锁定 | `/apps/pay` |
| 6 | 工资条与代发 | 工资条发放，银行代发文件生成 | `/apps/pay` |
| 7 | 工资凭证 | 审批通过生成工资凭证入总账 | `/apps/fin` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| HCM 招聘 | HCM 组织人事 | `fl.hcm.offer.accepted.v1` | Offer 接受后建员工档案 |
| HCM 考勤 | PAY 薪酬 | `fl.hcm.attendance.monthly_closed.v1` | 月度汇总驱动考勤扣减 |
| PAY 薪酬 | FIN 总账 | `fl.pay.payroll.approved.v1` | 算薪审批生成工资凭证 |
| PAY 薪酬 | FIN 资金 | `fl.pay.payslip.issued.v1` | 工资条发放后可发起代发 |

验收断言：
- 新员工档案状态为 `PROBATION` 且可在花名册检索。
- `PAY-202612-001` 状态经 `DRAFT→PENDING_APPROVAL→APPROVED→LOCKED`。
- 工资凭证金额与批次实发合计一致。

已知限制：工资代发文件为生成动作，不包含银行回执回写。
