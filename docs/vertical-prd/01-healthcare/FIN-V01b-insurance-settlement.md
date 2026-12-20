# FIN-V01b · 医保结算、申报与回款对账

> 模块：`FIN-V01b`（`FIN-V01` 的医保子域）｜交付形态：`EXT`（FIN）+ `CON`（医保平台）｜优先级：P0｜core 能力：`medical.insurance.settlement`
> 上游：`industry-matrix/02-gap-module-catalog.md` §1 FIN-V01｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> 边界：医保目录匹配、结算清单、基金/个人分段、申报批次、回款与差异对账；DRG/DIP 只做模拟与字段预留。

---

## 1. 范围与边界

### 1.1 目标

1. 维护本地医保目录与政策版本（按参保地 + 生效期），支持甲/乙/丙类、自付比例、限价、限定适应症备注。
2. 依据一次就诊的收费明细生成医保结算清单，计算统筹基金、个人账户、个人自付、自费四段金额。
3. 支持预结算（收费前告知）、正式结算（收费后确认）、整单撤销与重结。
4. 按周期生成申报批次，提交医保平台，登记受理结果；回款到账后按结算单核销，差异登记与处理。
5. 提供 DRG/DIP 分组模拟（只读、用于经营分析），不参与实际结算。

### 1.2 不做

- 不做医保政策解释与逐地市规则全覆盖；MVP 支持「普通门诊 + 本地目录 + 按项目付费」，差异通过配置与连接器解决。
- 不做医保医师/药店资格申报、异地就医备案（CAND）。
- 不做 DRG/DIP 实际付费清算（只做模拟与预留字段）。
- 不做医保基金财务核算（由 P0-4 总账按凭证处理）。

---

## 2. 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `CLN_INSURANCE_OFFICER` | `fin:medical:read`、`fin:medical:settle`、`fin:medical:claim`、`fin:medical:reconcile` | 全院区 | 结算、申报、对账 |
| `FINANCE_MANAGER` | 同上 + `fin:medical:catalog:write` | 全院区 | 目录与政策版本维护 |
| `CLN_CASHIER` | `fin:medical:read`、`fin:medical:settle:preview` | 本院区 | 预结算告知 |
| `FINANCE_AUDITOR`（新增） | `fin:medical:read`、`fin:medical:audit` | 全院区 | 结算稽核 |
| `TENANT_ADMIN` | 全部 | 全院区 | 参保地/政策参数配置 |

新增权限码：`fin:medical:settle`、`fin:medical:settle:preview`、`fin:medical:claim`、`fin:medical:reconcile`。

---

## 3. 主流程

### 3.1 目录与政策版本

1. 财务/医保专员导入本地医保目录（药品、诊疗、耗材）与政策参数（起付线、封顶线、报销比例、乙类自付比例）。
2. `POST /api/fin/medical/insurance-catalogs` 生成政策版本（`region_code + policy_version + effective_from`）。
3. 收费项目与目录项的映射：`POST /api/fin/medical/items/{id}/insurance-mapping`，一项目可对应多参保地目录（按 `region_code` 区分）。
4. 版本生效后旧版本只读；历史结算按结算时版本追溯。

### 3.2 预结算（收费前）

1. 收费员触发试算（`FIN-V01a` 调用）→ `POST /api/fin/medical/settlements/preview`。
2. 服务端按明细逐项匹配目录：命中甲类按比例、乙类先自付、丙类/自费全额自付；计算起付线与封顶。
3. 返回四段金额与逐项说明；不落正式结算单（可落 `preview_log`）。
4. 医保平台可用时调用其试算接口校验；不可用时用本地规则并标注「本地试算」。

### 3.3 正式结算

