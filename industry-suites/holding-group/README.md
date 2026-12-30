# 集团控股行业套件（holding-group）

> 口径声明：首发套件按《01-行业套件设计》§3.3 的 7 个首发套件定义（离散制造、流程制造、商贸分销、连锁零售、建筑工程、专业服务、集团控股）确定，本套件对应「集团控股」；单元组合、菜单、角色与主数据均依据现有 47 个单元的真实能力收敛，未新增业务代码。

丰麟云枢（Fenglin Cloud Hub）企业综合管理操作系统上的集团控股内容包：把现有业务单元按「多法人账务合并、资金集中、集团管控」三条主线组织成可演示、可安装、可交付的行业开通方案，面向产业投资控股、多元化集团与国有资产运营平台。

- 套件版本：1.0.0（内容资产版本）
- 单元版本：0.1.0（后端 `0.1.0-SNAPSHOT`、微应用 `0.1.0`；工作台为 `0.2.0`）
- 事实基线：`fenglin-cloud-hub` 分支 `trae/agent-365f4af3d100ec5f`，提交 `492c9f5`
- 内容类型：只读内容资产，无业务代码、无数据库迁移

## 1. 套件覆盖

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 23 | FIN 7（含资金与合并）、GRC 3、HCM 2、PAY 1、EXP 1、OAC 2、EAM 1、PM 3、BI 3 |
| 可选单元（units 内 required: false） | 0 | 全部 23 单元均为必选 |
| 附加可选单元（optional_units 清单） | 6 | 集团采购、库存仓储、物流运输、设施空间、客户 360、AI 预测 |
| 未纳入单元 | 18 | 生产、零售、渠道、招聘培训等经营侧单元，由下属公司叠加对应行业套件 |
| 新增缺口模块 | 9 | 见 gaps.md，其中 P0 3 项（长投核算、多维合并与抵消、法人级数据范围） |

业务域：FIN、GRC、HCM、PAY、EXP、OAC、EAM、PM、BI、AI（对应平台 10 个产品品牌口径）。

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 套件定位、目标客户、单元清单与版本、依赖与事件边、最小开通组合、售卖口径 |
| `menus.yaml` | 面向集团的菜单树，节点含 `app_id`、`route`、`permission`、`view_key` |
| `roles.yaml` | 19 个既有角色的集团职位映射与完整权限清单；未覆盖角色单列 |
| `kpis.yaml` | 19 张 KPI 卡，区分指标目录/页面口径/可配置/缺口四种状态 |
| `master-data/` | 法人主体、合并架构、组织、岗位、客户、供应商、物料、会计科目、仓库与字段映射 |
| `demo-flows.md` | 4 条端到端演示流程，含单据号、页面、跨域事件与验收断言 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表五个维度的差异 |
| `gaps.md` | 覆盖不到、需新增模块的清单与优先级 |

## 3. 安装顺序

仓库目前没有「套件安装器」，以下为人工可执行的实施顺序；每步均落在现有能力上。

1. **平台底座**：启动 `fl-gateway`、`fl-mid-iam`、`fl-mid-tenant`、`fl-mid-authz`、`fl-mid-audit`、`fl-biz-workbench`。
2. **域服务**：启动 `fl-biz-fin`、`fl-biz-grc`、`fl-biz-hcm`、`fl-biz-pay`、`fl-biz-expense`、`fl-biz-oac`、`fl-biz-eam`、`fl-biz-pm`、`fl-biz-bi`；需要统采与统仓时加 `fl-biz-scm`。
3. **应用订阅**：按 `suite.yaml` 的 `default_subscribed_apps` 写入 `wb_app_subscription`，FIN 七单元（含资金与合并）同批开通。
4. **主数据（第一批）**：先导入 `08-legal-entity.csv` 建立 5 个法人主体，再导入 `01-org.csv`（组织依赖法人）。
5. **菜单**：按 `menus.yaml` 配置工作台分组与顺序（当前需人工配置或直接调工作台接口）。
6. **角色**：按 `roles.yaml` 的 `role_code` 给用户授权；权限码无需新增。
7. **主数据（第二批）**：按 `master-data/schema.yaml` 的 `import_order` 继续导入岗位→客户→供应商→物料→科目→仓库→合并架构。
8. **KPI**：先启用指标目录中的既有指标，再按 `kpis.yaml` 配置页面 KPI 卡；缺口指标不配置。
9. **演示**：按 `demo-flows.md` 逐条走查，重点验证合并批次与抵消可复算。

## 4. 验证清单

- [ ] `menus.yaml` 中每个 `app_id` 均存在于 `wb_app` 清单，且 `route` 与前端路由一致。
- [ ] `roles.yaml` 中每个权限码均能在 `backend/platform/iam/src/main/resources/db/migration` 的 `role_permission` 中找到。
- [ ] `kpis.yaml` 中 `metric_catalog` 状态的指标编码与 `backend/domains/bi` 的指标种子一致。
- [ ] `master-data` 每个 CSV 的表头与 `schema.yaml` 声明的目标表字段一致；`08-legal-entity` 与 `09-group-entity` 的导入顺序正确。
- [ ] `demo-flows.md` 中的页面参数（`cnsec=structure/intercompany/eliminations/statements`、`tysec=plans/instructions/positions/sweep`）与前端页签一致。
- [ ] 未新增任何业务代码、数据库迁移或权限码。

## 5. 假设与边界

- 本套件定位为「集团总部管控包」，不默认开通生产、零售与渠道；下属公司业务侧叠加离散制造 / 流程制造 / 商贸分销 / 连锁零售 / 建筑工程 / 专业服务套件。
- 合并当前只支持按持股架构的单维度合并（FULL/EQUITY），内部交易需人工登记配对，多维合并与自动抵消写入 gaps.md G-02。
- 法人级数据隔离尚未实现，集团总部与子公司的可见范围靠流程与角色约束（G-03、G-09）。
- 长期股权投资、投资收益与投资处置不在现有单元内，写入 gaps.md G-01。
- 字段级/流程级开关尚未实现，`differences.md` 中的开关均按「应用订阅」粒度描述。

## 6. 与其他套件的关系

7 个首发套件共用同一批 47 个单元，差异在组合、菜单、角色映射、主数据与演示流程。

- 与**建筑工程 / 专业服务**：共用 PM、GRC、FIN，但集团控股以多法人合并与资金集中为主轴，不默认开通项目现场物资、档案与采购库存。
- 与**流程制造 / 离散制造**：集团控股不开通 MOM；制造子公司需要生产时叠加对应制造套件，并通过法人主体与合并架构纳入合并范围。
- 与**商贸分销 / 连锁零售**：共用 FIN 与 GRC，分销/零售侧重渠道与门店经营，集团控股侧重合并、资金与管控。
