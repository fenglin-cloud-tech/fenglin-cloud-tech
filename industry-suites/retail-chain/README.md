# 连锁零售行业套件（retail-chain）

> 口径声明：首发套件按《01-行业套件设计》§3.3 的 7 个首发套件定义（离散制造、流程制造、商贸分销、连锁零售、建筑工程、专业服务、集团控股）确定，本套件对应「连锁零售」；单元组合、菜单、角色与主数据均依据现有通用单元与零售前台垂直单元（CRM-V01/V02/V03）的真实能力收敛，未新增业务代码。

面向连锁商超、便利店、专卖连锁与区域零售集团的行业内容包，把现有业务单元组织为「零售前台 + 会员增长 + 门店补货 + 渠道经销 + 总部管控」五层能力。

- 套件版本：1.0.0（内容资产版本）
- 单元版本：0.1.0（通用单元）/ 1.0.0（CRM-V01/V02/V03）
- 事实基线：`fenglin-cloud-hub` 提交 `492c9f5`（零售前台基线为 `7d8c0cc`）
- 内容类型：只读内容资产

## 1. 覆盖范围

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 27 | CRM 10（含 CRM-V01/V02/V03）、SCM 4、FIN 5、HCM 2、PAY 1、EXP 1、OAC 1、BI 3 |
| 垂直单元 | 3 | POS 收银（CRM-V01）、全渠道订单（CRM-V02）、促销与价格（CRM-V03） |
| 可选单元（units 内 required: false） | 1 | 物流与运输 |
| 附加可选单元（optional_units 清单） | 5 | 资产、设施、合同、内控审计、AI |
| 未纳入 | 15 | 制造、项目等与零售弱相关 |
| 缺口模块 | 11 | P0 3 项已交付；商品中心、RFM、门店坪效等 8 项未交付 |

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 定位、目标客户、30 个单元与版本、依赖边、最小组合、售卖口径 |
| `menus.yaml` | 7 个分组的菜单树，含 app_id / route / permission / view_key |
| `roles.yaml` | 18 个既有角色映射与完整权限；未覆盖门店角色单列 |
| `kpis.yaml` | 17 张 KPI 卡，明确页面口径/可配置/缺口 |
| `master-data/` | 组织、岗位、客户、供应商、物料、科目、仓库、经销商 |
| `demo-flows.md` | 会员、补货、渠道、售后 4 条端到端流程 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表的差异 |
| `gaps.md` | 11 项缺口与优先级（G-01/G-02/G-03 已交付） |

## 3. 安装顺序

1. **平台底座**：网关、IAM、租户、授权、审计、工作台聚合。
2. **域服务**：`fl-biz-crm`、`fl-biz-scm`、`fl-biz-fin`、`fl-biz-hcm`、`fl-biz-pay`、`fl-biz-expense`、`fl-biz-oac`、`fl-biz-bi`。
3. **应用订阅**：按 `default_subscribed_apps` 写入 `wb_app_subscription`，零售前台（`fl-crm`）与会员、渠道同批开通。
4. **菜单**：按 `menus.yaml` 配置 7 个分组（零售前台 pos/omni/promo 页签随后端契约补齐）。
5. **角色**：按 `roles.yaml` 授权；门店店长暂以 `SALES_REP` 代理并记录在 `uncovered_roles`（收银权限已由 IAM V126 授予 SALES_REP/SALES_MANAGER）。
6. **主数据**：按 `master-data/schema.yaml` 导入；门店以 `crm_retail_store` 主档 + `WH-RTL-ST-*` 仓库双记录表达。
7. **KPI**：启用 4 个既有指标，配置会员/渠道/补货/收银页面 KPI。
8. **演示**：按 `demo-flows.md` 走查。

## 4. 验证清单

- [ ] `menus.yaml` 的 app_id 均在 `wb_app` 清单中存在（零售前台为 `fl-crm`，页签由 crm 微应用按契约读取）。
- [ ] `roles.yaml` 的权限码均存在于 IAM 迁移脚本。
- [ ] `suite.yaml` 的 `delivery_id`（CRM-V01/V02/V03）均在平台单元目录 `platform-units.txt` 中登记。
- [ ] `master-data/08-dealer.csv` 的 `level` 取值在 A/B/C/D 内，`status` 在 APPROVED/PENDING 等经销商状态内。
- [ ] `kpis.yaml` 中 4 个 `metric_catalog` 指标编码与 BI 种子一致。
- [ ] `demo-flows.md` 单号前缀（MB/CP/SEG/DL/SR）与 CRM 种子数据一致。
- [ ] 未新增代码与业务迁移；新增权限码与单元仅在平台目录与种子层登记。

## 5. 假设与边界

- 行业口径按《01-行业套件设计》§3.3 首发 7 套件定义确定，本套件对应「连锁零售」；单元组合依据通用单元与 CRM-V01/V02/V03 的真实能力收敛。
- 零售前台三单元已交付后端与契约（POS/全渠道/促销），crm 微应用页签尚未交付，售前需说明当前入口为契约先行。
- 门店主档已由 `crm_retail_store` 提供，但门店维度行级数据范围未实现，跨门店可见性依赖角色授权粒度。
- 商品企划、RFM、门店坪效与巡店仍为缺口，不承诺对应闭环。

## 6. 与其他套件关系

7 个首发套件共用同一批 47 个通用单元。与商贸分销套件共用 CRM 渠道、SCM 库存与 FIN 单元，差异在：连锁零售以零售前台/会员/门店/补货为主轴，商贸分销以多级渠道、价格返利与信用管理为主轴，且分销默认开通合同全生命周期。与离散制造、流程制造共用 SCM 与 FIN，但不默认开通 MOM 与 PM。
