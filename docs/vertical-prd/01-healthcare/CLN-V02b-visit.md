# CLN-V02b · 签到、分诊、叫号与接诊

> 模块：`CLN-V02b`（`CLN-V02` 的就诊子域）｜交付形态：`DOM`（`fl-biz-cln`）｜优先级：P0｜core 能力：`outpatient.visit`
> 上游：`CLN-V02 挂号与就诊` 拆分｜契约：[contracts/healthcare.openapi.yaml](../contracts/healthcare.openapi.yaml)
> 边界：从签到到就诊结束的**过程管理**；医嘱、处方、病历正文在 `CLN-V03`，收费在 `FIN-V01a`。

---

## 1. 范围与边界

### 1.1 目标

1. 挂号后签到生成队列票，按科室/医生队列叫号，支持优先、过号、转诊。
2. 分诊记录生命体征与分级（1-4 级），急危重可插队并留痕。
3. 接诊生成就诊记录，结束时校验「病历已签名、医嘱已提交或作废、费用已生成待收」，形成可收费的费用明细。
4. 就诊全过程留痕：谁在何时叫号、接诊、转诊、结束。

### 1.2 不做

- 不做住院入出院、床位、护理记录。
- 不做检查/检验执行（LIS/PACS 由连接器与 CLN-V03 申请单驱动）。
- 不做排队大屏硬件对接（只提供屏幕数据接口，硬件由集成商）。
- 不做急诊绿色通道的完整急救流程（只支持优先级插队）。

---

## 2. 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `CLN_NURSE` | `cln:visit:read`、`cln:queue:call`、`cln:visit:triage` | 本科室 | 签到、分诊、叫号 |
| `CLN_DOCTOR` | `cln:visit:read`、`cln:visit:start`、`cln:visit:finish`、`cln:visit:transfer` | 本科室 + 本人接诊 | 接诊、转诊、结束 |
| `CLN_REGISTRATION_CLERK` | `cln:visit:read` | 本院区 | 查询就诊状态、协助签到 |
| `CLN_MEDICAL_DIRECTOR` | `cln:visit:read`、`cln:queue:call` | 全院区 | 队列监控与调度 |
| `TENANT_ADMIN` | 全部 | 全院区 | 队列规则配置 |

新增权限码：`cln:visit:triage`、`cln:visit:transfer`、`cln:queue:call`（须随 `cln:visit:*` 一并登记 IAM）。

---

## 3. 主流程

### 3.1 签到

1. 患者到院后在自助机/窗口/公众号签到（扫挂号单二维码或身份证）。
2. `POST /api/cln/registrations/{registrationId}/check-in`：
   - 校验挂号单 `REGISTERED` 且 `visit_date = 今天`；
   - 生成就诊记录 `cln_visit`（`WAITING`）与队列票 `cln_queue_ticket`（`WAITING`，`queue_no` 沿用挂号排队号）；
   - 挂号单置 `CHECKED_IN`；
   - 发布 `fl.cln.visit.checked_in.v1`。
3. 幂等：同一挂号单重复签到返回同一 `visitId`，不重复发号。

### 3.2 分诊

1. 护士在分诊台选择队列票，录入体温、脉搏、呼吸、血压、身高、体重、疼痛评分、主诉摘要。
2. 系统按规则给出分级建议（1 级濒危 / 2 级危重 / 3 级急症 / 4 级非急症），护士可上调不可随意下调（下调需理由）。
3. 1-2 级插入队列头部并置顶展示；3-4 级按挂号顺序。
4. 保存 `cln_triage_record`，发布 `fl.cln.visit.triaged.v1`（新增待登记）。

### 3.3 叫号

1. 医生/护士在队列看板点击「叫号」→ `POST /api/cln/queue-tickets/{ticketId}/call`。
2. 队列票 `WAITING → CALLED`，记录 `called_at`、`called_by`、`call_count`；发布 `fl.cln.queue.called.v1`。
3. 患者未到：`POST /{ticketId}/skip` → `SKIPPED`；再次叫号 `SKIPPED → CALLED`（`call_count+1`），超过 3 次转 `NO_SHOW` 并提示。
4. 大屏数据：`GET /api/cln/queues?departmentId=&date=` 返回当前叫号、等待列表、预计等待。

