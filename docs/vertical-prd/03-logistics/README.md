# 03 · 物流运输闭环 MVP（logistics）

> 套件：`logistics`（候选，B2 批次）｜闭环：接单 → 调度 → 出车 → 轨迹 → 签收 POD → 计费 → 对账 → 应收/应付
> 交付形态：SCM 域内扩展包（`fl-biz-scm`，与宿主同进程）+ GPS 车联网连接器（iPaaS Worker）
> 边界：只做**公路整车/零担的运输执行与运费结算**；多式联运、报关、WMS 波次、危险品资质、冷链深度（除温控告警外）不做。

---

## 1. 目标与边界

### 1.1 目标客户

| 客户类型 | 规模 | 说明 |
| --- | --- | --- |
| 区域 3PL | 营收 5000 万元以上，自有车 10 台以上或外协承运商 5 家以上 | 首选；自有运力与外协运力并存，最需要调度与运费对账 |
| 专线运输 | 单条或多条干线，日 100-800 单 | 线路固定、计费规则集中，计费引擎收益最直接 |
| 仓配一体 | 1 个中心仓 + 3-20 个网点/前置仓 | 需要网点级数据范围与仓到店配送 |
| 冷链运输 | 冷藏车 5 台以上，日 30-200 单 | 只做温度阈值告警与温度曲线留证，不做冷机控制与能耗分析 |

共同特征（售前资格判定，缺一不建议按 MVP 承诺）：总部 + 分拨中心/网点两级组织；按客户合同约定时效与计费方式；存在「客户账单」与「承运商账单」双向对账。

### 1.2 闭环范围

```
客户合同/CRM 订单/手工/EDI
   → TMS 运输订单(需求受理、报价试算) → 确认(生成/关联既有运输计划+运单)
   → 调度池 → 智能候选 + 人工派车(车辆/司机/班次/路线/分段)
   → 出车(trip.started) → GPS 轨迹/围栏/温控 → 异常告警
   → 签收(复用 SCM-04 POST /api/scm/shipments/{id}/deliver) + 回单影像
   → 运费计费(规则/阶梯/附加费/税) → 客户/承运商对账 → 应收/应付
```

### 1.3 与既有 SCM-04 的关系（唯一运单 SoR）

| 事项 | 归属 | 说明 |
| --- | --- | --- |
| 承运商、线路价格 | SCM-04（既有） | `scm_carrier`、`scm_carrier_lane`，本闭环只读 + 引用，不重复建表 |
| 运输计划、运单、轨迹节点、运输异常、运费结算 | SCM-04（既有） | `scm_transport_plan`、`scm_shipment`、`scm_shipment_track`、`scm_transport_exception`、`scm_freight_settlement` |
| 运输订单（需求/指令） | SCM-V01a（新增） | `scm_tms_order`，**不是运单**；确认后调用 SCM-04 生成/关联计划与运单 |
| 调度、车辆、司机班次、路线、分段 | SCM-V01b（新增） | 派车后回写运单的车辆/司机快照与状态 |
| 定位、围栏、告警、温度 | SCM-V02（新增） | 节点仍写 SCM-04 `scm_shipment_track`，GPS 点写本模块 `scm_tms_position` |
| 计费规则、计费单、对账单 | SCM-V03（新增） | 输出结算行供 SCM-04 `scm_freight_settlement` 与 FIN 应收/应付 |

硬约束：**不得新增第二套运单 SoR**。TMS 侧只保存 `shipment_id` / `shipment_no` 引用与执行状态镜像；运单状态变更只能由 SCM-04 API 驱动。

宿主契约的唯一增量：SCM-04 现有端点无法回写运单的车辆/司机（`driver`、`vehicle_no` 列存在但无写接口）。本闭环依赖新增 `PATCH /api/scm/shipments/{shipmentId}/assignment`（**待补，见 SCM-V01b §11.3**），不 ALTER 内核表。

### 1.4 明确不做（售前必须书面声明）

