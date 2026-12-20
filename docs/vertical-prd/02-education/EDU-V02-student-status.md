# EDU-V02 · 学籍与异动

> 模块：`EDU-V02`｜交付形态：`DOM`（`fl-biz-edu`，独立库）｜优先级：P0｜core 能力：`student.status`
> 上游：`industry-matrix/02-gap-module-catalog.md` §12｜契约：[contracts/education.openapi.yaml](../contracts/education.openapi.yaml)
> 应用：`fl-edu-student`（`/apps/edu?tab=student`）｜错误码段：`FL22` 序号块 `11-19`
> 边界：只做学生档案、学籍注册、学期注册、异动（转专业/转班/休学/复学/退学/延期）、毕业审核与发证；排课与考务见 `EDU-V01`，学费与退费见 `FIN-V02`。

---

## 1. 范围与边界

### 1.1 目标

1. 学籍是学生在校身份的**唯一事实源（SoR）**：一个自然人在同一层次只能有一个有效学籍，学号租户内唯一。
2. 支持「报到建档 → 学籍注册 → 学期注册」三段式：报到由 `EDU-V03` 触发，学期注册按学期批量执行。
3. 异动全覆盖：转专业、转班、休学、复学、退学、延期毕业、转入/转出、学籍信息纠错；每笔异动有申请、审批、生效日期与留痕。
4. 生效日期驱动：审批通过不等于状态变更，`effectiveDate` 到期由定时任务执行并发布事件（支持未来生效与撤回）。
5. 毕业审核结构化：学费结清、学分（或课程）完成、处分与材料四项校验，通过后可发证并触发学籍 `GRADUATED`。

### 1.2 不做

- 不做成绩录入、绩点、补考重修（`EDU-V04`，P1）；毕业学分校验以 `EDU-V04` 或导入结果为准，未开通时降级为人工勾选。
- 不做选课与学分制排课（`EDU-V01` 只到教学班与课表）。
- 不做省级学籍系统/学信网数据上报（`BI-V02` P2，MVP 只导出标准模板）。
- 不做收费、票据、退费金额计算（`FIN-V02`），本模块只消费 `feeStatus` 并作为校验条件。
- 不做奖惩、资助、党团、宿舍与一卡通（不在教育 MVP 范围）。

### 1.3 与既有单元的边界

| 能力 | 归属 | 本模块行为 |
| --- | --- | --- |
| 学生报名、录取、报到 | EDU-V03 | 只接收 `applicationId`/`offerId`/`enrollmentId`，不反向修改招生单 |
| 班级（行政班） | EDU-V01 `edu_class` | 只引用 `class_id`；转班由本模块发异动，班级容量由 EDU-V01 校验 |
| 学费账单与缴费 | FIN-V02 | 只存 `feeStatus` 快照与 `billId` 列表引用 |
| 教职工、院系、专业 | HCM P0-2 | 只引用 ID 与名称快照 |
| 档案与知识库 | OAC（P1-21） | 学籍卡归档走档案接口，不复制档案库 |

---

## 2. 角色与权限

### 2.1 角色与数据范围

| 角色码 | 来源 | 权限 | 数据范围 |
| --- | --- | --- | --- |
| `EDU_REGISTRAR` | 新增，待 IAM 落库 | `edu:student:read/write/status`、`edu:admission:read` | 本院系（可授全校区） |
| `EDU_ACADEMIC_AFFAIRS` | 新增，待 IAM 落库 | `edu:student:read`（只读）、`edu:academic:*` | 本校区 |
| `EDU_CLASS_ADVISOR` | 新增，待 IAM 落库 | `edu:student:read` | 本人所带班级 |
| `EDU_TEACHER` | 新增，待 IAM 落库 | `edu:student:read`（限本人教学班学生） | 本人授课班级 |
| `EDU_ADMISSION_OFFICER` | 新增，待 IAM 落库 | `edu:student:read`（报到核对用） | 本校区 |
| `FINANCE_MANAGER` / `FINANCE_ACCOUNTANT` | 既有 | `fin:education:read`、`edu:student:read`（对账用） | 本校区 |
| `TENANT_ADMIN` | 既有 | 全部 | 全校区 |
| 学生 / 家长（C 端） | 新增，待 IAM 落库 | 查本人/本人子女学籍卡、课表、缴费 | 本人 |

### 2.2 权限码与操作映射

| 权限码 | 覆盖操作 |
| --- | --- |
| `edu:student:read` | 花名册、学籍卡、异动记录、学期注册状态、统计报表（导出需审批） |
| `edu:student:write` | 建档、修改基础信息（姓名/证件需审批）、批量导入、班级分配 |
| `edu:student:status` | 学期注册、异动申请与审批、生效、撤回、毕业审核与发证、学籍状态纠错 |

「学号重排 / 学籍删除」为高危操作：不提供物理删除，只提供 `WITHDRAWN`（退学）与信息纠错留痕；纠错需 `edu:student:status` + 二次确认。

### 2.3 敏感字段

| 字段 | 处理 | 可见角色 |
| --- | --- | --- |
| `id_card` | 密文 + `id_card_hash` 盲索引，展示掩码 | `EDU_REGISTRAR`；明文需 PLT-V03 字段权限 + 审计 |
| `phone` / `guardian_phone` | 密文 + 盲索引 | `EDU_REGISTRAR`、`EDU_CLASS_ADVISOR`（本班） |
| 家庭住址、监护人证件 | 密文 | `EDU_REGISTRAR` |
| 处分/退学原因、心理与健康备注 | 明文但字段级受限 | `EDU_REGISTRAR`、`EDU_CLASS_ADVISOR`（本班）；教师不可见 |
| 学籍卡 PDF | 水印 + 下载审计（含 `studentNo`、下载人、时间） | 授权角色 + 学生本人 |

