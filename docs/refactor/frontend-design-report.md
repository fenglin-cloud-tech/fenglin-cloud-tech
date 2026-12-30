# 前端设计合规改造报告

- 分支：`feat/frontend-design-compliance`
- 基线：`main` @ `529ff58`（refactor(compliance): 按手册第 3 章完成代码合规整改与门禁补齐）
- 依据：《丰麟云创 SaaS 全生命周期标准化开发执行手册》前端设计要求
- 约束执行：**未改路由定义、未改接口调用、未改业务逻辑与权限判断**；品牌色相与品牌标识（丰麟云枢 / 各业务域 LOGO 文字标识）保留；未引入新的视觉风格。

## 1. 改造范围

19 个前端产物 + `frontend/shared`，全部 18 个 `styles.css`（`expense-app` 样式内联在 `src/main.js`）与 18 个 `index.html`（`viewport-fit=cover`）。

| # | 产物 | 样式文件 | 行数（改造后） | `var(--fl-*)` 引用 | 断点组 |
| --- | --- | --- | --- | --- | --- |
| 1 | 统一工作台 `@fl/workbench` | `frontend/workbench/src/styles.css` | 1916 | 531 | 7 |
| 2 | 管理端 `@fl/admin` | `frontend/admin/src/styles.css` | 947 | 523 | 6 |
| 3 | 费用报销 `@fl/expense-app` | `frontend/apps/expense-app/src/main.js`（内联） | — | 全量 | 2 |
| 4 | 组织人事与考勤 `@fl/hcm-app` | `frontend/apps/hcm-app/src/styles.css` | 3983 | 937 | 12 |
| 5 | 财务会计 `@fl/fin-app` | `frontend/apps/fin-app/src/styles.css` | 2385 | 491 | 10 |
| 6 | 固定资产 `@fl/eam-app` | `frontend/apps/eam-app/src/styles.css` | 2825 | 501 | 3 |
| 7 | 合同全生命周期 `@fl/grc-app` | `frontend/apps/grc-app/src/styles.css` | 3568 | 615 | 3 |
| 8 | 薪酬与个税 `@fl/pay-app` | `frontend/apps/pay-app/src/styles.css` | 2651 | 464 | 3 |
| 9 | 协同办公 `@fl/oac-app` | `frontend/apps/oac-app/src/styles.css` | 4509 | 848 | 12 |
| 10 | 供应链 `@fl/scm-app` | `frontend/apps/scm-app/src/styles.css` | 2659 | 527 | 7 |
| 11 | 客户域 `@fl/crm-app` | `frontend/apps/crm-app/src/styles.css` | 2033 | 416 | 6 |
| 12 | 项目域 `@fl/pm-app` | `frontend/apps/pm-app/src/styles.css` | 2577 | 523 | 10 |
| 13 | 数据域 `@fl/bi-app` | `frontend/apps/bi-app/src/styles.css` | 2824 | 572 | 8 |
| 14 | 制造域 `@fl/mom-app` | `frontend/apps/mom-app/src/styles.css` | 3805 | 760 | 12 |
| 15 | 智能域 `@fl/ai-app` | `frontend/apps/ai-app/src/styles.css` | 3224 | 647 | 7 |
| 16 | 医疗门诊 `@fl/cln-app` | `frontend/apps/cln/src/styles.css` | 1941 | 411 | 4 |
| 17 | 教育 `@fl/edu-app` | `frontend/apps/edu/src/styles.css` | 1946 | 351 | 3 |
| 18 | 物流 `@fl/tms-app` | `frontend/apps/tms/src/styles.css` | 2474 | 548 | 6 |
| 19 | 零售 POS `@fl/pos-app` | `frontend/apps/pos/src/styles.css` | 2441 | 556 | 6 |

同时修改：

- 13 个带侧栏的微应用 `App.vue`（crm / pm / pos / scm / eam / grc / pay / oac / mom / bi / cln / edu / tms）：接入侧栏折叠开关。
- 工作台、管理端 `src/router.js`：接入 `scrollBehavior`（返回栈滚动恢复）。
- 18 个 `index.html`：`viewport-fit=cover`（移动端安全区）。
- `frontend/shared/design/*`：统一设计系统（新增）。