- 多式联运（铁/水/空）单证与舱单：仅保留 `transport_mode` 字段与分段表，不承诺联运单证流转。
- 报关、商检、跨境清关资料。
- WMS 波次、拣选路径、库位策略（属 SCM-V08，B3/B4）。
- 危险品/冷链资质校验与到期提醒（属 HCM-V02 资质模块，MVP 只做已登记字段校验，不做资质办理）。
- 冷链深度：不做冷机远程控制、能耗分析、GSP 验证报告；只做**温度阈值告警 + 温度曲线留证**。
- 全局最优调度（VRP 多目标求解）：MVP 为「约束过滤 + 贪心评分 + 人工覆盖」，不做全局最优。
- 司机端原生 App 全功能：MVP 只做 H5/小程序的四件事（接单、上报定位、节点打卡、拍照回单）。
- 大客户 EDI 报文标准（CAND-12）、客户自助门户。

---

## 2. 模块与文档

| 模块 | 文档 | 交付形态 | 依赖单元 | core 能力 |
| --- | --- | --- | --- | --- |
| SCM-V01a TMS 运输订单 | [SCM-V01a-tms-order.md](SCM-V01a-tms-order.md) | EXT(SCM) | P2-11（宿主 SCM-04）、P1-13（CRM 订单）、P1-3 | `tms.order` |
| SCM-V01b 调度、派车与司机排班 | [SCM-V01b-dispatch.md](SCM-V01b-dispatch.md) | EXT(SCM) | P2-11、P0-2（司机/网点）、P0-5（车辆台账）、P1-7 | `tms.dispatch` |
| SCM-V02 GPS 轨迹、电子围栏与温控 | [SCM-V02-tracking.md](SCM-V02-tracking.md) | EXT(SCM)+CON | P2-11、SCM-V01b、PLT-V04 | `tms.tracking` |
| SCM-V03 运费计费与对账 | [SCM-V03-freight.md](SCM-V03-freight.md) | EXT(SCM) | P2-11、P1-3、P1-4、P1-6 | `freight.billing` |
| 契约 | [contracts/logistics.openapi.yaml](../contracts/logistics.openapi.yaml) | — | — | — |

`SCM-V01a` 与 `SCM-V01b` 共同构成蓝图 `SCM-V01 TMS 运单与智能调度`，**不新增模块编号**；两篇各自可独立交付，但只有两者同时上线才构成 `tms.dispatch` 闭环。

应用与入口：

| app_id | 入口路由 | 说明 |
| --- | --- | --- |
| `fl-scm-tms-order` | `/apps/scm?tab=tms&tv=order` | 运输订单受理、确认、状态跟踪 |
| `fl-scm-tms-dispatch` | `/apps/scm?tab=tms&tv=dispatch` | 调度池、派车、车辆、司机班次 |
| `fl-scm-tms-tracking` | `/apps/scm?tab=tms&tv=tracking` | 轨迹地图、围栏、告警、温度曲线 |
| `fl-scm-freight` | `/apps/scm?tab=freight` | 计费规则、计费单、对账单 |

事件总览（本闭环新增 15 条 = 主链 11 条 + 状态类 4 条，全部待登记；另有 1 条复用既有）：

