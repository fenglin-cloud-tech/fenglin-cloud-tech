# 丰麟云枢 · 行业套件内容目录（industry-suites）

> 口径声明：本目录按《01-行业套件设计》§3.3 的首发口径组织，**首发 7 个行业套件**：离散制造、流程制造、商贸分销、连锁零售、建筑工程、专业服务、集团控股；另有 3 个候选套件保留在 `_candidates/`，不随首发打包。
> 全部内容基于仓库已交付的 47 个业务单元真实能力编写，未新增业务代码、数据库迁移或权限码；覆盖不到的能力逐条写入各套件 `gaps.md`。

## 1. 目录结构

```
industry-suites/
├── README.md                 本文件：套件总览、覆盖统计、安装顺序
├── manufacturing/            离散制造（Discrete Manufacturing）
├── process-manufacturing/    流程制造（Process Manufacturing）
├── distribution/             商贸分销（Distribution & Wholesale）
├── retail-chain/             连锁零售（Retail Chain）
├── construction/             建筑工程（Engineering Construction）
├── professional-services/    专业服务（Professional Services）
├── holding-group/            集团控股（Holding Group）
└── _candidates/              候选套件（不纳入首发）
    ├── logistics/            物流运输
    ├── healthcare/           医疗健康（仅运营后台）
    └── education/            教育（仅管理与运营后台）
```

每个套件目录结构一致（8 个内容文件 + 1 个主数据目录）：

| 文件 | 说明 |
| --- | --- |
| `suite.yaml` | 套件定位、目标行业与客户规模、单元清单与版本、依赖与事件边、最小开通组合、售卖口径 |
| `menus.yaml` | 行业菜单树，节点含 `app_id`、`route`、`permission`、`view_key` |
| `roles.yaml` | 仅使用既有 28 个角色码的行业职位映射与完整权限清单 |
| `kpis.yaml` | 行业 KPI 卡与指标口径，状态分指标目录 / 页面口径 / 可配置 / 缺口四类 |
| `master-data/` | 预置主数据 CSV + `schema.yaml`（目标表、字段映射、外键解析、导入顺序） |
| `demo-flows.md` | 3-5 条端到端演示流程，含单据号、页面、跨域事件与验收断言 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表五个维度的差异 |
| `gaps.md` | 现有 47 单元覆盖不到的模块清单与优先级 |
| `README.md` | 套件总览与安装顺序 |

## 2. 首发 7 套件总览

| 套件代码 | 套件名称 | 默认开通 | 可选（units/清单） | 主业务域 | 主数据扩展 | KPI 卡 | 缺口项 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `manufacturing` | 离散制造行业套件 | 24 | 6 / 4 | MOM、SCM、FIN、EAM、HCM、PAY、EXP、GRC、OAC、BI | 工作中心 | 14 | 10 |
| `process-manufacturing` | 流程制造行业套件 | 24 | 0 / 6 | MOM、SCM、FIN、EAM、HCM、PAY、EXP、GRC、OAC、BI | 工作中心 + 工艺路线 + 工序 + 工艺参数 | 18 | 13 |
| `distribution` | 商贸分销行业套件 | 25 | 1 / 6 | CRM、SCM、FIN、GRC、HCM、PAY、EXP、OAC、BI | 经销商 | 18 | 11 |
| `retail-chain` | 连锁零售行业套件 | 24 | 1 / 5 | CRM、SCM、FIN、HCM、PAY、EXP、OAC、BI | 门店/加盟商 | 17 | 11 |
| `construction` | 建筑工程行业套件 | 25 | 3 / 4 | PM、SCM、GRC、FIN、EAM、HCM、PAY、EXP、OAC、BI | 房间（设施） | 16 | 12 |
| `professional-services` | 专业服务行业套件 | 25 | 1 / 4 | PM、CRM、GRC、FIN、EXP、HCM、PAY、OAC、BI | 无（复用通用 7 表） | 15 | 10 |
| `holding-group` | 集团控股行业套件 | 23 | 0 / 6 | FIN、GRC、HCM、PAY、EXP、OAC、EAM、PM、BI | 法人主体 + 合并架构 | 19 | 9 |

