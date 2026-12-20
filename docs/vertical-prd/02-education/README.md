# 02 · 教育招生-学籍-教务-收费闭环 MVP（education）

> 套件：`education`（候选，B2 批次）｜闭环：招生报名 → 审核/录取 → 缴费 → 学籍注册 → 排课/课表 → 收费退费
> 交付形态：EDU 独立域（`fl-biz-edu`，独立库）+ FIN 教育扩展包（`fl-biz-fin`）+ 票据/代扣连接器（iPaaS Worker）
> 边界：只做**招生、学籍、教务排课、教育收费**四段核心闭环；在线教学、一卡通、实训室预约、科研、全量监管上报不做。
> 统一约定：[00-common-contract.md](../00-common-contract.md)｜契约：[contracts/education.openapi.yaml](../contracts/education.openapi.yaml)

---

## 1. 目标与边界

### 1.1 目标客户与规模

| 客户类型 | 规模 | 说明 |
| --- | --- | --- |
| 职业院校（中职/高职） | 3000-20000 学生，1-5 校区 | 首选。招生季节性极强、收费批次集中，Excel + 老教务替换意愿最强 |
| 民办高校 / 独立学院 | 5000-20000 学生 | 学年制为主、学分制为辅，排课与收费规则可通过配置承载 |
| 教育集团（含 K12 校区群） | 多校区 10000+ 学生 | 需要校区级数据范围、集团口径招生与学费收入报表 |
| 大型培训机构 / 企业大学 | 3000-10000 学员 | 学籍口径简化为「学员档案」，招生—缴费—排课—退费闭环与院校一致 |

明确不面向：双一流高校的**全量教务替换**（选课、学分制复杂规则、研究生培养、学位授予流程不在 MVP）。

### 1.2 闭环范围

```
招生计划 → 考生报名 → 资料审核 → 考试/面试 → 录取通知 → 缴费确认(定金/首期) → 报到注册
   → 学籍注册(在籍) → 学期注册 → 教学计划 → 教学班 → 排课/课表 → 考试安排
   → 学期账单 → 批量扣款/窗口缴费 → 减免(奖助) → 欠费催缴 → 退费审批(原路退回) → 财政票据/红冲
   → 家校通知(OAC-V01，P1) / 成绩(EDU-V04，P1) / 数据集(BI-V01，P1)
```

三个「一」原则（MVP 承诺）：

1. **一条主链**：报名单是唯一入口，报到后一次生成学籍与首期账单，避免「招生台账 / 学籍台账 / 收费台账」三套并行。
2. **一套主键**：`studentId`（`stu_`）在 EDU 域内是唯一学生标识；报名阶段用 `applicationId`（`apl_`），报到时建立映射并写入 `edu_student.external_ref`。
3. **一份金额事实**：学费金额只在 `fin_edu_bill_line` 落库，EDU 侧只保存引用（`billId`、`paymentStatus` 快照），禁止 EDU 自建金额。

### 1.3 明确不做（售前必须书面声明）

| 不做 | 原因 | 客户侧替代 |
| --- | --- | --- |
| 在线教学（直播/点播、作业、测验、学习进度） | 属教育平台能力，`education-platform` 连接器仅预留、MVP 不实现 | 对接第三方教学平台，只回写状态 |
| 校园一卡通（消费、门禁、图书馆借阅） | 需硬件与卡账户体系 | 对接一卡通厂商，EAM 门禁只做通行权限 |
| 实训室/实验室设备预约排期 | EAM-02 房间预约不能替代设备排期 | 保留 EAM 会议/教室预约，实训室走线下 |
| 科研管理、督导评估、职称评审 | 不在教育 MVP 范围 | PM-01/02 项目与工时 + OAC 档案 |
| 教育主管部门全量上报（学籍/资助/办学条件） | 报表模板与接口按省差异极大，属 BI-V02（P2） | 导出标准模板 + 人工报送，留痕 |
| 学分制选课、绩点与成绩单 | EDU-V04 为 P1，本文档不定义 | 预留 `edu_class.student_count` 与成绩表挂接点 |
| 自建题库/阅卷/在线考试 | 非教务核心 | 只做**考试安排与监考**，成绩由 EDU-V04 或导入 |

---

## 2. 模块与文档

