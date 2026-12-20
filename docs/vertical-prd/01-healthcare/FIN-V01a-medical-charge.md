# FIN-V01a · 医疗收费（收费项目、计价与收款）

> 模块：`FIN-V01a`（`FIN-V01` 的收费子域）｜交付形态：`EXT`（宿主 FIN，`fl-biz-fin`）｜优先级：P0｜core 能力：`medical.charge`
> 上游：`industry-matrix/02-gap-module-catalog.md` §1 FIN-V01｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> 边界：收费项目与价表、待收费明细、试算、收款、退费、票据与日结；医保基金结算与申报见 `FIN-V01b`。

---

## 1. 范围与边界

### 1.1 目标

1. 维护收费项目与价表（按院区/生效期版本化），并提供给 CLN-V03 开医嘱时选择。
2. 汇总一次就诊的待收费明细，支持医保/自费混合试算与尾差处理。
3. 支持现金、扫码（微信/支付宝）、银行卡、医保个人账户、混合支付；收款幂等、可冲正。
4. 退费按明细可部分退，审批留痕，原路退回；票据开具与作废可追溯。
5. 收费员日结：按窗口/收费员汇总应收、实收、退款、差异。

### 1.2 不做

- 不做医保目录政策制定与基金结算（`FIN-V01b` + 医保平台连接器）。
- 不做发票税控硬件（`e-invoice` 连接器；不可用时手工票号登记）。
- 不做药品/耗材库存扣减（SCM-03）。
- 不做住院预交金与住院收费。

---

## 2. 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `CLN_CASHIER` | `fin:medical:read/write/charge`、`cln:patient:read` | 本院区窗口 | 收费、退费申请、日结 |
| `CLN_CASHIER_SUPERVISOR`（新增） | `fin:medical:refund:approve`、`fin:medical:read` | 本院区 | 退费审批、差异处理 |
| `FINANCE_MANAGER` | `fin:medical:read`、`fin:medical:catalog:write` | 全院区 | 收费项目与价表维护 |
| `CLN_INSURANCE_OFFICER` | `fin:medical:read` | 全院区 | 查看医保分段（结算由 V01b） |
| `FINANCE_AUDITOR`（新增） | `fin:medical:read`、`fin:medical:audit` | 全院区 | 收费稽核、日结复核 |
| `TENANT_ADMIN` | 全部 | 全院区 | 支付方式与尾差规则配置 |

新增权限码：`fin:medical:charge`、`fin:medical:refund`、`fin:medical:refund:approve`、`fin:medical:audit`、`fin:medical:catalog:write`。

---

## 3. 主流程

### 3.1 收费项目与价表

1. 财务维护收费项目：编码、名称、分类、规格、单位、价格、医保类别（甲/乙/丙/自费）、税率、生效期。
2. `POST /api/fin/medical/items` 新增；调价走 `POST /api/fin/medical/items/{id}/prices` 生成新版本（`effective_from`），**不覆盖历史价格**。
3. 停用项目：`status=INACTIVE`，已开医嘱不受影响（按开单时价格快照收费）。
4. 价表变更发布 `fl.fin.medical.item.price_changed.v1`（新增待登记），CLN 刷新本地只读副本。

### 3.2 待收费明细汇总

1. 医嘱提交（`fl.cln.order.created.v1`）或就诊结束（`fl.cln.visit.finished.v1`）触发汇总。
2. 服务端按 `visitId` 拉取未计费医嘱行，生成 `fin_med_charge_line`（`PENDING`），保留 `source_order_id` 与价格快照。
3. 幂等：同一 `source_order_id` 只生成一条明细；重复事件按 `eventId` 丢弃。
4. 挂号费由 CLN-V02a 建单时调用 `POST /api/fin/medical/charges` 生成独立收费单（`source=REGISTRATION`）。

### 3.3 试算

`POST /api/fin/medical/charges/{id}/preview`：