### 3.4 接诊与结束

1. 医生点击「接诊」→ `POST /api/cln/visits`（`registrationId`）或 `POST /api/cln/visits/{visitId}/start`：
   - 校验队列票 `CALLED`（或允许直接接诊，受配置控制）；
   - 就诊 `WAITING → IN_PROGRESS`，记录 `started_at`、`doctor_id`；
   - 队列票 `SERVING`；挂号单 `IN_VISIT`；发布 `fl.cln.visit.started.v1`。
2. 医生在 CLN-V03 开医嘱、写病历并签名。
3. 结束就诊 `POST /api/cln/visits/{visitId}/finish`：
   - 校验：病历已签名（可配置为强校验）、无 `DRAFT` 医嘱、费用明细已生成（`FIN-V01a` 汇总成功）；
   - 就诊 `FINISHED`，队列票 `DONE`，挂号单 `COMPLETED`；
   - 发布 `fl.cln.visit.finished.v1`（payload 含 `visitId`、`patientId`、`orderCount`、`chargeSummary`）。

### 3.5 转诊

`POST /api/cln/visits/{visitId}/transfer`：目标科室/医生、转诊原因；原就诊 `TRANSFERRED`，生成新就诊（关联 `parent_visit_id`）与新队列票；挂号费不重复收取（按配置）。发布 `fl.cln.visit.transferred.v1`。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 未挂号签到 | 无有效 `REGISTERED` 挂号单 | 拒绝，提示先挂号 | 是 | `FL210221` |
| E2 | 非当日签到 | `visit_date != 今天` | 拒绝，提示改期/退号 | 是 | `FL210222` |
| E3 | 重复签到 | 已生成就诊 | 返回已有 `visitId` | 否 | — |
| E4 | 重复接诊 | 已被其他医生接诊 | 拒绝并显示接诊医生 | 是 | `FL210223` |
| E5 | 结束就诊时病历未签名 | 强校验开启 | 拒绝，定位到病历 | 是 | `FL210621` |
| E6 | 有草稿医嘱 | `DRAFT` 医嘱存在 | 拒绝，提示提交或作废 | 是 | `FL210622` |
| E7 | 费用汇总失败 | FIN-V01a 不可用 | 就诊可结束，费用标记待生成，定时重试 | 否 | `FL210721` |
| E8 | 分诊降级无理由 | 3→1 级下调 | 拒绝，要求填写理由 | 是 | `FL210623` |
| E9 | 过号超过 3 次 | `call_count > 3` | 转 `NO_SHOW`，提示重新排队 | 否 | — |
| E10 | 并发叫号同一票 | 两个终端同时点击 | 乐观锁，仅一次生效，另一返回状态冲突 | 是 | `FL210321` |

---

## 5. 状态机

### 5.1 就诊 `cln_visit`

| 状态 | 允许动作 | 迁移 | 事件 |
| --- | --- | --- | --- |
| `WAITING` | 接诊、取消（患者离开）、转诊 | `IN_PROGRESS`、`CANCELLED`、`TRANSFERRED` | `started` |
| `IN_PROGRESS` | 结束、转诊 | `FINISHED`、`TRANSFERRED` | `finished`/`transferred` |
| `FINISHED` | 只读（补打文书） | — | — |
| `TRANSFERRED` | 只读；新就诊独立流转 | — | — |
| `CANCELLED` | 只读 | — | — |

非法迁移：`FINISHED → IN_PROGRESS`、`CANCELLED → IN_PROGRESS`、`TRANSFERRED → FINISHED` 返回 `FL210224`。

### 5.2 队列票 `cln_queue_ticket`

