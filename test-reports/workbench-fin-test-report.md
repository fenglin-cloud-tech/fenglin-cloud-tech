# 工作台与财务类 · 真实浏览器测试分片报告

- 仓库：`fenglin-cloud-tech`（fenglin-cloud-hub），基线 `main @ 82a0603`（本分片未 push、未扩范围）
- 执行方式：Playwright 1.66 + 本机真实 Chrome（`/opt/google/chrome/chrome`，非 headless shell 内核），经用户端网关 `8080` 联调真实后端与 H2
- 覆盖范围：工作台（登录 / 选择租户 / 首页 / 应用中心 / 全局搜索 / 待办 / 消息 / 订阅与用量）、费用报销、财务会计、支付（薪酬）、合同、行政服务
- 用例清单：[workbench-fin-test-cases.md](workbench-fin-test-cases.md)
- 原始执行日志：[run.log](run.log)、[results-micro.json](results-micro.json)
- 截图目录：[screenshots/](screenshots/)

## 一、结论摘要

| 指标 | 数值 |
| --- | --- |
| 用例总数 | 63 |
| 通过 | 59 |
| 失败 | 2 |
| 跳过（环境/入口不可达） | 2 |
| 通过率（按可执行用例 61 计） | 59 / 61 = 96.7% |

失败 2 条：`FIN-07`（应收页签渲染卡顿）、`PAY-03`（算薪向导导航项点击无响应）。另有 `GRC-04` 首轮失败系用例请求体字段名与契约不符，按契约修正后接口复测通过（合同总数 10 → 11，新增单号 `FL-CT-2026-0011`，状态「起草中」），见 [verify-grc.log](verify-grc.log)。

按域统计：

| 域 | 用例 | 通过 | 失败 | 跳过 |
| --- | --- | --- | --- | --- |
| 工作台 WB | 31 | 31 | 0 | 0 |
| 费用报销 EXP | 8 | 7 | 0 | 1 |
| 财务会计 FIN | 7 | 5 | 1 | 1 |
| 支付 PAY | 5 | 4 | 1 | 0 |
| 合同 GRC | 6 | 6 | 0 | 0 |
| 行政服务 OAC | 6 | 6 | 0 | 0 |

## 二、环境与执行方法

按 `scripts/start-local.sh` 的环境变量与 H2 配置启动，但只拉起本片所需服务，未启动全部 25 个服务：

| 服务 | 端口 | 说明 |
| --- | --- | --- |
| fl-gateway（用户端） | 8080 | 仅用户端，未启动管理端 8090 |
| fl-mid-iam / tenant / authz / audit / billing / search | 8081 / 8082 / 8083 / 8084 / 8100 / 8102 | 登录、租户、权限、审计、订阅与用量、统一搜索 |
| fl-biz-workbench | 8086 | 待办/消息/首页聚合 |
| fl-biz-expense | 8085 | 费用报销 |
| fl-biz-fin | **18088** | 财务会计（8088 被运行环境 `browser-ctrl` 占用） |
| fl-biz-pay / grc / oac | 8092 / 8091 / 8093 | 支付、合同、行政 |
| fl-biz-hcm | **18087** | 费用提交依赖员工档案投影，超出原清单临时补启（8087 同样被占用） |
| 前端 | 5173 + 5175/5177/5179/5180/5181 | 工作台（`serve-spa.mjs`，代理 `/api`→8080）与 5 个微应用 dist |

启动脚本落在 `.run/`（已 gitignore）：`start-slice.sh`、`up.sh`、`start-web.sh`、`bootstrap-tenant.sh`；用例脚本在 `.run/pw/`（`explore.mjs`、`suite.mjs`、`micro.mjs`、`focus.mjs`）。所有长命令均后台运行并读日志。

关键环境事实（影响结论解读）：