1. 按患者医保类型与 `FIN-V01b` 目录匹配结果，计算：`totalAmount`、`insuranceAmount`（基金，V01b 返回或本地估算）、`selfPayAmount`、`personalAccountAmount`、`discountAmount`。
2. 尾差规则：按明细金额比例分摊，最后一行吸收尾差，保证「明细合计 = 收费单合计」。
3. 返回分段明细，供收费员向患者说明；试算不落库（或落 `preview_log` 供追溯）。

### 3.4 收款

1. 收费员确认收费单 → 选择支付方式（可多笔混合）→ `POST /api/fin/medical/charges/{id}/pay`。
2. 现金：直接记账；扫码/银行卡：调用支付通道（`bank-enterprise`/聚合支付），同步或异步回调。
3. 支付成功：收费单 `PAID`，写 `fin_med_payment`，明细 `BILLED`，发布 `fl.fin.medical.charge.paid.v1`。
4. 收费完成触发：应收确认（P1-3，`source=MEDICAL`）、医保结算单生成（V01b）、票据开具（`e-invoice` 或纸质）。
5. 幂等：`Idempotency-Key` + `charge_no` 唯一 + 支付流水号唯一；重复支付请求返回首次结果，不重复扣款。

### 3.5 退费

1. 收费员发起退费（整单或按明细），填写原因；`POST /api/fin/medical/charges/{id}/refunds`。
2. 主管审批（金额阈值可配置，超过阈值需二次审批）。
3. 审批通过：原路退回（现金退现金需登记），收费单 `PARTIALLY_REFUNDED`/`REFUNDED`，明细状态回退，发布 `fl.fin.medical.charge.refunded.v1`。
4. 已发药需先退药（SCM 入库）再退费；未执行医嘱可直接退费。

### 3.6 日结

`POST /api/fin/medical/day-closes`：按窗口 + 日期汇总收费单、支付流水、退款、票据，生成日结单；差异（长短款）必须登记原因并由主管复核。日结后当日收费单只读（冲正需走反结账授权）。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 重复收款 | 同一收费单重复支付 | 返回首次结果，不重复扣款 | 否 | — |
| E2 | 支付通道超时 | 通道无响应 | 收费单 `PAYING`，定时查询；确认失败可重试或改支付方式 | 否 | `FL240701` |
| E3 | 金额不一致 | 明细合计 ≠ 收费单 | 拒绝提交，提示重新汇总 | 是 | `FL240601` |
| E4 | 已日结收费单退费 | 所属日结已确认 | 拒绝，需先反结账（授权） | 是 | `FL240202` |
| E5 | 退费超原单金额 | 累计退款 > 实收 | 拒绝 | 是 | `FL240203` |
| E6 | 收费项目已停用 | 开单时引用 | 拒绝该行 | 是 | `FL240204` |
| E7 | 票据开具失败 | e-invoice 不可用 | 收费成功，票据 `PENDING`，手工票号补录 | 否 | `FL240701` |
| E8 | 并发收款 | 两窗口同时收同一单 | 乐观锁，仅一次成功 | 是 | `FL240301` |
| E9 | 现金找零错误 | 实收 ≠ 应收 | 前端强制校验；差异需主管授权并登记 | 是 | `FL240601` |
| E10 | 医保试算失败 | V01b/医保平台不可用 | 降级为全自费试算，标注「医保待结算」 | 否 | `FL240701` |
| E11 | 跨院区收费 | 收费员无该院区范围 | 拒绝 | 是 | `FL240401` |

---

## 5. 状态机

### 5.1 收费单 `fin_med_charge`

| 状态 | 含义 | 允许动作 | 迁移 |
| --- | --- | --- | --- |
| `DRAFT` | 明细汇总中 | 补充明细、试算、删除 | `PENDING_PAYMENT` |
| `PENDING_PAYMENT` | 待收费 | 试算、收款、作废 | `PAYING`、`CANCELLED` |
| `PAYING` | 支付中 | 支付回调、超时重查 | `PAID`、`PENDING_PAYMENT` |
| `PAID` | 已收费 | 退费、开票、日结 | `PARTIALLY_REFUNDED`、`REFUNDED` |
| `PARTIALLY_REFUNDED` | 部分退费 | 继续退费 | `REFUNDED` |
| `REFUNDED` | 已全退 | 只读 | — |
| `CANCELLED` | 作废（未收款） | 只读 | — |

