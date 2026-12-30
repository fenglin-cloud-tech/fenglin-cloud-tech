# 离散制造行业套件（manufacturing）

> 口径声明：首发套件按《01-行业套件设计》§3.3 的 7 个首发套件定义（离散制造、流程制造、商贸分销、连锁零售、建筑工程、专业服务、集团控股）确定，本套件对应「离散制造」；单元组合、菜单、角色与主数据均依据现有 47 个单元的真实能力收敛，未新增业务代码。

丰麟云枢（Fenglin Cloud Hub）企业综合管理操作系统上的离散制造业内容包：把现有业务单元按「订单到交付、采购到付款、设备到质量」三条主线组织成可演示、可安装、可交付的行业开通方案。

- 套件版本：1.0.0（内容资产版本）
- 单元版本：0.1.0（后端 `0.1.0-SNAPSHOT`、微应用 `0.1.0`；工作台为 `0.2.0`）
- 事实基线：`fenglin-cloud-hub` 分支 `trae/agent-365f4af3d100ec5f`，提交 `492c9f5`
- 内容类型：只读内容资产，无业务代码、无数据库迁移

## 1. 套件覆盖

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 25 | MOM 6（含 MOM-V01 制造成本核算）、SCM 4、FIN 5、EAM 1、HCM 2、PAY 1、EXP 1、GRC 1、OAC 1、BI 3 |
| 可选单元（units 内 required: false） | 6 | 物流与运输、设施与空间、培训与学习、内控与审计、档案管理、智能预测与 AI 应用 |
| 附加可选单元（optional_units 清单） | 4 | 客户 360、订单与履约、立项与计划、资金与银企 |
| 未纳入单元 | 13 | 与离散制造业日常运营弱相关，按需单独售卖 |
| 新增缺口模块 | 10 | 见 gaps.md，其中 P0 1 项（制造成本核算）已交付为 MOM-V01 |

业务域：MOM、SCM、FIN、EAM、HCM、PAY、EXP、GRC、OAC、BI、AI（对应平台 10 个产品品牌口径）。

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 套件定位、目标客户、单元清单与版本、依赖与事件边、最小开通组合、售卖口径 |
| `menus.yaml` | 面向离散制造业的菜单树，节点含 `app_id`、`route`、`permission`、`view_key` |
| `roles.yaml` | 27 个既有角色的离散制造业职位映射与完整权限清单；未覆盖角色单列 |
| `kpis.yaml` | 14 张 KPI 卡，区分指标目录/页面口径/可配置/缺口四种状态 |
| `master-data/` | 组织、岗位、客户、供应商、物料、会计科目、仓库、工作中心预置数据与字段映射 |
| `demo-flows.md` | 5 条端到端演示流程，含单据号、页面、跨域事件与验收断言 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表五个维度的差异 |
| `gaps.md` | 覆盖不到、需新增模块的清单与优先级 |

## 3. 安装顺序

仓库目前没有「套件安装器」，以下为人工可执行的实施顺序；每步均落在现有能力上。

1. **平台底座**：启动 `fl-gateway`、`fl-mid-iam`、`fl-mid-tenant`、`fl-mid-authz`、`fl-mid-audit`、`fl-biz-workbench`。
2. **域服务**：按需启动 `fl-biz-mom`、`fl-biz-scm`、`fl-biz-fin`、`fl-biz-eam`、`fl-biz-hcm`、`fl-biz-pay`、`fl-biz-expense`、`fl-biz-grc`、`fl-biz-oac`、`fl-biz-bi`、`fl-biz-ai`。
3. **应用订阅**：按 `suite.yaml` 的 `default_subscribed_apps` 写入 `wb_app_subscription`，MOM 五单元同批开通。
4. **菜单**：按 `menus.yaml` 配置工作台菜单分组与顺序（当前需人工配置或直接调工作台接口）。
5. **角色**：按 `roles.yaml` 的 `role_code` 给用户授权；权限码无需新增。
6. **主数据**：按 `master-data/schema.yaml` 的 `import_order` 导入 CSV（组织→岗位→客户→供应商→物料→科目→仓库→工作中心）。
7. **KPI**：先启用指标目录中 4 个既有指标，再按 `kpis.yaml` 配置页面 KPI 卡；缺口指标不配置。
8. **演示**：按 `demo-flows.md` 逐条走查，确认单据号与断言。

## 4. 验证清单

- [ ] `menus.yaml` 中每个 `app_id` 均存在于 `wb_app` 清单，且 `route` 与 `frontend/workbench/src/router.js` 一致。
- [ ] `roles.yaml` 中每个权限码均能在 `backend/platform/iam/src/main/resources/db/migration` 的 `role_permission` 中找到。
- [ ] `kpis.yaml` 中 `metric_catalog` 状态的 4 个指标编码与 `backend/domains/bi/src/main/resources/db/migration/V3__seed.sql` 一致。
- [ ] `master-data` 每个 CSV 的表头与 `schema.yaml` 声明的目标表字段一致。
- [ ] `demo-flows.md` 中的单号可在仓库种子数据中找到同前缀样例（如 `MPS-`、`WO-`、`PR-202612-`）。
- [ ] 未新增任何业务代码、数据库迁移或权限码。

## 5. 假设与边界

- 行业口径按《01-行业套件设计》§3.3 首发 7 套件定义确定，本套件对应「离散制造」；单元组合依据通用单元真实能力收敛，制造成本核算由 MOM-V01 补充，未新增通用单元。
- 制造域 5 个单元必须同批开通：单独开通工艺或质量无法形成闭环。
- 本套件不承诺制造成本核算、设备协议采集、有限产能优化，相关能力见 `gaps.md`。
- 字段级/流程级开关尚未实现，`differences.md` 中的开关均按「应用订阅」粒度描述。

## 6. 与其他套件的关系

7 个首发套件共用同一批 47 个通用单元，差异在组合、菜单、角色映射、主数据与演示流程。与流程制造套件同样默认开通 MOM 六单元（含成本核算），区别在能力口径：本套件按 BOM 多级展开、工艺路线与离散工序报工组织；流程制造套件按配方、批次效期与连续投料组织，且需 GRC 合同与补货计划。本套件不默认开通 CRM 渠道、PM 项目与资金银企（均为可选单元）。