| 事件 type | 生产模块 | 主要消费方 |
| --- | --- | --- |
| `fl.scm.tms.order.confirmed.v1` | SCM-V01a | SCM-V01b（入池）、SCM-V03、BI-V01 |
| `fl.scm.tms.dispatch.confirmed.v1` | SCM-V01b | SCM-V01a、SCM-V02、SCM-V03、HCM-V03 |
| `fl.scm.tms.dispatch.reassigned.v1` | SCM-V01b | SCM-V01a、SCM-V02、通知中心 |
| `fl.scm.tms.trip.started.v1` | SCM-V01b | SCM-V01a、SCM-V02、BI-V01 |
| `fl.scm.tms.trip.completed.v1` | SCM-V01b | SCM-V03、HCM-V03、BI-V01 |
| `fl.scm.tms.track.updated.v1` | SCM-V02 | SCM-V01a、CRM 客服、BI-V01 |
| `fl.scm.tms.geofence.alert.v1` | SCM-V02 | SCM-V01b、OAC 工作台、CRM |
| `fl.scm.tms.temperature.excursion.v1` | SCM-V02 | SCM-04（异常）、CRM、质量/理赔 |
| `fl.scm.freight.calculated.v1` | SCM-V03 | FIN 应收/应付、SCM-04、BI-V01 |
| `fl.scm.freight.rule.changed.v1` | SCM-V03 | SCM-V01a、FIN、审计中心 |
| `fl.scm.freight.reconciled.v1` | SCM-V03 | FIN、SCM-V01a（关单）、BI-V01 |
| `fl.scm.shipment.delivered.v1`（复用） | SCM-04 | 四个模块均消费 |
| `fl.crm.order.shipped.v1`（复用） | CRM | SCM-V01a（自动建单） |

---

## 3. 角色与权限矩阵

角色码分两类：**复用 IAM 既有角色**与**新增行业角色（须先在 IAM 落库，套件不得只写清单）**。行业岗位名仅作展示映射，授权以 `role_code` 为准。

| role_code | 来源 | 行业岗位 | 核心权限 | 数据范围 |
| --- | --- | --- | --- | --- |
| `TENANT_ADMIN` | 既有 | 信息主管 | 全部（含规则配置、围栏配置） | 全法人 |
| `FINANCE_MANAGER` | 既有（新增 4 个权限） | 财务经理 | `scm:freight:read/calc/reconcile`、`scm:freight:rule:write`、`scm:tms:read` | 全法人 |
| `FINANCE_ACCOUNTANT` | 既有 | 运费会计 | `scm:freight:read`、`scm:freight:calc`、`scm:freight:reconcile` | 本网点/本法人 |
| `TMS_DISPATCHER` | 新增，待 IAM 落库 | 调度员/单证员 | `scm:tms:read`、`scm:tms:order:write`、`scm:tms:dispatch:write`、`scm:tms:track:read` | 本网点（可授多网点） |
| `FLEET_MANAGER` | 新增，待 IAM 落库 | 车队主管 | `scm:tms:read`、`scm:tms:dispatch:write`、`scm:tms:dispatch:reassign`、`scm:tms:geofence:write`、`scm:tms:track:read` | 本车队（多网点） |
| `DRIVER` | 新增，待 IAM 落库 | 司机（司机端） | `scm:tms:track:read`、`scm:tms:dispatch:write`（仅本人任务：接单/出车/节点上报） | 仅本人任务 |
| `FREIGHT_AUDITOR` | 新增，待 IAM 落库 | 运费审核/对账专员 | `scm:freight:read`、`scm:freight:calc`、`scm:freight:reconcile` | 本法人 |
| `CRM_ACCOUNT_MANAGER` | 既有 | 客户经理 | `scm:tms:read`、`scm:tms:track:read` | 本人客户 |

权限码清单（本闭环新增，须登记 IAM 后方可写入套件清单，否则 `VALIDATE` 失败 `FL110107`）：

```
scm:tms:read              scm:tms:order:write       scm:tms:dispatch:write
scm:tms:dispatch:reassign scm:tms:track:read        scm:tms:geofence:write
scm:freight:read          scm:freight:calc          scm:freight:rule:write
scm:freight:reconcile
```

敏感字段可见性：司机身份证号、银行卡号、手机号由 PLT-V03 下发脱敏策略；调度列表默认展示「张*」「138****0000」，仅 `FLEET_MANAGER` 可申请明文查看并留痕。司机定位仅在**任务时段**内对 `TMS_DISPATCHER`/`FLEET_MANAGER` 可见，任务结束 24h 后按归档策略不可见（个人信息最小必要）。

---

## 4. 端到端主流程（G0 演示链路）