1. 收费单收款完成（`fl.fin.medical.charge.paid.v1`）→ 自动创建结算单 `DRAFT`。
2. `POST /api/fin/medical/settlements/{id}/confirm`：调用医保平台结算接口（C3），获取基金支付金额与平台流水号。
3. 平台成功 → 结算单 `CONFIRMED`，回写收费单 `insuranceAmount`，发布 `fl.fin.medical.settlement.confirmed.v1`。
4. 平台失败 → 结算单 `FAILED`，保留错误码与报文；支持重试（同一 `settlement_no` 幂等）或转线下结算。
5. 撤销：`POST /api/fin/medical/settlements/{id}/void`（需授权），平台撤单成功后方可重结。

### 3.4 申报

1. 按周期（日/周/月）选择已确认结算单，生成申报批次 `POST /api/fin/medical/claims`。
2. 校验：结算单未申报、金额合计一致、无未处理撤销。
3. 提交 `POST /api/fin/medical/claims/{id}/submit`：上传结算清单，平台返回批次号与受理状态；批次 `SUBMITTED → ACCEPTED/REJECTED`。
4. 发布 `fl.fin.medical.claim.submitted.v1`；被拒批次可修正后重新提交（新批次，不复用原批次号）。

### 3.5 回款与对账

1. 财务登记回款 `POST /api/fin/medical/receipts`（金额、到账日、银行流水、对应批次）。
2. 系统按「批次 → 结算单」自动核销；无法匹配的进入「未认领回款」。
3. 差异：`GET /api/fin/medical/recon/diffs` 展示扣款、拒付、金额不符；`POST /api/fin/medical/recon/diffs/{id}/resolve` 登记原因（政策扣款/明细错误/平台差异）并处理（补申报/冲红/自认损失）。
4. 对账完成发布 `fl.fin.medical.claim.reconciled.v1`；差异率纳入验收指标。

### 3.6 DRG/DIP 模拟

`GET /api/fin/medical/drg/simulate?visitId=` 返回模拟病组、权重、预估支付与按项目付费对比；**不写结算单**，仅用于经营分析与谈判。MVP 使用本地病组表或连接器返回，缺数据时返回 `NOT_AVAILABLE`。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 目录未匹配 | 项目无对应医保编码 | 标记自费，收费台提示；可手工指定目录 | 否 | `FL240611` |
| E2 | 政策版本缺失 | 参保地无生效版本 | 拒绝正式结算，允许本地试算 | 是 | `FL240612` |
| E3 | 平台结算失败 | 返回业务错误 | 结算单 `FAILED`，记录码与报文，可重试 | 是 | `FL240711` |
| E4 | 重复结算 | 同一收费单已有有效结算 | 返回已有结算单 | 是 | `FL240211` |
| E5 | 重复申报 | 结算单已在申报批次 | 拒绝并列出批次 | 是 | `FL240212` |
| E6 | 申报金额不符 | 批次合计 ≠ 结算单合计 | 拒绝提交 | 是 | `FL240613` |
| E7 | 回款金额不符 | 到账 < 申报 | 生成差异单，进入差异处理 | 否 | — |
| E8 | 撤销已申报结算 | 结算单在已提交批次 | 拒绝，需先撤回批次 | 是 | `FL240213` |
| E9 | 平台不可用 | 超时/熔断 | 转线下结算，登记平台流水后补录 | 否 | `FL240711` |
| E10 | 并发确认 | 两终端同时确认 | 乐观锁，仅一次生效 | 是 | `FL240311` |
| E11 | 跨参保地结算 | 患者参保地与院区政策不符 | 按患者参保地目录，缺失则拒绝并提示 | 是 | `FL240614` |

---

## 5. 状态机

### 5.1 结算单 `fin_med_settlement`

| 状态 | 含义 | 允许动作 | 迁移 |
| --- | --- | --- | --- |
| `DRAFT` | 已生成待确认 | 确认、删除 | `CONFIRMED`、`FAILED` |
| `CONFIRMED` | 平台结算成功 | 申报、撤销 | `CLAIMED`、`VOIDED` |
| `FAILED` | 平台结算失败 | 重试、转线下、删除 | `CONFIRMED`、`VOIDED` |
| `CLAIMED` | 已进入申报批次 | 对账 | `RECONCILED` |
| `RECONCILED` | 回款核销完成 | 只读 | — |
| `VOIDED` | 已撤销 | 只读 | — |