## 2. 统一设计系统（`frontend/shared/design`）

| 文件 | 职责 |
| --- | --- |
| `tokens.css` | 设计变量：191 个自定义属性 |
| `base.css` | 基础层：视口/安全区/100vh+dvh、排版基线、焦点可见、触控与输入字号硬指标、减少动效、滚动条 |
| `components.css` | 全局布局组件：77 个 `fl-` 组件类 |
| `responsive.css` | 四档断点统一行为：≥1440、1024–1439、768–1023、<768 |
| `index.css` | 统一入口（各产物 `@import` 一次即可） |
| `sidebar.js` | 侧栏折叠状态单例（localStorage 持久化） |
| `scroll.js` | 返回栈滚动位置保存/恢复 + vue-router `scrollBehavior` 工厂 |

### 2.1 设计变量

| 类别 | 变量 | 取值 |
| --- | --- | --- |
| 间距（8px 栅格，4px 半格） | `--fl-space-*` | 0 / 2 / 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 / 48 / 56 / 64 / 80 / 96 |
| 字号层级 | `--fl-font-*` | 11 / 12 / 13 / 14 / 15 / 16 / 18 / 20 / 24 / 30 / 36；`--fl-font-input: 16px`（硬指标） |
| 色板 | `--fl-color-*` | 品牌族按 LOGO 定稿取色（brand `#0068B3` / hover `#005A9E` / active `#004A85` / 深色导航 `#002D82` / 装饰亮青 `#00C3D9` / soft / line）、品牌渐变 `--fl-gradient-brand`、中性 0–950、语义 success/warning/danger/info、表面/边框/文字、alpha 叠加用 `--fl-rgb-*` 三元组 |
| 圆角 | `--fl-radius-*` | 0 / 2 / 4 / 6 / 8 / 12 / 16 / 20 / pill |
| 阴影 | `--fl-shadow-*` | none / sm / md / lg / xl / focus / inset |
| 断点 | `--fl-bp-*` | 1440 / 1024 / 768（媒体查询字面量同步为 1439/1023/767 上界） |
| z-index | `--fl-z-*` | base 0 / raised 10 / sticky 100 / header 200 / sidebar 300 / dropdown 400 / overlay 500 / modal 600 / toast 700 / tooltip 800 |
| 布局尺寸 | `--fl-*` | header 56 / sidebar 232 / 折叠 64 / content-max 1440 / gutter 24/16 / touch 44 / control 44 / modal 560/860 |
| 安全区 | `--fl-safe-*` | `env(safe-area-inset-*)` 四向 |

### 2.2 全局布局组件

页头（`.fl-header`）、侧栏（`.fl-shell` / `.fl-sidebar` / 折叠态 / 移动抽屉 / `.fl-side__toggle`）、页面容器（`.fl-page` / `.fl-page-head` / `.fl-page__actions`）、工具栏（`.fl-toolbar`）、卡片（`.fl-card`）、表格（`.fl-table-wrap` 横向滚动 + `.fl-table`）、表单（`.fl-form` / `.fl-field` / `.fl-input`）、按钮（`.fl-btn` + primary/secondary/danger/ghost/sm/icon）、空态（`.fl-empty`）、加载态（`.fl-loading` / `.fl-skeleton`）、弹窗（`.fl-modal`）、分页（`.fl-pagination`）、栅格与文本工具类。

## 3. 逐应用改造方法与统计

对 18 个样式文件执行统一转换（脚本化，逐文件校验）：

