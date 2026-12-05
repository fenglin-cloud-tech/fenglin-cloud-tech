# 丰麟云枢（Fenglin Cloud Hub）

丰麟云创科技有限公司企业云平台单仓（Monorepo），包含平台底座、8 个业务域产品、后端微服务、前端应用、数据库迁移、部署配置与交付文档。

当前仓库已不是纯文档仓：后端为 Maven 多模块工程，前端为 pnpm workspace，数据库变更由 Flyway 迁移模块统一管理。按当前提交统计，仓库包含 56 个后端 Maven 模块、22 个 Java 服务、1 个 Node 实时协同服务、10 个数据库迁移模块、8 个业务域 bootstrap 模块，以及 3 个前端应用和 8 个前端共享包。

## 1. 项目定位与产品域

丰麟云枢是面向企业的一体化云平台。平台底座提供统一身份、租户、权限、网关、流程、消息、文件、审计、搜索、开放平台、报表、低代码、AI 中台与主数据能力；8 个业务域产品在同一底座上按域独立建库、独立部署。

| 产品 / 域 | 定位与主要能力 | 后端服务 | 数据库 | 交付文档目录 |
|---|---|---|---|---|
| 平台底座（丰麟云枢） | 网关、认证、身份权限、租户、工作流、消息、文件、审计、搜索、开放平台、报表、低代码、AI 中台、主数据 | 多个平台服务，见第 3 节 | `fenglin_hub`、`fenglin_mdm` | [00_丰麟云枢平台总纲_fenglin-cloud-Hub](丰麟云创科技有限公司项目文档/00_丰麟云枢平台总纲_fenglin-cloud-Hub) |
| 云客（CRM） | 线索、客户、商机、报价、合同与回款计划 | `fenglin-crm-service` | `fenglin_crm` | [01_丰麟云销_fenglin-cloud-CRM](丰麟云创科技有限公司项目文档/01_丰麟云销_fenglin-cloud-CRM) |
| 云协 | IM、文档、日历、会议、OKR、审批、工作台、ONA | `fenglin-collab-service`、`fenglin-collab-rt` | `fenglin_collab` | [02_丰麟云协_fenglin-cloud-Collaborate](丰麟云创科技有限公司项目文档/02_丰麟云协_fenglin-cloud-Collaborate) |
| 云才 | 组织人事、招聘、入转调离、培训、活水、敬业度、OKR、创新 | `fenglin-talent-service` | `fenglin_talent` | [03_丰麟云才_fenglin-cloud-Talent](丰麟云创科技有限公司项目文档/03_丰麟云才_fenglin-cloud-Talent) |
| 云财 | 业财一体、项目成本、固定资产 / IT 资产、ESG 与双碳 | `fenglin-finance-service` | `fenglin_finance` | [04_丰麟云财_fenglin-cloud-Finance](丰麟云创科技有限公司项目文档/04_丰麟云财_fenglin-cloud-Finance) |
| 云研 | 需求、迭代、看板、任务、缺陷、测试、代码、流水线、发布与效能度量 | `fenglin-rnd-service` | `fenglin_devops` | [05_丰麟云研_fenglin-cloud-DevOps](丰麟云创科技有限公司项目文档/05_丰麟云研_fenglin-cloud-DevOps) |
| 云服 | 工单、SLA、服务目录、知识库、CSAT、资产、低代码、流程挖掘、RPA | `fenglin-service-service` | `fenglin_service` | [06_丰麟云服_fenglin-cloud-Service](丰麟云创科技有限公司项目文档/06_丰麟云服_fenglin-cloud-Service) |
| 云法 | 合同模板、合同、用印、签署、存证、履约、DLP | `fenglin-legal-service` | `fenglin_legal` | [07_丰麟云法_fenglin-cloud-Legal](丰麟云创科技有限公司项目文档/07_丰麟云法_fenglin-cloud-Legal) |
| 云智 | 知识库 / RAG 业务侧、Copilot / Agent 编排、BI 分析 | `fenglin-intelligence-service` | `fenglin_intelligence` | [08_丰麟云智_fenglin-cloud-Intelligence](丰麟云创科技有限公司项目文档/08_丰麟云智_fenglin-cloud-Intelligence) |

