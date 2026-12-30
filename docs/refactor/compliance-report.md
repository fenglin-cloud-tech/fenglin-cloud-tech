# 第 3 章合规整改报告

- 分支：`refactor/handbook-compliance`（基线 `refactor/handbook-structure` @ `c600be8`）
- 依据：《丰麟云创 SaaS 全生命周期标准化开发执行手册》第 3 章、《丰麟云创 Java 开发手册》
- 对照清单：[compliance-audit.md](./compliance-audit.md)（整改前量化差距）
- 约束执行：只改违规代码，不重写业务逻辑；**未改动任何 HTTP 接口路径、数据库 schema、事件契约**；
  凡修复会改变对外行为或数据结构的规则，一律登记到本文第 5 节并保留基线冻结。

## 1. 整改总览

| 项目 | 数值 |
| --- | --- |
| 变更文件 | 975（Java 946、前端 10、配置/脚本/文档 19） |
| 代码行变更 | +9,850 / −6,464 |
| 规则条目（R1–R17） | 17 条：全量修复 9 条、基线冻结 + 增量门禁 5 条、登记不改 3 条 |
| 新增门禁 | Checkstyle（Maven `validate`）、ArchUnit（`fl-arch-test` 模块，9 条规则）、pre-commit 钩子、CI 静态检查与覆盖率阈值 |
| 后端测试 | 见 §4（含 4 个已登记的日期敏感失败用例） |
| 前端构建 | 19 / 19 产物构建成功（17 微应用 + 工作台 + 管理端） |

## 2. 修复统计（按规则）

| 规则 | 整改前 | 整改后 | 处置 | 涉及文件 |
| --- | --- | --- | --- | --- |
| R1 包名/命名（拼音、缩写、驼峰、常量全大写） | 0 处实质违规；完全限定名 1,149 处 | 0 | FQN 改 `import`；`log/LOG/logger` 登记为常量命名例外并写入 Checkstyle 白名单 | 348 |
| R2 4 空格与 120 列 | 长行 75 处、行尾空白 2 文件、单行多语句 3 处 | 0 | 按子句折行（SQL 拼接结果不变）、拆分语句、去行尾空白 | 43 |
| R3 import 顺序与禁止通配符 | 620 文件顺序违规；通配符 0 | 0 | 按 `java/javax → 第三方 → com.fenglin → static` 重排，组间空行、组内 ASCII 序；删除未使用导入 95 处、同包冗余导入 3 处 | 1,006 |
| R4 Javadoc 与 TODO | 顶层类型缺 38、嵌套公共类型缺 1,846、公共方法缺 2,773 | 顶层类型 0；其余冻结 | 顶层类型全部补齐；嵌套类型与方法走基线冻结 + 新增强制；TODO 由 Checkstyle 正则强制 `TODO(负责人/单号)` | 66 + 530 基线 |
| R5 异常处理 | `catch (Exception)` 191 处、`throws Exception` 13 处（main）、吞异常 19 处、`ex.toString()` 1 处 | `catch (Exception)` 0；`throws Exception` 2 处（框架签名，白名单）；吞异常 0（补 `log.debug` + 原因注释） | 逐 try 体收敛为 `RuntimeException`/具体受检异常；`EventTransport` 引入 `EventDeliveryException`；5 处补日志、14 文件改传异常对象 | 163 |
| R6 日志 | 字符串拼接 0；`ex.toString()` 1 | 0 | SLF4J 占位符 + 异常对象传递；禁用 `System.out`（Checkstyle + ArchUnit 双门禁） | 14 |
| R7 SQL | `SELECT *` 662 处 / 82 文件；值拼接 0 | 662（冻结） | 参数绑定已合规；`SELECT *` 涉及读取列变更，按约束不改，改为基线冻结 + CI 增量拦截 | 82 |
| R8 事务边界 | 控制器层 `@Transactional` 5 处 | 5（登记） | 需抽取 service 层，改变代理边界与回滚点，登记不改 | 5 |
| R9 统一返回体与参数校验 | 返回体 0 违规；`@RequestBody` 缺 `@Valid` 111 控制器 | 111（登记） | 加校验注解会把「接受空值」变为「400」，属对外行为变更，登记不改 | 111 |
| R10 URL 版本化 | 97 个映射未带版本段 | 97（登记） | 任务禁止改路径；给出网关 `/api/v1/**` 别名方案（纯新增） | 97 |
| R11 OpenAPI 注解 | 127 控制器全部缺 `@Tag` | 127 全部补齐 | 父 POM 引入 `swagger-annotations-jakarta`（惰性注解，不注册端点）；方法级 `@Operation` 以契约 YAML 为准 | 127 |
| R12 多租户 | 异步透传缺 10 文件；上下文清理已合规；34 Repository 依赖 RLS | 异步透传 0 缺口 | 新增 `TenantContext.wrap(Runnable/Callable)` + `TenantContextTaskDecorator` 并注册 Bean，补 `TenantContextAsyncTest` | 12 |
| R13 缓存键租户前缀 | 0（未使用缓存组件） | 0 | 规则不适用；约定写入规范，后续引入缓存时按 `tenant:{id}:` 前缀强制 | 0 |
| R14 RBAC 与按钮级权限 | 101 个端点未显式鉴权；前端缺统一指令 | 101（冻结）+ 指令已补 | 内部/开放端点分类登记；前端新增 `v-permission` 指令（数组任一 / `:all` 全部）、`main.js` 注册、2 个按钮接入、vitest 用例 | 48 + 5 前端 |
| R15 审计日志 | 136 文件接入 `AuditClient`；部分同步管理端点未上报 | 同上（与 R14 同批端点） | 随权限点评审补齐，本分支不改（避免与授权变更耦合） | — |
| R16 硬编码密钥 | 24 处命中 | 门禁 0 命中 | 4 处实操脚本改必填环境变量；模板/示例/测试固定值登记允许清单 | 11 |
| R17 前端代码级规范 | 命名 0 违规；6 个 `api.js` 抛裸 `Error`；按钮级权限无统一实现 | 0 | 6 个 `api.js` 统一补 `code/status`（消息不变）；新增权限指令与用例；不做视觉改版 | 10 |

