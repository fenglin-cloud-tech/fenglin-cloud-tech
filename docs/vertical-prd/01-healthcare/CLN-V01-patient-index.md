# CLN-V01 · 患者主索引（EMPI）

> 模块：`CLN-V01`｜交付形态：`DOM`（独立域 `fl-biz-cln`）｜优先级：P0｜套件：`healthcare`（core：`patient.master_index`）
> 上游：`industry-matrix/02-gap-module-catalog.md` §11｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> 边界：只做患者身份主索引与跨院区唯一标识；**不承载**就诊、医嘱、病历（CLN-V02/V03），不替代 CRM 客户。

---

## 1. 范围与边界

### 1.1 目标

1. 为每个自然人在租户内建立**唯一**患者主索引，跨院区、跨就诊复用。
2. 支持身份证、医保号、就诊卡、护照等多标识，并给出强/弱匹配结果供人工确认。
3. 支持重复建档的合并与拆分，全过程可追溯、可回滚（逻辑回滚，不物理删除）。
4. 为下游（挂号、收费、医保、LIS/PACS）提供稳定的 `patientId` 与脱敏后的患者视图。

### 1.2 不做

- 不做患者随访、会员、营销（属 CRM / CAND-19）。
- 不做医保资格认证的最终判定（以医保平台返回为准，FIN-V01b 负责）。
- 不做跨租户主索引（集团跨租户患者共享属 CAND-04，MVP 不支持）。
- 不存储病历正文；`cln_patient` 只存身份与联系信息。

---

## 2. 角色与权限

| 角色 | 权限 | 数据范围 | 敏感字段 |
| --- | --- | --- | --- |
| `CLN_REGISTRATION_CLERK` | `cln:patient:read`、`cln:patient:write` | 本院区 | 证件号脱敏（后 4 位） |
| `CLN_DOCTOR` / `CLN_NURSE` | `cln:patient:read` | 本科室 + 本人接诊患者 | 证件号脱敏 |
| `TENANT_ADMIN` | 全部 + `cln:patient:merge`、`cln:patient:export` | 全院区 | 明文需二次授权 |
| `FINANCE_MANAGER` | `cln:patient:read` | 本院区 | 脱敏 |
| 数据管理员（新增）`CLN_DATA_STEWARD` | `cln:patient:merge`、`cln:patient:split`、`cln:patient:export` | 全院区 | 明文 + 导出审批 |

权限码：`cln:patient:read/write/merge/split/export`。`split` 为本次新增，须随 `merge` 一并登记 IAM。

---

## 3. 主流程

### 3.1 建档（无匹配）

1. 挂号员输入证件类型 + 证件号（或手机号）→ 系统计算 `id_no_hash` 检索。
2. 未命中 → 返回空列表，前端展示建档表单（姓名、性别、出生日期、手机号、医保类型、地址、监护人（儿童））。
3. 提交 `POST /api/cln/patients`，服务端二次查重（同证件 hash + 姓名 + 性别 + 出生日期）。
4. 写入 `cln_patient` 与主标识 `cln_patient_identifier`，生成 `patient_no`（`P` + yyyyMMdd + 6 位序列）。
5. 发布 `fl.cln.patient.created.v1`；如需回写 HIS，由 `his-generic` 连接器异步同步（失败不影响本地建档）。

### 3.2 匹配（已有患者）

1. 输入证件号或姓名 + 手机号 → `POST /api/cln/patients/match`。
2. 强匹配（证件类型 + 证件号 hash 一致）→ `matchType=EXACT`，直接返回唯一患者。
3. 弱匹配（姓名 + 性别 + 出生日期一致，或手机号一致）→ `matchType=CANDIDATE`，返回候选列表与 `matchScore`、`matchedFields`。
4. 人工确认后复用该 `patientId`；**系统不得自动合并**。

### 3.3 合并

1. 数据管理员在候选列表中选主记录（`targetPatientId`）与被合并记录（`sourcePatientId`）。
2. 校验：不同患者、均未死亡、目标未被合并、无进行中就诊（或经授权允许）。
3. 事务内：源记录 `status=MERGED`、`merged_into=target`；标识、就诊、医嘱、收费的 `patient_id` 改指目标（**只在 CLN 与 FIN 医疗扩展内**，跨域通过事件通知，不跨库改表）。
4. 写 `cln_patient_merge_log`（字段级差异 JSONB），发布 `fl.cln.patient.merged.v1`。
5. 下游（挂号、收费、医保）按事件更新本地只读副本的 `patientId` 映射。

