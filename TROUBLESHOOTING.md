# 故障排查（TROUBLESHOOTING）

适用于结构迁移后的仓库（`backend/` + `frontend/` + `infra/` 布局）。旧路径（`platform/`、`domains/`、`web/`）已不存在，若命令或脚本仍引用旧路径，请先按 `docs/refactor/migration-map.md` 对照修正。

## 1. 构建环境

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `java: command not found` / `mvn: command not found` | PATH 未包含 JDK/Maven | 安装 JDK 21 与 Maven 3.9+，设置 `JAVA_HOME` 并把 `$JAVA_HOME/bin`、Maven `bin` 加入 PATH |
| `invalid target release: 21` | JDK 版本低于 21 | 切换 `JAVA_HOME` 到 JDK 21 后重新构建 |
| 依赖下载失败 / 超时 | 无外网或镜像不可用 | 配置 `~/.m2/settings.xml` 镜像或使用离线仓库；企业内网走制品库代理 |

## 2. 后端构建与测试

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `Child module ... does not exist` | 父 `pom.xml` 的 `<modules>` 仍指向旧路径 | 统一为 `backend/platform/*`、`backend/domains/*` |
| `Non-resolvable parent POM` | 子模块 `relativePath` 层级不对 | 子模块在 `backend/<层>/<模块>`，`relativePath` 应为 `../../../pom.xml` |
| `Could not find artifact fl-common` | 未先安装同仓能力库 | 在根目录执行 `mvn -B install -DskipTests`，或使用 `-pl <module> -am` |
| 循环依赖 / 类找不到 | 包名重命名后未同步 import 或自动装配 | 检查 `com.fenglin.cloud.*` import、`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`、`META-INF/spring.factories` |
| 测试报 `expected: <DISPOSE> but was: <ISSUE>`（`EamSmokeFlowTest`） | **已知且与迁移无关**：固定资产时间线按 `event_date, created_at, id` 排序，用例断言最后一条为「报废」，但「领用」事件日期取系统当天；当系统日期晚于用例中的报废日期（2026-12-26）时必然失败 | 属日期相关脆弱用例，需业务侧确认断言口径（建议改为按状态机终态断言或固定时钟）；不影响编译与其他模块测试。可用 `-Dmaven.test.failure.ignore=true` 查看全量测试结果 |
| PostgreSQL profile 测试失败 | 未启动 PostgreSQL 或库不存在 | 参考 `infra/database/postgres/init.sql` 建库，注入 `FL_DB_*` 后加 `-Dspring.profiles.active=postgres` |

## 3. 前端构建

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `No workspaces found` / 找不到 `@fl/hcm-app` | `package.json` 的 `workspaces` 仍指向 `frontend/*`，或未重新生成 lock | 确认 `workspaces` 为 `frontend/workbench`、`frontend/admin`、`frontend/apps/*`，执行 `npm install` 重算 `package-lock.json` |
| `npm ci` 报 lock 与 package.json 不一致 | 迁移后未更新 lock | 本地 `npm install --no-audit --no-fund` 后提交新的 `package-lock.json` |
| `vite: not found` | 依赖未安装 | 根目录 `npm ci`（workspaces 统一安装） |
| 微应用 404（`/micro/<app>/<app>-app.js`） | dist 目录未构建或静态服务根目录不对 | `npm run build` 确认 19 个产物；本地用 `scripts/dev/start-local.sh` 或 `node scripts/dev/serve-spa.mjs <dist> <port>` |
| 本地页面接口 404 | 网关未启动或代理目标不对 | 先启动网关（8080 用户端 / 8090 管理端），检查 `vite.config.js` 的 `server.proxy` |

## 4. 部署与编排

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `docker compose build` 报找不到 Dockerfile | compose 的 `dockerfile:` 仍指向 `deploy/Dockerfile.*` | 镜像定义已移至 `infra/images/`，compose 路径应为 `infra/images/Dockerfile.service`、`infra/images/Dockerfile.web` |
| 构建上下文缺少源码 | `infra/images/Dockerfile.service` 的 COPY 路径未更新 | 应为 `COPY backend ./backend`；`Dockerfile.web` 为 `COPY frontend ./frontend` |
| PostgreSQL 初始化脚本未执行 | compose 挂载路径错误 | 应为 `../infra/database/postgres/init.sql`（相对 `deploy/docker-compose.yml`） |
| K8s/Helm 清单找不到 | 清单已迁至 `infra/manifests/{k8s,helm}` | 更新发布流水线与文档中的路径 |

## 5. 本地运行

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 端口被占用（8080/5173/5432…） | 已有实例或代理占用 | `scripts/dev/stop-local.sh`；或用 `FL_*_PORT` 环境变量覆盖端口 |
| 服务启动即退出，日志提示缺少密钥 | 生产/私有化必须显式注入密钥 | 本地直接使用 `scripts/dev/start-local.sh`（自动生成一次性密钥）；生产注入 `FL_JWT_SECRET`、`FL_CRYPTO_SALT`、`FL_DB_PASSWORD` 等 |
| Flyway 校验失败（checksum mismatch） | 改动过已发布迁移 | 禁止修改历史版本；按 `docs/architecture/07-数据库迁移版本规范.md` 新增版本，必要时用 `scripts/db/repair-flyway-history.sh` |
| 演示账号无法登录 | 口令为一次性随机值 | 查看 `.run/local-credentials.env`（已 gitignore，仅本机） |

## 6. 文档与脚本引用

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 文档里的脚本路径执行失败 | 路径已按职责迁移 | `start-local.sh`、`stop-local.sh`、`serve-spa.mjs` 在 `scripts/dev/`；`smoke-test.py` 在 `scripts/ci/`；备份脚本在 `scripts/ops/backup/` |
| 环境变量样例找不到 | 已归位到 `config/env/.env.example` | 复制为本地 `.env` 并填入本地值，切勿提交真实密钥 |
| 历史报告中路径与仓库不一致 | `docs/reports/` 与 `p*-integration/` 为历史留档 | 以当前仓库结构与本文件所在分支为准，历史文档不做路径回写 |

## 7. 仍然无法定位

1. 收集：`mvn -B -e <goal>` 或 `npm run build --workspaces --if-present` 的完整输出、`.run/logs/*.log`、`git log --oneline -5`。
2. 确认当前分支与提交：`git symbolic-ref --short HEAD`、`git rev-parse --short HEAD`。
3. 携带上述信息联系平台架构师或后端负责人；涉及契约（接口路径、事件名、字段）变更时同步前端开发工程师。
