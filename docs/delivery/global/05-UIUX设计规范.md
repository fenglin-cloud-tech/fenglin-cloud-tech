# 丰麟云枢 UI/UX 设计规范

| 项 | 内容 |
| --- | --- |
| 文档编号 | FL-GLB-05 |
| 版本 | V1.0 |
| 日期 | 2026-12-22 |
| 代码基线 | `fenglin-cloud-tech` `main` `3bc3683` |
| 适用范围 | 统一工作台（`frontend/workbench`）、管理端（`frontend/admin`）、17 个微应用（`frontend/*`）的界面设计、组件复用与微前端装载 |
| 事实来源 | `frontend/workbench/src/styles.css`、`frontend/*/vite.config.js`、`frontend/*/src/**/*.vue`、`deploy/nginx.conf`、`deploy/private/README.md` §2 |

> **重要说明**：仓库中**不存在独立的 UI/UX 设计规范文档**（无设计稿、无 Figma 导出、无组件库文档）。本文件以**代码事实**为准整理设计语言、布局、组件、状态与装载机制，不做设计意图的推测；未在代码中出现的规范（如完整的栅格系统、深色模式、国际化）标注为 × 未实现。

## 变更记录

| 版本 | 日期 | 变更内容 | 编制/评审 |
| --- | --- | --- | --- |
| V1.0 | 2026-12-22 | 首次编制：从 CSS 变量、组件与 572 个 `.vue` 文件反推设计语言与页面清单 | 产品规划组 / 待前端评审 |

---

## 1. 界面总体结构

### 1.1 三种界面形态

```mermaid
flowchart LR
  subgraph W["统一工作台 frontend/workbench:5173"]
    W1["登录 /login"] --> W2["选租户 /tenants"] --> W3["工作台 /workbench"]
    W3 --> W4["应用中心 /workbench/apps"]
    W3 --> W5["待办 /workbench/todos"]
    W3 --> W6["消息 /workbench/messages"]
    W3 --> W7["搜索 /workbench/search"]
    W3 --> W8["订阅与用量 /workbench/billing"]
    W4 --> W9["微应用 /apps/&lt;product&gt;?tab=…"]
  end
  subgraph A["管理端 frontend/admin:5174"]
    A1["平台登录 /login"] --> A2["仪表盘"]
    A2 --> A3["租户/成员/套件/计费/连接器/审计/安全"]
  end
  subgraph M["微应用（独立 ESM）"]
    M1["expense 5175 · hcm 5176 · fin 5177 · eam 5178 · grc 5179 · pay 5180 · oac 5181 · scm 5182 · crm 5183 · pm 5184 · bi 5185 · mom 5186 · ai 5187 · tms 5188 · edu 5189 · pos 5190"]
  end
  W9 -.动态 import.-> M
```

### 1.2 工作台外壳（`AppShell.vue`）

| 区域 | 内容 | 代码事实 |
| --- | --- | --- |
| 顶栏 | 品牌「丰麟云枢」+ 副标「统一工作台」+ 全局搜索 + 演示数据角标 + 当前租户 + 切换租户 + 用户名 + 退出 | `AppShell.vue` |
| 导航 | 工作台 / 全局搜索 / 待办中心（未读角标）/ 消息中心（未读角标）/ 应用中心 / 订阅与用量（仅 `billing:read` 可见） | `AppShell.vue` `navItems` |
| 主体 | 页头（标题 + 副标 + 操作槽 `actions`）+ 内容区 | `page` / `page-head` |
| 角标 | 未读数 > 99 显示 `99+` | `nav-badge` |

### 1.3 管理端外壳

| 区域 | 内容 |
| --- | --- |
| 登录 | `AdminLoginView.vue`（独立客户端 `fl-admin`，仅平台管理员） |
| 导航 | 仪表盘、租户、租户成员、套件目录/开通、套件工厂、计费（套餐/订阅/账单/发票/用量/开通）、连接器、审计、安全控制台 |
| 隔离 | 独立端口 5174 + 独立网关 8090，与用户端不共享登录态 |

---

## 2. 设计语言（Design Tokens）

### 2.1 颜色（`frontend/workbench/src/styles.css` `:root`）