> 云客（CRM）在交付文档中沿用“丰麟云销”名称，目录与文档编号仍为 `01_丰麟云销_fenglin-cloud-CRM`。

## 2. 技术栈与架构分层

### 2.1 技术栈

| 层次 | 选型与版本 |
|---|---|
| 后端语言 / 构建 | Java 17、Maven 3.9+，聚合工程 `backend/pom.xml` |
| 后端框架 | Spring Boot 3.2.12、Spring Cloud 2023.0.3、Spring Cloud Alibaba 2023.0.1.2 |
| 数据访问 | MyBatis-Plus 3.5.7（`mybatis-plus-spring-boot3-starter`） |
| 数据库 / 迁移 | PostgreSQL 15.8、Flyway 10.17.0、PostgreSQL JDBC 42.7.4 |
| 工作流 | Flowable 7.0.1（仅 `fenglin-workflow-service` 持有引擎） |
| 接口文档 | springdoc-openapi 2.3.0 |
| 对象存储 | MinIO Java SDK 8.5.14 |
| 令牌 / 加密 | Nimbus JOSE + JWT 9.37.3 |
| 前端运行时 | Node.js 20、pnpm 9.15.0 |
| 前端框架 | Vue 3.4.38、TypeScript 5.5.4、Vite 5.4.11 |
| 前端 UI / 状态 | Element Plus 2.8.8、Pinia 2.2.4、Vue Router 4.4.5 |
| 实时协同 | TipTap 2.27.3、Yjs 13.6.20、Hocuspocus 2.15.3 |

本地中间件由 Docker Compose 提供：

| 组件 | 版本 / 端口 | 用途 |
|---|---|---|
| PostgreSQL | 15.8-alpine，`5432` | 平台库、主数据库与 8 个业务域库 |
| Redis | 7.2-alpine，`6379` | 网关权限缓存、消息 / 协同在线状态、开放平台配额等 |
| Nacos | 2.3.2，`8848`（gRPC `9848`） | 基础设施预留；当前网关 `discovery.locator.enabled=false`，路由使用静态 URI |
| Kafka | 3.6.2，`9092` | 基础设施预留；消息 starter 基于 Spring Kafka |
| Elasticsearch | 8.11.4，`9201` | 搜索服务索引与检索 |
| MinIO | 2025.5.24，API `9000`、控制台 `9001` | 文件服务与审计归档对象存储 |

### 2.2 架构分层

1. **前端接入层**：`frontend/apps` 下管理端、员工端、开发者门户，统一通过 Vite 代理访问网关 `18080`。
2. **网关层**：`fenglin-gateway` 负责路由、JWT 校验、权限解析、限流、灰度、WebSocket 协议升级与跨租户访问审计。
3. **基础中台**：`fenglin-auth-service`、`fenglin-iam-service`、`fenglin-tenant-service`，提供认证、身份权限与租户能力。
4. **能力中台**：工作流、消息、文件、审计、搜索、开放平台、报表、低代码、AI 中台、主数据服务。
5. **业务域层**：云客、云协、云才、云财、云研、云服、云法、云智 8 个领域服务，各自持有独立数据库。
6. **公共基座**：`fenglin-common-*` 与 `fenglin-starter-*` 提供 Web、租户、MyBatis、加密、安全、审计、MQ、幂等、测试与可观测性封装；`fenglin-dependencies-bom` 统一版本基线。
7. **数据层**：PostgreSQL 一域一库，Flyway 迁移模块独立持有 DDL；Redis、Elasticsearch、MinIO 作为共享中间件。

## 3. backend 服务模块

后端根聚合工程为 [backend/pom.xml](backend/pom.xml)，下设 `fenglin-dependencies-bom`、`fenglin-common`、`fenglin-starter`、`platform` 四个模块组。

### 3.1 平台底座服务

