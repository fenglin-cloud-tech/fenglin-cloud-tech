# 垂直行业 MVP · 详细 PRD 与接口契约

> 版本：v1.0（可研发稿）｜基线：`fenglin-cloud-tech` 提交 `6f1b4b37`（main）｜编制日期：2026-12-20
> 上游输入：`industry-matrix` 蓝图 v1.0（47 单元 × 9 行业、56 缺口模块、B0-B4 路线）
> 下游用途：B2 批次（医疗 / 教育 / 物流候选套件 MVP）研发拆分、契约评审、套件清单 v2 编制、G1 验收
> 约束：本目录**只含产品文档与接口契约**，不含代码、数据库迁移、权限码落库、菜单落库与排期承诺。

---

## 1. 本目录解决什么问题

蓝图（`industry-matrix/02-gap-module-catalog.md`）把缺口收敛到模块编号一级，给出了职责、实体名、API 与事件建议，但**不足以直接开发**：字段类型、状态机、异常分支、错误码、页面、验收口径、与套件工厂/连接器的衔接细节均未定义。

本目录对三个候选行业的 MVP 模块做**可研发级补全**：

| 行业 | 闭环 | 模块 | 文档 |
| --- | --- | --- | --- |
| 医疗门诊 | 建档 → 挂号 → 就诊 → 医嘱/病历 → 收费 → 医保结算 → 医保对账 | CLN-V01、CLN-V02a/b、CLN-V03、FIN-V01a/b；LIS/PACS 走连接器 | [01-healthcare](01-healthcare/README.md) |
| 教育 | 招生报名 → 审核/录取 → 缴费 → 学籍注册 → 排课 → 收费退费 | EDU-V03、EDU-V02、EDU-V01、FIN-V02 | [02-education](02-education/README.md) |
| 物流 | 接单 → 调度 → 出车 → 轨迹 → 签收 POD → 计费 → 对账 | SCM-V01a/b、SCM-V02、SCM-V03 | [03-logistics](03-logistics/README.md) |

---

## 2. 文件导航

| 文件 | 内容 |
| --- | --- |
| [00-common-contract.md](00-common-contract.md) | 统一约定：响应体、请求头、分页、幂等、并发、错误码分段、事件信封、权限与数据范围、表结构、页面、套件/连接器衔接、模块文档模板 |
| [01-healthcare/README.md](01-healthcare/README.md) | 医疗门诊闭环总览、角色矩阵、端到端流程、套件清单 v2 片段、验收汇总 |
| [01-healthcare/CLN-V01-patient-index.md](01-healthcare/CLN-V01-patient-index.md) | 患者主索引 EMPI |
| [01-healthcare/CLN-V02a-registration.md](01-healthcare/CLN-V02a-registration.md) | 号源与挂号 |
| [01-healthcare/CLN-V02b-visit.md](01-healthcare/CLN-V02b-visit.md) | 签到、分诊、叫号与接诊 |
| [01-healthcare/CLN-V03-order-emr.md](01-healthcare/CLN-V03-order-emr.md) | 医嘱、处方与门诊电子病历 |
| [01-healthcare/FIN-V01a-medical-charge.md](01-healthcare/FIN-V01a-medical-charge.md) | 医疗收费（收费项目、计价、支付） |
| [01-healthcare/FIN-V01b-insurance-settlement.md](01-healthcare/FIN-V01b-insurance-settlement.md) | 医保结算、申报与对账 |
| [01-healthcare/CON-clinical-connectors.md](01-healthcare/CON-clinical-connectors.md) | HIS/LIS/PACS/医保连接器契约与降级 |
| [02-education/README.md](02-education/README.md) | 教育 MVP 总览 |
| [02-education/EDU-V03-admission.md](02-education/EDU-V03-admission.md) | 招生与录取 |
| [02-education/EDU-V02-student-status.md](02-education/EDU-V02-student-status.md) | 学籍与异动 |
| [02-education/EDU-V01-academic-scheduling.md](02-education/EDU-V01-academic-scheduling.md) | 教务排课与考务 |
| [02-education/FIN-V02-tuition.md](02-education/FIN-V02-tuition.md) | 收费与退费 |
| [03-logistics/README.md](03-logistics/README.md) | 物流 MVP 总览 |
| [03-logistics/SCM-V01a-tms-order.md](03-logistics/SCM-V01a-tms-order.md) | TMS 运输订单 |
| [03-logistics/SCM-V01b-dispatch.md](03-logistics/SCM-V01b-dispatch.md) | 调度、派车与司机排班 |
| [03-logistics/SCM-V02-tracking.md](03-logistics/SCM-V02-tracking.md) | GPS 轨迹、电子围栏与温控 |
| [03-logistics/SCM-V03-freight.md](03-logistics/SCM-V03-freight.md) | 运费计费与对账 |
| [contracts/healthcare.openapi.yaml](contracts/healthcare.openapi.yaml) | 医疗：CLN + FIN 医疗扩展 OpenAPI 3.0.3 |
| [contracts/education.openapi.yaml](contracts/education.openapi.yaml) | 教育：EDU + FIN 教育扩展 OpenAPI 3.0.3 |
| [contracts/logistics.openapi.yaml](contracts/logistics.openapi.yaml) | 物流：SCM TMS/轨迹/计费 OpenAPI 3.0.3 |

---

## 3. 口径与事实基线

### 3.1 单元目录

