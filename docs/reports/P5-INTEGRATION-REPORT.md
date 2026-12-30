# P5 集成分支报告（行业套件 × 跨域链路）

- 基线：`main` @ `492c9f5`（chore: 丰麟云枢全量导入（P4 identity-final cde9de4））
- 目标分支：`feat/p5-integration`（仅本地，未 push）
- 代码 HEAD：`cea0bc9`（跨域链路补丁对应提交）；分支 tip 为本报告所在提交 `docs(p5): P5 集成分支报告…`
- 集成方式：`git am` 顺序应用 9 个补丁（8 套件 + 1 跨域），零文本冲突

## 1. 提交序列

| # | 提交 | 说明 |
|---|------|------|
| 1 | `e7eadf3` | feat(tenant): 行业套件引擎与租户开通衔接 |
| 2 | `fc16d79` | feat(suite): 增加行业套件共享目录与单元推导 |
| 3 | `5bcc2bc` | feat(admin): 行业套件目录、租户开通向导与租户套件管理 |
| 4 | `51a678f` | feat(workbench): 按已安装套件单元渲染应用中心与行业 KPI |
| 5 | `50014fb` | refactor(suite): 行业套件目录对齐内容包 v2 |
| 6 | `09d6bc1` | chore(industry-suites): 内容包整体替换为 v3（20261220） |
| 7 | `b992432` | fix(integration): 对齐套件契约、网关权益裁剪与测试可运行性 |
| 8 | `5cc7a5b` | fix(tenant): 套件行业编码按设计 01 §3.3 映射 |
| 9 | `cea0bc9` | feat(cross-domain): 打通 P5 跨域链路 C1-C8 与主数据同步 |
| 10 | 报告提交 | docs(p5): P5 集成分支报告（套件 × 跨域，零文本冲突与验证结果） |

## 2. 冲突处理清单

### 2.1 文本冲突：0 处

- 8 个套件补丁按编号顺序 `git am` 全部干净应用（无 `--3way`、无手工改块）。
- 跨域补丁基于同一基线 `492c9f5`，`git am` 亦干净应用。
- 两条线改动文件集合无交集：套件线 269 个文件（`492c9f5..5cc7a5b`），跨域线 83 个文件（`domains/**` 68 个 + `ecosystem/contracts/events/**` 15 个），交集为 0，因此不存在同文件同块竞争。
- 迁移版本无冲突：逐模块检查 Flyway `V*__*.sql` 版本号，无重复版本（跨域新增 `crm/V8`、`eam/V6`、`expense/V5`、`fin/V11`、`grc/V6`、`oac/V8`、`pm/V4`、`scm/V7`）。

### 2.2 语义冲突核查（重点区域，逐项结论）

| 区域 | 核查内容 | 结论 |
|------|----------|------|
| 网关 | 套件线新增 `EntitlementFilter` + 路由权益映射（`fl.gateway.entitlement.routes`，P0-1…P2-18）；跨域线新增 `POST/GET /api/internal/{eam,fin,scm,grc,pm}/**` 与 `/internal/events` 内部接口 | 无冲突。`EntitlementFilter.isOpen()` 显式放行 `/api/internal/` 与 `/api/admin/`，跨域内部接口不会被权益裁剪误拦；网关 `routes` 仍按 `/api/{domain}/**` 前缀转发，`/api/internal/**` 无对应路由，外部不可达 |
| 网关 | 跨域服务间调用路径 | 无冲突。跨域走服务直连（`fl.crm.scm-base-url` 等，默认空即关闭链路），不经网关，不依赖网关路由新增 |
| tenant | 套件线新增套件引擎（目录加载、单元推导、开通/安装编排、幂等与租户锁）；跨域线未改 tenant | 无冲突。开通编排调用 `/api/internal/workbench/apps/{materialize,disable}` 与 `/api/internal/iam/tenants/{id}/roles`，均为套件线自带端点；跨域新增端点不复用这些路径 |
| tenant | 单元编码口径 | 已对齐。套件线 `SuiteCatalogLoader` 按设计 01 §3.3 将内容包行业编码映射为大写常量，工作台/管理端筛选口径一致（`SuiteCatalogLoaderTest` 通过） |
| workbench | 套件线按已安装单元渲染应用中心与行业 KPI；跨域线未改 workbench | 无冲突。跨域 C2「客户 360 订单改由 CRM 销售订单派生」与套件 v3 KPI 口径（`kpis.yaml` 中 `crm_sales_order` 说明）方向一致，KPI 数据源无需改动 |
| 事件配置 | 跨域线新增事件 topic（`CrmTopics`/`EamTopics`/`FinTopics`/`GrcTopics`/`ScmTopics` 等）与消费者；套件线新增套件开通/工作台物化事件 | 无冲突。事件路由为 topic 前缀路由（`fl.audit.*` → 审计中心，其余走传输适配器），新增 topic 不需要中心化白名单；订阅端由 `FL_*_EVENT_SUBSCRIBERS` 声明，属部署参数（见 §4 未完成项） |
| 安全 | 套件线新增域内 `@RequireUnit` 单元拦截；跨域新增控制器 | 无冲突。`UnitEntitlementInterceptor` 为注解式、缺注解即放行，跨域公开端点仍受网关 `/api/{domain}/**` 前缀权益裁剪约束；内部端点由 `ServiceAuthFilter` 对 `/internal/**`、`/api/internal/**` fail-closed 校验服务令牌 |

