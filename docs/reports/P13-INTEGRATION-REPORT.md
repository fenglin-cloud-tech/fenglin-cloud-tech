# P13 集成报告（零售 POS 前端 + 成本与施工前端 + P0 套件登记）

- 基线：`7d8c0cc`（main）
- 集成分支：`feat/p13-integration`（仅本地提交，未 push）
- 集成提交：`bd61e26 feat(p13): 集成零售 POS 前端、成本与施工前端、P0 套件登记并接入工作台与交付链路`
- 深链修复提交：`3c04830 fix(p13): CRM-V01/V02/V03 深链统一到 /apps/pos?tab=pos|omni|promo`
- 导出补丁：`p13-integration/patches/0001-feat-p13-integration.patch`（148 个文件）、`0002-fix-pos-deep-links.patch`（11 个文件），均已在干净 `7d8c0cc` 上按序 `git apply --check` 通过
- 结论：三条线全部合入，**补丁间无文本冲突（0 处）**；`web/pos` 已注册进工作台应用中心（`PosAppView`、`/apps/pos`、`fl-pos` 清单、`wb_app` `V33` 种子）；交付链路（Dockerfile.web / nginx / compose / Helm / 私有化校验与离线包脚本）前端由 18 增至 19（微应用 17）；全仓 `mvn test` 964 项 0 失败（1 项因缺 PostgreSQL 连接串跳过）；`npm run build` 19 个前端产物全部成功；18 个前端工作区 196 个测试文件全部通过；H2 冒烟 15 项全部通过，另校验平台单元目录恰为 66 个；CRM-V01/V02/V03 套件深链已统一为 `/apps/pos?tab=pos|omni|promo`。

## 1. 补丁应用与冲突处理

按任务给定顺序应用，补丁取自 `/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/`（均基于 `7d8c0cc`）。

| 顺序 | 补丁 | 变更文件 | 结果 |
| --- | --- | --- | --- |
| 1 | `retail-pos-web/patches/0001-feat-retail-pos-web.patch` | 62 | 直接应用（`web/pos` 完整微应用：收银台 / 促销分摊 / 全渠道履约 / 门店库存、6 个测试文件、根 `package.json` 与 `package-lock.json`） |
| 2 | `cost-construction-web/patches/0001-feat-web.patch` | 37 | 直接应用（`web/mom-app` 成本标准/收集/卷积/结算/差异视图与 mock 传输，`web/pm-app` 施工清单/WBS 进度/计量/分包视图与 mock 传输） |
| 3 | `p0-suite-update/patches/0001-feat-p0-suite-P0-CRM-V01-V03-MOM-V01-PM-V01.patch` | 33 | 直接应用（4 个行业套件内容、行业矩阵文档、`platform/suite` 单元与权限目录、`platform/tenant` 单元目录、`platform/billing` `V6` 套餐单元、admin/workbench 套件目录与用例） |

### 冲突核对

- 三个补丁的 `diff --git` 文件集合两两求交为空（脚本比对无重复文件），不存在同一 hunk 插入点竞争，`git apply --3way` **零冲突**。
- 工作区无 `.rej` / `.orig` 残留；`git status` 与三条补丁清单合计一致（132 个补丁文件），叠加本次工作台与部署改动后集成提交共 148 个文件（+23876 / −345）。

## 2. 迁移号核对

| 模块 | 本次新增 | 基线（7d8c0cc）最大号 | 结论 |
| --- | --- | --- | --- |
| 工作台（`domains/workbench/.../db/migration`） | `V33__pos_app.sql`（本次新增） | `V32__cln_app.sql` | 唯一，接续 V32 |
| 计费（`platform/billing/.../db/migration`） | `V6__p0_suite_plan_units.sql`（P0 套件登记补丁） | `V5__vertical_suite_plan_units.sql` | 唯一，接续 V5 |
| IAM（`platform/iam/.../db/migration`） | 无 | `V33__eam_facility_permissions.sql` | 与工作台 V33 分属不同服务、独立 Flyway 目录，互不影响 |

全仓按目录做 `V*` 重名检查：各服务目录内无重复编号。

## 3. 工作台应用中心接入（fl-pos）