### 3.4 拆分（误合并回滚）

`POST /api/cln/patients/{id}/split`：仅允许对 30 天内、由 `merge` 产生的合并回滚；按 `merge_log` 还原标识与归属，生成新的 `split_log`，发布 `fl.cln.patient.split.v1`。已产生的就诊/收费不自动回迁，需人工确认。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 系统处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 证件号格式非法 | 身份证校验位失败 | 拒绝提交，提示校验位 | 是 | `FL210101` |
| E2 | 重复建档 | 同证件 hash + 姓名 + 性别 + 生日已存在 | 返回 409 与原患者 ID，引导复用 | 是 | `FL210201` |
| E3 | 匹配候选过多 | 弱匹配 > 20 条 | 返回前 20 条 + 提示补充证件号 | 否 | `FL210102` |
| E4 | 合并目标已被合并 | `target.status=MERGED` | 拒绝并返回最终主记录 | 是 | `FL210202` |
| E5 | 合并存在进行中就诊 | 源患者有 `IN_PROGRESS` 就诊 | 拒绝，提示先结束就诊 | 是 | `FL210203` |
| E6 | 跨院区越权查看 | 数据范围不含该院区 | 返回 403 且不泄露是否存在 | 是 | `FL210401` |
| E7 | 并发建档同一人 | 两请求同时通过查重 | 唯一索引兜底，后到者返回 E2 | 是 | `FL210201` |
| E8 | HIS 连接器不可用 | 同步失败/超时 | 本地成功，事件进重试队列；页面标注「未回写」 | 否 | `FL210701` |
| E9 | 明文导出未审批 | 无 `cln:patient:export` 或未走审批 | 拒绝，记录审计 | 是 | `FL210402` |
| E10 | 合并后下游未确认 | 事件消费失败 | 定时对账任务重推；页面提示「同步中」 | 否 | — |

---

## 5. 状态机

### 5.1 患者状态

| 状态 | 含义 | 允许动作 | 迁移后 | 事件 |
| --- | --- | --- | --- | --- |
| `ACTIVE` | 正常 | 更新、合并（作为源/目标）、停用、标记死亡 | `ACTIVE`/`MERGED`/`INACTIVE`/`DECEASED` | `updated`/`merged` |
| `MERGED` | 已合并到他人 | 拆分（30 天内） | `ACTIVE` | `split` |
| `INACTIVE` | 停用（迁出/重复清理） | 重新启用 | `ACTIVE` | `updated` |
| `DECEASED` | 死亡 | 只读；可更正信息 | `DECEASED` | `updated` |

非法迁移：`MERGED → DECEASED`、`DECEASED → MERGED`、`DECEASED → ACTIVE` 一律 `FL210204`。

### 5.2 标识状态

`PENDING_VERIFY → VERIFIED`（HIS/医保回写或人工核验）；`VERIFIED → DISABLED`（换卡/注销）。同一患者同一证件类型只允许一个 `is_primary=true`，否则 `FL210205`。

---

## 6. 核心实体与字段

### 6.1 `cln_patient`

