# P6 集成分支报告（套件 × 跨域 × 计费）

- 基线：`main` @ `492c9f5`（chore: 丰麟云枢全量导入（P4 identity-final cde9de4））
- 目标分支：`feat/p6-integration`（仅本地，未 push）
- 提交：
  - `650ff17` `feat(p5): 合并套件+跨域集成（P5 基线）`——应用 `p5-integration-combined.diff`
  - `581fff2` `feat(p6): 合并计费（前后端）到套件+跨域基线，形成可发布 P6`——计费后端 + 前端 + 冲突消解 + 冒烟
  - `docs(p6): P6 集成分支报告`——本报告（分支 tip）
- 规模：相对 `492c9f5` 共 453 文件（+46662/−106）；相对 P5 基线 128 文件（+14756/−232）
- 集成方式：P5 补丁整体 `git apply` 后提交；计费前后端补丁按文件拆片后逐片应用（可干净者直接落，重叠者手工合并）

## 1. 冲突处理清单

两条线改动文件集合交集 15 个，均有语义重叠；另有若干「同名不同实现」的整套重复文件需要裁决。

### 1.1 文本/语义冲突（逐文件）

| # | 文件 | 冲突性质 | 处理结论 |
|---|------|----------|----------|
| 1 | `platform/tenant/src/main/resources/db/migration/V120–V123`（计费侧） | 与 P5 套件引擎同版本号、同表族（suite_package / tenant_provisioning / suite_install / RLS），P5 版为超集（`unit_name`、`source`、`operation`、`provisioning_id` 等） | **删除计费侧 4 个迁移**，套件表以 P5 为权威；计费租户增量改为 `V124__tenant_billing_link.sql`（订阅回查索引） |
| 2 | `platform/tenant/.../V124__suite_seed.sql`（计费侧） | 演示套件种子依赖计费自己的列定义，与 P5 严格 schema（`unit_name`/`app_ids`/`created_at` 非空）不兼容；且与 P5 由 `industry-suites/*/suite.yaml` 装载的目录重复 | **删除**，避免启动期主键/非空冲突；演示套件继续由内容包提供 |
| 3 | `platform/tenant/.../SuiteInstallService.java`、`SuiteController.java`、`SuiteCatalogService.java`（计费根包） | 与 P5 `suite/SuiteInstallService`、`SuiteInstallController`、`SuiteCatalogController` 端点完全重叠（`/api/admin/suites`、`/api/admin/tenants/{id}/suite-installations*`） | **删除计费版本**，套件安装唯一实现为 P5；计费只保留订阅/账单/发票/用量/权益桥接 |
| 4 | `platform/tenant/.../TenantProvisioningService.java`、`TenantProvisioningController.java`（计费根包） | 两套开通编排（4 步 vs 计费 5 步），同端点 `/api/admin/tenants/{id}/provisioning` | **合成一条 Saga**（见 §2），控制器统一用 P5 版 |
| 5 | `platform/tenant/.../TenantEntitlementService.java`、`TenantEntitlementController.java`、`TenantDtos.java`、`TenantErrors.java`、`TenantRepository.java`（计费根包） | 与 P5 权益快照/仓储/DTO 重复，两套快照实现会导致版本号双写 | **删除**；计费快照语义（订阅号/套餐/席位/周期回写 + `fl.tenant.entitlement.changed.v1` 事件）并入新类 `tenant/billing/TenantBillingService`，权益重算仍走 P5 唯一实现 `SuiteInstallService.recomputeEntitlements` |
| 6 | `platform/tenant/.../BillingEventConsumer.java`、`TenantReconcileScheduler.java` | 依赖被删除的计费仓储/权益服务 | **改写**为基于 `TenantStateRepository` + `TenantBillingService`；订阅状态映射（TRIAL/ACTIVE/PAST_DUE→ACTIVE，SUSPENDED→SUSPENDED，EXPIRED/TERMINATED→FROZEN）保留，且开通中（PROVISIONING/PROVISION_FAILED）不抢跑改状态 |
| 7 | `platform/tenant/.../TenantApplication.java` | 计费对账调度无 `@EnableScheduling` 则永不执行 | 补 `@EnableScheduling`（P6 修正） |
| 8 | `platform/gateway/EntitlementFilter.java` | 两套过滤器：P5 路径映射 + 单元注入；计费 fail-closed/缓存/stale/版本头 | **合并重写**（见 §3），路由单元组沿用 P5「任一命中」语义（计费版为「全部命中」，若照搬会把 `/api/mom` 这类多单元前缀误判为未订阅） |
| 9 | `platform/gateway/EntitlementProperties.java` | P5 `Map<String,List<String>>` vs 计费 `Map<String,String>`（CSV） | 统一为 List 形态，新增 `max-stale-ms`；`requiredUnits()` 做最长前缀 + 末尾 `/` 归一（P5 修复保留） |
| 10 | `platform/gateway/EntitlementClient.java` / 新增 `EntitlementCache.java` | P5 客户自带缓存；计费有独立缓存类但直连 WebClient、无服务令牌 | 拆分职责：`EntitlementClient` 只拉取（带 `ServiceTokenService` 令牌），`EntitlementCache` 负责 60s TTL + 5min stale；单测同步重写 |
| 11 | `platform/gateway/src/main/resources/application.yml` | 计费补丁把 P5 的 `routes`（`"[...]"` 转义 + List）覆盖成 CSV | 恢复 P5 路由映射（含路径修复注释），保留计费新增的 `/api/billing/**`、`/api/admin/billing/**` 路由与 `deny-internal` |
| 12 | `platform/iam/.../AuthService.java` | P5 改为租户级权限查询 `permissions(tenantId, roles)`，计费版基于旧签名并新增订阅拦截 | 以 P5 为底，叠加 `TenantSubscriptionGuard`：切租户拦截 + 只读权限裁剪；登录仅对「单一业务租户」账号校验订阅，`fl-admin` 不受业务租户状态影响 |
| 13 | `platform/iam/.../application.yml` | 计费片把 `fl.identity.tenant.base-url` 插进 `identity` 块中间，导致 `password.*` 挂到 `tenant` 下 | 手工归位：`password.history-size/max-age-days` 回到 `identity`，`fl.tenant.base-url` 独立成节 |
| 14 | `platform/iam/.../V120__billing_permissions.sql`（计费侧） | 与 P5 `V122__suite_permissions.sql` 同版本号，且重复授予 `admin.tenant.write`、`admin.suite.*`（`role_permission` 主键会冲突） | 重编号为 **`V123__billing_permissions.sql`**，仅保留计费权限点，重复项删除并加注释 |
| 15 | `domains/workbench/.../V120__app_unit.sql`（计费侧） | 与 P5 `V120__app_unit_source.sql` 同版本号；且 `unit_code` 列 P5 已建 | 重编号为 **`V121__app_unit.sql`**：去掉重复 `ADD COLUMN`（改 `IF NOT EXISTS`），只保留 `app_id → unit_code` 数据回填（均加 `unit_code IS NULL` 条件，不覆盖套件回填）与索引 |
| 16 | `domains/expense/.../ExpenseController.java` | 计费补丁基于旧文件，会把 P5/跨域的项目立项-预算联动整体删掉 | 保留 P5/跨域版本，仅补类级 `@RequireUnit({"P0-1"})` |
| 17 | `platform/common/.../UnitEntitlementInterceptor.java` | P5 无单元头即放行；计费要求经网关时 fail-closed | 合并：存在 `X-FL-Client`（即经网关）但缺 `X-FL-Units` → 403 `FL110602`；无客户端头（本地直连/未升级网关）保持放行 |
| 18 | `platform/common/.../FlCommonConfiguration.java`、`GatewayConfig.java` | 计费片仅参数改名 / 内容相同 | 保留 P5 版本，不改 |
| 19 | `web/admin/src/api.js` | 计费版本整体重写（幂等键 + headers 透传），会覆盖 P5 套件 API | 以计费版为骨架，追加 P5 套件目录/安装/开通 API（适配新 `request` 签名），`createTenant`/`provisioning`/`retryProvisioning` 单份 |
| 20 | `web/admin/src/router.js`、`components/AdminShell.vue` | 两套导航与路由 | 取并集：套件三项 + 计费六项；`AdminShell` 以路由名判定激活态，兼容计费视图的 `active` 键 |
| 21 | `web/admin/src/mock/index.js`、`fixtures.js` | 两个完整 mock 服务端（套件域 / 计费域），无法逐行合并 | **分域组合**：P5 mock 作为主传输层，`/api/admin/billing/**` 委托给新增 `mock/billing-transport.js`（数据来自 `mock/billing-fixtures.js`）；计费 mock 自身用例直测 `billing-transport`，避免两套 seed 互相污染 |
| 22 | `web/admin/src/styles.css` | 计费整体重排并删掉套件样式 | 以计费版为底，追加 P5 套件视图样式段（`.suite-*`、`.coverage-*`、`.btn.small/danger/link-btn` 等） |
| 23 | `web/admin/vite.config.js`、`package.json`、`vitest.setup.js` | 计费新增 jsdom + @vue/test-utils 组件测试；P5 为纯逻辑单测 | 合并为 jsdom 环境 + `globals` + `setupFiles`，依赖合并 |
| 24 | `web/workbench/src/api.js`、`mock/index.js`、`mock/fixtures.js` | 计费新增自助账单接口与 billing seed；P5 新增套件单元渲染 | `api.js` 保留 P5 `entitlements` 并追加 `billingSubscription/bills/invoices`；mock 的权益接口优先返回计费快照（含席位），无快照回退 P5 单元推导；按 `Authorization` 还原租户（`hydrateTenant`） |
| 25 | `platform/tenant/.../EntitlementController.java` | 计费侧 `seatUsed` 由 IAM 提供，P5 快照恒为 0 | 展示接口（`/api/tenants/current`、`/api/admin/...`）补 IAM 席位用量；内部快照接口保持不调 IAM，避免网关热路径多一跳 |
| 26 | `deploy/docker-compose.yml`、`deploy/postgres/init.sql` | 网关已有 `/api/billing/**`、`/api/admin/billing/**` 路由，但 compose 无计费服务 | 补 `fl-mid-billing` 服务与 `fl_billing` 库、tenant 的 `FL_BILLING_URI` |

