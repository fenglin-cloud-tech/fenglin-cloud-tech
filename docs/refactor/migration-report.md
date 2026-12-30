# 结构迁移与 Java 包名统一报告

- 分支：`refactor/handbook-structure`
- 迁移提交：`cd2c786`（`refactor(structure): 按手册第 1 章迁移目录并统一 Java 包名`）
- 基线：`main` 最新提交 `4d6d44c`（本报告中的「基线」均指迁移前状态；`main` 未改动）
- 比对链接：https://github.com/fenglin-cloud-tech/fenglin-cloud-tech/compare/main...refactor/handbook-structure
- 依据：《丰麟云创 SaaS 全生命周期标准化开发执行手册》第 1 章、《丰麟云创 Java 开发手册》包名规则 `com.fenglin.cloud.业务模块.子模块.层级`
- 映射依据：`docs/refactor/migration-map.md`（先于迁移产出并提交）
- 约束遵守：只改路径、包名与引用；**未改动 HTTP 接口路径、数据库 schema 与业务逻辑**；未推送 `main`、未合并

## 1. 变更统计

| 指标 | 数值 | 说明 |
| --- | --- | --- |
| 移动目录数 | 59 | 后端 30（`backend/` + `backend/platform` + `backend/domains` + 28 模块）、前端 20（`frontend/` + `admin` + `workbench` + `shared` + 17 微应用）、基础设施 5（`infra` 及 database/images/manifests 子结构）、脚本 4（`scripts/dev`、`scripts/ci`、`scripts/ops/backup`）、配置 1（`config/env`） |
| 重命名文件数 | 2,703 | 全部经 `git mv`，历史可追溯；其中 2,461 为纯重命名，242 为「重命名 + 内容同步」 |
| 就地修改文件数 | 357 | 含 pom / Dockerfile / compose / workflow / 脚本 / 前端配置 / 文档引用 |
| 新增文件数 | 21 | 见 §4、§5 |
| 包名替换 | 151 个文件、176 处 | `com.fenglin.cloud.event` → `com.fenglin.cloud.eventbus`（Java + 自动装配 + 文档） |
| 路径/引用替换 | 约 11,000 处（+11,129 / −9,909 行） | 文档 281 个 md、29 个 csv，脚本与配置 7 个 |
| Java 文件总数 | 1,189（迁移前后一致） | 无新增/删除业务类 |

## 2. 目录迁移结果

### 2.1 后端

- `platform/*` → `backend/platform/*`：12 个模块（common、rls、eventbus、gateway、iam、tenant、suite、billing、authz、audit、integration、search）
- `domains/*` → `backend/domains/*`：16 个模块（hcm、fin、scm、crm、pm、mom、eam、grc、oac、bi、pay、cln、edu、expense、ai、workbench）
- 父 `pom.xml` 的 28 个 `<module>` 已指向新路径；28 个子模块 `relativePath` 由 `../../pom.xml` 调整为 `../../../pom.xml`
- **未新增**无实现的后端模块：手册清单中的 `tms`、`pos` 在基线中只有前端产物，本次不建空模块（列入遗留）

### 2.2 前端

- `frontend/admin`（管理端，独立部署/独立网关）、`frontend/workbench`（用户端统一工作台）、`frontend/apps/*`（17 个微应用）、`frontend/shared`（共享源码，如 `suite-catalog.js`）
- 19 个前端产物全部保留原 npm 包名（`@fl/*`）与部署 URL（`/micro/<app>/<app>-app.js`），仅目录位置变化
- 根 `package.json` 的 `workspaces` 改为 `frontend/workbench`、`frontend/admin`、`frontend/apps/*`；`package-lock.json` 由 `npm install` 重算（317 行新增 / 38 行删除）

### 2.3 部署与基础设施

- `deploy/` 保留：`docker-compose.yml`、`nginx/`、`nginx.conf`、`private/`
- 新增 `infra/`：
  - `infra/database/postgres/init.sql`（原 `deploy/postgres/init.sql`）
  - `infra/images/Dockerfile.service`、`infra/images/Dockerfile.web`（原 `deploy/Dockerfile.*`）
  - `infra/manifests/k8s/`、`infra/manifests/helm/`（原 `deploy/k8s`、`deploy/helm`）