非法迁移（如 `REFUNDED → PAID`、`CANCELLED → PAID`）返回 `FL240205`。`invoiceStatus` 独立：`NONE/PENDING/ISSUED/VOIDED`。

### 5.2 支付流水 `fin_med_payment`

`PENDING → SUCCESS/FAILED`；`SUCCESS → REFUNDED`（全额）或 `PARTIALLY_REFUNDED`。退款流水通过 `refund_of` 指向原支付流水。

### 5.3 退费单 `fin_med_refund`

`DRAFT → PENDING_APPROVAL → APPROVED → REFUNDING → REFUNDED`；驳回 `REJECTED`；退款失败 `FAILED`（可重试）。非法迁移 `FL240206`。

---

## 6. 核心实体与字段

### 6.1 `fin_med_item`（收费项目）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `mci_` |
| `item_code` | varchar(32) | 是 | `UNIQUE(tenant_id, item_code)` |
| `item_name` | varchar(128) | 是 | |
| `category` | varchar(24) | 是 | `REGISTRATION/EXAM/LAB/TREATMENT/DRUG/MATERIAL/OTHER` |
| `spec` / `unit` | varchar(64) | 否 | |
| `current_price` | numeric(20,4) | 是 | 当前价（快照来源） |
| `insurance_category` | varchar(8) | 是 | `A/B/C/SELF` |
| `tax_rate` | numeric(10,6) | 是 | 默认 0（医疗服务免税） |
| `status` | varchar(16) | 是 | `ACTIVE/INACTIVE` |
| `ext` | jsonb | 否 | 院内编码、物价编码等 |

### 6.2 `fin_med_item_price`（价表版本）

`id`、`item_id`、`price`、`effective_from`(date)、`effective_to`(date)、`approved_by`、`approved_at`、`version`。同一项目生效期不得重叠（应用层 + 唯一约束）。

### 6.3 `fin_med_charge` / `fin_med_charge_line`

`fin_med_charge`：`id`(`chg_`)、`charge_no`、`visit_id`、`registration_id`、`patient_id`、`campus_id`、`source`(`OUTPATIENT/REGISTRATION`)、`total_amount`、`discount_amount`、`insurance_amount`、`self_pay_amount`、`paid_amount`、`refunded_amount`、`status`、`payment_method`、`paid_at`、`cashier_id`、`invoice_status`、`day_close_id`、`version`。
`fin_med_charge_line`：`id`、`charge_id`、`source_order_id`、`item_id`、`item_code`、`item_name`、`quantity`、`unit_price`、`amount`、`insurance_category`、`self_pay_ratio`、`status`(`PENDING/BILLED/REFUNDED/VOID`)。唯一：`UNIQUE(tenant_id, source_order_id)`（一条医嘱只计费一次）。

### 6.4 `fin_med_payment` / `fin_med_refund`

`fin_med_payment`：`id`(`mpp_`)、`charge_id`、`method`(`CASH/WECHAT/ALIPAY/BANK_CARD/INSURANCE_ACCOUNT/MIXED`)、`amount`、`transaction_no`（`UNIQUE(tenant_id, method, transaction_no)`）、`status`、`paid_at`、`channel_response jsonb`。
`fin_med_refund`：`id`、`refund_no`、`charge_id`、`payment_id`、`amount`、`reason`、`status`、`requested_by`、`approved_by`、`refunded_at`。

### 6.5 `fin_med_day_close`

`id`、`close_no`、`campus_id`、`cashier_id`、`close_date`、`charge_count`、`total_amount`、`cash_amount`、`electronic_amount`、`refund_amount`、`difference_amount`、`status`(`OPEN/CONFIRMED/REOPENED`)、`confirmed_by`、`confirmed_at`。

