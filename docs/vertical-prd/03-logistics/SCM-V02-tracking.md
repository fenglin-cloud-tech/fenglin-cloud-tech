# SCM-V02 · GPS 轨迹、电子围栏与温控

> 模块：`SCM-V02`（对应蓝图 `SCM-V02 GPS 轨迹、电子围栏与冷链温控`）｜交付形态：`EXT(SCM)+CON`｜优先级：P0｜core 能力：`tms.tracking`
> 契约：[contracts/logistics.openapi.yaml](../contracts/logistics.openapi.yaml)｜错误码段：`FL23`，序号块 `21-29`
> 连接器：`gps-jt808`（C1，入站）｜边界：只做**定位接入、轨迹呈现、围栏判定、异常告警、温度曲线留证**；不做冷机远程控制、能耗分析、GSP 验证报告。

---

## 1 范围与边界

### 1.1 目标

1. 多源定位接入：JT808 部标终端（经 MQTT/HTTP 上行）、司机 App（H5/小程序）、手工补录，三源统一归一化为轨迹点。
2. 轨迹查询：按运单/调度单/时段返回轨迹点、节点（提货/发车/中转/到达/签收/异常）与里程汇总，供客服、调度、大客户查询。
3. 电子围栏：圆形/多边形围栏，用途为提货点、卸货点、仓库、禁行区；判定进出并以告警呈现。
4. 异常判定：偏航、停留超时、GPS 断连、超速（只记录不告警）、温度越界；告警可确认、可关闭、可关联运输异常。
5. 温控留证：按订单温控区间判定越界，保存温度曲线（10 分钟粒度 + 越界全量点），可导出交接凭证。
6. 断链补传：设备离线重连后批量补传，按原始 `event_time` 落库、去重、不产生乱序误判。

### 1.2 目标客户与规模

| 客户类型 | 规模 | 本模块价值 |
| --- | --- | --- |
| 区域 3PL / 专线 | 自有车 10-80 台，日 100-800 单 | 客服不再电话问「车到哪了」，及时率可量化 |
| 仓配一体 | 网点 3-20，配送半径 ≤ 200km | 到店/到仓围栏判定，到达时间自动回填站点 |
| 冷链 | 冷藏车 5-40 台，日 30-200 单 | 温度越界告警 + 曲线留证，应对客户索赔 |
| 外协占比高的 3PL | 外协 5-30 家 | 外协车辆无设备时用司机 App 兜底，轨迹完整率 ≥ 80% |

### 1.3 明确不做

- 不做冷机远程控制、温度自动调节、能耗与开门次数分析。
- 不做 GSP/GMP 冷链验证报告与第三方审计出具。
- 不做视频/影像监控（车载摄像头、驾驶行为 AI 识别）。
- 不作为定位数据的**对外售卖**来源；开放 API 只对签约客户/承运商按其运单范围提供。
- 不做历史轨迹长期在线（在线保留 90 天，之后归档到冷存储，仅可按运单申请导出）。
- 不做多式联运换装点定位（分段定位仍按运单维度记录）。

### 1.4 与既有单元的边界

| 单元 | 关系 |
| --- | --- |
| SCM-04 物流与运输（宿主） | 节点写入复用 `POST /api/scm/shipments/{shipmentId}/tracks`（`scm_shipment_track` 为节点 SoR）；本模块只新增 GPS 点表，不复制节点表 |
| SCM-V01b 调度 | 提供 `shipment_id`、车辆 `device_id`、路线与偏航阈值、站点坐标（围栏初始化来源） |
| SCM-V01a 运输订单 | 提供温控区间 `temp_min_c`/`temp_max_c` 作为温度判定依据 |
| SCM-04 运输异常 | 告警升级为异常时调用 `POST /api/scm/transport-exceptions`，异常 SoR 在 SCM-04 |
| PLT-V04 连接器框架 | 负责 `gps-jt808` 注册、鉴权、映射、同步状态、死信回放；本模块不直连设备厂商平台 |
| BI-V01 数据集 | 消费轨迹汇总指标（里程、及时率、断连率、温度越界次数） |

---

## 2 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `TMS_DISPATCHER`（新增，待 IAM 落库） | `scm:tms:track:read`、`scm:tms:read` | 本网点 | 查轨迹、处理告警、手工补节点 |
| `FLEET_MANAGER`（新增，待 IAM 落库） | `scm:tms:track:read`、`scm:tms:geofence:write` | 本车队 | 围栏维护、告警确认、断连处理 |
| `DRIVER`（新增，待 IAM 落库） | `scm:tms:track:read` | 仅本人任务 | 上报定位、节点打卡；不可见他人轨迹 |
| `CRM_ACCOUNT_MANAGER`（既有） | `scm:tms:track:read` | 本人客户运单 | 向客户答复进度 |
| `TENANT_ADMIN`（既有） | 全部 | 全法人 | 围栏与阈值配置 |
| `FREIGHT_AUDITOR`（新增，待 IAM 落库） | `scm:tms:track:read` | 本法人 | 只读里程与温度曲线，用于计费/理赔核对 |

权限码：`scm:tms:track:read`（读轨迹/温度/告警）、`scm:tms:geofence:write`（围栏增删改、阈值配置）。