- compose 同步：`dockerfile:` → `infra/images/*`、`MODULE:` → `backend/{platform,domains}/<模块>`、PostgreSQL 初始化挂载 → `../infra/database/postgres/init.sql`
- Dockerfile 同步：`COPY backend ./backend`（后端）、`COPY frontend ./frontend`（前端），19 个 `COPY --from=build /src/frontend/...` 产物路径全部更新
- 私有化离线包脚本 `deploy/private/build-offline-bundle.sh` 的模块清单与镜像名映射同步为 `backend/**` 与 `infra/images/Dockerfile.service`

### 2.4 脚本与配置

- `scripts/dev/`：`start-local.sh`、`stop-local.sh`、`serve-spa.mjs`（`ROOT` 由 `..` 调整为 `../..`）
- `scripts/ci/smoke-test.py`；`scripts/ops/backup/{pg-backup.sh,pg-restore.sh}`
- 保留 `scripts/{db,compliance,perf,security}/`（职责未变）
- 新增 `scripts/README.md`（职责表与常用命令）
- `.env.example` → `config/env/.env.example`；新增 `config/README.md`
- `serve-spa.mjs` 的微应用根目录改为按 `frontend/apps` 定位（工作台/管理端与微应用不同层级）
- 密钥扫描允许清单 `scripts/compliance/secret-scan-allowlist.txt` 同步脚本新路径；`collect-evidence.sh` 的模块路径解析适配 `backend/<层>/<模块>`

### 2.5 文档归档与根目录规范

- 11 份 `P*-REPORT.md` → `docs/reports/`
- 新增 `.gitattributes`、`.editorconfig`、`CHANGELOG.md`、`CONTRIBUTING.md`、`TROUBLESHOOTING.md`；增强 `.gitignore`（构建产物、运行态、密钥样例例外、IDE、Python 缓存）
- 新增顶层目录与边界说明：`sdk/`、`integrations/`、`packages/`、`monitoring/`、`logging/`、`security/`、`tenant/`、`payment/`、`support/`、`analytics/`、`statistics/`
  - `tenant/` 仅跨服务租户治理约定，**未复制** `backend/platform/tenant` 实现
  - `payment/` 仅支付对接边界说明，**未复制** `backend/domains/pay`（薪酬 payroll）代码
- README 的「目录结构」「Monorepo」章节、`docs/architecture/01-三层架构详细设计.md` 的仓库结构章节按新布局重写
- 历史留档（`docs/reports/**`）保留旧路径，不回写（见 §6）；`p9/p10/p12/p13-integration/**.patch` 已在后续清理提交中删除（补丁内容已在主干提交历史内）

## 3. Java 包名统一

### 3.1 盘点结论

- 基线 1,189 个 Java 文件（main + test）包声明**全部**为 `com.fenglin.cloud.*`；`com.fenglin.platform.*`、`com.fenglin.domain.*` 等历史前缀命中 **0** 处
- 包声明与源码目录一致性校验（脚本逐文件比对）：**0 处不匹配**
- 结论：不存在跨前缀的大规模重命名需求；本阶段的实际工作是「模块名与包名对齐 + 同步校验」

### 3.2 实际替换

