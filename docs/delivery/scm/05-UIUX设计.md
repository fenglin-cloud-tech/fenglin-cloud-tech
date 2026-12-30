# 丰麟云供应链（SCM）UI/UX 设计

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-SCM-DOC-05 |
| 文档名称 | 丰麟云供应链 UI/UX 设计说明 |
| 版本 | v1.0.0 |
| 编写日期 | 2026-12-22 |
| 基线 | `fenglin-cloud-tech` `main@3bc3683` |
| 前端工程 | `frontend/apps/scm-app`（`@fl/scm-app`，Vue 3.5 + Vite 5） |
| 运行方式 | 独立开发端口 `5182`；生产构建为 ESM 库 `scm-app.js` + `scm-app.css`，工作台按 `/apps/scm` 装载 |
| 代码规模 | 5 个模块容器 + 31 个视图 + 5 个通用组件（共 41 个 `.vue`）+ 10 个测试文件，`styles.css` 2,558 行 |
| 评审状态 | 待评审 |

## 目录

1. [设计目标与原则](#1-设计目标与原则)
2. [信息架构](#2-信息架构)
3. [页面与组件清单](#3-页面与组件清单)
4. [状态字典与展示映射](#4-状态字典与展示映射)
5. [核心页面交互设计](#5-核心页面交互设计)
6. [反馈、空态与异常态](#6-反馈空态与异常态)
7. [权限态设计](#7-权限态设计)
8. [视觉规范与设计令牌](#8-视觉规范与设计令牌)
9. [响应式与可访问性](#9-响应式与可访问性)
10. [已知 UI 缺口](#10-已知-ui-缺口)
11. [变更记录](#11-变更记录)

---

## 1. 设计目标与原则

| 目标 | 设计手段 |
| --- | --- |
| 让供应链岗位「一屏看完今天要做什么」 | 首页 = 模块页签 + 关键指标 + 待办列表，不做多级菜单下钻 |
| 单据状态一眼可辨 | 统一 `StatusBadge`，颜色语义固定（成功/进行中/警告/危险/中性） |
| 高密度但不拥挤 | 13px 基准字号、表格紧凑行高、等宽数字列（`tabular-nums`）右对齐 |
| 危险动作需二次确认 | 审批、驳回、确认收货、盘点调整、作废、取消均弹确认框并显示影响范围 |
| 错误可自救 | 错误提示直接复用后端 `message`（中文、含字段与当前值），并给出下一步建议 |
| 与宿主工作台隔离 | 全部选择器以 `.scm-` 前缀限定，变量挂在 `.scm-app` 根节点，避免污染宿主 |

## 2. 信息架构

```mermaid
flowchart TB
    APP[SCM 微应用 /apps/scm] --> H[AppHeader<br/>标题 · 租户 · 用户 · 刷新]
    H --> T{模块页签}
    T --> S[供应商 supplier]
    T --> P[采购 purchase]
    T --> I[库存 inventory]
    T --> L[物流 logistics]
    T --> R[补货 replenishment]
    S --> S1[供应商列表]
    S --> S2[供应商详情<br/>资质 · 评估 · 准入]
    P --> P1[请购单]
    P --> P2[询价与报价]
    P --> P3[采购订单]
    P --> P4[收货/退货]
    P --> P5[价格库]
    I --> I1[仓库与库位]
    I --> I2[物料档案]
    I --> I3[库存余额]
    I --> I4[库存流水]
    I --> I5[预留]
    I --> I6[盘点]
    L --> L1[承运商与线路]
    L --> L2[运输计划]
    L --> L3[运单与轨迹]
    L --> L4[运费结算]
    L --> L5[运输异常]
    R --> R1[需求预测]
    R --> R2[库存策略<br/>安全库存 · 补货策略]
    R --> R3[补货建议]
    R --> R4[缺料与齐套]
```

页签路由以 `?tab=supplier|purchase|inventory|logistics|replenishment` 表达，工作台可深链直达；页签内二级视图用组件内状态切换，不改变 URL（避免与宿主路由冲突）。

## 3. 页面与组件清单

| 模块 | 视图/组件 | 文件 | 职责 |
| --- | --- | --- | --- |
| 框架 | 应用根 | `src/App.vue` | 页签、状态、数据加载、动作分发 |
| 框架 | 顶栏 | `src/components/AppHeader.vue` | 标题、租户、用户、刷新 |
| 框架 | 权限提示 | `src/components/PermissionNote.vue` | 无权限时的说明与申请指引 |
| 框架 | 状态徽标 | `src/components/StatusBadge.vue` | 状态→颜色/文案映射 |
| 框架 | 状态容器 | `src/components/StatusState.vue` | 加载/空/错误三态 |
| 框架 | 分页器 | `src/components/Pager.vue` | 页码、每页条数、总数 |
| SCM-01 | 供应商模块 | `src/components/SupplierModule.vue` | 列表/详情/表单编排 |
| SCM-01 | 供应商列表 | `supplier/SupplierListView.vue` | 筛选、分页、行操作 |
| SCM-01 | 供应商详情 | `supplier/SupplierDetail.vue` | 档案、资质、评估、时间线 |
| SCM-01 | 供应商表单 | `supplier/SupplierFormDialog.vue` | 新建/编辑（含校验） |
| SCM-01 | 准入审核 | `supplier/SupplierReviewDialog.vue` | 通过/驳回 + 原因 |
| SCM-01 | 冻结/拉黑 | `supplier/SupplierBlockDialog.vue` | 原因必填 |
| SCM-01 | 绩效评估 | `supplier/SupplierEvaluationDialog.vue` | 四维打分、自动总分与评级 |
| SCM-02 | 采购模块 | `src/components/PurchaseModule.vue` | 五个子视图编排 |
| SCM-02 | 请购列表 | `purchase/RequisitionListView.vue` | 状态筛选、提交/审批入口 |
| SCM-02 | 请购表单 | `purchase/RequisitionFormDialog.vue` | 多行明细、金额自动合计 |
| SCM-02 | 询价报价 | `purchase/RfqView.vue` | 询价→报价→定标三段式 |
| SCM-02 | 订单列表 | `purchase/PurchaseOrderListView.vue` | 关键金额列、状态动作 |
| SCM-02 | 订单详情 | `purchase/PurchaseOrderDetail.vue` | 明细、收货进度、审批轨迹 |
| SCM-02 | 订单表单 | `purchase/PurchaseOrderFormDialog.vue` | 供应商选择、含税试算 |
| SCM-02 | 收货列表 | `purchase/ReceiptView.vue` | 收货/退货筛选、过账入口 |
| SCM-02 | 收货表单 | `purchase/ReceiptDialog.vue` | 批次/库位、可收量提示 |
| SCM-02 | 审批弹窗 | `purchase/ApprovalDialog.vue` | 通用审批（通过/驳回） |
| SCM-02 | 价格库 | `purchase/PriceLibraryView.vue` | 物料价格历史 |
| SCM-03 | 库存模块 | `src/components/InventoryModule.vue` | 六个子视图编排 |
| SCM-03 | 仓库库位 | `inventory/WarehouseView.vue` | 仓库卡片 + 库位表 |
| SCM-03 | 物料档案 | `inventory/MaterialView.vue` | 物料表 + 安全库存 |
| SCM-03 | 库存余额 | `InventoryModule.vue`（内联表） | 可用量、预占、均价 |
| SCM-03 | 库存流水 | `inventory/StockMovementView.vue` | 方向着色、来源追溯 |
| SCM-03 | 预留 | `inventory/ReservationView.vue` | 来源单号、消耗进度条 |
| SCM-03 | 盘点 | `inventory/StocktakeView.vue` | 逐行录入、差异高亮 |
| SCM-04 | 物流模块 | `src/components/LogisticsModule.vue` | 五个子视图编排 |
| SCM-04 | 承运商线路 | `logistics/CarrierView.vue` | 承运商 + 线路维护 |
| SCM-04 | 运输计划 | `logistics/TransportPlanView.vue` | 配载、装载率、发运 |
| SCM-04 | 运单轨迹 | `logistics/WaybillView.vue` | 运单详情 + 轨迹时间线 |
| SCM-04 | 运费结算 | `logistics/FreightSettlementView.vue` | 对账差异表、确认结算 |
| SCM-04 | 运输异常 | `logistics/LogisticsExceptionView.vue` | 赔付申请与结案 |
| SCM-05 | 补货模块 | `src/components/ReplenishmentModule.vue` | 四个子视图编排 |
| SCM-05 | 需求预测 | `replenishment/ForecastView.vue` | 预测生成、准确率、确认 |
| SCM-05 | 库存策略 | `replenishment/InventoryPolicyView.vue` | 安全库存 + 补货策略双表 |
| SCM-05 | 补货建议 | `replenishment/ReplenishmentSuggestionView.vue` | 建议接受/拒绝/执行 |
| SCM-05 | 缺料齐套 | `replenishment/ShortageView.vue` | 缺口、齐套率、关闭 |

辅助模块：`api.js`（HTTP 封装与错误归一）、`backend.js`（视图模型组装与写操作）、`constants.js`（枚举与标签）、`permissions.js`（权限点与可见性）、`format.js`（金额/数量/日期格式化）、`micro.js`（微前端挂载）、`standalone.js`（独立运行）、`mock/`（契约演示数据）。

## 4. 状态字典与展示映射

### 4.1 `StatusBadge` 颜色语义

| 语义 | 颜色令牌 | 适用状态 |
| --- | --- | --- |
| 成功/完结 | `--scm-ok` | `APPROVED`、`RECEIVED`、`CONFIRMED`、`COMPLETED`、`DELIVERED`、`CLOSED`、`ADJUSTED` |
| 进行中 | `--scm-info` | `PENDING`、`SUBMITTED`、`IN_PROGRESS`、`IN_TRANSIT`、`COUNTING`、`PARTIAL`、`MATCHING` |
| 警告 | `--scm-warn` | `PARTIALLY_RECEIVED`、`FROZEN`、`DISPUTED`、`ACKED`、`OPEN` |
| 危险 | `--scm-danger` | `REJECTED`、`BLACKLISTED`、`CANCELLED`、`VOID`、`EXCEPTION` |
| 中性 | `--scm-muted` | `DRAFT`、`INACTIVE`、`ARCHIVED`、`RESOLVED` |

### 4.2 前后端状态字典差异（已知，需按映射理解）

前端 `constants.js` 中部分状态词与后端枚举**不完全一致**。真实渲染时若后端返回未知词，`StatusBadge` 回退为中性色并显示原值；下列差异已在演示数据中使用，联调时以**后端为准**：

| 对象 | 前端字典值 | 后端实际值 | 处理建议 |
| --- | --- | --- | --- |
| 采购订单 | `PENDING_APPROVAL`、`PARTIAL_RECEIVED` | `PENDING`、`PARTIALLY_RECEIVED` | 契约以 `scm.yaml` 为准；前端标签建议补齐别名 |
| 收货单 | `PENDING`、`PARTIAL`、`COMPLETED` | `DRAFT`、`CONFIRMED` | 同上 |
| 盘点 | `COUNTING`、`DIFFERENCE`、`CLOSED` | `COUNTING`、`COMPLETED`、`ADJUSTED` | 同上 |
| 预留 | `ACTIVE`、`FULFILLED`、`RELEASED` | `ACTIVE/PARTIAL/CONSUMED/RELEASED` | 缺少 `PARTIAL` |
| 承运商 | `TRIAL`、`SUSPENDED` | `ACTIVE`、`SUSPENDED` | 后端无 `TRIAL` |
| 运费结算 | `PENDING`、`MATCHED`、`SETTLED` | `DRAFT/RECONCILED/CONFIRMED/DISPUTED` | 建议前端改为后端字典 |
| 采购订单动作 | 审批按钮在 `PENDING` 显示 | 后端同 | 一致 |

> 该差异源于前端早期按 PRD 词表演进、后端按实现枚举收敛。**不影响接口可用性**，但影响状态徽标文案一致性，已列入 [12-交付与验收清单.md](12-交付与验收清单.md) 的遗留项。

### 4.3 枚举中文标签

`constants.js` 维护全部标签映射（如 `movementTypeLabel`、`carrierTypeLabel`、`exceptionTypeLabel`、`freightModeLabel`），与 `ScmSupport.*Label` 保持同义；缺失时显示原值，不显示 `undefined`。

## 5. 核心页面交互设计

### 5.1 采购订单列表 → 详情 → 审批

```mermaid
sequenceDiagram
    participant U as 采购主管
    participant L as PurchaseOrderListView
    participant D as PurchaseOrderDetail
    participant A as ApprovalDialog
    participant API as /api/scm/orders
    U->>L: 选择状态=待审批，输入关键字
    L->>API: GET /orders?status=PENDING&keyword=...
    API-->>L: 分页数据
    U->>L: 点击行 → 打开详情
    L->>D: 传 orderId
    D->>API: GET /orders/{id}
    U->>D: 点击「审批」
    D->>A: 打开审批弹窗（显示金额、供应商、明细数）
    U->>A: 通过
    A->>API: POST /orders/{id}/approve
    API-->>A: 200 新状态 APPROVED
    A-->>D: 刷新详情 + Toast「审批通过，价格库已更新」
```

| 交互点 | 规则 |
| --- | --- |
| 行操作按钮 | 按状态与权限动态显示：`DRAFT` 显示「提交/编辑」，`PENDING` 显示「审批」，`APPROVED` 显示「收货/取消」 |
| 金额展示 | 未税/税额/含税三列，等宽右对齐，千分位 |
| 校验反馈 | 表单提交前本地校验（必填、>0、至少一行），提交后展示后端 `message` |
| 审批弹窗 | 驳回必须填原因（≥5 字）；通过可留意见 |
| 防重复提交 | 提交中按钮 `disabled` + 文案「处理中…」 |

### 5.2 收货过账

| 步骤 | 界面表现 |
| --- | --- |
| 打开收货弹窗 | 自动带出订单剩余可收量；已含未确认草稿量抵扣 |
| 录入 | 数量输入框右侧提示「可收 N」；超量即时红框并禁用提交 |
| 批次/库位 | 批次管理物料必填批次；库位下拉按仓库过滤 |
| 确认提交 | 二次确认框列出「仓库、行数、合计数量、合计金额」 |
| 完成后 | Toast + 列表行状态更新为 `已确认`，库存与流水页可立即查到 |

### 5.3 库存流水

| 设计点 | 说明 |
| --- | --- |
| 方向 | 入为绿色 `+`、出为红色 `−`，数字右对齐等宽 |
| 溯源 | `sourceType/sourceRef` 以 `code` 样式展示单号，可复制 |
| 过滤 | 仓库/物料/类型/时间范围；默认最近 100 条 |
| 空态 | 「该仓库暂无流水，完成一次收货或出库后自动生成」 |

### 5.4 盘点录入

| 设计点 | 说明 |
| --- | --- |
| 逐行录入 | 每行显示账面量、实盘输入、差异（实时计算，红/绿） |
| 未录入 | 差异显示 `—`，完成按钮提示「尚有 N 行未录入，可按账面提交」 |
| 完成 | 二次确认「完成后不可再录入，需由库存主管调整差异」 |
| 调整 | 仅 `scm:inventory:adjust` 可见；确认框展示盘盈/盘亏金额合计 |

### 5.5 运输计划配载

| 设计点 | 说明 |
| --- | --- |
| 配载表 | 来源单据 + 物料 + 数量 + 重量/体积，底部合计与装载率进度条 |
| 装载率 | >100% 红色警示；60–100% 正常；<60% 提示「可合并配载」 |
| 发运 | 需承运商 `ACTIVE` 且有线路；发运后展示运单号并跳转运单页 |

### 5.6 运费对账

| 设计点 | 说明 |
| --- | --- |
| 差异表 | 我方金额、对方金额、差异、差异类型、处理动作、备注 |
| 差异高亮 | 差异 > 0 红色，< 0 蓝色，=0 灰色 |
| 核销 | 选择「核销」时若超阈值（1 元或 0.5%），提交按钮禁用并提示上限 |
| 确认 | 存在未处理差异时确认按钮禁用，悬浮提示「还有 N 行差异未处理（FL230234）」 |
| 抛账状态 | 确认后展示 `postStatus`：`POSTED` 绿、`PENDING` 黄并提示「财务暂不可用，已暂存待重放」 |

### 5.7 补货建议

| 设计点 | 说明 |
| --- | --- |
| 分组 | 按优先级（高/中）排序，高优先级置顶并有左侧色条 |
| 建议卡片 | 当前量、可用量、安全库存、建议量、建议日期、来源仓 |
| 动作 | 接受 / 拒绝（需原因）/ 执行（仅已接受可见，提示「执行仅标记状态，请到采购或调拨手工建单」） |
| 重跑 | 顶部「重新运算」按钮，结果 Toast 展示「新建 X / 更新 Y / 跳过 Z」 |

## 6. 反馈、空态与异常态

| 状态 | 组件 | 文案规范 |
| --- | --- | --- |
| 加载中 | `StatusState` | 「正在加载库存流水…」，骨架行 + 文字 |
| 空数据 | `StatusState` | 说明「为什么空」+「下一步做什么」，如「暂无补货建议，请先在库存策略中启用补货策略后重新运算」 |
| 无权限 | `PermissionNote` | 「您没有查看/操作此模块的权限（缺少 `scm:purchase:read`），请联系管理员在 IAM 中授予」 |
| 接口错误 | Toast + 行内 | 直接展示 `code + message`；409 提示状态已变化，建议刷新 |
| 网络异常 | Toast | 「网络异常，请稍后重试」（保留当前表单内容） |
| 部分成功 | Toast | 批量操作展示「成功 N，失败 M（点击查看原因）」 |

## 7. 权限态设计

| 规则 | 实现 |
| --- | --- |
| 页签可见性 | 任一相关读权限命中则显示页签；全无则隐藏 |
| 按钮可见性 | 写/审批/调整类按钮按权限点渲染，缺权限直接不渲染（非 disabled），避免误导 |
| 只读降级 | 有 `:read` 无 `:write` 时，表单只读、隐藏提交按钮，顶部显示「只读模式」 |
| 权限点差异 | 前端定义 `scm:logistics:claim`（赔付），后端实际校验 `scm:logistics:settle`；授权需同时给到 `settle`，否则按钮可见但调用 403 |
| 司机视角 | 无独立司机端页面；TMS 任务由工作台/移动端承载（不在本工程） |

## 8. 视觉规范与设计令牌

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `--scm-ink` | `#10211c` | 主文字 |
| `--scm-deep` / `--scm-pine` | `#0b1d18` / `#12362e` | 顶栏与深色底 |
| `--scm-moss` / `--scm-leaf` | `#1d5a49` / `#2c7c63` | 主色与强调 |
| `--scm-brass` / `--scm-brass-bright` | `#b87a2e` / `#dfa652` | 信号色（CTA、关键数字） |
| `--scm-paper` / `--scm-card` | `#f2f5f2` / `#ffffff` | 背景与卡片 |
| `--scm-line` / `--scm-line-soft` | `#dbe4de` / `#eaf0ec` | 分隔线 |
| `--scm-muted` | `#6c7f77` | 次要文字 |
| `--scm-ok/warn/danger/info` | `#1f7a5c` / `#b4731f` / `#b34033` / `#2f6b86` | 语义色 |
| `--scm-radius` | `14px` | 卡片圆角 |
| `--scm-shadow` | 双层阴影 | 卡片浮起 |
| 字体 | `PingFang SC / Microsoft YaHei / Noto Sans SC`，13px/1.55 | 正文 |
| 数字字体 | `JetBrains Mono / SFMono-Regular / Consolas`，`tabular-nums` | 金额、数量、单号 |

设计语言：深松绿 + 黄铜信号色，强调工业供应链的秩序感与数据密度；不使用大面积渐变与装饰插图，信息优先。

## 9. 响应式与可访问性

| 项 | 现状 |
| --- | --- |
| 最小宽度 | 以 1280px 桌面为主；<1100px 时表格横向滚动，页签折行 |
| 移动端 | 未做移动适配（TMS 司机场景由外部端承担） |
| 键盘 | 表单控件原生可聚焦；弹窗未实现焦点陷阱（`Esc` 关闭由浏览器默认行为支撑不足） |
| 对比度 | 主文字 `#10211c` 对 `#f2f5f2` 对比度 > 12:1；语义色均 ≥4.5:1 |
| 语义标签 | 表格使用 `th/scope`，按钮使用 `type="button"`；图标按钮带 `aria-label`（部分缺失） |
| 动效 | 仅过渡 120–180ms，无自动播放动画；未提供 `prefers-reduced-motion` 适配 |
| 国际化 | 仅中文；日期/金额格式固定 `zh-CN` |

## 10. 已知 UI 缺口

| # | 缺口 | 影响 | 建议 |
| --- | --- | --- | --- |
| 1 | 状态字典与后端枚举存在差异（§4.2） | 状态徽标文案不一致 | 前端按后端枚举收敛标签，保留别名映射 |
| 2 | 无 TMS 订单/调度/轨迹/计费页面 | TMS 能力仅契约可用，作业依赖集成方 | 交付时明确「TMS 为契约优先交付」，页面列入后续迭代 |
| 3 | 无批量操作（批量收货、批量审批） | 大单量效率受限 | 二期 |
| 4 | 无导出（除温度 CSV） | 报表需 BI | 由 BI 承担 |
| 5 | 弹窗无焦点陷阱 | 键盘可访问性不足 | 接入统一 Dialog 组件 |
| 6 | 无移动端/司机端 | 现场作业需外部端 | 与移动端产品线协同 |
| 7 | 库存流水固定最近 100 条，无分页 | 追溯深度受限 | 后端加分页或前端加时间筛选 |
| 8 | 赔付按钮权限点不一致（§7） | 授权遗漏导致 403 | IAM 授权模板同时授予 `settle` |

## 11. 变更记录

| 版本 | 日期 | 变更人 | 内容 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 业务域产品经理 | 首版：信息架构、41 个 `.vue` 页面/组件清单、状态映射与前后端差异、7 条核心交互、设计令牌、8 项 UI 缺口 |
