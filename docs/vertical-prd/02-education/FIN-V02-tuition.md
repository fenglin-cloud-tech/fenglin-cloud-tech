# FIN-V02 · 教育收费与退费

> 模块：`FIN-V02`｜交付形态：`EXT`（宿主 `fl-biz-fin`，表前缀 `fin_edu_`）｜优先级：P0｜core 能力：`tuition.billing`
> 上游：`industry-matrix/02-gap-module-catalog.md` §1（FIN-V02）｜契约：[contracts/education.openapi.yaml](../contracts/education.openapi.yaml)
> 应用：`fl-fin-education`（`/apps/fin?tab=education`）｜错误码段：`FL24` 序号块 `21-29`（业务状态类集中 `FL2402xx`）
> 边界：只做收费项目与标准、学期批量出账、缴费（窗口/在线/批量代扣）、减免与奖助、欠费、退费审批与原路退回、票据；学费收入确认走 `P0-4` 总账，应收凭证走 `P1-3`，发票税码走 `P1-6`。

---

## 1. 范围与边界

### 1.1 目标

1. 收费项目与标准按「学年学期 × 层次 × 专业 × 项目类型」配置，一次配置、批量复用；金额只认 `numeric(20,4)`，服务端 `BigDecimal` 计算并做尾差调整。
2. 学期批量出账：按校区/年级/专业/班级圈定学生，单批 ≤ 5000 学生，**3000 学生出账 < 5 分钟**，可查询进度、可重试、不重复。
3. 三种缴费通道统一入账：窗口（现金/POS）、在线（聚合支付）、批量代扣（银行企业银企直连）；每笔缴费有唯一流水与票据状态。
4. 减免与奖助：按学生/项目/金额或比例减免，审批后重算应付，不覆盖已缴事实。
5. 退费：先试算（按课时/按学期比例/全额）→ 申请 → 多级审批 → 原路退回 → 票据红冲，全链路可追溯。
6. 欠费与账期：欠费清单、催缴、账龄；关账后禁止出账与退费，收入确认与总账对接。

### 1.2 不做

- 不做总账记账、凭证生成与报表（`P0-4` 总账），本模块只出业务单据与事件。
- 不做通用应收/发票池（`P1-3` 应收、`P1-6` 税务），只保存 `arInvoiceId`/`invoiceId` 引用。
- 不做学籍与在校状态维护（`EDU-V02`），只消费学籍事件与读状态。
- 不做奖助学金评审流程（属学生资助业务，MVP 只做减免落账；评审在外部系统或线下）。
- 不做多币种结算与汇率（只支持 `CNY`，字段保留 `currency`）。
- 不做 POS 终端驱动、银行前置机部署（走连接器/网关）。

### 1.3 与既有单元的边界

| 能力 | 归属 | 本模块行为 |
| --- | --- | --- |
| 应收凭证、账龄、核销 | FIN `P1-3` 应收 | 出账时同步生成应收单（`arInvoiceId`），核销结果回读 |
| 科目、凭证、期间关账 | FIN `P0-4` 总账 | 关账状态只读；收入确认凭证由总账生成 |
| 税率、税码、发票池 | FIN `P1-6` 税务 | 只引用 `taxCode`，发票开具走 `e-invoice` 连接器 |
| 学生与学籍状态 | EDU-V02 | 只读 `studentId`/`status`/`feeStatus` 回写 |
| 班级与课时 | EDU-V01 | 读 `totalHours` 用于按课时退费折算 |

---

## 2. 角色与权限

### 2.1 角色与数据范围

| 角色码 | 来源 | 权限 | 数据范围 |
| --- | --- | --- | --- |
| `FINANCE_MANAGER` | 既有（新增 4 个权限） | `fin:education:read/write/bill/refund`、`fin:ar:*`、`fin:report:read` | 全校区 |
| `FINANCE_ACCOUNTANT` | 既有（新增 4 个权限） | `fin:education:read/write/bill/refund`（退费仅到「申请/复核」） | 本校区收费窗口 |
| `FINANCE_VIEWER` | 既有 | `fin:education:read` | 本校区（只读） |
| `EDU_REGISTRAR` | 新增，待 IAM 落库 | `fin:education:read`（核对欠费，用于注册/毕业门禁） | 本院系 |
| `EDU_ADMISSION_OFFICER` | 新增，待 IAM 落库 | `fin:education:read`（查定金到账） | 本校区 |
| `TENANT_ADMIN` | 既有 | 全部（含收费项目与退费规则配置） | 全校区 |
| 学生 / 家长（C 端） | 新增，待 IAM 落库 | 查本人账单/缴费记录、在线缴费、申请退费（仅本人） | 本人 |

### 2.2 权限码与操作映射

| 权限码 | 覆盖操作 |
| --- | --- |
| `fin:education:read` | 收费项目、账单、缴费、减免、退费、欠费查询与导出（导出需审批） |
| `fin:education:write` | 收费项目与标准维护、减免登记、票据补录、退费申请与复核 |
| `fin:education:bill` | 批量出账、撤销账单、调账、批量扣款、催缴 |
| `fin:education:refund` | 退费审批（终审）、执行原路退回、票据红冲确认 |

职责分离（强制）：`fin:education:bill` 与 `fin:education:refund` 不得授予同一自然人用于同一笔业务（造单人不得审批自己的退费）；由 IAM 的 SoD 规则 + 服务端校验（申请人 = 审批人 → `FL240421`）双保险。

### 2.3 敏感字段

| 字段 | 处理 | 可见角色 |
| --- | --- | --- |
| 收款账号/卡号 `payee_account` | 密文，仅展示后 4 位 | `FINANCE_MANAGER`；`FINANCE_ACCOUNTANT` 仅见掩码 |
| 学生证件号 | 不在账单中存储，仅 `student_no` | 全部角色 |
| 减免原因（家庭困难等） | 明文但字段级受限 | `FINANCE_MANAGER`、`EDU_REGISTRAR` |
| 票据号与税号 | 明文 | 财务角色 |

红线：账单与缴费明细可进 BI（按金额聚合），但**不得**携带学生姓名与证件号；家长端仅见本人子女账单。

---

## 3. 主流程

### 3.1 收费项目与标准配置

1. 【财务】`POST /api/fin/education/fee-items`：`itemCode`、`name`、`feeType`（`TUITION`/`ACCOMMODATION`/`MISC`/`BOOK`/`EXAM`/`OTHER`）、`term`/`schoolYear`、`level`、`majorCode`（空 = 全部专业）、`amount`、`taxCode`、`invoiceType`（`FINANCIAL_RECEIPT`/`VAT_INVOICE`/`NONE`）、`refundRuleCode`。
2. 【系统】校验：同 `itemCode + term + level + majorCode` 唯一；`amount >= 0`；`invoiceType=FINANCIAL_RECEIPT` 时必须配置票据模板（连接器或手工）；否则 `FL240121`。
3. 【财务】启用/停用：`status=ACTIVE/DISABLED`；已出账的历史账单不受影响（金额为行快照）。

### 3.2 学期批量出账（核心）

