# SCM-V01b · 调度、派车与司机排班

> 模块：`SCM-V01b`（`SCM-V01 TMS 运单与智能调度` 的调度子域）｜交付形态：`EXT`（宿主 `SCM`，同进程 `fl-biz-scm`）｜优先级：P0｜core 能力：`tms.dispatch`
> 上游拆分：与 `SCM-V01a` 共同构成蓝图 `SCM-V01`，不新增模块编号
> 契约：[contracts/logistics.openapi.yaml](../contracts/logistics.openapi.yaml)｜错误码段：`FL23`，序号块 `11-19`
> 边界：只做**调度池、候选生成、派车/改派、路线与分段、司机班次、车辆台账、出车与完结算**；订单受理见 `SCM-V01a`，定位见 `SCM-V02`；运单仍由 SCM-04 承载。

---

## 1 范围与边界

### 1.1 目标

1. 建立调度池：`CONFIRMED` 且未派车的运输订单自动进入，按城市/时效/温控/车型需求分组，调度员可批量挑选。
2. 候选生成：按「车型与载重/容积 → 线路可达 → 司机资质 → 司机工时余额 → 车辆可用时段 → 成本与准点率」六层过滤与评分，输出 Top3 候选（贪心 + 规则评分），**明确不做全局最优**。
3. 派车落库：一个调度单可含多张订单（合拼），生成路线与站点顺序，必要时拆为多段（`scm_tms_segment`，如干线 + 支线、自有车 + 外协）。
4. 回写运单：调用 SCM-04 计划派车生成运单，并回写车辆/司机快照与状态，保持运单唯一 SoR。
5. 司机排班：按班次维护司机可用时段，校验连续驾驶 ≤ 4h、日累计 ≤ 8h（**超限告警不硬阻断**），资质过期硬阻断。
6. 出车与完结算：司机端接单 → 出车（`trip.started`）→ 回场/签收（`trip.completed`），产出里程、工时、趟次供 HCM 计薪与 BI。

### 1.2 目标客户与规模

| 客户类型 | 规模 | 本模块价值 |
| --- | --- | --- |
| 区域 3PL | 自有车 10-80 台，外协 5-30 家，日 100-800 单 | 自有/外协混合调度，人工 Excel 排车耗时下降 ≥ 40% |
| 专线运输 | 日 100-500 单，班次固定 | 班次与线路强约束，减少空驶 |
| 仓配一体 | 网点 3-20 个，日 200-500 单 | 多点配送排序与合并 |
| 冷链 | 冷藏车 5-40 台 | 温控要求参与车型过滤（车型必须为冷藏车） |

### 1.3 明确不做

- 不做全局最优 VRP（多目标、多车多站、时间窗硬约束求解）；MVP 为规则过滤 + 贪心评分 + 人工覆盖。
- 不做车辆维修保养工单（属 EAM-01；本模块只读车辆可用状态，维保回写由 EAM 事件驱动 `scm_tms_vehicle.available=false`）。
- 不做司机考勤与薪酬计算（属 P0-3 考勤、P0-7 薪酬；本模块输出趟次与工时事实）。
- 不做外协承运商在线竞价（属 SCM 采购/询价）。
- 不做实时路况重算与动态改道（MVP 只在偏航告警时提示人工改派）。
- 不做多式联运换装作业编排（分段仅支持公路—公路，`transport_mode` 仅记录）。

### 1.4 与既有单元的边界

| 单元 | 关系 |
| --- | --- |
| SCM-04 物流与运输（宿主） | 派车调用 `POST /api/scm/transport-plans/{planId}/dispatch` 生成运单；出车调用 `POST /api/scm/shipments/{shipmentId}/depart`；签收复用 `POST /api/scm/shipments/{shipmentId}/deliver` |
| SCM-V01a 运输订单 | 上游。只消费 `CONFIRMED` 订单；调度单不反写订单业务字段，仅驱动状态镜像 |
| P0-2 组织人事 | 司机、网点、车队组织；司机为 HCM 员工 ID 副本 |
| P0-3 考勤与排班 | 可选：读取司机请假/调休，冲突时告警（不阻断） |
| P0-5 固定资产（EAM-01） | 车辆台账 SoR；本模块 `scm_tms_vehicle` 为**运营视图**（车型、载重、容积、冷藏能力、可用状态），资产价值与折旧在 EAM |
| P1-7 供应商/承运商（SCM-01） | 外协承运商准入与等级；本模块只引用 `carrier_id` |
| SCM-V03 运费计费 | 分段与趟次作为计费输入（里程、等待时长、装卸次数） |
| SCM-V02 轨迹 | 出车后定位上报；行程里程以轨迹回算优先，缺失时以路径规划里程兜底 |

---

## 2 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `TMS_DISPATCHER`（新增，待 IAM 落库） | `scm:tms:read`、`scm:tms:dispatch:write` | 本网点（可多网点授权） | 建调度单、派车、出车代报、完结 |
| `FLEET_MANAGER`（新增，待 IAM 落库） | `scm:tms:read`、`scm:tms:dispatch:write`、`scm:tms:dispatch:reassign`、`scm:tms:track:read` | 本车队（跨网点） | 改派、车辆与班次维护、工时超限审批 |
| `DRIVER`（新增，待 IAM 落库） | `scm:tms:track:read`、`scm:tms:dispatch:write`（仅本人任务） | 仅本人任务 | 接单、出车、节点打卡、完结算 |
| `TENANT_ADMIN`（既有） | 全部 | 全法人 | 车辆/班次/阈值配置 |
| `FINANCE_MANAGER`（既有） | `scm:tms:read`、`scm:freight:read` | 全法人 | 只读里程与趟次，用于成本核对 |
| `FREIGHT_AUDITOR`（新增，待 IAM 落库） | `scm:tms:read` | 本法人 | 只读分段与里程，用于计费核对 |

