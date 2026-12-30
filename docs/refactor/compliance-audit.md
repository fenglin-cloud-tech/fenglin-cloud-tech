# 第 3 章合规差距清单（量化审计）

- 分支：`refactor/handbook-compliance`（基线 `refactor/handbook-structure` @ `c600be8`）
- 依据：《丰麟云创 SaaS 全生命周期标准化开发执行手册》第 3 章、《丰麟云创 Java 开发手册》
- 扫描范围：`backend/**`（790 个 main + 399 个 test = 1,189 个 Java 文件，28 个 Maven 模块）、`frontend/**`（19 个构建产物：workbench、admin、17 个微应用）、`scripts/**`、`deploy/**`、`infra/**`、`.github/**`
- 扫描方式：结构化扫描脚本（按规则正则 + 语法边界过滤，排除 `target/`、`node_modules/`、`dist/`、注释与字符串字面量），逐条人工抽样复核（误报在「判定」列剔除）
- 本清单口径为**整改前**状态；整改后的数字见 [compliance-report.md](./compliance-report.md)

## 0. 总览

| # | 规则 | 风险等级 | 违规文件数 | 违规处数 | 本分支处置 |
| --- | --- | --- | --- | --- | --- |
| R1 | 包名与命名（拼音/缩写/驼峰/常量全大写） | 中 | 77 | 77 | 0 处实质违规，Logger 常量登记为例外；完全限定名 1,149 处随 R2 一并整改 |
| R2 | 4 空格缩进与 120 列 | 中 | 16 | 23 | 全量修复 |
| R3 | import 顺序与禁止通配符 | 中 | 620 | 620 | 全量修复（通配符 0 处） |
| R4 | 公共类/方法 Javadoc 与 TODO 标注 | 中 | 660 | 6,587 | 顶层公共类型 38 处全量修复；嵌套公共类型（1,846 处）与公共方法（2,773 处）基线冻结 + 增量门禁 |
| R5 | 异常处理（禁 catch Exception / 禁吞异常 / 业务异常统一） | 高 | 163 | 378 | 全量收敛 catch/throws/吞异常；业务异常例外登记 |
| R6 | SLF4J 占位符与敏感信息脱敏 | 高 | 1 | 1 | 全量修复 |
| R7 | SQL 禁 SELECT * 与参数绑定 | 高 | 81 | 660 | 参数绑定合规；SELECT * 基线冻结 + CI 增量门禁 |
| R8 | 事务边界 | 高 | 5 | 5 | 记录（需分层重构，改变运行时边界） |
| R9 | 统一 Result/ApiResponse 与参数校验 | 高 | 111 | 111 | 返回体 0 违规；参数校验记录（改变拒绝行为） |
| R10 | URL 版本化 | 中 | 97 | 97 | 记录（禁止改 HTTP 路径），给出网关别名方案 |
| R11 | OpenAPI 注解 | 中 | 127 | 127 | 全量补 `@Tag`（注解惰性，不改行为） |
| R12 | 多租户 tenant_id / TenantContext 清理 / 异步透传 | 高 | 44 | 44 | 清理已合规；异步透传全量补齐（新增 `wrap` + `TaskDecorator`）；RLS 兜底说明 |
| R13 | 缓存键租户前缀 | 中 | 0 | 0 | 未使用缓存组件，规则 N/A；新增约定写入门禁 |
| R14 | RBAC 接口鉴权与按钮级权限 | 高 | 48 | 108 | 内部/开放端点分类登记；业务端点基线冻结 + 报告（改动即变更授权行为） |
| R15 | 审计日志 | 高 | — | — | 136 个文件接入 `AuditClient`；写操作覆盖清单见 §15 |
| R16 | 禁止硬编码密钥 | 高 | 11 | 24 | 4 处实操脚本修复，其余为模板/占位/示例，登记允许清单 |
| R17 | 前端代码级规范 | 中 | 24 | 24 | 按钮级权限指令、错误统一为 `ApiError`、命名 0 违规 |

## 1. R1 包名与命名