47 个原子单元以 `backend/platform/tenant/src/main/java/com/fenglin/cloud/tenant/suite/SuiteUnits.java` 为唯一权威；本文档所有「依赖单元」均使用交付码（`P0-x`/`P1-x`/`P2-xx`），官方码（`FL-XXX-xx`）仅作展示。模块只能通过 API/事件使用单元能力，**禁止跨库直连**。

### 3.2 交付形态

| 形态 | 适用模块 | 服务 | 库 |
| --- | --- | --- | --- |
| `DOM` 独立域 | CLN-V01/V02/V03、EDU-V01/V02/V03 | `fl-biz-cln`、`fl-biz-edu` | 独立库/独立 schema，不直连他域库 |
| `EXT` 域内扩展包 | FIN-V01a/b、FIN-V02、SCM-V01a/b、SCM-V02、SCM-V03 | 宿主 `fl-biz-fin`、`fl-biz-scm` | 宿主 schema，表前缀隔离 |
| `CON` 连接器 | HIS/LIS/PACS、医保、GPS/车联网 | `fl-ipaas-worker-*` | 只存映射与同步状态 |

### 3.3 编号规则

- 模块：沿用蓝图 `{域}-V{nn}`；同一模块拆成两篇文档时加后缀 `a`/`b`（如 `CLN-V02a`），**不新增模块编号**。
- 应用 ID：`fl-{domain}-{vertical}`，如 `fl-cln-patient`、`fl-edu-academic`、`fl-scm-tms`。
- 表：`{domain}_{vertical}_{entity}`，如 `cln_patient`、`fin_med_charge`、`scm_tms_dispatch`。
- 权限码：`{domain}:{vertical}:{action}`，如 `cln:patient:merge`、`fin:medical:settle`。
- 事件：`fl.{domain}.{vertical}.{aggregate}.{past-verb}.v{n}`，独立域省略 vertical 段（`fl.cln.patient.created.v1`）。

### 3.4 与既有文档的关系

| 文档 | 关系 |
| --- | --- |
| `docs/architecture/01-三层架构详细设计.md` | 响应体、请求头、错误码、开放 API 路径与版本规范的上位约束 |
| `docs/architecture/05-数据标准与事件机制.md` | 主键/单据号、字段类型、表必备字段、Outbox 与事件信封的上位约束 |
| `industry-matrix/02-gap-module-catalog.md` | 模块职责、依赖单元、优先级的事实来源，本目录只做细化不改口径 |
| `industry-suites/_candidates/*` | 套件基线（单元、菜单、角色、KPI、gap）；本目录新增模块不修改其既有内容，只登记 v2 清单增量 |
| `ecosystem/contracts/openapi/*.yaml` | 现有域契约风格样板；本目录 `contracts/*.yaml` 为待登记草案，**不覆盖**现有契约 |

---

## 4. 交付边界（售前必读）

1. **医疗**：只承诺「门诊核心闭环 + 门诊病历文书」。住院、手术、护理、病案、院感、体检、SPD、科研、全量 LIS/PACS 不在 MVP 内；LIS/PACS/医保以连接器认证结果为准，未认证前只能按 `BOUNDARY` 模式售卖运营后台。
2. **教育**：只承诺「招生 / 学籍 / 教务排课 / 收费退费」。在线教学、校园一卡通、实训室预约、科研管理、主管部门全量上报不在 MVP 内。
3. **物流**：只承诺「订单 / 调度 / 轨迹 / 计费对账」。多式联运、报关、WMS 波次、危险品资质、冷链深度（除温控告警外）不在 MVP 内。
4. 所有模块状态均为 `draft`（规划稿）。未通过 G1 前，**不得在售前承诺行业闭环**；`core` 能力缺一项，套件状态只能标 `BOUNDARY_ONLY`。
5. 本文档不定义价格、折扣、商务条款与交付排期；工作量沿用蓝图 §0.4 口径，不在本目录重复估算。

---

## 5. 评审与落地路径

```
本文档评审（产品 + 领域研发 + 平台架构 + 连接器组）
  → 契约登记（ecosystem/contracts/openapi|events，需 ADR-IM-006 命名空间评审）
  → 权限码落库（IAM，需登记后方可进套件）
  → 套件清单 v2（suite.yaml 增 capabilities/extensions/domains/connectors/data_scope）
  → 沙箱安装（PLT-V01）→ 连接器认证（PLT-V04）→ G0 内部闭环 → G1 种子客户 UAT
```

评审门禁（逐项打勾后方可进入研发排期）：

- [ ] 每个模块的「角色与权限 / 主流程与异常流程 / 状态机 / 核心实体与字段 / REST API / 领域事件 / 页面清单 / 验收标准 / 依赖关系」九节齐全。
- [ ] 所有 API 路径符合 `00-common-contract.md` §4；开放端点只做协议适配。
- [ ] 所有事件符合 `fl.{domain}.{vertical}.{aggregate}.{past-verb}.v{n}`，含 `revision`/`effectiveAt`，消费方幂等已写清。
- [ ] 错误码落在已分配段（FL21/FL22/FL23/FL24），无跨段占用。
- [ ] 依赖单元、扩展包、独立域、连接器全部可在蓝图中找到对应条目，无「凭空依赖」。
- [ ] 连接器不可用时的降级路径可在私有化环境离线执行。
- [ ] 未修改任何既有套件文件、未新增代码与迁移。