| Token | 值 | 用途 |
| --- | --- | --- |
| `--navy` | `#0d2b45` | 主品牌深蓝（顶栏、标题） |
| `--navy-soft` | `#17456b` | 次级深蓝（悬停、次级按钮） |
| `--teal` | `#0f9d8a` | 主强调色（链接、选中态、主动作） |
| `--teal-soft` | `#e6f6f3` | 强调色浅底（标签、选中背景） |
| `--ink` | `#1c2b36` | 正文文字 |
| `--muted` | `#6b7c8c` | 辅助文字 |
| `--line` | `#e2e8ee` | 分割线/边框 |
| `--bg` | `#f4f7fa` | 页面背景 |
| `--white` | `#ffffff` | 卡片背景 |
| `--danger` | `#c0392b` | 错误/危险操作 |

### 2.2 字体与字号

| 项 | 值 |
| --- | --- |
| 字体栈 | `"PingFang SC", "Microsoft YaHei", "Noto Sans SC", system-ui, sans-serif` |
| 按钮字号 | 14 px（`.btn`） |
| 标题 | `h1/h2/h3` 统一 `margin: 0`，层级由各页面 class 控制（无全局字号阶梯 token） |
| 行高/字重 | 未集中定义，按组件局部样式（× 未 token 化） |

### 2.3 形状与间距

| 项 | 值 |
| --- | --- |
| 圆角 | 8 px（`.btn` 等） |
| 按钮内边距 | 9 px × 16 px |
| 边框 | 1 px `var(--line)` |
| 阴影 | 未统一 token（各页面自定义或不用） |
| 间距刻度 | 未定义（× 无 4/8 pt 栅格 token） |

> 现状结论：设计语言为**轻量自定义 CSS 变量方案**，未引入 UI 组件库（无 Element Plus / Ant Design 依赖），主题扩展只能改 CSS 变量。

---

## 3. 布局与栅格

### 3.1 布局模式

| 模式 | 使用场景 | 实现 |
| --- | --- | --- |
| 顶栏 + 一级导航 + 内容 | 工作台全部页面 | `AppShell` + `.page` |
| 页面头（标题/副标/操作） | 所有业务页 | `.page-head` + `.page-actions` 插槽 |
| 列表页 | 台账/花名册/单据列表 | 表格 + 筛选条 + 分页 |
| 详情页 | 单据/合同/资产卡片 | 头部摘要 + 分栏（主信息 / 时间线 / 操作） |
| 看板页 | 商机、任务、工单 | 列式卡片布局 |
| 抽屉 | 待办详情、快速编辑 | `TodoDrawer.vue`（`aria-modal`） |
| 宫格 | 应用中心 | `AppTile.vue` 网格 |

### 3.2 断点（真实实现）

| 断点 | 位置 | 用途 |
| --- | --- | --- |
| `max-width: 1024px` | 工作台样式 | 平板：导航/网格收窄 |
| `max-width: 980px` | 微应用样式 | 双栏转单栏 |
| `max-width: 860px` | 微应用样式 | 中等屏：表格横向滚动、卡片堆叠 |
| `max-width: 720px` | 工作台样式 | 移动：顶栏折叠、按钮全宽 |

> 断点为媒体查询硬编码，**未使用容器查询**，也未定义栅格系统（12 栏/24 栏）；列宽由 flex/grid 局部定义。

### 3.3 响应式约束

| 约束 | 说明 |
| --- | --- |
| 最小可用宽度 | 移动端 720 px 以下布局可用，但密集表格需横向滚动 |
| 微应用内嵌 | 微应用在 `/apps/<product>` 容器内渲染，宽度由工作台内容区决定 |
| 独立预览 | 每个微应用可独立端口访问（开发/验收用），样式与内嵌一致 |
| 触屏 | 打卡等功能提供移动端页面，未做专门手势适配 |

---

## 4. 组件规范

### 4.1 通用组件（工作台）

| 组件 | 文件 | 职责 | 关键属性/状态 |
| --- | --- | --- | --- |
| `AppShell` | `components/AppShell.vue` | 外壳、导航、租户切换、退出 | `title`、`subtitle`、`active`、`actions` 插槽 |
| `AppTile` | `components/AppTile.vue` | 应用宫格项 | 名称、图标、可用性、未订阅 CTA |
| `TodoRow` | `components/TodoRow.vue` | 待办行 | 类型/状态/优先级/申请人/金额 |
| `TodoDrawer` | `components/TodoDrawer.vue` | 待办详情抽屉 | 通过/驳回、`aria-modal` |
| `MessageRow` | `components/MessageRow.vue` | 消息行 | 已读/未读、展开即已读 |
| `GlobalSearch` | `components/GlobalSearch.vue` | 顶栏搜索 | 关键词、结果下拉 |

### 4.2 业务组件模式