SoR：收费项目、价表、收费单、支付与退费在 FIN；CLN 只存项目快照；应收凭证由 P1-3 生成，不在本模块重复记账。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/fin/medical/items` | `fin:medical:read` | — | 项目检索（编码/名称/分类/状态） |
| POST | `/api/fin/medical/items` | `fin:medical:catalog:write` | `Idempotency-Key` | 新增项目 |
| PUT | `/api/fin/medical/items/{itemId}` | `fin:medical:catalog:write` | 乐观锁 | 修改项目属性 |
| POST | `/api/fin/medical/items/{itemId}/prices` | `fin:medical:catalog:write` | `Idempotency-Key` | 调价（版本化） |
| POST | `/api/fin/medical/charges` | `fin:medical:write` | `Idempotency-Key` | 建收费单（挂号费/手工） |
| POST | `/api/fin/medical/charges/draft-lines` | `fin:medical:write` | `Idempotency-Key` | 医嘱提交生成待收费明细 |
| GET | `/api/fin/medical/charges` | `fin:medical:read` | — | 待收费/已收费列表 |
| GET | `/api/fin/medical/charges/{chargeId}` | `fin:medical:read` | — | 详情（含明细与支付） |
| POST | `/api/fin/medical/charges/{chargeId}/preview` | `fin:medical:read` | — | 试算（不落库） |
| POST | `/api/fin/medical/charges/{chargeId}/pay` | `fin:medical:charge` | `Idempotency-Key` | 收款（支持混合支付） |
| POST | `/api/fin/medical/charges/{chargeId}/cancel` | `fin:medical:write` | — | 作废（未收款） |
| POST | `/api/fin/medical/charges/{chargeId}/refunds` | `fin:medical:refund` | `Idempotency-Key` | 发起退费 |
| POST | `/api/fin/medical/refunds/{refundId}/approve` | `fin:medical:refund:approve` | — | 审批退费 |
| POST | `/api/fin/medical/charges/{chargeId}/invoice` | `fin:medical:write` | `Idempotency-Key` | 开票（连接器/手工） |
| POST | `/api/fin/medical/day-closes` | `fin:medical:charge` | `Idempotency-Key` | 日结 |
| GET | `/api/fin/medical/day-closes/{dayCloseId}` | `fin:medical:read` | — | 日结详情 |

### 7.1 收款请求（混合支付）

```json
{
  "payments": [
    { "method": "INSURANCE_ACCOUNT", "amount": "56.0000", "transactionNo": "YB202612200001" },
    { "method": "WECHAT", "amount": "44.0000" }
  ],
  "invoiceRequested": true,
  "remark": "医保个人账户 + 微信"
}
```

响应：`{ "chargeId", "chargeNo", "status": "PAID", "totalAmount": "100.0000", "paidAmount": "100.0000", "insuranceAmount": "60.0000", "selfPayAmount": "40.0000", "invoice": { "status": "ISSUED", "invoiceNo": "..." }, "paidAt": "..." }`

### 7.2 试算响应

```json
{ "chargeId": "chg_...", "totalAmount": "100.0000", "insuranceAmount": "60.0000",
  "selfPayAmount": "40.0000", "personalAccountAmount": "0.0000",
  "lines": [ { "lineId": "chl_...", "itemName": "血常规", "quantity": 1, "unitPrice": "35.0000",
               "amount": "35.0000", "insuranceCategory": "A", "selfPayRatio": 0.0 } ],
  "roundingAdjustment": "0.0100" }
