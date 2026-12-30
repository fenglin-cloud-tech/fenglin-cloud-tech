# 丰麟云财务（FIN）UI/UX 设计说明

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-FIN-DOC-05 |
| 文档名称 | 丰麟云财务 UI/UX 设计说明（应收看板 / 应付 / 凭证 / 资金 / 支付页签） |
| 基线 | `fenglin-cloud-tech` main `3bc3683` |
| 事实源 | `frontend/apps/fin-app/src/**`（11 页签、9 业务模块、70 个 Vue 单文件组件、28 个前端测试文件）、`frontend/apps/pay-app/src/**`（3 导航组、8 视图、11 个组件、5 个测试文件） |
| 技术栈 | Vue 3 `<script setup>` + Vite；单文件组件；无 UI 框架依赖（自研样式 `styles.css`） |
| 版本 | v1.0.0 |
| 状态 | 已评审 |
| 编写 | 业务域产品经理（与前端负责人核对交互） |

## 目录

- [1. 设计原则](#1-设计原则)
- [2. 信息架构](#2-信息架构)
- [3. 全局交互规则](#3-全局交互规则)
- [4. 应收看板](#4-应收看板)
- [5. 应付页签](#5-应付页签)
- [6. 凭证页签](#6-凭证页签)
- [7. 资金页签](#7-资金页签)
- [8. 支付页签（薪酬与代发）](#8-支付页签薪酬与代发)
- [9. 通用组件与状态表达](#9-通用组件与状态表达)
- [10. 响应式与可访问性](#10-响应式与可访问性)
- [11. 数据加载与性能体验](#11-数据加载与性能体验)
- [12. 前端测试覆盖](#12-前端测试覆盖)
- [13. 变更记录](#13-变更记录)

---

## 1. 设计原则

| 原则 | 落地方式 |
| --- | --- |
| 权限即界面 | 无权限的页签不渲染（`canTab`），无权限的按钮不出现；状态不满足的按钮渲染但禁用并给出原因（`voucherActionState`） |
| 三权可见 | 凭证页显式展示制单/审核/记账三人与时间，操作人相同即禁用对应按钮并提示「制单人不能审核本人凭证」 |
| 状态优先 | 每张单据首列或标题右侧固定状态徽标（`StatusBadge`），配色语义词固定：`gray` 草稿、`warn` 待处理、`info` 进行中、`ok` 完成、`danger` 异常、`copper` 已生成 |
| 金额右对齐 | 所有金额列右对齐，千分位 + 2 位小数（`format.money`），负数红色 |
| 一屏可决策 | 看板首屏只放 4–6 个 KPI + 1 张风险列表 + 1 张趋势，下钻才加载明细 |
| 错误可恢复 | 加载失败统一 `StatusState` 组件，展示标题 + 原因 + 「重试」，不吞错误 |
| 空态有指引 | 空列表给出「下一步做什么」而不是仅「暂无数据」 |
| 审计可见 | 高危操作（红冲、作废、执行付款、申报）二次确认弹窗必须要求填写原因，原因写入 `comment` |

---

## 2. 信息架构

### 2.1 FIN 应用页签（`frontend/apps/fin-app/src/constants.js` TABS）

| 顺序 | 页签 key | 名称 | 所需权限 | 主体组件 |
| --- | --- | --- | --- | --- |
| 1 | `accounts` | 科目表 | `fin:read` | `components/AccountsView.vue` |
| 2 | `vouchers` | 凭证 | `fin:read` | `components/VouchersView.vue` + `VoucherDetail.vue` + `VoucherEditor.vue` |
| 3 | `ar` | 应收与收入 | `fin:ar:read` | `ar/ArView.vue` |
| 4 | `ap` | 应付与结算 | `fin:ap:read` | `ap/ApView.vue` |
| 5 | `budget` | 全面预算 | `fin:budget:read` | `budget/BudgetView.vue` |
| 6 | `tax` | 税务与发票 | `fin:tax:read` | `tax/TaxView.vue` |
| 7 | `travel` | 商旅与差旅 | `fin:travel:read` | `travel/TravelView.vue` |
| 8 | `treasury` | 资金与银企 | `fin:treasury:read` | `treasury/TreasuryView.vue` |
| 9 | `consolidation` | 集团合并 | `fin:consolidation:read` | `consolidation/ConsolidationView.vue` |
| 10 | `periods` | 期间管理 | `fin:read` | `components/PeriodsView.vue` |
| 11 | `reports` | 财务报表 | `fin:report:read` | `components/ReportsView.vue` |

- 支持工作台通过 `?tab=ar|ap|...` 深链进入（`initialTab`），子区段通过 `?asec`、`?psec`、`?bsec`、`?tsec`、`?tvsec`、`?tysec`、`?cnsec` 定位。
- 无任何 `fin:*` 权限时进入 `denied` 模式，整页显示无权限提示。
- 演示模式（`mock=true`）提供 4 个视角：财务主管（`chief`）、制单会计（`maker`）、审核会计（`reviewer`）、只读查看（`readonly`），用于验证同一界面按权限收缩。

### 2.2 视图模式（`permissions.js#resolveViewMode`）

```mermaid
flowchart LR
  A[权限集合] --> B{含任意 fin:*?}
  B -- 否 --> D[denied：整页无权限]
  B -- 是 --> C{写+审+记 三项齐全?}
  C -- 是 --> F[full：全部操作入口]
  C -- 否 --> E{仅 fin:voucher:write?}
  E -- 是 --> M[maker：制单视角]
  E -- 否 --> R{仅 fin:voucher:review?}
  R -- 是 --> RV[reviewer：审核视角]
  R -- 否 --> P{仅 fin:voucher:post?}
  P -- 是 --> PO[poster：记账视角]
  P -- 否 --> RO[readonly：只读]
```

### 2.3 PAY 应用导航（`frontend/apps/pay-app/src/constants.js` NAV_GROUPS）

| 导航组 | 页签 | 名称 | 权限 |
| --- | --- | --- | --- |
| 薪酬核算 | `dashboard` | 薪酬看板 | `pay:read` |
| 薪酬核算 | `payroll` | 工资表 | `pay:read` |
| 薪酬核算 | `wizard` | 算薪向导 | `pay:payroll:run` |
| 薪酬核算 | `bank` | 银行代发 | `pay:read` |
| 薪酬档案 | `profiles` | 员工薪资档案 | `pay:read` |
| 薪酬档案 | `config` | 薪资项目与社保 | `pay:read` |
| 个税与工资条 | `tax` | 个税明细 | `pay:tax:read` |
| 个税与工资条 | `payslips` | 工资条 | `pay:payslip:read` |
| 员工自助（单页模式） | `payslips` | 我的工资条 | `pay:payslip:read`（仅此一项时进入 `self` 模式） |

---

## 3. 全局交互规则

| 场景 | 规则 |
| --- | --- |
| 页签切换 | 保持列表筛选状态；子模块通过 `reloadKey` 递增强制重载（如 `treasury` 的 `refresh()`） |
| 列表分页 | 默认 20 条/页，页大小上限 100；翻页保留筛选条件 |
| 表单校验 | 前后端双校验；前端即时校验金额/税率格式，提交失败展示后端 `message`（中文原文） |
| 二次确认 | 红冲、作废、取消、执行付款指令、纳税申报、关账需确认弹窗；红冲/作废/取消必须填原因 |
| 操作反馈 | 轻提示 `toast`（3.8 s 自动消失，`TreasuryView` 实现）；失败使用红色 toast 且不自动消失 |
| 并发冲突 | 后端返回 409 时提示「数据已变化，请刷新后重试」，并提供「刷新」按钮重新加载详情 |
| 越权 | 后端 403 时提示具体原因（如「制单人与审核人不能为同一人，请由其他财务人员审核」），不静默 |
| 金额输入 | 输入框失焦格式化为 2 位小数；禁止负值（红冲走专门入口） |
| 期间选择 | 顶部全局期间选择器，影响凭证/报表/预算页签；已关账期间在选择器中标注「已关账」并禁止新增 |

### 3.1 凭证按钮可用性矩阵（`voucherActionState`）

| 权限组合 | 凭证状态 | 提交 | 审核 | 记账 | 红冲 | 提示 |
| --- | --- | --- | --- | --- | --- | --- |
| `fin:voucher:write` | DRAFT（本人制单） | ✅ | — | — | — | — |
| `fin:voucher:write` | SUBMITTED | ❌ 禁用 | — | — | — | 「已提交，等待审核」 |
| `fin:voucher:review` | SUBMITTED（非本人制单） | — | ✅ | — | — | — |
| `fin:voucher:review` | SUBMITTED（本人制单） | — | ❌ 禁用 | — | — | 「制单人不能审核本人凭证」 |
| `fin:voucher:post` | REVIEWED（非制单/非审核人） | — | — | ✅ | — | — |
| `fin:voucher:post` | REVIEWED（本人审核） | — | — | ❌ 禁用 | — | 「审核人与记账人不能为同一人」 |
| `fin:voucher:post` | POSTED | — | — | — | ✅ | — |
| 任意 | 期间 CLOSED | 全部禁用 | | | | 「会计期间已关账」 |

> 前端禁用只是体验优化，最终判定在 `FinVoucherService`（403/409/422）。

---

## 4. 应收看板

### 4.1 页面结构（`ar/ArDashboard.vue`）

```mermaid
graph TD
  A[应收看板 ar/ArDashboard] --> B[KPI 区 kpis]
  A --> C[信用风险列表 creditAlerts]
  A --> D[Top 客户 topCustomers]
  A --> E[催收提醒 collectionReminders]
  A --> F[账龄分布 aging]
  A --> G[开票/回款趋势 trend]
```

| 区块 | 数据字段 | 交互 |
| --- | --- | --- |
| KPI | `kpis`（应收余额、本月开票、本月回款、逾期金额、逾期笔数、平均账期等，由 `toArDashboard` 计算） | 点击跳转对应明细列表并带入筛选 |
| 信用风险 | `creditAlerts[]`：客户、额度、敞口、`creditStatus`（`EXCEEDED`/`WARNING`） | `EXCEEDED` 用 `danger`，`WARNING` 用 `warn`；点击进入客户详情 |
| Top 客户 | `topCustomers[]`：客户、应收余额、占比 | 条形按 `barWidth(ratio)` 渲染，最大 100% |
| 催收提醒 | `collectionReminders[]`：发票号、客户、逾期天数、等级、最近催收时间 | 点击打开「记录催收」抽屉 |
| 账龄分布 | `aging[]`：未到期 / 1-30 / 31-60 / 61-90 / 90+ | 五档固定顺序，颜色由浅到深 |
| 趋势 | `trend[]`：`issued` 与 `collected` 双序列 | 柱状对比，`maxTrend` 归一 |

### 4.2 应收子页签（`ar/ArView.vue`）

| 子页签 | 组件 | 主要动作 |
| --- | --- | --- |
| 看板 | `ArDashboard.vue` | 只读 + 下钻 |
| 客户 | `CustomerList.vue`、`CustomerForm.vue` | 新增/编辑客户（信用额度、账期） |
| 发票 | `InvoiceList.vue`、`InvoiceForm.vue`、`InvoiceDetail.vue` | 新建/修改草稿、开票、确认收入、取消、作废、记录催收 |
| 收款 | `ReceiptList.vue`、`ReceiptForm.vue` | 新建收款、收款登记 |
| 核销 | `WriteOffDialog.vue` | 选择发票 + 分配金额（默认按到期日顺序，可手改） |
| 账龄 | `AgingView.vue` | 按客户查看五档账龄 |
| 催收 | `CollectionView.vue` | 催收清单、记录催收 |

### 4.3 关键交互：核销对话框

1. 显示收款单可用余额（`unallocatedAmount`）大字提示。
2. 发票列表仅展示同客户、未结清发票，按到期日升序。
3. 默认自动分配至可用余额用尽；每行金额可编辑，实时校验「不得超过发票未收金额」与「不得超过可用余额」，超限即时红字提示并禁用提交。
4. 提交后刷新收款单与发票状态，并提示「核销成功，本次核销 X 元」。

### 4.4 数据来源说明（重要）

真实模式（有 token）下，应收看板由前端聚合 5 个真实接口：`/api/fin/ar/invoices`、`/api/fin/ar/receipts`、`/api/fin/ar/aging`、`/api/fin/ar/dunning`、`/api/fin/partners?type=CUSTOMER`，**后端契约中不存在 `/api/fin/ar/dashboard`**（该路径仅 mock/微前端模式使用）。因此看板首屏会并发多次分页请求，大数据量时需关注 11 章所述的请求数与耗时。

---

## 5. 应付页签

### 5.1 子页签（`ap/ApView.vue`）

| 子页签 | 组件 | 主要动作 |
| --- | --- | --- |
| 看板 | `ApDashboard.vue` | 应付余额、到期付款、供应商集中度、账龄 |
| 供应商 | `SupplierList.vue`、`SupplierForm.vue` | 新增/编辑（名称、税号、账期、状态） |
| 发票 | `InvoiceList.vue`、`InvoiceForm.vue`、`InvoiceDetail.vue` | 新建草稿、登记、取消 |
| 付款 | `PaymentList.vue`、`PaymentForm.vue` | 新建普通/预付付款单、付款确认 |
| 核销 | `WriteOffDialog.vue` | 付款核销 + 预付款对冲 |
| 预付款 | `PrepaymentView.vue` | 预付款余额与核销进度 |
| 账龄 | `AgingView.vue` | 五档账龄 |

### 5.2 交互要点

| 要点 | 设计 |
| --- | --- |
| 来源标识 | 发票列表「来源」列展示 `MANUAL/CONTRACT/EXPENSE/SCM_RECEIPT/PM_SUBCONTRACT`，跨域来源附来源单号，hover 显示提示「由 SCM 入库自动生成」等 |
| 登记而非提交 | 采购发票的推进动作命名为「登记」，成功后状态 `REGISTERED` 并展示凭证号链接 |
| 预付款 | 付款单表单选择「预付款」后，核销面板切换为「对冲预付」，展示预付余额与 1123 科目提示 |
| 到期提醒 | 看板「7 天内到期」列表，行内提供「立即付款」快捷入口（需 `fin:ap:payment`） |
| 超额防护 | 核销金额超过未付余额时即时拦截，文案「核销金额超过发票未付金额：FK-202612-0003」 |

---

## 6. 凭证页签

### 6.1 列表（`components/VouchersView.vue`）

| 区域 | 内容 |
| --- | --- |
| 顶部统计条 | 按状态计数（DRAFT/SUBMITTED/REVIEWED/POSTED/REVERSED），点击即筛选；数据来自接口 `statusCounts` |
| 筛选 | 状态、期间、来源、关键字（凭证号/摘要/来源单号） |
| 列表列 | 凭证号、日期、摘要、来源、借方合计、贷方合计、状态、制单人、审核人、记账人 |
| 行操作 | 查看、编辑（草稿）、提交、审核、记账、红冲（按 3.1 矩阵显隐/禁用） |

### 6.2 编辑器（`VoucherEditor.vue`）

- 左：表头（日期、期间、摘要、币种、备注、附件元数据）；右：分录表格。
- 分录行：科目（可搜索选择，仅末级+启用）、摘要、借方、贷方、四类辅助核算（按科目 `auxiliaryDims` 动态显示必填标记）。
- 实时合计条：借方合计、贷方合计、差额；差额 ≠ 0 时提交按钮禁用并显示「借贷不平衡，差额 X」。
- 单行借贷互斥：输入借方后自动清空贷方，反之亦然。
- 保存草稿与「保存并提交」双按钮；后者成功后跳到列表并高亮该行。
- 说明：前端常量 `VOUCHER_TYPES` 定义了「记/收/付/转」四种凭证字，但后端编号统一为 `记-YYYYMM-NNNN`，界面上不提供凭证字选择，避免与实际编号不一致。

### 6.3 详情（`VoucherDetail.vue`）
- 头部：凭证号 + 状态徽标 + 来源标签（如「费用报销自动生成」）。
- 三权时间轴：制单（人/时间）→ 审核（人/时间）→ 记账（人/时间）→ 红冲（人/时间，若已红冲）；缺失节点显示虚线占位。
- 分录表：科目编码 + 名称、摘要、借方、贷方、辅助核算标签（法人/部门/成本中心/项目）。
- 跨期提示：`crossPeriod=true` 时顶部黄色条「本凭证为跨期调整凭证，原期间已关账，已记入 2027-01」，内容取 `memo`。
- 附件区：显示文件名/大小/类型，仅元数据（无内嵌预览）。

---

## 7. 资金页签

### 7.1 子页签（`treasury/TreasuryView.vue` + `TREASURY_SECTIONS`）

| 子页签 | 组件 | 关键内容 |
| --- | --- | --- |
| 资金看板 | `TreasuryDashboard.vue` | 可用余额合计、本月流入/流出、计划执行率、待执行指令数 |
| 银行账户 | `TreasuryAccounts.vue` | 账户列表（开户行、账号尾号、类型、币种、当前余额）、新增/编辑、启停 |
| 资金计划 | `TreasuryPlans.vue` | 周/月计划、明细流入流出、提交/批准/关闭 |
| 收付款指令 | `TreasuryInstructions.vue` | 指令列表、执行、取消、银行报文查看 |
| 头寸 | `TreasuryPositions.vue` | 实时余额 vs 预计头寸（含当月计划） |
| 票据 | `TreasuryBills.vue` | 票据台账、状态变更（贴现/背书/到期/作废） |
| 归集 | `TreasurySweep.vue` | 归集池、成员账户、执行归集、归集流水 |

### 7.2 指令执行交互（高风险）

```mermaid
sequenceDiagram
  participant U as 出纳
  participant UI as TreasuryInstructions
  participant API as /treasury/payments/{id}/execute
  U->>UI: 点击「执行」
  UI->>UI: 校验 fin:treasury:execute（无则不渲染按钮）
  UI->>U: 确认弹窗（指令号/对手方/金额/账户/结算方式）
  U->>UI: 输入确认短语并确定
  UI->>API: POST execute
  alt 成功
    API-->>UI: status=EXECUTED + bankRef
    UI->>U: 绿色 toast「执行成功，银行流水 BK...」+ 列表刷新
  else 退票
    API-->>UI: status=FAILED + failReason
    UI->>U: 红色 toast「银行退票：对手方账户状态异常」，行内标红并展示「重试」
  end
```

| 要点 | 设计 |
| --- | --- |
| 权限显隐 | 无 `fin:treasury:execute` 时不渲染「执行」；有写权限但无执行权限时可见「取消」 |
| 幂等提示 | 对已执行指令隐藏「执行」，显示「已执行」并附银行流水号，避免重复点击 |
| 报文查看 | 「银行报文」抽屉以等宽字体展示 XML（`bankMessage` ≤ 2000 字符） |
| 失败重试 | `FAILED` 状态显示「重试执行」，重试前提示修正对手方信息 |
| 余额刷新 | 执行成功后刷新头寸与账户余额（`reloadKey`） |

### 7.3 资金计划交互

- 表单按「流入/流出」分组录入明细（类别、预计日期、金额、账户、说明），顶部实时计算流入合计、流出合计、净额。
- 状态条：草稿（可编辑）→ 已提交（只读）→ 已批准（可关联指令）→ 已关闭。
- 批准按钮需 `fin:treasury:execute`，与「编制」分权，体现审批分离。

---

## 8. 支付页签（薪酬与代发）

### 8.1 视图（`frontend/apps/pay-app/src/components/`）

| 视图 | 组件 | 关键内容 |
| --- | --- | --- |
| 薪酬看板 | `DashboardView.vue` | 本月应发/实发/个税/人数、异常提示（考勤未月结） |
| 工资表 | `PayrollTableView.vue` | 明细表（员工、应发、社保、公积金、个税、实发）、状态操作（提交/审批/锁定） |
| 算薪向导 | `PayrollWizardView.vue` | 5 步：选择期间 → 薪酬试算 → 提交审批 → 审批 → 锁定归档 |
| 银行代发 | `BankExportView.vue` | 代发文件预览（CSV 表格）、文件号、总金额、笔数、下载 |
| 薪资档案 | `SalaryProfileView.vue` | 员工档案列表与表单 |
| 配置 | `ConfigView.vue` | 薪资项目、社保公积金配置 |
| 个税明细 | `TaxView.vue` | 累计收入、累计扣除、税率、累计税额、本月税额 |
| 工资条 | `PayslipView.vue` | 工资条列表与详情（员工自助仅此页） |
| 状态徽标 | `StatusBadge.vue` | 批次状态/单据状态统一渲染 |

### 8.2 算薪向导交互

```mermaid
flowchart LR
  A[1 选择期间] --> B[2 薪酬试算]
  B --> C{有员工档案?}
  C -- 否 --> C1[提示先维护档案]
  C -- 是 --> D[展示试算结果与校验提示<br/>考勤未月结标黄]
  D --> E[3 提交审批]
  E --> F[4 审批通过/驳回]
  F -- 驳回 --> A
  F -- 通过 --> G[5 锁定归档]
  G --> H[发放工资条]
  G --> I[生成银行代发文件]
```

| 步骤 | 界面要素 | 约束提示 |
| --- | --- | --- |
| 选择期间 | 期间选择器（`yyyy-MM`）、批次说明 | 已存在批次时提示「直接使用该批次」 |
| 薪酬试算 | 汇总卡（人数、应发、社保、公积金、个税、实发）+ 明细表 | `attendanceClosed=false` 时黄色条「考勤未月结，按零口径计算」 |
| 提交审批 | 汇总差异、备注输入 | 工资表为空时禁用并提示「请先执行算薪」 |
| 审批 | 通过/驳回 + 意见 | 驳回后回到草稿并保留审批记录 |
| 锁定归档 | 锁定按钮、发放工资条、导出代发 | 锁定后不可重算 |

### 8.3 代发页签交互

- 顶部：文件号（`BANK-YYYYMM-001`）、文件名（`代发工资-2026-12.csv`）、总金额、笔数、生成时间、生成人。
- 中部：CSV 内容以表格呈现前 20 行 + 「查看全部」；列头「工号 / 姓名 / 开户银行 / 银行账号 / 实发金额 / 摘要」。
- 底部：「下载 CSV」与「复制银行流水号」；无银行账号的员工在导出前以红色行标注（提示补充档案）。
- 安全提示：页面顶部固定提示「代发文件含员工银行账号，禁止外发；下载行为将记录审计」。

---

## 9. 通用组件与状态表达

| 组件 | 路径 | 职责 |
| --- | --- | --- |
| `AppHeader.vue` | `frontend/apps/fin-app/src/components/` | 应用标题、期间选择、视角切换（演示）、租户/用户信息 |
| `StatusBadge.vue` | 同上 | 状态徽标（tone: `gray/warn/info/ok/danger/copper`） |
| `StatusState.vue` | 同上 | 加载/空/错误三态（`state=loading|empty|error`，支持 `@retry`） |
| `format.js` | `frontend/apps/fin-app/src/` | `money`、`percent`、`date`、`currentPeriod` 等格式化 |
| `shared/aging.js` | `frontend/apps/fin-app/src/shared/` | 账龄分档计算（与后端 `bucketOf` 对齐） |

状态色板约定：

| tone | 语义 | 典型状态 |
| --- | --- | --- |
| `gray` | 未开始/终态中性 | DRAFT、LOCKED、CLOSED、REVERSED |
| `warn` | 待处理 | SUBMITTED、PENDING_APPROVAL、WARNING |
| `info` | 处理中 | REVIEWED、PARTIALLY_RECEIVED、PARTIALLY_ALLOCATED |
| `ok` | 完成 | POSTED、SETTLED、ALLOCATED、APPROVED、EXECUTED、ISSUED、FILED |
| `danger` | 异常/风险 | EXCEEDED、FAILED、CANCELLED、REJECTED、逾期 |
| `copper` | 已生成待用 | GENERATED（代发文件） |

---

## 10. 响应式与可访问性

| 项 | 规则 |
| --- | --- |
| 断点 | ≥ 1440 三栏（导航 + 内容 + 抽屉）；1024–1440 两栏；< 1024 单栏，表格横向滚动 |
| 表格 | 首列冻结（凭证号/单号），金额列右对齐，行高 ≥ 40 px |
| 键盘 | Tab 顺序遵循视觉顺序；弹窗焦点锁定，Esc 关闭；确认按钮不用 Enter 默认触发（防误操作） |
| 颜色对比 | 文本对比度 ≥ 4.5:1；状态不仅靠颜色，必须同时有文字 |
| 无障碍 | 表单 `label` 显式关联；错误信息用 `role="alert"`；按钮提供 `aria-disabled` 而非仅样式 |
| 大字体 | 金额字号 ≥ 14 px，KPI 数字 ≥ 24 px |

---

## 11. 数据加载与性能体验

| 问题 | 现状 | 建议 |
| --- | --- | --- |
| 看板并发请求多 | 应收/应付/预算/税务/资金看板均由前端聚合 3–5 个接口（如应收 5 个），首屏请求数可达 5–10 个 | 中期由后端提供聚合端点或 BFF，或将看板指标物化 |
| 报表响应体积 | 财务响应 P95 约 23.9 KB（`docs/perf/10` §4.3），已开 gzip（≥ 1 KB） | 保持 gzip；报表增加字段裁剪参数 |
| 缓存 | 后端报表聚合缓存默认 1 s（`FL_FIN_BALANCE_CACHE_MS`） | 前端在期间切换后 1 s 内重复请求可直接复用结果 |
| 骨架屏 | 使用 `StatusState state="loading"` 文本态，无骨架屏 | 建议补 KPI 卡骨架 |
| 长列表 | 分页 20 条，无虚拟滚动 | 50 条以上建议虚拟滚动或保持分页 |
| 失败重试 | 单次请求失败即报错，无自动重试 | 读请求可加 1 次指数退避重试 |

---

## 12. 前端测试覆盖

| 应用 | 测试文件（真实文件） | 覆盖点 |
| --- | --- | --- |
| fin-app | `src/permissions.spec.js` | 视图模式推导、凭证按钮可用性（三权分离） |
| fin-app | `src/components/__tests__/VouchersView.spec.js`、`VoucherEditor.spec.js`、`VoucherDetail.spec.js` | 凭证列表状态条、编辑器借贷平衡、详情三权时间轴 |
| fin-app | `src/components/__tests__/AccountsView.spec.js`、`PeriodsView.spec.js`、`ReportsView.spec.js` | 科目树、期间关账入口、三张报表渲染 |
| fin-app | `src/ar/actions.spec.js`、`ar/__tests__/ArDashboard.spec.js`、`ar/__tests__/InvoiceList.spec.js`、`ar/__tests__/mock.spec.js` | 应收看板 KPI/账龄、开票动作、mock 数据一致性 |
| fin-app | `src/ap/actions.spec.js`、`ap/__tests__/PaymentList.spec.js`、`ap/__tests__/mock.spec.js` | 应付付款/核销、mock 一致性 |
| fin-app | `src/budget/__tests__/BudgetPreparation.spec.js`、`BudgetVariance.spec.js` | 预算编制与差异分析 |
| fin-app | `src/tax/__tests__/TaxInvoicePool.spec.js`、`TaxRateList.spec.js` | 发票池查验动作、税率维护 |
| fin-app | `src/travel/__tests__/TravelRequests.spec.js` | 出差申请审批流 |
| fin-app | `src/treasury/__tests__/TreasuryInstructions.spec.js` | 指令执行确认与幂等提示 |
| fin-app | `src/consolidation/__tests__/EliminationView.spec.js` | 抵消分录展示 |
| fin-app | `src/mock/__tests__/transport.spec.js` | mock 传输层 |
| pay-app | `src/__tests__/permissions.spec.js` | 员工自助模式、页签可达性 |
| pay-app | `src/components/__tests__/DashboardView.spec.js`、`PayrollTableView.spec.js`、`PayrollWizardView.spec.js`、`PayslipView.spec.js` | 看板、工资表、算薪向导、工资条 |

运行：`npm --prefix frontend/apps/fin-app test`、`npm --prefix frontend/apps/pay-app test`（Vitest，`vitest.setup.js` 已配置）。

---

## 13. 变更记录

| 版本 | 日期 | 变更人 | 变更内容 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 业务域产品经理 | 首版：11+8 页签信息架构、应收看板/应付/凭证/资金/支付页签交互、状态色板与性能体验建议 |
