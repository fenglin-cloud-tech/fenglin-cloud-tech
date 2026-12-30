# 仓库结构迁移映射表（旧 → 新）

> 依据：《丰麟云创 SaaS 全生命周期标准化开发执行手册》第 1 章（工程目录标准）、《丰麟云创 Java 开发手册》包名规则 `com.fenglin.cloud.业务模块.子模块.层级`。
> 分支：`refactor/handbook-structure`；基线：`main` 最新提交。
> 本文档先于迁移提交，作为迁移执行的唯一路径依据；迁移完成后由 `migration-report.md` 记录实际结果。

## 0. 迁移原则

1. **只移动、不改写**：目录迁移一律用 `git mv`，保留文件历史；不修改 HTTP 接口路径、数据库 schema 与业务逻辑。
2. **单一事实来源**：每个后端模块在 Maven 中只有一条路径（`backend/**`），每个前端产物在 npm workspaces 中只有一条路径（`frontend/**`）。
3. **职责边界**：`deploy/` 只放编排（compose/nginx/私有化安装）；`infra/` 放数据库初始化、基础镜像与资源清单；`config/` 放全仓共享的非密配置基线；`scripts/` 按生命周期阶段（dev / ci / db / ops / security / perf / compliance）分目录。
4. **不重复实现**：新增的根级 `tenant/`、`payment/` 只放跨服务治理配置与集成边界说明；租户服务实现仍在 `backend/platform/tenant`，薪酬（payroll）仍在 `backend/domains/pay`，支付对接边界由根级 `payment/` 说明，二者不互相复制代码。
5. **可构建可测试**：每一步迁移后都要通过后端 `mvn test` 与前端 19 个产物 `npm run build`。

## 1. 后端目录（platform / domains → backend）

共 28 个 Maven 模块（12 个平台模块 + 16 个业务域模块）。

### 1.1 平台中台模块 `platform/*` → `backend/platform/*`

| 旧路径 | 新路径 | Maven artifactId | 包根 |
| --- | --- | --- | --- |
| `platform/common` | `backend/platform/common` | `fl-common` | `com.fenglin.cloud.common` |
| `platform/rls` | `backend/platform/rls` | `fl-rls` | `com.fenglin.cloud.rls` |
| `platform/eventbus` | `backend/platform/eventbus` | `fl-eventbus` | `com.fenglin.cloud.eventbus`（见 3.1） |
| `platform/gateway` | `backend/platform/gateway` | `fl-gateway` | `com.fenglin.cloud.gateway` |
| `platform/iam` | `backend/platform/iam` | `fl-mid-iam` | `com.fenglin.cloud.iam` |
| `platform/tenant` | `backend/platform/tenant` | `fl-mid-tenant` | `com.fenglin.cloud.tenant` |
| `platform/suite` | `backend/platform/suite` | `fl-mid-suite` | `com.fenglin.cloud.suite` |
| `platform/billing` | `backend/platform/billing` | `fl-mid-billing` | `com.fenglin.cloud.billing` |
| `platform/authz` | `backend/platform/authz` | `fl-mid-authz` | `com.fenglin.cloud.authz` |
| `platform/audit` | `backend/platform/audit` | `fl-mid-audit` | `com.fenglin.cloud.audit` |
| `platform/integration` | `backend/platform/integration` | `fl-mid-integration` | `com.fenglin.cloud.integration` |
| `platform/search` | `backend/platform/search` | `fl-mid-search` | `com.fenglin.cloud.search` |

### 1.2 业务域模块 `domains/*` → `backend/domains/*`

