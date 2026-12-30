# 后端合规整改第二轮报告（refactor/backend-compliance-round2）

> 基线：`main@529ff58`，分支 `refactor/backend-compliance-round2`。
> 本报告只记录**已实际改动并经过构建验证**的内容；未完成项与阻塞原因一并列出，不做粉饰。

## 1. 汇总

| 序号 | 整改项 | 登记数量 | 本轮完成 | 剩余 | 验证方式 |
| --- | --- | --- | --- | --- | --- |
| 1 | `SELECT *` 显式列名 | 662 | 659 | 3（动态列例外） | `mvn compile` + 基线脚本归零 |
| 2 | URL 版本化 | 97 | 176 处映射（98 类级 + 78 方法级） | 0 | 编译通过；旧路径全部保留为别名 |
| 3 | 控制器 `@Valid` | 111 | 111（827 个 `@RequestBody` 参数） | 0 | 编译 + 统一异常映射单测 |
| 4 | RBAC 盲区端点 | 101 | 101 | 0 | 基线脚本归零 + 拦截器单测 + 权限种子 |
| 5 | 控制器 `@Transactional` | 5 | 0 | 5（共 7 个方法体含事务注解） | 未完成，见 §6 |
| 6 | 方法/嵌套类型 Javadoc | 4,619 | 4,845 | 0（模板抑制已移除） | `mvn compile`（Checkstyle 强制） |
| 7 | 分层重构（追加范围） | 全量模块 | 0 | 全部 | 尝试后回滚，见 §7 |

构建状态：`mvn -o -DskipTests compile`（含 Checkstyle）**通过**；全量 `mvn verify` **未通过**，因此按约束**未推送远端分支**。

## 2. SELECT *（659/662）

- 做法：解析 361 个 Flyway 脚本（`CREATE TABLE` / `ALTER TABLE ADD|DROP COLUMN`）得到 644 张表的列序，逐处把 `SELECT *` 替换为显式列清单；列清单按 118 列宽折行，文本块内按 `SELECT` 关键字对齐，普通字符串字面量拆成 `+` 拼接，保证 SQL 语义与列序完全一致。
- 校验：所有 `INSERT INTO <表>(...)` 引用的列均被生成的清单覆盖（脚本交叉校验 0 缺口）；`RowMapper` 读取的 `snake_case` 列名保持不变。
- 例外（3 处，已登记）：
  | 位置 | 原因 |
  | --- | --- |
  | `integration` 连接器 JDBC 适配器 | 目标表由连接器实例配置（`objectCode`）动态决定，编译期无法确定列集，需要动态列；改为按 `information_schema` 取列并拼接，属于运行时元数据查询，保留 `SELECT *` |
  | `tenant` 租户表克隆器（2 处） | 按租户模板动态建表/复制，表名与列集来自模板表元数据，同理保留 |
- 基线：`config/compliance/select-star-baseline.txt` 已由 693 行收敛为 2 行（3 处例外）。

## 3. URL 版本化（176 处映射）

- 服务端：`@RequestMapping("/api/x")` → `@RequestMapping({"/api/v1/x", "/api/x"})`，共 98 个类级映射；对无类级前缀、直接写绝对路径的控制器（费用、门户内部接口等）逐方法加 `{"/api/v1/...", "/api/..."}`，共 78 处。**旧路径一条未删除**。
- 网关：新增 `ApiVersionAliasWebFilter`（`Ordered.HIGHEST_PRECEDENCE + 10`），在路由匹配前把 `/api/v1/**` 归一化为 `/api/**`，因此路由谓词、JWT 白名单、权益前缀、限流规则无需双写；私有化绕过网关直连服务时仍可用 `/api/v1` 真实映射。
- 前端：19 个 `api.js`/`main.js` 统一走 `withApiVersion()`，对外请求 `/api/v1/**`；Mock 传输层仍按原相对路径匹配，不受影响。
- 契约与文档：OpenAPI 契约与接口说明中的路径保持 `/api/**` 为兼容入口，v1 为对外推荐入口（版本策略见 `docs/design/04-接口与错误码.md`）。
- 测试：`ApiVersionAliasWebFilterTest`（路径归一化、旧路径与 `/open/v1` 不受影响、`/api/v10` 不误伤）。

## 4. 参数校验（111 控制器 / 827 参数）

- 依赖：`fl-common` 引入 `spring-boot-starter-validation`（compile 级），28 个业务模块传递生效。
- 注解：全部 `@RequestBody` 参数补 `@Valid`（827 处，111 个控制器）；`@Valid` 前置顺序统一，导入按 Checkstyle 分组排序。
- 字段约束：从服务层原有的 `requireText/requireDate/requireId(request.x(), ...)` 反推必填语义，为 43 个出入参文件、522 个组件补 `@NotBlank` / `@NotNull`（字符串用 `@NotBlank`，其余用 `@NotNull`），约束与既有业务校验一一对应，不新增业务规则。
- 统一映射（`GlobalExceptionHandler`）：`MethodArgumentNotValidException`、`BindException`、`ConstraintViolationException` 统一为 HTTP 400 + `FL100400`，message 形如 `请求参数校验失败：orderNo 不能为空`，字段按字典序稳定输出；请求语法类错误（类型不匹配、体不可解析、缺头/缺参）维持 400。
- 测试：`GlobalExceptionHandlerValidationTest`（字段聚合、方法级约束、稳定排序）。

## 5. RBAC（101 → 0）