| 模块 | 端口 | 职责 |
|---|---|---|
| `fenglin-gateway` | 18080 | 边缘网关：路由、JWT、权限缓存、限流、灰度、WebSocket 升级、跨租户审计 |
| `fenglin-auth-service` | 18081 | SSO / OIDC、JWKS、令牌签发与吊销、MFA、平台运维身份与写授权 |
| `fenglin-iam-service` | 18082 | 用户、角色、权限、菜单、字典、参数、组织 |
| `fenglin-tenant-service` | 18083 | 租户管理与平台租户运维 |
| `fenglin-workflow-service` | 18084 | 流程中心，基于 Flowable 的流程定义、任务与回调 |
| `fenglin-message-service` | 18085 | 站内信、消息中心、WebSocket 推送、消息管理 |
| `fenglin-file-service` | 18086 | 文件上传下载、对象存储、文件管理 |
| `fenglin-audit-service` | 18087 | 审计日志、审计链、保留策略、归档与分区维护 |
| `fenglin-search-service` | 18088 | 统一搜索、索引任务、混合检索与分析 |
| `fenglin-openapi-service` | 18091 | 开放平台应用、API Key、签名、配额、调用日志、沙箱与门户 |
| `fenglin-report-service` | 18092 | 报表、数据集、指标、看板与导出 |
| `fenglin-lowcode-service` | 18093 | 低代码应用、数据与运行时 |
| `fenglin-ai-service` | 18094 | 平台 AI 中台：RAG、混合检索、护栏、模型网关、计量与提示词 |
| `fenglin-mdm-service` | 18110 | 统一往来单位主数据：编码、归一化判重、别名、合并 / 撤销 |

### 3.2 业务域服务

| 模块 | 端口 | 职责 |
|---|---|---|
| `fenglin-crm-service` | 18095 | 云客（CRM）：线索、客户、商机、报价、合同、回款 |
| `fenglin-collab-service` | 18096 | 云协：IM、文档、日历、会议、OKR、审批、工作台、ONA |
| `fenglin-talent-service` | 18097 | 云才：组织人事、招聘、入转调离、培训、活水、敬业度、OKR、创新 |
| `fenglin-finance-service` | 18098 | 云财：业财一体、项目成本、固定资产 / IT 资产、ESG 与双碳 |
| `fenglin-rnd-service` | 18099 | 云研：需求、迭代、看板、任务、缺陷、测试、代码、流水线、发布、效能 |
| `fenglin-service-service` | 18100 | 云服：工单、SLA、服务目录、知识库、CSAT、资产、低代码、流程挖掘、RPA |
| `fenglin-legal-service` | 18101 | 云法：合同模板、合同、用印、签署、存证、履约、DLP |
| `fenglin-intelligence-service` | 18102 | 云智：知识库 / RAG 业务侧、Copilot / Agent 编排、BI |
| `fenglin-collab-rt` | 18120 | 云协二期独立 Node 实时协同服务（Hocuspocus + Yjs），仅处理协议与房间 |

所有 Java 服务均暴露 `/actuator/health`、`/actuator/prometheus`（网关健康检查默认不把 Redis 状态作为 DOWN 条件）。

### 3.3 公共基座

- `fenglin-dependencies-bom`：统一 Spring Boot、Spring Cloud、MyBatis-Plus、Flyway、Flowable、MinIO、内嵌 PostgreSQL 等版本，业务域不得自行升级。
- `fenglin-common-*`：`core`、`web`、`tenant`、`mybatis`、`crypto`、`security`、`audit`、`mq`、`idempotent`、`test`。
- `fenglin-starter-*`：`web`、`mybatis`、`security`、`mq`、`observability`。

### 3.4 迁移模块与 bootstrap 模块

- **迁移模块**：`fenglin-hub-migrations`、`fenglin-crm-migrations`、`fenglin-collab-migrations`、`fenglin-talent-migrations`、`fenglin-finance-migrations`、`fenglin-mdm-migrations`、`fenglin-rnd-migrations`、`fenglin-service-migrations`、`fenglin-legal-migrations`、`fenglin-intelligence-migrations`。
- **bootstrap 模块**：`fenglin-crm-bootstrap`、`fenglin-collab-bootstrap`、`fenglin-talent-bootstrap`、`fenglin-finance-bootstrap`、`fenglin-rnd-bootstrap`、`fenglin-service-bootstrap`、`fenglin-legal-bootstrap`、`fenglin-intelligence-bootstrap`。它们向平台库 `fenglin_hub` 写入权限点与字典项，使用独立 Flyway history，需在平台库迁移之后执行。

## 4. frontend 的 apps 与 packages

前端根目录为 [frontend](frontend)，使用 pnpm workspace（`frontend/pnpm-workspace.yaml`）。

### 4.1 apps