红线：学籍明细（证件号、住址、监护人）不得进入 BI 明细层；对外提供的在校生报表只含 `studentNo`（脱敏）、专业、年级、状态计数。

---

## 3. 主流程

### 3.1 学籍建档（报到触发）

1. 【系统】消费 `fl.edu.admission.enrolled.v1` 或接收 `POST /api/edu/students`（`sourceType=ADMISSION`）。
2. 【系统】事务内：按 `applicationId` 幂等查重（已存在直接返回原档案）→ 校验证件盲索引在同层次无在籍学籍 → 按学号规则生成 `student_no` → 写 `edu_student`（`status=PRE_ENROLLED`）→ 写首学期 `edu_student_status`（`registration_status=REGISTERED`，来源为报到）→ 状态 `ENROLLED` → Outbox。
3. 【系统】发布 `fl.edu.student.registered.v1`（消费方：FIN-V02 生成学期账单、EDU-V01 教学班编入、BI、OAC 家校绑定）。
4. 【学籍管理员】分班：`PATCH /api/edu/students/{studentId}` 写 `classId`（行政班）；也可批量分班。

### 3.2 学期注册

1. 【学籍管理员/班主任】学期开学前发起批量注册：`POST /api/edu/students/registrations/batch`（按校区/年级/专业/班级），或学生自助 `POST /api/edu/students/{studentId}/registrations`。
2. 【系统】逐生校验：学籍 `status=ENROLLED`（`SUSPENDED` 不注册、`WITHDRAWN/GRADUATED` 拒绝）→ `feeStatus` 是否满足注册阈值（`feature_flag edu.student.register_fee_gate`，默认 `ARREARS_OVER_30_DAYS` 阻断）→ 写 `edu_student_status`（`REGISTERED`）→ `registration_status=REGISTERED`。
3. 【系统】批量结果返回成功/失败明细（失败带错误码与原因），失败可按条件重试；发布 `fl.edu.student.term_registered.v1`（新增待登记）。
4. 【系统】学期关闭（`PLT` 学期字典 `CLOSED`）后禁止补注册，需 `edu:student:status` 走「暂缓注册解除」特批并留痕。

### 3.3 异动申请与审批

1. 【学籍管理员/班主任/学生】`POST /api/edu/students/{studentId}/status-changes` 提交异动：`changeType`、`effectiveDate`、原因、附件（如退学申请、医院证明）。
2. 【系统】校验：当前学籍状态允许该异动（§5.2）→ 同一学生同一 `effectiveDate` 无在办/已生效冲突异动（`FL220213`）→ 生成异动号 `STC{yyyyMMdd}{6 位}` → `approvalStatus=PENDING`。
3. 【审批人】`POST /api/edu/students/{studentId}/status-changes/{changeId}/approve`：`APPROVED` 或 `REJECTED`（原因必填）；审批链按 `changeType` 配置（退学需二级审批）。
4. 【系统】审批通过后**不立即改状态**：
   - `effectiveDate <= today`：立即在审批事务内生效（`EFFECTIVE`）。
   - `effectiveDate > today`：置 `EFFECTIVE` 待执行，由定时任务（每小时）在生效日执行。
5. 【系统】生效执行：改写 `edu_student` 的 `status`/`major_code`/`class_id`/`expected_graduation_date` → 追加 `edu_student_status` 快照（转专业需同步下学期教学班与账单，走事件）→ 发布 `fl.edu.student.status_changed.v1`。
6. 【系统】转专业/转班成功后，`EDU-V01` 消费事件调整教学班；`FIN-V02` 消费事件按新专业重算下学期账单（已缴费用不退，差额在下一期账单调整）。

### 3.4 休学与复学

1. 休学：`changeType=SUSPEND`，必填 `suspendReason`、`expectedResumeDate`（默认 1 学年后）；生效后 `status=SUSPENDED`，学期注册冻结。
2. 复学：`changeType=RESUME`，仅 `SUSPENDED` 可提交；生效后 `status=ENROLLED`，按复学学期重建 `edu_student_status` 快照，`expected_graduation_date` 顺延一个休学期。
3. 休学期满未复学：定时任务在 `expectedResumeDate + 30 天` 仍为 `SUSPENDED` 时生成待办提醒；超期 1 学期可发起退学（人工审批，不自动退学）。

### 3.5 退学

1. 申请 `changeType=WITHDRAW`，必填原因（`PERSONAL`/`TRANSFER_OUT`/`ACADEMIC`/`DISCIPLINE`/`OTHER`）与附件。
2. 审批：班主任 → 院系 → 学籍管理员（二级审批），通过后 `effectiveDate` 生效，`status=WITHDRAWN`。
3. 生效后发布 `fl.edu.student.status_changed.v1`；`FIN-V02` 消费后按退费规则发起退费（按课时/按学期比例），退费结果回写 `feeStatus`。
4. 退学不可复学（`FL220211`）；如重新入学需重新报名（`EDU-V03`）并生成新学籍（新 `student_no`）。

### 3.6 毕业审核与发证