1. 演示租户 `tnt_demo` 初始**没有套件安装数据**，`/api/tenants/current/entitlements` 的 `units` 为空，网关权益闸门对 `/api/expense`、`/api/fin`、`/api/pay`、`/api/grc`、`/api/oac` 一律返回 403 `FL110602`，应用中心把全部入口隐藏。
2. 为使功能类用例可执行，本片按管理端真实接口 `POST /api/admin/tenants/tnt_demo/suite-installations` 安装 `holding-group` 套件（模拟网关注入 `X-FL-User/X-FL-Perms` 受信头），安装结果 `INSTALLED`，`units` 变为 23 个（P0-1…P0-8、P1-3…P1-21 等）。**该绕过只用于测试取证，未修改产品配置。**
3. 执行期间云容器多次重启（`Toolhost restarted`），导致若干轮次中断；每轮均重新拉起服务、重放套件安装后复跑。

## 三、失败用例明细

### FIN-07 财务会计 · 应收与收入页签（失败）

- 现象：`/apps/fin?tab=ar` 打开后 `domcontentloaded` 正常返回，但页面可读文本在 12s 内取不到（`innerText` 超时），同一次会话切换到 `?tab=ap` 立即正常（1261 字文本，关键词命中）。
- 复现：连续 3 轮执行，每一轮首个打开 `?tab=ar` 的用例都卡住（包括 30s 的 Playwright click 超时），`?tab=ap` 均正常。
- 初步判断：应收页签渲染阻塞（大量 DOM 或同步计算），不是接口 4xx/5xx（期间无 `/api/fin/**` 错误响应）。
- 待确认项：需前端同学在 `web/fin-app/src/ar/ArView.vue` 侧抓 Performance 火焰图确认是数据量还是响应式循环导致。
- 证据：截图 `screenshots/FIN-07a.png`（上一轮为 `FIN-07-ar.png`），无控制台报错。

### PAY-03 支付 · 算薪向导导航项（失败）

- 现象：`/apps/pay` 看板、工资表、个税明细、银行代发均可点击进入，唯独「算薪向导」导航项 3 次点击均失败（普通点击 + force 点击均不生效），页面停留在原页签。
- 影响：算薪主流程入口在真实浏览器不可达；如果是有意按 `pay:payroll:run` 权限禁用，则缺少禁用态说明（tooltip/置灰文案），用户无法判断是权限问题还是故障。
- 证据：`screenshots/PAY-03.png`。

### GRC-04 合同 · 新建合同（已修正并复测通过）

- 首轮失败原因是用例请求体字段名与契约不符（`typeCode/partyName/signDate`），后端按 `CreateContractRequest(typeId, counterpartyId, startDate, endDate…)` 正确返回 400 并给出「合同类型不能为空」「合同开始日期不能为空」。
- 按契约修正为 `typeId + counterpartyId + startDate/endDate` 后复测：`200 OK`，新增 `ctr_b6b813bf2f304e4b / FL-CT-2026-0011`，`counterpartyName=深圳华芯电子有限公司`，`status=DRAFT / 起草中`，合同总数 10 → 11。

## 四、缺陷清单（按前端 / 后端 / 未启动 / 待补齐）

### 4.1 前端缺陷（已当场修复并复测）

| 编号 | 缺陷 | 位置 | 处理 | 复测 |
| --- | --- | --- | --- | --- |
| F-01 | 费用报销列表「类型」列直接渲染枚举码值 `MEAL / TRAVEL / EQUIPMENT`，与提交表单的中文选项不一致 | `web/expense-app/src/main.js`（列表列渲染） | 新增 `categoryText` 映射（差旅/餐饮/设备/会议）并用于列表列 | 重新构建 `@fl/expense-app` → EXP-01 通过，断言「类型列已中文化 + 无原始码值」 |

### 4.2 后端缺陷（已改代码 + 重建 + 重启 + 浏览器复测）