连接器凭证：`gps-jt808` 的设备上行使用平台签发的 `deviceToken`（绑定 `deviceId`），由 PLT-V04 托管，**不进入用户权限体系**；`/api/scm/tms/telemetry` 接受设备态 Bearer 或 `X-FL-Device-Token`，按 `deviceId` 反查车辆与在途运单。

字段级：司机手机号与身份证号按 PLT-V03 脱敏；定位坐标对 `CRM_ACCOUNT_MANAGER` 只下钻到「城市 + 节点」级别，不下发连续点（避免客户通过坐标反推司机行程）。

---

## 3 主流程

### 3.1 设备与运单绑定

1. 车辆登记时录入 `device_id`（JT808 终端号，如 `01380012345`）。
2. 派车成功（`fl.scm.tms.dispatch.confirmed.v1`）→ 建立「`device_id` ↔ `shipment_id`」绑定，有效期 = 调度时段 + 缓 2h。
3. 绑定期内该设备上报的点自动归属运单；未绑定设备的点只落 `scm_tms_position` 且 `shipment_id` 为空（用于车辆监管，不进入运单轨迹）。

### 3.2 遥测接入（JT808 / App / 手工）

1. 设备经 MQTT（Topic `jt808/{deviceId}/up`）或 HTTP 上行到 iPaaS Worker，Worker 做协议解析与坐标纠偏（WGS84→GCJ-02），再调 `POST /api/scm/tms/telemetry`。
2. 请求体为批次：`{ source, deviceId, points[] }`，每点含 `seqNo`、`eventTime`、`lat`、`lng`、`speedKph`、`direction`、`mileageKm`、`accOn`、可选 `temperatureC`、`humidity`。
3. 幂等键：
   - 设备源：`deviceId + seqNo`（终端流水号，重连补传不变）；
   - App 源：`shipmentId + eventTime + source`（同一时刻重复提交视为同点）；
   - 手工源：`shipmentId + eventTime + operatorId`。
4. 落库规则：`event_time` 为业务时间；乱序允许（补传），查询按 `event_time` 排序；同键重复直接返回 `accepted=false, reason=DUPLICATE`（HTTP 200，不报错）。
5. 批次上限 500 点；超限拒绝 `FL230821`；单点坐标越界（纬度 ∉ [-90,90]、经度 ∉ [-180,180]）拒绝整批 `FL230121`。

### 3.3 节点与轨迹呈现

1. 节点来自三处：调度/司机打卡（`route_stop` 到离）、围栏进出自动生成（提货点进→`PICKUP`、卸货点进→`ARRIVE`、出→`DEPART`）、人工补录。全部经 SCM-04 `POST /api/scm/shipments/{shipmentId}/tracks` 写 `scm_shipment_track`。
2. `GET /api/scm/tms/shipments/{shipmentId}/track` 返回：
   - `nodes[]`：节点（来自 SCM-04）；
   - `points[]`：GPS 点（抽样，默认每 5 分钟 1 点，最多 2000 点，超出返回 `truncated=true` 与 `detailUrl`）；
   - `summary`：起止时间、总里程（优先设备累计里程差，缺失用点间球面距离累加）、停留次数与时长、断连区间、温度越界次数。
3. 里程口径：`actual_distance_km` 由 `SCM-V01b` 完结时读取本模块 `summary.distanceKm`，保证「轨迹—趟次—计费」同源。

### 3.4 围栏判定

1. 围栏类型：`CIRCLE`（圆心 + 半径米）、`POLYGON`（3-50 个顶点）；用途 `PICKUP`/`DELIVERY`/`WAREHOUSE`/`RESTRICTED`/`CUSTOM`。
2. 判定：每个新点与该运单绑定围栏集合做包含判断；状态由「外→内」记 `ENTER`、「内→外」记 `EXIT`，同点重复不重复触发；`RESTRICTED` 只有 `ENTER` 告警（禁行区闯入）。
3. 去抖：同一围栏同方向事件 5 分钟内只记 1 次，避免边界抖动刷告警。
4. 触发告警（`scm_tms_alert`，类型 `GEOFENCE_ENTER`/`GEOFENCE_EXIT`/`GEOFENCE_RESTRICTED`）并写节点；`ENTER` 到提货/卸货点同时回填 `route_stop.actual_arrive_at`。
5. 写 `fl.scm.tms.geofence.alert.v1`（进入/离开/闯入三类均发，`alertType` 区分）。

### 3.5 异常判定

| 判定 | 规则 | 告警类型 | 默认阈值（可配） |
| --- | --- | --- | --- |
| 偏航 | 连续 3 个定位点距规划路线 > `route.threshold_deviation_km` | `DEVIATION` | 5.0 km |
| 停留超时 | 速度 < 5 km/h 持续 > 阈值，且不在站点围栏内 | `DWELL_OVER` | 120 min |
| GPS 断连 | 相邻两点间隔 > 阈值 | `GPS_LOST` | 10 min |
| 温度越界 | 连续 3 点或持续 10 min 超出订单温控区间 | `TEMP_EXCURSION` | 区间 + 0℃ 容差 |
| 超速 | 单点速度 > 阈值（只记录，不告警不阻断） | — | 90 km/h |

