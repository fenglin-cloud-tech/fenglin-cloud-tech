# EDU-V01 · 教务排课与考务

> 模块：`EDU-V01`｜交付形态：`DOM`（`fl-biz-edu`，独立库）｜优先级：P0｜core 能力：`academic.scheduling`
> 上游：`industry-matrix/02-gap-module-catalog.md` §12｜契约：[contracts/education.openapi.yaml](../contracts/education.openapi.yaml)
> 应用：`fl-edu-academic`（`/apps/edu?tab=academic`）｜错误码段：`FL22` 序号块 `21-29`
> 边界：只做课程库、教学计划、班级（行政班/教学班）、排课与课表、调课/代课、考试安排与监考；成绩、绩点、补考重修见 `EDU-V04`，学籍归属见 `EDU-V02`。

---

## 1. 范围与边界

### 1.1 目标

1. 课程库统一（编码、学分、学时、考核方式），教学计划按「学年学期 × 专业 × 年级」编制并审核。
2. 班级双模型：**行政班**（学籍归属、班主任）与**教学班**（一门课在某学期的授课单元，含教师与学生名单）。
3. 排课以「教师、班级、教室、时段」四要素为核心，**教师/班级/教室三唯一 + 周次区间重叠**判定，冲突 0 容忍。
4. 支持手工排课与批量生成（按教学计划一键生成候选课表），冲突检测可预览、可解释（谁和谁冲突）。
5. 课表按班级、教师、学生三视图发布；调课与代课全程留痕、通知到人、可追溯。
6. 考试安排与排课共用教室与时段占位模型，避免「课表与考场打架」。

### 1.2 不做

- 不做选课（学分制选课、退课、选课抽签）——MVP 以行政班/教学班直接编入为主。
- 不做成绩录入、绩点、补考重修、教学评价（`EDU-V04`，P1）。
- 不做教师人力排班与工作量核算（HCM P0-3 考勤排班、P1-2 绩效）。
- 不做教室主数据与门禁（EAM P2-16），本模块只**只读引用** `roomId` 与容量。
- 不做在线教学、直播、作业与题库。

### 1.3 与既有单元的边界

| 能力 | 归属 | 本模块行为 |
| --- | --- | --- |
| 教室、楼宇、容量、可用时段 | EAM P2-16 | 只读拉取（缓存 5 分钟）+ 快照 `room_name`/`room_capacity`；EAM 不可用时手填 `room_text` |
| 教职工与院系 | HCM P0-2 | 只存 `teacher_id` + 姓名快照 |
| 学生与班级归属 | EDU-V02 | 行政班学生名单来自学籍；教学班成员由编入生成 |
| 学费与课时折算 | FIN-V02 | 提供 `class`/`course` 的课时数，供退费按课时折算引用 |
| 成绩 | EDU-V04 | 只提供考试安排与教学班名单，不写成绩 |

---

## 2. 角色与权限

### 2.1 角色与数据范围

| 角色码 | 来源 | 权限 | 数据范围 |
| --- | --- | --- | --- |
| `EDU_ACADEMIC_AFFAIRS` | 新增，待 IAM 落库 | `edu:academic:read/write/schedule/exam`、`edu:student:read` | 本校区（可授全院系） |
| `EDU_ACADEMIC_MANAGER`（可选扩展） | 新增，待 IAM 落库 | 上述 + 课表发布审批 | 全校区 |
| `EDU_TEACHER` | 新增，待 IAM 落库 | `edu:academic:read`（本人课表、教学班名单） | 本人授课班级 |
| `EDU_CLASS_ADVISOR` | 新增，待 IAM 落库 | `edu:academic:read`（本班课表） | 本人所带行政班 |
| `EDU_REGISTRAR` | 新增，待 IAM 落库 | `edu:academic:read`（核对班级归属） | 本院系 |
| `TENANT_ADMIN` | 既有 | 全部 | 全校区 |
| 学生（C 端） | 新增，待 IAM 落库 | 查本人课表与考试安排 | 本人 |

### 2.2 权限码与操作映射

| 权限码 | 覆盖操作 |
| --- | --- |
| `edu:academic:read` | 课程、教学计划、班级、课表、考试查询与导出（导出需审批） |
| `edu:academic:write` | 课程库维护、教学计划编制与审核、班级创建与编入学生 |
| `edu:academic:schedule` | 排课、批量生成、冲突检测、调课/代课、课表发布与撤回 |
| `edu:academic:exam` | 考试安排、监考指定、考场调整、考试发布/取消 |

### 2.3 敏感字段

| 字段 | 处理 | 可见角色 |
| --- | --- | --- |
| 教学班学生名单 | 仅返回 `studentNo`（可配置脱敏）+ 姓名，不含证件与联系方式 | 任课教师（本人班级）、教务、班主任 |
| 教师手机号 | 不返回；通知走平台消息/工作台 | 教务可见工号与姓名 |
| 监考安排 | 可见监考人姓名与工号 | 教务、被安排教师本人 |
| 教室门禁信息 | 不接触（EAM 管理） | — |

红线：课表导出文件不得包含学生证件号、手机号；教学班名单导出需审批并记录条数。

---

## 3. 主流程

### 3.1 课程库与教学计划

1. 【教务】`POST /api/edu/academic/courses` 建课程：`courseCode`、`name`、`credits`、`totalHours`、`theoryHours`、`practiceHours`、`courseType`、`assessmentType`、`departmentId`。
2. 【系统】校验 `courseCode` 租户内唯一（`FL220121` 参数非法）、学分与学时匹配（`theoryHours + practiceHours = totalHours`，否则 `FL220121`）。
3. 【教务】`POST /api/edu/academic/teaching-plans` 按「学期 × 专业 × 年级 × 课程」编制计划：`weeklyHours`、`startWeek`、`endWeek`、`weekPattern`、`teacherId`（可空，由教学班指定）。
4. 【教务负责人】`POST /api/edu/academic/teaching-plans/{planId}/approve` → `APPROVED`；未审核的计划不可生成教学班（`FL220621`）。