权限码：`scm:tms:read`、`scm:tms:dispatch:write`、`scm:tms:dispatch:reassign`、`scm:tms:track:read`。`DRIVER` 的 `scm:tms:dispatch:write` 受「仅本人任务」策略约束：请求目标 `dispatch_id` 的 `driver_id` 必须等于 `sub`，否则 `FL230411`。

字段级：司机身份证号、驾驶证号、手机号、银行卡号按 PLT-V03 脱敏；`DRIVER` 仅见本人档案；调度列表手机号默认脱敏，`FLEET_MANAGER` 可申请明文并留痕。

---

## 3 主流程

### 3.1 调度池与候选

1. `fl.scm.tms.order.confirmed.v1` 消费 → 订单入池（按 `origin_city`/`dest_city` + `required_pickup_at` 分桶）。
2. 调度员在多选订单后点「生成候选」，`POST /api/scm/tms/routes/optimize`：
   - 请求：`orderIds[]`、`siteId`、`planDate`、`preferSelfOwned`（默认 true）、`maxCandidates`（默认 3）。
   - 过滤层 1（车型）：温控订单 → 冷藏车；重量/体积 → 额定载重与容积 ≥ 合计 × 1.05（装载率上限 95%）。
   - 过滤层 2（车辆可用）：`scm_tms_vehicle.status=AVAILABLE` 且当日无冲突调度、无 EAM 维保占用。
   - 过滤层 3（司机资质）：驾驶证准驾车型匹配、从业资格证在有效期、危险品/冷链资质按货类要求（只校验已登记字段，不做资质办理）。
   - 过滤层 4（工时）：当日已排班时长 + 本趟预计时长 ≤ 日上限 8h；超出则标 `WARN_TIME_LIMIT` 仍可派（不阻断）。
   - 过滤层 5（线路）：`scm_carrier_lane` 或历史路径可达，`transit_hours` 满足最迟到货时间。
   - 评分（0-100）：装载率 30%、准点率 25%、单公里成本 20%、司机熟悉线路 15%、空驶里程 10%。
   - 输出：候选列表（车辆 + 司机 + 预估里程/时长/成本/风险标记）+ 推荐站点顺序。
3. 候选结果不落库（缓存 10 分钟，key 含数据范围指纹），避免污染调度事实。

### 3.2 建调度单与派车

1. `POST /api/scm/tms/dispatches`：提交 `orderIds[]`、`dispatchDate`、`vehicleId`（可空，空则由 assign 决定）、`driverId`（可空）、`routeMode`（`SINGLE`/`MULTI_STOP`）、`segments[]`（多段时必填）、`remark`。
2. 事务内校验：订单均为 `CONFIRMED` 且未派车；车辆与司机时段唯一（`UNIQUE(tenant_id, vehicle_id, window_start, window_end)` 类约束，落库前预检）；载重/容积不超限。
3. 生成 `scm_tms_dispatch`（`DRAFT`）+ `scm_tms_dispatch_line`（订单映射，含装载重量体积）+ `scm_tms_route` + `scm_tms_route_stop`（起点→各装卸点→终点，含计划到离时间）。
4. `POST /api/scm/tms/dispatches/{id}/assign`：
   - 校验 `version`、司机班次（`scm_tms_driver_shift` 存在且未封闭）、资质、工时；
   - 调 SCM-04 `POST /api/scm/transport-plans/{planId}/dispatch` 生成运单（每个订单一个运单；多订单合拼时逐单生成并记录映射）；
   - 调宿主待补端点 `PATCH /api/scm/shipments/{shipmentId}/assignment` 回写 `driver`、`vehicle_no`（**宿主增量，见 §11.3**）；
   - 调度单 `ASSIGNED`，写 `shipment_id` 映射，订单置 `DISPATCHED`；
   - 写 Outbox `fl.scm.tms.dispatch.confirmed.v1`。
5. 幂等键：`tms.dispatch.assign:{dispatchId}:{version}`；重复提交返回首次结果，不重复生成运单。

### 3.3 改派

1. 仅 `ASSIGNED` 且未出车（`trip_started_at IS NULL`）允许改派；已出车必须走运输异常并改派（SCM-04 `scm_transport_exception` + 本模块新调度单）。
2. `POST /api/scm/tms/dispatches/{id}/reassign`，必填 `reason`、`newVehicleId`/`newDriverId`（至少一项变更），可选 `newSegmentId`（仅改某一段的承运车辆）。
3. 处理：原车辆/司机时段释放；新时段占用；SCM-04 运单车辆/司机快照更新；调度单 `reassign_count+1`；写 `fl.scm.tms.dispatch.reassigned.v1`。
4. 改派不改变运单号与订单号，仅更新执行主体；历史改派记录追加写 `scm_tms_dispatch` 的 `reassign_log jsonb`（只追加）。

### 3.4 出车与完结算

1. 司机端（或调度代报）`POST /api/scm/tms/dispatches/{id}/start`：校验班次未封闭、车辆可用；调 SCM-04 `POST /api/scm/shipments/{shipmentId}/depart`；录 `trip_started_at`、`start_odometer_km`；写 `fl.scm.tms.trip.started.v1`。
2. 行程中由 `SCM-V02` 累加定位点；调度可手工补节点（`POST /api/scm/shipments/{shipmentId}/tracks`）。
3. 完结算：签收后（`fl.scm.shipment.delivered.v1`）或司机回场打卡，`POST /api/scm/tms/dispatches/{id}/complete`：
   - 计算 `actual_distance_km`（轨迹回算优先，缺失用路径规划里程 × 系数）、`driving_minutes`、`idle_minutes`、`waiting_minutes`；
   - 写 `trip_completed_at`、`end_odometer_km`；调度单 `COMPLETED`；
   - 写 `fl.scm.tms.trip.completed.v1`（含趟次事实，供 HCM 计薪与 BI）。
4. 趟次事实只追加不修改；若事后发现里程异常，走「趟次更正」`POST /api/scm/tms/dispatches/{id}/adjust`（`FLEET_MANAGER`），保留原值与更正原因。

### 3.5 司机排班

