# 丰麟云物流（运输管理 TMS）· 交付文档集总览

## 文档信息

| 项目 | 内容 |
| --- | --- |
| 产品名称 | 丰麟云物流（运输管理 TMS） |
| 所属平台 | 丰麟云枢（Fenglin Cloud Hub）· 企业综合管理操作系统 |
| 业务域 | SCM 供应链 · 物流运输闭环 |
| 产品单元 | SCM-TMS-01 运输订单、SCM-TMS-02 调度与派车、SCM-TMS-03 GPS 轨迹与温控、SCM-TMS-04 运费计费与对账 |
| 行业套件 | `industry-suites/logistics`（logistics 1.0.0，MVP 已交付） |
| 代码基线 | `fenglin-cloud-tech` 分支 `main`，提交 `3bc3683` |
| 后端实现 | `backend/domains/scm`（服务名 `fl-biz-scm`，端口 8094） |
| 前端实现 | `frontend/apps/tms`（Vue 3 微应用，独立构建为 `tms-app.js`，开发端口 5188） |
| 契约 | `docs/vertical-prd/contracts/logistics.openapi.yaml` |
| 文档版本 | 1.0.0 |
| 文档集编制 | 业务域产品组（业务域产品经理） |
| 编制日期 | 2026-12-22 |
| 密级 | 内部 · 可对客交付（售前须同步第 4 节「未实现能力声明」） |
| 状态 | 待评审 |

## 目录

