# CLN-V03 · 医嘱、处方与门诊电子病历

> 模块：`CLN-V03`｜交付形态：`DOM`（`fl-biz-cln`）｜优先级：P0｜core 能力：`outpatient.order_emr`
> 上游：`industry-matrix/02-gap-module-catalog.md` §11｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> 边界：门诊医嘱、处方与门诊病历文书；不含住院医嘱、护理记录、病案首页、ICD 质控（P1 的 CLN-V06）。

---

## 1. 范围与边界

### 1.1 目标

1. 医生在一次就诊内开立检查、检验、处置、治疗、处方医嘱，支持套餐/模板与批量提交。
2. 医嘱与收费项目一一映射，提交后即可生成待收费明细（`FIN-V01a`）。
3. 门诊病历按模板书写，支持主诉、现病史、既往史、体格检查、诊断（ICD-10）、处理意见；签名后不可直接修改，只能修订并留痕。
4. 处方签名后进入药房发药流程，发药调用 SCM-03 扣减库存；检验/检查申请通过连接器推送 LIS/PACS，结果回写为只读附件。

### 1.2 不做

- 住院医嘱、长期/临时医嘱闭环、护理执行单（二期）。
- 审方与合理用药规则引擎（CAND，MVP 只做「药师驳回」人工环节）。
- 病案首页、ICD 编码质控、医保结算清单（分别属 CLN-V06、FIN-V01b）。
- 电子签名的 CA 建设（复用平台签章；无 CA 时二次确认 + 留痕）。

---

## 2. 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `CLN_DOCTOR` | `cln:order:read/write/cancel`、`cln:prescription:issue`、`cln:emr:read/write/sign` | 本人接诊患者 | 开医嘱、写病历、签名 |
| `CLN_NURSE` | `cln:order:read/execute`、`cln:emr:read` | 本科室 | 执行处置/治疗医嘱 |
| `CLN_PHARMACIST` | `cln:order:read`、`cln:prescription:dispense`、`scm:inventory:read` | 药房 | 审方驳回、发药 |
| `CLN_MEDICAL_DIRECTOR` | `cln:emr:read`、`cln:order:read` | 全院区 | 病历质控（只读） |
| `CLN_LIS_TECH` / `CLN_PACS_TECH`（新增） | `cln:lis:read/write`、`cln:pacs:read/write` | 医技科室 | 结果录入与报告发布（连接器不可用时手工） |
| `TENANT_ADMIN` | 全部 | 全院区 | 模板与字典配置 |

新增权限码：`cln:order:execute`、`cln:prescription:issue`、`cln:prescription:dispense`、`cln:emr:sign`。

---

## 3. 主流程

### 3.1 开医嘱

1. 医生在就诊工作台选择「医嘱」→ 选择类型（检查/检验/处置/治疗/处方）→ 检索项目（收费项目库，`FIN-V01a` 提供）。
2. 处方需录入药品、规格、剂量、频次、途径、天数、数量；系统校验药品与诊断禁忌仅做**提示**（不做强制，避免误拦）。
3. `POST /api/cln/orders` 支持批量（一次最多 50 条），默认 `DRAFT`。
4. `POST /api/cln/orders/{id}/submit` 或批量提交：`DRAFT → SUBMITTED`，生成收费明细（调用 `FIN-V01a POST /api/fin/medical/charges/draft-lines`），发布 `fl.cln.order.created.v1`。
5. 检查/检验申请由连接器拉取（`lis-generic`/`pacs-dicom`）或由医技手工接收。

### 3.2 执行与结果

1. 处置/治疗医嘱由护士执行：`POST /api/cln/orders/{id}/execute`，记录执行人、时间、备注；`SUBMITTED → EXECUTING → EXECUTED`。
2. 检验/检查：连接器回写结果（`POST /api/cln/lis/results`、`POST /api/cln/pacs/reports`），医嘱置 `EXECUTED`，结果以只读附件挂到就诊与病历。
3. 停嘱：`POST /api/cln/orders/{id}/stop`，仅未执行医嘱可停；已执行需退费走 `FIN-V01a` 作废/退费。

### 3.3 处方与发药