`WAITING → CALLED → SERVING → DONE`；分支 `WAITING/CALLED → SKIPPED → CALLED`、`WAITING/CALLED/SKIPPED → NO_SHOW`、任意未完成态 `→ VOID`（挂号取消）。合法迁移之外返回 `FL210225`。

### 5.3 分诊分级

`LEVEL_1`（濒危，立即）/`LEVEL_2`（危重，10 分钟内）/`LEVEL_3`（急症，30 分钟内）/`LEVEL_4`（非急症，按序）。分级只影响队列顺序与超时提醒，不改变就诊状态机。

---

## 6. 核心实体与字段

### 6.1 `cln_visit`

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `vis_` |
| `visit_no` | varchar(40) | 是 | `VIS{yyyyMMdd}{6 位}`，唯一 |
| `patient_id` | char(26) | 是 | |
| `registration_id` | char(26) | 是 | 挂号单，`UNIQUE(tenant_id, registration_id)`（一次挂号一次就诊，转诊除外） |
| `campus_id` / `department_id` / `doctor_id` | char(26) | 是 | 快照 |
| `parent_visit_id` | char(26) | 否 | 转诊来源 |
| `visit_type` | varchar(16) | 是 | `OUTPATIENT/EMERGENCY/FOLLOW_UP` |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `triage_level` | varchar(8) | 否 | `LEVEL_1..LEVEL_4` |
| `started_at` / `finished_at` | timestamptz | 否 | |
| `chief_complaint` | varchar(500) | 否 | 主诉摘要（正文在 EMR） |
| `version` | integer | 是 | |

索引：`UNIQUE(tenant_id, visit_no)`、`INDEX(tenant_id, patient_id, started_at DESC)`、`INDEX(tenant_id, department_id, status)`。

### 6.2 `cln_queue_ticket`

`id`(`qt_`)、`queue_date`(date)、`campus_id`、`department_id`、`doctor_id`、`visit_id`、`queue_no`、`priority`(int，1 最高)、`status`、`call_count`、`called_at`、`called_by`、`served_at`、`skip_reason`、`version`。
唯一：`UNIQUE(tenant_id, queue_date, department_id, queue_no)`；索引 `(tenant_id, queue_date, department_id, status, priority, created_at)`。

### 6.3 `cln_triage_record`

`id`、`visit_id`、`temperature`(numeric(4,1))、`pulse`(int)、`respiration`(int)、`systolic`/`diastolic`(int)、`height`(numeric(5,1))、`weight`(numeric(5,1))、`pain_score`(int 0-10)、`triage_level`、`override_reason`、`nurse_id`、`recorded_at`。一次就诊可多条（复测）。

### 6.4 `cln_visit_transfer`

`id`、`visit_id`、`from_department_id`、`to_department_id`、`to_doctor_id`、`reason`、`transferred_by`、`transferred_at`、`new_visit_id`。

SoR 全部在 CLN；挂号单状态由 CLN 内部更新，不跨域写 FIN。费用汇总只调用 FIN-V01a API，不写 FIN 表。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/api/cln/registrations/{registrationId}/check-in` | `cln:visit:start` | `Idempotency-Key` | 签到 |
| GET | `/api/cln/queues` | `cln:visit:read` | — | 队列与大屏数据 |
| POST | `/api/cln/queue-tickets/{ticketId}/call` | `cln:queue:call` | — | 叫号 |
| POST | `/api/cln/queue-tickets/{ticketId}/skip` | `cln:queue:call` | — | 过号 |
| POST | `/api/cln/queue-tickets/{ticketId}/complete` | `cln:queue:call` | — | 手动完成（异常兜底） |
| POST | `/api/cln/visits` | `cln:visit:start` | `Idempotency-Key` | 接诊（创建/启动就诊） |
| GET | `/api/cln/visits/{visitId}` | `cln:visit:read` | — | 就诊详情（含分诊、队列、医嘱计数） |
| POST | `/api/cln/visits/{visitId}/triage` | `cln:visit:triage` | — | 分诊记录 |
| POST | `/api/cln/visits/{visitId}/finish` | `cln:visit:finish` | `Idempotency-Key` | 结束就诊 |
| POST | `/api/cln/visits/{visitId}/transfer` | `cln:visit:transfer` | `Idempotency-Key` | 转诊 |

### 7.1 签到响应

```json
{ "visitId": "vis_01J9...", "visitNo": "VIS20261220000123", "queueTicketId": "qt_01J9...",
  "queueNo": "A012", "departmentName": "内科", "doctorName": "李医生", "waitingAhead": 7,
  "triageLevel": null, "status": "WAITING" }
