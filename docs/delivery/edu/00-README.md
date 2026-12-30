# 丰麟云教育（院校管理与运营 MVP）· 交付文档集

| 项 | 内容 |
| --- | --- |
| 文档集编号 | EDU-DOC-SET-001 |
| 产品名称 | 丰麟云教育（院校管理与运营 MVP），行业套件 `education` |
| 所属产品 | 丰麟云枢 Fenglin Cloud Hub（企业综合管理操作系统） |
| 版本 | V1.0.0 |
| 文档状态 | 已评审基线版（对应可运行代码基线） |
| 代码基线 | 仓库 `fenglin-cloud-tech`，main `3bc3683`（fix(qa): 闭环回归缺口（教育/物流/挂号/权限/令牌）） |
| 服务 | `backend/domains/edu` → `fl-biz-edu`，默认端口 `8105` |
| 前端 | `frontend/apps/edu` → `@fl/edu-app`，挂载 `/apps/edu`，dev 端口 `5189` |
| 编制日期 | 2026-12-22 |
| 编制角色 | 业务域产品负责人（业务域产品经理） |
| 适用读者 | 产品、研发、测试、实施、售前、审计 |

---

## 1. 文档集定位

本文件集是「丰麟云教育」院校管理与运营 MVP 的**完整交付文档集**，覆盖从需求、工作流、数据、接口、界面、测试、性能、安全到部署与验收的全链路，供研发交付、实施上线、售前答标与安全审计共用一套口径。

三条编写原则：

1. **只写真实能力。** 所有功能描述均可回溯到代码、Flyway 迁移脚本（V1–V7 + `db/postgresql` V100/V101）、OpenAPI 契约或行业套件清单；未实现能力单独列章并在对应需求条目上标注「不交付」。
2. **可研发、可销售、可验收。** 功能需求带编号与验收标准，测试用例与需求编号双向对应，验收清单可直接用于项目签署。
3. **矩阵口径一致。** 单元划分（EDU-ADM / EDU-STU / EDU-ACA / EDU-FEE）与 `industry-suites/education/suite.yaml`、`docs/vertical-prd/02-education` 保持一致，不新增或改名单元。

---

## 2. 事实来源（Source of Truth）

| 类别 | 路径 | 用途 |
| --- | --- | --- |
| 域服务代码 | `backend/domains/edu/src/main/java/com/fenglin/cloud/edu/` | 接口、状态机、校验规则、错误码、事件 |
| 库表迁移 | `backend/domains/edu/src/main/resources/db/migration/V1__edu_base.sql` ~ `V7__edu_org_master.sql` | 36 张表的字段、索引、唯一约束 |
| 行级安全 | `backend/domains/edu/src/main/resources/db/postgresql/V100__edu_rls.sql`、`V101__edu_master_rls.sql` | 租户隔离策略 |
| 配置 | `backend/domains/edu/src/main/resources/application.yml` | 端口、数据源、Flyway、业务开关与限额 |
| OpenAPI 契约 | `docs/vertical-prd/contracts/education.openapi.yaml` | 89 条路径、统一响应与错误码口径 |
| 垂直 PRD | `docs/vertical-prd/02-education/README.md`、`EDU-V01-academic-scheduling.md`、`EDU-V02-student-status.md`、`EDU-V03-admission.md`、`FIN-V02-tuition.md` | 业务规则与边界 |
| 行业套件 | `industry-suites/education/suite.yaml`、`menus.yaml`、`roles.yaml`、`kpis.yaml`、`gaps.md`、`demo-flows.md` | 单元组合、菜单、角色、指标、缺口 |
| 前端实现 | `frontend/apps/edu/src/`（24 个视图 + `constants.js` / `permissions.js` / `meta.js` / `api.js`） | 页面、权限门禁、状态字典 |
| 自动化测试 | `backend/domains/edu/src/test/java/com/fenglin/cloud/edu/`（32 个 `@Test`）、`frontend/apps/edu/src/**/*.spec.js` | 回归基线 |
| 部署编排 | `deploy/docker-compose.yml`、`infra/manifests/k8s/`、`infra/images/Dockerfile.service`、`backend/platform/gateway/src/main/resources/application.yml` | 部署与网关路由 |

