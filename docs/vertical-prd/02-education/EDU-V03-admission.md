# EDU-V03 · 招生与录取

> 模块：`EDU-V03`｜交付形态：`DOM`（`fl-biz-edu`，独立库）｜优先级：P0｜core 能力：`admission.enroll`
> 上游：`industry-matrix/02-gap-module-catalog.md` §12｜契约：[contracts/education.openapi.yaml](../contracts/education.openapi.yaml)
> 应用：`fl-edu-admission`（`/apps/edu?tab=admission`）｜错误码段：`FL22` 序号块 `01-09`
> 边界：只做招生计划、报名、资料审核、考试/面试安排与成绩、录取、缴费确认、报到注册；学籍建档后的异动见 `EDU-V02`，收款与票据见 `FIN-V02`。

---

## 1. 范围与边界

### 1.1 目标

1. 按「学年 + 批次 + 校区 + 院系/专业 + 层次」维护招生计划，计划数、已录取数、已报到数可实时核对，不超录。
2. 支持线上（公众号/小程序/H5）、现场、合作渠道、CRM 线索转化四类报名入口，同一考生同一计划只有一条有效报名。
3. 资料审核支持「通过 / 退回补正 / 拒绝」，全过程留痕（谁、何时、改了什么、为什么）。
4. 考试/面试按场次编排，成绩录入后按分数线与名额自动判定入围，可人工干预并留痕。
5. 录取通知设置确认截止时间与定金/首期金额，缴费到账即确认录取；逾期未缴费自动失效并释放名额。
6. 报到注册一次完成「报到单 + 学生档案 + 首学期学籍快照」，不产生第二套学生台账。

### 1.2 不做

- 不做在线缴费收款与票据（`FIN-V02`），本模块只发起账单请求并消费到账事件。
- 不做学籍异动、学期注册、毕业（`EDU-V02`）。
- 不做考试题库、在线考试、阅卷与成绩分析（成绩由 `EDU-V04` 或导入承接；本模块只到「入学考试/面试成绩」）。
- 不做招生营销投放、线索评分（`CRM` P1-11 与 `AI`）。
- 不做与省级招生考试院的数据交换（属监管上报，MVP 不做）。

### 1.3 与既有单元的边界

| 能力 | 归属 | 本模块行为 |
| --- | --- | --- |
| 招生线索、咨询跟进、渠道商机 | CRM（P1-11、P1-10） | 只读 `crm_lead_id`，报名成功后回写「已转化」 |
| 学员/校友会员、积分 | CRM-05（可选） | 不接触 |
| 学费项目与账单 | FIN-V02 | 只传 `planId`、`majorCode`、`depositAmount` 发起出账 |
| 学籍与班级归属 | EDU-V02 | 报到时调用学籍建档，写入 `studentId` 映射 |
| 教职工/院系/专业字典 | HCM P0-2 | 只引用 ID 与名称快照 |

---

## 2. 角色与权限

### 2.1 角色与数据范围

| 角色码 | 来源 | 权限 | 数据范围 |
| --- | --- | --- | --- |
| `EDU_ADMISSION_OFFICER` | 新增，待 IAM 落库 | `edu:admission:read`、`edu:admission:write`、`edu:admission:offer` | 本校区；渠道维度默认本人 |
| `EDU_ADMISSION_MANAGER`（可选扩展） | 新增，待 IAM 落库 | 上述 + `edu:admission:confirm` | 本校区全部渠道 |
| `EDU_REGISTRAR` | 新增，待 IAM 落库 | `edu:admission:read`、`edu:admission:confirm` | 本院系（报到注册权限） |
| `SALES_REP` / `SALES_MANAGER` | 既有 | `crm:lead:*` + `edu:admission:read` | 本人/本团队渠道（只读漏斗） |
| `FINANCE_ACCOUNTANT` | 既有 | `fin:education:read`（查缴费状态） | 本校区 |
| `TENANT_ADMIN` | 既有 | 全部 | 全校区 |
| 考生 / 监护人（C 端） | 新增，待 IAM 落库 | 自助报名、查录取、放弃录取（仅本人） | 本人 |

### 2.2 权限码与操作映射

| 权限码 | 覆盖操作 |
| --- | --- |
| `edu:admission:read` | 计划/报名/成绩/录取/报到查询、漏斗看板、导出（导出另需审批） |
| `edu:admission:write` | 计划新建与编辑、发布/关闭、报名代录、资料审核、考试场次与成绩录入、报名取消 |
| `edu:admission:offer` | 发录取通知、撤回录取、调整确认截止日 |
| `edu:admission:confirm` | 缴费确认（线下缴费人工确认）、报到注册、保留入学资格 |

### 2.3 敏感字段

| 字段 | 处理 | 可见角色 |
| --- | --- | --- |
| `applicant_name` | 明文（展示名） | 招生专员、学籍管理员、班主任 |
| `id_card` | AES-256-GCM 密文 + `id_card_hash` 盲索引，展示掩码 | `EDU_ADMISSION_OFFICER`（本校区）、`EDU_REGISTRAR`；明文查看需 PLT-V03 字段权限 + 审计 |
| `phone` | 密文 + 盲索引，掩码 | 同上 |
| `guardian_name` / `guardian_phone` | 密文 | 同上（未成年人报名必填） |
| `exam_score` / `interview_score` | 明文 | 招生专员（本校区）；考生仅见本人 |
| 材料附件 `attachments` | 对象存储私有桶 + 预签名 URL（5 分钟） | 招生专员、审核人；每次下载记审计 |

红线：报名与录取明细（含证件号、联系方式）**不得**进入 BI 明细层；BI 只接收脱敏聚合（按计划/专业/渠道的计数与转化率）。

---

## 3. 主流程

### 3.1 招生计划发布