1. 处方医嘱提交后生成 `cln_prescription`（`rx_no`），状态 `ISSUED`（随病历签名生效；未签名前为 `PENDING_SIGN`）。
2. 药师审方：`POST /api/cln/prescriptions/{id}/reject`（理由必填）→ `REJECTED`，医生需作废重开；`POST /api/cln/prescriptions/{id}/verify` → `VERIFIED`。
3. 发药：`POST /api/cln/prescriptions/{id}/dispense`，调用 SCM-03 出库（`POST /api/scm/stocks/issue`，来源 `CLN_PRESCRIPTION`），成功后 `DISPENSED`；库存不足返回缺药明细。
4. 发布 `fl.cln.prescription.issued.v1`（签名生效）与 `fl.cln.prescription.dispensed.v1`（发药完成）。

### 3.4 门诊病历

1. 医生选择模板（科室默认模板）创建病历 `POST /api/cln/emr/documents`（`DRAFT`）。
2. 书写主诉、现病史、既往史、体格检查、诊断、处理意见；自动带入分诊体征与本次医嘱摘要。
3. 保存草稿 `PUT /api/cln/emr/documents/{id}`（每次保存 `revision+1`，保留历史版本）。
4. 签名 `POST /api/cln/emr/documents/{id}/sign`：校验诊断非空、医生与接诊医生一致、病历归属就诊 `IN_PROGRESS`；`DRAFT → SIGNED`，写 `signature_hash`（内容摘要 + 医生 ID + 时间），发布 `fl.cln.emr.signed.v1`。
5. 签名后修改：`POST /api/cln/emr/documents/{id}/amend` 生成新版本（`revision+1`，`amended_from` 指向原版本），原版本保留；需填写修订理由。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 就诊已结束开医嘱 | `visit.status != IN_PROGRESS` | 拒绝 | 是 | `FL210231` |
| E2 | 收费项目不可用/停用 | 项目 `status != ACTIVE` | 拒绝该行，其余可提交 | 部分 | `FL210232` |
| E3 | 药品库存不足 | 发药时库存 < 数量 | 返回缺药明细，处方保持 `VERIFIED` | 是 | `FL210631` |
| E4 | 处方未签名即发药 | `prescription.status=PENDING_SIGN` | 拒绝 | 是 | `FL210233` |
| E5 | 病历重复签名 | 已 `SIGNED` | 返回当前签名信息，不重复签 | 否 | — |
| E6 | 病历内容为空签名 | 诊断或主诉为空 | 拒绝 | 是 | `FL210632` |
| E7 | 非接诊医生签名 | `doctor_id` 不一致 | 拒绝（主任代签需授权标记） | 是 | `FL210431` |
| E8 | 已执行医嘱作废 | `status=EXECUTED` | 拒绝，提示走退费/退药 | 是 | `FL210234` |
| E9 | LIS/PACS 连接器不可用 | 推送失败 | 医嘱保持 `SUBMITTED`，手工录入结果 | 否 | `FL210731` |
| E10 | 收费明细生成失败 | FIN-V01a 不可用 | 医嘱提交成功，明细待生成，定时补偿 | 否 | `FL210731` |
| E11 | 并发签名/修订 | 版本不一致 | `FL210331`，刷新后重试 | 是 | `FL210331` |

---

## 5. 状态机

### 5.1 医嘱 `cln_order`

| 状态 | 允许动作 | 迁移 | 事件 |
| --- | --- | --- | --- |
| `DRAFT` | 编辑、提交、删除 | `SUBMITTED` | — |
| `SUBMITTED` | 执行、停嘱、作废 | `EXECUTING`、`STOPPED`、`CANCELLED` | `order.created` |
| `EXECUTING` | 完成执行、异常终止 | `EXECUTED`、`STOPPED` | — |
| `EXECUTED` | 只读（退费走 FIN） | — | `order.executed` |
| `STOPPED` | 只读 | — | `order.stopped`（新增） |
| `CANCELLED` | 只读 | — | `order.cancelled`（新增） |

### 5.2 处方 `cln_prescription`

