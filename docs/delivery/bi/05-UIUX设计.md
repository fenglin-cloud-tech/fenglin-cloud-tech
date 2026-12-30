# 丰麟云数据（Fenglin Cloud Data）· UI/UX 设计

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-BI-DOC-05 |
| 文档名称 | 丰麟云数据 UI/UX 设计（数据域工作台 + 智能域四页签） |
| 版本 | v1.0.0 |
| 编写日期 | 2026-12-22 |
| 基线仓库 / commit | `fenglin-cloud-tech` / `main@3bc3683` |
| 前端工程 | `frontend/apps/bi-app`（Vue 3.5 + Vite，端口 5185，入口 `/apps/bi`）、`frontend/apps/ai-app`（端口 5187，入口 `/apps/ai`） |
| 载体 | 统一工作台动态装载的 ESM 微应用（`dist/bi-app.js`、`dist/ai-app.js`） |
| 编制 | 业务域产品经理 |
| 评审状态 | 待评审 |

## 目录

1. [设计目标与原则](#1-设计目标与原则)
2. [信息架构](#2-信息架构)
3. [页面骨架](#3-页面骨架)
4. [设计令牌](#4-设计令牌)
5. [组件清单](#5-组件清单)
6. [关键页面设计](#6-关键页面设计)
7. [状态与反馈设计](#7-状态与反馈设计)
8. [交互细则](#8-交互细则)
9. [响应式与可访问性](#9-响应式与可访问性)
10. [前端与契约差异清单](#10-前端与契约差异清单)
11. [变更记录](#11-变更记录)

---

## 1. 设计目标与原则

| 目标 | 设计手段 |
| --- | --- |
| 管理者 30 秒内看清经营结论 | 驾驶舱固定「KPI 卡片首屏 + 结构图次屏」，KPI 使用大字号与单位后缀 |
| 分析师 3 步内取到数 | 查询构建「数据集 → 维度/度量 → 运行」，结果与合计同屏，支持保存/导出/订阅 |
| 口径可核对 | 指标详情页并列展示公式、口径、版本台账、血缘图与业务术语 |
| 权限可见、可解释 | 无权限时入口隐藏；按钮禁用时给出 `title` 原因；提供权限说明条与 403 页 |
| AI 结论可信 | 预测图区分实际/预测/区间；问答答案强制展示来源与口径；审单展示命中证据 |
| 异常可恢复 | 统一的加载/空/错误/限流状态，错误消息直接取后端 `message` |

设计原则：**暗色数据驾驶舱风格 + 高信息密度 + 零装饰性动效 + 每个数字可下钻/可解释**。

## 2. 信息架构

```mermaid
flowchart TB
    WB["工作台 /apps/bi · /apps/ai"] --> BI["数据域工作台"]
    WB --> AI["智能域"]

    BI --> B1["01 经营分析驾驶舱<br/>bi:dashboard:read"]
    B1 --> B1a["驾驶舱列表"]
    B1 --> B1b["驾驶舱详情（KPI/图表/明细 + 刷新/发布/版本）"]

    BI --> B2["02 自助分析与报表<br/>bi:report:read"]
    B2 --> B2a["查询构建（数据集/维度/度量/筛选/排序）"]
    B2 --> B2b["已保存报表（运行/导出/订阅）"]

    BI --> B3["03 指标与数据资产<br/>bi:metric:read"]
    B3 --> B3a["指标目录"]
    B3 --> B3b["指标详情（版本/血缘）"]
    B3 --> B3c["数据资产<br/>bi:asset:read"]
    B3 --> B3d["质量规则<br/>bi:asset:read"]
    B3 --> B3e["业务术语表<br/>bi:asset:read"]

    AI --> A1["01 经营预测<br/>ai:forecast:read"]
    AI --> A2["02 风险预警<br/>ai:risk:read · 流失/异常"]
    AI --> A3["03 智能审单<br/>ai:audit:read"]
    AI --> A4["04 智能问答<br/>ai:assistant:ask"]
```

### 2.1 导航与 URL 参数

| 应用 | 参数 | 取值 | 作用 |
| --- | --- | --- | --- |
| bi-app | `tab` | `dashboard` / `analysis` / `metric` | 定位模块 |
| bi-app | `sub` | `list` / `query` / `reports` / `metrics` / `assets` / `quality` / `glossary` | 定位子页签 |
| bi-app | `dashboard` / `metric` / `dataset` | 资源 id 或 code | 深链直达详情 |
| bi-app | `autoquery` | `1` / `true` | 进入查询构建后自动执行 |
| bi-app | `persona` | `analyst` / `manager` / `governor` / `viewer` / `none` | 演示视角 |
| bi-app | `biMock` / `mock` | `0` / `1` | 演示数据开关 |
| ai-app | `tab` | `forecast` / `risk` / `audit` / `assistant` | 定位页签 |
| ai-app | `sub` | `churn` / `anomaly` | 风险子页签 |
| ai-app | `ticket` / `session` / `metric` / `dimension` / `model` | 资源 id | 深链直达 |
| ai-app | `aiMock` / `mock` | `0` / `1` | 演示数据开关 |

> 驾驶舱组件钻取会带 `?tab=analysis&dataset=ds_order_revenue` 跳转到自助分析（`drill_json.target` + `dataset`）。

## 3. 页面骨架

### 3.1 数据域（侧边导航 + 主区）

```
┌──────────────────────────────────────────────────────────────┐
│ AppHeader  租户名 · 用户 · 演示/真实开关 · 视角切换 · 刷新      │
├───────────────┬──────────────────────────────────────────────┤
│ 侧边栏         │ 页面头：kicker / H1 / 子页签 / 描述 / 权限模式  │
│ 01 驾驶舱      │                                              │
│   驾驶舱列表   │ 内容区（列表 / 详情 / 查询构建 / 指标目录…）    │
│ 02 自助分析    │                                              │
│   查询构建     │                                              │
│   已保存报表   │                                              │
│ 03 指标资产    │                                              │
│   指标目录     │                                              │
│   数据资产     │                                              │
│   质量规则     │                                              │
│   业务术语表   │                                              │
├───────────────┤                                              │
│ 当前租户/权限数 │                                              │
└───────────────┴──────────────────────────────────────────────┘
Toast（3.8s 自动消失，role=status / aria-live=polite）
```

### 3.2 智能域（顶部页签 + 主区）

```
┌──────────────────────────────────────────────────────────────┐
│ AppHeader  租户 · 用户 · 演示/真实 · 视角                       │
├──────────────────────────────────────────────────────────────┤
│ [01 经营预测] [02 风险预警] [03 智能审单] [04 智能问答]        │
│ 状态点 · 数据模式（演示数据 / 真实接口 /api/ai/**）· 日期       │
├──────────────────────────────────────────────────────────────┤
│ 页面头：kicker / H1 / 描述 / 权限模式 / 刷新                    │
│ 权限说明条（当缺少部分页签权限时）                               │
│ 内容区                                                         │
└──────────────────────────────────────────────────────────────┘
```

## 4. 设计令牌

数据域（`frontend/apps/bi-app/src/styles.css`）：

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `--bi-bg` / `--bi-bg-soft` | `#070b14` / `#0b1220` | 页面底色 |
| `--bi-panel` / `--bi-panel-2` | `#0f1726` / `#121c2e` | 卡片与分层卡片 |
| `--bi-line` / `--bi-line-strong` | `rgba(148,163,184,.15)` / `.28` | 分隔线与描边 |
| `--bi-ink` / `--bi-ink-soft` / `--bi-muted` | `#e7eef9` / `#aab8cc` / `#7f8ea5` | 主/次/弱文本 |
| `--bi-mint` / `--bi-mint-deep` | `#4ee1c1` / `#1fae93` | 主强调、正向趋势 |
| `--bi-amber` / `--bi-rose` / `--bi-blue` | `#f5b45c` / `#f0709a` / `#7aa2ff` | 警告 / 风险 / 链接 |
| `--bi-radius` / `--bi-shadow` | `16px` / 深阴影 | 卡片圆角与层次 |

智能域（`frontend/apps/ai-app/src/styles.css`）：

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `--ai-bg` / `--ai-panel` | `#05070d` / `#0c1220` | 底色 / 卡片 |
| `--ai-violet` / `--ai-violet-deep` | `#8c7bff` / `#5b49d6` | 智能域主色（区别于数据域薄荷绿） |
| `--ai-cyan` / `--ai-green` / `--ai-amber` / `--ai-rose` | `#54e6d0` / `#63e6a8` / `#f6b95f` / `#ff6f91` | 预测 / 正常 / 关注 / 高风险 |
| `--ai-radius` | `16px` | 与数据域一致的圆角 |

**语义色规则**：高风险/下跌统一用 `rose`；中风险/偏离用 `amber`；正常/准确用 `green`；预测值用 `cyan`；历史实际用 `ink-soft`。

## 5. 组件清单

| 组件 | 路径 | 职责 | 关键交互 |
| --- | --- | --- | --- |
| `AppHeader` | `frontend/apps/bi-app/src/components/AppHeader.vue`、`frontend/apps/ai-app/src/components/AppHeader.vue` | 品牌、租户、用户、演示开关、视角切换 | 切换 mock 会重置当前模块并 toast 提示 |
| `StatusState` | 两个 app 同名组件 | 加载 / 空 / 错误 / 无权限占位 | 展示 `error.message` 与重试 |
| `PermissionNote` | 两个 app 同名组件 | 权限说明条 | 列出缺失权限码与中文名 |
| `KpiCard` | `frontend/apps/bi-app/src/components/KpiCard.vue` | KPI 数值、单位、环比（`config.compare=MoM`） | 点击下钻 |
| `LineChart` / `BarChart` / `DonutChart` / `Sparkline` | `frontend/apps/bi-app/src/components/charts/` | 纯 SVG 图表，无第三方图表库 | 悬浮显示数值（由父组件控制） |
| `DashboardListView` / `DashboardDetailView` / `DashboardModule` | `frontend/apps/bi-app/src/components/dashboard/` | 驾驶舱列表、详情、刷新、发布、版本 | 刷新、发布、切版本、下钻 |
| `QueryBuilder` / `ResultPanel` / `AnalysisModule` | `frontend/apps/bi-app/src/components/analysis/` | 查询构建与结果 | 维度/度量/筛选/排序、运行、保存 |
| `SaveReportDialog` / `SubscribeDialog` / `SavedReportList` | 同上 | 保存、订阅、已保存报表 | 导出、运行、订阅、取消 |
| `MetricModule` / `MetricCatalogView` / `MetricDetailView` / `MetricVersionDialog` | `frontend/apps/bi-app/src/components/metric/` | 指标目录与详情、登记新版本 | 版本对比、编辑 |
| `LineageGraph` | 同上 | 指标血缘（节点+有向边） | 点击节点跳转 |
| `AssetCatalogView` / `QualityRuleView` / `GlossaryView` | 同上 | 资产、质量规则、术语 | 执行校验、筛选 |
| `ForecastModule` / `ForecastChart` | `frontend/apps/ai-app/src/components/forecast/` | 预测主视图与实际/预测/区间对比 | 切目标、主体、期间、模型、重算 |
| `RiskModule` / `ChurnView` / `AnomalyView` / `AnomalyChart` | `frontend/apps/ai-app/src/components/risk/` | 流失分层、特征贡献、异常序列 | 切等级、查看贡献、异常定位 |
| `AuditModule` / `AuditTicketDrawer` | `frontend/apps/ai-app/src/components/audit/` | 审单队列与详情抽屉 | 通过/退回/转人工、批量 |
| `AssistantModule` | `frontend/apps/ai-app/src/components/assistant/` | 问答与会话 | 推荐问题、追问、查看来源 |

## 6. 关键页面设计

### 6.1 驾驶舱详情

| 区域 | 内容 | 规则 |
| --- | --- | --- |
| 页面头 | 看板名、状态徽标（PUBLISHED/DRAFT）、版本号、最近刷新时间 | 状态色：PUBLISHED 绿、DRAFT 琥珀 |
| 操作区 | 刷新、发布（已发布禁用）、版本（下拉） | 刷新按钮仅在 `bi:dashboard:write` 时展示（见 §10 差异 D1） |
| 筛选条 | 看板级筛选（如 `period=2026-12`） | 变更筛选后需重新刷新才生效 |
| KPI 行 | 4 张 KPI 卡（营业收入/订单量/期末人数/库存金额） | 大字号数值 + 单位 + 环比标签 |
| 结构区 | 柱状（区域收入分布）、折线、环图、表格 | 非 KPI 组件最多展示 50 组 |
| 空态 | 无组件：提示「至少配置一个 KPI 卡片才能发布」 | 与后端发布校验一致 |

### 6.2 查询构建

| 区域 | 内容 | 交互 |
| --- | --- | --- |
| 左栏：数据集 | 数据集下拉（含来源域标签） | 切换数据集清空已选字段 |
| 中栏：字段 | 维度区 / 度量区（来自 `fields` 的 role） | 点击添加；度量需选聚合方式 |
| 右栏：筛选与排序 | 字段 + 操作符 + 值（BETWEEN 双值、IN 多值） | 操作符切换时校验值数量 |
| 顶部：条数 | `limit`（1–1000，默认 100） | 超限前端先拦截 |
| 结果区 | 表格 + 合计行 + 耗时 + 行数 | 空结果提示「当前条件无数据」 |
| 底部动作 | 保存为报表、导出 CSV、订阅 | 按权限显示/禁用 |

### 6.3 指标详情与血缘

| 区域 | 内容 |
| --- | --- |
| 头部 | 指标名、编码、状态、版本徽标、负责人、主题域 |
| 口径卡 | 公式（等宽字体）、口径说明、单位、来源数据集、可分析维度 |
| 版本台账 | 时间倒序列表：版本号、变更说明、变更人、时间；可打开对比弹窗 |
| 血缘图 | 指标为中心，上游为指标/数据集/资产节点，边标注 `DERIVES_FROM` |
| 关联术语 | 术语名 + 定义 + 同义词 |

### 6.4 风险预警（流失 / 异常）

| 子页签 | 主区 | 交互 |
| --- | --- | --- |
| 客户流失风险 | 分层统计（高/中/低）+ 客户列表（评分、等级、最近成交期间） | 点击客户展开四维贡献条（活跃度/频次/金额下滑/投诉） |
| 经营异常检测 | 序列选择（收入/成本/库存/回款）+ 异常点列表 + 时序图（实际 vs 期望） | 高严重度以 rose 标注；点击定位期次 |

### 6.5 智能审单

| 区域 | 内容 | 规则 |
| --- | --- | --- |
| 队列 | 按风险分倒序，列：单号、类型、金额、供应商、风险分/等级、状态 | 默认筛选 PENDING；高风险置顶 |
| 详情抽屉 | 单据摘要 + 命中规则列表（类型/严重度/消息/建议/证据） | 规则与模型来源用不同标签（RULE/MODEL） |
| 动作区 | 通过 / 退回 / 转人工 / 批量 | 驳回与上报必须填意见；已处理单据动作禁用并提示原因 |
| 提示 | 固定说明「仅提供建议，不会自动过账」 | 与后端 `autoPosted=false` 一致 |

### 6.6 智能问答

| 区域 | 内容 | 规则 |
| --- | --- | --- |
| 推荐问题 | 4 条（销售收入、流失客户、待审高风险单据、现金流预测） | 点击填入输入框 |
| 答案卡 | 答案正文 + 意图/置信度标签 + 来源列表 + 口径列表 | `NO_DATA` 时展示「无法给出结论」与补充建议 |
| 历史会话 | 左侧或底部列表，按时间倒序 | 点击回看单条问答 |

## 7. 状态与反馈设计

| 状态 | 触发 | 表现 | 文案 |
| --- | --- | --- | --- |
| 加载 | 首次进入/刷新 | 骨架或 `StatusState` 加载态 | 「正在加载…」 |
| 空数据 | 列表无记录 | 空态插图 + 主行动按钮 | 「暂无数据，可先配置数据集/看板」 |
| 业务错误 | 4xx | `StatusState` 错误态 + 后端 `message` | 如「驾驶舱不存在：dsh_xxx」 |
| 服务错误 | 5xx | 错误态 + requestId 提示 | 「服务内部错误，请联系管理员并提供 requestId」 |
| 限流/容量 | `FL100503` | 提示稍后重试 | 「驾驶舱刷新并发已达上限，请稍后重试」 |
| 权限不足（整页） | 无任何域权限 | 403 页 + 重新检查 + 切只读 | 「当前账号没有数据域访问权限」 |
| 权限不足（局部） | 缺某页签/动作 | 入口隐藏或按钮禁用 + `title` 原因 + 权限说明条 | 「缺少权限 bi:dashboard:publish」 |
| 演示模式 | `mock=1` | 侧栏/状态区标注「演示数据运行中」 | 切真实后提示确认网关就绪 |
| 成功提示 | 保存/发布/导出/订阅 | Toast 3.8s | 「已发布驾驶舱版本 2」 |

## 8. 交互细则

| 交互 | 规则 | 后端对应 |
| --- | --- | --- |
| 刷新驾驶舱 | 保留当前筛选；成功后更新 KPI 与图表；失败展示错误并可重试 | `POST /dashboards/{id}/refresh` |
| 发布驾驶舱 | 二次确认 → 成功后状态变 PUBLISHED、版本 +1；已发布时按钮禁用 | `POST /dashboards/{id}/publish` |
| 组件下钻 | 读取组件 `drill_json`，带 `dataset` 与 `field` 跳转查询构建 | 前端路由 |
| 保存报表 | 必填名称；编码可留空自动生成；成功后可前往「已保存报表」 | `POST /reports` |
| 运行报表 | 展示结果与耗时；运行记录可在详情查看 | `POST /reports/{id}/run` |
| 导出 CSV | 直接触发浏览器下载，文件名含报表名与日期 | `GET /reports/{id}/export` |
| 订阅 | 选频率（日/周/月）与收件人；格式固定 CSV | `POST /reports/{id}/schedules` |
| 取消订阅 | 二次确认；已取消后执行按钮禁用 | `POST /schedules/{id}/cancel` |
| 指标登记新版本 | 修改公式/口径 → 填写变更说明 → 保存；提示版本 +1 | `PUT /metrics/{id}`（`changeNote`） |
| 质量校验 | 点击执行 → 显示 PASS/FAIL、不合规行数 | `POST /quality-rules/{id}/check` |
| 预测重算 | 选择期间与模型 → 执行 → 显示新批次与 MAPE | `POST /forecast/runs`、`/rerun` |
| 审单批量处理 | 勾选多条 → 批量通过/退回；逐条失败给出原因 | 前端循环调用 `POST /cases/{id}/review`（后端无批量接口） |
| 预警确认 | 仅 OPEN 可确认；确认后状态变已确认 | `POST /risk/alerts/{id}/ack` |

> ⚠️ 审单「批量」在契约层**没有批量端点**，前端为逐条调用；大批量操作需评估时延与失败回滚（当前无事务补偿）。

## 9. 响应式与可访问性

| 项 | 设计 |
| --- | --- |
| 断点 | 桌面优先（≥1280px 三栏/多列）；≥1024px 侧栏可折叠；<960px 单列堆叠，表格横向滚动 |
| 触控 | 按钮最小 32×32px；列表行点击区域整行可点 |
| 键盘 | 导航与按钮可 Tab 聚焦，焦点样式使用 `--bi-mint` / `--ai-violet` 描边 |
| 语义 | 侧栏 `aria-label="数据域导航"`、页签 `aria-label="智能域页签"`、Toast `role="status" aria-live="polite"` |
| 色盲友好 | 风险除颜色外同时用文字标签（高/中/低）；趋势箭头与百分比并存 |
| 数字格式 | 金额千分位 + 2 位小数；比率 2 位小数 + `%`；期间统一 `yyyy-MM` |

## 10. 前端与契约差异清单

以下为代码中真实存在的前后端/契约差异，交付与测试需按此口径验收：

| 编号 | 差异 | 事实 | 影响 | 建议 |
| --- | --- | --- | --- | --- |
| D1 | 刷新权限不一致 | 前端「刷新」按钮要求 `bi:dashboard:write`（`permissions.js#dashboardActionStates`），后端 `POST /refresh` 只需 `bi:dashboard:read` | 只读用户实际可刷新但看不到按钮 | 统一为 read（前端改权限点）或后端收紧为 write，二选一 |
| D2 | 导出/订阅权限常量缺失 | `bi-app/src/constants.js` 的 `PERSONAS` 引用 `BI_PERMISSIONS.REPORT_EXPORT`、`REPORT_SUBSCRIBE`，但 `BI_PERMISSIONS` 未定义这两个键 | 演示视角中为 `undefined`（被 `filter(Boolean)` 过滤）；动作判定实际用 `bi:report:read` / `write` | 删除未定义键或补定义，并在权限说明中明确「导出复用读权限」 |
| D3 | 审单状态枚举不一致 | 前端 `AUDIT_STATUSES`：PENDING/APPROVED/RETURNED/ESCALATED；后端：PENDING/CONFIRMED/REJECTED/ESCALATED | 真实模式下筛选 `APPROVED`/`RETURNED` 无结果 | 前端对齐后端枚举（或后端加映射） |
| D4 | 异常状态枚举不一致 | 前端 `ANOMALY_STATUSES`：OPEN/CONFIRMED/IGNORED；后端预警：OPEN/ACKNOWLEDGED/CLOSED | 同上 | 对齐 |
| D5 | 异常等级枚举不一致 | 前端 `ANOMALY_LEVELS`：P1/P2/P3；后端：HIGH/MEDIUM/LOW | 筛选值无效 | 对齐 |
| D6 | 风险后续动作 | 前端 `riskFollowUpState` 依赖 `customer.status=RESOLVED`，后端 `ChurnScore` 无 `status` 字段 | 跟进按钮状态恒为可点 | 明确「风险跟进」是否属于本域能力 |
| D7 | 演示默认开启 | 两应用 `isMockEnabled()` 默认返回 `true` | 误把演示数据当真实数据 | 生产构建通过 `VITE_BI_MOCK=0` / `VITE_AI_MOCK=0` 固化真实模式 |
| D8 | 分页参数 | 前端驾驶舱/资产/术语列表未传 `page/size`（后端无此参数或忽略） | 列表一次返回全部（受后端上限约束） | 大数据量时补分页 |

## 11. 变更记录

| 版本 | 日期 | 变更内容 | 编制 |
| --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 首版：信息架构与 URL 约定、页面骨架、双域设计令牌、组件清单、6 个关键页面、状态与交互细则、8 条前后端差异 | 业务域产品经理 |