## 3. 测试与构建结果

### 3.1 后端：`mvn -o -B test`

- 结果：`BUILD SUCCESS`，23 个 reactor 模块全部 SUCCESS，总耗时 5:46。
- 用例：**706 个，Failures 0 / Errors 0，Skipped 1**（`WorkbenchIdempotencyPostgresTest` 需真实 PostgreSQL，环境无库自动跳过）。

| 模块 | 用例 | 模块 | 用例 |
|------|------|------|------|
| fl-common | 21 | fl-biz-eam | 31 |
| fl-rls | 5 | fl-biz-grc | 33 |
| fl-eventbus | 15 | fl-biz-pay | 13 |
| fl-gateway | 12 | fl-biz-oac | 69 |
| fl-mid-iam | 39 | fl-biz-scm | 36 |
| fl-mid-tenant | 14 | fl-biz-crm | 67 |
| fl-mid-authz | 无源码用例 | fl-biz-pm | 26 |
| fl-mid-audit | 9 | fl-biz-bi | 34 |
| fl-biz-expense | 21 | fl-biz-mom | 32 |
| fl-biz-workbench | 41 | fl-biz-ai | 41 |
| fl-biz-hcm | 73 | fl-biz-fin | 74 |

套件线关键用例（均通过）：`tenant.suite.SuiteCatalogLoaderTest`、`SuiteInstallLifecycleTest`、`TenantProvisioningTest`、`TenantProvisioningFailureTest`、`gateway.EntitlementFilterTest`、`workbench.WorkbenchSuiteInternalControllerTest`、`common.security.UnitEntitlementInterceptorTest`。

跨域线关键用例（均通过）：`crm.CrmCrossDomainSagaTest`、`crm.CrmFinanceProjectionTest`、`fin.FinCrossDomainTest`、`scm.ScmCrossDomainTest`、`scm.ScmPurchaseBudgetTest`、`eam.EamCrossDomainTest`、`grc.GrcInternalApiTest`、`oac.OacEamLinkageTest`、`pm.PmCrossDomainTest`、`expense.ExpenseCrossDomainTest`、`mom.MomMaterialSyncTest`。

### 3.2 前端：`npm run build`

- `npm ci` 后执行，15 个 workspace 全部 `vite build` 成功：workbench、admin、expense/hcm/fin/eam/grc/pay/oac/scm/crm/pm/bi/mom/ai。
- 附加验证（套件线涉及的微应用单测，`vitest run`）：`@fl/workbench` 6 文件 / 60 用例通过；`@fl/admin` 3 文件 / 18 用例通过（含 `suite/derive`、`suite/provisioning`、`suite/coverage`）。

## 4. 未完成项 / 风险

1. **跨域新表缺 PostgreSQL RLS 脚本（等保三级口径）**：跨域迁移新建 6 张租户表 `crm_fin_receipt_application`、`eam_external_issue`、`fin_ar_plan`、`fin_project_account_mapping`、`oac_admin_asset_issue`、`pm_project_contract`，`db/postgresql/` 下无对应 `ENABLE/FORCE ROW LEVEL SECURITY` 与 `p_*_tenant` 策略，各域 `RlsPolicyMigrationTest` 亦未覆盖。集成不引入该缺口（跨域线自带），但上线前需补迁移并在 RLS 契约测试中登记。
2. **跨域部署参数未进入编排**：`fl.crm.{scm,fin,grc}-base-url`、`fl.scm.fin-base-url`、`fl.expense.{fin,pm}-base-url`、`fl.oac.eam-base-url`、`fl.mom.scm-base-url`、`fl.workbench.tenant-base-url` 及 `*-integration-timeout-ms`、各链路开关在 `.env.example` 与 `deploy/docker-compose.yml` 中均未声明（套件线的 `FL_SUITE_*` 已进入 compose）。默认空值即关闭链路，功能不会误触发，但容器内 8 条跨域链路默认不生效。
3. **跨域事件订阅编排未落地**：跨域新增 C1/C3/C4/C7/C8 等事件流需要为 FIN/CRM/SCM/PM/GRC 的 `FL_*_EVENT_SUBSCRIBERS` 补充订阅地址；compose 中这些键仍为 `${FL_*_EVENT_SUBSCRIBERS:-}` 空值，仅在单机脚本 `scripts/start-local.sh` 中有部分既有示例。
4. **未执行的验证**：未 push（按要求）；未做真实 PostgreSQL + Kafka 的端到端冒烟与压测（`mvn test` 为 H2/内存级集成测试）；前端仅 build + 单测，未做浏览器联调。
5. 工作区另有 `target/`、`node_modules/`、`web/*/dist`（均已 gitignore），未纳入提交。

## 5. 产物

- 集成补丁导出：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/p5-integration/patches/`
  - `0001..0010-*.patch`：`git format-patch 492c9f5..HEAD` 全量提交序列（可直接 `git am` 复现）
  - `p5-integration-combined.diff`：`492c9f5..HEAD` 合并 diff（供 review / 二次 cherry-pick）