| 检查项 | 结果 | 说明 |
| --- | --- | --- |
| 包前缀 `com.fenglin.cloud.*` | 0 违规 | 1,189 个文件全部合规（上一分支已统一） |
| 包名小写、无下划线、与目录一致 | 0 违规 | 逐文件比对通过 |
| 类名大驼峰、文件名与类名一致 | 0 违规 | 无 `snake_case`/小写类名 |
| 拼音命名 | 0 违规 | 1,752 处初筛命中经复核全部为英文单词（`pending`、`PENDING` 等） |
| 缩写命名 | 0 违规 | 存在 `ApiResponse`、`DTO` 等手册允许的通用缩写 |
| 常量全大写 | 77 处命中 / 77 文件 | 全部为 `private static final Logger log`（业界通用日志常量），登记为**规范例外**，由 Checkstyle `ConstantName` 白名单 `log\|LOG\|logger` 固化 |
| 完全限定名（未 import 直接使用 FQN） | **1,149 处 / 348 文件** | 例：`backend/domains/workbench/src/main/java/com/fenglin/cloud/workbench/WorkbenchController.java:63`（`java.util.List<String>`）、`:81`（`com.fenglin.cloud.common.api.ApiException`） |

- 修复策略：FQN 统一改为 `import` + 简单类名；同文件同名类冲突（同简单名不同包）逐处人工判定，保留 1 处 FQN 并在代码处注释。
- 风险等级：中（纯编译期等价改写，编译与单测可验证）。

## 2. R2 4 空格缩进与 120 列

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| Tab 缩进 | 0 | — |
| 行长度 > 120 | 21 处 / 14 文件 | `backend/domains/eam/src/main/java/com/fenglin/cloud/eam/EamAssetService.java:553`（124 列）、`backend/platform/tenant/src/main/java/com/fenglin/cloud/tenant/suite/SuiteCatalogLoader.java:320`（205 列） |
| 行尾空格 | 2 处 / 2 文件 | `backend/domains/eam/src/main/java/com/fenglin/cloud/eam/EamAssetService.java` |
| 单行多语句（`{` 后接语句） | 8 处 / 6 文件 | `backend/domains/mom/src/main/java/com/fenglin/cloud/mom/MomMrpService.java:431`、`backend/domains/crm/src/main/java/com/fenglin/cloud/crm/CrmMemberService.java:503` |

- 修复策略：SQL 多行文本按子句折行（不改 SQL 语义）；单行多语句拆为多行。
- 风险等级：中（SQL 折行需保证拼接后的字符串完全一致，用单测校验）。

## 3. R3 import 顺序与通配符

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 通配符导入 `import x.*` | 0 | — |
| 顺序违规（java/javax → 三方 → `com.fenglin` → static，组间空行、组内字典序） | **620 文件** | `backend/domains/workbench/src/main/java/com/fenglin/cloud/workbench/MessageCenterService.java`（`com.fenglin` 与 `org.springframework` 交错）、`backend/platform/tenant/.../SuiteInstallService.java` |

- 修复策略：脚本按 `java/javax → 第三方 → com.fenglin → static` 四组重排（去重、组间空行、组内字典序），无注释混排文件（0 处）故可安全自动化；Checkstyle `CustomImportOrder` 固化。
- 风险等级：低（仅顺序变化）。

## 4. R4 Javadoc 与 TODO 标注

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 顶层公共类型缺 Javadoc | **38 处 / 38 文件** | `backend/domains/workbench/src/main/java/com/fenglin/cloud/workbench/WorkbenchApplication.java:9`、`backend/platform/common/src/main/java/com/fenglin/cloud/common/api/GlobalExceptionHandler.java:17` |
| 公共方法缺 Javadoc（排除 `@Override`） | **6,549 处 / 622 文件** | `backend/domains/workbench/src/main/java/com/fenglin/cloud/workbench/WorkbenchController.java:46` |
| `TODO` 标注不合规（缺负责人/单号） | 8 处初筛 → **0 处实质违规** | 命中的 `"TODO"` 均为任务状态字面量（`backend/domains/oac/.../OacSupport.java:39`） |

