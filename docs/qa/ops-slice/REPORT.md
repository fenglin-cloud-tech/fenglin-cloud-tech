# 运营类分片 · 真实浏览器测试报告

- 仓库：`fenglin-cloud-tech`（fenglin-cloud-hub）
- 基线：`82a0603`（main）
- 分片：运营类（工作台登录/租户/入口 + hcm + scm + crm + pm）
- 执行日期：2026-12-20
- 结论：**52 条用例全部通过（52/52）**；发现 3 个缺陷均已修复并在真实浏览器复测通过；另有 5 项环境/种子/套件缺口记入待补齐清册。
- 代码变更：仅本地工作区，未提交、未 push。

## 1. 环境与准备

| 项 | 值 |
|---|---|
| 浏览器 | Google Chrome 157.0.8103.38（Playwright 1.66.1 驱动，真实浏览器，非 mock） |
| 运行时 | OpenJDK 21.0.13.1 / Maven 3.9.9 / Node 22.23.4 |
| 后端 | 网关 8080、IAM 8081、租户 8082、工作台 8086、hcm **18087**、scm 8094、crm 8095、pm 8096；辅助：billing 8100（单元权益快照）、admin 网关 8090（安装套件） |
| 前端 | 工作台 5173、hcm-app 5176、scm-app 5182、crm-app 5183、pm-app 5184 |
| 数据 | 各服务默认 H2 内存库；演示租户 `tnt_demo`，已安装 `education` + `retail-chain` 行业套件以生成单元权益 |
| 账号 | `hradmin` / `hrmanager` / `zhangsan` / `lisi` / `tenantadmin` / `platformadmin`，一次性口令在 `.run/local-credentials.env`（不入库） |

启动方式：按 `scripts/start-local.sh` 的密钥与 H2 约定，仅启动上述 8 个必需服务 + billing（权益依赖），未启动全量 25 个服务。8087 被沙箱 browser-ctrl 占用，hcm 改用 18087 并通过 `FL_HCM_URI` 注入网关路由。

## 2. 用例统计

| 模块 | 用例数 | 通过 | 失败 | 截图 |
|---|---:|---:|---:|---:|
| A 工作台（登录/租户/入口） | 12 | 12 | 0 | 12 |
| B 人力 HCM | 13 | 13 | 0 | 13 |
| C 供应链 SCM | 14 | 14 | 0 | 14 |
| D 客户 CRM | 7 | 7 | 0 | 7 |
| E 项目 PM | 6 | 6 | 0 | 6 |
| **合计** | **52** | **52** | **0** | **52** |

- 正常路径 42 条，异常/权限边界 10 条；其中 12 条用例带“页面与接口/列表数据一致性”断言。
- 浏览器运行期 JS 错误：0（`results.json` 中 `jsErrors` 为空）。
- 覆盖角色：HR 管理员、HR 经理、员工（含第二租户员工）、租户管理员；采购/销售/项目经理场景由 TENANT_ADMIN 承载（见缺口 GAP-02）。

用例清单见 [00-plan.md](00-plan.md)，逐条结果见 [results.json](results.json)。

## 3. 缺陷明细

### 3.1 已修复并复测

| 编号 | 类型 | 严重度 | 缺陷 | 状态 |
|---|---|---|---|---|
| QA-OPS-FE-01 | 前端 | 高 | HCM 深链 `?tab=roster` / `?tab=directory` 首屏不加载数据，列表恒为“共 0 条” | 已修复，浏览器复测通过 |
| QA-OPS-BE-01 | 后端（数据映射） | 高 | 客户域应用单元映射到 `P2-11`，任何套件都未声明该单元，应用中心永不显示客户入口 | 已修复，浏览器复测通过 |
| QA-OPS-BE-02 | 后端（错误语义） | 中 | 未匹配的 API 路径落入兜底异常，返回 `500 FL100500` 而非 404 | 已修复，单测 + 浏览器复测通过 |

#### QA-OPS-FE-01 HCM 深链首屏空列表

