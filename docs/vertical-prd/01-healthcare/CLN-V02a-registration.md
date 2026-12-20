# CLN-V02a · 号源与挂号

> 模块：`CLN-V02a`（`CLN-V02` 的挂号子域）｜交付形态：`DOM`（`fl-biz-cln`）｜优先级：P0｜core 能力：`outpatient.registration`
> 上游：`CLN-V02 挂号与就诊` 拆分｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> 边界：只做号源、挂号、退号与排队号生成；签到/分诊/接诊见 `CLN-V02b`，挂号费收款由 `FIN-V01a` 执行。

---

## 1. 范围与边界

### 1.1 目标

1. 按「院区 + 科室 + 医生 + 日期 + 时段」维护号源，支持普通号、专家号、急诊号、复诊号。
2. 支持窗口、自助机、公众号/小程序、电话多渠道挂号，统一幂等与防超卖。
3. 挂号与收费解耦：挂号单产生应收，收费由 FIN-V01a 完成；支付失败可重试或取消。
4. 退号规则可配置（是否可退、是否收手续费、截止时间），退费由 FIN-V01a 执行。

### 1.2 不做

- 不做医生排班的完整人力排班（复用 P0-3 考勤与排班，号源只引用其结果）。
- 不做预约检查/检验（属 CLN-V03 医嘱）。
- 不做住院登记与床位。
- 不做医保资格校验（FIN-V01b 负责）。

---

## 2. 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `CLN_REGISTRATION_CLERK` | `cln:schedule:read`、`cln:registration:read/write/cancel` | 本院区 | 窗口挂号/退号 |
| `CLN_DOCTOR` | `cln:schedule:read`、`cln:registration:read` | 本科室 | 查看本人号源与患者列表 |
| `CLN_DEPARTMENT_CHIEF`（新增） | `cln:schedule:read/write`、`cln:registration:read` | 本科室 | 排班与号源调整 |
| `TENANT_ADMIN` | 全部 | 全院区 | 号源模板与规则配置 |
| 患者/家属（C 端） | `cln:registration:self` | 本人 | 自助挂号/退号（仅本人或绑定子女） |

新增权限码：`cln:schedule:read`、`cln:schedule:write`、`cln:registration:self`。

---

## 3. 主流程

### 3.1 号源发布

1. 科室主任按周维护号源模板：医生、星期、时段（上午/下午/夜间）、起止时间、号别、单价、名额。
2. `POST /api/cln/schedule-slots` 生成具体日期的号源（`status=DRAFT`）。
3. 批量发布 `POST /api/cln/schedule-slots/publish` → `PUBLISHED`，患者端可见；发布事件 `fl.cln.schedule.published.v1`。
4. 停诊：`POST /api/cln/schedule-slots/{id}/close`，已挂号患者收到通知，可改约或退号。

### 3.2 挂号（窗口/自助）

1. 选择院区 → 科室 → 医生 → 日期 → 时段，读取号源余量（`capacity - booked_count - held_count`）。
2. 确认患者（EMPI 匹配，无则先建档）。
3. `POST /api/cln/registrations`，携带 `slotId`、`patientId`、`regType`、`channel`、`Idempotency-Key`。
4. 服务端事务：号源行 `version` 乐观锁 → 校验余量 → `booked_count+1` → 生成挂号单（`PENDING_PAYMENT`）→ 生成挂号费应收（同步调用 FIN-V01a）。
5. 收取挂号费成功 → `REGISTERED`，生成排队号（科室当日流水），发布 `fl.cln.registration.created.v1`。
6. 收费失败 → 保持 `PENDING_PAYMENT`，号源保留 `hold_expires_at`（默认 10 分钟）；超时释放。

### 3.3 C 端预约挂号

1. 患者实名绑定（身份证 + 手机号验证）→ 选择号源。
2. 创建挂号单并在线支付；支付回调由 FIN-V01a 发出 `fl.fin.medical.charge.paid.v1`，CLN 消费后置 `REGISTERED`。
3. 超时未支付：定时任务取消挂号单，释放号源，发布 `fl.cln.registration.cancelled.v1`。