### 3.2 教学班生成与编入

1. 【教务】`POST /api/edu/academic/classes`：`classType=TEACHING`、`teachingPlanId`、`teacherId`、`campusId`、`capacity`；或按计划批量生成（1 计划 → 1..N 教学班，按行政班拆分）。
2. 【系统】生成教学班号 `CLS{term}{5 位}`，状态 `OPEN`；`classType=ADMIN` 的班级由学籍归属维护（`student_count` 由 EDU-V02 事件更新，禁止手工改数）。
3. 【教务】`POST /api/edu/academic/classes/{classId}/students` 编入学生（批量）：校验学生学籍 `status=ENROLLED` 且本学期已注册（`FL220621`）→ 校验容量（超容 `FL220821`）→ 写成员关系（`edu_class_member` 视图/表，按需登记）。
4. 【系统】教师变更：`PATCH /api/edu/academic/classes/{classId}`，写 `teacher_id` 并留 `edu_schedule_log`（`action=TEACHER_CHANGE`）。

### 3.3 排课

1. 【教务】选择学期 → 教学班 → 指定时段（星期、节次区间）、周次区间与周次模式（全周/单周/双周/自定义）、教室。
2. 【系统】`POST /api/edu/academic/schedules`，事务内执行冲突检测（顺序：教师 → 班级 → 教室 → 教室容量）：
   - 教师冲突：同 `teacherId` 在同 `term` 内 `weekday + 节次区间 + 周次交集` 已有有效排课。
   - 班级冲突：同 `classId`（含行政班下所有教学班）同上判定。
   - 教室冲突：同 `roomId` 同上判定；另校验 EAM 教室可用性（维修/借用）。
   - 容量：`class.student_count > room.capacity` → `FL220222`。
3. 【系统】任一项冲突 → 整体回滚，返回冲突明细（`conflicts[]`：类型、冲突对象、冲突排课 ID），并写 `edu_schedule_conflict`（`resolution=PENDING`）；错误码 `FL220221`（教师/班级/教室冲突）、`FL220222`（教室不可用/容量不足）。
4. 【系统】通过 → 生成 `edu_schedule`（`status=DRAFT`），写 `edu_schedule_log`（`action=CREATE`）。
5. 【教务】批量生成：`POST /api/edu/academic/schedules/batch`（按教学计划 + 可用时段池），逐条检测，返回成功/冲突两组；单批 ≤ 500 门课或 ≤ 5000 条排课（超限 `FL220821`）。
6. 【教务】预检：`POST /api/edu/academic/schedules/conflicts/check` 只检测不落库，返回可解释冲突清单（建议先预检再批量落库）。

### 3.4 课表发布

1. 【教务】`POST /api/edu/academic/schedules/publish`（按学期 + 班级范围/全量）：把 `DRAFT` 置 `PUBLISHED`，`published_at` 落库。
2. 【系统】发布前再跑一次全量冲突检测（防止并行录入遗漏），有冲突则拒绝发布并列出（`FL220221`）。
3. 【系统】发布 `fl.edu.schedule.published.v1`（`classIds[]`、`term`、`weekStart`/`weekEnd`、`revision`、`effectiveAt=发布周周一`）；OAC-V01 推送班级通知，学生端/教师端课表刷新。
4. 撤回发布：`POST /api/edu/academic/schedules/unpublish`（仅 `PUBLISHED` → `DRAFT`，需 `edu:academic:schedule`，留痕）。

### 3.5 调课与代课

1. 【教务/教师申请】`POST /api/edu/academic/schedules/{scheduleId}/adjust`：新时段/新教室/新周次，`reason` 必填。
2. 【系统】冲突检测（排除自身）→ 通过则原记录置 `CANCELLED`（`supersededBy` 指向新记录）→ 新建记录（`supersedesScheduleId`、`status=PUBLISHED` 若原记录已发布，否则 `DRAFT`）→ 写 2 条 `edu_schedule_log`。
3. 【系统】发布 `fl.edu.schedule.adjusted.v1`（含原/新时段与教室、`effectiveAt=新时段首周`），通知教师、班级、教室管理方。
4. 【代课】`POST /api/edu/academic/schedules/{scheduleId}/substitute`：只换 `teacherId`（时段教室不变），生成代课记录与留痕；代课冲突仅校验教师维度。
5. 同一教学班同一天的课时冲突（如连排超 6 节）按院校规则配置（`feature_flag edu.academic.max_daily_periods`，默认 6），超限 `FL220224`。

### 3.6 考试安排与监考

1. 【教务】`POST /api/edu/academic/exams`：`classId`/`courseId`、`examType`、`examDate`、起止时间、考场（`roomId` 或 `roomText`）、监考人列表（≥ 1）。
2. 【系统】冲突检测：同考场同时段、同班级同时段、同监考人同时段；与已发布课表冲突时提示但不强制阻断（可配置 `feature_flag edu.exam.block_on_class_conflict`，默认 `true` → `FL220225`）。
3. 【教务】`POST /api/edu/academic/exams/{examId}/publish` → `PUBLISHED`，发布 `fl.edu.exam.arranged.v1`（含考场、时间、监考、考生范围），OAC 通知。
4. 考后 `POST /api/edu/academic/exams/{examId}/finish` → `FINISHED`；取消 `POST /{examId}/cancel`（`reason` 必填，通知已发）。

