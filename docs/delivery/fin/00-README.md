# 丰麟云财务（Fenglin Cloud Finance，FIN）交付文档集 · 总览

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-FIN-DOC-00 |
| 文档名称 | 丰麟云财务交付文档集总览（README） |
| 产品单元 | 丰麟云财务（Fenglin Cloud Finance，简称 FIN）；含支付与代发单元 PAY |
| 所属产品矩阵 | 丰麟云枢（Fenglin Cloud Hub）· 业务域产品矩阵 |
| 基线仓库 | `fenglin-cloud-tech`，分支 `main`，基线提交 `3bc3683` |
| 服务 | `backend/domains/fin`（`fl-biz-fin`，端口 8088）、`backend/domains/pay`（`fl-biz-pay`，端口 8092） |
| 前端 | `frontend/apps/fin-app`、`frontend/apps/pay-app` |
| 契约 | `ecosystem/contracts/openapi/fin.yaml`、`ecosystem/contracts/openapi/pay.yaml` |
| 文档版本 | v1.0.1 |
| 文档状态 | 已评审（基线版） |
| 编写角色 | 业务域产品经理（业务域产品单元定义） |
| 评审角色 | 产品规划师、平台架构师、财务领域专家、测试负责人 |
| 输出目录 | `/home/trae/fenglin-delivery/fin/` |
| 编写日期 | 2026-12-22 |

## 目录