### 3.4 退号

1. 校验规则：未接诊、未超过退号截止时间（默认就诊时段开始前 30 分钟）、非急诊已处置。
2. `POST /api/cln/registrations/{id}/cancel`，原因必填。
3. 状态 `CANCELLED`，释放号源；已支付则调用 FIN-V01a 退费，退费成功后 `paymentStatus=REFUNDED`。
4. 发布 `fl.cln.registration.cancelled.v1`；HIS 连接器同步取消（失败重试，不影响本地）。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 号源已满 | 余量 ≤ 0 | 拒绝，返回候补建议 | 是 | `FL210211` |
| E2 | 号源已停诊/未发布 | `status != PUBLISHED` | 拒绝并提示改约 | 是 | `FL210212` |
| E3 | 重复挂号 | 同患者同号源已有有效挂号 | 返回原挂号单 | 是 | `FL210213` |
| E4 | 并发抢号 | 乐观锁失败 | 重试 1 次后返回号源已满 | 是 | `FL210213` / `FL210311` |
| E5 | 患者未实名 | 无证件号 | 拒绝 C 端挂号，窗口可先建档 | 是 | `FL210611` |
| E6 | 挂号费支付超时 | 超过 `hold_expires_at` | 取消挂号并释放号源 | 否 | — |
| E7 | 退号超时 | 超过截止时间/已接诊 | 拒绝，提示走人工 | 是 | `FL210214` |
| E8 | 退费失败 | 支付渠道异常 | 挂号 `CANCELLED`，`paymentStatus=REFUND_PENDING`，重试 | 否 | `FL210711` |
| E9 | 停诊时有已挂号 | 关闭号源 | 批量通知 + 允许免费退号 | 否 | — |
| E10 | 超卖（唯一约束兜底） | 极端并发 | 回滚并返回 `FL210213` | 是 | `FL210213` |

---

## 5. 状态机

### 5.1 号源 `cln_schedule_slot`

| 状态 | 允许动作 | 迁移 | 事件 |
| --- | --- | --- | --- |
| `DRAFT` | 编辑、发布、删除 | `PUBLISHED` | — |
| `PUBLISHED` | 挂号、停诊、满号自动标记 | `FULL`、`CLOSED` | `schedule.published` |
| `FULL` | 退号释放后回 `PUBLISHED`、停诊 | `PUBLISHED`、`CLOSED` | — |
| `CLOSED` | 只读 | — | `schedule.closed`（新增待登记） |

余量规则：`available = capacity - booked_count - held_count`；`held_count` 由定时任务每 60s 清理过期预占。

### 5.2 挂号单 `cln_registration`

| 状态 | 含义 | 允许动作 | 迁移 |
| --- | --- | --- | --- |
| `PENDING_PAYMENT` | 待支付（占号中） | 支付成功、取消、超时 | `REGISTERED`、`CANCELLED` |
| `REGISTERED` | 已挂号 | 签到、退号、爽约 | `CHECKED_IN`、`CANCELLED`、`NO_SHOW` |
| `CHECKED_IN` | 已签到 | 接诊、退号（受限） | `IN_VISIT`、`CANCELLED` |
| `IN_VISIT` | 就诊中 | 完成、转诊 | `COMPLETED` |
| `COMPLETED` | 已完成 | 只读 | — |
| `CANCELLED` | 已退号 | 只读 | — |
| `NO_SHOW` | 爽约 | 只读（可人工改） | — |

非法迁移（如 `COMPLETED → CANCELLED`、`NO_SHOW → CHECKED_IN`）返回 `FL210215`。`paymentStatus` 独立：`UNPAID/PAID/REFUND_PENDING/REFUNDED`。

---

## 6. 核心实体与字段