### 1.2 迁移编号复核（逐模块，无重复）

| 模块 | 本分支迁移版本 | 复核结论 |
|------|----------------|----------|
| tenant | `V100`(pg RLS)、`V120` 套件注册、`V121` 开通、`V122` 安装、`V123`(pg RLS)、**`V124` 计费订阅关联** | 无重复；计费侧 V120–V123 已删 |
| IAM | `V120` 租户角色、`V121`(pg RLS)、`V122` 套件权限、**`V123` 计费权限** | 计费 V120 → V123；权限点去重 |
| workbench | `V120` app 套件来源、**`V121` app 单元归属** | 计费 V120 → V121；`unit_code` 列不重复创建 |
| billing（新模块） | `V1`–`V3`、`V100`(pg RLS) | 与既有模块无交集 |

全仓脚本化校验（`db/migration` + `db/postgresql` 合并比对）未发现任何模块版本号重复。

## 2. 统一开通 Saga

`TenantProvisioningRepository.STEPS` 合并为一条，顺序即任务要求：

```
TENANT_RECORD → BILLING_SUBSCRIBE → ENTITLEMENT_SNAPSHOT → SUITE_INSTALL → ACTIVATE
```

| 步骤 | 行为 | 失败/重试语义 |
|------|------|----------------|
| `TENANT_RECORD` | 写 `tenant`（PROVISIONING） | 幂等：`tenant_code` 唯一键冲突返回既有开通单 |
| `BILLING_SUBSCRIBE` | `TenantBillingService.ensureSubscription` → 计费建订阅；回写订阅号/套餐/席位/周期 | 已有 `subscription_id` 直接回读；计费返回 `FL120201`（已存在）同样回读，**重试不重复计费** |
| `ENTITLEMENT_SNAPSHOT` | 计费快照 + P5 `recomputeEntitlements` → 版本单调递增 | 计费不可用不阻断（用租户行套餐兜底并告警） |
| `SUITE_INSTALL` | P5 套件安装编排（同步/异步由 `fl.suite.install.mode` 决定） | 任一安装失败 → `compensate()` 回滚已安装套件 |
| `ACTIVATE` | 再落一次权益快照（含单元）、租户置 ACTIVE、发 `fl.tenant.provisioned.v1` | 可重试 |