- [1. 文档集清单](#1-文档集清单)
- [2. 事实来源与核验方式](#2-事实来源与核验方式)
- [3. 能力总览（已实现）](#3-能力总览已实现)
- [4. 未实现能力声明](#4-未实现能力声明)
- [5. 阅读路径](#5-阅读路径)
- [6. 文档约定](#6-文档约定)
- [7. 变更记录](#7-变更记录)

## 1. 文档集清单

| 序号 | 文件 | 内容 | 主要读者 |
| --- | --- | --- | --- |
| 00 | `00-README.md` | 交付总览、事实来源、能力边界、阅读路径 | 全体 |
| 01 | `01-需求规格说明书.md` | 目标客户、范围、角色、功能/非功能需求、验收标准 | 产品、售前、研发 |
| 02 | `02-功能与工作流设计.md` | 主流程、状态机、事件、幂等、异常与联动 | 产品、研发、测试 |
| 03 | `03-数据库设计.md` | 21 张表、索引、RLS、枚举字典、容量估算 | 研发、DBA |
| 04 | `04-接口文档.md` | 端点清单、请求响应、错误码、契约差异 | 研发、集成方 |
| 05 | `05-UIUX设计.md` | 4 模块页面、布局、交互、状态与权限视图 | 设计、前端、实施 |
| 06 | `06-测试用例.md` | 用例集、已执行结果、缺陷记录、出口准则 | 测试、交付 |
| 07 | `07-性能测试报告.md` | 实测环境、脚本、指标、瓶颈与建议 | 研发、运维 |
| 08 | `08-安全评估报告.md` | 等保映射、数据范围、司机隐私、越权实测 | 安全、售前、客户 IT |
| 09 | `09-部署运维手册.md` | 拓扑、配置、部署、监控、备份、故障处置 | 运维、实施 |
| 10 | `10-用户操作手册.md` | 调度员、司机、对账员操作指引 | 最终用户 |
| 11 | `11-系统管理员手册.md` | 网点、线路、车辆、运价、权限配置 | 客户系统管理员 |
| 12 | `12-交付与验收清单.md` | 交付物、验收用例、遗留问题、上线检查单 | 交付、客户 |

## 2. 事实来源与核验方式

本交付文档集只描述代码中真实存在的能力。逐项核验来源如下：

| 事实类别 | 事实来源（仓库路径） |
| --- | --- |
| 需求与边界 | `docs/vertical-prd/03-logistics/README.md`、`SCM-V01a-tms-order.md`、`SCM-V01b-dispatch.md`、`SCM-V02-tracking.md`、`SCM-V03-freight.md` |
| 开放契约 | `docs/vertical-prd/contracts/logistics.openapi.yaml` |
| 接口实现 | `backend/domains/scm/src/main/java/com/fenglin/cloud/scm/ScmTmsController.java`、`ScmFreightController.java`、`ScmMasterDataController.java`、`ScmEventController.java` |
| 业务实现 | `ScmTmsOrderService.java`、`ScmTmsDispatchService.java`、`ScmTmsTrackingService.java`、`ScmFreightService.java`、`ScmTmsSupport.java` |
| 数据模型 | `backend/domains/scm/src/main/resources/db/migration/V8__tms_freight.sql`、`V9__tms_driver_master.sql`、`V10__scm_customer_master.sql`、`V11__tms_driver_license_and_site_geo.sql`、`db/postgresql/V102__scm_tms_freight_rls.sql` |
| 事件 | `ScmTopics.java`、`ScmEventController.java` |
| 前端 | `frontend/apps/tms/src/App.vue`、`components/OrderModule.vue`、`DispatchModule.vue`、`TrackingModule.vue`、`FreightModule.vue`、`api.js`、`constants.js`、`permissions.js` |
| 套件配置 | `industry-suites/logistics/suite.yaml`、`roles.yaml`、`menus.yaml`、`kpis.yaml`、`gaps.md` |
| 部署形态 | `deploy/docker-compose.yml`（`fl-biz-scm`）、`backend/domains/scm/src/main/resources/application.yml`、`frontend/apps/tms/vite.config.js` |
| 自动化测试 | `backend/domains/scm/src/test/java/com/fenglin/cloud/scm/ScmTmsMvpTest.java`、`ScmTmsRlsMigrationTest.java` |

本轮实测（可复核）：

| 核验项 | 命令/方式 | 结果 |
| --- | --- | --- |
| 后端 TMS 自动化测试 | `mvn -o -B -pl backend/domains/scm -am test -Dtest='ScmTms*Test'` | 14 个用例全部通过（12 + 2），耗时 7.7s，构建成功 |
| 端到端链路 | k6 + Python 脚本驱动真实接口（H2 内存库） | 建单→确认→派车→出车→遥测→轨迹→完结算→签收→计费→对账全链 OK，详见 07 |
| 并发派车 | 10 并发同一车辆同时段派车 | 1 成功、9 返回 `FL230211`，无重复占用 |
| 遥测幂等 | 同一批次重复上报 | `accepted=0, duplicated=1` |
| 性能基线 | k6 混合负载（H2） | 详见 `07-性能测试报告.md` |

> 说明：本轮实测在 H2 内存库 + 单实例无网关环境完成，数据仅用于功能与相对性能基线，不等价于 PostgreSQL 生产容量。生产容量以 07 文档「待测项」为准。

## 3. 能力总览（已实现）

| 能力域 | 已实现内容 | 对应单元 |
| --- | --- | --- |
| 运输订单 | 建单（手工/合同/CRM/EDI 来源标识）、提交、确认（生成 SCM-04 运输计划）、取消（联动取消计划）、行级拆单、状态镜像、复杂条件查询、试算参考价 | SCM-TMS-01 |
| 调度派车 | 调度池、候选运力评分（约束过滤+启发式）、派车/改派、车辆台账、司机班次、车辆与司机 30 分钟时段占用、出车、完结算、趟次更正、取消 | SCM-TMS-02 |
| 轨迹温控 | 遥测批量入站（`JT808`/`DRIVER_APP`/`MANUAL` 三种来源标识）、5 分钟抽稀轨迹、节点回放、里程/时长/超速/停车/GPS 丢失汇总、电子围栏（圆形/多边形）、围栏进出与禁行告警、偏航告警、温度曲线与越界窗口、CSV 留证导出、告警响应/关闭/升级为运输异常 | SCM-TMS-03 |
| 计费对账 | 运价规则（方向/主体/线路/计费方式/阶梯/附加费/税率/版本快照）、单笔与批量计费、试算、人工调整、作废、客户应收与承运商应付双向对账、差异处理与核销、确认抛账（AR/AP 引用、结算单） | SCM-TMS-04 |

硬约束（已实现）：运单唯一事实来源是 SCM-04 `scm_shipment`；TMS 只保存 `shipment_id` / `shipment_no` 引用与状态镜像，不新增第二套运单。

## 4. 未实现能力声明

以下能力在仓库中**没有实现**，售前与交付不得承诺，需求文档中亦不作为本期验收项：

| # | 未实现项 | 现状（代码事实） | 影响 |
| --- | --- | --- | --- |
| N-01 | 开放 API（`/open/v1/scm/tms/*`） | 契约文件定义了三条开放端点，`backend/domains/scm` 中不存在对应控制器与 scope 校验 | 大客户 EDI/门户对接需另行开发 |
| N-02 | JT808 硬件协议接入 | 仅提供 HTTP 遥测入站接口，`source` 可取 `JT808` 字符串，但无部标报文解析、设备注册、心跳、连接器 Worker | 车机接入需自建协议网关后调用遥测接口 |
| N-03 | VRP 全局最优调度 | `optimize` 为「约束过滤 + 贪心打分」候选推荐（评分 60 + 装载率×0.3 + 资质加分），无路径求解器与路网矩阵 | 不做多目标最优，需人工选择候选 |
| N-04 | GPS 实时大屏 | 前端 `MiniRouteMap.vue` 为轨迹点位缩略图；无 WebSocket/SSE 推送、无全屏实时地图、无车辆实时图层 | 监控为「按运单查询刷新」，非实时大屏 |
| N-05 | 对账文件导入 | 对账仅支持请求体 `lines` 数组（JSON）传入对方账单，无 Excel/CSV 上传解析、无导入批次管理 | 对方账单需先转换后调用接口 |
| N-06 | 电子回单 POD 影像归档 | 签收复用 SCM-04 签收接口，TMS 无回单影像、电子签名、归档与回收率统计 | 回单回收率不可作为验收指标 |
| N-07 | 司机端原生 App | 无独立司机 App 工程；司机操作通过工作台 H5 与遥测接口完成 | 离线能力有限 |
| N-08 | 多式联运/报关/危险品资质 | 仅有 `transport_mode` 字段与分段结构，无单证、舱单、资质校验与到期提醒 | 不可替代多式联运平台 |
| N-09 | BI 运输/计费数据集 | `industry-suites/logistics/kpis.yaml` 中运输及时率等指标标记为 `gap` | 需另建数据集 |
| N-10 | 网点/区域行级数据范围（平台层） | TMS 已按请求头做网点/法人校验，平台 `@DataScope` 仍未落地，未接网关时默认放行 | 多网点客户必须由网关携带范围头 |

## 5. 阅读路径

| 角色 | 建议顺序 |
| --- | --- |
| 售前/客户业务 | 00 → 01 → 02 → 08（第 4 节数据范围）→ 12 |
| 产品/研发 | 01 → 02 → 03 → 04 → 06 |
| 测试 | 02 → 04 → 06 → 07 |
| 实施/运维 | 09 → 11 → 12 |
| 最终用户 | 10（按角色章节） |
| 安全/合规 | 08 → 03（RLS 章节）→ 04（鉴权章节） |

## 6. 文档约定

1. **路径写法**：源码路径一律写仓库相对路径（如 `backend/domains/scm/.../ScmTmsController.java`），便于按基线提交检索。
2. **错误码**：TMS 统一使用 `FL23xxxx` 段，服务内部常量定义于 `ScmTmsSupport`；平台通用错误为 `FL100xxx`。文档中错误码均标注 HTTP 状态。
3. **金额与数量精度**：金额 `DECIMAL(20,4)` 存储、展示 `2` 位；单价/费率 `DECIMAL(20,6)`；数量 `DECIMAL(20,4)`。
4. **时间**：接口出入参统一 ISO-8601；无时区时间按租户时区解释（`fl.scm.tenant-zone` / `FL_SCM_TENANT_ZONE`，缺省 JVM 时区）。数据库存 UTC。
5. **状态值**：接口与库内一律大写英文枚举，中文名称仅作展示（`statusLabel`）。
6. **「已实现 / 未实现」标记**：文档中凡出现「未实现」「待补」「预留」字样，均表示代码中不可用，不得作为验收依据。

## 7. 变更记录

| 版本 | 日期 | 变更内容 | 编制 | 评审 |
| --- | --- | --- | --- | --- |
| 1.0.0 | 2026-12-22 | 首次编制：基于 `main@3bc3683` 输出 13 份交付文档，含实测数据与未实现能力声明 | 业务域产品组 | 待评审 |