| 改动 | 文件 | 说明 |
| --- | --- | --- |
| 微应用装载视图 | `web/workbench/src/views/PosAppView.vue`（新增） | 复用工作台登录态、租户上下文与权限/角色，透传 `mock`、`tab`、`sub`；生产态从 `/micro/pos/pos-app.js` 装载，开发态 `http://localhost:5190/src/micro.js`，可用 `VITE_POS_APP_URL` 覆盖；页签切换时重挂载 |
| 路由 | `web/workbench/src/router.js` | 新增 `/apps/pos`（`requiresTenant`） |
| 应用清单 | `web/workbench/src/constants.js` | 新增 `fl-pos` 覆盖（名称「丰麟云零售·门店收银」、入口 `/apps/pos?tab=pos`）及 `fl-crm-pos/fl-crm-omni/fl-crm-promo` 单元覆盖（分别 `?tab=pos|omni|promo`），并入前端接管名单，后端 `PLANNED` / 未订阅时也接管为 `READY`；`web/workbench/src/__tests__/app-manifest.spec.js` 增加对应用例 |
| 种子迁移 | `domains/workbench/src/main/resources/db/migration/V33__pos_app.sql`（新增） | 为 `tnt_demo`、`tnt_second` 预置 `wb_app` 与 `wb_app_subscription`（`SUBSCRIBED`、`READY`、`sort_order=123`），开箱可见零售入口 |
| 计数用例 | `WorkbenchAppTest`、`WorkbenchTenantIsolationTest` | 订阅数 / 清单数随种子同步（57/59 → 58/60；订阅动作后 58 → 59） |
| 套件深链 | `SuiteUnits.java`、`web/shared/suite-catalog.js`、`industry-suites/retail-chain/{suite,menus}.yaml` | CRM-V01/V02/V03 入口统一为 `/apps/pos?tab=pos|omni|promo`（POS 微应用内 `tab=pos` 归一化为 `cashier`）；行业菜单子项同步映射到 POS 有效页签（workstation/stores/orders/channels/promotions/pricing） |

## 4. 交付链路接入（前端 18 → 19，微应用 16 → 17）

| 区域 | 改动 |
| --- | --- |
| `deploy/Dockerfile.web` | 新增 `COPY web/pos/dist → /usr/share/nginx/html/micro/pos`，注释更新为 19 个前端 / 17 个微应用 |
| `deploy/nginx.conf` | 注释与 `/micro/` 说明同步为 17 个微应用、19 个产物（路由规则本身为通配，无需新增 location） |
| `deploy/docker-compose.yml` | `fl-web` 说明更新为 19 个前端（含 pos） |
| `deploy/helm/.../templates/NOTES.txt` | 微应用同源入口列表补 `cln/edu/tms/pos`，Web 组件说明改为 19 个前端（Helm 仍为单 Web 镜像，Deployment/Service 无需变更） |
| `deploy/private/verify.sh` | 验收入口由 18 改为 19，新增 `/micro/pos/pos-app.js` |
| `deploy/private/healthcheck.sh` | 微应用探测循环补 `pos`，说明改为 19 个前端产物 |
| `deploy/private/build-offline-bundle.sh` | 构建说明改为 19 个前端，离线包 `manifest.json` 的 `frontends/microApps` 由滞后的 15/13 校正为 19/17 |
| `deploy/private/VERIFICATION.md`、`deploy/k8s/README.md` | 交付说明与入口清单同步为 19 个前端、17 个微应用，并补充 pos 入口复核行 |

## 5. 构建与测试

### 5.1 工具链

- Temurin JDK `21.0.13.1+2`、Maven `3.9.9`（`~/tools` 临时工具链，不入库）
- Node `v22.23.4` / npm `10.9.9`，`npm ci` 安装 237 个包

### 5.2 全仓 Maven

```
mvn -B -DskipTests install   # 29 模块 BUILD SUCCESS（02:34）
mvn -B test                  # 29 模块 BUILD SUCCESS（07:48）
```

| 指标 | 结果 |
| --- | --- |
| 模块 | 29（全部 SUCCESS） |
| 用例总数 | 964 |
| 失败 / 错误 | 0 / 0 |
| 跳过 | 1（`WorkbenchIdempotencyPostgresTest`，基线既有：未提供 `-Dfl.it.pg.url` 时跳过 PostgreSQL aborted 事务语义验证，与本次无关） |

### 5.3 前端构建

```
npm run build   # 19 个前端产物全部 ✓ built
```

工作台、管理端与 17 个微应用（新增 `@fl/pos-app` → `pos-app.js`）构建全部成功，`web/pos/dist/pos-app.js` 正常产出。

### 5.4 前端测试

18 个带 `test` 脚本的前端工作区逐一 `vitest run`，**196 个测试文件全部通过**：

| 工作区 | 测试文件 | 工作区 | 测试文件 |
| --- | --- | --- | --- |
| admin | 9 | mom-app | 10 |
| ai-app | 8 | oac-app | 13 |
| bi-app | 6 | pay-app | 6 |
| cln | 6 | pm-app | 6 |
| crm-app | 14 | pos | 6 |
| eam-app | 16 | scm-app | 10 |
| edu | 9 | tms | 7 |
| fin-app | 27 | workbench | 9 |
| grc-app | 12 | hcm-app | 22 |