1. 【学籍管理员】`POST /api/edu/students/{studentId}/graduation` 或批量发起：`graduationType=GRADUATE/COMPLETE/INCOMPLETE`。
2. 【系统】校验四项：学费结清（`feeStatus=CLEAR`）、学分/课程完成（`EDU-V04` 或导入结果，未开通时人工勾选 `creditsOk`）、无未解除处分（`disciplineOk`）、材料齐全（`materialsOk`）；任一不满足 → `PENDING` 并返回 `FL220611`。
3. 【审批人】`POST /api/edu/students/{studentId}/graduation/approve` → `APPROVED`；`POST /api/edu/students/{studentId}/graduation/issue` 生成证书号（`CERT{year}{6 位}`）→ `ISSUED`。
4. 【系统】发证后 `edu_student.status=GRADUATED`（`COMPLETE`→结业、`INCOMPLETE`→肄业），写 `actual_graduation_date`，发布 `fl.edu.student.graduated.v1`。
5. 【系统】毕业即冻结：不可再提交异动（除信息纠错）；学期注册拒绝。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 异动参数非法 | 生效日期早于入学日、`changeType` 与必填项不匹配、附件缺失 | 拒绝提交，字段级提示 | 是 | `FL220111` |
| E2 | 学籍状态不允许 | 对 `GRADUATED` 提异动、对 `WITHDRAWN` 提复学、`SUSPENDED` 学期注册 | 拒绝并展示允许动作 | 是 | `FL220211` |
| E3 | 学号/学籍重复 | 同证件同层次已有在籍；学号号段冲突 | 拒绝建档，提示已有学籍（返回 `studentNo` 掩码） | 是 | `FL220212` |
| E4 | 同期异动冲突 | 同一学生同一 `effectiveDate` 存在 `PENDING/APPROVED/EFFECTIVE` 异动 | 拒绝，提示先处理在办异动 | 是 | `FL220213` |
| E5 | 学期已关闭/未开放 | 目标学期字典非 `OPEN` | 拒绝学期注册 | 是 | `FL220214` |
| E6 | 版本冲突 | 并发编辑同一学生/异动单 | 拒绝，返回最新 `version` | 是 | `FL220311` |
| E7 | 跨院系越权 | 非本院系学籍管理员操作 | 拒绝并记录审计 | 是 | `FL220411` |
| E8 | 欠费阻断注册 | `feeStatus` 命中注册门禁阈值 | 阻断，提示缴费或申请特批（特批留痕） | 是 | `FL220611` |
| E9 | 毕业条件不满足 | 欠费 / 学分不足 / 处分未解除 / 材料缺 | 保持 `PENDING`，返回缺失项清单 | 是 | `FL220611` |
| E10 | 生效时依赖不可用 | 转专业需 EDU-V01 调整教学班、退学需 FIN 发起退费，下游超时 | 学籍生效照常提交（本地事务），下游事件重试；失败进死信并生成待办 | 否 | `FL220711` |
| E11 | 招生/学籍服务不可用 | 报到建档时 EDU-V03 或内部服务不可用 | 由 `EDU-V03` 回滚报到单；本模块不产生半成品档案 | 是 | `FL220711` |
| E12 | 批量注册/导入超限 | 单批 > 5000 行 | 拒绝，提示拆分或按条件分批 | 是 | `FL220811` |
| E13 | 生效日期被人工提前 | 审批人试图把 `effectiveDate` 改为过去日期覆盖已生效记录 | 拒绝改期（只能撤回未生效单并新建） | 是 | `FL220111` |
| E14 | 学号规则并发 | 定时批量建档撞号 | 号段预取 + 唯一约束兜底，冲突自动重试 3 次 | 否 | `FL220311` |
| E15 | 重复消费报到事件 | `fl.edu.admission.enrolled.v1` 重投 | 按 `applicationId` 幂等，返回原学籍，不建第二档 | 否 | — |

---

## 5. 状态机

### 5.1 学籍状态 `edu_student.status`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `PRE_ENROLLED` | 已建档待入学（保留入学资格） | 注册、退学（放弃入学） | `ENROLLED`、`WITHDRAWN` |
| `ENROLLED` | 在籍（在读） | 学期注册、休学、退学、转专业、毕业审核 | `SUSPENDED`、`WITHDRAWN`、`GRADUATED`、`COMPLETED`、`INCOMPLETE` |
| `SUSPENDED` | 休学 | 复学、退学 | `ENROLLED`、`WITHDRAWN` |
| `WITHDRAWN` | 退学（终态） | 只读（仅信息纠错） | — |
| `GRADUATED` | 毕业（终态） | 只读（补发证书走证书管理，不改状态） | — |
| `COMPLETED` | 结业（终态） | 只读 | — |
| `INCOMPLETE` | 肄业（终态） | 只读 | — |

非法迁移（`GRADUATED → ENROLLED`、`WITHDRAWN → ENROLLED`、`SUSPENDED → GRADUATED`）返回 `FL220211`。所有终态不可回退；如录入错误，只能通过 `STATUS_CORRECT`（纠错）异动，需二级审批并写 `diff` 留痕。

### 5.2 异动类型与前置校验