`PENDING_SIGN → ISSUED → VERIFIED → DISPENSED`；分支 `ISSUED/VERIFIED → REJECTED`（药师驳回）、`PENDING_SIGN/ISSUED → CANCELLED`（医生作废）、`DISPENSED → RETURNED`（退药，需关联退费）。非法迁移 `FL210235`。

### 5.3 病历 `cln_emr_document`

`DRAFT → SIGNED → AMENDED`（新版本仍为 `SIGNED`，`revision+1`）；`ARCHIVED`（就诊结束 7 天后自动归档，只读）。非法迁移 `FL210236`。

---

## 6. 核心实体与字段

### 6.1 `cln_order`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `ord_` |
| `order_no` | varchar(40) | 是 | `ORD{yyyyMMdd}{6 位}`，唯一 |
| `visit_id` / `patient_id` / `doctor_id` | char(26) | 是 | |
| `order_type` | varchar(24) | 是 | `LAB/EXAM/PROCEDURE/TREATMENT/PRESCRIPTION` |
| `priority` | varchar(16) | 是 | `STAT/URGENT/ROUTINE` |
| `charge_item_id` | char(26) | 是 | 收费项目（FIN 主数据副本，只读） |
| `item_name` / `spec` / `unit` | varchar | 是 | 快照 |
| `quantity` | numeric(20,4) | 是 | |
| `dosage` / `dosage_unit` / `frequency` / `route` / `days` | varchar / numeric | 处方必填 | |
| `amount` | numeric(20,4) | 是 | 单价 × 数量快照 |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `clinical_note` | varchar(500) | 否 | 临床备注 |
| `executed_at` / `executed_by` | timestamptz / char(26) | 否 | |
| `stop_reason` / `cancel_reason` | varchar(200) | 否 | |
| `revision` | integer | 是 | 与事件对齐 |

索引：`UNIQUE(tenant_id, order_no)`、`INDEX(tenant_id, visit_id, status)`、`INDEX(tenant_id, patient_id, created_at DESC)`。

### 6.2 `cln_order_execution`

`id`、`order_id`、`executed_by`、`executed_at`、`execution_note`、`result_ref`（LIS 报告号/PACS studyId）、`result_status`（`PENDING/RECEIVED/FAILED`）、`attachment`(jsonb 文件元数据)。

### 6.3 `cln_emr_document`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `emr_` |
| `visit_id` / `patient_id` / `doctor_id` | char(26) | 是 | |
| `template_id` | char(26) | 否 | 模板 |
| `chief_complaint` | varchar(500) | 是 | 主诉 |
| `present_illness` | text | 是 | 现病史 |
| `past_history` | text | 否 | 既往史 |
| `physical_exam` | text | 否 | 体格检查（自动带入分诊体征） |
| `diagnosis` | jsonb | 是 | `[{icdCode, icdName, type, certainty}]` |
| `treatment_plan` | text | 否 | 处理意见 |
| `status` | varchar(16) | 是 | 见 §5.3 |
| `signed_at` / `signed_by` | timestamptz / char(26) | 否 | |
| `signature_hash` | char(64) | 否 | 内容 + 医生 + 时间摘要 |
| `amended_from` | char(26) | 否 | 修订来源 |
| `amend_reason` | varchar(200) | 否 | 修订理由 |
| `revision` | integer | 是 | 每次保存 +1 |

### 6.4 `cln_prescription` / `cln_prescription_item`

`cln_prescription`：`id`(`rx_`)、`rx_no`、`visit_id`、`patient_id`、`doctor_id`、`order_id`、`status`、`total_amount`、`verified_by`、`dispensed_by`、`dispensed_at`、`reject_reason`、`revision`。
`cln_prescription_item`：`id`、`prescription_id`、`order_id`、`drug_id`、`drug_name`、`spec`、`dosage`、`frequency`、`route`、`days`、`quantity`、`unit`、`unit_price`、`amount`。

### 6.5 `cln_emr_template`

`id`、`tenant_id`、`department_id`、`name`、`doc_type`、`schema`(jsonb，字段定义与必填)、`is_default`、`status`、`version`。
主数据由套件 `BOOTSTRAP_MASTER_DATA` 导入科室默认模板；租户可改，但模板结构变更需版本化，历史病历按创建时模板渲染。

