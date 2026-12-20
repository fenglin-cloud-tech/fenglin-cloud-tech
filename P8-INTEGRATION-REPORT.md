# P8 集成报告（生态控制台 + 医疗门诊工作台 → 统一工作台单一入口）

- 基线：`7c28dcf`（main，P7 集成报告）
- 集成分支：`feat/p8-integration`（未 push，按要求仅本地提交）
- 提交数：5（2 条补丁提交 + 2 条集成提交 + 1 条本报告）
- 结论：两个补丁均无文本冲突；`web/cln` 已注册进工作台应用清单、路由与 `wb_app` 种子；前端产物 15 → **16**；全仓 `npm run build` 16 个工作区成功，15 个含测试的工作区 **169 个文件 / 942 个用例全绿**；本地冒烟 **9/9** 通过。

## 1. 提交与补丁应用

| 顺序 | 来源 | 提交 | 结果 |
| --- | --- | --- | --- |
| 0 | 基线 `main` | `7c28dcf` | 检出 `feat/p8-integration` |
| 1 | `ecosystem-web/patches/0001-feat-web.patch` | `217fd43` | `git am -3` 直接应用，28 个文件，无冲突 |
| 2 | `healthcare-web/patches/healthcare-web.patch` | `5ad26d5` | `git am -3` 直接应用，33 个文件（含根 `package.json`、`package-lock.json` 与整份 `web/cln`），无冲突 |
| 3 | 工作台/部署集成 | `b1bb322` | 本报告 §2–§4 的改动 |
| 4 | 迁移号修正 | `ef04015` | 工作台种子迁移 `V125` → `V126`（见 §2 C2） |
| 5 | 本报告 | 见 `git log` | `docs(p8)` |

两条补丁的改动集合不相交（生态补丁 = `web/admin` + `web/workbench` 源码；医疗补丁 = 根 workspaces + `web/cln`），因此**没有 Git 文本冲突**，`git am` 无 `--reject` 文件、无手工合并。

## 2. 冲突与冲突处理

文本无冲突，但存在 3 处「合入后才会炸」的语义冲突，均已处理：

- **C1 开发端口重号（5185）**：`web/cln` 补丁自带 `vite --port 5185`，与数据域 `web/bi-app`（5185，README 端口表在册）冲突，两者同时 `npm run dev` 会抢占端口并让工作台 `/apps/bi` 装载到错误的 ESM 入口。
  处理：`web/cln` 的 `dev` / `preview` / `vite.config.js` / `standalone.js` 统一改为 **5188**，`ClnAppView` 的 dev 模块地址同源对齐；README 端口表与 `scripts/start-local.sh` 同步登记。
- **C2 工作台迁移号重号（V125）**：新增的 `wb_app` 种子迁移初版为 `V125`，而 `domains/workbench/src/main/resources/db/postgresql/V125__todo_message_rls.sql` 已占用该版本；postgres profile 同时加载 `db/migration` 与 `db/postgresql`（`application-postgres.yml`），重号会导致 Flyway 启动失败。
  处理：重命名为 `V126__cln_apps.sql`（两个目录内 V126 均空闲），单独提交 `ef04015`。
- **C3 应用清单口径**：`wb_app` 应用中心按 `unit_code` 与租户权益裁剪（`WorkbenchService` 在权益存在时过滤 `unit_code != null && !units.contains(...)`）。医疗的单元为垂直行业单元（`CLN-V01/V02a/V02b/V03`，不在 47 个平台单元矩阵内）。
  处理：种子 `unit_code` 留空（与制造域 `fl-mom` 同口径），既不误隐藏入口，也不伪造单元；若后续把医疗单元并入套件目录，需同时补前端 `web/shared/suite-catalog.js` 与租户权益，属未完成项（§7）。

## 3. `web/cln` 注册进工作台