| `changeType` | 允许的当前状态 | 目标状态 | 关键必填 | 生效影响 |
| --- | --- | --- | --- | --- |
| `MAJOR_TRANSFER` 转专业 | `ENROLLED` | 不变 | `toMajorCode`、`toDepartmentId`、审批链 | 专业与院系变更、教学班重挂、下学期账单重算 |
| `CLASS_ADJUST` 转班 | `ENROLLED` | 不变 | `toClassId`、班级容量校验（EDU-V01） | 行政班变更、课表变更 |
| `SUSPEND` 休学 | `ENROLLED` | `SUSPENDED` | `suspendReason`、`expectedResumeDate` | 注册冻结、预计毕业日期顺延 |
| `RESUME` 复学 | `SUSPENDED` | `ENROLLED` | `resumeTerm` | 重建学期快照、教学班编入 |
| `WITHDRAW` 退学 | `ENROLLED`、`SUSPENDED`、`PRE_ENROLLED` | `WITHDRAWN` | `withdrawReason`、二级审批 | 触发退费、教学班移除 |
| `EXTEND` 延期毕业 | `ENROLLED` | 不变 | `extendToTerm` | `expectedGraduationDate` 顺延 |
| `TRANSFER_IN` 转入 | 无学籍（新建） | `ENROLLED` | 原校信息、成绩单 | 建档 + 首学期快照 |
| `TRANSFER_OUT` 转出 | `ENROLLED` | `WITHDRAWN` | 接收校信息 | 同退学（可全额/按比例退费） |
| `STATUS_CORRECT` 纠错 | 任意（除终态） | 目标状态 | 纠错依据、二级审批 | 修正状态与快照，写 `diff` |

### 5.3 异动单状态 `edu_status_change.approval_status`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 草稿 | 编辑、提交、删除 | `PENDING` |
| `PENDING` | 待审批 | 审批通过、驳回、撤回 | `APPROVED`、`REJECTED`、`CANCELLED` |
| `APPROVED` | 已批准待生效 | 到期生效、撤回 | `EFFECTIVE`、`CANCELLED` |
| `REJECTED` | 已驳回 | 重新申请（新建单） | — |
| `EFFECTIVE` | 已生效 | 只读（如需纠正走纠错） | — |
| `CANCELLED` | 已撤回 | 只读 | — |

### 5.4 三个独立字段（不得混用）

| 字段 | 所在表 | 语义 | 取值 |
| --- | --- | --- | --- |
| `status` | `edu_student` | 学籍法定状态 | §5.1 六值 |
| `registration_status` | `edu_student_status`（按学期） | 本学期是否完成注册 | `UNREGISTERED`/`REGISTERED`/`DEFERRED`/`EXEMPT` |
| `fee_status` | `edu_student`（快照） | 财务欠费状态，由 `FIN-V02` 事件更新 | `CLEAR`/`PARTIAL`/`ARREARS` |

规则：`status` 是唯一的状态机，`registration_status` 每学期一条，`fee_status` **只作校验条件与展示**，任何流程不得用 `fee_status` 反推学籍状态；`paymentStatus` 属账单（FIN），本模块不持有。

---

## 6. 核心实体与字段

> 全部表含 `00-common-contract.md` §3 必备字段，下表不重复。SoR：学生与学籍在 EDU；`feeStatus` 为 FIN 事件派生副本；`class_id`、`major_code` 为引用 + 快照。

### 6.1 `edu_student`（学生档案）

| 字段 | 类型 | 必填 | 说明/约束 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `stu_` 前缀 |
| `student_no` | varchar(32) | 是 | 学号，`feature_flag edu.student.no_rule` 生成，租户内唯一 |
| `name` | varchar(64) | 是 | 姓名 |
| `gender` / `birth_date` | varchar(8) / date | 是 | |
| `id_card_enc` / `id_card_hash` | bytea / char(64) | 是 | 密文 + 盲索引 |
| `phone_enc` / `phone_hash` | bytea / char(64) | 是 | |
| `guardian_name_enc` / `guardian_phone_enc` | bytea | 否 | 未成年必填 |
| `campus_id` | char(26) | 是 | 数据范围维度 |
| `department_id` | char(26) | 是 | 院系 |
| `major_code` / `major_name` | varchar(32)/(128) | 是 | 主修专业 |
| `class_id` | char(26) | 否 | 行政班（EDU-V01 `edu_class`，`class_type=ADMIN`） |
| `grade` | varchar(8) | 是 | 年级，如 `2026` |
| `level` | varchar(24) | 是 | `SECONDARY_VOCATIONAL`/`HIGHER_VOCATIONAL`/`UNDERGRADUATE`/`TRAINING` |
| `study_form` | varchar(16) | 是 | `FULL_TIME`/`PART_TIME`/`ONLINE` |
| `enrollment_date` | date | 是 | 入学日期 |
| `expected_graduation_date` | date | 是 | 预计毕业（休学/延期顺延） |
| `actual_graduation_date` | date | 否 | 实际毕业 |
| `status` | varchar(16) | 是 | §5.1 |
| `fee_status` | varchar(16) | 是 | `CLEAR/PARTIAL/ARREARS`（FIN 事件副本） |
| `application_id` / `offer_id` / `enrollment_id` | char(26) | 否 | 招生来源引用 |
| `external_ref` | jsonb | 否 | 原校学号、省学籍号等 |
| `remark` | varchar(500) | 否 | |

索引/唯一：`UNIQUE(tenant_id, student_no)`；`UNIQUE(tenant_id, id_card_hash, level) WHERE status <> 'WITHDRAWN'`；`INDEX(tenant_id, campus_id, department_id, status)`；`INDEX(tenant_id, class_id, status)`；`INDEX(tenant_id, grade, major_code)`。

### 6.2 `edu_student_status`（学期学籍快照）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `sst_` 前缀（新增，待注册） |
| `student_id` | char(26) | 是 | |
| `term` | varchar(16) | 是 | `2026-2027-1` |
| `school_year` | varchar(9) | 是 | `2026-2027` |
| `grade` / `major_code` / `class_id` | — | 是/是/否 | 学期快照 |
| `status` | varchar(16) | 是 | 学期内的学籍状态快照 |
| `registration_status` | varchar(16) | 是 | `UNREGISTERED/REGISTERED/DEFERRED/EXEMPT` |
| `registered_at` / `registered_by` | timestamptz / char(26) | 否 | |
| `fee_status` | varchar(16) | 是 | 注册时财务快照 |
| `source` | varchar(16) | 是 | `ADMISSION`/`BATCH`/`SELF`/`MANUAL` |