- 复现：`hradmin` 登录 → 直接访问 `/apps/hcm?tab=roster` → 列表显示“共 0 条”，点击页签后才出数据；`?tab=directory` 同样为空。
- 根因：[App.vue](file:///workspace/fenglin-cloud-tech-gddwjond/web/hcm-app/src/App.vue#L676-L685) 的 `onMounted` 只处理了 `attendance`，没有为初始 `roster` / `directory` 触发加载。
- 修复：挂载时按初始页签调用 `loadRoster(1)` / `loadDirectory()`。
- 复测：重建 hcm-app 后，深链进入花名册显示“共 11 条”且含新建员工，通讯录搜索正常。证据：[修复前](screenshots/defects/FE-01-hcm-deeplink-roster-empty.png) / [修复后](screenshots/defects/FE-01-after-hcm-deeplink-roster.png)。

#### QA-OPS-BE-01 客户域入口在应用中心缺失

- 复现：为 `tnt_demo` 安装含客户域的 `education`、`retail-chain` 套件后，单元权益中已有 `P1-10~P1-14`；但 `/workbench/apps` 不出现任何客户应用，`/api/workbench/apps` 也无 `fl-crm*`。
- 根因：[V121__app_unit.sql](file:///workspace/fenglin-cloud-tech-gddwjond/domains/workbench/src/main/resources/db/migration/V121__app_unit.sql#L10-L23) 将 `fl-crm*` 映射为 `P2-11`，而各行业套件清单只声明 `P1-10`（客户 360）等单元，`P2-11` 无任何套件声明，入口被永久过滤。
- 修复：新增 [V125__crm_app_unit_fix.sql](file:///workspace/fenglin-cloud-tech-gddwjond/domains/workbench/src/main/resources/db/migration/V125__crm_app_unit_fix.sql)，将 `fl-crm*` 归一到 `P1-10`。
- 复测：应用中心出现“丰麟云客户”入口，A09 用例通过。证据：[修复前](screenshots/defects/BE-01-appcenter-crm-hidden.png) / [修复后](screenshots/defects/BE-01-after-appcenter-crm.png)。

#### QA-OPS-BE-02 未知 API 路径返回 500

- 复现：`GET /api/hcm/org/departments`（不存在的路径）→ `500 FL100500 系统繁忙`，掩盖了路由/调用方错误。
- 根因：[GlobalExceptionHandler.java](file:///workspace/fenglin-cloud-tech-gddwjond/platform/common/src/main/java/com/fenglin/cloud/common/api/GlobalExceptionHandler.java) 未单独处理 `NoResourceFoundException`，落入 `Exception` 兜底。
- 修复：新增 `NoResourceFoundException` → `404 / FL100404 / 接口不存在：<path>`；补充 [GlobalExceptionHandlerTest.java](file:///workspace/fenglin-cloud-tech-gddwjond/platform/common/src/test/java/com/fenglin/cloud/common/api/GlobalExceptionHandlerTest.java) 并通过。
- 复测：重启 hcm 后在浏览器内发起同一请求，返回 `404 FL100404 接口不存在：api/hcm/org/departments`。证据：`logs/fix-verification.txt`。

### 3.2 未实现 / 缺口（待补齐清册）

| 编号 | 项 | 影响 | 建议 |
|---|---|---|---|
| GAP-01 | 种子账号无多租户会员关系（`platformadmin` 现仅 `tnt_demo`） | “租户切换”只能验证入口与重入，无法验证跨租户权限/数据切换 | 补一个双租户会员账号，或提供会员管理接口/种子 |
| GAP-02 | 无采购经理、销售代表、项目经理独立账号（V20–V22 仅建角色与权限点） | 三类业务角色只能由 TENANT_ADMIN 代跑，角色差异未验证 | 补角色演示账号并挂对应 membership |
| GAP-03 | `scripts/start-local.sh` 不安装套件、不生成单元订阅 | 冷启动后运营域接口全部 403「单元或功能未订阅」 | 启动脚本增加套件安装/单元订阅引导步骤 |
| GAP-04 | 所装套件未声明 PM `P1-17`（成本与收入） | 应用中心隐藏成本入口，仅能深链访问 | 套件清单补齐该单元后复测入口 |
| GAP-05 | `P2-11` 单元在套件清单中无定义（BE-01 修复后仍为孤立编码） | 后续若有人复用该编码会再次出现入口缺失 | 在套件清单声明或从映射中清理 |

环境限制（非产品缺陷）：沙箱 8087 被 browser-ctrl 占用，本片 hcm 使用 18087；CI 需避开该端口。

## 4. 修复复测记录

| 时间点 | 动作 | 结果 |
|---|---|---|
| 修复 FE-01 | `npm run build -w @fl/hcm-app` → 重启前端静态服务 | 深链花名册/通讯录正常加载 |
| 修复 BE-01 | `mvn -pl domains/workbench -am package` → 重启 8086 | 应用中心出现客户入口 |
| 修复 BE-02 | `mvn -pl platform/common test -Dtest=GlobalExceptionHandlerTest` → 重建 hcm → 重启 18087 | 单测通过；浏览器请求返回 404 |
| 全量回归 | 4 个域服务重置为干净 H2 后执行 52 条用例 | **52/52 通过，0 JS 错误** |

## 5. 截图与证据

- 用例截图（52 张，按用例 ID 命名）：[screenshots/](screenshots/)
- 缺陷前后对比（4 张）：[screenshots/defects/](screenshots/defects/)
- 修复验证输出：[logs/fix-verification.txt](logs/fix-verification.txt)
- 用例结果 JSON：[results.json](results.json)
- 执行脚本：[tools/suite.mjs](tools/suite.mjs)、[tools/verify-fixes.mjs](tools/verify-fixes.mjs)
  - 运行：`NODE_PATH=<playwright-core 安装目录> node tools/suite.mjs`（用 `ONLY=A01,A02` 可只跑指定用例）

## 6. 范围声明与后续

- 本片只覆盖运营类四个微应用与工作台登录/租户/入口，未跑全量 25 服务与费用、财务等其它域。
- 3 个修复已提交到本地分支 `qa/ops-slice-fixes`（基于 main `82a0603`），未 push；报告目录 `docs/qa/ops-slice/` 仅作为测试证据留档，不包含在修复 patch 中。
- 建议下一片：补齐 GAP-01/02 后进行跨租户数据隔离与三类业务角色的正向用例；补齐 GAP-03/04 后复测应用中心入口矩阵。

## 7. 收尾提交与 patch

| 项 | 值 |
|---|---|
| 本地分支 | `qa/ops-slice-fixes`（基线 main `82a0603`） |
| 修复 commit | `9b36c58a6118376a8cd71eec3742c1bb130c494c` |
| commit 标题 | `fix(ops-slice): 修复 HCM 深链空列表、客户域入口映射与未知接口 404` |
| 文件数 | 4（2 修改 + 2 新增），+47 行 / -0 行 |
| patch 文件 | `/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/ops/patches/0001-ops-slice-three-fixes.patch` |
| patch 大小 | 5937 bytes |
| patch SHA-256 | `849e10e7325619805fbdf28befd5b449348abdcec3784041bba84aa31aef3b34` |

commit 包含文件：

| 文件 | 变更 | 对应缺陷 |
|---|---|---|
| `web/hcm-app/src/App.vue` | +7 | QA-OPS-FE-01 |
| `domains/workbench/src/main/resources/db/migration/V125__crm_app_unit_fix.sql` | +6（新增） | QA-OPS-BE-01 |
| `platform/common/src/main/java/com/fenglin/cloud/common/api/GlobalExceptionHandler.java` | +8 | QA-OPS-BE-02 |
| `platform/common/src/test/java/com/fenglin/cloud/common/api/GlobalExceptionHandlerTest.java` | +26（新增） | QA-OPS-BE-02 |

patch 校验结果：

| 校验项 | 结果 |
|---|---|
| `git apply --check`（main `82a0603` 干净工作区） | 通过 |
| 实际应用 `git apply` 到 main 工作区 | 成功，改动 4 文件 |
| `git apply --check --reverse`（已修复工作区） | 通过 |
| `git patch-id` 比对（commit vs patch 文件） | 一致：`014673095355d10287371cee892ee567ad208663` |
| patch 文件清单（`git apply --numstat`） | 4 个文件，与 commit 一致，无测试报告/截图混入 |

未 push；main 分支保持 `82a0603` 未被改写。