1. 【财务】`POST /api/fin/education/bills/batch`：`term`、`campusIds[]`、`grades[]`、`majorCodes[]`、`classIds[]`、`feeItemIds[]`、`dueDate`、`batchNo`（可选，缺省生成 `BB{yyyyMMdd}{4 位}`）。
2. 【系统】圈定学生：`EDU-V02` 中学籍 `status=ENROLLED` 且校区/年级/专业命中（`SUSPENDED`/`WITHDRAWN`/`GRADUATED` 默认排除，可用 `includeStatuses` 覆盖并通过校验）；单批学生数 ≤ 5000（超限 `FL240821`）。
3. 【系统】异步分片（每片 500 学生）生成账单：每学生 1 张 `bill_type=TERM` 账单 + N 行明细（按命中的收费项目），金额 = Σ行金额；命中免收/减免规则的自动生成 `fin_edu_reduction`（`SCHOLARSHIP/GRANT` 需审批后才生效，`EXEMPTION` 直接减）。
4. 【系统】幂等：`Idempotency-Key=bill:batch:{batchNo}:{studentId}`；同一学生同学期已有 `TERM` 且非 `CANCELLED` 账单时跳过并计入 `skipped`（重复批次整体重放返回首次结果，`FL240221` 语义可解释）。
5. 【系统】账单 `status=ISSUED`，`payment_status=UNPAID`；同步调用 `P1-3` 生成应收（失败不阻断出账，异步补偿，标 `arSyncStatus=PENDING`）；Outbox 发布 `fl.fin.education.bill.issued.v1`。
6. 【系统】进度查询：`GET /api/fin/education/bill-batches/{batchNo}` 返回 `total/succeeded/skipped/failed`、失败明细（可导出）、耗时。

### 3.3 缴费

1. 【窗口】收费员扫描学号或账单号 → 试算（含减免后应付）→ 收款：`POST /api/fin/education/payments`（`channel=CASH/POS/BANK_TRANSFER`）。
2. 【系统】事务内：校验账单 `status in (ISSUED, OVERDUE, PARTIALLY_PAID)` 且 `payment_status != PAID`（否则 `FL240222`）；校验金额（部分缴费允许，超额默认拒绝 `FL240223`，可配置允许转预收）；写 `fin_edu_payment`（`SUCCESS`）→ 更新账单 `paid_amount`、`payment_status` → 触发减免后应付重算 → 票据开具 → Outbox。
3. 【在线】学生/家长在小程序发起支付：创建 `PENDING` 支付单并返回 `payParams`；支付网关回调（`aggregate-payment`）→ `POST /api/fin/education/payments/{paymentId}/notify`（内部回调，签名校验）→ 置 `SUCCESS` 并记账。
4. 【系统】发布 `fl.fin.education.payment.received.v1`（消费方：EDU-V02 更新 `feeStatus`、EDU-V03 缴费确认、BI、OAC 家长通知）。
5. 【系统】票据：`invoiceType` 决定开票动作；`e-invoice` 不可用时置 `receipt_status=MANUAL`，由收费员补录票号（`POST /api/fin/education/payments/{paymentId}/receipt`）。

### 3.4 批量代扣

1. 【财务】`POST /api/fin/education/payments/batch-deduct`：`term`、`billIds[]` 或筛选条件、`channel=BATCH_DEDUCT`、`deductDate`、`batchNo`。
2. 【系统】生成扣款批次：逐笔校验可扣（`payment_status=UNPAID/PARTIALLY_PAID`、无在途退费、未冻结）→ 生成扣款文件（银行格式由连接器决定）→ 提交 `bank-enterprise`。
3. 【系统】回调逐笔处理：成功 → `payment.received`；失败 → `fin_edu_payment.status=FAILED` + `failCode`（余额不足/账户异常/协议失效）。
4. 【财务】重试：`POST /api/fin/education/payments/batch-deduct/{batchNo}/retry` 只重投失败笔，幂等键 `deduct:{batchNo}:{studentId}:{retryNo}`；**成功率要求 ≥ 99.5%**，失败明细可导出核对。
5. 【系统】扣款过程中不允许同账单被窗口重复收款：账单上加分布式锁（`bill_id`）+ 行版本校验，冲突 `FL240321`。

### 3.5 减免与奖助

1. 【财务/资助老师】`POST /api/fin/education/reductions`：`studentId`、`feeItemId` 或 `billId`、`reductionType`（`SCHOLARSHIP`/`GRANT`/`EXEMPTION`/`DEFER`）、`amount` 或 `ratio`、`term`、依据附件。
2. 【系统】校验：`amount <= 对应应付`；账单已缴清时不得再减免（`FL240226`，需改走退费）；`DEFER`（缓缴）不改金额只改到期日，必填 `deferToDate`。
3. 【审批】`POST /api/fin/education/reductions/{reductionId}/approve` → `APPLIED`，重算账单 `reduction_amount`/`payable_amount`，追加账单行属性（不删原行，新增减免行或标记行减免额），Outbox 发 `bill.issued`（`changeType=REDUCED`）。
4. 【系统】若减免后应付 < 已缴 → 不允许直接落账（`FL240226`），提示生成退费单（差额退回）。

### 3.6 欠费与催缴

1. 【系统】定时任务每日刷新 `status=OVERDUE`（`due_date < today` 且 `payment_status != PAID`），发布 `fl.fin.education.bill.overdue.v1`（新增待登记）。
2. 【财务】`GET /api/fin/education/arrears` 按校区/年级/专业/班级/账龄（30/60/90+）查询与导出；催缴通知经 OAC-V01 或短信发送，记录发送批次。
3. 【系统】欠费状态回写 EDU（`fee_status`：全部结清 `CLEAR`、部分 `PARTIAL`、存在 30 天以上欠费 `ARREARS`），学籍注册与毕业门禁读该字段。

### 3.7 退费

1. 【试算】`POST /api/fin/education/refunds/quote`：入参 `billId`、`refundType`、`calcMode`、`effectiveDate`（退学/休学生效日）、可选 `consumedHours`；返回 `refundableAmount`、`deductedAmount`、计算明细（含尾差规则），不落库。
2. 【申请】`POST /api/fin/education/refunds`：`calcMode`：
   - `BY_COURSE_HOURS`：`refund = 学费 × (1 - consumedHours / totalHours)`，`totalHours` 来自 `EDU-V01` 教学计划，`consumedHours` 由教务按周次进度给出或人工确认。
   - `BY_TERM_RATIO`：按学期进度比例表（`feature_flag fin.education.refund.term_ratio_table`，如「开学 2 周内 90%、1 个月内 70%、半学期后 0%」）。
   - `FULL`：全额（学校原因/重复缴费），需 `reasonCode=DUPLICATE/SCHOOL_FAULT`。
   - `CUSTOM`：人工金额，必须填审批说明。