| 字段 | 类型 | 必填 | 说明/约束 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `pat_` ULID |
| `tenant_id` | char(26) | 是 | 租户 |
| `patient_no` | varchar(32) | 是 | `P{yyyyMMdd}{6 位}`，`UNIQUE(tenant_id, patient_no)` |
| `name` | varchar(64) | 是 | 姓名 |
| `name_pinyin` | varchar(128) | 否 | 拼音首字母，检索用 |
| `gender` | varchar(16) | 是 | `MALE/FEMALE/UNKNOWN` |
| `birth_date` | date | 是 | 出生日期 |
| `id_type` | varchar(24) | 否 | `ID_CARD/PASSPORT/HK_MACAO/TAIWAN/MILITARY/OTHER` |
| `id_no_encrypted` | varchar(256) | 否 | AES-256-GCM 密文 |
| `id_no_hash` | char(64) | 否 | HMAC-SHA256 盲索引，`INDEX(tenant_id, id_no_hash)` |
| `phone_encrypted` | varchar(256) | 否 | 密文 |
| `phone_hash` | char(64) | 否 | 盲索引 |
| `insurance_type` | varchar(24) | 是 | `URBAN_EMPLOYEE/URBAN_RESIDENT/RURAL/COMMERCIAL/SELF_PAY/MILITARY` |
| `insurance_no_encrypted` | varchar(256) | 否 | 医保号密文 |
| `insurance_no_hash` | char(64) | 否 | 盲索引 |
| `address_province` / `address_city` / `address_district` | varchar(32) | 否 | 行政区划码（国标） |
| `address_detail` | varchar(256) | 否 | 详细地址 |
| `guardian_name` | varchar(64) | 否 | 未成年人监护人 |
| `guardian_phone_encrypted` | varchar(256) | 否 | 密文 |
| `primary_campus_id` | char(26) | 否 | 首选院区（数据范围维度） |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `merged_into` | char(26) | 否 | 合并目标 `patientId` |
| `allergy_summary` | varchar(500) | 否 | 过敏摘要（明文，供医生快速查看） |
| `privacy_consent_at` | timestamptz | 否 | 隐私授权时间 |
| `photo_file_id` | char(26) | 否 | 对象存储文件 ID |
| `ext` | jsonb | 否 | 租户扩展字段（须有 Schema） |
| `version` | integer | 是 | 乐观锁 |
| 审计字段 | — | 是 | 见 `00-common-contract.md` §3 |

索引：`UNIQUE(tenant_id, patient_no)`、`INDEX(tenant_id, id_no_hash)`、`INDEX(tenant_id, phone_hash)`、`INDEX(tenant_id, name_pinyin)`、`INDEX(tenant_id, status)`。

### 6.2 `cln_patient_identifier`

`id`(`pid_`)、`patient_id`、`id_type`、`id_no_encrypted`、`id_no_hash`、`issuer`、`is_primary`、`status`、`verified_at`、`verified_by`、`source_system`、`external_ref jsonb`。
唯一：`UNIQUE(tenant_id, id_type, id_no_hash)`（保证一证一人）、`UNIQUE(tenant_id, patient_id) WHERE is_primary`。

### 6.3 `cln_patient_merge_log` / `cln_patient_split_log`

