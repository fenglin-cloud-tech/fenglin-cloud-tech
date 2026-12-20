# P12 集成报告（零售 POS + 制造成本核算 + 施工进度计量）

- 基线：`d4f6bd0`（main）
- 集成分支：`feat/p12-integration`（仅本地提交，未 push）
- 提交：`7cb4b60` 集成提交 + 分支 HEAD `docs(p12): P12 集成报告与补丁导出`，导出补丁见 `p12-integration/patches/`
- 结论：三条线全部合入；冲突 1 处（`FinTopics.java`）已解决；迁移号与既有迁移无重复；全仓 `mvn test` 957 项 0 失败（1 项因缺 PostgreSQL 连接串跳过）；`npm run build` 18 个前端产物全部成功；H2 冒烟 23 项全部通过，覆盖 POS 下单退货、制造成本卷积与结算、施工计量结算生成应付三条链路。

## 1. 补丁应用与冲突处理

按任务给定顺序应用，补丁取自 `/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/`（基于 d4f6bd0）。

| 顺序 | 补丁 | 变更文件 | 结果 |
| --- | --- | --- | --- |
| 1 | `retail-pos/patches/0001-feat-crm-P0-POS.patch` | 37 | 直接应用（CRM 零售 POS 服务/DTO/仓储、9 个测试类、8 个事件契约、`crm-retail.yaml`、IAM `V126`） |
| 2 | `mfg-costing/patches/0001-feat-mom-manufacturing-costing.patch` | 17 | 直接应用（MOM 成本标准/收集/卷积/结算、FIN 领料与结算凭证消费、`V6` + RLS `V105`） |
| 3 | `construction-progress/patches/0001-feat-pm-construction-progress.patch` | 29 | **文本冲突 1 处**：`domains/fin/src/main/java/com/fenglin/cloud/fin/FinTopics.java`；其余 28 个文件应用成功 |

### 冲突详述与解决

**`FinTopics.java`**：两条线在同一插入点（`PM_REVENUE_RECOGNIZED` 之后）各加一个 topic 常量。MOM 线已写入 `MOM_COST_SETTLED`，PM 线补丁的上下文仍要求原样插入 `PM_SETTLEMENT_CONFIRMED`，导致该 hunk 无法应用。

解决方式：两个常量并存，按事件族顺序排列（PM 族常量在前、MOM 在后），与 `FinEventConsumer` 中两个分支相互独立的事实一致：

```java
static final String PM_REVENUE_RECOGNIZED = "fl.pm.revenue.recognized.v1";
static final String PM_SETTLEMENT_CONFIRMED = "fl.pm.settlement.confirmed.v1";
static final String MOM_COST_SETTLED = "fl.mom.cost.settled.v1";
```

### 自动合并（非冲突）

- `FinEventConsumer.java`：MOM 线在 3 处新增分支/私有方法、PM 线在 2 处新增分支与调用，`git apply` 按偏移（+3、+81 行）自动合并；合并后两条事件链在 `applyMomCostSettled`（生成凭证）与 `applySubcontractSettlement`（生成应付发票）中互不影响，`resolveVoucher` 对 `MOM_COST` 来源的补充查询也已就位。
- `FinCrossDomainService.java`、`FinPayableService.java`（`PM_SUBCONTRACT` 入白名单）、`FinCrossDomainTest.java`、`PmTopics/CrmTopics/MomTopics`、`ecosystem/contracts/*` 均无交叉。
- 应用后无 `.rej` / `.orig` 残留，工作区 `git status` 与三条补丁清单合计一致（81 个文件）。

## 2. 迁移号核对