| # | 角色 | 动作 | 系统 | 事件 |
| --- | --- | --- | --- | --- |
| 1 | 单证员 | 录入/导入运输需求（起止、货物、重量体积、温控、时效、计费方式） | 生成 `DRAFT` 订单，调用 SCM-V03 试算参考价 | — |
| 2 | 单证员 | 提交订单 | `SUBMITTED`，按客户合同校验计费规则与时效 | — |
| 3 | 调度员 | 确认订单 | 生成 SCM-04 `scm_transport_plan`（`PLANNED`）并关联；订单 `CONFIRMED` | `fl.scm.tms.order.confirmed.v1`（新增） |
| 4 | 调度员 | 打开调度池，触发候选 | 按车型/载重/体积/线路/司机资质/工时余额过滤与评分，返回 Top3 | — |
| 5 | 调度员 | 确认派车 | 生成调度单 + 路线 + 分段，占用车辆与司机班次 | `fl.scm.tms.dispatch.confirmed.v1` |
| 6 | 系统 | 回写运单 | 调 SCM-04 计划派车生成运单，回写车辆/司机与状态 | — |
| 7 | 司机 | 司机端接单并出车 | 校验连续驾驶/日累计工时（超限告警不阻断），运单发车 | `fl.scm.tms.trip.started.v1` |
| 8 | 设备/司机 App | 上报定位与温度 | 写轨迹点、判断围栏进出/偏航/停留、温度越界 | `fl.scm.tms.track.updated.v1`、`fl.scm.tms.geofence.alert.v1`、`fl.scm.tms.temperature.excursion.v1` |
| 9 | 司机/收货人 | 签收 + 拍照回单 | 复用 SCM-04 签收；回单影像关联 | `fl.scm.shipment.delivered.v1`（既有） |
| 10 | 系统 | 行程结账 | 汇总里程/工时/异常，`trip.completed` | `fl.scm.tms.trip.completed.v1`（新增） |
| 11 | 运费会计 | 触发计费 | 按规则快照计算，输出计费单与明细 | `fl.scm.freight.calculated.v1` |
| 12 | 运费会计 | 客户/承运商对账 | 导入对方账单，逐单比对差异并处理 | `fl.scm.freight.reconciled.v1`（新增） |
| 13 | 财务 | 确认对账 | 生成 FIN 应收（客户）/应付（承运商）与 SCM-04 结算行 | — |
| 14 | 客户经理 | 客户侧发货通知 | CRM 订单发货状态回写 | `fl.crm.order.shipped.v1`（既有，反向引用） |

---

## 5. 角色 × 页面 × 权限（工作台视角）

| 页面 | `TMS_DISPATCHER` | `FLEET_MANAGER` | `DRIVER` | `FREIGHT_AUDITOR` | `FINANCE_MANAGER` |
| --- | --- | --- | --- | --- | --- |
| 运输订单列表/详情 | 读写 | 只读 | — | 只读 | 只读 |
| 调度池与派车 | 读写 | 读写 + 改派 | 只读本人 | — | — |
| 车辆与司机班次 | 只读 | 读写 | — | — | — |
| 轨迹地图与告警 | 只读 | 只读 + 确认告警 | 上报本人 | — | — |
| 计费规则 | — | — | — | 只读 | 读写 |
| 计费单/对账单 | — | — | — | 读写 | 只读 + 确认 |

---

## 6. 套件清单 v2 片段（`logistics` 2.0.0）