1. `POST /api/scm/tms/driver-shifts`：`driverId`、`shiftDate`、`startAt`/`endAt`、`shiftType`（`DAY`/`NIGHT`/`LONG_HAUL`）、`vehicleId`（可选绑定）、`maxDrivingMinutes`（默认 480）。
2. 班次不重叠校验：同司机同日班次区间不得相交，否则 `FL230112`。
3. 派车时按班次判断司机是否可用；班次外派车需 `override=true` + `FLEET_MANAGER` 权限，写审计。
4. 连续驾驶与日累计校验：由轨迹/出车时间计算，超限产生告警（`scm_tms_alert`，类型 `DRIVING_LIMIT`），**不硬阻断**派车与出车，只在页面与工作台提示。

---

## 4 异常流程

| # | 异常 | 触发条件 | 系统处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 订单不满足派车条件 | 订单非 `CONFIRMED` 或已派车 | 从待选列表剔除，提交时拒绝该订单 | 是 | `FL230212` |
| E2 | 车辆载重/容积不足 | 合计重量 > 额定 × 0.95 或体积超限 | 拒绝，提示拆单或换车型 | 是 | `FL230214` |
| E3 | 温控订单配普通车 | 订单 `is_temp_controlled=true` 且车辆非冷藏 | 拒绝 | 是 | `FL230214` |
| E4 | 司机资质过期/不匹配 | 准驾不符或从业资格证过期 | 拒绝，提示更换司机 | 是 | `FL230213` |
| E5 | 并发派车抢同一车/司机 | 两个调度同时分配同一时段 | 唯一约束 + 版本号拦截，后到者失败 | 是 | `FL230211` / `FL230311` |
| E6 | 司机班次不存在/已封闭 | 无有效班次或班次已结算 | 拒绝，提示先建班次或走 override | 是 | `FL230611` |
| E7 | 工时超限 | 日累计 > 480min 或连续驾驶 > 240min | 告警 + 页面红标，允许继续（记 `override_by`） | 否 | — |
| E8 | 改派时已出车 | `trip_started_at` 非空 | 拒绝改派，提示走异常改派 | 是 | `FL230212` |
| E9 | 路径优化无可行候选 | 过滤后候选为空 | 返回空候选 + 排除原因明细（`rejectedReasons[]`） | 是（不报错码 500） | `FL230214` |
| E10 | 站点坐标缺失 | `routeStop` 缺 lat/lng | 拒绝优化与建单 | 是 | `FL230113` |
| E11 | SCM-04 派车失败 | 计划派车接口 4xx/5xx | 事务回滚，调度单保持 `DRAFT`，可重试 | 是 | `FL230711` |
| E12 | 宿主回写端点不可用 | `PATCH /shipments/{id}/assignment` 未发布 | 调度成功但车辆/司机仅存于 TMS，页面标注「运单未回写」并进重试队列 | 否 | `FL230711` |
| E13 | 跨网点派车 | 订单 `site_id` 超范围或司机非本车队 | 拒绝并审计 | 是 | `FL230411` |
| E14 | 资源不存在 | 调度单/车辆/司机/班次 ID 无效 | 404（不暴露跨租户存在性） | 是 | `FL230511` |
| E15 | 派车并发过高 | 单网点 > 20 QPS 或队列深度 > 500 | 限流 | 是 | `FL230811` |
| E16 | 车辆被 EAM 标记维保 | `scm_tms_vehicle.status=MAINTENANCE` | 从候选剔除，强制指派拒绝 | 是 | `FL230214` |

---

## 5 状态机

### 5.1 调度单 `scm_tms_dispatch`

| 状态 | 含义 | 允许动作 | 迁移后状态 | 副作用事件 |
| --- | --- | --- | --- | --- |
| `DRAFT` | 已建单未派车 | 编辑、派车、取消 | `ASSIGNED`、`CANCELLED` | — |
| `ASSIGNED` | 已派车（运单已生成） | 改派、出车、取消（未出车） | `IN_PROGRESS`、`ASSIGNED`（改派自返）、`CANCELLED` | `fl.scm.tms.dispatch.confirmed.v1`、`fl.scm.tms.dispatch.reassigned.v1` |
| `IN_PROGRESS` | 已出车 | 完结算、异常上报 | `COMPLETED` | `fl.scm.tms.trip.started.v1` |
| `COMPLETED` | 已完结 | 趟次更正（追加记录） | — | `fl.scm.tms.trip.completed.v1` |
| `CANCELLED` | 已取消 | 只读 | — | `fl.scm.tms.dispatch.cancelled.v1`（新增待登记） |

非法迁移：`DRAFT→IN_PROGRESS`、`IN_PROGRESS→ASSIGNED`、`COMPLETED→*`，返回 `FL230212`。

### 5.2 运单（SCM-04，只引用）

| 运单状态 | 触发方 | 本模块动作 |
| --- | --- | --- |
| `CREATED` | 派车（本模块调用 SCM-04） | 记录映射、调度单 `ASSIGNED` |
| `IN_TRANSIT` | 出车（本模块调用 SCM-04 depart） | 调度单 `IN_PROGRESS` |
| `DELIVERED` | 签收（SCM-04，POD 复用） | 推送完结算入口 |
| `EXCEPTION` | 运输异常（SCM-04） | 调度单保持 `IN_PROGRESS`，页面展示异常 |

### 5.3 车辆 `scm_tms_vehicle`

`AVAILABLE`（可用）↔ `IN_USE`（执行中，由调度自动置位）↔ `MAINTENANCE`（维保，EAM 事件驱动）→ `RETIRED`（退役，终态）。`MAINTENANCE→AVAILABLE` 需 EAM 事件或 `FLEET_MANAGER` 手工确认并留痕。

### 5.4 司机班次 `scm_tms_driver_shift`

`PLANNED` → `ACTIVE`（司机接单/出车）→ `CLOSED`（完结算或跨日自动关闭）；`PLANNED → CANCELLED`（未使用）。`CLOSED`/`CANCELLED` 后再派车返回 `FL230611`。

---

## 6 核心实体与字段

公共必备字段同 `00-common-contract.md` §3（下表省略）。