说明：
- `默认开通` = `suite.yaml` 的 `coverage.covered_units`，即 `units[]` 中 `required: true` 的数量。
- `可选（units/清单）` = `coverage.optional_units` / `coverage.optional_units_extra`：前者是 `units[]` 中 `required: false` 的数量，后者是 `optional_units` 清单中未列入 `units[]` 的附加可选单元数，两者合计才是可售可选能力总数。
- 未纳入单元数 = 47 − 默认开通 − 可选（units + 清单）。
- `缺口项` 为对应 `gaps.md` 中的 G-xx 条数。

## 3. 47 个单元的覆盖统计

7 个首发套件合计引用 **46 个不同单元**（去重，含可选），覆盖 10 个业务域 + AI 智能应用：

| 业务域 | 该域单元数 | 被首发套件开通 | 说明 |
| --- | --- | --- | --- |
| FIN 财务 | 7 | 7 | 总账、应收、应付、预算、税务、资金、合并 |
| HCM 人事 | 5 | 5 | 组织人事、考勤、招聘、绩效、培训 |
| MOM 制造 | 5 | 5 | 仅离散制造与流程制造默认开通 |
| CRM 客户 | 7 | 7 | 客户、线索、报价、订单、会员、渠道、售后 |
| SCM 供应链 | 5 | 5 | 供应商、采购、库存、物流、补货 |
| PM 项目 | 3 | 3 | 立项、执行、成本与收入 |
| GRC 治理 | 3 | 3 | 合同、法务、内控审计 |
| OAC 协同 | 3 | 3 | 协同办公、档案、知识库 |
| BI 分析 | 3 | 3 | 驾驶舱、自助分析、指标与数据资产 |
| EAM 资产 | 2 | 1 | 固定资产被 7 套件全部开通；设施与空间为可选 |
| PAY / EXP 薪酬报销 | 1 + 1 | 1 + 1 | 7 套件全部默认开通 |
| AI 智能应用 | 1 | 1 | 全部为可选单元，默认关闭 |

**公共底座（7 个套件全部默认开通，13 个）**：财务会计（总账）、应收与收入、应付与结算、全面预算、税务与发票、组织人事、考勤与排班、薪酬与个税、费用报销、协同办公、经营分析驾驶舱、自助分析与报表、指标与数据资产。

**单套件专属（7 个）**：集团合并（集团控股）、售后服务与工单（连锁零售）、招聘与人才 / 绩效与目标 / 培训与学习 / 知识库（专业服务）、物流与运输（商贸分销）。

**默认关闭的差异化单元**：MOM 五单元（仅两个制造套件）、EAM 设施与空间、PM 三单元、CRM 会员/渠道、GRC 法务与审计、OAC 档案与知识库、AI 预测，均按套件按需开通。

## 4. 安装顺序（统一流程）

仓库当前没有「套件安装器」，以下为人工可执行顺序，各套件 README 第 3 节有对应的细化版本。

1. **平台底座**：`fl-gateway:8080` → `fl-mid-iam:8081` → `fl-mid-tenant:8082` → `fl-mid-authz:8083` → `fl-mid-audit:8084` → `fl-biz-workbench:8086`。
2. **域服务**：按套件 `domains` 启动对应 `fl-biz-*` 服务（MOM 8098、SCM 8094、CRM 8095、FIN 8088、EAM 8089、HCM 8087、PAY 8092、EXP 8085、GRC 8091、OAC 8093、PM 8096、BI 8097、AI 8099）。
3. **前置主数据**：法人主体（`hcm_legal_entity`）、工厂（`mom_plant`）与车间（`mom_workshop`）须先存在；集团控股套件必须先导入法人主体，再导入组织。
4. **应用订阅**：按 `suite.yaml` 的 `selling.tenant_enablement.default_subscribed_apps` 写入 `wb_app_subscription`；制造套件的 MOM 五单元、集团套件的 FIN 七单元必须同批开通。
5. **菜单**：按 `menus.yaml` 配置工作台分组与顺序。
6. **角色**：按 `roles.yaml` 的 `role_code` 授权，权限码全部复用 IAM 既有定义。
7. **主数据**：按 `master-data/schema.yaml` 的 `import_order` 顺序导入 CSV，业务键列由导入器解析为外键。
8. **KPI**：先启用 `bi_metric` 指标目录中的既有指标，再配置页面 KPI 卡；`gap` 状态指标不配置。
9. **演示验收**：按 `demo-flows.md` 逐条走查单据号、页面与断言。

