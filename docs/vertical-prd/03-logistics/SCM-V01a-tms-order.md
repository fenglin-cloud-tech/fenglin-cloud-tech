# SCM-V01a · TMS 运输订单

> 模块：`SCM-V01a`（`SCM-V01 TMS 运单与智能调度` 的订单子域）｜交付形态：`EXT`（宿主 `SCM`，同进程 `fl-biz-scm`）｜优先级：P0｜core 能力：`tms.order`
> 上游拆分：蓝图 `SCM-V01` 拆为 `SCM-V01a`（订单）+ `SCM-V01b`（调度），不新增模块编号
> 契约：[contracts/logistics.openapi.yaml](../contracts/logistics.openapi.yaml)｜错误码段：`FL23`，序号块 `01-09`
> 边界：只做**运输需求受理、确认、状态镜像与取消**；派车见 `SCM-V01b`，定位见 `SCM-V02`，计价见 `SCM-V03`，运单与签收仍由 SCM-04 承载。

---

## 1 范围与边界

### 1.1 目标

1. 统一受理四类运输需求来源：客户合同（`CONTRACT`）、CRM 销售订单（`CRM_ORDER`）、手工录入（`MANUAL`）、EDI/开放 API（`EDI`），一份需求一张运输订单。
2. 把「运输需求」结构化为可调度、可计费、可对账的最小完备字段集：起止地址与坐标、货物明细、重量/体积/件数、温控区间、时效窗口、计费方式、回单要求、指定/偏好承运商。
3. 订单确认时**在既有 SCM-04 上生成/关联运输计划与运单**，不新建运单体系；订单状态为运单状态的受控镜像。
4. 提供订单级报价试算入口（转调 `SCM-V03`），让单证员在接单阶段就看到参考运费与最低收费触发情况。
5. 支持取消（未派车前）、行级拆分（拆单）、变更（已确认未派车前改量/改址）三种业务动作，且全部留痕。

### 1.2 目标客户与规模

| 客户类型 | 规模 | 本模块价值 |
| --- | --- | --- |
| 区域 3PL | 营收 5000 万元以上，日 100-800 单 | 多客户多计费方式统一受理，减少 Excel 转单 |
| 专线运输 | 日 100-500 单，线路 5-30 条 | 线路与时效强校验，接单即校验可达 |
| 仓配一体 | 中心仓 + 3-20 网点，日 200-500 单 | 网点级数据范围与仓到店需求 |
| 冷链运输 | 冷藏车 5 台以上，日 30-200 单 | 温控区间作为订单必填约束向下传递 |

### 1.3 明确不做

- 不做运单创建与状态推进（属 SCM-04 `scm_shipment`，本模块只保存 `shipment_id` 引用）。
- 不做报价审批流与合同价格谈判（合同与报价分别属 GRC-01、CRM 报价单元）。
- 不做客户信用额度冻结（属 FIN 应收；本模块只在确认时读取信用状态，超限给出告警不阻断）。
- 不做多式联运单证（铁路/水运/空运舱单、提单）。
- 不做危险品资质校验（订单只记录货物属性，不做资质硬校验）。
- 不做客户自助下单门户（C 端/大客户门户为 CAND-12 候补）。

### 1.4 与既有单元的边界

| 单元 | 关系 |
| --- | --- |
| SCM-04 物流与运输（P2-11） | **宿主**。订单确认调用 `POST /api/scm/transport-plans` 生成计划，再调 `POST /api/scm/transport-plans/{planId}/dispatch` 生成运单；本模块不写 `scm_shipment` 业务字段，仅引用 |
| CRM 订单与履约（P1-13） | 上游。`fl.crm.order.shipped.v1` 消费后自动建单（`source_type=CRM_ORDER`），或由用户手工引用 `crm_order_id` |
| GRC 合同（P0-6） | 只读引用 `contract_id`，校验合同状态为 `SIGNED` 且在有效期内，不写合同 |
| FIN 应收（P1-3） | 只读查询客户信用与账期；不创建应收（应收由 SCM-V03 对账确认后产生） |
| SCM-V03 运费计费 | 被调用方（试算）；订单保存 `freight_mode` 与 `freight_rule_id` 快照供计费复用 |
| SCM-V01b 调度 | 下游。仅 `CONFIRMED` 且未派车的订单进入调度池 |

---

## 2 角色与权限

| 角色 | 权限 | 数据范围 | 说明 |
| --- | --- | --- | --- |
| `TMS_DISPATCHER`（新增，待 IAM 落库） | `scm:tms:read`、`scm:tms:order:write` | 本网点 | 录单、提交、确认、取消、拆单 |
| `FLEET_MANAGER`（新增，待 IAM 落库） | `scm:tms:read`、`scm:tms:order:write` | 本车队涉及网点 | 大额/超限订单复核 |
| `FINANCE_MANAGER`（既有，新增 1 个权限） | `scm:tms:read`、`scm:freight:read` | 全法人 | 只读 + 计费规则查看 |
| `FREIGHT_AUDITOR`（新增，待 IAM 落库） | `scm:tms:read`、`scm:freight:read` | 本法人 | 只读，用于计费前核对需求快照 |
| `CRM_ACCOUNT_MANAGER`（既有） | `scm:tms:read` | 本人客户 | 查客户订单执行进度 |
| `DRIVER`（新增，待 IAM 落库） | `scm:tms:track:read` | 仅本人任务 | 不可见价格与客户联系方式以外的字段 |
| `TENANT_ADMIN`（既有） | 全部 | 全法人 | 字典、号段、来源渠道配置 |