3. 【审批】`POST /api/fin/education/refunds/{refundId}/approve`：按金额分级（< 5000 一级、≥ 5000 两级、≥ 50000 三级，可配置），审批链写 `approval_chain` 与 `fin_edu_refund_log`；驳回必填原因。
4. 【执行】审批通过 → `APPROVED` → 原路退回：有原支付流水（`originalPaymentId`）走 `aggregate-payment`/`bank-enterprise` 退款接口；无原路（现金）走线下退款并由出纳确认（`POST /api/fin/education/refunds/{refundId}/confirm-paid`，必填凭证号）。
5. 【记账】退回成功 → `PAID`，账单 `refunded_amount` 累加、`payment_status=REFUNDED/PARTIALLY_REFUNDED`；发布 `fl.fin.education.refund.paid.v1`（新增待登记）与 `fl.fin.education.refund.approved.v1`（审批通过即发）。
6. 【票据】按 `invoice_action` 处理：`RED_FLUSH`（连接器红冲，失败转 `MANUAL` 并挂待办）→ 红冲成功后 `receipt_status=RED_FLUSHED`；`NONE`（未开票）直接置 `NO_INVOICE`。
7. 【追溯】退费单必须能反查到：试算明细 → 审批链（人/时间/意见）→ 支付流水（原路退回单号）→ 票据（红冲票号或手工凭证附件），缺一不可（验收 E-4）。

### 3.8 账期关账与收入确认

1. 【财务】月末关账：由 `P0-4` 总账发起，本模块置 `term`/账期 `CLOSED`（`fin_edu_period` 状态由 FIN 宿主维护，本模块只读）。
2. 关账后：禁止出账、减免、退费（`FL240229`）；允许查询与导出；未完成的退费单保持 `APPROVED` 待下期执行并生成跨期待办。
3. 收入确认：按收款日/权责发生制由总账生成凭证（本模块只发事件，不生成凭证）。

---

## 4. 异常流程

| # | 异常 | 触发条件 | 处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 收费项目/金额参数非法 | 金额为负、比例 > 100%、账期格式错、缺票据模板 | 拒绝保存 | 是 | `FL240121` |
| E2 | 重复出账 | 同学生同学期已有非作废 `TERM` 账单 | 跳过并计数，批次可查明细 | 否（单笔跳过） | `FL240221` |
| E3 | 重复批次提交 | 同 `batchNo` 重复请求 | 返回首次批次结果（幂等），不重复出账 | 是 | `FL240221` |
| E4 | 账单状态不允许 | 已缴清账单再收部分款、作废账单收费 | 拒绝并提示当前状态 | 是 | `FL240222` |
| E5 | 缴费金额不符/重复缴费 | 超应付、同渠道流水号重复、同账单并发 | 拒绝；流水号重复直接返回首次结果 | 是 | `FL240223` |
| E6 | 退费金额超可退 | `refund > paidAmount - refundedAmount` | 拒绝，返回可退上限 | 是 | `FL240224` |
| E7 | 退费/减免状态不允许 | 未审批即执行、已支付再退同一单、已驳回再批 | 拒绝 | 是 | `FL240225` |
| E8 | 减免后应付低于已缴 | 减免落账导致 `payable < paid` | 拒绝，提示转退费 | 是 | `FL240226` |
| E9 | 批次内学生重复/批次号冲突 | 同一批次含重复学生 | 去重后继续并提示 | 否 | `FL240227` |
| E10 | 票据已开/已红冲 | 重复开票、对已红冲票据再红冲 | 拒绝并返回已有票号 | 是 | `FL240228` |
| E11 | 学期/账期已关闭 | 关账后出账/退费 | 拒绝，提示下期处理 | 是 | `FL240229` |
| E12 | 并发冲突 | 扣款与窗口收款同时命中同一账单 | 后到者失败，提示刷新重试 | 是 | `FL240321` |
| E13 | 数据范围外 | 跨校区查询/收费 | 拒绝并审计 | 是 | `FL240421` |
| E14 | 学籍状态不满足 | 学生 `WITHDRAWN` 仍出账；未注册学生出账（按配置） | 跳过并计入失败明细 | 否（单笔） | `FL240621` |
| E15 | 银行/支付/票据连接器不可用 | 超时、签名失败、证书过期 | 缴费转「线下登记」、开票转「手工票号」、退费转「线下退回 + 出纳确认」 | 否 | `FL240721` |
| E16 | 应收同步失败 | `P1-3` 不可用 | 出账成功，`arSyncStatus=PENDING`，补偿任务重试 5 次后进死信 | 否 | `FL240721` |
| E17 | 批量扣款部分失败 | 余额不足等 | 成功笔入账，失败笔可重试，不整批回滚 | 否 | `FL240721` / 明细失败码 |
| E18 | 单批超量 | 学生数 > 5000 或账单数 > 20000 | 拒绝，提示拆批 | 是 | `FL240821` |

---

## 5. 状态机

### 5.1 账单 `fin_edu_bill`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 草稿（未发布） | 编辑、删除、出账 | `ISSUED`、`CANCELLED` |
| `ISSUED` | 已出账待缴 | 缴费、减免、作废、逾期 | `PARTIALLY_PAID`、`PAID`、`OVERDUE`、`CANCELLED` |
| `PARTIALLY_PAID` | 部分缴费 | 续缴、减免、退费、逾期 | `PAID`、`OVERDUE`、`CANCELLED` |
| `PAID` | 已缴清 | 退费、部分退费 | `REFUNDING` |
| `OVERDUE` | 逾期未缴清 | 缴费、减免、退费、作废 | `PARTIALLY_PAID`、`PAID`、`CANCELLED` |
| `REFUNDING` | 退费处理中 | 退费完成、退费失败回滚 | `PARTIALLY_REFUNDED`、`REFUNDED`、`PAID` |
| `PARTIALLY_REFUNDED` | 部分退费 | 续退、缴费 | `REFUNDED`、`PAID` |
| `REFUNDED` | 已全额退费 | 只读 | — |
| `CANCELLED` | 已作废 | 只读（重出需新账单） | — |

非法迁移（`REFUNDED → PAID`、`CANCELLED → ISSUED`、`DRAFT → PAID`）返回 `FL240222`。作废条件：无成功缴费（有缴费必须先退费）。

### 5.2 缴费 `fin_edu_payment`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `PENDING` | 待支付（在线/代扣在途） | 支付成功、失败、超时关闭 | `SUCCESS`、`FAILED`、`CLOSED` |
| `SUCCESS` | 收款成功 | 退费关联、票据开具 | — |
| `FAILED` | 支付失败 | 重试（新流水） | — |
| `CLOSED` | 超时关闭 | 重新发起（新流水） | — |
| `REVERSED` | 已冲正（错账） | 只读 | — |

冲正：`POST /api/fin/education/payments/{paymentId}/reverse` 仅允许 `SUCCESS` 且账单未关账、无退费关联；冲正后账单金额回退并写 `fin_edu_payment_log`。

### 5.3 退费 `fin_edu_refund`

| 状态 | 含义 | 允许动作 | 可迁移到 |
| --- | --- | --- | --- |
| `DRAFT` | 草稿（已试算） | 提交、删除 | `PENDING_APPROVAL` |
| `PENDING_APPROVAL` | 待审批 | 通过、驳回、撤回 | `APPROVED`、`REJECTED`、`CANCELLED` |
| `APPROVED` | 已批准待执行 | 原路退回、线下确认、作废 | `PAID`、`FAILED`、`CANCELLED` |
| `PAID` | 已退回 | 票据红冲、只读 | — |
| `FAILED` | 退回失败 | 重试（新执行记录） | `APPROVED` |
| `REJECTED` | 已驳回 | 只读 | — |
| `CANCELLED` | 已作废 | 只读 | — |

### 5.4 减免 `fin_edu_reduction`