1. 【招生专员】`POST /api/edu/admissions/plans` 创建计划：`schoolYear`、`batchCode`、`campusId`、`departmentId`、`majorCode`、`level`、`planCount`、`feeStandardItemId`、报名起止、是否需考试、分数线。
2. 【系统】校验同校区同学年同批次同专业同层次唯一（`UNIQUE`），状态 `DRAFT`；写入 `edu_admission_plan`。
3. 【招生专员】`POST /api/edu/admissions/plans/{planId}/publish` → `PUBLISHED`，开放报名入口（C 端可见），返回计划剩余名额。
4. 【系统】计划发布不单独发事件（属内部配置）；报名开始后由 `fl.edu.admission.applied.v1` 驱动漏斗统计。

### 3.2 报名

1. 【考生/招生专员】选择计划 → 填写考生信息（姓名、证件、手机、监护人）→ 填两个志愿 → 上传材料。
2. 【系统】`POST /api/edu/admissions/applications`（`Idempotency-Key: edu.application:{idCardHash}:{planId}`）。
3. 【系统】事务内：校验证件盲索引唯一（同计划无有效报名）→ 校验计划 `PUBLISHED` 且当前时间在报名窗口内 → 生成报名号 `APL{yyyyMMdd}{6 位}` → 状态 `SUBMITTED` → 写 `edu_application_log` → Outbox。
4. 【系统】发布 `fl.edu.admission.applied.v1`；CRM 侧若来源为线索，回写线索转化（失败不阻断，异步重试）。
5. 渠道为 `CRM_LEAD` 时，`crmLeadId` 必填，且线索归属人自动成为报名跟进人（仅展示，不改变数据范围）。

### 3.3 资料审核

1. 【招生专员】打开审核工作台，逐项核对（证件一致性、学历/年龄、材料齐全），可批量通过。
2. 【系统】`POST /api/edu/admissions/applications/{applicationId}/review`：
   - `result=APPROVED` → `REVIEW_PASSED`；若计划 `examRequired=false`，允许直接进入录取池。
   - `result=RETURNED` → `RETURNED`，`deadline` 必填，考生可修改重提（回到 `SUBMITTED`，`revision+1`）。
   - `result=REJECTED` → `REVIEW_REJECTED`，`reasonCode` 必填。
3. 【系统】每次审核追加 `edu_application_log`（`action`、`fromStatus`、`toStatus`、`operatorId`、`reason`），不可修改。

### 3.4 考试/面试与成绩

1. 【招生专员】`POST /api/edu/admissions/exams` 创建场次：类型（笔试/面试/实操）、日期、起止时间、地点、容量、关联计划。
2. 【系统】校验同计划同日期同时段同地点唯一；状态 `PLANNED`；`POST /api/edu/admissions/exams/{examId}/publish` → `PUBLISHED`，考生端可见准考证信息。
3. 【招生专员】`POST /api/edu/admissions/applications/{applicationId}/exam-result` 录入 `examScore`、`interviewScore`；报名 `EXAM_SCHEDULED → REVIEW_PASSED`（已考未录）→ 由录取步骤推进。
4. 【系统】按 `plan.minScore` 计算 `totalScore` 与是否入围（`qualified`），入围仅作建议，最终以人工发录取为准。

### 3.5 录取

1. 【招生专员】勾选入围考生，批量 `POST /api/edu/admissions/offers`：`applicationIds[]`、`acceptDeadline`、`depositAmount`（默认取计划学费标准首期）。
2. 【系统】事务内逐条：校验计划剩余名额（`planCount - issuedCount - acceptedCount > 0`，行级乐观锁）→ 生成录取号 `OFR{yyyyMMdd}{6 位}` → 状态 `ISSUED` → 计划 `issued_count+1` → Outbox。
3. 【系统】发布 `fl.edu.admission.offered.v1`；通知考生（短信/公众号由 OAC 或平台消息中心发送，失败不阻断）。
4. 【招生专员】可 `POST /api/edu/admissions/offers/{offerId}/revoke` 撤回（名额回退），`reason` 必填，留痕。

### 3.6 缴费确认

1. 【考生】在录取通知页确认并缴费：EDU 调 `POST /api/fin/education/bills`（`sourceType=ADMISSION`，`sourceId=offerId`，`studentId` 为空，先落 `applicantRef`），FIN 返回 `billId` 与支付参数。
2. 【FIN】收款成功发布 `fl.fin.education.payment.received.v1`（含 `billId`、`amount`、`paymentId`）。
3. 【EDU 消费】按 `billId` 反查 `offerId` → 录取 `ISSUED → ACCEPTED`，`acceptedAt`、`paymentId`、`paidAmount` 落库 → 报名 `OFFERED → CONFIRMED` → 计划 `accepted_count+1`。
4. 【系统】发布 `fl.edu.admission.confirmed.v1`（消费方：EDU-V02 预建待报到档案、BI、OAC 家校、FIN 学期账单预生成）。
5. 线下缴费（现金/POS）：收费员在 FIN 登记收款 → 同一事件 → 若事件延迟，持 `edu:admission:confirm` 的人可人工确认（`POST /offers/{offerId}/confirm`，`manualPaymentNo` 必填）。

### 3.7 报到注册

1. 【学籍管理员】报到窗口扫描录取号或证件号 → 核验缴费状态 → `POST /api/edu/admissions/enrollments`。
2. 【系统】事务内：生成报到单 `enr_`（`PENDING` → `CHECKED_IN`）→ 调 `EDU-V02` 建档（`POST /api/edu/students`，携带 `applicationId`、`offerId`、专业、层次、班级）→ 回填 `studentId` → 计划 `enroll_count+1` → Outbox。
3. 【系统】发布 `fl.edu.admission.enrolled.v1`；`EDU-V02` 同时发布 `fl.edu.student.registered.v1`。
4. 因故不能按期入学：`POST /api/edu/admissions/enrollments/{enrollmentId}/defer` → `DEFERRED`（保留入学资格，下一学年重新报到），名额不回退但计入 `deferred_count`。

### 3.8 放弃与失效

