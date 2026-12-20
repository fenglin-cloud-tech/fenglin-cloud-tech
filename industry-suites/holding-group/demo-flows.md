# 集团控股行业套件 · 端到端演示流程

演示租户：`tnt_demo`（丰麟云创示范集团）。单号与页面均来自仓库已实现单元；法人主体与合并架构取自本套件 `master-data/08-legal-entity.csv`、`09-group-entity.csv`。
每条流程给出：参与角色、单据链、跨域联动事件、页面路径、验收断言、已知限制。

## 流程 1：月度结账到合并三表（单体关账→内部交易对账→抵消→合并报表）

- 参与角色：FINANCE_ACCOUNTANT（合并报表会计）、FINANCE_MANAGER（集团财务总监）、FINANCE_VIEWER（板块财务分析员）
- 场景：集团月度关账与三张合并报表出具

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 单体关账 | 各法人期间关闭，状态 `CLOSED`，产生关账事件 | `/apps/fin` |
| 2 | 查看合并架构与持股 | `LE-HOLDING` 下 3 家 FULL + 1 家 EQUITY（40%） | `/apps/fin?tab=consolidation&cnsec=structure` |
| 3 | 内部交易登记与对账 | 内部购销与内部往来按法人对登记，差异逐条核对 | `/apps/fin?tab=consolidation&cnsec=intercompany` |
| 4 | 生成抵消分录 | 内部收入/成本、内部应收/应付抵消分录生成 | `/apps/fin?tab=consolidation&cnsec=eliminations` |
| 5 | 执行合并 | 合并批次运行，生成合并资产负债表/利润表/现金流量表 | `/apps/fin?tab=consolidation&cnsec=statements` |
| 6 | 多口径披露 | 按披露口径查看合并数（仅单维度） | `/apps/fin?tab=consolidation&cnsec=disclosure` |
| 7 | 集团驾驶舱查看 | 收入、毛利率、人数按板块/法人下钻 | `/apps/bi?tab=dashboard` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| FIN 总账 | FIN 合并 | `fl.fin.period.closed.v1` | 单体关账后进入合并流程 |
| FIN 合并 | BI | `fl.fin.consolidation.completed.v1` | 合并完成事实供驾驶舱消费 |
| FIN 合并 | FIN 总账 | 抵消分录回写 | 抵消结果留痕，不修改单体账 |

验收断言：
- 3 家 FULL 法人全部纳入合并范围，40% 参股的 `LE-SCM` 按 EQUITY 不进入合并三表。
- 合并三表金额 = 单体合计 − 抵消合计，可逐项复算。
- 合并批次留存执行时间与操作人。

已知限制：合并仅按持股架构单维度；内部交易需人工标记配对，无自动识别（G-02）；长投与投资收益不自动核算（G-01）。

## 流程 2：资金计划到银企支付（计划→审批→指令→支付→回写总账）

- 参与角色：FINANCE_MANAGER（资金主管）、FINANCE_ACCOUNTANT（集团财务总监授权的会计）
- 场景：集团资金中心按周编制资金计划并统一支付

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 维护银行账户 | 各法人账户登记，按板块归集 | `/apps/fin?tab=treasury&tysec=accounts` |
| 2 | 编制资金计划 | 按法人主体与期间编制收付计划 | `/apps/fin?tab=treasury&tysec=plans` |
| 3 | 生成付款指令 | 按应付到期与合同付款计划生成指令 | `/apps/fin?tab=treasury&tysec=instructions` |
| 4 | 支付执行 | 指令经银企直联执行，回写执行状态 | `/apps/fin?tab=treasury&tysec=instructions` |
| 5 | 头寸与归集查看 | 账户余额、头寸与归集关系 | `/apps/fin?tab=treasury&tysec=positions`、`tysec=sweep` |
| 6 | 付款凭证 | 支付执行生成付款凭证 | `/apps/fin` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| GRC 合同 | FIN 应付 | `fl.grc.contract.signed.v1` | 合同签署后形成付款计划与应付依据 |
| FIN 资金 | FIN 总账 | `fl.fin.treasury.payment.executed.v1` | 支付执行回写总账 |
| FIN 应付 | FIN 资金 | `POST /api/fin/treasury/instructions` | 应付到期进入付款指令 |