权限码：`scm:tms:read`（读）、`scm:tms:order:write`（写/确认/取消/拆单）。开放 API 使用 OAuth 客户端 scope `scm.tms.order.write` / `scm.tms.order.read`，由 `X-FL-App-Id` 标识调用方，不共用用户权限码。

字段级：`customer_contact_phone`、`customer_contact_name` 对 `DRIVER` 脱敏（仅显示后 4 位与称呼）；`freight_estimate_amount` 对 `DRIVER` 不可见；`contract_id` 对非财务角色可读不可编辑。

---

## 3 主流程

### 3.1 录单与提交

1. 单证员选择来源渠道：`MANUAL` 手工、`CONTRACT` 合同引用、`CRM_ORDER` 查 CRM 订单、`EDI` 由系统自动建单（不经过人工）。
2. 填写起止信息：`origin_site_id`（网点）、`origin_address`、`origin_city`、`origin_lat/lng`、联系人；`dest_*` 同结构。地址必须能解析出坐标（手工拖动地图确认），否则不允许提交（`FL230601`）。
3. 填写货物明细（至少 1 行）：物料/品名、单位、数量、单件重量、单件体积、件数；系统汇总 `total_weight`、`total_volume`、`package_count`。
4. 填写运输约束：`required_pickup_at`（最早提货时间）、`required_delivery_at`（最迟到货时间）、温控 `is_temp_controlled` + `temp_min_c`/`temp_max_c`、`freight_mode`、`carrier_id`（指定承运商，可空表示由调度决定）、`pod_required`。
5. `POST /api/scm/tms/orders` 建单（`DRAFT`），带 `Idempotency-Key`；同 `source_type + source_ref` 已存在有效订单则直接返回原单（不报错、不重复建单）。
6. `POST /api/scm/tms/orders/{id}/submit` 提交：校验必填、时效可满足（线路 `transit_hours` 与 `required_delivery_at` 比较）、计费方式与客户合同计费规则匹配、温控区间合法（`temp_min < temp_max`）。通过则 `SUBMITTED`。

### 3.2 确认（生成/关联 SCM-04 计划与运单）

1. 调度员打开订单详情，查看计费试算（`POST /api/scm/freight/calculate`，`dryRun=true`，不落计费单）。
2. `POST /api/scm/tms/orders/{id}/confirm`，请求体带 `carrierId`、`laneId`、`planDate`、`expectedArrival`、`vehicleCapacity`（可空）。
3. 服务端事务内：
   - 订单行 `version` 乐观锁校验；
   - 调 SCM-04 `POST /api/scm/transport-plans` 建计划（计划行由订单行映射，`source_type=TMS_ORDER`、`source_ref=order_no`）；
   - 订单落 `plan_id`/`plan_no`，状态 `CONFIRMED`；
   - 写 Outbox `fl.scm.tms.order.confirmed.v1`。
4. SCM-04 返回计划成功后订单方可 `CONFIRMED`；SCM-04 调用失败则整单回滚为 `SUBMITTED` 并返回 `FL230701`（可重试，幂等键 `tms.order.confirm:{orderId}`）。
5. 一个订单在 MVP 中生成**一个**运输计划（1:1）；多段运输由 `SCM-V01b` 的 `scm_tms_segment` 表达，不拆运单、不生成多个计划。

### 3.3 变更与拆单

1. 变更：`CONFIRMED` 且未派车（`plan.status=PLANNED`）时允许改量/改址/改时效，`PUT /api/scm/tms/orders/{id}`，同时调 SCM-04 更新计划行；已派车（`plan.status=DISPATCHED`）返回 `FL230203`，需先由 `SCM-V01b` 改派或退单。
2. 拆单：`POST /api/scm/tms/orders/{id}/split`，指定 `lineIds[]` 与 `splitReason`，生成子订单（`parent_order_id` 指向原单），原单行标记 `is_split_out=true`；子订单独立走确认与调度。拆单仅允许在 `CONFIRMED` 前执行，避免一份计划对应两张订单。

### 3.4 执行状态镜像

1. `SCM-V01b` 派车成功 → 调 SCM-04 生成运单 → 订单 `DISPATCHED`（写 `shipment_id`/`shipment_no`）。
2. `fl.scm.tms.trip.started.v1` 消费 → 订单 `IN_TRANSIT`。
3. `fl.scm.shipment.delivered.v1`（既有）消费 → 订单 `DELIVERED`，记录 `delivered_at`、`receiver`。
4. `SCM-V03` 计费与对账完成（`fl.scm.freight.reconciled.v1`）→ 订单 `CLOSED`（只读）。

镜像只由事件驱动，禁止人工直接改 `DISPATCHED` 之后的订单状态；人工只能触发「回写校正」（`POST /api/scm/tms/orders/{id}/resync`，运维角色，写审计）。

### 3.5 取消

