# 医疗健康行业套件 · 端到端演示流程

演示租户：`tnt_demo`。流程 1–2 为本次 MVP 已交付的门诊闭环；流程 3–6 为运营后台流程。
前端入口：`frontend/apps/cln` 挂载 `/apps/cln`，页签 `patient / registration / visit / emr / charge / insurance`。

## 流程 1：门诊主链（建档 → 挂号 → 就诊 → 医嘱病历）

- 参与角色：CLN_REGISTRATION_CLERK（挂号员）、CLN_NURSE（分诊护士）、CLN_DOCTOR（门诊医生）
- 场景：患者首次来院，完成建档、挂号、签到、接诊与病历签名

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 患者身份匹配 | 命中历史主索引则复用，未命中新建 `pat_...` | `/apps/cln?tab=patient` |
| 2 | 选择科室/医生/时段并挂号 | 号源扣减，生成挂号单与排队号 | `/apps/cln?tab=registration` |
| 3 | 患者签到 | 生成队列票，状态 `CHECKED_IN` | `/apps/cln?tab=visit` |
| 4 | 护士分诊叫号 | 队列状态 `CALLED`，分诊级别记录 | `/apps/cln?tab=visit` |
| 5 | 医生接诊 | 就诊记录 `IN_PROGRESS` | `/apps/cln?tab=visit` |
| 6 | 开医嘱/处方，写门诊病历 | 医嘱提交，病历版本生成 | `/apps/cln?tab=emr` |
| 7 | 病历签名并结束就诊 | 病历 `SIGNED`，就诊 `FINISHED`，费用明细转入待收费 | `/apps/cln?tab=emr` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CLN-V01 | CLN-V02a | `GET /api/cln/patients` | 挂号前患者匹配 |
| CLN-V02a | CLN-V02b | `fl.cln.registration.created.v1` | 挂号进入候诊队列 |
| CLN-V02b | CLN-V03 | `fl.cln.visit.started.v1` | 接诊后可开医嘱 |
| CLN-V03 | FIN-V01a | `fl.cln.visit.finished.v1` | 就诊结束汇总待收费 |

验收断言：
- 同一患者重复建档被身份匹配拦截，不产生第二条主索引。
- 并发抢最后一个号仅 1 人成功，号源不为负。
- 病历每次修改有版本、操作人、时间；签名后不可改。

已知限制：住院、手术与护理不覆盖（G-01）；药事审方未建模（G-04）。

## 流程 2：收费与医保结算（FIN-V01a → FIN-V01b）

- 参与角色：CLN_CASHIER（收费员）、CLN_CASHIER_SUPERVISOR（收费主管）、CLN_INSURANCE_OFFICER（医保专员）
- 场景：门诊收费、退费审批、医保结算清单、申报与回款对账

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 调取待收费明细并试算 | 自费/医保分段预览 | `/apps/cln?tab=charge` |
| 2 | 收款 | 收费单与支付流水，金额一致 | `/apps/cln?tab=charge` |
| 3 | 退费申请与审批 | 退费单 `APPROVED`，原路退回 | `/apps/cln?tab=charge` |
| 4 | 生成医保结算清单 | 基金/个人/自费分段 | `/apps/cln?tab=insurance` |
| 5 | 申报批次提交 | 申报批次号与明细 | `/apps/cln?tab=insurance` |
| 6 | 导入回款并对账 | 差异登记与处理结论 | `/apps/cln?tab=insurance` |
| 7 | 日结 | 日结单与收费员交班 | `/apps/cln?tab=charge` |

跨域联动：收费完成→`fl.fin.medical.charge.paid.v1`→结算；对账完成→`fl.fin.medical.claim.reconciled.v1`→应收核销。

验收断言：
- 明细合计 = 收费单 = 支付流水。
- 基金/个人/自费分段正确，差异 ≤ 0.5%。
- 退费可追溯申请、审批人、折算规则与红冲票号。

已知限制：DRG/DIP 与跨省异地结算未交付（G-03）。

