# 流程制造行业套件（process-manufacturing）

> 口径声明：首发套件按《01-行业套件设计》§3.3 的 7 个首发套件定义（离散制造、流程制造、商贸分销、连锁零售、建筑工程、专业服务、集团控股）确定，本套件对应「流程制造」；单元组合、菜单、角色与主数据均依据现有 47 个单元的真实能力收敛，未新增业务代码。

丰麟云枢（Fenglin Cloud Hub）企业综合管理操作系统上的流程制造内容包：把现有业务单元按「配方到批次放行、计划到投料、采购到结算」三条主线组织成可演示、可安装、可交付的行业开通方案，面向化工、食品饮料、医药中间体、涂料与新材料等连续性生产企业。

- 套件版本：1.0.0（内容资产版本）
- 单元版本：0.1.0（后端 `0.1.0-SNAPSHOT`、微应用 `0.1.0`；工作台为 `0.2.0`）
- 事实基线：`fenglin-cloud-hub` 分支 `trae/agent-365f4af3d100ec5f`，提交 `492c9f5`
- 内容类型：只读内容资产，无业务代码、无数据库迁移

## 1. 套件覆盖

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 25 | MOM 6（含 MOM-V01 制造成本核算）、SCM 4、FIN 5、EAM 1、HCM 2、PAY 1、EXP 1、GRC 1、OAC 1、BI 3 |
| 可选单元（units 内 required: false） | 0 | 全部 24 单元均为必选 |
| 附加可选单元（optional_units 清单） | 6 | 物流运输、设施与空间、法务、内控审计、销售订单、AI 预测 |
| 未纳入单元 | 17 | 与流程制造日常运营弱相关，按需单独售卖 |
| 新增缺口模块 | 13 | 见 gaps.md，其中 P0 4 项（制造成本部分已交付为 MOM-V01，配方主数据、EBR、批次效期未交付） |

业务域：MOM、SCM、FIN、EAM、HCM、PAY、EXP、GRC、OAC、BI、AI（对应平台 10 个产品品牌口径）。

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 套件定位、目标客户、单元清单与版本、依赖与事件边、最小开通组合、售卖口径 |
| `menus.yaml` | 面向流程制造的菜单树，节点含 `app_id`、`route`、`permission`、`view_key` |
| `roles.yaml` | 27 个既有角色的流程制造职位映射与完整权限清单；未覆盖角色单列 |
| `kpis.yaml` | 18 张 KPI 卡，区分指标目录/页面口径/可配置/缺口四种状态 |
| `master-data/` | 组织、岗位、客户、供应商、物料、会计科目、仓库、工作中心、工艺路线、工序、工艺参数与字段映射 |
| `demo-flows.md` | 4 条端到端演示流程，含单据号、页面、跨域事件与验收断言 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表五个维度的差异 |
| `gaps.md` | 覆盖不到、需新增模块的清单与优先级 |

## 3. 安装顺序

仓库目前没有「套件安装器」，以下为人工可执行的实施顺序；每步均落在现有能力上。

1. **平台底座**：启动 `fl-gateway`、`fl-mid-iam`、`fl-mid-tenant`、`fl-mid-authz`、`fl-mid-audit`、`fl-biz-workbench`。
2. **域服务**：启动 `fl-biz-mom`、`fl-biz-scm`、`fl-biz-fin`、`fl-biz-eam`、`fl-biz-hcm`、`fl-biz-pay`、`fl-biz-expense`、`fl-biz-grc`、`fl-biz-oac`、`fl-biz-bi`；需要 AI 预测时加 `fl-biz-ai`。
3. **前置数据**：确认法人主体「丰麟化工科技有限公司」存在；按 `mom_workshop` 创建 `WS-REACT`、`WS-FILL`（演示租户种子只有 `WS-MACH`、`WS-ASSY`）；工厂使用 `PLANT-SH`。
4. **应用订阅**：按 `suite.yaml` 的 `default_subscribed_apps` 写入 `wb_app_subscription`，MOM 五单元同批开通。
5. **菜单**：按 `menus.yaml` 配置工作台分组与顺序（当前需人工配置或直接调工作台接口）。
6. **角色**：按 `roles.yaml` 的 `role_code` 给用户授权；权限码无需新增。
7. **主数据**：按 `master-data/schema.yaml` 的 `import_order` 顺序导入 11 个 CSV（组织→岗位→客户→供应商→物料→科目→仓库→工作中心→工艺路线→工序→工艺参数）。
8. **KPI**：先启用指标目录中的 4 个既有指标，再按 `kpis.yaml` 配置页面 KPI 卡；缺口指标不配置。
9. **演示**：按 `demo-flows.md` 逐条走查，确认单据号与断言。

## 4. 验证清单

- [ ] `menus.yaml` 中每个 `app_id` 均存在于 `wb_app` 清单，且 `route` 与前端路由一致。
- [ ] `roles.yaml` 中每个权限码均能在 `backend/platform/iam/src/main/resources/db/migration` 的 `role_permission` 中找到。
- [ ] `kpis.yaml` 中 `metric_catalog` 状态的指标编码与 `backend/domains/bi` 的指标种子一致。
- [ ] `master-data` 每个 CSV 的表头与 `schema.yaml` 声明的目标表字段一致；工序与参数的主键解析链（routing→operation→parameter）可执行。
- [ ] `demo-flows.md` 中的单号前缀（`MPS-`、`WO-`、`RPT-`、`QC-`、`NCR-`、`PR-202612-`、`PO-202612-`、`GR-202612-`）与现有单据编码规则一致。
- [ ] 未新增任何业务代码、数据库迁移或权限码。

## 5. 假设与边界

- 「配方」在仓库中无独立主表，本套件用 BOM（多级组成）+ 工艺路线 + `mom_operation_parameter` 组合表达；配方版本比对与放行指标区间校验写入 gaps.md G-02、G-11。
- 批次有效性（有效期/复验期）在 `scm_material`、`scm_stock` 中无字段，效期与 FEFO 只能人工台账，是本套件最关键的边界（G-12）。
- 制造域 5 个单元必须同批开通：单独开通配方或质量无法形成批次闭环。
- 本套件不承诺制造成本核算、EBR、DCS 采集与连续排程，相关能力见 `gaps.md`。
- 字段级/流程级开关尚未实现，`differences.md` 中的开关均按「应用订阅」粒度描述。

## 6. 与其他套件的关系

7 个首发套件共用同一批 47 个通用单元，差异在组合、菜单、角色映射、主数据与演示流程。

- 与**离散制造**：同样默认开通 MOM 五单元，区别在能力口径——离散制造按 BOM 多级展开与离散工序报工组织，流程制造按配方、批次与连续投料组织，并默认开通合同与补货计划。
- 与**商贸分销**：共用 SCM 与 FIN，但流程制造面向自产自销与原料采购，分销面向渠道批发与返利结算。
- 与**集团控股**：流程制造只覆盖单法人多基地；多法人合并报表需叠加集团控股套件的 `fl-fin-consolidation` 与内控审计。