索引/唯一：`UNIQUE(tenant_id, student_id, term)`；`INDEX(tenant_id, term, campus_id, registration_status)`。

### 6.3 `edu_status_change`（异动单）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `stc_` 前缀（新增，待注册） |
| `change_no` | varchar(40) | 是 | `STC{yyyyMMdd}{6 位}` |
| `student_id` | char(26) | 是 | |
| `change_type` | varchar(24) | 是 | §5.2 九类 |
| `apply_date` | date | 是 | 申请日期 |
| `effective_date` | date | 是 | 生效日期（不得早于入学日） |
| `term` | varchar(16) | 是 | 归属学期 |
| `from_status` / `to_status` | varchar(16) | 否/是 | 目标学籍状态（转专业等为不变） |
| `from_major` / `to_major` | varchar(32) | 否 | |
| `from_class_id` / `to_class_id` | char(26) | 否 | 转班校验 EDU-V01 班级容量 |
| `from_department_id` / `to_department_id` | char(26) | 否 | |
| `suspend_reason` / `expected_resume_date` | varchar(64) / date | 否 | 休学必填 |
| `withdraw_reason` | varchar(24) | 否 | `PERSONAL/TRANSFER_OUT/ACADEMIC/DISCIPLINE/OTHER` |
| `reason` | varchar(500) | 是 | 申请说明 |
| `attachments` | jsonb | 否 | 证明材料 |
| `approval_status` | varchar(16) | 是 | §5.3 |
| `approver_id` / `approver_name` / `approved_at` | — | 否 | 审批人（二级审批时存 jsonb 链） |
| `approval_chain` | jsonb | 否 | `[{node,approverId,decision,comment,at}]` |
| `effective_at` | timestamptz | 否 | 实际生效时间 |
| `diff` | jsonb | 否 | 生效前后字段差异（纠错必填） |

索引/唯一：`UNIQUE(tenant_id, change_no)`；`UNIQUE(tenant_id, student_id, effective_date) WHERE approval_status IN ('PENDING','APPROVED','EFFECTIVE')`；`INDEX(tenant_id, approval_status, effective_date)`；`INDEX(tenant_id, student_id, change_type)`。

### 6.4 `edu_graduation`（毕业审核）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `grd_` 前缀（新增，待注册） |
| `student_id` | char(26) | 是 | |
| `term` | varchar(16) | 是 | 毕业学期 |
| `graduation_type` | varchar(16) | 是 | `GRADUATE`/`COMPLETE`/`INCOMPLETE` |
| `audit_status` | varchar(16) | 是 | `DRAFT`/`PENDING`/`APPROVED`/`REJECTED`/`ISSUED` |
| `credits_ok` / `fee_ok` / `discipline_ok` / `materials_ok` | boolean | 是 | 四项校验结果 |
| `audit_detail` | jsonb | 否 | 缺失项清单与来源（`EDU-V04`/`FIN-V02`/人工） |
| `certificate_no` | varchar(40) | 否 | `CERT{year}{6 位}` |
| `issued_at` / `issued_by` | timestamptz / char(26) | 否 | |
| `remark` | varchar(500) | 否 | |