| 模块 | 文档 | 交付形态 | 优先级 | 依赖单元 | core 能力 |
| --- | --- | --- | --- | --- | --- |
| EDU-V03 招生与录取 | [EDU-V03-admission.md](EDU-V03-admission.md) | DOM（`fl-biz-edu`） | P0 | P1-11 线索、FIN-V02、EDU-V02 | `admission.enroll` |
| EDU-V02 学籍与异动 | [EDU-V02-student-status.md](EDU-V02-student-status.md) | DOM（`fl-biz-edu`） | P0 | P0-2 组织、FIN-V02、EDU-V03 | `student.status` |
| EDU-V01 教务排课与考务 | [EDU-V01-academic-scheduling.md](EDU-V01-academic-scheduling.md) | DOM（`fl-biz-edu`） | P0 | P0-2、P2-16 设施空间、EDU-V02 | `academic.scheduling` |
| FIN-V02 教育收费与退费 | [FIN-V02-tuition.md](FIN-V02-tuition.md) | EXT（宿主 `fl-biz-fin`） | P0 | P1-3 应收、P0-4 总账、P1-6 税务、EDU-V02 | `tuition.billing` |

MVP 内的 P1 依赖（不在本文档细化，只登记接口与事件衔接）：`EDU-V04` 成绩与教学评价、`OAC-V01` 家校沟通、`BI-V01` 招生/学费数据集、`PLT-V02` 数据范围、`PLT-V01` 套件安装、`PLT-V03` 敏感字段。

域边界与 SoR：

| 数据 | SoR | 副本/引用方 |
| --- | --- | --- |
| 学生、学籍、异动、毕业 | EDU（`edu_student*`） | FIN（账单/退费校验）、BI、OAC（家校） |
| 报名、录取、报到 | EDU（`edu_application`/`edu_offer`/`edu_enrollment`） | CRM（线索转化回写）、BI |
| 课程、教学班、排课、考试 | EDU（`edu_course`/`edu_class`/`edu_schedule`） | 教师端、学生端课表、OAC 通知 |
| 教室、楼宇、容量 | EAM（P2-16） | EDU **只读引用** `room_id` + 容量快照，不写 EAM |
| 收费项目、账单、缴费、退费、减免 | FIN（`fin_edu_*`） | EDU 只存 `billId`/`paymentStatus` 快照 |
| 教职工、院系、校区 | HCM（P0-2） | EDU 只存 ID + 名称冗余 |

---

## 3. 角色与权限矩阵

角色码分两类：**复用 IAM 既有角色**与**新增行业角色（新增，待 IAM 落库）**。行业岗位名仅作展示映射，授权以 `role_code` 为准。

| role_code | 来源 | 行业岗位 | 核心权限 | 数据范围 |
| --- | --- | --- | --- | --- |
| `TENANT_ADMIN` | 既有 | 信息中心管理员 | 全部（含配置与字典） | 全校区 |
| `FINANCE_MANAGER` | 既有（新增 4 个权限） | 财务主任 / 收费主管 | `fin:education:read/write/bill/refund`、`fin:ar:read` | 全校区 |
| `FINANCE_ACCOUNTANT` | 既有（新增 4 个权限） | 收费员 / 出纳 | `fin:education:read/write/bill/refund` | 本校区收费窗口 |
| `EDU_ADMISSION_OFFICER` | 新增，待 IAM 落库 | 招生专员 / 招生办干事 | `edu:admission:read/write/offer/confirm` | 本校区 + 本人渠道 |
| `EDU_REGISTRAR` | 新增，待 IAM 落库 | 学籍管理员 | `edu:student:read/write/status`、`edu:admission:read/confirm` | 本院系（默认全校区只读） |
| `EDU_ACADEMIC_AFFAIRS` | 新增，待 IAM 落库 | 教务管理员 / 排课员 | `edu:academic:read/write/schedule/exam`、`edu:student:read` | 本校区 |
| `EDU_TEACHER` | 新增，待 IAM 落库 | 任课教师 | `edu:academic:read`、`edu:student:read`（限本人教学班） | 本人授课班级 |
| `EDU_CLASS_ADVISOR` | 新增，待 IAM 落库 | 班主任 / 辅导员 | `edu:student:read`、`edu:academic:read`、`edu:admission:read` | 本人所带班级 |
| `SALES_REP` / `SALES_MANAGER` | 既有 | 招生顾问 / 招生办主任 | `crm:lead:read/write`（线索侧）、`edu:admission:read`（只读漏斗） | 本人/本团队渠道 |
| 学生 / 家长（C 端） | 新增，待 IAM 落库 | 考生、在校生、监护人 | 自助报名、查缴费、查课表（仅本人/本人子女） | 本人 |