---

## 3. 文档清单与阅读路径

| # | 文件 | 内容摘要 | 主要读者 |
| --- | --- | --- | --- |
| 00 | [00-README.md](00-README.md) | 文档集索引、基线、口径、未实现清单 | 全部 |
| 01 | [01-需求规格说明书.md](01-需求规格说明书.md) | 范围、角色、FR/NFR 编号、验收标准、不交付清单 | 产品、售前、测试 |
| 02 | [02-功能与工作流设计.md](02-功能与工作流设计.md) | 五条主工作流、状态机、领域事件 | 产品、研发 |
| 03 | [03-数据库设计.md](03-数据库设计.md) | 36 表结构、ER 图、索引、状态字典、RLS | 研发、DBA |
| 04 | [04-接口文档.md](04-接口文档.md) | 89 条路径、幂等与乐观锁、错误码全表 | 研发、集成方 |
| 05 | [05-UIUX设计.md](05-UIUX设计.md) | 24 页页面规格、导航、门禁、组件与视觉规范 | 设计、前端 |
| 06 | [06-测试用例.md](06-测试用例.md) | 32 条自动化用例对照 + 手工用例集 | 测试、实施 |
| 07 | [07-性能测试报告.md](07-性能测试报告.md) | 容量基线、并发点分析、压测方案与实测状态声明 | 研发、运维 |
| 08 | [08-安全评估报告.md](08-安全评估报告.md) | 学生隐私、校区隔离、退费 SoD、风险与整改 | 安全、审计 |
| 09 | [09-部署运维手册.md](09-部署运维手册.md) | 部署拓扑、环境变量、迁移、监控、故障处置 | 运维、实施 |
| 10 | [10-用户操作手册.md](10-用户操作手册.md) | 招生 / 教务 / 辅导员 / 收费员操作路径 | 最终用户、培训 |
| 11 | [11-系统管理员手册.md](11-系统管理员手册.md) | 校区、学期、专业、权限、字典维护 | 信息中心 |
| 12 | [12-交付与验收清单.md](12-交付与验收清单.md) | 交付物核对、验收场景、缺口接受与签署 | 项目经理、客户 |

推荐阅读顺序：售前 → 00 / 01 / 05；研发 → 01 / 02 / 03 / 04；测试 → 01 / 06；实施 → 09 / 10 / 11 / 12；审计 → 08 / 03 / 12。

---

## 4. 产品范围与单元矩阵

### 4.1 四个垂直单元

| 单元码 | 名称 | 行当 | 权限码 | 错误码段 |
| --- | --- | --- | --- | --- |
| EDU-ADM | 招生与录取 | 招生计划、报名、审核、考试面试、录取、缴费确认、报到 | `edu:admission:read/write/offer/confirm` | `FL2201xx`–`FL2208xx`（01–09） |
| EDU-STU | 学籍与异动 | 建档、学期注册、异动审批与生效、毕业审核发证 | `edu:student:read/write/status` | `FL22 11`–`FL22 19`（11–19） |
| EDU-ACA | 教务排课与考务 | 课程库、教学计划、教学班、排课冲突、课表发布、考试安排 | `edu:academic:read/write/schedule/exam` | `FL22 21`–`FL22 29`（21–29） |
| EDU-FEE | 教育收费与退费 | 收费项目、账单、缴费、减免、退费审批、欠费、票据 | `fin:education:read/write/bill/refund`、`edu:tuition:refund:approve` | `FL24 21`–`FL24 29`（21–29） |

### 4.2 范围边界

交付范围：招生录取、学籍异动、教务排课考务、收费退费，以及主数据（校区 / 院系 / 专业 / 年级 / 学期 / 班级 / 课程）。

不交付范围（详见 [01-需求规格说明书.md](01-需求规格说明书.md) §6 与 `industry-suites/education/gaps.md`）：成绩与学分制选课（EDU-V04）、学籍/招生外部系统直连、银行代扣直连、电子票据连接器、家校平台、在线教学、一卡通、实训室排期、教育主管上报。