### 6.1 `cln_schedule_slot`（号源）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `slot_` ULID |
| `tenant_id` | char(26) | 是 | |
| `campus_id` / `department_id` | char(26) | 是 | 院区、科室 |
| `doctor_id` | char(26) | 是 | 医生（HCM 员工 ID 副本） |
| `doctor_name` | varchar(64) | 是 | 冗余展示 |
| `slot_date` | date | 是 | 就诊日期 |
| `period` | varchar(16) | 是 | `AM/PM/NIGHT` |
| `start_time` / `end_time` | varchar(8) | 是 | `08:00`/`12:00` |
| `reg_type` | varchar(16) | 是 | `NORMAL/EXPERT/EMERGENCY/FOLLOW_UP` |
| `fee_amount` | numeric(20,4) | 是 | 挂号费 |
| `capacity` | integer | 是 | 总名额 |
| `booked_count` | integer | 是 | 已挂号数，`>=0 且 <= capacity` |
| `held_count` | integer | 是 | 预占数 |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `version` | integer | 是 | 乐观锁 |

唯一：`UNIQUE(tenant_id, campus_id, department_id, doctor_id, slot_date, period, reg_type)`；索引 `(tenant_id, slot_date, department_id, status)`。

### 6.2 `cln_registration`（挂号单）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `reg_` |
| `registration_no` | varchar(40) | 是 | `REG{yyyyMMdd}{6 位}`，唯一 |
| `patient_id` | char(26) | 是 | EMPI |
| `slot_id` | char(26) | 是 | 号源 |
| `campus_id` / `department_id` / `doctor_id` | char(26) | 是 | 快照 |
| `visit_date` | date | 是 | 就诊日期 |
| `period` | varchar(16) | 是 | 时段 |
| `reg_type` | varchar(16) | 是 | 号别 |
| `channel` | varchar(16) | 是 | `WINDOW/SELF_KIOSK/APP/PHONE/HIS` |
| `queue_no` | varchar(16) | 否 | 科室当日排队号，如 `A012` |
| `fee_amount` | numeric(20,4) | 是 | 挂号费快照 |
| `charge_id` | char(26) | 否 | FIN 收费单 ID |
| `insurance_type` | varchar(24) | 是 | 挂号时医保类型快照 |
| `status` | varchar(24) | 是 | 见 §5.2 |
| `payment_status` | varchar(24) | 是 | `UNPAID/PAID/REFUND_PENDING/REFUNDED` |
| `hold_expires_at` | timestamptz | 否 | 待支付占号截止 |
| `cancel_reason` | varchar(200) | 否 | 退号原因 |
| `cancelled_at` / `cancelled_by` | timestamptz / char(26) | 否 | |
| `version` | integer | 是 | |

唯一：`UNIQUE(tenant_id, registration_no)`；`UNIQUE(tenant_id, slot_id, patient_id) WHERE status NOT IN ('CANCELLED','NO_SHOW')`（防重复挂号，逻辑唯一由应用层 + 部分索引实现）。

### 6.3 `cln_registration_log`