```yaml
suite: { code: logistics, version: 2.0.0, industry_code: LOGISTICS, status: review }
coverage: { covered_units: 24, added_modules: 4, optional_units: 2 }
capabilities:
  - { code: tms.order, module: SCM-V01a, required: true, closure: core }
  - { code: tms.dispatch, module: SCM-V01b, required: true, closure: core }
  - { code: tms.tracking, module: SCM-V02, required: true, closure: core }
  - { code: freight.billing, module: SCM-V03, required: true, closure: core }
  - { code: tms.pod, module: SCM-V04, required: false, closure: enhancement }
domains: []          # SCM 为宿主业务域（非独立域服务），通过 extensions 挂载
extensions:
  - { code: SCM-V01a, version: "1.0.x", required: true, host_domain: SCM, host_version: ">=1.0.0 <2.0.0" }
  - { code: SCM-V01b, version: "1.0.x", required: true, host_domain: SCM, host_version: ">=1.0.0 <2.0.0" }
  - { code: SCM-V02,  version: "1.0.x", required: true, host_domain: SCM, host_version: ">=1.0.0 <2.0.0" }
  - { code: SCM-V03,  version: "1.0.x", required: true, host_domain: SCM, host_version: ">=1.0.0 <2.0.0" }
connectors:
  - { code: gps-jt808, version: ">=1.0.0", required: true, capability: vehicle.telemetry, fallback: driver_app }
  - { code: tms-vendor, version: ">=1.0.0", required: false, capability: waybill.sync, fallback: manual_import }
  - { code: e-invoice, version: ">=1.0.0", required: false, capability: invoice.issue, fallback: manual_register }
data_scope:
  dimensions: [legal_entity, region, site]
compatibility:
  platform: ">=2.4.0 <3.0.0"
  domains: { SCM: ">=1.0.0 <2.0.0", FIN: ">=1.0.0 <2.0.0" }
```

安装模式：

| 模式 | 适用客户 | 说明 |
| --- | --- | --- |
| `STANDARD` | 无 TMS，全闭环 | 4 个模块全装，GPS 连接器必装（可暂标记待配置，降级为司机 App） |
| `BOUNDARY` | 已有 TMS，只买计费对账 | 只装 SCM-V03（+ 可选 V01a 订单镜像），`tms.dispatch`/`tms.tracking` 关闭；套件状态标 `BOUNDARY_ONLY`，不得承诺闭环 |

两种模式均不得跳过 `APPLY_DATA_SCOPE`；`BIND_CONNECTORS` 可标记待配置，但 `VERIFY_CAPABILITIES` 在 `closure: core` 四项未就绪时阻断激活。

---

## 7. 验收汇总（G1）

| # | 场景 | 期望 | 验证方式 |
| --- | --- | --- | --- |
| L-1 | 单网点日 500 单 | 接单→确认→派车全链可用，下单 P95 ≤ 800ms、确认 P95 ≤ 1.5s | k6 压测 + 埋点，连续 3 天 |
| L-2 | 调度耗时 | 相比人工 Excel 排车（基线 6 min/单）降至 ≤ 3.6 min/单，降幅 ≥ 40% | 种子客户 2 周工时记录对比 |
| L-3 | 并发派车 | 同一车辆/同一时段 20 并发派车，仅 1 单成功，其余 `FL230211`，无重复占用 | 并发脚本 |
| L-4 | 运费差异 | 计费单与客户/承运商账单差异 ≤ 1%，且每笔差异可下钻到规则/费率/重量来源 | 30 天账单比对 + 明细追溯 |
| L-5 | 轨迹完整率 | 连接器正常 ≥ 95%；连接器不可用降级 ≥ 80% | 轨迹报表 + 断连演练 |
| L-6 | 断连补传 | 设备离线 2h 后重连，补传点按原始时间落库且不产生重复点 | 断网演练 + 重复率统计 |
| L-7 | 回单回收率 | 签收后 48h 内回单影像 ≥ 90% | 回单报表 |
| L-8 | 越权 | 跨网点调度/跨法人查看运费 100% 拦截（403 + `FL2304xx`） | 越权用例集 |
| L-9 | 计费规则留痕 | 规则每次发布有版本、生效期、操作人与差异，历史计费单按快照重算一致 | 抽查 20 条规则版本 |
| L-10 | 温控告警 | 越界 10 min 内产生告警与事件，温度曲线可导出留证 | 冷链客户 5 车实测 |