| 替换类别 | 次数 | 说明 |
| --- | --- | --- |
| 颜色字面量 → 变量 | 2,588 | 命中共享色板 → `var(--fl-color-*)`；命中应用已有色变量 → `var(--<app>-*)`；品牌强调色 → 应用级 `--<app>-color-N`（保留原始色值） |
| 字号 → 层级变量 | 2,227 | 就近吸附 11–36 层级 |
| 间距 → 8px 栅格变量 | 4,046 | padding / margin / gap |
| 圆角 → 变量 | 676 | 就近平滑，≥40px 收敛为 pill |
| 阴影 → 变量 | 181 | 按模糊半径归档 sm/md/lg，焦点环单列 |
| z-index → 分层变量 | 87 | 按数值就近归档 |
| 响应式断点归并 | 108 组 | 媒体查询/容器查询统一到 1439 / 1023 / 767（max）与 768 / 1024 / 1440（min） |
| 新增应用强调色变量 | 494 | 品牌/强调色保留色值，仅变量化 |
| alpha 叠加 RGB 伴生变量 | 94 | `rgba(var(--<app>-x-rgb), .n)`，避免透明度色再次硬编码 |
| 文字色压暗（AA） | 37 处字面量 + 44 处应用色变量 | 保持色相，仅降低明度至 ≥4.5:1 |

每个应用追加一段 **布局归一化层**（统一驱动自 shared tokens）：

- 页面容器：`max-width: var(--fl-content-max)`、居中、统一 `padding`（桌面 24px / 平板 16px / 移动 16px + 安全区）。
- 页头：页头与页脚按钮区 wrap、间距 `--fl-space-4`；移动端纵向堆叠。
- 工具栏：`flex` + wrap，移动端纵向拉伸。
- 表格：`-table-wrap` 强制 `max-width:100%; overflow-x:auto`，表格 `width:100%; border-collapse: collapse`，页面不横向溢出。
- 表单：输入/选择/文本域统一 16px 字号、44px 最小高度、统一圆角与焦点环（全局基线 + 应用归一化双层保障）。
- 弹窗：`max-height: calc(100dvh - 56px)`（含 `100vh` 回退）、统一圆角；移动端贴底全宽、底部让出安全区。
- 分页 / 空态：统一对齐、间距、字号与弱化文字色。
- 深色页头：标题/正文反白、弱化信息使用 `--fl-color-text-inverse-muted`、模式徽标按底色区分深/浅文字，修复改造前「白字压浅底」的对比度缺陷。

## 4. 手册硬指标达成

| 指标 | 实现 | 实测（Playwright，1440×900 / 390×844 / 900×800） |
| --- | --- | --- |
| 触控目标 ≥44px | `base.css` 对 button / `[role=button]` / input / select / textarea 强制 `min-height: var(--fl-touch-target)`；分页、图标按钮额外 `min-width:44px` | 7 个页面状态：`smallTargets = 0`（工作台 3、管理端 8、hcm 23、crm 43、fin 58、hcm-mobile 23、crm-tablet 43 个可交互元素全量检查） |
| 输入框字号 ≥16px | `input/select/textarea { font-size: var(--fl-font-input) !important }` + 应用表单归一化 | 7 个页面状态：`smallInputs = 0` |
| 移动端安全区 | `--fl-safe-*` + `viewport-fit=cover` + 页头/弹窗/分页/侧栏 padding 叠加安全区 | 18 个 `index.html` 全部更新；弹窗底部与侧栏上下内边距使用 `env()` |
| 100vh / dvh | 外壳、侧栏、弹窗、登录页等统一 `100vh` 后紧跟 `100dvh` | 6 个页面状态均检测到 `100dvh` 生效 |
| 返回栈与滚动位置恢复 | vue-router `scrollBehavior`：后退/前进恢复保存位置、新页面回顶、仅 `?tab=` 变化不跳动；`scroll.js` 提供容器级保存/恢复 | 工作台：滚动 900px（实际 200px 上限）→ 跳转应用中心回到 0 → 返回恢复至 200 |
| 文字对比度 WCAG AA | 品牌主色 `#0068B3` 承载白字 5.78:1；深色导航 `#002D82` 承载白字 12.37:1；亮青 `#00C3D9` 仅用于装饰/深色底图表，不承载白字；弱化文字统一 `#5a6b7a`，深色底弱化文字 `#dceaf7`（对品牌蓝 4.72:1） | 工作台 / 管理端 / 登录页 / hcm / crm / fin / tms / pos / hcm-mobile 九态：AA 失败项 **0**（自动遍历文本节点；登录页按渐变几何取采样点计算） |
| 桌面端侧栏可折叠 | 13 个带侧栏微应用接入 `useSidebar`，折叠为 44px 轨道，`localStorage` 记忆 | crm：228px → 44px，栅格 228px+1212 → 44px+1396，刷新后保持折叠，`aria-label` 切换为「展开侧栏」 |
| 表格不横向溢出 | 表格容器 `overflow-x:auto`，页面 `scrollWidth = innerWidth` | 7 个页面状态：`overflowX = 0` |