### 3.7 学期关闭

1. 学期字典置 `CLOSED` 后：排课、调课、考试安排只读；`PUBLISHED` 课表保留查询。
2. 关闭前必须完成：全部教学班 `CLOSED`、无 `PENDING` 冲突、无未发布排课；否则返回 `FL220223` 并列出阻塞项。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 课程/计划参数非法 | 学分与学时不等、周次区间倒置、节次越界（>12）、学期格式错 | 拒绝保存，字段级提示 | 是 | `FL220121` |
| E2 | 教师时段冲突 | 同教师同周次同时段已有排课 | 拒绝，返回冲突排课与课程名 | 是 | `FL220221` |
| E3 | 班级时段冲突 | 同班级（含行政班下其他教学班）同时段 | 拒绝，提示可换时段建议 | 是 | `FL220221` |
| E4 | 教室时段冲突 | 同教室同时段 | 拒绝，列出冲突课程 | 是 | `FL220221` |
| E5 | 教室不可用/容量不足 | EAM 标记维修/借用；`student_count > capacity` | 拒绝，提示可选教室 | 是 | `FL220222` |
| E6 | 教学班或计划状态不允许 | 计划未审核、教学班 `CLOSED`、学期已关闭 | 拒绝 | 是 | `FL220223` |
| E7 | 调课/代课冲突 | 新时段与教师/班级/教室冲突，或单日课时超限 | 拒绝，保留原排课不变 | 是 | `FL220224` |
| E8 | 考试安排冲突 | 考场/班级/监考人同时段冲突，或与课表冲突（按配置） | 拒绝或告警（配置决定） | 是/否 | `FL220225` |
| E9 | 并发排同一教室 | 两个事务同时抢同一教室同时段 | 后提交者失败，提示重选 | 是 | `FL220321` |
| E10 | EAM 教室服务不可用 | 超时/5xx | 允许手填 `roomText` 排课，标「教室占用未校验」，冲突检测降级为仅教师/班级 | 否 | `FL220721` |
| E11 | 学生/学籍服务不可用 | 编入学生时 EDU-V02 不可用 | 拒绝编入，已编入的不回滚（幂等重试） | 是 | `FL220721` |
| E12 | 批量排课超限 | 单批 > 500 门课 / > 5000 条 | 拒绝，提示拆分批次 | 是 | `FL220821` |
| E13 | 跨校区操作 | 非授权校区排课/发布 | 拒绝并审计 | 是 | `FL220421` |
| E14 | 发布时发现冲突 | 并行录入遗漏 | 拒绝发布，列出全部冲突 | 是 | `FL220221` |
| E15 | 教室容量为空 | EAM 未维护容量 | 允许排课，标「容量未知」，不阻断 | 否 | — |
| E16 | 单双周误报 | `weekPattern=ODD` 与 `EVEN` 时段重叠 | 不视为冲突（周次无交集），不得误报 | 否 | — |

---

## 5. 状态机

### 5.1 教学计划 `edu_teaching_plan`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 草稿 | 编辑、提交审核、删除 | `PENDING` |
| `PENDING` | 待审核 | 通过、驳回 | `APPROVED`、`DRAFT` |
| `APPROVED` | 已审核 | 生成教学班、关闭 | `ACTIVE`、`CLOSED` |
| `ACTIVE` | 执行中（已有教学班） | 只读（改计划走变更并留痕） | `CLOSED` |
| `CLOSED` | 已结束 | 只读 | — |

### 5.2 教学班 / 行政班 `edu_class`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 草稿（未编入学生） | 编辑、编入学生、关闭 | `OPEN`、`CLOSED` |
| `OPEN` | 可排课、可编入 | 排课、编入/移出学生、发布 | `PUBLISHED`、`CLOSED` |
| `PUBLISHED` | 课表已发布 | 调课、代课、关闭 | `CLOSED` |
| `CLOSED` | 已结课 | 只读（补考安排见考试） | — |

### 5.3 排课 `edu_schedule`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 已排未发布 | 编辑、调课、删除、发布 | `PUBLISHED`、`CANCELLED` |
| `PUBLISHED` | 已发布 | 调课、代课、取消 | `ADJUSTED`、`CANCELLED` |
| `ADJUSTED` | 已被调课替代 | 只读（`supersededBy` 指向新记录） | — |
| `CANCELLED` | 已取消（停课） | 只读 | — |

非法迁移（`CANCELLED → PUBLISHED`、`ADJUSTED → DRAFT`）返回 `FL220223`。排课记录**不做物理删除**：删除即 `CANCELLED` + 日志。

### 5.4 考试 `edu_exam`

`PLANNED`（已编排）→ `PUBLISHED`（已发布）→ `FINISHED`（已考）；`PLANNED/PUBLISHED → CANCELLED`（取消/延期）。`FINISHED → PUBLISHED` 非法（`FL220223`）。

### 5.5 三个独立字段（不得混用）

| 字段 | 所在表 | 语义 |
| --- | --- | --- |
| `status` | `edu_schedule` | 排课生命周期（DRAFT/PUBLISHED/ADJUSTED/CANCELLED） |
| `publish_status` | `edu_class` | 教学班课表是否已对外发布（`UNPUBLISHED/PUBLISHED`），与班级自身状态解耦 |
| `conflict_status` | `edu_schedule` | 冲突检测结论（`NONE/DETECTED/RESOLVED/SKIPPED_EAM_UNAVAILABLE`），**不参与**状态机，只用于展示与发布门禁 |