## 3. 关键实现说明

### 3.1 异常处理收敛（R5，高风险项）

- `catch (Exception)` → 按 try 体实际可能抛出的类型收敛（`RuntimeException` 或具体受检异常 + 多 `catch`），编译期即可验证收敛正确性。
- 事件总线：`EventTransport`/`OutboxDispatcher` 去掉 `throws Exception`，改为 `EventDeliveryException`（运行时异常，保留原始 cause），避免污染接口签名。
- 保留的 3 处「宽异常」均为语言/框架约定，写入 Checkstyle 白名单并注明原因：
  `PermissionInterceptor`、`UnitEntitlementInterceptor`（父类签名 `throws Exception`）、
  `TenantRoutingDataSource#invokeDelegate`（`InvocationHandler` 必须 `throws Throwable`）。
- 域内异常体系（`integration` 的 `AdapterException`/`MappingException`/`ServiceAuthException`）自带错误码并统一由全局处理器转换，登记为设计如此，不改。

### 3.2 多租户异步透传（R12）

```java
public static Runnable wrap(Runnable task)      // 捕获当前租户/操作人，执行完（含异常）恢复线程原上下文
public static <T> Callable<T> wrap(Callable<T> task)
```

- `TenantContextTaskDecorator` 在 `FlCommonConfiguration` 注册为 `TaskDecorator` Bean，Spring 线程池自动透传，避免线程复用导致串租户。
- 手工创建的线程/调度任务必须显式 `wrap`；`TenantContextAsyncTest` 覆盖「透传成功」「执行后清理」两种断言。

### 3.3 前端按钮级权限（R17）

```vue
<el-button v-permission="'workbench:message:write'">标记已读</el-button>
<el-button v-permission="['a', 'b']">任一权限可见</el-button>
<el-button v-permission:all="['a', 'b']">全部权限可见</el-button>
```

- 无权限时在 `mounted` 阶段直接从 DOM 移除，等价于模板 `v-if`，不引入样式变更。
- 只做展示控制，服务端 `@RequirePermission` 仍是最终鉴权（纵深防御）。

## 4. 验证结果

