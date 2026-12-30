# 医疗健康行业套件（healthcare）

> **状态：MVP 已交付**。本套件已从 `industry-suites/_candidates/healthcare` 提升为首发可安装套件，包含门诊闭环垂直单元与医院运营后台组合。
>
> **已交付范围**：患者主索引、号源挂号、签到分诊接诊、医嘱与门诊病历、医疗收费、医保结算（CLN-V01/V02a/V02b/V03、FIN-V01a/V01b），后端 `fl-biz-cln:8104`（含 `/api/fin/medical` 扩展），前端 `frontend/apps/cln`（挂载 `/apps/cln`）。
>
> **仍未交付**：住院、手术麻醉、护理记录、病案首页与 ICD 质控、院感、体检报告、SPD/UDI、DRG/DIP 全量结算，见 `gaps.md`。售前必须书面声明边界，不得按「全院临床信息化」承诺。

## 1. 覆盖范围

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 34 | 门诊闭环 6 + 运营后台 28（P1-21 档案与知识按 1 个单元登记） |
| 垂直单元 | 6 | CLN-V01、CLN-V02a、CLN-V02b、CLN-V03、FIN-V01a、FIN-V01b |
| 可选单元（units 内 required: false） | 2 | 客户 360、售后服务与工单 |
| 附加可选单元（optional_units 清单） | 3 | 会员、物流、AI |
| 缺口 | 12 项 | 住院/手术/病案/院感/SPD/DRG-DIP 等，其中 4 项已部分交付 |

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 定位、MVP 交付块、单元与版本、依赖边、最小组合、售卖口径 |
| `menus.yaml` | 门诊闭环（`source_dir: frontend/apps/cln`）+ 6 组运营菜单，含 app_id / route / permission / view_key |
| `roles.yaml` | 既有角色映射 + 10 个 CLN_* 行业角色；剩余岗位缺口单列 |
| `kpis.yaml` | 22 张 KPI 卡，含门诊人次、挂号量、收费金额、医保结算率、回款差异率 |
| `master-data/` | 集团组织、岗位、客户、供应商、药品耗材、科目、药械库、房间 |
| `demo-flows.md` | 门诊闭环、医保结算、药品耗材、设备资产、预算、人事 6 条流程 |
| `differences.md` | 与标准版的菜单/开关/字段/流程/报表差异 |
| `gaps.md` | 12 项缺口、交付状态与优先级 |

## 3. 安装顺序（14 步编排）

1. `VALIDATE`：校验单元、权限、菜单、主数据与连接器声明。
2. `CREATE_INSTALL`：建安装单（幂等键去重）。
3. `RESOLVE_EXTENSIONS`：解析 CLN 独立域与 FIN 医疗扩展包依赖闭包。
4. `MATERIALIZE_APPS`：物化 6 个垂直应用入口与运营应用。
5. `APPLY_ROLES`：下发角色模板与 CLN_* 行业角色。
6. `APPLY_ENTITLEMENTS`：写 CLN/FIN 单元权益快照。
7. `PROVISION_EXTENSION_SCHEMA`：CLN 独立库与 FIN 医疗扩展表。
8. `BIND_CONNECTORS`：LIS/PACS/医保连接器，未就绪标记待配置。
9. `BOOTSTRAP_MASTER_DATA`：集团组织→岗位→客户→供应商→药品耗材→科目→药械库→房间。
10. `BOOTSTRAP_KPI`：启用运营与门诊 KPI。
11. `SAMPLE_DOCS`：样例患者、挂号、病历与收费单。
12. `APPLY_DATA_SCOPE`：院区/科室数据范围维度与默认规则。
13. `PUBLISH_EVENT`：发布安装完成/失败事件。
14. `ACTIVATE`：激活套件实例与应用订阅。

## 4. 验证清单

- [x] 单元编码 CLN-V01/V02a/V02b/V03、FIN-V01a/V01b 已登记 `SuiteUnits` 与 `platform-units.txt`。
- [x] 菜单 app_id 均属于对应单元的 appIds，路由指向 `frontend/apps/cln`（`/apps/cln`）。
- [x] 角色权限码全部在 `permission-catalog.txt`，角色码在 `role-catalog.txt`。
- [x] 网关权益前缀 `/api/cln`、`/api/fin/medical` 已映射到垂直单元。
- [x] 药品耗材 `batch_managed` 全为 TRUE，供应商分类符合预置。
- [x] demo 流程覆盖建档→挂号→就诊→病历→收费→医保结算。
- [ ] 院区/科室行级数据范围（依赖平台数据范围能力，见 G-12）。
- [ ] LIS/PACS 与医保平台连接器联调（依赖客户侧第三方系统）。

## 5. 假设与边界

- 本套件是「门诊闭环 + 运营后台」，不是全院 HIS/EMR；住院、手术、护理、病案、院感、体检与 DRG/DIP 不承诺。
- 医疗收入指标来自收费与结算事实，不再沿用订单确认口径。
- 院区/科室数据隔离未实现，多院区客户上线前需评估。
- 电子签名复用平台签章能力；无 CA 时按「账号 + 二次确认 + 留痕」降级并在合同约定。

## 6. 与其他套件关系

与集团控股、专业服务共用 HCM/FIN/SCM/EAM/GRC/OAC/BI；医疗独有 CLN 临床域与 FIN 医疗扩展包。与物流套件共用 SCM 库存与批次能力，但医疗不默认开通 TMS。