| 位置 | 改动 |
| --- | --- |
| `web/workbench/src/views/ClnAppView.vue`（新增） | ESM 宿主页：`/micro/cln/cln-app.js`（生产同源）/ `http://localhost:5188/src/micro.js`（开发）或 `VITE_CLN_APP_URL`；透传 token / apiBase / tenantId / permissions / roles / `mock`；`?tab` 变化时重挂载 |
| `web/workbench/src/router.js` | 新增 `/apps/cln`（name `cln`，`requiresTenant`），排在 `/apps/mom` 之后 |
| `web/workbench/src/constants.js` | `APP_MANIFEST_OVERRIDES['fl-cln']`（丰麟云医疗·门诊诊疗，入口 `/apps/cln?tab=overview`）；加入「前端接管可启动」名单，后端仍为 PLANNED / 未订阅时也可进入 |
| `web/workbench/src/mock/fixtures.js` | 应用清单新增 `fl-cln`（SUBSCRIBED + READY） |
| `web/workbench/src/mock/__tests__/mock-server.spec.js` | 已订阅计数 11→12、订阅后 12→13；新增「应用中心包含可启动的医疗门诊入口」用例（清单 + `launch` 返回 `/apps/cln?tab=overview`） |
| `domains/workbench/.../V126__cln_apps.sql`（新增） | `wb_app` + `wb_app_subscription` 种子（`tnt_demo` / `tnt_second`，READY + SUBSCRIBED，`sort_order` 130，`unit_code` 空） |

网关无需改动：`platform/gateway` 已存在 `cln` 路由（`/api/cln/**`、`/api/fin/medical/**` → `FL_CLN_URI`，默认 8104）。医疗页签沿用 `web/cln` 自身口径：`overview|patient|registration|visit|emr|results|charge|insurance`。

## 4. 部署与编排（15 → 16）

| 文件 | 改动 |
| --- | --- |
| `deploy/Dockerfile.web` | 新增 `COPY web/cln/dist /usr/share/nginx/html/micro/cln`；注释 15 个产物 / 13 微应用 → 16 个 / 14 微应用 |
| `deploy/nginx.conf` | 头注释与 `/micro/` 段注释同步为 14 个微应用、16 个前端；路由为通配 `location /micro/`，无需新增 server 段 |
| `deploy/docker-compose.yml` | `fl-web` 增加说明（单镜像 16 个前端），构建仍走 `deploy/Dockerfile.web`，服务定义无需新增 |
| `deploy/helm/.../templates/NOTES.txt` | `/micro/<...|cln>` 清单补 cln，「内置 15 个前端」→ 16 |
| `deploy/private/verify.sh`、`healthcheck.sh` | 前端入口清单补 `/micro/cln/cln-app.js`（verify 逐条 200 校验、healthcheck 循环含 `mount` 关键字校验），计数 15 → 16 |
| `deploy/private/build-offline-bundle.sh`、`README.md`、`VERIFICATION.md` | 镜像与验收计数 15 → 16 |
| `scripts/start-local.sh` | 新增 `fl-cln-app`（5188）静态站点与启动摘要 |
| `README.md` | 快速开始端口表补医疗门诊微应用 5188 / 服务 8104；前端入口表补 `/apps/cln` 与其页签 |

产物数量核对：`ls web/*/dist -d | wc -l` = **16**（workbench、admin + 14 个微应用，含 cln）。

## 5. 构建与测试

- `npm ci --no-audit --no-fund`：234 个包安装成功。
- `npm run build`：退出码 0，**16 个工作区全部构建成功**；`web/cln` 产物 `cln-app.js` 614.45 kB（gzip 138.14 kB）。
- 前端测试（`npm test -w <pkg>`，共 15 个含测试的工作区）：**169 个测试文件 / 942 个用例全部通过，0 失败**。