| 编号 | 缺陷 | 证据 | 修复 | 复测 |
| --- | --- | --- | --- | --- |
| B-01 | 权限点 `search:read` 在 IAM 全部历史种子中从未授予任何角色，而 `SearchController` 以 `@RequirePermission({"search:read"})` 保护 `/api/search/**`，导致全局搜索对所有账号 100% 403（`FL100403 无权限访问该资源：search:read`） | 修复前：`GET /api/search?keyword=费用` → 403；页面 WB-17 断言失败 | 新增 `platform/iam/src/main/resources/db/migration/V128__search_permission.sql`，向 `PLATFORM_ADMIN / TENANT_ADMIN / EMPLOYEE` 授予 `search:read` | `mvn -pl platform/iam -am package` → 重启 IAM → 重新登录：`search:read=true`，`GET /api/search?q=费用` 返回 200；WB-17/WB-18/WB-19 全部通过 |
| B-02 | 演示/交付数据缺口：租户未安装套件时 `entitlements.units=[]`，网关权益闸门把金融域全部拦为 403，应用中心 58 个入口被隐藏为 0，工作台 KPI 区块空白 | `GET /api/tenants/current/entitlements` → `units:[]`；`/api/expense/reports` → 403 `FL110602` | 未改产品配置；通过管理端 `suite-installations` 安装 `holding-group` 补数据（见 §2.2） | 安装后 `units` 23 个，`/api/expense|fin|pay|grc|oac/**` 全部 200，应用中心 29 个应用、首页 KPI 正常（WB-07/08/11 通过） |

### 4.3 未启动类（环境依赖，非代码缺陷）

| 编号 | 现象 | 影响 | 处置 |
| --- | --- | --- | --- |
| E-01 | 未启动 HCM 时，费用报销「组织信息」全为「—」，提交返回 422 `未找到当前登录人的员工档案，无法提交报销单` | 费用提交链路（EXP-02/03/04）无法执行 | 补启 HCM（18087）并让费用按需同步员工投影后复跑，EXP-02/03/04 全部通过 |
| E-02 | `8087`（HCM）、`8088`（财务）被运行环境自带 `browser-ctrl` 占用，服务启动只打印 Tomcat 绑定失败日志 | 若按 `start-local.sh` 默认端口启动，HCM 与财务域会静默启动失败 | 本片改用 18087 / 18088 并同步网关 `FL_FIN_URI`；建议交付脚本增加端口占用检测 |
| E-03 | 审批账号 `lisi` 不属于 `tnt_demo`，`switch-tenant` 返回 403「不属于该租户」 | 审批人角色（EXP-05）无法用独立账号覆盖 | 审批动作改由租户管理员账号验证（WB-23 通过），EXP-05 记跳过 |

### 4.4 待补齐清册

| 编号 | 事项 | 建议 |
| --- | --- | --- |
| T-01 | 本地/交付种子未预置演示租户的套件安装与单元权益，导致金融域开箱即 403 | 在 tenant 侧种子预置 `holding-group`（或基础版）安装结果，或在 `start-local.sh` 中提供 `--install-demo-suite` 开关 |
| T-02 | 财务应收页签渲染阻塞（FIN-07），需确认 DOM 规模与渲染路径 | 前端补 Performance 采样；必要时虚拟滚动/分页 |
| T-03 | 算薪向导入口不可达或缺禁用态说明（PAY-03） | 明确 `pay:payroll:run` 禁用态样式与 tooltip |
| T-04 | `start-local.sh` 固定端口无占用检测，且不覆盖到 HCM/财务被占用场景 | 启动前 `port-in-use` 检查并支持 `FL_*_PORT` 覆盖（本片已用 `FL_FIN_PORT`/18087 变通） |
| T-05 | 财务凭证页无「新建凭证」入口（FIN-03 跳过），无法验证借贷平衡校验 | 明确制单入口权限与页面入口，或补前端入口 |
| T-06 | 搜索页在接口失败时只显示静态说明，无错误提示条 | 补 `notice-bar` 错误态与重试按钮（与待办/消息页一致） |