验收断言：
- 资金计划金额与付款指令合计一致（按同一期间与法人）。
- 支付执行后总账生成付款凭证，金额与指令一致。
- 头寸页可看到该账户余额变化。

已知限制：无法人间内部计价、计息与内部结算单（G-04）；跨租户集团资金视图不存在（G-09）。

## 流程 3：预算编制到执行监控（下达→编制→审批→占用→差异预警）

- 参与角色：FINANCE_MANAGER（集团财务总监）、FINANCE_VIEWER（板块财务分析员）、PROJECT_MANAGER（投资项目负责人）
- 场景：年度预算自上而下下达、子公司编制、执行偏差预警

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 编制集团预算 | 按集团-板块-法人三级录入预算项 | `/apps/fin?tab=budget` |
| 2 | 版本提交与审批 | 预算版本 `DRAFT→APPROVED` | `/apps/fin?tab=budget` |
| 3 | 预算执行占用 | 采购、费用与项目支出占用预算额度 | `/apps/fin?tab=budget` |
| 4 | 差异与预警 | 执行率超阈值产生预警（`fin_budget_alert`） | `/apps/fin?tab=budget` |
| 5 | 投资项目预算对齐 | 项目预算引用集团预算额度 | `/apps/pm?tab=project&sub=baseline` |
| 6 | 板块经营分析 | 预算 vs 实际按板块下钻 | `/apps/bi?tab=analysis` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| FIN 预算 | 通知 | `fl.fin.budget.approved.v1` | 预算审批通过通知编报单位 |
| FIN 预算 | 通知 | `fl.fin.budget.alert.v1` | 超预算预警 |
| PM 项目 | FIN 预算 | `GET /api/pm/projects/{id}/budget` | 投资项目预算与集团预算对齐 |

验收断言：
- 预算版本审批后不可直接修改，需新版本。
- 执行占用后可用额度减少，预警记录可按阈值检索。
- 板块分析中预算与实际两列可按法人拆分。

已知限制：无滚动预测与双向编制（G-05）；预算与实际对比数据集需自行在 BI 语义层配置（G-06）。

## 流程 4：合同审批到审计整改（合同→付款→审计发现→整改→法务）

- 参与角色：LEGAL_COUNSEL（集团法务顾问）、AUDIT_MANAGER（集团审计监察经理）、FINANCE_MANAGER（集团财务总监）、OA_ADMIN（集团行政管理员）
- 场景：服务类合同签署后进入付款，内审发现付款条款问题并要求整改

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 合同起草与审批 | 合同 `DRAFT→APPROVED`，条款与相对方落库 | `/apps/grc` |
| 2 | 合同签署 | 签署后状态 `SIGNED`，产生签署事件 | `/apps/grc` |
| 3 | 付款与应付 | 按合同付款计划生成应付与付款 | `/apps/fin?tab=ap` |
| 4 | 审计计划与底稿 | 审计项目建立，底稿与抽样记录 | `/apps/grc?tab=audit&sub=plans` |
| 5 | 审计发现 | 发现付款早于合同约定节点，登记问题 | `/apps/grc?tab=audit&sub=findings` |
| 6 | 整改跟踪 | 整改任务派发到责任部门并跟踪关闭 | `/apps/grc?tab=audit&sub=findings` |
| 7 | 法务升级（可选） | 涉及违约的转法务案件 | `/apps/grc?tab=legal&sub=cases` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| GRC 合同 | FIN 应付 | `fl.grc.contract.signed.v1` | 合同签署后形成付款依据 |
| GRC 审计 | OAC | `fl.grc.audit.finding.raised.v1` | 审计发现转整改任务 |
| GRC 合同 | 通知 | `fl.grc.contract.renewal.due.v1` | 合同到期提醒 |

验收断言：
- 合同状态经 `DRAFT→APPROVED→SIGNED`，签署人可追溯。
- 审计发现可关联具体合同与付款单据。
- 整改关闭后审计问题状态不再为 `OPEN`。

已知限制：审计整改数据集需自建（G-06）；法人级数据隔离缺失，子公司合同对总部与兄弟公司均可见（G-03、G-09）。