1. `DRAFT`/`SUBMITTED` 直接 `CANCELLED`。
2. `CONFIRMED` 且计划仍为 `PLANNED`：先调 SCM-04 `POST /api/scm/transport-plans/{planId}/cancel`，成功后订单 `CANCELLED`。
3. `DISPATCHED` 及之后不允许取消（返回 `FL230201`），只能走运输异常与赔付（SCM-04 `scm_transport_exception`）。

---

## 4 异常流程

| # | 异常 | 触发条件 | 系统处理 | 阻断 | 错误码 |
| --- | --- | --- | --- | --- | --- |
| E1 | 起止地址无法解析坐标 | 地址文本无坐标且未手工标注 | 拒绝提交，提示在地图选点 | 是 | `FL230601` |
| E2 | 重量/体积全为 0 | 所有行 `weight=0 且 volume=0` | 拒绝，提示补录计费重量 | 是 | `FL230103` |
| E3 | 时效不可满足 | 线路 `transit_hours` > 剩余时长 | 提交时告警并要求确认「超时接单」标记 | 否（需显式确认） | `FL230102` |
| E4 | 温控区间非法 | `temp_min >= temp_max` 或缺失其一 | 拒绝 | 是 | `FL230101` |
| E5 | 重复建单 | 同 `source_type+source_ref` 已有有效单 | 返回原单，不新建 | 否 | — |
| E6 | 客户合同失效 | 合同状态非 `SIGNED` 或已过期 | 拒绝确认，仅允许 `MANUAL` 改挂有效合同 | 是 | `FL230601` |
| E7 | 客户信用超限 | FIN 返回 `creditStatus=OVER_LIMIT` | 确认时弹窗告警，记录 `credit_override_by`，允许继续 | 否 | — |
| E8 | SCM-04 建计划失败 | 计划接口 4xx/5xx 或超时 | 订单回滚 `SUBMITTED`，返回可重试错误 | 是 | `FL230701` |
| E9 | 并发确认 | 两个会话同时确认同一单 | 乐观锁拦截，后到者返回冲突 | 是 | `FL230301` |
| E10 | 已派车后变更 | `plan.status=DISPATCHED` | 拒绝变更，提示先改派/退单 | 是 | `FL230203` |
| E11 | 取消时计划已派车 | 计划 `DISPATCHED` | 拒绝取消 | 是 | `FL230201` |
| E12 | 非法状态迁移 | 如 `DELIVERED→CONFIRMED`、`CANCELLED→CONFIRMED` | 拒绝 | 是 | `FL230201` |
| E13 | 跨网点访问 | `site_id` 不在数据范围 | 拒绝，记录越权审计 | 是 | `FL230401` |
| E14 | 订单不存在/已删除 | 逻辑删除或跨租户 | 返回 404（不暴露存在性） | 是 | `FL230501` |
| E15 | EDI 批量导入超限 | 单批 > 500 单 | 拒绝整批并提示分批 | 是 | `FL230801` |
| E16 | 拆单后原单行被重复引用 | 同一行拆两次 | 拒绝 | 是 | `FL230203` |

---

## 5 状态机

### 5.1 运输订单 `scm_tms_order`

| 状态 | 含义 | 允许动作 | 迁移后状态 | 副作用事件 |
| --- | --- | --- | --- | --- |
| `DRAFT` | 草稿 | 编辑、提交、删除（逻辑）、拆单 | `SUBMITTED`、`CANCELLED` | — |
| `SUBMITTED` | 已提交待确认 | 确认、编辑、取消、拆单 | `CONFIRMED`、`CANCELLED` | — |
| `CONFIRMED` | 已确认（已建计划） | 派车（V01b 驱动）、变更、取消（计划未派车） | `DISPATCHED`、`CANCELLED` | `fl.scm.tms.order.confirmed.v1` |
| `DISPATCHED` | 已派车（运单已生成） | 出车（镜像）、查看 | `IN_TRANSIT` | — |
| `IN_TRANSIT` | 在途 | 签收（镜像）、查看 | `DELIVERED` | — |
| `DELIVERED` | 已签收 | 计费、对账、查看 | `CLOSED` | — |
| `CLOSED` | 已结账 | 只读 | — | — |
| `CANCELLED` | 已取消 | 只读（可复制新建） | — | — |

非法迁移示例：`DRAFT→CONFIRMED`、`DISPATCHED→CANCELLED`、`DELIVERED→CONFIRMED`、`CLOSED→*`，统一返回 `FL230201`。

### 5.2 运输订单行 `scm_tms_order_line`

行无独立状态机，随订单状态与逻辑删除位联动；仅 `is_split_out=true` 标记被拆出，拆出后不可再编辑，编辑动作返回 `FL230203`。

### 5.3 与运单状态映射（只读镜像）

| 运单状态（`scm_shipment.status`） | 订单状态 | 触发 |
| --- | --- | --- |
| `CREATED` | `DISPATCHED` | V01b 派车成功 |
| `IN_TRANSIT` | `IN_TRANSIT` | `trip.started` / SCM-04 发车 |
| `DELIVERED` | `DELIVERED` | `fl.scm.shipment.delivered.v1` |
| `CANCELLED` | `CANCELLED`（仅计划未派车时） | SCM-04 计划取消 |
| `EXCEPTION` | 保持 `IN_TRANSIT`，前端展示异常角标 | 运输异常不改变订单状态 |