### 6.1 `scm_tms_dispatch`（调度单，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | `dsp_` 前缀 ULID |
| `dispatch_no` | varchar(40) | 是 | `DSP{yyyyMMdd}{6 位}`，`UNIQUE(tenant_id, dispatch_no)` |
| `legal_entity_id` / `region_id` / `site_id` | char(26) | 是 | 数据范围维度 |
| `fleet_id` | char(26) | 否 | 车队（HCM 组织副本） |
| `dispatch_date` | date | 是 | 调度日期 |
| `route_mode` | varchar(16) | 是 | `SINGLE`/`MULTI_STOP` |
| `vehicle_id` / `vehicle_no` | char(26)/varchar(32) | 否 | 派车后必填 |
| `driver_id` / `driver_name` | char(26)/varchar(64) | 否 | 司机（HCM 员工副本） |
| `driver_shift_id` | char(26) | 否 | 班次引用 |
| `carrier_id` | char(26) | 否 | 外协承运商（自有车为空） |
| `is_outsourced` | boolean | 是 | 是否外协 |
| `window_start` / `window_end` | timestamptz | 是 | 占用时段（唯一约束组成部分） |
| `planned_distance_km` / `actual_distance_km` | numeric(12,2) | 否 | 规划/实际里程 |
| `planned_minutes` / `driving_minutes` | integer | 否 | 规划时长/实际驾驶分钟 |
| `idle_minutes` / `waiting_minutes` | integer | 否 | 怠速/等待分钟（计费附加费输入） |
| `load_weight` / `load_volume` | numeric(20,4) | 是 | 装载合计 |
| `load_rate` | numeric(6,2) | 是 | 装载率百分比 |
| `trip_started_at` / `trip_completed_at` | timestamptz | 否 | 出车/完结 |
| `start_odometer_km` / `end_odometer_km` | numeric(12,2) | 否 | 里程表读数 |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `reassign_count` | integer | 是 | 默认 0 |
| `reassign_log` | jsonb | 否 | 改派追加记录（只追加） |
| `override_by` / `override_reason` | char(26)/varchar(200) | 否 | 工时/班次越权放行留痕 |
| `cancelled_at` / `cancel_reason` | timestamptz/varchar(200) | 否 | |
| `remark` | varchar(500) | 否 | |

```
UNIQUE (tenant_id, dispatch_no)
UNIQUE (tenant_id, vehicle_id, window_start, window_end) WHERE status IN ('ASSIGNED','IN_PROGRESS')
UNIQUE (tenant_id, driver_id, window_start, window_end) WHERE status IN ('ASSIGNED','IN_PROGRESS')
INDEX  (tenant_id, site_id, dispatch_date, status)
INDEX  (tenant_id, driver_id, dispatch_date)
```

### 6.2 `scm_tms_dispatch_line`（调度明细：订单 × 调度）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `dispatch_id` | char(26) | 是 | |
| `order_id` / `order_no` | char(26)/varchar(40) | 是 | 运输订单引用 |
| `line_no` | integer | 是 | `UNIQUE(tenant_id, dispatch_id, line_no)` |
| `plan_id` / `shipment_id` | char(26) | 否 | SCM-04 引用（派车后回填） |
| `pickup_seq` / `delivery_seq` | integer | 是 | 站点顺序 |
| `weight` / `volume` / `package_count` | numeric(20,4)/numeric(20,4)/integer | 是 | 装载量 |
| `status` | varchar(16) | 是 | `PENDING/LOADED/DELIVERED` |

### 6.3 `scm_tms_route`（行程路线）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `dispatch_id` | char(26) | 是 | 1:1 |
| `route_mode` | varchar(16) | 是 | `SINGLE`/`MULTI_STOP` |
| `total_distance_km` | numeric(12,2) | 是 | 规划里程 |
| `total_duration_min` | integer | 是 | 规划时长 |
| `optimize_strategy` | varchar(24) | 是 | `GREEDY_SCORE`（MVP 唯一值）/`MANUAL` |
| `optimize_score` | numeric(6,2) | 否 | 综合评分 |
| `optimized_at` | timestamptz | 否 | |
| `threshold_deviation_km` | numeric(8,2) | 是 | 偏航阈值（默认 5.0），供 SCM-V02 判定 |

### 6.4 `scm_tms_route_stop`（站点）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `route_id` | char(26) | 是 | |
| `seq` | integer | 是 | `UNIQUE(tenant_id, route_id, seq)` |
| `stop_type` | varchar(16) | 是 | `PICKUP/DELIVERY/RETURN/DEPOT` |
| `order_id` | char(26) | 否 | 关联订单 |
| `address` / `city` | varchar(256)/(64) | 是 | |
| `lat` / `lng` | numeric(10,6) | 是 | |
| `planned_arrive_at` / `planned_leave_at` | timestamptz | 否 | |
| `actual_arrive_at` / `actual_leave_at` | timestamptz | 否 | 由轨迹/打卡回填 |
| `geofence_id` | char(26) | 否 | 关联围栏（SCM-V02） |

### 6.5 `scm_tms_driver_shift`（司机班次）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `driver_id` / `driver_name` | char(26)/varchar(64) | 是 | |
| `shift_date` | date | 是 | |
| `start_at` / `end_at` | timestamptz | 是 | `end_at > start_at` |
| `shift_type` | varchar(16) | 是 | `DAY/NIGHT/LONG_HAUL` |
| `vehicle_id` | char(26) | 否 | 绑定车辆 |
| `max_driving_minutes` | integer | 是 | 默认 480 |
| `max_continuous_minutes` | integer | 是 | 默认 240 |
| `status` | varchar(16) | 是 | 见 §5.4 |

`UNIQUE (tenant_id, driver_id, shift_date, start_at)`；`INDEX (tenant_id, driver_id, shift_date)`。