索引/唯一：`UNIQUE(tenant_id, student_id) WHERE audit_status <> 'REJECTED'`；`UNIQUE(tenant_id, certificate_no)`；`INDEX(tenant_id, term, audit_status)`。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/edu/students` | `edu:student:read` | — | 花名册分页（校区/院系/专业/年级/班级/状态/关键字） |
| POST | `/api/edu/students` | `edu:student:write` | `Idempotency-Key` | 建档（报到或手工） |
| GET | `/api/edu/students/{studentId}` | `edu:student:read` | — | 学籍卡详情 |
| PATCH | `/api/edu/students/{studentId}` | `edu:student:write` | `If-Match` | 修改基础信息/分班（姓名证件需 `edu:student:status`） |
| GET | `/api/edu/students/{studentId}/status` | `edu:student:read` | — | 当前学籍状态 + 最近 4 学期快照 |
| POST | `/api/edu/students/{studentId}/registrations` | `edu:student:status` | `Idempotency-Key` | 单生学期注册 |
| POST | `/api/edu/students/registrations/batch` | `edu:student:status` | `Idempotency-Key` | 批量学期注册（≤ 5000） |
| GET | `/api/edu/students/{studentId}/status-changes` | `edu:student:read` | — | 异动记录 |
| POST | `/api/edu/students/{studentId}/status-changes` | `edu:student:status` | `Idempotency-Key` | 提交异动 |
| POST | `/api/edu/students/{studentId}/status-changes/{changeId}/approve` | `edu:student:status` | `Idempotency-Key` | 审批（通过/驳回） |
| POST | `/api/edu/students/{studentId}/status-changes/{changeId}/cancel` | `edu:student:status` | — | 撤回未生效异动 |
| POST | `/api/edu/students/{studentId}/graduation` | `edu:student:status` | `Idempotency-Key` | 发起毕业审核 |
| POST | `/api/edu/students/{studentId}/graduation/approve` | `edu:student:status` | — | 毕业审核通过/驳回 |
| POST | `/api/edu/students/{studentId}/graduation/issue` | `edu:student:status` | `Idempotency-Key` | 发证（写证书号并置学籍终态） |
| GET | `/api/edu/students/{studentId}/card` | `edu:student:read` | — | 学籍卡 PDF（水印 + 下载审计） |
| POST | `/api/edu/students/import` | `edu:student:write` | `Idempotency-Key` | 批量导入建档（Excel 模板，≤ 5000 行） |
| GET | `/api/edu/students/statistics` | `edu:student:read` | — | 在校生统计（按校区/院系/专业/年级/状态） |
| GET | `/open/v1/edu/students/{studentId}/status` | 开放 scope `edu.student.read` | — | 合作方（家校/一卡通）读取脱敏学籍状态 |

通用要求：写接口带 `Idempotency-Key`；更新带 `If-Match`/`version`，冲突 `FL220311`；分页 `page/size`（上限 100）；所有响应 `{code,message,requestId,data}`。

### 7.1 建档请求/响应

```json
{
  "applicationId": "apl_01J9K4A7...",
  "offerId": "ofr_01J9K5...",
  "enrollmentId": "enr_01J9K6...",
  "name": "李明",
  "gender": "MALE",
  "birthDate": "2008-01-01",
  "idCard": "310101200801011234",
  "phone": "13800005678",
  "campusId": "cmp_01J9...",
  "departmentId": "dept_01J9...",
  "majorCode": "510201",
  "grade": "2026",
  "level": "HIGHER_VOCATIONAL",
  "studyForm": "FULL_TIME",
  "enrollmentDate": "2026-09-01",
  "sourceType": "ADMISSION"
}
```

```json
{
  "code": "OK", "message": "success", "requestId": "b4f17812-...",
  "data": {
    "studentId": "stu_01J9K7...",
    "studentNo": "2026510201000001",
    "status": "ENROLLED",
    "term": "2026-2027-1",
    "registrationStatus": "REGISTERED",
    "feeStatus": "CLEAR",
    "duplicated": false
  }
}
```

### 7.2 异动提交请求

```json
{
  "changeType": "SUSPEND",
  "effectiveDate": "2027-03-01",
  "term": "2026-2027-2",
  "suspendReason": "MEDICAL",
  "expectedResumeDate": "2027-09-01",
  "reason": "因病休学一学期，附三甲医院诊断证明",
  "attachments": [{ "fileId": "f_01J9...", "fileName": "诊断证明.pdf", "fileType": "MEDICAL_PROOF", "size": 512000 }]
}
```

响应：`{ "statusChangeId": "stc_01J9...", "changeNo": "STC20261220000008", "approvalStatus": "PENDING", "effectiveDate": "2027-03-01", "fromStatus": "ENROLLED", "toStatus": "SUSPENDED" }`

### 7.3 毕业审核响应

```json
{
  "graduationId": "grd_01J9...",
  "studentId": "stu_01J9K7...",
  "graduationType": "GRADUATE",
  "auditStatus": "PENDING",
  "checks": { "creditsOk": true, "feeOk": false, "disciplineOk": true, "materialsOk": true },
  "blockingReasons": [{ "code": "FL220611", "message": "欠费 3200.0000 元，需结清后发证", "source": "FIN-V02" }]
}
```

### 7.4 错误码

| 码 | HTTP | 含义 | 典型场景 |
| --- | --- | --- | --- |
| `FL220111` | 400 | 异动/建档参数非法 | 生效日期早于入学日、必填缺失、改期覆盖已生效单 |
| `FL220211` | 409 | 学籍状态不允许该操作 | 退学后复学、毕业后转专业 |
| `FL220212` | 409 | 学号或学籍重复 | 同证件同层次已有在籍 |
| `FL220213` | 409 | 同一生效日期异动冲突 | 同学生同天两条异动 |
| `FL220214` | 409 | 学期未开放/已关闭 | 关闭学期补注册 |
| `FL220311` | 409 | 并发/版本冲突 | 并发编辑、号段撞号 |
| `FL220411` | 403 | 数据范围外 | 跨院系/跨校区操作 |
| `FL220511` | 404 | 学生/异动/毕业单不存在 | 跨租户不可见 |
| `FL220611` | 422 | 前置条件不满足 | 欠费阻断注册、毕业条件未达成 |
| `FL220711` | 503 | 依赖不可用 | EDU-V01/FIN-V02/OAC 通知不可用 |
| `FL220811` | 429/503 | 容量或限流 | 批量注册/导入超限 |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.edu.student.registered.v1` | 学籍建档/注册成功 | `studentId`、`studentNo`、`campusId`、`departmentId`、`majorCode`、`classId`、`grade`、`term`、`enrollmentDate`、`sourceType`、`revision`、`effectiveAt`（入学日） | FIN-V02（学期账单）、EDU-V01（教学班编入）、BI、OAC-V01（家长绑定） | 蓝图已列 |
| `fl.edu.student.status_changed.v1` | 异动生效 | `statusChangeId`、`changeNo`、`studentId`、`changeType`、`fromStatus`、`toStatus`、`fromMajor`、`toMajor`、`fromClassId`、`toClassId`、`effectiveDate`、`term`、`revision`、`effectiveAt` | FIN-V02（退费/重算）、EDU-V01（班级与课表）、BI、OAC-V01、BI-V02（P2 上报） | 蓝图已列 |
| `fl.edu.student.graduated.v1` | 毕业/结业/肄业生效 | `studentId`、`studentNo`、`graduationId`、`graduationType`、`certificateNo`、`graduatedAt`、`term`、`revision`、`effectiveAt` | FIN-V02（清账/坏账）、OAC（档案归档）、BI、校友 CRM（可选） | 蓝图已列 |
| `fl.edu.student.term_registered.v1` | 学期注册完成 | `studentId`、`term`、`registrationStatus`、`feeStatus`、`registeredAt`、`revision`、`effectiveAt` | EDU-V01（课表下发）、OAC-V01、BI | 新增待登记 |
| `fl.edu.student.status_change_requested.v1` | 异动提交待审 | `statusChangeId`、`studentId`、`changeType`、`effectiveDate`、`revision`、`effectiveAt` | 工作台待办、OAC（审批通知） | 新增待登记 |