---

## 6 核心实体与字段

公共必备字段（`tenant_id`、`id`、`created_at/by`、`updated_at/by`、`version`、`deleted_at/by`、`src_system`、`synced_at`）按 `00-common-contract.md` §3 全部具备，下表不再重复。

### 6.1 `scm_tms_order`（运输订单，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | 主键，`tms_` 前缀 ULID |
| `order_no` | varchar(40) | 是 | `TMS{yyyyMMdd}{6 位}`，`UNIQUE(tenant_id, order_no)` |
| `source_type` | varchar(16) | 是 | `MANUAL/CONTRACT/CRM_ORDER/EDI` |
| `source_ref` | varchar(64) | 否 | 外部单号（CRM 订单号/EDI 报文号）；`INDEX(tenant_id, source_type, source_ref)` |
| `external_ref` | jsonb | 否 | 外部系统原始报文映射，须带 JSON Schema |
| `legal_entity_id` | char(26) | 是 | 法人，数据范围维度 |
| `region_id` | char(26) | 否 | 区域，数据范围维度 |
| `site_id` | char(26) | 是 | 接单网点，数据范围维度；`INDEX(tenant_id, site_id, status)` |
| `customer_id` | char(26) | 是 | CRM 客户（副本，不写 CRM） |
| `customer_name` | varchar(128) | 是 | 冗余展示 |
| `contract_id` | char(26) | 否 | GRC 合同引用 |
| `customer_contact_name` | varchar(64) | 否 | 脱敏字段 |
| `customer_contact_phone` | varchar(32) | 否 | 脱敏字段（后 4 位可见） |
| `origin_site_id` | char(26) | 否 | 发货网点/仓 |
| `origin_address` | varchar(256) | 是 | 提货地址全文 |
| `origin_city` | varchar(64) | 是 | 城市，用于线路匹配 |
| `origin_lat` / `origin_lng` | numeric(10,6) | 是 | 坐标（GCJ-02） |
| `origin_contact` / `origin_phone` | varchar(64)/(32) | 否 | 提货联系人 |
| `dest_site_id` | char(26) | 否 | 收货网点/仓 |
| `dest_address` | varchar(256) | 是 | 送货地址全文 |
| `dest_city` | varchar(64) | 是 | 城市 |
| `dest_lat` / `dest_lng` | numeric(10,6) | 是 | 坐标 |
| `dest_contact` / `dest_phone` | varchar(64)/(32) | 是 | 收货人与电话（签收必需） |
| `required_pickup_at` | timestamptz | 是 | 最早提货时间 |
| `required_delivery_at` | timestamptz | 是 | 最迟到货时间；校验 `> pickup_at` |
| `is_timeout_accepted` | boolean | 是 | 超时接单显式确认标记，默认 `false` |
| `is_temp_controlled` | boolean | 是 | 是否温控 |
| `temp_min_c` / `temp_max_c` | numeric(6,2) | 否 | 温控区间，`is_temp_controlled=true` 时必填 |
| `freight_mode` | varchar(24) | 是 | `BY_WEIGHT/BY_VOLUME/BY_VOLUME_WEIGHT/BY_KM/BY_TRIP/STAIR` |
| `freight_rule_id` | char(26) | 否 | 计费规则快照引用（SCM-V03） |
| `carrier_id` | char(26) | 否 | 指定承运商；空表示调度决定 |
| `carrier_name` | varchar(128) | 否 | 冗余 |
| `pod_required` | boolean | 是 | 是否要求回单影像，默认 `true` |
| `total_quantity` | numeric(20,4) | 是 | 汇总数量 |
| `total_weight` | numeric(20,4) | 是 | 汇总实重（kg），`> 0` 或 `total_volume > 0` |
| `total_volume` | numeric(20,4) | 是 | 汇总体积（m³） |
| `package_count` | integer | 是 | 件数，`>= 1` |
| `chargeable_weight` | numeric(20,4) | 否 | 计费重量（试算回填，`max(实重, 体积重)`） |
| `freight_estimate_amount` | numeric(20,4) | 否 | 试算参考价，非最终运费 |
| `plan_id` / `plan_no` | char(26)/varchar(40) | 否 | SCM-04 运输计划引用 |
| `shipment_id` / `shipment_no` | char(26)/varchar(40) | 否 | SCM-04 运单引用（**唯一运单 SoR**） |
| `parent_order_id` | char(26) | 否 | 拆单父单 |
| `status` | varchar(24) | 是 | 见 §5.1 |
| `submitted_at` / `confirmed_at` | timestamptz | 否 | 关键节点时间 |
| `confirmed_by` | char(26) | 否 | |
| `delivered_at` | timestamptz | 否 | 签收时间（镜像） |
| `receiver` | varchar(64) | 否 | 签收人（镜像） |
| `cancelled_at` | timestamptz | 否 | |
| `cancel_reason` | varchar(200) | 否 | 取消必填 |
| `credit_override_by` | char(26) | 否 | 信用超限放行人 |
| `remark` | varchar(500) | 否 | |

索引与唯一键：

