# 流程制造行业套件 · 端到端演示流程

演示租户：`tnt_demo`（丰麟云创示范集团）；单号前缀与页面均来自仓库已实现单元，可在本地运行环境复现。
每条流程给出：参与角色、单据链、跨域联动事件、页面路径、验收断言、已知限制。
流程中的产品/物料/工艺路线取自本套件 `master-data/`（`SKU-PMF-0001`、`RT-PMF-0001`）。

## 流程 1：配方到批次放行（配方→MPS→MRP→工单→投料报工→成品检验→批次追溯）

- 参与角色：PRODUCTION_PLANNER（生产计划员）、WORKSHOP_SUPERVISOR（车间主任）、OPERATOR（反应釜操作工）、QUALITY_INSPECTOR（QC 检验员）、QUALITY_MANAGER（QA 负责人）
- 适用场景：乳液成品月度排产与批次放行

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 查看配方与工艺路线 | `RT-PMF-0001` 版本 1，状态 `RELEASED`，5 道工序 | `/apps/mom?tab=bom&sub=routing` |
| 2 | 查看工序参数 | 反应温度 82℃、滴加 180min、保温 60min | `/apps/mom?tab=bom&sub=params` |
| 3 | 新建并确认 MPS | `MPS-2026-0002`，物料 `SKU-PMF-0001`，数量按吨计 | `/apps/mom?tab=planning&sub=mps` |
| 4 | 执行 MRP | 展开 `SKU-PMF-0003`（单体）、`SKU-PMF-0005`（乳化剂）等原料净需求 | `/apps/mom?tab=planning&sub=mrp` |
| 5 | 查看产能负荷 | 反应釜 A/B 线与灌装线按 1440/960 分钟负荷对比 | `/apps/mom?tab=planning&sub=capacity` |
| 6 | APS 排程与工单下达 | `APS-2026-0001` → `WO-2026-0001` 状态「已下达」 | `/apps/mom?tab=planning&sub=aps`、`sub=orders` |
| 7 | 派工 | `DSP-2026-0001`，工位绑定 `WC-REACT-A`，操作工 `u_demo_operator` | `/apps/mom?tab=execution&sub=dispatch` |
| 8 | 投料与报工 | `RPT-2026-0001`：良品产出、不良与工时记录 | `/apps/mom?tab=execution&sub=report` |
| 9 | 成品检验 | `QC-2026-0002` 固含、黏度、pH 检验项判定 | `/apps/mom?tab=quality&sub=inspection` |
| 10 | 批次追溯 | 批次链路含 `PRODUCE` 与 `INSPECT` 事件 | `/apps/mom?tab=quality&sub=trace` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| SCM 采购 | MOM 质量 | `fl.scm.goods.receipt.v1` | 原料收货后触发来料检验与批次建档 |
| MOM 计划 | MOM 执行 | `fl.mom.workorder.released.v1` | 工单下达后可派工投料 |
| MOM 执行 | MOM 质量 | `fl.mom.production.reported.v1` | 报工完成触发成品检验 |
| MOM 质量 | MOM 执行 | `fl.mom.quality.ncr.v1` | NCR 回写批次与返工处置 |

验收断言：
- `WO-2026-0001` 状态为「已下达」，`DSP-2026-0001` 存在且可完工。
- `RPT-2026-0001` 的良品 + 不良数量等于投料折算产出。
- `QC-2026-0002` 检验项与配方参数（固含 45%、pH 7.5）一致，可追溯到 `WO-2026-0001` 批次。

已知限制：检验判定不会自动改变库存批次状态，放行需人工在库存侧操作（G-12）；收率无法在页面直接查看（G-01、G-02）。

## 流程 2：原料采购到付款（请购→询价→订单→收货→批次入库→应付→付款）

- 参与角色：PROCUREMENT_MANAGER（采购经理）、WAREHOUSE_KEEPER（仓库管理员）、FINANCE_ACCOUNTANT（会计）、FINANCE_MANAGER（财务经理）
- 适用场景：单体与助剂月度补库、框架合同价执行

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 提交请购 | `PR-202612-0001`：单体 2000kg、乳化剂 300kg | `/apps/scm?tab=purchase&sub=requisitions` |
| 2 | 审批请购 | 状态 `APPROVED` | `/apps/scm?tab=purchase&sub=requisitions` |
| 3 | 询价比价 | `RFQ-202612-0001`，两家比价后选定 `SUP-PMF-0001` | `/apps/scm?tab=purchase&sub=rfq` |
| 4 | 下达采购订单 | `PO-202612-0001`，引用框架合同价格 | `/apps/scm?tab=purchase&sub=orders` |
| 5 | 收货确认 | `GR-202612-0001`，状态 `CONFIRMED`，生成到货批次号 | `/apps/scm?tab=purchase&sub=receipts` |
| 6 | 批次入库 | `scm_stock` 按 `batch_no` 增加原料库存，`avg_cost` 更新 | `/apps/scm?tab=inventory&sub=movements` |
| 7 | 登记采购发票 | 应付发票登记，形成账龄 | `/apps/fin?tab=ap&psec=invoices` |
| 8 | 付款核销 | 付款单核销，余额转入已付 | `/apps/fin?tab=ap&psec=payments` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| GRC 合同 | SCM 采购 | `GET /api/grc/contracts/{id}` | 采购订单引用框架合同条款与价格 |
| SCM 收货 | FIN 应付 | `fl.scm.goods.receipt.v1` | 收货事实驱动应付发票登记 |
| SCM 收货 | MOM 质量 | 人工触发 IQC | 待检批次进入检验 |
| FIN 应付 | FIN 总账 | `fl.fin.ap.payment.completed.v1` | 付款完成生成凭证 |

