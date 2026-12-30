# 商贸分销行业套件（distribution）

> 口径声明：首发套件按《01-行业套件设计》§3.3 的 7 个首发套件定义（离散制造、流程制造、商贸分销、连锁零售、建筑工程、专业服务、集团控股）确定，本套件对应「商贸分销」；单元组合、菜单、角色与主数据均依据现有 47 个单元的真实能力收敛，未新增业务代码。

丰麟云枢（Fenglin Cloud Hub）企业综合管理操作系统上的商贸分销内容包：把现有业务单元按「渠道招募到返利结算、订单到回款、采购到付款」三条主线组织成可演示、可安装、可交付的行业开通方案，面向品牌商、总代理、区域分销与快消流通企业。

- 套件版本：1.0.0（内容资产版本）
- 单元版本：0.1.0（后端 `0.1.0-SNAPSHOT`、微应用 `0.1.0`；工作台为 `0.2.0`）
- 事实基线：`fenglin-cloud-hub` 分支 `trae/agent-365f4af3d100ec5f`，提交 `492c9f5`
- 内容类型：只读内容资产，无业务代码、无数据库迁移

## 1. 套件覆盖

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 25 | CRM 6、SCM 5、FIN 5、GRC 1、HCM 2、PAY 1、EXP 1、OAC 1、BI 3 |
| 可选单元（units 内 required: false） | 1 | 售后服务与工单 |
| 附加可选单元（optional_units 清单） | 6 | 资金与银企、固定资产、法务、内控审计、档案、AI 预测 |
| 未纳入单元 | 15 | 与分销日常运营弱相关（含 MOM 五单元、EAM 设施、PM 项目），按需单独售卖 |
| 新增缺口模块 | 11 | 见 gaps.md，其中 P0 3 项（价格返利引擎、全渠道订单、订单拆分履约） |

业务域：CRM、SCM、FIN、GRC、HCM、PAY、EXP、OAC、BI、AI（对应平台 10 个产品品牌口径）。

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 套件定位、目标客户、单元清单与版本、依赖与事件边、最小开通组合、售卖口径 |
| `menus.yaml` | 面向分销的菜单树，节点含 `app_id`、`route`、`permission`、`view_key` |
| `roles.yaml` | 18 个既有角色的分销职位映射与完整权限清单；未覆盖角色单列 |
| `kpis.yaml` | 18 张 KPI 卡，区分指标目录/页面口径/可配置/缺口四种状态 |
| `master-data/` | 组织、岗位、客户、供应商、物料、会计科目、仓库、经销商与字段映射 |
| `demo-flows.md` | 4 条端到端演示流程，含单据号、页面、跨域事件与验收断言 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表五个维度的差异 |
| `gaps.md` | 覆盖不到、需新增模块的清单与优先级 |

## 3. 安装顺序

仓库目前没有「套件安装器」，以下为人工可执行的实施顺序；每步均落在现有能力上。

1. **平台底座**：启动 `fl-gateway`、`fl-mid-iam`、`fl-mid-tenant`、`fl-mid-authz`、`fl-mid-audit`、`fl-biz-workbench`。
2. **域服务**：启动 `fl-biz-crm`、`fl-biz-scm`、`fl-biz-fin`、`fl-biz-grc`、`fl-biz-hcm`、`fl-biz-pay`、`fl-biz-expense`、`fl-biz-oac`、`fl-biz-bi`；需要 AI 预测时加 `fl-biz-ai`。
3. **应用订阅**：按 `suite.yaml` 的 `default_subscribed_apps` 写入 `wb_app_subscription`，渠道与订单单元同批开通。
4. **菜单**：按 `menus.yaml` 配置工作台分组与顺序（当前需人工配置或直接调工作台接口）。
5. **角色**：按 `roles.yaml` 的 `role_code` 给用户授权；权限码无需新增。
6. **主数据**：按 `master-data/schema.yaml` 的 `import_order` 导入 8 个 CSV（组织→岗位→客户→供应商→物料→科目→仓库→经销商）。
7. **KPI**：先启用指标目录中的既有指标，再按 `kpis.yaml` 配置页面 KPI 卡；缺口指标不配置。
8. **演示**：按 `demo-flows.md` 逐条走查，确认单据号与断言。

## 4. 验证清单

- [ ] `menus.yaml` 中每个 `app_id` 均存在于 `wb_app` 清单，且 `route` 与前端路由一致。
- [ ] `roles.yaml` 中每个权限码均能在 `backend/platform/iam/src/main/resources/db/migration` 的 `role_permission` 中找到。
- [ ] `kpis.yaml` 中 `metric_catalog` 状态的指标编码与 `backend/domains/bi` 的指标种子一致。
- [ ] `master-data` 每个 CSV 的表头与 `schema.yaml` 声明的目标表字段一致。
- [ ] `demo-flows.md` 中的单号前缀（`DLR-DST-`、`SO-2026-`、`PR-202612-`、`PO-202612-`、`GR-202612-`）与现有单据编码规则一致。
- [ ] 未新增任何业务代码、数据库迁移或权限码。

## 5. 假设与边界

- 「经销商」与「客户」是两套实体：`crm_channel_dealer` 与 `crm_account` 分别建档且无外键关联，实施时同名主体需两次建档。
- 返利金额依赖人工计算录入，本套件不承诺自动返利计算（G-01）。
- 无经销商门户与外协账号，渠道订单只能内部代录（G-09）。
- 无拆单与多仓履约，跨仓订单需人工拆分（G-10）。
- 字段级/流程级开关尚未实现，`differences.md` 中的开关均按「应用订阅」粒度描述。

## 6. 与其他套件的关系

7 个首发套件共用同一批 47 个单元，差异在组合、菜单、角色映射、主数据与演示流程。

- 与**连锁零售**：共用 CRM 渠道、SCM 库存、FIN 应收，差异在主轴——连锁零售以门店/会员/补货为主轴并默认开通售后与资产，商贸分销以多级渠道、价格政策、返利与赊销信用为主轴，默认开通物流与合同。
- 与**离散制造/流程制造**：共用 SCM 与 FIN，但分销不默认开通 MOM；分销采购的是成品，制造采购的是原料。
- 与**集团控股**：分销默认单法人多仓；多法人合并需叠加 `fl-fin-consolidation` 与内控审计。