- 修复策略：
  - 顶层类型 Javadoc：38 处全部补齐（启动类、配置类、控制器、异常处理器）。
  - 嵌套公共类型（record/enum，实测 1,846 处）与方法 Javadoc（2,773 处）：体量无法在单一分支内高质量补齐，采取「存量冻结 + 增量强制」：Checkstyle `MissingJavadocType`/`MissingJavadocMethod` 生效，存量文件登记于 `config/checkstyle/suppressions.xml` 基线（530 个文件）；新增文件/新增类型必须带 Javadoc。
  - TODO：以 Checkstyle `RegexpSingleline` 强制 `// TODO(负责人/单号): 描述`，当前存量 0 处，无需豁免。
- 风险等级：中（纯注释，无运行时影响）。

## 5. R5 异常处理

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| `catch (Exception/Throwable)` | **279 处 / 138 文件** | `backend/domains/workbench/src/main/java/com/fenglin/cloud/workbench/MessageCenterService.java:127` |
| 空 catch | 0 | — |
| 吞异常（`catch (... ignored)` 且无日志/无转换） | **19 处 / 15 文件** | `backend/domains/workbench/.../TodoStateMachineService.java:172`、`backend/platform/integration/.../OpenIngestService.java:182` |
| `throws Exception/Throwable` | **13 处 / 10 文件** | `backend/platform/common/src/main/java/com/fenglin/cloud/common/crypto/SmCrypto.java:104`、`backend/platform/eventbus/src/main/java/com/fenglin/cloud/eventbus/EventTransport.java:8` |
| 业务异常未统一为 `ApiException` | **55 处 / 6 文件** | `backend/domains/cln/src/main/java/com/fenglin/cloud/cln/OrderService.java:919`（私有 `RejectedOrderException`）、`integration` 的 `AdapterException`/`MappingException` |
| 全局异常兜底 | 合规 | `GlobalExceptionHandler` 覆盖 `ApiException`、参数格式、404 与 500，均返回 `ApiResponse` |

- 修复策略：
  - `catch (RuntimeException)` 及具体异常替代 `catch (Exception)`（按 try 体实际抛出类型收敛；若含受检异常则显式多 catch），编译期即可验证收敛正确性。
  - 吞异常：保留「可忽略」语义，但必须补 `log.debug` + 说明注释，或转换为业务异常。
  - `throws Exception`：`SmCrypto`/`MtlsSslContext` 收敛为 `GeneralSecurityException`；eventbus 传输接口改为自定义 `EventDeliveryException`；`InvocationHandler`（`throws Throwable`）与 `HandlerInterceptor`（`throws Exception`）属框架签名，登记例外。
  - 业务异常：`cln` 私有异常改为 `ApiException`；`integration` 的 `AdapterException`/`MappingException`/`ServiceAuthException` 自带错误码与统一处理，登记为「域内异常体系」，不改。
- 风险等级：高（异常类型收敛会改变未捕获异常的上抛路径，需全量单测回归）。

## 6. R6 日志

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 字符串拼接日志（`log.info("x" + v)`） | 0 处实质违规（初筛 1 处为中文文本中的 `+`） | — |
| 异常未按 SLF4J 约定传递（`ex.toString()` 丢失栈） | **1 处** | `backend/platform/search/src/main/java/com/fenglin/cloud/search/SearchQueryService.java:115` |
| 敏感信息入日志（口令/令牌/证件/手机号） | 0 | 脱敏由 `SecretPolicy` 与审计摘要统一处理 |
| 日志门面 | 合规 | 全部 `org.slf4j.Logger`，无 `System.out` |

- 修复策略：`log.warn("…", ex.toString())` → `log.warn("…", ex)`；`System.out` 纳入 Checkstyle `RegexpSingleline` 禁止。
- 风险等级：低。

