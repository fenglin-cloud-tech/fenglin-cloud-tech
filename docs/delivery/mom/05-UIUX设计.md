# 丰麟云制造（MOM）UI/UX 设计说明

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档名称 | 丰麟云制造（MOM）UI/UX 设计说明 |
| 文档编号 | MOM-UX-V1.0 |
| 文档版本 | V1.0 |
| 基线 | `fenglin-cloud-tech` @ `main` `3bc3683` |
| 前端工程 | `frontend/apps/mom-app`（Vue 3 + Vite，包名 `@fl/mom-app`） |
| 设计系统 | `frontend/apps/mom-app/src/styles.css`（钢蓝 + 信号琥珀） |
| 导航与字典 | `frontend/apps/mom-app/src/constants.js`（514 行） |
| 数据适配 | `frontend/apps/mom-app/src/api.js`、`frontend/apps/mom-app/src/backend.js`、`frontend/apps/mom-app/src/mock/*` |
| 日期 | 2026-12-22 |

## 目录

1. 设计目标与原则
2. 信息架构
3. 视觉设计系统（设计令牌）
4. 通用组件规范
5. 计划域页签设计（planning）
6. 执行域页签设计（execution）
7. 质量域页签设计（quality）
8. 成本域页签设计（cost）
9. 工艺与设备域页签要点
10. 视图枚举 ↔ 契约枚举映射
11. 状态、空态、错误态与权限提示
12. 交互细则与可访问性
13. 响应式与微前端集成
14. 变更记录

## 1. 设计目标与原则

| 目标 | 设计手段 |
| --- | --- |
| 工业信息密度高但不杂乱 | 13px 基础字号、紧凑表格、等宽数字（`tabular-nums`）、状态用色块徽标而非图标 |
| 一眼看出「现在卡在哪」 | 每个页签顶部 3~5 个指标卡（待处理/进行中/异常），异常用 `danger` 色高亮 |
| 操作路径短 | 每个页签工具栏即筛选项 + 主操作按钮，列表行内操作直达弹窗，不做多层跳转 |
| 权限可见可控 | 无权限时入口隐藏；有读无写时按钮 `disabled` + `PermissionNote` 说明缺失权限 |
| 与工作台风格统一 | 全部选择器以 `.mom-` 前缀限定，避免污染宿主样式 |

三条硬性原则：

1. **状态即颜色**：同一业务状态在所有页签中颜色一致（`tone` 由字典统一给出）。
2. **不隐藏事实**：接口失败必须显示错误态与重试，不允许静默返回空表。
3. **不伪造数据**：真实接口模式下不做前端兜底造数；`mock` 模式须显式切换（`VITE_MOM_MOCK=0` 或界面右上角开关）。

## 2. 信息架构

```mermaid
flowchart TD
  A[丰麟云枢 工作台] --> B[丰麟云制造 微应用 mom-app.js]
  B --> C[顶栏 AppHeader<br/>品牌 · 视图 · 租户/用户 · 真实/演示切换]
  B --> D{模块切换}
  D --> E[bom 工艺与 BOM]
  D --> F[planning 生产计划与排程]
  D --> G[execution 车间执行]
  D --> H[quality 质量管理]
  D --> I[equipment 设备与 TPM]
  D --> J[cost 成本核算]
  E --> E1[BOM 清单 / 多级结构 / 工艺路线 / ECN 变更]
  F --> F1[MPS 主计划 / MRP 运算 / 产能负荷 / APS 排程 / 工单下达]
  G --> G1[工单派工 / 工序报工 / 条码信息 / 在制与进度 / 安灯异常 / 生产看板]
  H --> H1[检验单 / 抽样与判定 / NCR 与 8D / 批次追溯 / SPC 图]
  I --> I1[设备台账 / 点检与保养 / 维修工单 / 备件领用 / 停机与 OEE]
  J --> J1[标准成本与版本 / BOM 逐层卷积 / 料工费归集 / 在制与完工结转 / 价差量差 / 成本还原]
```

| 层级 | 实现 | 说明 |
| --- | --- | --- |
| 模块 | `MODULES`（6 项） | 每个模块有 `key`、`label`、`icon`（单字：工/产/车/质/设/本）、`kicker`（英文单元代号）、`desc` |
| 页签 | `module.tabs`（共 31 项） | 每项含 `key`、`label`、`permission` |
| 深链 | URL 参数 `?tab=<module>&sub=<tab>` | `App.vue` 解析并按权限校正；无权限时回落到首个可见页签 |
| 视图模式 | `App.vue` 计算 `有效权限` | 演示模式取 `PERSONAS`，真实模式取工作台透传权限 |