> 说明：L-7「回单回收率」依赖 `SCM-V04 电子回单 POD`（P1，蓝图 B2 列为随 MVP 交付），本目录不展开其 PRD；POD 未交付时该项不作为 MVP 退出条件，但签收（`POST /api/scm/shipments/{id}/deliver`）不受影响。

---

## 8. 风险与降级

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| GPS 设备协议碎片（JT808/808 部标扩展、厂商私有码） | 轨迹不完整 | 连接器做协议适配 + 司机 App 兜底；轨迹完整率按「连接器可用/降级」双口径验收（95%/80%） |
| 客户计费规则复杂（多阶梯、最低收费、区域附加） | 计费争议 | 规则引擎 + 规则版本快照 + 人工覆盖与差异留痕；差异率 ≤ 1% 纳入 G1 |
| 司机不接受司机端 | 节点数据缺失 | 保留「调度代报节点」与「电话补录」两条人工通道，不硬依赖司机 App |
| 期间对账数据量大（月 1.5 万单） | 对账超时 | 按承运商 + 账期分批比对，异步任务 + 断点续跑；单批 ≤ 2000 单 |
| 运单 SoR 被复制 | 状态不一致 | 硬约束：运单只由 SCM-04 写入；TMS 侧状态为镜像，定期对账任务校验 `shipment.status` 与订单镜像一致性 |
| 网点数据范围未落地（PLT-V02 未交付） | 越权风险 | PLT-V02 未交付时只允许单法人单网点开通；多网点客户不得上线，售前书面声明 |
| 司机个人信息合规 | 监管风险 | 定位仅任务时段可见、24h 后归档；身份证/银行卡加密 + 白名单接口（PLT-V03） |

降级矩阵：

| 依赖不可用 | 降级行为 | 影响 |
| --- | --- | --- |
| `gps-jt808` | 司机 App 定位（每 60s/每 500m）+ 手工节点打卡；页面标注「设备轨迹缺失」 | 轨迹完整率 ≥ 80%，偏航/停留告警仅按 App 点判定 |
| `tms-vendor` | 外协运单与回单手工导入（Excel 模板），差异人工登记 | 外协单量占比高的客户上量变慢 |
| `e-invoice` | 运费发票手工登记票号与金额，税额按规则计算 | 开票周期变长，不影响对账 |
| FIN 应收/应付 | 对账确认后暂存「待抛账」，恢复后重放（幂等键 `frc:{reconNo}`） | 财务入账延后，不重复入账 |

---

## 9. 数据范围与组织模型

| 维度 | 用法 | 默认值 |
| --- | --- | --- |
| `legal_entity` | 法人隔离，运费与发票必须落法人 | 登录用户主法人 |
| `region` | 大区/区域看板与调度看板过滤 | 全部（总部）/ 本区域（区域经理） |
| `site` | 网点/分拨中心，订单与调度单必填 `site_id` | 用户所属网点 |

规则：总部看全部、区域看本区域、网点看本网点、司机看本人任务；应用层校验 + SQL 下推 + RLS 兜底三层一致；缓存 key 含数据范围指纹。跨网点调度需显式授予目标网点范围 + `scm:tms:dispatch:write`，否则 `FL230411`。

---

## 10. 交付边界声明（售前话术统一口径）

1. 本 MVP 承诺的是「公路运输执行 + 运费计费对账」闭环，**不承诺**多式联运、报关、WMS、危险品资质、冷链深度。
2. 运单以 SCM-04 为唯一事实来源；客户已有 TMS 时按 `BOUNDARY` 模式只卖计费对账，不得承诺调度闭环。
3. 轨迹完整率、调度耗时、运费差异、回单回收率四项指标以 G1 种子客户实测为准，未达标不得进入 G2。
4. 司机端为 H5/小程序，不是原生 App；离线能力限于定位缓存与节点打卡缓存。
5. 本套件为候选（B2），未通过 G1 前不得作为「已交付 TMS」对外宣传。