| 应用 | 包名 | 开发端口 | 定位 |
|---|---|---|---|
| `admin-ui` | `@fenglin/admin-ui` | 5173 | 管理端：平台治理、租户、IAM、流程、消息、文件、审计、搜索、开放平台、报表、低代码、AI，以及各业务域管理页面 |
| `portal-ui` | `@fenglin/portal-ui` | 5174 | 员工 / 用户端：我的工作台、CRM 个人视图、消息、文档、日程、会议、审批、云才 / 云财 / 云研 / 云服 / 云法 / 云智等员工页面 |
| `developer-portal` | `@fenglin/developer-portal` | 5175 | 开发者门户：我的应用、应用详情、调用日志、配额与用量、接口文档、接入指引 |

三个应用均将 `/api`、`/ws` 代理到网关；`admin-ui` 额外代理 `/actuator` 与 `/.well-known`，`developer-portal` 额外代理 `/openapi`。

### 4.2 packages

| 包 | 作用 |
|---|---|
| `@fenglin/api-client` | 统一 HTTP 客户端、按域拆分的 API 模块（CRM、协同、云才、云财、云研、云服、云智、云法、MDM） |
| `@fenglin/auth` | 访问令牌、刷新令牌、ID 令牌、用户信息与租户选择的本地存取 |
| `@fenglin/charts` | 图表组件（当前包含 `BarChart`） |
| `@fenglin/design-tokens` | 设计令牌、主题 CSS（`float`、`float-compact`） |
| `@fenglin/lowcode-runtime` | 低代码运行时 |
| `@fenglin/shared` | 共享类型与工具 |
| `@fenglin/ui-admin` | 管理端组件与权限指令，含 `IdInput`、富文本、审批字段、页面头部、统计卡等 |
| `@fenglin/ui-portal` | 用户端布局与门户组件 |

`frontend/domains/platform` 目前为预留目录（仅 `.gitkeep`），业务页面主要位于各 app 的 `src/views`。

## 5. 运行环境要求

- JDK 17（CI 使用 Temurin 17）。
- Maven 3.9+。
- Node.js 20.x。
- pnpm 9.15.0（`frontend/package.json` 已声明 `packageManager`）。
- Docker Desktop 与 Docker Compose（用于本地 PostgreSQL、Redis、Nacos、Kafka、Elasticsearch、MinIO 与 Flyway 容器）。
- Windows 本地启动脚本使用 PowerShell；`scripts/check-flyway-naming.sh` 需要 Bash，CI 在 Ubuntu 上执行。
- 本地端口需可用：`5432`、`6379`、`8848`、`9848`、`9092`、`9000`、`9001`、`9201`、`18080`～`18102`、`18110`、`18120`、`5173`～`5175`。

## 6. 本地启动方式

### 6.1 构建后端

在仓库根目录执行：

```powershell
mvn -f backend/pom.xml clean package -DskipTests
```

启动脚本按以下路径查找 jar：

```text
backend/platform/<module>/target/<module>-0.1.0-SNAPSHOT.jar
```

### 6.2 启动中间件与数据库迁移

只启动中间件：

```powershell
.\scripts\setup-local.ps1
```

该脚本等价于执行：

```powershell
docker compose -f deploy\compose\docker-compose.yml up -d
```

默认中间件地址：

| 组件 | 地址 / 账号 |
|---|---|
| PostgreSQL | `localhost:5432`，初始库 `fenglin_hub`，用户 `fenglin`，密码 `fenglin_dev` |
| Redis | `localhost:6379` |
| Nacos | `http://localhost:8848/nacos` |
| Kafka | `localhost:9092` |
| Elasticsearch | `http://localhost:9201` |
| MinIO API / 控制台 | `http://localhost:9000` / `http://localhost:9001`，`minioadmin` / `minioadmin123` |

### 6.3 一键启动后端与网关

```powershell
.\scripts\start-local.ps1
```

脚本按以下顺序执行：

1. 检查并启动 Compose 中间件（已监听则跳过）。
2. 依次对 10 个数据库执行 Flyway 迁移。
3. 按“基础中台 → 能力中台 → 业务域与开放平台 → 网关”的顺序启动 22 个 Java 服务。
4. 对每个服务轮询 `http://127.0.0.1:<port>/actuator/health`。