`DRAFT` → `PENDING_APPROVAL` → `APPROVED`（落账 `APPLIED`）/`REJECTED`；`DEFER` 类型落账后为 `DEFERRED`（到期自动转 `EXPIRED`）。非法迁移返回 `FL240225`。

### 5.5 独立字段说明（关键）

| 字段 | 所在表 | 语义 | 取值 | 规则 |
| --- | --- | --- | --- | --- |
| `status` | `fin_edu_bill` | 账单生命周期 | §5.1 | 唯一驱动账单可执行动作 |
| `payment_status` | `fin_edu_bill` | 缴款结果（金额视角） | `UNPAID`/`PARTIALLY_PAID`/`PAID`/`REFUND_PENDING`/`PARTIALLY_REFUNDED`/`REFUNDED` | 由 `paid_amount`/`refunded_amount` 与应付额推导，**不得**反向改 `status` |
| `status` | `fin_edu_payment` | 单笔流水状态 | §5.2 | 与账单解耦：一笔账单可有多笔流水 |
| `receipt_status` | `fin_edu_payment` | 票据状态 | `NONE`/`ISSUED`/`MANUAL`/`RED_FLUSHED`/`RED_FLUSH_FAILED` | 开票失败不回滚收款 |
| `status` | `fin_edu_refund` | 退费审批与执行 | §5.3 | 审批通过 ≠ 已退回 |
| `payment_status` vs `status` | 账单 | 例：`status=PAID` + `payment_status=PAID` 已缴清未退；`status=REFUNDING` + `payment_status=REFUND_PENDING` 退费在途；`status=PARTIALLY_REFUNDED` + `payment_status=PARTIALLY_REFUNDED` 部分退回；`status=OVERDUE` + `payment_status=PARTIALLY_PAID` 逾期未清 | — | 报表以 `payment_status` 统计收入，以 `status` 统计业务处理进度 |

金额恒等式（每次写入后校验，违反即返回 `FL240222` 并触发一致性告警）：`payable_amount = total_amount - reduction_amount`；`paid_amount - refunded_amount = 实收净额`；`total_amount = Σ bill_line.amount`；尾差（`< 0.01`）落在 `bill_line` 最后一行并在 `adjust_reason` 记录。

---

## 6. 核心实体与字段

> 表全部在 FIN 宿主 schema，前缀 `fin_edu_`；含 `00-common-contract.md` §3 必备字段。SoR：收费项目、账单、缴费、退费、减免在 FIN；`student_id`/`student_no` 为 EDU 引用副本。

### 6.1 `fin_edu_fee_item`（收费项目与标准）

| 字段 | 类型 | 必填 | 说明/约束 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `fit_` 前缀（新增，待注册） |
| `item_code` | varchar(32) | 是 | 项目编码 |
| `name` | varchar(128) | 是 | 如「2026 级高职学费」 |
| `fee_type` | varchar(24) | 是 | `TUITION`/`ACCOMMODATION`/`MISC`/`BOOK`/`EXAM`/`OTHER` |
| `school_year` / `term` | varchar(9)/(16) | 是/否 | 学期项目必填；一次性项目可空 |
| `level` | varchar(24) | 是 | 层次 |
| `major_code` | varchar(32) | 否 | 空 = 全专业适用 |
| `amount` | numeric(20,4) | 是 | ≥ 0 |
| `currency` | char(3) | 是 | 默认 `CNY` |
| `tax_code` / `invoice_type` | varchar(32)/(24) | 否/是 | `FINANCIAL_RECEIPT`/`VAT_INVOICE`/`NONE` |
| `reduction_allowed` | boolean | 是 | 是否允许减免 |
| `refund_rule_code` | varchar(32) | 否 | 退费规则（`BY_COURSE_HOURS`/`BY_TERM_RATIO`/`FULL`） |
| `effective_from` / `effective_to` | date | 否 | 生效期间 |
| `status` | varchar(16) | 是 | `ACTIVE`/`DISABLED` |

索引/唯一：`UNIQUE(tenant_id, item_code, COALESCE(term,'-'), level, COALESCE(major_code,'-'))`（以部分唯一索引实现）；`INDEX(tenant_id, term, fee_type, status)`。

### 6.2 `fin_edu_bill`（学费账单）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `tbl_` 前缀 |
| `bill_no` | varchar(40) | 是 | `TBL{yyyyMMdd}{6 位}` |
| `student_id` / `student_no` | char(26) / varchar(32) | 是 | EDU 引用 |
| `campus_id` / `department_id` / `major_code` / `grade` | — | 是 | 出账快照 |
| `term` | varchar(16) | 是 | |
| `bill_type` | varchar(16) | 是 | `TERM`/`ONE_TIME`/`SUPPLEMENT` |
| `total_amount` | numeric(20,4) | 是 | 明细合计 |
| `reduction_amount` | numeric(20,4) | 是 | 减免合计，默认 0 |
| `payable_amount` | numeric(20,4) | 是 | `= total - reduction` |
| `paid_amount` | numeric(20,4) | 是 | 默认 0 |
| `refunded_amount` | numeric(20,4) | 是 | 默认 0 |
| `status` | varchar(24) | 是 | §5.1 |
| `payment_status` | varchar(24) | 是 | §5.5 |
| `due_date` | date | 是 | 缴费截止 |
| `issued_at` | timestamptz | 否 | 出账时间 |
| `batch_no` | varchar(32) | 否 | 批量出账批次 |
| `source_type` / `source_id` | varchar(16)/(26) | 否 | `ADMISSION`（定金）/`TERM`/`MANUAL` |
| `ar_invoice_id` / `ar_sync_status` | char(26)/(16) | 否 | P1-3 应收引用与同步状态（`PENDING/SYNCED/FAILED`） |
| `currency` | char(3) | 是 | `CNY` |
| `adjust_reason` | varchar(200) | 否 | 调账/尾差说明 |

索引/唯一：`UNIQUE(tenant_id, bill_no)`；`UNIQUE(tenant_id, student_id, term, bill_type) WHERE status <> 'CANCELLED' AND bill_type IN ('TERM')`；`INDEX(tenant_id, term, campus_id, payment_status)`；`INDEX(tenant_id, student_id, term)`；`INDEX(tenant_id, status, due_date)`。

### 6.3 `fin_edu_bill_line`（账单明细）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `tbl_` 同前缀（行级 ULID） |
| `bill_id` | char(26) | 是 | |
| `line_no` | smallint | 是 | 1..n |
| `fee_item_id` | char(26) | 是 | 收费项目 |
| `item_name` / `fee_type` | varchar(128)/(24) | 是 | 快照 |
| `quantity` / `unit_price` | numeric(20,4)/(20,6) | 是/否 | 数量与单价（住宿按月等） |
| `amount` | numeric(20,4) | 是 | 行金额（含尾差调整） |
| `reduction_amount` / `payable_amount` | numeric(20,4) | 是 | 行级减免与应付 |
| `refund_rule_code` | varchar(32) | 否 | 退费规则快照 |
| `remark` | varchar(200) | 否 | |

索引/唯一：`UNIQUE(tenant_id, bill_id, line_no)`；`INDEX(tenant_id, bill_id, fee_type)`。