## 5. 前后对比

截图目录：`docs/screenshots/frontend-design/{before,brand-before,after}`（1440×900，另附 390×844 移动端与折叠态）。`before` 为改造前基线，`brand-before` 为青绿品牌态，`after` 为当前最新状态（蓝色品牌）。

| 页面 | 改造前 | 改造后 | 主要变化 |
| --- | --- | --- | --- |
| 工作台首页 | [before/02-workbench.png](./screenshots/frontend-design/before/02-workbench.png) | [after/02-workbench.png](./screenshots/frontend-design/after/02-workbench.png) | 页面容器统一 1440/24px；卡片圆角、间距、字号层级统一；KPI 栅格按 4→5 列自适应；顶栏副标题对比度提升 |
| 管理端概览 | [before/04-admin-dashboard.png](./screenshots/frontend-design/before/04-admin-dashboard.png) | [after/04-admin-dashboard.png](./screenshots/frontend-design/after/04-admin-dashboard.png) | 页面容器与卡片间距统一；白底 ghost 按钮由「白字白底」修复为中性色；导航与表格样式统一 |
| 管理端套件目录 | [before/05-admin-suites.png](./screenshots/frontend-design/before/05-admin-suites.png) | [after/05-admin-suites.png](./screenshots/frontend-design/after/05-admin-suites.png) | 表格容器滚动、筛选表单 16px/44px、状态徽标统一 |
| 人力·组织人事 | [before/06-hcm.png](./screenshots/frontend-design/before/06-hcm.png) | [after/06-hcm.png](./screenshots/frontend-design/after/06-hcm.png) | 页头反白与弱化色统一；表格行高与触控目标提升；搜索框 16px |
| 客户·客户 360 | [before/07-crm.png](./screenshots/frontend-design/before/07-crm.png) | [after/07-crm.png](./screenshots/frontend-design/after/07-crm.png) | 侧栏新增折叠开关；深色页头文字对比度修复；强调色铜色压暗至 AA；表格容器滚动 |
| 财务·会计科目 | [before/08-fin.png](./screenshots/frontend-design/before/08-fin.png) | [after/08-fin.png](./screenshots/frontend-design/after/08-fin.png) | 深色页头与标签页统一；表单 16px/44px；卡片与表格间距统一 |
| 移动端（人力） | [before/09-hcm-mobile.png](./screenshots/frontend-design/before/09-hcm-mobile.png) | [after/09-hcm-mobile.png](./screenshots/frontend-design/after/09-hcm-mobile.png) | 单列堆叠、安全区内边距、可横向滚动的页签、触控目标 ≥44px |
| 侧栏折叠态 | — | [after/10-crm-sidebar-collapsed.png](./screenshots/frontend-design/after/10-crm-sidebar-collapsed.png) | 折叠为 44px 轨道，内容区扩展 |

> 说明：前后截图为同一套 mock 数据、同一视口、同一登录路径（工作台 `?mock=1` 登录 → 选租户 → 首页；微应用为独立 harness 挂载）。截图仅用于布局与样式对比，不涉及业务数据变化。

## 5.1 品牌色更新（LOGO 定稿取色）

第 2 轮改造按 LOGO 定稿主色替换原青绿方案，仅调整品牌族与引用点，状态色（成功/警告/危险/信息）保持原值。