非法迁移（如 `RECONCILED → VOIDED`、`VOIDED → CONFIRMED`）返回 `FL240214`。

### 5.2 申报批次 `fin_med_claim`

`DRAFT → SUBMITTED → ACCEPTED → RECONCILED`；`SUBMITTED → REJECTED`（可修正后新建批次）；`DRAFT/SUBMITTED → CANCELLED`（未受理）。非法迁移 `FL240215`。

### 5.3 差异单 `fin_med_recon_diff`

`OPEN → PROCESSING → RESOLVED`；`OPEN → WRITTEN_OFF`（自认损失，需审批）。处理必须留原因与凭证。

---

## 6. 核心实体与字段

### 6.1 `fin_med_insurance_catalog`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `region_code` | varchar(12) | 是 | 参保地行政区划 |
| `policy_version` | varchar(32) | 是 | 政策版本号 |
| `catalog_type` | varchar(16) | 是 | `DRUG/TREATMENT/MATERIAL` |
| `insurance_code` | varchar(64) | 是 | 医保编码 |
| `item_code` | varchar(32) | 否 | 本地收费项目编码（映射） |
| `reimburse_grade` | varchar(8) | 是 | `A/B/C/SELF` |
| `self_pay_ratio` | numeric(10,6) | 是 | 乙类先自付比例 |
| `limit_amount` | numeric(20,4) | 否 | 限价 |
| `effective_from` / `effective_to` | date | 是 | 生效区间 |
| `status` | varchar(16) | 是 | `ACTIVE/INACTIVE` |

唯一：`UNIQUE(tenant_id, region_code, policy_version, catalog_type, insurance_code)`。

### 6.2 `fin_med_settlement` / `fin_med_settlement_line`

`fin_med_settlement`：`id`(`stl_`)、`settlement_no`、`visit_id`、`charge_id`、`patient_id`、`region_code`、`policy_version`、`insurance_type`、`total_amount`、`fund_amount`（统筹）、`account_amount`（个人账户）、`self_pay_amount`（自付）、`self_fund_amount`（自费）、`deductible_amount`（起付线）、`reimburse_ratio`、`platform_serial`、`status`、`settled_at`、`void_reason`、`revision`。
`fin_med_settlement_line`：`settlement_id`、`charge_line_id`、`insurance_code`、`grade`、`amount`、`fund_amount`、`self_pay_amount`、`self_fund_amount`、`reject_reason`。

### 6.3 `fin_med_claim` / `fin_med_claim_line`

`fin_med_claim`：`id`(`clm_`)、`claim_no`、`period_start`/`period_end`、`region_code`、`settlement_count`、`total_amount`、`fund_amount`、`status`、`platform_batch_no`、`submitted_at`、`accepted_at`、`reject_reason`、`idempotency_key`。
`fin_med_claim_line`：`claim_id`、`settlement_id`、`amount`、`fund_amount`、`status`。

### 6.4 `fin_med_receipt` / `fin_med_recon_diff`

`fin_med_receipt`：`id`、`receipt_no`、`claim_id`、`amount`、`received_date`、`bank_reference`、`unallocated_amount`、`status`。
`fin_med_recon_diff`：`id`、`claim_id`、`settlement_id`、`diff_type`(`SHORT_PAY/REJECT/AMOUNT_MISMATCH/OTHER`)、`diff_amount`、`reason`、`status`、`resolved_by`、`resolved_at`、`voucher_ref`。

### 6.5 `fin_med_drg_group`（预留）

`id`、`region_code`、`drg_code`、`drg_name`、`weight`、`rate`、`effective_from`、`effective_to`。只读，供模拟。