---

## 5. 统一技术口径

| 项 | 口径 |
| --- | --- |
| 响应体 | `{ code, message, requestId, data }`，成功 `code=OK`，失败 `data=null` |
| 请求头 | `Authorization`、`X-FL-Tenant`、`X-FL-Request-Id`、`X-FL-App-Id`；数据范围 `X-FL-Campus` / `X-FL-Campuses` |
| 写幂等 | 写接口必带 `Idempotency-Key`（≤120 字符）；同键同体回放首次响应，同键异体返回 `FL100409` |
| 乐观锁 | 更新接口带 `If-Match: <version>`（或 body `version`），冲突返回 `FL22x3xx` / `FL24x3xx` |
| 分页 | `page` 缺省 1、`size` 缺省 20、上限 100 |
| 金额 | `numeric(20,4)`，尾差落在账单最后一行；单价 `numeric(20,6)` |
| 学期编码 | `term = {yyyy}-{yyyy}-{1|2}`，如 `2026-2027-1`；学年 `school_year = 2026-2027` |
| 时间 | ISO-8601 UTC；业务日期 `yyyy-MM-dd`；时区常量 `Asia/Shanghai` |
| 主键 | 业务 ID 前缀化（`apl_`、`stu_`、`bil_`…），租户内业务单号唯一 |
| 隔离 | 应用层 `tenant_id` 条件 + PostgreSQL RLS 双保险（`app.tenant_id`） |

---

## 6. 能力状态总览

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| 招生计划 / 报名 / 审核 / 考试面试 / 录取 / 缴费确认 / 报到 | 已交付 | 名额原子扣减防超录；报到生成学籍与首学期快照 |
| 学籍建档 / 学期注册（欠费门禁）/ 九类异动 / 毕业审核发证 | 已交付 | 异动按生效日自动生效且只生效一次 |
| 课程库 / 教学计划 / 教学班 / 排课三唯一冲突 / 课表发布 / 考试与监考 | 已交付 | 冲突拒写并留痕，冲突态可查询 |
| 收费项目 / 账单 / 批量出账 / 缴费 / 减免 / 退费三级审批 / 欠费 / 票据登记 | 已交付 | 退费审批与资金操作权限分离 |
| 校区数据范围（`X-FL-Campus`） | 部分交付 | 请求头声明式，依赖网关注入；平台统一数据范围（PLT-V02）未落地 |
| 成绩、学分制选课、绩点与成绩单 | 未交付 | 毕业审核的学分条件由人工勾选 |
| 省学籍系统 / 招生考试院 / 学信网对接 | 未交付 | 无外部接口，`external_ref` 字段预留 |
| 银行代扣直连 | 未交付 | 仅生成 `PENDING` 代扣指令，无渠道调用 |
| 电子票据 / 财政票据连接器 | 未交付 | 票据状态降级为 `MANUAL` 手工登记 |
| 支付回调验签 | 未交付 | 依赖网关或渠道侧验签，服务内未做签名校验 |

---

## 7. 文档变更记录

| 版本 | 日期 | 修订人 | 变更内容 |
| --- | --- | --- | --- |
| V1.0.0 | 2026-12-22 | 业务域产品组 | 首次发布，基于 `3bc3683` 基线生成 13 份文档；新增「能力状态总览」与未交付清单 |

---

## 8. 使用约定

- 文档中所有路径均相对于仓库根 `fenglin-cloud-tech`；代码位置以 `文件:行号` 标注时可点击跳转。
- 状态字面量统一使用库表英文枚举（如 `PENDING_APPROVAL`），中文仅作展示映射，映射表见 [05-UIUX设计.md](05-UIUX设计.md) §3。
- 错误码为六位 `FL` 前缀编码，第 3–4 位为类别（01 参数、02 状态、03 并发、04 权限、05 不存在、06 前置、07 依赖、08 容量），第 5–6 位为模块序号，不得自行扩展语义。
- 本文件集不修改任何代码、不提交、不推送；如与代码冲突，以代码为准并回写文档。