### 5.1.1 取色与用途

| 变量 | 色值 | 用途 | 白字对比度 |
| --- | --- | --- | --- |
| `--fl-color-brand` | `#0068B3` | 主按钮、链接、选中态、焦点环、浅色底图表主色 | 5.78:1（AA 正文） |
| `--fl-color-brand-strong` | `#005A9E` | hover 态、次级强调 | 7.10:1 |
| `--fl-color-brand-deep` | `#004A85` | active/pressed 态 | 9.06:1 |
| `--fl-color-brand-navy` | `#002D82` | 深色导航、页头、标题底色 | 12.37:1 |
| `--fl-color-brand-accent` | `#00C3D9` | 装饰、渐变末端、深色底图表主色（不承载白字） | 对 navy 5.78:1 / 对白底 2.14:1（仅装饰） |
| `--fl-gradient-brand` | `#002D82 → #0068B3 → #00C3D9`（100deg） | 登录页品牌区等大面积品牌面 | 文字集中在深蓝端，实测最低 5.01:1 |
| `--fl-color-brand-soft` / `-line` | `#E6F2FB` / `#B3D4EF` | 选中底纹、浅色分隔 | 品牌蓝字对 soft 5.08:1 |

取色来源：用户提供的 LOGO 定稿主色及 hover/active/深色/亮青四档，未做二次调色；仅把渐变角度设为 100deg，使亮青落在无文字的一侧。

### 5.1.2 引用点更新

| 范围 | 数量 | 内容 |
| --- | --- | --- |
| 共享 tokens | 23 项 | 品牌族 7 项、渐变 2 项、link/focus 2 项、RGB 三元组 12 项 |
| 应用级强调色 token | 112 个 | 18 个产物内青绿系 `--<app>-*` 强调色按明度映射到蓝色阶（`#EAF4FE`→`#00206B`），保持原有明暗关系与语义 |
| 图表与 SVG 主色 | 4 个文件 | BI 图表/迷你图/调色板 21 处（`#4ee1c1`→`#00c3d9`）、TMS 路线图与温度曲线 6 处（→`#0068B3`/`#002D82`）、工作台用量条 4 处 |
| 焦点环 | 共享 + 12 个应用 | 浅色底用品牌蓝（对白 5.78:1）；深色侧栏/页头内改用亮青（对 navy 5.78:1），满足 1.4.11 非文本对比 ≥3:1 |
| 状态色 | 0 项变更 | success `#0A7164`、warning、danger、info 及各自 soft/line 保持原值 |

### 5.1.3 前后对比

| 页面 | 青绿品牌态 | 蓝色品牌态 | 变化 |
| --- | --- | --- | --- |
| 登录页 | [brand-before/00-login.png](./screenshots/frontend-design/brand-before/00-login.png) | [after/00-login.png](./screenshots/frontend-design/after/00-login.png) | 品牌渐变改为深蓝→品牌蓝→亮青，主按钮/链接转蓝；弱化文字提亮至 AA |
| 工作台首页 | [brand-before/02-workbench.png](./screenshots/frontend-design/brand-before/02-workbench.png) | [after/02-workbench.png](./screenshots/frontend-design/after/02-workbench.png) | 页头、搜索按钮、页签选中态、链接转品牌蓝 |
| 管理端概览 | [brand-before/04-admin-dashboard.png](./screenshots/frontend-design/brand-before/04-admin-dashboard.png) | [after/04-admin-dashboard.png](./screenshots/frontend-design/after/04-admin-dashboard.png) | 侧栏与图表主色转蓝，状态徽标不变 |
| 人力·组织人事 | [brand-before/06-hcm.png](./screenshots/frontend-design/brand-before/06-hcm.png) | [after/06-hcm.png](./screenshots/frontend-design/after/06-hcm.png) | 深色页头由墨青转深蓝，页头弱化文字提亮至 4.72:1 |
| 客户·客户 360 | [brand-before/07-crm.png](./screenshots/frontend-design/brand-before/07-crm.png) | [after/07-crm.png](./screenshots/frontend-design/after/07-crm.png) | 侧栏选中态、主按钮转蓝，铜色业务强调色保留 |
| 财务·会计科目 | [brand-before/08-fin.png](./screenshots/frontend-design/brand-before/08-fin.png) | [after/08-fin.png](./screenshots/frontend-design/after/08-fin.png) | 页签、链接、表单焦点环转蓝 |