- 考生放弃：`POST /api/edu/admissions/offers/{offerId}/decline` → `DECLINED`，名额回退，报名 `CANCELLED`。
- 逾期未缴费：定时任务（15 分钟粒度）扫描 `accept_deadline < now` 且 `ISSUED` 的录取 → `EXPIRED`，名额回退，报名 `CANCELLED`，发布 `fl.edu.admission.offered.v1`（`changeType=EXPIRED`）。
- 已缴费后放弃：走 `FIN-V02` 退费，退费成功后录取 `REVOKED`、报名 `CANCELLED`。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 计划参数非法 | 学年格式错、计划数 ≤ 0、费率缺失、报名截止早于开始 | 拒绝创建/发布，字段级提示 | 是 | `FL220101` |
| E2 | 报名材料/志愿非法 | 附件超 20MB 或类型不在白名单、志愿专业不存在、监护人缺失（未成年） | 拒绝提交，返回字段错误 | 是 | `FL220102` |
| E3 | 计划未发布/已关闭 | `status != PUBLISHED` 或超出报名窗口 | 拒绝报名，提示可报名批次 | 是 | `FL220201` |
| E4 | 重复报名 | 同计划同 `id_card_hash` 已有非取消报名 | 返回已有报名单（不覆盖、不合并） | 是 | `FL220202` |
| E5 | 名额已满 | `planCount - issuedCount - acceptedCount <= 0` | 拒绝发录取，提示转候补（`WAITLISTED`） | 是 | `FL220204` |
| E6 | 并发占位 | 名额行乐观锁失败 | 重试 2 次后返回冲突，名额不为负 | 是 | `FL220301` |
| E7 | 状态迁移非法 | 如 `REVIEW_REJECTED → OFFERED`、`CHECKED_IN → CANCELLED` | 拒绝并提示当前状态与允许动作 | 是 | `FL220203` |
| E8 | 录取通知过期/已撤回 | `acceptDeadline` 已过或 `status in (EXPIRED, REVOKED, DECLINED)` | 拒绝缴费确认，提示重新申请 | 是 | `FL220205` |
| E9 | 资料未通过即录取 | 报名 `status != REVIEW_PASSED` 且非免试通道 | 拒绝，提示先审核 | 是 | `FL220601` |
| E10 | 未缴费即报到 | 录取 `status != ACCEPTED` 且无线下缴费凭证 | 拒绝报到；可先记 `PENDING` 待补 | 是 | `FL220601` |
| E11 | 收费服务不可用 | FIN-V02 超时/5xx | 录取保持 `ISSUED`，生成「待缴费」待办，可重试 | 否 | `FL220701` |
| E12 | 学籍服务不可用 | EDU-V02 建档案失败 | 报到单回滚至 `PENDING`，学生不来第二条档案；10 分钟后重试 | 是 | `FL220701` |
| E13 | CRM 线索回写失败 | 线索服务不可用 | 异步重试 5 次后进死信，页面标「未回写 CRM」 | 否 | `FL220701` |
| E14 | 批量导入超限 | 单次 > 5000 行或文件 > 50MB | 拒绝，提示拆分 | 是 | `FL220801` |
| E15 | 跨校区越权 | 非授权校区查询/操作 | 拒绝，返回数据范围提示 | 是 | `FL220401` |
| E16 | 报名高峰限流 | 单校区 QPS 超阈值 | 返回 429 + 重试建议（指数退避） | 是 | `FL220801` |

---

## 5. 状态机

### 5.1 招生计划 `edu_admission_plan`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 草稿 | 编辑、删除、发布 | `PUBLISHED` |
| `PUBLISHED` | 已发布招生中 | 报名、发录取、关闭 | `CLOSED` |
| `CLOSED` | 停止招生 | 只读（已发录取仍可确认/报到） | `ARCHIVED` |
| `ARCHIVED` | 归档 | 只读（仅统计） | — |

名额口径：`remaining = planCount - acceptedCount - issuedCount`；`issuedCount` 为 `ISSUED` 状态录取数，`acceptedCount` 为 `ACCEPTED`/`CHECKED_IN` 数（回退时扣回）。非法迁移（如 `ARCHIVED → PUBLISHED`）返回 `FL220203`。

### 5.2 报名 `edu_application`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `SUBMITTED` | 已提交待受理 | 受理、取消 | `UNDER_REVIEW`、`CANCELLED` |
| `UNDER_REVIEW` | 审核中 | 通过、退回、拒绝 | `REVIEW_PASSED`、`RETURNED`、`REVIEW_REJECTED` |
| `RETURNED` | 退回补正 | 考生重提、取消 | `SUBMITTED`、`CANCELLED` |
| `REVIEW_PASSED` | 审核通过（可免试或待考） | 安排考试、发录取、取消 | `EXAM_SCHEDULED`、`OFFERED`、`CANCELLED` |
| `EXAM_SCHEDULED` | 已安排考试/面试 | 录成绩、发录取、取消 | `OFFERED`、`CANCELLED` |
| `REVIEW_REJECTED` | 审核不通过 | 只读（可重新报名新建单） | — |
| `OFFERED` | 已发录取待缴费确认 | 缴费确认、放弃、过期 | `CONFIRMED`、`CANCELLED` |
| `CONFIRMED` | 缴费确认 | 报到、放弃 | `CHECKED_IN`、`CANCELLED` |
| `CHECKED_IN` | 已报到注册 | 只读（后续走学籍异动） | — |
| `WAITLISTED` | 候补 | 转正录取、取消 | `OFFERED`、`CANCELLED` |
| `CANCELLED` | 已取消/放弃/失效 | 只读 | — |

非法迁移（`REVIEW_REJECTED → OFFERED`、`CHECKED_IN → CANCELLED`、`SUBMITTED → OFFERED`）返回 `FL220203`。`WAITLISTED → OFFERED` 需重新校验名额，冲突返回 `FL220204`。

`paymentStatus` 独立于 `status`：`UNPAID`（未收定金/首期）、`PAID`（已收）、`REFUND_PENDING`（放弃后待退）、`REFUNDED`（已退）。`status` 只表达招生流程位置，任一状态下都可能出现 `REFUND_PENDING`（如 `CANCELLED` + `REFUND_PENDING`），不得用 `status` 表达缴费。

