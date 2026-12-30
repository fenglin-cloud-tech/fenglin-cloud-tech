# P10 集成报告（教育前端 + 物流前端 + 垂直套件注册 + 垂直权益落库）

- 基线：`8034f46`（main，P9 集成补丁导出提交）
- 集成分支：`feat/p10-integration`（未 push，仅本地提交）
- 提交：3 条功能提交 + 1 条报告提交 + 1 条补丁导出提交，补丁见 `p10-integration/patches/`
- 结论：四条线全部合入；全仓 Maven 测试 852 项（26 个测试模块）0 失败；`npm run build` 18 个前端包全部成功；前端测试 17 个包 1047 项全部通过；H2 冒烟 24 项全部通过（含工作台打开 edu/tms）

## 1. 补丁应用与冲突处理

按任务给定顺序应用，补丁均取自 `/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/`（基于 8034f46）。

| 顺序 | 补丁 | 文件数 | 结果 |
| --- | --- | --- | --- |
| 1 | `education-web/patches/0001-feat-edu-web-edu.patch` | 59 | 直接应用；`package.json` / `package-lock.json` 引入 `web/edu` 工作区与脚本 |
| 2 | `logistics-web/patches/0001-feat-tms-logistics-control-tower.patch` | 35 | **文本冲突 2 处**：`package.json`、`package-lock.json` 与教育线同位置（workspaces 尾项、build 脚本尾部、dev/test 脚本尾部）。其余 33 个文件直接应用 |
| 3 | `vertical-suites/patches/0001-feat-suite-14.patch` | 69 | 直接应用（套件内容包 + 平台单元目录 + 工作台/管理端套件目录） |
| 4 | `vertical-entitlements/patches/0002-feat-entitlement.patch` | 6 | 直接应用（billing V5、iam V125 与对应测试） |

### 冲突解决方式

1. **`package.json`**：保留教育线的 `web/edu`、`build -w @fl/edu-app`、`dev/test:edu`，再追加物流线的 `web/tms`、`build -w @fl/tms-app`、`dev/test:tms`，两者共存而非二选一。
2. **`package-lock.json`**：按 lockfile v3 结构手工合并三处——workspaces 数组、`node_modules/@fl/tms-app` link 条目（按字母序插在 `@fl/scm-app` 之后）、`web/tms` 包条目（插在 `web/workbench` 之前）；合并后用 `npm ci` 重新安装校验，236 个包安装成功，锁文件与 `package.json` 一致。
3. **补丁自身缺陷（非跨线冲突，已修正）**：`web/admin/src/mock/__tests__/mock-flow.spec.js` 断言套件总数为 7，而 `web/shared/suite-catalog.js` 已被同一补丁扩到 10（新增 healthcare / education / logistics），断言随之改为 10。

### 补充说明

- 首次以 `git apply --3way` 批量应用时，教育线新文件因索引无 blob 元数据回落到直接应用且未落盘，随后以 `git apply --index`（不带 3way）逐条重放，四个补丁的最终落地文件数与补丁清单一致（edu 59、tms 33，另 2 个清单文件合并处理、suites 69、entitlements 6）。
- 四条线均未改动同一业务代码文件，除上述 2 个清单文件外无代码级冲突。

## 2. 工作台应用清单、路由与 wb_app 种子

| 接入点 | 改动 |
| --- | --- |
| 路由 | `web/workbench/src/router.js` 新增 `/apps/edu`、`/apps/tms`，均要求已选租户 |
| 视图 | 新增 `EduAppView.vue` / `TmsAppView.vue`，生产态从同源 `micro/edu/edu-app.js`、`micro/tms/tms-app.js` 动态 import，开发态分别指向 5189 / 5188 的 `src/micro.js`；透传 token、apiBase、租户、用户、权限与角色 |
| 应用清单 | `web/workbench/src/constants.js` 新增 `fl-edu`（`/apps/edu?tab=admission`）与 `fl-tms`（`/apps/tms?tab=order`），并把套件物化的单元级应用 ID（`fl-edu-admission`、`fl-edu-student`、`fl-edu-academic`、`fl-scm-tms-order`、`fl-scm-tms-dispatch`、`fl-scm-tms-tracking`、`fl-scm-freight`）接管到同一微应用对应页签，未订阅/PLANNED 也按 READY 可进入 |
| 种子迁移 | 新增 `domains/workbench/src/main/resources/db/migration/V31__edu_tms_apps.sql`：`tnt_demo`、`tnt_second` 写入 `fl-edu`、`fl-tms`（`sort_order` 120/121，`domain` EDU/TMS），并写入 `SUBSCRIBED` 订阅，均带 `NOT EXISTS` 幂等保护 |
| 用例 | 工作台 `app-manifest.spec.js` 增加教育/物流接管用例；工作台后端应用清单与租户隔离断言随新增 2 个已订阅应用由 54/56 调整为 56/58（订阅后 55→57） |

## 3. 前端产物与部署面（16 → 18）

| 文件 | 改动 |
| --- | --- |
| `deploy/Dockerfile.web` | 增加 `cln`、`tms`、`edu` 三个产物拷贝，产物总数 18（工作台 + 管理端 + 16 个微应用） |
| `deploy/nginx.conf` | 注释口径同步为 16 个微应用 / 18 个前端产物（`/micro/` 已按目录通配，无需新增 location） |
| `deploy/docker-compose.yml` | `fl-web` 说明单镜像托管 18 个前端（含 cln/edu/tms），构建仍走 `Dockerfile.web` |
| `deploy/helm/.../NOTES.txt` | 内置前端数 15 → 18 |
| `deploy/private/verify.sh` | 前端入口清单新增 `/micro/cln/cln-app.js`、`/micro/edu/edu-app.js`、`/micro/tms/tms-app.js`，计数 15 → 18 |
| `deploy/private/healthcheck.sh` | 产物循环补 `cln edu tms`，计数 15 → 18 |
| `deploy/private/README.md`、`build-offline-bundle.sh`、`deploy/k8s/README.md` | 说明同步 18 个前端 |