| 模式 | 说明 | 示例 |
| --- | --- | --- |
| 状态机驱动按钮 | 按钮可用性由单据状态决定，非法操作不展示或禁用 | 合同 `DRAFT` 才可提交审批；工单 `DONE` 不可回退 |
| 三权分离提示 | 制单/审核/记账按权限点隐藏按钮 | 财务凭证 |
| 只读快照标注 | 跨域只读数据显式标注来源与时间 | 客户 360 的应收发票、SCM 订单快照 |
| 审批轨迹时间线 | 变更/审批记录以时间线展示 | 资产变更、合同审批、员工异动 |
| 危险操作二次确认 | 删除/作废/终止需确认并填原因 | 线索作废、合同终止、资产报废 |

### 4.3 表格与表单

| 项 | 规范 |
| --- | --- |
| 分页 | 默认 20 条/页，最大 100（与接口一致） |
| 筛选 | 关键词 + 状态 + 时间区间 + 组织等，条件保留在 URL query（部分页面） |
| 排序 | 列头排序（服务端支持时） |
| 必填校验 | 前端即时校验 + 服务端 422 双保险 |
| 金额展示 | 千分位 + 4 位小数（与 `DECIMAL(20,4)` 对齐） |
| 长文本 | 截断 + tooltip/展开 |
| 空表格 | 展示空态插画/文案 + 主操作按钮 |

---

## 5. 状态与空态

### 5.1 四态规范（加载/空/错误/无权限）

| 状态 | 展示 | 实现事实 |
| --- | --- | --- |
| 加载中 | 骨架/占位或"加载中"文案 | 各页面局部 `loading` 状态 |
| 空态 | 说明文案 + 引导操作（如"新建"） | 工作台 `WorkbenchView`、`MessageCenterView`、`SearchView` 等含"暂无"文案 |
| 错误态 | 错误文案 + 重试 | `FinAppView.vue` 等微应用容器有 `error` 状态与重试入口 |
| 无权限 | 403 提示或隐藏入口 | 导航按权限过滤（如 `billing:read`） |
| 降级/演示 | 顶栏"演示数据"角标 | `USING_MOCK` 标记 |

### 5.2 空态文案基线

| 页面 | 空态语义 |
| --- | --- |
| 待办中心 | 无待办时提示"暂无待办" + 返回工作台 |
| 消息中心 | 分类 Tab 下无消息时提示；全部已读后保持空态 |
| 应用中心 | 未订阅分组展示 CTA（`subscribe`），已订阅为空时提示搜索 |
| 搜索 | 无结果时提示调整关键词或检查订阅范围 |
| 业务列表 | 无数据 + 新建按钮；筛选无结果 + 清除筛选 |

### 5.3 交互反馈

| 反馈 | 实现 |
| --- | --- |
| 操作成功 | 行内提示/顶部 toast（局部实现） |
| 操作失败 | 展示错误码与 message（来自统一响应体） |
| 幂等重复 | 409 时提示"已处理"，不重复提交 |
| 长任务 | 显示处理中（如算薪、折旧、MRP 运行） |

---

## 6. 无障碍（可访问性）

### 6.1 现状统计（工作台 + 财务微应用抽样）

| 属性 | 出现次数 | 用途 |
| --- | ---: | --- |
| `aria-label` | 187 | 图标按钮、导航、搜索框 |
| `aria-live` | 38 | 异步结果/提示播报 |
| `aria-modal` | 30 | 抽屉/对话框 |
| `aria-hidden` | 15 | 装饰元素 |
| `aria-selected` | 6 | Tab/列表选中 |
| `aria-disabled` | 1 | 禁用态 |

### 6.2 规范要求

| 项 | 要求 | 现状 |
| --- | --- | --- |
| 键盘可达 | 全部交互元素可 Tab 聚焦，抽屉可 Esc 关闭 | ◐ 部分实现（无统一焦点陷阱） |
| 语义化 | 导航用 `<nav aria-label>`，表格用 `<table>`，按钮用 `<button>` | ✅ |
| 表单标签 | 输入框必须有关联 `<label>` 或 `aria-label` | ◐ |
| 对比度 | 正文 ≥ 4.5:1（`--ink` on `--bg` 满足） | ✅ |
| 动效 | 尊重 `prefers-reduced-motion` | × 未实现 |
| 屏幕阅读器回归 | 无自动化 a11y 测试（无 axe/jest-axe 依赖） | × |

---

## 7. 微前端装载规范