```
UNIQUE (tenant_id, order_no)
UNIQUE (tenant_id, source_type, source_ref) WHERE deleted_at IS NULL AND status <> 'CANCELLED'
INDEX  (tenant_id, site_id, status, created_at DESC)
INDEX  (tenant_id, customer_id, created_at DESC)
INDEX  (tenant_id, shipment_id)
INDEX  (tenant_id, dest_city, required_delivery_at)
```

### 6.2 `scm_tms_order_line`（运输订单行，SoR：本模块）

| 字段 | 类型 | 必填 | 约束/说明 |
| --- | --- | --- | --- |
| `id` | char(26) | 是 | 主键 |
| `order_id` | char(26) | 是 | 逻辑外键 |
| `line_no` | integer | 是 | `UNIQUE(tenant_id, order_id, line_no)` |
| `source_type` / `source_ref` | varchar(24)/(64) | 否 | 上游行引用（CRM 订单行、入库单行） |
| `material_id` | char(26) | 否 | 物料（P1-9 副本） |
| `material_code` / `material_name` | varchar(40)/(128) | 是 | |
| `unit` | varchar(16) | 是 | |
| `quantity` | numeric(20,4) | 是 | `> 0` |
| `unit_weight` | numeric(20,4) | 否 | 单件重量（kg） |
| `unit_volume` | numeric(20,4) | 否 | 单件体积（m³） |
| `package_count` | integer | 是 | 件数 |
| `weight` | numeric(20,4) | 是 | 行重量小计（kg） |
| `volume` | numeric(20,4) | 是 | 行体积小计（m³） |
| `goods_note` | varchar(200) | 否 | 货物特性备注（易碎/怕压等，不做资质校验） |
| `temp_required` | boolean | 是 | 行级温控标记（继承头部可覆盖） |
| `is_split_out` | boolean | 是 | 已拆出标记 |

### 6.3 SoR 归属与副本规则

| 数据 | SoR | 本模块行为 |
| --- | --- | --- |
| 运输订单与行 | 本模块 | 唯一写入方 |
| 运输计划、运单、轨迹节点、运输异常 | SCM-04 | 只引用 `plan_id`/`shipment_id`，不写业务字段 |
| 客户、联系人 | CRM | 副本 + 只读 |
| 司机、网点组织 | HCM（P0-2） | 只引用 ID |
| 承运商、线路 | SCM-04 | 只引用 ID |
| 计费规则与费率 | SCM-V03 | 只保存 `freight_rule_id` 与试算结果快照 |
| 合同状态 | GRC | 只读校验 |

---

## 7 REST API

### 7.1 端点表

| 方法 | 路径 | 权限 | 幂等 | 并发 | 说明 |
| --- | --- | --- | --- | --- | --- |
| GET | `/api/scm/tms/orders` | `scm:tms:read` | — | — | 分页查询（状态/网点/客户/时间/来源） |
| POST | `/api/scm/tms/orders` | `scm:tms:order:write` | 必填 | — | 建单（`DRAFT`） |
| GET | `/api/scm/tms/orders/{id}` | `scm:tms:read` | — | — | 详情（含行、计划/运单摘要、试算） |
| PUT | `/api/scm/tms/orders/{id}` | `scm:tms:order:write` | — | `version` 必填 | 编辑（`DRAFT`/`SUBMITTED`，`CONFIRMED` 未派车限字段） |
| POST | `/api/scm/tms/orders/{id}/submit` | `scm:tms:order:write` | 必填 | `version` | 提交 |
| POST | `/api/scm/tms/orders/{id}/confirm` | `scm:tms:order:write` | 必填 | `version` | 确认并生成 SCM-04 计划 |
| POST | `/api/scm/tms/orders/{id}/cancel` | `scm:tms:order:write` | 必填 | `version` | 取消（未派车） |
| POST | `/api/scm/tms/orders/{id}/split` | `scm:tms:order:write` | 必填 | `version` | 行级拆单 |
| POST | `/api/scm/tms/orders/{id}/resync` | `scm:tms:order:write` + 运维角色 | — | — | 从 SCM-04 校正镜像状态（写审计） |
| POST | `/api/scm/tms/orders/search` | `scm:tms:read` | — | — | 复杂条件查询（多城市、多状态、批量单号） |
| POST | `/open/v1/scm/tms/orders` | scope `scm.tms.order.write` | 必填 | — | 开放建单（EDI/大客户） |
| GET | `/open/v1/scm/tms/orders/{id}` | scope `scm.tms.order.read` | — | — | 开放查询执行进度 |
| POST | `/open/v1/scm/tms/orders/{id}/cancel` | scope `scm.tms.order.write` | 必填 | — | 开放取消（仅未派车） |

统一约定：响应体 `{code,message,requestId,data}`；分页 `data={items,total,page,size,pages}`，`size` 上限 100，越界由平台返回通用参数错误；过滤 `filter[status]=CONFIRMED`、排序 `sort=-created_at`；时间 ISO-8601 UTC，`required_delivery_at` 等业务时间不得用日期字符串替代。

### 7.2 建单请求/响应

