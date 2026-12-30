# P25 供应链三单元集成与真实模式联调报告

- 基线：`e7454fc`（P23 全面预算 / 税务与发票）
- 后端来源：`47f289f`（`scm-backend`）
- 前端来源：`59af82e`（`scm-frontend`）
- 集成分支：`scm-integration`
- 代码集成提交：`5163bcf852cfba5d0fff5a8c3d75bb20a9ba9fae`
- 最终交付分支：`scm-complete`（指向包含本报告的最终提交）
- 运行日期：2026-12-18

## 1. 合并与冲突

两次合并均使用 `--no-ff`，保留两条交付历史：

1. `merge: 供应链三单元后端（47f289f）并入 P23 基线 e7454fc`
2. `merge: 供应链微应用前端（59af82e）并入集成分支`

**冲突：无。** 后端改动集中在 `domains/scm`、`ecosystem/contracts/openapi/scm.yaml`、IAM 权限与工作台应用种子；前端改动集中在 `web/scm-app`、`web/workbench` 装载入口。两个 bundle 均未修改根 `README.md`，因此根 README 无冲突，由本次集成统一补齐供应链能力、P1 进度、启动端口与验证结果。

## 2. 契约核对与最小修正

以 `ecosystem/contracts/openapi/scm.yaml` + `domains/scm` 为唯一契约基线，修正前端真实模式适配层，不改后端业务规则（仅修正盘点实盘数量 0 的校验，见 2.15）。