告警生命周期：`OPEN` → `ACKED`（人工确认）→ `CLOSED`（处理完成）；可升级为 SCM-04 运输异常（`POST /api/scm/transport-exceptions`，`exception_type=DEVIATION/DELAY/TEMP`），此时告警记 `exception_id` 并 `CLOSED`。

写 `fl.scm.tms.track.updated.v1`（每次批次落库后，聚合粒度 5 分钟防抖）与 `fl.scm.tms.temperature.excursion.v1`（越界确认时）。

### 3.6 温度曲线与留证

1. 温控运单每点温度落 `scm_tms_temperature`；正常温度按 10 分钟抽样保留，越界点全量保留。
2. `GET /api/scm/tms/shipments/{shipmentId}/temperatures` 返回曲线（`points[]`、`minC`、`maxC`、`avgC`、`excursionCount`、`excursionWindows[]`）。
3. 导出：`GET /api/scm/tms/shipments/{shipmentId}/temperatures/export?format=pdf|xlsx`，生成含运单号、车牌、司机、温控区间、曲线的交接凭证；导出行为写审计（含 `requestId`）。

### 3.7 断连补传

1. 设备侧：JT808 终端自带缓存，重连后按 `seqNo` 升序补传；Worker 逐批转发，服务端允许 `eventTime` 早于当前时间。
2. 服务端：以 `deviceId` 维护 `last_seq_no` 检查点；补传批次若检测到 gap（`seqNo` 跳号），记录 `GPS_GAP` 并在轨迹上标注断连区间（不阻断后续处理）。
3. 补传窗口：默认 72h；超窗拒绝整批并返回 `FL230122`（防止历史数据污染在途判定）。
4. 补传完成后重算受影响运单的 `summary`（里程/停留/断连区间），保证完结里程准确；已完结运单的更正走 `SCM-V01b` 趟次更正。

---

## 4 异常流程

| # | 异常 | 触发条件 | 系统处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 报文格式非法 | 缺 `deviceId`/`seqNo`/坐标 | 整批拒绝，返回字段级原因 | 是 | `FL230121` |
| E2 | 坐标越界 | 纬度/经度超出合法范围 | 整批拒绝，记设备异常计数 | 是 | `FL230121` |
| E3 | 时间戳非法 | `eventTime` 超前 > 5 min 或早于补传窗口 | 拒绝该批 | 是 | `FL230122` |
| E4 | 重复点 | 幂等键已存在 | 返回 200 + `accepted=false, reason=DUPLICATE`，不写库 | 否 | — |
| E5 | 围栏几何非法 | 多边形自交、顶点 < 3 或 > 50 | 拒绝保存 | 是 | `FL230123` |
| E6 | 围栏重叠冲突 | 同用途围栏在同一区域重叠 > 50% | 保存但提示，判定取优先级高的围栏 | 否 | — |
| E7 | 运单未发车 | 绑定存在但运单状态 `CREATED` | 点照常落库，不判定围栏/偏航，不产告警 | 否 | `FL230621` |
| E8 | 运单已签收 | 运单 `DELIVERED` 后的点 | 落库但标记 `is_post_delivery=true`，不产节点 | 否 | `FL230222` |
| E9 | 设备未绑定运单 | `deviceId` 无在途绑定 | 落库 `shipment_id=null`，只做车辆监管视图 | 否 | — |
| E10 | `gps-jt808` 不可用 | 连接器 5xx/心跳超时 | 切司机 App 兜底，页面标注「设备轨迹缺失」，其他功能不受影响 | 否 | `FL230721` |
| E11 | MQTT 断链 | 连接器与 Broker 断开 > 60s | 累加断连计数，恢复后补传；超 10 min 生成 `GPS_LOST` 告警 | 否 | `FL230721` |
| E12 | 遥测写入过载 | 单租户 > 2000 点/秒或队列 > 10 万点 | 限流并降级抽样（每 30s 1 点），返回 429 | 是（本批） | `FL230821` |
| E13 | 并发围栏更新 | 同一围栏被两个会话修改 | 版本冲突 | 是 | `FL230321` |
| E14 | 跨网点查轨迹 | `shipment.site_id` 超范围 | 拒绝并审计 | 是 | `FL230421` |
| E15 | 运单/围栏不存在 | ID 无效或跨租户 | 404 | 是 | `FL230521` |
| E16 | 温度传感器缺失 | 温控运单无任何温度点 | 不阻断运输；完结算时告警「温度曲线缺失」，影响索赔举证 | 否 | — |

---

## 5 状态机

### 5.1 告警 `scm_tms_alert`

| 状态 | 含义 | 允许动作 | 迁移后状态 | 事件 |
| --- | --- | --- | --- | --- |
| `OPEN` | 已触发未处理 | 确认、升级为运输异常、自动关闭（条件恢复） | `ACKED`、`CLOSED` | `fl.scm.tms.geofence.alert.v1`／`fl.scm.tms.temperature.excursion.v1` |
| `ACKED` | 已确认处理中 | 关闭、升级异常 | `CLOSED` | — |
| `CLOSED` | 已关闭 | 只读 | — | — |

非法迁移：`CLOSED→ACKED`、`CLOSED→OPEN` 返回 `FL230222`（已归档不可回退）。自动关闭规则：`DEVIATION` 连续 3 点回到路线内、`TEMP_EXCURSION` 连续 3 点回到区间内、`GPS_LOST` 恢复上报，且距最后一次触发 ≥ 10 min。