- [1. 文档集定位](#1-文档集定位)
- [2. 文档清单](#2-文档清单)
- [3. 事实来源与取证方法](#3-事实来源与取证方法)
- [4. 产品单元边界速览](#4-产品单元边界速览)
- [5. 口径与标注规则](#5-口径与标注规则)
- [6. 规模统计（可复核）](#6-规模统计可复核)
- [7. 已知限制与演示级清单](#7-已知限制与演示级清单)
- [8. 维护与变更流程](#8-维护与变更流程)
- [9. 变更记录](#9-变更记录)

---

## 1. 文档集定位

本文件集是「丰麟云财务」这一**业务域产品单元**的完整交付文档集，面向研发、测试、实施、售前与验收五类读者，回答四个问题：

1. **卖什么**：零售/项目型/集团型/医疗/教育企业分别开通哪些产品单元与最小组合（见 01 第 3 章、12 第 2 章）。
2. **怎么用**：财务经理、会计、出纳、薪酬专员在统一工作台内的完整操作路径（见 10、11）。
3. **怎么建**：真实接口、真实表结构、真实状态机、真实权限码与错误码（见 02、03、04）。
4. **怎么验**：可执行的测试用例、性能证据、安全评估与验收清单（见 06、07、08、12）。

本文件集**只描述仓库中已存在的实现**。凡属规划中、演示级或未接入真实外部通道的能力，均在正文以 `【未实现】`、`【演示级】`、`【规划】` 显式标注，不与已交付能力混淆。

---

## 2. 文档清单

| 序号 | 文件 | 主要读者 | 核心内容 | 对应事实源 |
| --- | --- | --- | --- | --- |
| 00 | `00-README.md` | 全体 | 文档集总览、取证方法、口径、规模统计 | 本文件 |
| 01 | `01-需求规格说明书.md` | 产品、售前、研发 | 范围、角色、功能需求编号、非功能需求、验收标准 | `ecosystem/contracts/openapi/fin.yaml` 描述段、`docs/architecture` |
| 02 | `02-功能与工作流设计.md` | 研发、测试 | 凭证/应收/应付/预算/结算/支付六大工作流、状态机、幂等、跨域事件 | `backend/domains/fin/src/main/java/...`、`backend/domains/pay/src/main/java/...` |
| 03 | `03-数据库设计.md` | 研发、DBA | 53 张表清单、关键字段、索引与唯一约束、RLS、迁移版本 | `backend/domains/fin/src/main/resources/db/**`、`backend/domains/pay/src/main/resources/db/**` |
| 04 | `04-接口文档.md` | 前端、集成方、测试 | 171 个操作、权限点、错误码、内部接口、行业接口 | `ecosystem/contracts/openapi/fin.yaml`、`pay.yaml`、各 Controller |
| 05 | `05-UIUX设计.md` | 设计、前端 | 11 个页签信息架构、应收看板/应付/凭证/资金/支付页签交互规则 | `frontend/apps/fin-app/src/**`、`frontend/apps/pay-app/src/**` |
| 06 | `06-测试用例.md` | 测试、研发 | 89 个自动化测试映射 + 手工用例、幂等/越权/关账/跨期场景 | `backend/domains/fin/src/test/**`、`backend/domains/pay/src/test/**` |
| 07 | `07-性能测试报告.md` | 架构、运维、客户 | FIN 实测 P95、SLO 对照、瓶颈与优化、剩余风险 | `docs/perf/03`、`docs/perf/10`、`docs/architecture/04` |
| 08 | `08-安全评估报告.md` | 安全、审计、客户 | 等保三级映射、SoD、RLS、审计、资金/支付敏感操作风险 | `docs/architecture/03`、`backend/platform/common`、fin/pay 代码 |
| 09 | `09-部署运维手册.md` | 实施、运维 | 拓扑、端口、环境变量、迁移、健康检查、故障处置 | `deploy/docker-compose.yml`、各 `application.yml` |
| 10 | `10-用户操作手册.md` | 财务经理、会计、出纳 | 三类角色的任务级操作步骤 | `frontend/apps/fin-app`、`frontend/apps/pay-app`、接口行为 |
| 11 | `11-系统管理员手册.md` | 系统管理员、实施 | 科目、期间、汇率、权限、参数配置 | `FinAccountService`、`FinPeriodService`、`FinPartyService` |
| 12 | `12-交付与验收清单.md` | 交付经理、客户 | 交付物清单、逐项验收标准、遗留项与签署 | 本文件集 + 仓库证据 |

---

## 3. 事实来源与取证方法

### 3.1 取证优先级

本文件集遵循「代码 > 契约 > 架构文档 > 宣传口径」的取证优先级，出现冲突时以代码为准，并在正文注明差异。

| 层级 | 事实源 | 取证方式 | 用于 |
| --- | --- | --- | --- |
| L1 代码 | `backend/domains/fin/src/main/java/com/fenglin/cloud/fin/**`（47 个主代码文件，14,917 行；测试 37 类 76 用例）<br>`backend/domains/pay/src/main/java/com/fenglin/cloud/pay/**`（14 个文件，2,926 行；测试 12 文件 13 用例） | 直接阅读服务、Controller、`FinSupport` | 状态机、校验规则、错误信息、凭证科目、编号规则 |
| L2 迁移 | `backend/domains/fin/src/main/resources/db/migration/V1~V11`、`db/postgresql/V100~V105`<br>`backend/domains/pay/src/main/resources/db/migration/V1~V3`、`db/postgresql/V100` | 解析 DDL 与索引 | 表结构、唯一约束（幂等键）、RLS |
| L3 契约 | `ecosystem/contracts/openapi/fin.yaml`（6,500 行，143 个操作）<br>`ecosystem/contracts/openapi/pay.yaml`（1,269 行，28 个操作） | 提取 path/method/operationId/x-permission | 接口清单、权限点 |
| L4 架构 | `docs/architecture/01~07`、`docs/design-any/contracts/README.md`、`docs/vertical-prd/contracts/education.openapi.yaml` | 阅读规范章节 | 三层架构、SLO、等保三级、错误码分段、行业契约 |
| L5 性能 | `docs/perf/01`、`03`、`09`、`10`、`k6/fin.js` | 引用实测表格 | 性能报告 |
| L6 前端 | `frontend/apps/fin-app/src/**`（11 页签、9 个业务模块目录）<br>`frontend/apps/pay-app/src/**` | 阅读 `App.vue`、`constants.js`、`permissions.js` | 信息架构、交互规则 |

### 3.2 关键取证命令（可复现）

```bash
# 基线确认
git -C <repo> log --oneline -1            # 3bc3683 fix(qa): 闭环回归缺口（教育/物流/挂号/权限/令牌）

# 接口清单（按 path / method / operationId / x-permission）
grep -n "^  /" ecosystem/contracts/openapi/fin.yaml

# 权限点（域内二次校验）
grep -rho "RequirePermission([^)]*)" backend/domains/fin/src/main/java | sort | uniq -c

# 错误码实际使用
grep -rho "FL[0-9]\{6\}" backend/domains/fin backend/domains/pay --include=*.java | sort -u

# 表与索引
grep -h "CREATE TABLE" backend/domains/fin/src/main/resources/db/migration/*.sql | wc -l   # 53
grep -h "CREATE UNIQUE INDEX" backend/domains/fin/src/main/resources/db/migration/*.sql

# 事件 topic
sed -n '1,60p' backend/domains/fin/src/main/java/com/fenglin/cloud/fin/FinTopics.java
```

---

## 4. 产品单元边界速览

丰麟云财务在丰麟云枢的「微服务中台 + 业务域产品矩阵 + 开放 API 生态」三层架构中处于**业务域产品矩阵**层，向下复用中台的身份、权限、租户、审计与事件能力，向上以统一工作台页签形态交付。

| 单元号 | 产品单元 | 服务 | 独立开通能力 | 关键权限前缀 |
| --- | --- | --- | --- | --- |
| FL-FIN-03 | 财务会计（总账） | `fl-biz-fin` | 是（基础单元，其他单元依赖） | `fin:read`、`fin:account:write`、`fin:voucher:*`、`fin:period:close`、`fin:report:read` |
| FL-FIN-01 | 应收与收入 | `fl-biz-fin` | 是（依赖总账） | `fin:ar:*` |
| FL-FIN-02 | 应付与结算 | `fl-biz-fin` | 是（依赖总账） | `fin:ap:*` |
| FL-FIN-04 | 全面预算 | `fl-biz-fin` | 是（可独立做预算管控，凭证需总账） | `fin:budget:*` |
| FL-FIN-05 | 税务与发票 | `fl-biz-fin` | 是（依赖总账生成计提凭证） | `fin:tax:*` |
| FL-FIN-07 | 商旅与差旅 | `fl-biz-fin` | 是（待报销单回写费用域） | `fin:travel:*` |
| FL-FIN-06 | 资金与银企 | `fl-biz-fin` | 是 | `fin:treasury:*` |
| FL-FIN-09 | 集团合并 | `fl-biz-fin` | 是（依赖多主体账套） | `fin:consolidation:*` |
| FL-FIN-V01 | 医疗收费与医保结算 | `fl-biz-cln`（`/api/fin/medical`） | 是（行业单元，与 CLN 同库） | `fin:medical:*` |
| FL-FIN-V02 | 教育收费与退费 | `fl-biz-edu`（`/api/fin/education`） | 是（行业单元，与 EDU 同库） | `fin:education:*` |
| FL-HCM-03 | 薪酬算薪（工资凭证来源） | `fl-biz-pay` | 是 | `pay:*` |
| FL-HCM-04 | 支付与代发（银行代发文件） | `fl-biz-pay` | 是（依赖 HCM 薪资档案） | `pay:payroll:run` |

> 网关路由事实：`/api/fin/**` → `fl-biz-fin:8088`；`/api/pay/**` → `fl-biz-pay:8092`；`/api/fin/medical/**` → `fl-biz-cln:8104`；`/api/fin/education/**` → `fl-biz-edu:8105`。行业前缀按最长前缀优先匹配（`backend/platform/gateway/src/main/resources/application.yml`）。

---

## 5. 口径与标注规则

| 规则 | 说明 |
| --- | --- |
| 金额 | 财务域 `DECIMAL(20,4)`，JSON 为数字；薪酬域 `DECIMAL(14,2)`/`DECIMAL(16,2)`。文档中示例金额一律保留 2 位小数展示、4 位存储 |
| 期间 | `YYYY-MM`（如 `2026-12`）；周资金计划用 `2026-W51`，月计划用 `2026-12` |
| 日期/时间 | 日期 `yyyy-MM-dd`；时间为 UTC ISO-8601（`Instant.toString()`） |
| 响应体 | `{ code, message, requestId, data }`；成功 `code=OK` |
| 错误码 | 财务与薪酬**实际复用通用段** `FL10xxxx`；行业单元用 `FL21xxxx`（医疗基座）、`FL22xxxx`（教育基座）、`FL24xxxx`（医疗收费/医保结算、教育收费/退费）。本文件集**不虚构** `FL12xxxx`，详见 04 第 2 章与 08 第 6 章 |
| 权限码 | 一律写真实权限点，格式 `fin:<域>:<动作>` / `pay:<域>:<动作>`；网关校验单元权益 + 域内 `@RequirePermission` 二次校验 |
| 标注 | `【未实现】`＝代码中无对应实现；`【演示级】`＝实现存在但使用 mock 适配器或演示种子；`【规划】`＝仅有契约或文档，无代码 |
| 主键 | `VARCHAR(40)`，形如 `vch_<16 位十六进制>`、`pi_<...>`、`pbt_<...>`；单号规则见 02 第 9 章 |

---

## 6. 规模统计（可复核）

| 指标 | 数值 | 复核命令 |
| --- | --- | --- |
| FIN 接口操作数 | 143 | 统计 `fin.yaml` 中 `get/post/put/patch/delete` 行 |
| PAY 接口操作数 | 28 | 统计 `pay.yaml` |
| FIN 迁移版本 | 11（V1–V11）+ 6 个 PostgreSQL 专项（V100–V105） | `ls backend/domains/fin/src/main/resources/db/**` |
| PAY 迁移版本 | 3（V1–V3）+ 1 个 PostgreSQL 专项（V100） | `ls backend/domains/pay/src/main/resources/db/**` |
| FIN 建表语句 | 53（含 `outbox_event`、`consumed_event`，业务表 51） | `grep -h "CREATE TABLE" .../fin/**/migration/*.sql \| wc -l` |
| PAY 建表语句 | 13（业务表 11） | 同上 |
| FIN 权限点 | 52 个 `fin:*` 权限点（核心 30 + 行业 22） | `grep -rho "fin:[a-z:]*" domains --include=*.java \| sort -u \| wc -l` |
| PAY 权限点 | 6 个 `pay:*` 权限点 | 同上（`pay:` 前缀） |
| FIN 自动化测试 | 76 个 `@Test`，37 个测试类 | `grep -h "@Test" .../fin/src/test/**/*.java \| wc -l` |
| PAY 自动化测试 | 13 个 `@Test`，12 个测试文件（含 1 个测试基座） | 同上 |
| FIN 领域事件 | 发布 13 类、订阅 11 类 | `FinTopics.java`、`FinEventConsumer.java` |
| 前端页签 | FIN 11 个、PAY 8 个视图 | `frontend/apps/fin-app/src/constants.js`、`frontend/apps/pay-app/src/components/` |

---

## 7. 已知限制与演示级清单

以下条目是本次交付**必须如实告知客户**的限制，逐条在对应文档展开：

| 编号 | 限制 | 性质 | 详见 |
| --- | --- | --- | --- |
| L-01 | 银企直联使用 `MockBankDirectAdapter`，不访问真实银行前置机；对手方名称含「失败/FAIL」时模拟退票 | 【演示级】 | 02 §7、09 §6 |
| L-02 | 商旅供应商协议价使用 `MockTravelSupplierAdapter`，不接携程/同程等真实供应商 | 【演示级】 | 02 §8、09 §6 |
| L-03 | 付款指令执行无独立审批节点，`fin:treasury:execute` 单人即可执行出账 | 【未实现】双人复核 | 08 §5.2 |
| L-04 | 应收/应付发票开具、收付款确认无二审；仅凭证链路强制三权分离 | 【未实现】 | 08 §5.2 |
| L-05 | 多币种仅做到币种与汇率主数据 + 凭证 `currency` 字段，报表未做外币折算与汇兑损益 | 【未实现】 | 01 §4.11 |
| L-06 | 现金流量表为「直接法简版」，按 `1001/1002/1012` 现金类科目发生额分类，非准则级正表 | 【演示级】 | 02 §5.5 |
| L-07 | 企业合并仅覆盖 FULL/EQUITY/NONE 三种方法与四类抵消，未做合并现金流量表联动校验 | 【部分实现】 | 02 §8 |
| L-08 | 医疗/教育行业财务与 CLN/EDU 同库部署，未物理拆分到 `fl-biz-fin` | 【演示级】 | 01 §4.12 |
| L-09 | 财务与薪酬未分配独立错误码段，复用 `FL10xxxx`，与计费段 `FL12xxxx` 无冲突但不利排障 | 【待整改】 | 04 §2.3 |
| L-10 | 财务报表聚合依赖内存缓存（默认 1s TTL），多实例部署时各实例缓存独立 | 【已接受】 | 07 §5 |

---

## 8. 维护与变更流程

1. **触发**：契约变更（`fin.yaml`/`pay.yaml`）、迁移新增（新 `V*.sql`）、权限点新增、状态机调整。
2. **同步范围**：契约变更必须同步 04；迁移变更必须同步 03 与 06；状态机变更必须同步 02、05、06、10。
3. **评审**：产品规划师确认矩阵口径不重叠；平台架构师确认底座能力复用；财务领域专家确认会计口径。
4. **版本**：文档版本与产品版本解耦，采用语义化 `v<主>.<次>.<修订>`；破坏性变更升主版本并保留旧版 6 个月。
5. **禁止项**：不得在文档中出现未在代码/契约中存在的接口、表、权限码；如需描述规划能力，必须加 `【规划】` 标注。

---

## 9. 变更记录

| 版本 | 日期 | 变更人 | 变更内容 | 评审状态 |
| --- | --- | --- | --- | --- |
| v1.0.0 | 2026-12-22 | 业务域产品经理 | 首次建立 FIN 完整交付文档集（13 份），基线 `3bc3683` | 已评审 |
| v1.0.1 | 2026-12-22 | 业务域产品经理 | 校核接口/表/权限点统计口径，补充行业单元路由事实与 10 项已知限制 | 已评审 |