### 5.3 录取通知 `edu_offer`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `ISSUED` | 已发放待确认 | 缴费确认、放弃、撤回、逾期失效 | `ACCEPTED`、`DECLINED`、`REVOKED`、`EXPIRED` |
| `ACCEPTED` | 已确认（已缴费） | 报到、退费撤回 | `REVOKED`（退费后） |
| `DECLINED` | 考生放弃 | 只读 | — |
| `EXPIRED` | 逾期未缴费失效 | 只读（可人工重发新录取） | — |
| `REVOKED` | 已撤回/退费撤销 | 只读 | — |

### 5.4 报到单 `edu_enrollment`

`PENDING`（待报到）→ `CHECKED_IN`（已报到，生成学籍）；`PENDING → DEFERRED`（保留入学资格）；`PENDING → CANCELLED`（放弃入学）。`CHECKED_IN` 后不可回退（需走学籍退学），非法迁移返回 `FL220203`。

---

## 6. 核心实体与字段

> SoR：报名与录取仅在 EDU 域；`studentId` 由 `EDU-V02` 生成，`billId` 由 `FIN-V02` 生成。全部表含 `00-common-contract.md` §3 必备字段（`tenant_id`/`id`/`created_at`/`created_by`/`updated_at`/`updated_by`/`version`/`deleted_at`/`deleted_by`/`src_system`/`synced_at`），下表不再重复。

### 6.1 `edu_admission_plan`（招生计划）

| 字段 | 类型 | 必填 | 说明/约束 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `plan_` 前缀（新增前缀，待 `fl-mid-id` 注册） |
| `plan_no` | varchar(32) | 是 | `PLN{schoolYear}{batchCode}{4 位序列}`，租户内唯一 |
| `school_year` | varchar(9) | 是 | `2026-2027` |
| `batch_code` | varchar(16) | 是 | `SPRING`/`FALL`/`EARLY`（提前批）/`TRANSFER` |
| `campus_id` | char(26) | 是 | 校区，数据范围维度 |
| `department_id` | char(26) | 是 | 院系（HCM P0-2 副本） |
| `major_code` / `major_name` | varchar(32) / varchar(128) | 是 | 专业代码与名称快照 |
| `level` | varchar(24) | 是 | `SECONDARY_VOCATIONAL`/`HIGHER_VOCATIONAL`/`UNDERGRADUATE`/`TRAINING` |
| `plan_count` | integer | 是 | 计划数 > 0 |
| `issued_count` / `accepted_count` / `enroll_count` / `deferred_count` | integer | 是 | 默认 0，`>=0` |
| `fee_standard_item_id` | char(26) | 是 | FIN-V02 收费项目 ID（学费标准） |
| `deposit_amount` | numeric(20,4) | 是 | 定金/首期默认值，≥ 0 |
| `application_start_at` / `application_end_at` | timestamptz | 是 | 报名窗口 |
| `exam_required` | boolean | 是 | 是否需考试/面试 |
| `min_score` | numeric(6,2) | 否 | 入围分数线 |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `version` | integer | 是 | 名额分配乐观锁 |

索引/唯一：`UNIQUE(tenant_id, plan_no)`；`UNIQUE(tenant_id, campus_id, school_year, batch_code, major_code, level)`；`INDEX(tenant_id, campus_id, status, application_end_at)`。

### 6.2 `edu_application`（报名）

| 字段 | 类型 | 必填 | 说明/约束 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `apl_` 前缀 |
| `application_no` | varchar(40) | 是 | `APL{yyyyMMdd}{6 位}` |
| `plan_id` | char(26) | 是 | 引用 `edu_admission_plan` |
| `campus_id` / `department_id` | char(26) | 是 | 计划快照 |
| `applicant_name` | varchar(64) | 是 | 考生姓名 |
| `id_card_enc` / `id_card_hash` | bytea / char(64) | 是 | 密文 + 盲索引（SHA-256 + 租户盐） |
| `gender` | varchar(8) | 是 | `MALE`/`FEMALE`/`UNKNOWN` |
| `birth_date` | date | 是 | 用于年龄与未成年人判定 |
| `phone_enc` / `phone_hash` | bytea / char(64) | 是 | |
| `guardian_name_enc` / `guardian_phone_enc` | bytea | 否 | 未成年必填（`FL220102`） |
| `channel` | varchar(16) | 是 | `ONLINE`/`ONSITE`/`PARTNER`/`CRM_LEAD` |
| `crm_lead_id` | char(26) | 否 | `CRM_LEAD` 必填 |
| `first_choice_major` / `second_choice_major` | varchar(32) | 是 / 否 | 志愿专业代码 |
| `exam_id` | char(26) | 否 | 关联考试场次 |
| `exam_score` / `interview_score` / `total_score` | numeric(6,2) | 否 | |
| `qualified` | boolean | 否 | 入围建议 |
| `attachments` | jsonb | 否 | `[{fileId,fileName,fileType,size}]`，单条 ≤ 20MB，≤ 10 个 |
| `status` | varchar(24) | 是 | 见 §5.2 |
| `payment_status` | varchar(24) | 是 | `UNPAID/PAID/REFUND_PENDING/REFUNDED` |
| `offer_id` / `student_id` / `bill_id` | char(26) | 否 | 录取、学籍、账单引用（跨域只存 ID） |
| `submitted_at` / `confirmed_at` / `checked_in_at` | timestamptz | 否 | |
| `external_ref` | jsonb | 否 | 外部系统报名号等 |

索引/唯一：`UNIQUE(tenant_id, application_no)`；`UNIQUE(tenant_id, plan_id, id_card_hash) WHERE status NOT IN ('CANCELLED','REVIEW_REJECTED')`；`INDEX(tenant_id, campus_id, status, submitted_at)`；`INDEX(tenant_id, plan_id, status)`。

### 6.3 `edu_application_log`（报名与审核留痕）

`id`、`application_id`、`action`（`CREATE/SUBMIT/REVIEW/REVIEW_RETURN/OFFER/REVOKE/CONFIRM/CANCEL/CHECK_IN/IMPORT`）、`from_status`、`to_status`、`operator_id`、`operator_name`、`reason`、`diff`（jsonb，字段级变更）、`created_at`。仅追加，禁止 UPDATE/DELETE（数据库权限收紧）。