SoR：医保目录、结算、申报、回款在 FIN；收费明细在 FIN-V01a；诊断与手术编码来自 CLN-V03（事件携带 ICD 编码，不跨库读）。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/fin/medical/insurance-catalogs` | `fin:medical:read` | — | 目录查询（参保地/版本/类型） |
| POST | `/api/fin/medical/insurance-catalogs` | `fin:medical:catalog:write` | `Idempotency-Key` | 导入/新增政策版本 |
| POST | `/api/fin/medical/items/{itemId}/insurance-mapping` | `fin:medical:catalog:write` | `Idempotency-Key` | 项目-目录映射 |
| POST | `/api/fin/medical/settlements/preview` | `fin:medical:settle:preview` | — | 预结算（不落库） |
| POST | `/api/fin/medical/settlements` | `fin:medical:settle` | `Idempotency-Key` | 创建结算单 |
| GET | `/api/fin/medical/settlements` | `fin:medical:read` | — | 结算单列表 |
| GET | `/api/fin/medical/settlements/{settlementId}` | `fin:medical:read` | — | 详情（分段与逐项） |
| POST | `/api/fin/medical/settlements/{settlementId}/confirm` | `fin:medical:settle` | `Idempotency-Key` | 正式结算 |
| POST | `/api/fin/medical/settlements/{settlementId}/void` | `fin:medical:settle` | — | 撤销 |
| POST | `/api/fin/medical/claims` | `fin:medical:claim` | `Idempotency-Key` | 生成申报批次 |
| POST | `/api/fin/medical/claims/{claimId}/submit` | `fin:medical:claim` | `Idempotency-Key` | 提交申报 |
| GET | `/api/fin/medical/claims/{claimId}` | `fin:medical:read` | — | 批次详情/受理结果 |
| POST | `/api/fin/medical/receipts` | `fin:medical:reconcile` | `Idempotency-Key` | 登记回款 |
| GET | `/api/fin/medical/recon/diffs` | `fin:medical:reconcile` | — | 差异列表 |
| POST | `/api/fin/medical/recon/diffs/{diffId}/resolve` | `fin:medical:reconcile` | — | 处理差异 |
| GET | `/api/fin/medical/drg/simulate` | `fin:medical:read` | — | DRG/DIP 模拟 |

### 7.1 预结算请求/响应

请求：`{ "visitId": "vis_...", "chargeId": "chg_...", "regionCode": "110100", "policyVersion": "2026Q4" }`
响应：

```json
{ "preview": true, "totalAmount": "100.0000", "fundAmount": "55.0000", "accountAmount": "5.0000",
  "selfPayAmount": "25.0000", "selfFundAmount": "15.0000", "deductibleAmount": "0.0000",
  "reimburseRatio": 0.55,
  "lines": [ { "chargeLineId": "chl_...", "insuranceCode": "XA01...", "grade": "B",
               "amount": "35.0000", "fundAmount": "21.0000", "selfPayAmount": "7.0000",
               "selfFundAmount": "7.0000", "rejectReason": null } ],
  "source": "LOCAL_RULE|PLATFORM" }