补偿：失败时回滚套件安装、租户置 `PROVISION_FAILED` 并写审计；**订阅不回滚**（计费为事实源，重试按 `tenant.subscription_id` 复用同一订阅，避免重复计费）。`P6ProvisioningSmokeTest` 断言 `createSubscription` 只调用一次。

## 3. 网关权益过滤合并结果

保留能力：

- P5：最长前缀匹配（`/api/mom` 不误命中 `/api/momx`）、末尾 `/` 归一、`"[/api/...]"` YAML 转义、注入 `X-FL-Units`、`/api/admin/`、`/api/internal/` 豁免、管理端模式直通、`@RequireUnit` 与网关分层校验。
- 计费：无快照/超陈旧窗口 **fail-closed 503 `FL120701`**；`X-FL-Entitlement-Version`；`X-FL-Entitlement-Stale`（60s 缓存 + 5min 陈旧窗口）；`OPTIONS`、`/api/auth/`、`/api/billing/`、`/api/tenants/current` 豁免、`fl-admin` 直通。
- 单元判定：路由单元组 **任一命中放行**（P5 语义，避免多单元前缀误拦），明细由域内 `@RequireUnit` 兜底。

## 4. 测试与冒烟结果

### 4.1 后端（Maven 全仓）

`mvn -o test`（24 模块）：**BUILD SUCCESS**，299 个测试类 **727 用例，0 失败 0 错误**，1 跳过（`WorkbenchIdempotencyPostgresTest`，需真实 Postgres，按 profile 跳过）。