### 6.4 `fin_edu_payment`（缴费流水）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `tpy_` 前缀 |
| `payment_no` | varchar(40) | 是 | `TPY{yyyyMMdd}{6 位}` |
| `bill_id` / `student_id` | char(26) | 是 | |
| `amount` | numeric(20,4) | 是 | > 0 |
| `currency` | char(3) | 是 | |
| `channel` | varchar(24) | 是 | `CASH`/`POS`/`BANK_TRANSFER`/`AGGREGATE`/`BATCH_DEDUCT`/`OTHER` |
| `channel_trade_no` | varchar(64) | 否 | 渠道流水号（唯一，防重复入账） |
| `paid_at` | timestamptz | 否 | 成功时间 |
| `status` | varchar(16) | 是 | §5.2 |
| `batch_no` | varchar(32) | 否 | 批量扣款批次 |
| `fail_code` / `fail_reason` | varchar(32)/(200) | 否 | 失败原因（余额不足等） |
| `receipt_no` / `receipt_status` | varchar(64)/(24) | 否 | 票据号与状态 |
| `operator_id` / `operator_name` | char(26)/(64) | 否 | 窗口经办人 |
| `original_payment_id` | char(26) | 否 | 退费关联原流水 |

索引/唯一：`UNIQUE(tenant_id, payment_no)`；`UNIQUE(tenant_id, channel, channel_trade_no) WHERE channel_trade_no IS NOT NULL`；`INDEX(tenant_id, bill_id, status)`；`INDEX(tenant_id, batch_no, status)`；`INDEX(tenant_id, paid_at)`。

### 6.5 `fin_edu_refund`（退费单）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `trf_` 前缀 |
| `refund_no` | varchar(40) | 是 | `TRF{yyyyMMdd}{6 位}` |
| `bill_id` / `student_id` | char(26) | 是 | |
| `term` | varchar(16) | 是 | |
| `refund_type` | varchar(24) | 是 | `WITHDRAW`/`SUSPEND`/`TRANSFER`/`COURSE_DROP`/`OVERPAY`/`SCHOOL_FAULT`/`OTHER` |
| `calc_mode` | varchar(24) | 是 | `BY_COURSE_HOURS`/`BY_TERM_RATIO`/`FULL`/`CUSTOM` |
| `base_amount` | numeric(20,4) | 是 | 计费基数（已缴净额或学费行金额） |
| `consumed_hours` / `total_hours` | numeric(8,2) | 否 | 按课时折算依据（EDU-V01 提供） |
| `refund_ratio` | numeric(6,4) | 否 | 比例（0-1） |
| `refund_amount` / `deducted_amount` | numeric(20,4) | 是 | 应退 / 扣减 |
| `effective_date` | date | 是 | 退学/休学生效日（决定比例） |
| `status` | varchar(24) | 是 | §5.3 |
| `approval_chain` | jsonb | 否 | `[{level,node,approverId,approverName,decision,comment,at}]` |
| `original_payment_id` | char(26) | 否 | 原路退回依据 |
| `payee_channel` / `payee_account_enc` | varchar(24)/bytea | 否 | 收款渠道与账号（密文） |
| `invoice_action` / `invoice_no` | varchar(16)/(64) | 否 | `NONE`/`RED_FLUSH`/`MANUAL` |
| `paid_at` / `voucher_no` | timestamptz / varchar(64) | 否 | 线下退回凭证号 |
| `remark` | varchar(500) | 否 | |

索引/唯一：`UNIQUE(tenant_id, refund_no)`；`INDEX(tenant_id, bill_id, status)`；`INDEX(tenant_id, status, effective_date)`。

### 6.6 `fin_edu_reduction`（减免与奖助）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `rdc_` 前缀（新增，待注册） |
| `reduction_no` | varchar(40) | 是 | `RDC{yyyyMMdd}{6 位}` |
| `student_id` / `bill_id` / `fee_item_id` | char(26) | 是/否/否 | 账单级或项目级减免 |
| `term` | varchar(16) | 是 | |
| `reduction_type` | varchar(24) | 是 | `SCHOLARSHIP`/`GRANT`/`EXEMPTION`/`DEFER` |
| `amount` / `ratio` | numeric(20,4)/(6,4) | 否 | 二者选一（`ratio` 用于按比例） |
| `defer_to_date` | date | 否 | `DEFER` 必填（缓缴到期日） |
| `status` | varchar(24) | 是 | §5.4 |
| `approval_chain` | jsonb | 否 | 审批留痕 |
| `evidence` | jsonb | 否 | 依据附件 |

索引/唯一：`UNIQUE(tenant_id, reduction_no)`；`INDEX(tenant_id, student_id, term, status)`；`INDEX(tenant_id, bill_id, status)`。

### 6.7 `fin_edu_refund_log`（退费与减免留痕）

`id`、`refund_id`（或 `reduction_id`）、`node`（`QUOTE/SUBMIT/APPROVE/REJECT/PAY/CONFIRM/INVOICE_RED_FLUSH/RETRY`）、`action`、`operator_id`、`operator_name`、`comment`、`payload`（jsonb：金额、规则、票号）、`created_at`。仅追加，禁止修改。

---

## 7. REST API

路径前缀 `/api/fin/education/...`（FIN 扩展包形态）；开放端点 `/open/v1/edu/tuition/...`。

| 方法 | 路径 | 权限 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| GET | `/api/fin/education/fee-items` | `fin:education:read` | — | 收费项目查询（term/level/major/type） |
| POST | `/api/fin/education/fee-items` | `fin:education:write` | `Idempotency-Key` | 新建收费项目 |
| PATCH | `/api/fin/education/fee-items/{itemId}` | `fin:education:write` | `If-Match` | 编辑/停用 |
| POST | `/api/fin/education/bills/batch` | `fin:education:bill` | `Idempotency-Key` | 学期批量出账（≤5000 学生） |
| GET | `/api/fin/education/bill-batches/{batchNo}` | `fin:education:read` | — | 批次进度与失败明细 |
| GET | `/api/fin/education/bills` | `fin:education:read` | — | 账单分页（学生/学期/状态/金额区间） |
| GET | `/api/fin/education/bills/{billId}` | `fin:education:read` | — | 账单详情（明细、缴费、减免、退费） |
| POST | `/api/fin/education/bills/{billId}/cancel` | `fin:education:bill` | `Idempotency-Key` | 作废账单（须无成功缴费） |
| POST | `/api/fin/education/bills/{billId}/recalculate` | `fin:education:bill` | — | 减免后重算（内部/人工触发） |
| POST | `/api/fin/education/payments` | `fin:education:write` | `Idempotency-Key` | 窗口/线下缴费登记 |
| GET | `/api/fin/education/payments` | `fin:education:read` | — | 缴费流水查询 |
| POST | `/api/fin/education/payments/{paymentId}/notify` | 内部签名 | `Idempotency-Key` | 支付/代扣回调（网关或连接器调用） |
| POST | `/api/fin/education/payments/{paymentId}/reverse` | `fin:education:bill` | `Idempotency-Key` | 冲正错账 |
| POST | `/api/fin/education/payments/{paymentId}/receipt` | `fin:education:write` | `Idempotency-Key` | 手工补录/重开票号（连接器降级） |
| POST | `/api/fin/education/payments/batch-deduct` | `fin:education:bill` | `Idempotency-Key` | 批量扣款 |
| POST | `/api/fin/education/payments/batch-deduct/{batchNo}/retry` | `fin:education:bill` | `Idempotency-Key` | 仅重试失败笔 |
| POST | `/api/fin/education/refunds/quote` | `fin:education:read` | — | 退费试算（不落库） |
| POST | `/api/fin/education/refunds` | `fin:education:write` | `Idempotency-Key` | 退费申请 |
| GET | `/api/fin/education/refunds` | `fin:education:read` | — | 退费单查询 |
| POST | `/api/fin/education/refunds/{refundId}/approve` | `fin:education:refund` | `Idempotency-Key` | 审批（通过/驳回） |
| POST | `/api/fin/education/refunds/{refundId}/confirm-paid` | `fin:education:refund` | `Idempotency-Key` | 线下退回确认（凭证号必填） |
| POST | `/api/fin/education/refunds/{refundId}/retry` | `fin:education:refund` | `Idempotency-Key` | 退回失败重试 |
| POST | `/api/fin/education/reductions` | `fin:education:write` | `Idempotency-Key` | 减免/奖助登记 |
| POST | `/api/fin/education/reductions/{reductionId}/approve` | `fin:education:write` | `Idempotency-Key` | 减免审批（落账） |
| GET | `/api/fin/education/reductions` | `fin:education:read` | — | 减免查询 |
| POST | `/api/fin/education/invoices` | `fin:education:write` | `Idempotency-Key` | 开票（按缴费流水） |
| POST | `/api/fin/education/invoices/{invoiceId}/red-flush` | `fin:education:refund` | `Idempotency-Key` | 票据红冲 |
| GET | `/api/fin/education/arrears` | `fin:education:read` | — | 欠费与账龄查询 |
| GET | `/open/v1/edu/tuition/bills` | 开放 scope `edu.tuition.read` | — | 学生/家长查本人账单（脱敏） |