| 旧路径 | 新路径 | Maven artifactId | 包根 |
| --- | --- | --- | --- |
| `domains/hcm` | `backend/domains/hcm` | `fl-biz-hcm` | `com.fenglin.cloud.hcm` |
| `domains/fin` | `backend/domains/fin` | `fl-biz-fin` | `com.fenglin.cloud.fin` |
| `domains/scm` | `backend/domains/scm` | `fl-biz-scm` | `com.fenglin.cloud.scm` |
| `domains/crm` | `backend/domains/crm` | `fl-biz-crm` | `com.fenglin.cloud.crm` |
| `domains/pm` | `backend/domains/pm` | `fl-biz-pm` | `com.fenglin.cloud.pm` |
| `domains/mom` | `backend/domains/mom` | `fl-biz-mom` | `com.fenglin.cloud.mom` |
| `domains/eam` | `backend/domains/eam` | `fl-biz-eam` | `com.fenglin.cloud.eam` |
| `domains/grc` | `backend/domains/grc` | `fl-biz-grc` | `com.fenglin.cloud.grc` |
| `domains/oac` | `backend/domains/oac` | `fl-biz-oac` | `com.fenglin.cloud.oac` |
| `domains/bi` | `backend/domains/bi` | `fl-biz-bi` | `com.fenglin.cloud.bi` |
| `domains/pay` | `backend/domains/pay` | `fl-biz-pay` | `com.fenglin.cloud.pay`（薪酬 payroll，非支付） |
| `domains/cln` | `backend/domains/cln` | `fl-biz-cln` | `com.fenglin.cloud.cln` |
| `domains/edu` | `backend/domains/edu` | `fl-biz-edu` | `com.fenglin.cloud.edu` |
| `domains/expense` | `backend/domains/expense` | `fl-biz-expense` | `com.fenglin.cloud.expense` |
| `domains/ai` | `backend/domains/ai` | `fl-biz-ai` | `com.fenglin.cloud.ai` |
| `domains/workbench` | `backend/domains/workbench` | `fl-biz-workbench` | `com.fenglin.cloud.workbench` |

> 说明：手册列举的 `tms`、`pos` 在当前基线中**没有后端模块**，只有前端微应用（`frontend/apps/tms`、`frontend/apps/pos`），本次不新建无实现的后端空模块，作为遗留项写入报告。基线中存在但手册清单未列出的 `expense`、`ai`、`workbench` 一并迁入 `backend/domains`，不删除。

## 2. 前端目录（web/* → frontend/*）

19 个前端产物 = 1 个工作台 + 1 个管理端 + 17 个业务微应用；`web/shared` 为跨端共享目录，随迁至 `frontend/shared`。

| 旧路径 | 新路径 | npm 包名 |
| --- | --- | --- |
| `web/workbench` | `frontend/workbench` | `@fl/workbench` |
| `web/admin` | `frontend/admin` | `@fl/admin` |
| `web/expense-app` | `frontend/apps/expense-app` | `@fl/expense-app` |
| `web/hcm-app` | `frontend/apps/hcm-app` | `@fl/hcm-app` |
| `web/fin-app` | `frontend/apps/fin-app` | `@fl/fin-app` |
| `web/eam-app` | `frontend/apps/eam-app` | `@fl/eam-app` |
| `web/grc-app` | `frontend/apps/grc-app` | `@fl/grc-app` |
| `web/pay-app` | `frontend/apps/pay-app` | `@fl/pay-app` |
| `web/oac-app` | `frontend/apps/oac-app` | `@fl/oac-app` |
| `web/scm-app` | `frontend/apps/scm-app` | `@fl/scm-app` |
| `web/crm-app` | `frontend/apps/crm-app` | `@fl/crm-app` |
| `web/pm-app` | `frontend/apps/pm-app` | `@fl/pm-app` |
| `web/bi-app` | `frontend/apps/bi-app` | `@fl/bi-app` |
| `web/mom-app` | `frontend/apps/mom-app` | `@fl/mom-app` |
| `web/ai-app` | `frontend/apps/ai-app` | `@fl/ai-app` |
| `web/cln` | `frontend/apps/cln` | `@fl/cln-app` |
| `web/edu` | `frontend/apps/edu` | `@fl/edu-app` |
| `web/tms` | `frontend/apps/tms` | `@fl/tms-app` |
| `web/pos` | `frontend/apps/pos` | `@fl/pos-app` |
| `web/shared` | `frontend/shared` | 非 npm 包，跨端共享源码 |