权限码清单（本闭环新增，须登记 IAM 后方可写入套件清单）：

```
edu:admission:read   edu:admission:write   edu:admission:offer   edu:admission:confirm
edu:student:read     edu:student:write     edu:student:status
edu:academic:read    edu:academic:write    edu:academic:schedule  edu:academic:exam
fin:education:read   fin:education:write   fin:education:bill     fin:education:refund
```

敏感字段可见性（学生与监护人属未成年人信息，按 `00-common-contract.md` §7.3 处理）：

| 字段 | 存储 | 默认展示 | 可见角色 | 附加约束 |
| --- | --- | --- | --- | --- |
| 证件号 `id_card` | 密文 + `id_card_hash` 盲索引 | 掩码 `3***********1234` | `EDU_REGISTRAR`、`EDU_ADMISSION_OFFICER`（本校区）、`TENANT_ADMIN` | 明文查看走 PLT-V03 字段权限 + 访问审计 |
| 手机号 `phone` | 密文 + `phone_hash` | 掩码 `138****5678` | 同上 + `EDU_CLASS_ADVISOR`（本班） | 导出需审批 |
| 监护人姓名/电话 | 密文 | 掩码 | `EDU_CLASS_ADVISOR`、`EDU_REGISTRAR` | 家长端仅见本人子女 |
| 家庭住址、银行卡 | 密文 | 不展示 | `FINANCE_MANAGER` | 退费原路退回只展示后四位 |

---

## 4. 端到端主流程（G0 演示链路）

| # | 角色 | 动作 | 系统 | 事件 |
| --- | --- | --- | --- | --- |
| 1 | 招生专员 | 创建并发布招生计划（学年/批次/校区/专业/计划数/学费标准） | 计划 `PUBLISHED`，开放报名入口，写 `edu_admission_plan` | — |
| 2 | 考生/招生专员 | 提交报名（证件、志愿、材料） | 生成 `edu_application`（`SUBMITTED`），报名号 `APL...`，幂等键 `edu.application:{applicationNo}` | `fl.edu.admission.applied.v1` |
| 3 | 招生专员 | 资料审核（通过/退回补正/拒绝） | 审核留痕 `edu_application_log`，`REVIEW_PASSED`/`RETURNED` | — |
| 4 | 招生专员 | 安排考试/面试并录入成绩 | `edu_admission_exam` 场次与分数，按分数线判定入围 | — |
| 5 | 招生专员 | 发录取通知（占位、设确认截止日） | `edu_offer`（`ISSUED`），扣减计划剩余名额（乐观锁） | `fl.edu.admission.offered.v1` |
| 6 | 考生 | 缴费确认（定金/第一学期学费） | FIN-V02 生成账单 `TBL...` 并收款；`edu_offer` → `ACCEPTED` | `fl.fin.education.bill.issued.v1`、`fl.fin.education.payment.received.v1` |
| 7 | — | 缴费到账回调 | EDU 消费事件，录取 `CONFIRMED`，报名 `CONFIRMED` | `fl.edu.admission.confirmed.v1` |
| 8 | 学籍管理员 | 报到注册 | `edu_enrollment`（`CHECKED_IN`）→ 创建 `edu_student`（`ENROLLED`）+ `edu_student_status` 首学期快照 | `fl.edu.student.registered.v1` |
| 9 | 学籍管理员 | 学期注册 / 异动（转专业、休学、复学、退学） | `edu_status_change` 审批 → 按 `effectiveDate` 生效，状态快照追加 | `fl.edu.student.status_changed.v1` |
| 10 | 教务管理员 | 维护课程与教学计划，生成教学班，排课 | 三唯一冲突检测通过后生成 `edu_schedule`（`DRAFT`） | — |
| 11 | 教务管理员 | 发布课表 / 安排考试 | 按班级、教师、学生三视图出课表；`edu_exam` 安排监考 | `fl.edu.schedule.published.v1`、`fl.edu.exam.arranged.v1` |
| 12 | 财务/收费员 | 学期批量出账 → 批量扣款/窗口缴费 → 减免 → 欠费催缴 | `fin_edu_bill`/`fin_edu_payment`/`fin_edu_reduction`；`< 5 分钟` 出 3000+ 账单 | `fl.fin.education.bill.issued.v1`、`fl.fin.education.payment.received.v1` |
| 13 | 财务/学籍管理员 | 退学/休学触发退费审批，按课时或学期比例折算，原路退回，票据红冲 | `fin_edu_refund` 审批链 + 连接器开票/红冲 | `fl.fin.education.refund.approved.v1` |
| 14 | 学籍管理员 | 毕业审核与发证 | `edu_graduation`（`APPROVED` → `ISSUED`），学籍 `GRADUATED` | `fl.edu.student.graduated.v1` |