```

### 7.2 正式结算响应

`{ "settlementId", "settlementNo", "status": "CONFIRMED", "fundAmount": "55.0000", "accountAmount": "5.0000", "selfPayAmount": "25.0000", "selfFundAmount": "15.0000", "platformSerial": "YB2026...", "settledAt": "..." }`

### 7.3 申报提交响应

`{ "claimId", "claimNo", "status": "SUBMITTED", "settlementCount": 128, "totalAmount": "12800.0000", "fundAmount": "7040.0000", "platformBatchNo": "PC20261220001", "submittedAt": "..." }`

### 7.4 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL240111` | 400 | 参保地/政策版本/金额参数非法 |
| `FL240211` | 409 | 重复结算（已有有效结算单） |
| `FL240212` | 409 | 重复申报/结算单已在批次 |
| `FL240213` | 409 | 已申报结算不可撤销 |
| `FL240214` | 409 | 结算单状态迁移不允许 |
| `FL240215` | 409 | 申报批次状态迁移不允许 |
| `FL240311` | 409 | 乐观锁冲突（并发确认/申报） |
| `FL240411` | 403 | 无结算/申报权限或跨参保地 |
| `FL240511` | 404 | 结算单/批次/差异单不存在 |
| `FL240611` | 422 | 目录未匹配（降级自费） |
| `FL240612` | 422 | 政策版本缺失 |
| `FL240613` | 422 | 申报金额与结算合计不符 |
| `FL240614` | 422 | 参保地与政策不匹配 |
| `FL240711` | 503 | 医保平台不可用 |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.fin.medical.settlement.confirmed.v1` | 正式结算成功 | `settlementId`、`settlementNo`、`visitId`、`chargeId`、`fundAmount`、`accountAmount`、`selfPayAmount`、`selfFundAmount`、`policyVersion`、`revision`、`effectiveAt` | FIN-V01a、P0-4、BI-V01 | 蓝图已列 |
| `fl.fin.medical.settlement.voided.v1` | 撤销结算 | `settlementId`、`reason`、`revision` | FIN-V01a、BI | 新增待登记 |
| `fl.fin.medical.claim.submitted.v1` | 申报提交 | `claimId`、`claimNo`、`periodStart`、`periodEnd`、`settlementCount`、`totalAmount`、`fundAmount`、`revision` | BI、财务 | 蓝图已列 |
| `fl.fin.medical.claim.reconciled.v1` | 对账完成 | `claimId`、`receiptId`、`receivedAmount`、`diffAmount`、`diffCount`、`revision` | P0-4、BI | 蓝图已列 |

事件不含患者身份明文与诊断全文；金额字符串化；`effectiveAt` 取结算业务日期，支持跨月申报归属。

---

## 9. 页面清单

应用：`fl-fin-insurance`，入口 `/apps/fin?tab=insurance`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `settlement_desk` | 医保结算台 | `?tab=insurance&iv=desk` | `fin:medical:settle` | 预结算、正式结算、撤销 | 平台不可用、目录未匹配 |
| `settlement_list` | 结算单 | `?tab=insurance&iv=list` | `fin:medical:read` | 筛选、查看分段、导出 | 空态、失败原因 |
| `claim_batch` | 申报批次 | `?tab=insurance&iv=claims` | `fin:medical:claim` | 生成批次、提交、查看受理 | 被拒原因、重复提交拦截 |
| `receipt_recon` | 回款与对账 | `?tab=insurance&iv=recon` | `fin:medical:reconcile` | 登记回款、自动核销、差异处理 | 未认领回款、差异必填原因 |
| `catalog_admin` | 医保目录 | `?tab=insurance&iv=catalog` | `fin:medical:catalog:write` | 导入、映射、版本生效 | 版本冲突、生效期重叠 |
| `drg_simulator` | DRG/DIP 模拟 | `?tab=insurance&iv=drg` | `fin:medical:read` | 选择就诊、查看模拟 | 病组缺失提示 |

结算台要求：预结算结果按「基金 / 个人账户 / 自付 / 自费」四色展示；逐项可展开查看拒付原因；平台失败时保留报文摘要与 requestId。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 100 元明细，政策比例 55% | 预结算 | 基金 55、个人账户 5、自付 25、自费 15，四段合计 = 100 |
| A2 | 同一收费单 | 重复正式结算 | 返回已有结算单，`FL240211`，不重复调用平台 |
| A3 | 平台返回业务失败 | 正式结算 | 结算单 `FAILED`，保留错误码与报文，可重试成功 |
| A4 | 128 张结算单 | 生成并提交申报 | 批次合计一致，平台批次号回写，事件已发 |
| A5 | 已提交批次的结算单 | 撤销 | `FL240213` |
| A6 | 回款少于申报 | 登记回款 | 自动核销 + 生成差异单，差异可处理并留痕 |
| A7 | 目录未匹配项目 | 预结算 | 标记自费并可手工指定，不阻断收费 |
| A8 | 政策版本缺失 | 正式结算 | `FL240612`，允许本地试算 |
| A9 | 医保平台断连 | 结算 | 转线下登记，恢复后补录平台流水，金额一致 |
| A10 | 20 例真实结算单 | 比对 | 基金/个人分段差异 ≤ 0.5%，差异均有原因 |
| A11 | 跨参保地患者 | 结算 | 按参保地目录；无版本时 `FL240614` |
| A12 | 并发确认同一结算单 | 两终端 | 仅一次成功，另一次 `FL240311` |

---

## 11. 依赖关系

### 11.1 业务单元与模块

| 依赖 | 用途 | 未开通/未交付 |
| --- | --- | --- |
| `FIN-V01a` | 收费明细、收费单、支付 | 阻断（无明细可结算） |
| `CLN-V03` | 诊断 ICD 编码（事件携带） | 影响病种与目录限定，普通门诊可降级 |
| P1-3 应收与收入 | 医保应收与回款核销 | 未开通时只做结算台账，需声明 |
| P0-4 财务会计（总账） | 医保收入与应收凭证 | 可降级手工凭证 |
| P1-6 税务与发票 | 自费部分开票 | 可手工 |
| PLT-V04 | 医保连接器框架 | 未交付只能线下结算 |

### 11.2 套件工厂

```yaml
code: FIN-V01b
name: 医保结算与申报对账
version: 1.0.0
host_domain: FIN
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
requires_units: [P0-4, P1-3, P1-6]
requires_extensions: [FIN-V01a, CLN-V03]
optional_connectors: [insurance-platform]   # 套件清单内声明 required: true（医保客户）
entities: [fin_med_insurance_catalog, fin_med_settlement, fin_med_settlement_line, fin_med_claim, fin_med_claim_line, fin_med_receipt, fin_med_recon_diff, fin_med_drg_group]
apis: [POST /api/fin/medical/settlements/{id}/confirm, POST /api/fin/medical/claims, POST /api/fin/medical/receipts]
events: [fl.fin.medical.settlement.confirmed.v1, fl.fin.medical.claim.submitted.v1, fl.fin.medical.claim.reconciled.v1]
permissions: [fin:medical:settle, fin:medical:settle:preview, fin:medical:claim, fin:medical:reconcile]
feature_flags:
  - { key: fin.medical.insurance.offline_mode, default: "false" }
  - { key: fin.medical.claim.period, default: "MONTHLY" }
data_scope_dimensions: [legal_entity, campus]
```

安装：`BIND_CONNECTORS` 绑定医保平台（未就绪标记待配置）；`BOOTSTRAP_MASTER_DATA` 导入参保地、目录样例与政策参数；`APPLY_DATA_SCOPE` 下发院区。

### 11.3 连接器

`insurance-platform`（C3，必需）：目录下载、试算、结算、撤单、申报、回款文件。

| 能力 | 方向 | 幂等键 | 降级 |
| --- | --- | --- | --- |
| 目录/政策下载 | 入站 | `region_code + policy_version` | 使用本地目录并标注版本 |
| 预结算/正式结算 | 双向 | `settlement_no` | 线下结算 + 手工补录流水 |
| 申报上传/受理 | 出站 | `claim_no` | 线下报送 + 结果手工登记 |
| 回款文件 | 入站 | `bank_reference` | 手工登记回款 |

连接器只做协议与映射，结算金额以平台返回为准；本地只保留请求/响应摘要与流水号，不保存患者敏感明文。

### 11.4 合规

医保结算数据涉及基金监管：所有结算、撤销、申报、回款、差异处理必须留操作人、时间、报文摘要与凭证引用；数据保留期按当地医保要求（不少于 5 年），禁止物理删除。