```

### 7.2 结束就诊请求

`{ "diagnosisSummary": "原发性高血压", "needFollowUp": true, "followUpDays": 14 }`
响应：`{ "visitId", "status": "FINISHED", "finishedAt", "charge": { "chargeId": null, "status": "PENDING" } }`
（费用由 FIN-V01a 异步汇总；若同步调用成功则返回 `chargeId` 与待收金额。）

### 7.3 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL210121` | 400 | 签到/分诊参数非法（生命体征越界等） |
| `FL210221` | 409 | 无有效挂号，不可签到 |
| `FL210222` | 409 | 非就诊日签到 |
| `FL210223` | 409 | 已被接诊/重复接诊 |
| `FL210224` | 409 | 就诊状态迁移不允许 |
| `FL210225` | 409 | 队列票状态迁移不允许 |
| `FL210321` | 409 | 乐观锁冲突（并发叫号/接诊） |
| `FL210421` | 403 | 非本科室或非本人接诊患者 |
| `FL210521` | 404 | 挂号单/就诊/队列票不存在 |
| `FL210621` | 422 | 病历未签名，不可结束就诊 |
| `FL210622` | 422 | 存在草稿医嘱，不可结束就诊 |
| `FL210623` | 422 | 分诊降级缺少理由 |
| `FL210721` | 503 | 费用汇总服务不可用（可重试） |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.cln.visit.checked_in.v1` | 签到 | `visitId`、`registrationId`、`patientId`、`departmentId`、`queueNo`、`revision` | 大屏、BI、HIS | 新增待登记 |
| `fl.cln.visit.triaged.v1` | 分诊 | `visitId`、`triageLevel`、`vitals`（脱敏摘要）、`revision` | 医生站、BI | 新增待登记 |
| `fl.cln.queue.called.v1` | 叫号 | `ticketId`、`visitId`、`queueNo`、`callCount`、`revision` | 大屏、消息中心 | 新增待登记 |
| `fl.cln.visit.started.v1` | 接诊 | `visitId`、`patientId`、`doctorId`、`departmentId`、`startedAt`、`revision` | CLN-V03、FIN-V01b、BI | 蓝图已列 |
| `fl.cln.visit.finished.v1` | 结束 | `visitId`、`patientId`、`orderCount`、`diagnosisSummary`、`finishedAt`、`revision`、`effectiveAt` | FIN-V01a（汇总费用）、LIS/PACS、BI | 蓝图已列 |
| `fl.cln.visit.transferred.v1` | 转诊 | `visitId`、`newVisitId`、`toDepartmentId`、`reason`、`revision` | 队列、BI | 新增待登记 |

`revision` 与 `cln_visit.version` 对齐；`effectiveAt` 用于跨日就诊（夜间门诊）归属账期。

---

## 9. 页面清单

应用：`fl-cln-visit`，入口 `/apps/cln?tab=visit`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `queue_board` | 队列看板 | `?tab=visit&vv=queue` | `cln:visit:read` | 叫号、过号、优先级调整 | 空态、断连（大屏离线） |
| `triage_desk` | 分诊台 | `?tab=visit&vv=triage` | `cln:visit:triage` | 录入体征、分级、复测 | 越界校验、降级理由必填 |
| `visit_list` | 就诊列表 | `?tab=visit&vv=list` | `cln:visit:read` | 筛选、进入就诊、转诊 | 空态、无权限 |
| `visit_detail` | 就诊工作台 | `?tab=visit&vv=detail&id={id}` | `cln:visit:read` | 接诊、结束、转诊、查看医嘱 | 病历未签名拦截提示 |
| `queue_screen` | 大屏数据 | `?tab=visit&vv=screen` | `cln:visit:read` | 只读轮播 | 无数据占位 |

交互要求：叫号按钮防抖；结束就诊前以清单形式展示「未签名病历 / 草稿医嘱 / 未生成费用」三类阻断项，可一键跳转处理。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 已挂号患者 | 签到 | 生成就诊与队列票，`waitingAhead` 正确，重复签到返回同一 `visitId` |
| A2 | 非当日挂号 | 签到 | 拒绝，`FL210222` |
| A3 | 两名患者队列 | 叫号 | 仅被叫者 `CALLED`，其他人顺序不变 |
| A4 | 1 级分诊患者 | 插入队列 | 排在队首，其他患者顺序不变且可见原因 |
| A5 | 同一队列票 | 两终端并发叫号 | 仅一次成功，另一次 `FL210321` |
| A6 | 病历未签名 | 结束就诊 | 拒绝，`FL210621`，定位病历 |
| A7 | 有草稿医嘱 | 结束就诊 | 拒绝，`FL210622` |
| A8 | 费用服务不可用 | 结束就诊 | 就诊 `FINISHED`，费用待生成，恢复后自动补齐 |
| A9 | 跨科室医生 | 接诊他科患者 | `FL210421` |
| A10 | 转诊 | 转诊到内科 | 原就诊 `TRANSFERRED`，新就诊与队列票生成，挂号费不重复 |
| A11 | 日 500 人次 | 叫号与接诊 | 队列接口 P95 ≤ 500ms，状态无错乱 |

---

## 11. 依赖关系

### 11.1 业务单元与模块

| 依赖 | 用途 | 未开通/未交付 |
| --- | --- | --- |
| `CLN-V01` | 患者信息 | 阻断 |
| `CLN-V02a` | 挂号单与排队号 | 阻断（无挂号不可签到） |
| P0-2 组织人事 | 科室、医生 | 阻断 |
| P2-16 设施与空间（可选） | 诊室分配 | 不影响主链 |
| `CLN-V03` | 医嘱与病历；结束就诊校验 | 未交付时无法完成闭环，只能演示签到叫号 |
| `FIN-V01a` | 费用汇总与收费 | 未交付时结束就诊降级为「待汇总」，不可收费 |
| PLT-V02 | 院区/科室数据范围 | 未交付禁止上线 |

### 11.2 套件工厂

```yaml
code: CLN-V02b
name: 签到分诊与接诊
version: 1.0.0
host_domain: CLN
delivery_form: DOM
requires_units: [P0-2]
requires_extensions: [CLN-V01, CLN-V02a]
optional_connectors: []
entities: [cln_visit, cln_queue_ticket, cln_triage_record, cln_visit_transfer]
apis: [POST /api/cln/registrations/{id}/check-in, POST /api/cln/visits, POST /api/cln/visits/{id}/finish]
events: [fl.cln.visit.started.v1, fl.cln.visit.finished.v1, fl.cln.visit.checked_in.v1]
permissions: [cln:visit:read, cln:visit:start, cln:visit:finish, cln:visit:triage, cln:visit:transfer, cln:queue:call]
feature_flags:
  - { key: cln.visit.require_emr_signed, default: "true" }
  - { key: cln.queue.max_skip, default: "3" }
data_scope_dimensions: [legal_entity, campus, department]
```

### 11.3 连接器

本模块不直接依赖连接器；签到时若客户使用 HIS 排队系统，由 `his-generic` 同步队列状态（可选，C2）。连接器不可用时以 CLN 队列为准，页面提示「未同步 HIS 排队」。

### 11.4 合规

分诊记录含生命体征，属敏感健康数据：仅本科室可见，跨科室需 `cln:visit:read` + 数据范围；大屏只展示排队号，不展示姓名全称与诊断。