### 6.6 `scm_tms_vehicle`（车辆运营视图）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `vehicle_no` | varchar(32) | 是 | 车牌，`UNIQUE(tenant_id, vehicle_no)` |
| `asset_id` | char(26) | 否 | EAM 资产 ID（SoR 在 EAM） |
| `vehicle_type` | varchar(24) | 是 | `VAN/BOX_TRUCK/FLATBED/REFRIGERATED/CONTAINER` |
| `is_refrigerated` | boolean | 是 | 冷藏能力 |
| `temp_min_c` / `temp_max_c` | numeric(6,2) | 否 | 可服务温区 |
| `rated_weight_kg` / rated_volume_m3 | numeric(20,4) | 是 | 额定载重/容积 |
| `max_load_rate` | numeric(6,2) | 是 | 装载率上限，默认 95 |
| `owner_type` | varchar(16) | 是 | `SELF`/`OUTSOURCED` |
| `carrier_id` | char(26) | 否 | 外协承运商 |
| `device_id` | varchar(64) | 否 | GPS 设备号（JT808 终端号） |
| `site_id` | char(26) | 是 | 归属网点 |
| `status` | varchar(16) | 是 | 见 §5.3 |
| `next_maintenance_at` | date | 否 | EAM 维保计划只读镜像 |

### 6.7 `scm_tms_segment`（运输分段）

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `dispatch_id` | char(26) | 是 | |
| `seq` | integer | 是 | `UNIQUE(tenant_id, dispatch_id, seq)` |
| `segment_type` | varchar(16) | 是 | `LINEHAUL`（干线）/`FEEDER`（支线） |
| `transport_mode` | varchar(16) | 是 | MVP 仅 `TRUCK` |
| `carrier_id` / `vehicle_id` / `driver_id` | char(26) | 否 | 每段执行主体 |
| `from_stop_seq` / `to_stop_seq` | integer | 是 | 关联 `route_stop.seq` |
| `distance_km` | numeric(12,2) | 是 | 分段里程，计费输入 |
| `status` | varchar(16) | 是 | `PLANNED/IN_PROGRESS/DONE` |

### 6.8 SoR 归属

| 数据 | SoR | 本模块行为 |
| --- | --- | --- |
| 调度单、路线、站点、班次、分段 | 本模块 | 唯一写入方 |
| 车辆资产价值、折旧、维保 | EAM-01（P0-5） | 只读镜像运营视图 |
| 司机档案、组织、网点 | HCM（P0-2） | 只引用 ID 与姓名副本 |
| 运单及其状态 | SCM-04 | 只调用 API，不直写 |
| 承运商准入与等级 | SCM-01（P1-7） | 只引用 |

---

## 7 REST API

### 7.1 端点表

| 方法 | 路径 | 权限 | 幂等 | 并发 | 说明 |
| --- | --- | --- | --- | --- | --- |
| GET | `/api/scm/tms/dispatches` | `scm:tms:read` | — | — | 分页（日期/网点/车辆/司机/状态） |
| POST | `/api/scm/tms/dispatches` | `scm:tms:dispatch:write` | 必填 | — | 建调度单（`DRAFT`，含路线与站点） |
| GET | `/api/scm/tms/dispatches/{id}` | `scm:tms:read` | — | — | 详情（订单行、路线站点、分段、运单映射） |
| POST | `/api/scm/tms/dispatches/{id}/assign` | `scm:tms:dispatch:write` | 必填 | `version` | 派车（生成运单 + 回写车辆司机） |
| POST | `/api/scm/tms/dispatches/{id}/reassign` | `scm:tms:dispatch:reassign` | 必填 | `version` | 改派（未出车） |
| POST | `/api/scm/tms/dispatches/{id}/start` | `scm:tms:dispatch:write` | 必填 | `version` | 出车 |
| POST | `/api/scm/tms/dispatches/{id}/complete` | `scm:tms:dispatch:write` | 必填 | `version` | 完结算（出趟次事实） |
| POST | `/api/scm/tms/dispatches/{id}/adjust` | `scm:tms:dispatch:reassign` | 必填 | — | 趟次更正（追加记录） |
| POST | `/api/scm/tms/dispatches/{id}/cancel` | `scm:tms:dispatch:write` | 必填 | `version` | 取消（未出车） |
| POST | `/api/scm/tms/routes/optimize` | `scm:tms:dispatch:write` | — | — | 候选与站点顺序（不落库，10 分钟缓存） |
| GET | `/api/scm/tms/driver-shifts` | `scm:tms:read` | — | — | 按日期/司机/车队查询班次 |
| POST | `/api/scm/tms/driver-shifts` | `scm:tms:dispatch:write` | 必填 | — | 建班次（重叠校验） |
| POST | `/api/scm/tms/driver-shifts/{id}/close` | `scm:tms:dispatch:write` | — | `version` | 封闭班次 |
| GET | `/api/scm/tms/vehicles` | `scm:tms:read` | — | — | 车辆列表（车型/温区/状态/网点） |
| POST | `/api/scm/tms/vehicles` | `scm:tms:dispatch:write` | 必填 | — | 登记车辆运营视图 |
| PUT | `/api/scm/tms/vehicles/{id}` | `scm:tms:dispatch:write` | — | `version` | 更新车辆（状态、设备号、额定载重） |
| GET | `/open/v1/scm/tms/dispatches/{id}` | scope `scm.tms.track.read` | — | — | 开放查询执行进度（承运商/大客户） |
| POST | `/open/v1/scm/tms/dispatches/{id}/reassign-request` | scope `scm.tms.dispatch.write` | 必填 | — | 外协方申请改派（人工审批后生效） |

宿主增量（**SCM-04 待补，不在本模块自有路径**）：`PATCH /api/scm/shipments/{shipmentId}/assignment`，权限 `scm:logistics:write`，用于回写 `driver`/`vehicle_no`。

### 7.2 候选生成请求/响应

```json
{
  "orderIds": ["tms_01J9TMS001", "tms_01J9TMS002"],
  "siteId": "site_01J9SH01",
  "planDate": "2026-12-21",
  "preferSelfOwned": true,
  "maxCandidates": 3
}
```

响应 `data`：