## 3. 视觉设计系统（设计令牌）

### 3.1 颜色

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `--mom-ink` | `#162027` | 主文字 |
| `--mom-deep` | `#0b1720` | 深底（顶栏/强调） |
| `--mom-steel` | `#17384a` | 品牌主色（钢蓝） |
| `--mom-steel-soft` | `#24536b` | 主色浅阶 |
| `--mom-signal` | `#c9762a` | 强调色（信号琥珀） |
| `--mom-signal-bright` | `#eda45e` | 强调浅阶 |
| `--mom-teal` / `--mom-ok` | `#2c7564` | 正常/合格/已完工 |
| `--mom-paper` | `#f1f3f1` | 页面底色 |
| `--mom-card` | `#ffffff` | 卡片白 |
| `--mom-line` / `--mom-line-soft` | `#dbe3df` / `#e9eeeb` | 描边/分隔 |
| `--mom-muted` | `#68777d` | 次要文字 |
| `--mom-warn` | `#a86a1f` | 警告（待审批/生产中/在制） |
| `--mom-danger` | `#b1453c` | 异常（故障/不合格/逾期） |
| `--mom-info` | `#326a86` | 信息（已派工/已下达） |

背景由「琥珀径向光斑 + 钢蓝线性渐变 + 纸白底」三层叠加，属品牌识别的一部分，不得替换为纯色。

### 3.2 字体与排版

| 项 | 值 |
| --- | --- |
| 字族 | `PingFang SC`, `Microsoft YaHei`, `Noto Sans SC`, `system-ui`, `-apple-system` |
| 等宽（单号/数量/金额） | `JetBrains Mono`, `SFMono-Regular`, `Consolas` + `font-variant-numeric: tabular-nums` |
| 基础字号 / 行高 | 13px / 1.55 |
| 圆角 | `--mom-radius: 14px` |
| 阴影 | `--mom-shadow: 0 1px 2px rgba(11,23,32,.04), 0 14px 34px rgba(11,23,32,.06)` |

### 3.3 状态色语义（与 `tone` 一一对应）

| tone | 颜色 | 用于 |
| --- | --- | --- |
| `ok` | teal #2c7564 | 已发布、已完工、合格、已关闭、已结转 |
| `warn` | #a86a1f | 待审批、生产中、在制、执行中 |
| `danger` | #b1453c | 不合格、故障、逾期、已取消、严重 |
| `info` | #326a86 | 已下达、已派工、让步接收 |
| `gray` | `--mom-muted` | 草稿、待机、只读态 |

## 4. 通用组件规范

| 组件 | 文件 | 职责 | 关键约束 |
| --- | --- | --- | --- |
| `AppHeader` | `components/AppHeader.vue` | 品牌「丰麟云制造」、当前视图标签、租户/用户、演示视角切换、真实接口/演示数据切换 | 切换 mock 写 `localStorage['fl.mom.mock']` |
| `StatusBadge` | `components/StatusBadge.vue` | 状态码 → 中文标签 + 颜色 | `kind` 选择字典（bom/route/ecn/mps/wo/dispatch/andon/inspection/ncr/equipment/maintenance/repair/costStandard/costRun/wip/varianceType 等 26 种）；可用 `label`/`tone` 覆盖，直接用后端中文标签 |
| `StatusState` | `components/StatusState.vue` | 加载/错误/空三态 | 必须提供 `error` 的标题+描述+重试；空态给出下一步引导 |
| `PermissionNote` | `components/PermissionNote.vue` | 权限受限提示 | 展示「当前角色权限受限」+ 缺失权限码列表 + 申请说明 |
| `ModalShell` | `components/ModalShell.vue` | 弹窗容器 | 标题/副标题/关闭按钮 + ESC 关闭 + 遮罩点击关闭 + `footer` 插槽；弹窗内表单不做二级跳转 |
| `StatusBadge` 之外的图标 | `MODULES[].icon` | 单字图标（工/产/车/质/设/本） | 不使用彩色 emoji，避免跨端渲染差异 |

统一列表页结构（以 `planning/MpsView.vue`、`execution/DispatchView.vue`、`quality/InspectionView.vue`、`cost/CostStandardsView.vue` 为例）：