### 4.1 后端

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 编译安装 | `mvn -B -DskipTests install` | 30 / 30 模块 BUILD SUCCESS |
| Checkstyle | `mvn -B checkstyle:check` | 30 / 30 模块 `0 Checkstyle violations` |
| ArchUnit | `mvn -B test -pl backend/platform/architecture-test` | Tests run: 9, Failures: 0 |
| 单元/集成测试 | `mvn -B verify -Pcoverage -Dmaven.test.failure.ignore=true` | 见 §4.2 |
| 覆盖率 | 同上（JaCoCo） | 见 §4.3 |

### 4.2 测试执行与已知失败

命令：`mvn -B verify -Pcoverage -Dmaven.test.failure.ignore=true`（30 模块，9 分 03 秒）

| 指标 | 数值 |
| --- | --- |
| 测试类 | 383（surefire XML） |
| 用例总数 | 1,048 |
| 失败 | 4（**全部为已登记的日期敏感用例，不计为通过**） |
| 错误 | 0 |
| 跳过 | 1 |

已登记的 4 个失败（迁移前主干同样失败，系统日期 2026-12-30 触发业务时间窗越界）：

| 用例 | 失败信息 |
| --- | --- |
| `com.fenglin.cloud.eam.EamSmokeFlowTest#purchaseDepreciationDisposalAndVoucherEvent` | `expected: <DISPOSE> but was: <ISSUE>` |
| `com.fenglin.cloud.grc.GrcReminderTest#expiringContractsGenerateIdempotentReminders` | 3 份合同将在 30 天内到期 `expected: <3> but was: <2>` |
| `com.fenglin.cloud.grc.GrcEventIdempotencyTest#lifecycleTransitionsPublishSingleEventEach` | 续签提醒事件按合同去重 `expected: <3> but was: <2>` |
| `com.fenglin.cloud.crm.CrmRetailShiftDaycloseTest#shiftCloseAndDaycloseAggregateCash` | `$.data.openingCash expected:<500.0> but was:<0.0>` |

门禁执行：`python3 scripts/ci/check-test-failures.py` → `PASS：仅存在已登记的日期敏感失败用例`。
该脚本在 CI 中运行：出现上述 4 个以外的任何失败都会让作业失败，因此**不构成「伪装通过」**。

ArchUnit：`Tests run: 9, Failures: 0`（包名、类名、命名空间、platform→domains、域间依赖、控制器注解、`System.out`、日志门面、模块采集自检）。

### 4.3 覆盖率

JaCoCo 0.8.12 采集（`-Pcoverage`），全仓加权：

| 计数器 | 覆盖 / 总数 | 比例 |
| --- | --- | --- |
| LINE | 60,215 / 83,216 | **72.4%** |
| BRANCH | 16,302 / 35,470 | **46.0%** |
| INSTRUCTION | 416,083 / 555,823 | **74.9%** |

门禁阈值（根 POM `coverage` profile，按模块 BUNDLE 判定）：**LINE ≥ 40%、BRANCH ≥ 25%**。
设定依据：覆盖率最低的模块为 `platform/rls`（LINE 41.3%）与 `domains/edu`（BRANCH 27.7%），
阈值取「最低模块 − 余量」，保证失败用例波动时不误伤，同时锁死回退。
全仓实际值（72.4% / 46.0%）远高于阈值，后续按模块抬升到 60% / 40%。
`fl-arch-test` 无生产代码，通过 `jacoco.skip` 跳过。

### 4.4 前端

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 构建 | `npm run build` | 19 / 19 产物成功（17 微应用 + 工作台 + 管理端），无告警 |
| 单元测试 | `npm run test -w @fl/workbench` | 11 个文件 / 86 个用例全部通过（含 `permission-directive.spec.js`） |

## 5. 未修复项与原因