### 5.2 围栏 `scm_tms_geofence`

`DRAFT` → `ACTIVE`（保存即生效，默认 `ACTIVE`）→ `DISABLED`（停用，保留历史判定）；`DISABLED → ACTIVE` 允许。删除为逻辑删除，历史告警保留 `geofence_id` 快照。

### 5.3 运单轨迹绑定（逻辑态，不落独立状态列）

`BOUND`（派车后）→ `TRACKING`（首点到达）→ `ENDED`（签收 +2h 自动解绑）。解绑后设备点只进车辆监管，`shipment_id=null`。

---

## 6 核心实体与字段

公共必备字段同 `00-common-contract.md` §3（下表省略）。轨迹与温度表按月分区，按 `shipment_id` 聚簇。

### 6.1 `scm_tms_position`（定位点，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | 主键 |
| `shipment_id` | char(26) | 否 | 运单引用；未绑定为空，`INDEX(tenant_id, shipment_id, event_time)` |
| `dispatch_id` | char(26) | 否 | 调度单引用 |
| `vehicle_id` / `vehicle_no` | char(26)/varchar(32) | 否 | |
| `device_id` | varchar(64) | 否 | JT808 终端号，`INDEX(tenant_id, device_id, seq_no)` |
| `seq_no` | bigint | 否 | 终端流水号（设备源必填） |
| `source` | varchar(16) | 是 | `JT808`/`DRIVER_APP`/`MANUAL` |
| `event_time` | timestamptz | 是 | 业务时间（设备上报时间） |
| `received_at` | timestamptz | 是 | 服务端接收时间（判断补传延迟） |
| `lat` / `lng` | numeric(10,6) | 是 | GCJ-02 |
| `speed_kph` | numeric(6,2) | 否 | |
| `direction` | smallint | 否 | 0-359 |
| `mileage_km` | numeric(12,2) | 否 | 终端累计里程 |
| `acc_on` | boolean | 否 | 点火状态 |
| `is_backfill` | boolean | 是 | 补传标记，默认 `false` |
| `is_post_delivery` | boolean | 是 | 签收后点，默认 `false` |
| `idempotency_key` | varchar(120) | 是 | `deviceId:seqNo` 或 `shipmentId:eventTime:source`，`UNIQUE(tenant_id, idempotency_key)` |
| `raw` | jsonb | 否 | 原始报文（排障用，30 天清理） |

索引：`UNIQUE(tenant_id, idempotency_key)`；`INDEX(tenant_id, shipment_id, event_time)`；`INDEX(tenant_id, device_id, seq_no DESC)`；分区键 `event_time` 月分区。

### 6.2 `scm_tms_geofence`（电子围栏，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `code` / `name` | varchar(32)/(64) | 是 | `UNIQUE(tenant_id, code)` |
| `site_id` | char(26) | 是 | 归属网点（数据范围） |
| `fence_type` | varchar(16) | 是 | `CIRCLE`/`POLYGON` |
| `purpose` | varchar(16) | 是 | `PICKUP`/`DELIVERY`/`WAREHOUSE`/`RESTRICTED`/`CUSTOM` |
| `center_lat` / `center_lng` | numeric(10,6) | 否 | 圆形必填 |
| `radius_m` | integer | 否 | 圆形必填，`> 0` |
| `polygon` | jsonb | 否 | 多边形顶点数组（3-50 点），须带 JSON Schema |
| `priority` | integer | 是 | 重叠时取高优先级，默认 100 |
| `alert_on_enter` / `alert_on_exit` | boolean | 是 | 默认 `true` |
| `debounce_minutes` | integer | 是 | 默认 5 |
| `status` | varchar(16) | 是 | 见 §5.2 |

### 6.3 `scm_tms_alert`（告警，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `shipment_id` / `dispatch_id` | char(26) | 是 | |
| `vehicle_id` / `driver_id` | char(26) | 否 | |
| `alert_type` | varchar(24) | 是 | `GEOFENCE_ENTER/GEOFENCE_EXIT/GEOFENCE_RESTRICTED/DEVIATION/DWELL_OVER/GPS_LOST/TEMP_EXCURSION/DRIVING_LIMIT` |
| `severity` | varchar(16) | 是 | `LOW/MEDIUM/HIGH` |
| `geofence_id` | char(26) | 否 | 围栏快照引用 |
| `occurred_at` | timestamptz | 是 | 首次触发时间 |
| `lat` / `lng` | numeric(10,6) | 否 | 触发位置 |
| `threshold_value` / `actual_value` | numeric(12,4) | 否 | 阈值与实际值（偏航距离、停留分钟、温度） |
| `status` | varchar(16) | 是 | 见 §5.1 |
| `acked_by` / `acked_at` | char(26)/timestamptz | 否 | |
| `exception_id` | char(26) | 否 | 升级为 SCM-04 运输异常后的引用 |
| `closed_at` | timestamptz | 否 | |
| `dedup_key` | varchar(120) | 是 | `shipmentId:alertType:geofenceId:windowStart`，`UNIQUE(tenant_id, dedup_key)` |