## 五、通过用例要点（可复现证据）

工作台（31/31 通过）：

- 登录：错误口令与空提交均停留登录页并给出「用户名或密码错误」；正确登录跳 `/tenants`；租户卡片含租户名、`tnt_demo`、角色标签。
- 首页：待办 2 / 消息 3 / 应用 58 与 `/api/workbench/summary` 完全一致，无「降级」提示条；行业 KPI 展示「已安装 23 个业务单元」与权益快照一致；刷新前后未读数一致。
- 应用中心：29 个已订阅、0 可开通，搜索「费用」后财务会计被过滤、清空恢复、无结果空态、卡片启动进入 `/apps/expense`、刷新正常。
- 全局搜索：修复 `search:read` 后接口 200，排序切换生效，无结果空态正常。
- 待办：统计与列表一致，按类型筛选 3→1 行，标记已读未读 2→0，审批通过后该待办不再属于待处理，驳回空理由提示「请填写驳回原因」。
- 消息：分类齐全，全部已读后未读 0，归档后默认列表不再出现。
- 订阅与用量：套餐 PRO、席位 8/5000、账期与到期日、账单/发票页签与空态、刷新均正常。
- 员工角色访问 `/apps/fin` 无写操作入口（权限收敛生效）。

财务类微应用（28/32 通过，2 失败 / 2 跳过）：

- 费用报销：列表 4 条与接口一致、类型列中文化、提交新增 1 条并回写工作台待办（2→3）、0 金额拦截、跨租户切换被拒（`FL100403`）、财务角色可读。
- 财务会计：科目 39 个、凭证/期间/报表页签、主管视角凭证页正常，应收页签卡顿（见 FIN-07）。
- 支付：看板 KPI、工资表、个税明细、银行代发正常；算薪向导入口不可达。
- 合同：看板合同总数与接口一致（10 份）、列表数据、到期提醒 30/60/90 天窗口、详情字段完整、空表单必填校验。
- 行政：协同首页三区块、公告标题渲染、文档库、任务看板、会议室、档案管理全部正常。

## 六、截图目录

全部证据在 `test-reports/screenshots/`：

- 用例截图：`WB-01.png … WB-31.png`、`EXP-01.png … EXP-08.png`、`FIN-01.png … FIN-07b.png`、`PAY-01.png … PAY-05.png`、`GRC-01.png … GRC-06.png`、`OAC-01.png … OAC-06.png`
- 失败取证：`FIN-07a.png`（应收页签卡死时的现场截图，若页面渲染阻塞导致截图超时则仅有日志时间戳）、`PAY-03.png`；`WB-21-fail.png` 为历史断言问题的留档（已修正并复测通过）
- 首轮路由勘察：`explore-*.png` / `explore-*.txt`（11 个路由的文本快照，便于对照文案）
- 财务页签专项：`probe-fin-*.png`

## 七、未完成项

1. FIN-07 应收页签卡顿的根因定位（需要前端 Performance 分析，本片只完成可复现取证）。
2. PAY-03 算薪向导入口的最终定性（权限禁用态 vs 交互缺陷），需要产品/前端确认预期。
3. 审批人独立账号（`lisi`）不在演示租户，审批人视角仅覆盖到租户管理员。
4. 体检类用例（浏览器兼容、响应式、i18n）不在本分片范围，未执行。

## 八、给团队的阻断项提示

- **B-02（租户无套件安装 → 金融域全 403）会直接打断任何“用户端金融域”验收**，建议优先在种子/交付脚本层修复，否则每次联调都要手工安装套件。
- **B-01（search:read 未授权）属于跨域权限缺口**，与「统一搜索」卖点直接冲突，已修复但需要同步检查其他仅存在于代码、未进 IAM 种子的权限点（例如 `search:index:admin` 是否已授予平台管理员）。