SoR：医嘱、处方、病历均在 CLN；收费项目主数据 SoR 在 FIN-V01a，CLN 只存快照 `charge_item_id` 与名称；药品主数据 SoR 在 SCM，CLN 存 `drug_id` 与名称快照。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/api/cln/orders` | `cln:order:write` | `Idempotency-Key` | 批量开医嘱（≤50 行） |
| GET | `/api/cln/orders` | `cln:order:read` | — | 按就诊/患者/状态查询 |
| POST | `/api/cln/orders/{orderId}/submit` | `cln:order:write` | — | 提交（生成待收费明细） |
| POST | `/api/cln/orders/{orderId}/execute` | `cln:order:execute` | — | 执行（处置/治疗） |
| POST | `/api/cln/orders/{orderId}/stop` | `cln:order:write` | — | 停嘱 |
| POST | `/api/cln/orders/{orderId}/cancel` | `cln:order:cancel` | — | 作废 |
| POST | `/api/cln/emr/documents` | `cln:emr:write` | `Idempotency-Key` | 创建病历草稿 |
| GET | `/api/cln/emr/documents/{documentId}` | `cln:emr:read` | — | 读取（含历史版本） |
| PUT | `/api/cln/emr/documents/{documentId}` | `cln:emr:write` | 乐观锁 `version` | 保存草稿 |
| POST | `/api/cln/emr/documents/{documentId}/sign` | `cln:emr:sign` | `Idempotency-Key` | 签名 |
| POST | `/api/cln/emr/documents/{documentId}/amend` | `cln:emr:write` | `Idempotency-Key` | 修订 |
| GET | `/api/cln/emr/templates` | `cln:emr:read` | — | 模板列表 |
| POST | `/api/cln/prescriptions/{prescriptionId}/verify` | `cln:prescription:dispense` | — | 药师审核通过 |
| POST | `/api/cln/prescriptions/{prescriptionId}/reject` | `cln:prescription:dispense` | — | 药师驳回 |
| POST | `/api/cln/prescriptions/{prescriptionId}/dispense` | `cln:prescription:dispense` | `Idempotency-Key` | 发药（扣库存） |
| POST | `/api/cln/lis/results` | `cln:lis:write` | `Idempotency-Key` | 检验结果回写（连接器/手工） |
| POST | `/api/cln/pacs/reports` | `cln:pacs:write` | `Idempotency-Key` | 影像报告回写 |

### 7.1 批量医嘱请求

```json
{
  "visitId": "vis_01J9...",
  "orders": [
    { "orderType": "LAB", "chargeItemId": "mci_...", "itemName": "血常规", "quantity": 1, "unit": "次", "priority": "ROUTINE" },
    { "orderType": "PRESCRIPTION", "chargeItemId": "mci_...", "itemName": "苯磺酸氨氯地平片",
      "spec": "5mg*7片", "quantity": 2, "unit": "盒", "dosage": 5, "dosageUnit": "mg",
      "frequency": "QD", "route": "PO", "days": 14, "priority": "ROUTINE" }
  ]
}
```

响应：`{ "visitId", "created": [ { "orderId", "orderNo", "orderType", "status": "DRAFT", "amount": "35.6000" } ], "rejected": [] }`

### 7.2 病历签名响应

`{ "documentId", "status": "SIGNED", "signedAt", "signedBy", "signatureHash", "revision": 4, "prescriptionsIssued": 1 }`

### 7.3 发药请求/响应

请求：`{ "prescriptionId": "rx_...", "warehouseId": "wh_...", "items": [ { "itemId": "rxi_...", "quantity": 2 } ] }`
响应：`{ "prescriptionId", "status": "DISPENSED", "stockMovementId", "shortages": [] }`

### 7.4 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL210131` | 400 | 医嘱/病历参数非法（行数超限、剂量为空等） |
| `FL210231` | 409 | 就诊状态不允许开医嘱 |
| `FL210232` | 409 | 收费项目停用/不可用 |
| `FL210233` | 409 | 处方未签名/未审核，不可发药 |
| `FL210234` | 409 | 已执行医嘱不可作废 |
| `FL210235` | 409 | 处方状态迁移不允许 |
| `FL210236` | 409 | 病历状态迁移不允许 |
| `FL210331` | 409 | 乐观锁版本冲突 |
| `FL210431` | 403 | 非接诊医生/非本科室 |
| `FL210531` | 404 | 医嘱/病历/处方不存在 |
| `FL210631` | 422 | 库存不足/缺药 |
| `FL210632` | 422 | 病历必填内容缺失 |
| `FL210731` | 503 | LIS/PACS/收费/库存服务不可用 |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.cln.order.created.v1` | 医嘱提交 | `orderId`、`orderNo`、`visitId`、`patientId`、`orderType`、`chargeItemId`、`amount`、`revision` | FIN-V01a、LIS/PACS 连接器、BI | 蓝图已列 |
| `fl.cln.order.executed.v1` | 医嘱执行/结果回写 | `orderId`、`visitId`、`executedAt`、`resultStatus`、`revision` | FIN-V01a（可收费）、病历、BI | 新增待登记 |
| `fl.cln.order.stopped.v1` | 停嘱 | `orderId`、`reason`、`revision` | FIN-V01a、护士站 | 新增待登记 |
| `fl.cln.emr.signed.v1` | 病历签名 | `documentId`、`visitId`、`patientId`、`doctorId`、`diagnosis[]`、`signedAt`、`revision` | FIN-V01b、BI-V02、病案（P1） | 蓝图已列 |
| `fl.cln.prescription.issued.v1` | 处方生效 | `prescriptionId`、`rxNo`、`visitId`、`items[]`（药名/数量）、`revision` | 药房、SCM-03、BI | 蓝图已列 |
| `fl.cln.prescription.dispensed.v1` | 发药完成 | `prescriptionId`、`dispensedAt`、`stockMovementId`、`revision` | FIN-V01a、BI | 新增待登记 |

事件不得包含诊断全文与患者身份明文；`diagnosis` 只带 ICD 编码与名称。

---

## 9. 页面清单

应用：`fl-cln-emr`（医生站/病历/药房共用入口），`/apps/cln?tab=emr`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `doctor_workbench` | 医生工作台 | `?tab=emr&ev=workbench` | `cln:visit:read` | 接诊、开医嘱、写病历、结束 | 无患者空态、病历未签名提醒 |
| `order_entry` | 医嘱录入 | `?tab=emr&ev=orders&visitId={id}` | `cln:order:write` | 项目检索、模板、批量提交、停嘱 | 项目停用、提交失败回滚提示 |
| `emr_editor` | 病历编辑 | `?tab=emr&ev=doc&id={id}` | `cln:emr:write` | 模板、自动带入、保存、签名、修订 | 必填缺失、版本冲突 |
| `emr_view` | 病历查看/打印 | `?tab=emr&ev=view&id={id}` | `cln:emr:read` | 打印、查看历史版本、验签 | 无权限、已归档只读 |
| `pharmacy_desk` | 药房发药 | `?tab=emr&ev=pharmacy` | `cln:prescription:dispense` | 审方、驳回、发药、退药 | 缺药、未签名、库存不足 |
| `nurse_execution` | 护士执行 | `?tab=emr&ev=execution` | `cln:order:execute` | 执行确认、备注、异常 | 空态、已停嘱 |
| `template_admin` | 病历模板 | `?tab=emr&ev=templates` | `cln:emr:write` | 新建/复制/发布模板 | 结构校验失败 |

医生站要求：单次就诊内「开医嘱 → 写病历 → 签名 → 结束」不跳页；处方缺药、项目停用在提交前拦截并定位到行。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 就诊 `IN_PROGRESS` | 批量开 5 条医嘱并提交 | 生成 5 条医嘱与 5 条待收费明细，金额与项目单价一致 |
| A2 | 就诊已结束 | 开医嘱 | `FL210231` |
| A3 | 收费项目停用 | 提交该行 | 该行拒绝、其余成功，返回 `rejected[]` 与原因 |
| A4 | 病历草稿 | 保存 3 次 | `revision=3`，历史版本可查，内容不丢失 |
| A5 | 病历必填缺失 | 签名 | `FL210632`，定位缺失字段 |
| A6 | 已签名病历 | 直接 PUT 修改 | 拒绝；走 `amend` 生成新版本，原版本保留 |
| A7 | 处方未签名 | 发药 | `FL210233` |
| A8 | 库存 1 盒、处方 2 盒 | 发药 | `FL210631`，返回缺药明细，处方保持 `VERIFIED` |
| A9 | 正常发药 | 发药 | SCM 出库成功，处方 `DISPENSED`，库存减 2，事件已发 |
| A10 | LIS 连接器断开 | 提交检验医嘱 | 医嘱 `SUBMITTED`，可手工录结果，收费不受影响 |
| A11 | 非接诊医生 | 签名 | `FL210431` |
| A12 | 抽查 30 份病历 | 检查留痕 | 100% 有版本、签名人、时间、内容摘要；修改有理由 |

---

## 11. 依赖关系

### 11.1 业务单元与模块

| 依赖 | 用途 | 未开通/未交付 |
| --- | --- | --- |
| `CLN-V02b` | 就诊上下文、体征 | 阻断 |
| `CLN-V01` | 患者 | 阻断 |
| P1-9 库存与仓储 | 发药扣库存、缺药校验 | 处方不可发药，其余可用 |
| P0-2 组织人事 | 医生、科室 | 阻断 |
| `FIN-V01a` | 收费项目、待收费明细 | 医嘱不可提交（无法计价），只能存草稿 |
| `SCM-V07` SPD（P1，可选） | 高值耗材扫码消耗 | 不影响药品发药 |
| `CLN-V04/V05` | LIS/PACS 申请与结果索引 | 检查检验只能手工记录状态 |
| PLT-V03 | 病历与患者数据分级 | 未交付禁止上线 |

### 11.2 套件工厂

```yaml
code: CLN-V03
name: 医嘱与门诊电子病历
version: 1.0.0
host_domain: CLN
delivery_form: DOM
requires_units: [P0-2, P1-9]
requires_extensions: [CLN-V01, CLN-V02b, FIN-V01a]
optional_connectors: [lis-generic, pacs-dicom]
entities: [cln_order, cln_order_execution, cln_emr_document, cln_diagnosis, cln_prescription, cln_prescription_item, cln_emr_template]
apis: [POST /api/cln/orders, POST /api/cln/emr/documents, POST /api/cln/emr/documents/{id}/sign]
events: [fl.cln.order.created.v1, fl.cln.emr.signed.v1, fl.cln.prescription.issued.v1]
permissions: [cln:order:read, cln:order:write, cln:order:cancel, cln:order:execute, cln:prescription:issue, cln:prescription:dispense, cln:emr:read, cln:emr:write, cln:emr:sign]
feature_flags:
  - { key: cln.emr.require_diagnosis, default: "true" }
  - { key: cln.order.max_batch_lines, default: "50" }
data_scope_dimensions: [legal_entity, campus, department]
```

安装：`BOOTSTRAP_MASTER_DATA` 导入 ICD-10 子集、病历模板、常用医嘱套餐；模板变更走版本化，不覆盖历史病历。

### 11.3 连接器

| 连接器 | 用途 | 降级 |
| --- | --- | --- |
| `lis-generic`（C2） | 检验申请推送、结果/危急值回写 | 结果手工录入，报告延后，不阻断收费 |
| `pacs-dicom`（C2） | 检查申请、影像索引、报告 | 只记录申请与报告状态 |
| `his-generic`（C2，可选） | 医嘱/病历回写既有 HIS | 不回写，页面标注 |

连接器回写接口必须幂等（`orderId + resultNo` 或 `studyId`），重复推送返回首次结果；危急值事件必须 100% 送达（重试 + 电话兜底记录）。

### 11.4 合规

- 病历签名后不可篡改：内容哈希 + 版本链 + 操作审计；数据库层禁止物理删除。
- 病历调阅需 `cln:emr:read` + 数据范围；跨院区调阅需额外授权并写审计。
- 导出病历（打印/PDF）带水印与操作人，纳入 PLT-V03 导出审批。