| 模块 | 旧包 | 新包 | 影响 |
| --- | --- | --- | --- |
| `backend/platform/eventbus` | `com.fenglin.cloud.event` | `com.fenglin.cloud.eventbus` | 151 个 Java 文件、176 处 import/包声明；`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 同步；`HttpEventTransport` 日志级别示例同步 |

校验：`com.fenglin.cloud.event` 残留 0 处（`eventbus` 前缀不计）。

### 3.3 同步项核对

| 同步对象 | 处理结果 |
| --- | --- |
| Mapper XML namespace | 仓库无 MyBatis Mapper XML（JdbcTemplate 实现），无需改动 |
| Spring 组件扫描 | 无显式 `@ComponentScan`；各服务 `@SpringBootApplication` 位于自身包根，包名未变者不受影响；eventbus 自动装配文件已同步 |
| 配置文件 | 无以包名为键的配置项，无需改动 |
| 测试包名 | 与 main 同包根，随 `git mv` 迁移；4 处测试内的仓库相对路径已按新层级修正（见 §4.2） |
| ArchUnit 规则 | 基线无 ArchUnit 依赖与规则，本次未新增（遗留项） |
| 日志配置 | 无自定义 logback/log4j 文件；日志级别示例已随包名同步 |
| HTTP 路径 / DB schema / 业务逻辑 | 未改动 |

## 4. 构建与测试结果

### 4.1 构建

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 后端编译打包 | `mvn -B -DskipTests install` | ✅ BUILD SUCCESS（28 模块，1:24 min） |
| 前端全量构建 | `npm install && npm run build` | ✅ 19/19 产物构建成功（workbench、admin、17 微应用） |
| 脚本语法 | `bash -n` / `node --check` / `py_compile` | ✅ 通过 |
| 结构门禁 | 新增 CI job `structure`（旧目录必须消失、新目录必须存在） | ✅ 本地等价校验通过 |

### 4.2 后端单元测试

命令：`mvn -B test -Dmaven.test.failure.ignore=true`（聚合全部模块，避免首个失败中断后续模块）。

| 指标 | 结果 |
| --- | --- |
| 测试类 | 381 个（`surefire-reports` 统计，覆盖 28 个模块） |
| 用例总数 | 1,037 |
| 失败 | 4（均为 §5.1 列出的**迁移前已存在**用例，与结构迁移无关） |
| 错误 | 0 |
| 跳过 | 1 |
| Maven 结果 | `BUILD SUCCESS`（`-Dmaven.test.failure.ignore=true` 聚合全部模块） |

失败用例清单（与 `main` 基线一致）：

```
EamSmokeFlowTest.purchaseDepreciationDisposalAndVoucherEvent:103  expected: <DISPOSE> but was: <ISSUE>
GrcEventIdempotencyTest.lifecycleTransitionsPublishSingleEventEach:98  续签提醒事件按合同去重 expected: <3> but was: <2>
GrcReminderTest.expiringContractsGenerateIdempotentReminders:42  3 份合同将在 30 天内到期 expected: <3> but was: <2>
CrmRetailShiftDaycloseTest.shiftCloseAndDaycloseAggregateCash:98  $.data.openingCash expected:<500.0> but was:<0.0>
```

基线对照方法：在 `main` 的独立 worktree 中以相同系统日期执行
`mvn -B -pl domains/grc,domains/crm -am test`，上述 3 个用例同样失败；`EamSmokeFlowTest` 在基线全量测试中同样在首轮失败。因此 4 个失败均判定为**既有问题**，不计入本次迁移回归。


### 4.3 迁移引入的问题与修复

首次全量测试暴露 2 处**迁移导致**的失败（均为测试内的仓库相对路径层级未同步），已修复并回归通过：

| 测试 | 原因 | 修复 |
| --- | --- | --- |
| `SuiteCatalogLoaderTest.loadsRealIndustryContent` | `Path.of("../../industry-suites")` 按模块目录深度解析，模块下沉一层后指向 `backend/industry-suites` | 改为 `../../../industry-suites` |
| `ExpenseReportPagingContractTest.reportsEndpointDocumentedAsPagedList` | `Path.of("..","..","ecosystem",...)` 同上 | 改为三级 `..` 定位仓库根 |
| `MomCostPermissionSeedTest`（mom / iam 各一处） | 引用 `platform/iam`、`platform/suite` 的相对路径未含 `backend/` | 改为 `../../../backend/platform/...` |

修复后针对性回归：`mvn -B -pl backend/platform/tenant,backend/domains/expense,backend/platform/iam,backend/domains/mom -am test` → BUILD SUCCESS，0 失败。

## 5. 已知遗留与未覆盖项

### 5.1 迁移前已存在的失败用例（非本次引入，已在 `main` 基线复现）

以系统日期 2026-12-30 运行，以下用例在**迁移前的 `main`** 上同样失败，属日期/数据相关的脆弱断言：

| 用例 | 现象 | 说明 |
| --- | --- | --- |
| `EamSmokeFlowTest.purchaseDepreciationDisposalAndVoucherEvent` | 期望时间线末条为 `DISPOSE`，实为 `ISSUE` | 时间线按 `event_date` 排序，领用事件取系统当天，晚于用例中的报废日期 2026-12-26 |
| `GrcReminderTest.expiringContractsGenerateIdempotentReminders` | 期望 3 份合同 30 天内到期，实为 2 | 到期窗口相对系统当天计算 |
| `GrcEventIdempotencyTest.lifecycleTransitionsPublishSingleEventEach` | 续签提醒去重期望 3，实为 2 | 同上 |
| `CrmRetailShiftDaycloseTest.shiftCloseAndDaycloseAggregateCash` | `openingCash` 期望 500，实为 0 | 交班/日结依赖交易日与预置数据日期 |

建议：改为注入固定时钟（`Clock`）或按状态机终态断言，由业务负责人确认口径后单独修复；本次迁移**未修改**这些断言。

### 5.2 其他遗留

1. **`tms`、`pos` 无后端模块**：仅有 `frontend/apps/tms`、`frontend/apps/pos`；后续如建设后端，需按 `backend/domains/<module>` 新建并登记到父 pom。
2. **ArchUnit 规则缺失**：基线无 ArchUnit 依赖，包名规则目前靠评审与脚本校验；建议后续引入 `archunit-junit5` 固化「包名 = 模块名」「域不得反向依赖其他域」等规则。
3. **安全基线门禁未通过（迁移前亦未通过）**：`scripts/compliance/check-hardcoded-secrets.sh --strict` 在 `main` 与本次分支均报告 2 处（`backend/platform/integration/.../AuthHeaderFactory.java` 的 `BEGIN PRIVATE KEY` 字面量、`deploy/private/gen-values.sh` 的 `password: "$(gen 24)"`）。属既有问题，本次未改动其逻辑，仅同步了脚本路径。
4. **部署镜像未实机构建**：本环境无 Docker 守护进程，`infra/images/Dockerfile.*` 与 compose 仅做静态路径核对（COPY 源、MODULE 参数、挂载路径），未执行 `docker build`/`docker compose up`。
5. **历史文档保留旧路径**：`docs/reports/**`（11 份阶段报告）与 `p{9,10,12,13}-integration/**.patch` 为历史留档，未回写路径，避免篡改历史事实；当前路径以 `docs/refactor/migration-map.md` 为准。
6. **交付文档中的数量口径**：`docs/delivery/**` 中既有「19 个前端 / 25 个后端应用」等统计仍成立，但部分「`web/` 19 个 workspace」「`platform/` 12 模块」的表述已按新路径改写；如后续增删模块需同步刷新。

## 6. 复现与验证方式

```bash
# 结构
test ! -d platform && test ! -d domains && test ! -d web
ls backend/platform backend/domains frontend/apps

# 后端
mvn -B -DskipTests install
mvn -B test -Dmaven.test.failure.ignore=true   # 已知用例失败见 §5.1

# 前端
npm ci && npm run build                        # 19 个产物

# 本地联调（可选）
scripts/dev/start-local.sh --verify
scripts/dev/stop-local.sh
```

## 7. 回滚

本次变更全部在 `refactor/handbook-structure` 分支，未推送 `main`、未合并。推送后远端校验：`main` 仍为 `4d6d44c`，`refs/heads/refactor/handbook-structure` 为 `cd2c786`。回滚方式：

```bash
git checkout main          # 回到迁移前基线
# 或只回退本分支提交
git revert <migration-commit>
```

因目录移动均使用 `git mv`，`git log --follow` 可追溯单个文件的完整历史。