```json
{
  "candidates": [
    {
      "vehicleId": "veh_01J9V1",
      "vehicleNo": "沪A12345",
      "vehicleType": "REFRIGERATED",
      "driverId": "emp_01J9D1",
      "driverName": "张师傅",
      "driverShiftId": "dsf_01J9S1",
      "score": 87.5,
      "plannedDistanceKm": 186.4,
      "plannedMinutes": 225,
      "estimatedCost": 1520.0,
      "loadRate": 82.4,
      "warnings": ["WARN_TIME_LIMIT_CONTINUOUS"],
      "stopSequence": [
        { "seq": 1, "stopType": "PICKUP", "orderId": "tms_01J9TMS001", "city": "上海市" },
        { "seq": 2, "stopType": "DELIVERY", "orderId": "tms_01J9TMS001", "city": "杭州市" },
        { "seq": 3, "stopType": "DELIVERY", "orderId": "tms_01J9TMS002", "city": "嘉兴市" }
      ]
    }
  ],
  "rejected": [
    { "vehicleId": "veh_01J9V9", "reasonCode": "CAPACITY_EXCEEDED", "reason": "额定载重 3000kg < 需求 5000kg" }
  ],
  "cacheTtlSeconds": 600
}
```

### 7.3 派车请求/响应

```json
{
  "vehicleId": "veh_01J9V1",
  "driverId": "emp_01J9D1",
  "driverShiftId": "dsf_01J9S1",
  "windowStart": "2026-12-21T01:00:00Z",
  "windowEnd": "2026-12-21T11:00:00Z",
  "override": false,
  "version": 0
}
```

响应：

```json
{
  "dispatchId": "dsp_01J9DSP01",
  "dispatchNo": "DSP20261221000007",
  "status": "ASSIGNED",
  "vehicleNo": "沪A12345",
  "driverName": "张师傅",
  "shipments": [
    { "orderId": "tms_01J9TMS001", "shipmentId": "shp_01J9S1", "shipmentNo": "SHP-202612-0001" }
  ],
  "warnings": ["WARN_TIME_LIMIT_CONTINUOUS"],
  "assignmentSynced": true,
  "version": 1
}
```

### 7.4 出车/完结请求

出车：`{ "startOdometerKm": 128430.5, "startedAt": "2026-12-21T01:05:00Z", "version": 1 }`
→ `{ "dispatchId", "status": "IN_PROGRESS", "tripStartedAt", "shipments": [{ "shipmentId", "status": "IN_TRANSIT" }], "version": 2 }`

完结：`{ "endOdometerKm": 128619.2, "completedAt": "2026-12-21T09:40:00Z", "waitingMinutes": 45, "goodsDamage": false, "version": 2 }`
→ `{ "dispatchId", "status": "COMPLETED", "actualDistanceKm": 186.7, "drivingMinutes": 228, "idleMinutes": 12, "version": 3 }`

### 7.5 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL230111` | 400 | 调度参数非法（时段、路线模式、分段缺失） |
| `FL230112` | 400 | 司机班次时段非法或重叠 |
| `FL230113` | 400 | 路径优化请求非法（站点坐标缺失、站点 < 2、订单为空） |
| `FL230211` | 409 | 车辆或司机在目标时段已被占用（并发派车） |
| `FL230212` | 409 | 调度单/订单状态不允许该动作（含已出车改派、非法迁移） |
| `FL230213` | 409 | 司机资质不匹配或已过期 |
| `FL230214` | 409 | 车辆载重/容积/温区不满足，或无可行候选 |
| `FL230311` | 409 | 调度单乐观锁版本冲突 |
| `FL230411` | 403 | 跨网点派车、非本车队司机、司机访问他人任务 |
| `FL230511` | 404 | 调度单/车辆/司机/班次不存在 |
| `FL230611` | 422 | 无有效司机班次或班次已封闭（需 override） |
| `FL230711` | 503 | SCM-04 派车/发车接口或宿主回写端点不可用（可重试） |
| `FL230811` | 429 | 派车/优化请求触发限流或队列满 |

---

## 8 领域事件