### 6.4 `scm_tms_temperature`（温度点，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | |
| `shipment_id` | char(26) | 是 | `INDEX(tenant_id, shipment_id, event_time)` |
| `device_id` | varchar(64) | 否 | |
| `position_id` | char(26) | 否 | 与定位点同批上报时关联 |
| `event_time` | timestamptz | 是 | |
| `temperature_c` | numeric(6,2) | 是 | |
| `humidity_pct` | numeric(5,2) | 否 | |
| `temp_min_c` / `temp_max_c` | numeric(6,2) | 是 | 订单温控区间快照（判定依据） |
| `is_excursion` | boolean | 是 | 是否越界，默认 `false` |
| `is_sampled` | boolean | 是 | 正常点抽样标记（10 分钟粒度） |

`UNIQUE(tenant_id, shipment_id, event_time, device_id)`；按月分区。

### 6.5 SoR 归属

| 数据 | SoR | 本模块行为 |
| --- | --- | --- |
| 定位点、围栏、告警、温度点 | 本模块 | 唯一写入方 |
| 轨迹**节点** | SCM-04 `scm_shipment_track` | 只调用 `POST /api/scm/shipments/{id}/tracks` |
| 运输异常与赔付 | SCM-04 `scm_transport_exception` | 只调用创建接口 |
| 运单与状态 | SCM-04 | 只读 |
| 设备注册与协议映射 | PLT-V04（`plt_connector*`） | 只读 `device_id` 绑定关系 |

---

## 7 REST API

### 7.1 端点表

| 方法 | 路径 | 权限/凭证 | 幂等 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/api/scm/tms/telemetry` | 设备 token 或 `scm:tms:track:read`（人工补录） | `deviceId+seqNo` / `shipmentId+eventTime+source` | 批量上报定位与温度（≤ 500 点） |
| GET | `/api/scm/tms/shipments/{shipmentId}/track` | `scm:tms:track:read` | — | 轨迹（节点 + 抽样点 + 汇总） |
| GET | `/api/scm/tms/shipments/{shipmentId}/temperatures` | `scm:tms:track:read` | — | 温度曲线与越界窗口 |
| GET | `/api/scm/tms/shipments/{shipmentId}/temperatures/export` | `scm:tms:track:read` | — | 导出 PDF/XLSX 留证（写审计） |
| GET | `/api/scm/tms/geofences` | `scm:tms:track:read` | — | 围栏列表（网点/用途/状态） |
| POST | `/api/scm/tms/geofences` | `scm:tms:geofence:write` | 必填 | 新建围栏 |
| PUT | `/api/scm/tms/geofences/{id}` | `scm:tms:geofence:write` | — | 更新围栏（`version` 乐观锁） |
| POST | `/api/scm/tms/geofences/{id}/disable` | `scm:tms:geofence:write` | 必填 | 停用 |
| GET | `/api/scm/tms/alerts` | `scm:tms:track:read` | — | 告警分页（类型/状态/运单/时间） |
| POST | `/api/scm/tms/alerts/{id}/ack` | `scm:tms:track:read` | 必填 | 确认告警 |
| POST | `/api/scm/tms/alerts/{id}/escalate` | `scm:tms:track:read` | 必填 | 升级为 SCM-04 运输异常 |
| POST | `/api/scm/tms/alerts/{id}/close` | `scm:tms:track:read` | 必填 | 关闭告警 |
| GET | `/open/v1/scm/tms/shipments/{shipmentId}/track` | scope `scm.tms.track.read` | — | 开放轨迹（客户/承运商，仅城市 + 节点粒度） |

### 7.2 遥测上报请求/响应

```json
{
  "source": "JT808",
  "deviceId": "01380012345",
  "batchId": "b_20261221_0912",
  "points": [
    {
      "seqNo": 90211,
      "eventTime": "2026-12-21T01:12:30Z",
      "lat": 31.186230,
      "lng": 121.296310,
      "speedKph": 0,
      "direction": 95,
      "mileageKm": 128430.5,
      "accOn": true,
      "temperatureC": 4.2,
      "humidityPct": 62.5
    },
    {
      "seqNo": 90212,
      "eventTime": "2026-12-21T01:17:30Z",
      "lat": 31.142870,
      "lng": 121.251400,
      "speedKph": 62.4,
      "direction": 210,
      "mileageKm": 128438.1,
      "accOn": true,
      "temperatureC": 4.4,
      "isBackfill": true
    }
  ]
}
```

响应 `data`：

```json
{
  "accepted": 2,
  "duplicated": 0,
  "rejected": 0,
  "results": [
    { "seqNo": 90211, "accepted": true, "shipmentId": "shp_01J9S1", "alertIds": [] },
    { "seqNo": 90212, "accepted": true, "shipmentId": "shp_01J9S1", "alertIds": ["alt_01J9A1"], "backfill": true }
  ],
  "gapDetected": false,
  "lastSeqNo": 90212
}
```

### 7.3 轨迹查询响应（节选）

```json
{
  "shipmentId": "shp_01J9S1",
  "shipmentNo": "SHP-202612-0001",
  "vehicleNo": "沪A12345",
  "nodes": [
    { "nodeType": "DEPART", "location": "上海市青浦区", "nodeTime": "2026-12-21T01:05:00Z" },
    { "nodeType": "ARRIVE", "location": "杭州市余杭区", "nodeTime": "2026-12-21T09:32:00Z" },
    { "nodeType": "DELIVERED", "location": "杭州市余杭区", "nodeTime": "2026-12-21T09:40:00Z" }
  ],
  "points": [ { "eventTime": "2026-12-21T01:12:30Z", "lat": 31.186230, "lng": 121.296310, "speedKph": 0 } ],
  "summary": {
    "distanceKm": 186.7,
    "durationMinutes": 515,
    "maxSpeedKph": 88.2,
    "stopCount": 2,
    "stopMinutes": 45,
    "gpsLostWindows": [ { "from": "2026-12-21T03:10:00Z", "to": "2026-12-21T03:28:00Z" } ],
    "excursionCount": 1
  },
  "truncated": false,
  "detailUrl": null
}
```

### 7.4 围栏请求

```json
{
  "code": "WH-HZ-RENHE",
  "name": "杭州仁和收货点",
  "siteId": "site_01J9HZ01",
  "fenceType": "POLYGON",
  "purpose": "DELIVERY",
  "polygon": [[30.398100, 120.091250], [30.398700, 120.092100], [30.398200, 120.092600], [30.397600, 120.091700]],
  "priority": 100,
  "alertOnEnter": true,
  "alertOnExit": true,
  "debounceMinutes": 5
}
```

响应：`{ "geofenceId": "gf_01J9G1", "code": "WH-HZ-RENHE", "status": "ACTIVE", "areaSqm": 58200, "version": 0 }`

### 7.5 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL230121` | 400 | 遥测报文格式非法（缺字段、坐标越界、批次 > 500 点） |
| `FL230122` | 400 | 时间戳非法（超前 > 5 min 或超出补传窗口 72h） |
| `FL230123` | 400 | 围栏几何非法（多边形自交、顶点数越界、半径 ≤ 0） |
| `FL230221` | 409 | 重复遥测（幂等键已存在，返回 200 + `accepted=false`，仅在严格模式返回 409） |
| `FL230222` | 409 | 已归档轨迹/告警不可回退或重复触发 |
| `FL230321` | 409 | 围栏或告警乐观锁版本冲突 |
| `FL230421` | 403 | 跨网点查轨迹/越权导出温度曲线 |
| `FL230521` | 404 | 运单/围栏/告警/设备不存在 |
| `FL230621` | 422 | 运单未发车不接受围栏判定，或温控运单缺温控区间 |
| `FL230721` | 503 | `gps-jt808` 连接器不可用或 MQTT 断链（已降级，可重试） |
| `FL230821` | 429 | 遥测写入限流（租户 > 2000 点/秒或队列满） |