| 模块 | 本次新增 | 基线（d4f6bd0）最大号 | 结论 |
| --- | --- | --- | --- |
| IAM（`platform/iam/.../db/migration`） | `V126__crm_retail_permissions.sql` | `V125__vertical_suite_permissions.sql` | 唯一、连续递增；`V105`、`V107–V119`、`V121` 为基线既有空档，非本次引入 |
| CRM（`domains/crm/.../db/migration`） | `V9__retail_pos.sql`、`V10__seed_retail.sql` | `V8__cross_domain.sql` | 唯一，接续 V8 |
| CRM（`.../db/postgresql`） | `V103__crm_retail_rls.sql` | `V102__crm_service_channel_rls.sql` | 唯一，接续 V102 |
| PM（`.../db/migration`） | `V5__construction_progress.sql` | `V4__cross_domain.sql` | 唯一，接续 V4 |
| PM（`.../db/postgresql`） | `V101__construction_progress_rls.sql` | `V100__pm_rls.sql` | 唯一，接续 V100 |
| MOM（`.../db/migration`） | `V6__mfg_costing.sql` | `V5__seed_execution_quality_equipment.sql`（另有跳号文件 `V103__mom_mrp_run_lock.sql`） | 唯一；`V6 < V103`，Flyway 排序无冲突 |
| MOM（`.../db/postgresql`） | `V105__mom_mfg_costing_rls.sql` | `V104__mom_mrp_run_lock_rls.sql` | 唯一，接续 V104 |

全仓 `find . -path '*db/migration*' -name 'V*.sql'` 重名检查：仅存在跨服务同名（各服务独立 Flyway 目录与独立库），本次新增 7 个迁移文件无重名。

### 权限点核对

- **CRM 零售**：`V126` 落库 17 个权限码，与 `CrmPosController` / `CrmRetail*Controller` / `CrmOmniController` 的 `@RequirePermission` 逐一比对，**无缺失、无冗余**（脚本比对：used=17，missing=∅，unused=∅）。
- **PM 施工计量**：复用 IAM `V22__pm_permissions.sql` 既有 `pm:project:*`、`pm:task:write`、`pm:timesheet:*`、`pm:cost:write`、`pm:revenue:write`，无需新增迁移。
- **MOM 制造成本**：见「未完成项 1」，属补丁自身缺口，非迁移号冲突。

## 3. 构建与测试

### 3.1 工具链

- 环境初始无 JDK / Maven；`apt` 镜像 `mirrors.volces.com` 不可达（IPv6 网络不可达，`openjdk-21-jdk-headless` / `maven` 无法定位）。
- 改为直接下载：Temurin JDK `21.0.13.1+2` + Maven `3.9.9`（解压至 `~/tools`，临时工具链，不入库）。
- Node `v22.23.4` / npm `10.9.9`；`npm ci` 安装 236 个包。

### 3.2 全仓 Maven 测试

```
mvn -B -DskipTests install   # 29 模块 BUILD SUCCESS
mvn -B test                  # BUILD SUCCESS，07:22 min
```

| 指标 | 结果 |
| --- | --- |
| 模块 | 29（全部 SUCCESS） |
| 用例总数 | 957 |
| 失败 / 错误 | 0 / 0 |
| 跳过 | 1（`WorkbenchIdempotencyPostgresTest`，基线既有：未提供 `-Dfl.it.pg.url` 时跳过 PostgreSQL aborted 事务语义验证，与本次三条线无关） |

关键模块用例数：IAM 46、CRM 85、MOM 37、PM 44、FIN 76，全部通过。

### 3.3 前端构建

```
npm ci            # 236 packages
npm run build     # 18 个前端产物全部 ✓ built
```

工作台、管理端与 16 个微应用（含 crm-app、pm-app、mom-app）构建全部成功，`dist` 产物正常生成。

## 4. H2 冒烟

冒烟以 H2 内存库（`MODE=PostgreSQL` + Flyway 全量迁移 + MockMvc 真实 HTTP 链路 + 事务性 Outbox 事件）执行，只挑三条集成链路相关的用例：