```text
┌ 工具栏：关键词搜索 | 状态筛选 | 期间/工厂/工作中心筛选 ── [重置] [刷新] [主操作▸] ┐
├ 指标卡区：3~5 个（如 计划行数 / 已发布 / 待下达 / 异常）                      ┤
├ 内容区：StatusState（loading / error / empty）包裹的数据表或图表               ┤
└ 表格：等宽单号列 + 状态徽标列 + 行内操作（查看/编辑/发布/取消…按权限禁用）      ┘
```

## 5. 计划域页签设计（planning）

| 页签 key | 标题 | 组件 | 主要区块 | 关键操作 |
| --- | --- | --- | --- | --- |
| `mps` | MPS 主计划 | `planning/MpsView.vue` | 筛选（关键词/状态/工厂）+ 指标卡 + 计划列表 + 需求行抽屉 | 新建计划（ModalShell：名称/工厂/期间/备注）、追加需求行（物料/需求日期/数量/优先级）、发布、关闭 |
| `mrp` | MRP 运算 | `planning/MrpView.vue` | 运行批次列表 + 运行参数弹窗 + 需求明细（低层码分组）+ 计划订单表 | 运行 MRP（选择已发布 MPS）、查看毛/净需求与抵扣、计划订单转工单 |
| `capacity` | 产能负荷 | `planning/CapacityView.vue` | 工作中心 × 日期负荷矩阵 + 负荷色阶（>100% 警告） | 选择 MRP 运行计算负荷、按工作中心筛选 |
| `aps` | APS 排程 | `planning/ApsGanttView.vue` | 甘特图（工序条）+ 优先级规则选择 + 展望天数 | 执行排程（DUE_DATE/PRIORITY/FIFO）、查看工序起止与工作中心 |
| `orders` | 工单下达 | `planning/WorkOrderView.vue` | 工单列表（状态/工厂筛选）+ 工单详情（产出品行 + 组件行） | 新建工单、下达、取消、查看组件需求 |

计划域交互要点：

1. **MRP 运行按钮为长任务**：点击后按钮进入 loading 且禁用重复提交；返回 409「同租户 MRP 正在执行」时以提示条展示，不弹红色错误框。
2. **净需求为 0 的行**仍展示（便于解释「为什么不建议采购」），但在计划订单表中不出现。
3. **APS 甘特**按工作中心分行，工序条宽度映射 `requiredMinutes`，颜色按计划订单优先级（`HIGH` 红 / `MEDIUM` 琥珀 / `LOW` 灰）。
4. 工单列表的「状态」筛选使用视图枚举（计划/已下达/生产中/已完工），由 `api.js` 映射到契约枚举，避免用户看到 `IN_PROGRESS` 之类的技术码。

## 6. 执行域页签设计（execution）

| 页签 key | 标题 | 组件 | 主要区块 | 关键操作 |
| --- | --- | --- | --- | --- |
| `dispatch` | 工单派工 | `execution/DispatchView.vue` | 筛选（搜索/派工状态/工作中心）+ 指标卡 + 派工任务表 | 派工（弹窗：工单/工序/工位/班组/操作工/班次/计划数量）、开工、完工 |
| `report` | 工序报工 | `execution/ReportView.vue` | 待报工派工列表 + 报工表单（良品/不良/返修/工时/批次/设备/不良原因） | 提交报工、查看历史报工 |
| `barcode` | 条码信息 | `execution/BarcodeView.vue` | 条码列表（类型/状态）+ 条码预览 | 生成工单/批次/工序条码、按工单筛选 |
| `wip` | 在制与进度 | `execution/WipView.vue` | 工单在制矩阵（工序 × 投入/良品/不良/在制）+ 进度条 | 查看工单在制明细 |
| `andon` | 安灯异常 | `execution/AndonView.vue` | 未关闭安灯卡片流 + 全部呼叫表 | 发起呼叫（类型/级别/描述）、响应、关闭（填写处理说明） |
| `board` | 生产看板 | `execution/BoardView.vue` | 计划 vs 实际指标、达成率、执行中/完工数、未关闭安灯数、工单进度列表 | 按工厂切换、自动/手动刷新 |

执行域交互要点：

1. **报工表单校验前置**：良品与不良同时为 0 时提交按钮禁用并就地提示，避免打到后端拿 400。
2. **数量校验**：累计超过计划量时给出「将自动完工」的确认提示（对应后端自动置 `COMPLETED`）。
3. **安灯级别**：界面用「一级（停线）/二级（降速）/三级（提醒）」，映射到后端 `L1/L2/L3`。
4. **看板刷新**：看板页签支持手动刷新；不做过短的自动轮询，避免与 MRP 等长任务争抢连接。