时序要点：

- 步骤 6-7 是**跨域最终一致**：FIN 收款成功即出事件，EDU 消费后置录取确认；EDU 不可用时 FIN 侧账单仍可正常出账与收款（不阻断收费），补偿由 EDU 定时任务按 `paymentStatus` 回查。
- 步骤 8 必须在**同一 EDU 本地事务**内完成「报到单状态 + 学生档案 + 首学期学籍快照 + Outbox」，任一步失败整体回滚。
- 步骤 12 的账单生成与扣款是**两个动作**：出账后允许分次缴费、减免后重算，扣款批次失败可重试（幂等键 `deduct:{batchNo}:{studentId}`）。

---

## 5. 口径与边界规则（跨模块）

| 项 | 口径 |
| --- | --- |
| 学年学期 | `term` 统一编码 `{yyyy}-{yyyy}-{1|2}`（如 `2026-2027-1`），`school_year` 为 `2026-2027`；学期是账单、排课、学籍快照的共同维度 |
| 学生主键 | `studentId`（`stu_`）；报名阶段 `applicationId`（`apl_`），报到时建立映射，不允许一个报名生成多个学籍 |
| 学号 | 院校自定义规则（`feature_flag edu.student.no_rule`），默认 `{year}{campusCode}{6 位序列}`，租户内唯一 |
| 金额 | 只认 `numeric(20,4)`；账单应付 = 明细合计 − 减免合计；减免与退费分别留痕，不互相冲抵 |
| 状态双字段 | 所有业务单据区分 `status`（业务状态机）与 `paymentStatus`（`UNPAID/PARTIALLY_PAID/PAID/REFUND_PENDING/REFUNDED`），互不覆盖 |
| 数据范围 | `legal_entity` → `campus` → `department`（院系/教研室）三级；`campus` 为教育域强制维度，越权返回 403 或域内 `FLxx04xx` 码 |
| 学期切换 | 学期关闭后，上一学期账单、课表、学籍快照只读；跨学期查询必须显式传 `term`，缺省取当前学期 |

---

## 6. 套件清单 v2 片段（`education` 2.0.0）

```yaml
suite: { code: education, version: 2.0.0, industry_code: EDUCATION, status: review }
coverage: { covered_units: 29, added_modules: 4 }
capabilities:
  - { code: admission.enroll, module: EDU-V03, required: true, closure: core }
  - { code: student.status, module: EDU-V02, required: true, closure: core }
  - { code: academic.scheduling, module: EDU-V01, required: true, closure: core }
  - { code: tuition.billing, module: FIN-V02, required: true, closure: core }
  - { code: academic.score, module: EDU-V04, required: false, closure: extended, note: P1，本文档不细化 }
  - { code: family.engagement, module: OAC-V01, required: false, closure: extended, note: P1 }
domains:
  - { code: EDU, version: "1.0.x", required: true, isolation: L2 }
  - { code: FIN, version: "1.0.x", required: true, isolation: L2 }
extensions:
  - { code: FIN-V02, version: "1.0.x", required: true, host_domain: FIN, host_version: ">=1.0.0 <2.0.0" }
connectors:
  - { code: e-invoice, version: ">=1.2.0", required: false, capability: invoice.issue, fallback: manual_receipt_no }
  - { code: bank-enterprise, version: ">=1.0.0", required: false, capability: batch.deduct, fallback: offline_payment_entry }
  - { code: aggregate-payment, version: ">=1.0.0", required: false, capability: online.payment, fallback: offline_payment_entry }
  - { code: education-platform, version: ">=0.9.0", required: false, capability: online.teaching, fallback: not_in_mvp }
data_scope:
  dimensions: [legal_entity, campus, department]
compatibility:
  platform: ">=2.4.0 <3.0.0"
  domains: { EDU: ">=1.0.0 <2.0.0", FIN: ">=1.0.0 <2.0.0", HCM: ">=1.0.0 <2.0.0", EAM: ">=1.0.0 <2.0.0" }
```

安装模式：