发布门禁：只要存在 `conflict_status=DETECTED` 的排课，发布接口返回 `FL220221`；`SKIPPED_EAM_UNAVAILABLE` 允许发布但页面标「教室占用未校验」（需教务确认，留痕）。

---

## 6. 核心实体与字段

> 全部表含 `00-common-contract.md` §3 必备字段。SoR：课程/计划/班级/排课/考试在 EDU；教室与容量为 EAM 只读副本。

### 6.1 `edu_course`（课程库）

| 字段 | 类型 | 必填 | 说明/约束 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `crs_` 前缀 |
| `course_code` | varchar(32) | 是 | 租户内唯一 |
| `name` | varchar(128) | 是 | |
| `credits` | numeric(4,1) | 是 | > 0，≤ 20 |
| `total_hours` / `theory_hours` / `practice_hours` | integer | 是 | `theory + practice = total`，否则 `FL220121` |
| `course_type` | varchar(16) | 是 | `PUBLIC`/`REQUIRED`/`ELECTIVE`/`PRACTICE` |
| `assessment_type` | varchar(16) | 是 | `EXAM`/`CHECK`/`THESIS` |
| `department_id` | char(26) | 是 | 开课院系 |
| `is_active` | boolean | 是 | 停用后不可新建计划 |
| `remark` | varchar(500) | 否 | |

索引/唯一：`UNIQUE(tenant_id, course_code)`；`INDEX(tenant_id, department_id, course_type, is_active)`。

### 6.2 `edu_teaching_plan`（教学计划）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `tpl_` 前缀（新增，待注册） |
| `plan_no` | varchar(40) | 是 | `TP{term}{majorCode}{3 位}` |
| `term` / `school_year` | varchar(16)/(9) | 是 | |
| `course_id` | char(26) | 是 | |
| `department_id` / `major_code` / `grade` | — | 是 | 专业与年级维度 |
| `credits` / `total_hours` / `weekly_hours` | numeric(4,1) / integer / numeric(4,1) | 是 | 课时快照（供 FIN 退费折算引用） |
| `start_week` / `end_week` | integer | 是 | 1-25，`start <= end` |
| `week_pattern` | varchar(8) | 是 | `ALL`/`ODD`/`EVEN` |
| `assessment_type` | varchar(16) | 是 | |
| `teacher_id` / `teacher_name` | char(26) / varchar(64) | 否 | 建议授课教师 |
| `status` | varchar(16) | 是 | §5.1 |

索引/唯一：`UNIQUE(tenant_id, term, major_code, grade, course_id)`；`INDEX(tenant_id, term, status, department_id)`。

### 6.3 `edu_class`（行政班 / 教学班）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `cls_` 前缀 |
| `class_no` | varchar(32) | 是 | `CLS{term}{5 位}` |
| `class_name` | varchar(128) | 是 | |
| `class_type` | varchar(16) | 是 | `ADMIN`（行政班）/`TEACHING`（教学班） |
| `term` | varchar(16) | 是 | |
| `course_id` / `teaching_plan_id` | char(26) | 教学班必填 | |
| `teacher_id` / `teacher_name` | char(26) / varchar(64) | 教学班必填 | |
| `campus_id` / `department_id` / `major_code` / `grade` | — | 是 | |
| `capacity` | integer | 是 | 教学班容量；行政班为自然班容量 |
| `student_count` | integer | 是 | 由编入关系维护，`<= capacity` |
| `status` | varchar(16) | 是 | §5.2 |
| `publish_status` | varchar(16) | 是 | `UNPUBLISHED`/`PUBLISHED` |
| `head_teacher_id` | char(26) | 否 | 行政班班主任（EDU_CLASS_ADVISOR） |

索引/唯一：`UNIQUE(tenant_id, class_no)`；`UNIQUE(tenant_id, term, course_id, class_name)`；`INDEX(tenant_id, term, class_type, campus_id, status)`；`INDEX(tenant_id, teacher_id, term)`。

### 6.4 `edu_schedule`（排课）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `sch_` 前缀 |
| `schedule_no` | varchar(40) | 是 | `SCH{term}{6 位}` |
| `term` | varchar(16) | 是 | |
| `class_id` / `course_id` / `teacher_id` | char(26) | 是 | 冲突检测三要素之一 |
| `campus_id` | char(26) | 是 | |
| `room_id` | char(26) | 否 | EAM 教室只读引用；EAM 不可用时空 |
| `room_name` / `room_capacity` | varchar(64) / integer | 否 | 快照 |
| `weekday` | smallint | 是 | 1-7（周一到周日） |
| `period_start` / `period_end` | smallint | 是 | 节次 1-12，`start <= end` |
| `week_start` / `week_end` | smallint | 是 | 周次 1-25 |
| `week_pattern` | varchar(8) | 是 | `ALL`/`ODD`/`EVEN`/`CUSTOM` |
| `weeks` | jsonb | 否 | `CUSTOM` 时显式周次数组 |
| `status` | varchar(16) | 是 | §5.3 |
| `conflict_status` | varchar(24) | 是 | `NONE/DETECTED/RESOLVED/SKIPPED_EAM_UNAVAILABLE` |
| `supersedes_schedule_id` / `superseded_by` | char(26) | 否 | 调课链 |
| `adjust_reason` | varchar(200) | 否 | 调课/代课/停课原因 |
| `published_at` | timestamptz | 否 | |