常用参数：

```powershell
.\scripts\start-local.ps1 -SkipInfra      # 中间件已在运行
.\scripts\start-local.ps1 -SkipMigrate    # 跳过 Flyway
.\scripts\start-local.ps1 -WaitSec 120    # 单服务健康检查超时
.\scripts\start-local.ps1 -KeepAlive      # 启动器保持挂起
.\scripts\start-local.ps1 -Stop           # 只停止本仓库 jar 启动的 Java 服务
```

停止中间件：

```powershell
docker compose -f deploy\compose\docker-compose.yml down
```

### 6.4 启动前端

```powershell
cd frontend
pnpm install
pnpm dev
```

也可以单独启动：

```powershell
pnpm dev:admin       # http://localhost:5173
pnpm dev:portal      # http://localhost:5174
pnpm dev:developer   # http://localhost:5175
```

前端默认把请求代理到 `http://localhost:18080`；如需改网关地址，设置环境变量 `FENGLIN_GATEWAY`。网关健康检查地址为 `http://localhost:18080/actuator/health`。

### 6.5 启动云协实时协同服务

`scripts/start-local.ps1` 不包含 Node 版实时协同服务。需要云协文档多人实时编辑时，单独启动：

```powershell
cd backend\collab-rt
npm install
npm start
```

该服务默认监听 `18120`，网关将 `/ws/collab/v1/rt` 转发到该端口。开发环境未设置 `FENGLIN_RT_TICKET_SECRET`、`FENGLIN_RT_INTERNAL_TOKEN` 时使用本地默认值；生产环境必须显式注入这两个变量。

## 7. 数据库与 Flyway 迁移

### 7.1 数据库与迁移模块

每个数据库只有一个 Flyway 迁移所有者；业务服务配置中 `spring.flyway.enabled=false`，迁移由独立模块或发布流程执行。

| 数据库 | 迁移模块 | 迁移目录 | 当前 SQL 数 |
|---|---|---|---|
| `fenglin_hub` | `fenglin-hub-migrations` | `src/main/resources/db/migration` | 59 |
| `fenglin_crm` | `fenglin-crm-migrations` | `src/main/resources/db/crm-migration` | 14 |
| `fenglin_collab` | `fenglin-collab-migrations` | `src/main/resources/db/collab-migration` | 18 |
| `fenglin_talent` | `fenglin-talent-migrations` | `src/main/resources/db/talent-migration` | 18 |
| `fenglin_finance` | `fenglin-finance-migrations` | `src/main/resources/db/finance-migration` | 23 |
| `fenglin_devops` | `fenglin-rnd-migrations` | `src/main/resources/db/rnd-migration` | 22 |
| `fenglin_service` | `fenglin-service-migrations` | `src/main/resources/db/service-migration` | 17 |
| `fenglin_legal` | `fenglin-legal-migrations` | `src/main/resources/db/legal-migration` | 15 |
| `fenglin_intelligence` | `fenglin-intelligence-migrations` | `src/main/resources/db/intelligence-migration` | 11 |
| `fenglin_mdm` | `fenglin-mdm-migrations` | `src/main/resources/db/mdm-migration` | 3 |

### 7.2 本地迁移执行方式

`scripts/start-local.ps1` 使用 `flyway/flyway:10.17.0` 容器执行迁移，核心参数为：

- `-url=jdbc:postgresql://host.docker.internal:5432/<db>`
- `-schemas=<db>`、`-defaultSchema=<db>`
- `-locations=filesystem:/flyway/sql`
- `-mixed=true`、`-postgresql.transactional.lock=false`
- 连接用户 `fenglin` / `fenglin_dev`

### 7.3 迁移命名与校验

迁移文件统一命名为：

```text
V<version>__<snake_case_description>.sql
```

例如 `V1_0_0__init_hub_schema.sql`。禁止 `V1.0.13` 这类点号版本。CI 使用 [scripts/check-flyway-naming.sh](scripts/check-flyway-naming.sh) 校验 `fenglin-hub-migrations` 目录的命名。

### 7.4 bootstrap 前置数据

8 个 `*-bootstrap` 模块向平台库 `fenglin_hub` 写入权限点与字典项，使用各自的 Flyway history（例如 `crm_bootstrap_history`），并通过 `flyway-maven-plugin` 执行。发布顺序为：先执行 `fenglin-hub-migrations`，再执行对应 bootstrap 模块。

