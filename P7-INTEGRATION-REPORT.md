# P7 集成报告（套件工厂 / 连接器 / 搜索待办 / L1·L2 / 计费商用化 / 医疗 MVP / 私有化部署）

- 基线：`6f1b4b37`（main，P6 集成分支）
- 集成分支：`feat/p7-integration`（未 push，按要求仅本地提交）
- 提交数：8（模块补丁逐条提交 + 1 条集成收尾），补丁见 `p7-integration/patches/`
- 结论：7 条线全部合入；全仓 Maven 测试 810 项全绿；npm 15 个前端包全部构建成功；H2 冒烟 6 个场景全部通过。

## 1. 补丁应用与冲突处理

按任务给定顺序应用，逐个提交，冲突仅 3 处，均已解决：

| 顺序 | 补丁 | 提交 | 结果 |
| --- | --- | --- | --- |
| 1 | `suite-factory/0001-feat-suite.patch` | `761698b` | 直接应用 |
| 2 | `connector-platform/0001-feat-integration-Webhook.patch` | `bd215f1` | 直接应用（1 处行尾空白告警，无冲突） |
| 3 | `search-inbox/0001`、`0002`、`0003` | `16a8a1a` | `pom.xml` 冲突（见 C1） |
| 4 | `isolation-l1l2/0001-feat-isolation-L1-L2.patch` | `aa2bf8d` | 直接应用 |
| 5 | `billing-commercial/0001-feat-billing.patch` | `ba4abd3` | `TenantContextFilter` 冲突（见 C2） |
| 6 | `healthcare-mvp/0001-feat-cln-MVP.patch` | `1d844d1` | 直接应用 |
| 7 | `private-deploy/0001-feat-deploy-15-Helm-Compose.patch` | `6390f1d` | 直接应用 |
| 8 | 端口/路由/编排/迁移号/文档集成 | `e4e4f1f` | 本报告提交前一条 |

### 冲突清单

- **C1 根 `pom.xml` 模块列表**：connector 已并入 `platform/integration`，search 补丁基于旧列表新增 `platform/search`。解决：两行并存，最终模块 28 个。
- **C2 `TenantContextFilter.OPEN_PREFIXES`**：连接器开放入站 `/api/open/` 与计费支付回调 `/api/billing/payments/callback` 互相排斥。解决：两个前缀同时保留（各自有 HMAC/渠道验签兜底）。
- **C3 迁移号 V125 重号（见 §2）**：`platform/tenant` 中 P6 已占 `V125__tenant_admin_account.sql`，套件工厂补丁自带 `V125__suite_catalog_projection.sql`。解决：套件/隔离迁移整体后移一位，并同步 RLS 与测试。

### 同步改动

- 网关 `JwtAuthFilter` 放行 `/api/open/**`（连接器开放入站由实例 HMAC + nonce 保护，不适用用户 JWT），与 `TenantContextFilter` 的开放前缀一致。
- 新增服务端口与网关路由、compose、Helm、本地启动脚本、`.env.example`、README 端口表同步。

## 2. 迁移号复核（逐模块）

复核规则：同一模块 `db/migration` 与 `db/postgresql`（postgres profile 同时加载）内版本号必须全局唯一。

| 模块 | 复核结果 | 说明 |
| --- | --- | --- |
| tenant | 发现 1 处重号并已修复 | P6 `V120–V122、V124、V125、V200`；套件 `V126–V129`、`V200`；隔离 `V130、V131、V201`；postgresql `V100、V123、V132、V133` |
| iam | 无冲突 | 已有 `V120、V122、V123`；套件新增 `V124`（空位）；postgresql `V100/101/105/121` |
| workbench | 无冲突 | 已有 `V120、V121`；待办/消息中心 `V122–V124`、`V200` |
| billing | 无冲突 | `V1–V3` + 商用化 `V4`；postgresql `V100` |
| suite（新） | 无冲突 | `V1–V3`；postgresql `V100` |
| integration | 无冲突 | `V1–V3、V101、V200`；postgresql `V100` |
| search（新） | 无冲突 | `V1–V3`；postgresql `V100、V101` |
| cln（新） | 无冲突 | `V1–V8`；postgresql `V100` |

tenant 重排明细（文件名 + 文件头注释同步）：

```
V125__suite_catalog_projection.sql      -> V126
V126__tenant_suite_customization.sql    -> V127
V127__tenant_ext_field.sql              -> V128
V128__tenant_ext_value.sql              -> V129
V129__tenant_db_route.sql               -> V130
V130__tenant_isolation_migration.sql    -> V131
postgresql V131__customization_rls.sql  -> V132
postgresql V132__isolation_rls.sql      -> V133
```