含新增/合并关键用例：`P6ProvisioningSmokeTest`、`TenantProvisioningTest`、`TenantProvisioningFailureTest`、`SuiteInstallLifecycleTest`、`EntitlementFilterTest`、`UnitEntitlementInterceptorTest`、`SeatQuotaEnforcementTest`、`BillingApiIntegrationTest`、`WorkbenchUnitEntitlementTest`、`RlsPolicyMigrationTest`（tenant/iam/workbench/billing）。

### 4.2 前端

| 项目 | 结果 |
|------|------|
| `npm run test -w @fl/admin` | 6 个测试文件，**32 用例全通过**（套件目录/开通向导/覆盖矩阵 + 计费域/视图/风险期） |
| `npm run test -w @fl/workbench` | 7 个测试文件，**63 用例全通过**（含计费自助视图、单元裁剪、消息中心） |
| `npm run build`（根） | 15 个应用全部 `built` 成功 |

### 4.3 H2 冒烟矩阵

| 场景 | 用例 | 结果 |
|------|------|------|
| 带套餐与套件开通租户 | `P6ProvisioningSmokeTest`：5 步全部 DONE、`estimatedSteps=5`、租户 ACTIVE、`subscription_id/plan_code/seat_quota` 取自计费快照、权益版本 ≥2、套件 INSTALLED、`/api/internal/tenant/entitlements` 返回 `units` 含 `P0-1/P1-4`、订阅只建一次 | 通过 |
| 席位超限 409 | `SeatQuotaEnforcementTest`（IAM）：激活/创建账号超 `seatQuota` → `FL110603` / HTTP 409 | 通过 |
| 未订阅接口 403 | `WorkbenchUnitEntitlementTest`（H2，域内 `@RequireUnit`）+ `EntitlementFilterTest`（网关 403 `FL110602` / 503 `FL120701`） | 通过 |
| 账单生成 | `BillingApiIntegrationTest`（billing 模块，H2）：出账 → 明细金额 → 账单可查 | 通过 |

## 5. 未完成项与风险

1. **未 push**：分支 `feat/p6-integration` 仅在本地（按要求）。
2. **未做真实计费服务端到端联调**：本环境只跑单测/冒烟，`BILLING_SUBSCRIBE` 步骤以 `BillingClient` 契约桩覆盖；真实联调需启动 `fl-mid-billing` 并配置 `FL_BILLING_URI`。
3. **k8s 清单未补计费**：`deploy/docker-compose.yml` 已补 `fl-mid-billing`，`deploy/k8s/` 仅有 gateway/nginx/postgres 等基础清单，计费 Deployment 需随发布流水线补（不在 P6 合并范围内）。
4. **演示数据分域**：admin mock 仍是「套件 seed（P5）+ 计费 seed（计费）」两套，计费开通审批页对无开通记录的租户显示 `-`（有意为之，避免伪造数据）。真实环境不受影响。
5. **网关路由权益映射仍为静态 YAML**：`fl.gateway.entitlement.routes` 未从套件目录动态生成，新增单元需同步维护映射（与 P5 一致，属既有设计）。
6. **`package-lock.json` 已随依赖合并更新**（新增 `vitest`/`jsdom`/`@vue/test-utils` 等）；发布流水线建议改用 `npm ci` 复核锁定一致性。
7. **事件订阅为部署参数**：`fl.billing.subscription.changed` 消费需在部署侧声明订阅（`FL_*_EVENT_SUBSCRIBERS`），未纳入配置中心默认值。

## 6. 产物

- 分支：`feat/p6-integration`（提交 `650ff17`、`581fff2`，tip 为本报告提交）
- 补丁导出：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/p6-integration/patches/`
  - `0001-feat-p5-integration.patch`（P5 基线，`492c9f5..650ff17`）
  - `0002-feat-p6-integration.patch`（计费合并，`650ff17..581fff2`）
  - `0003-docs-p6-report.patch`（本报告）
  - `p6-integration-combined.diff`（`492c9f5..HEAD`，已在干净基线校验 `git apply --check` 通过）