### 6.4 `edu_admission_exam`（入学考试/面试场次）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `aex_` 前缀（新增，待注册） |
| `exam_no` | varchar(40) | 是 | `AEX{yyyyMMdd}{4 位}` |
| `plan_id` | char(26) | 是 | |
| `campus_id` | char(26) | 是 | |
| `exam_type` | varchar(16) | 是 | `WRITTEN`/`INTERVIEW`/`PRACTICAL` |
| `exam_date` | date | 是 | 业务日期 |
| `start_time` / `end_time` | varchar(8) | 是 | `09:00`/`11:30` |
| `venue_room_id` | char(26) | 否 | EAM P2-16 教室只读引用 |
| `venue_text` | varchar(128) | 是 | 展示地址（EAM 不可用时手填） |
| `capacity` | integer | 是 | 场次容量 |
| `invigilator_ids` | jsonb | 否 | 监考教职工 ID 数组（HCM） |
| `status` | varchar(16) | 是 | `PLANNED/PUBLISHED/FINISHED/CANCELLED` |

索引/唯一：`UNIQUE(tenant_id, plan_id, exam_date, start_time, venue_text)`；`INDEX(tenant_id, exam_date, status)`。

### 6.5 `edu_offer`（录取通知）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `ofr_` 前缀 |
| `offer_no` | varchar(40) | 是 | `OFR{yyyyMMdd}{6 位}` |
| `application_id` / `plan_id` | char(26) | 是 | |
| `campus_id` / `department_id` / `major_code` / `level` | — | 是 | 快照 |
| `accept_deadline` | timestamptz | 是 | 缴费确认截止 |
| `deposit_amount` | numeric(20,4) | 是 | 应收金额快照 |
| `bill_id` / `payment_id` | char(26) | 否 | FIN 引用 |
| `paid_amount` | numeric(20,4) | 否 | 累计已缴 |
| `status` | varchar(16) | 是 | 见 §5.3 |
| `issued_at` / `accepted_at` / `revoked_at` | timestamptz | 否 | |
| `remark` | varchar(500) | 否 | |

索引/唯一：`UNIQUE(tenant_id, offer_no)`；`UNIQUE(tenant_id, application_id) WHERE status <> 'REVOKED'`；`INDEX(tenant_id, plan_id, status, accept_deadline)`。

### 6.6 `edu_enrollment`（报到单）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `enr_` 前缀（新增，待注册） |
| `enrollment_no` | varchar(40) | 是 | `ENR{yyyyMMdd}{6 位}` |
| `offer_id` / `application_id` | char(26) | 是 | |
| `student_id` | char(26) | 否 | 报到成功后回填（EDU-V02 生成） |
| `campus_id` / `department_id` / `major_code` / `class_id` | — | 是/否 | 行政班可空，报到时分配 |
| `checkin_at` | timestamptz | 否 | 报到时间 |
| `status` | varchar(16) | 是 | `PENDING/CHECKED_IN/DEFERRED/CANCELLED` |
| `defer_to_year` | varchar(9) | 否 | 保留入学资格的目标学年 |
| `operator_id` / `operator_name` | char(26) / varchar(64) | 是 | 报到经办人 |

索引/唯一：`UNIQUE(tenant_id, enrollment_no)`；`UNIQUE(tenant_id, offer_id)`；`INDEX(tenant_id, campus_id, status, checkin_at)`。

---

## 7. REST API

