# 05 · UIUX 设计

| 项 | 内容 |
| --- | --- |
| 文档编号 | EDU-UXD-001 |
| 文档名称 | 丰麟云教育 · UIUX 设计说明 |
| 版本 | V1.0.0 |
| 代码基线 | `fenglin-cloud-tech` main `3bc3683`；前端 `frontend/apps/edu`（Vue 3.5 + Vite，dev 5189） |
| 页面总数 | 24 页（招生 6 / 学籍 4 / 教务 5 / 收费 9） |
| 挂载路径 | `/apps/edu`，页签参数 `?tab=admission|student|academic|finance&rv=<view>` |
| 文档状态 | 已评审 |
| 日期 | 2026-12-22 |

## 目录

1. [设计目标与信息架构](#1-设计目标与信息架构)
2. [设计语言与规范](#2-设计语言与规范)
3. [状态与文案字典](#3-状态与文案字典)
4. [页面清单（24 页）](#4-页面清单24-页)
5. [逐页规格](#5-逐页规格)
6. [交互与门禁规则](#6-交互与门禁规则)
7. [空态、加载与错误](#7-空态加载与错误)
8. [响应式与可访问性](#8-响应式与可访问性)
9. [组件清单](#9-组件清单)
10. [变更记录](#10-变更记录)

---

## 1. 设计目标与信息架构

### 1.1 设计目标

| 目标 | 设计手段 |
| --- | --- |
| 高信息密度但不拥挤 | 13px 基准字号、紧凑表格、分区卡片、右对齐数字 |
| 状态可解释 | 每个禁用按钮都给出中文原因（`permissions.js` 返回 `{allowed, reason, visible}`） |
| 一屏完成一件事 | 出账、收费、退费审批均为「左列表 + 右详情/表单」单屏布局 |
| 结果可追溯 | 详情面板固定展示单号、版本、审批链、留痕时间线 |
| 权限即导航 | 无权限的页签不渲染，不做置灰占位（`visibleTabs`） |

### 1.2 全局框架

```mermaid
flowchart LR
  A[左侧导航栏<br/>edu-rail] --> B[顶栏 AppHeader<br/>租户/用户/学期/校区/演示开关]
  B --> C[页面头<br/>kicker + 标题 + 描述 + 学期/校区/数据源标签]
  C --> D[业务视图<br/>24 个 View 之一]
  D --> E[Toast 提示<br/>成功/失败含错误码与 requestId]
```

| 区域 | 实现 | 说明 |
| --- | --- | --- |
| 左侧导航 | `App.vue` `.edu-rail` | 四个分组（招生录取/学籍异动/教务考务/收费退费），分组带序号印章「壹贰叁肆」与英文小标 |
| 顶栏 | `components/AppHeader.vue` | 租户名、用户名、学期选择、校区选择、演示视角切换、数据源标签（演示数据/真实接口） |
| 页面头 | `App.vue` `.edu-page-head` | `PAGE_META` 提供 kicker/title/desc；右侧展示当前学期、校区、数据源 |
| 无权限态 | `App.vue` `denied` | 四个域读权限全无时展示「当前账号没有教育行业包访问权限」并列出所需权限码 |
| 未分配院区态 | `App.vue` 校区为空时 | 提示「未分配院区，请联系管理员」，解释表单为何无校区可选 |

### 1.3 导航分组

```mermaid
flowchart TD
  ROOT[丰麟云教育] --> G1[壹 招生录取 ADMISSION]
  ROOT --> G2[贰 学籍异动 REGISTRAR]
  ROOT --> G3[叁 教务考务 ACADEMIC]
  ROOT --> G4[肆 收费退费 TUITION]
  G1 --> P1[招生漏斗]
  G1 --> P2[招生计划]
  G1 --> P3[报名与审核]
  G1 --> P4[考试与面试]
  G1 --> P5[录取与确认]
  G1 --> P6[报到注册]
  G2 --> P7[学籍花名册]
  G2 --> P8[异动办理]
  G2 --> P9[学期注册]
  G2 --> P10[学籍统计]
  G3 --> P11[课程库]
  G3 --> P12[教学计划]
  G3 --> P13[班级与名单]
  G3 --> P14[排课与课表]
  G3 --> P15[考试安排]
  G4 --> P16[收费项目]
  G4 --> P17[账单管理]
  G4 --> P18[学期出账]
  G4 --> P19[收费台]
  G4 --> P20[批量扣款]
  G4 --> P21[减免奖助]
  G4 --> P22[退费与审批]
  G4 --> P23[欠费催缴]
  G4 --> P24[票据中心]
```

---

## 2. 设计语言与规范

### 2.1 视觉主题

「档案纸 + 松墨绿 + 朱砂印章」：纸张底色承载表单与表格，松墨绿用于主操作与导航，朱砂用于风险与终止态，黄铜色用于提示与数据源标签。

### 2.2 设计令牌（`frontend/apps/edu/src/styles.css`）

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `--edu-ink` | `#16211f` | 主文字 |
| `--edu-body` | `#38443f` | 正文 |
| `--edu-muted` | `#6f7b74` | 次要信息 |
| `--edu-paper` | `#f4f1e8` | 页面底色（叠加 26px 网格纹理） |
| `--edu-card` | `#fffdf8` | 卡片 |
| `--edu-line` | `#d9d2c2` | 分隔线 |
| `--edu-pine` | `#1f4a40` | 主色 / 主按钮 |
| `--edu-vermilion` | `#b1422c` | 危险动作、终止态 |
| `--edu-brass` | `#a17a34` | 提示、数据源标签 |
| `--edu-ok` / `--edu-warn` / `--edu-danger` | `#226a50` / `#946018` / `#a43c2c` | 状态语义 |
| `--edu-display` | Noto Serif SC / Songti SC | 标题字体 |
| `--edu-sans` | PingFang SC / Microsoft YaHei | 正文字体 |
| `--edu-mono` | SF Mono / JetBrains Mono | 单号、金额、错误码 |

字号：正文 13px，行高 1.55；页面标题使用 display 字体；表格内数字与单号使用等宽字体并右对齐。

### 2.3 布局栅格

| 场景 | 结构 |
| --- | --- |
| 列表页 | 页头 + 筛选条 + 统计瓦片（可选）+ 表格 + 分页 |
| 主从页 | 左列表（60%）+ 右详情（40%），窄屏堆叠 |
| 表单页 | 弹窗表单（`ModalDialog`），分组字段，底部主/次按钮 |
| 看板页 | 周课表网格（星期 × 节次），冲突单元朱砂边框 |
| 收银页 | 左侧学号检索 + 账单列表，右侧金额键盘与收款按钮 |

---

## 3. 状态与文案字典

| 状态 | 展示文案 | 色调 |
| --- | --- | --- |
| `DRAFT` | 草稿 | 灰 |
| `PUBLISHED` | 已发布 | 绿 |
| `CLOSED` | 已关闭 | 灰 |
| `SUBMITTED` | 已提交 | 蓝 |
| `UNDER_REVIEW` | 审核中 | 黄 |
| `RETURNED` | 退回补正 | 黄 |
| `REVIEW_PASSED` | 审核通过 | 绿 |
| `EXAM_SCHEDULED` | 已排考试 | 蓝 |
| `REVIEW_REJECTED` | 审核拒绝 | 红 |
| `OFFERED` | 已录取 | 蓝 |
| `CONFIRMED` | 已确认 | 绿 |
| `CHECKED_IN` | 已报到 | 绿 |
| `WAITLISTED` | 候补 | 黄 |
| `CANCELLED` | 已取消 | 灰 |
| `ISSUED` | 已发放 | 蓝 |
| `ACCEPTED` | 已接受 | 绿 |
| `DECLINED` / `REVOKED` | 已放弃 / 已撤回 | 红 |
| `EXPIRED` | 已过期 | 灰 |
| `PENDING` | 待处理 | 黄 |
| `DEFERRED` | 已延期 | 黄 |
| `PRE_ENROLLED` / `ENROLLED` / `SUSPENDED` | 预注册 / 在籍 / 休学 | 蓝 / 绿 / 黄 |
| `WITHDRAWN` | 退学 | 红 |
| `GRADUATED` / `COMPLETED` / `INCOMPLETE` | 已毕业 / 已结业 / 肄业 | 绿 / 绿 / 灰 |
| `UNREGISTERED` / `REGISTERED` / `EXEMPT` | 未注册 / 已注册 / 免注册 | 黄 / 绿 / 灰 |
| `CLEAR` / `PARTIAL` / `ARREARS` | 已缴清 / 部分缴费 / 欠费 | 绿 / 黄 / 红 |
| `PENDING_APPROVAL` / `APPROVED` / `EFFECTIVE` / `REJECTED` | 待审批 / 已通过 / 已生效 / 已驳回 | 黄 / 绿 / 绿 / 红 |
| `APPLIED` | 已落账 | 绿 |
| `OPEN` | 开放 | 绿 |
| `ADJUSTED` | 已调课 | 黄 |
| `NONE` / `DETECTED` / `RESOLVED` / `SKIPPED_EAM_UNAVAILABLE` | 无冲突 / 检测到冲突 / 已解决 / 教室未校验 | 绿 / 红 / 绿 / 黄 |
| `PLANNED` / `FINISHED` | 已计划 / 已结束 | 蓝 / 灰 |
| `PAID` / `PARTIALLY_PAID` / `OVERDUE` | 已缴清 / 部分缴费 / 已逾期 | 绿 / 黄 / 红 |
| `REFUNDING` / `REFUND_PENDING` | 退费中 / 退款处理中 | 黄 |
| `PARTIALLY_REFUNDED` / `REFUNDED` | 部分退费 / 已退费 | 黄 / 灰 |
| `SUCCESS` / `FAILED` / `CLOSED` / `REVERSED` | 成功 / 失败 / 已关闭 / 已冲正 | 绿 / 红 / 灰 / 灰 |
| `MANUAL` / `RED_FLUSHED` / `RED_FLUSH_FAILED` | 手工票号 / 已红冲 / 红冲失败 | 黄 / 灰 / 红 |
| `RUNNING` / `COMPLETED`（批次） | 进行中 / 已完成 | 蓝 / 绿 |

映射实现：`frontend/apps/edu/src/constants.js` 的 `LABELS` 与 `TONE_BY_STATUS`，展示统一走 `statusLabel()` / `statusTone()` 与 `StatusPill`。

---

## 4. 页面清单（24 页）

| # | 页签 key | 名称 | 组件文件 | 入口权限 |
| --- | --- | --- | --- | --- |
| 1 | `admission-funnel` | 招生漏斗 | `views/admission/AdmissionFunnelView.vue` | `edu:admission:read` |
| 2 | `admission-plans` | 招生计划 | `views/admission/AdmissionPlansView.vue` | `edu:admission:read` |
| 3 | `admission-applications` | 报名与审核 | `views/admission/ApplicationsView.vue` | `edu:admission:read` |
| 4 | `admission-exams` | 考试与面试 | `views/admission/AdmissionExamsView.vue` | `edu:admission:read` |
| 5 | `admission-offers` | 录取与确认 | `views/admission/OffersView.vue` | `edu:admission:read` |
| 6 | `admission-enrollments` | 报到注册 | `views/admission/EnrollmentsView.vue` | `edu:admission:read` |
| 7 | `student-roster` | 学籍花名册 | `views/student/StudentRosterView.vue` | `edu:student:read` |
| 8 | `student-changes` | 异动办理 | `views/student/StudentChangesView.vue` | `edu:student:read` |
| 9 | `student-register` | 学期注册 | `views/student/StudentRegisterView.vue` | `edu:student:status` |
| 10 | `student-stats` | 学籍统计 | `views/student/StudentStatsView.vue` | `edu:student:read` |
| 11 | `academic-courses` | 课程库 | `views/academic/CoursesView.vue` | `edu:academic:read` |
| 12 | `academic-plans` | 教学计划 | `views/academic/TeachingPlansView.vue` | `edu:academic:read` |
| 13 | `academic-classes` | 班级与名单 | `views/academic/ClassesView.vue` | `edu:academic:read` |
| 14 | `academic-schedule` | 排课与课表 | `views/academic/ScheduleBoardView.vue` | `edu:academic:read` |
| 15 | `academic-exams` | 考试安排 | `views/academic/AcademicExamsView.vue` | `edu:academic:read` |
| 16 | `finance-fee-items` | 收费项目 | `views/finance/FeeItemsView.vue` | `fin:education:read` |
| 17 | `finance-bills` | 账单管理 | `views/finance/BillsView.vue` | `fin:education:read` |
| 18 | `finance-bill-batch` | 学期出账 | `views/finance/BillBatchView.vue` | `fin:education:bill` |
| 19 | `finance-payment` | 收费台 | `views/finance/PaymentDeskView.vue` | `fin:education:read` |
| 20 | `finance-deduct` | 批量扣款 | `views/finance/DeductView.vue` | `fin:education:bill` |
| 21 | `finance-reductions` | 减免奖助 | `views/finance/ReductionsView.vue` | `fin:education:read` |
| 22 | `finance-refunds` | 退费与审批 | `views/finance/RefundsView.vue` | `fin:education:read` |
| 23 | `finance-arrears` | 欠费催缴 | `views/finance/ArrearsView.vue` | `fin:education:read` |
| 24 | `finance-invoices` | 票据中心 | `views/finance/InvoicesView.vue` | `fin:education:read` |

---

## 5. 逐页规格

> 通用四问：**给谁用**（角色）、**看什么**（首屏信息）、**做什么**（主操作与门禁）、**错了怎么办**（空态与错误）。

### 5.1 招生漏斗

| 项 | 规格 |
| --- | --- |
| 角色 | 招生专员、招生办主任、校领导（只读） |
| 首屏 | 顶部五段计数瓦片（报名 / 审核通过 / 已发录取 / 缴费确认 / 已报到）+ 转化率；下方按渠道拆分表格 |
| 主操作 | 按计划、学年切换；点击瓦片下钻到对应列表页 |
| 门禁 | 仅 `edu:admission:read`；无写权限不显示任何写按钮 |
| 数据源 | `GET /api/edu/admissions/funnel?planId=&schoolYear=` |
| 空态 | 「当前筛选条件下暂无报名数据，请确认计划已发布且在报名窗口内」 |

### 5.2 招生计划

| 项 | 规格 |
| --- | --- |
| 首屏 | 学年/批次/校区/专业/层次/计划数/已发放/已确认/剩余/报名窗口/状态 |
| 主操作 | 新建、编辑、发布、关闭 |
| 门禁 | `planActionState`：发布仅 `DRAFT` 可点，否则提示「计划已发布」；关闭仅 `PUBLISHED` 可点；无 `edu:admission:write` 时按钮隐藏 |
| 关键校验提示 | 计划数 < 已录取+已确认时前端阻止并提示后端口径 |
| 空态 | 「尚无招生计划，先创建学年批次计划」 |

### 5.3 报名与审核

| 项 | 规格 |
| --- | --- |
| 首屏 | 报名号、考生、证件掩码、志愿、渠道、成绩、状态、提交时间 |
| 主操作 | 审核（通过 / 退回 / 拒绝）、录成绩、取消 |
| 门禁 | `applicationActionState`：审核仅 `SUBMITTED/UNDER_REVIEW/RETURNED`；录成绩仅 `REVIEW_PASSED/EXAM_SCHEDULED/UNDER_REVIEW`；终态不可取消 |
| 详情 | 右侧抽屉展示考生信息（掩码）、审核留痕时间线、录取引用 |
| 错误 | `FL220202` 重复报名提示「该考生在本计划已有有效报名：APL…」 |

### 5.4 考试与面试

| 项 | 规格 |
| --- | --- |
| 首屏 | 场次号、类型、日期、时段、地点、容量/已报名、监考、状态 |
| 主操作 | 新建场次、发布；成绩在报名页录入 |
| 门禁 | 仅 `edu:admission:write`；容量已满时新建提示改用其他场次 |
| 空态 | 「尚未安排考试场次」 |

### 5.5 录取与确认

| 项 | 规格 |
| --- | --- |
| 首屏 | 录取号、报名号、专业、层次、定金、确认截止、缴费金额、状态 |
| 主操作 | 批量发录取、确认（需填线下缴费单号）、放弃、撤回 |
| 门禁 | `offerActionState`：确认/放弃仅 `ISSUED`；撤回仅 `ISSUED/ACCEPTED`；发录取需 `edu:admission:offer` |
| 关键提示 | 确认弹窗提示「线下缴费确认必须填写缴费凭证号（manualPaymentNo）」；撤回提示名额将回退 |
| 错误 | `FL220205` 提示「录取通知已过期、已撤回或已放弃，请重新申请」 |

### 5.6 报到注册

| 项 | 规格 |
| --- | --- |
| 首屏 | 报到号、报到校区/院系/专业、班级、报到时间、学号、状态 |
| 主操作 | 报到（生成学籍）、保留入学资格 |
| 门禁 | `enrollmentActionState`：`defer`/`checkin` 仅 `PENDING`；本页 90% 场景为「从录取单发起报到」 |
| 关键提示 | 报到前提示「报到将同时生成学籍档案与首学期快照，且不可重复」 |
| 错误 | `FL220601`「录取未缴费确认，不能报到」 |

### 5.7 学籍花名册

| 项 | 规格 |
| --- | --- |
| 首屏 | 学号、姓名、性别、校区、院系、专业、年级、班级、学籍状态、注册状态、费用状态 |
| 主操作 | 筛选、查看学籍卡、下载学籍卡 PDF、发起异动、毕业办理 |
| 门禁 | 写操作需 `edu:student:write` / `edu:student:status`；下载 PDF 记录审计 |
| 详情 | 四块状态卡（学籍 / 注册 / 费用 / 异动），下方学期快照与异动时间线 |
| 敏感 | 证件与手机号默认掩码，明文需字段权限（当前未实现明文查看，见 [08](08-安全评估报告.md) R-05） |

### 5.8 异动办理

| 项 | 规格 |
| --- | --- |
| 首屏 | 异动号、学号、类型、生效日期、原/新专业班级、审批状态、申请人 |
| 主操作 | 新建异动、审批（通过/驳回）、撤销 |
| 门禁 | `statusChangeState`：审批仅 `PENDING`；撤销仅 `DRAFT/PENDING/APPROVED` |
| 表单联动 | 选择类型后动态显示必填项（转专业→新专业；休学→原因+预计复学日；退学→退学原因；延长学制→目标学期） |
| 提示 | 「未来生效日将在到期日自动生效，且只生效一次」 |

### 5.9 学期注册

| 项 | 规格 |
| --- | --- |
| 首屏 | 注册范围选择（校区/年级/专业/班级/指定学生）+ 预统计人数与欠费人数 |
| 主操作 | 批量注册、单笔注册、特批（`ignoreFeeGate`） |
| 门禁 | 需 `edu:student:status`；特批开关仅该权限可见；学期关闭时按钮禁用并提示 |
| 结果 | 展示 `total/succeeded/failed` 与失败明细（学号 + 错误码 + 原因） |
| 错误 | `FL220611`「欠费未清，注册被拦截（特批需 ignoreFeeGate）」 |

### 5.10 学籍统计

| 项 | 规格 |
| --- | --- |
| 首屏 | 总量 + 按状态/院系/专业/年级/班级分布 + 学期注册状态分布 |
| 主操作 | 切换学期、校区；下钻到花名册 |
| 门禁 | `edu:student:read`，只读 |
| 空态 | 「当前学期暂无学籍数据」 |

### 5.11 课程库

| 项 | 规格 |
| --- | --- |
| 首屏 | 课程编码、名称、学分、总学时/理论/实践、类型、考核方式、院系、启用状态 |
| 主操作 | 新建、编辑、启停用 |
| 门禁 | `edu:academic:write`；只读用户隐藏 |
| 校验提示 | 理论 + 实践 ≠ 总学时即时提示（后端 `FL220121`） |

### 5.12 教学计划

| 项 | 规格 |
| --- | --- |
| 首屏 | 计划号、学期、专业、年级、课程、学分、总学时、周学时、起止周、周模式、考核、状态 |
| 主操作 | 新建、审批（通过/驳回） |
| 门禁 | `teachingPlanActionState`：审批仅 `DRAFT/PENDING`；实际后端仅 `PENDING` 可审，前端对 `DRAFT` 的提示以服务端为准 |
| 提示 | 「审批通过后才能创建教学班」 |

### 5.13 班级与名单

| 项 | 规格 |
| --- | --- |
| 首屏 | 班级号、名称、类型（行政/教学）、学期、课程/教师、校区、容量/人数、状态、发布状态 |
| 主操作 | 新建、编辑、编入/移出学生 |
| 门禁 | `classActionState`：`CLOSED` 不可编辑；人数达容量禁止编入并提示「请先调整容量」 |
| 名单面板 | 右侧展示学生列表，支持批量添加、移除；单次 ≤500 |
| 错误 | `FL220621`「学生不在籍或不在本校区」 |

### 5.14 排课与课表

| 项 | 规格 |
| --- | --- |
| 布局 | 星期（周一–周日）× 节次（1–12）网格，单元显示课程/教师/教室/周模式 |
| 主操作 | 新增排课、批量排课、冲突试算、调课、代课、停课、发布/撤回发布 |
| 门禁 | `scheduleActionState`：`CANCELLED` 不可操作；`ADJUSTED` 且有 `supersededBy` 时提示「请在替代记录上操作」；学期关闭时全部禁用 |
| 发布门禁 | `schedulePublishState`：存在 `DETECTED` 冲突则拦截；存在 `SKIPPED_EAM_UNAVAILABLE` 时允许但警告「存在教室占用未校验记录，发布后需人工确认」 |
| 冲突反馈 | 冲突单元朱砂描边 + 侧栏列出 `conflicts[]`（维度、冲突单号、周次、说明）；提交被拒时 Toast 显示 `FL220221` |
| 视觉 | 周次筛选器（第 N 周）联动隐藏非当周课程；单双周课程以图标区分 |

### 5.15 考试安排

| 项 | 规格 |
| --- | --- |
| 首屏 | 考试号、学期、课程、班级、类型、日期、时间、考场、监考、人数、状态 |
| 主操作 | 新增、发布、取消、结束 |
| 门禁 | `examActionState`：发布仅 `PLANNED`；取消仅 `PLANNED/PUBLISHED`；需 `edu:academic:exam` |
| 错误 | `FL220225` 提示具体冲突对象（考场/班级/监考/课表） |

### 5.16 收费项目

| 项 | 规格 |
| --- | --- |
| 首屏 | 项目编码、名称、收费类型、学期、层次、专业、金额、票据类型、可减免、退费规则、生效区间、状态 |
| 主操作 | 新建、编辑 |
| 门禁 | `fin:education:write`；只读隐藏 |
| 提示 | 专业留空表示全专业适用（落库空串参与唯一键） |

### 5.17 账单管理

| 项 | 规格 |
| --- | --- |
| 首屏 | 账单号、学号、校区、学期、类型、应收/减免/已收/已退、状态、缴费状态、到期日 |
| 主操作 | 查看明细、收款、作废、重算 |
| 门禁 | `billActionState`：已收款禁作废；`PAID/REFUNDED/CANCELLED` 隐藏收款 |
| 详情 | 明细行表格 + 缴费流水 + 减免单 + 退费单四段，金额右对齐等宽 |
| 错误 | `FL240222`「账单已有收款，不能作废，请走退费」 |

### 5.18 学期出账

| 项 | 规格 |
| --- | --- |
| 首屏 | 出账范围（学期/校区/年级/专业/班级/指定学生）+ 预统计人数 |
| 主操作 | 试算（dryRun 语义：先统计再提交）、提交批次、查看批次结果 |
| 门禁 | `fin:education:bill` |
| 结果面板 | `total/succeeded/skipped/failed/totalAmount/elapsedMs`，失败明细可展开 |
| 提示 | 「已有同学期账单的学生将跳过，不会重复出账」 |

### 5.19 收费台

| 项 | 规格 |
| --- | --- |
| 布局 | 左：学号/姓名检索框 + 学生账单列表；右：收款面板 |
| 首屏 | 学号、姓名、应收、已收、待收、状态；收款渠道选择（现金/POS/银行转账/聚合支付） |
| 主操作 | 收款、开具收据、冲正 |
| 门禁 | 收款需 `fin:education:write`；冲正需 `fin:education:bill` |
| 键盘流 | 回车检索 → 选中账单 → 输入金额 → 回车提交，减少鼠标操作 |
| 错误 | `FL240223` 超额提示「缴费金额超过应收余额 X」；重复流水号直接返回原单并提示「该流水已入账」 |

### 5.20 批量扣款

| 项 | 规格 |
| --- | --- |
| 首屏 | 批次号、学期、范围、应扣笔数、金额、已提交、状态、失败笔数 |
| 主操作 | 生成代扣批次、失败重试、导出失败明细 |
| 门禁 | `fin:education:bill` |
| 明确提示 | 「本功能仅生成代扣指令，银行/聚合支付渠道需另行对接（当前未交付直连）」 |

### 5.21 减免奖助

| 项 | 规格 |
| --- | --- |
| 首屏 | 减免号、学号、学期、类型、金额/比例、关联账单、状态、审批链 |
| 主操作 | 登记、审批落账 |
| 门禁 | `reductionActionState`：审批仅 `PENDING_APPROVAL`；需 `fin:education:write` |
| 提示 | 学费减免直接 `APPLIED` 并触发账单重算；缓缴置 `DEFERRED` |

### 5.22 退费与审批

| 项 | 规格 |
| --- | --- |
| 首屏 | 退费号、学号、账单、类型、算法、基数、比例、应退、扣减、审批进度（第 n/N 级）、状态 |
| 主操作 | 试算、提交、审批（通过/驳回）、确认打款、重试 |
| 门禁 | `refundActionState`：审批仅 `PENDING_APPROVAL` 且有审批权限；确认打款仅 `APPROVED`；重试仅 `FAILED`；申请人自审由服务端拒绝 |
| 关键展示 | 审批链时间线（审批人、意见、时间）、原路退回账户后四位、票据红冲动作 |
| 错误 | `FL240421`「无收费/退费权限或越权访问」；`FL240224`「退费金额不得超过可退金额 X」 |

### 5.23 欠费催缴

| 项 | 规格 |
| --- | --- |
| 首屏 | 欠费总额、欠费人数、账龄分桶（0–30 / 31–60 / 61–90 / 90+）、明细列表 |
| 主操作 | 按账龄筛选、导出、跳转收费台 |
| 门禁 | `fin:education:read` |
| 空态 | 「当前学期无欠费学生」 |

### 5.24 票据中心

| 项 | 规格 |
| --- | --- |
| 首屏 | 缴费单号、账单号、票据类型、票号、状态、开具时间、失败原因 |
| 主操作 | 开票（登记）、红冲、补录票号 |
| 门禁 | `invoiceActionState`：开票仅成功且未开票；红冲仅 `ISSUED/MANUAL`，需 `fin:education:refund` |
| 降级提示 | 「票据连接器未配置，已转手工登记（MANUAL）」；红冲提示「请人工红冲」 |

---

## 6. 交互与门禁规则

| 规则 | 实现 |
| --- | --- |
| 入口按权限隐藏 | `visibleTabs` 过滤，无权限页签不渲染 |
| 按钮三态 | `ALLOWED`（可点）/`blocked`（显示但禁用 + 原因 tooltip）/`hidden`（不渲染） |
| 原因可读 | `permissions.js` 每个决策返回中文 `reason`，如「仅待审批异动可审批」 |
| 服务端优先 | 前端门禁仅为体验优化，最终以服务端 `FLxxxxxx` 为准 |
| 失败提示 | `describeError` 统一拼接「消息 · 错误码 · requestId」，便于客服定位 |
| 破坏性操作 | 作废、撤回、停课、冲正、红冲均二次确认并要求填写原因 |
| 幂等键 | 前端对每个提交动作生成 `Idempotency-Key`（含业务主键），重复点击不产生重复单据 |

---

## 7. 空态、加载与错误

| 场景 | 展示 |
| --- | --- |
| 列表空 | 表格内置空态行 + 一句引导（如「先创建招生计划」） |
| 首次加载 | 表格骨架行；主数据加载失败时 Toast「主数据加载失败：…」 |
| 无权限 | 整页提示所需权限码清单 |
| 未分配校区 | 顶部提示条 + 校区下拉为空 + 说明如何申请 |
| 业务冲突 | 表单内联错误（字段级）+ Toast（单号级），冲突类附明细列表 |
| 网络失败 | Toast「请求失败 · 错误码 · requestId」，保留表单内容可重试 |

---

## 8. 响应式与可访问性

| 项 | 规格 |
| --- | --- |
| 容器查询 | `.edu-app` 设置 `container-type: inline-size`，按容器宽度切换主从布局为堆叠 |
| 最小宽度 | 表格横向滚动，不压缩列宽；金额列禁止换行 |
| 键盘 | 弹窗内 Tab 焦点闭环，Esc 关闭；收费台支持回车串联操作 |
| 语义 | 导航使用 `nav` + `aria-label`，Toast 容器 `aria-live="polite"`，状态使用文字而非仅颜色 |
| 对比度 | 正文 `#38443f` on `#f4f1e8`，满足 WCAG AA；状态色均配文字标签 |

---

## 9. 组件清单

| 组件 | 文件 | 职责 |
| --- | --- | --- |
| `AppHeader` | `components/AppHeader.vue` | 租户/用户、学期与校区切换、演示视角、数据源标签、无权限态 |
| `DataTable` | `components/DataTable.vue` | 列定义、空态、行点击、加载态 |
| `ModalDialog` | `components/ModalDialog.vue` | 表单弹窗、焦点管理、底部按钮 |
| `PaginationBar` | `components/PaginationBar.vue` | 页码、每页条数 |
| `StatTile` | `components/StatTile.vue` | 指标瓦片（漏斗、统计、欠费） |
| `StatusPill` | `components/StatusPill.vue` | 状态徽标（文字 + 色调） |

组合式复用：`composables.js`（列表加载、分页、提交、Toast 封装）、`format.js`（金额/日期/掩码）、`meta.js`（主数据字典注入）、`api.js`（真实接口与 mock 双通道）。

---

## 10. 变更记录

| 版本 | 日期 | 修订人 | 变更内容 |
| --- | --- | --- | --- |
| V1.0.0 | 2026-12-22 | 业务域产品组 | 首次发布：24 页逐页规格、设计令牌、状态文案字典、门禁规则与组件清单 |
