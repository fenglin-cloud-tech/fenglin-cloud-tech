# 专业服务行业套件 · 端到端演示流程

演示租户：`tnt_demo`。项目号 `PRJ-2026-*`、合同与报价号来自 CRM/GRC 种子数据。

## 流程 1：商机到项目立项（CRM→GRC→PM）

- 参与角色：SALES_REP（客户经理）、SALES_MANAGER（业务合伙人）、PROJECT_MANAGER（项目经理）、LEGAL_COUNSEL（法务）
- 场景：咨询项目从商机到合同签署并立项

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 线索转商机 | 线索来源与转化，商机阶段推进 | `/apps/crm?tab=lead&sub=leads` |
| 2 | 商机赢单 | 阶段变为赢单，赢率与预计金额落库 | `/apps/crm?tab=lead&sub=board` |
| 3 | 报价 | 人天与固定价组合报价，折扣审批 | `/apps/crm?tab=quote&sub=quotes` |
| 4 | 生成销售合同 | 合同条款与分期，回链报价 | `/apps/crm?tab=quote&sub=contracts` |
| 5 | 合同审批与签署 | GRC 合同状态流转到 `SIGNED` | `/apps/grc` |
| 6 | 项目立项 | 新项目关联合同号，提交审批 | `/apps/pm?tab=project&sub=list` |
| 7 | 建立 WBS 与基线 | 任务树、里程碑、基线工时与成本 | `/apps/pm?tab=project&sub=wbs` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 商机 | 报价 | `fl.crm.opportunity.won.v1` | 赢单后进入报价 |
| CRM 报价 | GRC 合同 | `fl.crm.quote.approved.v1` | 报价接受生成合同 |
| GRC 合同 | PM 项目 | `fl.grc.contract.signed.v1` | 签署后立项 |

验收断言：
- 商机阶段为赢单，报价版本与审批记录可查。
- 合同状态 `SIGNED`，合同金额与报价一致。
- 项目状态 `APPROVED`，且可反查合同号。

已知限制：报价支持人天与固定价字段，但无自动计费引擎（G-01）。

## 流程 2：工时到项目损益（PM→FIN）

- 参与角色：PROJECT_MEMBER（顾问）、PROJECT_MANAGER（项目经理）、FINANCE_ACCOUNTANT（项目会计）
- 场景：月度工时填报、审批、成本归集与收入确认

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 填报工时 | 按周填报项目与任务工时，标记可计费 | `/apps/pm?tab=execution&sub=timesheet` |
| 2 | 审批工时 | 状态 `APPROVED` | 同上 |
| 3 | 人工成本归集 | `pm_cost_entry` 生成 LABOR | `/apps/pm?tab=finance&sub=cost` |
| 4 | 收入确认 | 里程碑达成或完工百分比 | `/apps/pm?tab=finance&sub=revenue` |
| 5 | 查看损益 | 收入、成本结构、毛利率、预算结余 | `/apps/pm?tab=finance&sub=profit` |
| 6 | 开票 | 按开票计划开票 | `/apps/pm?tab=finance&sub=billing` |
| 7 | 收款核销 | 应收发票与收款 | `/apps/fin?tab=ar&asec=receipts` |

跨域联动：工时→人工成本；收入确认→应收开票；收款→核销。

验收断言：
- 人工成本 = 审批工时 × 费率。
- 项目毛利率与 `(收入-成本)/收入` 一致。
- 开票金额不超过合同额。

已知限制：无 WIP（未开票收入）科目自动结转，需财务手工处理（G-05）。

## 流程 3：招聘到算薪（HCM→PAY→FIN）

- 参与角色：HR_ADMIN（人事专员）、EMPLOYEE（员工）、FINANCE_ACCOUNTANT（会计）
- 场景：新增顾问入职、培训与首月算薪

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 招聘需求 | 需求审批通过 | `/apps/hcm?tab=recruit&rsec=requisitions` |
| 2 | 候选人面试与 Offer | Offer 审批通过 | `/apps/hcm?tab=recruit&rsec=offers` |
| 3 | 转员工档案 | 生成工号，状态 `PROBATION` | `/apps/hcm?tab=recruit&rsec=pipeline` |
| 4 | 分配必修培训 | 培训计划与报名 | `/apps/hcm?tab=training&tsection=plans` |
| 5 | 签到与学时 | 学时进入培训档案 | `/apps/hcm?tab=training&tsection=checkins` |
| 6 | 月度考勤 | 汇总关闭 | `/apps/hcm?tab=attendance&att=admin` |
| 7 | 算薪与工资条 | 批次审批、工资条发放 | `/apps/pay` |
| 8 | 工资凭证 | 凭证入总账 | `/apps/fin` |

跨域联动：Offer→员工；考勤→算薪；算薪→凭证。

验收断言：
- 员工状态 `PROBATION`，培训档案有学时。
- 算薪批次状态流转到 `LOCKED`。
- 工资凭证金额与实发一致。

已知限制：招聘周期无汇总指标（G-06）。

## 流程 4：绩效周期到结果校准（HCM）

- 参与角色：HR_MANAGER（人力资源经理）、PROJECT_MANAGER（项目经理）、EMPLOYEE
- 场景：季度绩效目标设定、评价与校准

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 创建绩效周期 | 周期与评价模板 | `/apps/hcm?tab=performance&psec=cycles` |
| 2 | 设定目标 | 目标与 OKR、权重 | `/apps/hcm?tab=performance&psec=goals` |
| 3 | 目标进度更新 | 进度百分比与说明 | 同上 |
| 4 | 提交评价 | 自评与上级评价 | `/apps/hcm?tab=performance&psec=reviews` |
| 5 | 校准 | 校准会议与结果分布 | `/apps/hcm?tab=performance&psec=calibration` |
| 6 | 结果确认 | 结果发布并归档 | 同上 |

验收断言：
- 周期状态可流转到关闭。
- 评价表单与校准结果可查。
- 结果分布符合校准规则。

已知限制：绩效结果与薪酬调薪未自动联动。

## 流程 5：项目费用到预算占用（EXP→FIN→PM）

- 参与角色：PROJECT_MEMBER（顾问）、PROJECT_MANAGER（项目经理）、FINANCE_MANAGER（财务经理）
- 场景：项目差旅费用报销并占用项目预算

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 提交报销 | 报销单按项目与类别填写 | `/apps/expense` |
| 2 | 审批 | 项目经理与财务审批 | `/apps/expense` |
| 3 | 预算占用 | 预算执行数增加，超预算预警 | `/apps/fin?tab=budget&bsec=variance` |
| 4 | 项目成本 | 费用类成本写入项目 | `/apps/pm?tab=finance&sub=cost` |
| 5 | 付款 | 报销付款与凭证 | `/apps/fin` |

验收断言：
- 报销单状态流转到已支付。
- 预算执行数增加，差异可查。
- 项目费用成本与报销金额一致。

已知限制：报销与项目预算的占用为同步调用，跨月冲销需手工调整。