通用要求：写接口 `Idempotency-Key`（建议 `{resource}:{businessNo}`）；更新带 `If-Match`/`version`，冲突 `FL240321`；分页 `page` 缺省 1、`size` 缺省 20 上限 100；响应 `{code,message,requestId,data}`；金额一律 4 位小数 number。

### 7.1 批量出账请求/响应

```json
{
  "batchNo": "BB202612200001",
  "term": "2026-2027-1",
  "campusIds": ["cmp_01J9..."],
  "grades": ["2026"],
  "majorCodes": ["510201", "510202"],
  "feeItemIds": ["fit_01J9A1...", "fit_01J9A2..."],
  "dueDate": "2026-09-15",
  "includeStatuses": ["ENROLLED"]
}
```

```json
{
  "code": "OK", "message": "success", "requestId": "b4f17812-...",
  "data": {
    "batchNo": "BB202612200001",
    "total": 3000,
    "succeeded": 2988,
    "skipped": 9,
    "failed": 3,
    "elapsedMs": 214000,
    "failedItems": [
      { "studentNo": "2026510201000123", "code": "FL240621", "message": "学籍状态非在籍，已跳过" }
    ],
    "totalAmount": "21456000.0000"
  }
}
```

### 7.2 缴费请求/响应

```json
{ "billId": "tbl_01J9B1...", "amount": 6000.0000, "channel": "POS", "channelTradeNo": "POS20261220000123", "remark": "窗口刷卡" }
```

```json
{
  "code": "OK", "message": "success", "requestId": "9c2f...",
  "data": {
    "paymentId": "tpy_01J9P1...", "paymentNo": "TPY20261220000045",
    "billId": "tbl_01J9B1...", "amount": "6000.0000",
    "status": "SUCCESS", "paidAt": "2026-12-20T03:12:44Z",
    "billStatus": "PARTIALLY_PAID", "paymentStatus": "PARTIALLY_PAID",
    "payableAmount": "12000.0000", "paidAmount": "6000.0000",
    "receiptStatus": "ISSUED", "receiptNo": "FP2026122000088"
  }
}
```

### 7.3 退费试算请求/响应

```json
{ "billId": "tbl_01J9B1...", "refundType": "WITHDRAW", "calcMode": "BY_COURSE_HOURS", "effectiveDate": "2027-03-01", "consumedHours": 120 }
```

```json
{
  "code": "OK", "message": "success", "requestId": "7a1c...",
  "data": {
    "billId": "tbl_01J9B1...",
    "paidNetAmount": "12000.0000",
    "baseAmount": "12000.0000",
    "totalHours": 320,
    "consumedHours": 120,
    "refundRatio": 0.6250,
    "refundAmount": "7500.0000",
    "deductedAmount": "4500.0000",
    "ruleCode": "BY_COURSE_HOURS",
    "tailDiff": "0.0000",
    "breakdown": [
      { "lineNo": 1, "feeType": "TUITION", "base": "10000.0000", "refund": "6250.0000" },
      { "lineNo": 2, "feeType": "ACCOMMODATION", "base": "2000.0000", "refund": "1250.0000" }
    ]
  }
}
```

### 7.4 错误码

| 码 | HTTP | 含义 | 典型场景 |
| --- | --- | --- | --- |
| `FL240121` | 400 | 收费项目/金额/规则参数非法 | 金额为负、比例越界、缺票据模板 |
| `FL240221` | 409 | 重复出账或重复批次 | 同学生同学期已有 `TERM` 账单 |
| `FL240222` | 409 | 账单状态不允许该操作 | 已缴清再收费、作废单收费 |
| `FL240223` | 409 | 缴费金额不符或重复缴费 | 超应付、同渠道流水重复 |
| `FL240224` | 409 | 退费金额超过可退金额 | 超退 |
| `FL240225` | 409 | 退费/减免状态不允许 | 未审批即执行、重复审批 |
| `FL240226` | 409 | 减免后应付低于已缴 | 已缴清再减免 |
| `FL240227` | 409 | 批次内学生重复或批次号冲突 | 同批重复学生 |
| `FL240228` | 409 | 票据已开具/已红冲 | 重复开票、重复红冲 |
| `FL240229` | 409 | 学期/账期已关闭 | 关账后出账或退费 |
| `FL240321` | 409 | 并发或版本冲突 | 扣款与窗口收款抢同一账单 |
| `FL240421` | 403 | 数据范围外（跨校区/非授权） | 非本校区收费员 |
| `FL240521` | 404 | 项目/账单/缴费/退费/减免不存在 | 跨租户不可见 |
| `FL240621` | 422 | 前置条件不满足（学籍非在籍、未配置项目） | 已退学学生出账 |
| `FL240721` | 503 | 依赖不可用（银行、聚合支付、票据、总账、学籍） | 连接器超时 |
| `FL240821` | 429/503 | 容量或限流 | 单批超 5000 学生、扣款队列满 |

> 段位说明：FIN 教育扩展占用 `FL24` 序号块 `21-29`；业务状态类集中在 `FL2402xx`（21-29），参数/并发/权限/不存在/前置/依赖/容量类使用同序号块的对应类别位（如 `FL240121`、`FL240421`），不与 FIN 医疗扩展冲突。通用错误 `FL1004xx` 由平台统一返回，本模块不重复定义。