## 7. 质量域页签设计（quality）

| 页签 key | 标题 | 组件 | 主要区块 | 关键操作 |
| --- | --- | --- | --- | --- |
| `inspection` | 检验单 | `quality/InspectionView.vue` | 检验类型 Tab（IQC/IPQC/OQC）+ 状态筛选 + 指标卡 + 检验单表 | 新建检验单（物料/批次/样本量/抽样方案/检验项行）、查看判定明细 |
| `sampling` | 抽样与判定 | `quality/SamplingView.vue` | 抽样方案表（批量区间/样本量/AQL/允收/拒收） | 新建方案、按方案带出样本量 |
| `ncr` | NCR 与 8D | `quality/NcrView.vue` | NCR 列表 + 8D 八阶段进度 | 创建 NCR、处置（返工/返修/报废/退货/让步接收）、关闭、创建/关闭 8D |
| `trace` | 批次追溯 | `quality/TraceView.vue` | 追溯查询（批次/序列号）+ 事件时间线 | 正向/反向查询生产、检验、派工事件 |
| `spc` | SPC 图 | `quality/SpcView.vue` | 控制图（XBAR_R/XR/P/NP）+ 子组表 | 记录子组、按检验项查看控制限 |

质量域交互要点：

1. **判定结果不可手填**：由检验项不良数决定（0 → PASS，>0 → FAIL），界面只允许录入不良数，避免「判罚不一致」。
2. **NCR 入口受控**：仅对 `FAIL`/`CONDITIONAL` 检验单显示「创建 NCR」，其余置灰并提示原因。
3. **8D 八阶段**（`EIGHT_D_STAGES`）：D1 成立小组、D2 描述问题、D3 临时围堵、D4 根本原因、D5 纠正措施、D6 实施验证、D7 预防再发、D8 总结表彰。
4. **SPC**：界面标注「仅记录与展示，不含判异规则与过程能力指数」，避免用户误以为有自动判异（对应 N-06）。

## 8. 成本域页签设计（cost）

| 页签 key | 标题 | 组件 | 主要区块 | 关键操作 |
| --- | --- | --- | --- | --- |
| `standards` | 标准成本与版本 | `cost/CostStandardsView.vue` | 筛选（物料/工厂/期间/状态）+ 指标卡 + 标准成本表（含版本） | 手工新建标准成本（成本行：要素/计价对象/数量/费率）、发布（旧版本自动废止） |
| `rollup` | BOM 逐层卷积 | `cost/CostRollupView.vue` | 卷积参数（物料/工厂/期间/人工费率/制造费用费率）+ 结果分段（材料/人工/费用）+ 成本行明细 | 执行卷积、生成草稿标准成本、跳转发布 |
| `collect` | 料工费归集 | `cost/CostCollectView.vue` | 归集记录表（工单/要素/来源/期间/金额）+ 归集表单 | 按来源单号归集（SCM_ISSUE/PAYROLL/OVERHEAD/ALLOCATION/MANUAL） |
| `settle` | 在制与完工结转 | `cost/CostSettleView.vue` | 期间选择 + 工厂选择 + 待结算工单勾选 + 结算结果（期初/本期/转出/期末/单位成本） | 执行期间结算、查看结算批次明细 |
| `variance` | 价差量差 | `cost/CostVarianceView.vue` | 工单 + 期间查询 + 差异汇总卡 + 6 类差异表（含有利/不利） | 查看差异构成、按要素筛选 |
| `restoration` | 成本还原 | `cost/CostRestorationView.vue` | 工单 + 期间 + 还原数量 + 逐层还原明细 | 执行成本还原、查看料/工/费占比 |

成本域交互要点：

1. **金额一律等宽右对齐**，保留 4 位小数；费率保留 6 位；不在前端二次四舍五入。
2. **结算不可重复**：若所选期间+工厂已有 `COMPLETED` 批次，界面在提交前提示「该期间已完成结算」，并展示既有批次号（对应后端 `FL100409`）。
3. **在制提醒**：结算结果中 `closing_wip > 0` 的工单标 `WIP`（在制）并给出「本期不生成差异」的解释，避免会计误判为漏算。
4. **成本要素色**：材料=info（蓝）、人工=gray、制造费用=warn（琥珀），与 `COST_ELEMENTS` 字典一致。
5. **权限提示**：只有 `mom:cost:read` 的用户看到全量数据但所有写按钮禁用，页脚显示 `PermissionNote` 说明缺少 `mom:cost:run`。