| 包 | 文件 | 用例 | 包 | 文件 | 用例 |
| --- | --- | --- | --- | --- | --- |
| `@fl/workbench` | 9 | 75 | `@fl/oac-app` | 13 | 81 |
| `@fl/admin` | 9 | 52 | `@fl/scm-app` | 10 | 56 |
| `@fl/cln-app` | 6 | 45 | `@fl/crm-app` | 14 | 79 |
| `@fl/hcm-app` | 22 | 110 | `@fl/pm-app` | 4 | 26 |
| `@fl/fin-app` | 27 | 139 | `@fl/bi-app` | 6 | 24 |
| `@fl/eam-app` | 16 | 102 | `@fl/mom-app` | 7 | 35 |
| `@fl/grc-app` | 12 | 53 | `@fl/ai-app` | 8 | 45 |
| `@fl/pay-app` | 6 | 20 | `@fl/expense-app` | — | 无 test 脚本（沿用基线） |

后端 `mvn test` **本环境无法执行**：沙箱内没有 JDK / Maven（`mvn: command not found`）。新增的 `V126__cln_apps.sql` 只做 `INSERT ... SELECT ... WHERE NOT EXISTS`，H2 / PostgreSQL 语法通用，但需在有 JDK 21 + Maven 的环境补跑 `domains/workbench` 模块测试确认（见 §7）。

## 6. 本地冒烟（mock 模式，无后端）

环境：`npm run dev -w @fl/workbench`（5173）+ `npm run dev -w @fl/cln-app`（5188），Chrome Headless + CDP 驱动，租户 `tnt_demo`、账号「周敏」，`?mock=1` 演示数据。

结果：**9/9 通过**（`p8-integration/smoke/smoke-result.json`）

| 检查 | 结果 |
| --- | --- |
| 工作台可访问（登录态生效） | PASS |
| 应用中心展示「丰麟云医疗·门诊诊疗」 | PASS |
| 已订阅计数含医疗（mock 展开后 53 个入口） | PASS |
| 医疗卡片「打开应用」可点击 | PASS |
| 点击后进入 `/apps/cln?tab=overview` | PASS |
| 医疗微应用装载成功、无「加载失败」 | PASS |
| `/apps/cln?tab=patient` 直达患者主索引 | PASS |
| 全局搜索「报销」返回命中 | PASS |
| 待办中心打开且有数据（`EXP202612010001`） | PASS |

截图：[应用中心医疗卡片](p8-integration/smoke/01b-app-center-cln.png)、[应用中心首屏](p8-integration/smoke/01-app-center.png)、[医疗总览](p8-integration/smoke/02-cln-overview.png)、[患者主索引](p8-integration/smoke/03-cln-patient.png)、[全局搜索](p8-integration/smoke/04-search.png)、[待办中心](p8-integration/smoke/05-todos.png)。

## 7. 未完成项与风险

1. **后端测试未跑**：环境无 JDK/Maven，`mvn -B test`（尤其 `domains/workbench` 迁移与 `WorkbenchAppTest`）需在构建机补跑；若 `V126` 在 Postgres profile 下与既有迁移顺序仍有异议，按 Flyway 报错顺延即可。
2. **医疗单元未进套件目录**：`web/shared/suite-catalog.js`（47 单元）与平台 `suite_unit` 仍不含 `CLN-V01/V02a/V02b/V03`、`FIN-V01a/b`；当前靠 `unit_code` 留空 + 前端接管让入口常显，医疗作为垂直套件正式售卖前需要套件清单 v2 落地与权益联动。
3. **真实模式未联调**：冒烟只覆盖 mock（沙箱无网关/数据库）。真实模式下医疗页签依赖 `fl-biz-cln`（8104）与 `cln:*` / `fin:medical:*` 权限点授予，IAM 侧角色授予未在本轮验证。
4. **私有化脚本未实跑**：`deploy/private/verify.sh`、`healthcheck.sh` 的 cln 入口只做了清单与计数同步，未在有 `fl-web` 镜像的环境实跑；Docker 镜像构建（16 产物 COPY）亦未在本机构建。
5. **README 历史段落未回改**：§13/§16 中历史 P 批次的「15 个前端」计数属当期记录，未改动；只更新了当前端口表与快速开始表。
6. **补丁导出目录未纳入版本库**：`p8-integration/patches/` 与 `p8-integration/smoke/` 为交付物（按 P7 惯例不进提交），当前处于未跟踪状态。