---

## 8. 领域事件

| 事件 | 触发 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.fin.education.bill.issued.v1` | 出账/减免重算/补缴 | `billId`、`billNo`、`studentId`、`studentNo`、`term`、`billType`、`totalAmount`、`reductionAmount`、`payableAmount`、`dueDate`、`changeType`（`ISSUED/REDUCED/SUPPLEMENT`）、`batchNo`、`revision`、`effectiveAt`（账单生效日） | EDU-V02（feeStatus）、EDU-V03（录取待缴）、OAC-V01（家长通知）、BI、总账（应收） | 蓝图已列 |
| `fl.fin.education.payment.received.v1` | 缴费成功（含代扣） | `paymentId`、`paymentNo`、`billId`、`studentId`、`amount`、`channel`、`channelTradeNo`、`paidAt`、`paidAmount`、`paymentStatus`、`receiptNo`、`revision`、`effectiveAt`（到账时间） | EDU-V02（feeStatus）、EDU-V03（缴费确认）、OAC-V01、BI、P1-3（核销）、总账 | 蓝图已列 |
| `fl.fin.education.refund.approved.v1` | 退费审批通过 | `refundId`、`refundNo`、`billId`、`studentId`、`refundType`、`calcMode`、`refundAmount`、`deductedAmount`、`effectiveDate`、`approverId`、`revision`、`effectiveAt`（生效日） | EDU-V02（状态联动）、BI、总账（预提） | 蓝图已列 |
| `fl.fin.education.refund.paid.v1` | 原路退回完成/线下确认 | `refundId`、`billId`、`studentId`、`refundAmount`、`payChannel`、`voucherNo`、`paidAt`、`revision`、`effectiveAt` | EDU-V02（feeStatus）、EDU-V03（录取撤销）、BI、总账 | 新增待登记 |
| `fl.fin.education.bill.overdue.v1` | 逾期判定（每日任务） | `billId`、`studentId`、`term`、`payableAmount`、`paidAmount`、`dueDate`、`overdueDays`、`revision`、`effectiveAt` | EDU-V02（欠费门禁）、OAC-V01（催缴）、BI | 新增待登记 |

规则：

1. Outbox 同事务；`topic = eventType`；分区键 `tenant_id + studentId`（按学生聚合，避免账单乱序）。
2. `revision` 与表 `version` 对齐；消费方维护「已处理最大 revision」并丢弃旧版本。
3. `effectiveAt`：账单生效日/到账时间/退费生效日/逾期判定日，与 `occurredAt` 分离；跨期事件（关账后到账）在 payload 中标 `accountingPeriod`。
4. 事件不含学生姓名、证件号、收款账号；金额为字符串化 decimal（4 位小数）避免浮点误差。
5. 新增事件须在 `ecosystem/contracts/events/` 登记并通过 CI 兼容性检查；`v1` 只允许新增可选字段。

---

## 9. 页面清单

应用：`fl-fin-education`，入口 `/apps/fin?tab=education`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `fee_item_config` | 收费项目与标准 | `?tab=education&rv=fee-items` | `fin:education:read/write` | 新建、复制上年、启停、按专业批量设置 | 空态、重复项目提示、停用影响提示 |
| `bill_batch` | 学期批量出账 | `?tab=education&rv=bill-batch` | `fin:education:bill` | 圈选学生、试算人数与金额、出账、看进度 | 超限提示、部分失败明细、进行中进度条 |
| `bill_list` | 账单管理 | `?tab=education&rv=bills` | `fin:education:read` | 查询、明细、作废、调账、导出 | 空态、作废原因必填、已关账只读 |
| `payment_desk` | 收费台 | `?tab=education&rv=payment` | `fin:education:write` | 扫码/输学号、试算、收款、打票据 | 超缴拦截、票据失败降级（手工票号）、重复缴费提示 |
| `deduct_batch` | 批量扣款 | `?tab=education&rv=deduct` | `fin:education:bill` | 生成批次、提交银行、查看成功率、重试失败笔 | 无在途空态、失败明细导出、连接器不可用降级条 |
| `reduction_board` | 减免与奖助 | `?tab=education&rv=reductions` | `fin:education:read/write` | 登记、审批、查看落账结果 | 已缴清拦截提示、依据附件缺失提示 |
| `refund_list` | 退费单 | `?tab=education&rv=refunds` | `fin:education:read` | 试算、提交、查看审批链与票据 | 空态、可退金额上限提示 |
| `refund_approve` | 退费审批 | `?tab=education&rv=refund-approve` | `fin:education:refund` | 通过/驳回、查看试算与历史、执行退回 | 待办空态、金额分级提示、SoD 拦截提示 |
| `arrears_board` | 欠费与催缴 | `?tab=education&rv=arrears` | `fin:education:read` | 账龄分析、导出、批量催缴 | 空态、发送失败提示 |
| `invoice_center` | 票据中心 | `?tab=education&rv=invoices` | `fin:education:read/write` | 开票、红冲、手工票号补录、查验 | 连接器降级条、红冲失败待办 |

要求：收费台支持键盘流「学号 → 回车 → 试算 → 收款 → 打印」，单笔 ≤ 3 次点击；金额展示千分位 + 4 位小数；退费审批页必须并排展示「试算依据 / 审批链 / 票据状态」。

---

## 10. 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 3000 学生、3 个收费项目 | 批量出账 | < 5 分钟完成；账单数 = 3000，明细行数 = 9000，`total_amount` 合计 = 项目标准 × 人数（尾差 0.0000） |
| A2 | 同 `batchNo` 重复提交 | 再次出账 | 返回首次批次结果，不产生新账单，`skipped` 计数正确 |
| A3 | 3000 笔批量扣款 | 提交银行代扣 | 成功率 ≥ 99.5%，失败笔明细可导出，余额为 0 的失败可重试成功 |
| A4 | 同一 `channelTradeNo` 回调重复投递 3 次 | 处理回调 | 只入账 1 次，`paid_amount` 不重复累加，返回首次结果 |
| A5 | 已缴 12000、总课时 320、已消耗 120 | 按课时退费试算 | `refundAmount=7500.0000`，`deductedAmount=4500.0000`，明细合计 = 应退 |
| A6 | 账单仅缴 6000 | 申请退 8000 | 返回 `FL240224`，可退上限 6000.0000 |
| A7 | 退费单走完两级审批并原路退回 | 查看追溯 | 可依次看到试算、审批链（2 人 2 时间戳）、退回流水号、票据红冲票号，无缺失字段 |
| A8 | 已缴清账单 | 申请减免 1000 | 返回 `FL240226`，提示转退费；转为退费后成功 |
| A9 | 学籍 `WITHDRAWN` 的学生在批次名单内 | 批量出账 | 该生跳过并出现在 `failedItems`，其余正常出账 |
| A10 | 账期已关账 | 出账/退费 | 返回 `FL240229`；查询与导出正常 |
| A11 | `e-invoice` 不可用 | 窗口收费 | 收款成功，`receiptStatus=MANUAL`，补录票号后 `ISSUED`；退费红冲转手工并留痕 |
| A12 | 非本校区收费员 | 查询他校区账单 | `403 / FL240421`，审计留痕 |
| A13 | 学生连续两学期各一张账单 | 学期切换后查询 | 两学期账单独立，`payment_status` 不串，欠费只计当前学期 |
| A14 | 同一账单并发「批量扣款 + 窗口收款」 | 同时提交 | 仅 1 笔成功，另一笔 `FL240321`，`paid_amount` 不超过 `payable_amount` |
| A15 | 申请人同时具备审批权限 | 审批自己的退费单 | 拒绝（`FL240421`），SoD 生效 |

---

## 11. 依赖关系

### 11.1 依赖单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| `P1-3` 应收与收入 | 应收单、核销、账龄 | 阻断对账口径；可降级为「只出账单不对应收」，需书面确认 |
| `P0-4` 总账 | 科目、凭证、期间关账 | 阻断收入确认与关账控制；`FL240229` 失效，改为手工控制 |
| `P1-6` 税务与发票 | 税码、发票池、增值税汇总 | 阻断增值税发票；财政票据（`FINANCIAL_RECEIPT`）不受影响 |
| `EDU-V02` 学籍与异动 | 学生名单、学籍状态、退学/休学事件 | 阻断批量出账取数与退费联动；可导入学生名单，退费转人工 |
| `EDU-V01` 教务 | 总课时（按课时退费） | 降级为人工填写 `consumedHours`/`totalHours` |
| `EDU-V03` 招生 | 定金/首期账单来源 | 不影响学期收费，仅影响招生缴费确认联动 |
| `PLT-V02` 数据范围 | 校区隔离 | 单校区部署，套件 `BOUNDARY_ONLY` |
| `PLT-V01` 套件安装 | 扩展表与菜单物化 | 阻断安装 |
| `BI-V01` 数据集（P1） | 学费收入、欠费、退费数据集 | 仅影响看板 |

### 11.2 模块依赖

| 方向 | 模块 | 交互 |
| --- | --- | --- |
| 上游 | `EDU-V02` | 消费 `registered`/`status_changed`/`graduated` 维护出账名单与欠费状态 |
| 上游 | `EDU-V01` | 读教学计划 `totalHours` 供按课时退费 |
| 下游 | `EDU-V02` | 发布 `payment.received`/`overdue` 驱动 `feeStatus` |
| 下游 | `EDU-V03` | 发布 `payment.received` 驱动录取缴费确认 |
| 旁路 | `P1-3`/`P0-4`/`P1-6` | 应收、总账、税务引用与事件 |
| 旁路 | `OAC-V01` | 家长缴费/欠费/退费通知 |

### 11.3 `extension.yaml` 片段

```yaml
code: FIN-V02
name: 教育收费与退费
version: 1.0.0
host_domain: FIN
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
requires_units: [P1-3, P0-4, P1-6]
requires_extensions: [EDU-V02]
optional_connectors: [e-invoice, bank-enterprise, aggregate-payment]
entities:
  - fin_edu_fee_item
  - fin_edu_bill
  - fin_edu_bill_line
  - fin_edu_payment
  - fin_edu_refund
  - fin_edu_reduction
  - fin_edu_refund_log