| 事件 type | 触发时机 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.scm.tms.dispatch.confirmed.v1` | 派车成功且运单已生成 | `dispatchId`、`dispatchNo`、`siteId`、`vehicleId`、`vehicleNo`、`driverId`、`driverName`、`carrierId`、`isOutsourced`、`windowStart`、`windowEnd`、`shipments[{orderId,shipmentId,shipmentNo}]`、`plannedDistanceKm`、`revision`、`effectiveAt` | SCM-V01a（订单 `DISPATCHED`）、SCM-V02（绑定运单与设备）、SCM-V03（预置计费上下文）、HCM-V03（趟次）、BI-V01 | 新增待登记（蓝图已列） |
| `fl.scm.tms.dispatch.reassigned.v1` | 改派成功 | `dispatchId`、`fromVehicleId`、`fromDriverId`、`toVehicleId`、`toDriverId`、`reason`、`reassignCount`、`revision`、`effectiveAt` | SCM-V01a、SCM-V02（解绑旧设备/绑定新设备）、通知中心、BI-V01 | 新增待登记（蓝图已列） |
| `fl.scm.tms.trip.started.v1` | 出车 | `dispatchId`、`shipmentIds[]`、`driverId`、`vehicleNo`、`startedAt`、`startOdometerKm`、`revision`、`effectiveAt` | SCM-V01a（订单 `IN_TRANSIT`）、SCM-V02（开始轨迹校验）、BI-V01 | 新增待登记（蓝图已列） |
| `fl.scm.tms.trip.completed.v1` | 完结算 | `dispatchId`、`shipmentIds[]`、`actualDistanceKm`、`drivingMinutes`、`idleMinutes`、`waitingMinutes`、`completedAt`、`revision`、`effectiveAt` | SCM-V03（里程/等待附加费）、HCM-V03（趟次计薪）、BI-V01、CRM 服务 | **新增**（蓝图未列，需登记） |
| `fl.scm.tms.dispatch.cancelled.v1` | 取消调度单 | `dispatchId`、`orderIds[]`、`reason`、`revision`、`effectiveAt` | SCM-V01a（订单回 `CONFIRMED`）、SCM-04 | 新增待登记 |
| `fl.scm.shipment.delivered.v1` | **复用既有** | `shipmentId`、`deliveredAt`、`receiver`、`revision` | 本模块（推送完结算） | 已登记 |
| `fl.eam.workorder.closed.v1` | **复用既有**（EAM 维修工单关闭） | `assetId`、`workOrderId`、`closedAt`、`revision` | 本模块（校验保养到期后将车辆置回 `AVAILABLE`） | 已登记（EAM） |

规则：

1. 派车事件必须在「运单已生成 + 车辆司机回写成功（或已入重试队列）」后才发布；回写失败时事件 payload 带 `assignmentSynced=false`，由重试任务后续补发 `fl.scm.tms.dispatch.reassigned.v1` 的补偿语义（不重发 confirmed 以避免重复）。
2. 幂等键：`dispatchId + revision`；`trip.completed` 的消费方（HCM 计薪）额外以 `dispatchId` 去重，防止更正记录导致重复计薪。
3. `effectiveAt`：派车为 `windowStart` 所在业务日 0 点（用于班次与工时归日），出车/完结算为实际时间；与 `occurredAt` 分离。
4. 工时告警（`DRIVING_LIMIT`）不落领域事件，只写 `scm_tms_alert` 并由工作台聚合，避免事件噪声。

---

## 9 页面清单

应用：`fl-scm-tms-dispatch`，入口 `/apps/scm?tab=tms&tv=dispatch`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `tms_pool` | 调度池 | `?tab=tms&tv=dispatch&pv=pool` | `scm:tms:read` | 按城市/时效/温控分组，多选订单，生成候选 | 空态、候选不可用（无车辆）、降级提示 |
| `tms_dispatch_board` | 调度看板 | `?tab=tms&tv=dispatch&pv=board` | `scm:tms:read` | 按车辆/司机甘特查看占用，拖拽派车 | 空态、冲突红标 |
| `tms_dispatch_detail` | 调度单详情 | `?tab=tms&tv=dispatch&pv=detail&id={id}` | `scm:tms:read` | 派车、改派、出车、完结、取消、查看运单映射 | 只读态（完成）、`assignmentSynced=false` 提示 |
| `tms_route_optimize` | 候选与路线 | 抽屉（`pv=optimize`） | `scm:tms:dispatch:write` | 对比 Top3、调整站点顺序、查看排除原因 | 无候选、超载提示、工时告警 |
| `tms_vehicle_list` | 车辆管理 | `?tab=tms&tv=dispatch&pv=vehicles` | `scm:tms:read` | 新增/编辑、绑定 GPS 设备号、查看维保状态 | 空态、EAM 未开通提示（维保只读为空） |
| `tms_driver_shift` | 司机班次 | `?tab=tms&tv=dispatch&pv=shifts` | `scm:tms:dispatch:write` | 排班、复制上周、封闭班次、查看工时余额 | 重叠冲突、工时超限告警 |
| `tms_driver_task` | 司机任务（司机端 H5） | `?tab=tms&tv=dispatch&pv=driver` | `scm:tms:dispatch:write`（本人） | 接单、出车、节点打卡、拍照、完结 | 无任务空态、离线缓存提示、定位未授权 |

页面要求：调度看板默认按「车辆 × 时段」展示，占用块可点开跳详情；工时超限与资质临期（30 天内）用统一红/黄标；司机端单页完成「接单→出车→打卡→完结」四步，弱网下操作入本地队列并明确显示「待同步 N 条」。

---

## 10 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 2 张已确认订单（合计 5000kg），可用冷藏车 3 台 | 生成候选 | 返回 ≤ 3 个候选，含评分与站点顺序；不可行车辆在 `rejected` 中给出原因码 |
| A2 | 候选含 1 台载重 3000kg 车辆 | 选择该车派车 | 返回 `FL230214`，调度单仍 `DRAFT`，无运单生成 |
| A3 | 温控订单 + 普通厢车 | 派车 | 返回 `FL230214`，提示更换冷藏车 |
| A4 | 司机从业资格证已于昨日过期 | 派车 | 返回 `FL230213`，不可通过 override 绕过 |
| A5 | 同一车辆同一时段 20 并发派车 | 并发提交 | 仅 1 单成功，其余 `FL230211`；该时段仅 1 个调度单占用 |
| A6 | 派车成功 | 查询 SCM-04 运单 | 运单存在且 `driver`/`vehicle_no` 与本调度一致；`dispatch.confirmed` 事件 3s 内可见 |
| A7 | 宿主回写端点返回 503 | 派车 | 调度单 `ASSIGNED`，响应 `assignmentSynced=false`，重试队列有记录；恢复后运单车辆司机被回写且不重复生成运单 |
| A8 | 已派车未出车 | 改派至另一司机 | 原司机时段释放、新司机占用，`reassignCount=1`，`dispatch.reassigned` 事件含 from/to |
| A9 | 已出车（`IN_PROGRESS`） | 改派 | 返回 `FL230212`，提示走异常改派 |
| A10 | 司机当日累计驾驶 470min | 再派 60min 行程 | 派车成功但返回 `WARN_TIME_LIMIT` 告警，`override_by` 记录；不返回错误码 |
| A11 | 班次 `09:00-18:00` 已存在 | 再建 `14:00-22:00` 同司机班次 | 返回 `FL230112`，不落库 |
| A12 | 调度单 `ASSIGNED` | 出车 | SCM-04 运单变 `IN_TRANSIT`，调度单 `IN_PROGRESS`，`trip.started` 事件可见 |
| A13 | 已签收的调度单 | 完结 | `actualDistanceKm` 与轨迹回算一致（误差 ≤ 2%），`trip.completed` 含公里与工时，状态 `COMPLETED` |
| A14 | 外网点调度员 | 对非本网点订单派车 | `403 / FL230411`，审计留痕 |
| A15 | 司机 A 登录司机端 | 打开司机 B 的任务 | `403 / FL230411` |
| A16 | 单网点日 500 单、峰值 50 并发派车 | 连续压测 2h | 派车 P95 ≤ 2s，无重复占用、无 5xx |

---

## 11 依赖关系

### 11.1 业务单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| P2-11 物流与运输（SCM-04，宿主） | 计划派车生成运单、发车、签收 | **阻断**：无运单无法派车 |
| P0-2 组织人事 | 司机、车队、网点 | **阻断**：无司机与网点无法调度 |
| P0-5 固定资产（EAM-01） | 车辆资产台账、维保状态 | 降级：`scm_tms_vehicle` 独立维护运营字段，维保状态为空；不阻断 |
| P0-3 考勤与排班 | 司机请假/调休校验 | 降级：跳过请假校验，只做班次校验 |
| P1-7 供应商/承运商（SCM-01） | 外协承运商准入 | 降级：外协承运商手工登记在 `scm_tms_vehicle.carrier_id`，无准入校验 |
| SCM-V01a | 上游订单 | **阻断**：无订单无调度对象 |
| SCM-V02 | 轨迹与里程回算 | 降级：里程用路径规划值，偏航/停留告警不可用 |
| SCM-V03 | 成本与计费输入 | 降级：趟次事实仍产出，计费延后 |

### 11.2 `extension.yaml` 片段

```yaml
code: SCM-V01b
name: 调度、派车与司机排班
version: 1.0.0
host_domain: SCM
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
requires_units: [P2-11, P0-2]
requires_extensions: [SCM-V01a]
optional_connectors: [tms-vendor]
entities: [scm_tms_dispatch, scm_tms_dispatch_line, scm_tms_route, scm_tms_route_stop, scm_tms_driver_shift, scm_tms_vehicle, scm_tms_segment]
apis:
  - POST /api/scm/tms/dispatches
  - POST /api/scm/tms/dispatches/{id}/assign
  - POST /api/scm/tms/dispatches/{id}/reassign
  - POST /api/scm/tms/routes/optimize
  - POST /api/scm/tms/driver-shifts
  - GET /api/scm/tms/vehicles
  - POST /api/scm/tms/dispatches/{id}/start
  - POST /api/scm/tms/dispatches/{id}/complete