### 7.1 装载机制（真实实现）

```mermaid
sequenceDiagram
  participant U as 用户
  participant WB as 工作台 :5173
  participant V as /apps/fin 路由（FinAppView.vue）
  participant M as 微应用 ESM
  U->>WB: 点击应用中心「财务会计」
  WB->>WB: 路由 /apps/fin?tab=ar
  WB->>V: 渲染容器（读 tab 决定标题/副标）
  V->>M: dynamic import(模块 URL)
  Note over V,M: DEV: http://localhost:5177/src/micro.js<br/>PROD: ${origin}/micro/fin/fin-app.js<br/>可用 VITE_FIN_APP_URL 覆盖
  M-->>V: 导出 mount(container, props)
  V->>M: mount(el, { apiBase, session, permissions })
  M-->>U: 渲染业务页（共用登录态与租户上下文）
```

| 项 | 规范 |
| --- | --- |
| 构建形态 | 每个微应用 `vite build` 以 `lib` + `es` 格式输出单文件 `<app>-app.js`（`inlineDynamicImports: true`） |
| 产物路径 | `/micro/<app>/<app>-app.js`（由 Nginx / Ingress 路由到同一 Web 容器） |
| 开发地址 | `http://localhost:<dev-port>/src/micro.js` |
| 端口约定 | expense 5175、hcm 5176、fin 5177、eam 5178、grc 5179、pay 5180、oac 5181、scm 5182、crm 5183、pm 5184、bi 5185、mom 5186、ai 5187、tms 5188、edu 5189、pos 5190 |
| 覆盖变量 | `VITE_<APP>_APP_URL`（如 `VITE_FIN_APP_URL`） |
| 上下文传递 | `apiBase`、`session`（用户/租户/角色）、权限点；微应用不自建登录 |
| 样式隔离 | 无 Shadow DOM / CSS Module 隔离，靠命名前缀与作用域约定（⚠ 存在样式互相污染风险） |
| 路由 | 微应用内部路由由 `tab` query 驱动，工作台不接管其子路由 |
| 失败处理 | 模块加载失败展示错误态 + 重试 |

### 7.2 端口冲突（已知）

`frontend/apps/cln/vite.config.js` 与 `frontend/apps/bi-app/vite.config.js` 均声明 `5185` 且 `strictPort: true`。`scripts/dev/start-local.sh` 只启动 15 个前端（5173–5187，不含 cln/edu/tms/pos 的 dev server），因此该冲突在本地脚本下不触发；同时手工 `npm run dev -w @fl/cln-app` 与 `@fl/bi-app` 会失败。处置：`npm run dev -w @fl/cln-app -- --port 5191`。

---

## 8. 页面清单索引

### 8.1 数量事实

| 前端工程 | `.vue` 文件 | 页面/组件数（含子组件） | 测试文件 |
| --- | ---: | ---: | ---: |
| 工作台 `frontend/workbench` | 35 | 35 | 10 |
| 管理端 `frontend/admin` | 21 | 21 | 9 |
| 财务 `frontend/apps/fin-app` | 70 | 70 | 27 |
| 客户 `frontend/apps/crm-app` | 72 | 72 | 14 |
| 人力 `frontend/apps/hcm-app` | 42 | 42 | 22 |
| 供应链 `frontend/apps/scm-app` | 41 | 41 | 10 |
| 制造 `frontend/apps/mom-app` | 40 | 40 | 10 |
| 零售 `frontend/apps/pos` | 39 | 39 | 7 |
| 项目 `frontend/apps/pm-app` | 32 | 32 | 6 |
| 教育 `frontend/apps/edu` | 31 | 31 | 9 |
| 合同 `frontend/apps/grc-app` | 29 | 29 | 12 |
| 资产 `frontend/apps/eam-app` | 27 | 27 | 16 |
| 数据 `frontend/apps/bi-app` | 26 | 26 | 6 |
| 协同 `frontend/apps/oac-app` | 19 | 19 | 13 |
| 薪酬 `frontend/apps/pay-app` | 12 | 12 | 6 |
| 物流 `frontend/apps/tms` | 12 | 12 | 8 |
| 医疗 `frontend/apps/cln` | 11 | 11 | 6 |
| 智能 `frontend/apps/ai-app` | 13 | 13 | 8 |
| 费用壳 `frontend/apps/expense-app` | 0 | 跳转工作台 | 0 |
| **合计** | **572** | **572** | **199** |