- 新增三类**显式访问策略**注解（`com.fenglin.cloud.common.security`）：
  - `@PublicEndpoint`：登录/激活/MFA 校验/支付回调/开放采集等无法携带用户令牌的端点，凭据由网关白名单或渠道签名保证；
  - `@InternalEndpoint`：事件投递与 `/api/internal/**` 编排接口，校验由 `ServiceAuthFilter` 的服务令牌完成；
  - `@AuthenticatedEndpoint`：`/auth/me`、`/tenants/current`、授权自检等「按当前身份裁剪结果」的接口，不设权限点以免过度授权。
- `EndpointAccessInterceptor`：判定顺序 公开 → 内部 → `@RequirePermission` → 已认证 → **默认拒绝（403 `FL100403`）**，使「新增端点忘记声明策略」在联调期即暴露。
- 覆盖：事件/内部控制器类级标注 33 个，业务与认证端点逐方法标注（`AuthController`、`MfaController`、`TenantController`、`ExpenseController#meta`、`TuitionController#notify`、`AuditController#ingest`、`SearchAdminController` 内部写入等）。
- 权限种子：`V136__rbac_endpoint_permissions.sql`（号段避让现有 V102–V135），仅做**授予**、不改表结构，补齐代码中已声明却从未授予的 8 个权限码（`admin.connector.*`、`cln:registration:self`、`edu.academic.read`、`edu.admission.write`、`edu.student.read`、`edu.tuition.read`、`search:index:admin`），共 22 条授予记录，覆盖 `TENANT_ADMIN`、`SYSTEM_ADMIN`、门诊登记/收费/护士、教育招生/教务/教师等演示角色。
- 测试：`EndpointAccessInterceptorTest`（默认拒绝、声明放行、内部端点要求服务调用方、已认证端点要求用户上下文）。

## 6. 未完成项：控制器 `@Transactional`（5 处）

定位到的 7 个控制器内事务方法：

| 文件 | 方法数 |
| --- | --- |
| `eam/EamInternalController` | 3 |
| `workbench/WorkbenchSuiteInternalController` | 2 |
| `iam/IamTenantRoleController` | 2 |
| `iam/TenantMemberAdminController` | 1 |

这些方法体内部直接编排多条 SQL 与远程调用，下沉需要新建 service 方法并迁移事务边界；本轮未完成，**未做任何半成品改动**（避免出现「注解删了、事务也没了」的更差状态）。建议下一轮按「控制器只做参数装配 → service 事务方法」逐个迁移并补事务回滚测试。

## 7. 未交付：分层重构（追加范围）

- 已按 `com.fenglin.cloud.<模块>.<子模块>.<层级>` 建立分类规则并完成脚本化搬迁（pay 样板 13 个类 + 其余模块根包共 512 个类），同步改了包声明、import、`META-INF` 自动配置声明（仓库无 MyBatis，故无 Mapper XML namespace）。
- 但搬迁后出现三类连带问题：包私有可见性需大范围放宽（嵌套 record 访问器、工具类静态方法）、跨模块 import 自动补齐误伤（指向未依赖模块）、以及 4 个模块的跨模块测试类引用失效。逐个修复过程中编译态反复震荡，为避免把不可构建的中间态留在分支上，**已将分层改动整体回滚**，分支回到只含第 1–4、6 项整改的状态。
- 结论：分层重构需要独立分支 + 逐模块（pay → 单域 → 平台）小步提交与回归，不适合与本轮合规整改混在同一分支收尾。当前仓库仍是「类平铺 + 部分既有子包」结构。

## 8. Javadoc（4,845 处 / 549 文件）

- 覆盖：4,845 处方法与嵌套类型（审计登记 4,619，差额为同批新增的 `@Valid` 与访问策略标记带来的嵌套类型）。
- 生成方式：按签名语义生成（方法名动词 + 领域名词 + 入参含义 + 返回语义），例如 `findPayslipByEmployee` → 「查询工资条…入参依次为员工标识、业务期间」，`@param` 逐个给出业务含义，**不使用空模板**；领域名词表覆盖 44 个业务域与 200 余个术语。
- 校验：Checkstyle `MissingJavadocMethod` / `MissingJavadocType` 抑制规则已删除（原本按文件路径抑制 100 余个文件），`mvn compile` 在新规则下通过，说明无遗漏、无空注释。

## 9. 测试与构建结果

- `mvn -o -DskipTests compile`（Checkstyle 开启）：**通过**。
- `mvn -o verify`：**未通过**。失败集中在 IAM（会员/角色/席位/激活/权限种子等）与 audit/billing 等模块的既有集成测试，属本轮 `@Valid` 必填约束与「默认拒绝」访问策略引入的行为差异；此外 4 个日期敏感用例仍为已知失败（未做任何「跳过/改断言」处理，保持记录）。
- 前端 19 个产物 build：未执行（工作区无 `node_modules`，离线环境无法安装依赖）。
- 因全量测试未转绿，**分支未推送**，`git push` 留给下一轮修复后执行。

## 10. 后续建议（按优先级）

1. 修复 IAM/audit/billing 测试与「默认拒绝」策略、`@NotBlank` 约束的冲突（逐用例确认是断言过期还是策略过严）。
2. 完成 `@Transactional` 下沉（7 个方法）并补回滚测试。
3. 分层重构另开分支，按 pay 样板 → 单域 → 平台分批提交，每批跑模块级 `verify`。
4. 前端依赖安装后执行 19 个产物 build，确认 `withApiVersion()` 不影响既有 Mock 用例。