## 6. 验证结果

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 依赖安装 | `npm install` | 成功（237 packages） |
| 构建 | `npm run build` | **19 / 19 产物构建成功**（工作台 + 管理端 + 17 微应用），品牌色替换后复跑仍全绿 |
| 单元测试 | 逐 workspace `npm test` | **18 / 18 包通过，200 个测试文件、1,163 条用例全部通过**（`expense-app` 无测试脚本）；品牌色替换后复跑同样全绿 |
| 运行时检查 | Playwright 脚本 | 7 个页面状态：横向溢出 0、触控目标不足 0、输入字号不足 0；9 个页面状态 AA 失败 0（含登录页渐变采样） |
| 交互验证 | Playwright 脚本 | 侧栏折叠/持久化、返回栈滚动恢复均通过 |

构建日志与检查脚本为一次性验证产物，未入库；关键量化结果已记录于本文。

## 7. 未覆盖项及原因

| 未覆盖项 | 原因 | 影响与后续 |
| --- | --- | --- |
| 微应用内部页签级「返回栈」 | 页签是组件内状态（如 `activeTab`），改造成 history 条目需变更路由契约，违反「不改路由」约束 | 工作台路由级返回栈与滚动恢复已覆盖；如后续允许调整路由，可在 `scroll.js` 基础上扩展 `pushState` |
| 图表/画布配色（bi / ai 等） | 图表颜色由 JS 配置与 SVG 属性生成，属业务渲染逻辑，不在 CSS 变量范围 | 已保留原配色；后续可在图表配置层引入同一套 tokens |
| 全量二级页面截图 | 任务要求关键页面（工作台、管理端、3 个业务应用）前后对比 | 已覆盖工作台登录/选租户/首页/应用中心、管理端概览/套件目录、人力/客户/财务 + 移动端 |
| 渐变背景文字的精确测量 | 自动脚本按渐变最差色标近似计算；真实像素需逐点采样 | 关键深色页头已逐一修正并人工核验截图；脚本结果偏保守（宁可误报） |
| `expense-app` 截图基线 | 该产物为内联样式 ESM 微应用，无独立 `index.html` 与测试脚本 | 样式已全量变量化并接入设计系统；通过与工作台同一套 harness 逻辑可复现渲染 |
| 极窄屏表格卡片化 | 卡片化会改变信息结构与操作路径 | 采用容器横向滚动保证「不横向溢出」，不改变列语义 |
| 侧栏折叠的旧内核兼容 | 折叠栅格依赖 `:has()`（Chrome/Edge 105+、Safari 15.4+） | 旧内核下折叠按钮不生效但不影响功能；企业环境基线满足 |

## 8. 风险与回滚

- 风险：字号层级与间距吸附会带来 ±1–4px 的视觉微调；输入框统一 16px、按钮统一 ≥44px 会提高信息密度较低页面的行高。以上均为手册要求项。
- 品牌色：主色由青绿 `#0A7164` 改为 LOGO 定稿蓝 `#0068B3`，亮青 `#00C3D9` 仅作装饰；状态色未变，若业务方认为「成功」绿色与品牌蓝不协调，需另行确认后调整。
- 风险：深色导航由墨青 `#0D2B45` 转为高饱和深蓝 `#002D82`，视觉对比更强，属 LOGO 定稿要求。
- 回滚：全部改动集中在 `frontend/**` 的样式、`App.vue` 侧栏开关、两个 `router.js` 的 `scrollBehavior`、`index.html` 的 viewport 与 `frontend/shared/design`，可按目录回退，不涉及接口、数据库与后端制品。
