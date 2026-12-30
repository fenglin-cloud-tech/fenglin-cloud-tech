# 教育行业套件（education）

> **状态：MVP 已交付**。本套件已从 `industry-suites/_candidates/education` 提升为首发可安装套件，包含招生—学籍—教务—收费闭环与院校运营管理组合。
>
> **已交付范围**：招生与录取、学籍与异动、教务排课与考务、教育收费与退费（EDU-ADM/STU/ACA、EDU-FEE），后端 `fl-biz-edu:8105`（含 `/api/fin/education` 扩展），前端 `frontend/apps/edu`（挂载 `/apps/edu`）。
>
> **仍未交付**：在线教学、校园一卡通、实训室预约、成绩与学分制选课、教育主管全量上报，见 `gaps.md`。已保留老教务系统时按 BOUNDARY 模式交付招生、收费与学籍镜像。

## 1. 覆盖范围

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 32 | 招生—学籍—教务—收费 4 + 运营管理 28（P1-21 档案与知识按 1 个单元登记） |
| 垂直单元 | 4 | EDU-ADM、EDU-STU、EDU-ACA、EDU-FEE |
| 可选单元（units 内 required: false） | 1 | 会员与营销（校友/学员） |
| 附加可选单元（optional_units 清单） | 3 | 报价、AI、补货 |
| 缺口 | 12 项 | 在线教学、一卡通、实训、成绩、上报等 |

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 定位、MVP 交付块、单元与版本、依赖边、最小组合、售卖口径 |
| `menus.yaml` | 招生与教务闭环（`source_dir: frontend/apps/edu`）+ 运营菜单，含 app_id / route / permission / view_key |
| `roles.yaml` | 既有角色映射 + 5 个 EDU_* 行业角色；剩余岗位缺口单列 |
| `kpis.yaml` | 21 张 KPI 卡，含招生转化率、报到率、收缴率、退费率、排课冲突 |
| `master-data/` | 校区组织、岗位、客户、供应商、教材、科目、教材库、教室 |
| `demo-flows.md` | 招生录取、报到学籍、排课考务、收费退费、师资采购 5 条流程 |
| `differences.md` | 与标准版的菜单/开关/字段/流程/报表差异 |
| `gaps.md` | 12 项缺口、交付状态与优先级 |

## 3. 安装顺序（14 步编排）

1. `VALIDATE`：校验单元、权限、菜单、主数据与连接器声明。
2. `CREATE_INSTALL`：建安装单（幂等键去重）。
3. `RESOLVE_EXTENSIONS`：解析 EDU 独立域与 FIN 教育收费扩展包依赖闭包。
4. `MATERIALIZE_APPS`：物化 4 个垂直应用入口与运营应用。
5. `APPLY_ROLES`：下发角色模板与 EDU_* 行业角色。
6. `APPLY_ENTITLEMENTS`：写 EDU/FIN 单元权益快照。
7. `PROVISION_EXTENSION_SCHEMA`：EDU 独立库与 FIN 教育收费扩展表。
8. `BIND_CONNECTORS`：票据、代扣、聚合支付与教学平台连接器，未就绪标记待配置。
9. `BOOTSTRAP_MASTER_DATA`：校区组织→岗位→客户→供应商→教材→科目→教材库→教室。
10. `BOOTSTRAP_KPI`：启用招生、收费与运营 KPI。
11. `SAMPLE_DOCS`：样例报名单、录取通知、账单与课表。
12. `APPLY_DATA_SCOPE`：校区/院系数据范围维度与默认规则。
13. `PUBLISH_EVENT`：发布安装完成/失败事件。
14. `ACTIVATE`：激活套件实例与应用订阅。

## 4. 验证清单

- [x] 单元编码 EDU-ADM/STU/ACA/FEE 已登记 `SuiteUnits` 与 `platform-units.txt`。
- [x] 菜单 app_id 均属于对应单元的 appIds，路由指向 `frontend/apps/edu`（`/apps/edu`）；教育收费入口 `/apps/fin?tab=education`。
- [x] 角色权限码全部在 `permission-catalog.txt`，角色码在 `role-catalog.txt`。
- [x] 网关权益前缀 `/api/edu`、`/api/fin/education` 已映射到垂直单元。
- [x] demo 流程覆盖报名→录取→缴费→报到→排课→账单→退费。
- [ ] 校区/院系行级数据范围（依赖平台数据范围能力，见 G-11）。
- [ ] 票据、银行代扣与聚合支付连接器联调。
- [ ] 成绩、学分制选课与教育主管上报（G-01/G-12）。

## 5. 假设与边界

- 金额事实落在 FIN 教育收费表，EDU 侧只保存账单引用与缴费状态快照，禁止 EDU 自建金额。
- `studentId` 是 EDU 域唯一学生标识，报名阶段用 `applicationId`，报到时建立映射。
- 老教务系统仍在用时按 BOUNDARY 模式只交付招生、收费与学籍镜像，不承诺教务闭环。
- 学生与监护人属未成年人信息，证件号、手机号按敏感字段策略加密与脱敏。

## 6. 与其他套件关系

与集团控股、专业服务共用 HCM/FIN/SCM/EAM/OAC/PM/BI；教育独有 EDU 域与 FIN 教育收费扩展包。与医疗套件共用 FIN 扩展包机制，但收费项目、账单与退费规则互不共享。