### 7.5 数据库角色与 RLS

- 应用连接使用 `SET ROLE fl_app` 或 `SET ROLE fl_<domain>_app`，以确保 RLS 生效。
- [db/roles/001_roles.sql](db/roles/001_roles.sql) 创建应用角色与平台角色。
- [db/roles/002_login_roles.sql](db/roles/002_login_roles.sql) 创建 9 个数据库登录角色（含平台库 `fenglin_hub`），密码从环境变量读取，不写入仓库。
- `db/seed` 当前为预留目录。

## 8. 测试与校验命令

后端 CI 主流程（排除依赖外部中间件的集成测试）：

```powershell
mvn -B -T 4 -f backend/pom.xml clean install -Dtest='!FileFlowIntegrationTest,!SearchIntegrationTest,!OpenApiIntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false
```

外部集成测试（需要 MinIO、Redis、Elasticsearch）：

```powershell
mvn -B -T 4 -f backend/pom.xml -Dtest='FileFlowIntegrationTest,SearchIntegrationTest,OpenApiIntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false test
```

Flyway 命名校验：

```bash
bash scripts/check-flyway-naming.sh
```

前端类型检查与雪花 ID 精度检查：

```powershell
cd frontend
pnpm typecheck
pnpm lint:id-precision
```

公共 Web 能力校验：

```powershell
.\scripts\verify-common-web.ps1 -Root .
```

后端测试位于各模块 `src/test`，使用 JUnit 5；迁移与 RLS 相关测试使用内嵌 PostgreSQL 15。CI 配置见 [.github/workflows/ci.yml](.github/workflows/ci.yml)。

## 9. 目录结构说明

```text
fenglin-cloud-tech/
├── backend/                          # 后端 Maven 聚合工程
│   ├── pom.xml                       # 根聚合 POM
│   ├── fenglin-dependencies-bom/     # 统一版本基线
│   ├── fenglin-common/               # 公共能力模块（10 个）
│   ├── fenglin-starter/              # Spring Boot starter（5 个）
│   ├── contracts/                    # 跨服务契约目录（events、hub，预留）
│   ├── collab-rt/                    # 云协实时协同 Node 服务
│   └── platform/                     # 平台与业务域模块（40 个）
│       ├── fenglin-hub-migrations/   # 平台库迁移
│       ├── *-migrations/             # 业务域 / MDM 迁移
│       ├── *-bootstrap/              # 业务域权限点与字典 bootstrap
│       ├── fenglin-gateway/          # 网关
│       └── *-service/                # 平台与业务域服务
├── frontend/                         # 前端 pnpm workspace
│   ├── apps/                         # admin-ui、portal-ui、developer-portal
│   ├── packages/                     # api-client、auth、charts、design-tokens、lowcode-runtime、shared、ui-admin、ui-portal
│   ├── domains/platform/             # 预留领域目录
│   ├── scripts/                      # 前端校验脚本
│   ├── package.json                  # workspace 脚本
│   └── pnpm-workspace.yaml
├── db/                               # 数据库角色与种子目录
│   ├── roles/                        # 角色与登录角色 SQL、应用脚本
│   └── seed/                         # 预留种子目录
├── deploy/                           # 部署与运行配置
│   ├── compose/                      # 本地中间件 Compose
│   ├── k8s/                          # K8s base / jobs / overlays
│   ├── nginx/                        # 入口请求头配置
│   ├── public-proxy/                 # 公网代理 Node 服务
│   ├── argocd/ helm/ docker/ observability/  # 预留部署目录
├── scripts/                          # 本地与 CI 脚本
├── .github/workflows/ci.yml          # CI 流水线
├── 丰麟云创科技有限公司项目文档/        # 产品交付文档基线
├── 建设方案/                          # 0→1 建设方案
├── work/                             # 批次验证留证与运行产物
├── 2026-11-15/                       # 按日期归档的整改与验证记录
└── 2026-12-02/                       # 按日期归档的实时协同、OPEN-06 二期记录
```

`work/` 与日期目录用于保存批次验证证据和运行日志，不是服务运行所必需的代码目录。

## 10. 已有文档索引