```json
{
  "sourceType": "CONTRACT",
  "sourceRef": "CT-2026-0088-01",
  "siteId": "site_01J9SH01",
  "customerId": "cust_01J9AA",
  "contractId": "ctr_01J9CC",
  "customerContactName": "王经理",
  "customerContactPhone": "13800001111",
  "origin": {
    "siteId": "site_01J9SH01",
    "address": "上海市青浦区华徐公路 888 号 3 号库",
    "city": "上海市",
    "lat": 31.186230,
    "lng": 121.296310,
    "contact": "李仓管",
    "phone": "13900002222"
  },
  "destination": {
    "address": "杭州市余杭区仁和街道物流大道 66 号",
    "city": "杭州市",
    "lat": 30.398110,
    "lng": 120.091250,
    "contact": "赵收货",
    "phone": "13700003333"
  },
  "requiredPickupAt": "2026-12-21T01:00:00Z",
  "requiredDeliveryAt": "2026-12-21T13:00:00Z",
  "isTempControlled": true,
  "tempMinC": 2.0,
  "tempMaxC": 8.0,
  "freightMode": "BY_VOLUME_WEIGHT",
  "podRequired": true,
  "lines": [
    {
      "materialCode": "FG-1001",
      "materialName": "冷链乳品",
      "unit": "箱",
      "quantity": 400,
      "unitWeight": 12.5,
      "unitVolume": 0.048,
      "packageCount": 400,
      "weight": 5000,
      "volume": 19.2,
      "tempRequired": true
    }
  ],
  "remark": "客户要求 12-21 13:00 前到店"
}
```

响应 `data`：

```json
{
  "orderId": "tms_01J9TMS001",
  "orderNo": "TMS20261220000123",
  "status": "DRAFT",
  "totalWeight": 5000.0000,
  "totalVolume": 19.2000,
  "packageCount": 400,
  "freightEstimate": { "amount": 2680.0000, "currency": "CNY", "ruleId": "frr_01J9RR", "ruleVersion": 3 },
  "version": 0,
  "createdAt": "2026-12-20T09:12:31Z"
}
```

### 7.3 确认请求/响应

```json
{
  "carrierId": "car_01J9DD",
  "laneId": "lane_01J9LL",
  "planDate": "2026-12-21",
  "expectedArrival": "2026-12-21",
  "vehicleCapacity": 8000,
  "idempotencyKey": "tms.order.confirm:tms_01J9TMS001",
  "version": 1
}
```

响应：

```json
{
  "orderId": "tms_01J9TMS001",
  "orderNo": "TMS20261220000123",
  "status": "CONFIRMED",
  "planId": "tp_01J9PP",
  "planNo": "TP-202612-0007",
  "planStatus": "PLANNED",
  "shipmentId": null,
  "confirmedAt": "2026-12-20T09:20:02Z",
  "version": 2
}
```

### 7.4 取消请求

`{ "reason": "客户临时取消发货", "cancelPlan": true, "version": 2 }` → `{ "orderId", "status": "CANCELLED", "planCancelled": true, "cancelledAt", "version": 3 }`

### 7.5 错误码

| 码 | HTTP | 含义 |
| --- | --- | --- |
| `FL230101` | 400 | 运输需求字段非法（温控区间、计费方式、必填缺失） |
| `FL230102` | 400 | 时效/时间窗参数非法或不可满足 |
| `FL230103` | 400 | 货物明细非法（数量/重量/体积全为 0，件数为 0） |
| `FL230201` | 409 | 订单状态不允许该动作（含非法迁移、已派车取消） |
| `FL230202` | 409 | 来源单号重复且无法复用原单 |
| `FL230203` | 409 | 已生成计划/运单的字段不可改，或行已拆出 |
| `FL230301` | 409 | 乐观锁版本冲突 |
| `FL230401` | 403 | 跨网点/跨法人越权，或数据范围外 |
| `FL230501` | 404 | 运输订单或行不存在（含跨租户不可见） |
| `FL230502` | 404 | 引用的客户/合同/承运商/线路不存在 |
| `FL230601` | 422 | 地址无法解析坐标、合同失效、温控要求与车型不匹配 |
| `FL230701` | 503 | SCM-04 计划/运单接口或计费试算不可用（可重试） |
| `FL230801` | 429 | 批量导入/建单触发限流（单批 > 500 单或超 QPS） |

---

## 8 领域事件

| 事件 type | 触发时机 | payload 关键字段 | 消费方 | 登记状态 |
| --- | --- | --- | --- | --- |
| `fl.scm.tms.order.confirmed.v1` | 订单确认成功且计划已建 | `orderId`、`orderNo`、`sourceType`、`customerId`、`siteId`、`planId`、`planNo`、`carrierId`、`laneId`、`requiredDeliveryAt`、`isTempControlled`、`freightMode`、`totalWeight`、`totalVolume`、`revision`、`effectiveAt` | SCM-V01b（入调度池）、SCM-V03（预置计费上下文）、BI-V01、CRM 订单镜像 | 新增待登记 |
| `fl.scm.tms.order.cancelled.v1` | 订单取消 | `orderId`、`reason`、`planCancelled`、`revision`、`effectiveAt` | SCM-V01b（移出调度池）、SCM-04、CRM | 新增待登记 |
| `fl.scm.shipment.delivered.v1` | **复用既有**：运单签收 | `shipmentId`、`shipmentNo`、`planId`、`deliveredAt`、`receiver`、`revision` | 本模块（订单置 `DELIVERED`）、FIN 应收、CRM | 已登记（SCM-04） |
| `fl.crm.order.shipped.v1` | **复用既有**：CRM 订单发货 | `orderId`、`orderNo`、`customerId`、`shipmentRef`、`revision` | 本模块（自动建单 `sourceType=CRM_ORDER`） | 已登记（CRM） |
| `fl.scm.tms.trip.started.v1` | 由 V01b 发布 | `dispatchId`、`shipmentId`、`orderIds[]`、`startedAt`、`revision`、`effectiveAt` | 本模块（订单置 `IN_TRANSIT`）、SCM-V02、BI-V01 | 新增待登记（见 V01b） |