## 9. 工艺与设备域页签要点

| 域 | 页签 | 组件 | 要点 |
| --- | --- | --- | --- |
| 工艺与 BOM | `boms` | `bom/BomListView.vue` | 搜索/状态筛选 + 指标卡 + BOM 表（版本、状态、生效期、基准数量） |
| 工艺与 BOM | `tree` | `bom/BomTreeView.vue` + `BomTreeNode.vue` + `BomDetailDrawer.vue` | 多级树（可展开/收起）、节点点击右侧抽屉展示组件行与替代料 |
| 工艺与 BOM | `routing` | `bom/RoutingView.vue` | 工序表（序号/工序/工作中心/准备/单件/排队工时）+ 工序参数 |
| 工艺与 BOM | `ecn` | `bom/EcnView.vue` | 变更单表 + 变更行（ADD/UPDATE/REMOVE）+ 审批链路（提交/通过/驳回/生效） |
| 设备与 TPM | `assets` | `equipment/AssetView.vue` | 设备表（状态、关键度、OEE 进度条）；关键度 A/B/C |
| 设备与 TPM | `maintenance` | `equipment/MaintenanceView.vue` | 点检/保养计划与任务（PENDING/OVERDUE/DONE），执行回填 OK/NG |
| 设备与 TPM | `repair` | `equipment/RepairView.vue` | 维修工单（待受理/维修中/待备件/已完工），紧急度 |
| 设备与 TPM | `spare` | `equipment/SpareView.vue` | 备件领用（引用 SCM 物料编码，不展示资产金额） |
| 设备与 TPM | `downtime` | `equipment/OeeView.vue` | 停机记录 + OEE 三率（可用率/性能/质量）与 OEE 值 |

## 10. 视图枚举 ↔ 契约枚举映射

前端为「业务友好枚举」与「后端契约枚举」建立了显式适配层（`frontend/apps/mom-app/src/api.js`），这是**有意的设计**：界面用语面向车间与财务人员，契约用语面向系统集成。该映射必须在文档与联调中对齐。

| 视图枚举（界面） | 契约枚举（后端） | 映射位置 |
| --- | --- | --- |
| BOM `INACTIVE`（已停用） | `OBSOLETE` | `BOM_STATUS_PARAM` |
| MPS `CONFIRMED`（已确认） | `RELEASED` | `MPS_STATUS_PARAM` |
| 工单 `PLANNED`（计划） | `DRAFT` | `WORK_ORDER_STATUS_PARAM` |
| 工单 `DONE`（已完工） | `COMPLETED`（由 `orderStatus` 标签给出） | `WORK_ORDER_STATUS_PARAM` / `StatusBadge kind="wo"` |
| 派工 `PENDING`（待派工） | 空（不筛） | `DISPATCH_STATUS_PARAM` |
| 派工 `DONE`（已完工） | `COMPLETED` | `DISPATCH_STATUS_PARAM` |
| 安灯 `ACK`（处理中） | `RESPONDED` | `ANDON_STATUS_PARAM` |
| 安灯 `CLOSED`（已关闭） | `RESOLVED` | `ANDON_STATUS_PARAM` |
| 安灯级别 `HIGH/MEDIUM/LOW` | `L1/L2/L3` | `ANDON_LEVEL_PARAM` |
| 检验状态 `PENDING/PASS/FAIL/CONCESSION` | `DRAFT` / `COMPLETED`（结果在 `result`） | `INSPECTION_STATUS_PARAM` |
| NCR `ANALYSIS`（原因分析）/`ACTION`（措施执行） | `DISPOSED` | `NCR_STATUS_PARAM` |
| 点检类型 `DAILY/WEEKLY/MONTHLY` | `CHECK` / `MAINTENANCE` | `PLAN_TYPE_PARAM` |
| 维修 `PROCESSING`（维修中）/`WAITING_PARTS`（待备件） | `IN_PROGRESS` | `REPAIR_STATUS_PARAM` |
| 维修紧急度 `URGENT/NORMAL/PLAN` | `HIGH/MEDIUM/LOW` | `REPAIR_LEVEL_PARAM` |
| 停机原因 `FAULT/MATERIAL` | `UNPLANNED` | `DOWNTIME_TYPE_PARAM` |
| 停机原因 `NO_ORDER` | `IDLE` | `DOWNTIME_TYPE_PARAM` |
| 条码 `CREATED/FINISHED` | `ACTIVE` | `toBarcodeStatus` |
| 条码 `HOLD`（冻结） | `VOID` | `toBarcodeStatus` |
| 归集来源 `MATERIAL_ISSUE` | `SCM_ISSUE` | `COST_COLLECT_SOURCES` + 适配层 |
| 归集来源 `LABOR_REPORT` | `PAYROLL` | 同上 |
| 归集来源 `OVERHEAD_ALLOC` | `OVERHEAD` / `ALLOCATION` | 同上 |