> 管理端（`frontend/admin`）独立部署、独立网关；工作台（`frontend/workbench`）作为用户端唯一入口，17 个微应用按 `/micro/<app>/<app>-app.js` 装载。目录调整不改变构建产物名与部署 URL。

## 3. 部署与基础设施（deploy / infra）

`deploy/` 保留部署编排；`infra/` 承载数据库初始化、基础镜像与资源清单。

| 旧路径 | 新路径 | 说明 |
| --- | --- | --- |
| `deploy/docker-compose.yml` | `deploy/docker-compose.yml`（不变） | 编排入口；内部 MODULE / dockerfile 路径同步 |
| `deploy/nginx/`、`deploy/nginx.conf` | 不变 | 静态站点与反代模板 |
| `deploy/private/` | 不变 | 私有化安装/升级/回滚脚本 |
| `deploy/postgres/init.sql` | `infra/database/postgres/init.sql` | 数据库初始化 |
| `deploy/Dockerfile.service` | `infra/images/Dockerfile.service` | 后端基础镜像 |
| `deploy/Dockerfile.web` | `infra/images/Dockerfile.web` | 前端基础镜像（19 产物） |
| `deploy/k8s/` | `infra/manifests/k8s/` | 资源清单 |
| `deploy/helm/` | `infra/manifests/helm/` | 资源清单（Helm Chart） |

## 4. 脚本与配置（scripts / config）

| 旧路径 | 新路径 | 职责 |
| --- | --- | --- |
| `scripts/start-local.sh` | `scripts/dev/start-local.sh` | 本地一键启动 |
| `scripts/stop-local.sh` | `scripts/dev/stop-local.sh` | 本地停止 |
| `scripts/serve-spa.mjs` | `scripts/dev/serve-spa.mjs` | 本地 SPA/微应用静态服务 |
| `scripts/smoke-test.py` | `scripts/ci/smoke-test.py` | 冒烟与 CI 校验入口 |
| `scripts/backup/` | `scripts/ops/backup/` | 运维备份/恢复 |
| `scripts/db/` | 不变 | 数据库运维 |
| `scripts/compliance/` | 不变 | 合规取证与校验 |
| `scripts/perf/` | 不变 | 性能压测 |
| `scripts/security/` | 不变 | 安全检查 |
| `.env.example` | `config/env/.env.example` | 全仓共享的非密环境变量样例 |

> `scripts/README.md`、`config/README.md` 说明各目录职责边界，避免脚本再次在根目录散落。

## 5. 新增顶层目录（仅 README 与边界说明，不含实现）

| 新目录 | 职责 | 边界 |
| --- | --- | --- |
| `sdk/` | 开放 API SDK（多语言）与版本化产物说明 | 不复制服务端代码 |
| `integrations/` | 第三方系统集成适配说明与契约样例 | 运行时连接器仍在 `backend/platform/integration` |
| `packages/` | 跨端共享包（前端组件库、契约类型、工具库） | 与 `frontend/shared` 区分：后者为现有前端共享源码 |
| `monitoring/` | 指标、告警、SLO 看板配置 | 不含部署编排（在 `deploy/`、`infra/`） |
| `logging/` | 日志规范、采集与落盘策略 | 不含业务日志实现 |
| `security/` | 等保三级安全基线与密钥/证书治理说明 | 代码实现仍在 `backend/platform/{iam,authz,audit}` |
| `tenant/` | 跨服务租户治理配置与文档 | **不重复实现**租户服务（在 `backend/platform/tenant`） |
| `payment/` | 支付通道对接边界与契约说明 | **不复制薪酬代码**（在 `backend/domains/pay`） |
| `support/` | 客服/工单/服务台支撑能力说明 | 不含实现 |
| `analytics/` | 分析域能力编排说明 | 与 `statistics/` 区分：前者为分析能力，后者为统计口径 |
| `statistics/` | 统计指标口径与数据资产登记 | 不重复 BI 实现（在 `backend/domains/bi`） |