```
mvn -B -pl domains/crm,domains/mom,domains/pm,domains/fin \
  -Dtest='CrmRetailPosPaymentTest,CrmRetailPosRefundTest,MomCostRollupTest,MomCostSettlementTest,FinMomCostVoucherTest,PmConstructionMeasurementTest,PmConstructionSubcontractTest,FinCrossDomainTest' \
  -DfailIfNoSpecifiedTests=false test
```

| 流程 | 覆盖用例 | 冒烟要点 | 结果 |
| --- | --- | --- | --- |
| 零售 POS 下单退货 | `CrmRetailPosPaymentTest`(3)、`CrmRetailPosRefundTest`(1) | 下单+支付落单、重复支付重放幂等且新支付被拒、重复渠道流水号被拒、超付被拒且不扣库存；退货按促销分摊冲正净额、原子恢复库存并冲减销量 | 4/4 通过 |
| 制造成本卷积与结算 | `MomCostRollupTest`(1)、`MomCostSettlementTest`(1)、`FinMomCostVoucherTest`(1) | 多级 BOM 成本卷积并按料/工/费还原要素；跨期在制品结转、差异分析与结算批次落库；`fl.mom.cost.settled.v1` 被 FIN 幂等消费并生成已记账凭证（借贷平衡） | 3/3 通过 |
| 施工计量结算生成应付 | `PmConstructionMeasurementTest`(6)、`PmConstructionSubcontractTest`(3)、`FinCrossDomainTest`(7) | 清单量不超合同额、同期间计量单唯一且只审批一次、超量/累计超量被拒、产值按已审批计量聚合；分包结算不超已确认计量并发布 `fl.pm.settlement.confirmed.v1`（重复确认 409）；FIN 消费该事件幂等生成 `PM_SUBCONTRACT` 应付发票（含质保金/价税分离）并登记 REGISTERED | 16/16 通过 |

合计 23 项用例，0 失败 0 错误，三条链路闭环成立。

## 5. 未完成项与风险

1. **MOM 成本权限点未落 IAM 种子（需架构对齐）**：`mom:cost:read`、`mom:cost:run` 只出现在 `MomController` 的 `@RequirePermission` 与测试中，IAM 迁移（V1–V126）无对应 `role_permission` 记录。生产 IAM 下无任何角色可查询/运行成本核算（测试通过 `X-FL-Perms` 注入绕过，故用例全绿但不代表可用）。建议新增 `V127__mom_costing_permissions.sql`，参照 `V126` 模式授予 `PLATFORM_ADMIN` / `TENANT_ADMIN` / `COST_ACCOUNTANT`；因涉及权限数据标准与角色矩阵，本次未擅自新增，待与平台架构师确认后补。
2. **施工计量前端未交付**：三条补丁均不含 `web/` 改动，`web/pm-app` 无施工进度计量页面（README 已注明“前端页面待接入”）；本轮仅交付后端与契约。
3. **PostgreSQL RLS 未做真实库回归**：本轮仅验证迁移脚本与 `*RlsPolicyMigrationTest` 断言，H2 不执行 PG 方言 RLS；`WorkbenchIdempotencyPostgresTest` 也因缺 `-Dfl.it.pg.url` 跳过。上线前需在真实 PG 跑一次 RLS 与迁移顺序验证。
4. **未 push、未开 PR**：按要求仅本地提交。

## 6. 提交与复现

- 分支：`feat/p12-integration`（基于 `d4f6bd0`）
- 集成提交：`7cb4b60 feat(p12): 集成零售 POS、制造成本核算与施工进度计量`
- 报告与补丁导出提交：本分支 HEAD（`docs(p12): P12 集成报告与补丁导出`）
- 补丁导出：`p12-integration/patches/0001-feat-p12-integration.patch`（已验证在干净 `d4f6bd0` 上 `git apply --check` 通过）

```bash
git checkout -b feat/p12-integration d4f6bd0
git am p12-integration/patches/0001-feat-p12-integration.patch
```