| # | 能力 | 原前端假设 | 后端契约 | 修正 |
| --- | --- | --- | --- | --- |
| 2.1 | 路径 | `/api/scm/purchase/**`、`/api/scm/inventory/**` | 扁平资源：`/requisitions`、`/rfqs`、`/orders`、`/receipts`、`/prices`、`/warehouses`、`/materials`、`/stocks`、`/stock-movements`、`/stocktakes`、`/reservations`、`/alerts` | `web/scm-app/src/api.js` 真实模式全部改走契约路径；mock 保留旧路径 |
| 2.2 | 详情结构 | 平铺 | 供应商 `{supplier, qualifications, evaluations}`；询价 `{rfq, quotes}` | `backend.js` 统一解包 |
| 2.3 | 状态枚举 | `ACTIVE / PENDING_REVIEW / BLACKLIST / PARTIAL_RECEIVED` | `APPROVED / PENDING / BLACKLISTED / PARTIALLY_RECEIVED`；请购/订单 `PENDING`；询价 `QUOTING / EVALUATED`；盘点 `COUNTING / COMPLETED / ADJUSTED` | 适配层双向映射，界面字典不变 |
| 2.4 | 供应商字段 | 分类编码、`grade / buyer / shortName / website / 注册资本` | `categoryId / level / taxNo / 联系人 / 地址 / bankName / bankAccount / paymentTerms / remark` | 表单收敛为契约字段；分类筛选改为 `level`；`latestScore / latestGrade / categoryName / levelLabel` 映射到界面 |
| 2.5 | 准入审核 | `POST /suppliers/{id}/review` 并传 grade/category | `POST /approve` 或 `/reject`，仅 comment/reason | 按 decision 路由；移除审核弹窗中不会生效的等级/分类 |
| 2.6 | 绩效评分 | 质量 35% + 交付 30% + 价格 20% + 服务 15%，≥90 为 A | 交付 30% + 质量 30% + 价格 20% + 服务 20%；≥90 `A_PLUS`、≥80 `A`、≥70 `B`、≥60 `C` | 前端公式、文案、mock、评级枚举同步；保留 `A_PLUS` 展示 |
| 2.7 | 请购单 | `no / department / requester / priority / budget / purpose` | `requisitionNo / departmentName / applicant / requiredDate / totalAmount / title / remark`，无 priority | 字段映射；行金额 `estimatedUnitPrice` |
| 2.8 | 询价比价 | 可独立建询价，报价只有单价，定标返回询价 | 必须 `requisitionId`；报价必须 `lines[]`；定标返回采购订单 | 询价弹窗新增已审批请购单选择；报价行由请购行合成；定标后回读询价 |
| 2.9 | 采购订单 | `totalAmount` 含税；可写 `taxRate / paymentTerm / warehouseId` | `amountNet` 未税、`taxAmount`、`totalAmount` 含税；`paymentTerms`；订单无仓库 | 适配层区分未税/税额/含税；收货弹窗新增仓库选择 |
| 2.10 | 收货/退货 | 一次 POST 完成出入库 | `POST /orders/{id}/receipts` 建 DRAFT → `POST /receipts/{id}/confirm` 过账；退货传 `type=RETURN` | 适配层编排「建单 + 确认」两次调用 |
| 2.11 | 库存字段 | `onHand / reserved / available / avgCost` | `quantity / reservedQuantity / availableQuantity / avgCost` | 适配层映射；汇总按物料/仓库聚合 |
| 2.12 | 库存流水 | `type / date / no / sourceNo` | `movementType / occurredAt / sourceRef`；类型 `RECEIPT / RETURN / ISSUE / TRANSFER_IN / OUT / STOCKTAKE_GAIN / LOSS` | 映射为界面入库/出库/调拨/调整，保留 `balanceAfter` |
| 2.13 | 盘点 | 一次批量 count，关闭即调整 | `DRAFT→COUNTING→COMPLETED→ADJUSTED`：`start` → 逐行 `lines/{lineId}/count` → `complete` → `adjust` | 适配层编排四步 |
| 2.14 | 安全库存预警 | 预警行自带缺口金额、等级 | `StockAlert` 仅 `quantity / safetyStock / status` | 关联 `/stocks` 补移动加权成本，派生缺口、等级、缺口金额 |
| 2.15 | 盘点实盘 0 | 前端允许 0 | 原后端 `requireQuantity` 拒绝 0 | 仅盘点行改为允许 `>= 0`（负数仍拒绝）；库存出入库/调拨数量仍必须 > 0 |
| 2.16 | 未提供端点 | `/meta`、全局 `/suppliers/evaluations`、`/inventory/valuation`、手工入库 | 契约未提供 | `/meta` 真实模式返回标准选项；绩效台账按在册供应商聚合；估值由库存聚合；真实模式隐藏手工入库并提示走采购收货 |
| 2.17 | 权限点 | `supplier:review/evaluate/block`、`purchase:receive/price`、`inventory:transfer/count/reserve` | IAM 九个：`supplier:read/write/approve`、`purchase:read/write/approve`、`inventory:read/write/adjust` | 前端权限常量与硬编码提示全部改为九个契约权限；收货/退货要求 write+approve；调拨复用 inventory:write；盘点调整 inventory:adjust |
| 2.18 | 运行时 | `start-local.sh` 未启动 `scm-app` | 工作台从 `http://localhost:5182/scm-app.js` 装载 | 补齐 `fl-scm-app` 启动与端口说明；工作台 SCM 订阅应用为 4 个（聚合 + 三单元），总订阅 21 / 总数 23 |

## 3. 业务口径

- 供应商：`DRAFT → PENDING → APPROVED / REJECTED`；冻结/解冻、黑名单为独立动作；季度评估回写 `latestScore / latestGrade`。
- 采购：询价必须来自已审批请购单；定标自动生成 DRAFT 采购订单；订单 `DRAFT → PENDING → APPROVED → RECEIVED / PARTIALLY_RECEIVED`；收货与退货均在确认时生成库存流水并回写订单净收货数。
- 库存：收货入库按移动加权平均重算成本；出库、调拨、退货、盘点均保留数量、单位成本、金额与变动后余额；盘点 `adjust` 后账面数量等于实盘数量。
- 安全库存：`quantity < safetyStock` 触发预警；实盘为 0 时进入 CRITICAL 等级。

## 4. 测试与联调结果

