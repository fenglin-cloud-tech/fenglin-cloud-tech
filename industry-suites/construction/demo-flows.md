# 建筑工程行业套件 · 端到端演示流程

演示租户：`tnt_demo`。页面与接口均来自现有 PM/SCM/GRC/FIN 单元。

## 流程 1：项目立项到基线（PM）

- 参与角色：PROJECT_MANAGER（项目经理）、PROJECT_MEMBER（施工员/资料员）、TENANT_ADMIN（企业管理员）
- 场景：新项目中标后立项、编计划、批预算

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 新建项目 | `PRJ-2026-0001`，填写合同额、预算额、项目经理与工期 | `/apps/pm?tab=project&sub=list` |
| 2 | 提交立项审批 | 状态 `DRAFT→SUBMITTED`，进入工作台待办 | `/apps/pm?tab=project&sub=list` |
| 3 | 审批通过 | 状态 `APPROVED`，发布 `fl.pm.project.approved.v1` | `/apps/pm?tab=project&sub=list` |
| 4 | 维护项目章程 | 背景、目标、范围、交付物、成功标准 | `/apps/pm?tab=project&sub=charter` |
| 5 | 建立 WBS 与任务 | 任务树、责任人、计划起止与工时估算 | `/apps/pm?tab=project&sub=wbs` |
| 6 | 维护里程碑与依赖 | 里程碑权重与收入金额 | `/apps/pm?tab=project&sub=schedule` |
| 7 | 建立并审批基线 | 基线记录总工时、总成本，审批后冻结 | `/apps/pm?tab=project&sub=baseline` |

跨域联动：立项通过后可归集成本与收入；基线审批不自动生成预算，预算需在 FIN/PM 预算中维护。

验收断言：
- 项目状态 `APPROVED` 且可在项目台账检索。
- WBS 至少 2 层，里程碑含计划日期与权重。
- 基线状态为已批准，总工时/总成本非空。

已知限制：无进度计划与横道图计算（关键路径），甘特仅展示计划区间。

## 流程 2：材料采购到项目成本（SCM→PM→FIN）

- 参与角色：PROCUREMENT_MANAGER（物资经理）、WAREHOUSE_KEEPER（材料员）、PROJECT_MEMBER（项目会计）
- 场景：项目部材料采购、入库、领用与成本归集

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 项目请购 | `PR-202612-0001`，填写项目与需求日期 | `/apps/scm?tab=purchase&sub=requisitions` |
| 2 | 审批与询价 | 请购通过，`RFQ-202612-0001` 比价选定供应商 | `/apps/scm?tab=purchase&sub=rfq` |
| 3 | 采购订单 | `PO-202612-0001`，明确交货地点为项目部 | `/apps/scm?tab=purchase&sub=orders` |
| 4 | 现场收货 | `GR-202612-0001`，入项目现场库 | `/apps/scm?tab=purchase&sub=receipts` |
| 5 | 材料领用 | 出库到项目，形成领料记录 | `/apps/scm?tab=inventory&sub=movements` |
| 6 | 项目成本归集 | 采购类成本写入 `pm_cost_entry` | `/apps/pm?tab=finance&sub=cost` |
| 7 | 应付与付款 | 发票登记、付款核销 | `/apps/fin?tab=ap&psec=invoices` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| SCM 收货 | PM 成本 | `fl.scm.goods.receipt.v1` | 收货事实形成项目采购成本 |
| PM 成本 | FIN 总账 | `fl.pm.cost.posted.v1` | 成本入账 |
| FIN 应付 | FIN 资金 | `fl.fin.ap.payment.completed.v1` | 付款完成 |

验收断言：
- 收货后项目现场仓库存增加。
- `pm_cost_entry` 出现 `cost_type=PURCHASE` 的记录且金额与收货一致。
- 项目损益中采购类成本同步增加。

已知限制：领料出库不强制关联项目，限额领料与超耗预警未建模（G-04）。

## 流程 3：合同签署到收款（GRC→FIN）