验收断言：
- `PR-202612-0001` 状态 `APPROVED`，`RFQ-202612-0001` 已授予 `SUP-PMF-0001`。
- 收货后 `scm_stock` 对应仓库物料数量增加且批次号唯一。
- 应付发票登记后账龄页面出现该供应商未付金额。

已知限制：收货与来料检验是两步人工动作，系统不会自动冻结待检库存（G-12）。

## 流程 3：来料不合格到供应商改进（IQC→NCR→8D→退货→供应商绩效）

- 参与角色：QUALITY_INSPECTOR（QC 检验员）、QUALITY_MANAGER（QA 负责人）、PROCUREMENT_MANAGER（采购经理）
- 适用场景：单体批次含量不达标，需要退货与供应商扣分

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 创建 IQC 检验 | `QC-2026-0003`，物料 `SKU-PMF-0003`，批次 `SKU-PMF-0003-B20261212` | `/apps/mom?tab=quality&sub=inspection` |
| 2 | 判定不合格 | 纯度检验项不达标，整体 `FAIL` | 同上 |
| 3 | 发起 NCR | `NCR-2026-0002`，缺陷类型与数量落库 | `/apps/mom?tab=quality&sub=ncr` |
| 4 | 建立 8D | D1-D8 填写，结案后 NCR 可关闭 | `/apps/mom?tab=quality&sub=ncr` |
| 5 | 退货处理 | 在收货单发起退货（`scm_goods_receipt.type=RETURN`） | `/apps/scm?tab=purchase&sub=receipts` |
| 6 | 供应商绩效 | 录入本期质量评分，更新评级 | `/apps/scm?tab=supplier&sub=performance` |
| 7 | 合同索赔（可选） | 依框架合同质量条款发起索赔，法务台账登记 | `/apps/grc?tab=legal&sub=cases` |

验收断言：
- `QC-2026-0003` 结果 `FAIL`，至少 1 个不合格检验项。
- `NCR-2026-0002` 可关联 8D 报告并关闭。
- 供应商 `SUP-PMF-0001` 当期质量评分被更新。

已知限制：质量评分需人工录入，不按检验结果自动计算（G-05）；退货不自动生成红字发票，需财务手工开票。

## 流程 4：设备点检到 OEE（点检→维修→停机→OEE→备件领用→资产核对）

- 参与角色：MAINTENANCE_TECHNICIAN（维修技师）、EQUIPMENT_ENGINEER（设备工程师）、WAREHOUSE_KEEPER（仓库管理员）
- 适用场景：反应釜搅拌故障停机与备件消耗分析

| 步骤 | 操作 | 单据/结果 | 页面 |
| --- | --- | --- | --- |
| 1 | 执行点检任务 | 点检任务完成，记录消耗工时 | `/apps/mom?tab=equipment&sub=maintenance` |
| 2 | 发起维修工单 | 维修工单记录故障描述、优先级与指派 | `/apps/mom?tab=equipment&sub=repair` |
| 3 | 领用备件 | 备件领用单关联 SCM 物料与仓库，扣减库存 | `/apps/mom?tab=equipment&sub=spare` |
| 4 | 登记停机 | 停机记录选择类型与原因码，起止时间落库 | `/apps/mom?tab=equipment&sub=downtime` |
| 5 | 查看 OEE | 可用率 / 性能 / 质量与综合 OEE | `/apps/mom?tab=equipment&sub=downtime` |
| 6 | 资产核对 | 设备关联的 EAM 资产卡片可查看原值与折旧 | `/apps/eam` |

跨域联动：

| 从 | 到 | 事件/接口 | 说明 |
| --- | --- | --- | --- |
| MOM 设备 | SCM 库存 | `POST /api/mom/spare-parts/issues` | 备件领用扣减库存 |
| MOM 设备 | EAM 资产 | `mom_equipment.eam_asset_id` | 设备台账关联固定资产卡片 |
| MOM 设备 | BI | `fl.mom.equipment.downtime.v1` | 停机事件可用于 OEE 分析 |

验收断言：
- 维修工单完成后停机分钟数 > 0，OEE 可用率下降。
- 备件领用后 `scm_stock` 对应物料数量减少。
- 设备台账可反查 EAM 资产编号。

已知限制：OEE 依赖人工停机记录，未接 DCS 实时采集（G-03）；连续装置的非计划降负荷无法计入停机（G-04）。