`pos` 71 项（含支付弹窗、演示数据烟囱与 `tab=pos` 别名用例）、`workbench` 78 项（含 `fl-pos` 与 POS 单元清单接管用例）、`admin` 52 项全部通过。`expense-app` 无 `test` 脚本（基线既有）。

### 5.5 深链修复后回归

```
npm run test -w @fl/pos-app     # 6 文件 71 项通过（新增 tab=pos 别名用例）
npm run test -w @fl/workbench   # 9 文件 78 项通过
npm run test -w @fl/admin       # 9 文件 52 项通过
npm run build                   # 19 个前端产物全部成功
mvn -B -pl platform/tenant,platform/billing \
  -Dtest='SuiteCatalogLoaderTest,SuiteInstallLifecycleTest,TenantProvisioningTest,P6ProvisioningSmokeTest,VerticalSuitePlanTest' test   # 16 项通过
mvn -B -pl domains/workbench test   # 60 项通过（1 项 PostgreSQL 用例跳过）
```

## 6. H2 冒烟

以 H2 内存库（`MODE=PostgreSQL` + Flyway 全量迁移 + MockMvc 真实 HTTP 链路）执行，只挑四条集成链路相关用例：

```
mvn -B -pl domains/crm,domains/mom,domains/fin,domains/pm,platform/tenant \
  -Dtest='CrmRetailPosPaymentTest,CrmRetailPosRefundTest,MomCostRollupTest,MomCostSettlementTest,FinMomCostVoucherTest,PmConstructionMeasurementTest,SuiteCatalogLoaderTest' \
  -DfailIfNoSpecifiedTests=false test
```

| 流程 | 覆盖用例 | 冒烟要点 | 结果 |
| --- | --- | --- | --- |
| POS 收银支付退货 | `CrmRetailPosPaymentTest`(3)、`CrmRetailPosRefundTest`(1) | 开单+聚合支付落单、重复支付重放幂等且新支付被拒、超付被拒且不扣库存；退货按促销分摊冲正净额并原子恢复库存与销量 | 4/4 通过 |
| 制造成本核算 | `MomCostRollupTest`(1)、`MomCostSettlementTest`(1)、`FinMomCostVoucherTest`(1) | 多级 BOM 成本卷积并按料/工/费还原要素；跨期在制品结转、差异分析与结算批次落库；`fl.mom.cost.settled.v1` 被 FIN 幂等消费并生成借贷平衡凭证 | 3/3 通过 |
| 施工计量 | `PmConstructionMeasurementTest`(6) | 清单量不超合同额、同期间计量单唯一且只审批一次、超量/累计超量被拒、产值按已审批计量聚合 | 6/6 通过 |
| 套件加载与单元目录 | `SuiteCatalogLoaderTest`(2) + `SuiteUnits` 直接校验 | 真实内容包加载 10 个可安装套件（含 retail-chain 的 CRM-V01/V02/V03）；平台单元目录 `SuiteUnits.all()` 恰为 **66** 个（47 通用 + 19 垂直），`CRM-V01` 映射 `fl-crm-pos` | 2/2 通过，66/66 单元 |

合计 15 项用例，0 失败 0 错误；四条链路闭环成立。

## 7. 未完成项与风险

1. **部署链路仅做文件级接入**：沙箱无 Docker / Kubernetes 守护进程，未真实构建 `fl-web` 镜像，也未在 K8s 执行 `verify.sh` / `healthcheck.sh`；仅完成构建脚本、nginx、compose、Helm NOTES 与校验入口的一致性修改与静态核对。上线前需在交付环境跑一次 19 入口验收。
2. **PostgreSQL RLS 未做真实库回归**：与 P12 一致，H2 不执行 PG 方言 RLS；`WorkbenchIdempotencyPostgresTest` 因缺 `-Dfl.it.pg.url` 跳过。
3. **POS 视图无独立单测**：`PosAppView.vue` 与其他 `*AppView.vue` 一致，由工作台清单用例与构建覆盖，未单独编写组件测试。
4. **未开 PR**：按任务要求直接快进 `main`，未开 PR。

## 8. 提交与复现

- 分支：`feat/p13-integration`（基于 `7d8c0cc`）
- 集成提交：`bd61e26`
- 深链修复提交：`3c04830`
- 报告与补丁导出提交：本分支 HEAD
- 补丁导出（已在干净 `7d8c0cc` 上按序 `git apply --check` 通过）：
  - `p13-integration/patches/0001-feat-p13-integration.patch`（148 个文件）
  - `p13-integration/patches/0002-fix-pos-deep-links.patch`（11 个文件）

```bash
git checkout -b feat/p13-integration 7d8c0cc
git am p13-integration/patches/0001-feat-p13-integration.patch
git am p13-integration/patches/0002-fix-pos-deep-links.patch
```