索引/唯一：`UNIQUE(tenant_id, schedule_no)`；`UNIQUE(tenant_id, term, teacher_id, weekday, period_start, period_end, week_start, week_end) WHERE status IN ('DRAFT','PUBLISHED')`（教师维度兜底）；`UNIQUE(tenant_id, term, room_id, weekday, period_start, period_end, week_start, week_end) WHERE room_id IS NOT NULL AND status IN ('DRAFT','PUBLISHED')`（教室维度兜底）；`INDEX(tenant_id, term, class_id, weekday)`；`INDEX(tenant_id, term, teacher_id, weekday)`。

> 周次交集无法用普通唯一键表达，因此约束只覆盖「周次区间完全相同」的极端场景，其余由事务内冲突检测 + `edu_schedule_conflict` 记录保证；`ODD/EVEN/CUSTOM` 一律先展开周次集合再判定交集。

### 6.5 `edu_schedule_conflict`（冲突记录）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `scf_` 前缀（新增，待注册） |
| `term` | varchar(16) | 是 | |
| `conflict_type` | varchar(16) | 是 | `TEACHER`/`CLASS`/`ROOM`/`CAPACITY`/`EAM_OCCUPIED` |
| `schedule_id` / `conflicting_schedule_id` | char(26) | 是/否 | 容量与 EAM 冲突可无对端 |
| `conflict_key` | varchar(128) | 是 | 如 `teacher:{id}:2:3-4`，便于去重与检索 |
| `detail` | jsonb | 否 | 冲突课程、班级、教室、周次交集明细 |
| `detected_at` | timestamptz | 是 | |
| `resolution` | varchar(16) | 是 | `PENDING`/`RESOLVED`/`IGNORED` |
| `resolved_by` / `resolved_at` | char(26) / timestamptz | 否 | |

索引：`UNIQUE(tenant_id, conflict_key, schedule_id)`；`INDEX(tenant_id, term, resolution, detected_at)`。

### 6.6 `edu_schedule_log`（排课与调课留痕）

`id`、`schedule_id`、`action`（`CREATE/PUBLISH/UNPUBLISH/ADJUST/SUBSTITUTE/CANCEL/TEACHER_CHANGE`）、`from_teacher_id`/`to_teacher_id`、`from_room_id`/`to_room_id`、`from_slot`/`to_slot`（jsonb：`weekday/periodStart/periodEnd/weekStart/weekEnd/weekPattern`）、`operator_id`、`operator_name`、`reason`、`created_at`。仅追加。

### 6.7 `edu_exam`（考试安排）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `exm_` 前缀 |
| `exam_no` | varchar(40) | 是 | `EXM{yyyyMMdd}{4 位}` |
| `term` | varchar(16) | 是 | |
| `course_id` / `class_id` | char(26) | 是 | |
| `exam_type` | varchar(16) | 是 | `MIDTERM`/`FINAL`/`MAKEUP`/`RETAKE` |
| `exam_date` | date | 是 | |
| `start_time` / `end_time` | varchar(8) | 是 | 考试时长 ≥ 30 分钟 |
| `room_id` / `room_text` | char(26) / varchar(128) | 否/是 | EAM 引用或手填 |
| `invigilator_ids` | jsonb | 是 | 监考人数组（≥ 1，HCM 员工 ID） |
| `student_count` | integer | 是 | 考生数（来自教学班） |
| `status` | varchar(16) | 是 | §5.4 |

索引/唯一：`UNIQUE(tenant_id, exam_no)`；`UNIQUE(tenant_id, term, room_id, exam_date, start_time) WHERE status IN ('PLANNED','PUBLISHED')`；`INDEX(tenant_id, term, exam_date, status)`；`INDEX(tenant_id, class_id, exam_date)`。

---