路径均为 `/api/edu/admissions/...`（EDU 独立域无 vertical 段）；开放端点 `/open/v1/edu/admissions/applications`。

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/edu/admissions/plans` | `edu:admission:read` | — | 分页查询（`schoolYear`/`campusId`/`status`/`majorCode`） |
| POST | `/api/edu/admissions/plans` | `edu:admission:write` | `Idempotency-Key` | 创建计划 |
| GET | `/api/edu/admissions/plans/{planId}` | `edu:admission:read` | — | 详情含名额与漏斗计数 |
| PATCH | `/api/edu/admissions/plans/{planId}` | `edu:admission:write` | `If-Match`/`version` | 编辑（`PUBLISHED` 仅允许改报名截止与名额上限） |
| POST | `/api/edu/admissions/plans/{planId}/publish` | `edu:admission:write` | `Idempotency-Key` | 发布 |
| POST | `/api/edu/admissions/plans/{planId}/close` | `edu:admission:write` | — | 关闭招生 |
| POST | `/api/edu/admissions/applications` | `edu:admission:write` | `Idempotency-Key` | 报名（含代录） |
| GET | `/api/edu/admissions/applications` | `edu:admission:read` | — | 分页（计划/状态/渠道/日期/关键字） |
| GET | `/api/edu/admissions/applications/{applicationId}` | `edu:admission:read` | — | 详情（含审核留痕摘要、录取、缴费） |
| POST | `/api/edu/admissions/applications/{applicationId}/review` | `edu:admission:write` | `Idempotency-Key` | 资料审核 |
| POST | `/api/edu/admissions/applications/{applicationId}/cancel` | `edu:admission:write` | — | 取消报名 |
| POST | `/api/edu/admissions/applications/{applicationId}/exam-result` | `edu:admission:write` | — | 录入考试/面试成绩 |
| POST | `/api/edu/admissions/exams` | `edu:admission:write` | `Idempotency-Key` | 创建考试场次（可批量） |
| POST | `/api/edu/admissions/exams/{examId}/publish` | `edu:admission:write` | — | 发布场次与准考证 |
| POST | `/api/edu/admissions/offers` | `edu:admission:offer` | `Idempotency-Key` | 批量发录取 |
| GET | `/api/edu/admissions/offers` | `edu:admission:read` | — | 分页查询 |
| POST | `/api/edu/admissions/offers/{offerId}/confirm` | `edu:admission:confirm` | `Idempotency-Key` | 缴费确认（线下缴费人工确认） |
| POST | `/api/edu/admissions/offers/{offerId}/decline` | `edu:admission:confirm` | — | 考生放弃 |
| POST | `/api/edu/admissions/offers/{offerId}/revoke` | `edu:admission:offer` | — | 撤回录取（名额回退） |
| POST | `/api/edu/admissions/enrollments` | `edu:admission:confirm` | `Idempotency-Key` | 报到注册（触发学籍建档） |
| GET | `/api/edu/admissions/enrollments` | `edu:admission:read` | — | 报到进度 |
| GET | `/api/edu/admissions/funnel` | `edu:admission:read` | — | 招生漏斗（按计划/渠道/日期） |
| POST | `/open/v1/edu/admissions/applications` | 开放 API scope `edu.admission.write` | `Idempotency-Key` | 合作渠道报名（协议适配，不外露内部 ID 规则） |

通用要求：写接口必须带 `Idempotency-Key`；更新必须带 `If-Match` 或 body `version`，冲突返回 `FL220301`；分页 `page` 缺省 1、`size` 缺省 20 上限 100，越界返回平台参数错误 400；所有响应 `{code,message,requestId,data}`。

### 7.1 报名请求/响应

```json
{
  "planId": "plan_01J9K3...",
  "applicantName": "李明",
  "idCard": "310101200801011234",
  "gender": "MALE",
  "birthDate": "2008-01-01",
  "phone": "13800005678",
  "guardianName": "李强",
  "guardianPhone": "13900001234",
  "channel": "ONLINE",
  "firstChoiceMajor": "510201",
  "secondChoiceMajor": "510202",
  "attachments": [{ "fileId": "f_01J9...", "fileName": "毕业证.jpg", "fileType": "ID_PHOTO", "size": 823311 }],
  "remark": "往届生"
}
```

```json
{
  "code": "OK",
  "message": "success",
  "requestId": "b4f17812-fc2a-4a50-a2ba-890080b1ad51",
  "data": {
    "applicationId": "apl_01J9K4A7...",
    "applicationNo": "APL20261220000123",
    "planId": "plan_01J9K3...",
    "status": "SUBMITTED",
    "paymentStatus": "UNPAID",
    "submittedAt": "2026-12-20T02:11:09Z",
    "reviewDeadline": "2026-12-27T16:00:00Z"
  }
}
```

### 7.2 资料审核请求

```json
{ "result": "RETURNED", "reasonCode": "MATERIAL_INCOMPLETE", "reason": "缺少学历证明", "resubmitDeadline": "2026-12-25T16:00:00Z", "version": 3 }
```

响应 `data`：`{ "applicationId", "status": "RETURNED", "logId", "operatorName", "reviewedAt" }`。

### 7.3 发录取请求/响应

```json
{ "applicationIds": ["apl_01J9K4A7...", "apl_01J9K4B1..."], "acceptDeadline": "2027-01-10T16:00:00Z", "depositAmount": 5000.0000, "notifyChannel": ["SMS", "WECHAT"] }
```

```json
{
  "code": "OK", "message": "success", "requestId": "9c2f...",
  "data": {
    "succeeded": [{ "applicationId": "apl_01J9K4A7...", "offerId": "ofr_01J9K5...", "offerNo": "OFR20261220000045", "status": "ISSUED" }],
    "failed": [{ "applicationId": "apl_01J9K4B1...", "code": "FL220204", "message": "计划名额已满" }],
    "planRemaining": 0
  }
}
```

### 7.4 报到注册响应

```json
{ "enrollmentId": "enr_01J9K6...", "enrollmentNo": "ENR20260901000012", "status": "CHECKED_IN", "studentId": "stu_01J9K7...", "studentNo": "2026510201000001", "classId": "cls_01J9K8...", "term": "2026-2027-1", "billId": "tbl_01J9K9..." }
```

### 7.5 错误码

| 码 | HTTP | 含义 | 典型场景 |
| --- | --- | --- | --- |
| `FL220101` | 400 | 招生计划参数非法 | 学年格式、计划数 ≤ 0、报名窗口倒置 |
| `FL220102` | 400 | 报名信息或材料非法 | 附件超限、志愿专业不存在、未成年缺监护人 |
| `FL220201` | 409 | 招生计划未发布/已关闭/已归档 | 向 `DRAFT` 计划报名 |
| `FL220202` | 409 | 重复报名 | 同计划同证件已有有效报名 |
| `FL220203` | 409 | 状态迁移不允许 | `REVIEW_REJECTED → OFFERED` |
| `FL220204` | 409 | 计划名额已满 | 并发发录取 |
| `FL220205` | 409 | 录取通知已过期/已撤回/已放弃 | 逾期缴费 |
| `FL220301` | 409 | 并发冲突（版本或名额占位） | 乐观锁失败 |
| `FL220401` | 403 | 数据范围外（跨校区/跨院系） | 非授权校区操作 |
| `FL220501` | 404 | 计划/报名/录取/报到单不存在 | 跨租户不可见 |
| `FL220601` | 422 | 前置条件不满足 | 未审核通过即录取、未缴费即报到 |
| `FL220701` | 503 | 依赖不可用（FIN/EDU-V02/CRM/连接器） | 收费或学籍服务超时 |
| `FL220801` | 429/503 | 容量或限流 | 批量导入超 5000 行、报名高峰限流 |

通用错误（参数格式、未认证、无权限、资源不存在、唯一键冲突、限流、内部错误、下游不可用）由平台统一返回，本模块不重复定义。

---

## 8. 领域事件

信封见 `ecosystem/contracts/events/event-envelope.schema.json`；`payload` 必含 `revision`（与表 `version` 对齐）与 `effectiveAt`（业务生效时间），与 `occurredAt` 分离。

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.edu.admission.applied.v1` | 报名提交成功 | `applicationId`、`applicationNo`、`planId`、`campusId`、`majorCode`、`channel`、`crmLeadId`、`submittedAt`、`revision`、`effectiveAt` | CRM（线索转化回写）、BI-V01（漏斗）、OAC-V01（确认通知） | 蓝图已列 |
| `fl.edu.admission.offered.v1` | 发录取/撤回/过期 | `offerId`、`offerNo`、`applicationId`、`planId`、`acceptDeadline`、`depositAmount`、`changeType`（`ISSUED/REVOKED/EXPIRED`）、`revision`、`effectiveAt` | FIN-V02（预生成待缴账单）、OAC-V01、BI | 蓝图已列 |
| `fl.edu.admission.confirmed.v1` | 缴费确认 | `offerId`、`applicationId`、`planId`、`billId`、`paymentId`、`paidAmount`、`confirmedAt`、`revision`、`effectiveAt`（到账时间） | EDU-V02（预建待报到档案）、FIN-V02（对账）、BI、OAC-V01 | 蓝图已列 |
| `fl.edu.admission.reviewed.v1` | 资料审核结论 | `applicationId`、`result`、`reasonCode`、`operatorId`、`revision`、`effectiveAt` | BI、OAC-V01（补正通知） | 新增待登记 |
| `fl.edu.admission.enrolled.v1` | 报到完成 | `enrollmentId`、`enrollmentNo`、`applicationId`、`offerId`、`studentId`、`campusId`、`majorCode`、`classId`、`term`、`revision`、`effectiveAt`（报到日） | EDU-V02、FIN-V02（首期账单）、BI、OAC-V01 | 新增待登记 |