## 7. R7 SQL 规范

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| `SELECT *` | **660 处 / 81 文件** | `backend/domains/mom/src/main/java/com/fenglin/cloud/mom/MomRoutingService.java:56`；分布：scm 120、crm 116、mom 107、edu 93、pm 59、cln 44、billing 39、integration 29、bi 25、ai 23、tenant 3、audit 2 |
| 值拼接进 SQL（非参数绑定） | 0 处实质违规 | 初筛 602 处均为「列清单/SQL 片段常量/动态 `WHERE` 片段」拼接，值一律 `?` 绑定；唯一 DDL 拼接 `backend/platform/tenant/.../TenantTableCloner.java:306` 的表名/列名取自元数据并由 `SAFE_SCHEMA` 校验 |
| 参数绑定 | 合规 | 全仓 `JdbcTemplate` 使用 `?`；无 MyBatis `${}` 注入面 |

- 修复策略：`SELECT *` 需逐表对照 478 个 Flyway 迁移脚本补列清单，且会改变查询返回列（等价于数据读取结构变更），按本次约束**不擅自改**；改为 CI 基线冻结：`config/compliance/select-star-baseline.txt` 记录现有 660 处的文件与处数，新增即失败。
- 风险等级：高（列清单缺失会导致运行期 `RowMapper` 取列失败；必须按模块灰度）。

## 8. R8 事务边界

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| `@Transactional` 使用面 | 166 个文件 | 主要在 service/repository |
| 控制器层事务（边界越界） | **5 处 / 5 文件** | `backend/platform/iam/src/main/java/com/fenglin/cloud/iam/TenantMemberAdminController.java`、`backend/domains/expense/.../ExpenseController.java` |
| 私有方法 `@Transactional`（失效） | 0 | — |
| 多写操作缺事务 | 0（抽样 30 个 service） | 跨库写通过 `TransactionTemplate` 显式界定 |

- 修复策略：控制器层事务需先抽取 service 方法，属分层重构且会改变代理边界与异常回滚点，按约束**不改**，列入遗留并给出整改建议。
- 风险等级：高。

## 9. R9 统一 Result/ApiResponse 与参数校验

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 控制器返回体非 `ApiResponse`/`ResponseEntity`/`void` | **0 处** | 127 个控制器全部统一 |
| `@RequestBody` 未加 `@Valid`/`@Validated` | **111 个控制器** | `backend/domains/workbench/src/main/java/com/fenglin/cloud/workbench/WorkbenchController.java:115`（`DecisionRequest`） |
| 参数手工校验 | 合规 | 分页、枚举、租户等由 service 层与 `ApiException.badRequest` 统一拒绝 |

- 修复策略：引入 Bean Validation 注解会收紧既有入参（例如空字符串由「接受」变为「400」），属对外行为变更，按约束**不改**；建议后续以「新增端点强制注解 + 存量按模块评估」推进。
- 风险等级：高（会影响调用方兼容性）。

## 10. R10 URL 版本化

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| `/api/**` 未带版本段 | **97 个控制器映射** | `/api/workbench`、`/api/fin/reports`、`/api/expense/reports` 等 |
| 契约文档 | 已有 `ecosystem/contracts/openapi/*.yaml` | 契约与实现路径一致 |

- 修复策略：任务明确「不改 HTTP 接口路径」，故**不改**现有路径。建议方案（待评审）：网关增加 `/api/v1/**` → `/api/**` 的别名路由（纯新增，旧路径继续可用），并在契约中声明 `v1`。
- 风险等级：中（直接改路径将破坏 19 个前端产物与外部集成方）。

## 11. R11 OpenAPI 注解

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 控制器缺 `@Tag`/`@Operation` | **127 个控制器** | `backend/domains/fin/src/main/java/com/fenglin/cloud/fin/FinReceivableController.java` |

- 修复策略：在父 POM 统一引入 `io.swagger.core.v3:swagger-annotations-jakarta`（注解包，惰性、不注册端点），为 127 个控制器补类级 `@Tag(name, description)`；方法级 `@Operation` 以契约 YAML 为准，避免与契约重复漂移，登记为「契约优先」策略。
- 风险等级：低。