`IsolationMigrationScriptTest` 同步改为校验 `V130/V131/V133`；RLS 仍晚于建表（`V126 < V132`），备份/回填 `V201` 不变。

## 3. 统一端口表

冲突根因：`integration`、`search`、`cln` 三个补丁各自默认 `8101`，且 `suite` 默认 `8086` 与工作台（既有，被 8 份行业套件 `suite.yaml`、脚本与文档引用）冲突。以「工作台 8086 不动、中台顺延 8100 段」为原则统一：

| 端口 | 服务 | 类型 |
| --- | --- | --- |
| 8080 | `fl-gateway` | 用户端网关 |
| 8090 | `fl-gateway-admin` | 管理端网关 |
| 8081 | `fl-mid-iam` | 中台 |
| 8082 | `fl-mid-tenant` | 中台 |
| 8083 | `fl-mid-authz` | 中台 |
| 8084 | `fl-mid-audit` | 中台 |
| 8100 | `fl-mid-billing` | 中台 |
| 8101 | `fl-mid-integration` | 中台（连接器，保留原值） |
| 8102 | `fl-mid-search` | 中台（原 8101 → 8102） |
| 8103 | `fl-mid-suite` | 中台（原 8086 → 8103） |
| 8085 | `fl-biz-expense` | 业务域 |
| 8086 | `fl-biz-workbench` | 业务域（不变） |
| 8087–8099 | hcm/fin/eam/grc/pay/oac/scm/crm/pm/bi/mom/ai | 业务域（不变） |
| 8104 | `fl-biz-cln` | 业务域（原 8101 → 8104） |

同步修改：`platform/suite` 的 `server.port`、`FL_SUITE_PUBLIC_BASE_URL` 默认值与 `SuiteFactoryProperties` 默认值；`platform/search`、`domains/cln` 的 `server.port`。

## 4. 网关 / Compose / Helm / 健康检查

- **用户端网关**：新增 `search`（`/api/search/**` → 8102）、`integration-open`（`/api/open/**` → 8101）、`cln`（`/api/cln/**`、`/api/fin/medical/**` → 8104，置于 `fin` 之前保证最长前缀优先）。
- **管理端网关**：新增 `admin-suite`（`/api/admin/suite-bundles/**`、`/api/admin/suite-market/**` → 8103）、`admin-connectors`（`/api/admin/connectors/**` → 8101），均置于 `admin-tenant`（`/api/admin/**`）之前。
- **Compose**：新增 `fl-mid-suite`、`fl-mid-integration`、`fl-mid-search`、`fl-biz-cln` 四个服务（postgres profile、服务令牌、审计/事件/租户地址），网关与网关管理端补 `FL_SUITE_URI/FL_INTEGRATION_URI/FL_SEARCH_URI/FL_CLN_URI`（用户端同时补上缺失的 `FL_BILLING_URI`）与依赖；`deploy/postgres/init.sql` 新增 `fl_suite、fl_mid_integration、fl_mid_search、fl_cln`。
- **Helm**：`values.yaml` 中 `platformServices` 增 3 个中台服务、`domainServices` 增 `fl-biz-cln`；`postgresql.databases` 增 4 个库；`configmap-common.yaml` 注入 4 个 URI。
- **健康检查**：
  - Helm 走统一模板：`startupProbe=/actuator/health`、`livenessProbe=/actuator/health/liveness`、`readinessProbe=/actuator/health/readiness`（全局 `MANAGEMENT_ENDPOINT_HEALTH_PROBES_ENABLED=true`），4 个新服务加入 values 即自动获得探针。
  - 本地 `scripts/start-local.sh` 新增 4 个服务的启动与 `wait_health http://localhost:<port>/actuator/health`，并输出到启动摘要。
  - Compose 未给 Java 服务加 `healthcheck`（与既有 20+ 服务保持一致，基础镜像无 curl/wget）；本地健康判定由 `wait_health`、K8s 由探针负责。

## 5. 文档包

| 目标目录 | 来源 | 文件数 |
| --- | --- | --- |
| `docs/design` | `design/design-20261220.tar.gz` | 6 |
| `docs/design-any` | `design-any/design-any.tar.gz` | 15 |
| `docs/industry-matrix` | `industry-matrix/industry-matrix.tar.gz` | 6 |
| `docs/vertical-prd` | `vertical-prd/vertical-prd.tar.gz` | 23 |

均为纯增量，未覆盖既有 `docs/architecture|compliance|perf|screenshots`。

## 6. 构建与测试