规则：

1. 事件与业务写入同事务（Outbox）；分区键 `tenant_id + studentId`。
2. `effectiveAt` 取业务生效日（异动生效日、入学日），与 `occurredAt`（事件产出时间）分离；未来生效异动的事件在生效执行时才发布，避免下游提前处理。
3. 消费方以 `eventId` 幂等 + `revision` 比较；`FIN-V02` 消费 `status_changed` 必须以 `statusChangeId` 为幂等键，防止重复退费。
4. 事件不含证件号、住址、监护人明文；仅 `studentNo`（可配置脱敏）与专业/班级标识。
5. 新增事件须在 `ecosystem/contracts/events/` 登记；`v1` 内只允许新增可选字段。

---

## 9. 页面清单

应用：`fl-edu-student`，入口 `/apps/edu?tab=student`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `student_roster` | 学籍花名册 | `?tab=student&rv=roster` | `edu:student:read` | 多维筛选、导出（审批）、批量分班 | 空态、加载态、导出审批提示 |
| `student_profile` | 学籍卡 | `?tab=student&rv=profile` | `edu:student:read` | 查看档案、异动记录、缴费状态、打印学籍卡 | 无权限字段掩码、敏感字段申请查看入口 |
| `student_import` | 批量建档/导入 | `?tab=student&rv=import` | `edu:student:write` | 下载模板、校验预览、导入、错误行下载 | 校验失败明细、超限提示（>5000 行） |
| `status_change_list` | 异动台账 | `?tab=student&rv=changes` | `edu:student:read` | 提交、查看进度、撤回 | 空态、在办高亮、冲突提示 |
| `status_change_approve` | 异动审批 | `?tab=student&rv=approve` | `edu:student:status` | 通过、驳回、查看附件与留痕 | 待办为空态、附件预览失败、二级审批提示 |
| `term_register` | 学期注册 | `?tab=student&rv=register` | `edu:student:status` | 按条件批量注册、失败重试、特批 | 欠费拦截清单、学期关闭态、部分成功态 |
| `graduation_audit` | 毕业审核 | `?tab=student&rv=graduation` | `edu:student:status` | 批量审核、查看缺失项、发证、导出名册 | 不通过原因、证书号冲突提示 |
| `student_stats` | 学籍统计 | `?tab=student&rv=stats` | `edu:student:read` | 在校生/异动/毕业趋势（T+1） | 空态、数据延迟标注 |

要求：学籍卡页面必须能一屏看到「学籍状态 / 本学期注册 / 欠费状态 / 异动在办」四块；状态徽标颜色与字典一致；所有导出入口标注审批要求。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 报到单 `CHECKED_IN` 且已发 `enrolled` 事件 | 重复调用建档接口 2 次 | 只生成 1 条 `edu_student`，第二次返回同一 `studentId`，`duplicated=true` |
| A2 | 异动 `effectiveDate=2027-03-01` | 2026-12-20 审批通过 | 学籍仍为 `ENROLLED`，异动单 `APPROVED`；2027-03-01 定时任务后置 `SUSPENDED` 且事件仅发 1 次 |
| A3 | 同一学生同一天已有一条 `PENDING` 休学 | 再提交转专业同生效日 | 返回 `FL220213`，不产生第二条异动单 |
| A4 | 学生欠费 45 天且门禁阈值为 30 天 | 学期注册 | 返回 `FL220611` 并在失败清单列出；特批后可注册并留痕 |
| A5 | 学生 `SUSPENDED` | 发起复学并生效 | `status=ENROLLED`，新学年学期快照已建，`expectedGraduationDate` 顺延一个学期 |
| A6 | 学生 `WITHDRAWN` | 发起复学 | 返回 `FL220211`，不产生异动单 |
| A7 | 学生 `GRADUATED` | 提交转专业 | 返回 `FL220211` |
| A8 | 毕业审核：欠费 3200 + 学分不足 | 发起审核 | `auditStatus=PENDING`，返回两项缺失，学籍不变，不发证 |
| A9 | 毕业审核四项全通过 | 发证 | `certificateNo` 生成且唯一，学籍 `GRADUATED`，`fl.edu.student.graduated.v1` 已发 |
| A10 | 非本院系学籍管理员 | 查询他院系学生 | `403 / FL220411`，审计日志有记录 |
| A11 | 导入 3000 行学生 | 提交导入 | 3 分钟内完成，成功数与文件行数一致，失败行可下载；6000 行返回 `FL220811` |
| A12 | 学期切换到 `2026-2027-2` | 查询学期注册 | 只返回新学期数据，上期快照只读、不可修改 |
| A13 | 500 并发生成学号 | 批量建档 | 无重号，冲突重试后全部成功或有明确失败原因 |
| A14 | 转专业生效 | 查看课表与账单 | EDU-V01 教学班已调整、FIN 下学期账单按新专业重算，历史账单不变 |

---

## 11. 依赖关系