### 10.1 产品交付文档

`丰麟云创科技有限公司项目文档` 当前共 114 份 Markdown 文档：00 平台总纲 14 份，01～08 每个业务域 12 份，另有 4 份跨产品文档。

每个业务域按 12 类标准文档组织：

1. 项目需求规格说明书（SRS）
2. 架构设计文档
3. 数据库设计文档
4. 模块详细功能与工作流设计
5. 接口文档
6. UI/UX 设计规范
7. 测试用例文档
8. 性能测试报告
9. 安全评估报告
10. 部署运维手册
11. 用户操作手册
12. 系统管理员手册

| 文档 | 说明 |
|---|---|
| [00 平台总纲](丰麟云创科技有限公司项目文档/00_丰麟云枢平台总纲_fenglin-cloud-Hub) | 平台需求、架构、数据库、接口、部署、平台总体规范与统一标准、令牌瘦身设计等 14 份 |
| [01 云销 / CRM](丰麟云创科技有限公司项目文档/01_丰麟云销_fenglin-cloud-CRM) | 云客（CRM）业务域 12 份标准文档 |
| [02 云协](丰麟云创科技有限公司项目文档/02_丰麟云协_fenglin-cloud-Collaborate) | 云协业务域 12 份标准文档 |
| [03 云才](丰麟云创科技有限公司项目文档/03_丰麟云才_fenglin-cloud-Talent) | 云才业务域 12 份标准文档 |
| [04 云财](丰麟云创科技有限公司项目文档/04_丰麟云财_fenglin-cloud-Finance) | 云财业务域 12 份标准文档 |
| [05 云研](丰麟云创科技有限公司项目文档/05_丰麟云研_fenglin-cloud-DevOps) | 云研业务域 12 份标准文档 |
| [06 云服](丰麟云创科技有限公司项目文档/06_丰麟云服_fenglin-cloud-Service) | 云服业务域 12 份标准文档 |
| [07 云法](丰麟云创科技有限公司项目文档/07_丰麟云法_fenglin-cloud-Legal) | 云法业务域 12 份标准文档 |
| [08 云智](丰麟云创科技有限公司项目文档/08_丰麟云智_fenglin-cloud-Intelligence) | 云智业务域 12 份标准文档 |

### 10.2 跨产品与专项文档

| 文档 | 说明 |
|---|---|
| [99 跨产品缺口总账](丰麟云创科技有限公司项目文档/99_跨产品缺口总账_v1.md) | 按产品归拢缺口、影响分级、修复状态与批次复核记录 |
| [99 运维记录](丰麟云创科技有限公司项目文档/99_运维记录_v1.md) | 本地联调数据修正与环境运维记录 |
| [OPEN-06 全局超管设计方案](丰麟云创科技有限公司项目文档/OPEN-06_全局超管设计方案_v1.md) | 全局超管 / 跨租户治理方案与现状分析 |
| [9 产品交付文档校验报告](丰麟云创科技有限公司项目文档/丰麟云枢_9产品交付文档校验报告.md) | 9 个产品交付文档的完整性、一致性、可实施性校验结论 |
| [丰麟云枢 0→1 建设方案](建设方案/丰麟云枢_0到1建设方案_v1.md) | 技术基线、服务拆分、阶段划分、任务清单与风险 |

### 10.3 验证留证

| 内容 | 位置 |
|---|---|
| 审计保留 / 归档 / 月分区退役验证 | [work/p2-4/EVIDENCE.md](work/p2-4/EVIDENCE.md) |
| 2026-11-15 高优缺陷修复、后端缺失项核验、雪花 ID 修复等 | [2026-11-15/ledger-highfix/outputs](2026-11-15/ledger-highfix/outputs) |
| 2026-12-02 云协实时协同二期、OPEN-06 二期 MFA / 超管任命验证 | [2026-12-02](2026-12-02) |

## 11. 分支与协作

- 默认分支：`main`。
- 代码与文档变更通过分支 + 合并请求（MR/PR）提交，保留评审记录。
- 提交信息建议使用 `feat(模块): 说明`、`fix(模块): 说明`、`docs(产品): 说明` 等格式。
- 禁止提交密钥、证书、`.env`、`application-local.*` 等敏感文件，具体见 [.gitignore](.gitignore)。