说明：基线中 `web/cln` 已是第 16 个前端包（P9 报告“npm 16 个前端包”），但此前未进入 Web 镜像；本次与 edu/tms 一并纳入，才能与任务要求的“16 → 18”一致。

## 4. 构建与测试

### 4.1 工具链

- 环境无 JDK/Maven，使用已有工具链：Temurin JDK `21.0.13.1+2`、Maven `3.9.9`（`~/toolchain`）。
- Node `v22.23.4` / npm `10.9.9`；`npm ci` 236 个包。

### 4.2 全仓 Maven 测试

```
mvn -B -ntp test  → BUILD SUCCESS（28 个 reactor 模块，26 个含测试）
Tests run: 852, Failures: 0, Errors: 0, Skipped: 1
耗时 7m58s
```

新增/受影响的 `fl-biz-workbench`（60 项，含 V31 迁移后的应用清单与租户隔离）、`fl-mid-tenant`（`SuiteCatalogLoaderTest`）、`fl-mid-billing`（`VerticalSuitePlanTest`）、`fl-mid-iam`（`VerticalSuitePermissionSeedTest`）全部通过。

### 4.3 前端

```
npm ci                 → 236 packages，exit 0
npm run build          → 18 个包全部成功（workbench、admin 与 16 个微应用，含 cln/edu/tms）
npm run test --workspaces --if-present
                       → 17 个包、1047 项全部通过，exit 0
```

覆盖：workbench 76、admin 52、hcm 110、fin 139、eam 102、grc 53、pay 20、oac 81、scm 56、crm 79、pm 26、bi 24、mom 35、ai 45、cln 45、edu 65、tms 39（`expense-app` 无 test 脚本）。

## 5. H2 冒烟（24/24 通过）

方式：`java -jar` 启动 `fl-biz-edu:8105`、`fl-biz-scm:8094`、`fl-biz-cln:8104`、`fl-biz-workbench:8086`（H2 内存库 + Flyway 全量迁移，含新增 V31），以平台身份头（`X-FL-User/Tenant/Roles/Perms`）直连服务，脚本驱动真实 HTTP。

| 场景 | 步骤 | 结果 |
| --- | --- | --- |
| 教育报名 | 创建招生计划 → 发布 → 提交报名（合法证件号）→ 报名列表 | 通过；报名创建成功、`total>=1` |
| 物流派车轨迹 | 承运商 → 承运线路 → 运输订单 → 提交 → 确认（生成运输计划）→ 车辆 → 司机班次 → 派车单 → 指派 → 发车（生成 `scm_shipment`）→ 轨迹上报 → 轨迹查询 | 通过；派车状态 `ASSIGNED` → 发车 `IN_PROGRESS`，轨迹 `points>=1` |
| 医疗挂号 | 患者建档 → 创建号源 → 发布号源 → 挂号 → 挂号详情 | 通过；挂号状态 `REGISTERED` |
| 工作台入口 | `GET /api/workbench/apps` | 通过；`fl-edu` → `/apps/edu?tab=admission`，`fl-tms` → `/apps/tms?tab=order`，均已在已订阅清单 |

冒烟过程中修正的都是脚本问题（补 `Idempotency-Key`、补经纬度/物料编码/客户/承运商/线路、枚举取 `HIGHER_VOCATIONAL`/`BY_WEIGHT`/`TRUCK`、`version` 乐观锁透传、轨迹时间限制在补传窗口内），未发现业务代码缺陷。

## 6. 未完成项与风险

1. **文档口径未全面同步（低）**：`README.md`、`docs/design/README.md`、`docs/design-any/*` 仍写“15 个前端（13 个微应用）”，`deploy/private/VERIFICATION.md` 为历史验收记录未改；本次仅同步了部署/私有化说明。建议后续统一刷新为 18 个前端（16 个微应用）。
2. **网关权益白名单未登记 `/api/edu`（中，沿用 P9）**：`fl.gateway.entitlement.routes` 仍无 `/api/edu`，鉴权由域内 `@RequirePermission("edu:*")` 承担；垂直权益补丁只落库套餐单元与权限种子，未扩网关白名单。
3. **套件物化入口未做安装级冒烟（中）**：`fl-edu-*`、`fl-scm-tms-*`、`fl-scm-freight` 的清单接管已实现并有前端用例，但本次冒烟通过 V31 种子验证入口，未走“装 education/logistics 套件 → MATERIALIZE_APPS → 工作台可见”端到端链路。
4. **未做实机容器/K8s 验证（中）**：环境无 docker/helm，`Dockerfile.web`、compose、Helm 仅做静态改动与文本核对，未执行 `docker compose up`/`helm template`。
5. **医疗前端入口未纳入工作台路由（低，超出本次范围）**：`web/cln` 已进镜像与私有化校验，但工作台仍无 `/apps/cln` 路由，沿用 P9 现状。
6. **后台服务端口/健康检查未新增变化（无）**：edu(8105)、scm(8094)、cln(8104)、workbench(8086) 在 P9 已接入 compose/Helm/start-local，本次未改动。