## 6. 根目录文件

| 旧路径 | 新路径 | 说明 |
| --- | --- | --- |
| `P5-INTEGRATION-REPORT.md` … `P46-P2-COMPLETE-REPORT.md`（11 份） | `docs/reports/` 同名文件 | 阶段报告归档 |
| — | `.gitattributes` | 换行与二进制规则 |
| — | `.editorconfig` | 缩进/编码统一 |
| — | `CHANGELOG.md` | 变更记录 |
| — | `CONTRIBUTING.md` | 分支/提交/构建/包名规范 |
| — | `TROUBLESHOOTING.md` | 常见构建与运行问题 |
| `.gitignore` | `.gitignore`（增强） | 补充构建产物、日志、IDE、临时目录 |

## 7. Java 包名映射

### 7.1 盘点结论

基线 1189 个 Java 文件（main + test）的包声明全部已是 `com.fenglin.cloud.*`，**未发现** `com.fenglin.platform.*`、`com.fenglin.domain.*` 等历史前缀；包声明与源码目录 100% 一致（0 处不匹配）。因此本阶段不存在跨前缀的大规模重命名。

### 7.2 需要对齐的包

| 模块 | 旧包 | 新包 | 原因 |
| --- | --- | --- | --- |
| `backend/platform/eventbus` | `com.fenglin.cloud.event` | `com.fenglin.cloud.eventbus` | 包名与业务模块（`eventbus` / `fl-eventbus`）不一致，违反 `com.fenglin.cloud.<业务模块>...` |

### 7.3 同步项

| 同步对象 | 现状 | 处理 |
| --- | --- | --- |
| Mapper XML namespace | 仓库无 MyBatis Mapper XML（JdbcTemplate 实现） | 无需改动，报告中留证 |
| Spring 组件扫描 | 无显式 `@ComponentScan`；各服务 `@SpringBootApplication` 位于自身包根 | 包名变更后自动生效；`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 同步类名 |
| 配置文件（yml/properties） | 无以包名做键的配置 | 无需改动 |
| 测试包名 | 与 main 同包根 | 随 `git mv` 与包声明同步 |
| ArchUnit 规则 | 基线无 ArchUnit 依赖与规则 | 本次不新增（避免引入未评审规则），遗留项记录 |
| 日志配置 | 无 logback/log4j 自定义文件 | 无需改动 |
| HTTP 路径 / DB schema / 业务逻辑 | — | **不改动** |

## 8. 引用同步清单（迁移后必须逐项核对）

1. 父 `pom.xml` 的 `<modules>` 与各子模块 `pom.xml` 的 `<relativePath>`。
2. `deploy/docker-compose.yml`：`dockerfile:`、`MODULE:`、`postgres/init.sql` 挂载路径。
3. `infra/images/Dockerfile.service`（COPY 上下文）、`infra/images/Dockerfile.web`（COPY 19 产物）。
4. `.github/workflows/ci.yml`：脚本路径、前端构建路径。
5. `scripts/dev/start-local.sh`、`stop-local.sh`、`serve-spa.mjs` 中的 `ROOT` 与目录常量。
6. 根 `package.json` 的 `workspaces` 与 `build` 脚本；`package-lock.json`（`npm install` 重算）。
7. 前端 `vite.config.js` 代理与 `index.html` 资源引用（本次不改 URL）。
8. `.dockerignore`、`.gitignore`。
9. 文档内的代码路径引用（README、docs/**、industry-suites/**、交付文档）。
10. 平台中台与业务域代码注释中的路径引用（前端 constants 等）。
