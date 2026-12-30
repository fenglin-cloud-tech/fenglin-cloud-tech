# 物流运输行业套件（logistics）

> **状态：MVP 已交付**。本套件已从 `industry-suites/_candidates/logistics` 提升为首发可安装套件，包含公路运输执行与运费计费对账闭环，叠加仓配、客户、财务与人事运营。
>
> **已交付范围**：TMS 运输订单、调度与派车、GPS 轨迹与温控、运费计费与对账（SCM-TMS-01~04），后端 `fl-biz-scm:8094`（`/api/scm/tms`、`/api/scm/freight`），前端 `frontend/apps/tms`（挂载 `/apps/scm?tab=tms`，计费页 `/apps/scm?tab=freight`）。
>
> **仍未交付**：多式联运单证与报关、WMS 波次与拣选策略、危险品/冷链资质办理、冷机控制与能耗分析、VRP 全局最优调度、电子回单 POD 与客户门户，见 `gaps.md`。

## 1. 覆盖范围

| 维度 | 数量 | 说明 |
| --- | --- | --- |
| 默认开通单元（units 内 required: true） | 28 | 运输闭环 4 + 运营后台 24 |
| 垂直单元 | 4 | SCM-TMS-01、SCM-TMS-02、SCM-TMS-03、SCM-TMS-04 |
| 可选单元（units 内 required: false） | 2 | 渠道与经销、法务与诉讼 |
| 附加可选单元（optional_units 清单） | 6 | 档案、项目、设施、审计、AI、合并报表 |
| 缺口 | 10 项 | 多式联运、WMS、POD、危险品、最优调度等 |

## 2. 文件说明

| 文件 | 用途 |
| --- | --- |
| `suite.yaml` | 定位、MVP 交付块、单元与版本、依赖边、最小组合、售卖口径 |
| `menus.yaml` | 运输闭环（`source_dir: frontend/apps/tms`）+ 运营菜单，含 app_id / route / permission / view_key |
| `roles.yaml` | 既有角色映射 + 5 个 TMS_*/FLEET_MANAGER/DRIVER/FREIGHT_AUDITOR 行业角色 |
| `kpis.yaml` | 22 张 KPI 卡，含准时率、装载率、运费差异率、轨迹完整率、调度耗时 |
| `master-data/` | 总部与网点组织、岗位、客户、供应商/承运商、物料、科目、仓库、承运商、线路 |
| `demo-flows.md` | 接单调度、轨迹签收、计费对账、仓配、客户服务 5 条流程 |
| `differences.md` | 与标准版的菜单/开关/字段/流程/报表差异 |
| `gaps.md` | 10 项缺口、交付状态与优先级 |

## 3. 安装顺序（14 步编排）

1. `VALIDATE`：校验单元、权限、菜单、主数据与连接器声明。
2. `CREATE_INSTALL`：建安装单（幂等键去重）。
3. `RESOLVE_EXTENSIONS`：解析 SCM 宿主扩展包（TMS 四模块）依赖闭包与宿主版本。
4. `MATERIALIZE_APPS`：物化 4 个 TMS 应用入口与运营应用。
5. `APPLY_ROLES`：下发角色模板与调度/车队/司机/运费审核角色。
6. `APPLY_ENTITLEMENTS`：写 SCM/TMS 单元权益快照。
7. `PROVISION_EXTENSION_SCHEMA`：SCM 扩展表（运输订单、调度、定位、计费）。
8. `BIND_CONNECTORS`：GPS/JT808、TMS 厂商、电子发票连接器，未就绪标记待配置。
9. `BOOTSTRAP_MASTER_DATA`：组织→岗位→客户→供应商/承运商→物料→科目→仓库→承运商→线路。
10. `BOOTSTRAP_KPI`：启用运输、计费与运营 KPI。
11. `SAMPLE_DOCS`：样例运输订单、调度单、运单与计费单。
12. `APPLY_DATA_SCOPE`：法人/区域/网点数据范围维度与默认规则。
13. `PUBLISH_EVENT`：发布安装完成/失败事件。
14. `ACTIVATE`：激活套件实例与应用订阅。

## 4. 验证清单

- [x] 单元编码 SCM-TMS-01~04 已登记 `SuiteUnits` 与 `platform-units.txt`。
- [x] 菜单 app_id 均属于对应单元的 appIds，路由指向 `frontend/apps/tms`（`/apps/scm?tab=tms`）。
- [x] 角色权限码全部在 `permission-catalog.txt`，角色码在 `role-catalog.txt`。
- [x] 网关权益前缀 `/api/scm/tms`、`/api/scm/freight` 已映射到垂直单元。
- [x] demo 流程覆盖接单→调度→轨迹→签收→计费→对账→应收应付。
- [x] 运单唯一事实来源为 SCM-04，TMS 只保存引用与状态镜像。
- [ ] 网点维度行级数据范围（依赖平台数据范围能力，见 G-10）。
- [ ] GPS/JT808、TMS 厂商与电子发票连接器联调。
- [ ] 电子回单 POD 与客户自助门户（G-04/G-08）。

## 5. 假设与边界

- 本套件承诺「公路运输执行 + 运费计费对账」闭环，不承诺多式联运、报关、WMS、危险品资质与冷链深度。
- 客户已有 TMS 时按 BOUNDARY 模式只卖计费对账，不承诺调度闭环。
- 司机端为 H5/小程序，离线能力限于定位缓存与节点打卡缓存，不是原生 App。
- 运单状态只由 SCM-04 API 驱动；TMS 侧状态为镜像，需定期对账一致性。

## 6. 与其他套件关系

与商贸分销、连锁零售、制造套件共用 SCM 库存、采购与物流单元；物流独有 TMS 四模块扩展包。与医疗套件共用批次与温控字段，但医疗不默认开通 TMS。