`id`、`registration_id`、`action`（`CREATE/PAY/CANCEL/CHECK_IN/NO_SHOW/REASSIGN`）、`from_status`、`to_status`、`operator_id`、`operator_name`、`reason`、`created_at`。仅追加，不可修改。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/cln/schedule-slots` | `cln:schedule:read` | — | 按院区/科室/日期查询余量 |
| POST | `/api/cln/schedule-slots` | `cln:schedule:write` | `Idempotency-Key` | 生成号源（支持批量） |
| POST | `/api/cln/schedule-slots/publish` | `cln:schedule:write` | `Idempotency-Key` | 批量发布 |
| POST | `/api/cln/schedule-slots/{slotId}/close` | `cln:schedule:write` | — | 停诊 |
| POST | `/api/cln/registrations` | `cln:registration:write` / `cln:registration:self` | `Idempotency-Key` | 挂号 |
| GET | `/api/cln/registrations` | `cln:registration:read` | — | 分页（患者/日期/状态/渠道） |
| GET | `/api/cln/registrations/{registrationId}` | `cln:registration:read` | — | 详情（含收费/排队号） |
| POST | `/api/cln/registrations/{registrationId}/cancel` | `cln:registration:cancel` | `Idempotency-Key` | 退号 |
| POST | `/api/cln/registrations/{registrationId}/reassign` | `cln:registration:write` | — | 改约到其他号源 |

### 7.1 挂号请求

```json
{
  "patientId": "pat_01J9...",
  "slotId": "slot_01J9...",
  "regType": "NORMAL",
  "channel": "WINDOW",
  "insuranceType": "URBAN_EMPLOYEE",
  "remark": "高血压复诊"
}
```

响应：`{ "registrationId", "registrationNo", "queueNo", "status": "REGISTERED", "paymentStatus": "PAID", "chargeId", "visitDate", "period", "doctorName", "departmentName" }`
（窗口现金/扫码即时支付时直接 `REGISTERED`；C 端在线支付先返回 `PENDING_PAYMENT` 与 `payParams`。）

### 7.2 退号请求

`{ "reason": "患者临时有事", "refundFee": true }` → `{ "registrationId", "status": "CANCELLED", "paymentStatus": "REFUNDED", "refundAmount": "10.0000", "slotReleased": true }`

### 7.3 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL210111` | 400 | 号源日期/时段/号别参数非法 |
| `FL210211` | 409 | 号源已满 |
| `FL210212` | 409 | 号源未发布或已停诊 |
| `FL210213` | 409 | 重复挂号或并发抢号失败 |
| `FL210214` | 409 | 超过退号截止时间/已接诊不可退 |
| `FL210215` | 409 | 挂号状态迁移不允许 |
| `FL210311` | 409 | 乐观锁版本冲突 |
| `FL210411` | 403 | 非本院区/非本人挂号 |
| `FL210511` | 404 | 挂号单/号源不存在 |
| `FL210611` | 422 | 患者未实名或缺少监护人授权 |
| `FL210711` | 503 | 收费/支付/连接器不可用（可重试） |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.cln.schedule.published.v1` | 号源发布 | `slotIds[]`、`slotDate`、`departmentId`、`doctorId`、`revision` | C 端、HIS 连接器 | 新增待登记 |
| `fl.cln.registration.created.v1` | 挂号成功 | `registrationId`、`registrationNo`、`patientId`、`slotId`、`departmentId`、`doctorId`、`visitDate`、`queueNo`、`paymentStatus`、`revision`、`effectiveAt` | CLN-V02b、FIN-V01b、HIS、BI | 蓝图已列 |
| `fl.cln.registration.cancelled.v1` | 退号/超时取消 | `registrationId`、`patientId`、`reason`、`refundAmount`、`revision` | FIN-V01a（退费）、CLN-V02b（释放队列）、HIS | 新增待登记 |
| `fl.cln.registration.no_show.v1` | 爽约判定 | `registrationId`、`patientId`、`visitDate`、`revision` | BI、CRM（可选） | 新增待登记 |

幂等：消费方以 `registrationId + revision` 去重；退费消费方必须以 `registrationId` 为幂等键，避免重复退款。

---

## 9. 页面清单

应用：`fl-cln-registration`，入口 `/apps/cln?tab=registration`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `slot_board` | 号源看板 | `?tab=registration&rv=slots` | `cln:schedule:read` | 按周查看余量、发布、停诊 | 空态、停诊提示 |
| `slot_edit` | 号源维护 | `?tab=registration&rv=slot-edit` | `cln:schedule:write` | 批量生成、复制上周、调整名额 | 冲突提示（同医生同时段） |
| `registration_desk` | 挂号台 | `?tab=registration&rv=desk` | `cln:registration:write` | 选号、建档、收费、打印凭条 | 号满、未实名、支付失败 |
| `registration_list` | 挂号记录 | `?tab=registration&rv=list` | `cln:registration:read` | 查询、退号、改约 | 空态、退款中 |
| `queue_preview` | 排队号预览 | `?tab=registration&rv=queue` | `cln:registration:read` | 查看当日排队号 | 空态 |

窗口端要求：键盘可完成「证件号 → 回车 → 选号 → 收费」，单笔挂号 ≤ 3 次点击；凭条含挂号单号、科室、医生、时段、排队号、费用。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 号源 capacity=20 | 连续挂号 20 次 | 第 21 次返回 `FL210211`，`booked_count=20` |
| A2 | 同一患者同一号源 | 重复提交 | 返回原挂号单，不重复扣号 |
| A3 | 50 并发抢 1 个余量 | 并发挂号 | 仅 1 单成功，其余 `FL210213`，无超卖 |
| A4 | C 端下单未支付 | 超过 10 分钟 | 挂号单 `CANCELLED`，号源释放，事件已发 |
| A5 | 已支付未接诊 | 退号 | `CANCELLED` + `REFUNDED`，退费金额与挂号费一致 |
| A6 | 已接诊 | 退号 | 拒绝，`FL210214` |
| A7 | 停诊有 3 个已挂号 | 关闭号源 | 3 单标记可退，通知发出，退号免手续费 |
| A8 | 收费服务不可用 | 窗口挂号 | 挂号单 `PENDING_PAYMENT`，恢复后可重试，不产生重复收费 |
| A9 | 跨院区挂号员 | 查询他院区号源 | `403 / FL210411` |
| A10 | 挂号高峰 | 日 500 人次 | 挂号接口 P95 ≤ 800ms，收费联动 P95 ≤ 2s |

---

## 11. 依赖关系

### 11.1 业务单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| `CLN-V01` | 患者主索引 | 阻断（无患者无法挂号） |
| P0-2 组织人事 | 院区/科室/医生 | 阻断（`VALIDATE` 失败） |
| P0-3 考勤与排班 | 医生出诊计划（可选读取） | 可手工维护号源，不阻断 |
| `FIN-V01a` | 挂号费应收与收款 | 阻断「支付后挂号」；可降级为「先挂号后统一收费」但需书面确认 |
| `CLN-V02b` | 签到与接诊 | 不影响挂号，影响闭环演示 |

### 11.2 套件工厂

```yaml
code: CLN-V02a
name: 号源与挂号
version: 1.0.0
host_domain: CLN
delivery_form: DOM
requires_units: [P0-2]
requires_extensions: [CLN-V01, FIN-V01a]
optional_connectors: [his-generic]
entities: [cln_schedule_slot, cln_registration, cln_registration_log]
apis: [POST /api/cln/registrations, POST /api/cln/registrations/{id}/cancel, POST /api/cln/schedule-slots]
events: [fl.cln.registration.created.v1, fl.cln.registration.cancelled.v1, fl.cln.schedule.published.v1]
permissions: [cln:schedule:read, cln:schedule:write, cln:registration:read, cln:registration:write, cln:registration:cancel, cln:registration:self]
feature_flags:
  - { key: cln.registration.hold_minutes, default: "10" }
  - { key: cln.registration.cancel_before_minutes, default: "30" }
data_scope_dimensions: [legal_entity, campus, department]
```

安装：`PROVISION_EXTENSION_SCHEMA` 建表；`BOOTSTRAP_MASTER_DATA` 导入号别字典与挂号费项目；`APPLY_DATA_SCOPE` 下发院区规则；`SAMPLE_DOCS` 生成 3 个号源样例。

### 11.3 连接器

`his-generic`（C2，可选）：号源与挂号双向同步。不可用时本地号源独立运行，HIS 侧由收费员手工登记；页面标注「未同步 HIS」。HIS 是号源 SoR 的客户，使用 `BOUNDARY` 模式，CLN 号源模块可关闭（`feature_flag cln.registration.local_slot=false`），只保留挂号记录镜像。

### 11.4 数据范围

`campus` 为强制维度：挂号员默认仅本院区；`TENANT_ADMIN` 可跨院区。跨院区挂号需显式授权 `cln:registration:write` + 目标院区范围，否则 `FL210411`。