- `STANDARD`：新院校全闭环（招生 → 学籍 → 教务 → 收费），4 个 core 能力全部交付。
- `BOUNDARY`：客户保留原教务系统，只卖「招生 + 收费 + 学籍镜像」；`EDU-V01` 以课表导入与只读镜像交付，`academic.scheduling` 标 `degraded`，套件状态 `BOUNDARY_ONLY`。
- 两种模式均不得跳过 `APPLY_DATA_SCOPE`（校区/院系）与 `BIND_CONNECTORS`（可标待配置）。

---

## 7. 验收汇总（G1）

| # | 场景 | 期望 | 验证方式 |
| --- | --- | --- | --- |
| E-1 | 3000 学生学期批量出账 | 单批 ≤ 5000 学生，响应 < 5 分钟，账单条数 = 学生数 × 应缴项目数，无遗漏无重复 | 造 3000 学生 × 3 收费项目，计时 + 对账脚本 |
| E-2 | 批量扣款 | 成功率 ≥ 99.5%，失败明细可导出并重试；重试不产生重复扣款/重复入账 | 银行/聚合支付沙箱 + 幂等重放 |
| E-3 | 排课冲突 | 教师/班级/教室三唯一冲突 0；单双周交叉不误报 | 导入 200 门课 × 120 教学班压测，冲突检测结果与人工核对一致 |
| E-4 | 退费可追溯 | 每笔退费可追溯到：申请 → 审批人 → 折算规则 → 原路退回流水 → 票据红冲/手工票号，100% | 抽查 50 笔，链路字段齐全 |
| E-5 | 跨校区越权 | 非本校区数据查询/写入 100% 拦截（403 或域内 `x4xx`） | 越权用例集 100% 通过 |
| E-6 | 学期切换 | 切换后上期数据只读，新期数据不混入；账单/课表/学籍按 `term` 隔离 | 连续跑 2 个学期回归 |
| E-7 | 招生漏斗口径 | 报名→审核通过→录取→缴费确认→报到 各环节计数与明细一致，转化率可复算 | 招生看板与明细导出比对，差异 0 |
| E-8 | 学籍异动生效 | 未来生效日期不提前生效；到期自动生效且只生效一次 | 造 20 条未来生效异动 + 定时任务演练 |
| E-9 | 缴费到账联动 | 收款事件后 60s 内账单、录取确认、学籍欠费标记一致 | 事件延迟监控 + 对账任务 |
| E-10 | 连接器断连 | 票据/代扣不可用时主链（出账、窗口缴费、退费审批）可用，走手工票号/线下登记 | 断网演练 |
| E-11 | 并发报名/占位 | 同一计划最后 1 个名额 50 并发，仅 1 人录取成功，其余返回冲突码，计划剩余名额不为负 | 并发压测 |
| E-12 | 调课留痕 | 每次调课/代课产生新记录与原记录引用，旧记录不可物理删除 | 抽查 30 次调课 |

---

## 8. 风险与降级

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| 学分制/学年制规则差异 | 排课与收费规则不匹配 | 规则模板化（`feature_flag edu.academic.mode = YEAR_CREDIT / CREDIT`），新客户用模板 + 配置，不改代码 |
| 地方财政票据格式差异 | 票据无法开具 | `e-invoice` 连接器 + 票据模板版本化；不可用时手工登记票号并标记 `MANUAL`，退费红冲同步降级为「手工红冲 + 附件」 |
| 银行代扣渠道差异 | 批量扣款不可用 | 支持 `bank-enterprise` 与聚合支付双通道；均不可用时导出扣款文件 + 线下缴费登记 |
| 老教务系统仍在用 | 双写冲突 | `BOUNDARY` 模式：EDU 只做课表/学籍镜像（`src_system` + `synced_at`），明确 SoR 归属 |
| 招生季高并发 | 报名与占位超卖 | 计划名额行乐观锁 + 唯一约束；报名接口按校区限流（`FL220801`） |
| 退费政策不统一 | 少退/多退纠纷 | 折算规则可配置（按课时/按学期比例/全额），试算接口 `POST /api/fin/education/refunds/quote` 先算后批 |
| 学生隐私合规 | 监管风险 | 字段加密 + 脱敏 + 导出审批；家长端仅见本人子女；明细不入 BI 明细层 |
| 数据范围未落地 | 越权风险 | 强依赖 PLT-V02；未开通时套件状态 `BOUNDARY_ONLY`，只允许单校区部署 |
| 教务老师使用习惯 | 上线阻力 | 批量导入（Excel 模板）+ 移动端课表 + 一键发布；排课以「周视图 + 冲突高亮」为主界面 |