- **Maven 全仓测试**：`mvn -B test` → `BUILD SUCCESS`，28 个模块，**810 项测试，0 失败 / 0 错误 / 0 跳过**，耗时 7m21s。
- **npm 构建**：`npm install && npm run build` → **15 个工作区全部 `built`，退出码 0**（workbench/admin + 13 个微应用）。
- 编译期校验：`mvn -DskipTests package` 对改动模块全量通过。

## 7. H2 冒烟

### 7.1 实机冒烟（H2 默认 profile，7 个服务同时启动，`/actuator/health` 全部 200）

| 场景 | 请求 | 结果 |
| --- | --- | --- |
| 服务就绪 | tenant 8082 / billing 8100 / workbench 8086 / suite 8103 / integration 8101 / search 8102 / cln 8104 | 全部 `200`，`health_fail=0` |
| 套件工厂 | `GET /api/admin/suite-bundles` | `200`，分页结构正常（空库） |
| 连接器 | `GET /api/admin/connectors/catalog` | `200`，返回 V2 种子连接器（含 `emr-doc` 等） |
| 搜索 | `PUT /api/internal/search/documents/expense.report/doc_smoke` → `GET /api/search?q=冒烟` | `200`（indexed=true）→ `200`，`total=1`，命中标题高亮 `<em>冒烟</em>报销单` |
| 待办 | `GET /api/workbench/todos` | `200`，返回种子待办 `td_sys_demo_001` |
| L1 路由 | `GET /api/admin/tenants/tnt_demo/isolation` | `200`，`level=L0`、`dbRouteId=rte_l0_tnt_demo`（H2 已执行 V130/V131） |
| 计费 | `GET /api/admin/billing/plans` | `200`，返回 BASIC/INTERNAL 等套餐 |
| 医疗挂号 | 建号源 → 发布 → 建患者 → 挂号 | 全链路 `200`，`registrationNo=REG20261220000001`、`status` 正常 |

### 7.2 全流程用例（H2 + MockMvc，随全仓测试执行）

| 场景 | 主要用例 | 结果 |
| --- | --- | --- |
| 套件工厂导入 | `SuiteFactoryFlowTest`(7)、`FlSuiteArchiveTest`(4)、`TenantCustomizationLifecycleTest` | 通过 |
| 连接器同步 / Webhook | `SyncFlowTest`(6)、`OpenIngestTest`、`WebhookDeadLetterTest`、`MappingApiTest` | 通过 |
| 搜索与待办 | `SearchIndexingTest`(7)、`SearchApiTest`(13)、`WorkbenchTodoFlowTest`、`WorkbenchMessageCenterTest` | 通过 |
| L1/L2 隔离与迁移 | `IsolationApiTest`(5，含 L1 升级割接/72h 回滚、L2 专属实例、备份恢复)、`IsolationMigrationScriptTest`(2) | 通过 |
| 计费退费 | `ProrationRefundIntegrationTest`(4)、`PaymentChannelIntegrationTest`、`SubscriptionLifecycleTest` | 通过 |
| 医疗挂号 | `ClnOutpatientFlowTest`、`ClnRegistrationConcurrencyTest`(3)、`ClnInsuranceSettlementTest` | 通过 |

## 8. 未完成项与风险

1. **未 push**：按要求仅本地分支提交，远端无变更。
2. **Helm 未实际渲染**：环境中无 `helm` 二进制，模板为通用 `values` 驱动（新增服务复用同一 `services.yaml`），已用 YAML 解析校验 `values.yaml`/`configmap-common.yaml`/compose；建议发布前在 CI 执行 `helm template` + `kubeconform`。
3. **连接器「真实同步」实机冒烟未做**：需外部 SFTP/HTTP 适配方与凭据，实机仅验证目录与健康；同步、退避、死信由 `SyncFlowTest`/`WebhookDeadLetterTest` 在 H2 覆盖。
4. **套件工厂「导入」实机冒烟未做**：需构造合法 `.fls` bundle（含签名与校验和），实机仅验证列表接口；导入/校验/发布/召回由 `SuiteFactoryFlowTest` 在 H2 覆盖。
5. **Compose 无 Java 服务级 healthcheck**：基础镜像无 curl/wget，沿用既有约定；如需 compose 级健康门禁，建议镜像内置 `wget` 或用 `dependency` 探针替代。
6. **设计文档编号偏移**：tenant 迁移整体后移一位后，`docs/design-any` 中「§8 V125/V131/V132」等描述相对实际文件号有 1 位偏差（代码文件头注释已同步），建议文档侧下一版统一。
7. **端口变更影响外部配置**：`fl-mid-suite` 8086→8103、`fl-mid-search` 8101→8102、`fl-biz-cln` 8101→8104；已同步仓库内全部引用（脚本、compose、Helm、`.env.example`、README），外部已部署环境需同步 `FL_*_URI`。
