# 贡献指南（CONTRIBUTING）

丰麟云创科技有限公司 · 丰麟云枢（Fenglin Cloud Hub）：企业综合管理操作系统 / 企业数字化中枢。
架构基线：**微服务中台 + 业务域产品矩阵 + 开放 API 生态**；SaaS 多租户原生，管理端与用户端分离部署，内置等保三级安全体系。

## 1. 目录约定

| 目录 | 职责 | 不允许放什么 |
| --- | --- | --- |
| `backend/platform/` | 中台服务与能力库（gateway、iam、tenant、billing、authz、audit、eventbus、rls、suite、integration、search、common） | 业务域逻辑 |
| `backend/domains/` | 业务域服务（hcm、fin、scm、crm、pm、mom、eam、grc、oac、bi、pay、cln、edu、expense、ai、workbench） | 跨域复用的中台能力 |
| `frontend/admin` | 管理端（独立部署、独立网关） | 用户端业务页面 |
| `frontend/workbench` | 用户端统一工作台（唯一入口） | 业务域实现 |
| `frontend/apps/*` | 17 个业务微应用（`/micro/<app>/<app>-app.js` 装载） | 跨应用共享逻辑（放 `frontend/shared`） |
| `deploy/` | 部署编排（compose、nginx、私有化安装/升级/回滚） | 数据库初始化 SQL、镜像定义 |
| `infra/` | 数据库初始化、基础镜像、K8s/Helm 资源清单 | 业务代码 |
| `scripts/` | 生命周期脚本（dev / ci / db / ops / security / perf / compliance） | 一次性临时脚本（放 `/tmp`） |
| `config/` | 全仓共享的非密配置基线（环境变量样例等） | 任何真实密钥 |
| `docs/` | 架构、设计、交付、合规、性能、重构文档 | 生成物 |

顶层 `sdk/`、`integrations/`、`packages/`、`monitoring/`、`logging/`、`security/`、`tenant/`、`payment/`、`support/`、`analytics/`、`statistics/` 为边界说明目录，落地实现时须在其中补充子目录与 README。

## 2. Java 包名规则

统一遵循 `com.fenglin.cloud.<业务模块>.<子模块>.<层级>`：

- 业务模块：与 Maven 模块目录一致（`hcm`、`fin`、`iam`、`eventbus` …），全小写。
- 子模块：可选，按能力域划分（`suite`、`isolation`、`mfa`、`ratelimit` …）。
- 层级：`api` / `web` / `service` / `repository` / `config` 等。
- 禁止出现 `com.fenglin.platform.*`、`com.fenglin.domain.*` 等历史前缀；新增模块必须先对齐模块名再建包。
- 包声明必须与源码目录完全一致；重命名包时必须同步 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`、Spring 组件扫描、Mapper XML namespace、测试包名与日志级别配置。

## 3. 分支与提交

- `main` 受保护，只接受经过评审的合并；禁止直接推送。
- 分支命名：`feature/<域>-<能力>`、`refactor/<主题>`、`fix/<问题>`、`docs/<主题>`。
- 提交信息遵循 Conventional Commits，scope 用模块或目录名，例如：
  - `feat(hcm): 新增招聘需求审批`
  - `refactor(structure): platform/domains 迁移至 backend/`
  - `fix(eventbus): 修正 Outbox 重试退避`
- 单次提交聚焦一件事；结构性迁移（移动/重命名）与业务变更分开提交，便于 review 与回溯。

## 4. 本地构建与测试

```bash
# 后端：编译 + 单元测试
mvn -B test

# 后端：完整校验（含打包）
mvn -B verify

# 前端：安装依赖（workspaces）
npm ci

# 前端：全量构建 19 个产物
npm run build

# 本地一键启动（含冒烟）
scripts/dev/start-local.sh --verify

# 停止
scripts/dev/stop-local.sh
```

要求：

- 提交前 `mvn -B test` 与 `npm run build` 必须通过；已知的日期相关用例问题见 `TROUBLESHOOTING.md`。
- 新增接口必须同步 `ecosystem/contracts/openapi/*.yaml`；新增事件必须同步 `ecosystem/contracts/events/` 与生产/消费两侧。
- 数据库变更必须新增 Flyway 版本化迁移（H2 与 PostgreSQL 各自目录规则见 `docs/architecture/07-数据库迁移版本规范.md`），不得修改已发布版本。

### 4.1 代码门禁（第 3 章）

| 门禁 | 命令 | 说明 |
| --- | --- | --- |
| Checkstyle | `mvn -B checkstyle:check` | 4 空格/120 列、import 分组、命名、类型 Javadoc、禁 `catch (Exception)`、禁 `System.out`；已绑定 `validate` 阶段，`mvn verify` 自动执行 |
| ArchUnit | `mvn -B test -pl backend/platform/architecture-test` | 分层依赖（platform 不得依赖 domains、域间不得互依赖）、包名、控制器注解、日志门面；须先构建其它模块 |
| 覆盖率 | `mvn -B verify -Pcoverage` | JaCoCo 采集 + 阈值校验，阈值见根 POM `coverage` profile |
| SQL / 鉴权基线 | `python3 scripts/ci/check-baselines.py` | `SELECT *` 与未显式鉴权端点只允许下降 |
| 密钥扫描 | `./scripts/compliance/check-hardcoded-secrets.sh --strict` | 已知默认口令/AccessKey/私钥模式 |
| 测试失败分类 | `python3 scripts/ci/check-test-failures.py` | 仅允许已登记的日期敏感用例失败 |

存量豁免统一登记在 `config/checkstyle/suppressions.xml` 与 `config/compliance/*.txt`，
**只减不增**：新增违规不会被豁免，必须改代码。

### 4.2 提交前钩子安装（一次性）

```bash
git config core.hooksPath githooks
```

钩子执行 `scripts/ci/pre-commit.sh`：暂存文件的行长/缩进/import/异常/日志/TODO 检查、
密钥扫描、合规基线与包名校验。紧急情况下可 `git commit --no-verify` 跳过，CI 仍会拦截。

## 5. 接口与数据标准

- HTTP 接口路径、错误码、事件名属于对外契约，变更前需与平台架构师、前端开发工程师对齐，并在 `docs/design/` 留痕。
- 多租户：所有业务表必须带 `tenant_id`，PostgreSQL 侧启用 RLS；跨租户查询必须在代码评审中显式说明。
- 等保三级：敏感字段加密、审计留痕、权限点最小化；禁止在日志中输出口令、令牌、身份证号等敏感信息。

## 6. 安全红线

- 不得提交任何真实密钥、证书、口令、连接串；本地密钥由 `scripts/dev/start-local.sh` 一次性生成并写入已忽略的 `.run/`。
- 新增外部依赖需说明许可证与版本锁定策略；国密相关实现须保留 LICENSE 与版本清单。
- 发现凭据泄露立即轮换并通知安全负责人，不得仅删除提交记录。

## 7. 提交前检查清单

- [ ] 目录与包名符合第 1、2 节规则
- [ ] `mvn -B verify -Pcoverage`、`npm run build` 通过（Checkstyle/ArchUnit/覆盖率门禁）
- [ ] 契约（OpenAPI / 事件 schema）已同步
- [ ] 无密钥、无调试残留、无大文件
- [ ] 文档中的代码路径引用已更新（本仓库路径变更频繁，见 `docs/refactor/`）