## 7. REST API

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/edu/academic/courses` | `edu:academic:read` | — | 课程分页（院系/类型/关键字） |
| POST | `/api/edu/academic/courses` | `edu:academic:write` | `Idempotency-Key` | 新增课程 |
| PATCH | `/api/edu/academic/courses/{courseId}` | `edu:academic:write` | `If-Match` | 编辑/停用 |
| GET | `/api/edu/academic/teaching-plans` | `edu:academic:read` | — | 教学计划查询（term/major/grade） |
| POST | `/api/edu/academic/teaching-plans` | `edu:academic:write` | `Idempotency-Key` | 编制计划（支持批量导入） |
| POST | `/api/edu/academic/teaching-plans/{planId}/approve` | `edu:academic:write` | `Idempotency-Key` | 审核通过/驳回 |
| GET | `/api/edu/academic/classes` | `edu:academic:read` | — | 班级查询（`classType`/`teacherId`/`term`） |
| POST | `/api/edu/academic/classes` | `edu:academic:write` | `Idempotency-Key` | 创建教学班/行政班（可批量） |
| POST | `/api/edu/academic/classes/{classId}/students` | `edu:academic:write` | `Idempotency-Key` | 编入/移出学生（批量） |
| PATCH | `/api/edu/academic/classes/{classId}` | `edu:academic:write` | `If-Match` | 改教师/容量/班主任 |
| GET | `/api/edu/academic/schedules` | `edu:academic:read` | — | 排课查询（term/class/teacher/room/weekday） |
| POST | `/api/edu/academic/schedules` | `edu:academic:schedule` | `Idempotency-Key` | 单条排课（含冲突检测） |
| POST | `/api/edu/academic/schedules/batch` | `edu:academic:schedule` | `Idempotency-Key` | 批量排课 |
| POST | `/api/edu/academic/schedules/conflicts/check` | `edu:academic:schedule` | — | 冲突预检（不落库） |
| POST | `/api/edu/academic/schedules/{scheduleId}/adjust` | `edu:academic:schedule` | `Idempotency-Key` | 调课 |
| POST | `/api/edu/academic/schedules/{scheduleId}/substitute` | `edu:academic:schedule` | `Idempotency-Key` | 代课 |
| POST | `/api/edu/academic/schedules/{scheduleId}/cancel` | `edu:academic:schedule` | — | 停课 |
| POST | `/api/edu/academic/schedules/publish` | `edu:academic:schedule` | `Idempotency-Key` | 课表发布 |
| POST | `/api/edu/academic/schedules/unpublish` | `edu:academic:schedule` | — | 撤回发布 |
| GET | `/api/edu/academic/timetables` | `edu:academic:read` | — | 课表（班级/教师/学生视图，按周） |
| GET | `/api/edu/academic/exams` | `edu:academic:read` | — | 考试安排查询 |
| POST | `/api/edu/academic/exams` | `edu:academic:exam` | `Idempotency-Key` | 安排考试（可批量） |
| POST | `/api/edu/academic/exams/{examId}/publish` | `edu:academic:exam` | `Idempotency-Key` | 发布考试 |
| POST | `/api/edu/academic/exams/{examId}/cancel` | `edu:academic:exam` | — | 取消考试 |
| GET | `/open/v1/edu/academic/timetables` | 开放 scope `edu.academic.read` | — | 合作方（学生端/家校）课表读取 |

通用要求：写接口 `Idempotency-Key`；更新 `If-Match`/`version`，冲突 `FL220321`；分页 `page/size`（上限 100）；响应 `{code,message,requestId,data}`。

### 7.1 排课请求/响应（成功）

```json
{
  "term": "2026-2027-1",
  "classId": "cls_01J9K8...",
  "teacherId": "emp_01J9T1...",
  "roomId": "room_01J9R2...",
  "weekday": 2,
  "periodStart": 3,
  "periodEnd": 4,
  "weekStart": 1,
  "weekEnd": 16,
  "weekPattern": "ODD"
}
```

```json
{
  "code": "OK", "message": "success", "requestId": "b4f17812-...",
  "data": {
    "scheduleId": "sch_01J9S1...",
    "scheduleNo": "SCH2026-2027-1000021",
    "status": "DRAFT",
    "conflictStatus": "NONE",
    "roomName": "实训楼 A-302",
    "roomCapacity": 60,
    "weekSet": [1, 3, 5, 7, 9, 11, 13, 15]
  }
}
```

### 7.2 冲突响应（失败）

```json
{
  "code": "FL220221",
  "message": "排课冲突：教师在该时段已有课程",
  "requestId": "9c2f7d21-...",
  "data": {
    "conflicts": [
      { "type": "TEACHER", "scheduleId": "sch_01J9S0...", "courseName": "高等数学", "className": "2026 计应 1 班", "weekday": 2, "periodStart": 3, "periodEnd": 4, "weekOverlap": [3, 5, 7] },
      { "type": "ROOM", "scheduleId": "sch_01J9S0...", "detail": "实训楼 A-302 已被占用" }
    ],
    "suggestions": [{ "weekday": 4, "periodStart": 3, "periodEnd": 4, "freeRooms": ["room_01J9R5..."] }]
  }
}
```

### 7.3 课表查询响应（班级视图）

```json
{
  "term": "2026-2027-1",
  "classId": "cls_01J9K8...",
  "week": 3,
  "items": [
    { "scheduleId": "sch_01J9S1...", "courseName": "高等数学", "teacherName": "王敏", "weekday": 2, "periodStart": 3, "periodEnd": 4, "roomName": "实训楼 A-302", "weekPattern": "ODD", "status": "PUBLISHED" }
  ],
  "conflicts": []
}
```

### 7.4 错误码

| 码 | HTTP | 含义 | 典型场景 |
| --- | --- | --- | --- |
| `FL220121` | 400 | 课程/计划/时段参数非法 | 学分学时不等、节次越界、周次倒置 |
| `FL220221` | 409 | 教师/班级/教室排课冲突 | 三唯一冲突、发布时发现冲突 |
| `FL220222` | 409 | 教室不可用或容量不足 | EAM 维修/借用、学生数超容量 |
| `FL220223` | 409 | 状态不允许该操作 | 计划未审核即建班、关闭学期排课 |
| `FL220224` | 409 | 调课/代课冲突或超课时上限 | 新时段冲突、单日超 6 节 |
| `FL220225` | 409 | 考试安排冲突 | 考场/班级/监考人同时段占用 |
| `FL220321` | 409 | 并发或版本冲突 | 抢同一教室、并发编辑 |
| `FL220421` | 403 | 数据范围外 | 跨校区排课 |
| `FL220521` | 404 | 课程/计划/班级/排课/考试不存在 | 跨租户不可见 |
| `FL220621` | 422 | 前置条件不满足 | 计划未审核、学生未注册、无学生编入 |
| `FL220721` | 503 | 依赖不可用 | EAM 教室、EDU-V02 学籍、OAC 通知 |
| `FL220821` | 429/503 | 容量或限流 | 批量排课超限、编入超容量 |

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.edu.schedule.published.v1` | 课表发布 | `term`、`campusId`、`classIds[]`、`teacherIds[]`、`weekStart`、`weekEnd`、`publishedAt`、`revision`、`effectiveAt`（生效周周一） | 学生端/教师端课表、OAC-V01（班级通知）、EDU-V04（考勤/成绩入口）、BI | 蓝图已列 |
| `fl.edu.exam.arranged.v1` | 考试发布/调整 | `examId`、`examNo`、`term`、`classId`、`courseId`、`examType`、`examDate`、`startTime`、`endTime`、`roomId`、`invigilatorIds[]`、`revision`、`effectiveAt`（考试日） | 学生端、教师端、OAC-V01、BI | 蓝图已列 |
| `fl.edu.schedule.adjusted.v1` | 调课/代课/停课 | `scheduleId`、`fromScheduleId`、`term`、`classId`、`changeType`（`ADJUST/SUBSTITUTE/CANCEL`）、`fromTeacherId`、`toTeacherId`、`fromSlot`、`toSlot`、`reason`、`revision`、`effectiveAt`（变更首周） | 学生端/教师端、OAC-V01、EAM（教室释放/占用）、BI | 新增待登记 |
| `fl.edu.class.published.v1` | 教学班开放（可排课/可编入） | `classId`、`classNo`、`term`、`courseId`、`teacherId`、`studentCount`、`revision`、`effectiveAt` | EDU-V04、BI | 新增待登记 |