## 12. R12 多租户

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 租户上下文写入/清理 | 合规 | `TenantContextFilter` `finally` 中 `TenantContext.clear()` + `MDC.remove`；197 个文件使用 `TenantContext` |
| 异步线程租户透传 | **10 个文件缺失** | `backend/platform/eventbus/.../OutboxRelay.java`、`backend/platform/tenant/.../TenantReconcileScheduler.java`、`backend/platform/integration/.../WebhookDeliveryService.java` |
| 异步未透传时跨租户风险 | 高 | `TenantRoutingDataSource` fail-closed（FL170104），但线程池线程的 ThreadLocal 为空会退化为「空租户」会话变量 |
| SQL 未显式 `tenant_id` 过滤 | **34 个 Repository** | `backend/domains/eam/.../EamRepository.java`、`backend/domains/crm/.../CrmRetailRepository.java` |
| 说明 | 设计如此 | 上述 Repository 依赖 PostgreSQL RLS（`app.tenant_id` 会话变量 + `tenant_isolation` 策略），由 `backend/platform/rls` 统一注入，属**更强**的隔离手段 |
| 缓存键租户前缀 | 0 / N/A | 全仓未引入 Spring Cache/Redis（`@Cacheable`、`RedisTemplate` 命中 0） |

- 修复策略：新增 `TenantContext.wrap(Runnable/Callable)` 与 `TenantAwareTaskDecorator`，注册为 `TaskDecorator` Bean（Spring Boot 自动装配到 `applicationTaskExecutor`）；对显式 `new Thread`/`CompletableFuture` 的手写异步点改为 `wrap` 包裹；补充并发单测。
- 风险等级：高（多租户隔离属等保三级红线）。

## 13. R13 缓存键

- 现状：未使用 Spring Cache、Redis 或本地缓存组件（`@Cacheable/@CachePut/@CacheEvict`、`RedisTemplate`、`CacheManager` 命中 0），规则无存量违规。
- 处置：在 `tenant/README.md` 与 CI 静态检查中固化「缓存键必须以 `tenant:{tenantId}:` 前缀」约定，防止后续引入时违规。

## 14. R14 RBAC

| 分类 | 端点数 | 说明 |
| --- | --- | --- |
| 已标注 `@RequirePermission` | 合规主体 | `PermissionInterceptor` 做纵深校验，网关透传 `X-FL-Perms` |
| 未标注：`/api/internal/**` 等内部端点 | 31 | 由 `ServiceAuthFilter` 服务令牌保护，非用户态，登记为「服务间鉴权」 |
| 未标注：登录/激活/改密/支付回调/开放入站 | 22 | 白名单开放端点，分别由口令、受限令牌、渠道验签、实例 HMAC 保护 |
| 未标注：业务/集成管理端点 | **55** | 例：`backend/platform/integration/.../SyncController.java:52`、`backend/platform/authz/.../AuthzController.java:18`、`backend/domains/scm/.../ScmLogisticsController.java:163` |

- 修复策略：补注解即变更授权结果（可能 403 既有调用方），需与权限点目录（`backend/platform/iam/src/main/resources/db/migration/V*__*permissions.sql`）评审后逐端点落地；本分支**不改**，以 `config/compliance/endpoint-auth-baseline.txt` 冻结存量，新增端点必须带 `@RequirePermission` 或显式登记开放原因。
- 按钮级权限（前端）：`workbench` 有 `hasPermission`，`cln` 等微应用通过 `can()` props 控制按钮；缺少统一的 `v-permission` 指令与测试，已补齐（见 R17）。
- 风险等级：高。

## 15. R15 审计日志

| 检查项 | 结果 |
| --- | --- |
| 审计客户端接入 | 136 个文件使用 `AuditClient`/`auditClient`；`backend/platform/audit` 提供哈希链、签名与锚定 |
| 写操作覆盖 | 财务、IAM、租户、计费、集成、套件等关键写路径已上报；只读查询不上报（设计如此） |
| 缺口 | `backend/platform/authz/AuthzController` 的权限校验接口、`integration` 部分同步管理端点未上报（与 R14 同一批端点） |

- 修复策略：随 R14 权限点评审一并补齐；本分支不改（避免与权限变更耦合）。
- 风险等级：高。

## 16. R16 硬编码密钥