| 项 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端测试 | `mvn -B test` | 18 个模块（16 个含测试）288 个用例，0 失败 / 0 错误 / 0 跳过；SCM 14 个用例覆盖供应商、采购、库存、权限、租户隔离、RLS、事件幂等、种子 |
| 前端依赖与构建 | `npm install`、`npm run build` | 10 个前端产物全部通过（新增 `scm-app`） |
| 工作台测试 | `npm test -w @fl/workbench` | 5 个文件 / 29 个用例通过 |
| 供应链微应用测试 | `npm test -w @fl/scm-app` | 5 个文件 / 28 个用例通过 |
| H2 全链路冒烟 | `python3 scripts/smoke-test.py` | 245 项断言全部通过；新增供应链三单元 39 项 |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres` + 同上 | 245 项断言全部通过；`fenglin` 非超级用户 + `FORCE ROW LEVEL SECURITY`，`fl_scm` 23 张表 23 条 RLS 策略生效 |
| 供应商真实联调 | 浏览器 `/apps/scm?tab=supplier` | 新建 → 提交准入 → 审核通过 → 评分 92.8/A+ → 冻结 → 解冻 → 黑名单；全部命中 `/api/scm/suppliers/**` |
| 采购真实联调 | 浏览器 `/apps/scm?tab=purchase` | 请购 PR-202612-0005 → 审批 → 询价 → 报价 6,400 → 定标 PO-202612-0005 → 审批 → 收货 5 → 退货 2；订单净收货 3/5，状态 PARTIALLY_RECEIVED |
| 库存真实联调 | 浏览器 `/apps/scm?tab=inventory` | 收货入库 → 出库 1 → 调拨 1（目标仓 +1）→ 盘点差异调整；实盘 3、账面 3，库存金额 = 数量 × 移动加权成本；预警显示工业交换机 4/10、缺口 6 |

真实模式核对：浏览器网络请求均为 `http://localhost:8080/api/scm/**`（经网关转发 8094），未出现 `/api/scm/inventory/**` 或 `/api/scm/purchase/**` 旧路径；页面数据来自 PostgreSQL / H2 的 SCM 库，不是 mock 种子。

端口说明：本机 8087（HCM 默认）与 8088（FIN 默认）被预览代理占用，使用 `FL_HCM_PORT=18087`、`FL_FIN_PORT=18088`，并同步 `FL_HCM_HEALTH_URL` / `FL_FIN_HEALTH_URL`；SCM 服务 8094、SCM 前端 5182 未占用。PostgreSQL 预建 12 个 `fl_*` 库，服务连接池叠加时 `max_connections >= 600`。

## 5. 未完成项与已知限制

1. **供应商资质新增/上传未接前端**：契约提供 `POST /suppliers/{id}/qualifications`，本期只保留详情展示；新建供应商表单不登记资质，演示供应商资质来自种子数据。
2. **供应商分类选择未开放**：新建表单使用契约 `level`（战略/重点/一般/临时），未提供 `categoryId` 下拉；后端 `categoryId` 可为空，分类名称在种子供应商中正常展示。
3. **全局绩效台账为前端聚合**：契约没有全局 `/suppliers/evaluations`，适配层按在册供应商逐个拉取后合并、分页；供应商数量很大时建议后端增加聚合端点。
4. **`/meta` 与估值**：契约无元数据与库存估值聚合端点，真实模式使用标准选项常量、前端聚合库存估值。
5. **手工入库**：契约无手工入库端点，真实模式隐藏「入库」按钮，入库统一走采购收货；mock 保留手工入库演示。
6. **采购订单仓库**：订单模型不含 `warehouseId`，收货时必须选择仓库；订单详情「收货仓」显示为空。
7. **列表行数**：请购/订单/盘点分页项不含 `lines`，列表显示「明细见详情」，详情页才加载行。
8. **预警成本**：预警实体不含成本，缺口金额通过 `/stocks` 关联计算；若物料在多个仓库有不同成本，按物料首个库存成本近似。
9. **盘点 0 数量**：本次已允许实盘 0；若后端其他校验仍将 0 视为非法，以实际服务版本为准。
10. **浏览器联调数据**：为验证真实链路，演示库中新增 `SCM Browser Supplier`、`PR/PO-202612-0005`、`ST-202612-0003` 等联调单据；H2 重启即清空，PostgreSQL 需按需清理。