events: [fl.scm.tms.dispatch.confirmed.v1, fl.scm.tms.dispatch.reassigned.v1, fl.scm.tms.trip.started.v1, fl.scm.tms.trip.completed.v1]
permissions: [scm:tms:read, scm:tms:dispatch:write, scm:tms:dispatch:reassign]
feature_flags:
  - { key: scm.tms.dispatch.max_load_rate, default: "95" }
  - { key: scm.tms.dispatch.candidate_cache_seconds, default: "600" }
  - { key: scm.tms.dispatch.max_candidates, default: "3" }
  - { key: scm.tms.dispatch.max_daily_driving_minutes, default: "480" }
  - { key: scm.tms.dispatch.max_continuous_driving_minutes, default: "240" }
  - { key: scm.tms.dispatch.shift_override_required, default: "true" }
data_scope_dimensions: [legal_entity, region, site]
```

### 11.3 宿主契约增量（SCM-04 待补，需评审）

| 增量 | 原因 | 建议形态 | 影响 |
| --- | --- | --- | --- |
| `PATCH /api/scm/shipments/{shipmentId}/assignment` | `scm_shipment` 有 `driver`/`vehicle_no` 列但无写接口，派车无法回写 | 新增端点，body `{driver, vehicleNo, ifMatchVersion}`，权限 `scm:logistics:write`，写 `updated_at`，不 ALTER 表 | 不改表结构；SCM-04 契约为 `0.3.0` 次版本；本模块在该端点未发布前降级为「TMS 存 SoR + 重试队列」 |
| 建议增补「运单已发车」事件 | 本模块依赖 `trip.started` 触发订单在途，但若客户直接在 SCM-04 发车，需要反向感知 | 命名遵循 SCM-04 既有 `fl.scm.shipment.*` 段（具体名称待 SCM-04 契约评审）；未发布时由 5 分钟轮询 `GET /api/scm/shipments/{id}` 兜底 | 轮询带来额外读压力，仅在 `BOUNDARY` 模式启用 |

> 禁止：为回写车辆司机而 ALTER `scm_shipment`；禁止 TMS 直写 `scm_shipment` 业务字段（架构红线）。

### 11.4 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | `scm:tms:dispatch:write`/`scm:tms:dispatch:reassign` 已登记；`SCM-V01a` 已激活 | 终止 |
| `RESOLVE_EXTENSIONS` | 依赖 `SCM-V01a`；宿主版本区间匹配 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 建 7 张表（含唯一约束与部分索引） | 回滚 |
| `BOOTSTRAP_MASTER_DATA` | 导入车型字典、班次类型、样例车辆 3 台与司机 3 人（演示租户） | 回滚 |
| `APPLY_DATA_SCOPE` | 车队/网点默认范围 | 回滚 |
| `BIND_CONNECTORS` | `tms-vendor` 可选 | 可跳过 |
| `VERIFY_CAPABILITIES` | `tms.dispatch` 健康检查：候选生成→派车（沙箱单）→出车→完结 | 阻断激活 |

### 11.5 连接器与降级

| 连接器 | 认证级别 | 用途 | 不可用时 |
| --- | --- | --- | --- |
| `tms-vendor` | C2 | 外协运单与回单同步、外协改派申请回传 | 外协司机与车辆在 `scm_tms_vehicle` 手工维护；改派人工电话确认后手工登记，页面标注「外协系统未同步」 |

### 11.6 数据范围

`site` 为强制维度：调度单 `site_id` 与所辖订单 `site_id` 必须一致或在授权多网点范围内；`FLEET_MANAGER` 按 `fleet_id` 跨网点但仍受 `legal_entity` 约束；`DRIVER` 仅本人任务（应用层 + SQL 下推双校验）。越权统一 `FL230411`，并写审计中心（含 `requestId`）。