规则：

1. 生产：与业务写库同事务写 Outbox，`topic = eventType`，分区键 `tenant_id + aggregateId`。
2. 幂等：消费方以 `eventId` 去重表 + `revision` 比较，丢弃小于已处理版本的事件；签收类事件额外以 `shipmentId` 为业务幂等键。
3. `effectiveAt` 语义：业务生效时间（如签收时间、确认时间），与 `occurredAt`（事件产生时间）分离；补传/回放场景两者可不同。
4. `fl.crm.order.shipped.v1` 消费须防重复建单：以 `sourceRef = crmOrderNo` 做唯一键兜底，重复消费返回原单（`FL230202` 不抛出）。
5. 未登记事件不得上线；Schema 存 `ecosystem/contracts/events/`，CI 做兼容性检查。

---

## 9 页面清单

应用：`fl-scm-tms-order`，入口 `/apps/scm?tab=tms&tv=order`。

| page_id | 标题 | 路由 | 权限 | 关键操作 | 必有状态 |
| --- | --- | --- | --- | --- | --- |
| `tms_order_list` | 运输订单列表 | `?tab=tms&tv=order&pv=list` | `scm:tms:read` | 按状态/网点/客户/交期筛选，批量提交、批量确认、导出 | 空态、加载态、错误态（带 `requestId`）、无权限态 |
| `tms_order_create` | 新建运输订单 | `?tab=tms&tv=order&pv=create` | `scm:tms:order:write` | 来源选择、地址地图选点、货物明细、温控、试算、暂存 | 地址解析失败、试算不可用（降级不阻断） |
| `tms_order_detail` | 订单详情 | `?tab=tms&tv=order&pv=detail&id={id}` | `scm:tms:read` | 确认、取消、拆单、编辑、查看计划/运单/轨迹跳转 | 只读态（已关闭）、冲突提示（版本）、跨网点 403 |
| `tms_order_pool` | 待调度池（订单视角） | `?tab=tms&tv=order&pv=pool` | `scm:tms:read` | 按城市/时效/温控筛选，转调度 | 空态、`gps-jt808` 未绑定降级提示 |
| `tms_order_import` | EDI/Excel 导入 | `?tab=tms&tv=order&pv=import` | `scm:tms:order:write` | 下载模板、上传、校验预览、确认导入 | 校验失败明细、超批限流（`FL230801`） |
| `tms_order_quote` | 报价试算 | 抽屉（`pv=quote`） | `scm:tms:read` + `scm:freight:calc` | 输入重量体积取大、查看阶梯与附加费 | 计费规则缺失（由 SCM-V03 返回 `422`）、连接器异常 |

页面要求：列表默认展示「订单号、客户、起止城市、要求到货、状态、承运商、运单号、操作」；交期临期（< 4h）行高亮；点击运单号跳 SCM-04 运单详情，禁止在本页编辑运单状态。

---

## 10 验收标准

| # | Given | When | Then |
| --- | --- | --- | --- |
| A1 | 合法运输需求（10 行，含温控） | 建单并提交 | 返回 `TMS` 单号，状态 `SUBMITTED`，汇总重量/体积/件数等于行合计（误差 0） |
| A2 | 同一 `sourceType+sourceRef` 已有有效订单 | 再次建单 | 返回原 `orderId`，不产生第二张订单，`total` 不变 |
| A3 | `DRAFT` 订单 | 直接调确认接口 | 返回 `FL230201`，状态仍为 `DRAFT` |
| A4 | `SUBMITTED` 订单，SCM-04 可用 | 确认 | 生成 `planNo`，订单 `CONFIRMED`，`fl.scm.tms.order.confirmed.v1` 在 3s 内可查 |
| A5 | 同一订单两个会话 | 并发确认（version 相同） | 仅 1 次成功，另 1 次 `FL230301`，SCM-04 仅生成 1 个计划 |
| A6 | SCM-04 计划接口返回 503 | 确认 | 订单回滚 `SUBMITTED`，返回 `FL230701`；重试（同 `Idempotency-Key`）成功后仅 1 个计划 |
| A7 | 已派车订单（`DISPATCHED`） | 取消 | 返回 `FL230201`，订单与运单状态均不变 |
| A8 | `CONFIRMED` 且计划 `PLANNED` | 改收货地址 | 更新成功，SCM-04 计划目的地同步更新，`version+1` |
| A9 | 温控订单 `tempMinC=2, tempMaxC=8` | 查询详情 | 温控区间与 `isTempControlled` 完整透出，`SCM-V02` 可按此判定越界 |
| A10 | 外网点调度员（数据范围不含该 `site_id`） | 查询该网点订单 | `403 / FL230401`，审计日志有记录 |
| A11 | 500 单/日的网点 | 连续 8h 混合建单/确认 | 建单 P95 ≤ 800ms，确认 P95 ≤ 1.5s，无 5xx |
| A12 | 订单含 3 行 | 拆出 1 行 | 生成子订单（`parentOrderId` 指向原单），原行 `isSplitOut=true`，两单重量合计等于原单 |
| A13 | 运单已签收 | 消费 `fl.scm.shipment.delivered.v1` | 订单 `DELIVERED`，`deliveredAt`/`receiver` 与运单一致；重复消费不重复变更 |
| A14 | EDI 调用开放 API 建 600 单 | 单批提交 | 整批拒绝，返回 `FL230801`，无部分落库 |