## 流程 3：药品采购到科室领用（SCM→FIN）

- 参与角色：PROCUREMENT_MANAGER、WAREHOUSE_KEEPER、FINANCE_ACCOUNTANT
- 场景：月度药品补库、入库、科室领用、应付结算与库存预警

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 请购 | `PR-202612-0001` | `/apps/scm?tab=purchase&sub=requisitions` |
| 2 | 询价比价 | `RFQ-202612-0001` | `/apps/scm?tab=purchase&sub=rfq` |
| 3 | 采购订单 | `PO-202612-0001`，含批号与效期要求 | `/apps/scm?tab=purchase&sub=orders` |
| 4 | 收货入库 | `GR-202612-0001`，中心药库批次入库 | `/apps/scm?tab=purchase&sub=receipts` |
| 5 | 科室领用 | 二级库领用出库 | `/apps/scm?tab=inventory&sub=movements` |
| 6 | 应付登记与付款 | 发票登记、付款核销 | `/apps/fin?tab=ap&psec=invoices` |
| 7 | 库存预警 | 低于安全库存生成补货建议 | `/apps/scm?tab=replenishment&sub=suggestions` |

验收断言：批次库存与效期可查；领用后二级库减少；应付金额与采购订单一致。
已知限制：近效期无汇总视图（G-04）；无 SPD 与 UDI 追溯（G-09）。

## 流程 4：医疗设备资产到折旧维修（EAM→FIN）

- 参与角色：EQUIPMENT_ENGINEER、FINANCE_ACCOUNTANT
- 场景：新购 CT 入账、折旧、报修与盘点

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 资产入账 | 资产卡片含原值、使用科室、折旧年限 | `/apps/eam` |
| 2 | 领用与调拨 | 调拨留痕 | `/apps/eam` |
| 3 | 报修 | 单资产维修记录 | `/apps/eam` |
| 4 | 折旧计提 | 月度折旧生成凭证 | `/apps/eam` → `/apps/fin` |
| 5 | 资产盘点与处置 | 盘点差异、报废净损失 | `/apps/eam` |

验收断言：折旧凭证金额 = 原值 × 月折旧率；盘点差异有处理记录。
已知限制：无设备可用率与计量质控（G-08）。

## 流程 5：供应商准入到合同付款（SCM→GRC→FIN）

- 参与角色：PROCUREMENT_MANAGER、LEGAL_COUNSEL、FINANCE_MANAGER
- 场景：新增耗材供应商并签订年度采购合同

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 供应商准入 | 营业执照、经营许可证、授权书元数据 | `/apps/scm?tab=supplier&sub=review` |
| 2 | 准入审批 | 状态 `APPROVED` | 同上 |
| 3 | 合同起草与签署 | `SIGNED → PERFORMING` | `/apps/grc` |
| 4 | 采购执行 | 合同下采购订单与收货 | `/apps/scm?tab=purchase&sub=orders` |
| 5 | 付款 | 应付登记与付款 | `/apps/fin?tab=ap&psec=payments` |

验收断言：供应商状态与资质可查；合同流转到履约中；付款不超过合同额。
已知限制：资质有效期无到期提醒字段（G-09）。

## 流程 6：预算编制到费用报销（FIN→EXP）

- 参与角色：FINANCE_MANAGER、HR_ADMIN、EMPLOYEE
- 场景：科室年度预算编制与差旅费用报销

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 预算编制 | 按科室与费用类别编制 | `/apps/fin?tab=budget&bsec=prepare` |
| 2 | 预算审批与锁定 | 版本审批后锁定 | `/apps/fin?tab=budget&bsec=checks` |
| 3 | 报销提交 | 差旅报销单 | `/apps/expense` |
| 4 | 预算检查 | 超预算拦截或预警 | `/apps/fin?tab=budget&bsec=variance` |
| 5 | 审批与付款 | 报销审批、付款与凭证 | `/apps/expense` → `/apps/fin` |

验收断言：预算锁定后执行数随报销增加；超预算被拦截或标记；差异报表可导出。