apis:
  - POST /api/fin/education/bills/batch
  - POST /api/fin/education/payments
  - POST /api/fin/education/payments/batch-deduct
  - POST /api/fin/education/refunds/quote
  - POST /api/fin/education/refunds
  - POST /api/fin/education/refunds/{id}/approve
  - GET /api/fin/education/arrears
events:
  - fl.fin.education.bill.issued.v1
  - fl.fin.education.payment.received.v1
  - fl.fin.education.refund.approved.v1
  - fl.fin.education.refund.paid.v1
  - fl.fin.education.bill.overdue.v1
permissions: [fin:education:read, fin:education:write, fin:education:bill, fin:education:refund]
feature_flags:
  - { key: fin.education.bill_batch_max_students, default: "5000" }
  - { key: fin.education.deduct_retry_max, default: "3" }
  - { key: fin.education.refund.by_hours_enabled, default: "true" }
  - { key: fin.education.refund.term_ratio_table, default: "2w:0.9,1m:0.7,mid:0" }
  - { key: fin.education.refund.approval_levels, default: "5000,50000" }
  - { key: fin.education.allow_partial_payment, default: "true" }
  - { key: fin.education.allow_overpay_to_prepay, default: "false" }
data_scope_dimensions: [legal_entity, campus, department]
```

### 11.4 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | 4 个权限码、5 个事件、`P1-3`/`P0-4`/`P1-6` 登记 | 终止 |
| `RESOLVE_EXTENSIONS` | 宿主 FIN 版本、`EDU-V02` 闭包 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 宿主 schema 内建 7 张 `fin_edu_*` 表（前缀隔离）+ 部分唯一索引 | 回滚 |
| `BIND_CONNECTORS` | `e-invoice`、`bank-enterprise`、`aggregate-payment` 绑定与证书校验 | 可跳过，能力降级（见 §11.5） |
| `BOOTSTRAP_MASTER_DATA` | 项目类型、票据类型、退费规则模板、账龄区间、扣款失败码字典 | 回滚 |
| `APPLY_DATA_SCOPE` | 校区默认规则（收费员仅本校区） | 回滚 |
| `SAMPLE_DOCS` | 3 个收费项目 + 30 张账单样例（脱敏） | 可跳过 |
| `VERIFY_CAPABILITIES` | `tuition.billing` 可用 | 阻断激活 |

### 11.5 连接器与降级

| 连接器 | 能力 | 认证级别 | 不可用时降级 |
| --- | --- | --- | --- |
| `e-invoice` | 开票、查验、红冲（财政票据/增值税发票） | C2 | 手工登记票号（`receipt_status=MANUAL`），红冲转「手工红冲 + 附件」，待办提醒补录 |
| `bank-enterprise` | 余额、代扣、回单、原路退回 | C3 | 导出扣款文件线下发起 + 回单批量导入；退费转线下退回 + 出纳确认 |
| `aggregate-payment` | 在线支付（微信/支付宝/银联）与退款 | C2 | 关闭在线支付入口，仅窗口/线下登记；已支付订单退款转人工 |
| `education-platform` | 在线教学 | — | **MVP 不做**，仅登记 |

约束：连接器只持有映射与同步状态（`plt_connector*`），不得写 `fin_edu_*`；所有记账入口必须是域 API 或带签名回调（`/payments/{id}/notify`），回调验签失败返回 `FL240421` 且不入账。

### 11.6 数据范围与合规

- 数据范围：`campus` 强制、`department` 用于院系口径；收费员默认仅本校区，跨校区 `FL240421`；家长端仅本人子女。
- 金额与票据合规：财政票据号与红冲记录保留 ≥ 10 年；退费必须原路退回（无法原路时需审批 + 出纳凭证）；禁止删除任何账单/流水/退费单，只允许作废并留痕。
- 个人信息：账单只存 `student_no` 与姓名（展示用，可选脱敏），不存证件号与银行卡明文；收款账号密文 + 后四位展示。
- 审计：出账、作废、调账、冲正、退费、减免、票据操作全部写 `fin_edu_refund_log` 或平台审计中心，可按 `billId`/`studentNo` 反查。
- 收入确认口径：以 `paid_at` 归属会计期间（`accountingPeriod`），跨期到账在事件与报表中单独列示，供总账调整。