```

### 7.3 退费请求

`{ "amount": "35.0000", "lines": ["chl_..."], "reason": "患者取消检查", "refundMethod": "ORIGINAL" }`
响应：`{ "refundId", "refundNo", "status": "PENDING_APPROVAL", "amount": "35.0000" }`

### 7.4 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL240101` | 400 | 金额/支付方式/参数非法 |
| `FL240201` | 409 | 收费单状态不允许当前操作 |
| `FL240202` | 409 | 已日结，需反结账 |
| `FL240203` | 409 | 退费金额超过可退金额 |
| `FL240204` | 409 | 收费项目停用/价格未生效 |
| `FL240205` | 409 | 收费单状态迁移不允许 |
| `FL240206` | 409 | 退费单状态迁移不允许 |
| `FL240301` | 409 | 乐观锁冲突（并发收款/退费） |
| `FL240401` | 403 | 非本院区或无收费权限 |
| `FL240501` | 404 | 收费单/项目/退费单不存在 |
| `FL240601` | 422 | 金额不一致/实收与应收不符 |
| `FL240701` | 503 | 支付通道/票据/医保服务不可用 |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.fin.medical.item.price_changed.v1` | 调价生效 | `itemId`、`itemCode`、`price`、`effectiveFrom`、`revision` | CLN-V03、BI | 新增待登记 |
| `fl.fin.medical.charge.paid.v1` | 收款成功 | `chargeId`、`chargeNo`、`visitId`、`patientId`、`totalAmount`、`insuranceAmount`、`selfPayAmount`、`payments[]`、`revision`、`effectiveAt` | CLN-V02a（C 端挂号）、FIN-V01b、P1-3 应收、BI | 新增待登记 |
| `fl.fin.medical.charge.refunded.v1` | 退费完成 | `chargeId`、`refundId`、`amount`、`reason`、`revision` | P1-3 应收、BI、票据 | 新增待登记 |
| `fl.fin.medical.charge.voided.v1` | 作废 | `chargeId`、`reason`、`revision` | CLN、BI | 新增待登记 |
| `fl.fin.medical.dayclose.completed.v1` | 日结确认 | `dayCloseId`、`closeDate`、`cashierId`、`totalAmount`、`differenceAmount`、`revision` | P0-4 总账、BI | 新增待登记 |

事件不含患者姓名与证件号；金额字段为字符串化小数（避免精度丢失），与 `numeric(20,4)` 一致。

---

## 9. 页面清单

应用：`fl-fin-medical`，入口 `/apps/fin?tab=medical`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `charge_desk` | 收费台 | `?tab=medical&mv=desk` | `fin:medical:charge` | 扫码调单、试算、混合支付、打印 | 支付中、支付失败、通道超时 |
| `charge_list` | 待收费/已收费 | `?tab=medical&mv=list` | `fin:medical:read` | 筛选、批量查看、作废 | 空态、已日结标记 |
| `charge_detail` | 收费单详情 | `?tab=medical&mv=detail&id={id}` | `fin:medical:read` | 查看明细/支付/票据、发起退费 | 无权限、退费中 |
| `refund_approval` | 退费审批 | `?tab=medical&mv=refund` | `fin:medical:refund:approve` | 审批、驳回、查看原单 | 超阈值二次审批提示 |
| `item_admin` | 收费项目与价表 | `?tab=medical&mv=items` | `fin:medical:catalog:write` | 新增、调价、停用 | 生效期冲突、历史价只读 |
| `day_close` | 日结 | `?tab=medical&mv=dayclose` | `fin:medical:charge` | 汇总、差异登记、确认 | 长短款必填原因 |
| `invoice_list` | 票据管理 | `?tab=medical&mv=invoice` | `fin:medical:read` | 开票、作废、补录票号 | 连接器不可用降级提示 |

收费台要求：支持扫码枪/读卡器；单笔收费 ≤ 4 次操作；金额、支付方式、找零以大字号展示；断网时禁止扫码支付，仅允许现金并标注「待补录」。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 3 条医嘱共 100 元 | 汇总并收费 | 明细合计 = 收费单 = 支付流水 = 100.0000，尾差可解释 |
| A2 | 同一收费单 | 并发两次收款 | 仅一次成功扣款，另一次返回首次结果或 `FL240301` |
| A3 | 混合支付 60 + 40 | 收款 | 两条支付流水，状态 `PAID`，`paidAmount=100` |
| A4 | 支付通道超时 | 收款 | 收费单 `PAYING`，定时查询后置成功或回退，无重复扣款 |
| A5 | 已收费 100 元 | 退 35 元 | 收费单 `PARTIALLY_REFUNDED`，可退余额 65 元 |
| A6 | 退费超可退金额 | 提交 | `FL240203` |
| A7 | 日结后 | 退费 | `FL240202`，需反结账 |
| A8 | 现金实收 100 应收 98 | 收款 | 前端拦截；强制提交需主管授权并登记差异 2 元 |
| A9 | 调价 35 → 40 | 已开医嘱按旧价 | 旧医嘱仍按 35 收费，新医嘱按 40 |
| A10 | e-invoice 断开 | 开票 | 收费成功，票据 `PENDING`，可手工补录票号，审计留痕 |
| A11 | 跨院区收费员 | 收费 | `FL240401` |
| A12 | 日结差异 | 查看报表 | 差异金额、原因、审批人 100% 可追溯 |

---

## 11. 依赖关系

### 11.1 业务单元与模块

| 依赖 | 用途 | 未开通/未交付 |
| --- | --- | --- |
| P1-3 应收与收入 | 收费确认后生成应收/收入 | 未开通时只做收费台账，不生成应收，需售前声明 |
| P0-4 财务会计（总账） | 日结凭证 | 可降级为手工凭证 |
| P1-6 税务与发票 | 发票开具与税目 | e-invoice 不可用时手工票号 |
| `CLN-V03` | 医嘱明细来源 | 阻断（无明细可收） |
| `CLN-V02a` | 挂号费收费单 | 挂号模块可降级为后收费 |
| `CLN-V02b` | 就诊结束触发汇总 | 可手工触发汇总 |
| `FIN-V01b` | 医保分段与结算 | 纯自费机构可不交付；医保机构必须交付 |

### 11.2 套件工厂

```yaml
code: FIN-V01a
name: 医疗收费
version: 1.0.0
host_domain: FIN
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
requires_units: [P0-4, P1-3, P1-6]
requires_extensions: [CLN-V03]
optional_connectors: [e-invoice, bank-enterprise]
entities: [fin_med_item, fin_med_item_price, fin_med_charge, fin_med_charge_line, fin_med_payment, fin_med_refund, fin_med_day_close]
apis: [POST /api/fin/medical/charges/{id}/pay, POST /api/fin/medical/charges/{id}/refunds, POST /api/fin/medical/day-closes]
events: [fl.fin.medical.charge.paid.v1, fl.fin.medical.charge.refunded.v1]
permissions: [fin:medical:read, fin:medical:write, fin:medical:charge, fin:medical:refund, fin:medical:refund:approve, fin:medical:catalog:write, fin:medical:audit]
feature_flags:
  - { key: fin.medical.refund_approval_threshold, default: "500" }
  - { key: fin.medical.allow_mixed_payment, default: "true" }
data_scope_dimensions: [legal_entity, campus]
```

安装：`PROVISION_EXTENSION_SCHEMA` 建 `fin_med_*` 扩展表（宿主 schema，前缀隔离，**不 ALTER 内核表**）；`BOOTSTRAP_MASTER_DATA` 导入收费项目样例与价表；`APPLY_DATA_SCOPE` 下发院区。

### 11.3 连接器

| 连接器 | 用途 | 降级 |
| --- | --- | --- |
| `bank-enterprise` / 聚合支付（C3） | 扫码、银行卡、退款 | 仅现金收费 + 手工登记流水，页面标注 |
| `e-invoice`（C2） | 电子票据开具、红冲 | 手工票号登记，票据状态人工维护 |
| `insurance-platform`（C3） | 个人账户支付、基金结算（V01b） | 全自费试算 + 线下结算 |

### 11.4 合规与财务

- 收费单、支付流水、退费单一经产生不得物理删除；冲正走反向单据。
- 日结后修改必须反结账并留痕，权限独立（`FINANCE_AUDITOR`）。
- 金额计算全链路 `BigDecimal`，禁止浮点；尾差规则固定且可配置。
- 收费数据属于财务与患者双重敏感：导出需审批，页面默认脱敏患者证件号。