> 维护要求：新增枚举时必须同时更新 `constants.js`（展示）与 `api.js`（映射）；仅改一侧会导致筛选失效或徽标显示原始英文码。`StatusBadge` 支持 `label` 覆盖，因此后端返回的中文标签（如 `已下达`）可直接展示，不受映射影响。

## 11. 状态、空态、错误态与权限提示

| 场景 | 表现 | 组件 |
| --- | --- | --- |
| 首次加载 | 骨架/加载文案，表格区占位 | `StatusState loading` |
| 空数据 | 「暂无数据」+ 引导（如「先在 MPS 中新增需求行」） | `StatusState empty` |
| 接口错误 | 错误标题 + 原始 `message`（含错误码如 `FL100409`）+ 重试按钮 | `StatusState error` |
| 权限不足（可读不可写） | 写操作按钮 `disabled`，页脚 `PermissionNote` 列出缺失权限码与中文说明 | `PermissionNote` + `PERMISSION_LABELS` |
| 完全无权限 | 模块入口隐藏；若通过深链进入，展示「无权访问制造域」说明 | `App.vue` 权限过滤 + `StatusState` |
| 长任务（MRP/APS/结算） | 按钮 loading + 禁止重复提交 + 结果提示条 | 各视图 |
| 业务冲突（409） | 黄色提示条（非红色），给出可执行建议（如「稍后重试」/「刷新状态」） | 各视图 |

## 12. 交互细则与可访问性

| 项 | 规范 |
| --- | --- |
| 表单控件 | 全部控件具备 `aria-label`（如 `aria-label="结算期间"`、`aria-label="按工单状态筛选"`） |
| 弹窗 | `ModalShell` 支持 ESC 关闭与遮罩关闭；关闭前若有未保存修改需二次确认（按视图实现） |
| 键盘 | 弹窗内焦点循环；表格行操作为可聚焦按钮而非纯图标 |
| 数字输入 | 数量与金额使用数字输入，禁用科学计数法；单位在输入框后缀展示 |
| 期间输入 | 使用原生 `type="month"`（如 `cost/CostSettleView.vue`、`CostStandardsView.vue`），避免手输 `yyyy-MM` 出错 |
| 颜色对比 | 状态徽标使用深色文字 + 浅色底，避免仅靠颜色传达信息（徽标同时有中文标签） |
| 文案 | 全部中文；不出现后端枚举原文；错误提示保留原始 `message` 便于定位 |
| 动效 | 仅保留过渡与 loading，不做装饰性动画（工业场景长时间驻留） |

## 13. 响应式与微前端集成

| 项 | 说明 |
| --- | --- |
| 开发端口 | 5186（`frontend/apps/mom-app/package.json`、`vite.config.js`） |
| 构建产物 | `dist/mom-app.js`（ESM，lib 模式，入口 `src/micro.js`） |
| 挂载 | `micro.js` 注入样式并 `createApp` 挂载到指定 DOM，提供 `unmount` 清理 |
| 独立运行 | `standalone.js` 提供默认挂载配置（token、租户、用户、权限、角色、mock 开关） |
| 宿主样式隔离 | 所有选择器限定在 `.mom-app` 下 |
| 断点建议 | ≥1440px 三列指标卡 + 完整表格列；1024~1440px 两列；<1024px 隐藏次要列（如备注），表格横向滚动 |
| 大屏场景 | 生产看板与 OEE 页签适配 1920×1080 车间大屏（放大字号与指标卡） |

## 14. 变更记录

| 版本 | 日期 | 变更 | 变更人 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 首次发布：6 模块 31 页签信息架构、设计令牌（钢蓝 `#17384a` + 琥珀 `#c9762a`）、6 类通用组件规范、计划/执行/质量/成本四域页签详设、21 组视图↔契约枚举映射、状态与权限提示规范 | 业务域产品经理（制造域） |
