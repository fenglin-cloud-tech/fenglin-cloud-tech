# 丰麟云枢（Fenglin Cloud Hub）P1 平台底座 + P1 统一工作台 + P3 组织人事 + P5 组织人事×费用联动 + P7 财务会计 + P8 考勤与排班 + P9 固定资产 + P13 合同全生命周期 + P15 薪酬与个税 + P16 协同办公 + P17 招聘与人才 / 绩效与目标 + P21 应收与收入 / 应付与结算 + P23 全面预算 / 税务与发票 + P25 供应链三单元 + P27 客户域三单元 + P29 项目域三单元 + P31 客户域订单与履约 / 会员与营销 + P33 数据域三单元 + P36 制造域工艺与 BOM / 生产计划与排程（P0 八单元收口，丰麟云人力五单元齐备，P1 财务域五单元齐备：总账、应收、应付、预算、税务；供应链域供应商/采购/库存三单元齐备；**客户域客户 360/线索与商机/报价与销售合同/订单与履约/会员与营销五单元齐备**；项目域立项与计划/执行与工时/成本与收入三单元齐备；**数据域经营分析驾驶舱/自助分析与报表/指标与数据资产三单元齐备**；制造域工艺与 BOM（多级 BOM/工艺路线/ECN）与生产计划与排程（MPS/MRP/产能/APS/工单）两单元齐备）

> 企业综合管理操作系统 / 企业数字化中枢
> 架构基线：微服务中台 + 业务域产品矩阵 + 开放 API 生态
> 本仓库在 P0 可运行骨架之上完成底座加固：Flyway 迁移与 PostgreSQL profile、租户 RLS、事务性 Outbox 与事件总线、管理端 MFA、网关租户限流；
> 同时在 `frontend/workbench` 内交付 P1 统一工作台前端（统一待办、消息中心、应用中心与工作台首页），接口契约见 `ecosystem/contracts/openapi/workbench.yaml`。
> P3 在 `backend/domains/hcm` + `frontend/apps/hcm-app` 交付「丰麟云人力·组织人事」业务域：法人/部门/岗位/编制、组织树、员工花名册、入职（同步开通 IAM 账号）/转正/调岗（同步 IAM 组织归属）/离职（停用 IAM 账号）、异动时间线、劳动合同元数据与通讯录，契约见 `ecosystem/contracts/openapi/hcm.yaml`。
> P5 打通「组织人事 × 费用报销」主数据与审批链路：费用域消费 HCM 员工事件并保存员工组织投影，报销单自动带出部门/成本中心/直属上级，审批路由直属上级优先、无上级回退租户管理员/HR 管理员，离职后阻断新报销并在工作台提示。
> P7 在 `backend/domains/fin` + `frontend/apps/fin-app` 交付「丰麟云财务·财务会计」（FL-FIN-03）：会计科目、币种汇率、会计期间、核算维度、期初余额、凭证录入/提交/审核/记账/红冲、期末结转关账与反关账、资产负债表/利润表/现金流量表/科目余额表/明细账；费用报销审批通过自动生成凭证，制单/审核/记账三权分离，契约见 `ecosystem/contracts/openapi/fin.yaml`。
> P8 在 `backend/domains/hcm` + `frontend/apps/hcm-app` 交付「丰麟云人力·考勤与排班」（FL-HCM-02）：班次与排班模板、员工/部门排班、Web/移动打卡（GPS 定位与手工地点、幂等）、我的考勤月历、请假与加班申请及审批、考勤异常申诉与处理、团队出勤看板、月度汇总与月结锁定；月结发布 `fl.hcm.attendance.monthly_closed.v1` 供薪酬核算消费，契约见 `ecosystem/contracts/openapi/hcm.yaml` 的 attendance 部分。
> P9 在 `backend/domains/eam` + `frontend/apps/eam-app` 交付「丰麟云资产·固定资产」（FL-EAM-01）：资产分类与折旧政策、存放地点、资产来源、资产台账（购置登记、领用、退库、调拨、借用、归还、维修、报废处置，全程变更时间线）、折旧试算/计提批次/折旧明细、盘点计划/任务/盘盈盘亏差异处理；计提完成发布 `fl.eam.depreciation.posted.v1`，财务会计消费后生成折旧凭证，契约见 `ecosystem/contracts/openapi/eam.yaml`。
> P13 在 `backend/domains/grc` + `frontend/apps/grc-app` 交付「丰麟云合同·合同全生命周期」（FL-GRC-01）：合同类型、模板/条款库、相对方、合同主档、起草→提交审批→审批→签署→履约→变更/补充→续签/终止→归档状态机、审批与签署记录、履约里程碑、到期/续签提醒与合同看板；关键节点发布 `fl.grc.contract.created/approved/signed/terminated/renewal.due.v1`，契约见 `ecosystem/contracts/openapi/grc.yaml`。
> P15 在 `backend/domains/pay` + `frontend/apps/pay-app` 交付「丰麟云人力·薪酬与个税」（FL-HCM-03）：薪资项目与城市社保公积金配置、专项附加扣除、员工薪资档案、月度算薪批次（试算→提交审批→审批→锁定）、工资表逐人明细、工资条发放与员工自助、累计预扣个税明细、银行代发 CSV；审批通过发布 `fl.pay.payroll.approved.v1` 由财务会计幂等生成工资凭证（借职工薪酬 / 贷社保、公积金、个税、银行存款），工资条发布 `fl.pay.payslip.issued.v1`，契约见 `ecosystem/contracts/openapi/pay.yaml`。
> P16 在 `backend/domains/oac` + `frontend/apps/oac-app` 交付「丰麟云协同·协同办公」（FL-OAC-01）：公告中心（草稿→发布→撤回、置顶、已读回执按人去重）、文档库（目录、版本历史、公开/部门/私有可见性）、会议室与预约（时段冲突检测、参会人回执、会议纪要）、日程（个人/团队）、任务看板（待处理→进行中→待验收→已完成状态机、评论、改派事件）；发布 `fl.oac.announcement.published.v1`、`fl.oac.meeting.created.v1`、`fl.oac.task.assigned.v1`，契约见 `ecosystem/contracts/openapi/oac.yaml`。
> P0 收口：应用中心八个单元（费用报销、组织人事、考勤与排班、财务会计、固定资产、合同全生命周期、薪酬与个税、协同办公）全部可启动并走真实 `/api/**` 接口；「登录 → 选租户 → 工作台 → 应用中心 → 业务域 → 管理端审计」主链保持不变。
> P17 在 `backend/domains/hcm` + `frontend/apps/hcm-app` 补齐「丰麟云人力·招聘与人才」（FL-HCM-03）与「丰麟云人力·绩效与目标」（FL-HCM-04）：招聘需求 → 候选人管道 → 面试与反馈 → Offer 审批/接受 → 转员工（同时开通 IAM 账号并回写花名册）；绩效周期 → 目标与 OKR → 自评/上级评/互评 → 校准 → 关闭并生成结果。应用中心新增 `fl-hcm-recruit`「招聘与人才」`/apps/hcm?tab=recruit` 与 `fl-hcm-perf`「绩效与目标」`/apps/hcm?tab=performance`，丰麟云人力自此组织人事、考勤与排班、招聘与人才、绩效与目标、薪酬与个税五个单元齐备；契约见 `ecosystem/contracts/openapi/hcm.yaml` 的 recruit/performance 部分。
> P21 在 `backend/domains/fin` + `frontend/apps/fin-app` 补齐「丰麟云财务·应收与收入」（FL-FIN-01）与「丰麟云财务·应付与结算」（FL-FIN-02）：往来单位主数据、销售发票与收入确认、收款登记与核销、应收账龄与信用额度、催收提醒；采购发票登记、付款与核销、预付款、应付账龄；自动凭证复用 P7 总账（1122/1123/2202/6001/2221/1002），发布 `fl.fin.ar.invoice.issued`、`fl.fin.ar.receipt.registered`、`fl.fin.ap.invoice.registered`、`fl.fin.ap.payment.completed` 四类事件；应用中心新增 `fl-fin-ar`「应收与收入」`/apps/fin?tab=ar`、`fl-fin-ap`「应付与结算」`/apps/fin?tab=ap`，P1 财务往来闭环（费用 → 总账 → 应收应付）打通，契约见 `ecosystem/contracts/openapi/fin.yaml` 的 partners/ar/ap 部分。
> P23 在 `backend/domains/fin` + `frontend/apps/fin-app` 补齐「丰麟云财务·全面预算」（FL-FIN-04）与「丰麟云财务·税务与发票」（FL-FIN-05）：预算模型与版本（年度/季度/月度，法人/部门/成本中心/项目/科目维度，`DRAFT→SUBMITTED→APPROVED→LOCKED` 状态机）、按期间预算项编制、占用（COMMITTED）/实际（ACTUAL）执行数、差异分析、阈值预警与预算检查（可配置强控）；税率税码、销项/进项发票池、发票查验、增值税汇总（销项−进项 + 留抵）、附加税、企业所得税预缴、纳税申报、税款缴纳与税务台账；申报与缴款自动生成总账凭证（6403/6801/2221/1002），发布 `fl.fin.budget.approved.v1`、`fl.fin.budget.alert.v1`、`fl.fin.tax.filed.v1`；应用中心新增 `fl-fin-budget`「全面预算」`/apps/fin?tab=budget`、`fl-fin-tax`「税务与发票」`/apps/fin?tab=tax`，**P1 财务域五个单元（总账、应收、应付、预算、税务）自此齐备**，契约见 `ecosystem/contracts/openapi/fin.yaml` 的 budget/tax 部分。
> P25 在 `backend/domains/scm` + `frontend/apps/scm-app` 交付「丰麟云供应链」三单元：供应商管理（档案、分类/等级、准入审核、资质元数据、冻结/黑名单、季度绩效评分与 A+/A/B/C/D 评级）、采购管理（请购单→审批→询价比价→定标生成采购订单→订单审批→收货→退货）、库存管理（多仓/库位/批次、收货入库、出库、调拨、预留、盘点与差异调整、安全库存预警、移动加权平均成本）；统一入口 `/apps/scm?tab=supplier|purchase|inventory`，真实接口 `/api/scm/**`，契约见 `ecosystem/contracts/openapi/scm.yaml`，发布 `fl.scm.supplier.approved.v1`、`fl.scm.purchase.order.approved.v1`、`fl.scm.inventory.stock.changed.v1` 等事件。
> P27 在 `backend/domains/crm` + `frontend/apps/crm-app` 交付「丰麟云客户」三单元：客户 360（客户主数据、联系人、标签、活动时间线，聚合商机/报价/合同与 FIN 应收发票、SCM 订单只读快照）、线索与商机（来源/状态、线索转客户同事务建客户与商机、商机阶段推进与赢率预测、赢输原因与竞争对手）、报价与销售合同（多版本报价、行项目、折扣审批、转销售合同，合同条款/金额/分期/签署/履约/终止）；统一入口 `/apps/crm?tab=account|lead|quote`，真实接口 `/api/crm/**`，契约见 `ecosystem/contracts/openapi/crm.yaml`，发布 `fl.crm.account.created.v1`、`fl.crm.lead.converted.v1`、`fl.crm.opportunity.won.v1`、`fl.crm.quote.approved.v1`、`fl.crm.contract.signed.v1`。
> P29 在 `backend/domains/pm` + `frontend/apps/pm-app` 交付「丰麟云项目」四单元：立项与计划（项目立项与审批、项目章程、WBS 与任务树、里程碑与依赖、基线与资源计划、项目预算）、执行与工时（任务状态与进度、周工时填报与审批、问题与风险台账、变更请求与审批）、成本与收入（工时审批自动归集人工成本、费用/采购成本录入、按里程碑或完工百分比确认收入、开票计划、项目损益与毛利率）、施工进度计量（工程量清单、WBS/形象进度、变更签证、月度计量与产值确认、分包计量与结算、财务应付联动）；统一入口 `/apps/pm?tab=list|execution|finance`（施工进度计量本期交付后端与契约，前端页面待接入），真实接口 `/api/pm/**`，契约见 `ecosystem/contracts/openapi/pm.yaml`，发布 `fl.pm.project.approved.v1`、`fl.pm.milestone.reached.v1`、`fl.pm.timesheet.approved.v1`、`fl.pm.cost.posted.v1`、`fl.pm.revenue.recognized.v1`、`fl.pm.wbs_progress.approved.v1`、`fl.pm.change_order.approved.v1`、`fl.pm.measurement.approved.v1`、`fl.pm.output_value.recognized.v1`、`fl.pm.subcontract.measurement.confirmed.v1`、`fl.pm.settlement.confirmed.v1`。
> P31 在 `backend/domains/crm` + `frontend/apps/crm-app` 补齐「丰麟云客户·订单与履约」与「丰麟云客户·会员与营销」两单元：订单侧支持报价/合同转入、订单确认、库存分配、发货、签收、退货、回款登记与发票关联（订单状态机 `DRAFT→CONFIRMED→ALLOCATED→SHIPPED→RECEIVED→CLOSED`，行级分配/发货/签收/退货数量与回款状态 `UNPAID/PARTIALLY_PAID/PAID` 全链路闭环）；会员侧支持会员建档、积分台账与等级自动升降、优惠券发放与核销、客群圈选、营销活动创建/启动、活动成员与活动 ROI（曝光/点击/线索/转化/成本/收入）；应用中心新增 `fl-crm-order`「订单与履约」`/apps/crm?tab=order` 与 `fl-crm-member`「会员与营销」`/apps/crm?tab=member`，客户域五单元齐备，契约见 `ecosystem/contracts/openapi/crm.yaml` 的 orders/members/marketing 部分。
> P33 在 `backend/domains/bi` + `frontend/apps/bi-app` 交付「丰麟云数据」三单元：经营分析驾驶舱（KPI 卡片与趋势/分布/结构/明细组件、布局与筛选、刷新、发布版本快照与事件）、自助分析与报表（跨域分析快照与语义层、维度/度量/筛选/排序查询构建、保存报表、CSV 导出、定时订阅）、指标与数据资产（指标目录与口径版本、指标血缘、数据资产台账、质量规则与校验、业务术语表）；应用中心 `fl-bi` 升级为「经营分析驾驶舱」`/apps/bi?tab=dashboard`，新增 `fl-bi-analysis`「自助分析与报表」`/apps/bi?tab=analysis`、`fl-bi-metric`「指标与数据资产」`/apps/bi?tab=metric`，统一入口 `/apps/bi?tab=dashboard|analysis|metric`，真实接口 `/api/bi/**`，契约见 `ecosystem/contracts/openapi/bi.yaml`，发布 `fl.bi.dashboard.published.v1`、`fl.bi.report.generated.v1`、`fl.bi.metric.changed.v1`、`fl.bi.quality.failed.v1`；**数据域 P1 三单元全部走真实接口，关闭演示数据后无 mock 请求**。

---

## 1. 本版本交付了什么

| 能力 | 实现 |
| --- | --- |
| Monorepo | `backend/platform/`（中台）+ `backend/domains/`（业务域）+ `frontend/`（管理端/工作台/17 个微应用）+ `ecosystem/`（契约）+ `deploy/`（编排）+ `infra/`（数据库初始化/基础镜像/资源清单）+ `scripts/` + `config/` |
| 工程目录 | 目录标准与旧→新映射见 `docs/refactor/migration-map.md`，迁移结果见 `docs/refactor/migration-report.md`；包名规则 `com.fenglin.cloud.<业务模块>.<子模块>.<层级>` |
| API 网关 | 用户端网关 8080、管理端网关 8090，同一制品不同 profile；JWT 校验、受信头注入、客户端伪造头剥离 |
| 身份 IAM | 账密登录、租户选择换取租户令牌、`/me`、用户列表；BCrypt 口令、JWT HS256 |
| 管理端 MFA | TOTP 绑定/挑战/恢复码，`fl.mfa.enabled` 可开关，本地默认不阻塞，postgres 默认开启 |
| 租户中心 | 租户模型（L0/L1）、管理端租户清单、当前租户信息 |
| 权限 AuthZ | RBAC 权限点进令牌、`@RequirePermission` 域内二次校验、权限判定接口 |
| 租户隔离 | 应用层 `tenant_id` 过滤 + PostgreSQL RLS 双保险（`app.tenant_id` 会话变量，fail-closed） |
| 审计中心 | 登录/切租户/提交报销/管理端查询审计；P1 改为事务性 Outbox 可靠投递，审计端按事件 id 幂等 |
| 事件总线 | 事务性 Outbox、Kafka / 本地日志双适配器、指数退避重试、消费幂等，契约见 `ecosystem/contracts/events/` |
| 示例业务域 | 丰麟云财务·费用报销：列表、提交、汇总（mock 数据，按租户隔离），提交时发布领域事件 |
| 统一工作台 | 登录 → 选租户 → 工作台（首页聚合/应用聚合/统一待办/消息中心/应用中心）→ 打开独立微应用，全程免二次登录 |
| 统一待办（P1） | 聚合费用审批与系统待办，类型/状态/优先级/关键词筛选、详情抽屉、通过/驳回、头部未读角标 |
| 消息中心（P1） | 四类消息分类、已读/未读、展开即已读、全部已读、空态与加载/错误态 |
| 应用中心（P1） | 已订阅应用宫格（费用 + 人力/财务/供应链/客户/项目/协同/合同/数据占位）、搜索、最近使用、启动、未开通订阅 CTA（mock） |
| 组织人事（P3） | 丰麟云人力·组织人事独立微应用：法人/部门/岗位/编制、组织架构树、员工花名册（关键词/部门/状态/分页）、入职（同事务开通 IAM 账号并绑定 `employee_id`）/转正/调岗（同步 IAM 组织归属）/离职（停用 IAM 账号）、异动时间线、劳动合同元数据、通讯录；数据范围按 HR 管理员/HR 经理/员工自助三级收敛 |
| HCM 事件与契约 | `ecosystem/contracts/openapi/hcm.yaml`；`fl.hcm.employee.onboarded/changed/offboarded.v1`、`fl.hcm.org.changed.v1` 事件 schema 与后端 `HcmTopics` 一一对应 |
| 员工组织投影（P5） | 费用域消费 HCM 员工事件，并支持启动/按需从 HCM 内部接口同步；投影字段含 employeeId、姓名、部门、成本中心、直属上级、在职状态，按事件 ID 与 `(tenant_id, employee_id)` 幂等 |
| 报销组织带出（P5） | `GET /api/expense/employee/me` 返回当前登录人的只读组织信息与审批人预览；新建报销自动固化部门、成本中心、直属上级、审批人快照，客户端手工提交组织字段返回 422 |
| 审批路由（P5） | 直属上级可审批时优先由上级审批；无上级/上级离职或无平台账号时回退租户管理员/HR 管理员；金额阈值 `FL_EXPENSE_APPROVAL_AMOUNT_THRESHOLD` 可配置，默认 0 不启用 |
| 离职联动（P5） | 员工离职事件后费用域投影置为 LEFT，新建报销返回 409；工作台消费同一事件生成「员工离职提醒」消息，重复投递幂等 |
| 工作台待办（P5） | 待办展示申请人、部门、金额与审批人；仅路由审批人可处理，防止越权审批 |
| 财务会计（P7 / FL-FIN-03） | 独立微应用：科目表（树形/列表、辅助核算、科目维护）、凭证（录入/编辑/提交/审核/记账/红冲、三权分离）、期间管理（试算平衡、月结关账、反关账）、财务报表（资产负债表、利润表、现金流量表、科目余额表、明细账）与 CSV 导出 |
| 财务事件与自动凭证（P7） | 消费 `fl.expense.report.approved` 自动生成「借费用科目 / 贷其他应付款—员工报销款」草稿凭证，按 `(tenant, EXPENSE, reportId)` 幂等；记账发布 `fl.fin.voucher.posted.v1`，关账发布 `fl.fin.period.closed.v1` |
| 财务权限点（P7） | `fin:read`、`fin:account:write`、`fin:voucher:write`、`fin:voucher:review`、`fin:voucher:post`、`fin:period:close`、`fin:report:read`；制单、审核、记账三权分离，关账与反关账写审计 |
| 考勤与排班（P8 / FL-HCM-02） | 独立入口 `/apps/hcm?tab=attendance`：班次/模板/排班、Web 与移动打卡（经纬度、地点、来源与幂等键）、我的考勤月历、请假/加班/调休申请、异常申诉与处理、团队出勤看板、月度汇总与月结；月结后锁定打卡与申请 |
| 考勤事件与权限点（P8） | `fl.hcm.attendance.clocked/leave.approved/overtime.approved/monthly_closed.v1`；权限点 `att:read`、`att:clock`、`att:schedule:write`、`att:leave:approve`、`att:summary:close`，按员工/经理/HR 三级授予 |
| 固定资产（P9 / FL-EAM-01） | 独立微应用：资产总览、资产台账（关键词/分类/部门/地点/状态筛选与分页）、购置登记、资产卡片（折旧明细 + 变更时间线）、领用/退库/调拨/借用/归还/维修/报废处置、折旧计提（试算/执行/批次明细）、盘点计划/任务录入/盘盈盘亏差异处理、分类与地点主数据维护 |
| 固定资产服务与事件（P9） | `backend/domains/eam` 独立服务与独立库（Flyway V1~V3）；状态机 `IDLE/IN_USE/BORROWED/REPAIRING/LOST/DISPOSED`；计提发布 `fl.eam.depreciation.posted.v1`，财务会计按 `(tenant, EAM_DEPRECIATION, runId)` 幂等生成「借 折旧费用 / 贷 累计折旧」凭证 |
| 固定资产权限点（P9） | `eam:read`、`eam:asset:write`、`eam:asset:dispose`、`eam:depreciation:run`、`eam:inventory:write`（IAM `V12__eam_permissions.sql`） |
| 合同全生命周期（P13 / FL-GRC-01） | 独立微应用「合同全生命周期」：合同看板、合同列表与详情、起草/编辑、提交审批/审批/签署、变更/补充、续签（生成新合同）、终止、归档、模板与条款库、相对方、到期提醒扫描与提醒清单；状态机 `DRAFT/PENDING_APPROVAL/APPROVED/SIGNED/PERFORMING/RENEWED/TERMINATED/ARCHIVED`，非法跳转返回 409 |
| 合同服务与事件（P13） | `backend/domains/grc` 独立服务与独立库（Flyway V1~V3）；合同/审批/签署/变更/续签/里程碑/提醒均带 `tenant_id`，PostgreSQL 由 `V100__grc_rls.sql` 启用 RLS；发布 `fl.grc.contract.created/approved/signed/terminated/renewal.due.v1` |
| 合同权限点（P13） | `grc:read`、`grc:contract:write`、`grc:contract:approve`、`grc:contract:sign`、`grc:contract:archive`（IAM `V13__grc_permissions.sql`） |
| 薪酬与个税（P15 / FL-HCM-03） | 独立微应用：薪资项目（类型/分类/计税/社保基数口径）、城市社保公积金费率与基数上下限、专项附加扣除、员工薪资档案、薪酬看板、算薪向导（建批次→试算→提交审批→审批→锁定）、工资表、工资条与员工自助、个税明细（累计预扣）、银行代发 CSV |
| 薪酬服务与事件（P15） | `backend/domains/pay` 独立服务与独立库（Flyway V1~V3 + PostgreSQL `V100__pay_rls.sql`；财务会计侧 `V4__payroll_accounts.sql` 补齐工资科目）；批次状态机 `DRAFT/PENDING_APPROVAL/APPROVED/LOCKED`，非法跳转 409；审批通过发布 `fl.pay.payroll.approved.v1`，工资条发布 `fl.pay.payslip.issued.v1`；考勤月结缺失时按无缺勤口径试算并在看板提示 |
| 薪酬权限点（P15） | `pay:read`、`pay:salary:write`、`pay:payroll:run`、`pay:payroll:approve`、`pay:payslip:read`、`pay:tax:read`（IAM `V14__pay_permissions.sql`）；员工自助仅授予 `pay:payslip:read`，工资条列表与详情由服务端强制本人范围 |
| 协同办公（P16 / FL-OAC-01） | 独立微应用：协同首页（速览 + 公告/会议/待办/任务聚合）、公告中心（发布/撤回/置顶/已读回执）、文档库（目录树、版本历史、公开/部门/私有可见性、关键词检索）、会议室与预约（月历、时段冲突检测、参会人回执、会议纪要）、日程（个人/团队周视图）、任务看板（5 状态、评论、改派） |
| 协同服务与事件（P16） | `backend/domains/oac` 独立服务与独立库（8093，Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql` + PostgreSQL `V100__oac_rls.sql`）；公告 `DRAFT/PUBLISHED/WITHDRAWN`、会议 `BOOKED/FINISHED/CANCELLED`、任务 `TODO/IN_PROGRESS/REVIEW/DONE/CANCELLED`；发布 `fl.oac.announcement.published.v1`、`fl.oac.meeting.created.v1`、`fl.oac.task.assigned.v1` |
| 协同权限点（P16） | `oac:read`、`oac:announcement:write`、`oac:document:write`、`oac:meeting:write`、`oac:task:write`（IAM `V15__oac_permissions.sql`，按平台管理员/租户管理员/OA 管理员/HR 管理员/员工授予）；`EMPLOYEE` 仅 `oac:read` |
| 招聘与人才（P17 / FL-HCM-03） | 独立入口 `/apps/hcm?tab=recruit`：招聘需求（部门/岗位/编制/状态机 `DRAFT/OPEN/PAUSED/CLOSED`）、候选人管道（`NEW/SCREENING/INTERVIEW/OFFER/HIRED/REJECTED`）、面试安排与单轮反馈评分、Offer 审批（`PENDING_APPROVAL/APPROVED/REJECTED/ACCEPTED/DECLINED`）与候选人接受/拒绝、候选人转员工（复用 HCM 入职并同步开通 IAM 账号、回填花名册与到岗人数，满员自动关闭需求） |
| 招聘服务与事件（P17） | `backend/domains/hcm` 内 `RecruitController/RecruitService/RecruitOfferService`，Flyway `V8__talent.sql`（10 张业务表均带 `tenant_id`）+ PostgreSQL `V102__talent_rls.sql`；发布 `fl.hcm.requisition.opened.v1`、`fl.hcm.offer.accepted.v1`，经事务性 Outbox 幂等投递 |
| 招聘权限点（P17） | `hcm:recruit:read`、`hcm:recruit:write`、`hcm:recruit:approve`（IAM `V16__talent_permissions.sql`，平台管理员/租户管理员/HR 管理员全量，HR 经理只读+维护） |
| 绩效与目标（P17 / FL-HCM-04） | 独立入口 `/apps/hcm?tab=performance`：绩效周期（`DRAFT/ACTIVE/CALIBRATION/CLOSED`，`ALL/DEPARTMENT` 范围）、目标与 OKR（目标、关键结果、权重、进度）、自评/上级评/互评（自评仅本人、上级评须直属上级、提交后不可重复）、校准（校准分与等级）与周期关闭生成 `perf_result`（自评分/上级分/最终分/等级/分布桶） |
| 绩效服务与事件（P17） | `PerfController/PerfService`，同库 `V8/V9/V102`；关闭周期发布 `fl.hcm.performance.cycle.closed.v1`，结果按 `(tenant, cycle, employee)` 幂等 upsert |
| 绩效权限点（P17） | `hcm:perf:read`、`hcm:perf:write`、`hcm:perf:close`（IAM `V16__talent_permissions.sql`；员工自助仅 read/write，关闭周期需 close） |
| 招聘/绩效演示账号（P17） | IAM `V17__talent_self_account.sql` 新增演示账号 `zhengshuang`（郑爽，`emp_demo_010`，EMPLOYEE；口令见 `.run/local-credentials.env`），用于员工自助自评与「招聘转员工」后的账号验证 |
| 应收与收入（P21 / FL-FIN-01） | 独立入口 `/apps/fin?tab=ar`：应收看板（余额/逾期/30 天内到期/本月回款/信用预警/近三月趋势）、客户主数据（信用额度与占用、冻结）、销售发票（草稿→开具→部分收款→结清，可取消）、收入确认与自动凭证、收款登记与核销、五档账龄与客户维度、催收提醒分级 |
| 应付与结算（P21 / FL-FIN-02） | 独立入口 `/apps/fin?tab=ap`：应付看板（应付/逾期/30 天内到期/本月付款/预付余额/近三月趋势）、供应商主数据、采购发票（草稿→登记入账→部分付款→付清，可取消）、付款登记与核销、预付款登记与核销、五档账龄与供应商维度 |
| 财务往来服务与契约（P21） | `backend/domains/fin` 新增 `FinPartyController/FinReceivableController/FinPayableController` 与 Flyway `V5__arap.sql`/`V6__arap_seed.sql`（8 张业务表带 `tenant_id`）+ PostgreSQL `V101__rls_arap.sql`；自动凭证按 `(tenant, source, source_ref)` 幂等；契约 `fin.yaml` 新增 24 个路径、40+ schema 与 4 个事件 schema |
| 财务往来权限点（P21） | `fin:ar:read/write/issue/receipt`、`fin:ap:read/write/register/payment`（IAM `V18__fin_arap_permissions.sql` 授予平台管理员/租户管理员/财务会计师/财务主管）；客户维护需 `fin:ar:write`、供应商需 `fin:ap:write`、`BOTH` 需两者 |
| 全面预算（P23 / FL-FIN-04） | 独立入口 `/apps/fin?tab=budget`：预算看板、模型与版本（同一 `budgetNo` 多版本）、按维度编制（科目 × 法人/部门/成本中心/项目 × 期间）、提交 → 审批 → 锁定、占用/实际执行数登记、部门维度与条目级差异、90% 预警 / 100% 超支、预算检查结果与阻断提示 |
| 税务与发票（P23 / FL-FIN-05） | 独立入口 `/apps/fin?tab=tax`：发票池（销项/进项、查验登记、待查验/已查验/异常/作废）、增值税汇总（分税率归集、留抵、应纳额）、附加税、企业所得税预缴、纳税申报（生成计提凭证）、税款缴纳（登记缴款单 → 确认缴纳生成凭证）与税务台账（含凭证追溯） |
| 预算税务服务与契约（P23） | `backend/domains/fin` 新增 `FinBudgetController/FinBudgetService/FinTaxController/FinTaxService` 与 Flyway `V7__budget_tax.sql`/`V8__budget_tax_seed.sql` + PostgreSQL `V102__rls_budget_tax.sql`；预算状态机与预警、申报/缴款凭证按来源幂等；契约 `fin.yaml` 新增 14 个路径、30+ schema 与 3 个事件 schema |
| 预算税务权限点（P23） | `fin:budget:read/write/approve`、`fin:tax:read/write/file`（IAM `V19__fin_budget_tax_permissions.sql`）：财务会计师可编制与登记查验，财务主管负责审批/锁定与申报，平台管理员与租户管理员全量 |
| 供应商管理（P25 / FL-SCM-01） | 独立入口 `/apps/scm?tab=supplier`：供应商档案（分类/等级/联系人/银行/付款条件）、准入提交与审核（通过/驳回）、资质元数据、冻结/解冻/黑名单、季度绩效评估（交付 30% + 质量 30% + 价格 20% + 服务 20%，A+/A/B/C/D 评级）、供应商列表与绩效台账 |
| 采购管理（P25 / FL-SCM-02） | 独立入口 `/apps/scm?tab=purchase`：请购单（草稿→提交→审批/驳回，关联已审批请购单关闭）、询价比价（报价、总分对比、定标理由、定标自动生成采购订单）、采购订单（提交→审批→部分收货→已完成）、收货与退货（建单→确认入库/出库，回写订单收货数量） |
| 库存管理（P25 / FL-SCM-03） | 独立入口 `/apps/scm?tab=inventory`：多仓库/库位、物料与安全库存、实时库存与移动加权平均成本、收货入库、出库、调拨、预留/释放、盘点计划（录入→完成→差异调整）、安全库存预警与库存估值 |
| 供应链服务与契约（P25） | `backend/domains/scm` 独立服务（8094）与独立库（Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql` + PostgreSQL `V100__scm_rls.sql`）；状态机 `DRAFT/PENDING/APPROVED/REJECTED/CLOSED` 等，非法跳转 409；契约 `scm.yaml` 覆盖供应商/采购/库存 52 个路径与 60+ schema |
| 供应链权限点（P25） | `scm:supplier:read/write/approve`、`scm:purchase:read/write/approve`、`scm:inventory:read/write/adjust`（IAM `V20__scm_permissions.sql`，平台管理员/租户管理员/采购经理/采购员/仓管员/财务按职责授予） |
| 客户 360（P27 / FL-CRM-01） | 独立入口 `/apps/crm?tab=account`：客户档案（编码自动生成、等级 KA/A/B/C、状态 ACTIVE/INACTIVE、标签、联系人、上级集团）、客户列表筛选分页、客户详情与 360 聚合（商机管道金额/加权预测、报价、合同、应收发票与订单只读快照、最近活动）、联系人新增、标签维护、活动时间线（按客户与全局聚合） |
| 线索与商机（P27 / FL-CRM-02） | 独立入口 `/apps/crm?tab=lead`：线索池（来源/状态/负责人筛选）、新建与编辑、线索确认、线索作废（须填原因）、线索转客户（同事务建档客户 + 资格阶段商机 + 首要联系人 + 发布 `fl.crm.lead.converted.v1`）；商机看板（阶段列与金额汇总）、商机详情、逐级推进 `QUALIFICATION→SOLUTION→NEGOTIATION`、赢单（仅谈判阶段，记录赢单原因）/输单、赢率与预测金额刷新、竞争对手登记 |
| 报价与销售合同（P27 / FL-CRM-03） | 独立入口 `/apps/crm?tab=quote`：报价单多版本（`quoteNo` 版本递增、历史版本保留审批痕迹）、行项目（编码/名称/规格/单位/数量/标准价/成交单价）、折扣审批（≤10% 提交自动审批，>10% 须 `crm:quote:approve` 审批，驳回须填原因）、报价转销售合同；合同列表/详情、条款与分期、提交签署→签署→履约→完成/终止 |
| 订单与履约（P31 / FL-CRM-04） | 独立入口 `/apps/crm?tab=order`：订单台账（状态/回款/关键词筛选、汇总与状态计数）、新建订单、报价或合同转入（`POST /orders` 带 `quoteId`/`contractId`）、订单详情行项目与增减量、确认 → 分配库存（主仓）→ 登记发货（承运商 + 运单号）→ 确认签收 → 发起退货（行级退货数量 + 原因）→ 登记回款（金额/日期/方式）→ 关联发票（发票号/开票日期/金额）；履约视图汇总在途发货、退货记录与应收台账，回款状态与开票金额随明细实时汇总 |
| 会员与营销（P31 / FL-CRM-05） | 独立入口 `/apps/crm?tab=member`：会员档案（建档、等级、状态、积分余额、标签）、积分台账与积分调整（`EARN/REDEEM/ADJUST/EXPIRE`，按累计积分自动推导等级 `BRONZE→SILVER→GOLD→PLATINUM`，亦可走 `/members/{id}/level` 显式调整）、优惠券（满减/折扣、面额与门槛、未使用/已使用/已过期）、会员参与活动与可用券、客群圈选、营销活动（草稿 → 启动 → 结束/取消、活动成员圈选、ROI 指标按日登记与活动 ROI 看板） |
| 客户域服务与契约（P27 / P31） | `backend/domains/crm` 独立服务（8095）与独立库（Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql`/`V4__order_member.sql`/`V5__seed_order_member.sql` + PostgreSQL `V100__crm_rls.sql`）；状态机 `NEW→QUALIFIED→CONVERTED`、`QUALIFICATION→SOLUTION→NEGOTIATION→WON/LOST`、`DRAFT→PENDING→APPROVED/REJECTED`、`DRAFT→PENDING→SIGNED→PERFORMING→COMPLETED/TERMINATED`、`DRAFT→CONFIRMED→ALLOCATED→SHIPPED→RECEIVED→CLOSED`、`DRAFT→LAUNCHED→COMPLETED/CANCELLED`，非法跳转 409；契约 `crm.yaml` 覆盖 48 个路径、40+ schema 与 5 个事件 schema |
| 客户域权限点（P27 / P31） | `crm:account:read/write`、`crm:lead:read/write`、`crm:opportunity:read/write`、`crm:quote:read/write/approve`、`crm:contract:read/write`、`crm:order:read/write/confirm/ship`、`crm:member:read/write`、`crm:campaign:read/write`（IAM `V21__crm_permissions.sql` + `V23__crm_order_member_permissions.sql`，平台管理员/租户管理员全量，销售经理含确认与发货，销售代表不含审批/确认） |
| 立项与计划（P29 / FL-PM-01） | 独立入口 `/apps/pm`：项目台账（编号自动生成、状态 `DRAFT→PENDING→APPROVED/REJECTED`、立项提交与审批、驳回原因留痕）、项目章程（版本递增、`DRAFT/CONFIRMED`）、WBS 与任务树、里程碑与依赖、基线与资源计划、项目预算（LABOR/EXPENSE/PURCHASE/OTHER 科目） |
| 执行与工时（P29 / FL-PM-02） | 独立入口 `/apps/pm?tab=execution`：任务看板与状态推进 `TODO→IN_PROGRESS→DONE`（`BLOCKED` 可回到进行中，已完成不可回退）、周工时填报（`DRAFT→SUBMITTED→APPROVED/REJECTED`）、工时审批自动归集人工成本并回写任务实际工时、问题与风险台账、变更请求 `DRAFT→SUBMITTED→APPROVED/REJECTED` |
| 成本与收入（P29 / FL-PM-03） | 独立入口 `/apps/pm?tab=finance`：成本归集（LABOR 由工时归集、EXPENSE/PURCHASE/OTHER 手工录入）、按里程碑或完工百分比确认收入（同一里程碑仅一次、累计不超合同额）、开票计划 `PLANNED→INVOICED`、项目损益与毛利率（确认收入 − 四类成本，毛利率四位小数）、预算偏差 |
| 项目域服务与契约（P29） | `backend/domains/pm` 独立服务（8096）与独立库（Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql`/`V5__construction_progress.sql` + PostgreSQL `V100__pm_rls.sql`/`V101__construction_progress_rls.sql`）；契约 `pm.yaml` 覆盖 57 个路径与 62 个 schema、11 个事件 schema；发布 `fl.pm.project.approved.v1`、`fl.pm.milestone.reached.v1`、`fl.pm.timesheet.approved.v1`、`fl.pm.cost.posted.v1`、`fl.pm.revenue.recognized.v1`、`fl.pm.wbs_progress.approved.v1`、`fl.pm.change_order.approved.v1`、`fl.pm.measurement.approved.v1`、`fl.pm.output_value.recognized.v1`、`fl.pm.subcontract.measurement.confirmed.v1`、`fl.pm.settlement.confirmed.v1`；施工进度计量由 `PmConstructionController` 提供，分包结算经 FIN 消费生成应付发票 |
| 项目域权限点（P29） | `pm:project:read/write/approve`、`pm:task:write`、`pm:timesheet:read/write/approve`、`pm:cost:write`、`pm:revenue:write`（IAM `V22__pm_permissions.sql`，平台管理员/租户管理员全量，项目总监含审批，项目经理维持计划与工时审批，项目成员可填报本人工时，财务 BP 登记成本与收入） |
| 经营分析驾驶舱（P33 / FL-BI-01） | 独立入口 `/apps/bi?tab=dashboard`：驾驶舱清单（关键词/状态/业务域）、驾驶舱详情（KPI 卡片、趋势/分布/结构/明细组件、期间/组织/区域筛选）、按组件重新计算 KPI 与图表、发布版本快照并发布 `fl.bi.dashboard.published.v1`（已发布且无变更时幂等返回，不重复投递） |
| 自助分析与报表（P33 / FL-BI-02） | 独立入口 `/apps/bi?tab=analysis`：数据集列表与语义层（维度/度量字段）、查询构建（多维度分组、多度量聚合 `SUM/AVG/COUNT/COUNT_DISTINCT/MIN/MAX`、筛选 `EQ/NE/GT/GTE/LT/LTE/IN/NOT_IN/LIKE/BETWEEN`、排序与行数限制）、结果表格与图表、保存报表（查询定义白名单校验）、按报表执行 `/run`、CSV 导出（UTF-8 BOM，写运行记录并发布 `fl.bi.report.generated.v1`）、定时订阅 `DAILY/WEEKLY/MONTHLY` 与立即执行/取消 |
| 指标与数据资产（P33 / FL-BI-03） | 独立入口 `/apps/bi?tab=metric`：指标目录（关键词/主题域/状态）、指标详情（业务定义、统计口径、计算逻辑、负责人、质量分、来源表与分析维度、口径版本台账、指标血缘图）、登记新版本（公式或口径变化时版本号递增并发布 `fl.bi.metric.changed.v1`）、数据资产台账（类型/业务域/规模/敏感级别）、质量规则（`NOT_NULL/UNIQUE/RANGE/REGEX/FRESHNESS`）执行校验与校验记录、业务术语表 |
| 数据域服务与契约（P33） | `backend/domains/bi` 独立服务（8097）与独立库（Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql` + PostgreSQL `V100__bi_rls.sql` 租户 RLS）；契约 `bi.yaml` 覆盖 30 个路径、40+ schema 与 4 个事件 schema；分析数据集为跨域只读快照（订单收入、人力成本、库存成本），数据域不回写来源域 |
| 数据域权限点（P33） | `bi:dashboard:read/write/publish`、`bi:report:read/write`、`bi:metric:read/write`、`bi:asset:read`（IAM `V24__bi_permissions.sql`：平台管理员/租户管理员/财务经理全量，财务会计可维护报表，其余角色按职责授予只读） |
| 制造域服务与契约（P36） | `backend/domains/mom` 独立服务（8098）与独立库（Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql` + PostgreSQL `V100__mom_rls.sql` 租户 RLS）；契约 `mom.yaml` 覆盖 BOM/工艺路线/ECN/MPS/MRP/产能/APS/工单；发布 `fl.mom.workorder.released.v1` |
| 制造域权限点（P36） | `mom:bom:read/write/release`、`mom:plan:read/write/run`（IAM `V26__mom_permissions.sql`：租户管理员全量，计划员可维护与运行，车间主管只读 + 工单下达） |
| 制造域微应用（P36） | `frontend/apps/mom-app` 独立构建的 ESM 模块（5186，`mom-app.js`），由工作台 `/apps/mom` 动态装载，`tab=bom`（清单/多级结构/工艺路线/ECN）、`tab=planning`（MPS/MRP/产能负荷/APS/工单） |
| P0 八单元收口 | 应用中心八个单元 `fl-exp`、`fl-hcm`、`fl-hcm-att`、`fl-fin`、`fl-asset`、`fl-ctr`、`fl-pay`、`fl-oa` 均为 `SUBSCRIBED + READY` 并可 `launch`；`fl-fin-ar`、`fl-fin-ap`、`fl-fin-budget`、`fl-fin-tax`、`fl-scm`（三单元入口 `fl-scm-supplier/purchase/inventory`）、`fl-crm`（五单元入口 `fl-crm-account/lead/quote/order/member`）、`fl-pm`（三单元入口 `fl-pm-list/execution/finance`）、`fl-bi`（三单元入口 `fl-bi`/`fl-bi-analysis`/`fl-bi-metric`）与 P17 两个入口同为中心已订阅项（含 P34 档案管理、知识库后订阅 33 / 总数 35），冒烟脚本逐单元断言可用性与入口，浏览器逐一打开无 404/降级 |
| 管理端 | 独立前端、独立网关、独立客户端 `fl-admin`，仅平台管理员可登录 |
| 数据库迁移 | Flyway 版本化迁移；H2 本地测试与 PostgreSQL 共用可移植 DDL，PG 专属 RLS 单独迁移目录 |
| 限流 | 网关按租户令牌桶限流（默认关闭），超限 429 + `Retry-After` |
| 契约 | `ecosystem/contracts/openapi/*.yaml`（OpenAPI 3.1）+ `ecosystem/contracts/events/`（事件 schema） |
| 工程化 | Maven 多模块、npm workspaces、Docker Compose、GitHub Actions、一键启动/停止/冒烟脚本、种子数据 |

**不在 P1 范围**：Redis 全局限流、服务间 mTLS、OpenTelemetry 追踪落地、数据行列权限（`@DataScope`）、L1/L2 真实隔离、计费与订阅配额、私有化安装器。差异与待办见第 9 节。


---

## 2. 快速开始（本地一键启动）

### 2.1 前置条件

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 21 | `JAVA_HOME` 指向 JDK 21 |
| Maven | 3.9+ | 首次构建需联网下载依赖 |
| Node.js | 20+（建议 22） | 前端构建 |
| Python | 3.8+ | 冒烟测试脚本（标准库） |
| Docker | 可选 | 仅在需要容器编排时使用 |

### 2.2 启动

```bash
cd fenglin-cloud-hub

export JAVA_HOME=/path/to/jdk-21
export PATH="$JAVA_HOME/bin:$PATH"

# 构建并启动全部服务（首次约 3~5 分钟，取决于依赖下载）
scripts/dev/start-local.sh

# 已构建过，只启动
scripts/dev/start-local.sh --no-build

# 启动并自动执行冒烟测试
scripts/dev/start-local.sh --verify

# 停止
scripts/dev/stop-local.sh
```

启动成功后访问：

| 入口 | 地址 | 说明 |
| --- | --- | --- |
| 用户端统一工作台 | http://localhost:5173 | 单一工作入口 |
| 管理端 | http://localhost:5174 | 独立部署单元 |
| 费用微应用（独立） | http://localhost:5175 | 独立构建的 ESM 模块 |
| 组织人事微应用（独立） | http://localhost:5176 | 独立构建的 ESM 模块，由工作台 `/apps/hcm` 动态装载 |
| 财务会计微应用（独立） | http://localhost:5177 | 独立构建的 ESM 模块，由工作台 `/apps/fin` 动态装载 |
| 固定资产微应用（独立） | http://localhost:5178 | 独立构建的 ESM 模块，由工作台 `/apps/eam` 动态装载 |
| 合同全生命周期微应用（独立） | http://localhost:5179 | 独立构建的 ESM 模块，由工作台 `/apps/grc` 动态装载 |
| 用户端网关 | http://localhost:8080 | `/api/**` |
| 管理端网关 | http://localhost:8090 | `/api/admin/**`、`/api/audit/**` |
| 组织人事服务 | http://localhost:8087 | `/api/hcm/**`（端口被占用时用 `FL_HCM_PORT=18087` 覆盖，脚本会同步设置网关 `FL_HCM_URI`） |
| 财务会计服务 | http://localhost:8088 | `/api/fin/**`（端口被占用时用 `FL_FIN_PORT=18088` 覆盖，脚本会同步设置网关 `FL_FIN_URI`） |
| 固定资产服务 | http://localhost:8089 | `/api/eam/**`（端口被占用时用 `FL_EAM_PORT=18089` 覆盖，脚本会同步设置网关 `FL_EAM_URI`） |
| 合同全生命周期服务 | http://localhost:8091 | `/api/grc/**`（端口被占用时用 `FL_GRC_PORT=18091` 覆盖，脚本会同步设置网关 `FL_GRC_URI`） |
| 薪酬与个税微应用（独立） | http://localhost:5180 | 独立构建的 ESM 模块，由工作台 `/apps/pay` 动态装载 |
| 薪酬与个税服务 | http://localhost:8092 | `/api/pay/**`（端口被占用时用 `FL_PAY_PORT=18092` 覆盖，脚本会同步设置网关 `FL_PAY_URI`） |
| 协同办公微应用（独立） | http://localhost:5181 | 独立构建的 ESM 模块，由工作台 `/apps/oac` 动态装载 |
| 协同办公服务 | http://localhost:8093 | `/api/oac/**`（端口被占用时用 `FL_OAC_PORT=18093` 覆盖，脚本会同步设置网关 `FL_OAC_URI`） |
| 供应链微应用（独立） | http://localhost:5182 | 独立构建的 ESM 模块，由工作台 `/apps/scm` 动态装载，`tab=supplier` / `purchase` / `inventory` |
| 供应链服务 | http://localhost:8094 | `/api/scm/**`（端口被占用时用 `FL_SCM_PORT=18094` 覆盖，脚本会同步设置网关 `FL_SCM_URI`） |
| 客户域微应用（独立） | http://localhost:5183 | 独立构建的 ESM 模块，由工作台 `/apps/crm` 动态装载，`tab=account` / `lead` / `quote` / `order` / `member`（端口占用时用 `FL_CRM_APP_PORT` 覆盖） |
| 客户域服务 | http://localhost:8095 | `/api/crm/**`（端口被占用时用 `FL_CRM_PORT=18095` 覆盖，脚本会同步设置网关 `FL_CRM_URI`） |
| 数据域微应用（独立） | http://localhost:5185 | 独立构建的 ESM 模块，由工作台 `/apps/bi` 动态装载，`tab=dashboard` / `analysis` / `metric`（端口占用时用 `FL_BI_APP_PORT` 覆盖） |
| 数据域服务 | http://localhost:8097 | `/api/bi/**`（端口被占用时用 `FL_BI_PORT=18097` 覆盖，脚本会同步设置网关 `FL_BI_URI`） |
| 制造域微应用（独立） | http://localhost:5186 | 独立构建的 ESM 模块，由工作台 `/apps/mom` 动态装载，`tab=bom` / `planning` |
| 制造域服务 | http://localhost:8098 | `/api/mom/**`（端口被占用时用 `FL_MOM_PORT=18098` 覆盖，脚本会同步设置网关 `FL_MOM_URI`） |

### 2.3 演示账号

> **仓库内不包含任何可登录的演示口令（CE-10）**：种子账号的初始口令在首次启动时由 `scripts/dev/start-local.sh`
> 逐个随机生成并写入 `.run/local-credentials.env`（权限 600，已在 .gitignore），再通过 `FL_SEED_CREDENTIALS` 注入 IAM。
> 未注入口令的种子账号处于不可登录状态，只能由平台管理员签发一次性激活令牌。生产/私有化环境由交付侧注入，
> 并默认 `FL_SEED_REQUIRE_CHANGE=true` 强制首次改密。

| 账号 | 口令来源 | 角色 | 入口 |
| --- | --- | --- | --- |
| `zhangsan` | 见 `.run/local-credentials.env` | 员工（tnt_demo） | 用户端 |
| `tenantadmin` | 见 `.run/local-credentials.env` | 租户管理员（tnt_demo） | 用户端 |
| `lisi` | 见 `.run/local-credentials.env` | 员工（tnt_second） | 用户端，用于验证租户隔离 |
| `tenantadmin2` | 见 `.run/local-credentials.env` | 租户管理员（tnt_second） | 用户端，第二租户回退审批人 |
| `hradmin` | 见 `.run/local-credentials.env` | HR 管理员（tnt_demo） | 用户端，组织人事全量权限（含组织维护与离职） |
| `hrmanager` | 见 `.run/local-credentials.env` | HR 经理（tnt_demo） | 用户端，组织人事员工写权限、无组织维护 |
| `caiwu` | 见 `.run/local-credentials.env` | 财务会计（tnt_demo，`FINANCE_ACCOUNTANT`） | 用户端，科目维护 + 制单 + 报表，无审核/记账/关账 |
| `caiwuzhuguan` | 见 `.run/local-credentials.env` | 财务主管（tnt_demo，`FINANCE_MANAGER`） | 用户端，审核 + 记账 + 关账/反关账 + 报表，无制单；同时具备固定资产全量权限（可作资产管理员） |
| `platformadmin` | 见 `.run/local-credentials.env` | 平台管理员 | 管理端 |

> 本地默认 `FL_MFA_ENABLED=false`，管理端登录不弹二次认证；需要验证 MFA 时以 `FL_MFA_ENABLED=true` 启动 IAM，按第 9 节 ADR-P1-004 的接口完成绑定与挑战。

### 2.4 主动验证主链

1. 打开 http://localhost:5173 → 使用 `zhangsan` 登录（口令见 `.run/local-credentials.env` 或启动脚本输出）。
2. 选择「丰麟云创示范集团」→ 进入工作台（应用聚合、待办、消息、角色）。
3. 点击「丰麟云财务·费用报销」→ 微应用加载 4 条 mock 报销单，顶部展示只读组织信息与审批人预览；提交一笔报销（部门、成本中心、直属上级自动带出，不可手工修改）。
4. 回到工作台 → 统一待办可见新待办（申请人、部门、金额、审批人），用 `tenantadmin` 审批通过；费用域报销单状态回流为 `APPROVED`。
5. 打开 http://localhost:5174 → 使用 `platformadmin` 登录（口令同上）→ 查看租户清单与审计事件（应包含 `EXPENSE_REPORT_SUBMIT`、`WORKBENCH_TODO_APPROVE`、`AUTH_LOGIN`）。
6. 用 `lisi` 登录并进入「丰麟云创制造示范」→ 报销单只有 2 条，验证租户隔离。
7. 用 `tenantadmin`（或 `hradmin`）登录 → 应用中心 → 「丰麟云人力·组织人事」→ 组织架构 / 员工花名册 / 通讯录；依次办理入职（自动开通 IAM 账号）、转正、调岗、离职（自动停用 IAM 账号），员工详情与时间线应与列表一致。离职后该员工再提交报销会被阻断，工作台消息中心出现离职提醒。
8. 财务会计（真实 `/api/fin/**`）：`zhangsan` 登录 → 选租户 → 费用应用提交报销 → `tenantadmin` 在工作台待办审批通过 → 费用域发布 `fl.expense.report.approved` → 财务域自动生成草稿凭证 → `caiwu` 登录进入「应用中心 → 丰麟云财务·财务会计」查看自动凭证并提交审核 → `caiwuzhuguan` 审核 → `tenantadmin` 记账（三权分离：制单/审核/记账不得同一人）→ 财务报表页查看资产负债表/利润表/科目余额表 → 期间管理页月结关账 → 关账后录入凭证被阻断（422）。
9. 考勤与排班（真实 `/api/hcm/attendance/**`）：`zhangsan` 登录 → 应用中心 → 「丰麟云人力·考勤与排班」→ 考勤首页完成打卡（浏览器拒绝定位时手工选择打卡地点）→ 我的考勤查看月历与考勤记录 → 申请页提交请假（年假/事假）→ `tenantadmin` 或 `hrmanager` 在「团队考勤」待审批中通过 → 员工在「异常申诉」提交申诉 → 经理/HR 处理申诉 → `hradmin` 进入「班次与排班 → 月度汇总」核对出勤、迟到早退、请假与加班 → 「月结」锁定当月考勤。月结后新增打卡/请假返回 409。
10. 前端真实/演示切换：人力微应用右上角可切换「演示数据 / 真实接口」，真实模式全部请求命中 `/api/hcm/**`；也可用 `?hcmMock=0` 强制真实模式。
11. 固定资产（真实 `/api/eam/**`）：`tenantadmin`（或 `caiwuzhuguan`）登录 → 选租户 → 应用中心 →「丰麟云资产·固定资产」→ 资产总览核对在册数量/原值净值/本月折旧 → 资产台账「购置登记」新增一笔资产（入账状态为在库）→「折旧计提」切换期间预览、执行计提（生成批次）→ 批次明细核对逐资产金额与净值 → 打开财务微应用「凭证」查看自动生成的折旧凭证（来源 `EAM_DEPRECIATION`，借折旧费用/贷累计折旧）→ 回固定资产「资产盘点」新建计划并「开始盘点」，逐条录入盘点结果（账实相符 / 盘亏），对盘亏任务「处理差异 → 盘亏核销」，可「登记盘盈」后处理入账，全部处理完「结束盘点」→ 回到资产卡片对盘亏资产执行「报废处置」（需 `eam:asset:dispose`），状态直接变为已处置并写入时间线。全流程请求均为真实 `/api/eam/**`，无 mock。
12. 合同全生命周期（真实 `/api/grc/**`）：`tenantadmin` 登录 → 应用中心 →「合同全生命周期」→ 合同看板核对总数/执行中/待审批/待签署/到期 → 合同列表「起草合同」选择类型、相对方、负责人与起止日期保存草稿 → 详情「提交审批」→「审批」通过 →「签署」→「变更」金额/到期日 →「续签」生成新合同 → 对新合同再次提交/审批/签署后「终止」→「归档」；在「到期提醒」点击「扫描到期提醒」后查看清单。全流程请求均为真实 `/api/grc/**`，可通过浏览器 Network 面板确认无 mock。
13. 薪酬与个税（真实 `/api/pay/**`）：`hradmin`（或 `tenantadmin`）登录 → 应用中心 →「丰麟云人力·薪酬与个税」→ 薪酬看板核对本期应发/实发/个税/社保与部门分布 → 员工薪资档案检索并编辑基本工资、津贴、绩效、社保基数与工资卡 → 薪资项目与社保配置核对 → 算薪向导（2026-12）执行试算 → 提交审批 → 审批通过 → 锁定本期（同时发放工资条、生成银行代发文件）→ 工资表逐人明细 → 工资条与个税明细 → 「银行代发」下载 `代发工资-2026-12.csv`。`zhangsan` 登录进入同一应用只能看到「我的工资条」且仅 1 条本人记录；`caiwu` 登录财务会计「凭证」可看到来源为薪酬的工资凭证（借 660207 职工薪酬 / 贷 2212、2213、2222、1002）。全流程请求均为真实 `/api/pay/**`，无 mock。
14. 协同办公（真实 `/api/oac/**`）：`tenantadmin`（或 OA 管理员）登录 → 应用中心 →「协同办公」→ 协同首页核对未读公告/今日会议/待办/进行中任务/文档总量 → 公告中心「发布公告」（标题+正文+类别+置顶）→ 列表出现「已发布」记录 → 打开详情「标记已读」→ 已读回执区出现本人回执（重复阅读不重复计数）→ 文档库新建文档 → 「上传版本」填写变更说明，版本号 v1 → v2，版本历史两条 → 会议室与预约选择会议室与时段预约成功，再用同一会议室同一时段预约应提示「会议室在该时段已被占用」→ 保存会议纪要 → 任务看板新建任务，按「开始处理 → 提交验收 → 验收通过」流转到已完成（已完成不可回退）。全流程请求均为真实 `/api/oac/**`，页面右上角显示「真实接口」且无「演示数据」标记。
15. 客户域（真实 `/api/crm/**`）：`tenantadmin` 登录 → 应用中心 →「丰麟云客户·线索与商机」→ 线索池新建线索 → 详情「转客户」填写客户名称（自动建档客户 + 资格阶段商机）→ 商机看板打开商机 → 依次推进「需求确认 → 方案报价 → 商务谈判」→ 详情「赢单判定」记录赢单原因 → 切到「报价与销售合同」→ 新建报价单（行项目与折扣）→ 提交审批 → 审批通过（折扣 >10% 时须 `crm:quote:approve`）→ 转销售合同 → 合同详情「提交签署流程」→「确认签署」→ 回到「客户 360」查看该客户 360 聚合（在谈金额、报价、合同、发票快照与活动时间线）。全流程命中 `/api/crm/**`，无 mock。
16. 订单与履约（真实 `/api/crm/orders/**`）：`tenantadmin` 登录 →「订单与履约」→「从报价 / 合同转入」（选已审批报价生成订单）→ 详情「确认订单」→「分配库存」（主仓）→「登记发货」（承运商 + 运单号）→「确认签收」→「发起退货」（数量 + 原因）→「登记回款」（金额/日期/方式）→「关联发票」（发票号/开票日期/金额）。订单状态依次 `DRAFT → CONFIRMED → ALLOCATED → SHIPPED → RECEIVED`，回款状态随累计回款变为 `PAID`，已开票金额按发票汇总，发货/退货/回款/发票均落库可在详情核对。
17. 会员与营销（真实 `/api/crm/members|campaigns/**`）：`tenantadmin` 登录 →「会员与营销」→「会员档案 → 新建会员」→ 详情「调整积分」+6,000（等级由青铜自动升黄金）→「优惠券」新建满减券（券码/面额/门槛）→「营销活动」新建活动 → 详情「启动活动」→「加入活动」圈选会员 →「ROI 指标登记」录入成本/收入/曝光/点击/线索/转化 → ROI 看板按 `(收入−成本)/成本` 实时刷新。全流程命中 `/api/crm/**`，页面右上角为「真实接口」。
18. 数据域三单元（真实 `/api/bi/**`）：`tenantadmin` 登录 → 应用中心 →「经营分析驾驶舱」`/apps/bi?tab=dashboard` 打开「经营分析驾驶舱」核对 4 个 KPI 与区域收入分布（KPI 数值来自 `POST /api/bi/dashboards/{id}/refresh`）→「刷新数据」→ 切到「自助分析与报表」→ 选择数据集（订单收入成本分析数据集）→ 勾选维度 `region`、度量 `revenue_amount`/`gross_profit_amount` → 运行查询（`POST /api/bi/datasets/{id}/query`）→「保存报表」→ 已保存报表列表「导出」CSV（按报表 `/run` 取数后导出）→「订阅」创建月度定时任务 → 回到驾驶舱「发布驾驶舱」（`POST .../publish`，已发布幂等）→ 切到「指标与数据资产」→ 指标目录打开「营业收入」→「登记新版本」修改统计口径（`PUT /api/bi/metrics/{id}`，版本 v1 → v2）→ 查看血缘图（上游为订单收入成本分析数据集）→「质量规则」页执行校验（`POST /api/bi/quality-rules/{id}/check`）→ 数据资产与业务术语表核对。全流程请求均为真实 `/api/bi/**`，页面右上角显示「真实接口」且无「演示数据」标记。

也可直接运行：

```bash
python3 scripts/ci/smoke-test.py
```

覆盖：8 个服务健康（含组织人事 8087、财务会计 8088）、登录、租户切换、权限点、费用列表/提交/汇总、跨租户隔离、用户端拒绝管理接口、管理端租户与审计查询、未认证 401，组织人事主链（组织树、花名册分页与状态筛选、通讯录、入职开通 IAM 账号、转正、调岗、时间线、离职停用账号、员工自助数据范围、跨租户隔离），、财务会计主链（科目树、借贷不平校验、报销审批自动凭证、三权分离、审核、记账、资产负债表/利润表/科目余额表、月结关账、关账后录入阻断），薪酬与个税主链（元数据字典、薪资档案、社保配置、算薪试算口径、提交/审批/锁定、工资条分页与员工自助本人范围、银行代发 CSV、工资凭证借贷平衡），以及协同办公主链（公告分类、草稿→发布、已读回执去重与回执明细、文档升版与版本历史、会议预约+参会人回执+时段冲突 409+纪要、任务状态机与终态回退 409、评论、跨租户隔离、员工无写权限 403）；脚本最后对 P0 应用中心八单元逐个断言「在应用清单中 + `READY` + 可 `launch`」，并校验数据域三入口（`fl-bi` / `fl-bi-analysis` / `fl-bi-metric`）可启动、数据集可读与查询构建聚合结果。

### 2.5 统一工作台（P1）与 mock 预览

P1 工作台默认仍走真实网关接口（`/api/workbench/**`），后端未实现聚合接口时首页会展示降级提示，但登录、选租户、快捷入口与费用微应用主链不受影响。

无后端时可用本地 mock 层预览完整交互（数据与契约同形，不会发真实请求）：

```bash
# 方式一：dev 启动时打开 mock
VITE_USE_MOCK=1 npm run dev -w @fl/workbench

# 方式二：任意入口追加 ?mock=1，或浏览器执行 localStorage.setItem('fl.workbench.mock', '1')
open http://localhost:5173/login?mock=1
```

演示账号任意，密码不少于 6 位；进入后顶部显示「演示数据」标识。mock 覆盖登录、切租户、费用列表/提交与全部工作台接口。

| 路由 | 页面 | 关键能力 |
| --- | --- | --- |
| `/workbench` | 工作台首页 | 待办/消息/应用三块统计卡、快捷入口、跨应用最近动态 |
| `/workbench/todos` | 统一待办中心 | 类型/状态/优先级/关键词筛选、未读标记、详情抽屉、通过/驳回、头部未读角标 |
| `/workbench/messages` | 消息中心 | 分类页签、未读/全部、展开即已读、全部已读、空态 |
| `/workbench/apps` | 应用中心 | 已订阅宫格、搜索、最近使用、启动应用、未开通订阅 CTA |
| `/apps/expense` | 费用微应用 | 保持不变：ESM 动态装载 + 同一登录态 |

组件拆分：`AppShell`（壳与导航角标）、`StatusState`（加载/空/错误）、`TodoRow`、`TodoDrawer`、`AppTile`、`MessageRow`；共享统计在 `workbench-store.js`，接口层在 `api.js`，mock 在 `src/mock/`。

---

## 3. 测试与构建

```bash
# 后端：单元 + 集成测试（组织人事与费用联动增量用例见 3 节）
mvn -B test

# 后端打包
mvn -B -DskipTests package

# 前端安装与构建（三个应用）
npm ci
npm run build

# 工作台组件与 mock 接口测试（Vitest + Testing Library）
npm test -w @fl/workbench

# 组织人事微应用组件与 mock 接口测试
npm test -w @fl/hcm-app

# 财务会计微应用组件与 mock 接口测试
npm test -w @fl/fin-app

# 固定资产微应用组件、适配层与 mock 接口测试
npm test -w @fl/eam-app

# 合同全生命周期微应用组件、适配层与 mock 接口测试
npm test -w @fl/grc-app

# 薪酬与个税微应用组件、适配层与 mock 接口测试
npm test -w @fl/pay-app

# 协同办公微应用组件、适配层与 mock 接口测试
npm test -w @fl/oac-app

# 供应链微应用组件、适配层与 mock 接口测试
npm test -w @fl/scm-app

# 客户域微应用组件、适配层与 mock 接口测试
npm test -w @fl/crm-app

# 项目域微应用组件、适配层与 mock 接口测试
npm test -w @fl/pm-app

# 全链路冒烟（需服务已启动）
python3 scripts/ci/smoke-test.py

# 本机 8087/8088 被预览代理占用时（本次联调环境即如此），按 README 变量覆盖端口；客户域前端 5183、服务 8095 可分别用 FL_CRM_APP_PORT / FL_CRM_PORT 覆盖
FL_HCM_PORT=18087 FL_FIN_PORT=18088 \
FL_HCM_HEALTH_URL=http://localhost:18087 FL_FIN_HEALTH_URL=http://localhost:18088 \
scripts/dev/start-local.sh --no-build
FL_HCM_HEALTH_URL=http://localhost:18087 FL_FIN_HEALTH_URL=http://localhost:18088 \
python3 scripts/ci/smoke-test.py
# PostgreSQL 全量冒烟（需本地 PostgreSQL，建库见 infra/database/postgres/init.sql）
FL_DB_HOST=localhost FL_DB_USER=fenglin FL_DB_PASSWORD='FlPerf#2026pg' \
SPRING_PROFILES_ACTIVE=postgres scripts/dev/start-local.sh --no-build
```

| 测试 | 覆盖 |
| --- | --- |
| `JwtServiceTest` | JWT 签发/解析、弱密钥拒绝、篡改拒绝、MFA 挑战令牌隔离 |
| `AuthFlowIntegrationTest` | 登录返回租户、错误口令 401、切换租户、未认证 401、非管理员登录管理端 403 |
| `MfaFlowIntegrationTest` | 绑定 → 激活 → 挑战 → 验证 → 恢复码一次性使用 |
| `MfaRequiredIntegrationTest` | 强制绑定模式下未绑定管理员只能拿到绑定令牌 |
| `TotpServiceTest` | RFC 6238 标准向量、时间窗口、密钥生成 |
| `TenantRlsDataSourceTest` | `app.tenant_id`/`app.user_id`/`app.platform_admin` 注入、空上下文 fail-closed、异常关闭连接 |
| `OutboxStoreTest` | Outbox 写入、抢占、发送成功、失败重试与 DEAD |
| `IdempotentEventHandlerTest` | 消费去重、失败重试、重试耗尽抛出 |
| `RoutingOutboxDispatcherTest` | 审计/领域事件路由、Kafka 幂等生产者配置 |
| `OutboxRelayIntegrationTest` | 提交报销单后审计与领域事件同事务落库并完成投递 |
| `AuditTenantIsolationTest` | 租户只能检索本租户审计，平台管理员跨租户，重复 ingest 幂等 |
| `ExpenseIsolationTest` | 租户 A/B 数据隔离、缺权限 403、缺身份 401 |
| `RlsPolicyMigrationTest`（4 个服务） | PostgreSQL RLS 迁移契约：ENABLE/FORCE、策略、会话变量 |
| `mock-server.spec.js` | 待办筛选/通过/驳回校验与统计同步、消息已读与全部已读、应用搜索/订阅/启动校验 |
| `TodoDrawer.spec.js` | 详情渲染、通过二次确认与意见回传、驳回必填校验、已处理态 |
| `AppTile.spec.js` | 可启动/即将上线/未开通订阅 CTA 三种状态 |
| `MessageCenterView.spec.js` | 分类渲染、展开标记已读、全部已读后空态 |
| `HcmEmployeeLifecycleTest` | 入职（含 IAM 账号开通与 `employee_id` 绑定）→ 转正 → 调岗（IAM 组织同步）→ 离职（IAM 停用）→ 时间线 |
| `HcmPermissionTest` / `HcmTenantIsolationTest` | `hcm:*` 权限点校验、跨租户员工与组织数据隔离 |
| `HcmAccountLinkTest` / `HcmAccountFailureTest` | IAM 账号绑定落库；IAM 不可用时入职整体回滚并返回 503 |
| `HcmEventIdempotencyTest` | 组织人事领域事件幂等消费 |
| `HcmInternalProjectionTest` | HCM 内部员工组织投影接口输出部门、成本中心、直属上级与在职状态 |
| `HcmProjectionIdempotencyTest` | 费用域消费入职/异动/离职事件、重复投递幂等、跨租户投影隔离 |
| `ExpenseHcmSubmissionTest` | 报销组织自动带出、组织字段手工提交 422、员工不存在 422、离职 409、直属上级优先与回退、跨租户隔离 |
| `ExpenseApprovalThresholdTest` | 金额阈值默认不启用与超阈值升级回退审批人 |
| `IamApproverEndpointTest` | 内部审批人候选：租户管理员优先、HR 管理员回退、排除申请人、租户隔离 |
| `WorkbenchHcmLinkageTest` | 待办展示申请人/部门/金额/审批人、非审批人 403、HCM 离职消息幂等 |
| `RecruitStateMachineTest` / `RecruitOfferApprovalTest` / `RecruitConversionTest` | 需求→候选人阶段机、Offer 审批/接受/拒绝、转员工建员工+Iam 开通+需求到岗回写 |
| `PerfCycleTest` | 目标/OKR、自评与上级评权限与幂等、校准、关闭周期生成结果与等级分布 |
| `PerfPermissionTest` / `TalentTenantIsolationTest` / `TalentRlsPolicyMigrationTest` | `hcm:recruit|perf:*` 权限点、跨租户隔离、PostgreSQL RLS 迁移契约 |
| `TalentEventIdempotencyTest` / `TalentSmokeFlowTest` | 招聘/绩效领域事件重复投递幂等、招聘到绩效全链路 |
| `recruit/mock.spec.js`、`PipelineBoard/OfferApprovals.spec.js` | 招聘演示数据层、管道列与推进、Offer 审批/接受/驳回校验 |
| `performance/mock.spec.js`、`GoalsView/ReviewForm/CalibrationView.spec.js` | 绩效演示数据层、目标表单与 OKR、评价提交校验、校准与发布 |
| `transport.spec.js`（hcm-app） | 演示数据层路由、入转调离状态流转与查询 |
| `OrgView/RosterView/EmployeeDetail/EmployeeForm.spec.js` | 组织树与编制、花名册筛选分页、员工档案与时间线、入职/转正/调岗/离职表单校验与提交 |
| `FinAccountTest` / `FinVoucherWorkflowTest` | 科目树与元数据、子科目创建并用于凭证；凭证录入/提交/审核/记账/红冲与状态机 |
| `FinPermissionTest` | `fin:*` 权限点逐项校验，含科目维护独立权限点 `fin:account:write` |
| `FinExpenseVoucherTest` | 报销审批自动凭证借贷与来源、按单据幂等、费用类别科目映射 |
| `FinPeriodCloseTest` | 未记账凭证阻断关账、结转损益、关账后禁止录入、反关账恢复开放 |
| `FinReportTest` | 资产负债表平衡、利润表本期/累计、科目余额表试算平衡、现金流量表勾稽 |
| `FinTenantIsolationTest` | 凭证/科目/期间/报表跨租户隔离与越权 403 |
| `permissions.spec.js`（fin-app） | 权限点驱动视图收缩与三权分离按钮可用性 |
| `transport.spec.js`（fin-app） | 演示数据层：科目筛选、凭证流转三权分离、期间关账/反关账、报表口径 |
| `AccountsView/VouchersView/VoucherDetail/VoucherEditor/PeriodsView/ReportsView.spec.js` | 科目树与维护、凭证列表与详情、借贷平衡校验、期间关账检查、报表渲染 |
| `AttClockTest` / `AttLeaveTest` / `AttSummaryCloseTest` | 打卡幂等与迟到判定、请假天数与审批路由、月结锁定与重复月结 |
| `AttPermissionTest` / `AttDataScopeTest` / `AttTenantIsolationTest` / `AttRlsPolicyMigrationTest` | `att:*` 权限点、员工/经理/HR 数据范围、跨租户隔离与 PostgreSQL RLS 迁移契约 |
| `AttEventIdempotencyTest` / `AttSmokeFlowTest` | 考勤事件幂等消费、打卡→请假→异常→汇总→月结主链 |
| `AttendanceHome/Mine/Admin/Team.spec.js` | 打卡定位与手工地点、月历与记录、班次/排班/汇总/月结、团队待审批 |
| `mock.spec.js`（hcm-app 考勤） | 考勤演示数据层：打卡、申请、申诉、汇总与月结口径 |
| `EamAssetLifecycleTest` / `EamDisposalTest` / `EamInventoryTest` | 购置→领用→借用/归还→维修→退库→报废处置状态机与时间线；盘亏核销与盘盈入账 |
| `EamDepreciationTest` / `EamSmokeFlowTest` | 试算/计提/批次明细口径与重复计提拦截；总览与折旧金额一致性全链路 |
| `FinEamDepreciationVoucherTest` / `EamEventIdempotencyTest` | 计提事件幂等消费、财务折旧凭证借贷与来源幂等 |
| `EamPermissionTest` / `EamTenantIsolationTest` / `EamRlsPolicyMigrationTest` | `eam:*` 权限点、跨租户资产/批次/计划隔离、PostgreSQL RLS 迁移契约 |
| `backend.spec.js`（eam-app） | 契约适配层：`{asset,timeline}`/`{plan,tasks}` 展开、动作入参裁剪、预览与盘点字段映射 |
| `transport.spec.js`（eam-app） | 演示数据层：台账筛选分页、领用校验、折旧同口径与重复计提、盘点差异处理 |
| `AssetListView/AssetDetail/DepreciationView/InventoryView/OverviewView/AssetFormDialog.spec.js` | 台账与详情、折旧试算与批次、盘点任务与差异、总览口径、购置表单校验 |
| `PayrollCalculationTest` / `PayrollApprovalLockTest` | 月度算薪应发/社保/公积金/个税/实发口径；草稿→待审批→审批→锁定状态机与非法跳转 |
| `PayTaxCalculatorTest` / `PayTaxCumulativeTest` | 累计预扣税率档位、速算扣除数与跨月累计 |
| `PayAttendanceDeductionTest` / `PayPayslipBankFileTest` | 考勤月结缺勤/加班参与试算；工资条幂等发放与银行代发 CSV 表头、行数、金额 |
| `PayEventIdempotencyTest` / `FinPayrollVoucherTest` | 工资审批事件幂等生成工资凭证、借贷平衡与来源幂等 |
| `PayTenantIsolationTest` / `PayRlsPolicyMigrationTest` | 跨租户批次与工资条隔离、PostgreSQL RLS 迁移契约 |
| `permissions.spec.js`（pay-app） | 权限点驱动视图收缩：员工自助仅工资条、无权限空态 |
| `PayrollWizardView/PayrollTableView/PayslipView/DashboardView.spec.js` | 算薪向导步骤与主操作、工资表合计、工资条详情、看板指标与待办 |
| `transport.spec.js`（pay-app） | 演示数据层：看板与工资表同口径、档案编辑重算、审批锁定后工资条与代发可用 |
| `ScmSupplierFlowTest` / `ScmPurchaseFlowTest` / `ScmInventoryFlowTest` | 供应商准入→评分→冻结/黑名单；请购→询比价→订单审批→收货→退货；收货入库→出库→调拨→盘点差异调整→安全库存预警 |
| `ScmPermissionTest` / `ScmTenantIsolationTest` / `ScmRlsPolicyMigrationTest` | `scm:*` 权限点、跨租户供应商/订单/库存隔离、PostgreSQL RLS 迁移契约 |
| `ScmEventIdempotencyTest` / `ScmSmokeTest` | 供应链领域事件重复投递幂等、三单元全链路冒烟 |
| `SupplierListView/PurchaseOrderDetail/StockMovementView.spec.js` | 供应商筛选与状态统计、采购订单金额与收货明细、库存流水类型与数量口径 |
| `transport.spec.js`（scm-app） | 演示数据层：供应商筛选与准入、请购转订单、收货入库与盘点差异、库存成本联动 |

### 3.1 数据库迁移说明

| 场景 | 命令 / 配置 |
| --- | --- |
| 本地 H2（默认） | `mvn test` 或 `scripts/dev/start-local.sh`，Flyway 自动在内存库执行 `db/migration` |
| PostgreSQL（Compose） | `docker compose up`，服务以 `SPRING_PROFILES_ACTIVE=postgres` 启动，额外执行 `db/postgresql`（RLS） |
| 新增变更 | 在对应服务 `db/migration` 增加 `V{n}__{说明}.sql`，禁止修改已发布版本 |
| 重置本地库 | `docker compose down -v` 后重建（旧卷含 P0 手工表结构） |

> H2 与 PostgreSQL 共用同一份可移植 DDL；PostgreSQL 专属语法（RLS、`set_config`）只能放在 `db/postgresql` 目录，避免 Flyway 在 H2 上执行。

**迁移版本规范（P4 起强制）**：`db/migration` 与 `db/postgresql` 合并为一条版本序列，**新迁移必须使用"当前最大版本 + 1"**，禁止低号段插入（否则存量库 Flyway 拒绝启动）。完整规则、号段划分、存量库修复步骤见
[数据库迁移版本规范](docs/architecture/07-数据库迁移版本规范.md)。

存量库升级（已执行到 `V100+` 的环境）：

```bash
# 1) 备份
pg_dump -Fc "$FL_DB_NAME" > backup-$(date +%Y%m%d%H%M).dump
# 2) 预览（不写入）
scripts/db/repair-flyway-history.sh --dry-run
# 3) 修正历史版本号（幂等）：IAM 36→102、AI 4→103、MOM 6→103
scripts/db/repair-flyway-history.sh --yes
# 4) 启动服务，Flyway 正常执行到最新版本
mvn -pl backend/platform/iam spring-boot:run -Dspring-boot.run.profiles=postgres
```

本轮号段占用：IAM `V102/V103/V104` + PG `V105`；Audit `V104` + PG `V105`；AI `V103` + PG `V104`；MOM `V103` + PG `V104`。

本次交付已用本地 PostgreSQL 16.16 实例（非超级用户 `fenglin`）实际验证 `postgres` profile：Flyway 迁移 `V1/V2/V3/V100` 全部成功，四库 RLS 策略创建成功；同一实例下 `tnt_demo` 可见 4 条、`tnt_second` 可见 2 条，跨租户 UPDATE 影响 0 行，跨租户 INSERT 被数据库以 `42501` 拒绝；全链路冒烟测试在 PostgreSQL 下同样通过。

P0 交付时已执行：后端 11 个测试通过、冒烟测试全部通过、无头浏览器 UI 主链通过（截图见 `docs/screenshots/`）。
本轮 P1 实际执行：`npm run build`（三个前端）通过、`npm test -w @fl/workbench` 15 个测试通过、无头浏览器（mock 模式）覆盖首页/待办/消息/应用中心并输出 8 张截图。

### 3.2 财务会计（FL-FIN-03）集成说明

集成分支 `fin-integration`，基线为 P5 `fbaa687`，合并来源：后端 `3dc3041`（`fin-backend`）、前端 `e3ae9f0`（`fin-frontend`）。两个 bundle 同名分支 `hcm-integration`，按 bundle 分别 fetch 到本地 `fin-backend` / `fin-frontend` 后再合并，两次合并均无冲突。

**契约收敛（`ecosystem/contracts/openapi/fin.yaml` ↔ `frontend/apps/fin-app/src/backend.js`）**

| 差异 | 处理 |
| --- | --- |
| 凭证入参：前端 `date/period/totalDebit...`，契约 `voucherDate/periodId/lines[].debitAmount...` | 前端适配层 `toVoucherRequest` 统一映射，凭证类型与摘要/附件透传 |
| 状态枚举：前端 `PENDING`，契约 `SUBMITTED` | 前后端统一为 `DRAFT/SUBMITTED/REVIEWED/POSTED/REVERSED`，存量演示数据同步 |
| 科目入参：`PROFIT_LOSS`、`direction`、`auxiliary` | `PROFIT_LOSS→EXPENSE`；更新仅提交 `name/status/auxiliaryDimensions`；科目树按 `type` 查询后本地过滤方向与辅助维度 |
| 期间列表无试算/凭证统计 | 后端 `Period` 增加 `voucherCount/pendingCount/draftCount/debitTotal/creditTotal/balanced`（按 `period_id` 聚合已记账凭证），契约同步补字段 |
| 报表结构：`sections[].lines[].amount` | 前端 `toBalanceSheet/toIncomeStatement/toCashFlow` 按契约 sections 还原三张报表；利润表 `currentAmount/yearAmount`、现金流量表 `operating/investing/financing`+`reconciled`、科目余额表 `accounts[]+total*+balanced` |
| 附件：契约单数 `attachment{fileName,contentType,sizeBytes,storageKey}` | 前端按单数元数据展示，不落文件本体 |
| 期间参数：前端 `period`，契约 `periodId` | `api.js` 真实分支统一转换为 `periodId` |
| 元数据选项：前端期望 `accounts` | `metaOptions` 并发取期间与科目后合并，仅保留启用末级科目 |

**能力补齐**

- 反关账：新增 `POST /api/fin/periods/{periodId}/reopen`（`fin:period:close` 权限 + `FIN_PERIOD_REOPEN` 审计）。实现为撤销关账时生成的 `PERIOD_CLOSE` 结转凭证（置 `REVERSED`）并将期间恢复 `OPEN`；前端期间管理在已关账期间展示"反关账"。
- 科目维护权限点：新增 `fin:account:write`（V10 迁移为平台管理员/租户管理员/财务会计师/财务主管授权），科目新增与修改改由该权限点保护，前端切换到同一权限点。
- 应用中心 403：V10 为 `FINANCE_ACCOUNTANT`/`FINANCE_MANAGER`/`HR_ADMIN`/`HR_MANAGER` 补齐 `workbench:read`、`workbench:message:write`、`workbench:app:subscribe`，财务账号可从工作台应用中心启动财务会计。
- 重复关账：同一期间反关账后再次关账会与既有结转凭证命中 `uk_fin_voucher_source`，结转凭证 `source_ref` 改为按次生成（`{periodId}:CLOSE:{epochMillis}`），并补 `FinPeriodCloseTest` 二次关账用例。

**已知限制**

- 真实模式下科目表余额列为"—"（契约 `Account` 未提供余额字段）；资产负债表"年初余额"为"—"（契约未提供年初数）。
- 附件仅保存元数据，文件由对象存储托管（本期不实现上传通道）。
- 现金流量表为管理口径（经营/投资/筹资三类 + 勾稽标记），未细化到现金流量表项目行。

**本轮执行结果**

| 项目 | 结果 |
| --- | --- |
| `mvn -B test` | 11 个模块、131 个测试全部通过（FIN 19 个，含反关账与 `fin:account:write` 用例） |
| `npm install` / `npm run build` | 通过，产出工作台、管理端、费用、组织人事、财务会计五个前端产物 |
| `npm test -w @fl/workbench` | 4 个测试文件、15 个用例通过 |
| `npm test -w @fl/fin-app` | 8 个测试文件、44 个用例通过 |
| `python3 scripts/ci/smoke-test.py`（H2） | 100 项检查全部通过（含 FIN 自动凭证、三权分离、三张报表、月结关账与关账后录入 422） |
| PostgreSQL `postgres` profile | 本环境无 PostgreSQL 实例，未执行（迁移脚本未改动，沿用 3.1 已验证结论） |
| 端口 | 8087/8088 被占用，使用 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088`，冒烟用 `FL_HCM_HEALTH_URL`/`FL_FIN_HEALTH_URL` 覆盖 |

真实模式浏览器联调链路（全部请求命中 `/api/fin/**`，无 mock）：张三登录 → 选租户 → 费用应用提交报销 → tenantadmin 工作台审批 → 自动凭证 → 财务审核 → 记账 → 资产负债表/利润表/科目余额表 → 月结关账 → 关账后录入被阻断。

### 3.3 考勤与排班（FL-HCM-02）集成说明

集成分支 `att-integration`，基线 P7 `9aa3cbd`，合并来源：后端 `3e3413b`（`att-backend`）、前端 `0d76bba`（`att-frontend`）。两个 bundle 的同名分支均为 `fin-integration`，分别 fetch 到本地 `att-backend` / `att-frontend` 后再合并，两次合并均无冲突。

**契约收敛（`ecosystem/contracts/openapi/hcm.yaml` ↔ `frontend/apps/hcm-app/src/attendance/backend.js`）**

| 差异 | 处理 |
| --- | --- |
| 班次更新：前端 `PUT /api/hcm/attendance/shifts/{id}`，后端仅接受 body 内 `id` | 统一为路径参数：后端新增 `PUT /shifts/{shiftId}`，契约改为路径参数，请求体 `id` 仅作兼容占位 |
| 打卡入参：前端 `type` + `location{source,latitude,longitude,accuracy,address}`，后端 `clockType` + 平铺经纬度 | 适配层映射 `type→clockType`；`source` 取 `GPS→MOBILE`、`MANUAL→WEB`；新增 `location`（地点文本）与 `locationSource`（GPS/MANUAL）字段并落库 |
| 今日考勤视图需要周视图、地点选项、工时与提示 | 适配层用 `/today` + `/calendar` 组装；后端 `TodayShift` 补 `breakMinutes`，工时按班次休息时长扣除 |
| 月历：后端仅返回有排班/打卡/请假/加班的日期，且无迟到早退分钟 | 适配层补全整月（无排班按休息处理），`CalendarDay` 补 `lateMinutes/earlyMinutes/breakMinutes` |
| 打卡记录：后端按单次打卡返回，前端需要按日聚合 | 适配层按 `workDate` 聚合上下班时间、工时与状态，并与月历同日数据对齐 |
| 请假/加班：后端返回数组，前端需要 `{items}` 与展示字段 | 适配层包装并映射 `leaveTypeCode→type`、`leaveTypeName→typeLabel`、`days→hours`、`employeeName→applicant`、`createdAt→submittedAt` |
| 新建请假：前端提交假期 code，契约要求 `leaveTypeId` | `api.js` 真实分支读取 `/meta` 假期字典，将 code 解析为 `leaveTypeId` 后提交 |
| 审批入参：前端统一 `{comment}` | 通过接口直接透传；驳回接口后端 `reason` 缺省回落 `comment`，两侧兼容 |
| 异常状态与处理入参：前端 `APPEALING`/`{result,remark}`，后端 `APPEALED`/`{resolution,accepted}` | 适配层双向映射；`result=维持原判` 映射 `accepted=false`，其余映射 `true` |
| 月度汇总：前端需要扁平 `employeeCount/workDays/attendanceRate/missingCount/byDepartment/statusLabel` | 适配层由 `employees[]+totals` 聚合；出勤率按 `presentDays/workDays` 计算，缺勤口径取 `absentDays`，页面列名统一为「缺勤」 |
| 团队看板：后端只返回当日成员行 | 适配层并发取待审批请假/加班与月度汇总，组装今日统计、本月概览与待审批列表 |
| 元数据：后端选项为 `{code,label}`，前端需要 `{value,label}` 与排班员工选项 | 适配层转换选项并合并 `/api/hcm/employees` 生成排班员工下拉 |
| 权限点缺失 | 新增 IAM `V11__attendance_permissions.sql`，按平台管理员/租户管理员/HR 管理员/HR 经理/员工授予 `att:*`；缺失时真实模式全部 403 |

**能力补齐**

- 打卡地点持久化：`att_clock_record` 新增 `location`、`location_source`（`V7__attendance_clock_location.sql`），H2 与 PostgreSQL 共用可移植 DDL。
- 班次更新统一路径参数后，前端编辑班次不再依赖请求体携带 `id`。
- 今日班次补 `breakMinutes`，月历补迟到/早退分钟与休息时长，前端工时与异常展示不再依赖估算。
- 应用中心去重：后端清单已返回 `fl-hcm-att` 时不再插入前端合成入口，保证「组织人事 / 考勤与排班」双入口不重复。
- 月结后前端重新拉取汇总，展示口径与后端落库结果一致。

**已知限制**

- 打卡地点为前端内置选项，服务端只持久化地点文本，未实现地理围栏半径校验。
- 排班弹窗中的「备注、适用部门、排班人数」为前端展示字段，契约未提供，提交时忽略。
- 请假/加班列表契约未返回部门，列表中部门信息留空。
- 加班补偿方式选择「加班费」时仅记录 `compTime=false`，不产生调休额度。
- 月结后反月结未实现；月结锁定后打卡、请假、排班均返回 409。

### 3.4 固定资产（FL-EAM-01）集成说明
集成分支 `eam-integration`，基线 P9 `083e2d8`，合并来源：后端 `2be4ce4`（本地 `eam-backend`）、前端 `9d8acc4`（本地 `eam-frontend`）。两个 bundle 内的分支都叫 `att-integration`，按 bundle 分别 fetch 到本地 `eam-backend` / `eam-frontend` 后再合并；两侧改动文件无交集，两次合并均无冲突、未做手工冲突解决，合并后按契约做了收敛与必要补齐。

**契约收敛（`ecosystem/contracts/openapi/eam.yaml` ↔ `frontend/apps/eam-app/src/{api.js,backend.js}`）**

以契约与后端实现为事实源，前端适配层做最小修正，未改动业务逻辑：

| 差异 | 处理 |
| --- | --- |
| 路径：前端 `/api/eam/meta`、`/depreciations[/preview|/{id}]`、`/inventories[/{id}|/{id}/tasks/{tid}/check|handle]` | 统一为契约路径：`/meta/options`、`/depreciation/preview`、`/depreciation/runs[/{runId}]`、`/inventory/plans[/{planId}]`、`/inventory/tasks/{taskId}/check`、`/inventory/plans/{planId}/differences`、`/inventory/plans/{planId}/surplus` |
| 资产状态：前端 `IN_USE/IDLE/BORROWED/REPAIRING/PENDING_SCRAP/SCRAPPED`，后端 `IDLE/IN_USE/BORROWED/REPAIRING/LOST/DISPOSED` | 前端枚举与标签统一为后端取值：「待报废/已报废」改为「盘亏待处置 `LOST` / 已处置 `DISPOSED`」，报废不再落中间态 |
| 报废动作：前端「待报废」中间态，后端 `dispose` 直接处置 | 动作统一为 `dispose`（`disposeType=SCRAP`），提交后直接 `DISPOSED` 并写时间线；已处置资产全部动作禁用，权限点 `eam:asset:dispose` |
| 动作名：前端 `requisition/return-borrow/scrap` | 统一为契约动作 `issue/give-back/dispose`；`return/transfer/borrow/repair` 同名保留。表单多余字段（员工编号、预计归还/完成日期）不再提交 |
| 折旧预览/执行/明细：前端 `amount`、`alreadyRun`、行 `name/accumulatedBefore/netValueAfter`；契约 `totalAmount`、`items[].assetName/netBefore/netAfter/accumulatedAfter` | 适配层映射 `totalAmount→amount`、`assetName→name`、`netBefore→accumulatedBefore`、`netAfter→netValueAfter`；`alreadyRun` 由同期间批次是否存在推导（契约预览不返回该标记）；契约无跳过项时 `skippedCount=0` |
| 盘点：前端 `NORMAL/DEFICIT/LOCATION_MISMATCH`、`/{planId}/tasks/{taskId}/handle` | 统一为 `FOUND/MISSING/SURPLUS`；差异处理改走 `POST /inventory/plans/{planId}/differences`，按 `items[{taskId,action,remark}]` 提交，动作只有 `CONFIRM_LOSS`（盘亏）、`CONFIRM_GAIN`（盘盈）；「位置不符」并入 `FOUND`（实盘地点与台账不同） |
| 盘点流程：前端无开始/结束动作，后端 `DRAFT→IN_PROGRESS→COMPLETED` | 盘点视图补「开始盘点 / 登记盘盈 / 结束盘点」，与 `POST /inventory/plans/{id}/start|close`、`POST /inventory/plans/{id}/surplus` 对齐 |
| 详情包装：契约 `{asset,timeline}`、`{plan,tasks}` | 适配层展开，并映射时间线 `eventType/eventTypeLabel/eventDate/remark` |
| 资产总览：前端首页依赖 `/api/eam/overview`，契约与后端缺失 | 后端新增 `GET /api/eam/overview`（`EamOverviewService`），契约补 `EamOverview` 等 schema；`monthlyDepreciation` 已计提取批次金额、未计提取试算金额 |
| 分类主数据：`/meta/options` 只返回 `{id,code,name}` | 前端分类下拉改用 `GET /api/eam/categories`（含折旧方法/年限/残值率），元数据接口作为兜底 |
| 资产卡片折旧明细：契约未提供 | 前端并发调用 `GET /api/eam/depreciation/details?assetId=` 补折旧明细表 |
| 折旧方法：前端 4 种，后端仅支持直线法与双倍余额递减 | 前端方法字典收敛为 2 种，未实现的算法不再展示 |
| 购置入参：前端 `originalValue/startDate/status/brand/quantity/supplier/warrantyEnd` | 仅提交契约字段 `name/categoryId/departmentId/locationId/spec/purchaseDate/originalCost/custodianName/remark`；入账状态固定为在库，冗余字段在表单中标注「待主数据/合同接口接入」 |
| 盘点计划：前端支持分类/地点/范围文本 | 契约 `CreatePlanRequest` 仅支持部门范围与起止日期，前端移除无效筛选，改为部门范围 + 计划日期 |
| 分类/地点主数据：前端含 `description`、`company` | 契约无对应字段，前端移除输入与列表列，避免写入静默丢失 |

**能力补齐**

- `GET /api/eam/overview`：总览一次性返回在册数量、原值/净值/累计折旧、本月折旧、分类与部门结构、状态分布、最近 8 条变更、当期计提状态、进行中盘点计划与待盘任务；本月折旧与折旧页同口径（已计提取批次金额，未计提取试算金额）。契约、`EamOverviewService`、`EamSmokeFlowTest` 断言同步补齐。
- 盘点「开始 / 登记盘盈 / 结束」入口与差异处理后刷新计划汇总，使真实模式盘点流程可完整走通。
- `scripts/dev/start-local.sh` 增加固定资产微应用静态站点（5178）与启动清单输出，工作台 `/apps/eam` 可直接装载。

**已知限制**

- 资产卡片的品牌、数量/单位、供应商、保修截止、启用日期在契约中无字段，仅作登记参考，不落库。
- 资产折旧明细按计提批次反查，未计提期间不展示计划折旧日程（契约未提供逐月计划表）。
- 盘盈登记按分类默认政策计提，暂不支持在盘盈弹窗内指定年限与残值率。
- 折旧方法仅直线法与双倍余额递减法；年数总和法、不计提折旧未实现。
- 员工编号（`custodianId`）透传但不参与组织校验，人员主数据接入前不校验在职状态。
- 折旧凭证依赖财务会计期间数据：EAM 计提期间须已存在于 FIN 期间表（种子为 2026-01~2026-12），跨年期间需先在 FIN 建期，否则事件消费仅记录失败、不生成凭证。
- 当期计提只覆盖「购置日期早于当期首日」的资产，当月购置资产从次月起计提（与会计口径一致，非缺陷）。

**本轮执行结果**

| 项目 | 结果 |
| --- | --- |
| `mvn -B test` | 14 个模块、167 个用例全部通过（EAM 18 个用例含总览与预览一致性断言） |
| `npm install` / `npm run build` | 通过，产出工作台、管理端、费用、组织人事、财务会计、固定资产六个前端产物 |
| `npm test -w @fl/workbench` | 通过（18 个用例） |
| `npm test -w @fl/eam-app` | 通过（9 个测试文件、49 个用例） |
| `python3 scripts/ci/smoke-test.py`（H2） | 通过（120 项检查，含 EAM 购置/领用/折旧/盘点/处置与 FIN 折旧凭证） |
| PostgreSQL `postgres` profile | 本机无 PostgreSQL 实例，未执行；沿用 3.1 已验证结论，EAM 另带 `EamRlsPolicyMigrationTest` 覆盖 RLS 迁移脚本 |

端口说明：本机 8087 / 8088 已被占用，按 README 用 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖启动，网关 `FL_HCM_URI` / `FL_FIN_URI` 由脚本同步；固定资产服务使用默认 8089。

真实模式浏览器联调链路（全部请求命中 `/api/eam/**`，无 mock）：资产管理员登录 → 工作台 → 应用中心「丰麟云资产·固定资产」→ 购置登记 → 折旧预览/计提 → 财务端查看折旧凭证 → 盘点任务录入/差异处理 → 报废处置；资产台账、折旧批次明细与凭证金额一致。

本轮联调数据（可用于复核）：新购资产 `FL-2026-0021`（电子设备 / 研发中心 / 原值 24,000 / 购置 2026-11-20）入账为在库，领用给陈可后转在用；2026-12 计提 21 项、合计 ¥107,612.50（该资产月折旧 ¥633.33，累计 ¥633.33，净值 ¥23,366.67）；财务自动生成凭证 `记-202612-0001`，借 660206 折旧费 / 贷 1602 累计折旧各 ¥107,612.50，与批次金额一致；盘点计划 `PD-2026-001` 录入 5 项（4 项账实相符、1 项盘亏），盘亏核销后资产 `FL-2026-0005` 转为盘亏待处置，报废处置后为已处置，总览显示在册 21 项、已处置 1 项、本月折旧已计提。

### 3.5 合同全生命周期（FL-GRC-01）集成说明

集成分支 `grc-integration`，基线 P11 `b0f9aaf`，合并来源：后端 `67e2feb`（本地 `grc-backend`）、前端 `3c5e4dd`（本地 `grc-frontend`）。两个 bundle 都含 `eam-integration` 分支名，按 bundle 分别 fetch 到本地 `grc-backend` / `grc-frontend` 后再合并；两侧改动文件无交集，两次 `--no-ff` 合并均无冲突。

**契约收敛（`ecosystem/contracts/openapi/grc.yaml` ↔ `frontend/apps/grc-app/src/{api.js,backend.js}`）**

以契约与后端实现为事实源，前端适配层和少量后端只读投影做最小修正，未改动合同状态机业务规则：

| 差异 | 处理 |
| --- | --- |
| 路径：前端 `POST /contracts/{id}/change`，契约 `/changes` | 适配层将动作 `change` 映射为 `/changes`，其余 `submit/approve/sign/renew/terminate/archive` 同名 |
| 相对方路径：前端优先 `/counterparties` 并 404 回退 `/parties` | 契约只有 `/counterparties`，移除 `/parties` 回退，统一走 `/counterparties` |
| 字段：`contractNo/code`、`counterparty/party`、`expireDate/endDate` | 适配层兼容读取，视图统一 `contractNo/counterpartyName/expireDate`；写入统一 `contractNo/counterpartyId/startDate/endDate` |
| 起草入参：前端 `type/effectiveDate/expireDate/owner/department`，契约 `typeId/startDate/endDate/ownerName/departmentName` | 适配层双向翻译；`typeId` 兼容类型 ID、类型编码（`CTR-SALES`）与分类（`SALES`），后端 `requireType` 同步支持 |
| 签署入参：前端 `signer/method(ESIGN/PAPER)/date`，契约 `signType(INTERNAL/SCAN)/signerName/signedAt/fileName` | `ESIGN→INTERNAL`、`PAPER→SCAN`，日期转 ISO-8601；SCAN 自动补扫描件文件名，满足后端校验 |
| 变更入参：前端 `summary/amount(变更后总额)/expireDate`，契约 `title/amountDelta/effectiveDate` | `summary→title`，`amount - currentAmount→amountDelta`；契约补 `endDate` 并将变更后到期日落入合同（未传保持原值） |
| 续签入参：前端 `expireDate/amount`，契约 `newStartDate/newEndDate/amount` | `expireDate→newEndDate`，`newStartDate` 留空由后端按原到期日次日推导；续签返回新合同，原合同置 `RENEWED` |
| 终止/归档入参：前端 `terminateDate/date/reason/remark` | `terminateDate→terminatedAt`（ISO-8601），`reason/remark` 透传；归档只传 `remark` |
| 状态枚举：后端 `SIGNED/PERFORMING`，前端视图 `ACTIVE`；后端驳回回 `DRAFT`，无 `REJECTED/EXPIRED` | `SIGNED/PERFORMING→ACTIVE` 统一执行中视图，动作仍由后端校验；新增 `RENEWED` 标签；合同列表 `status=ACTIVE/EXPIRED` 由后端映射为 `SIGNED+PERFORMING` / 到期区间 |
| 详情时间线：前端需要 `timeline`，契约 `ContractDetail` 未提供 | 契约补 `timeline` 与 `TimelineItem`；后端按创建、审批、签署、变更、续签、终止、归档记录生成倒序时间线 |
| 合同看板：前端调用 `/api/grc/overview`，契约与后端缺失 | 后端新增 `GET /api/grc/overview`（总数/执行中/待审批/待签署/30 天到期/归档、按类型与状态分布、到期合同、最近动态），契约补 `GrcOverview` 等 schema |
| 到期提醒：前端传 `days`，契约无该参数；提醒缺少相对方/负责人/金额 | 契约补 `days` 与 `counterpartyName/ownerName/amount`；后端提醒查询 LEFT JOIN 合同主档补齐字段，`dueDate→expireDate`、按 `days` 过滤（含近 30 天已到期） |
| 提醒扫描：前端无入口 | 到期提醒页补「扫描到期提醒」按钮（需 `grc:contract:write`），调用 `POST /api/grc/reminders/scan` 后刷新列表 |

**能力补齐**

- `scripts/dev/start-local.sh` 增加合同微应用静态站点（5179）与启动清单输出，工作台 `/apps/grc` 可直接装载。
- 合同详情时间线、合同看板、提醒扫描与提醒字段补齐后，真实模式可完整走通「起草→提交→审批→签署→变更→续签→终止→归档」并在列表/详情/提醒之间保持状态一致。

**已知限制**

- 契约 P0 未落合同模板、条款选择、自动续签、附件与签署文件上传字段；前端表单保留这些输入，但真实接口会忽略，不影响生命周期主链。
- 合同类型、相对方、负责人主数据来自 GRC 自身元数据；负责人下拉在真实模式下回退为当前登录人（后端未提供员工目录接口），部门为自由主数据。
- 终止原因仅写入领域事件与审计，合同主档未持久化终止原因；详情展示以终止时间与时间线为准。
- 合同到期状态由 `endDate` 计算，后端状态机不落 `EXPIRED`；前端「已到期」筛选由后端映射为执行中且已过到期日。

**本轮执行结果**

| 项目 | 结果 |
| --- | --- |
| `mvn -B test` | 通过：15 个模块、182 个用例、0 失败 |
| `npm install` / `npm run build` | 通过：工作台、管理端、费用、组织人事、财务会计、固定资产、合同 7 个前端产物均构建成功 |
| `npm test -w @fl/workbench` | 通过（5 个测试文件、19 个用例） |
| `npm test -w @fl/grc-app` | 通过（8 个测试文件、31 个用例） |
| `python3 scripts/ci/smoke-test.py`（H2） | 通过：全部冒烟用例通过 |
| PostgreSQL `postgres` profile | GRC 单域通过：PostgreSQL 16 实例 + RLS 下完成合同全生命周期、看板、提醒扫描；全量 `smoke-test.py` 在 P9 固定资产「领用」处被既有 SQL 的 PostgreSQL 参数类型推断问题阻断（`CASE WHEN ? IS NULL`，`could not determine data type of parameter $5`），与 GRC 无关，未在本分支修复 |

端口说明：本机 8087 被占用，按 README 用 `FL_HCM_PORT=18087` 覆盖启动，网关 `FL_HCM_URI` 由脚本同步；合同服务使用默认 8091，前端合同微应用使用 5179。

真实模式浏览器联调链路（全部请求命中 `/api/grc/**`，无 mock）：合同管理员登录 → 工作台 → 应用中心「合同全生命周期」→ 新建合同 → 提交审批 → 审批通过 → 签署 → 变更 → 续签 → 新合同提交/审批/签署 → 终止 → 归档；到期提醒页扫描后可见提醒，详情时间线与列表状态一致。

本轮联调数据（可用于复核）：新建 `FL-CT-2026-0013`（销售合同 / 上海云创科技有限公司 / ¥500,000.00 / 2026-12-18 至 2026-12-31），提交审批 → 审批通过 → 签署（王合同，2026-12-18）→ 到期提醒扫描后列表显示剩余 13 天、相对方/负责人/金额齐全 → 变更金额至 ¥600,000.00、到期日 2027-02-28（时间线出现 `变更 BG-2026-001`）→ 续签生成 `FL-CT-2027-0014`（¥650,000.00 / 至 2028-02-28），原合同状态 `RENEWED`；新合同再次提交/审批/签署后状态 `SIGNED`，随后终止（2026-12-18，原因「项目提前结束」）并归档为 `ARCHIVED`。列表状态与详情时间线一致；另用 `FL-CT-2026-0016` 复核「签署完成 18:19 → 合同变更 18:20」时间线倒序正确。

联调中修正的冒烟用例：原脚本前半段断言员工访问合同返回 403，后半段却用员工 `lisi` 断言第二租户合同列表 200，二者矛盾；按最小权限原则保留员工 403，第二租户隔离改用 `tenantadmin2` 验证 total=0。审计检查因新增 EAM/GRC 审计事件将 `limit=50` 调到 `limit=200`，避免报销提交事件被挤出首页。PostgreSQL 侧同一 GRC 全生命周期脚本验证：`DRAFT→PENDING_APPROVAL→APPROVED→SIGNED→PERFORMING→RENEWED`，续签合同 `SIGNED→TERMINATED→ARCHIVED`，看板总数 12、到期提醒 5 条，RLS 租户上下文正常。

---

### 3.6 薪酬与个税（FL-HCM-03 / P15）集成说明

**交付形态**

- 后端：`backend/domains/pay` 独立服务（8092，独立库 `fl_pay`，Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql`，PostgreSQL `V100__pay_rls.sql`；财务会计 `V4__payroll_accounts.sql` 增加工资凭证科目），网关新增 `/api/pay/**` 路由。
- 前端：`frontend/apps/pay-app` 独立 ESM 微应用（5180），由工作台 `/apps/pay` 装载，与管理端分离；权限点驱动「全量 / 员工自助 / 无权限」三种视图。
- 契约：`ecosystem/contracts/openapi/pay.yaml`（1269 行，26 个操作）、`ecosystem/contracts/events/fl.pay.payroll.approved.v1.schema.json`、`fl.pay.payslip.issued.v1.schema.json`。

**算薪状态机（前后端与契约一致）**

`DRAFT`（草稿/已试算）→ `PENDING_APPROVAL`（提交审批）→ `APPROVED`（审批通过）→ `LOCKED`（锁定归档）；驳回回到 `DRAFT`。工资条状态 `ISSUED`；银行代发文件状态 `GENERATED`。算薪向导按同一状态机呈现 5 步：选择期间 → 薪酬试算 → 提交审批 → 审批 → 锁定归档；「数据校验」以提示项（人员范围 / 考勤月结 / 银行卡 / 薪资档案）呈现，不再占用独立状态。

**契约对齐与最小修正（P15 集成）**

| 项目 | 处理 |
| --- | --- |
| 接口路径 | 前端 `api.js` 真实模式全部改为契约路径：`/profiles`、`/salary-items`、`/social-configs`、`/payroll/batches`（含 `/{id}/items|calculate|submit|approve|lock|payslips|bank-file`）、`/payslips`、`/tax-details`、`/attendance/sync`；演示数据路径保留在 `createMockApi` 内，仅 mock 模式命中 |
| 字段命名 | 适配层 `backend.js` 以契约字段为主键（`periodNo`、`employeeName`、`allowanceAmount`、`bonusAmount`、`grossAmount`、`socialEmployee`、`fundEmployee`、`taxAmount`、`netAmount`、`recordCount`…），并保留演示数据别名兼容 |
| 状态枚举 | 前端 `PAYROLL_STATUSES` 收敛为契约 4 态，`PAYSLIP_STATUSES` 为 `ISSUED`，`BANK_BATCH_STATUSES` 为 `GENERATED`，薪资档案状态为 `ACTIVE/DISABLED`；演示数据同步改造，避免演示与真实两套枚举 |
| 算薪向导 | 去掉契约不存在的 `VALIDATED/CALCULATED` 中间态与「数据校验」动作，主操作按状态机切换（试算 / 提交 / 审批 / 锁定）；锁定后由前端串联调用 `POST /payslips` 幂等发放工资条，符合「锁定即可见工资条」的产品口径 |
| 薪酬看板 | 契约未单列看板接口，由 `/payroll/batches`（本期批次 + 近 6 期）+ `/{id}/items` + `/profiles` 组合聚合出应发/实发/个税/社保、部门分布、趋势、校验项与待办 |
| 工资条导出 | 契约未提供导出接口，前端按 `/payslips` 结果在端侧生成同口径 CSV（期间/工号/姓名/部门/应发/社保/公积金/个税/其他扣款/实发/开户行/卡号） |
| 银行代发 | 契约只提供按批次的 `GET /payroll/batches/{batchId}/bank-file`（幂等生成并返回 CSV 文本），前端以批次为维度列出已审批/已锁定批次的代发文件，下载直接复用返回内容；银行选择仅作展示（后端固定 `ICBC` 模板） |
| 个税明细 | `TaxRecord` 无部门字段，列表部门列留空；月度预扣明细由 `/tax-details?employeeId=` 的历史记录聚合（取近 6 期），不改后端 |
| 薪资档案字段 | 契约只有 `baseSalary/allowanceAmount/bonusAmount/otherDeduction` 三个收入项，页面把「岗位津贴 + 综合补贴」合并写入 `allowanceAmount`、「绩效标准」写入 `bonusAmount`；专项附加扣除由 `/special-deductions` 台账维护，档案页不再编辑；薪资项目以 `category/defaultAmount/status` 替代演示版的 `formula/remark` |
| 员工自助范围 | `V14__pay_permissions.sql` 授予 `EMPLOYEE` 仅 `pay:payslip:read`；`PayPayslipService` 对无 `pay:read` 的账号按登录用户在 HCM 花名册解析员工 ID 强制本人范围，列表与详情越权返回 403/空集，前端不再依赖 `pay:read` 接口补充档案信息 |
| 社保配置选择 | 前端按 `/meta/options` 的 `defaultCity` 选择对应城市配置（避免按城市编码排序误选北京配置） |

**启动与验证**

```bash
# H2（默认）全量启动：8 个后端服务 + 网关 + 7 个前端应用（含薪酬微应用 5180）
bash scripts/dev/start-local.sh

# 端口被占用时（本环境 8087/8088 被占用）：
FL_HCM_PORT=18087 FL_FIN_PORT=18088 \
FL_HCM_HEALTH_URL=http://localhost:18087 FL_FIN_HEALTH_URL=http://localhost:18088 \
bash scripts/dev/start-local.sh

# 冒烟（含薪酬主链：算薪→审批→工资条→银行代发→工资凭证→锁定→员工自助本人范围）
python3 scripts/ci/smoke-test.py
```

**已知限制与未完成项**

- 契约未提供薪酬看板聚合、工资条导出、代发文件列表与下载接口，均在前端组合实现；数据量增大后建议下沉为后端聚合接口。
- 银行代发文件仅 `ICBC` 固定模板，银行选择未参与文件生成；代发结果回写（已提交/已发放）未纳入本期契约。
- 工资条「已查看/已确认」回执、工资条推送渠道、反锁定流程未实现；锁定视为终态。
- 薪资档案不支持按生效日期分段调薪（仅保留单份生效档案），调薪历史依赖审计日志。
- 个税明细缺少部门与专项附加扣除分项明细，专项附加扣除由独立台账维护，页面未提供维护入口。
- 工资凭证按审批通过事件生成，科目映射使用固定演示科目（660207/2212/2213/2222/1002），未提供租户级科目映射配置。

### 3.7 协同办公（FL-OAC-01 / P16）集成与 P0 收口

**集成方式**

- 集成分支 `oac-integration`，基线 P15 `f779b6a`；两个 bundle 均含 `pay-integration` 分支，故按 bundle 分别 fetch 为 `oac-backend`（后端 `ee16eeb`）与 `oac-frontend`（前端 `7764950`）后再合并。
- 两次 `merge --no-ff` 均无冲突（后端只新增 `backend/domains/oac`、契约、网关路由、启动脚本；前端只新增 `frontend/apps/oac-app` 与工作台路由/清单），合并后统一补齐 README 与部署编排。
- 后端：`backend/domains/oac` 独立服务（8093，独立库 `fl_oac`，Flyway `V1__init.sql`/`V2__outbox.sql`/`V3__seed.sql` + PostgreSQL `V100__oac_rls.sql`），网关新增 `/api/oac/**` 路由。
- 前端：`frontend/apps/oac-app` 独立 ESM 微应用（5181），由工作台 `/apps/oac` 装载，保留「演示数据 / 真实接口」开关（`VITE_OAC_MOCK`、`?oacMock=0`、localStorage `fl.oac.mock`）。
- 契约：`ecosystem/contracts/openapi/oac.yaml`（1474 行，41 个操作）+ `fl.oac.announcement.published.v1`/`fl.oac.meeting.created.v1`/`fl.oac.task.assigned.v1` 事件 schema。

**契约对齐与最小修正（`oac.yaml` ↔ `frontend/apps/oac-app/src/api.js`）**

| 项目 | 差异 | 处理 |
| --- | --- | --- |
| 接口路径 | 前端演示层使用 `/oac/overview`、`/oac/folders`、`POST /documents/{id}/versions`、`PATCH /tasks/{id}/status` | 真实模式全部改为契约路径：`/document-folders`、`PUT /documents/{id}`（内容变更即升版）、`PUT /tasks/{taskId}`（携带 `status`）；`overview` 契约无此接口，由公告（`PUBLISHED`）+ 任务 + 当日会议 + 当日日程 + 文档总数在前端 `api.js` 聚合 |
| 公告分类 | 前端用类别 code，契约用 `categoryId` | 前端分类常量与种子 code 对齐为 `NOTICE/POLICY/ACTIVITY`；真实模式先取 `/announcement-categories` 建立 `code ↔ id` 映射，列表筛选传 `categoryId`，新建传 `categoryId` |
| 公告发布 | 前端一次「立即发布」 | 真实模式先 `POST /announcements` 建草稿，`publish !== false` 时再 `POST /{id}/publish`，保持「草稿→发布」状态机 |
| 已读回执 | 契约回执明细 `ReadReceiptRecord{userId,userName,readAt}`，且需 `oac:announcement:write` | 前端在详情页读取回执明细，403 时降级为空列表；回执口径与后端一致（按人去重） |
| 公告应读人数 | 契约无 `totalCount` | 列表与详情按「已读 N 人」展示，占比仅在 `totalCount` 存在时计算（本次未在契约中臆造字段） |
| 公告优先级/范围 | 契约无 `priority`/`audience`/`department` | 真实模式统一回落为「普通 / 全体员工 / 分类名」，演示数据仍保留完整字段 |
| 文档可见性 | 前端 `ALL/DEPARTMENT/PRIVATE`，契约 `PUBLIC/DEPARTMENT/PRIVATE` | 前端常量与演示数据统一为 `PUBLIC`，筛选参数 `permission → visibility` |
| 文档版本 | 前端期望 `version: 'v1.0'`、`versions[]` | 适配层由 `currentVersion` 生成 `v{n}`，版本列表取 `GET /documents/{id}/versions` 并标记 `current` |
| 会议状态 | 前端 `SCHEDULED/ONGOING/COMPLETED/CANCELLED`，契约 `BOOKED/FINISHED/CANCELLED` | 前端常量、演示数据与看板徽标统一为契约 3 态，去掉契约不存在的 `ONGOING` |
| 参会人回执 | 前端 `PENDING`，契约 `INVITED/ACCEPTED/DECLINED` | 前端 `RSVP_META` 与演示数据统一为 `INVITED`，列表展示「待回复/已接受/已拒绝」 |
| 会议纪要 | 前端提交 `{minutes}`，契约 `MinutesRequest{content}` | 适配层改传 `{content}`，读取 `GET /meetings/{id}/minutes`（404 视为无纪要） |
| 会议室 | 前端硬编码演示会议室 `room_yunshu` 等 | 新增 `GET /meeting-rooms` 读取，工作台把租户会议室传入预约表单（演示模式仍用内置会议室） |
| 日程类型 | 前端 `MEETING/FOCUS/REVIEW/TRAVEL/PERSONAL`，契约 `PERSONAL/TEAM` | 适配层按 `PERSONAL|FOCUS → PERSONAL`、其余 → `TEAM` 双向映射；筛选 `scope` 传 `PERSONAL/TEAM` |
| 任务状态 | 前端 `TODO/DOING/REVIEW/DONE`（4 态，含「重新打开」），契约 `TODO/IN_PROGRESS/DONE/CANCELLED` | 前端收敛为 `TODO/IN_PROGRESS/REVIEW/DONE/CANCELLED` 5 态（去掉 `DOING` 别名与已完成为终态的「重新打开」动作）；后端补齐 `REVIEW` 状态与 `IN_PROGRESS→REVIEW`、`REVIEW→IN_PROGRESS`、`REVIEW→DONE` 流转，保留 `IN_PROGRESS→DONE` 直通兼容 |
| 任务字段 | 演示层 `owner/dueAt/progress/code/tags/collaborators` | 适配层由 `assigneeName/dueDate/status/comments` 生成，`code` 由任务 id 派生；评论字段 `author/at` ↔ `authorName/createdAt` |
| 时间格式 | 后端返回 UTC ISO-8601 | 适配层统一转本地时区日期时间，保证月历、周视图与「今天/明天」判断正确 |

**能力与工程补齐**

- 后端任务状态机新增 `REVIEW`（各态标签、`statusCounts`、`meta/options` 同步），并补 `OacTaskFlowTest` 的 待处理→进行中→待验收→退回→待验收→已完成 用例。
- `infra/database/postgres/init.sql` 增加 `fl_oac` 库；`deploy/docker-compose.yml` 增加 `fl-biz-oac` 服务与网关 `FL_OAC_URI`；`config/env/.env.example` 补 `FL_OAC_URI`、`FL_OAC_EVENT_SUBSCRIBERS`、`VITE_OAC_APP_URL`。
- `scripts/dev/start-local.sh` 增加协同办公微应用静态服务（5181）与启动横幅；`scripts/ci/smoke-test.py` 增加协同办公主链与 P0 应用中心八单元断言。

**验证结果（本次实际执行）**

| 项目 | 结果 |
| --- | --- |
| `mvn -B test` | 通过：17 个模块、95 个测试类、220 个用例、0 失败（协同办公 26 个） |
| `npm install` / `npm run build` | 通过：9 个前端产物（工作台、管理端、费用、组织人事、财务会计、固定资产、合同、薪酬、协同） |
| `npm test -w @fl/workbench` | 通过：5 个测试文件、21 个用例 |
| `npm test -w @fl/hcm-app` | 通过：11 个测试文件、46 个用例 |
| `npm test -w @fl/fin-app` | 通过：8 个测试文件、44 个用例 |
| `npm test -w @fl/eam-app` | 通过：9 个测试文件、49 个用例 |
| `npm test -w @fl/grc-app` | 通过：8 个测试文件、31 个用例 |
| `npm test -w @fl/pay-app` | 通过：6 个测试文件、20 个用例 |
| `npm test -w @fl/oac-app` | 通过：7 个测试文件、33 个用例 |
| `python3 scripts/ci/smoke-test.py`（H2） | 通过（含协同办公主链与 P0 八单元） |
| `python3 scripts/ci/smoke-test.py`（`postgres` profile） | 通过；`fl_oac` 迁移 `V1/V2/V3/V100` 成功，14 条租户 RLS 策略生效 |
| 真实模式浏览器联调 | 通过：协同首页聚合 → 公告发布+已读回执 → 文档 v1→v2 → 会议预约+时段冲突 409+纪要 → 任务看板 待处理→进行中→待验收→已完成；页面全程显示「真实接口」 |
| P0 应用中心八单元 | 通过：`fl-exp`/`fl-hcm`/`fl-hcm-att`/`fl-fin`/`fl-asset`/`fl-ctr`/`fl-pay`/`fl-oa` 均可见、可启动、有真实业务内容，非 404/降级 |

**P0 八个单元与端口**

| 单元 | 应用标识 | 微应用端口 | 服务端口 |
| --- | --- | --- | --- |
| 费用报销 | `fl-exp` | 5175 | 8085（复用网关 `/api/expense/**`） |
| 组织人事 | `fl-hcm` | 5176 | 8087 |
| 考勤与排班 | `fl-hcm-att` | 5176（`/apps/hcm?tab=attendance`） | 8087 |
| 财务会计 | `fl-fin` | 5177 | 8088 |
| 固定资产 | `fl-asset` | 5178 | 8089 |
| 合同全生命周期 | `fl-ctr` | 5179 | 8091 |
| 薪酬与个税 | `fl-pay` | 5180 | 8092 |
| 协同办公 | `fl-oa` | 5181 | 8093 |

> 端口占用覆盖：本环境 8087 / 8088 被其它进程占用，按 README 以 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 启动（脚本同步网关 `FL_HCM_URI`/`FL_FIN_URI`），冒烟以 `FL_HCM_HEALTH_URL=http://localhost:18087`、`FL_FIN_HEALTH_URL=http://localhost:18088` 覆盖；其余端口（8080/8081~8086/8089/8090/8091/8092/8093 与 5173~5181）使用默认值。

**已知缺口**

- 契约未提供公告优先级、发布范围、应读人数与协同待办聚合接口，真实模式下分别回落为「普通 / 全体员工 / 已读 N 人」，首页待办由「待处理任务」派生；如需完整口径建议后续补充 `priority`/`audience`/`recipientCount` 字段与 `/api/oac/todos` 聚合接口。
- 参会人回执当前按契约只读展示（`INVITED/ACCEPTED/DECLINED`），契约未提供参会人自助应答接口，回执状态由预约时组织者=ACCEPTED、其余=INVITED 初始化；补「接受/拒绝」需新增 `POST /meetings/{id}/participants/{userId}/attendance`。
- 任务状态机以「已完成为终态」收口，前端去掉了「重新打开」动作；如需回退需在契约与后端状态机同步新增。
- 文档附件、公告附件仅展示元数据（契约只提供附件元数据接口），未实现文件上传存储。
- 协同办公前端仍以内置演示数据做离线预览，真实/演示两套数据结构由 `api.js` 适配层收敛，后续可考虑直接以契约生成 mock。


---

## 3.8 P17 招聘与人才 / 绩效与目标集成说明

招聘与绩效由两个独立交付分支（后端 `13575d2`、前端 `4f4a163`）并入 P0 收口基线 `8546e6f`，集成分支 `talent-integration`。两端对接口径不一致，本分支以 `ecosystem/contracts/openapi/hcm.yaml` + `backend/domains/hcm` 现有实现为唯一契约基线，只调整前端真实模式适配层，不改后端业务规则：

| # | 能力 | 前端原假设 | 后端契约（hcm.yaml / backend/domains/hcm） | 最小修正 |
| --- | --- | --- | --- | --- |
| 1 | 招聘/绩效元数据 | `GET /recruit/meta`、`GET /performance/meta` | 无独立 meta 接口 | 复用组织人事 `GET /api/hcm/meta/options`；界面实际未强依赖 |
| 2 | 招聘需求详情 | 返回需求 + 候选人 + 面试 + Offer | `GET /recruit/requisitions/{id}` 仅返回需求 | 并行拉 `candidates?requisitionId=` 与 `offers` 组装，阶段计数前端派生 |
| 3 | 候选人状态机 | `advance` / `reject` / `restore` 子资源 | 统一 `POST /recruit/candidates/{id}/stage`，`REJECTED` 为终态 | 统一走 stage；`ONBOARD` 不再是合法 stage，转员工前隐藏「恢复候选人」 |
| 4 | 面试列表 | `GET /recruit/interviews` 全局分页 | 仅 `GET /recruit/candidates/{id}/interviews` | 先取 `INTERVIEW/OFFER/HIRED` 候选人，再聚合各自面试 |
| 5 | 面试安排 | `POST /recruit/interviews`，面试官为姓名文本 | `POST /recruit/candidates/{id}/interviews`，`interviewerEmployeeId` | 面试官姓名按花名册解析为员工 ID；`DONE/CANCELLED` 映射为前端 `COMPLETED/CANCELED` |
| 6 | 面试结果 | `result = PASS/HOLD/FAIL` | 仅 `feedback` 文本 + `score` 0-100 | 提交时结论/亮点/顾虑拼为 feedback、1-5 分换算百分制；展示时按分数派生结果 |
| 7 | Offer 创建 | `POST /recruit/offers`，薪资为文本 | `POST /recruit/candidates/{id}/offers`，`baseSalary` 数值 + 币种 | 薪资文本解析为月薪数值（支持 K/万），补 CNY；审批/接受/拒绝路径一致 |
| 8 |  Offer 后阶段 | 接受后候选人直接 `ONBOARD` | 接受后候选人仍为 `OFFER`，转员工需 `OFFER` + `ACCEPTED` | 前端以「OFFER + ACCEPTED」派生「待入职」列；接受时把 `INTERVIEW` 补齐到 `OFFER` |
| 9 | 转员工 | 先 `POST /employees` 建档，再 `convertCandidate({employeeId})` | `POST /recruit/candidates/{id}/convert` 一次性建员工、开通 IAM、回写招聘状态 | 前端直接调用 convert，入职表单字段映射为 `CandidateConvertRequest`，不再二次建档 |
| 10 | 绩效目标 | `GET/POST /performance/goals` | `GET/POST /performance/cycles/{cycleId}/goals` | 目标列表/创建挂到周期路径；`DONE` 映射 `ACHIEVED` |
| 11 | 评价 | `reviews` 全局列表、单条 GET、`/submit`、`/draft` 子资源 | 仅 `GET/POST /performance/cycles/{cycleId}/reviews`，`submit` 为请求体布尔 | 列表/提交统一走周期资源；前端用周期目标补齐「待填写」任务，提交即 upsert |
| 12 | 评价字段 | 业绩/能力/价值观三维 1-5 + 等级 S/A/B+/B/C | 单值 `score` 0-100 + `grade` A/B/C/D | 适配层取三维均值×20 为 score，等级 S→A、B+→B；展示时按 score 等分还原三维 |
| 13 | 校准 | `GET /performance/calibration`、`POST /calibration/{employeeId}` | `POST /performance/cycles/{cycleId}/calibrations`，必须带 `calibratedScore` | 校准名单由周期详情（评价+校准+结果）聚合；提交时取上级/自评分补齐校准分，`remark` → `comment` |
| 14 | 关闭周期 | `POST /performance/cycles/{id}/close` | `POST /performance/cycles/{id}/status`，须 `ACTIVE → CALIBRATION → CLOSED` | 关闭改走 status；校准页新增「进入校准阶段」动作，发布按钮仍一键关闭并生成结果 |
| 15 | 状态枚举 | 周期 `GOAL_SETTING/IN_PROGRESS/SELF_REVIEW/MANAGER_REVIEW` 等 | 周期 `DRAFT/ACTIVE/CALIBRATION/CLOSED`；目标 `DRAFT/ACTIVE/ACHIEVED/CLOSED` | 前端常量补齐契约取值（保留 mock 旧值），展示以契约值为准 |

补充数据：IAM `V17__talent_self_account.sql` 新增演示账号 `zhengshuang`（郑爽，`emp_demo_010`），用于员工自助自评闭环；组织人事员工详情新增「系统账号」区块，转员工后可直接核对 IAM 账号与激活状态。

集成验证结果（2026-12-18，本机真实运行）：

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 242 个用例，0 失败 / 0 错误 |
| 前端依赖与构建 | `npm install`、`npm run build` | 六个微应用 + 工作台构建通过 |
| 工作台测试 | `npm test -w @fl/workbench` | 22 个用例通过 |
| 人力微应用测试 | `npm test -w @fl/hcm-app` | 62 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 全部用例通过（应用清单 14 订阅 / 16 总数） |
| PostgreSQL 冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 全部用例通过；`fl_hcm` 28 条 RLS 策略含 10 张招聘/绩效表 |
| 招聘真实联调 | 浏览器 HR 全流程 | 新建需求 → 开启 → 管道推进 → 面试+反馈 → Offer 审批/接受 → 转员工 → 花名册出现 `P19-0103`，IAM 账号 `p19-0103`（待激活） |
| 绩效真实联调 | 浏览器 HR/员工/经理全流程 | 目标 OKR → 郑爽自评 → 王强上级评 → 校准 B → 关闭周期，结果 7 人、分布 A/B/C 正常 |

> 端口说明：本机 8087（HCM 默认）与 8088（FIN 默认）被预览代理占用，联调统一使用 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088`，并同步 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL` 后再执行冒烟。

## 3.9 P21 应收与收入 / 应付与结算集成说明

应收应付由两个独立交付分支（后端 `cbe8442`、前端 `ee74c96`）并入 P17/P19 收口基线 `066be98`，集成分支 `arap-integration`。两个分支改动文件互不重叠，`git merge` 无冲突；合并后以 `ecosystem/contracts/openapi/fin.yaml` + `backend/domains/fin` 现有实现为唯一契约基线，只调整前端真实模式适配层（`frontend/apps/fin-app/src/api.js`、`ar/backend.js`、`ap/backend.js`）与冒烟断言，不改后端业务规则。

| # | 能力 | 前端原假设 | 后端契约（fin.yaml / backend/domains/fin） | 最小修正 |
| --- | --- | --- | --- | --- |
| 1 | 客户 / 供应商主数据 | `GET/POST /api/fin/ar/customers`、`/api/fin/ap/suppliers` | 统一往来单位 `GET/POST/PUT /api/fin/partners?type=CUSTOMER\|SUPPLIER` | 前端改走 partners，按 `type` 区分；客户等级/行业、简称/地址、供应商类别/开户行契约未建模，以 `remark` 前缀 `extra:` + JSON 透传，编辑往返不丢字段 |
| 2 | 收款核销 | `POST /ar/receipts/{id}/write-off` | `POST /ar/receipts/{id}/allocations`，请求体 `{allocations:[{invoiceId,amount}]}` | 路径与入参对齐 allocations |
| 3 | 付款核销 | `POST /ap/payments/{id}/write-off` | `POST /ap/payments/{id}/allocations` | 同上 |
| 4 | 登记收款 / 付款 | 一次调用即完成登记 + 核销 | 建单 `POST /receipts`（`/payments`）→ 登记 `POST .../confirm` 生成凭证 → 核销 `POST .../allocations` | 适配层按序编排三次真实调用；未填核销明细时只建单 + 登记 |
| 5 | 应收看板 | `GET /ar/dashboard` | 无聚合接口 | 由 `/ar/invoices`、`/ar/receipts`、`/ar/aging`、`/ar/dunning`、`/partners` 真实数据在前端聚合（KPI、账龄占比、TOP 客户、信用预警、近三月趋势），不引入 mock |
| 6 | 应付看板 | `GET /ap/dashboard` | 无聚合接口 | 由 `/ap/invoices`、`/ap/payments`、`/ap/aging`、`/partners` 真实数据聚合（含预付款余额、近期到期） |
| 7 | 催收提醒 | `GET /ar/collections`、`POST /ar/collections/{id}/remind` | `GET /ar/dunning`、`POST /ar/invoices/{invoiceId}/dunning` | 催收清单改由 dunning 映射（`LEVEL_1..4` → 常规/重点/升级）；催收记录登记到发票维度，承诺回款日期并入 note |
| 8 | 预付款 | `GET/POST /ap/prepayments`、`POST /ap/prepayments/{id}/apply` | 付款单的一种：`/ap/payments` + `paymentType=PREPAYMENT` + `allocations` | 列表按 `paymentType` 过滤；登记后立即 `confirm` 生成 1123 预付账款凭证；核销走 `allocations` |
| 9 | 发票状态枚举 | `DRAFT/ISSUED/PARTIAL/PAID/OVERDUE/VOID` | `DRAFT/ISSUED/PARTIALLY_RECEIVED/SETTLED/CANCELLED`（应付为 `REGISTERED/PARTIALLY_PAID/SETTLED`） | 适配层映射为展示枚举，逾期由到期日 + 未收金额推导；筛选 `OVERDUE` 时按全量未结发票本地过滤 |
| 10 | 收款/付款单状态 | `DRAFT/PARTIAL/ALLOCATED`（DRAFT 表示待核销） | `DRAFT/CONFIRMED/PARTIALLY_ALLOCATED/ALLOCATED` | `CONFIRMED` 展示为「待核销」，`PARTIALLY_ALLOCATED` → `PARTIAL` |
| 11 | 税率 | 百分比 13 | `taxRate` 为 0–1 小数（0.13），`amountNet` 必填且 > 0 | 入参 `taxRate/100`，出参 `taxRate*100` 展示；税额按含税金额倒算，保证 `amountNet + taxAmount = totalAmount` |
| 12 | 发票明细行 | 表单含明细行数组 | 契约未建模发票行（仅 `amountNet/taxRate/taxAmount/description`） | 创建表单实际只提交金额与税率，无需行数组；详情按不含税金额与税率还原一行展示，账实一致 |
| 13 | 供应商发票号 | 必填 `invoiceNo` | 采购发票 `sourceRef` 存外部票号，`invoiceNo` 为系统单号 | 入参写 `sourceRef`，详情「供应商发票号」读取 `sourceRef` |
| 14 | 收款/付款方式 | `BANK/ACCEPTANCE/CASH/OFFSET` | `BANK/CASH/OTHER` | `ACCEPTANCE/OFFSET` 归并为 `OTHER`，前端常量补充「其他」展示 |
| 15 | 分页上限 | 前端按 `size=200/500` 拉取 | `size` 校验 1–100（超出返回 400） | 适配层新增按页取全量（100/页，上限 500），看板与主数据不再超限 |
| 16 | 账龄口径 | 五档 key `CURRENT/D1_30/...` | `NOT_DUE/D1_30/D31_60/D61_90/D90_PLUS` + 按往来单位行列式汇总 | `NOT_DUE` 映射 `CURRENT`，行式汇总还原为前端 `buckets` 结构，占比按合计计算 |

业务口径（与契约一致）：

- 销售发票 `DRAFT` 可改可取消；`issue` 同时完成开具与收入确认并生成「借 1122 应收账款 / 贷 6001 主营业务收入 / 贷 2221 应交税费」凭证；开具前按客户未收敞口校验信用额度，超额默认 422，显式 `overrideCreditLimit=true` 放行并写审计。
- 收款 `confirm` 生成「借 1002 银行存款 / 贷 1122」凭证；核销只更新子账不重复生成凭证；发票按已收金额转为 `PARTIALLY_RECEIVED`/`SETTLED`。
- 采购发票 `register` 生成「借费用类 + 借 2221 进项税 / 贷 2202 应付账款」；普通付款借 2202、预付款借 1123；预付款核销时补记借 2202 / 贷 1123。
- 自动凭证按 `(tenant, source, source_ref)` 唯一，重复开票/登记/确认付款返回 409 且不重复生成凭证或事件；四类事件经事务性 Outbox 投递，消费端按 eventId 幂等。
- 权限：`fin:ar:read/write/issue/receipt`、`fin:ap:read/write/register/payment`；缺读权限整页提示，缺操作权限入口隐藏，状态不满足时按钮禁用并说明原因。
- 种子：`V6__arap_seed.sql` 为 `tnt_demo`/`tnt_second` 各生成客户 6 家、供应商 6 家，`tnt_demo` 销售发票 8 张、收款单 5 笔、采购发票 8 张、付款单 5 笔，账龄五档均有余额并含 2 条催收记录；应用入口由工作台 `V13__fin_arap_apps.sql` 注入。

集成验证结果（本机真实运行，2026-12-18）：

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 17 个模块 261 个用例，0 失败 / 0 错误 / 0 跳过 |
| 前端依赖与构建 | `npm install`、`npm run build` | 9 个前端产物全部构建通过（`fin-app.js` 653.64 kB / gzip 148.10 kB） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个文件 / 26 个用例通过 |
| 财务微应用测试 | `npm test -w @fl/fin-app` | 15 个文件 / 80 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 全部用例通过（应用清单 16 订阅 / 18 总数，含 AR/AP 两个入口断言） |
| PostgreSQL 冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 全部用例通过；`fl_fin` 库 AR/AP 8 张表（`fin_business_partner` + 7 张单据/核销表）RLS 策略生效，种子 12 客户 / 12 供应商 / 8 销售发票 / 8 采购发票 |
| 应收真实联调 | 浏览器财务账号全流程 | 见 12.9 |
| 应付真实联调 | 浏览器财务账号全流程 | 见 12.9 |

> 端口说明：本机 8087（HCM 默认）与 8088（FIN 默认）被预览代理占用，联调统一使用 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088`，并同步 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL` 后再执行冒烟。PostgreSQL 本地实例需把 `max_connections` 提升到 600（11 个服务连接池叠加，默认 100 会报 `too many clients already`），并预建 `fl_iam/fl_tenant/fl_audit/fl_expense/fl_workbench/fl_hcm/fl_fin/fl_eam/fl_grc/fl_pay/fl_oac` 十一个库。

## 3.10 P23 全面预算 / 税务与发票集成说明

全面预算与税务发票由两个独立交付分支（后端 `ffba76c`、前端 `80dda9e`）并入 P21 收口基线 `d8b0736`，集成分支 `budget-tax-integration`。两个分支改动文件互不重叠（后端 30 个文件、前端 48 个文件），`git merge` 无冲突；合并后以 `ecosystem/contracts/openapi/fin.yaml` 的 budget/tax 部分 + `backend/domains/fin` 实现为唯一契约基线，只调整前端真实模式适配层（`frontend/apps/fin-app/src/api.js`、`budget/backend.js`、`tax/backend.js`、`budget/actions.js`、`tax/actions.js`）与三个页面的真实模式动作入口，不改后端业务规则。

契约核对与最小修正（前端原假设 → 契约 → 修正）：

| # | 能力 | 前端原假设 | 后端契约（fin.yaml / backend/domains/fin） | 最小修正 |
| --- | --- | --- | --- | --- |
| 1 | 预算资源模型 | `GET /budget/models`、`/budget/versions`、`/budget/versions/{id}` | 预算以「版本」为资源：`GET /budget/budgets`、`/budget/budgets/{id}`；同一 `budgetNo` 的多个 `versionNo` 即多版本 | 适配层按 `budgetNo` 聚合出「模型 + 版本列表」；模型 ID 使用 `budgetNo` |
| 2 | 预算保存 | `PUT /budget/versions/{id}/lines`，入参 `lines[{templateId,budget,memo}]` | `PUT /budget/budgets/{id}`，入参 `items[{accountCode,periodNo,amount,维度}]`，整体替换预算项 | 改为 PUT budgets，逐条回写科目编码、期间、金额与四维 |
| 3 | 预算状态枚举 | `DRAFT/SUBMITTED/APPROVED/LOCKED/REJECTED` | `DRAFT/SUBMITTED/APPROVED/LOCKED`（无驳回） | 真实模式隐藏「驳回」入口并说明原因；mock 保留 REJECTED 演示 |
| 4 | 预算看板 | `GET /budget/dashboard` | 无聚合端点 | 由 `/budget/budgets` + 当前版本 `/variance` 真实数据聚合 KPI、模型概览、差异预警与月度趋势 |
| 5 | 预算检查结果 | `GET /budget/versions/{id}/checks` 返回规则清单 | 只有 `POST /budget/check`（科目 + 维度 + 期间的可用余额检查，供费用/应付调用） | 检查清单由适配层按契约字段生成（总额、零预算、执行率 90%/100%、维度完整性、编制说明），阈值与后端 `levelOf` 一致；单次检查接口仍供跨域强控 |
| 6 | 执行数 | 无界面入口（仅有只读列） | `POST /budget/budgets/{id}/executions`（COMMITTED/ACTUAL） | 差异页新增「登记执行数」入口（仅 APPROVED/LOCKED + `fin:budget:write`），登记后回读差异与预警 |
| 7 | 增值税汇总/附加税/所得税 | `GET /tax/vat-summary`、`/tax/surtax`、`/tax/cit` | `GET /tax/summaries`（输出销项、进项、应纳增值税、留抵、附加税、所得税预缴、状态、凭证） | 三个页面改由 summaries + 发票池聚合；分税率明细按发票 `taxRate` 归集 |
| 8 | 纳税申报 | 无（仅展示） | `POST /tax/summaries`（生成/刷新）、`POST /tax/summaries/{id}/file`（CALCULATED → FILED，生成计提凭证） | 增值税汇总页新增「生成汇总」「纳税申报」，展示汇总状态与计提凭证号 |
| 9 | 税款缴纳 | `GET /tax/payments` 直接返回待缴/已缴，`POST /tax/payments/{id}/pay` | `POST /tax/payments`（建 DRAFT）→ `POST /tax/payments/{id}/confirm`（生成缴纳凭证，回写汇总） | 列表状态 `DRAFT→PENDING`、`CONFIRMED→PAID`；新增「登记缴款」并复用「缴税」确认；缴纳方式 `TIPS/BANK/OFFLINE ↔ BANK/BANK/OTHER` |
| 10 | 发票查验登记 | `POST /tax/invoices/verify`（一次完成查验 + 登记） | `POST /tax/invoices`（直接 REGISTERED）→ `POST /tax/invoices/{id}/verify`（PASS/FAIL） | 适配层按序编排两次调用；发票状态由 `verificationStatus` 映射（PENDING/VERIFIED/FAILED → 待查验/已查验/异常，VOID → 作废）；真实模式隐藏「入账」（登记即入账） |
| 11 | 税率税码 | `GET/POST/PUT /tax/rates` | `GET/POST /tax/rates`（无修改） | 新增走契约字段（`taxType/scope`）；真实模式隐藏修改并提示新增税码 |
| 12 | 所属期 | `GET /tax/periods` | 无期间资源 | 从发票池与汇总的 `periodNo` 聚合 |
| 13 | 税务台账凭证 | 台账行直接带 `voucherNo` | `GET /tax/ledger` 只给 `sourceType/sourceRef` | 用 summaries/payments 的 `voucherId/voucherNo` 建立 `TAX_SUMMARY:*/TAX_PAYMENT:*` 索引回填，保留「查看凭证」跳转 |
| 14 | 分页上限 | 前端按 `size=200/500` 拉取 | `size` 1–100 | 复用应收应付的按页取全量（100/页，上限 500） |

业务口径（与契约一致）：

- 预算 `DRAFT` 可改可提交；审批 `SUBMITTED → APPROVED` 发布 `fl.fin.budget.approved.v1`；锁定 `APPROVED → LOCKED` 后预算项不可改但仍可登记执行数。
- 执行数 `COMMITTED`（占用）/`ACTUAL`（实际）按预算项累计，使用率 ≥ 90% 生成 `WARNING`、> 100% 生成 `EXCEEDED` 预警并发布 `fl.fin.budget.alert.v1`；同一预算项/期间/等级只保留一条预警。
- 增值税汇总 = 销项 − 进项（不足部分转留抵），附加税按 12%、企业所得税按预缴基数 × 25%（可在 `application.yml` 覆盖）；申报生成「借 6403/6801，贷 2221」计提凭证并写台账贷方，发布 `fl.fin.tax.filed.v1`。
- 缴款确认生成「借 2221 应交税费 / 贷 1002 银行存款」凭证并写台账借方；汇总状态 `FILED → PARTIALLY_PAID → PAID`，累计缴款超过应纳额返回 422。
- 申报/缴款凭证按 `(tenant, source, source_ref)` 唯一，重复申报/重复确认返回 409 且不重复生成凭证与事件；发票按 `(tenant, direction, invoiceNo)` 唯一。
- 权限：`fin:budget:read/write/approve`、`fin:tax:read/write/file`；缺读权限整页提示，缺操作权限入口隐藏，状态不满足时按钮禁用并说明原因。
- 种子：`V8__budget_tax_seed.sql` 为 `tnt_demo` 生成 2026 年度预算（4 个责任中心 × 12 个期间共 48 条预算项 + 4 条执行数，状态 APPROVED）、税率税码 5 条、销项/进项发票各 8 张（各 1 张已查验）、2026-12 增值税汇总（CALCULATED，应纳增值税 30,960）与 1 张 DRAFT 缴款单；应用入口由工作台 `V14__fin_budget_tax_apps.sql` 注入。
- 种子修正：演示缴款单 `TAX-202612-0001` 原日期 `2027-01-10` 超出演示账套启用的 2026 年会计期间（契约与 P7 均未提供新建期间接口），确认缴款会因无法解析凭证期间被阻断；本次把种子缴款日期改为 `2026-12-31`（仍在 2026-12 期间内），只改演示数据，不改缴款规则。

集成验证结果（本机真实运行，2026-12-18）：

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 17 个模块（15 个含测试）274 个用例，0 失败 / 0 错误 / 0 跳过 |
| 前端依赖与构建 | `npm install`、`npm run build` | 9 个前端产物全部构建通过 |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个文件 / 27 个用例通过 |
| 财务微应用测试 | `npm test -w @fl/fin-app` | 21 个文件 / 105 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 204 项断言全部通过（含 `fl-fin-budget`、`fl-fin-tax` 入口断言） |
| PostgreSQL 冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 204 项断言全部通过；非超级用户 `fenglin` + `FORCE ROW LEVEL SECURITY`，`fin_budget*`/`fin_tax*` 表 RLS 生效 |
| 预算真实联调 | 浏览器 `caiwu` / `caiwuzhuguan` 全流程 | 新建 V2 草稿 → 编制改 21,000 → 提交 → 审批 → 锁定 → 登记实际 20,000 → 预警 95% → 检查 5 项通过（见 12.10） |
| 税务真实联调 | 浏览器 `caiwu` 全流程 | 发票查验 → 增值税申报（记-202612-0005）→ 缴款确认（记-202612-0006）→ 台账借贷平衡（见 12.10） |

> 端口说明：本机 8087（HCM 默认）与 8088（FIN 默认）被预览代理占用，联调统一使用 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088`，并同步 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL` 后再执行冒烟。PostgreSQL 16 本地实例把 `max_connections` 提升到 600（11 个服务连接池叠加），预建 `fl_iam/fl_tenant/fl_audit/fl_expense/fl_workbench/fl_hcm/fl_fin/fl_eam/fl_grc/fl_pay/fl_oac` 十一个库。

## 3.11 P25 供应链三单元集成（2026-12-18）

供应链后端 `47f289f`（`scm-backend`）与前端 `59af82e`（`scm-frontend`）分别并入 P23 基线 `e7454fc`，集成分支 `scm-integration`，最终提交打 `scm-complete` 分支。两次 `git merge` 均无冲突：后端改动集中在 `backend/domains/scm`、契约、IAM 权限与工作台应用种子，前端改动集中在 `frontend/apps/scm-app` 与工作台装载入口，根 `README.md` 两边均未改动，本章为集成后统一补齐。

契约核对与最小修正（前端原假设 → 契约/后端 → 修正）：

| # | 能力 | 前端原假设 | 后端契约（scm.yaml / backend/domains/scm） | 最小修正 |
| --- | --- | --- | --- | --- |
| 1 | 接口前缀 | `/api/scm/purchase/**`、`/api/scm/inventory/**` | 资源扁平：`/api/scm/requisitions|rfqs|orders|receipts|prices`、`/warehouses|materials|stocks|stock-movements|stocktakes|reservations|alerts` | `api.js` 真实模式统一改走契约路径；mock 保留原路径，避免演示数据回归 |
| 2 | 详情包装 | 供应商、询价详情平铺 | `GET /suppliers/{id}` 返回 `{supplier, qualifications, evaluations}`；`GET /rfqs/{id}` 返回 `{rfq, quotes}` | `backend.js` 统一解包并映射嵌套字段 |
| 3 | 状态枚举 | `ACTIVE/PENDING_REVIEW/BLACKLIST/PARTIAL_RECEIVED` 等界面字典 | `APPROVED/PENDING/BLACKLISTED/PARTIALLY_RECEIVED`、请购/订单 `PENDING`、询价 `QUOTING/EVALUATED`、盘点 `COUNTING/COMPLETED/ADJUSTED` | 适配层双向映射；列表筛选、按钮状态与详情展示继续使用界面字典，不改后端状态机 |
| 4 | 供应商档案 | 分类编码 `RAW/...`、`grade/buyer/shortName/website/注册资本` 等字段 | `SupplierRequest` 仅 `code/name/categoryId/level/taxNo/联系人/地址/bankName/bankAccount/paymentTerms/remark` | 表单收敛为契约字段；分类筛选改为契约 `level`（战略/重点/一般/临时）；联系人银行字段对齐 |
| 5 | 准入审核 | `POST /suppliers/{id}/review` 携带 grade/category | `POST /approve` 或 `/reject`，仅 comment/reason | 按 decision 路由到 approve/reject；移除审核弹窗中不会生效的等级/分类选择 |
| 6 | 绩效评分 | 质量 35% + 交付 30% + 价格 20% + 服务 15%，≥90 为 A | 交付 30% + 质量 30% + 价格 20% + 服务 20%，≥90 `A_PLUS`、≥80 `A`、≥70 `B`、≥60 `C` | 评分公式、文案、mock 与评级枚举同步为 30/30/20/20 与 `A_PLUS` |
| 7 | 请购单 | 字段 `no/department/requester/priority/needByDate/budget/purpose/comment` | `requisitionNo/departmentName/applicant/requiredDate/totalAmount/title/remark`；无 priority | 适配层字段映射；创建入参 `title/departmentName/applicant/requiredDate/remark`，行金额取 `estimatedUnitPrice` |
| 8 | 询价比价 | 可独立建询价、报价仅 `unitPrice`，定标返回询价单 | 询价必须 `requisitionId`；报价必须带 `lines[]`；定标返回生成的采购订单 | 询价弹窗新增「关联已审批请购单」（审批后自动刷新候选）；适配层按请购行合成报价行；定标后回读询价详情 |
| 9 | 采购订单 | `totalAmount` 为含税、`taxRate/paymentTerm/warehouseId` 可写 | `amountNet` 未税、`taxAmount`、`totalAmount` 含税；`paymentTerms`；订单无 `warehouseId` | 适配层区分未税/税额/含税；订单表单不再依赖仓库；收货弹窗新增仓库选择 |
| 10 | 收货/退货 | 一次 POST 即完成入库/出库 | `POST /orders/{id}/receipts` 建 DRAFT（type=RECEIPT/RETURN）→ `POST /receipts/{id}/confirm` 才过账 | 适配层编排「建单 + 确认」两次真实调用；退货复用同一端点并传 `type=RETURN` |
| 11 | 库存字段 | `onHand/reserved/available/avgCost` | `quantity/reservedQuantity/availableQuantity/avgCost` | 适配层映射；库存汇总按物料/仓库聚合；移动加权成本直接取后端 `avgCost` |
| 12 | 库存流水 | `type/date/no/sourceNo` | `movementType/occurredAt/sourceRef`，类型 `RECEIPT/RETURN/ISSUE/TRANSFER_IN/OUT/STOCKTAKE_GAIN/LOSS` | 映射为界面入库/出库/调拨/调整，金额与变动后余额直接使用后端字段 |
| 13 | 盘点流程 | 一次 `POST /stocktakes/{id}/count` 批量提交，关闭即调整 | 状态机 `DRAFT→COUNTING→COMPLETED→ADJUSTED`：`start` → 逐行 `lines/{lineId}/count` → `complete` → `adjust` | 适配层编排四步；实盘数量允许 0（后端只拒绝负数），关闭按钮执行 complete+adjust |
| 14 | 安全库存预警 | 预警行自带缺口金额与等级 | `StockAlert` 仅物料/仓库/`quantity`/`safetyStock`/状态 | 适配层关联 `/stocks` 补移动加权成本，派生缺口、等级与缺口金额 |
| 15 | 全局端点 | `/meta`、`/suppliers/evaluations`、`/inventory/valuation`、手工入库 | 均为前端聚合诉求，契约未提供 | `/meta` 真实模式返回标准选项；绩效台账按在册供应商逐个拉取后聚合；估值由库存聚合；真实模式隐藏手工入库并提示走采购收货 |
| 16 | 权限点 | `scm:supplier:review/evaluate/block`、`purchase:receive/price`、`inventory:transfer/count/reserve` | IAM 仅九个：`supplier:read/write/approve`、`purchase:read/write/approve`、`inventory:read/write/adjust` | 前端权限常量与硬编码提示全部改为九个契约权限；收货/退货要求 write+approve，调拨复用 inventory:write，盘点调整使用 inventory:adjust |

业务口径与联调结论：

- 收货确认后订单行 `receivedQuantity` 与库存数量同步增加，库存成本按移动加权平均重算；退货确认反向扣减库存并回写净收货数；盘点 `adjust` 按差异数量与单位成本写库存流水；出库、调拨、退货均保留 `balanceAfter`，账面数量与成本可逐笔追溯。
- 供应商准入 `DRAFT→PENDING→APPROVED/REJECTED`，冻结/解冻、黑名单为独立动作；季度评估写 `latestScore/latestGrade`，评级 A+/A/B/C/D。
- 询价必须来自已审批请购单；定标自动生成 DRAFT 采购订单，订单仍需 submit→approve；收货/退货每次确认都生成库存流水，重复确认返回 409。
- 种子数据、契约与真实接口一致；前端真实模式不读取 mock 数据，mock 仅用于独立预览与单元测试。

集成验证结果（本机真实运行，2026-12-18）：

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 18 个模块（16 个含测试）288 个用例，0 失败 / 0 错误 / 0 跳过；新增 SCM 14 个用例覆盖供应商/采购/库存/权限/租户隔离/RLS/事件幂等/种子 |
| 前端依赖与构建 | `npm install`、`npm run build` | 10 个前端产物全部构建通过（新增 `scm-app`） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个文件 / 29 个用例通过 |
| 供应链微应用测试 | `npm test -w @fl/scm-app` | 5 个文件 / 28 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 245 项断言全部通过（新增供应链三单元 39 项，含库存数量/成本一致性） |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 245 项断言全部通过；非超级用户 `fenglin` + `FORCE ROW LEVEL SECURITY`，`fl_scm` 23 张表 RLS 生效 |
| 供应商真实联调 | 浏览器 `/apps/scm?tab=supplier` | 新建 → 提交准入 → 审核通过 → 评分 92.8/A+ → 冻结 → 解冻 → 黑名单，全部命中 `/api/scm/**` |
| 采购真实联调 | 浏览器 `/apps/scm?tab=purchase` | 请购 PR-202612-0005 → 审批 → 询价 → 报价 6,400 → 定标 PO-202612-0005 → 审批 → 收货 5 → 退货 2，收货数回写 3/5 |
| 库存真实联调 | 浏览器 `/apps/scm?tab=inventory` | 收货入库 → 出库 1 → 调拨 1（目标仓 +1）→ 盘点差异 -1 → 实盘 3、账面 3，移动加权成本与库存金额一致；预警显示工业交换机 4/10、缺口 6 |

> 端口说明：本机 8087（HCM 默认）与 8088（FIN 默认）被预览代理占用，联调统一使用 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088`，并同步 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL`；供应链服务保持 8094、前端 5182，客户域服务 8095、前端 5183。PostgreSQL 预建 `fl_iam/fl_tenant/fl_audit/fl_expense/fl_workbench/fl_hcm/fl_fin/fl_eam/fl_grc/fl_pay/fl_oac/fl_scm/fl_crm` 十三个库，服务连接池叠加需将 `max_connections` 提升到 600 以上。

### 3.12 P27 客户域三单元集成说明（`crm-integration`）

分支来源：客户域三单元后端 `7b7cf1f` + 前端 `0de8afd` 并入 P25 基线 `7c8856d`。两次 `--no-ff` 合并均无文本冲突（后端与前端改动文件不相交），但存在前后端契约与集成缺口，按“以契约为准、适配层消化、不改业务状态机”的原则修正：

| # | 差异 | 契约口径 | 修正 |
| --- | --- | --- | --- |
| 1 | 请求体命名 | `crm.yaml` 请求体为 camelCase（`ownerName`、`contactPhone`、`expectedCloseDate`…） | 前端 `backend.js` 请求适配器由 snake_case 改为 camelCase；原先后端会静默丢弃字段（Jackson 忽略未知字段），导致负责人/联系人/预计成交日期为空 |
| 2 | 客户状态与等级 | 状态仅 `ACTIVE/INACTIVE`；等级 `KA/A/B/C` | 视图枚举在适配层双向映射（`POTENTIAL→ACTIVE`、`CHURNED→INACTIVE`；`A/B/C/D↔KA/A/B/C`），筛选参数同步转换，避免 400 |
| 3 | 线索状态与来源 | `NEW/QUALIFIED/CONVERTED/INVALID`；来源 `WEBSITE/PHONE/EXHIBITION/REFERRAL/PARTNER/ADVERTISEMENT/OTHER` | 适配层映射 `LOST↔INVALID`、`WEB↔WEBSITE`、`AD↔ADVERTISEMENT`、`OUTBOUND→OTHER`；视图补充“电话来源/其他来源”选项 |
| 4 | 商机阶段与动作 | 阶段 `QUALIFICATION/SOLUTION/NEGOTIATION/WON/LOST`；赢输为 `POST /win`、`POST /lose`；赢率 0–100 整数 | 阶段推进补 `PROPOSAL→SOLUTION`、`QUALIFY→QUALIFICATION`；概率小数与整数互转；`/close` 按结果路由到 `/win`（`winReason`）或 `/lose`（`lossReason`）；竞争对手改写入商机 `competitor` 文本（契约无独立端点） |
| 5 | 报价字段与审批 | 行项目必填 `productCode/productName/listPrice/unitPrice`；版本升级无请求体；审批为 `/approve`、`/reject`；转合同以 `convertedContractId` 标识 | 报价行补编码与标准价，行折扣折算为整单 `discountRate`；版本升级不再提交编辑体（后端复制上一版）；审批按钮 `APPROVE/REJECT` 路由到对应动作；`convertedContractId` 推导“已转合同”；总额/未税/折扣直接取 `subtotalAmount/totalAmount/discountRate` |
| 6 | 合同状态与签署 | `DRAFT/PENDING/SIGNED/PERFORMING/COMPLETED/TERMINATED`；签署仅接收备注 | 状态映射 `PENDING→PENDING_SIGN`、`PERFORMING→ACTIVE`、`COMPLETED/TERMINATED→CLOSED`；关闭合同先 `/complete`，409 时回退 `/terminate`；客户签署人以签署备注留痕（契约无 `clientSigner` 字段，界面显示 “—”） |
| 7 | 客户 360 与时间线 | `/accounts/{id}/360` 返回 `stats`，活动在 `/accounts/{id}/activities` | 360 `stats` 映射为管道/报价/合同/发票汇总并计算加权预测；时间线改调 `/activities`；契约无全局活动接口，`/activities` 由前端逐客户聚合；契约无 `/meta`，真实模式直接使用标准选项 |
| 8 | 活动类型 | 仅 `CALL/VISIT/EMAIL/MEETING/NOTE` | 活动录入与筛选收敛为五种契约类型（原 `OPPORTUNITY/QUOTE/CONTRACT` 会导致 400），展示字典保留聚合类型 |
| 9 | 权限点 | IAM 仅 `crm:lead:write`、`crm:opportunity:write`、`crm:contract:write` | 前端 `crm:lead:convert`、`crm:opportunity:close`、`crm:contract:sign` 三个不存在的权限点改为复用对应 `*:write`（否则租户管理员也看不到转客户/赢单/签署按钮） |
| 10 | 后端可选字段 | `AccountRequest.scale`、`LeadRequest.scale` 均可选 | 新增 `CrmSupport.optionalEnumValue`，缺省返回 null，修复“不填企业规模即 400”的阻塞 |
| 11 | 集成交付 | — | `infra/database/postgres/init.sql` 增加 `fl_crm`；`docker-compose.yml` 增加 `fl-biz-crm` 与网关 `FL_CRM_URI`；`start-local.sh` 增加客户域前端 5183（`FL_CRM_APP_PORT` 可覆盖） |
| 12 | 冒烟脚本 | 应用清单新增 3 个客户域订阅（24/26） | 更新工作台统计断言并补 4 个客户域入口校验 |

集成验证结果（本机真实运行，2026-12-18）：

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 19 个模块（17 个含测试）313 个用例，0 失败 / 0 错误 / 0 跳过；客户域 25 个用例覆盖客户 360、线索转客户、阶段与赢输、报价审批、合同签署、权限、租户隔离、RLS、事件幂等 |
| 前端依赖与构建 | `npm install`、`npm run build` | 11 个前端产物全部构建通过（新增 `crm-app`） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个文件 / 32 个用例通过 |
| 客户域测试 | `npm test -w @fl/crm-app` | 5 个文件 / 28 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 249 项断言全部通过（新增客户域 4 个入口校验） |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 249 项断言全部通过；`fl_crm` 迁移 `V1/V2/V3/V100` 成功，12 条 RLS 策略生效（非超级用户 `fenglin`，fail-closed） |
| 客户域真实联调 | 浏览器 `/apps/crm?tab=lead` → `quote` → `account` | 新建线索 LEAD-2026-0006 → 转客户（建档 ACC-2026-0006 + 资格商机）→ 推进至方案报价/商务谈判 → 赢单 → 报价 QT-2026-0006 V1/V2/V3（15% 折扣提交审批）→ 审批通过 → 转合同 CT-2026-0005 → 提交签署 → 签署（我方 `u_tadmin`）→ 客户 360 展示 1 商机 / 1 报价 ¥204,000 / 1 合同 ¥204,000 / 活动时间线 2 条（客户内与全局聚合一致），全部命中 `/api/crm/**`，页面标识“真实接口”且无 mock 数据 |

已知限制（未在本分支扩展契约或状态机）：

- 报价“新建版本”对话框中的行项目/折扣编辑不会被后端采纳（`POST /quotes/{id}/versions` 无请求体，后端按上一版复制）；界面已保留只读回显，后续需要契约增加版本请求体或 `PUT /quotes/{id}`。
- 契约无 `clientSigner`、`paymentTerms`、税率字段，合同“客户签署人/付款条件”、报价税额在真实模式显示 “—/0”；客户签署人通过签署备注留痕。
- 契约无客户级健康度、客户列表逐行聚合与全局活动接口：列表健康度/商机/合同列为 0，360 视图与活动时间线正常；客户“来源”按后端枚举直出（如 `EXHIBITION`）。
- 线索转客户按契约只创建客户与商机，不自动创建联系人（转客户弹窗提示的联系人沉淀未实现）；创建商机时选择的阶段被忽略（后端固定 `QUALIFICATION`，需再推进）。

### 3.13 P29 项目域三单元集成说明（`pm-integration`）

分支来源：项目域三单元后端 `9d94f7b` + 前端 `2e73aa0` 并入 P27 基线 `aaca8db`。两次合并均无文本冲突（后端只改 `backend/domains/pm`、平台与契约，前端只改 `frontend/`、`docs/screenshots`、根 `package.json`），但前后端契约与集成缺口较多，按「以契约为准、适配层消化、不改后端业务状态机」的原则修正：

| # | 差异 | 契约口径（`pm.yaml`） | 修正 |
| --- | --- | --- | --- |
| 1 | 项目请求字段 | `ProjectRequest` 为 `projectType/plannedStart/plannedEnd/customerName/managerName` | `backend.js` 由视图 `type/startDate/endDate/customer/manager` 映射；项目类型 `IMPLEMENTATION/RND/OPS/CONSULTING→CUSTOMER`、`INTERNAL→INTERNAL`，回读按 `CUSTOMER→IMPLEMENTATION`、`RESEARCH→RND` 反解 |
| 2 | 项目详情聚合 | `GET /projects/{id}` 只返回 `Project`，任务/里程碑/基线/资源/预算为独立子资源 | `api.js` 真实模式并行拉取 6 个子资源合成详情 bundle（契约无嵌套接口，属适配层职责） |
| 3 | 项目列表汇总 | `ProjectPage` 只有 `statusCounts`，无 `summary`，无进度/任务数/健康度 | 汇总由 `statusCounts` 与当前页金额推导；进度由任务进度均值计算；健康度缺省 `GREEN`；列表「任务数/完成数」随详情聚合才有值 |
| 4 | 章程字段 | `CharterRequest.deliverables/successCriteria` 为单段文本，字段名 `objectives`，且无客户/经理/团队 | 适配层把视图「交付物清单（每行一项）」拼为换行文本、验收标准映射 `successCriteria`；客户/经理回退项目主档；章程未创建（404）时返回空章程而非报错 |
| 5 | 任务字段与状态 | `TaskRequest` 用 `assigneeName/plannedStart/plannedEnd/estimatedHours`；状态 `TODO/IN_PROGRESS/BLOCKED/DONE`，进度 0-100 整数 | 任务适配层双向映射；视图「待验收」在契约无对应状态，推进时折叠为 `DONE`（否则看板列不可达）；`BLOCKED` 展示为「进行中」 |
| 6 | 任务更新路由 | 表单修改用 `PUT /tasks/{id}`（`name` 必填），看板推进/进度用 `POST /tasks/{id}/status` | `updateTask` 按入参分流：带 `name` 走 PUT，仅状态/进度走 `/status`（原实现统一 PUT 会因缺 `name` 返回 400 且状态被进度推导覆盖） |
| 7 | 里程碑 | `MilestoneRequest` 为 `plannedDate/weight(0-1)/revenueAmount`，状态 `PLANNED/REACHED/DELAYED`，达成走 `POST /milestones/{id}/reach` | 新建请求改走 `plannedDate/revenueAmount`，权重百分比→小数；视图状态映射 `PLANNED→未开始`、`REACHED→已达成`；补「达成」按钮调用 reach 接口（原前端仅有 mock，无达成入口） |
| 8 | 基线 | `BaselineRequest.name` 必填；状态仅 `DRAFT/APPROVED`；无 `createdBy/changeCount/startDate/endDate` | 前端「冻结新基线」自动补 `基线 {日期}` 名称；适配层 `APPROVED→当前基线`、`DRAFT→历史基线`，预算取 `totalCost`、范围取 `description`，创建人取 `approvedBy` |
| 9 | 资源计划 | 仅 `POST /resources`（单条新增），无 PUT 批量覆盖 | 「保存资源计划」仅提交未落库的新行，已存在行不重复提交（契约无更新接口） |
| 10 | 项目预算 | `GET/POST /budgets`（科目维度数组），无 PUT | 视图四项预算按 `LABOR/EXPENSE/PURCHASE/OTHER` 逐科目 POST，已存在科目 409 保持原值；读取按科目聚合回四项 |
| 11 | 工时 | `TimesheetRequest` 为周口径 `{projectId, weekStart, entries[]}`，单条 0.5-24 小时；`Timesheet` 状态与 `entries` 明细分离，无 `workType` | 前端单条填报自动换算 `weekStart=周一`、包装为 `entries[{taskId,workDate,hours,workContent,billable}]`；列表把工时单展开为「明细行 + sheetId」，审批动作仍指向工时单 id；`workType` 契约无对应字段（说明写入 `workContent`） |
| 12 | 问题与风险 | `IssueRequest` 用 `itemType/severity`，状态 `OPEN/IN_PROGRESS/RESOLVED/CLOSED`，状态变更走 `POST /issues/{id}/status` | 适配层 `type→itemType`、`level→severity`、`TRACKING→IN_PROGRESS`；原 PUT `/issues/{id}` 改为 `/status`；契约无「影响/应对」字段，影响入 `description`、应对取 `resolution` |
| 13 | 变更请求 | 路径 `/change-requests`；创建为 `DRAFT`，需 `POST /change-requests/{id}/submit` 才进入审批；`impactCost/impactDays` | 路径对齐 `change-requests`；创建后自动提交（对应界面「提交变更」语义）；`reason→description`、`scopeImpact→impactScope`、`budgetDelta→impactCost`（契约 minimum 0，负数由适配层截断为 0）；状态 `SUBMITTED→待审批` |
| 14 | 成本 | `CostRequest` 为 `costType/amount/incurredOn/vendor/description`，手工类型仅 `EXPENSE/PURCHASE/OTHER`；`category` 字段不存在 | `type→costType`（`PROCUREMENT→PURCHASE`）、`date→incurredOn`；成本类别写入 `vendor` 并回读为「类别」；登记弹窗隐藏「人工成本」选项（人工由工时审批归集） |
| 15 | 收入确认 | `RevenueRequest` 为 `method/milestoneId/percent(0-1)/amount/recognizedOn/remark`；方式必须与项目约定一致，里程碑须已达成 | `period/note/recognizedAt` 映射为 `recognizedOn/remark`；比率百分比→小数；无里程碑名称字段，列表按确认日期归月展示 |
| 16 | 开票计划 | 路径 `/invoice-plans`，开票走 `POST /invoice-plans/{id}/issue`（`invoiceNo` 必填），状态仅 `PLANNED/INVOICED/CANCELLED`，无收款登记 | 路径与开票动作对齐，发票号按 `INV-YYYYMMDD-####` 生成；「确认收款」在真实模式提示契约缺口；补「新增开票计划」表单（原前端仅 mock 种子数据，无创建入口） |
| 17 | 项目损益 | `ProfitLoss` 为扁平字段 + `budgets` 数组，无 `costByType/revenueByMethod/billing/monthly` 聚合 | 适配层由四类成本字段推导成本结构占比、由 `invoicedAmount` 推导开票、`budgetConsumed=总成本/预算`、`recognitionRate=已确认/合同额`；月度趋势无接口按空态展示 |
| 18 | 权限点 | IAM `V22__pm_permissions.sql` 无 `pm:project:baseline`（基线冻结复用 `pm:project:write`） | 前端常量保留视图语义，基线按钮实际以 `pm:project:write` 判定；`pm:task:read`、`pm:cost:read`、`pm:revenue:read` 由 `pm:project:read` 承担（后端读接口均判 `pm:project:read`） |
| 19 | 审批请求体 | `ActionRequest{comment, reason}`，驳回原因必填 | `toApprovalRequest` 由视图 `{decision, comment}` 拆为 `comment`（通过）与 `reason`（驳回），并路由 `/approve`、`/reject` |
| 20 | 集成交付 | — | `infra/database/postgres/init.sql` 增加 `fl_pm`；`docker-compose.yml` 增加 `fl-biz-pm` 与网关 `FL_PM_URI`；`start-local.sh` 增加项目域前端 5184（`FL_PM_APP_PORT` 可覆盖）；`config/env/.env.example` 增加 `FL_PM_URI`、`VITE_PM_APP_URL`、`VITE_PM_MOCK` |

补充说明（本次新增的界面动作，均为契约已有能力、原前端只有 mock 或无入口）：

- **基线审批**：契约 `POST /baselines/{id}/approve`，原前端只有「冻结新基线」且 mock 直接置 `CURRENT`；真实模式冻结出来是 `DRAFT`，因此基线行补「审批」动作，审批后映射为「当前基线」。
- **里程碑达成**：契约 `POST /milestones/{id}/reach`，原前端无入口；补「达成」按钮，达成后才允许里程碑方式确认收入（后端强校验）。
- **开票计划创建**：契约 `POST /invoice-plans`，原前端只有 mock 种子数据；补「新增开票计划」表单。
- **项目默认小时费率**：契约 `ProjectRequest.defaultHourlyRate`，原表单未采集，导致工时审批归集的人工成本恒为 0；补字段并以 200 元/小时参与联调。
- **权限别名**：前端细粒度读权限点（`pm:task:read`/`pm:cost:read`/`pm:revenue:read`/`pm:project:baseline`）在 IAM V22 未单独下发，`permissions.js` 增加别名回落到 `pm:project:read`/`pm:project:write`，否则任务、成本、收入三个模块对所有人不可见。

合并与冲突：两次合并（`pm-backend` → `pm-frontend`）均无文本冲突，后端只动 `backend/domains/pm`、契约、IAM、部署与网关，前端只动 `frontend/`、`docs/screenshots` 与根 `package.json`；唯一的语义冲突是 `scripts/ci/smoke-test.py` 中工作台订阅应用数断言（P29 新增三个项目域应用后由 24 变 27），已在合入时修正。

验证结果（本机 Debian 13 / JDK 21 / Node 20 / PostgreSQL 17）：

| 验证项 | 结果 |
| --- | --- |
| `mvn -B test` | 20 个模块全部 `BUILD SUCCESS`，337 个用例通过（含 `fl-biz-pm` 24 个） |
| `npm install` + `npm run build` | 依赖安装成功，12 个前端应用（工作台/管理端/10 个微应用）构建成功 |
| `npm test -w @fl/workbench` | 5 个测试文件、35 个用例通过 |
| `npm test -w @fl/pm-app` | 4 个测试文件、26 个用例通过 |
| `python3 scripts/ci/smoke-test.py`（H2） | 283 项断言全部通过；8087/8088 被本机既有进程占用，按 README 用 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖 |
| `SPRING_PROFILES_ACTIVE=postgres` + 全量 smoke | 283 项断言全部通过；`fl_pm` Flyway `V1/V2/V3/V100` 成功，17 条 RLS 策略生效（非超级用户 `fenglin`，`max_connections=600`） |
| 浏览器真实模式联调（工作台 `/apps/pm`） | 15 步全链路通过，257 次 `/api/pm/**` 请求，除首次章程 `GET` 返回 404（尚未创建，按空章程渲染）外全部 200/正常业务码 |

真实模式联调链路（`http://localhost:5173` → 租户管理员 → `/apps/pm`，无 mock）：

1. 新建项目（合同 80 万 / 预算 56 万 / 默认 200 元每小时）→ 草稿
2. 项目章程（目标、范围、四项交付物、验收标准）保存
3. 台账「提交」→「审批」通过 → 已立项
4. 里程碑「一期上线验收」（权重 50%）→ 达成
5. WBS 三个任务（需求调研/底座搭建/上线验收，预估 160/240/120 小时）
6. 预算四科目（人工 30 万、费用 8 万、采购 12 万、预备费 6 万）保存 → 冻结基线 → 基线审批生效
7. 任务看板推进：待开始 → 进行中 → 已完成（走 `/tasks/{id}/status` 状态机）
8. 工时填报 8 小时 → 提交 → 审批通过（自动归集人工成本 1,600 元）
9. 成本归集：差旅费 20,000 元
10. 收入确认：里程碑方式 400,000 元
11. 开票计划：一期上线验收开票 400,000 元 → 开票（生成发票号）
12. 项目损益：已确认收入 ¥40.00 万、成本合计 ¥2.16 万、项目毛利 ¥37.84 万、毛利率 94.6%、预算执行 3.9%

已知限制与后续项：

- 工时列表接口 `entries` 返回 `null`，适配层对当前页逐单补详情（页大小 10 内可接受），建议契约增加 `includeEntries` 或列表直接带明细。
- 详情页按 6 个子资源并行拉取、且每次写操作后整体刷新，单页可达 30+ 次 GET，建议后续提供 `/projects/{id}/summary` 聚合端点。
- 项目健康度、项目进度、任务数/完成数、月度成本趋势无契约字段，分别按固定健康、任务进度均值、当前页统计、空态展示。
- 资源计划：契约仅 `POST`（单条新增）、视图无新增行入口，真实模式只读。
- 开票「确认收款」无契约接口（仅 `/issue`），点击会提示到财务应收模块登记；开票计划创建后不可修改。
- 预算科目重复保存返回 409（无更新接口），界面保持原值。
- 成本类别、工时类型无契约字段：成本类别写入 `vendor` 回读展示，工时类型不落库（说明写入 `workContent`）。
- `frontend/apps/pm-app` 产物为微前端 ESM（`dist/pm-app.js`），5184 端口只托管该模块，需经工作台 `/apps/pm` 访问，无独立 `index.html`。

### 3.14 P31 客户域订单与履约 / 会员与营销两单元集成说明（`crm-commerce-integration`）

分支来源：客户域后端 `eaf35af` + 前端 `28b58e6` 并入 P29 基线 `0f0541a`。两个 bundle 的同名分支均为 `pm-complete`，分别 `git fetch … pm-complete:refs/heads/order-backend` / `order-frontend` 后再合并；两次 `--no-ff` 合并均无文本冲突（后端只改 `backend/domains/crm`、契约、IAM、部署与网关，前端只改 `frontend/apps/crm-app`、`docs/screenshots` 与根 `package.json`），语义冲突只有一处：`scripts/ci/smoke-test.py` 的工作台订阅数与应用清单断言（客户域新增两个单元后订阅 24→29、清单 26→31），已按新基线修正。

前后端契约差异与修正（以 `ecosystem/contracts/openapi/crm.yaml` 为准，只改适配层与交互入口，不改后端状态机）：

| # | 差异 | 契约口径（`crm.yaml`） | 修正 |
| --- | --- | --- | --- |
| 1 | 订单转入路径 | 无 `/orders/from-quote`、`/orders/from-contract`，统一 `POST /orders` 并带 `quoteId` / `contractId` | `api.js` 两个转入方法改调 `POST /orders`，请求体由适配层收敛为来源单据号与名称/负责人/备注 |
| 2 | 订单状态枚举 | `DRAFT/CONFIRMED/ALLOCATED/SHIPPED/RECEIVED/CLOSED/CANCELLED` | 视图枚举与 `constants.js`、`permissions.js` 全部改为契约七态；移除 `PENDING_CONFIRM/PARTIALLY_SHIPPED/COMPLETED/RETURNED`（退货是独立子资源，不改变订单状态） |
| 3 | 缺少「分配」动作 | `POST /orders/{id}/allocate`（`warehouseId` 必填，`lines` 为空即整单分配） | 订单详情新增「分配库存」按钮，默认主仓 `WH-MAIN`，分配后才能发货（后端 409 强校验） |
| 4 | 签收字段 | `ReceiveRequest{receiverName, remark}` | 原 `{receiver}` 丢弃 → 适配层映射 `receiverName`，收货人落库并回显 |
| 5 | 退货路径与结构 | `POST /orders/{id}/returns`，`ReturnRequest{shipmentId, reason, lines[{orderLineId, quantity}]}` | 路径由 `/return` 改为 `/returns`；视图只采集总数量，适配层按「已签收 − 已退」顺序摊到行并自动带最近发货单 |
| 6 | 回款状态与登记 | 无 `/payments` 前端入口；状态 `UNPAID/PARTIALLY_PAID/PAID` | 新增「登记回款」弹窗（`POST /orders/{id}/payments`）；视图 `PARTIAL/OVERDUE` 收敛为 `PARTIALLY_PAID`；`paidAt` 为 date-time，适配层把日期补 `T00:00:00Z`，回款方式对齐 `BANK_TRANSFER/CHECK/ONLINE/CASH/OTHER` |
| 7 | 发票关联 | `InvoiceRequest{invoiceNo, invoiceDate, amount, status}`，契约无候选发票池与 `/invoices` 列表接口 | 原「按 `invoiceIds` 勾选」无法实现 → 弹窗改为「展示订单已关联发票 + 登记发票号/日期/金额关联」；`orderInvoiceCandidates` 真实模式直接回读订单发票，移除不存在的 `/api/crm/invoices` 回退 |
| 8 | 订单详情聚合 | 列表行 `lines/shipments/returns/payments/invoices` 为 `null`，仅 `GET /orders/{id}` 返回全量 | 适配层对空值兜底为 `[]`；列表金额/进度使用行汇总字段，详情抽屉拉取单订单后才展示行级分配/发货/收货/退货数量 |
| 9 | 会员等级 | `MemberLevel` 编码为 `BRONZE/SILVER/GOLD/PLATINUM`（租户等级配置） | 视图 `NORMAL/BASIC` 收敛为 `BRONZE`，`constants.js` 等级字典改为契约四档；新增 `GET /member-levels` 与 `POST /members/{id}/level` 适配 |
| 10 | 会员建档字段 | `MemberRequest{name, mobile, email, gender, status, birthday, accountId, tags, remark}`，无 `level/region/owner/preferredChannel` | `phone→mobile`；等级只走等级接口，建档不再提交 `level`；区域/负责人/偏好渠道契约无字段，界面保留只读展示 |
| 11 | 积分调整 | `POST /members/{id}/points` 请求 `{changeType, points, source, businessNo, remark}`，返回 `Member`（不含台账行） | 适配层 `type→changeType`、`refNo→businessNo`、`note→remark`；台账改读 `GET /members/{id}/points/ledger`；等级由累计积分自动推导，联调 +6,000 分触发青铜→黄金 |
| 12 | 全局积分台账 | 契约无 `/points` 全局接口 | 真实模式下「积分台账」页由适配层按会员（前 100 名）拉取台账聚合、本地筛选分页，并汇总获得/抵扣/调整/过期 |
| 13 | 优惠券字段与状态 | `CouponRequest{couponCode, name, type(AMOUNT/DISCOUNT), faceValue, discountRate, minAmount, memberId, campaignId…}`；状态 `UNUSED/USED/EXPIRED` | `code→couponCode`；面额按类型写 `faceValue` 或 `discountRate`；`threshold→minAmount`；状态字典与徽章改为未使用/已使用/已过期，移除 `SCHEDULED/DISABLED/GIFT` |
| 14 | 活动状态机 | 仅 `POST /campaigns/{id}/launch`，状态 `DRAFT/LAUNCHED/COMPLETED/CANCELLED` | `updateCampaignStatus` 在 `LAUNCHED` 时路由 `/launch`；详情状态操作收敛为「启动活动」，移除暂停/结束等契约不存在动作 |
| 15 | 活动子资源 | 成员 `GET|POST /campaigns/{id}/members`、ROI `GET /campaigns/{id}/roi`、指标 `POST /campaigns/{id}/metrics` 均为独立接口，`Campaign` 主档不含 `members/metrics/roi` | 详情改为「主档 + 成员 + ROI 并行聚合」；新增「加入活动」会员选择与「ROI 指标登记」（曝光/点击/线索/转化/成本/收入），登记后 ROI 按 `(收入−成本)/成本` 刷新 |
| 16 | 活动目标字段 | `CampaignRequest.goal` 为整数目标值 | 表单「活动目标」由长文本改为数值输入；未填写时详情显示 “—”（不再误显示 0） |
| 17 | 客群条件 | `Segment.criteria` 为单段文本，非结构化条件对象 | 表单的结构化条件（等级/标签/区域/累计消费/活跃天数）序列化为可读规则串提交；列表以文本标签回显 |
| 18 | 权限点 | IAM `V23__crm_order_member_permissions.sql` 新增 `crm:order:read/write/confirm/ship`、`crm:member:read/write`、`crm:campaign:read/write` | 前端补 `ORDER_CONFIRM/ORDER_SHIP` 常量，确认、分配/发货/签收/退货、回款、发票按钮按对应权限与订单状态双重判定，缺权限时给出原因提示 |
| 19 | 冒烟断言 | 客户域新增两个应用入口（订阅 29 / 清单 31） | 更新工作台统计断言与客户域入口校验（订单与履约、会员与营销） |

业务口径与联调结论：

- 订单行级数量闭环：分配写 `allocatedQuantity`、发货写 `shippedQuantity`、签收写 `receivedQuantity`、退货写 `returnedQuantity`，发货数量不得超过分配数量、退货不得超过已签收未退数量（后端 409）。
- 回款按累计金额推导 `UNPAID/PARTIALLY_PAID/PAID`；开票金额按已关联发票汇总并回写 `invoiceStatus`；退货金额由后端按行金额与退货数量计算。
- 会员积分变动同时刷新余额、累计积分与等级（等级阈值来自租户等级配置）；营销活动 ROI 与会员转化率均由指标行汇总，不含前端估算。
- 前端真实模式不读取 mock 数据，mock 仍只用于独立预览与单元测试；两个单元在应用中心均为独立入口（`/apps/crm?tab=order`、`?tab=member`）。

集成验证结果（本机真实运行，2026-12-18）：

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 20 个模块全部 `BUILD SUCCESS`，361 个用例通过，0 失败 / 0 错误 / 0 跳过（客户域新增订单状态机、分配/发货/签收/退货/回款/发票、会员等级积分、优惠券、活动 ROI、权限与租户隔离用例） |
| 前端依赖与构建 | `npm install`、`npm run build` | 12 个前端产物全部构建通过（含 `crm-app`） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个测试文件 / 35 个用例通过 |
| 客户域测试 | `npm test -w @fl/crm-app` | 10 个测试文件 / 50 个用例通过（订单/会员新增 4 个测试文件） |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 285 项断言全部通过 |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 285 项断言全部通过；`fl_crm` 迁移 `V1~V5` + `V100__crm_rls.sql` 成功（非超级用户 `fenglin`，fail-closed；14 个服务连接池叠加需 `max_connections≥500`） |
| 订单真实联调 | 浏览器 `/apps/crm?tab=order` | 报价 `quote_demo_002` 转入 → `SO-2026-0008`（¥400,000）→ 确认 → 分配（主仓）→ 发货 `SHP-2026-0003`（顺丰速运）→ 签收 → 退货 `RTN-2026-0002`（1 套 / ¥15,000）→ 回款 ¥368,000（状态 `PAID`）→ 发票 `INV-2026-INT-0001`（¥368,000 / 已开票），全部命中 `/api/crm/**` |
| 会员真实联调 | 浏览器 `/apps/crm?tab=member` | 建档 `MB-2026-0005`（青铜）→ 积分 +6,000 → 等级自动升黄金会员 → 满减券 `INT50` → 活动 `MC-2026-0004` 启动 → 加入会员 → 指标（成本 20,000 / 收入 86,000 / 点击 2,600 / 转化 36）→ ROI 330%、会员转化率 36.0% |

真实模式联调链路（`http://localhost:5173` → 租户管理员 → `/apps/crm`，右上角「真实接口」，无 mock）见 [12.13 P31 客户域订单与履约 / 会员与营销](#1213-p31-客户域订单与履约--会员与营销真实接口-apicrm-无-mock)。

已知限制（未在本分支扩展契约或状态机）：

- 契约无 `quoteNo/contractNo`，订单详情「来源单据」显示 “—”；`expectedDeliveryDate/contactName/contactPhone/shippingAddress` 契约无字段，界面为只读空值。
- 订单列表接口不返回行与子单据（`lines/shipments/returns/payments/invoices` 为 `null`），列表只按汇总字段展示，行级数据需打开详情。
- 发票关联以「发票号 + 金额」登记（契约不提供候选发票池与发票查询接口），与财务「税务与发票」模块的发票池尚未打通。
- 退货只采集总数量与原因，退款金额由后端按行金额计算；不支持部分行自定义金额。
- 全局积分台账无契约接口，适配层按会员逐页聚合（当前取前 100 名会员，超出需分页或后续提供聚合端点）。
- 会员详情需并行拉取台账与优惠券；`CampaignMember` 不含会员等级，活动成员「等级」列显示 “—”。
- 活动列表无 ROI 字段（ROI 只在 `/campaigns/{id}/roi`），列表 ROI 列显示 “—”；活动目标为整数，原文本目标已改为数值。
- 客户域微应用产物为 ESM（`dist/crm-app.js`），5183 端口只托管模块，需经工作台 `/apps/crm` 访问。

## 3.12 P33 数据域三单元集成（2026-12-18）

数据域后端 `40704b1`（`backend/domains/bi` 三单元服务与契约）与前端 `4b852d1`（`frontend/apps/bi-app` 三单元微应用）在 P31 基线 `fdd1f26` 上分别以 `bi-backend` / `bi-frontend` 分支合入集成分支 `bi-integration`（先合后端、再合前端）。两次合并均无文本冲突（业务文件互不重叠），真正的冲突面在「契约字段 ↔ 前端视图模型」的适配层与枚举/权限口径，逐项修正如下。

### 3.12.1 契约与前端适配修正（不改变后端业务逻辑）

| # | 类别 | 契约（`bi.yaml` / 后端 DTO） | 前端原实现 | 修正 |
| --- | --- | --- | --- | --- |
| 1 | 查询路径 | `POST /api/bi/datasets/{datasetId}/query` | `POST /api/bi/query`（契约不存在） | 改为契约路径，`datasetId` 入路径，请求体只放 `QuerySpec` |
| 2 | 查询构建 | 度量为 `{field, aggregation}`；排序字段必须是维度编码或度量别名（后端默认别名 `sum_<field>`） | 度量传字段编码数组、按字段编码排序 | 适配层补 `aggregation=SUM`，排序映射为 `sum_<field>`，回读报表定义时还原 |
| 3 | 筛选 | `values: string[]`，操作符枚举含 `LIKE` | `{field, operator:'CONTAINS', value}` | 适配层 `CONTAINS → LIKE`、`value → values:[value]`，回读反向映射 |
| 4 | 查询结果 | 列为 `{field, role, dataType}`、`rowCount` | 读 `key/type/format/sourceRows` | 适配层映射列与行数，结果表/图表/CSV 表头一致 |
| 5 | 数据集 | `sourceDomain/ownerName/fields[role]` | 读 `domain/owner/dimensions/measures` | 列表与详情统一由 `fields[role]` 派生维度/度量，`rowCount`、`lastSyncedAt` 同步 |
| 6 | 报表 | 请求/响应为 `definition`(QuerySpec) | 提交与读取 `query` | 双向映射，`datasetCode→datasetName`、`ownerName→owner` |
| 7 | 订阅路径 | `POST /api/bi/reports/{reportId}/schedules`，`recipients` 为数组 | `/reports/{id}/subscriptions`，`recipients` 单串 | 路径与请求体对齐；回读把数组拼为可读文本，`time` 取表单默认值 |
| 8 | 已保存报表执行 | `POST /api/bi/reports/{reportId}/run`（写运行记录并发布事件） | 把报表定义当临时查询提交 `/api/bi/query` | 改为 `/run` 取 `result`，报表口径以服务端定义为准 |
| 9 | 指标版本 | `versionNo/changedAt/changedBy/changeNote`，`version` 为当前版本号 | 读 `version/date/author/change` | 适配层映射并标记 `CURRENT/HISTORY`，版本号显示 `v{n}` |
| 10 | 指标血缘 | `Metric.lineage` 为上游列表；图为 `LineageGraph(nodes/edges)` | 读 `lineage.upstream/downstream` | 扁平列表映射为上游节点（`type/name/id`），下游消费暂无契约来源保持为空 |
| 11 | 驾驶舱数值 | `Dashboard` 只有 `widgets`，KPI 数值在 `POST /dashboards/{id}/refresh` 的 `WidgetValue` | 直接读 `kpis/charts/table` | 详情后调用 refresh 合并：KPI 取 `value`，图表取 `rows[dimension,value]`；刷新/发布同路径 |
| 12 | 权限点 | IAM 仅授予 `bi:dashboard:read/write/publish`、`bi:report:read/write`、`bi:metric:read/write`、`bi:asset:read` | 导出/订阅判定自造 `bi:report:export`、`bi:report:subscribe`（永不授予） | 导出复用 `bi:report:read`、订阅复用 `bi:report:write`，真实模式导出/订阅按钮可见可用 |
| 13 | 状态枚举 | 资产 `TABLE/FIELD`、质量规则筛选 `ENABLED/DISABLED`、指标 `DRAFT/ACTIVE/DEPRECATED`、主题域 `CRM/FIN/HCM/SCM/PM`、订阅格式仅 `CSV` | `VIEW/API/FILE`、`PASS/WARN/FAIL`、`CERTIFIED`、中文主题域、`XLSX/PDF` | 常量与徽章/筛选统一到契约枚举，避免 400 与空列表 |
| 14 | 指标版本登记 | `PUT /api/bi/metrics/{id}`：公式或口径变化时版本 +1 并写版本台账 | 「登记新版本」仅演示 toast | 新增版本弹窗，提交真实 PUT（口径/变更说明），成功后刷新详情与版本记录 |
| 15 | 质量校验 | `POST /api/bi/quality-rules/{ruleId}/check` | 质量规则页只读、无动作 | 每条规则补「执行校验」，回显「通过/失败 + 失败行数」，停用规则禁用 |
| 16 | 冒烟脚本 | 数据域断言需携带 `bi:report:read`，且 URL 需编码中文 | 用员工令牌（仅 `bi:dashboard:read`）查数据集 403；`keyword=订单` 未编码抛 `UnicodeEncodeError`；工作台订阅数仍断言 29 | 改用租户管理员令牌、`urllib.parse.quote`、订阅数断言 29→31（数据域新增两个入口） |
| 17 | 启动与文档 | `scripts/dev/start-local.sh` 只启动了数据域服务 | 数据域前端 5185 未纳入一键启动 | 增加 `fl-bi-app` 静态站点（`FL_BI_APP_PORT`）与启动清单，README 补齐能力、端口与 P1 进度 |

### 3.12.2 集成验证结果（本机真实运行，2026-12-18）

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | `BUILD SUCCESS`，19 个测试模块 392 个用例通过，0 失败 / 0 错误 / 0 跳过（数据域 31 个用例：查询聚合、CSV 导出、驾驶舱发布、事件幂等、血缘与质量、指标版本、权限、RLS、租户隔离、种子数据、冒烟） |
| 前端依赖与构建 | `npm install`、`npm run build` | 13 个前端产物全部构建通过（`bi-app` 370.47 kB / gzip 100.11 kB） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个测试文件 / 37 个用例通过（含数据域入口展开与去重） |
| 数据域测试 | `npm test -w @fl/bi-app` | 6 个测试文件 / 24 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 291 项断言全部通过（新增数据域三入口可启动、数据集可读、查询构建聚合） |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 291 项断言全部通过；`fl_bi` 迁移 `V1/V2/V3` + `V100__bi_rls.sql` 成功，`fl.bi.*` 事件经事务性 Outbox 投递 |

端口说明：本机 8087 / 8088 已被预览代理占用，按 README 用 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖启动（网关 `FL_HCM_URI` / `FL_FIN_URI` 由脚本同步，冒烟用 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL` 覆盖）；数据域服务 8097、数据域微应用 5185 使用默认端口。

### 3.12.3 真实模式浏览器联调（PostgreSQL profile，`/apps/bi`，右上角「真实接口」）

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 入口与驾驶舱 | 租户管理员登录 → `/apps/bi?tab=dashboard` → 打开「经营分析驾驶舱」 | 4 个 KPI（营业收入/订单量/期末人数/库存金额）与区域收入分布由 `POST /dashboards/{id}/refresh` 计算，KPI 数值非 mock |
| 查询构建 | `/apps/bi?tab=analysis` → 数据集「订单收入成本分析数据集」→ 维度「区域」+ 度量「收入金额」→ 运行查询 | `POST /api/bi/datasets/ds_order_revenue/query` 返回 3 行，页面显示「扫描 3 行 · 分组 3 个 · 耗时 2 ms」 |
| 保存报表 | 查询结果「保存报表」→ 名称「P33 联调收入分析」 | `POST /api/bi/reports` 落库 `rpt_...`，状态 `SAVED`，版本 1；「已保存报表」列表即时出现 |
| CSV 导出 | 已保存报表「导出」 | 按 `POST /reports/{id}/run` 取数（`bi_report_run` `MANUAL/JSON/3 行`），前端生成带 BOM 的 CSV，提示「已导出 3 行 CSV 明细」 |
| 驾驶舱发布 | `/apps/bi?tab=dashboard` → 「P33 联调驾驶舱」（`POST /api/bi/dashboards` 预置草稿）→「发布驾驶舱」 | 状态 `DRAFT → PUBLISHED`，版本 1 快照落库，`fl.bi.dashboard.published.v1` 进入 Outbox 并 `SENT` |
| 指标口径 v1→v2 | `/apps/bi?tab=metric` → 「营业收入」→「登记新版本」改统计口径 + 变更说明 | `PUT /api/bi/metrics/{id}`：版本 1→2，版本台账新增「P33 联调口径变更」（当前版本 v2，v1 转历史），`fl.bi.metric.changed.v1` `SENT` |
| 指标血缘 | 指标详情「指标血缘」 | 上游出现「订单收入成本分析数据集」等节点，当前指标显示 `metric_revenue · v2` |
| 质量规则校验 | 「质量规则」页签 → 第一条规则「执行校验」 | `POST /api/bi/quality-rules/{id}/check` 返回 `PASS`（失败行 0/3），`bi_quality_check` 落库，卡片最近执行时间刷新 |

以上请求全部命中真实 `/api/bi/**`（网关 8080 → 数据域 8097），页面无「演示数据」标记；数据可由 `fl_bi` 库的 `bi_report`、`bi_report_run`、`bi_dashboard`/`bi_dashboard_version`、`bi_metric`/`bi_metric_version`、`bi_quality_check` 与 `outbox_event` 交叉核对。

### 3.12.4 已知限制（未在本分支扩展契约）

- 驾驶舱筛选（期间/组织/区域）在契约中无查询参数，`GET /dashboards/{id}` 与 `/refresh` 不接受筛选条件，「应用筛选」只回显不改算；`Dashboard` 也缺业务域字段，列表的业务域筛选不参与后端过滤。
- 契约的 `GET /reports/{reportId}/export`（服务端 CSV + 运行记录）未接入 UI，当前导出由前端按 `/run` 结果生成 CSV。
- 指标血缘只有上游列表与 `LineageGraph`，无「下游消费」查询端点，血缘图下游恒为空。
- `qualityScore` 不在契约中，指标详情/资产目录的质量分为 0（真实质量信息以质量规则页的校验结果为准）。
- 订阅契约只有频率与 `cron`，无 `time` 字段，回显用默认 09:00；未提供取消订阅 UI（接口 `/schedules/{id}/cancel` 已具备）。
- 驾驶舱新建/编辑无 UI（`POST/PUT /dashboards` 已具备），联调草稿通过 API 预置；发布动作已走 UI。
- `EMPLOYEE` 仅授予 `bi:dashboard:read`，可进驾驶舱但不能使用自助分析（数据集接口 403）；如需员工自助分析，应在 IAM 追加 `bi:report:read`。

### 3.15 P36 制造域两单元集成（`mom-integration`，2026-12-18）

制造域后端 `5251f7e`（`backend/domains/mom` 微服务、契约 `mom.yaml`、Flyway 迁移、网关路由、工作台应用清单）与前端 `bf233f0`（`frontend/apps/mom-app` 工艺与 BOM / 生产计划与排程微应用、`/apps/mom` 宿主）在 P1 收口基线 `5f7527d` 上分别以 `mom-backend` / `mom-frontend` 分支合入集成分支 `mom-integration`（先合后端、再合前端），交付分支 `mom-plan-complete`。两次合并均无文本冲突（后端改 `backend/domains/`、`backend/platform/`、`scripts/`，前端改 `frontend/` 与根 `package.json`），真实冲突面在「契约 ↔ 前端适配层」。

两个业务单元（服务 `fl-biz-mom`，端口 8098，库 `fl_mom`，权限点 `mom:bom:*` / `mom:plan:*`）：

- **MOM-05 工艺与 BOM**：工厂/车间/工作中心/工作日历与物料主数据、多级 BOM（版本、生效失效、替代料与损耗率）、BOM 多级展开、工艺路线（工序、工序参数、准备/单件/排队工时）、设计变更 ECN（发起 → 提交 → 审批 → 生效，生效落 BOM 行）。
- **MOM-01 生产计划与排程**：主生产计划 MPS（独立需求、发布、关闭）、MRP（低层码逐层展开、库存与在途净算、计划订单、需求明细）、产能负荷（工作中心日历、负荷率）、简化 APS（有限产能正排、工序衔接）、生产工单头/行与下达事件 `fl.mom.workorder.released.v1`。

#### 3.15.1 契约与前端适配修正（不改变后端业务逻辑）

| # | 类别 | 契约（`mom.yaml` / 后端 DTO） | 前端原实现 | 修正 |
| --- | --- | --- | --- | --- |
| 1 | 工艺路线入口 | 工艺路线按物料维护：`GET /api/mom/routings?materialId=`，无 BOM 子资源 | `GET /api/mom/boms/{id}/routing`（契约不存在） | 先取 `GET /boms/{id}` 得 `materialId`，再按物料取路线（草稿优先、否则最新已发布） |
| 2 | 工序保存 | `PUT /api/mom/routings/{routingId}`，请求体为整单 `RoutingRequest`（工序全量替换） | `PUT /api/mom/boms/{bomId}/routing/operations/{opId}`（契约不存在） | 取路线原值 → 仅替换被编辑工序的工时/参数 → 整单 PUT；非草稿路线禁用编辑（与后端 409 口径一致） |
| 3 | 路线发布 | `POST /api/mom/routings/{routingId}/release` | `POST /api/mom/boms/{bomId}/routing/release` | 改为契约路径，`bomId` 保留在视图模型供页签联动 |
| 4 | BOM 详情聚合 | `GET /boms/{id}` 返回扁平 `lines`，多级结构在 `GET /boms/{id}/tree`；无 `versions` 子资源 | 一次取 `boms/{id}` 后直接用内嵌 `versions`/`route` | 详情并行聚合「详情 + 多级树 + 同物料版本列表 + 路线 + ECN」，树节点映射 `quantityPerParent → 标准用量`，替代料行从树里剔除并挂到主料行做优先级标签 |
| 5 | BOM 清单汇总 | `Bom` 无 `levelCount`，`substitute` 为行级布尔 | 列表直接读 `levelCount/substituteCount` | 列表按多级树推导结构层级（最多补齐 12 条，避免 N+1），替代料数按 `substitute=true` 行统计 |
| 6 | 损耗率口径 | 契约 `lossRate` 为**百分点**（`2.00 = 2%`） | 适配层把 ≤1 的值放大 100 倍 | 统一按百分点读，避免 0.5% 显示为 50% |
| 7 | ECN 创建 | `EcnRequest` 必填 `materialId` + `lines[]`（`changeAction/bomLineId/...`），`targetBomId` 关联 BOM | 只提交 `bomId/type/title/reason/impactLines` | 适配层按目标 BOM 当前行生成同等数量的 `UPDATE` 明细（数量/损耗保持原值，等效不改数），表单字段映射 `reason→changeReason`、`bomId→targetBomId` |
| 8 | ECN 生效 | `POST /api/mom/ecns/{id}/apply`，`APPROVED → EFFECTIVE` | 列表只到「已通过」，无生效入口 | 新增「生效」动作（`mom:bom:release` + `APPROVED` 可点）与 `EFFECTIVE` 状态徽章，mock 传输层同步 |
| 9 | ECN 字段 | `changeType/changeReason/submittedBy/approvedAt/rejectReason/targetBomId` | 读 `type/reason/applicant/decidedAt/comment/bomId` | `toEcn` 增加契约别名，`impactLines` 回落 `lines.length`，`type` 客户端过滤（契约不支持类型参数） |
| 10 | MPS 列表 | `Mps` 为「计划头 + `lines[]` 独立需求行」，状态 `DRAFT/RELEASED/CLOSED`，`priority` 为 1~9 整数 | 表格按单行计划渲染，状态 `CONFIRMED`，优先级 `HIGH/MEDIUM/LOW` | 头行拍平为需求行（`id` 取 MPS 头、另存 `lineId`），`RELEASED→CONFIRMED`、`1~3/4~6/7~9 → 高/中/低` |
| 11 | MPS 新建/确认 | `MpsRequest` 必填 `name/plantId/lines[{materialId,demandDate,quantity}]`；发布为 `POST /mps/{id}/release` | 提交 `materialCode/period/...` 单行扁平体，确认走 `/confirm` | 适配层按物料编码查主数据、取首个工厂拼装 `MpsRequest`，确认映射 `/release` |
| 12 | MPS 需求行修改 | 契约无需求行更新接口（只有追加行/发布/关闭） | `PUT /api/mom/mps/{id}` | 真实模式明确提示「未提供需求行修改」，不做伪造写入（见 3.15.4） |
| 13 | MRP 运行 | `POST /api/mom/mrp/runs` 入参仅 `{mpsId, remark}`，结果 `MrpRunDetail{run, demands, plannedOrders}` | 提交需求日期/展望期/批量策略，读取 `results[]` 平铺结构 | 取已发布 MPS 传 `mpsId`；`demands` 与 `plannedOrders` 按物料合并为视图行（毛/净/计划量/`MAKE|BUY`/提前期=需求日−建议下单日/缺料=净需求>0 且无计划订单） |
| 14 | 最近一次 MRP | 只有 `GET /mrp/runs` 列表 + `GET /mrp/runs/{id}` | `GET /api/mom/mrp/runs/latest`（契约不存在） | 取列表首条再按 ID 读详情，无记录时按 404 交给空态 |
| 15 | 产能负荷 | `GET /api/mom/capacity/loads` 返回「工作中心 × 日期」扁平行（`requiredMinutes/availableMinutes/loadRate`） | 读 `weeks/rows/cells` 矩阵 | 适配层按周一分组聚合成「工作中心 × 周」矩阵（工时=分钟/60，负荷率=占用/可用，≥85% 饱和、>100% 超载），窗口按数据日期最大 6 周 |
| 16 | APS 排程 | `GET/POST /api/mom/schedules` 返回工序级扁平行（`plannedStart/End`、`operationSeq`、`priority` 整数） | `GET/POST /api/mom/aps/schedule|reschedule`（契约不存在） | 改为 `/schedules`；按工作中心分组成泳道，日期取 `plannedStart/End`，重新排程传 `{runId, priorityRule, startDate, horizonDays}`（`runId` 取最新 MRP 运行）；无工单量的计划订单任务以工序名展示 |
| 17 | 工单 | `GET /api/mom/production-orders`、`POST /production-orders/{id}/release`，状态 `DRAFT/RELEASED/CANCELLED`，计划期为 `plannedStartDate/plannedEndDate` | `/api/mom/work-orders`、状态 `PLANNED/…`、`planStart/planEnd` | 路径与字段对齐，`DRAFT→计划`、`CANCELLED` 新增枚举；工单无工作中心字段，页面显示「—」 |
| 18 | 应用中心清单 | 后端 `wb_app` 应用 ID 为 `fl-mom-bom` / `fl-mom-planning` | 前端 `MOM_PLAN_APP_ID = fl-mom-plan`，与后端 ID 不同 | 前端 ID 对齐后端，`appendMomEntries` 去重后应用中心不再出现重复的「生产计划与排程」 |
| 19 | 一键启动 | `scripts/dev/start-local.sh` 只启动了 8098 服务 | 制造域微应用 5186 未纳入启动与清单 | 增加 `fl-mom-app` 静态站点（5186）与启动摘要，`/apps/mom` 可直接装载 |

#### 3.15.2 集成验证结果（本机真实运行，2026-12-18）

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | `BUILD SUCCESS`，22 个模块 444 个用例通过，0 失败 / 0 错误 / 0 跳过（制造域 24 个用例：BOM 版本与替代料、ECN 审批生效、MRP 低层码展开、产能与 APS、工单下达、权限、租户隔离、事件幂等、RLS、种子数据、全链路冒烟） |
| 前端依赖与构建 | `npm install`、`npm run build` | 232 个包安装通过，14 个前端产物全部构建成功（`mom-app` 393.26 kB / gzip 100.94 kB） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个测试文件 / 42 个用例通过（含制造域入口展开与去重） |
| 制造域测试 | `npm test -w @fl/mom-app` | 4 个测试文件 / 17 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 327 项断言全部通过（含制造域 8098 健康、两个应用入口、BOM→工艺→MPS→MRP→产能→APS→工单下达与跨租户隔离） |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 327 项断言全部通过；`fl_mom` 迁移 `V1/V2/V3` + `V100__mom_rls.sql` 成功，`fl.mom.workorder.released.v1` 经 Outbox `SENT` |

端口说明：本机 8087 / 8088 被预览代理占用，按 README 用 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖启动（网关 `FL_HCM_URI` / `FL_FIN_URI` 由脚本同步，冒烟用 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL` 覆盖）；制造域服务 8098 与微应用 5186 使用默认端口。

#### 3.15.3 真实模式浏览器联调（PostgreSQL profile，`/apps/mom`，右上角「真实接口」）

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| BOM 多级树 | `/apps/mom?tab=bom&sub=bom` → 多级结构 | `BOM-2026-0002`（草稿）结构层级 2 层、物料行 3；`SF-CTRL-MOD` 展开 `RM-CHIP-01`/`PK-BOX-01` 两个二级件，`RM-STEEL-01` 挂替代料 `RM-STEEL-02`（优先级 1），损耗率 2.0% |
| 工艺路线 | 工艺路线页签 | `RT-2026-0001`（已发布 V1.0）3 道工序、4 项工艺参数、准备工时 55 min 合计，工时与参数来自 `/api/mom/routings` |
| ECN 发起审批生效 | ECN 变更 → 发起 ECN（关联 `BOM-2026-0002`、影响 2 行）→ 提交 → 通过 → 生效 | `ECN-2026-0002` 状态 `DRAFT → PENDING → APPROVED → EFFECTIVE`，`fl_mom.mom_ecn` 落库 `EFFECTIVE`，变更明细 `mom_ecn_line` 2 行 |
| MPS | 生产计划与排程 → MPS 主计划 → 新建（`FG-CTRL-CAB` / 2026-12 / 2027-01-12 / 80 台）→ 确认 | `MPS-2026-0004` 创建为草稿后发布为 `RELEASED`，`fl_mom.mom_mps` + `mom_mps_line` 落库 |
| MRP 运行 | MRP 运算 → 执行 MRP | `MRP-2026-0003`：5 个物料、毛需求/净需求（钢板毛 326.4 / 净 226.4、芯片毛 1,240 / 净 940）、5 张计划订单（`MAKE` 控制柜 80、控制模块 155；`BUY` 钢板 226.4、芯片 940、包装箱 237），需求日期 2027-01-12 |
| 产能负荷 | 产能负荷页签 | 3 个工作中心 × 2 周矩阵，平均负荷率 42.0%，瓶颈「总装线」，总负荷/产能 23h / 54.8h，来自 `GET /api/mom/capacity/loads` |
| APS 排程 | APS 排程 → 重新排程 | `APS-2026-0003`：5 个工序任务、3 个工作中心泳道、12-18 ~ 12-22 窗口，`fl_mom.mom_schedule` 落库 5 行 |
| 工单下达 | 工单下达 → 下达 `WO-2026-0002` | 状态 `DRAFT → RELEASED`，下达人 `u_tadmin`，`fl.mom.workorder.released.v1` 进入 Outbox 并 `SENT` |

以上请求全部命中真实 `/api/mom/**`（网关 8080 → 制造域 8098），页面右上角为「真实接口」；数据由 `fl_mom` 的 `mom_bom`/`mom_bom_line`、`mom_routing`/`mom_routing_operation`、`mom_ecn`/`mom_ecn_line`、`mom_mps`/`mom_mps_line`、`mom_mrp_run`/`mom_mrp_demand`/`mom_planned_order`、`mom_capacity_load`、`mom_schedule`、`mom_production_order` 与 `outbox_event` 交叉核对（26 张表，Flyway `V1/V2/V3/V100` 全部 success）。

#### 3.15.4 已知限制（本分支未扩展契约）

- MPS 需求行只能新增/发布/关闭，契约无 `PATCH/PUT` 行更新接口，真实模式下「编辑」给出明确提示，不落伪造写入。
- ECN 表单只维护「影响行数」，适配层按目标 BOM 当前行生成 `UPDATE` 明细（数值不变），行级改数需补前端行编辑器与契约明细编辑；`changeType=ROUTING/BOTH` 的工艺变更后端仍未落地。
- MRP 运行参数（需求日期、展望期、批量策略、安全库存口径、计划范围）不在 `MrpRunRequest` 中，页面参数仅用于展示，实际口径由已发布 MPS 与物料主数据决定；运行耗时后端未返回，显示 0 ms。
- 产能负荷为「MRP 计划订单 → 工作中心日负荷」的既有结果，页面不触发计算（计算接口 `POST /capacity/loads` 需 `mom:plan:run`，未接入按钮）。
- APS 为简化有限产能正排，不支持拖拽调整与资源日历；计划订单任务没有工单数量，甘特条显示工序名。
- 工单无工作中心字段，「工作中心」列显示「—」；来源 MPS 显示 MPS ID（契约未带 MPS 编号）。
- 未做万级 BOM 展开与大批量 MRP 压测，毫秒级目标仍以单测/冒烟规模验证。

### 3.16 P2 批次三：供应链与客户补全（2026-12-19）

P2 批次三在批次二基线 `7624c8b` 上合入四个业务单元：SCM 后端 `ce70a40`（`p2-batch2-finance-grc` / `p42-scm-logistics-replenishment`）、CRM 后端 `595b916`（`p42-crm-service-channel`）、SCM 前端 `9002ac3`（`p2-batch2-finance-grc`）、CRM 前端 `e219a2a`（`p2-batch2-finance-grc`），集成分支 `p2-batch3-scm-crm`，交付分支与标签同名。四次合并无文本冲突，真实冲突面在「Flyway 版本号 ↔ 迁移脚本」与「契约 ↔ 前端适配层」。

四个业务单元（服务 `fl-biz-scm` 8094 / `fl-biz-crm` 8095，微应用 5182 / 5183）：

| 单元 | 入口 | 能力与权限 |
| --- | --- | --- |
| SCM-04 物流与运输 | `/apps/scm?tab=logistics`（子页签：承运商、运输计划、运单跟踪、运费对账、异常） | 承运商与线路、运输计划与配载发运、运单与轨迹节点、运费结算对账（DRAFT→RECONCILED→CONFIRMED）、运输异常与赔付；`scm:logistics:read/write/settle` |
| SCM-05 需求计划与补货 | `/apps/scm?tab=replenishment`（子页签：需求预测、安全库存、补货建议、齐套缺料） | 需求历史与预测（SMA/指数平滑/移动平均，准确率与偏差）、安全库存与补货策略、补货/调拨建议（OPEN→ACCEPTED→EXECUTED、REJECTED）、缺料扫描；`scm:replenish:read/write/run` |
| CRM-05 售后服务与工单 | `/apps/crm?tab=service`（子页签：服务请求、工程师、备件、服务记录、合同、计划） | 报修受理、派单、开始处理、完工、回访满意度、关闭归档与 SLA 倒计时（首响/解决）；`crm:service:read/write/dispatch` |
| CRM-06 渠道与经销 | `/apps/crm?tab=channel`（子页签：经销商、渠道政策、渠道订单、返利结算、库存上报、渠道门户） | 经销商准入审批、等级与区域、渠道订单确认、返利规则与结算（DRAFT→SETTLED）、渠道库存上报与门户；`crm:channel:read/write/settle` |

#### 3.16.1 Flyway 版本撞车与计数修正

| # | 问题 | 处理 |
| --- | --- | --- |
| 1 | SCM 与 CRM 都新增 IAM 权限迁移 `V30__*`，同一 `fl_iam` 历史重复版本 | 保留 SCM `V30__scm_logistics_replenishment_permissions.sql`，CRM 改为 `V31__crm_service_channel_permissions.sql`，内容不变 |
| 2 | 两侧都新增工作台应用迁移 `V25__*`，同一 `fl_workbench` 历史重复版本 | 保留 SCM `V25__scm_logistics_replenishment_apps.sql`，CRM 改为 `V26__crm_service_channel_apps.sql`，内容不变 |
| 3 | 两侧各自把工作台应用计数从 43/45 改到 45/47，合并后应为 47 已订阅 + 2 未开通 = 49 条 | `WorkbenchAppTest`、`WorkbenchTenantIsolationTest` 断言改为 47/49（订阅后 48），`scripts/ci/smoke-test.py` 的应用清单断言同步为 47/49 |
| 4 | 迁移顺序验证 | H2 与 PostgreSQL（`fl_iam` V30→V31、`fl_workbench` V25→V26）均从空库全量迁移成功，`flyway_schema_history` 无重复版本 |

#### 3.16.2 契约与前端适配修正（不改变后端业务逻辑）

| # | 类别 | 契约（`scm.yaml`/`crm.yaml` 与后端 DTO） | 前端原实现 | 修正 |
| --- | --- | --- | --- | --- |
| 1 | SCM 路径 | `/api/scm/carriers`、`/transport-plans`、`/shipments`、`/freight-settlements`、`/transport-exceptions` | `/api/scm/logistics/carriers|plans|waybills|freight-statements|exceptions` | 真实模式改用契约路径，mock 演示路由保留（`real(realPath, mockPath)`） |
| 2 | 运输计划详情 | `GET /transport-plans/{id}` 返回 `{plan, lines, shipment}` | 直接按计划对象渲染 | 新增 `toTransportPlanDetail` 聚合行与运单；发运后契约只返回运单，重新拉取计划详情 |
| 3 | 运单状态 | `CREATED/IN_TRANSIT/DELIVERED/EXCEPTION` | `SIGNED`、`PICKED_UP`、`OUT_FOR_DELIVERY` | `DELIVERED→SIGNED`，`PICKED_UP/OUT_FOR_DELIVERY→IN_TRANSIT`，`RETURNED→CANCELLED`；推进节点映射 `POST /shipments/{id}/depart`，签收映射 `/deliver` |
| 4 | 签收字段 | `DeliverRequest.receiver` 必填 | mock 数据自带 `consignee`，真实运单为空导致 400「签收人不能为空」 | `consignee` 回退 `receiver`，签收请求缺省收货人「收货人」，UI 一次点击即可签收 |
| 5 | 运费对账 | `POST /freight-settlements/{id}/reconcile` → `confirm`，`DRAFT/RECONCILED/CONFIRMED/DISPUTED` | 直接 `confirm`，状态仅 `PENDING/MATCHED` | 「确认对账」先按系统计费（运费−扣款）回填申报额完成 `reconcile` 再 `confirm`；`DRAFT→PENDING`、`RECONCILED→MATCHED`，差异取 `varianceAmount` |
| 6 | 运输异常 | `/transport-exceptions`，`OPEN→CLAIMED→CLOSED`，赔付字段 `compensationAmount` | `/logistics/exceptions`、`handle`、`approvedAmount` | 路径与动作对齐（处理→`/close`、赔付核定→`/claim`），`CLAIMED→CLAIMING`；创建时按运单号反查 `shipmentId` |
| 7 | 需求预测 | 预测「头 + 行」（`demand-forecasts`、`demand-forecasts/{id}`）与 `demand-history` | 单接口返回按物料的 `history[]/forecast[]` | 真实模式合并预测行与需求历史：按物料/仓拼历史序列 + 预测点，准确率百分点归一为小数；`abcClass` 在客户端过滤 |
| 8 | 安全库存 | `safety-stock-policies` + `replenishment-policies` + `stocks` 三个资源 | 单接口返回库存水位与补货参数 | 真实模式并行取三者，按物料+仓合并可用量、在手量、近 3 期日均需求，策略/最大库存取自补货策略；更新策略时写回安全库存，最大库存同步写回补货策略 |
| 9 | 补货建议 | 状态 `OPEN/ACCEPTED/EXECUTED/REJECTED`，动作 `accept/reject/execute`，无「手工新增建议」 | `PENDING/APPROVED/EXECUTED/DISMISSED`、`approve/dismiss`、`POST suggestions` | 状态与动作映射；新增建议映射 `POST /replenishment/run`（按当前周期计算）；`OPEN→PENDING`、`ACCEPTED→APPROVED`、`REJECTED→DISMISSED` |
| 10 | 齐套缺料 | 只有 `shortage-alerts` 预警行 | 齐套卡片 + 缺料明细两段数据 | 真实模式按 `sourceRef` 聚合预警行为齐套卡片（齐套率=1−缺料/需求），明细直接展示预警行；契约无齐套计算资源（见 3.16.4） |
| 11 | 补货权限点 | 契约/迁移只有 `scm:replenish:read/write/run` | UI 审批要求 `scm:replenish:approve`，按钮禁用 | 审批与忽略统一使用 `scm:replenish:write`，权限文案与用例同步 |
| 12 | CRM 服务路径 | `/api/crm/service-requests`、`/service-engineers`、`/service-contracts`、`/maintenance-plans` | `/api/crm/service/requests|engineers|contracts|plans` | 真实模式改用契约路径 |
| 13 | 服务动作与枚举 | `dispatch/start/complete/escalate/close/parts/follow-ups`；状态 `NEW/ASSIGNED/IN_PROGRESS/COMPLETED/FOLLOW_UP/CLOSED`，优先级 `URGENT/HIGH/NORMAL/LOW`，类型 `REPAIR/INSTALL/MAINTENANCE/CONSULT/OTHER` | `resolve`；`PENDING/ASSIGNED/IN_PROGRESS/RESOLVED/CLOSED`，`P1~P4`，`INCIDENT/COMPLAINT/...` | 完工映射 `/complete` 与 `completionSummary`；状态、优先级、类型双向映射（`COMPLETED→RESOLVED`、`P2→HIGH`、`INCIDENT→REPAIR` 等） |
| 14 | SLA 与回访字段 | `reportedAt/responseDueAt/resolveDueAt/assignedAt/completedAt/closedAt`、回访 `satisfactionScore/contactedName/followedAt` | 读驼峰别名、`satisfaction/score` | 适配层补齐 `assignedAt→respondedAt`、`completedAt→resolvedAt`、`satisfactionScore→satisfaction`；SLA 由前端按到期时间计算，契约字段已对齐 |
| 15 | 服务备件/记录 | 契约无备件目录与全量领用/记录资源 | `/service/parts`、`/service/part-usages`、`/service/records` | 备件优先取 SCM `/api/scm/stocks`（无权限时退化为已领用备件去重），领用明细与记录由服务请求聚合 |
| 16 | 工单关闭权限 | 契约只有 `crm:service:write` | UI 关闭要求 `crm:service:close`，按钮不可见 | 关闭与归档统一使用 `crm:service:write` |
| 17 | 经销商等级与准入 | 等级 `S/A/B/C`，状态 `PENDING/ACTIVE/SUSPENDED/REJECTED`，`approve/reject` | `STRATEGIC/GOLD/SILVER/BRONZE`，仅 `approve` | `S/A/B/C ↔ STRATEGIC/GOLD/SILVER/BRONZE` 双向映射；拒绝映射 `/reject`（`reason`）；准入权限统一 `crm:channel:write` |
| 18 | 返利与结算 | `rebate-settlements`（结算单级 `/{id}/settle`），基数 `ORDER_AMOUNT/SALES_AMOUNT`，状态 `DRAFT/SETTLED/CANCELLED` | 批量 `/rebates/settle`，基数 `SALES/PAYMENT/GROWTH` | 批量勾选逐单调用 `/{id}/settle`；基数映射 `SALES→ORDER_AMOUNT`，`DRAFT→PENDING`；返利字段 `orderAmount→salesAmount`、`rebateAmount`、`settledAt` 对齐 |
| 19 | 渠道库存与门户 | `inventory-reports` 按产品行返回；门户按单个经销商 `/dealers/{id}/portal` | 报表级库存、全局门户 | 真实模式按「经销商+上报日期」聚合成报表（含 SKU 数/总量），门户取首个合作中经销商并汇总订单额与待结返利 |

#### 3.16.3 集成验证结果（本机真实运行，2026-12-19）

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | `BUILD SUCCESS`，22 个模块 504 个用例通过，0 失败 / 0 错误 / 0 跳过（SCM 28、CRM 61、工作台 36） |
| 前端依赖与构建 | `npm install`、`npm run build` | 依赖安装通过，14 个前端产物全部构建成功（`scm-app` 976.82 kB / gzip 210.88 kB，`crm-app` 1,138.58 kB / gzip 244.16 kB） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个测试文件 / 46 个用例通过（应用清单 47 已订阅 + 2 未开通） |
| 供应链测试 | `npm test -w @fl/scm-app` | 10 个测试文件 / 56 个用例通过 |
| 客户域测试 | `npm test -w @fl/crm-app` | 14 个测试文件 / 79 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/ci/smoke-test.py` | 358 项断言全部通过 |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上（空库） | 358 项断言全部通过；`fl_iam` V30/V31、`fl_workbench` V25/V26、`fl_scm` V4/V5/V101、`fl_crm` V6/V7/V102 全部 success |

端口说明：本机 8087 / 8088 被预览代理占用，按 README 用 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖启动（网关 `FL_HCM_URI` / `FL_FIN_URI` 由脚本同步，冒烟用 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL` 覆盖）；SCM 8094、CRM 8095 与微应用 5182 / 5183 使用默认端口。

#### 3.16.4 真实模式浏览器联调（PostgreSQL profile）

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 运输计划→运单→签收→运费对账 | `/apps/scm?tab=logistics` 发运 `TP-202612-0001` → 运单 `SHP-202612-0003` 推进节点并发车 → 签收 → `FS-202612-0001` 确认对账 | 计划 `PLANNED→DISPATCHED` 并生成运单；运单 `CREATED→IN_TRANSIT→DELIVERED`，轨迹 `PICKUP/DEPART/DELIVERED` 落 `scm_shipment_track`；结算单 `DRAFT→RECONCILED→CONFIRMED`，差异 0.00、`confirmed_at` 落库 |
| 预测→安全库存→补货建议→调拨 | `/apps/scm?tab=replenishment` 需求预测、安全库存、建议审批 | 4 条预测行（准确率 91.7%~99.4%）、3 条安全库存策略（可用量来自 `scm_stock`）；`SG-202612-0002`（TRANSFER，100 张，苏州工厂仓→上海中心仓）`OPEN→ACCEPTED→EXECUTED` 并落库 |
| 报修→派单→完工→回访→关闭 | `/apps/crm?tab=service` 新建 `SR-2026-0008`（客户/工业交换机/P2/设备无法启动）→ 派单张建国 → 开始处理 → 登记解决 → 回访满意度 5 → 关闭 | 工单 `NEW→ASSIGNED→IN_PROGRESS→COMPLETED→(FOLLOW_UP)→CLOSED`，`crm_service_request` 记录工程师、`completed_at`、`closed_at`、`satisfaction_score=5`，`crm_service_follow_up` 1 条（PHONE/RESOLVED/5） |
| 经销商准入→渠道订单→返利结算 | `/apps/crm?tab=channel` 准入审批 `DL-2026-0003` → 确认 `CO-2026-0001` → 结算 `RS-2026-0002` | 经销商 `PENDING→ACTIVE`；订单 `SUBMITTED→CONFIRMED`；返利 `DRAFT→SETTLED`（3,600.00，`settled_at` 落库） |

以上请求全部命中真实 `/api/scm/**`、`/api/crm/**`（网关 8080，页面「真实接口」），并逐条与 `fl_scm`/`fl_crm` 落库结果核对；同租户 `tnt_demo` 的 RLS（`app.tenant_id`）在 PostgreSQL 下生效。

#### 3.16.5 已知缺口（未在本批次扩展契约）

- 契约无补货建议「手工新增」与齐套计算资源：新增建议走 `POST /replenishment/run`，齐套卡片由 `shortage-alerts` 按来源单号聚合，齐套率按缺料比例推算。
- 预测按「预测单行 + 需求历史」拼装物料序列，无法还原 mock 中的多期实际/预测曲线；准确率以 `accuracyRate` 百分点归一。
- 运费「差异申诉」映射到 `reconcile`（记录申报差异），契约无独立 `DISPUTED` 动作；签收人缺省为「收货人」，正式版需在运单上维护收货人。
- 创建运输计划需 `laneId` 与起运/目的仓库 ID：适配层按线路编码与仓库名解析，名称无法匹配时回退首个仓库。
- CRM 备件目录引用 SCM 实时库存（`/api/scm/stocks`），跨域无权限时退化为已领用备件；无独立备件主数据与入库价格。
- 渠道库存「确认上报」契约无对应动作，真实模式下为本地确认占位；渠道门户按首个合作中经销商展示，未做多经销商切换。
- 未做万级运单/工单压测，毫秒级目标仍以单测与冒烟规模验证。

### 3.17 P2 批次四前半「通用能力」集成（HCM-06 培训与学习 / EAM-02 设施与空间 / OAC-03 行政服务）

在 P2 批次三基线 `4feac8d`（`p2-batch3-scm-crm`）之上合并六个交付包（三个后端、三个前端），集成分支与标签均为 `p2-batch4-common`（本地，未 push）。六个 bundle 内存在同名分支 `p2-batch3-scm-crm`，统一以 `refs/heads/...` 全名 fetch 到 `in/training-be`、`in/training-fe`、`in/facility-be`、`in/facility-fe`、`in/oac-be`、`in/oac-fe` 六个本地引用后分别 `git merge --no-ff`，合并前逐个校验提交 SHA 为 `4feac8d` 的后代。

本批新增 3 个工作台应用入口，形成五个可直达的页面入口链路：

| 入口链路 | appId | 入口 | 覆盖页面 |
| --- | --- | --- | --- |
| 培训与学习 | `fl-hcm-training` | `/apps/hcm?tab=training` | 课程与课件、讲师、培训计划与预算、报名与审批、班次排课、签到与学时、考试与题库、证书与到期提醒、培训档案、合规完成率 |
| 考试与证书 | `fl-hcm-training` | `/apps/hcm?tab=training` | 考试发布、题库维护、证书发放与到期清单 |
| 设施与空间 | `fl-eam-facility` | `/apps/eam?tab=facility` | 空间与工位、会议室预约、门禁与通行、访客管理、能耗与分摊、物业工单 |
| 行政费用 | `fl-oac-admin` | `/apps/oac?tab=admin` | 费用申请、待审批、审批通过与驳回、费用归集 |
| 行政服务台 | `fl-oac-admin` | `/apps/oac?tab=admin` | 服务目录、工单提交、指派受理、办结与处理结果 |

#### 3.17.1 Flyway 版本避让与应用计数

三个后端各自携带一个 workbench `V27` 与一个 IAM `V32`，合并后按模块最大版本顺延重编号（脚本内容未改动）：

| 模块 | workbench 应用清单 | IAM 权限点 | 处理 |
| --- | --- | --- | --- |
| HCM-06 培训与学习 | `V27__hcm_training_app.sql` | `V32__training_permissions.sql` | 保持原编号 |
| EAM-02 设施与空间 | `V27__eam_facility_app.sql` → `V28__eam_facility_app.sql` | `V32__eam_facility_permissions.sql` → `V33__eam_facility_permissions.sql` | 顺延 |
| OAC-03 行政服务 | `V27__oac_admin_app.sql` → `V29__oac_admin_app.sql` | `V32__oac_admin_permissions.sql` → `V34__oac_admin_permissions.sql` | 顺延 |

工作台应用清单从 47 已订阅 + 2 未开通（49 条）调整为 50 已订阅 + 2 未开通（52 条），订阅后计数 48 → 51；`scripts/ci/smoke-test.py` 同步计数并新增培训、设施、行政三个入口的 `entryPath` 断言。H2 与 PostgreSQL 空库启动时 `flyway_schema_history` 均为 `success=true`，无重复版本。

联调中发现租户管理员权限点增至 170 个后，网关同时转发 JWT 与 `X-FL-Perms` 使下游 Tomcat 请求头超过 8 KB 返回 400；已在 `JwtAuthFilter` 校验后剥离下游不再使用的 `Authorization` 头（下游仅消费 `X-FL-*` 受信头）。

#### 3.17.2 契约优先的适配层收敛（后端业务逻辑未改）

三处前端适配层原按 REST 约定实现，本次以 `hcm.yaml`（26 path/36 operation）、`eam.yaml`（设施域 32 path）、`oac.yaml`（68 operation）为准逐项对齐路径、字段、枚举与权限点，视图模型保持不变：

| 模块 | 主要收敛点 |
| --- | --- |
| 培训 `frontend/apps/hcm-app/src/training/backend.js` + `api.js` | 课程详情 `{course,materials}`；计划 `POST /plans/{id}/status`；班次 `POST /sessions/{id}/status`；签到改 `POST /sessions/{sessionId}/attendance`；报名仅接受 `sessionId` 并反查班次/课程拼装视图；证书 `expiresOn/daysToExpire` 派生有效/临期；档案按员工聚合 `TrainingRecord`；合规 `targetType/targetCount` 映射；权限点收敛为 `hcm:training:read/write/publish` |
| 设施 `frontend/apps/eam-app/src/backend.js` + `api.js` | `seats→workstations`、`meeting-bookings→bookings`、`access/*→access-rules\|access-records`、`visitor/appointments→visitors`、`energy/*→energy-meters\|energy-readings\|energy-allocations`；楼宇层级按 `/buildings/{id}` 聚合；预约权限改 `eam:facility:book`，访客审批/放行对齐 `eam:visitor:write`；优先级/状态双向映射（`NORMAL↔MEDIUM`、`SUBMITTED→PENDING` 等） |
| 行政 `frontend/apps/oac-app/src/adapters/admin.js` | 全部前缀改为 `/api/oac/admin/**`；用车派车/归还、用品出库、宿舍退宿、工单 `accept/process/complete`、费用 `submit/approve/reject` 动作映射；费用 `DRAFT/PENDING/SUBMITTED` 统一显示待审批；权限点收敛为 `oac:admin:read/write/approve` |

同期修复的真实缺陷：

- 设施总览在 PostgreSQL 严格模式下 `GROUP BY` 缺少 `f.floor_no` 导致 500，已补入分组列（H2 宽松模式不会暴露）。
- 培训新建班次默认 `DRAFT` 且界面无状态入口，创建后自动流转 `OPEN`；新建课程详情新增「发布课程」动作（`hcm:training:publish`）。
- 培训已通过报名但未登记签到的学员无法补录，签到清单按 `enrollments` 补出待签到行；课程/讲师/计划/班次编号起始序号取时间偏移，避免刷新后 001 撞号。
- 设施工单视图对「已受理」工单直接给「完成」，适配层自动补 `start` 流转；访客审批权限点与 IAM 实授不一致已修正。
- 行政费用新建为 `DRAFT`，审批前自动 `submit`；费用状态映射修正后「通过/驳回」按钮不再显示为已办结。

#### 3.17.3 集成验证

| 验证项 | 结果 |
| --- | --- |
| `mvn -B test`（22 个模块） | 通过，234 个测试类 / 545 条用例，0 失败 0 错误 |
| `npm install` + `npm run build` | 通过，14 个前端产物全部构建成功（hcm-app 1.06 MB、eam-app 573.62 kB、oac-app 330.62 kB） |
| workbench / hcm-app / eam-app / oac-app 测试 | 5 文件 48 条 / 22 文件 110 条 / 16 文件 102 条 / 13 文件 81 条，全部通过 |
| `scripts/ci/smoke-test.py`（H2） | 362 条断言全部通过（端口冲突时以 `FL_HCM_PORT`/`FL_FIN_PORT` 覆盖） |
| `scripts/ci/smoke-test.py`（postgres profile，空库） | 362 条断言全部通过，Flyway 全量迁移成功 |

#### 3.17.4 真实模式浏览器联调（PostgreSQL + 网关 8080）

| 链路 | 操作 | 落库结果 |
| --- | --- | --- |
| 培训：课程→报名→签到→考试→证书 | `/apps/hcm?tab=training` 新建并发布课程 → 班次排课（创建后开放报名）→ 员工张三报名 → 管理员审批通过 → 补录签到（手动补录）→ 查看考试与证书 | 报名 `APPROVED`、签到 `PRESENT`，考试列表与证书列表返回真实数据（1 张临期） |
| 设施：工位→预约→冲突→访客→工单 | `/apps/eam?tab=facility` 空闲工位分配 → 会议室预约（工作日 10:00-11:00）→ 同时段重复下单 → 访客登记/通过/放行 → 报修工单接单/完成 | 预约重复返回 **409**；访客 `CHECKED_IN`；工单 `COMPLETED` |
| 行政：用车→用品→服务台→费用 | `/apps/oac?tab=admin` 用车申请/派车/归还 → 用品申领/发放 → 服务台工单提交/指派/办结 → 费用申请/审批通过 | 用车 `RETURNED`、费用 `APPROVED`，服务台与用品流程全部走通 |

截图归档在 `docs/screenshots/`：`training-course-created.png`、`training-course-published.png`、`training-session-created.png`、`training-enrollment-form.png`、`training-enrollment-approved.png`、`training-checkin-done.png`、`training-exam-list.png`、`training-certificates.png`、`facility-overview.png`、`facility-seat-assigned.png`、`facility-booking-created.png`、`facility-visitor-checked-in.png`、`facility-workorder-closed.png`、`oac-vehicle-returned.png`、`oac-supply-issued.png`、`oac-ticket-resolved.png`、`oac-expense-approved.png`。

#### 3.17.5 已知缺口

- 培训契约未提供题库查询接口（仅 `POST /exams/{id}/questions`）：题库区在真实模式显示空态，新增试题不回显；证书也无 `renew/remind` 动作，续期/提醒按钮提示走考试记录重新发放；合规无催办接口。
- 培训报名/签到响应不含课程名、班次名、部门与学时目标，适配层按班次与员工维度回查拼装；档案必修学时取已完成学时，缺口恒为 0。
- 设施契约总览不含门禁与表计统计，总览卡对应指标按 0 展示（门禁、能耗页签数据正常）；表计无倍率与期初读数，分摊无部门字段（展示楼层/楼宇）；访客无驳回动作，映射为取消。
- 行政契约无库存补货、工单改派、车辆车型/司机归属、宿舍楼层与月租、菜单配额等字段，界面按空值或默认值降级；费用类别超出契约枚举时归入 `OTHER`。
- 统一事件与开放 API 的本批新增事件尚未纳入 `docs/event-catalog`（如培训完成、访客放行、工单办结），后续批次与生态开放清单一起补齐。

## 4. 目录结构


```
fenglin-cloud-hub/
├── pom.xml                          # Maven 父工程（Java 21 / Spring Boot 3.3.5）
├── package.json                     # npm workspaces（19 个前端产物：工作台 + 管理端 + 17 个微应用）
├── backend/
│   ├── platform/                    # ① 微服务中台（12 个模块）
│   │   ├── common/                  # 租户上下文、JWT、权限拦截、审计事件模型、统一响应（fl-common）
│   │   ├── rls/                     # PostgreSQL RLS 会话变量注入（fl-rls）
│   │   ├── eventbus/                # 事务性 Outbox、事件总线适配器、幂等消费（fl-eventbus，包 com.fenglin.cloud.eventbus）
│   │   ├── gateway/                 # Spring Cloud Gateway（用户端/管理端双实例、租户限流）
│   │   ├── iam/ tenant/ authz/ audit/          # 身份、租户、权限、审计
│   │   ├── suite/ integration/ search/         # 套件工厂、连接器平台、搜索中台
│   │   └── billing/                 # 订阅计费
│   └── domains/                     # ② 业务域产品矩阵（16 个模块）
│       ├── hcm/                     # 组织人事 + 考勤排班 + 招聘人才 + 绩效目标
│       ├── fin/ pay/                # 财务（总账/应收/应付/预算/税务）、薪酬与个税（payroll，非支付）
│       ├── scm/ crm/ pm/ mom/ eam/  # 供应链、客户、项目、制造、资产
│       ├── grc/ oac/ bi/            # 合同、协同、数据
│       └── cln/ edu/ expense/ ai/ workbench/   # 医疗、教育、费用报销、智能、工作台聚合
├── frontend/
│   ├── admin/                       # 管理端（独立构建、独立网关）
│   ├── workbench/                   # 用户端统一工作台（唯一入口，含待办/消息/应用中心）
│   ├── apps/                        # 17 个业务微应用（独立 ESM，经 /micro/<app>/<app>-app.js 装载）
│   └── shared/                      # 前端共享源码（应用清单、套件目录）
├── ecosystem/
│   ├── contracts/openapi/           # OpenAPI 3.1 契约基线（platform 各服务 + 业务域）
│   ├── contracts/events/            # 事件信封与业务事件 JSON Schema
│   └── contracts/adr/               # 关键架构决策记录
├── deploy/                          # 部署编排：docker-compose、nginx、私有化安装/升级/回滚
├── infra/
│   ├── database/postgres/init.sql   # 数据库初始化（仅建库）
│   ├── images/                      # Dockerfile.service / Dockerfile.web（19 产物镜像）
│   └── manifests/{k8s,helm}/        # 资源清单
├── scripts/{dev,ci,db,ops,security,perf,compliance}/   # 生命周期脚本（见 scripts/README.md）
├── config/env/.env.example          # 非密配置基线（见 config/README.md）
├── docs/{architecture,design,delivery,compliance,perf,refactor,reports}/   # 文档（迁移映射见 docs/refactor/）
├── sdk/ integrations/ packages/     # 生态与共享包边界说明
├── monitoring/ logging/ security/   # 可观测性与安全基线
├── tenant/ payment/ support/        # 跨服务治理与业务边界说明（不含实现）
├── analytics/ statistics/           # 分析能力与统计口径
└── .github/workflows/ci.yml         # 后端测试 + 前端构建 + 安全基线门禁

每个服务的数据层：
backend/platform/iam|tenant|audit、backend/domains/expense|hcm
├── src/main/resources/db/migration/V*__*.sql       # H2 / PostgreSQL 共用（招聘绩效见 hcm V8/V9，IAM V16/V17）
└── src/main/resources/db/postgresql/V100__rls.sql  # 仅 postgres profile（招聘绩效见 V102__talent_rls.sql）
```


---

## 5. 架构落地映射

| 架构基线 | P0 实现 | 关键代码 |
| --- | --- | --- |
| 微服务中台 | IAM / 租户 / 权限 / 审计独立服务，公共能力下沉 `fl-common` | `backend/platform/*` |
| 业务域矩阵 | 费用域独立服务、独立数据库、独立前端产物，只依赖中台 | `backend/domains/expense`、`frontend/apps/expense-app` |
| 开放 API 生态 | 管理端/用户端双网关 + OpenAPI 3.1 契约基线 | `backend/platform/gateway`、`ecosystem/contracts` |
| SaaS 多租户 | 令牌 `tid` → 网关覆盖 `X-FL-Tenant` → 线程上下文 → SQL `tenant_id` 过滤；缺少身份 fail-closed | `TenantContext`、`TenantContextFilter`、各域 SQL |
| 管理端/用户端分离 | 两套域名/端口、两套网关实例、两个 `client_id`、不同权限域；用户端网关不暴露 `/api/admin/**` | `JwtAuthFilter`、`application.yml` admin profile |
| 统一认证 | OAuth2.1 思路的登录 + 租户切换重新签发令牌（P0 简化为账密 + JWT） | `AuthService` |
| RBAC | 角色 → 权限点写入 JWT；网关粗粒度 + 域内 `@RequirePermission` 二次校验 | `PermissionInterceptor` |
| 审计 | 统一 `AuditClient` 写入本地 Outbox，中继可靠投递审计中心；记录操作人、租户、requestId、IP、结果 | `OutboxAuditClient`、`OutboxRelay` |
| 租户隔离双保险 | 应用层 `WHERE tenant_id = ?` + PostgreSQL RLS（`app.tenant_id` 会话变量，缺失即拒绝） | `TenantRlsDataSource`、`db/postgresql/V100__rls.sql` |
| 事件驱动 | 审计与领域事件事务性 Outbox；Kafka / 本地日志适配器；消费幂等与重试 | `fl-eventbus`、`ecosystem/contracts/events` |
| 管理端安全 | 平台管理员 TOTP 二次认证、恢复码、可开关强制绑定 | `MfaService`、`MfaController` |
| 统一工作台 | 工作台壳 + 导航角标 + 应用清单 + 微应用动态装载 + 同一令牌透传 | `AppShell`、`WorkbenchView`、`AppCenterView`、`ExpenseAppView` |
| 统一数据标准 | 统一响应体、6 位错误码、ULID 风格 ID、UTC 时间、金额 `DECIMAL(20,4)` | `ApiResponse`、`db/migration` |

### 5.1 主链时序

```
浏览器 → 工作台(5173)
  → POST /api/auth/login（网关 8080 → IAM）→ 令牌 + 租户列表
  → POST /api/auth/switch-tenant → 含 tid 的租户令牌
  → 工作台加载应用清单（P0 内置 manifest）
  → 动态 import http://localhost:5175/expense-app.js
  → 微应用以同一令牌调用 /api/expense/**（工作台静态服务代理到 8080）
  → 网关校验 JWT → 注入 X-FL-* → 费用域权限校验 → 租户过滤（应用层 WHERE + PostgreSQL RLS）
  → 报销单 / 审计事件 / 领域事件同事务写入 → Outbox 中继投递审计中心与事件总线
```

### 5.2 管理端隔离

| 维度 | 用户端 | 管理端 |
| --- | --- | --- |
| 前端 | 5173 | 5174（独立构建） |
| 网关实例 | 8080 | 8090（同制品 `admin` profile） |
| 客户端 | `fl-work` | `fl-admin`（网关强制校验） |
| 身份要求 | 任意有效账号 | `PLATFORM_ADMIN`（可叠加 TOTP 二次认证） |
| 管理接口 | 路由不存在，返回 403 | 允许 |
| 数据面 | `/api/expense/**` 等 | `/api/admin/**`、`/api/audit/**` |
| MFA | 不适用 | `fl.mfa.enabled` 开启后，已绑定账号必须完成动态口令挑战 |

---

## 6. 技术栈

| 层 | 选型 | 版本 |
| --- | --- | --- |
| 语言/运行时 | Java | 21 |
| 服务框架 | Spring Boot | 3.3.5 |
| 网关 | Spring Cloud Gateway | 2023.0.3 |
| 数据库（本地） | H2（PostgreSQL 兼容模式，内存） | 2.2.x |
| 数据库（Compose） | PostgreSQL | 16 |
| 数据库迁移 | Flyway（H2 + PostgreSQL 共用迁移，RLS 单独目录） | 10.10（Boot 管理） |
| 事件总线 | 事务性 Outbox + kafka-clients（可选）/ 本地日志适配器 | Kafka 3.7 协议 |
| 前端 | Vue 3 + Vue Router + Vite | 3.5 / 4.4 / 5.4 |
| 认证 | JWT（HS256，P1）+ TOTP（RFC 6238） | jjwt 0.12.6 |
| 构建 | Maven 3.9 / npm workspaces | — |
| 容器 | Docker / Docker Compose | 可选 |

---

## 7. 配置说明

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `FL_JWT_SECRET` | 本地开发默认值 | 所有服务必须一致，生产改 KMS/HSM |
| `FL_JWT_TTL_SECONDS` | `1800` | 令牌有效期 |
| `FL_AUDIT_URI` | `http://localhost:8084` | 审计服务地址 |
| `FL_IAM_URI` / `FL_TENANT_URI` / `FL_AUTHZ_URI` / `FL_EXPENSE_URI` / `FL_HCM_URI` | 各服务本地端口 | 网关路由目标；`FL_HCM_PORT` 可单独覆盖 HCM 端口（脚本自动设置 `FL_HCM_URI`） |
| `FL_DB_HOST` / `FL_DB_USER` / `FL_DB_PASSWORD` | — | `postgres` profile 使用 |
| `FL_RLS_ENABLED` | `true`（postgres profile） | 是否启用 RLS 会话注入 |
| `FL_MFA_ENABLED` | H2 本地 `false`，postgres `true` | 管理端 TOTP 开关 |
| `FL_MFA_REQUIRED_FOR_ADMIN` | `false` | 是否强制平台管理员绑定 MFA |
| `FL_EVENTS_TRANSPORT` | `logging` | `logging` 或 `kafka` |
| `FL_KAFKA_BOOTSTRAP` | `localhost:9092` | Kafka 地址（transport=kafka 时生效） |
| `FL_RATE_LIMIT_ENABLED` | `false` | 网关按租户限流开关 |
| `FL_RATE_LIMIT_CAPACITY` / `FL_RATE_LIMIT_REFILL` | `120` / `20` | 令牌桶容量与每秒补充 |
| `VITE_API_BASE` | 空 | 前端 API 前缀，空表示同源代理 |
| `VITE_USE_MOCK` | 空 | 设为 `1` 时工作台启用本地 mock 层（演示/截图/测试用） |
| `VITE_EXPENSE_APP_URL` | `http://localhost:5175/expense-app.js` | 微应用模块地址 |
| `VITE_HCM_APP_URL` | `http://localhost:5176/hcm-app.js` | 组织人事微应用模块地址 |
| `VITE_HCM_MOCK` | 空 | 组织人事演示数据开关；工作台内嵌且已登录时默认走真实 `/api/hcm/**`，`=1` 强制演示数据 |
| `VITE_EAM_APP_URL` | `http://localhost:5178/eam-app.js` | 固定资产微应用模块地址 |
| `VITE_EAM_MOCK` | 空 | 固定资产演示数据开关；工作台内嵌且已登录时默认走真实 `/api/eam/**`，`=1` 强制演示数据 |
| `FL_HCM_PORT` | `8087` | 组织人事服务端口覆盖（8087 被占用时使用） |
| `FL_FIN_PORT` | `8088` | 财务会计服务端口覆盖 |
| `FL_EAM_PORT` | `8089` | 固定资产服务端口覆盖（8089 被占用时使用，脚本同步设置网关 `FL_EAM_URI`） |
| `FL_EXPENSE_HCM_SYNC_ENABLED` | 本地脚本 `true`，服务默认 `false` | 费用域启动时从 HCM 内部接口全量同步员工组织投影；关闭时仍支持首次访问按租户兜底同步 |
| `FL_EXPENSE_APPROVAL_AMOUNT_THRESHOLD` | `0` | 报销审批金额阈值；`0` 表示不启用，大于 0 时达到阈值的单据升级到租户管理员/HR 管理员 |
| `FL_PAY_PORT` | `8092` | 薪酬与个税服务端口覆盖（8092 被占用时使用，脚本同步设置网关 `FL_PAY_URI`） |
| `FL_PAY_HCM_URI` | `http://localhost:$HCM_PORT` | 薪酬域调用 HCM 内部接口（考勤月结口径、员工自助身份解析） |
| `FL_PAY_EVENT_SUBSCRIBERS` | 本地脚本 `http://localhost:$FIN_PORT/internal/events` | 工资审批事件投递财务会计生成工资凭证 |
| `VITE_PAY_APP_URL` | `http://localhost:5180/pay-app.js` | 薪酬与个税微应用模块地址 |
| `VITE_PAY_MOCK` | 空 | 薪酬演示数据开关；工作台内嵌且已登录默认真实 `/api/pay/**`，`=1` 强制演示数据，`?payMock=0` 强制真实 |

样例见 [config/env/.env.example](config/env/.env.example)。

---

## 8. Docker Compose

```bash
cd deploy
docker compose up --build
```

包含：PostgreSQL 16（四个独立库 + 仅建库的初始化脚本）、5 个 Java 服务、2 个网关实例、Nginx 静态站点（5173/5174/5175，内置 `/api` 反向代理）。表结构与种子数据由各服务启动时的 Flyway 迁移创建。

可选启用 Kafka（事件总线走真实 broker）：

```bash
docker compose --profile kafka up --build
# 并设置 FL_EVENTS_TRANSPORT=kafka
```

> 说明：本次交付环境未安装 Docker，`docker compose` 未实际拉起；但 `postgres` profile 已用本地 PostgreSQL 16.16 实例完成迁移、RLS 与全链路冒烟验证（见 3.1）。前端构建与 P1 工作台 UI 验证结论见 3 节与 12.2（截图见 `docs/screenshots/`）。

---

## 9. ADR 与架构缺口

### 9.1 P1 决策记录

详细版本见 `ecosystem/contracts/adr/`。

| ADR | 决策 | 原因 | 退出条件 |
| --- | --- | --- | --- |
| [P1-001](ecosystem/contracts/adr/ADR-P1-001-flyway-and-postgres-profile.md) | Flyway 统一迁移，新增 `postgres` profile，H2 与 PG 共用可移植 DDL | 消除双份 DDL，升级可审计 | 需要在线数据回填时引入迁移作业 |
| [P1-002](ecosystem/contracts/adr/ADR-P1-002-postgres-row-level-security.md) | PostgreSQL RLS + `app.tenant_id` 会话变量，FORCE RLS，fail-closed | 应用层漏条件时的越权兜底 | L1 Schema / L2 独立实例落地后降级为 L0 专属 |
| [P1-003](ecosystem/contracts/adr/ADR-P1-003-transactional-outbox.md) | 审计与领域事件走事务性 Outbox，Kafka / 本地日志适配器，消费幂等 | 不丢事件、可重放、本地不依赖 Kafka | 接入统一事件平台与 Schema Registry |
| [P1-004](ecosystem/contracts/adr/ADR-P1-004-admin-mfa-totp.md) | 管理端自研 TOTP，本地默认关闭，postgres 默认开启 | 等保双因素要求，同时不阻塞本地开发 | 接入企业 IdP 后由 IdP 承担 |
| [P1-005](ecosystem/contracts/adr/ADR-P1-005-gateway-tenant-rate-limit.md) | 网关按租户令牌桶限流，429 + `Retry-After`，默认关闭 | 防止单租户打爆平台，零外部依赖 | 接入 Redis 全局限流 |
| [P5-001](ecosystem/contracts/adr/ADR-P5-001-hcm-expense-master-data-and-approval.md) | 费用域保存 HCM 最小员工投影，组织字段服务端只读；审批直属上级优先，回退租户管理员/HR 管理员；金额阈值可配置 | HCM 为组织唯一事实源，费用域不复制全量人事档案；避免无审批人单据 | 接入统一员工主数据与统一审批引擎 |

P0 决策（Vue 3 + ESM、HS256、受信头、双网关同制品等）继续有效；P0-002（H2 不引入 Flyway）、P0-005（审计同步 HTTP）、P0-007（未启用 RLS）已由 P1-001/002/003 取代。

### 9.1.1 P1 能力矩阵与进度（截至本次集成）

| 产品单元 | 应用 ID / 入口 | 后端 | 前端 | 状态 |
| --- | --- | --- | --- | --- |
| 组织人事 | `fl-hcm` / `/apps/hcm` | `backend/domains/hcm` | `frontend/apps/hcm-app`（总览/花名册/详情） | 已交付（P3） |
| 考勤与排班 | `fl-hcm` / `/apps/hcm?tab=attendance` | `backend/domains/hcm` | `frontend/apps/hcm-app`（打卡/排班） | 已交付（P8） |
| 招聘与人才 | `fl-hcm-recruit` / `/apps/hcm?tab=recruit` | `RecruitController/RecruitService/RecruitOfferService` | 需求、管道、面试、Offer 审批、转员工 | **本次并入，真实接口联调通过** |
| 绩效与目标 | `fl-hcm-perf` / `/apps/hcm?tab=performance` | `PerfController/PerfService` | 周期、目标/OKR、自评/上级评、校准、结果 | **本次并入，真实接口联调通过** |
| 薪酬与个税 | `fl-pay` / `/apps/pay` | `backend/domains/pay` | `frontend/apps/pay-app` | 已交付（P15） |
| 应收与收入 | `fl-fin-ar` / `/apps/fin?tab=ar` | `FinPartyController/FinReceivableController` | `frontend/apps/fin-app/src/ar` | 已交付（P21），真实接口联调通过 |
| 应付与结算 | `fl-fin-ap` / `/apps/fin?tab=ap` | `FinPartyController/FinPayableController` | `frontend/apps/fin-app/src/ap` | 已交付（P21），真实接口联调通过 |
| 全面预算 | `fl-fin-budget` / `/apps/fin?tab=budget` | `FinBudgetController/FinBudgetService` | `frontend/apps/fin-app/src/budget` | **本次并入，真实接口联调通过（P23）** |
| 税务与发票 | `fl-fin-tax` / `/apps/fin?tab=tax` | `FinTaxController/FinTaxService` | `frontend/apps/fin-app/src/tax` | **本次并入，真实接口联调通过（P23）** |
| 财务会计（总账） | `fl-fin` / `/apps/fin` | `backend/domains/fin` | `frontend/apps/fin-app` | 已交付（P7），P21/P23 复用其科目/期间/凭证服务 |
| 供应链·供应商管理 | `fl-scm` / `/apps/scm?tab=supplier` | `backend/domains/scm`（`ScmSupplierService`） | `frontend/apps/scm-app`（档案/准入/绩效） | **本次并入，真实接口联调通过（P25）** |
| 供应链·采购管理 | `fl-scm` / `/apps/scm?tab=purchase` | `backend/domains/scm`（`ScmPurchaseService`） | `frontend/apps/scm-app`（请购/询价/订单/收货/退货） | **本次并入，真实接口联调通过（P25）** |
| 供应链·库存管理 | `fl-scm` / `/apps/scm?tab=inventory` | `backend/domains/scm`（`ScmInventoryService`） | `frontend/apps/scm-app`（库存/调拨/盘点/预警） | **本次并入，真实接口联调通过（P25）** |
| 客户·客户 360 | `fl-crm` / `/apps/crm?tab=account` | `backend/domains/crm`（`CrmAccountService/CrmAccount360Service`） | `frontend/apps/crm-app`（客户/联系人/标签/时间线/360） | **本次并入，真实接口联调通过（P27）** |
| 客户·线索与商机 | `fl-crm` / `/apps/crm?tab=lead` | `backend/domains/crm`（`CrmLeadService/CrmOpportunityService`） | `frontend/apps/crm-app`（线索池/转客户/商机看板） | **本次并入，真实接口联调通过（P27）** |
| 客户·报价与销售合同 | `fl-crm` / `/apps/crm?tab=quote` | `backend/domains/crm`（`CrmQuoteService/CrmContractService`） | `frontend/apps/crm-app`（报价版本/折扣审批/合同签署） | **本次并入，真实接口联调通过（P27）** |
| 客户·订单与履约 | `fl-crm` / `/apps/crm?tab=order` | `backend/domains/crm`（`CrmOrderService`） | `frontend/apps/crm-app`（订单/分配/发货/签收/退货/回款/发票） | **本次并入，真实接口联调通过（P31）** |
| 客户·会员与营销 | `fl-crm` / `/apps/crm?tab=member` | `backend/domains/crm`（`CrmMemberService/CrmCampaignService`） | `frontend/apps/crm-app`（会员/积分/等级/优惠券/客群/活动 ROI） | **本次并入，真实接口联调通过（P31）** |
| 项目·立项与计划 | `fl-pm` / `/apps/pm` | `backend/domains/pm`（`PmProjectService`） | `frontend/apps/pm-app`（台账/章程/WBS/甘特/基线） | **本次并入，真实接口联调通过（P29）** |
| 项目·执行与工时 | `fl-pm` / `/apps/pm?tab=execution` | `backend/domains/pm`（`PmExecutionService/PmTimesheetService`） | `frontend/apps/pm-app`（任务看板/工时填报与审批/问题风险/变更） | **本次并入，真实接口联调通过（P29）** |
| 项目·成本与收入 | `fl-pm` / `/apps/pm?tab=finance` | `backend/domains/pm`（`PmFinanceService`） | `frontend/apps/pm-app`（成本/收入/开票/损益） | **本次并入，真实接口联调通过（P29）** |

P1 收口口径：招聘与绩效均走真实 `/api/hcm/**`，应收应付、全面预算与税务发票均走真实 `/api/fin/**`，供应链三单元走真实 `/api/scm/**`（`VITE_SCM_MOCK=0` / `?scmMock=0`），客户域五单元走真实 `/api/crm/**`（`VITE_CRM_MOCK=0` / `?crmMock=0`），无 mock 开关；工作台应用中心订阅数由 14 → 29，应用总数由 16 → 31，`scripts/ci/smoke-test.py` 已同步断言（含 `fl-fin-ar`、`fl-fin-ap`、`fl-fin-budget`、`fl-fin-tax`、`fl-scm`、`fl-crm`、`fl-pm` 入口）。招聘→转员工会写入 `hcm_employee`、生成 `iam` 账号并把需求到岗数 +1；绩效关闭周期会写入 `perf_result` 并输出等级分布；应收应付开具/登记/付款、预算申报与税款缴纳均生成借贷平衡的总账凭证，并可在财务端凭证列表按来源 `AR_INVOICE/AR_RECEIPT/AP_INVOICE/AP_PAYMENT/TAX_SUMMARY/TAX_PAYMENT` 追溯；供应链收货确认后库存数量/移动加权成本与订单收货数回写，退货与盘点调整反向冲减并保留库存流水；客户域线索转客户同事务建档客户与资格商机，报价审批通过后转销售合同并回写 `convertedContractId`，签署后发布 `fl.crm.contract.signed.v1`，客户 360 实时聚合商机/报价/合同/发票与活动时间线；订单确认后按「分配 → 发货 → 签收 → 退货」推进并回写行级数量，回款与开票金额实时汇总；会员积分变动驱动等级升降，活动启动后按成员与指标行计算 ROI。

### 9.2 架构缺口与待办（按优先级）

| # | 缺口 | 影响 | 计划 |
| --- | --- | --- | --- |
| 1 | 服务间无 mTLS / 内部鉴权 | 内网直连可伪造 `X-FL-*` | P2，高 |
| 2 | 无数据行/列权限（`@DataScope`） | 仅角色级权限，未覆盖数据范围 | P2，高 |
| 3 | 无 OpenTelemetry 追踪与 RED 指标 | 排障依赖日志，缺少端到端 Trace | P2，中 |
| 4 | 限流为单实例内存令牌桶 | 多实例下配额不精确，无订阅级配额 | P2，中 |
| 5 | TOTP 未做重放拦截与尝试次数限流 | 同一时间窗内可重复提交 | P2，中 |
| 6 | 身份平面表（`app_user`/`role_permission`）与 Outbox 表未启用 RLS | 依赖显式 `user_id` 过滤与系统上下文 | P2，中 |
| 7 | Outbox 表无归档/清理策略 | 长期运行表膨胀 | P2，中 |
| 8 | 审计查询未分页、未做按时间范围检索 | 大数据量下管理端体验受限 | P2，中 |
| 9 | OpenAPI 未纳入 CI 校验与消费者契约测试 | 契约漂移风险 | P2，中 |
| 10 | L1 Schema / L2 独立实例与租户迁移未实现 | 大客户隔离等级无法交付 | P2 |
| 11 | 私有化 Helm/离线安装器/License 未实现 | 私有化交付形态缺失 | P2 |
| 12 | 运营端（Ops）与租户管理端未拆分 | 管理端角色粒度不足 | P2 |
| 13 | 统一待办/消息/搜索仍由前端 mock 层提供 | 工作台聚合能力未接真实中台 | P1 前端与契约已交付，待中台待办/消息服务接入；统一搜索未开始 |
| 14 | 前端应用清单未服务端化 | 应用订阅与权限驱动菜单未打通 | P1 已由 `workbench.yaml` 定义清单与订阅接口，待服务端实现 |
| 15 | 员工投影为最终一致，RLS 下不做跨租户启动全量同步 | HCM 事件延迟或未投递时，首次访问按租户兜底同步；极端情况下短暂显示无档案 | P5 已本地验证；生产需接入统一事件平台并监控消费延迟 |
| 16 | 绩效周期暂无「新建周期」界面（后端 `POST /performance/cycles` 已具备） | 只能使用种子周期，无法在 UI 完成周期创建 | P1 补齐周期创建/范围选择表单 |
| 17 | 面试同候选人同轮次重复提交返回 500 而非 409 | 契约文档约定冲突返回 409，前端只能提示服务内部错误 | P1 将 `DuplicateKeyException` 映射为 409，并加重复轮次校验 |
| 18 | 招聘「已淘汰」候选人在管道看板无独立列 | 拒绝后仅能在需求详情/接口查看，看板筛选体验不完整 | P1 增加终态列或候选池视图 |
| 19 | 应收/应付看板与客户/供应商余额由前端按分页接口聚合（100/页，最多 500 条） | 大数据量下看板首次加载请求数增加，超出上限的明细不计入 KPI | P2 增加服务端聚合端点（`/ar/dashboard`、`/ap/dashboard`）与余额物化视图 |
| 20 | 发票行项目未建模（契约仅到金额/税额层） | 同一发票多行商品/服务无法逐行维护与打印 | P2 增加 `ar_invoice_line`/`ap_invoice_line` 与行级税额 |
| 21 | 催收跟进状态、承诺回款日期未建模 | 真实模式催收清单只区分待跟进/升级，承诺回款日期写入催收备注 | P2 增加 `fin_ar_dunning` 跟进状态与承诺日期字段 |
| 22 | 应收应付不做外币折算 | 单据与凭证按原币入账，无汇兑损益 | P2 接入币种/汇率后补汇兑损益结转 |
| 23 | 发票作废/红冲、账龄导出、发票打印未实现 | 错误开票需线下处理；账龄无法导出报表 | P2 增加红冲凭证与导出接口 |
| 24 | 往来单位“等级/行业/类别/开户行”以 `remark` JSON 透传 | 无法按等级/行业做服务端筛选与统计 | CRM/SCM 主数据接管后按编码迁移为正式字段 |
| 25 | 契约无「预算驳回」端点（仅 `submit/approve/lock`） | 审批只能通过，驳回需求需线下沟通；前端真实模式隐藏驳回入口 | P2 增加 `POST /budget/budgets/{id}/reject`（SUBMITTED → DRAFT/REJECTED）与驳回原因留痕 |
| 26 | 契约无预算看板/预算检查清单聚合端点（只有 `POST /budget/check` 单次检查） | 看板与检查结果由前端按版本与差异报告聚合，规则与后端 `levelOf` 口径一致但不在服务端留痕 | P2 增加 `/budget/dashboard` 与按版本返回检查项 |
| 27 | 契约无税率修改（PUT）接口 | 真实模式只能新增税码，误录税率需新增税码替代 | P2 增加 `PUT /tax/rates/{id}` 并保留生效日期版本 |
| 28 | 发票状态与查验结果分属两个字段（`status` REGISTERED/VOID、`verificationStatus` PENDING/VERIFIED/FAILED） | 界面以查验结果为主状态展示，登记即入账，无独立「入账」动作 | 与应收应付发票状态机统一后再合并展示口径 |
| 29 | 企业所得税预缴只有 `citBase/citRate/citAmount`，无营业收入/成本口径 | 所得税页「营业收入/利润总额」以预缴基数展示，收入成本为 0 | P2 接入利润表累计数或申报表接口 |
| 30 | 预算看板/差异页按版本逐次拉取差异报告（模型数 × 1 次请求） | 模型较多时首次加载请求数线性增加 | P2 增加服务端聚合与缓存 |
| 31 | 契约没有新建会计期间接口（仅列表/关账/反关账），缴款凭证按缴款单登记日期取期间 | 演示账套只启用 2026 年期间，跨年缴款需先补期间；本次已把演示缴款日期修正到 2026-12-31 | P2 增加期间批量生成（按年初始化）并把缴款日期纳入确认请求 |
| 32 | 项目域契约无「项目预算更新/删除」接口，仅按科目新增 | 已存在的预算科目再次保存返回 409，界面保持原值，预算调整需走变更请求 | P1 增加 `PUT /projects/{id}/budgets/{category}` 与科目删除 |
| 33 | 项目域契约无「开票收款登记」与「开票计划更新」接口（仅 `/issue`） | 真实模式「确认收款」不可用，收款需在财务应收模块登记；开票计划名称/金额创建后不可改 | P1 增加 `POST /invoice-plans/{id}/receipt` 与 `PUT /invoice-plans/{id}` |
| 34 | 项目域契约无项目级聚合字段（进度、任务数、健康度、成本/收入汇总、月度成本） | 项目台账进度按任务均值计算、健康度固定绿色、列表成本/毛利列为 0，月度趋势空态 | P2 增加 `/projects/{id}/summary` 聚合端点与项目健康度规则 |
| 35 | 项目域契约无资源计划更新接口，且视图无「新增资源行」入口 | 真实模式资源计划只可读；本次仅让「保存资源计划」提交未落库行，避免重复写入 | P1 增加资源行编辑表单与 `PUT /resources/{id}` |
| 36 | 任务契约无「待验收（REVIEW）」状态，工时契约无「工时类型」字段 | 看板「待验收」推进折叠为已完成；工时类型不落库（说明写入 `workContent`） | 与产品确认后扩展任务状态机与工时类型枚举 |

---

## 10. 安全说明（本地演示）

- 默认 JWT 密钥、演示口令仅用于本地；**禁止直接部署到公网**。
- 管理端已做客户端与角色双重限制；`postgres` profile 默认开启 MFA 与 RLS，H2 本地为便于联调默认关闭 MFA/RLS。
- 审计与领域事件先写本地 Outbox 再可靠投递，失败重试并保留 `DEAD` 记录；审计端按事件 id 幂等。
- 网关可按租户限流（默认关闭）；尚未启用 TLS、WAF、服务间 mTLS、全局 Redis 限流。
- 生产落地需按 `docs/architecture/03-等保三级安全体系.md` 完成整改与测评。

---

## 11. 与架构规划文档的关系

`docs/architecture/` 收录了业务域命名定稿后的架构基线 v1.1（总览、三层架构、多租户与部署、等保、性能、数据与事件、路线图），本工程不修改其结论；实现中的临时偏差均在第 9 节以 ADR 与缺口形式登记。

---

## 12. 验证截图

### 12.1 P0 主链

| 登录 | 选择租户 |
| --- | --- |
| ![登录](docs/screenshots/01-login.png) | ![选择租户](docs/screenshots/02-tenant-select.png) |

| 统一工作台（P0） | 费用微应用 |
| --- | --- |
| ![工作台](docs/screenshots/03-workbench.png) | ![费用应用](docs/screenshots/04-expense-app.png) |

| 提交成功 | 管理端审计 |
| --- | --- |
| ![提交](docs/screenshots/05-expense-submitted.png) | ![管理端](docs/screenshots/07-admin-dashboard.png) |

### 12.2 P1 统一工作台（mock 数据）

| 工作台首页 | 统一待办中心 |
| --- | --- |
| ![工作台首页](docs/screenshots/08-workbench-home.png) | ![待办中心](docs/screenshots/09-todo-center.png) |

| 待办详情抽屉 | 通过待办 |
| --- | --- |
| ![待办详情](docs/screenshots/10-todo-drawer.png) | ![通过待办](docs/screenshots/11-todo-approved.png) |

| 消息中心 | 消息空态 |
| --- | --- |
| ![消息中心](docs/screenshots/12-message-center.png) | ![消息空态](docs/screenshots/13-message-empty.png) |

| 应用中心 | 移动端响应式 |
| --- | --- |
| ![应用中心](docs/screenshots/14-app-center.png) | ![移动端](docs/screenshots/15-workbench-mobile.png) |

### 12.3 P3 组织人事（真实接口 `/api/hcm/**`）

| 组织架构与编制 | 员工花名册 |
| --- | --- |
| ![组织架构](docs/screenshots/17-hcm-org-tree.png) | ![花名册](docs/screenshots/18-hcm-roster.png) |

| 员工档案与时间线 | 入职办理 |
| --- | --- |
| ![员工档案](docs/screenshots/19-hcm-employee-detail.png) | ![入职](docs/screenshots/20-hcm-onboard-form.png) |

| 调岗确认 | 离职办理结果 |
| --- | --- |
| ![调岗](docs/screenshots/21-hcm-transfer-confirm.png) | ![离职](docs/screenshots/22-hcm-offboard-success.png) |

| 通讯录（移动端） | 应用中心入口 |
| --- | --- |
| ![通讯录移动端](docs/screenshots/23-hcm-directory-mobile.png) | ![应用中心](docs/screenshots/16-hcm-app-center.png) |

### 12.4 组织人事联调已知差异

| # | 差异 | 说明 / 处理 |
| --- | --- | --- |
| 1 | 状态枚举 | 契约用 `PROBATION/ACTIVE/LEFT`，前端标签用 `OFFBOARDED`；`frontend/apps/hcm-app/src/backend.js` 做双向映射，`PENDING_ONBOARD` 后端无对应状态，筛选回落为全部 |
| 2 | 通讯录接口 | 前端原用 `/api/hcm/employees` 复用花名册；已改为契约中的 `/api/hcm/directory`（`size` 上限 100），条目字段 `mobile → phone`、`employeeId → id` 由适配层转换 |
| 3 | 字段命名与 `{data}` 包装 | 后端统一 `{code,message,requestId,data}`；前端 `unwrap()` 取 `data`；员工出参为嵌套 `department/position/manager`，前端视图需要扁平 `departmentName/positionName/managerName`，由适配层摊平 |
| 4 | 入参字段 | 前端表单用 `phone/toDepartmentId/comment/result` 等展示字段，适配层翻译为契约 `mobile/departmentId/positionId/remark`；入职工号契约必填，前端默认生成可编辑 |
| 5 | 岗位职级 | `headcount` 契约未暴露 `jobLevel`，组织树岗位表的「职级」列为空，不影响编制口径 |
| 6 | 组织写操作 | 部门新建/编辑仅落 `code/name/parentId`，负责人、编制、办公地点无对应契约字段（编制走 `/headcount`），前端表单多余字段被忽略 |
| 7 | 事件 topic | `fl.hcm.employee.onboarded/changed/offboarded.v1`、`fl.hcm.org.changed.v1` 与既有 `fl.expense.report.submitted.v1` 命名风格一致，消费方按 `topic` 订阅，无差异 |

### 12.5 P8 考勤与排班（真实接口 `/api/hcm/attendance/**`）

| 考勤首页打卡 | 我的考勤月历 |
| --- | --- |
| ![考勤首页](docs/screenshots/32-hcm-att-home.png) | ![我的考勤](docs/screenshots/33-hcm-att-mine-calendar.png) |

| 请假/加班申请 | 异常申诉 |
| --- | --- |
| ![申请](docs/screenshots/34-hcm-att-request-form.png) | ![异常申诉](docs/screenshots/35-hcm-att-exceptions.png) |

| 团队考勤与待审批 | 班次与排班管理 |
| --- | --- |
| ![团队考勤](docs/screenshots/36-hcm-att-team.png) | ![班次管理](docs/screenshots/37-hcm-att-admin-shifts.png) |

| 月度汇总与月结 | 移动端考勤首页 |
| --- | --- |
| ![月度汇总](docs/screenshots/38-hcm-att-admin-summary.png) | ![移动端](docs/screenshots/39-hcm-att-mobile-home.png) |

### 12.6 P9 固定资产（真实接口 `/api/eam/**`，无 mock）

| 工作台首页 | 固定资产微应用总览（真实接口） |
| --- | --- |
| ![工作台](docs/screenshots/e2e-01-workbench.png) | ![资产总览](docs/screenshots/e2e-02-eam-overview.png) |

| 购置登记成功（在库） | 领用后（在用 + 时间线） |
| --- | --- |
| ![购置登记](docs/screenshots/e2e-03-purchase.png) | ![领用](docs/screenshots/e2e-04-issued.png) |

| 折旧试算（含新资产） | 计提批次明细 |
| --- | --- |
| ![折旧试算](docs/screenshots/e2e-05-dep-preview.png) | ![批次明细](docs/screenshots/e2e-06-dep-batch.png) |

| 财务凭证列表（EAM 自动凭证） | 折旧凭证借贷 |
| --- | --- |
| ![凭证列表](docs/screenshots/e2e-07-fin-vouchers.png) | ![折旧凭证](docs/screenshots/e2e-08-fin-voucher.png) |

| 盘点任务（研发中心计划） | 盘点结果录入 |
| --- | --- |
| ![盘点任务](docs/screenshots/e2e-09-inventory.png) | ![盘点结果](docs/screenshots/e2e-10-inventory-checked.png) |

| 盘亏核销 | 计划结束 |
| --- | --- |
| ![差异处理](docs/screenshots/e2e-11-inventory-difference.png) | ![结束盘点](docs/screenshots/e2e-12-inventory-closed.png) |

| 盘亏待处置资产 | 报废处置后（已处置） |
| --- | --- |
| ![盘亏资产](docs/screenshots/e2e-13-lost.png) | ![已处置](docs/screenshots/e2e-14-disposed.png) |

| 全链路完成后的总览（21 项在册、已处置 1、本月折旧已计提） | 资产卡片（真实数据） |
| --- | --- |
| ![总览](docs/screenshots/e2e-15-overview-after.png) | ![资产卡片](docs/screenshots/42-eam-asset-detail.png) |

### 12.7 P15 薪酬与个税（真实接口 `/api/pay/**`）

| 薪酬看板（真实数据） | 员工薪资档案 |
| --- | --- |
| ![薪酬看板](docs/screenshots/56-pay-dashboard.png) | ![薪资档案](docs/screenshots/57-pay-salary-profiles.png) |

| 薪资项目与社保配置 | 算薪向导 |
| --- | --- |
| ![薪酬配置](docs/screenshots/58-pay-payroll-config.png) | ![算薪向导](docs/screenshots/59-pay-payroll-wizard.png) |

| 工资表 | 工资条 |
| --- | --- |
| ![工资表](docs/screenshots/60-pay-payroll-table.png) | ![工资条](docs/screenshots/61-pay-payslip.png) |

| 个税明细 | 银行代发 |
| --- | --- |
| ![个税明细](docs/screenshots/62-pay-tax-detail.png) | ![银行代发](docs/screenshots/63-pay-bank-payment.png) |

### 12.8 P17 招聘与绩效（真实接口 `/api/hcm/recruit/**`、`/api/hcm/performance/**`）

招聘全流程：HR 登录 → 工作台 → 应用中心「招聘与人才」→ 新建需求并开启 → 候选人管道流转 → 面试安排与反馈 → Offer 审批/接受 → 转员工 → 组织人事花名册与 IAM 账号核对。

| 新建需求并开启 | 面试安排与反馈 |
| --- | --- |
| ![新建需求](docs/screenshots/80-live-recruit-requisition.jpg) | ![面试反馈](docs/screenshots/81-live-interview-feedback.jpg) |

| Offer 接受后转员工 | 花名册新增员工与 IAM |
| --- | --- |
| ![转员工](docs/screenshots/82-live-convert-employee.jpg) | ![员工详情](docs/screenshots/21-hcm-transfer-confirm.png) |

绩效全流程：进入周期 → 目标与 OKR → 员工自评（zhengshuang）→ 上级评价（hrmanager）→ 校准 → 关闭并生成结果。

| 目标与 OKR | 周期关闭与结果分布 |
| --- | --- |
| ![绩效目标](docs/screenshots/83-live-perf-goals.jpg) | ![绩效结果](docs/screenshots/84-live-perf-results.jpg) |

> 上述 80-84 为本次集成分支的真实接口联调截图（无「演示数据」标记）；73-79 为前端交付自带界面截图。


### 12.9 P21 应收与收入 / 应付与结算（真实接口 `/api/fin/**`，无 mock）

界面预览（P20 前端交付自带截图，真实模式共用同一套组件）：

| 应收看板 | 销售发票列表 |
| --- | --- |
| ![应收看板](docs/screenshots/85-fin-ar-dashboard.png) | ![销售发票](docs/screenshots/86-fin-ar-invoices.png) |

| 收款与核销 | 应付看板 |
| --- | --- |
| ![收款核销](docs/screenshots/88-fin-ar-receipts.png) | ![应付看板](docs/screenshots/89-fin-ap-dashboard.png) |

真实模式联调（`caiwu` 登录，tnt_demo，工作台嵌入且已登录 → 默认走真实接口；口令见 `.run/local-credentials.env`）：

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 应收 | 财务登录 → 工作台 → 应用中心「应收与收入」→ 新建销售发票（含税 11,300 / 13%）→ 确认开票 | 发票 `AR-202612-000X` 由草稿转 `ISSUED`，收入确认并生成凭证 `记-202612-000X`（借 1122 / 贷 6001、2221） |
| 应收 | 登记收款 5,000 并核销到该发票 | 生成收款凭证（借 1002 / 贷 1122），发票已收 5,000、未收 6,300，状态 `PARTIALLY_RECEIVED`，收款单 `ALLOCATED` |
| 应收 | 账龄与信用额度 | `/ar/aging` 五档返回且该客户敞口计入「未到期」；客户额度占用与看板信用预警随未收金额变化 |
| 应收 | 财务端凭证 | 财务会计「凭证」列表可见来源 `AR_INVOICE`、`AR_RECEIPT` 的两张凭证，借贷平衡 |
| 应付 | 应用中心「应付与结算」→ 新建采购发票（含税 22,600 / 13%）→ 登记入账 | 发票 `AP-202612-000X` 转 `REGISTERED` 并生成凭证（借费用类 + 借 2221 / 贷 2202） |
| 应付 | 登记付款 10,000 并核销 | 生成付款凭证（借 2202 / 贷 1002），发票已付 10,000、未付 12,600，状态 `PARTIALLY_PAID` |
| 应付 | 账龄与凭证 | `/ap/aging` 五档返回；财务端可见来源 `AP_INVOICE`、`AP_PAYMENT` 凭证 |

### 12.10 P23 全面预算 / 税务与发票（真实接口 `/api/fin/**`，联调时切至「真实接口」模式）

界面预览（本次联调实拍，工作台嵌入已登录 `tnt_demo`，右侧「真实接口」模式）：

| 预算模型与版本（V2 草稿） | 提交审批后的版本状态 |
| --- | --- |
| ![预算版本](docs/screenshots/p23-budget-versions.jpg) | ![预算提交](docs/screenshots/p23-budget-submitted.jpg) |

| 预算检查结果（5 项规则） | 增值税汇总已申报（计提凭证） |
| --- | --- |
| ![预算检查](docs/screenshots/p23-budget-checks.jpg) | ![增值税申报](docs/screenshots/p23-tax-vat-filed.jpg) |

| 税款缴纳（已缴纳 + 凭证） | 税务台账（计提 / 缴纳 / 余额） |
| --- | --- |
| ![税款缴纳](docs/screenshots/p23-tax-payment.jpg) | ![税务台账](docs/screenshots/p23-tax-ledger.jpg) |

真实模式联调（PostgreSQL `postgres` profile，`max_connections=600`，8087/8088 被占用改用 18087/18088；浏览器 `http://localhost:5173` 工作台 → 应用中心）：

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 预算 | `caiwu` 登录 → 应用中心「全面预算」→ 模型与版本 → 查看版本 → 新建草稿版本 | `POST /api/fin/budget/budgets` 复用 `BG-2026-001`，版本号自动 +1，V2 为 `DRAFT`（编制中），V1 仍为当前执行版本 |
| 预算 | V2 版本编制：把首条办公费（660204 / dept_demo_rd / 2026-01）预算改为 21,000 → 保存编制 → 提交审批 | `PUT /budget/budgets/{id}` 回写 48 条预算项（科目 + 四维 + 期间 + 金额），`POST .../submit` 后 V2 转 `SUBMITTED`（待审批），编辑与提交按钮禁用 |
| 预算 | `caiwuzhuguan` 登录 → 同一版本 → 审批通过 → 锁定 | `POST .../approve` 转 `APPROVED` 并发布 `fl.fin.budget.approved.v1`；`POST .../lock` 转 `LOCKED`，编制数据不可改 |
| 预算 | `caiwu` → 差异与预警 → 登记执行数（实际 20,000） | `POST .../executions` 写入 `ACTUAL`，该预算项使用率 95%，差异页出现「接近上限」预警（≥90%），总执行率 3.0%、可用预算 641,000 |
| 预算 | 预算检查结果 | 5 项检查全部通过：总额 661,000、零预算 0 条、执行率 3.00%、维度完整、编制说明已填写 |
| 税务 | `caiwu` → 应用中心「税务与发票」→ 发票池 → 对 `SX-202612-0008` 点查验 | `POST /tax/invoices/{id}/verify` 返回 `VERIFIED`，待查验由 7 降为 6，行内状态变「已查验」，无独立入账动作 |
| 税务 | 增值税汇总 → 纳税申报 | `POST /tax/summaries/{id}/file`：`CALCULATED → FILED`，生成计提凭证 `记-202612-0005`（借 6403/6801，贷 2221），台账出现贷方 30,960 / 3,715.20 / 50,000 |
| 税务 | 税款缴纳 → 对 `TAX-202612-0001` 确认缴纳 | `POST /tax/payments/{id}/confirm`：`DRAFT → CONFIRMED`，生成缴纳凭证 `记-202612-0006`（借 2221 / 贷 1002），台账出现借方 30,960，汇总转 `PARTIALLY_PAID` |
| 税务 | 税务台账 | 4 条记录、借方 30,960、贷方 84,675.20、期末余额 0.00；申报与缴款均可按凭证号追溯 |

联调中发现并修复的两处真实缺陷（均属契约/前端映射，不改后端业务规则）：

1. 版本编制保存时只回传 `id/templateId/budget/memo`，真实接口要求 `accountCode + 维度 + periodNo`，导致保存与提交报「预算科目不能为空」。已在 `BudgetPreparation.buildPayload` 补齐字段。
2. 税务台账默认税种 `ALL` 被原样透传给 `/tax/ledger`，后端按枚举校验返回 422「税种取值非法：ALL」。已在 `createApi.taxLedger` 过滤 `ALL`。
3. 演示缴款单日期 `2027-01-10` 超出演示账套启用的 2026 年期间，缴纳确认时无法解析凭证期间；已修正种子为 `2026-12-31`（详见 3.10 与 9.2 第 31 条）。

### 12.11 P27 客户域三单元（真实接口 `/api/crm/**`，无 mock）

界面预览（本次联调实拍，工作台嵌入已登录 `tnt_demo`，右侧「真实接口」模式）：

| 线索池（新建 → 转客户） | 商机看板（阶段推进与赢单） |
| --- | --- |
| ![线索池](docs/screenshots/crm-lead-pool.png) | ![商机看板](docs/screenshots/crm-opportunity-board.png) |

| 报价详情（V3 · 15% 折扣 · 审批通过） | 销售合同（已签署） |
| --- | --- |
| ![报价详情](docs/screenshots/crm-quote-detail.png) | ![合同详情](docs/screenshots/crm-contract-detail.png) |

| 客户 360 聚合（商机 / 报价 / 合同 / 发票） | 客户列表与标签 |
| --- | --- |
| ![客户 360](docs/screenshots/crm-account-360.png) | ![客户列表](docs/screenshots/crm-account-list.png) |

真实模式联调（H2 本地实例，8087/8088 被占用改用 18087/18088；浏览器 `http://localhost:5173` 工作台 → 应用中心「丰麟云客户」）：

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 线索 | `/apps/crm?tab=lead` → 新建线索（云海智能 / 陈联调 / 行业展会） | `POST /api/crm/leads` 返回 `LEAD-2026-0006`，列表状态「新线索」，来源「行业展会」 |
| 转客户 | 行内「转客户」→ 客户名称改为「P27联调 · 云海智能科技有限公司」→ 确认 | `POST /leads/{id}/convert` 同事务生成 `ACC-2026-0006` 与资格阶段商机 `OPP-2026-0006`，线索转「已转客户」 |
| 商机 | 商机看板 → 推进至方案报价 → 推进至商务谈判 → 详情赢单（方案匹配度） | `POST /opportunities/{id}/advance` 两次，阶段 `QUALIFICATION→SOLUTION→NEGOTIATION`；`POST .../win` 后阶段「赢单」、赢率 100% |
| 报价 | `/apps/crm?tab=quote` → 新建报价（2 × ¥120,000，行折扣 15%）→ 详情「新建版本」V2/V3 → 提交审批 → 审批通过 | `POST /quotes` 总额 ¥204,000、折扣 15%；`POST /quotes/{id}/versions` 生成 V2/V3；`POST .../submit` 转 PENDING；`POST .../approve` 转 APPROVED，审批人 `u_tadmin`，审批意见回写 |
| 合同 | 报价详情「转销售合同」→ 销售合同列表 → 详情「提交签署流程」→「确认签署」 | `POST /quotes/{id}/convert` 生成 `CT-2026-0005`（DRAFT，金额 ¥204,000）；`POST .../submit` 转 PENDING；`POST .../sign` 转 SIGNED，签署时间与我方签署人 `u_tadmin` 回写，报价置「已转合同」 |
| 客户 360 | `/apps/crm?tab=account` → 客户列表「360 视图」→ 记录活动（会议沟通/电话沟通） | `/accounts/{id}/360` 聚合商机 1、报价 1（¥204,000）、合同 1（¥204,000）、发票 0；活动时间线 2 条，全局活动时间线按客户聚合 6 条且倒序一致 |

联调中修复的真实缺陷（均为契约/前端适配或后端可选字段，不改变业务状态机）：

1. 请求体字段为 snake_case，后端 Jackson 静默忽略，负责人/联系人/预计成交日期/报价行全部丢失 → 适配层统一 camelCase。
2. 报价审批按钮 `decision=APPROVE/REJECT` 被适配层按 `APPROVED` 比较，导致「审批通过」实际调用 `/reject` → 修正判定。
3. 商机推进提交视图阶段 `PROPOSAL`，后端仅接受 `SOLUTION` → 补阶段映射。
4. 活动类型下拉含 `OPPORTUNITY/QUOTE/CONTRACT`，后端仅接受 `CALL/VISIT/EMAIL/MEETING/NOTE` → 表单与筛选收敛。
5. `AccountRequest/LeadRequest.scale` 契约可选但后端按必填校验，导致不填企业规模无法建档 → 新增 `optionalEnumValue`。

### 12.12 P29 项目域三单元（真实接口 `/api/pm/**`，无 mock）

界面预览（本次联调实拍，工作台嵌入已登录 `tnt_demo`，右上角为「真实接口」模式）：

| 项目台账（新建 → 提交 → 审批通过） | WBS 与任务树（三个任务节点） |
| --- | --- |
| ![项目台账](docs/screenshots/pm-real-project-list.png) | ![WBS](docs/screenshots/pm-real-wbs.png) |

| 工时填报与审批（已审批，人工成本 1,600 元） | 收入确认（里程碑 400,000 元） |
| --- | --- |
| ![工时](docs/screenshots/pm-real-timesheet.png) | ![收入确认](docs/screenshots/pm-real-revenue.png) |

| 开票计划（已开票） | 项目损益（毛利率 94.6%） |
| --- | --- |
| ![开票计划](docs/screenshots/pm-real-billing.png) | ![项目损益](docs/screenshots/pm-real-profit.png) |

真实模式联调（PostgreSQL `postgres` profile，8087/8088 被占用改用 18087/18088；浏览器 `http://localhost:5173` → 租户管理员 → `/apps/pm`）：

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 立项 | `/apps/pm?tab=project` → 新建项目（合同 80 万 / 预算 56 万 / 默认 200 元每小时） | `POST /api/pm/projects` 返回 `PRJ-2026-00xx`、状态 DRAFT；项目类型 `实施交付` 映射契约 `CUSTOMER` |
| 章程 | 详情 → 项目章程 → 填目标/范围/四项交付物/验收标准 → 保存章程 | `PUT /projects/{id}/charter` 200，交付物清单按行拼接为契约文本字段，版本递增 |
| 审批 | 台账「提交」→ 状态待立项审批 → 「审批」填意见 → 通过审批 | `POST .../submit` → PENDING；`POST .../approve` → APPROVED，审批人与意见回写 |
| 里程碑 | 详情 → 里程碑与甘特 → 新增「一期上线验收」（2027-03-31 / 权重 50%） | `POST .../milestones` 200，权重按 0.5 落库；后续「达成」调 `POST .../milestones/{id}/reach` |
| WBS | WBS 与任务树 → 新增三个任务（预估 160/240/120 小时） | `POST .../tasks` ×3，任务编号 `task_*`，任务树与甘特按计划周期渲染 |
| 基线 | 基线与资源预算 → 四科目预算 → 保存预算 → 冻结新基线 → 基线「审批」 | `POST .../budgets` ×4（LABOR 30 万/EXPENSE 8 万/PURCHASE 12 万/OTHER 6 万）；`POST .../baselines` 生成 V1.0；`POST /baselines/{id}/approve` 后置「当前基线」 |
| 任务推进 | 执行与工时 → 任务看板 → 「推进」两次 | `POST /tasks/{id}/status` 两次：`TODO→IN_PROGRESS→DONE`，看板列随状态迁移 |
| 工时 | 工时填报与审批 → 填报 8 小时 → 提交 → 通过 | `POST /timesheets`（周工时单 + entries）→ `submit` → `approve`，人工成本 8×200=1,600 元，任务实际工时回写 |
| 成本 | 成本与收入 → 成本归集 → 登记差旅费 20,000 元 | `POST .../costs` 200，与工时归集的人工成本合并为成本合计 ¥2.16 万 |
| 收入 | 里程碑达成后 → 收入确认（里程碑方式 400,000 元） | `POST .../revenues` 200，确认率 50%，损益「已确认收入 ¥40.00 万」 |
| 开票 | 开票计划 → 新增节点（400,000 元）→ 开票 | `POST .../invoice-plans` 200；`POST /invoice-plans/{id}/issue` 生成 `INV-<日期>-<序号>`，状态 PLANNED→INVOICED |
| 损益 | 项目损益 | 已确认收入 ¥40.00 万、成本合计 ¥2.16 万（人工 0.16 + 费用 2.00）、项目毛利 ¥37.84 万、毛利率 94.6%、预算执行 3.9% |

联调中修复的真实缺陷（均为契约/前端适配，不改变后端状态机）：

1. 请求体沿用视图字段（`type/startDate/endDate/customer`），后端 Jackson 静默丢字段 → 适配层统一 `projectType/plannedStart/plannedEnd/customerName`。
2. 项目详情只返回主档，任务/里程碑/基线/资源/预算各有独立接口 → 详情按 6 个子资源并行聚合，否则 WBS、甘特、基线页全空。
3. 任务编辑统一走 `PUT /tasks/{id}`（`name` 必填）且状态由进度推导，看板推进全部 400 → 带 `name` 走 PUT、状态与进度走 `POST /tasks/{id}/status`。
4. 工时按单条提交 `{date,hours}`，契约要求周口径 `{weekStart,entries[]}` 且单条 0.5-24 小时 → 适配层换算周一并包装 entries。
5. 变更请求路径 `/changes` 与「创建即待审批」假设不符：契约是 `/change-requests`，创建为 DRAFT 需再 `submit` → 路径与两步动作对齐。
6. 问题状态更新走 `PUT /issues/{id}`，契约只有 `POST /issues/{id}/status` → 改走状态接口并映射 `TRACKING→IN_PROGRESS`。
7. 开票计划路径 `/billing-plans`、开票 `PUT` 与契约 `/invoice-plans` + `/issue` 不符 → 路径与动作对齐，发票号前端生成。
8. 前端读权限点 `pm:task:read`/`pm:cost:read`/`pm:revenue:read` 在 IAM 未下发，任务、成本、收入三个模块对所有人隐藏 → 增加别名回落到 `pm:project:read`。


### 12.13 P31 客户域订单与履约 / 会员与营销（真实接口 `/api/crm/**`，无 mock）

界面预览（本次联调实拍，工作台嵌入已登录 `tnt_demo`，右上角为「真实接口」模式）：

| 订单详情（报价转入 → 确认 → 分配 → 发货 → 签收 → 退货 → 回款 → 发票） | 履约明细（发货单 / 退货记录 / 关联发票） |
| --- | --- |
| ![订单详情](docs/screenshots/crm-real-order-detail.png) | ![履约明细](docs/screenshots/crm-real-order-fulfillment.png) |

| 会员详情（积分 +6,000 → 青铜升黄金，积分台账） | 营销活动 ROI（收入 86,000 / 成本 20,000 / ROI 330%） |
| --- | --- |
| ![会员详情](docs/screenshots/crm-real-member-points.png) | ![活动 ROI](docs/screenshots/crm-real-campaign-roi.png) |

真实模式联调（PostgreSQL `postgres` profile，8087/8088 被占用改用 18087/18088；浏览器 `http://localhost:5173` → 租户管理员 → `/apps/crm`）：

| 链路 | 操作 | 真实结果 |
| --- | --- | --- |
| 订单转入 | `/apps/crm?tab=order` → 从报价 / 合同转入 → 选「星海电子智能仓储报价（终版）」→ 生成销售订单 | `POST /api/crm/orders`（带 `quoteId`）返回 `SO-2026-0008`，来源 `QUOTE`、状态 `DRAFT`，行项目与金额按报价带出（¥400,000） |
| 确认与分配 | 详情「确认订单」→「分配库存」 | `POST .../confirm` → `CONFIRMED`；`POST .../allocate`（`WH-MAIN` 主仓）整单分配，行 `allocatedQuantity` 回写，状态 `ALLOCATED` |
| 发货与签收 | 「登记发货」承运商 顺丰速运 + 运单号 `SF20261218001` → 「确认签收」 | `POST .../ship` 生成 `SHP-2026-0003`（状态 SHIPPED）；`POST .../receive`（`receiverName`）后订单 `RECEIVED`，发货单 `RECEIVED` |
| 退货 | 「发起退货」数量 1 + 原因「客户验收范围调整」 | `POST .../returns`（`shipmentId` + 行明细）生成 `RTN-2026-0002`，退货金额 ¥15,000，行 `returnedQuantity` 回写 |
| 回款 | 「登记回款」金额 368,000 / 日期 2026-12-18 / 银行转账 | `POST .../payments` 200，订单回款状态 `PAID`，已回款 ¥368,000、待回款 ¥0.00 |
| 发票关联 | 「关联发票」发票号 `INV-2026-INT-0001` / 开票日期 / 金额 368,000 | `POST .../invoices` 200，已开票金额 ¥368,000、状态「已开票」，退货与发票在履约区并列可查 |
| 会员建档 | `/apps/crm?tab=member` → 新建会员「联调会员·周衡」/ 13900001234 | `POST /api/crm/members` 返回 `MB-2026-0005`，初始等级 `BRONZE`、状态 `ACTIVE`、积分 0 |
| 积分与等级 | 详情「调整积分」类型 获得 / 数量 6,000 / 单号 `INT-EARN-0001` | `POST .../points` 200，台账 +6,000（余额 6,000），累计积分跨 5,000 阈值 → 等级自动升为「黄金会员」 |
| 优惠券 | 「优惠券」→ 新建券码 `INT50`、面额 50、门槛 500 | `POST /api/crm/coupons` 200，状态 `UNUSED`，券列表与汇总（未使用/已使用/已过期）同步 |
| 活动启动 | 「营销活动」→ 新建活动（预算 80,000）→ 详情「启动活动」 | `POST /api/crm/campaigns` 生成 `MC-2026-0004`（`DRAFT`）；`POST .../launch` → `LAUNCHED`，列表状态「进行中」 |
| 活动成员 | 详情「加入活动」选择「联调会员·周衡」 | `POST .../members` 200，成员状态 `JOINED`，活动覆盖会员 1 人 |
| 活动 ROI | 「ROI 指标登记」成本 20,000 / 收入 86,000 / 曝光 12,000 / 点击 2,600 / 线索 180 / 转化 36 → 记录指标 | `POST .../metrics` 200；`GET .../roi` 返回成本 ¥20,000、收入 ¥86,000、ROI 330%、会员转化率 36.0%、剩余预算 ¥60,000，看板即时刷新 |

联调中修复的真实缺陷（均为契约/前端适配，不改变后端状态机）：

1. 「从报价/合同转入」调用契约不存在的 `/orders/from-quote`、`/orders/from-contract` → 统一 `POST /orders` 并带 `quoteId`/`contractId`，否则 404。
2. 订单状态枚举与后端不一致（`PENDING_CONFIRM/PARTIALLY_SHIPPED/COMPLETED/RETURNED`）→ 全部对齐 `DRAFT/CONFIRMED/ALLOCATED/SHIPPED/RECEIVED/CLOSED/CANCELLED`，并按新状态机重排按钮可见性。
3. 缺少「分配」环节，直接发货必然 409（仅 `ALLOCATED` 可发货）→ 补 `POST /allocate` 入口与状态判定。
4. 签收请求体 `{receiver}` 被后端忽略 → 改 `receiverName`，收货人真实落库。
5. 退货路径 `/return` 与请求体（数量/金额）不匹配 → 改 `/returns` + 行明细（按已签收未退数量摊分）+ 最近发货单。
6. 无「登记回款」入口且状态 `PARTIAL/OVERDUE` 与契约不符 → 新增回款弹窗（`paidAt` 补时区、方式枚举对齐），状态改 `PARTIALLY_PAID`。
7. 发票关联按 `invoiceIds` 提交、并回退到不存在的 `/api/crm/invoices` → 改为登记发票（号/日期/金额）并展示已关联发票，移除无效回退。
8. 会员等级 `NORMAL/BASIC` 与租户等级 `BRONZE/SILVER/GOLD/PLATINUM` 不符 → 字典与映射统一，等级随累计积分自动变化并保留 `/level` 显式调整。
9. 会员建档提交 `level/region/owner/preferredChannel` 被静默丢弃 → 建档只提交契约字段（`mobile` 等），其余保留只读展示。
10. 积分/优惠券/活动请求字段（`type/refNo/note`、`code/value/threshold`、`status`）与契约（`changeType/businessNo/remark`、`couponCode/faceValue|discountRate/minAmount`、`/launch`）不符 → 适配层逐一映射；活动状态操作收敛为「启动活动」。
11. 优惠券状态 `ACTIVE/SCHEDULED/DISABLED` 与契约 `UNUSED/USED/EXPIRED` 不符 → 字典、徽章与汇总同步。
12. 活动详情只取主档，成员/ROI 为空；无加入成员与指标登记入口 → 「主档 + 成员 + ROI」并行聚合，补「加入活动」「记录指标」两个真实动作。
13. 客群条件为结构化对象，契约为单段文本 → 序列化为可读规则串提交并按文本回显。
14. `crm:order:confirm`、`crm:order:ship` 权限点未进前端常量，确认/发货按钮以 `crm:order:write` 判定 → 常量与动作判定补齐，缺权限时给出明确原因。

## 13. P1 交付总览（2026-12-18）

P1 阶段以 `p1-complete` 分支收口，基线 `7f91345`（P33 数据域三单元），合并「档案与知识」后端 `ca692ec`、前端 `c4ec479`。标签 `p1-complete-2026-12-18` 即本总览对应的交付点，后端 `mvn -B test` 418 个用例、前端 `@fl/workbench` 39 个 + `@fl/oac-app` 51 个用例、冒烟 305 项在 H2 与 PostgreSQL 两种 profile 下均全绿。

### 13.1 单元完成矩阵（P0 8 + P1 21）

P0 八单元（平台底座 + 统一工作台 + 报销 + 人力 + 财务 + 资产 + 合同 + 薪酬 + 协同）：

| # | 单元 | 应用 / 入口 | 状态 | 真实接口与契约 |
| --- | --- | --- | --- | --- |
| P0-1 | 费用报销 | `fl-exp` `/apps/expense` | 完成 | `/api/expense/**`，`expense.yaml` |
| P0-2 | 组织人事 | `fl-hcm` `/apps/hcm` | 完成 | `/api/hcm/**`，`hcm.yaml` |
| P0-3 | 考勤与排班 | `fl-hcm-att` `/apps/hcm?tab=attendance` | 完成 | `/api/hcm/**`，`hcm.yaml` |
| P0-4 | 财务会计（总账） | `fl-fin` `/apps/fin` | 完成 | `/api/fin/**`，`fin.yaml` |
| P0-5 | 固定资产 | `fl-asset` `/apps/eam` | 完成 | `/api/eam/**`，`eam.yaml` |
| P0-6 | 合同全生命周期 | `fl-ctr` `/apps/grc` | 完成 | `/api/grc/**`，`grc.yaml` |
| P0-7 | 薪酬与个税 | `fl-pay` `/apps/pay` | 完成 | `/api/pay/**`，`pay.yaml` |
| P0-8 | 协同办公 | `fl-oa` `/apps/oac` | 完成 | `/api/oac/**`，`oac.yaml` |

P1 二十一单元（`档案管理与知识库` 同属「档案与知识」单元、占 2 个应用入口，故 21 单元对应 22 个 P1 应用入口；另有 `fl-scm`/`fl-crm`/`fl-pm` 三个域聚合入口不计入单元数）：

| # | 单元 | 应用 / 入口 | 状态 | 真实接口与契约 |
| --- | --- | --- | --- | --- |
| P1-1 | 招聘与人才 | `fl-hcm-recruit` `/apps/hcm?tab=recruit` | 完成 | `/api/hcm/**`，`hcm.yaml` |
| P1-2 | 绩效与目标 | `fl-hcm-perf` `/apps/hcm?tab=performance` | 完成 | `/api/hcm/**`，`hcm.yaml` |
| P1-3 | 应收与收入 | `fl-fin-ar` `/apps/fin?tab=ar` | 完成 | `/api/fin/**`，`fin.yaml` |
| P1-4 | 应付与结算 | `fl-fin-ap` `/apps/fin?tab=ap` | 完成 | `/api/fin/**`，`fin.yaml` |
| P1-5 | 全面预算 | `fl-fin-budget` `/apps/fin?tab=budget` | 完成 | `/api/fin/**`，`fin.yaml` |
| P1-6 | 税务与发票 | `fl-fin-tax` `/apps/fin?tab=tax` | 完成 | `/api/fin/**`，`fin.yaml` |
| P1-7 | 供应商管理 | `fl-scm-supplier` `/apps/scm?tab=supplier` | 完成 | `/api/scm/**`，`scm.yaml` |
| P1-8 | 采购管理 | `fl-scm-purchase` `/apps/scm?tab=purchase` | 完成 | `/api/scm/**`，`scm.yaml` |
| P1-9 | 库存与仓储 | `fl-scm-inventory` `/apps/scm?tab=inventory` | 完成 | `/api/scm/**`，`scm.yaml` |
| P1-10 | 客户 360 | `fl-crm-account` `/apps/crm?tab=account` | 完成 | `/api/crm/**`，`crm.yaml` |
| P1-11 | 线索与商机 | `fl-crm-lead` `/apps/crm?tab=lead` | 完成 | `/api/crm/**`，`crm.yaml` |
| P1-12 | 报价与销售合同 | `fl-crm-quote` `/apps/crm?tab=quote` | 完成 | `/api/crm/**`，`crm.yaml` |
| P1-13 | 订单与履约 | `fl-crm-order` `/apps/crm?tab=order` | 完成 | `/api/crm/**`，`crm.yaml` |
| P1-14 | 会员与营销 | `fl-crm-member` `/apps/crm?tab=member` | 完成 | `/api/crm/**`，`crm.yaml` |
| P1-15 | 立项与计划 | `fl-pm-list` `/apps/pm?tab=project` | 完成 | `/api/pm/**`，`pm.yaml` |
| P1-16 | 执行与工时 | `fl-pm-execution` `/apps/pm?tab=execution` | 完成 | `/api/pm/**`，`pm.yaml` |
| P1-17 | 成本与收入 | `fl-pm-finance` `/apps/pm?tab=finance` | 完成 | `/api/pm/**`，`pm.yaml` |
| P1-18 | 经营分析驾驶舱 | `fl-bi` `/apps/bi?tab=dashboard` | 完成 | `/api/bi/**`，`bi.yaml` |
| P1-19 | 自助分析与报表 | `fl-bi-analysis` `/apps/bi?tab=analysis` | 完成 | `/api/bi/**`，`bi.yaml` |
| P1-20 | 指标与数据资产 | `fl-bi-metric` `/apps/bi?tab=metric` | 完成 | `/api/bi/**`，`bi.yaml` |
| P1-21 | 档案与知识 | `fl-oac-archive` `/apps/oac?tab=archive`、`fl-oac-knowledge` `/apps/oac?tab=knowledge` | 完成 | `/api/oac/**`，`oac.yaml` 档案/知识部分 |

应用中心口径：35 个应用条目，已订阅 33（P0 8 + P1 22 个入口 + 3 个域聚合入口）；`丰麟云营销`、`丰麟云质量` 为未开通占位。

### 13.2 服务与端口清单

| 服务 | 模块 | 端口 | 说明 |
| --- | --- | --- | --- |
| 用户端网关 | `fl-gateway` | 8080 | 统一入口，按租户与权限点路由 |
| 管理端网关 | `fl-gateway-admin` | 8090 | 管理端独立入口 |
| 工作台聚合 | `fl-biz-workbench` | 8086 | 待办、消息、应用中心、首页 |
| 组织人事 | `fl-biz-hcm` | 8087（本机 18087） | 组织、考勤、招聘、绩效 |
| 财务会计 | `fl-biz-fin` | 8088（本机 18088） | 总账、应收、应付、预算、税务 |
| 固定资产 | `fl-biz-eam` | 8089 | 资产卡片、盘点、维保 |
| 合同全生命周期 | `fl-biz-grc` | 8091 | 起草到归档状态机 |
| 薪酬与个税 | `fl-biz-pay` | 8092 | 算薪批次、工资条、个税 |
| 协同办公 | `fl-biz-oac` | 8093 | 公告/文档/会议/日程/任务/档案/知识 |
| 供应链 | `fl-biz-scm` | 8094 | 供应商、采购、库存 |
| 客户域 | `fl-biz-crm` | 8095 | 客户、线索、报价、订单、会员 |
| 项目域 | `fl-biz-pm` | 8096 | 立项、执行工时、成本收入 |
| 数据域 | `fl-biz-bi` | 8097 | 驾驶舱、自助分析、指标资产 |
| 制造域 | `fl-biz-mom` | 8098 | 工艺与 BOM、生产计划与排程 |
| 医疗域 | `fl-biz-cln` | 8104 | 挂号、就诊、病历、收费、医保 |

中台服务：IAM 8081、租户 8082、授权 8083、审计 8084、计费 8100、连接器平台 8101、搜索中台 8102、套件工厂 8103；费用域 8085。本机 8087/8088 被桌面预览代理占用，须以 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088` 启动，冒烟时同步 `FL_HCM_HEALTH_URL`、`FL_FIN_HEALTH_URL`。

### 13.3 十二个微应用入口

| # | 微应用 | 入口 | 静态服务端口 |
| --- | --- | --- | --- |
| 1 | 统一工作台 | `http://localhost:5173` | 5173 |
| 2 | 费用报销 | `/apps/expense` | 5175 |
| 3 | 组织人事 | `/apps/hcm`（`?tab=attendance|recruit|performance`） | 5176 |
| 4 | 财务会计 | `/apps/fin`（`?tab=ar|ap|budget|tax`） | 5177 |
| 5 | 固定资产 | `/apps/eam` | 5178 |
| 6 | 合同全生命周期 | `/apps/grc` | 5179 |
| 7 | 薪酬与个税 | `/apps/pay` | 5180 |
| 8 | 协同办公 | `/apps/oac`（`?tab=archive|knowledge`） | 5181 |
| 9 | 供应链 | `/apps/scm`（`?tab=supplier|purchase|inventory`） | 5182 |
| 10 | 客户域 | `/apps/crm`（`?tab=account|lead|quote|order|member`） | 5183 |
| 11 | 项目域 | `/apps/pm`（`?tab=project|execution|finance`） | 5184 |
| 12 | 数据域 | `/apps/bi`（`?tab=dashboard|analysis|metric`） | 5185 |

管理端为独立前端与独立网关：`http://localhost:5174` + `fl-admin`，仅平台管理员可登录，不计入 12 个用户端微应用。

### 13.4 测试与冒烟计数

后端 `mvn -B test`（JDK 21 / Maven 3.9.9）：21 个模块全部 SUCCESS，合计 418 个用例、0 失败。

| 模块 | 用例 | 模块 | 用例 |
| --- | --- | --- | --- |
| fl-common | 3 | fl-biz-expense | 16 |
| fl-rls | 5 | fl-biz-workbench | 36 |
| fl-eventbus | 9 | fl-biz-hcm | 57 |
| fl-gateway | 2 | fl-biz-fin | 54 |
| fl-mid-iam | 19 | fl-biz-eam | 18 |
| fl-mid-tenant | 1 | fl-biz-grc | 15 |
| fl-mid-audit | 2 | fl-biz-pay | 11 |
| fl-mid-authz | 0（权限由 IAM 迁移与冒烟覆盖） | fl-biz-oac | 52 |
| — | — | fl-biz-scm | 14 |
| — | — | fl-biz-crm | 49 |
| — | — | fl-biz-pm | 24 |
| — | — | fl-biz-bi | 31 |
| — | — | fl-biz-mom | 24 |

前端：`npm install` + `npm run build`（13 个前端产物）通过；`npm test -w @fl/workbench` 5 个测试文件 39 用例通过；`npm test -w @fl/oac-app` 9 个测试文件 51 用例通过。

冒烟：`python3 scripts/ci/smoke-test.py` 在 H2（默认 profile）与 `SPRING_PROFILES_ACTIVE=postgres`（PostgreSQL 16，`infra/database/postgres/init.sql` 建 15 个库）下各执行 305 项断言，0 失败；覆盖登录/切租户、权限、11 个业务域主链、OpenAPI 校验、事件 Outbox 与档案/知识新增全链。

### 13.5 已知缺口（按优先级，20 条）

| 优先级 | 缺口 | 影响与后续 |
| --- | --- | --- |
| P0 | 档案与知识前端适配层原按占位路径（`/api/oac/archive/**`、`/api/oac/knowledge/**`）实现，与本轮发布的 `oac.yaml` 不一致 | 已改为真实契约路径与字段（分离 `mock` 分支），真实模式全链已验证 |
| P0 | 冒烟脚本 `subscribedAppCount` 仍断言 31（P34 新增两个应用后应为 33） | 已修正为 33，H2/PG 冒烟恢复全绿 |
| P0 | PostgreSQL 默认 `max_connections=100`，15 个服务 × Hikari 10 会连接耗尽 | 本环境以 `-c max_connections=500` 启动；README 待固化到部署参数 |
| P0 | 本机 8087/8088 被占用，直接按默认端口启动 HCM/FIN 失败 | 已用 `FL_HCM_PORT`/`FL_FIN_PORT` 覆盖；需写入环境约定 |
| P1 | 真实模式无「新建档案」入口，档案只能在库内归档/借阅 | 联调用 API 预置草稿；后续补新建与卷内文件著录 |
| P1 | 档案「登记新版本」契约无独立接口，仅 `PUT /archives/{id}`，题名/说明未变不升版 | 按钮保留但升版依赖内容变更，需后端补版本接口 |
| P1 | 借阅「方式/卷内文件」无契约字段，非查阅方式仅写入用途文本留痕 | 需后端在借阅单补 `borrowType`/`fileId` |
| P1 | 知识「部门可见」必须有 `departmentId`，微应用未注入部门上下文 | 编辑器默认全员可见；选部门可见会 400，待工作台注入部门 |
| P1 | 档案列表 `fileCount` 由 DOCUMENT 档案（最多 100 条）聚合，页数/容量无契约字段 | 超过 100 条会少算，页数/容量恒为 0 |
| P1 | 档案分类卷数由案卷列表（size=100）客户端聚合 | 超过 100 卷失真，需服务端返回 `volumeCount` |
| P1 | 到期提醒筛选在客户端按当前页过滤，非服务端条件 | 分页 total 为当前页口径 |
| P1 | 知识空间分类逐空间请求（N+1），分类 `articleCount` 契约未提供 | 分类计数显示 0，需批量分类接口 |
| P1 | 知识列表 `sort` 参数契约未提供，界面排序选择在真实模式不生效 | 统一按更新时间倒序 |
| P1 | 档案销毁/鉴定/移交只有后端接口，无前端入口 | 管理端补齐流程 |
| P1 | 知识附件仅元数据，无上传/下载链路 | 依赖文档库上传能力复用 |
| P2 | 管理端未覆盖档案分类/保管期限/知识空间配置 | 配置需直接改库或调接口 |
| P2 | 协同工具栏在 ≤1024px 宽度页签与筛选重叠，已补 `flex-wrap` | 12 个微应用未做统一窄屏回归 |
| P2 | 冒烟脚本依赖单次干净库，重复执行因数据累积失败（费用域计数断言） | 需在脚本内清理或每次重启服务 |
| P2 | P1 未覆盖 Redis 全局限流、服务间 mTLS、OpenTelemetry、`@DataScope` 行列权限、计费配额、私有化安装器 | 沿用第 9 节 ADR 缺口，进 P2 规划 |

## 14. P2 批次一：制造闭环（2026-12-18）

在 P36「工艺与 BOM」「生产计划与排程」两单元之上，合入 MOM-02 车间执行、MOM-03 质量管理、MOM-04 设备与 TPM 三单元前后端（后端 `d075ce5`、前端 `5a03dc5`），制造域五个单元自此打通「MPS → MRP → APS → 工单下达 → 派工 → 报工（含不良）→ NCR → 8D → 批次追溯 → SPC」与「设备点检 → 保养 → 停机 → OEE」两条闭环，全部走真实 `/api/mom/**`。

### 14.1 五个功能单元

| 单元 | 页签入口（`/apps/mom?tab=…&sub=…`） | 权限点 | 核心能力 |
| --- | --- | --- | --- |
| 工艺与 BOM | `tab=bom`：`boms` / `tree` / `routing` / `ecn` | `mom:bom:read|write` | 多级 BOM、工序参数、工艺路线发布、ECN 审批 |
| 生产计划与排程 | `tab=planning`：`mps` / `mrp` / `capacity` / `aps` / `orders` | `mom:plan:read|write|run` | MPS 主计划、MRP 毛/净需求与计划订单、产能负荷、APS 排程、工单下达 |
| 车间执行 | `tab=execution`：`dispatch` / `report` / `barcode` / `wip` / `andon` / `board` | `mom:execution:read|write|report` | 派工、工序报工、条码、在制与进度、安灯异常、生产看板 |
| 质量管理 | `tab=quality`：`inspection` / `sampling` / `ncr` / `trace` / `spc` | `mom:quality:read|write|inspect` | IQC/IPQC/OQC 检验单与检验项、抽样方案、NCR 与 8D、正向批次追溯、SPC 控制图 |
| 设备与 TPM | `tab=equipment`：`assets` / `maintenance` / `repair` / `spare` / `downtime` | `mom:equipment:read|write|maintain` | 设备台账、点检与保养计划/任务、维修工单、备件领用、停机记录与 OEE |

工作台应用入口新增 `fl-mom-execution`「生产执行」、`fl-mom-quality`「质量管理」、`fl-mom-equipment`「设备与 TPM」（`backend/domains/workbench` `V22__mom_execution_quality_equipment_apps.sql`），制造域应用入口共 5 个（含 P36 的 `fl-mom-bom`、`fl-mom-planning`）。

### 14.2 服务与端口

| 组件 | 地址 | 说明 |
| --- | --- | --- |
| 制造域服务 `fl-biz-mom` | `http://localhost:8098` | `/api/mom/**`，Flyway `V1~V5` + PG `V100/V101`（21 张新表 + RLS） |
| 用户端网关 | `http://localhost:8080` | 统一鉴权与租户上下文 |
| 工作台聚合服务 | `http://localhost:8086` | 应用清单与订阅 |
| 制造域微应用 | `http://localhost:5186` | `frontend/apps/mom-app`，ESM 挂载与独立访问共用 |
| 统一工作台 | `http://localhost:5173` | 真实模式入口，右上角显示「真实接口」 |

本机联调时 8087/8088 被预览代理占用，按 README 第 3 节约定以 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖后启动。

### 14.3 本地运行与联调要点

```bash
# 后端（仓库根目录）
mvn -B test                 # 450 个用例，含 mom 30 个
mvn -B -o -DskipTests package
# 前端
npm install && npm run build
npm test -w @fl/workbench   # 42 个用例
npm test -w @fl/mom-app     # 35 个用例
# 启动（H2 默认 profile）
FL_HCM_PORT=18087 FL_FIN_PORT=18088 scripts/dev/start-local.sh --no-build --keep-alive
# 全链路冒烟（H2）
python3 scripts/ci/smoke-test.py
# PostgreSQL 全量冒烟
FL_DB_HOST=localhost FL_DB_USER=fenglin FL_DB_PASSWORD='FlPerf#2026pg' \
SPRING_PROFILES_ACTIVE=postgres FL_HCM_PORT=18087 FL_FIN_PORT=18088 \
scripts/dev/start-local.sh --no-build --keep-alive
python3 scripts/ci/smoke-test.py
```

- 冒烟断言：H2 与 PostgreSQL 各 **354 项**，0 失败（P36 为 327 项，本批次新增 27 项：3 个制造应用入口、9 个权限点、两条制造链路与 5 个单元入口检查）。
- Flyway 顺序：新迁移 `V4__execution_quality_equipment.sql` / `V5__seed_execution_quality_equipment.sql` 排在已应用的 `V100` 之前，**沿用旧本地库启动会因乱序校验失败**，需按 `infra/database/postgres/init.sql` 重建 `fl_*` 库（本次重建 16 个库后 `V1~V5`、`V100/V101` 全部成功）。
- 冒烟脚本单次干净库口径：重复执行会因费用域/服务域计数断言累积失败，重启服务或重建库后再跑。

### 14.4 契约适配层修正（`ecosystem/contracts/openapi/mom.yaml` ↔ `frontend/apps/mom-app/src/api.js|backend.js`）

合并后前后端路径与字段口径分叉，按「后端契约优先、视图模型不变」做最小修正，未改业务逻辑：

| 范围 | 前端原路径/字段 | 修正为 | 说明 |
| --- | --- | --- | --- |
| 派工 | `/api/mom/execution/dispatches`、`/{id}/dispatch` | `GET/POST /api/mom/dispatches` | 契约无「待派工」单据，由已下达/执行中工单的工艺工序推导虚拟待派工行，派工落库时按工序工作中心取首个工位 |
| 报工 | `/api/mom/execution/reports`、`workHours` | `GET/POST /api/mom/production-reports`、`laborMinutes` | 界面工时按小时填写，提交前 ×60 转为分钟 |
| 条码 / 在制 | `/execution/barcodes`、`/execution/wip` | `/api/mom/barcodes`、`/api/mom/wip` | 契约无关键词/状态参数，改客户端过滤；条码 `ACTIVE/VOID` 映射 `CREATED/HOLD` |
| 安灯 | `/execution/andons`、`/ack` | `/api/mom/andon-calls`、`/respond`、`/resolve` | 级别 `HIGH/MEDIUM/LOW ↔ L1/L2/L3`，状态 `ACK/CLOSED ↔ RESPONDED/RESOLVED` |
| 生产看板 | `/execution/dashboard` | 同路径 | 契约按工单汇总，视图「按工作中心」表改为按工单行展示，小时/缺陷分布留空 |
| 检验 | `/quality/inspections`、`/judge` | `/api/mom/inspections` | `inspectionType` 为中文标签（来料/过程/出货检验）↔ `IQC/IPQC/OQC`；判定结论取 `result`，`status` 仅 `DRAFT/COMPLETED` |
| 抽样 | `/quality/sampling-plans` | `/api/mom/sampling-plans` | 批量区间 `lotSizeMin/Max`、允收/拒收 `acceptQty/rejectQty` |
| NCR / 8D | `/quality/ncrs`、`/{id}/eightd` | `/api/mom/ncrs`、`/api/mom/8d-reports` | 8D 由独立接口按 `ncrId` 关联映射为 D1~D8 步骤 |
| 追溯 | `/quality/trace`、`/trace/batches` | `/api/mom/traceability` | 契约为事件流扁平行，适配层聚合为批次 + 工序/物料/检验；批次清单由事件去重得出 |
| SPC | `/quality/spc`、`/spc/{key}` | `/api/mom/spc/samples` | 契约按子组返回，适配层按 `itemName` 聚合为控制图，`usl/lsl` 置空避免 0 值污染坐标 |
| 设备台账 | `/equipment/assets` | `/api/mom/equipment` | 契约无关键度/MTBF/OEE 字段，视图按默认值展示 |
| 点检保养 | `/equipment/maintenance`、`/{id}/execute` | `/equipment-check-plans`、`/equipment-check-tasks/{id}/execute` | 执行时取该计划 PENDING 任务，无任务则先生成再回填 |
| 维修 | `/equipment/repairs`、`/{id}/close` | `/maintenance-orders`、`/start`、`/complete` | 完工前自动开工（`OPEN → IN_PROGRESS → COMPLETED`），回填 `downtimeMinutes` |
| 备件 | `/equipment/spares`、`/spare-issues` | `/spare-part-issues` | 备件主数据在 SCM，制造域仅领用记录 |
| 停机 / OEE | `/equipment/downtime`、`/equipment/oee` | `/api/mom/equipment-downtimes`、`/api/mom/equipment/oee?equipmentId=` | OEE 按设备逐台查询后聚合；`downtimeType` 与视图原因分类双向映射，新增「登记停机」入口 |
| 时间/枚举 | 直接截断 ISO 字符串 | 适配层统一本地时区格式化 | 契约返回 UTC，界面按本地时间展示；`result/status`、`L1/L2/L3`、`ACTIVE/VOID` 等枚举集中映射 |

### 14.5 真实浏览器制造闭环（PostgreSQL profile 实测）

| 步骤 | 操作入口 | 结果与落库 |
| --- | --- | --- |
| MPS | `tab=planning&sub=mps` 新建并确认 | `MPS-2026-0004`（FG-CTRL-CAB 10 台）确认，可参与 MRP |
| MRP | `sub=mrp` 执行运算 | 生成毛/净需求与计划订单（含 `RM-STEEL-01`、`SF-CTRL-MOD` 展开） |
| APS | `sub=aps` 重新排程 | `APS-2026-0003`，3 个工作中心 5 项任务 |
| 工单下达 | `sub=orders` 下达 `WO-2026-0002` | 状态 `已下达` |
| 派工 | `tab=execution&sub=dispatch` 派工 `WO-2026-0002/10` | `mom_dispatch` `DSP-2026-0004`，`DISPATCHED`，操作工 王海，工位 `wst_demo_cut_01` |
| 报工（含不良） | `sub=report` 报工 96/4、8 小时 | `mom_production_report` `RPT-2026-0003`（96 / 4 / 480 分钟），派工单转 `COMPLETED`；另在 `WO-2026-0001/20` 报工 `RPT-2026-0004`（18 / 2 / 210 分钟，不良原因 `DIMENSION`） |
| NCR | `tab=quality&sub=ncr` 发起 NCR | `mom_ncr` `NCR-2026-0003`（4 件、批次 `FG-CTRL-CAB-B20261218`、`MAJOR`） |
| 8D | NCR 详情 → 推进 8D | `mom_8d_report` `8D-2026-0003`，D1 内容落库，D8 提交后 `CLOSED` |
| 批次追溯 | `sub=trace` | 批次 `FG-CTRL-CAB-B20261218` 工序链路含 `PRODUCE/INSPECT` 事件，关联检验 `QC-2026-0002 FAIL` |
| SPC | `sub=spc` | `柜体尺寸` X̄-R 控制图（3 子组，UCL/LCL 自动计算，1 越限点） |
| 点检 | `tab=equipment&sub=maintenance` 执行 `CK-2026-0001` | `mom_equipment_check_task` `CT-2026-0001` `DONE/OK`，下次到期 12-25 |
| 保养 | 执行 `MT-2026-0001` | `CT-2026-0003` `DONE/OK`，下次到期 2027-01-24 |
| 停机 | `sub=downtime` 登记停机 | `mom_equipment_downtime` 新增 45 分钟（EQ-CUT-01）与 20 分钟（EQ-QC-01，缺料待工） |
| OEE | `sub=downtime` 汇总 | 停机 285 分钟、可用率 97.2%、性能率 32.7%、质量率 30.0%、综合 OEE 27.0% |

### 14.6 已知缺口

| 优先级 | 缺口 | 影响与后续 |
| --- | --- | --- |
| P0 | 契约无「待派工」单据，前端由工单工序推导虚拟行；派工自动取工作中心首个工位，班组名与后端 `team` 编码不一致时 `teamId` 为空 | 需后端补计划态派工单或按班组 ID 下发；当前按名称匹配失败即留空 |
| P0 | 8D 只有创建与关闭，无阶段增量更新；D8 提交等同关闭，D8 文本不落库 | 需 `PUT /8d-reports/{id}`；NCR `dispose/close` 接口无前端入口 |
| P1 | 检验单「创建即判定」，无待判定单据；判定动作按原单要素新建已完成检验单 | 需后端支持 `POST /inspections/{id}/judge` 回写原单 |
| P1 | 计划订单转工单（`POST /production-orders {plannedOrderId}`）无前端入口 | 工单下达依赖已存在 DRAFT 工单；后续在 APS 排程补「生成工单」 |
| P1 | 设备台账无关键度/MTBF/MTTR/OEE 字段，关键度筛选在真实模式返回空 | 需后端扩展台账字段或在 EAM 侧联合查询 |
| P1 | 备件主数据在 SCM，制造域只保存领用记录，真实模式备件台账为空且领用需 `scmMaterialId` | 界面备件领用不可达，需 SCM 物料选择器 |
| P1 | 安灯创建无工单/设备关联（契约 `callType/description` 必填，其余空） | 看板按工作中心维度为空；需补关联字段 |
| P2 | 条码、在制、生产看板为只读聚合；无条码打印、在制明细接口 | 后续补 `POST /barcodes/{id}/print`、在制明细分页 |
| P2 | 契约无停机原因字典，`UNPLANNED` 统一映射设备故障 | 本次按 `reasonCode` 细分展示，待后端补字典 |
| P2 | 冒烟脚本重复执行会因费用域/服务域计数断言累积失败 | 需在脚本内清理或每次重启服务/重建库 |

## 15. P2 批次二：财务与合同纵深（2026-12-19）

在 P2 批次一「制造闭环」基线上，合入财务纵深（商旅与差旅、资金与银企、集团合并）与合同纵深（法务与诉讼、内控与审计）五个单元的前后端：后端财务 `c69ea88`、合同 `1fc940d`（代码提交 `d3885c0`），前端 `c36b7d9` / `c1db14c`。合并基线 `4814a60`，五个单元全部走真实接口（`/api/fin/**`、`/api/grc/**`），无 mock 依赖。

### 15.1 五个功能单元

| 单元 | 页签入口 | 权限点 | 核心能力 |
| --- | --- | --- | --- |
| 商旅与差旅 | `/apps/fin?tab=travel`：差旅看板 / 出差申请与审批 / 差旅标准对照 / 预订与变更 / 月度对账与回写 | `fin:travel:read\|write` | 出差申请与审批、职级与城市档位标准对照、机票酒店用车预订与改签取消、月度对账单生成与确认回写待报销单 |
| 资金与银企 | `/apps/fin?tab=treasury`：资金看板 / 银行账户 / 资金计划 / 收付款指令 / 头寸与余额 / 票据管理 / 归集视图 | `fin:treasury:read\|write\|execute` | 银行账户与余额、法人主体资金计划编制与审批、收付款指令与银企直连执行回写流水号、头寸与预测、票据背书、资金池归集 |
| 集团合并 | `/apps/fin?tab=consolidation`：合并架构与持股 / 内部交易对账 / 抵消分录 / 合并三表 / 多口径披露 | `fin:consolidation:read\|write\|run` | 合并范围与持股比例、内部交易期间对账、合并批次生成抵消分录与合并三表（法定 / 管理双口径）、多口径披露 |
| 法务与诉讼 | `/apps/grc?tab=legal`：案件管理 / 外聘律师与律所 / 法律咨询工单 / 知识产权台账 / 法律风险台账 / 法律费用 | `grc:legal:read\|write\|close` | 诉讼仲裁案件立案、阶段推进（立案→审理→判决→执行→结案）、律师律所、咨询工单、知识产权、风险台账与案件费用 |
| 内控与审计 | `/apps/grc?tab=audit`：风险矩阵 / 内控流程与关键控制点 / 审计计划与项目 / 审计底稿 / 问题与整改跟踪 / 举报与调查 | `grc:audit:read\|write\|execute` | 五级风险矩阵、内控流程控制点、审计计划批准与项目启停、底稿编制提交复核、问题登记与整改验证、举报调查结案 |

工作台应用入口沿用 `backend/domains/workbench` `V24__grc_legal_audit_apps.sql`（`fl-grc-legal`、`fl-grc-audit`）与 `V23__fin_travel_treasury_consolidation_apps.sql`（`fl-fin-travel`、`fl-fin-treasury`、`fl-fin-consolidation`），租户 `tnt_demo` 应用清单为 **43 已订阅 + 2 未开通 = 45 项**（批次一为 40/2/42）。

### 15.2 服务与端口

| 组件 | 地址 | 说明 |
| --- | --- | --- |
| 财务会计服务 `fl-biz-fin` | `http://localhost:8088`（本机被预览代理占用时 `18088`） | `/api/fin/**`，Flyway `V1~V10` + PG `V103`（差旅/资金/合并 18 张新表 + RLS） |
| 合同全生命周期服务 `fl-biz-grc` | `http://localhost:8091` | `/api/grc/**`，Flyway `V1~V6` + PG `V101`（法务/审计 15 张新表 + RLS） |
| 用户端网关 | `http://localhost:8080` | 统一鉴权、租户上下文与审计 |
| 工作台聚合服务 | `http://localhost:8086` | 应用清单与订阅（43/45） |
| 财务域微应用 | `http://localhost:5177` | `frontend/apps/fin-app`，ESM 挂载与独立访问共用 |
| 合同域微应用 | `http://localhost:5179` | `frontend/apps/grc-app`，ESM 挂载与独立访问共用 |
| 统一工作台 | `http://localhost:5173` | 右上角显示「真实接口」 |

本机联调沿用 README 第 3 节约定：8087（HCM）、8088（FIN）被预览代理占用，以 `FL_HCM_PORT=18087 FL_FIN_PORT=18088` 覆盖启动，冒烟脚本同步传 `FL_HCM_HEALTH_URL`/`FL_FIN_HEALTH_URL`。

### 15.3 合并、冲突与迁移编号

| 项 | 处理 |
| --- | --- |
| 合并顺序 | `git checkout -B p2-batch2-finance-grc 4814a60` 后依次 `--no-ff` 合并 `fin2-backend`(c69ea88) → `grc2-backend`(1fc940d) → `fin2-frontend`(c36b7d9) → `grc2-frontend`(c1db14c) |
| 冲突 1 | `WorkbenchAppTest` / `WorkbenchTenantIsolationTest` 应用计数：按并集取 43 已订阅 / 2 未开通 / 45 总数（订阅后 44） |
| 冲突 2 | `frontend/workbench/src/constants.js` 可启动入口白名单：两端并集，保留财务三入口与法务/审计入口 |
| 迁移编号 | 两侧都新增 `V23`（workbench）与 `V28`（iam），Flyway 会因重复版本失败：合同侧改为 `V24__grc_legal_audit_apps.sql`、`V29__grc_legal_audit_permissions.sql`，内容不变 |
| 既有缺陷修复 | `MomEquipmentTpmTest` 把 OEE 查询窗口与停机时间硬编码为 `2026-12-18`，跨零点后必然失败，改为相对当前时间（`LocalDate.now()`）生成停机时间与 OEE 窗口，仅改测试未动业务代码 |
| 冒烟计数 | `scripts/ci/smoke-test.py` 工作台应用断言由 40/42 更新为 43/45，汇总 `subscribedAppCount` 43 |

### 15.4 契约适配层修正（最小修正，视图模型不变）

财务域（`ecosystem/contracts/openapi/fin.yaml` ↔ `frontend/apps/fin-app/src/api.js|travel|treasury|consolidation/backend.js`）：

| 范围 | 前端原路径/字段 | 修正为 | 说明 |
| --- | --- | --- | --- |
| 差旅看板 | `GET /travel/dashboard`、`/travel/reconciliations` | `GET /travel/requests`、`/travel/bookings`、`/travel/statements` 聚合 | 契约无看板与对账聚合接口，改为列表聚合计算 |
| 差旅标准 | `?level=&cityTier=A/B/C` | `?grade=&cityTier=T1/T2/T3` | 城市档位枚举双向映射（A↔T1、B↔T2、C↔T3） |
| 申请建单 | `applicant/origin/budget/submit` | `applicantName/destinationCity/cityTier/grade/estimatedAmount` + `POST /requests/{id}/submit` | 契约建单恒为草稿且无出发城市字段；部门名称映射核算维度编码（`财务部→dept_demo_fin`），未知部门置空避免 422 |
| 预订 | `POST /travel/bookings`、`/bookings/{id}/change` body `{date,fee,reason}` | `{requestId,bookingType,city,grade,quantity}`、`{quantity,reason}` | 契约改签只调整数量与原因，日期变更需重新预订 |
| 对账回写 | `GET/POST /travel/reconciliations`、`/reconciliations/{id}/write-back` | `GET /travel/statements`、`POST /travel/statements/{id}/confirm` | 契约「确认对账单」一步生成待报销单（即回写），视图状态：`DRAFT→已确认待回写`、`CONFIRMED→已回写` |
| 收付款指令 | `/treasury/instructions`、`/{id}/submit` | `/treasury/payments`、`/payments/{id}/execute` | 契约指令为一次确认执行、无提交态：`DRAFT` 在视图呈现为「待执行」，提交动作降级为查询（幂等） |
| 指令账户 | 表单填账户名/账号文本 | 解析为契约 `accountId` | 按账号后四位匹配，未匹配取首个 `ACTIVE` 账户 |
| 头寸 | `GET /treasury/positions` 期望按币种列表 | 契约返回单对象 | 按账户明细聚合出币种头寸、主体余额；契约无 7 日预测，`forecast` 置空 |
| 票据背书 | `POST /bills/{id}/endorse` | `PUT /bills/{id}/status {status:ENDORSED}` | 编码 `IN_HOUSE→IN_STOCK`；被背书人写备注 |
| 资金归集 | `GET /treasury/sweep` | `GET /treasury/pools` | 契约以资金池表达归集组，上划流水由 `POST /pools/{id}/sweep` 生成 |
| 合并架构 | `/consolidation/structure` | `GET /consolidation/entities` | `parentCode` 反查父节点 id 建层级；持股百分数（100）转比例（1）展示 |
| 内部交易 | `/consolidation/intercompany`、`/{id}/match` | `GET /internal-transactions`、`POST /internal-transactions/reconcile?periodNo=` | 契约无单笔登记接口，按交易所属期间整体对账后回读；`OPEN→未匹配`、`DIFFERENT→有差异`、`ELIMINATED→已匹配` |
| 抵消分录 | `/consolidation/eliminations`、`POST /{id}/post` | 读取最近 `COMPLETED` 合并批次的 `eliminations` | 契约无独立分录资源，手工编制/过账在真实模式明确提示不可用 |
| 合并三表 / 披露 | `/consolidation/statements`、`/disclosure` | `GET /consolidation/runs?periodNo=&status=COMPLETED` + `/runs/{id}` | 报表与披露由批次快照生成；口径 `CAS→STATUTORY`、`IFRS/管理→MANAGEMENT`，契约无分部数据，分部报告为空 |
| 权限点 | `fin:consolidation:approve` | `fin:consolidation:run` | 对齐契约权限点（执行合并批次） |

合同域（`ecosystem/contracts/openapi/grc.yaml` ↔ `frontend/apps/grc-app/src/api.js|backend.js|permissions.js`）：

| 范围 | 前端原路径/字段 | 修正为 | 说明 |
| --- | --- | --- | --- |
| 案件推进 | `POST /legal/cases/{id}/advance` | `POST /cases/{id}/stages`，结案走 `POST /cases/{id}/close` | 阶段枚举 `INTAKE→FILED`、`TRIAL/FIRST_HEARING→TRIAL`；结案需 `grc:legal:close` |
| 案件详情 | 直接返回案件卡 | 解包 `{legalCase, stages, fees, recoveries}` | `stages` 映射为时间线 |
| 法律费用 | `GET/POST /legal/fees` | `GET/POST /legal/cases/{caseId}/fees` | 契约费用必挂案件，列表按案件聚合（`size=200`），登记用 `body.caseNo` 解析 `caseId` |
| 内控控制点 | `GET /audit/controls` | `GET /audit/processes` | 摊平 `controlPoints[]`，process 取流程名 |
| 审计计划 | `GET /audit/plans/{id}`、`POST /plans/{id}/advance` | 列表按 id 查找 + `GET /projects?planId=`；批准 `POST /plans/{id}/approve`、启动 `POST /projects/{id}/start`、结项 `POST /projects/{id}/close` | 契约无计划详情与推进接口，按目标状态路由 |
| 审计底稿 | `GET /audit/workpapers` | 逐项目 `GET /projects/{id}/workpapers` 聚合 | 契约无扁平底稿接口 |
| 问题与整改 | `/audit/issues`、`/{id}/rectify` | `/audit/findings`、`POST /findings/{id}/rectifications` + `POST /rectifications/{id}/submit` | 契约整改分「登记 → 提交证据 → 验证」三步；视图仅采集措施，期限缺省按 14 天补齐 |
| 举报调查 | `/audit/whistleblowing`、`/{id}/advance` | `GET /audit/reports`、`POST /reports/{id}/investigate`、`POST /investigations/{id}/close` | `investigations` 仅支持状态过滤，按 `reportId` 在前端筛选未结案调查 |
| 权限点 | `grc:legal:write` / `grc:audit:write` 覆盖全部动作 | 新增 `grc:legal:close`、`grc:audit:execute` | 结案与审计执行类动作（批准/启动/结项/复核/整改提交与验证/调查）改用新权限点 |

### 15.5 测试与冒烟计数

```bash
mvn -B test                                  # 480 个用例，0 失败（20 个模块，含 mom 30、fin 67、grc 32）
npm install && npm run build                 # 14 个 workspace 全部构建成功
npm test -w @fl/workbench                    # 5 文件 / 45 用例
npm test -w @fl/fin-app                      # 27 文件 / 139 用例
npm test -w @fl/grc-app                      # 12 文件 / 53 用例
python3 scripts/ci/smoke-test.py                # H2：356 项，0 失败
SPRING_PROFILES_ACTIVE=postgres ...          # PostgreSQL 17：356 项，0 失败
```

- 冒烟脚本单次干净库口径：重复执行会因费用域计数断言累积失败，重启服务或重建库后再跑。
- PostgreSQL 实例需按 `infra/database/postgres/init.sql` 建库；本次 16 库 Flyway 全部成功（含新增 `V24`(workbench) 与 `V29`(iam) 权限迁移），并将实例 `max_connections` 提升到 600 以避免 17 个服务的连接池叠加触发 `too many clients`。

### 15.6 真实浏览器两组链路（PostgreSQL profile 实测，27/27 断言通过）

| 链路 | 步骤与入口 | 落库核对（`psql`） |
| --- | --- | --- |
| 差旅：申请→审批→预订→对账回写 | `tab=travel` 新建并提交（`TR-202612-0003`）→ 列表「审批」确认通过 → 真实接口 `POST /travel/bookings` → `POST /travel/statements/generate`（2026-12）→ 「月度对账与回写」点「回写」确认 | `fin_travel_request` `TR-202612-0003 APPROVED`；`fin_travel_booking` `TRB-202612-0004`；`fin_travel_statement` `TRS-202612 CONFIRMED`（4 单 4,650.00 已对平）；`fin_travel_expense_pending` 4 行 |
| 资金：资金计划→付款执行→头寸 | `tab=treasury` 期间切 2026-12 → 计划「提交审批」（`FP-2026-12-01`）→ 审批通过 → 新建付款指令 128,000 → 「执行」确认 | `fin_fund_plan` `FP-2026-12-01 APPROVED`；`fin_payment_instruction` `PAY-202612-0002 EXECUTED`，`bank_ref=BK202612181658332026120002`；`fin_bank_account` 基本户 5,620,000 → 5,492,000 |
| 合并：内部交易→抵消→合并三表 | `tab=consolidation` 当期主体报表数导入（39 行）→ 补录当期内部交易 → 「内部交易对账」确认（期间整体对账）→ `POST /runs` 运行合并 → 「抵消分录」「合并三表」核验 | `fin_internal_transaction` 4 `MATCHED` + 1 `DIFFERENT`；`fin_consolidation_run` `CR-202612-001 COMPLETED`（抵消 12 条）；`fin_elimination_entry` 14 行合计 3,150,000；`fin_consolidation_statement` 法定/管理两口径各 26 行 |
| 法务：立案→判决→执行→关闭 | `tab=legal` 真实接口立案（`LGL-2026-0006`）→ 详情页连续「推进至…」四次（立案→一审→判决→执行→结案） | `grc_legal_case` `LGL-2026-0006 CLOSED`；`grc_legal_case_stage` 该案 5 条阶段记录（全库 20 条） |
| 审计：计划→底稿→问题→整改→结项 | `tab=audit` 计划批准与项目启动（`APL-2026-0003`/`AP-2026-0003`）→ 真实接口底稿编制/提交/复核（`WP-2026-0004`）→ 登记问题（`AF-2026-0004`）→「更新整改」→ 验证整改 → 计划「推进至已完成」结项 | `grc_audit_plan` `APL-2026-0003 COMPLETED`；`grc_audit_project` `AP-2026-0003 CLOSED`；`grc_audit_workpaper` `WP-2026-0004 REVIEWED`；`grc_audit_finding` `AF-2026-0004 CLOSED`；`grc_audit_rectification` 2 条 `VERIFIED` |

浏览器走查同时确认：两微应用右上角均为「真实接口」，全部页面 0 个 4xx 响应（差旅对账单重复生成返回 409 属幂等保护，链路已改为识别该分支）；五条链路截图随交付物放在 `p41-finance-grc-complete/screenshots/`。

### 15.7 已知缺口

| 优先级 | 缺口 | 影响与后续 |
| --- | --- | --- |
| P0 | 契约无合并批次触发入口的前端按钮，`POST /consolidation/runs` 只能经接口调用；抵消分录不可手工编制/过账 | 报表与抵消依赖运行批次；建议在「合并三表」页签补「生成合并报表」按钮（后端接口已具备） |
| P0 | 差旅「预订」页签只支持改签/取消，创建预订无界面入口 | 链路需经 `POST /travel/bookings` 补建；建议在「预订与变更」补「新建预订」 |
| P1 | 资金计划无编制入口（仅提交/查询），且视图以偏差 >20% 阻断提交 | 计划需经接口编制；跳过前端偏差规则需补「差异说明」输入 |
| P1 | 契约收付款指令无独立提交态（`DRAFT` 直接可执行），视图以「待执行」呈现 `DRAFT` | 与后端审批流不一致，需后端补 `SUBMITTED` 状态或前端去掉提交动作 |
| P1 | 审计计划无详情/推进接口，底稿与费用无扁平接口，逐案件/逐项目聚合 | 请求数随案件/项目数线性增长；建议后端补聚合查询 |
| P1 | 契约无 IFRS 独立口径与分部报告数据，披露页 IFRS 列按管理口径兜底、分部为空 | 需后端扩展合并且口径 |
| P2 | 举报结案结论只落在调查单，举报单不带结论/部门/等级；调查接口不支持 `reportId` 过滤 | 结案后详情无结论展示，前端按 `reportId` 内存过滤 |
| P2 | 法律风险概率/影响在契约中是 `LOW/MEDIUM/HIGH`，视图为 1-5 级刻度 | 适配层按 1-2→LOW、3→MEDIUM、4-5→HIGH 近似映射 |
| P2 | 差旅改签契约只支持数量与原因，出发城市、发票张数等字段缺失 | 视图对应列留空，日期变更需重新预订 |
| P2 | 冒烟脚本重复执行会因计数断言累积失败 | 需脚本内清理或每次重建库 |

## 16. P2 交付总览（`p2-complete`，2026-12-19）

P2 共 18 个单元，按四个批次交付完毕：批次一制造 5、批次二财务与合同 5、批次三供应链与客户 4、批次四通用智能 4。基线 `3a721e8e`（`p2-batch4-common`，批次四前三个单元）合并 DAI-04 后形成 `p2-complete`。

### 16.1 18 个单元交付矩阵

| 批次 | 单元 | 正式名 | 业务域 | 完成版本（后端 / 前端合并提交） | 后端服务 | 前端入口 |
| --- | --- | --- | --- | --- | --- | --- |
| 一 · 制造 | P2-01 | MOM-05 工艺与 BOM | 制造 | `3ead882` / `e6cf5e5` | `fl-biz-mom`（8098） | `/apps/mom?tab=bom` |
| 一 · 制造 | P2-02 | MOM-01 生产计划与排程 | 制造 | `3ead882` / `e6cf5e5` | `fl-biz-mom`（8098） | `/apps/mom?tab=planning` |
| 一 · 制造 | P2-03 | MOM-02 生产执行 | 制造 | `48cacf2` / `3f421ce` | `fl-biz-mom`（8098） | `/apps/mom?tab=execution` |
| 一 · 制造 | P2-04 | MOM-03 质量管理 | 制造 | `48cacf2` / `3f421ce` | `fl-biz-mom`（8098） | `/apps/mom?tab=quality` |
| 一 · 制造 | P2-05 | MOM-04 设备与 TPM | 制造 | `48cacf2` / `3f421ce` | `fl-biz-mom`（8098） | `/apps/mom?tab=equipment` |
| 二 · 财务与合同 | P2-06 | FIN-02 商旅与差旅 | 财务 | `e966ee2` / `dc6d300` | `fl-biz-fin`（8088） | `/apps/fin?tab=travel` |
| 二 · 财务与合同 | P2-07 | FIN-06 资金与银企 | 财务 | `e966ee2` / `dc6d300` | `fl-biz-fin`（8088） | `/apps/fin?tab=treasury` |
| 二 · 财务与合同 | P2-08 | FIN-09 集团合并 | 财务 | `e966ee2` / `dc6d300` | `fl-biz-fin`（8088） | `/apps/fin?tab=consolidation` |
| 二 · 财务与合同 | P2-09 | GRC-02 法务与诉讼 | 合同 | `0d4a4fb` / `d6c444f` | `fl-biz-grc`（8091） | `/apps/grc?tab=legal` |
| 二 · 财务与合同 | P2-10 | GRC-03 内控与审计 | 合同 | `0d4a4fb` / `d6c444f` | `fl-biz-grc`（8091） | `/apps/grc?tab=audit` |
| 三 · 供应链与客户 | P2-11 | SCM-04 物流与运输 | 供应链 | `f6e3101` / `909775d` | `fl-biz-scm`（8094） | `/apps/scm?tab=logistics` |
| 三 · 供应链与客户 | P2-12 | SCM-05 需求计划与补货 | 供应链 | `f6e3101` / `909775d` | `fl-biz-scm`（8094） | `/apps/scm?tab=replenishment` |
| 三 · 供应链与客户 | P2-13 | CRM-05 售后服务与工单 | 客户 | `001db04` / `aa02f15` | `fl-biz-crm`（8095） | `/apps/crm?tab=service` |
| 三 · 供应链与客户 | P2-14 | CRM-06 渠道与经销 | 客户 | `001db04` / `aa02f15` | `fl-biz-crm`（8095） | `/apps/crm?tab=channel` |
| 四 · 通用智能 | P2-15 | HCM-06 培训与学习 | 人力 | `b5bd2ee` / `32a9ecb` | `fl-biz-hcm`（8087） | `/apps/hcm?tab=training` |
| 四 · 通用智能 | P2-16 | EAM-02 设施与空间 | 资产 | `7a45972` / `32b137b` | `fl-biz-eam`（8089） | `/apps/eam?tab=facility` |
| 四 · 通用智能 | P2-17 | OAC-03 行政服务 | 协同 | `82a5b09` / `0118785` | `fl-biz-oac`（8093） | `/apps/oac?tab=admin` |
| 四 · 通用智能 | P2-18 | DAI-04 智能预测与 AI 应用 | 智能 | `p2-complete`（`ffbbb54` / `dd7ab23`） | `fl-biz-ai`（8099） | `/apps/ai?tab=forecast｜risk｜audit｜assistant` |

DAI-04 交付内容：新服务 `fl-biz-ai`（8099、库 `fl_ai`、21 个接口、15 张表、5 类事件）、微应用 `frontend/apps/ai-app`（5187，四个页签）、工作台四个应用入口（智能预测 / 风险预警 / 智能审单 / 智能问答）。Flyway 编号按集成基线顺延避让：工作台 `V30__ai_apps.sql`、IAM `V35__ai_permissions.sql`（脚本内容与 AI 包一致）。

### 16.2 服务端口表

| 服务 | 端口 | 说明 |
| --- | --- | --- |
| `fl-gateway` | 8080 | 用户端网关（`/api/**` 统一入口，`/api/ai/**` → 8099） |
| `fl-mid-iam` | 8081 | 身份与权限（含 `ai:forecast:*`、`ai:risk:read`、`ai:audit:*`、`ai:assistant:ask`） |
| `fl-mid-tenant` | 8082 | 租户与订阅 |
| `fl-mid-authz` | 8083 | 数据权限与策略 |
| `fl-mid-audit` | 8084 | 审计留痕 |
| `fl-biz-expense` | 8085 | 费用 |
| `fl-biz-workbench` | 8086 | 工作台聚合（应用清单 54 已订阅 + 2 未开通） |
| `fl-biz-hcm` | 8087 | 组织人事（含培训与学习） |
| `fl-biz-fin` | 8088 | 财务会计（含商旅 / 资金 / 合并） |
| `fl-biz-eam` | 8089 | 固定资产（含设施与空间） |
| `fl-admin-gateway` | 8090 | 管理端网关 |
| `fl-biz-grc` | 8091 | 合同全生命周期（含法务 / 内控审计） |
| `fl-biz-pay` | 8092 | 薪酬与个税 |
| `fl-biz-oac` | 8093 | 协同办公（含行政服务） |
| `fl-biz-scm` | 8094 | 供应链（含物流 / 补货） |
| `fl-biz-crm` | 8095 | 客户域（含服务工单 / 渠道经销） |
| `fl-biz-pm` | 8096 | 项目域 |
| `fl-biz-bi` | 8097 | 数据域 |
| `fl-biz-mom` | 8098 | 制造域 |
| `fl-biz-ai` | 8099 | 智能域（预测 / 风险 / 审单 / 问答） |

### 16.3 微应用入口表

| 微应用 | 端口 | 入口 |
| --- | --- | --- |
| 统一工作台 | 5173 | `http://localhost:5173`（/apps/{hcm,fin,eam,grc,pay,oac,scm,crm,pm,bi,mom,ai}） |
| 管理端 | 5174 | `http://localhost:5174` |
| 费用 | 5175 | `/apps/expense` |
| 组织人事 | 5176 | `/apps/hcm?tab=training`（P2 新增） |
| 财务会计 | 5177 | `/apps/fin?tab=travel｜treasury｜consolidation`（P2 新增） |
| 固定资产 | 5178 | `/apps/eam?tab=facility`（P2 新增） |
| 合同全生命周期 | 5179 | `/apps/grc?tab=legal｜audit`（P2 新增） |
| 薪酬与个税 | 5180 | `/apps/pay` |
| 协同办公 | 5181 | `/apps/oac?tab=admin`（P2 新增） |
| 供应链 | 5182 | `/apps/scm?tab=logistics｜replenishment`（P2 新增） |
| 客户域 | 5183 | `/apps/crm?tab=service｜channel`（P2 新增） |
| 项目域 | 5184 | `/apps/pm` |
| 数据域 | 5185 | `/apps/bi?tab=dashboard｜analysis｜metric` |
| 制造域 | 5186 | `/apps/mom?tab=bom｜planning｜execution｜quality｜equipment`（P2 新增） |
| 智能域 | 5187 | `/apps/ai?tab=forecast｜risk｜audit｜assistant`（P2 新增） |

### 16.4 测试与冒烟计数

| 项目 | 结果 |
| --- | --- |
| 后端 `mvn -B test` | 23 个模块 **584 个用例全部通过**（其中 `fl-biz-ai` 39 个） |
| 前端单元测试 | 工作台 53 + 微应用 770（hcm 110 / fin 139 / eam 102 / oac 81 / crm 79 / scm 56 / grc 53 / ai 45 / mom 35 / pm 26 / bi 24 / pay 20） |
| 前端构建 | `npm install` + `npm run build` 全部工作区产物构建成功（`frontend/apps/ai-app` ESM 372.10 kB） |
| 工作台应用计数 | 已订阅 54 + 未开通 2 = 56 个清单项；订阅一个未开通项后已订阅 55 |
| 冒烟 `scripts/ci/smoke-test.py` | H2 与 `postgres` profile 均 **388 项断言全绿**（智能域新增 24 项，含四个入口启动与跨租户隔离） |

智能域真实模式浏览器走查（租户管理员 `tenantadmin` / `tnt_demo`）：预测页「手动重算」生成新批次并回显回测准确率 99.272%（MAPE 0.728%）、置信区间；风险页流失分层「高 2 / 中 1 / 低 1」与四类特征贡献；异常检测 4 个事件（P1/P2、已确认/待确认）；审单抽屉命中规则与证据、建议动作确认后出队并写入审计留痕；问答返回带数值的答案与 3 项来源/口径引用，未知主体返回 `NO_DATA`。

### 16.5 主要已知缺口

| 优先级 | 缺口 | 影响与后续 |
| --- | --- | --- |
| P1 | 契约未提供风险跟进写入端点，真实模式下「记录跟进」禁用 | 跟进记录由 CRM 客户成功流程维护；如需闭环需后端补 `POST /risk/churn/{id}/follow-ups` |
| P1 | 契约无异常事件详情与观测序列端点，前端按列表缓存展示 | 详情以「实际 / 期望 / Z 分数」单点对比替代历史曲线；后端补序列查询后可恢复折线图 |
| P1 | 审单无批量复核端点，批量按单笔逐条提交 | 请求数随勾选数线性增长；状态已流转单据跳过并回显原因 |
| P1 | 审单列表不返回命中规则明细 | 列表「命中规则」显示「命中待查」，需进详情查看 |
| P2 | 流失契约未下发 ARR、负责人、合约到期、健康分、NPS | 对应列与详情位显示「—」，以订单频次 / 金额 / 投诉工单等契约字段替代 |
| P2 | 问答每次提问为独立记录，无多轮会话上下文 | 历史会话按单条问答回放；追问不继承上文 |
| P2 | 预测结果不含同比、RMSE 与区间覆盖率 | 前端显示「—」，不虚构指标 |
| P2 | 冒烟脚本重复执行会因计数与状态断言累积失败 | 与 P1 一致的已知限制，需每次重建库或脚本内置清理 |

### 16.6 产品矩阵结论

P0 8 个单元 + P1 21 个单元 + P2 18 个单元 = **47 个单元全部落地**，覆盖「微服务中台 + 业务域产品矩阵 + 开放 API 生态」三层架构：20 个后端服务、18 个前端入口（工作台 + 管理端 + 16 个微应用）、15 份 OpenAPI 契约与统一工作台单一入口。后续迭代以补齐 16.5 缺口、扩大真实模式联调覆盖面与等保三级整改为主线。

---

## 17. 性能压测与容量（P3）

本轮针对 `docs/architecture/04-性能指标与SLO.md` 的阈值（读 P95 ≤ 200ms、写 P95 ≤ 500ms、网关自身开销 P99 ≤ 10ms）做**可复现的单实例压测**，
完整文档见 [`docs/perf/`](docs/perf/README.md)，HTML 报告见 [`docs/perf/report.html`](docs/perf/report.html)。

### 17.1 一条命令重跑

```bash
# 1) 环境：PostgreSQL 16（max_connections=600）+ 12 个后端服务 + 网关 8080
FL_HCM_PORT=8187 FL_FIN_PORT=8188 bash scripts/perf/up.sh     # 8087/8088 被占用时的端口覆盖
# 2) 数据：1 万员工 / 5 万待办 / 5 万消息 / 2 万凭证 / 4 万分录 / 1 万报销 / 1 万库存流水
python3 scripts/perf/seed.py --reset
# 3) 压测：每个场景前自动重置数据（读写隔离），逐档定长稳态
docs/perf/run-scenarios.sh baseline --reseed
# 4) 报告
python3 docs/perf/report.py --baseline docs/perf/results/baseline --after docs/perf/results/after \
  --out docs/perf/report.html
```

### 17.2 场景与阶梯

| 类别 | 场景 | 阶梯（VU × 稳态） |
| --- | --- | --- |
| 读 | `read-mix`（10 类读请求加权混合） | 10/50/100/200 × 180s |
| 读 | `workbench`、`hcm`、`fin`、`scm`、`bi`、`auth` | 10/50/100 × 90~120s |
| 写 | `write-mix`（报销提交 / 审批 / 预测） | 10/50/100/200 × 180s |
| 写 | `approve`、`mom-mrp` | 50 × 150s / 2·5·10·20 × 60~90s |

### 17.3 结论摘要

- **单实例读侧已在 10 VU 饱和**：混读吞吐约 38 rps，P95 从 694ms（10 VU）劣化到 17.3s（200 VU），瓶颈是 CPU 与高成本聚合查询，不是连接数。
- **写侧**：报销提交 184 rps、P50 416ms；待办审批与 AI 预测在新一轮并发下暴露两个并发缺陷（批次号 `COUNT+1` 撞号、幂等插入导致事务 aborted），已列入缺陷清单。
- **优化 5 处热点**（工作台统计聚合、财务报表双扫、HCM 全量姓名快照 + 模糊检索、MRP 物料 N+1、BI 刷新重复取数），改前/改后同场景数据见报告。
- **不能外推**：沙箱为「压测机 + 13 个 JVM + 单库同机 5 vCPU」，与生产的分布式形态差异巨大；5 万 QPS / 10 万并发的结论必须由生产集群压测给出，容量模型与生产压测方案见 `docs/perf/05-容量模型与生产压测方案.md`。

---

## 18. 等保三级合规（`p3-compliance` → `p4-compliance-final`，2026-12-20）

本节对应 P47 交付：以 `p2-complete`（`fd29ab3`）为基线，对 GB/T 22239-2019 第三级十大类控制项做测评前差距评估，并落地可执行的技术加固与制度模板。
**现行结论（V3.2，`p4-identity-final` @ `7219388`）：技术证据包 20 项 0 FAIL / 0 SKIP（含 3 项身份类实录），可以约测评机构，技术侧已不阻塞进场；
剩余为全员双因子（CE-05）、TDE/国密、制度签发与定级备案，详见 [`docs/compliance/15-身份类缺口闭环报告.md`](docs/compliance/15-身份类缺口闭环报告.md) 与 [`docs/compliance/07-管理层一页结论.md`](docs/compliance/07-管理层一页结论.md)。**

### 18.1 交付物

| 文件 | 内容 |
| --- | --- |
| [`docs/compliance/README.md`](docs/compliance/README.md) | 合规交付包索引与阅读路径 |
| [`docs/compliance/01-等保三级差距评估报告.md`](docs/compliance/01-等保三级差距评估报告.md) | 101 个控制点逐项评估、12 项重点能力核实、文档偏差、送测可行性 |
| [`docs/compliance/02-控制项对照表.md`](docs/compliance/02-控制项对照表.md) / [`.csv`](docs/compliance/02-控制项对照表.csv) | 控制项对照表（CSV 可直接导入 Excel） |
| [`docs/compliance/03-整改清单.md`](docs/compliance/03-整改清单.md) | P0 18 项 / P1 15 项 / P2 6 项，含人日、验收、24 项缺失证据 |
| [`docs/compliance/04-测评前T-30-T-14-T-7行动清单.md`](docs/compliance/04-测评前T-30-T-14-T-7行动清单.md) | 倒排 30 天行动与 Go/No-Go 门槛 |
| [`docs/compliance/05-技术加固/`](docs/compliance/05-技术加固/README.md) | Nginx TLS/安全头、PostgreSQL 审计与留存、备份恢复、密钥清单、日志脱敏 |
| [`docs/compliance/06-制度模板/`](docs/compliance/06-制度模板/README.md) | 制度、人员、建设运维、应急预案、演练记录模板（标注签署/盖章） |
| [`docs/compliance/07-管理层一页结论.md`](docs/compliance/07-管理层一页结论.md) | 管理层决策用一页纸 |

### 18.2 评估结论摘要

| 指标 | 结果（V3.1，`5612695`） |
| --- | --- |
| 控制点 | 101（已实现 11 / 部分实现 41 / 未实现 37 / 依赖客户侧 12） |
| 缺口归因 | 技术缺口 42 / 缺证据 33 / 客户侧 15 |
| 技术证据 | `08-送测证据包/20261219T201024Z-5612695`：17 项 0 FAIL / 0 SKIP（646 用例、392 冒烟、RLS 99.7%、审计锚定与区间比对、MFA 与三员实录） |
| 已有强项 | PostgreSQL RLS 385/386（99.7%）、平台三员互斥与财务三权分离、审计哈希链 + 日终签名锚定 + WORM 归档、服务间令牌 + nonce、KMS 与 SM3/SM2、MFA 强制与令牌即时吊销 |
| 主要缺口 | 演示账号与共享口令（CE-10）、登录失败锁定（CE-04）、口令历史与 90 天更换（CE-03）、全员双因子、TDE、WAF/IDS、集中告警、制度签发与定级备案 |
| 送测准备度 | **可约（最早 2026-12-22 提交预约）**；进场窗口建议 2027-01-19 之后，前置条件见 `07` 第 4 章 |

### 18.3 本次新增的技术资产（业务语义不变）

| 文件 | 说明 |
| --- | --- |
| `backend/platform/audit/src/main/resources/db/postgresql/V101__audit_immutable.sql` | 审计表只追加：禁止 UPDATE/DELETE/TRUNCATE（仅 PostgreSQL profile） |
| `backend/platform/audit/src/test/java/com/fenglin/cloud/audit/AuditImmutabilityMigrationTest.java` | 迁移契约测试 |
| `scripts/ops/backup/pg-backup.sh`、`pg-restore.sh` | 备份（校验/加密/保留/异地）与恢复（预检/护栏/计时） |
| `scripts/compliance/check-hardcoded-secrets.sh` | 硬编码密钥/默认口令扫描，`--strict` 可作 CI 门禁 |
| `docs/compliance/05-技术加固/nginx/*` | 私有化 HTTPS、TLS 1.2/1.3、HSTS、CSP、安全头、登录限速 |
| `docs/compliance/05-技术加固/postgres/*` | PostgreSQL 审计日志、180 天轮转、篡改核查 SQL |

### 18.4 本地验证

```bash
# 硬编码密钥/默认口令（基线 fd29ab3 实测 80 处命中）
./scripts/compliance/check-hardcoded-secrets.sh

# 脚本语法
bash -n scripts/ops/backup/pg-backup.sh scripts/ops/backup/pg-restore.sh \
        scripts/compliance/check-hardcoded-secrets.sh

# 审计只追加（需 PostgreSQL profile 且已执行 Flyway V101）
psql -d fl_audit -f docs/compliance/05-技术加固/postgres/audit-immutability-check.sql
```

> 本次未修改任何业务接口、状态机与前端逻辑；`V101` 仅新增触发器/注释，H2 本地测试不加载该目录。生产启用前请按 `docs/compliance/03-整改清单.md` 的 P0-01~P0-18 顺序执行，并先在预发验证。

### 18.5 P3 安全底座实施说明（`p3-security`，2026-12-19）

本节基于 `p3-baseline`（`788629f`）只落地等保 P0 中与“安全底座”相关的项，不涉及制度模板与客户侧事项，
不改动业务语义与既有接口契约（仅新增审计校验/检索/导出接口）。

#### 18.5.1 传输加密（P0-07 技术部分）

| 变更 | 文件 |
| --- | --- |
| 网关可启用 HTTPS，证书路径/口令全部可配，缺失即失败 | `backend/platform/gateway/src/main/resources/application.yml`、`TlsConfigurationGuard.java` |
| TLS 1.2/1.3、AEAD 套件、HSTS、CSP、X-Frame-Options、nosniff、Referrer-Policy、80→443、登录限速 | `deploy/nginx/fenglin-tls.conf.template`、`deploy/nginx/fenglin-proxy.conf` |
| 本地开发保留 HTTP，但 compose 端口只绑定 `127.0.0.1`；生产用 `--profile tls` 起 Nginx 入口 | `deploy/docker-compose.yml`、`deploy/nginx.conf` |
| 私有化 k8s：Secret/ConfigMap/Ingress TLS/NetworkPolicy/PostgreSQL（ClusterIP） | `infra/manifests/k8s/` |

启用方式：`FL_TLS_ENABLED=true` + `FL_TLS_KEY_STORE` / `FL_TLS_KEY_STORE_PASSWORD`（网关直连 TLS），
或使用 Nginx/Ingress 终止 TLS。两种模式均不允许把明文入口暴露到集群/主机外。

#### 18.5.2 密钥与凭据（P0-09 技术部分）

- 删除 JWT、数据库口令等全部默认值：`${FL_JWT_SECRET:}`、`${FL_DB_PASSWORD:}`；缺失或弱值由
  `SecretPolicy` / `SecurityBootstrapEnvironmentPostProcessor` 在容器刷新前 fail-fast，报错只提示变量名。
- JWT 支持 `kid` + `FL_JWT_PREVIOUS_SECRETS` 双密钥并存轮换；签发始终使用主密钥。
- MFA 动态口令种子改为 AES-256-GCM 字段加密（`TotpSecretCipher`），盐来自 `FL_CRYPTO_SALT`。
- `scripts/compliance/check-hardcoded-secrets.sh --strict` 接入 CI（`.github/workflows/ci.yml`）；
  现有命中已清零：生产默认值全部移除，测试固定值/合规文档/dev-only 演示值在
  `scripts/compliance/secret-scan-allowlist.txt` 逐条登记。

#### 18.5.3 审计可信与覆盖（P0-04/05/06）

| 能力 | 实现 |
| --- | --- |
| 每条审计记录含 `chain_scope/chain_seq/prev_hash/record_hash`，按租户 SHA-256 串行 | `V102__audit_hash_chain.sql`、`AuditIngestService` |
| 链校验接口与篡改检测测试 | `GET /api/audit/chain/verify`、`AuditHashChainTest` |
| 管理端审计检索与 CSV 导出（含哈希列，UTF-8 BOM） | `GET /api/audit/search`、`GET /api/audit/export` |
| 180 天留存与受控归档（归档边界强校验、批次留痕） | `V103__audit_retention.sql`、`scripts/compliance/audit-archive.sh` |
| OAC 公告/文档/会议/任务/档案/知识/行政变更类操作全覆盖 | `OacAudit` + 13 个写服务 + `OacAuditCoverageTest` |
| 全链校验运维脚本 | `scripts/compliance/audit-verify.sh` |

审计留存与归档的操作步骤、容量估算与故障处置见
[`docs/compliance/05-技术加固/审计留存与归档手册.md`](docs/compliance/05-技术加固/审计留存与归档手册.md)。

#### 18.5.4 配置基线

新增 [`docs/compliance/05-技术加固/安全配置基线.md`](docs/compliance/05-技术加固/安全配置基线.md)，
覆盖网关、Nginx、PostgreSQL、JVM、容器五类配置，每项标注等保控制点编号与核对命令，
供私有化交付直接复用。

#### 18.5.6 本轮验证结果

| 验证项 | 命令 | 结果 |
| --- | --- | --- |
| 后端全量测试 | `mvn -B test` | 249 个测试类、593 用例，0 失败 / 0 错误 / 0 跳过 |
| 前端构建 | `npm run build` | workbench / admin / expense-app 均构建成功 |
| 密钥扫描 | `scripts/compliance/check-hardcoded-secrets.sh --strict` | PASS（0 命中） |
| H2 冒烟 | `scripts/ci/smoke-test.py`（默认 profile） | 全部用例通过 |
| PostgreSQL 冒烟 | `SPRING_PROFILES_ACTIVE=postgres scripts/ci/smoke-test.py` | 全部用例通过；`V102/V103/V36` 迁移成功 |
| 审计链校验 | `GET /api/audit/chain/verify` | `tnt_demo` / `tnt_second` / `__platform__` 三条链均 valid |
| 归档保护 | `fl_audit_archive(now()-30d, ...)` | 正确拒绝（保留期不足 180 天） |

#### 18.5.7 迁移与兼容

- 新增迁移：`backend/platform/audit` 的 `db/migration/V102__audit_hash_chain.sql`（H2/PG 通用）、
  `db/postgresql/V103__audit_retention.sql`（仅 postgres profile）。
- 未改动 AI/SCM/BI/MOM 与 eventbus 模块的迁移号段，避免与并行缺陷修复分支冲突。
- 历史审计记录 `chain_seq` 为 NULL，校验报告计入 `legacyRows`，不参与链计算，无需回填。
- 本地启动脚本在未注入密钥时生成一次性随机密钥，仅当次运行有效；生产必须显式注入。

---

## 19. P3 阶段性收口（`p3-hardening`，2026-12-19）

`p3-hardening` 把 P3 的两条并行整改分支合并为统一基线，并完成合并后的全量回归、复压与合规复核。

| 项 | 内容 |
| --- | --- |
| 基线 | `p3-baseline` = `788629f`（树 `6e3cab6`） |
| 入线分支 | `p3-security` = `556f914`（安全底座：TLS/密钥/审计链/OAC 78 埋点）、`p3-fix-defects` = `aed4d49`（D1~D5 + 5 处幂等修复 + `scm.yaml 0.2.0`） |
| 合并方式 | 两次 `git merge --no-ff`（`fff5a79`、`b963e7b`），文件级零重叠、零冲突，两条历史完整保留；分支与标签 `p3-hardening` **未 push** |
| 迁移 | 新增 audit `V102/V103`、IAM `V36`、AI `V4/V102`、MOM `V6/V102`；18 个模块逐库扫描**无撞号**，两个 profile 全部迁移成功。存量库升级需注意基础表迁移低号段与 `V100+` RLS 迁移的 out-of-order 问题（见 `docs/perf/07` §2.4） |
| 验证 | `mvn -B test` 605 用例 0 失败（255 类，1 个 PG 专用用例跳过）；`npm run build` 15 个工作区成功；H2 与 PostgreSQL 冒烟各 **391/391**；密钥扫描 PASS；审计链 3 个作用域 172 条全部 valid（含不可篡改触发器与归档边界拒绝实测） |
| 复压 | AI 200 并发 P95 2,329 ms（0% 错误）、SCM 库存 8.4 KB/请求 P95 230 ms、BI 50 并发 P95 1,545 ms（原 OOM）、MRP 6 并发 P95 4,239 ms —— 与 P49 持平或更优，安全改动未造成性能回退 |
| 合规 | 按 `docs/compliance/02-控制项对照表.csv` 复核 8 个被改动控制点：已实现 / 部分实现 / 未实现 / 依赖客户侧 = **4 / 39 / 46 / 12**（基线 4/33/52/12）；仍**不具备送测条件**，剩余 32 项 P0 缺口与 12 项客户侧事项见报告 |
| 报告 | [`docs/perf/07-P3-hardening收口报告.md`](docs/perf/07-P3-hardening收口报告.md)（含合并/迁移处理、验证计数、复压数据、缺口与下一步建议） |

本轮验证中还修复了 3 个合并后才暴露的问题：审计哈希链在 PostgreSQL 下因纳秒/微秒精度不一致导致的**全链校验误报篡改**（已加回归用例）、
合并树上的**密钥扫描门禁变红**、以及复压/本地文档命令在“密钥必填 + 口令强度”新基线下的**启动失败**。
本地 PostgreSQL 验证的口令需满足安全基线（≥12 字符、不得命中历史默认值），示例统一为 `FlPerf#2026pg`。

## 20. P4 发布门禁修复（`p4-gate`，2026-12-20）

五项发布门禁在 `p4-release`（`1768268`）上逐项修复，目标是让 P4 具备**试点部署**条件；
只做这五项，未做顺手重构。完整分析、执行计划与证据见
[`docs/perf/11-发布门禁修复报告.md`](docs/perf/11-发布门禁修复报告.md)。

| 门禁 | 改动 | 结果 |
| --- | --- | --- |
| 1 · Outbox 排空 | 单领取线程 + N 个按 `hash(tenant_id)` 分片的投递线程（有界队列回压）、批量 `markSent`、stale 回收独立周期+限额、`workers/batch-size/poll-interval/recover-interval` 参数化、审计投递加 5s 超时 | 10 万条 **26s 排空 = 3,846 事件/s**（4 分片，0 失败），达标 ≥2,000/s |
| 2 · token-status | 默认 `cache-ttl-ms=1000`（硬上限 5s）、缓存版本比对、IAM 吊销纪元 500ms 轮询主动失效、IAM 异常 fail-closed | 停用/改密/改角色 **≤1s 生效**；报销 200 VU 833 → **496ms** |
| 3 · 报销列表分页 | `page/size`（默认 20、上限 100）+ `items/total/page/size/pages`，契约/前端/冒烟同步，`V101` 索引 | 5 万行不再全表返回；`size>100`、`page<1` → 400 |
| 4 · 工作台/财务读 SLO | 工作台：聚合合并 + 数据版本化读缓存（写即失效、单飞防击穿）+ trgm/版本索引 + gzip；财务：期初/发生额聚合缓存（`MAX(updated_at)` 版本键、单飞）+ `V105` 索引 + 池 30 + gzip | 财务 50 VU **704 → 147ms**、100 VU 尾延迟 13.3s → **345ms**；工作台 50 VU **626 → 269ms**（10 VU 34ms，50 VU 受整机 CPU 限制，见报告 §5.4） |
| 5 · MRP / 报销 200 VU | 报销：HCM/审批人解析移出事务（不再持连接等 HTTP）；MRP：响应不再回表重读 2,000+ 行 | 报销 200 VU 833 → **496ms** ✅；MRP 6 VU 598 → 687ms ❌（租户锁串行 + 结果表累积，后续异步化/明细分页，见报告 §6.2） |

- 迁移号：expense `V101`、workbench `V102/V103`、fin `V105`（各模块当前最大号 +1；BI 未动，下一可用 `V111`）。
- 验证：`mvn -B clean test` **646/0/0/1**、`npm run build` 15 个工作区、H2 全栈冒烟全通过、
  PG 压测栈接口抽查通过、`collect-evidence.sh` **14 PASS / 1 FAIL（WORM 未启用）/ 2 SKIP（MFA、三员实录）**。
- 新增压测脚本：`scripts/perf/outbox-drain.sh`（配套 `scripts/perf/event-stub.py` 裸 TCP 订阅桩，
  避免 Python `http.server` 的 keep-alive 延迟把排空测成假值）。
- 复压原始数据：`docs/perf/results/p54-gate/`。

---

## 21. 等保三级送测准备度收口（`p4-compliance-final`，2026-12-20）

在 `p4-gate`（`5612695`）基础上只做“送测准备”相关的事：清掉证据包唯一 FAIL、重数控制项、补齐约测材料、给出可约/不可约结论。
分支 `p4-compliance-final`（未 push），完整结论见 [`docs/compliance/13-送测准备度收口报告.md`](docs/compliance/13-送测准备度收口报告.md)。

### 21.1 证据包：17 项 0 FAIL / 0 SKIP

上一轮 `collect-evidence.sh` 为 14 PASS / 2 SKIP / 1 FAIL。本轮按生产配置在取证环境启用审计锚定并重采：

| 项 | 上轮 | 本轮 | 做法 |
| --- | --- | --- | --- |
| 14 审计 WORM 与锚定 | **FAIL**（锚定表 0 行，篡改测试空跑） | **PASS** | `FL_AUDIT_ANCHOR_SCHEDULED=true` + `FL_AUDIT_ANCHOR_DIR`；锚定 3 条（3 个作用域，HMAC-SHA256/k1/64 字节签名）；UPDATE/DELETE/TRUNCATE 均被“只允许追加”拒绝；`/api/audit/anchor/verify` 区间比对全部 `anchorMatched=true`；JSONL 归档 3 行并给出 SHA256 |
| 12 MFA 接口实录 | SKIP | **PASS** | 以 `FL_MFA_ENABLED=true`/`FL_MFA_REQUIRED_FOR_ADMIN=true` 启动，用专用取证账号走完绑定→激活→挑战→换令牌（实测结论：动态码**未**做 counter 防重放，已如实写入 CE-05 差距） |
| 14 三员实录 | SKIP | **PASS** | PostgreSQL+RLS 下运行 `verify-three-admins.py`，40 项全通过（首次改密、MFA、控制台分离、越权 403、KMS 轮换、锚定与区间校验） |

采集脚本同时增强：`14` 段落新增“签名/算法/密钥 ID”“区间比对接口”“归档 SHA256”三项判定（缺一即 FAIL，不允许文档代替实现），
并在每个证据目录生成 `00-证据项清单.csv`（逐项状态 + 文件 SHA256 + 采集时间 + 环境 + 代码 SHA + 复现命令），保持递归 `99-SHA256SUMS.txt`。

产物：`docs/compliance/08-送测证据包/20261219T201024Z-5612695/`（PostgreSQL 17.12、非超级用户、`FL_RLS_ENABLED=true`、MFA 强制、服务间认证开启、KMS 文件密钥库 600、锚定归档开启）。

### 21.2 控制项重数：11 / 41 / 37 / 12

只按证据升级，不因“写了文档”升级。3 项从“部分实现”升为“已实现”：

| 控制点 | 证据 |
| --- | --- |
| CE-09 职责分离 | `PlatformRoles` 互斥权限组 + 授权变更拦截 + 登录 403 + 接口二次校验 + 40 项实录 |
| CE-11 审计覆盖 | 14/14 业务域接入 + PAY/EXPENSE/BI 覆盖测试 + 身份/密钥类事件 |
| CE-31 会话管理 | 30 分钟超时 + `token_version` 即时吊销 + 网关 1s 缓存/500ms 纪元（默认启用） |

未升级的保持原判：CE-02/03/04（口令历史、定期更换、失败锁定）、CE-05（员工单因素、动态码可重放）、CE-10（演示账号仍在种子迁移）、CE-23（TDE 未启用）、MM-09（无认证密码产品）。
CE-13/CE-34 原本已实现，本轮只是把证据做厚。（CE-02/03/04/10 已在 §22 按新证据升为“已实现”，本节为 V3.1 时点口径。）

### 21.3 新增与更新的材料

| 文件 | 变化 |
| --- | --- |
| `docs/compliance/14-试点环境部署清单.md` | **新增**：安全基线、TLS、KMS、RLS、MFA、审计锚定、备份策略、性能复测项与验收签字表 |
| `docs/compliance/13-送测准备度收口报告.md` | **新增**：本轮收口结论、可约判断、最早预约日与前置条件 |
| `docs/compliance/02-控制项对照表.md` / `.csv` | 状态重算，md 改为与 CSV 同源生成，避免两份口径漂移 |
| `docs/compliance/01/04/07/10/11` | 结论、行动清单、台账、材料索引按 V3.1 重写 |

### 21.4 性能未达标项（不美化）

| 场景 | 目标 | 实测 | 处置 |
| --- | --- | ---: | --- |
| 工作台 50 VU P95 | ≤200 ms | **269 ms** | 试点 ≥8 vCPU 复测，或拆读节点/预聚合 |
| MRP 6 VU P95 | ≤500 ms | **687 ms** | 异步化 + 明细分页 + 表分区后再承诺 SLO |

两项均写入 `14-试点环境部署清单.md` §7「试点前确认项」，送测材料不得写“已达标”。

### 21.5 可约结论

**可约**：最早 2026-12-22 提交预约；进场窗口建议 2027-01-19 之后。不可约的只有“现在进场”——当时三项身份类技术缺口与备案/制度签发未闭合，
现在进场大概率开 3~5 项不符合。唯一不受工程进度控制的外部阻塞是**定级备案受理凭证**。
（三项身份类缺口已在下一章闭环，本节的“未闭合”判断以 V3.1 为准。）

## 22. 身份类缺口闭环（`p4-identity-final`，2026-12-20）

上一轮把 CE-10（演示账号与共享口令）、CE-04（登录失败锁定）、CE-03（口令历史与 90 天更换）留作**负面证据**；
本轮把这三类（四个控制点）真正实现并用运行时实录替换，未 push。完整说明见
[`docs/compliance/15-身份类缺口闭环报告.md`](docs/compliance/15-身份类缺口闭环报告.md)。

### 22.1 CE-04 登录失败处理

- 连续 5 次口令错误 → 锁定 15 分钟；参数 `fl.identity.login.max-failures` / `lock-minutes`，可用
  `FL_LOGIN_MAX_FAILURES` / `FL_LOGIN_LOCK_MINUTES` 覆盖；
- 锁定判定发生在口令校验**之前**，锁定期间即使口令正确也返回 `401 FL100401` + `用户名或密码错误`，
  与“账号不存在”完全同一话术，不可据此枚举账号；
- 窗口到期首次登录自动解锁并写 `AUTH_ACCOUNT_UNLOCKED`；达阈值写 `AUTH_ACCOUNT_LOCKED`；
  管理端新增 `POST /api/admin/console/users/{userId}/unlock`（`admin.user.write`）手工解锁并写 `ADMIN_CONSOLE_USER_UNLOCK`。

### 22.2 CE-03 口令历史与最长使用期

- 改密:旧口令校验 → `PasswordPolicy`（≥12 位、≥3 类、禁账号名/弱口令）→ 与当前口令及最近 5 次历史比对（
  `iam_password_history`，`passwordEncoder.matches` 逐条比对）→ 写历史 → 新口令 → `token_version + 1` 吊销旧会话；
- 复用最近 5 次内的口令返回 400；历史表按 `fl.identity.password.history-size` 裁剪；
- 口令超过 90 天（`FL_PASSWORD_MAX_AGE_DAYS`）登录只下发受限改密令牌，不下发访问令牌；
- **到期/首次改密不绕过 MFA**：需改密且需 MFA 时，先完成动态口令挑战才发放改密令牌
  （`PasswordChangeMfaOrderingTest` 断言），管理端登录页已适配“MFA → 改密”两段式。

### 22.3 CE-10 演示账号与明文凭据

- `V106` 把仍使用内置 BCrypt 摘要的种子账号改为不可用占位串 `!seed-credential-disabled` 并置 `must_change_password`；
- 新增 `SeedCredentialBootstrap`：只对仍为占位串的账号注入 `FL_SEED_CREDENTIALS`（`user=pass,...`），注入值必须过口令策略；
  未注入的保持不可登录并告警，全过程审计（不记录口令）；
- `FL_SEED_REQUIRE_CHANGE=true`（生产默认）时注入即要求首次改密；`start-local.sh` 为 10 个演示账号**各自**生成随机口令到
  `.run/local-credentials.env`（600、gitignore），启动输出只给路径；
- `smoke-test.py`、`docs/perf/*` 的口令全部改为从环境/本地文件读取，缺失即失败，不回落默认值；
- `check-hardcoded-secrets.sh --strict` 0 命中，仓库内 `(Admin|User|Tenant)@12345` 0 命中。

### 22.4 重采证据与控制项重数

| 项目 | 结果 |
| --- | --- |
| 证据包 | `docs/compliance/08-送测证据包/20261219T210435Z-7219388/`：**20 项 0 FAIL / 0 SKIP** |
| 新增身份类证据 | `15-登录失败锁定实录.txt`、`16-口令历史与到期改密实录.txt`、`17-演示凭据清理核查.txt` |
| 全量测试 | 273 个测试类 / **652 用例** / 0 失败 / 1 跳过（新增 6 个身份类用例） |
| 冒烟 | PostgreSQL 392/392 |
| 控制项 | **15 已实现 / 38 部分实现 / 36 未实现 / 12 依赖客户侧**；技术缺口 42 → **38**，P0 31 → **27** |

CE-02/03/04/10 四项按证据升为“已实现”，可在 `02-控制项对照表.csv` 的“证据”列直接指到上述证据文件。

### 22.5 参数基线（写进《安全配置基线》§7）

| 参数 | 默认 | 环境变量 |
| --- | --- | --- |
| 最大失败次数 / 锁定时长 | 5 次 / 15 分钟 | `FL_LOGIN_MAX_FAILURES` / `FL_LOGIN_LOCK_MINUTES` |
| 口令历史条数 / 最长使用期 | 5 条 / 90 天 | `FL_PASSWORD_HISTORY` / `FL_PASSWORD_MAX_AGE_DAYS` |
| 种子口令注入 / 强制首次改密 | 空（不可登录）/ true | `FL_SEED_CREDENTIALS` / `FL_SEED_REQUIRE_CHANGE` |

未为本轮“绿灯”削弱任何既有控制：锁定与历史校验叠加在 BCrypt、MFA、`token_version` 之上，旧会话失效与强制改密只增不减。
