# 教育行业套件 · 端到端演示流程

演示租户：`tnt_demo`。以下流程均为院校管理与运营后台流程，不涉及教务、学籍与学费收费（见 gaps.md）。

## 流程 1：招生线索到校企合作合同（CRM→GRC→FIN）

- 参与角色：SALES_REP（招生顾问/校企合作专员）、SALES_MANAGER（招生办主任）、FINANCE_ACCOUNTANT（会计）
- 场景：企业培训线索转商机、签约与开票

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 登记线索 | 招生/培训线索，来源与意向课程 | `/apps/crm?tab=lead&sub=leads` |
| 2 | 线索转化 | 线索合格转客户与商机 | 同上 |
| 3 | 商机推进 | 商机阶段与预计金额 | `/apps/crm?tab=lead&sub=board` |
| 4 | 报价 | 培训方案报价与折扣审批 | `/apps/crm?tab=quote&sub=quotes` |
| 5 | 合同审批签署 | 合作协议状态 `SIGNED` | `/apps/grc` |
| 6 | 开票与收款 | 应收发票与收款核销 | `/apps/fin?tab=ar&asec=invoices` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 线索 | CRM 客户 | `fl.crm.lead.converted.v1` | 线索转客户 |
| CRM 报价 | GRC 合同 | `fl.crm.quote.approved.v1` | 报价接受生成合同 |
| GRC 合同 | FIN 应收 | `fl.grc.contract.signed.v1` | 签署后可开票 |

验收断言：
- 线索状态为已转化，客户与商机可查。
- 合同金额与报价一致，状态 `SIGNED`。
- 开票金额不超过合同额。

已知限制：报名、录取、学籍不在此流程内（G-02）。

## 流程 2：教材采购到发放（SCM→FIN）

- 参与角色：PROCUREMENT_MANAGER（采购经理）、WAREHOUSE_KEEPER（教材管理员）、FINANCE_ACCOUNTANT（会计）
- 场景：学期教材采购、入库与领用

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 教材请购 | `PR-202612-0001`，按学期与校区汇总 | `/apps/scm?tab=purchase&sub=requisitions` |
| 2 | 询价与订单 | `RFQ-202612-0001`、`PO-202612-0001` | `/apps/scm?tab=purchase&sub=orders` |
| 3 | 收货入库 | `GR-202612-0001`，入教材库 | `/apps/scm?tab=purchase&sub=receipts` |
| 4 | 领用发放 | 出库到院系/班级（班级信息写在备注或领用单） | `/apps/scm?tab=inventory&sub=movements` |
| 5 | 应付与付款 | 教材供应商应付 | `/apps/fin?tab=ap&psec=invoices` |
| 6 | 库存预警 | 低于安全库存生成补货建议 | `/apps/scm?tab=replenishment&sub=suggestions` |

验收断言：
- 教材库库存增加，批次可查。
- 领用出库记录可按教材与日期检索。
- 应付金额与订单一致。

已知限制：出库无班级维度，教材发放率无法精确统计（G-08）。

## 流程 3：教学设备资产到折旧盘点（EAM→FIN）

- 参与角色：WAREHOUSE_KEEPER（资产管理员）、FINANCE_ACCOUNTANT（会计）
- 场景：新建实训室采购设备、入账、折旧与年度盘点

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 资产入账 | 资产卡片含原值、使用部门、折旧年限 | `/apps/eam` |
| 2 | 领用与调拨 | 设备领用到实训室 | `/apps/eam` |
| 3 | 折旧计提 | 月度折旧生成凭证 | `/apps/eam` → `/apps/fin` |
| 4 | 盘点任务 | 生成盘点计划与任务 | `/apps/eam` |
| 5 | 差异处理 | 盘亏盘盈调整 | `/apps/eam` |
| 6 | 报废处置 | 处置审批与损益 | `/apps/eam` |

验收断言：
- 资产状态与使用部门可查。
- 折旧凭证金额与资产原值、年限匹配。
- 盘点任务完成率与差异有记录。

已知限制：无实训室设备预约与使用率统计（G-07）。

## 流程 4：教师招聘到算薪（HCM→PAY）

- 参与角色：HR_ADMIN（师资管理员）、HR_MANAGER（人力资源经理）、FINANCE_ACCOUNTANT（会计）
- 场景：新教师入职、培训、绩效与首月算薪

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 招聘需求 | 教师岗位需求与试讲安排 | `/apps/hcm?tab=recruit&rsec=requisitions` |
| 2 | Offer 与入职 | 员工档案生成，`PROBATION` | `/apps/hcm?tab=recruit&rsec=pipeline` |
| 3 | 继续教育 | 必修培训与学时 | `/apps/hcm?tab=training&tsection=courses` |
| 4 | 绩效目标 | 学期教学目标与评价 | `/apps/hcm?tab=performance&psec=goals` |
| 5 | 排班考勤 | 教师班次与打卡 | `/apps/hcm?tab=attendance&att=admin` |
| 6 | 算薪与凭证 | 算薪批次锁定、工资凭证 | `/apps/pay` → `/apps/fin` |

验收断言：
- 员工状态与培训学时、绩效目标可查。
- 算薪批次状态 `LOCKED`，凭证金额一致。

已知限制：课时津贴需在薪资项目中人工配置，未与课表联动（G-01）。

## 流程 5：教研项目立项到成本（PM）

- 参与角色：PROJECT_MANAGER（教研项目负责人）、PROJECT_MEMBER（教研秘书）、FINANCE_VIEWER（财务只读）
- 场景：校级教研课题立项、任务与工时

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 项目立项 | 课题项目，预算与周期 | `/apps/pm?tab=project&sub=list` |
| 2 | WBS 与里程碑 | 阶段成果与截止日期 | `/apps/pm?tab=project&sub=wbs` |
| 3 | 任务执行 | 任务看板与进度 | `/apps/pm?tab=execution&sub=board` |
| 4 | 工时填报 | 参与人工时与审批 | `/apps/pm?tab=execution&sub=timesheet` |
| 5 | 成本查看 | 项目人工成本 | `/apps/pm?tab=finance&sub=cost` |
| 6 | 结项归档 | 成果材料归档到知识库 | `/apps/oac?tab=knowledge` |

验收断言：
- 项目状态与里程碑可查。
- 工时审批后成本增加。
- 结项材料可在知识库检索。

已知限制：教研成果与职称评审未联动。