> `.vue` 文件数包含页面与子组件，不等同于"独立路由页面数"；仓库未登记路由页面总数。**本基线不存在"249 页"清单**，相关口径澄清见 [06-测试与质量报告.md](./06-测试与质量报告.md) §4。

### 8.2 工作台页面

| 路由 | 文件 | 说明 |
| --- | --- | --- |
| `/login` | `LoginView.vue` | 账密登录 |
| `/tenants` | `TenantSelectView.vue` | 租户选择 |
| `/workbench` | `WorkbenchView.vue` | 首页聚合（应用、待办、消息、角色） |
| `/workbench/apps` | `AppCenterView.vue` | 应用中心（已订阅/未开通） |
| `/workbench/todos` | `TodoCenterView.vue` | 统一待办 |
| `/workbench/messages` | `MessageCenterView.vue` | 消息中心 |
| `/workbench/search` | `SearchView.vue` | 统一搜索 |
| `/workbench/billing` | `BillingSelfView.vue` | 订阅与用量自助 |
| `/activate` | `ActivateView.vue` | 账号激活 |
| `/apps/expense` | `ExpenseAppView.vue` | 费用报销 |
| `/apps/hcm` | `HcmAppView.vue` | 人力（组织人事/考勤/招聘/绩效/培训） |
| `/apps/fin` | `FinAppView.vue` | 财务（总账/AR/AP/预算/税务/差旅/资金/合并/教育收费） |
| `/apps/eam` | `EamAppView.vue` | 资产（台账/设施） |
| `/apps/grc` | `GrcAppView.vue` | 合同（合同/法务/内控） |
| `/apps/pay` | `PayAppView.vue` | 薪酬与个税 |
| `/apps/oac` | `OacAppView.vue` | 协同（公告/文档/会议/任务/档案/知识/行政） |
| `/apps/scm` | `ScmAppView.vue` | 供应链（供应商/采购/库存/物流/补货/TMS/运费） |
| `/apps/crm` | `CrmAppView.vue` | 客户（客户/线索/报价/订单/会员/服务/渠道） |
| `/apps/pm` | `PmAppView.vue` | 项目（立项/执行/成本/计量） |
| `/apps/bi` | `BiAppView.vue` | 数据（驾驶舱/分析/指标） |
| `/apps/mom` | `MomAppView.vue` | 制造（BOM/计划/执行/质量/设备/成本） |
| `/apps/ai` | `AiAppView.vue` | 智能（预测/风险/审单/问答） |
| `/apps/pos` | `PosAppView.vue` | 零售（POS/全渠道/促销） |
| `/apps/cln` | `ClnAppView.vue` | 医疗（患者/挂号/接诊/病历/收费/医保） |
| `/apps/edu` | `EduAppView.vue` | 教育（招生/学籍/教务） |
| `/apps/tms` | `TmsAppView.vue` | 物流（运输订单/调度/轨迹） |
| `*` | `NotFoundView.vue` | 404 |

### 8.3 管理端页面

| 路由 | 文件 | 说明 |
| --- | --- | --- |
| `/login` | `AdminLoginView.vue` | 平台管理员登录（MFA 可配） |
| `/` | `AdminDashboardView.vue` | 仪表盘 |
| 租户 | `TenantMembersView.vue`、`TenantSuitesView.vue`、`SuiteProvisioningView.vue` | 租户清单、成员、套件开通 |
| 套件 | `SuiteCatalogView.vue`、`SuiteFactoryView.vue` | 套件目录、套件工厂 |
| 计费 | `BillingPlansView.vue`、`BillingSubscriptionsView.vue`、`BillingBillsView.vue`、`BillingInvoicesView.vue`、`BillingUsageView.vue`、`BillingProvisioningView.vue` | 套餐/订阅/账单/发票/用量/开通 |
| 连接器 | `ConnectorConsoleView.vue` | 连接器目录与实例 |
| 审计 | `AuditConsoleView.vue` | 审计查询与链校验 |
| 安全 | `SecurityConsoleView.vue` | 安全策略、三员、账号 |
| 用户 | `UsersConsoleView.vue` | 平台用户 |

### 8.4 微应用内部页面（按页签）