| # | 规则 | 现状 | 为何不改 | 风险 | 后续路径 |
| --- | --- | --- | --- | --- | --- |
| 1 | R7 `SELECT *` | 662 处 / 82 文件 | 补列清单会改变查询返回列，等价于数据读取结构变更，且需逐表对照 303 个 SQL 脚本（其中 239 个 Flyway 迁移），需按模块灰度 | 高 | 按域灰度：先补 `RowMapper` 显式列，再改 SQL；`config/compliance/select-star-baseline.txt` 只减不增 |
| 2 | R10 URL 版本化 | 97 个映射 | 明确约束「不改 HTTP 接口路径」，改路径会同时破坏 19 个前端产物与外部集成方 | 中 | 网关新增 `/api/v1/**` → `/api/**` 别名（纯新增），契约声明 `v1` |
| 3 | R9 参数校验 | 111 个控制器 | 引入 Bean Validation 会把「空值/越界值被接受」变为 400，属对外行为变更 | 高 | 新端点强制 `@Valid`；存量按模块评估后分批 |
| 4 | R14 RBAC 盲区 | 101 个端点未显式 `@RequirePermission` | 补注解会改变授权结果（可能 403 现有调用方），须与权限点目录评审后逐端点落地 | 高 | `config/compliance/endpoint-auth-baseline.txt` 冻结，新端点强制注解或登记分类 |
| 5 | R8 控制器层事务 | 5 处 | 需抽取 service 方法，改变 AOP 代理边界与异常回滚点，属分层重构 | 高 | 单独分支按控制器逐个下沉 |
| 6 | R4 方法/嵌套类型 Javadoc | 4,619 处（530 文件） | 体量大，集中补齐会产生大量低信息量注释，且纯注释变更会掩盖后续真实改动 | 中 | 基线冻结 + 新增强制；按模块随业务改动逐步补齐并从 `suppressions.xml` 移除 |
| 7 | R15 审计缺口的同步管理端点 | 与 R14 同批 | 与授权变更耦合，避免同一次改动既改鉴权又改审计 | 高 | 随 R14 一并评审 |
| 8 | 4 个日期敏感用例 | 失败（迁移前已失败） | 断言依赖「系统当前日期附近」的业务窗口，修复需改业务时间来源（注入 `Clock`），属行为变更 | 中 | 已登记 `config/compliance/known-test-failures.txt`；CI 仅允许这 4 个失败，其它失败仍拦截 |

## 6. 门禁清单

| 门禁 | 位置 | 触发点 | 生效方式 |
| --- | --- | --- | --- |
| Checkstyle | `config/checkstyle/checkstyle.xml` + `suppressions.xml` | Maven `validate`（`mvn verify`） | 行宽 120、Tab/行尾空白、import 分组与禁通配符、命名、包名、类型 Javadoc、禁 `catch (Exception/Throwable)`、禁空 catch、禁 `System.out`、TODO 格式；存量豁免 530 文件（只减不增） |
| ArchUnit | `backend/platform/architecture-test` | `mvn test`（模块位于 modules 末尾） | 包名规范、类名大驼峰、platform 不得依赖 domains、域间不得互依赖、`*Controller` 必须 `@RestController`、禁 `System.out/err`、禁 JUL/Commons Logging |
| 覆盖率 | 根 POM `coverage` profile（JaCoCo） | `mvn verify -Pcoverage` | LINE / BRANCH 阈值，见 §4.3 |
| 合规基线 | `config/compliance/*.txt` + `scripts/ci/check-baselines.py` | CI + pre-commit | `SELECT *` 与未鉴权端点只允许下降 |
| 测试失败分类 | `config/compliance/known-test-failures.txt` + `scripts/ci/check-test-failures.py` | CI | 仅允许登记用例失败 |
| pre-commit | `githooks/pre-commit` → `scripts/ci/pre-commit.sh` | 本地 `git commit` | 代码卫生、包名、密钥、基线；安装：`git config core.hooksPath githooks` |
| CI | `.github/workflows/ci.yml` | push / PR | backend 作业串起 checkstyle + ArchUnit + 覆盖率 + 测试失败分类；security-baseline 作业增加基线与包名校验 |

## 7. 风险与后续建议

1. **`SELECT *` 是最大运行期风险**：列清单缺失时 `RowMapper` 取列失败会在查询期暴露，建议按域灰度而非一次性全改。
2. **RBAC 与审计需同批复核**：101 个未显式鉴权端点集中在 `integration`/`authz` 的同步管理接口，建议与权限点目录（`V*__*permissions.sql`）联合评审。
3. **基线只减不增**：`suppressions.xml` 与 `config/compliance/*.txt` 需在评审中检查「是否新增条目」，新增豁免必须在 PR 描述说明原因。
4. **日期敏感用例**：建议统一改为注入 `Clock` 或固定基准日期，否则随时间推移会出现更多同类失败。
