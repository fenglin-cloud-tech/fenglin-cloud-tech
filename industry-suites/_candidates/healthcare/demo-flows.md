# 医疗健康行业套件 · 端到端演示流程

演示租户：`tnt_demo`。以下流程全部为医院运营后台流程，不涉及临床诊疗与医保结算（相关能力见 gaps.md）。

## 流程 1：药品采购到科室领用（SCM→FIN）

- 参与角色：PROCUREMENT_MANAGER（药械采购经理）、WAREHOUSE_KEEPER（药库管理员）、FINANCE_ACCOUNTANT（会计）
- 场景：月度药品补库、入库、科室领用与应付结算

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 请购 | `PR-202612-0001`，按药库与科室需求汇总 | `/apps/scm?tab=purchase&sub=requisitions` |
| 2 | 询价比价 | `RFQ-202612-0001`，选择 `SUP-HC-0001` 国药控股 | `/apps/scm?tab=purchase&sub=rfq` |
| 3 | 采购订单 | `PO-202612-0001`，含批号与效期要求 | `/apps/scm?tab=purchase&sub=orders` |
| 4 | 收货入库 | `GR-202612-0001`，中心药库批次入库 | `/apps/scm?tab=purchase&sub=receipts` |
| 5 | 科室领用 | 科室二级库领用出库 | `/apps/scm?tab=inventory&sub=movements` |
| 6 | 应付登记与付款 | 采购发票登记、付款核销 | `/apps/fin?tab=ap&psec=invoices` |
| 7 | 库存预警 | 低于安全库存生成补货建议 | `/apps/scm?tab=replenishment&sub=suggestions` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| SCM 收货 | SCM 库存 | 收货确认 | 批次库存增加 |
| SCM 收货 | FIN 应付 | `fl.scm.goods.receipt.v1` | 形成应付 |
| SCM 领用 | FIN | `库存领用出库（同步过账，无独立事件）` | 科室耗材成本入账 |

验收断言：
- 药库批次库存增加，效期可查。
- 科室二级库领用后库存减少。
- 应付金额与采购订单一致。

已知限制：无 SPD 与高值耗材 UDI 追溯（G-09）；近效期无汇总视图（G-04）。

## 流程 2：医疗设备资产到折旧维修（EAM→FIN）

- 参与角色：EQUIPMENT_ENGINEER（医学装备工程师）、FINANCE_ACCOUNTANT（成本核算员）
- 场景：新购 CT 设备入账、计提折旧、报修

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 资产入账 | 资产卡片含原值、使用科室、折旧年限 | `/apps/eam` |
| 2 | 领用与调拨 | 设备领用到放射科，调拨留痕 | `/apps/eam` |
| 3 | 报修 | 单资产维修记录，关联服务商 | `/apps/eam` |
| 4 | 折旧计提 | 月度折旧生成凭证 | `/apps/eam` → `/apps/fin` |
| 5 | 资产盘点 | 盘点任务与差异处理 | `/apps/eam` |
| 6 | 报废处置 | 处置审批与净损失 | `/apps/eam` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| EAM 资产 | FIN 总账 | `fl.eam.depreciation.run.v1` | 折旧入账 |
| EAM 资产 | FIN 总账 | `资产处置动作（未发布领域事件）` | 处置损益 |
| EAM 资产 | OAC 档案 | 资产档案归档 | 设备资料留档 |

验收断言：
- 资产卡片状态与使用科室可查。
- 折旧凭证金额 = 原值 × 月折旧率（按年限平均）。
- 盘点差异有处理记录。

已知限制：无设备可用率与计量质控（G-08）。

## 流程 3：供应商准入到合同付款（SCM→GRC→FIN）

- 参与角色：PROCUREMENT_MANAGER（药械采购经理）、LEGAL_COUNSEL（法务）、FINANCE_MANAGER（财务经理）
- 场景：新增耗材供应商并签订年度采购合同

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 供应商准入 | 提交营业执照、经营许可证、授权书元数据 | `/apps/scm?tab=supplier&sub=review` |
| 2 | 准入审批 | 状态 `APPROVED` | 同上 |
| 3 | 合同起草 | 年度采购框架合同，关联供应商 | `/apps/grc` |
| 4 | 合同审批签署 | 状态 `SIGNED→PERFORMING` | `/apps/grc` |
| 5 | 采购执行 | 合同下采购订单与收货 | `/apps/scm?tab=purchase&sub=orders` |
| 6 | 付款 | 应付登记与付款 | `/apps/fin?tab=ap&psec=payments` |

验收断言：
- 供应商状态 `APPROVED`，资质记录可查。
- 合同状态流转到履约中。
- 付款金额不超过合同额。

已知限制：资质有效期无到期提醒字段（G-09）。

## 流程 4：预算编制到费用报销（FIN→EXP）

- 参与角色：FINANCE_MANAGER（财务经理）、HR_ADMIN（人事专员）、EMPLOYEE（职工）
- 场景：科室年度预算编制与差旅费用报销

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 预算编制 | 按科室与费用类别编制年度预算 | `/apps/fin?tab=budget&bsec=prepare` |
| 2 | 预算审批与锁定 | 版本审批后锁定 | `/apps/fin?tab=budget&bsec=checks` |
| 3 | 报销提交 | 差旅报销单填写科室与类别 | `/apps/expense` |
| 4 | 预算检查 | 预算余额校验，超预算拦截或预警 | `/apps/fin?tab=budget&bsec=variance` |
| 5 | 审批与付款 | 报销审批、付款与凭证 | `/apps/expense` → `/apps/fin` |
| 6 | 预算差异 | 查看执行数与差异 | `/apps/fin?tab=budget&bsec=variance` |

验收断言：
- 预算状态为已锁定，执行数随报销增加。
- 超预算报销被拦截或标记。
- 预算差异报表可导出。

已知限制：预算检查为同步校验，跨年度结转需手工处理。

## 流程 5：招聘到排班算薪（HCM→PAY）

- 参与角色：HR_ADMIN（人事专员）、HR_MANAGER（人力资源经理）、FINANCE_ACCOUNTANT（会计）
- 场景：新护士入职、排班、继续教育与首月算薪

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 招聘需求 | 护理岗位需求审批 | `/apps/hcm?tab=recruit&rsec=requisitions` |
| 2 | Offer 与入职 | 生成员工档案，登记执业资格附件 | `/apps/hcm?tab=recruit&rsec=pipeline` |
| 3 | 科室排班 | 三班倒班次与人员排班 | `/apps/hcm?tab=attendance&att=admin` |
| 4 | 打卡与请假 | 考勤记录与异常申诉 | `/apps/hcm?tab=attendance&att=home` |
| 5 | 继续教育 | 必修课程、学时与证书 | `/apps/hcm?tab=training&tsection=courses` |
| 6 | 月度汇总与算薪 | 考勤汇总关闭，算薪审批锁定 | `/apps/pay` |
| 7 | 工资凭证 | 工资凭证入总账 | `/apps/fin` |

跨域联动：Offer→员工档案；考勤→算薪；算薪→凭证；培训学时→合规完成率。

验收断言：
- 员工档案含执业资格附件记录。
- 排班表覆盖科室全部班次。
- 算薪批次状态 `LOCKED`，工资凭证金额一致。

已知限制：执业资格到期提醒无独立字段，依赖培训证书到期（G-09）。
