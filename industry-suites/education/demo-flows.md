# 教育行业套件 · 端到端演示流程

演示租户：`tnt_demo`。流程 1–4 为本次 MVP 已交付的招生—学籍—教务—收费闭环；流程 5 为运营管理。
前端入口：`frontend/apps/edu` 挂载 `/apps/edu`，页签 `admission / student / academic`；教育收费入口 `/apps/fin?tab=education`。

## 流程 1：招生报名到录取（EDU-ADM）

- 参与角色：EDU_ADMISSION_OFFICER（招生专员）、SALES_REP（招生顾问）
- 场景：秋季招生计划发布、考生报名、资料审核、考试面试与录取

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 创建并发布招生计划 | 学年/批次/校区/专业/计划数/学费标准 | `/apps/edu?tab=admission` |
| 2 | 考生提交报名 | 报名号 `APL...`，状态 `SUBMITTED` | `/apps/edu?tab=admission` |
| 3 | 资料审核 | 通过/退回补正/拒绝，审核留痕 | `/apps/edu?tab=admission` |
| 4 | 安排考试面试并录入成绩 | 场次与分数，按分数线判定入围 | `/apps/edu?tab=admission` |
| 5 | 发录取通知 | `edu_offer` 状态 `ISSUED`，扣减剩余名额 | `/apps/edu?tab=admission` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| CRM 线索 | EDU-ADM | `fl.crm.lead.converted.v1` | 招生线索转化为报名 |
| EDU-ADM | EDU-FEE | `fl.edu.admission.offered.v1` | 录取触发定金/首期账单 |

验收断言：
- 同一计划最后 1 个名额 50 并发仅 1 人录取成功，剩余名额不为负。
- 报名号租户内唯一，重复提交幂等。
- 招生漏斗各环节计数与明细一致。

已知限制：成绩与学分制选课未交付（G-01）。

## 流程 2：缴费确认到报到注册（EDU-FEE → EDU-STU）

- 参与角色：FINANCE_ACCOUNTANT（收费员）、EDU_REGISTRAR（学籍管理员）
- 场景：录取后缴费确认、报到注册、生成学籍与首期账单

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 生成定金/首期账单 | 账单号 `TBL...`，状态 `UNPAID` | `/apps/fin?tab=education` |
| 2 | 窗口缴费或批量扣款 | 支付流水，账单 `PAID` | `/apps/fin?tab=education` |
| 3 | 缴费到账回调 | 录取 `CONFIRMED`，报名 `CONFIRMED` | 自动 |
| 4 | 报到注册 | 报到单 `CHECKED_IN`，生成学生档案与学号 | `/apps/edu?tab=student` |
| 5 | 首学期学籍快照 | 状态 `ENROLLED`，同步欠费标记 | `/apps/edu?tab=student` |

跨域联动：`fl.fin.education.payment.received.v1` → EDU 确认录取；`fl.edu.student.registered.v1` → EDU-FEE 生成首期账单。

验收断言：
- 缴费到账 60s 内账单、录取确认与学籍欠费标记一致。
- 一个报名只生成一个学籍，不允许重复报到。
- 报到失败时「报到单 + 学生档案 + 学籍快照 + Outbox」整体回滚。

已知限制：财政票据依赖连接器，未就绪时手工登记票号（G-03）。

## 流程 3：排课与考务（EDU-ACA）

- 参与角色：EDU_ACADEMIC_AFFAIRS（教务管理员）、EDU_TEACHER（任课教师）
- 场景：教学计划、教学班、排课、课表发布与考试安排

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 维护课程与教学计划 | 课程、学分、课时 | `/apps/edu?tab=academic` |
| 2 | 生成教学班 | 按专业/年级分班，关联任课教师 | `/apps/edu?tab=academic` |
| 3 | 排课 | 教师/班级/教室三唯一冲突检测通过 | `/apps/edu?tab=academic` |
| 4 | 发布课表 | 班级、教师、学生三视图 | `/apps/edu?tab=academic` |
| 5 | 安排考试 | 考试场次与监考 | `/apps/edu?tab=academic` |

验收断言：教师/班级/教室冲突 0；单双周交叉不误报；调课留痕且旧记录不可物理删除。
已知限制：实训室设备排期未交付（G-07）。

## 流程 4：学期账单到退费（EDU-FEE）

- 参与角色：FINANCE_MANAGER（财务主任）、FINANCE_ACCOUNTANT（收费员）、EDU_REGISTRAR（学籍管理员）
- 场景：学期批量出账、批量扣款、减免、欠费催缴与退学退费

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 学期批量出账 | 3000+ 账单，条数 = 学生数 × 应缴项目数 | `/apps/fin?tab=education` |
| 2 | 批量扣款/窗口缴费 | 扣款批次，失败明细可导出重试 | `/apps/fin?tab=education` |
| 3 | 减免（奖助） | 减免单，账单重算 | `/apps/fin?tab=education` |
| 4 | 欠费催缴 | 欠费名单与通知 | `/apps/fin?tab=education` |
| 5 | 退学/休学触发退费 | 按课时或学期比例折算，原路退回 | `/apps/fin?tab=education` |
| 6 | 票据红冲 | 红冲票号或手工登记 | `/apps/fin?tab=education` |

验收断言：批量出账 < 5 分钟；扣款成功率 ≥ 99.5% 且重试不重复入账；每笔退费可追溯申请、审批人、折算规则与红冲票号。
已知限制：学分制按学分计费规则需配置模板（G-01）。

## 流程 5：师资招聘到算薪与教材采购（HCM→PAY→SCM）

- 参与角色：HR_ADMIN、FINANCE_ACCOUNTANT、PROCUREMENT_MANAGER
- 场景：新教师入职、排班、继续教育与首月算薪；教材采购入库与资产入账

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 招聘需求与 Offer | 教师档案，试讲记录 | `/apps/hcm?tab=recruit` |
| 2 | 排班与打卡 | 教师与行政班次 | `/apps/hcm?tab=attendance` |
| 3 | 继续教育 | 学时学分与证书 | `/apps/hcm?tab=training` |
| 4 | 月度算薪 | 考勤汇总关闭，算薪审批锁定 | `/apps/pay` |
| 5 | 教材请购与入库 | 采购订单、收货入库 | `/apps/scm?tab=purchase` |
| 6 | 教学设备入账与折旧 | 资产卡片、月度折旧凭证 | `/apps/eam` → `/apps/fin` |

验收断言：算薪批次 `LOCKED` 且工资凭证金额一致；教材库存与采购订单一致；折旧凭证金额可复算。
已知限制：教材按班级发放统计未交付（G-08）。
