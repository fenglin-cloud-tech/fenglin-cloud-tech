# 零售连锁行业套件（retail-chain）

> 假设声明：仓库 README 与 `docs/architecture/01-三层架构详细设计.md` 未定义行业套件内容，本套件的行业划分、单元组合与主数据均为**本轮假设**，依据现有 47 个单元的真实能力收敛。


面向连锁商超、便利店、专卖连锁与区域零售集团的行业内容包，把现有业务单元组织为「会员增长 + 门店补货 + 渠道经销 + 总部管控」四层能力。

- 套件版本：1.0.0（内容资产版本）
- 单元版本：0.1.0（后端 `0.1.0-SNAPSHOT`、微应用 `0.1.0`；工作台为 `0.2.0`）
- 事实基线：`fenglin-cloud-hub` 提交 `492c9f5`
- 内容类型：只读内容资产

## 1. 覆盖范围

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元 | 24 | CRM 7、SCM 4、FIN 5、HCM 2、PAY 1、EXP 1、OAC 1、BI 3 |
| 可选单元 | 6 | 资产、设施、合同、内控审计、AI、物流 |
| 未纳入 | 17 | 制造、项目等与零售弱相关 |
| 缺口模块 | 11 | 其中 P0 2 项：POS、全渠道订单 |

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 定位、目标客户、20 个单元与版本、依赖边、最小组合、售卖口径 |
| `menus.yaml` | 6 个分组的菜单树，含 app_id / route / permission / view_key |
| `roles.yaml` | 18 个既有角色映射与完整权限；未覆盖门店角色单列 |
| `kpis.yaml` | 17 张 KPI 卡，明确页面口径/可配置/缺口 |
| `master-data/` | 组织、岗位、客户、供应商、物料、科目、仓库、经销商 |
| `demo-flows.md` | 会员、补货、渠道、售后 4 条端到端流程 |
| `differences.md` | 与标准版在菜单、开关、字段、流程、报表的差异 |
| `gaps.md` | 11 项缺口与优先级 |

## 3. 安装顺序

1. **平台底座**：网关、IAM、租户、授权、审计、工作台聚合。
2. **域服务**：`fl-biz-crm`、`fl-biz-scm`、`fl-biz-fin`、`fl-biz-hcm`、`fl-biz-pay`、`fl-biz-expense`、`fl-biz-oac`、`fl-biz-bi`。
3. **应用订阅**：按 `default_subscribed_apps` 写入 `wb_app_subscription`，会员与渠道同批开通。
4. **菜单**：按 `menus.yaml` 配置 6 个分组。
5. **角色**：按 `roles.yaml` 授权；门店店长暂以 `SALES_REP` 代理并记录在 `uncovered_roles`。
6. **主数据**：按 `master-data/schema.yaml` 导入；门店以 `WH-RTL-ST-*` 仓库与经销商双记录表达。
7. **KPI**：启用 4 个既有指标，配置会员/渠道/补货页面 KPI。
8. **演示**：按 `demo-flows.md` 走查。

## 4. 验证清单

- [ ] `menus.yaml` 的 app_id 与 route 均在 `wb_app` 清单与 `web/workbench/src/router.js` 中存在。
- [ ] `roles.yaml` 的权限码均存在于 IAM 迁移脚本。
- [ ] `master-data/08-dealer.csv` 的 `level` 取值在 A/B/C/D 内，`status` 在 APPROVED/PENDING 等经销商状态内。
- [ ] `kpis.yaml` 中 4 个 `metric_catalog` 指标编码与 BI 种子一致。
- [ ] `demo-flows.md` 单号前缀（MB/CP/SEG/DL/SR）与 CRM 种子数据一致。
- [ ] 未新增代码、迁移与权限码。

## 5. 假设与边界

- 行业划分与组合为本轮假设（仓库无行业套件定义）。
- 本套件定位为总部中台，不替代客户 POS；POS 与全渠道订单列为 P0 缺口。
- 门店主数据未建模，用仓库与经销商组合表达，存在数据冗余风险。
- 数据范围（按门店/区域隔离）未实现，跨门店可见性依赖角色授权粒度。

## 6. 与其他套件关系

与制造、物流、专业服务套件共用 CRM/SCM/FIN 单元，差异在会员、渠道、补货的菜单优先级与主数据；本套件不默认开通 MOM、PM。