规则：

1. 生产与业务写入同事务（Outbox），`topic = eventType`，分区键 `tenant_id + applicationId`。
2. 消费方按 `eventId` 幂等表 + `revision` 丢弃乱序；`fl.fin.education.payment.received.v1` 消费方以 `offerId` 为业务幂等键，重复投递不得重复确认。
3. 事件不含证件号明文、不含附件内容；姓名与手机号最多提供掩码字段。
4. 新增事件须先在 `ecosystem/contracts/events/` 登记并通过兼容性检查，未登记不得上线；`.v1` 内新增可选字段升次版本，删字段或改语义升 `v2` 并双写 ≥ 6 个月。

---

## 9. 页面清单

应用：`fl-edu-admission`，入口 `/apps/edu?tab=admission`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `admission_plan_list` | 招生计划 | `?tab=admission&rv=plans` | `edu:admission:read` | 按学年/校区筛选、查看名额进度、发布/关闭 | 空态、已关闭提示、无权限态 |
| `admission_plan_edit` | 计划编制 | `?tab=admission&rv=plan-edit` | `edu:admission:write` | 新建、编辑、复制上年计划、批量设置专业 | 字段校验错、唯一冲突提示（同学年同专业） |
| `application_desk` | 报名受理 | `?tab=admission&rv=applications` | `edu:admission:read/write` | 代录报名、查重、打印报名表、取消 | 空态、重复报名提示、附件上传失败 |
| `application_review` | 资料审核 | `?tab=admission&rv=review` | `edu:admission:write` | 逐条/批量通过、退回补正、拒绝、查看留痕 | 空态、已审阅置灰、留痕时间线 |
| `exam_board` | 考试与面试 | `?tab=admission&rv=exams` | `edu:admission:write` | 建场次、排监考、录成绩、发布准考证 | 场次冲突提示、容量满提示 |
| `offer_board` | 录取与缴费确认 | `?tab=admission&rv=offers` | `edu:admission:offer/confirm` | 批量录取、撤回、线下缴费确认、导出录取名册 | 名额不足提示、待缴费倒计时、支付中态 |
| `enrollment_desk` | 报到注册 | `?tab=admission&rv=enrollment` | `edu:admission:confirm` | 扫码报到、分配班级、保留入学资格、打印报到单 | 未缴费拦截、学籍服务不可用降级态 |
| `admission_funnel` | 招生漏斗 | `?tab=admission&rv=funnel` | `edu:admission:read` | 按计划/渠道看转化、导出（需审批） | 空态、数据延迟标注（T+1） |

页面通用要求：错误态必须展示 `requestId`；连接器/依赖不可用时显示降级提示条（如「收费服务不可用，可先登记线下缴费」）；批量操作需二次确认并展示影响条数；C 端报名页在移动端首屏可完成「证件 → 志愿 → 材料 → 提交」。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 计划 `PUBLISHED`、`planCount=50` | 50 并发提交同一计划最后 1 个名额的录取 | 仅 1 单 `ISSUED`，其余 `FL220204`，`plan_count - issued - accepted` 不为负 |
| A2 | 同一考生同一计划已报名 | 重复提交报名 | 返回原报名单（同 `applicationNo`），不产生第二条记录，`FL220202` 语义可解释 |
| A3 | 报名 `SUBMITTED` | 审核 `RETURNED` 后考生重提 | 状态回 `SUBMITTED`，`revision+1`，`edu_application_log` 有 2 条记录 |
| A4 | 报名 `REVIEW_PASSED` 且计划需考试 | 未录成绩直接发录取 | 允许（成绩非强制），但看板标注「未录成绩」；若计划配置强制成绩则返回 `FL220601` |
| A5 | 录取 `ISSUED`，`acceptDeadline` 已过 | 考生缴费确认 | 返回 `FL220205`，录取置 `EXPIRED` 由定时任务完成，名额回退 |
| A6 | 录取 `ISSUED`，考生缴纳定金 5000 | FIN 发布 `payment.received.v1` | 60s 内录取 `ACCEPTED`、报名 `CONFIRMED`、`fl.edu.admission.confirmed.v1` 已发 |
| A7 | 重复投递同一 `payment.received` 事件 | 消费两次 | 只确认一次，不重复 `accepted_count+1` |
| A8 | 报到时学籍服务不可用 | 提交报到 | 报到单保持 `PENDING`，无第二条学生档案，返回 `FL220701`；恢复后重试成功 |
| A9 | 报到成功 | 查看学籍 | `studentId`/`studentNo` 已生成，`edu_student.status=ENROLLED`，首学期学籍快照存在 |
| A10 | 非本校区招生专员 | 查询他校区报名列表 | `403 / FL220401`，审计日志记录 |
| A11 | 单次导入 6000 行报名 | 提交导入 | 拒绝并提示拆分，`FL220801` |
| A12 | 收费服务不可用 | 考生发起缴费确认 | 录取保持 `ISSUED`，页面显示降级提示，可线下缴费后人工确认 |
| A13 | 计划 `CLOSED` 且有 10 条 `ISSUED` 录取 | 考生缴费确认 | 允许确认与报到（关闭只影响新报名），无 `FL220201` |
| A14 | 考生放弃录取 | 调用 decline | 录取 `DECLINED`，名额回退 1，报名 `CANCELLED`，漏斗计数同步 |