---

## 11 依赖关系

### 11.1 业务单元

| 单元 | 用途 | 未开通时 |
| --- | --- | --- |
| P2-11 物流与运输（SCM-04，宿主） | 运输计划、运单、承运商与线路 | **阻断**：`RESOLVE_EXTENSIONS` 失败（`tms.order` 依赖宿主物化） |
| P1-13 订单与履约（CRM） | CRM 订单来源与发货回写 | 不阻断：只失去 `CRM_ORDER` 来源，`MANUAL`/`EDI` 可用 |
| P0-6 合同（GRC） | 合同状态校验 | 降级：`contract_id` 可空，确认时跳过合同校验并在详情标注「未挂合同」 |
| P0-2 组织人事 | 网点、法人、司机 | **阻断**：无 `site_id` 无法落数据范围 |
| P1-3 应收 | 客户信用与账期只读 | 降级：跳过信用校验，不阻断 |
| SCM-V03 运费计费 | 报价试算 | 降级：试算返回空，建单与确认不受影响 |
| SCM-V01b 调度 | 订单下游执行 | 不阻断：订单可确认并停在 `CONFIRMED`，但闭环不成立 |

### 11.2 `extension.yaml` 片段

```yaml
code: SCM-V01a
name: TMS 运输订单
version: 1.0.0
host_domain: SCM
host_version: ">=1.0.0 <2.0.0"
delivery_form: EXT
requires_units: [P2-11, P0-2]
requires_extensions: []
optional_connectors: [tms-vendor]
entities: [scm_tms_order, scm_tms_order_line]
apis:
  - POST /api/scm/tms/orders
  - POST /api/scm/tms/orders/{id}/confirm
  - POST /api/scm/tms/orders/{id}/submit
  - POST /api/scm/tms/orders/{id}/cancel
  - POST /api/scm/tms/orders/{id}/split
  - POST /open/v1/scm/tms/orders
events: [fl.scm.tms.order.confirmed.v1, fl.scm.tms.order.cancelled.v1]
permissions: [scm:tms:read, scm:tms:order:write]
feature_flags:
  - { key: scm.tms.order.auto_create_from_crm, default: "true" }
  - { key: scm.tms.order.timeout_alert_hours, default: "4" }
  - { key: scm.tms.order.import_max_batch, default: "500" }
  - { key: scm.tms.order.require_geocode, default: "true" }
data_scope_dimensions: [legal_entity, region, site]
```

### 11.3 套件安装步骤

| 步骤 | 本模块关注点 | 失败处理 |
| --- | --- | --- |
| `VALIDATE` | `scm:tms:read`/`scm:tms:order:write` 已在 IAM 登记；宿主 SCM `1.0.x` 已装 | 终止 |
| `RESOLVE_EXTENSIONS` | 宿主 SCM 版本区间匹配；`SCM-V01a` 可独立于 V01b 激活 | 终止 |
| `PROVISION_EXTENSION_SCHEMA` | 建 `scm_tms_order`、`scm_tms_order_line`（宿主 schema，前缀隔离，不 ALTER 内核表） | 回滚 |
| `BOOTSTRAP_MASTER_DATA` | 导入来源渠道字典、计费方式字典、样例客户与 3 条线路 | 回滚 |
| `APPLY_DATA_SCOPE` | 按 `legal_entity/region/site` 下发默认规则 | 回滚 |
| `BIND_CONNECTORS` | `tms-vendor` 可选绑定 | 可跳过 |
| `VERIFY_CAPABILITIES` | `tms.order` 健康检查：建单→提交→确认（沙箱单）通过 | 阻断激活 |

### 11.4 连接器与降级

| 连接器 | 认证级别 | 用途 | 不可用时 |
| --- | --- | --- | --- |
| `tms-vendor` | C2 | 外协运单/回单同步至第三方 TMS | 手工导入运单号与回单状态，页面标注「未同步外协系统」 |
| `e-invoice` | C2 | 运费开票（下游 SCM-V03 使用） | 与订单无关，不影响建单 |

### 11.5 数据范围

`site` 为强制维度：订单 `site_id` 必须落在用户有效数据范围内；`region` 用于区域看板聚合；`legal_entity` 用于运费与发票归属（订单本身不允许跨法人）。跨网点代录需显式授权目标网点范围，否则 `FL230401`。RLS 兜底策略与缓存 key 见 `00-common-contract.md` §7.2。