规则：

1. Outbox 同事务；分区键 `tenant_id + classId`（课表事件按班级聚合，避免单事件超大）。
2. `effectiveAt` 用「生效周起始日」或「考试日」，与事件产出时间分离；未来周次的调课不提前覆盖当前周课表。
3. 消费方按 `eventId` 幂等 + `revision`；调课事件以 `scheduleId` 为业务幂等键。
4. payload 不含学生名单明细（名单走 API 分页拉取），单条 ≤ 64KB。
5. 新增事件须登记 `ecosystem/contracts/events/`；`v1` 只允许新增可选字段。

---

## 9. 页面清单

应用：`fl-edu-academic`，入口 `/apps/edu?tab=academic`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `academic_course` | 课程库 | `?tab=academic&rv=courses` | `edu:academic:read/write` | 新增/编辑/停用、批量导入 | 空态、编码冲突提示、停用影响提示 |
| `academic_plan` | 教学计划 | `?tab=academic&rv=plans` | `edu:academic:read/write` | 按专业/年级编制、复制上学期、审核 | 未审核徽标、课时不匹配提示 |
| `academic_class` | 班级与名单 | `?tab=academic&rv=classes` | `edu:academic:read/write` | 建班、编入/移出学生、改教师 | 容量已满、未注册学生拦截说明 |
| `schedule_board` | 课表看板（周） | `?tab=academic&rv=schedule` | `edu:academic:schedule` | 拖拽排课、查看冲突、批量生成 | 冲突高亮、教室未校验标识、空态 |
| `schedule_conflict` | 冲突处理 | `?tab=academic&rv=conflicts` | `edu:academic:schedule` | 查看冲突原因、改时段、忽略并留痕 | 无冲突空态、忽略需填理由 |
| `schedule_adjust` | 调课与代课 | `?tab=academic&rv=adjust` | `edu:academic:schedule` | 调课、代课、停课、查看变更历史 | 冲突提示、通知发送失败提示 |
| `timetable_publish` | 课表发布 | `?tab=academic&rv=publish` | `edu:academic:schedule` | 预检、发布、撤回、导出班级/教师课表 | 发布门禁拦截、已发布只读态 |
| `exam_board` | 考试安排 | `?tab=academic&rv=exams` | `edu:academic:exam` | 编排考场、指定监考、发布、取消 | 冲突提示、监考人冲突、已发布只读 |
| `timetable_view` | 我的课表 | `?tab=academic&rv=timetable` | `edu:academic:read` | 按周查看、导出图片/ICS | 空态、停课标记、代课标记 |

要求：周课表用「星期 × 节次」网格，冲突红框 + 悬浮说明；EAM 不可用时页面顶部显示「教室占用未校验」降级条；所有变更操作必须展示影响范围（班级数、学生数）。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 教师 T 周二 3-4 节已有课（全周） | 再排 T 周二 3-4 节 | 返回 `FL220221`，冲突表有 1 条 `TEACHER` 记录，事务未落库 |
| A2 | 同一教师周二 3-4 节，一条 `ODD` 一条 `EVEN` | 排第二条 | 允许，`conflictStatus=NONE`，不误报 |
| A3 | 班级 C 同时段已排课 | 给 C 排另一门课 | 返回 `FL220221`，`conflict_type=CLASS` |
| A4 | 教室 R 同时段已被占用 | 再排 R | 返回 `FL220221`，`conflict_type=ROOM` |
| A5 | 教学班 62 人，教室容量 40 | 排该教室 | 返回 `FL220222`，提示候选教室 |
| A6 | EAM 服务不可用 | 手填 `roomText` 排课 | 排课成功，`conflictStatus=SKIPPED_EAM_UNAVAILABLE`，页面标「教室未校验」，教师/班级冲突仍检测 |
| A7 | 200 门课、120 个教学班 | 批量排课 | 60s 内完成，冲突 0；若注入 5 处冲突，全部被识别且返回明细 |
| A8 | 已发布排课 | 调课至新时段 | 原记录 `ADJUSTED`、新记录 `PUBLISHED` 且 `supersedesScheduleId` 正确，日志 2 条，`schedule.adjusted.v1` 发 1 次 |
| A9 | 已发布课表，班级 30 人 | 学生端查课表 | 只看到本班且状态 `PUBLISHED` 的课，停课/代课有标记 |
| A10 | 考试安排与已发布课表同考场同时段 | 发布考试（默认配置） | 返回 `FL220225`；关闭该配置后可发布并提示 |
| A11 | 两个用户同时抢同一教室最后时段 | 并发排课 | 仅 1 条成功，另一条 `FL220321` 或 `FL220221`，无重叠数据 |
| A12 | 学期已关闭 | 调课 | 返回 `FL220223`，课表仍可查询 |
| A13 | 非本校区教务 | 排他校区课程 | `403 / FL220421`，审计留痕 |
| A14 | 未审核教学计划 | 生成教学班 | 返回 `FL220621` |