## 5. 候选套件（`_candidates/`）

| 候选 | 名称 | 不纳入首发的原因 | 能力去向 |
| --- | --- | --- | --- |
| `logistics` | 物流运输行业套件 | TMS 深度能力（多段运单、计费重量、回单、冷链温控、车队与司机结算）未建模，独立成包缺口过大 | 由 `distribution`、`retail-chain`、两个制造套件的可选单元 `fl-scm-logistics` 覆盖 |
| `healthcare` | 医疗健康行业套件 | 只覆盖医院运营后台，缺 HIS/EMR/LIS/PACS、医保结算与 SPD 追溯，独立售前有误导风险 | 由 `holding-group`、`professional-services` 的运营后台组合覆盖 |
| `education` | 教育行业套件 | 只覆盖行政与运营后台，缺教务、学籍、招生、收费与家校服务，核心场景无法闭环 | 由 `professional-services`、`holding-group` 的运营后台组合覆盖 |

候选套件保留完整 8 文件结构，仅作后续立项评估，不随首发版本交付客户。

## 6. 校验

`scripts` 外无校验脚本入库；本轮使用临时校验脚本对内容做机器校验，结果为零错误、零警告：

- 10 个目录（7 首发 + 3 候选）的 `suite.yaml` / `menus.yaml` / `roles.yaml` / `kpis.yaml` / `master-data/schema.yaml` 全部可被 YAML 解析。
- `suite.code` 与目录名一致；全部 `unit_id`、`app_id`、`default_subscribed_apps` 均存在于 `wb_app` 应用清单。
- `permissions`（suite / menus / roles 三处）全部命中 IAM `role_permission`。
- `menus.yaml` 的所有 `app_id` 与每个必选单元一一对应（必选单元无菜单入口视为错误）。
- `kpis.yaml` 的 `gap_ref` 全部指向本套件 `gaps.md` 中存在的 G-xx。
- `minimum_combo` 名称中的单元数与实际列表一致。
- 每个 `master-data` CSV 列数一致，且 `schema.yaml` 声明的文件与实际文件完全匹配。

## 7. 本轮口径变更（v1 → v2）

| 变更 | v1（首轮） | v2（本轮） |
| --- | --- | --- |
| 首发口径 | 按能力收敛的 7 个假设行业（制造、零售连锁、建筑施工、物流、专业服务、医疗健康、教育） | 按《01-行业套件设计》§3.3 的 7 个首发套件 |
| 套件数量 | 7 全部首发 | 7 首发 + 3 候选 |
| 新增套件 | — | `process-manufacturing`、`distribution`、`holding-group` |
| 名称对齐 | 智能制造 / 零售连锁 / 建筑施工 | 离散制造 / 连锁零售 / 建筑工程 |
| 候选移出 | — | `logistics`、`healthcare`、`education` → `_candidates/` |

## 8. 使用边界

- 所有内容为**内容资产**：不含业务代码、数据库迁移、权限码与价格。售卖价格、折扣与商务量纲在各套件 `suite.yaml` 的 `selling` 中仅定义计费口径，不定义金额。
- `differences.md` 中的「功能开关」只能到「应用是否订阅」粒度，仓库尚无 feature flag 与套件下发机制（各套件 gaps.md 的 G-08 类条目）。
- 主数据为演示级样例，导入前须确认租户、法人主体与工厂/车间已存在。
- 套件之间的差异只在组合、菜单、角色映射、主数据与演示流程；同一业务能力不重复建设，跨域联动一律通过既有事件与接口实现。
