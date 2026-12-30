# 丰麟云枢·平台中台 UI/UX 设计说明

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-PLAT-05 |
| 版本 | V1.0.0 |
| 日期 | 2026-12-22 |
| 基线 | fenglin-cloud-tech main `3bc3683` |
| 适用范围 | 管理端（`frontend/admin`，端口 5174）、统一工作台（`frontend/workbench`，端口 5173） |
| 依据 | 仅以仓库内真实前端代码为准；未在代码中出现的页面/交互不写入正文；mock 数据一律显式标注「演示数据」 |

## 目录

- [1. 设计原则与信息架构](#1-设计原则与信息架构)：[1.1 双端分离](#11-双端分离)｜[1.2 路由与导航](#12-路由与导航结构)｜[1.3 权限驱动菜单](#13-权限驱动菜单)｜[1.4 状态与空态](#14-状态空态与错误态)｜[1.5 mock 启用边界](#15-演示数据mock的启用边界)
- [2. 管理端页面设计](#2-管理端页面设计)：[登录/MFA](#21-登录与-mfa-挑战login)｜[概览](#22-平台运营概览dashboard)｜[套件工厂](#23-套件工厂ecosystemsuite-factory)｜[套件目录](#24-套件目录与单元矩阵suites)｜[开通向导](#25-租户开通向导tenantsprovision)｜[租户套件](#26-租户套件管理tenant-suites)｜[成员角色](#27-租户成员与角色tenantsmembers)｜[连接器](#28-连接器控制台ecosystemconnectors)｜[计费](#29-订阅计费控制台billing)｜[审计](#210-审计控制台consoleaudit)｜[安全](#211-安全控制台consolesecurity)｜[用户](#212-用户控制台consoleusers)
- [3. 工作台页面设计](#3-工作台页面设计)：[登录/激活](#31-登录与激活)｜[租户选择](#32-租户选择tenants)｜[首页](#33-工作台首页workbench)｜[应用中心](#34-应用中心workbenchapps)｜[待办中心](#35-待办中心workbenchtodos)｜[消息中心](#36-消息中心workbenchmessages)｜[全局搜索与四层 ACL](#37-全局搜索与四层-aclworkbenchsearch)｜[自助账单](#38-自助账单workbenchbilling)｜[行业应用承载页](#39-行业应用承载页apps)
- [4. 交互规范](#4-交互规范)｜[5. 可访问性与响应式](#5-可访问性与响应式)｜[6. 设计缺口与建议](#6-设计缺口与建议)｜[变更记录](#变更记录)

---

## 1. 设计原则与信息架构

### 1.1 双端分离

平台中台按「运营管理端」与「统一工作台」两个独立部署单元交付，不共享路由表、不共享会话存储，仅顶栏提供互跳链接。

| 维度 | 管理端 `frontend/admin` | 工作台 `frontend/workbench` |
| --- | --- | --- |
| 开发端口 / 代理 | 5174，`/api` → `localhost:8090`（管理端网关） | 5173，`/api` → `localhost:8080`（用户端网关） |
| 会话存储键 | `fl.admin.session`（sessionStorage） | `fl.workbench.session`（sessionStorage） |
| 会话内容 | `token`、`user` | `token`、`user`、`tenants`、`tenantId`、`tenantName`、`roles`、`permissions` |
| 外壳组件 | `AdminShell.vue`：顶栏 + 横向导航（`aria-label="管理端导航"`） | `AppShell.vue`：品牌 + 全局搜索 + 租户切换 + 导航（`aria-label="工作台导航"`） |
| 互跳 | 顶栏「用户端」→ `VITE_WORKBENCH_URL`（缺省 5173） | 「前往管理端」→ `VITE_ADMIN_URL`（缺省 5174） |

设计意图（代码注释）：管理端网关暴露 `/api/admin`，用户端网关不暴露；管理端为独立部署单元，工作台不承载平台级写操作。

### 1.2 路由与导航结构

管理端真实路由（`frontend/admin/src/router.js`）：

| 路由（路由名） | 视图 | 导航 |
| --- | --- | --- |
| `/login`（login） | AdminLoginView | 否，`meta.public` |
| `/dashboard`（dashboard） | AdminDashboardView | 是「平台概览」 |
| `/console/users`、`/console/security`、`/console/audit`（console-users/security/audit） | UsersConsoleView、SecurityConsoleView、AuditConsoleView | 否，由概览页入口卡动态进入 |
| `/suites`（suite-catalog） | SuiteCatalogView | 是「行业套件目录」 |
| `/tenants/provision`（suite-provisioning） | SuiteProvisioningView | 是「租户开通向导」 |
| `/tenant-suites`（tenant-suites） | TenantSuitesView | 是「租户套件管理」 |
| `/tenants/members`（tenant-members） | TenantMembersView | 是「租户成员与角色」 |
| `/ecosystem/suite-factory`（suite-factory） | SuiteFactoryView | 是「套件工厂」 |
| `/ecosystem/connectors`（connector-console） | ConnectorConsoleView | 是「连接器控制台」 |
| `/billing` → 重定向 `/billing/plans` | BillingPlansView | 是「套餐与版本」 |
| `/billing/subscriptions`、`/billing/usage`、`/billing/bills`、`/billing/invoices`、`/billing/provisioning` | 5 个计费视图 | 是（订阅管理/用量与配额/账单与收款/发票/开通审批队列） |

三员控制台刻意不入导航：路由注释写明「三个路由各自对应独立角色，服务端再做权限点校验」，入口由 `/api/admin/console/entry` 返回的 `entries` 动态渲染，形成显式的职责分离入口。

```mermaid
graph TD
  A[/login 管理端登录] --> B[/dashboard 平台运营概览]
  B --> C[/console/users 用户与授权]
  B --> D[/console/security 密钥与策略]
  B --> E[/console/audit 审计查询]
  B --> F[/suites 行业套件目录]
  B --> G[/tenants/provision 租户开通向导]
  B --> H[/tenant-suites 租户套件管理]
  B --> I[/tenants/members 租户成员与角色]
  B --> J[/ecosystem/suite-factory 套件工厂]
  B --> K[/ecosystem/connectors 连接器控制台]
  B --> L[/billing/plans 套餐与版本]
  L --> M[/billing/subscriptions 订阅管理]
  L --> N[/billing/usage 用量与配额]
  L --> O[/billing/bills 账单与收款]
  O --> P[/billing/invoices 发票]
  L --> Q[/billing/provisioning 开通审批队列]
```

工作台真实路由（`frontend/workbench/src/router.js`）：`/login`、`/activate`（`meta.public`）、`/tenants`、`/workbench`、`/workbench/{search,todos,messages,apps,billing}`、`/apps/{expense,hcm,fin,eam,grc,pay,oac,scm,crm,pm,bi,ai,mom,edu,tms,cln,pos}`（18 个）、`/:pathMatch(.*)*`（NotFoundView 死链兜底）。除公开页外均带 `meta.requiresTenant`。

### 1.3 权限驱动菜单

- **管理端**：导航为静态常量（`AdminShell.vue` 的 `links`），前端不做角色裁剪；角色差异体现在概览页 `entries` 与服务端校验。`SuiteProvisioningView` 把 `FL100403` 映射为「当前账号无 `admin.tenant.write` 权限」，说明写权限点按 `admin.*` 命名。
- **工作台**三处真实裁剪：① `AppShell.vue` 中「订阅与用量」仅 `hasPermission('billing:read')` 时出现；② `router.js` 守卫对 `billing` 路由做同权限校验并重定向 `/workbench`；③ `TodoDrawer.vue` 无 `workbench:todo:approve` 时不渲染「通过/驳回」，改为「仅可查看待办详情」，避免点了才 403。
- **权益驱动入口**：`/apps/*` 深链守卫比对 `entitlements.units`，单元未安装则重定向 `/workbench/apps?blocked=…`，不装载可操作界面。

```mermaid
flowchart TD
  A[访问工作台路由] --> B{meta.public?}
  B -->|是| C[放行, 已登录则回工作台]
  B -->|否| D{有 token?}
  D -->|否| E[跳 /login 并记住 redirect]
  D -->|是| F{requiresTenant 且未选租户?}
  F -->|是| G[跳 /tenants 并写 fl.redirect]
  F -->|否| H{billing 页且无 billing:read?}
  H -->|是| I[回 /workbench]
  H -->|否| J{/apps/ 且单元未安装?}
  J -->|是| K[回应用中心并提示已拦截]
  J -->|否| L[渲染页面]
```

### 1.4 状态、空态与错误态

工作台统一使用 `StatusState.vue`（`loading` / `error` / `empty`）：容器 `role="status"`；加载态为 `aria-hidden` 的 `spinner` + 「正在加载…」；错误态给标题、描述与「重新加载」按钮（`emit('retry')`）；空态给「暂无数据」+ 描述 + 默认插槽 `action`（如「清空筛选」「查看全部消息」）。

管理端无 `StatusState` 组件，各页自实现：`<div v-if="loading" class="card muted">正在加载…</div>`、`.error` 行、表格内 `<td colspan="N" class="muted">暂无…</td>`、`notice-box` / `alert danger`（计费域）。这是两端目前最明显的一致性差异（见 §6）。

### 1.5 演示数据（mock）的启用边界

两端共用同一开关语义（`isMockEnabled()`）：构建变量 `VITE_USE_MOCK=1`；URL `?mock=1|true`（分别写入 `localStorage.fl.admin.mock` / `fl.workbench.mock`）；或本地标记已为 `'1'`。

结论与依据：`frontend/admin/src/mock/index.js` 注释明确「生产构建默认走真实网关（设计文档 05 T5-7 要求），因此不设置任何默认开启逻辑」；`frontend/workbench/src/mock/fixtures.js` 注释「仅在 mock 模式（VITE_USE_MOCK=1 或 ?mock=1）下装载，真实环境仍走网关接口」。mock 模块由 `api.js` 静态引入，仅当 `USING_MOCK` 为真时进入本地传输层，其余请求走 `fetch` 真实网关（故 mock 代码进包但不参与生产请求路径）；单元测试直接 import mock 模块（`*/mock/__tests__/*`），不依赖网络。开启 mock 时两端顶栏均渲染「演示数据」标记。**例外**：`api.auditExport` 直接 `fetch('/api/audit/export')`，无 mock 分支，演示环境该按钮不可用（见 §6）。

---

## 2. 管理端页面设计

### 2.1 登录与 MFA 挑战（/login）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 平台三员与运营；`/login`（`meta.public`） |
| 页面结构 | 单卡片：徽标「管理端 · 独立部署单元」→ 标题 → 说明「三员强制动态口令；三类控制台入口相互独立」→ 按 `stage` 切换的表单 → 错误行 → 主按钮 → 交付说明 → 「← 返回用户端工作台」 |
| 关键交互 | 四阶段状态机 `credentials → mfa / enroll → password`：账号密码登录；`passwordChangeRequired` 转改密；`mfaRequired && mfaEnrollmentRequired` 时 enroll 并展示 `secret` 与**一次性**恢复码；已绑定则输 6 位动态码；注释明确「动态口令通过后才可能要求改密，不得绕过 MFA」 |
| 接口 / 权限 | `POST /api/auth/login`、`/mfa/enroll`、`/mfa/activate`、`/mfa/verify`、`/password/change`；改密凭 `passwordChangeToken` |
| 异常 / 实现程度 | 错误行内提示；按钮 `:disabled="loading"` 且文案切「处理中…」；缺字段/口令过短 → `FL100400/FL100401`。已接真实接口；mock 仅实现 login（<6 位返回 401），MFA 链路不可演示 |

### 2.2 平台运营概览（/dashboard）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 平台运营、系统管理员；`/dashboard`（自绘顶栏，不使用 AdminShell） |
| 页面结构 | 三统计卡（租户数/审计事件/失败事件）→「行业套件」入口卡 →「三员控制台入口」卡（显示当前角色、按 `entries` 渲染）→ 租户清单表 → 审计检索与导出卡 |
| 关键交互 | 5 项筛选（关键字/动作/结果/起止 ISO 时间）→「检索」；「导出 CSV」用 Blob 下载 `audit-export-*.csv`；无三员入口时提示「请由系统管理员授予对应角色」 |
| 接口 / 权限 | `GET /api/admin/tenants`、`/api/audit/{search,summary,export}`、`/api/admin/console/entry`；`entries` 由服务端按角色返回 |
| 异常 / 实现程度 | `.error` 行；空态「暂无数据」「暂无审计事件」；`consoleEntry` 失败降级为 `{entries:[],roles:[]}`。已完成；CSV 导出在 mock 下不可用 |

### 2.3 套件工厂（/ecosystem/suite-factory）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 平台架构组、安全组、产品规划与商务；`/ecosystem/suite-factory` |
| 页面结构 | 4 统计卡（制品/待评审·评审中/已发布版本/市场条目）→ `role="tablist"` 四页签：制品库、导入与校验、评审与发布、市场目录 |
| 关键交互 | ① 制品库：筛选 → 选中 → 输版本 → 重新校验/沙箱试装/导出（导出产物可下载 `.flsuite`）。② 导入：前端校验 `.flsuite` 名称与 ≤200MB、Web Crypto 算 sha256 → 登记 upload → 直传二进制 → 建导入任务 → 1.2s 轮询六段阶段（FORMAT→SIGNATURE→SCHEMA→DEPENDENCY→CONFLICT→SANDBOX）+ 进度条。③ 评审：三阶段 chip（TECH→SECURITY→BUSINESS，带「已通过」与建议阶段）+ 阶段清单勾选 + 决议（通过/退回补件/驳回）+ 意见；商务评审通过自动回填 `reviewId` → 发布；另侧「弃用/召回」表单（原因必填、替代版本、强制召回）。④ 市场目录：只读九列表。**上传/导入/校验/试运行/发布/弃用/导出全链路均在页面内可操作** |
| 接口 / 权限 | `/api/admin/suite-bundles`（列表、`/uploads`、`/imports`、`/{suiteCode}/versions/{v}/{validate,dry-run,publish,deprecate,export}`、`/exports/{id}/download`）、`/api/admin/suite-market/entries`、`/entries/{id}/reviews`；代码未见显式权限码，`FL130107` 文案为「评审权限不足或阶段越权」 |
| 异常 / 实现程度 | 校验报告逐条展示 `code + path + message` 并附 `errorHint(code)`；空态「暂无套件制品，请先导入 .flsuite」「暂无市场条目…」「市场暂无条目」。已完成；评审通过记录存 `localStorage.fl.admin.suiteFactory.reviews`，页面标注「仅用于回填 reviewId，不作为服务端凭证」 |

### 2.4 套件目录与单元矩阵（/suites）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 售前、交付、平台运营；`/suites` |
| 页面结构 | 3 统计卡（套件总数/已发布/平台单元目录）→ 筛选（关键字/行业编码/状态）→ 左套件卡列表 + 右详情：头部（编码·行业·版本·最低平台版本·checksum·发布时间·内容评审）与「开通到租户」「已安装实例」→ 覆盖度四宫格 + 进度条（`role="img"` 带 `aria-label`）→ 业务域 chips → 资源计数网格 → **包含单元矩阵**（单元/业务域/应用 ID 与入口/必选·可选）→ 最低开通组合 → 可选加购建议 → 依赖与集成 → KPI 模板表 → 能力缺口（P0 标红）→ 角色模板 chips → 预置主数据与示例单据双栏 |
| 关键交互 | 左列表点选切详情（同项二次点击不重复请求）；「开通到租户」带 `?suite=<code>` 跳向导；「已安装实例」跳 `/tenant-suites` |
| 接口 / 权限 | `GET /api/admin/suites`（列表按契约不返回清单数组）、`GET /api/admin/suites/{suiteCode}`；服务端按 `admin.suite.*` 校验，本页只读 |
| 异常 / 实现程度 | 加载「正在加载套件目录…」；空结果「没有匹配的套件。」；`FL110501`「套件不存在或未发布」。已完成；覆盖度分母取 `PLATFORM_UNIT_TOTAL`（当前 66），计数由 `suite/coverage.js` 纯函数计算 |

### 2.5 租户开通向导（/tenants/provision）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 交付实施、平台运营；`/tenants/provision`（可带 `?suite=` 预选） |
| 页面结构 | 5 步步骤条（`ol.wizard-steps`，当前 `active`、已过 `done`）→ 步骤卡 → 「上一步/下一步」 |
| 关键交互 | ①多选已发布套件；②必选单元不可取消，可选单元仅形成「开通计划」（页面写明 04 §2.1.1 未定义单元字段，本步不改请求体）；③预置数据预览 + `sampleData` 与 `confirmSampleData` 二级确认 + 时区/币种/语言/隔离等级；④企业信息与管理员 + 开通摘要 + 提交；⑤**进度步骤条**：1.2s 轮询，步骤表含中文状态（待执行/执行中/已完成/失败/已跳过）、尝试次数、起止时间与错误，失败可「重试失败步骤」，成功后展示租户管理员激活链接（可复制）并跳「查看租户套件」 |
| 接口 / 权限 | `GET /api/admin/suites[/{code}]`、`POST /api/admin/tenants`（需 `Idempotency-Key`，返回 202 + provisioningId）、`GET .../provisioning`、`POST .../provisioning/retry`、`GET .../admin-account`；写操作需 `admin.tenant.*` |
| 异常 / 实现程度 | 表单错误聚合列表（8 类校验）；错误码 `FL110601/FL110207/FL110206/FL110501/FL110203/FL100403` 各有中文建议；步骤未建时显示「正在创建开通实例…」。已完成，`onBeforeUnmount` 清定时器；mock 以 420ms/步推进属演示数据 |

```mermaid
sequenceDiagram
  participant U as 交付人员
  participant W as 开通向导
  participant G as 管理端网关(8090)
  participant O as 开通编排
  U->>W: 选套件/单元/预置数据/企业信息
  W->>W: validateProvisionForm + buildProvisionRequest
  W->>G: POST /api/admin/tenants (Idempotency-Key)
  G->>O: 创建租户与编排实例
  G-->>W: 202 tenantId + provisioningId + estimatedSteps
  loop 每 1200ms
    W->>G: GET /api/admin/tenants/{tenantId}/provisioning
    G-->>W: status + steps[]
  end
  alt SUCCEEDED
    W->>G: GET .../admin-account
    G-->>W: 一次性激活链接
  else PROVISION_FAILED
    U->>W: 重试失败步骤
    W->>G: POST .../provisioning/retry
  end
```

### 2.6 租户套件管理（/tenant-suites）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 平台运营、交付；`/tenant-suites`（可带 `?tenant=`） |
| 页面结构 | 租户选择卡（状态/隔离等级/席位）→ 已安装套件表（套件名与 installId、版本、状态、模式、当前步骤、开始时间、行内操作）→ 可展开步骤明细（步骤表 + 结果汇总：单元/应用入口/角色 chips）→ 4 类模态框（安装/升级/重新安装/卸载） |
| 关键交互 | 操作按状态启用：`INSTALLED` 可升级；`FAILED` 可重试；`INSTALLED|FAILED` 可卸载；`UNINSTALLED|CANCELLED|FAILED` 可重新安装。存在执行中实例时 1.2s 静默轮询并提示「N 个实例执行中」。**卸载二次确认**：先列 5 条影响（入口停用、权益撤销、角色停用、计费、数据保留 90 天），必须勾选确认语后按钮才可用 |
| 接口 / 权限 | `GET /api/admin/tenants`、`/api/admin/suites`、`GET/POST .../suite-installations`、`GET/DELETE .../{installId}`、`POST .../{retry,upgrade}`；服务端按安装/卸载权限点校验 |
| 异常 / 实现程度 | 空态引导「该租户尚未安装行业套件；可在租户开通向导新建租户，或点击右上角『安装套件』」；错误映射 `FL110203/FL110601/FL110206/FL110501/FL110401`；`notice-box ok` 正向反馈。已完成 |

### 2.7 租户成员与角色（/tenants/members）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 平台运营、租户管理员代维；`/tenants/members` |
| 页面结构 | 租户选择卡（当前租户、套餐、成员数、套件角色数）→ 成员表（账号/姓名/状态/角色胶囊/操作）→ 授权编辑器（角色复选框 + 「追加角色编码」输入 + 当前选择回显 + 保存） |
| 关键交互 | 「授权角色」进入编辑器；候选角色 = 已持角色 ∪ 租户角色模板 ∪ 兜底 `TENANT_ADMIN/EMPLOYEE/FINANCE_MANAGER/HR_MANAGER`；保存后提示「旧令牌已失效、N 个权限点生效」并刷新 |
| 接口 / 权限 | `GET /api/admin/tenants`、`GET /api/admin/console/tenants/{tenantId}/members`、`POST .../members/{userId}/roles`；页面提示「平台控制台角色不允许授予租户成员」 |
| 异常 / 实现程度 | 「该租户暂无成员」「正在加载租户成员…」；错误统一 `[code] message`。已完成（真实 IAM 接口） |

### 2.8 连接器控制台（/ecosystem/connectors）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 集成实施、平台运维；`/ecosystem/connectors` |
| 页面结构 | 页头计数「N 实例 / N 目录」→ 六页签：连接器目录、实例与认证、字段映射、同步任务、Webhook 与死信、冲突裁决 |
| 关键交互 | 目录：按行业域/协议/方向筛选，详情给对象（主键、水位字段、字段数）。实例：先在顶部选租户（`X-FL-Active-Tenant`，仅 `PLATFORM_ADMIN` 生效）；新建时按目录首对象字段自动生成同名直连映射（契约 mappings 必填）；连通性探测返回 `ok/latencyMs/checks[]`；凭据轮换带 `overlapMinutes` 双活；可停用实例。映射：读取/校验/样本预览（≤10 条、服务端脱敏）/保存，规则含 source/target/transforms/required/pii/onError。同步：建任务（间隔或 Cron、回看窗口、分页、冲突与删除策略、环回抑制）+ 执行记录 + 手动执行/暂停。Webhook：创建后密钥仅显示一次；投递可重放；死信可重放/丢弃（丢弃必须填原因）。冲突裁决：仅 `MANUAL` 策略产生，「保留本地 / 采用对端」 |
| 接口 / 权限 | `/api/admin/connectors/{catalog,instances,test-connection,credentials/rotate,mappings,sync-jobs,webhooks,webhook-deliveries,dead-letters}`；冲突走 `/api/internal/integration/conflicts[/{id}/resolve]` |
| 异常 / 实现程度 | 每页签独立空态（「目录为空」「暂无实例，请先新建」「暂无同步任务」「没有待处理死信」「没有待裁决冲突」）；未选实例时提示先选择；映射 404 转「该对象尚无生效映射，可新建后保存」。已完成；冲突页显式告警「P7 仅暴露内部端点（mTLS + 服务账号），网关默认拒绝 `/api/internal/**`，需运维 BFF 转发，本地可 `?mock=1` 演示」 |

### 2.9 订阅计费控制台（/billing/*）

统一外壳 `AdminShell`；除套餐页外均带 `TenantBar`（租户下拉 + 状态/套餐/席位/隔离等级 + 刷新）。金额一律为字符串金额（`billing/format.js`）。

| 页面（路由） | 结构与关键交互 | 主要接口 | 实现程度 |
| --- | --- | --- | --- |
| 套餐与版本 `/billing/plans` | 套餐表（名称/版本类型/最新版本/状态/说明）→ 版本卡（周期、基础价、席位区间、生效期、checksum、配额条、计量项表含「做实/留桩」、单元 chips 实心=包含、虚线=可加购）→ 折叠区「新建套餐头」「创建版本草稿」（计量项与单元行可增删）→ `DRAFT` 版本「发布版本」需确认 | `GET/POST /api/admin/billing/plans`、`/plans/{code}`、`/versions`、`/versions/{v}/publish` | 已完成 |
| 订阅管理 `/billing/subscriptions` | 状态横幅（按 TRIAL/PAST_DUE/SUSPENDED/CANCELLED/EXPIRED 差异化文案）→ 订阅概览 KV + 套餐限额与单元 → 六态 `ol.flow`（当前 `current`、已过 `passed`）→ 生命周期操作条（按 `subscriptionActions(status)` 矩阵显隐）→ 内联动作面板（套餐变更/席位/加购移除/停用原因必填/取消确认） | `GET .../tenants/{id}/subscription`、`POST /subscriptions`、`/{sid}/(activate|change|seats|items|renew|suspend|resume|cancel)` | 已完成；降级自动改 `NEXT_PERIOD` 并提示；席位变更回显「本期按整期计费，比例折算本期留桩」 |
| 用量与配额 `/billing/usage` | 4 统计卡（活跃席位/已订阅单元/超额项/账期）+ 使用率进度条 → 计量聚合表（执行策略、做实/留桩）→ 「席位口径」5 条规则 | `GET .../tenants/{id}/usage`、`/subscription` | 已完成；API/存储/事件推送标注「只采集展示不阻断」 |
| 账单与收款 `/billing/bills` | 4 统计卡 + 状态 chips + 账单表（出具/作废按状态与已收金额显隐）+ 分页 → 详情（金额条、账单行、收款记录、登记收款、订阅发票、开具发票面板） | `GET .../bills`、`/bills/{id}`、`/(issue|void)`、`/payments`、`/invoices` | 已完成；重复回单号提示 `FL120801` |
| 发票 `/billing/invoices` | 4 统计卡 + 状态 chips + 发票清单（10 列）+ 开具面板（票号/开具时间/电子文件引用）；`APPLIED` 可开具、非 `VOID` 可作废 | 聚合 `.../bills` 与 `/bills/{id}`，`/invoices/{id}/(issue|void)` | 已完成；空态引导回「账单与收款」登记申请 |
| 开通审批队列 `/billing/provisioning` | 4 统计卡（队列/开通中/失败待重试/已完成）+ 队列表（失败→进行中→完成排序）+ 选中租户步骤时间线（✓/!/…/· 标记） | `GET /api/admin/tenants`、`/tenants/{id}/provisioning`、`POST .../retry` | 已完成；页面标注「04 未定义独立审批接口，审批动作不在前端伪造」 |

**计费与开通联动**：向导第 5 步、账单侧「开通审批队列」、套件侧「租户套件管理」共用 `GET /api/admin/tenants/{tenantId}/provisioning`；`FL110601`（套餐未覆盖必选单元）在向导、队列、安装三处均有中文提示。

### 2.10 审计控制台（/console/audit）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 审计管理员 `SECURITY_AUDITOR`；`/console/audit`（页头胶囊标注角色） |
| 页面结构 | 「日终锚定」卡（锚定日期 + 「补采锚定」「校验全部锚定」+ 锚定表：作用域/区间/链尾哈希/算法/日期 + 校验结果列表）→「审计检索」卡（关键字/动作/结果 + 结果表：时间/操作人/动作/对象/结果/租户） |
| 关键交互 | 校验后按 `anchorMatched` 汇总「共校验 N 条全部通过」或「发现 N 条比对失败，请立即排查篡改风险」；补采回显生成条数 |
| 接口 / 权限 | `GET /api/admin/console/audit/anchors`、`/anchor/verify`、`POST /anchor/run`、`/api/admin/console/audit/search`；文案「仅审计管理员可访问，无任何业务写权限」 |
| 异常 / 实现程度 | 「暂无锚定记录」「暂无审计事件」，失败结果胶囊标红。已完成（只读 + 锚定运维） |

### 2.11 安全控制台（/console/security）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 安全管理员 `SECURITY_ADMIN`；`/console/security` |
| 页面结构 | 「安全策略」表（策略项、说明、行内输入、保存）→「KMS 密钥版本」表（KeyId/算法/状态/创建时间）+ 轮换原因 + 「轮换密钥」 |
| 关键交互 | 策略逐项保存（`reason` 固定「安全控制台调整」留痕）；轮换前确认「旧密钥保留为 RETIRED 仅用于解密历史密文」，成功回显新 `keyId` |
| 接口 / 权限 | `GET/PUT /api/admin/console/security/policies`、`GET .../keys`、`POST .../keys/rotate`；文案「仅安全管理员可访问，不可查询审计明细」 |
| 异常 / 实现程度 | 顶部 `error` 与 `notice`；无策略/密钥时表格自然为空（未写单独空态行）。已完成 |

### 2.12 用户控制台（/console/users）

| 项 | 说明 |
| --- | --- |
| 目标用户 / 路由 | 系统管理员 `SYSTEM_ADMIN`；`/console/users` |
| 页面结构 | 创建账号卡（账号/姓名/初始角色）→ 创建成功卡（激活令牌**仅显示一次**，24 小时内完成首次口令设置）→ 平台账号表（账号/姓名/角色/状态/操作：改角色、停用） |
| 关键交互 | 改角色用 `window.prompt` 逗号分隔输入；停用前 `confirm`「停用后其在线令牌立即失效」 |
| 接口 / 权限 | `GET/POST /api/admin/console/users`、`/users/{id}/roles`、`/users/{id}/disable`；文案「仅系统管理员可访问，不可查询审计数据」 |
| 异常 / 实现程度 | 「暂无平台账号」；`notice` 胶囊提示角色已更新。已完成，但角色编辑为原生 prompt（见 §6） |

---

## 3. 工作台页面设计

### 3.1 登录与激活

- **登录**（`/login`）：左侧品牌栏（三条价值主张 + 版本标识）、右侧表单（账号/密码/错误行/登录）。成功后 `applyLogin` 只写 token 与用户并**清空租户上下文**，跳 `/tenants`；带 `?redirect=` 时写入 `sessionStorage.fl.redirect`。
- **激活**（`/activate`，`meta.public`）：从 `?token=` 取一次性令牌，校验两次口令一致后提交，成功切「激活成功」态；令牌缺失时按钮禁用并提示。口令规则文案：「至少 12 位，含大写、小写、数字、特殊字符中至少 3 类，且不含账号名」。
- 现状：`ActivateView` 调用 `api.activate(token, password)`，但 `workbench/src/api.js` 未定义该方法、mock 也无路由 —— 提交会运行时抛错（见 §6）。

### 3.2 租户选择（/tenants）

卡片网格：租户名、`tenantId`、角色胶囊（`PLATFORM_ADMIN/TENANT_ADMIN/EMPLOYEE` 中文化）、「进入租户 →」。点击 `POST /api/auth/switch-tenant` → `applyTenant` 写入角色与权限点 → 按 `fl.redirect` 回跳（无则 `/workbench`）。空态「当前账号未加入任何租户，请联系租户管理员」；切换中卡片文案变「正在切换…」。

### 3.3 工作台首页（/workbench）

| 区块 | 内容 |
| --- | --- |
| 问候/副标题 | 按 `Asia/Shanghai` 取小时生成「凌晨好/上午好/中午好/下午好/晚上好」；副标题「租户 · 日期｜单一入口聚合全部已订阅产品」 |
| 三入口卡 | 待办（未读/待处理/费用审批·系统待办拆分）、消息（未读/审批·公告·安全计数）、应用（已订阅/可开通），整卡可点 |
| 行业 KPI | 由已安装单元推导（`kpisForUnits(units, 6)`），展示 `kpiCode`、名称、目标值、口径公式、维度与「驾驶舱 →」；页脚注明「04 契约未定义指标读数接口，本期展示模板口径与目标值」 |
| 快捷入口 / 最近动态 | 5 项快捷入口（「订阅与用量」按 `billing:read` 过滤）；动态取 `/api/workbench/activities?limit=5`，空态「暂无动态…」 |

降级：`refreshSummary` / `refreshEntitlements` 失败时显示 `notice-bar`（标签「降级」），保留快捷入口与费用应用，并提示可用 `?mock=1` 预览。

### 3.4 应用中心（/workbench/apps）

结构：工具条（搜索 + 「最近使用」chips）→ 已订阅应用网格 → 可开通应用网格。`StatusState` 三态；`AppTile` 三态按钮——`READY && SUBSCRIBED`「打开应用」，已订阅未就绪为禁用「即将上线」（`title` 说明「该应用由平台矩阵逐步上线」），未订阅为「订阅开通」。按 `entitlements.units` 裁剪并在标题说明隐藏数量；快照不可用（`null`）时不裁剪、不伪造单元。`?blocked=/apps/xxx` 时顶部「已拦截」提示条，可「知道了」清除。可开通区标题旁注明「订阅申请为 mock 演示，接入计费与开通流程后由租户管理员审批」（演示标注）。

### 3.5 待办中心（/workbench/todos）

统计条（待处理/已认领/已逾期/未读/按来源应用）→ 筛选工具条（类型、状态、优先级、关键词、重置）→ 列表（`TodoRow`：优先级色标、未读点、标题、状态标签、来源应用、申请人、部门、金额、提交时间）→ `TodoDrawer` 详情抽屉。批量能力仅「标记当前页已读」（`markTodosRead`）。抽屉为二次确认式：点动作 → 展开意见（驳回原因必填并前端校验）→「确认通过/确认驳回」，`busy` 时切「提交中…」；已处理显示「该待办已处理，无需重复操作」。

### 3.6 消息中心（/workbench/messages）

顶栏「消息偏好」「全部已读」→ 可折叠偏好卡（渠道 × 分类 + 免打扰时段）→ 分类页签（`role="tablist"`，未读角标与分类计数）+「只看未读」→ 消息列表（`MessageRow` 展开式，展开即视为已读并拉详情）。

### 3.7 全局搜索与四层 ACL（/workbench/search）

**GlobalSearch（顶栏常驻）**：输入 250ms 防抖 → `GET /api/search/suggest?q=&limit=8`，用 `ticket` 序号丢弃过期响应；↑/↓ 循环、Enter 选中或直接搜索、Esc 关闭、点击外部关闭；无联想时提示「没有匹配的联想词，按 Enter 直接搜索」。

**SearchView（结果页）**：参数全路由化（`q/types/appId/sort`），`watch(route.query)` 驱动检索，可分享与回退；结果按应用分组（`groupHits(items,5)`，每组默认 5 条 + 「查看全部 N 条」）；高亮经 `safeHighlight` 收敛，仅放行 `<em>/<mark>`；聚合 `/search/facets` 失败不影响主结果（侧栏显「暂无聚合计数」）；降级提示 `searchScopeNotice`：`partial` → 「检索耗时超出预算，已降级为标题与近期数据匹配」，`failedTypes` → 「部分对象检索失败（…）」；`FL150103` → 「结果过深（超过前 1000 条），请缩小关键词或补充筛选条件」。

**四层 ACL 的结果表现**（页面「权限范围」卡固定展示，服务端强制）：① 租户——仅当前登录租户；② 单元——仅已订阅业务单元；③ 数据范围——本人/本组织/指定组织；④ 权限码——需具备对象查看权限。

空结果原则（代码事实）：空态统一文案「没有匹配结果」，描述把三种可能并列——「可能关键词过长、筛选条件过窄，或该对象不在你的权限范围内」，**不单独提示「无权限」**；页面声明「未授权对象不会出现在结果中，也不提供『申请权限』入口，避免越权探测」，故空结果无法用于推断对象是否存在；空态唯一动作是「清空筛选」。

### 3.8 自助账单（/workbench/billing）

`billing:read` 才可见。结构：订阅 hero（状态胶囊 + 差异化横幅 + 席位/待收/到期三指标）→ 三页签（订阅概览/账单/发票）。行为约束即页面文案：只读接口 `/api/billing/**`；席位与单元硬限制，API/存储/事件推送只展示不阻断；变更/加购/席位调整须联系平台管理员。发票下载：有 `fileRef` 时打开链接；mock 场景前端生成 HTML 票据并标注「本文件由演示环境生成，仅用于界面联调，不具备税务效力」（演示标注）。

### 3.9 行业应用承载页（/apps/*）

18 个 `*AppView` 采用统一 ESM 微前端宿主模式（以 `FinAppView`、`AiAppView` 为代表）：`import(/* @vite-ignore */ moduleUrl)` → `mount(container, { token, apiBase, tenantId, tenantName, userName, permissions, roles, mock, initialTab, initialSub })`；`tab/sub` 变化重新挂载，卸载时 `unmount()`；开发回落 `http://localhost:<port>/src/micro.js`，生产回落 `location.origin/micro/<app>/<app>-app.js`；装载失败给出可诊断文案（如「请确认智能域应用已在 5187 端口启动」）。

---

## 4. 交互规范

### 4.1 幂等与防重复提交

- 管理端写请求默认带 `Idempotency-Key`：`write()` / `mutate()` 未显式传入时调用 `createIdempotencyKey()`（优先 `crypto.randomUUID()`，降级 `idem-<ts>-<rand>`）；`DELETE .../suite-installations/{id}` 单独补该头。
- 按钮级防重：提交类按钮 `:disabled="busy|submitting"` 并切文案「提交中… / 上传并导入中… / 加载中…」；`TenantSuitesView` 用 `busy` 记录「哪个 installId 在忙」，避免整表互锁。
- 幂等的 UI 契约：同键同体返回同一实例；同键不同体返回 `409 FL110206`（文案「幂等键冲突，请重新提交」）；向导页写明「提交返回 202 与 provisioningId」。

### 4.2 进度轮询

| 场景 | 间隔 | 结束条件 | 清理 |
| --- | --- | --- | --- |
| 租户开通 | 1200ms | `status !== 'PROVISIONING'` 后停表并拉管理员账号 | `onBeforeUnmount` 清定时器 |
| 套件安装/升级/卸载 | 1200ms（存在执行中实例时） | 无 `INSTALLING/UPGRADING/UNINSTALLING` | `syncPolling` 反向停止 + 卸载清理 |
| 制品导入 | 1200ms | 终态 `SUCCEEDED/VALIDATED/FAILED` | 终态清表；异常清表并提示 |
| mock 本地推进 | 420ms/步 | 步骤全部 DONE | 仅演示环境 |

轮询期间列表静默刷新（`silent: true`）保持可读，并在标题旁提示「N 个实例执行中，页面每 1.2s 轮询步骤」。

### 4.3 错误码提示文案映射（仅列代码中真实存在的映射）

| 错误码 | 前端文案 |
| --- | --- |
| FL110101 | 写入示例数据需要确认 `confirmSampleData=true` |
| FL110203 | 当前状态不允许该操作，请刷新后重试 |
| FL110206 / FL110207 | 幂等键冲突，请重新提交 / 租户编码已存在，请更换 |
| FL110401 / FL110501 | 服务令牌或租户上下文缺失 / 套件不存在或未发布、安装实例不存在 |
| FL110601 | 套餐未覆盖套件必选单元：请升级套餐，或按加购方式安装（`suggestAction=ADDON`） |
| FL120501 | 该租户暂无有效订阅（页面转「开通试用/正式订阅」表单） |
| FL120601 / FL120602 / FL120801 | 席位低于活跃席位或超 `maxSeats` / 已包含单元不可加购、必选单元不可移除 / 重复回单号（409） |
| FL130101~FL130108 | `errorHint()` 统一 8 条：包格式或清单非法；校验和/验签失败（禁止重试）；版本或对象冲突；升级预检未通过；沙箱试装失败；平台版本不兼容；评审权限或阶段越权；并发超限（按 `Retry-After` 重试） |
| FL140101 / FL140103 | 参数校验（实例名/地址/凭据、Webhook 必须 https、丢弃原因必填）、任务或投递执行中；mock 固定件另含 `FL140102/FL140104` 死信与同步失败码 |
| FL150103 | 结果过深（超过前 1000 条），请缩小关键词或补充筛选条件 |
| FL170xxx | **前端未落地**：仅存在于 `docs/design-any/contracts/isolation-license.openapi.yaml`（隔离迁移 / License，`FL170101~FL170106`、`FL170201~FL170204`），管理端无页面与文案（见 §6） |

### 4.4 批量操作与确认弹窗

批量能力仅两处：待办「标记当前页已读」（成功后提示「已将 N 条待办标记为已读」）、消息中心「全部已读（按分类）」。表格不提供批量勾选，避免高危批量写。模态框仅 `TenantSuitesView` 4 类（安装/升级/重新安装/卸载）；其余确认为 `window.confirm`（发布套餐版本、出具账单、作废账单、作废发票、停用账号、轮换密钥、重试开通编排）与 `window.prompt`（用户改角色）。

### 4.5 危险操作二次确认

| 操作 | 确认形式 | 额外约束 |
| --- | --- | --- |
| 卸载套件 | 模态框列 5 条影响 + 勾选「我已确认上述影响，并已知悉业务数据不会随卸载删除」 | 未勾选按钮禁用；仅 `INSTALLED/FAILED` 可卸载 |
| 账单作废 | `confirm`「仅未收款账单可作废」 | 仅 `DRAFT/ISSUED/OVERDUE` 且 `paidAmount===0` 才显示按钮 |
| 发票作废 | `confirm`「作废后需重开」 | 非 `VOID` 均可作废 |
| 套餐版本发布 | `confirm`「发布后价格与权益不可变」 | 仅 `DRAFT` 版本可发布 |
| 订阅停用 / 取消 | 面板内「停用原因（必填）」/ 说明「期末生效，服务保留至…」 | 按钮按状态矩阵显隐 |
| KMS 密钥轮换 | `confirm`「旧密钥保留为 RETIRED」+ 轮换原因 | 原因写入审计 |
| 凭据轮换 | 面板内 `overlapMinutes`（0–60） | 双活后回显旧凭据失效时间 |
| 死信丢弃 / 版本召回 | 行内必填「丢弃原因」/ 必填「原因」+ 强制召回开关 | 均写审计 |
| 开通编排重试 | `confirm`「仅失败实例可重试」 | 其他状态返回 `409 FL110203` |

---

## 5. 可访问性与响应式

### 5.1 断点（取自 `styles.css` 真实 `@media`）

| 端 | 断点 | 作用 |
| --- | --- | --- |
| 管理端 | `max-width: 980px` | 横向导航与统计卡换行、栅格降列 |
| 管理端 | `max-width: 640px` | 表单与表格紧凑化 |
| 管理端 | `max-width: 1080px` / `900px` | 计费、生态页双列栅格收拢 |
| 工作台 | `max-width: 1024px` / `980px` / `860px` / `720px` | 应用网格、首页三卡、抽屉与顶栏依次收拢 |

宽表统一放 `.table-scroll` 容器内横向滚动（套件工厂、连接器、发票表），避免移动端挤压列宽。

### 5.2 键盘可达与语义

- 地标与语义：`nav[aria-label="管理端导航"]`、`nav[aria-label="工作台导航"]`；`StatusState` 容器 `role="status"`；抽屉 `role="dialog" aria-modal="true" aria-label="待办详情：<标题>"`；页签 `role="tablist"` + `role="tab" aria-selected`。
- 全局搜索：↑/↓（`preventDefault` 后循环）、Enter（选中或提交）、Esc（关闭）、外部点击关闭；联想项 `role="option" aria-selected`，`mousedown.prevent` 防止输入框失焦。
- 图标替代：`spinner`、状态图标、优先级色标均 `aria-hidden="true"`；关闭抽屉 `aria-label="关闭详情"`；图标提交按钮 `aria-label="执行搜索"`；Toast 用 `role="status" aria-live="polite"`。
- 焦点现状：`styles.css` 多处 `outline: none`，无 `:focus-visible` 定制，键盘焦点依赖浏览器默认（见 §6）。

### 5.3 表格空态与数据缺失约定

行级空态统一 `colspan` 覆盖全部列 + 居中弱化文字（「暂无数据」「暂无账单」「暂无发票」「暂无待办」「没有待处理死信」等）；缺失值统一 `—`；时间统一裁剪为 `YYYY-MM-DD HH:mm:ss`（`replace('T',' ').slice(0,19)`）；计费金额为字符串金额（`DECIMAL(20,4)`），进度条用 `formatPercent` 归一化到 0–100。

---

## 6. 设计缺口与建议

| # | 缺口（已核实） | 依据 | 建议 |
| --- | --- | --- | --- |
| 1 | **隔离迁移 / License 页面缺失** | 管理端 `router.js` 与 `AdminShell` 导航均无隔离或 License 入口，而 `docs/design-any/contracts/isolation-license.openapi.yaml` 已定义迁移任务、切流校验与 `FL170xxx` | 新增「租户隔离与迁移」控制台（任务列表、步骤时间线、切流前校验、回滚），并从 `TenantBar` 的「隔离 Lx」钻取 |
| 2 | **搜索索引任务页缺失** | 工作台只有 `/api/search`、`/search/suggest`、`/search/facets`，仓库内无索引重建/任务进度页面或路由 | 如需运营可观测，应在管理端补「检索索引」页（重建、增量、失败重试、命中率）；否则在交付说明中明确「索引运维不在本期 UI 范围」 |
| 3 | **激活页接口缺口（阻断）** | `ActivateView.vue` 调用 `api.activate(token, password)`，`workbench/src/api.js` 未导出该方法，mock 无对应路由 | 补 `activate`（`POST /api/auth/activate`）与 mock 路由，或在页面明确标注能力未开通 |
| 4 | **概览文案与目录常量不一致** | `AdminDashboardView` 写「首发 7 个套件、47 个业务单元」，`shared/suite-catalog.js` 实为 10 个套件、`PLATFORM_UNIT_TOTAL = 66`；`SuiteCatalogView` 已改用常量 | 概览页改为读取常量/接口，避免页面与交付文档数字冲突 |
| 5 | **审计 CSV 导出无 mock 分支** | `api.auditExport` 直接 `fetch`，未判 `USING_MOCK`（对比 `download()` 有 mock 分支） | 补 mock 分支，或 mock 下禁用按钮并提示 |
| 6 | **管理端缺统一状态组件** | `admin/src/components` 仅 `AdminShell`/`StatusPill`/`TenantBar`，各页加载与空错态写法不一；工作台有 `StatusState` | 将 `StatusState` 复用到管理端，统一重试按钮与文案 |
| 7 | **管理端无前端角色路由守卫** | `router.beforeEach` 只校验 token，`/console/*` 可被任意已登录账号直达，越权仅靠服务端 403（页面只显示错误行） | 为 `console/*` 增加角色守卫与 403 专用页，避免「进得去但全是报错」 |
| 8 | **原生弹窗增加操作成本** | 用户控制台改角色用 `window.prompt` 逗号输入；多处 `window.confirm` 无法展示影响面 | 改为受控弹窗：角色用复选框面板（可复用成员授权编辑器），高危操作展示影响清单 |
| 9 | **发票页 N+1 读取** | `BillingInvoicesView` 先取 ≤100 张账单，再逐张 `billingBill` 聚合发票 | 待后端提供 `/invoices` 列表接口后替换；当前在验收说明中标注账单较多时的耗时 |
| 10 | **冲突裁决依赖内部端点** | `ConnectorConsoleView` 使用 `/api/internal/integration/conflicts`，网关默认拒绝 | 在交付检查单列为环境依赖（运维 BFF 转发）；页面已有告警条 |
| 11 | **键盘焦点可见性** | 两端 `styles.css` 多处 `outline: none`，无 `:focus-visible` 定制 | 增加统一 `:focus-visible` 描边，满足键盘可达与等保测评要求 |

---

## 变更记录

| 版本 | 日期 | 变更说明 | 作者 |
| --- | --- | --- | --- |
| V1.0.0 | 2026-12-22 | 首版。基于基线 `3bc3683` 的 `frontend/admin`、`frontend/workbench` 代码，梳理双端信息架构、17 个管理端页面与 9 类工作台页面、交互规范、可访问性及 11 项设计缺口 | 平台中台交付组 |