---

## 11. 依赖关系

### 11.1 依赖单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| `P0-2` 组织人事 | 院系、教师、专业 | 阻断（`VALIDATE` 失败） |
| `P2-16` 设施与空间（EAM） | 教室主数据、容量、可用性 | 阻断自动教室校验；降级手填 `roomText`，教室冲突不检测（页面标注） |
| `EDU-V02` 学籍与异动 | 行政班学生名单、注册状态 | 阻断编入学生与班级人数统计；教学班可手工导入名单 |
| `EDU-V04` 成绩（P1） | 考试与成绩衔接 | 不影响排课，考试只到安排层 |
| `PLT-V02` 数据范围 | 校区/院系隔离 | 单校区部署，套件 `BOUNDARY_ONLY` |
| `PLT-V01` 套件安装 | 应用与菜单物化 | 阻断安装 |
| `OAC-V01` 家校（P1） | 课表变更、考试通知与回执 | 不影响主链，通知走平台消息中心 |
| `BI-V01` 数据集（P1） | 课表/课时/考试统计 | 仅影响看板，不影响业务 |

### 11.2 模块依赖

| 方向 | 模块 | 交互 |
| --- | --- | --- |
| 上游 | `EDU-V02` | 消费 `fl.edu.student.registered.v1` / `status_changed.v1` 维护班级人数与成员 |
| 下游 | `EDU-V04` | 提供教学班名单与考试安排（`fl.edu.exam.arranged.v1`） |
| 旁路 | `EAM`（P2-16） | 只读教室列表与容量（域内 API，非本模块端点）；**禁止**写 EAM |
| 旁路 | `FIN-V02` | 提供 `credits`/`total_hours` 供退费按课时折算（只读引用） |

### 11.3 `extension.yaml` 片段

```yaml
code: EDU-V01
name: 教务排课与考务
version: 1.0.0
host_domain: EDU
host_version: ">=1.0.0 <2.0.0"
delivery_form: DOM
requires_units: [P0-2, P2-16]
requires_extensions: [EDU-V02]
optional_connectors: [third-party-academic]
entities: [edu_course, edu_teaching_plan, edu_class, edu_schedule, edu_schedule_conflict, edu_schedule_log, edu_exam]
apis:
  - POST /api/edu/academic/courses
  - POST /api/edu/academic/teaching-plans
  - POST /api/edu/academic/schedules
  - POST /api/edu/academic/schedules/batch
  - POST /api/edu/academic/schedules/conflicts/check
  - POST /api/edu/academic/schedules/{id}/adjust
  - POST /api/edu/academic/schedules/publish
  - POST /api/edu/academic/exams
events:
  - fl.edu.schedule.published.v1
  - fl.edu.exam.arranged.v1
  - fl.edu.schedule.adjusted.v1
  - fl.edu.class.published.v1
permissions: [edu:academic:read, edu:academic:write, edu:academic:schedule, edu:academic:exam]
feature_flags:
  - { key: edu.academic.mode, default: "YEAR_CREDIT" }
  - { key: edu.academic.max_daily_periods, default: "6" }
  - { key: edu.academic.max_weeks, default: "25" }
  - { key: edu.academic.batch_schedule_max, default: "500" }
  - { key: edu.exam.block_on_class_conflict, default: "true" }
data_scope_dimensions: [legal_entity, campus, department]
```

### 11.4 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | 4 个权限码、4 个事件、`P2-16` 是否开通 | 终止 |
| `RESOLVE_EXTENSIONS` | `EDU-V02` 闭包、宿主版本 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 建 7 张表 + 部分唯一索引 + 冲突表 | 回滚 |
| `BIND_CONNECTORS` | 无强制连接器；`third-party-academic`（老教务课表）可选 | 可跳过，改 Excel 导入 |
| `BOOTSTRAP_MASTER_DATA` | 节次字典（1-12）、周次模板（16/18/20 周）、课程类型、考核方式、学期日历 | 回滚 |
| `APPLY_DATA_SCOPE` | 校区/院系默认规则（教务仅本校区） | 回滚 |
| `SAMPLE_DOCS` | 5 门课 + 2 个教学班 + 1 张周课表样例（脱敏） | 可跳过 |
| `VERIFY_CAPABILITIES` | `academic.scheduling` 可用 | 阻断激活 |

### 11.5 连接器与降级

| 连接器 | 能力 | 认证级别 | 不可用时降级 |
| --- | --- | --- | --- |
| `third-party-academic`（可选） | 老教务课表/教学计划导入导出 | C2 | 使用 Excel 模板导入导出，页面标「手工同步」 |
| `education-platform` | 在线教学（直播/作业） | — | **MVP 不做**，仅登记 idea，不绑定 |
| `eam-facility`（域内 API，非连接器） | 教室与容量只读 | — | 手填 `roomText`，放弃教室冲突检测并标注 |

连接器不写 `edu_*` 业务表；教室数据由 EAM 域 API 提供，EDU 只做快照与缓存（TTL 5 分钟）。

### 11.6 数据范围与合规

- 数据范围：`campus` 强制、`department` 用于院系隔离；教师与学生只能看本人/本班课表，越权 `FL220421`。
- 课表与考试安排属学生个人信息组合，导出仅含 `studentNo`（脱敏）+ 姓名，禁止携带联系方式与证件号。
- 调课/代课/停课的日志与通知保留 ≥ 3 年（教学运行留痕），学期关闭后只读；归档到 OAC（P1-21）。
- 监考与教室安排需满足「同考场双人监考」等院校规则（配置项 `edu.exam.min_invigilators`，默认 1）。
