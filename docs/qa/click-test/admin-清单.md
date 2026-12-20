# 丰麟云枢 · 管理端真实浏览器点击测试清单

- 仓库：`fenglin-cloud-tech`，基线 `main @ 82a0603`
- 被测对象：管理端 `web/admin`（独立部署单元，端口 5174，经管理端网关 8090 访问 `/api/admin/**`）
- 清单来源：`web/admin/src/router.js`、`views/*.vue`、`api.js`、`billing/*`、`ecosystem/*`；平台后端 `platform/{iam,tenant,suite,billing,integration,audit,authz,gateway}` 控制器与权限点
- 测试方式：真实浏览器（Chromium 为主，Firefox/WebKit 抽查）逐条点击；禁止用接口调用替代页面操作。接口仅用于「页面数据 ↔ 库表」一致性核对与缺陷定位。
- 执行环境：本地真实启动后端（平台服务 + 双网关 + 工作台服务）与 19 个前端 dist；H2 文件库用于库表核对。

## 0. 账号与角色矩阵

| 账号 | 角色 | 来源 | 用途 |
| --- | --- | --- | --- |
| platformadmin | PLATFORM_ADMIN | 种子账号（本地随机口令） | 平台运营全链路（套件/计费/连接器/租户） |
| tenantadmin | TENANT_ADMIN | 种子账号 | 越权验证：租户管理员登录管理端 |
| sysadmin | SYSTEM_ADMIN | 测试数据（三员账号，库表注入） | 用户与授权控制台 |
| secadmin | SECURITY_ADMIN | 测试数据 | 密钥与策略控制台 |
| auditor | SECURITY_AUDITOR | 测试数据 | 审计查询控制台 |

三员互斥规则（`PlatformRoles`）：`users→SYSTEM_ADMIN`、`security→SECURITY_ADMIN`、`audit→SECURITY_AUDITOR`；同一账号同时具备授权变更与审计权限时登录阶段拒绝。

## 1. 页面与功能点清单

### S01 登录 `/login`（AdminLoginView）
1. 账号/口令表单、登录按钮、错误区文案
2. 首次登录改密阶段（passwordChangeRequired）
3. 动态口令挑战/首次绑定阶段（mfaRequired / mfaEnrollmentRequired）
4. 已登录访问 `/login` 重定向、未登录访问受保护路由重定向
5. 「返回用户端工作台」外链 5173
6. 退出登录清空 sessionStorage

### S02 平台概览 `/dashboard`（AdminDashboardView）
1. 租户数/审计事件/失败事件统计卡
2. 租户清单表（编码、名称、套餐、隔离等级、席位、状态）
3. 审计检索（关键字、动作、结果、时间范围）+ 检索/重置
4. 导出 CSV
5. 套件目录/开通向导/租户套件管理快捷入口
6. 三员控制台入口（按权限点返回，无权限时提示文案）

### S03 用户与授权 `/console/users`（UsersConsoleView，SYSTEM_ADMIN）
1. 平台账号列表、关键字搜索、刷新
2. 创建账号（账号/姓名/初始角色）→ 一次性激活令牌展示
3. 改角色（角色集合，至少保留一个；互斥校验）
4. 停用账号（confirm、不能停用当前账号、令牌立即失效）
5. 只读边界：非 SYSTEM_ADMIN 访问返回 403

### S04 密钥与策略 `/console/security`（SecurityConsoleView，SECURITY_ADMIN）
1. 安全策略表（mfa.required.for.platform.admins、session.ttl.seconds、audit.anchor.required、password.min.length）
2. 单条策略保存（写审计）
3. KMS 密钥版本列表、轮换密钥（confirm + 轮换原因）
4. 只读边界：非 SECURITY_ADMIN 403

### S05 审计查询 `/console/audit`（AuditConsoleView，SECURITY_AUDITOR）
1. 日终锚定列表、补采锚定（日期校验）、校验全部锚定
2. 审计检索（关键字/动作/结果/时间范围）
3. 结果表格字段（时间/操作人/动作/对象/结果/租户/requestId）
4. 只读边界：非 SECURITY_AUDITOR 403

### S06 行业套件目录 `/suites`（SuiteCatalogView）
1. 统计卡（套件总数/已发布/单元目录）
2. 关键字、行业编码、状态筛选
3. 套件详情（单元、最低开通组合、加购建议、依赖、KPI、缺口、角色模板、预置主数据）
4. 「开通到租户」→ 向导预选、「已安装实例」→ 租户套件管理
5. 刷新

### S07 租户开通向导 `/tenants/provision`（SuiteProvisioningView）
1. 五步向导：选套件 → 选单元 → 预置数据 → 确认 → 进度
2. 必选单元不可取消；示例数据二次确认
3. 租户编码（4-32 位小写）、企业名称、套餐、行业、席位、试用天数（0-30）、管理员登录名/姓名/手机（E.164）/邮箱
4. 提交开通 → 异步编排步骤、轮询、失败重试
5. 异常：未选套件、必填缺失、编码非法/重复、试用天数越界