### 11.1 依赖单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| `P0-2` 组织人事 | 校区/院系/专业/班主任 | 阻断（`VALIDATE` 失败） |
| `FIN-V02` 教育收费 | 学费账单、欠费状态、退费 | 阻断欠费门禁与退费联动；可关闭门禁（`register_fee_gate=NONE`）但需书面确认 |
| `EDU-V03` 招生与录取 | 报到建档来源 | 阻断「招生→学籍」链路；可手工建档（`sourceType=MANUAL`） |
| `EDU-V01` 教务 | 行政班、教学班 | 阻断分班与班级维度统计；学籍主链可用 |
| `EDU-V04` 成绩（P1） | 毕业学分校验 | 降级为人工勾选 `creditsOk` |
| `PLT-V02` 数据范围 | 校区/院系隔离 | 单校区部署，套件 `BOUNDARY_ONLY` |
| `PLT-V01` 套件安装 | 应用 `fl-edu-student` 与菜单物化、表结构初始化 | 阻断安装 |
| `PLT-V03` 敏感字段 | 证件/手机/监护人加密 | 阻断（合规红线） |
| `OAC-V01` 家校（P1） | 异动审批通知、家长绑定 | 不影响主链 |
| `BI-V02` 上报（P2） | 学籍数据上报模板 | 仅导出标准模板，人工报送 |

### 11.2 模块依赖

| 方向 | 模块 | 交互 |
| --- | --- | --- |
| 上游 | `EDU-V03` | 消费 `fl.edu.admission.confirmed.v1` 预建档案；`POST /api/edu/students` 由报到调用 |
| 上游 | `FIN-V02` | 消费 `fl.fin.education.bill.issued.v1` / `payment.received.v1` 更新 `feeStatus` |
| 下游 | `EDU-V01` | 消费 `registered`/`status_changed` 编入或移除教学班 |
| 下游 | `FIN-V02` | 消费 `status_changed`（`WITHDRAW`）触发退费；`graduated` 触发清账 |
| 旁路 | `BI-V01` | 在校生、异动、毕业数据集（聚合） |

### 11.3 `extension.yaml` 片段

```yaml
code: EDU-V02
name: 学籍与异动
version: 1.0.0
host_domain: EDU
host_version: ">=1.0.0 <2.0.0"
delivery_form: DOM
requires_units: [P0-2]
requires_extensions: [FIN-V02, EDU-V03]
optional_connectors: [edu-registry-connector]
entities: [edu_student, edu_student_status, edu_status_change, edu_graduation]
apis:
  - POST /api/edu/students
  - POST /api/edu/students/{id}/registrations
  - POST /api/edu/students/{id}/status-changes
  - POST /api/edu/students/{id}/status-changes/{changeId}/approve
  - POST /api/edu/students/{id}/graduation
  - POST /api/edu/students/{id}/graduation/issue
events:
  - fl.edu.student.registered.v1
  - fl.edu.student.status_changed.v1
  - fl.edu.student.graduated.v1
  - fl.edu.student.term_registered.v1
  - fl.edu.student.status_change_requested.v1
permissions: [edu:student:read, edu:student:write, edu:student:status]
feature_flags:
  - { key: edu.student.no_rule, default: "{year}{campusCode}{seq6}" }
  - { key: edu.student.register_fee_gate, default: "ARREARS_OVER_30_DAYS" }
  - { key: edu.student.suspend_default_terms, default: "1" }
  - { key: edu.student.import_max_rows, default: "5000" }
data_scope_dimensions: [legal_entity, campus, department]
```

### 11.4 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | 3 个权限码、5 个事件、依赖单元登记 | 终止 |
| `RESOLVE_EXTENSIONS` | `FIN-V02`、`EDU-V03` 闭包 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 建 4 张表 + 部分唯一索引（`WHERE status <> 'WITHDRAWN'`） | 回滚 |
| `BIND_CONNECTORS` | 无强制连接器；`edu-registry-connector` 可选 | 可跳过 |
| `BOOTSTRAP_MASTER_DATA` | 学籍状态、异动类型、退学原因、年级与层次字典；学号规则模板 | 回滚 |
| `APPLY_DATA_SCOPE` | 本院系/本校区默认规则 | 回滚 |
| `SAMPLE_DOCS` | 20 名学生 + 3 条异动样例（脱敏） | 可跳过 |
| `VERIFY_CAPABILITIES` | `student.status` 可用 | 阻断激活 |

### 11.5 连接器与降级

| 连接器 | 能力 | 认证级别 | 不可用时降级 |
| --- | --- | --- | --- |
| `edu-registry-connector`（预留，非 MVP） | 省级学籍/学信网数据交换 | — | 不绑定；导出标准模板人工报送，留痕 |
| `e-invoice` | 学籍证明/收费票据 | C2 | 手工票号 + 盖章扫描件 |
| `education-platform` | 在线教学 | — | **MVP 不做** |

连接器只读写映射与同步状态（`plt_connector*`），不写 `edu_*` 业务表。

### 11.6 数据范围与合规

- 数据范围：`campus` 强制、`department` 用于院系隔离；班主任与教师按「班级/教学班」缩小到个人范围（数据范围指纹进缓存 key）。
- 学生属未成年人时（`birth_date` 计算未满 18 岁），学籍卡对外提供与导出必须脱敏，家长端仅见本人子女。
- 学籍异动与毕业审核的审批链、附件、`diff` 保留 ≥ 10 年（学籍档案口径），归档到 OAC（P1-21）后只读。
- 学籍数据更正必须留痕（`STATUS_CORRECT` + `diff` + 二级审批），禁止数据库直改。