| 产品 | 页签与主要页面 |
| --- | --- |
| hcm | 组织架构、员工花名册、员工详情（异动时间线）、通讯录、考勤首页/我的考勤/排班/团队看板/汇总月结、招聘需求/候选人管道/面试/Offer、绩效周期/目标/评价/校准、培训课程/计划 |
| fin | 科目表、凭证、期间、报表（资产负债表/利润表/现金流量表/余额表/明细账）、AR（看板/客户/发票/收款/账龄）、AP（看板/供应商/发票/付款/预付/账龄）、预算（模型/版本/编制/执行/差异/检查）、税务（税码/发票池/增值税/附加税/所得税/申报/缴纳/台账）、差旅、资金、合并 |
| scm | 供应商档案/准入/绩效、请购/比价/采购订单/收货退货、库存/仓库/库位/批次/调拨/预留/盘点/预警、物流与运输、需求计划与补货 |
| crm | 客户列表/详情 360/联系人/标签/活动、线索池/商机看板/商机详情、报价/合同、订单/履约/回款/发票、会员/积分/优惠券/客群/活动 ROI、服务工单、渠道返利 |
| pm | 项目台账/章程/WBS/里程碑/基线/预算、任务看板/周工时/问题风险/变更、成本/收入/开票计划/损益、施工计量（清单/进度/签证/计量/分包） |
| mom | BOM 清单/多级结构/工艺路线/ECN、MPS/MRP/产能/APS/工单、报工、质检/NCR、设备/停机、成本标准/收集/卷积/结算/差异 |
| eam | 资产总览/台账/卡片/领用/退库/调拨/借用/归还/维修/报废、折旧试算/批次/明细、盘点计划/任务/差异、分类/地点、设施与空间 |
| oac | 协同首页、公告、文档库、会议室/预约、日程、任务看板、档案、知识库、行政服务 |
| grc | 合同看板/列表/详情/起草/审批/签署/变更/续签/终止/归档、模板/条款、相对方、到期提醒、法务、内控 |
| bi | 驾驶舱列表/详情、数据集/查询构建/保存报表/导出/订阅、指标目录/详情/血缘/资产/质量/术语 |
| pay | 薪酬看板、薪资项目、社保配置、专项扣除、薪资档案、算薪向导、工资表、工资条、个税、代发 |
| cln | 患者索引、挂号、接诊、医嘱/病历、收费、医保结算 |
| edu | 招生、学籍、教务排课/考务、收费（在 fin 侧） |
| tms | 运输订单、调度派车、轨迹温控、运费对账 |
| pos | 收银台、促销分摊、全渠道履约、门店库存 |
| ai | 预测、风险、审单、问答 |

---

## 9. 文案与国际化

| 项 | 现状 |
| --- | --- |
| 语言 | 简体中文硬编码（无 i18n 框架） |
| 术语一致性 | 产品名统一「丰麟云 X」（人力/财务/供应链/客户/项目/制造/资产/协同/合同/数据/医疗/教育/物流），单元名与 `SuiteUnits` 一致 |
| 错误文案 | 直接展示后端 `message`，前端不重写（避免与错误码脱节） |
| 时间 | 后端 UTC，前端按浏览器时区展示 |
| 数字 | 金额千分位 + 4 位小数；数量 6 位小数（按场景） |
| 多语言 | × 未实现（`docs/architecture/05` §4.1 已为多语言字段预留 jsonb 规范，但界面未接入） |

---

## 10. 前端质量与规范落地检查

| 检查项 | 判定方式 | 现状 |
| --- | --- | --- |
| 组件测试 | `npm run test -w @fl/<app>`（Vitest） | ✅ 199 个 spec 文件 |
| 构建 | `npm run build`（19 个 workspace） | ✅ |
| Lint | 未配置 ESLint/Prettier 脚本 | × |
| 类型检查 | 纯 JS（无 TypeScript） | × 无类型约束 |
| 视觉回归 | 无截图对比基线 | × |
| a11y 自动检查 | 无 axe 集成 | × |
| 设计稿对齐 | 无设计稿可比对 | × |

---

## 11. 给研发的落地建议（基于现状的最小改动）

1. 将 `--teal` / `--navy` / 圆角 / 间距抽到共享 `tokens.css`，18 个工程统一引入，消除各应用色值漂移。
2. 解决 `cln` 与 `bi` 的 5185 端口冲突（改为 5191 或读取 `FL_CLN_APP_PORT`）。
3. 微应用样式隔离：为每个微应用根节点加 `.fl-app-<product>` 作用域前缀，避免全局选择器互相影响。
4. 补 `prefers-reduced-motion` 与焦点陷阱（抽屉），提升无障碍达标度。
5. 建立页面清单（路由级）并与 [06-测试与质量报告.md](./06-测试与质量报告.md) 的浏览器走查记录一一对应，形成可回归的"页面×验收点"矩阵。