### S08 租户套件管理 `/tenant-suites`（TenantSuitesView）
1. 租户选择、租户状态卡、已安装套件列表、刷新
2. 套件详情展开
3. 升级（SemVer 需高于当前、二次确认）
4. 卸载（confirm；基础套件不可卸载；仅 INSTALLED/FAILED 可卸载）
5. 安装失败重试
6. 状态与库表一致性

### S09 套件工厂 `/ecosystem/suite-factory`（SuiteFactoryView）
1. 统计卡（制品/待评审/已发布/市场条目）
2. 制品库列表 + 筛选（通道/状态）
3. 导入与校验：上传 `.flsuite` → 创建上传 → 直传 → 导入任务 → 六段校验
4. 重新校验、沙箱试装、导出（24h 下载）
5. 评审与发布（三阶段）、废弃/召回
6. 市场目录条目与评审提交

### S10 连接器控制台 `/ecosystem/connectors`（ConnectorConsoleView）
1. 目录（15 个连接器，行业/协议/方向筛选、详情）
2. 实例与认证（列表、新建、编辑、测试连接、轮换凭据、停用）
3. 字段映射（读取/保存/预览/校验）
4. 同步任务（创建/运行/暂停/运行记录）
5. Webhook 与死信（创建、投递记录、重放、死信重放/丢弃）
6. 冲突裁决（内部端点，网关默认拒绝）

### S11 套餐与版本 `/billing/plans`（BillingPlansView）
1. 套餐目录（4 个套餐）与版本详情
2. 新建套餐头（planCode/productCode/planName/edition/description）
3. 创建版本草稿（周期/币种/基础价/席位区间/配额/计量项/单元）
4. 发布版本（confirm，发布后只读）
5. 异常：必填缺失、重复套餐、负价格、席位区间倒置

### S12 订阅管理 `/billing/subscriptions`（BillingSubscriptionsView）
1. 租户切换、订阅概览、套餐限额与单元、状态流转图
2. 生命周期操作：试用转正、套餐变更、调整席位、加购/移除单元、手工续费、停用、恢复、取消（期末）
3. 无订阅 → 创建订阅表单（套餐/版本/席位/试用天数/周期/来源/套件）
4. 异常：必填缺失、席位超限、非法状态流转、停用原因必填

### S13 用量与配额 `/billing/usage`（BillingUsageView）
1. 租户切换、席位/单元/超额统计
2. 计量聚合表（rollup）空态与数据
3. 刷新

### S14 账单与收款 `/billing/bills`（BillingBillsView）
1. 统计卡（账单总数/待收/逾期）
2. 状态筛选（草稿/已出账/部分收款/已结清/已逾期/已作废）
3. 账单详情、出具（confirm）、作废（原因）
4. 登记收款、开票申请
5. 异常：超额收款、重复出具、已作废再操作

### S15 发票 `/billing/invoices`（BillingInvoicesView）
1. 发票统计、状态筛选
2. 发票清单（与账单详情 billing_invoice 一致）
3. 录入票号开具、作废
4. 异常：超过未开票金额、空票号

### S16 开通审批队列 `/billing/provisioning`（BillingProvisioningView）
1. 队列统计与列表（套餐/席位/编排状态/当前步骤/失败原因）
2. 步骤详情（无编排时 FL110501 文案）
3. 重试（仅失败可见）、刷新

## 2. 通用横切检查

| 编号 | 检查项 |
| --- | --- |
| X01 | 16 个路由逐页加载：标题、无 JS 异常、无 4xx/5xx 资源 |
| X02 | 顶部导航 11 个链接与快捷入口可达，无死链 |
| X03 | 深链直接访问 + 刷新（history fallback） |
| X04 | 未登录直达受保护路由 |
| X05 | 平台管理员/租户管理员/三员越权直达路由（可访问与不可访问） |
| X06 | 重复提交（Idempotency-Key 同键/连续点击） |
| X07 | 必填缺失、非法格式、越界值提示文案 |
| X08 | 列表刷新与操作后数据回显 |
| X09 | 页面数据 ↔ 库表一致性（tenant/billing/suite/iam/audit H2 文件库） |
| X10 | Chrome / Firefox / WebKit / 移动视口（390×844）抽查 |

## 3. 执行约定

- 用例编号：`ADM-<模块>-<序号>`，结果记 `PASS / FAIL / BLOCKED`。
- 失败分类：`前端缺陷`（页面/交互/前端契约）、`后端缺陷`（接口/数据/权限）、`后端未启动`（服务不可达）。
- 前端缺陷当场修复并复测；后端缺陷只记录证据（截图 + 提示文案 + 日志/requestId）。
- 不改业务逻辑以外内容，不提交、不 push；修复以 patch 导出到团队共享目录。