| 分类 | 处数 | 示例 | 处置 |
| --- | --- | --- | --- |
| 实操脚本明文口令 | 4 | `scripts/perf/p49-pg-verify.sh:11`（`PGPASSWORD='…'`）、`scripts/perf/up.sh:26`、`scripts/perf/outbox-drain.sh:32` | 改为必填环境变量（无默认值），缺失即报错退出 |
| 模板/生成器占位 | 5 | `deploy/private/gen-values.sh:40`（`"$(gen 32)"`） | 非密钥，登记允许清单 |
| 示例清单/占位符 | 2 | `infra/manifests/k8s/01-secret.example.yaml`（注释中的 `--from-literal` 示例） | 非密钥，登记允许清单 |
| 测试固定值 | 13 | `src/test/**` 与 surefire `systemPropertyVariables` | 仅测试 JVM，登记允许清单（已有说明） |

- 修复策略：修复 4 处脚本；其余按「模式 + 文件」写入 `scripts/compliance/secret-scan-allowlist.txt`，使 `check-hardcoded-secrets.sh --strict` 在本分支可通过（该门禁在 `main` 上当前失败 2 处）。
- 风险等级：高。

## 17. R17 前端代码级规范

| 检查项 | 结果 | 示例 |
| --- | --- | --- |
| 文件/目录命名（kebab-case 或组件大驼峰） | 0 违规 | 无中文、空格、下划线目录 |
| 统一 API 错误处理 | 18 个 `api.js` 均有 `ApiError`/错误归一；**6 个文件仍抛裸 `Error`** | `frontend/admin/src/api.js:111`、`frontend/apps/grc-app/src/api.js:153`、`frontend/apps/oac-app/src/api.js:331` |
| 按钮级权限控制 | 部分具备（`hasPermission`/`can()` props），缺统一指令 | `frontend/workbench/src/store.js:56` |
| 视觉层 | 不改版 | 仅指令与错误类型替换，无样式变更 |

- 修复策略：新增 `v-permission` 指令（无权限时移除元素，等价于既有 `v-if` 判断），在需按权限展示的操作按钮接入；`api.js` 裸 `Error` 统一为 `ApiError`（补 `code/status` 字段，消息不变）；补 vitest 用例。
- 风险等级：中（指令误用会隐藏按钮，需以现有权限点回归）。

## 18. 代码门禁现状与补齐

| 门禁 | 整改前 | 本分支补齐 |
| --- | --- | --- |
| Checkstyle | 无配置、无 Maven 绑定 | `config/checkstyle/checkstyle.xml` + `suppressions.xml`（存量基线），根 POM `maven-checkstyle-plugin` 绑定 `validate` 阶段（`verify` 自动触发） |
| ArchUnit | 无依赖、无规则 | 新增 `backend/platform/architecture-test` 模块：分包命名、分层依赖（platform 不得依赖 domains、域间不得互相依赖）、控制器注解、禁用 `java.util.logging`/`System.out` |
| pre-commit 钩子 | 无 | `githooks/pre-commit` + `scripts/ci/pre-commit.sh`（格式/命名/密钥/SQL 基线），`.githooks` 安装说明 |
| CI 静态检查 | 仅结构门禁 + 密钥扫描 + 前端构建 | 新增 checkstyle、ArchUnit、SQL 基线、端点鉴权基线、覆盖率阈值（JaCoCo）作业 |
| 覆盖率 | 未采集 | `maven-jacoco-plugin` + `jacoco:check`（阈值按实测基线设定，见报告） |

## 19. 结论

- 高风险的**存量结构性差距**（SELECT *、URL 版本化、RBAC 盲区、参数校验、控制器层事务）均涉及对外行为或数据结构，按任务约束**只登记不改**，并以基线冻结 + 增量门禁防止恶化。
- 可在不改行为前提下一并整改的规则（import/格式/命名/Javadoc 类型/异常收敛/日志/异步租户透传/OpenAPI 注解/密钥脚本）在本分支全量修复，修复统计与验证结果见 [compliance-report.md](./compliance-report.md)。