`id`、`tenant_id`、`source_patient_id`、`target_patient_id`、`merge_reason`、`field_diff jsonb`、`affected_counts jsonb`（就诊/医嘱/收费条数）、`operated_by`、`operated_at`、`split_at`、`split_by`。
SoR 归 CLN；下游只保留映射副本（`src_system=CLN`、`synced_at`）。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/api/cln/patients` | `cln:patient:write` | `Idempotency-Key` | 建档 |
| GET | `/api/cln/patients` | `cln:patient:read` | — | 分页检索（关键字/证件 hash/手机 hash/状态） |
| GET | `/api/cln/patients/{patientId}` | `cln:patient:read` | — | 详情（按权限脱敏） |
| PUT | `/api/cln/patients/{patientId}` | `cln:patient:write` | 乐观锁 `version` | 更新基本信息 |
| POST | `/api/cln/patients/match` | `cln:patient:read` | — | 匹配（不落库） |
| POST | `/api/cln/patients/{patientId}/merge` | `cln:patient:merge` | `Idempotency-Key` | 合并 |
| POST | `/api/cln/patients/{patientId}/split` | `cln:patient:split` | `Idempotency-Key` | 拆分回滚 |
| POST | `/api/cln/patients/{patientId}/identifiers` | `cln:patient:write` | `Idempotency-Key` | 追加标识 |
| GET | `/api/cln/patients/{patientId}/timeline` | `cln:patient:read` | — | 就诊时间线（聚合 CLN-V02） |

### 7.1 建档请求

```json
{
  "name": "张三", "gender": "MALE", "birthDate": "1980-05-12",
  "idType": "ID_CARD", "idNo": "110101198005121234",
  "phone": "+8613800138000", "insuranceType": "URBAN_EMPLOYEE",
  "insuranceNo": "110101198005121234",
  "primaryCampusId": "org_01J9Y...", "guardianName": null,
  "address": { "province": "110000", "city": "110100", "district": "110101", "detail": "某某路 1 号" },
  "privacyConsent": true
}
```

响应 `data`：`{ patientId, patientNo, name, gender, birthDate, idNoMasked, insuranceType, status, duplicateCandidates: [] }`。`idNo` 只入不出，返回 `idNoMasked`（前 3 后 4）。

### 7.2 匹配请求/响应

请求：`{ "idType": "ID_CARD", "idNo": "...", "name": "张三", "gender": "MALE", "birthDate": "1980-05-12", "phone": "+8613800138000" }`
响应：`{ "matchType": "EXACT|CANDIDATE|NONE", "patient": {...} | null, "candidates": [ { "patientId", "patientNo", "name", "gender", "birthDate", "idNoMasked", "matchScore": 0.93, "matchedFields": ["NAME","BIRTH_DATE","PHONE"] } ] }`

### 7.3 合并请求

`{ "targetPatientId": "pat_...", "reason": "重复建档", "confirmed": true }`
响应：`{ "mergeLogId", "sourcePatientId", "targetPatientId", "affected": { "visits": 2, "orders": 5, "charges": 3 }, "mergedAt": "..." }`

### 7.4 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL210101` | 400 | 证件/手机号格式非法或校验位失败 |
| `FL210102` | 400 | 匹配条件不足或候选过多 |
| `FL210201` | 409 | 重复建档（已存在） |
| `FL210202` | 409 | 合并目标非法（已合并/已死亡/同一患者） |
| `FL210203` | 409 | 存在进行中就诊，禁止合并 |
| `FL210204` | 409 | 状态迁移不允许 |
| `FL210205` | 409 | 主标识冲突（同一类型多个 primary） |
| `FL210301` | 409 | 乐观锁版本冲突 |
| `FL210401` | 403 | 数据范围外或无权限 |
| `FL210402` | 403 | 明文导出未授权 |
| `FL210404` | 404 | 患者不存在 |
| `FL210422` | 422 | 隐私授权缺失/监护人信息缺失 |
| `FL210701` | 503 | HIS/医保连接器不可用（异步重试） |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.cln.patient.created.v1` | 建档成功 | `patientId`、`patientNo`、`name`、`gender`、`birthDate`、`insuranceType`、`campusId`、`revision=0`、`effectiveAt` | FIN-V01a/b、BI-V01、his-generic | 蓝图已列 |
| `fl.cln.patient.updated.v1` | 基本信息变更 | `patientId`、`changedFields[]`、`revision`、`effectiveAt` | FIN、his-generic | 新增待登记 |
| `fl.cln.patient.merged.v1` | 合并完成 | `sourcePatientId`、`targetPatientId`、`mergeLogId`、`affected`、`revision` | FIN-V01a/b、挂号、BI | 蓝图已列 |
| `fl.cln.patient.split.v1` | 拆分完成 | `patientId`、`restoredFromPatientId`、`splitLogId`、`revision` | 同上 | 新增待登记 |

规则：`patientId` 为分区键一部分；事件不含证件号明文，只带 `idNoMasked`；消费方按 `eventId` 幂等、按 `revision` 丢弃旧事件。

---

## 9. 页面清单

应用：`fl-cln-patient`，入口 `/apps/cln?tab=patient`，权限 `cln:patient:read`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `patient_list` | 患者查询 | `?tab=patient&pv=list` | `cln:patient:read` | 关键字/证件/手机号检索、扫码 | 空态、无结果、脱敏提示 |
| `patient_create` | 患者建档 | `?tab=patient&pv=create` | `cln:patient:write` | 保存、查重提示、监护人 | 校验错误、重复提示 |
| `patient_detail` | 患者详情 | `?tab=patient&pv=detail&id={id}` | `cln:patient:read` | 编辑、追加标识、查看时间线 | 无权限、脱敏、加载失败（requestId） |
| `patient_match` | 重复建档处理 | `?tab=patient&pv=match` | `cln:patient:merge` | 选主记录、合并、拆分 | 候选为空、冲突提示 |
| `patient_merge_log` | 合并审计 | `?tab=patient&pv=merge-log` | `cln:patient:merge` | 查看差异、导出 | 空态 |

页面规则：证件号默认脱敏；明文查看需 `cln:patient:export` 且二次确认并写审计；无权限时隐藏「合并」而非禁用（避免泄露操作存在）。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 空租户 | 用合法身份证建档 | 返回 `patientId`，`patient_no` 唯一，`id_no` 仅以密文与 hash 落库 |
| A2 | 已存在同证件患者 | 再次建档 | 返回 `409 / FL210201` 与原患者 ID，库中仍为 1 条 |
| A3 | 姓名+生日相同、证件不同 | 匹配 | 返回 `CANDIDATE` 与 `matchScore`，不自动合并 |
| A4 | 两患者各有 1 次就诊 | 合并 | 主记录保留，源记录 `MERGED`，`merge_log` 记录 affected 计数与字段差异 |
| A5 | 合并已超过 30 天 | 拆分 | 返回 `409 / FL210204` |
| A6 | 50 并发提交同一身份证 | 并发建档 | 仅 1 条成功，其余 `FL210201` |
| A7 | 挂号员访问他院区患者 | GET 详情 | `403 / FL210401`，响应不含患者是否存在的信息 |
| A8 | HIS 连接器断开 | 建档 | 本地成功，页面标记「未回写」，恢复后自动重试成功 |
| A9 | 导出 1000 条患者 | 未审批导出 | 拒绝并写审计；审批后导出文件带水印与操作人 |
| A10 | 数据库直查 | 检查存储 | 无证件号/手机号明文；`id_no_hash` 可检索 |

---

## 11. 依赖关系

### 11.1 业务单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| P0-2 组织人事 | 院区/科室/医生主数据（`campus`、`department` 维度） | 阻断：无法确定数据范围，`VALIDATE` 失败 |
| P1-10 客户 360（可选） | 团体客户/保险机构对照（非患者） | 不影响主链 |
| PLT-V02 数据范围 | 院区/科室行级隔离 | 未交付时退化为「租户内全可见」，医疗场景**禁止**上线 |
| PLT-V03 数据分级 | 证件号/手机号加密、脱敏、导出审批 | 未交付时只允许 L2 独立实例 + 手工脱敏，售前声明 |

### 11.2 模块依赖

`CLN-V01` 是 `CLN-V02a/b`、`CLN-V03`、`FIN-V01a/b` 的前置；`requires_extensions: []`（不依赖其他垂直模块）。被依赖方只允许通过 API 查询患者，不建可写副本。

### 11.3 套件工厂

```yaml
code: CLN-V01
name: 患者主索引 EMPI
version: 1.0.0
host_domain: CLN
host_version: ">=1.0.0 <2.0.0"
delivery_form: DOM
requires_units: [P0-2]
requires_extensions: []
optional_connectors: [his-generic]
entities: [cln_patient, cln_patient_identifier, cln_patient_merge_log, cln_patient_split_log]
apis: [POST /api/cln/patients, POST /api/cln/patients/match, POST /api/cln/patients/{id}/merge]
events: [fl.cln.patient.created.v1, fl.cln.patient.merged.v1]
permissions: [cln:patient:read, cln:patient:write, cln:patient:merge, cln:patient:split, cln:patient:export]
feature_flags:
  - { key: cln.patient.auto_match, default: "true" }
data_scope_dimensions: [legal_entity, campus, department]
```

安装：`PROVISION_EXTENSION_SCHEMA` 建 CLN 独立库；`BOOTSTRAP_MASTER_DATA` 导入证件类型/医保类型字典；`APPLY_DATA_SCOPE` 下发院区默认规则。

### 11.4 连接器

`his-generic`（C2）：建档/变更后异步回写 HIS 患者主数据；失败重试 5 次后进 DLQ，页面标记「未回写」。连接器不可用时，CLN 本地建档与后续挂号、收费不受影响（离线可用）。

### 11.5 合规

患者身份信息属于敏感个人信息：字段级加密（KMS 托管）、盲索引检索、动态脱敏、访问与导出审计四件套必须同时具备；医疗客户默认 L2 独立实例。