---

## 8 领域事件

| 事件 type | 触发时机 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.scm.tms.track.updated.v1` | 批次落库后按 5 分钟聚合发布 | `shipmentId`、`shipmentNo`、`dispatchId`、`vehicleNo`、`lastEventTime`、`lastLat`、`lastLng`、`distanceKm`、`gpsLost`、`revision`、`effectiveAt` | SCM-V01a（在途进度）、CRM 客服、BI-V01、大客户开放 API | 新增待登记（蓝图已列） |
| `fl.scm.tms.geofence.alert.v1` | 围栏进入/离开/闯入 | `alertId`、`alertType`（`ENTER`/`EXIT`/`RESTRICTED`）、`geofenceId`、`geofenceCode`、`shipmentId`、`occurredAt`、`lat`、`lng`、`revision`、`effectiveAt` | SCM-V01b（回填站点到离）、OAC 工作台、CRM 客服、BI-V01 | 新增待登记（蓝图已列） |
| `fl.scm.tms.temperature.excursion.v1` | 温度越界确认（连续 3 点或 10 min） | `alertId`、`shipmentId`、`shipmentNo`、`tempMinC`、`tempMaxC`、`excursionMinC`、`excursionMaxC`、`startedAt`、`durationMinutes`、`revision`、`effectiveAt` | SCM-04（可升级运输异常）、CRM 客服、质量/理赔、BI-V01 | 新增待登记（蓝图已列） |
| `fl.scm.tms.alert.closed.v1` | 告警关闭 | `alertId`、`alertType`、`shipmentId`、`closedBy`、`closedAt`、`revision`、`effectiveAt` | OAC 工作台、BI-V01 | 新增待登记 |
| `fl.scm.tms.trip.completed.v1` | **复用**（V01b 发布） | `dispatchId`、`actualDistanceKm`、`revision` | 本模块（解绑设备、冻结轨迹） | 新增待登记（见 V01b） |
| `fl.scm.shipment.delivered.v1` | **复用既有** | `shipmentId`、`deliveredAt` | 本模块（标记 `ENDED`，2h 后解绑） | 已登记 |
| `fl.platform.connector.bound.v1` | **复用蓝图**（PLT-V04） | `connectorCode`、`bindingId`、`revision` | 本模块（刷新设备映射缓存） | 蓝图已列（平台契约待登记） |

规则：

1. `track.updated` 为**聚合事件**，不是每点一条；频率上限每运单 5 分钟 1 条，避免事件风暴。
2. 幂等：`shipmentId + revision`；`geofence.alert` 消费方以 `alertId` 去重，`revision` 丢弃乱序。
3. `effectiveAt`：为轨迹点业务时间（不是事件产生时间），保证补传事件仍归到正确业务时点；`occurredAt` 为发布时间。
4. 温度事件只在「越界确认」时发布一次；越界持续不重复发，恢复后再次越界视为新窗口（新 `revision`）。
5. 定位原始坐标不放入事件 payload（隐私最小化），只放最后一点坐标与城市；明细走 `detailUrl`（签名 URL，15 分钟有效）。

---

## 9 页面清单

应用：`fl-scm-tms-tracking`，入口 `/apps/scm?tab=tms&tv=tracking`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `tms_track_map` | 轨迹地图 | `?tab=tms&tv=tracking&pv=map` | `scm:tms:track:read` | 按运单/车牌查实时位置、回放、查看节点 | 空态（无定位）、降级态（连接器未绑定）、无权限态 |
| `tms_track_detail` | 运单轨迹详情 | `?tab=tms&tv=tracking&pv=detail&shipmentId={id}` | `scm:tms:track:read` | 时间轴、里程汇总、断连区间、导出 | 点被抽样截断提示（`truncated`）、错误态带 `requestId` |
| `tms_alert_center` | 告警中心 | `?tab=tms&tv=tracking&pv=alerts` | `scm:tms:track:read` | 筛选、确认、升级异常、关闭、批量确认 | 空态、告警已归档（只读） |
| `tms_geofence_edit` | 围栏维护 | `?tab=tms&tv=tracking&pv=geofences` | `scm:tms:geofence:write` | 地图画圆/多边形、绑定网点与用途、停用 | 几何非法提示、重叠提示 |
| `tms_temperature_curve` | 温度曲线 | `?tab=tms&tv=tracking&pv=temperature&shipmentId={id}` | `scm:tms:track:read` | 查看曲线与越界窗口、导出 PDF/XLSX | 无传感器空态、导出审计提示 |
| `tms_device_status` | 设备与连接状态 | `?tab=tms&tv=tracking&pv=devices` | `scm:tms:track:read` | 查看在线/离线、最后上报时间、补传延迟 | 连接器不可用横幅 |

页面要求：地图默认加载近 24h 在途车辆聚合点（按数据范围），单次最多 500 个标记；轨迹回放支持 1×/4×/16×；告警行必须显示「阈值 vs 实际值」，便于调度判断；连接器不可用时页面顶部固定横幅「设备轨迹缺失，已切换司机 App 定位」。

---

## 10 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 在途运单已绑定设备 | 上报 10 个点（含 1 个重复 `seqNo`） | 返回 `accepted=9, duplicated=1`，库中 9 条，`track.updated` 5 分钟内发布 1 条 |
| A2 | 同一批 600 点 | 提交 | 整批拒绝 `FL230821`/`FL230121`（按超批口径），无部分落库 |
| A3 | 坐标为 `lat=120` | 上报 | 整批拒绝 `FL230121`，库中无该批数据 |
| A4 | 设备离线 2h 后补传 120 点（`eventTime` 为原始时间） | 上报 | 全部接受，点按 `event_time` 排序展示，`is_backfill=true`，不产生重复点与误偏航告警 |
| A5 | 补传 `eventTime` 为 100h 前 | 上报 | 拒绝 `FL230122` |
| A6 | 运单绑定提货点围栏 | 车辆进入再离开 | 产生 `GEOFENCE_ENTER` 与 `GEOFENCE_EXIT` 两条告警，`route_stop.actual_arrive_at` 被回填，5 分钟内抖动不重复告警 |
| A7 | 车辆偏离规划路线 > 5km 连续 3 点 | 上报 | 产生 `DEVIATION` 告警，`thresholdValue=5.0`、`actualValue` 为实际距离 |
| A8 | 温控运单区间 2-8℃，连续 3 点 9.5℃ | 上报 | 产生 `TEMP_EXCURSION` 告警与 `temperature.excursion` 事件，曲线含越界窗口 |
| A9 | 运单已签收 | 上报新点 | 落库但 `isPostDelivery=true`，不生成节点、不产生围栏告警 |
| A10 | `gps-jt808` 连接器不可用 | 司机 App 上报 | 轨迹可用并页面标注降级；轨迹完整率统计按 App 点计算 ≥ 80% |
| A11 | 连接器正常，500 单在途 | 统计 7 天 | 轨迹完整率 ≥ 95%，断连区间在详情可查 |
| A12 | 跨网点调度员 | 查询他网点运单轨迹 | `403 / FL230421` |
| A13 | 围栏多边形自交 | 保存 | `FL230123`，不落库 |
| A14 | 两个会话同时改同一围栏 | 并发保存 | 1 个成功，另 1 个 `FL230321` |
| A15 | 温度曲线导出 | 下载 PDF | 含运单号、车牌、司机、温控区间、曲线与越界标注；导出审计可查 `requestId` |
| A16 | 单租户 3000 点/秒突发 | 持续 60s | 触发限流与抽样降级，服务不 5xx，恢复后自动回到全量 |

---

## 11 依赖关系

### 11.1 业务单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| P2-11 物流与运输（SCM-04，宿主） | 运单、轨迹节点、运输异常 | **阻断**：无运单无法归属轨迹 |
| SCM-V01b 调度 | 设备与运单绑定、路线与阈值、站点坐标 | 降级：仅车辆监管视图，不判偏航与站点回填 |
| SCM-V01a 订单 | 温控区间 | 降级：温控告警关闭（无区间依据） |
| PLT-V04 连接器框架 | `gps-jt808` 注册、鉴权、死信 | 降级：只用司机 App 与手工补录 |
| PLT-V02 数据范围 | 网点隔离 | **阻断**（多网点客户）：无范围无法保证越权拦截 |
| BI-V01 | 轨迹指标数据集 | 不阻断：指标不可视化 |
| P0-5 固定资产 | 车辆与设备台账对齐 | 降级：设备号在 TMS 车辆视图维护 |

### 11.2 `extension.yaml` 片段

```yaml
code: SCM-V02
name: GPS 轨迹、电子围栏与温控
version: 1.0.0
host_domain: SCM
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
delivery_form_extra: CON
requires_units: [P2-11]
requires_extensions: [SCM-V01b]
optional_connectors: [gps-jt808]
entities: [scm_tms_position, scm_tms_geofence, scm_tms_alert, scm_tms_temperature]
apis:
  - POST /api/scm/tms/telemetry
  - GET /api/scm/tms/shipments/{shipmentId}/track
  - POST /api/scm/tms/geofences
  - GET /api/scm/tms/alerts
  - POST /api/scm/tms/alerts/{id}/ack
  - GET /open/v1/scm/tms/shipments/{shipmentId}/track