---

## 11. 依赖关系

### 11.1 依赖单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| `P1-11` CRM 线索与商机 | 线索转化报名、渠道归因 | 可手工填写 `channel`，阻断「渠道转化率」报表，不阻断主链 |
| `FIN-V02` 教育收费 | 定金/首期账单与收款 | 阻断「缴费确认」；降级为线下缴费人工确认（`edu:admission:confirm` + 凭证号） |
| `EDU-V02` 学籍与异动 | 报到建档 | 阻断报到注册；可先落报到单 `PENDING`，恢复后补建 |
| `P0-2` 组织人事 | 校区/院系/专业/教职工 | 阻断（`VALIDATE` 失败，无院系无法建计划） |
| `PLT-V02` 数据范围 | 校区/院系行级隔离 | 降级为单校区部署，套件标 `BOUNDARY_ONLY` |
| `PLT-V01` 套件安装 | 应用 `fl-edu-admission` 与菜单物化、扩展 schema 初始化 | 阻断安装 |
| `PLT-V03` 敏感字段 | 证件号/手机号加密与字段权限 | 阻断生产部署（合规红线） |
| `OAC-V01` 家校沟通（P1） | 报名受理/录取/报到通知与回执 | 不影响主链，通知改由平台消息中心发送 |

### 11.2 模块依赖

| 方向 | 模块 | 交互 |
| --- | --- | --- |
| 上游 | `FIN-V02` | `POST /api/fin/education/bills` 出账；消费 `fl.fin.education.payment.received.v1` |
| 下游 | `EDU-V02` | `POST /api/edu/students` 建档；消费 `fl.edu.admission.confirmed.v1` 预建待报到档案 |
| 下游 | `EDU-V01` | 报到后按专业/班级生成教学班与课表（读 `majorCode`、`classId`） |
| 旁路 | `BI-V01` | 招生漏斗数据集（脱敏聚合） |

### 11.3 `extension.yaml` 片段

```yaml
code: EDU-V03
name: 招生与录取
version: 1.0.0
host_domain: EDU
host_version: ">=1.0.0 <2.0.0"
delivery_form: DOM
requires_units: [P0-2, P1-11]
requires_extensions: [FIN-V02, EDU-V02]
optional_connectors: [e-invoice, aggregate-payment, bank-enterprise]
entities: [edu_admission_plan, edu_application, edu_application_log, edu_admission_exam, edu_offer, edu_enrollment]
apis:
  - POST /api/edu/admissions/applications
  - POST /api/edu/admissions/applications/{id}/review
  - POST /api/edu/admissions/offers
  - POST /api/edu/admissions/offers/{id}/confirm
  - POST /api/edu/admissions/enrollments
events:
  - fl.edu.admission.applied.v1
  - fl.edu.admission.offered.v1
  - fl.edu.admission.confirmed.v1
  - fl.edu.admission.reviewed.v1
  - fl.edu.admission.enrolled.v1
permissions:
  - edu:admission:read
  - edu:admission:write
  - edu:admission:offer
  - edu:admission:confirm
feature_flags:
  - { key: edu.admission.exam_required_default, default: "true" }
  - { key: edu.admission.offer_expire_minutes, default: "1440" }
  - { key: edu.admission.import_max_rows, default: "5000" }
  - { key: edu.admission.applicant_rate_limit_qps, default: "50" }
data_scope_dimensions: [legal_entity, campus, department]
```

### 11.4 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | 4 个权限码、5 个事件、依赖单元是否登记 | 终止 |
| `RESOLVE_EXTENSIONS` | `FIN-V02`、`EDU-V02` 闭包与宿主版本 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | `fl-biz-edu` 独立库建 6 张表 + 索引 | 回滚 |
| `BIND_CONNECTORS` | `e-invoice`（定金票据）、`aggregate-payment`/`bank-enterprise`（在线支付） | 可跳过，降级手工票号/线下登记 |
| `BOOTSTRAP_MASTER_DATA` | 学年学期、批次、层次、专业、渠道字典；计划模板 3 套（中职/高职/培训） | 回滚 |
| `APPLY_DATA_SCOPE` | 校区/院系默认规则（招生专员仅本校区） | 回滚 |
| `SAMPLE_DOCS` | 1 个计划 + 10 条报名 + 2 条录取样例（脱敏） | 可跳过 |
| `VERIFY_CAPABILITIES`（升级） | `admission.enroll` 仍可用 | 阻断激活 |

### 11.5 连接器与降级

| 连接器 | 能力 | 认证级别 | 不可用时降级 |
| --- | --- | --- | --- |
| `e-invoice` | 定金/首期票据开具与红冲 | C2 | 手工登记票号（`receiptNo` + `MANUAL` 标记），退费红冲以附件留痕 |
| `aggregate-payment` | 在线支付（微信/支付宝/银联） | C2 | 关闭在线支付入口，仅保留窗口/线下缴费登记 |
| `bank-enterprise` | 批量代扣（学期批量收费） | C3 | 导出扣款文件线下发起，回单批量导入 |
| `education-platform` | 在线教学 | — | **MVP 不做**，仅登记不绑定 |

连接器只持有映射与同步状态（`plt_connector*`），不写 `edu_*` 业务表；报名/录取写入一律走域 API。

### 11.6 数据范围与合规

- 数据范围：`legal_entity` → `campus`（强制）→ `department`；招生专员默认仅本校区、本渠道；跨校区需显式授权，越权 `FL220401`。
- 学生与监护人信息按未成年人信息保护处理：字段加密 + 盲索引 + 动态脱敏 + 访问审计；导出（报名名册、录取名册）需审批并记录导出人、条数、字段范围。
- 明细数据不出域：BI 只接收按计划/渠道/专业聚合的计数与转化率；禁止把证件号、手机号带入任何数据集。
- 保留期：报名与录取数据保留 5 年（学籍档案口径），到期归档至 OAC 档案（P1-21），不物理删除。