- 参与角色：LEGAL_COUNSEL（合同管理员）、FINANCE_ACCOUNTANT（项目会计）、FINANCE_MANAGER（财务经理）
- 场景：施工总承包合同签订、履约与收款

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 合同起草 | 基于模板生成合同，关联相对方与项目 | `/apps/grc` |
| 2 | 审批 | 状态 `PENDING_APPROVAL→APPROVED` | `/apps/grc` |
| 3 | 签署 | 状态 `SIGNED`，发布签署事件 | `/apps/grc` |
| 4 | 履约登记 | 状态 `PERFORMING`，维护里程碑与变更 | `/apps/grc` |
| 5 | 到期提醒 | 提醒列表展示 30/60/90 天到期合同 | `/apps/grc` |
| 6 | 开票与收款 | 应收发票开具、收款核销 | `/apps/fin?tab=ar&asec=invoices` |
| 7 | 归档 | 状态 `ARCHIVED`，档案同步归集 | `/apps/grc` → `/apps/oac?tab=archive` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| GRC 合同 | FIN 应收 | `fl.grc.contract.signed.v1` | 合同签署后可开票 |
| GRC 合同 | OAC 档案 | `fl.oac.archive.archived.v1`（归档动作） | 合同归档同步档案 |
| GRC 合同 | CRM 合同 | `crm_sales_contract.grc_contract_id` | 销售合同可回链 GRC |

验收断言：
- 合同状态按 `DRAFT→PENDING_APPROVAL→APPROVED→SIGNED→PERFORMING→ARCHIVED` 流转。
- 到期提醒返回合同清单与剩余天数。
- 收款核销后应收余额下降。

已知限制：电子签章为签署动作记录，不含 CA 签章对接。

## 流程 4：工时到项目损益（PM→FIN）

- 参与角色：PROJECT_MEMBER（项目成员）、PROJECT_MANAGER（项目经理）、FINANCE_ANALYST（FINANCE_VIEWER）
- 场景：月度工时填报、审批、人工成本归集与项目损益复盘

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 填报工时 | 按周填报任务工时与是否可计费 | `/apps/pm?tab=execution&sub=timesheet` |
| 2 | 提交审批 | 状态 `DRAFT→SUBMITTED` | 同上 |
| 3 | 审批工时 | 状态 `APPROVED`，人工成本按费率计算 | 同上 |
| 4 | 成本归集 | `pm_cost_entry` 生成 LABOR 成本 | `/apps/pm?tab=finance&sub=cost` |
| 5 | 收入确认 | 里程碑达成或完工百分比确认收入 | `/apps/pm?tab=finance&sub=revenue` |
| 6 | 项目损益 | 查看收入、成本结构、毛利率与预算结余 | `/apps/pm?tab=finance&sub=profit` |
| 7 | 经营分析 | 驾驶舱与自助分析查看收入与毛利率 | `/apps/bi?tab=dashboard` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| PM 工时 | PM 成本 | `fl.pm.timesheet.approved.v1` | 审批后归集人工成本 |
| PM 收入 | FIN 应收 | `fl.pm.revenue.recognized.v1` | 收入确认驱动开票 |
| PM 里程碑 | PM 收入 | `fl.pm.milestone.reached.v1` | 里程碑达成触发收入 |

验收断言：
- 工时审批后人工成本金额 = 工时 × 费率。
- 项目损益毛利率与 `(收入-总成本)/收入` 一致。
- 预算结余为预算额减总成本。

已知限制：工时利用率无汇总指标（G-06）。

## 流程 5：资金计划到付款（FIN）

- 参与角色：FINANCE_MANAGER（资金主管）、FINANCE_ACCOUNTANT（项目会计）
- 场景：月度资金计划编制与项目付款

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 维护资金计划 | 按法人主体与期间编制收付计划 | `/apps/fin?tab=treasury&tysec=plans` |
| 2 | 计划审批 | 状态审批通过 | 同上 |
| 3 | 生成付款指令 | 按应付到期生成付款指令 | `/apps/fin?tab=treasury&tysec=instructions` |
| 4 | 执行付款 | 指令执行，头寸与余额更新 | 同上 |
| 5 | 头寸查看 | 银行账户余额与资金头寸 | `/apps/fin?tab=treasury&tysec=positions` |

跨域联动：应付到期 → 付款指令 → 银企支付；项目成本与应付同源。

验收断言：
- 资金计划状态与审批记录可查。
- 付款指令执行后账户头寸减少。
- 付款与应付核销记录可对应。

已知限制：无银企直联真实回执；资金计划执行率无汇总接口（G-06）。