events: [fl.scm.tms.track.updated.v1, fl.scm.tms.geofence.alert.v1, fl.scm.tms.temperature.excursion.v1, fl.scm.tms.alert.closed.v1]
permissions: [scm:tms:track:read, scm:tms:geofence:write]
feature_flags:
  - { key: scm.tms.track.deviation_threshold_km, default: "5" }
  - { key: scm.tms.track.dwell_over_minutes, default: "120" }
  - { key: scm.tms.track.gps_lost_minutes, default: "10" }
  - { key: scm.tms.track.sample_minutes, default: "5" }
  - { key: scm.tms.track.max_points_per_query, default: "2000" }
  - { key: scm.tms.track.backfill_hours, default: "72" }
  - { key: scm.tms.track.telemetry_rate_limit, default: "2000" }
  - { key: scm.tms.temperature.sample_minutes, default: "10" }
  - { key: scm.tms.temperature.tolerance_c, default: "0" }
data_scope_dimensions: [legal_entity, region, site]
```

### 11.3 连接器：`gps-jt808`（C1，入站）

| 项 | 说明 |
| --- | --- |
| 接入方式 | 设备 → MQTT Broker（`jt808/{deviceId}/up`）或厂商平台 HTTP 推送 → iPaaS Worker → 域 API |
| 认证 | 平台签发 `deviceToken` 绑定 `deviceId`；Worker 持有域内服务凭证（`X-FL-App-Id=fl-ipaas-worker-gps`），不持有用户 JWT |
| 报文 | JT808（JTT 808-2019）位置汇报、终端注册、心跳、报警；厂商私有扩展按 JSON 映射 |
| 幂等 | Worker 透传 `deviceId + seqNo`，服务端二次去重；Worker 自身也按同键去重（双保险） |
| 断链补传 | 终端缓存重传 → Worker 按 `seqNo` 升序转发 → 服务端按 `last_seq_no` 检测 gap 并标断连区间 |
| 不可用降级 | 司机 App 定位（每 60s 或每 500m）+ 手工节点；轨迹完整率验收口径降为 ≥ 80%，页面固定横幅提示 |
| 死信 | Worker 写 `fl.scm.tms.telemetry` 失败 5 次进 DLQ（保留 30 天），支持手工重放 |

### 11.4 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | `scm:tms:track:read`/`scm:tms:geofence:write` 已登记；`gps-jt808` 连接器已注册 | 终止（连接器未注册时允许按降级安装，但需显式标记） |
| `RESOLVE_EXTENSIONS` | 依赖 `SCM-V01b`；宿主版本区间匹配 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 建 4 张表（含月分区与幂等唯一键） | 回滚（分区建表失败需人工介入） |
| `BIND_CONNECTORS` | 绑定 `gps-jt808`，配置 Broker 与映射规则 | 可跳过 → 进入 `driver_app` 降级 |
| `BOOTSTRAP_MASTER_DATA` | 从客户网点/仓库导入初始围栏（提货点、卸货点），生成默认阈值 | 回滚 |
| `APPLY_DATA_SCOPE` | 围栏按 `site_id` 下发范围 | 回滚 |
| `VERIFY_CAPABILITIES` | `tms.tracking` 健康检查：模拟设备上报 3 点 → 轨迹可查 → 围栏触发（沙箱围栏） | 阻断激活 |

### 11.5 数据范围与合规

- `site` 强制：轨迹、温度、告警均按运单 `site_id` 过滤；`RESTRICTED` 围栏为全租户可见（用于禁行区提示），但告警仍按网点范围下发。
- 位置数据分级：连续轨迹为「个人信息」，保留 90 天在线、2 年归档；`DRIVER` 仅本人任务期内可见；对客户只下发节点与城市粒度。
- 导出（温度曲线、轨迹 Excel）全部走审计：记录 `operatorId`、`shipmentId`、`requestId`、时间与条数，符合个人信息最小必要原则。
